#!/bin/bash
set -u
echo '--- ss ---'
sudo ss -ltnp | grep -E ':8083|:8080'
echo '--- iptables ---'
sudo iptables -S | grep -nE '8083|8080|DROP|REJECT'
echo '--- nft ---'
sudo nft list ruleset 2>/dev/null | grep -nE '8083|8080|drop|reject'
echo '--- ufw ---'
sudo ufw status 2>/dev/null
echo '--- firewalld ---'
sudo firewall-cmd --list-all 2>/dev/null
echo '--- installed ---'
for tool in ss iptables nft ufw firewall-cmd; do command -v "$tool" || echo "$tool unavailable"; done
echo '--- staging unit ---'
systemctl show codi-staging.service -p IPAddressAllow -p IPAddressDeny -p MainPID -p Slice
echo '--- route ---'
ip route get 10.0.1.39
echo '--- health ---'
for host in 127.0.0.1 10.0.1.39; do
  curl --noproxy '*' -sS --connect-timeout 3 --max-time 5 -o /dev/null -w "$host HTTP=%{http_code}\n" "http://$host:8083/actuator/health" || true
done
