#!/usr/bin/env bash
# 公共变量与函数：被 install/start/stop/backup/update 引用，不单独执行。
# 约定：所有路径都带空格时也安全；不修改用户的全局 Java/Node 配置。

set -euo pipefail

APP_NAME="中项学习中心"
APP_DIR_NAME="ZhongxiangStudy"

LIB_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# 默认把脚本所在目录的上一层当作安装根（发布包解压后即是安装目录）。
DEFAULT_INSTALL_DIR="$(dirname "$LIB_DIR")"
case "$(uname -s)" in
  Darwin) DEFAULT_DATA_DIR="$HOME/Library/Application Support/$APP_DIR_NAME" ;;
  Linux)  DEFAULT_DATA_DIR="${XDG_DATA_HOME:-$HOME/.local/share}/$APP_DIR_NAME" ;;
  *)      DEFAULT_DATA_DIR="$HOME/$APP_DIR_NAME-data" ;;
esac

INSTALL_DIR="${ZX_INSTALL_DIR:-$DEFAULT_INSTALL_DIR}"
DATA_DIR="${ZX_DATA_DIR:-$DEFAULT_DATA_DIR}"
APP_HOME="$INSTALL_DIR/app"
JAR="$APP_HOME/zhongxiang-java.jar"
PREVIOUS_DIR="$APP_HOME/previous"
BANK_SOURCE="$INSTALL_DIR/bank/question-bank.db"
CONFIG_DIR="$INSTALL_DIR/config"
SECRET_ENV="$CONFIG_DIR/secret.env"
RUNTIME_DIR="$INSTALL_DIR/runtime"
BACKUP_DIR="$INSTALL_DIR/backups"
PID_FILE="$RUNTIME_DIR/backend.pid"
PORT_FILE="$RUNTIME_DIR/backend.port"
LOG_FILE="$RUNTIME_DIR/backend.log"
DEFAULT_PORT=8080
PORT_TRIES=50

log()  { printf '%s\n' "$*"; }
warn() { printf '警告：%s\n' "$*" >&2; }
die()  { printf '错误：%s\n' "$*" >&2; exit 1; }

ensure_layout() {
  mkdir -p "$INSTALL_DIR" "$APP_HOME" "$PREVIOUS_DIR" "$CONFIG_DIR" \
           "$RUNTIME_DIR" "$BACKUP_DIR" "$INSTALL_DIR/bank" "$DATA_DIR"
}

file_sha256() {
  if command -v shasum >/dev/null 2>&1; then
    shasum -a 256 "$1" | awk '{print $1}'
  else
    sha256sum "$1" | awk '{print $1}'
  fi
}

# 只认 ZX_JAVA_HOME 或系统 java；不写 ~/.zshrc，也不改 JAVA_HOME。
find_java() {
  local candidate="${ZX_JAVA_HOME:+$ZX_JAVA_HOME/bin/java}"
  candidate="${candidate:-$(command -v java || true)}"
  [ -n "$candidate" ] && [ -x "$candidate" ] || return 1
  local raw major
  raw="$("$candidate" -version 2>&1 | awk -F'"' '/version/{print $2; exit}')"
  [ -n "$raw" ] || return 1
  major="${raw%%.*}"
  case "$major" in
    1) major="$(printf '%s' "$raw" | cut -d. -f2)" ;;
  esac
  case "$major" in
    ''|*[!0-9]*) return 1 ;;
  esac
  [ "$major" -ge 17 ] || return 1
  printf '%s\n' "$candidate"
}

java_version_text() {
  "$1" -version 2>&1 | head -1
}

# 从 8080 起找一个能绑在 127.0.0.1 的端口；找不到就报错。
find_free_port() {
  local start="${1:-$DEFAULT_PORT}"
  python3 - "$start" "$PORT_TRIES" <<'PY'
import socket, sys
start, tries = int(sys.argv[1]), int(sys.argv[2])
for port in range(start, start + tries):
    sock = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    try:
        sock.bind(("127.0.0.1", port))
        print(port)
        break
    except OSError:
        pass
    finally:
        sock.close()
else:
    sys.exit(1)
PY
}

running_pid() {
  [ -f "$PID_FILE" ] || return 1
  local pid
  pid="$(cat "$PID_FILE" 2>/dev/null || true)"
  case "$pid" in ''|*[!0-9]*) return 1 ;; esac
  kill -0 "$pid" 2>/dev/null || return 1
  ps -p "$pid" -o command= 2>/dev/null | grep -q "zhongxiang-java.jar" || return 1
  printf '%s\n' "$pid"
}

load_secret() {
  [ -f "$SECRET_ENV" ] || return 0
  # 只补未设置的值，避免覆盖调用方显式传入的 ZX_JWT_SECRET。
  if [ -z "${ZX_JWT_SECRET:-}" ]; then
    ZX_JWT_SECRET="$(sed -n "s/^ZX_JWT_SECRET='\\(.*\\)'$/\\1/p" "$SECRET_ENV" | head -1)"
  fi
}

ensure_secret() {
  mkdir -p "$CONFIG_DIR"
  if [ -f "$SECRET_ENV" ]; then
    return 0
  fi
  local secret
  secret="$(openssl rand -hex 32 2>/dev/null || od -An -N32 -tx1 /dev/urandom | tr -d ' \n')"
  umask 077
  {
    printf '# 由安装脚本生成，仅本机使用；删除后所有人需重新登录。\n'
    printf "ZX_JWT_SECRET='%s'\n" "$secret"
  } > "$SECRET_ENV"
  chmod 600 "$SECRET_ENV"
  umask 022
  log "已生成登录令牌密钥：$SECRET_ENV"
}

server_url() {
  local port
  port="$(cat "$PORT_FILE" 2>/dev/null || printf '%s' "$DEFAULT_PORT")"
  printf 'http://127.0.0.1:%s/manage/\n' "$port"
}

wait_ready() {
  local port="$1" tries="${2:-40}"
  local url="http://127.0.0.1:$port/manage/api/system/version"
  local i
  for i in $(seq 1 "$tries"); do
    if curl -fsS --max-time 1 "$url" >/dev/null 2>&1; then
      return 0
    fi
    sleep 0.5
  done
  return 1
}
