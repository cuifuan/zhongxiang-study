#!/usr/bin/env bash
# 首次安装：检查 Java、建立目录、放入程序与题库、生成令牌密钥，然后启动。
# 用法：scripts/install.sh --bank <question-bank.db> [--jar <jar>] [--dir <安装目录>] [--no-start]
# 题库不随程序发布；已有题库时只校验不覆盖。
#
# 不修改系统环境变量、不安装 Java、不覆盖已存在的题库或个人数据。

set -euo pipefail

# 先取 --dir，再加载公共变量（lib.sh 用 ZX_INSTALL_DIR 决定安装根）。
PREV=""
for arg in "$@"; do
  if [ "$PREV" = "--dir" ]; then
    export ZX_INSTALL_DIR="$arg"
  fi
  PREV="$arg"
done
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=lib.sh
. "$SCRIPT_DIR/lib.sh"

JAR_SOURCE=""
BANK_INPUT=""
NO_START=0
while [ $# -gt 0 ]; do
  case "$1" in
    --jar) shift; JAR_SOURCE="${1:-}" ;;
    --bank) shift; BANK_INPUT="${1:-}" ;;
    --dir) shift ;;
    --no-start) NO_START=1 ;;
    *) die "未知参数：$1" ;;
  esac
  shift
done

JAVA="$(find_java)" || die "未找到 Java 17+。请安装 LTS JDK（如 Temurin 17/21），或设置 ZX_JAVA_HOME；本脚本不会修改全局 Java 配置。"

if pid="$(running_pid)"; then
  die "服务正在运行（PID ${pid}）。请先执行 scripts/stop.sh 再安装/覆盖程序。"
fi

ensure_layout

if [ -z "$JAR_SOURCE" ]; then
  JAR_SOURCE="$(ls -1 "$INSTALL_DIR"/zhongxiang-java-*.jar "$APP_HOME"/*.jar 2>/dev/null | head -1 || true)"
fi
[ -n "$JAR_SOURCE" ] && [ -f "$JAR_SOURCE" ] || die "没有找到程序 JAR。请用 --jar 指定，或把 zhongxiang-java-*.jar 放在安装目录下。"
JAR_LISTING="$(unzip -l "$JAR_SOURCE" 2>/dev/null || true)"
case "$JAR_LISTING" in *BOOT-INF/classes/*) ;; *) die "不是可用的 Spring Boot 程序包：$JAR_SOURCE" ;; esac

# 题库不随程序发布：数据目录里没有题库时，必须由 --bank 或安装包 bank/ 目录提供。
if [ ! -f "$DATA_DIR/question-bank.db" ]; then
  if [ -z "$BANK_INPUT" ] && [ -f "$INSTALL_DIR/bank/question-bank.db" ]; then
    BANK_INPUT="$INSTALL_DIR/bank/question-bank.db"
  fi
  [ -n "$BANK_INPUT" ] && [ -f "$BANK_INPUT" ] \
    || die "缺少题库文件。请用 --bank <question-bank.db> 指定，或把题库放到 $INSTALL_DIR/bank/question-bank.db。"
fi

SOURCE_ABS="$(cd "$(dirname "$JAR_SOURCE")" && pwd)/$(basename "$JAR_SOURCE")"
if [ "$SOURCE_ABS" != "$JAR" ]; then
  TMP_JAR="$APP_HOME/.zhongxiang-java.new.jar"
  cp "$SOURCE_ABS" "$TMP_JAR"
  mv -f "$TMP_JAR" "$JAR"
  log "已放入程序：${JAR}（$(file_sha256 "$JAR")）"
else
  log "程序已在安装目录：$JAR"
fi

# 题库只做“缺失时补齐”，绝不覆盖数据目录里已有的文件。
if [ -f "$DATA_DIR/question-bank.db" ]; then
  log "检测到已有题库，保持不动：$DATA_DIR/question-bank.db"
else
  cp "$BANK_INPUT" "$DATA_DIR/question-bank.db"
  log "已放入题库：$DATA_DIR/question-bank.db（sha256 $(file_sha256 "$DATA_DIR/question-bank.db")）"
fi

ensure_secret
log "Java：$(java_version_text "$JAVA")"
log "安装目录：$INSTALL_DIR"
log "数据目录：$DATA_DIR"
log "备份目录：$BACKUP_DIR"

if [ "$NO_START" -eq 1 ]; then
  log "已跳过启动。需要时执行：scripts/start.sh"
  exit 0
fi

"$SCRIPT_DIR/start.sh"
