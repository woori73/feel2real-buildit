#!/usr/bin/env bash
# 코디 얼굴 영상 한 편을 앱용으로 만든다(원본 1080x1920 · 5초 · 캐릭터가 화면 가운데 약간 위).
#   사용: scripts/codi-character-encode.sh <원본.mp4> <모습>
#   모습: hello listening thinking working done approval sorry phone sleep
# 만드는 것(src/main/resources/static/video/codi/character/):
#   <모습>.mp4(원본) · <모습>-480.webm · <모습>-480.mp4(원형 얼굴용 정사각형) · <모습>-480.webp(첫 그림)
# 끝나면 manifest.json 의 그 모습 "file" 을 "<모습>" 으로 바꾸고 codi_chat.html 의 ?v= 를 올린다.
set -euo pipefail
src="${1:?원본 mp4 경로}"; state="${2:?모습 이름}"
case "$state" in hello|listening|thinking|working|done|approval|sorry|phone|sleep) ;; *) echo "모르는 모습: $state" >&2; exit 1;; esac
out="$(cd "$(dirname "$0")/.." && pwd)/src/main/resources/static/video/codi/character"
crop="crop=1040:1040:20:430,scale=480:480:flags=lanczos"
cp "$src" "$out/$state.mp4"
ffmpeg -v error -y -i "$src" -vf "$crop,format=yuv420p" -an -c:v libx264 -profile:v main -crf 26 -preset slow -movflags +faststart "$out/$state-480.mp4"
ffmpeg -v error -y -i "$src" -vf "$crop" -an -c:v libvpx-vp9 -b:v 0 -crf 38 -row-mt 1 "$out/$state-480.webm"
ffmpeg -v error -y -ss 0.5 -i "$src" -frames:v 1 -vf "$crop" -c:v libwebp -quality 82 "$out/$state-480.webp"
ls -la "$out/$state"*
