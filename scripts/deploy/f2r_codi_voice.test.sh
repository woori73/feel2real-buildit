#!/usr/bin/env bash
# scripts/deploy/f2r_codi_voice.sh 의 env 편집·측정 판정 검증(설치·실제 측정은 EC2에서만 돈다).
# 실행: bash scripts/deploy/f2r_codi_voice.test.sh

set -uo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=f2r_codi_voice.sh
source "$SCRIPT_DIR/f2r_codi_voice.sh"

FAILURES=0
assert_eq() {
  if [ "$1" != "$2" ]; then
    echo "FAIL: $3 (expected [$1], got [$2])"
    FAILURES=$((FAILURES + 1))
  else
    echo "ok: $3"
  fi
}

TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT

# given 다른 키와 예전 목소리 설정이 있는 env
ENV="$TMP/env"
printf 'JWT_SECRET=x\nCODI_SUPERTONIC_ENABLED=false\nCODI_SUPERTONIC_COMMAND=old\nCODI_VOICE_DEMO_MODE=false\n' > "$ENV"
# when 켠다
f2r_codi_voice_env on "$ENV" /opt/f2r-voice/tts
# then 두 줄만 새 값으로 바뀌고 다른 키(시연 모드 포함)는 그대로
assert_eq "JWT_SECRET=x
CODI_VOICE_DEMO_MODE=false
CODI_SUPERTONIC_ENABLED=true
CODI_SUPERTONIC_COMMAND=/opt/f2r-voice/tts" "$(cat "$ENV")" "on writes enabled+command, keeps other keys"

# given 켜진 env / when 끈다 / then 명령 줄은 지우고 false만 남긴다
f2r_codi_voice_env off "$ENV" ""
assert_eq "JWT_SECRET=x
CODI_VOICE_DEMO_MODE=false
CODI_SUPERTONIC_ENABLED=false" "$(cat "$ENV")" "off removes command and disables"

# given 모르는 모드 / when 적용 / then 실패하고 파일은 지운 두 줄 외 그대로
f2r_codi_voice_env maybe "$ENV" ""
assert_eq "1" "$?" "unknown mode returns 1"

# given 측정값 / when 판정 / then 합격선대로
f2r_codi_voice_measure_ok 600000 2000000; assert_eq "0" "$?" "small rss with spare memory passes"
f2r_codi_voice_measure_ok 1600000 4000000; assert_eq "1" "$?" "rss over limit fails"
f2r_codi_voice_measure_ok 600000 900000; assert_eq "1" "$?" "too little spare memory fails"
f2r_codi_voice_measure_ok "" 2000000; assert_eq "1" "$?" "missing rss fails"

# given time -v 출력 / when 값 꺼내기 / then 콜론 뒤 값
printf '\tMaximum resident set size (kbytes): 512000\n\tElapsed (wall clock) time (h:mm:ss or m:ss): 0:02.31\n' > "$TMP/time.txt"
assert_eq "512000" "$(f2r_codi_voice_time_field "Maximum resident set size" "$TMP/time.txt")" "parse max rss"
assert_eq "0:02.31" "$(f2r_codi_voice_time_field "Elapsed (wall clock)" "$TMP/time.txt")" "parse wall clock"

if [ "$FAILURES" -gt 0 ]; then
  echo "$FAILURES failure(s)"
  exit 1
fi
echo "all codi voice deploy tests passed"
