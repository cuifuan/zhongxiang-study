#!/usr/bin/env bash
# 更新程序：校验新 JAR → 展示版本差异 → 人工确认 → 备份 → 停服 → 换包 → 启动校验 → 失败回滚。
# 只替换 app/zhongxiang-java.jar，绝不改动数据目录里的 question-bank.db 与 personal-data.db。
# 用法：scripts/update.sh <新JAR路径> [--sha256 <期望值>]
#
# 安全约束：
#   * 必须在真实终端里人工输入 YES，脚本不提供跳过确认的参数；
#   * 不接受目录、符号链接以外的冒名文件；JAR 内部必须含 BOOT-INF/classes；
#   * 启动失败或版本对不上时自动恢复旧 JAR 并重启。

set -euo pipefail
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=lib.sh
. "$SCRIPT_DIR/lib.sh"

NEW_JAR="${1:-}"
EXPECTED_SHA=""
if [ "${2:-}" = "--sha256" ]; then
  EXPECTED_SHA="${3:-}"
fi
[ -n "$NEW_JAR" ] || die "用法：scripts/update.sh <新JAR路径> [--sha256 <期望值>]"
[ -f "$NEW_JAR" ] || die "找不到新 JAR：$NEW_JAR"
NEW_JAR="$(cd "$(dirname "$NEW_JAR")" && pwd)/$(basename "$NEW_JAR")"

ensure_layout
[ -f "$JAR" ] || die "当前安装不完整：找不到 $JAR，请先运行 scripts/install.sh。"

NEW_SHA="$(file_sha256 "$NEW_JAR")"
if [ -n "$EXPECTED_SHA" ] && [ "$NEW_SHA" != "$EXPECTED_SHA" ]; then
  die "SHA-256 不匹配：期望 $EXPECTED_SHA，实际 $NEW_SHA"
fi
JAR_LISTING="$(unzip -l "$NEW_JAR" 2>/dev/null || true)"
case "$JAR_LISTING" in
  *BOOT-INF/classes/*) ;;
  *) die "不是可用的 Spring Boot 程序包：$NEW_JAR" ;;
esac

jar_version() {
  unzip -p "$1" META-INF/MANIFEST.MF 2>/dev/null \
    | tr -d '\r' | awk -F': ' '/^Implementation-Version:/{print $2; exit}'
}
OLD_VERSION="$(jar_version "$JAR" || true)"
NEW_VERSION="$(jar_version "$NEW_JAR" || true)"
CURRENT_URL="$(server_url)"

log "更新计划"
log "  当前版本：${OLD_VERSION:-未知}（${JAR}）"
log "  新版本：  ${NEW_VERSION:-未知}"
log "  新文件：  $NEW_JAR"
log "  SHA-256： $NEW_SHA"
log "  数据目录：${DATA_DIR}（本次不修改题库与个人数据）"
log ""

[ -t 0 ] || die "更新需要人工确认。请在终端里运行本脚本并输入 YES。"
printf '确认更新？输入 YES 继续，其他任意输入取消：'
read -r answer
[ "$answer" = "YES" ] || die "已取消，未做任何修改。"

"$SCRIPT_DIR/backup.sh"
BACKUP_PATH="$(ls -1dt "$BACKUP_DIR"/*/ 2>/dev/null | head -1)"
log "更新前备份：$BACKUP_PATH"

"$SCRIPT_DIR/stop.sh" || die "停止旧服务失败，未替换程序。"

SAVED_OLD="$PREVIOUS_DIR/zhongxiang-java-${OLD_VERSION:-unknown}-$(date +%Y%m%d-%H%M%S).jar"
cp -p "$JAR" "$SAVED_OLD"

TMP_JAR="$APP_HOME/.zhongxiang-java.new.jar"
cp "$NEW_JAR" "$TMP_JAR"
mv -f "$TMP_JAR" "$JAR"

rollback() {
  warn "正在回滚到旧程序…"
  cp -p "$SAVED_OLD" "$JAR"
  if "$SCRIPT_DIR/start.sh" --no-open; then
    warn "已回滚并恢复旧服务：$(server_url)"
  else
    warn "回滚后仍无法启动，请查看日志：$LOG_FILE"
  fi
  exit 1
}

if ! "$SCRIPT_DIR/start.sh" --no-open; then
  warn "新版本启动失败。"
  rollback
fi

RUNNING_VERSION="$(
  curl -fsS --max-time 3 "$(server_url | sed 's:/$::')/api/system/version" 2>/dev/null \
    | sed -n 's/.*"programVersion":"\([^"]*\)".*/\1/p' || true
)"
if [ -n "$NEW_VERSION" ] && [ "$RUNNING_VERSION" != "$NEW_VERSION" ]; then
  warn "运行版本（${RUNNING_VERSION:-未知}）与新包版本（${NEW_VERSION}）不一致。"
  rollback
fi

log ""
log "更新完成：${OLD_VERSION:-未知} → ${RUNNING_VERSION:-$NEW_VERSION}"
log "旧程序留存：$SAVED_OLD"
log "题库与个人数据未被替换；如需还原数据，使用 $BACKUP_PATH 并先停止服务。"
