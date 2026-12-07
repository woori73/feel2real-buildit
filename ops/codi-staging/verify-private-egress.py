"""Runs with the same systemd user and network filters as the staging JVM."""
import errno
import socket

# One host-local TCP SYN, never send credentials or application data.
with socket.socket() as probe:
    probe.settimeout(1.5)
    try:
        probe.connect(("10.0.1.39", 3306))
    except OSError as exc:
        if not isinstance(exc, socket.timeout) and exc.errno not in (errno.EACCES, errno.EPERM):
            raise
    else:
        raise SystemExit("staging private-egress probe unexpectedly connected")
print("staging private-egress probe blocked", flush=True)
