#!/usr/bin/env python3
"""把 x-boot PostgreSQL 中某个账号的学习记录迁到单机版 personal-data.db。

只读旧库；写入前要求目标个人库的进度表为空（账号表除外）。
旧题库中已下架的高项题目会自动跳过，并在结果里单独计数。
"""

from __future__ import annotations

import argparse
import json
import os
import sqlite3
import subprocess
import sys
from datetime import datetime, timezone

OLD_DB = "x_boot_dev"
BANK_CODE = "ruankao-zhongxiang"
WORD_BANK_CODE = "zhongxiang-vocabulary"
MNEMONIC_BANK_CODE = "ruankao-zhongxiang"

DEFAULT_PERSONAL = os.path.expanduser(
    "~/Library/Application Support/ZhongxiangStudy/personal-data.db"
)
DEFAULT_BANK = os.path.expanduser(
    "~/Library/Application Support/ZhongxiangStudy/question-bank.db"
)

TARGET_TABLES = (
    "quiz_user_question",
    "quiz_practice_session",
    "quiz_practice_item",
    "quiz_review_task",
    "quiz_review_attempt",
    "quiz_word_progress",
    "quiz_word_attempt",
    "quiz_mnemonic_progress",
)


def psql_json(sql: str) -> list[dict]:
    wrapped = f"select coalesce(json_agg(row_to_json(t)), '[]'::json) from ({sql}) t"
    result = subprocess.run(
        ["psql", "-X", "-q", "-A", "-t", "-d", OLD_DB, "-c", wrapped],
        check=True,
        capture_output=True,
        text=True,
    )
    return json.loads(result.stdout.strip() or "[]")


def utc_text(expr: str) -> str:
    return f"to_char({expr} at time zone 'UTC', 'YYYY-MM-DD\"T\"HH24:MI:SS\"Z\"')"


def now_utc() -> str:
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def fetch_all(old_user: str) -> dict[str, list[dict]]:
    user_filter = f"user_id = '{old_user}'"
    owner_filter = f"owner_id = '{old_user}'"
    sessions = psql_json(
        f"""
        select id, mode, title, category,
               to_char(practice_date, 'YYYY-MM-DD') as practice_date,
               cursor, status, bank_id,
               {utc_text('created_at')} as created_at,
               case when finished_at is null then null
                    else {utc_text('finished_at')} end as finished_at
        from quiz_practice_session where {user_filter} order by id
        """
    )
    session_ids = [s["id"] for s in sessions if s["bank_id"] == 5]
    item_filter = (
        f"i.session_id in ({','.join(str(i) for i in session_ids)})"
        if session_ids
        else "1 = 0"
    )
    return {
        "wrong": psql_json(
            f"""
            select q.id as question_id, p.correct_count, p.wrong_count,
                   case when p.wrong_active then 1 else 0 end as wrong_active,
                   p.last_wrong_option,
                   to_char(p.last_wrong_date, 'YYYY-MM-DD') as last_wrong_date,
                   {utc_text('p.updated_at')} as updated_at
            from quiz_user_question p join quiz_question q on q.id = p.question_id
            where p.{user_filter}
            """
        ),
        "sessions": sessions,
        "items": psql_json(
            f"""
            select i.session_id, i.question_id, i.position, i.correct_option,
                   i.selected_option,
                   case when i.is_correct then 1 when i.is_correct = false then 0 end as is_correct,
                   {utc_text('i.answered_at')} as answered_at
            from quiz_practice_item i where {item_filter}
            """
        ),
        "tasks": psql_json(
            f"""
            select id, bank_id, question_id, title, category, subcategory,
                   criterion, context, status, last_verdict,
                   case when cross_day then 1 else 0 end as cross_day,
                   review_count,
                   to_char(due_date, 'YYYY-MM-DD') as due_date,
                   {utc_text('next_review_at')} as next_review_at,
                   {utc_text('last_attempt_at')} as last_attempt_at,
                   source_ref, {utc_text('created_at')} as created_at,
                   {utc_text('updated_at')} as updated_at
            from quiz_review_task where {user_filter} order by id
            """
        ),
        "attempts": psql_json(
            f"""
            select id, task_id, verdict, case when cross_day then 1 else 0 end as cross_day,
                   context, answer, criterion, note, next_start,
                   {utc_text('attempted_at')} as attempted_at
            from quiz_review_attempt where {user_filter} order by id
            """
        ),
        "word_progress": psql_json(
            f"""
            select word_id, direction, stage, {utc_text('next_review_at')} as next_review_at,
                   {utc_text('last_review_at')} as last_review_at, correct_count, wrong_count
            from quiz_word_progress where {owner_filter}
            """
        ),
        "word_attempts": psql_json(
            f"""
            select id::text as id, word_id, direction, english, meaning, category,
                   options::text as options, correct_option, selected_option,
                   case when cancelled then 1 else 0 end as cancelled,
                   {utc_text('served_at')} as served_at,
                   {utc_text('answered_at')} as answered_at,
                   {utc_text('next_review_at')} as next_review_at, result_stage
            from quiz_word_attempt where {owner_filter} order by served_at
            """
        ),
        "mnemonic_progress": psql_json(
            f"""
            select m.seq, p.status, p.wrong_count, p.review_count,
                   {utc_text('p.last_rated_at')} as last_rated_at,
                   {utc_text('p.next_review_at')} as next_review_at,
                   {utc_text('p.updated_at')} as updated_at
            from quiz_mnemonic_progress p join quiz_mnemonic m on m.id = p.mnemonic_id
            where p.{user_filter}
            """
        ),
    }


def check_target_empty(db: sqlite3.Connection) -> None:
    busy = []
    for table in TARGET_TABLES:
        count = db.execute(f"select count(*) from {table}").fetchone()[0]
        if count:
            busy.append(f"{table}({count})")
    if busy:
        raise SystemExit("目标个人库已有进度数据，拒绝混入：" + "、".join(busy))


def convert_options(raw: str) -> str:
    options = json.loads(raw or "[]")
    return json.dumps(
        [{"key": o["key"], "option": o["text"]} for o in options],
        ensure_ascii=False,
    )


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--old-user", default="cuifuan", help="旧库用户名")
    parser.add_argument("--new-user", default="cuifuan", help="新库用户名")
    parser.add_argument("--personal-db", default=DEFAULT_PERSONAL)
    parser.add_argument("--bank-db", default=DEFAULT_BANK)
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    old_uid = psql_json(
        f"select user_id from sys_userinfo where username = '{args.old_user}' "
        "and is_delete = 0 limit 1"
    )
    if not old_uid:
        raise SystemExit(f"旧库没有用户名 {args.old_user}")
    old_uid = old_uid[0]["user_id"]

    personal = sqlite3.connect(args.personal_db)
    personal.row_factory = sqlite3.Row
    row = personal.execute(
        "select user_id from sys_userinfo where username = ?", (args.new_user,)
    ).fetchone()
    if not row:
        raise SystemExit(f"新库还没有账号 {args.new_user}，请先在页面创建")
    new_uid = row["user_id"]

    bank = sqlite3.connect(f"file:{args.bank_db}?mode=ro", uri=True)
    question_uuid = {r[0]: r[1] for r in bank.execute("select id, uuid from quiz_question")}
    word_uuid = {r[0]: r[1] for r in bank.execute("select id, uuid from quiz_word")}
    mnemonic_uuid = {
        r[0]: r[1]
        for r in bank.execute(
            "select seq, uuid from quiz_mnemonic where bank_code = ?", (MNEMONIC_BANK_CODE,)
        )
    }
    bank.close()

    data = fetch_all(old_uid)
    skipped = {"wrong_high": 0, "sessions_high": 0, "items_missing": 0, "words_missing": 0}

    wrong_rows = []
    for w in data["wrong"]:
        uuid = question_uuid.get(w["question_id"])
        if not uuid:
            skipped["wrong_high"] += 1
            continue
        wrong_rows.append(
            (
                new_uid,
                uuid,
                w["correct_count"],
                w["wrong_count"],
                w["wrong_active"],
                w["last_wrong_option"],
                w["last_wrong_date"],
                now_utc(),
                w["updated_at"],
            )
        )

    zx_sessions = [s for s in data["sessions"] if s["bank_id"] == 5]
    skipped["sessions_high"] = len(data["sessions"]) - len(zx_sessions)
    session_rows = [
        (
            s["id"],
            new_uid,
            BANK_CODE,
            s["mode"],
            s["title"],
            s["category"],
            s["practice_date"],
            s["status"],
            s["cursor"],
            1,
            s["created_at"],
            s["finished_at"],
        )
        for s in zx_sessions
    ]

    item_rows = []
    for i in data["items"]:
        uuid = question_uuid.get(i["question_id"])
        if not uuid:
            skipped["items_missing"] += 1
            continue
        item_rows.append(
            (
                i["session_id"],
                uuid,
                i["position"],
                i["correct_option"],
                i["selected_option"],
                i["is_correct"],
                i["answered_at"],
            )
        )

    task_rows = []
    task_ids = set()
    for t in data["tasks"]:
        uuid = question_uuid.get(t["question_id"]) if t["question_id"] else None
        if t["question_id"] and not uuid:
            continue
        task_rows.append(
            (
                t["id"],
                new_uid,
                BANK_CODE if uuid else None,
                uuid,
                t["title"],
                t["category"],
                t["subcategory"],
                t["criterion"],
                t["context"],
                t["status"],
                t["last_verdict"],
                t["cross_day"],
                t["review_count"],
                t["due_date"],
                t["next_review_at"],
                t["last_attempt_at"],
                t["source_ref"],
                t["created_at"],
                t["updated_at"],
            )
        )
        task_ids.add(t["id"])

    attempt_rows = [
        (
            a["id"],
            a["task_id"],
            new_uid,
            a["verdict"],
            a["cross_day"],
            a["context"],
            a["answer"],
            a["criterion"],
            a["note"],
            a["next_start"],
            a["attempted_at"],
        )
        for a in data["attempts"]
        if a["task_id"] in task_ids
    ]

    word_progress_rows = []
    for p in data["word_progress"]:
        uuid = word_uuid.get(p["word_id"])
        if not uuid:
            skipped["words_missing"] += 1
            continue
        word_progress_rows.append(
            (
                new_uid,
                uuid,
                p["direction"],
                p["stage"],
                p["next_review_at"],
                p["last_review_at"],
                p["correct_count"],
                p["wrong_count"],
            )
        )

    word_attempt_rows = []
    for a in data["word_attempts"]:
        uuid = word_uuid.get(a["word_id"])
        if not uuid:
            skipped["words_missing"] += 1
            continue
        word_attempt_rows.append(
            (
                a["id"],
                new_uid,
                WORD_BANK_CODE,
                uuid,
                a["direction"],
                a["english"],
                a["meaning"],
                a["category"],
                convert_options(a["options"]),
                a["correct_option"],
                a["selected_option"],
                a["cancelled"],
                a["served_at"],
                a["answered_at"],
                a["next_review_at"],
                a["result_stage"],
            )
        )

    mnemonic_rows = []
    for p in data["mnemonic_progress"]:
        uuid = mnemonic_uuid.get(p["seq"])
        if not uuid:
            continue
        mnemonic_rows.append(
            (
                new_uid,
                uuid,
                p["status"],
                p["wrong_count"],
                p["review_count"],
                p["last_rated_at"],
                p["next_review_at"],
                p["updated_at"],
            )
        )

    summary = {
        "旧账号": f"{args.old_user} ({old_uid})",
        "新账号": f"{args.new_user} ({new_uid})",
        "错题": len(wrong_rows),
        "练习轮次": len(session_rows),
        "练习小题": len(item_rows),
        "复习任务": len(task_rows),
        "复习记录": len(attempt_rows),
        "单词进度": len(word_progress_rows),
        "单词作答": len(word_attempt_rows),
        "助记进度": len(mnemonic_rows),
        "跳过·高项错题": skipped["wrong_high"],
        "跳过·高项练习轮次": skipped["sessions_high"],
        "跳过·找不到题目": skipped["items_missing"],
        "跳过·找不到单词": skipped["words_missing"],
    }
    for key, value in summary.items():
        print(f"{key}: {value}")

    if args.dry_run:
        print("dry-run，不写入")
        return

    check_target_empty(personal)
    with personal:
        personal.executemany(
            """INSERT INTO quiz_user_question(user_id,question_uuid,correct_count,wrong_count,
                   wrong_active,last_wrong_option,last_wrong_date,legacy_imported_at,updated_at)
               VALUES(?,?,?,?,?,?,?,?,?)""",
            wrong_rows,
        )
        personal.executemany(
            """INSERT INTO quiz_practice_session(id,user_id,bank_code,mode,title,category,
                   practice_date,status,cursor,legacy_imported,created_at,finished_at)
               VALUES(?,?,?,?,?,?,?,?,?,?,?,?)""",
            session_rows,
        )
        personal.executemany(
            """INSERT INTO quiz_practice_item(session_id,question_uuid,position,correct_option,
                   selected_option,is_correct,answered_at) VALUES(?,?,?,?,?,?,?)""",
            item_rows,
        )
        personal.executemany(
            """INSERT INTO quiz_review_task(id,user_id,bank_code,question_uuid,title,category,
                   subcategory,criterion,context,status,last_verdict,cross_day,review_count,
                   due_date,next_review_at,last_attempt_at,source_ref,created_at,updated_at)
               VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
            task_rows,
        )
        personal.executemany(
            """INSERT INTO quiz_review_attempt(id,task_id,user_id,verdict,cross_day,context,
                   answer,criterion,note,next_start,attempted_at)
               VALUES(?,?,?,?,?,?,?,?,?,?,?)""",
            attempt_rows,
        )
        personal.executemany(
            """INSERT INTO quiz_word_progress(owner_id,word_uuid,direction,stage,next_review_at,
                   last_review_at,correct_count,wrong_count) VALUES(?,?,?,?,?,?,?,?)""",
            word_progress_rows,
        )
        personal.executemany(
            """INSERT INTO quiz_word_attempt(id,owner_id,bank_code,word_uuid,direction,english,
                   meaning,category,options,correct_option,selected_option,cancelled,served_at,
                   answered_at,next_review_at,result_stage)
               VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
            word_attempt_rows,
        )
        personal.executemany(
            """INSERT INTO quiz_mnemonic_progress(user_id,mnemonic_uuid,status,wrong_count,
                   review_count,last_rated_at,next_review_at,updated_at)
               VALUES(?,?,?,?,?,?,?,?)""",
            mnemonic_rows,
        )
    print("迁移完成")


if __name__ == "__main__":
    sys.exit(main())
