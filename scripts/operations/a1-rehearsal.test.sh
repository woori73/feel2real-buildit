#!/usr/bin/env bash
# a1-rehearsal.sh 단위 테스트 (given/when/then). systemctl·journalctl·curl·ss·sleep을 가짜로 바꿔 전체 흐름까지 본다.
set -u
cd "$(dirname "$0")" || exit 1
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
export A1_UNIT_DIR="$T/run" A1_SOAK_SECS=20 A1_START_TRIES=3 A1_BASE_SECS=1
# shellcheck source=a1-rehearsal.sh
source ./a1-rehearsal.sh
fail=0
check() { if [ "$2" = "$3" ]; then echo "PASS  $1"; else echo "FAIL  $1"; echo "  expected: $2"; echo "  actual:   $3"; fail=1; fi; }
has() { case "$3" in *"$2"*) echo "PASS  $1" ;; *) echo "FAIL  $1"; echo "  missing: $2"; echo "$3" | sed 's/^/  | /'; fail=1 ;; esac; }

# given 응답 네 개 중 하나가 502 / when 요약 / then 건수·오류·중간값·최댓값
printf '200 0.10\n200 0.30\n502 0.20\n200 0.40\n' > "$T/w"
check "watch summary" "n=4 bad=1 median=0.20 max=0.40" "$(watch_summary "$T/w")"
# given 빈 기록 / when 요약 / then 0
: > "$T/e"; check "empty watch" "n=0 bad=0" "$(watch_summary "$T/e")"

mkdir -p "$T/etc" "$T/run"
printf '[Service]\nUser=ec2-user\nExecStart=/usr/bin/java -Xmx2048m -jar /home/ec2-user/app.jar\nRestart=always\n' > "$T/etc/f2r-app.service"
printf '[Service]\nLoadCredential=k:/etc/k\n' > "$T/etc/k.conf"
GREEN_LOG=""; BLUE_LOG='x [server-lead] 예약 작업을 이 서버가 맡습니다'; BLUE_PID=11; PORT_USED=0; CONN=18; MEM=4700; BLUE_CODE=200
systemctl() {
  case "$1" in
    show)
      local unit="$2" key="$4"
      case "$unit:$key" in
        f2r-app.service:FragmentPath) echo "$T/etc/f2r-app.service" ;;
        f2r-app.service:DropInPaths) echo "$T/etc/k.conf" ;;
        f2r-app.service:MainPID) echo "$BLUE_PID" ;;
        *:InvocationID) echo "id-$unit" ;;
        *:ActiveEnterTimestamp) echo "2026-01-01 00:00:00 UTC" ;;
        f2r-app-green.service:ActiveState) cat "$T/green" 2>/dev/null || echo inactive ;;
        *) echo 1 ;;
      esac ;;
    start) echo active > "$T/green"; cp "$A1_UNIT_DIR/$2.d/zz-rehearsal.conf" "$T/zz"; [ -f "$A1_UNIT_DIR/$2.d/k.conf" ] && touch "$T/dropin" ;;
    stop) echo inactive > "$T/green"; echo stop >> "$T/calls" ;;
    *) : ;;
  esac
}
journalctl() { case "$1" in *green*) printf '%s\n' "$GREEN_LOG" ;; *) printf '%s\n' "$BLUE_LOG" ;; esac; }
http_code() { echo "$BLUE_CODE"; }
curl() { echo "200 0.010"; }
port_free() { [ "$PORT_USED" = 0 ]; }
# given 소수·정수·빈 값으로 답하는 DB / when 접속 수를 읽으면 / then 정수나 빈 값이다
for v in 12.0:12 18:18 None:; do printf 'def database():\n    return {"app_connections": %s}\n' "${v%%:*}" > "$T/pre.py"; check "db connections ${v%%:*}" "${v#*:}" "$(A1_PRECHECK_PY="$T/pre.py" db_connections)"; done
db_connections() { echo "$CONN"; }
available_mb() { echo "$MEM"; }
REAL_SLEEP=$(command -v sleep); sleep() { "$REAL_SLEEP" 0.05; }

# given 스프링 형식 오류 두 줄 / when 집계 / then 문장 없이 로거 이름과 건수만
GREEN_LOG=$'2026-12-29T10:00:00.1Z ERROR 9 --- [app] [main] c.x.Svc : secret text\n2026-12-29T10:00:00.2Z ERROR 9 --- [app] [main] c.x.Svc : more\n2026-12-29T10:00:00.3Z  INFO 9 --- [app] [main] c.x.Svc : ok'
check "error loggers" "2 c.x.Svc" "$(error_loggers f2r-app-green.service | sed 's/^ *//')"
GREEN_LOG=""

# given 조건이 어긋난 서버 / when 사전 확인 / then 켜지 않는다
BLUE_LOG=""; has "switch off stops" "STOP blue-not-leading" "$(rehearse)"; BLUE_LOG='[server-lead] 예약 작업을 이 서버가 맡습니다'
PORT_USED=1; has "port used stops" "STOP port-8083" "$(rehearse)"; PORT_USED=0
MEM=2000; has "low memory stops" "STOP memory" "$(rehearse)"; MEM=4700
CONN=31; has "db connections stops" "STOP db-connections" "$(rehearse)"; CONN=""; has "unknown db stops" "STOP db-connections" "$(rehearse)"; CONN=18
check "never started" "no" "$([ -e "$T/zz" ] && echo yes || echo no)"

# given 정상 서버 / when 연습 / then 통과하고, 포트·보호 장치가 붙은 유닛으로 켰다가 흔적 없이 지운다
out=$( (rehearse) 2>&1); has "passes" "REHEARSAL PASS" "$out"
has "port and command" "ExecStart=/usr/bin/java -Xmx2048m -jar /home/ec2-user/app.jar --server.port=8083" "$(cat "$T/zz")"
has "auto stop" "RuntimeMaxSec=" "$(cat "$T/zz")"
check "keeps drop-ins" "yes" "$([ -e "$T/dropin" ] && echo yes || echo no)"
check "green stopped" "inactive" "$(cat "$T/green")"
check "unit removed" "" "$(ls "$A1_UNIT_DIR")"

# given 두 번째 앱이 예약 작업까지 맡음 / when 연습 / then 바로 끄고 실패
GREEN_LOG='[server-lead] 예약 작업을 이 서버가 맡습니다'
out=$( (rehearse) 2>&1); rc=$?; has "double lead fails" "FAIL green-took-lead" "$out"; check "exit code" 1 "$rc"
check "stopped after failure" "inactive" "$(cat "$T/green")"; check "unit removed after failure" "" "$(ls "$A1_UNIT_DIR")"
GREEN_LOG=""
# given 연습 중 운영 앱이 502를 냄 / when 연습 / then 실패로 알린다
curl() { echo "502 0.010"; }
has "blue errors fail" "FAIL blue-responses" "$( (rehearse) 2>&1)"
exit $fail
