# Appended to the reviewed acceptance driver. Read only the matching public-school question.
verified_owner()
require(not os.environ.get("CODI_STAGING_WIKI_URL"), "시험 Wiki 주소를 비워 주세요.")
rooms = json.loads(request("GET", "/api/dashboard/codi-agent/session"))["conversations"]
turns = [turn for room in rooms for turn in room["turns"]]
# Both samples may have failed before a turn was saved. Count only this fixed staging run.
window = [datetime.datetime.fromisoformat(value).timestamp() for value in
          ("2026-12-09T22:58:05+00:00", "2026-12-09T23:01:25+00:00")]
events = observation(*window)
for name, count in events.items():
    if name.startswith(("Codi model HTTP 502", "PILOT_MCP_RPC", "PILOT_MCP_APPROVE", "PILOT_MCP_FALLBACK")):
        print("LECTURE observation", name, count)
print("LECTURE current_room_count",len(rooms),"visible_turn_count",len(turns))
expected = {"압구정중 2학년 기말 영어 범위 찾아서 인강 만들어줘": "A",
            "압구정중 2027학년도 3학년 1학기 영어 중간고사 대비 인강 만들어줘. 아직 범위 공지는 안 나왔어.": "B"}
for turn in turns:
    if turn.get("question") in expected:
        print("LECTURE visible_case", expected[turn["question"]], "reply_present", bool(turn.get("reply")),
              "card_count",len(turn.get("cards", [])))
if len(turns) != 1 or turns[0].get("question") not in expected:
    raise SystemExit(0)
reply = turns[0]["reply"]
checks = {
    "범위 자료 요청": r"(시험.?범위|범위표|가정통신문|공지).{0,55}(올려|보내|첨부|알려.?주|보여.?주)",
    "공개 범위 확인 어려움": r"(공개|공식|범위|확인|검색).{0,55}(어렵|못했|찾지 못|없었|미확인|어려|않았|되지 않|수 없)",
    "시험 종료 언급": r"(이미|기말).{0,40}(지났|끝났|종료|치렀)",
    "학기 또는 연도 질문": r"(학기|연도|학년도).{0,30}[?？]",
    "도구 제한 언급": r"(도구|기능|커넥터|연결).{0,35}(사용할 수 없|제공하지|제한|권한)",
    "카드 제안 언급": r"승인.{0,12}카드|인강.{0,12}초안",
}
print("LECTURE wording categories", json.dumps({name: bool(re.search(pattern, reply, re.S)) for name, pattern in checks.items()}, ensure_ascii=False))
print("LECTURE reply chars", len(reply), "links", len(re.findall(r"https?://", reply)), "cards", len(turns[0]["cards"]), flush=True)

# Expose only official public board routes/IDs so reviewers can check the cited notice.
# Strip fragments and do not export login URLs, file links, arbitrary query values or text.
from urllib.parse import parse_qsl
for url in set(re.findall(r"https://[^\s<>\[\]()]+", reply)):
    parts = urlsplit(html.unescape(url).rstrip(".,"))
    host = parts.hostname or ""
    if parts.netloc != host or not re.fullmatch(r"[a-z0-9-]+\.sen\.ms\.kr", host):
        continue
    print("LECTURE official_school_host", host)
    path = parts.path
    if path in ("", "/") and not parts.query:
        print("LECTURE school_homepage_only", host)
    if not (re.fullmatch(r"/(?:[A-Za-z0-9_-]+/)*[A-Za-z0-9_-]+\.(?:do|html)",path)
            and re.search(r"board|menu|notice",path,re.I)):
        continue
    params = parse_qsl(parts.query,keep_blank_values=True)
    if any(key.lower() not in {"bbsid","bbsseq","nttid","nttsn","bbsnos","bbsno","mi","menuno","menucd",
                                "boardid","boardseq","boardno","articleid","articleno","seq","sidx","pageindex"}
           or not re.fullmatch(r"[0-9]{1,12}",value) for key,value in params):
        continue
    print("LECTURE public_board", "https://"+host+path+("?"+urlencode(params) if params else ""))
