#!/usr/bin/env bash
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); d=$(mktemp -d); trap 'rm -rf "$d"' EXIT; mkdir "$d/bin"
printf 'META_JIPJIGI_API_KEY=secret-value\n' > "$d/env"; : > "$d/empty"
cat > "$d/bin/curl" <<'F'
#!/usr/bin/env bash
echo "$*" >> "$FAKE_LOG"; while [ $# -gt 0 ]; do [ "$1" = -o ] && o=$2; case "$1" in https*) u=$1;; esac; shift; done
case "$u" in */models) echo '{"data":[{"id":"muse-video-2.0"}]}' > "$o";; */videos) echo '{"id":"v1","status":"queued"}' > "$o";; *) echo "{\"status\":\"$FAKE_STATUS\",\"seconds\":\"4\"}" > "$o";; esac; printf 200
F
chmod +x "$d/bin/curl"
run() { PATH="$d/bin:$PATH" FAKE_LOG="$d/log" FAKE_STATUS="${ST:-completed}" POLL_SECONDS=0 F2R_ENV_FILE="$1" env -u META_JIPJIGI_API_KEY -u META_VISION_API_KEY bash "$here/muse_video_check.sh" "${@:2}"; }

# given 열쇠가 있고 / when 인자 없이 부르면 / then 모델만 보고 영상은 만들지 않는다
out=$(run "$d/env"); grep -q 'models=muse-video-2.0' <<< "$out"; ! grep -q '/videos' "$d/log"
# given 승인 문구 / when 만들면 / then 완성 여부와 초가 나오고 열쇠는 어디에도 없다
out=$(run "$d/env" MAKE-4S); grep -q 'status=completed.*seconds=4' <<< "$out"; ! grep -q secret-value <<< "$out"; ! grep -q secret-value "$d/log"
[ "$(grep -c 'POST' "$d/log")" = 1 ]
# given 만들기 실패 / then 실패로 끝난다
if ST=failed run "$d/env" MAKE-4S > /dev/null; then exit 1; fi
# given 열쇠 없음 / then 부르지 않고 끝난다
: > "$d/log"; if run "$d/empty" > /dev/null; then exit 1; fi; [ ! -s "$d/log" ]
echo ok
