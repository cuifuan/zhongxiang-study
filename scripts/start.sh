#!/usr/bin/env bash
# 启动本地服务：只监听 127.0.0.1，默认 8080，被占用时顺延 50 个端口。
# 用法：scripts/start.sh [--no-open] [--port N]

set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=lib.sh
. "$SCRIPT_DIR/lib.sh"

NO_OPEN=0
PORT_OVERRIDE=""
while [ $# -gt 0 ]; do
  case "$1" in
    --no-open) NO_OPEN=1 ;;
    --port) shift; PORT_OVERRIDE="${1:-}" ;;
    *) die "未知参数：$1" ;;
  esac
  shift
done

JAVA="$(find_java)" || die "未找到 Java 17+。请安装 LTS JDK（如 Temurin 17/21），或设置 ZX_JAVA_HOME 指向 JDK 目录；本脚本不会改动你的全局 Java 配置。"
[ -f "$JAR" ] || die "未找到程序文件：$JAR。请先运行 scripts/install.sh 或把 JAR 放到 app/zhongxiang-java.jar。"
ensure_layout
[ -f "$DATA_DIR/question-bank.db" ] || die "缺少题库文件：$DATA_DIR/question-bank.db。首次使用请运行 scripts/install.sh --bank <question-bank.db>。"
ensure_secret
load_secret

if pid="$(running_pid)"; then
  log "服务已在运行（PID $pid）：$(server_url)"
  exit 0
fi
rm -f "$PID_FILE" "$PORT_FILE"

if [ -n "$PORT_OVERRIDE" ]; then
  PORT="$PORT_OVERRIDE"
elif [ -n "${ZX_PORT:-}" ]; then
  PORT="$ZX_PORT"
else
  PORT="$(find_free_port "$DEFAULT_PORT")" || die "从 $DEFAULT_PORT 起连续 $PORT_TRIES 个端口都被占用，请先释放端口。"
fi

if [ -f "$LOG_FILE" ] && [ "$(wc -c < "$LOG_FILE" | tr -d ' ')" -gt 5242880 ]; then
  mv "$LOG_FILE" "$LOG_FILE.1"
fi

log "Java：$(java_version_text "$JAVA")"
log "数据目录：$DATA_DIR"
log "启动端口：$PORT"

ZX_DATA_DIR="$DATA_DIR" \
ZX_JWT_SECRET="${ZX_JWT_SECRET:-}" \
nohup "$JAVA" -Xms64m -Xmx512m -jar "$JAR" \
  --server.address=127.0.0.1 --server.port="$PORT" >>"$LOG_FILE" 2>&1 &

PID=$!
printf '%s\n' "$PID" > "$PID_FILE"
printf '%s\n' "$PORT" > "$PORT_FILE"

if ! wait_ready "$PORT" 60; then
  warn "服务在 30 秒内没有就绪，最近日志："
  tail -n 30 "$LOG_FILE" >&2 || true
  kill "$PID" 2>/dev/null || true
  rm -f "$PID_FILE" "$PORT_FILE"
  exit 1
fi

URL="$(server_url)"
log "已启动：$URL"
log "日志：$LOG_FILE"
log "停止：scripts/stop.sh"

if [ "$NO_OPEN" -eq 0 ]; then
  case "$(uname -s)" in
    Darwin) open "$URL" >/dev/null 2>&1 || true ;;
    Linux)  command -v xdg-open >/dev/null 2>&1 && xdg-open "$URL" >/dev/null 2>&1 || true ;;
  esac
fi
