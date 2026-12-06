#!/usr/bin/env bash
# Wait for both synthetic CI apps; an exited JVM or unhealthy timeout must fail the job.
set -euo pipefail
: "${MOBILE_BUILDIT_PID:?Missing BuildIt PID}"
: "${MOBILE_ACADEMYCRAFT_PID:?Missing AcademyCraft PID}"
log_dir=${MOBILE_STARTUP_LOG_DIR:-build/verification/mobile-startup}
wait_seconds=${MOBILE_STARTUP_TIMEOUT_SECONDS:-180}
if [[ ! "$wait_seconds" =~ ^[1-9][0-9]*$ ]]; then
  echo 'MOBILE_STARTUP_TIMEOUT_SECONDS must be a positive integer' >&2
  exit 2
fi
mkdir -p "$log_dir"
diagnose() {
  for app in buildit academycraft; do
    echo "--- $app startup / last health response ---" >&2
    for file in "mobile-$app.log" "health-$app.json" "health-$app.error"; do
      if [[ -f "$log_dir/$file" ]]; then tail -n 100 "$log_dir/$file" >&2; fi
    done
  done
}
deadline=$((SECONDS + wait_seconds))
while (( SECONDS < deadline )); do
  if ! kill -0 "$MOBILE_BUILDIT_PID" 2>/dev/null || ! kill -0 "$MOBILE_ACADEMYCRAFT_PID" 2>/dev/null; then
    echo 'A mobile test JVM exited before both apps became healthy' >&2
    diagnose
    exit 1
  fi
  ready=true
  for app in buildit academycraft; do
    port=8080
    if [[ "$app" == academycraft ]]; then port=8082; fi
    if ! curl --fail --silent --show-error --connect-timeout 1 --max-time 3 \
        "http://127.0.0.1:$port/actuator/health" > "$log_dir/health-$app.json" 2> "$log_dir/health-$app.error"; then
      ready=false
    fi
  done
  if [[ "$ready" == true ]]; then
    echo 'BuildIt 8080 and AcademyCraft 8082 are healthy'
    diagnose
    exit 0
  fi
  sleep 2
done
echo "Mobile test apps did not both become healthy within ${wait_seconds}s" >&2
diagnose
exit 1
