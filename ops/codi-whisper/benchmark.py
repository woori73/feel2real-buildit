"""Benchmark a fixed synthetic recording. The worker receives the name prompt via stdin."""
import hashlib
import json
from pathlib import Path
import resource
import subprocess
import sys
import time

work = Path(sys.argv[1])
names = ["민수", "지우", "하늘", "서연", "도윤"]
hint = ", ".join(names)
subprocess.run(["espeak-ng", "-v", "ko", "-s", "145", "-w", str(work/"sample.wav"),
                "민수, 지우, 하늘, 서연, 도윤 출석."], check=True)
subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(work/"sample.wav"), "-ac", "1", "-ar", "16000",
                "-f", "s16le", str(work/"sample.pcm")], check=True)
pcm = (work/"sample.pcm").read_bytes()
runs = []
for _ in range(3):
    start = time.monotonic()
    p = subprocess.Popen([work/"host/codi-whisper", work/"model.bin", work/"sample.pcm"],
                         stdin=subprocess.PIPE, stdout=subprocess.PIPE)
    p.stdin.write(hint.encode())
    p.stdin.close()
    output = p.stdout.read().decode()
    _, status, usage = __import__("os").wait4(p.pid, 0)
    p.returncode = __import__("os").waitstatus_to_exitcode(status)
    if p.returncode: raise RuntimeError("inference failed")
    runs.append(dict(ms=round(1000*(time.monotonic()-start)), hits=sum(n in output for n in names),
                     cpuSeconds=round(usage.ru_utime + usage.ru_stime, 2), rssKiB=usage.ru_maxrss))
report = dict(sample=hashlib.sha256(pcm).hexdigest(), modelBytes=(work/"model.bin").stat().st_size, runs=runs)
print(json.dumps(report))
(work/"server.json").write_text(json.dumps(report))
