#!/usr/bin/env bash
set -euo pipefail
repo=$(cd "$(dirname "$0")/../.." && pwd)
scratch=$(mktemp -d)
trap 'rm -rf "$scratch"' EXIT
mkdir -p "$scratch/bin"
cat > "$scratch/bin/curl" <<'STUB'
#!/usr/bin/env bash
echo "$*" >> "$WAIT_TEST_CASE/calls"
if [[ "$*" == *8080* ]]; then
  if [[ "$WAIT_TEST_MODE" == never ]]; then echo 'HTTP 503' >&2; exit 22; fi
  if [[ "$WAIT_TEST_MODE" == late && ! -f "$WAIT_TEST_CASE/attempted" ]]; then
    touch "$WAIT_TEST_CASE/attempted"
    echo 'HTTP 503' >&2
    exit 22
  fi
fi
echo '{"status":"UP"}'
STUB
chmod +x "$scratch/bin/curl"
export PATH="$scratch/bin:$PATH"
export MOBILE_BUILDIT_PID=$$ MOBILE_ACADEMYCRAFT_PID=$$
run_case() {
  export WAIT_TEST_MODE=$1 WAIT_TEST_CASE="$scratch/$1" MOBILE_STARTUP_LOG_DIR="$scratch/$1/logs"
  mkdir -p "$WAIT_TEST_CASE"
  bash "$repo/scripts/test/wait-mobile-apps.sh" > "$WAIT_TEST_CASE/result" 2>&1
}
# given both apps ready / when checking / then success only after both endpoints were checked
MOBILE_STARTUP_TIMEOUT_SECONDS=3 run_case ready
[[ $(wc -l < "$scratch/ready/calls") -eq 2 ]]
# given transient 503 / when the app later becomes ready / then continue waiting and pass
MOBILE_STARTUP_TIMEOUT_SECONDS=5 run_case late
[[ $(wc -l < "$scratch/late/calls") -eq 4 ]]
# given persistent 503 on 8080 / when the deadline passes / then fail despite healthy 8082
if MOBILE_STARTUP_TIMEOUT_SECONDS=1 run_case never; then echo 'Unhealthy app incorrectly passed' >&2; exit 1; fi
grep -q 'did not both become healthy' "$scratch/never/result"
# given an exited JVM / when waiting / then fail before polling health
MOBILE_BUILDIT_PID=99999999
if MOBILE_STARTUP_TIMEOUT_SECONDS=3 run_case dead; then echo 'Dead app incorrectly passed' >&2; exit 1; fi
grep -q 'JVM exited' "$scratch/dead/result"
[[ ! -f "$scratch/dead/calls" ]]
echo 'readiness wait: healthy, transient 503, persistent 503, exited JVM — 4 passed'
