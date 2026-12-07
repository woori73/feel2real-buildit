"""Count /actuator/health requests that got HTTP 200 on the same TCP flow.
tcpdump emits IP/port metadata only. No packet bytes are logged or saved.
"""
import collections
import re
import subprocess

host = "10.0.1.39"
networks = "(net 10.0.1.0/24 or net 10.0.2.0/24)"

def prefix(value):
    data = value.encode("ascii")
    assert len(data) % 4 == 0
    return " and ".join(f"tcp[((tcp[12] & 0xf0) >> 2) + {n}:4] = 0x{data[n:n+4].hex()}"
                        for n in range(0,len(data),4))

request = f"dst host {host} and dst port 8083 and " + prefix("GET /actuator/health")
response = f"src host {host} and src port 8083 and " + prefix("HTTP/1.1 200")
predicate = f"ip and tcp and {networks} and (({request}) or ({response}))"
run = subprocess.run(["timeout","75","tcpdump","-i","any","-nn","-l","-tt","-q",predicate],
                     stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True)
if run.returncode not in (0,124):
    raise SystemExit("health observation unavailable")
pending = set()
counts = collections.Counter()
endpoint = host + ".8083"
for line in run.stdout.splitlines():
    match = re.search(r"\b([\d.]+) > ([\d.]+):",line)
    if match:
        src,dst = match.groups()
        if dst == endpoint and not src.startswith(host+"."):
            pending.add(src)
        elif src == endpoint and dst in pending:
            pending.remove(dst)
            counts[dst.rsplit(".",1)[0]] += 1
print("Observed /actuator/health HTTP 200 responses by peer:", dict(counts), flush=True)
