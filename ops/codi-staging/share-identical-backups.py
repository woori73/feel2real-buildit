"""Share storage only between identical immutable JAR backups made by this workflow.
Never touch the running jar or read configuration or database files.
"""
from pathlib import Path
import hashlib
import os
import re
import stat
import tempfile
import shutil

root = Path("/opt/f2r-codi-staging")
free = lambda: shutil.disk_usage(root).free // (1024 * 1024)
print("backup storage before MiB", free(), flush=True)
groups = {}
files = []
for path in sorted(root.glob("app.jar.before-agent.*")):
    s = path.lstat()
    if (re.fullmatch(r"app\.jar\.before-agent\.\d{14}", path.name)
            and stat.S_ISREG(s.st_mode) and s.st_uid == 0 and s.st_size):
        files.append((path, s))
sizes = [s.st_size for _,s in files]
links = 0
with tempfile.TemporaryDirectory(prefix=".backup-link-", dir=root) as temp:
    candidate = Path(temp) / "verified"
    for path, s in files:
        if sizes.count(s.st_size) < 2:
            continue
        h = hashlib.sha256()
        with path.open("rb") as source:
            for block in iter(lambda: source.read(1024*1024), b""):
                h.update(block)
        key = (h.digest(), s.st_size, s.st_uid, s.st_gid, s.st_mode)
        existing = groups.setdefault(key, path)
        if os.path.samefile(existing, path):
            continue
        now = path.lstat()
        if (now.st_ino, now.st_size, now.st_mtime_ns) != (s.st_ino, s.st_size, s.st_mtime_ns):
            raise SystemExit("backup changed during verification")
        os.link(existing, candidate)
        os.replace(candidate, path)
        links += 1
print("identical backups linked", links, "backup storage after MiB", free(), flush=True)
