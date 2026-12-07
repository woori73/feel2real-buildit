#!/bin/bash
set -euo pipefail
exec 2>&1
unit=codi-staging.service
rules=/etc/f2r-codi-staging/8083-ports.nft
probe=/opt/f2r-codi-staging/verify-private-egress.py
conf=/etc/systemd/system/codi-staging.service.d/55-alb-8083.conf
test "$(systemctl show "$unit" -p ControlGroup --value)" = /system.slice/codi-staging.service
systemctl is-active --quiet "$unit"
test -e /sys/fs/cgroup/cgroup.controllers
for file in "$probe" "$conf"; do
    # Initial installation and exact-artifact retries only.
    if test -e "$file"; then cmp "$file" "$staged/$(basename "$file")"; fi
done
health() {
    local response
    response=$(curl --noproxy '*' --silent --fail --max-time 4 "http://$1:8083/actuator/health") &&
        [[ $response =~ \"status\"[[:space:]]*:[[:space:]]*\"UP\" ]]
}
health 127.0.0.1
/usr/sbin/nft -c -f "$staged/8083-ports.nft"
if test -e "$conf" && ! cmp -s "$rules" "$staged/8083-ports.nft"; then
    # Upgrade only the previously deployed staging-owned table.
    echo "ca66d069f40ae2b3e05cce5cec2e525fc46d746e4db9e86ec85d88f5abb005c0  $rules" | sha256sum --check --status
    cp -p "$rules" "$staged/previous.nft"
    revert_rules() {
        trap - ERR
        install -m 0644 "$staged/previous.nft" "$rules"
        systemctl restart "$unit"
    }
    trap revert_rules ERR
    install -o root -g root -m 0644 "$staged/8083-ports.nft" "$rules"
    systemctl restart "$unit"
elif test ! -e "$conf"; then
    test ! -e "$rules"
    if /usr/sbin/nft list table inet codi_staging_8083 >/dev/null 2>&1; then exit 2; fi
    rollback() {
        trap - ERR
        echo 'Rolling back staging 8083 policy'
        systemctl stop "$unit" || return 1
        rm -f "$conf"
        systemctl daemon-reload && systemctl start "$unit" || return 1
        /usr/sbin/nft delete table inet codi_staging_8083 || :
        rm -f "$probe" "$rules"
    }
    trap rollback ERR
    install -o root -g root -m 0644 "$staged/8083-ports.nft" "$rules"
    install -o root -g root -m 0644 "$staged/verify-private-egress.py" "$probe"
    /usr/sbin/nft -f "$rules"
    install -o root -g root -m 0644 "$staged/55-alb-8083.conf" "$conf"
    systemctl daemon-reload
    systemctl restart "$unit"
fi
for attempt in {1..65}; do
    if health 10.0.1.39; then break; fi
    sleep 2
done
health 10.0.1.39
echo '10.0.1.39:8083/actuator/health HTTP=200 UP'
/usr/sbin/nft list chain inet codi_staging_8083 alb_output | grep -E 'counter packets [1-9][0-9]* bytes [0-9]+ drop'
echo '10.0.1.39:3306 service probe blocked; private-egress drop counter verified'
trap - ERR
