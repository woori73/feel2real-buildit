#!/usr/bin/env bash
# 멈춤 없는 배포(docs/operations/A1_BLUE_GREEN_DESIGN.md §10).
#
# 새 앱을 8083에 먼저 켜고, 다 켜진 뒤 8080으로 오는 새 접속을 서버 안에서 8083으로 돌린다. 그동안 원래 앱(8080)을
# 새 버전으로 다시 켜고, 접속을 8080으로 되돌린 다음 8083을 끈다. 끝나면 f2r-app 하나가 8080에 있는 평소 모습 그대로다.
# ALB·보안 그룹·AWS 권한은 바꾸지 않는다.
#
# 소싱용이다(최상위 실행 없음). f2r_app_guard.sh 뒤에 붙인다: deploy-ec2.yml과 f2r_no_stop.test.sh가 같은 소스를 쓴다.

F2R_GREEN=f2r-app-green.service
F2R_BLUE_PORT=8080
F2R_GREEN_PORT=8083
F2R_NS_UNIT_DIR=${F2R_NS_UNIT_DIR:-/run/systemd/system}
F2R_NS_DRAIN_DIR=${F2R_NS_DRAIN_DIR:-/run/f2r-drain}   # 앱이 1초마다 본다(infrastructure/lead/Draining)
F2R_NS_DRAIN_SECS=${F2R_NS_DRAIN_SECS:-300}            # 가장 긴 응답(280초)이 끝날 시간
F2R_NS_MIN_AVAILABLE_MB=${F2R_NS_MIN_AVAILABLE_MB:-2500}
F2R_NS_MIN_DISK_MB=${F2R_NS_MIN_DISK_MB:-1500}
F2R_NS_LOOSE=/proc/sys/net/netfilter/nf_conntrack_tcp_loose
F2R_NS_WATCH_PID=""

# 127.0.0.2로 부르면 돌려놓은 상태에서도 8080 앱에 바로 닿는다(아래 규칙이 그 주소만 뺀다).
f2r_ns_blue_url() { echo "http://127.0.0.2:${F2R_BLUE_PORT}$1"; }
f2r_ns_green_url() { echo "http://127.0.0.1:${F2R_GREEN_PORT}$1"; }
f2r_ns_front_url() { echo "http://127.0.0.1:${F2R_BLUE_PORT}$1"; }

f2r_ns__prop() { systemctl show "$1" -p "$2" --value 2>/dev/null; }
f2r_ns__available_mb() { awk '/^MemAvailable:/{print int($2/1024)}' /proc/meminfo; }
f2r_ns__disk_mb() { df -Pm "$1" | awk 'NR==2{print $4}'; }
f2r_ns__leading() {
  journalctl _SYSTEMD_INVOCATION_ID="$(f2r_ns__prop "$1" InvocationID)" -o cat --no-pager 2>/dev/null \
    | grep -a '\[server-lead\] 예약 작업을' | tail -n 1 | grep -q '이 서버가 맡습니다'
}
f2r_ns__connections() { ss -Htn state established "sport = :$1" | wc -l; }

# ── 접속 돌리기 ──────────────────────────────────────────────────────────────
# SYN(새 접속)에만 적용한다: 이미 붙어 있는 접속은 원래 앱이 끝까지 답한다. 되돌릴 때 규칙만 비우고 표는 남긴다 —
# 표나 마지막 redirect를 지우면 8083에 붙어 있던 접속이 끊기므로, 쓰이지 않는 redirect(포트 1)를 하나 남겨 둔다.
#
# 표가 없는 동안 서버의 접속 기록(conntrack)은 멈춘 채 남는다. 같은 손님 포트가 다시 오면 그 낡은 기록을 따라 꺼진 앱으로
# 가므로, 표를 만들기 전에 지운다. 표를 만드는 순간 이미 붙어 있던 접속도 기록하지 않는다(tcp_loose=0) — 기록이 없으면
# 원래 앱에 그대로 닿는다.
f2r_ns_forget() { # <포트…>
  local port
  for port in "$@"; do conntrack -D -p tcp --orig-port-dst "$port" >/dev/null 2>&1; done
  return 0
}
f2r_ns_loose() { [ ! -e "$F2R_NS_LOOSE" ] || echo "$1" > "$F2R_NS_LOOSE"; }
f2r_ns_front_table() { # <표 이름> <받는 포트>
  local keep='ip daddr 127.0.0.3 tcp dport 1 redirect to :1'
  f2r_ns_forget "$2" "$F2R_BLUE_PORT" "$F2R_GREEN_PORT"
  f2r_ns_loose 0
  nft -f - <<NFT
table ip $1
delete table ip $1
table ip $1 {
  chain to { }
  chain local { type nat hook output priority -100;
    tcp dport $2 tcp flags & (syn|ack) == syn jump to
    $keep
  }
  chain outside { type nat hook prerouting priority -100;
    tcp dport $2 tcp flags & (syn|ack) == syn jump to
    $keep
  }
}
NFT
}
# local은 이 서버 안(127.0.0.1)에서 부르는 것만, 다른 서버로 나가는 8080 접속은 건드리지 않는다.
f2r_ns_front_to_green() { nft add rule ip f2r_swap to fib daddr type local ip daddr != 127.0.0.2 tcp dport "$F2R_BLUE_PORT" redirect to ":${F2R_GREEN_PORT}"; }
f2r_ns_front_to_blue() { nft flush chain ip f2r_swap to; }
# 파이프로 grep -q에 넘기면 pipefail에서 드물게 「아니다」가 된다(grep이 먼저 끝나 nft가 SIGPIPE로 죽음).
f2r_ns_front_is_green() { [[ "$(nft list chain ip f2r_swap to 2>/dev/null)" == *redirect* ]]; }

# 이 서버에서 접속 돌리기가 정말 되는지, 쓰지 않는 포트로 먼저 해 본다. 손님과 접속 번호가 겹치지 않게 다른 주소(127.0.0.4)에서 부른다.
f2r_ns_front_probe() {
  local rc=1
  f2r_ns_front_table f2r_swap_probe 18080 \
    && nft add rule ip f2r_swap_probe to fib daddr type local tcp dport 18080 redirect to ":${F2R_BLUE_PORT}" \
    && curl -fsS -m 5 -o /dev/null --interface 127.0.0.4 "http://127.0.0.1:18080/actuator/health" 2>/dev/null && rc=0
  nft delete table ip f2r_swap_probe 2>/dev/null
  f2r_ns_loose 1
  return "$rc"
}

# ── 앞 버전이 도는 동안 적용해도 되는 DB 변경인가 ────────────────────────────
# 새 jar에만 있는 마이그레이션이 칸·표를 지우거나 이름·종류를 바꾸거나, 기본값 없는 NOT NULL 칸을 더하면 1.
f2r_ns_migrations_ok() {
  python3 - "$1" "$2" <<'PY'
import re, sys, zipfile

def migrations(jar):
    with zipfile.ZipFile(jar) as z:
        return {n: z.read(n).decode("utf-8", "replace") for n in z.namelist()
                if re.search(r"(^|/)db/migration/.*\.sql$", n)}

old, new = migrations(sys.argv[1]), migrations(sys.argv[2])
bad = 0
for name in sorted(new):
    if old.get(name) == new[name]:
        continue
    sql = re.sub(r"/\*.*?\*/", " ", re.sub(r"(--|#)[^\n]*", " ", new[name]), flags=re.S)
    sql = re.sub(r"'(?:[^'\\]|\\.|'')*'", "''", sql)
    for statement in sql.split(";"):
        s = " ".join(statement.split()).upper()
        alter = s.startswith("ALTER TABLE")
        risky = re.match(r"(DROP|TRUNCATE|RENAME)\b", s) or (alter and (
            re.search(r"\b(DROP|RENAME|MODIFY|CHANGE|CONVERT)\b", s)
            or any("NOT NULL" in part and not re.search(r"DEFAULT|GENERATED|AUTO_INCREMENT", part)
                   for part in re.split(r"\bADD\b", s)[1:])))
        if risky:
            print("migration needs the old app stopped:", name.rsplit("/", 1)[-1])
            bad = 1
            break
sys.exit(bad)
PY
}

# ── 8083 앱 ──────────────────────────────────────────────────────────────────
# 운영 앱의 유닛과 추가 설정을 그대로 옮기고 jar와 포트만 바꾼다. /run에만 두므로 서버가 다시 켜지면 저절로 없어진다.
f2r_ns_green_unit() { # <운영 유닛> <운영 jar> <새 jar>
  local fragment dropins command
  fragment=$(f2r_ns__prop "$1" FragmentPath); dropins=$(f2r_ns__prop "$1" DropInPaths)
  [ -f "$fragment" ] || return 1
  # shellcheck disable=SC2086 # DropInPaths는 빈칸으로 나뉜 경로 목록
  command=$(cat "$fragment" $dropins | sed -n 's/^ExecStart=\(..*\)$/\1/p' | tail -n 1)
  case "$command" in *" -jar $2"*) ;; *) return 1 ;; esac
  install -d -m 700 "$F2R_NS_UNIT_DIR/$F2R_GREEN.d" && install -m 600 "$fragment" "$F2R_NS_UNIT_DIR/$F2R_GREEN" || return 1
  # shellcheck disable=SC2086
  [ -z "$dropins" ] || install -m 600 $dropins "$F2R_NS_UNIT_DIR/$F2R_GREEN.d/" || return 1
  printf '%s\n' '[Service]' 'ExecStart=' "ExecStart=${command/ -jar $2/ -jar $3} --server.port=$F2R_GREEN_PORT" \
    'MemoryMax=2600M' 'OOMScoreAdjust=1000' 'CPUWeight=20' > "$F2R_NS_UNIT_DIR/$F2R_GREEN.d/zz-no-stop.conf"
}

f2r_ns_undrain() { rm -f -- "${F2R_NS_DRAIN_DIR:?}/${1:?}"; }

f2r_ns_green_remove() {
  if [ -e "$F2R_NS_UNIT_DIR/$F2R_GREEN" ]; then
    systemctl stop "$F2R_GREEN" 2>/dev/null
    rm -rf -- "${F2R_NS_UNIT_DIR:?}/${F2R_GREEN:?}" "${F2R_NS_UNIT_DIR:?}/${F2R_GREEN:?}.d"
    systemctl daemon-reload
    systemctl reset-failed "$F2R_GREEN" 2>/dev/null
  fi
  nft delete table ip f2r_swap 2>/dev/null
  f2r_ns_loose 1
  f2r_ns_undrain "$F2R_BLUE_PORT"; f2r_ns_undrain "$F2R_GREEN_PORT"
  return 0
}

# 이 앱이 더는 새 접속을 받지 않을 때: 답할 때마다 접속을 닫고 웹소켓을 놓게 한 뒤, 남은 접속이 없어질 때까지 기다린다.
f2r_ns_drain() { # <포트>
  local i left=0 quiet=0
  install -d -m 755 "$F2R_NS_DRAIN_DIR" && : > "$F2R_NS_DRAIN_DIR/$1"
  for ((i = 0; i < F2R_NS_DRAIN_SECS; i++)); do
    left=$(f2r_ns__connections "$1")
    if [ "$left" -eq 0 ]; then quiet=$((quiet + 1)); else quiet=0; fi
    [ "$quiet" -lt 3 ] || break
    sleep 1
  done
  echo "[NO-STOP] port $1 drained in ${i}s (connections left: ${left})"
}

f2r_ns_watch() { # 배포 내내 손님이 보는 주소를 1초마다 확인한다
  while :; do curl -s -o /dev/null -m 10 -w '%{http_code} %{time_total}\n' "$(f2r_ns_front_url /actuator/health)" >> "$1" 2>/dev/null; sleep 1; done
}
f2r_ns_watch_report() {
  [ -n "$F2R_NS_WATCH_PID" ] || return 0
  kill "$F2R_NS_WATCH_PID" 2>/dev/null; wait "$F2R_NS_WATCH_PID" 2>/dev/null; F2R_NS_WATCH_PID=""
  sort -k2,2n "$1" | awk '{n++; if ($1!="200") bad++; m=$2} END {printf "[NO-STOP] checks=%d failed=%d slowest=%ss\n", n, bad, m}'
  rm -f -- "${1:?}"
}
# 예약 작업과 증권사 시세 연결이 언제 넘어갔는지 시각만 보인다(체결 기록이 비는 시간을 재는 자료). 결과에는 영향이 없다.
f2r_ns_handover_report() { # <운영 유닛> <시작 시각(초)>
  sleep "${F2R_NS_SETTLE_SECONDS:-25}"
  journalctl -u "$1" -u "$F2R_GREEN" --since "@$2" -o short-iso-precise --no-pager 2>/dev/null \
    | grep -aoE '^[^ ]+|\[server-lead\] 예약 작업을 .*|WEMADE KIS (websocket:? (connected|error|loop failed|subscribe failed|approval key unavailable)|futures ticks subscription: [0-9]*)' \
    | awk '/^[0-9]+-/{at=$0; next} {print "[NO-STOP] handover " at " " $0}' || true
}

# 앞 배포가 도중에 끊겼으면 평소 모습으로 돌려놓는다. 8080 앱을 살릴 수 없으면 2(8083이 계속 답한다).
f2r_ns_recover() { # <운영 유닛>
  if command -v nft >/dev/null 2>&1 && f2r_ns_front_is_green; then
    echo "::warning::previous no-stop deploy was interrupted — returning traffic to ${F2R_BLUE_PORT}"
    f2r_ns_undrain "$F2R_BLUE_PORT"
    if ! f2r_health_ok "$(f2r_ns_blue_url /actuator/health)"; then
      f2r__service_restart "$1"
      f2r_wait_for_health_pid_aware "$1" "$(f2r_ns_blue_url /actuator/health)" || return 2
    fi
    f2r_ns_front_to_blue
    f2r_ns_drain "$F2R_GREEN_PORT"
  fi
  [ ! -e "$F2R_NS_UNIT_DIR/$F2R_GREEN" ] || f2r_ns_green_remove
  return 0
}

# 하나라도 어긋나면 아무것도 바꾸지 않고 1 → 호출자는 예전 방식(껐다 켜기)으로 배포한다.
f2r_ns_ready() { # <운영 유닛> <운영 jar> <새 jar>
  local mem disk
  [ -f "$2" ] || { echo "[NO-STOP] skip: no current jar"; return 1; }
  f2r_health_ok "$(f2r_ns_front_url /actuator/health)" || { echo "[NO-STOP] skip: current app is not healthy"; return 1; }
  f2r_ns__leading "$1" || { echo "[NO-STOP] skip: current app does not hold the scheduled jobs"; return 1; }
  [ -z "$(ss -ltnH "sport = :$F2R_GREEN_PORT")" ] || { echo "[NO-STOP] skip: port $F2R_GREEN_PORT in use"; return 1; }
  mem=$(f2r_ns__available_mb); [ "$mem" -ge "$F2R_NS_MIN_AVAILABLE_MB" ] || { echo "[NO-STOP] skip: available memory ${mem}MB"; return 1; }
  disk=$(f2r_ns__disk_mb "$(dirname "$2")"); [ "$disk" -ge "$F2R_NS_MIN_DISK_MB" ] || { echo "[NO-STOP] skip: free disk ${disk}MB"; return 1; }
  f2r_ns_migrations_ok "$2" "$3" || { echo "[NO-STOP] skip: the running version cannot live with this release's DB change"; return 1; }
  command -v nft >/dev/null 2>&1 || dnf install -y -q nftables >/dev/null 2>&1 || { echo "[NO-STOP] skip: nftables is not available"; return 1; }
  command -v conntrack >/dev/null 2>&1 || dnf install -y -q conntrack-tools >/dev/null 2>&1 || { echo "[NO-STOP] skip: conntrack is not available"; return 1; }
  f2r_ns_front_probe || { echo "[NO-STOP] skip: port redirect does not work on this host"; return 1; }
  echo "[NO-STOP] ready available_mb=$mem free_disk_mb=$disk"
}

# f2r_no_stop_deploy <운영 jar> <새 jar> <백업 jar> <운영 유닛>
#   0 새 버전으로 바뀜
#   1 새 버전 실패, 앞 버전이 그대로 답하고 있음
#   2 사람이 봐야 함
#   3 이번에는 쓸 수 없음(아무것도 바꾸지 않음) → f2r_deploy_with_rollback
f2r_no_stop_deploy() {
  local current="$1" new="$2" backup="$3" blue="$4" next watch pid page rc=0
  next="${current%.jar}-next.jar"
  local began; began=$(date +%s)
  f2r_ns_recover "$blue" || return 2
  f2r_ns_ready "$blue" "$current" "$new" || return 3

  watch=$(mktemp); f2r_ns_watch "$watch" & F2R_NS_WATCH_PID=$!
  if ! { cp -f "$new" "$next" && f2r_ns_green_unit "$blue" "$current" "$next" && systemctl daemon-reload \
         && systemctl start "$F2R_GREEN" && f2r_wait_for_health_pid_aware "$F2R_GREEN" "$(f2r_ns_green_url /actuator/health)"; }; then
    echo "::error::new version did not start on ${F2R_GREEN_PORT} — the current version keeps serving, nothing was switched"
    f2r_dump_diagnostics "$F2R_GREEN"; rc=1
  else
    for page in /study /student; do
      f2r_health_ok "$(f2r_ns_green_url $page)" || { echo "::error::new version does not serve $page — not switched"; rc=1; }
    done
  fi
  if [ "$rc" -ne 0 ] || ! f2r_ns_front_table f2r_swap "$F2R_BLUE_PORT" || ! f2r_ns_front_to_green; then
    f2r_ns_green_remove; rm -f -- "${next:?}"; f2r_ns_watch_report "$watch"
    return 1
  fi
  echo "[NO-STOP] new connections go to ${F2R_GREEN_PORT}"
  # 이제 손님을 받는 쪽이므로 메모리·CPU 순서를 앞으로 옮긴다.
  systemctl set-property --runtime "$F2R_GREEN" CPUWeight=200 || true
  pid=$(f2r__service_main_pid "$F2R_GREEN"); echo 0 > "/proc/$pid/oom_score_adj" || true

  f2r_ns_drain "$F2R_BLUE_PORT"
  systemctl stop "$blue"
  f2r_ns_undrain "$F2R_BLUE_PORT"
  cp -f "$current" "$backup" && cp -f "$new" "$current.tmp" && mv -f "$current.tmp" "$current"
  systemctl start "$blue"
  if ! f2r_wait_for_health_pid_aware "$blue" "$(f2r_ns_blue_url /actuator/health)"; then
    echo "::error::${blue} did not come back with the new version — returning to the previous jar"
    f2r_dump_diagnostics "$blue"; rc=1
    cp -f "$backup" "$current"
    f2r__service_restart "$blue"
    if ! f2r_wait_for_health_pid_aware "$blue" "$(f2r_ns_blue_url /actuator/health)"; then
      echo "::error::${blue} is down; ${F2R_GREEN} on ${F2R_GREEN_PORT} keeps serving. Manual recovery required."
      f2r_ns_watch_report "$watch"
      return 2
    fi
  fi

  f2r_ns_front_to_blue
  echo "[NO-STOP] new connections go to ${F2R_BLUE_PORT}"
  f2r_ns_drain "$F2R_GREEN_PORT"
  f2r_ns_green_remove
  rm -f -- "${next:?}" "${new:?}"
  f2r_ns_watch_report "$watch"
  f2r_ns_handover_report "$blue" "$began"
  return "$rc"
}
