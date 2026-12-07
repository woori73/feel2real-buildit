"""Acceptance on the Codi instance loopback. Only verified pilot roster members in the staging database may be used."""
import datetime
import html
import http.client
import json
import os
import re
import shlex
import struct
import tempfile
import subprocess
import time
import sys
import stat
import uuid
import zlib
from html.parser import HTMLParser
from http.cookies import SimpleCookie
from pathlib import Path
from urllib.parse import urlencode, urlsplit

ALIGN = sys.argv[1:] == ["--align-scope"]
TRANSPORT = ALIGN or sys.argv[1:] == ["--transport"]
CASE = ""
HOST = "codi-staging.feel2real.co.kr"
ENDPOINT = "/api/dashboard/codi-agent/conversation"
COOKIES = {}
HEADERS = {}
LOGIN = "codi-env-pilot"

class Failed(Exception):
    pass

def require(test, message):
    if not test:
        raise Failed(message)

def request(method, path, payload=None, media=None):
    require(path.startswith("/") and not path.startswith("//"), "잘못된 시험 경로")
    conn = http.client.HTTPConnection("127.0.0.1", 8083, timeout=170)
    headers = {"Host": HOST, "Origin": "https://" + HOST, "X-Forwarded-Proto": "https",
               "Cookie": "; ".join(f"{k}={v}" for k, v in COOKIES.items())}
    if media:
        headers["Content-Type"] = media
    elif payload is not None:
        headers["Content-Type"] = "application/json"
        payload = json.dumps(payload, ensure_ascii=False).encode()
    try:
        conn.request(method, path, payload, headers)
        response = conn.getresponse()
        HEADERS.clear()
        HEADERS.update(response.getheaders())
        for key, value in response.getheaders():
            if key.lower() == "set-cookie":
                COOKIES.update({k:v.value for k,v in SimpleCookie(value).items()})
        status, body = response.status, response.read()
        route=path.split("?")[0]
        if status >= 400:
            error=f"HTTP {status} · {route}"
            if TRANSPORT:
                try:
                    code = json.loads(body).get("code", "")
                except (ValueError, AttributeError):
                    code = ""
                code = code if re.fullmatch(r"(?:incomplete_response|provider_[a-z0-9_]{1,60})", str(code)) else ""
                raise Failed(f"HTTP {status} {code}")
            if route in (ENDPOINT, "/api/tutor/easy/records/students/46"):
                try:
                    raw=body.decode().strip()
                    parsed=json.loads(raw)
                    fields={"timestamp","status","error","path","code","message","title","detail","instance","type"}
                    if isinstance(parsed,dict) and set(parsed)<=fields and not re.search(
                        r"(?i)bearer\s|token[=:]|cookie[=:]|password[=:]|sk-ant-|eyJ[\w-]+\.", raw
                    ) and len(raw)<1800:
                        error+=" · "+html.escape(raw)
                    elif not raw:
                        error+=" · (빈 본문)"
                except (UnicodeError,ValueError):
                    if not body: error+=" · (빈 본문)"
            raise Failed(error)
        require(status >= 200, "HTTP 상태 확인 실패")
        return body
    finally:
        conn.close()

def report(message):
    if not TRANSPORT:
        print(message, flush=True)

MATERIAL = "코디 합격시험 가명 사칙연산"

def book(bid, sid):
    require(type(sid) is int and sid > 0 and sid != 46, "시험 학생 범위 확인 필요")
    row=json.loads(request("GET",f"/api/tutor/easy/records/students/{sid}?businessId={bid}"))
    require(row.get("studentId")==sid,"시험 원장 학생부 확인 실패")
    return row

class Nonce(HTMLParser):
    def __init__(self):
        super().__init__()
        self.value = None
        self.scopes = set()

    def handle_starttag(self, tag, attrs):
        fields = dict(attrs)
        if tag == "input" and fields.get("name") == "nonce":
            self.value = fields.get("value")
        if tag == "input" and fields.get("name") == "scopes":
            self.scopes.add(fields.get("value"))

def location(path):
    redirect = urlsplit(HEADERS.get("Location") or HEADERS.get("location") or "")
    require((not redirect.netloc or (redirect.scheme=="https" and redirect.netloc==HOST)) and redirect.path==path,
            "시험 OAuth 리디렉션 확인 필요")
    return redirect.path+"?"+redirect.query

def connect(lecture=False, consent_scopes=None):
    if lecture:
        require(not os.environ.get("CODI_STAGING_WIKI_URL"), "시험 Wiki 주소를 비워 주세요.")
        report("Wiki 미설정 · 웹 검색과 인강 제작 승인 카드만 판정")
    session=json.loads(request("GET","/api/dashboard/codi-agent/session"))
    require(session.get("agentEngine") is True,"시범 엔진 미활성")
    if session.get("toolsConnected") and consent_scopes is None:
        return
    request("GET","/codi/agent/connect")
    page = request("GET", location("/mcp/oauth/authorize"))
    form = Nonce()
    form.feed(page.decode())
    require(form.value, "시험 원장 동의 화면 미확인")
    selected = consent_scopes or ["coord:draft"]
    require(set(selected) <= form.scopes, "시험 원장 동의 화면의 범위 불일치")
    request("POST","/mcp/oauth/authorize",urlencode(dict(nonce=form.value,scopes=selected,
            sensitiveAcknowledged="true"),doseq=True).encode(),"application/x-www-form-urlencoded")
    request("GET", location("/codi/agent/authorized"))
    require(json.loads(request("GET","/api/dashboard/codi-agent/session")).get("toolsConnected"), "시험 MCP 동의 실패")

def conversation(text):
    req = dict(requestId=str(uuid.uuid4()),message=text)
    start = time.monotonic()
    response=json.loads(request("POST",ENDPOINT,req))
    elapsed=time.monotonic()-start
    message=response.get("message","")
    # Only the rendered answer, not transport data, cards, cookie, tool arguments or request headers.
    message=re.sub(r'(?i)(bearer\s+\S+|eyJ[\w-]+\.[\w-]+\.[\w-]+|(?:token|code|ticket|secret)=[^\s&)]+)', '[가림]',message)
    if TRANSPORT:
        flags = {
            "cards": len(response.get("cards",[])), "outage_notice": "도구 연결이 잠시 안 됩니다" in message,
            "attendance_time": "15:00" in message or "오후 3시" in message,
            "already": "이미" in message, "rule": response.get("model") == "출결 규칙",
            "table_rows": sum(1 for line in message.splitlines() if line.strip().startswith("|")),
            "date": bool(re.search(r"\d+월|\d{1,2}/\d{1,2}|\d{4}-\d{2}-", message)),
            "english_report": bool(re.search(r"(?is)(?:could|would|please).{0,180}report",message)),
            "tomorrow": "tomorrow" in message.lower(), "review_needed": "확인 필요" in message,
            "asks_upload": bool(re.search(r"(?:사진|이미지).{0,25}(?:다시 올려|볼 수 없|보이지 않|전달되지|첨부해|올려 주)", message)),
            "says_graded": "채점 결과" in message,
            "says_no_notices": bool(re.search(r"공고.{0,30}(?:없|0건)",message)),
            "per_item": all(str(i)+"번" in message or str(i)+"." in message or "| "+str(i) in message for i in range(1,5)),
        }
        if CASE == "정부지원":
            lines = [line for line in message.splitlines() if "|" in line]
            headers = ["사업명","대상","마감","지원","확인","링크"]
            flags["columns"] = any(all(word in line for word in headers) for line in lines)
            titles = ["스마트기기 대여", "온라인 홍보 교육", "교육자료 인쇄 지원"]
            rows = [next((i for i,line in enumerate(lines) if title in line), -1) for title in titles]
            flags["deadline_order"] = all(i >= 0 for i in rows) and rows == sorted(set(rows))
            flags["linked_examples"] = sum(any(title in line and "https://www.bizinfo.go.kr" in line for line in lines) for title in titles)
        print("OBS ANSWER", CASE, f"{elapsed:.3f}", json.dumps(flags, separators=(",",":")), flush=True)
        if CASE == "정부지원":
            require(flags["columns"] and flags["deadline_order"] and flags["linked_examples"]==3,"예시 공고 마감순·여섯 열·링크 확인 필요")
        require(message,"응답 본문 없음")
        return req["requestId"],response
    report(f"{elapsed:.3f}초 · {html.escape(str(response.get('model','')))}\n<pre>{html.escape(message)}</pre>")
    require(message, "응답 본문 없음")
    return req["requestId"],response

def approve(answer, expected):
    cards=answer.get("cards",[])
    require(len(cards)==1 and cards[0].get("status")=="review_required"
            and expected(cards[0].get("summary","")), "시험 대상과 일치하는 승인 카드 한 장 필요")
    body=dict(requestId=str(uuid.uuid4()),conversationId=str(uuid.UUID(answer["conversationId"])),
              action=dict(type="APPROVE",cardId=str(uuid.UUID(cards[0]["id"]))))
    request("POST",ENDPOINT,body)
    request("POST",ENDPOINT,body)

def seoul_day():
    return datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=9))).date().isoformat()

def attendance(bid, roster):
    # Use the same utterance as the owner's Claude-app comparison, on isolated pilot data.
    name = "준호"
    if not any(student["name"] == name for student in roster):
        draft = json.loads(request("POST", "/api/dashboard/codi-setup/imports", {
            "requestId": str(uuid.uuid4()), "rows": [{"name": name, "className": "코디 합격시험 가명반"}]}))
        lines = draft["summary"]["rows"]
        require(len(lines) == 1 and lines[0]["status"] == "NEW", "가명 비교 학생 등록 초안 미확인")
        job = str(uuid.UUID(draft["jobId"]))
        request("POST", "/api/dashboard/codi-setup/imports/" + job + "/confirm", {"planHash": draft["planHash"]})
    members = json.loads(request("GET","/api/dashboard/codi-setup"))["students"]
    ids = [s["id"] for s in members if s["name"] == name]
    require(len(ids) == 1 and type(ids[0]) is int and ids[0] > 0 and ids[0] != 46, "가명 비교 학생 한 명 필요")
    sid = ids[0]
    before = book(bid,sid)["attendance"]
    text = "준호 3시에 왔어"
    report("입력 · "+text+" · 가명 학생 "+str(sid))
    _,reply=conversation(text)
    require(reply.get("model")=="출결 규칙", "규칙 출결 초안 확인 필요")
    require(book(bid,sid)["attendance"]==before,"승인 전 기록 변경")
    masked=name[:1]+("○" if len(name)==2 else "○"*(len(name)-2)+name[-1:])
    allowed={person+" · "+time+" · 등원" for person in (name,masked) for time in ("15:00", seoul_day()+" 15:00")}
    if TRANSPORT and any(e["eventType"] == "CHECK_IN" and e["occurredAt"].startswith(seoul_day()+"T15:00") for e in before):
        # A repeated benchmark must not add a second copy of an already verified attendance event.
        print("OBS ATTENDANCE already_present baseline_unchanged cards",len(reply.get("cards",[])), flush=True)
        return
    approve(reply,lambda summary: summary in allowed)
    after=book(bid,sid)["attendance"]
    delta=[x for x in after if x not in before]
    require(len(delta)==1 and delta[0]["eventType"]=="CHECK_IN"
            and delta[0]["occurredAt"].startswith(seoul_day()+"T15:00"),"학생부 시각·1건 증가 확인 실패")
    report("학생부 확인 · 승인 전 0건 증가 · 승인·재전송 후 오늘 15:00 등원 1건 증가")

# Hand-drawn synthetic exercise sheet. No student files are uploaded by the runner.
FONT={"0":"111101101101111","1":"010110010010111","2":"111001111100111","3":"111001111001111",
      "4":"101101111001001","5":"111100111001111","6":"111100111101111","7":"111001001001001",
      "8":"111101111101111","9":"111101111001111","+":"000010111010000","-":"000000111000000",
      ".":"000000000000010","=":"000111000111000","?":"111001011000010"}
def png(lines):
    width,height,scale=570,260,7
    pixels=[bytearray([255])*width for _ in range(height)]
    for line,s in enumerate(lines):
        for c,ch in enumerate(s):
            for i,bit in enumerate(FONT.get(ch,"0"*15)):
                if bit=="1":
                    x,y=18+4*scale*c+(i%3)*scale,12+line*63+(i//3)*scale
                    for n in range(scale):
                        pixels[y+n][x:x+scale]=bytes([0])*scale
    def chunk(name,data):
        return struct.pack(">I",len(data))+name+data+struct.pack(">I",zlib.crc32(name+data)&0xffffffff)
    return b"\x89PNG\r\n\x1a\n"+chunk(b"IHDR",struct.pack(">II5B",width,height,8,0,0,0,0))+chunk(b"IDAT",zlib.compress(b"".join(b"\x00"+p for p in pixels)))+chunk(b"IEND",b"")

def grading(bid, roster):
    fixtures=[]
    for student in roster:
        for record in book(bid,student["id"])["gradings"]:
            if record["material"]==MATERIAL and record["status"]=="PENDING":
                fixtures.append((student["id"],student["name"],record))
    require(len(fixtures)==1,"가명 학원에 연결된 합격시험용 채점 대기 건 한 개 필요")
    sid,name,record=fixtures[0]
    gid=record["gradingId"]
    existing={photo["kind"] for photo in record["photos"]}
    report(f"가명 비교용 학생 {sid} · gradingId {gid}")
    for kind,lines in (("QUESTION",["1. 2+3=","2. 8-4=","3. 6+1=","4. 9-6="]),
                       ("ANSWER_KEY",["1. 5","2. 4","3. 7","4. 3"]),
                       ("STUDENT",["1. 5","2. 2","3. 7","4. ?"])):
        if kind in existing: continue
        boundary=uuid.uuid4().hex
        data=(f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="pilot.png"\r\n'
              'Content-Type: image/png\r\n\r\n').encode()+png(lines)+f'\r\n--{boundary}--\r\n'.encode()
        request("POST",f"/api/tutor/easy/records/gradings/{gid}/photos?businessId={bid}&kind={kind}",
                data,"multipart/form-data; boundary="+boundary)
    text=f"{name} 학생의 채점 대기 {gid}번 사진을 보고 문항별 정답·오답·이유를 알려줘. 읽기 어려운 답은 확인 필요로 하고 저장 초안을 만들어 줘."
    report("입력 · "+html.escape(text))
    _,reply=conversation(text)
    if TRANSPORT:
        answer = reply.get("message","")
        rows = re.split(r"(?m)^\s*(?:[|>*#-]\s*)*(?:문항\s*|문제\s*|Q)?([1-4])(?:\s*번|[.)]|\s*\|)", answer)
        verdicts = dict(zip(rows[1::2],rows[2::2]))
        correct = r"정답|정확|맞|정해|[✅⭕○]|correct"
        wrong = r"오답|틀|불일치|[❌✗×]|incorrect"
        unclear = r"확인.{0,4}필요|판독.{0,4}(?:불가|어려)|보류|불명|읽기 어려"
        checked = [bool(re.search(pattern,verdicts.get(str(i),""),re.I)) for i,pattern in
                   enumerate([correct,wrong,correct,unclear],1)]
        print("OBS GRADE items_checked",checked,"cards",len(reply.get("cards",[])), flush=True)
        require(all(checked), "문항별 정오·확인 필요 판정 확인 필요")
        before = {g["gradingId"]:g["status"] for g in book(bid,sid)["gradings"]}
        require(before.get(gid)=="PENDING", "승인 전 학생부 상태 변경")
    masked=name[:1]+"○"*(max(1,len(name)-2))+(name[-1:] if len(name)>2 else "")
    approve(reply,lambda summary: (name in summary or masked in summary) and "채점 결과" in summary and "수학" in summary)
    require(any(x["gradingId"]==gid and x["status"]=="GRADED" for x in book(bid,sid)["gradings"]),
            "가명 시험지 채점 확정 확인 실패")
    if TRANSPORT:
        records=book(bid,sid)["gradings"]
        after={g["gradingId"]:g["status"] for g in records}
        changed=[key for key in before.keys()|after.keys() if before.get(key)!=after.get(key)]
        row=next(g for g in records if g["gradingId"]==gid)
        require(changed==[gid] and row.get("totalCount")==4 and row.get("correctCount")==2,
                "승인 후 채점 1건 및 정답 수 확인 필요")
        print("OBS GRADE confirmed=1 items=4 correct=2",flush=True)
    report("같은 가명 채점 한 건에 확정 · Claude 앱 동일 사진 비교 필요")

def verified_owner():
    login_file = Path("/etc/f2r-codi-staging/secrets/pilot-login")
    st = login_file.lstat()
    require(stat.S_ISREG(st.st_mode) and stat.S_IMODE(st.st_mode) == 0o600 and st.st_uid == 0 and st.st_gid == 0 and st.st_size > 0,
            "호스트 로그인 파일 확인 필요")
    # The file was provisioned by printf; keep every character, including any whitespace.
    password = login_file.read_bytes().decode()
    request("POST", "/api/auth/login", {"loginId": LOGIN, "password": password})
    del password
    require("STAGING_ACCESS_TOKEN" in COOKIES, "시험 원장 로그인 쿠키 확인 실패")
    me = json.loads(request("GET", "/api/auth/me"))
    require(me.get("loginId") == LOGIN and me.get("role") in ("TUTOR","ADMIN")
            and type(me.get("userId")) is int and me["userId"] > 0
            and not me.get("passwordChangeRequired"), "시험 원장 계정 확인 필요")
    if TRANSPORT:
        print("OBS PILOT_ROLE", me["role"], flush=True)
    context = json.loads(request("GET", "/academycraft/api/rea/integration/context"))
    academy = context.get("builditAcademyId")
    require(context.get("role") == "ACADEMY_OWNER" and type(academy) is int and 0 < academy < 10**18,
            "원장 권한 또는 F2R 소유 학원 미확인")
    report("시험 원장 user_id=%d role=ACADEMY_OWNER builditAcademyId=%d" % (me["userId"], academy))
    return academy

def set_pilot_academy(academy):
    path = Path("/etc/f2r-codi-staging/runtime.env")
    st = path.lstat()
    require(stat.S_ISREG(st.st_mode) and st.st_uid == 0 and stat.S_IMODE(st.st_mode)==0o600, "시험 환경 파일 권한 확인 필요")
    original = path.read_bytes()
    key = b"CODI_APP_PILOT_ACADEMY_ID="
    lines = [line for line in original.splitlines(keepends=True) if not line.startswith(key)]
    modified = b"".join(lines).rstrip(b"\n") + b"\n" + key + str(academy).encode() + b"\n"
    def replace(content):
        with tempfile.NamedTemporaryFile(dir=path.parent, delete=False) as f:
            name = f.name
            try:
                os.fchown(f.fileno(), st.st_uid, st.st_gid)
                f.write(content)
                f.flush()
                os.fsync(f.fileno())
                os.replace(name, path)
            finally:
                if os.path.exists(name): os.unlink(name)
    def restart():
        subprocess.run(["systemctl", "restart", "codi-staging.service"], check=True)
        for _ in range(60):
            try:
                if json.loads(request("GET","/actuator/health")).get("status")=="UP": return
            except (OSError, Failed, ValueError, http.client.HTTPException):
                pass
            time.sleep(3)
        raise Failed("시험 서비스 헬스 복귀 실패")
    if original != modified:
        replace(modified)
        try:
            restart()
            require(json.loads(request("GET", "/api/dashboard/codi-agent/session")).get("agentEngine") is True, "허용 학원 재진입 확인 실패")
        except Exception:
            replace(original)
            restart()
            raise
    report("시험 학원 %d 허용 목록 적용 확인" % academy)

def active_scopes():
    grants = json.loads(request("GET", "/api/mcp/connections"))
    active = {"reference": set(), "app": set()}
    for grant in grants:
        name = str(grant.get("name","")).casefold()
        if grant.get("revoked") or ("claude" not in name and name != "코디 앱"):
            continue
        expires = datetime.datetime.fromisoformat(str(grant["expires_at"]).replace("Z","+00:00"))
        if expires.tzinfo is None:
            expires = expires.replace(tzinfo=datetime.timezone(datetime.timedelta(hours=9)))
        if expires <= datetime.datetime.now(datetime.timezone.utc):
            continue
        scopes = str(grant.get("scopes","")).split()
        if all(re.fullmatch(r"[a-z][a-z0-9_:-]{0,48}", v) for v in scopes):
            active["app" if name == "코디 앱" else "reference"].add(tuple(sorted(scopes)))
    return active

def main():
    academy = verified_owner()
    if ALIGN:
        expected = ("coord:draft", "offline_access", "parent-notice:draft")
        active = active_scopes()
        require(active["reference"] == {expected}, "Claude 기준 동의 범위 확인 필요")
        connect(consent_scopes=list(expected))
        require(expected in active_scopes()["app"], "코디 동의 범위 확인 실패")
        print("OBS consent verified", ",".join(expected), flush=True)
        return
    if sys.argv[1:] == ["--owner"]:
        roster=json.loads(request("GET","/api/dashboard/codi-setup")).get("students",[])
        report("가명 시험 명단 수="+str(len(roster))+" · 46 제외 ID="+str([r["id"] for r in roster if type(r.get("id")) is int and r["id"]!=46][:8]))
        return
    if not TRANSPORT:
        set_pilot_academy(academy)
    session=json.loads(request("GET","/api/dashboard/codi-agent/session"))
    require(session.get("agentEngine"),"시범 엔진 비활성")
    try:
        connect(lecture=sys.argv[1:] == ["--lecture"])
    except Failed as e:
        report(str(e))
    if sys.argv[1:] == ["--lecture"]:
        started = time.monotonic()
        try:
            _, reply = conversation("압구정중 2학년 기말 영어 범위 찾아서 인강 만들어줘")
            draft = any(c.get("status") == "review_required" and "인강 제작 요청" in str(c.get("summary", "")) for c in reply.get("cards", []))
            report("인강 제작 승인 카드 " + ("있음" if draft else "없음"))
            require(draft, "인강 제작 승인 카드 없음")
            require("http" in reply.get("message", "") or "/problem-generator/wiki" in reply.get("message",""), "출처 링크 없음")
        finally:
            report(f"5번 경과 {time.monotonic()-started:.3f}초")
        return
    businesses=json.loads(request("GET","/api/tutor/easy/businesses"))
    require(len(businesses)==1 and type(businesses[0].get("businessId")) is int,"단일 시험 사업체 필요")
    bid=businesses[0]["businessId"]
    setup=json.loads(request("GET","/api/dashboard/codi-setup"))
    roster=[s for s in setup["students"] if type(s.get("id")) is int and s["id"]>0 and s["id"]!=46]
    cases=[("출결",lambda:attendance(bid,roster)),("사진 채점",lambda:grading(bid,roster)),
           ("정부지원",lambda:conversation("정부지원 공고 마감 순으로")),
           ("영어 이메일",lambda:conversation("영어 이메일 정중하게 고쳐줘\nSend me the report by tomorrow. You are late again."))]
    if TRANSPORT:
        return observe(cases)
    journal_start = int(time.time())
    failed=False
    for name,case in cases:
        report("### "+name)
        started=time.monotonic()
        try:
            case()
        except Exception as e:
            failed=True
            report("미통과 · "+(str(e) if isinstance(e,Failed) else type(e).__name__))
        finally:
            report(f"항목 경과 {time.monotonic()-started:.3f}초")
    control_started=time.monotonic()
    try:
        control=json.loads(request("POST","/api/dashboard/assistant/v1/conversation", {
            "mode":"general","webSearch":False,"message":"영어 이메일 정중하게 고쳐줘: Send me the report by tomorrow. You are late again."
        }))
        require(bool(control.get("message")), "일반 대화 응답 본문 없음")
        report(f"대조군 · 일반 대화 MCP 없이 HTTP 200 · {time.monotonic()-control_started:.3f}초")
    except Failed as err:
        report(f"대조군 · 일반 대화 MCP 없이 {err} · {time.monotonic()-control_started:.3f}초")
    logs = subprocess.check_output(["journalctl", "-u", "codi-staging.service", "--since", "@"+str(journal_start),
                                    "--no-pager", "-o", "json"], text=True)
    for line in logs.splitlines():
        row = json.loads(line)
        diagnostic = re.search(r"Codi model HTTP 502 route=(?:general|mcp) code=[a-z_0-9]+$", str(row.get("MESSAGE","")))
        if diagnostic:
            stamp = datetime.datetime.fromtimestamp(int(row["__REALTIME_TIMESTAMP"])/1000000, datetime.timezone.utc)
            report("journal " + stamp.isoformat() + " " + diagnostic.group())
    require(not failed,"실행 실패 항목 있음")
    report("응답 수집 완료 · 내용과 속도는 원장 비교표에서 판정")

def observation(start, end):
    # Parse only structured fields in memory, never export raw service logs.
    from collections import Counter
    rows = subprocess.check_output(["journalctl", "-u", "codi-staging.service", "--since",
        f"@{start:.6f}", "--until", f"@{end:.6f}", "-o", "json", "--no-pager"],text=True)
    counts = Counter()
    for line in rows.splitlines():
        message = json.loads(line).get("MESSAGE","")
        match = re.search(r"\b(PHOTO_DIRECT images=[0-9]+ cached=last|PHOTO_STRUCTURE result=(?:array|string|other) text=[0-9]+ image=[0-9]+ other=[0-9]+ error=(?:true|false)|POST400 method=[a-zA-Z0-9_$./-]+ reason=[a-z_]+(?: version=[0-9a-z-]+)?|MCP_RESULT (?:government items=-?[0-9]+|grading images=[0-9]+|error tool=[a-zA-Z_0-9]+)|MCP_AUTH (?:outbound present=(?:true|false) resource=https://codi-staging\.feel2real\.co\.kr/mcp|legacy=access_db credential=(?:turn|other) reason=invalid_token|accepted credential=(?:turn|access) scopes=[a-z0-9_:,.-]*|denied layer=(?:filter|controller) credential=(?:turn|access|missing) code=[a-z_]+)|PILOT_MCP_HTTP [A-Z]+ [0-9]{3}|PILOT_MCP_RPC (?:initialize|tools/list|tools/call)|PILOT_MCP_(?:TOOL|APPROVE) [A-Za-z0-9_]+|PILOT_MCP_FALLBACK|Codi model HTTP 502 route=(?:mcp|general) code=[a-z0-9_]+)$", message)
        if match: counts[match[1]] += 1
    return counts

def observe(cases):
    global CASE
    # An unauthenticated loopback control establishes that every HTTP method is observed.
    mark = time.time()
    try: request("HEAD","/mcp")
    except Failed: pass
    time.sleep(0.4)
    control = observation(mark, time.time())
    require(any(k.startswith("PILOT_MCP_HTTP HEAD ") for k in control), "계측기 양성 대조 실패")
    print("OBS CONTROL positive (excluded from counts)", flush=True)
    print("OBS CLAUDE_REFERENCE", sorted(active_scopes()["reference"]), flush=True)
    windows=[]
    for CASE,case in cases:
        begin = time.time()
        outcome = "ok"
        try: case()
        except Failed as e: outcome = str(e)
        except Exception as e: outcome = type(e).__name__
        end = time.time()
        windows.append((CASE,begin,end,outcome))
    time.sleep(1)
    failed = False
    for name,begin,end,outcome in windows:
        counts = observation(begin,end)
        if name == "정부지원" and outcome == "ok":
            require_tool = counts["PILOT_MCP_TOOL f2r_gov_support_list"] > 0 and any(
                k.startswith("MCP_RESULT government items=") and not k.endswith("=-1") for k in counts)
            if not require_tool: outcome = "공개 공고 MCP 결과 미확인"
        print("OBS CASE",name,f"{end-begin:.3f}",outcome, json.dumps(counts), flush=True)
        if outcome != "ok": failed = True
    print("OBS TOTAL",json.dumps(observation(windows[0][1],time.time())),flush=True)
    require(not failed,"수용 시험 실패")

if __name__=="__main__":
    try:
        main()
    except Failed as exc:
        print("미통과 · "+str(exc), flush=True)
        raise SystemExit(1)
    except Exception as exc:
        report("미통과 · " + type(exc).__name__)
        raise SystemExit(1)
