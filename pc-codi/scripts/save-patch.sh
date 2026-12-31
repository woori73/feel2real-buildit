#!/usr/bin/env bash
# .src에서 고친 것을 패치 파일로 다시 저장한다. 쓰는 법: save-patch.sh [원본 폴더]
set -euo pipefail
here="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
source_dir="${1:-$here/.src}"
commit="$(sed -n 2p "$here/UPSTREAM")"
git -C "$source_dir" add -A -- windows/src
git -C "$source_dir" diff --cached --binary "$commit" -- windows/src > "$here/patches/0001-codi.patch"
wc -l "$here/patches/0001-codi.patch"
