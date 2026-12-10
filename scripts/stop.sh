#!/usr/bin/env bash
# 停止本地服务：只按 runtime/backend.pid 里的 PID 收尾，不会按名字批量杀进程。
# 用法：scripts/stop.sh

set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=lib.sh
. "$SCRIPT_DIR/lib.sh"

if ! pid="$(running_pid)"; then
  log "服务没有在运行。"
  rm -f "$PID_FILE" "$PORT_FILE"
  exit 0
fi

log "正在停止（PID ${pid}）…"
kill -TERM "$pid" 2>/dev/null || true

for _ in $(seq 1 20); do
  if ! kill -0 "$pid" 2>/dev/null; then
    rm -f "$PID_FILE" "$PORT_FILE"
    log "已停止。"
    exit 0
  fi
  sleep 0.5
done

warn "进程在 10 秒内没有退出，未强制终止。请查看日志或手动处理：$LOG_FILE"
exit 1
