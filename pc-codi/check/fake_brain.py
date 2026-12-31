"""확인용 가짜 두뇌: F2R 서버 자리에서 정해진 대답만 한다. 진짜 모델도 진짜 열쇠도 쓰지 않는다."""
import json
import queue
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlsplit

PATH = "/api/pc-hand/v1/messages"
TOKEN = "/api/pc-hand/token"
MEMORY = "/api/pc-hand/memory/"
SHARE = "/api/pc-hand/share/"
ASK = "/check/share"
SHARED = "[코디 기억] 휴대폰에서 정한 말투: 짧게"
KEY = "Bearer f2rpc_test"


def plan(turn, text):
    """turn번째 물음에 줄 도구 입력."""
    steps = [
        {"actions": [{"op": "open_app", "target": "Notepad"}, {"op": "wait_ms", "ms": 2000}],
         "done": False, "need_screenshot": True, "escalate_deep": False},
        {"actions": [{"op": "type_text", "text": text}], "done": False, "need_screenshot": True, "escalate_deep": False},
    ]
    done = {"actions": [], "done": True, "need_screenshot": False, "escalate_deep": False, "say": "메모장에 적었어요."}
    return steps[turn] if turn < len(steps) else done


def events(tool_input):
    """Messages API 스트리밍 모양."""
    usage = {"input_tokens": 1, "output_tokens": 1}
    return [
        {"type": "message_start", "message": {"id": "msg_test", "type": "message", "role": "assistant", "model": "test",
                                              "content": [], "stop_reason": None, "usage": usage}},
        {"type": "content_block_start", "index": 0,
         "content_block": {"type": "tool_use", "id": "toolu_test", "name": "execute_batch", "input": {}}},
        {"type": "content_block_delta", "index": 0,
         "delta": {"type": "input_json_delta", "partial_json": json.dumps(tool_input, ensure_ascii=False)}},
        {"type": "content_block_stop", "index": 0},
        {"type": "message_delta", "delta": {"stop_reason": "tool_use"}, "usage": {"output_tokens": 1}},
        {"type": "message_stop"},
    ]


def sse(tool_input):
    return "".join(f"event: {e['type']}\ndata: {json.dumps(e, ensure_ascii=False)}\n\n" for e in events(tool_input)).encode()


def make_handler(text, log):
    state = {"turn": 0, "kept": [], "orders": queue.Queue(), "seen": queue.Queue()}

    class Handler(BaseHTTPRequestHandler):
        def do_GET(self):
            """로그인 화면 자리: 사람이 단추를 누른 것처럼 일회용 코드를 바로 PC로 돌려준다."""
            url = urlsplit(self.path)
            if url.path == MEMORY + "turns" and self.headers.get("Authorization") == KEY:
                log("지난 답을 줌")
                self.reply("application/json", json.dumps(state["kept"][::-1], ensure_ascii=False).encode())
                return
            if url.path != "/codi/pc":
                self.send_error(404)
                return
            asked = parse_qs(url.query)
            log("로그인 화면")
            self.send_response(302)
            self.send_header("Location", f"http://127.0.0.1:{int(asked['port'][0])}/codi?code=one-time&state={asked['state'][0]}")
            self.end_headers()

        def do_POST(self):
            body = json.loads(self.body())
            # 운영 서버는 어디서 온 요청인지(Origin) 적지 않은 쓰기를 403으로 막는다. 2026-12-24 첫 실사용이 여기서 막혔다.
            if self.headers.get("Origin") != f"http://{self.headers.get('Host')}":
                log(f"출처 없음: {self.path}")
                self.send_error(403)
                return
            if self.path == TOKEN and body.get("code") == "one-time":
                log("열쇠를 줌")
                self.reply("application/json", json.dumps({"key": KEY.removeprefix("Bearer ")}).encode())
                return
            if self.path == ASK:
                # 구독 중인 AI 자리: 시킨 동작을 PC가 가져가 하고 돌려줄 때까지 기다린다.
                state["orders"].put({"id": "order", "steps": body["steps"], "picture": True})
                self.reply("application/json", json.dumps(state["seen"].get(timeout=90), ensure_ascii=False).encode())
                return
            if self.path == SHARE + "next" and self.headers.get("Authorization") == KEY:
                try:
                    order = state["orders"].get(timeout=5)
                except queue.Empty:
                    self.send_response(204)
                    self.end_headers()
                    return
                self.reply("application/json", json.dumps(order, ensure_ascii=False).encode())
                return
            if self.path == SHARE + "answer" and self.headers.get("Authorization") == KEY:
                state["seen"].put(body)
                self.reply("application/json", b"{}")
                return
            if self.path.startswith(MEMORY) and self.headers.get("Authorization") == KEY:
                if self.path.endswith("turns"):
                    log("기억에 남김: " + body["question"] + " → " + body["reply"])
                    state["kept"].append({"at": "2026-12-25 10:00", "question": body["question"], "reply": body["reply"]})
                self.reply("application/json", json.dumps({"memory": SHARED} if self.path.endswith("recall") else {"saved": True}).encode())
                return
            if self.path != PATH or self.headers.get("Authorization") != KEY:
                log(f"거절: {self.path}")
                self.send_error(401)
                return
            log(f"물음 {state['turn'] + 1}: stream={body.get('stream')} 메시지 {len(body.get('messages', []))}개, 함께 쓰는 기억 {'있음' if SHARED in json.dumps(body, ensure_ascii=False) else '없음'}")
            answer = plan(state["turn"], text)
            state["turn"] += 1
            if body.get("stream"):
                kind, data = "text/event-stream", sse(answer)
            else:
                kind = "application/json"
                data = json.dumps({"id": "msg_test", "type": "message", "role": "assistant", "model": "test",
                                   "content": [{"type": "tool_use", "id": "toolu_test", "name": "execute_batch", "input": answer}],
                                   "stop_reason": "tool_use", "usage": {"input_tokens": 1, "output_tokens": 1}}).encode()
            self.reply(kind, data)

        def body(self):
            """길이를 먼저 적지 않고 나눠 보낸(chunked) 본문도 실제 서버처럼 받는다."""
            if self.headers.get("Transfer-Encoding", "").lower() != "chunked":
                return self.rfile.read(int(self.headers["Content-Length"]))
            data = b""
            while size := int(self.rfile.readline().split(b";")[0], 16):
                data += self.rfile.read(size)
                self.rfile.readline()
            self.rfile.readline()
            return data

        def reply(self, kind, data):
            self.send_response(200)
            self.send_header("Content-Type", kind)
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def log_message(self, *_):
            pass

    return Handler


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    ThreadingHTTPServer(("127.0.0.1", int(sys.argv[1])),
                        make_handler(sys.argv[2], lambda line: print(line, flush=True))).serve_forever()
