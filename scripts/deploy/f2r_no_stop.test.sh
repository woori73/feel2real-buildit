#!/usr/bin/env bash
# f2r_no_stop.sh 검증. 진짜 nftables로 따로 떨어진 네트워크(unshare -n) 안에서 가짜 앱 두 개를 갈아 끼우며,
# 그동안 손님의 요청이 하나도 실패하지 않는지 본다. systemctl·journalctl만 스텁이다. root가 필요해 없으면 sudo로 다시 실행한다.
#
# 실행: bash scripts/deploy/f2r_no_stop.test.sh
set -uo pipefail
if [ "${F2R_NS_TEST_INSIDE:-}" != 1 ]; then
  [ "$(id -u)" = 0 ] && sudo="" || sudo="sudo -n"
  # shellcheck disable=SC2086
  exec $sudo env F2R_NS_TEST_INSIDE=1 unshare -n bash "$0"
fi
ip link set lo up
# 손님의 접속 번호가 금세 다시 쓰이게 좁힌다: 낡은 접속 기록을 따라 꺼진 앱으로 가는 일이 없는지 본다(2026-12-31 실제로 끊김).
echo "41000 41399" > /proc/sys/net/ipv4/ip_local_port_range

HERE="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
T=$(mktemp -d)
export F2R_NS_UNIT_DIR="$T/run" F2R_NS_DRAIN_DIR="$T/drain" F2R_NS_DRAIN_SECS=20 F2R_NS_MIN_AVAILABLE_MB=1 F2R_NS_MIN_DISK_MB=1
export F2R_HEALTH_DEFAULT_ATTEMPTS=8 F2R_HEALTH_DEFAULT_SLEEP_SECS=1
# shellcheck source=f2r_app_guard.sh
source "$HERE/f2r_app_guard.sh"
F2R_HEALTH_DEFAULT_ATTEMPTS=8; F2R_HEALTH_DEFAULT_SLEEP_SECS=1
# shellcheck source=f2r_no_stop.sh
source "$HERE/f2r_no_stop.sh"

FAILURES=0
check() { if [ "$1" = "$2" ]; then echo "ok: $3"; else echo "FAIL: $3 (expected [$1], got [$2])"; FAILURES=$((FAILURES + 1)); fi; }

mkdir -p "$T/etc/f2r-app.service.d" "$T/run" "$T/pid"
APP="python3 $HERE/testdata/no_stop_app.py app"
printf '[Service]\nExecStart=%s -jar %s\nEnvironmentFile=/x\n' "$APP" "$T/app.jar" > "$T/etc/f2r-app.service"
printf '[Service]\nLoadCredential=a:b\n' > "$T/etc/f2r-app.service.d/key.conf"
unit_files() { if [ "$1" = "$F2R_GREEN" ]; then echo "$T/run/$1" "$T/run/$1.d/zz-no-stop.conf"; else echo "$T/etc/$1"; fi; }
systemctl() {
  local command pid
  case "$1" in
    show) case "$*" in
        *FragmentPath*) echo "$T/etc/f2r-app.service" ;;
        *DropInPaths*) echo "$T/etc/f2r-app.service.d/key.conf" ;;
        *MainPID*) local u; for u in "$@"; do case "$u" in *.service) cat "$T/pid/$u" 2>/dev/null || echo 0 ;; esac; done ;;
        *) echo id ;;
      esac ;;
    start) # shellcheck disable=SC2046
      command=$(cat $(unit_files "$2") | sed -n 's/^ExecStart=\(..*\)$/\1/p' | tail -n 1)
      $command > "$T/$2.log" 2>&1 & echo $! > "$T/pid/$2" ;;
    stop) pid=$(cat "$T/pid/$2" 2>/dev/null) && kill "$pid" 2>/dev/null; wait "$pid" 2>/dev/null; rm -f -- "${T:?}/pid/${2:?}" ;;
    restart) systemctl stop "$2"; systemctl start "$2" ;;
    *) : ;;
  esac
  return 0
}
journalctl() {
  case "$*" in
    *short-iso*) printf '%s\n' '2026-12-30T16:00:01.123456+0900 host java[1]: INFO [server-lead] 예약 작업을 이 서버가 맡습니다' \
      '2026-12-30T16:00:05.000000+0900 host java[1]: INFO WEMADE KIS websocket connected, subscribed' '2026-12-30T16:00:06.000000+0900 host java[1]: 다른 줄' ;;
    *) echo '[server-lead] 예약 작업을 이 서버가 맡습니다' ;;
  esac
}
export F2R_NS_SETTLE_SECONDS=0
jar() { # <파일> <about.json> [마이그레이션 SQL]
  python3 - "$@" <<'PY'
import sys, zipfile
with zipfile.ZipFile(sys.argv[1], "w") as z:
    z.writestr("about.json", sys.argv[2])
    if len(sys.argv) > 3: z.writestr("BOOT-INF/classes/db/migration/V2__x.sql", sys.argv[3])
PY
}
version() { curl -s -m 5 http://127.0.0.1:8080/study; }
clean() { # 끝난 뒤 평소 모습인가
  nft list tables | grep -c f2r_swap; ls "$T/run" "$T/drain" 2>/dev/null | grep -vc ':$\|^$'; ss -ltnH 'sport = :8083' | wc -l; ls "$T" | grep -c next
}
deploy() { # <이름> <기대 rc>
  local rc=0
  rm -f -- "${T:?}/stop"; python3 "$HERE/testdata/no_stop_app.py" guests "$T/guests.json" "$T/stop" & local crowd=$!
  sleep 1
  f2r_no_stop_deploy "$T/app.jar" "$T/new.jar" "$T/app.jar.previous" f2r-app.service > "$T/log" 2>&1 || rc=$?
  sleep 1; : > "$T/stop"; wait "$crowd"
  grep NO-STOP "$T/log"; cat "$T/guests.json"; echo
  check "$2" "$rc" "$1: 결과 코드"
  check "[]" "$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))["bad"])' "$T/guests.json")" "$1: 손님의 요청이 하나도 실패하지 않는다"
  check "0 0 0 0" "$(clean | tr '\n' ' ' | sed 's/ $//')" "$1: 끝나면 접속 규칙·임시 유닛·8083·임시 jar가 남지 않는다"
}

# given: 앞 버전이 8080에서 답하고 있다
jar "$T/app.jar" '{"version":"one"}'; systemctl start f2r-app.service
f2r_wait_for_health http://127.0.0.1:8080/actuator/health 10 1

# when: 새 버전을 멈춤 없이 배포한다 / then: 실패 0, 새 버전이 8080에서 답한다
jar "$T/new.jar" '{"version":"two"}' 'ALTER TABLE a ADD COLUMN b INT NOT NULL DEFAULT 0;'
deploy "정상 배포" 0; check two "$(version)" "정상 배포: 새 버전이 답한다"

# when: 새 버전이 켜지지 않는다 / then: 앞 버전은 한 번도 멈추지 않는다
pid=$(cat "$T/pid/f2r-app.service")
jar "$T/new.jar" '{"version":"bad","dies_on":[8083]}'
deploy "켜지지 않는 새 버전" 1; check "two $pid" "$(version) $(cat "$T/pid/f2r-app.service")" "켜지지 않는 새 버전: 앞 버전이 그대로다"

# then: 예약 작업과 시세 연결이 넘어간 시각만 남는다
check "[NO-STOP] handover 2026-12-30T16:00:01.123456+0900 [server-lead] 예약 작업을 이 서버가 맡습니다
[NO-STOP] handover 2026-12-30T16:00:05.000000+0900 WEMADE KIS websocket connected" "$(f2r_ns_handover_report f2r-app.service 0)" "넘어간 시각"

# when: 켜지지만 화면이 열리지 않는다
jar "$T/new.jar" '{"version":"bad","broken":["/student"]}'
deploy "화면이 깨진 새 버전" 1; check "two $pid" "$(version) $(cat "$T/pid/f2r-app.service")" "화면이 깨진 새 버전: 앞 버전이 그대로다"

# when: 8083에서는 켜졌는데 8080에서 켜지지 않는다 / then: 앞 버전 jar로 돌아오고 그동안 8083이 답한다
jar "$T/new.jar" '{"version":"three","dies_on":[8080]}'
deploy "8080에서만 실패" 1; check two "$(version)" "8080에서만 실패: 앞 버전으로 돌아왔다"

# when: 앞 버전이 견디지 못할 DB 변경이다 / then: 아무것도 바꾸지 않고 3
jar "$T/new.jar" '{"version":"four"}' 'ALTER TABLE a DROP COLUMN b;'
deploy "칸을 지우는 DB 변경" 3; check two "$(version)" "칸을 지우는 DB 변경: 건드리지 않는다"
rule() { jar "$T/r.jar" '{}' "$1"; f2r_ns_migrations_ok "$T/app.jar" "$T/r.jar" >/dev/null && echo ok || echo stop; }
check ok "$(rule "CREATE TABLE t (id BIGINT NOT NULL, KEY k (id)); INSERT INTO t VALUES ('DROP; TABLE');")" "새 표는 괜찮다"
check ok "$(rule "ALTER TABLE a ADD COLUMN c VARCHAR(9) NULL COMMENT 'NOT NULL 아님'; -- DROP")" "비워 둘 수 있는 칸은 괜찮다"
check stop "$(rule "ALTER TABLE a ADD COLUMN c INT NOT NULL;")" "기본값 없는 필수 칸은 예전 방식"
check stop "$(rule "RENAME TABLE a TO b;")" "이름 바꾸기는 예전 방식"

# given: 배포가 도중에 끊겨 8083이 답하고 8080은 꺼져 있다 / when: 다음 배포가 시작한다 / then: 8080으로 돌아온다
cp "$T/app.jar" "$T/app-next.jar"
f2r_ns_green_unit f2r-app.service "$T/app.jar" "$T/app-next.jar"; systemctl start "$F2R_GREEN"
f2r_wait_for_health http://127.0.0.1:8083/actuator/health 10 1
f2r_ns_front_table f2r_swap 8080; f2r_ns_front_to_green; systemctl stop f2r-app.service
check 300 "$(for ((i = 0; i < 300; i++)); do f2r_ns_front_is_green && echo; done | wc -l)" "끊긴 배포: 8083이 받는 중인 것을 매번 알아본다"
check two "$(version)" "끊긴 배포: 8083이 답하고 있다"
f2r_ns_recover f2r-app.service > "$T/log" 2>&1; check 0 "$?" "끊긴 배포: 되돌리기"
rm -f -- "${T:?}/app-next.jar"
check "two 0 0 0 0" "$(version) $(clean | tr '\n' ' ' | sed 's/ $//')" "끊긴 배포: 평소 모습으로 돌아왔다"

systemctl stop f2r-app.service
[ "$FAILURES" = 0 ] && { rm -rf -- "${T:?}"; echo "ALL PASS"; exit 0; }
echo "$FAILURES FAILED (log: $T)"; exit 1
