"""Print only predetermined network and error fields from the isolated staging host."""
import datetime
import ipaddress
import json
import re
import socket
import subprocess

unit = "codi-staging.service"
for setting in ("IPAddressAllow", "IPAddressDeny"):
    value = subprocess.check_output(["systemctl", "show", unit, "-p", setting, "--value"], text=True)
    addresses = []
    for item in value.split():
        try:
            addresses.append(ipaddress.ip_network(item, strict=False))
        except ValueError:
            pass
    print(setting, " ".join(map(str, addresses)))
    if setting == "IPAddressAllow":
        targets = {ipaddress.ip_address(i[4][0]) for i in socket.getaddrinfo("api.anthropic.com", 443)}
        print("Anthropic DNS coverage", [(str(ip), any(ip in net for net in addresses)) for ip in sorted(targets,key=str)])

for start, end in (("10:36:29", "10:37:45"), ("11:19:42","11:22:00")):
    log = subprocess.check_output(["journalctl", "-u", unit, "--since", f"2026-12-07 {start} UTC",
                                   "--until", f"2026-12-07 {end} UTC", "-o", "json", "--no-pager"], text=True)
    count = 0
    for line in log.splitlines():
        row = json.loads(line)
        msg = str(row.get("MESSAGE", ""))
        codes = re.findall(r"\b(?:provider_http_[0-9]{3}(?:_mcp_connection)?|provider_connection|incomplete_response|[\w.]+Exception|BAD_GATEWAY|ERROR|WARN|502)\b",msg)
        if codes:
            stamp = datetime.datetime.fromtimestamp(int(row["__REALTIME_TIMESTAMP"])/1000000, datetime.timezone.utc)
            print("journal",stamp.isoformat(), " ".join(codes[:6]))
            count += 1
    print("journal window UTC",start,end,"records",len(log.splitlines()),"matching errors",count)
