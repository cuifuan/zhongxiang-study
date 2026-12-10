#!/usr/bin/env bash
# 生成可分发压缩包：先构建前端与后端，再把运行所需文件装进 releases/。
# 题库不进入发布包。
# 用法：scripts/release.sh [--skip-build]

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
VUE_DIR="$ROOT/zhongxiang-study-vue"
JAVA_DIR="$ROOT/zhongxiang-java"
JAR="$JAVA_DIR/target/zhongxiang-java-1.0.0.jar"
OUT_DIR="$ROOT/releases"
SKIP_BUILD=0

for arg in "$@"; do
  case "$arg" in
    --skip-build) SKIP_BUILD=1 ;;
    *) printf '未知参数：%s\n' "$arg" >&2; exit 1 ;;
  esac
done

command -v zip >/dev/null 2>&1 || { printf '需要 zip 命令才能打包。\n' >&2; exit 1; }
command -v shasum >/dev/null 2>&1 || command -v sha256sum >/dev/null 2>&1 \
  || { printf '需要 shasum 或 sha256sum 才能计算校验值。\n' >&2; exit 1; }

if [ "$SKIP_BUILD" -eq 0 ]; then
  printf '构建前端…\n'
  ( cd "$VUE_DIR" && npm run build >/dev/null )
  printf '构建后端…\n'
  ( cd "$JAVA_DIR" && mvn -q -DskipTests clean package )
fi

[ -f "$JAR" ] || { printf '找不到 JAR：%s\n' "$JAR" >&2; exit 1; }

VERSION="$(unzip -p "$JAR" META-INF/MANIFEST.MF 2>/dev/null \
  | tr -d '\r' | awk -F': ' '/^Implementation-Version:/{print $2; exit}')"
VERSION="${VERSION:-1.0.0}"
NAME="zhongxiang-study-$VERSION"
STAGE="$(mktemp -d)"
trap 'rm -rf "$STAGE"' EXIT

mkdir -p "$STAGE/$NAME/app" "$STAGE/$NAME/bank" "$STAGE/$NAME/docs" "$STAGE/$NAME/scripts"
cp "$JAR" "$STAGE/$NAME/app/zhongxiang-java.jar"
cp "$ROOT/README.md" "$ROOT/LICENSE" "$ROOT/NOTICE" "$STAGE/$NAME/"
cp "$ROOT/docs/AI_INSTALL_GUIDE.md" "$ROOT/docs/AI_UPDATE_GUIDE.md" \
   "$ROOT/docs/DATA_SCHEMA.md" "$STAGE/$NAME/docs/"
for script in lib.sh install.sh start.sh stop.sh backup.sh restore.sh update.sh; do
  cp "$ROOT/scripts/$script" "$STAGE/$NAME/scripts/"
done
chmod +x "$STAGE/$NAME/scripts/"*.sh

cat > "$STAGE/$NAME/bank/README.txt" <<'TXT'
题库不随程序发布。首次安装前，请把 question-bank.db 放到本目录，
或执行 scripts/install.sh --bank <question-bank.db>。
程序更新只替换 app/ 里的 JAR，不会覆盖题库。
TXT

mkdir -p "$OUT_DIR"
ZIP="$OUT_DIR/$NAME.zip"
rm -f "$ZIP"
( cd "$STAGE" && zip -qr "$ZIP" "$NAME" )

if command -v shasum >/dev/null 2>&1; then
  SHA="$(shasum -a 256 "$ZIP" | awk '{print $1}')"
else
  SHA="$(sha256sum "$ZIP" | awk '{print $1}')"
fi
printf '%s  %s\n' "$SHA" "$NAME.zip" > "$ZIP.sha256"
printf '{"version":"%s","file":"%s","sha256":"%s","builtAt":"%s"}\n' \
  "$VERSION" "$NAME.zip" "$SHA" "$(date -u +%Y-%m-%dT%H:%M:%SZ)" > "$ZIP.json"

printf '已生成：%s\n' "$ZIP"
printf 'SHA-256：%s\n' "$SHA"
