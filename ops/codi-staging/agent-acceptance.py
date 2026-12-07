"""Acceptance on the Codi instance loopback. Only synthetic student 46 may be written."""
import datetime
import html
import http.client
import json
import os
import re
import shlex
import struct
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
        require(200 <= status < 400, f"HTTP {status} · {path.split('?')[0]}")
        return body
    finally:
        conn.close()

def report(message):
    print(message, flush=True)

def db_config():
    values = {}
    for line in Path("/etc/f2r-codi-staging/runtime.env").read_text().splitlines():
        key, _, raw = line.partition("=")
        if key in {"CODI_DB_HOST","CODI_DB_PORT","CODI_DB_PASSWORD"}:
            values[key] = shlex.split(raw)[0] if raw[:1] in ("'", '"') else raw
    return values

def sql(statement):
    c = db_config()
    cmd = ["mysql", "--no-defaults", "--protocol=TCP", "--batch","--raw","-N","-ucodi_staging","-h",c["CODI_DB_HOST"],
           "-P", c.get("CODI_DB_PORT","3306"), "feel2real_codi_staging"]
    result = subprocess.run(cmd, input=statement.encode(), stdout=subprocess.PIPE, stderr=subprocess.DEVNULL,
                            env=dict(os.environ, MYSQL_PWD=c["CODI_DB_PASSWORD"]))
    require(result.returncode == 0, "시험 DB 검증 실패")
    return result.stdout.decode().strip()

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

def connect():
    session=json.loads(request("GET","/api/dashboard/codi-agent/session"))
    require(session.get("agentEngine") is True,"시범 엔진 미활성")
    if session.get("toolsConnected"):
        return
    request("GET","/codi/agent/connect")
    page = request("GET", location("/mcp/oauth/authorize"))
    form = Nonce()
    form.feed(page.decode())
    require(form.value, "시험 원장 동의 화면 미확인")
    request("POST","/mcp/oauth/authorize",urlencode(dict(nonce=form.value,scopes="coord:draft",
            sensitiveAcknowledged="true")).encode(),"application/x-www-form-urlencoded")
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
    require(sql("SELECT COUNT(*) FROM easy_students WHERE student_id=46 AND name LIKE '%준호%'")=="1",
            "시험 학생 46의 가명이 준호와 일치하지 않아 쓰기 생략")
    count=f"SELECT COUNT(*) FROM easy_attendance_events WHERE business_id={bid} AND student_id=46"
    before=int(sql(count))
    _,reply=conversation("준호 3시에 왔어")
    require(int(sql(count))==before,"승인 전 기록 발견")
    confirm(reply,bid,"ATTENDANCE")
    require(int(sql(count))==before+1,"승인·재전송 뒤 출결 건수 불일치")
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

def main():
    academy = verified_owner()
    if sys.argv[1:] == ["--owner"]:
        return
    session=json.loads(request("GET","/api/dashboard/codi-agent/session"))
    require(session.get("agentEngine"),"시범 엔진 비활성")
    try:
        connect()
    except Failed as e:
        report(str(e))
    def owned_business():
        require(sql("SELECT DATABASE()")=="feel2real_codi_staging","시험 DB 확인 실패")
        b=sql("""SELECT DISTINCT l.business_id FROM academy_easy_business_links l JOIN academies a ON a.academy_id=l.academy_id
                 JOIN users u ON u.user_id=a.tutor_user_id JOIN easy_classes c ON c.business_id=l.business_id
                 JOIN easy_class_members m ON m.class_id=c.class_id WHERE u.login_id='codi-env-pilot' AND m.student_id=46""")
        require(b.isdigit(),"시험 원장 학원·학생 46 연결 확인 필요")
        return int(b)
    cases=[("출결",lambda:attendance(owned_business())),("사진 채점",lambda:grading(owned_business())),
           ("정부지원",lambda:conversation("정부지원 공고 마감 순으로")),
           ("영어 이메일",lambda:conversation("영어 이메일 정중하게 고쳐줘\nSend me the report by tomorrow. You are late again."))]
    failed=False
    for name,case in cases:
        report("### "+name)
        try:
            case()
        except Exception as e:
            failed=True
            report("미통과 · "+(str(e) if isinstance(e,Failed) else type(e).__name__))
    require(not failed,"실행 실패 항목 있음")
    report("응답 수집 완료 · 내용과 속도는 원장 비교표에서 판정")

if __name__=="__main__":
    try:
        main()
    except Failed as exc:
        report("미통과 · "+str(exc))
        raise SystemExit(1)
