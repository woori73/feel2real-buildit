#!/usr/bin/env bash
# 고정된 원본을 받아 코디 패치를 얹는다. 쓰는 법: prepare.sh [받을 폴더]
set -euo pipefail
here="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
target="${1:-$here/.src}"
{ read -r url; read -r commit; } < "$here/UPSTREAM"
if [ -e "$target" ]; then
  echo "이미 있는 폴더라서 멈춥니다: $target" >&2
  exit 1
fi
git init -q "$target"
git -C "$target" config core.autocrlf false
git -C "$target" fetch -q --depth 1 "$url" "$commit"
git -C "$target" checkout -q --detach FETCH_HEAD
test "$(git -C "$target" rev-parse HEAD)" = "$commit"
git -C "$target" apply --index --whitespace=nowarn "$here"/patches/*.patch
cp "$here/LICENSE-BENSON" "$target/windows/LICENSE-BENSON.txt"
echo "준비됨: $target"
