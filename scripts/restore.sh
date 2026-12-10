#!/usr/bin/env bash
# 从备份恢复两个数据库：先校验 SHA-256，再人工确认，恢复前自动再做一份当前备份。
# 用法：scripts/restore.sh <备份目录>
# 只恢复数据，不替换程序；题库与个人库成对恢复。

set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=lib.sh
. "$SCRIPT_DIR/lib.sh"

SRC="${1:-}"
[ -n "$SRC" ] && [ -d "$SRC" ] || die "用法：scripts/restore.sh <备份目录>"
SRC="$(cd "$SRC" && pwd)"
[ -f "$SRC/personal-data.db" ] || die "备份缺少 personal-data.db"
[ -f "$SRC/question-bank.db" ] || die "备份缺少 question-bank.db"

if [ -f "$SRC/SHA256SUMS" ]; then
  if command -v shasum >/dev/null 2>&1; then
    ( cd "$SRC" && shasum -a 256 -c SHA256SUMS >/dev/null 2>&1 ) \
      || die "备份校验失败，SHA256SUMS 与实际文件不一致。"
  else
    ( cd "$SRC" && sha256sum -c SHA256SUMS >/dev/null 2>&1 ) \
      || die "备份校验失败，SHA256SUMS 与实际文件不一致。"
  fi
  log "备份校验通过。"
else
  warn "备份没有 SHA256SUMS，无法校验完整性。"
fi

log "将恢复到：$DATA_DIR"
[ -f "$SRC/versions.json" ] && cat "$SRC/versions.json"
log ""
[ -t 0 ] || die "恢复需要人工确认。请在终端里运行本脚本并输入 YES。"
printf '确认恢复？输入 YES 继续，其他任意输入取消：'
read -r answer
[ "$answer" = "YES" ] || die "已取消。"

if pid="$(running_pid)"; then
  "$SCRIPT_DIR/backup.sh"
  "$SCRIPT_DIR/stop.sh"
fi

RESTORE_STAMP="$(date +%Y%m%d-%H%M%S)"
[ -f "$DATA_DIR/personal-data.db" ] && cp -p "$DATA_DIR/personal-data.db" "$DATA_DIR/personal-data.db.before-restore-$RESTORE_STAMP"
[ -f "$DATA_DIR/question-bank.db" ] && cp -p "$DATA_DIR/question-bank.db" "$DATA_DIR/question-bank.db.before-restore-$RESTORE_STAMP"

cp "$SRC/personal-data.db" "$DATA_DIR/.personal-data.restore"
mv -f "$DATA_DIR/.personal-data.restore" "$DATA_DIR/personal-data.db"
cp "$SRC/question-bank.db" "$DATA_DIR/.question-bank.restore"
mv -f "$DATA_DIR/.question-bank.restore" "$DATA_DIR/question-bank.db"

log "数据已恢复。当前进程未启动；需要时执行：scripts/start.sh"
log "恢复前副本后缀：.before-restore-$RESTORE_STAMP"
