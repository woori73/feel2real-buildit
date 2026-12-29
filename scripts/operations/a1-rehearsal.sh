#!/usr/bin/env bash
# 멈춤 없는 배포 연습(docs/operations/A1_BLUE_GREEN_DESIGN.md §9). 운영 서버에서 같은 jar로 두 번째 앱(f2r-app-green, 8083)을
# 손님 없이 켰다가 끈다. ALB·보안 그룹·운영 앱(f2r-app)·DB 구조는 건드리지 않는다.
# 두 번째 앱의 유닛은 /run에만 만들고, 이 스크립트가 끊겨도 RuntimeMaxSec이 지나면 systemd가 끈다.
# 비밀값·유닛 원문·로그 원문은 출력하지 않는다(숫자, 상태, 로거 이름만).
# 소싱하면 함수만 정의한다(테스트용). A1_REHEARSAL_RUN=1일 때만 실행한다.
set +x
set -uo pipefail

BLUE=f2r-app.service
GREEN=f2r-app-green.service
UNIT_DIR=${A1_UNIT_DIR:-/run/systemd/system}
GREEN_PORT=8083
SOAK_SECS=${A1_SOAK_SECS:-120}
BASE_SECS=${A1_BASE_SECS:-15}
START_TRIES=${A1_START_TRIES:-60}   # 3초 간격
MIN_AVAILABLE_MB=2500
MAX_DB_CONN_AFTER=40
DB_POOL=10
WATCH_PID=""
WORK=""

prop() { systemctl show "$1" -p "$2" --value 2>/dev/null; }
available_mb() { awk '/^MemAvailable:/{print int($2/1024)}' /proc/meminfo; }
uptime_secs() { local t; t=$(date -d "$(prop "$1" ActiveEnterTimestamp)" +%s 2>/dev/null) || { echo 0; return; }; echo $(( $(date +%s) - t )); }
logs() { journalctl _SYSTEMD_INVOCATION_ID="$(prop "$1" InvocationID)" -o cat --no-pager 2>/dev/null; }
http_code() { curl -s -o /dev/null -m 5 -w '%{http_code}' "$1" 2>/dev/null; }
port_free() { ! ss -ltnH "sport = :$1" | grep -q .; }
# DB가 12.0처럼 소수로 답해도 정수로 낸다
db_connections() {
  python3 -c 'import runpy,sys; v=runpy.run_path(sys.argv[1])["database"]().get("app_connections"); print("" if v is None else int(float(v)))' "$A1_PRECHECK_PY" 2>/dev/null
}

# lead_state <unit> → 마지막 기록 기준 leading | waiting
lead_state() {
  case "$(logs "$1" | grep -a '\[server-lead\] 예약 작업을' | tail -n 1)" in
    *"이 서버가 맡습니다"*) echo leading ;;
    *) echo waiting ;;
  esac
}

# error_loggers <unit> → "건수 로거이름" (문장은 내보내지 않는다)
error_loggers() {
  logs "$1" | grep -aE '^[0-9TZ:.+-]+ +ERROR ' | sed -E 's/^.* --- (\[[^]]*\] *)+([A-Za-z0-9_.$]+) *:.*$/\2/; t; s/.*/unknown/' | sort | uniq -c | sort -rn | head -n 10
}

# watch_summary <file> → 응답 수, 200이 아닌 수, 중간값·가장 느린 응답(초)
watch_summary() {
  sort -k2,2n "$1" | awk '{n++; if ($1!="200") bad++; t[n]=$2} END {if (!n) {print "n=0 bad=0"; exit} printf "n=%d bad=%d median=%s max=%s\n", n, bad, t[int((n+1)/2)], t[n]}'
}

watch_blue() {
  while :; do curl -s -o /dev/null -m 10 -w '%{http_code} %{time_total}\n' http://127.0.0.1:8080/study >> "$1" 2>/dev/null; sleep 1; done
}
stop_watch() { [ -z "$WATCH_PID" ] || { kill "$WATCH_PID" 2>/dev/null; wait "$WATCH_PID" 2>/dev/null; }; WATCH_PID=""; }

# green_unit: 운영 앱 유닛과 추가 설정을 그대로 옮기고 포트·보호 장치만 덧붙인다.
green_unit() {
  local fragment dropins command
  fragment=$(prop "$BLUE" FragmentPath); dropins=$(prop "$BLUE" DropInPaths)
  [ -f "$fragment" ] || return 1
  # shellcheck disable=SC2086 # DropInPaths는 빈칸으로 나뉜 경로 목록
  command=$(cat "$fragment" $dropins | sed -n 's/^ExecStart=\(..*\)$/\1/p' | tail -n 1)
  case "$command" in *" -jar "*) ;; *) return 1 ;; esac
  install -d -m 700 "$UNIT_DIR/$GREEN.d" && install -m 600 "$fragment" "$UNIT_DIR/$GREEN" || return 1
  # shellcheck disable=SC2086
  [ -z "$dropins" ] || install -m 600 $dropins "$UNIT_DIR/$GREEN.d/" || return 1
  printf '%s\n' '[Service]' 'ExecStart=' "ExecStart=$command --server.port=$GREEN_PORT" 'Restart=no' \
    'RuntimeMaxSec=600' 'MemoryMax=2600M' 'OOMScoreAdjust=1000' 'Nice=10' 'CPUWeight=20' > "$UNIT_DIR/$GREEN.d/zz-rehearsal.conf"
}

cleanup() {
  stop_watch
  if [ -e "$UNIT_DIR/$GREEN" ]; then
    systemctl stop "$GREEN" 2>/dev/null
    rm -rf -- "${UNIT_DIR:?}/$GREEN" "${UNIT_DIR:?}/$GREEN.d"
    systemctl daemon-reload
    systemctl reset-failed "$GREEN" 2>/dev/null
  fi
  [ -z "$WORK" ] || rm -rf -- "$WORK"
  WORK=""
  return 0
}

# preflight: 하나라도 어긋나면 켜지 않는다.
preflight() {
  local mem conn up
  [ "$(http_code http://127.0.0.1:8080/actuator/health)" = 200 ] || { echo "STOP blue-unhealthy"; return 1; }
  [ "$(http_code http://127.0.0.1:8080/study)" = 200 ] || { echo "STOP blue-page"; return 1; }
  up=$(uptime_secs "$BLUE"); [ "$up" -ge 180 ] || { echo "STOP blue-just-started uptime=$up"; return 1; }
  [ "$(lead_state "$BLUE")" = leading ] || { echo "STOP blue-not-leading (스위치가 꺼져 있으면 두 앱이 모두 맡는다)"; return 1; }
  port_free "$GREEN_PORT" || { echo "STOP port-$GREEN_PORT-in-use"; return 1; }
  [ ! -e "$UNIT_DIR/$GREEN" ] || { echo "STOP green-unit-exists"; return 1; }
  mem=$(available_mb); [ "$mem" -ge "$MIN_AVAILABLE_MB" ] || { echo "STOP memory available=$mem"; return 1; }
  conn=$(db_connections)
  [[ "$conn" =~ ^[0-9]+$ ]] && [ $((conn + DB_POOL)) -le "$MAX_DB_CONN_AFTER" ] || { echo "STOP db-connections now=${conn:-unknown}"; return 1; }
  echo "PASS preflight blue_uptime=$up available_mb=$mem db_connections=$conn"
}

# wait_green: 켜질 때까지. 꺼졌거나, 운영 앱이 있는데 예약 작업까지 맡으면 곧바로 실패.
wait_green() {
  local i
  for ((i = 1; i <= START_TRIES; i++)); do
    sleep 3
    [ "$(prop "$GREEN" ActiveState)" = active ] || { echo "FAIL green-exited"; return 1; }
    [ "$(lead_state "$GREEN")" = waiting ] || { echo "FAIL green-took-lead"; return 1; }
    [ "$(http_code "http://127.0.0.1:$GREEN_PORT/actuator/health")" = 200 ] && { echo "green up after $((i * 3))s"; return 0; }
  done
  echo "FAIL green-start-timeout"; return 1
}

rehearse() {
  local pid mem low conn high i rc=0
  preflight || return 1
  pid=$(prop "$BLUE" MainPID)
  WORK=$(mktemp -d); trap cleanup EXIT; trap 'exit 1' TERM INT HUP
  watch_blue "$WORK/before" & WATCH_PID=$!; sleep "$BASE_SECS"; stop_watch
  watch_blue "$WORK/during" & WATCH_PID=$!
  if green_unit && systemctl daemon-reload && systemctl start "$GREEN" && wait_green; then
    low=$(available_mb); high=0
    for ((i = 0; i < SOAK_SECS; i += 10)); do
      sleep 10
      mem=$(available_mb); [ "$mem" -ge "$low" ] || low=$mem
      conn=$(db_connections); [ "${conn:-0}" -le "$high" ] || high=$conn
      [ "$(lead_state "$GREEN")" = waiting ] && [ "$(lead_state "$BLUE")" = leading ] || { echo "FAIL lead-changed"; rc=1; break; }
      [ "$mem" -ge 800 ] || { echo "FAIL memory-low available=$mem"; rc=1; break; }
    done
    echo "both: lowest_available_mb=$low highest_db_connections=$high blue_memory=$(prop "$BLUE" MemoryCurrent) green_memory=$(prop "$GREEN" MemoryCurrent)"
    echo "both: green_pages study=$(http_code "http://127.0.0.1:$GREEN_PORT/study") student=$(http_code "http://127.0.0.1:$GREEN_PORT/student") lead blue=$(lead_state "$BLUE") green=$(lead_state "$GREEN")"
  else
    echo "FAIL green-start"; rc=1
  fi
  echo "green errors by logger:"; error_loggers "$GREEN"
  systemctl stop "$GREEN"; sleep 10; stop_watch
  echo "blue before: $(watch_summary "$WORK/before")"
  echo "blue during: $(watch_summary "$WORK/during")"
  watch_summary "$WORK/during" | grep -q ' bad=0 ' || { echo "FAIL blue-responses"; rc=1; }
  cleanup
  [ "$(prop "$BLUE" MainPID)" = "$pid" ] && [ "$(http_code http://127.0.0.1:8080/actuator/health)" = 200 ] || { echo "FAIL blue-changed"; rc=1; }
  port_free "$GREEN_PORT" || { echo "FAIL port-still-open"; rc=1; }
  echo "after: available_mb=$(available_mb) db_connections=$(db_connections) lead blue=$(lead_state "$BLUE")"
  [ "$rc" = 0 ] && echo "REHEARSAL PASS" || echo "REHEARSAL FAIL"
  return "$rc"
}

if [ "${A1_REHEARSAL_RUN:-}" = 1 ]; then rehearse; exit $?; fi
