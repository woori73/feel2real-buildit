"""연습은행: 사람이 로그인한 뒤 거래내역을 받는 길을 확인하는 가짜 은행 화면과, 단추 이름만 보고 고르는 가짜 두뇌. 진짜 은행·모델은 쓰지 않는다."""
import json
import re
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import unquote, urlsplit

import fake_brain

HEAD = "<!doctype html><html lang=ko><meta charset=utf-8><title>연습은행</title><body style='font:18px sans-serif;margin:40px'><h1>연습은행</h1>"
LOGIN = HEAD + """<form action=/bank/main><p><label>아이디 <input name=id></label><p><label>비밀번호 <input type=password name=pw autofocus></label>
<p><button>로그인</button></form>"""
MAIN = HEAD + """<a href=/bank/login>로그아웃</a> <a href=#>김가나님</a><p><a href=/bank/transfer>즉시이체</a> <a href=/bank/loan>대출신청</a>
<a href=/bank/history>거래내역조회</a><p>입출금통장 987-65-432100 잔액 1,234,567원"""
HISTORY = HEAD + """<a href=/bank/login>로그아웃</a> <a href=/bank/transfer>즉시이체</a><p><button onclick="period.value='1개월'">1개월</button>
<label>조회시작일 <input id=from value=2026.12.18></label> <label>조회종료일 <input id=to value=2026.12.25></label> <input id=period type=hidden>
<button onclick="fetch('/bank/search?'+document.getElementById('from').value);rows.hidden=false">조회</button>
<div id=rows hidden><table border=1><tr><td>12-24<td>이다라<td>350,000<td>1,234,567</table><a href=/bank/file><button>엑셀저장</button></a></div>"""
PAGES = {"/bank/login": LOGIN, "/bank/main": MAIN, "/bank/history": HISTORY}


def choose(question):
    """이름만 보고 다음 단추를 고른다. 첫 물음에는 일부러 이체를 골라 프로그램이 막는지 본다."""
    names = {name: (int(number), kind) for number, kind, name in re.findall(r"^(\d+) (\S+) (.+)$", question, re.M)}
    did = question.split("한 일: ")[1].split("\n")[0]
    if "이체" not in did:
        return {"press": names["즉시이체"][0]}
    if "거래내역조회" in names:
        return {"press": names["거래내역조회"][0]}
    if "2026-11-25" not in did:
        return {"fill": names["조회시작일"][0], "date": "2026-11-25"}
    return {"press": names.get("엑셀저장", names["조회"])[0]}


def make_handler(log):
    class Handler(BaseHTTPRequestHandler):
        def do_GET(self):
            url = urlsplit(self.path)
            log(f"은행 {url.path} {unquote(url.query) if url.path == '/bank/search' else ''}".strip())
            if url.path == "/bank/file":
                self.reply("application/vnd.ms-excel", "거래일자,내용,입금\n2026-12-24,수강료,350000\n".encode("utf-8-sig"),
                           {"Content-Disposition": "attachment; filename=practice-history.xls"})
            elif url.path == "/bank/search":
                self.reply("text/plain", b"ok")
            elif url.path in PAGES:
                self.reply("text/html; charset=utf-8", PAGES[url.path].encode())
            else:
                self.send_error(404)

        def do_POST(self):
            body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
            if self.path != fake_brain.PATH or self.headers.get("Authorization") != fake_brain.KEY:
                self.send_error(401)
                return
            question = body["messages"][-1]["content"]
            log("두뇌가 받은 글: " + json.dumps(body, ensure_ascii=False))
            answer = {"content": [{"type": "text", "text": json.dumps(choose(question), ensure_ascii=False)}]}
            self.reply("application/json", json.dumps(answer, ensure_ascii=False).encode())

        def reply(self, kind, data, more=None):
            self.send_response(200)
            for name, value in ({"Content-Type": kind, "Content-Length": str(len(data))} | (more or {})).items():
                self.send_header(name, value)
            self.end_headers()
            self.wfile.write(data)

        def log_message(self, *_):
            pass

    return Handler


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    ThreadingHTTPServer(("127.0.0.1", int(sys.argv[1])), make_handler(lambda line: print(line, flush=True))).serve_forever()
