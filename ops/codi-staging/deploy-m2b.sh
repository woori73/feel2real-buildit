#!/usr/bin/env bash
# Run as root on the staging host after downloading and checking the release bundle.
set -Eeuo pipefail
release=${1:?verified release directory required}
expected_sha=aa63651fdeaa005e3b0b49993eebbe94b0b78c84
[[ "$release" == "/opt/f2r-codi-staging/releases/$expected_sha" ]]
cd "$release"
sha256sum --check SHA256SUMS
unit=codi-staging.service
base=/opt/f2r-codi-staging
drop=/etc/systemd/system/codi-staging.service.d/30-academy-gateway.conf
secret=/etc/f2r-codi-staging/secrets/academycraft-gateway-secret
test -f /etc/f2r-codi-staging/runtime.env
test -f "$secret"
python3 - "$secret" <<'PY'
import pathlib, stat, sys
p=pathlib.Path(sys.argv[1]); s=p.stat()
assert s.st_uid == 0 and stat.S_IMODE(s.st_mode) == 0o600, 'REA credential must be root:root 0600'
assert len(p.read_text().strip().encode()) >= 32, 'REA credential must be at least 32 bytes'
PY
secret_before=$(sha256sum "$secret" | cut -d' ' -f1)
systemctl is-active --quiet f2r-app.service
pid=$(systemctl show "$unit" -p MainPID --value)
listener=$(ss -H -ltnp 'sport = :8083')
if [[ -n "$listener" ]]; then
  [[ "$pid" =~ ^[1-9][0-9]*$ ]] && [[ "$listener" == *"pid=$pid,"* ]] || {
    echo '8083 is owned by another process; no service changed' >&2; exit 3;
  }
fi
python3 -m py_compile start-codi.py
backup="$base/rollback-$(date -u +%Y%m%dT%H%M%SZ)-$$"
install -d -o root -g root -m 0700 "$backup"
test -f "$base/app.jar" && test -f "$base/start-codi.py"
cp -p "$base/app.jar" "$backup/app.jar"
cp -p "$base/start-codi.py" "$backup/start-codi.py"
had_drop=false
if [[ -f "$drop" ]]; then cp -p "$drop" "$backup/30-academy-gateway.conf"; had_drop=true; fi
rollback() {
  trap - ERR
  set +e
  systemctl stop "$unit"
  install -o root -g root -m 0644 "$backup/app.jar" "$base/app.jar"
  install -o root -g root -m 0644 "$backup/start-codi.py" "$base/start-codi.py"
  if [[ "$had_drop" == true ]]; then
    install -o root -g root -m 0644 "$backup/30-academy-gateway.conf" "$drop"
  else rm -f "$drop"; fi
  systemctl daemon-reload
  systemctl start "$unit"
  echo "Deployment failed; restored previous Codi files from $backup. Check staging health." >&2
  exit 1
}
trap rollback ERR
systemctl stop "$unit"
install -o root -g root -m 0644 app.jar "$base/app.jar"
install -o root -g root -m 0644 start-codi.py "$base/start-codi.py"
install -d -o root -g root -m 0755 "$(dirname "$drop")"
install -o root -g root -m 0644 30-academy-gateway.conf "$drop"
systemctl daemon-reload
systemctl start "$unit"
ready=false
for attempt in {1..90}; do
  if curl -fsS --connect-timeout 1 --max-time 3 http://127.0.0.1:8083/actuator/health > "$release/health.json"; then
    ready=true; break
  fi
  sleep 2
done
[[ "$ready" == true ]]
systemctl is-active --quiet "$unit"
code=$(curl -sS --max-time 10 -o /dev/null -w '%{http_code}' http://127.0.0.1:8083/codi)
[[ "$code" == 200 || "$code" == 302 ]]
cmp -s app.jar "$base/app.jar"
cmp -s start-codi.py "$base/start-codi.py"
cmp -s 30-academy-gateway.conf "$drop"
[[ "$(sha256sum "$secret" | cut -d' ' -f1)" == "$secret_before" ]]
systemctl is-active --quiet f2r-app.service
trap - ERR
printf 'DEPLOY_SHA=%s\nREA_SECRET_PRESERVED=true\nCODI_ACTIVE=true\nPRODUCTION_ACTIVE=true\nCODI_ENTRY_HTTP=%s\n' "$expected_sha" "$code"
cat "$release/health.json"
echo 'Internal deployment checks only. Owner login, fixtures, Fold6 attendance and undo remain separate.'
