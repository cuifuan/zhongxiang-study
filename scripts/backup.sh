#!/usr/bin/env bash
# 备份两个数据库、配置与版本信息，并生成 SHA-256 清单。
# 服务运行中也可执行：个人库优先用 sqlite3 的在线备份，题库只读复制。
# 用法：scripts/backup.sh

set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=lib.sh
. "$SCRIPT_DIR/lib.sh"

ensure_layout
STAMP="$(date +%Y%m%d-%H%M%S)"
DEST="$BACKUP_DIR/$STAMP"
mkdir -p "$DEST"

copy_db() {
  local src="$1" name="$2"
  [ -f "$src" ] || die "找不到数据库：$src"
  if command -v sqlite3 >/dev/null 2>&1; then
    sqlite3 "$src" ".backup '$DEST/$name'" || die "备份失败：$name"
  else
    warn "未找到 sqlite3，直接复制 $name；若服务正在写入，副本可能不一致。"
    cp "$src" "$DEST/$name"
  fi
}

copy_db "$DATA_DIR/personal-data.db" "personal-data.db"
copy_db "$DATA_DIR/question-bank.db" "question-bank.db"

if [ -f "$SECRET_ENV" ]; then
  cp "$SECRET_ENV" "$DEST/secret.env"
  chmod 600 "$DEST/secret.env"
fi
if [ -f "$JAR" ]; then
  {
    printf 'jar=%s\nsha256=%s\nversion=%s\n' "$JAR" "$(file_sha256 "$JAR")" \
      "$(unzip -p "$JAR" META-INF/MANIFEST.MF 2>/dev/null | tr -d '\r' | awk -F': ' '/^Implementation-Version:/{print $2; exit}')"
  } > "$DEST/program-jar.txt"
fi

if pid="$(running_pid)" && [ -f "$PORT_FILE" ]; then
  port="$(cat "$PORT_FILE")"
  curl -fsS --max-time 3 "http://127.0.0.1:$port/manage/api/system/version" \
    > "$DEST/versions.json" 2>/dev/null || true
  grep -q '"programVersion"' "$DEST/versions.json" || rm -f "$DEST/versions.json"
fi
if [ ! -f "$DEST/versions.json" ] && command -v sqlite3 >/dev/null 2>&1; then
  {
    printf '{"bankVersion":"%s","databaseSchemaVersion":%s}\n' \
      "$(sqlite3 "$DATA_DIR/question-bank.db" "SELECT value FROM bank_meta WHERE key='bank_version'" 2>/dev/null || printf 'unknown')" \
      "$(sqlite3 "$DATA_DIR/personal-data.db" "SELECT COALESCE(MAX(version),0) FROM schema_version" 2>/dev/null || printf '0')"
  } > "$DEST/versions.json"
fi

(
  cd "$DEST"
  : > SHA256SUMS
  for f in *; do
    [ "$f" = "SHA256SUMS" ] && continue
    printf '%s  %s\n' "$(file_sha256 "$f")" "$f" >> SHA256SUMS
  done
)

log "备份完成：$DEST"
log "大小：$(du -sh "$DEST" | awk '{print $1}')"
