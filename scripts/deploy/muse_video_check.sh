#!/usr/bin/env bash
# 서버의 Meta 열쇠로 뮤즈 비디오 2를 부를 수 있는지 본다. 열쇠 값은 출력하지 않는다.
#   인자 없음: 쓸 수 있는 모델 이름만 본다(무료).  MAKE-4S: 세로 4초 영상 한 편을 만든다(유료, 약 0.32달러).
set -uo pipefail
[ -r "${F2R_ENV_FILE:-/etc/f2r/env}" ] && { set -a; . "${F2R_ENV_FILE:-/etc/f2r/env}"; set +a; }
echo "luna=${SITEWIDE_LUNA_ENABLED:-false}"
KEY="${META_JIPJIGI_API_KEY:-${META_VISION_API_KEY:-}}"
[ -n "$KEY" ] || { echo "key=no"; exit 1; }
echo "key=yes"
API=https://api.meta.ai/v1; T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
# 열쇠가 프로세스 목록에 보이지 않게 설정 파일로 넘긴다.
(umask 077; printf 'header = "Authorization: Bearer %s"\n' "$KEY" > "$T/auth")
call() { curl -sS -K "$T/auth" -m 60 -o "$T/out" -w '%{http_code}' "$@"; }
pick() { python3 -c 'import json,sys
d=json.load(open(sys.argv[1]))
for k in sys.argv[2].split("."): d=d.get(k) if isinstance(d,dict) else None
print("" if d is None else d)' "$T/out" "$1" 2>/dev/null; }

if [ "${1:-}" != MAKE-4S ]; then
  echo "models_http=$(call "$API/models")"
  python3 -c 'import json,sys
d=json.load(open(sys.argv[1])); print("models="+" ".join(sorted(m.get("id","") for m in d.get("data",[]))))' "$T/out" 2>/dev/null || echo "models=읽지 못함"
  exit 0
fi

code=$(call -X POST "$API/videos" -H 'Content-Type: application/json' -d '{"model":"muse-video-2.0","duration":4,"ratio":"9:16","prompt":"Empty bright Korean classroom in the morning, sunlight through the window, an open book on a wooden desk, slow camera push-in, realistic, no people, no text, no letters, blank walls"}')
id=$(pick id); echo "create_http=$code id=$id $(pick error.message)"
[ -n "$id" ] || exit 1
start=$(date +%s)
for _ in $(seq "${POLL_TRIES:-28}"); do
  sleep "${POLL_SECONDS:-15}"; call "$API/videos/$id" > /dev/null; st=$(pick status)
  case "$st" in completed|failed) break;; esac
done
echo "status=$st took=$(( $(date +%s) - start ))s size=$(pick size) seconds=$(pick seconds) $(pick error.code)"
[ "$st" = completed ]
