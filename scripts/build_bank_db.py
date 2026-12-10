#!/usr/bin/env python3
"""从开发库导出一份自包含的题库 SQLite 文件（question-bank.db）。

这个脚本只在维护者本机运行，用来生成随程序发布的题库：
  * 只导出「内容表」，不带任何个人作答、错题、账号数据；
  * 题目、单词、助记词、案例小题各生成一个稳定的 UUIDv5，供个人库跨版本引用；
  * 导出后自检行数与唯一性，并写出带 SHA-256 的清单文件。

用法：
    python3 scripts/build_bank_db.py --source-db x_boot_dev --psql-user cuifuan
"""

from __future__ import annotations

import argparse
import csv
import hashlib
import io
import json
import os
import shutil
import sqlite3
import subprocess
import sys
import uuid
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
JAVA_DIR = ROOT / "zhongxiang-java"
SCHEMA = JAVA_DIR / "src/main/resources/db/bank/schema.sql"
FIGURES = JAVA_DIR / "src/main/resources/bank/figures"
DEFAULT_OUT = JAVA_DIR / "src/main/resources/bank/question-bank.db"
MANIFEST = JAVA_DIR / "src/main/resources/bank/question-bank.json"

# UUIDv5 命名空间固定为 RFC 4122 的 URL 空间，保证不同机器、不同时间导出同一道题得到同一个 uuid。
NAMESPACE = uuid.UUID("6ba7b811-9dad-11d1-80b4-00c04fd430c8")

CHOICE_BANK = {"source": 5, "id": 1, "code": "ruankao-zhongxiang", "name": "软考中项 选择题题库"}
WORD_BANKS = {
    "source": [2, 3],
    "id": 2,
    "code": "zhongxiang-vocabulary",
    "name": "软考中项 英语词汇",
    "description": "从原单词题库与高项单词题库合并，共 155 条",
}
BANK_VERSION = "2026.12.1"
SCHEMA_VERSION = 1
SYSTEM_OWNER = "__SYSTEM__"


def stable_uuid(*parts: str) -> str:
    return str(uuid.uuid5(NAMESPACE, ":".join(parts)))


def psql_csv(conn: list[str], sql: str) -> list[dict[str, str]]:
    copy = f"COPY ({sql}) TO STDOUT WITH (FORMAT csv, HEADER true)"
    env = dict(os.environ, PGCLIENTENCODING="UTF-8")
    out = subprocess.run(
        conn + ["-X", "-q", "-c", copy],
        check=True,
        capture_output=True,
        env=env,
    ).stdout.decode("utf-8")
    return list(csv.DictReader(io.StringIO(out)))


def flag(value: str | None) -> int:
    return 1 if (value or "").strip().lower() in ("t", "true", "1") else 0


def iso(column: str) -> str:
    return f"to_char({column} AT TIME ZONE 'UTC','YYYY-MM-DD\"T\"HH24:MI:SS\"Z\"')"


THIRD_PARTY_MARKERS = ("培训机构", "回忆版", "速记100题", "第三方")


def is_third_party(source_ref: str | None) -> bool:
    text = source_ref or ""
    return any(marker in text for marker in THIRD_PARTY_MARKERS)


def build(conn: list[str], out: Path, without_third_party: bool = False) -> dict:
    if out.exists():
        out.unlink()
    db = sqlite3.connect(out)
    db.executescript(SCHEMA.read_text(encoding="utf-8"))

    choice = CHOICE_BANK
    word_ids = ",".join(str(i) for i in WORD_BANKS["source"])
    now = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")

    banks = [
        (choice["id"], choice["code"], choice["name"], "中项第 3 版选择题，含历年真题与模拟题", "choice", 1),
        (WORD_BANKS["id"], WORD_BANKS["code"], WORD_BANKS["name"], WORD_BANKS["description"], "vocabulary", 2),
    ]
    for bank_id, code, name, desc, kind, order in banks:
        db.execute(
            "INSERT INTO quiz_bank(id,code,name,description,bank_type,owner_id,status,sort_order,"
            "created_at,updated_at) VALUES(?,?,?,?,?,?,'active',?,?,?)",
            (bank_id, code, name, desc, kind, SYSTEM_OWNER, order, now, now),
        )

    questions = psql_csv(
        conn,
        f"""
        SELECT id, code, question_type, stem, explanation, difficulty, category, subcategory,
               knowledge_area, paper_name, original_number, source_ref, textbook_edition,
               tags::text AS tags, status, {iso('created_at')} AS created_at,
               {iso('updated_at')} AS updated_at
        FROM quiz_question WHERE bank_id={choice['source']} ORDER BY id
        """,
    )
    db.executemany(
        "INSERT INTO quiz_question(id,uuid,bank_id,code,question_type,stem,explanation,difficulty,"
        "category,subcategory,knowledge_area,paper_name,original_number,source_ref,"
        "textbook_edition,tags,status,created_at,updated_at) "
        "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        [
            (
                int(q["id"]),
                stable_uuid("question", choice["code"], q["code"]),
                choice["id"],
                q["code"],
                q["question_type"],
                q["stem"],
                q["explanation"],
                q["difficulty"],
                q["category"],
                q["subcategory"],
                q["knowledge_area"],
                q["paper_name"],
                q["original_number"],
                q["source_ref"],
                q["textbook_edition"] or None,
                q["tags"],
                q["status"],
                q["created_at"],
                q["updated_at"],
            )
            for q in questions
        ],
    )

    options = psql_csv(
        conn,
        f"""
        SELECT o.question_id, o.option_key, o.content, o.is_correct, o.analysis, o.sort_order
        FROM quiz_question_option o JOIN quiz_question q ON q.id=o.question_id
        WHERE q.bank_id={choice['source']} ORDER BY o.question_id, o.sort_order
        """,
    )
    db.executemany(
        "INSERT INTO quiz_question_option(question_id,option_key,content,is_correct,analysis,"
        "sort_order) VALUES(?,?,?,?,?,?)",
        [
            (int(o["question_id"]), o["option_key"], o["content"], flag(o["is_correct"]),
             o["analysis"], int(o["sort_order"]))
            for o in options
        ],
    )

    figures = psql_csv(
        conn,
        f"""
        SELECT f.question_id, f.caption, f.sort_order, q.code AS question_code,
               s.sha256, s.content_type
        FROM quiz_question_figure f
        JOIN quiz_question q ON q.id=f.question_id
        JOIN sys_file s ON s.id=f.file_id
        WHERE q.bank_id={choice['source']} ORDER BY f.question_id, f.sort_order
        """,
    )
    shipped = 0
    for f in figures:
        code = f["question_code"]
        path = FIGURES / f"{code}.png"
        if not path.exists():
            print(f"  跳过题图（缺少本地文件 {path.name}）：{code}")
            continue
        digest = hashlib.sha256(path.read_bytes()).hexdigest()
        if f["sha256"] and digest != f["sha256"].lower():
            raise SystemExit(f"题图哈希不一致：{path}")
        db.execute(
            "INSERT INTO quiz_question_figure(question_id,file_key,sha256,content_type,caption,"
            "sort_order) VALUES(?,?,?,?,?,?)",
            (int(f["question_id"]), f"bank/figures/{code}.png", digest,
             f["content_type"] or "image/png", f["caption"], int(f["sort_order"])),
        )
        shipped += 1

    words = psql_csv(
        conn,
        f"""
        SELECT id, bank_id, english, meaning, category, explanation, enabled,
               {iso('updated_at')} AS updated_at
        FROM quiz_word WHERE bank_id IN ({word_ids}) ORDER BY id
        """,
    )
    db.executemany(
        "INSERT INTO quiz_word(id,uuid,bank_id,english,meaning,category,explanation,enabled,"
        "updated_at) VALUES(?,?,?,?,?,?,?,?,?)",
        [
            (
                int(w["id"]),
                stable_uuid("word", WORD_BANKS["code"], w["english"], w["meaning"]),
                WORD_BANKS["id"],
                w["english"],
                w["meaning"],
                w["category"],
                w["explanation"],
                flag(w["enabled"]),
                w["updated_at"],
            )
            for w in words
        ],
    )

    mnemonics = psql_csv(
        conn,
        f"""
        SELECT id, seq, category, keyword, mnemonic, terms, pitfalls, exam_weight, status,
               {iso('created_at')} AS created_at, {iso('updated_at')} AS updated_at
        FROM quiz_mnemonic WHERE bank_code='{choice['code']}' ORDER BY seq
        """,
    )
    db.executemany(
        "INSERT INTO quiz_mnemonic(id,uuid,bank_code,seq,category,keyword,mnemonic,terms,pitfalls,"
        "exam_weight,status,source_ref,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        [
            (
                int(m["id"]),
                stable_uuid("mnemonic", choice["code"], str(m["seq"])),
                choice["code"],
                int(m["seq"]),
                m["category"],
                m["keyword"],
                m["mnemonic"],
                m["terms"],
                m["pitfalls"],
                m["exam_weight"] or None,
                m["status"],
                "自编速记",
                m["created_at"],
                m["updated_at"],
            )
            for m in mnemonics
        ],
    )

    papers = psql_csv(
        conn,
        f"""
        SELECT id, code, title, kind, source_ref, notice, sort_order,
               {iso('created_at')} AS created_at, {iso('updated_at')} AS updated_at
        FROM case_paper ORDER BY id
        """,
    )
    if without_third_party:
        before = len(papers)
        papers = [p for p in papers if not is_third_party(p["source_ref"])]
        excluded_papers = before - len(papers)
    else:
        excluded_papers = 0
    paper_ids = {int(p["id"]) for p in papers}
    db.executemany(
        "INSERT INTO case_paper(id,code,title,kind,source_ref,notice,sort_order,created_at,"
        "updated_at) VALUES(?,?,?,?,?,?,?,?,?)",
        [
            (int(p["id"]), p["code"], p["title"], p["kind"], p["source_ref"], p["notice"],
             int(p["sort_order"]), p["created_at"], p["updated_at"])
            for p in papers
        ],
    )

    sections = psql_csv(
        conn,
        f"""
        SELECT id, paper_id, code, label, title, ordinal, score, material, tables::text AS tables,
               pick_count, task_question, sort_order, {iso('created_at')} AS created_at
        FROM case_section ORDER BY paper_id, sort_order
        """,
    )
    if without_third_party:
        sections = [s for s in sections if int(s["paper_id"]) in paper_ids]
    section_ids = {int(s["id"]) for s in sections}
    db.executemany(
        "INSERT INTO case_section(id,paper_id,code,label,title,ordinal,score,material,tables,"
        "pick_count,task_question,sort_order,created_at,updated_at) "
        "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        [
            (
                int(s["id"]), int(s["paper_id"]), s["code"], s["label"], s["title"], s["ordinal"],
                s["score"] or None, s["material"], s["tables"], s["pick_count"] or None,
                s["task_question"], int(s["sort_order"]), s["created_at"], None,
            )
            for s in sections
        ],
    )

    case_questions = psql_csv(
        conn,
        f"""
        SELECT q.id, q.section_id, q.code, q.label, q.stem, q.answer::text AS answer,
               q.tips::text AS tips, q.drill_keywords::text AS drill_keywords, q.score,
               q.sort_order, p.code AS paper_code, s.code AS section_code,
               {iso('q.created_at')} AS created_at, {iso('q.updated_at')} AS updated_at
        FROM case_question q
        JOIN case_section s ON s.id=q.section_id
        JOIN case_paper p ON p.id=s.paper_id
        ORDER BY q.id
        """,
    )
    if without_third_party:
        case_questions = [q for q in case_questions if int(q["section_id"]) in section_ids]
    db.executemany(
        "INSERT INTO case_question(id,uuid,section_id,code,label,stem,answer,tips,drill_keywords,"
        "score,sort_order,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
        [
            (
                int(q["id"]),
                stable_uuid("case", q["paper_code"], q["section_code"], q["code"]),
                int(q["section_id"]),
                q["code"],
                q["label"],
                q["stem"],
                q["answer"],
                q["tips"],
                q["drill_keywords"],
                q["score"] or None,
                int(q["sort_order"]),
                q["created_at"],
                q["updated_at"],
            )
            for q in case_questions
        ],
    )

    meta = {
        "bank_version": BANK_VERSION,
        "bank_schema_version": str(SCHEMA_VERSION),
        "built_at": now,
        "namespaces": "uuid5(URL, zhongxiang:<kind>:<natural key>)",
        "third_party_excluded": "1" if without_third_party else "0",
    }
    db.executemany("INSERT INTO bank_meta(key,value) VALUES(?,?)", meta.items())
    db.commit()

    checks = {
        "questions": db.execute("SELECT count(*) FROM quiz_question").fetchone()[0],
        "questions_active": db.execute(
            "SELECT count(*) FROM quiz_question WHERE status='active'"
        ).fetchone()[0],
        "options": db.execute("SELECT count(*) FROM quiz_question_option").fetchone()[0],
        "words": db.execute("SELECT count(*) FROM quiz_word").fetchone()[0],
        "mnemonics": db.execute("SELECT count(*) FROM quiz_mnemonic").fetchone()[0],
        "case_papers": db.execute("SELECT count(*) FROM case_paper").fetchone()[0],
        "case_sections": db.execute("SELECT count(*) FROM case_section").fetchone()[0],
        "case_questions": db.execute("SELECT count(*) FROM case_question").fetchone()[0],
        "figures": db.execute("SELECT count(*) FROM quiz_question_figure").fetchone()[0],
    }
    for table, column in [
        ("quiz_question", "uuid"),
        ("quiz_word", "uuid"),
        ("quiz_mnemonic", "uuid"),
        ("case_question", "uuid"),
    ]:
        distinct = db.execute(f"SELECT count(DISTINCT {column}) FROM {table}").fetchone()[0]
        total = db.execute(f"SELECT count(*) FROM {table}").fetchone()[0]
        if distinct != total:
            raise SystemExit(f"{table}.{column} 有重复：{distinct}/{total}")
    db.execute("VACUUM")
    db.close()

    if checks["questions"] == 0:
        raise SystemExit("未导出任何题目，检查源库连接与题库编号")
    checks["figures_shipped"] = shipped
    checks["size_bytes"] = out.stat().st_size
    checks["sha256"] = hashlib.sha256(out.read_bytes()).hexdigest()
    return checks


def main() -> int:
    parser = argparse.ArgumentParser(description="导出题库 SQLite")
    parser.add_argument("--source-db", default=os.environ.get("ZX_SOURCE_DB", "x_boot_dev"))
    parser.add_argument("--psql-user", default=os.environ.get("USER", "postgres"))
    parser.add_argument("--psql-host", default="127.0.0.1")
    parser.add_argument("--output", default=str(DEFAULT_OUT))
    parser.add_argument(
        "--without-third-party",
        action="store_true",
        help="排除来源标注含 培训机构/回忆版/速记100题/第三方 的案例卷与小问，供公开发布使用",
    )
    args = parser.parse_args()

    if not shutil.which("psql"):
        raise SystemExit("未找到 psql，请先安装 PostgreSQL 客户端")
    conn = ["psql", "-h", args.psql_host, "-U", args.psql_user, "-d", args.source_db]
    out = Path(args.output)
    checks = build(conn, out, without_third_party=args.without_third_party)

    manifest = {
        "bankVersion": BANK_VERSION,
        "bankSchemaVersion": SCHEMA_VERSION,
        "sha256": checks["sha256"],
        "sizeBytes": checks["size_bytes"],
        "builtAt": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "counts": {k: v for k, v in checks.items() if k not in ("sha256", "size_bytes")},
        "thirdPartyExcluded": args.without_third_party,
        "changeList": [
            "首个开源版本：中项选择题 528 条（489 条启用、39 条下架保留）",
            "英语词汇 155 条，合并原「单词题库」与「高项单词题库」",
            "速记 100 条、案例 2 卷 10 节 36 题",
        ]
        + (["本版本使用 --without-third-party：已排除培训机构回忆版案例"] if args.without_third_party else [])
        + [
        ],
    }
    MANIFEST.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    print(json.dumps(checks, ensure_ascii=False, indent=2))
    print(f"题库：{out}")
    print(f"清单：{MANIFEST}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
