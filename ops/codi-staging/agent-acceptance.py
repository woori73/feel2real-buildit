"""Acceptance on the Codi instance loopback. Only synthetic student 46 may be written."""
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
    print(message, flush=True)

def sql(statement):
    # Only for the test fixture and the approval plan which the tutor API does not expose.
    # systemd reads EnvironmentFile with the same parser it uses for start-codi.py.
    def option(value):
        return '"' + value.replace('\\','\\\\').replace('"','\\"').replace('\n','\\n').replace('\r','\\r') + '"'
    with tempfile.NamedTemporaryFile(mode="w",dir="/run",prefix="codi-pilot-db-") as cfg:
        os.fchmod(cfg.fileno(), 0o600)
        cfg.write("[client]\npassword=" + option(os.environ["CODI_DB_PASSWORD"]) + "\n")
        cfg.flush()
        cmd = ["mysql", "--defaults-extra-file="+cfg.name, "--protocol=TCP","--batch","--raw","-N",
               "-ucodi_staging", "-h",os.environ["CODI_DB_HOST"], "-P",os.environ.get("CODI_DB_PORT","3306"),
               "feel2real_codi_staging"]
        res=subprocess.run(cmd, input=statement.encode(), stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                           env={"PATH":"/usr/bin:/bin","HOME":"/nonexistent","LC_ALL":"C"})
    if res.returncode:
        error=re.search(r"ERROR 1045 \(28000\): Access denied for user 'codi_staging'@'[A-Za-z0-9.:-]+' \(using password: YES\)",res.stderr.decode(errors="replace"))
        raise Failed(error.group() if error else "시험 데이터 확인 실패")
    return res.stdout.decode().strip()

def book(bid):
    row=json.loads(request("GET",f"/api/tutor/easy/records/students/46?businessId={bid}"))
    require(row.get("studentId")==46,"시험 학생 46 미확인")
    return row

class Nonce(HTMLParser):
    value = None
    def handle_starttag(self, tag, attrs):
        fields = dict(attrs)
        if tag == "input" and fields.get("name") == "nonce":
            self.value = fields.get("value")

def location(path):
    redirect = urlsplit(HEADERS.get("Location") or HEADERS.get("location") or "")
    require((not redirect.netloc or (redirect.scheme=="https" and redirect.netloc==HOST)) and redirect.path==path,
            "시험 OAuth 리디렉션 확인 필요")
    return redirect.path+"?"+redirect.query

def connect(lecture=False):
    if lecture:
        require(not os.environ.get("CODI_STAGING_WIKI_URL"), "시험 Wiki 주소를 비워 주세요.")
        report("Wiki 미설정 · 웹 검색과 인강 제작 승인 카드만 판정")
    session=json.loads(request("GET","/api/dashboard/codi-agent/session"))
    require(session.get("agentEngine") is True,"시범 엔진 미활성")
    if session.get("toolsConnected"):
        return
    request("GET","/codi/agent/connect")
    page = request("GET", location("/mcp/oauth/authorize"))
    form = Nonce()
    form.feed(page.decode())
    require(form.value, "시험 원장 동의 화면 미확인")
    request("POST","/mcp/oauth/authorize",urlencode(dict(nonce=form.value,scopes=["coord:draft"],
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
    report(f"{elapsed:.3f}초 · {html.escape(str(response.get('model','')))}\n<pre>{html.escape(message)}</pre>")
    require(message, "응답 본문 없음")
    return req["requestId"],response

def confirm(answer, bid, category, grading=0):
    cards=answer.get("cards",[])
    require(len(cards)==1 and cards[0].get("status")=="review_required","승인 대기 카드 한 장 필요")
    room=str(uuid.UUID(answer["conversationId"]))
    card=str(uuid.UUID(cards[0]["id"]))
    stored=sql(f"""SELECT t.decisions FROM codi_agent_turns t JOIN codi_agent_rooms r ON t.room_id=r.id
       JOIN users u ON u.user_id=r.owner_id WHERE r.id='{room}' AND u.login_id='codi-env-pilot'
       ORDER BY t.id DESC LIMIT 1""")
    decisions=json.loads(stored)
    require(len(decisions)==1 and decisions[0]["id"]==card and decisions[0]["tool"] in {"f2r_confirm","OWNER_ATTENDANCE"},
            "서버의 승인 대상 불일치")
    job=str(uuid.UUID(decisions[0]["arguments"]["jobId"]))
    bits=sql(f"""SELECT j.plan_json FROM coord_jobs j JOIN users u ON j.user_id=u.user_id
       WHERE j.job_id='{job}' AND j.business_id={bid} AND j.kind='{category}'
       AND u.login_id='codi-env-pilot' AND j.status='review_required'""")
    require(bits, "승인할 가명 학생 작업 없음")
    plan=json.loads(bits)
    require(plan.get("studentId")==46 and plan.get("businessId")==bid, "시험 학생 46 범위 밖")
    if grading:
        require(plan.get("gradingId")==grading, "채점 번호 불일치")
    else:
        today=datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=9))).date().isoformat()
        require(plan.get("eventType")=="CHECK_IN" and plan.get("occurredAt","").startswith(today+"T15:00"), "출결 시각 불일치")
    body=dict(requestId=str(uuid.uuid4()),conversationId=room,action=dict(type="APPROVE",cardId=card))
    request("POST",ENDPOINT,body)
    request("POST",ENDPOINT,body)
    require(sql(f"SELECT status FROM coord_jobs WHERE job_id='{job}'")=="completed","확정 상태 미확인")

def attendance(bid):
    student=book(bid)
    require("준호" in student.get("name",""),"학생 46의 가명과 요청 이름 불일치")
    search=json.loads(request("POST","/api/dashboard/attendance/search",{"businessId":bid,"query":"준호"}))
    require([v.get("studentId") for v in search.get("matches",[])]==[46] and not search.get("similarName"),
            "시험 학생 46으로 단독 식별되지 않아 초안 생략")
    before=student["attendance"]
    _,reply=conversation("준호 3시에 왔어")
    require(book(bid)["attendance"]==before,"승인 전 기록 변경")
    confirm(reply,bid,"ATTENDANCE")
    after=book(bid)["attendance"]
    require(len([x for x in after if x not in before])==1,"승인·재전송 뒤 출결 건수 불일치")
    report("학생 46 · 승인 전 0건 증가 · 승인과 같은 요청 재시도 후 1건 증가")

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

def grading(bid):
    ident=sql(f"""INSERT INTO easy_grading_records(business_id,student_id,graded_on,subject_area,material,status,source)
       VALUES ({bid},46,CURRENT_DATE,'수학','가명 시범 사칙연산','PENDING','WEB'); SELECT LAST_INSERT_ID()""")
    gid=int(ident)
    report(f"가명 비교용 gradingId {gid}")
    for kind,lines in (("QUESTION",["1. 2+3=","2. 8-4=","3. 6+1=","4. 9-6="]),
                       ("ANSWER_KEY",["1. 5","2. 4","3. 7","4. 3"]),
                       ("STUDENT",["1. 5","2. 2","3. 7","4. ?"])):
        boundary=uuid.uuid4().hex
        data=(f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="pilot.png"\r\n'
              'Content-Type: image/png\r\n\r\n').encode()+png(lines)+f'\r\n--{boundary}--\r\n'.encode()
        request("POST",f"/api/tutor/easy/records/gradings/{gid}/photos?businessId={bid}&kind={kind}",
                data,"multipart/form-data; boundary="+boundary)
    _,reply=conversation(f"학생 46의 채점 대기 {gid}번 사진을 보고 문항별 정답·오답·이유를 알려줘. 읽기 어려운 답은 확인 필요로 하고 저장 초안을 만들어 줘.")
    confirm(reply,bid,"GRADING_RESULT",gid)
    require(sql(f"SELECT COUNT(*) FROM easy_grading_records WHERE grading_id={gid} AND student_id=46 AND business_id={bid} AND status='GRADED'")=="1","채점 승인 확인 실패")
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

def main():
    academy = verified_owner()
    if sys.argv[1:] == ["--owner"]:
        roster=json.loads(request("GET","/api/dashboard/codi-setup")).get("students",[])
        report("가명 시험 명단 수="+str(len(roster))+" · 46 제외 ID="+str([r["id"] for r in roster if type(r.get("id")) is int and r["id"]!=46][:8]))
        report("DB CLI " + sql("SELECT IF(DATABASE()='feel2real_codi_staging','staging','unexpected')"))
        return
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
    # Inspect only membership of the permitted synthetic student. Do not log any roster.
    try:
        setup=json.loads(request("GET","/api/dashboard/codi-setup"))
        roster=setup.get("students")
        if isinstance(roster,list):
            report("원장 앱 명단에서 학생 46 확인: "+("있음" if any(r.get("id")==46 for r in roster) else "없음"))
    except Failed as error:
        report(str(error))
    # Only create a fixture if 46 is entirely absent in the isolated schema. Never adopt an existing row.
    fixture_checked = False
    def owned_business():
        nonlocal fixture_checked
        rows=json.loads(request("GET","/api/tutor/easy/businesses"))
        matches=[r["businessId"] for r in rows if type(r.get("businessId")) is int]
        require(len(matches)==1,"시험 원장에게 연결된 단일 사업체 확인 필요")
        bid = matches[0]
        if not fixture_checked:
            fixture_checked = True
            try:
                book(bid)
            except Failed as err:
                if not str(err).startswith("HTTP 404 "):
                    raise
                require(sql("SELECT DATABASE() = 'feel2real_codi_staging' AND SUBSTRING_INDEX(CURRENT_USER(),'@',1) = 'codi_staging'") == "1",
                        "시험 DB·사용자 확인 필요")
                require(sql("SELECT COUNT(*) FROM easy_students WHERE student_id=46") == "0",
                        "학생 46이 이미 있으며 시험 원장 명단에 없어 사용 중지")
                sql(f"""START TRANSACTION;
                    INSERT INTO easy_students (student_id,name,school,status,created_by)
                    VALUES (46,'준호','가명 시험 학원','ENROLLED','codi-acceptance');
                    INSERT INTO easy_student_weekday_schedules (business_id,student_id,weekdays,created_by)
                    VALUES ({bid},46,'','codi-acceptance'); COMMIT;""")
                report("시험 DB에 가명 학생 46과 시험 사업체 연결 생성")
        book(bid)
        return bid
    cases=[("출결",lambda:attendance(owned_business())),("사진 채점",lambda:grading(owned_business())),
           ("정부지원",lambda:conversation("정부지원 공고 마감 순으로")),
           ("영어 이메일",lambda:conversation("영어 이메일 정중하게 고쳐줘\nSend me the report by tomorrow. You are late again."))]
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

if __name__=="__main__":
    try:
        main()
    except Failed as exc:
        report("미통과 · "+str(exc))
        raise SystemExit(1)
    except Exception as exc:
        report("미통과 · " + type(exc).__name__)
        raise SystemExit(1)
