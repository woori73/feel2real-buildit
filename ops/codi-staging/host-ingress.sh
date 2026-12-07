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
echo '--- nft chains ---'
sudo nft list ruleset | grep -E '^table|^[[:space:]]*chain |type filter hook|meta (skuid|cgroup)|^\s*oifname |^\s*iifname '
echo '--- probe tools ---'
command -v tcpdump || true
echo '--- 8083 incoming health check SYNs (addresses only) ---'
python3 - <<'PY'
import socket,struct,time,collections
eth=socket.socket(socket.AF_PACKET, socket.SOCK_RAW, socket.htons(0x0800))
eth.settimeout(1)
stats=collections.Counter()
end=time.monotonic()+72
while time.monotonic()<end:
    try: buf, addr=eth.recvfrom(120)
    except TimeoutError: continue
    if addr[0]=='lo' or addr[2]==socket.PACKET_OUTGOING or len(buf)<54 or buf[23]!=6: continue
    off=14+4*(buf[14]&15)
    if len(buf)<off+14 or buf[off+2:off+4]!=struct.pack('!H',8083) or buf[off+13]&0x12!=2: continue
    if socket.inet_ntoa(buf[30:34])=='10.0.1.39': stats[socket.inet_ntoa(buf[26:30])]+=1
for ip,num in sorted(stats.items()):print('8083-SYN',ip,num)
print('observation_seconds=72')
PY
