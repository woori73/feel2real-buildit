"""f2r_no_stop.test.sh가 쓰는 작은 가짜 앱과 손님. 실제 앱과 같은 약속(접속 재사용, 놓아 주기 파일, 종료 신호)만 흉내 낸다."""
import http.client
import http.server
import json
import os
import signal
import sys
import threading
import time
import zipfile

DRAIN = os.environ.get("F2R_NS_DRAIN_DIR", "/nonexistent")


def app(argv):
    jar = argv[argv.index("-jar") + 1]
    port = next((int(a.split("=")[1]) for a in argv if a.startswith("--server.port=")), 8080)
    with zipfile.ZipFile(jar) as z:
        about = json.loads(z.read("about.json"))
    if port in about.get("dies_on", []):
        sys.exit(1)
    time.sleep(1)

    class Handler(http.server.BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.1"
        timeout = 3  # 쉬는 접속은 앱이 닫는다

        def do_GET(self):
            if self.path == "/slow":
                time.sleep(4)
            body = about["version"].encode()
            self.send_response(200 if self.path not in about.get("broken", []) else 500)
            self.send_header("Content-Length", str(len(body)))
            if os.path.exists(f"{DRAIN}/{port}"):
                self.send_header("Connection", "close")
            self.end_headers()
            self.wfile.write(body)

        def log_message(self, *args):
            pass

    server = http.server.ThreadingHTTPServer(("0.0.0.0", port), Handler)
    signal.signal(signal.SIGTERM, lambda *_: os._exit(0))
    server.serve_forever()


def guests(out, stop):
    """접속을 이어 쓰는 손님, 매번 새로 붙는 손님, 답이 4초 걸리는 손님. 실패는 하나도 없어야 한다."""
    done, bad, seen = [0], [], []

    def ask(conn, path):
        conn.request("GET", path)
        answer = conn.getresponse()
        text = answer.read().decode()
        if answer.status != 200:
            raise RuntimeError(answer.status)
        done[0] += 1
        if not seen or seen[-1] != text:
            seen.append(text)
        if answer.headers.get("Connection") == "close":
            conn.close()

    def guest(path, fresh, pause):
        conn = http.client.HTTPConnection("127.0.0.1", 8080, timeout=15)
        while not os.path.exists(stop):
            try:
                ask(conn, path)
            except Exception as e:  # noqa: BLE001 — 어떤 실패든 센다
                bad.append(f"{path} {type(e).__name__} {e}")
                conn.close()
            if fresh:
                conn.close()
            time.sleep(pause)

    crowd = [threading.Thread(target=guest, args=a) for a in (("/study", False, .05), ("/study", True, .05), ("/slow", False, .05))]
    for t in crowd:
        t.start()
    for t in crowd:
        t.join()
    with open(out, "w") as f:
        json.dump({"done": done[0], "bad": bad[:5], "seen": sorted(set(seen))}, f)


if __name__ == "__main__":
    guests(*sys.argv[2:]) if sys.argv[1] == "guests" else app(sys.argv)
