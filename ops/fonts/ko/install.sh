#!/usr/bin/env bash
# 한글 오픈소스 글꼴(OFL-1.1)을 내려받아 sha256 확인 후 사용자 글꼴 폴더에 설치한다.
# 사용: bash ops/fonts/ko/install.sh [설치폴더]   (기본: ~/.local/share/fonts/f2r-ko)
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
dest="${1:-$HOME/.local/share/fonts/f2r-ko}"
work="$(mktemp -d)"; trap 'rm -rf "$work"' EXIT
mkdir -p "$dest"
installed=0
while IFS=$'\t' read -r sha file url license; do
  [[ -z "$sha" || "$sha" == \#* ]] && continue
  if [[ "$file" != *.zip && -f "$dest/$file" ]] && echo "$sha  $dest/$file" | sha256sum -c --status; then
    installed=$((installed+1)); continue
  fi
  curl -sSfL --retry 3 -o "$work/$file" "$url"
  echo "$sha  $work/$file" | sha256sum -c --status || { echo "체크섬 불일치: $file" >&2; exit 1; }
  case "$file" in
    Pretendard-*.zip) unzip -qjo "$work/$file" 'public/static/Pretendard-*.otf' -d "$dest" ;;
    D2Coding-*.zip)   unzip -qjo "$work/$file" 'D2Coding/*.ttf' -d "$dest" ;;
    *.zip)            echo "알 수 없는 묶음: $file" >&2; exit 1 ;;
    *)                cp "$work/$file" "$dest/$file" ;;
  esac
  installed=$((installed+1))
done < "$here/fonts.tsv"
command -v fc-cache >/dev/null && fc-cache -f "$dest" >/dev/null
echo "설치 완료: 항목 ${installed}개 → $dest"
