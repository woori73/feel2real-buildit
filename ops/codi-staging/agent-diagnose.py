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

import http.client
for path in ("/.well-known/oauth-authorization-server", "/mcp"):
    conn = http.client.HTTPConnection("127.0.0.1",8083,timeout=4)
    conn.request("GET" if path != "/mcp" else "POST",path,body=None if path != "/mcp" else "{}",
                 headers={"Host":"codi-staging.feel2real.co.kr","X-Forwarded-Proto":"https","Content-Type":"application/json"})
    res = conn.getresponse()
    print("loopback",path,"HTTP",res.status)
    conn.close()
now = datetime.datetime.now(datetime.timezone.utc)
print("host UTC", now.isoformat())
last = subprocess.check_output(["journalctl","-u",unit,"-n","300","--no-pager","-o","json"],text=True)
rows = [json.loads(line) for line in last.splitlines()]
if rows:
    print("journal last (UTC)",datetime.datetime.fromtimestamp(int(rows[-1]["__REALTIME_TIMESTAMP"])/1000000,datetime.timezone.utc).isoformat())
for row in reversed(rows):
    msg = str(row.get("MESSAGE",""))
    parts = re.findall(r"\b(?:provider_http_\d{3}(?:_mcp_connection)?|BAD_GATEWAY|ModelFailure|502)\b",msg)
    if parts:
        print("journal last 502 (redacted)",row["__REALTIME_TIMESTAMP"]," ".join(parts))
        break
