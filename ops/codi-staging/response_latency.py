"""Measure the app's NDJSON conversation endpoint on the isolated staging host."""
import http.client
import json
from pathlib import Path
import re
import runpy
import sys
import time
import uuid

pilot = runpy.run_path(str(Path(__file__).with_name("agent-acceptance.py")))
CASES = (
    ("attendance", "준호 3시에 왔어"),
    ("tasks", "오늘 할 일"),
    ("email", "영어 이메일 정중하게 고쳐 줘: Send me the report by tomorrow."),
    ("greeting", "안녕하세요"),
    ("translate", "‘회의는 열 시에 시작합니다’를 영어로 번역해 줘."),
    ("time", "45분 뒤에 20분을 더하면 총 몇 분이야?"),
    ("rewrite", "‘답장 바랍니다’를 부드러운 표현으로 바꿔 줘."),
    ("planning", "비 오는 날 실내에서 할 만한 일을 추천해 줘."),
    ("checklist", "온라인 회의 전에 확인할 일을 알려 줘."),
    ("summary", "다음을 요약해 줘. 금요일 설명회는 오후 세 시에 시작하고 질문은 마지막에 받습니다."),
)


RESERVE = ("outline", "공개 설명회 초대 메일의 제목을 제안해 줘.")


def attendance_allowed(roster):
    candidates = [s for s in roster if "준호" in s.get("name", "")]
    return len(candidates) == 1 and candidates[0]["id"] == 46 and candidates[0]["name"] == "준호"


def measure_frames(response, room, started, clock=time.monotonic):
    first = None
    answer = None
    tool_started = None
    last_tool_result = None
    calls = set()
    for line in response:
        frame = json.loads(line)
        if frame.get("error"):
            raise ValueError("stream_error")
        if frame.get("text", "").strip() and first is None:
            first = clock()
        if "tool" in frame:
            step = frame["tool"]
            calls.add(step["index"])
            if step.get("status") == "running" and tool_started is None:
                tool_started = clock()
            if step.get("status") in ("done", "failed"):
                last_tool_result = clock()
        if "answer" in frame:
            answer = frame["answer"]
            if answer.get("conversationId") != room:
                raise ValueError("room_mismatch")
    finished = clock()
    if not answer or not (answer.get("message", "").strip() or answer.get("cards")):
        raise ValueError("missing_answer")
    if first is None:
        first = finished
    calls.update(step["index"] for step in answer.get("tools") or [])
    usage = answer.get("usage") or {}
    model = answer.get("model")
    if model != "출결 규칙" and not re.fullmatch(r"claude-[a-z0-9.-]+", model or ""):
        model = None
    return dict(model=model, first_ms=round((first-started)*1000), total_ms=round((finished-started)*1000),
                first_tool_ms=None if tool_started is None else round((tool_started-started)*1000),
                last_tool_result_ms=None if last_tool_result is None else round((last_tool_result-started)*1000),
                f2r_calls=len(calls), input_tokens=usage.get("input"), output_tokens=usage.get("output"),
                cache_read=usage.get("cacheRead"), cache_write=usage.get("cacheWrite"),
                web_searches=usage.get("webSearches"),
                outcome="connector_unavailable" if "도구 연결이 잠시 안 됩니다" in answer.get("message", "") else "ok")


def run_case(question):
    room = pilot["fresh_room"]()
    payload = json.dumps(dict(requestId=str(uuid.uuid4()), conversationId=room, message=question)).encode()
    host = pilot["HOST"]
    headers = {"Host": host, "Origin": "https://" + host, "X-Forwarded-Proto": "https",
               "Content-Type": "application/json", "Cookie": "; ".join(f"{k}={v}" for k,v in pilot["COOKIES"].items())}
    connection = http.client.HTTPConnection("127.0.0.1", 8083, timeout=250)
    try:
        start = time.monotonic()
        connection.request("POST", pilot["ENDPOINT"] + "?stream", payload, headers)
        response = connection.getresponse()
        if response.status != 200:
            return dict(outcome="http_" + str(response.status))
        if response.getheader("Content-Type", "").split(";")[0] != "application/x-ndjson":
            return dict(outcome="not_streaming")
        return measure_frames(response, room, start)
    finally:
        connection.close()


def main():
    pilot["verified_owner"]()
    def get(path):
        return json.loads(pilot["request"]("GET", path))

    session = get("/api/dashboard/codi-agent/session")
    if not (session.get("agentEngine") and session.get("toolsConnected")):
        raise RuntimeError("pilot_not_connected")
    allowed = attendance_allowed(get("/api/dashboard/codi-setup")["students"])
    complete = True
    if not allowed:
        print(json.dumps(dict(case="attendance", outcome="student_46_not_verified")), flush=True)
    cases = CASES if allowed else (*CASES[1:], RESERVE)
    for case, question in cases:
        try:
            row = run_case(question)
        except (OSError, ValueError, http.client.HTTPException, pilot["Failed"]) as error:
            row = dict(outcome=type(error).__name__)
        print(json.dumps(dict(case=case, **row)), flush=True)
        complete &= row["outcome"] == "ok"
    return complete


if __name__ == "__main__":
    try:
        sys.exit(0 if main() else 1)
    except Exception as error:
        sys.exit("pilot_preflight: " + type(error).__name__)
