#!/usr/bin/env bash
# 用法：./pack.sh <版本号> <owner>/<repo>
set -euo pipefail
VERSION="${1:?用法: ./pack.sh <版本号> <owner>/<repo>}"
REPO="${2:?用法: ./pack.sh <版本号> <owner>/<repo>}"
cd "$(dirname "$0")"

[ -d engines ] || { echo "缺少 engines/ 目录"; exit 1; }

rm -f local-runtime.zip
( cd engines && zip -qr ../local-runtime.zip . )

if command -v sha256sum >/dev/null 2>&1; then
  SHA=$(sha256sum local-runtime.zip | awk '{print $1}')
else
  SHA=$(shasum -a 256 local-runtime.zip | awk '{print $1}')
fi
SIZE=$(wc -c < local-runtime.zip | tr -d ' ')
URL="https://github.com/${REPO}/releases/download/local-runtime-${VERSION}/local-runtime.zip"

cat > local-runtime.json <<JSON
{
  "version": "${VERSION}",
  "url": "${URL}",
  "sha256": "${SHA}",
  "size": ${SIZE},
  "notes": "本地模式运行环境 ${VERSION}"
}
JSON

echo "生成完成："
echo "  local-runtime.zip  ${SIZE} 字节"
echo "  sha256             ${SHA}"
echo "  local-runtime.json 已写入（记得同时上传到 latest Release）"
