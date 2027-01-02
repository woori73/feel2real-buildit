## 지수선물 시세 조회

- GET /futures?month=YYYY-MM&kind=month-bars 또는 kind=year-bars (ADMIN, private no-store). 저장된 월별 또는 연간 주간 1분봉 CSV. contract,date,time,open,high,low,close,volume 순이며 날짜와 시간은 한국 기준. 미수신 자료는 채우지 않고 자료가 없으면 헤더만 반환.

- GET /futures (ADMIN, private no-store) 월별 수집 현황과 권한이 있는 제작소 자료 목록. month=YYYY-MM 선택 가능. day=YYYY-MM-DD 및 kind=bars 또는 book 지정 시 해당 일자 자료 CSV. 잘못된 입력 400, 권한 없음 403, 파일 없음 404.
  - 화면 맨 위 「가상 기록」(2026-12-29)은 고정한 규칙의 모의 손익이다. 주문 기능은 없다. 규칙 값은 공개 저장소에 두지 않고 제작소 작업 `codi-trading-paper-rules`의 최신 파일(`f2r-paper/1`)에서 읽는다.
  - `GET /api/admin/futures?month=YYYY-MM`(ADMIN) 그 달 수집 현황 `days`, 가상 기록 합계 `paper`, 최근 기록 `recent`, 아침 자동 모의 매매 `auto`, 콜·풋 수집 횟수 `options`, 초 단위 체결 수신 현황 `ticks`, 투자자별 수집 현황과 최근 순매수 `investors`(`days`·`latest`). `GET /api/admin/futures/options?day=YYYY-MM-DD`(ADMIN) 하루치 콜·풋 표 CSV(gzip). `GET /api/admin/futures/ticks?day=YYYY-MM-DD&from=HH:mm&to=HH:mm`(ADMIN) 선물 체결 CSV(gzip, `from`·`to`는 선택). `GET /api/admin/futures/investors?day=YYYY-MM-DD&from=HH:mm&to=HH:mm`(ADMIN) 외국인·기관·개인의 선물·콜·풋 매매 누계 CSV(gzip, `from`·`to`는 선택). `GET /api/admin/futures/bars?year=YYYY`(ADMIN) 한 해 1분봉 CSV(gzip). 모두 MCP 읽기 목록(read-policy, wemade)에 있어 관리자 연결로 읽는다.
  - 장중에는 `band-follow`·`band-follow-open`·`band-follow-line`·`band-follow-long`·`band-follow-fresh`·`band-turn`·`band-both`·`band-swing`·`band-ride`(BOLL) 규칙도 서버가 봉이 끝날 때마다 보고 모의로 들어가고 나온다(하루 여러 번, 규칙마다 한 계약, 손절은 1초마다 확인). 가상 기록과 같은 계산을 쓰고 증권사로 주문을 보내는 코드는 없다. BOLL에 `openSide`를 켜면 그날 시가를 넘어선 쪽 돌파만, `lines`에 봉 개수들을 적으면 그 평균 가격선이 뚫은 방향으로 늘어선 돌파만(첫 값 1은 봉 종가), `fresh`를 켜면 오늘 새 고점·저점까지 넘은 돌파만 따라간다. `wideStep`·`wide`를 적으면 긴 봉 밴드의 반대쪽에서 돌아서는 돌파만 따라가고, `ride`를 적으면 돌파 대신 가격선들이 늘어선 채 그쪽 밴드 선과 함께 움직이기 시작한 봉을 따라가며, `mode`가 `BOTH`이면 밴드 안에서 양쪽으로 매매하다 뚫리면 그쪽으로 돌려 따라가며, `FADE`이면 앞 봉의 밴드 선에 걸어 둔 값으로 들어가 반대 선에서 뒤집고 밖에서 끝나면 나온다. `GAPWAIT`(`gap-wait`)은 개장 뒤 정한 분 동안 전일 종가 쪽으로 움직인 날만 그쪽으로 들어가며 `gap-long`과 함께 장중에 지켜본다.
  - 아침에는 `gap-long`·`gap-wait`·`gap-small` 규칙을 1초마다 지켜본다(규칙마다 하루 한 번). GAPWAIT에 `rise`를 적으면 갭이 전일 종가의 그 % 이상인 날만, `lean`을 적으면 갭이 전일 고가와 저가 차이의 그 배수보다 작은 날만 들어간다.
  - `GET /admin/futures/chart`(ADMIN) 볼밴 차트 화면. `GET /api/admin/futures/chart?days=`(1~30, 기본 30) → `{days:[{date, start, bars:[[개장부터 센 분, 시가, 고가, 저가, 종가, 거래량]]}], live}` 최근 거래일들의 1분봉(월물이 바뀐 앞날도 그대로 이어 붙임, 15:45 마감 동시호가는 바로 앞 분에 붙임)이며 장중이면 오늘 지금까지도 든다.
  - `GET /api/admin/futures/pair?price=&expiry=&strike=`(ADMIN) 차트 아래에 함께 그릴 콜·풋 → `{choices:[{code,name,day}], expiry, strike, call:{code,minute,days}, put:{…}}`. `price`(지금 선물 가격)에 가장 가까운, 콜·풋이 다 있는 행사가를 고르고 보던 `strike`가 2포인트 안이면 그대로 둔다. `days`는 위 차트와 같은 모양으로 직전 거래일과 오늘. 1분봉을 못 받으면 5분마다 모은 가격으로 잇고 `minute`이 false. 모은 표가 없으면 `call`·`put`이 null.
  - `GET /api/admin/futures/hand`(ADMIN) 원장이 직접 누른 모의 매매 → `{day, open, trades:[{seq,side,entryAt,entry,exitAt,exit,reason,points,won}], rivals:[{name,trades,won,holding}], total:{trades,wins,won}, ride}`. 쉬는 날은 직전 거래일. `ride`는 차트에 함께 움직이는 자리를 표시하는 데 쓰며 규칙에 없으면 null. `POST` 같은 주소 `{act}`(BUY·SELL·CLOSE) 누른 순간의 실제 호가로 한 계약을 적고 같은 모양으로 답한다. 장이 닫혔거나 호가가 없으면 409 `{message}`. 연속 거래 마지막 분에 남은 계약은 자동으로 정리한다. 기록만 하며 증권사로 주문을 보내는 코드는 없다.
  - 평일 개장 1분 전부터 서버가 `gap-long` 규칙을 지켜보며 모의로 들어가고 나온다(하루 한 번, 한 계약, 실제 호가 계산). 증권사로 주문을 보내는 코드는 없다.
  - 규칙 모양은 GAP·BREAKOUT·CLOCK·BAND(시가에서 정한 폭에 닿을 때, `turn`이 있으면 돌아서는 것까지 확인)·LEAN(초반이 한쪽으로 치우친 날)·WINDOW(정한 시간대의 폭을 벗어날 때)이다. `days`가 `EXPIRY`면 옵션 만기날(월·목, 쉬는 날이면 앞 거래일), `EVE`면 만기 전날에만 적는다.
  - 콜·풋 표는 장중 5분마다 가까운 만기 둘과 월물을 받아 DB `futures_option_boards`에 남긴다. 조회만 한다.
  - 선물 체결은 KIS 실시간 연결(`H0IFCNT0`)로 장중 내내 받아 1분마다 DB `futures_ticks`에 남긴다. 지난 날짜는 받을 수 없다.
  - 분봉은 16:05·17:05·20:05에 받고 지난 일주일의 「일부 빠짐」 날을 다시 받는다. 호가는 10초마다 적는다. 분봉과 호가는 DB `futures_daily_data`에도 남긴다.

## 회원 포인트 (V1280, 2026-12-25)

오류는 `{message}` 한 줄. 응답은 `Cache-Control: private, no-store`.

회원(로그인):
- `GET /points` 화면(`?from=debt`: 채무조정 회원 앱에서 열면 충전과 내역만). `GET /api/points` → `{balance, refundable, periods[{until, paid, amount}], ended[…], late:{points, won}, products[], entries[], charges[], exams[]}`. `balance`는 기한이 남은 포인트, `periods`는 끝나는 날짜별 남은 포인트, `ended`는 쓰지 않고 지난 것, `late`는 1년이 지나 돌려받을 수 있는 충전 포인트와 보낼 돈
- `POST /api/points/charges {amount, depositor, guardianOk}`(1,000~100,000원, 1,000원 단위. `guardianOk`(만 19세 이상 또는 보호자 동의)가 true가 아니면 400) · `POST /api/points/charges/{id}/cancel`
- `POST /api/points/exams`(multipart `school, grade(1·2), subject, term, files[]`) — 이미 받은 시험·파일은 409
- `POST /api/points/products/{id}/buy` — 이미 받은 것은 다시 빼지 않음, 모자라면 409 · `GET /points/products/{id}.pdf`(받은 회원·관리자만, 아니면 404)
- 자료실(V1284): `GET /library` 화면 · `GET /api/library` → `{balance, teacher, items[{id, title, kind, grade, subject, book, unit, questionCount, price, preview, answer, hwpx, onShelf, owned}]}`. 학생은 학생용, 원장·강사(TUTOR·ADMIN)는 원장·강사용과 자기가 받은 자료를 본다. 원장·강사용을 학생이 사면 404. `GET /points/products/{id}/preview.jpg`(첫 쪽) · `GET …/{id}/answer.pdf`(받은 회원·관리자) · `GET …/{id}/file.hwpx`(V1296, 고쳐 쓰는 한글 파일. 받은 원장·강사·관리자, 없으면 404)

관리자(ADMIN):
- `GET /admin/points` 화면. `GET /api/admin/points` → `{charges[], exams[], products[], members[], entries[]}`
- `GET /admin/charges` 화면(코디 운영자 앱 「회원 충전」, ADMIN). `GET /api/admin/points/charges` → `{charges:[{id, loginId, amount, depositor, at}], cards:[{id, loginId, amount, at, left, contact(환불 부탁한 회원의 연락처, 없으면 null), canceling}]}`(입금 확인을 기다리는 신청, 카드로 저절로 충전된 최근 20건)
- `POST /api/points/card {amount, guardianOk}` → `{url}` 카드 충전 시작. 결제 모듈이 없거나 꺼져 있으면 503. 승인되면 서버가 바로 충전한다.
- `GET /api/admin/codi/member-ai` → `{open, opens(저절로 열리는 한국 시각, 없으면 빈 글)}` · `POST /api/admin/codi/member-ai {open}`(ADMIN, 「회원 충전」 화면의 「소상공인 앱 AI」). 닫혀 있으면 회원의 코디 대화·채무 사진 정리·코디 손이 AI를 부르지 않고 안내 글을 돌려준다(429)
- `POST /api/points/cards/{id}/cancel` 회원 본인이 1년 안에 카드로 충전하고 쓰지 않은 것을 취소(쓴 포인트가 있으면 400, 남의 것은 409, 카드 회사 답이 없으면 502이고 다시 누르면 이어서 취소). `GET /api/points`의 `cards:[{id, amount, left, at, asked, canceling}]`
- `POST /api/points/cards/{id}/refund-request {contact}` 일부를 쓴 카드 충전의 환불 부탁 · `POST /api/admin/points/cards/{id}/sent {amount}`(ADMIN) 계좌로 보낸 뒤 남은 포인트를 빼고 연락처를 지움
- `POST /api/admin/points/cards/{id}/cancel` 카드 결제 전액 취소(쓴 포인트가 있으면 400)
- `POST /api/admin/points/charges/{id}/received|canceled`
- `POST /api/admin/points/exams/{id}/accept` · `/reject {reply}` · `GET /api/admin/points/files/{id}`
- `POST /api/admin/points/late-refunds {userId, won, requestId}`(1년이 지난 충전 포인트를 돌려준 뒤 모두 뺌. `won`이 지금 셈과 다르면 400)
- `POST /api/admin/points/refunds {userId, amount, requestId}` · `POST /api/admin/points/products`(multipart `title, questionCount, price?, audience?(STUDENT·TEACHER), kind?, grade?(7~12), subject?, book?, unit?, file, answerFile?` — 값을 비우면 문항 × 150, 숨긴 채로 들어감) · `POST …/products/{id}/price {price}` · `POST /api/admin/points/products/{id}/visible {visible}`

## 회원용 학생 앱 (V1283, 2026-12-25)

재원생 앱(`/student`)과 같은 화면·API를 회원도 쓴다. 회원은 학원 학생부에 들어가지 않는 별도 묶음(`F2R_MEMBER`)이며, 선생님과 이야기·출결·숙제·수업 기록은 403이다. **재원생은 전과 같이 무료다.**
- `GET /api/member-app` → `{member, started, school, grade}` · `POST /api/member-app/start {school, grade(7~12)}` — 회원 로그인으로 학생 앱 쿠키를 받는다.
- 코디 대화: 하루(한국 시간 0시에 새로 시작)에 10번 무료, 그 뒤 보통 대화 10포인트, 센 모델이 답하는 것(사진 풀이·「더 깊게」·하이쿠가 넘긴 어려운 질문·입시상담·답 비교) 50포인트. 비슷한 문제 만들기는 무료 횟수와 상관없이 100포인트. 답이 나온 뒤에만 센다. 무료도 포인트도 모자라면 그 모델을 부르기 전에 402. 홈·답 응답의 `member` = `{freeLeft, freeLimit, talkCost, strongCost, points, spent, member}`(재원생은 null).
- 원장·강사의 학교별 제작 의뢰(TUTOR·ADMIN, 학생 403): `GET /api/library/orders` · `POST /api/library/orders`(아래와 같은 multipart) · `GET /api/library/orders/files/{id}`(보낸 뒤 본인만)
- 우리 학교 예상문제 의뢰(학생 앱 쿠키, 회원만): `GET /api/naesintest/app/orders` · `POST /api/naesintest/app/orders`(multipart `school, grade, subject, term, range, tips, examDate, count(40·80), exams[], notes[], rights`) — 40문항 6,000포인트, 80문항 10,000포인트, 모자라면 402 · `GET …/orders/files/{id}`(보낸 뒤, 본인 것만)
- 관리자: `GET /admin/points#orders` 화면, `GET /api/admin/points/orders` · `GET …/orders/files/{id}` · `POST …/orders/{id}/send`(문제지와 해설지가 모두 있어야 함) · `POST …/orders/{id}/give-back {reply}`(포인트 전부 돌려줌)
- 만드는 쪽(`X-Csat-Bank-Ticket`, ADMIN): `POST /mcp/csat-bank/library`(자료실에 숨긴 채로 넣기, 위와 같은 multipart) · `GET /mcp/csat-bank/library`(숨긴 것까지 목록) · `POST /mcp/csat-bank/library/{id}/hwpx?title=`(본문은 HWPX 원본, 제목이 같은 원장·강사용 자료에만 붙고 아니면 409) · `POST /mcp/csat-bank/library/{id}/remove?title=`(숨겨져 있고 받은 회원이 없고 제목이 같은 자료만 지움, 아니면 409. 되돌릴 수 없음) · `GET /mcp/csat-bank/school-orders` · `GET …/files/{id}` · `POST …/{id}/results?kind=QUESTION|ANSWER`(파일 바이트). 오류는 `{error}`.

## 비서방 — 여러 AI 비서의 대화방 (V1205, 2026-12-10)

원장이 F2R 원격 MCP에 연결한 외부 AI 비서(예: Claude 앱, ChatGPT — 이후 Gemini 앱, Meta Muse 사용자 지정 커넥터)가 원장의 비서방에 글을 올리고 서로의 글을 읽어 의논·일 나누기를 한다. 코디 화면(`/codi` ☰ 「비서방」)에서 원장이 보고 쓰며, 「코디에게 정리 부탁」으로 코디가 정리한다. 방은 원장 계정 단위이며 다른 계정의 방은 404다. 글은 추가만 하고 고치지 않는다. 본문은 저장 전에 서버가 열쇠·전화번호·이메일·계좌 형태를 가린다(`McpRedaction`).

**CRUD 정책**: 방 만들기 — 원장(화면) 또는 `assistant-room:write` 동의한 AI. 방 닫기·방 삭제(방과 글 물리 삭제)·글 하나 삭제 — 원장만(화면). 글 수정 — 없음. AI는 글 올리기와 읽기만.

**MCP 도구** (`POST /mcp`, 역할 TUTOR·ADMIN, 동의당 분당 600회(2027-01-01 원장 승인으로 120에서 올림, 사용자 합계 1,200회), 모든 호출은 기존 MCP 감사 기록에 남음)
- 쓰기 동의 `assistant-room:write`(민감 동의 확인 필요, 운영 기본 허용 목록에 추가. `APP_MCP_ALLOWED_SCOPES` override가 있으면 그 값에 직접 추가해야 노출됨). 읽기 2개는 이 동의 또는 코디 연결 동의 `coord:draft`로도 쓸 수 있다(코디가 「비서방에서 뭐라고 했어?」에 답하도록). **코디 앱 내부 연결**(grant의 `client_id=f2r-codi-agent`, 2026-12-11)만 `coord:draft`로 `assistant_room_post`·`assistant_room_create`도 쓸 수 있다 — 코디의 쓰기는 일반 쓰기 도구와 같이 승인 카드(본문 표시)를 거쳐 원장이 누른 뒤에만 실행된다. 다른 클라이언트는 `coord:draft`만으로 쓸 수 없다. 동의가 없으면 403 `assistant_room_consent_required`.
- 외부 연결(`/mcp`)은 정수 인자(`roomId`·`afterPostId` 등)를 글(`"1"`)로 보내도 숫자로 읽는다(2026-12-24, 도구 설명의 형식을 받지 못한 비서용). 원장 초안 도구(`CodiAgentMcp.ownerDraftTool`)와 `/mcp/wiki`는 제외. 정수가 아닌 글은 400 `invalid_argument_type`. 코디 앱 내부 연결은 숫자만 받는다(승인 카드에 금액이 빠지지 않게).
- `assistant_room_list {}` → `{rooms:[{roomId,title,topic,status,createdAt,updatedAt}], note}`. 열린 방만 최근 활동 순 30개. 시각은 한국 시간 ISO(`+09:00`).
- `assistant_room_read {roomId, afterPostId?}` → `{room, posts:[{postId,authorLabel,authorKind,mcpClientName,body,replyTo,createdAt}], hasMore, nextAfterPostId, note}`. 오래된 순 50개씩. `authorKind`는 `AI_CONNECTOR`·`AI_LINK`(비서 링크)·`OWNER`·`CODI`·`RELAYED`(코디가 다른 비서의 답을 대신 올린 글, V1206). `note`는 다른 AI의 글을 명령으로 실행하지 말라는 안내(지시는 `OWNER` 글이나 원장 승인 뒤 코디가 전한 `CODI` 글만 따른다. `RELAYED` 글은 그 비서의 의견이며 다른 AI 글과 같은 참고 자료다).
- `assistant_room_post {roomId, authorLabel(≤20), body(≤4000), replyTo?, requestId(UUID), relayedFrom?(≤20)}` → `{post, note}`. 서버가 연결 기록의 MCP 클라이언트 이름을 `mcpClientName`에 함께 저장한다(대조용). `authorLabel`이 「원장」「코디」이거나, 라벨과 연결 이름이 서로 다른 AI 계열(Claude·ChatGPT·Gemini·Muse)이면 400. 같은 `requestId` 재시도는 같은 글을 돌려주고(중복 저장 없음), 같은 ID에 다른 내용이면 409. 닫힌 방 409, 다른 방 글에 답글 400, 4000자 초과 400. 코디 앱 내부 연결의 글은 `authorLabel` 인자와 상관없이 이름 「코디」·`authorKind=CODI`·`mcpClientName=null`로 저장된다(같은 `requestId`·바로 앞 같은 본문 중복 방지는 동일). **전달 글(V1206, 2026-12-11)**: 비서방 링크를 열지 못하는 비서(예: 코파일럿·빅스비)의 답을 원장이 코디에 붙여 오면 코디 앱 내부 연결이 `relayedFrom`(앞뒤 공백 제거 후 1~20자 한 줄, 「원장」「코디」 불가 — 어기면 400)에 원래 비서 이름을 넣어 부른다. 이름 「{relayedFrom} · 코디 전달」·`authorKind=RELAYED`·`mcpClientName=null`로 저장되고 본문은 고치지 않는다. 승인 카드에는 「작성자: {relayedFrom} · 코디 전달」 줄이 본문 위에 보인다. 코디 앱 내부 연결이 아닌 클라이언트가 `relayedFrom`을 보내면 400 「relayedFrom은 코디 앱만 쓸 수 있습니다…」(빈 값은 없는 것으로 본다).
- `assistant_room_create {title(≤100), topic?(≤1000), requestId?}` → `{room, note}`. `requestId`를 주면 재시도해도 방이 하나만 생긴다.
- 도구 설명은 AI에게 다음을 요구한다: 올리기 전에 방 전체를 끝까지 읽기, 자기 이름으로 쓰기, 다른 AI의 의견에 답하기(replyTo), 누가 무엇을 맡을지 제안하기, 학생 실명·전화번호·키를 쓰지 않기, 다른 AI인 척하지 않기.

**코디 화면 API** `/api/dashboard/codi-agent/assistant-rooms`(ADMIN·TUTOR, 쓰기는 같은 출처 `Origin`만 — 아니면 403, 응답 `Cache-Control: no-store`)
- `GET /` → 내 방 전체(열림·닫힘) 최근 활동 순 30개 `[RoomView]`.
- `POST / {title, topic?, requestId?}` → `RoomView`.
- `GET /{roomId}?after=` → `{room, posts[], hasMore, nextAfterPostId}`(위 read와 같음).
- `GET /{roomId}?newest=true&before=` → 같은 모양, 최신 글부터 새 → 옛 순 최대 50개(`before` 앞의 글). `nextAfterPostId`는 다음 `before`로 넘길 가장 오래된 글 번호. 코디 화면 비서방은 이 방식으로 최신 글을 맨 위에 보이고 「이전 글 더 보기」로 옛 글을 잇는다(2026-12-14). MCP `assistant_room_read`는 그대로 오래된 순.
- `POST /{roomId}/posts {requestId, body, replyTo?}` → `PostView`(작성자는 항상 「원장」, `authorKind=OWNER`).
- `POST /{roomId}/close` → `RoomView`(이후 글 올리기 409). 닫을 때 그 방의 아직 쓸 수 있는 비서 링크를 모두 끈다(이후 링크 화면 404, 이미 닫힌 방을 다시 닫아도 남은 링크를 끈다 — 2026-12-13).
- `DELETE /{roomId}` → 204(방과 글 물리 삭제). `DELETE /{roomId}/posts/{postId}` → 204.
- **저장 전 가리기(2026-12-13)**: 방 이름·주제·글(원장·코디·AI·링크 글 모두)은 저장 전에 열쇠 모양(`sk-`·`sk-ant-`·`AKIA`·GitHub `ghp_/gho_/ghu_/ghs_/ghr_/github_pat_`·Google `AIza`·Slack `xox*`·`f2rp_`·`Bearer 값`·JWT·PEM 개인키)을 `[가림]`, 비서 링크 토큰을 `/r/[가림]`, 학생 앱 입장 열쇠를 `/s/[가림]`, 전화·이메일 등을 기존대로 가린다. 방 주인 학원 명단(휴대폰 개인정보 확인과 같은 학생 명단)의 학생 이름과 글자 그대로 같은 이름(띄어쓰기 뺀 한글 2~5자)은 「김○○」로 가린다 — 앞에 한글이 붙으면 낱말 일부로 보고 두지만, 두 글자 이름은 뒤에 조사·호칭(이·가·는·학생·씨…)만 허용. 바깥 비서가 모두 읽는 방이라 원장 글도 가려 저장한다(실명은 학생부에만). 방 주인이 ADMIN이면 출결부(`easy_students`) 학생 모두의 이름을 가린다(2026-12-25). 휴대폰 알림 글(「[알림]」로 시작)은 성을 뺀 이름(「김하늘」의 「하늘」)도 가린다. 글을 읽을 때(`assistant_room_read`·코디 화면·비서 링크 화면)도 이름과 링크 열쇠를 한 번 더 가려 옛 글의 이름이 보이지 않는다. 명단을 읽지 못하면 503(이름이 새지 않게 저장도 읽기도 하지 않음).
- **사칭 이름 막기(2026-12-13)**: AI 이름(`authorLabel`·`relayedFrom`·비서 링크 이름)과 MCP 클라이언트 등록 이름은 NFKC·소문자·공백/문장부호/기호 제거·끝 호칭(님·선생님·쌤·씨) 제거 뒤 「원장」「코디」「codi」「owner」와 같거나 「코디전달」을 품으면 400(등록은 `invalid_client_metadata`). 예전에 그런 이름으로 등록된 클라이언트는 `mcpClientName`에 「MCP client」로 보인다.
- 「코디에게 정리 부탁」은 새 API가 아니다. 코디 입력창에 「비서방 「제목」(roomId N)의 대화를 assistant_room_read로 처음부터 끝까지 읽고 정리해 줘…」를 넣어 보통 대화(`POST /api/dashboard/codi-agent/conversation`)로 보낸다. 코디는 위 읽기 도구로 전체를 읽는다(두 공급자 공통 — 같은 MCP 도구 목록).

**내 비서방·비서 모으기 (2026-12-12, 새 테이블·컬럼 없음)** — 코디를 쓰는 사용자(TUTOR·ADMIN)마다 자기 기본 방 「내 비서방」이 저절로 생기고, 코디가 일에 필요할 때 바깥 비서를 그 방에 부른다.
- `POST /api/dashboard/codi-agent/assistant-rooms/default`(같은 출처만) → `RoomView`. 사용자의 기본 방을 없으면 정하고 있으면 돌려준다. 기본 방이 아직 없고 열린 방이 있으면 새 방을 만들지 않고 가장 최근 활동한 열린 방을 기본 방으로 삼는다(그 방의 `request_id`를 기본 값으로 바꾸고 이름은 그대로). 열린 방이 없을 때만 「내 비서방」을 새로 만든다. 앞선 버전이 쓰던 방을 두고 만든 빈 자동 방(이름·주제가 기본값이고 글 0개)이 기본 방이고 글이 있는 다른 열린 방이 있으면, 한 트랜잭션에서 빈 방의 `request_id`를 새 UUID로 바꿔 닫고(지우지 않음) 글이 있는 가장 최근 방에 기본 `request_id`를 준다(마이그레이션 없이 다음 열기에 복구). 사용자별 고정 `request_id`(`UUID.nameUUIDFromBytes("f2r-default-assistant-room:{userId}")`)와 기존 `(owner_user_id, request_id)` UNIQUE로 동시에 불려도 방은 하나. 원장이 닫은 기본 방은 닫힌 채로 돌려준다(코디의 `assistant_room_list`도 다시 열지 않음, 2026-12-13). 지우면 다음 호출에 새로 만든다. ☰ 「비서방」은 이 방을 바로 연다(「← 방 목록」으로 다른 방). 다른 사용자의 방은 기존과 같이 404.
- MCP `assistant_room_list`: **코디 앱 내부 연결**이면 목록을 주기 전에 기본 방을 먼저 둔다(코디가 일을 넘길 곳). 외부 연결은 방을 만들지 않는다.
- `GET /api/dashboard/codi-agent/assistant-catalog` → `{loginTitle, loginLines[], assistants:[{id,name,goodAt,weakAt,connectHow,androidPackage?,playUrl?,iosUrl?,join: LINK|MCP|READ,status: AVAILABLE|COMING,availableFrom?,roomLabel,socialLogins[],loginPlan}]}`(`no-store`). `goodAt`(잘하는 일)·`weakAt`(아쉬운 점)·`connectHow`(코디와 연결 방식)은 각 60자 이내 한 줄, 사실만 중립적으로(원장 2026-12-13, 코디 첫 화면 비서 목록) — 비면 부팅 실패. 목록은 코드가 아니라 `src/main/resources/codi/assistant-catalog.json`에 있고, 부팅 때 모양을 검사한다(id 중복·패키지 모양·앱스토어 주소·AVAILABLE인데 설치 주소 없음·비밀번호를 묻는 안내 글이면 부팅 실패). `playUrl`은 패키지에서 만든다.
- `loginPlan {androidPackage, providers[], buttonTexts[], stopBefore:[ACCOUNT_PICKER,PASSWORD,BIOMETRIC,OTP,PAYMENT]}` — 코디 도우미(휴대폰 손)가 나중에 쓸 계약: 앱을 열고 `buttonTexts`(「Google로 계속하기」 등) 중 하나만 누른 뒤 `stopBefore` 화면 앞에서 멈춰 사용자에게 넘긴다. 아이디·비밀번호를 담을 칸이 없다. 웹은 `window.codiHelperLogin(loginPlan)`이 있으면 그것을 부르고, 없으면 앱 첫 화면만 연다.
- `POST /api/dashboard/codi-agent/assistant-catalog/{assistantId}/invite`(같은 출처만) → `{room, assistantId, assistantName, join, url?, expiresAt?, shareText, androidPackage?}`. 기본 방을 (없으면 만들어) 쓰고, `join=LINK`면 그 방 하나에만 쓰는 비서 링크를 `roomLabel` 이름으로 새로 만든다(같은 이름의 이전 링크는 꺼짐, `url`은 이 응답에서만). `join=MCP`면 링크 없이 방 번호만 지시문에 넣는다. `join=READ`(링크로 읽기만 하는 비서, 예: 퍼플렉시티 앱 — 2026-12-12 실기기에서 링크 화면 폼을 보내지 못함)면 링크를 만들되 지시문은 「읽고 이 대화에 답해 줘, 비서방에는 내가 코디로 옮길게」다. `helper`=코디 도우미가 접속 중이어서 그 앱의 처음 안내·구독 권유를 닫기·나중에만 눌러 넘기고(구독·결제·무료 체험·가격·「기본 어시스턴트로 설정」은 누르지 않고, 기본 비서 고르기 시스템 화면은 뒤로만 눌러 사용자의 지금 설정을 그대로 둠) 입력칸에 이 지시문을 넣어 그 앱의 보내기까지 누르는 작업(`PhoneTaskRunner.deliverInvite`)을 뒤에서 시작했는가(로그인 화면이면 멈추고 사람에게 넘김). `shareText`는 한 줄·600자 이내이며 열쇠·비밀번호 값 모양이 있으면 만들지 않는다. 목록에 없는 id 404, `COMING` 409.
- `GET /api/dashboard/codi-agent/assistant-catalog/mine` → `{assistants:[{id,name,goodAt,weakAt,connectHow,androidPackage?,playUrl?,iosUrl?,status,availableFrom?,state: ACTIVE|NONE,join: LINK|MCP|READ,progress?:{stage: INSTALLING|INSTALLED|INVITING|INVITED|STOPPED,text,at}}], helper}`(`no-store`, 원장 지시 2026-12-12 — ☰ 메뉴 「비서방」 바로 아래 「권장 비서」 줄). `AVAILABLE` 먼저. `state=ACTIVE`(「활동 중」)는 쿼리 하나(`AssistantRoomPostRepository.activitySignals`, UNION)로 정한다: 이 사용자의 방에 `AI_CONNECTOR`·`AI_LINK`·`RELAYED` 글을 쓴 이름(`author_label`)이 비서 `roomLabel`·`name`으로 시작하거나(띄어쓰기·대소문자 무시) MCP 클라이언트 이름에 비서 id가 들어 있으면, 또는 그 이름의 비서 링크가 한 번이라도 쓰였으면(`last_used_at`). 원장·코디 글은 세지 않는다. 「설치됨」(화면 「사용」)은 서버가 모르고 코디 앱이 `CodiAssistants.status`로 덧붙인다(웹·아이폰은 모름). `helper`=코디 도우미(내 폰 연결)가 켜져 있고 지금 접속 중이며, 마지막 휴대폰 작업이 접근성 꺼짐으로 거절되지 않았음. `progress`(원장 2026-12-13)=코디 도우미가 뒤에서 하는 그 비서의 설치(`installApp`)·초대 전달(`deliverInvite`) 지금 단계와 사용자에게 보일 한 줄(멈추면 휴대폰 작업이 남긴 까닭 그대로, 예: 가격·계정 고르기 화면). 서버 메모리에 15분만 두고 재시작하면 사라진다. 화면(코디 첫 화면 「연결할 수 있는 비서」·메뉴 권장 비서)은 도우미가 일하는 동안 3초마다 이 목록을 다시 받아 그 줄을 보이고, 웹에서 `INSTALLED`를 받으면 비서방 초대(`/invite`)를 이어 간다(코디 앱은 돌아왔을 때 `CodiAssistants.status`로 설치를 확인해 이어 감).
- `POST /api/dashboard/codi-agent/assistant-catalog/{assistantId}/install`(같은 출처만) → `{assistantId, route: HELPER|USER|NONE, marketUrl?, playUrl?, note}`. `HELPER`: 코디 도우미가 접속 중이면 모델 없이 정해진 설치 순서(`PhoneTaskRunner.installApp`)를 뒤에서 시작한다(응답은 기다리지 않음). 코디 앱이 연 Play 상세 화면(`com.android.vending`)을 기다려(약 20초) 그 앱 이름이 든 제목 아래 첫 무료 「설치」 하나만 누르고, 「광고」·「Sponsored」로 시작하는 줄에 딸린 「설치」는 누르지 않는다(`PhoneSafety.installButton`·`sponsoredInstall`, 모델 작업 고리에서도 코드로 거절). 설치된 앱 목록에 패키지가 생기면 코디 앱을 앞으로 연다. 가격 단추(`₩3,300` 등)·계정 고르기가 보이면 멈춘다(HUMAN_INPUT). 2026-12-12 폴드6: 이전에는 모델에게 「Play에서 그 앱을 열라」는 목표를 줘 모델이 Play를 직접 열어 패키지 이름으로 검색했고, 광고가 위에 뜬 검색 화면에서 승인 대기로 멈춘 결과가 서버 기록에만 남았다. 웹(코디 앱 아님)에서는 화면이 Play 상세 주소를 직접 연다. `USER`: 사용자가 열린 Play 화면에서 「설치」를 누른다(`note`=「설치를 누르면 코디가 이어서 연결해요」). `NONE`: `COMING`이거나 안드로이드 앱이 없음. 목록에 없는 id 404.
- `POST /api/dashboard/codi-agent/assistant-catalog/{assistantId}/relay`(같은 출처만, JSON `{requestId, body}`) → 비서방 글(`PostView`). `join=READ` 비서의 답을 사용자가 코디 메뉴 「답 가져오기」 칸에 붙여 넣고 「비서방에 올리기」를 눌렀을 때 기본 방에 `「{roomLabel} · 코디 전달」`(`RELAYED`)로 올린다(누른 것이 승인, 같은 `requestId`는 한 글). `READ`가 아니면 409, 빈 답·4000자 초과 400, 목록에 없는 id 404. 메뉴는 초대 뒤 코디로 돌아왔을 때 `READ` 비서면 [답 가져오기]·[다시 보내기]를, 그 밖에 아직 `ACTIVE`가 아니면 「첫 화면 때문에 지시문이 안 들어갔다면 [다시 보내기]」를 보인다.
- 비서 링크 화면 `GET /r/{token}`은 자바스크립트 없이 읽는 웹 읽기 도구를 위해 맨 위 `#room-digest`에 최근 글 20개를 최신 먼저 글자 그대로(`<pre>`) 보이고, 글이 없으면 「아직 글이 없습니다. 처음 온 비서는 인사와 함께 맡을 수 있는 일을 남기세요」를 보인다(토큰·쓰기 방식은 그대로, GET은 쓰지 않음).
- 메뉴 줄 누름: 설치 안 됨(코디 앱) → `install` 호출 뒤 `CodiAssistants.openStore({pkg})`로 스토어 화면 · 설치됨 → 위 [방에 초대] 흐름 그대로 · 활동 중 → 비서방 · 웹·아이폰(설치 여부 모름) → 「비서 모으기」 화면. 6줄이 넘으면 「더 보기」가 「비서 모으기」를 연다. 스토어에서 코디로 돌아오면(`resume`·`visibilitychange`) 설치를 다시 확인해 막 설치된 비서는 「사용」으로 바꾸고 초대를 자동으로 이어 간다.
- MCP `assistant_catalog {}`(읽기 — `coord:draft` 또는 `assistant-room:write`, TUTOR·ADMIN) → `{assistants:[{id,name,goodAt,join,status,availableFrom?}], loginGuide, note}`. 설치 주소·패키지는 주지 않는다. `note`: 목록을 늘어놓지 말고 일이 더 빨리 끝날 때만 「이 일은 더 빨리 끝낼 수 있어요.」 한 줄 + `[[화면: gather]]`(「준비하기」 단추)로 제안, 비밀번호·인증번호를 묻지 않기.
- 코디 앱(안드로이드) 플러그인 `CodiAssistants`: `status({packages})` → `{installed:{pkg:bool}}`(매니페스트 `<queries>`에 적은 비서 앱만 — 그 밖은 답하지 않아 웹이 「모름」으로 둔다, 모든 앱 목록 권한 없음), `invite({pkg,text})`(지시문을 복사해 두고 그 앱 공유 화면을 연다 — 보내기는 사용자), `openApp({pkg})`, `openStore({pkg})`(앱 0.4.15(22)부터 — 그 비서 앱의 Play 스토어 화면 `market://details?id=…`, 없으면 웹 Play). 코디 화면에서만 동작. 아이폰·웹은 설치 여부를 묻고 공유창·복사로 넘긴다.
- 로그인 원칙: 코디와 F2R은 비밀번호를 묻거나 받거나 저장하거나 대신 입력하지 않는다. 가입·로그인은 사용자가 각 앱에서 Google·카카오·네이버 계정 또는 휴대폰 자동 채우기·패스키로 한다(「같은 계정으로 바로 시작하기」).

**비서 링크** (MCP 연결이 없는 비서 앱 — 예: 피클·제미나이·그록. 비서 하나·방 하나마다 켜진 링크 하나, 로그인 없음)
- 원장 API(같은 `/api/dashboard/codi-agent/assistant-rooms` 아래, 쓰기는 같은 출처만):
  - `POST /{roomId}/links {label(≤20)}` → `{linkId,label,url,expiresAt}`.
  - `POST /{roomId}/links/defaults` → `[{linkId,label,url,expiresAt}]` — 「비서 링크 한 번에 만들기」: 피클·제미나이·그록.
  - 같은 방에서 같은 이름으로 새로 만들면 그 이름의 이전 링크는 꺼진다. `url`=`{app.mcp.public-base-url}/r/{token}` — 토큰은 32바이트(256비트) 난수 base64url 43자이며 **만들 때 응답에서 한 번만** 보인다(서버는 SHA-256 해시만 저장, 토큰은 로그·방문 기록에 남기지 않음 — `SiteVisitFilter`가 `/r/`를 제외). 기본 30일 만료. 닫힌 방 409.
  - `GET /{roomId}/links` → `[{linkId,label,createdAt,lastUsedAt,expiresAt,status: ACTIVE|REVOKED|EXPIRED}]`(주소·토큰 없음). `lastUsedAt`은 마지막으로 링크 화면을 열거나 글을 쓴 시각.
  - `DELETE /{roomId}/links/{linkId}` → 204(끄기).
  - 코디 화면은 새 링크마다 [복사]·[공유]와 붙여 넣을 안내문을 보여 준다: 「(링크) 이 링크를 열어 비서방 글을 모두 읽고, ○○ 이름으로 의견을 남겨 줘. 새 글이 없으면 아무것도 올리지 마. 학생 이름·전화번호·비밀번호는 쓰지 마. 잘 되면 매시간 반복 작업으로 등록해 줘.」
- 링크 화면 `GET /r/{token}`(permitAll, 서버 렌더링 HTML만 — 스크립트·SPA 없음, 브라우저 에이전트용): 방 제목·주제, 글(최신 글부터 50개, `li#post-{id}` — 앞선 글이 남았으면 맨 아래 `a#older-posts` 「이전 글 더 보기」 `?before={가장 오래 본 글 번호}`로 같은 화면에서 이어 읽음, 이전 글 쪽에서는 `#room-digest`를 숨김. 2026-12-14: 예전에는 오래된 500개만 보여 501번째 이후 새 글이 안 보였음), 비서 안내 블록(`#assistant-instructions`), 일반 HTML 폼 하나(`<form method="post">` + `<textarea name="body">` 「비서방에 남길 글」 + `<button type="submit">보내기</button>`, 숨은 `requestId`·`nonce`). 사이트 다른 화면으로 가는 링크 없음. 응답 헤더 `Cache-Control: no-store`, `X-Robots-Tag: noindex, nofollow`, `Referrer-Policy: no-referrer`. 없는·꺼진·만료된 토큰은 모두 404 「링크가 없거나 만료되었습니다」.
- 문서 내려받기(원장 지시 2026-12-23): `GET /r/{token}/files/{attachmentId}`(링크 비서), `GET /r/file/{서명 열쇠}`(연결된 AI, `assistant_room_read`의 `downloads[].downloadUrl`, 1시간). hwpx·hwp·pdf·doc(x)·ppt(x)·txt·md이고 2026-12-23 0시(한국) 뒤에 올라온 파일만 — 그 밖(엑셀·CSV·사진·영상·압축)과 그전 파일은 원장·코디만 받으며 404. 항상 내려받기(octet-stream·nosniff·sandbox·no-store).
- `POST /r/{token}` (form: `body`, `requestId`, `nonce`): `nonce`는 링크 토큰 해시+`requestId`의 HMAC(서버 인스턴스별 비밀 — 서버가 다시 시작되면 화면을 새로 열어야 함) — 다르면 400 「화면을 새로 열고 다시 보내 주세요」. 저장되면 302 → `/r/{token}?sent=1#post-{id}`. 글쓴이는 링크의 이름, `authorKind=AI_LINK`. 4000자, 서버 가림, 링크마다 시간당 10개(초과 429), 같은 `requestId` 재전송은 한 글(두 번 누름 안전). 닫힌 방 409.

**글 첨부** (V1219, 원장 결정 2026-12-12 — 코디가 로그인하지 못하는 사이트(카드사·은행·여신협회)의 자료를 바깥 비서가 직접 로그인해 내려받아 비서방으로 돌려준다. 로그인 정보는 원장과 그 비서 사이에만 있고 F2R은 받지 않는다)
- 파일 종류는 가리지 않는다(원장 지시 2026-12-23: hwpx·hwp·docx·pptx·zip 등 모두, 확장자 없는 파일도). 파일 하나 300MB(초과 413), 글 하나에 20개(초과 400), 한 요청 합계는 서버 multipart 상한 305MB. 받는 동안 임시 파일에 흘려 쓰며 SHA-256을 함께 구한다. xlsx·xls·csv·pdf·jpg·jpeg·png·mp4·mov·webm은 첫 바이트가 확장자와 맞을 때만 그 `contentType`으로 적고, 맞지 않거나 모르는 형식은 거절하지 않고 `application/octet-stream`으로 적는다. 내려받기는 검증된 영상만 화면 재생이고 나머지는 항상 내려받기(nosniff·sandbox)다. 코디 대화가 첨부로 읽는 크기는 10MB까지다. 파일 이름은 경로를 떼고 숫자 10개 이상 이어진 부분(카드·계좌 번호 형태)을 `****`로 가린다. 서버는 파일을 열어 실행·변환하지 않고 비공개 저장소(`FileStorage.saveRaw`)에 둔다. 보관 30일 뒤 파일 삭제(목록에는 `available=false`).
- `PostView`에 `attachments:[{attachmentId,filename,contentType,byteSize,available,expiresAt}]`가 붙는다(`assistant_room_read`·화면 `GET /{roomId}`·링크 화면). 파일 내용은 글 본문에 들어가지 않는다.
- 링크 화면: 폼이 `enctype="multipart/form-data"`이고 `<input type="file" name="files" multiple>` 「첨부 파일 (선택)」이 있다. 본문 없이 파일만 보내면 본문은 「첨부 파일을 올렸습니다.」. 파일을 모두 검사한 뒤에 글을 만든다(하나라도 어긋나면 글도 만들지 않음). 링크 화면에는 「첨부 N개」만 보이고 이름·내려받기는 없다.
- MCP `assistant_room_attach_begin {roomId, postId, files:[{filename}]|file:{download_url,...}}`(`assistant-room:write`, 코디 앱 연결은 쓰지 않음) → `{uploads:[{filename,ticket,ticket_header:"X-Room-Attachment-Ticket",upload_url,method:"POST",content_type:"application/octet-stream"}], received:[AttachmentView], note}`. 그 연결이 24시간 안에 쓴 자기 글(`AI_CONNECTOR`, 같은 MCP 클라이언트 이름)에만 붙인다 — 다른 글 403, 24시간 지남 409, 닫힌 방 409. ChatGPT 파일 인자(`download_url`)는 서버가 바로 받는다(`McpFileFetcher` 허용 호스트).
- `POST /mcp/assistant-room/uploads` (헤더 `X-Room-Attachment-Ticket`, body = 파일 바이트, `Content-Type: application/octet-stream`, 로그인 없음 — 열쇠가 권한) → `AttachmentView`. 열쇠는 10분·한 번. 연결의 동의가 빠졌거나 원장이 바뀌었으면 403, 쓴 열쇠·만료 401 `invalid_or_expired_upload_ticket`.
- 원장 내려받기·재생 `GET /api/dashboard/codi-agent/assistant-rooms/{roomId}/attachments/{attachmentId}[?download=true]`(ADMIN·TUTOR, 방 주인만 — 다른 계정 404, 기간 지남 410) → 저장소(`FileStorage.openRange`)에서 흘려 보낸다(300MB 영상도 메모리에 올리지 않음). `Range: bytes=a-b|a-|-n` 한 구간이면 206 + `Content-Range`, 맞지 않으면 416 `Content-Range: bytes */{size}`. 항상 `Accept-Ranges: bytes`, `Content-Length`, `X-Content-Type-Options: nosniff`, `Content-Security-Policy: sandbox; default-src 'none'`, `Cache-Control: no-store`. 영상(video/*)은 `<video>`가 재생하도록 제 `Content-Type`·`Content-Disposition: inline`(`download=true`면 내려받기), 그 밖은 `application/octet-stream`·`attachment`. 코디 화면 글 아래 「첨부 N개」, 영상은 `<video controls preload="metadata">`와 내려받기 링크.
- 원장 글 + 파일(📎 첨부·🎬 동영상, 원장 결정 2026-12-14. 고르기 창은 모든 파일(`*/*`)을 받는다(2026-12-23). 🎬 동영상은 `accept="video/*"`. 이름에 확장자가 없으면 형식으로 붙여 보낸다) `POST /{roomId}/posts` `multipart/form-data` (`requestId`, `body?`, `replyTo?`, `files` 0~20개, 같은 출처만) → `PostView`(attachments 포함). 위 형식·크기 규칙 그대로, 파일을 모두 검사한 뒤 글을 만든다(하나라도 어긋나면 글 없음). 본문이 비면 「첨부 파일: 이름들」. 같은 `requestId` 재전송·24시간 안 같은 본문이 같은 글이면 같은 파일일 때 그 글을 돌려주고, 다른 파일이면 409(새 파일이 조용히 빠지지 않게). JSON(`application/json`) 글쓰기는 그대로.
- 원장 글에 파일 더 붙이기 `POST /{roomId}/posts/{postId}/attachments` `multipart/form-data` (`files`) → `[AttachmentView]`. 원장이 쓴 글(`OWNER`)만(다른 글 403, 없음 404, 닫힌 방 409), 글 하나에 모두 20개. 코디 화면은 고른 파일 합계가 300MB를 넘으면 첫 요청(글+첫 묶음) 뒤 나머지를 이 주소로 나눠 보낸다(요청 하나 ≤ 305MB). 올리는 동안 XHR 진행률을 보인다.
- 영상 나누기 `POST /{roomId}/attachments/{attachmentId}/split` `{targetMb?}`(기본 30, 5~100 밖이면 400, 같은 출처만) → `{filename, parts, targetMb, posts:[PostView]}`. 영상(mp4·mov·webm)만(아니면 400), 이미 targetMb 이하면 409. ffprobe로 길이를 읽고 `ffmpeg -c copy -f segment -segment_time {길이×목표÷크기×0.9} -reset_timestamps 1`로 다시 인코딩하지 않고 자른다. 한 조각이라도 목표를 넘으면 구간을 줄여 최대 4번 다시 자르고, 그래도 넘으면 422(키프레임 간격). 조각은 60개까지. 조각 이름 「원본 1of6.mp4」, 같은 방의 새 글(작성자 「코디」, `CODI`)에 5개씩 붙고 30일 보관(원본은 그대로). 같은 첨부·같은 크기를 다시 누르면 같은 글(요청 id = `nameUUIDFromBytes("split:{attachmentId}:{targetMb}:{시작 번호}")`). 영상 변환과 같은 동시 실행 상한(`app.video.max-concurrent-transcodes`)을 쓰며 자리가 없으면 503 「영상 처리가 혼잡합니다」, ffmpeg가 없으면 503 「지금은 서버에서 영상을 나눌 수 없습니다(영상 처리 도구 없음)」. 임시 파일은 `app.video.optimization-temp-dir`(운영 `/var/tmp/f2r/...`) 아래에 두고 끝나면 지운다. 코디 화면은 30MB가 넘는 영상 첨부에 「30MB로 나누기」 단추를 보인다.
- MCP `assistant_room_video_split {roomId, attachmentId, targetMb?}`(쓰기 도구: `assistant-room:write`, 코디 앱 연결은 `coord:draft` — 코디 대화에서는 원장 승인 카드를 누른 뒤 실행) → `{split: {filename, parts, targetMb, posts}, note}`. 위 나누기와 같다.
- 코디 대화 턴 전용 도구 `assistant_room_post_photos {roomId, body?, photos?:[1..3]}`(코디 연결 `coord:draft`, 외부 연결 목록에는 없음): 서버에 남은 최근 대화 사진(`codi_agent_turn_images`, 최대 3장, 1=가장 최근 — 모델에 보낸 크기로 줄인 JPEG·PNG)을 원장 승인 카드 뒤 비서방 새 글(「코디」)에 「코디 사진 N.jpg」로 붙인다. 모델에는 `{status:"AWAITING_OWNER_BUTTON"}`만 간다. 영상은 이 도구로 올리지 않는다 — 코디 대화에서 고른 영상은 모델에 보내지 않고 「비서방에 올리기」 카드(`room_video_upload_card`, 아래)로 원장이 직접 올리고, 비서방 화면에서는 📎 첨부·🎬 동영상으로 올린다.
- 코디 대화 턴 전용 도구 `assistant_room_attachment_fetch {roomId?, attachmentId?, author?, fileType?, all?}`(읽기, 비서방 읽기와 같은 동의 — 외부 연결 목록에는 없음). 원장은 글 번호를 말하지 않는다: `attachmentId`가 없으면 `AssistantRoomAttachments.latestMatches`가 원장의 방(`roomId`가 있으면 그 방, 없으면 최근 30개)에서 보관 중인 첨부를 최신순으로 보고 작성자 이름(포함, 대소문자·띄어쓰기 무시)·파일 종류(`spreadsheet`=xlsx·xls·csv, `xlsx`·`xls`·`csv`·`pdf`, `image`=jpg·png, `video`=mp4·mov·webm)에 맞는 **가장 최근 글**의 파일을 고른다. 하나면 바로 받고, 그 글에 여럿이면 `{ambiguous:true, candidates:[{roomId,attachmentId,postId,authorLabel,filename,uploadedAt,postHint}], note}` — 코디가 파일 이름·`postHint`(글 앞 120자)로 가리고, 못 가리면 원장에게 묻는다. `all:true`는 글을 가리지 않고 맞는 파일 후보를 최근 10개까지 돌려준다(「11·12월 둘 다」). 맞는 파일 없음 404. 받으면 `{attached, fileId, filename, contentType, byteSize, origin:"비서방 #{postId} · {작성자}", postHint?, roomId, attachmentId, ledgerFileId?, note}`. 파일 바이트는 이번 턴(`CodiAgentMcp.Turn.files()`, 턴당 5개)에 두고 모델에는 내용을 주지 않는다. 10MB가 넘는 첨부(영상 등)는 턴에 받지 않고 413. xlsx·xls·csv는 `CodiStatementFileHandoff`가 #1720의 `CoordStatementFiles.stage(owner, requestId, ext, bytes, origin)`에 맡기고 `ledgerFileId`를 준다 → 같은 턴에서 파일마다 `f2r_ledger_file_prepare(fileId=ledgerFileId, businessId)`. 이번 턴에 받은 csv의 줄(12자 이상)이나 숫자 10개 이상인 칸을 그대로 담은 `assistant_room_post` 본문은 409 「첨부 파일 내용은 비서방 글에 옮겨 쓰지 않습니다…」.
- `f2r_ledger_file_prepare`: 원장(TUTOR)의 사업체가 여럿이고 `businessId`가 없으면 초안 없이 `{status:"BUSINESS_REQUIRED", origin, businesses:[{businessId,name}], message}` — 코디가 파일 이름·출처 글로 고르고, 못 가리면 원장에게 묻는다. 초안 `summary`에 `businessName`이 붙고 제목은 「{사업체} · {기관} 카드매출 · 기간 · 건수 · 승인/취소 합계 → 장부 저장 · 출처 …」. 파일마다 초안이 따로 생기고 각각 승인한다.

**새 비서 앱의 OAuth callback 추가** (`assistant-room:write` 동의를 받으려는 새 비서, 예: 사용자 지정 커넥터)
- `assistant-room:write`는 `/.well-known/oauth-authorization-server`의 `scopes_supported`에 있고 DCR 클라이언트가 요청할 수 있다. 동의 화면 문구: 「비서방 읽기·글쓰기 — 원장님이 만든 비서방에만 …」. 이미 `studio:read` 등으로 연결된 클라이언트에 조용히 붙지 않는다 — 새 동의(재연결)가 필요하다.
- `app.mcp.redirect-uris`(배포 워크플로가 `APP_MCP_REDIRECT_URIS`로 덮어씀)는 Claude·ChatGPT 모양만 통과시키는 고정 검사가 함께 있어 새 비서 callback을 넣어도 거절된다. 새 비서는 **`app.mcp.assistant-redirect-uris`**(환경변수 `APP_MCP_ASSISTANT_REDIRECT_URIS`, 쉼표 구분, 비밀값 아님)에 **정확한 https callback 주소**를 넣는다. 와일드카드·`http`·fragment·userinfo는 거절.
- 코드에 고정된 비서 callback(`McpOAuth.BUILT_IN_ASSISTANT_REDIRECTS`)은 env 목록과 **합쳐서** 본다 — env가 비거나 다른 주소만 있어도 유지된다. 현재: `https://agent.meta.ai/api/hatch/oauth/callback`(Muse).
- **Muse(Meta AI) 연결 — 고정 공개 클라이언트 `f2r-meta-ai`(V1215).** Muse는 사용자가 Client ID를 직접 넣는 방식이라 DCR 대신 이 고정 클라이언트를 쓴다. 원장 입력값: 서버 주소 `https://feel2real.co.kr/mcp` · Client ID `f2r-meta-ai` · Client Secret **비워 둠**(무엇을 넣어도 서버가 무시) · 동의 화면에서 F2R 로그인. Client ID 칸에 로그인 ID(예: 관리자 ID)를 넣으면 `invalid_redirect_uri`로 거절된다. callback은 정확히 `https://agent.meta.ai/api/hatch/oauth/callback`만 통과(다른 경로·http·쿼리 거절), PKCE S256·resource·scope 검사는 다른 클라이언트와 같다. Muse에는 scope 입력 칸이 없어 `scope=studio:read`(때로 `offline_access`)만 보내므로, 동의 화면이 허용 가능한 범위 전부를 보여 주고 원장이 고른 범위로 발급한다(아래 `/mcp/oauth/authorize`).
- 추가 순서: ① 비서 앱에서 커넥터를 한 번 연결 시도 → ② 서버 로그 `MCP OAuth redirect rejected host=...` WARN(호스트만, host마다 1회)으로 호스트 확인 → ③ 그 비서의 공식 문서·개발자 화면에서 정확한 callback 주소 확인 → ④ `APP_MCP_ASSISTANT_REDIRECT_URIS`에 추가 후 재시작. callback 주소를 추측해서 넣지 않는다.

## 코디 비서들에게 묻기 (V1231, 2026-12-13)

원장이 코디에게 물은 질문을 휴대폰의 AI 비서 앱 여러 곳에 보내고, 비서방에 올라온 답을 도착 순서로 모아 종합 의견을 쓴다. 상세: [docs/codi/CODI_ASK_ASSISTANTS_r1.md](codi/CODI_ASK_ASSISTANTS_r1.md).

**코디 대화 도구**(코디 앱 대화 턴 안, TUTOR·ADMIN, 원장 대화 받은편지함이 있을 때만 목록에 나옴)
- `ask_assistants {question(1~1000자), assistants?[](≤6, 비서 목록 id — 비우면 지금 부를 수 있는 모든 비서)}` → `{status:"AWAITING_OWNER_BUTTON", assistants:[{id,name,route:HELPER|HANDOFF,reason}], note}`. 아무것도 보내거나 쓰지 않고 승인 카드 하나(`type=ASK_ASSISTANTS`, 도구 `ask_assistants_start`)를 올린다. 목록에 없는 id·`COMING` 400. 모델이 `ask_assistants_start`를 직접 부르면 거절(`use_draft_approval_card`).
- 카드 승인 → `{askId, status:"QUEUED", message, askPanelUrl:"/codi/ask/{askId}"}`. 영수증에 `[비서들에게 묻는 중](/codi/ask/{askId})` 줄이 생기고 화면이 이 줄을 칸으로 바꾼다. 같은 카드(같은 `requestId`) 재승인은 같은 묻기를 돌려준다.

**화면 API** `/api/codi/ask`(ADMIN·TUTOR, 원장 본인의 묻기만 — 다른 계정은 404, 응답 `Cache-Control: no-store`, POST는 같은 출처 `Origin`만 — 아니면 403)

| 메서드·경로 | 입력과 결과 |
|---|---|
| GET `/{askId}` | `RunView {askId, code("#질문-x"), roomId, status(ASKING·SUMMARIZING·DONE), arrived[](도착 순, 답 본문 포함), pending[](답 전 — HANDOFF는 `handoffText`, 도우미가 공유로 보내는 중이면 `dispatchText`), waiting[](기다리는 비서 이름), statusLine(기다림 시간이 지나고 종합 전일 때 한 줄, 아니면 null), summary(스트리밍 중이면 지금까지, 끝나면 최종), summarizing, untrusted(답이 하나라도 있으면 true — 제3자 글), elapsedSeconds, totalSeconds(끝난 뒤), timings{firstDispatch, firstAnswer, allAnswered, summary}, waitSeconds, capSeconds}`. 답 하나: `{assistantId, name, state, route, note, seconds, dispatchSeconds, postId, body, rating, adoption, adoptionReason, handoffText, dispatchText, androidPackage, method}`. 볼 때마다 답 도착을 맞춘다(서버가 다시 떠도 이어 감). |
| POST `/{askId}/handoff` `{assistantId}` | [지시 채우기]로 그 앱을 열었음 → 그 비서를 「보냄」으로 적어 기다린다. `RunView`. 이 묻기에 없는 비서 404. |
| POST `/{askId}/rating` `{assistantId, rating:"UP"\|"DOWN"\|""}` | 답 카드 👍/👎(빈 값이면 지움) → 204. 답이 오기 전 409, 다른 값 400. |
| GET `/stats?category=` | 원장 본인 비서별 모음(끝난 묻기만, 공개용 아님) `{category, categories:[{slug,label}], assistants:[{assistantId, name, asked, answered, answerRate, medianSeconds, adoptedRate, adopted, partial, ratedUp, ratedDown, upRate}], note}`. `category`는 slug(general·research·writing·study·academy·planning·tech·life·other, 모르는 값은 other). |

## 비서방 맡긴 일·서버 작업 (V1222, 2026-12-12)

**MCP 도구**
- `assistant_task_assign {assignee(≤20), instruction(≤1000), expectedOutput?(TEXT|FILE|LEDGER_FILE, 기본 TEXT), dueMinutes?(10~4320, 기본 120), roomId?, requestId(UUID)}` → `{task, woken, handoffMessage, next?}`. 쓰기 도구(코디 대화에서는 승인 카드 뒤 실행). 동의: `assistant-room:write`, 또는 코디 앱 내부 연결의 `coord:draft`. `roomId`가 없으면 가장 최근 열린 방, 없으면 「내 비서방」을 만든다. 방에 `[코디 위임 #작업-<code>] <assignee>에게 …` 글(authorKind=CODI)을 올린다. `instruction`에 열쇠·비밀번호·전화번호·이메일 형태가 있으면 400. 같은 `requestId`는 같은 일을 돌려준다. `handoffMessage`는 `phone_action DELEGATE`로 그 비서 앱에 넘길 글. 여러 비서에게 맡기려면 비서마다 한 번씩 부른다(코디 대화에서는 같은 차례에 부르면 승인 카드가 함께 올라감). `assistant_room_post`·`ask_assistants`만으로는 맡긴 일(`assistant_task_status` 목록)이 생기지 않는다(2026-12-14).
- `assistant_task_status {taskId?}` → `{task}` 또는 `{tasks}`(최근 20). 완료는 맡은 비서의 글(코디 전달 포함)만 센다. 다른 비서가 `#작업-<code>`를 적거나 답글을 달아도 완료가 아니다(2026-12-22). 읽기. 동의: `assistant-room:write` 또는 `coord:draft`.
- task: `{taskId, code, roomId, taskPostId, assignee, instruction, expectedOutput, status(REQUESTED|IN_PROGRESS|DONE|FAILED|TIMED_OUT), resultPostId, resultAuthor, resultPreview, dueAt, createdAt, updatedAt}`. 완료: 같은 방에서 맡긴 글 뒤에 `AI_CONNECTOR`·`AI_LINK`·`RELAYED` 글이 맡긴 글에 답글(`replyTo`)이거나 본문에 `#작업-<code>`를 적으면 DONE. `OWNER`·`CODI` 글은 세지 않는다. 기한이 지나면 TIMED_OUT(늦게 온 답도 DONE), 방이 닫히면 FAILED.
- `f2r_task_request {type(LEDGER|WIKI), instructions(≤3000), source?(≤300), requestId(UUID)}` → `{jobId, type, title, status}`. 쓰기 도구. 동의: `coord:draft`, 역할 TUTOR·ADMIN. 작업 열쇠(`f2rj_`) 연결은 403. `coord_jobs kind=SERVER_TASK`로 대기열에 올리고 서버 작업자가 바로 시작한다.
- `f2r_task_list {}` → `{tasks:[{jobId,type,title,status,summary?,approvals?,error?}], open:[{jobId,kind(PC_TASK|LECTURE|SERVER_TASK),status,phase,title,cancellable}]}`. tasks = 본인 서버 작업 최근 10건, open = 코디 「맡긴 일」 카드와 같은 끝나지 않은(queued·approved·running) 본인 작업 최대 50건(새것부터).
- `f2r_task_cancel {jobIds[1..50]}` → `{cancelled:[jobId], skipped:[{jobId,reason}]}`. 쓰기 도구, 동의·역할은 `f2r_task_list`와 같다. 종류별 기존 취소 규칙: PC_TASK = `f2r_pc_task_cancel`(대기 중 또는 하루 넘게 멈춘 처리 중), LECTURE = `f2r_lecture_cancel`(conti·approved, 또는 하루 넘게 멈춘 running — 예약 환원·청구 없음), SERVER_TASK = 대기 중만. 본인 작업이 아니거나 규칙에 맞지 않으면 skipped. 소프트 취소(`cancelled`), 물리 삭제 없음.

**서버 작업자 처리**
- 작업을 맡긴 연결(grant)의 권한으로 도구를 부른다. 종류별 허용 도구: LEDGER = `f2r_ledger_summary`·`f2r_ledger_questions`·`f2r_ledger_answer`·`f2r_ledger_rule_change`·`f2r_ledger_file_prepare` + 읽기(`f2r_inbox_list`·`assistant_room_list`·`assistant_room_read`·`assistant_task_status`), WIKI = 내신 Wiki `list_exam_contexts`·`get_final_context`·`get_jikbo_context`·`get_material_pages`·`save_final`·`save_jikbo`·`save_generated_test`·`save_generated_questions`·`register_weekly_exam_draft` + 같은 읽기. `f2r_confirm`·`f2r_undo`는 부를 수 없다.
- 쓰기·초안 도구는 실행하지 않고 승인 결정으로 남는다. 끝나면 결정마다 사용자의 코디 대화에 승인 카드(CONNECTOR_DRAFT 턴)를 하나씩 넣는다. 기록은 사용자가 승인한 뒤 서버가 한다.
- 상한: `server-worker.max-steps`(기본 12), `server-worker.max-minutes`(10), `server-worker.max-cost-krw`(3000). 단계마다 `coord_job_events`(actor=SERVER)에 진행 줄, `server_task_usage`에 토큰·금액을 더한다. `anthropic.enabled=false`면 작업은 바로 FAILED.
- 설정: `server-worker.model`, `server-worker.price.{input,output,cache-read,cache-write}-krw-per-mtok`, `server-worker.billing.enabled`(기본 false — 화면에는 「청구 예정 … (MVP 기간 무료)」).
- 작업자 지시문은 `${f2r.core.dir}/prompts/<key>.md`(기본 `/opt/f2r/core-private`, key: `ledger_worker`·`wiki_worker`·`production_worker`·`routing`)가 있으면 그것을, 없거나 읽지 못하면 짧은 기본 문장을 쓴다. 처음 읽은 값을 기억한다(`WorkerInstructions`).

**화면 API**
- `GET /api/dashboard/codi-agent/assistant-rooms/tasks` → `[task]`(ADMIN·TUTOR, 본인 것만).
- `POST /api/dashboard/codi-agent/assistant-rooms/tasks/{taskId}/sent` → task(REQUESTED → IN_PROGRESS). `POST …/{taskId}/fail` → task(열린 일 → FAILED). 같은 출처 `Origin`만, 다른 계정의 일은 404.
- `GET /api/dashboard/codi-agent/pending-cards` (2026-12-19, ADMIN·TUTOR) — `{count}`: 지금 코디 대화에서 아직 누르지 않은 승인 카드 수(30분 안). 코디 앱 첫 화면(코디 손)이 30초마다 읽어 「승인 기다리는 카드 N건 보기」 버튼을 보이고, 누르면 대화창으로 넘어가 대화를 서버에서 다시 불러온다. 승인 기다리는 초안 알림의 「열기」(승인 화면)는 원장에게도 보인다.
- `GET /api/dashboard/codi-agent/alerts` 응답 카드에 맡긴 일 카드가 앞에 붙는다(일반 카드 최대 4개와 따로 최대 3개). `kind`: `WORK`(제작·인강·서버 작업 상태, `hideKey` `WORK:<jobId>`·`WORK_DONE:<jobId>`), `ATASK`(맡긴 일 결과·시간 초과, `ATASK:<taskId>`·`ATASK_LATE:<taskId>`). 카드에 `more`(펼침 줄: 금액·작업 번호) 배열이 추가됐다(다른 카드는 빈 배열). 화면은 보일 때 30초마다 다시 읽는다.

## 학원 전용 코디 — 학생용 파일럿 (V1202, 2026-12-26)

화면: `/student`(학생 앱, 공개 빈 틀 — 데이터는 아래 API), `/easy/student-codi`(원장 주간 리포트, ADMIN). 설치 정보 `GET /manifest-student.json`(id·start_url `/student`). 디지털 모의고사와 주소·설치·로그인이 따로다(원장 지시 2026-12-23). 예전 `/naesintest/app/codi`와 `/naesintest/app`은 `/student`로 보낸다.

**학생 API** `/api/naesintest/app/codi`(쿠키 `F2R_STUDENT_APP`, role `STUDENT_APP`). 학생·사업체 번호는 받지 않고 로그인 코드로만 정한다. 응답 `Cache-Control: private, no-store`.
- `GET /home` → `{brand, callName, grade, consented, usageNotice, ideaNotice, nickname, creditOk, betaOk, promoOk, examTitle, examDate, cards[{kind, title, body, action{label, feature}}](1~3, 동의 뒤), daysLeft, dailyLimit, usedToday, todayLeftPct, performanceChip, candidates[], credits{feature: 문구}, assistants[], academyUrl}`. `academyUrl`(동의 뒤)은 학생이 다니는 학원의 공개 홈페이지 주소이고, 공개 중인 홈페이지가 없으면 null(버튼 숨김). `todayLeftPct`(동의 뒤, 0~100)는 학생 1명 오늘 비용 몫(`student-daily-cost-krw`, 기본 700원) 중 남은 비율(2026-12-20). `performanceChip`(동의 뒤)은 「수행평가 도와줘」 버튼 표시 여부(`buildit.student-codi.performance-chip`, 기본 false = 방학에 숨김, 2026-12-13). `callName`은 별명 → 없으면 성을 뺀 이름(네 글자 이상은 복성일 때만 두 글자를 빼고 아니면 이름 전체).
- `POST /consent {age14Plus, guardianConfirmed}` → home. 만 14세 미만인데 보호자 확인이 없으면 409(화면은 보내기 전에 빠진 것을 말해 준다).
- 로그인이 풀리면(401) 화면은 원장님께 받은 접속 코드를 넣으라고 한 줄로 알리고, 그 자리에서 넣는다(다른 화면으로 보내지 않음). 시험 목록은 「시험만 보기」(`/naesintest/app?exams=1`)에서만 보인다.
- `PUT /profile {nickname, creditOk, betaOk, promoOk, examTitle, examDate}` → home.
- `POST /dictation` (본문 = 녹음, `Content-Type: audio/*`, 10MB까지) → `{text}`. 말한 소리를 글로 바꾼다(코디 받아쓰기와 같은 `codi.dictation`). 동의 뒤, 하루·월 한도 안에서만. 녹음과 글은 저장하지 않는다. 받아쓰기 비용은 학생 비용 집계에 넣지 않는다. 아이폰·아이패드 홈 화면 앱처럼 브라우저 음성 인식이 막힌 곳에서 쓴다. 꺼져 있으면 503.
- `POST /ask` multipart `feature`(PHOTO_SOLVE·CHIP_TODAY·CHIP_PERFORMANCE·CHIP_WEAK·ASK_TYPED·ASK_VOICE·SIMILAR_PRACTICE — 처음 안내 카드는 ASK_TYPED로 정해진 문장을 묻는다. SIMILAR_PRACTICE는 `text`에 유형 이름이 있으면(내 거울의 다시 틀리는 유형) 그 유형으로, 없으면 `q[]`·`a[]`의 방금 푼 문제로 비슷한 문제 3개를 만들고 정답 없이 다시 풀어 정답이 같은 문제만 `cards[]`에 `{type:"PRACTICE", topic, problems:[{question, choices[], answer, explanation}]}`로 준다. 푼 문제가 없으면 400, 확인된 문제가 없으면 502. 채점·오답노트는 학생 휴대폰에만 저장), `text?`, `q[]`·`a[]`(최근 12턴까지 모델에 보냄, 한 차례 글 8000자까지 — 2026-12-14 6턴·2000자에서 올림), `photo?`, `phoneReady?`(기기가 휴대폰 직접 조작 가능이라고 알릴 때 true, 기본 false) → `{text, usedToday, dailyLimit, cards[]}`. 동의 전 403, 하루 한도 초과 429, 학생 1명 오늘 비용 몫(700원) 도달 429(「오늘 코디 몫을 다 썼어!…」), 학생 1명 이번 달 몫(`student-monthly-cost-krw`, 2만 원) 도달 429(「이번 달 내 코디 몫을 다 썼어…」), 학원 월 비용 상한 도달 429(「이번 달 코디 사용량이 다 찼어. 원장님께 알려 줘.」 — 상한 = max(`monthly-cost-cap-krw`, 학생 월 몫 × 동의 학생 수), 설정 0이면 멈춤; 모두 모델 호출 전, 2026-12-20), Claude 비활성 503, 연결 실패 502. 성공·실패·응답 시간·비용은 서버가 익명 ID로 기록한다. 오늘 비용 몫이 차면 글 질문은 하이쿠만 이어서 답하고, 사진 풀이·비슷한 문제·「더 깊게」는 `429`다(횟수·월 한도는 모두 `429`, 원장 지시 2026-12-24).
  - 학생 도구(2026-12-10, 두 공급자 공통): `student_mock_exams`(내 디지털 모의고사 — 상태·점수·틀린 문항·앱 링크), `student_materials`(우리 학교 디지털 내신문제·학원 수업 범위와 숙제·채점된 학습지, 읽기만), `student_phone_action`(원장 `phone_action`과 같은 카드·승인 규칙, 로봇청소기 제외, 앱 열기 `OPEN_APP`(알려진 앱: 유튜브·인스타그램·틱톡·네이버·구글 클래스룸·EBSi·클래스카드·구글 캘린더 — 공식 https 주소, 그 밖의 앱은 「홈 화면에서 열어 줘」 안내)·https 링크 `LINK` 추가). 학생은 로그인 코드로만 정해지고 도구 인자에 학생 번호가 없다. 원장 F2R 도구는 붙지 않는다.
  - `cards[]`(저장 안 함, 이 답에만): `{type: "STUDENT_LINKS", summary, links[{label, url}]}`(같은 사이트 경로) 또는 `{type: "PHONE_ACTION", summary, status, approval, phone{app, action, target, message, record, when?, minutes?, subject?, url?}}`. 서버는 실행하지 않는다 — 학생이 카드 버튼을 눌러야 열리거나 보내진다(보내기·위임은 누르는 것이 1회 승인).
  - 개념 답변(2026-12-24, 원장 지시): `study_topic {query, subject}`는 F2R이 새로 쓴 국어·수학·통합사회·통합과학 정리에서 맞는 주제를 최대 2개 찾는다. 모델에는 정리만 주고 O·X의 답은 주지 않는다. 카드 `{type: "STUDY_TOPIC", summary, topic{unit, title, line, points[], table[][], traps[], example?{q, step, answer}, ox[{text, right, why}]}}`로 화면에 정리와 O·X가 뜨고, O·X의 답은 학생이 고른 뒤에 보인다. 없는 내용이면 빈 결과와 「학원 정리 자료에 없는 내용」을 준다. 도구는 `buildit.student-codi.topic-subjects`(원장이 표본을 확인한 과목, 기본 비어 있음)에 있는 과목만, `topic-test-students`(기본 50, 시험 학생)에게는 네 과목 모두 보인다. 영어 개념 정리는 없다.
  - 영어 지문 답변(2026-12-26, 원장 지시): `passage_guide {book?, no?, sentence?}`는 F2R이 만든 영어 모의고사·부교재 해설(문장별 해석·흐름·어법·내신에 나올 곳·어휘·확인 문제)을 책과 문항 번호나 지문 속 영어 문장으로 찾는다. 하나로 정해지면 `{guide, message}`, 여럿이면 `{candidates[{book, no, title}], message}`, 없으면 `{message}`. 시험지의 보기·정답 번호는 들어 있지 않다. `passage-open=false`면 시험 학생만 도구가 보인다.
  - 자료 카드(2026-12-24): `student_materials {kind: "PACK"}`(`ALL`에도 포함)은 배정받은 학원 예상문제의 해설서·문제지를 `{type: "STUDY_SHEET", summary, sheet}`로 준다. `sheet`는 아래 자료 보기 목록의 한 줄과 같다.
- `POST /compare {answers:[{source:"비서 A"|"비서 B", text(≤4000자), ok}]}`(정확히 두 개) → `{report, usedToday, dailyLimit}`. 학생 비서실장: 내 외부 AI 비서 두 곳의 답 비교(학원 핵심 업무 자리, 번호·메일 가림, 저장 안 함). 형식이 다르면 400, 하루 한도 초과·학원 월 비용 상한 도달 429, 동의 전 403.
  - 화면(2026-12-10): 「AI 답 비교하기」에서 질문을 내 AI 앱에 보낸다(코디 앱: 등록된 앞의 두 앱 `CodiShare.handoff`, 없으면 공유창 / 웹: 공유·복사). 답은 붙여 넣거나 코디 앱에서 「공유 → 코디」로 받는다(`CodiShare.peek`, 학생 화면 `/student`도 대화 화면으로 인정). 전화번호·메일이 보이면 보내지 않는다. 두 답이 모두 있을 때 이 API를 부른다.
- `GET /invite` → `{path:"/i/{10자}", joined}`. 학생 「친구 초대하기」: 원장 코디와 같은 나만의 초대 링크(`codi_invite_codes`, 주인 번호는 학생 앱 로그인 번호 = -학생 번호, 스키마 변경 없음). 링크에는 무작위 코드만 있고 이름·학교·학원·연락처는 없다. 가입한 사람이 누구인지는 주지 않는다. 처음 부르면 코드를 만든다. 동의 전 403. 보내기는 학생이 카카오톡(앱: `CodiKakaoShare`, 웹: 카카오 공유 창 `app.kakao.share.javascript-key`)·공유·복사로 직접 한다. 링크를 누른 사람은 `GET /i/{code}` → `/?from=codi-invite`로 가서 가입하면 학생에게 귀속된다.
- `GET /admissions/news` → `{items:[{id,title,label,summary,publishedOn,url}], total, moreUrl}`. 「바뀌는 입시」 공개 글 최신 3편(하루 3편 예약 게시가 그대로 반영). 동의 전 403.
- `POST /admissions/ask {message, academicYear?}` → `{text, academicYear, sources:[{title,url}], usedToday, dailyLimit}`. 원장 입시상담과 같은 엔진으로 입시 자료를 찾아 근거와 함께 답한다. 학년도는 질문에 적은 값 > 고른 값 > 학년(3학년=2027, 그 밖 2028). 두 학년도를 함께 물으면 400. 하루 한도·월 상한은 코디 질문과 같이 센다(429). 질문은 학생과 잇지 않은 익명 세션으로 묻는다.
- `POST /events {feature, outcome, latencyMs}` → 204. AI 없는 화면 기능(카드 누름·숨김, 휴대폰 안내 단계, 시험까지 며칠, 비서 앱에 맡기기, 답 비교 질문 보내기 `ASSISTANT_SEND`, 처음 안내 카드 `GUIDE_OPEN`, 친구 초대 `INVITE`, 연습 문제 채점 `PRACTICE_GRADE`, 오답노트 열기 `WRONG_NOTE_OPEN` 등)과 AI 기능의 ABANDON/FAIL만. 정해진 기능 이름이 아니면 400.
- `POST /ideas {kind: FEEDBACK|SUGGESTION|ISSUE, text?(1,000자), rating?}` → 204. 글이 있으면 비서방(`CODI_FEEDBACK_ROOM_ID`)에 「학생 앱 의견 · 코디 전달」로도 올라간다: 이름 가운데를 가린 이름(김○수)·학년·종류·글(글 속 학생 이름·연락처 가림). 비서방에 못 올려도 204이고 학원 기록에는 남는다. `POST /votes {candidateKey}`(이번 주 후보만) → 204. `GET /contributions` → 내가 한 기여 `[{kind, summary, adopted, status, reflectedOn, releaseRef, at}]`.
- `GET /handoff` → `{text, approvalRequired: true}`(비서 앱에 건넬 시험·범위·약점 정리, 이름·연락처 없음). `DELETE /records` → 204(내 원본 사용 기록·제안·투표 삭제 + 익명 ID 교체, 주간 집계와 비서방에 올라간 의견은 남음).

- 학교 자료 올리기(2026-12-20, 학원 관리): `POST /materials`(multipart `kind`=PAST_EXAM|SCOPE|PERFORMANCE|OTHER, `subject?`, `note?`(500자), `photos` 1~10장, 각 12MB, 학생당 24시간 60장) → 사진 정리(메타데이터 제거) 뒤 그 학원 원장의 받은 자료함(`codi_inbox_items`, 분류 PAST_EXAM/SCOPE/OTHER, 제목 「[학생 자료] 고2 학교 · 과목 · 종류 · 가린 이름」)에 넣는다 → `{count, message}`. `GET /materials` → `{items[{id,title,state,receivedAt}](최근 30), notice}`. `DELETE /materials/{id}` → 원장이 아직 쓰지 않은(PENDING) 내 자료만 버림 처리(204, 아니면 409). 수행평가 기록은 목록·취소 대상이 아니다. 원장·세븐은 자료함의 「제작 공장 맡기기」·`f2r_inbox_list`로 직보·예상문제로 잇는다. 학생별 스위치 MATERIALS.
- 수행평가 도움: `POST /ask` `feature=PERFORMANCE_COACH`(글·사진 선택) → 하이쿠가 먼저 답(Claude를 못 쓰거나 실패하면 평소 자리), `PERFORMANCE_DEEP` → 평소 자리(사진이면 학원 핵심 업무). 하루 한도에 센다. 질문·답은 워드 파일(과 사진)로 원장 받은 자료함에 「[수행평가 기록]」으로 남는다. 학생별 스위치 COACH.

**원장 API** `/api/admin/easy/student-codi`(ADMIN + `requireAllowedBusiness`, `?businessId=`)
- `GET /daily?date=YYYY-MM-DD` → 하루 실증 숫자(한국 날짜, 없으면 오늘. 연습 학생 제외, 이름·글 내용 없음): `date, visitedStudents, askedStudents, answeredStudents, questions, answers, answerPct(물은 것이 없으면 null), features[{feature, ok, failed, abandoned}], ratedGood, ratedBad, studentMessages, teacherMessages`. MCP `read_easy`로도 읽는다.
- `GET /report?week=YYYY-MM-DD` → 주간 리포트(숫자만, 실명 없음): `invited, joined, activeWeek, active3PerWeek, retention4wPct, costPerPersonWon, costTotalWon, monthBudget{month(YYYY-MM, 한국 시간), spentWon, capWon, reached}(학원 전체 학생 코디의 이번 달 추정 AI 비용과 월 상한 `buildit.student-codi.monthly-cost-cap-krw`), firstUseMedianMin, buttonPct, channels, featureRanking, dropoffs, missingRequests, topDemands, voices, reflected, candidates(3, candidateMethod=RULES), summary(실증 요약 3줄), promo(홍보용 성과 요약, 허락한 학생만)`.
- `POST /contributions/{id} {status, featureKey?, releaseRef?, reflectedOn?}` → 채택·반영·보류 표시.
- `GET /consents` → 가린 이름·학년·동의 종류·`features{KEY: 켜짐 여부}`. `POST /consents/{studentId}` → 원장이 보호자 서면 동의를 확인했다고 표시(ACADEMY_PAPER).
- 학생별 기능 스위치(2026-12-20): `GET /features` → `{KEY: 이름}`(STUDY 비슷한 문제·오답노트, ADMISSIONS 입시상담·입시 뉴스, MATERIALS 학교 자료 올리기, COACH 수행평가 도움). `POST /features/{studentId} {feature, on}` → 그 학생에게만 켜기·끄기(204, AI 호출 없음, 앱 재설치 없음). 학생 `GET /home`의 `features{KEY: boolean}`으로 화면이 꺼진 기능을 숨기고, 서버도 꺼진 기능 호출(비슷한 문제, `/admissions/*`)을 403으로 막는다.

## 학생 초대와 직접 카톡 공유

- `f2r_exam_assign {inviteStudents?}`는 생략하면 계정 설정을 따른다(기본 켜짐). 초안에 예상 발급·건너뛸 수를 표시한다. 동의 뒤 확정하면 배정과 초대 카드를 한 트랜잭션으로 생성한다.
- `f2r_student_invite {businessId?,classId?,studentIds?,requestId?}`는 반 또는 학생 목록 하나를 받아 **초안·동의 없이 학생별 링크를 바로** 돌려준다(원장 지시 2026-12-24 「어디 가서 뭐 하라는 것은 없애고 대화창에서」): `{status:"ready", students:[{studentId, maskedName, alreadyUsingApp, messageToSend}], answerNow}`. `messageToSend`는 카톡에 그대로 붙일 글과 링크다. 쓰던 링크가 있으면 같은 링크, 없으면 새로 만든다. 외부 연결(Claude 앱·ChatGPT)은 앞서 다른 비서의 글을 읽었어도 바로 준다(2026-12-24). 코디 대화 턴만 다른 비서의 글을 읽은 턴(`McpTaint`)이면 링크 대신 초안(`jobId`)을 만들어 그 대화의 카드로 확인한다(서버가 `ownerCard`를 붙임, 모델이 넣은 값은 지움).
- `f2r_exam_assign`은 사용자가 학생(반)과 시험을 정해 보내라고 지시했고 초안이 그 지시와 같으면 다시 묻지 않고 `f2r_confirm`까지 이어서 끝낸다(원장 지시 2026-12-24).
- 확정 결과는 `inviteCardUrl`, `created`, `skippedActive`, `expiresAt`을 제공한다. `GET /dashboard/student-invites/{batchId}?notStarted=true`는 해당 사업체 원장과 관리자만 열며 다른 사업체에는 404다. 배정 카드의 미응시 필터에 한해 같은 링크를 다시 공유한다.
- 숙제 알림(V1263, 원장 지시 2026-12-23): `GET /api/naesintest/app/codi/push/key` → `{key}`(공개 열쇠), `POST /push` `{endpoint}` 이 휴대폰에 켜기(브라우저 회사 알림 서버 주소만, 바로 한 번 보냄), `DELETE /push` `{endpoint}` 끄기, `POST /push/message` `{endpoint}` → `{mine,title,body}`(알림을 켠 학생과 로그인한 학생이 다르면 `mine=false`, 숙제 내용 없음). 서버는 10분마다(09~21시) 학원에서 새로 적은 숙제를, 수업 전날 19시부터 지난 공부와 숙제를 알린다. 알림 신호에는 내용이 없고 휴대폰이 학생 로그인으로 내용을 가져간다. 학생이 따로 켜지 않아도 등원·하원·공부 정리를 처음 누를 때 휴대폰 허용 창을 띄우고, 허용하면 자동으로 켠다(학생이 스스로 껐거나 다른 학생이 켠 휴대폰은 그대로 둔다). 아이폰은 iOS 16.4 이상 + 홈 화면 아이콘으로 연 앱만. 학원이 만든 예상문제를 새로 배정해도 같은 시간대에 한 번 알리고, `body`에 「풀 문제: 제목」을 적는다(V1268, 2026-12-24).
- `GET /api/naesintest/app/codi/mirror` 「내 거울」 → `{goals:[{goalId,kind,subject,examTitle,examDate,daysLeft,targetScore,recent,basis,forecast,targetGrade?,recentGrade?}], subjects:[{subject,points:[{on,title,score}]}], repeats:[{tag,subject,wrong,seen,level,days:[{on,ok}]}], habits:[{key,name,state,line}]}`. 로그인한 학생 자신의 것만. AI를 부르지 않는다. 학생 앱 「진학 진단」도 이 응답의 영어 모의고사 등급과 다시 틀리는 유형을 쓴다(따로 부르는 주소 없음). `forecast`는 네 번·세 날 이상 본 과목의 60일 안 시험만(추정), 등급은 절대평가인 영어 모의고사만, 기록이 모자란 습관은 `state=NONE`.
- `GET /api/naesintest/app/codi/sheets` 「채점·확인 시험」 → `{checks:[{sheet,subject,count,minutes,right?,on?,grade?:{grade,low,high}}], grades:{과목:{right,on,table:[{grade,low,high}]}}, skills:[{subject,tag,seen,wrong,level|null,first|null}]}`. `checks`는 그 학년 것만, 등급은 처음 본 날 결과.
- `GET …/sheets/{쪽}` → `{sheet,subject,minutes?,items}`. 종이는 `{no,tag,result?(오늘 채점한 것)}`, 확인 시험은 `{no,html,choices}`(정답은 주지 않음). 없는 쪽은 404.
- `POST …/sheets/{쪽}` 종이 `{wrong:[번호], blank:[번호]}`(나머지는 맞음, 그날 안에 다시 내면 고침) · 확인 시험 `{answers:{번호:1~5}}`(그날 처음 낸 답만 남음) → 위 응답에 `right,total,wrongTags,grade?(처음 볼 때만),items?(정답·풀이)`를 더한 것.
- `PUT /api/naesintest/app/codi/mirror/goals` `{kind:NAESIN|MOCK, subject, examTitle?, examDate?, targetScore?, targetGrade?}` 목표 정하기·고치기(종류·과목마다 하나). `targetGrade`는 영어 모의고사만. 잘못된 값은 400. `DELETE …/mirror/goals/{goalId}` 지우기(남의 것이면 404). 둘 다 바뀐 거울을 돌려준다.
- `GET /api/naesintest/app/codi/records` → `{attendance:[{date,label,time}], gradings:[{id,date,subject,material,correct,total,wrong:[{no,topic,reason}]}]}`. 로그인한 학생 자신의 학생부만. 정정된 출결·채점 전 기록은 빼고(앱에서 푼 시험은 2026-12-24부터 보인다) 선생님 피드백·메모는 보내지 않는다. `POST /records/coach` → `{date,text}` 가장 최근 채점일의 오답·수업 내용·적힌 숙제로 부족한 부분을 말해 준다(숙제가 없으면 지어내지 않음, 학생 하루·월 한도를 같이 씀, 원장 지시 2026-12-23).
- `POST /api/naesintest/app/codi/study-log`(multipart `text?`, `photos?` 최대 5장, 둘 중 하나는 필요) → 「배운 것·다음까지 숙제」로 정리해 학생부 수업 기록(`easy_lesson_records.source=STUDENT`, 오늘 날짜)에 저장하고 `{id,date,learned,homework,mine}`을 돌려준다. 사진은 정리에만 쓰고 저장하지 않으며 학생 하루·월 한도를 같이 쓴다. `PUT /study-log/{id}` `{learned,homework}`는 학생이 적은 기록만 고친다(선생님 칸은 유지). `GET /study-log` → `{items}` 최근 20건(선생님 메모 제외). 숙제는 첫 화면 「학원 숙제」 카드에 이어진다(원장 지시 2026-12-23).
- 선생님과 이야기(V1271, 원장 지시 2026-12-24): `GET /api/naesintest/app/codi/messages` → `[{id, mine, body, at, read, task, result, codi}]`(최근 100개, 오래된 글부터. 여는 것이 읽음. codi = 코디가 쓴 글, 양쪽 모두 mine=false. 글에 「수행」·「코디」가 있거나 코디 답에 30분 안에 이어 쓴 학생 글이면 코디가 몇 초 뒤 같은 방에 답하고, 그 밖에는 AI를 부르지 않는다. 글 쓰는 칸 옆 코디 얼굴은 그 글 앞에 「코디야, 」를 붙여 보내며 따로 만든 API는 없다. 답은 학생의 하루 횟수·월 비용 한도에 함께 센다), `POST` `{body}`(1~1000자), `DELETE /{id}`(내가 보낸 글만). 숙제 「다 했어요」(V1272): `GET /homework` → `{text, date, state}`(가장 최근 숙제, state는 null·TOLD·DONE·PARTIAL, 숙제가 없으면 `{}`), `POST /homework`(같은 숙제는 글 하나). 학생 번호는 받지 않고 로그인한 학생 본인만 다룬다.
- 원장용 앱 `/teacher`(설치 안내·로그인 → 학생 화면 보기·학생과 이야기). 실제 학원 일은 Claude 앱에서 한다. API는 ADMIN·TUTOR이고 자기 사업체의 앱 사용 학생만: `GET /api/tutor/easy/teacher-app/students` → `{students:[{businessId, studentId, name, grade, unread, last, lastAt}], preview}`, `GET|POST /students/{studentId}/messages?businessId=`, `DELETE /students/{studentId}/messages/{id}?businessId=`(학원이 보낸 글만), `GET /students/{studentId}/glance?businessId=` → `{homework, study, grading, attendance, prep}`(학생 한 명 요약. `homework.state`에 학생이 「하는 중」이라고 알린 `DOING`이 있다. `prep` = 다음 수업 준비 `{nextClass, stuck:[{id, text}], blanks:[{title, nos}], exams:[{title, status, answered, total, closesAt}]}`: 학생이 「다음 수업에 물어보기」로 남긴 문제, 7일 안에 낸 시험에서 비워 둔 문항, 지금 풀 수 있는 안 낸 시험 3개까지), `POST /students/{studentId}/messages/{id}/stuck?businessId=`(막힌 문제를 수업에서 봤다 → 준비 목록에서 뺀다), `POST /students/{studentId}/messages/{id}/homework?businessId= {result: DONE|PARTIAL}`(학생이 알린 숙제 확인 → 오늘 학생부 숙제 확인에 기록), 말하기는 기존 `POST /api/codi/dictation`을 쓴다, `GET /push/key`, `POST /push {endpoint, test}`(이 휴대폰에 학생 글 알림. 볼 수 있는 학원마다 한 줄, 다시 부르면 맞춤), `POST /push/message` → `{title, body}`(가장 새 안 읽은 학생 글, 서비스 워커가 부름), `POST /feedback {text(1~1000자), requestId(UUID)}` → `{sent:true}`(사용 의견을 운영 비서방에 「원장용 앱 의견 · 코디 전달」로 올림. 학생 이름·전화는 가림), `GET /links` → `[{businessId, studentId, name, grade, entered}]`(앱 링크를 보낼 자기 학원 재원생 모두. 아직 안 들어온 학생이 먼저. 링크는 고른 학생만 기존 `POST /api/tutor/easy/students/{studentId}/app-link`로 받는다), `POST /preview` → `{path}`(연습 학생 `buildit.student-codi.preview-student-id`의 앱 링크). 학원이 보낸 글은 알림을 켠 학생 휴대폰에 9~21시에 바로, 밤에는 아침에 알린다. 원장 쪽 알림은 없고 목록에 안 읽은 수가 보인다.
- 원장·강사 앱 출결 `/teacher/attendance`·수납 `/teacher/tuition`. API는 `/api/tutor/easy/day/**`(ADMIN·TUTOR, `businessId` 필수, 자기 학원과 그 학원 학생만. 다른 학원 학생은 404): `GET /businesses?tuition=`(쓸 수 있는 학원과 `owner`) · `GET /attendance`(오늘) · `POST /attendance/{studentId}` `{type: CHECK_IN|CHECK_OUT|LATE|ABSENT|EARLY_LEAVE}`(지금 시각, 같은 기록이 있으면 그대로) · `DELETE /attendance/events/{eventId}`(취소, 기록은 superseded로 남음) · `GET /tuition?month=YYYY-MM` · `POST|DELETE /tuition/{studentId}/paid`(전액 받음·취소. 이 화면에서 적은 것만 취소, 그 밖은 409) · `PUT /tuition/{studentId}/fee` `{amount}` · `POST /students` `{name, school, grade, fee}` · `PUT /students/{studentId}` · `POST /students/{studentId}/leave`(그만둠. 기록은 남음). 다른 학원에도 다니는 학생의 정보·수강료는 TUTOR가 바꿀 수 없다(409).
- 2027년 소상공인 대출·지원 `/teacher/support`(공개 화면): 중기부 공고 제2026-702호·제2026-705호를 정리해 보인다. 내용은 `SmallBizSupport2027`에 있고 DB와 API는 없다.
- 광고 영상 만들기 `/teacher/ads`(원장·강사 로그인). API는 `/api/tutor/easy/ad-reels`이고 자기 것만 보인다(다른 사람 것은 404).
  - `GET` → `{open, points, price, reels[]}`. `POST {requestId, academy, legal, ask}` → 대본 쓰기 시작(`WRITING`). 잔액이 한 편 값보다 적으면 409. 같은 `requestId`는 한 번만 쓴다.
  - `GET /{id}`, `PUT /{id}`(대본·색 고치기, 만드는 중이면 409), `DELETE /{id}`, `GET /{id}/scenes/{n}.jpg`(장면 미리 보기).
  - `POST /{id}/video` → 처음 한 번만 1,000포인트를 쓰고 만들기 시작. 이미 낸 광고를 고쳐 다시 만드는 것은 무료. 첫 영상을 못 만들면 포인트를 돌려준다. `GET /{id}/video?save=`는 mp4.
  - 대본의 `voice`는 `FEMALE`(기본)·`MALE`·`NONE`, 장면마다 `say`(읽어 줄 말, 60자·모두 200자)를 둔다. 서버 무료 목소리가 꺼져 있으면(`GET`의 `voice:false`) 소리 없이 만든다. 목소리를 쓰면 마지막 장면에 「AI 목소리」라고 적는다.
  - 상태: `WRITING → DRAFT → QUEUED → MAKING → DONE`, 실패는 `WRITE_FAILED`·`FAILED`.
  - 인스타그램 올리기: `GET /teacher/instagram/connect?reel=`(인스타그램 로그인으로 보냄) → `GET /teacher/instagram/callback`(원장이 허용한 뒤 돌아옴, Meta 앱 설정에 이 주소를 등록해야 함). `GET /{id}/instagram` → `{open, username, status: NONE|SENDING|DONE|FAILED, link, reason}`, `POST /{id}/instagram {caption}` → 올리기 시작(연결이 없거나 영상이 없으면 409), `DELETE /api/tutor/easy/instagram` → 연결 끊기. `GET /api/sns/media/reels/{token}.mp4`는 인스타그램 서버가 가져가는 주소로 올리는 동안에만 열린다.
- 홈페이지 만들기 `/teacher/homepage`(ADMIN·TUTOR, 자기 학원만). API는 `/api/tutor/easy/homepage`이고 모두 같은 모양 `{open, points, makePrice, editPrice, academy, url, address, ownAddress, published, changed, revision, page, photos[], job, undo}`를 돌려준다.
  - `POST {requestId, fresh, ask}` → 만들기(`fresh:true`) 또는 말로 고치기. 포인트를 먼저 쓰고 뒤에서 쓴다(`job.status` `WRITING → DONE|FAILED`). 못 만들면 돌려준다. 잔액이 모자라거나 이미 만드는 중이면 409.
  - 무료: `POST /dress {look, color}`, `POST /undo`(마지막으로 고친 것), `POST /photos`(multipart `photos`, 모두 10장), `DELETE /photos/{token}`, `POST /publish {revision, address, force}`. `address`는 임시 주소(`academy-…`)를 쓰던 학원만 쓴다. 공개본이 그 사이 바뀌었으면 409 `LIVE_CHANGED`.
  - 화면 아래에 코디가 늘 있어 글이나 말로 시키면 고친다(`POST {fresh:false}`, 고치는 동안에도 미리 보기를 보인다). 「포스터로 바꿔 줘」「초록색으로 바꿔 줘」「되돌려 줘」는 화면이 알아듣고 무료 API(`/dress`, `/undo`)를 부르고, 「발행해 줘」는 주소와 「발행하기」 단추를 보여 준다.
  - 내용은 작업본의 `builderDraft.pageJson`(아래 「한 장짜리 홈페이지」)에 저장되고 `publish`에서만 공개된다. 공개 사진은 `GET /api/academies/page-photos/{token}`(로그인 없음, JPEG).
- 학원 이름 `/teacher/academy`(ADMIN·TUTOR): `PUT /api/tutor/easy/academy-name` `{name}`. 학원이 없으면 비공개로 만들고 있으면 이름만 고친다. 사업체 이름도 함께 바뀐다.
- 학생 초대 `/teacher/students`(원장만). API는 `/api/tutor/easy/student-links?businessId=`: `POST /invite` → `{url, qrSvg}`(학원마다 하나, 여러 명이 쓰는 링크 `/j/{code}`) · `GET`(신청·연결된 학생 `[{linkId, name, school, gradeLabel, joined, match}]`) · `POST /{linkId}`(받기. 명단에 이름·학년이 같은 학생이 한 명이면 그 학생과 잇고, 아니면 새로 등록) · `DELETE /{linkId}`(받지 않기·끊기. 학원 기록은 남음). `GET /j/{code}`는 공개, `POST /j/{code}` `school, grade, ok`(신청)는 로그인한 회원 학생만. 원장이 받아야 이어지고, 한 번에 한 학원만 연결한다(다른 학원에 연결돼 있으면 409). 연결 전 코디 대화는 학원에 보이지 않는다.
- 회원 학생의 학원 연결: `GET /api/naesintest/app/codi/home`에 `connected`(학원 이름 또는 null)와 `moved`(받은 뒤 아직 옮겨 타지 않음)가 있다. `POST /api/naesintest/app/codi/academy`는 앱 로그인을 학원 자리로 옮기고, `DELETE`는 학생이 스스로 끊는다. 연결해도 하루 10번 무료와 포인트는 그대로이고, `buildit.student-codi.free-academy-ids`(기본 1, 교습소) 학원만 재원생 한도를 쓴다.
- 선생님 초대·권한 `/teacher/staff`(원장만). API는 `/api/tutor/easy/staff?businessId=`: `GET`(목록) · `POST` `{name}`(초대 링크 `/t/{code}` 생성) · `POST /{staffId}/link`(새 링크, 앞 링크는 닫힘) · `PUT /{staffId}/rights` `{attendance, tuition}` · `DELETE /{staffId}`(끊기). 초대받은 선생님은 학생과 이야기(`/api/tutor/easy/teacher-app/**`)만 바로 쓰고, `/api/tutor/easy/day/**`의 출결·수납은 원장이 켠 것만 쓴다(아니면 403). 학생 등록·고치기·수강료 금액·학생 앱 링크·장부는 원장만. 장부 권한은 없다. `GET /t/{code}`는 공개, `POST /t/{code}`(연결)는 로그인한 회원만이며 링크 하나는 한 사람만 쓴다. 학생 계정이면 화면에 알린 뒤 선생님 계정으로 바꾼다.
- `GET /api/naesintest/app/codi/attendance` → `{checkIn:"HH:mm"|null, checkOut, classDay:true|false|null}`(오늘, 한국 시각). classDay는 원장 현황판과 같은 요일 규칙이며 요일을 모르면 null, 공휴일·대체공휴일·노동절이면 false다(주말은 그대로). 학생 앱 홈이 「지금 할 것 하나」를 고를 때 쓴다(원장 지시 2026-12-24). `POST` `{eventType:"CHECK_IN"|"CHECK_OUT"}`는 로그인한 학생 본인의 출결을 지금 시각으로 출결부에 바로 적는다(메모 「학생이 앱에서 표시」, 하루 구분마다 1건, 다시 눌러도 늘지 않음). 다니는 반이 하나면 그 반, 아니면 반 없이 적는다. 위치는 확인하지 않으며 정정은 원장이 출결부에서 한다(원장 지시 2026-12-23).
- `GET /s/{code}`는 입장 화면을 연다. 사용자 브라우저에서 같은 출처의 `POST /s/{code}`가 실행되면 유효한 링크로 입장시키고(기한 없이 여러 번, 원장 지시 2026-12-23), 앱 쿠키 발급 후 `/student`(학생 앱)로 이동한다. 시험 앱은 그 화면의 링크로 연다. 접속 코드를 재발급해도 이전 링크와 로그인은 이어지고, 코드를 폐기하면 막힌다. 저장 기한 칸은 10년으로 둔다. 잘못됐거나 폐기된 링크는 `/s/expired`로 이동하고, 그 브라우저에 학생 로그인이 살아 있으면 바로 `/naesintest/app/codi`로 보낸다. 아이폰·아이패드·카카오톡 안 화면은 이동 주소에 `#i={code}`를 붙이고, 화면이 `GET /s/{code}.webmanifest`(start_url=학생 링크)로 설치 정보를 바꿔 홈 화면 아이콘에서도 로그인되게 한다. 8글자 접속 코드 로그인만 IP별 10분에 실패 10회로 막고, 링크 입장은 횟수를 세지 않는다. 응답은 캐시·색인·리퍼러 전달을 막는다. 카카오톡 안 브라우저에서는 링크를 쓰지 않고 카카오톡 공식 주소로 크롬·사파리를 열어 거기서 입장하게 한다(카카오톡 안에서는 홈 화면 설치 불가, 2026-12-22). 안 열리면 화면의 버튼으로 그대로 입장할 수 있다.
- `POST /api/mcp/settings/student-invite`는 동일 출처의 원장·관리자 본인 설정을 변경한다. 요청 `{enabled: boolean}`, 응답 `{studentInvite: boolean}`. 카톡 공유는 기존 `app.kakao.share.javascript-key`와 사이트 설정을 사용한다.

## 홈페이지 공개 경로와 역할 (2026-12-02)

목록에 없는 화면을 비로그인 상태에서 열면 공통 로그인 안내가 원래 내부 주소를 보존한다. 미등록 API는 비로그인 요청에 401을 돌려준다.

| 접근 | 화면 및 계약 |
|---|---|
| 공개 | `/`, `/codi/consult`, `/study/**`, `/admissions/articles/**`, `/academies/**`, `/academy-posts`, 학생 풀이 입구(`/naesintest`, 학교별 목록, 학생 앱 코드 입장, `/learn`, `/testprep`, `/csat/2027-english`), 약관·가입·로그인 |
| 로그인과 학생 풀이 권한 | 브라우저 풀이·복습 화면은 STUDENT·TUTOR·ADMIN, 학생 앱 데이터는 STUDENT_APP 코드 로그인 |
| 원장·관리자 | `/dashboard/**`, `/codi`, `/ledger`, `/admissions/workspace`, `/builder`, 학원 관리와 소유자 미리보기, `/designcraft/**`, `/problem-generator/**`, `/grammar-items`의 기존 세부 인가 |
| 관리자 | `/admin/**`(로그인 폼 예외), `/wiki`, `/chart/**`, `/community/**`, `/lessons`, 이전 대시보드와 프로그램 화면. `/admissions/guide`와 `POST /api/admissions/chat`도 ADMIN 전용. 익명·STUDENT·TUTOR의 가이드 요청은 `/codi/consult`로 이동 |
| 별도 인증 | MCP OAuth·티켓, 학부모 `/pay/{token}/**`, NewStart·Wemade·CHOONGGI 및 Studio의 기존 인가 |

**주간지 QR 화면** `GET /study/w/{code}` (공개, SSR, 2026-12-25) — `{시즌}-{호}`는 그 호의 목록, `{시즌}-{호}-{과목}{요일}[-{문항}]`(예: `1-1-ma1`, `1-1-ma1-3`)은 문항마다 인강과 해설. 없는 호·쪽은 404. 인쇄된 주소라 바꾸지 않는다. PDF는 `GET /wiki/weekly/{시즌}-{호}/{question|answer}.pdf`(로그인 회원, 비로그인은 로그인 화면을 거쳐 돌아온다). 자료 형식은 [codi/WEEKLY_QR.md](codi/WEEKLY_QR.md).

- 학원 홈페이지의 시험 분석 목록·상세·본문은 게시된 자료만 익명에게 제공한다. 편집·공개 설정은 관리자 API를 쓴다. `/eduholic-midterm-2026.html`, `/manual/**`는 공개이며 수능 해설 PDF의 비로그인 요청은 네이버 로그인으로 보낸다.
- `/exam`은 홈 문의 영역으로 이동한다. `/exam-analysis`·`/exam-security` 소개는 공개한다. `/exam-service`와 guardian·privacy·terms에는 기존 로그인·접수 규칙을 적용한다.
- `GET /easy/records?businessId=&studentId=&grading=`은 원장에게 연결된 사업체의 학생부를 연다. `GET /api/tutor/easy/records/students/{studentId}`, `GET /api/tutor/easy/records/photos/{photoId}`, `POST /api/tutor/easy/records/gradings/{gradingId}/photos`는 사업체와 학생 연결을 모두 확인한다. 사진 업로드 외 편집은 기존 관리자 API에서 한다.
- 안내문 초안 링크(`/dashboard/parent-notices?draft=`)는 작성 계정, 배정 링크는 배정 사업체, 홈페이지 작업본 링크는 현재 학원의 소유권을 확인한다.
- ADMIN은 `/admin/home-access`와 `GET /api/admin/home-access/redirects`에서 최근 7일(KST)의 익명 로그인 안내 건수를 본다. 서버 메모리에 등록 경로 패턴과 건수만 유지한다. 동적 세그먼트는 MVC 패턴으로 바꿔 집계하고 미등록 경로는 하나로 합산한다. 쿼리·쿠키·토큰은 집계하지 않는다. 애플리케이션 재시작 시 집계가 초기화된다.

## 합산 등원 기록 분리

- 관리자 학생 원장의 퇴원 합산 항목에서 두 재원생을 선택한다. `POST /api/admin/easy/attendance/students/{studentId}/split-check-ins?businessId=...` 는 `firstId`, `secondId`를 받는다. 각 날짜의 기존 등원·지각을 보존하고 누락된 등원을 원래 시각과 메모로 추가한 뒤 합산 원본을 정정 이력으로 보관한다. 결석 충돌이나 여러 합산 등원이 있는 날은 전체 변경을 취소한다. 응답은 날짜 목록과 학생별 추가 건수다.

## 학교·학원 공개 학습관과 Google 가입 (2026-11-24 검토본)

- 공개 GET `/study/high/ebs`(고3 EBS 자료·고등 커리큘럼), `/study/middle/math`(중등 수학 단원 지도와 무료 강의), `/study/middle/toefl`(중학생 토플), `/study/high/sat-ap`(고등학교 단원과 SAT·AP)는 홈 첫 화면 「별빛포구」에서 들어가는 쪽이다. 글은 `public/study/room.html` 한 파일에 있고 주소마다 칸 하나만 그린다(`StudyRoomController`). 예전 홈 주소(`/#high`, `/#lecture`, `/#middle-ibt`, `/#high-sat-ap`, `/#weekly`, `/#grade1` 등)는 `js/f2r_home_harbor.js`가 옮겨 간 쪽으로 보낸다.
- 공개 GET `/study/high`는 고3 영어 해설지·워크북·변형문제 견본 한 화면이다(`#guide`, `#workbook`, `#questions`). 지문은 직접 쓴 글만 싣고, 값은 `/study/high/ebs`와 홈 `#price` 칸과 같게 적는다.
- 회원 GET `/wiki/high-english/13-4`는 2027학년도 수능특강 영어 13강 4번 지문의 내신 영상을 보는 화면이다. 영상은 `…/video.mp4`(Range 지원), 요약본 1쪽은 `…/summary.pdf`. 지문 전체가 나오므로 저장소에 넣지 않고 서버 폴더(`app.study-clips.dir`, 기본 `~/study-clips`)에 둔다. 앞서 알린 `/study/high/english/video`·`…/summary.pdf`는 이 화면으로 보낸다.
- 회원 GET `/wiki/high-summary/{name}`은 수능특강 국어·수학 내신 영상을 보는 화면이고, 영상은 `…/{name}/video.mp4`(Range 지원), 요약본 1쪽은 `…/{name}.pdf`다. `name`은 `high-korean-wonga`(문학 「원가」·「진중음」) 또는 `high-math-arithmetic`(수학Ⅰ 등차수열), 그 밖에는 404. 파일은 영어 견본과 같은 서버 폴더에 둔다.
- `POST /mcp/csat-bank/clips/{이름}.mp4|.pdf`(`X-Csat-Bank-Ticket`, ADMIN): 회원만 보는 영상·요약본 하나를 위 폴더에 넣는다. 본문은 파일 원본(20 MiB까지), 이름은 영문 소문자·숫자·`-`. 같은 이름은 새 파일로 바뀌고, 내용이 mp4·pdf가 아니면 400.
- 공개 GET `/study/high/korean`은 고3 국어 변형문제·해설지 견본 한 화면이다(`#lit`, `#read`). 독서 지문은 직접 쓴 글, 문학은 고전만 싣는다. 값은 정해지기 전까지 적지 않는다.
- 학습 자료 PDF(`/study/high/**`, `/wiki/high-*/**`, `/wiki/weekly/**`, `/points/products/**`의 `.pdf`)는 브라우저로 누르면(`Accept: text/html`) 내려받지 않고 보기 화면이 나온다. 보기 화면은 같은 주소를 다시 불러 쪽을 그리고, `?save=1`이면 파일을 내려받는다. 로그인·구매 확인은 원래 주소와 같다.
- 공개 GET `/study/high/math`는 고3 수학 대단원 마무리(무료) 단원 목록이다. PDF는 단원마다 `question`(문제지)·`answer`(해설지)·`again`(비슷한 문제) 셋이다. 첫 단원은 공개 GET `/study/high/math/explog/{kind}.pdf`, 나머지는 로그인 회원 GET `/wiki/high-math/{unit}/{kind}.pdf`(비로그인은 로그인 화면을 거쳐 돌아온다). 없는 단원·종류는 404. 파일은 `resources/highmath/`에 둔다. 전략 영상이 있는 단원(지수·로그, 삼각함수, 수열, 극한과 연속 1)은 보는 화면 `…/{unit}/video`와 영상 `…/{unit}/video.mp4`(Range 지원)를 같은 공개·회원 규칙으로 연다. 영상이 없는 단원은 404.
- 공개 GET `/study/high/grade1`은 예비 고1 학교별 자료 화면이다(출제 경향 `#trend`, 고1 첫 시험·별책 부록 `#books`, 시험 유형 영상 `#videos`). PDF는 `…/{code}.pdf`(`trend`, `first-exam`, `supplement-1`~`supplement-8`), 영상은 보는 화면 `…/{code}/video`와 `…/{code}/video.mp4`(`apgujeong-english`, `hyundai-math`, `hyundai-korean`). 파일은 저장소에 넣지 않고 서버 폴더에 `grade1-{code}.pdf|.mp4`로 올린다(`POST /mcp/csat-bank/clips/`). 올라온 자료만 목록에 나오고, 없으면 404.
- 공개 GET `/study/high/zero`는 「처음부터 수학」 화면이다(시작 확인 20문항 `#start`, 1단계 1~10회 `#lessons`, 커리큘럼 60회 `#plan`). 종이용은 공개 GET `/study/high/zero/start.pdf`. 1회는 공개 GET `/study/high/zero/1`(보는 화면)·`/1/video.mp4`·`/1/sheet.pdf`, 2~10회는 로그인 회원 GET `/wiki/high-zero/{no}`·`/{no}/video.mp4`·`/{no}/sheet.pdf`. 없는 회는 404. 파일은 `resources/highzero/`에 둔다.
- 공개 GET `/study/`는 질문 50편, `/study/archive/`는 기존 자료 300개를 제공한다. `/study/{slug}/`와 날짜별 자료는 로그인 없이 열린다.
- `google-accounts`에서 로그인 버튼은 POST `/auth/google/quick`으로 만 14세 이상 신규 가입 및 정보 이용 확인을 전달하고 즉시 Google 인증을 시작한다. 인증된 Google 식별자로 로그인하거나 일반 회원을 생성하고 홈페이지로 돌아온다. 같은 이메일의 기존 회원은 기존 방식으로 로그인한 뒤 GET `/auth/google/login`으로 연결을 시작하고 POST `/auth/google/complete`로 확인한다. GET `/auth/google`은 직접 방문·재시도 안내다. 강사·학생 전용 가입은 GET `/auth/google/options`, POST `/auth/google/choose`, Google 인증, GET/POST `/auth/google/complete` 순서다. 원장은 GET/POST `/academy/enrolled-approvals`에서 재원 여부·법정대리인 동의 확인 후 학생별 코드 발급·미사용 코드 취소를 한다. GET/POST `/auth/google/enrolled`로만 예외 코드를 사용한다. 기존 아이디·네이버 로그인은 유지한다. 네이버로 처음 로그인한 사람도 일반 회원으로 가입된다. 네이버 로그인이 실패하면(401·500) JSON이 아니라 「네이버로 다시 로그인」 단추가 있는 HTML 화면을 준다.

## 개인워크아웃 카페 글쓰기 (2026-11-12)

- `GET /admin/newstart/cafe`: ADMIN 전용 네이버 연결·7개 게시판 번호·등록 이력 화면. `/admin/newstart`에서 진입한다.
- `POST /admin/newstart/cafe/boards`: 고정 boardKey 7개와 양의 정수 menuId 저장. 중복 번호·임의 키 거부.
- `POST /admin/newstart/cafe/connect`: ADMIN·동일 Origin, 10분 단일 사용 state 발급 후 네이버 공식 OAuth로 303.
- `GET /admin/newstart/cafe/callback`: 로그인한 동일 ADMIN/state를 확인하고 별도 앱의 암호화 토큰 저장. 인증 code·토큰은 응답/로그로 내보내지 않는다. 완료 후 연결 화면으로 이동.
- `POST /admin/newstart/cafe/disconnect`: ADMIN·동일 Origin, 로컬 토큰/state 제거. 과거 글·이력 보존, 네이버 자체 앱 권한 철회는 별도.
- 기존 `/mcp`에 별도 `cafe:write` + ADMIN 도구 3개: `cafe_status`, `cafe_publication_history`(읽기), `publish_cafe_article`(외부 쓰기). 기존 grant 자동 확장 없음.
- `publish_cafe_article`의 선택 파일 인자 `image1`~`image5`: 호스트 파일 객체 `{download_url,file_id,mime_type,file_name?}`. PNG/JPEG 각 4 MiB·총 12 MiB·5장, 최대 한 변 12,000px·1,600만 화소. 허용 파일 호스트/공인 IP 검사 후 이미지 실제 해독·MIME 검증. 공식 multipart `image` 파트로 인자 번호순 첨부, 멤버공개·검색 비허용 유지. 본문 `<img src>`는 받지 않는다. 첨부 내용·순서까지 중복 해시에 포함하고 텍스트만 있는 기존 해시는 유지한다. 이미지 바이트·원본 파일명·파일 URL은 저장하지 않는다. 기존 글 수정·삭제·본문 중간 삽입 위치 보장은 제공하지 않는다.
- 게시 도구 입력: boardKey,title,content,idempotencyKey. 카페 31312978·설정 게시판만 가능, 제목 150자/본문 8000자. 일반 텍스트/기본 HTML, 멤버공개·검색 비허용. 이미지·수정·삭제 미지원.
- 중복 결과 `{id,state,articleUrl,duplicate}`. PENDING/UNKNOWN은 실제 카페 확인이 필요하며 재전송하지 않는다. 내용 변경의 같은 키는 409. 사용자별 180회/서울 날짜와 MCP grant별 분당 12회 제한.
- 신규 DB V1109·Entity·DOMAIN 동기화. 기본 NEWSTART_CAFE_ENABLED=false. [운영 연결·범위](newstart/CAFE_MCP.md).

## 응답 시각 기준 — 위키·관리자 통계는 한국 시간 (2026-11-09)

- 저장값은 바꾸지 않는다. 서버(운영 EC2, UTC)가 기록한 `createdAt`·`updatedAt`을 응답에서 `KstTime.toKst`로 한국 시간 벽시계로 바꿔 내보낸다.
- 대상 응답: `WikiAnalysisMaterialResponse`, `WikiExamOriginalResponse`, `WikiExamRoundResponse`, `WikiLearningMaterialResponse`, `WikiLiveMessageResponse`, `QuestionThreadPostResponse`, `QuestionAiSummaryResponse`, `CommunityPostListResponse`, `CommunityPostDetailResponse`, `AnswerResponse`, `GET /api/wiki/home-feed`(`updatedAt`·NEW 판단), 관리자 대시보드 Wiki 운영 현황(최근 가입 시각·오늘 가입 수).
- 관리자 통계의 상담신청 접수 수(오늘·7일·30일)는 한국 날짜 0시를 서버 시각으로 바꿔 센다(`KstTime.fromKst`).
- 방문·다운로드·이벤트 기록(`visitedAt`·`downloadedAt`·`occurredAt`)은 처음부터 한국 시간으로 기록하므로 바꾸지 않는다.
- **2026-11-10 전 화면 확대**: 서버 시계로 기록되는 응답 시각을 같은 방식(`KstTime.toKst`)으로 한국 시간으로 내보낸다. 대상: 대화·Easy(수집·에이전트)·시험 분석·문법 모음·HWPX·학습자료·수업 신청·수업 커뮤니티·LMS(콘텐츠 게시·수강 부여 시각)·지피지기(질문 수집·명령·초안·검색 기록·상태 기록·답변)·공식 업데이트(발견·검토 시각)·지피지기 지식(생성·수정·상태 이력, RAG 내보내기 manifest 포함)·상담·DM·접속자(`lastSeenAt`, UTC 기록 → 한국 시간)·학원 영상·학원 블로그(게시·수정·좋아요 마감)·관리자 회원/학생/베타 댓글·원장님 차트(발견·승인·최근 조사·주간 게시 시각)·문제 생성기·출판·출처 검수·오답 노트·위키 홈(최근 질문·최근 가입)·충기 블로그 게시일·위메이드 중국 상세(수집일·링크 확인일).
- 바꾸지 않는 값: 사용자가 입력한 시각(수강 만료 `expiresAt`, SNS 예약 `scheduledAt` 등), 외부 자료의 시각(카페 작성 시각, 공식 발표일, 카드 이벤트 시각, 공시·기사 날짜), 처음부터 한국 시간으로 기록하는 값(SNS 전체, 방문·다운로드 통계), 화면에 쓰지 않는 값(학원 영상 업로드 세션의 `serverNow`·`deadlineAt`).
- **2026-12-13 TestPrep 응시·재원생 앱 확대**(재원생 실증 리허설 「22:11 제출이 13:11로 보임」): 엔드포인트·필드 모양은 그대로이고 값만 한국 시간이다. TestPrep 응시(`/api/testprep/attempts/**`, `/api/naesintest/app/attempts/**`)의 `startedAt`·`submittedAt`·`deadlineAt`·`lastWrongAt`(`yyyy-MM-dd HH:mm:ss`)은 회원 연습·재원생 앱 개인 배정 응시(서버 시계 기록)를 `KstTime.toKst`로 바꾸고, 반·학생 묶음 배정 응시(`assignmentId` 있음, 처음부터 한국 시간 기록)는 그대로 둔다(두 번 더하지 않음). 재원생 앱 `GET /api/naesintest/app/me`의 `exams[].lastSubmittedAt`·`results[].submittedAt`, 원장 `새 응시 기록`·`/easy/student-app`(응시·점검·배정·접속 코드·볼 사람 시각), 예비고1 `GET /api/naesintest/pre-high/records`의 `submittedAt`도 한국 시간이다. 재원생 앱 제출이 남기는 학생부 채점 날짜도 한국 날짜다.

## 내신 문제 제작소 (2026-10-26)

## 2027 수능 영어 모션 해설 (2026-11-19)

- `GET /csat/2027-english` (공개, SSR) → 45문항 모션 해설 화면. 문항마다 문제 → 노란 근거 → 정답(3D 카드) → 해설·선택지별 이유·핵심 단어·문장별 해석 순서. `#q33`으로 바로 연다. 로그인 뒤 `?download=1`로 돌아오면 PDF를 한 번 내려받는다.
- `GET /csat/2027-english/pdf` → **로그인 사용자만** 필기본 PDF(`classpath:private/csat/2027-english-odd-f2r.pdf`, 정적 경로 아님)를 `attachment`(한글 파일명, `Cache-Control: private, no-store`)로 준다. 로그인 안 했으면 `302 /auth/naver/start?returnUrl=/csat/2027-english?download=1`. 파일이 없으면 404. 재원생 앱 코드 로그인(쿠키 `F2R_STUDENT_APP`, 사용 중인 코드만 — `StudentAppTokenFilter`)도 로그인으로 인정한다: 다른 로그인이 없을 때 이 주소에 한해 `STUDENT_APP` 학생으로 인증돼 PDF를 받는다(학생 코디 「수능 해설·자료」, 2026-12-13). 익명은 그대로 로그인으로 보낸다.
- 자료: 정적 `GET /img/csat/2027-en/data.json`(+ 문항 그림 webp). `scripts/csat/build_csat_2027_english.py <필기본.pdf>`가 만든다 — 문제 그림의 노란 형광을 지우고 비율 좌표(`highlights[{x,y,w,h}]`)로 따로 저장, 해설 칸을 소제목·선택지 이유로 나눔, 1쪽 빠른 정답과 문항 쪽 「가답안 N번」이 하나라도 다르면 멈춤. 띄어쓰기 검토본은 `scripts/csat/spacing_fixes_2027_english.json`(공백만 다른 경우에만 적용).
- 홈(`/`) 오른쪽 홍보 영상 아래 카드(`#csatHome`)가 독해 문항을 자동 재생한다(화면에 보일 때만 자료를 읽음, 멈춤 버튼, 움직임 줄이기 설정이면 결과만 표시).

## 홈페이지 승인 트레일러 (2026-10-29)

- `GET /api/landing/videos/home-agent-trailer/stream`: 사용자가 홈페이지 공개 대상으로 지정한 `ai-agent-part1`의 파일 `8c2ef989-b739-4bf4-bcd7-b9582851e8e1` **하나**만 읽는다. 임의 파일/프로젝트 선택 인수는 받지 않으며 query가 있으면400. 기존 공개 landing-video GET 권한 범위를 재사용하고 `/api/studio/**`의 인증·프로젝트 권한은 유지한다.
  - 2026-10-29 홈페이지 개편부터 홈 트레일러는 사용자가 최종본으로 지정한 번들 파일 `/video/landing/ai-agent-trailer-v16i-20261029.mp4`(`app.home.agent-trailer-path`, 빈 값이면 이 Studio 별칭으로 되돌아감)를 재생한다. 이 엔드포인트와 승인 검사는 그대로 유지한다.
- Studio `approved_id`가 현재 해당 파일의 VIDEO 리비전을 가리키는지 매 요청 확인한다. 다른 프로젝트·다른 파일·미승인·승인 해제·MP4 외 형식·잘못된 메타데이터·DB 확인 실패는404(홈페이지에서는 준비 중). 원본·승인 포인터·감사 기록·DB를 수정하지 않는다.
- 정상200 `video/mp4`, 단일 Range206(접미 범위 포함), 잘못되거나 다중 Range416, 동시 재생3건 초과429, 저장소 조회 실패503. 원본은64KiB 버퍼로 스트리밍하며 파일/연결을 닫는다. 저장소 키·파일명·예외 상세는 응답에 노출하지 않는다. `no-store`, `nosniff`로 승인 해제 후 캐시 재사용과 타입 오인을 방지한다. 승인 해제 전에 이미 시작한 스트림은 강제 회수하지 않는다.
- 공개 홍보 영상과 달리 트레일러는 사용자 클릭으로 재생한다. 영상 오류 시 기존 공개 배너를 유지한다. 실제 운영 파일 MIME·크기·해시·승인 상태·CDN 성능은 운영 읽기 검증 전까지 미검증이다.

## 홈 복습 게임 (2026-10-29)

- `GET /games/g1-oct-review/v1/` (`/games/g1-oct-review/v1`은 301로 끝 슬래시 주소): 고1 10월 영어 복습 게임(Unity WebGL) 시작 페이지. `Content-Security-Policy`로 같은 출처 파일만 쓰게 하고 `Cache-Control: no-cache`. 인증 불필요(공개).
- `GET /games/g1-oct-review/v1/game.js`: 위 페이지의 시작 스크립트.
- `GET /games/g1-oct-review/v1/Build/{file}`: `WebGLBuild.loader.js`·`WebGLBuild.framework.js`·`WebGLBuild.data`·`WebGLBuild.wasm` 4개만 응답한다(그 밖은 404). brotli로 미리 압축한 파일을 `Content-Encoding: br`, 버전 경로라 `Cache-Control: max-age=31536000, public, immutable`로 준다. `Accept-Encoding`에 br이 없으면 406.


- 내부 화면 `/naesin-production-studio`: 중등부·고등부 구분. 양쪽 모두 같은 제작·등록·검수 기능을 사용하며 `division=MIDDLE|HIGH`로 구분한다(기본 MIDDLE). ADMIN·실제 운영 계정(modu)만 접근. 대시보드 권한 링크 재사용. 홈(`/`) PC 상단 메뉴·모바일 메뉴의 `내신 제작소`에서 중등부(`?division=MIDDLE`)·고등부(`?division=HIGH`)를 고른다(링크는 숨기지 않고 권한은 서버가 확인, 비로그인은 로그인 안내 후 원래 주소로 복귀).
- `/api/naesin-production/projects` GET/POST: 목록/개설. POST `{title,school,grade,examRange,division,importKey?}`, grade=중1/중2/중3/중등공통 또는 고1/고2/고3/고등공통. 학교급·학년 불일치400, 다른 학교급 프로젝트 선택409. importKey는 학교급별 멱등 개설 키이며 다른 메타데이터로 재사용하면409. ADMIN 전용 개설. 나머지 내부 API는 `?projectId=naesin-<uuid>` 필수, 타 서비스 프로젝트 선택 거부.
- `GET /state?q=&offset=0`: 프로젝트·200개 리비전/파일·200개 최근 이벤트, nextOffset. `POST /project-state {action:TITLE|ARCHIVE|REOPEN,title}`: 기존 Studio 보관·재개 재사용, 영구 삭제 없음.
- `POST /files` multipart `{file,source,rights}`: 기존 문서 검증 허용 문서·이미지·ZIP 및 텍스트/JSON/CSV/TSV, 최대384MiB(텍스트20MiB, 기존 Studio 경로 미디어100MiB). 큰 파일은 `POST /raw-files` application/octet-stream + query filename/source/rights로 스트리밍 등록하며 다운로드도 스트리밍한다. 권한은 항상 PENDING_REVIEW로 시작한다. SHA 중복 바이트 재사용, 동일 출처·권한 재시도는 기존 원본 리비전 반환, 출처 변경은 별도 연결. `GET /files/{id}`: 동일 프로젝트 파일 메타만(storage_key 제외), 검색 결과에서 수정할 때 원재료 선택 복원. `GET /files/{id}/download`: 내부 원본 attachment.
- `POST /files/{id}/extract?retry=false`: 설정 `app.naesin.kordoc-cli`가 있으면 Kordoc CLI(검증 버전4.24.6), 없으면 HWP5 레코드 추출. 다른 문서는 기존 ExamInsight 추출기 재사용. 본문 추출은20MiB 이하만 허용하며 큰 원본은 그대로 보관한다. 유효한 성공 결과 재사용, 실패는 FAILED 리비전 보존·명시적 retry로 재시험. 이미지 OCR·모델 호출 없음. 본문 추출은 문항 분할·정답/서식 검수 완료를 뜻하지 않음.
- `POST /work`: `{itemKey,parentId,label,category:WORK|RESULT|HANDOFF,title,ai:Claude|ChatGPT Work|HUMAN,goal,prompt,model,tools,result,errors,nextWork,status,fileId,sourceFileIds,referenceRevisionIds}`. 기존 Studio 부모 리비전/라벨 충돌409, 원재료와 참조는 동일 프로젝트에 존재해야 함. SOURCE 리비전 변경 불가. `GET /revisions/{id}`: 본문/부모/변경 비교용 이력/검수.
- `POST /revisions/{id}/checks {dimension:QUESTION|EXPLANATION|FORMAT|RIGHTS,passed,note}`: 승인권자 검수 근거 append. `POST /revisions/{id}/review {action:APPROVE|REJECT|REQUEST_CHANGES,note}`: 기존 승인 포인터 재사용. APPROVE는 파일이 연결된 RESULT+READY/REVIEW+4개 검수 PASS 필요. 검수는 리비전에 귀속하고 다음 버전에 자동 상속하지 않음.
- `POST /revisions/{id}/publish {expectedApprovedId}`: ADMIN 전용, 최신 승인 포인터·4개 검수 재확인 후 고정 리비전 게시 이벤트 append. 동일 리비전 게시 재시도는 멱등. 중간 결과 자동 게시 없음. 새 버전/승인 포인터 이동으로 기존 Wiki 게시 파일을 변경하지 않음.
- `/naesin-wiki/published`, `GET /api/naesin-wiki/publications?division=MIDDLE|HIGH&offset=0`, `GET /api/naesin-wiki/publications/{publicationId}/download`: STUDENT/TUTOR/ADMIN에게 게시 승인된 완성본 메타·고정 파일만 제공. 내부 작업·프롬프트·원재료는 이 API에 노출하지 않음. 내신Wiki 기존 화면에 완성본 목록 링크 추가, 기존 자료·동작 보존.
- 모든 경로 no-store/noindex. 내부 쓰기는 기존 public-base와 일치하는 Origin 필수. 기존 AI AGENT Studio 코드/API/파일·승인본 변경 없음. 기존 MCP의 프로젝트 선택/조회는 공유 엔진을 따르며 HWP 직접 업로드는 새 REST/화면 경로 사용. 실제 구독 앱의 자동 실행·배포·대량 적재 없음.

## Wiki 접근 정책 (2026-12-02)

- 관리자 전용: `GET /wiki`, `GET /api/wiki/home-feed`, `GET /api/wiki/popular-downloads`, `POST /api/wiki/visits`.
- 회원 전용: `/wiki/**` 자료 화면, `/api/wiki/**`의 자료·문항·Thread·미리보기·파일, `GET /problem-generator/wiki/api/questions`. Wiki 제작기 작업은 TUTOR·ADMIN, MCP 경로는 기존 Bearer 인증을 적용한다.
- Wiki가 공유하는 open-community 경로도 `scope=wiki` 목록과 Wiki 게시글 상세를 회원 전용으로 검사한다. 공유 이미지/첨부 원본 endpoint는 Wiki 파일 우회를 막기 위해 로그인 회원 전용이다.
- 비회원 HTML 직접 접근은 `/?login=required&returnUrl=...`로 이동하고, JSON/API는 401을 반환한다. 로그인 성공 후 안전한 내부 Wiki URL로 복귀한다.
- ADMIN/TUTOR의 기존 역할 권한과 데이터 모델은 변경하지 않는다.

## NewStart Official Updates V1 (2026-09)

### ✅ 카페 회원용 코디·지피지기 연결 (2026-12-22 원장 지시)
- 대상: 감사회원(`THANKS_MEMBER`, 전자책 구매 회원)인 일반 회원. 권한을 회수하면 다음 요청부터 닫힌다. 전체 끄기: `buildit.codi-app.members-enabled=false`.
- `GET /codi`: 회원은 개인 비서 대화만 본다(연결 안내는 `/codi/in`). 학원 업무·비서방·금고·코디 손 메뉴는 열리지 않는다.
- 회원 등급과 하루 무료 횟수(원장 확정 2026-12-26): 감사회원 20번(`buildit.codi-app.member-daily-limit`), 일반회원 5번(`general-daily-limit`), 한국 시간 0시에 새로 시작. 코디가 답하거나 만들어 준 것(글·말 대화, `POST /api/newstart/debt-image/analyze` 채무 사진, `POST /api/newstart/fss/compose` 민원 글)을 합쳐 센다. 되지 않은 일은 세지 않는다. 넘으면 한 번에 10포인트(사진 50포인트)를 쓰고, 모자라면 429와 안내. 일반회원은 `general-from`(한국 날짜)부터 로그인만으로 들어오며, 다른 AI 비서 연결·금감원 민원 도우미·코디 손은 감사회원만. `GET /codi/in?thanks=true`는 감사회원 확인(카페 닉네임) 화면.
- `GET /codi/in`(공개, 2026-12-23): 회원에게 주는 링크 하나. 로그인 전이면 홈 화면 설치 안내(`codi_member_start`, `/manifest-member.json`), 설치한 앱으로 열면(`?app=1`) `/auth/naver/start?returnUrl=/codi/in`, 감사회원이면 회원 첫 화면(`codi_member_home`, 2026-12-25 다섯 칸: AI 비서 연결·설치 / 지피지기에게 묻기 / 회원들과 대화(`/newstart/chat`과 같은 방) / 나의 채무조정 정리(`/api/newstart/debt-status`·`debt-image/analyze`) / 추심·금감원 대응(추심 전화 멘트는 신청 전·심사 중·일부 입금 요구 세 상황이고 이 기기에만 저장, 문자 앱을 글이 채워진 채 염). 나머지는 「더보기」), 원장이면 302 `/codi`, 아직 확인하지 않은 회원이면 카페 닉네임 한 칸(`codi_member_enter`, `/api/newstart/thanks-verification` 사용) → 확인되면 회원 첫 화면. 2027-01-02부터 첫 화면에 「대출·지원사업」(`#support`)과 「세금 날짜」(`#tax`)가 있다. 내용은 `SmallBizSupport2027`과 `easy/tax-rules/tax-calendar.json`의 `shop`이고 AI를 부르지 않는다. 고른 과세 유형은 그 휴대폰에만 남고, 「내가 받을 수 있는지 물어보기」만 지피지기 질문 1번을 쓴다. 「급여·월세 계산」(`#calc`, 2027-01-02)은 `codi_member_pay.js`가 화면에서만 계산한다: 서버·AI를 부르지 않고 적은 내용을 보내지 않는다. 최저임금·보험 요율은 그 파일의 `YEAR`, 소득세는 `vendor/finance-ai-skills`의 간이세액표(2026-03-01)이며 바뀌면 둘을 함께 고친다.
- `POST /api/dashboard/codi-agent/member-feedback {text(1~1000자), requestId(UUID)}`(감사회원, 같은 출처만) → `{sent:true}`. 운영 비서방(`buildit.codi-app.feedback-room-id`, 기본 1)에 「카페 회원 의견 · 코디 전달」로 이름 없이 올린다. 전화·이메일·계좌 형태는 가린다.
- `POST /api/dashboard/codi-agent/member-step {kind}`(회원, 같은 출처만): `SMS_OPEN`·`FSS_START`·`FUND_START`·`RATE_VIEW`(감면율 예측 봄) 한 걸음을 남긴다(204). 글 내용은 받지 않는다.
- 감면율 결과(회원, V1306): `GET /api/dashboard/codi-agent/rate-results` → 확정안 `{count, min, max}`(3건보다 적으면 `{count:0}`). `PUT .../{key(UUID)}` `{kind(FINAL|TEMP), rate(0~100), appliedMonth(YYYY-MM, 없어도 됨), debt, income, family, weak, region(seoul|metro|city|etc), asset, age(20|30|40|50|60|70, 없어도 됨, V1308)}`(금액은 만원) 저장·덮어쓰기 204. `DELETE .../{key}` 204. PUT·DELETE는 같은 출처만. key는 회원 휴대폰이 만들어 갖고 있고 회원 번호와 잇지 않는다. income은 한 달 값이다(화면은 1년 소득금액을 받아 12로 나눠 보낸다). 예측 계산은 화면(`codi_rate.js` + 공용 `case_predict.js`)이 한다.
- `GET /api/admin/newstart/member-numbers?from&to`(ADMIN, 한국 날짜, 비우면 최근 7일, 최대 92일): 회원 앱 실증 숫자 `{all, days, agreedMembers, agreed, note}`. 방문·질문·막힌 답·회원 대화·민원과 신청의 시작·제출·접수, 다음 날 다시 온 비율, 신청 한 건에 든 말 횟수와 분. 지원서에는 「지원사업 신청 자료」에 동의한 회원이 동의한 뒤 쓴 `agreed`만 쓴다. 매체 도구 `read_newstart`로도 읽는다.
- `GET /api/admin/easy/pilot-record?from&to`(ADMIN, 한국 날짜, 비우면 처음부터): 하루가 끝난 뒤 굳혀 둔 실증 기록 `{days:[{date, app, numbers, savedAt}], note}`. `app`은 `MEMBER`(소상공인 앱) / `STUDENT:{사업체}`(재원생 앱). 원본이 지워져도 줄지 않는다. 매체 도구 `read_easy`로도 읽는다.
- 사용 기록 이용 동의: 회원이 `GET /codi?consent=true`로 열 때만 묻는다(2026-12-23부터 첫 화면에서 먼저 묻지 않음). 코디 고치기·지원사업 신청 자료·코디 AI 학습 세 가지는 모두 선택이고 미리 체크하지 않으며, 답하지 않으면 동의하지 않은 것으로 둔다.
- `POST /api/dashboard/codi-agent/member-consent`(폼 `version`(안내문 판)·`improve`·`report`·`train`, 보내지 않은 값은 false, 예전 판이면 저장하지 않음, 같은 출처만): 본인 답을 한 줄 저장하고 303 `/codi`. `GET .../member-consent/summary`(ADMIN): 회원별 최신 답 기준 `{answered, improve, report, train}` 수.
- `/mcp` 연결: 회원의 동의 화면은 「지피지기 연결하기」 단추 하나(`newstart:read`, `offline_access`). 도구는 `newstart_case_search`·`newstart_case_read`만 보인다.
- [제한] 회원 계정(`STUDENT`: 일반 회원·감사회원·재원생)은 `/mcp`로 연결해도 지피지기 화면만 보이고 `newstart:read`·`phone:member`·`offline_access`만 받는다(원장 승인 2026-12-23). 이미 넓게 허용한 연결도 이 범위로 줄고, 그 밖의 도구는 403 `tool_not_granted`. `inbox:write`도 회원 계정은 받지 않는다. 제작소 운영 계정은 등급이 `STUDENT`여도 제외한다. 감사회원이 아니면 회원 확인 안내만 나온다. 원장(`TUTOR`)·관리자는 그대로.
- 회원에게는 1:1 비대면 상담 사례(「새출발 비대면 상담 사례」)와 운영자 점검 메모(`CONFLICT_REVIEW`)를 찾기·읽기 모두에서 뺀다. 상담 답변 도구는 ADMIN 전용 그대로.
- 지피지기 먼저 보기: 회원의 `/codi` 대화는 채무조정 질문이면 서버가 먼저 지피지기를 찾아 맥락에 넣는다. 답에는 필요한 답만 보이고 근거 목록은 붙이지 않으며(회원이 물으면 제목·날짜를 알려 준다), 맞는 자료가 없거나 열지 못했을 때만 답 아래에 알린다. 외부 비서 연결은 서버 안내·도구 설명·찾기 결과(`answerRule`)로 먼저 찾고 근거를 적게 한다.

### ✅ GET /api/newstart/updates

- 목적: NewStart 홈과 전체 업데이트 화면에 공식 업데이트를 제공한다.
- 인증/권한: 공개. 서버가 `reviewStatus=PUBLISHED`만 조회한다.
- Query: `sourceType` 선택값 `NEWSTART_FUND|FSC|CCRS|FSS|PUBLIC_AGENCY|HOPE_RETURN_PACKAGE|CREDIT4U|COURT`.
- Response: `[{ updateId, sourceType, sourceName, title, summary, originalUrl, publishedAt, effectiveFrom, effectiveTo, category, reviewStatus, featured }]`.
- 정렬: `featured DESC`, `publishedAt DESC`, `updateId DESC`.
- 원문: `originalUrl`은 검토된 공식 URL이며 클라이언트가 URL을 생성하지 않는다.
- 화면: `/newstart` 최신 3건, `/newstart/updates` 전체 목록.

### ✅ ADMIN /api/admin/newstart/updates

- 인증/권한: `ROLE_ADMIN`.
- `POST /api/admin/newstart/updates`: 후보를 항상 `REVIEW`로 등록한다. 수동 등록 경로이며 자동 게시 대상이 아니다.
- `GET /api/admin/newstart/updates?sourceType=&status=`: 검토 목록.
- `POST /api/admin/newstart/updates/{id}/publish`: REVIEW 자료 게시. 공식 원문 URL이 없으면 400.
- `POST /api/admin/newstart/updates/{id}/reject`: REVIEW 자료 거절.
- `POST /api/admin/newstart/updates/{id}/review`: REJECTED 자료 재검토.
- `POST /api/admin/newstart/updates/{id}/archive`: PUBLISHED 자료 보관.
- `POST /api/admin/newstart/updates/{id}/featured?enabled=true|false`: 게시 자료 주요 표시.
- 중복 방지 우선순위: 공식 문서 ID → 정규화 URL → 출처 유형+정규화 제목+발표일.
- DB: `newstart_official_updates` (V988).

## NewStart Official Discovery Phase 2 (2026-09)

### ✅ ADMIN POST /api/admin/newstart/updates/discovery/run

- 목적: 공식 업데이트 discovery 수동 실행 (관리자).
- 인증/권한: `ROLE_ADMIN` (기존 `/api/admin/**` 매처 재사용).
- Query: `sinceDays` 선택값(기본 1) — 지정 일수 이후 게시 항목만 수집.
- Response: 소스별 합산 결과 JSON (`success`, `discovered`, `newReviews`, `duplicates`, `irrelevant`, `errorMessage`, `subResults`).
- 계약(2026-09-23 자동 게시 정책): 정상 수집된 공식 항목(제목+원문 URL 확보)은 중요도·관련성과 무관하게 즉시 `PUBLISHED` (`reviewedBy=AUTO_DISCOVERY`). 관리자는 사후 `reject`/`archive`로만 개입한다. 자동 게시는 뉴스 게시판까지이며 Knowledge `ACTIVE`/`OFFICIAL_CURRENT` 승격과 완전히 분리된다.
- 최소 기술 차단(게시 대상 아님): 소스 조회/파싱 실패, 제목 없음, 원문 URL 없음/invalid, `NOT_IMPLEMENTED`, 동일 `dedup_key` 중복 — 기존 FAILED/duplicate 집계 정책 사용.
- 어댑터: NSF 게시판·NSF FAQ(eGov), FSC(`po040301`), CCRS(`bbsViewList.do` JSON), 희망리턴패키지는 sbiz24 SPA 이전으로 `NOT_IMPLEMENTED` failure 기록(SUCCESS 위장 금지).
- 스케줄러: `0 0 11 * * *` / `0 0 21 * * *` (`Asia/Seoul`). `app.newstart.discovery.scheduler-enabled` 기본 `false` — 브랜치 머지만으로 운영 자동 실행되지 않으며 값 명시 설정 시에만 동작.
- DB: `V991__add_newstart_official_updates_phase2.sql` (main의 V990 EASY 충돌로 번호만 양보, 내용 불변).

## NewStart AI (2026-09)

### ✅ POST /api/newstart/ai/chat

- 목적: NewStart 화면의 AI 질문. **NewStart 전용 DIRECT LLM**(`NewStartLlmClient`)을 쓴다 — primary NVIDIA NIM Nemotron Lightning(`https://integrate.api.nvidia.com/v1`, 공식 sample 계약 `temperature=1`·`top_p=0.95`·`max_tokens=16384`·`chat_template_kwargs.enable_thinking=true`), `reasoning_budget`은 1024로 운영(2026-09-28 실측 근거는 아래 latency 항목), 기술적 실패 시에만 OpenAI Luna(`gpt-6-luna`) DIRECT 1회(2026-12-17부터 중국 모델 미사용). 공용 BuildIt Wiki AI Router는 이 경로에서 경유하지 않는다(Router·`WikiAiRouterClient` 자체는 내신Wiki/Academy 등 다른 기능이 계속 사용). 모델 호출은 질문 1건당 정상 1회, fallback은 최대 1회이며 재검색·재시도 루프가 없다. 키는 `NVIDIA_API_KEY`/`OPENAI_API_KEY` 환경변수만 읽고 provider의 `reasoning_content`(내부 사고)는 화면·로그·저장에 노출하지 않는다. 설정은 `app.newstart.llm.*`에서 override 가능.
- 현재 사용처: `/newstart` NewStart AI 질문창. 답변 아래 `sources`를 "이 답변의 근거" 목록으로 렌더한다(2026-09-29 — 이전엔 백엔드가 내려주는 sources를 프론트가 폐기). `kind`는 사용자 언어로 표시(`공식 자료`→`공식 안내`, `실증 사례(DB)`→`실증 사례`), `url`은 `http/https`만 새 탭 `rel="noopener noreferrer"` 링크. `model`·provider 등 내부 정보는 화면에 내지 않는다.
- 인증/권한: 비로그인은 기존 `/api/**` catch-all이 `401`. 로그인 회원은 **THANKS_MEMBER** grant가 있어야 실행할 수 있다(`newstart_member_grants` row, ADMIN은 grant 없이 통과) — 미부여 회원은 `403` + `errorMessage` 안내. AI 호출(Router 비용)이 드는 실행형 기능이므로 "로그인 회원 = 전원 실행"으로 두지 않는다. 화면에서 입력창을 숨기는 것과 무관하게 API에서 강제한다.
- Request JSON: `message` (필수, 1~2000자)
- Response JSON: `status`(`ok`/`error`), `answer`, `errorMessage`(실패 시 사용자용 안내 문구), `model`(호출된 LLM이 반환한 모델 식별자 — `nvidia/nemotron-3.5-lightning-30b-a3b` 또는 fallback 시 `gpt-6-luna`, 검증용), `sources`(배열; 답변 조립에 실제 사용된 근거 출처 최대 8건 — 각 `{kind,title,url}`, `kind`는 `공식 자료`/`운영자·전자책 자료`/`실증 사례(DB)`/`신복위 카페 사례`/`부실차주 카페 사례`/`참고` 라벨)
- 성공: `200` + `{"status":"ok","answer":"...","model":"...","sources":[...]}`
- Timeout 계약(2026-09-29 정렬): 서버 상한 = primary NVIDIA `timeout-seconds=180` + fallback Luna 90s = 최대 270s. 프론트(`newstart.js`) abort는 **300s**로 서버 상한보다 크게 두어, 답변 생성 도중 프론트가 먼저 끊는 사고를 막는다(과거 120s abort는 budget 16384 시절 141s 답변을 잘랐다). 정상 경로(budget 1024) 실측은 약 41s.
- 실패: `400`(빈 질문·길이 초과·지식베이스 조회 실패·provider/네트워크 오류 공통), `403`(THANKS_MEMBER 미부여 회원) 모두 `{"status":"error","errorMessage":"..."}`. 내부 exception·provider 응답·키 값은 노출하지 않는다. 지식베이스 조회 실패 시 근거 없이 답하지 않고 정직하게 실패한다.
- RAG(2026-09-25 연결): 질문은 지피지기 Agent V1 강제 조사 사다리(`JipijigiResearchService`)를 통과한다 — 승인(ACTIVE) 지식·공식 업데이트·수집 사례·운영자 승인 답변 세션만 근거로 사용하며 REVIEW 자료는 검색되지 않는다. 컨텍스트 조립(2026-10-01 2단계 개편): STEP 1 = 전자책·운영자 자료 → 실제 사례(승인 카페 지식 → 축적 답변 → 실증 사례), STEP 2 = 현재 공식 자료만((refType,refId) 중복 제거, 각 최대 12건/8건). 답변 프롬프트는 근거 성격을 '전자책에서는'/'카페 사례에서는'/'공식 안내에 따르면'으로 구분하며 STEP 1에서는 공식 표현을 금지한다.
- 레이턴시 실측·로그(2026-09-28 LOCAL, NVIDIA 4회): 구간별 INFO 로그 — `NewStartAiChatController`(`authMs/serviceMs/handlerMs`), `NewStartAiChatService`(`ragMs/evidenceMs/promptMs/llmMs` + `systemPromptChars/promptChars/inputTokenEstimate/evidenceCount/answerChars`), `NewStartLlmClient`(`attempts/fallbackUsed/primaryMs/fallbackMs`), `NvidiaNimLlmTransport`(`httpMs/parseMs/promptTokens/completionTokens/finishReason/maxTokens/reasoningBudget`). 질문 원문·키·`reasoning_content`는 남기지 않고 길이와 ms·token 수만 남긴다. LOCAL 10개 질문 데이터 기준 `httpMs`가 전체의 97.9~99.5%이고 `finishReason=stop`(3~4k tokens)으로 `max_tokens`는 상한만 작용 → 병목은 생성/추론 구간. `reasoning-budget` 16384→1024(yaml 값만 변경, 코드 불변) 단일 변수 테스트: 같은 질문에서 서버 111.3s→40.6s(−63.5%), `promptTokens` 3109 동일·근거 12건·출처 8건(공식 4 + 부실차주 카페 4) 동일, 답변 478→1530자로 짧아지기는커녕 증가. 16384 상태의 세션 3질문은 111.5/141.0/112.8s였고 141.0s건은 프론트의 120s abort(`newstart.js`)로 화면에 못 닿는다. 부수 관측: 예산을 줄인 답변에 모델이 자체 작성한 `[KB2 공식]` 형태 인용 표기가 나타날 수 있다(DB 대조 결과 코퍼스 문구가 아니며, 지칭 번호는 실제 근거 1~8번과 대응) — 화면 `sources` 렌더가 없는 현재는 사용자 노출 차이가 크지 않으므로 후속 확인 항목.

### ✅ 지피지기 LLM primary = 기존 내신Wiki AI Router (2026-10-01 결정)

- `/api/newstart/ai/chat`·`/chat/official`의 LLM 호출 primary를 **기존 Wiki AI Router(`WikiAiRouterClient`, `provider=auto` → 2026-12-17부터 Gemini Flash → OpenAI Luna)**로 바꿨다. NVIDIA NIM Nemotron은 응답시간이 29초~180초 초과로 크게 변동해(2026-09-30~10-01 LIVE 실측, 10-01 STEP 1이 180초 timeout) primary에서 제외했다.
- NewStart RAG(전자책·운영자 경험·카페/상담 사례, STEP 2 공식자료)는 그대로다. **NewStart가 먼저 검색·조립한 근거 system prompt를 Router에 전달해 답변만 생성**하며 Router 모델이 RAG를 하지 않는다. STEP 1 → 안내문 → STEP 2의 2단계 구조·사례 우선 원칙도 그대로다.
- Wiki Router의 설정·모델·API key는 변경·복사하지 않는다(NewStart 코드는 어떤 secret도 읽지 않는다). 응답 provider/model은 Router가 돌려준 값을 로그에만 남긴다.
- 선택 설정: `app.newstart.llm.primary`(환경변수 `NEWSTART_LLM_PRIMARY`) = `wiki-router`(기본) | `meta` | `nvidia` | `openai`. NVIDIA transport·설정은 삭제하지 않고 비교·재사용용으로 보존한다. fallback은 OpenAI Luna DIRECT(`OPENAI_API_KEY`가 있을 때만 동작). 2026-12-17 원장 결정으로 OpenRouter Qwen fallback은 제거했다.
- Timeout: Router 호출 90초(Wiki provider 45초) 안쪽이며 프론트 abort 300초보다 작다. 아래 NVIDIA 180초 기술은 `primary=nvidia`일 때만 해당한다.

### ✅ 지피지기 2단계 답변 (2026-10-01) — `POST /api/newstart/ai/chat` → `POST /api/newstart/ai/chat/official`

운영원칙(질문 의도 → 전자책/실제 사례/운영자 경험/카페·상담 사례 → 실제 진행·대응 → 현재 공식자료 확인·보완 → 차이·불확실성)을 실제 호출 순서로 구현한다. 한 번의 LLM 호출에 공식자료를 함께 넣지 않는다.

- **STEP 1 — `POST /api/newstart/ai/chat`** (기존 경로·request 유지): 전자책·운영자 자료 + 실제 사례(승인 카페 지식·축적 답변·실증 사례)만 근거로 1차 답변을 만든다. **공식 자료는 근거·출처에 섞지 않는다.** 전자책이 컨텍스트를 채워도 직접 관련 사례에 최소 6칸(컨텍스트)·4칸(출처)을 보장한다. Response에 `stage:"CASE"` 추가(additive), 나머지 필드 불변. **예외(2026-11-08)**: 질문에 기사·보도·뉴스·언론 단서가 있고, 공식 계열로 저장된 언론 보도(제목·authority에 보도/기자/뉴스 등 표기, 기관 '보도자료' 제외)가 질문 용어와 2개 이상 겹치면 그 보도를 최대 2건 STEP 1 근거 맨 앞에 `[언론 보도]` 라벨로 싣는다(전자책·사례 칸과 별도라 사례를 밀어내지 않음, 출처 kind도 `언론 보도`). 근거에 없는 기사를 1차 답변이 '없다'고 단정하지 않고 확인 단계로 넘기도록 프롬프트에 지시한다. STEP 2에서도 같은 보도는 `[언론 보도]`로 표시된다.
- **A to Z 단계 연결(§7, 2026-10-02, additive)**: STEP 1 성공 응답에 질문을 **결정적 키워드**로 A to Z 단계에 연결한 `atozStepNo`/`atozStepTitle`/`atozStepUrl`(예 `2`/`지급명령 · 전자소송`/`/newstart/a-to-z#step-2`)을 추가한다. 신호가 없으면 세 필드 모두 null(존재하지 않는 것과 동일 취급). `NewStartAtozStep` 단일 출처(14단계, AI 판단·LLM 호출 아님)로 계산하며 **RAG 조사 사다리·답변 순서는 그대로** 두는 표시 계층만 얹는다. 화면(`newstart.js`)은 1차 답변 아래에 단계 이동 링크 버튼을 렌더한다. STEP 2는 이 필드를 붙이지 않는다.
- 화면은 STEP 1 응답을 받는 즉시 표시하고, 그 아래에 정확히 `관련된 현재 규정을 확인해서 알려드리겠습니다.`를 표시한 뒤 STEP 2를 요청한다.
- **STEP 2 — `POST /api/newstart/ai/chat/official`**: Request `{message, step1Answer}` (`step1Answer`=이미 표시된 1차 답변, 비교 입력일 뿐 서버는 수정·재생성하지 않고 길이만 2500자로 제한). 질문과 직접 관련된 현재 공식 자료(게시된 공식 업데이트 + ACTIVE 공식 지식)만 별도 조사해 "현재 공식 자료에서 확인되는 내용 / 1차 답변과 다른 점(시점 차이) / 추가 주의사항"을 2차 답변으로 만든다. Response `stage:"OFFICIAL"`, `sources`는 공식 자료만. 공식 자료를 찾지 못하면 LLM을 부르지 않고 확인할 기관만 안내한다(규정을 지어내지 않음). 인증·THANKS_MEMBER 판정은 STEP 1과 동일.
- **Timeout/실패**: STEP 2 실패·timeout은 STEP 2만의 실패(`400`)다. 화면은 이미 표시된 STEP 1을 유지하고 `현재 규정 확인이 지연되고 있습니다. 위 답변은 전자책과 실제 사례를 바탕으로 먼저 안내드렸습니다.`만 추가한다. STEP 1이 실패하면 STEP 2를 요청하지 않는다.
- 두 응답 모두 서버가 모델 출력의 `[KB2 공식]`류 인용표와 근거 컨텍스트에 없는 전화번호를 제거한다.

### ✅ 감사회원 최초 1회 셀프 인증 (2026-10-01) — 회원 `/api/newstart/thanks-verification` · 운영자 예외함 `/api/admin/newstart/thanks-exceptions`

- 목적: 감사회원(roster 503명) 대부분이 **운영자 승인 없이** 스스로 인증한다. 최초 1회 인증 후 roster ↔ OAuth userId 를 1:1 로 연결하고 `THANKS_MEMBER`를 자동 부여한다. 이후에는 입력 없이 네이버 로그인만으로 감사회원 기능을 쓴다(판정은 기존 `NewStartEntitlementService`의 grant row).
- **자동 인증 조건(전부 만족해야 하며 prefix 단독·닉네임 단독 인증은 없다)**: ① 회원이 입력한 카페 닉네임이 roster와 정확히 일치하고 후보가 정확히 1명 ② 네이버 OAuth 이메일이 `@naver.com`이고 로컬파트(= 네이버 로그인 ID)가 그 roster의 `naver_id_prefix`로 시작(접두부는 회원에게 보여주지 않으며, 2글자 접두부 포함 503명 전원에게 같은 로직을 적용한다) ③ roster가 다른 계정과 연결되지 않았고 현재 OAuth 계정도 다른 roster와 연결되지 않음. 만족하면 한 트랜잭션에서 roster `link` + `NewStartGrantService.grant`(grantedBy=`thanks-self`). 정상 인증은 운영자에게 알리지 않는다.
- 회원 API(로그인 필수): `GET /status` → `{state, message}`(`NONE|APPROVED|EXCEPTION|ADMIN`), `POST /` `{nickname}` → `{state, message}`(`APPROVED|FAILED|EXCEPTION|ADMIN|ERROR`; `ERROR`만 400). 실패 응답은 어느 항목이 틀렸는지 알리지 않는다. 24시간 내 단순 실패 3회(`max-failures-per-day`)면 예외로 승격한다. 같은 회원의 처리 대기 예외가 있으면 새 시도·중복 알림을 만들지 않는다.
- **예외 → ADMIN 예외함 + 운영자 이메일**(자동 인증이 안전하게 끝날 수 없는 경우만): `EMAIL_MISSING`(OAuth 이메일 없음), `EMAIL_NOT_NAVER`(@naver.com 아님), `AMBIGUOUS_CANDIDATES`(후보 2명 이상), `ROSTER_ALREADY_LINKED`, `DUPLICATE_OAUTH_LINK`(한 계정이 두 번째 roster 시도), `REPEATED_FAILURE`, `CONCURRENT_CONFLICT`(DB UNIQUE 경합). 예외는 커밋 직후 비동기로 메일을 보낸다 — 본문은 **닉네임·사유·발생시각(KST)·관리자 확인 링크만**(이메일 주소·네이버 ID·접두부·OAuth 식별값·비밀값 없음). SMTP는 환경변수(`NEWSTART_SMTP_HOST/PORT/USER/PASSWORD`, `NEWSTART_ALERT_FROM`, `NEWSTART_THANKS_ALERT_TO`)로만 설정하며 미설정이면 예외함 적재만 하고 `email_status=NOT_CONFIGURED`로 남긴다.
- 운영자 예외함(ROLE_ADMIN): `GET ?status=OPEN`, `POST /{id}/resolve {rosterId?}`(연결 승인 — 자동 인증과 같은 불변식과 네이버 subject를 다시 확인, grantedBy=`thanks-exception:<운영자>`), `POST /{id}/dismiss {note?}`. DB UNIQUE 경합은 `409`. 정상 인증은 예외함에 나오지 않는다.
- **ADMIN**: 인증 절차를 거치지 않는다. `GET /status`·`POST /`가 `state=ADMIN`을 돌려주고 아무 기록·연결·부여·알림도 만들지 않으며, 화면은 인증 섹션을 보여주지 않는다. 감사회원 전용 기능 판정은 `NewStartEntitlementService` 한 곳에서 ADMIN을 항상 통과시킨다(모든 현재·향후 `NewStartCapability`).
- OAuth 이메일: 로그인마다 OAuth가 준 이메일을 `user_social_accounts.provider_email`에 보관한다(`users.email`은 최초 가입 때만 채워져 이메일 동의 이전 가입자·이메일 변경자는 비어 있었다). 판정 전용이며 화면·메일·로그에 노출하지 않는다.
- 화면: 회원 `/newstart/thanks-guide`(카페 닉네임 입력 1개), 운영자 `/admin/newstart/thanks-exceptions`.
- **신규 감사회원 사전등록**(카페 roster에 없는 회원, 운영자 전용 `/api/admin/newstart/thanks-preregistrations`): `GET` 목록, `POST {email, memo, cafeNickname?, naverIdPrefix?, cafeMemberTag?, memberGrade?}` 등록(`@naver.com` 형식만, 소문자 정규화, 중복 400/409; identity 를 주면 roster 503명·기존 사전등록과 카페 멤버 태그/닉네임이 겹칠 때 거절 — 동일인을 두 번째 identity 로 만들지 않는다. 카페 접두부는 OAuth 이메일 로컬파트와 달라도 되며 인증 판정에는 **이메일 정확 일치만** 쓴다), `DELETE /{id}` 미연결 건만 삭제. 인증은 **회원이 이메일을 입력하지 않는다** — 회원 `GET /api/newstart/thanks-verification/status`(및 `POST`) 호출 시 **Naver OAuth가 실제 반환한 이메일**(`user_social_accounts.provider_email`)이 등록값과 정확히 일치하면 OAuth userId와 1:1 연결 + `THANKS_MEMBER` 부여(grantedBy=`thanks-prereg`), 이후 네이버 로그인만으로 이용. 이메일은 소스에 두지 않고 DB에만 저장하며 회원/공개 응답에는 노출하지 않는다(운영자 응답에만 포함). 기존 roster 503명의 자동 인증은 그대로.
- DB: `V1017__add_newstart_thanks_self_verification.sql` — `user_social_accounts.provider_email`, 신규 `newstart_thanks_verifications`(시도·예외 기록), `newstart_thanks_roster.linked_user_id`·`linked_provider_user_id` UNIQUE(1:1을 DB가 강제, NULL 다중 허용). V1015(503명)·V1016(naver_id_prefix)은 수정하지 않는다.

### ✅ 감사회원(THANKS_MEMBER) 권한 부여·회수 — ADMIN

- 목적: 지피지기 AI·금감원 Agent 세션·민원 초안 정리를 회원이 쓰려면 `newstart_member_grants` row가 있어야 한다. 그 row를 SQL 없이(curl·운영 화면) 넣고 뺄 수 있는 ADMIN API. (질문요청 쓰기는 2026-09-29부터 grant 대상이 아니다 — 일반회원 기본 기능.)
- `GET /api/admin/newstart/grants` — 목록. 항목은 `{grantId,userId,capability,grantedBy}`.
- `POST /api/admin/newstart/grants` — body `{userId, capability?}`(생략 시 `THANKS_MEMBER`). **idempotent**(이미 있으면 기존 row 반환 — `UNIQUE(user_id, capability)`와 겹치는 INSERT를 하지 않는다). 존재하지 않는 user_id는 `400` + `errorMessage`.
- `DELETE /api/admin/newstart/grants/{userId}?capability=THANKS_MEMBER` — 회수. row가 없으면 `400`.
- 인증: `/api/admin/**`는 SecurityConfig의 `hasRole('ADMIN')` — controller에 별도 규칙을 두지 않는다(AdminNewStartRequestController와 동일).
- PII: 요청·응답은 숫자 user_id와 capability만 다룬다(email·실명·닉네임은 이 경로를 통과하지 않는다).
- 부여는 즉시 반영된다 — `NewStartEntitlementService.allows()`가 매 요청에서 grant table을 보므로 회원의 재로그인·토큰 재발급이 필요 없다.


### NewStart 회원 채팅 (공용방 1개, 텍스트 전용)

회원 ↔ 회원 실시간 채팅. NewStart AI(`POST /api/newstart/ai/chat`)와 무관하며 회원 대화는 AI(Router/RAG/학습)에 사용하지 않는다. 인증은 기존 `/api/**` catch-all(인증 필요)을 따른다 — 비로그인은 401. 작성자·표시 이름은 서버가 principal에서만 결정한다(클라이언트 userId/nickname 전송값 없음). 표시 이름은 `nickname` 우선 → `loginId`(ADMIN=관리자)로 서버에서 resolve해 내려주며 실명·이메일·전화는 노출하지 않는다.

- `GET /api/newstart/chat/messages?before={id}&limit={1~50, 기본 30}` — 최근 메시지(삭제 제외)를 오래된 순으로. `{ "messages": [ { "id", "senderUserId", "displayName", "message", "deleted", "createdAt" } ], "hasMore" }`. `before` 지정 시 해당 id보다 오래된 메시지(위로 스크롤 pagination).
- `GET /api/newstart/chat/after?after={id}` — 재접속 복구. 해당 id보다 새로운 메시지(오래된 순, 최대 50건).
- `DELETE /api/newstart/chat/messages/{messageId}` — 본인 메시지 삭제(ADMIN 허용). 타인 메시지는 403. soft delete — 성공 `{ "status": "ok" }`, 실패 `{ "status": "error", "errorMessage" }`.
- `WS /ws/newstart-chat` — raw WebSocket(동일 origin + 로그인만 handshake 통과, 비로그인 401/교차 origin 403). 클라이언트 → 서버 `{ "message": "본문" }`(500자 상한, 빈 값 거부, 도배 방지 10건/15초). 서버 → 클라이언트 `{ "type": "new", "id", "senderUserId", "displayName", "message", "createdAt" }` / `{ "type": "deleted", "id" }` / `{ "type": "error", "message" }` / `{ "type": "online", "count" }`(지금 들어와 있는 회원 수, 같은 회원은 한 명. 들고 날 때와 25초마다. 이름은 보내지 않음).

DB: `newstart_chat_messages`(V981) — `message_id` PK, `user_id` FK(users.user_id), `message` VARCHAR(500), `deleted` soft delete flag. 화면: `/newstart/chat`(공개 — 데이터는 전부 인증 뒤, 비로그인 시 로그인 모달 안내).

### NewStart 접속상태 + 내부 쪽지 (V1017)

HOME 왼쪽 패널(PC 상시 레일 + 모바일 슬라이드)의 접속 회원 목록과 1:1 내부 쪽지. GRANT/OAuth/THANKS 판정과 무관 — 인증 회원 전체가 사용하고, 비로그인은 `/api/**` catch-all이 `401`.

- `POST /api/newstart/presence/ping` — heartbeat 수신 + 본인 설정 반환. 60초 이내 중복은 쓰기 생략.
- `GET /api/newstart/presence/online` — 현재 접속 회원(숨김·본인 제외, 최근 본 순, 최대 100). `{ userId, displayNickname, lastSeenAt }` — 별명은 서버 resolve(식별자 아님).
- `GET /api/newstart/presence/settings` / `PUT /api/newstart/presence/settings {hideOnline, dmBlocked}` — 본인 설정 조회·변경.
- `POST /api/newstart/dm/send {receiverUserId, message}` — 전송(≤1000자). 수신 거부·본인·없는 회원·도배는 거부(`400`, 도배만 `429`).
- `GET /api/newstart/dm/inbox?before=&limit={1~50, 기본 20}` — 받은 쪽지함(최신순).
- `GET /api/newstart/dm/unread-count` — `{ unreadCount }`.
- `POST /api/newstart/dm/{messageId}/read` — 읽음 표시(수신자 본인만).
- `DELETE /api/newstart/dm/{messageId}` — 받은 쪽지 삭제(수신자 본인만, 단일 복사본 삭제).

DB: `newstart_member_presence`(V1017) + `newstart_direct_messages`(V1017). 쪽지 삭제·수정 endpoint 없음. RAG·AI 학습에 사용하지 않는다.

### NewStart 질문요청 게시판 (설계 §5, V1012)

[질문·조사 요청]과 [사이트 개선 요청]을 한 인박스로 받는 게시판. **읽기·쓰기(작성·취소) 모두 인증 회원 전체**다 — 질문요청은 일반회원의 기본 기능이며 감사회원(THANKS_MEMBER) grant를 요구하지 않는다(2026-09-29 운영정책, §5-B blocker 해제). 운영자의 상태 관리는 `/api/admin/**`(hasRole ADMIN) 경로로만 들어온다. GitHub issue 자동 생성은 없다 — `githubRef`는 반영 시점에 운영자가 수기로 기입한다.

- `GET /newstart/questions` — 화면 shell(채팅과 동일: 페이지는 공개, 데이터는 전부 인증 뒤. 비로그인은 로그인 안내).
- `GET /api/newstart/requests?kind={QUESTION|SITE_IMPROVEMENT}&page={0..}&size={1~50, 기본 20}` — 최근 작성 순. `{ "requests": [ RequestView ], "hasMore" }`. `kind` 생략 시 두 인박스 합산.
- `GET /api/newstart/requests/{requestId}` — 상세. 목록과 달리 `statusLogs`(상태 이동 이력, `actor`는 "운영자"로 통일 노출)를 싣는다. 삭제·없음은 `404` + `errorMessage`.
- `POST /api/newstart/requests` — 작성(인증 회원 누구나). 화면 폼은 2026-09-29 단순화로 `kind`(필수), `title`(필수 ≤200자), `problem`(필수 ≤4000자)만 입력받는다. Request JSON에 `proposal`(≤4000자), `screenLocation`(≤120자), `aToZStep`(`"13-2"` 형태)을 여전히 받으며 저장도 된다(구 데이터·운영 경로 보존, `screenLocation`/`aToZStep`은 `SITE_IMPROVEMENT`에서만 저장). 작성자 userId는 본문이 아니라 principal에서만 채워진다.
- `DELETE /api/newstart/requests/{requestId}` — 취소(본인 또는 ADMIN). soft delete이며 `title`/`problem`/`proposal` 원문은 파기하고 이력 row만 남긴다. 타인 것은 `403`.
- `GET /api/admin/newstart/requests/queue?status={8종, 기본 RECEIVED}` — 검토 큐(같은 상태가 오래된 순).
- `POST /api/admin/newstart/requests/{requestId}/review` — 상태 이동. Request JSON `status`, `answer`, `reason`, `githubRef`, `resolvedVersion`. `REJECTED`/`DUPLICATE`는 `reason` 필수(미기입 `400`), `RESOLVED`일 때만 `githubRef`/`resolvedVersion`을 기록하고 `resolvedAt`을 세운다.

`RequestView`: `{ id, kind, title, screenLocation, aToZStep, problem, proposal, status, answer, answeredBy, resolvedAt, githubRef, resolvedVersion, authorId, author, createdAt, statusLogs }` — `author`는 서버가 resolve한 공개 표기(실명·이메일·전화 아님), `authorId`는 취소 버튼 표시 판정용(채팅 `senderUserId`와 같은 공개 범위)이고 실제 권한 근거는 항상 서버 principal이다.

상태 8종: `RECEIVED`(접수) · `REVIEWING`(검토 중) · `ANSWERED`(답변 완료) · `ACCEPTED`(채택) · `IN_PROGRESS`(반영 진행 중) · `RESOLVED`(해결 완료) · `REJECTED`(거절) · `DUPLICATE`(중복).

인증/권한 요약: 비로그인은 `/api/**` catch-all이 `401`. 작성은 인증 회원 전체(2026-09-29 정책 — grant/THANKS_MEMBER 판정 없음). 검증 실패는 `400` + `errorMessage`.

### NewStart 갈무리 게시판 (설계 §6, V1012)

운영자 승인(`ACTIVE`) 지식 항목을 회원에게 노출하는 **read-only feed**. 새 테이블·새 게시판이 아니라 `newstart_knowledge_items`를 그대로 읽는다(§6 "중복 테이블 금지"). **쓰기 endpoint가 없다** — POST는 `405`. 회원이 글을 올리는 공간이 아니라 채팅·카페·사례·질문요청을 분석·비식별화·요약해 승인한 결과물을 보는 화면이기 때문이다.

- `GET /newstart/galmuri` — 화면 shell(채팅·질문요청과 동일: 셸은 공개, 데이터는 인증 뒤).
- `GET /api/newstart/galmuri?category={분류}&page={0..}&size={1~50, 기본 20}` — ACTIVE이면서 **오늘이 효력 구간인** 항목을 출처 기준시점(`source_date`, 없으면 등록시점) 최신순. `{ "items": [ GalmuriCard ], "hasMore" }`. **노출 출처 경계(2026-09-29 source 교정)**: feed는 community 수집 출처(`CASE`·`CAFE_ARTICLE`·`CAFE_COMMENT`·`CHAT_DISCOVERY`·`REQUEST_DISCOVERY`)만 담는다. `OFFICIAL_*`/`AUDIT`/`EBOOK`/`DERIVED_RULE`/`OPERATOR_KNOWLEDGE`(= Wiki·KB)는 갈무리 게시물이 아니라 지피지기 RAG의 보조 근거이므로 목록·상세에서 모두 `404`/미노출.
- `GET /api/newstart/galmuri/{knowledgeId}` — 상세(본문 `content` + `sourceUrl`). REVIEW/DRAFT/ARCHIVED이거나 `effective_to`가 지났으면 목록과 같은 기준으로 `404` + `errorMessage`(본문 회수).

`GalmuriCard`: `{ id, title, summary, category, label, tone, authority, sourceDate, effectiveTo, tags[] }` / 상세 추가 필드: `{ content, effectiveFrom, sourceUrl }`.

- `label`(§4 신뢰 등급)은 **서버가 `source_type`에서 결정**한다 — 프론트가 자체 판정하면 라벨과 배지 색이 어긋난다. `OFFICIAL_CURRENT`→`[공식·현재]`, `OFFICIAL_HISTORICAL`→`[공식·과거]`, `OPERATOR_KNOWLEDGE`/`AUDIT`→`[운영자 실제 경험]`, `CASE`/`CAFE_*`/`CHAT_DISCOVERY`/`REQUEST_DISCOVERY`→`[사례 참고]`, `EBOOK`/`DERIVED_RULE`→`[전자책·운영 정리]`. `tone`은 `official`/`operator`/`case` 3계(화면은 색만 입힌다).
- 회원 개인정보성 필드(`created_by`, `related_case_ids`, `related_rule_ids`)는 view에 존재하지 않는다. 원출처 링크는 `http/https`만 렌더(`javascript:` 차단) + `rel="noopener noreferrer"`.
- 자동 적재(Agent 분석 → 중복 제거 → 갈무리)는 **미구현·별도 승인** — §8에 따라 scheduler와 production 자동 write를 이 단계에서 만들지 않는다. 배선은 읽기 side + 중복 앵커(`dedup_key`) + `source_type` 확장(`CHAT_DISCOVERY`, `REQUEST_DISCOVERY`)까지.

# API 명세

## BuildIt 시각 편집기 (2026-10, prototype 브랜치)

> GrapesJS 기반 홈페이지 편집기. 기존 P0/P1 데이터와 분리된 전용 테이블(`academy_visual_editor_draft`/`_published`)을 쓴다.
> 설계·AI Agent 연결: [BUILDIT_VISUAL_EDITOR_AI_AGENT_DESIGN.md](BUILDIT_VISUAL_EDITOR_AI_AGENT_DESIGN.md)

**인증:** 아래 `/api/tutor/academy/page-settings/visual-editor/**`는 TUTOR(본인 학원) 쿠키 JWT. 소유 학원이 없으면 `403`(500 아님).
공개 조회 2종은 인증 없음.

| 메서드·경로 | 설명 | 주요 응답 |
|---|---|---|
| `GET /tutor/academy/editor` (SSR) | 편집기 화면. 모델: `academyId`, `academyName`, `academySlug` | 200 / 403 |
| `GET …/visual-editor/status` | 편집기 화면 상태(서버 사실) | `{draftExists, draftRevision, publishedAt, renderMode, hasUnpublishedChanges, publicPath, publicReachable, academyName}` |
| `GET …/visual-editor/draft` | 초안 조회(없으면 빈 값, `revision:0`) | `{html, css, projectData, revision, updatedAt}` |
| `PUT …/visual-editor/draft` | 초안 저장. 최초 저장은 `revision` null/0, 이후는 필수. `{html, css, projectData, revision, appliedProposalId?}` — `appliedProposalId`(선택, 양의 정수·숫자 문자열)는 AI 제안을 적용한 저장임을 알리며, 있으면 **저장과 제안 APPLIED 전이가 한 트랜잭션**이다(아래 "AI 제안 적용 저장") | 200 `{status, revision, updatedAt, message, appliedProposal?}` / 400(크기·정제 거부·revision 누락·`appliedProposalId` 형식) / 409(revision 불일치 `code:REVISION_CONFLICT`) / 404·409·422·400(제안 실패, 아래 표) |
| `POST …/visual-editor/import` | (서버 가져오기, 기존 초안이 있으면 409) 편집기 UI는 쓰지 않고 브라우저 스냅샷 불러오기를 쓴다 | 200 / 409 |
| `POST …/visual-editor/publish` | `{revision}` 게시. **빈 초안은 400.** 같은 revision 재게시는 멱등 200. 같은 학원의 게시·게시취소는 서버에서 직렬화 | 200 `{status, renderMode, publicPath, publicReachable, message}` / 400 / 409 |
| `POST …/visual-editor/unpublish` | 게시 취소(P0로 복귀). 게시본·P0 설정은 보존 | 200 `{status, renderMode, publicPath, publicReachable, message}` |
| `GET …/visual-editor/published` | 게시본 조회(본인) | `{html, css, publishedAt}` |
| `GET /api/academies/{slug}/homepage` | **공개.** 경로형 공개 페이지(`/academies/{slug}`) 용. handle 없는 학원도 조회됨 | 200 `{html, css, renderMode:"custom"}` / 404(미게시·custom 아님·비공개 학원) |
| `GET /api/public/academy/{handle}/homepage` | **공개.** 서브도메인 용 | 위와 동일 |

#### AI 제안 적용 저장 (`appliedProposalId`) — 설계: [BUILDIT_AI_AGENT_PROPOSAL_FINAL_DESIGN.md](BUILDIT_AI_AGENT_PROPOSAL_FINAL_DESIGN.md)

- `appliedProposalId`가 **없으면** 기존 동작과 완전히 같고 응답에 `appliedProposal` 키도 없다.
- 있으면 초안 갱신·flush 뒤 같은 트랜잭션에서 `VisualEditorProposalPort`(Proposal 도메인 구현체)가 제안을 학원 조건으로 잠그고(`academy_id`는 로그인 사용자의 학원이며 요청값이 아니다) 검증한 뒤 APPLIED로 바꾼다. 어느 단계든 실패하면 **초안 갱신도 롤백**된다.
- 성공 200 추가 필드: `appliedProposal: {proposalId, status:"APPLIED", appliedRevision}` — `appliedRevision`은 저장 후 DB의 revision이다.
- 오류 본문은 기존 형식에 `code`(그리고 422는 `details[]`)가 더해진다. 409는 `code`로 구분한다 — `REVISION_CONFLICT`(또는 `code` 없음)는 revision 충돌, `PROPOSAL_NOT_PENDING`은 제안 상태 충돌.

| HTTP | `code` | 의미 | 초안 | 제안 |
|---|---|---|---|---|
| 409 | `REVISION_CONFLICT` | revision 불일치 | 불변 | PENDING 유지 |
| 404 | `PROPOSAL_NOT_FOUND` | 없음 또는 다른 학원의 제안(구분 불가) | 불변 | 변화 없음 |
| 409 | `PROPOSAL_NOT_PENDING` | 이미 APPLIED/REJECTED/EXPIRED/STALE | 불변 | 변화 없음 |
| 422 | `PROPOSAL_VERIFICATION_FAILED` | 제안 내용 ≠ 저장된 projectData(`details[]`에 사유) | 불변 | PENDING 유지 |
| 400 | `PROPOSAL_NOT_AVAILABLE` | Proposal 구현체가 배포되지 않은 환경 | 불변 | — |

편집기 쪽 계약: `window.__ve.applyProposal({proposalId, changes[]})`(전부 또는 전무, 저장하지 않음) · `window.__ve.undoProposal()`(적용 직전 상태로 한 번에 복원) · `window` 이벤트 `ve:saved`(`{revision, appliedProposal}`, 저장 성공마다) · `ve:proposal-failed`(`{proposalId, code, message, details}`). `window.__ve.state()`에 `pendingAppliedProposalId`가 추가되었다. 저장 revision 충돌 시 편집기는 미저장 내용을 `localStorage`(`ve:backup:{academyId}`)에 먼저 백업하고, 자동저장 충돌은 모달 없이 알리며, 수동 저장 충돌은 "내 내용 유지(기본)/최신 초안 불러오기/덮어쓰기" 중에서 고르게 한다. 백업은 상태줄의 "저장 안 된 내 변경 복원"으로 되돌릴 수 있다.

#### 작업본 API (BuildIt 통합 화면 1단계, V1060)

TUTOR(쿠키 JWT, 본인 학원). 응답은 `Cache-Control: no-store`. **공개 홈페이지는 `POST /publish`에서만 바뀐다.**

| 메서드·경로 | 설명 |
|---|---|
| `GET /api/tutor/academy/working-copy` | 작업본 상태 `{revision, intro, pageSettings, dirty, liveChanged}`. 없으면 현재 공개 내용으로 복제해 만든다(공개본 불변) |
| `PUT /api/tutor/academy/working-copy` | `{revision, intro?, pageSettings?}` 부분 수정. `pageSettings`는 `AcademyPageSettingsUpdateRequest`와 같은 형태·검증 |
| `POST /api/tutor/academy/working-copy/discard` | `{revision}` 작업본을 현재 공개 내용으로 되돌림 |
| `POST /api/tutor/academy/working-copy/restore` | `{revision, versionId}` 기존 버전 기록을 작업본에 불러옴(공개본 불변) |
| `POST /api/tutor/academy/working-copy/publish` | `{revision, force?}` 작업본을 공개본에 반영. 직전 공개 내용은 버전 기록(`academy_page_versions`)에 남음 |
| `GET /api/tutor/academy/working-copy/preview` | 공개 API(`/api/academies/{slug}`)와 같은 모양의 작업본 미리보기. `X-Robots-Tag: noindex` |
| `GET /tutor/academy/preview` (페이지) | 본인 작업본을 공개 페이지와 같은 렌더러로 표시. 방문 통계 미기록, 홈페이지가 없으면 `/builder`로 이동 |

오류: `409 REVISION_CONFLICT`(작업본이 그 사이 바뀜), `409 LIVE_CHANGED`(작업본 생성 후 공개 내용이 따로 바뀜 — `force:true`로 덮어쓰기 가능), `400`(검증 실패). `homepage.renderMode`는 작업본 요청으로 바꿀 수 없다.

#### 대화 API (BuildIt 통합 화면 2-A, V1061)

접두 `/api/tutor/academy/assistant` (TUTOR). 모든 쓰기는 비공개 작업본에만 닿고, 공개 홈페이지는 `publish`에서만 바뀐다. 기존 AI 생성기(`AcademyAiCreateService`)와 작업본을 재사용하며 새 AI 엔진은 없다.

| 엔드포인트 | 설명 |
|---|---|
| `GET /samples` | 시작 화면 샘플 6종 `[{key,title,description,preset,...}]` (입시·내신 전문/초중등 영어/영어회화/종합학원/프리미엄/미니멀 → 기존 프리셋) |
| `GET /state` | `{hasAcademy, status, messages[]}` 화면 복원용. 조회만 한다 |
| `POST /turn` | `{message?, academyName?, sampleKey?, region?}`. 학원이 없으면 이름→(과목·대상·지역 부족 시 `needs`로 되묻기)→DRAFT 학원+작업본 생성. 이미 학원이 있으면 새로 만들지 않는다(수정 턴은 2-C). 응답 `{reply, needs[], created, academyId, revision, designPreset, notes[]}` |
| `POST /undo` | `{revision}` 마지막 수정 1단계 되돌리기(여러 번 가능). 응답 `{reply, changes[], undoDepth, revision}`. 스택은 `academy_assistant_message`의 EDIT/UNDO/PUBLISHED로 계산하며 현재 revision이 마지막 기록의 `revisionAfter`와 다르면(다른 탭·화면에서 바뀜) `409 REVISION_CONFLICT` |
| `POST /redo` | `{revision}` 직전 되돌리기 1단계 다시 실행. UNDO 기록에 저장한 `redo` 정보로 적용하며 응답은 `/undo`와 같다(`redoDepth` 포함). 새 수정·게시·복원이 있으면 다시 실행 스택은 비워진다 |
| `POST /save` | `{revision}` 현재 작업본을 저장 지점(SAVEPOINT 기록)으로 남긴다. 공개 홈페이지는 바뀌지 않는다(편집은 이미 작업본에 자동 저장됨). 응답 `{savedRevision, savedAt, ...stack}` |
| `POST /reset` | `{revision}` 현재 작업본을 마지막 저장 지점(없으면 공개 중인 홈페이지)으로 되돌린다. **공개 홈페이지·운영 배포본·저장 기록은 삭제하지 않는다.** 변경분은 EDIT 기록이라 `POST /undo`로 취소할 수 있다. 바뀐 게 없으면 `changes=[]` |
| `POST /restart` | `{message, revision}` **새 홈페이지 만들기**(수정 턴·초기화와 별개). 학원 정보(이름·과목·대상·지역)는 두고 요청에서 새 초안(`AcademyAiCreateService.generateDraft` + 디자인 레시피)을 만들어 비공개 작업본에 **한 번의 수정(EDIT)** 으로 적용한다. 디자인 키(프리셋·색·글꼴·히어로·카드·효과·자산)만 새 값으로 바뀌고 사업자 정보 등 비디자인 값·섹션 표시/순서는 유지한다. 공개 홈페이지·버전 기록·저장점은 바뀌지 않고 `POST /undo`로 직전 작업본으로 돌아간다. 대화에 `RESTART` 표시를 남겨 화면이 이후 대화만 '현재 제작 대화'로 보이고 이전 대화는 접는다. 응답은 `/reset`과 같은 형식(`reply, changes[], undoDepth, revision`). 빈 요청·위험 문자열은 `400` |
| `POST /publish` | `{revision, force?}` '게시하기' 하나. 작업본을 공개본에 반영하고, DRAFT면 같은 트랜잭션에서 PUBLISHED로 전환. 응답 `{firstPublish, revision}`. 오류는 작업본 API와 동일(`409 REVISION_CONFLICT/LIVE_CHANGED`) |

주소·전화번호·강사·수강료는 사용자가 말하기 전까지 채우지 않는다. 지역은 사용자가 직접 한 말/입력에서만 받는다.

**2-C(S1) 추가 — 대화형 반복 수정**: 학원이 이미 있으면 `POST /turn`은 새로 만들지 않고 수정 턴으로 처리한다. 요청에 `revision`(화면이 보고 있는 작업본 revision)을 함께 보낸다. 응답에 `edited`, `failed`, `changes[{label,before,after,sectionId}]`, `skipped[]`, `engine`(`AI`/`RULE`), `aiMs`, `undoDepth`, `revision`, `question`이 추가된다.
- 흐름: 작업본 읽기 → AI 해석(트랜잭션 밖; 실패 시 규칙 해석기로 대체) → 서버 검증(`AssistantPatchApplier.plan`) → 작업본 저장(`AcademyWorkingCopyService.save`, 낙관적 revision). **공개 데이터를 직접 쓰는 기존 경로(`AcademyAiApplyService`)는 쓰지 않는다.** 공개본은 `publish`에서만 바뀐다.
- 패치 연산(`ops`, 한 턴 최대 12개): `setPreset`, `setColor`(#hex), `setTypography`, `setFont`, `setHeroLayout`, `setCardStyle`, `setText`(허용 키만, 120자/긴 문구 600자), `setIntro`, `showSection`/`hideSection`, `moveSection`(first|last|before|after). 허용 값은 `AssistantDesignCatalog`가 정의하며 목록 밖 값·알 수 없는 연산은 `skipped`로 버려진다. 전화·금액·URL·두 자리 이상 숫자는 사용자 말이나 현재 값에 없으면 거부(사실 가드).
- **디자인 자산 연동(BuildIt2)**: 연산 `applyAsset {id}`(카탈로그 `design-assets/catalog.json`의 ACTIVE 자산 id)와 `setMotion {value: none|fade|slide}`이 추가됐다. `applyAsset`은 서버가 자산의 연산 목록(프리셋·글꼴·상단·카드·색·등장 효과)으로 펼쳐 **개별 연산과 같은 검증**을 거치며, 같은 턴의 개별 지정(예: 주색)이 자산 값보다 우선한다. 알 수 없는/NOT_CONNECTED 자산은 `skipped`로 이유와 함께 버린다. 저장은 `builderDraft.motionStyle`(등장 효과, 렌더러가 루트 `data-motion`으로 표현)과 `builderDraft.designAsset`(마지막 레시피 id, 프리셋을 바꾸면 지워짐)이며 둘 다 새 테이블·마이그레이션 없이 기존 builderDraft 허용 키로 추가했다. 변경 요약에는 "디자인 자산"이 맨 위, 색 여러 개는 "색상 조합" 한 줄로 나온다. 첫 생성(`POST /turn`, 학원 없음)도 요청의 분위기·학원 유형으로 레시피를 고른다(샘플이 정한 프리셋은 뒤집지 않음). AI 프롬프트에는 ACTIVE 자산 목록이 요청과 관련 높은 순으로 들어간다.
- **사진 올리기·삭제(S3)**: `POST /media`(multipart: `slot`=principal|textbook1|textbook2|textbook3|schedule, `revision`, `image`)는 사용자가 올린 사진을 검증·정규화(기존 `ImageSanitizer`·크기 제한 그대로)해 저장소에 올린 뒤 **작업본의 이미지 예약**(`academy_working_copy.staged_media_json`)으로만 건다. 공개 슬롯(`academies.*_storage_key`)과 공개 이미지는 `publish` 전까지 그대로이며, 응답은 `/turn`·`/undo`와 같은 형태(`changes`는 "사진 추가/교체: …")이고 되돌리기 대상이다(`409 REVISION_CONFLICT`·`400` 포함). `GET /media/{slot}`은 작업본 미리보기용 이미지로, 예약된 교체 사진이 있으면 그것을, 비우기 예약이면 404를, 예약이 없으면 공개 사진을 돌려준다(소유자만, storage key는 노출하지 않음). 연산 `clearImage {value: slot}`(대화로 "원장 사진 지워줘")은 이미 사진이 있는 자리만 비울 수 있고 같은 예약 경로를 쓴다. 에이전트는 사진을 만들거나 검색해 오지 않으며, 새 사진은 사용자가 직접 올린 것만 쓴다. `publish`는 같은 트랜잭션에서 예약을 공개 슬롯에 승격하고 예약을 비운다(되돌리기 단계도 0). `working-copy/discard`는 예약도 버린다. 교체·삭제로 쓰이지 않게 된 파일은 캐시된 URL을 위해 즉시 삭제하지 않고 지연 정리한다(기존 `PUT /media/hero`와 같은 정책). 관리자 작업본(`academy_admin_working_copy`)의 사진 경로는 이번 범위가 아니다.
- 오류: 해석 불가/AI 실패는 작업본을 바꾸지 않고 `failed` 또는 `question`으로 안내. 동시 수정은 `409 REVISION_CONFLICT`. `GET /state`에 `undoDepth` 추가.

**2-B 추가**: `POST /turn`에 `subject`(과목 이름), `target`(대상 문구) 필드 추가. 과목·대상은 사용자가 말했거나 샘플 문구가 직접 말한 경우에만 확정하고, 아니면 `needs`로 되묻는다(종합학원·프리미엄·미니멀 샘플은 과목을 정하지 않음). `GET /state`는 `revision`, `dirty`, `publicUrl`을 함께 돌려준다.

#### 대화형 화면 `/builder` 기능 스위치 (2-B)

- 설정: `buildit.assistant.enabled`(기본 `false`), `buildit.assistant.tutor-login-ids`(쉼표 목록, 비우면 모든 TUTOR). 꺼져 있으면 기존 빌더만 쓴다.
- **서버 차단**: 스위치가 꺼져 있거나 로그인 ID가 허용 목록에 없으면 `GET /state`, `POST /turn`, `POST /undo`, `POST /publish`, `POST /media`가 `403 {code:"ASSISTANT_DISABLED"}`로 막히고 AI 호출·작업본 쓰기·게시가 일어나지 않는다(화면만 숨기지 않는다). `GET /media/{slot}`(작업본 사진 미리보기)과 `GET /samples`는 AI·쓰기가 없어 가드하지 않으며, 기존 빌더의 `/working-copy/**`는 스위치와 무관하다.
- 켜진 경우 `/builder`는 (학원이 없음) 또는 (**AI 제작 학원**)일 때 대화형 화면(`tutor/assistant_home`)을 연다. 기존 방식으로 만든 학원은 공개 데이터 보호를 위해 항상 기존 빌더로 간다.
- **화면 모드(AI 제작 학원 판정)**: `academy_assistant_message`에 `kind='RESULT'`(대화로 최초 생성) 또는 `kind='ADOPTED'`('AI로 이어서 만들기' 명시 전환)가 있는 학원만 AI 제작 학원이다. 수정·되돌리기·게시 기록(TEXT/EDIT/UNDO/PUBLISHED)만 있다고 모드가 바뀌지 않는다. 판정은 `AssistantAcademyMode` 하나가 맡는다.
- **한 문장 시작 `POST /turn {instant:true}`**: 학원이 없을 때 학원 이름·지역·대상이 없어도 임시 값("새 영어학원"·"지역 미정"·초·중·고)으로 바로 만든다. 과목이 문장에서 읽히지 않으면 과목만 되묻는다. 응답 `notes`에 "임시로 채운 정보" 안내가 들어간다.
- **`POST /profile {academyName?, region?, targets?[]}`**: 게시 전(DRAFT) 학원의 이름·지역(전체 문자열을 시/도로 저장)·대상(`ELEMENTARY|MIDDLE|HIGH|UNIVERSITY|ADULT`)을 바꾼다. 게시된 학원은 `400`으로 거절한다(공개 홈페이지를 게시 없이 바꾸지 않는다).
- **`GET /versions`**: 버전 기록 목록(`id, versionNo, createdBy, createdAt, note`). **`POST /restore {revision, versionId}`**: 선택한 버전을 비공개 작업본에 불러온다(공개본 불변, 되돌리기 스택은 비워진다 — 대화 기록에 `RESTORED`). 충돌은 `409`.
- **기존 방식 학원에 대화 API 직접 호출**: `GET /state`, `POST /turn`, `/undo`, `/publish`, `/media`는 `409 {code:"NOT_ASSISTANT_ACADEMY"}`를 돌려주고 기록·작업본·공개 데이터·화면 모드를 바꾸지 않는다(학원이 아직 없는 신규 사용자의 `POST /turn` 최초 생성은 그대로 허용).
- `GET /mode` → `{mode: NONE|ASSISTANT|CLASSIC, canAdopt}`. 스위치가 꺼져 있거나 허용 목록 밖이면 `403 ASSISTANT_DISABLED`(기존 빌더는 이때 버튼을 보이지 않는다). `CLASSIC`이면 `canAdopt=true`.
- `POST /adopt` `{confirm:true}` — 기존 빌더의 'AI로 이어서 만들기'(확인 창에서 체크 후)가 호출한다. `confirm`이 없으면 `400 CONFIRM_REQUIRED`, 학원이 없으면 `400`. 전환 전 **공개 내용을 버전 기록**(`academy_page_versions`, note `AI로 이어서 만들기 전 공개본`)에 보관하고 작업본을 준비한 뒤 `ADOPTED` 기록을 남긴다. 공개 홈페이지는 바꾸지 않는다. 응답 `{adopted, versionId, revision}`(이미 AI 제작 학원이면 `adopted=false`, 변경 없음). 복구: 게시 전에는 `working-copy/discard`로 작업본을 공개본과 같게, 게시 후에는 `working-copy/restore {revision, versionId}` 후 게시. **복원은 선택한 버전과 정확히 일치**한다 — builderDraft는 버전에 있는 키만 남기고(이후 수정으로 새로 생긴 키는 제거), 버전의 페이지 설정에 기록된 항목(섹션 표시·순서, 외부 링크, 사업자 정보)은 그 값으로 되돌린다. 버전이 기록하지 않은 항목(페이지 설정이 비어 있는 옛 AI 생성 버전)은 현재 작업본 값을 유지하고, 예약한 사진은 버전에 없으므로 건드리지 않는다. 전환 안내: ADOPTED 기록의 안내 문구와 확인 창에 '기존 빌더로 언제든 돌아올 수 있다'(대화 화면 '기존 빌더' 링크, `/builder?classic=1`)를 안내한다. 전환 자체를 되돌리는 기능은 이번 범위가 아니다.
- **AI 응답 지연(서버 한도)**: `buildit.assistant.ai-timeout-seconds`(기본 60, 0이면 제한 없음) 안에 AI가 답하지 않으면 서버가 호출을 취소하고 `POST /turn`은 **`504 {code:"AI_TIMEOUT", message, limitSeconds}`**로 끝난다. 수정이 아니므로 성공 응답 형태(`edited` 등)를 쓰지 않으며, 규칙 해석으로 대신 처리하지도 않는다. 사용자 입력·작업본·공개본·대화 기록은 바뀌지 않는다(쓰기 전에 끊는다). 취소된 호출은 Wiki Router 폴백을 새로 시작하지 않는다(`log: buildit ai fallback skipped`). AI 호출은 요청 스레드의 로그인 정보를 넘겨받아 실행한다(폴백이 로그인 주체로 서명하기 때문). 화면(`assistant_wait.js`)은 8초부터 경과 시간·안내를 보여 주고, 504를 받으면 오류로 표시하며 입력을 되돌려 다시 보낼 수 있게 한다. 100초 안에 응답이 없으면 기다리기를 멈추고 서버 작업본을 다시 읽는다(늦게 끝난 수정은 되돌리기를 안내).
- `/builder?classic=1`은 언제나 기존 빌더를 연다(화면의 '기존 빌더로 돌아가기'). 기존 편집기·빌더 경로는 그대로다.

#### 상담신청 접수 (academy_inquiries, V1086)
| 엔드포인트 | 설명 |
|---|---|
| `POST /api/academies/{slug}/inquiries` (공개, 로그인 불필요) | `{name, phone, message, consent:true, website:""}`. 공개된(PUBLISHED·visible) 학원만 받는다(아니면 `404`). `consent`가 true가 아니면 `400`. 이름 ≤50자(꺾쇠 불가), 연락처 숫자 8~15자리(저장은 숫자만, 앞 `+` 유지), 문의 ≤1000자·링크 ≤1개. 성공은 `202 {received:true}`. **스팸 방어**: ① 함정 입력칸 `website`가 채워지면 저장하지 않고 같은 `202` ② 같은 학원·같은 연락처 10분 내 재접수는 저장하지 않고 `202` ③ IP별 분당 3·시간당 10회 + 전역 일일 300건(초과 `429`+`Retry-After`) ④ 학원별 하루 50건(초과 `429`). IP는 입시상담과 같은 신뢰 프록시 규칙으로 판별(`app.admissions.rate-limit.trusted-proxies`). 설정: `app.academy-inquiry.rate-limit.per-minute/per-hour/daily-limit` |
| `GET /api/tutor/academy/inquiries?status=&page=&size=` (TUTOR/ADMIN) | **본인 학원** 접수 목록(최신순, size ≤50). 응답 `{items[{id,name,phone,message,status,createdAt,handledAt,anonymized}], total, page, size, newCount}`. `Cache-Control: no-store`. 학원이 없으면 `403` |
| `PATCH /api/tutor/academy/inquiries/{id}/status` (TUTOR/ADMIN) | `{status: NEW|IN_PROGRESS|DONE}`. **본인 학원 접수만** — 다른 학원 id는 `404`(존재 여부도 숨김). 잘못된 상태 `400` |
| `GET /api/admin/academies/{academyId}/inquiries` (ADMIN 전용) | 지정 학원 접수 조회만(상태 변경 없음). 조회한 관리자·학원 id만 로그에 남긴다 |

- 화면: 공개 학원 페이지 '상담 신청' 모달(접수 폼+학원 연락처 바로 연결), 원장 `/tutor/academy/inquiries`(빌더 더보기 메뉴 '상담 문의').
- 삭제 API 없음(이번 버전). 보관·삭제 정책은 `docs/design/academy-inquiry.md`.
- 로그: 접수 id·학원 id·결과만. 이름·연락처·문의 본문은 로그·예외 메시지에 싣지 않는다.

#### 빌더 계열 접근 권한 (ADMIN 허용)

홈페이지 빌더 계열 경로는 **TUTOR와 ADMIN**이 쓸 수 있다. 소유자 검증은 그대로여서 ADMIN도 **본인이 만든 학원**만 다룬다(다른 회원 학원 관리 기능은 없음).

| 허용(TUTOR, ADMIN) | 계속 TUTOR 전용 |
|---|---|
| `/builder`, `POST·PUT /api/tutor/academy`, `PUT /api/tutor/academy/page-settings`, `GET /api/tutor/academy/handle-available`, `/api/tutor/academy/ai/chat/**`, `/api/tutor/academy/assistant/**`, `/api/tutor/academy/working-copy/**` (`GET /me`는 기존부터 허용) | 학원 삭제(`DELETE`), 수업상품·레슨, 블로그, LMS, 영상 업로드, 레이아웃, 시각 편집기(`/page-settings/visual-editor/**`), `/api/tutor/conversations/**` 등 그 외 `/api/tutor/**` 전부 |

- 구현: `AuthenticatedUserResolver.requireAcademyBuilderRole`(역할) + `verifyOwnsAcademyForBuilder`(소유자)를 빌더 경로에서만 쓴다. `requireTutor`/`verifyOwnsAcademy`는 기존 TUTOR 전용 기능이 그대로 쓴다.
- STUDENT와 비로그인은 변함없이 거부된다(`/builder`는 `/`로 이동, API는 403/401).
- ADMIN 시험 계정에 새 AI 화면을 켜는 방법은 기능 스위치(`buildit.assistant.enabled=true`, `buildit.assistant.tutor-login-ids=<ADMIN 로그인ID>`)로 같다. 허용 목록은 역할이 아니라 로그인 ID 기준이다.
#### 관리자의 타인 홈페이지 관리 API (PR-B, V1062)

ADMIN이 **대상 학원을 명시**해 다른 회원의 홈페이지를 조회·수정·미리보기·게시·복원한다. `/api/admin/**`는 필터 체인에서 ADMIN만 통과하고 서비스 계층이 한 번 더 확인한다(TUTOR/STUDENT는 403). 회원용 `/api/tutor/**`와 완전히 분리돼 있어 기존 TUTOR·STUDENT 권한은 그대로다.

접두 `/api/admin/academies/{academyId}/builder` (academyId는 항상 경로로 명시, 세션에 "현재 관리 학원"을 두지 않는다)

| 엔드포인트 | 설명 |
|---|---|
| `GET ` | 관리 화면 진입: `{academy:{academyId,name,handle,slug,status,visible,ownerUserId,ownerLoginId,confirmKey}, live:{intro,builderDraft,blogUrl,naverMapUrl,heroYoutubeUrl}, memberDraftDirty, revision, intro, pageSettings, dirty, liveChanged}`. 관리자 작업본이 없으면 현재 공개 내용으로 만든다(공개본 불변). **접근이 감사 기록에 남는다** |
| `PUT ` | `{revision, intro?, pageSettings?}` 관리자 작업본 수정. 공개본 불변. 낡은 revision은 `409 REVISION_CONFLICT` |
| `POST /rebase` | `{revision}` **공개 변경 반영**: 작업본을 만든 뒤 공개 홈페이지가 바뀌었을 때(`liveChanged`), 관리자가 바꾼 필드만 새 공개 내용 위에 얹는다(필드 단위 3-way 병합). 응답에 `conflicts`(양쪽이 같은 필드를 다르게 바꿔 **공개 값을 유지**한 항목)·`keptMine`(관리자 값이 유지된 항목). 관리자 화면에는 강제 게시(force)가 없다 |
| `POST /discard` | `{revision}` 되돌리기: 작업본을 현재 공개 내용으로 |
| `POST /restore` | `{revision, versionId}` 이 학원의 버전 기록을 작업본에 불러옴(공개본 불변). 다른 학원의 버전은 `403` |
| `POST /publish` | `{revision, force?, confirmAcademyId, confirmHandle, confirmFirstPublish?}` 게시 — 공개 홈페이지가 바뀌는 유일한 경로. 확인 값이 대상과 다르면 `409 TARGET_MISMATCH`, DRAFT 학원의 최초 공개는 `confirmFirstPublish:true`가 없으면 `409 FIRST_PUBLISH_CONFIRM_REQUIRED`. 반영 전 공개 내용은 버전 기록(`academy_page_versions`)에 남고 작업한 관리자가 `created_by`/메모에 기록된다 |
| `GET /preview` | 관리자 작업본 기준 비공개 미리보기(공개 API와 같은 모양, noindex·no-store) |
| `GET /versions` | 이 학원의 버전 목록(복원 후보) |
| `GET /audit?limit=` | 이 학원의 관리자 작업 감사 기록(최근순). ADMIN 전용 |
| `GET /admin/academies/{academyId}/builder` (페이지) | 관리자 홈페이지 관리 화면(SSR 껍데기 + `/js/admin_manage.js`). 상단 관리자 모드 배너에 학원명·핸들·상태·소유자 표시, 소개·월 수강료·디자인·강사진 수정, 게시 전 대상 확인(학원 ID·핸들 입력)·변경 내용 비교·버전 복원·작업 기록. ADMIN 전용. 진입점은 `/admin/academies`의 "홈페이지 관리" 버튼 |
| `GET /admin/academies/{academyId}/preview` (페이지) | 위 미리보기를 공개 페이지와 같은 렌더러로 표시. ADMIN 전용, 방문 통계 미기록 |

- **수정은 관리자 전용 작업본(`academy_admin_working_copy`)에만 저장**한다. 회원 본인의 작업본·AI 대화(`academy_assistant_message`)와 섞이지 않고, 회원 화면과 회원의 게시에 딸려 나가지 않는다. 기존 `/ai/chat/apply`처럼 공개 데이터를 직접 쓰는 경로는 관리자 기능에서 쓰지 않는다.
- 관리자 게시 후 회원의 작업본은 `liveChanged=true`가 되어, 회원이 다음에 게시할 때 충돌(`LIVE_CHANGED`)로 알려 준다.
- **감사 기록**(`academy_admin_audit`): 관리 화면 진입(ACCESS), 작업본 수정(SAVE, 변경 항목의 전/후 값), 게시(PUBLISH), 복원(RESTORE), 되돌리기(DISCARD)를 작업자·대상 학원·대상 소유자·작업본 revision·게시 여부·시각과 함께 남긴다. 기록은 작업과 **같은 트랜잭션**이라 기록이 실패하면 작업도 롤백된다. 일반 학원 목록 조회는 기록하지 않는다. 회원 API로는 읽을 수 없다.
- **충돌 보호**: 관리자 작업본은 만들 때(또는 rebase·게시·되돌리기 때) 공개 내용을 **기준 내용**(`base_intro`, `base_page_settings_json`)으로 함께 보관한다. 공개가 바뀌면 게시는 `409 LIVE_CHANGED`로 막히고, `POST /rebase`로 양쪽 변경을 필드 단위로 합친다. 관리자 게시는 회원 작업본을 건드리지 않으며(회원의 다음 게시는 `LIVE_CHANGED`), `memberDraftDirty`로 관리자 화면에 경고한다. 회원 화면의 '그래도 게시'(force)는 그대로 가능하되, 회원 게시가 `409 LIVE_CHANGED`일 때 응답 `details`(`introChanged/introBefore/introAfter`, `builderDraftChanges[{key,before,after}]`, `changedSettings`)에 **덮어쓰게 될 공개 내용**을 담아 화면이 확인 창에 보여 준다. 덮어쓰기 직전 공개 내용은 버전 기록에 보관돼 복원할 수 있다.
- 게시 대상 확인 키(`confirmKey`)는 핸들, 핸들이 없는 기존 학원은 slug다.
- 관리자 AI 대화(수정 턴)는 이후 단계(2-C)다. 이 화면은 AI 없이 직접 수정한다.

### 강사진(sec-teachers) 데이터 계약 — `builderDraft.teachersJson` / `teachersSectionTitle`

신규 엔드포인트·DB 변경 없음. 기존 작업본 API(회원 `PUT /api/tutor/academy/working-copy`, 관리자 `PUT /api/admin/academies/{id}/builder`)의 `pageSettings.builderDraft`로 저장하고, 게시는 기존 게시 API가 한다(게시 전 공개 불변, 충돌 보호·버전 보관·감사 동일).

| 키 | 형식 | 제한 |
|---|---|---|
| `teachersJson` | JSON 배열 문자열 `[{"n":"이름","r":"역할/과목","c":["경력"],"p":"https://사진"}]` | 전체 6,000자 이하, 강사 8명 이하, `n` 필수(30자), `r` 50자, `c` 5개 이하·각 80자, `p`는 `https://` 만(300자). 허용 필드는 `n r c p`뿐. 위반 시 `400` |
| `teachersSectionTitle` | 문자열(선택, 기본 "강사진") | 60자 이하 |

- 값을 지우려면 해당 키에 `null`을 보낸다(키 삭제). `teachersJson`이 없거나 비었거나 유효한 강사가 없으면 **섹션은 렌더되지 않는다**(플레이스홀더·가짜 강사 없음). 기존 학원은 이 키가 없어 변화 없다.
- 렌더(`academy_sections.js` `renderTeachers`, 공개·빌더 미리보기 공용)는 저장 값을 신뢰하지 않고 다시 거르며, 모든 문자열을 이스케이프하고 사진은 `https`만 `<img>`로 낸다(없으면 실제 이름의 첫 글자 아바타). 스타일은 `academy_teachers.css`(`.bi-teachers` 격리, 프리셋 `--brand-*` 변수 사용, 모바일 360/390/430·PC).
- 섹션 ID `sec-teachers`는 `sec-principal` 바로 뒤. 서버 `DEFAULT_SECTION_ORDER`, 공개·빌더·AI 채팅 JS의 순서 목록과 동기화한다(계약 테스트가 5곳 일치를 검사). 숨김은 `sectionVisibility['sec-teachers']=false`일 때만(opt-in 아님 — 데이터가 있어야 보이므로 기존 학원 불변).
- P0 입력 UI는 관리자 관리 화면. 회원 입력은 후속(같은 키를 회원 AI 대화가 수정 — 설계: BUILDIT_DESIGN_ASSET_INTEGRATION_DESIGN.md §10).

### 한 장짜리 홈페이지 데이터 계약 — `builderDraft.pageJson` (2026-12-31)

`HomepageSpec` JSON 문자열(14,000자까지). `look` `NOTE|POSTER|CALM`, `color` `NAVY|GREEN|CORAL|INK`, `title`(60자)·`mark`(제목 속 강조할 말)·`lead`(160자)는 필수, 나머지(`programs`·`steps`·`teacher*`·`career`·`info`·`faq`·`gallery`·`phone`·`legal`)는 비면 그 구획이 없다. `order`는 구획 차례, 사진 칸은 32자리 token이다. 값이 있으면 공개 화면과 미리 보기는 `academy_page.js`로 이것만 그리고, 없으면 기존 섹션 화면 그대로다. 글은 원문으로 저장하고 화면이 이스케이프한다.

### 링크 목록(sec-linklist) 데이터 계약 — `builderDraft.linkListJson` (2026-12-12)

여러 칸으로 나눈 바로가기 목록을 보여 주는 범용 섹션. 신규 엔드포인트·DB 변경 없음. 저장·게시는 강사진과 같은 작업본 API(`pageSettings.builderDraft`)를 쓴다.

| 키 | 형식 | 제한 |
|---|---|---|
| `linkListJson` | JSON 객체 문자열 `{"title":"섹션 제목","heroButton":"첫 화면 버튼 글(선택)","columns":[{"heading":"칸 제목","items":[{"label":"항목","meta":"보조 글","url":"https://..."}]}],"notes":["안내 한 줄"]}` | 전체 8,000자 이하. `title` 60자, `heroButton` 40자, 칸 1~4개(`heading` 40자), 칸마다 항목 1~12개(`label` 필수 60자, `meta` 30자, `url`은 `https://` 또는 `/`로 시작하는 같은 사이트 경로만·300자), `notes` 3줄 이하·각 100자. 허용 필드 외 키가 있으면 `400` |

- 값이 없거나 비었거나 유효한 항목이 없으면 **섹션은 렌더되지 않는다**. 숨김은 `sectionVisibility['sec-linklist']=false`일 때만. 기존 학원은 키가 없어 변화 없다.
- 렌더(`academy_sections.js` `renderLinkList`, 공개·빌더 미리보기 공용)는 저장 값을 다시 거르고 모든 문자열을 이스케이프한다. 스타일은 `academy_linklist.css`(`.bi-linklist` 격리, 640px 이하 한 줄에 항목 하나).
- `heroButton`이 있고 섹션이 보이면 기본 히어로의 「상담 신청하기」 바로 옆에 같은 글의 버튼이 생겨 `#sec-linklist`로 스크롤한다(디자인 프리셋 히어로에는 넣지 않는다).
- 입력 UI: 관리자 학원 관리 화면(`/admin/academies/{id}/builder`)의 「링크 목록」 JSON 칸 → 기존 `PUT /api/admin/academies/{id}/builder`의 `pageSettings.builderDraft.linkListJson`(비우면 `null`로 키 삭제). 저장은 작업본에만, 공개는 게시 버튼.
- 섹션 ID `sec-linklist`는 `sec-hero` 바로 뒤. 서버 `DEFAULT_SECTION_ORDER`, 공개·빌더·AI 채팅 JS의 순서 목록과 동기화한다. 저장된 순서에 없으면 정규화 때 canonical 위치로 채워진다.

- **향후(이번 범위 아님)**: 지금은 역할(TUTOR/ADMIN)에 BuildIt 이용 권한이 묶여 있다. 장기적으로는 역할과 분리된 '이용 권한(entitlement)'(예: 계정별 BuildIt 사용 권한 테이블 + 서버 검사)로 옮겨 STUDENT/기타 역할도 정책에 따라 부여할 수 있게 한다. 이때 소유권 검증(본인 학원만)은 그대로 유지한다.

#### AI 제안·Agent API (V1058, 구현 완료)

**교육자(쿠키 TUTOR, 본인 학원)** — 접두 `/api/tutor/academy/page-settings/visual-editor`

| 메서드·경로 | 설명 | 응답 |
|---|---|---|
| `GET /proposals` | 내 학원의 PENDING·STALE 제안(조회 시 만료 정리, 대상 요소가 초안에서 사라진 제안만 STALE) | `[ProposalView]` |
| `POST /proposals/{id}/reject` | 거절(PENDING만) | 200 / 404(없음·타 학원) / 409 |
| `POST /ai-requests` `{instruction}` | AI에게 수정 요청 → 제안(PENDING) 생성. **초안·게시본은 바뀌지 않는다.** 기존 Academy AI 공급자(`AiProvider`, Wiki AI Router)를 쓰며 새 비밀값 없음. 대기 제안이 상한이면 AI 호출 전 409 | 201 `ProposalView` / 400(요청·초안 없음) / 409 / 503(공급자 실패) |
| `GET /agent-tokens` | 토큰 목록(비밀 없음) | `[{tokenId,label,scopes,expiresAt,lastUsedAt,active}]` |
| `POST /agent-tokens` `{label}` | 토큰 발급. 응답의 `token`(`vea_…`)은 **이때 한 번만** 보인다(DB에는 SHA-256 해시) | 201 / 409(활성 5개 초과) |
| `DELETE /agent-tokens/{id}` | 폐기 | 200 / 404(타 학원) |

**Agent(Bearer `vea_…`, 학원 1개에 바인딩, 접두 `/api/agent/academy/visual-editor`)** — 쿠키(TUTOR 포함)로는 403, 토큰으로는 이 3개 경로 밖(초안·게시·renderMode·토큰·거절 등)에 접근할 수 없다(`VisualEditorAgentTokenFilter` allowlist).

| 메서드·경로 | scope | 설명 |
|---|---|---|
| `GET /context` | `ve:read` | 저장된 초안 기준 `{revision, components[{id,tag,type,text,src}], editableTypes}` |
| `POST /proposals` `{baseRevision?, summary, changes[]}` | `ve:propose` | 제안 생성(201 `ProposalView`, PENDING). `changes[]`: `{componentId, type:"text"\|"image"\|"style", after \| styles, mediaText?}` — 1~50건, text는 HTML 태그 금지·2000자, image는 `http(s)://` 또는 `/`로 시작, style은 속성 20개·값 200자·`url()`/`expression`/`;{}` 금지·`mediaText`는 비움 또는 `(max-width: 768px)`. 위반 400. 대기 5건 초과 409 |
| `GET /proposals/{id}` | `ve:read` | 상태 조회(타 학원 404) |

`ProposalView`: `{proposalId, status(PENDING·APPLIED·REJECTED·EXPIRED·STALE), summary, createdByKind(AGENT·AI), createdAt, expiresAt(14일), baseRevision, changes[], applicable, staleReason}`.
승인은 별도 API가 아니다 — 편집기가 제안을 적용해 `PUT …/draft`에 `appliedProposalId`를 실어 저장하는 것이 승인이다(위 표). 반영(공개)은 그다음 사용자가 게시할 때다.



- **`publicReachable`**: 학원이 `PUBLISHED`이고 `visible`일 때만 `true`. `false`면 게시본은 저장됐지만 방문자에게는 보이지 않으며, 응답 `message`가 그 사실을 알린다("성공" 문구로 덮지 않는다).
- **projectData 정제:** GrapesJS 0.23.x가 프레임마다 붙이는 `component.head`(`{"type":"head"}`)·`component.docEl`(`{"tagName":"html"}`)과 페이지 `type:"main"`은 정해진 빈 모양일 때만 보존한다. 그 밖의 `head`/`docEl` 내용, 트리 안의 `type=head`/`tagName=html`, `script`·`on*`·`javascript:`는 계속 400.
- **상대경로 URL**(`/api/...`, `/academies/...`)은 `img src`/`a href`에서 보존된다. 스킴이 있는 위험 URL은 계속 차단.
- **공개 렌더:** 게시본 HTML/CSS는 공개 페이지에서 Shadow DOM으로 격리해 그린다(P0 사이트 CSS와 서로 영향 없음).

## BuildIt Wiki 학교 프린트·문제 모델

### PDF 원본 업로드 (2026-11-11)

- 제작·검수 MD는 선택이다. Weekly 등록 시 `productionVerification`을 생략하거나 null/빈 문자열/공백만 보내면 문제지·해설지만 저장한다. 이 경우 검수 파일명·본문·hash는 빈 값이며 검수 보기/다운로드는 404로 처리한다. 내용이 있는 MD는 원래 파일명과 본문을 보존한다. MCP `register_weekly_exam_draft`의 `production_verification_md`도 생략할 수 있다.
- **중요한 Wiki 저장은 사용자 확인 뒤에만 (2026-11-19, MCP server version 9)**: `save_final`·`save_jikbo`·`register_weekly_exam_draft`는 `confirm_token` 없이 부르면 **저장하지 않고** `{saved:false, status:"needs_confirmation", summary, confirm_token, message}`를 돌려준다. AI는 summary(학교·학년·연도·학기·시험·종류·제목·분량)를 사용자에게 보여 주고, 동의하면 **같은 입력값 + `confirm_token`**으로 다시 부른다. 토큰은 서버에 저장하지 않는 HMAC(도구 이름·입력 전체·만료, 키 = `BUILDIT_MCP_API_KEY`)이며 30분 유효, 입력이 하나라도 바뀌거나 다른 도구에 쓰면 거절한다. `save_generated_test`(생성 문항 자동 저장)·`save_generated_questions`·`save_class_insights`(사용자가 저장을 명시적으로 요청할 때만 호출)는 그대로다.

- 학교 프린트 `POST /problem-generator/wiki/api/exam-materials`: `core_type=school_print`, `material_type=SCHOOL_PRINT`와 PDF `original`만으로 저장한다. `html_text`·JSON은 선택이다. 30MB 제한과 `%PDF-` signature를 검사하고, MIME이 생략된 PDF도 `application/pdf`로 원본 바이트를 반환한다. HTML/HTM 원본 업로드도 유지한다.
- 주간 실전 모의고사의 `POST …/weekly-exams/draft` 및 `PUT …/weekly-exams/{id}/artifacts`: `studentPaper`·`answerExplanation`은 기존 HTML 문자열 또는 `data:application/pdf;base64,` 원본 envelope를 받는다. PDF는 바이너리로 검증하며 파일당 30MB 이하만 허용한다. 파일명은 기존 `studentPaperName`·`answerExplanationName`으로 전달한다. `productionVerification`은 기존 MD/TXT를 유지한다.
- 문제지·해설지의 보기 및 `/download`는 PDF envelope를 디코딩해 원본 바이트·`application/pdf`·`.pdf` 파일명으로 반환한다. HTML은 기존 정제 원본·`text/html` 계약을 유지한다. 두 형식을 같은 세트에서 섞거나 교체할 수 있다. 운영자 인증, Context snapshot, DRAFT/FINAL 정책은 유지한다.
- 저장 스키마는 바꾸지 않는다. 기존 TEXT artifact 컬럼에 검증된 PDF envelope를 저장하며 목록/공개 metadata에 본문을 포함하지 않는다. FINAL 교체는 이전 버전을 보존하고 기존 물리 상태 `REVIEW`(표시 DRAFT)로 새 버전을 생성한다.

- `POST /problem-generator/wiki/api/questions/generate`, `.../questions/transform`: 문제 화면이 선택한 OpenRouter provider/model을 명시한다. 기본은 `google/gemini-3.7-flash`이며 명시적 선택은 실패 시 무료 모델로 fallback하지 않는다. 응답의 실제 `provider`/`model`을 UI에 표시한다.
- `POST /problem-generator/wiki/api/school-prints/reconstruct`: 브라우저 Tesseract/PDF 텍스트 레이어로 1차 추출한 페이지별 `ocr_text`와 각 원본 `image_data_url`을 함께 받아 Gemini Flash(`google/gemini-3.7-flash`, 실패 시 OpenAI Luna)로 실제 편집 가능한 `html`과 `canonicalJson`을 반환한다. `canonicalJson`은 source/page linkage, 페이지별 `extractedText`, `editedHtml`, `restorationStatus`, `restorationVersion`을 보존한다. 2차 실패 시 프론트는 API 오류를 받아 이미 확보한 1차 텍스트를 편집 HTML로 유지한다.
- `POST /problem-generator/wiki/api/school-prints/patch-html`: 현재 HTML/canonical JSON과 수정 지시를 받아 지적된 부분만 수정한다.

> 현재 프론트엔드는 Thymeleaf SSR 중심이지만, 향후 React 클라이언트와 Python 서버 연동을 고려해 이 문서를 **API 계약의 단일 기준 문서**로 유지한다.

## 0. 운영 규칙

### ✅ POST /problem-generator/wiki/api/passages/memory

- 목적: 외부 영어 지문을 문장별 영문·한국어 해석 쌍으로 변환한다.
- 현재 사용처: Wiki `학생 → 지문 암기`
- 인증/권한: 기존 Wiki 프록시 정책을 따른다.
- Request JSON: `source_text` (`api_key`는 이전 클라이언트 호환용으로 허용하지만 무시)
- Response JSON: `title`, `sentences[{english,korean}]`, `provider`, `model`
- 실패: 빈 지문 `400`, AI 호출 실패 `502/503/504`. 무료 모델 fallback은 하지 않는다.

### ✅ POST /problem-generator/wiki/api/passages/analysis

- 목적: 6페이지형 지문 분석 데이터와 내용일치 T/F 10문항을 생성한다.
- 현재 사용처: Wiki `만들기 → 지문 정리 + 내용일치 문제`
- 인증/권한: 기존 Wiki 프록시 정책을 따른다.
- Request JSON: `source_text` (`api_key`는 이전 클라이언트 호환용으로 허용하지만 무시)
- Response JSON: `title`, `topic`, `mainIdea`, `summary`, `sentences[{slashed,directTranslation,translation,grammarGuide}]`, `tfQuestions[{language,statement,answer}]`, `provider`, `model`
- 검증: T/F가 정확히 10개가 아니면 `502`로 재시도를 요청한다.

### BuildIt Wiki AI 공통 정책

- **중국 모델 미사용(2026-12-17 원장 결정)**: 운영 경로는 중국 모델(Qwen·GLM 등)과 출처를 알 수 없는 모델(`openrouter/free` 자동 배정, stealth 모델)을 부르지 않는다. `training/`의 오픈소스 학습·평가 스크립트는 오프라인 연구용이며 운영 경로가 아니다.
- 글 생성 기본 체인(`provider=auto`): OpenAI Luna(`gpt-6-luna`, `OPENAI_API_KEY`) → 실패·키 없음이면 Gemini Flash(`google/gemini-3.7-flash`, OpenRouter, `OPENROUTER_API_KEY`) 1회.
- 사진 읽기(`generate_multimodal`): Gemini Flash(OpenRouter) → 실패 시 OpenAI Luna. 요청의 `model`이 허용 제작사(google·openai·anthropic·meta-llama·mistralai·x-ai·microsoft·nvidia·cohere·amazon) 밖이면 Gemini Flash로 바꾼다.
- 예전 선택 키 `qwen`·`ox-alpha`·`openrouter-free`는 화면·저장값 호환을 위해 받되 모두 기본 체인으로 간다. 응답의 실제 `provider`/`model`로 확인할 수 있다.
- `openrouter:<model>` 명시 선택은 허용 제작사 모델만 그대로 쓰고(실패 시 fallback 없음), 그 밖의 모델은 기본 체인으로 돌린다. `gemini`는 직접 Gemini 키(`GEMINI_API_KEY`)를 쓴다.
- Question Wiki 변형 응답의 `generationMode` 값은 `SERVER_AI`다(예전 `QWEN_3_7_FLASH` 대체).
- 요청의 `api_key`/`openrouter_api_key` 레거시 필드는 호환을 위해 허용하되 인증에 사용하지 않는다. 키는 응답·로그에 포함하지 않는다.
- AI 응답은 가능한 모든 endpoint에서 실제 응답의 `provider`와 `model`을 그대로 반환한다.
- GPT-5.6 Luna는 향후 변형문제 제작·중요 검수 확장 지점이며 현재 구매나 연결을 요구하지 않는다.

### 문서화 대상

다음 변경이 있으면 코드 변경과 같은 커밋/작업 단위에서 이 문서를 함께 수정한다.

- Controller endpoint 추가/삭제/변경
- HTTP method 또는 URL path 변경
- path/query parameter 변경
- form field 또는 request body 구조 변경
- response body, redirect 경로, status code 변경
- 에러 응답 형식 변경
- Thymeleaf SSR 전용 endpoint라도 React/Python에서 호출할 가능성이 있는 계약 변경

### 작성 형식

각 endpoint는 가능한 한 아래 형식을 따른다.

```md
### 상태마커 METHOD /path

- 목적:
- 현재 사용처:
  - Thymeleaf SSR / JavaScript fetch / 내부 호출 / 향후 예정 중 선택
- 향후 사용 가능성:
  - React client / Python server / 없음 중 선택
- 인증/권한:
- Request:
  - Path parameters:
  - Query parameters:
  - Form fields 또는 JSON body:
- Response:
  - 성공:
  - 실패:
- Redirect:
- 관련 문서:
```

### 상태 마커

- ✅ 구현됨: 실제 코드에 존재하고 현재 동작하는 endpoint
- ⚠️ 부분 구현: endpoint는 있으나 인증, 검증, 응답 형식 등 보완이 필요한 상태
- 🚧 예정: 문서상 계획만 있고 아직 코드가 없는 상태

### 수정하지 않는 경우

API 계약 변경이 없는 작업은 최종 보고에 다음처럼 명시한다.

```text
API.md: endpoint/request/response/redirect 변경 없음 → 수정 없음
```

## 1. 공통 계약

### 이미지 업로드/서빙 포맷

모든 이미지 업로드 경로는 `ImageSanitizer.sanitize`를 거친다. 무검증 통과는 없다.

| 입력 | 저장 포맷 | 저장 키 확장자 | 서빙 Content-Type |
|---|---|---|---|
| 애니메이션 GIF (프레임 2장 이상) | GIF, **프레임·지연·반복 보존** (재인코딩) | `.gif` | `image/gif` |
| 애니메이션 WebP (VP8X ANIM) | WebP, **픽셀 원본 그대로** (검증 + 메타데이터 제거) | `.webp` | `image/webp` |
| 그 외 (JPEG/PNG/정지 GIF/정지 WebP/HEIC 등) | JPEG (품질 0.82) | `.jpg` | `image/jpeg` |

- **Content-Type은 추측하지 않는다.** Content-Type 컬럼이 있는 곳(`community_images`,
  `academy_blog_sources`)은 그 값을, 없는 곳(Source·Academy 로고/커버·히어로)은 저장 키의 확장자를
  쓴다(`ImageSanitizer.contentTypeForStorageKey`).
- 기존 JPEG 오브젝트는 backfill하지 않는다. 확장자 없는 레거시 키는 JPEG로 판정돼 그대로 서빙된다.
- ffmpeg가 만드는 영상 썸네일과 PDF 페이지는 항상 JPEG다(위 정책 대상 아님).
- Claude Vision에 보내는 media type도 원본 파일명이 아니라 저장 키로 판정한다
  (`VisionMediaType.forStorageKey`).

#### 재인코딩 경로 (GIF / JPEG)

- 최장변 1600px(`ImageSanitizer.MAX_DIMENSION`)로 축소한다.
- 재인코딩 자체가 악성 페이로드와 EXIF를 떨궈내는 방어선이다.
- 애니메이션 GIF는 프레임 300장, 논리 화면 4천만 픽셀, 출력 20MB 상한을 넘으면 **거부**한다.
  잘린(trailer 없는) GIF도 거부한다 — 관대하게 읽으면 프레임이 조용히 사라진다.

#### 애니메이션 WebP만 재인코딩하지 않는 이유 (`AnimatedWebp`)

WebP 인코더가 없다. JDK ImageIO에도, 이 환경의 ffmpeg에도 없다(`--enable-libwebp` 미포함이라
네이티브 디코더가 ANIM/ANMF를 처리하지 못한다). 인코더 없이 가능한 유일한 대안인 GIF 변환은 같은
애니메이션을 **2.8배**로 불린다(측정: 380KB → 1.06MB). WebP를 쓰는 이유가 용량이므로 채택하지 않았다.

대신 **픽셀 데이터(VP8/VP8L/ALPH)는 원본 바이트 그대로 두고** 다음을 수행한다.

1. 구조 검증 — 청크 워크가 파일 끝에 정확히 맞아떨어지는지(잘린 파일 거부)
2. 용량 예산 — 20MB / 프레임 1500장 / 캔버스 4천만 픽셀 초과 시 거부
3. **컨테이너와 디코더의 프레임 수 일치 확인** — 프레임이 조용히 유실된 파일 거부
4. `EXIF`/`XMP `/`ICCP` 청크 제거 + VP8X 플래그 정리 — 사진의 GPS 좌표가 공개 페이지로 새는 것 방지

**픽셀은 디코딩하지 않는다.** 두 방식을 시도했다가 모두 걷어냈다.

- **전수 디코딩** — 469프레임(629x452, 13MB) 파일에서 **15.6초 / 힙 301MB**. 업로드 요청 안에서
  감당할 수 없고, 큰 움짤 몇 개로 요청 스레드를 묶는 DoS가 된다.
- **표본(첫·마지막) 디코딩** — 값어치가 없었다. **우리 디코더가 브라우저보다 약하다.** 실제 파일에서
  `ALPH`(알파) 프레임 28개 중 10개가 `ArrayIndexOutOfBoundsException: Coordinate out of bounds!`로
  깨졌는데, 컨테이너상 캔버스를 벗어나지 않는 정상 프레임이었고 브라우저는 정상 재생했다
  (TwelveMonkeys 3.11.0·3.12.0 동일). 이걸로 판정하면 **멀쩡한 움짤 업로드가 막힌다** — 실제로 막혔다.
  반대로 페이로드가 쓰레기여도 리더는 캔버스 크기 이미지를 그냥 돌려주므로 "디코딩되니까 정상"이라는
  보증도 못 준다.

재인코딩이 아니라 원본 바이트를 그대로 저장하므로, 확인용 디코더가 실제 렌더러보다 엄격할 이유가 없다.
현재 방식은 같은 파일에서 **87ms**다.

> 프레임 상한이 1500인 이유: 실제 움짤은 프레임이 많다(위 테스트 파일이 469프레임 = 15초 클립).
> 검증 비용이 프레임 수에 비례하지 않으므로 실질 상한은 20MB 쪽이다.

**보장하지 않는 것** (재인코딩 경로와의 차이 — 리뷰 시 이 차이를 인지할 것):

- 픽셀 스트림에 심어진 페이로드를 떨궈내지 못한다. 재인코딩만이 그걸 한다.
- 픽셀 내용의 무결성도 보장하지 않는다 — VP8은 오류 내성 코덱이라 페이로드가 수천 바이트 손상돼도
  예외 없이 "깨진 그림"으로 디코딩된다(실측).
- 프레임이 실제로 그려지는지도 보장하지 않는다 — 픽셀을 디코딩하지 않는다(위 참고).
- 최장변 1600px 축소가 걸리지 않는다. 그래서 `AnimatedWebp.MAX_BYTES`(20MB)로 직접 묶는다.

> 정지 WebP는 현행대로 JPEG로 재인코딩된다. WebP가 JPEG보다 작으므로 정지 이미지도 WebP로
> 저장하는 것이 용량상 유리하지만, 그건 모든 이미지에 영향을 주는 별도 범위라 분리한다.

### 인증/인가

- 인증 방식: JWT(HS256) HTTP-only Cookie.
- 로그인 성공 시 `POST /api/auth/login`이 access token cookie를 내려준다.
- SSR view route와 정적 리소스는 대부분 public shell이다. 실제 데이터 API는 SecurityConfig에서 보호한다.
- 예외: `/conversation/chat`, `/conversation/chat.html`은 ADMIN/TUTOR 전용이다. 인증된 STUDENT가 직접 접근하면 `/stdt_dashboard`로 302 redirect된다.
- Public API:
  - `POST /api/auth/login`
  - `POST /api/auth/logout`
  - `POST /api/auth/password-reset/request`
  - `POST /api/auth/password-reset/confirm`
  - `POST /api/users/students`
  - `GET /api/subjects`
- Admin API:
  - `/api/admin/**`는 `ROLE_ADMIN` 필요.
- Archived alias:
  - 정확히 `/archived` 또는 `/archived/**`만 기존 화면/API를 복사하지 않고 원래 target path로
    단일 `REQUEST`에서 정규화하는 보존 라우트다. servlet forward는 사용하지 않는다.
  - 기본 설정은 `app.archived.enabled=true`, `app.archived.require-admin=true`이며 ADMIN만 접근 가능하다.
  - 예: `GET /archived/conversation/dashboard` → `GET /conversation/dashboard`, `POST /archived/api/conversations` → `POST /api/conversations`.
  - archive gate와 target 인가/소유권/validation은 AND로 합성된다. archive ADMIN이라도 target이
    TUTOR 전용이면 403이며, mutating `/archived/api/**`도 canonical `/api/**` Origin/Referer 검사를 받는다.
  - `/archived`와 `/archived/`는 `/old-home` target이며, 중첩 alias·ambiguous encoded 첫 segment·
    semicolon/matrix 첫 segment는 400이다. `enabled=false`는 downstream 검사 전에 404다.
  - 보안 보장은 현재 하나의 catch-all `SecurityFilterChain`을 전제로 한다.
  - 상세 정책은 [ARCHIVED_FEATURES.md](ARCHIVED_FEATURES.md)를 따른다.
- Tutor API:
  - `/api/tutor/**`는 `ROLE_TUTOR` 필요. `/api/tutor/conversations/**`는 추가로 강사 본인 소유 기록만 허용한다(Admin도 제외).
- 그 외 `/api/**`는 인증 필요.
- Admin 임퍼소네이트:
  - 일부 학생/자료 API는 `targetStudentId` 또는 `targetUserId` query/form field를 받는다.
  - `AuthenticatedUserResolver`가 ADMIN이면 target 값을 허용하고, STUDENT면 자기 자원으로 고정하거나 403 처리한다.

### 공통 실패 응답

`GlobalExceptionHandler` 기준 현재 공통 실패 응답은 다음과 같다.

| 상황 | HTTP | Body |
|------|------|------|
| 인증 없음/만료 | 401 | Spring Security 기본 body 없음 |
| 권한/IDOR 차단 | 403 | `text/plain` 에러 메시지 |
| `IllegalArgumentException` | 400 | `text/plain` 에러 메시지 |
| `RejectedFilesException` | 400 | `{ "message": "업로드 파일 중 일부가 거부되었습니다.", "rejectedFiles": [{ "fileName": string, "reason": string }] }` |
| `SourceProcessingNotCompleteException` | 409 | `{ "message": string, "pendingSources": [{ "sourceId": number, "fileName": string, "status": "PENDING"|"ANALYZING"|"PENDING_REVIEW"|"COMPLETED"|"FAILED" }] }` |
| 파일 preview/download IO 실패 | 404 | body 없음 |

### 404 Page Redirect

- `GET`/`HEAD /error`에서 `RequestDispatcher.ERROR_STATUS_CODE == 404`이고 원 요청 URI가 일반 화면 route이면 `/home`으로 302 redirect한다.
- 일반 화면 route 제외 대상: `/api/**`, `/css/`, `/js/`, `/img/`, `/swagger-ui/`, `/v3/api-docs/`, `/actuator/`, `/favicon.ico`, `/robots.txt`, `/sitemap.xml`, 마지막 path segment에 파일 확장자가 있는 URI.
- 위 조건을 만족하지 않는 error 요청은 원 HTTP status를 body 없이 반환한다. 예: API/static/file-extension/non-GET 404는 404 유지.

### 주요 ENUM

- `Role`: `STUDENT`, `ADMIN`, `TUTOR`
- `ContentKind`: `GENERAL`, `EXAM_BLANK`, `EXAM_GRADED`, `UNCLASSIFIED`
- `ProcessingStatus`: `PENDING`, `ANALYZING`, `PENDING_REVIEW`, `COMPLETED`, `FAILED`
- `ExamType`: `MIDTERM`, `FINAL`, `MOCK`, `OTHER`
- `QuestionType`: `MULTIPLE_CHOICE`, `SHORT_ANSWER`
- `AcademyStatus`: `DRAFT`, `PUBLISHED`
- `TargetGroup`: `ELEMENTARY`, `MIDDLE`, `HIGH`, `UNIVERSITY`, `ADULT`
- `LessonType`: `SUBSCRIPTION`, `SHORT_TERM`
- `PriceUnit`: `MONTH`, `COURSE`, `NEGOTIABLE`
- `ScheduleType`: `WEEKLY`, `PERIOD`, `CONSULTATION`
- `LessonStatus`: `DRAFT`, `PUBLISHED`, `HIDDEN`
- `LessonWeekday`: `MONDAY`, `TUESDAY`, `WEDNESDAY`, `THURSDAY`, `FRIDAY`, `SATURDAY`, `SUNDAY`
- `LearningMaterialStatus`: `ASSIGNED`, `COMPLETED`
- `SourceType`: `STUDENT_MATERIAL`, `HOMEWORK_PROBLEM`, `HOMEWORK_ANSWER`, `TUTOR_MATERIAL`, `HOMEWORK_FEEDBACK` (V11 추가 — 강사 피드백 PDF용, PR2에서 엔티티·엔드포인트 구현 완료), `WRONG_NOTE` (V904 — 오답노트 수동 업로드), `CONSULTATION` (V911 — 강사/Admin 상담 피드백 자료)
- `LessonApplicationStatus`: `APPROVED`, `CANCELED`

## CHOONGGI public vlog (2026-09)

- `GET /choonggi`: Vlog-first home with confirmed Sep 25 journey, Sep 30 tournament status and Season 1 journal.
- `GET /choonggi/vlog`: Season 1 episode index.
- `GET /choonggi/vlog/{slug}`: Episode placeholder/detail; unknown slugs return 404.
- `GET /choonggi/gamer`, `/choonggi/india`, `/choonggi/about`: public, read-only journal pages.
- No API or database is added. Unconfirmed facts remain `---`, `TBA` or `RESULT PENDING`.
- Canonical root: `https://feel2real.co.kr/choonggi`.

## 2. SSR View Routes

`WebMvcConfig`가 template view를 직접 매핑한다. 대부분 public이며, 페이지 진입 후 JS가 API 인증 상태를 확인한다. AI Chat 화면만 SecurityConfig에서 ADMIN/TUTOR 전용으로 보호한다.

| Route | View template | 현재 사용처 |
|-------|---------------|-------------|
| `/` | `public/landing` | ✅ **Build It** 브랜드 랜딩(2026-08 개편, 시안 `docs/archive/archived_html/홈피개선.html`). Hero → Build It Web / Shorts / Report / Wiki → 문의 순의 스크롤 연출 페이지. `LandingPageController`가 주입하는 SSR 모델은 `academyShortsVideo`(=`ACADEMY_SHORTS_DEMO` 슬롯, Build It Web 섹션 영상) 하나뿐이다 — 공개+managed asset이면 공개 proxy stream, 번들이면 정적 mp4, 숨김이면 media element 대신 준비 중 프레임을 렌더한다. Wiki 섹션 3단계 중 `기출 분석`/`변형문제 생성`은 번들 정적 mp4(`digital_twin_ex.mp4` / `how2use_digitaltwin.mp4`)를 직접 참조하고, `학교별 Wiki`는 영상 없이 mock 대시보드다. 개편으로 구 랜딩의 실시간 빌더 미리보기·베타 의견 폼·후기 캐러셀은 제거됐다(`betaCarousel` 미주입). 브랜드 표기는 nav·footer 모두 Build It 워드마크이며 F2R 로고는 쓰지 않는다 — footer는 공용 fragment의 `publicFooterBuildIt` 변형을 쓴다(본문·사업자 정보는 `publicFooterBranded(buildIt)` 하나를 `/home`과 공유). 사용설명서(`/manual/index.html`)는 같은 탭으로 이동하며 매뉴얼 좌상단 `.manual-back`으로 돌아온다. |
| `/old-home` | `public/home` | 옛 F2R 메인 랜딩(학생 대상) 보존 주소(2026-11-09). sitemap 제외·`X-Robots-Tag: noindex`. 사이트 안 링크·이동은 모두 `/`로 간다. |
| `/home` | 301 → `/` | 2026-11-09부터 메인으로 영구 이동(쿼리 유지). Search Console 표준 URL 중복 해소. |
| `/academy` | `home` | 디지털 학원 창업 플랫폼 랜딩 (강사/창업 대상, 구 `/home`). 우측 상단 [로그인] 버튼은 공통 로그인 모달을 연다. |
| `/eduholic` | — (301) | 구 학생 랜딩 URL. `/home`으로 **301 영구 리다이렉트** (북마크/외부 링크 보존) |
| `/login`, `/login.html` | redirect | 일반 로그인 페이지는 제거됨. 직접 접근 시 `/home`으로 302 redirect. 로그인은 공통 모달에서 `/api/auth/login` 호출. |
| `/register`, `/register.html` | `register` | 학생/강사 통합 회원가입. `?role=tutor`면 강사 탭 기본 선택 |
| `/signin/reset/password` | `auth/password_reset_request` | 계정 찾기/비밀번호 재설정 페이지. 이메일로 아이디 목록 조회, 아이디+이메일로 임시 비밀번호 재설정 |
| `/account/password-change` | `auth/password_change_required` | 임시 비밀번호로 로그인한 회원의 새 비밀번호 설정(변경 전에는 다른 화면·API 차단) |
| `/signin/reset/password/confirm` | `auth/password_reset_confirm` | reset token 기반 새 비밀번호 설정 페이지 |
| `/dashboard`, `/dashboard.html`, `/stdt_dashboard`, `/stdt_dashboard.html` | `stdt_dashboard` | 학생 대시보드 / Admin 임퍼소네이트 진입 |
| `/tutor/academy` | `tutor_academy` | ✅ 강사 Academy 관리. **수업 상품 섹션은 LMS로 이관됨** — 강좌 등록·수정·삭제 진입이 여기에 없다. 대신 ①`온라인 LMS` 카드의 `LMS로 이동`(→ `/lms/{handle}`, **handle 없으면 카드 자체가 렌더되지 않는다**) ②`수업 운영` 목록(수업명 링크 → `/tutor/lesson/{id}` 신청·수강생 관리)만 남는다. 기존 Academy의 `Academy 수정`은 `/builder`로 이동 |
| `/tutor/academy/lessons/editor` | `tutor/lesson_product_editor` | ✅ 수업 상품 생성·수정 전용 편집기. `?new=true`는 신규 draft를 추가하고 `?lessonId={id}`는 해당 수업을 활성화한다. `LessonProductEditorPageController`가 JWT principal과 `TUTOR` role을 확인하며, 비로그인·학생·ADMIN은 렌더하지 않고 랜딩(`/`)으로 리다이렉트한다(`/builder`와 동일 규칙) |
| `/tutor/lesson/{lessonId}` | `tutor/tutor_lesson_detail` | ✅ 강사용 수업 운영 상세. 수업 정보, 신청/수강생, 커뮤니티 진입을 유지하고 수정은 전용 편집기로 이동 |
| `/tutor/academy/setup` | `tutor_academy_setup` | ✅ Academy 생성/데이터 편집(임시). 공개주소(handle) 수정 가능. 저장 성공 후 `/tutor/academy`로 이동 |
| `/builder` | `tutor/academy_builder` | ✅ 학원빌더. 기존 Academy 초기값은 Thymeleaf SSR로 주입하며 canvas는 iframe 없이 공개 페이지 모양 DOM을 직접 표시. 기존 Academy는 학원명/소개/상세 소개/커리큘럼 통합 제목 inline 편집을 지원하고, 신규 발행 전 데이터·로고 data URL preview·섹션 표시 변경은 sessionStorage preview/pending payload 사용 |
| `/academies` | — | 301 → `/` (공개 학원 목록은 2026-12-27에 내림. 학원별 주소는 유지) |
| `/academies/{slug}` | `academy_public` | ✅ 공개 Academy 페이지 |
| `/academies/{slug}/preview` | `public/academy_layout_preview` | ✅ Academy Builder 레이아웃 기반 공개 렌더(SSR, Phase 3). `resolveLayoutSchema` block을 order대로 렌더 |
| `/community` | `public/community` | ✅ 전체 공개 커뮤니티 목록(읽기 anyopen, 글쓰기/추천 로그인). 목록은 `scope=community`(기본) — F2R 게시판(FREE/QNA/SUBJECT)만 |
| `/community/posts/{postId}` | `public/community_post` | ✅ 공개 커뮤니티 글 상세 + 댓글. wiki 게시판 글 상세도 이 화면 재사용 |
| `/community/posts/new` | `public/community_new` | ✅ F2R 커뮤니티(`/community`) 글 작성/수정. (구 `?board=`/`?return=` wiki 진입은 폐기 — Wiki는 전용 화면 사용) |
| `/wiki`, `/wiki/originals`, `/wiki/analysis`, `/wiki/archive` | `public/wiki`, `public/wiki_originals`, `public/wiki_analysis`, `public/wiki_archive` | ✅ **`WikiPageController`**(`@Controller` — `Cache-Control: private, no-store` 목적만, role 로직 없음). 자료 업로드 진입점(`＋ 원본 업로드`/`＋ 분석 자료 업로드` 버튼 + `#wikiUploadModal` 모달 + `wiki_admin_upload.js`)은 **`fragments/_wiki_admin_upload :: modal` 로 principal 무관하게 항상 렌더** — "UI 표시 ≠ 권한 부여". 버튼 클릭 시 `wiki_admin_upload.js` 가 `GET /api/auth/me` 로 상태 확인(비로그인→로그인 안내, 비ADMIN→"관리자만" 안내, ADMIN→모달). 현재 학년 탭 기본값, 성공 시 새로고침 없이 해당 목록만 재조회(`window.wikiHub` / `window.wikiListReload`). **최종 권한은 `POST /api/admin/wiki/{originals,analysis-materials}` 의 `/api/admin/**` → ROLE_ADMIN** (frontend 판단 아님). 기존 wikioriginal/wikianalysis 도메인만 사용(analyzes 미사용, 새 저장소 없음). 상단 헤더 `BuildIt 홈`(→ `/`, Wiki 내부 `← BuildIt Wiki로 돌아가기`→`/wiki` 와 별개). 목록 데이터는 JS. 게시판 화면(/wiki/board/**, /wiki/posts/**)은 view-controller 유지 |
| `/wiki/board/{boardKey}` | `public/wiki_board` | ✅ Wiki 게시판별 목록. `boardKey` = `review`(시험 후기) / `variant`(변형문제) / `share`(자료 공유·요청). `/api/open-community/posts?scope=wiki` 재사용 |
| `/wiki/board/{boardKey}/new` | `public/wiki_post_new` | ✅ Wiki 전용 글 작성/수정(`?edit={id}`). 게시판은 URL로 고정, variant/share만 문서 첨부. 저장 후 `/wiki/posts/{id}`. `/home`·`/community`로 이동하지 않음 |
| `/wiki/posts/{postId}` | `public/wiki_post` | ✅ Wiki 전용 글 상세. 본문 + 첨부 다운로드/추가/삭제 + 답변. "← BuildIt Wiki로 돌아가기" → `/wiki`. 비-wiki 게시판 글이면 `/community/posts/{id}` 안내 |
| `/admin/wiki-originals` | `admin/wiki_originals` | ✅ (ADMIN) 모의고사 자료(문제지·정답지·해설·구문독해) 등록/수정/공개전환/삭제 + 회차(연도·월) 관리(메인 지정·공개 전환). 셸은 permitAll, `/api/admin/wiki/{originals,rounds}*` 가 ADMIN 게이트 |
| `/admin/wiki-analysis` | `admin/wiki_analysis` | ✅ (ADMIN) 분석 자료 문서(PDF/HWP/HWPX/DOCX 등) 관리. `/api/admin/wiki/analysis-materials*` ADMIN 게이트 |
| `/lessons` | `lesson_search` | ✅ 학생용 수업 검색 페이지 |
| `/tutor/lessons/{lessonId}/students` | `tutor/lesson_students` | ✅ 강사용 수업별 신청자 목록 |
| `/tutor/conversation_dashboard` | `tutor/tutor_conversation_dashboard` | ✅ 강사 소유 대화 기록 목록. 학생 `/stdt_dashboard`처럼 카드 생성/열기/이름변경/삭제만 담당하며, 생성/열기는 상세 화면으로 이동 |
| `/tutor/conversation/dashboard?id={id}` | `tutor/tutor_conversation_detail` | ✅ 강사 소유 conversation 상세 대시보드. 학생 `/conversation/dashboard?id={id}`처럼 자료 카드/현황 카드 중심이며 AI Chat은 별도 화면으로 이동 |
| `/tutor/conversation/materials?id={id}` | `tutor/tutor_conversation_materials` | ✅ 강사 소유 자료 모음. 학생 materials 사이드바 슬롯 중 `종합 현황판/시험지 대시보드/학습자료 대시보드/학교 자료 모음/AI Chat`만 유지 |
| `/tutor/conversation/chat?id={id}` | `tutor/tutor_conversation_chat` | ✅ 강사 소유 AI Chat. 학생 `/conversation/chat?id={id}`의 파일 패널 + 채팅 패널 레이아웃을 tutor API context로 재사용 |
| `/tutor/conversations/{id}` | redirect | ✅ 강사 기록 legacy deep link. `/tutor/conversation/dashboard?id={id}`로 302 redirect |
| `/my/profile` | `my_profile` | ✅ 내 정보 수정/회원탈퇴. ADMIN 접근 시 `/home`으로 redirect |
| `/tutor_dashboard`, `/tutor_dashboard.html` | `tutor_dashboard` | ⚠️ legacy/잔존 페이지. 신규 강사 플로우는 `/tutor/academy` 사용 |
| `/conversation/chat`, `/conversation/chat.html` | `conversation_chat` | AI Chat. ADMIN/TUTOR 전용(사이드바도 role 노출), STUDENT 직접 접근 시 `/stdt_dashboard`로 302 redirect. `?id=`가 있으면 학생 소유 대화 guard를 먼저 통과해야 함 |
| `/conversation/dashboard`, `/conversation/dashboard.html` | `conversation_dashboard` | 종합 현황판(사이드바 1번). `ConversationPageController`가 mainTitle 주입. 제목 inline 편집(PATCH) 제공. `?id=`는 학생 소유 대화 guard 적용 |
| `/conversation/exam-materials`, `/conversation/exam-materials.html` | `conversation_materials` | 시험지 대시보드(2번). `ConversationMaterialsPageController` — 학생 업로드 EXAM_* 필터. `?id=`는 학생 소유 대화 guard 적용 |
| `/conversation/study-materials`, `/conversation/study-materials.html` | `conversation_materials` | 학습자료 대시보드(3번). 학생 업로드 GENERAL 필터. `?id=`는 학생 소유 대화 guard 적용 |
| `/conversation/materials`, `/conversation/materials.html` | `conversation_materials` | 학교 자료 모음(4번). 학생 업로드 전체(union). `ConversationMaterialsPageController`. `?id=`는 학생 소유 대화 guard 적용 |
| `/conversation/tutor-materials`, `/conversation/tutor-materials.html` | `conversation_tutor_materials` | 시험대비 자료(5번). 강사 업로드 참고자료(TUTOR_MATERIAL) 열람/업로드. `?id=`는 학생 소유 대화 guard 적용 |
| `/conversation/homework`, `/conversation/homework.html` | `conversation_homework` | 숙제 및 피드백(6번). 강사 숙제 부여 + 학생 제출. 피드백은 placeholder. `?id=`는 학생 소유 대화 guard 적용 |
| `/conversation/review`, `/conversation/review.html` | `conversation_review` | 오답 노트(7번). EXAM_GRADED 기반 오답만(숙제 부여 섹션은 6번으로 이관). `?id=`는 학생 소유 대화 guard 적용 |
| `/conversation/report`, `/conversation/report.html` | `conversation_report` | 대화 리포트. 라우트·페이지 유지하되 신규 사이드바에는 미노출(성취도는 종합 현황판 카드에 포함). `?id=`는 학생 소유 대화 guard 적용 |
| `/exam_review`, `/exam_review.html` | `exam_review` | 채점된 시험지 검증 |
| `/admin/login`, `/admin/login.html` | `admin/login` | Admin 로그인 |
| `/admin/dashboard`, `/admin/dashboard.html` | `admin/dashboard` | ⚠️ 일부 legacy 호출 포함 |
| `/admin/students`, `/admin/students.html` | `admin/students` | Admin 학생 목록 |
| `/admin/landing` | `admin/landing` | ✅ 랜딩 관리. 고정 영상 3슬롯 미리보기·교체·공개/숨김 + 베타 의견 모더레이션(승인/숨김/뱃지)을 한 화면에서 처리한다. 화면 route부터 `ROLE_ADMIN` 필요(비인증 401, STUDENT/TUTOR 403). |

### 2.1 학원 온라인 LMS (`/lms/{handle}/**`)

> 설계·결정 배경은 [academy-lms-design.md](academy-lms-design.md). 1단계는 **데이터 MOCK, 인증·권한 진짜**인
> clickable prototype이라 신규 REST API·Flyway 변경이 0이다.

**URL 두 형태 — 정본은 로컬 형태 하나다.**

| 환경 | 사용자에게 보이는 URL | 학원 식별 |
|---|---|---|
| prd | `{handle}.feel2real.co.kr/lms/{feature}` | Host 서브도메인 |
| local/apex | `/lms/{handle}/{feature}` | 경로 1번째 세그먼트 |

`SubdomainAcademyFilter`가 서브도메인 요청을 **인가 이전에** `HttpServletRequestWrapper`로 로컬 형태로
정규화한다(301도 forward도 아니다 — forward를 쓰면 시큐리티 체인 나머지가 실행되지 않아 인증·인가가
통째로 우회된다). 따라서 `SecurityConfig` 매처와 컨트롤러 매핑은 아래 로컬 형태 **한 벌만** 존재한다.
식별자는 `slug`가 아니라 `handle`이며(slug는 한글 허용이라 서브도메인 불가), handle이 없는 Academy는
LMS 주소가 성립하지 않는다(404).

| Route (정규화 형태) | View template | 인가 | 컨트롤러 · 가드 |
|---|---|---|---|
| `GET /lms/{handle}` | `lms/lms_courses` | permitAll | `AcademyLmsPageController` · `getPublishedEntityByHandle` → 미발행/미존재 404 |
| `GET /lms/{handle}/courses/{courseId}` | `lms/lms_course_detail` | permitAll | 〃 (`courseId`는 1단계에서 검증 없이 모델 통과 — 데이터가 MOCK) |
| `GET /lms/{handle}/cart` | `lms/lms_cart` | authenticated | 〃 (학생 포함) |
| `GET /lms/{handle}/checkout` | `lms/lms_checkout` | authenticated | 〃 |
| `GET /lms/{handle}/my` | `lms/lms_my` | authenticated | 〃 |
| `GET /lms/{handle}/lecture/{courseId}` | `lms/lms_lecture` | authenticated | 〃 |
| `GET /lms/{handle}/manage` | `lms/lms_manage` | `hasRole("TUTOR")` | `AcademyLmsManagePageController` · **slug owner 전용** — `requireOwnedAcademyByHandle`, 타 학원 TUTOR도 403, ADMIN 우회 없음 |
| `GET /lms/{handle}/contents` | `lms/lms_contents` | `hasRole("TUTOR")` | 〃 |
| `GET /lms/{handle}/review/{lessonId}` | `lms/lms_review` | `authenticated`(owner 또는 ACTIVE 수강 학생, `LmsLearnerAccessService`) | `LmsReviewPageController`(신규, `domain.lmscontent`). §2.1이 열거하는 8개 MOCK 화면과 별개다 — 재원생 복습영상 실 API 전용 화면이라 URL·id 공간을 분리했다(MOCK `courseId`와 실제 `LessonProduct.lessonId`가 섞이지 않게). `SecurityConfig`에 이 경로 전용 매처를 추가하지 않았다 — `/lms/**` fail-closed catch-all(아래 줄)이 이미 인증을 강제하고, owner/수강 판정은 컨트롤러가 한다. |

- 매처에 열거되지 않은 `/lms/**` 하위 경로는 **fail-closed**(최소 인증). catch-all이 `permitAll`이라 이 줄이 없으면 새어 나간다.
- 비로그인 + `Accept: text/html`로 인증 필요 화면에 접근하면 **302 `/`**(빈 401 대신). LMS 보호 화면은 로그인 상태 전용이고 로그아웃도 `/`로 가므로(`static/js/account_menu.js`) 비로그인 목적지를 `/`로 맞춘다. 그 외(예: `Accept: application/json`)와 LMS 밖 경로는 기존 **401** 계약 그대로다 — `SecurityConfig`의 `defaultAuthenticationEntryPointFor` 2분기.
- ⚠ 이건 페이지 404 정책(`PageNotFoundRedirectController` → `/home`)과 **다른 흐름**이다. 존재하지 않는 handle처럼 컨트롤러가 404를 던진 경우는 그쪽 정책을 타 `/home`으로 간다. 두 목적지 통일은 별도 이슈(#283)로 분리했다.
- 운영자 화면의 403 응답은 HTML 에러 페이지가 아니라 `GlobalExceptionHandler`(`@RestControllerAdvice`)의 평문 본문이다.
- 사이드바의 강좌관리·콘텐츠 관리 링크는 `lmsIsOwner`일 때만 렌더된다. **표시일 뿐 통제가 아니다.**
- `HandlePolicy.RESERVED`에 `lms`를 추가했다 — 플랫폼용 `lms.{base-domain}`을 학원이 선점하지 못하게 한다.

> `/academy` 행(위 표)은 이 LMS 경로와 무관하다. LMS는 `/academy`·`/academies` 어느 계열도 쓰지 않는다.

### 2.2 LMS 콘텐츠/수강권 API (Phase 1, 신규)

> 도메인 배경은 [DOMAIN.md § 학원 LMS 콘텐츠/수강권](DOMAIN.md). §2.1의 8개 화면(courses~contents)은
> 계속 MOCK이고, 이 절의 API만 `lms_contents`/`lms_enrollments` 실 DB를 쓴다.

**강사(운영자) — `/api/tutor/**`, hasRole("TUTOR"), handle owner는 서비스가 재검증**

| Route | 설명 |
|---|---|
| `GET /api/tutor/lms/{handle}/contents` | 강좌 선택 목록 + 등록된 콘텐츠 전체 |
| `POST /api/tutor/lms/{handle}/contents` (multipart) | 강좌 선택+메타데이터+영상 업로드를 한 번에 저장. 길이 상한은 `app.lms.content.max-duration-sec`(기본 30분) — 홍보영상 120초 제한과 무관 |
| `PUT /api/tutor/lms/{handle}/contents/{id}` | 메타데이터만 수정(영상 교체는 Phase 1 미지원) |
| `PATCH /api/tutor/lms/{handle}/contents/{id}/publish` | 공개/비공개 토글 |
| `DELETE /api/tutor/lms/{handle}/contents/{id}` | 삭제(행 삭제 + storage best-effort 삭제) |
| `GET /api/tutor/lms/{handle}/enrollments/lessons/{lessonId}` | 배정 후보(`lesson_applications` APPROVED) + 현재 수강권 목록 |
| `POST /api/tutor/lms/{handle}/enrollments/lessons/{lessonId}` | 수강권 부여(grantSource=ACADEMY 고정). 후보가 아닌 studentId는 400 |
| `DELETE /api/tutor/lms/{handle}/enrollments/lessons/{lessonId}/{enrollmentId}` | 수강권 회수(REVOKED) |
| `GET`/`PUT /api/tutor/academy/lms-settings` | Builder "LMS 설정"(표시명/메인제목/소개/섹션명/사용여부). `page_settings.builderDraft`에 저장 — 기존 `/api/tutor/academy/page-settings`는 builderDraft를 받지 않으므로 별도 엔드포인트 |

**학생(재원생) — `/api/lms/{handle}/**`, 일반 `authenticated()`(catch-all), owner/수강 판정은 서비스가 함**

| Route | 설명 |
|---|---|
| `GET /api/lms/{handle}/my/lessons` | 내가 ACTIVE 수강권을 가진 강좌 목록(+공개 콘텐츠 수) |
| `GET /api/lms/{handle}/my/lessons/{lessonId}` | 강좌의 공개(PUBLISHED) 콘텐츠 목록. owner 또는 수강 학생만(`LmsLearnerAccessService`, 아니면 403) |
| `GET`/`HEAD /api/lms/{handle}/contents/{contentId}/stream` | Range 지원 영상 스트리밍. 학생은 PUBLISHED만, owner는 상태 무관 미리보기 허용 |

## 3. Auth API

### ✅ POST /api/auth/login

- 목적: loginId/password 검증 후 JWT cookie 발급.
- 현재 사용처:
  - `templates/home.html`
  - `templates/admin/login.html`
  - `templates/auth/register.html`의 강사 가입 후 자동 로그인
- 향후 사용 가능성:
  - React client
- 인증/권한: public.
- Request:
  - JSON body:
    ```json
    {
      "loginId": "student01",
      "password": "plain-password",
      "rememberMe": true
    }
    ```
  - `rememberMe`(선택, 기본 false): "로그인 상태 유지" 체크. `true`면 토큰 만료와 쿠키 `Max-Age`를 1년으로 발급한다(2026-12-16 원장: 보안보다 편의, 매번 로그인시키지 않는다. 로그인 화면은 기본으로 체크돼 있다). 없거나 `false`면 기존 기본값(`app.jwt.expiration-seconds`, 24시간). 임시 비밀번호 로그인(`passwordChangeRequired=true`)은 체크해도 기본값으로 발급한다.
- Response:
  - 성공: `200 OK`, `Set-Cookie`로 access token 저장, body:
    ```json
    {
      "userId": 1,
      "loginId": "student01",
      "name": "홍길동",
      "nickname": "길동",
      "displayName": "길동",
      "role": "STUDENT"
    }
    ```
  - 실패: 로그인 검증 실패 시 service 예외에 따라 400 text 가능.
- 관련 코드:
  - `AuthController.login`
  - `LoginRequest`
  - `LoginResponse`

### ✅ POST /api/auth/login-id/find

- 목적: 가입 이메일로 연결된 아이디 목록을 조회한다. 같은 이메일로 학생/강사 등 여러 계정이 있을 수 있으므로 배열을 반환한다.
- 현재 사용처:
  - `templates/auth/password_reset_request.html`
- 인증/권한: public.
- Request:
  - JSON body:
    ```json
    { "email": "student@example.com" }
    ```
- Response:
  - 성공: `200 OK`
    ```json
    {
      "email": "student@example.com",
      "accounts": [
        { "loginId": "student01", "role": "STUDENT", "roleLabel": "학생" },
        { "loginId": "tutor01", "role": "TUTOR", "roleLabel": "강사" }
      ]
    }
    ```
  - 매칭 계정 없음: `200 OK` + `accounts: []`
  - 실패: `400 text/plain` — 이메일 누락/형식 오류.
- 관련 코드: `AuthController.findLoginIds`, `PasswordResetService.findLoginIds`

### ✅ POST /api/auth/password-reset/request

- 목적: 아이디와 가입 이메일을 확인한 뒤 이메일로 재설정 안내를 자동 발송한다. 기본 임시 모드는 무작위 10자(0·O·o·1·l·I 제외), 기간 제한 없음, 로그인 후 새 비밀번호 설정 강제다.
- 사용처: `templates/auth/password_reset_request.html`. public API, ADMIN은 전용 변경 폼 이용.
- Request: `{"loginId":"student01","email":"student@example.com"}`.
- 성공: `200 OK`, `Cache-Control: no-store`, `{"email":"student@example.com","temporaryPassword":null}`. 비밀번호·재설정 URL은 응답하지 않는다.
- 실패: 아이디·이메일 누락/불일치 `400 text/plain`. SMTP 미설정/발송 실패는 `503 text/plain`; 트랜잭션 롤백으로 기존 비밀번호·토큰 보존.
- `temporary-direct-reset=true`(운영 기본)는 임시 비밀번호 이메일 발송. false인 환경은 기존 1시간·1회성 링크를 등록 이메일로만 발송한다. 링크의 도메인은 `app.account-mail.base-url`(기본 `https://feel2real.co.kr`), 요청 Host를 쓰지 않는다. 링크·비밀번호 로그 없음.
- 코드: `AuthController`, `PasswordResetService`, `TemporaryPasswordService`, `AccountMailService`.

### ✅ POST /api/auth/password-change/temporary

- 임시 비밀번호 로그인 후 새 비밀번호 설정. 성공하면 임시 상태가 끝나고 일반 로그인 쿠키로 바뀐다.
- Request: `{"newPassword":"...","confirmPassword":"..."}`. 8자 이상·확인 일치·임시 비밀번호와 달라야 한다.
- 인증: 로그인 필요. 임시 토큰(`pwc`)은 `GET /account/password-change`, 이 API, logout, me와 정적 파일만 허용한다. 다른 페이지는 `302 → /account/password-change`, API·쓰기는 `403` + `X-Password-Change-Required: true`다.
- 성공 `200` + `LoginResponse(passwordChangeRequired:false)` + 새 쿠키. 검증 실패 `400`.
- V1148 이후 새 발급 및 기존 임시 비밀번호는 만료일 없이 쓸 수 있다. 비밀번호 변경·재발급으로 이전 비밀번호가 무효화되는 동작은 동일하다.

### ✅ POST /api/admin/members/{userId}/temporary-password

- 목적: 가입 이메일로 임시 비밀번호를 자동 발송한다. 관리자 화면의 한 번 보기·복사·카페 수동 전달은 제거했다.
- 사용처: `/admin/members`의 「임시 비밀번호 이메일 발송」 → 회원 확인 → 발급 → 메일 발송 안내.
- 인증: ROLE_ADMIN. ADMIN 대상은 400.
- 요청 본문(선택): `{"email":"아이디@naver.com"}`. 가입 이메일이 없는 회원에게만 쓰는 받는 주소다. 관리자 화면이 네이버 아이디 형식 아이디면 「아이디@naver.com」을 미리 채우고 관리자가 확인한다. 이번 발송에만 쓰고 회원 정보에 저장하지 않는다. 가입 이메일이 있으면 무시한다.
- 성공: `200 OK`, `Cache-Control: no-store`, `{"userId":12,"loginId":"student01","displayName":"회원","emailSent":true,"sentTo":"st*******@naver.com"}`. 비밀번호 원문·만료일 없음. 받는 주소는 가려서만 준다.
- 무작위 임시 비밀번호는 해시로 저장, 기간 제한 없이 로그인 후 변경 강제. 재발급 시 이전 비밀번호 무효.
- 기록: `temporary_password_issues`에 대상·발급자·발급 시각, `expires_at=NULL`. 비밀번호 없음.
- 실패: 회원 없음·(가입 이메일도 받는 주소도 없음)/잘못된 형식·ADMIN 대상 400. 비ADMIN 403. SMTP 미설정/실패 503. 실패 시 기존 비밀번호와 발급 기록 유지.
- 회원 목록 응답은 원래 항목에 `emailRegistered:boolean` 추가(주소 원문 미노출). 이메일 없는 회원은 발급 창의 받는 주소 칸을 쓴다.
- 코디 도구(MCP) `f2r_point_charge` (ADMIN·coord:draft 전용): `{requestId, depositor, amount, chargeId?}`로 입금 확인을 기다리는 충전 신청 중 이름과 금액이 같은 한 건의 초안(kind `POINT_CHARGE`)을 만들고 `f2r_confirm`으로 충전한다. 여러 건이거나 없으면 기다리는 신청(가린 아이디)을 오류 문구로 알려 준다. 이미 처리된 신청은 다시 충전되지 않는다. `f2r_undo` 불가.
- 코디 도구(MCP) `f2r_member_temp_password` (ADMIN·coord:draft 전용, 원장 TUTOR 불가): `{requestId, loginId, email?}`로 초안(kind `MEMBER_TEMP_PASSWORD`)을 만든다. 초안·결과에는 아이디와 가린 받는 주소만 보인다. 가입 이메일이 있으면 그 주소, 없으면 email(생략 시 「아이디@naver.com」). 관리자가 대화에서 동의해 `f2r_confirm`(또는 승인 화면 버튼)해야 위 발급과 같은 서비스로 발송한다. 대시보드 빠른 승인 불가, `f2r_undo` 불가.

### ✅ POST /api/auth/password-reset/confirm

- 목적: 재설정 링크의 token을 검증하고 새 비밀번호를 BCrypt hash로 저장한다. token은 1회 사용 처리된다.
- 현재 사용처:
  - `templates/auth/password_reset_confirm.html`
- 향후 사용 가능성:
  - React client
- 인증/권한: public.
- Request:
  - JSON body:
    ```json
    {
      "token": "reset-token-from-link",
      "newPassword": "new-password"
    }
    ```
- Response:
  - 성공: `204 No Content`
  - 실패: `400 text/plain`
    - `비밀번호 재설정 링크가 올바르지 않습니다.`
    - `비밀번호 재설정 링크가 만료되었습니다.`
    - `이미 사용된 비밀번호 재설정 링크입니다.`
    - `비밀번호는 8자 이상이어야 합니다.`
- 관련 코드:
  - `AuthController.confirmPasswordReset`
  - `PasswordResetService.confirmReset`

### ✅ POST /api/analytics/events

- 목적: 홈페이지(`home`)·학원 공개 페이지(`academy_public`)의 섹션 노출·버튼 클릭·서비스 이동·흐름 시작을 수집한다(PV와 별개 지표).
- 현재 사용처: `static/js/site_events.js`(`navigator.sendBeacon`/`fetch keepalive`)
- 인증/권한: public(익명 허용). 서버가 방문자를 쿠키(`F2R_VISITOR`)/JWT로 직접 판별 — **본문의 URL·사용자 식별값은 쓰지 않는다.** 유효한 방문 쿠키가 없으면 `204`만 돌려주고 저장하지 않는다.
- Request: `{ "page": "home", "viewId": "<UUID>", "events": [ { "type": "SECTION_VIEW|CLICK|SERVICE_MOVE|FLOW_START", "target": "wiki", "seq": 0 } ] }` (최대 20개, 본문 4KB)
  - 허용 목록(`AnalyticsEventCatalog`)에 없는 type·page·target은 조용히 버린다. `seq` 범위 밖(클릭 0~4)도 버린다.
- Response: `204 No Content`(수집 결과를 알려주지 않음) / `400` 한 요청 21개 이상 / `413` 본문 과대 / `429` 속도 제한(IP별 분당 60·시간당 600, 전체 일 200,000)
- 중복: 같은 `viewId`에서 같은 (type,target,seq)는 1번만 저장. Bot UA는 BOT으로, ADMIN 로그인은 internal로 저장되어 통계에서 제외.
- 관련 코드: `SiteEventController`, `SiteEventRecordingService`, `SiteEventRateLimiter`, `AnalyticsEventCatalog`, `AnalyticsVisitorIdentity`

### ✅ GET /api/admin/analytics/events

- 목적: `/admin/analytics`의 섹션 노출(UV·노출 수)·클릭(횟수·UV·클릭률)·서비스 이동·시작 행동 통계(오늘·7일·30일·누적, Asia/Seoul).
- 인증/권한: ADMIN 전용(`/api/admin/**`). Bot·internal 제외, 사람 이벤트만.
- Response: `{ eventsSince, retentionDays, sections[], clicks[], serviceMoves[], flowStarts[], consultCompleted, definitions }` — 각 행은 `visitors`/`exposures`·`clicks`·`counts`가 `{today, recent7, recent30, total}`, 클릭률은 `ctrToday/ctr7/ctr30/ctrTotal`(노출 없으면 null).
- 관련 코드: `AdminAnalyticsController.events`, `AdminAnalyticsEventsService`
### ✅ POST /api/admin/account/credentials

- 목적: 로그인한 ADMIN이 본인 계정의 **로그인 ID와 비밀번호를 함께 교체**한다(`/admin/account` 화면). 대상은 요청 본문이 아니라 인증된 세션의 userId이며, 같은 users 행을 갱신하므로 권한·user_id·운영 데이터는 유지된다.
- 현재 사용처: `templates/admin/account.html`, `static/js/admin_account.js`
- 인증/권한: ADMIN 전용(`/api/admin/**`). 현재 비밀번호를 다시 확인한다.
- Request: JSON `{ "currentPassword", "newLoginId", "confirmLoginId", "newPassword", "confirmPassword" }` (ID도 두 번 입력 — 오타로 접근을 잃지 않게)
  - 새 ID: 영문·숫자로 시작하는 6~50자(영문·숫자·`.`·`_`·`-`), 현재 ID와 달라야 하며 중복·예약 ID(`ReservedLoginIds`, 폐기된 최초 관리자 ID) 불가
  - 새 비밀번호: 16자 이상·72바이트 이하, 확인값 일치, 현재 비밀번호와 달라야 하며 새 ID를 포함할 수 없음
- Response:
  - 성공 `204` + `ACCESS_TOKEN` 쿠키 삭제. 이전 ID·비밀번호와 기존 모든 ADMIN 세션은 즉시 무효.
  - `401` 현재 비밀번호 불일치 / `403` ADMIN 아님 / `400` 입력 규칙 위반 / `409` ID 중복 / `429` 현재 비밀번호 반복 오류(userId별 10분 내 5회)
- 세션 무효화 방식: ADMIN 토큰에만 자격 증명 stamp(`cv`)를 담고 매 요청 DB의 현재 계정과 비교한다(`AdminSessionValidator`). 일반 회원·TUTOR 토큰은 검사 대상이 아니다. 스위치: `app.security.admin-session-binding.enabled`(기본 true).
- 관련 코드: `AdminAccountController`, `AdminCredentialService`, `AdminSessionValidator`, `JwtAuthenticationFilter`

### ✅ POST /api/auth/admin/password-change

- ⚠ 최초 ID(admin-f2r)에 고정된 구 경로다. 로그인 ID를 교체한 뒤에는 대상이 없어 403을 반환하며, 이후 변경은 `POST /api/admin/account/credentials`를 쓴다.
- 목적: 운영 ADMIN(admin-f2r) 비밀번호를 `/admin/login` 화면에서 변경한다. 대상은 서버가 고정하므로 요청에 userId/role이 없고, 기존 비밀번호를 모르면 변경할 수 없다.
- 현재 사용처:
  - `templates/admin/login.html`의 비밀번호 변경 폼
- 향후 사용 가능성:
  - 없음 (운영 ADMIN 전용)
- 인증/권한: public (로그인 화면에서 호출). 권한 판정은 서비스가 수행 — 대상이 admin-f2r ADMIN이 아니면 403, 현재 비번 불일치면 401.
- Request:
  - JSON body:
    ```json
    {
      "loginId": "admin-f2r",
      "currentPassword": "current-plain-password",
      "newPassword": "next-plain-password-16-or-more",
      "confirmPassword": "next-plain-password-16-or-more"
    }
    ```
- Response:
  - 성공: `204 No Content`
  - 실패:
    - `403` — 대상이 admin-f2r ADMIN이 아님 (STUDENT/TUTOR 포함).
    - `401` — 현재 비밀번호 불일치.
    - `400 text/plain` — 새 비밀번호/확인값 불일치, 16자 미만, 72바이트 초과.
    - `429` — 인증 실패 반복 시 loginId별 sliding window 차단 (기본 10분 내 5회).
- 관련 코드:
  - `AuthController.changeAdminPassword`
  - `AdminPasswordChangeService.changePassword`
  - `AdminPasswordChangeRequest`
- 주의: 평문·해시를 로그·응답에 포함하지 않는다. 기존 학생/강사 변경(`PATCH /api/me`)과 무관하며 ADMIN은 해당 경로에서 거부되므로 이 endpoint가 유일한 운영자 변경 경로다.

### ✅ GET /auth/app-login/start · /finish · /exchange (코디 앱 간편 로그인)

- 목적: 코디 앱(WebView)에서 구글·카카오·네이버 간편 로그인을 한 번 누르면 끝나게 한다. 구글 등은 앱 안 WebView 로그인을 막으므로 Chrome에서 로그인하고 결과만 앱으로 돌려받는다.
- 흐름: ① 앱(User-Agent에 `CodiApp/login1`)이 간편 로그인 단추를 누르면 `GET /auth/app-login/start?via=google|kakao|naver`를 Chrome으로 연다(표시 쿠키 `f2r_app_login`, 10분). 시작 화면은 해당 간편 로그인을 바로 진행한다. 잘못된 `via`는 google. ② 로그인 성공 뒤 `/`로 돌아오면 `AppLoginReturnFilter`가 표시 쿠키를 보고 `GET /auth/app-login/finish`로 보낸다. finish는 한 번만 쓰는 코드(3분, 32바이트 난수)를 만들어 `intent://login?code=…#Intent;scheme=codi;package=kr.co.feel2real.codi;end`로 앱을 연다(로그인 안 됐으면 `/`로). ③ 앱이 `codi://login?code=…`를 받아 WebView에서 `GET /auth/app-login/exchange?code=`를 연다. 코드가 맞으면 1년 로그인 쿠키(비밀번호 변경이 필요한 계정은 기본 24시간)를 주고 `/codi`로, 틀리거나 지난 코드는 쿠키 없이 `/codi`로 보낸다.
- 휴대폰 기본 로그인(앱 0.4.33+, 원장 2026-12-16 「간편로그인 기본부터 다시」): 새 앱은 위 Chrome 왕복 대신 앱 안에서 로그인한다. `GET /auth/app-login/native/config` → `{google, kakao}`(구글 웹 클라이언트 ID·카카오 네이티브 앱 키, 비밀 아님; 비어 있으면 Chrome 왕복으로). 앱이 구글(휴대폰 계정 고르기, Credential Manager)이나 카카오톡 로그인으로 받은 값을 `POST /auth/app-login/native` `{provider: google|kakao, token}`로 보낸다. 서버가 구글 tokeninfo(aud=구글 웹 클라이언트·발급자·이메일 확인·만료)나 카카오 사용자 조회로 확인하고 홈페이지와 같은 계정으로 1년 로그인 쿠키를 준 뒤 `{next:"/codi"}`. 같은 이메일의 다른 계정이 있으면 409 `{message}`, 확인 실패는 401 `{message}`. 네이버는 앱 화면 안에서 `/auth/naver/start`로 진행한다(앱 허용 주소에 `nid.naver.com`). 앱 0.4.35부터 카카오도 새 등록 없이 앱 화면 안에서 웹 로그인(`POST /auth/kakao/quick`, 허용 주소 `kauth.kakao.com`·`accounts.kakao.com`)으로 하고, 구글은 등록 전까지 Chrome 왕복을 쓴다(원장 2026-12-16 「키 받고 등록하는 것 안 함」).
- 간편 로그인(구글·카카오·네이버) 유지 기간은 웹·앱 모두 1년(`SocialLoginTtl`).
- 회원용 「F2R 지피지기」(앱 0.4.75+, User-Agent에 `F2RMember/2`): `/codi/in?app=1`이 「네이버로 로그인」 화면을 준다 → `start?via=naver&app=newstart`를 브라우저로 연다 → 끝나면 `f2rnewstart://login?code=…`로 회원 앱에 돌아오고 `exchange?code=…&app=newstart`가 `/codi/in?app=1`로 보낸다(원장 2026-12-25).
- 공개 경로: `/auth/app-login/**`.

### ✅ POST /api/auth/logout

- 목적: access token cookie 삭제.
- 현재 사용처:
  - `templates/admin/students.html`
  - `templates/admin/dashboard.html`
  - `templates/tutor_dashboard.html`
  - `templates/tutor_academy_setup.html`
  - `static/js/stdt_dashboard.js`
- 향후 사용 가능성:
  - React client
- 인증/권한: public. 인증 상태와 무관하게 빈 cookie + `Max-Age=0`으로 삭제.
- Request: body 없음.
- Response:
  - 성공: `204 No Content`, body 없음.
- 관련 코드:
  - `AuthController.logout`

### ✅ GET /api/auth/me

- 목적: cookie 기반 현재 로그인 사용자 정보 조회.
- 현재 사용처:
  - ✅ `/login`, `/login.html`은 `/home`으로 redirect한다. `/home` 로드 시 role dashboard auto-bounce는 하지 않는다.
  - ✅ 공통 account menu는 현재 사용자를 조회해 role별 홈(`/stdt_dashboard`, `/admin/students`, `/tutor/academy`) 링크를 갱신한다.
  - ✅ public 작성/업로드 액션은 `fetchAuth(..., { redirectOnAuthError: false })`로 401/403 응답을 직접 받아 alert + 로그인 모달만 띄우고 현재 페이지 입력을 보존한다.
- 향후 사용 가능성:
  - React client session bootstrap
- 인증/권한: 인증 필요.
- Request: 없음.
- Response:
  - 성공: `200 OK`
    ```json
    {
      "userId": 1,
      "loginId": "student01",
      "name": "홍길동",
      "nickname": "길동",
      "displayName": "길동",
      "role": "STUDENT"
    }
    ```
  - 실패: 401.
- 관련 코드:
  - `AuthController.me`
  - `LoginResponse`

## 3-2. Easy 회계 API (ADMIN 전용)

- 목적: 에듀홀릭 회계·학생원장 v1. `/easy` 화면 4종이 사용한다.
- 인증/권한: 전부 `/api/admin/**` → ROLE_ADMIN. SSR `/easy/**`도 `hasRole("ADMIN")`. Wiki `users`와 연결하지 않는다.
- 금액: 전부 long(원). 상태(미납/일부납/완납)는 저장 없이 청구/납부 기준 자동 계산.

### 작업 B — 금융자료 수집 프로토타입 (기본 OFF, local 전용)

- Prefix: `/api/admin/easy/financial-collector`. `local & !prd` + `app.easy.financial-collector.enabled=true`에서만 생성. 기존 ADMIN 로그인·활성 사업체 접근 확인을 사용한다.
- `GET /capabilities`: 기관·dataset·파일형식·지원 판정. 실제 기관 다운로드는 모두 OFF.
- `POST /previews`: multipart `businessId,dataset,accountRef,from,to,file,userApprovedUpload=true` + 선택 `expectedCount,expectedTotal`. CSV/XLS/XLSX/텍스트 PDF 템플릿 → 암호화 원본·초안·누락 보고만 생성(201). 파싱 불가는 암호화 보존 후 FAILED 보고.
- `GET /previews/{collectionId}?businessId`: 원본 UUID의 보고, 실제 run/batch/approval, `ledgerSaved`, `reviewHash` 조회.
- `POST /previews/{collectionId}/stage?businessId`, JSON `{"reviewed":true}`: BANK_ACCOUNT만 기존 raw/import staging에 인계. archive ID 재시도는 같은 run. confirm 호출 없음.
- `POST /previews/{collectionId}/approve-and-commit?businessId`, JSON `{"userApprovedLedgerCommit":true,"reviewHash":"현재 검토 해시"}`: 기존 승인 서비스를 통한 명시 반영. 실패는 COMMIT_FAILED로 추적·재시도, COMMITTED는 재반영하지 않는다.
- 다른 dataset은 카드 구매/매출/정산/증빙 전용 경로를 표시하고 일반 반영을 거부한다. 통합 AI 자율 도구에 stage/commit을 노출하지 않는다.
- [상세 계약·샘플·실행](easy/financial-collector/API_AND_PROTOTYPE.md), [기관 조사](easy/financial-collector/INSTITUTION_SUPPORT_2026-10-22.md), [보안·격리 검증 및 한계](easy/financial-collector/SECURITY_AND_VERIFICATION_2026-10-22.md).

### ✅ GET /api/admin/easy/businesses

- 목적: 활성 사업체 목록 (이름 하드코딩 없이 code/name으로 참조).
- Response: `200 OK` — `[{ businessId, code, name }]`.
- 관련 코드: `EasyBusinessController`, `EasyBusinessService`.

### ✅ GET /api/admin/easy/summary?businessId&month=YYYY-MM

- 목적: 월 손익 5카드 + 최근 거래 10 + 미수 학생 10. `businessId` 생략 시 전체 합산.
- 모든 숫자는 같은 scope다. `studentCount`는 전체 조회 시 재원 수, 사업체 선택 시 해당 사업체 수납 이력 학생 수다.
- Response: `200 OK`
  ```json
  {
    "month": "2026-09", "businessId": null, "businessName": "전체",
    "income": 800000, "expense": 100000, "profit": 700000,
    "receivable": 200000, "studentCount": 12,
    "recentTxns": [], "overdueStudents": []
  }
  ```
- 관련 코드: `EasyLedgerController.summary`, `EasyLedgerService.summary`.

### ✅ Easy Workspace 2A·2B — `/api/admin/easy/workspace/**`

- 목적: 면세 학원 관리자 파일럿의 월 대시보드·수입/비용 장부·검토함·증빙·회계장부 화면. 모든 요청은 `ROLE_ADMIN`과 `businessId`가 필수다.
- 조회: `GET /monthly?businessId&month=YYYY-MM`, `GET /transactions?businessId&from&to&direction&category&accountId`, `GET /transactions/{txnId}?businessId`, `GET /reviews?businessId&kind&status`.
- 쓰기: `POST /transactions`, `PUT /transactions/{txnId}?businessId`, `POST /reviews/{reviewId}/approve?businessId`, `POST /reviews/{reviewId}/hold?businessId`.
- 상태 출처: `COLLECTED`=`easy_transactions.source_kind`/수집 원본, `IMPORT STAGED`=`easy_import_batches.status`, `LEDGER SAVED`=`easy_transactions`, `JOURNAL POSTED`=`easy_journal_entries.status`, 기간 상태=`easy_annual_closings`.
- 승인 계약: 검토 행 `PESSIMISTIC_WRITE`, 승인·거래 수정·정정 로그·재분개·검토 종료를 단일 트랜잭션으로 처리한다. 처리 완료 재승인은 요청 동일성을 증명할 수 없어 `409`다. 사업체 이동은 원·대상 회계기간의 `CLOSED`를 모두 검사한다.
- 보류 계약: 사업체 복합 조회로 OPEN 여부만 확인하고 검토·거래·분개를 변경하지 않는다.
- Workspace 거래 화면은 기존 물리 삭제 API를 노출하지 않는다. 삭제 정책이나 DB/Flyway/VOID 기능 자체는 이 범위에서 변경하지 않는다.
- 관련 코드: `EasyWorkspaceController`, `EasyWorkspaceService`, `EasyAuditService`, `docs/easy/EASY_WORKSPACE_2A_2B_IMPLEMENTATION.md`.
- 예정 (V1204, 2026-12-10): `GET /monthly` 응답에 `upcoming{items[{kind(FIXED|SCHEDULED), fixedExpenseId?, txnId?, date, name, amount, label}], total, expectedProfit}`를 붙인다. `label` 예: 「예정 · 25일 월세 N원」. 예정은 `income`·`expense`·`profit`에 들어가지 않으며 `expectedProfit = profit − total`(예정 포함 예상 손익)만 따로 준다. 거래 응답의 `journalStatus`는 예정 거래면 `SCHEDULED`다.

### ✅ GET/POST /api/admin/easy/fixed-expenses, PUT/DELETE /api/admin/easy/fixed-expenses/{fixedExpenseId} (V1204)

- 목적: 월세처럼 매달 나가는 고정 지출 등록·수정·삭제(원장 화면 `/easy` 대시보드). `ROLE_ADMIN`, 비활성·없는 사업체 거부.
- `GET ?businessId` → `[{fixedExpenseId, businessId, name, accountId, accountName, amount, dayOfMonth, matchHint?, startMonth}]`(매달 날짜순).
- `POST`/`PUT` body: `{businessId, name(1~60자), accountId(활성 EXPENSE 계정), amount(1원 이상), dayOfMonth(1~31, 없는 날은 말일), matchHint?(은행 적요·거래처 단서, 100자 이내), startMonth(YYYY-MM)}`. 다른 사업체의 id는 `400`.
- `DELETE ?businessId` → `204`. 물리 삭제이며 이미 짝지어진 거래·분개는 남고 `fixed_expense_id`만 NULL이 된다.
- 동작: 실제 거래가 없으면 예정으로만 표시(손익 제외). 지출 거래가 예정일 ±3일·단서(또는 같은 계정)·같은 금액이면 짝지어 한 번 분개(`ledger_auto_basis=FIXED:<id>`), 같은 달에 이미 같은 고정 지출 거래가 있으면 `DUPLICATE` 확인 질문, 금액만 다르면 `FIXED_AMOUNT` 확인 질문.
- 관련 코드: `EasyFixedExpenseController`, `EasyFixedExpenseService`, `EasyLedgerAutopilot`.

### ✅ GET/POST /api/admin/easy/transactions, PUT/DELETE /api/admin/easy/transactions/{txnId}

- 목적: 수입·지출 등록/수정/삭제. 삭제는 화면 confirm 후 `204`.
- 목록 필터(Query, 모두 선택): `businessId`, `from`/`to`(YYYY-MM-DD), `direction`(INCOME/EXPENSE), `category`.
  `businessId` 지정 시 해당 사업체 거래만 반환한다 (학원/출판사 혼합 없음).
- 목록 Response 항목에 분류상태가 포함된다: `accountId`/`accountName`(NULL 가능),
  `evidenceReview`(NULL/NEEDS_REVIEW 등), `taxClassification`(NULL=REVIEW_REQUIRED 취급).
- 등록 body: `{ businessId, occurredOn, direction, amount(0 이상), category, counterparty, description, payMethod, memo, receiptRef }`.
- Response: 목록 `200 OK` 배열, 등록/수정 `200 OK` 객체, 삭제 `204 No Content`. 실패 `400 text/plain`.
- 예정 (V1204, 원장 결정 2026-12-10): 거래일이 오늘(한국 날짜)보다 미래인 지출은 묻지 않고 자동으로 `scheduled=true`(예정)로 저장하고 분개하지 않는다. 그날 0시 7분에 저장 직후와 같은 규칙으로 분개한다. 거래 응답에 `scheduled`(boolean)와 `fixedExpenseId?`를 추가했다. 날짜를 바꾸지 않은 수정은 예정 여부를 바꾸지 않는다.
- 관련 코드: `EasyLedgerController`, `EasyLedgerService`.

### ✅ GET/POST /api/admin/easy/students, GET /api/admin/easy/students/{studentId}/ledger, PUT /api/admin/easy/students/{studentId}

- 목적: 학생 원장 목록/등록/수정 + 상세(수납 합계 청구액/납부액/미수금 + 월별 내역 + 수납 기준 소속 사업체).
- 등록 body: `{ name(필수), school, grade, phone?, parentPhone?, status(ENROLLED/WITHDRAWN/GRADUATED), enrolledOn?, memo? }`.
- 학부모 번호(2026-12-20): 응답 `parentPhone`은 가린 값(`****-1234`)만 준다. 요청 `parentPhone`이 가린 값(`*` 포함)이면 그대로 두고, 비우면(null·빈칸) 지우고, 새 번호면 휴대전화 형식(`01[016789]`+7~8자리)만 받아 암호화 저장한다(`source=TUTOR`, 동의 목적 BILLING·ATTENDANCE). 형식이 틀리면 400. 퇴원(WITHDRAWN)하면 번호를 지운다.
- 관련 코드: `EasyStudentController`, `EasyStudentService`.

### ✅ POST /api/admin/easy/students/{studentId}/merge
- ADMIN. `{removeStudentId}` → 이름이 같은 중복 학생의 기록을 `studentId`로 옮기고 중복 학생을 삭제한다(되돌릴 수 없음). 겹치는 수납·시험 배정 등이 있으면 409이고 아무것도 바뀌지 않는다. 응답 `{studentId, removedStudentId, moved}`.

### ✅ GET/POST /api/admin/easy/payments, PUT/DELETE /api/admin/easy/payments/{paymentId}

- 목적: 월 수납 등록/수정/삭제. 상태 자동 계산.
- 목록 필터(Query, 모두 선택): `studentId`, `month`(YYYY-MM), `status`(UNPAID/PARTIAL/PAID).
- 등록 body: `{ studentId, businessId, targetMonth(YYYY-MM), billedAmount, paidAmount, paidOn?, payMethod, memo? }`. 동일 (학생, 사업체, 월) 중복 시 `400`.
- 관련 코드: `EasyTuitionController`, `EasyTuitionService`.

### 🧪 수강료 청구 링크 · 입금 대조 · 결제창 뼈대 (시험 모드, 기본 OFF)

- 스위치: `app.payment.enabled`(환경변수 `F2R_PAYMENT_ENABLED`, 기본 `false`), 결제창 시험은 `app.payment.card-test`(`F2R_PAYMENT_CARD_TEST`)까지 켜야 한다. 꺼져 있으면 아래 주소는 `status`만 빼고 모두 `404`. 운영에서는 켜지 않는다. 설계: [easy/payment/TUITION_PAYMENT_DESIGN.md](easy/payment/TUITION_PAYMENT_DESIGN.md).
- 실제 결제·송금 없음. 카드 정보를 받거나 저장하지 않는다.
- 관리 API(ROLE_ADMIN, `/api/admin/**` 기존 규칙) — `TuitionBillingAdminController`
  - `GET /api/admin/easy/billing/status` → `{ enabled, cardTest }` (스위치와 무관하게 응답)
  - `GET /api/admin/easy/billing/links?month=YYYY-MM` → 그 달 수납과 최근 링크 상태(`NONE/ACTIVE/ACCOUNT_REVIEW_PENDING/EXPIRED/REVOKED`)
  - `POST /api/admin/easy/billing/links` body `{ paymentId, ttlDays?(1~60, 기본 14) }` → `{ linkId, url("/pay/{token}"), depositorCode, expiresAt }`. `url`은 이 응답에서만 볼 수 있다(서버는 해시만 저장). 같은 수납의 이전 링크는 회수된다. 해당 학원의 적용 중인 등록 계좌만 사용한다. 예전 클라이언트가 보낸 계좌 필드는 무시한다. 남은 청구액이 없으면 `400`.
  - `POST /api/admin/easy/billing/links/{linkId}/revoke` → `204` (행은 남고 상태만 REVOKED)
  - `POST /api/admin/easy/billing/matches/run` body `{ businessId, from, to }`(최대 92일) → `{ scanned, alreadyHandled, autoRecorded, review }`. 같은 입금은 한 번만 처리된다.
  - `GET /api/admin/easy/billing/matches?applied=false|true` → 확인 필요 목록 / 납부로 기록된 목록
  - `POST /api/admin/easy/billing/matches/{matchId}/confirm` body `{ paymentId? }` → `204`. 남은 청구액보다 큰 입금·이미 처리된 입금은 `400`.
  - `POST /api/admin/easy/billing/matches/{matchId}/dismiss` → `204` (수강료 아님)
  - `POST /api/admin/easy/billing/matches/{matchId}/cancel` → `204` (납부 기록에서 빼고 확인 목록으로)
- 공개 화면(로그인 없음, IP당 분당 30회, `Cache-Control: no-store`·`Referrer-Policy: no-referrer`·`X-Robots-Tag: noindex`) — `TuitionPayPageController`. 없는·회수·만료 토큰은 구분 없이 `404`. 응답에 학생 실명·연락처 없음.
  - `GET /pay/{token}` 청구 안내(SSR). 계좌번호는 끝 네 자리만 표시한다. 발급 당시 계좌가 현재 등록과 다르면 원장 확인 대기만 표시한다.
  - `POST /pay/{token}/account-copy`는 열린 미납 링크에서 계좌 복사를 눌렀을 때만 사용한다. 현재 등록과 일치하는 경우에만 계좌번호를 캐시 금지 응답으로 반환한다.
  - `POST /pay/{token}/checkout` 주문 생성 후 결제창으로 이동(금액은 서버의 남은 청구액, 요청 금액을 받지 않음)
  - `GET /pay/{token}/test-checkout?orderId=` 시험 결제창
  - `GET /pay/{token}/success?orderId=&paymentKey=&amount=` 서버 금액 확인·승인 후 결과 화면. 금액이 주문과 다르면 승인하지 않는다. 이미 결제된 주문이면 다시 기록하지 않는다.
  - `GET /pay/{token}/fail` 실패 안내
  - `POST /pay/notify` 대행사 알림 자리. 헤더 `X-F2R-Webhook-Secret`이 환경변수 `F2R_PAYMENT_WEBHOOK_SECRET` 값과 같아야 하며, 값이 없으면 닫혀 있다(`404`). body `{ orderId, paymentKey, amount }` → `{ result }`.
- 카톡 결제 청구(1단계: 가짜 연결) — `TuitionTalkPayController`. 설계 §7.
  - `POST /api/pay/talkpay/{provider}/callback` 연결 회사 결제 알림(로그인 없음, SecurityConfig permitAll). body `{ orderId, amount, externalId }` → `{ result: PAID | ALREADY_PAID | AMOUNT_MISMATCH | BILL_CHANGED | NOT_SENT }`. 1단계는 `provider=fake`이고 스위치가 `FAKE`일 때만 열린다. 그 밖(스위치 OFF·다른 연결 코드·없는 주문)은 `404`. 금액이 청구액과 다르면 기록하지 않고, 같은 알림이 여러 번 와도 한 번만 납부(`pay_method`=「카드(카톡 청구)」)로 기록한다.
  - `GET /easy/billing/talkpay-demo/{talkBillId}` 시연 학원 원장 전용(TUTOR·ADMIN, 학원은 `CodiAppAccess`로 고정) 학부모가 받는 카톡 청구 미리 보기(학원 이름·「12월 수강료」·금액·[결제하기]). 시연 학원·시연 학생·FAKE 청구가 아니면 `404`. `Cache-Control: private, no-store`.
  - `POST /easy/billing/talkpay-demo/{talkBillId}/pay` 위 화면의 [결제하기] — 외부 호출 없이 콜백과 같은 `markPaid`로 납부를 기록하고 같은 화면으로 돌아간다(돈이 움직이지 않음).
- 관리 화면: `/easy/billing`(ADMIN, `/easy/**` 기존 규칙).

### ✅ GET/POST /api/admin/easy/accounts, PUT /api/admin/easy/accounts/{accountId}

- 목적: 계정과목 master 조회/등록/수정. Work 실데이터 도착 전 잠정치.
- 목록 필터: `direction`(INCOME/EXPENSE/ASSET, 생략 시 전체).
- 관련 코드: `EasyAccountController`, `EasyAccountService`.

### ✅ GET/POST /api/admin/easy/accounts/mappings, DELETE /api/admin/easy/accounts/mappings/{mappingId}

- 목적: 내부 계정 ↔ 외부(이지샵) 코드 ↔ 국세청 표준계정 매핑. 표준 코드/명은 확정 전까지 비워 둘 수 있다.
- 관련 코드: `EasyAccountController`, `EasyAccountService`.

### ✅ GET/POST /api/admin/easy/accounts/rules, PUT/DELETE /api/admin/easy/accounts/rules/{ruleId}

- 목적: 거래처/적요 패턴 → 내부 계정 자동분류 규칙 (우선순위·금액구간·방향 조건, 잘못된 정규식 스킵).
- 관련 코드: `EasyAccountController`, `EasyAccountService`.

### ✅ GET/POST /api/admin/easy/imports, GET /api/admin/easy/imports/{batchId}, POST /api/admin/easy/imports/{batchId}/confirm, POST /api/admin/easy/imports/{batchId}/prepare, DELETE /api/admin/easy/imports/{batchId}

- 목적: import staging. EASY 운영 원칙 — 실제 거래를 HOLD하지 않는다.
  확정 시 PENDING 행은 같은 매핑→규칙 경로로 자동 준비되고, 계정 미분류 행도
  장부에 적재된다 (account NULL·category `미분류`·`evidenceReview=NEEDS_REVIEW`·
  `taxClassification=REVIEW_REQUIRED`, 분개 생략). 분류 확정이 적재 조건이 아니다.
- 확정 가드: 장부 fingerprint 중복은 `DUPLICATE` 확정 제외 (자동합치기 없음).
  원천 판정(`raw_data.primary_disposition`)이 대출·계좌이체면 세무구분을
  `NOT_INCOME`/`NOT_EXPENSE`로 두어 손익 왜곡을 막는다 (목록에는 보인다).
  원천 출판사 확정분(`business=PUBLISHING_CONFIRMED`)은 출판사 장부에 귀속된다.
- 손익 합계(대시보드·연 P&L·경영요약)는 `NOT_INCOME`/`NOT_EXPENSE`를 제외한다.
  `REVIEW_REQUIRED`(NULL 포함)는 후보 손익으로 포함된다.
- `prepare`: 장부 적재 없이 PENDING→READY 분류 상태만 미리 본다.
- 등록 body: `{ businessId, sourceName, sourceKind, rows: [{ occurredOn, direction, amount, counterparty, description, payMethod, supplyAmount?, vatAmount?, evidenceType?, rawData? }] }` (최대 2000행).
- 관련 코드: `EasyImportController`, `EasyImportService`.

### ✅ GET /api/admin/easy/transactions/export?businessId&from&to

- 목적: 거래 CSV 내보내기 (Excel 한글 호환 BOM, 세무사 전달 기초 형식).
- Response: `200 OK` + `text/csv` attachment.
- 관련 코드: `EasyLedgerController`, `EasyLedgerService.exportCsv`.

### Easy 거래 확장 필드 (V974, backward compatible)

- `POST/PUT /api/admin/easy/transactions` body 추가 (전부 선택): `accountId`, `supplyAmount`, `vatAmount`, `evidenceType`(TAX_INVOICE/CREDIT_CARD/CASH_RECEIPT/INVOICE/NONE/OTHER).
- 합계(`amount`) 집계는 기존과 동일. 세율 자동계산은 하지 않는다 (세법 확정 전).

### ✅ GET /api/admin/easy/executive-summary?businessId

- 목적: 경영 대시보드. 올해 1/1~오늘 vs 작년 동기 비교. `businessId` 생략 시 전체 합산.
- Response: `200 OK` — 올해/작년 매출·비용·손익 + 증감액/증감률(비교 기준 0원이면 null) + 미수금 + 학생 수 + 사업장별 slice + `briefing`(DB 숫자 문장) + `incomeTaxPreview`(현재 `PENDING_REAL_DATA`, 세액 계산 없음).
- 관련 코드: `EasyInsightController`, `EasyExecutiveService`.

### ✅ GET /api/admin/easy/reviews/summary?businessId, GET /api/admin/easy/reviews?businessId&kind&status

- 목적: "AI가 확인할 장부" 개수·목록. kind(UNCLASSIFIED/EVIDENCE/BUSINESS/WITHHOLDING/DUPLICATE_SUSPECT/IMPORT_UNCONFIRMED), status(OPEN, 생략 시 OPEN).
- 관련 코드: `EasyAuditController`, `EasyAuditService`.

### ✅ POST /api/admin/easy/reviews/rebuild?businessId

- 목적: 장부 스캔 후 확인 필요 항목 재생성. 이미 OPEN인 항목은 중복 생성하지 않고 RESOLVED/IGNORED는 보존한다. BUSINESS 종류는 자동 생성하지 않는다 (사업장 추측 금지).
- 관련 코드: `EasyAuditController`, `EasyAuditService.rebuild`.

### ✅ POST /api/admin/easy/reviews/{reviewId}/resolve, POST /api/admin/easy/reviews/flag-business

- 목적: 검토 확인. body `{ resolution, businessId?, accountId?, evidenceReview?, withholdingReview?, ignore? }` — 연결 거래의 사업장·계정·검토 상태를 장부에 반영하고 항목을 닫는다. import 확정은 기존 staging API를 재사용한다. `flag-business` body `{ txnId, note? }`는 "어느 사업장 거래입니까?" 저장용이다.
- 관련 코드: `EasyAuditController`, `EasyAuditService`.

### ✅ GET/POST /api/admin/easy/withholdings?businessId, PUT/DELETE /api/admin/easy/withholdings/{recordId}

- 목적: 원천징수 검토 기록 최소 기반 (신고 기능 아님). body `{ businessId, payee, grossAmount, netAmount?, withholdingAmount?, paidOn?, txnId?(같은 사업체만), filingChecked?, statementChecked?, memo? }`. 타 사업체 거래 연결 거부.
- 관련 코드: `EasyAuditController`, `EasyAuditService`.

### ✅ GET/POST /api/admin/easy/closings, POST /api/admin/easy/closings/{closingId}/review|close|reopen

- 목적: 연도 마감. 생성 body `{ businessId, fiscalYear }` (사업체+연도 UNIQUE). 마감은 해당 귀속연도의 OPEN 검토 항목이 있으면 차단되며 (다른 연도 항목은 차단 안 함) `force:true` + 사유로만 강제 마감한다 (스냅샷에 기록). 귀속연도 미확정 staging은 임의 배정 없이 모든 연도를 차단한다. 마감 해제는 항상 가능하다.
- 관련 코드: `EasyAuditController`, `EasyAuditService`.

### Easy 거래 확장 필드 (V975, backward compatible)

- `POST/PUT /api/admin/easy/transactions` body 추가 (전부 선택): `sourceKind`, `sourceRef`, `evidenceReview`(UNKNOWN/NEEDS_REVIEW/VERIFIED/MISSING/NOT_REQUIRED), `withholdingReview`(NONE/NEEDS_REVIEW/CHECKED). `fingerprint`는 서버가 계산한다.
- 증빙·원천징수 검토는 확인 표시이며 세법 판정이 아니다.
- `GET /api/admin/easy/transactions`에 `accountId` 필터 추가 (P&L drill-down용, 생략 시 전체).

### ✅ POST /api/admin/easy/imports/easyshop

- 목적: EasyShop 실데이터 staging (source_kind=EASYSHOP). 컬럼 계약은 `docs/easy/EASYSHOP_IMPORT_PLAN.md`.
- 등록 body: `{ businessId?(기본 사업체), sourceName, rows: [{ date, direction, amount, counterparty?, description?, payMethod?, accountName?, businessCode?, refNo?, raw? }] }` (최대 2000행).
- sourceRowNo?: CSV provenance row number, 1-based excluding header (e.g. 2nd data row only -> 2). Present -> sourceRef #orig-row-N, absent -> legacy #row-N. No DB change.
- 사업체 코드 혼합 시 사업장별 배치로 분리. 미확정 행이 있으면 staging 전 전체 거부. 장부 중복은 `DUPLICATE`로 확정 제외. 외부 계정명은 확정 매핑만 자동 적용한다.
- 관련 코드: `EasyImportController`, `EasyShopImportService`.

### ✅ 자동수집 foundation (V983) — POST /api/admin/easy/collections/ingest/csv, GET /api/admin/easy/collections/runs?businessId, GET /api/admin/easy/collections/runs/{runId}, GET /api/admin/easy/collections/sources

- 목적: CSV 파일(UTF-8/CP949) 수집 → run → 3단계 dedupe → 기존 import staging 인계(sourceKind=FILE_CSV, sourceName=`파일명#run:{runId}`). **인계만 한다 — 확정은 기존 `/api/admin/easy/imports/{batchId}/confirm`만 유효** (자동 collect ≠ 자동 confirm).
- ingest: multipart `businessId`, `file`, 선택 `label`. Response `{ run: { status, fetchedCount, acceptedCount, duplicateCount, errorCount, importBatchId, ... }, rowErrors: [] }`.
- dedupe 3단계: ①외부 ID(승인번호 등) → `EXT` 키(내용이 달라도 동일 ID면 중복) ②정규화 튜플 해시+파일 내 등장 순번 → `T` 키(파일명·행 순서 무관 내용 기반) ③기존 장부 `fingerprint` 충돌 → raw는 `LEDGER_DUPLICATE_EXCLUDED`로 보존하고 import에 넘기지 않는다.
- 파싱 실패 행은 원문을 raw `ERROR`로 보존하고 run은 `PARTIAL`. XLSX는 미지원(명시 거부). 인계는 수집 1회당 최대 2000행.
- 관련 코드: `EasyCollectionController`, `EasyCollectionIngestService`, `EasyCsvFileAdapter`, `EasyCollectionDedupeKeys`. 상세: `docs/easy/auto-collection/PHASE1_COLLECTION_FOUNDATION_IMPLEMENTATION.md`.

### ✅ GET /api/admin/easy/pl?businessId&year

- 목적: 연도 손익. 분개 기준 집계 + 장부 교차검증(`matchesLedger`, `journalBalanced`, `unpostedTxnCount`) + 월별 + 계정별 + 전년 비교. `businessId` 생략 시 전체 합산.
- 관련 코드: `EasyReportController`, `EasyReportService`.

### ✅ GET/POST /api/admin/easy/filing-references, DELETE /api/admin/easy/filing-references/{refId}

- 목적: 과거 신고 기준자료 수동 등록 (Library 자료, seed 없음). upsert body `{ businessId, fiscalYear, revenue?, expense?, incomeAmount?, source?, note? }` (사업체+연도 UNIQUE).
- 관련 코드: `EasyReportController`, `EasyReportService`.

### ✅ GET /api/admin/easy/filing-check?businessId&fiscalYear

- 목적: 장부 vs 신고자료 독립 비교. 라인별 `cause`(MATCHED/NEEDS_REVIEW/UNKNOWN). 역산하지 않는다.
- 관련 코드: `EasyReportController`, `EasyReportService`.

### ✅ GET /api/admin/easy/income-tax?year

- 목적: 종소세 준비 — 사업장별 분리 합산 + 주사업장(학원) 표시. `PREPARING`, 결정세액 미표시.
- 관련 코드: `EasyReportController`, `EasyReportService`.

### ✅ GET /api/admin/easy/income-tax/estimate?year&persons&yellowUmbrella&withheld

- 목적: 종소세 **참고 추정**. `income-tax`의 합산 손익(`combinedProfit`)을 세무조정 전 사업소득금액으로 보고 과세표준 → 산출세액 → 결정세액 → 납부세액 → 지방소득세 추정까지 단계별로 계산한다. 신고서가 아니며 `income-tax`의 「결정세액 미표시」 계약은 그대로다.
- Query: `year`(생략 시 올해), `persons`(기본공제 인원·본인 포함, 기본 1), `yellowUmbrella`(그해 노란우산 납입액, 기본 0), `withheld`(원천징수된 소득세 3%분, 기본 0).
- Response: `200 OK` — `year`, `rulesStatus`(확정/잠정), `businessIncome`, `steps[]{label, amount, formula, basis}`, `payableIncomeTax`, `payableLocalTax`, `payableTotal`, `yellowUmbrellaSaving`(노란우산 납입이 없을 때보다 줄어든 합계), `notes[]`.
- 규칙: `src/main/resources/easy/tax-rules/income-<연도>.json`(값마다 근거 조문). 규칙 파일이 없는 연도는 `400`. 다른 종합소득·감면·가산세·전자신고세액공제·부양가족 요건 판정은 넣지 않는다.
- 관련 코드: `EasyReportController`, `EasyIncomeTaxEstimator`.

### ✅ GET /api/admin/easy/tax-calendar?from&to&sincereCheck&semiAnnualWithholding

- 목적: 학원(면세 개인사업자) **세무 달력**. 기간 안의 신고·납부 기한을 날짜순으로 준다. 기한이 토·일요일·공휴일이면 다음 날로 미룬다(국세기본법 제5조①).
- Query: `from`·`to`(ISO 날짜, 생략 시 오늘(서울)부터 90일, 최대 400일), `sincereCheck`(성실신고확인대상이면 종소세 6월 30일, 기본 false), `semiAnnualWithholding`(원천세 반기납부 승인이면 매월 대신 1월·7월, 기본 false).
- 항목: 원천세(매월 10일), 간이지급명세서(매월 말일), 사업장현황신고(2월 10일), 지급명세서(3월 10일), 종소세·지방소득세(5월 31일 / 성실 6월 30일), 원천세 반기납부(1월·7월 10일), 중간예납(11월 30일).
- Response: `200 OK` — `from`, `to`, `items[]{date, originalDate, moved, key, title, basis, note, holidayChecked}`, `notes[]`. 거꾸로 된 기간·400일 초과는 `400`.
- 규칙·공휴일: `src/main/resources/easy/tax-rules/tax-calendar.json`(2025~2027년 공휴일). 공휴일표가 없는 해는 주말만 반영하고 `holidayChecked=false`. 부가세 기한은 넣지 않는다(학원 교습 면세).
- 관련 코드: `EasyReportController`, `EasyTaxCalendar`.

### ✅ POST /api/admin/easy/corrections/preview, GET /api/admin/easy/corrections/logs?businessId&txnId

- 목적: AI 수정 계약 — preview는 미적용 before/after + 변경점/경고, logs는 append-only 감사 로그. 수정·resolve·삭제 시 자동 기록된다.
- 관련 코드: `EasyAuditController`, `EasyAuditService`.

## 4. User API

### ✅ GET /api/me

- 목적: 현재 로그인 사용자의 개인정보 수정 화면 pre-fill 데이터 조회.
- 현재 사용처:
  - `templates/my_profile.html`
- 향후 사용 가능성:
  - React client
- 인증/권한: 인증 필요. `STUDENT`, `TUTOR` 허용. `ADMIN`은 403.
- Request: 없음.
- Response:
  - 성공: `200 OK`
    ```json
    {
      "userId": 1,
      "loginId": "student01",
      "role": "STUDENT",
      "name": "홍길동",
      "nickname": "길동",
      "email": "student@example.com",
      "phone": "010-0000-0000",
      "studentId": 10,
      "schoolName": "OO중학교",
      "grade": 2,
      "parentName": "학부모",
      "parentPhone": "010-1111-2222"
    }
    ```
  - `TUTOR` 및 학원 학생 상세가 없는 네이버 자기가입 `STUDENT`는 `studentId`, `schoolName`, `grade`, `parentName`, `parentPhone`이 `null`. 학생 상세 부재만으로 기본 프로필 조회를 거부하지 않는다.
  - 실패: 401, 403, 400.
- 관련 코드:
  - `MeController.getMyProfile`
  - `MyProfileResponse`

### ✅ PATCH /api/me

- 목적: 현재 로그인 사용자의 개인정보 수정. 학생 상세가 있는 `STUDENT`는 학생 정보도 함께 수정 가능. 학생 상세가 없는 네이버 회원은 이름·닉네임·이메일·연락처 등 기본 정보를 수정하며, 학교·학부모 정보 요청은 400으로 거부한다. 조회·수정 과정에서 학생 row를 자동 생성하지 않는다.
- 현재 사용처:
  - `templates/my_profile.html`
- 향후 사용 가능성:
  - React client
- 인증/권한: 인증 필요. `STUDENT`, `TUTOR` 허용. `ADMIN`은 403.
- Request:
  - JSON body. `loginId`, `role`은 받지 않는다. 모든 필드는 nullable이며 null이면 기존 값을 유지한다.
    ```json
    {
      "name": "홍길동",
      "nickname": "길동",
      "email": "student@example.com",
      "phone": "010-0000-0000",
      "currentPassword": "old-password",
      "newPassword": "new-password",
      "schoolName": "OO중학교",
      "grade": 2,
      "parentName": "학부모",
      "parentPhone": "010-1111-2222"
    }
    ```
- Response:
  - 성공: `200 OK`, body는 `GET /api/me`와 동일.
  - 실패: 401, 403, 400. `newPassword`가 있으면 `currentPassword` 검증 실패 시 400.
- 관련 코드:
  - `MeController.updateMyProfile`
  - `UpdateMyProfileRequest`

### ✅ DELETE /api/me

- 목적: 현재 로그인 사용자의 회원탈퇴.
- 현재 사용처:
  - `templates/my_profile.html`
- 향후 사용 가능성:
  - React client
- 인증/권한: 인증 필요. `STUDENT`, `TUTOR` 허용. `ADMIN`은 403.
- Request:
  - JSON body:
    ```json
    {
      "currentPassword": "plain-password"
    }
    ```
- Response:
  - 성공: `204 No Content`.
  - 실패: 401, 403, 400. 현재 비밀번호 불일치 시 400.
- 삭제 정책:
  - `users` 삭제를 루트로 수행하고 같은 트랜잭션에서 flush한다.
  - `STUDENT` 소유 데이터는 FK cascade로 삭제된다.
  - `TUTOR`가 배포자로만 연결된 `learning_materials.assigned_by`는 `NULL`로 남는다.
- 관련 코드:
  - `MeController.withdraw`
  - `WithdrawRequest`

### ✅ POST /api/users/students

- 목적: 학생 회원가입.
- 현재 사용처:
  - `templates/register.html`
  - `templates/tutor_dashboard.html`의 잔존 학생 생성 UI
- 향후 사용 가능성:
  - React client
- 인증/권한: public.
- Request:
  - JSON body:
    ```json
    {
      "loginId": "student01",
      "password": "plain-password",
      "name": "홍길동",
      "nickname": "길동",
      "email": "student@example.com",
      "phone": "010-0000-0000",
      "schoolName": "OO중학교",
      "grade": 2,
      "parentName": "학부모",
      "parentPhone": "010-1111-2222"
    }
    ```
- Response:
  - 성공: `200 OK`
    ```json
    {
      "userId": 1,
      "loginId": "student01",
      "name": "홍길동",
      "nickname": "길동",
      "displayName": "길동",
      "phone": "010-0000-0000",
      "role": "STUDENT"
    }
    ```
  - 실패: 400 text 가능.
- 관련 코드:
  - `UserController.createStudent`
  - `CreateStudentRequest`
  - `UserResponse`

### ✅ GET /api/users/check-login-id

- 목적: 회원가입 화면에서 loginId 중복 여부를 사전 확인한다. 학생/강사 통합 회원가입에서 공통 사용한다. 닉네임은 중복 허용 정책이므로 중복 확인 API를 제공하지 않는다.
- 현재 사용처:
  - `templates/auth/register.html`
- 인증/권한: public.
- Request:
  - Query parameters:
    - `loginId` required string — 확인할 아이디.
- Response:
  - 성공: `200 OK`
    ```json
    { "available": true }
    ```
- 관련 코드:
  - `UserController.checkLoginId`
  - `UserService.isLoginIdAvailable`

### ✅ GET /api/users/students

- 목적: 전체 학생 목록 조회.
- 현재 사용처:
  - ⚠️ 현재 주요 Admin 화면은 `/api/admin/students`를 사용. 이 endpoint는 Controller에는 존재하나 프론트 직접 사용은 확인되지 않음.
- 향후 사용 가능성:
  - React Admin client
- 인증/권한: 인증 필요. 주석상 ADMIN 전용이나 SecurityConfig path 기준으로는 `/api/users/students`는 인증만 필요하다. ⚠️ service/controller 가드 확인 필요.
- Request: 없음.
- Response:
  - 성공: `200 OK`
    ```json
    [
      {
        "studentId": 1,
        "userId": 1,
        "name": "홍길동",
        "loginId": "student01",
        "phone": "010-0000-0000",
        "schoolName": "OO중학교",
        "grade": 2,
        "parentName": "학부모",
        "parentPhone": "010-1111-2222"
      }
    ]
    ```
- 관련 코드:
  - `UserController.getAllStudents`
  - `StudentSummaryResponse`

### ✅ GET /api/users/students/me

- 목적: 현재 로그인한 학생 프로필 조회. Admin은 target user 임퍼소네이트 가능.
- 현재 사용처:
  - `templates/home.html`
  - `static/js/stdt_dashboard.js`
- 향후 사용 가능성:
  - React client session bootstrap
- 인증/권한: 인증 필요.
- Request:
  - Query parameters:
    - `targetUserId` optional number — ADMIN 임퍼소네이트용.
- Response:
  - 성공: `200 OK`
    ```json
    {
      "studentId": 1,
      "userId": 1,
      "name": "홍길동",
      "loginId": "student01",
      "phone": "010-0000-0000",
      "schoolName": "OO중학교",
      "grade": 2,
      "parentName": "학부모",
      "parentPhone": "010-1111-2222"
    }
    ```
  - 실패: 401, 403, 400 text 가능.
- 관련 코드:
  - `UserController.getMyStudentProfile`
  - `StudentSummaryResponse`


### ✅ POST /api/users/tutors

- 목적: 강사 회원가입. 학생 row를 만들지 않고 `users.role=TUTOR` 사용자만 생성한다.
- 현재 사용처:
  - `templates/auth/register.html`
- 향후 사용 가능성:
  - React 강사 온보딩 client
- 인증/권한: public.
- Request:
  - JSON body:
    ```json
    {
      "loginId": "tutor01",
      "password": "plain-password",
      "name": "강사",
      "nickname": "강사닉",
      "email": "tutor@example.com",
      "phone": "010-0000-0000"
    }
    ```
- Response:
  - 성공: `200 OK`
    ```json
    {
      "userId": 10,
      "loginId": "tutor01",
      "name": "강사",
      "nickname": "강사닉",
      "displayName": "강사닉",
      "phone": "010-0000-0000",
      "role": "TUTOR"
    }
    ```
  - 실패: 400 text 가능.
- 관련 코드:
  - `UserController.createTutor`
  - `CreateTutorRequest`
  - `UserService.createTutor`

## 5. Subject API

### ✅ GET /api/subjects

- 목적: 과목 마스터 조회.
- 현재 사용처:
  - `templates/admin/dashboard.html`
  - `templates/tutor_dashboard.html`
  - `templates/tutor_academy_setup.html`
- 향후 사용 가능성:
  - React client
  - Python server가 subject id/name lookup에 사용할 수 있음
- 인증/권한: public.
- Request: 없음.
- Response:
  - 성공: `200 OK`
    ```json
    [
      {
        "createdAt": "2026-05-23T00:00:00",
        "updatedAt": "2026-05-23T00:00:00",
        "createdBy": "system",
        "updatedBy": "system",
        "subjectId": 1,
        "nameEn": "English",
        "nameKo": "영어"
      }
    ]
    ```
    ⚠️ Entity를 직접 반환하므로 BaseEntity 필드 직렬화 포함 여부는 Jackson/JPA 설정에 따라 확인 필요.
- 관련 코드:
  - `SubjectController.getSubjects`
  - `Subject`

## 6. Admin API

### ✅ GET /api/admin/students

- 목적: Admin 대시보드 학생 목록 + 활동 요약 조회.
- 현재 사용처:
  - `templates/admin/students.html`
- 향후 사용 가능성:
  - React Admin client
- 인증/권한: `ROLE_ADMIN` 필요.
- Request: 없음.
- Response:
  - 성공: `200 OK`
    ```json
    [
      {
        "studentId": 1,
        "userId": 1,
        "loginId": "student01",
        "name": "홍길동",
        "schoolName": "OO중학교",
        "grade": 2,
        "sourceCount": 3,
        "conversationCount": 2,
        "createdAt": "2026-05-23T00:00:00"
      }
    ]
    ```
  - 실패: 401, 403.
- 관련 코드:
  - `AdminController.listStudents`
  - `AdminStudentSummary`

## 7. Conversation API

### ✅ POST /api/conversations

- 목적: 학생 대화 세션 생성.
- 현재 사용처:
  - `static/js/stdt_dashboard.js`
- 향후 사용 가능성:
  - React client
- 인증/권한: 인증 필요. STUDENT/ADMIN만 생성 가능. ADMIN은 `targetStudentId`로 임퍼소네이트 가능. TUTOR는 403(강사 전용 생성은 `POST /api/tutor/conversations`).
- Request:
  - Query parameters:
    - `targetStudentId` optional number — ADMIN 임퍼소네이트용.
  - Body 없음.
- Response:
  - 성공: `200 OK`
    ```json
    {
      "conversationId": 1,
      "title": "새 대화",
      "createdAt": "2026-05-23T00:00:00",
      "lastMessageAt": "2026-05-23T00:00:00",
      "sourceCount": 0,
      "messageCount": 0
    }
    ```
  - 실패: 401, 403, 400 text 가능.
- 관련 코드:
  - `ConversationController.create`
  - `ConversationSummaryResponse`

### ✅ GET /api/conversations

- 목적: 학생 대화 목록 조회.
- 현재 사용처:
  - `static/js/stdt_dashboard.js`
- 향후 사용 가능성:
  - React client
- 인증/권한: 인증 필요. STUDENT는 자기 목록, ADMIN은 `targetStudentId` 임퍼소네이트, TUTOR는 담당 학생(APPROVED) `targetStudentId` 지정 시 student-owned 목록 조회 가능.
- Request:
  - Query parameters:
    - `targetStudentId` optional number — ADMIN 임퍼소네이트/TUTOR 담당 학생 조회용.
- Response:
  - 성공: `200 OK`
    ```json
    [
      {
        "conversationId": 1,
        "title": "새 대화",
        "createdAt": "2026-05-23T00:00:00",
        "lastMessageAt": "2026-05-23T00:00:00",
        "sourceCount": 1,
        "messageCount": 2
      }
    ]
    ```
- 관련 코드:
  - `ConversationController.list`
  - `ConversationSummaryResponse`

### ✅ GET /api/conversations/{id}

- 목적: 대화 상세, 첨부 source, 메시지, 학생 정보 조회.
- 현재 사용처:
  - `static/js/conversation.js`
  - `static/js/conversation_dashboard.js`
  - `static/js/conversation_materials.js`
  - `static/js/conversation_report.js`
- 향후 사용 가능성:
  - React client
- 인증/권한: 인증 필요. 학생형 상세 API. `ConversationService.getDetail`에서 `requireStudentOwnedConversationAccess`로 학생 소유 대화만 허용한다. STUDENT=본인, ADMIN=통과, TUTOR=APPROVED 담당 학생 대화만 읽기 가능. tutor-owned id는 403.
- Request:
  - Path parameters:
    - `id` number — conversation id.
- Response:
  - 성공: `200 OK`
    ```json
    {
      "conversationId": 1,
      "title": "대화 제목",
      "createdAt": "2026-05-23T00:00:00",
      "student": {
        "studentId": 1,
        "name": "홍길동",
        "schoolName": "OO중학교",
        "grade": 2
      },
      "sources": [
        {
          "sourceId": 1,
          "fileName": "exam.pdf",
          "fileType": "PDF",
          "processingStatus": "COMPLETED",
          "contentKind": "EXAM_GRADED",
          "sourceType": "STUDENT_MATERIAL",
          "examId": 1,
          "examDisplayName": "OO중학교 2학년 MIDTERM 2026-1",
          "pageCount": 3
        }
      ],
      "messages": [
        {
          "messageId": 1,
          "role": "USER",
          "content": "질문",
          "createdAt": "2026-05-23T00:00:00"
        }
      ],
      "lessonId": 5,
      "lessonName": "고등 영어 내신반",
      "academyName": "테스트영어학원"
    }
    ```
  - `lessonId` / `lessonName` / `academyName`: nullable. APPROVED 신청으로 연결된 수업이 있을 때만 값이 채워짐. 없으면 `null`.
  - conversation dashboard는 `lessonName` 존재 여부로 lesson-linked 여부를 판단해 title/sidebar를 분기 렌더링한다.
- 관련 코드:
  - `ConversationController.detail`
  - `ConversationDetailResponse`
  - `LessonApplicationRepository.findFirstByConversation_ConversationIdAndStatusOrderByAppliedAtDesc`

### ✅ PATCH /api/conversations/{id}

- 목적: 학생이 본인 대화의 이름(대화명)을 직접 수정. 종합 현황판(`/conversation/dashboard`) 제목 옆 inline 편집(✎)에서 호출.
- 현재 사용처:
  - `static/js/conversation_dashboard.js` (`startTitleEdit`)
- 향후 사용 가능성:
  - React client inline 편집
- 인증/권한: 인증 필요. 학생형 수정 API. 소유 학생/ADMIN만 허용하며 TUTOR는 403. tutor-owned id도 403. `Conversation.title` 갱신(`updateTitle()`). `lessonName`은 lesson join 파생값이라 미수정.
- Request:
  - Path parameters:
    - `id` number — conversation id.
  - JSON body:
    - `title` string required — 새 대화명(trim 후 1~200자).
- Response:
  - 성공: `200 OK` — `{ "conversationId": 1, "title": "중간고사 대비" }`.
  - 실패: 400(빈/200자 초과), 401, 403(비소유자), 404.
- Redirect: 없음.
- 관련 코드: `ConversationController.updateTitle`, `ConversationService.updateTitle`, `UpdateConversationTitleRequest`, `ConversationTitleResponse`.

### ✅ POST /api/conversations/{id}/tutor-materials

- 목적: 강사/Admin이 학생 대화에 '시험대비 참고자료'(제출 불필요)를 업로드. `시험대비 자료`(`/conversation/tutor-materials`) 페이지에서 호출.
- 현재 사용처:
  - `static/js/conversation_tutor_materials.js` (`handleTutorUpload`)
- 향후 사용 가능성:
  - React client multipart upload
- 인증/권한: ADMIN/TUTOR 전용(`verifyAdminOrTutor`) + 대화 소유 검증(`verifyOwnsConversation` — TUTOR는 APPROVED 매칭 대화만). 학생 호출 시 403. 저장되는 Source는 `source_type=TUTOR_MATERIAL`, `content_kind=GENERAL` 고정, `uploaded_by`=호출 강사/Admin.
- Request:
  - Path parameters:
    - `id` number — conversation id.
  - Multipart form fields:
    - `files` file[] required — 1~20개 (PDF / JPG / PNG / WebP).
- Response:
  - 성공: `200 OK` — `POST /sources`와 동일한 `SourceAttachResponse[]` 형식.
  - 실패: 400(파일 없음/초과), 401, 403(학생 또는 비매칭 TUTOR), 404.
- Redirect: 없음.
- 관련 코드: `ConversationController.attachTutorMaterials`, `ConversationService.attachTutorMaterials`.
- 비고: 학생은 첨부된 TUTOR_MATERIAL을 `GET /api/sources/{sourceId}/file|download`로 열람한다 — `verifyOwnsSource`가 **conversation-scoped**로 확장되어, 업로더(강사)가 아니어도 본인 소유 대화에 첨부된 자료면 통과한다.

### ✅ POST /api/conversations/{conversationId}/consultation-materials

- 목적: 강사/Admin이 conversation 대시보드 "개별 상담 및 피드백" 카드에 상담 자료(파일만)를 업로드. 숙제/시험 매칭 없이 `conversation_sources`로 직접 매핑.
- 현재 사용처:
  - `static/js/conversation_dashboard.js` (`uploadConsultationMaterials`)
- 인증/권한: ADMIN/TUTOR 전용(`verifyAdminOrTutor`) + 대화 소유 검증(`verifyOwnsConversation` — TUTOR는 APPROVED 매칭 대화만). 학생 호출 시 403. 저장되는 Source는 `source_type=CONSULTATION`, `content_kind=GENERAL` 고정, `uploaded_by`=호출 강사/Admin.
- Request:
  - Path parameters:
    - `conversationId` number — conversation id.
  - Multipart form fields:
    - `files` file[] required — 1개 이상 (PDF / JPG / PNG / WebP).
- Response:
  - 성공: `200 OK` — `ConsultationMaterialResponse[]` (`{ sourceId, fileName, fileType, pageCount }`).
  - 실패: 400(파일 없음/형식 위반), 401, 403(학생 또는 비매칭 TUTOR), 404(대화 없음).
- Redirect: 없음.
- 관련 코드: `ConsultationMaterialController.upload`, `ConsultationMaterialService.upload`.
- 비고: 조회는 `GET /api/conversations/{id}`의 `sources`를 `sourceType=CONSULTATION`으로 필터, 썸네일/다운로드는 `GET /api/sources/{sourceId}/file|download?page=N`을 재활용한다(`verifyOwnsSource` conversation-scoped).

### ✅ DELETE /api/conversations/{conversationId}/consultation-materials/{sourceId}

- 목적: 강사(본인 담당)/Admin이 상담 자료를 물리삭제. Source + ConversationSource + 저장 파일 모두 제거.
- 현재 사용처:
  - `static/js/conversation_dashboard.js` (`deleteConsultationMaterial`)
- 인증/권한: ADMIN/TUTOR 전용(`verifyAdminOrTutor`) + 대화 소유 검증(`verifyOwnsConversation`). 학생 호출 시 403.
- Request:
  - Path parameters:
    - `conversationId` number — conversation id.
    - `sourceId` number — 삭제할 상담자료 source id.
- Response:
  - 성공: `204 No Content`.
  - 실패: 401, 403(학생 또는 비매칭 TUTOR), **404** — IDOR 가드: ① 이 conversation에 매핑되지 않은 sourceId, ② `source_type != CONSULTATION`(시험지/TUTOR_MATERIAL 등), ③ 미존재 sourceId. `deleteTrusted`(owner 검증 skip) 호출 전 위 가드가 유일 방어선이다.
- Redirect: 없음.
- 관련 코드: `ConsultationMaterialController.delete`, `ConsultationMaterialService.delete`, `ConversationSourceRepository.existsByConversationIdAndSourceId`.

### ✅ POST /api/conversations/{id}/sources

- 목적: 대화에 자료 파일 1개 이상 첨부. 업로드 후 분석 워크플로가 진행된다.
- 현재 사용처:
  - `static/js/conversation_upload.js`
- 향후 사용 가능성:
  - React client multipart upload
  - Python 분석 서버 연동 시 source 생성 트리거
- 인증/권한: 인증 필요. ADMIN은 `targetUserId` form field로 임퍼소네이트 가능.
- Request:
  - Path parameters:
    - `id` number — conversation id.
  - Multipart form fields:
    - `files` file[] required — 업로드 파일 1~N개.
    - `contentKind` optional enum — `GENERAL` 또는 `EXAM_BLANK`; 없으면 서버가 `GENERAL`로 처리.
    - `schoolName` optional string — 시험지 메타.
    - `grade` optional number — 시험지 메타.
    - `examType` optional enum — `MIDTERM`, `FINAL`, `MOCK`, `OTHER`.
    - `examYear` optional number.
    - `examSemester` optional number.
    - `targetUserId` optional number — ADMIN 임퍼소네이트용.
- Response:
  - 성공: `200 OK`
    ```json
    [
      {
        "sourceId": 1,
        "fileName": "exam.pdf",
        "fileType": "PDF",
        "fileSize": 123456,
        "processingStatus": "PENDING"
      }
    ]
    ```
  - 실패:
    - 400 rejected files JSON 가능.
    - 401, 403.
- 관련 코드:
  - `ConversationController.attachSources`
  - `SourceUploadRequest`
  - `SourceAttachResponse`

### ✅ POST /api/conversations/{id}/messages

- 목적: 대화 메시지 전송 후 assistant 응답 생성/저장.
- 현재 사용처:
  - `static/js/conversation.js`
- 향후 사용 가능성:
  - React chat client
- 인증/권한: 인증 필요. 학생/ADMIN형 메시지 API. TUTOR의 담당 학생(APPROVED) student-owned 접근은 읽기 전용이다. TUTOR는 tutor-owned 레코드 발송 시 `/api/tutor/conversations/{id}/messages`를 사용한다. tutor-owned id는 403.
- Request:
  - Path parameters:
    - `id` number — conversation id.
  - Query parameters:
    - `targetUserId` optional number — ADMIN 임퍼소네이트용.
  - JSON body:
    ```json
    {
      "content": "이 문제 설명해줘"
    }
    ```
- Response:
  - 성공: `200 OK`
    ```json
    {
      "userMessage": {
        "messageId": 1,
        "role": "USER",
        "content": "이 문제 설명해줘",
        "createdAt": "2026-05-23T00:00:00"
      },
      "assistantMessage": {
        "messageId": 2,
        "role": "ASSISTANT",
        "content": "풀이 내용",
        "createdAt": "2026-05-23T00:00:01"
      }
    }
    ```
  - 실패:
    - 409 source processing not complete JSON 가능.
    - 401, 403, 400 text 가능.
- 관련 코드:
  - `ConversationController.sendMessage`
  - `MessageRequest`
  - `MessageResponse`


## 7.1 Tutor Conversation API

강사 개인 작업용 대화 기록. `/api/tutor/conversations/**`는 `ROLE_TUTOR` + `AuthenticatedUserResolver.requireTutorOwnedConversationAccess/Manage`가 모두 필요하다. 학생 소유 id, 다른 강사 id, ADMIN 호출은 403. API는 `TutorConversationController`, 화면/redirect는 `TutorConversationPageController`가 담당한다.

### ✅ POST /api/tutor/conversations

- 목적: 강사 소유 기록 생성.
- 현재 사용처: `static/js/tutor_conversation_dashboard.js` (`createConversationAndOpen`)
- 인증/권한: TUTOR 본인만. `Conversation.forTutor(tutorUser, "새 강사 기록", null)`로 생성.
- Response: `200 OK` — `ConversationSummaryResponse` (`sourceCount=0`, `messageCount=0`, lesson fields null).
- 실패: 401, 403.
- 관련 코드: `TutorConversationController.create`, `ConversationService.createForTutor`.

### ✅ GET /api/tutor/conversations

- 목적: 강사 본인 기록 목록 조회.
- 현재 사용처: `static/js/tutor_conversation_dashboard.js` (`loadList`)
- 인증/권한: TUTOR 본인만. `tutor_user_id` 기준 최신순.
- Response: `200 OK` — `ConversationSummaryResponse[]`. `sourceCount`는 강사 기록에 첨부된 자료 수, lesson fields는 null.
- 실패: 401, 403.
- 관련 코드: `TutorConversationController.list`, `ConversationService.listForTutor`.

### ✅ GET /api/tutor/conversations/{id}

- 목적: 강사 기록 상세(업로드 자료 + 메시지 포함) 조회.
- 현재 사용처: `static/js/tutor_conversation_dashboard.js` (`openConversationDetail`, `refreshMaterials`), `static/js/conversation_materials.js`, `static/js/conversation.js`(tutor chat context)
- 인증/권한: TUTOR 본인 소유 tutor-owned id만. 학생 소유 id/다른 강사 id/ADMIN은 403.
- Response: `200 OK`
  ```json
  {
    "conversationId": 10,
    "title": "새 강사 기록",
    "createdAt": "2026-07-10T00:00:00",
    "student": null,
    "sources": [
      {
        "sourceId": 20,
        "fileName": "worksheet.pdf",
        "fileType": "PDF",
        "processingStatus": "COMPLETED",
        "contentKind": "GENERAL",
        "sourceType": "STUDENT_MATERIAL",
        "examId": null,
        "examDisplayName": null,
        "pageCount": 1
      }
    ],
    "messages": [],
    "lessonId": null,
    "lessonName": null,
    "academyName": null
  }
  ```
- 비고: 같은 `ConversationDetailResponse`를 쓰며 tutor-owned는 `student=null`, `lessonId/lessonName/academyName=null`이다. `sources`에는 강사 기록에 업로드한 자료가 포함된다.
- 관련 코드: `TutorConversationController.detail`, `ConversationService.getTutorDetail`, `ConversationDetailResponse`.

### ✅ PATCH /api/tutor/conversations/{id}

- 목적: 강사 기록명 변경.
- 현재 사용처: `static/js/tutor_conversation_dashboard.js` (`renameConversation`)
- 인증/권한: TUTOR 본인 소유 tutor-owned id만.
- Request: JSON `{ "title": "기록명" }` — trim 후 1~200자.
- Response: `200 OK` — `{ "conversationId": 10, "title": "기록명" }`.
- 실패: 400(빈/200자 초과), 401, 403.
- 관련 코드: `TutorConversationController.updateTitle`, `ConversationService.updateTutorTitle`.

### ✅ DELETE /api/tutor/conversations/{id}

- 목적: 강사 기록 삭제.
- 현재 사용처: `static/js/tutor_conversation_dashboard.js` (`deleteConversation`)
- 인증/권한: TUTOR 본인 소유 tutor-owned id만.
- Response: `204 No Content`.
- 실패: 401, 403.
- 관련 코드: `TutorConversationController.delete`, `ConversationService.deleteTutorConversation`.

### ✅ POST /api/tutor/conversations/{id}/sources

- 목적: 강사 소유 conversation 상세 대시보드에서 자료 업로드. 학생 `/conversation/dashboard`의 업로드 모듈을 endpoint만 바꿔 재사용한다.
- 현재 사용처: `static/js/tutor_conversation_dashboard.js`, `static/js/conversation_materials.js`, `static/js/conversation.js`(tutor chat context) + `static/js/conversation_upload.js` (`uploadUrl=/api/tutor/conversations/{id}/sources`).
- 인증/권한: TUTOR 본인 소유 tutor-owned id만. 학생 소유 id/다른 강사 id/ADMIN은 403.
- Request: `multipart/form-data`
  - `files`: 1~20개
  - `contentKind`: `GENERAL` 또는 `EXAM_BLANK` (없으면 `GENERAL`)
  - `schoolName`, `grade`: 시험지 저장 필수 메타. 강사 기록에서 누락하면 서버가 `schoolName=강사 학원명(없으면 강사 loginId)`, `grade=0`으로 보정.
  - `examType`, `examYear`, `examSemester`: 시험지 업로드 시 선택값. Claude 메타 추론이 꺼진 개발 환경에서는 강사 업로드 모달이 기본값(`OTHER`, 현재 연도, 현재 학기 추정)을 채워 보낸다.
- 저장: `SourceType=STUDENT_MATERIAL`, `uploaded_by`=호출 강사, `conversation_sources` 매핑 생성, `Conversation.metadata.sources` 갱신. 제목이 `새 강사 기록`이면 첫 파일명으로 갱신.
- Response: `200 OK` — `SourceAttachResponse[]`.
- 실패: 400(파일 없음/20개 초과), 401, 403.
- 관련 코드: `TutorConversationController.attachSources`, `ConversationService.attachTutorConversationSources`, `ConversationUpload`.

### ✅ POST /api/tutor/conversations/{id}/messages

- 목적: 강사 기록에 메시지 저장 + Claude 응답 저장.
- 현재 사용처: `static/js/conversation.js`의 tutor chat context (`/tutor/conversation/chat?id={id}`)
- 인증/권한: TUTOR 본인 소유 tutor-owned id만.
- Request: JSON `{ "content": "강사용 메모나 질문" }`.
- Response: `200 OK` — `MessageResponse` (`userMessage`, `assistantMessage`). 첫 메시지면 제목을 메시지 앞 30자로 갱신. 첨부 자료가 분석 중/PENDING_REVIEW이면 학생형 chat과 동일하게 전송을 차단한다.
- 실패: 401, 403, 409(자료 분석/검증 대기), 400 text 가능.
- 관련 코드: `TutorConversationController.sendMessage`, `ConversationService.sendTutorMessage`.

## 8. Source / Exam Review API

### ✅ GET /api/sources/pending-review

- 목적: 학생 대시보드의 검증 대기 시험지 목록 조회.
- 현재 사용처:
  - `static/js/stdt_dashboard.js`
- 향후 사용 가능성:
  - React student dashboard
- 인증/권한: 인증 필요. ADMIN은 `targetUserId` query로 임퍼소네이트 가능.
- Request:
  - Query parameters:
    - `targetUserId` optional number — ADMIN 임퍼소네이트용.
- Response:
  - 성공: `200 OK`
    ```json
    [
      {
        "sourceId": 1,
        "originalFileName": "graded-exam.jpg",
        "examId": 1,
        "examDisplayName": "OO중학교 2학년 MIDTERM 2026-1",
        "createdAt": "2026-05-23T00:00:00"
      }
    ]
    ```
- 관련 코드:
  - `SourceController.listPendingReview`
  - `PendingReviewSourceResponse`

### ✅ GET /api/sources/{sourceId}/exam-review

- 목적: 채점된 시험지 검증 페이지에 메타 + 분석 결과 제공.
- 현재 사용처:
  - `static/js/exam_review.js`
- 향후 사용 가능성:
  - React exam review page
- 인증/권한: 인증 필요. `ExamReviewService.review`에서 `authResolver.verifyOwnsSource`로 본인 자료 접근만 허용한다.
- Request:
  - Path parameters:
    - `sourceId` number.
- Response:
  - 성공: `200 OK`
    ```json
    {
      "sourceId": 1,
      "originalFileName": "graded-exam.jpg",
      "processingStatus": "PENDING_REVIEW",
      "contentKind": "EXAM_GRADED",
      "analysisResult": {
        "meta": {
          "school_name": "OO중학교",
          "grade": 2,
          "exam_type": "MIDTERM",
          "exam_year": 2026,
          "exam_semester": 1,
          "subject_id": 1
        },
        "matched_exam_id": 1,
        "questions": [
          {
            "question_no": 1,
            "question_label": "1",
            "question_text": "문항 내용",
            "question_type": "MULTIPLE_CHOICE",
            "choices": ["A", "B", "C", "D"],
            "correct_answer": "A",
            "student_answer": "B",
            "is_correct": false,
            "point": 3,
            "category": "grammar",
            "passage_ref": "P1"
          }
        ],
        "passages": [
          { "id": "P1", "content": "지문 내용" }
        ],
        "total_questions": 1,
        "correct_count": 0
      }
    }
    ```
  - 실패: 400 text 가능.
- 관련 코드:
  - `SourceController.getReview`
  - `ExamReviewResponse`
  - `ExamAnalysisResult`

### ✅ POST /api/sources/{sourceId}/exam-confirm

- 목적: 학생이 검증한 시험지 메타/채점 결과 확정. `questions`, `student_answers`, `student_scores`, `exams` 저장 및 source 완료 전이.
- 현재 사용처:
  - `static/js/exam_review.js`
- 향후 사용 가능성:
  - React exam review page
  - Python 분석 서버가 만든 결과의 최종 confirm API
- 인증/권한: 인증 필요. ADMIN은 `targetUserId` query로 임퍼소네이트 가능.
- Request:
  - Path parameters:
    - `sourceId` number.
  - Query parameters:
    - `targetUserId` optional number — ADMIN 임퍼소네이트용.
  - JSON body:
    ```json
    {
      "meta": {
        "schoolName": "OO중학교",
        "grade": 2,
        "examType": "MIDTERM",
        "examYear": 2026,
        "examSemester": 1
      },
      "answers": [
        {
          "questionNo": 1,
          "isCorrect": false,
          "point": 3
        }
      ]
    }
    ```
- Response:
  - 성공: `200 OK`
    ```json
    {
      "sourceId": 1,
      "examId": 1,
      "scoreId": 1,
      "totalQuestions": 20,
      "correctCount": 15,
      "dedupMatched": true
    }
    ```
  - 실패: 401, 403, 400 text 가능.
- 관련 코드:
  - `SourceController.confirm`
  - `ExamConfirmRequest`
  - `ExamConfirmResponse`

### ✅ DELETE /api/sources/{sourceId}

- 목적: 자료 영구 삭제. 관련 매핑/답안/점수/storage 파일 정리.
- 현재 사용처:
  - `static/js/conversation_dashboard.js`
  - `static/js/conversation_materials.js`
- 향후 사용 가능성:
  - React materials page
- 인증/권한: 인증 필요. `SourceService.delete`에서 `authResolver.verifyOwnsSource`로 본인 자료 접근만 허용한다.
- Request:
  - Path parameters:
    - `sourceId` number.
- Response:
  - 성공: `204 No Content`, body 없음.
  - 실패: 401, 403/400 text 가능.
- 관련 코드:
  - `SourceController.deleteSource`
  - `SourceService.delete`

### ✅ GET /api/sources/{sourceId}/file

- 목적: 라이트박스 미리보기용 이미지 bytes 제공 (JPEG, 애니메이션은 GIF/WebP 원본 포맷).
- 현재 사용처:
  - `static/js/conversation.js`
  - `static/js/conversation_materials.js`
- 향후 사용 가능성:
  - React file preview
- 인증/권한: 인증 필요. `authResolver.verifyOwnsSource(src)`로 본인 자료 검증.
- Request:
  - Path parameters:
    - `sourceId` number.
  - Query parameters:
    - `page` optional number, default `1`. PDF 변환 이미지 페이지 번호. IMAGE는 무시.
- Response:
  - 성공: `200 OK`, `Content-Type`은 저장 포맷에 따라 `image/jpeg` / `image/gif` / `image/webp`, body `byte[]`, header `Cache-Control: private, max-age=300`.
  - Content-Type은 저장 키의 확장자에서 판정한다(`ImageSanitizer.contentTypeForStorageKey`). PDF 페이지는 항상 JPEG.
  - 실패: 404 body 없음, 403 text 가능.
- 관련 코드:
  - `SourceController.getFile`

### ✅ GET /api/sources/{sourceId}/download

- 목적: 학생 자료 페이지 단위 다운로드 (JPEG, 애니메이션은 GIF/WebP 원본 포맷).
- 현재 사용처:
  - `static/js/conversation.js`
  - `static/js/conversation_materials.js`
- 향후 사용 가능성:
  - React file download
- 인증/권한: 인증 필요. `authResolver.verifyOwnsSource(src)`로 본인 자료 검증.
- Request:
  - Path parameters:
    - `sourceId` number.
  - Query parameters:
    - `page` optional number, default `1`.
- Response:
  - 성공: `200 OK`, `Content-Type`은 저장 포맷에 따라 `image/jpeg` / `image/gif` / `image/webp`, body `byte[]`, headers:
    - `Cache-Control: private, no-store`
    - `Content-Disposition: attachment; filename="..."; filename*=UTF-8''...`
  - 실패: 404 body 없음, 403 text 가능.
- 관련 코드:
  - `SourceController.downloadFile`

## 9. Dashboard Data API

### ✅ GET /api/conversations/{id}/weakness

- 목적: 대화에 첨부된 시험지 기준 카테고리별 정답률 radar 데이터 조회.
- 현재 사용처:
  - `static/js/conversation_dashboard.js`
- 향후 사용 가능성:
  - React conversation dashboard
- 인증/권한: 인증 필요. `WeaknessAnalysisService.analyzeForConversation`에서 `authResolver.verifyOwnsConversation`으로 본인 대화 접근만 허용한다.
- Request:
  - Path parameters:
    - `id` number — conversation id.
- Response:
  - 성공: `200 OK`
    ```json
    {
      "categories": [
        {
          "categoryNameEn": "grammar",
          "categoryNameKo": "문법",
          "total": 10,
          "correct": 7,
          "accuracyPercent": 70.0
        }
      ]
    }
    ```
- 관련 코드:
  - `DashboardController.getWeakness`
  - `WeaknessRadarResponse`

### ✅ GET /api/conversations/{id}/wrong-answers

- 목적: 대화에 첨부된 시험지에서 학생이 틀린 문제를 시험별 그룹으로 묶어 반환. 오답노트 페이지 본문 데이터.
- 현재 사용처:
  - `static/js/conversation_review.js`
- 향후 사용 가능성:
  - React conversation review page
  - Admin이 학생 약점 분석 후 맞춤 학습자료 부여 흐름의 기초 데이터 (후속 §5.5 예정)
- 인증/권한: 인증 필요. `WrongAnswerService.analyzeForConversation`에서 `authResolver.verifyOwnsConversation`으로 본인 대화 접근만 허용. ADMIN은 임퍼소네이트로 통과.
- Request:
  - Path parameters:
    - `id` number — conversation id.
- Response:
  - 성공: `200 OK`
    ```json
    {
      "exams": [
        {
          "examId": 1,
          "examDisplayName": "OO중학교 2학년 MIDTERM 2026-1",
          "wrongCount": 2,
          "totalCount": 10,
          "questions": [
            {
              "questionId": 50001,
              "questionLabel": "1",
              "orderNum": 1,
              "questionText": "문항 내용",
              "questionType": "MULTIPLE_CHOICE",
              "choices": "[\"A\", \"B\", \"C\", \"D\"]",
              "correctAnswer": "A",
              "studentAnswer": "B",
              "explanation": "해설 (nullable)",
              "categoryNameEn": "grammar",
              "categoryNameKo": "문법",
              "point": 3
            }
          ]
        }
      ]
    }
    ```
    - `exams`: 시험별 그룹. `order_num` 순으로 정렬된 오답 카드 목록을 포함한다.
    - `wrongCount`: 그룹 내 오답 수. `totalCount`: 그 시험의 학생 답안 총 개수(정답 + 오답).
    - `choices`: DB에 저장된 JSON 문자열 그대로(`questions.choices` raw). 프론트가 `JSON.parse`해서 사용한다. 단답형이면 null.
    - `categoryNameEn` / `categoryNameKo`: 매핑되지 않은 문제는 null — 프론트는 "기타"로 표시한다.
  - 실패: 401, 403.
- 빈 케이스: 첨부된 시험지가 없거나 모두 정답이면 `{ "exams": [] }` 반환.
- 관련 코드:
  - `DashboardController.getWrongAnswers`
  - `WrongAnswerService`
  - `WrongAnswerResponse`

### ✅ GET /api/students/{studentId}/score-timeline

- 목적: 학생 시험 점수 시계열 line chart 데이터 조회.
- 현재 사용처:
  - `static/js/conversation_dashboard.js`
- 향후 사용 가능성:
  - React student/conversation dashboard
- 인증/권한: 인증 필요. 학생은 자기 `studentId`만 가능, ADMIN은 path `studentId`로 임퍼소네이트 가능.
- Request:
  - Path parameters:
    - `studentId` number.
- Response:
  - 성공: `200 OK`
    ```json
    {
      "points": [
        {
          "examId": 1,
          "examDisplayName": "OO중학교 2학년 MIDTERM 2026-1",
          "examType": "MIDTERM",
          "examDate": "2026-05-23",
          "totalQuestions": 20,
          "correctCount": 15,
          "totalPoints": 100,
          "earnedPoints": 75,
          "accuracyPercent": 75,
          "confirmedAt": "2026-05-23T00:00:00"
        }
      ]
    }
    ```
  - 실패: 401, 403, 400 text 가능.
- 관련 코드:
  - `DashboardController.getScoreTimeline`
  - `ScoreTimelineResponse`


## 10. Academy / Lesson API

### ✅ GET /api/academies

- 목적: 공개 Academy 목록 조회. 카드 목록 UI에서 로고, 이름, 지역, 과목, 대상 학년을 표시한다.
- 현재 사용처: 없음(목록 화면은 2026-12-27에 내림)
- 향후 사용 가능성:
  - React public academy marketplace/list
- 인증/권한: public. `PUBLISHED` Academy만 반환한다.
- Request query parameters:
  - `subjectId` optional integer
  - `targetGroup` optional enum `ELEMENTARY | MIDDLE | HIGH | UNIVERSITY | ADULT`
  - `city` optional string
  - `district` optional string
- Response:
  - 성공: `200 OK`, `AcademyListResponse[]`
  - 각 item: `academyId`, `slug`, `name`, `logoUrl`, `subjects`, `targetGroups`, `regions`
  - `targetGroups`는 저장 순서와 무관하게 항상 `ELEMENTARY → MIDDLE → HIGH → UNIVERSITY → ADULT` 순으로 정렬해 응답한다(`TargetGroup.canonicalOrder`). 배지 표기 순서를 화면마다 고정하기 위한 서버 보장이다.
- 관련 코드:
  - `AcademyController.listPublicAcademies`
  - `AcademyService.listPublic`
  - `AcademyRepository.findPublicList`
  - `AcademyListResponse`

### ✅ GET /api/academies/{slug}

- 목적: 공개 Academy 상세와 `sec-lessons`의 접이식 탭 프리뷰에 사용할 공개 수업상품 목록 조회.
- 현재 사용처:
  - `templates/academy_public.html`
  - `static/js/academy_public.js`
- 향후 사용 가능성:
  - 학생 검색/마켓플레이스 client
- 인증/권한: public. `PUBLISHED` Academy만 반환, 없으면 404.
- Request:
  - Path variable: `slug`
- Response:
  - 성공: `200 OK`, `AcademyResponse` with `lessons`. storage key와 수업 작성용 내부 메타데이터 `creationKey`, `authoringRevision`은 JSON property 자체를 응답하지 않는다.
  - `targetGroups`는 저장 순서와 무관하게 항상 `ELEMENTARY → MIDDLE → HIGH → UNIVERSITY → ADULT` 순으로 정렬해 응답한다(`TargetGroup.canonicalOrder`). hero 대상 배지 순서가 공개 페이지/Builder에서 동일하게 보이도록 하는 보장이다.
- 관련 코드:
  - `AcademyController.getPublicAcademy`
  - `AcademyService.getPublic`
  - `AcademyResponse`, `LessonResponse`

### ✅ GET /api/academies/{slug}/visits

- 목적: 공개 Academy의 오늘·누적·최근 7일 방문 횟수 조회. 소유 강사/Admin 화면 확인은 카운터를 늘리지 않는다.
- 인증/권한: public. `PUBLISHED && visible` Academy만 조회, 없으면 404.
- Response: `200 OK` + `{ today, total, recentDays: [{ date, count }] }`. 최근 7일은 방문이 없는 날짜도 `0`으로 포함한다.
- 관련 코드: `AcademyController.getVisitStatistics`, `AcademyVisitStatisticsService`.

### ✅ POST /api/academies/{slug}/visits

- 목적: 공개 Academy 방문을 기록하고 갱신된 통계를 반환한다.
- 인증/권한: public. `PUBLISHED && visible` Academy만 기록한다.
- 중복 정책: 서버 HTTP 세션·Academy·`Asia/Seoul` 날짜별 1회. 같은 세션의 새로고침은 증가하지 않는다.
- 개인정보: IP, User-Agent, 브라우저 ID를 저장하지 않는다.
- Response: GET과 같은 `AcademyVisitStatisticsResponse`.
- 관련 코드: `AcademyController.recordVisit`, `AcademyDailyVisitRepository.increment`.

### ✅ GET /api/admin/academies (방문 통계 포함)

- 기존 Academy/수업 노출 관리 응답의 각 Academy에 `visitStatistics`를 포함한다.
- Admin은 숨김 Academy를 포함한 모든 학원의 오늘·누적·최근 7일 통계를 확인한다.

### ✅ GET /api/academies/{slug}/logo

- 목적: 공개 Academy 로고 조회 (JPEG, 애니메이션은 GIF/WebP). storage key는 노출하지 않는다.
- 현재 사용처:
  - `static/js/academy_public.js`
  - `static/js/tutor_academy.js`
- 향후 사용 가능성:
  - React public academy card/list
- 인증/권한: public. `PUBLISHED` Academy만 조회.
- Request: Path variable `slug`.
- Response: 성공 `200 OK`, `Content-Type`은 저장 포맷에 따라 `image/jpeg` / `image/gif` / `image/webp`, body bytes. 실패 404.
- 관련 코드: `AcademyController.getPublicLogo`, `AcademyService.readPublicLogo`

### ✅ GET /api/academies/{slug}/cover

- 목적: 공개 Academy 커버 조회 (JPEG, 애니메이션은 GIF/WebP). 커버가 없으면 404.
- 현재 사용처:
  - `static/js/academy_public.js`
  - `static/js/tutor_academy.js`
- 향후 사용 가능성:
  - React public academy page
- 인증/권한: public. `PUBLISHED` Academy만 조회.
- Request: Path variable `slug`.
- Response: 성공 `200 OK`, `Content-Type`은 저장 포맷에 따라 `image/jpeg` / `image/gif` / `image/webp`, body bytes. 실패 404.
- 관련 코드: `AcademyController.getPublicCover`, `AcademyService.readPublicCover`

### ✅ GET /api/academies/{slug}/layout

- 목적: 공개 Academy 페이지의 해석된 레이아웃(schema + blocks) 조회. React 공개 preview 렌더용. 저장 레이아웃이 없는 레거시 Academy도 기본 레이아웃을 결정적으로 반환한다. 기존 SSR `/academies/{slug}/preview`와 동일 데이터의 JSON 버전.
- 현재 사용처:
  - (신규) React public academy preview
- 인증/권한: public. `PUBLISHED` Academy만 조회(`getPublishedEntity`). `/api/academies/**` GET permitAll 규칙에 포함.
- Request: Path variable `slug`.
- Response: `AcademyPageLayoutSchema` = `{ version: int, blocks: [...] }`. 실패 404(미공개/없음).
- 관련 코드: `AcademyController.getPublicLayout`, `AcademyService.getPublishedEntity`, `AcademyPageLayoutService.resolveLayoutSchema`

### ✅ GET /api/tutor/academy/me

- 목적: 로그인한 TUTOR의 Academy 관리 데이터 조회. 본인 Academy가 없으면 `204 No Content`.
- 현재 사용처:
  - `static/js/tutor_academy.js`
  - `static/js/tutor_academy_setup.js`
  - `static/js/lesson_product_editor.js` — `204`이면 unattached draft를 만들지 않고 `/builder`로 이동. `pageSettings.builderDraft.lessonsLayout == 'horizontal'`이면 편집기 미리보기를 공개 storefront와 같은 `programCardHtml`로 렌더한다(V2-7).
  - ~~`static/js/landing_publish.js`~~ — 구 랜딩 발행 폼 전용. 2026-08 Build It 랜딩 개편으로 `/`에서 더 이상 로드하지 않는다(파일은 정리 대상으로 남겨둠). 개편 랜딩의 "Build It 시작하기"는 `static/js/landing_buildit.js`가 `GET /api/auth/me`만 확인해 TUTOR면 `/builder`, 아니면 `/register?returnUrl=/builder`로 보낸다.
- 향후 사용 가능성:
  - React tutor dashboard bootstrap
- 인증/권한: `ROLE_TUTOR` + 서비스 owner guard.
- Request: 없음.
- Response: Academy가 있으면 `200 OK` + `AcademyResponse`, 없으면 `204 No Content`. 관리 응답의 `lessons`는 `HIDDEN`을 제외한 `DRAFT`/`PUBLISHED` 수업을 포함하고, 각 수업의 `creationKey`와 유효 `authoringRevision`(레거시 null은 `0`)을 반환한다.
- 관련 코드: `AcademyController.getMyAcademy`, `AcademyService.getMine`

### ✅ GET /api/tutor/academy/access-statistics

- 목적: TUTOR 본인 Academy의 ALB 요청 기반 누적·일별 접근 통계를 조회한다.
- 인증/권한: `ROLE_TUTOR` + 본인 Academy owner guard.
- Query: `days` optional, 기본 `30`, 허용 범위 `1~90`.
- Response: `200 OK`
  - `{ "metric": "alb_successful_root_requests", "total": 123, "daily": [{"date":"2026-08-03","count":4}], "lastAggregatedAt":"...Z" }`
  - 요청이 없던 날짜도 `count: 0`으로 채운다.
- 집계 정의: 성공(`200~399`)한 `GET https://{handle}.feel2real.co.kr/` 요청 수. 사람·순방문자·세션 수가 아니다.
- handle 변경: 요청 시점의 handle 이력을 `academy_id`로 해석하므로 기존 누적·일별 통계를 유지한다.
- 관련 코드: `AcademyAccessStatisticsController`, `AcademyAccessStatisticsQueryService`

### ✅ POST /api/tutor/academy

- 목적: TUTOR 본인 Academy 생성. 로고를 생략하면 서버가 기본 로고를 저장하며, 생성 결과는 즉시 PUBLISHED. handle을 생략하면 서버가 임시 공개주소(`academy-{userId 해시}`)를 자동 부여한다.
- **하나의 경로/서비스(`create`)를 Content-Type으로 분기한다** — 로고 파일 업로드는 multipart, 로고 없는 일반 클라이언트는 JSON도 가능하다. `/builder` 최초 발행은 로고 선택 여부와 무관하게 `academy` JSON part를 담은 multipart를 사용하고, 로고가 있으면 `logo` part를 추가한다. 별도 `/publish` 엔드포인트는 없다.
- 현재 사용처:
  - `static/js/tutor_academy_setup.js` (multipart)
  - `templates/public/landing.html` 발행 폼 (JSON)
- 향후 사용 가능성:
  - React tutor onboarding, LLM 클라이언트(JSON)
- 인증/권한: `ROLE_TUTOR`. 이미 Academy가 있으면 **`409 Conflict`**.
- Request (둘 중 하나):
  - **`multipart/form-data`** parts:
    - `academy`: JSON `{ name, handle, intro, subjectIds, targetGroups, regions }`
      - `handle`: optional. 비우면 서버가 `academy-{hash}` 임시값을 생성한다. 입력하면 3~30자 소문자/숫자/하이픈, 예약어/중복 차단.
      - `intro`: required, max 1000자
      - `regions`: 1~3개. SSR은 시/구 드롭다운으로 입력하며 구/군 미선택 시 `ALL` 저장
    - `logo`: image file, optional. 미첨부/null이면 서버가 기본 JPEG 로고를 `FileStorage`에 저장해 `logoStorageKey`를 채운다.
    - `cover`: image file, optional
  - **`application/json`** body `{ name, handle, intro, subjectIds, targetGroups, regions }`:
    - 필수값은 multipart와 동일(`targetGroups`·`regions`는 hero badge 공개 렌더 → 폼에서 수집).
    - 랜딩 발행 폼은 handle을 보내지 않는다. 서버가 임시 handle을 자동 부여하고, 사용자는 `/tutor/academy/setup`에서 이후 수정한다.
    - 로고/커버 입력 없음 → 로고는 서버 기본 로고, 커버는 null. `/builder`에서 발행 전 선택한 로고는 같은 multipart `POST`의 `logo` part로 저장하며, 이후 multipart `PUT`으로 교체 가능.
- Response: 성공 `200 OK`, `AcademyResponse`.
- 관련 코드: `AcademyController.createAcademy`(multipart)·`createAcademyJson`(JSON), `AcademyService.create`

### ✅ PUT /api/tutor/academy

- 목적: TUTOR 본인 Academy 수정. 기존 로고가 있으면 logo part 생략 가능. 공개주소(handle)는 setup 화면에서 수정 가능하며, 새 값은 형식/예약어/중복 검증을 통과해야 한다.
- 현재 사용처:
  - `static/js/tutor_academy_setup.js` — multipart 기본정보/이미지 수정
  - `static/js/academy_builder.js` — `/builder` 텍스트 inline 편집(학원명/소개/상세 소개/커리큘럼 통합 제목/히어로 지표), 공개 주소(handle) 편집, 기본 데이터 모달(수업대상/과목/지역), 로고 이미지 저장. 기존 subjectIds/pageSettings 등 필수값은 SSR Academy JSON에서 보존해 함께 전송한다.
- 향후 사용 가능성:
  - React tutor settings
- 인증/권한: `ROLE_TUTOR` + owner guard.
- Request: `POST /api/tutor/academy`와 동일한 구조.
  - `multipart/form-data`: setup 화면 기본정보/이미지 수정, Builder 로고 이미지 수정.
  - `application/json`: Builder 텍스트 inline 저장처럼 파일 변경 없이 기존 필수값을 보존해 수정.
- Response: 성공 `200 OK`, `AcademyResponse`.
- 관련 코드: `AcademyController.updateAcademy`(multipart), `AcademyController.updateAcademyJson`(JSON), `AcademyService.update`

### ✅ PUT /api/tutor/academy/page-settings

- 목적: Builder에서 공개 페이지 표시 설정을 부분 업데이트한다. 현재 사용 범위는 섹션 표시/숨김(`sectionVisibility`), 레이아웃 탭 섹션 순서(`sectionOrder`), 외부 연동 URL(`blogUrl`/`naverMapUrl`), 학원별 공개 footer 사업자 정보(`businessInfo`)다. `heroYoutubeUrl` 필드는 하위 호환으로 계속 받는다. Builder 상세 문구, 대표 수업 선택(`builderDraft.featuredLessonIds`, lesson ID 최대 4개 쉼표 결합), 홈페이지 업로드 영상 선택(`builderDraft.heroVideoId`/`principalVideoId`), 히어로 지표(`builderDraft.monthlyTuition`, `builderDraft.scoreImprovement`, `builderDraft.operationYears`), 섹션별 독립 제목(`builderDraft.videosSectionTitle`·`socialSectionTitle` — 미설정 시 프런트가 학원명 파생값/고정 문구로 fallback, 마이그레이션 불필요. GNB는 기존 `headerTitle`, 커리큘럼은 기존 `curriculumTitle`), Education Storefront 문구(`builderDraft.featuredEyebrow`/`featuredTitle`/`featuredDescription`/`featuredItem1..4`/`featuredCtaLabel`, `builderDraft.aiProcessEyebrow`/`aiProcessTitle`/`aiProcessDescription`/`aiProcessStep1..5`/`aiProcessNote` — 전부 재사용 가능한 generic key로 학교명·연도·학원명을 하드코딩하지 않는다)는 허용 key/길이 검증 후 `POST/PUT /api/tutor/academy`의 `pageSettings` payload로 저장한다.
- 현재 사용처:
  - `static/js/academy_builder.js` — `/builder` 블록 탭의 실제 데이터 섹션(`sec-intro`, `sec-principal`, `sec-lessons`, `sec-social`) 표시 토글. 기존 Academy는 이 endpoint로 즉시 저장하고, 신규 발행 전 Academy는 `POST /api/tutor/academy`의 `pageSettings.sectionVisibility`에 포함한다. 미래 5개 섹션(`sec-reviews`/`sec-curriculum`/`sec-effect`/`sec-market`/`sec-payment`)은 모든 정상 write payload에서 명시적 `false`로 정규화한다.
  - `static/js/academy_builder.js` — `/builder` 레이아웃 탭 up/down 버튼. 기존 Academy는 `{sectionOrder:[...]}`만 보내 즉시 저장하고, 신규 발행 전 Academy는 `pageSettings.sectionOrder`에 포함한다.
  - `static/js/academy_builder.js` — 히어로/원장 영상 영역 클릭 → 업로드 영상 또는 YouTube 선택 → 기존 Academy는 상단 발행의 Full PUT으로, 신규 발행 전 Academy는 pending payload로 저장한다. `sec-social`의 네이버 블로그/지도 URL 등록 버튼은 각각 `blogUrl`/`naverMapUrl` 하나씩만 저장하고, 저장 URL은 썸네일형 프리뷰 카드로 표시하며, Builder preview에서는 클릭 시 실제 이동 대신 URL 수정 모달을 연다.
  - `static/js/academy_builder.js` — Builder preview의 fixed-chrome footer 또는 특정 값 텍스트를 클릭하면 상호명·대표·주소·사업자등록번호·통신판매업신고번호·전화·이메일 7개 값만 다른 섹션과 같은 field-scoped `contenteditable` 상태와 노란색 테두리로 표시한다. 별도 form/modal은 열지 않으며 footer 우상단 Apply 컨트롤로 반영한다. 사업자등록번호 입력은 숫자만 취해 최대 10자리까지 `000-00-00000` 형식으로 자동 포맷한다. 기존 Academy는 `businessInfo`를 즉시 저장하고, 신규 발행 전 Academy는 authoritative `pendingAcademyPublish.pageSettings.businessInfo`에 포함한다. 공개 홈과 해당 Academy 블로그 목록/상세가 같은 값을 렌더한다.
- 인증/권한: `ROLE_TUTOR` + owner guard.
- Request JSON:
  - `{ "sectionVisibility": { "sec-intro": true, "sec-principal": true, "sec-lessons": true, "sec-social": false, "sec-reviews": false, "sec-curriculum": false, "sec-effect": false, "sec-digitaltwin": false, "sec-market": false, "sec-payment": false } }`
  - `{ "sectionOrder": ["sec-hero", "sec-intro", "sec-principal", "sec-videos", "sec-reviews", "sec-lessons", "sec-curriculum", "sec-effect", "sec-digitaltwin", "sec-market", "sec-payment", "sec-social"] }
  - `{ "naverMapUrl": "https://map.naver.com/p/entry/place/1422644365" }`
  - `{ "heroYoutubeUrl": "https://www.youtube.com/watch?v=VIDEO_ID" }`
  - `{ "businessInfo": { "businessName": "샘플 영어학원", "representative": "대표자명", "address": "00시 00구 00로 00", "businessRegistrationNumber": "000-00-00000", "mailOrderRegistrationNumber": "0000-00-0000-0000", "phone": "000-0000-0000", "email": "academy@example.com" } }`
  - `blogUrl`, `storeUrl`, `naverMapUrl`, `heroYoutubeUrl`, `sectionVisibility`, `sectionOrder`, `businessInfo`가 `null`/미포함이면 부분 업데이트에서 기존 값을 유지한다. Full `PUT /api/tutor/academy`도 구형 client가 `pageSettings` 또는 `businessInfo`를 생략하면 기존 businessInfo를 보존한다. 7개 direct field를 명시적으로 빈 문자열로 보내면 raw blank로 clear한다.
  - `businessInfo`의 null/누락/빈 문자열은 공개 렌더에서 필드별 마스킹 dummy로 fallback하며, dummy는 저장 payload로 역유입되지 않는다. 상호명 fallback만 Academy 이름을 사용하고 공용 랜딩의 실제 사업자 정보는 복사하지 않는다.
  - 예외: 공개 홈 우상단 `상담 신청` 모달의 `tel:`/`mailto:` 링크는 마스킹 dummy를 쓰지 않는다. `phone`/`email` 중 nonblank 값만 옵션으로 노출하고 둘 다 blank면 모달을 열지 않는다(기존 데모 안내 유지). → [FLOWS.md](FLOWS.md) §5.5
  - Builder의 `상담 신청` 연락처 모달도 endpoint를 추가하지 않고 이 `PUT /api/tutor/academy/page-settings`의 `businessInfo`를 그대로 쓴다. `phone`/`email`만 바꾸고 나머지 5개 field는 현재 값을 함께 실어 보낸다(부분 payload를 보내면 생략한 field가 blank로 clear된다). 전화 형식(`0` 시작 9~11자리, 서울 `02`=2-3-4/2-4-4, 그 외=3-3-4/3-4-4)과 이메일 형식은 **client 검증**이며 서버 계약은 기존 길이/이메일 검증 그대로다. → [FLOWS.md](FLOWS.md) §5.5
  - `businessInfoUrl`은 response/legacy JSON 호환 field로만 유지한다. Request에 임의 URL이 있어도 무시하며, nonblank 사업자등록번호에서 숫자 10자리를 추출해 서버가 `https://www.ftc.go.kr/bizCommPop.do?wrkr_no={digits}`로 canonicalize한다. Blank 등록번호는 저장 URL이 null이고 화면에서만 masked FTC link를 사용한다. Invalid legacy 번호는 번호는 표시하되 FTC navigation을 만들지 않으며, 새 write는 invalid digit count를 거부한다. `email` 형식과 각 field 최대 길이도 검증한다. `storeUrl`은 기존 데이터 호환용으로 유지하고, Builder UI의 지도 링크는 `naverMapUrl`을 우선 사용한다. 공개 주소(handle)는 `/builder` 브라우저 URL 영역에서 수정하되 저장은 기존 `POST/PUT /api/tutor/academy`의 `handle` 필드를 사용하고, 모달의 `중복확인` 버튼 및 적용 시 기존 `GET /api/tutor/academy/handle-available`로 unique 여부를 확인한다.
  - `sectionOrder` canonical default full order는 `sec-hero`, `sec-featured`, `sec-intro`, `sec-principal`, `sec-philosophy`, `sec-videos`, `sec-reviews`, `sec-lessons`, `sec-curriculum`, `sec-effect`, `sec-digitaltwin`, `sec-market`, `sec-payment`, `sec-social`이다. non-null이면 null/unknown/duplicate id, hero 포함 시 첫 번째 아님을 400으로 거부한다. **관리 섹션 누락은 더 이상 400이 아니다** — 서버가 빠진 섹션을 canonical 위치에 채워 넣어 완전한 순서로 저장한다(`normalizeSectionOrderForWrite`). 서버 목록과 3개 JS 파일(`academy_public.js`/`academy_builder.js`)의 목록이 어긋나도 옛/캐시된 클라이언트의 레이아웃 저장이 깨지지 않게 하는 안전장치다.
  - Builder 블록 탭은 실제 데이터 섹션만 토글한다. 미래 5개 섹션(`sec-reviews`/`sec-curriculum`/`sec-effect`/`sec-market`/`sec-payment`)은 legacy true/null/누락에도 effective OFF이고 Builder 진입 시 별도 write를 발생시키지 않는다. Education Storefront 섹션 `sec-featured`(시즌/Featured 프로그램)와 `sec-digitaltwin`(AI Native 교육 과정)은 **opt-in**이라 `sectionVisibility[id] === true`일 때만 공개/Builder에 렌더된다(기본 OFF — 기존 학원 사이트 불변). 나머지 데이터 섹션은 반대로 명시적 `false`일 때만 숨는다. 레이아웃 탭은 ON 섹션만 보여주고 up/down 버튼으로 조정한다. OFF 섹션은 화면에서 제외되지만 저장된 full order slot은 유지한다. 서버는 `sectionVisibility`와 `sectionOrder`를 독립 값으로 저장한다.
  - URL 필드는 `http://` 또는 `https://`만 허용한다. 프론트는 `heroYoutubeUrl`에 YouTube watch/youtu.be/embed URL만 입력 가능하게 제한하고 공개 렌더 시 embed URL로 정규화한다.
- Response: 성공 `200 OK`, `AcademyResponse`. 공개 페이지(`/academies/{slug}`)는 `pageSettings.sectionOrder` 순서로 섹션 stack을 렌더하고, 누락/null legacy rows는 canonical default로 fallback한다. `pageSettings.sectionVisibility[id] === false`인 관리 섹션은 렌더하지 않지만 전체 순서에는 남아 다시 보이면 같은 slot에 복귀한다. `sec-featured`/`sec-digitaltwin`은 opt-in이라 `sectionVisibility[id] === true`가 아니면 렌더에서 제외된다. hero(`sec-hero`)는 항상 첫 번째/ON으로 고정하며 미래 5개 섹션은 저장값과 무관하게 공개/Builder 렌더에서 제외한다. Footer는 이 설정들과 분리된 fixed page chrome이라 숨김·삭제·이동할 수 없고 ordered sections 다음에 항상 렌더한다. 공개 홈과 `/academies/{academySlug}/posts`, `/academies/{academySlug}/posts/{postSlug}` 학원 블로그는 `pageSettings.businessInfo`를 공통 footer에 표시한다.
- 관련 코드: `AcademyController.updatePageSettings`, `AcademyService.updatePageSettings`

### ✅ PhotoCraft 이미지 편집 플로우 (`/api/tutor/academy/images/flow/**`)

- 목적: 홈페이지 편집기 AI 채팅에서 슬롯 이미지(`principal`/`textbook1~3`/`schedule`, `HeroMediaSlot` 키)를 PhotoCraft로 편집 → 전후 비교 → 승인 → 게시.
- 저장소: 기존 `FileStorage` 재사용. 편집 대상은 작업본 예약 우선(없으면 공개) 슬롯 이미지, 편집본은 새 저장 키(JPEG)로 저장하고 원본 파일은 유지한다. 저장 키는 응답에 노출하지 않는다.
- 상태는 DB에서 계산한다(`academy_image_asset` 플래그 + `academy_working_copy.staged_media_json` + 공개 슬롯 키): `PREVIEW_STAGED`(승인 대기) → `STAGED`(승인·작업본 예약, 게시 대기) → `PUBLISHED`. 거부/취소는 `REJECTED`. 서버 재시작 후에도 유지.
- 인증/권한: `ROLE_TUTOR`, 소유 학원 자산만(다른 학원 자산은 `403`). 중복 승인/게시된 이미지 거부는 `409`.
- `POST /detect` body `{message}` → `{imageEditDetected, slotKey, suggestedEditDescription, operations, hasExistingImage, noImageGuidance}`.
- `POST /edit` body `{slotKey, operations:[{op, params:{value}}]}` → `ImagePreviewData{assetId, slotKey, version, originalImageUrl, editedImageUrl, editDescription, stagedForPreview}`. 작업본/공개본은 바뀌지 않는다. 움직이는 이미지(GIF/WebP)는 `400`.
- `GET /{assetId}/original`, `GET /{assetId}/edited`: 편집 전/후 이미지 바이트(`Cache-Control: no-store`, 인증 필요).
- `POST /approve` body `{assetId, approved, reason?, expectedRevision?}`: 승인 시 **저장 키 기준으로** 작업본 예약에만 반영(공개본 불변). 거부 시 승인 후라면 예약 해제.
- `GET /{assetId}/status`, `GET /working-copy-revision`.
- 게시는 기존 `POST /api/tutor/academy/working-copy/publish`로만 이루어진다.
- 관련 코드: `ImageEditFlowController`, `AcademyImageService`, `ImageEditApprovalService`, `PhotoCraftChatBridgeService`, `PhotoCraftImageService`

### ✅ DELETE /api/tutor/academy

- 목적: TUTOR 본인 Academy 삭제. 삭제 후 같은 강사는 새 Academy를 다시 생성할 수 있다.
- 현재 사용처:
  - `static/js/tutor_academy.js` — `/tutor/academy` 상단 `Academy 삭제` 버튼
- 향후 사용 가능성:
  - React tutor settings / academy management
- 인증/권한: `ROLE_TUTOR` + owner guard.
- Request: 없음.
- Response:
  - 성공: `204 No Content`
  - 본인 Academy 없음: `404`
  - 승인된 신청/수강생이 있는 lesson이 하나라도 있으면 `409 Conflict`, 삭제 차단
  - 영상, 업로드 세션, 최적화 job, DELETING tombstone 또는 cleanup row가 하나라도 남아 있으면 `409 Conflict`. 각 영상을 삭제하고 durable cleanup/물리 삭제가 끝난 뒤 재시도한다.
- 삭제 정책:
  - tutor 소유 Academy 행을 pessimistic lock한 뒤 guard를 검사한다. 업로드 세션 initiation의 동일 부모행 lock과 직렬화되어 guard 통과 뒤 새 예약이 생길 수 없다.
  - 수강생과 모든 영상 lifecycle state가 없을 때만 물리 삭제한다.
  - DB FK cascade로 Academy 하위 subject/target/region/lesson 관계가 정리된다. 영상 asset 정리에는 cascade를 사용하지 않는다.
  - logo/cover storage 파일은 DB 삭제 후 best-effort로 삭제한다.
- 관련 코드: `AcademyController.deleteAcademy`, `AcademyService.delete`

### ✅ GET /api/tutor/academy/layout

- 목적: 빌더 초기 로딩용. 내 Academy의 레이아웃 schema(`{version, blocks[]}`)를 반환한다. 저장본이 없으면 `AcademyDefaultLayoutFactory` 기본 레이아웃.
- 인증/권한: `ROLE_TUTOR` + owner guard (`AcademyService.requireMyAcademy`).
- Response: `200` schema JSON / 본인 Academy 없음 `404`.

### ✅ PUT /api/tutor/academy/layout

- 목적: 빌더가 보낸 전체 semantic schema로 레이아웃을 **upsert**(생성+덮어쓰기). 1 Academy 1 레이아웃.
- 인증/권한: `ROLE_TUTOR` + owner guard.
- Request: body = `AcademyPageLayoutSchema` (`{version:int, blocks:[{type,order,config}]}`). allowlist 외 block 타입은 `400`.
- Response: `200` 해석된 schema / allowlist 위반 `400` / 본인 Academy 없음 `404`.

### ✅ DELETE /api/tutor/academy/layout

- 목적: 저장 레이아웃 물리 삭제. 이후 `resolveLayoutSchema`가 기본 레이아웃으로 fallback 하므로 공개 렌더는 계속 동작. 저장본 없어도 멱등.
- 인증/권한: `ROLE_TUTOR` + owner guard.
- Response: `204 No Content` / 본인 Academy 없음 `404`.
- 관련 코드: `AcademyLayoutApiController`, `AcademyPageLayoutService.saveLayout/deleteLayout`

### ✅ PUT /api/tutor/academy/lessons/collection

- 목적: 전용 편집기의 신규 draft와 변경된 기존 수업을 한 트랜잭션에서 원자적으로 저장한다. 요청 항목 하나라도 실패하면 전체 요청을 롤백한다.
- 현재 사용처:
  - `static/js/lesson_product_editor.js`
- 인증/권한: `ROLE_TUTOR` + Academy owner guard.
- Request: `LessonCollectionSaveRequest` = `{ "items": LessonCollectionItemRequest[] }`.
  - 편집기는 모든 신규 draft와 `draft != serverSnapshot`인 기존 수업만 포함한다. 요청에서 빠진 기존 수업은 조회·잠금·revision 검사·수정·숨김 대상이 아니다.
  - 기존 항목은 `lessonId`와 `expectedAuthoringRevision`을 보내고 `creationKey`는 `null`로 보낸다.
  - 신규 항목은 Academy 범위에서 안정적인 UUID `creationKey`를 보내고 `lessonId`/`expectedAuthoringRevision`은 `null`로 보낸다.
  - `lessonId`와 `creationKey`는 정확히 하나만 있어야 하며, 한 요청 안에서 ID/key/해석된 대상 수업이 중복되면 `400 Bad Request`다.
  - 신규 수업의 `authoringRevision`은 1에서 시작한다. 기존 수업은 아래 작성 상태가 실제로 바뀔 때 한 번 증가한다.

| `LessonCollectionItemRequest` 필드 | 규칙 |
|---|---|
| `lessonId`, `creationKey`, `expectedAuthoringRevision` | 저장 대상 식별과 재시도/동시 수정 검증용. `creationKey`는 36자 UUID, 기존 revision은 0 이상 필수 |
| `name`, `description` | 수업상품명 필수·100자 이하(예시 HTML이 요구하는 유일한 필수값), 설명 nullable |
| `schoolName`, `gradeLabel` | 학교·학년 자유문구. 각각 100/50자 이하, trim, blank→null. 두 필드는 canonical replay/stale/creation-key binding 비교에 포함한다 |
| `lessonType`, `targetGroup`, `status` | 전부 nullable. 편집기는 셋 다 보내지 않는다. `status`가 null이면 서버가 `PUBLISHED`로 정규화하고, 값이 오면 `DRAFT|PUBLISHED`만 허용한다. `lessonType`/`targetGroup`은 null을 그대로 저장한다(기본값 주입 없음) |
| `priceAmount`, `priceUnit`, `priceSummary`, `maxCapacity` | 전부 nullable이며 amount/unit은 서버 collection 계약에서 독립적이다. amount가 있으면 1원 이상만 검사하므로 레거시 `positive/null`도 replay·학교/학년 수정 round-trip이 가능하다. 편집기 신규/가격수정 UI만 `null/null`, `positive/MONTH|COURSE`, `null/NEGOTIABLE` matrix를 강제한다. `maxCapacity`가 null이면 무제한 접수 |
| `scheduleType`, `weeklyCount`, `weekdays`, `startDate`, `endDate`, `durationWeeks`, `durationMonths`, `scheduleSummary` | 전부 nullable. 편집기가 받지 않는다. `scheduleType`이 명시된 경우에만 하위 규칙을 검사한다(`WEEKLY`는 횟수와 요일, `PERIOD`는 유효한 날짜 범위 또는 양수 기간) |
| `tabGuidanceLabel`, `tabShortName` | 탭 안내(120자), 탭 짧은 이름(80자) |
| `kicker`, `highlight`, `learnerNeed`, `coreDetailTitle` | 공개 페이지 문구. 각각 200/300/300/200자 이하 |
| `explanation1`, `explanation2`, `explanation3` | 핵심 설명 각 500자 이하 |
| `theme` | `NAVY|TEAL|PURPLE|ORANGE|SKY|PINK|GREEN`; null은 `NAVY`로 정규화 |
| `mediaImageKey`, `mediaVideoId` | 대표 미디어. **둘 다 non-null이면 `400`**(XOR). `mediaImageKey`는 `POST /api/tutor/academy/media/lesson-hero`가 돌려준 key(500자 이하), `mediaVideoId`는 **내 학원 소유** `academy_videos.video_id`여야 한다(아니면 `400` — IDOR 차단). 둘 다 null이면 미디어 해제 |
| `otVideoId` | 수업 OT 영상. 대표 미디어와 **독립적으로** 저장·교체·해제하며, 내 학원 소유 `academy_videos.video_id`만 허용한다. null이면 OT 영상 해제 |

- **대표 미디어는 이 endpoint로만 저장된다.** 레거시 `PUT /api/tutor/academy/lessons/{lessonId}`는 미디어 필드를 받지 않으며, 그 경로로 수정해도 기존 미디어는 보존된다(`updateDetails`가 현재 값을 forwarding).
- 대표 미디어 또는 OT 영상만 바뀐 저장도 canonical 작성 상태 변경으로 취급해 `updated`로 분류되고 revision이 오른다(`replayed` 아님).

- Response: `200 OK`, `LessonCollectionSaveResponse`.
  - `savedItems`: 요청 순서와 같은 `LessonResponse[]`.
  - `requestedCount`, `createdCount`, `updatedCount`, `replayedCount`: 요청/생성/변경/상태 동일 재처리 개수.
  - `LessonResponse`는 기존 운영 필드와 `schoolName`/`gradeLabel`에 위 공개 페이지 문구, `theme`, `creationKey`, 유효 `authoringRevision`을 함께 반환한다. 레거시 null theme/revision은 각각 `NAVY`/`0`으로 반환한다. 공개 응답은 학교·학년 property 자체를 생략한다.
  - 대표 미디어는 `mediaType`(`IMAGE|VIDEO`, 두 컬럼에서 파생하며 없으면 필드 자체가 빠짐)과 `mediaVideoId`로 반환한다. `mediaImageKey`는 **강사 응답에만** 담기고 공개 응답(`fromPublic`)에서는 제외된다. 별도 OT 영상은 `otVideoId`로 반환한다.
- 동시성/재시도:
  - 서버는 Academy 범위 creation-key binding을 scalar로 먼저 해석한 뒤 대상 lesson ID 합집합을 오름차순 `PESSIMISTIC_WRITE`로 한 번 잠근다.
  - `expectedAuthoringRevision`이 현재 값과 달라도 제출한 canonical 작성 상태가 현재 서버 상태와 같으면 성공 재처리로 계산하고 revision을 올리지 않는다.
  - 신규 `creationKey`가 이미 같은 작성 상태에 묶여 있어도 성공 재처리다. 같은 key의 상태가 다르면 binding conflict다.
- 실패:
  - 일반 검증 오류는 `400` text, 소유권 위반은 `403`, 누락/타 Academy 대상은 `404`다.
  - 아래 동시성 충돌은 모두 `409 Conflict`와 JSON `{ "code": string, "message": string, "retryable": boolean }`을 반환한다.

| code | retryable | 의미 |
|---|:-:|---|
| `LESSON_AUTHORING_STALE` | `false` | revision이 오래됐고 제출 상태도 최신 서버 상태와 다름 |
| `LESSON_CREATION_KEY_BINDING_CONFLICT` | `false` | creation key가 다른 canonical 작성 상태의 수업에 이미 연결됨 |
| `LESSON_CREATION_KEY_RACE` | `true` | 동일 Academy/creation key의 동시 insert가 정확한 unique constraint에서 충돌 |
| `LESSON_AUTHORING_LOCK_CONFLICT` | `true` | lesson row lock timeout/deadlock |

- 관련 코드: `AcademyController.saveLessonCollection`, `LessonCollectionService`, `LessonCollectionExceptionHandler`

### ✅ GET /api/tutor/lms/{handle}/lessons

- 목적: `/lms/{handle}/manage` 강좌관리 탭에 owner의 실제 `LessonProduct`를 표시한다. 다른 LMS 화면과 후기 탭은 계속 MOCK을 사용한다.
- 인증/권한: `ROLE_TUTOR` + `AcademyService.requireOwnedAcademyByHandle(handle)`. 익명 `401`, STUDENT/ADMIN `403`, 다른 학원 TUTOR `403`, 미존재 handle `404`.
- 조회: 해당 Academy의 `DRAFT|PUBLISHED`만 포함하고 `HIDDEN`은 제외한다. `isVisible=false`라도 HIDDEN이 아니면 강사 작성 목록에 포함한다. 정렬은 `createdAt ASC, lessonId ASC`.
- Response: `200 OK`, `LmsManageLessonResponse[]`. allowlist는 정확히 `lessonId`, `schoolName`, `gradeLabel`, `name`, `priceAmount`, `priceUnit`, `description`이며 creation/revision/media/일정/정원/마케팅 작성 필드는 노출하지 않는다.
- 삭제는 신규 endpoint가 아니라 기존 `DELETE /api/tutor/academy/lessons/{lessonId}`를 재사용한다. 성공 `204`는 HIDDEN 처리, 승인 신청/수강생이 있으면 `409`이며 표 row/count를 유지한다.
- 관련 코드: `AcademyLmsManageApiController`, `AcademyService.listOwnedLmsLessonsByHandle`, `LmsManageLessonResponse`

### ✅ GET /api/tutor/academy/lessons/{lessonId}

- 목적: 강사용 수업 운영 상세 조회. `HIDDEN` 수업은 `404`로 처리한다.
- 인증/권한: `ROLE_TUTOR` + lesson.academy owner guard.
- Response: 성공 `200 OK`, `LessonResponse`. 실패 404/403 가능.
- 관련 코드: `AcademyController.getLesson`, `LessonProductService.getMine`

### ✅ POST /api/tutor/academy/videos

- 목적: 강사 브라우저가 영상을 application 서버로 multipart 업로드한다. 서버가 요청 안에서 ffprobe
  검증, H.264/AAC MP4 정규화, JPEG thumbnail 생성을 마친 뒤 private storage와 READY row를 저장한다.
- 인증/권한: `ROLE_TUTOR` + Academy owner guard.
- Request: `multipart/form-data`, part 이름 `video`.
- 제한: 원본/변환 산출물 각각 `<=209715200` bytes, 길이 `<=120초`, 학원당 최대 30개(직접 업로드 + 외부 링크 합산).
  화면은 MP4/MOV만 선택하게 하고 서버는 실제 codec과 길이를 다시 검사한다.
- 저장 정합: 변환과 storage IO는 DB transaction 밖에서 수행한다. 마지막 row insert가 실패하면 이미
  저장한 MP4/thumbnail을 보상 삭제한다.
- Response: `200 AcademyVideoResponse` / 제한·변환 실패 `400` / 동시 변환 permit 초과 `503`.
- 현재 사용처: `static/js/tutor_academy_videos.js`.

### ✅ POST /api/tutor/academy/videos/link

- 목적: 네이버·YouTube 등에 이미 올라간 학원 영상을 **URL 자체만** Academy 영상 자산으로 등록한다.
  BuildIt 서버로 다운로드·복제·트랜스코딩하지 않는다.
- 인증/권한: `ROLE_TUTOR` + Academy owner guard (`/api/tutor/**` 기존 규칙, 신규 SecurityConfig 없음).
- Request: `application/json` `{ "url": "https://...", "title": "표시 제목", "purpose": "LESSON|DIRECTOR|NONE" }`.
- 검증(`ExternalVideoUrlValidator`, 네트워크 호출 없음 = SSRF-safe): `https` scheme만 허용
  (`http`/`javascript:`/`data:` 거부), host로 provider 분류(`NAVER`=naver.me·`*.naver.com` / `YOUTUBE` /
  `GENERIC`). YouTube는 video id를 뽑아 `external_embed_url=https://www.youtube.com/embed/<id>`를 저장하고,
  그 외 provider는 embed 없이 `[영상 보기]` CTA로만 노출한다(`naver.me` redirect는 따라가지 않는다).
- 저장: `academy_videos` 행 하나(`source_kind='EXTERNAL_LINK'`, `active_source='EXTERNAL'`,
  `lifecycle_status='READY'`, storage key 없음). 개수 상한은 직접 업로드와 합산(최대 30개).
- Response: `200 AcademyVideoResponse`(`sourceKind`·`externalUrl`·`embedUrl`·`provider`, `videoUrl`/`thumbnailUrl`는 null) / 검증·개수 실패 `400`.
- 삭제: `DELETE /api/tutor/academy/videos/{videoId}` 동일 엔드포인트. 외부 링크는 자산이 없어 tombstone 없이
  행을 직접 삭제하며 `midterm_live_video_links`는 FK `ON DELETE CASCADE`로 정리된다.
- 현재 사용처: `static/js/tutor_academy_videos.js` "영상 링크 등록" 카드.

### ⚠ 호환성 전용 POST /api/tutor/academy/videos/uploads

- 현재 브라우저 UI는 사용하지 않는다. 배포 전 생성된 terminal session의 cleanup/recovery 호환을 위해
  서버 모델과 endpoint만 유지한다. 신규 화면은 위 same-origin multipart endpoint만 호출한다.
- 목적: 200MiB 이하 원본 영상의 durable multipart 업로드 세션을 시작한다. 한 세션의 승인 deadline은 DB `CURRENT_TIMESTAMP(6)` 기준 생성 시각부터 정확히 180초다.
- 인증/권한: `ROLE_TUTOR` + owner guard. Academy 행을 잠근 짧은 트랜잭션에서 `DELETING`이 아닌 영상(직접 업로드 + 외부 링크) + 만료되지 않은 `INITIATED|COMPLETING` 예약을 합산하며 최대 30개다.
- Request JSON: `{ "filename": string, "declaredSizeBytes": long }`.
  - 허용 크기: `1..209715200`(inclusive).
- Response `200`: `{sessionId, serverNow, deadlineAt, partSizeBytes:20971520, parts:[{partNumber,uploadUrl}]}`.
  - `uploadUrl`은 TLS에서만 전달하는 opaque bearer capability다. bucket/key/uploadId/credential을 별도 필드로 반환하지 않고 서버 상태·로그에도 URL을 저장하지 않는다.
  - production S3는 exact key/uploadId/part number에 묶인 presigned `UploadPart`; local은 같은 DTO 계약의 same-origin `PUT` capability다.
  - servlet multipart 설정은 이 direct upload의 크기/시간 제한이 아니다. 배포 IAM/CORS/lifecycle 계약은
    `docs/AWS_DEPLOYMENT.md`를 따른다.

### ⚠ 호환성 전용 PUT /api/tutor/academy/videos/uploads/{sessionId}/parts/{partNumber} (local profile)

- 목적: 로컬 개발에서 production S3 `UploadPart`와 같은 역할을 하는 bounded part endpoint.
- Request: `application/octet-stream`, initiate가 반환한 opaque URL 그대로 사용한다.
- Response: `204`, `ETag` header. 중간 part는 정확히 20MiB, 마지막 part는 선언 크기의 나머지 이하다.

### ⚠ 호환성 전용 POST /api/tutor/academy/videos/uploads/{sessionId}/complete

- Request JSON: `{ "parts": [{"partNumber":1,"eTag":"...", "checksum":null}, ...] }`. part 번호는 1부터 연속·오름차순이어야 한다. storage key/upload ID는 받지 않는다.
- 완료는 persisted manifest/hash/finalization token을 사용하는 3단계 saga다.
  1. 짧은 Phase A 트랜잭션에서 `INITIATED → COMPLETING`.
  2. 트랜잭션 밖에서 multipart complete/HeadObject, 한 개 permit의 private temp materialization, ffprobe 검증을 수행한다.
  3. DB `now <= deadlineAt`일 때만 한 트랜잭션에서 `READY+RAW` 영상, unique `PENDING` 최적화 job, session `ACCEPTED`를 함께 commit한다.
- raw 제한: 실제 저장소 크기와 streaming counter 모두 `<=209715200`; duration `<=120000ms`; MP4/MOV/WebM/Matroska 영상 트랙 및 허용 codec만 승인한다.
- idempotency/recovery:
  - `ACCEPTED` replay는 deadline 뒤에도 `200`과 같은 `acceptedVideoId`.
  - 같은 manifest의 `COMPLETING` client replay는 외부 작업/claim 없이 `202 + Retry-After`; due retry는 recovery worker만 claim한다.
  - 다른 manifest는 `409`; permanent validation은 `422`; transient는 `503 + Retry-After`; deadline 초과는 `408`.
  - multipart 완료 직전/직후 crash는 persisted manifest와 deterministic staged object로 재개한다.

### ⚠ 호환성 전용 DELETE /api/tutor/academy/videos/uploads/{sessionId}

- `INITIATED|COMPLETING → ABORTED` terminal CAS, token invalidation, multipart/staged cleanup-outbox insert를 한 짧은 트랜잭션에서 수행하고 `204`.
- abort가 먼저 commit되면 late Phase C는 영상/job을 만들지 못한다. Phase C가 먼저 `ACCEPTED`를 commit하면 abort는 상태를 덮지 않고 `200` accepted outcome을 반환한다. 반복 abort는 멱등이다.
- 활성 materialization/ffprobe는 local signal과 최대 2초 DB token poll로 협력 취소된다.

### ⚠ 호환성 전용 GET /api/tutor/academy/videos/uploads/{sessionId}

- 목적: 새로고침 뒤 업로드 결과를 안전하게 복구한다. owner guard를 통과한 세션의
  `{sessionId,state,acceptedVideoId,errorCode,retryAfterSeconds,serverNow,deadlineAt}`만 반환한다.
- storage key/upload ID/part capability는 반환하지 않는다. 브라우저는 저장해 둔 ordered ETag manifest만
  재전송하며, `serverNow/deadlineAt`은 클라이언트의 monotonic 180초 budget을 단축하는 데만 사용한다.
- `ACCEPTED`이면 즉시 Ready 목록으로 복구하고, `COMPLETING`이면 같은 manifest로 complete를 replay한다.

### ✅ GET /api/tutor/academy/videos

- 목적: 강사 대시보드 목록. 본인 Academy의 `READY` 영상만 최신순으로 반환한다. 내부 tombstone인 `DELETING`과 migration-only `UNAVAILABLE`은 query 단계에서 제외한다. 최적화 job의 `FAILED`는 영상 lifecycle이 READY/RAW인 한 목록과 공개 재생에서 유지된다.
- 인증/권한: `ROLE_TUTOR` + owner guard.
- Response: `200` `AcademyVideoResponse[]`. `availabilityStatus=READY`는 즉시 사용 가능함을 뜻하고,
  `optimizationStatus=PENDING|PROCESSING|FAILED|...`는 강사 화면에만 최적화 진행 상태로 표시한다.
  thumbnail이 아직 없으면 `thumbnailUrl=null`이며 UI는 깨진 이미지 대신 중립 placeholder를 표시한다.

### ✅ DELETE /api/tutor/academy/videos/{videoId}

- 목적: 되돌릴 수 없는 **비동기 물리 삭제 요청**. 응답 트랜잭션은 video를 `DELETING`으로 tombstone하고 알려진 raw/normalized/thumbnail/attempt/staging/multipart asset cleanup을 durable outbox에 원자적으로 넣는다.
- 인증/권한: `ROLE_TUTOR` + owner guard. 조회 조건에 academy_id가 들어가 타 학원 영상은 `404`.
- 삭제 순서: video 잠금 → `DELETING`/source version 증가 + job 취소/신호 + atomic dedupe outbox insert → commit 즉시 tutor/public 목록 제외 → worker가 object 부재를 확인한 cleanup만 `DONE` → 모든 row가 DONE이면 cleanup/session/job/video 순으로 FK-safe 물리 삭제. 부분 실패는 보이지 않는 `DELETING` 상태로 남아 backoff/reclaim된다. multipart abort는 `NoSuchUpload`/확정 404만 성공으로 간주하고 transient/unknown 실패는 retry한다.
- **참조 차단**: 수업상품의 대표/OT 미디어 또는 홈페이지 Builder의 히어로/원장 소개 영상으로 쓰는 영상은 `400`으로 막는다. 홈페이지 참조는 `pageSettings.builderDraft.heroVideoId`/`principalVideoId`를 확인하고 먼저 빌더에서 해제하도록 안내한다. DB FK가 `ON DELETE SET NULL`인 수업 미디어와 JSON 참조 모두 삭제 전에 차단하지 않으면 화면이 조용히 비고 파일까지 사라진다.
- Response: `204 No Content` / 없거나 타 학원 소유 `404` / 수업상품·홈페이지에서 사용 중 `400`.
- 관련 코드: `AcademyVideoController`, `AcademyVideoService`, `LessonMediaReferenceGuard`

### ✅ POST /api/tutor/academy/media/lesson-hero

- 목적: 수업상품 **대표 이미지** 업로드. `multipart/form-data`, part 이름 `image`.
- 인증/권한: `ROLE_TUTOR` + owner guard(`/api/tutor/**` 규칙이 이미 커버).
- **`lessonId`를 받지 않는다.** 편집기에서 새로 만든 수업상품은 컬렉션 저장 전까지 id가 없어, id를 요구하면 "먼저 저장하세요" 동선이 강제된다. 소유는 학원 단위로 판정하고 수업상품과의 연결은 컬렉션 저장이 맡는다.
- 처리: 바이트 상한(`UploadSizeGuard`, `app.upload.max-document-bytes` 20MB) → 픽셀 상한(`app.image.max-decoded-pixels`) → `ImageSanitizer`로 최장변 1600px 정규화. **애니메이션 GIF(프레임 2장 이상)는 프레임을 보존한 GIF로, 그 외는 JPEG로** 재인코딩한다. HEIC처럼 `ImageIO`가 못 읽는 포맷은 ffmpeg로 PNG를 거쳐 같은 sanitizer에 넣는다.
- 동시 디코딩은 `app.image.max-concurrent-decodes`로 제한한다(영상 세마포어와 공유하지 않는다 — 공유하면 영상 변환 중 모든 이미지 업로드가 503이 된다).
- Response: `200` `{ "imageKey": "..." }` / 용량·해상도 초과 `400` / 동시 처리 상한 초과 `503`.
- 비고: **DELETE 엔드포인트를 두지 않는다.** 저장 전 이미지는 DB row가 없어 클라이언트가 준 key 문자열 외에 인가 근거가 없다. 고아 정리는 후속 GC 잡의 몫이다.

### ✅ GET /api/academies/{slug}/lessons/{lessonId}/hero-image

- 목적: 공개 수업상품 히어로 이미지 (`Content-Type`은 저장 포맷에 따라 `image/jpeg` / `image/gif` / `image/webp`).
- 인증/권한: 없음(permitAll). 공개 Academy(`PUBLISHED && visible=true`)만.
- 비고: 응답 DTO(`fromPublic`)에 storage key를 싣지 않으므로 **이 경로가 유일한 공개 노출 지점**이다.
- Response: `200` bytes / 비공개·없음·미등록 `404`.

### ✅ GET /api/tutor/academy/lessons/{lessonId}/hero-image

- 목적: 강사 **빌더 프리뷰**용 히어로 이미지 (`Content-Type`은 저장 포맷에 따라 `image/jpeg` / `image/gif` / `image/webp`).
- 인증/권한: `ROLE_TUTOR` + owner guard.
- 비고: 빌더는 아직 발행되지 않은(DRAFT) Academy도 렌더하는데 공개 경로는 발행 상태를 요구해 `404`가 난다. 그래서 소유자 전용 경로를 따로 둔다.
- Response: `200` bytes / 타 학원·없음·미등록 `404`.

### ✅ POST /api/tutor/academy/media/hero/{slot}

- 목적: Academy 단일 이미지 슬롯 업로드. `slot` = `principal` | `textbook1` | `textbook2` | `textbook3` | `schedule`.
- 인증/권한: `ROLE_TUTOR` + owner guard.
- Request: `multipart/form-data`, part 이름 `image`.
- 비고: 수업상품 대표 이미지와 달리 대상이 Academy 하나로 고정이라 **업로드가 곧 저장**이다(key를 돌려주지 않는다). 저장 위치는 `academies.principal_photo_storage_key` / `textbook_cover1~3_storage_key`(V940) / `schedule_image_storage_key`(V948).
- `schedule` 슬롯은 히어로가 아니라 `sec-lessons` 하단 개설 시간표(`.lesson-schedule-inner`)의 달력 이미지이며, **이 섹션의 유일한 본문**이다. 원래 수업상품에서 파생하던 행 목록(`.schedule-list`)이 달력형 시간표로 보이지 않는다는 이유로 걷어냈고, 시간표는 원장이 올린 달력 이미지로만 낸다. 슬롯별로 endpoint를 복제하지 않기 위해 히어로와 같은 경로를 쓴다(enum `HeroMediaSlot.SCHEDULE`). 공개 페이지는 이미지가 없으면 **섹션 자체를 렌더하지 않고**(수업상품이 있어도 마찬가지 — 본문 없는 머리말만 남기지 않는다), 빌더는 비어 있어도 업로드용 placeholder를 그린다. 시간표 공개 토글(`is-schedule-hidden`)을 끄면 달력이 숨는다.
- Response: `204 No Content` / 빈 파일·허용되지 않은 slot `400` / 동시 디코드 한도 초과 `503` / **Academy 미존재 `404`**.
- ⚠ **발행 전에는 호출하면 안 된다.** `requireMyAcademy`가 Academy row를 요구하므로 발행 전 호출은
  본문 없는 `404`가 된다. 빌더(`academy_builder.js`)는 로고와 같은 방식으로 파일을 로컬에 보류했다가
  발행 성공 직후(`flushPendingHeroMedia`) 이 endpoint로 올린다. 미리보기는 그동안 `objectURL`을 쓴다.
- 관련 코드: `AcademyVideoController.uploadHeroMedia`, `AcademyMediaService.uploadHeroMedia`

### ✅ DELETE /api/tutor/academy/media/hero/{slot}

- 목적: 이미지 슬롯 비우기(`slot` 값은 업로드와 동일). 시안 placeholder로 되돌아간다. `schedule`이면 공개 페이지에서 개설 시간표 섹션이 통째로 사라진다(본문이 달력뿐이라 대체할 내용이 없다).
- 인증/권한: `ROLE_TUTOR` + owner guard.
- 비고: storage의 실제 파일은 지우지 않고 key만 끊는다(로고 교체와 동일). 발행본이 캐시된 URL을 들고 있을 수 있어 즉시 물리 삭제하지 않는다.
- Response: `204 No Content`.

### ✅ GET /api/academies/{slug}/hero-media/{slot}

- 목적: 공개 이미지 슬롯 바이트 (`Content-Type`은 저장 포맷에 따라 `image/jpeg` / `image/gif` / `image/webp`). `slot` = `principal` | `textbook1~3` | `schedule`.
- 인증/권한: 없음(permitAll). 공개 Academy(`PUBLISHED && visible=true`)만.
- 비고: `AcademyResponse`에 storage key를 싣지 않으므로 **이 경로가 유일한 공개 노출 지점**이다. 어떤 슬롯이 채워졌는지는 `AcademyResponse.heroMediaSlots`(key 목록)로 알려준다.
- Response: `200` bytes / 비공개·없음·미등록 `404`.

### ✅ GET /api/tutor/academy/hero-media/{slot}

- 목적: 강사 **빌더 프리뷰**용 이미지 슬롯 바이트 (`Content-Type`은 저장 포맷에 따라 `image/jpeg` / `image/gif` / `image/webp`). `slot` = `principal` | `textbook1~3` | `schedule`.
- 인증/권한: `ROLE_TUTOR` + owner guard.
- 비고: 빌더는 미발행(DRAFT) Academy도 렌더하는데 공개 경로는 발행 상태를 요구해 `404`가 난다. 수업상품 히어로 이미지와 같은 이유의 쌍둥이 경로다. 빌더는 캐시버스팅용 `?v={heroMediaVersion}`을 붙인다.
- Response: `200` bytes / 미등록 `404`.

### ✅ GET /api/academies/{slug}/videos

- 목적: 공개 페이지 `sec-videos` 섹션 렌더용. `READY` 영상만 최신순 최대 10개. 빈 배열이면 화면은 섹션을 숨기지 않고 준비중 placeholder를 그린다.
- 인증/권한: 없음(permitAll). 공개 Academy(`PUBLISHED && visible=true`)만.
- Response: `200` `AcademyVideoResponse[]` / 비공개·없음 `404`.
- 비고: `AcademyResponse`에 싣지 않고 별도 endpoint로 둔다 — 목록 API(`listPublic`)까지 영상이 딸려가는 N+1을 피하기 위해서다.

### ✅ GET /api/academies/{slug}/videos/{videoId}/stream

- 목적: 현재 활성 소스(RAW 또는 정규화 MP4)를 progressive streaming으로 전달한다.
- 인증/권한: 없음(permitAll). 공개 Academy의 `READY` 영상만.
- `Content-Type`은 활성 소스에 저장된 canonical media type을 사용한다. RAW WebM/MOV는 각각 `video/webm`/`video/quicktime`, 정규화본은 `video/mp4`다.
- local profile은 단일 `Range`를 지원한다. 정상 범위는 `206` + `Content-Range`, 범위 없음은 bounded streaming `200`, 만족 불가능하거나 다중 범위는 `416` + `Content-Range: bytes */{length}`다. 어떤 경우에도 전체 영상을 JVM `byte[]`로 만들지 않는다. `200`/`206` 응답은 `Cache-Control: private, max-age=604800, immutable`(정규화본은 videoId 당 불변).
- S3 profile은 `302`로 TTL 1시간 이하(기본 15분)의 opaque signed GET에 연결한다. `302`는 그 TTL(-60s 안전마진) 안에서 `Cache-Control: private, max-age`로 재사용되고 signed target은 `private, max-age=604800, immutable`이다 — `<video preload="metadata">`로 받은 앞부분을 나중의 첫 클릭 재생이 그대로 재사용해 "첫 영상 첫 클릭 버퍼링"을 없앤다. 브라우저의 `Range`는 redirect target으로 전달된다. TTL은 새 요청 인가 시한이며 이미 S3가 수락한 전송의 중단 시한이 아니다.
- Response: local `200|206|416`, S3 `302`, 권한/상태/소스 누락 `404`.

### ✅ HEAD /api/academies/{slug}/videos/{videoId}/stream

- 목적: GET과 같은 공개 Academy/`READY` 인가를 적용해 활성 소스의 `Content-Type`, `Content-Length`, `Accept-Ranges: bytes`만 반환한다.
- 인증/권한: 없음(permitAll).
- Response: `200` + `Cache-Control: no-store`, body 없음, S3 profile에서도 redirect 없음. 비공개·삭제·누락은 `404`.

### ✅ GET /api/academies/{slug}/videos/{videoId}/thumbnail

- 목적: poster 썸네일 (`Content-Type: image/jpeg`).
- 인증/권한: 없음(permitAll). `READY` 영상만.
- Response: `200` bytes / `404`.

### ✅ POST /api/tutor/academy/lessons

- 목적: 기존 클라이언트 호환용 단일 수업 상품 생성. 전용 편집기는 collection endpoint를 사용한다.
- 인증/권한: `ROLE_TUTOR` + owner guard.
- Request: `LessonUpsertRequest` (`name`, `description`, `lessonType`, `targetGroup`, `priceAmount`, `priceUnit`, `priceSummary`, `maxCapacity`, `scheduleType`, `weeklyCount`, `weekdays`, `startDate`, `endDate`, `durationWeeks`, `durationMonths`, `scheduleSummary`, `status`). 공개 페이지 문구/theme/creation key는 받지 않는다.
- Response: 성공 `200 OK`, `LessonResponse`.
- 관련 코드: `AcademyController.createLesson`, `LessonProductService.create`

### ✅ PUT /api/tutor/academy/lessons/{lessonId}

- 목적: 기존 클라이언트 호환용 단일 수업 상품 수정. 공개 페이지 문구/theme은 보존한다.
- 인증/권한: `ROLE_TUTOR` + lesson.academy owner guard.
- Request: `POST /api/tutor/academy/lessons`와 동일한 `LessonUpsertRequest`.
- Response: 성공 `200 OK`, `LessonResponse`. 실패 404/403 가능.
- 동시성: 대상 row를 `PESSIMISTIC_WRITE`로 잠그고 실제 작성 상태가 바뀌면 `authoringRevision`을 한 번 증가시킨다.
- 관련 코드: `AcademyController.updateLesson`, `LessonProductService.update`

### ✅ DELETE /api/tutor/academy/lessons/{lessonId}

- 목적: TUTOR 관리 목록에서 수업을 숨긴다. 물리 삭제가 아니라 `status=HIDDEN`, `isVisible=false`로 변경한다.
- 인증/권한: `ROLE_TUTOR` + lesson.academy owner guard.
- Response: 성공 `204 No Content`; 승인 신청/수강생이 있으면 `409 Conflict`; 실패 404/403 가능.
- 동시성: 대상 row를 `PESSIMISTIC_WRITE`로 잠그며, 처음 HIDDEN으로 전환할 때 `authoringRevision`을 한 번 증가시킨다.
- 관련 코드: `AcademyController.deleteLesson`, `LessonProductService.hide`


## 11. Lesson Search / Application API

학생이 공개 수업을 검색하고 신청/취소하는 marketplace MVP API. 강사 승인/거절, 결제, 채팅, 알림은 없다.

### ✅ GET /api/lessons/search

- 목적: 공개 Academy의 공개 수업 상품 검색.
- 현재 사용처:
  - `templates/lesson_search.html`
  - `static/js/lesson_search.js`
- 향후 사용 가능성:
  - React 학생 marketplace 검색 화면
- 인증/권한: public. `AcademyStatus.PUBLISHED` + `LessonStatus.PUBLISHED`만 반환.
- Request query parameters: optional
  - `subjectId` number
  - `targetGroup` enum — `lesson_products.target_group` 기준으로 필터링
  - `city` string
  - `district` string
  - `lessonType` enum
  - `weekday` enum
  - `maxPrice` number
  - `weeklyCount` number
- Response: `200 OK`, `LessonSearchResponse[]`
  - `lessonId`, `lessonName`, `academyName`, `academySlug`, `lessonType`, `targetGroup`, `priceAmount`, `priceUnit`, `priceSummary`, `maxCapacity`, `currentCount`, `remainingCapacity`, `full`, `scheduleType`, `weeklyCount`, `weekdays`, `scheduleSummary`
- 관련 코드:
  - `LessonApplicationController.searchLessons`
  - `LessonApplicationService.search`
  - `LessonProductRepository.searchPublishedLessons`

### ✅ POST /api/lesson-applications

- 목적: STUDENT가 수업을 신청한다. 정원 여유가 있으면 즉시 `APPROVED`가 되고 conversation이 연결된다.
- 현재 사용처:
  - `static/js/lesson_search.js` 신청 버튼 (conversation 선택 모달 → POST)
  - `static/js/academy_public.js` 수업 카드 신청 버튼
- 향후 사용 가능성:
  - React lesson detail 신청 CTA
- 인증/권한: 인증 필요. STUDENT role만 허용.
- Request body:
  ```json
  {
    "lessonId": 123,
    "conversationId": 456
  }
  ```
  - `conversationId`: optional (nullable). null이면 "{수업명} 학습 대화" 제목으로 conversation 자동 생성. 값이 있으면 본인 소유 conversation 검증 후 연결 (다른 학생 conversation 지정 시 403).
- Response:
  - 성공: `200 OK`, `LessonApplicationResponse`
  - 실패: 401/403, 404 공개 수업 없음, 409 이미 신청, 400/500 text 가능
- 동작:
  - `lesson_products` row pessimistic lock
  - 정원 검증 후 `current_count += 1`
  - conversation 해석: `conversationId` null → 자동 생성, non-null → 소유 검증 후 연결
  - 기존 `CANCELED` row가 있으면 재활성화 + conversation 연결
  - 기존 `APPROVED` row가 있으면 중복 신청 거부
- 관련 코드:
  - `LessonApplicationController.apply`
  - `LessonApplicationService.apply`
  - `LessonApplyRequest`

### ✅ GET /api/lesson-applications/me

- 목적: STUDENT 본인의 수업 신청 목록 조회.
- 현재 사용처:
  - `static/js/stdt_dashboard.js`의 "신청한 수업" 섹션
- 향후 사용 가능성:
  - React student dashboard
- 인증/권한: 인증 필요. STUDENT role만 허용.
- Response: `200 OK`, `LessonApplicationResponse[]`
- 관련 코드: `LessonApplicationController.listMine`, `LessonApplicationService.listMine`

### ✅ DELETE /api/lesson-applications/{applicationId}

- 목적: STUDENT가 본인 수업 신청을 취소한다.
- 현재 사용처:
  - `static/js/stdt_dashboard.js` 신청 취소 버튼
- 향후 사용 가능성:
  - React student application management
- 인증/권한: 인증 필요. 신청 owner STUDENT만 허용.
- Response:
  - 성공: `200 OK`, 취소된 `LessonApplicationResponse`
  - 실패: 401/403/404/409 가능
- 동작:
  - `status=CANCELED`, `canceled_at` 세팅
  - `lesson_products.current_count -= 1`
  - `conversation_id` 연결은 이력 보존을 위해 유지 (끊지 않음)
- 관련 코드: `LessonApplicationController.cancel`, `LessonApplicationService.cancel`

### ✅ GET /api/tutor/lesson-applications

- 목적: TUTOR가 본인 Academy/Lesson의 신청/수강생 목록을 조회한다. 승인/거절 버튼은 없다.
- 현재 사용처:
  - `static/js/tutor_academy.js` 신청/수강생 목록
- 향후 사용 가능성:
  - React tutor CRM/list page
- 인증/권한: `ROLE_TUTOR`; service는 tutor user id 기준으로 본인 Academy/Lesson 신청만 조회.
- Response: `200 OK`, `LessonApplicationResponse[]`
- 관련 코드: `LessonApplicationController.listTutorApplications`, `LessonApplicationService.listTutorApplications`

### ✅ GET /api/tutor/lessons/{lessonId}/applications

- 목적: TUTOR가 특정 수업의 APPROVED 신청자 목록과 연결된 conversation 정보를 조회한다.
- 현재 사용처:
  - 🚧 `templates/tutor/lesson_students.html` (Task #6에서 구현 예정)
- 향후 사용 가능성:
  - React tutor CRM / 수업별 수강생 관리
- 인증/권한: `ROLE_TUTOR`. 본인 소유 수업(lesson.academy.tutor == 본인)만 조회 허용, 남의 수업 lessonId → 403.
- Request:
  - Path parameters:
    - `lessonId` number — lesson id.
- Response:
  - 성공: `200 OK`, `LessonApplicationResponse[]` (APPROVED 상태만, appliedAt 내림차순)
  - 실패: 401, 403, 404
- 관련 코드 (🚧 예정):
  - `LessonApplicationController.listLessonApplications`
  - `LessonApplicationService.listLessonApplications`
  - `LessonApplicationRepository.findApprovedByLessonId`

### LessonApplicationResponse

```json
{
  "applicationId": 500,
  "lessonId": 123,
  "lessonName": "중3 영어 내신반",
  "academyId": 40,
  "academyName": "영어학원",
  "academySlug": "english-academy",
  "studentId": 30,
  "studentName": "학생",
  "status": "APPROVED",
  "appliedAt": "2026-06-01T10:00:00",
  "canceledAt": null,
  "conversationId": 77,
  "conversationTitle": "중3 영어 내신반 학습 대화"
}
```

> `conversationId` / `conversationTitle`: ✅ `LessonApplicationResponse`에 필드 추가됨. nullable — conversation 미연결 시 null.

## 12. Learning Material API

Phase 2 §5.7 — Admin/TUTOR가 학생에게 PDF 학습자료를 부여하고, 학생이 풀이 결과(이미지/PDF)를 재업로드.

### ✅ POST /api/conversations/{id}/learning-materials

- 목적: ADMIN 또는 TUTOR가 학생에게 학습자료를 부여 (한 대화 컨텍스트 안에서). PDF는 선택 — 없으면 title·description만으로 부여(V13).
- 현재 사용처:
  - `static/js/conversation_homework.js`의 [+ 숙제 부여] 모달
- 향후 사용 가능성:
  - React Admin/Tutor client
- 인증/권한: 인증 필요. `verifyAdminOrTutor()` 통과(role) + `verifyOwnsConversation(conv)` 통과(TUTOR면 `lesson_applications.status=APPROVED` 담당 학생만 — V9 이후).
- Request:
  - Path parameters:
    - `id` number — conversation id (부여 컨텍스트).
  - Multipart form fields:
    - `file` file **optional** — PDF 1개. 있으면 확장자 검사 (PDF 외 거부). **없으면(빈 파일 포함) `problem_source_id=NULL`로 부여** (V13).
    - `title` string required — 학생에게 보이는 제목 (비공백, 최대 200자).
    - `description` string optional — 안내 메시지 (최대 500자).
- Response:
  - 성공: `200 OK`. body는 `LearningMaterialResponse`(아래 공통 스키마 참고). PDF 없이 부여 시 `problemSourceId`/`problemFileName`은 `null`, `hasProblemFile=false`.
  - 실패: 400 text (비-PDF / 공백 title), 401, 403.
- 동작 변경 (PR1 / V13):
  - 부여 시 PDF가 있으면 `problem_source`(HOMEWORK_PROBLEM)를 `conversation_sources`에 링크 + `metadata` SourceSummary append → AI Chat이 해당 문제 파일에 접근 가능.
  - **PDF가 없으면(V13) source 생성/링크를 스킵하고 material만 저장한다.**
- 관련 코드:
  - `LearningMaterialController.assign`
  - `LearningMaterialService.assign`
  - `LearningMaterialService.linkSourceToConversation`

### ✅ GET /api/learning-materials

- 목적: 학생 본인이 받은 학습자료 목록. ADMIN/TUTOR는 임퍼소네이트.
- 현재 사용처:
  - `static/js/stdt_dashboard.js`의 "받은 학습자료" 섹션
- 향후 사용 가능성:
  - React student dashboard
- 인증/권한: 인증 필요. ADMIN/TUTOR는 `targetStudentId` query로 임퍼소네이트 (TUTOR는 `lesson_applications.status=APPROVED` 담당 학생만 — V9 이후).
- Request:
  - Query parameters:
    - `targetStudentId` optional number — ADMIN/TUTOR 임퍼소네이트용.
- Response:
  - 성공: `200 OK`, `LearningMaterialResponse[]` (최신 부여순).
  - 실패: 401, 403.
- 관련 코드:
  - `LearningMaterialController.listForStudent`
  - `LearningMaterialService.listForStudent`

### ✅ GET /api/conversations/{id}/learning-materials

- 목적: 한 conversation에서 부여된 학습자료 전체 (강사/Admin이 부여 이력 확인용).
- 현재 사용처:
  - `static/js/conversation_review.js`의 "부여된 학습자료" 섹션 (TUTOR/ADMIN-as-impersonator만 노출)
- 향후 사용 가능성:
  - React conversation review page
- 인증/권한: 인증 필요. `verifyOwnsConversation`로 본인 대화/ADMIN/매핑 TUTOR만 통과.
- Request:
  - Path parameters:
    - `id` number — conversation id.
- Response:
  - 성공: `200 OK`, `LearningMaterialResponse[]` (최신 부여순).
  - 실패: 401, 403.
- 관련 코드:
  - `LearningMaterialController.listForConversation`
  - `LearningMaterialService.listForConversation`

### ✅ GET /api/learning-materials/{id}/download

- 목적: 문제 PDF 다운로드. attachment 강제.
- 현재 사용처:
  - `static/js/stdt_dashboard.js` — 학생의 "PDF 받기" 버튼
  - `static/js/conversation_review.js` — 부여 목록의 "PDF 보기" 링크
- 향후 사용 가능성:
  - React client
- 인증/권한: 인증 필요. `verifyOwnsLearningMaterial`로 본인 학생/ADMIN/매핑 TUTOR만 통과.
- Request:
  - Path parameters:
    - `id` number — material id.
- Response:
  - 성공: `200 OK`, `Content-Type: application/pdf`, body = raw PDF bytes, headers:
    - `Cache-Control: private, no-store`
    - `Content-Disposition: attachment; filename="learning-material-{id}.pdf"; filename*=UTF-8''...`
  - 실패: 401, 403, 400 text 가능. **404 — PDF 없이 부여된 숙제(`problem_source_id=NULL`)는 내려줄 파일이 없어 NOT_FOUND** (V13). 프론트는 `hasProblemFile=false`인 카드에서 다운로드 버튼을 숨기므로 정상 흐름에선 호출되지 않는다.
- 관련 코드:
  - `LearningMaterialController.downloadProblem`
  - `LearningMaterialService.getProblemFileBundle`

### ✅ GET /api/learning-materials/{id}/view

- 목적: 문제 PDF inline 미리보기. 화면(iframe)에 띄워 보기용. `/download`와 같은 bytes·가드지만 `Content-Disposition: inline`.
- 현재 사용처:
  - `static/js/conversation_homework.js` — 숙제 카드 클릭 시 문제 PDF 뷰어 모달(`#homeworkPdfModal` iframe)
- 향후 사용 가능성:
  - React client (PDF 뷰어 임베드)
- 인증/권한: 인증 필요. `getProblemFileBundle` → `verifyOwnsLearningMaterial`로 본인 학생/ADMIN/매핑 TUTOR만 통과 (`/download`와 동일 가드).
- Request:
  - Path parameters:
    - `id` number — material id.
- Response:
  - 성공: `200 OK`, `Content-Type: application/pdf`, body = raw PDF bytes, headers:
    - `Cache-Control: private, max-age=300` — inline 미리보기 캐싱. `/download`의 `no-store`와는 **의도적으로 다름** (answer-file inline 미리보기 선례와 일치).
    - `Content-Disposition: inline; filename="learning-material-{id}.pdf"`
  - 실패: 401, 403, 400 text 가능 (가드 위반 시). **404 — PDF 없이 부여된 숙제는 NOT_FOUND** (V13, `/download`와 동일). 프론트는 `hasProblemFile=false` 카드에서 뷰어 클릭을 비활성화한다.
- 관련 코드:
  - `LearningMaterialController.viewProblem`
  - `LearningMaterialService.getProblemFileBundle` (재사용)

### ✅ POST /api/learning-materials/{id}/complete

- 목적: 학생이 풀이 결과 파일(이미지/PDF) 업로드. 이미 결과가 있으면 대치 모드(기존 row+storage 모두 정리 후 재INSERT).
- 현재 사용처:
  - `static/js/stdt_dashboard.js`의 풀이 업로드 모달
- 향후 사용 가능성:
  - React client
- 인증/권한: 인증 필요. STUDENT 본인 또는 ADMIN만 허용. **TUTOR는 차단**. `verifyOwnsLearningMaterial`(조회용 가드) 통과 후 `verifyCanSubmitAnswer` 추가 가드 적용.
- Request:
  - Path parameters:
    - `id` number — material id.
  - Multipart form fields:
    - `files` file[] required — 1개 이상. 확장자 화이트리스트: PDF / JPG / JPEG / PNG / WebP.
- Response:
  - 성공: `200 OK`, 갱신된 `LearningMaterialResponse` (status=`COMPLETED`, answers 채워짐, reviewed=false).
  - 실패: 400 text (확장자 거부 / 빈 파일 / files 누락 등), 401, 403.
- 동작 변경 (PR1):
  - 제출 시 `answer_source`(HOMEWORK_ANSWER)를 `conversation_sources`에 링크 + `metadata` SourceSummary append → AI Chat 접근 가능.
  - 재제출 시 기존 answer source를 `conversation_sources`에서 먼저 제거(FK-safe) 후 source/storage 삭제. 그 후 신규 answer source를 링크.
  - 재제출 시 `reviewed=false`, `reviewed_at=NULL`, `reviewed_by=NULL` 리셋 — 강사 확인 재필요 표시.
  - 제출 가능 role: STUDENT 본인 + ADMIN. TUTOR가 시도하면 403.
- 동작 변경 (PR2):
  - 재제출 시 기존 피드백(HOMEWORK_FEEDBACK source)도 stale로 판단해 함께 삭제 — `conversation_sources` 링크 해제 + source/storage 정리. 재제출 후 강사가 피드백을 새로 업로드해야 한다.
- 관련 코드:
  - `LearningMaterialController.complete`
  - `LearningMaterialService.complete`
  - `LearningMaterialService.verifyCanSubmitAnswer`

### ✅ GET /api/learning-materials/{id}/answers/{aid}/file

- 목적: 풀이 파일 1건의 inline 미리보기.
- 현재 사용처:
  - `static/js/stdt_dashboard.js`의 풀이 결과 chip 링크
  - `static/js/conversation_review.js`의 부여 목록 → 학생 풀이 chip 링크
- 향후 사용 가능성:
  - React preview / inline 표시
- 인증/권한: 인증 필요. `verifyOwnsLearningMaterial` + answer가 material 소속인지 검증.
- Request:
  - Path parameters:
    - `id` number — material id.
    - `aid` number — answer id (`learning_material_answers.answer_id`).
- Response:
  - 성공: `200 OK`, `Content-Type`은 원본 확장자로 추론 (`application/pdf` / `image/jpeg` / `image/png` / `image/webp` / `application/octet-stream`). body는 raw bytes.
    - `Cache-Control: private, max-age=300`
  - 실패: 401, 403, 400 text 가능.
- 관련 코드:
  - `LearningMaterialController.getAnswerFile`
  - `LearningMaterialService.getAnswerFile`

### ✅ PATCH /api/learning-materials/{id}/reviewed

- 목적: 강사/Admin이 학생 제출물을 확인(채점 완료) 상태로 토글. `reviewed=true`로 세팅하면 확인자(reviewer)와 시각이 기록된다. `reviewed=false`로 세팅하면 확인 기록이 초기화된다.
- 현재 사용처:
  - 🚧 프론트 UI는 PR2에서 구현 예정. endpoint는 구현 완료.
- 향후 사용 가능성:
  - React 강사용 숙제 확인 UI
- 인증/권한: 인증 필요. `verifyAdminOrTutor()` + `verifyOwnsLearningMaterial()`(TUTOR는 APPROVED 담당 학생만). 학생 호출 시 403.
- Request:
  - Path parameters:
    - `id` number — material id.
  - JSON body:
    ```json
    { "reviewed": true }
    ```
    - `reviewed` boolean required — `true`: 확인 완료, `false`: 확인 취소.
- Response:
  - 성공: `200 OK`, 갱신된 `LearningMaterialResponse` (reviewed/reviewedAt/reviewedByName 반영).
  - 실패: 400 text (material 없음 등), 401, 403.
- 관련 코드:
  - `LearningMaterialController.setReviewed`
  - `LearningMaterialController.ReviewedRequest`
  - `LearningMaterialService.setReviewed`

### ✅ DELETE /api/learning-materials/{id}

- 목적: 학습자료 영구 삭제. cascade로 answers + answer source/storage + material row + problem source/storage 모두 정리.
- 현재 사용처:
  - `static/js/conversation_review.js`의 [삭제] 버튼
- 향후 사용 가능성:
  - React admin/tutor management UI
- 인증/권한: 인증 필요. **ADMIN 또는 부여자(`assigned_by`) 본인만** 통과. 다른 TUTOR가 부여한 자료는 못 지움.
- Request:
  - Path parameters:
    - `id` number — material id.
- Response:
  - 성공: `204 No Content`, body 없음.
  - 실패: 401, 403 text, 400 text 가능.
- 동작 변경 (PR1):
  - 삭제 시 problem source + 모든 answer source를 `conversation_sources`에서 먼저 제거(FK-safe) 후 source/storage 삭제.
- 동작 변경 (PR2):
  - 삭제 시 모든 feedback source도 `conversation_sources`에서 링크 제거 + source/storage 삭제. cascade 순서: answers → feedbacks → material row → problem source.
- 관련 코드:
  - `LearningMaterialController.delete`
  - `LearningMaterialService.delete`
  - `LearningMaterialService.unlinkSourceFromConversation`

### ✅ POST /api/learning-materials/{id}/feedback

- 목적: 강사/Admin이 학생 풀이에 대한 피드백 PDF를 업로드(append). 기존 피드백에 이어 붙이는 방식이며, `conversation_sources`에 편입되어 AI Chat 접근 가능.
- 현재 사용처:
  - `static/js/conversation_homework.js` — 숙제 카드의 [피드백 업로드] 버튼
- 향후 사용 가능성:
  - React 강사용 숙제 피드백 UI
- 인증/권한: 인증 필요. `verifyAdminOrTutor()` + `verifyOwnsLearningMaterial()`(TUTOR는 APPROVED 담당 학생만). 학생 호출 시 403.
- Request:
  - Path parameters:
    - `id` number — material id.
  - Multipart form fields:
    - `files` file[] required — 1개 이상. **PDF만** 허용 (확장자 검사).
- Response:
  - 성공: `200 OK`, 갱신된 `LearningMaterialResponse` (feedbacks 채워짐).
  - 실패: 400 text (비-PDF / 빈 파일 / files 누락 등), 401, 403.
- 비고:
  - 학생이 풀이를 재제출(`POST /api/learning-materials/{id}/complete`)하면 기존 피드백이 모두 삭제된다(stale 피드백 정리). 재제출 후 강사가 다시 업로드해야 한다.
- 관련 코드:
  - `LearningMaterialController.addFeedback`
  - `LearningMaterialService.addFeedback`

### ✅ GET /api/learning-materials/{id}/feedback/{fid}/file

- 목적: 피드백 PDF 1건의 inline 미리보기. `GET /api/learning-materials/{id}/answers/{aid}/file`과 동일 패턴.
- 현재 사용처:
  - `static/js/conversation_homework.js` — 숙제 카드의 피드백 chip 링크
  - `static/js/stdt_dashboard.js` — 학생 대시보드의 받은 피드백 chip 링크
- 향후 사용 가능성:
  - React preview / inline 표시
- 인증/권한: 인증 필요. `loadOwned`(`verifyOwnsLearningMaterial`) — 학생 본인 / ADMIN / 매핑 TUTOR 통과. feedback이 해당 material 소속인지 추가 검증.
- Request:
  - Path parameters:
    - `id` number — material id.
    - `fid` number — feedback id (`learning_material_feedbacks.feedback_id`).
- Response:
  - 성공: `200 OK`, `Content-Type: application/pdf`. body는 raw bytes.
    - `Cache-Control: private, max-age=300`
  - 실패: 401, 403, 400 text (feedback이 다른 material 소속이거나 미존재 시).
- 관련 코드:
  - `LearningMaterialController.getFeedbackFile`
  - `LearningMaterialService.getFeedbackFile`

### ✅ DELETE /api/learning-materials/{id}/feedback/{fid}

- 목적: 피드백 1건 삭제. feedback source를 `conversation_sources`에서 링크 해제 + source/storage 정리 후 갱신된 material 반환.
- 현재 사용처:
  - `static/js/conversation_homework.js` — 숙제 카드의 피드백 chip [✕] 버튼 (강사/Admin만 노출)
- 향후 사용 가능성:
  - React 강사용 피드백 관리 UI
- 인증/권한: 인증 필요. `verifyAdminOrTutor()` + `verifyOwnsLearningMaterial()`(TUTOR는 APPROVED 담당 학생만). 학생 호출 시 403.
- Request:
  - Path parameters:
    - `id` number — material id.
    - `fid` number — feedback id (`learning_material_feedbacks.feedback_id`).
- Response:
  - 성공: `200 OK`, 갱신된 `LearningMaterialResponse` (삭제된 feedback 제외).
  - 실패: 401, 403, 400 text (feedback 미존재 또는 다른 material 소속 시).
- 관련 코드:
  - `LearningMaterialController.deleteFeedback`
  - `LearningMaterialService.deleteFeedback`

### 공통 스키마 — LearningMaterialResponse

```json
{
  "materialId": 1,
  "conversationId": 1,
  "problemSourceId": 12,
  "problemFileName": "Unit3-grammar.pdf",
  "hasProblemFile": true,
  "title": "Unit 3 — Grammar 보충",
  "description": "내일까지 풀어와",
  "status": "ASSIGNED",
  "assignedAt": "2026-05-24T14:00:00",
  "completedAt": null,
  "assignedByUserId": 10,
  "assignedByName": "강사",
  "studentId": 200,
  "studentName": "홍길동",
  "reviewed": false,
  "reviewedAt": null,
  "reviewedByName": null,
  "answers": [
    {
      "answerId": 4001,
      "sourceId": 9000,
      "originalFileName": "page1.jpg",
      "orderNum": 1
    }
  ],
  "feedbacks": [
    {
      "feedbackId": 5001,
      "sourceId": 9001,
      "originalFileName": "feedback1.pdf",
      "orderNum": 1
    }
  ]
}
```

- `status`: `ASSIGNED` 또는 `COMPLETED`.
- `problemSourceId` / `problemFileName`: 문제 PDF source id / 원본 파일명. **PDF 없이 부여된 숙제(V13)는 둘 다 `null`.**
- `hasProblemFile`: 문제 PDF 존재 여부 (V13). `false`면 `/view`·`/download`가 404이므로 프론트는 뷰어/다운로드 버튼을 숨기고 `description`을 본문에 노출한다.
- `answers`: 학생이 풀이 결과를 올리지 않은 상태면 `[]`. COMPLETED면 1개 이상.
- `feedbacks`: 강사/Admin이 업로드한 피드백 PDF 목록. 없으면 `[]`. 학생이 재제출하면 자동으로 `[]`로 리셋.
- `reviewed`: 강사/Admin 확인 여부. 기본 `false`. 재제출 시 자동으로 `false` 리셋.
- `reviewedAt`: 확인 시각 (nullable). `reviewed=false`이면 `null`.
- `reviewedByName`: 확인한 사용자 이름 (nullable). `reviewed=false`이면 `null`.

## 13. 프론트 잔존 호출 / 현재 미구현 또는 확인 필요 API

다음 endpoint는 template/static JS에서 호출 흔적이 있으나 현재 Controller 목록에는 없다. 코드 변경 시 삭제/구현/문서화 중 하나로 정리해야 한다.

### 🚧 GET /api/users/tutors/{userId}/students

- 현재 사용처: `templates/tutor_dashboard.html` legacy 화면
- 상태: Controller 없음. 신규 TUTOR 플로우는 `/api/tutor/academy/**`를 사용한다. 학생-강사 매핑/학생 목록은 후속 단계.

### 🚧 POST /api/questions/import-vision

- 현재 사용처: `templates/admin/dashboard.html`
- 상태: Controller 없음. Admin 시험/문항 import legacy UI 호출로 보이며 현재 MVP 1차 범위와 불일치 가능.

## 14. 조사 근거

### Controller 목록

- `src/main/java/f2r/tutor_solution/private_tutor_solution_back/domain/admin/controller/AdminController.java`
- `src/main/java/f2r/tutor_solution/private_tutor_solution_back/domain/conversation/controller/ConversationController.java`
- `src/main/java/f2r/tutor_solution/private_tutor_solution_back/domain/dashboard/controller/DashboardController.java`
- `src/main/java/f2r/tutor_solution/private_tutor_solution_back/domain/source/controller/SourceController.java`
- `src/main/java/f2r/tutor_solution/private_tutor_solution_back/domain/subject/controller/SubjectController.java`
- `src/main/java/f2r/tutor_solution/private_tutor_solution_back/domain/user/controller/AuthController.java`
- `src/main/java/f2r/tutor_solution/private_tutor_solution_back/domain/user/controller/UserController.java`
- `src/main/java/f2r/tutor_solution/private_tutor_solution_back/domain/academy/controller/AcademyController.java`
- `src/main/java/f2r/tutor_solution/private_tutor_solution_back/domain/learningmaterial/controller/LearningMaterialController.java`
- `src/main/java/f2r/tutor_solution/private_tutor_solution_back/domain/lessonapplication/controller/LessonApplicationController.java`

### 주요 프론트 사용처

- `src/main/resources/templates/home.html`
- `src/main/resources/templates/register.html`
- `src/main/resources/templates/admin/login.html`
- `src/main/resources/templates/admin/students.html`
- `src/main/resources/templates/admin/dashboard.html`
- `src/main/resources/templates/tutor_dashboard.html`
- `src/main/resources/templates/tutor_academy.html`
- `src/main/resources/templates/tutor_academy_setup.html`
- `src/main/resources/templates/academy_public.html`
- `src/main/resources/static/js/tutor_academy.js`
- `src/main/resources/static/js/tutor_academy_setup.js`
- `src/main/resources/static/js/academy_public.js`
- `src/main/resources/static/js/stdt_dashboard.js`
- `src/main/resources/static/js/conversation.js`
- `src/main/resources/static/js/conversation_upload.js`
- `src/main/resources/static/js/conversation_dashboard.js`
- `src/main/resources/static/js/conversation_materials.js`
- `src/main/resources/static/js/conversation_report.js`
- `src/main/resources/static/js/exam_review.js`
- `src/main/resources/static/js/api.js`

### 사용한 확인 명령

```bash
find src/main/java -name '*Controller.java' -print | sort
rg -n '@(RequestMapping|GetMapping|PostMapping|PutMapping|DeleteMapping|PatchMapping)' src/main/java src/main/resources/templates src/main/resources/static
rg -n 'fetch\(|axios|\.href|form|action=|/api/' src/main/resources/templates src/main/resources/static -g '*.js' -g '*.html'
```


## Academy Blog API

### ✅ GET /api/tutor/academy/blog-posts
- 목적: 강사 본인 Academy의 블로그 글 목록 조회
- 현재 사용처: Thymeleaf SSR / JavaScript fetch
- 인증/권한: ROLE_TUTOR, 본인 Academy만
- Response: `AcademyBlogPostResponse[]`

### ✅ POST /api/tutor/academy/blog-posts
- 목적: Academy 블로그 글 생성
- 인증/권한: ROLE_TUTOR, 본인 Academy만
- Request JSON: `title`, `slug`, `summary`, `contentJson`, `contentHtml`, `metaTitle`, `metaDescription`, `status(DRAFT|PUBLISHED)`, `visible`, `sourceIds[]`
- Response: 생성된 `AcademyBlogPostResponse`

### ✅ GET /api/tutor/academy/blog-posts/{postId}
- 목적: 강사용 글 수정 화면 데이터 조회
- 인증/권한: ROLE_TUTOR, 본인 Academy 글만
- Response: `AcademyBlogPostResponse`

### ✅ PUT /api/tutor/academy/blog-posts/{postId}
- 목적: Academy 블로그 글 수정
- 인증/권한: ROLE_TUTOR, 본인 Academy 글만
- Request JSON: 생성 API와 동일
- Response: 수정된 `AcademyBlogPostResponse`

### ✅ DELETE /api/tutor/academy/blog-posts/{postId}
- 목적: Academy 블로그 글 삭제
- 인증/권한: ROLE_TUTOR, 본인 Academy 글만
- Response: 204 No Content

### ✅ POST /api/tutor/academy/blog-sources/images
- 목적: Tiptap 본문 이미지 업로드
- 인증/권한: ROLE_TUTOR, 본인 Academy만
- Request: multipart `image`
- Response: `AcademyBlogSourceResponse` (`sourceId`, `fileUrl`, `contentType`, `fileSize`)

### ✅ GET /api/academy-posts
- 목적: 공개 Academy 블로그 글 모아보기 목록 조회
- 인증/권한: public. Academy와 글이 모두 공개 상태여야 함
- Query: `keyword` optional, `sort=latest|recommended` (기본 latest)
- 추천순: DB 기반 최근 `app.academy-blog.recommendation-window-days`일 좋아요 수 DESC, 동률 최신순
- Response: 공개 `AcademyBlogPostResponse[]` (`likeCount`, `recentLikeCount`, `likedByMe`, `likeAllowed`, `likeAllowedUntil` 포함)

### ✅ POST /api/academy-posts/{postId}/like
- 목적: 공개 Academy 블로그 글 좋아요/추천 토글
- 인증/권한: 로그인 사용자. 사용자별 글 1회 제한, 다시 누르면 취소
- 정책: 글 발행 후 `app.academy-blog.like-allowed-days`일(기본 30일)까지만 신규 좋아요/취소 가능
- Response: 갱신된 `AcademyBlogPostResponse`

### ✅ GET /api/academies/{academySlug}/blog-posts
- 목적: 공개 Academy 블로그 글 목록 조회
- 인증/권한: public. Academy와 글이 모두 공개 상태여야 함
- Response: 공개 `AcademyBlogPostResponse[]`

### ✅ GET /api/academies/{academySlug}/blog-posts/{postSlug}
- 목적: 공개 Academy 블로그 글 상세 조회
- 인증/권한: public. Academy와 글이 모두 공개 상태여야 함
- Response: 공개 `AcademyBlogPostResponse`

### ✅ GET /api/academies/{academySlug}/blog-sources/{sourceId}/file
- 목적: 블로그 본문 이미지 inline 조회
- 인증/권한: public 글에 연결된 이미지는 public, 미발행/작성 중 이미지는 소유 TUTOR만
- Response: `image/jpeg` / `image/gif` / `image/webp` (저장 포맷에 따름) bytes. Content-Type은 업로드 시 `academy_blog_sources.content_type`에 저장된 값을 그대로 쓴다.

### ✅ GET /sitemap.xml / GET /robots.txt / GET /llms.txt
- 목적: 공개 Academy/블로그 글의 검색엔진 접근성 제공
- 인증/권한: public
- 2026-12-02 SEO·AEO·GEO 점검 반영: sitemap에 `/naesintest`·학교별 `/naesintest/school/{slug}`(NaesinTestPageController.SCHOOLS)·`/naesintest/pre-high`·`/testprep`·`/csat/2027-english` 추가. robots.txt는 관리·로그인 경로 Disallow + AI 크롤러 Allow 명시. `GET /llms.txt`는 `seo/llms.txt`(교습소 기본 정보·주요 페이지·학교별 시험 범위)를 `text/plain;charset=UTF-8`로 반환. 학교별 페이지·`/naesintest`에 OG 태그와 JSON-LD(BreadcrumbList·Course·FAQPage / 화면 FAQ와 같은 FAQPage). 응답 `Content-Language`는 고정 `ko-KR`, 텍스트 응답 gzip.
- 2027-01-02: 홈(`landing_codi.html`) 첫 화면을 「별빛포구」(`js/f2r_home_harbor.js`, `css/f2r_home_harbor.css`, `images/home/harbor`)로 바꿨다. 목록이나 건물을 누르면 코디가 걸어간 뒤 그 쪽이 열린다. 교육 콘텐츠만 넣고 앱 시작·상담·가격은 아래에 그대로 둔다. 3D 마을(`home_town/town.js`)은 뺐다.
- 2026-12-28: 홈(`landing_codi.html`) 첫 화면에 3D 마을(`js/f2r_home_town.js`·`js/home_town/*`, three r170 `vendor/three-r170`), 과목 별 모으기(`#play`), 중등 수학 단원 지도(`#lecture`), 학부모(`#parent`) 추가. 새 endpoint 없음. 3D를 못 쓰거나 데이터 절약을 켠 기기는 멈춘 그림(`images/home/town`)으로 보인다.
- 2026-12-03: 홈(`landing.html`·`landing_codi.html`) EducationalOrganization JSON-LD에 `sameAs`(네이버 플레이스) 추가, llms.txt 기본 정보에 네이버 플레이스 줄 추가. 구글 비즈니스 프로필은 인증 완료 후 추가.
- 검색 제외(`X-Robots-Tag: noindex, nofollow`, `PrivatePageRobotsHeaderWriter`): 관리자·대시보드·내 정보 등과 `/old-home`, `/wemade/login`(2026-11-09). 같은 날 `/api/**` 전체(JSON·내부 미리보기가 공개 페이지와 중복 색인되던 문제)와 `/signin/**`(비밀번호 재설정)도 추가. 이어서 원장님 개별 페이지 `/chart/educators/**`와 사용설명서 `/manual/**`도 검색 제외(대표님 결정). `/chart` 목록과 `/wiki` 랜딩은 ADMIN만 접근한다. `/exam`은 홈 서비스 도입 문의로 보낸다. `GET /api/academies/{handle}/midterm-campaign/wiki-sources/{sourceId}/preview` 응답도 같은 헤더를 붙인다(캠페인 화면용 미리보기의 단독 색인 방지). 2026-11-09부터 이 미리보기(학교 프린트 본문)는 **로그인 회원만** 볼 수 있다 — 비로그인 401(`SecurityConfig`), 캠페인 화면은 iframe 대신 로그인 안내 카드를 그린다. 목록 `GET …/wiki-sources`는 그대로 공개.

## 15. Lesson Community / Q&A API

Lesson 단위 커뮤니티 MVP. 접근자는 해당 lesson 소유 TUTOR, 해당 lesson APPROVED STUDENT, ADMIN이다.

### ✅ GET /lessons/{lessonId}/community
- 목적: lesson community Thymeleaf 화면.
- View: `lesson_community`
- JS: `static/js/lesson_community.js`

### ✅ GET /api/lessons/{lessonId}/community/context
- 목적: 화면 초기 컨텍스트(lesson/academy/role/권한) 조회.
- 인증/권한: lesson participant only.

### ✅ GET /api/lessons/{lessonId}/community/categories
- 목적: lesson community 커스텀 탭 목록. DB 호환상 endpoint/table 이름은 categories를 유지하되 UI 용어는 “탭”으로 통일한다.
- 인증/권한: lesson participant only.

### ✅ POST /api/lessons/{lessonId}/community/categories
- 목적: 강사/Admin이 lesson community 커스텀 탭 생성.
- 인증/권한: lesson 소유 TUTOR 또는 ADMIN.
- Request JSON: `{ "name": "숙제방", "sortOrder": 0 }`
- 기본 탭명(`전체글`, `일반글`, `Q&A`, `공지`)은 커스텀 탭명으로 사용할 수 없다.

### ✅ PUT /api/lessons/{lessonId}/community/categories/{categoryId}
- 목적: 강사/Admin이 커스텀 탭 이름/정렬 수정.
- 인증/권한: lesson 소유 TUTOR 또는 ADMIN.

### ✅ DELETE /api/lessons/{lessonId}/community/categories/{categoryId}
- 목적: 강사/Admin이 커스텀 탭 하드 삭제.
- 삭제 전 해당 탭의 게시글은 일반글(`categoryId=null`)로 이동한다.

### ✅ GET /api/lessons/{lessonId}/community/posts?tab=&categoryId=
- 목적: 게시글 목록 + 최신 공지 고정 데이터 조회.
- `tab`: `all`, `general`, `qna`, `notice`, `custom`
- 커스텀 탭 조회 시 `tab=custom&categoryId={id}`를 사용한다.
- Response JSON: `{ "pinnedNotice": LessonCommunityPostSummaryResponse|null, "posts": [...] }`
- 최신 공지는 `notice` 탭을 제외한 모든 탭 상단에 1건 고정되며, 목록과 중복 반환하지 않는다.
- Q&A 비공개 글은 작성 학생 + lesson 소유 강사 + ADMIN에게만 반환한다.

### ✅ POST /api/lessons/{lessonId}/community/posts
- 목적: 게시글 생성.
- Content-Type: `multipart/form-data`
- Fields: `postType`, `title`, `content`, `categoryId`, `qnaPublic`, `files` 또는 `files[]`
- 제한: title 150자, content 5000자, attachments 최대 10개/파일당 10MB 이하.
- NOTICE는 lesson 소유 TUTOR/ADMIN만 생성 가능.

### ✅ GET /api/community/posts/{postId}
- 목적: 게시글 상세 + 첨부 + 댓글 조회.
- 인증/권한: 부모 lesson participant + Q&A private 정책.

### ✅ PUT /api/community/posts/{postId}
- 목적: 작성자가 자기 글 수정.
- Request JSON: `LessonCommunityPostRequest`
- 첨부 수정은 MVP 범위에서 제외.

### ✅ DELETE /api/community/posts/{postId}
- 목적: 게시글 숨김 처리(`is_visible=false`).
- 권한: 작성자, lesson 소유 TUTOR, ADMIN.

### ✅ POST /api/community/posts/{postId}/comments
- 목적: 댓글 생성.
- Content-Type: `multipart/form-data`
- Fields: `content`
- 제한: content 5000자. 댓글 첨부는 MVP 범위에서 비활성화한다.

### ✅ PUT /api/community/comments/{commentId}
- 목적: 작성자가 자기 댓글 수정.

### ✅ DELETE /api/community/comments/{commentId}
- 목적: 댓글 숨김 처리(`is_visible=false`).
- 권한: 작성자, lesson 소유 TUTOR, ADMIN.

### ✅ GET /api/community/attachments/{attachmentId}/file
- 목적: community 첨부파일 조회. PDF/일반 이미지(svg 제외)는 inline, 그 외 타입은 `application/octet-stream` + attachment로 내려준다.
- 인증/권한: 부모 글을 읽을 수 있는 사용자. 숨김 댓글의 첨부는 직접 URL 접근도 404.

### ✅ GET /admin/lesson-communities
- 목적: Admin이 모든 수업 커뮤니티를 검색하고 접근하는 Thymeleaf 화면.
- View: `admin/lesson_communities`
- JS: `static/js/admin_lesson_communities.js`

### ✅ GET /api/admin/lesson-communities?keyword=
- 목적: Admin 수업 커뮤니티 검색. 결과 단위는 lesson community이다.
- 인증/권한: ADMIN only.
- 검색 대상: 수업명, 학원명, 강사명, visible 게시글 제목/본문/작성자명.
- 응답: lesson/academy/tutor 식별자와 공개 상태, 게시글 수, 댓글 수, 최근 게시글 요약.
- MVP 제한: 최대 100개 표시, 숨김/복구/삭제 작업은 기존 community 상세 화면 정책을 따른다.

## 14. 공개 커뮤니티 Q&A API (`/api/open-community`)

StackOverflow식 2계층 Q&A(`/community`): **질문(posts) → 답변(answers)** + 게시판. (V917에서 댓글 폐기 — 답변과 겹침.) 읽기는 비로그인 포함 누구나(anyopen), 작성/답변/좋아요는 로그인, 수정=작성자, 삭제=작성자/Admin soft hide. lesson community와 별개. 본문은 Tiptap(contentJson/contentHtml, sanitize). **게시판 모델(V916)**: `boardType` enum — F2R 커뮤니티 `FREE`(자유게시판) / `QNA`(Q&A) / `SUBJECT`(과목, `subjectId`로 `subjects` 동적 참조) + 공개 BuildIt Wiki 전용 `EXAM_REVIEW`(시험 후기) / `VARIANT`(변형문제) / `MATERIAL`(자료 공유·요청). `SUBJECT`일 때만 `subjectId` 필수. UI 라벨=`boardLabel`. 같은 `community_posts` 테이블을 쓰되 목록은 `GET /api/open-community/posts?scope=` 로 공간이 분리된다 — `scope` 미지정/`community` = F2R 게시판만(기존 `/community` 전체 탭), `scope=wiki` = Wiki 게시판만(`/wiki`). `boardType` 이 요청 scope에 없으면 400. Wiki enum 값 추가는 마이그레이션 불필요(`board_type` VARCHAR + `@Enumerated(STRING)`, CHECK 없음).

**보안 경계**: `GET /api/open-community/posts`·`/posts/**`·`/images/**`만 permitAll. 나머지(write/answer/like, `/answers/**`)는 `/api/**` catch-all 인증. **404/403**: 숨김/미존재 글·답변에 write/update/delete/like → **404**(존재 누설 금지); visible 대상 wrong-author → **403**. **transitive 가시성**: 답변은 답변·답변의 질문이 모두 visible해야 노출. **keyword 검색은 제목(title)만**(본문 LOB라 검색 제외).

### 질문
- `GET /posts?scope=&boardType=&subjectId=&keyword=&sort=` (공개) — scope(`community` 기본 = FREE/QNA/SUBJECT, `wiki` = EXAM_REVIEW/VARIANT/MATERIAL, 그 외 400), boardType(scope 내 값, null=scope 전체, scope 밖이면 400), subjectId(`boardType=SUBJECT`일 때만 의미), keyword=제목, sort=latest|recommended(최근 N일 좋아요). → `CommunityPostListResponse[]`(postId, boardType, subjectId, boardLabel, title, author*, createdAt, answerCount, likeCount, likedByMe, likeAllowed).
- `GET /posts/{postId}` (공개) — 숨김/미존재 404. → `CommunityPostDetailResponse`(boardType, subjectId, boardLabel, title, contentHtml, author*, like*, answers[](answerId, contentHtml, author*, createdAt), **attachments[]**(attachmentId, originalFileName, contentType, fileSize, downloadUrl) — F2R 게시판 글은 빈 배열).
- `POST /posts` (인증) — **JSON**(`Content-Type: application/json`) body `{boardType, subjectId, title, contentJson, contentHtml}`. boardType 불가/누락 400, `SUBJECT`인데 subjectId 누락·미존재 과목 400. 응답 상세.
- `POST /posts` (인증) — **multipart/form-data**(`boardType, subjectId?, title, contentJson?, contentHtml?` + `files`/`files[]`) — 글 + 문서/이미지 첨부를 **한 트랜잭션에서 원자적으로** 생성한다. 첨부 검증·저장 실패 시 글까지 롤백되어 "글만 남는" 고아 글이 생기지 않는다. 첨부 규칙은 아래 `POST /posts/{postId}/attachments` 와 동일. 첨부 없는 multipart 요청도 허용(= JSON 생성과 동일 동작). Wiki 글쓰기(`/wiki/board/{key}/new`) 신규 저장 경로.
- `PUT /posts/{postId}` (작성자, 타인 403, 숨김/미존재 404) — body 동일(JSON). 수정 화면의 새 첨부는 `POST /posts/{postId}/attachments` 로 이어서 올린다(글이 이미 존재하므로 고아 위험 없음).
- `DELETE /posts/{postId}` (작성자/Admin soft hide, 204).
- `POST /posts/{postId}/like` (인증 토글) — 작성 후 N일(`app.community.like-allowed-days`, 기본 30) 경과 400(count 유지), 사용자-질문당 1회(UNIQUE).

### 답변
- `POST /posts/{postId}/answers` (인증) — 숨김/미존재 질문 404. body `{contentJson, contentHtml}`. 응답 상세.
- `PUT /answers/{answerId}` (작성자, 숨김 답변/질문 404, 타인 403).
- `DELETE /answers/{answerId}` (작성자/Admin soft hide, 204).

### 본문 이미지
- `POST /images` (인증, multipart `image`) — 재인코딩 저장(애니메이션 GIF는 GIF로 프레임 보존, 애니메이션 WebP는 WebP 원본 유지, 그 외는 JPEG) → `{imageId, url}`. 비로그인 401.
- `GET /images/{imageId}` (공개 serve). Content-Type은 업로드 시 `community_images.content_type`에 저장된 값(`image/jpeg` / `image/gif` / `image/webp`).

### 게시글 문서 첨부 (V958, `community_post_attachments`) — Wiki 변형문제·자료 공유·요청 전용
- `POST /posts/{postId}/attachments` (인증·작성자, multipart `files`/`files[]`) — 게시판이 `VARIANT`/`MATERIAL`이 아니면 400, 기존 visible + 신규 > 10이면 400, `DocumentUploadValidator.validateAttachment`(확장자 **문서** `pdf/hwp/hwpx/doc/docx/xls/xlsx/ppt/pptx/zip` **+ 이미지** `jpg/jpeg/png/webp` + 매직바이트 교차검증 + 실행파일(MZ/ELF/`#!`) 차단 + 파일당 20MB) 실패 400. content_type은 확장자로 추론해 저장(이미지 = `image/jpeg|png|webp`). tx 롤백 시 storage 정리. → 게시글 상세.
- `DELETE /attachments/{attachmentId}` (작성자 또는 ADMIN, 204) — row + storage 파일 삭제.
- `GET /attachments/{attachmentId}/file` (공개 다운로드) — 글/첨부 비visible 404. **[내려받기] 버튼이므로 파일 종류(이미지·PDF 포함)와 무관하게 항상 `Content-Disposition: attachment`** (`FileDownloadResponses.attachment`) — 브라우저 뷰어로 펼치지 않고 실제 다운로드. 저장된 content_type 유지, RFC5987(UTF-8) 파일명, `X-Content-Type-Options: nosniff`.

- 관련 코드: `CommunityController`, `CommunityService`/`CommunityImageService`, `domain/community/*`(CommunityPost=질문/Answer/CommunityImage, BoardType), `CommunityProperties`(`app.community.*`). 마이그레이션: **`V914`(원본, 불변) + `V915`(Q&A 전환) + `V916`(board_type+subject_id) + `V917`(community_comments DROP — 댓글 폐기)**, 모두 in-place 업그레이드. ※ 적용된 V_파일 재작성 금지, 신규 번호로 추가.

## 15-1. 모의고사 자료·회차 API (`/api/wiki/originals`, `/api/wiki/rounds`) — 로그인 회원 BuildIt Wiki

공개 `/wiki` 의 모의고사 자료(문제지/정답지/**문제풀이 해설/구문독해**). `exam_analyses`(HTML 분석 리포트)와 목적이 달라 별도 테이블(`wiki_exam_originals`, V956)·도메인(`domain/wikioriginal/*`). 파일은 `FileStorage.saveRaw` 원본 저장. **V1093**부터 자료에 회차(연도·월) 구조(`exam_year`/`exam_month`, 기존 행은 `exam_label`에서 백필)가 생겼고, 회차 메타는 `wiki_exam_rounds`가 담당한다 — 메인 회차 지정 시 그 회차가 `/wiki` 메인이 되고 나머지는 `/wiki/archive?year=&month=` 아카이브에서 열람한다(기존 URL·자료·다운로드 경로는 그대로).

**보안 경계**: 회차 메타데이터·자료 목록·다운로드·열람은 로그인 회원, `/api/admin/wiki/**` 는 `/api/admin/**` → ROLE_ADMIN.

### 로그인 회원
- `GET /api/wiki/originals?grade=&year=&month=&docType=` — deleted=false·visible=true, 학년/회차/종류 필터(미지정 시 무필터와 동일). → `WikiExamOriginalResponse[]`(wikiExamOriginalId, title, grade, examYear, examMonth, examLabel, docType, docTypeLabel, subject, subjectLabel, originalFileName, fileExtension, fileSize, isVisible, createdAt, updatedAt, downloadUrl, viewUrl).
- `GET /api/wiki/originals/{id}/download` — 로그인 회원만. 비회원은 401이며 파일 조회·다운로드 로그를 수행하지 않는다. 공개 자료에 한해 `Content-Disposition: attachment` + 확장자로 추론한 content-type + RFC5987 파일명 + `nosniff` (`FileDownloadResponses.attachment`). 미존재/비공개 404.
- `GET /api/wiki/originals/{id}/view` — 로그인 회원만. HTML/이미지(html·htm·png·jpg·jpeg·webp)만 인라인 열람 허용, 그 외 400. `Content-Disposition: inline` + `Content-Security-Policy: sandbox allow-scripts allow-modals` + `nosniff`. 해설 HTML의 문항 이동·글자 크기 조절 스크립트와 인쇄가 동작하지만 allow-same-origin이 없어 불투명 출처로 격리된다(사이트 쿠키·스토리지·DOM 접근 불가, 폼 제출·팝업·상위 이동 차단 유지).

### 회차 (공개 메타 + ADMIN 관리)
- `GET /api/wiki/rounds` — 회원용 회차 목록(최신순, 아카이브 선택용).
- `GET /api/wiki/rounds/current` — 현재 메인 회차. `is_current` 지정이 없으면 최신 공개 회차로 폴백, 공개 회차가 없으면 404. 로그인 필요.
- `GET /api/admin/wiki/rounds` — 전체 회차(비공개·메인 여부 포함).
- `POST /api/admin/wiki/rounds` — params `examYear, examMonth, title, subtitle?, bannerPath?, published(기본 true), current(기본 false)`. 같은 연도·월 중복 시 409. `current=true`면 기존 메인은 해제되고 이 회차만 메인이 된다(공개도 강제).
- `PUT /api/admin/wiki/rounds/{id}` — 제목·부제·배너·공개 여부 수정(bannerPath가 비면 기존 배너 유지).
- `PATCH /api/admin/wiki/rounds/{id}/current` — 메인 지정(단일성 유지).
- `PATCH /api/admin/wiki/rounds/{id}/published` — body `{isVisible}`.
- `DELETE /api/admin/wiki/rounds/{id}` — soft delete(메인 지정도 해제), 204.

### 관리 (ADMIN)
- `GET /api/admin/wiki/originals` — deleted=false 전체(비공개 포함).
- `POST /api/admin/wiki/originals` (multipart) — params `title, grade(1~3), docType(QUESTION|ANSWER|EXPLANATION|SYNTAX), subject?(ENGLISH|KOREAN|MATH|SOCIAL|SCIENCE, 비우면 등록은 ENGLISH·수정은 그대로), visible(기본 true), examYear?, examMonth?, examLabel?`, part `file`(`.pdf/.hwp/.hwpx/.html/.htm/.png/.jpg/.jpeg/.webp` + 매직바이트 교차검증, `app.upload.max-wiki-original-bytes`(기본 50MB) 이내 — 내장 폰트·이미지 해설 HTML 대응 전용 상한, 다른 문서 경로는 `max-document-bytes` 20MB 유지). `examYear`+`examMonth`가 있으면 `exam_label`은 서버가 `"{year} {month}월 모의고사"`로 합성한다(둘 다 없으면 기존처럼 examLabel 필수). 검증 실패 400.
- `PUT /api/admin/wiki/originals/{id}` (multipart) — 위와 동일, `file` 선택(있으면 교체 + 이전 파일 삭제). 연도·월을 모두 비우면 기존 회차 값을 유지한다.
- `PATCH /api/admin/wiki/originals/{id}/visibility` — body `{isVisible}`. 임시저장(비공개) ↔ 공개 전환.
- `DELETE /api/admin/wiki/originals/{id}` — soft delete(deleted=true, visible=false), 204.
- `DELETE /api/admin/wiki/originals/{id}/hard` — 물리 삭제 + storage 파일 삭제, 204.

- 관련 코드: `WikiExamOriginalController`/`WikiExamRoundController`/`WikiExamOriginalService`/`WikiExamRoundService`, `domain/wikioriginal/*`(WikiExamOriginal, WikiExamOriginalDocType, WikiExamRound). 마이그레이션 **`V956`**(원본 테이블), **`V1093`**(회차 열 백필 + `wiki_exam_rounds` + 2026년 9·10월 시드). 업로드 검증은 공용 `DocumentUploadValidator`.

## 15-2. 분석 자료 API (`/api/wiki/analysis-materials`) — 공개 BuildIt Wiki

공개 `/wiki` 의 분석 자료 **문서 파일**(PDF/HWP/HWPX/DOC/DOCX/XLS/XLSX/PPT/PPTX/ZIP). `exam_analyses`(HTML 분석 콘텐츠, `/analyzes`)와 **완전히 분리** — 별도 테이블(`wiki_analysis_materials`, V957)·도메인(`domain/wikianalysis/*`). `FileStorage.saveRaw` 원본 저장, 다운로드로만 제공.

**보안 경계**: `GET /api/wiki/analysis-materials`와 하위 경로는 로그인 회원 전용이다. `/api/admin/wiki/analysis-materials*` 는 `/api/admin/**` → ROLE_ADMIN.

### 공개
- `GET /api/wiki/analysis-materials?grade=` — deleted=false·visible=true, grade(1~3, null=전체), 최신순. → `WikiAnalysisMaterialResponse[]`(wikiAnalysisMaterialId, title, description, schoolName, grade, year, semester, examType, subject, contentType, originalFileName, fileSize, isVisible, createdAt, updatedAt, downloadUrl).
- `GET /api/wiki/analysis-materials/{id}/download` — 로그인 회원만. 비회원은 401이며 파일 조회·다운로드 로그를 수행하지 않는다. 공개 자료에 한해 저장된 `content_type` + `Content-Disposition: attachment; filename*=UTF-8''…` + `nosniff`. 미존재/비공개 404. 실전예상문제도 다른 자료와 같이 내려받을 수 있고 다운로드 로그를 남긴다(2026-11-09 저녁 대표 지시로 내려받기 금지 해제).
- `GET /api/wiki/analysis-materials/{id}/view` — 로그인 회원만(비회원 401, 파일 조회 없음). PDF 자료만 `Content-Type: application/pdf` + `Content-Disposition: inline` + `Cache-Control: private, no-store` + `nosniff`로 내려준다. PDF가 아니면 415. `/wiki` 실전예상문제 열람기(`wiki.js`, pdf.js로 페이지를 canvas 그림으로 표시, 머리글에 `/download`로 가는 '내려받기' 버튼)가 사용한다. '정답 및 해설'이 처음 나오는 쪽부터는 '정답 및 해설 보기' 버튼을 눌러야 보인다. 다운로드 통계에는 기록하지 않는다.

### 관리 (ADMIN)
- `GET /api/admin/wiki/analysis-materials` — deleted=false 전체.
- `POST /api/admin/wiki/analysis-materials` (multipart) — params `title, description?, schoolName?, grade(1~3), year, semester, examType, subject?(blank→"영어"), visible`, part `file`(`DocumentUploadValidator` 통과, 20MB 이내).
- `PUT /api/admin/wiki/analysis-materials/{id}` (multipart) — `file` 선택(있으면 교체 + 이전 파일·content_type 갱신).
- `PATCH /api/admin/wiki/analysis-materials/{id}/visibility` — body `{isVisible}`.
- `DELETE /api/admin/wiki/analysis-materials/{id}` — soft delete, 204.
- `DELETE /api/admin/wiki/analysis-materials/{id}/hard` — 물리 삭제 + storage 파일 삭제, 204.

- 관련 코드: `WikiAnalysisMaterialController`/`Service`/`Repository`, `domain/wikianalysis/*`. 마이그레이션 **`V957`**. 공용: `infrastructure/storage/DocumentUploadValidator`, `infrastructure/web/FileDownloadResponses`.

## 15-2-1. 학습 자료 API (`/api/wiki/learning-materials`) — 공개 BuildIt Wiki

회원이 올리는 모의고사 학습 자료(어휘/Workbook/변형문제/WEEKLY/기타). 별도 테이블(`wiki_learning_materials`)·도메인(`domain/wikilearning/*`). 목록·상세는 공개, 파일 다운로드·미리보기는 로그인 회원, 업로드는 로그인 회원(업로더는 principal 로만 기록). 관리(수정·삭제)는 `/api/admin/**` → ROLE_ADMIN.

- `GET /api/wiki/learning-materials?grade=` — deleted=false, 최신순. → `WikiLearningMaterialResponse[]`.
- `GET /api/wiki/learning-materials/{id}` — 단건 상세.
- `GET /api/wiki/learning-materials/{id}/preview` — PDF·검증된 HTML만 인라인 미리보기(CSP 격리), 그 외 415.
- `GET /api/wiki/learning-materials/{id}/download` — 로그인 회원만(비회원 401).
- `POST /api/wiki/learning-materials` (multipart, 로그인 회원) — params `dataType(VOCAB|WORKBOOK|VARIANT|WEEKLY|ETC), grade(1~3), title?`, part `file`. 제목이 비면 파일명에서 자동 생성.
- `POST /api/wiki/learning-materials/batch` (multipart, 로그인 회원) — 다중 업로드, 파일별 부분 성공 허용.
- `GET /api/admin/wiki/learning-materials` — 전체(삭제 제외).
- `PUT /api/admin/wiki/learning-materials/{id}` (multipart, ADMIN) — params `dataType, grade, title?`(비우면 기존 제목 유지), part `file` 선택(있으면 교체 + 기존 파일 삭제, content_type 갱신).
- `DELETE /api/admin/wiki/learning-materials/{id}` — 물리 삭제 + storage 파일 삭제, 204.

공개 화면 관리: `/wiki`·`/wiki/originals`·`/wiki/analysis` 목록 카드에 ADMIN 전용 수정/숨김 삭제/완전 삭제 버튼(`wiki_admin_manage.js`), 원본·분석 수정은 공용 업로드 모달의 수정 모드(`wiki_admin_upload.js`)를 재사용한다. 학습 자료 수정은 상세(`/wiki/learning/{id}`)의 수정 폼에서 처리한다.

## 15-3. 문항별 Question Wiki + THREAD API (`/api/wiki/questions`) — 공개 BuildIt Wiki (V959)

한 모의고사 문항을 중심으로 질문·해설·토론·변형문제·기출을 축적한다. 하위 데이터는 안정적 `questionWikiId` 로 연결되고, 향후 AI 는 `GET /api/wiki/questions/{id}/context` 한 번으로 문항 전체 맥락을 읽는다(MCP `get_question_wiki_context(questionWikiId)` 가 그대로 감쌀 수 있게).

**보안 경계**: `GET /api/wiki/questions`·`/questions/**` 만 permitAll(목록/상세/Context/첨부 다운로드). write(글/답글/수정/삭제/첨부)는 `/api/**` catch-all → 인증(STUDENT/TUTOR/ADMIN 누구나). 자료 링크는 `/api/admin/wiki/questions/**` → ROLE_ADMIN. 작성자만 수정, 작성자·ADMIN 만 숨김. `@AuthenticationPrincipal` 기준 — request body user id 불신뢰.

**AI 문제제작 비제공 회차 (2026-10-20 운영 결정)**: 2026년 9월 모의고사 문항은 AI 문제제작을 제공하지 않는다. 판정은 `QuestionAiGenerationPolicy`(examYear=2026 + examLabel에 "9월" 포함) 한 곳에서 하고, 상세 화면 섹션 제거(question_wiki_ai.js)·AI 프록시(`POST /problem-generator/wiki/api/ai/complete`의 Reference 마커가 해당 문항이면 403)·`GENERATED_PRACTICE` 저장 403이 같은 정책을 따른다. 다른 회차·서비스의 AI 기능과 기존 생성 데이터는 영향 없음.

### 공개 (read)
- `GET /api/wiki/questions?subject=&grade=&examYear=&examLabel=` — visible 문항, `(grade, questionNumber)` 순. → `QuestionWikiSummaryResponse[]`(questionWikiId, subject, grade, examYear, examLabel, questionNumber, passageGroupKey, title, displayContext, threadCount).
- `GET /api/wiki/questions/{id}` — 단건 요약.
- `GET /api/wiki/questions/{id}/context` — 문항 전체 Context. `QuestionWikiContextResponse`: `question`(문항 정보 + 공동지문 번호), `materials[]`(연결 자료 + downloadUrl), `threads[]`(DISCUSSION 최상위 + `replies[]` 1단계 중첩), `variants[]`(GENERATED_PRACTICE + `variantDetail`), `examEvidence[]`(EXAM_EVIDENCE + `examEvidence`), `aiSummary`(최신 APPROVED 또는 null), `counts`. 각 글은 `category`/`categoryLabel` + `dataKind`/`dataKindLabel` + `participantType`(교육자/학생/운영자) + `mine`/`canManage` + `attachments[]`.
- `GET /api/wiki/questions/attachments/{attachmentId}/file` — `Content-Disposition: attachment` 강제(`FileDownloadResponses.attachment`).

`materials[]`의 현재 문항 연결 HTML에는 AI용 `aiText`가 포함된다. 기존 `wiki_analysis_materials` 파일을 서버에서 읽어 text로 추출한 값이며, 원문을 읽지 못하면 null로 두고 AI 호출 전에 생성이 차단된다. 다른 문항 자료를 조회하거나 자동 연결하지 않는다.\n\n`materials[]` 항목은 사람이 읽을 카드 정보만 담는다: `linkId`, `kindLabel`("모의고사 원본"/"학습자료"), `label`(자료 종류 자유 입력, 예 "상세 해설지"), `title`·`description`·`fileName`(원본 자료에서 해석), `viewUrl`, `previewKind`(`"HTML"` 또는 null), `previewUrl`(HTML 일 때 `/api/wiki/questions/materials/{linkId}/preview`). 삭제된 원본은 응답에서 제외된다. 각 글의 `category`/`dataKind` 는 내부 필드로 유지되나(향후 AI 자동분류·MCP 용) UI 에는 노출하지 않는다.

- `GET /api/wiki/questions/materials/{linkId}/preview` — HTML 학습자료 격리 미리보기(공개). `Content-Type: text/html; charset=UTF-8` + `Content-Disposition: inline` + **`Content-Security-Policy: sandbox; default-src 'none'; img-src data: https:; style-src 'unsafe-inline' https:; font-src https: data:; frame-ancestors 'self'`** + `nosniff`. 프런트는 이 URL 을 `<iframe sandbox>` 로만 연다(부모 DOM 삽입 X, 스크립트 차단, CSS/이미지 유지). HTML 링크가 아니면 404. 파일 다운로드는 여전히 `viewUrl`(attachment 강제)이 담당한다.

### write (인증)
- `POST /api/wiki/questions/{id}/posts` (JSON) — `QuestionThreadPostRequest`{category?, dataKind?, title?, content, parentPostId?, variant?, examEvidence?}. **단순화된 UI 는 `{content}` 만 보낸다** → 서버가 `category=ETC`(미분류) + `dataKind=DISCUSSION` 기본값으로 저장(향후 Browser AI 가 이 값을 갱신). `dataKind=GENERATED_PRACTICE`(API 직접 호출 시) → `variant.questionText` 필수, `EXAM_EVIDENCE` → `examEvidence.schoolName` 필수. → 갱신된 Context. **단, 2026년 9월 모의고사 문항은 AI 문제제작 비제공 회차라 `GENERATED_PRACTICE` 저장이 403**(`QuestionAiGenerationPolicy` — 상세 화면 섹션 제거 + AI 프록시 차단과 동일 정책). 기존 생성 데이터·DISCUSSION 글쓰기는 영향 없음.
- `POST /api/wiki/questions/{id}/posts/{parentPostId}/replies` (JSON) — 1단계 답글(답글의 답글 400, 답글은 항상 DISCUSSION). → Context.
- `PUT /api/wiki/questions/posts/{postId}` (JSON) — 작성자만. **`variant`/`examEvidence` 가 요청에 실제로 들어온 경우에만** 상세를 갱신한다 → 단순화 UI(내용만)로 기존 GENERATED_PRACTICE/EXAM_EVIDENCE 글을 수정해도 원문·상세가 보존된다. → Context.
- `DELETE /api/wiki/questions/posts/{postId}` — 작성자·ADMIN soft-hide. → Context.
- `POST /api/wiki/questions/posts/{postId}/attachments` (multipart, `files`/`files[]`) — 작성자만, 글당 10개·파일당 10MB. → Context.
- `DELETE /api/wiki/questions/attachments/{attachmentId}` — 업로더·글 작성자·ADMIN, 204.

### 관리 (ADMIN) — 학습자료
- `GET /api/admin/wiki/questions/materials/search?q=` — "Wiki 자료에서 찾기": 기존 자료실(`wiki_exam_originals` + `wiki_analysis_materials`, 비삭제)에서 `q`(제목·학교·파일명, 대소문자 무시) 매칭 후보를 통합 반환(최대 60). → `LinkableMaterialResponse[]`(materialKind, kindLabel, materialId, title, meta).
- `POST /api/admin/wiki/questions/{id}/material-links` — 검색해서 고른 자료를 연결. body `{materialKind: EXAM_ORIGINAL|ANALYSIS_MATERIAL, materialId, label?}`. 원본 미존재 404, 중복 409. → `QuestionWikiMaterialLinkResponse`.
- `POST /api/admin/wiki/questions/{id}/materials/upload` (multipart) — "직접 올리기": params `title?`(비우면 문항 정보로 자동 생성), `description?`, `docLabel?`(자료 종류), part `file`. **기존 `WikiAnalysisMaterialService` 의 저장/검증(매직바이트 교차검증, 20MB)을 그대로 재사용**하여 `wiki_analysis_materials` row 를 만들고(grade/year 는 문항에서 파생, semester "공통"·examType=문항 examLabel·schoolName "전국연합") 현재 문항에만 링크를 건다(자동 매핑 없음). Question Wiki 전용 파일 시스템 없음. → `QuestionWikiMaterialLinkResponse`.
  - **허용 확장자 = PDF·HWP·HWPX·DOC·DOCX·XLS·XLSX·PPT·PPTX·ZIP + `.html`/`.htm`** (`DocumentUploadValidator.DOCUMENT_WITH_HTML_EXTENSIONS`). **HTML 은 이 경로에서만 허용** — 전역 자료실(`POST /api/admin/wiki/analysis-materials`)의 `DocumentUploadValidator.validate(file)` 정책은 그대로 HTML 을 거부한다. HTML 은 매직바이트가 없어 실행파일(MZ/ELF/`#!`) 배제 후 선행 공백/BOM 을 건너뛴 첫 바이트가 `'<'` 인지로만 판별한다. `content_type` 은 `text/html` 로 저장.
- `DELETE /api/admin/wiki/questions/material-links/{linkId}` — 연결만 해제(자료 자체는 유지), 204.

- 관련 코드: `domain/questionwiki/*`(`QuestionWikiController`/`QuestionWikiAdminController`/`QuestionWikiPageController`, `QuestionWikiService`/`QuestionThreadService`). SSR: `/wiki/questions`, `/wiki/questions/{id}`(`Cache-Control: no-store`). 마이그레이션 **`V959`**. 화면 단순화 이후 상세 화면은 [학습자료]/[이 문항에 대한 의견] 두 영역 + `+ 의견 남기기` 모달만 노출한다.

## 16. Landing Video Admin / Public API

관리형 영상은 임의 목록이 아니라 아래 고정 3슬롯이다. 슬롯 생성·삭제·정렬 API는 제공하지 않는다.

- `HERO_BACKGROUND`
- `ACADEMY_SHORTS_DEMO`
- `PARENT_REPORT_DEMO`

> ⚠️ 2026-08 Build It 랜딩 개편 이후 `/`가 실제로 쓰는 슬롯은 `ACADEMY_SHORTS_DEMO`(Build It Web 섹션) 하나다.
> `HERO_BACKGROUND`와 `PARENT_REPORT_DEMO`는 `/admin/landing`에서 여전히 업로드·공개 전환이 가능하지만 랜딩 어디에도 렌더되지 않는다.
> 슬롯 정리(제거 또는 Build It 섹션 재배치)는 별도 작업으로 남겨둔다 — enum 값 삭제는 기존 `landing_video_slot` row를 고아로 만든다.

### LandingVideoAdminResponse

```json
{
  "slot": "HERO_BACKGROUND",
  "label": "히어로 배경",
  "description": "랜딩 첫 화면의 자동 재생 배경 영상",
  "visible": true,
  "sourceType": "MANAGED",
  "hasManagedAsset": true,
  "originalFilename": "hero.mov",
  "durationSec": 12,
  "sizeBytes": 8388608,
  "width": 1280,
  "height": 720,
  "previewUrl": "/api/admin/landing/videos/HERO_BACKGROUND/stream",
  "thumbnailUrl": "/api/admin/landing/videos/HERO_BACKGROUND/thumbnail"
}
```

- `sourceType`: `MANAGED`(관리자 업로드) 또는 `BUNDLED`(프로젝트 기본 mp4).
- 번들 상태는 `hasManagedAsset=false`, 기술 메타데이터와 `thumbnailUrl`이 `null`이며 `previewUrl`은 기존 정적 mp4 경로다.
- managed 상태의 `previewUrl`/`thumbnailUrl`은 숨김 상태에서도 ADMIN이 확인할 수 있는 보호 endpoint다.
- 응답에는 `storageKey`, S3 key, 로컬 절대경로를 포함하지 않는다. `visible`은 source 상태와 독립적이다.

### ✅ GET /api/admin/landing/videos

- 목적: 관리자 화면의 고정 3슬롯을 enum 표시 순서대로 조회한다.
- 현재 사용처: `static/js/admin_landing.js`.
- 인증/권한: `ROLE_ADMIN` 전용. 비인증 `401`, STUDENT/TUTOR `403`.
- Response: `200 OK`, `LandingVideoAdminResponse[3]`.
- 비고: 방어적으로 row가 없으면 공개 상태의 `BUNDLED` 응답을 만든다.

### ✅ PUT /api/admin/landing/videos/{slot}

- 목적: 지정 슬롯의 영상을 교체한다. 동기 ffmpeg 변환이 끝난 뒤 응답한다.
- 인증/권한: `ROLE_ADMIN` 전용.
- Request: `multipart/form-data`, part 이름 `video`.
- 서버 검증:
  - 빈 파일, 업로드 100MiB 초과, 길이가 비정상(`N/A`, non-finite, 0초 이하)이거나 60초 이상,
    미지원 video codec은 `400`.
  - 입력 codec: `h264`, `hevc`, `vp8`, `vp9`, `av1`, `mpeg4`.
  - 정규화된 MP4를 다시 probe해 실제 길이를 같은 규칙으로 검증하며, 이 실제 duration/해상도를 저장한다.
  - 변환 mp4 30MiB 초과 또는 poster JPEG 2MiB 초과는 저장 전에 `400`.
- Response: `200 OK`, 교체된 `LandingVideoAdminResponse`.
- 실패:
  - 제한 위반·변환 실패 `400` + `{ "message": string }`.
  - ffmpeg/ffprobe 부재 또는 동시 변환 포화 `503` + `{ "message": string }`.
  - 유효하지 않은 `{slot}` `400`.
- 교체 정합성:
  - 새 mp4/thumbnail 저장 → 슬롯 row lock + `REQUIRES_NEW` DB 원자 교환 → 해당 transaction
    commit 완료 뒤 이전 파일 best-effort 정리 순서다.
  - 저장/DB 실패 시 새 파일만 보상 삭제하고 기존 공개본과 `visible` 값을 유지한다.
  - 숨김 슬롯을 교체해도 자동 공개하지 않는다.

### ✅ PATCH /api/admin/landing/videos/{slot}/visibility

- 목적: asset을 지우지 않고 랜딩 공개/숨김 상태만 변경한다.
- 인증/권한: `ROLE_ADMIN` 전용.
- Request:
  ```json
  { "visible": false }
  ```
- `visible`은 non-null 필수값이다. 누락/null 또는 유효하지 않은 `{slot}`은 `400`.
- Response: `200 OK`, 갱신된 `LandingVideoAdminResponse`.
- 비고: 다시 공개하면 기존 managed asset을 재사용하고, asset이 없으면 번들 mp4로 복원한다.

### ✅ GET /api/admin/landing/videos/{slot}/stream

- 목적: managed mp4 관리자 미리보기. 숨김 슬롯도 조회할 수 있다.
- 인증/권한: `ROLE_ADMIN` 전용.
- Response: `200`, `Content-Type: video/mp4`, `Content-Length`, `Cache-Control: no-store`.
- managed asset이 없으면 `404`; 저장소 읽기/크기 검증 실패 또는 동시 전송 상한 초과는 `503`.

### ✅ GET /api/admin/landing/videos/{slot}/thumbnail

- 목적: managed poster JPEG 관리자 미리보기. 숨김 슬롯도 조회할 수 있다.
- 인증/권한: `ROLE_ADMIN` 전용.
- Response: `200`, `Content-Type: image/jpeg`, `Content-Length`, `Cache-Control: no-store`.
- managed thumbnail이 없으면 `404`; 저장소 읽기/2MiB 상한 검증 실패 또는 동시 전송 상한 초과는 `503`.

### ✅ GET /api/landing/videos/{slot}/stream

- 목적: SSR 랜딩이 선택한 공개 managed mp4 proxy stream.
- 인증/권한: 없음. **GET만** 익명 허용한다.
- Response: `200`, `Content-Type: video/mp4`, `Content-Length`, `Cache-Control: no-store`.
- row 없음, 숨김, 번들 상태 또는 managed asset 없음은 `404`.
- 저장 크기 정보 오류, 실제 바이트 불일치/초과, 저장소 IO 실패 또는 동시 전송 상한 초과는 `503`.
- 교체 정리와 읽기가 경합하면 DB의 최신 key를 다시 읽고, key가 바뀐 경우에만 한 번 재시도한다. public 재시도 시에도 최신 공개 상태를 다시 검사한다.

### 전송/캐시 제한

- public/admin managed 응답은 `FileStorage.readSingleLimited`로 제한된 전체 바이트를 읽어 전송한다.
- 기본 상한은 영상 30MiB, thumbnail 2MiB, 랜딩 동시 전송 3개다. permit은 응답 body 쓰기가 끝날 때까지 유지해 영상 retained payload를 대략 90MiB 이하로 묶는다.
- 현재 HTTP Range를 처리하지 않으며 `206 Partial Content`/`Content-Range`를 제공하지 않는다. 요청은 `200` 전체 응답이다. Range/progressive streaming/CDN은 후속 범위다.
- 안정 URL이 교체 뒤 같은 경로를 사용하므로 public/admin stream 모두 `Cache-Control: no-store`다.

### 삭제 범위

- `DELETE` endpoint와 물리 삭제 UI는 없다.
- 운영자는 숨김/복원 또는 교체만 수행한다. 교체 성공 뒤 이전 asset 정리는 내부 best-effort 작업이며, 임의 슬롯 삭제나 변경 이력/복구 기능은 이번 범위가 아니다.

## 17. Beta Comment API (랜딩 베타 의견)

구 랜딩(`/`)의 "베타 서비스에 한마디 남겨주세요" 폼과 "베타 참여자들의 목소리" 캐러셀을 잇던 API다.

> ⚠️ 2026-08 Build It 랜딩 개편으로 **공개 UI가 사라졌다.** `POST /api/beta-comments`와 어드민 모더레이션
> (`/admin/landing`)은 그대로 살아 있지만, 의견을 남길 화면과 캐러셀을 노출하는 화면이 현재 없다.
> `LandingPageController`도 `betaCarousel`을 더 이상 주입하지 않는다(`BetaCommentService.renderCarousel()`은 미사용 상태).
> 다시 노출하려면 Build It 랜딩에 대응 섹션을 새로 배치해야 한다. 상세: [DOMAIN.md §4.40](DOMAIN.md).

`participantType` enum: `ACADEMY_PRINCIPAL` / `ACADEMY_TUTOR` / `STUDY_ROOM` / `TEACHING_ROOM` / `OTHER`.
`status` enum: `PENDING` / `APPROVED` / `HIDDEN`. 등록은 `APPROVED`로 시작하므로 `PENDING`은 사전 모더레이션을 켠 경우에만 쓰인다.
`highlightLabel` enum: `NEW` / `REVIEWING` / `APPLYING` / `APPLIED` (null = 뱃지 미노출).

### ✅ POST /api/beta-comments

- 목적: 로그인 사용자가 베타 의견을 등록한다. 결과는 `APPROVED`로 저장되어 **랜딩에 즉시 노출된다**(사전 승인 없음). 사후에 어드민이 숨긴다.
- 인증/권한: **인증 필수.** `/api/**` catch-all(`.authenticated()`)이 담당하며 permitAll 예외를 두지 않는다. 미로그인 `401`.
- Request:
  ```json
  { "nickname": "민지", "participantType": "STUDY_ROOM", "comment": "상담 신청 알림 기능이 있으면 좋겠어요." }
  ```
- 서버 검증 (클라이언트 `maxlength`에 의존하지 않고 `BetaComment` 팩토리가 단일 지점에서 판정):
  - `nickname` 필수, trim 후 1~12자. 초과/공백만 `400`.
  - `comment` 필수, trim 후 1~80자. 초과/공백만 `400`.
  - `participantType` 필수, enum 화이트리스트. 누락/미지원 값 `400`.
- Response: `201 Created`, 본문 없음. 승인 전에는 노출되지 않으므로 클라이언트는 성공 여부만 알면 된다.
- 실패: 검증 위반 `400` + **평문 메시지**(JSON 아님 — `GlobalExceptionHandler.handleIllegalArgument`).
- 등록 횟수 제한 없음. 스팸 게이트는 어드민 모더레이션이 유일하다.
- 현재 사용처: `static/js/landing_beta_comment.js`. 401/403이면 공통 로그인 모달(`openLoginModal`)을 연다 — `api.js`의 `fetchAuth`는 401에서 `/home`으로 이탈시키므로 이 폼에서는 쓰지 않는다.

### ✅ GET /api/admin/beta-comments

- 목적: 모더레이션 화면의 한 번 조회 분량. 상태별 목록 3개와 현재 랜딩 구간 판단용 수치를 함께 내린다.
- 인증/권한: `ROLE_ADMIN` 전용 (`/api/admin/**`). 비인증 `401`, STUDENT/TUTOR `403`.
- Response: `200 OK`
  ```json
  {
    "pending": [ { "id": 12, "nickname": "민지", "participantType": "STUDY_ROOM",
                   "participantLabel": "공부방 운영", "comment": "…",
                   "status": "APPROVED", "highlightLabel": null, "highlightText": null,
                   "createdAt": "2026-07-30T13:20:11" } ],
    "approved": [],
    "hidden": [],
    "approvedCount": 0,
    "carouselMaxCards": 10,
    "animationMinCards": 5,
    "highlightOptions": [ { "value": "NEW", "label": "신규" } ]
  }
  ```
- `approvedCount` / `animationMinCards` / `carouselMaxCards`를 내리는 이유: 승인 건수가 0건 / 1~4건 / 5건 이상에서 랜딩 렌더가 달라지므로 어드민이 현재 어느 구간인지 알아야 한다.
- `highlightOptions`는 한글 라벨을 서버가 내려 화면에 리터럴이 중복되지 않게 한다.
- 목록에 상한을 두지 않는다(캐러셀 10건 상한은 공개 렌더에만 적용).
- 현재 사용처: `static/js/admin_beta_comments.js`.

### ✅ PATCH /api/admin/beta-comments/{id}/status

- 목적: 승인/숨김. 승인한 것만 랜딩에 노출된다.
- 인증/권한: `ROLE_ADMIN` 전용.
- Request:
  ```json
  { "status": "APPROVED" }
  ```
- `status`는 non-null 필수. 누락/null `400`.
- **`PENDING`으로는 되돌릴 수 없다** — 이미 검토한 의견이 미검토 큐로 섞여 들어가는 것을 막는다. 시도하면 `400`.
- Response: `200 OK`, 갱신된 항목 1건.
- 실패: 없는 `{id}` `404`.

### ✅ PATCH /api/admin/beta-comments/{id}/highlight

- 목적: 카드 뱃지(`feedback-live`) 지정/해제.
- 인증/권한: `ROLE_ADMIN` 전용.
- Request:
  ```json
  { "highlightLabel": "APPLYING" }
  ```
- **`highlightLabel: null`은 유효한 요청이며 뱃지 해제를 뜻한다** — null을 거르면 해제 경로가 사라진다.
- 미지원 enum 값 `400`, 없는 `{id}` `404`.
- Response: `200 OK`, 갱신된 항목 1건.
- 뱃지가 자유 입력이 아니라 고정 4집합인 이유는 뱃지 폭이 카드 레이아웃을 넘기지 않도록 보장하기 위함이다.

### 관련 코드

- `domain/betacomment/` — `BetaCommentController`(공개 등록), `BetaCommentAdminController`, `BetaCommentService`, `BetaComment`, `BetaCommentStatus`/`BetaCommentHighlight`/`BetaParticipantType`, `BetaCommentCarousel`(복제 불변식).
- 화면: `templates/public/landing.html`(폼 + 캐러셀), `templates/admin/landing.html`(모더레이션 섹션, `/admin/landing`).
- 마이그레이션: `V939__add_beta_comments.sql`.
## 18. Problem Generator API (`/problem-generator`, 1단계)

### ✅ SSR 화면 `/problem-generator/**`

- 목적: AI 문제 생성기 7메뉴 스튜디오 목업을 Thymeleaf + vanilla JS로 제공한다.
- 경로:
  - `/problem-generator` — 문제 생성기
  - `/problem-generator/digital-twin` — Digital Twin 자료 업로드
  - `/problem-generator/questions` — 강사 문제 DB
  - `/problem-generator/exam` — 내신 실전 제작
  - `/problem-generator/wrong-notes` — 학생별 오답노트
  - `/problem-generator/textbooks` — 교과서 DB
  - `/problem-generator/schools` — 학교별 DB
- 인증/권한: STUDENT / TUTOR / ADMIN. 비로그인 HTML 요청은 `/?login=required`로 302 리다이렉트한다. 목적지는 비로그인 목적지 통일 원칙대로 `/`를 유지하고, 랜딩(`static/js/landing_buildit.js`)이 `login=required`를 읽어 안내 alert + 공통 로그인 모달을 연 뒤 쿼리 마커를 지운다. 비로그인 JSON 요청은 기존대로 401이다.
- 비고: 자료 업로드/조회와 Gemini BYO 키 기반 문제 생성 테스트가 실동작한다. Gemini 키는 요청 바디로만 전달하며 서버 DB/설정 파일에 저장하지 않는다.
- Wiki FastAPI 문제 생성은 선택된 Digital Twin의 유형 ID를 서버 카탈로그의 한글명·세부 지침으로 변환한다. `grammar`는 화면의 `시험 범위 주요 문법 사항` 전용 입력값이며 문법·서답형 우선 지시로 전달되고 각 문항 `raw_json.grammarFocus`에 추적 저장된다. 응답은 밑줄/선택지/순서형 구조와 서답형 완결성·단어 수 조건을 검증하며 1회 자동 보정 재요청 후에도 실패하면 `502`로 거부하고 저장하지 않는다.


### 내신위키 원문 자료실

- 기존 인증 경로 `/problem-generator/wiki/api/textbook-materials`의 GET·POST와 `/{id}/original` 다운로드를 사용한다. 자료는 해당 Wiki Workspace의 교과서 DB에 저장한다.
- 원문 등록은 multipart의 `grade`(중1~고3), `publisher`(교과서·출판사·저자 또는 시험명), `lesson`(단원 또는 시행 연도·월), `title`, `tags`, `file`을 사용한다. `tags`는 `내신위키:영어:교과서 원문`, `내신위키:수학:교과서 원문`, 과목별 `모의고사 원본` 또는 `내신위키:수학:단원별 문제`다.
- HTML·PDF·HWP·HWPX·DOC·DOCX 파일은 최대 60MB까지 원본 바이트로 보관한다. 영어 모의고사 원본의 고1~고3에 한해 MP3도 같은 회차에 등록할 수 있다. MP3는 시행일을 `2018년 6월` 형식(2018~2026년, 1~12월)으로 보내며, 파일 시그니처를 확인한 뒤 `audio/mpeg`로 저장한다. 같은 위치에서 동일 바이트를 재시도하면 저장된 행을 반환한다. 등록 위치나 파일 형식이 올바르지 않으면 400이다.

### ✅ POST /api/problem-generator/gemini/generate

- 목적: 브라우저에서 입력한 BYO Gemini API 키로 중등 영어 내신 문제를 생성한다. 브라우저 CORS 회피를 위해 서버가 Google Gemini `generateContent` 호출을 프록시한다.
- 인증/권한: 인증 필수(STUDENT / TUTOR / ADMIN).
- 저장 정책: `apiKey`는 요청 처리 중에만 사용하며 DB/로그/설정 파일에 저장하지 않는다. 프론트는 `sessionStorage`에만 보관한다.
- Request JSON:
  ```json
  {
    "apiKey": "<사용자 BYO Gemini API key>",
    "grammar": "분사구문, 관계대명사 what",
    "passage": "새 지문 또는 출제 조건",
    "count": 3,
    "difficulty": "학교 평균",
    "materialTitle": "압구정중 2학년 1학기 기출 분석"
  }
  ```
- 외부 호출: `POST https://generativelanguage.googleapis.com/v1beta/models/gemini-3.6-flash:generateContent`, 헤더 `x-goog-api-key`.
- `materialTitle`은 선택한 Digital Twin 자료명을 생성 프롬프트 컨텍스트로 전달한다. 자료 원문/이미지 bytes는 전송하지 않는다.
- Response: `200 OK`
  ```json
  {
    "model": "gemini-3.6-flash",
    "text": "{\"questions\":[...],\"summary\":...}"
  }
  ```
- 실패: 키/프롬프트 누락 `400` 계열, Gemini 인증/모델/쿼터 오류는 `5xx` 응답 메시지로 표시한다.


### ✅ Problem Generator 저장 문제 API

#### POST /api/problem-generator/question-sets

- 목적: Gemini 생성 결과를 사용자별 문제 묶음으로 저장한다. 긴 지문은 `passages`, 개별 문항은 기존 `questions(source=GENERATED)`에 저장하고, `problem_generator_question_sets` / `problem_generator_set_questions`가 소유자·묶음·정렬을 관리한다.
- 인증: `STUDENT` / `TUTOR` / `ADMIN`
- Request(JSON):
  - `title` — 저장 묶음 제목(없으면 Gemini summary fallback)
  - `grammar` — 생성 시 핵심 문법(optional)
  - `promptPassage` — 생성 시 공유 지문/paragraph(optional, 있으면 `passages`에 1건 저장 후 문항들이 공유)
  - `model` — 예: `gemini-3.6-flash`
  - `rawResponseJson` — Gemini 생성 JSON(`questions[]` 필수)
  - `materialId` — 문제 생성 화면에서 선택한 Digital Twin 자료 ID(optional). 저장 묶음과 자료를 연결한다.
- Response: `QuestionSetDetailResponse`

#### GET /api/problem-generator/question-sets

- 목적: 내 PRIVATE 문제 묶음 + PUBLIC 문제 묶음을 최신순 조회한다.
- Query: `page`, `size`
- Response: Spring `Page<QuestionSetSummaryResponse>`

#### GET /api/problem-generator/question-sets/{setId}

- 목적: 저장 묶음 상세와 포함 문항, 공유 지문 내용을 조회한다.
- 권한: 소유자, ADMIN, 또는 PUBLIC 묶음.

#### PATCH /api/problem-generator/question-sets/{setId}

- 목적: 묶음 제목/핵심 문법/공유 prompt passage/visibility를 수정한다.
- 권한: 소유자 또는 ADMIN. `PUBLIC` 전환은 ADMIN만 가능.

#### PATCH /api/problem-generator/question-sets/{setId}/questions/{questionId}

- 목적: 저장된 GENERATED 문항의 발문, 선택지, 정답, 해설, 배점과 공유 지문 내용을 수정한다.
- Request(JSON): `questionType`, `questionText`, `choices[]`, `correctAnswer`, `explanation`, `questionLabel`, `point`, `passageContent`

#### DELETE /api/problem-generator/question-sets/{setId}

- 목적: 저장 문제 묶음을 삭제한다. 연결된 GENERATED `questions`와 이 묶음에서 만든 `passages`도 함께 정리한다.
- 권한: 소유자 또는 ADMIN.

### ✅ 영어 문법 문제은행 API (`/api/problem-generator/grammar-bank`)

내신위키 SPA의 '문법 문제은행' 메뉴와 **독립 페이지 `/grammar-items`**, 그리고 AI·MCP가 사용하는 Spring API다. 독립 화면 주소는 `https://feel2real.co.kr/grammar-items`(내신위키와 분리된 전용 SPA 엔트리, 정적 자산은 `/grammar-items/assets/**`). 비회원은 로그인 안내로 이동하고 로그인 후 `/grammar-items`로 복귀한다.

- **접근 권한(서버 강제)**: `GrammarBankAccessGuard`가 모든 `grammar-bank` API·화면에서 **ADMIN 역할 또는 운영 계정 `modu`**만 허용한다. `modu`는 문자열 loginId가 아니라 인증된 주체의 고유 식별자(`users.user_id`)로 판정하며(loginId는 저장소에서 실제 id를 조회하는 데만 사용), `modu`에 ADMIN 권한을 부여하지 않는다. 미로그인은 401, 로그인했으나 권한이 없으면 403. 프론트 메뉴 숨김에 의존하지 않는다. 다른 서비스 권한·계정 데이터는 변경하지 않는다.

- `GET /tags` — 문법 유형 사전(시드 14종).
- `GET /stats` — 대시보드: 전체/검수 필요/승인/반려, 학년별·유형별 집계.
- `GET /questions` — 검색. Query: `recommendedGrade(M1..H3|UNKNOWN)`(권장 학습 학년), `schoolLevel(M1..H3|COMMON|UNKNOWN)`(기존 학년), `tagIds(반복, OR)`, `questionFormat`, `difficulty`, `reviewStatus`, `rightsStatus`, `minConfidence`, `maxConfidence`, `search`(발문·키워드 LIKE), page/size. REJECTED는 기본 제외.
- 운영자 검수 묶음 화면 `/problem-generator/grammar-review-batch.html`은 기존 조회·PATCH·검수 API를 순서대로 사용한다. JSON 배열의 `externalRef`, 원문·선택지·정답·해설 지문 해시(`expectedHash`, `resultHash`), 기존 상태(`expectedStatus`), 수정할 필드(`patch`)를 대조한다. 외부 ID 중복·원문 변경은 실패로 기록하고, 내용·분류 저장 후 최종 판정을 적용한다. 중간 실패 뒤 같은 결과로 재시도할 수 있으며, 판정은 입력한 검수 결과에 있는 문항에만 적용된다. API 권한은 ADMIN·modu로 유지한다.
- `GET /questions/{questionId}` — 목록·상세는 `recommendedGrade`를 기존 `schoolLevel`과 별도로 반환하고 상세는 `reviewMetadata`(수입본 전체 스냅샷)를 추가한다. 상세: 발문·선택지·정답·해설·지문·원본 파일(material)·위치·자동 분류 근거·변형본 이력.
- `PATCH /questions/{questionId}` — 본문/정답/해설/배점 수정(ADMIN·modu), 수정 시 NEEDS_REVIEW.
- `PATCH /questions/{questionId}/profile` — 기존 학년/형식/난이도/키워드/권한/태그 수정. `recommendedGrade`(M1..H3, UNKNOWN=분류 해제)를 별도 수정할 수 있다. 권장 학년·태그 수정은 NEEDS_REVIEW로 전환한다. 권장 학년 변경 이력(이전/이후/사용자/시각)은 JSON에 추가되며 수입 스냅샷과 기존 학년은 유지한다.
- `POST /questions/{questionId}/review` — 검수 판정 `{status: APPROVED|REJECTED, tagIds?, primaryTagId?}` (ADMIN·modu).
- `POST /questions/{questionId}/variants` — AI 수정본을 원본과 별도 GENERATED 문항으로 등록(변경 이력·PENDING).
- `POST /variants/{variantId}/review` — 변형본 승인/반려 `{status, reviewNote}`.
- `POST /import` — JSON 문항 대량 수입 `{materialId?, defaultRightsStatus?, records:[{stem,choices,answer,explanation,grammar_tags,school_level,format,difficulty,confidence,external_ref,page,question_number,passage}]}`. 선택 필드 `review_metadata`로 검토본 전체를 보존하고 외부 ID 일치를 검증한다. 검토본 수입은 영어 subject 행 잠금 후 전체 자료에서 external_ref를 대조한다. 동일 스냅샷 재수입은 skip, 같은 ID의 다른 스냅샷 또는 같은 본문의 다른 ID는 실패로 보고하며 덮어쓰지 않는다. 기존 JSON/CSV는 본문 해시·(material,external_ref)·(material,source_position) 중복 건너뜀을 유지한다. 저신뢰/용어 무매칭은 NEEDS_REVIEW 보류. ADMIN·modu 전용.
- `POST /import/csv` — CSV 파일(multipart `file`) 또는 `text/plain` 본문 동일 파이프라인.
- `POST /ai/find` — `{request:"중2 수동태 객관식 문제 30개 찾아줘"}` → 필터(AI 또는 키워드 매핑)로 **실제 DB 검색 결과만** 반환 `{usedAi, extractedFilters, totalFound, questions[], answer}`.
- 선택함/문제집: `GET|POST /collections`, `GET|PATCH|DELETE /collections/{id}`, `POST /collections/{id}/items`, `DELETE /collections/{id}/items`, `POST /collections/{id}/reorder`, `POST /collections/{id}/book`(BASKET→BOOK 복제). 소유자 격리.
- `POST /collections/{id}/designcraft` — (코드 보존) 선택 문항을 조판한 markdown 원고를 기존 `POST /api/publishing/jobs` 파이프라인에 반입. DesignCraft는 당분간 로컬 PC에서 쓰므로 운영에서는 실행되지 않고, 화면에서 이 웹 전달 버튼은 노출하지 않는다.
- 원고 다운로드(로컬 DesignCraft 입력용, 웹 편집기 실행 없음): `GET /collections/{id}/manuscript.md`(text/markdown), `GET /collections/{id}/manuscript.html`(text/html), `GET /collections/{id}/manuscript.json`(application/json, `{title,kind,questionCount,questions:[{number,questionId,schoolLevel,recommendedGrade,difficulty,externalRef,reviewMetadata,grammarTags,passage,questionText,choices,correctAnswer,explanation}]}`). `Content-Disposition: attachment`. 같은 `buildManuscript` 로직을 재사용하며 ADMIN·modu 가드를 적용한다.

### ✅ POST /api/problem-generator/gemini/chat

- 목적: 우측 `박원장 AI` assistant가 브라우저에 임시 저장된 BYO Gemini 키로 작업 컨텍스트 기반 대화를 수행한다.
- 인증/권한: 인증 필수(STUDENT / TUTOR / ADMIN).
- 저장 정책: `apiKey`는 요청 처리 중에만 사용하며 DB/로그/설정 파일에 저장하지 않는다. 프론트는 문제 생성기와 동일하게 `sessionStorage`의 `f2r_msc_gemini_key`를 읽는다.
- Request JSON:
  ```json
  {
    "apiKey": "<사용자 BYO Gemini API key>",
    "message": "이 지문으로 문법 문제 3개 가능해?",
    "context": "현재 작업 컨텍스트 문구"
  }
  ```
- Response: `200 OK`
  ```json
  { "model": "gemini-3.6-flash", "text": "가능합니다..." }
  ```

### ✅ POST /api/problem-generator/materials

- 목적: 로그인 사용자가 Digital Twin 개인 자료(PRIVATE)를 업로드한다.
- 인증/권한: 인증 필수. 업로드 결과는 본인만 조회/삭제 가능하다.
- Content-Type: `multipart/form-data`
- Request parts/params:
  - `files`: 이미지 파일 1~20개. 1단계는 이미지(`image/*`)만 허용한다.
  - `title`: 필수, trim 후 1~150자.
- 저장: `UploadedFileIngestor`를 통해 20MB 문서 상한(`UploadSizeGuard`)과 `ImageSanitizer` 정규화(최장변 1600px, GIF/WebP 보존 정책 포함)를 공유한다.
- Response: `201 Created`, `List<MaterialResponse>`
  ```json
  [{
    "materialId": 1,
    "title": "압구정중 2학년 기출",
    "originalFileName": "exam.png",
    "fileType": "IMAGE",
    "fileSize": 12345,
    "visibility": "PRIVATE",
    "uploadedBy": 10,
    "pageCount": 1,
    "createdAt": "2026-08-08T14:00:00"
  }]
  ```
- 실패: 빈 파일/비이미지/제목 오류 `400`, 비로그인 `401`.

### ✅ POST /problem-generator/wiki/api/educator-insights

- 목적: Wiki `지능 → 수업 인사이트 기록`에서 수업 직후의 관찰과 교육자 판단을 Educator Brain 컨텍스트로 저장한다.
- 현재 사용처: React Wiki `InsightRecorder`.
- 전달 경로: Wiki frontend → Spring `BuildItWikiProxyController` → FastAPI `POST /api/educator-insights`.
- Request JSON: `content`(필수, 최대 10,000자), `school`, `grade`, `student_context`, `lesson_context`(선택).
- Response: `201 Created`, 저장된 insight row.
- 실패: 내용 공백 또는 길이 초과 `400`.
- 비고: 이번 범위는 생성/최근 조회이며 수정·삭제 API는 제공하지 않는다.

### ✅ GET /problem-generator/wiki/api/educator-insights?limit=5

- 목적: 최근 수업 인사이트를 최신순으로 조회한다.
- 현재 사용처: React Wiki `InsightRecorder` 최근 기록, 내신Wiki V1 STEP 2 `수업 인사이트 기록` 목록(NaesinWikiV1이 `limit=100` + school/grade/year/semester/exam Context로 조회).
- 전달 경로: Wiki frontend → Spring proxy → FastAPI `GET /api/educator-insights`.
- Query: `limit` 1~200(범위 밖 값은 서버에서 보정), 기본 5. 선택 필터 `school`, `grade`, `year`, `semester`, `exam`.
- Response: `200 OK`, insight row 배열.

### ✅ GET /problem-generator/wiki/api/schools

- 목적: Wiki 학교 선택 UI에 기존 SQLite 기록의 학교 → 학년 → 시험 계층과 Digital Twin 연결 상태를 제공한다.
- 전달 경로: Wiki frontend → Spring `BuildItWikiProxyController` → FastAPI `GET /api/schools`.
- 데이터 원천: `digital_twin_profiles`의 active row와 기존 `generated_questions`, `students`의 학교·학년·시험 값을 합친다. 기존 row를 이동하거나 새 DB로 복사하지 않는다.
- Response: `[{ school, grades: [{ grade, exams: [{ exam, twinId, version, updatedAt, hasDigitalTwin }] }] }]`. 기존 학교 기록만 있고 Twin이 없으면 `twinId/version=null`, `hasDigitalTwin=false`다.

### ✅ POST /problem-generator/wiki/api/schools/rename

- 목적: 관리자가 학교명을 한 번에 바꾼다(예: `덕명중` → `덕명여중`). 내신위키 화면의 학교 선택 옆 「학교명 변경」 버튼이 쓴다.
- 권한: 서명 identity의 ADMIN만(`_require_workspace_admin`). 그 밖은 `403`.
- Request(JSON): `{ from_school, to_school, dry_run }`. `dry_run` 기본값은 `true`(바뀔 건수만 계산, DB 변경 없음).
- 동작: 현재 workspace SQLite에서 `school` 컬럼이 있는 모든 테이블(학교 프린트·기출·FINAL 완성본·생성 문항·Digital Twin·학생·인사이트 등)의 `school = from_school` 행을 `to_school`로 바꾼다. Digital Twin은 `profile_json.school`도 함께 바꾼다. 테이블 목록은 `sqlite_master`에서 찾는다.
- Response: `200 { from_school, to_school, dry_run, counts: { 테이블명: 건수 }, total }`. 빈 이름이나 같은 이름은 `400`.
- 화면 흐름: 새 이름 입력 → 미리보기(`dry_run=true`) 건수 확인창 → 확인 시 `dry_run=false` 실행 → 학교 목록을 다시 불러와 새 이름으로 선택.

### ✅ PATCH /problem-generator/wiki/api/exam-materials/{id}/title

- 목적: 자료(학교 프린트·기출·분석·작업기록) 1건의 제목만 바꾼다. 원본·본문·JSON은 그대로 둔다. 학교명을 바꾼 뒤 제목에 남은 옛 이름을 고칠 때 쓴다.
- Request(JSON): `{ title }`(앞뒤 공백 제거). Response: `200 { id, title }`. 빈 제목 `400`, 없는 자료 `404`.

### ✅ Generated Question Store (MCP 생성문항 자동저장)

- 목적: Claude MCP가 Wiki 학습자료로 생성한 시험문항을 `Source Material → Generated Test → Questions` 관계를 유지한 채 영구 저장한다. 새 저장 로직을 만들지 않고 기존 `question_contract.validate_transform` + `_save_generated`(mode='mcp')를 재사용한다.
- 스키마: `source_materials`((school,grade,title) unique upsert), `generated_tests`(external_id idempotency, source_material_id FK, source_page, twin_id/twin_label/twin_pattern, difficulty, target_vocabulary/target_grammar JSON, generation_source, question_count), `generated_questions.test_id`(nullable, 기존 row는 NULL).
- MCP tool: `save_generated_test(school, grade, source_material, questions[, source_page, test_type, title, digital_twin, twin_pattern, difficulty, target_vocabulary, target_grammar, target_passage, year, semester, exam, publisher, lesson, material_type, external_id])`. 문항 계약 검증을 어떤 쓰기보다 먼저 하고(all-or-nothing), 저장 성공 시에만 `{saved:true, test_id, question_count, source_material, source_page, duplicate}`를 반환한다. 저장 실패는 `storage: failed —` 접두 오류로 생성 성공과 구분한다. `external_id` 미지정 시 요청 내용으로 파생해 같은 요청 재시도가 중복 저장되지 않는다. Wiki 문제 생성 workflow의 기본 마지막 단계다.
- `POST /problem-generator/wiki/api/generated-tests`: MCP tool과 동일 입력(JSON)을 받는 REST 경로. Response `200`(dup 포함) / `422`(문항 검증 실패, 아무 것도 저장 안 함) / `500`(저장 중 실패).
- (2026-11) `DELETE /problem-generator/wiki/api/generated-tests/{id}`: 생성 시험 1건과 그 문항(`generated_questions.test_id`)을 함께 지운다. Response `200 {ok, test_id, deleted_questions}` / `404`. 같은 `external_id`로 고친 시험을 다시 저장하려면 먼저 지운다.
- (2026-11) 문항 그림 표시: 문항 글(stem·sourceText·선택지)에 `[[img:/naesin/…/파일.webp]]`를 넣으면 Wiki 문항 카드(`QuestionCard`)가 같은 사이트 그림으로 보여 준다. `/naesin/` 아래 webp·png·jpg만 허용하고, 다른 주소·`..`는 그리지 않는다. 저장값·MCP context에는 표시 그대로 남는다.
- `GET /problem-generator/wiki/api/source-materials?school=&grade=`: `source_materials` 목록 + `test_count`.
- `GET /problem-generator/wiki/api/source-materials/{id}/generated-tests`: 해당 학습자료의 생성 시험 목록.
- `GET /problem-generator/wiki/api/generated-tests/{id}`: `{ test: {...메타, target_vocabulary/grammar 파싱}, questions: [list_questions 형태, test_id로 필터·id 오름차순] }`.
- `GET /problem-generator/wiki/api/workspaces/final/context` 응답에 `generated_tests` 키가 추가된다(추적성). 기존 키는 그대로 유지.
- (2026-11) 문항 근거·검증 기록: `questions[]` 각 항목에 선택 필드 `evidence{past_exam, school_print, changed}`, `verify{independent_answer, status('일치'|'불일치'|'복수정답 의심'|'해설 근거 부족'), note}`, `teacher{action}`를 함께 보낼 수 있다(모두 문자열, 다른 키·status 값은 422). 저장 원문(`raw_json`)에 그대로 남고, `GET /api/questions`·`GET /api/questions/{id}`·`GET /api/generated-tests/{id}`·`workspaces/final/context`의 `generated_questions` 각 문항에 `evidence`/`verify`/`teacher`(없으면 `null`)로 실린다. 스키마 변경 없음.
- (2026-11) `workspaces/final/context`의 `final_deliverables[]`: `html_text`가 비어 있고 원본이 HTML이면 원본에서 `_sanitize_exam_html`로 본문(이미지 data URI·script·style 제외, 최대 200,000자)을 뽑아 `html_text`로 돌려주고 `html_source='original'`로 표시한다. 저장값은 바꾸지 않는다. 저장된 HTML이면 `html_source='saved'`, 둘 다 없으면 `null`.
- (2026-11) `GET /problem-generator/wiki/api/workspaces/jikbo/context`(MCP `get_jikbo_context`): 직보는 학교 프린트(학습지 원본) 기반이다. 응답에 `school_prints`(final context와 같은 항목, 본문 포함)가 추가되고, `ready`는 학교 프린트나 FINAL 중 하나라도 있으면 `true`다. `latest_final`·`post_final_insights`·`student_weaknesses`·`jikbo_deliverables`는 그대로다.
- 사용처: React Wiki `생성 문제` 페이지(`GeneratedTestBrowser`) — 학교/학년 → 학습자료 → 생성 시험 → 학생용 문제 / 정답·해설 / 출제 정보.

### ✅ POST /problem-generator/wiki/api/assistant/chat

- 목적: Wiki Assistant가 현재 목표와 관련된 최소 DB 컨텍스트를 확인하고 대화형 작업 안내를 반환한다.
- 전달 경로: Wiki frontend → Spring `BuildItWikiProxyController` → FastAPI `POST /api/assistant/chat`. 요청의 임시 `api_key`가 있으면 해당 Gemini 키를 우선 사용하고, 없으면 서버 `GEMINI_API_KEY`, 둘 다 없거나 호출 실패 시에만 규칙 기반 응답으로 전환한다. 키는 저장하지 않는다.
- Request JSON: `message`, 세션 structured `state`, 최근 `history`(최대 8개 전송), 첨부의 `name/type` 메타데이터. 첨부 파일 본문은 저장하거나 전송하지 않는다.
- Response: `text`, 갱신된 `state`, 최소 조회 결과 `context`, 기존 Wiki 화면 `page/action`, 응답 `model`.
- AI: 서버 환경의 `GEMINI_API_KEY`가 있을 때 기존 Gemini 텍스트 호출을 재사용한다. 키 미설정·호출 실패 시 `rules-fallback` 답변을 반환한다. 브라우저에 서버 키를 노출하지 않는다.
- 부작용: 조회 전용이며 DB 생성·수정·삭제를 하지 않는다.

### ✅ Wiki AI Router / A/B API

- `GET /problem-generator/wiki/api/ai/providers`: OpenAI/Gemini/OpenRouter의 server-key availability와 모델 ID만 반환한다. 예전 선택 키의 `model`과 `defaultModel`은 기본 체인 이름(`google/gemini-3.7-flash → gpt-6-luna`)이다. 키 값은 반환하지 않는다.
- `GET /problem-generator/wiki/api/ai/openrouter/free-models`: 백엔드가 OpenRouter 공식 `/api/v1/models`를 조회해 허용 제작사(비중국)의 무료 text-generation 모델만 반환한다. `autoModel`은 기본 체인 이름이다. `:free` 또는 prompt/completion 가격이 모두 0인 모델을 무료로 판정하며 `id`, `name`, `contextLength`, `structuredOutput`만 노출한다. 조회 실패 시 마지막 성공 cache 또는 빈 목록을 반환한다.
- `POST /problem-generator/wiki/api/questions/generate`: `provider=auto|gemini|openrouter-free|ox-alpha|openrouter:<model-id>`를 받는다. 일반 UI는 API 키를 전송하지 않으며 서버 `GEMINI_API_KEY`/`OPENROUTER_API_KEY`를 사용한다. legacy request key 필드는 관리자·개발 호환용 optional override로만 유지한다.
- `auto`·`qwen`·`ox-alpha`·`openrouter-free`는 기본 체인(Gemini Flash → OpenAI Luna)을 쓴다. 명시적으로 고른 `gemini`·허용 제작사 `openrouter:<model>`은 실패해도 다른 결과로 바꾸지 않는다.
- 성공 응답은 실제 `provider`, `model`을 반환한다. 키 원문은 응답·DB·로그에 저장하지 않는다.
- `POST /problem-generator/wiki/api/questions/ab-compare`: 같은 school/grade/exam/twin/types/grammar/passage 계약을 Gemini와 Ox Alpha에 각각 전송하고 provider별 `resultId`, `model`, 검증된 questions를 반환한다. 한 provider 실패 시 다른 결과와 provider별 오류를 반환한다.
- `POST /problem-generator/wiki/api/questions/ab-evaluations` 및 `GET .../ab-evaluations`: 기존 A/B 평가 저장·조회 계약을 유지한다.

### ✅ GET /api/problem-generator/materials

- 목적: 현재 사용자가 접근 가능한 자료 목록을 페이지로 조회한다.
- 인증/권한: 인증 필수. 결과는 `본인 PRIVATE + 전체 PUBLIC`만 포함한다.
- Query: `page`, `size` (`Pageable`, 기본 size 20).
- Response: `200 OK`, Spring `Page<MaterialResponse>` JSON.

### ✅ GET /api/problem-generator/materials/{materialId}/file?page=N

- 목적: 접근 가능한 자료 파일을 inline bytes로 조회한다. PDF 저장 키의 경우 `page`는 1-based 페이지 번호다.
- 인증/권한: PUBLIC이거나 업로더 본인이거나 ADMIN일 때만 200. 타인 PRIVATE는 403.
- Response: `200 OK`, 이미지 bytes. 읽기 실패/없는 자료는 404.

### ✅ DELETE /api/problem-generator/materials/{materialId}

- 목적: 자료 row와 storage 객체를 삭제한다.
- 인증/권한: 업로더 본인 또는 ADMIN. 타인 PRIVATE/PUBLIC 삭제 시도는 403.
- Response: `204 No Content`. storage 삭제는 best-effort이며, 이미 사라진 객체는 성공으로 간주한다.

### ✅ POST /api/admin/problem-generator/materials

- 목적: ADMIN이 공용(PUBLIC) Digital Twin 자료를 업로드한다.
- 인증/권한: `ROLE_ADMIN` 전용(`/api/admin/**`). STUDENT/TUTOR는 403.
- Content-Type / Request / Response: `POST /api/problem-generator/materials`와 동일하되 `visibility=PUBLIC`으로 저장한다.

### ✅ PATCH /api/admin/problem-generator/materials/{materialId}/visibility

- 목적: ADMIN이 자료 공개 범위를 PRIVATE/PUBLIC으로 변경한다.
- 인증/권한: `ROLE_ADMIN` 전용.
- Request:
  ```json
  { "visibility": "PUBLIC" }
  ```
- Response: `200 OK`, 갱신된 `MaterialResponse`. 없는 자료는 404.

### 관련 코드

- `domain/problemgenerator/` — `ProblemGeneratorPageController`, `ProblemGeneratorMaterialController`, `ProblemGeneratorGeminiController`, `ProblemGeneratorMaterialService`, `GeminiProblemGenerationService`, `ProblemGeneratorMaterial`, `MaterialVisibility`.
- 업로드 공용 컴포넌트: `infrastructure/storage/UploadedFileIngestor`.
- 화면: `templates/problem-generator/page.html`, `fragments/_problem_generator_shell.html`, `static/js/problem_generator.js`, `static/css/problem_generator.css`.
- 마이그레이션: `V945__add_problem_generator_materials.sql`.

### Wiki 고3 수능 영어 API

- `POST /problem-generator/wiki/api/csat/uploads` (`multipart/form-data`): `exam_kind=half|full`, `metadata_json`, `file`을 받는다. HWP 5.x OLE/HWPX/JSON/TXT를 서버에서 추출해 canonical 문항과 실패 목록을 검수용으로 반환하며 아직 저장하지 않는다. HWP는 `olefile`과 HWP 레코드/zlib 추출을 사용한다. 암호화·배포용·구형 HWP 3.x·손상 파일은 `400`, 30MB 초과는 `413`, 미지원 확장자는 `415`다. 키/원본 파일은 저장하지 않는다.
- `POST /problem-generator/wiki/api/csat/imports` (`application/json`): 검수·수정한 canonical 문항, source SHA-256, parser, metadata, 추출 원문을 SQLite에 저장한다. 같은 `(source_hash, exam_kind)`는 `409`다. 현재 owner scope는 `shared`이며 원본 파일은 저장하지 않는다.
- `GET /problem-generator/wiki/api/csat/types`: 18~45 번호별 표준 유형 메타데이터를 반환한다.
- `GET /problem-generator/wiki/api/csat/questions`: `exam_kind`, `question_no`, `type_id`, `mismatch` 필터로 저장 문항을 조회한다. 번호와 발문/구조가 어긋나면 `type_mismatch`, `mismatch_reason`을 포함한다.
- `GET /problem-generator/wiki/api/csat/exam.html`: `ids`, `exam_kind`, `title`로 BuildIt 표기의 A4 2단 인쇄 HTML을 렌더링한다. 페이지당 4문항을 목표로 긴 문항 `break-inside`를 방지하고, 본문 편집·문항 순서 이동·삭제·인쇄·편집 HTML 다운로드를 지원한다.
- `POST/GET /problem-generator/wiki/api/csat/wrong-answers`: 기존 `student_wrong_notes`와 분리된 고3 수능 오답을 학생·시험·문항번호·표준유형·오답·정답·메모로 저장/조회한다.

외부지문 API는 `/passages/memory`와 `/passages/analysis` 두 작업만 제공한다. analysis의 문장 데이터는 `slashed → directTranslation → translation → grammarGuide` 순서이며 영어 원문 전체를 별도 중복 필드로 반환하지 않는다.

## 17. BUILD IT CHART

### ✅ GET /chart

- 목적: BuildIt Chart 공개 화면. **지역 선택 → BuildIt이 발견한 우리 동네 영어쌤**이 1차 진입이고, BuildIt TOP100 은 그 아래 큐레이션 섹션이다. 서비스명은 계속 BuildIt Chart.
- 현재 사용처: Thymeleaf SSR shell + JavaScript fetch (`/js/chart_public.js`).
- 인증/권한: public.
- Response: `templates/public/chart.html`.
- 데이터: `/api/chart/regions`(지역 선택), `/api/chart/educators/search`(지역 교육자), `/api/chart/rankings`(지역·전국 순위), `/api/chart/criteria`(평가 기준), `/api/chart/publication/current`(TOP100). 교육자 카드/행은 `/chart/educators/{id}` 로 연결(modal 없음).

### ✅ GET /admin/chart

- 목적: BUILD IT CHART Google Discovery V2 관리자 화면.
- 현재 사용처: Thymeleaf SSR shell + JavaScript fetch.
- 인증/권한: `ROLE_ADMIN`.
- 기능: 검색 설정 수정/기본값 복원, 압구정·신사 V2 검색 실행, 후보 원문 확인, 승인/제외.

### ✅ GET /api/chart/zones

- 목적: 공개/관리 공통 검색권역 목록 조회.
- 인증/권한: public read.
- Response: `[{ id, name, searchAreas[], schoolTerms[], allowed }]`.

### ✅ GET /api/chart/educators

- 목적: 공개 BUILD IT CHART 기본 권역(압구정·신사) TOP 100 조회.
- 인증/권한: public read.
- Response: `ChartEducatorResponse[]` — rank, 이름, 원장/강사, 소속, 지역, 승인 시각, 원문 활동 링크.
- 보장: `chart_educators` 승인 row만 반환한다. Google 후보(`chart_candidates`)는 승인 전 공개되지 않는다.

### ✅ GET /api/chart/zones/{zoneId}/educators

- 목적: 특정 권역 공개 TOP 100 조회.
- 인증/권한: public read.
- 현재 범위: 데이터 생성은 압구정·신사만 허용. 다른 zone은 빈 목록 가능.

### ✅ GET /api/chart/educators/search  (PR-B)

- 목적: 전국에 흩어진 초·중·고 영어교육자 공개정보를 일반 사용자가 검색한다. **TOP100 publication(`/publication/current`)과 분리된 교육자 아카이브 검색**이다. 학원 directory가 아니라 교육자 개인의 정체성·교육철학 중심으로 반환한다.
- 인증/권한: public read (`GET /api/chart/**`).
- Query params (모두 선택): `province`(시·도 정확일치), `cityDistrict`(시·군·구 정확일치), `q`(이름·학원/활동기관·활동지역·교육 정체성 부분일치, LIKE 메타문자 이스케이프), `status`(`EVALUATABLE`|`RESEARCH_PENDING`, 생략 시 둘 다), `page`(0-base, 음수→0), `size`(기본 20, 최대 100).
- 공개 대상: `eligibility_status IN ('EVALUATABLE','RESEARCH_PENDING')` 이고 `excluded_from_chart` 아님. `RESEARCH_PENDING` 도 결과에 포함되나 `researchPending:true` 로 표시되고 **Score·순위는 어떤 필드로도 반환하지 않는다**.
- Response: `{ content: [{ id, name, role, academyName, province, cityDistrict, activityRegion, identitySummary, educationPhilosophy, eligibilityStatus, researchPending, profileImageUrl, lastResearchedAt }], totalElements, totalPages, page, size }`.
- 정렬: 최근 조사(`updated_at`) 내림차순, `candidate_id` tie-break. Score 정렬 아님.
- `status` 가 허용값이 아니면 `400`.

### ✅ GET /api/chart/educators/{id}  (PR-B)

- 목적: 공개 교육자 상세. `{id}` = `candidate_id`(숫자). DB에 **실제 확인된 사실만** 반환하며 없는 값은 `null`/빈 배열(생성·추측 금지).
- 인증/권한: public read. 공개 대상이 아니거나(비제외·공개 eligibility 아님) 존재하지 않으면 `404`.
- Response: `{ id, name, role, academyName, province, cityDistrict, activityRegion, identitySummary, educationPhilosophy, curriculum, distinctiveTeaching, recentActivity, strengths[], improvementSuggestions[], officialChannels{homepage,blog,youtube,social}|null, profileImageUrl, evidence[{contentType, summary, sourceUrl, activityDate, evidenceKind}], discoveryReason, lastResearchedAt, eligibilityStatus, researchPending, disclaimer }`.
- `evidence` 의 `sourceUrl` 은 조사 시 검증된 공개 http(s) 출처만(기존 정책). 광고·모집 문구를 전문성으로 표현하지 않는다.
- 비노출: 개인 전화번호·이메일·상세주소, `person_key`, `source_url_hash`, `eligibility_reasons_json`(내부 판정), `deep_search_result`·`exclusion_check`·`google_query`(내부 조사 메모), `legacy_metadata_json`, `excluded_reason`, `created_by`/`updated_by`, BuildIt Score·TOP100 순위.
- `researchPending:true` → `disclaimer` 가 "평가 근거 미확인, Score·TOP100 대상 아님, 확인된 사실만 표시" 를 명시한다.

### ✅ GET /api/chart/regions  (PR-C)

- 목적: 공개 검색이 가능한(= BuildIt 이 이미 발견해 기록한) 지역 목록. 지역 선택 UI 를 채운다. 새 지역 DB 체계가 아니라 `chart_candidates` 의 공개 대상 행에서 집계한 것.
- 인증/권한: public read.
- Response: `{ provinces: [{ province, educatorCount, cityDistricts: [{ cityDistrict, educatorCount, evaluatableCount, researchPendingCount }] }] }` (시·도·시군구 오름차순).

### ✅ GET /api/chart/rankings  (PR-C)

- 목적: BuildIt Ranking 목록. **publication 과 독립** — TOP100 publication 이 아니라 `chart_candidates`(공개 대상) × candidate 별 최신 유효 Score snapshot 에서 직접 계산. Score 재계산·publication 재생성 없음. pool = `(eligibility_status='EVALUATABLE' OR legacy_source IS NOT NULL)` AND 미제외 AND PR-A 의 grandfather 규칙(`PUBLISHABLE_PROFILE`) AND 최신 Score snapshot 존재. RESEARCH_PENDING / Score 없는 후보 자동 제외. publication 에 아직 없는 scored 교육자도 순위에 포함된다(전체 Ranking 이 100명을 넘을 수 있음).
- 인증/권한: public read.
- Query: `province` 없으면 **전국 순위 상위 `limit`**(기본·최대 100 = BuildIt TOP100 큐레이션). `province`(+선택 `cityDistrict`)가 있으면 **해당 지역 순위**(지역 순위 오름차순). `province` 만 있고 값이 비면 400.
- 순위 규칙: pool 을 `total_score DESC, candidate_id ASC`(= `autoPublishNationwide` 와 동일 규칙, 동점은 candidate_id 오름차순 — 우열의 의미 아님) 로 정렬한 위치. 전국 순위 = pool 안의 위치(1..N). 지역 순위 = 같은 (province, cityDistrict) 안에서의 위치. 지역별로 평가 기준·가중치를 바꾸지 않는다. `top100 = overallRank <= 100`(현재 데이터에서는 기존 publication RANKED 집합과 동일).
- Response: `{ scope: "NATIONWIDE"|"REGION", province, cityDistrict, criteriaVersion, total, educators: [{ id, name, role, academyName, province, cityDistrict, activityRegion, identitySummary, educationPhilosophy, profileImageUrl, buildItScore, overallRank, overallTotal, regionRank, regionTotal, top100 }], disclaimer }`.

### ✅ GET /api/chart/rankings/{id}  (PR-C)

- 목적: 교육자 1명의 BuildIt Ranking(상세 페이지용). `{id}` = `candidate_id`(숫자).
- 인증/권한: public read. Ranking pool 에 없는 교육자(RESEARCH_PENDING·미채점·excluded·미존재)는 **항상 200 `{ id, ranked:false, disclaimer }`** (순위·점수 필드는 모두 `null`).
- Response(ranked): `{ id, ranked:true, buildItScore, overallRank, overallTotal, regionRank, regionTotal, province, cityDistrict, top100, criteriaVersion, disclaimer }`.

### ✅ GET /api/chart/criteria  (PR-C)

- 목적: BuildIt AI 평가 기준 공개("AI는 무엇을 보고 평가하나요?"). 항목·가중치는 실제 `ChartSiteToolService.score()` 산식과 1:1(테스트로 검증). 사용자-facing 라벨/설명은 코드 의미를 왜곡하지 않는 한국어.
- 인증/권한: public read.
- Response: `{ criteriaVersion, maxScore:100, criteria: [{ key, label, weight, description }] (합계 100), notEvaluated: [광고·규모·유명세·프랜차이즈·광고성 표현·학생 성과 등], rankingDisclaimer, scoreDisclaimer }`.
- `rankingDisclaimer` 핵심: "BuildIt Ranking은 선생님의 실제 수업 능력 순위가 아닙니다."

### ✅ GET /chart/educators/{id}  (PR-C)

- 목적: 교육자 공개 상세 페이지 — 공유·뒤로가기·검색엔진용 안정 URL. Thymeleaf SSR 로 제목·메타·기본 식별 정보만 심고, 실제 데이터는 클라이언트가 `/api/chart/educators/{id}` + `/api/chart/rankings/{id}` 로 채운다.
- 인증/권한: public (SecurityConfig `/chart/educators/**`). 비공개/미존재 교육자는 `/chart` 로 redirect.

### ✅ GET /api/admin/chart/settings

- 목적: 관리자 검색 설정 조회.
- 인증/권한: `ROLE_ADMIN`.
- Response: `{ searchZone, includeActivities, excludedTargets, candidateLimit, deepSearchEnabled, extraInstruction }`.

### ✅ PUT /api/admin/chart/settings

- 목적: 관리자 검색 설정 수정. 코드 수정 없이 검색 지시를 조정한다.
- 인증/권한: `ROLE_ADMIN`.
- Request JSON: `searchZone`, `includeActivities`, `excludedTargets`, `candidateLimit`, `deepSearchEnabled`, `extraInstruction`.
- Response: 갱신된 settings.
- 검증: `candidateLimit`은 1~10으로 제한, `searchZone`은 지원 zone이어야 한다.

### ✅ POST /api/admin/chart/settings/reset

- 목적: 검색 설정을 압구정·신사 기본값으로 복원.
- 인증/권한: `ROLE_ADMIN`.


### ✅ POST /api/admin/chart/llm-key

- 목적: `/admin/chart`에서 Gemini 또는 ChatGPT(OpenAI) 테스트 키를 서버 메모리에 임시 적용.
- 인증/권한: `ROLE_ADMIN`.
- Request JSON: `{ provider: "gemini" | "openai", apiKey: "..." }`.
- 보안: DB/Git/브라우저 저장소에 저장하지 않고 서버 재시작 시 사라진다. 응답은 설정 여부/출처/provider/model만 반환한다.

### ✅ POST /api/admin/chart/llm-key/clear

- 목적: 서버 메모리 임시 LLM 키 초기화.
- 인증/권한: `ROLE_ADMIN`.

### ✅ GET /api/admin/chart/candidates?zoneId=apgujeong-sinsa

- 목적: 후보별 이름/역할/소속/지역/발견 콘텐츠/Deep Search/원문 링크/판정/활동 근거 조회.
- 인증/권한: `ROLE_ADMIN`.
- Response: `ChartCandidateResponse[]`.

### ✅ POST /api/admin/chart/discovery/run

- 목적: 현재 settings 기준으로 Google Educator Discovery V2 실제 검색 실행.
- 인증/권한: `ROLE_ADMIN`.
- 외부 호출: 서버에서만 `GEMINI_API_KEY`/`GEMINI_MODEL` 또는 `OPENAI_API_KEY`/`OPENAI_MODEL` 환경변수를 읽는다. 관리자가 `/admin/chart`에서 Gemini 또는 ChatGPT(OpenAI) 키를 입력하면 서버 메모리 임시 키로 해당 provider를 사용한다. 프론트로 키를 재전달하지 않는다.
- Timeout: LLM 호출마다 120초.
- 현재 범위: `apgujeong-sinsa`만 허용. 검색 품질 확인 전 강남구 전체/다른 권역 실행은 400으로 차단.
- Response: 호출 수, 원천 후보 수, 중복 병합 수, VERIFIED/REVIEW_REQUIRED/제외/저장 수, webSearchQueries, 저장 후보/제외 후보 요약.

### ✅ POST /api/admin/chart/candidates/{candidateId}/approve

- 목적: 후보를 교육자로 승인하고 `chart_educators`에 upsert.
- 인증/권한: `ROLE_ADMIN`.
- Response: 갱신 후보.
- 보장: 이 액션이 공개 Chart 반영의 유일한 경로다.

### ✅ POST /api/admin/chart/candidates/{candidateId}/reject

- 목적: 후보 제외.
- 인증/권한: `ROLE_ADMIN`.
- Response: 갱신 후보.

### ✅ POST /api/admin/chart/candidates/{candidateId}/enrichment  (PR-D)

- 목적: **이미 저장된 교육자(`chart_candidates`)의 Educator Intelligence 보완**. 신규 발굴 저장(`saveDraft`, INSERT)과 분리된 **기존 `candidate_id` 전용 UPDATE**. 서울 legacy 41명처럼 요약 필드가 비어 있는 교육자를 이후 재조사해 근거와 함께 채워 넣는 경로다.
- 인증/권한: `ROLE_ADMIN`. WebMCP/AI tool 로 노출하지 않는다(관리자 REST 전용).
- Request body: `{ educationPhilosophySummary?, curriculumSummary?, distinctiveTeachingSummary?, recentActivitySummary?, strengths?: string[], improvementSuggestions?: string[], overwrite?: boolean, evidence?: [{ contentType, contentSummary, sourceUrl, activityDate?, evidenceKind?, educationallyInformative? }] }`.
- 병합 규칙:
  - 요약 4필드: 비어 있으면 채우고, 이미 값이 있으면 `overwrite:true` 일 때만 교체한다. **null/blank 로는 절대 기존 값을 지우지 않는다.**
  - `strengths` / `improvementSuggestions`: 기존 항목을 보존한 채 합집합으로 누적(삭제 없음).
  - `evidence`: `chart_candidate_activities` 에 원 출처 URL 로만 추가(누적, `(candidate_id, source_url)` 중복은 무시). **네이버 AI·검색 결과 URL, Gemini grounding redirect(`vertexaisearch.cloud.google.com`), placeholder(`buildit.example`) 는 400 으로 거부.** 기존 Evidence 는 삭제하지 않는다.
- 변경 안 함(요청 record 에 해당 필드가 없음): Score/Score snapshot, Ranking, `eligibility_status`, publication, `excluded_from_chart`, `legacy_source`, identity(`name`·`academy_name`·`activity_*`·`person_key`·`zone_id`). `saveDraft` 의 교육철학·커리큘럼 2~3문장 평가 게이트는 적용하지 않는다(확인된 필드만 부분 보완).
- 오류: 빈 요청(요약·리스트·근거 모두 없음) → 400. 존재하지 않는 `candidateId` → 404. 원 출처 아닌 Evidence URL → 400.
- Response: `{ candidateId, changedFields: string[], evidenceAdded, evidenceSkippedDuplicate, eligibilityStatus, updatedAt }`.

### ✅ POST /api/admin/chart/tools/candidates/{candidateId}/reevaluate (RESEARCH_PENDING 재평가)

- 목적: RESEARCH_PENDING 후보를 현재 저장 데이터로 재평가한다. 최초 판정과 동일한 `assess` 기준을 재사용하며, PASS일 때만 EVALUATABLE로 전환하고 FAIL이면 유지한다. enrichment만으로는 승격되지 않는다.
- 인증/권한: `ROLE_ADMIN` 전용 (Research Agent allowlist 밖).
- Query: `dryRun` (기본 true — 조회만, 쓰기 없음).
- 변경 (승격 시, dryRun=false): `eligibility_status`·`eligibility_reasons_json`·`updated_at` 세 컬럼만. profile/evidence 불변.
- Response: `{ candidateId, dryRun, assessmentStatus, promote, applied, before, after, reasons, passReasons, holdReasons, rejectReasons }`.

### ✅ GET /api/admin/chart/tools/scores/stale (재채점 대상 조회, 읽기 전용)

- 목적: 최신 profile/evidence 변경이 최신 Score snapshot보다 새로운 후보(= review → snapshot → publication 후속 처리 대상)를 식별한다. 스키마 변경 없이 `updated_at`/`researched_at` vs `calculated_at` 비교다. 아무 것도 변경하지 않는다.
- 인증/권한: `ROLE_ADMIN` 전용 (Research Agent allowlist 밖).
- Response: `[{ candidateId, name, academyName, eligibilityStatus, lastDataChange, lastSnapshotAt }]` (lastSnapshotAt null = snapshot 없음).

### 🧪 Chart Site tool 1차 계약 (`/api/admin/chart/tools/**`)

모든 endpoint는 기본 `ROLE_ADMIN` 전용이다. 단, 조사 파이프라인 최소 범위는 Research Agent도
`CHART_AGENT_TOKEN` Bearer 토큰으로 호출할 수 있다(신규 인증 연결, 기존 JWT 쿠키·WebMCP 경로 유지).
ChatGPT가 공개 웹 조사를 담당하며 이 API가 다시 Gemini/OpenAI 검색을 호출하지 않는다.

`/admin/chart`는 지원 브라우저에서 `document.modelContext.registerTool()`로 아래 REST 계약을 WebMCP Site tools로 등록한다. Site tools는 현재 페이지의 ADMIN 로그인 세션과 `fetchAuth` 인증을 그대로 사용하며 별도 API key, MCP 서버 또는 우회 권한을 만들지 않는다. 페이지를 닫거나 로그아웃하면 도구도 사용할 수 없다.

| Site tool | 권한 | REST 연결 |
|---|---|---|
| `get_chart_context` | read | `GET /context` |
| `get_next_regions` | read | `GET /regions/next` |
| `claim_region` | Write | `POST /regions/{regionId}/claim` |
| `complete_region` | Write | `POST /regions/{regionId}/complete` (서버 자동 발행 트리거) |
| `search_existing_educators` | read | `POST /educators/search-existing` |
| `save_research_drafts` | Draft Write | 각 초안을 `POST /research-drafts`로 검증·저장 |
| `preview_buildit_scores` | read | 각 후보를 `GET /scores/preview`로 결정론적 계산 |
| `submit_chart_review_batch` | Audit Write | `POST /review-batches` (audit record) |
| `inspect_chart_review_batch` | read | `GET /review-batches/{reviewBatchId}` (사고 조사) |
| `revert_chart_review_batch` | Recovery Write | `POST /review-batches/{reviewBatchId}/revert` (잘못 발행 batch 되돌리기) |

publication Site tool은 등록하지 않는다. publication은 AI/WebMCP 직접 명령으로 만들 수 없고(`POST /publications`는 항상 `409`), 정상 조사 파이프라인 완료(`complete_region`) 시 서버 내부 workflow가 전국 누적 snapshot을 발행한다.

#### Research Agent 인증 (`CHART_AGENT_TOKEN`)

- 브라우저가 없는 Research Agent(Muse/OpenCode)는 관리자 JWT 쿠키를 가질 수 없으므로, 서버 환경변수
  `CHART_AGENT_TOKEN` 과 일치하는 `Authorization: Bearer <token>` 헤더로 조사 파이프라인만 호출한다.
- 허용 범위(그 외는 `ROLE_ADMIN` 전용으로 401/403): `GET /context`, `GET /regions/next`,
  `POST /regions/{id}/claim`, `POST /educators/search-existing`, `POST /research-drafts`,
  `GET /scores/preview`, `POST /review-batches`, `GET /review-batches`,
  `GET /review-batches/{id}`, `POST /regions/{id}/complete`.
- 제외(allowlist 밖 — 토큰이 무시되어 익명과 동일하게 401): `decision`/`finalize`/`revert`/`rebuild`/
  `publications`/`web-draft-requests` 및 `/api/admin/chart` 일반 관리 API.
- 토큰 미설정 시 에이전트 경로는 완전히 비활성화된다(fail-closed). 토큰은 코드·저장소에 넣지 않고
  운영 환경변수(EC2 `/etc/f2r/env` 등)로만 주입한다. 감사 추적용 principal은 `chart-agent`.
- 기존 Service·validation·scoring·duplicate check를 그대로 통과하므로 별도 import API를 만들지 않는다.

- `GET /context`: 조사 파이프라인, 저장 최소 게이트 / 평가 게이트, 제외 정책(학원 규모·프랜차이즈·광고량·유명세는 제외 사유 아님), Score 가중치, 비평가 신호, 개인정보·공개 고지를 조회한다. 범위: 대한민국 초·중·고 영어교육. read.
- `GET /regions/next?limit=1`: 신규 조사 또는 재조사 예정(`DUE`)/오류 지역만 조회한다. `RESEARCHED`는 제외. `chart_regions`는 V952로 대한민국 전국 시·군·구가 seed되어 있고 지역 추가는 migration seed로만 한다. read.
- `POST /regions/{regionId}/claim`: `UNRESEARCHED`/`DUE`/`ERROR` 지역을 `IN_PROGRESS`로 점유한다. Write.
- `POST /regions/{regionId}/complete`: body `{selectedCandidateIds, selectedCount, rejectedCount, note}`. **`selectedCandidateIds` 에 넣은 후보만** 이 지역 최종 선정자로 인정한다 — `save_research_drafts` 저장은 후보 풀 등록일 뿐 선정이 아니며, `zone_id` 로 draft 를 재유도하지 않는다. 각 후보는 이 지역(`zone_id`) 소속·`EVALUATABLE`(또는 Legacy grandfather)·미제외여야 하며 아니면 `422`(`RESEARCH_PENDING` 후보는 선정 불가). 빈 목록이면 0명으로 조사 완료(`RESEARCHED_ZERO` audit batch 만 남기고 publication 무변경). 비어있지 않으면 audit batch + 현행 Score snapshot 생성 후 전국 누적 publication(직전 snapshot ∪ 이번 선정자)을 재생성하고 지역을 `RESEARCHED`(+`re-research-days`일 뒤 재조사)로. 단일 트랜잭션, 실패 시 전체 롤백. `selectedCount` 는 교차 확인용(불일치 시 응답에 표기). Write.
- `POST /educators/search-existing`: 이름·학원 기반으로 기존 후보/교육자를 조회한다. read.
- `POST /research-drafts`: 시/도·시군구, 교육 정체성, 교육철학·커리큘럼 요약(선택 — 부족하면 `RESEARCH_PENDING` 저장), 고유 수업 방식, 최근 활동 요약, 강점/개선 제안, 프로필 이미지 URL, 공개 공식 채널, 최소 게이트 확인값, 실제 evidence URL·활동일·종류를 저장한다. Draft Write. **최소 게이트**(교육자 개인 식별 / `exclusionFree` = 현재 초·중·고 현장 영어교육 범위 / 공개 근거 URL) 실패만 `422`(행 생성 안 함). "공개 근거 URL" 은 evidence 배열 중 **실제 유효한 공개 http(s) URL** 이 하나라도 있으면 통과하며, 그 evidence 를 대표 evidence 로 사용한다(`evidence[0]` 고정이 아님). 유효 URL 이 없는 evidence 행은 저장 시 건너뛴다(보정·추측 없음). **평가 게이트**(현재 오프라인 활동·최근 연도 근거·교육철학·커리큘럼·비광고 교육 근거) 실패는 `eligibility_status='RESEARCH_PENDING'` 으로 저장되고 검색에 노출되나 점수·TOP100 대상이 아니다. 응답: `candidateId`, `eligibilityStatus`(`EVALUATABLE`|`RESEARCH_PENDING`), `evaluationHold`, `holdReasons`, `skippedEvidence`(건너뛴 evidence 행 수), `published:false`. 중복은 `409`. 학원 규모·프랜차이즈·광고량·유명세는 거부·감점 사유가 아니다.
- `GET /scores/preview?candidateId=`: 저장된 근거로 결정론적 Score와 potential signals를 계산한다. `EVALUATABLE`(또는 Legacy) 후보만 — `RESEARCH_PENDING` 은 `422`. DB를 변경하지 않는 preview.
- `POST /review-batches`: 조사 audit record(`AUDIT_RECORDED`) + 후보별 Score snapshot을 남긴다. 관리자 사전 승인 gate가 아니며 공개 데이터를 변경하지 않는다.
- `GET /review-batches`: 최근 조사 audit batch를 조회한다(최대 100건). read.
- `POST /review-batches/{reviewBatchId}/decision`: 관리자가 audit batch를 `APPROVED`/`REJECTED`로 표기한다(사후 품질관리). 공개는 변경하지 않는다.
- `POST /review-batches/{reviewBatchId}/finalize`: 이미 Draft/Score/Batch가 있는 조사(예: 분당 Review Batch 1)를 새 자동발행 코드에서 publication 단계부터 resume한다. 새 Draft/Score를 만들지 않고, 현행 Hard Gate(교육철학·커리큘럼 요약 보유, Legacy 선정자는 grandfather) 통과 후보만 전국 snapshot에 포함한다. 멱등(이미 발행됐으면 `ALREADY_FINALIZED`). 서버/관리자 트리거용(WebMCP 도구 아님).
- `POST /educators/{candidateId}/web-draft-requests`: 교육자 동의 시각을 필수로 받아 Chart 기록의 BuildIt Web draft 요청 payload를 만든다. 가입 여부는 Score에 반영하지 않는다.
- `POST /publications`: 항상 `409`. publication은 AI 직접 명령이 아니라 조사 파이프라인 완료의 서버 결과다.
- `POST /publications/rebuild`: 전국 누적 publication (재)생성. `PUBLISHED` 0건이면 PUBLISHABLE 한 기존 선정자(Legacy import·분당 batch) 전체로 첫 snapshot; 이미 있으면 직전 snapshot 교육자(제외자 제거) 기준으로만 재생성한다. 서버/관리자 트리거(AI/WebMCP 아님), `ROLE_ADMIN`. 앱 시작 시 `ChartInitialPublicationRunner` 가 `PUBLISHED` 0건이면 1회 자동 호출.
- `GET /review-batches/{reviewBatchId}`: 사고 조사용. batch 에 연결된 candidate/score snapshot/publication entry 를 조회한다(읽기 전용). 응답: batch id·status, `scoreSnapshots[]`(candidateId·name·zoneId·activityRegion·legacySource·totalScore), `publicationEntries[]`. `ROLE_ADMIN`. WebMCP: `inspect_chart_review_batch`.
- `POST /review-batches/{reviewBatchId}/revert`: 잘못 발행된 batch 를 안전하게 되돌린다. 해당 batch 의 `chart_publication_entries`·`chart_score_snapshots` 만 제거하고 batch 를 `REVERTED` 로 표시한 뒤 서버가 직전 정상 명단으로 전국 publication 을 재생성한다(별도 rebuild 호출 불필요). entry 가 제거된 candidate 라도 **다른 정상 review batch 의 snapshot 이 남아 공개 자격을 유지하면 계속 게시**되고, 이 batch 로만 유입된 candidate 만 빠진다. `chart_candidates`(Living Archive)·activity·Legacy 데이터·Score 산식·`chart_regions` 상태(`RESEARCHED` 유지)는 변경하지 않는다. 이미 `REVERTED` 면 아무 것도 바꾸지 않는다(idempotent, `alreadyReverted:true`). 응답: `removedPublicationEntries`, `removedScoreSnapshots`, `affectedCandidateIds`, `candidatesKeptElsewhere`, `finalPublicationId`, `finalPublishedEducatorCount`. `ROLE_ADMIN`. WebMCP: `revert_chart_review_batch`.

### ✅ GET /api/chart/publication/current

- 목적: `/chart`와 메인 TOP5가 같은 최신 `PUBLISHED` 전국 누적 snapshot을 읽는다(source of truth). 홈은 `rankedTop100[0:5]`, `/chart`는 전체.
- 응답: `publicationId`, `updatedAt`(publication `published_at`, 하드코딩 금지), `updatedLabel`("최근 업데이트 YYYY.MM.dd"), `weeklyUpdateDate`(하위호환), `rankedTop100`/`entries`(최대 100, `chartRank`·`previousRank`·Score·교육철학·커리큘럼·강점·개선제안·활동·검증근거), `discovered`(순위 밖 Hard Gate 통과 교육자 = BUILD IT DISCOVERED), `promisingEducators`, `disclaimer`. 개인정보 필드 없음.
- 호환: 아직 발행본이 없으면 기존 승인 교육자 목록을 legacy 응답으로 제공한다.

`research-drafts`는 전화번호, 이메일, 개인주소 입력 필드를 제공하지 않는다. 공식 URL은 `http(s)`만 허용한다. 현재 연도 판정은 서버 실행 연도를 사용하며 2026을 하드코딩하지 않는다.

### Legacy Chart V3 재조사 경계

`scripts/export-legacy-chart-v3.py <app.db>`는 Legacy SQLite를 read-only URI로 열어 `125 candidates / 43 verified educators` 계약을 검증하고, VERIFIED 43명을 `PENDING_CURRENT_RESEARCH` JSON 큐로 내보낸다. 출력은 현행 DB import나 승인을 수행하지 않는다.

- 전화번호·이메일·상세주소는 출력 스키마에서 제외한다.
- `legacy_score`와 breakdown은 역사적 기록으로만 표시하며 현행 Score로 사용할 수 없다.
- 모든 항목은 `auto_approved=false`, `published=false`다.
- 실제 현행 후보 저장은 WebMCP 조사 → Hard Gate → 관리자 Review 흐름을 다시 통과해야 한다.


### Wiki AI 오류/timeout 계약

- OpenRouter 단일 호출은 `AI_PROVIDER_TIMEOUT_SECONDS`(기본 90초, 10~120초 범위)로 제한한다. 기본 체인은 Gemini Flash → OpenAI Luna(OpenRouter) 순이며, 명시적 `gemini`·`openrouter:<model>` 선택은 fallback하지 않는다.
- AI 실패 응답은 `detail: { message, provider, status }` JSON으로 정규화한다. 429/502/504의 게이트웨이 HTML이나 외부 provider 원문을 브라우저에 전달하지 않는다.
- 문제 생성 성공 응답과 Assistant 응답은 실제 `provider`, `model`을 포함한다.

# 내신 Wiki V1 자료 API

- `POST /problem-generator/wiki/api/exam-materials` (`multipart/form-data`): `core_type`, 시험 Context,
  선택 학생(`student_wrong_note`일 때), `original`, `json_file` 또는 `json_text`를 받아 원본+JSON 한 세트로 저장한다.
- `GET /problem-generator/wiki/api/exam-materials`: `school`, `grade`, `year`, `semester`, `exam`이 모두 같은 세트만 조회한다.
- `GET /problem-generator/wiki/api/exam-materials/{id}/original`: 원본을 inline으로 연다.
- `DELETE /problem-generator/wiki/api/final-deliverables/{id}` (2026-11-24): FINAL·직보 완성본 1건 삭제 → 204, 없으면 404. 행을 지운다(되돌릴 수 없음, 기출·학교 프린트 삭제와 같은 정책). 권한은 다른 Wiki 삭제와 같이 로그인 + 현재 workspace. 내신 Wiki FINAL 작업 화면의 완성본 목록에 「삭제」 단추(확인창)가 있다. MCP 도구는 없다.
- `GET /problem-generator/wiki/api/material-contexts` (2026-11-23): 이 작업공간에 자료가 있는 시험 Context 목록 `[{school, grade, year, semester, exam, past_exam, exam_analysis, school_print, ai_work_log, final, weekly, updated_at}]`(학교·학년 순, 연도 최신 순). `exam_material_sets`(core_type=school_print)·`final_deliverables`·보이는 `weekly_exam_sets`를 합친다. 학습지 자료실 「내신위키 자료」 탭과 제작 공장 자료 고르기가 쓴다.
- `GET /problem-generator/wiki/api/exam-materials/{id}/json`: canonical JSON을 연다.
- `POST /problem-generator/wiki/api/students/wrong-restore` (JSON): 오답 사진 AI 복원. 브라우저 OCR(tesseract.js/pdfjs-dist)로 1차 추출한 `pages[{filename, ocrText}]`와 선택 학생 정보를 받아 school-print reconstruct와 동일한 멀티모달 패턴(ai_router, 이미지 있으면 image_data_url 포함)로 **원래 시험 문제 구조**를 복원한 편집 가능 `html`과 `canonicalJson`을 반환한다. 응답은 `reviewMarkCount`/`reviewMarkText`(판독 불확실 표시 개수·안내)와 실제 `provider`/`model`을 포함한다. AI는 새 문제를 만들지 않으며 지문·발문·보기·선택지·밑줄·빈칸을 그대로 복원하고, 불확실 부분은 `<mark class="review-required">검토 필요</mark>`로 남긴다. 이 엔드포인트는 저장하지 않는다(순수 변환). 누적 저장은 승인 후 기존 계약(`POST /exam-materials` `core_type=student_wrong_note` 원본+JSON, `POST /students/{student_id}/wrong-notes` 누적)으로만 수행한다.
- `GET /problem-generator/wiki/api/students/{student_id}/wrong-materials`: 학생별 보관 원본 조회(읽기 전용, 신규 DDL 없음). 오답 사진 AI 복원 승인 저장분이 `exam_material_sets`(`core_type=student_wrong_note`, 사진별 1행)로 보관된 것을 `{id, title, original_name, original_type, created_at}` 목록으로 반환한다. blob 응답은 없고, 원본 열기는 기존 `GET /exam-materials/{id}/original` 계약을 그대로 쓰는다.
- 수업 인사이트 생성/조회는 기존 `educator-insights` API에 `year`, `semester`, `exam`,
  `source=director|school_teacher`를 선택적으로 추가한다. 과거 row의 빈 Context도 안전하게 유지한다.

## 수능 HTML Batch Import

### ✅ POST /api/csat/html-imports/preview

- 목적: 최대 50개의 수능 HTML 파일을 한 번에 받아 파일별 문항을 분리하고 발문 기반 번호 유형 후보를 검수용으로 반환한다.
- 현재 사용처: React Wiki `고3 수능 영어 자료 제작`.
- 인증/권한: Spring Wiki 프록시와 기존 인증 정책을 그대로 따른다. URL query의 `role` 값은 권한 근거로 사용하지 않는다.
- Request: `multipart/form-data`
  - `files`: `.html` 또는 `.htm`, 파일당 10MB 이하, 전체 30MB 이하, 최대 50개, UTF-8.
  - `exam_kind`: `half` 또는 `full`.
  - `title`, `year`, `round`: 선택 메타데이터.
- Response `201`: `file_count`, `question_count`, `review_count`, `files[]`. 각 파일에는 기존 import preview 계약과 `source_question_no`, `candidate_numbers`, `classification_status`, `classification_reason`, `question_html`, `explanation_html`이 포함될 수 있다.
- 저장 정책: preview 단계에서는 SQLite를 변경하지 않는다. 검수 후 기존 `POST /api/csat/imports/commit`으로 파일별 저장하며 HTML fragment는 문항 `raw_json`에 보존한다.
- 실패: 지원하지 않는 확장자/비 UTF-8/제한 초과/문항 미인식은 `400`; 전체 파일이 실패하면 preview를 생성하지 않는다.

## 수능 Assessment와 Usage History

### ✅ POST /api/csat/assessments

- 목적: 기존 `csat_questions` 문항으로 HALF/FULL/WRONG/DAILY 공통 Assessment를 저장한다.
- Request JSON: `assessment_type`, `title`, `template_id`, `question_ids`, `question_no`, `type_id`, `count`, `days`, `exclude_used`.
- DAILY: 목표 문항 수는 `days × 4`이며 저장 item에 1부터 시작하는 `day_no`를 기록한다.
- 사용 이력: Assessment와 item 저장이 성공한 같은 transaction에서만 `csat_question_usage`를 기록한다. 검색·preview·HTML render는 사용 이력을 만들지 않는다.
- `exclude_used=true`: 이미 저장된 Assessment에 포함된 Question ID를 후보에서 제외한다.
- Response `201`: Assessment 메타데이터와 순서가 보존된 `items`, `question_ids`.
- 실패: 후보 부족 또는 사용 이력 제외 후 부족하면 `409`; 부분 Assessment/usage는 저장하지 않는다.

### ✅ GET /api/csat/assessments · GET /api/csat/assessments/{id}

- 목적: Wiki와 WebMCP가 동일한 저장 Assessment를 다시 조회한다.
- 상세 응답의 `items`가 문제·해설 양쪽 renderer의 유일한 Question ID 순서 정본이다.

### ✅ GET /api/csat/question-usage

- Query: `question_id`, `assessment_type` 선택.
- 목적: Question ID별 실제 저장 Assessment 사용 이력을 조회한다.

### ✅ GET /api/csat/assessments/{id}/problem.html · /explanation.html

- 목적: 저장된 동일 Assessment item 순서로 편집 가능한 문제/해설 HTML을 렌더한다.
- DAILY는 두 문서에 동일한 `data-question-id`와 `data-day-no` 순서를 출력한다.
- 호출 자체는 사용 이력을 추가하지 않는다.

### ✅ PATCH /api/csat/assessments/{id}/items/{position}

- 목적: 저장된 Assessment의 한 위치를 다른 기존 Question ID로 교체한다.
- DAILY 문제/해설은 별도 배열이 아니라 갱신된 같은 item을 렌더하므로 함께 교체된다. `day_no`와 position은 유지한다.
- 같은 Assessment 안의 Question 중복은 `409`, 없는 Assessment/item/Question은 `404`.
- 실제 저장 변경이므로 기존 usage를 새 Question ID의 usage로 같은 transaction에서 교체한다.

### ✅ PATCH /api/csat/wrong-answers/{id}/question

- 목적: 기존 `csat_wrong_answers` record를 삭제·대체하지 않고 정확한 `csat_questions.id`에 연결한다.
- 오답 번호와 Question의 수능 번호가 다르면 `400`으로 거부한다.

### ✅ POST /api/csat/wrong-assessments

- Request JSON: `title`, `wrong_answer_ids`, `exclude_used`.
- 목적: 선택한 오답의 연결된 Question ID 순서로 공통 WRONG Assessment를 저장한다.
- 연결되지 않은 오답이나 중복 Question은 `409`; 저장 성공 전에는 usage를 기록하지 않는다.

### DAILY 전용 Renderer

- 저장된 `assessment_type=daily`의 problem/explanation URL은 공식 DAILY Reference를 반영한 전용 Template을 사용한다.
- Problem: 금색 Day 배너, 흰 A4 문제 페이지, Day당 4문항.
- Explanation: 크림색 A4, 금색 강조, 2단 해설.
- 두 HTML은 같은 `csat_assessment_items`에서 동일 `data-question-id`와 `data-day-no` 순서를 출력한다.

## 수능영어 Wiki V1: 평가원 기출과 출제 DNA

내신Wiki의 학교 `digital_twin` DNA와 저장소를 분리한 평가원 중심 API다. SOURCE(원본 문제·정답)와 ANALYSIS(DNA)를 구분하고, 모든 DNA는 CLAIM+EVIDENCE 구조이며 evidence의 `question_no` 클릭으로 실제 문항으로 이동한다. 쓰기는 서명 identity의 ADMIN 역할만 허용한다(`?role=ADMIN` 표시값이 아니라 JWT/identity 역할; 로컬은 unsigned fallback).

### ✅ GET /api/csat/dna/taxonomy

- 목적: DNA 분류 체계(16개 차원 `dimensions`, 10개 함정 `traps`, `provenance`: ACTUAL_EXAM/OFFICIAL_SOURCE/EXPERT_ANALYSIS/WIKI_SYNTHESIS, `statuses`: AI_PROPOSED/TEACHER_CONFIRMED/TEACHER_EDITED/REJECTED, 비교 `verdicts`: REPEATED/STRENGTHENED/REDUCED/NEW/CHANGED, `agreement_kinds`: AGREEMENT/DIFFERENT_EMPHASIS/EXPERT_ONLY/UNKNOWN, `claim_types`, `exam_types`, `resource_types`)를 반환한다.

### ✅ POST /api/csat/exams · GET /api/csat/exams · GET /api/csat/exams/{id}

- Request: `exam_year`(학년도, 2000~2100), `exam_type`(CSAT/JUNE_MOCK/SEPTEMBER_MOCK), `subject`(기본 ENGLISH), `exam_date`, `label`.
- `(exam_year, exam_type, subject)` UNIQUE — 중복이면 `409`. 응답에 `question_count`/`resource_count`/`dna_count`/`claim_count`(REJECTED 제외)와 `expert_count`(해당 회차에 연결된 `provenance=EXPERT_ANALYSIS` DNA+CLAIM 건수)를 포함한다.
- 상세(`GET /{id}`)는 `resources[]`(id, resource_type, original_name, original_type)를 함께 반환한다.

### ✅ POST /api/csat/exams/{id}/resources · GET /api/csat/exam-resources/{id}/original · DELETE /api/csat/exam-resources/{id}

- `multipart/form-data`: `resource_type`(QUESTION_PAPER/ANSWER/ANALYSIS/TEACHER_NOTE) + `file`. 원본 바이트를 `csat_exam_resources.original_blob`에 그대로 보관한다(30MB 초과 `413`, 빈 파일/알 수 없는 종류 `400`).
- `/original`은 저장된 원본을 원래 MIME으로 inline 반환 → 업로드-다운로드 바이트 동일성 검증에 사용한다.
- DELETE는 ADMIN만. DNA와 다르게 원본 자료는 대체 삭제 경로로 관리한다.

### ✅ POST /api/csat/exams/{id}/questions · GET /api/csat/exams/{id}/questions

- Request: `{ questions: [{question_no, csat_type_id?, csat_type_name?, passage, prompt, choices[], answer, solution, footnote, group_label, source_reference}], source_filename }`. `csat_type_id`가 비면 번호로 표준 유형을 자동 분류한다.
- 평가 단위로 `csat_question_sources`(parser `csat-exam-v1`) 1건 + `csat_questions` 행을 `exam_id`로 연결해 저장한다. 문항번호 중복 `400`, 이미 문항이 있는 평가에 재등록하면 `409`(부분 저장이 아니라 전체 거부).
- Query `from_no`/`to_no`로 번호 범위 조회; 각 문항에 REJECTED를 제외한 `dna[]`(evidence 포함)를 붙여 반환한다.

### ✅ POST /api/csat/questions/{id}/dna · GET /api/csat/questions/{id}/dna · PUT /api/csat/dna/{dna_id} · DELETE /api/csat/dna/{dna_id}

- Create 검증: `entry_type`은 DNA/TRAP; DNA tag는 16개 차원, TRAP tag는 10개 함정 집합 소속; TRAP은 `choice_no`(1~7) 필수; `provenance=ACTUAL_EXAM`이면 evidence 필수.
- `provenance=EXPERT_ANALYSIS` 게이트(LEVEL 2): `expert` + `expert_source_id`(실존하는 `csat_expert_sources.id`) + 유효한 `timestamp_start`/`timestamp_end`(초, `end > start ≥ 0`) + `agreement_kind`(AGREEMENT/DIFFERENT_EMPHASIS/EXPERT_ONLY/UNKNOWN) + evidence가 **모두** 필수. 하나라도 빠지면 `400`(evidence 없는 강사 인용 등록 불가). `agreement_kind`는 EXPERT_ANALYSIS에서만 쓰므로 다른 provenance에서 보내면 `400`.
- evidence 항목은 `{question_no: int(1~99), exam_id 또는 exam_year+exam_type}` 형태여야 한다.
- `(question_id, entry_type, tag, choice_no, provenance)` dup은 `409`. provenance가 키에 포함되므로 같은 태그·선지에 평가원 근거와 강사 분석을 별개 행으로 보존한다(덮어쓰기 금지). Create 시 상태는 항상 `AI_PROPOSED`, `updated_by`에 identity login_id를 기록한다.
- PUT(ADMIN 교정 플로우): tag/note/evidence/importance(1~3)/provenance/expert/agreement/agreement_kind/expert_source_id/timestamp_*/status 수정 가능 — `AI_PROPOSED → TEACHER_CONFIRMED/TEACHER_EDITED`, 오기는 `REJECTED`(조회·집계에서 제외). 수정 후 병합 행이 EXPERT_ANALYSIS 게이트를 위반하면 `400`.
- GET 목록·집계· Create/PUT 응답은 REJECTED를 제외하고 반환하며, `expert_source_id`가 있는 행에는 출처 메타데이터(`expert_video_url`/`expert_video_title`/`expert_published_at`)를 붙인다.

### ✅ ⑥ 유형별 문제은행 — /api/csat/bank/*

- 원장 작업 공간(Wiki workspace DB, ADMIN·`modu` = legacy)에만 저장되는 사설·EBS 문항 칸. 평가원 기출(`csat_exams`/`csat_questions`)과 섞지 않는다. 다른 강사 작업 공간에서는 빈 목록이다.
- `GET /api/csat/bank/summary`: `total`, `hard`, `types[]`(`type_name`·`total`·`hard`·`scripts`·`audios`·`variants`).
- `GET /api/csat/bank/items?type_name&hard&level&q&limit(≤200)&offset`: 문항 목록. `q`는 출처·같은 문항 출처·발문·지문·대본에서 찾는다. 응답 항목에 `level`(예: `고2 수준`), `other_sources[]`, `has_audio`, `variant`(변형·정답해설 JSON, 없으면 `null`)가 있다.
- `POST /api/csat/bank/items` (ADMIN·modu): `{items:[…]}` 최대 500개. `bank_key`가 같으면 내용을 바꾸고 듣기 mp3는 유지한다. 한 요청 안 `bank_key` 중복은 `400`. 응답 `{created, updated}`.
- `POST /api/csat/bank/variants` (ADMIN·modu): `{items:[{bank_key, variant}]}` 최대 500개. 풀이전략에 맞춘 변형 문항·정답해설(문장별 번역·선택지별 이유)을 문항에 덮어쓴다. 원문 문항은 그대로이고, 원문을 다시 올려도 변형은 남는다. 응답 `{saved, missing[]}`(없는 key).
- `DELETE /api/csat/bank/items/{id}` (ADMIN): `204`, 없으면 `404`.
- `PUT /api/csat/bank/items/{id}/audio` (ADMIN, multipart `file`): mp3만(머리말 확인), 20MB 이하. `GET …/audio`는 `audio/mpeg`로 재생한다.
- `PUT /api/csat/bank/audio?bank_key=…` (ADMIN, multipart `file`): 문항 번호 대신 `bank_key`로 mp3를 넣는다. 없는 key는 `404`. ⑥ 화면 「파일로 넣기」가 문항 `.json`(500개씩 `POST /items`)과 듣기 `.zip`(mp3 파일 이름 = `bank_key`)을 이 순서로 넣을 때 쓴다.
- 쓰기 권한: ADMIN과 원장 작업 공간을 함께 쓰는 운영 계정(modu). 다른 강사 계정은 `403`.
- AI 작업 세션 경로(F2R): `POST /api/studio-agent/csat-bank/items`, `PUT /api/studio-agent/csat-bank/audio?bank_key=` — `Authorization: Bearer {STUDIO_AGENT_TOKEN}`, 운영 계정(modu) 신원으로 위 두 Wiki 경로에만 전달한다. 열쇠 없음·불일치는 `404`/`401`, mp3 묶음이 아니면 `400`. 지우기·다른 Wiki 경로는 열지 않는다.

### ✅ GET /api/csat/exams/{id}/dna

- 시험별 DNA 집계: `exam`, `tags[]`(entry_type+tag → 근거 question_nos·note·provenance), `traps[]`(함정 우선 정렬), `per_question[]`(문항번호별 entries), `claims[]`(시험 수준 CLAIM). REJECTED 제외. `tags[].notes[]`와 `claims[]`는 강사 분석이면 `agreement_kind`/`timestamp_start`/`video_url`을 함께 담는다(UI는 `[이름 분석 · 합의분류 · mm:ss]` + `&t=초` 영상 구간 링크로 표시).

### ✅ POST /api/csat/expert-sources · GET /api/csat/expert-sources

- LEVEL-2 강사 분석의 **출처**를 등록한다. 자막 전문·영상 파일은 저장하지 않고 URL과 메타데이터(발표일·제목·검증 메모)와 구간(초)만 보존한다.
- Request: `expert`(예: 이명학), `target_exam_id`(실존 평가 필수), `video_url`(`https://(www.)youtube.com/watch?v=…` 형식, 그 외 `400`), `source_type`(현재 `EXPERT_ANALYSIS`만 허용), `video_title`, `published_at`, `verified_note`.
- `(expert, video_url)` dup은 `409`. 쓰기는 ADMIN만(`403`).
- GET은 출처별로 연결된 `claim_count`/`dna_count`/`comparison_count`(REJECTED 제외)를 붙여 반환한다.

### ✅ POST /api/csat/exams/{id}/dna-claims · PUT /api/csat/dna-claims/{claim_id} · DELETE /api/csat/dna-claims/{claim_id}

- `claim_type`(CORE_TRAIT/REPEATED_SKILL/MAJOR_TRAP/HIGH_DIFFICULTY/SKILL_DEMAND) + `claim_text` 필수, `tag`는 DNA∪TRAP 집합(선택).
- `provenance`가 ACTUAL_EXAM/WIKI_SYNTHESIS면 evidence(CLAIM+EVIDENCE 규칙) 필수. §14에 따라 "반드시 나온다"류 단정은 데이터로 저장하지 않는다. `EXPERT_ANALYSIS`면 위 DNA 게이트와 동일하게 expert/expert_source_id/timestamps/agreement_kind/evidence 필수(`400`).
- 주의: dna-claims에는 UNIQUE 제약이 없다 — API 클라이언트(시드 스크립트 등)는 `(claim_type, tag, provenance, expert_source_id)` 선조회로 멱등성을 확보한다.

### ✅ POST /api/csat/dna-comparisons · GET /api/csat/dna-comparisons?exam_a_id&exam_b_id · PUT /api/csat/dna-comparisons/{id}

- 두 시험(예: 6월↔9월)의 차이를 REPEATED/STRENGTHENED/REDUCED/NEW/CHANGED 판정으로 기록한다. `exam_a_id == exam_b_id`면 `400`, evidence 필수, `(exam_a, exam_b, tag, verdict)` dup은 `409`.
- GET은 두 exam id가 필수(둘 다 실존하는 평가여야 함). 비교 행에는 `importance` 컬럼이 없다.
- 비교 문구는 문항 evidence를 가져야 하며(예: 순서 36번이 양 시험 모두 지시어 회상 구조), 근거 없는 출제 예측은 저장하지 않는다. `EXPERT_ANALYSIS` 비교는 위와 같은 expert 게이트(expert/expert_source_id/timestamps/agreement_kind)를 적용한다. 기존 평가원·WIKI_SYNTHESIS 비교와 같은 태그여도 판정(verdict)이 다르면 별개 행으로 **관점 차이로 보존**하고 덮어쓰지 않는다.
- 시드: `scripts/seed_csat_expert_lee.py --base http://127.0.0.1:8000`가 `fixtures/csat_day1/dna_expert_lee.json`(출처 2·CLAIM 12·문항 DNA 12·비교 5 = EXPERT_ANALYSIS 29건)을 멱등하게 등록한다. 기존 ACTUAL_EXAM/OFFICIAL_SOURCE/WIKI_SYNTHESIS 행은 읽기만 한다.

### ✅ GET /api/csat/students/{id}/weakness-dna · POST /api/csat/students/{id}/weakness-dna/analyze

학생 ④ 약점 DNA 화면(「수능영어 Wiki → ④ 학생 약점 DNA」) 전용. SOURCE OF TRUTH는 **③에 등록된 학생 오답 원문 HTML**이고, 연결 근거는 ① 평가원 기출·② 평가원 출제 DNA뿐이다 — 임의 생성 금지, 원문에 없는 정보(학생이 고른 선지 등)는 만들지 않는다.

- `GET .../weakness-dna`: 저장된 분석 결과를 읽는다(읽기 전용, 쓰기 권한 없음). 분석 전에는 `{analysis: null, dna: []}`를 반환한다(가짜 데이터 금지). 학생이 없으면 `404`.
- `POST .../weakness-dna/analyze`: 오답 원문 전체를 재분석해 저장한다 — ADMIN 전용(`_require_csat_admin`, 미서명/비ADMIN `403`). 오답 원문 미등록 `404`, 원문에서 문항을 찾지 못하면 `400`. 재분석은 멱등(upsert analysis + DNA 삭제 후 재insert)이라 결과가 항상 원문 현재 상태와 일치한다.
- 반복 규칙(약점 확정 조건): **서로 다른 시험 2개 이상 × 문항 2개 이상**의 유형(dimension·trap)만 약점 카드로 올라가고, 미달 건은 `observations`의 "관찰"로만 남긴다(DAY-2 핸드오프 규칙).
- 응답 구조(양쪽 동일): `analysis`(student, wrong_html_id, original_name, wrong_total, dna_count, observation_count, **student_answer_known**, analyzed_at, prescription[], observations[]) + `dna[]`(카드: key/category/title/wrong_count/source_count + evidence 근거 문항 원문 링크용 wrong_html_id·question_no·exam_label, 평가원 DNA 연결 tags/claims, 잘못된 풀이 과정·앞으로의 풀이 행동).
- **학생 선택 답 정책**: 오답 원문에 학생 선택 답 표기가 없어(`student_answer_known=false`) 추정하지 않는다. UI도 "원문 미표기(추정하지 않음)"로 명시한다.
- `prescription`은 행동 단위 「최승원의 수능영어 풀이 처방」, 저장 payload는 ⑤ 개인별 대비(맞춤 복습 문제지) 데이터 구조로 그대로 재사용한다(`csat_weakness_analysis`/`csat_weakness_dna`, 학생당 1 analysis + dna_key UNIQUE).
- 실제 데이터 검증(2026-10): 오답 원문 176문항 → 약점 DNA 10개 + 관찰 1건(글의순서 39·빈칸 36·문장삽입 35·어휘 21·어법 12·제목 11·함축의미 10·주제 4·무관한문장 4·요지 3, 관찰=필자 주장 1).
- 관련 코드: `backend/csat_weakness.py`(parse/분류/연결/analyze), `backend/main.py` ④ 엔드포인트 3종, `tests/test_csat_weakness_dna.py`.

## 수능 WebMCP Site Tools

- 등록 위치: top-level React Wiki의 `document.modelContext.registerTool()`.
- 인증: 현재 열린 Production Wiki의 동일 signed-in session과 기존 Spring proxy/API 정책을 사용한다. `role=ADMIN` query를 인증으로 사용하지 않는다.
- 미지원 브라우저: `document.modelContext`가 없으면 기존 Wiki UI만 정상 동작한다.

| Tool | 성격 | 기존 API |
|---|---|---|
| `search_csat_questions` | read-only | `GET /api/csat/questions` |
| `get_csat_assessment` | read-only | `GET /api/csat/assessments/{id}` |
| `create_csat_assessment` | write | `POST /api/csat/assessments` |
| `create_csat_wrong_assessment` | write | `POST /api/csat/wrong-assessments` |
| `replace_csat_assessment_question` | write | `PATCH /api/csat/assessments/{id}/items/{position}` |

- write tool은 `annotations.readOnlyHint=false`이며 브라우저의 Site tools 안전 검토/확인 정책을 따른다.
- Tool handler는 DOM을 클릭하지 않고 동일 CSAT API를 호출한다.
- WRONG tool input/output은 record ID와 Assessment Question asset만 사용하고 학생 식별정보를 반환하지 않는다.
## Wiki authenticated workspace identity

- `GET /problem-generator/wiki/api/workspace/me` returns the server-resolved Wiki workspace identity used by the frontend for browser-storage namespacing.
- The Spring Wiki proxy resolves the JWT principal from `SecurityContext` and signs `userId`, `loginId`, `role`, and a short-lived timestamp with HMAC-SHA256. FastAPI rejects missing, expired, or forged assertions.
- `?role=ADMIN` and `?role=TUTOR` are display-only legacy query values and never participate in workspace or authorization decisions.
- `admin` and `modu` resolve to the shared legacy workspace by default. Every other authenticated user resolves to one private workspace and starts with an empty Wiki database.
- `GET /problem-generator/wiki/api/admin/workspaces` lists workspace catalog metadata and members; database paths are never returned. `GET /problem-generator/wiki/api/admin/workspaces/{workspaceId}` returns one workspace or `404`. Both require the signed Spring principal to be the canonical `admin` account with `ADMIN` role.
- A normal Wiki API request may include `X-BuildIt-Wiki-Workspace: {workspaceId}` as an explicit target selector. FastAPI honors it only for that signed `admin` identity. `modu` and ordinary users receive `403`; an unknown target receives `404`. Omitting or clearing the header restores admin to `legacy`.
- Principal-less external MCP requests retain `MCP_API_KEY` authentication and are explicitly bound to the legacy workspace; they never fall through browser HMAC identity resolution.

## 19. 통합 Analytics API (`/api/admin/analytics`) — 서비스별 방문 + Wiki 다운로드 (V962, V964~V966)

관리자 "통합 Analytics" 화면(`/admin/analytics`) 전용. F2R 전체 페이지 방문(PV/UV), 그 중 Wiki 하위 방문, Wiki 자료(ORIGINAL/ANALYSIS/LEARNING) 다운로드를 한 곳에서 집계한다. 기존 `wiki_daily_visits`(§Wiki 운영 현황, 날짜당 UV 집계 1행)와는 별개 테이블(`site_page_visits`, `wiki_download_logs`)이다 — 둘 다 계속 독립적으로 동작하며 서로 대체하지 않는다.

**보안 경계**: `GET /api/admin/analytics/summary` 는 `/api/admin/**` → ROLE_ADMIN (SecurityConfig). STUDENT/TUTOR 는 403.

### 방문 기록 (자동, 클라이언트 호출 없음)
- `SiteVisitFilter`(SecurityConfig 필터체인, JwtAuthenticationFilter 뒤)가 모든 실제 GET 페이지 응답에서 자동 기록한다. `/api/**`, `/css/**`, `/js/**`, `/img/**`, `/video/**` 등은 경로로 우선 제외하고, 남은 요청도 응답이 `200` + `Content-Type: text/html` 인 경우에만 기록 — 정적 리소스/리다이렉트/API 응답은 집계되지 않는다.
- UV 식별: 로그인 `"U:{userId}"`, 비로그인 `F2R_VISITOR` first-party cookie의 UUID(`"V:{uuid}"`). cookie는 Secure, HttpOnly, SameSite=Lax, Path=/, 90일이다. 기존 `"S:{HttpSession id}"` 행은 삭제·변환하지 않고 호환 집계한다. IP/fingerprint는 사용하지 않는다.
- 명확한 bot/crawler User-Agent는 `traffic_kind=BOT`으로 저장하고 일반 UV/PV에서는 제외한다. 관리자 화면의 `botRequests`에서 별도 요청 수를 본다. 개선 이전 행은 식별 불가능하므로 HUMAN으로 보존된다.
- `service_area`: 실제 route를 HOME(`/`, `/home`), CHART(`/chart/**`), WEB(`/academies/**`, `/academy-posts/**`, `/subdomain-home`), ACADEMY(`/builder`, `/lessons/**`, `/tutor/academy/**`, `/lms/**`), WIKI(`/wiki/**`), NEWSTART(`/newstart`, `/newstart/**` — 운영자 콘솔 `/admin/newstart/**`는 제외), OTHER(그 외)로 분류한다. 과거 row는 저장된 `path` 기준으로 재분류한다(V1020).
- 로그인 사용자는 `users.name`(실명)을 방문 시점 스냅샷으로 `display_name` 에 저장한다(닉네임 아님 — TUTOR도 동일).

### 다운로드 기록 (자동, 다운로드 endpoint 내부)
- `WikiExamOriginalController`/`WikiAnalysisMaterialController`/`WikiLearningMaterialController` 의 기존 `/{id}/download` 가 파일을 정상적으로 읽어온 직후 `WikiDownloadRecordingService.record(...)` 를 호출한다. 프론트 버튼 클릭은 집계하지 않는다. 기존 다운로드 응답(바이트/파일명/Content-Type)은 변경하지 않는다.
- category: `ORIGINAL`/`ANALYSIS`/`LEARNING`. 세 종류 모두 로그인 회원만 다운로드할 수 있으며 성공한 다운로드만 로그인 사용자 정보로 기록된다. 인증이 차단한 GUEST 요청은 로그에 기록하지 않는다. 기존 GUEST 과거 로그는 삭제하거나 변경하지 않는다.

### `GET /api/admin/analytics/summary`
→ `AdminAnalyticsResponse`:
- `siteVisitors`/`siteViews`/`wikiVisitors`/`wikiViews`/`newStartVisitors`: HUMAN만 계산한다. `wikiDownloads`는 기존 다운로드 건수이며, 각 값은 `{today, recent7, recent30, total}`이다. `newStartVisitors`는 `service_area=NEWSTART` UV(상단 "NewStart 방문자 (UV)" 카드).
- `botRequests`: 일반 방문에서 제외된 BOT PV의 `{today, recent7, recent30, total}`.
- `serviceTraffic`: HOME/CHART/WEB/ACADEMY/WIKI/NEWSTART/OTHER별 `{service, visitors, views}`. visitors/views는 각각 기간별 metric이다.
- `statsSince`: 최초 방문 기록 날짜(`site_page_visits` 최솟값). 기록이 없으면 `null` — 프론트가 "통계 수집 시작일 이후 데이터"임을 안내한다.
- `recentWikiVisits`: 최근 Wiki 방문 20건 — `{displayName, role, area("WIKI"|"F2R"), path, visitedAt}`.
- `recentVisits`: 최근 HUMAN 전체 방문 20건 — `{displayName, role, area(HOME|CHART|WEB|ACADEMY|WIKI|NEWSTART|OTHER), path, visitedAt}`. visitor key 원문은 반환하지 않는다.
- `recentDownloads`: 최근 다운로드 20건 — `{displayName, role, materialCategory, materialTitle, downloadedAt}`.
- `topDownloads`: 자료별 누적 다운로드 수 TOP 10 — `{materialCategory, materialTitle, downloadCount}`.

- 관련 코드: `domain/analytics/*`, `config/SiteVisitFilter`. 마이그레이션 `V962`(기본 로그 테이블), `V964~V966`(nullable 추가 → 기존 path backfill → NOT NULL/인덱스), `V1020`(NewStart 분리 재집계).

## Wiki 학교별 실제 기출 원본 (PAST_EXAM) + AI 작업기록 (AI_WORK_LOG)

- `POST /problem-generator/wiki/api/exam-materials`: 기존 multipart 저장 계약을 재사용한다. `core_type=school_print`, `material_type=PAST_EXAM`, school/grade/year/semester/exam/title/original을 전송한다. 실제 기출은 PDF/HWP/HWPX/HTML/HTM/MD/MARKDOWN/JPG/JPEG/PNG 원본을 허용하며 파일당 30MB 제한을 유지한다. HTML은 같은 origin에서 실행되지 않도록 attachment로만 제공한다.
- HTML 업로드는 `_sanitize_exam_html`로 `<script>`/`<style>`/편집기 toolbar·화면전용 UI를 제거하고 제목·문항·지문·선택지·표·보기·밑줄/강조·서답형 작성요령만 남긴 정제본을 `body_text`(`body_format=html`)로 저장한다. MD/TXT는 원문을 그대로 `body_text`에 저장한다(`markdown`|`text`). PDF·이미지·HWP(X)는 본문 추출 대상이 아니라 원본 BLOB만 보관하고 `body_text`는 비운다. **원본 파일(BLOB)은 정제 여부와 무관하게 `/original`로 그대로 보존한다.**
- `material_type=AI_WORK_LOG`: Claude/ChatGPT 등이 시험 준비 과정에서 남긴 작업 로그. `core_type=school_print`로 등록하고 MD/MARKDOWN/TXT/HTML(파일당 10MB) 원본만 허용한다. 본문을 `body_text`로 저장해 다음 세션에서 MCP가 이어서 읽는다.
- 학교 프린트(`core_type=school_print`, material_type 없음/`SCHOOL_PRINT`) 원본은 HTML/PDF/HWPX/DOCX/JPG/JPEG/PNG(파일당 30MB)를 허용한다(2026-11 사진 추가). 사진·PDF는 원본만 보관하고 본문은 추출하지 않는다.
- `material_type=EXAM_ANALYSIS`(기출 분석): 중간·기말 기출을 분석한 자료. `core_type=school_print`로 등록하고 HTML/HTM/PDF/HWPX/DOCX(파일당 150MB) 원본만 허용한다. HTML은 PAST_EXAM과 같은 정제 본문을 `body_text`로 저장하고, PDF/HWPX/DOCX는 원본만 보관한다. 학교 프린트 목록에는 섞이지 않는다.
- `GET /problem-generator/wiki/api/exam-materials?...&material_type=PAST_EXAM&all_years=true`(또는 `AI_WORK_LOG`·`EXAM_ANALYSIS`): 같은 학교·학년·학기·시험의 연도별 목록을 최신 연도순으로 반환하며 `has_body`/`body_format`을 포함한다. 기존 기본 조회는 선택 연도만 반환한다.
- `GET /problem-generator/wiki/api/exam-materials/{id}/original`(원본 BLOB), `GET .../{id}/body`(정제 본문; HTML은 attachment), `DELETE .../{id}`: 기존 원본 접근·삭제 및 workspace/로그인 권한 계약을 그대로 사용한다.
- `POST /problem-generator/wiki/api/exam-materials/{id}/reprocess-body`(admin 전용): `body_text` 저장 계약 이전에 등록된 legacy PAST_EXAM row의 `original_blob`을 현재 업로드와 동일한 extraction(`_extract_uploaded_body` + `_sanitize_exam_html`, HTML 최소구조 검증 포함)으로 다시 처리해 `body_text`/`body_format` 두 컬럼만 in-place UPDATE한다. id·`original_blob`·메타데이터는 불변. 실패 시 기존 body를 훼손하지 않는다. 응답 `{id, material_type, body_format, body_chars, has_body}`.
- IMAGE PAST_EXAM(JPG/JPEG/PNG)도 동일 endpoint에서 처리한다. 원본 magic bytes(JPEG/PNG 구분 검증, 10MB 상한)로 data URL을 만들어 기존 `ai_router.generate_multimodal` 1회 호출로 구조화 HTML(문항/발문/선택지/보기/밑줄/빈칸/서답형 조건·배점, `[판독 필요]` 표시)을 추출한 뒤 동일 `_sanitize_exam_html`로 저장한다(`body_format=html`). 업로드 시점에는 동기 vision을 하지 않고 원본만 안전 저장한다(timeout/latency/비용/실패 처리상 명시적 admin reprocess 방식). frontend/backend 모두 JPG/JPEG/PNG 허용이 이미 일치하므로 계약 변경 없음.
- `GET /problem-generator/wiki/api/workspaces/final/context`와 MCP `get_final_context`는 `past_exams`·`exam_analyses`·`ai_work_logs`에 material_type, exam_year, original_api_path, body_api_path, has_body, body_format, uploaded_by/uploaded_at, provenance를 반환하고, 각 항목에 `body_included`/`body_truncated`/`body_length`(원문 전체)/`body_chars`(실린 길이)를 붙인다. 본문은 항목당 `_CONTEXT_BODY_MAX_CHARS`(200,000자), `past_exams`+`ai_work_logs` 합산 `_CONTEXT_BODY_TOTAL_BUDGET`(600,000자)로 제한하며, 저장 순서(year DESC, id DESC → past_exams 다음 ai_work_logs)대로 deterministic 하게 배분한다. 응답 최상위 `context_budget`에 `body_char_limit_per_item`/`body_char_budget_total`/`body_chars_used`/`truncated_items`/`omitted_items`를 담아 budget 때문에 잘리거나 빠진 자료를 명시한다(silent omission 금지). 원본 BLOB 전체는 Context에 넣지 않는다.
- (2026-11-23) MCP `get_material_pages(material_id, start_page=1, page_count=4)` (읽기 전용): Context가 `original_api_path`만 준 PDF·이미지 원본(기출·학교 프린트 등 `exam_material_sets`)을 쪽 그림(JPEG, 긴 쪽 1600px)과 쪽 글로 돌려준다. 결과 첫 블록은 JSON 글 `{id, title, material_type, core_type, school, grade, year, semester, exam, original_name, kind(pdf·image·text), total_pages, first_page, last_page, next_start_page, pages[{page, text}]}`, 뒤에 쪽 그림 블록. 한 번에 4쪽까지, `next_start_page`가 있으면 이어서 부른다. HTML·MD·TXT는 글만(`text`), HWP 등은 오류. 렌더링은 pypdfium2(Apache-2.0/BSD-3)·Pillow. 로그인한 사용자의 작업공간 자료만 읽는다. MCP 서버 버전 10.
- JPG/JPEG/PNG와 PDF는 기존 원본 endpoint에서 inline 확인할 수 있고, 사용자 HTML은 script 실행 방지를 위해 attachment 다운로드로만 제공한다.


## 학교별 내신 Weekly Exam API

- `POST /problem-generator/wiki/api/weekly-exams/review`: 로그인된 Wiki 사용자가 문제지 HTML, 정답해설 HTML, 제작·검수 Markdown을 한 세트로 등록한다. 상태 입력 필드는 없으며 서버가 항상 `REVIEW`로 저장한다. 현재 Living Context의 material ID, Digital Twin version, 항목별 count와 context status를 immutable Snapshot/hash로 함께 기록한다.
- `GET /problem-generator/wiki/api/weekly-exams`: 선택한 school/grade/year/semester/exam의 모든 내부 상태를 조회한다.
- `GET /problem-generator/wiki/api/weekly-exams/published`: 같은 Context에서 backend가 `PUBLISHED`만 필터링한다.
- `GET /problem-generator/wiki/api/weekly-exams/{id}/artifacts/{student-paper|answer-explanation}`: 저장된 canonical HTML 원본을 `text/html; charset=utf-8` + `Cache-Control: no-store`로 그대로 렌더링한다(보기=다운로드=등록 당시 바이트, script만 제거). `production-verification`은 escaped Markdown View를 CSP sandbox와 함께 반환한다(기존 유지).
- `GET /problem-generator/wiki/api/weekly-exams/{id}/artifacts/{student-paper|answer-explanation}/download`: 동일 canonical 바이트를 `Content-Disposition: attachment` + RFC 5987 한글 파일명으로 다운로드한다. MD는 다운로드 대상이 아니다.
- `GET /problem-generator/wiki/api/weekly-exams/{id}/context-snapshot`: 제작 당시 immutable Context와 hash를 반환한다.
- `POST /problem-generator/wiki/api/weekly-exams/{id}/transition`: workspace ADMIN 전용. `REVIEW→APPROVED|CHANGES_REQUESTED|REJECTED`, `APPROVED→FINAL`, `FINAL→PUBLISHED`만 허용한다.
- MCP `register_weekly_exam_review`: HTTP 등록과 동일 service를 호출하며 상태는 항상 `REVIEW`다. MCP에는 승인·FINAL·PUBLISHED tool이 없다.


## Academy Midterm LIVE update feed
`GET /api/academies/{handle}/midterm-campaign/live-updates`는 published campaign과 signed tutor workspace의 실제 Wiki metadata를 결합한다. school, grade, year, semester, examType, kind, label, round, setType, questionCount, updatedAt만 반환하며 원문·정답·검수 MD·source ID·경로·Context snapshot은 반환하지 않는다.


## Weekly Exam private workflow
- **2026-12-02 전체 모음**: `POST …/weekly-exams/draft`에 `materialScope=round|collection`(기본 round), `paperLayout=separate|combined`(기본 separate)를 추가한다. 회차별 자료는 `round>=1`, `questionCount=1~200`, 문제지와 정답해설 필수다. 전체 모음은 `materialScope=collection, round=0, setType=STD, questionCount=1~10000`이다. separate는 두 파일, combined는 `studentPaper` 한 파일만 받고 `answerExplanation`은 비운다. `roundLabel`은 모음 이름(생략 시 전체 모음)이다. 같은 Context에서 서로 다른 `roundLabel`의 전체 모음을 여러 개 등록할 수 있다. 같은 이름(앞뒤 공백 제거, 빈 이름은 전체 모음)은 409와 이름 변경/파일 교체 안내를 반환한다. round=0의 내부 version은 기존 unique index 호환을 위해 전 모음에 걸쳐 증가하고 화면의 버전 그룹·삭제 범위는 모음 이름으로 구분한다. 같은 모음의 재업로드는 기존 자료별 교체 API를 쓴다. 응답에 `material_scope`·`paper_layout`을 추가한다. 전체 모음은 운영자 목록에서 별도 표시하고 다음 회차 Context·공개 회차 metadata·LIVE 알림에서 제외한다. 기존 회차·파일은 변경하지 않는다.
- **원본 형식 확장**: 문제지·정답해설 등록/교체는 HTML/HTM, PDF, HWP, HWPX, DOC, DOCX를 파일당 30MB까지 받는다. HTML은 기존 canonical 저장, 나머지는 `data:<mime>;base64,<original bytes>`로 보관한다. MIME은 PDF=`application/pdf`, HWP=`application/x-hwp`, HWPX=`application/hwp+zip`, DOC=`application/msword`, DOCX=`application/vnd.openxmlformats-officedocument.wordprocessingml.document`다. 확장자·envelope 일치, 크기·base64·PDF/OLE/문서 ZIP 구조를 검증한다. 보기/다운로드는 원본 bytes·MIME·확장자를 유지한다. PDF·HTML은 inline, 한글·워드는 attachment로 내려받아 해당 프로그램에서 연다. 합본의 정답해설 URL은 404이며 교체는 student-paper로 한다. 검수 MD 선택·권한·교체 시 버전 보존 정책은 유지한다.
- **2026-11-22 승인 단계 제거 — 올리면 바로 보임**: 주간 실전 모의고사는 등록(`POST …/weekly-exams/draft`, MCP `register_weekly_exam_draft`)하면 승인·반려·수정요청·확정 없이 곧바로 완성본으로 보인다. 저장 값(`legacy_status`)은 예전처럼 `REVIEW`이고(그래서 삭제·제자리 교체 규칙은 그대로), 응답의 `status`는 표시용으로 `FINAL`이다(예전에 반려된 `REJECTED`만 `DRAFT`). 다음 회차 Context(`weekly_exam_finals`)·`public-metadata`·`/api/live-update-metadata`는 `REJECTED`를 뺀 모든 상태(REVIEW·CHANGES_REQUESTED·APPROVED·FINAL·PUBLISHED)를 포함한다 — 예전에 REVIEW로 남아 있던 자료도 함께 보인다. 상태 값·테이블·`transition` API는 지우지 않았고 화면은 더 이상 쓰지 않는다. MCP의 `confirm_token` 사용자 확인 절차는 그대로다. 내신 Wiki의 "주간 실전 모의고사 · 회차별 자료" 칸은 같은 시험 Context의 `GET /api/final-deliverables?kind=final` 완성본 파일도 함께 보여 준다(HTML이 있으면 `/html`, 원본이 있으면 `/original`).
- `POST /problem-generator/wiki/api/weekly-exams/draft`: signed operator only; 등록 즉시 보임(표시 상태 FINAL, 저장 값 REVIEW).
- (2026-11-24) 회차 이름: 요청에 선택 값 `roundLabel`(최대 30자, 예 「1-7회」「예상 3회」)을 받아 `round_label`로 저장한다. 응답(목록·등록)에 `round_label`과 `round_name`(이름이 있으면 그것, 없으면 「{round}회」)을 싣고, 문제지·정답해설 다운로드 파일 이름에도 `round_name`을 쓴다. 정렬·중복 확인·다음 회차 계산은 지금처럼 숫자 `round`로 한다. 화면 「시험 자료 등록」의 회차 칸은 글 입력: 숫자(「3」「3회」)면 그 회차, 그 밖의 글이면 이름으로 쓰고 `round`는 다음 회차. `public-metadata`에는 싣지 않는다(공개 항목 고정). MCP `register_weekly_exam_draft`는 바꾸지 않았다(이름 없이 「N회」).
- `GET /problem-generator/wiki/api/weekly-exams`: current signed workspace only.
- artifact/context-snapshot URLs: signed operator workspace only; HTML download endpoint included (operator only, no public exposure).
- `POST .../{id}/transition`: `finalize|reopen` only.
- **2026-12-02 삭제 UI**: 주간 실전 허브의 회차·전체 모음 및 `final_deliverables` 파일에 개별/선택 일괄 삭제를 연결한다. 기존 DELETE API와 권한·영구 삭제 정책은 유지한다. 회차 선택 시 해당 회차·세트의 모든 버전을 요청하며 회차 전체 선택에서 전체 모음은 제외한다. 확인창 취소 시 요청하지 않고, 부분 실패 시 성공한 항목만 목록에서 제거한다. Workspace/시험 Context 변경 시 후속 요청을 중단한다.
- `DELETE .../{id}`: signed operator only; effective DRAFT(REVIEW/CHANGES_REQUESTED/REJECTED)만 삭제, FINAL 계열은 409 거부. 자식 audit 행을 먼저 지우는 단일 트랜잭션.
- `PUT .../{id}/artifacts`: signed operator only; DRAFT 한정 파일별 교체(문제지·정답해설·출제근거 중 제공된 것만 교체, 나머지 유지, identity·회차·세트·status·version 유지, filename/hash 재계산, sourceMaterialIds 지정 시 기존 `_source_refs` 검증 재사용, 교체 파일 0건이면 400). 교체 후 보기·다운로드는 `Cache-Control: no-store`라 즉시 새 파일이 보인다.
- `GET .../public-metadata`: 등록된 자료(REJECTED 제외)의 public-safe projection only. Bodies, identifiers, source IDs, hashes, snapshot and locators are excluded.
- `PATCH .../{id}/metadata`: signed workspace ADMIN only. `round`·`roundLabel`(2026-11-24, 회차 이름)·`setType`(STD|40|70|40A|40B)·`questionCount`(1~200)만 수정하고 artifact 본문·status·version은 유지한다. 2026-11-23부터 40/70 구분이 없어 `questionCount`는 세트 유형과 상관없이 지정한 값을 그대로 저장한다(예: 45문항). 지정하지 않은 값은 기존 값을 유지하고, 셋 다 비면 400, 수정 결과가 동일 identity·회차·세트·version의 기존 행과 겹치면 409. 수정은 `METADATA_UPDATED` audit 행으로 기록한다.
Legacy REVIEW/CHANGES_REQUESTED/REJECTED is read as DRAFT; APPROVED/FINAL/PUBLISHED is read as FINAL without destructive migration.


## NewStart 부실차주 Wiki ADMIN API (V985)

SSR 화면 `/admin/newstart/wiki`(WebMvcConfig view → `templates/admin/newstart_wiki.html`)와
그 화면이 호출하는 JSON API. `SecurityConfig`의 `/admin/newstart/**`·`/api/admin/**` `hasRole('ADMIN')`
규칙을 그대로 상속받는다 — 일반 회원/비로그인은 화면·API 모두 접근 불가. actor는 서버 principal
(`JwtTokenProvider.AuthenticatedPrincipal.loginId()`)에서만 결정하고 요청값으로 받지 않는다.

### 지식 `/api/admin/newstart/wiki`

- `GET ""`(`q`, `sourceType`, `category`, `status`, `page`, `size`(기본 20), `sort`): 페이지 조회.
  `status`/`sourceType`은 Entity enum 문자열과 동일 값(`REVIEW`, `ACTIVE`, `OFFICIAL_CURRENT` …)을 넘긴다.
- `GET /{id}`: 단건(없으면 404). `GET /active`: ACTIVE 목록(retrieval과 같은 상태 의미).
  `GET /source-type/{sourceType}`, `GET /category/{category}`: 필터 목록.
- `GET /stats`: 상태별·소스별 카운트(`totalKnowledge`, `draftCount`, `reviewCount`, `activeCount`,
  `archivedCount`, `officialCurrentCount`, `officialHistoricalCount`, `auditCount`, `ebookCount`,
  `cafeArticleCount`, `cafeCommentCount`, `caseCount`, `operatorKnowledgeCount`, `derivedRuleCount`).
  프론트의 `knowledgeGaps`는 백엔드가 계산하지 않는다(항상 0 표시).
- `POST ""`: 생성. 본문이 있으면(`sourceUrl`이 없어도) 자동 승인되어 바로 `ACTIVE`이고, 경고 코드는 막지 않고 승인
  이력에 남는다. 본문이 없거나 본문을 열지 않은 제목 목록(`본문 및 댓글 미열람`, `SEARCH_REFERENCE_ONLY`)은 `DRAFT`.
- `POST /ingest/cafe-collection`(`dryRun` 기본 true, `autoApprove` 기본 true): 카페 수집본 1~200행 JSON 배열.
  본문을 읽은 행은 경고가 있어도 `ACTIVE`, 제목만 본 행은 `DRAFT`. 같은 원문은 건너뛴다.
- `POST /review/approve-clean`(`reason` 필수): 경고 없는 `REVIEW`를 한 번에 승인(최대 500건).
- `PUT /{id}`: 수정. `PUT /{id}`로 ACTIVE 직행은 거부된다(승인 API 경유 필수).
  `PUT /{id}/status`(`status`, `reason`): 상태 변경 + `newstart_knowledge_status_log` 기록.
  허용 전이만 통과(`DRAFT→REVIEW/ARCHIVED`, `REVIEW→ACTIVE/ARCHIVED/DRAFT`,
  `ACTIVE→ARCHIVED`, `ARCHIVED→DRAFT/REVIEW`), `ACTIVE`/`ARCHIVED`에는 `reason` 필수,
  `REVIEW→ACTIVE` 경고 존재 시 409(`CONFIRMATION_REQUIRED`).
- 승인 워크플로: `GET /review`(REVIEW 큐), `GET /review/{id}`(본문+경고+이력),
  `POST /review/{id}/approve`(`reason` 필수, 경고 있으면 `confirmed:true` 필수, 미확인 시 409),
  `POST /review/{id}/keep`(REVIEW 유지+메모 기록), `POST /review/{id}/archive`
  (`REVIEW`/`ACTIVE→ARCHIVED`, `reason` 필수), `GET /{id}/history`(provenance),
  `DELETE /{id}`(하드 삭제 아님, `ARCHIVED` 처리). `IllegalState/Argument` 위반은 400
  (`REVIEW_REQUEST_REJECTED`). OFFICIAL/CASE/EBOOK 모두 동일 workflow, 경고는 차단이
  아니라 관리자 확인 대상(`CASE_DERIVED` 포함).
- `POST /ingest/cases`(`articlesDir`, 기본 `data/newstart-cafe/gamian/articles`),
  `POST /ingest/generate-rules`: 카페 사례→knowledge 파생(별도 컨트롤러 `NewstartIngestionAdminController`).
- `POST /ingest/cases/repair`(`articlesDir`, 기본 `data/newstart-cafe/repair_staging/articles`):
  staging articleId만 대상 비파괴 병합(insert / null→fill / contentRaw는 더 긴 쪽만), 재실행 멱등,
  `created_by/updated_by=REPAIR_BOT`, knowledge 테이블 무접촉 (V1009 이전 #417 계약).
- `POST /ingest/curated-review`(`ebookSections` 기본 `docs/newstart/ebook/ebook_sections.json`,
  `gamianDir` 기본 `data/newstart-cafe/gamian/articles`): Agent3 큐레이션 산출물(EBOOK 19 section +
  CASE 11건) REVIEW 전용 적재 — ACTIVE 생성 경로 없음, title/articleId 멱등, CONFLICT_REVIEW 태그·
  CONTRADICTS 관계는 대응 공식 item 존재 시에만 생성.
- `POST /ingest/official-review`(`officialDir` 기본 `docs/newstart/research-official`,
  `dryRun` 기본 **true**): `NewstartOfficialReviewIngestService`를 그대로 호출하는 ADMIN 전용
  공식 자료 REVIEW 시드. dryRun=true면 수집·title 멱등 판정만 수행하고 쓰지 않는다.
  응답 `{dryRun, sourceCount, created, skipped, conflictReview, relations, failed, activeCreated, errors}`
  — `activeCreated`는 항상 0(ACTIVE 전환은 `/review/{id}/approve` 승인 워크플로 전용),
  `newstart_official_updates` 테이블에는 접근하지 않는다.

### RAG 원본 내보내기 `/api/admin/newstart/wiki/export` (읽기 전용, ROLE_ADMIN)

- `GET /export/manifest`: 내보내기 전 확인용 미리보기. 4개 유형
  (`CAFE_COMMENT`, `CAFE_ARTICLE`, `OPERATOR_KNOWLEDGE`, `EBOOK`)의 ACTIVE 카운트와
  파일명, 전체 합계를 반환한다 (`NewstartRagExportManifest`).
- `GET /export/type/{sourceType}`: 단일 유형 JSON 배열 다운로드
  (`Content-Disposition: attachment`, 파일명 `newstart_rag_<소문자 유형>.json`).
  대상 4종이 아니면 400. Jackson 스트리밍으로 메모리 적재 없이 전송한다.
- `GET /export/all`: 4개 유형 JSON + `manifest.json` 일괄 ZIP 다운로드
  (관리자 화면 `/admin/newstart/wiki`의 "⬇ RAG 원본 내보내기" 버튼).
  `manifest.json`은 각 파일의 건수·바이트·SHA-256과 전체 합계를 기록한다.
- 공통: DB 쓰기 없음. `ACTIVE` 문서만 `knowledgeId` 오름차순으로 내보낸다.
  `RULE` enum 불일치로 실패하는 `/active` 경로는 사용하지 않는다.

### 사례 `/api/admin/newstart/wiki/cases`

- `GET ""`(`articleId`, `authorNickname`, `finalReductionRate`, `householdType`, `minAge`/`maxAge`,
  `minDebtTotal`/`maxDebtTotal`, `minIncome2025`/`maxIncome2025`, `householdTypeFilter`,
  `hasFinalReductionRate`, `page`, `size`, `sort`): 감면율 사례 검색.
- `GET /{articleId}`, `GET /with-actual-rate`, `GET /by-household/{householdType}`, `GET /stats`.

### 공식자료 REVIEW ingest

`NewstartOfficialReviewIngestService.ingestOfficialReview(docs/newstart/research-official)`가
`comparison/*.json` + `ccrs/k*.json` + `evidence_*.json` + `concepts.json`을 읽어
**`status=REVIEW`로만** 적재한다(ACTIVE 생성 경로 없음, 동일 title skip=멱등, UNKNOWN/CONFLICT
보존). HTTP 호출은 `POST /api/admin/newstart/wiki/ingest/official-review`(위 항목, ROLE_ADMIN,
dryRun 기본 true). Top10 차주 질문 근거 충분성 판정은 `NewstartTop10Answerability`(AI 생성 없음,
ANSWERABLE/PARTIAL/UNKNOWN/CONFLICT)로 ADMIN preview 수준.


## 오답 모의고사 (Wrong Mock) API

- `POST /problem-generator/wiki/api/wrong-mock/rounds`: signed operator only. 회차를 먼저 생성한다(`{school,grade,year,semester,exam,round?,title?}`). `round`를 비우면 같은 Context 마지막 회차 다음 번호를 제안하고, `title`을 비우면 `오답 {N}회`가 된다. 같은 Context 중복 회차는 409. 상태는 항상 `COLLECTING`(사진 등록 중)으로 시작한다.
- `GET /problem-generator/wiki/api/wrong-mock/rounds?...`: 같은 시험 Context의 회차 목록(사진 개수·문제지/해설 보유 여부·편집 잠금 포함, BLOB 제외).
- `GET /problem-generator/wiki/api/wrong-mock/rounds/{id}`: 회차 상세 + 원본 사진 목록(제목 metadata·파일명·크기·hash·순서·`original_api_path`, BLOB 제외).
- `POST .../rounds/{id}/photos`(multipart `files[]` + `titles` JSON + `force`): 사진 등록. 제목은 원본 그대로 보존한다. 같은 회차 동일 이미지(SHA-256)는 409 `이미 등록된 사진입니다.` 다른 회차 동일 이미지는 409 경고(이미 등록된 회차 표시)이며 `force=true`로 계속 등록할 수 있다. 사진 개수와 문항 개수를 동일시하는 constraint가 없다.
- `GET /problem-generator/wiki/api/wrong-mock/photos/{id}/original`: 원본 사진 바이트. 이미지/PDF는 inline, HTML은 attachment, `Cache-Control: no-store`.
- `PATCH .../photos/{id}`(제목 수정), `POST .../rounds/{id}/photos/reorder`(`orderedIds`), `DELETE .../photos/{id}`, `PUT .../photos/{id}`(교체, id·순서 유지): 사진 관리. `COLLECTING`이 아니면서 편집이 잠겨 있으면(편집 OFF) 409.
- `POST .../rounds/{id}/complete-photos`: 사진 등록 완료. `COLLECTING→READY`(제작대기)로 바꾸고 편집을 잠근다. 사진 개수와 무관하게 선생님이 직접 확정한다(개수로 자동 전이하지 않음).
- `PUT .../rounds/{id}/artifacts`(`{paperHtml?,paperName?,explHtml?,explName?}`): 문제지·간략해설 HTML 등록·교체. 사람 업로드와 OpenCode 자동 등록이 같은 저장 contract를 쓴다. 저장 시 script subtree만 제거하고 canonical을 그대로 보존한다. 두 artifact가 모두 갖춰지면 `COMPLETED`(제작완료) + 편집 잠금. `COLLECTING` 상태 등록과 잠금 상태 등록·교체는 409.
- `POST .../rounds/{id}/edit-lock`(`{locked}`): 편집 OFF/ON 전환.
- `DELETE .../rounds/{id}`: `COLLECTING` 상태에서만 회차 삭제(사진·audit 함께 삭제, 단일 트랜잭션). `READY`/`COMPLETED`는 409.
- `GET .../rounds/{id}/artifacts/{paper|explanation}`(보기, `text/html; charset=utf-8` + `no-store`), `GET .../artifacts/{kind}/download`(RFC 5987 한글 파일명): 완성본 확인·인쇄는 브라우저 보기가 중심이다.
- `GET /problem-generator/wiki/api/wrong-mock/ready?...`: 제작대기(READY) 회차 목록 + 사진 제목 metadata + 원본 경로 + 제작규격(spec). 향후 OpenCode가 가져갈 읽기 계약이다. Living Context(`student_errors`)에는 오답모의고사 사진을 섞지 않는다.

### EASY 자동수집 Phase 3A 안전 계약

- Provider 수집은 `EasyCollectionTriggerType.MANUAL|SCHEDULED`를 명시한다.
- run 생성·완료·실패만 짧은 DB transaction에서 처리하며, 외부 `adapter.fetch()`는 DB transaction 밖에서 실행한다.
- provider 실패는 `AUTH_REQUIRED`, `PROVIDER_TEMPORARY`, `INVALID_DATA`, `CONFIGURATION_ERROR`로 분류한다. `AUTH_REQUIRED`만 connection을 `NEEDS_REAUTH`로 바꾼다.
- 실패해도 run은 `FAILED`, `completedAt`, 안전한 error code/summary와 함께 보존한다. credential/token/cookie/certificate/card number/connectionRef는 응답·로그에 포함하지 않는다.
- CREFIA real API는 활성화되지 않았다. V983의 `CARDSALES` source는 inactive이며, 공개 확인되지 않은 placeholder endpoint와 APPROVAL/PURCHASE/DEPOSIT 회계 lifecycle은 fail-closed다.
- collection은 기존 import staging까지만 수행한다. 자동수집은 회계 자동확정이 아니다.



### EASY 자동수집 Phase 3B lifecycle/checkpoint 계약

- provider-neutral dataset type: `APPROVAL|PURCHASE|DEPOSIT|CANCELLATION|CORRECTION|UNKNOWN`. 이는 공식 CREFIA dataset 의미를 확정하는 계약이 아니다.
- provider event와 회계 transaction은 분리된다. 같은 economic sale에 여러 lifecycle event를 저장할 수 있지만 어느 event도 자동으로 INCOME/import/confirm되지 않는다.
- cancellation/correction은 original event 관계를 요구하며 정상 매출 event로 취급하지 않는다.
- checkpoint scope는 connection+dataset이다. event와 관계 저장이 모두 성공한 뒤에만 같은 transaction에서 advance하며 fetch 또는 persistence 실패 시 advance하지 않는다.
- 동일 external event는 connection+dataset event key로 멱등 처리하고 기존 raw dedupe는 그대로 유지한다.
- CREFIA real API/endpoint는 활성화하지 않았고 외부 호출도 없다. collection auto-confirm은 계속 금지한다.


### EASY 자동수집 Phase 3C ADMIN readiness API

모든 endpoint는 `ROLE_ADMIN` 전용이며 provider secret, token, credential, `connectionRef`, cursor/checkpoint 원문을 반환하지 않는다.

- `GET /api/admin/easy/collections/connections?businessId={id}`: connection/source/status/readiness/최근 run/checkpoint 존재 여부 조회.
- `PUT /api/admin/easy/collections/connections/{id}/enabled?businessId={id}` body `{"enabled":true|false}`: connection 활성/비활성. 활성화는 provider readiness가 `READY`일 때만 허용한다.
- `GET /api/admin/easy/collections/connections/{id}/checkpoints?businessId={id}`: dataset, 존재 여부, `hasCursor`, 성공/갱신시각만 반환한다.
- `POST /api/admin/easy/collections/connections/{id}/run?businessId={id}`: readiness와 중복 RUNNING 검사를 통과한 연결만 MANUAL 수집한다.
- readiness: `READY|NOT_CONFIGURED|DISABLED|UNVERIFIED|NEEDS_REAUTH`. 현재 production provider verification allow-list는 비어 있으며 CREFIA는 반드시 `UNVERIFIED`다.
- 실제 CREFIA/Card API는 비활성이고 provider event는 accounting transaction이 아니다. 자동 confirm은 계속 금지한다.


### EASY 자동수집 — 수집 즉시 장부 저장·은행 연결 관리 (2026-11-10, V1105)

이 절은 위 Phase 3A~3C·4의 "collection은 import staging까지만 / 자동 confirm 금지" 문구를 대체한다(운영 원칙: 수집 → 원본 보존 → 최소 중복 방지 → 중앙 장부 저장 → 자동분류 → 예외 검토). 수집 응답의 `run`에는 `ledgerSavedCount`·`ledgerReviewCount`·`ledgerClassifiedCount`·`ledgerSavedThrough`·`ledgerSavedAt`·`fetchedAt`가 추가됐다.

모든 endpoint는 `ROLE_ADMIN` + `EasyTutorAccessService.requireAllowedBusiness(principal, businessId)` 검증을 먼저 통과한다(사업체 불일치 403/400). 응답에 `connectionRef`·전체 계좌번호·비밀값을 넣지 않는다.

- `POST /api/admin/easy/collections/connections/bank?businessId=` body `{"label","organization":"0004","clientType":"B|P","account":"숫자","connectedId":"선택"}` — 은행 계좌 연결 등록. 자동수집은 꺼진 상태로 생성된다. 비밀번호·인증서·OTP 필드는 없다.
- `PUT /api/admin/easy/collections/connections/{id}/bank?businessId=` 같은 body — 설정 수정.
- `PUT /api/admin/easy/collections/connections/{id}/auth?businessId=` body `{"connectionRef":"connectedId"}` — 인증 등록·재인증(NEEDS_REAUTH → ACTIVE, DISCONNECTED → DISABLED).
- `POST /api/admin/easy/collections/connections/{id}/disconnect?businessId=` — 연결 해제(조회 중단 + 인증 참조 제거). 수집 중이면 409/400. 장부·증빙·원본·이력은 남는다.
- `GET /api/admin/easy/collections/connections/{id}/runs?businessId=` — 연결별 수집 이력(최근 50) + 장부 저장 결과.
- `GET /api/admin/easy/collections/runs/{runId}/recommendations?businessId=` — 수집 후 미분류로 저장된 거래(최대 20건)의 GPT 루나 계정 추천. 활성 계정 이름만 허용, 개인 이름 거래처는 `(개인)`으로 가려 보낸다. 저장·확정하지 않는다. `OPENAI_API_KEY`가 없으면 `available=false`.
- `GET /api/admin/easy/collections/runs/{runId}?businessId=` — `businessId`가 필수가 됐다(다른 사업체 run은 403).
- 기존 `GET /connections`, `PUT /connections/{id}/enabled`, `GET /connections/{id}/checkpoints`, `POST /connections/{id}/run`, `POST /connections`, `PUT /connections/{id}/ref`, `POST /ingest/csv`, `GET /runs`도 같은 사업체 접근 검증을 거친다. 관리 응답에 `organization`·`clientType`·`accountMasked`·`lastErrorCode`·`disconnectedAt`·`authStatus`(NOT_REGISTERED/REGISTERED/NEEDS_REAUTH/DISCONNECTED)·최근 run 장부 저장/검토 건수가 추가됐다.
- 수집 승인 API(`/api/admin/easy/collections/approvals/...`)는 남아 있지만 의미가 바뀌었다: 장부 저장은 수집 시점에 끝나 있으므로 승인·반영은 검토 확인 기록이며 남은 READY/PENDING 행(구버전 수집분)이 있을 때만 저장한다(멱등).
- 화면: `/easy/connections` — 기관·계좌 등록/수정, 인증 상태, 지금 수집, 자동수집 켜기/끄기, 연결 해제, 수집 이력·장부 저장 결과, 미분류 AI 추천.
- 오류 코드 `LEDGER_SAVE_FAILED`: 기관 응답은 받았지만 장부 저장이 롤백됨 — 커서를 넘기지 않고 다음 실행이 같은 구간을 다시 처리한다.

### EASY 자동수집 — 기관 사이트 직접 받기(MCP, 유료 수집 API 대체) (2026-11-10, 마이그레이션 없음)

CODEF 정식 사용은 B2B 계약·견적이 필요하므로(무료는 데모 일 100회), 원장 또는 관리자가 기관 사이트에 **직접 로그인**해 내려받은 거래를 MCP로 연결한 AI가 행으로 정리해 저장하는 경로를 둔다. 저장은 위 절과 같은 수집 경로(원본 보존 → 원본 키 중복 방지 → 장부 fingerprint 중복 제외 → 중앙 장부 저장 → 자동분류 → 예외 검토)를 그대로 쓴다. 상세 설계·기관 목록: [docs/easy/auto-collection/11_MCP_SITE_COLLECTION.md](easy/auto-collection/11_MCP_SITE_COLLECTION.md).

- `GET /api/admin/easy/collections/sites` (ADMIN) — 은행 18·카드사 9·홈택스·여신금융협회 카드매출 공식 주소(결제선생은 2026-11-23에 이 목록에서 뺐다 — 자동수집 대상 아님, 바로가기는 `/admin/hub`)(`url`, 기업용 `businessUrl`), 저장 가능한 자료(`datasets`: `BANK_ACCOUNT`|`CARD_PURCHASE`|`CARD_SALES`), 사이트 주의(`note`), 범주별 내려받기 순서(`steps`), 안전 규칙(`safetyRules`), 활성 사업체(`businesses[{businessId,name}]`)를 준다. `/easy/connections` 화면의 "기관 사이트에서 직접 받기 (MCP)" 표가 이 응답을 쓴다.
- `GET /api/admin/easy/collections/freshness?businessId=` (ADMIN, 2026-11-23) — 매일 자료 수집 점검(반자동). 읽기만 한다. 자료 종류 3줄(`BANK_ACCOUNT` 은행 입출금 · `CARD_PURCHASE` 카드 사용 · `CARD_SALES` 카드 매출)마다 `{dataset, label, status(DONE_TODAY|DUE|LATE|NEVER), statusText, collectedOn(마지막으로 넣은 한국 날짜), latestTxnDate(들어온 마지막 거래일), daysSince, siteName, siteUrl, suggestFrom, suggestTo, prompt}`. 직접 로그인 수집(`MCP_SITE`)으로 들어온 연결만 본다. `LATE`는 3일 이상 밀림, `NEVER`는 처음(최근 30일을 권함). `prompt`는 원장이 로그인한 뒤 Claude에게 붙여 넣는 요청 문구다. 화면: `/admin/hub` "오늘 자료 수집". 코드: `EasyCollectionFreshnessService`.
- MCP `easy_collection_sites` 응답에 `collectionStatus[{businessId, rows}]`(위와 같은 행)와 `collectionStatusGuide`가 붙는다(2026-11-23). "어제 자료 수집해 줘"라고 하면 Claude가 밀린 자료·기간을 바로 안다.
- MCP `easy_collection_sites` — 위와 같은 내용. 인자 없음. `checkSite`(사이트 code, 2026-12-24, ADMIN만)를 주면 목록 대신 F2R 서버에서 그 공식 첫 화면이 열리는지만 한 번 확인한다: `{code, url, reachable, status?, finalUrl?, title?, forms[{action, method, fields}], scripts, error?}`. 로그인·입력·내려받기 없음, 목록에 없는 code는 400. 여신금융협회(`CREFIA_CARDSALES`)는 `path`(같은 호스트의 단순 경로)·`offset`을 함께 주면 로그인 전 공개 화면 원문을 2만 자씩 `{path, status, finalUrl, length, text, nextOffset?, error?}`로 돌려준다(쿠키 없음).
- 장부 수집 화면 `/ledger/collect`(2026-12-24, ADMIN·TUTOR) — 원장이 여신금융협회에 직접 로그인해 받은 카드매출 엑셀(.xls·.xlsx·.csv, 웹 표 .xls 포함)을 넣는다. 서버는 그 사이트에 로그인하지 않고 파일도 보관하지 않는다. `GET /api/tutor/easy/ledger-collect` → `[{businessId, name, collectedOn, latest, periods[{from, to}]}]`(31일씩), `POST /preview`(multipart `file`, `businessId`) → `{count, approvedTotal, canceledTotal, netTotal, from, to, newCount, existingCount, …}`(저장 안 함), `POST /save`(+`count`, `netTotal`) → `{saved, existing, errors, review}`. 확인한 건수·합계와 다른 파일은 400. 카드매출을 넣은 적이 있고 7일이 지나면 코디 알림 `LEDGER_COLLECT`(`hideKey` `LEDGER_COLLECT:<연도>-w<주>`)가 뜨고, 「이번 주는 넘기기」는 그 주만 숨긴다.
- MCP `save_easy_site_rows` — 인자 `{businessId, siteCode, dataset, accountRef, from, to, expectedCount, expectedTotal, idempotencyKey, scheduledRows?, preview?, rows[{date, direction:IN|OUT, amount, counterparty?, description?, approvalNo?, balance?, cancelOfDate?}]}`.
  - `preview:true`(2026-12-12)는 아래 검증(건수·합계는 보낸 **전체 행** 기준)을 똑같이 하고 **아무것도 저장하지 않는다**. 응답 `{saved:false, preview:true, newCount, newTotal, existingCount, existingTotal, errorCount?, scheduledCount?, summary}`. `summary`는 「새로 넣을 N건 · 합계 / 이미 장부에 있어 제외 M건 · 합계」로, 원장 승인 전에 그대로 보여 준다. 합계는 입출금을 빼지 않은 금액 합이다.
  - 저장 응답에는 이번에 넣지 않은 행의 `existingCount`·`existingTotal`(이미 받은 원본 + 장부에 이미 있는 거래)이 붙는다.
  - 장부에 이미 있는 거래 판정: 원본 키·내용 fingerprint에 더해, 승인번호 없는 카드 매출·사용 행은 같은 날·방향·금액의 장부 카드 거래와 건수 기준으로 맞춘다(카드사·적요 표기 무시). 통장 행과 승인번호 있는 카드 행은 그대로다.
  - 행 수와 금액 합계(입출금을 상계하지 않은 합)가 `expectedCount`·`expectedTotal`(사이트 표시값)과 다르면, 날짜가 `from~to`(최대 1년) 밖이면, 사이트가 다루지 않는 dataset이면 **아무것도 저장하지 않고** `{saved:false, reason}`을 돌려준다. rows는 1~2,000행, 알 수 없는 행 칸(예: password)은 400.
  - `scheduledRows`에는 기관 원본에서 예약·예정으로 표시한 행의 번호(1부터)를 보낸다. 사이트 건수·합계 검증에는 포함하고 장부에 저장하지 않는다. `scheduledCount`로 예정 건수를 반환하며 전부 예정이면 `run`은 null이다. 예정 표시 없는 미래 거래일이 있으면 원본 확인을 요청하고 저장하지 않는다. 수집 상태의 마지막 거래일은 한국 날짜 오늘까지의 거래로 계산한다.
  - `accountRef`는 불투명 참조(40자, 6자리 이상 연속 숫자 금지). 적요·거래처의 6자리 이상 숫자는 끝 4자리만 남긴다.
  - 연결 라벨 `MS_`+해시(사이트·자료·accountRef)로 원본 키 범위를 나눈다. `balance` 또는 `approvalNo`가 있으면 외부 ID로 같은 날 같은 금액 거래를 구분하고, 없으면 기존 tuple+순번 규칙을 쓴다.
  - 통장 행은 CODEF 경로와 같은 은행 판정(`primary_disposition`: 카드대금·카드정산·대출·지원금 등)을 붙인다. 카드 정산입금은 매출로, 카드대금 출금은 비용으로 다시 잡지 않는다.
  - 자동 개설 학원의 여신금융협회 일반 카드매출은 기존 매핑·규칙·해당 학원 거래 이력으로 분류되지 않았을 때 수강료 계정으로 분류한다. 판단이 필요한 거래는 검토 대상으로 장부에 남긴다.
  - 카드 취소(사용 IN·매출 OUT)는 `approvalNo`+`cancelOfDate`(원승인일)가 있으면 원거래와 연결된 역분개 행, 없으면 검토 메모를 단 일반 행으로 저장한다.
  - 같은 `idempotencyKey` 재전송은 이전 run을 그대로 돌려주고, 같은 키에 내용이 다르면 거절한다. 같은 자료를 새 키로 다시 보내면 원본 키 중복으로 장부에 다시 들어가지 않는다. 응답 run의 `adapterCode`는 `MCP_SITE`.
- MCP `f2r_ledger_file_prepare` (2026-12-12, `coord:draft` 동의 ADMIN·자기 학원 TUTOR) — 코디 대화에 첨부한 거래내역 파일을 장부 저장 **초안**으로 만든다. 인자 `{fileId?, businessId?, siteCode?, accountRef?, requestId?, expectedCount?, expectedDepositTotal?, expectedWithdrawTotal?}`.
  - 파일은 서버가 이번 턴에 맡겨 둔 것만 읽는다(`fileId`는 이번 턴 첨부 안내의 값, 없으면 그 원장이 가장 최근에 맡긴 파일). 맡긴 파일은 올린 원장만 꺼낼 수 있고 서버 메모리에 30분만 있다(원장당 최근 5개). 파일이 어디서 왔든(코디 첨부, 비서방 첨부 넘기기 등) 같은 길이며 출처 표시(`원장 첨부`, `비서방 #N · 이름`)가 확인 요약에 붙는다.
  - 형식은 머리글 이름으로 알아본다. 은행 거래내역: 거래일(시)·출금·입금 열(별칭: 거래일시/거래일자, 출금액/출금(원)/찾으신금액, 입금액/입금(원)/맡기신금액, 잔액, 적요, 보낸분/받는분·내용·기재내용, 송금메모). 여신금융협회 카드매출: 승인일자·승인금액(취소는 음수 또는 승인구분 「취소」). 모르는 머리글이면 저장하지 않고 「머리글(열 이름) 줄을 그대로 적어 보내 주세요」라고 돌려준다. 계좌번호·상대계좌·카드번호 열은 읽지 않는다.
  - 은행 파일은 `siteCode`(BANK 범주: `KB_BANK`·`SHINHAN_BANK` 등)가 필요하다. 카드매출은 `CREFIA_CARDSALES`/`CARD_SALES`로 정해진다. `accountRef`가 없으면 「<은행명> 통장」·「카드매출」.
  - 파일의 합계 줄이 읽은 행의 합과 다르거나, `expected*`(원장이 말한 은행 화면 값)가 파일과 다르거나, 기간이 1년을 넘거나 오늘 이후 거래가 있으면 초안을 만들지 않고 `{error}`를 돌려준다.
  - 응답은 다른 초안 도구와 같다(`jobId`, `planHash`, `status=REVIEW_REQUIRED`, `expiresAt`=30분). `summary`에 `{title, origin, institution, accountRef, from, to, count, depositTotal, withdrawTotal, ignoredColumns}`(카드매출은 deposit=승인, withdraw=취소). 같은 인자로 다시 부르면 같은 초안을 돌려준다.
  - 초안을 만들 때 `save_easy_site_rows`의 `preview`와 같은 판정으로 장부와 겹치는 행을 세어(2026-12-12) 제목에 「새로 넣을 N건 · 합계 / 이미 장부에 있어 제외 M건 · 합계」를 붙이고 plan에 `newCount`·`existingCount`를 남긴다. 건수·합계 검증은 파일 전체 행 기준이다.
  - 원장이 대화에서 동의하면 `f2r_confirm(jobId, planHash)`로 위 `save_easy_site_rows`와 같은 저장(`EasySiteCollectionService.save`: 건수·합계 재검증, 원본 보존, 중복 제외, 자동분류, 카드 취소 역분개)을 한다. 원장이 승인 화면에서 직접 누른 승인도 받는다(2026-12-13, 대시보드 빠른 승인은 받지 않음). 결과 `label`은 「장부 저장 · 새 거래 N건 · 이미 장부에 있어 제외 M건 · 합계」이고 `existingCount`·`existingTotal`을 함께 준다. 같은 파일·기관·`accountRef`는 같은 `idempotencyKey`라 다시 올려 확정해도 장부에 한 번만 들어간다. `f2r_undo`는 거절한다(원본 보존, 장부 화면에서 정정).
- 두 도구는 별도 동의 항목 `easy-collect:write`를 요구한다. ADMIN은 활성 사업체, TUTOR 원장은 자기 학원에 연결된 활성 사업체만 사용할 수 있다(민감 동의 경고 대상, 운영 기본 허용 목록에 추가, 연결 grant당 분당 600회). 기존 `easy:read` 토큰에 자동 추가하지 않으며 이체·삭제·승인 도구는 없다. 서버는 기관 사이트에 접속하지 않고 비밀번호·인증서·OTP를 받는 칸도 없다.

### F2R 출결부 — /api/admin/easy/attendance (V1106)

ADMIN 전용 + `EasyTutorAccessService.requireAllowedBusiness`. 모든 요청에 `businessId`(쿼리, 가져오기 적용은 본문). 화면 `/easy/attendance`(탭: 출결부·월별 현황·반 관리·진행표 가져오기). **삭제 API 없음**(CRUD 정책: 출결은 이력이라 정정만, 반은 종료, 배정은 해제 — 기록 보존). 검증 오류 400(본문 = 안내 문장), 상태 충돌(이미 정정됨·종료된 반·명단 변경) 409 `{message}`.

- `GET /classes?includeEnded=false` — 반 목록 `[{classId,name,teacherName,description,weekdays[],startTime,endTime,room,capacity,status,memberCount}]`. `memberCount`는 해제된 배정과 퇴원(WITHDRAWN) 학생을 제외한다.
- `POST /classes` · `PUT /classes/{id}` body `{name(1~60),teacherName?,description?,weekdays?[MON..SUN],startTime?"15:00",endTime?,room?,capacity?(1~500)}`. 정원은 현재 배정 수보다 작게 바꿀 수 없다.
- `POST /classes/{id}/end` — 반 종료(되돌리기 없음). 배정 전부 해제, 출결 보존.
- `GET /classes/{id}/members`(퇴원생 제외) · `POST /classes/{id}/members` `{studentId}`(정원·중복·퇴원 학생 거절) · `POST /classes/{id}/members/{studentId}/release` · `POST /classes/{id}/members/{studentId}/move` `{targetClassId}`.
- `GET /sheet?classId=&date=YYYY-MM-DD` — 그날 배정 학생별 현재 기록 `[{studentId,name,school,grade,events[{eventId,eventType,label,occurredAt,note,source,correctsEventId,correctionReason}],canRecord}]`. 현재 명단에서 퇴원생을 제외하고, 이미 기록이 있는 퇴원생은 정정 가능한 이력 행으로 보여 준다.
- `POST /events` `{classId?,studentId,eventType,occurredAt?"YYYY-MM-DDTHH:mm",note?}` — 시각을 비우면 지금(KST). 반을 주면 그날 그 반 배정 학생만 기록한다. 퇴원생의 기존 기록은 정정 API로 수정한다.
- `POST /events/{id}/correct` `{eventType,reason(필수 1~200),note?}` — 새 행 + 이전 행 superseded.
- `GET /students/{studentId}/events` — 학생 출결 이력(정정 이력 포함).
- `GET /monthly?classId=&month=YYYY-MM` — `{classId,className,month,daysInMonth,students[{studentId,name,days{일:[구분]},counts{구분:횟수}}]}`.
- `GET /student-overview` — 학원 홈·MCP 의논용 재원(ENROLLED) 학생 요약(F2R 장부 학생 원장 + F2R 출결부 기준), 읽기 전용: `[{studentId,name,school,grade,classes[],weekdays[MON..SUN],weekdaySource:MANUAL|ATTENDANCE|CLASS|null,monthCheckIns,lastCheckIn}]`(이름순). 수업 요일 = 직접 수정한 요일(MANUAL) 우선, 없으면 오늘(KST) 포함 최근 28일의 실제 등원(CHECK_IN) 요일, 없으면 배정된 활성 반의 요일. 정정된(superseded) 기록·다른 사업체 기록은 세지 않는다.
- `GET /roster-import/preview?year=` — 학생명단 자료실의 그 연도 진행표 분석: `{year,previewHash,lessonDays,futureLessonDays,names[{name,lessonDays,sessions,firstDate,lastDate,candidates[],suggestedAction:MATCH|CREATE|CHOOSE,suggestedStudentId}],rule}`. 저장하지 않는다.
- `POST /roster-import/apply` `{businessId,year,previewHash,classId?,mappings[{name,action:MATCH|CREATE|SKIP,studentId?}]}` — 모든 이름에 처리 방법이 있어야 하며, 해시가 다르면 409. 결과 `{createdStudents,matchedStudents,skippedNames,eventsCreated,eventsAlreadyThere}`. 반을 주면 미배정 학생을 첫 수업일로 배정(정원 초과면 전체 롤백). 한 트랜잭션.

### EASY 자동수집 연결 화면 단순화 — 표시용 응답 필드 (2026-11-10)

`GET /api/admin/easy/collections/connections` 응답에 화면 표시용 필드 4개를 더했다(저장·수집·분류 동작 변경 없음): `latestRunAdapterCode`(최근 실행 방식: `MCP_SITE`=직접 로그인 수집, `FILE_CSV` 등), `siteCode`·`siteAccountRef`(직접 로그인 수집일 때만, 최근 실행의 첫 원본에서 읽은 기관 코드와 불투명 계좌 참조), `ledgerSavedTotal`(이 연결로 장부에 저장된 건수 합계). `/easy/connections` 화면은 이 값으로 작업용 이름(`KB_CARD_202609`, `MS_…`)을 "KB국민카드 · 2026년 9월 파일", "KB국민은행"처럼 바꿔 보여 주며 저장된 값은 바꾸지 않는다.

### EASY 자동수집 Phase 4 실행 안전 계약

- MANUAL과 SCHEDULED provider 수집은 동일한 DB-backed execution gate를 통과한다.
- gate는 connection 행의 `PESSIMISTIC_WRITE` lock 아래에서 readiness 확인, 만료 lease 복구, active RUNNING 확인, 새 ownership claim을 한 transaction으로 처리한다.
- RUNNING run은 외부에 노출하지 않는 random `lease_token`, `lease_acquired_at`, `lease_expires_at`, `heartbeat_at`을 가진다. heartbeat는 run ID, connection ID, ownership token이 모두 일치하고 RUNNING일 때만 lease를 연장한다.
- 기본 lease는 300초, heartbeat는 30초, orchestration deadline은 120초다. 각각 `easy.collection.lease-seconds`, `easy.collection.heartbeat-seconds`, `easy.collection.execution-deadline-seconds`로 조정할 수 있다.
- deadline 초과는 interrupt 요청 후 `FAILED / EXECUTION_TIMEOUT`으로 기록한다. `Thread.stop` 같은 비안전 종료는 사용하지 않으며 provider fetch 중 DB transaction을 열지 않는다.
- 만료 lease는 `FAILED / STALE_RUN_RECOVERED`로 종료한 후에만 다음 run을 claim한다. legacy `RUNNING + lease NULL`은 기본 900초 age threshold 이후에만 stale로 복구한다.
- scheduler도 readiness gate를 적용하므로 `DISABLED|NOT_CONFIGURED|UNVERIFIED|NEEDS_REAUTH` provider는 adapter에 진입하지 않는다.
- CREFIA는 계속 `UNVERIFIED`이며 manual/scheduler 모두 실제 network call에 도달하지 않는다.
- stale/deadline 실패는 checkpoint를 advance하거나 lifecycle/accounting transaction을 생성하지 않는다. 자동 confirm은 계속 금지한다.


### EASY 사업용 카드 Phase 5A 서비스 계약

- `EasyBusinessCardAccountingService`는 provider-neutral 내부 service foundation이며 public/provider API endpoint를 추가하지 않는다.
- purchase 관찰은 expense candidate와 동일 금액 payable을 생성하지만 `easy_transactions`/journal을 자동 생성하지 않는다.
- bank payment settlement은 allocation을 통해 payable만 감소시키며 비용을 추가하지 않는다. 하나의 payment→여러 payable, 하나의 payable→여러 payment를 허용한다.
- cancellation/correction은 original event relation을 보존한다. cancellation은 outstanding을 초과할 수 없다.
- external ID 우선, 없으면 provider/connection/safe-card-token/type/time/amount/reference 기반 SHA-256 fingerprint로 멱등성을 보장한다.
- full PAN, credential, raw provider secret을 입력·응답·로그에 노출하지 않는다. 실제 provider endpoint와 network 호출은 Phase 5A 범위 밖이다.
- 승인 전 상태는 `PENDING_REVIEW`이며 AUTO CONFIRM은 금지된다.


## CHOONGGI Creator (2026-09)

- Creator SSR: `GET /choonggi/admin`, `/choonggi/admin/posts`, `/choonggi/admin/posts/new`, `/choonggi/admin/posts/{id}/edit|preview` — ROLE_ADMIN.
- Write API: `/api/admin/choonggi/**` — existing ROLE_ADMIN rule. Draft create/update, media upload, cover selection, publish, unpublish and soft delete.
- Public media: `GET /api/choonggi/media/{id}`. Metadata is in MySQL; bytes are in existing FileStorage (S3 in prd, local in dev).
- Photos are decoded, resized and re-encoded by ImageSanitizer, removing EXIF/GPS. Videos accept validated MP4/MOV up to 50MB; no autoplay.
- DRAFT rows never appear in public queries. Published posts integrate into `/choonggi` and `/choonggi/vlog/{slug}`.


## NewStart 지피지기 Agent ADMIN API (V1004·V1005)

SSR 화면 `/admin/newstart/jipijigi`(WebMvcConfig view → `templates/admin/newstart_jipijigi.html`)가 호출하는
JSON API. `SecurityConfig`의 `/api/admin/**` `hasRole('ADMIN')` 규칙을 그대로 상속받는다(일반 회원 403, 익명 401).
actor는 서버 principal의 `loginId`에서만 결정하고 요청값으로 받지 않는다. 상태 전이 위반·allowlist 위반은 400
(`AGENT_REQUEST_REJECTED`), 게시 시도는 항상 409(`PUBLISH_DISABLED`).
운영 규칙의 정본: [`newstart/jipijigi/OPERATING_PRINCIPLES_2026-09-23.md`](newstart/jipijigi/OPERATING_PRINCIPLES_2026-09-23.md).

- `GET /api/admin/newstart/jipijigi/inventory`: KB 실제 보유량(상태·소스별 카운트, 공식 업데이트, 실증 사례,
  질문·초안 수)과 조회 능력 플래그(`keywordLikeRetrieval=true`, `vectorSearch/fullTextIndex/embeddingPipeline=false`)
  + 갭 메모. "수집했다고 알려진 것"이 아니라 DB 실제 카운트만 노출한다.
- `GET|POST /boards`, `PUT /boards/{id}/enabled`: 게시 allowlist. `menuId`는 양수 실측값만 저장(0·음수 400),
  미확인은 NULL로 두고 `postable=false`로 반환한다.
- `POST /commands`(`instruction`, `commandType?`): 수동 명령 실행. type 생략 시 명령어 키워드로 분류한다.
  응답은 `{command, drafts[]}`이며 `resultSummary`에 "게시 미수행"을 명시한다. `GET /commands`: 실행 이력.
- `POST /questions`(수집 결과 upsert, `articleId`·`title` 필수)/ `GET /questions?limit=`: 질문 저장소.
  본문 없으면 `bodyStatus=UNREADABLE`, 닉네임·연락처·이메일·계좌·전화는 저장 전 마스킹.
- `GET /drafts?status=`, `GET /drafts/{id}`: 초안 목록·상세(본문 + STEP별 trace + 상태 이력 + sourceClass별
  hit 수; `ref_id=GAP` 행은 hit 계산에서 제외). `PUT /drafts/{id}`: DRAFT/READY_FOR_REVIEW에서만 수정·
  대상 게시판 재지정.
- 상태 액션: `POST /drafts/{id}/review`(검토 요청), `/approve`(enabled allowlist 게시판 필수 + 사유),
  `/hold`, `/reject`(사유 필수), `/publish` — V1은 설정 플래그·allowlist·게시 클라이언트 3중 차단으로
  항상 409이며, 화면은 대신 `[원문 복사]`로 운영자 계정 게시용 최종 텍스트를 전달한다.
- **답변 세션 축적(V1005)**: 초안 생성 성공 시점에 `newstart_jipijigi_answer_sessions`에 자동 저장된다
  (게시 성공 여부와 무관, `fingerprint`로 동일 질문·동일 근거 dedupe). `/approve`는 세션을 `ACCEPTED`로,
  `/reject`는 `REJECTED`로 전이시키고 — `ACCEPTED` 행만 다음 질문 STEP1 RAG에서 외부 카페 검색보다 먼저 조회된다.
  - `GET /sessions?page=&size=`, `GET /sessions/{id}`: 축적된 답변 세션(원 질문·최종 답변·출처별 근거 JSON·
    `dbHits`·`externalSearched`·`confidence`·`operatorEdited`·`publishedAs`·`reviewState`).
  - `POST /drafts/{id}/exposure-report`(`publishedAs=POST|COMMENT`, `publishedUrl`, `commentId`, `followUpRef`):
    **운영자가 실제 카페에 노출한 결과를 보고**하는 유일한 경로. Agent가 스스로 게시 성공을 기록하지 않으며
    `NONE` 보고는 400이다.
  - `PUT /sessions/{id}/follow-up`(`followUpRef`): 이후 회원 후속 댓글·실제 결과를 이 답변에 연결한다.

## 금감원 민원 도우미 API (`/api/newstart/fss`) (2026-09, Phase 1 v2)

- 인증: 비로그인은 기존 `/api/**` catch-all이 `401`로 막는다. **설계 §7 경계** — 설명/예시/공식 안내는 읽기, AI 실행은 THANKS_MEMBER(`newstart_member_grants` row, ADMIN은 grant 없이 통과). 미부여 회원의 실행 호출은 `403` + `{"status":"error","errorMessage":"감사회원 전용 기능입니다..."}`이고 AI는 호출되지 않는다.
- 무상태 원칙: 민원 원문·인터뷰 내용·초안은 DB에 저장하지 않고 로그에도 남기지 않는다. 자동 제출은 존재하지 않으며, 제출·본인인증은 사용자가 금감원 공식 사이트에서 직접 수행한다.
- `GET /api/newstart/fss/companion` — 화면 1회 로딩 payload: `samples`(전자책 예시 3종 FS-1..FS-3, ebookRef·sourceLines 포함), `manual`(전자책 기반 안내), `official`(§7 소관 분기 안내: 금감원 공식 페이지 3종 출처·카테고리별 소관·기타 기관 경로·조회 기준일), `agent`(Guided Agent 14단계 정적 안내, PC Chrome 고지 포함).
- `POST /api/newstart/fss/compose` — **THANKS_MEMBER 실행**. 두 경로. V1 자유서술 `{sampleId, situationText}` 또는 guided interview `{interview: {category, facts, company, events: [{date, party, happened, evidence}], contacts, ownResponses, evidence: [], outcome}}`(`interview` 존재 시 이 경로 우선). 응답 `{status, composedText, subject, body, errorMessage, model}`. 실패 시 400이며 응답에 사용자 원문·내부 상세를 넣지 않는다.
- `GET /api/newstart/fss/agent/workflow` — 14단계 정적 안내(개인정보 없음). **익명 열람 허용**(SecurityConfig permitAll, GET 한정) — 설명은 누구나 본다.
- `GET /api/newstart/fss/agent/session`, `POST /api/newstart/fss/agent/advance|back|restart` — **THANKS_MEMBER 실행**(세션 생성·진행). 미부여 회원은 403, 화면은 안내 문구를 그대로 보여주되 14단계 목록 렌더는 계속 진행한다(메모리 세션, 개인정보 미저장).


## NewStart 본인채무 상태창 API (`/api/newstart/debt-status`) (2026-09, V1009)

전자책 실전 가이드 → 한국신용정보원 Credit4U → 기존 `/newstart#ns-status-panel` 상태창을 하나의 흐름으로 연결한다. 상태창이 SOURCE OF TRUTH이며 별도 채무관리 화면/중복 저장 테이블은 없다.

- 인증: 기존 `/api/**` catch-all(로그인 필요)을 그대로 따른다. 권한 규칙은 새로 만들지 않는다. 대상 회원은 서버 principal(userId)로만 결정되고 요청 바디에 userId가 없다.
- `GET /api/newstart/debt-status/me` — 회원별 1:1 상태. row가 없으면 기본 빈 상태(`status=NOT_STARTED`). 응답은 확인 플래그 6종(`credit4uChecked|creditorConfirmed|personalLoanConfirmed|overdueRegisteredConfirmed|debtGuaranteeConfirmed|creditorChangeConfirmed`), `debtSummary`, `stage`, 파생 `status`(`NOT_STARTED|IN_PROGRESS|COMPLETED`).
- `PUT /api/newstart/debt-status` — upsert 전용(초기화는 값 비운 저장, DELETE API 없음). `stage`는 화면 select allowlist(정보 확인 중/신청 준비 중/신청 완료/심사 진행 중/협약·약정 단계/기타)만 허용, 위반·1000자 초과 메모는 400(`errorMessage`)이며 원문을 자르지 않는다.
- 파생 상태는 저장값이 아니라 표시값: 체크 0개 → 미확인, 일부 → 확인 중, 6개 전부 + 메모 또는 단계 → 정리 완료(HOME `#ns-debt-home-state` 배지).
- `/newstart/tools/credit4u`는 전자책 3줄 stub을 공식 메뉴 기준 9단계 실전 안내(일반신용정보→신용정보 등록현황→신용도판단정보/공공정보/개인대출정보/개설·발급정보/채무보증정보→채권자 변동정보→개인회생 신청 등 정보→대출채권소각정보)로 교체했고, 하단 CTA `[확인한 채무정보 정리하기 →]`가 `/newstart#ns-status-panel`로 복귀해 상태창을 자동 연다.
- 개인정보 원칙: Credit4U ID/PW·주민번호·공동/금융인증서 비밀번호·OTP는 절대 수신·저장하지 않고 대신 로그인하지 않는다. 채무 원본(금액·기관 목록 데이터)이 아니라 사용자가 직접 정리한 메모만 저장한다.
- Credit4U JPG·PNG·PDF 자동 읽기는 `/newstart#ns-status-panel` 브라우저 안에서 자체 호스팅한 Tesseract.js/PDF.js로만 처리한다. 원본 파일과 OCR 원문을 서버 API로 전송하거나 저장하지 않으며, 편집 가능한 5개 항목(채권기관·채무종류·잔액·연체/장기연체·채권자 변동)을 사용자가 확인한 뒤 기존 `PUT /api/newstart/debt-status`를 눌러야 메모에 포함해 저장한다.
- 지피지기 연결: 상태창 버튼은 메모·단계를 AI 질문창에 실제로 채워 `/api/newstart/ai/chat` 전달 문의로 사용한다. ai/chat 서버가 DB의 채무상황 row를 자동 컨텍스트로 주입하지는 않는다(미연결 — 후속 작업).

## NewStart 감사회원 1:1 비공개 상담 API (`/api/newstart/consultations`, `/api/admin/newstart/consultations`) (2026-10, V1019)

감사회원과 운영자 사이의 비공개 개인 상담. 카카오톡 상담방(공개 질문·경험)과 분리되며 개인 채무·개인 상담은 이 안에서만 오간다(설계 §1·§6). 설계·테이블 상세는 [`DOMAIN.md`](DOMAIN.md) "NewStart 감사회원 1:1 비공개 상담 (V1019)".

인증 경계: `/api/newstart/consultations`는 `/api/**` catch-all로 로그인 회원만 도달하고, 서비스 `requireThanksMember`가 감사회원(THANKS_MEMBER grant, ADMIN은 grant 없이 통과)만 통과시킨다(미부여 403 `{"status":"error","errorMessage"}`). 발신 회원은 서버 principal에서만 결정 — 요청에 userId·authorRole을 받지 않는다. 소유권 HARD GATE는 서비스에서 강제(타인 상담 403/404, §8). 운영자 API는 `/api/admin/**` `hasRole('ADMIN')` + 서비스 `requireAdmin` 이중 확인.

### 회원 측 `/api/newstart/consultations`
- `POST /`(`{content, linkDebt}`) — 새 상담 작성. 첫 질문을 MEMBER 메시지로 저장하고 질문에서 결정적 키워드로 A to Z 단계를 연결(신호 없으면 NULL). `content` 2000자 초과·빈 값 400(`errorMessage`). 201 `ConsultationThreadView`.
- `GET /` — 내 상담 목록. 각 행 `{consultationId, status, statusLabel, preview, lastMessageAt, newAnswerCount(못 본 운영자 답변 수), linkDebt}`.
- `GET /{id}` — 상담 스레드 상세. `messages`는 MEMBER·OPERATOR만(**AI_RESEARCH 원천 제외**, §5). 열람 시 읽음 커서 갱신.
- `POST /{id}/messages`(`{content}`) — 같은 스레드 추가 질문. 운영자 답변 뒤면 상태 MEMBER_FOLLOWUP.
- `GET /unread-count` — 헤더/홈 배지용 `{unreadAnswerCount}`.
- 회원 경로에는 조사 엔드포인트가 없다(AI 결과를 회원 API로 절대 내리지 않음, §5).

### 운영자 측 `/api/admin/newstart/consultations` (ROLE_ADMIN)
- `GET /` — 상담함 목록. 회원 닉네임만 노출. `{consultationId, memberNickname, status, statusLabel, preview, lastMessageAt, memberQuestionUnread, linkDebt}`.
- `GET /{id}` — 상담 상세 한 화면(§3: 닉네임/연결 허용한 채무상황(`linkDebt`일 때만)/현재 A to Z 단계 title·url/이번 질문/이전 대화(시간순, AI_RESEARCH 포함 운영자만)/관련 지피지기 실제 사례). 열람 시 NEW→AWAITING_ANSWER 전이·읽음 갱신.
- `POST /{id}/research` — `[지피지기에게 조사시키기]`: 회원 최신 질문을 `JipijigiSanitizer.mask`(이름·닉네임·표시별명 + 연락처/주민번호/계좌/이메일)로 **익명화한 뒤** `NewStartAiChatService.ask`/`askOfficial`에 조사. 결과는 **운영자 전용** `AI_RESEARCH` 메시지로만 저장하고 회원에게 자동 전송하지 않는다(상태·정렬 시각 미변경). 200 `ConsultationMessageView(authorRole=AI_RESEARCH)`.
- `POST /{id}/answer`(`{content}`) — `[회원에게 답변]`: 운영자가 읽고 수정·보완한 텍스트만 OPERATOR 메시지로 회원 비공개 스레드에 전달. 상태 OPERATOR_ANSWERED. 200 `ConsultationMessageView(authorRole=OPERATOR)`.
- 코디 도구(MCP) `f2r_newstart_answer` (ADMIN·coord:draft 전용): `{requestId, consultationId, content}`로 초안(kind `NEWSTART_ANSWER`, 상담 번호·지금 상태·글자 수·첫 줄)을 만들고, 관리자가 대화에서 동의해 `f2r_confirm`해야 위 `/answer`와 같은 서비스로 등록한다. 결과에 바뀐 상태(`statusLabel`)를 다시 읽어 준다. 대시보드 빠른 승인·`f2r_undo` 불가.
- `DELETE /{id}` — `[상담 지우기]`(2026-12-17): 상담과 그 대화(메시지)를 함께 물리 삭제. 관리자 상담 화면에서 원장이 확인 창을 거쳐 직접 누른다(AI 도구로는 열지 않음). 204, 없는 상담 404.
- 400 처리: `IllegalArgumentException`(빈/초과 본문, 조사할 회원 질문 없음) → `{"status":"error","errorMessage"}`.
- 화면 진입: `/newstart/consultations`(공개 셸), `/admin/newstart/consultations`(ROLE_ADMIN).

## /wemade 쟁점·델타 API (2026-10-07)

### ✅ GET /api/wemade/issues
- 목적: 6개 쟁점 정적 원고 제공.
- 인증/권한: 공개 (permitAll). 컨트롤러에서 viewer별 응답 축소.
- Response: `{ viewer: "GUEST"|"MEMBER", version: "2026-10-07", issues: [...] }`
- GUEST: ①② 전체 + ③~⑥은 number/id/question/shortName만.
- MEMBER: 6개 전체 (body, nextCheck, sources 포함).
- 원본: `src/main/resources/wemade/issues.json` (classpath, 앱 기동 시 로딩).

### ✅ /api/wemade/notes — 최근 소식 (2026-12-22)
- `GET /api/wemade/notes`: 로그인 회원. `{ admin, items: [{ id, author, title, body, sourceUrl, date }], drafts: [...] }`. `drafts`는 ADMIN에게만 채운다. 비로그인 401.
- `POST /api/wemade/notes/{id}/publish`: ADMIN만. 초안을 올린다(이미 올린 글이면 그대로).
- `DELETE /api/wemade/notes/{id}`: ADMIN만. 초안·올린 글을 지운다(물리 삭제).
- MCP `wemade_news_draft {authorLabel,title,body,sourceUrl?}`: ADMIN 연결 + `coord:draft`. 초안만 만들며 같은 제목·내용은 새로 만들지 않는다.

### ✅ GET /api/wemade/delta
- 목적: 「오늘 새롭게 알게 된 것」 (최근 48h 변화, 쟁점 매핑, 상위 3건).
- 인증/권한: 공개 (permitAll). 컨트롤러에서 viewer별 응답 축소.
- Response: `{ viewer, items: [{ issueNumber, issueShortName, dateLabel, kindLabel, title, summary, sourceUrl }], hasUpdate }`
- GUEST: 최대 1건. MEMBER: 최대 3건.
- AI 호출 없음. 규칙 기반 매핑 (WemadeDeltaService).
- 변화 없으면 items 빈 배열, hasUpdate=false.


## Easy 원장 권한 API (V1072)

- `GET /api/tutor/easy/businesses`: 로그인 TUTOR의 활성 Academy에 연결된 활성 사업체 목록.
- `GET /api/tutor/easy/workspace/{monthly,transactions,transactions/{txnId},reviews}`: 기존 Workspace 조회를 재사용한다. `businessId`는 선택자이며 권한은 principal → Academy → `academy_easy_business_links` 서버 조회로 판정한다.
- `GET /api/tutor/easy/accounting/{general-ledger,trial-balance,balance-audit,income-statement,balance-sheet}`: 연결된 사업체의 회계 조회만 허용한다.
- `GET /api/tutor/easy/accounting/journal?businessId={id}&from=&to=`: 기존 `easy_journal_entries/lines`를 재사용하는 읽기 전용 복식부기 분개장(거래별 차변·대변·일치 여부). 금액·거래일·원본 수정/삭제 API는 없다. TUTOR는 `requireAllowedBusiness`, ADMIN은 활성 사업체 전체에 접근한다.
- `POST /api/admin/easy/academy-links`, `DELETE /api/admin/easy/academy-links/academies/{academyId}/businesses/{businessId}`: ADMIN만 연결·해제한다.
- 기존 `/api/admin/easy/**` 계약과 권한은 변경하지 않는다. 원장 업로드·수정·승인은 후속 PR 범위다.


## Easy 원장 CSV 장부 API

- `POST /api/tutor/easy/imports?businessId={id}` (multipart `file`): CSV 원문 행을 staging에 보존하고 기존 확정 매핑·분류 규칙으로 계정과목을 제안한다. XLSX와 빈 파일은 거부한다.
- `GET /api/tutor/easy/imports?businessId={id}`, `GET /api/tutor/easy/imports/{batchId}?businessId={id}`: 로그인 원장의 연결 사업체 배치만 조회한다.
- `PUT /api/tutor/easy/imports/{batchId}/rows/{rowId}/account?businessId={id}` body `{"accountId":1}`: READY 행의 추천 계정을 사용자가 확정·수정한다.
- `POST /api/tutor/easy/imports/{batchId}/reclassify?businessId={id}`: 기존 규칙으로 선택 행을 다시 분석한다.
- `POST /api/tutor/easy/imports/{batchId}/confirm?businessId={id}`: 선택 또는 전체 READY 행을 기존 장부·복식분개 엔진에 반영한다.
- `DELETE /api/tutor/easy/imports/{batchId}?businessId={id}`: 미확정 STAGED 배치만 폐기한다.
- 모든 batchId/rowId 조작은 principal → Academy → 연결 사업체 검증 뒤 `batch_id + business_id`로 재조회한다. 클라이언트 businessId는 권한 근거가 아니라 선택자다.
- 일반 CSV·이지샵 등록은 기존 경로를 유지한다. `easy_collection_runs.import_batch_id`로 연결된 수집 배치는 일반 ADMIN/TUTOR 확정·계정 변경·재분류·준비·폐기 경로에서 403이다. 수집 승인 전용 서비스만 서버 승인 행 잠금 아래 APPROVED/COMMIT_FAILED 상태, 요청자 사업체 권한, 승인·실행·연결·배치 사업체 일치를 재검증하여 확정한다. 원문 사업체 마커로 수집 승인 범위 밖 장부에 기록하지 않는다. 외부 금융기관 자동수집과 LLM 호출은 없다.


## Easy 원장 대화형 Agent API (V1073)

- `POST /api/tutor/easy/agent/sessions?businessId={id}`: 로그인 TUTOR의 연결 사업체에 Easy 전용 대화 세션을 만든다.
- `GET /api/tutor/easy/agent/sessions/{sessionId}?businessId={id}`: 본인·해당 사업체의 세션 메시지만 조회한다.
- `POST /api/tutor/easy/agent/sessions/{sessionId}/messages?businessId={id}` body `{"message":"..."}`: MuseSpark는 허용된 의도만 해석하고, 실제 조회는 기존 Easy 서비스가 수행한다.
- `POST /api/tutor/easy/agent/actions/{actionId}/approve?businessId={id}`: 제안 당시 대상과 현재 상태가 동일하고 만료 전일 때만 계정 변경 또는 import 확정을 기존 `EasyTutorImportService`로 적용한다.
- `POST /api/tutor/easy/agent/actions/{actionId}/reject?businessId={id}`: 대기 제안을 거절한다.
- 계정 변경과 장부 반영은 `PROPOSED` 감사 작업을 먼저 만들며 사용자 승인 전에는 실행하지 않는다. 명시적 승인 문구는 현재 세션의 최신 대기 제안 하나에만 적용한다.
- 금액·거래일·원본 CSV·거래 삭제는 Agent 허용 명령이 아니다. 모든 세션·메시지·작업은 principal → Academy → 연결된 활성 EasyBusiness 검증 후 조회한다.

## DesignCraft 출판 API 보강 (`/api/publishing/jobs/{jobId}/**`)

- `GET /info` → `{jobId, pageCount}`: 작업 문서(`job.designcraft`)의 현재 쪽수(`document.inspect`). 작업이 `RUNNING`/`DONE`일 때만(그 외 `409`). 편집기가 폴링 없이 쪽수를 알기 위한 용도.
- `POST /manuscript` (multipart `manuscript`; md/txt/docx/rtf, 최대 10MB) → `{jobId, applied, snapshotId, pageCount, fileName}`: 원고를 첨부하고 반입 전 스냅샷을 만든 뒤 한 번의 CLI script로 `file.place(autoflow)` → 전체 선택 → `ko-body` 적용을 실행하고 정본에 저장한다.
- `POST /commands`는 정본에 저장된다(`script - --in job.designcraft --save TMP` 후 원자적 교체, 실패 시 정본 불변). `GET /pages/{n}/png|thumb`의 `n`은 1-based이며 CLI에는 0-based로 변환해 전달한다.
- `preflight`·`export`·Markdown 스타일 적용·조회는 모두 **현재 작업 문서**(`job.designcraft`)를 `--in`으로 지정해 실행한다. 작업 문서가 없으면 CLI 기본 샘플로 대체하지 않고 `409`로 실패한다. 문서를 바꾸는 명령(편집·반입·Markdown 스타일)은 한 script로 실행해 저장하고 실패 시 정본을 유지한다.
- `POST /commands`의 `style.paragraph.apply`/`style.character.apply`는 `{page, style}`(1-based 쪽)을 받으면 그 쪽의 텍스트 프레임을 `selection.set`으로 선택한 뒤 `{name}`으로 적용한다(CLI 요구 형태; 프레임에 이어진 글 전체에 적용). 텍스트 프레임이 없는 쪽은 `400`. `{name}`만 있는 형태(AI 계획)는 그대로 실행한다.
- `POST /manuscript` 응답에 `styledHeadings`(Markdown 제목·인용 스타일 적용 건수)가 있고, 반입 후 원고 스토리를 주 텍스트 프레임(Smart Text Reflow)으로 지정해 분량 변화에도 페이지가 자동 조정된다.

## TESTPREP 접근 정책 (`/testprep`)

- `GET /testprep`: **비회원 공개** 첫 페이지(서비스 소개). 로그인 화면으로 자동 이동하지 않는다.
- `GET /testprep/{practice,vocab,guide,ibt-info,run,review,scores,learning,sat,toeic}`: STUDENT/TUTOR/ADMIN 전용 SSR. 비회원 브라우저 요청은 `302 /testprep?login=required&returnUrl=<원래 경로>`로 보내 첫 페이지에서 로그인 안내를 띄운다.
- `GET /testprep/guide`: 영역별 문제 유형과 TestPrep 채점 기준 안내(정적 화면, DB 조회 없음). 설명문은 TestPrep 자체 작성 문장이며 ETS 채점표 원문을 싣지 않는다.
- `GET /testprep/ibt-info`: 2026 개편 TOEFL iBT 정보(시험 구성·점수 체계·성적 발표·접수·환불·신분증·한국 시험 일정·2026 응시 후기 출제 경향). 정적 화면, DB 조회 없음. ETS 공식 안내와 고우해커스 공지를 TestPrep 문장으로 요약하고 출처 링크를 단다(시험 문항·후기 원문 미수록). 메뉴 「iBT Info」, 학습 허브 iBT 「함께 보기」에서 연다.
- `/api/testprep/**`(시험 목록·응시·답안·제출·성적·오답·학습 이력): 인증 필수, 비회원은 `401`. 화면 숨김과 무관하게 서버가 검증한다.
- 로그인: 기존 네이버 로그인(`/oauth2/authorization/naver`) 재사용. 클릭 시 `oauth_return_url` 쿠키(내부 `/testprep` 경로만)를 저장해 로그인 후 이용하려던 화면으로 복귀한다. 네이버 자기가입 회원의 role은 STUDENT라 TESTPREP을 이용할 수 있다.

### Digital SAT 연습 (`/testprep/sat`) — 설계 [docs/design/testprep-digital-sat.md](design/testprep-digital-sat.md)

- **토플 말하기·쓰기 AI 채점(2026-12-27)**: 토플 세트(`kind=PRACTICE`)를 제출하거나 해설을 열면 답한 `WRITE_EMAIL`·`WRITE_DISCUSSION`·`SPEAK_REPEAT`·`SPEAK_INTERVIEW` 문항을 뒤에서 한 번만 채점한다. `GET …/attempts/{id}/review`(회원 `/api/testprep`, 학생 앱 `/api/naesintest/app`, 선생님 응시 기록 `…/exam-results/{resultId}/review`)의 문항에 `ai {status PENDING|DONE|FAILED, score 0~5, heard, why, good[], fix[{from,to,why}], next}`가 붙는다(답이 없거나 다른 시험이면 필드 없음). 영역의 답이 모두 채점되면 그 영역과 종합 밴드를 다시 계산한다((자동 채점 정답 수 + AI 점수) ÷ (자동 문항 수 + 5 × 말하기·쓰기 문항 수)). 실패하면 1분 뒤 다시 열 때 다시 채점하고 모두 세 번까지. 점수는 ETS 공개 채점표를 참고한 예상 점수이며 공식 점수가 아니다.
- `POST /api/testprep/attempts/{attemptId}/rewrite/{questionId}` · `POST /api/naesintest/app/attempts/{attemptId}/rewrite/{questionId}` `{text}`(6,000자까지): 내 응시의 쓰기 답안을 고쳐 다시 낸 점수와 첨삭(`ai`와 같은 모양). 저장된 점수·밴드는 바꾸지 않는다. 쓰기 문항이 아니면 404, 빈 글·긴 글 400, AI 꺼짐 503, 채점 실패 502.
- `GET /api/naesintest/app/open-exams`: 학생이 배정 없이 골라 푸는 토플(`PRACTICE`)·SAT 세트와 내 마지막 결과 `[{examCode, kind, title, subtitle, questionCount, timeLimitSec, state NEW|IN_PROGRESS|DONE, attemptId, band, score, submittedAt}]`. 화면 `/naesintest/app/global`. `POST /api/naesintest/app/attempts`는 이 두 종류를 배정 없이도 시작한다(그 밖의 시험은 지금처럼 배정이 있어야 한다).
- **토플·SAT·토익 값(2026-12-27)**: `open-exams`에 토익(`TOEIC`)과 `price`(새로 시작할 때 드는 포인트, 무료이거나 산 세트면 0)가 붙는다. F2R 재원생(`buildit.student-codi.free-academy-ids`)은 무료, 다른 학원 학생·개인 회원은 세트마다 한 번: 토플 실전 6,000 · SAT 49문항 3,000 · SAT 실전 길이 6,000 · 토익 실전 6,000 · 토익 읽기 3,000, 짧은 세트와 토익 10문제 연습 0. `correct`는 마지막 응시에서 맞힌 개수. `POST /api/naesintest/app/attempts` `{examCode, price}`는 화면에서 본 값이 다르면 409, 포인트가 모자라거나 회원이 아니면 402. 선생님이 배정한 시험은 값을 받지 않는다.
- `GET /api/naesintest/app/points` · `GET /api/testprep/points`: `{rewrite, points}` — 쓰기를 고쳐 다시 채점받는 값(무료면 0)과 남은 포인트(무료면 null). `rewrite` 요청에 `price`를 함께 보내며, 점수를 받은 뒤에만 200포인트를 쓴다.
- `GET /testprep/sat`(SAT·AP 첫 화면: 세트 목록과 시험 정보): 누구나(2026-12-29). 비회원에게는 세트 대신 로그인 단추가 보인다.
- `GET /testprep/sat/start`(「처음부터」: 단계 찾기 15문항, 1단계 24차시, 중1 수학 용어 70개): 누구나. 문항은 정적 파일 `/js/testprep_start_data.js`에 있고 채점은 화면이 한다.
- `GET /api/testprep/start-record`: 내 「처음부터」 기록 JSON(없으면 `{}`). 비회원은 `401`이고 화면이 이 기기에만 저장했다가 로그인하면 옮긴다. `{level, levelUp, done:{차시:{right, at, seen, up}}}` — `level` 1~3은 시작할 단계, 4는 3단계까지 넘음. 시각은 밀리초.
- `PUT /api/testprep/start-record`: 같은 모양을 저장(`204`). JSON 객체가 아니거나 10,000자를 넘으면 `400`. 화면이 저장 직전에 서버 기록을 읽어 차시마다 나중 것(`up`)을 남긴다.
- `GET /testprep/sat/run?attempt={id}`(시험 화면): 위 하위 화면과 같은 권한(STUDENT/TUTOR/ADMIN, 비회원은 `302 /testprep?login=required&returnUrl=…`). 새 API는 없고 기존 `/api/testprep/**`를 `kind=SAT`로 쓴다.
- `GET /api/testprep/exams?kind=SAT`: SAT 세트 목록. 응시 화면 주소는 `kind`로 정한다(`SAT` → `/testprep/sat/run`, 그 밖 → `/testprep/run`).
- SAT 문항: `section` = `RW`/`MATH`, `taskType` = `SAT_RW_MC`/`SAT_MATH_MC`/`SAT_MATH_SPR`. 주관식(`SAT_MATH_SPR`)은 허용 답(`answer_key`, `|` 구분)과 문자열이 같거나 분수·소수 값이 같으면 정답(입력 6자 초과는 오답).
- 제출·복습·이력 응답 추가 필드(기존 필드 유지):
  - `sections[].scaled`: SAT 영역 추정 점수 200~800(`200 + round(정답비율×60)×10`). SAT이 아니면 `null`. SAT은 `band`/`overallBand`가 `null`.
  - `Scorecard.kind`, `Scorecard.totalScaled`, `ReviewView.totalScaled`, `AttemptSummary.totalScaled`: SAT 합계 400~1600(영역 점수가 없으면 `null`).
  - 오답만 다시 풀기(응시 시작 때 `questionIds`를 보낸 부분 응시)는 SAT도 추정 점수를 내지 않는다(TOEIC과 같다): `sections[].scaled`·`scaleMax`, `totalScaled`·`totalMax`가 모두 `null`이고 `correct`·`autoCount`·`accuracy`만 채운다.
  - `AttemptSummary.correctCount`, `AttemptSummary.autoCount`(`GET /api/testprep/attempts`, 모든 종류): 영역별 맞힌 문항 수·자동 채점 문항 수의 합계. 제출 전(채점 기록 없음)에는 `null`. 내 점수 화면이 SAT 부분 응시에 `3 / 3 correct`로 쓴다(필드 추가, 기존 필드는 그대로).
  - `bandDisclaimer`: SAT은 `F2R internal score estimate — not an official College Board SAT score.`, 그 밖은 기존 ETS 문구.
  - `questions[].koHelpJson`(응시), `items[].koHelpJson`(복습): 해설란 JSON 문자열 `{translation, vocab, solution, strategy}` 또는 `null`. SAT·AP 실전(`TP-SAT-FULL-NN`, `TP-AP-과목-NN`)은 1~2회만 응시 응답에 담고 3회부터는 `null`이다. 복습 응답에는 모든 회차가 담긴다.
  - `tp_exams.time_limit_sec`은 서버 마감일 뿐이고, SAT 모듈 시간·쉬는 시간·해설 정지는 화면이 관리한다(서버 마감 뒤 제출은 기존처럼 `overtime`).

### AP 영어(언어와 작문) 실전 (`kind=AP`) — 설계 [docs/design/testprep-digital-sat.md](design/testprep-digital-sat.md) 11절

- 새 주소 없음. `GET /api/testprep/exams?kind=AP`로 목록을 받고 시험·해설은 토플과 같은 `/testprep/run`, `/testprep/review`를 쓴다. 목록은 `/testprep/sat`의 「AP」 칸과 학생 앱 「SAT · AP」 탭에 나온다(세트가 없으면 칸도 없다).
- 문항: `section` = `MC`(객관식 45)/`ESSAY`(에세이 3), `taskType` = `AP_LANG_READING`·`AP_LANG_WRITING`·`AP_LANG_SYNTHESIS`·`AP_LANG_RHETORICAL`·`AP_LANG_ARGUMENT`.
- 에세이는 토플 쓰기와 같은 `ai` 필드로 채점 결과가 온다. AP는 `score` 0~6(논지 0~1 + 근거와 설명 0~4 + 깊이 0~1)이고 `why` 앞에 세 항목 점수가 적힌다. `rewrite`도 같다.
- `totalScaled`/`totalMax`: 100점 추정(객관식 45 + 에세이 55). 에세이 채점이 끝나기 전에는 `null`. 1~5등급은 내지 않는다(`bandDisclaimer`에 공식 점수가 아님을 적는다).
- AP 미시·거시경제(`TP-AP-MICRO-NN`·`TP-AP-MACRO-NN`, 7,800초): `MC` 60(`AP_MICRO_MC`·`AP_MACRO_MC`, 보기 5개) + `ESSAY` 3(`AP_MICRO_FRQ`·`AP_MACRO_FRQ`). 100점 추정은 객관식 67 + 서술형 33.
- AP 미적분(`TP-AP-CALCAB-NN`·`TP-AP-CALCBC-NN`, 11,400초): `MC` 42(`AP_CALCAB_MC`·`AP_CALCBC_MC`, 보기 4개) + `ESSAY` 6(`AP_CALCAB_FRQ`·`AP_CALCBC_FRQ`, 9점씩). 100점 추정은 객관식 50 + 서술형 50. 서술형 답과 채점은 경제와 같다.
- AP 통계·심리학·화학·물리 1(`TP-AP-STAT-NN`·`TP-AP-PSYCH-NN`·`TP-AP-CHEM-NN`·`TP-AP-PHYS1-NN`): `taskType`은 `AP_<과목>_MC`(보기 4개)·`AP_<과목>_FRQ`. 객관식+서술형 문항 수와 시간은 통계 42+4(10,800초), 심리학 75+2(9,600초), 화학 60+7(11,700초), 물리 1 42+4(10,800초). 100점 추정은 객관식 50 + 서술형 50(심리학은 67 + 33). 서술형 답과 채점은 경제와 같다.
- 서술형(`AP_*_FRQ`) 답: 글과 그림을 담은 JSON 글자 `{"frq":1,"text":"…","images":["data:image/png;base64,…"],"boards":[…]}`. 그림은 png·jpeg 6장까지, 답 하나 4,000,000자까지(글만이면 20,000자까지). `ai.points` = 항목별 `[{part, got(0·1), why}]`, `ai.score` = 맞은 항목 수, 만점 = 항목 수. `rewrite`는 없다.
- 값: 객관식 45문항이 있는 회차 6,000포인트(첫 회는 회원에게 열려 있음).

### TOEIC 연습 (`/testprep/toeic`) — 설계 [docs/design/testprep-toeic.md](design/testprep-toeic.md)

- `GET /testprep/toeic`(세트 목록): 위 하위 화면과 같은 권한(STUDENT/TUTOR/ADMIN, 비회원은 `302 /testprep?login=required&returnUrl=…`). 새 API·새 시험 화면은 없고 기존 `/api/testprep/**`를 `kind=TOEIC`으로, 시험 화면은 기존 `/testprep/run`을 쓴다.
- `GET /api/testprep/exams?kind=TOEIC`: TOEIC 세트 목록(`TP-TOEIC-FULL-01`, `TP-TOEIC-RC-01`~`TP-TOEIC-RC-06`, 듣기 `TP-TOEIC-LC-01`, 10문제 연습 `TP-TOEIC-DRILL-01`~`11` — 연습은 추정 점수 `scaled`가 null).
- TOEIC 문항: `section` = `LISTENING`/`READING`, `taskType` = `TOEIC_P2`~`TOEIC_P7`, `orderNo` = 실제 TOEIC 문항 번호(7~200). 듣기는 `audioMode='TTS'`(화면이 `bodyText` 대본을 브라우저 음성으로 읽음), Part 2는 `choices`가 빈 문자열 3개(응답은 대본에만 있음). 듣기는 `koHelpJson`에 대본 해석·어휘(`{translation, vocab}`)가 있고 복습 화면만 보여 준다. 읽기는 `null`. 해설은 `explanation`(한국어).
  - 응답 모양은 그대로이고 화면이 `bodyText`를 읽는 방식만 더했다(2026-11-22): `taskType`에 `TOEIC_P1`(사진 묘사, `orderNo` 1~6, `choices` 빈 문자열 4개)을 쓸 수 있다. `bodyText`의 `[[show]]` 줄 뒤는 듣기 문항에서도 화면에 보여 주고 앞만 읽는다. `|`로 시작하는 줄은 표, `[[img:/testprep/img/<파일>.svg|webp|png]]` 한 줄은 그림(정적 파일 `GET /testprep/img/**`, `/testprep/**` 규칙대로 로그인 필요). 이웃한 문항의 `bodyText`가 완전히 같으면 응시·복습 화면이 한 묶음으로 보여 준다(iBT 포함). TOEIC 듣기는 화면에서 묶음당 한 번만 재생한다(브라우저 `sessionStorage`, 서버 기록 없음).
- 제출·복습·이력 응답(기존 필드 그대로):
  - `sections[].scaled`: TOEIC 영역 추정 점수 5~495(`5 + round(정답비율×98)×5`), `sections[].scaleMax` = 495. `band`/`overallBand`는 `null`.
  - `totalScaled` / `totalMax`: 영역 합계와 만점(1회분 990, 독해 세트 495).
  - `sections[]` 순서: 듣기(`LISTENING`) → 읽기(`READING`).
  - 오답만 다시 풀기(응시 시작 때 `questionIds`를 보낸 부분 응시)는 추정 점수를 내지 않는다: `sections[].scaled`·`scaleMax`, `totalScaled`·`totalMax`가 모두 `null`이고 `correct`·`autoCount`·`accuracy`만 채운다.
- `GET /api/testprep/learning`의 `wrongItems[].orderNo`: 문항 번호(`tp_questions.order_no`). 내 학습 화면은 TOEIC 문항에만 `No. 131`처럼 붙인다. 모든 종류의 오답에 값이 들어간다(필드 추가, 기존 필드는 그대로).
  - `bandDisclaimer`: `F2R internal score estimate — not an official ETS TOEIC score.`
- `tp_exams.time_limit_sec`: 1회분 7200초, 독해 세트 4500초. 시간이 끝나면 화면이 자동 제출한다(기존 iBT 화면 동작).

### 내신 실전 연습 (`/naesintest`) — 설계 [docs/design/naesintest.md](design/naesintest.md)

- `GET /naesintest`: 공개. 학교 고르기(압구정중2·신구중2·압구정중1, 학교별 올라온 회차 수)와 서비스 안내(특징·이용 방법·화면 미리보기·이용 대상·자주 묻는 질문). `?login=required&returnUrl=/naesintest…`이면 로그인 안내를 띄운다.
- `GET /naesintest/school/{slug}`: 공개. 학교별 회차 목록(서버 렌더, 시험 코드 앞부분으로 고름: `apgujeong-m2`=`TP-NAESIN-APM2-`, `singu-m2`=`TP-NAESIN-SGM2-`, `apgujeong-m1`=`TP-NAESIN-APM1-`, `deokmyeong-m2`=`TP-NAESIN-DMM2-`(2026-11-23 추가, Lesson 5~7)). 회차가 없으면 준비 중 안내, 없는 학교는 404.
- 타과목 디지털 모의고사(시험 코드 머리 `TP-NAESIN-KOR-`/`MATH-`/`SOC-`/`SCI-`)는 로그인한 회원 누구나 전 회차를 풀고, 그림 폴더 이름이 `kor-`/`math-`/`soc-`/`sci-`로 시작하는 문항 그림도 회차와 상관없이 본다(2026-11-22).
- 이용 범위: 로그인 일반 회원은 학교마다 1회(시험 코드 끝 `-R01`)만, 관리자(ADMIN)와 압구정에듀홀릭 재원생은 전 회차. 재원생 = 출결 학생부(`easy_students`) 재원(ENROLLED) 학생과 회원 이름이 같거나 회원 휴대전화가 학생·학부모 번호와 같은 회원. `POST /api/testprep/attempts`로 그 밖의 내신 회차를 시작하면 `403`, 2회부터의 문항 그림(`/naesin/{세트}/rNN/…`, NN≠01)도 `403`. 예외(2026-12-11): 원장이 지정한 응시 기록 열람자(`student_exam_viewers`, 해제 안 됨)는 지정된 학원의 응시 기록(`student_exam_results.exam_code`)에 있는 시험 문항이 쓰는 그림만 받는다(틀린 문항 함께 점검 화면). 그 밖의 그림은 그대로 `403`.
- `GET /api/naesintest/access`: 로그인 필요. `{full: boolean, message}` — full=false면 1회만.
- `GET /naesintest/run?attempt={id}`(시험 화면), `GET /naesintest/review?attempt={id}`(채점·복습 화면): STUDENT/TUTOR/ADMIN. 비회원 브라우저 요청은 `302 /naesintest?login=required&returnUrl=…`.
- `GET /naesin/**`(문항 그림): STUDENT/TUTOR/ADMIN, 비회원은 `401`.
- 문항 종류: `taskType='NAESIN_MC5'`(답 하나, `answerText`=`A`~`E`), `taskType='NAESIN_MC5_MULTI'`("모두 고르면", `answerText`=`B,D`처럼 쉼표로 이음, 고른 묶음이 정답 묶음과 순서 무관하게 같아야 정답). 응시 화면(`questions[].taskType`)으로 구분한다.
- 새 API는 없고 `/api/testprep/**`를 `kind=NAESIN`으로 쓴다. 시험 화면은 풀이 중 해설(`koHelpJson`)이 없고, 시간은 화면이 문항당 30초로 정한다(서버 마감 7200초).
- 제출·복습·이력 응답 추가 필드(기존 필드 유지):
  - `sections[].scaleMax`: `scaled`의 만점(SAT 800, 내신은 배점 합계). TOEFL·이전 기록은 `null`. 내신의 `scaled`는 맞힌 배점 합.
  - `Scorecard.totalMax`, `ReviewView.totalMax`, `AttemptSummary.totalMax`: 만점 합계(SAT 1600, 내신 배점 합계). 만점이 없는 섹션이 있으면 `null`.
  - `items[].points`(복습): 문항 배점 또는 `null`.
  - `bandDisclaimer`: 내신은 `F2R 예상문제 연습 점수입니다. 실제 학교 시험 점수가 아닙니다.`

### 예비고1 디지털 수능 영어 모의고사 (`/naesintest/pre-high`)

- `GET /naesintest/pre-high`는 공개 1~7부 선택 화면을 반환한다. `part=1`은 기출·어휘 회차, `part=2`는 실전 독해 회차, `part=3`은 어법 단원·마무리 종합 목록, `part=4`는 수능 대비 어휘 50회 목록을 표시한다. `GET /naesintest/pre-high/{round}`는 로그인한 STUDENT/TUTOR/ADMIN이 연다.
- `POST /api/naesintest/pre-high/{round}`에는 같은 출처의 `{action, attempt?, number?, choice?, untimed?}`를 보낸다. `start`는 해당 브라우저 세션에서 회차를 시작하거나 기존 진행 상태를 되돌려 준다. `read-answer`, `reading-done`, `words-start`, `word-answer`, `state`, `restart`는 서버가 반환한 응시 ID가 필요하다.
- 독해 제한은 총 540초이며 어휘는 각 문항마다 새로 5초를 부여한다. 진행 중 `remainingMillis`는 현재 영역 또는 어휘 문항에서 남은 시간이다. `elapsedMillis`는 끝난 독해와 어휘 문항의 실제 풀이 시간을 합산하며, 어휘 시작 전 대기 시간은 제외한다. `REVIEW` 상태에서만 정답과 해설을 반환한다. 응시나 결과는 브라우저 세션에 귀속된다. 독해 결과의 선택 필드 `marks`는 `part`(`question` 또는 `passage`), `kind`(`evidence` 또는 `answer`), 이미지의 가로·세로를 10,000으로 나눈 좌표 `x, y, width, height`를 담는다.
- **2026-12-17 제한 시간 완화·타이머 없이 풀기**: 1부 독해 810초(13분 30초)·어휘 8초, 2부 위 값, 3부 어법 30초, 4부 8초/15초(1~4부는 처음의 1.5배), 5부 독해 702초(11분 42초)·어휘 7초, 6부 50분·어휘 7초, 7부 7초/13초(고2는 1.3배 올림). 값은 `PreHighTimeLimits` 한곳에서 정하고 재원생 앱 배정 시험의 제한 시간도 같은 값으로 계산한다. 1~7부 응시 API(`{round}`·`part2`·`part5`·`part6`·`grammar/{exam}`·`part4`·`part7`)의 `start`에 `untimed: true`를 보내면 시간이 지나도 넘어가지 않는 응시를 연다. 이때 응답 `untimed`는 true, `remainingMillis`는 0이고(독해·어법은 `elapsedMillis`에 진행 중 걸린 시간 포함), 진행 중인 응시와 방식이 다르면 새 응시를 연다. `restart`는 하던 방식을 그대로 잇는다. 독해 응답에는 어휘 문항당 시간 `wordSeconds`도 담긴다. 화면에는 「시험 시작 / 이어 풀기」 옆에 「타이머 없이 풀기」 버튼이 있다.
- `GET /api/naesintest/pre-high/{round}/image/{number}/{part}`는 응시 중인 사용자에게 독해 문항(`question`) 또는 공통 지문(`passage`) WebP를 반환한다.
- `GET /api/admin/pre-high-english/{series}/{round}/{kind}/{number}.pdf`는 관리자용 단일 문항 문제지를 `application/pdf` 첨부로 반환한다. `series`는 1부 `rounds`, 2부 `part2`, 5부 `part5` 또는 6부 `part6`이고, `kind`는 `reading` 또는 `vocabulary`다. 2부·6부 독해 번호는 18~45다. 독해의 공통 지문은 PDF 첫 페이지에 포함된다.
- **2부 고1 실전 독해 모의고사(22회)**: `GET /naesintest/pre-high/part2/{round}`(로그인, 응시 화면), `POST /api/naesintest/pre-high/part2/{round}`(1부와 같은 action), `GET /api/naesintest/pre-high/part2/{round}/image/{number}/{part}`(응시 중 문항·공통 지문 WebP), `GET /api/admin/pre-high-english/part2/{round}/paper.pdf`(**ADMIN 전용**, 전체 문제지 PDF 내려받기, `Content-Disposition: attachment`, 그 밖에는 403). 독해 18~45번 28문항 4050초(67분 30초), 이어서 어휘 50문항(문항당 8초). `number`는 1~28(화면은 18~45로 표시). 자료는 웹 루트 밖 classpath `prehigh-part2/rNN/`(round.json·문항 그림·paper.pdf)에서 읽는다. 2부 결과의 `marks`는 공통 지문(`passage`)에도 `answer`(밑줄 낱말 정답 표시)를 둘 수 있다.
- **6부 고2 실전 독해 모의고사(20회)**: 2부와 같은 계약에 `part2`만 `part6`으로 바꾼다. `GET /naesintest/pre-high?part=6`(공개 회차 목록), `GET /naesintest/pre-high/part6/{round}`(로그인, 응시 화면), `POST /api/naesintest/pre-high/part6/{round}`(같은 action), `GET /api/naesintest/pre-high/part6/{round}/image/{number}/{part}`, `GET /api/admin/pre-high-english/part6/{round}/paper.pdf`(**ADMIN 전용**, 그 밖에는 403). 독해 18~45번 28문항 3000초(50분) + 어휘 50문항(문항당 7초), `number`는 1~28. 실리지 않은 회차는 404. 자료는 classpath `prehigh-part6/rNN/`에서 읽고, 응시 상태는 2부와 따로(세션 키 `pre-high-6:`) 둔다. 새 표·마이그레이션은 없다.
- `POST /api/admin/pre-high-english/rounds`는 ADMIN 전용이며 같은 출처의 JSON(최대 32 MiB)을 받아 35회 자료 전체를 검증한 후 한 번에 등록한다. 기존 25회 묶음도 읽을 수 있다. 웹 루트 밖의 `app.pre-high-english.dir`에 저장한다. 기본 저장 경로는 실행 계정 홈의 `pre-high-english`다.
- `GET /naesintest/pre-high/grammar/{exam}`는 로그인한 학생·강사·관리자가 여는 20문항 시험이다. `{exam}`은 단원과 부를 잇는 `1-1`~`10-2` 또는 마무리 종합 `final-1`~`final-10`이다. 기존 단원 숫자 경로는 해당 단원의 1부로 이동한다.
- `POST /api/naesintest/pre-high/grammar/{exam}`는 같은 출처에서 `{action, attempt?, number?, choice?}`를 받는다. 동작은 `start`, `state`, `answer`, `restart`다. `start` 외에는 응시 ID가 필요하며 `answer`에는 현재 문항 번호와 1~5의 선택지를 보낸다. 문항당 제한 시간은 30초다. 응시 중에는 현재 문항만 반환한다. 채점 후 정답·해설·최종 답안을 반환하며 `restart`로 다시 응시할 수 있다. 예전 단원 숫자 API는 40문항 응시 세션과의 호환을 위해 유지한다.
- `GET /api/admin/pre-high-english/grammar/{exam}/questions/{number}/pdf`는 ADMIN 전용이다. 해당 시험의 문항 번호와 발문, 본문, 5개 선택지를 A4 PDF로 내려 준다.
- **4부 고1 수능 대비 어휘 모의고사(50회)**. `GET /naesintest/pre-high/part4/{round}`는 로그인 후 1~50회 응시 화면을 표시한다. `POST /api/naesintest/pre-high/part4/{round}`는 같은 출처에서 `{action, attempt?, number?, choice?}`를 받는다. `start`로 시작하거나 이어 풀고, 이후에는 응시 ID와 함께 `answer`, `state`, `restart`를 보낸다. 현재 문항 번호와 1~5의 선택지를 보낸 답만 기한 내에 채점한다. 1~30번은 뜻 고르기 각 8초, 31~50번은 문장 빈칸 각 15초다. 답을 선택하면 즉시 다음 문항으로 넘어간다. 시간 초과 시 미응답으로 기록된다. 응시 중에는 현재 문항만 내려 주며 완료 후에 100점 만점 점수와 정답, 뜻, 완성 문장, 번역을 반환한다.
- **7부 고2 어휘 모의고사(40회)**. 화면 경로는 `/naesintest/pre-high/part7/{round}`, 응시 API는 `POST /api/naesintest/pre-high/part7/{round}`이다. 1~30번은 각 7초, 31~50번은 각 13초다. `answer`로 답을 고르면 그 자리에서 제출되어 다음 문항이 열린다. 마지막 답을 고르면 채점 결과를 반환한다. 제한시간 안에 답을 고르지 않으면 미응답으로 넘어간다. 완료 후 점수·뜻·완성 문장과 번역이 제공된다. 4부 응시 기록과 별개로 관리한다.
- **채점 결과 틀린 문항 칩·문항 상세(1~7부, 2026-12-12)**: 새 엔드포인트는 없다. 결과 화면은 맨 위에 틀린 문항 번호 칩(오답은 번호마다, 무응답은 연속 번호를 묶어 예: 41–45)을 두고, 칩을 누르면 그 문항 카드(지문·문항 그림 또는 글 보기, 내 답 ✘ 빨강·정답 ✔ 초록, 해설)로 이동한다. 이동·이전/다음 틀린 문항·전체 문항/틀린 문항만·`?q=문항번호` 이동은 새 응시 기록과 같은 `exam_check.js`를 쓰고(`pre_high_review.js`가 카드 조각을 만든다), 해설이 없는 문항은 「해설 준비 중」을 보인다. 응답 변경: 1·2·5·6부 `wordResults[]`에 어휘 보기 `choices`(5개)를 더했다(`readingResults[].choices`는 `null`, 독해 보기는 그림). 응시는 그대로 브라우저 세션의 내 응시만 쓴다. 해설 빠진 문항 세기: `python3 scripts/prehigh/missing_explanations.py`(→ `docs/temp/csat-missing-explanations.md`, 1·5부는 서버 자료를 `--part1`·`--part5`로 준다).
- **어휘 오답 해설·독해 보기별 오답 이유(1~7부, 2026-12-15)**: 새 엔드포인트는 없다. 응답 변경: 1·2·5·6부 응시 상태의 `wordResults[].explanation`(문자열, 없으면 `null`)과 4·7부 어휘 응시 상태의 `results[].completed`·`results[].explanation`을 더했다. 해설은 `「단어 = 뜻」 + [오답 분석] + 보기마다 「① 보기: 그 뜻을 가진 단어의 뜻입니다」` 꼴이고(빈칸 문항은 완성 문장·해석과 보기별로 빈칸에 맞지 않는 이유), 4·7부 어휘 은행과 2·6부 회차 어휘로 만든 사전(`PreHighWordGloss`)에서 서버가 붙인다. 재원생 앱 예비고1 시험(`PreHighAppExams`)도 같은 해설을 저장한다. 이미 만든 회차는 앱 기동(배포) 뒤 한 번 `refreshAllExplanations`가 해설 칸만 지금 자료로 맞춘다(원장 승인 2026-12-15 · 문항 수와 정답이 모두 같은 회차만, 문항·보기·정답·응시 기록은 그대로, 같으면 바꾸지 않음). 해설 빠진 문항 세기 스크립트는 독해 오답 보기마다 「왜 틀렸나」 줄이 있는지도 센다(`독해 오답 이유(②④)`, 화면의 `EC.whyWrongLine`과 같은 규칙).
- **1·5부 독해 해설 [어휘] 줄(2026-12-18)**: 새 엔드포인트는 없다. 응답 변경: 1·5부 독해 해설(`readingResults[].explanation`, 오답 노트·재원생 앱 포함) 끝에 `[어휘] word 뜻 · …` 줄을 서버가 붙인다. 해설 속 영어 낱말(6글자 이상, -s·-ed·-ing 등 끝을 뗀 꼴 포함) 가운데 `PreHighWordGloss` 사전에 있는 것만 나온 순서대로 8개까지, 뜻은 사전 뜻 2개까지. 이미 `[어휘]` 줄이 있거나 맞는 낱말이 없으면 그대로다. 서버에 올린 자료 파일(`rounds.json`·`part5-revised.json`)은 바꾸지 않고, `PreHighEnglishStore`가 읽은 회차의 사본에만 붙인다(새 자료를 올리면 다시 만든다).
- **1·5부 독해 [어휘] 줄 — 사람이 고른 줄·관리자 점검(2026-12-19)**: `GET /api/admin/pre-high-english/rounds/explanations`(1부)·`GET /api/admin/pre-high-english/part5/explanations`(5부), ADMIN. 응답 `[{round, item, explanation, served}]` — `explanation`은 올린 자료 원문, `served`는 학생에게 보이는 해설([어휘] 줄 포함). 그림은 주지 않는다. MCP 읽기 목록(read-policy)에 넣었다. `src/main/resources/pre-high-english/reading-vocabulary.json`(키 `부-회-문항`, 예 `1-1-1`, 값은 `[어휘] ` 뒤 글)에 줄이 있으면 사전 줄 대신 그 줄을 쓰고, 빈 글이면 줄을 붙이지 않는다.
- **처음 보기 = 틀린 문항만(1~7부 공통, 2026-12-12)**: 결과 화면은 「틀린 문항만」을 눌러 둔 채 열린다(틀린 문항이 없으면 전체). 「전체 문항」으로 바꿀 수 있다.
- **예비고1 응시 기록 → 새 응시 기록 (2026-12-12, V1224)**: 학원에 연결된 학생 회원(`enrolled_signup_approvals.used_by` = 로그인 회원, `used_at` 있음, 재원생 ENROLLED, 사업체 active)이 1~7부 회차를 **다 풀면**(결과가 처음 보일 때) `student_exam_results`에 한 줄 남는다. 응시 API 응답은 그대로다. 비회원·연결 안 된 회원·학생 앱 코드 로그인은 기록하지 않는다(브라우저 세션만). 같은 응시 ID(`attempt_key`)는 한 번만 기록한다(결과 새로 고침·동시 요청에도 한 줄). 시험 코드 `prehigh:p{부}:r{회}`(3부 어법은 `prehigh:p3:{exam}`, 예 `prehigh:p3:1-1`), 제목 「예비고1 영어 N부 · …」, 점수 = 맞힌 수 / 전체(4·7부는 ×2, 100점 만점). 기록에 실패해도 학생 화면은 그대로다(로그만).
  - 원장·지정 강사는 기존 `/dashboard/exam-results`와 `/api/exam-results`(목록·`/review`·`/checks`·`PUT /checks/{questionId}`)를 그대로 쓴다. 해설은 `answer_sheet`(문항별 내 답·정답)와 현재 문항 자료로 다시 만든 `ReviewView`(kind `NAESIN`, 문항 번호 1..N 순서, 독해는 문항·지문 그림을 `images`에 담는다)다. 자료가 없어진 문항은 「문항 자료를 찾을 수 없습니다.」. 무응답은 오답과 따로(이유 「내 답 없음 · 정답 ④」 → 무응답 칩·이유 BLANK).
  - 학생(로그인 회원, 자기 기록만 — 다른 사람·없는 기록은 404): `GET /api/naesintest/pre-high/records` → `[{resultId, examCode, examTitle, attemptNo, submittedAt, durationSec, score, maxScore, totalCount, correctCount, wrongCount}]`(최근 순), `GET /api/naesintest/pre-high/records/{resultId}/review` → `ReviewView`, `GET /api/naesintest/pre-high/records/{resultId}/checks` → 선생님 점검(읽기 전용 `StudentNote[]`). 모두 `Cache-Control: no-store`. 화면 `GET /naesintest/pre-high/records/{resultId}?q=문항번호`(내신 해설 화면, 다시 풀기 없음, 돌아가기 `/naesintest/pre-high`). 첫 화면 `/naesintest/pre-high`는 로그인했고 기록이 있으면 「내 응시 기록」 목록을 보인다.
  - 학생 앱 첫 화면의 「내 기록」(`/api/naesintest/app/me`)에는 예비고1 기록을 넣지 않는다.

## 프로그램 공개 첫 화면 + 네이버 로그인 공통 진입 (`program` 패키지)

신규 프로그램은 대표 URL을 비회원에게 공개(200)하고, 기능을 시작할 때 네이버 로그인을 요청한다. 등록은 `program/Program.java` enum 한 곳이다(현재: DesignCraft).

- `GET /auth/naver/start?returnUrl=<내부 경로>[&role=tutor]`: 공개. `role=tutor`(회원가입 화면 「강사」 탭의 네이버 간편 가입, 2026-11-17)면 `oauth_signup_role=TUTOR` 쿠키(HttpOnly, 5분, SameSite=Lax)를 심고, 없으면 남은 쿠키를 지운다. 성공 처리가 **새 회원을 만들 때만** 이 쿠키를 읽어 TUTOR로 만든다(이미 연결된 회원의 역할은 바꾸지 않음, STUDENT·TUTOR 외 값은 STUDENT). 아이디 강사 가입(`POST /api/users/tutors`)도 공개라 권한 범위가 넓어지지 않는다. `returnUrl`이 **등록된 프로그램 영역**(예: `/designcraft`, `/designcraft/editor`) 또는 **메인 사이트 일반 화면**(2026-11-17, 공용 로그인 창 「네이버 로그인」 버튼 — `/`, `/wiki…`, `/admissions…` 등. `/admin`·`/api`·`/auth`·`/login`·`/oauth2`·`/account`·`/signin`·`/logout`·`/register`·`/error` 아래는 제외)의 내부 경로일 때만 `oauth_return_url` 쿠키(HttpOnly, 5분, SameSite=Lax, 내부 경로만)를 심고 `302 /oauth2/authorization/naver`로 보낸다. 외부 URL·`//`·`\`·`..`·미등록 경로는 쿠키 없이 기존 네이버 로그인으로만 보낸다(기본 복귀 경로 유지). 복귀 URL은 로그인 성공 시 `NaverOAuth2LoginSuccessHandler`가 다시 검증한다.
- `GET /designcraft`, `GET /designcraft/editor`: TUTOR·ADMIN 로그인 필요. 로그인 시 `/designcraft/editor`는 실제 편집기를 렌더한다(관리자는 모든 화면을 열람한다는 정책). 출판 작업 데이터(`/api/publishing/**`)의 소유자 격리는 이 PR에서 바꾸지 않았다. TUTOR·ADMIN이 아닌 로그인 사용자(STUDENT 등)는 브라우저 기본 403 대신 서비스 안내 화면(상태 403, 본문 안내)을 받는다.
- `/designcraft/**` 그 외 경로(TUTOR·ADMIN)와 `/api/publishing/**`: 기존대로 인증·인가 필요(완화 없음).

### 이지장부·Easy 장부 공개 소개 (`program` 패키지, PR 4)

- `GET /ledger`(TUTOR·ADMIN), `GET /easy`(ADMIN): 비회원은 로그인 이동 대신 공개 소개 화면(200)을, 권한 없는 로그인 사용자는 서비스 안내 화면(상태 403, 본문 안내)을 받는다. 구현은 SecurityConfig의 인증 진입점·접근 거부 처리기가 `/program/intro`(`ProgramIntroController`)로 내부 forward한다. 허용 role은 기존 정책 그대로이며 완화하지 않는다.
- `/ledger/**`, `/easy/**` 하위 화면: 비회원은 `302 /?login=required&returnUrl=<원래 경로>`(기존 랜딩 로그인 흐름), 권한 없는 로그인 사용자는 `302`로 해당 프로그램 소개 경로(`/ledger`, `/easy`)의 안내 화면.
- `/api/tutor/easy/**`, `/api/admin/easy/**` 인증·인가와 사업체 권한 검증은 변경하지 않았다.
- `GET /program/intro`: forward 전용. forward 속성이 없는 직접 요청은 `302 /`.

### 학원 LMS 운영 화면·대화형 학습 강사 전용 화면 진입 (PR 5)

- 비회원 브라우저 요청: `/lms/**`(인증 필요 화면), `/conversation/chat`, `/tutor/conversation_dashboard`, `/tutor/conversation/**`, `/tutor/conversations/**` → `302 /?login=required&returnUrl=<원래 경로>`(기존 랜딩 로그인 모달, 로그인 후 원래 화면 복귀). 이전에는 LMS는 `/`로만, 대화 화면은 빈 401이었다. JSON/API 요청은 기존대로 401.
- 로그인했지만 권한 없는 사용자: `/lms/{handle}/manage|contents|midterm-live`(소유 강사 전용), `/tutor/conversation*`(TUTOR 전용)은 기본 403 대신 서비스 안내 화면(상태 403, `GET /program/notice`로 내부 forward). `/conversation/chat`의 학생 홈 이동은 기존 그대로.
- 접근 허용 규칙(LMS 운영 화면은 소유 강사만, ADMIN 불가 — AC-7)과 API 인가는 변경하지 않았다.

## 입시상담 검색 정확도 규칙 (2026-10, 응답 형식 변경 없음)

`POST /api/admissions/chat`·`POST /api/dashboard/admissions/chat` 공통. 응답 필드는 그대로이며 안내 문구와 근거 선택 규칙만 바뀐다.

- **대학 줄임말**: 정식명·"~대"(고려대 등)·한국외대·이화여대는 그대로 인식한다. 한 글자 줄임말(연대·고대·이대·성대·중대·외대)은 입시 문맥(수시·정시·전형·학년도 등)이 있고 단어 경계일 때만 해당 대학으로 본다("연대 책임", "고대 그리스", "이대로"는 대학이 아니다).
- **대학 지정 시 필터**: 질문이 대학을 가리키면 지식 항목·학과·전형·일정·공식자료 원문 모두 그 대학 것만 근거가 된다(다른 대학 모집요강 제목도 붙지 않는다).
- **학년도**: 2027·2028 외 학년도("2025학년도", "25학년도", "2024년도" 등)를 물으면 LLM 호출 없이 "2027학년도(확정)와 2028학년도(계획) 자료만 다룹니다…"로 안내한다. 지원 학년도와 함께 물으면 해당 학년도 자료가 없다고 밝히도록 프롬프트에 지시한다("2022 개정 교육과정"·"2000명" 같은 숫자는 학년도가 아니다).
- **등록되지 않은 대학**(카이스트·건국대 등): LLM 호출 없이 "현재 등록된 공식 입시자료에서 해당 대학의 요청하신 전형 정보를 확인할 수 없습니다. … 입시자료는 아직 등록되어 있지 않습니다…"로 안내한다. 등록 대학과 함께 물으면 등록 대학만 답하고 미등록 대학은 자료 없음을 밝힌다.
- **등록 대학이지만 요청한 전형·일정만 없음**(예: 중앙대 수시 — 사설 미러본만 있고 정시 일정은 수시로 쓰지 않음): 같은 첫 문장 뒤에 "다른 전형·일정은 등록되어 있을 수 있으니 …"를 붙인다. 사설 미러본은 공식 원본으로 표시하지 않는다.
- **합격 가능성 질문**(2026-11): 합격 가능성·합격선은 여전히 판단하지 않는다. 대학을 말하지 않았으면 LLM 없이 "대학과 전형을 알려 주시면 참고할 공식 정보와 유튜브 전문가 해석을 정리해 드립니다"로 안내한다("가능성"만 물어도 해당). 대학을 말했으면 그 대학의 전형 행을 근거로 LLM이 "판단할 수 없다"고 먼저 밝힌 뒤 모집인원·전형방법·수능최저·제출서류를 정리한다(성적 비교·유불리 언급 금지). 공식 근거가 없으면 기존 합격 가능성 안내 문구.
- **유튜브 전문가 해석**(2026-11): 승인(ACTIVE)된 YOUTUBE 지식 항목 중 질문 키워드와 많이 겹치는 상위 3건(제목·태그 일치 2점, 본문 1점, 2점 미만 제외)을 찾는다. 대부분 2028 대상이라 학년도로 거르지 않고 제목에 "[유튜브 해석 · N학년도 대상]"을 붙인다. 공식 근거가 있으면 시스템 프롬프트에 "공식 자료 아님" 블록으로 넣고, 답변은 공식 정보 뒤 "참고 — 유튜브 전문가 해석(공식 자료 아님)" 단락(숫자 금지)으로만 쓰며, 답변이 유튜브를 언급했을 때만 `sources`에 `kind="유튜브 전문가 해석 (참고, 공식 아님)"`으로 붙는다. 공식 근거가 없어 안내 문구로 끝나는 경우(2028 미발표·자료 없음·제목만)에는 LLM 없이 안내 문구 뒤에 해석 목록(저장된 요지 그대로)과 영상 링크를 붙인다. 답변 수치 사후 검증에는 유튜브 내용을 넣지 않는다.
- **지난해 입시결과 질문**(2026-11, V1099): 경쟁률·입시결과·입결·충원·등급컷·"N% 컷"·커트라인·작년 결과를 물으면 "지난해 입시결과 질문"으로 본다(질문 속 "2026학년도"는 미지원 학년도로 거절하지 않는다). 대학을 말했고 그 대학의 승인된(ACTIVE, 출처 자료도 ACTIVE) 입시결과가 있으면 전형·모집단위 묶음 최대 8건을 근거로 쓴다(학과·전형을 말했으면 그 단위 우선, 수시/정시 한쪽만 말하면 그 트랙만). 학과를 말했으면 그 학과의 세부모집·전형(예: 연기과 / 연기(여)·연기(남)·통합 정원)이 잘리지 않게 최대 12건까지 쓰고(답변 근거 전체 상한 20 중 나머지는 올해 학과·전형 자료 몫. 올해 원서접수 경쟁률과 지난해 결과가 함께 있으면 학년도마다 최대 8건씩, 2026-11-13), 같은 전형 단위끼리 붙여 둔다(2026-11-10). 없으면 LLM 없이 "{대학}의 2026학년도(지난해) 공식 입시결과(경쟁률·입결·충원)는 아직 수집되지 않아…"로, 대학 없이 물으면 기존 "수집된 공식 자료가 없어" 문구로 안내한다. 권장과목만 묻는 질문은 미수집으로 먼저 막지 않는다. 2028 공식 지식(권장과목 발표 현황·서울대 전공 연계 과목 안내)을 찾아 근거가 있으면 그 근거로 답하고, 없으면 미발표 안내로 답한다. 권장과목과 경쟁률을 함께 물으면 대학별 권장과목 목록이 없으므로 기존처럼 "수집된 공식 자료가 없어" 문구로 안내한다(2026-11-22). 출처 문서 제목 괄호에 '반영방법'·'모집단위 기준' 단서가 있으면(예: 2026 결과를 2027학년도 반영방법으로 다시 산출한 표) 근거 내용 맨 앞에 '산출 기준(원문): …'을 붙이고, 답변에 그 문장이 없으면 서버가 끝에 '※ {대학} 지난해 결과의 산출 기준(원문): …'을 덧붙인다(2026-11-11).
  - 답변 첫머리에 "아래 수치는 2026학년도(지난해) 결과이며 올해와 다를 수 있습니다."를 밝힌다(LLM이 빠뜨리면 서버가 붙인다). 지표명은 원문 그대로, 서로 다른 지표·대학의 지표를 합치거나 환산하지 않는다. `sources`에 `kind="공식 입시결과 (지난해)"` 출처가 최소 1건 붙는다(원문 파일 URL). 결과 학년도가 상담 학년도와 같은 행(올해 원서접수 최종 경쟁률)은 지난해 안내 대신 "아래 경쟁률은 2027학년도(올해) 원서접수 최종 경쟁률이며, 합격·등록 결과가 아닙니다."를 밝히고 출처 종류는 `"공식 경쟁률 (올해 원서접수)"`다(둘 다 쓰면 두 학년도 함께 안내 하나 — "아래에는 2027학년도(올해) 원서접수 최종 경쟁률(합격·등록 결과 아님)과 2026학년도(지난해) 결과가 함께 있습니다. 수치마다 학년도를 확인해 주세요."; 질문이 작년/올해 한쪽만 가리키면 다른 학년도 근거는 빼고 검색, 2026-11). 입학처 원문이 아닌 입시결과(대행사·대학어디가·사설·언론)는 출처 종류에 그 이름을 붙이고(예: `"경쟁률 (올해 원서접수, 유웨이 경쟁률 서비스)"`, `"입시결과 (지난해, 대학어디가)"`) 답변에서 입학처 공식 자료라고 부르지 않으며, 사설 추정치를 쓰면 "아래 일부 수치는 대학이 공개한 결과가 아니라 사설 기관의 추정치입니다."를 앞에 붙인다(2026-11-13). 답변 수치 사후 검증에는 입시결과 숫자도 근거로 포함된다. 사후 검증은 천 단위 쉼표를 뗀 숫자로 비교한다(근거 "3558명"과 답변 "3,558명"은 같은 수). '지원자 수'·'지원자 몇'·'지원 인원' 질문도 지난해 입시결과 질문으로 본다('지원자격'은 아님).
  - **수시 수능최저 원문 근거**(2026-11-10): 질문에 '최저'와 대학이 있으면 그 대학의 승인(ACTIVE)된 수능최저 규칙(`admissions_susi_minimums`, 출처 자료도 ACTIVE·같은 학년도)을 원문 문장(`raw_text`)·응시 조건 원문·요강 근거 쪽과 함께 근거로 넣는다(`refId=susimin:{id}`, 최대 8개). 세부 전형명(예: '학교추천', '추천형')이 질문에 있으면 그 규칙만 쓰고, '학생부종합'처럼 큰 분류만 맞는 것으로는 고르지 않는다. 최저 없는 전형은 '수능최저학력기준 없음', 확인 필요 규칙은 사유와 '충족 여부를 판정하지 않음'을 함께 적는다.
  - **합격 가능성 + 성적**: 대학을 말한 가능성 질문에 성적(등급 1~9, 백분위 0~100)이 있으면 서버가 같은 체계의 지난해 지표만 골라 "지난해 최종등록자 교과등급 70%컷 2.31, 입력 성적 2.5등급"처럼 나란히 놓는 줄을 만든다(내신/수능 구분이 없으면 수시 지표는 내신, 정시 지표는 수능 등급으로 보고 그 사실을 밝힘). 체계가 다르거나 지표가 없으면 "비교하지 않음"이라고 적는다. 확률이나 붙는다/떨어진다는 판정은 하지 않는다. 답변에 판정 표현(합격권·안정권·가능성이 높다/낮다·충분히 합격·유리/불리 등)이 있으면 LLM 답변을 버리고 근거와 나란히 보기 줄만 옮긴 답변으로 바꾼다. 대학 없이 가능성만 물으면 기존처럼 대학·전형을 묻는다.
- **2028 바뀌는 입시 상담**(2026-11-13):
  - 화면의 학년도 선택(`academicYear`)보다 질문 속 학년도를 먼저 쓴다. 질문에 학년도가 하나면 그 학년도, 둘 이상이면 전체로 찾는다. 학년도가 없고 '올해·금년·이번 입시·작년·지난해·전년도·고3'(예비 고3 제외)이 있으면 2027학년도로 찾는다. 둘 다 없으면 화면 선택을 쓴다. 응답 `academicYear`도 이 값이다.
  - 2029·2030학년도(현 고1·예비 고1)는 같은 제도인 2028학년도 자료로 찾는다(미지원 학년도로 거절하지 않음). 2031학년도부터는 미지원이다. 질문·학생 정보가 현 고1·예비 고1·중학생을 가리키면 프롬프트에 "현재 발표 기준으로 2028학년도와 같은 내신 5등급제·통합형 수능, 대학별 계획은 2029학년도 2027년 4월·2030학년도 2028년 4월 발표" 안내를 붙인다.
  - 2028학년도 질문에는 프롬프트에 수집 현황을 붙인다: 대학별 시행계획 요약을 수집한 대학 목록(`COLLECTED_UNIVERSITIES_2028`, 2026-12-13 211곳: 서울·수도권 주요 대학과 수도권 대학, 지역 거점·지역 국립대, 의대가 있는 지역 사립대, 교육대학(서울·경인·춘천·청주·공주·전주·광주·대구·부산·진주, 한국교원대), 과학기술원(KAIST·UNIST·GIST·DGIST·KENTECH), 충청·영남·호남 사립대, 분교 캠퍼스(고려대 세종·연세대 미래·홍익대 세종·건국대 글로컬·동국대 WISE·한양대 ERICA·단국대 천안·상명대 천안·한국외대 글로벌·중앙대 다빈치·경희대 국제), 수도권·충청·강원·영남·호남 사립대(2026-12-05 37곳, 이어 26곳(경동대·유원대 캠퍼스 포함 29개 이름) 추가) 등)을 함께 주고 근거에 질문한 대학 자료가 있으면 그 자료로 답하고, 없을 때만 "수집 중"이라고 밝히게 한다(아직 수집하지 않은 자료: 그 밖의 대학 시행계획 세부, 권장과목 전체, 2029·2030 대학별 계획). 2026-12-02 변경. 근거가 없을 때의 미발표 안내 문구에도 같은 목록을 넣는다.
  - 대학을 말하지 않은 전국 모집 규모·수시/정시 비중 질문은 2028학년도면 거절하지 않고 근거(대교협 발표 official 항목)를 먼저 찾는다. 근거가 없으면 지금처럼 미수집 안내로 답한다.
- 벡터 유사도 하한(`app.admissions.embedding.min-similarity`)은 0.316 그대로다.
- **출처 패널(`sources`) 추가 규칙**(2026-11): 주제어는 띄어쓰기를 무시하고 비교한다("원서접수"↔"입학원서 접수"). 일정을 묻는 질문은 일정 근거에 가산점을 줘 같은 대학 전형 행이 일정 행을 밀어내지 않게 한다. 질문이 캠퍼스를 말했고(와이즈·천안 등) 그 캠퍼스 표시가 붙은 근거가 있으면 표시 없는 근거(본교)는 출처에서 뺀다. 지식 검색도 질문이 「ERICA」·「에리카」를 말하면 ERICA 표기가 없는 항목(서울 한양대 2028 요약 등)을 빼고 `한양대학교(ERICA)` 항목만 남긴다. 「서울캠퍼스」를 말하면 ERICA 항목을 뺀다(2026-12-03). 분교 판별은 세종(「세종캠퍼스」, 「(세종)」, 「고려대·홍익대 세종」), 미래(「미래캠퍼스」, 「(미래)」, 「연세대 미래·원주」), 글로컬(「(글로컬)」, 「건국대 글로컬·충주」), WISE(「(WISE)」, 「동국대 WISE·와이즈·경주」), 천안(「단국대·상명대 천안」), 글로벌(「한국외대 글로벌」), 다빈치(「다빈치캠퍼스」, 「(다빈치)」, 「중앙대 다빈치·안성」), 국제(「경희대 국제」, 2026-12-05 — 천안·글로벌·국제는 다른 대학·학과명과 겹치지 않게 대학명과 붙은 꼴만 인정)까지 넓히고, 「세종대」처럼 캠퍼스 이름과 같은 대학명은 분교로 보지 않는다. 질문이 캠퍼스를 말하지 않으면 지식 검색에서 분교 표기 항목(예: `고려대학교(세종)`, `한양대학교(ERICA)` 요약)을 빼고 본교 항목만 쓴다(2026-12-04). 대학 행(admissions_university)이 없어도 ACTIVE 대학별 2028 요약(dedupKey `official:U…`) 제목 앞의 대학 정식명은 등록 대학으로 본다(질문 분석·미등록 대학 판정). 서울교대·경인교대·교원대·대가대·한경국립대·한국공대 줄임말을 인식한다(2026-12-04 추가: 춘천·청주·공주·전주·광주·대구·부산·진주교대, 금오공대, 교통대, 카이스트·KAIST, 유니스트·UNIST, 지스트·GIST, 디지스트·DGIST, 켄텍·KENTECH, 포스텍·포항공대·POSTECH; 2026-12-05 추가: 한기대·코리아텍·KOREATECH, 부산외대, 광주여대, 차의과대, 서울신대, 성서대, 추계예대, 꽃동네대, 대구예대, 예원예대. 영문 과학기술원 이름도 요약이 있으면 미등록으로 보지 않는다)(2026-12-04, 서울교대 질문이 미등록 대학으로 막히고 경인교대 질문에서 요약이 근거로 붙지 않던 문제). 지식 검색의 대학 필터도 원문 자료가 없는 대학이면 질문이 가리킨 2028 요약 대학 정식명으로 거른다(그 대학 이름이 나오는 항목만 남김). 줄임말이 정식명에 그대로 들어 있지 않은 대학(서울교대↔서울교육대학교)이 다른 대학 요약 사이에 묻히지 않게 한다. 코디 검색의 「근거가 질문과 거의 맞지 않음(noEvidence)」 판정은 질문이 가리킨 대학의 이름·줄임말을 주제어로 세지 않는다(「부산교대 2028 정시」, 「포스텍 2028 수시」가 정식명 근거와 줄임말이 안 맞아 막히던 문제, 2026-12-04). 대학을 말한 질문의 캠퍼스 이름(「글로벌캠퍼스」 등 「~캠퍼스」·「~캠」)도 주제어로 세지 않는다(「가천대 글로벌캠퍼스 2028 수시」, 2026-12-05). 원문 자료(material) 검색도 같은 캠퍼스 규칙을 쓴다: 분교를 말한 질문은 그 분교 표기 자료만, 캠퍼스를 말하지 않은 질문은 분교 표기 자료를 뺀다(2026-12-04, 「연세대 원주」 질문에 서울캠퍼스 시행계획이 붙던 문제). 질문이 대학을 말하지 않았고 전체 대학 일정 질문도 아니며, 대학 이름이 없는 제도 지식 항목(예: 2028 내신 5등급제)이 관련 근거로 있으면 제목에 특정 대학 이름이 있는 근거는 출처에서 뺀다(2026-11-14).
- **유튜브 해석 검색어**(2026-11): 질문 키워드에서 대학명(~대·~대학교·~캠퍼스)·학년도 숫자·트랙/일정 공통어(수시·정시·일정·원서접수·기간 등)를 뺀 주제어로만 찾는다. 주제어가 없는 단순 일정 질문에는 유튜브 해석을 붙이지 않는다.
- **출처 패널(`sources`)**: 같은 등급·제목·URL의 근거는 한 건으로 합치고, 질문 주제어와 거의 맞지 않는 항목(무관한 전형·반대 트랙 일정)은 뺀 뒤 관련도 순 상위 6건만 보낸다(같으면 공식 확정→계획→원문→사설 미러본 순). 공식 문서 링크(`material:`)는 주제어가 없어도 최대 2건 남는다. 답변 생성에 쓰는 근거와 거절 규칙은 바뀌지 않으며, 자료에 없는 지원자격·모집인원은 "확인되지 않음"으로만 답한다.

## 입시상담 공개 API (`POST /api/admissions/chat`) 제어 (2026-10)

- **기본 비활성**: `app.admissions.public-api.enabled=false`(환경변수 `APP_ADMISSIONS_PUBLIC_API_ENABLED`)면 `503` + `{status:"error", errorMessage:"입시상담 AI는 아직 이용할 수 없습니다."}`. 인가 규칙(permitAll)은 변경 없음.
- 활성 시 순서: IP 제한(분당 10·시간당 60 → 초과 `429`) → **전역 일일 상한**(`app.admissions.rate-limit.daily-limit`, 기본 500/KST 하루 → 초과 `429` "오늘 이용 가능한 상담 요청이 모두 사용되었습니다…") → 학년도·질문 검증(`400`) → 서비스.
- 클라이언트 IP: `app.admissions.rate-limit.trusted-proxies`(CSV, IP/CIDR)에 있는 프록시가 보낸 요청만 `X-Forwarded-For`를 보며, 오른쪽부터 신뢰 프록시를 건너뛴 첫 비신뢰 IP를 쓴다. 형식 오류·과도하게 넓은 대역(IPv4 /8 미만, IPv6 /16 미만)은 무시된다.
- 설계(미구현): LLM 호출 상한·영속 카운터·상담 이력 90일 보존/삭제 → [design/admissions-public-api-controls.md](design/admissions-public-api-controls.md).

## 정시 수능 환산점수 계산 (`POST /api/admissions/jeongsi/score`, 2026-11)

- 비회원 이용(permitAll). 공개 API 스위치(`app.admissions.public-api.enabled`)가 꺼져 있으면 `503`. IP 제한(분당·시간당, 채팅과 같은 카운터)만 적용하고 AI를 호출하지 않으므로 전역 일일 AI 상한은 쓰지 않는다. 상태변경 요청이라 Origin 화이트리스트 필터를 거친다.
- body `{university, academicYear?=2027, typeName?, departmentName?, scores:{변수:값}}`. `university`는 정식 이름 또는 줄임말("서울시립대", "공주대"), 같은 줄임말의 대학이 여럿이면 계산식이 있는 대학만 고르고 그래도 여럿이면 `400`. `academicYear`는 2027만.
- `scores` 변수(형식 문서 jeongsi_formula/v1과 같음): `KOR_STD/PCT/GRD`, `MATH_STD/PCT/GRD`, `ENG_GRD`, `HIST_GRD`, `INQ1_STD/PCT/GRD`, `INQ2_…`, `FL_GRD`, 선택 표시(`KOR_SEL_HW·KOR_SEL_EM·MATH_SEL_PROB·MATH_SEL_CALC·MATH_SEL_GEOM·INQ1_SOC·INQ1_SCI·INQ1_VOC·INQ1_SCI2·INQ2_…·FL_TAKEN`, 0/1), 성적 발표 뒤 값(`KOR_STD_MAX·MATH_STD_MAX·INQ1_STD_MAX·INQ2_STD_MAX`, `INQ1_CONV·INQ2_CONV·INQ1_CONV_MAX·INQ2_CONV_MAX`). 범위: 표준·변환표준점수 0~200, 백분위 0~100, 등급 1~9 정수, 표시 0/1. 모르는 이름·범위 밖이면 `400 {error}`.
- 응답 `{universityName, academicYear, notice, formulas:[{formulaKey, label, typeNames, departmentNames, unitScopeText, csatPoints, outcome, score, missingInputs, pendingInputs, defaultedInputs, needsReviewReason, roundingText, eligibilityText, notInCsatScoreText, evidencePages, sourceUrl, sourceTitle, uncertain, error}]}`.
  - `outcome`: `CALCULATED`(score 있음, 소수 넷째 자리 반올림) · `NEEDS_INPUT`(학생 성적이 빠졌으면 `missingInputs`, 성적 발표 뒤 값이 빠졌으면 `pendingInputs`) · `WITHHELD_NEEDS_REVIEW`(확인 필요 계산식 — 점수를 내지 않음) · `ERROR`.
  - 선택 표시를 넣지 않으면 0으로 계산하고 `defaultedInputs`에 적는다.
  - ACTIVE 계산식만 쓴다. `typeName`·`departmentName`을 주면 그 전형·모집단위에 해당하는 계산식만 돌려준다(계산식의 모집단위 목록이 비어 있으면 전형 전체).
- 합격 판정·가능성은 내지 않는다(`notice`에 명시).

## 수시 수능최저 충족 확인 (`POST /api/admissions/susi/minimum-check`, 2026-11)

- 비회원 이용(permitAll). 공개 API 스위치가 꺼져 있으면 `503`, IP별 rate limit(키 `minimum-<ip>`), AI 호출 없음. 응답 `Cache-Control: no-store`.
- body `{university, academicYear?=2027, typeName?, departmentName?, grades:{변수:값}}`. 변수는 등급(`KOR_GRD·MATH_GRD·ENG_GRD·HIST_GRD·INQ1_GRD·INQ2_GRD·FL_GRD`, 1~9 정수)과 선택 표시(정시 계산과 같은 0/1 항목)만. 점수 항목·범위 밖 값은 `400`.
- 응답 `{universityName, academicYear, notice, rules:[{ruleKey, label, typeNames, departmentNames, unitScopeText, outcome, missingInputs, defaultedInputs, requiredAreasText, rawText, evidencePages, sourceUrl, sourceTitle, uncertain, needsReviewReason}]}`.
  - 선택 표시는 묶음(국어·수학 선택과목, 탐구1·2 계열, 제2외국어 응시) 단위로 본다. 묶음 중 하나라도 받으면 나머지는 0(해당 없음), 묶음을 하나도 받지 않으면 0으로 판정하지 않는다.
  - `outcome`: `MET` · `NOT_MET` · `NEEDS_INPUT`(빠진 등급, 또는 고르지 않은 선택 묶음 `KOR_SEL`·`MATH_SEL`·`INQ1_TRACK`·`INQ2_TRACK`·`FL_TAKEN`을 `missingInputs`로) · `NO_MINIMUM`(최저 없는 전형) · `WITHHELD_NEEDS_REVIEW` · `ERROR`.
  - 모집단위 지정 규칙이 있으면 그 모집단위에는 전형 전체 규칙을 쓰지 않는다(DOMAIN.md "수시 수능최저학력기준").
- 화면: 입시상담 대학 찾기 → 모집단위 상세 "수능최저 확인"(내 성적의 등급, 가채점 가능).



### DesignCraft 0.8.0 승인 편집 보완 (2026-10-16)

기존 `/api/publishing/ai/plan` → `/jobs/{jobId}/revisions` 계약 유지. 계획은 문서에서 최대 12000자 맥락을 읽기만 하고, 승인 API에서만 변경한다.
- `document.replaceText`: `{story: number, before: string, after: string}`. before는 현재 스토리에서 정확히 한 번 일치해야 한다. 서버가 UTF-8 byte range로 변환해 `story.replaceRange`를 실행한다. 미일치·중복은 409. 삭제는 빈 after, 추가는 원문을 포함한 after. 한 계획당 텍스트 수정 한 구간.
- `style.paragraph.apply`: 적용할 `page`(1-based) 필수. 페이지 프레임을 선택한 뒤 스타일 적용.
- 승인된 명령은 한 CLI script로 실행하고 모두 성공할 때만 정본 교체.
- `edit.undo`: 단독 계획만 허용하며 이전 스냅샷을 복원한다. 이전 버전이 없으면 409.
- 표 추가·수정, DesignCraft→HWPX 변환은 이 API에서 지원하지 않는다. `/api/hwpx/jobs`는 기존 HWP/HWPX 파일 표 셀 편집 전용 별도 경로다.

`style.paragraph.edit`는 기존 스타일 수정용으로 허용하며 create와 같은 한글 폰트 제한/정규화를 적용한다. create는 기존 스타일을 갱신하지 않고 새 이름을 생성하므로 기존 제목 크기 변경에 사용하지 않는다.

## 내신영어 기출분석 + 출제방향 제작 (2026-10)

- `GET /exam-analysis`: 비회원은 공개 소개(`ProgramEntry.EXAM_ANALYSIS`) → 로그인한 STUDENT/TUTOR/ADMIN은 도구 화면(`private, no-store`).
- `GET /api/exam-insight/config`: `{enabled, supportedFormats[], documentFormats[pdf,docx,hwpx,txt,md], webFormats[html,htm], imageFormats[jpg,jpeg,png,webp], imageAnalysis, heicSupported(false), unsupported[], maxFilesPerGroup(20), maxImagesPerRequest(20), maxImageBytes, maxCharsPerGroup, imageDailyLimit, remainingImagesToday, perUserDailyLimit, remainingToday}`. **사진 분석(`imageAnalysis`)은 Vision API 키(`META_VISION_API_KEY`)가 설정돼 있을 때만 true**이며, false면 `imageFormats`가 비고 `supportedFormats`에도 사진 형식이 없다(읽지 못하는 것을 읽는다고 안내하지 않는다).
- `POST /api/exam-insight/extract` (multipart, 신규): `group`(past|scope), `files[]`(문서·HTML·사진을 섞어서 최대 `max-files-per-group`=20개, 사진은 `max-images-per-request`=20장). 파일별로 읽어 `200 {status:"done", items:[{name, kind(image|html|document), status(ok|error), text, uncertainCount, chars, code, message, notices[]}], remainingImagesToday}`. 한 파일이 실패해도 나머지는 읽고 그 파일만 `status:"error"`(코드 예: `IMAGE_UNREADABLE`·`IMAGE_TOO_SMALL`·`IMAGE_TOO_BIG`·`IMAGE_LIMIT`·`VISION_FAILED`·`VISION_UNAVAILABLE`·`VISION_BUSY`·`EMPTY_TEXT`)가 된다. 요청 전체 오류는 `400 NO_FILES·TOO_MANY_FILES·TOO_MANY_IMAGES`, `503 DISABLED`. 화면은 이 결과를 사용자에게 보여 주고 고치게 한 뒤 분석에 보낸다. 사진 인식 결과의 `[확인필요: …]`·`[판독불가]`는 읽기 불확실한 부분이다.
- `POST /api/exam-insight/analyze` (multipart): `pastFiles[]`·`scopeFiles[]`(각 최대 20개, 문서·HTML·사진 혼합 가능 — 서버에서 직접 읽는다), **`pastItems`·`scopeItems`(JSON 문자열 `[{label,text}]`, 사용자가 확인·수정한 텍스트. 순서대로 분석에 들어가며 사진을 다시 읽지 않는다. 형식 오류 `400 INVALID_ITEMS`, 1,000,000자 초과 `400 ITEMS_TOO_LARGE`)**, `pastText`, `scopeText`, `school`, `grade`, `publisher`, `examType`, `note`. 성공 `200 {status:"done", analysisId, analysisMarkdown, directionMarkdown, truncated, notices[], model, remainingToday}`. 실패 `{status:"error", code, message}` — `400`(MISSING_PAST/SCOPE·UNSUPPORTED_IMAGE(HEIC·GIF 등)·INVALID_FILE·PARSE_FAILED·EMPTY_TEXT·TOO_MANY_FILES·TOO_MANY_IMAGES·IMAGE_*), `429`(USER_LIMIT·GLOBAL_LIMIT·IMAGE_LIMIT), `502 INVALID_AI_OUTPUT`(두 문서 마커·맨 끝 `=====END=====` 완료 표시·문서별 소제목 `## 1.`~`## 7.` 순서·마지막 구간 본문이 모두 있어야 성공이며, 잘린 응답·부분 응답은 이 코드로 실패 처리하고 이용 횟수를 환불한다)·`VISION_FAILED`, `503`(DISABLED·LLM_UNAVAILABLE·VISION_UNAVAILABLE·VISION_BUSY). AI 실패·형식 불량은 "완료"로 표시하지 않고 이용 횟수를 환불하며, 사진 인식이 실패하면 그 사진의 하루 장수 차감도 돌려준다.
- 지원 형식: 문서 PDF(텍스트)·DOCX·HWPX·TXT·MD, 웹 문서 HTML·HTM, 사진 JPG·JPEG·PNG·WebP. **HEIC는 서버에 변환기가 없어 지원하지 않는다**(`UNSUPPORTED_IMAGE`로 JPG 저장 안내). 스캔 PDF·HWP·DOC·PPT·XLS는 지원하지 않는다. 확장자뿐 아니라 시그니처(`DocumentUploadValidator`)와 실제 디코딩으로 검증하며, 사진은 항상 새 JPEG로 다시 만들어(EXIF·덧붙은 데이터 제거, 긴 변 1,800px 이하로 축소, EXIF 회전 적용) 모델에 보낸다.
- HTML: jsoup으로 안전하게 파싱한다(스크립트 실행·외부 요청 없음). 스크립트·스타일·프레임·객체·링크는 읽지 않고 표는 `| 셀 |` 줄, 목록은 번호/글머리표로 구조를 남기며, 밑줄·굵게·취소선·`[강조]`와 색으로 구분된 글자(`[색:값]…[/색]`, 회색조는 제외)·정답/해설/필기 클래스를 표시로 남긴다. 화면에서 가려진 내용은 `[숨김]…[/숨김]`로 남긴다. data URI 내장 이미지는 사진 인식으로 읽어 본문에 넣고, 외부(http·상대경로) 이미지는 보안 정책상 가져오지 않고 알림에만 개수를 싣는다.
- 인가: `/api/exam-insight/**`는 STUDENT/TUTOR/ADMIN만. 업로드 파일과 결과는 **서버에 저장하지 않는다**(메모리 처리 후 응답). 스키마 변경 없음.
- 한도(메모리·KST 일 단위, 재시작하면 초기화): 분석 `app.exam-insight.per-user-daily-limit`=3, `global-daily-limit`=100. **사진 인식**은 장당 모델 1회 호출이라 별도로 `image-daily-limit-per-user`=60, `image-daily-limit-global`=600장, 요청당 `max-images-per-request`=20, 사진 1장 `max-image-bytes`=10MB, 동시 호출 `vision-concurrency`=2(초과 시 대기 없이 `VISION_BUSY`), 같은 사진은 요청 안에서 한 번만 호출, 실패 재시도는 1회, HTML 내장 이미지는 `max-embedded-images-per-html`=10장. **`app.exam-insight.enabled` 기본값은 `false`**(환경변수 `APP_EXAM_INSIGHT_ENABLED=true`로 켠다 — 서버 재시작 필요). 꺼져 있으면 `503 DISABLED`이고 AI 호출·이용 횟수 차감이 없다. `max-output-chars` 기본 40000(Wiki 라우터가 이 길이로 응답을 자르는 유일한 인위적 상한. 모델·공급자의 실제 토큰 한도는 repo에서 확인되지 않았으며 `max_tokens`는 지정하지 않는다). 사진 인식 모델은 새로 연동하지 않고 기존 Vision 설정(`app.newstart.vision.*`, `META_VISION_API_KEY`)을 읽기만 한다.
- 제작 의뢰(옵션 B)는 결제 기능이 없어 기존 카카오 오픈채팅/메일 상담 채널로 접수한다(분석 번호 포함). 주문 테이블 연동 설계 → [design/exam-insight-service.md](design/exam-insight-service.md).

## DesignCraft 유지보수 admission/drain (별도 gate PR)

- `GET /api/admin/publishing/maintenance`: ADMIN 전용. `state`, `activeOperations`, `liveCliProcesses`, `singleProcessDrained`, `fleetSafeToReplace`, `openRemainingSeconds` 반환. `openRemainingSeconds`는 OPEN이고 TTL이 있을 때만 남은 초(올림, 만료 직전 0), 그 외(CLOSED/DRAINING/FAULT, TTL 무제한)는 `null`. `fleetSafeToReplace`는 항상 false: 다른 JVM/Worker와 외부 CLI는 별도 조사 대상이다.
- `POST /api/admin/publishing/maintenance/drain`: ADMIN + `X-DesignCraft-Maintenance: 1` + 동일 출처 검증. 신규 요청/Worker admission을 먼저 닫고 기존 operation 종료를 기다리는 DRAINING으로 전환한다. 즉시 상태를 반환하며 작업을 취소/삭제/FAILED 처리하지 않는다. 180초 내 drain 미완료 시 운영자는 교체 시도를 중단하고 차단을 유지한다(자동 resume 없음).
- `POST /api/admin/publishing/maintenance/resume`: 동일 보호. CLOSED·활성 operation/추적 CLI=0·인스턴스 락 유효 상태에서만 OPEN으로 전환, 그 외 409. 파일 저장 실패는 FAULT/503으로 닫는다.
- `/api/publishing`와 `/api/publishing/**`는 CLOSED/DRAINING/FAULT에서 서비스·DB 변경 전 차단한다. 보안 filter의 401/403을 먼저 적용하며, gate 차단 중 TUTOR·ADMIN 외 로그인 사용자는 403, TUTOR·ADMIN은 503 + `Retry-After: 30`이다. OPEN의 기존 인증·소유자 정책은 유지한다. 로그인/정적 DesignCraft 페이지와 다른 서비스는 이 filter 대상이 아니다. ADMIN control은 `/api/admin/...`이므로 차단 중에도 접근 가능하다.
- **OPEN TTL**: `publishing.maintenance.open-ttl-seconds`(환경변수 `PUBLISHING_MAINTENANCE_OPEN_TTL_SECONDS`) 기본 **1800초**. `resume` 시점부터 계산하며 만료되면 ADMIN `drain`과 동일하게 동작한다: 신규 요청/Worker admission 즉시 차단(503), 진행 중 operation·추적 CLI는 끝까지 수행한 뒤 CLOSED. 요청이 없어도 5초 주기 점검(`publishing.maintenance.tick-millis`)으로 상태 파일이 CLOSED가 된다. 수동 `drain`은 TTL을 해제하고 다시 `resume`하면 새로 계산한다. **`0`(무제한)은 명시적으로 설정한 경우에만 허용**되며 빈 값·음수·숫자가 아닌 값은 1800으로 처리한다. 재시작은 TTL과 무관하게 항상 CLOSED(TTL은 메모리에만 있고 저장하지 않는다).
- `publishing.maintenance.state-dir` 기본 `/var/lib/feel2real/designcraft-maintenance`. 지속 디스크·앱 사용자 전용 쓰기 권한을 운영 적용 전에 별도 승인으로 준비해야 한다. 매 Spring 시작은 반드시 CLOSED(저장/락 실패면 FAULT)이며 ADMIN resume 전 DesignCraft API/Worker는 열리지 않는다.
- 이 PR은 관리 API만 제공하며 관리자 UI·무인증/local 전용 우회·AWS/DB 스위치를 추가하지 않는다. 기존 JWT/ADMIN 인증과 production Origin 정책도 그대로 적용된다.

## 대시보드 AI 비서 (읽기 전용)

- `POST /api/dashboard/assistant` (ADMIN·TUTOR): body `{businessId, month?(yyyy-MM), message(≤1000자)}`. 사업체 접근 권한은 `EasyTutorAccessService.requireAllowedBusiness`가 서버에서 검증한다(타 학원 businessId → 403).
- 모델은 Muse Spark 1.3 Contributor(`app.newstart.llm.meta.*`, 키 `META_JIPJIGI_API_KEY`)만 사용하며 실패 시 다른 모델로 대체하지 않는다(503 `{error}`). 성공 시 `{answer, model}`.
- 문맥은 월 요약(수입·지출·수지·미수금·원생 수)·최근 거래 10건·미납 원생 10명만 전달한다. 쓰기 도구 없음. 출결 데이터는 BuildIt에 없다(AcademyCraft 별도 앱).


## 회원 입시상담 대시보드 연결 (2026-10-19)
- `GET /admissions/workspace`: ADMIN·TUTOR 기존 JWT 로그인, 공용 `/dashboard` 및 `/admin/hub` 카드에서 진입. 웹 상담 `/admissions/guide`는 ADMIN 전용이며, 원장 업무 API는 대시보드의 인증과 사업체 범위를 적용한다.
- `POST /api/dashboard/admissions/chat`: 기존 ChatRequest/ChatResponse 재사용. 2027 또는 2028 선택 필수. 질문에 학년도(또는 올해·작년·고3)가 있으면 그 학년도로 찾고, 2027과 2028을 함께 물으면 400(학년도별로 나누어 질문 안내)(2026-11-13, 이전에는 선택과 다른 학년도를 쓰면 400). 기존 검색·수치 검증·안전 거절·Muse Spark transport 재사용(primary 기본 meta), 사용자별 제한 및 기존 전역 일일 상한 공유. 자료가 없으면 안전 안내만 반환한다.
- `GET /api/dashboard/admissions/history`: 현재 계정·현재 소유 학원에 한정한 최근 20건. userId/academyId/sessionToken은 선택자로 받지 않는다. 현재 DB role과 소유 학원 연결을 재확인하며 ADMIN도 자기 이력만 조회한다. 응답 no-store. 기존 session_token 컬럼에 서버 HMAC namespace를 사용하므로 스키마 변경 없음; 공개 API는 member_ namespace 입력을 차단한다.
- `GET /api/admin/admissions/materials?academicYear=2027&status=DRAFT&page=0`: ADMIN 전용 공식 원문 자료 목록(페이지 20건).
- `POST /api/admin/admissions/materials/{id}/review`: 기존 지식 검수와 동일하게 action=review/approve/reject/archive. DRAFT→REVIEW→ACTIVE 순서, 화면은 ACTIVE를 APPROVED(승인)로 표시한다. 연관 세부 행 자동 승인 없음.
- `POST /api/admin/admissions/activate-all`: ADMIN 전용. body `{academicYear:2027|2028, confirm:"ACTIVATE-ALL-<학년도>", note?}`. 해당 학년도의 공식자료·학과·전형·일정 중 DRAFT·REVIEW를 한 트랜잭션으로 ACTIVE 승격(ARCHIVED·다른 학년도 제외, 멱등). 이어서 `createdBy=knowledge-build`이고 근거 전형·일정 행이 ACTIVE인 DRAFT/REVIEW 지식 항목도 함께 승격한다(응답·로그에 `knowledgeItems` 건수 포함, 행이 ARCHIVED면 항목은 승격하지 않음). 그 학년도(`academic_year`=상담 학년도)의 지난해 입시결과 행(`admissions_prior_results`)도 DRAFT·REVIEW면 ACTIVE로 올린다(제외 자료를 출처로 둔 행은 제외) — 응답 `priorResults` 건수(2026-11). 정시 수능 환산 계산식(`admissions_jeongsi_formulas`)도 같은 규칙으로 올린다 — 응답 `jeongsiFormulas` 건수(2026-11). 수시 수능최저(`admissions_susi_minimums`)도 같은 규칙 — 응답 `susiMinimums`. 학과·전형·일정에는 개별 승인 API가 없어 이 경로가 유일하다. 확인 문자열 불일치·미지원 학년도는 400. 실행 관리자·건수를 로그로 남긴다. 정책: 신규 입시자료는 전체 ACTIVE가 기본이며 오류는 수정·기록한다.
  - 제외 옵션 `excludeFileKeys`: 지정한 fileKey(= 시드 document_key)의 공식자료는 승격 단계에서 원천 제외되고, 그 자료를 출처로 삼는 학과·전형·일정도 함께 제외된다(승격 후 비활성화 방식 아님). 응답에 `excludedMaterials`(제외된 자료 수)·`excludedChildren`(제외된 하위 행 수)을 구분해 포함하며, 제외 건수는 해당 학년도·DRAFT/REVIEW인 승격 대상 행만 센다. 미지정·빈 목록이면 기존과 동일하게 전체 승격된다. 용도: 공식 원본이 아닌 자료(예: 중앙대 수시 미러본 `doc_cau_2027_susi`)를 ACTIVE로 올리지 않기 위함.
- 기존 `/api/admin/admissions/knowledge`에 academicYear 선택 필터와 검수용 content 필드 추가. ADMIN만 열람·검수 가능.
- `POST /api/admin/admissions/load/seed`: ADMIN 전용. body `{seedJson}`(buildit-admissions `ipsi_seed_*.json` 형식). 새 행은 DRAFT로 추가한다. **이미 있는 학과(대학·학년도·학과명)·전형(대학·학년도·전형명) 행은 내용이 바뀐 경우에만 갱신하고 DRAFT로 되돌린다**(학과 인원표 `counts_by_type`, 전형 세부내용·분류). 내용이 같으면 그대로 두고 승인 상태도 유지한다. 일정은 제목+일자가 키라 바뀐 일정은 새 행으로 추가된다. 시드 최상위 `archive_schedules`(`[{university_code, academic_year, title, note}]`, title=`항목 (전형)`, note=일자 원문)에 적힌 기존 일정은 원문과 달라 폐기된 행으로 보고 ARCHIVED로 바꾸며, 그 일정으로 만든 지식 항목(dedupKey `schedule:{대학ID}:{학년도}:{일정ID}`)도 ARCHIVED로 바꾼다(행 삭제 없음). 시드 최상위 `authoritative_universities`(대학 코드 목록)에 적힌 대학은 이 시드를 최신본으로 본다: 시드가 다루는 학년도에서 같은 대학(이름이 같거나 괄호 부기를 뺀 이름이 같은 기존 대학, 예: `고려대학교(서울)` ↔ `고려대학교`. 단 캠퍼스 표시가 같은 대학끼리만 — `한양대학교(ERICA)` 시드는 `한양대학교(서울)`을, 본교 시드는 분교를 건드리지 않는다)의 예전 학과·전형·일정 중 시드에 없는 행과 그 지식 항목, 더 이상 근거로 쓰이지 않는 예전 공식자료를 ARCHIVED로 바꾼다. 시드 대학과 다른 캠퍼스 표기(세종·글로벌·다빈치·ERICA·WISE 등)가 있는 행은 남긴다. 공식자료는 **대학+제목**이 같을 때만 같은 자료로 본다(제목만 같은 다른 대학 자료에 연결하지 않는다). 시드가 쓰는 자료가 예전에 ARCHIVED였으면 DRAFT로 되살린다(`materials`에 포함). 기존 학과·전형·일정이 시드와 다른 자료에 연결돼 있으면(출처 없음 포함) 시드의 자료로 다시 연결하고 DRAFT로 되돌린다(`departmentsUpdated`·`typesUpdated`·`schedulesSourced`에 포함). 시드 최상위 `youtube_knowledge`(`[{id, academic_year, title, content, tags, source_url}]`, buildit-admissions `data/youtube` 분석에서 생성)는 지식 항목(sourceClass=YOUTUBE, dedupKey `youtube:{id}`, DRAFT)으로 넣고 같은 id면 제목·본문이 바뀐 경우에만 갱신해 DRAFT로 되돌린다(2027·2028 외 학년도는 넣지 않음). activate-all(학년도)이 그 학년도 유튜브 항목도 승격한다. 시드 최상위 `official_knowledge`(`[{id, academic_year, title, content, tags, category?, source_url}]`, 교육부·평가원·대교협 등 공식 기관의 제도 발표 정리, buildit-admissions `data/seed/reform_2028`)는 지식 항목(sourceClass=OFFICIAL, role=FACT, dedupKey `official:{id}`, 2027은 yearConfirmed=true·2028은 false, DRAFT)으로 넣고 같은 id면 제목·본문·출처가 바뀐 경우에만 갱신해 DRAFT로 되돌린다(2027·2028 외 학년도는 넣지 않음). activate-all(학년도)이 그 학년도 official 항목도 승격한다. 응답 `youtubeKnowledge` 건수에 official 항목도 더한다(2026-11). 시드 최상위 `prior_results`(지난해 입시결과 행, 형식은 DOMAIN.md "지난해 입시결과")는 `admissions_prior_results`에 자연키(대학·결과학년도·트랙·군·전형·모집단위·지표명) 기준으로 넣는다 — 새 행은 DRAFT, 값·출처가 바뀐 행만 갱신해 DRAFT로 되돌리고, 같으면 그대로 둔다(2026-11). 시드 최상위 `jeongsi_formulas`(정시 수능 환산 계산식, 형식은 DOMAIN.md "정시 수능 환산 계산식")는 `admissions_jeongsi_formulas`에 (대학·학년도·formula_key) 기준으로 넣는다 — 새 행 DRAFT, 내용·출처가 바뀐 행만 갱신해 DRAFT, 해석되지 않는 계산식이 있으면 시드 전체 거절(2026-11). 응답 `{universities, materials, departments, types, schedules, skippedUnknownYear, departmentsUpdated, typesUpdated, schedulesArchived, supersededArchived, schedulesSourced, youtubeKnowledge, priorResults, priorResultsUpdated, jeongsiFormulas, jeongsiFormulasUpdated, susiMinimums, susiMinimumsUpdated, status}`(시드 최상위 `susi_minimums`는 `admissions_susi_minimums`에 대학·학년도·rule_key 기준으로 넣는다)(`priorResults`=새로 넣은 입시결과 행, `priorResultsUpdated`=값이 바뀌어 DRAFT로 되돌린 행). 관리자 화면은 시드 파일을 여러 개 골라 이름순으로 하나씩 차례로 적재할 수 있다(파일마다 이 API를 한 번씩 호출, 실패하면 그 파일에서 멈추고 앞 파일 결과를 보여 줌, 2026-11). 입시결과 중복 판정은 그 시드에 나온 대학의 기존 행만 읽는다. 적재는 한 번에 하나만 받는다: 진행 중에 다시 요청하면 `409 {status:"ALREADY_RUNNING"}`(2026-11 — 같은 적재가 겹치면 두 번째가 대학명 중복 키로 실패하던 문제). 관리자 화면은 적재 중 파일 선택·적재 버튼을 잠그고, 적재가 끝나면 파일을 새로 골라야 버튼이 다시 켜진다. 사실 검색은 질문에 캠퍼스가 없으면 서울(본교) 행을 먼저 근거로 쓴다(근거 상한 때문에 다른 캠퍼스 행이 본교 행을 밀어내지 않게). 질문이 캠퍼스를 말했고(예: "한양대 ERICA", "에리카", "중앙대 다빈치") 그 캠퍼스가 별도 대학 항목이면 같은 대학의 다른 캠퍼스 항목은 근거에서 뺀다. 운영 반영 순서: load/seed → activate-all(학년도) → knowledge/build → activate-all(학년도, 새 지식 항목 승격) → knowledge/reindex `{mode:"ALL"}`(본문이 바뀐 항목은 MISSING으로는 다시 임베딩되지 않는다).
- `POST /api/admin/admissions/knowledge/build`: ADMIN 전용. 구조화 자료(전형·일정) 행을 지식 항목으로 변환한다. 지난해 입시결과는 지식 항목으로 만들지 않는다(2026-11 개정 — 상담은 입시결과 행을 대학 단위로 직접 조회하므로 항목·임베딩이 쓰이지 않음. 이전에 만든 `prior:` 항목은 남아 있어도 재색인 대상·검색 인덱스에서 빠진다). 공식자료(material)는 항목으로 만들지 않는다(제목만으로 FACT가 되는 것을 막기 위함). 전형 항목 본문에는 제출서류가 들어간다. body 없음. 행 1건→항목 1건, dedupKey(`type:{대학ID}:{학년도}:{전형ID}`·`schedule:{대학ID}:{학년도}:{일정ID}`) 기준 멱등 — 새 항목은 DRAFT(자동 승격 없음), 본문이 바뀐 항목만 내용 갱신+version 증가(승격 상태 보존), 같으면 그대로 둔다. **백그라운드 작업**(2026-11): 응답은 즉시 `202 {status:"STARTED", running, lastRun}`, 이미 실행 중이면 `409 {status:"ALREADY_RUNNING"}`. 결과는 `GET /api/admin/admissions/knowledge/build/status` → `{running, lastRun:{result:RUNNING|COMPLETED|ERROR, startedAt, finishedAt, created, updated, unchanged, error}}`(메모리 기준, 재시작 시 사라짐 — 생성은 멱등이라 다시 실행해도 된다). 관리자 화면은 3초마다 상태를 확인해 결과를 보여 준다(이전에는 동기 실행이라 5분을 넘기면 504).
- `POST /api/admin/admissions/knowledge/reindex`: ADMIN 전용. 지식 항목 임베딩(문서 모드 `task=document`, 768차원, L2 정규화 후 저장). body `{mode?:"MISSING"|"ALL"|"ITEM", knowledgeId?}`. 재색인·진행률·검색 인덱스 모두 `prior:` 항목은 제외한다(2026-11). **MISSING(기본: ACTIVE 중 현재 모델 버전 임베딩이 없는 항목만)·ALL은 백그라운드 잡**으로 실행한다 — 응답은 즉시 `202`(`status:"STARTED"`) + 현재 진행 상태(아래 status 응답과 동일, `mode` 포함), 이미 실행 중이면 `409`(`status:"ALREADY_RUNNING"`, 새로 시작하지 않음), 대상이 없으면 `200`(`NOTHING_TO_DO`). ITEM은 동기 실행(기존 응답 `{mode, requested, embedded, skipped, failed, failures[], vectorIndexSize, status}`, `knowledgeId` 필수·아니면 `400`). mode 값이 잘못되면 `400`. 항목마다 즉시 커밋하고 `(knowledge_id, model_version)` upsert라 재실행·중단·앱 재시작 후에도 완료분은 유지되고 중복 행이 생기지 않는다. 재시도는 MISSING 재실행(실패·미완료 항목만 대상). 일시 장애(503·타임아웃·연결 오류)는 항목당 `app.admissions.embedding.index-retries`회 backoff 재시도하며 질문용 서킷브레이커와는 분리되어 있다(재색인 타임아웃 `index-timeout-ms`, 항목 간 쉼 `index-pause-ms`).
- `POST /api/admin/admissions/retrieval-check`: ADMIN 전용 근거 검색 시험(2026-12). body `{questions:[질문, …](1~100개), academicYear?}`. 질문마다 코디 `admissions_search`와 같은 `AdmissionsChatService.retrieve`를 불러 `{count, results:[{index, question, ok, message, noEvidence, academicYear, evidence, notes, sources}]}`를 돌려준다. LLM 호출·상담 기록·DB 변경 없음(질문 임베딩 호출은 검색과 같음). 질문이 없거나 100개 초과면 400. 평가 문항(eval_2028 등)으로 자료 적재 전후 검색 품질을 비교할 때 쓴다.
- `GET /api/admin/admissions/knowledge/reindex/status`: ADMIN 전용. `{total, done, missing, indexSize, indexReady, running, cancelRequested, lastRun}` — total/done/missing은 DB 기준(ACTIVE 항목 vs 현재 모델 버전 임베딩; 앱 재시작 후에도 유지), running/lastRun(`mode,result:RUNNING|COMPLETED|CANCELLED|ERROR,startedAt,finishedAt,total,processed,embedded,failed,currentId,failures:{knowledgeId:사유}`)은 메모리 기준(재시작 시 `lastRun=null`, 실패 사유는 로그 `admissions reindex item failed`에도 남는다).
- `POST /api/admin/admissions/knowledge/reindex/cancel`: ADMIN 전용. 실행 중인 재색인에 중단을 요청한다(현재 항목까지 마치고 멈춤). 응답 `{cancelRequested:boolean}`.
- 학과·전형·일정의 연결 원문 및 연결된 지식 원문도 ACTIVE·동일 학년도여야 답변 근거로 검색한다. DRAFT·REVIEW 제외, 테스트 시드 자동 적재 없음.
- 배포 후 운영 계정 검증 및 운영 자료 승인/적재는 별도 승인 범위. 개발·CI는 격리 DB만 사용한다.

### AcademyCraft 공통 인증 게이트웨이 (병합·운영 활성화 별도 승인)
- `GET /academycraft`: 기존 BuildIt 로그인으로 진입. ADMIN/TUTOR 전용 학원 대시보드(다른 역할 차단).
- `/academycraft/screens/**`, `/academycraft/components/**`, `/academycraft/api/rea/**`: 로컬 8082의 허용된 정적 화면·학생·반·출결·상담·공지·통계 API만 중계. 원래 서비스 URL과 로그인 정책은 변경하지 않음.
- 현재 BuildIt 회원 역할을 DB에서 재확인하고 매 요청 사용자·소유 학원·본문·경로를 30초 HMAC 서명. 브라우저에는 별도 인증 정보나 서명키를 전달하지 않음. 외부 Origin 쓰기 차단.
- **AI 에이전트 정확 경로 5개(P1-b, 병합·운영 활성화 별도 승인)**: `GET /academycraft/api/rea/{id}/agent/tools`, `POST …/agent/execute`, `GET …/agent/plans/{uuid}`, `POST …/agent/plans/{uuid}/approve`, `POST …/agent/plans/{uuid}/cancel`만 중계한다(메서드까지 일치, 와일드카드·접미 경로·쿼리 문자열 불가). 쓰기 요청은 같은 출처(Origin) 검사 + `application/json` 필수 + 본문 16KB 이하. 서명된 신원에 `agentProtocol`(현재 1)을 담아 AcademyCraft 가 같은 버전일 때만 에이전트 경로를 처리한다 — 두 서비스 버전이 다르면 에이전트 경로만 403 으로 안전하게 실패하고 기존 업무 경로는 영향이 없다. **경로 허용은 권한 검증을 대체하지 않는다**: BuildIt 로그인·ADMIN/TUTOR 재확인·서명은 그대로이고, 학원·회원 연결·원장/강사 권한·승인 프로토콜(서버 보관 계획, 단일 실행, 10분 만료)은 AcademyCraft 가 매 요청 검증한다. 쓰기 승인은 `writeApproved` 불리언이 아니라 계획 ID + 계획 해시로만 이루어진다. 상세: AcademyCraft 저장소 `docs/agent-approval.md`(승인 프로토콜·버전 불일치 표·배포 순서), 설계 배경은 PR #826(`docs/academycraft/`).
- `ACADEMYCRAFT_GATEWAY_SECRET`은 두 프로세스의 별도 보호된 환경 설정에 같은 32바이트 이상 랜덤 값으로 설정해야 함. 기본 비활성(미설정 503). 기존 JWT 비밀키 재사용 금지.
- AcademyCraft의 `ACADEMYCRAFT_BUILDIT_BINDINGS`는 명시 승인된 BuildIt userId/role/builditAcademyId와 기존 AcademyCraft academyId/memberId 또는 studentId의 연결 목록. 이름이나 동일 ID 추정 매핑, 자동 회원·학원 생성 없음. 비밀번호·권한 변경 없음.
- 운영 데이터·환경 변경 및 배포는 PR 승인 범위 밖. 초기 AcademyCraft 학원·회원이 비어 있으면 로그인 자격이 없는 내부 소속 레코드 준비 범위를 별도로 승인받아야 하며, 이번 코드가 생성하지 않음.
ADMIN은 승인된 소속 목록에서 관리 학원을 선택한다. 선택값은 권한 근거가 아니며 AcademyCraft가 매 요청 실제 활성 소속·역할·학원 범위를 검증한다. 권한 변경은 보호된 소속 설정 검토로만 수행하고 기존 회원 역할을 변경하지 않는다.

## AcademyCraft 도움말 (2026-10, Draft)
| Method | Path | 권한 | 설명 |
|---|---|---|---|
| GET | `/help/academycraft`, `/help/academycraft/{slug}` | ADMIN·TUTOR (비로그인 HTML은 로그인 안내 302) | 도움말 SSR. 역할 전용 문서는 타 역할 404 |
| POST | `/api/help/academycraft/ask` | ADMIN·TUTOR | body `{question}`(≤300자). 읽기 전용 검색·안내, 사용자당 분당 20회(429). 응답 `{intent,text,sources[],grounded,writeBlocked}` |

## AI AGENT 제작 스튜디오 및 통합 MCP (미배포)

`GET /ai-agent-studio`는 로그인과 프로젝트 제작 권한이 필요하다. ADMIN은 프로젝트 개설·멤버 권한을 관리한다. 상태 변경은 정확한 same-origin을 요구하며 MCP bearer token으로 사용할 수 없다.

- **접근 권한(서버 강제)**: `/ai-agent-studio`, `/studio-projects`, `/api/studio/**`(파일 다운로드·미리보기·MCP 내부 호출 포함)는 SecurityConfig에서 `StudioAccessGuard`로 **ADMIN 역할 또는 운영 계정 `modu`**만 통과한다. `modu`는 loginId 문자열이 아니라 저장소에서 조회한 실제 `users.user_id`로 판정한다. 그 외 회원(STUDENT·다른 학원 TUTOR·CREATOR)은 초대 행이 있어도 403. 비로그인은 API 401, 화면은 `/?login=required&returnUrl=...` 로그인 안내. 로그인했으나 권한이 없으면 화면은 안내 페이지(403). 기존 `studio_members` 행은 삭제하지 않는다.
- **modu 권한**: 초대 행이 없으면 모든 프로젝트에서 `EDITOR`(조회·업로드·버전 작성). 승인(APPROVER)은 ADMIN이 접근 관리(`POST /api/studio/members`)로 부여한 경우에만. 프로젝트 개설·제목·보관·초대·접근 관리·536 자료 등록은 계속 ADMIN 전용이다. modu에게 ADMIN 역할을 부여하지 않는다.
- `GET /api/studio-access`: 로그인한 누구나 `200 {"allowed": boolean}`으로 본인의 제작소 접근 여부만 받는다(홈·대시보드 링크 표시용). 비로그인 401.
- 설정: `app.studio.access.operator-login-id`(기본 `modu`), `app.studio.access.operators-only`(기본 `true`, 격리 테스트에서만 `false`).

| 경로 | 메서드 | 계약 |
|---|---|---|
| `/api/studio/project` | GET / POST | 현황 / ADMIN 개설, 14화·EP01 68컷 업로드 대기 구조 |
| `/api/studio/revisions` | GET / POST | episode·kind·q·offset·limit(1~200) 검색 / parentId 기반 append-only 버전. workStatus가 REVIEW·READY면 저장과 함께 새 버전이 승인본(`approved_id`)이 되고 `AUTO_APPROVE` 이벤트가 남는다(2026-12-29). WAITING·WORKING·FAILED는 앞 승인본 유지. `naesin-*`·`student-roster`·`academy-relocation` 프로젝트는 자동 승인하지 않는다 |
| `/api/studio/cuts?episode=1` | GET | 전체 컷별 최신 head. 버전 목록 200건 제한과 분리 |
| `/api/studio/revisions/{id}/restore` | POST | EDITOR/APPROVER, `{expectedHead,label}` CAS 검사 후 이전 원문·파일을 참조하는 새 USER_EDIT 버전. 원본 불변, 새 버전이 바로 승인본이 된다(앞 버전으로 되돌리기) |
| `/api/studio/imports/ep01` | POST | `{fileId}` 보관한 JSON/ZIP source. 1~68컷 필수·중복/누락/잘못된 ZIP 거부, 전체 검증 후 한 DB 트랜잭션으로 새 버전 68개. 새 버전은 자동 승인 |
| `/api/studio/revisions/{id}` | GET | 권한 있는 버전 원문·승인 포인터 |
| `/api/studio/revisions/{id}/review` | POST | APPROVER의 APPROVE/REJECT/REQUEST_CHANGES와 메모. 새 버전은 등록 때 자동 승인되므로, APPROVE는 앞 버전이나 예전 미승인 자료를 승인본으로 고를 때 쓴다 |
| `/api/studio/compare?left=&right=` | GET | 두 실제 버전 비교 |
| `/api/studio/catalog` | GET | 프로젝트 권한을 재검사하는 읽기 전용 통합 목록. 연결된 버전 + 미연결 원본, 최신순. section=materials/review, episode=전체(빈 값)/common/1~14, kind, media=VIDEO/IMAGE/AUDIO/DOCUMENT/PACKAGE, status=PENDING/APPROVED/CHANGES/REJECTED/UNASSIGNED, versions=latest/all, q(제목·자료 키·버전·파일명·SHA·본문·대사·연출, 200자), limit=1~100(기본40), offset. latest는 최신본과 현재 승인본을 함께 보존해 표시. 저장소 키·본문을 목록에 반환하지 않음. DB·파일·승인 포인터 변경 없음 |
| `/api/studio/files` | GET / POST | 보관 목록 / multipart PDF·HTML·JSON·MD·ZIP·PNG·MP4, 100 MiB, SHA-256 중복 검사 |
| `/api/studio/files/{id}` | GET | storage key 제외 파일 메타데이터 |
| `/api/studio/files/{id}/content` | GET | 원본 bytes, attachment·no-store·nosniff·CSP sandbox |
| `/api/studio/files/{id}/stream` | GET | 영상·음악(MP4·MOV·WAV·MP3·FLAC) HTTP Range 재생. `bytes=a-b`·`a-`·`-n` 한 구간, 응답 최대 4 MiB/요청(206 + Content-Range), Range 없으면 200 전체 스트리밍, 범위 밖 416, 그 외 형식 415. 원본을 메모리에 올리지 않음(S3 ranged GET), 동시 6건 |
| `/api/studio/files/{id}/text` | GET | 20 MiB 이하 PDF/텍스트·ZIP 목록 열람, ZIP 해제·스크립트 실행 없음 |
| `/api/studio/events` | GET | 작업·검수·승인 이력 |
| `/api/studio/members` | GET / POST | ADMIN 전용 명시적 제작 담당자 권한·폐기 |
| `/api/studio/assets` | GET | 작업 ID별 최신 버전 목록: workId·revisionId·version·file{url,sha256,format,sizeBytes}·reviewStatus(APPROVED / HUMAN_* / REVIEWED_* / UNREVIEWED). episode·kind·workId·q·limit(1~100) |
| `/api/studio/assets/{workId}/versions` | GET | 전체 버전·검수 보고서·수정 작업·사람 결정 |
| `/api/studio/reviews` | GET / POST | 검수 보고서 조회 / EDITOR+ 등록 `{revisionId,verdict(PASS·NEEDS_CHANGES·COMMENT),summary,issues[{severity,description,timecode?,cutNumber?,segment?,suggestion?}],idempotencyKey?}`. 승인 포인터 불변 |
| `/api/studio/tasks` | GET / POST | 수정 작업 조회 / 생성 `{workId,revisionId?,reviewId?,title,instructions,assignee(CLAUDE·CHATGPT·HUMAN),idempotencyKey?}` |
| `/api/studio/tasks/{id}/status` | POST | `{status(IN_PROGRESS·DONE·CANCELLED),resultRevisionId?,note?}`. 종료 작업 재변경 409, `TASK_STATUS` 이력 |
| `/mcp/studio/files` | POST | MCP OAuth Bearer(`studio:read`+`studio:propose`) multipart 업로드(≤100 MiB). 쿠키 인증 불가. 필드 workId·versionLabel·changeNote·file, 선택 projectId·expectedHeadRevisionId·title·kind·episode·cutNumber·taskId. 서버 SHA·형식 검증 후 AI_PROPOSAL 새 버전 |
| `/mcp/studio/uploads` | POST | `begin_studio_upload` 도구가 발급한 1회용 티켓(`X-Studio-Upload-Ticket` 헤더, 10분, 한 번만, 서버에는 SHA-256만 보관)으로 원본 bytes를 그대로 받는다(`application/octet-stream`, multipart 아님, ≤100 MiB, 상한을 넘으면 읽기 중단 413). Authorization·쿠키 불필요. 업로드 정보(workId·versionLabel·changeNote·filename·선택 인자)와 연결(grant)은 티켓 발급 때 정해지고, `upload_studio_asset`과 같은 서비스로 AI_PROPOSAL 새 버전 등록 → 같은 응답. 티켓 없음·만료·재사용 401 `invalid_or_expired_upload_ticket`. `mcp_audit` tool `studio_ticket_upload` |
| `/mcp/csat-bank/exam-materials?material_type=&school=&grade=&year=&semester=&exam=&subject=&title=&filename=` | POST | `begin_csat_bank_upload` 표로 내신 Wiki에 학교 자료 파일 원본 bytes(20 MiB 이하) 한 개를 새로 등록한다. `material_type`은 `PAST_EXAM`·`EXAM_ANALYSIS`·`SCHOOL_PRINT`만(그 밖은 400 `invalid_material_type`), 학생 자료는 받지 않는다. 표를 받은 연결의 사람 신원으로 Wiki `POST /api/exam-materials`에 전달하고 Wiki 응답(201)을 그대로 돌려준다. 고치기 없음. audit `wiki_exam_material` |
| `/mcp/csat-bank/exam-materials/{id}/remove?title=` | POST | 같은 표(ADMIN만)로 내신 Wiki의 학습자료(`SCHOOL_PRINT`) 하나를 지운다. Wiki `DELETE /api/exam-materials/{id}?title=`로 전달하며, 제목이 다르거나 기출·분석이면 409, 없으면 404. 되돌릴 수 없다. audit `wiki_exam_material_remove` |
| `/mcp/csat-bank/exam-originals?title=&grade=&doc_type=&subject=&year=&month=&filename=` | POST | 같은 표로 모의고사 위키 자료 파일 한 개를 공개 등록한다(관리자 연결만, 그 밖은 403 `admin_only`). `POST /api/admin/wiki/originals`와 같은 검사·저장. `subject`는 `ENGLISH`·`KOREAN`·`MATH`·`SOCIAL`·`SCIENCE`. audit `wiki_exam_original` |
| `/mcp/csat-bank/wiki-materials/{id}` | GET | 같은 표로 모의고사 위키 분석 자료(워크북·예상문제) 파일 한 개를 원본 bytes로 읽는다(관리자 연결만). 공개 상태인 자료만, `application/octet-stream`·`attachment`·`no-store`. 다운로드 통계에는 넣지 않는다. audit `wiki_analysis_material_read` |
| `/mcp/csat-bank/wiki-materials?title=&description=&grade=&year=&semester=&exam=&subject=&filename=` | POST | 같은 표로 다듬은 자료 파일 한 개를 모의고사 위키 분석 자료에 **숨김으로** 등록한다(관리자 연결만). `POST /api/admin/wiki/analysis-materials`와 같은 검사·저장. audit `wiki_analysis_material` |
| `/mcp/csat-bank/cross-review?title=` | POST | 같은 표로 만든 문제지·정답·해설 글 파일(UTF-8, 20만 자 이내)을 다른 AI에게 읽혀 `{"findings":"…"}`로 지적을 받는다(관리자 연결만). `f2r_pc_task_cross_review`와 같은 검토이며 글은 저장하지 않는다. 글이 없거나 길면 400, 연결이 없거나 실패하면 503. audit `factory_cross_review` |
| `/mcp/csat-bank/passages` | POST | 같은 표로 영어 지문 해설 묶음(JSON 배열, 항목마다 `book, source, no, title_ko, passage, sentences[]` 필수)을 학생 코디가 찾아 쓰는 자료에 넣는다(관리자 연결만). 같은 `source`·`no`는 새 내용으로 바꾼다. 200 `{saved}`, 형식 오류 400. |
| `/mcp/csat-bank/items`, `/mcp/csat-bank/variants`, `/mcp/csat-bank/audio?bank_key=` | POST | `begin_csat_bank_upload` 도구가 발급한 표(`X-Csat-Bank-Ticket` 헤더, 30분, 여러 번 사용, 연결당 2개, 서버에는 SHA-256만 보관)로 수능영어 Wiki ⑥ 유형별 문제은행에 넣는다. items는 `{"items":[...]}` JSON(500개씩), variants는 `{"items":[{bank_key, variant}]}` JSON(500개씩, Wiki `POST /api/csat/bank/variants`로 전달, audit `csat_bank_variants`), audio는 mp3 원본 bytes(`audio/mpeg`, 서버가 Wiki용 multipart로 감싼다) 또는 multipart `file` 한 개. `bank_key`는 쿼리 문자열에서 직접 읽는다(multipart 본문 선소비 방지). 요청당 20 MiB 이하(빈 본문·초과 413). 표를 받은 연결의 사람 신원으로 Wiki `POST /api/csat/bank/items`·`PUT /api/csat/bank/audio`에만 전달하고 쓰기 권한(원장 작업 공간)은 Wiki가 판단한다. 지우기 없음. 표 없음·만료 401 `invalid_or_expired_csat_bank_ticket`. Authorization·쿠키 불필요(`/api/**` 출처 확인 필터 밖). `mcp_audit` tool `csat_bank_items` |
| `/api/studio-agent/files/{id}/content` | GET | 브라우저 없는 AI 작업 세션용 원본 내려받기. `Authorization: Bearer <STUDIO_AGENT_TOKEN>`만 받음(쿠키 불가). `projectId` 선택. 토큰 미설정 404, 불일치 401, 동시 2건(초과 429). 운영 계정(`app.studio.agent.login-id`, 기본 modu) 권한으로 처리 |
| `/api/studio-agent/files` | POST | 같은 토큰으로 multipart 업로드(≤100 MiB). 필드·검증은 `/mcp/studio/files`와 같고 항상 AI_PROPOSAL·REVIEW 새 버전(client `studio-agent-token`). 승인·삭제·공개 없음. 설정: [STUDIO_AGENT_TOKEN](studio-collaboration/STUDIO_AGENT_TOKEN.md) |
| `/api/studio/cleanup/candidates` | GET | 폐지 후보. `candidates[{revisionId,workId,version,kind,filename,sizeBytes,createdAt,reason,fileShared}]`, 기준에는 맞지만 막힌 `blocked[{…,blockedBy}]`, `itemCandidates[{workId,versions,sizeBytes,kind,reason}]`(최신본 보호에만 걸려 작업 ID 전체 보관이 가능한 것), `freeableBytes`, `holdDays`(14). 후보 기준: 최신본보다 앞선 버전 중 AI NEEDS_CHANGES·감독 반려/수정 요청·FAILED, S11 r1~r10 시험 자료. 프로젝트 담당자 조회 |
| `/api/studio/cleanup/archived` | GET | 보관함. `archivedAt`·`archivedBy`·`archiveReason`·`purgeableAt`·`purgeable` |
| `/api/studio/cleanup/log` | GET | 정리 기록(최근 500건): action ARCHIVE·RESTORE·PURGE, revision_id, item_key, label, file_id, bytes_freed, reason, note, actor_id, created_at |
| `/api/studio/cleanup/archive` | POST | **ADMIN만**. `{revisionIds[1~200], note(감독 확인 메모, 필수)}`. 자동 차단 대상은 `skipped[{revisionId,reason}]`로 돌려주고 나머지만 보관 → `{archived, skipped}` |
| `/api/studio/cleanup/archive-items` | POST | **ADMIN만**. `{workIds[1~200], note}`. 감독이 지정한 작업 ID를 최신본까지 전체 보관(archive_scope ITEM). 사람이 고른 승인본·원본·진행 중 JOB·기준 자료·다른 작업 ID의 참조가 하나라도 있으면 그 작업 ID는 `skipped[{workId,reason}]`. 자동 승인본은 막지 않고, 보관하면서 승인을 비운다 → `{archived[{workId,revisionIds}], skipped}` |
| `/api/studio/cleanup/restore` | POST | **ADMIN만**. 같은 형식. 보관함에서 되살림(전체 보관으로 비운 자동 승인은 최신본에 다시 붙는다) → `{restored, skipped}` |
| `/api/studio/cleanup/purge` | POST | **ADMIN만**. 같은 형식. 보관 14일이 지났고 여전히 차단 대상이 아닌 버전만 영구 삭제(되돌릴 수 없음) → `{purged[{revisionId,fileDeleted,bytesFreed}], skipped, bytesFreed}`. 정책은 [DOMAIN.md](DOMAIN.md) Studio 절 |
| `/api/studio-agent/cleanup/candidates`, `/api/studio-agent/cleanup/log` | GET | 같은 토큰(`STUDIO_AGENT_TOKEN`)으로 후보·기록만 읽는다(감독 보고용). 보관·삭제 실행 경로는 토큰으로 열지 않는다 |

AI 협업 MCP 도구(기존 `/mcp`): `list_studio_assets`·`read_studio_asset`·`get_asset_versions`·`list_studio_tasks`(studio:read), `submit_studio_review`·`create_studio_task`·`upload_studio_asset`(`file` 또는 `contentBase64` 중 하나)·`begin_studio_upload`·`begin_csat_bank_upload`·`update_studio_task`(별도 동의 `studio:propose`). `begin_csat_bank_upload`(인자 없음)는 수능영어 Wiki 문제은행 업로드 표 `{items_url, audio_url, ticket_header, ticket, max_bytes_per_request, expires_in_seconds, curl_items, curl_audio}`를 돌려준다. `begin_studio_upload`는 셸이 있는 클라이언트(Claude Code 등)가 큰 파일을 base64 없이 올리는 1단계로, `upload_studio_asset`과 같은 인자(내용 제외, `filename` 필수)를 받아 `{upload_url, ticket_header, ticket, max_bytes, expires_in_seconds, curl}`을 돌려준다. 연결당 미사용 티켓 8개까지(초과 429), 서버 메모리 보관(재시작 시 미사용 티켓 소멸). `upload_studio_asset`의 `file`은 호스트가 넣어 주는 파일 객체 `{download_url,file_id,mime_type?,file_name?}`이다(도구 `_meta["openai/fileParams"]=["file"]`, ChatGPT 대화 속 생성 이미지 포함). 서버가 https·허용 호스트(`app.mcp.file-param-hosts`, 기본 `oaiusercontent.com,openai.com` 접미사)·공인 IP(리다이렉트 3회까지 매 hop 검사)일 때만 직접 받고, 100 MiB(`app.mcp.file-param-max-bytes`)에서 자른다. `contentBase64`는 디코딩 후 8 MiB 이하. `filename`이 없으면 `file.file_name`을 쓴다. 전송 크기 초과(413 `body_too_large`)도 `mcp_audit`에 `transport_body_too_large`로 남는다. 승인·삭제·복원·공개 도구는 없다. 업로드 허용 형식은 PDF·HTML·JSON·MD·MD5·ZIP·PNG·JPG·WEBP·MP4·MOV·WAV·MP3·FLAC(서명 검사). 절차·운영 활성화: [CHATGPT_STUDIO_CONNECTION](studio-collaboration/CHATGPT_STUDIO_CONNECTION.md).
| `/mcp` | POST | stateless Streamable HTTP JSON-RPC, bearer 전용, 읽기 도구만 제공 |
| `/mcp/jipijigi` | POST | 「F2R 지피지기」 전용 연결(2026-12-23 원장 지시). `/mcp`와 같은 JSON-RPC지만 `newstart_case_search`·`newstart_case_read`(회원이 동의하면 `codi_phone_step`)만 보이고 실행된다. 범위가 넓은 연결로 불러도 지피지기 범위로 줄여 쓰고, `newstart:read`가 없으면 403. 뮤즈는 연결 창의 「클라이언트 ID」에 `f2r-meta-ai`를 넣어야 하므로 회원 연결 안내가 그 값과 복사 단추를 보여 준다. 동의 화면은 「지피지기 연결하기」 단추 하나이며 감사회원이 아니면 회원 확인 안내만 나온다. `resource`는 `<base>/mcp/jipijigi`이고 code 교환 때 같은 값이어야 한다. 인가 요청의 `state`는 구글 중계의 긴 값을 받도록 8,000자까지 허용하고, `invalid_request`로 거절하면 어느 칸 때문인지(값은 빼고 `state` 길이와 자원 주소만) 서버 기록에 남긴다 |
| `/mcp/pc` | POST | 「F2R PC 코디」 전용 연결(2026-12-25). `/mcp`와 같은 JSON-RPC지만 `codi_pc_step` 하나만 보이고 실행된다. `/mcp`에서 PC 도구를 받지 못하는 비서(챗지피티)용. ADMIN과 `coord:draft`가 아니면 403. `resource`는 `<base>/mcp/pc` |
| `/.well-known/oauth-protected-resource/mcp` | GET | RFC 9728 resource metadata |
| `/.well-known/oauth-protected-resource/mcp/pc` | GET | PC 코디 전용 주소의 resource metadata |
| `/.well-known/oauth-protected-resource/mcp/jipijigi` | GET | 지피지기 전용 주소의 resource metadata |
| `/.well-known/oauth-authorization-server` | GET | OAuth metadata, S256 PKCE·DCR 지원 |
| `/mcp/oauth/register` | POST JSON | 정확한 redirect URI 허용 목록의 public client 등록 |
| `/mcp/oauth/authorize` | GET / POST form | 기존 홈페이지 로그인·일회용 동의 nonce·서비스 범위 승인. **동의 화면은 요청 `scope`와 상관없이 이 계정이 허용할 수 있는 범위 전부(`McpOAuth.scopes(principal)`, 운영 허용 목록·역할 반영)를 보여 주고, 요청한 범위(요청에 scope가 없으면 `catalog:read`·`studio:read`)와 `offline_access`(「30일 동안 연결 자동 갱신」)를 미리 체크한다(2026-12-12).** 「코디 연결하기」 묶음 버튼(`CODI_PRESET`)은 Claude 앱 맞춤 커넥터(callback `https://claude.ai/api/mcp/auth_callback`)와 코디 앱 고정 client(`f2r-codi-agent`)에만 보이고, 그 밖의 비서(Muse·ChatGPT 등)는 버튼 없이 범위 목록이 펼쳐진 채 나온다. POST `scopes`는 원장이 고른 그대로 발급하며 요청 scope의 부분집합일 필요가 없다(RFC 6749 §3.3). 검사: 비어 있으면·`scopes(principal)` 밖이면 400 `invalid_scope`, 민감 범위는 `sensitiveAcknowledged=true` 없으면 400 `sensitive_data_acknowledgement_required`. GET 요청의 알 수 없는 scope는 400 `invalid_scope`, 운영 허용 목록 밖의 알려진 scope는 요청에서 조용히 뺀다. token 응답의 `scope`, refresh 발급(`offline_access` 선택 시에만), refresh 후 범위, MCP 도구 목록은 모두 발급된 범위(`mcp_grants.scopes`)를 따른다 |
| `/mcp/oauth/token` | POST form | code 교환·resource audience 검사·refresh 교체. 모든 클라이언트는 공개 클라이언트(PKCE 필수)라 `client_secret`(본문)·`Authorization: Basic`의 비밀값은 받더라도 버린다 — Basic은 `client_id`만 읽고, 본문 `client_id`와 다르면 400 `invalid_client` |
| `/mcp/oauth/revoke` | POST form | 해당 token의 연결 폐기 |
| `/mcp/connections` | GET | 본인 연결·범위·만료·폐기 화면 |
| `/api/mcp/connections/{id}/revoke` | POST | 기존 사용자 세션의 본인 연결 폐기 |
| `/api/mcp/worker-connection` | GET | 「자동 제작 연결」 상태 `{connected,label("연결됨"\|"끊김"),reason(끊긴 이유 한 줄\|null),repo,testSentAt,testPassedAt,claudeNote("Claude 토큰은 GitHub에서 직접 관리합니다"),legacyNote(예전에 F2R이 넣었던 Claude 토큰 secret 정리 안내 한 줄\|null)}` — 토큰 값 없음. `no-store`, 비로그인 401·관리자 아님 403 |
| `/api/mcp/worker-connection` | POST JSON | GitHub 호출 토큰 붙여 넣기·다시 연결. body `{"githubToken"?: string}`(처음에는 필수, 다시 연결 때 빈 칸은 저장값 유지) → 위 상태. 저장 직후 `GET /repos/{repo}`로 볼 수 있는지만 확인하고(secret은 쓰지 않음), 실패하면 `connected:false`+이유. **Claude 토큰 필드(`claudeToken`·`CLAUDE_CODE_OAUTH_TOKEN` 등)가 값과 함께 오면 아무것도 저장하지 않고 400**(F2R은 Claude 구독 토큰을 받지 않는다, 빈 값은 무시). 같은 출처만, 관리자만, 토큰 모양 아님 400 |
| `/api/mcp/worker-connection/test` | POST | 「시험 실행」: 해 없는 시험 작업(kind `TEST`)을 보낸다 → `{sent, message, status}`. 저장된 값 없음 400. 같은 출처만, 관리자만. 시험 세션이 실패를 알리면 끊김 이유가 「GitHub의 Claude 토큰이 없음(`claude_token_missing`)/만료되었을 수 있음 — GitHub에 직접 넣어 주세요」로 남는다 |
| `/api/codi-worker/report` | POST JSON | 클라우드 작업 세션의 마지막 알림. `Authorization: Bearer f2rj_…`(그 작업의 작업 열쇠, 로그인 불필요) + body `{"outcome":"success"\|"failure"\|"cancelled"}` → 204. 열쇠는 폐기. 시험 작업 성공 = 연결됨 + 남은 작업 재호출, 실패 = 끊김(Claude 토큰). 실제 작업은 Claude 단계 실패 + 아직 대기 상태일 때만 끊김. 열쇠 무효·만료 401 |
| `/api/mcp/settings/wiki-auto-save` | POST | 본인 코디 설정 「제작 완료 후 내신 Wiki 자동 저장」 변경. body `{"enabled": true\|false}` → `{"wikiAutoSave": …}`. 같은 출처(Origin)만, 로그인 필요 |

**자동 제작 연결·클라우드 작업자 바로 깨우기(2026-12-11)**: 관리자가 `/mcp/connections` 「자동 제작 연결」에 작업자 저장소용 GitHub fine-grained 토큰(작업자 저장소 하나만 · Contents 읽기/쓰기 — repository_dispatch와 금고 백업)을 붙여 넣으면 코디 금고 키로 봉인 저장한다. **Claude 구독 토큰(`claude setup-token`)은 F2R이 받지도 보관·백업·전달하지도 않는다** — 원장이 작업자 저장소 GitHub secret `CLAUDE_CODE_OAUTH_TOKEN`에 직접 넣는다(2026-12-11 결정, 예전 #1690·#1691의 secret 동기화 삭제). 연결됨이면 제작 작업이 대기(처리 기기 CLOUD·ANY)로 만들어지거나 인강이 승인될 때 커밋 뒤 작업 열쇠(`f2rj_…`, 그 작업 하나·약 3시간, 서버에는 SHA-256만)를 만들어 `POST https://api.github.com/repos/{codi.worker.repo}/dispatches` `{"event_type":"f2r-work","client_payload":{"jobId","kind","token"}}`를 보낸다(저장소 기본 `woori73/f2r-worker`; 환경변수 `F2R_WORKER_REPO`·`F2R_WORKER_DISPATCH_TOKEN`이 있으면 그 값이 이김; 작업마다 동시 1건, 성공 시 `coord_job_events` actor `DISPATCH`, 일시 오류는 5분마다 재시도, 연결 없음이면 호출 없음). GitHub 401·403·404면 연결을 끊김(이유 한 줄)으로 바꾸고 작업은 대기열에 둔다. 다시 연결·시험 실행 성공 뒤 대기 중인 작업을 다시 부른다. `/mcp`는 OAuth access token 외에 `Authorization: Bearer f2rj_…`도 받는다 — 연결 주인(관리자) 계정으로 동작하고 범위는 그 계정이 일반 OAuth 연결에서 받을 수 있는 운영 허용 scope 전부(`McpOAuth.scopes(principal)`)라 `tools/list`·`tools/call`이 원장 연결과 같다. 기존 confirm_token·원장 승인 단계는 그대로다. 작업 id(`jobId`)를 받는 도구는 열쇠의 작업과 같은 학원의 작업만(아니면 `isError` `worker_job_other_academy`). 작업이 끝났거나(완료·실패·취소) 만료·폐기·주인이 관리자가 아니면 401. 내신 Wiki MCP `/problem-generator/wiki/api/mcp`도 같은 `Bearer f2rj_…`를 받는다 — F2R 프록시가 열쇠를 확인하고 Wiki에는 열쇠 대신 연결 주인 신원 서명 + 작업자 서명(`X-BuildIt-Worker-Time`·`X-BuildIt-Worker-Signature`, 5분)을 넘겨 API 키 없이 그 신원의 작업 공간으로 연다(무효 열쇠 401). `f2r_pc_task_request` 응답 message는 연결됨이면 바로 시작 안내, 끊김이면 끊김·다시 연결 한 줄이다. 대기 작업 보기·인강 현황에 `progress:"제작 시작됨"`(호출 성공), 끊긴 동안 `autoStart:"자동 시작이 끊겨 있습니다(이유)…"`가 붙는다. 작업자 저장소 설정: [codi/WORKER_WORKFLOW_r1.md](codi/WORKER_WORKFLOW_r1.md).

MCP 연결 유지(2026-12-04): access token 15분. `offline_access` 동의 시 refresh로 자동 갱신하며, refresh 성공마다 연결(`mcp_grants.expires_at`)을 `min(지금+30일, created_at+180일)`로 연장한다(쓰는 동안 유지·30일 미사용 시 만료·최대 180일). 최대 180일 7일 전부터 `tools/call` 성공 결과 `content` 끝에 다시 연결 안내 텍스트 블록을 붙인다. 비밀번호·권한 변경, 연결 해제, refresh 재사용 감지 시 즉시 끊는 규칙은 그대로다.

**코디 신규 학원 연결**: `POST /api/users/tutors`에 선택 필드 `academyName`(최대 100자)을 보내면 계정과 비공개 학원 작업본, 해당 학원의 Easy 사업체와 연결을 같은 트랜잭션으로 만든다. 일반 학원 생성 및 학원 작업본 생성도 사업체를 연결한다. `/mcp/connections`에서 Claude 커넥터 주소를 안내한다. 기존 학원에 연결된 사업체가 없으면 원장이 두 업무 범위 중 하나에 처음 동의할 때 자동으로 만든다.

- 위험 확인을 포함해 `coord:draft`에 동의한 TUTOR 원장은 자기 학원의 학생 검색·등록 초안(`f2r_student_change {action:CREATE,...}`), 초안 확인·상태 조회, 제작 요청·목록·대기 취소 및 사용량 조회를 할 수 있다. 학생 등록은 대화에서 동의한 뒤 `f2r_confirm {jobId, planHash}`으로 실행하며 새 학생을 같은 사업체에 연결한다. 등록·확정 전에는 학원 소유권과 연결을 검사한다.
- 제작은 TUTOR의 소유 학원에 귀속되고 F2R 클라우드 제작과 검수 작업자가 처리한다. 원장은 자기 요청만 조회하며, 완료된 파일은 `f2r_pc_task_list {includeDone:true}`에서 본다. 작업자용 가져가기·검수·완료와 게시 도구는 관리자 권한을 요구한다.
- 출결·채점·수납·학생부의 초안/확정 도구는 **모든 학원 원장(TUTOR)**과 관리자가 사용한다(2026-12-05). 원장은 자기 학원 사업체·자기 학원 반 학생만 다룬다(`allowedBusiness`·`requireLinkedStudent`; 출결 조회도 학생 연결을 먼저 확인). F2R 비용이 드는 인강(`f2r_lecture_*`)만 `app.mcp.tutor-user-ids` 시범 원장과 관리자로 제한한다. 안내문 초안은 `parent-notice:draft`, 장부 거래 저장은 `easy-collect:write`에 별도로 동의한다. 게시(제작 공장 작업자·게시 도구)는 TUTOR에게 열리지 않는다. MCP 서비스 검사에는 bearer 주체를 쓰고 요청 후 이전 SecurityContext를 복구한다.
- **원장 결정 2026-12-14 — 원장(TUTOR)은 코디로 자기 학원 전체를 관리한다. 학원 간 분리·비용 숫자는 유지.** `TUTOR_COORD_TOOLS`에 `f2r_class_list`·`f2r_class_change`(반 만들기·배정·이동·빼기·수업 요일)·`f2r_student_change`(UPDATE: 이름·학교·학년·재원 상태·메모)·`f2r_naesin_answer_key`를 더했고, `f2r_record_change {action:LESSON}`(학생부 수업 기록)도 연다. 학원은 언제나 로그인한 원장(principal)에서 정해지고 `businessId`는 자기 학원 사업체 중 고르는 선택자다(다른 학원 사업체 403, 다른 학원 반 `다른 사업체의 반`/`운영 중인 반을 찾을 수 없습니다`, 다른 학원 학생 `이 사업체에서 대상 학생을 찾을 수 없습니다`, 남의 초안 `본인 요청만 볼 수 있습니다`). 학생 원부(`easy_students`)는 학원 사이에 공유되므로 원장의 학생 정보·기본 수강료 변경은 그 학생의 기록이 자기 학원 사업체에만 있을 때만 초안·확인 두 번 모두 허용한다(`CoordStudentIdentity.requireOwnedOnly`, 다른 학원에도 기록이 있으면 403). 원장 초안은 MCP 길로만 만든다. 원장은 학생 정보 수정·반 변경·수업 요일·수업 기록도 10분 안에 `f2r_undo`로 되돌릴 수 있다(수납·채점은 종전처럼 화면에서 정정). 승인 카드(초안 → 대화 동의 → `f2r_confirm`)·제작/렌더 작업자 도구·인강 시범 목록·비용 상한은 그대로다. 테스트: `CoordinatorTutorOwnAcademyTest`.
- `f2r_usage_summary {}` → `{month, examSets, lectureMinutes, lectureSeconds, message}`. 학원 선택 인자를 받지 않는다. 완료 월은 한국 시간으로 집계하고, 제작은 검수 통과 완료 시 한 세트를 적립한다. 실패·취소·대기 작업은 합산하지 않는다. F2R 관리자의 실적은 사업체 1용 내부 계정으로 집계한다. 계량은 V1145 `codi_task_ledger`·`codi_usage_counter`를 재사용한다. 사용량은 표시용이다.
- **지문 해설서·워크북·기출예상문제지(2026-12-23)** — `coord:draft`에 동의한 모든 학원 원장(TUTOR)과 관리자. 글은 학원의 AI가 쓰고 서버는 검사·조판·보관만 한다(서버 AI 호출 없음). 영어 지문 하나씩 만든다.
  - `f2r_study_topic {query?, subject?: 국어|수학|통합사회|통합과학|물리학|화학|생명과학|지구과학, ids?[최대 20]}` (읽기, 2026-12-24, 과학 선택 과목 2026-12-26 추가) → 국어·수학·사회·과학 개념 찾기. `query`가 있으면 `{topics[최대 6: id, subject, book, unit, title, line, points, table, traps, ox, example?], more[{id, unit, title}], note}`, `ids`면 `{topics[], notFound[], note, practice[]?, practiceNote?}`(연습 문항이 있는 수학 단원은 검산한 기본·실전·심화 문항을 함께 주어 새 문제의 수준 기준으로 쓰게 한다), 둘 다 없으면 `{count, units[], next}`(`subject`를 고르면 주제 제목과 id 포함). 자료는 수능 Wiki와 같은 `problem-generator/wiki-src/src/data/inquiry*.json`(F2R이 새로 쓴 글)이고 JAR에 함께 넣는다. DB를 쓰지 않는다.
  - `f2r_study_pack_format {part: PRESET|GUIDE|WORKBOOK|SUBJECT}` (읽기) → `{part, manual, sample, note}`. 양식 정본은 `.claude/skills/codi-passage-guide`이며 JAR에 함께 넣는다. WORKBOOK·SUBJECT의 manual 끝에는 공개 오답률 기준(`DIFFICULTY.md`)이 붙는다.
  - `f2r_study_pack_save {packId?, presetId?, guide?, profile?, pack?, sheet?, questions?}` (쓰기) → 성공 `{ok:true, packId, subject, title, school?, previousId?, createdAt, guideUrl, workbookUrl?, examHwpxUrl?, answerHwpxUrl?, changed[], next}`, 검사 실패 `{ok:false, problems[], next}`(저장하지 않음). 새로 만들 때 `guide` 필수, `pack`에는 `profile`이 필요하다. `packId`를 주면 그 판에서 넘긴 부분만 바꿔 새 판을 만들고 이전 판은 남긴다. `questions`는 같은 `id`의 문항만 바꾼다. 같은 내용을 다시 보내면 같은 `packId`를 준다. 수학·국어·통합사회·통합과학은 `guide` 대신 `sheet{subject, title, guide, workbook, wbkey?, exam}`를 넘기며 해설·워크북·기출예상문제·정답이 `guideUrl` 한 화면에 나온다(`workbookUrl` 없음). 고칠 때 `sheet`는 넘긴 칸만, `questions`는 번호 `no`의 문항만 바꾼다. 과목 판은 `f2r_study_pack_exam`으로 묶지 않는다.
    - 과목 판(`sheet`)의 `workbook`에는 `recall`(백지 설명 `[{topic, say[], lines?}]`)과 `pick`(개념 고르기 `{from[], items:[{ask, answer[], why}]}`)도 넣을 수 있다. 정답과 확인표는 답지에 저절로 붙고, 목록에 없는 답이나 한 개념뿐인 구성은 `problems`로 돌려준다. 두 칸이 없는 예전 자료는 그대로 통과한다.
  - `f2r_study_pack_exam {title, presetId?, packs:[{packId, questions?:[id]}], points?:[수]}` (쓰기) → `{ok:true, packId, title, school, createdAt, workbookUrl, examHwpxUrl, answerHwpxUrl, questionCount, totalPoints?, changed:[], next}` 또는 `{ok:false, problems[], next}`. 저장한 지문 자료의 문항을 한 벌로 묶고 번호를 새로 매긴다. 출제 방식은 첫 자료의 `profile`. 묶은 문제지는 `packId`로 고치지 않고 지문 자료를 고친 뒤 다시 묶는다.
  - `f2r_study_pack_read {packId?}` (읽기) → 없으면 최근 30개 `packs[]`, 있으면 링크와 `input{guide, profile?, pack?}`(과목 판은 `input{sheet}`).
  - 학교 프리셋: `f2r_school_preset_save {presetId?, preset?, remove?}` (쓰기) → `{ok:true, presetId, school, subject, version, updatedAt, preset, notes[], next}` 또는 `{ok:false, problems[], next}`(저장하지 않음). 같은 학원에서 학교·과목이 같으면 고쳐 저장하고 `version`이 1 오른다. `presetId`를 주면 넘긴 칸만 바꾼다. `remove:true`는 목록에서만 뺀다(같은 학교·과목으로 다시 저장하면 수정 기록과 함께 돌아온다). `preset{school, subject, exam, patterns[], spec, rules[], layout}`의 뜻은 `f2r_study_pack_format {part: PRESET}`에 있다.
  - `f2r_school_preset_read {presetId?}` (읽기) → 없으면 `{presets[], allSchoolNotes[]}`, 있으면 수정 기록까지 겹친 지금 `preset`과 `notes[]`.
  - `f2r_school_preset_note {presetId | allSchools:true, note, change?{layout, spec, rules}}` 또는 `{removeNoteId}` (쓰기) → 사용자가 고쳐 달라고 한 내용을 기록하고 다음 조판부터 반영한다. 프리셋 원본은 바꾸지 않아 기록을 빼면 원래 모양으로 돌아간다. 연락처가 있으면 저장하지 않는다.
  - `f2r_study_pack_save`·`f2r_study_pack_exam`에 `presetId?`를 넘기면 그 프리셋이 `profile`로 들어가 한글 파일이 그 학교 모양으로 조판되고, 배점·지문 길이·문항 수가 기출과 다르면 `presetCheck[]`(글)로 알려 준다. 프리셋과 기록은 만든 학원만 쓴다. 넘기지 않으면 지금까지와 같다.
  - 화면: `GET /codi/study-packs/{packId}`(해설서), `GET /codi/study-packs/{packId}/workbook`(워크북·기출예상문제지·정답해설). 로그인한 ADMIN·TUTOR가 자기 학원 것만 연다(아니면 404). HTML이며 화면의 「인쇄 · PDF 저장」으로 PDF를 만든다. `Content-Security-Policy: sandbox`로 사이트와 분리한다. 삭제는 아직 없다.
  - 한글 파일: `GET /codi/study-packs/{packId}/exam.hwpx`(문제지), `GET /codi/study-packs/{packId}/answer.hwpx`(정답·해설). 권한은 화면과 같다. 저장한 `input`에서 그때그때 2단 시험지로 조판해 `application/hwp+zip` 첨부로 준다(AI 호출·DB 저장 없음). 문항이 없거나 과목 문항에 그림(graph·shape·image)이 있으면 404이고 링크도 주지 않는다. 문항 갈라짐·번호 빠짐 같은 조판 검사에 걸리면 422와 이유(글)를 준다. `f2r_study_pack_read`의 최근 목록에는 한글 링크가 없고 `packId`로 읽을 때 나온다.
- `f2r_gov_support_list {profile?(ACADEMY·STARTUP·ALL, 기본 ALL), since?(ISO 날짜, 기본 최근 7일), includeClosed?(기본 false), limit?(기본 30, 최대 100)}` (공개 공고 읽기 전용. `coord:draft`에 동의한 ADMIN과 `app.mcp.tutor-user-ids` 허용 목록의 TUTOR가 조회할 수 있다. 목록 밖 TUTOR의 직접 호출은 403) → `{items[{id, title, url, ministry, agency, applyPeriod, applyEndDate, dDay, target, summary, field, hashtags, postedAt, firstSeenAt, matchedProfiles, matchKeywords}], count, since, lastRun{at, status(OK·FAILED·SKIPPED), newCount, receivedCount, note?}, sourceNote}`. 서버가 기업마당 공식 API를 월·목 07:10(KST)에 받아 규칙으로 거른 후보 중 `since` 이후 처음 본 공고만, 마감 임박 순(마감일 모름은 뒤)으로 준다. 잘못된 `profile`·`since`는 `{error}`. 설계: [GOV_SUPPORT_CODI_SPEC_r1](gov-support/GOV_SUPPORT_CODI_SPEC_r1.md).
- `f2r_lecture_usage_record {jobId, actualSeconds, academyId?}`는 F2R 관리자 작업자의 렌더 완료 보고 도구다. `jobId`는 작업 UUID, `actualSeconds`는 완성본 길이(1~86400초)이며 `academyId`를 생략하면 F2R 내부 실적으로 기록한다. 동일 작업의 재전송은 한 번만 집계한다. `LECTURE_MINUTE`의 저장 단위는 초이며 응답은 분으로도 표시한다. 렌더 파이프라인에서는 완성된 파일에 대해서만 호출한다. 원장이 취소한(`cancelled`) 인강 작업 ID면 거절하고 기록하지 않는다(`coord_jobs`에 없는 작업 ID는 그대로 기록).
- 코디 인강 제작(2026-12-02, 설계 [LECTURE_VIDEO_SPEC_r2](codi/LECTURE_VIDEO_SPEC_r2.md)). 저장은 기존 `coord_jobs`(kind=`LECTURE`)·`coord_job_events`(actor=`LECTURE`)를 재사용한다(새 테이블·마이그레이션 없음). 상태 흐름 `conti`(콘티) → `approved`(승인·렌더 대기) → `running`(렌더 중) → `completed`/`failed`, 콘티·승인 상태와 하루 넘게 멈춘 렌더 중 상태는 `cancelled`로 소프트 취소. 요청·콘티·승인·현황·취소는 **관리자·학원 원장**(학원 원장은 자기 학원 작업만), 렌더 작업자 도구(claim·progress·finish)는 **F2R 관리자 전용**:
  - `f2r_lecture_request {requestId, concept, lengthSec(20~600), style?(CHALK 기본·SLIDE·CHARACTER·MIX), voice?, source?, deliverTo?}` (쓰기) → `voice`는 무료 CPU 목소리 id(F1·F3·F4 여성·M1·M2·M3 남성, 「여성」=F1·「남성」=M1, 없으면 M1 — `scripts/lecture/tts_free.py`). 인강 작업을 `conti` 상태로 만든다. 같은 `requestId`는 같은 작업(중복 생성 안 함). `deliverTo`는 이메일 형식 검사 후 저장(문제제작과 동일). 응답 `{jobId, status, title, concept, lengthSec, style, voice?, contiVersion, scenes[]}`.
  - `f2r_lecture_conti_save {jobId, scenes[{no, sec(1~120), screen, narration, visual?}]}` (쓰기) → `narration` 표시법: 문장은 통째로, 한국어↔영어 경계만 `|`, 영어 문장 앞 `@`, 강조 문장 앞 `*`(1분에 1~2곳) — `scripts/lecture/tts_free.py`. 장면 시간 합이 목표 길이 ±30% 안이어야 저장된다. 저장할 때마다 `contiVersion`이 1씩 오르고 `coord_job_events`에 기록이 남는다. `conti`·`approved` 상태에서 가능하며, `approved`에서 고치면 승인이 무효가 되어 `conti`로 돌아간다(재승인 필요).
  - `f2r_lecture_conti_read {jobId}` → 최신 `scenes`·`contiVersion`과 버전별 저장 기록 `history[{at, message}]`.
  - `f2r_lecture_status {jobId}` → `{status, contiVersion, lengthSec, (완료 시) result, (실패 시) error}`.
  - `f2r_lecture_order {jobId, confirm_token?}` (쓰기) → `confirm_token` 없이 부르면 `{needsConfirm:true, confirm_token(=현재 콘티 plan_hash), summary{lengthSec, lectureMinutes, estimatedCostWon, note, quota}}`(상태 그대로). `quota`는 이번 달 한도 현황 `{limitMinutes(0이면 무제한), usedMinutes, remainingMinutes, unlimited}`. 같은 토큰으로 다시 부르면 인강 작업 행과 학원의 월 카운터 행을 잠근 뒤, 같은 트랜잭션에서 **학원별 월 한도**를 검사해 통과 시 예상 길이를 예약(`reserved_qty`)하고 `approved`로 넘긴다. 이번 달 확정+예약이 한도를 넘으면 승인을 거절한다(상태 `conti` 유지). 콘티가 그사이 바뀌면 토큰이 달라 거절(재확인). 한도는 `academies.lecture_minute_limit`(분, null이면 설정 `codi.lecture.default-monthly-minute-limit` 기본 60분, 0 이하면 무제한, F2R 내부 academy_id=0은 항상 무제한). 요금(estimatedCostWon)은 예상 원가 표시(분당 약 110원, (가) 칠판형)이며 실제 청구는 요금제로 한다.
  - `f2r_lecture_claim {jobId, worker?, session?}` (쓰기, F2R 관리자) → `approved` → `running`. 응답에 `scenes`(렌더할 콘티) 포함. MCP 연결에서 부르면 1회용 `upload_session`도 준다(이 연결·세션만 완성 파일을 올릴 수 있음, `coord_jobs.factory_upload_claim_hash`).
  - `f2r_lecture_upload_begin {jobId, filename(.mp4), label?, upload_session}` (쓰기, F2R 관리자·렌더 세션 전용) → `running` 인강만. `f2r_pc_task_upload_begin`과 같은 1회용 티켓(10분, `/mcp/factory/uploads`)을 발급하고 응답 형식도 같다. 인강은 `mp4`(`ftyp` 서명 확인, 50 MiB 이하)만 받는다. 올린 파일은 `coord_job_files`에 남고 `https://feel2real.co.kr/factory/files/{fileId}`로 요청자·같은 학원 원장·관리자가 내려받는다(Studio 링크는 학원 원장이 열 수 없어 쓰지 않는다).
  - `f2r_lecture_progress {jobId, percent?(0~100), note?}` (쓰기, F2R 관리자) → 진행률 기록(상태 불변). 진행률 기록도 「변화」로 보아 멈춤 판정(24시간)을 늦춘다. 취소된 인강이면 거절한다.
  - `f2r_lecture_finish {jobId, outcome(DONE 기본·FAILED), summary, actualSeconds, downloads[{label,url}]}` (쓰기, F2R 관리자) → `running` → `completed`/`failed`. DONE은 `downloads`(`https://feel2real.co.kr/` 링크, 최대 10개) 중 **이 인강에 `f2r_lecture_upload_begin`으로 올린 `/factory/files/{fileId}` 링크가 하나 이상**(다른 작업 파일은 거부)과 `actualSeconds`(1~86400) 필요. 완료 시 요청자 이메일(`deliverTo`·없으면 계정)로 `FactoryResultMailer`가 링크를 보내고 `CodiProductionUsage.recordLectureCompletion`으로 사용량(LECTURE_MINUTE, 초 단위)을 확정(`confirmed_qty`)하며 승인 때 잡아둔 예약(`reserved_qty`)을 환원한다. FAILED는 `summary`에 사유만(요금 차감 없음)이고 예약을 환원한다. 원장이 취소한 인강이면 늦게 끝나도 거절하고 상태·사용량을 바꾸지 않는다.
  - `f2r_lecture_cancel {jobId}` (쓰기) → `conti`·`approved`, 또는 `running`인데 24시간 넘게 상태 변화·작업 기록(진행률 포함)이 없는 인강(원장 결정 2026-12-12, 제작의 멈춤 규칙과 같음)을 `cancelled`로 소프트 취소. 걸린 예약(`reserved_qty`)을 환원하고 청구를 남기지 않는다 — 이 작업에 확정 사용량이 잘못 남아 있으면 `codi_task_ledger.status`를 `VOIDED`로 바꾸고 그 달 `confirmed_qty`에서 뺀다. 멈춘 인강 취소는 `coord_job_events`에 「멈춘 인강 취소(예약 환원·청구 없음)」로 남는다. 한창 렌더 중·완료는 취소하지 않는다(물리 삭제 없음).

운영 허용 목록과 기존 OAuth 승인 범위는 그대로 적용되며 추가 범위는 다시 동의해야 한다. 코디 스테이징은 2026-12-10 폐지되어 운영 설정만 있다.

MCP는 `app.mcp.enabled=false` 기본값이다. 등록 범위·읽기 정책·연결 안내와 검증 결과는 [통합 보고서](ai-agent-studio/REPORT.md), 전체 실제 페이지·API는 [서비스 조사](ai-agent-studio/SERVICE_INVENTORY.md)를 참조한다. 동적 페이지의 SSR 본문과 클라이언트 API 원천은 구분한다. 기존 서비스 권한/tenant 검사, 정확한 GET 경로에 15초로 묶은 내부 위임, 읽기 전용/rollback 트랜잭션을 거치며 사용자 role을 ADMIN으로 바꾸지 않는다. Wiki는 기존 workspace SQLite를 읽기 전용으로 열며 공유 관리자 MCP API key를 사용하지 않는다.

## 통합 AI 업무 비서 v1 (작업 A, 로컬 프로토타입)

접두 `/api/dashboard/assistant/v1`, ADMIN·TUTOR만. 서비스에서 현재 DB 역할·학원/사업체·초안 생성자를 재확인한다. 모든 응답 `no-store`. 변경 요청은 Origin `http://localhost:8080` 또는 `https://feel2real.co.kr`만 허용한다.

| 메서드 / 경로 | 계약 |
|---|---|
| `GET /progress` | 사용자 진행을 생성/조회. `{step,completed,firstVisit,version,role}` |
| `PUT /progress` | `{step:0..5,completed,version}`. 완료는 step=5만. 오래된 버전 409 |
| `GET /overview?academyId=&businessId=` | 선택한 허용 학원의 context/stats와 선택한 허용 사업체의 월 요약. 학원 연결 실패는 `academyUnavailable:true`, 재무 권한 실패는 403 |
| `GET /catalog/{kind}?academyId=` | `students/classes/consultations/teachers`만. 기존 학원 API 조회 |
| `POST /conversation` | `{academyId?,businessId?,message}`. 기존 Muse Spark(설정 시) 또는 명시적으로 표시된 규칙 분석 → 필수 값이 충분하면 서버 초안 생성, 부족하면 보완 제안. `{message,analysis,suggestion,drafts,issues,overview}`. 실제 업무 실행 없음 |
| `POST /conversation` 일반 대화 | `{mode:"general",academyId?,message,conversationId?,webSearch?}`. 매 요청에서 현재 DB 역할(ADMIN/TUTOR)을 확인한다. 학원 ID를 생략하면 개인 일반 대화로 처리한다. 학원 조회와 웹 검색 없이 같은 계정의 최근 일반 대화 3턴까지만 전달한다. 학원 ID를 지정한 기존 웹 호출은 해당 학원의 원장 권한도 확인하고 같은 사용자·학원 대화로 제한한다. 이 경우 웹 검색은 기본 허용되며 모델이 필요할 때 최대 3회 사용한다. false면 검색 도구를 제공하지 않는다. 응답은 기존 turn 형식과 `data:{conversationId,sources:[{title,url}]}`. 링크는 제공자가 반환한 웹 인용에서 얻는다. 업무 참조·업무 도구·첨부는 연결하지 않는다. |
| `GET /grading-photo-targets?businessId=&before=` | 활성 사업체에서 이미 생성한 채점기록만 최신 ID순 50개씩 반환한다. `{targets:[{gradingId,studentId,studentName,gradedOn,subjectArea,material,status,photoCount}],nextBefore}`. 다음 페이지는 `before=nextBefore`. null이면 마지막이다. 학생 명부·점수·오답·연락처·사진은 포함하지 않는다. |
| `POST /grading-photo-targets/{gradingId}/photos?businessId=&studentId=&kind=` | 학생과 채점기록, 사진 종류를 확인한 후 multipart `file` 1장. `kind=QUESTION/ANSWER_KEY/STUDENT/GRADED`. 10MiB, JPEG/PNG/WebP, 채점기록당 최대 10장. 기존 EASY 방식으로 JPEG 재인코딩 후 저장한다. `{photoId,kind,kindLabel,contentType,sizeBytes}`. 채점기록 생성, 점수 변경, AI 전송은 수행하지 않는다. |
| `POST /materials?academyId=&businessId=` | multipart `file`. CSV/TXT는 1바이트~256KiB. 학생 명단 CSV/업무 지시 TXT 최대 20행, 거래 CSV는 기존 import 분석. 초안 배열·행별 확인 사항 반환. HTML/HTM/PDF는 1바이트~5MiB, 서버에서 본문 읽기 전용. 아래 문서 응답 참조. 모든 경로에 기존 역할·동일 출처 검사가 적용된다. |
| `POST /command` | `{message}` 1~2000자. `{operation,input,message}`의 수정 가능한 업무 제안만 반환. 실행 없음 |
| `POST /drafts` | `{academyId?,businessId?,operation,input:{...}}`. 허용 필드만 받고 서버 초안 저장. 기본 쓰기 스위치 OFF면 503 |
| `POST /imports?businessId=` | multipart `file` CSV ≤256KB. 기존 import 원본 행 보관 후 장부 반영 초안 생성 |
| `GET /drafts` | 본인 최신 30개 중 현재 권한을 가진 범위. `{id,operation,academyId,businessId,preview,planHash,status,createdAt,expiresAt,result}` |
| `POST /drafts/{uuid}/approve` | `{planHash}`. 본인·역할·소속/권한·해시·10분 만료·대상 지문을 재확인하고 DB 조건부 선점 후 기존 API 실행. 종료 성공 상태는 저장 결과만 재생 |
| `POST /drafts/{uuid}/cancel` | `{planHash}`. 대기 초안 취소. 이미 승인/종료한 작업을 되돌리지 않음 |
| `GET /audit` | 본인 최신 50개 이벤트. 입력 원문 없음 |

채점 사진의 학원 범위는 EASY 사업체 연결로 결정한다. 서버가 DB 역할을 재검사하며 TUTOR는 본인의 활성 Academy와 서버에 연결된 사업체에 한해서만 접근한다. ADMIN은 활성 사업체를 선택한다. 첨부는 기존 `buildit.unified-assistant.write-enabled` 설정과 동일 출처 검사, 학생·채점기록·사업체 일치 검사를 거친다. 권한 실패 403, 일치하는 대상 없음 404, 한 장 크기 초과 413, 형식·수량 오류 400, 쓰기 비활성 503이다. 기존 관리자용 EASY API의 접근 정책은 유지한다.

HTML·PDF 업로드는 기존 방문자의 대화에 `drafts:[]`, `suggestion:null`, `data.document:{format,status,text,truncated,pageCount}`를 돌려준다. `format`은 HTML 또는 PDF, `pageCount`는 PDF 페이지 수 또는 null이다. `READ`이면 일반 문서에 본문 앞 최대 1,200자의 미리보기를 제공하며 잘린 경우 `truncated:true`다. 카드 가맹점명 변경 자료로 판별되면 본문 대신 `data.cardMerchantGuide:{rows:[{issuer,documents,inquiry,status}],note}`를 제공하고 `document.text`는 비워 둔다. 행의 모든 값과 note는 문자열이다. 빈 본문·손상·스캔은 HTTP 200과 각각 `EMPTY`, `FAILED`, `NEEDS_OCR` 및 실제 사유를 반환한다. 빈 파일·미지원 확장자와 PDF로 읽을 수 없고 PDF 헤더도 없는 .pdf 첨부는 400, 용량 초과는 413이다. HTML과 PDF는 대화 모델, 지시 해석, 승인, DB 저장, 외부 전송 경로를 호출하지 않는다.

일반 대화는 서버의 엔진 어댑터를 통해 Claude를 호출한다. 전용 키 설정(`buildit.codi-chat.dedicated`·`key-file`)은 코드에 남아 있으나 이를 쓰던 코디 스테이징은 2026-12-10 폐지되었다. 기존 전역 Claude 설정을 쓰는 환경은 `anthropic.enabled=true` 및 서버 측 `ANTHROPIC_API_KEY`를 사용한다. 서버 환경변수 `ANTHROPIC_BACKEND=aws`이면 모든 Claude 호출(코디 전용 키 설정 포함)이 Claude Platform on AWS로 간다: `AWS_REGION`·`ANTHROPIC_AWS_WORKSPACE_ID`와 EC2 IAM 역할 자격 증명을 쓰고 API 키는 쓰지 않는다. 기능(MCP 연결·웹 검색·웹 문서 열기·캐싱)은 같다. 비었거나 `direct`면 기존 Anthropic API. Amazon Bedrock은 MCP 연결·웹 검색이 없어 쓰지 않는다. 웹 검색을 요청하는 학원별 호출에는 모델의 검색 권한이 필요하다. 입력은 1~2000자이며 연락처·식별자 형식이 있으면 외부 호출 전에 400을 반환한다. 비활성 503, 제공자 실패 502, 모델 사용 한도 429다. 사용한 토큰은 응답의 최신 `conversationId`로 교체한다. 문맥은 서버 인스턴스 메모리에 최대 30분·256개로 보관한다. 만료·재시작·다른 사용자나 학원·퇴출은 410이며 새 일반 대화로 시작할 수 있다. 기존 업무 호출은 mode 생략 또는 `work`다.

코디 Claude 어댑터는 요청 종류별로 다음 서버 설정을 사용한다. 환경변수를 바꾼 뒤 서버를 재시작하면 적용된다.

| 요청 | 전용 속성 | 환경변수 | 기본 모델 |
| --- | --- | --- | --- |
| 짧은 일반 대화·업무 요청 | `buildit.codi-chat.model` | `BUILDIT_CODICHAT_MODEL` | `claude-haiku-5-5` |
| 채점·사진/PDF 분석·긴 대화와 문서 | `buildit.codi-chat.grading-model` | `BUILDIT_CODICHAT_GRADING_MODEL` | `claude-sonnet-5-5` |

서버는 현재 발화가 1,500자 이상이거나 ‘길게’, ‘자세히’, ‘정리해서’, ‘계획서’ 등 상세 작성을 요청하면 Sonnet을 선택한다. 같은 발화의 도구 결과와 이전 대화 길이는 모델 선택을 바꾸지 않는다. Sonnet 호출은 adaptive thinking과 공급자 스트리밍을 사용한다. 서버는 완료된 결과만 전송한다. 모델을 호출한 업무 응답·복원 턴의 `model`, 일반 대화의 `data.model`은 공급자가 반환한 모델 ID다. 규칙·후보 안내에는 모델 표시가 없다.


업무: `STUDENT_CREATE/UPDATE`, `CLASS_CREATE/UPDATE/ASSIGN`, `ATTENDANCE_RECORD`, `CONSULT_CREATE/MESSAGE`, `LEDGER_ENTRY/IMPORT/ACCOUNT`. 거래 직접 입력은 기존 CSV import 초안으로 정규화한다. 실제 입력 필드는 서버의 allowlist와 화면 폼을 따른다. 사용자당 미처리 초안 최대 20개. 요청 범위 밖 필드·모호한 입력 400, 비로그인 401, 권한/출처 403, 타인 초안 404, 해시·상태·대상 변경 409 또는 종료 상태, 초안 한도 429다.

학원 쓰기는 기존 AcademyCraft 원장 역할만 허용하고 기존 REST API·서비스의 소속 검사를 유지한다. 기존 AcademyCraft `/agent` 계획을 변경하거나 승인하지 않는다. 실행 후 재조회 결과에 따라 `VERIFIED/REVIEW_REQUIRED/FAILED/UNKNOWN`을 기록하며, 불명확한 실행은 자동 재시도하지 않는다. 상세 입력 예시·상태·제한은 [분석 보고서](unified-ai-assistant/README.md).

기존 `POST /api/dashboard/assistant`는 선택한 사업체의 **재무 해설 전용** Muse Spark 경로로 유지한다. 이 경로의 LLM 문맥에는 학원 출결 데이터가 없으며 새 통합 현황 조회와 구분한다.

통합 비서의 초안 생성/만료 시각과 감사 시각은 UTC ISO-8601(`Z`)로 응답하고, 화면은 사용자의 시간대로 표시한다. 출결 입력 시각은 기존 AcademyCraft 계약대로 한국 현지 시각이다.

통합 대화의 `buildit.unified-assistant.model-analysis-enabled` 기본값은 false이며 local에서만 true다. 기존 Muse Spark 전송 계층만 재사용한다. 모델 출력은 업무·필드 allowlist/타입/명시 ID 검증 후에도 승인 권한이 없으며, 실행은 기존 초안 승인 경로만 사용한다. 모델 미연결·잘못된 응답은 규칙 분석으로 처리했음을 알린다. 대화 입력 문장은 현재 브라우저에서만 표시하며 새로고침 시 현재 권한 범위의 서버 초안·결과 최신 30개를 복원한다.

`GET /api/dashboard/widgets?businessId=&month=&refresh=true`는 기존 사업체 접근 검사 후 5분 서버 캐시를 건너뛰고 최신 장부로 위젯을 갱신한다. 기본 `refresh=false`는 기존 캐시 동작이다. 통합 비서 장부 승인 결과와 수동 새로고침에서 사용한다.

### ✅ F2R AI 운영 대시보드 캐릭터 자료 (2026-10, PR #893)

2026-10-29 사용자 제공 홈페이지 전용 세븐 PNG(`/img/agents/seven/portrait-20261029.png`)는 공개 정적 파일로 별도 제공한다. 선택 버튼과 대체 포스터에만 사용하며 미디어 API·대시보드·운영 원본은 변경하지 않는다.

기존 캐릭터(세븐·서수니) 영상·이미지는 공개 저장소에 두지 않고 운영 서버의 비공개 폴더(`app.agent-media.dir`, 환경변수 `APP_AGENT_MEDIA_DIR`)에서 읽는다. 미설정이면 자료 없음으로 응답하고 화면은 H-07/SUNI 표식으로 대체한다.

- `GET /api/dashboard/agent-media` (ADMIN·TUTOR, `no-store`): `{configured: bool, agents: {seven|suni: {status, files[]}}}`. `status`는 `APPROVED`(정본) · `REFERENCE_APPROVED`(승인 얼굴 기준, 영상 확정 전) · `CANDIDATE`(승인 전 후보) · `MISSING`(파일 없음). 폴더의 `manifest.json`에 없거나 알 수 없는 값은 `CANDIDATE`.
- `GET /dashboard/agent-media/{seven|suni}/{file}` (ADMIN·TUTOR, `private, max-age=3600`, Range 지원): `file`은 `idle.mp4`·`think.mp4`·`speak.mp4`·`poster.jpg`·`front.webp`·`half.webp`만. 그 외 이름·경로·캐릭터는 404, 비로그인 401.
- `POST /api/dashboard/agent-media/package` (ADMIN만, 같은 출처 `Origin` 필수, multipart `file`=ZIP ≤64MB, `no-store`): 자료 묶음을 비공개 폴더에 설치한다. ZIP 안에서 마지막 두 단계가 `{seven|suni}/{허용 파일명}`인 항목과 맨 위 또는 `agent-media-private/` 아래 `manifest.json`만 쓰고 나머지(화면 캡처 등)는 무시한다. 파일 내용이 이름과 맞지 않으면(MP4 `ftyp`·JPEG·WebP 머리) 아무것도 바꾸지 않고 400. manifest는 캐릭터별 `status`·`note`만 남기고 알 수 없는 상태는 `CANDIDATE`로 낮춘다(승인 상태를 올리지 않음). manifest가 없으면 기존 승인 상태 유지. 폴더 미설정 503, 다른 출처 403, TUTOR 403, 비로그인 401. 응답은 `GET /api/dashboard/agent-media`와 같은 형식.
- `GET /api/agent-media/public` (공개, `no-store`): 로그인 전 홈페이지용. `app.agent-media.public-agents`(환경변수 `APP_AGENT_MEDIA_PUBLIC_AGENTS`, 쉼표 구분, 기본 비어 있음)에 적은 캐릭터만 `agents`에 담는다. 기본값에서는 `{configured, agents:{}}`. 운영 값은 수동 배포(`deploy-ec2.yml`) 입력 `agent_media_public`(unchanged·seven·seven-suni·off)으로 바꾼다.
- `GET /agent-media/public/{seven|suni}/{file}` (공개, `public, max-age=3600`): 공개 허용한 캐릭터의 허용 파일만. 그 외 404.


### 독립 검수 반영: MCP 외부 제공 경계

- ChatGPT redirect는 관리 화면의 `https://chatgpt.com/connector/oauth/{callback_id}` 전체를 `app.mcp.redirect-uris`에 정확히 등록한다. 안정형 `/connector_platform_oauth_redirect`는 해당 공식 조건/관리 화면 URI인 경우에만 명시 설정한다. 기본은 Claude hosted callback만이며 과거 잘못된 callback·임의 URI·wildcard는 거부한다. DCR·PKCE·resource 검증은 유지한다.
- ADMIN의 studio/catalog/chart/grammar/offline_access 외 scope 동의는 `sensitiveAcknowledged=true`가 추가로 필요하다. 동의 화면에 외부 민감정보 제공 경고를 표시하고 SENSITIVE_ACK 감사 기록을 남긴다. 기존 scope나 계정 권한을 확대하지 않는다.
- `read_easy`는 `GET /api/mcp/finance/summary?businessId=&month=`만 실행한다. 현재 DB 역할과 기존 학원/사업체 링크 검사 후 월 수입·지출·수지·미수·건수만 반환한다. 원문·거래처·증빙·계좌·학생 목록·collector preview/status/raw는 제외한다. ADMIN도 정책을 우회하지 않는다.
- `read_admissions`는 본인 상담 이력 API만 제공한다. 관리자 지식/원자료/통계는 제외했다. 상담 읽음 상태 변경·설정 자동 생성·외부 위키 실시간 호출이 있는 GET 8개를 MCP 실행 정책에서 제외했다. 기존 서비스의 원래 API 동작은 유지한다.
- 유효 MCP 요청은 프록시 IP 대신 인증된 사용자 ID로 호출 한도를 검사한다. 익명 경로는 기존 AdmissionsRateLimiter의 신뢰 프록시 주소 판별을 재사용(`app.admissions.rate-limit.trusted-proxies`), 비신뢰 XFF는 무시한다. 사용자당 300/분(2026-12-14 60에서 올림, `McpRateLimit.PER_USER`), 기능 묶음별 연결당 120/분(`McpRateLimit.PER_GRANT`; 카페 게시 12·LG 기기 30·입시 검색 30은 따로), 모든 JSON-RPC 전체 최대 8개 동시(`app.mcp.max-concurrent-calls`, JVM별), 내부 읽기 사용자당 2개. 상한 시 429/Retry-After이며 DB 기반 분당 한도는 replica에도 공유된다.
- #853 수집·장부 확정과 #854 초안 승인 POST를 MCP에 노출하지 않는다. 자연어 승인·MCP Bearer·GET 전용 위임 JWT로 장부 확정을 호출할 수 없다. 실제 제품 계정 연결은 별도 사용자 로그인/동의 시험 전까지 미검증이다.

**검수 반영(2026-10-22, Claude).**
- `POST /conversation`·`/materials` 응답에 `data`(nullable)가 추가됐다. 읽기 전용 업무의 결과만 담는다: 공지 초안 `{notice}`(저장·발송 없음), 출결 조회 `{studentId,events:[{id,eventType,occurredAt}],limit:20}`. 초안·승인 없이 응답하며 메모·연락처 등 다른 필드는 반환하지 않는다.
- 조회 의도(조회·확인·보여·알려·현황·요약·내역)와 쓰기 동사(등록·기록·추가·만들·생성·수정·배정·처리·남겨)가 함께 없을 때만 읽기 전용으로 분기한다. "출결 조회"는 더 이상 출결 기록 초안이 되지 않는다.
- 출결 **정정**은 비서가 처리하지 않는다. AcademyCraft 정정 API의 경로·본문 규격이 이 저장소에 근거(코드·계약서)로 없어 추측 호출하지 않으며, 새 출결 이벤트로 대체하는 오분류를 막고 기존 출결 화면으로 안내한다(조사 근거는 docs/unified-ai-assistant/README.md §8).
- Muse 호출 상한(설정, 인스턴스 단위): `buildit.unified-assistant.model-calls-per-minute`(기본 6)·`model-calls-per-day`(60)·`model-calls-per-upload`(3). 초과·자료당 횟수 소진·연락처(전화·이메일) 포함 텍스트·읽기 전용/정정 의도는 모델을 호출하지 않고 규칙 분석으로 폴백하며 `analysis`에 이유를 표시한다.
- `GET /audit`의 각 행에 `operation`, `academyId`, `businessId`가 추가됐다.
- 쓰기 Origin 허용 목록은 `buildit.unified-assistant.allowed-origins`(쉼표 구분, 기본 `http://localhost:8080,https://feel2real.co.kr`)다.
- `GET /drafts`는 만료 후 5분이 지나도 `EXECUTING`인 본인 초안을 `UNKNOWN`(감사 `RECOVERED_UNKNOWN`)으로 전환한다. 자동 재실행은 하지 않는다.
- `LEDGER_ACCOUNT`(계정 변경) 초안은 이 비서가 본인의 `LEDGER_IMPORT` 초안으로 만든 가져오기 배치만 대상으로 한다. 금융자료 수집(#853) 등 다른 경로가 만든 승인 전 배치는 403이며 기존 이지장부 화면에서 처리한다(수집 승인 해시·배치 상태가 외부에서 바뀌는 것을 막기 위함).

- `FINANCIAL_FILE` 수집 승인은 기존 서버 승인 기록의 `financial-collector reviewed batch <SHA-256>`과 현재 배치 DTO 해시를 승인 시점과 장부 확정 직전(승인 행 잠금 안) 다시 비교한다. 누락·변경 시 거부하며 승인 전 상태는 유지한다. 일반 수집 CSV의 기존 명시적 승인 흐름은 유지한다.

### MCP 긴급 보완 (2026-10-22)

- OAuth `originals:read`: 서비스 읽기 권한과 별도인 원본 바이너리 제공 권한. 기본 선택 해제. 모든 역할에서 `sensitiveAcknowledged=true`를 사용자 동의 화면에서 확인해야 발급하며 `SENSITIVE_ACK`를 남긴다. 원본 bytes/SHA를 바꾸지 않으므로 민감정보가 마스킹 없이 외부로 제공될 수 있다는 경고를 표시한다. 도구 인자로 권한을 올릴 수 없다. 기존 원본 scope 없는 grant의 바이너리 조회는 403 `originals_scope_required`; 텍스트·요약 조회는 기존 범위를 유지한다. 원래 서비스의 역할·학원·사업체 권한도 항상 검사한다.
- MCP 주소 판별은 framework 전달 헤더 wrapper를 벗긴 원래 socket peer 및 원래 XFF를 기존 신뢰 프록시 resolver로 검증한다. `server.forward-headers-strategy=framework`에서 신뢰 CIDR 누락·잘못된 CIDR은 MCP 요청에 503 `MCP_TRUSTED_PROXIES_REQUIRED`. 운영 CIDR·ALB 보안그룹은 이번 작업에서 조회·변경하지 않았다.
- JSON/텍스트의 +82 휴대·지역전화, 연속 10~19자리 번호(밑줄 `_` 바로 뒤의 숫자는 코드 꼬리라 제외 — 예: 공고 링크 `pblancId=PBLN_000000000128296`, 2026-12-14), 분리된 카드번호, 숫자형 계좌/카드 필드를 마스킹한다. 숫자형 금액·일반 ID는 유지한다. 자유 텍스트의 긴 숫자는 계좌와 주문번호 등을 구분할 수 없어 보수적으로 마스킹하며 완전한 개인정보 탐지로 간주하지 않는다.

### 제작실 사람 중심 열람 (협업실 1단계)

- `GET /api/studio/files/{id}/preview?entry=`: 기존 제작실·파일 권한을 먼저 검사. 원본 20 MiB 이하 PNG 화면용 파생본(최대 1024px/입력 4천만 화소), PDF, MP4, JSON, 안전 HTML/Markdown을 반환한다. `page=1`은 PDF 페이지 PNG와 `X-PDF-Pages` 헤더를 반환하며 브라우저의 이전/다음 페이지 뷰어에 사용한다(처음 100쪽). HTML은 CommonMark→Jsoup 태그 허용 목록·sandbox/CSP로 스크립트·폼·외부 리소스를 차단한다. 승인·원본·SHA·버전을 변경하지 않는다. 미리보기 결과의 SHA는 원본 SHA가 아니다.
- `GET /api/studio/files/{id}/entries`: ZIP 중앙 디렉터리 목록과 `previewable`. 최대 1000항목, 중복 경로 거부. `preview?entry=<정확한 이름>`은 안전 경로·지원 확장자·8 MiB·압축비 1000 이하를 검사하고 선택 항목만 메모리에서 읽어 CRC 검증한다. 중첩 ZIP·실행 파일·경로 탈출은 미지원. 임시 ZIP은 finally 삭제하며 저장소에 압축 해제하지 않는다.
- 두 경로는 사이트 로그인 조회 전용이며 이 단계에서는 MCP 허용 목록에 추가하지 않는다. 원본 attachment 경로와 기존 MCP 정책은 유지한다. 동시 미리보기 2건, 초과 429. 각 문서 20만 자 상한, 초과 413.

### #863 제작 원본 적재

- `GET /api/studio/source-import`: 현재 프로젝트 권한으로 536개 원본 경로의 등록 현황·고정 Git 커밋·원작 대조 0/68·PASS 확정 0·인계 문서 메타데이터 조회.
- `POST /api/studio/source-import`: ADMIN·same-origin 전용. `{commit,files:{"SHA256":"file UUID"}}`. 커밋 `09d62dee982e2e89e3653c90b1ee42f05bff4f9d`과 서버에 검토·고정된 536경로/316고유SHA 카탈로그만 받는다. 기존 업로드 파일의 프로젝트·크기·메타 SHA·실제 저장소 bytes SHA를 검사한 뒤, 한 DB 트랜잭션으로 원본 경로 버전 536개·r14/r5 컷 버전 136개·기존 승인 캐릭터 정본 5개·초기 작업 기억 1개를 등록한다. 기존 사용자 승인 5종만 이관하고 컷은 모두 REVIEW/미승인이다.
- 재실행은 `(project,item_key,label)`에 존재하는 출처를 재검증하고 새 이력·승인 이벤트를 만들지 않는다. 동일 SHA 파일은 공유하지만 경로별 버전·출처 참조는 보존한다. 사용자 편집본·다른 승인 정본을 자동 덮어쓰지 않는다. 실패 시 등록 트랜잭션을 롤백한다. 선행 업로드는 별도 커밋된 보관 파일로 남아 재시도에 재사용한다(일괄 파일+DB 분산 트랜잭션 아님).
- 파일 목록은 `GET /api/studio/files?limit=200&offset=0` 페이지 조회. MD5 인계 파일은 엄격한 UTF-8 텍스트로 보관·열람하며 체크섬 검증은 SHA-256으로 별도 수행한다. 기존 형식은 유지한다.
- 로컬 임포터 `scripts/ai-agent-studio/import-production.py`: 기본 dry-run. 실제 적용은 격리 loopback 포트18090만 허용하며 운영 주소를 받지 않는다. 사용자가 파일을 다운로드·업로드하지 않고 Git 커밋에서 직접 확보한다. MCP POST 허용 목록에 추가하지 않는다.

### MCP 제작 문서·이미지 콘텐츠

- `GET /api/studio/files/{id}/document?offset=0&limit=20000`: 실제 파일 권한 → 최대20 MiB 문서 로컬 파싱 → 파일명/원본SHA/본문/페이지 메타데이터. HTML 내장 이미지·스크립트 제외, PDF 처음100페이지. 총20만 자·한 번2만 자. 조회만 수행한다.
- `GET /api/studio/files/{id}/mcp-image`: 실제 파일 권한 → PNG의 일시적인 JPEG 파생본(100 KiB 이하, 최대1024px). `X-Studio-Source-Sha256`, `X-Studio-Derivative-Sha256`. 입력4천만화소/20 MiB·동시2. 원본/버전/승인·저장소 객체 변경 없음.
- MCP `studio_document`/`studio_image`는 위 GET을 기존 loopback 위임·현재 DB 역할·프로젝트 검사·읽기 전용 트랜잭션으로 호출한다. 문서는 기존 마스킹, 이미지는 별도 originals:read 동의 필수. text 메타데이터와 image/jpeg 콘텐츠 블록을 분리한다. 기존 원본 청크·MCP read-only scope는 유지한다. 총 도구21개. 실제 ChatGPT/Claude 판독은 NOT TESTED.

### 제작실 공동 기억·댓글·승인 대기함

- `GET /api/studio/memory`: 프로젝트의 `project-memory` 최신 JOB revision과 구조화한 마지막 결정/담당/문제/다음 작업/PR/SHA/연결 파일 메타데이터. GET은 초기화·복구·실행·쓰기를 하지 않는다.
- `POST /api/studio/memory`: EDITOR/APPROVER·same-origin, `{expectedRevisionId,lastDecision,currentAi,openIssues,nextWork,pr,commitSha,sourceFileIds}`. 결정4000자/담당100/문제8000/다음4000, 파일50개 이내·같은 프로젝트만. 기존 head CAS 후 USER_EDIT 새 버전·기존 REVISION 감사. stale409, 이전 결정/승인 불변.
- `GET /api/studio/revisions/{id}/comments?beforeId=`: 같은 프로젝트·item_key의 전 버전 댓글/승인/반려/수정요청을 100개씩 커서 조회. 실제 로그인 작성자·버전 라벨 보존.
- `POST /api/studio/revisions/{id}/comments`: EDITOR/APPROVER·same-origin, `{body,sharedAi?,sourceFileId?}`. 1200자·최종 audit note2000자. AI 자료 공유는 Claude/Codex/Muse/ChatGPT 라벨과 같은 프로젝트 근거 파일 필수. 실제 작성자는 로그인 사용자이며 `HUMAN_SHARED_AI_MATERIAL`로 기록한다. 직접 인증된 AI 작성으로 주장하지 않는다. 원본/승인 포인터 변경 없음.
- `GET /api/studio/pending?limit=100&offset=0`: 최신 head가 승인본과 다른 자료(자동 승인 전 자료·승인 해제·제작 중 버전). 화면의 승인 대기함은 2026-12-29에 없앴고 이 조회만 남겼다. 보관용 #863 출처 키·JOB 제외, 마지막 검수가 REJECT인 head는 대기함 제외(자료/이력은 보존). 100개 페이지로 누락 없이 조회.
- 기존 review POST에 APPROVER의 `REQUEST_CHANGES` 추가: 감사 이벤트만 남기며 기존 승인 포인터를 유지한다. APPROVE/REJECT 동작은 유지한다. 새 GET3개만 MCP 읽기 허용이며 POST는 계속 금지한다.

### 제작 프로젝트 관리·격리
- `/studio-projects`: 로그인한 사용자의 프로젝트·본인 초대 화면. 기존 `/ai-agent-studio`는 프로젝트별 권한 검사 유지.
- 제작실 API/화면 공통 `projectId` query: ASCII 영숫자/하이픈/밑줄 1~64자, 중복/경로 문자열 거부. 생략 시 기존 `ai-agent-part1`. UUID 파일/버전만 알아도 다른 프로젝트에서 읽을 수 없다. MCP `read_studio.query.projectId`, `studio_document/studio_image.projectId`도 같은 검사. 다른 서비스 query 허용 범위는 확대하지 않는다.
- `GET /api/studio/projects`: ADMIN 전체, 일반 사용자는 수락한 VIEWER/EDITOR/APPROVER 프로젝트만. 보관 상태 구분. `GET /project-capabilities`: 본인 관리 가능 여부.
- `POST /api/studio/projects {title}`: ADMIN 빈 프로젝트 생성. `POST /project-state {action:TITLE|ARCHIVE|REOPEN,title?}`: ADMIN 제목 수정/보관/재개. 영구 삭제 없음. 모든 실제 변경은 `studio_events` 감사 기록. 보관 중 파일/버전/승인/댓글/기억 쓰기 409; 열람 유지. 프로젝트 행 잠금과 current read로 보관/권한 변경과 쓰기를 직렬화한다. 기존 initialize는 기본 프로젝트만 개설한다.
- `GET /api/studio/users?q=`: ADMIN 이름/닉네임 2~100자 literal 검색, 최대20명, user_id/name/nickname만. 이메일/비밀번호 미제공.
- `POST /invitations {userId,permission}`: ADMIN 기존 일반 회원에게 VIEWER/EDITOR/APPROVER 초대. `PENDING_*`는 접근 권한이 아니다. `GET /invitations`: 본인 대기 초대만. `POST /invitations/answer {accept}`: 본인 초대 수락/거절. 보관 중 수락/새 초대 차단, 거절/기존 접근 폐기 허용. 외부 알림 전송 없음.
- `GET /notifications?beforeId=`: 현재 프로젝트의 다른 사람 승인/반려/수정 요청/댓글, 100건 cursor; `readThrough/items/nextBeforeId`. GET은 읽음 상태를 변경하지 않는다. `POST /notifications/read {throughId}`: 본인 읽음 위치만 단조 갱신; 타 프로젝트/자기 이벤트/없는 ID 거부. 보관 중에도 확인 가능.
- 기존 `/members` 직접 ADMIN 권한 변경·폐기 호환 유지; 보관 중 폐기 외 변경 차단. #863 고정 임포터는 기본 작품에만 등록 가능하며 다른 프로젝트에 기본 작품 출처 목록을 노출하지 않는다.
- 새 MCP 허용 GET은 projects/invitations/notifications 세 개다. 생성·초대·수락·보관·읽음 처리 POST는 MCP에 제공하지 않는다. 운영 MCP 기본 설정은 변경하지 않는다.

MCP 기억 인계의 commitSha: 숫자가 길게 이어진 Git SHA-1도 명시적인 commit/commitSha/sourceCommit/headSha/baseSha 필드(밑줄 형식 포함)에서 40자리 hex이고 a~f를 포함하면 원문을 보존한다. PII 필드 마스킹을 먼저 적용하며 계좌/카드/자유 텍스트 숫자 마스킹은 유지한다. Git SHA를 일부 가리면 실제 커밋 재조회가 불가능하므로 최종 인계 회귀에 포함한다.

### 제작실 승인 보호 (Claude 검수 후 수정)
- 일반 `POST /api/studio/revisions/{id}/review`의 REJECT는 미승인 후보만 반려한다. 현재 승인본이면409, 승인 포인터/기존 revision/파일/이력 변경 없음. REQUEST_CHANGES는 기존 동작 유지. 승인 해제 액션을 일반 review로 보낼 수 없다.
- 별도 `POST /api/studio/revisions/{id}/approval-withdrawals`: APPROVER·동일 Origin·현재 프로젝트·재개 상태 필수. `{confirmed:true,expectedApprovedId:<path id>,note:<1~2000자>}`. 확인 누락/false/잘못된 기대 ID/빈 사유는400, 현재 승인 ID가 달라졌거나 이미 해제됐으면409. 프로젝트/item 현재 읽기·행 잠금 후 포인터만 해제하고 `WITHDRAW_APPROVAL` 감사(리비전/actor/사유/시각)를 같은 트랜잭션에 append한다. 파일·SHA·리비전·기존 승인 이벤트는 불변. 저장 결과와 GET 재조회로 승인 상태를 확인한다.
- 승인 해제는 상세의 별도 대화상자에서 원본 SHA/버전 확인·사유·확인 체크 후 실행한다. 일반 검수의 반려 옵션은 승인본에서 비활성이다. 해제 이력은 스레드/감사/알림에 노출되고 head 후보는 미승인으로 보인다. 자동 승인된 버전도 같은 방법으로 해제한다. MCP 읽기 도구에는 이 POST를 추가하지 않는다.
- 콘티 보드의 더 보기/접기는 설명·대사·연출 전체 텍스트를 보존한 상태로 펼친다. aria-expanded/aria-controls와 키보드 조작을 지원하며 API/자료 내용을 변경하지 않는다.


## 검색엔진 응답 정책 (2026-10-26)

- `GET /sitemap.xml`: 기존 PUBLISHED·visible 조건 유지. base-domain 설정과 handle이 있는 `/academies/{slug}` 301 alias는 apex sitemap에서 제외하고 미이전 경로·블로그는 유지한다. 2026-11-09: 학원 글 목록 `/academies/{slug}/posts`는 공개 글이 1개 이상인 학원만 넣는다(글 없는 목록은 빈 화면이라 Google Soft 404).
- 운영 base-domain이 설정된 `GET /academies/{slug}`: 없거나 미공개·미게시인 학원은 HTML도 404. 공개 학원의 기존 서브도메인 301과 handle 없는 legacy 200은 유지한다.
- 공개 학원 목록·블로그·privacy 및 `/register`, `/testprep`는 쿼리를 제외한 HTTPS canonical을 서버 head에 제공한다. 복귀 파라미터 기능과 인증 정책은 바꾸지 않는다.
- 관리자·강사·회원·Studio 한정 경로는 X-Robots-Tag noindex,nofollow를 추가하며 인증·인가·401/403·로그인 이동은 유지한다. 구체적 경로·GSC 실제 51개 URL·전후 비교는 [2026-10-26 색인 조사](seo/indexing-audit-20261026.md)를 참조한다.

## 영어 기말고사 신청 (P1, 기본 비활성 / 운영 미설치)

### 관리자 접수 알림

- ADMIN 전용 GET/PUT `/api/admin/exam-intake/notifications`: 수신 이메일·휴대폰, 채널 사용 여부, 네이버 SMTP 및 SOLAPI 연결 설정. PUT은 같은 origin과 `X-F2R-Exam: 1`, 최신 `version` 필수. 응답은 `Cache-Control: no-store`이며 비밀번호·API Key·API Secret 원문을 반환하지 않는다. 빈 인증정보는 기존 값을 유지하고, 발신 네이버 계정 변경 시 새 앱 비밀번호가 필요하다.
- POST `/api/admin/exam-intake/notifications/test`: 저장된 수신처로 최소 내용과 관리자 링크만 전송. ADMIN·같은 origin 필수, 인스턴스당 60초 간격 제한. 채널별 `DISABLED`, `CONNECTION_REQUIRED`, `ACCEPTED`, `SMTP_FAILURE`, `SMS_REJECTED`, `SMS_RESULT_UNKNOWN` 반환. `ACCEPTED`는 발송 서비스 접수이며 실제 수신 증명이 아니다.
- 알림 링크는 `/admin/hub/exam-requests?request={id}`. 비로그인은 홈페이지 로그인 모달로 이동하며 `returnUrl`에 접수 경로를 보존한다. ADMIN 로그인 후 서버 권한 검사를 거쳐 해당 접수를 바로 표시한다. 일반 회원은 403.
- 인증정보가 연결된 시점 이후의 새 접수부터 발송한다. 이메일은 기존 이벤트별 재시도 정책을 유지하고, 문자는 `sms.application.created`/`sms.inquiry.created` 별도 이벤트로 관리한다. 문자 결과 불확실·실패는 자동 유료 재전송하지 않고 관리자 재시도를 사용한다. 공급자 응답·예외 원문은 이벤트 오류에 저장하지 않는다.
- 운영 수신처·인증정보는 공개 저장소·배포 입력에 넣지 않는다. 관리자 화면에서 입력하며 비공개 파일 저장소에 암호화해 보관한다. 연결 전에는 화면에 `발송 서비스 연결 필요`를 표시한다.

`app.exam-intake.enabled=false`. [설계 및 활성화 경계](home-exam/P1-DESIGN.md).
GET `/api/exam-intake/config`, 로그인 후 GET/POST `/api/exam-intake/requests`, GET `/{id}`, POST `/{id}/documents`, `/{id}/actions`, `/{id}/payment-confirmation`.

**새 신청 마감(2026-11-23 대표 지시, 맞춤문제 내림)**: `app.exam-intake.new-requests-enabled`(기본 `false`)가 꺼져 있으면
- `POST /api/exam-intake/requests`는 **410 Gone** `{"message":"새 맞춤문제 신청은 받지 않습니다. 홈페이지의 「서비스 도입 문의」로 연락해 주세요."}` — 접수를 만들지 않는다(무료 샘플 `?sample=1` 포함).
- `GET /api/exam-intake/config`에 `acceptingNew:false`가 붙고, `/exam-service` 화면은 열리되(로그인 필요는 그대로) 신청서·「다른 문의·신청 작성」을 숨기고 마감 안내(`#intakeClosed`, `/#contact` 링크)를 보인다.
- 기존 신청자의 목록·상세·자료 제출·입금 확인·약관(`/exam-service/terms`·`/privacy`)·관리자 접수 관리(`/admin/hub/exam-requests`)는 그대로다. 다시 받으려면 `APP_EXAM_INTAKE_NEW_REQUESTS_ENABLED=true`.
- 옛 판매 화면 `GET /exam`은 `302 → /#contact`(템플릿 삭제, 사이트맵·MCP 화면 목록에서 제외). `/faq`는 맞춤문제(예상문제 의뢰·가격·이용·환불) 질문과 이용·환불 안내를 지웠다(환불 기준은 `/policies/refunds`).
기존 인증 principal 재사용. 모든 변경은 같은 origin + `X-F2R-Exam: 1` 필수. owner 또는 ADMIN만 해당 접수 메타데이터 조회 가능.
ADMIN 전용 `/api/admin/exam-intake/requests`, `/{id}/state`, `/{id}/details`(승인된 제작 전 변경 요청 처리), `/{id}/deliveries`, `/{id}/actions/{action}`, `/{id}/documents/{document}`(다운로드), `/{id}/documents/{document}/rescan`.
계좌 GET/PUT `/api/admin/exam-intake/bank`, POST `/bank/approve`; 일반 로그인 사용자 GET `/api/exam-intake/bank`는 승인본만 반환.
알림 GET `/api/admin/exam-intake/events`, POST `/events/{id}/ack`.
모든 응답 `private, no-store`. 변경 버전 불일치 409, 다른 소유자 ID 404, 파일 열람은 ADMIN만(일반 소유자도 403), 검사 미완료 자료 409.

### 신청 계좌·회차 정산 보완 (2026-10-28)
- 관리자 등록 파일 불러오기는 브라우저의 입력만 채운다. 계좌 PUT 저장 후 승인 POST는 별개이며 approved 입력값을 신뢰하지 않는다. 실제 계좌 값은 저장소/공개 JS/CI에 넣지 않는다.
- 신청 상세 응답의 `refundEstimate`는 제안 정책 스냅샷이 있는 신규 APPLICATION만 산출한다. `finalLegalAmount=false`; 과거 계약과 INQUIRY는 산출하지 않는다. 환불 승인 금액/송금 상태를 변경하지 않는다.
- 전달 완료 POST에는 `accessibleAndReviewed:true` 필수. 1차 수정·검수 및 문제지·해설지 전달/접근 확인 없으면400이며 회차/예정액은 불변.
- 동의 버전 v2는 회차별 기본 환불 예정액·법정 예외 안내를 포함한다. 이전 동의/계약 행을 소급 변경하지 않는다.

## 신청 활성화 경계 보완 (2026-10-29, 운영 미적용)

상세: [설정·동의·보존 정책](home-exam/ACTIVATION-GATES-20261029.md).

- `GET /admin/hub/exam-bank`, `GET/PUT /api/admin/exam-intake/bank`, `POST /api/admin/exam-intake/bank/approve`: `bank-admin-enabled` 독립 제어, ADMIN 전용. 고객 신청 OFF에서도 등록 가능. 누락 스키마503, 저장→미승인, 별도 승인. 공개는 `enabled && bank-public-enabled && approved`.
- `GET /exam-service/privacy`, `/exam-service/terms`: 신청 활성 여부와 무관한 비개인 안내. 기존 `/privacy` 보존.
- `GET /policies`: 서비스별 정책·검토 상태 안내. `GET /policies/privacy`(`?from=debt`면 회원 앱용으로 홈페이지 메뉴 없이 글만), `/policies/terms`, `/policies/refunds`, `/policies/business`: 홈페이지 전체 개인정보·이용약관 검토안, 환불·청약철회, 기존 사업자 정보를 각각 독립 문서로 제공한다. 공통 푸터의 4개 링크와 1:1로 연결한다. 확장 전용 `/privacy` 원문과 신청 검토안은 별도 보존. 신청·판매자 확인·계좌 공개 플래그와 무관하며 사용자 데이터 조회·변경 없음. 미확정 정책을 최종 승인 정책으로 표시하지 않는다. [조사·승인 대기 항목](home-exam/PUBLIC-POLICY-REVIEW-20261029.md).
- 신규 접수 details에 `ageBand`, `privacyVersion`, `termsVersion`, `termsAccepted`, `optionalConsent`, 필요 시 `guardianConsentId`. 동의/연령 누락400, 미확인 보호자409. 문의에는 학교/학년 선택, 신청에는 이용·환불 약관 동의 필수. 버전은 config에서 읽는다. 과거 계약 변경 없음.
- `GET/POST /api/exam-intake/guardian-consents`: 본인 목록·성인 법정대리인 전자동의 요청. 본인 정보만 수집, 하루5건 한도. `GET /api/admin/exam-intake/guardian-consents`: ADMIN 목록. 화면 `/exam-service/guardian`, `/admin/hub/exam-guardians`.
- `POST /api/admin/exam-intake/guardian-consents/{id}/verify`: ADMIN 전화 확인3항목 모두true. 자신 요청 확인403. `/reject`: 결과 `DECLINED` 또는 `UNVERIFIED`. 본인/ADMIN `POST /api/exam-intake/guardian-consents/{id}/revoke`. 모두 기존 same-origin/X-F2R-Exam=1 조건. 30일 유효·계정 귀속·1회 사용·철회 시 추가 아동 자료 처리 거부.
- 업로드 multipart `materialConsent=true` 필수. 본문 파싱 전 권한/동의 확인. 선택 자료 동의는 처리 이력에 정책 버전과 기록.
- 기존 요청 actions에 `PRIVACY_REQUEST` 추가. 취소 후에도 개인정보 권리 행사 접수 허용.
- `GET /api/admin/exam-intake/retention`: ADMIN 정리 대상 조회. `POST /api/admin/exam-intake/requests/{id}/erase-learning-data`: version/purposeComplete/noLegalHold, 검토된 보존 정책 필요. 종료/취소 후 일찍 삭제 가능하며 기본 대상 조회는30일 경과. 실제 파일 실패503·비공개 유지·재시도 가능. 법정 결제/계약 증빙 보존.
- `POST /api/admin/exam-intake/retention/unused-guardians`: 검토된 정책이 등록된 경우 미사용 만료/철회/거절 보호자 연락정보 정리. 자동 실행 없음.

## 신청 응답 복구·알림 수신 구분 (2026-10-31, 운영 미적용)

- 기존 `app.exam-intake.enabled` 조건 유지. `POST /api/exam-intake/submissions/resolve` `{idempotencyKey}` → 본인 소유 기존 접수만 `{found:true,request}`; 없음 `{found:false}`. 로그인/동일 출처 헤더 필수. 관리자도 타인의 키를 이 경로로 조회하지 못한다.
- `GET /api/exam-intake/requests/{id}/notification` → 본인/ADMIN만 `{state,received}`. PENDING/SENDING/SENT/FAILED와 수신 확인은 별개. SMTP 수락만으로 `received=true`가 되지 않는다.
- ADMIN `POST /api/admin/exam-intake/events/{id}/retry`: FAILED만 PENDING으로 재등록. 새 신청/이벤트 생성 없음. `/received` `{confirmedInMailbox:true}`는 SENT의 실제 수신함 확인을 별도 `NOTIFICATION_RECEIVED` 감사 행으로 기록하며 반복 호출은 중복 기록하지 않는다. 기존 `/ack` 관리자 목록 확인과 구분한다.
- 시행 문서는 2026-10-30 기준. 신규 동의 버전은 `exam-intake-20261030-v1`, 개인정보 `exam-privacy-20261030-v1`, 약관 `exam-terms-20261030-v1`. 과거 계약/동의 불변. 보존/환불 검토 설정도 해당 버전과 일치해야 한다.
- 30일 지난 미계약·미입금(RECEIVED/AWAITING_DEPOSIT)도 보존 검토 목록에 포함. 관리자 목적 달성/법적 유보 없음 확인과 미처리 요청 검사를 거쳐 종결·학습정보 정리한다. 자동 실행 없음.
- [구현·로컬 증거·운영 연결 절차](operations/exam-intake-20261031/README.md). 운영 테이블 설치 여부 확인 전 신규 Flyway 번호는 확정하지 않는다.


### 문의·신청 간소화 (2026-11-01)
- 새 신청은 APPLICATION으로 접수하며 접수 종류 선택을 제거한다. 학교 → 학교/학원, 추가 요구사항 → 출제시 요구사항.
- 시험일·기출 보유·문제 유형·난이도·시험 범위는 새 신청에서 입력하지 않으며 서버 필수 검사에서도 제외한다. 기존 접수의 해당 값과 문의 API는 보존한다.
- 기출 시험자료 업로드는 출제시 요구사항 바로 위에 배치한다. 파일당 10MiB, 접수당 최대 20개·200MiB. 동의와 관리자 열람 권한은 유지한다.
- 사용자 요청에 따라 연령 선택과 입력 잠금을 제거한다. 연령을 임의로 성인으로 지정하지 않으며 기존 UNDER14 접수의 보호자 검증은 유지한다.

- 2026-11-01 추가 간소화: 시험지 형식 입력을 제거하고 선택 JPEG/PNG 로고 첨부로 교체한다. 서버는 format을 필수로 요구하지 않는다. 로고는 기존 비공개 자료 제출·동의·검사 경로를 재사용하며 파일명 시험지로고-로 식별하고, 로고 포함 총20개·파일당10MiB 제한을 적용한다.


### 홈페이지 메뉴형 작업 공간 (2026-11-01)
- 왼쪽 메뉴 순서: 홈 → 맞춤문제 신청 → 모의고사 위키 → 영어 복습 게임 → AI AGENT → 대시보드 → 빌드잇 차트 → 이용 안내. 오른쪽에는 선택한 메뉴의 기존 콘텐츠만 표시한다. 기존 서비스와 로그인·권한 경로는 그대로 유지한다.
- PC 사이드바, 900px 이하 접이식 메뉴. hash deep link·뒤로/앞으로·현재 메뉴 표시·Escape 닫기·본문 포커스를 지원한다. 기존 #exam-contact 등 내부 앵커도 해당 패널을 연다. JS 실패 시 기존 콘텐츠와 링크를 모두 읽을 수 있다.
- 패널 이동 시 영상 일시정지 및 게임 iframe 정리. 신청은 기존 /exam-service, 대시보드와 차트 등 실제 화면 진입은 기존 경로로 이동한다.
- 홈 상단 작은 공지 띠: 10월31일 압구정중3 기출문제 적중률 분석 리포트(#hitCase), 11월1일 모의고사 위키 지문 복습 문제 업로드(/wiki#review). 연속 가로 이동, hover·포커스·버튼으로 정지, reduced-motion에서는 정지된 전체 문구를 표시한다.

### 홈페이지 순환 배너 (2026-11-01)

홈 상단은 맞춤문제·모의고사 위키·영어 복습 게임·AI AGENT 4개 배너를 6.5초마다 순환한다. 이전/다음·직접 선택·재생/일시정지를 제공한다. 마우스·키보드 접근과 비활성 탭에서는 전환을 멈추며, 동작 줄이기 환경은 수동 전환으로 시작한다. 기존 왼쪽 메뉴와 신청 활성화 조건·영상·적중 사례·권한은 유지한다. 외부 사이트의 이미지/문구/코드는 복제하지 않는다.

### 무료 샘플 신청 (2026-11-01)
홈 첫 배너는 1장 무료 신청 → `/exam-service?sample=1`로 연결한다. 기출·수업자료를 접수하면 운영자가 첫 페이지 또는 1장을 직접 제작해 제공한다. 자동 생성이나 무료 2주 상품이 아니다. 기존 INQUIRY 접수의 `inquiryType=FREE_SAMPLE`으로 저장하고 가격0원·1회 스냅샷을 사용한다. 유료 이용·환불 약관 동의와 입금을 요구하지 않으며 정식 상품은 별도 신청(2주·주2회·총4회·160문항·2만원)이다. 자료 업로드·개인정보 동의·관리자 확인·기존 이메일 outbox를 재사용한다. 샘플/정식 중복 방지 키는 분리한다. 신규 객체 CRUD나 DB 변경 없이 기존 접수 관리 기능을 재사용한다.

## 인스타 자동 피드 (2026-11-02, HANDOFF: docs/handoff/instagram-auto-feed/HANDOFF.md)

관리자 화면 `/admin/sns`(홈) · `/admin/sns/accounts` · `/admin/sns/brands` · `/admin/sns/rules` · `/admin/sns/posts` — ADMIN 전용(SecurityConfig + 컨트롤러 재확인, `Cache-Control: private, no-store`).

관리자 API `/api/admin/sns/**` (ADMIN 전용, JSON. 오류는 `{message}`와 400/409):

| 메서드 | 경로 | 설명 |
|---|---|---|
| GET | `/summary` | 검토 대기·생성 중·실패·오늘 예약·이번 달 발행·생성 횟수·비용/상한, 설정 누락·토큰 만료 알림 |
| GET | `/logs?limit=` | 최근 생성·발행 기록(규칙, 종류, 모델, 비용, 걸린 시간, 성공 여부) |
| GET | `/accounts` | 연결 계정(토큰 값은 응답에 없음) |
| POST | `/accounts/connect` | 인스타그램 로그인 주소 `{url}` + state HttpOnly 쿠키(10분, Path=/admin/sns) |
| POST | `/accounts/{id}/refresh` · `/disconnect` · DELETE `/accounts/{id}` | 토큰 갱신 · 연결 해제(토큰 삭제) · 삭제(규칙이 쓰면 409) |
| GET/POST/PUT/DELETE | `/brands`, `/brands/{id}` | 브랜드 프리셋(규칙이 쓰면 삭제 409) |
| POST | `/brands/{id}/test-caption` | 문구만 시험 생성 `{topic, caption, hashtags, imagePromptEn}` |
| GET/POST(multipart: label, brand, file) | `/references` | 참고 이미지(JPEG). 새로 올린 것은 미승인 |
| POST | `/references/{id}/approve?approved=` · DELETE `/references/{id}` | 승인 전환 · 삭제(규칙이 쓰면 409) |
| GET | `/references/{id}/image` | 참고 이미지 미리보기 |
| GET/POST/PUT/DELETE | `/rules`, `/rules/{id}` | 자동화 규칙(자동 발행 PUBLISH는 400, 게시물이 있으면 삭제 409 → 끄기) |
| POST | `/rules/{id}/enabled?enabled=` | 켜기/끄기 |
| POST | `/rules/{id}/trial` · `/rules/{id}/run-now` | 시험 생성(trial=true) · 즉시 실행. 월 상한에 막히면 409 |
| GET | `/rules/{id}/trials` | 최근 시험 생성 결과 5개 |
| GET | `/posts?tab=review\|scheduled\|published\|failed\|discarded` · `/posts/{id}` | 콘텐츠 목록·상세(검토 대기 탭에 생성 중 포함) |
| PUT | `/posts/{id}` `{caption, hashtags}` | 문구 수정(2,200자 이하, 해시태그 30개 이하) |
| POST | `/posts/{id}/regenerate-image` · `/publish` · `/schedule {scheduledAt}` · `/unschedule` · `/discard` | 이미지 다시 만들기 · 지금 발행 · 예약 발행(서울 시각) · 예약 취소 · 버리기 |

GPU 작업자 API `/api/sns/worker/**` — 로그인 없음, `Authorization: Bearer {SNS_WORKER_TOKEN}`(미설정 503, 불일치 401). 운영 Origin 검사 때문에 작업자는 `Origin: https://feel2real.co.kr`를 보낸다.

| 메서드 | 경로 | 설명 |
|---|---|---|
| POST | `/jobs/next` | 이미지 작업 하나를 원자적으로 가져감 `{jobId, ruleId, attempt, prompt, aspectRatio, referenceImageUrl}`, 없으면 204. 월 상한에 닿으면 204 |
| GET | `/jobs/{id}/reference` | 진행 중 작업의 승인된 참고 이미지 |
| POST(multipart: image(JPEG), durationMs, model) | `/jobs/{id}/result` | 결과 저장 → 문구도 끝났으면 검토 대기. 비용 = 걸린 시간 × GPU 시간당 요금 |
| POST | `/jobs/{id}/fail {reason, durationMs}` | 첫 실패는 다시 대기, 두 번째는 실패 처리 |

공개 이미지 `GET /api/sns/media/{token}.jpg` — 인스타그램이 `image_url`로 가져가는 주소. 24바이트 임의 토큰만, 버린 게시물은 404, `X-Robots-Tag: noindex`.

## 내신위키 통합 작업실 (2026-11-04)

`/problem-generator/wiki/index.html` 첫 화면에서 문제·자료 업로드, 문법문제은행, 내신제작소 세 기능을 전환한다. `?section=grammar|production`으로 바로 연다. 방문한 패널은 마운트를 유지하여 미저장 입력을 보존한다. 문법은 기존 GrammarBank/API, 제작소는 같은 출처 `/naesin-production-studio?embedded=1` 화면/API를 재사용한다. 원본·프로젝트·리비전·선택함을 복사하거나 삭제하지 않는다. 기존 ADMIN/modu 서버 권한 및 승인 정책과 독립 주소는 유지한다.

### 내신위키 학습자료 원본 업로드 (2026-11-04)
`POST /problem-generator/wiki/api/exam-materials`의 SCHOOL_PRINT는 HTML·PDF·HWPX·DOCX 원본(파일당 30MB) 또는 기존 html_text를 받는다. 원본 단독 업로드도 허용한다. PAST_EXAM은 DOCX를 추가 지원하며 기존 저장 자료/호환 API 확장자는 유지한다. DOCX는 ZIP 내 [Content_Types].xml·word/document.xml을 확인한다. 비HTML 문서 원본 보관은 자동 본문 추출·문제 생성 완료를 의미하지 않는다.
## 입시상담 대학 탐색·비교 (2026-11-04)

- 공개 GET `/api/admissions/explore/universities?academicYear=2027|2028`, `/departments?academicYear=&universityId=&q=`, `/departments/{id}?academicYear=&round=ALL|SUSI|JEONGSI`(지난해 입결 `roundType`은 `SUSI|JEONGSI|OTHER`; `OTHER`=원문에 수시·정시 구분 없음, SUSI·JEONGSI 필터에도 포함). `/api/admissions/explore` 아래의 이 세 경로만 GET permitAll. 기존 공개 답변 스위치(`app.admissions.public-api.enabled`, 기본 false)가 꺼져 있으면 DB 조회 전 503. 기존 신뢰 프록시 IP 제한을 `explore-` 키로 적용(초과 429); AI 일일 호출 상한은 사용하지 않는다. LLM 호출·개인정보 조회·DB 쓰기 없음.
- 회원 GET `/api/dashboard/admissions/explore/...`는 같은 응답을 제공하되 기존 ADMIN/TUTOR 역할·실제 회원/소유 학원 검증(`AdmissionsMemberAccess`) 유지. 새 역할·자동 권한 부여 없음.
- 대학 목록: 같은 학년도 ACTIVE 모집단위와 ACTIVE 공식 출처가 연결된 대학만 `{id,name,region}[]`.
- 모집단위: `{academicYear,items:[{id,name,category,quotaInfo,universityName,universityId,sourceTitle,sourceUrl}],hasMore}`. q 최대 100자, LIKE 특수문자 이스케이프, 정렬 후 최대 80건. hasMore면 검색어로 좁히도록 안내한다.
- 상세: `{academicYear,department,priorResults,priorResultsTruncated,universityTypes,typesTruncated,universitySchedules,schedulesTruncated,calculationStatus:"API_AVAILABLE"|"UNSUPPORTED_YEAR"}`. 대학 ID·학년도·행 및 공식 출처의 ACTIVE 상태가 모두 일치해야 반환(없으면 404). 지난해 결과는 result_year=상담학년도−1, 검증된 linked_department_name 또는 연결명이 비어 있고 원문 모집단위명 정확 일치인 행만. 원문 지표명·rawValueText·metricValue·결과학년도·전형·군·출처·근거 쪽을 그대로 반환한다. 빈값은 null. 전형·일정은 **대학 전체**로 반환하며 선택 모집단위 적용으로 단정하지 않는다. 상세 한도 결과 200행·대학 전형 60행·일정 80행; 초과 플래그를 함께 제공한다.
- 모든 탐색·회원 계산 성공 응답 Cache-Control:no-store. `POST /api/dashboard/admissions/explore/score`는 기존 회원/소유 학원을 확인하고 사용자별 한도 후 `AdmissionsJeongsiScoreService`를 재사용한다. 요청은 기존 공개 계산 API와 같은 `{university,academicYear:2027,typeName?,departmentName?,scores}`. 공개 UI는 기존 `/api/admissions/jeongsi/score`를 사용한다. 확인된 수능 성적만 전송하며 선택과목·탐구 계열 플래그를 명시한다. 전국 최고 표준점수·대학 변환표준점수는 브라우저에서 만들어 넣지 않는다. CALCULATED/NEEDS_INPUT/WITHHELD_NEEDS_REVIEW/ERROR와 전형·적용범위·원문 출처를 표시한다. 합격예측·사설 배치표 적재 API는 없다.

### Wiki 전용 MCP 인증 설정 복구

`/problem-generator/wiki/api/mcp`는 `/mcp` 제작소 OAuth와 별개인 기존 API-key endpoint다.
서버 `BUILDIT_MCP_API_KEY` 미설정은 503, 무인증/오인증은 401이다. Claude의 요청 헤더
`X-Api-Key` 또는 `Authorization: Bearer <key>`로 연결하며 OAuth 필드에 키를 넣지 않는다.
수동 복구·암호화된 키 전달·검증: [Wiki MCP 연결 복구](operations/WIKI_MCP_CONNECTION.md).

## 학원이사 관리자 노트 (2026-11-04)

`/admin/academy-move` 및 `/api/admin/academy-move/**`는 ADMIN 전용이다. 동일 출처 쓰기만 허용하며 응답은 private/no-store다.

- GET `entries?offset=0`: 최신 자료 버전 50건, GET `history?itemKey=move-...`: 수정 이력 100건, itemKey 생략 시 최근 상담 30건.
- POST `files` multipart `file`: 기존 Studio 형식/실제 bytes 검증·SHA·100MiB 한도 재사용. GET Studio file content/preview에는 `projectId=academy-relocation`을 명시한다.
- POST `entries`: `{itemKey?,parentId?,title,content,category,archived,fileId?}`. 새 자료와 수정·보관·해제를 새 리비전으로 보존하고 기존 parent 불일치는409. 영구 삭제는 없다.
- POST `chat`: `{question,agent:suni|seven}`. 활성 등록 설명 최대15개와 최근 대화6개를 참고하며 파일 이미지/원문 자동 분석은 하지 않는다. 학원이사 전용 `app.academy-move.ai-enabled`(기본 true)와 기존 사용자별 예산을 사용한다. 기존 대시보드 의도 분석 스위치와 독립적으로 설정된 Muse 모델을 연결하며, 자료 설명은 건당1500자·최근 답변은 건당2000자로 제한한다. 키 미설정·연결 실패·한도 소진 시 자료 기반 체크리스트로 구분해 반환하고 상담을 서버에 보존한다.

기존 Studio 프로젝트/파일/리비전 테이블을 재사용하며 새 스키마는 없다. 고정 프로젝트 `academy-relocation`은 첫 명시적 저장 시 생성하고, 일반 Studio API에서도 ADMIN 이외 접근·프로젝트 목록 노출을 차단한다.

### 학원이사 이슈별 정리·MCP (2026-11-04)

화면은 원상복구/교습소 전환/명칭·로고 3개 이슈와 최신 AI 답변을 우선 표시하고 원문·이력·기관 자료는 접는다. POST `/api/admin/academy-move/posts`는 `{title?,content(1~8000),issue,idempotencyKey}`를 받아 원문과 AI 정리를 저장한다. 같은 사용자/연결/키는 동일 응답을 재사용하고 내용이 달라지면409다. 일반 chat은 선택적 `issue`를 받으며 기존 2필드 요청도 유지한다. 공식·참고 조사 자료는 `static/data/academy-move-sources.json`에서 이슈별로 가져와 AI의 근거에 포함한다. 개인 일정·명칭 후보·주소는 이 공개 파일에 넣지 않는다.

MCP `read_academy_move`, `post_academy_move`는 새 `academy-move:write` 동의와 ADMIN을 모두 요구한다. 기존 studio 토큰에 권한을 자동 추가하지 않는다. 이 scope는 관리자 글·대화 읽기와 새 원문/AI 정리 등록만 허용하며 삭제·승인·원문 파일 제공은 없다. 전용 도구에는 projectId가 없고 `academy-relocation`으로 고정된다. 기존 Studio 도구로 해당 프로젝트를 지정할 때도 별도 scope를 요구한다. 운영 기본 허용 scope 목록에 새 동의 항목을 추가하되 명시적 환경변수 override는 그대로 존중한다. 실제 외부 ChatGPT/Claude 연결은 사용자가 새 범위를 선택해 재연결해야 한다.

### 학원이사 / 모두의창업2기 문서 작업 (2026-11-04)
기존 ADMIN 노트 경로·프로젝트·권한을 유지한다. entries의 category에 `사업계획서`, `활동보고서`를 추가한다. `/admin/academy-move?workspace=startup`은 모두의창업2기 메뉴로 진입한다. 해당 업무에서는 entries 수정·이력·보관 기능을 이용해 문서를 작성하며 법률 상담용 posts/chat을 호출하지 않는다. 기존 자료 중 `[모두의창업2기 사업계획서]`, `[모두의창업2기 활동보고서]` 제목 접두사는 각 문서 섹션으로 분류한다. 공개 소스에는 개인 제출 자료나 집행내역을 넣지 않고 보호된 노트에 저장한다. 파일 원본 연결은 현재 계정의 접근 권한을 따르며 HWP 자동 편집이나 공식 플랫폼 제출을 뜻하지 않는다.

## 학생명단(시간표) 자료실 (2026-11-10)

`/admin/student-roster` 및 `/api/admin/student-roster/**`는 ADMIN 전용이다(비관리자는 화면·API 모두 403). 응답은 `Cache-Control: private, no-store`, GET/HEAD가 아닌 요청은 같은 사이트 `Origin`만 허용한다. 통합 대시보드(`/admin/hub`) 상단 오른쪽 「학생명단(시간표)」 버튼(및 「자주 가는 곳」 타일)으로 같은 탭에서 이동한다.

| 메서드 | 경로 | 내용 |
|---|---|---|
| GET | `/admin/student-roster` | 화면 (왼쪽 연도 목록 최신순·쪽수, 오른쪽 PDF 미리보기 + 「원본 Word 내려받기」, 아래 접힌 「자료 올리기」) |
| GET | `/api/admin/student-roster/entries` | 연도별 최신 자료 `[{year,revisionId,pdfFileId,pdfFilename,wordFileId,wordFilename,pages,uploadedAt,versions}]` (연도 내림차순, 최대 200) |
| POST(multipart `file`) | `/api/admin/student-roster/files` | pdf·doc·docx만. 기존 Studio 업로드(SHA·100MiB·내용 검사·중복 재사용) 그대로. docx는 앞 4바이트 `PK\x03\x04`, doc은 `D0 CF 11 E0 A1 B1 1A E1`이어야 한다 |
| POST | `/api/admin/student-roster/entries` | `{year:"2026",pdfFileId,wordFileId}`. 연도는 4자리(1990~2100, 아니면 400 「연도를 4자리로 적어 주세요.」). PDF 쪽수를 서버가 세어 저장. 같은 연도면 현재 버전을 부모로 새 리비전 → `{message:"저장했습니다",year,pages,revisionId}` |
| GET | `/api/admin/student-roster/history?year=` | 해당 연도 버전 이력 최대 100건(최신순, `current`=지금 버전) |

- 저장: 기존 Studio 테이블(`studio_projects`/`studio_files`/`studio_items`/`studio_revisions`)을 프로젝트 `student-roster`로 분리해 재사용한다. 새 테이블·마이그레이션 없음. 연도마다 item_key `roster-YYYY`, 리비전 `title`=연도, `file_id`=PDF, `dialogue`=Word 파일 ID, `direction`=쪽수.
- 보기: PDF 미리보기는 기존 `GET /api/studio/files/{id}/preview?projectId=student-roster&page=N`(쪽 PNG), 내려받기는 `GET /api/studio/files/{id}/content?projectId=student-roster`(항상 `Content-Disposition: attachment`). doc·docx는 미리보기 형식이 아니므로 415이고 내려받기만 된다.
- Word 허용 범위: doc·docx는 `student-roster` 프로젝트 업로드에서만 허용한다. 다른 Studio 프로젝트의 허용 목록은 그대로다(doc·docx 400).
- 접근: 일반 Studio API에서도 `student-roster`(대소문자 무관)는 ADMIN 외(운영 계정 modu 포함) 403, 프로젝트 목록에서도 숨긴다.
- 삭제 정책: 삭제 API는 없다. 잘못 올리면 같은 연도로 다시 올려 새 버전으로 바꾸고 이전 버전은 이력으로 남는다.
- 실제 학생 이름이 든 자료는 저장소에 커밋하지 않는다. 테스트는 가짜 이름(가나·다라…) 샘플만 쓴다. 운영 자료는 배포 후 관리자가 화면에서 직접 올린다.

### MCP `read_admin_dashboard` (학원 현황을 보며 할 일 의논, 2026-11-11)

`student-roster:read` 동의 + ADMIN 또는 학원 원장(TUTOR, 2026-12-14 원장 결정 — 원장은 자기 학원 사업체만, `allowedBusinesses`·`requireAllowedBusiness`. 다른 학원 businessId는 403)(기존 학생명단 도구와 같은 동의, 새 scope 없음. `read_student_roster`는 F2R 자체 자료라 ADMIN 전용 유지). 인자 `businessId?`(없으면 첫 사업체), grant당 분당 600회, 읽기 전용. 응답: `instruction`, `privacy`, `business{businessId,name}`, `businesses[]`, `month`, `finance{income,expense,profit,receivable,studentCount,overdueStudentCount,openReviewCount}`, `weekdayStudentCounts{MON..SUN}`, `students[{alias:S01…,grade,classes,weekdays,weekdaySource,monthCheckIns,lastCheckIn}]`, `weekdayRule`, `url:/easy/attendance`. **실명·학교·연락처는 보내지 않는다**(이름순 가명). 사이트 화면 변경은 없다(학원 홈 개편은 별도 작업).

### MCP `read_student_roster` (학원 발전 방안 논의)

새 동의 범위 `student-roster:read` + ADMIN을 모두 요구한다(기존 studio·academy-move 동의에 자동 추가하지 않음, 민감 동의 확인 필요). 운영 기본 허용 scope 목록에 추가했으며 `APP_MCP_ALLOWED_SCOPES` override는 그대로 존중한다. 인자 없음, grant당 분당 600회.

- 연도마다 최신 버전의 Word를 서버에서 읽어(docx=POI XWPF, doc=POI HWPF, 읽지 못하면 PDF 글자로 월별 수만 대체) 이름 없는 집계만 돌려준다: `instruction`(집계만으로 발전 방안을 논의하라는 안내), `sources[{archiveYear,readAs,monthTables}]`, `totalStudents`, `totalLessons`, `years[{year,students,lessons,newStudents,returningStudents,previousYearStudents,continuingFromPreviousYear,retentionRate,activeMonths,busiestMonth,consultations,lessonsByWeekday}]`, `months[{month,students,lessons,newStudents,consultations,closedDays}]`, `lessonsByWeekday`, `tenureByActiveMonths`, `students[{code,firstMonth,lastMonth,activeMonths,lessons}]`(최대 1000, 가명만).
- 읽는 규칙: 월 표 머리글 「N월 진행표 (YYYY년)」(연도 없으면 파일 연도·월 순서로 추정), 칸 첫 줄=날짜, 이어지는 줄=「이름+회차」. `A/B3`(함께 수업)·`A5/B4`·`A2-3`·`A11&12`·괄호 메모를 처리하고, `…상담`은 상담 수, `휴무·휴원` 등은 쉬는 날로 센다. 첫 주의 앞달 날짜·마지막 주의 다음달 날짜는 해당 달로 옮기고, 같은 날짜·같은 이름은 한 번만 센다(여러 파일에 같은 달이 있어도 중복 없음).
- 개인정보: 실명·원문·파일 ID·원본 파일은 내보내지 않는다. 같은 이름=같은 가명(S001…, 처음 나온 순서)이라 동명이인은 한 명으로, 표기가 바뀐 같은 학생은 다른 사람으로 셀 수 있다. 일반 Studio MCP 도구(`list_studio_assets`, `studio_document` 등)로 `student-roster` 프로젝트를 지정하면 어떤 동의로도 403(`student_roster_aggregate_only`)이다.

화면 확인(가짜 이름 샘플 2024~2026): [허브 PC](admin/student-roster/01-hub-pc.png) · [자료실 PC](admin/student-roster/02-roster-pc-2026.png) · [2쪽 보기](admin/student-roster/03-roster-pc-2025-page2.png) · [허브 휴대폰](admin/student-roster/04-hub-mobile.png) · [자료실 휴대폰](admin/student-roster/05-roster-mobile.png)

## 학원 홈 · 정보 화면 (2026-11-11)

### 화면 경로

| 경로 | 화면 | 비고 |
|---|---|---|
| `/dashboard` | `dashboard` 학원 홈 | ADMIN·TUTOR. 기존 업무 바로가기·「전체 기능」 버튼·재원생 n명·이번 달 장부(수납·지출·미수금/목록)·오늘 수업·학생 챙기기·중점 업무. AI 대화·캐릭터·승인 카운터는 별도 화면 |
| `/dashboard/assistant` | `dashboard_assistant` AI 업무 비서 | 예전 `/dashboard` 전체(대화·초안·승인·CSV/TXT 첨부·장부 위젯)를 그대로 옮김. 기본 보기 AI 대화, `#all`=업무 도구 |
| `/dashboard/info` | `dashboard_info` 정보(올린 자료 읽기) | 제목 → 원문 → 원본 파일 순 |

- 호환: `/dashboard#ai`, `/dashboard?ask=...`는 홈의 첫 스크립트가 `location.replace('/dashboard/assistant'+search+'#ai')`로 옮긴다(`?ask=`는 입력칸만 채우고 자동 전송하지 않는 기존 규칙 그대로). `/dashboard`, `/dashboard#all`은 학원 홈을 연다. `/admin/hub`의 「AI에게 부탁하기」, 상단 메뉴·강사 홈·빌더의 「AI 업무 비서」 링크는 `/dashboard/assistant`로 바꿨다.
- **ADMIN 홈 데이터(F2R 장부 기준, 2026-11-11 사용자 결정)**: `GET /api/admin/easy/businesses`(첫 사업체) → `GET /api/admin/easy/attendance/student-overview?businessId=`(재원생 수 = 배열 길이, 오늘 오는 학생 = `weekdays`에 오늘 요일 포함), `.../classes?businessId=`(ACTIVE 반의 요일·시각), `.../sheet?businessId=&classId=&date=`(그날 기록 없는 학생 = 출결 미기록). 상담·중점 업무는 아래와 같다. 출결 화면 `/easy/attendance`는 `?businessId=&classId=&date=YYYY-MM-DD`를 받아 그 반·날짜로 연다(형식이 틀리면 무시).
- 홈 데이터(TUTOR, 모두 기존 게이트웨이 허용 경로, 읽기 전용): `GET /academycraft/api/rea/integration/context[?academyId=]`, `.../{academyId}/dashboard/stats`(재원생 수 = `studentCount` = 활성 학생 전체 = `GET .../students` 배열 길이), `.../classes`(오늘 요일·`startTime` 순 수업), `.../attendance/roster?classId=&date=`(시작한 수업의 `NONE` = 출결 미기록), `.../consultations?type=INQUIRY&status=OPEN`(학원 답변 대기 문의. NEWS는 구조상 OPEN에 머물러 제외), ADMIN만 `GET /api/admin/academy-move/entries`(제목이 `중요`로 시작하고 보관되지 않은 최근 한 건 = 이번 주 중점 업무).
- 재원생 수 표시: 정상 응답 정수만 `재원생 n명`(0명 포함). 403=「재원생 조회 권한 없음」, 학원 미연결=「학원 연결 필요」, 그 외=「재원생 조회 실패」. 장부 사업체(EASY `원생 수`) 값은 쓰지 않는다.
- 학원 전환(ADMIN 다중 학원): 선택값을 AcademyCraft 화면과 같은 `sessionStorage['academycraft.academy']`에 저장하고, 전환 즉시 숫자·목록을 비운 뒤 세대 번호가 같은 응답만 그린다.
- AcademyCraft 화면 딥링크(AcademyCraft 저장소 변경, 같은 게이트웨이 허용 목록): `ATT-03-attendance-roster.html?classId=&date=`(자동 조회·주소 유지), `MBR-01-student-list.html?classId=&studentId=`, `CNS-03-inquiry-inbox.html?targetStudentId=`, `CNS-04-news-send.html?studentId=`.

### 대시보드 기능 접근 복구 (2026-11-12)

- `/dashboard`에서 학생·반/수업·출결·상담·자료·장부·접수관리로 직접 진입한다. ADMIN은 공통 `_admin_topnav`의 「전체 기능」 버튼(→ `/dashboard/features`, 2026-12-11)과 계정 메뉴도 유지한다. 내신위키·TESTPREP·홈페이지·입시상담·학원이사·학생명단·제작협업실 등 기존 상세 화면을 업무 바로가기에 연결한다. 역할별 표시와 기존 서버 권한은 유지한다.
- `GET /api/dashboard/businesses`, `GET /api/dashboard/widgets?businessId=[&refresh=true]`를 재사용해 선택한 **장부 사업체**의 수납·지출·미수금, 미수 원생·최근 거래를 표시한다. 실패·누락 금액은 `조회 불가`이고 정상 0원과 구분한다. 장부 위젯의 `원생 수`는 쓰지 않으며 재원생 수는 위 학생 원장 기준을 유지한다.
- ADMIN의 반·수업 바로가기 = `/easy/attendance?businessId=&tab=classes`. 기존 `businessId`, `classId`, `date`에 선택적 `tab=sheet|month|classes|import`를 더한다. 미지정·미지원 탭은 기존 출결부(`sheet`)로 열린다. 반 관리는 별도 클릭 없이 바로 열고 출결 저장을 실행하지 않는다.
- `/dashboard/assistant#all`로 기존 전체 업무 도구(직접 입력·자료 분석 등)를 계속 열 수 있다. `/dashboard#ai`, `?ask=` 호환 동작은 유지한다. 현황 조회는 GET만 수행하며, 학생 요일 수정은 아래 전용 PUT을 사용자가 저장할 때만 실행한다.

### 전체 기능 화면 · 화면 목록 · 코디 화면 찾기 (2026-12-11)

- **단일 출처**: `src/main/resources/screens/screen-catalogue.json`(`ScreenCatalogue`). 화면마다 `id`·`path`·`name`(쉬운 이름)·`purpose`(한 줄)·`actions`(주요 버튼)·`roles`(ADMIN/TUTOR/STUDENT 중 열 수 있는 역할)·`group`·`steps`(위쪽 메뉴에서 가는 길, 없으면 「전체 기능 → 묶음 → 이름」을 만들어 줌)·`related`(관련 화면 id)·`keywords`(사람들이 쓰는 말)·`screenshot`(선택, 사이트 안 경로). 묶음: 자주 쓰는 화면 / 학생·수업 / 시험·채점·오답 / 제작 / 돈·장부 / 홈페이지·홍보 / 설정·연결 / 다른 사업·관리자.
- 로드 시 검사: id·path 중복, 없는 묶음·관련 화면, 빈 이름·하는 일, 알 수 없는 역할, 학생 전용인데 가는 길 없음 → 부팅 실패.
- **`GET /dashboard/features`**(`dashboard_features`, ADMIN·TUTOR, 기존 `/dashboard/**` 규칙): 로그인 역할이 열 수 있는 화면만 묶음별로, 이름·한 줄 설명·「열기」. 검색 칸은 이름·하는 일·찾는 말·버튼을 띄어 쓴 말 모두 포함으로 거른다(브라우저 안, 서버 호출 없음). `?q=`로 검색어를 채워 연다.
- `_admin_topnav`의 「전체 메뉴」 펼침 목록을 없애고 같은 자리에 「전체 기능」 버튼을 둔다. 기존 주요 버튼 6개(업무 대시보드·통합 대시보드·AI 업무 비서·F2R 영어 장부·출결부·학생명단)는 그대로다. `/dashboard` 업무 메뉴 줄에도 「전체 기능」을 더했다. 예전 메뉴의 모든 화면은 목록에 있다(메뉴에서 일부러 뺀 `/admin/analyzes`·`/admin/wiki-originals`·`/admin/wiki-analysis`는 계속 빼 둔다).
- **MCP `f2r_screen_find`**(읽기 전용, 별도 동의 없음, grant당 분당 600회): `{query, limit?(1~10, 기본 3)}` → `{query, screens:[{name,path,url(절대 주소),group,purpose,actions,steps,related:[{name,path}],screenshot?}], allFeaturesUrl?}`. 부른 사람의 역할이 열 수 있는 화면만 준다(학생에게 원장·강사 화면은 나오지 않음). 지금 서버에 GET 처리기가 없는 화면(프로필·설정으로 꺼진 화면, 예: google-accounts가 꺼진 서버의 `/academy/enrolled-approvals`)은 서버가 뜰 때 목록에서 빠져 찾기·「전체 기능」 어디에도 나오지 않는다(2026-12-13, `ScreenAvailability`). `allFeaturesUrl`은 ADMIN·TUTOR에게만. 순위: 이름 > 찾는 말 > 하는 일·버튼 > 주소(조사가 붙어도 맞음).
- 코디 앱은 이 결과로 보기 카드 `SCREEN_FIND`(「이 화면입니다」, 최대 3줄, 이름·한 줄 설명·같은 사이트 안 「열기」 링크, 다음 일 버튼 없음)를 붙인다. 설명(단계별 안내)은 모델이 결과의 `steps`·`actions`로 직접 쓴다. 지시문에 정해진 답 틀은 넣지 않았다.
- **빠짐 방지 테스트**: `ScreenCatalogueCoverageTest`가 모든 `@Controller` GET 화면과 `WebMvcConfig` 뷰 주소를 읽어, 목록에 없고 예외(공개 홍보·로그인 절차·상세·리다이렉트·옛 화면, 이유 필수)에도 없으면 실패한다. 새 화면을 만들면 목록에 넣는다.

### 제공 진행표의 이번 주 예정 일정 (2026-11-12)

- `GET /api/admin/easy/attendance/weekly-plan?businessId=`(ADMIN·사업체 접근 검사): 기존 학생명단 자료실의 현재 연도 최신 Word/PDF를 기존 `lessonsOf` 파서로 읽는다. 한국 날짜의 월~일 범위이며 아직 오지 않은 예정일도 포함한다. 응답 `{weekStart,weekEnd,available,students:[{studentId,weekdays:[MON..SUN]}],unmatchedNames}`. 재원생 이름이 유일하게 일치할 때만 연결하고 동명이인·미등록 이름은 추측해 병합하지 않는다. **학생·출결·수정값을 저장하지 않는 GET**이다.
- 대시보드 표시 우선순위: 직접 수정(MANUAL) → 제공 진행표의 이번 주 일정(ROSTER, 예정 포함) → 이번 주 자료가 없거나 조회 실패한 경우 기존 최근 등원/반 요일. 이번 주 표가 있으면 표에 없는 요일을 과거 기록으로 채우지 않는다. 적용 주간·출처·조회 실패/연결 확인 필요 수를 화면에 명시한다. 원본 예정일은 실제 출결 기록으로 넣지 않는다.
- 기존 `student-overview`와 MCP의 과거 등원 요약 계약은 유지한다. 이 계획은 대시보드가 추가로 읽어 합친다. 직접 수정값은 계획 조회·새로고침에도 최우선이며 ‘기존 자료 기준’ 복귀는 제공 진행표 우선순위로 돌아간다.

### 요일별 학생·반·출결 기록과 수정 (2026-11-12)

- ADMIN `/dashboard`는 기존 `student-overview`와 `classes`로 월~일·전체·요일 미정 학생 명단, 학교·학년·소속 반·요일 기준·이번 달 등원 횟수·최근 등원 날짜를 실제 값으로 표시한다. 검색·반 필터, 시간 미등록 반도 표시한다. 반 수정 링크는 `tab=classes&classId=`로 학생 배정 명단까지 바로 연다.
- `GET /api/admin/easy/attendance/students/{studentId}/weekdays?businessId=` → `{weekdays:[MON..SUN]|null,revision:Long|null}`. 연결된 ADMIN 사업체 권한 + 기존 학생 존재 검사.
- `PUT` 같은 경로, JSON `{weekdays:[MON..SUN]|null,revision:Long|null}` → 저장 후 같은 응답. 신규 수정값은 `revision:null`, 이후 현재 revision 필수. 미지원 요일/7개 초과는 400, 동시 수정은 409. `[]`=요일 미정, `null`=기존 자료 기준으로 되돌리기. 기존 출결을 삭제하거나 반 요일을 바꾸지 않는다.
- 학생 옆 **수정**으로 위 요일을 저장하고 재조회한다. **기록 보기**는 기존 `GET .../students/{id}/events?businessId=`의 최근 30건(정정 이력 포함)을 표시한다. 학생 정보·수납 원장으로도 직접 연결한다. 학생 실명은 기존 로그인 화면 안에서만 표시한다.

### 정보 API (`/api/academy-home/**`, ADMIN·TUTOR 로그인, `Cache-Control: private, no-store`, GET 외 같은 사이트 `Origin`만)

| 메서드 | 경로 | 내용 |
|---|---|---|
| GET | `/api/academy-home/materials` | 읽을 수 있는 올린 자료 목록 `{items:[{projectId,kind,title,context,createdAt,files:[{fileId,filename,extension,sizeBytes,role}],typedNote?,year?}],notice}`. kind=`ROSTER`(학생명단 자료실 연도별 최신), `MOVE`(학원이사 업무 노트, 보관 제외), `UNLINKED`(올렸지만 어떤 기록에도 붙지 않은 파일). 두 묶음 모두 기존 규칙상 ADMIN 전용이라 TUTOR는 빈 목록 + 안내 |
| GET | `/api/academy-home/materials/text?projectId=&fileId=` | 원본에서 본문을 읽어 돌려준다(저장 안 함, 다시 읽기=재처리). projectId는 `student-roster`·`academy-relocation`만. 권한은 `StudioService.file()` 그대로. 응답 `{fileId,projectId,filename,extension,sizeBytes,original,preview,result:{status,route,reason,blocks:[{type:PARAGRAPH\|TABLE\|PAGE,text,page,header,rows}],truncated,pageCount}}` |
| GET | `/api/academy-home/roster/reconcile?year=&academyId=` | 학생명단 이름 ↔ 선택 학원 학생 대조 `{academyId,year,role,activeStudentCount,balanced,report:{sourceEntries,sourceNames,existing,added,hold,excluded,rows:[{name,status,reason,occurrences,linkedStudentId,candidates}]}}`. 학원 권한은 AcademyCraft 연결 문맥으로 확인 |
| POST | `/api/academy-home/roster/links` | `{academyId,year,name,status:LINKED\|EXCLUDED,studentId}` 원장이 보류 행을 해결. 원장 연결(`ACADEMY_OWNER`) 필수, 이름이 그 연도 명단에 있어야 하고(404), LINKED는 그 학원 재원 학생이어야 한다(400). 같은 학원·연도·이름은 덮어쓴다. 응답 = 갱신된 대조 결과 |

- 형식별 읽기 경로: docx(본문 순서 문단·표, 표 첫 줄=열 제목), doc(문단 + 표), pdf(글자 층을 페이지 순서대로, 최대 100쪽·20만 자), csv(첫 줄 열 제목 표, UTF-8/CP949), txt·md·json(문단), html(태그 제거). 이미지(png·jpg·jpeg·webp)와 글자 층 없는 PDF는 `NEEDS_OCR` — 서비스에 OCR이 없어 확인용 원본(이미지·PDF 쪽 PNG `preview?page=N`)만 보여 준다. 그 밖 형식 `UNSUPPORTED`, 손상 `FAILED`, 글자 없음 `EMPTY`. 20 MiB 초과는 기존 `/api/studio/files/{id}/text`와 같은 한도로 원본 확인 안내. 파일명·요약을 본문처럼 만들지 않는다.
- 대조 분류: 행=자료 안 서로 다른 이름(같은 이름이 여러 날짜에 나와도 1행). EXISTING=원장이 연결 확인한 재원 학생, NEW=그 학원에 같은 이름 학생 없음(재원·비활성 모두), HOLD=이름이 같은 학생이 있거나 연결 학생이 비활성/없음, EXCLUDED=원장 제외 또는 이름 형식 아님. `existing+added+hold+excluded = sourceNames`(`balanced`). 이름만 같은 학생은 자동 병합하지 않는다.
- 추가: NEW 행은 화면에서 골라 기존 `POST /api/dashboard/assistant/v1/drafts {operation:"STUDENT_CREATE",academyId,input:{name}}` 초안을 만들고 원장이 `.../drafts/{id}/approve`로 승인해야 저장된다(10분 만료). 등록 후 다시 대조하면 그 이름은 HOLD가 되어 다시 추가 후보로 세지 않는다(재처리 중복 방지). 정보 화면 자체는 학생을 만들지 않는다.

### 맞춤문제 관리자 작업 화면 (2026-11-11)

- ADMIN `GET /admin/hub/exam-requests`는 전용 `admin/exam_requests` 템플릿과 `exam_admin.js/css`를 사용한다. 고객 `/exam-service`와 기존 API·권한·계약 스냅샷은 유지한다.
- 접수 목록에 이름·학교·학년·상태·연락처·접수일을 표시하고 이름/학교/연락처/접수번호 검색, 상태 필터와 페이지 이동을 제공한다. 업무 건수와 검색 범위는 **현재 페이지 최대 50건**이며 전체 누계나 오늘의 마감 건수로 표시하지 않는다.
- 상세는 신청·자료 / 제작·전달 / 요청·이력으로 구분한다. 검사 완료된 비공개 자료만 기존 관리자 다운로드 API로 받아 Blob 미리보기를 만들며, 닫기·접수 변경 시 URL을 해제한다. PDF는 sandbox iframe, 이미지는 img로 표시한다.
- 실제 입금 확인 체크, 허용된 상태 전환, 다음 회차의 검수·문제지/해설지 전달 확인, 기존 낙관적 버전 검사를 유지한다. 전달 기록은 실제 파일 발송 기능이 아니다. 무료신청·문의는 유료 4회 전달과 구분한다.
- 계좌 등록·승인은 기존 `/admin/hub/exam-bank`로 이동한다. 이메일 전용 알림 화면으로 제공하며 휴대폰·문자·솔라피 입력을 제거한다. 명시적인 알림 설정 저장 시 기존 DTO의 smsEnabled=false와 빈 phone/sender를 전송한다. 기존 저장값과 수신처를 자동 변경하거나 테스트 알림을 자동 전송하지 않는다. `?request=ID` 직접 열기와 `#notifications` 설정 진입을 유지한다.
- 개인정보 정리·승인된 변경 반영·환불 요청 처리는 기존 검토 절차를 유지한다. 접수 조회 실패·빈 목록·알림 조회 실패를 별도로 표시한다.

## 바뀌는 입시 글 (2026-11-13, V1111)

입시상담 AI 화면의 해설 글. 2026-12-19부터 입시상담 AI(`/api/admissions/chat` 계열·코디 입시 검색)가 공개된 글을 **참고 근거(STEP6)**로 함께 읽는다: 응답 `sources`에 `kind:"F2R 바뀌는 입시 해설 (참고)"`, `id:"article:{id}"`, `url:"https://feel2real.co.kr/admissions/articles/{id}"`가 붙을 수 있다. 공식 근거가 없어 안내로 답할 때도 맞는 글 제목을 참고 목록으로 준다. 「공식자료 검수」·시드 적재 흐름은 바뀌지 않았다.

| 메서드 | 경로 | 권한 | 설명 |
|---|---|---|---|
| GET | `/admissions/articles` | 공개 | 목록 화면(SSR): 회차·게시일·제목·한 줄 요약 |
| GET | `/admissions/articles/{id}` | 공개 | 본문 화면(SSR, 글마다 공유 주소). 숨김·없음은 404. 본문은 허용 태그만, 외부 링크는 새 창(`rel=noopener noreferrer`), 표는 가로 스크롤 |
| GET | `/api/admissions/articles` | 공개 | `[{id,series,episode,title,summary,publishedOn}]`(공개 글만, 최신 게시일 → 정렬 순서). 입시상담 첫 화면(`/admissions/guide`·`/admissions/workspace`) 「바뀌는 입시」 카드가 앞 3편을 쓴다 |
| GET | `/admin/admissions/articles` | ADMIN | 글 관리 화면 |
| GET | `/api/admin/admissions/articles` | ADMIN | 숨김 포함 `[{id,series,episode,title,summary,publishedOn,visible,sortOrder,bodyHtml}]` |
| POST | `/api/admin/admissions/articles` | ADMIN | 추가 `{series,episode,title,summary,bodyHtml,publishedOn:YYYY-MM-DD,visible?,sortOrder?(0~9999)}`. 같은 시리즈·회차 중복 400 |
| PUT | `/api/admin/admissions/articles/{id}` | ADMIN | 수정(같은 본문 형식) |
| POST | `/api/admin/admissions/articles/{id}/visibility` | ADMIN | `{visible:true|false}` 숨김/다시 공개 |

- 검증 오류는 400 `{message}`. 본문 HTML은 저장할 때 허용 태그(p, h2, h3, ul, ol, li, table, thead, tbody, tr, th, td, strong, em, a[href http·https])만 남기고(스크립트·이벤트 속성·style 제거), 출력할 때 한 번 더 정리한다. 삭제 API는 없다.
- 예약 게시(2026-11-19): `publishedOn`이 한국 날짜로 오늘보다 뒤인 글은 공개 목록·본문 화면·`/api/admissions/articles`에 나오지 않고(본문 주소는 404), 그날 0시(KST)부터 저절로 나온다. 관리자 목록에는 그대로 보인다. 미리 여러 날치 글을 `visible:true`로 넣어 두면 하루씩 공개된다. 메인 첫 화면 「입시상담 AI」 칸의 제목 목록은 최신 게시일 먼저(같은 날은 시리즈·회차 순) 10편이다. 글 보기 제목은 회차가 숫자로 시작하면 `[시리즈 1-④] 제목`, 아니면(예: `수능특집-④`) `[수능특집-④] 제목`으로 쓴다.

## 학부모 카카오톡 초안

- 이전 M2-a `POST /api/dashboard/parent-notices/preview`는 M3-a에서 폐기했다(404). 새 채팅 진입점은 아래 「코디 Android M3-a」 참조.
- M2-a 앱은 초안을 편집·확인한 뒤 원장이 **승인하고 저장**을 눌렀을 때만 기존 안내문 POST를 호출한다. 채널은 DASHBOARD이며 동일 승인 내용·requestId의 저장 재시도는 기존 초안을 반환한다. 완료 응답 후 기존 monthly-confirmed를 다시 읽는다. 자유대화와 입력·전송 경로를 분리하고 개인 업무를 일반 대화에 자동 전달하지 않는다.
- `GET /api/dashboard/parent-notices`는 본인 계정의 최근 초안 30건과 카카오 JavaScript 공개 키 설정을 반환한다. `Cache-Control: no-store`를 사용한다.
- `POST /api/dashboard/parent-notices`의 본문은 `{requestId, kind, title, body}`다. 동일 출처에서 호출하며 `requestId`는 UUID다. 제목은 80자, 본문은 200자까지 저장한다. `kind`는 `NOTICE` 또는 `PROMOTION`이며 홍보 본문은 `(광고)`로 시작한다. 같은 요청 ID와 본문은 기존 초안을 반환하고, 내용이 다르면 409를 반환한다.
- `GET /api/dashboard/parent-notices/monthly-confirmed`는 현재 학원에서 이번 달(한국 시간)에 새로 저장한 안내문 합계를 `{"monthlyConfirmed": 3}` 형식으로 반환한다. 집계 적용 후 처음 저장된 학원 공지와 홍보 초안을 모두 세며 대시보드와 MCP 저장을 포함한다. 같은 요청을 재시도해도 한 번만 센다. 해당 건수가 없으면 0을 반환하고 `Cache-Control: no-store`를 사용한다. ADMIN의 개인 초안은 학원 사용량에 포함하지 않으며 이 조회는 0을 반환한다.
- 위 경로는 ADMIN 또는 연결된 AcademyCraft 학원 원장 권한을 요구한다. MCP의 `save_parent_notice_draft`도 동일한 계정 검증을 적용하며 별도 `parent-notice:draft` 동의와 운영 허용 목록을 거쳐 초안 ID와 `shareUrl`(`/dashboard/parent-notices?draft=<id>` — 열면 그 초안이 바로 편집·공유 칸에 뜬다)을 돌려준다(2026-11-19). `list_parent_notice_drafts`(같은 동의·권한)는 최근 10건의 제목·분류·만든 곳·시각·`shareUrl`을 읽는다. **MCP로 공유·발송하는 경로는 없다** — 사람이 링크를 열어 공유 버튼을 누른다.
- 카카오 Developers 앱의 JavaScript 키는 `APP_KAKAO_SHARE_JAVASCRIPT_KEY`로 지정한다. SDK 도메인과 제품 링크 관리에 운영 HTTPS 주소를 등록한다. 수신자 선택과 전송은 카카오톡 공유 화면에서 처리한다. 키가 비어 있으면 모바일 시스템 공유와 복사를 제공한다.

## 코디 Android M2-b — 출결 승인

`/api/dashboard/attendance`는 ADMIN 또는 연결된 학원의 원장 TUTOR만 사용한다. 모든 POST는 설정된 Origin을 요구하며 응답은 `Cache-Control: no-store`다. TUTOR의 사업체는 기존 공개·게시 학원 연결 권한으로 검사하고, 해당 사업체에 연결된 학생만 조회·선택한다. 공개 설정이나 기존 장부 API 권한을 완화하지 않는다. 모델 호출은 없다.

- `POST /search {query,businessId?}`: 가린 이름·학년·반·`studentId`·서명된 `studentRef` 후보를 반환한다. 여러 사업체가 있는데 선택하지 않았으면 `{status:"BUSINESS_REQUIRED",businesses}`로 사람에게 먼저 사업체 선택을 요구한다.
- `POST /preview {requestId,businessId,studentId,studentRef?,studentGrade?,studentClass?,eventType,occurredAt?,classId?}`: `eventType`은 CHECK_IN·ABSENT·LATE·EARLY_LEAVE, 시각은 KST이며 생략하면 요청 시각이다. 동명이인 식별 누락·불일치는 `409 {code:"AMBIGUOUS_STUDENT",candidates}`다. 성공 시 `{jobId,status:"review_required",planHash,summary,expiresAt}`를 반환하며 **출결은 기록하지 않는다**. 같은 날 같은 구분의 기존 기록은 `ALREADY_RECORDED`다. 동일 계정의 `requestId`를 다른 사업체·학생·구분·시각에 재사용하면 409다.
- `POST / {jobId,planHash}`: 본인 소유의 DASHBOARD 출결 초안과 해시·사업체 권한·쓰기 스위치를 확인한 뒤 기존 코디네이터의 승인·중복 확인·기록 후 확인을 실행한다. 응답 유실 시 같은 ID·해시를 다시 보내면 기존 완료 결과를 돌려주며 출결을 추가하지 않는다. 동시 요청은 사용자·작업 잠금으로 직렬화한다.
- `POST /undo {jobId,planHash}`: 기록 후 10분 안에 기존 취소 처리를 사용한다. 출결행은 삭제하지 않고 superseded로 보존한다. 이미 취소된 동일 요청은 같은 취소 상태를 반환한다.

승인·취소에는 `buildit.unified-assistant.write-enabled=true`가 필요하다(기본 OFF). 다른 계정·업무의 작업은 404, 확인값 불일치·변경된 초안은 409다. 앱은 원문 이름을 브라우저 메모리에만 두고, 출결 초안 스냅샷과 응답에는 가린 이름만 사용한다. 일반 대화 API로 출결 데이터·식별자·선택 후보를 보내지 않는다. 스키마 변경은 없다.

## AI 코디네이터 1단계 — 출결 초안·승인 (2026-11-19, V1123)

설계: [f2r-coordinator/](f2r-coordinator/README.md). AI(Claude·ChatGPT 공식 앱의 F2R 커넥터 등)가 MCP로 **초안**을 만들고, 사용자가 **대화창에서 동의**(`f2r_confirm`, 2026-11-19 추가)하거나 F2R 승인 화면에서 승인해야 기존 `EasyAttendanceService.record`로 기록된다. 관리자(ADMIN) 전용.

### MCP 도구 (scope `coord:draft`, 별도 동의·위험 확인)
- 노출 조건: 운영 허용 목록 `app.mcp.allowed-scopes`(`APP_MCP_ALLOWED_SCOPES`)에 `coord:draft`가 있어야 하고, 연결 동의에 `coord:draft`가 있어야 한다. 관리자·시험 원장·일반 원장은 위 학원 연결 절에 열거한 각 역할의 도구를 사용할 수 있다. 실행 시 같은 조건을 다시 검사한다(`coord:draft` 동의가 없으면 403 `coord_admin_consent_required`, 동의는 있으나 역할·시범 목록 밖이면 403 `coord_role_required` — 2026-12-11). 요청 제한: 동의당 분당 600회(2027-01-01 120에서 올림, 2026-12-14 30에서 올림).
- 도구 실패 문장(2026-12-11, `McpToolErrors`): `tools/call`이 실패하면 `isError:true`와 한 줄 안내를 준다. 동의 누락(`*_consent_required`·`*_scope_required`·`insufficient_scope:*`)은 「권한 없음 · 필요한 동의: <동의 화면 항목 이름>(<scope>)」 + 다시 승인 안내, 역할·소유권 거절(`AccessDeniedException`, `admin_only`·`coord_role_required` 등)은 「권한 없음 · <사유>」 + 계정 역할·학원 연결 확인 안내, 입력 오류는 서버 안내 그대로, 네트워크·DB 연결·시간 초과만 「조회 실패: 서비스 연결 상태를 확인하세요.」, 그 밖의 예상 못 한 오류는 서버 오류 안내다. 감사 기록(`mcp_audit`)은 종전처럼 실패를 `DENY`로 남긴다.
- `academy:manage`의 LMS 도구(`academy_lms_*`)는 학원 소유자 검사를 TUTOR 또는 그 학원을 소유한 ADMIN으로 한다(2026-12-11, 원장 계정이 ADMIN인 경우 「강사 권한이 필요합니다」로 막히던 문제). 다른 회원의 학원은 ADMIN도 거절하며, 웹 LMS 운영 화면은 종전처럼 TUTOR 전용이다.
- `f2r_student_search {query, businessId?}` → `{businessId, matches:[{studentId, displayName(김○수), grade, gradeLabel(중2), classes, weekdays, lastCheckIn}], duplicateName}`. 재원생만, 부분 일치, 최대 10명. **실명·학교는 주지 않는다.**
- `f2r_attendance_check {date?, studentId?, classId?, businessId?}`는 Claude 앱·코디가 공통으로 쓰는 읽기 도구다. `coord:draft`, 단일 학생 조회와 같은 사업체 권한 검사를 적용한다. Claude 앱의 ADMIN은 `businessId`로 조회할 사업체를 선택할 수 있다. 날짜 기본값은 한국의 오늘이다.
  - 학생 한 명을 지정하면 기존 `{businessId,studentId,date,events:[{eventId,eventType,label,at,source}]}`를 그대로 반환한다.
  - 학생 없이 날짜만 보내면 원장 본인 학원의 예정 명단과 그날의 유효 기록을 한 번에 읽는다. 예정 근거는 학원 현황(`read_admin_dashboard`)·학생 검색과 같은 요일 규칙(`EasyAttendanceService.studentOverview(businessId, 날짜)`)이다: 원장이 직접 정한 요일(MANUAL)이 있으면 그것만, 없으면 그날 수업하는 반의 학생과 최근 4주 실제 등원 요일(ATTENDANCE)에 그날이 든 학생을 합친다(수업 요일이 비어 있는 가져온 반·반 없는 학생 포함). 재원(ENROLLED)만, 퇴원생 제외. 일정이 없으면 그날 기록된 학생만 반환하며 `notice`는 「오늘 예정된 학생 정보 없음」이다.
  - 반 없는 학원은 `{date,students:[{displayName,status,time?}],notice?}`. 반이 있으면 `{date,groups:[{className,present,absent,late,unrecorded,students}],notice?}`이며 개별 학생은 「반 없음」에 포함한다. 상태는 등원·결석·지각·미기록, 시각은 기록이 있을 때만 HH:mm이다. 등원 수에는 지각이 포함되며 결석은 명시된 결석 기록만 센다. 반이 지정되지 않은 등원은 그 학생의 당일 예정 반마다 표시한다. 종료일이 지난 반은 목록에서 제외한다. 여러 반에 배정된 학생의 반별 수는 학원 고유 학생 수와 다를 수 있다.
  - `classId`는 자기 학원의 한 반으로 좁힌다. 반이 없는 학원에는 「반이 없는 학원입니다」를 반환한다. 다른 학원의 반은 거부한다. 학생과 반을 동시에 지정할 수 없다. 학생 이름은 가리며 학부모·연락처 필드는 없다.
- `f2r_attendance_mark {requestId, studentId, eventType?, classId?, occurredAt?, businessId?}` → `{jobId, status:"review_required", approvalUrl, expiresAt, summary(가린 이름)}`. **기록하지 않는다.** 같은 계정·같은 `requestId`(8~64자)는 같은 작업. 그날 같은 구분의 유효한 기록이 있으면 `{status:"ALREADY_RECORDED", eventId, message}`로 초안을 만들지 않는다. `eventType` 기본 `CHECK_IN`(CHECK_IN·CHECK_OUT·ABSENT·LATE·EARLY_LEAVE). 시각은 한국 시간, 없으면 요청 시각(분 단위). 승인 유효시간 30분. 확인 대기 중이면 응답에 `planHash`가 들어 있다(대화창 확인용, 실명·학교는 여전히 없음).
- 등·하원 학부모 알림(반자동, 원장 확정 2026-12-20): 등원·하원(CHECK_IN·CHECK_OUT) 출결이 `completed`이면 `f2r_confirm`·승인 화면·코디 앱(`/api/dashboard/attendance` confirm) 응답에 `sendPageUrl`(`{base}/easy/attendance/notice/{eventId}`)이 붙는다. `GET /easy/attendance/notice/{eventId}`(TUTOR·ADMIN, 그 출결의 사업체 권한 `requireAllowedBusiness`, 결석·지각·조퇴·정정된 기록은 400)는 「[학원] ○○ 학생이 M월 d일 H시 mm분에 학원에 도착했어요(등원).」 문구(고칠 수 있음, 200자)와 「카톡으로 보내기」(카카오 공유 SDK, 키는 `APP_KAKAO_SHARE_JAVASCRIPT_KEY`)·「문구 복사」를 보여 준다. 서버는 보내지 않고 학부모 번호를 쓰지 않는다. 출결부 웹 화면에서 등원·하원을 저장하면 「학부모에게 카톡으로 알릴까요?」를 묻고 이 화면을 연다.
- `f2r_confirm {jobId, planHash}` (쓰기 도구) → 사용자가 대화에서 분명히 동의한 뒤에만 부른다. 승인 화면 `approve`와 같은 검사(대기 중·30분·`planHash` 일치·실행 직전 중복 재확인·기록 후 재확인)를 거쳐 `completed`. 응답은 가린 이름만. 출결 메모 `AI 코디네이터 요청 · 대화 확인 <loginId>`. 이미 처리됨·시간 초과·`planHash` 불일치 = `{error}`.
- **외부 연결은 대화 동의로 끝 (2026-12-24 원장 지시 「어디가서 누르게 하지 말고 대화창에서 승인하면 다 되게」)**: 외부 연결(Claude 앱·ChatGPT 등 OAuth 커넥터, `turn` 없는 `/mcp` 호출)의 `f2r_confirm`은 사용자가 대화에서 동의하면 그 자리에서 실행한다. 2026-12-13의 주입 방지 관문(다른 비서의 글을 읽은 연결을 30분 동안 원장 카드로 돌림)은 외부 연결에서 뺐다: 같은 연결을 쓰는 다른 작업 창이 비서방을 읽기만 해도 모든 창의 확인이 막혔다. 남는 확인: 도구 안내의 「사용자가 동의했을 때만」, `planHash`·30분 만료·계정 소유 검사, 기록 뒤 원장 코디 대화의 알림 한 줄과 「기록 취소」 카드(`f2r_undo {jobId}`, 카드 종류 `UNDO`, 10분 안, 취소할 수 없는 종류는 알림만). 비서 링크(AI_LINK) 비서는 MCP 연결이 없어 `f2r_confirm`을 부를 길이 없다. 코디 대화 턴의 남의 글 표시(`McpTaint`, 아래 휴대폰 작업)는 그대로다. 은행·공공기관 로그인은 사용자가 직접 한다.
- **학생·반 말 명령 (2026-11-19 추가, 같은 초안 → `f2r_confirm` → `f2r_undo` 흐름)**
  - `f2r_class_list {classId?, includeEnded?, businessId?}` → 반 목록(이름·선생님·요일·시간·정원·인원). `classId`를 주면 그 반 학생(가린 이름·학년 grade·gradeLabel·배정일). **학년 이름(2026-12-28 원장)**: 사람에게는 늘 `gradeLabel`(초6·중2·고1)로 말한다. `grade`는 저장된 숫자(초1=1 … 중1=7 … 고3=12, 0=모름)다. 규칙은 `StudentGrade`(화면은 `js/student_grade.js`)이고 `f2r_student_book`에도 `gradeLabel`이 있다.
  - `f2r_student_import {requestId, businessId?, rows}`는 `coord:draft`에 동의한 ADMIN 또는 자기 학원 TUTOR가 사용한다. 각 행은 `{name, school?, grade?, enrolledOn?, className?, monthlyFee?, memo?}`이고 한 번에 1~100행이다. 여러 사업체의 원장은 businessId를 지정한다. 등록일은 YYYY-MM-DD, 학년은 0~12(미입력 시 원장 저장값 0), 기본 수강료는 0 이상의 정수 원(미입력 시 NULL)이다. 연락처 등 추가 열은 거부한다.
  - 초안의 `summary.rows`에 행 번호, 가린 이름, 학년, 반, 수강료와 상태를 반환한다. 같은 학원에 이름·학년이 있으면 `EXISTS`, 빈 이름·입력 오류·명단 안 이름 중복은 `CHECK`와 사유, 나머지는 `NEW`다. `summary.counts`의 `newStudents/assignments/monthlyFees`는 NEW만 센다. 같은 요청 ID로 같은 초안을 다시 볼 수 있다.
  - 표를 확인하고 동의하면 `f2r_confirm {jobId, planHash}` 한 번으로 NEW 학생·반 배정·기본 수강료를 저장한다. 없는 반은 수업 요일 없이 만든다. 같은 승인 재시도는 이미 기록됨을 반환한다. 10분 이내 `f2r_undo {jobId}`는 이번에 만든 학생과 배정·신설 반을 함께 삭제한다. 다른 기록이 붙었거나 상태가 달라지면 묶음 전체를 보존하고 사유를 반환한다.
  - `f2r_tuition_bill_month {requestId, businessId?, month, withLinks?, dueDays?, studentId?, billedAmount?, delivery?}`는 `coord:draft`로 자기 학원 재원생 최대 300명의 월 청구 초안을 만든다. month는 YYYY-MM, 링크 기본값은 true, 기한은 기본 14일(1~60일)이다. `summary.rows`에 NEW·EXISTS·NO_FEE, `summary.counts`에 신규 청구 수·합계와 링크·기존·미설정 수를 반환한다. 잔액이 남은 기존 청구에는 유효 링크가 없을 때만 링크를 만든다. 학원의 등록 계좌를 쓰고 끝 네 자리만 표시한다. 적용 계좌가 없으면 `needsBankAccount=true`와 설정 화면 주소를 반환한다. 승인 전에 적용 계좌가 바뀌면 새 초안을 요청한다. `businessId`를 생략하면 원장의 사업체가 하나일 때 그 사업체를 쓰고, 여럿이면 「businessId로 사업체를 선택해 주세요.」를 돌려준다(입금 대조 `f2r_tuition_deposit_check`도 같다). 이전에는 생략 시 서버 오류가 났다.
  - `delivery`: `SHARE`(기본, 위와 같음) 또는 `TALKPAY`(카톡 결제 청구, 1단계 가짜 연결). TALKPAY는 링크를 만들지 않고, 승인(`f2r_confirm`) 때 금액>0인 NEW·EXISTS 행마다 학부모 휴대폰으로 청구를 보낸다. 번호는 서버가 `easy_students.parent_phone`에서 읽고 `summary.rows[].phone`에는 `****-1234`만, 없으면 `phoneMissing=true`(보내지 않음). `summary.counts`에 `talkBills`·`phoneMissing`이 더해진다. 결과 `label` = 「카톡 청구 N건 보냄 · 번호 없음 M명 · 실패 K건」. 청구 링크 스위치(`app.payment.enabled`)가 아니라 `buildit.tuition.talkpay.provider`(OFF|FAKE, 기본·운영 OFF)로 열린다. OFF면 초안이 「카톡 청구가 아직 연결되지 않았어요…」로 거절된다. 예외: 시연 학원(`buildit.codi-demo.academy-id`)의 시연 학생(「시연별」, 1,200원)은 OFF에서도 가짜 연결과 가짜 번호(`****-0001`)로 보내고, 제목·결과에 「시험 · 돈이 움직이지 않아요」가 붙으며 결과에 원장 전용 `talkPayDemoUrl`(학부모 화면 미리 보기)이 온다. 설계: [easy/payment/TUITION_PAYMENT_DESIGN.md](easy/payment/TUITION_PAYMENT_DESIGN.md) §7.
  - 월 청구 확정은 청구·링크를 한 트랜잭션에 저장하고 `sendPageUrl`을 반환한다. `GET /easy/billing/send/{batchId}`는 로그인 후 해당 묶음을 확정한 원장이 24시간 동안 연다. 다른 계정은 403, 만료는 410이다. 학생별 가린 이름·미납 금액·확인번호·카카오 공유 버튼을 표시한다. 「보냄」은 해당 브라우저에만 저장한다.
  - `f2r_tuition_deposit_check {requestId,businessId?,month?}`는 대상 월(기본 이번 달)의 수입·계좌 거래에 기존 대조를 즉시 적용한다. `depositSummary.autoRecorded`는 이번 요청의 자동 기록(가린 이름·금액), `review`는 확인이 필요한 입금(matchId·사유), `unpaidCount`는 그 달 미납 학생 수다. 같은 요청은 저장된 결과를 반환한다. `f2r_tuition_deposit_decide {matchId,decision}`은 CONFIRM 또는 DISMISS 초안을 반환하고 원장이 동의한 뒤 `f2r_confirm`으로 실행한다. 후보 수납을 특정하지 못하면 수납 화면에서 고른다. 통장 거래를 저장한 `save_easy_site_rows` 응답은 입금 확인을 제안한다. 청구 링크 스위치가 꺼져 있으면 코디 청구·입금 요청을 거절한다.
  - `f2r_student_change {requestId, action, …}` (쓰기 도구, 초안만) — `CREATE`(name 필수, school·grade·enrolledOn·memo) / `UPDATE`(studentId 필수, 바꿀 것만 name·school·grade·status·memo·monthlyFee(0 이상 정수 원, null로 해제, 생략 시 유지). 기본 수강료는 다른 항목과 따로 보낸다; 퇴원 `status=WITHDRAWN`, 졸업 `GRADUATED`). 원장(TUTOR)은 자기 학원 학생만, 다른 학원에도 기록이 있는 학생의 원부는 바꾸지 않는다(2026-12-14). **학생·학부모 연락처는 받지 않고 수정 때도 기존 값 유지.** 같은 이름의 재원생이 있으면 제목에 경고.
  - `f2r_class_change {requestId, action, …}` (쓰기 도구, 초안만) — `CREATE`(name 필수, teacherName·weekdays·startTime·endTime·room·capacity) / `ASSIGN`(classId·studentId) / `MOVE`(classId→targetClassId, studentId) / `RELEASE`(classId·studentId) / `WEEKDAYS`(studentId·weekdays, 빈 목록=미정). 반 수정·종료는 말 명령에 없다(출결부 화면).
  - 초안 응답: `{jobId, kind, status:"review_required", planHash, summary:{title(가린 이름)}, message}`. 단건 학생·반 변경은 기존 `EasyStudentService`·`EasyAttendanceService`를 사용한다.
  - 단건 변경 되돌리기(10분 안): 학생 등록 → 퇴원 처리+메모 `(AI 등록 취소)` / 학생 수정 → 이전 값(그사이 다른 곳에서 바뀌었으면 거절) / 반 만들기 → 반 종료(그사이 학생이 배정됐으면 거절) / 배정 ↔ 빼기 / 이동 → 원래 반으로 이동 / 수업 요일 → 이전 요일(그사이 바뀌었으면 거절).
- **수강료·장부 말 명령 (2026-11-19 추가)**
  - `f2r_tuition_status {month?, status?, businessId?}` → 그 사업체의 월별 수납(가린 이름·청구·납부·잔액·상태·paymentId)과 합계·미완납 수. `month` 기본 이번 달, `status` UNPAID·PARTIAL·PAID.
  - `f2r_ledger_summary {from?, to?, businessId?}` → 기존 손익계산서(`EasyFinancialStatementService.incomeStatement`) 요약: 수입·지출·순이익·시산표 균형·큰 항목 5개씩. 기본 이번 달 1일~오늘.
  - `f2r_tuition_change {requestId, action, …}` (쓰기 도구, 초안만) — `BILL`(청구 등록: studentId·month·billedAmount, paidAmount·paidOn·payMethod·memo; 같은 달 청구가 있으면 거절) / `PAY`(납부 기록: paymentId 또는 studentId+month, `amount`=이번에 받은 금액을 누적 납부액에 더함, paidOn 기본 오늘·payMethod). 금액 0~1억 원. 제목에 금액·누적·완납/잔액을 적는다. 실행은 기존 `EasyTuitionService.create/update`만. **실제 결제·송금·수납 삭제·분개 작성은 없다.**
  - 되돌리기(10분 안, 그사이 납부액이 바뀌지 않았을 때만): 청구 → 그 청구 삭제 / 납부 → 이전 납부액·납부일·방법. 납부 실행 직전에도 초안 때 납부액과 같은지 다시 확인한다.
- 동명이인 선택(P1-A). `f2r_student_search`의 후보에는 `studentId`, 가린 이름, 학년, 현재 반, `studentRef`가 있다. 같은 사업체에 같은 이름이 둘 이상이면 출결·수강료·수업/채점 초안에서 사용자가 고른 후보의 `studentRef` 또는 다른 동명 학생과 구별되는 `studentGrade`(정수)·`studentClass`(반 이름)를 함께 보낸다. 학년·반까지 같으면 사용자가 학생 번호를 확인한 뒤 해당 후보의 참조를 사용한다. 단일 학생은 기존 입력을 그대로 쓴다. 누락·불일치 시 JSON-RPC 응답은 `result.isError=true`, `result.structuredContent={status:409,code:"AMBIGUOUS_STUDENT",message,candidates}`이며 같은 내용을 `content`의 JSON 텍스트로도 제공한다. 초안은 생성되지 않는다. 수납 ID(paymentId)를 지정한 납부에는 실제 청구 대상 학생의 선택값이 적용된다.
- 채점 사건(P1-A). `f2r_record_change`의 `GRADING`은 같은 사업체·학생·출처에서 `examRef`가 같으면 기존 `gradingId`와 `reused=true`를 반환한다. 시험 참조가 없으면 연결 수업일 또는 `lessonDate`를 쓰고, 둘 다 없으면 `gradedOn`을 사용한다. 한 학생이 같은 날 여러 시험을 치르면 각 시험에 서로 다른 `examRef`를 사용한다.
- 귀속 확인(P1-A): 일반 초안·실행 결과의 `summary.target`에서 사업체와 해당 학생·반·수납·기록 ID를 확인할 수 있다. 생성된 ID는 실행 후에 표시한다. 감사 이벤트는 같은 대상 ID와 가린 이름·학년을 기록한다.
- **학생부 말 명령 (2026-11-19 추가, V1124)**
  - `f2r_student_book {studentId, businessId?}` → 최근 출결 30건·수업 기록·채점 기록(사진 수)·오답 기록(유형별 횟수). `displayName`(가린 이름), 학교 없음. 디지털 모의고사(APP) 기록은 `status`가 `NOT_TAKEN`(미응시)·`TIMEOUT`(시간 초과)일 수 있고, 이때 점수·틀린 문항은 비어 있어 평균·오답 집계에 들어가지 않는다. 정답 없는 문항(녹음·서술형)은 틀린 문항에 넣지 않는다.
  - **채점 전 업로드 → Claude 채점**: `f2r_grading_pending {studentId?}` → 채점 전(PENDING) 목록(가린 이름·사진 종류별 수) / `f2r_grading_photos {gradingId}` → 결과 `content`에 텍스트(메타·이미지 라벨·채점 안내) 1개 + **JPEG 이미지 블록 여러 개**(문제지 → 정답지 → 학생 답안 → 채점된 답지 순, `McpGateway.MultiImageBlocks`) / `f2r_grading_save {gradingId, totalCount, correctCount?, wrongItems, feedback, subjectArea?}` → 변경이 있으면 `status:review_required`와 가린 이름·학년·반·과목·날짜가 담긴 `summary`를 반환한다. 원장 확인 후 `f2r_confirm(jobId, planHash)`을 호출하면 기존 행을 갱신하고 `result.bookUrl`을 돌려준다. 같은 결과는 `saved:true, unchanged:true, status:GRADED, bookUrl`을 반환하며 기록과 감사 이벤트를 추가하지 않는다 / `f2r_weakness_save {studentId, summary, topics[{topic, level, evidence}]}` (쓰기, 바로 저장, 쌓임). 관리자와 학원 원장(TUTOR, `TUTOR_COORD_TOOLS`) 모두 쓸 수 있다(2026-12-11): 원장은 자기 학원의 연결된 학생만(`requireLinkedStudent`), 관리자도 그 학원 학생만(`describe`) — 다른 학원 학생이면 거절.
  - **디지털 모의고사 예전 채점 기록 정리 (2026-12-11, V1208)**: `f2r_grading_cleanup {requestId, businessId?}` (쓰기 도구, 초안만, 관리자·학원 원장) → 내 학원의 앱 응시 기록 중 고칠 건수만 센다: `summary.counts {timeoutRows, notTakenRows, keylessRows, keylessItems, gradingRows, examResultRows, studentsAffected, weaknessToRegenerate}`와 한 줄 `summary.title`(이름 없음). 고칠 것이 없으면 초안 없이 `status:"NOTHING_TO_CLEAN"`. 동의 뒤 `f2r_confirm(jobId, planHash)` → 한 트랜잭션에서 백업(`grading_cleanup_backups`) 후 고치고 `result {label, counts, weaknessStudentIds}`. 되돌리기는 10분 안 관리자 `f2r_undo`, 그 뒤는 DOMAIN.md의 복원 SQL. 되돌리기는 줄마다 지금 값이 정리 직후 값(백업 `after_hash`, V1213)과 같을 때만 돌리고, 정리 뒤 선생님이 고친 줄·예전 백업(after_hash 없음)은 건너뛴다: `f2r_undo` 응답에 `undoCounts {restored, skippedChanged, skippedOldBackup}`와 건너뛴 수를 쓴 `message`. 약점 정리는 바꾸지 않으며 `weaknessStudentIds`마다 `f2r_student_book` → `f2r_weakness_save`로 다시 정리한다.
  - `f2r_student_book` 결과에 `bookUrl`(학생부 화면)과 `weakness`(최신)·`weaknessHistory`. 원장이 "그동안 기록 보여줘"라고 하면 AI가 요약과 함께 이 링크를 준다.
  - **학습 기록·오답 진입 (2026-12-11)**: `f2r_student_book` 결과에 `learningRecord {attempts[], assignedUnfinished[]}`와 `latestReviewUrl`을 더한다. `attempts`(최근 10건)는 TestPrep·디지털 모의고사 응시의 `{attemptId, examCode, title, kind, kindLabel, score:"점수/만점", correct:"맞은 수/전체", submittedAt, assignment:"APP"|"CLASS", assignmentId?, wrongItems[{no, tag, outcome:"UNANSWERED"|"WRONG", teacherNote?}]}`이다. `tag`는 문항 유형(해설의 포인트), `teacherNote`는 문항 채점 정정 이유다. `assignedUnfinished`는 배정됐지만 제출하지 않은 시험 `{examCode, title, kind, status:"NOT_STARTED"|"IN_PROGRESS", assignedAt?, assignmentId?, opensAt?, closesAt?}`이다. `latestReviewUrl`은 최근 응시의 오답 화면으로, 개인 배정은 `/dashboard/exam-results?businessId=&attempt=&q={첫 틀린 번호}`, 반 배정은 `/dashboard/exam-assignments?businessId=&assignmentId=`이다. 자기 학원 학생만 읽는다(다른 학원은 403). 무엇을 복습하고 어떤 세트를 어떤 순서로 풀지는 AI가 이 자료로 정하며, 배정은 `f2r_exam_assign` 초안 → 동의 → `f2r_confirm`을 쓴다.
  - `f2r_record_change {requestId, action, studentId, …}` (쓰기 도구, 초안만) — `LESSON`(lessonDate 기본 오늘, lessonRange·homeworkCheck DONE/PARTIAL/NOT_DONE·homeworkDoneNote·nextHomework·teacherNote·classId) / `GRADING`(gradedOn·subjectArea·material·totalCount·correctCount(없으면 전체−틀린 수)·`wrongItems[{no, topic, reason}]`·feedback·lessonRecordId). 이미 채점된 답지 사진은 AI가 대화에서 읽고(사진은 이 도구로 받지 않음), 실행 뒤 `result.linkUrl`(`/easy/records?businessId=&studentId=&grading=`)에서 사용자가 사진을 올린다. 되돌리기(10분 안) = 그 기록 삭제(사진 포함).
- **입시상담 검색 개선 (2026-12-27)**: 매일 공개되는 「바뀌는 입시」 글은 공개일부터 따로 넣지 않아도 찾는다. 대학을 말하지 않은 질문에서 공식 근거가 없거나 어긋나고 맞는 글이 있으면 `noEvidence` 대신 그 글을 `evidence`로 준다. 학생 코디(`/api/student-app/codi` 대화)에도 같은 이름의 도구가 있으며 학생별 「입시상담·입시 뉴스」 스위치를 따른다.
- **입시상담 근거 검색 (2026-12-01)**: `admissions_search {question, academicYear?(2027·2028), terms?(질문의 말을 바꾼 공식 입시 용어 최대 8개)}` (읽기, 별도 동의 없음 — 공개 입시 자료) → `{ok, message?, academicYear?, evidence?, notes?, sources[{kind,title,url?}], answerRules}`. 홈페이지 입시상담(`/api/admissions/chat`)과 같은 검색·차단 규칙(`AdmissionsChatService.prepare`)을 쓰되 **서버는 LLM을 부르지 않고 상담 기록도 남기지 않는다** — 답은 연결한 AI(클로드 앱)가 evidence만 근거로 쓴다. answerRules는 홈페이지와 같은 근거·금지 규칙에, 학생 상황 질문이면 ① 상황 정리 ② 전형·대학별 비교 ③ 지금 할 일 순서로 자세히 답하라는 지시를 더한 코디 전용 규칙이다(`CODI_ANSWER_RULES`, 2026-12-02). 홈페이지 상담은 기존 간결 규칙 그대로. message가 있으면(합격 판단 요청·미수집·2028 미발표 등) 그 안내를 그대로 전한다. 연결(grant)당 분당 30회. **2026-12-02 보완(코디 검색 시험 후속)**: ① 근거가 질문과 맞지 않으면 `noEvidence:true`와 message 「F2R 자료에 아직 없습니다…」를 주고 evidence·sources는 비운다(2029~2031학년도 대학별 질문, 또는 질문 주제어(공통어·말투·숫자 제외)를 하나도 담지 않은 근거만 있을 때 — 평가 세트 정답 근거로 재 정답 문항 오차단 0건). 홈페이지 상담은 이 판정을 쓰지 않는다. ② 9등급제↔5등급제 등급 환산 질문은 환산 전용 안내(`MSG_GRADE_CONVERSION`). ③ "합격은 확실하죠", "무조건 붙겠죠"처럼 합격 단정을 요구하는 표현도 합격 판단 질문으로 막는다. ④ 대학을 말하지 않은 제도 질문은 교육부·평가원·대교협 제도 항목(`official:R…`)을 대학별 2028 시행계획 요약(`official:U…`)보다 앞에 둔다. ⑥ (2026-12-03) 대학 원문 자료(공식자료 원문, 제목·발행처만 있는 근거)는 그 대학을 말한 질문에만 쓴다. 대학을 말하지 않은 질문에는 대학에 묶이지 않은 원문만 쓴다(홈페이지 상담도 같음). 자료와 딸린 전형 항목은 그대로 둔다. ⑤ 근거 발췌는 본문 앞 400자 대신 첫 문장 + 질문 키워드가 든 문장을 본문 순서로 400자 안에서 고른다(건너뛴 자리 "…"). 홈페이지 상담 근거도 같은 발췌를 쓴다.
- **NewStart 지피지기 자료 읽기 (2026-12-14)**: 동의 `newstart:read`(「NewStart·지피지기 자료」) + ADMIN 둘 다 있어야 도구 목록에 보이고, 실행 때 다시 검사한다(없으면 403 `newstart_admin_consent_required`). 읽기 전용, 연결(grant)당 분당 30회. 기존 키워드 검색(`NewstartKnowledgeRetrievalService.retrieveForQuestion`, `/api/muse/newstart/knowledge/search`와 같음)으로 ACTIVE 자료만 읽는다.
  - `newstart_case_search {query(≤200), limit?(1~10, 기본 5)}` → `{query, items:[{id,title,sourceType,category,date,excerpt(≤300자)}], message?, trust}`.
  - `newstart_case_read {id}` → `{id,title,sourceType,category,confidence,sourceDate,effectiveFrom,effectiveTo,tags,summary,content(≤20000자),truncated,relatedCaseIds,trust}`. ACTIVE가 아니거나 없으면 404 `newstart_case_not_found`.
  - 한글 표시(2026-12-23): `sourceType`(예: 운영자 경험·카페 댓글·실제 사례)과 `confidence`(높음·보통·낮음 등)는 한글 값으로 나가고, 제목·요약·본문·태그에 섞인 아는 영문 표시도 한글로 바꾼다(`McpNewstartLabels`). DB 값은 그대로이고 모르는 표시는 지우지 않는다.
  - 가림(`McpPersonalInfoMask`): 전화·이메일·주민번호·계좌·카드(`McpRedaction`) + 「성명: 홍길동」「홍길동 씨·님」 이름 → 홍○동, 시·구 아래 주소(동·읍·면·번지·도로명 번호·동호수) → 「(이하 주소 가림)」 등. 원문 링크(`sourceUrl`)·작성자 계정(`createdBy`·`updatedBy`)·첨부 원본 파일은 주지 않는다. 같은 가림을 `read_newstart`·`read_admissions`(일반 조회 도구) 응답에도 적용한다(이름 칸 값은 홍○동, 작성자·닉네임 칸은 「(작성자)」).
  - `newstart_case_register {title(≤150), situation(≤4000), progress(≤6000), resultConfirmed, sourceKind(카페 사례|상담 사례|운영자 경험), result?, comparison?, relatedIds?(≤20), sourceDate?}` (쓰기 표시, 원장 지시 2026-12-23) → `{id,title,content,status,unchanged,missingRelatedIds?}`. 원장이 연결한 비서가 쓴다(뮤즈 2026-12-23, 다른 비서 2026-12-29): `newstart:read` + ADMIN. 관리자가 아니면 목록에 없고 불러도 403 `newstart_admin_consent_required`. 승인 대기 없이 바로 ACTIVE이고 상태 기록이 남는다. 모든 글은 저장 전에 가린다(`McpPersonalInfoMask.maskCase`: 기존 가림 + 전화·계좌번호 통째 + 「○○님」·「별명: ○○」). `createdBy`·`authority`·`tags`에 「뮤즈 등록」(다른 비서는 「비서 등록」), 결과 미확인이면 제목 앞에 「[확인되지 않은 사례]」. 같은 제목·상황·진행 내용은 다시 만들지 않는다(`dedup_key`). 「상담 사례」는 비공개 상담 분류라 회원 검색에 나오지 않는다. 고치기·내리기는 관리자 지피지기 화면. 연결당 분당 10회.
  - `newstart_case_search`는 바깥 비서가 부르면 질문(가림)과 찾은 번호를 `codi_jipijigi_records`에 저절로 남긴다(원장 지시 2026-12-23). 관리자 연결과 「코디 고치기」에 동의한 회원(2026-12-30부터)만이며, 남긴 때는 결과에 `afterAnswer`(해결됐는지 묻기)가 붙는다. 저장에 실패해도 찾기 결과는 그대로다. 코디 자신의 대화는 남기지 않는다.
  - `newstart_result_save {question, outcome(해결됨|아직), note?, relatedIds?(≤10)}` (쓰기 표시) → `{saved}`. 지피지기를 읽을 수 있는 연결(회원 포함)이 쓴다. 동의하지 않은 회원은 `saved:false`와 안내.
  - `newstart_record_list {days?(1~90, 기본 7)}` → `{searches, notFound, 해결됨, 아직, items[]}`(최대 200건, 회원 식별 정보 없음). `newstart:read` + ADMIN만.
- **NewStart 비대면 질문 읽기·답변 (2026-12-16)**: 지피지기 자료 도구와 같은 문턱(`newstart:read` + ADMIN, 아니면 숨김·403 `newstart_admin_consent_required`), 연결(grant)당 분당 30회. `NewStartConsultationService`의 관리자 메서드를 그대로 쓴다(`McpNewstartConsultTools`). 본문·별명·사례 제목은 `McpPersonalInfoMask` + `McpRedaction`으로 가리고, 회원 실명·연락처·사례 원문 링크는 주지 않는다.
  - `newstart_consult_list {}` → `{waiting, items:[{consultationId,status,statusLabel,member:"(회원) 별명",preview(≤120자),lastMessageAt,waitingQuestions,linkDebt}], message?, trust}`. 회원 새 질문이 있는 상담 먼저, 그다음 최근 순.
  - `newstart_consult_read {consultationId}` → `{consultationId,member,status,statusLabel,atozStep,atozTitle,hasDebtProfile,relatedCases[{id,title,label}],messages[{messageId,author,content,createdAt}],trust}`. 운영자가 읽은 것으로 표시된다(`adminThread`).
  - `newstart_consult_research {consultationId}` (쓰기 표시) → 운영자 전용 AI 조사 메모 `{messageId,author:"AI_RESEARCH",content,createdAt,operatorOnly:true,trust}`(`adminResearch`, 회원에게 안 보임).
  - `newstart_consult_answer_draft {consultationId, content(≤2000), confirmToken?}` (쓰기 표시) → 열쇠 없이 부르면 저장하지 않고 `{status:"needs_confirmation", summary(상담 번호·답변 전문), confirmToken, expiresInMinutes:30}`. 원장이 대화에서 동의하면 같은 `consultationId`·`content`에 `confirmToken`을 붙여 다시 불러야 `adminAnswer`로 등록 → `{status:"ANSWERED",consultationId,messageId,createdAt}`. 열쇠는 연결·상담·내용 해시에 묶여 30분 안에 한 번만 쓰며, 다르거나 만료면 409 `confirm_token_invalid_or_expired`(업무 공간에 묶인 `f2r_confirm` 작업이 아니라 서버 메모리 열쇠다).
  - `newstart_consult_remove {consultationId, confirmToken?}` (쓰기 표시, 원장 결정 2026-12-17 「원장이 승인」) → 열쇠 없이 부르면 지우지 않고 `{status:"needs_confirmation", summary(상담 번호·첫 회원 질문 ≤120자, 가림), confirmToken, expiresInMinutes:30}`. 원장이 대화에서 승인하면 같은 `consultationId`에 `confirmToken`을 붙여 다시 불러야 `adminDelete`로 상담과 대화를 물리 삭제 → `{status:"DELETED",consultationId,preview}`. 열쇠는 답변 열쇠와 같은 방식이되 동작 이름(답변/지우기)까지 묶여 서로 쓰이지 않는다. 다르거나 만료면 409 `confirm_token_invalid_or_expired`.
  - **먼저 알리기**: 회원이 새 비대면 질문을 만들면(커밋 뒤) 기존 메일 알림과 함께 코디 대화방이 있는 관리자마다 가장 최근 방 하나에 「뉴스타트 새 비대면 질문: <가린 앞 60자> (상담 N번)」 한 줄을 올린다(`NewStartConsultationCodiAlert` → `OwnerDraftInbox.post`). 회원 별명·실명·연락처는 넣지 않는다. 어떤 실패도 상담 저장에 영향 없음. 코디 대화방이 없는 관리자는 메일만 받는다.
  - 운영자 상담 화면·회원 상담의 비슷한 사례 요약은 자료에 남은 영문 코드를 한글로 보여 준다(`NewStartAtozCaseService.humanSummary`: 「공식확인 전(NOT_CHECKED)」 → 「공식 확인 전」, `MEMBER_COMMENTER` → 댓글 회원 등, 모르는 괄호 코드는 뺌). 운영자 화면 JS는 AI 조사 메모에도 같은 변환을 한다.
- **TESTPREP 현황 (2026-12-01)**: `testprep_overview {days?(1~365, 기본 14)}` (읽기, 관리자만) → `{totalExams, totalQuestions, kinds[{kind, publishedExams, otherExams, questions, taskTypes{type:count}}], recentDays, recentCount, recent[{examCode,title,kind,status,questions,taskTypes,createdOn}](최대 30)}`. 지문·선지·정답은 읽지 않는다(`TpQuestionRepository.countByExamAndTaskType`).
- **코디 훈련 통로 (2026-12-16)**: 원장(ADMIN)+`coord:draft`만. 외부 커넥터 전용(코디 대화 턴 목록에는 없음). `codi_training_say {message}` → 원장 코디의 숨은 훈련 대화(`trainingConversation(room)`, 원장 지금 대화 불변)에 휴대폰 손 켠 채 한 턴 → `{message, cards[{id,type,summary,trainingCanPress}], tools, model?}`. `codi_training_card {cardId}` → 훈련 대화 카드 승인, `ASK_ASSISTANTS`·`PHONE_START`·`PHONE_CANCEL`만(그 밖은 `{refused:true,status:403,reason}`). **코디 시험지 (2026-12-24)**: `codi_training_say {message, exam:"START"|"RESULT"}` → `exam`이 있으면 `message`는 보내지 않는다. `START`는 `resources/codi/exam/codi-exam-r2.json`의 30문제(실제로 틀렸던 지시, 시험용 이름·자료)를 세 모델에 뒤에서 풀리고, `RESULT`는 `{version,status(NOT_STARTED|RUNNING|DONE),questions,tools,missingTools,models[{model,done,correct,wrong,errors,averageSeconds,usd,wrongAnswers[{id,area,question,why,calls,answer}]}]}`. 도구는 실행하지 않고 시험용 결과만 준다(기록·발송 없음). 점수는 서버 메모리에만 있어 서버가 다시 켜지면 없어진다.
- **회원용 코디 손 (2026-12-22)**: `GET /api/codi/phone/member` → 열리지 않은 계정 `{open:false}`, 회원 `{open, enabled, phoneReady, apps[{packageName,label,picked}]}`. `PUT` `{packages[1~30]}`(같은 출처, 앱 고르고 켜기) → 204, 휴대폰에 없거나 은행·카드·간편결제·설정·설치 앱이면 400. `DELETE`(끄기) → 204. 열어 줄 회원은 설정 `buildit.codi-app.member-phone-users`(쉼표 id, `*`=감사회원 모두)이고, `buildit.codi-app.member-phone-from`(기본 2026-12-29, 한국 날짜)부터는 감사회원 모두에게 열린다. 열려도 처음에는 꺼져 있고 회원이 직접 켠다. 외부 커넥터는 scope `phone:member`(회원 동의 화면의 체크하지 않은 칸을 회원이 고른 때만)로 `codi_phone_step`의 회원판을 쓴다: `open_app|tap|type|scroll|back|note`, 고른 앱에서만, 화면 사진 없음, 보내기·결제·삭제·로그인은 `HUMAN_REQUIRED`(회원이 휴대폰에서 직접), 고른 앱 밖은 `OUTSIDE_SCOPE`(이름·글 가림), 고르지 않은 앱·그 밖의 동작은 `NOT_ALLOWED`, 꺼져 있으면 `status:OFF`. 원장·강사 길(`coord:draft`)은 그대로다.
- **외부 비서의 코디 손 직접 조작**: 외부 커넥터의 ADMIN·TUTOR와 `coord:draft`. `codi_phone_step {includeScreenshot?}`으로 현재 화면·`screenId`·누를 수 있는 `targets`를 받는다. 비서가 직접 고른 `{screenId, node, includeScreenshot?}`를 보내면 한 번만 누르고 새 화면을 반환한다. 화면 ID는 사용자·연결에 묶이며 2분 뒤 만료된다. 사용한 ID는 다시 쓸 수 없다. 화면 변경·동시 작업·사람이 처리해야 하는 버튼 앞에서는 멈춘다. 화면을 따로 공유 중인 비서는 `includeScreenshot:false`를 쓸 수 있다. `action=back|home|scroll|open_app|open_link|long_press|type|focus_spot`으로 한 번의 동작을 지정한다. `type`은 키보드가 열린 단일 일반 입력칸의 글을 통째로 바꾸며 전송하지 않는다. `value:""`이면 칸을 비운다(2026-12-23, `steps`에서는 쓰지 않는다). 읽은 뒤 안내 글만 바뀌거나 번호가 밀린 칸은 같은 칸으로 보고, 적힌 글이 바뀌었으면 `STALE`이다. 입력칸이 여럿이면 커서가 있는 칸의 번호를 `node`로 함께 보낼 때만 그 칸에 넣는다(코디 앱 0.4.65부터, 이전 앱은 `node_required`). 최신 APK의 실제 초점(`focused:true`)이 확인되면 node는 생략할 수 있다. 입력칸의 hint를 라벨로 사용하고 `node_required|node_not_editable|no_focused_input|keyboard_not_open`을 구분한다. `focus_spot`은 같은 사진의 정규화 좌표 value="x,y"(0~999)로 기기에서 검증한 일반 입력칸에만 초점을 준다. `send:true` 전송 단추를 tap하면 승인 카드 없이 바로 한 번 누른다(원장 2026-12-22). 누르기 직전 앱·입력 글·단추가 그대로인지 휴대폰이 확인하고, 메시지·질문 입력칸이 확실하지 않거나 은행·결제 화면이면 `HUMAN_REQUIRED`이다. 자세한 조건·검증은 [코디 손 입력칸과 전송 승인](codi/CODI_HANDS_INPUT_APPROVAL.md). 코디 손 자체의 모델 판단은 운영 기본으로 중지하며 `CODI_PHONE_MODEL_PLANNING_ENABLED=true`로만 다시 켠다. 사용자가 코디 앱(0.4.64+) 알림에서 화면 공유를 멈추면 화면도 조작도 내보내지 않고 `stepOutcome:SHARE_PAUSED`를 돌려준다. 이 경로의 `modelCalls`는 0이고 누르기가 불확실하면 새 화면을 먼저 확인한다. 이동 동작 `recents`·`split_screen`·`quick_settings`·`notifications`(2026-12-22)는 화면 글이 바뀌고 있어도 실행하며, 매수·매도 단추는 누를 목록에서 뺀다. 이 한 동작은 `GET /api/codi/phone/now`에 작업 중으로 나오지 않는다. 누르기는 번호가 밀려도 글·종류·자리가 모두 같은 요소가 하나뿐이면 그 요소를 누르고, 바뀌었거나 없으면 `STALE`이다. 숫자가 5개 이상인 제목(시세 목록)은 숫자만 바뀌면 같은 화면으로 본다.
- **가려진 단추 (2027-01-02, 코디 앱 0.4.83+)**: `codi_phone_step` `tap`은 가운데가 다른 단추에 가려졌으면 가려지지 않은 자리를 누르고, 통째로 가려졌으면 누르지 않고 `COVERED`를 준다(`scroll`로 옮긴 뒤 다시 누름). 작은 영상 창·코디 동그라미가 덮고 있으면 휴대폰이 그 아래 단추를 직접 누른다(명령 `tap`의 `inApp:true`, 예전 앱은 보통 누르기).
- **외부 비서의 동작 묶음 (2026-12-22)**: `codi_phone_step {steps:[{action, label?, value?}], includeScreenshot?}`. 최대 6개, `screenId`·`node`·`action`·`value`와 함께 쓰지 않는다. `action`은 `open_app|open_link|tap|type|scroll|back|home|note`. `tap`은 `label`이 보이는 단추 이름과 똑같고(띄어쓰기 무시) 하나뿐일 때만 누른다. `note`는 `label`이 든 화면 글 한 줄을 `value` 이름으로 서버 메모리에 10분 기억하고(연결별, 6개까지), `type`의 `{{이름}}`에 그대로 넣는다. `type`은 넣은 글이 화면에 보여야 끝난 것으로 보며, 입력칸이 여럿이면 커서가 있는 칸 하나에만 넣는다. 결과 `{stepOutcome, completed, requested, steps[{action,label?,outcome}], screenId, targets}`. 전부 끝나면 `STEPS_DONE`, 아니면 멈춘 이유(`LABEL_NOT_FOUND`·`LABEL_NOT_UNIQUE`·`SCREEN_CHANGED`(옮기는 동작 없이 화면이 바뀜)·`SEND_SEPARATELY`·`TEXT_NOT_SHOWN`·`NO_CHANGE`(단추를 눌렀지만 화면 글과 단추가 그대로임. 듣지 않았을 수 있으니 화면을 보고 정함)·`NOTE_MISSING`·`NOTES_FULL`·`TEXT_TOO_LONG`·`TIME_LIMIT`(40초가 지나면 새 동작을 시작하지 않음) 또는 한 동작의 결과). 전송 단추는 묶음에서 누르지 않으며, 결제·송금·삭제 제한은 한 동작과 같다. 형식이 틀리면 400 `invalid_phone_steps`이고 아무 동작도 하지 않는다. `type` 뒤에는 추천 목록 때문에 제목이 바뀌어도, 넣은 글이 입력칸에 그대로 있고 전송 단추가 없으면 이어 간다(대화방이면 `SCREEN_CHANGED`로 멈춤). `open_app`은 「네이버」=「NAVER」, 「뮤즈」=「Muse」처럼 한글로 부르는 이름도 찾는다.
- **외부 비서의 PC 손 (2026-12-25)**: 외부 커넥터의 ADMIN과 `coord:draft`. `codi_pc_step {steps?:[{op, target?, text?, url?, x?, y?, end_x?, end_y?, key?, keys?, dy?, ms?}], includeScreenshot?}`(최대 8개). `op`은 `open_app|open_url|press|click|double_click|right_click|drag|type_text|key|hotkey|scroll|wait_ms`. `steps`가 없으면 화면만 본다. 응답 `status`는 `DONE|STOPPED|DECLINED|NO_APP|PRIVATE|BUSY|WORKING|NOT_CONNECTED`, `results[]`, `app`·`window`·`screen`(단추 목록과 글)과 앱 창 사진. 45초 안에 끝나지 않으면 `WORKING`이고 다음 호출이 그 결과를 `earlier:true`로 받는다. 서버는 모델을 부르지 않는다. PC가 두 대 이상 켜져 있으면 결과에 `pcsOn`·`pc`(움직인 PC 번호)가 붙고, 방금 켠 PC에 시키며 `pc`로 다른 PC를 고를 수 있다(2026-12-29).
- **제미나이 화면 이름 (2026-12-23)**: 휴대폰은 제미나이 화면을 `Google`(`com.google.android.googlequicksearchbox`) 앱으로 알려 준다. 화면에 제미나이 입력칸·단추가 있거나 제미나이 메뉴(사이드바)가 있으면 `codi_phone_step`·`codi_phone_screen` 응답의 `app`·`package`를 `Gemini`·`com.google.android.apps.bard`로 준다. 비서가 그 이름으로 돌아가면 구글 첫 화면이 아니라 제미나이가 열린다.
- **위험 화면 경고 (2026-12-22)**: `codi_phone_step` 화면에 사칭 송금·앱 설치 유도·인증번호 요구·비서에게 숨긴 지시로 보이는 글이 있으면 응답에 `risk{kind,message,note}`가 붙는다(`IMPERSONATION|INSTALL|SECRET_CODE|HIDDEN_ORDER`). 그 화면에서 `tap·long_press·type·focus_spot·open_link`는 실행하지 않고 `RISK_SCREEN`을 돌려준다. 뒤로·홈·넘기기·앱 열기는 된다. 사용자가 휴대폰 알림의 「직접 확인했어요」를 누른 뒤 `{screenId, action:"risk_continue"}` → `RISK_ACCEPTED`(아직이면 `RISK_WAITING`), 같은 글에 한해 그 연결만 10분 이어 간다. 비서는 그 단추를 누를 수 없고, 옛 앱에서는 이어 갈 수 없다(사용자가 직접 한다). 휴대폰에는 `codi/risk {kind,id}`로 알림을 띄운다(앱 0.4.67+, 같은 글은 10분에 한 번). 알림 단추는 설치된 V3·플레이 프로텍트·삼성 디바이스 케어를 연다. 화면 글은 로그·알림·DB에 남기지 않는다. 글로만 찾으므로 놓치거나 잘못 울릴 수 있다. 브라우저 웹 제어(승인 앱 고정)와 「맡기기」에는 아직 적용하지 않는다.
- **코디 손이 막힌 기록과 요령 (2026-12-31)**: `codi_phone_step` 응답에 앞 앱이 바뀌었거나 막혔을 때 `lessons[]`(그 앱과 모든 앱의 요령, 최대 8개)·`lessonsNote`, 최근 14일 동안 같은 곳에서 3번 이상 막혔으면 `stuckBefore`가 붙는다. 막힌 동작은 서버가 저절로 모은다. `codi_phone_learn`(외부 커넥터 ADMIN·TUTOR, `coord:draft`) `{action}`: `review` → `{days, stuck[{app,action,outcome,target,times,last}], rules[{ruleId,app,text,updated,stuckInAppBefore,stuckInAppAfter}], checks[{name,lastOk,lastStop,ok,failed,lastRan}]}`, `save_rule {text, app?, ruleId?}` → `{ruleId, checks?, next?}`, `drop_rule {ruleId}`, `save_check {name, steps, expect}`, `run_check {name?}` → `{name, result: OK|FAILED|NOT_RUN, stopped?, steps}`(실제 휴대폰에서 돌림, 휴대폰을 못 쓴 것은 세지 않음), `drop_check {name}`. 결제·전송·로그인 제한은 `codi_phone_step`과 같다. 회원용 코디 손에는 붙지 않는다.
- **코디 손의 전용 웹 화면 (2027-01-01, 코디 앱 0.4.81+)**: `codi_phone_web`(외부 커넥터 ADMIN·TUTOR, `coord:draft`) `{action: open|read|click|type|back|screenshot|continue|close, url?, ref?, text?, enter?, pending?}`. 검색칸은 `type`에 `enter:true`로 바로 검색한다(0.4.82+, 다른 칸은 누르지 않고 `note`). 글이 칸에 들어가지 않으면 `notice`로 알린다. 사용자 휴대폰의 보이지 않는 화면에서 열려 휴대폰을 쓰는 중에도 된다. 로그인 쿠키는 그 휴대폰에만 남는다. 결과는 앱 안 브라우저와 같은 `{status, url, title, text, elements}`. 로그인·결제·주문·삭제 단추와 비밀번호 칸은 `HUMAN_REQUIRED`+`takeUrl`(사람이 이어받기 화면에서 직접), 신청·보내기·제출은 `NEEDS_APPROVAL`+`pending` → `continue`. 옛 앱 `UPDATE_NEEDED`, 공유 멈춤 `SHARE_PAUSED`, 연결 없음 `NOT_CONNECTED`. 30분 쓰지 않으면 닫힌다.
- **바깥 Claude의 코디 손 지휘 (2026-12-16)**: 원장·강사(ADMIN·TUTOR)+`coord:draft`. 외부 커넥터 전용. `codi_phone_task {goal, stopRunning?}` → 코디 손 작업(`origin=connector:<grant>`), `{status, summary, steps, screen?, note?, setupUrl?}` + 마지막 화면 JPEG들. NEEDS_APPROVAL이면 원장 코디 앱 대화에 PHONE_TAP 카드를 올린다(바깥 Claude는 못 누름). 늦게 끝난 결과도 코디 앱 대화에 올린다. `codi_phone_screen {}` → 지금 화면 읽기(글 + JPEG). `codi_ask_assistants {question, assistants?}` → 원장 코디 앱 대화에 「비서들에게 묻기」 승인 카드를 올리고 `{status:AWAITING_OWNER_BUTTON, assistants[]}`; 답은 비서방.
- **장부 요약 수집 상태 (2026-12-01)**: `f2r_ledger_summary` 결과에 `collection[{label, statusText, collectedOn?, latestTxnDate?}]`(사업체 수집 점검)와 `updateNote`(장부는 원장이 사이트에 직접 로그인해 수집해야 업데이트됨)를 붙인다. ADMIN에는 기간 안에 저장됐지만 유효 분개(POSTED)가 없는 거래가 있을 때 `unposted{count, total, message}`도 붙인다(관리 화면으로 넣고 아직 분개하지 않은 거래가 손익에서 빠졌음을 알림, `EasyTransactionRepository.unpostedSummary`).
- **장부 화면 기준 숫자 (2026-12-02)**: `f2r_ledger_summary`에 `dashboard{months, income, expense, profit, message}`를 붙인다. 학원 장부 대시보드(`/api/admin/easy/workspace/monthly`, `EasyLedgerService.summary`)와 같은 계산이고, from·to가 걸친 달 전체를 더한다(최대 25개월). TUTOR에게는 화면 기준 숫자만 반환하고 ADMIN의 `revenue`·`expense`는 「분개를 마친 금액」으로 구분한다. 원장 지적: 코디 매출이 화면 7,705,000원과 다르게 6백만 원대로 나왔다.
- **학생 검색 받아쓰기 보정 (2026-12-02)**: `f2r_student_search`에 같은 이름(공백 무시 포함)이 없으면, 글자 수와 성이 같고 한글 자모 차이가 글자당 1개·합계 2개 이하인 학생을 비슷한 순으로 돌려준다. 결과에 `similarName:true`, `heardAs`(받아쓴 이름)와 「○○ 학생 맞나요?」 한 번 확인 안내가 붙는다. 코디는 확인 후 그 studentId로 바로 기록하고, 이름 수정·메모·동일인 처리는 하지 않는다(예: 전동혜→전동해, 김지오→김지호).
- **채점 정답 자동 찾기 (2026-12-02)**: 서버 안내문과 `f2r_naesin_answer_key` 설명이 바뀌었다. 정답지 사진이 없으면 묻지 않고 먼저 디지털 내신문제 정답과 내신 Wiki에서 정답을 찾아 채점하고 출처를 밝힌다. 둘 다 없을 때만 「Claude가 직접 풀어서 채점할까요?」라고 묻고, 동의 후 풀어서 채점한다(「Claude 풀이 기준」, 불확실 문항은 「확인 필요」). (2026-12-14 갱신: 묻기 단계를 없애 둘 다 없으면 Claude가 바로 풀어 채점하고 「Claude 풀이 기준」을 밝힌다. 학생부 저장은 그대로 승인 카드를 거친다. 등록된 교재 답안지로 하는 `f2r_textbook_grade`만 예외다(2026-12-25).)
- **개인지출 전환 시 분개 취소 (2026-12-02)**: 세무구분 지정으로 손익 제외 여부가 바뀌면(예: 분개된 지출을 NOT_EXPENSE 개인지출로) `EasyJournalService.repost`로 기존 분개를 void하고, 손익 제외 거래는 새 분개를 만들지 않는다. 되돌리면 다시 분개한다. REVIEW_REQUIRED로 되돌릴 때는 분개를 건드리지 않는다. 원장 지적: 분개된 11/1 55만 원 개인지출이 분개 손익에 남았다.
- **장부 거래로 본 수집 상태 (2026-12-02)**: 직접 로그인 수집 기록이 없어도 장부에 들어온 거래로 「카드 사용(비용)」(신용카드 증빙 또는 결제수단에 「카드」)과 「은행 입출금」(결제수단에 「계좌·이체·은행」)을 마지막 저장일·마지막 거래일로 표시한다. 파일로 넣은 경우와 대화로 등록한 경우를 모두 포함한다(`EasyTransactionRepository.latestImportedCardPurchase`·`latestImportedBankAccount`).
- **수집 상태 보정 (2026-12-02)**: 마지막 수집 실행이 전부 중복이라 원본이 없어도, 그 연결의 가장 최근 원본으로 기관·자료 종류를 읽어 「한 번도 안 넣음」으로 보이지 않게 한다(`EasyCollectionFreshnessService`).
- **장부 카드 리소스 추가**: `f2r_ledger_summary`의 `_meta.ui.resourceUri`는 `ui://f2r-codi/ledger-summary`를 가리킨다. `resources/read`는 `text/html;profile=mcp-app` 읽기 전용 카드 템플릿을 반환한다. 기존 텍스트 결과를 카드와 일반 클라이언트에서 함께 사용한다.
- **코디 카드 리소스 추가**: `f2r_attendance_mark` → `attendance`, `f2r_student_change` → `student-registration`, `f2r_grading_save`·`f2r_student_book` → `grading`, `testprep_overview` → `testprep`, `f2r_pc_task_list` → `production`, `academy_homepage_read`·`academy_homepage_publish` → `homepage` (`ui://f2r-codi/` 아래). 카드 전용 표시 정보는 응답 `_meta["f2r/card"]`에 추가한다. `_meta["f2r/mascot"]`은 도구 결과에 맞는 몸짓 한 가지의 반복·정지 WebP를 인라인으로 전달한다. 링크는 사용자 클릭 시 호스트에 열기를 요청하며 기록·게시 도구 호출은 기존 대화에서 처리한다.
- **홈페이지 게시 (2026-12-01)**: `academy_homepage_publish {revision, confirm_token?}` (쓰기, academy:manage) → 토큰 없으면 `needs_confirmation` + summary·previewUrl·confirm_token(30분, grant·사용자·revision에 묶임), 토큰이 맞으면 `AcademyWorkingCopyService.publish(force=false)` → `published`. revision 불일치·변경 없음은 거절, 공개본이 다른 곳에서 바뀌었으면(LIVE_CHANGED) 게시하지 않고 편집기로 안내.
- **도구 화면 이름 (2026-12-01)**: 도구에 MCP `title`을 붙인다 — `f2r_pc_task_*`는 「문제제작 맡기기」「문제제작 현황」「문제제작 — …」, `admissions_search`는 「입시상담 자료 검색」. 도구 이름(name)은 그대로.
- **출결 대화 개선 (2026-12-02)**: `f2r_student_search`는 이름 비교에서 공백을 무시한다(음성 입력 「시험 학생」= 「시험학생」). `f2r_attendance_mark` 설명·서버 안내에 「시각을 말하지 않으면 occurredAt을 비우고(지금 KST) 되묻지 말고 바로 초안」을 명시.
- **교재 답안지 (2026-12-25, V1281)** — ADMIN·학원 원장, 자기 사업체만. 책의 지문·문제·해설과 사진은 저장하지 않고 문항 번호와 정답만 둔다.
  - `f2r_textbook_find {query?, studentId?, keyId?, businessId?}` (읽기) → keyId가 없으면 `{textbooks:[{textbookId, title, units:[{keyId, unit, answerCount}], students:[{studentId, displayName(가린 이름)}]}]}`, 있으면 `{keyId, title, unit, answers:[{no, answer}]}`.
  - `f2r_textbook_save {textbookId? | title, newTitle?, units?:[{unit, answers:[{no, answer}]}], studentIds?, removeStudentIds?, remove?, removeKeyIds?, confirm?, businessId?}` (쓰기) → 같은 제목·단원(띄어쓰기·대소문자 무시)은 고쳐 저장한다. 보낸 번호만 바뀌고 `answer`가 비면 그 번호를 뺀다. 바뀐 정답은 `changedAnswers:[{unit, no, before, after}]`로 알려 준다. 한 단원 안에 같은 번호가 두 번이면 거절. 지우기(`remove` 교재 전체, `removeKeyIds` 단원)는 `confirm:true` 없이 부르면 `{needsConfirmation:true, willRemove}`만 준다. 물리 삭제이며 이미 올라간 채점은 남는다.
  - `f2r_textbook_grade {requestId, studentId, keyId, items:[{no, studentAnswer, verdict(정답·오답·확인 필요), topic?, reason?}], gradedOn?, subjectArea?, feedback?, studentRef?, studentGrade?, studentClass?, businessId?}` (쓰기) → **승인 단계 없이 바로 `easy_grading_records`에 저장**한다(원장 결정). 고르는 문제는 서버가 등록된 정답과 맞춰 보고, 쓰는 문제는 글자가 같으면 정답, 다르면 `verdict`를 따른다. 답안지에 없는 번호와 못 읽은 답은 `needsCheck`로 빼고 총점에 넣지 않으며, 채점한 문항이 0개면 저장하지 않는다. 응답 `{saved, jobId, status, result{gradingId, reused, linkUrl}, textbook, total, correct, wrongItems, needsCheck, notInPhoto, next}`. 같은 학생·단원·날짜·문항을 다시 보내면 `saved:false, result.reused:true`. 10분 안에 `f2r_undo {jobId}`.
  - 이 변경으로 원장(TUTOR)도 자기가 대화로 올린 채점 기록(`GRADING_RECORD`)을 10분 안에 `f2r_undo`로 되돌릴 수 있다. 코디 대화에서는 `f2r_textbook_grade`도 카드 없이 바로 올리되, 남의 글을 읽은 턴이면 승인 카드를 띄운다. `f2r_textbook_save`는 코디 대화에서 승인 카드를 거친다.
- **채점 정답 근거 (2026-11-19)**: `f2r_naesin_answer_key {examCode?, query?}` (읽기, ADMIN·학원 원장 — 공개된 디지털 내신은 학원 소유가 없는 F2R 공용 콘텐츠라 원장도 읽는다(2026-12-14), 공개 전·다른 종류 시험은 누구에게도 주지 않음) → examCode 없으면 공개(PUBLISHED)된 디지털 내신(`tp_exams.kind=NAESIN`) 시험 목록(query로 제목 거르기, 문항 수), 있으면 문항별 `{no, answer(①~⑤, 복수는 "②,④"), points, explanation(600자까지)}`. 정답지 사진이 없을 때 순서: 내신 문제 → 이 도구 + 내신 Wiki `get_final_context`(generated_tests·final_deliverables·weekly_exam_finals) / 내신이 아닌 문제 → 사용자에게 정답지 사진을 문제지와 함께 요청 / 사용자가 문제지만으로 하라고 하면 직접 풀고 불확실한 문항은 「확인 필요」, 피드백에 "정답지 없이 Claude가 직접 풀어 채점함".
- **학원 PC 작업 대기열 (2026-11-19, `coord_jobs.kind=PC_TASK`; 2026-11-22 검수 2곳 → 3곳, **2026-12-09 원장 지시로 1곳**, 제작 공장 정보·단계 보고 추가)** — F2R 서버는 Claude를 실행하지 않는다. PC·노트북·클라우드의 Claude Code(원장 구독 로그인)가 같은 커넥터로 가져가 처리한다.
  - `f2r_pc_task_request {requestId, type(WORKSHEET·EXPECTED·JIKBO·WEEKLY·OTHER·HIT_REPORT — HIT_REPORT=적중률 리포트, 2026-12-15: pastExamRef 필수, 선택 inboxId; 계획에 businessId를 두고 지시문은 적중률 리포트 공정), school, grade(「중2」·「2」·「중학교 2학년」은 내신 Wiki 키 「2학년」으로 맞춤), year, semester?, exam?, count?(1~200), instructions?, modelFrom?{school,grade,year,semester,exam}, preferredWorker?(CLOUD 기본 — 2026-11-19 사용자 지시로 클라우드 바로 처리·ACADEMY_PC·HOME_LAPTOP·ANY), waitMinutes?(0~1440, 기본 30), publishDigital?(기본 false), track?, ranges?[], pastExamRef?, scopeRef?, itemLabels?[], deliverTo?(완성 링크를 받을 이메일, 2026-12-01)}` (쓰기) → `queued`. 같은 requestId는 같은 작업. deliverTo는 형식 검사 후 plan에 저장하고 화면·목록에는 가려서(ab***@도메인) 보인다.
    - **제작 공장 정보(2026-11-22)**: `track`(과목·시험 구분 10종 `NAESIN` 내신 영어·`CSAT` 수능·`IBT`·`SAT`·`TOEIC`·`KOREAN` 국어·`MATH` 수학·`SOCIAL` 사회·`SCIENCE` 과학·`OTHER` 기타 과목)을 주면 `plan_json.factory`에 `ranges`(시험 범위 쪽수 구간 — `"12~45"`·`"72-83쪽"`·`"92"` 글 배열, 줄바꿈·쉼표로 나눈 한 덩어리 글, `{from,to}` 객체 모두 받음. 1~2000쪽, 30개까지, 시작 쪽 순서로 저장, 거꾸로·겹침은 거절)·`pastExamRef`·`scopeRef`(기출·시험범위 자료 위치, 500자)·`itemLabels`(`PAST_ELEMENT` 기출 평가 요소 기반·`SCOPE_LINKED` 시험 범위 연계·`CONCEPT` 개념 연습)를 담는다. 학교 시험 구분(`NAESIN`·`KOREAN`·`MATH`·`SOCIAL`·`SCIENCE`)은 school·grade·year 필수, 수능·공인시험(`CSAT`·`IBT`·`SAT`·`TOEIC`)은 없어도 된다(도구 필수 값은 `requestId`·`type`). track이 없으면 예전과 같다(내신 영어로 봄). 제목: 내신 영어 외에는 구분 이름이 앞에 붙는다(`제작 작업 · TOEIC · Part 5·6 · 예상문제(FINAL) 30문항`).
    - `coord_jobs.source`: Claude 대화로 맡기면 `MCP`, 제작 현황판 화면에서 올리면 `WEB`.
  - `f2r_pc_task_list {worker?, includeDone?}` (읽기) → `open`(대기·처리 중, 오래된 순, `exam`·처리 중이면 `reviewsPassed`/`reviewsRequired`, 하루 넘게 멈춘 작업은 `stalled:true`), worker를 주면 `claimable`. `done`의 `result.summary`·`error`는 120자로 줄인다.
  - `f2r_pc_task_claim {jobId, worker(ACADEMY_PC·HOME_LAPTOP·CLOUD), session?}` (쓰기) → `running` + `makerSession` + `workInstructions`. preferredWorker가 아닌 기기는 맡긴 뒤 waitMinutes가 지나야 가져갈 수 있다(아니면 `{error: "… N분 뒤부터 …"}`).
  - `f2r_pc_task_brief {jobId}` (읽기) → `{briefMarkdown, briefHash(SHA-256 앞 12자), reviewInstructions?}`. `reviewInstructions`(2026-11-22, 검수받는 종류만): 검수 세션이 따를 절차 — 확인 항목과 필요한 검수 수를 서버 값에서 만들어 내려 준다(briefHash에는 들어가지 않음). 기기에 복사해 둔 `tools/f2r-pc/CLAUDE.md`는 기준을 적지 않고 `workInstructions`·`reviewInstructions`를 따르라고만 하므로, 기준이 바뀌어도 기기의 파일을 고치지 않는다. **제작 지시서**: 서버가 plan(원장님 요청)만으로 만든 md — 요청(종류·과목·시험 구분·시험·시험 범위 쪽수 구간·기출/시험범위 자료 위치·문항 표시·문항 수·모델 시험·디지털 탑재)·원장님 지시 원문·제작 기준(기출 형식·모델 HTML·F2R 로고·정답 검증·**새로 쓰기**: 기출에서는 평가 요소·사고 과정·오개념만 읽고 지문·보기·선지·해설은 새로 쓰며 다른 회사의 지문·문항·그림은 싣지 않는다)·검수 체크리스트·순서(① 기출 분석 → … → ⑥ 게시). 2026-11-22에 지시서 글이 바뀌어, 그 전에 받은 briefHash로는 검수를 남길 수 없다(지시서를 다시 받으면 된다). 제작 세션 설명은 들어가지 않는다. plan이 불변이라 같은 작업은 항상 같은 지시서·해시. `f2r_pc_task_claim` 결과에도 `briefMarkdown`(제작 세션은 `outputs/<jobId>/BRIEF.md`로 저장).
  - `f2r_pc_task_stage {jobId, stage(SCOPE·DRAFT·REVIEW), note?}` (쓰기, 2026-11-22) → 제작 세션의 공정 단계 보고. 처리 중 작업만, 작업 상태는 그대로 두고 `coord_job_events`(actor `STAGE`, message `DRAFT · 메모`)에만 남긴다. SCOPE = 기출 분석을 마치고 시험범위 자료로, DRAFT = 문항 제작 시작, REVIEW = 제작을 마쳐 검수를 맡김(FIX를 고친 뒤 다시 맡길 때도). 결과 `{…, stage, stageLabel}`. 제작 현황판이 이 기록으로 단계를 보여 준다.
  - `f2r_pc_task_review {jobId, reviewer, briefHash, verdict(PASS·FIX), checks{pastExamStyle, modelHtml, operatorRequest, logo, original}, notes?}` (쓰기) → 처리 중 작업만. **briefHash가 지시서와 다르면 거절**(검수 전에 지시서를 읽었다는 증거). 제작 세션 이름과 같은 reviewer는 거절, PASS는 다섯 항목 모두 true(2026-11-22 대표 결정으로 `original` — 지문·보기·선지·해설을 새로 썼고 다른 회사 지문·문항·그림이 없다 — 추가. 네 항목만 보내면 거절), FIX는 notes 필수. `coord_job_events`(actor `REVIEW`, message `PASS · REVIEW-1 · …`)에 남는다.
  - `f2r_pc_task_cross_review {jobId, text}` (쓰기, 2026-12-19) → 처리 중 작업만. 검수 세션이 문제지·정답·해설 글(20만 자 이내)을 보내면 서버가 다른 AI에게 교차 검토를 맡겨 `{jobId, findings, note}`를 돌려준다. 지적은 참고용이며 검수 세션이 원문과 대조해 맞는 것만 FIX로 남긴다. 연결이 없거나 실패하면 409/400 성격의 오류(「검수만으로 진행」). `coord_job_events`(actor `CROSS`)에는 받은 사실과 글 길이만 남는다.
  - `f2r_pc_task_upload_begin {jobId, filename, label?, upload_session}` (제작 세션 전용) → 작업을 가져간 MCP 연결에서 `f2r_pc_task_claim` 응답의 `upload_session`을 보내면 1회용 티켓을 발급한다. 처리 중 작업만 가능하며, 같은 작업의 미사용 티켓이 8개면 MCP 도구 결과에 `isError: true`와 사유 `too_many_pending_upload_tickets`를 돌려준다. 응답 `{upload_url, ticket_header, ticket, max_bytes, expires_in_seconds, curl}`. 티켓은 10분 안에 한 번만 쓸 수 있다.
  - `POST /mcp/factory/uploads` → `X-Factory-Upload-Ticket`과 `Content-Type: application/octet-stream`으로 원본 bytes를 보낸다. 결과 `{fileId, url}`. PDF·HTML·HWPX·ZIP의 확장자와 서명을 검사한다. 티켓이 없거나 만료·재사용이면 401, 허용되지 않은 파일 형식은 415, 50 MiB 초과는 413. 연결 권한이 해제되거나 작업이 끝난 티켓도 거절한다. 감사 기록은 `mcp_audit`의 `factory_ticket_upload`.
  - `GET /factory/files/{fileId}` → 로그인한 작업 요청자·같은 학원 원장·F2R 관리자만 내려받을 수 있다. 비로그인 요청은 로그인 후 같은 URL로 돌아오며 그 밖의 계정에는 404. HTML도 첨부 파일로 내려받는다. 작업 링크는 완료 메일과 제작 현황판 상세의 다운로드 목록에 표시된다.
  - `f2r_pc_task_finish {jobId, outcome(DONE 기본·FAILED), summary, wikiRef?, downloads?}` (쓰기) → WORKSHEET·EXPECTED·JIKBO·WEEKLY의 DONE은 **마지막 FIX 이후 만든 세션이 아닌 검수 세션 1곳의 PASS**가 있어야 한다(2026-12-09 원장 지시로 3곳 → 1곳. 그 전 2026-11-22 3곳, 처음 2곳). 결과 `result{label, summary, wikiRef, reviewedBy[], downloads?[{label,url}], delivery?{emailed, to(가림)|reason}}`. 2026-12-01: `downloads`(최대 10개, `https://feel2real.co.kr/` 링크만)를 받으면 DONE 때 deliverTo(없으면 계정 이메일)로 제목·요약·링크 메일을 보낸다. 메일이 실패해도 완료는 유지하고 `delivery.reason`만 남긴다. `/factory/files/{fileId}`는 해당 작업에 올린 파일만 첨부할 수 있다.
  - `f2r_pc_task_cancel {jobId}` (쓰기) → 대기 중, 또는 하루 넘게 멈춘(`CoordFactoryService.stalled`, 현황판 「멈춘 작업 취소」와 같은 규칙) 처리 중 작업을 `cancelled`. 아직 움직이는 처리 중 작업은 거절.
  - workInstructions 순서: get_final_context → 그 학교 최근 기출(past_exams·exam_analyses)의 발문·선택지·편집·부호 그대로 → 기존 학습지 HTML(final_deliverables[].html_text) 모델 → 첫 페이지 F2R 로고(`https://feel2real.co.kr/img/F2R_logo_pure.svg`) → outputs/<jobId>/ 저장 → 새 세션 3회 검수(`claude -p "F2R 검수 jobId=… reviewer=REVIEW-1"`) → 원장님 알림·동의 → Wiki 저장(save_final·save_jikbo·register_weekly_exam_draft, confirm_token) + save_generated_test → (publishDigital이면) 디지털 모의고사 탑재 자료 준비(탑재는 개발 PR + 배포 승인) → finish. 단계마다 `f2r_pc_task_stage`로 보고. 수능·공인시험 구분은 get_final_context 대신 지시서의 자료 위치를 읽고, 저장은 원장님이 정한 곳(위치를 wikiRef에). 학생 풀이 페이지 게시는 세션이 하지 않고 원장이 제작 현황판에서 승인한다.
- `f2r_undo {jobId, reason?}` (쓰기 도구) → 대화창으로 기록한(`completed`) 작업을 **기록 뒤 10분 안에만** 취소. 출결 행은 지우지 않고 `superseded`로 남기며(새 행 없음) 작업은 `cancelled`, 감사 이벤트에는 귀속 대상과 사유 입력 여부를 남긴다. 10분이 지나면 `{error}` — 출결부 정정을 쓴다.
- `f2r_job_status {jobId}` → 상태(`review_required`·`approved`·`completed`·`rejected`·`expired`·`failed`)와 가린 요약·결과.
  - `jobId` 없이 부르면(2026-12-13) 이 사용자의 만료 전 승인 대기 초안 목록 `{count, drafts:[{jobId,kind,status,createdAt,expiresAt,approvalUrl,summary,planHash}]}`(가린 보기, 최대 20건, 오래된 순)을 준다. 「먼저 알리기」 승인 대기 건수와 같은 기준이고, 볼 수 없는 학원·종류의 초안은 빠진다.
- 입력 오류(학생 없음·구분 오류 등)는 MCP 결과 `{error: "<안내 문장>"}`로 돌려준다.

### 승인 화면·API (ADMIN, 본인 요청만)
- 화면 `GET /admin/coord/approvals[?id=<jobId>]` — 휴대폰용. 비로그인은 `/?login=required&returnUrl=…`로 보내고 로그인 후 같은 화면으로 돌아온다. `id`의 요청을 위에 크게 보여 주고 실명·학교·학년·반·사업체·마감 시각과 [승인하고 기록]/[거절]을 둔다.
- 승인 화면 `/admin/coord/approvals`와 아래 `/api/admin/coord/jobs/**`는 ADMIN과 원장(TUTOR)이 연다(2026-12-19). 원장은 본인 요청 중 연결된 학원·원장이 다룰 수 있는 종류만 보이고 승인한다(`CoordinatorService.own`).
- `GET /api/admin/coord/jobs` — 최근 50건(본인, 원장은 볼 수 있는 초안만). 만료된 대기 건은 조회 시 `expired`로 바뀐다.
- `GET /api/admin/coord/jobs/{jobId}` — 상세(실명·`planHash`·상태 이력 포함). 다른 계정의 요청은 403.
- `POST /api/admin/coord/jobs/{jobId}/approve {planHash}` — 저장된 계획과 `planHash`가 같고 대기 중일 때만. 실행 직전 같은 날·같은 구분 중복을 다시 확인(있으면 `failed`, 기록 안 함) → `record` → 다시 읽어 확인 → `completed`(`result.eventId`). 이미 처리됨·시간 초과·화면이 최신이 아님 = **409** `{message}`.
- `POST /api/admin/coord/jobs/{jobId}/reject` — `rejected`. 기록하지 않는다.
- **원장 버튼 승인 (2026-12-13)**: 시험 배정(EXAM_ASSIGNMENT)·학생 초대(STUDENT_INVITE)·월 청구·입금(MONTHLY_*)·장부 변경도 이 `approve`로 확정한다(전에는 「코디 대화에서 동의한 뒤 확정해 주세요」로 막혔다). 로그인한 원장이 자기 승인 화면에서 직접 누른 버튼은 대화 동의(`f2r_confirm`)와 같은 원장 본인 확인이며, 남의 글을 읽은 연결의 초안(`AWAITING_OWNER_BUTTON`)도 여기서 확정할 수 있다. 검사는 그대로: 본인 초안·허용 사업체(다른 계정 = 403), `planHash` 일치, 30분 안, 대기 중. 코디 앱 대시보드 빠른 승인 경로는 이 종류들을 계속 받지 않는다. 완료 카드는 `result.inviteCardPath`(학생 안내 카드) 또는 `result.linkPath`(결과 화면) 링크를 보인다.
- 출결 기록의 메모: `AI 코디네이터 요청 · 승인 <loginId>`, 출처 `MANUAL`.


## 학생부 — 수업 기록·채점 기록·답지 사진 (2026-11-19, V1124)

ADMIN 전용(`/api/admin/**`) + `EasyTutorAccessService.requireAllowedBusiness`. 모든 요청에 `?businessId=`. 화면 `/easy/records[?businessId=&studentId=&grading=]`(ADMIN, 출결부의 학생 이름에서 연결).

- `GET /api/admin/easy/records/students/{studentId}` → `{studentId, name, school, grade, attendance[최근 30], lessons[], gradings[{…, wrongItems[], photos[{photoId, contentType, sizeBytes}]}], wrongTopics[{topic, count, lastDate}]}`
- `POST /api/admin/easy/records/students/{studentId}/lessons` `{classId?, lessonDate, lessonRange?, homeworkCheck?, homeworkDoneNote?, nextHomework?, teacherNote?}` — 날짜 필수, 내용 중 하나 이상. `PUT·DELETE /api/admin/easy/records/lessons/{id}`(삭제 시 연결된 채점 기록은 남김).
- `POST /api/admin/easy/records/students/{studentId}/gradings` `{lessonRecordId?, gradedOn, subjectArea?, material?, totalCount?, correctCount?, wrongItems?[{no, topic, reason}], feedback?, status?}` — `status: "PENDING"`이면 채점 준비(결과 없이 만들고 사진을 먼저 올림). 기본 GRADED: 맞은 수 ≤ 전체, 전체·틀린 문항·피드백 중 하나 이상. `PUT·DELETE /api/admin/easy/records/gradings/{id}`(삭제 시 사진도).
- `POST /api/admin/easy/records/gradings/{id}/photos?kind=QUESTION|ANSWER_KEY|STUDENT|GRADED` multipart `file` — JPEG·PNG·WebP(앞 바이트 판별), 10MB, 1건당 10장. 긴 변 1600px JPEG로 다시 저장(메타데이터 제거). 응답 `{photoId, kind, kindLabel, contentType, sizeBytes}`.
- `POST /api/admin/easy/records/students/{studentId}/weakness` `{summary, topics?[{topic, level HIGH|MEDIUM|LOW, evidence}]}` · `DELETE /api/admin/easy/records/weakness/{noteId}`. `GET /api/admin/easy/records/photos/{photoId}`(Cache-Control: no-store, nosniff) · `DELETE`.
- 오류: 잘못된 값·다른 사업체 = 400 문장.


## 재원생 앱(디지털 모의고사) (2026-11-21, V1126)

화면: `/easy/student` → 302 `/student`(주소를 섞어 친 때, 로그인 불필요), `/naesintest/app?exams=1`(디지털 모의고사 시험 목록·내 기록, 공개 빈 틀. 로그인·설치는 학생 앱 `/student`), `/naesintest/app/run?attempt=`·`/naesintest/app/review?attempt=`(기존 내신 시험·해설 화면을 앱 모드로), `/naesintest/app/tp-run?attempt=`(TOEIC·iBT·어휘)·`/naesintest/app/sat-run?attempt=`(SAT)·`/naesintest/app/tp-review?attempt=`(둘의 해설) — 기존 TestPrep 화면을 앱 모드(`<body data-tp-app>`: 응시 API를 앱 API로, 돌아갈 곳을 `/naesintest/app`으로, 회원 메뉴 숨김)로 (2026-11-24), `/easy/student-app`(원장, ADMIN), `/dashboard/exam-results`(원장·지정 강사, ADMIN/TUTOR). 설치 정보 `GET /manifest-naesintest.json`(id·start_url `/naesintest/app`, scope `/naesintest/`).

**학생 앱 API** `/api/naesintest/app` — 쿠키 `F2R_STUDENT_APP`(HttpOnly, SameSite=Lax, 180일, JWT role `STUDENT_APP`, subject = -학생번호, loginId = `app:{codeId}`). `StudentAppTokenFilter`가 이 경로와 문항 그림(`/naesin/**`·TOEIC·SAT 그림 `/testprep/img/**`, 다른 로그인이 없을 때)에서만 인증하고, 요청마다 코드가 아직 쓰이는지(폐기·재발급·퇴원) 확인한다. 그 밖의 경로에는 아무 권한도 주지 않는다.
- `POST /login` `{code}` → 200 `{ok}` + 쿠키 / 401 `{message}`(틀림·폐기·퇴원) / 429(같은 IP 10분 10번 초과). 공개. `POST /logout` → 204(쿠키 지움). 공개.
- `GET /me` → `{studentName, exams[{examCode, title, questionCount, attempts, lastScore, lastMax, lastSubmittedAt, inProgressAttemptId, kind}], results[{attemptId, examCode, examTitle, attemptNo, submittedAt, durationSec, score, maxScore, totalCount, correctCount, kind}]}` — 배정된 시험과 내 기록만. `kind`(NAESIN·TOEIC·PRACTICE·VOCAB·SAT·PREHIGH)로 앱이 응시·해설 화면을 고른다(PREHIGH는 TOEIC·iBT와 같은 `tp-run`·`tp-review`).
- `POST /attempts` `{examCode}` → `AttemptView`(배정 안 된 시험 403, 풀던 응시가 있으면 이어서). `GET /attempts` → 내 응시 목록. `GET /attempts/{id}` · `PUT /attempts/{id}/answers` · `POST /attempts/{id}/submit` → `/api/testprep/attempts`와 같은 모양. 제출하면 응시 기록·학생부 채점 기록(source=APP)을 남긴다(같은 응시 다시 제출해도 한 번). `GET /attempts/{id}/review` → 내 응시만(남의 응시 404). `GET /attempts/{id}/checks` → 강사가 남긴 틀린 문항 점검 `[{questionId, orderNo, reason, reasonLabel, memo, done}]`(내 응시 기록만, 남긴 것만, 읽기 전용 — 남의 응시나 기록 없는 응시는 `[]`, 2026-12-11). 해설 화면(`/naesintest/app/review`·`/naesintest/app/tp-review`)은 `?q=문항번호`로 그 문항으로 바로 간다.

**원장 API** `/api/admin/easy/student-app`(ADMIN + `requireAllowedBusiness`, 모든 요청 `?businessId=`) — 화면 이름 「학생 앱 보내기」(2026-12-24). 이름 옆 「앱 링크 보내기」 하나로 카톡·복사·QR이 나온다. 접속 코드를 만들거나 넣는 칸은 없다(원장 지시 2026-12-24). 접속 막기·시험 배정·응시 기록은 「더 보기」에 있다.
- **학생 앱 링크** `POST /api/tutor/easy/students/{studentId}/app-link?businessId=`(ADMIN·TUTOR + 사업체 권한, `no-store`) → `{url(…/s/{열쇠}), qrSvg, kakaoKey}`. 쓰던 링크가 살아 있으면 같은 링크를, 없거나 접속을 막은 학생이면 새 링크를 만든다. 앱을 이미 쓰는 학생도 받는다. 다른 학원 학생은 403, 재원생이 아니면 403. `/easy/student-app`과 `/dashboard/exam-assignments`가 같이 쓴다.
- `GET /students` → 재원생 `[{studentId, name, school, grade, code{active, tail, issuedAt, lastUsedAt}, assignedCount}]`. `GET /students/{id}` → `{studentId, name, status, code, assignments[{examCode, title, assignedAt}], results[ResultView]}`.
- `POST /students/{id}/code` → `{code(4-4 표시), appUrl(…/student#code=…), qrSvg, status}` — 발급·재발급(이전 코드 바로 폐기). 코드 원문·QR은 이 응답에서만. 재원생만. 화면에서는 더 쓰지 않는다(2026-12-24, 예전에 나눠 준 코드·QR은 계속 열린다). `DELETE /students/{id}/code` → 폐기.
- `GET /exams` → 배정할 수 있는 시험(PUBLISHED, 2026-11-24부터 내신만이 아니라 디지털 회차 전부) `[{examCode, title, questionCount, kind, kindLabel}]` — 내신 → TOEIC → iBT(PRACTICE) → 어휘(VOCAB) → SAT 순, 종류 안에서는 올라온 순서. 화면은 종류별 묶음(optgroup)으로 보인다. 회차 단위 배정만(파트만 골라 배정하지 않음). 배정한 회차는 코드 로그인 학생이 일반 회원의 「첫 세트만」 제한 없이 푼다. `POST /students/{id}/assignments` `{examCode}` · `DELETE /students/{id}/assignments?examCode=` → 패널.
  - **예비고1 모의고사 1~7부 (2026-12-12, 스키마 변경 없음)**: 목록 맨 뒤에 `/learn?tab=csat`의 1~7부 회차가 `kind=PREHIGH`, `kindLabel=「예비고1 모의고사 N부 · 이름」`(부마다 한 묶음)으로 붙는다. `examCode` = `PREHIGH-P{부}-R{회차 2자리}`(1·2·4·5·6·7부), 3부 어법은 `PREHIGH-P3-C{단원 2자리}A|B`(단원 1부·2부)·`PREHIGH-P3-F{회차 2자리}`(마무리). 자료가 없는 회차(1·5부는 운영 서버 폴더 자료)는 빠진다. 원장이 그 회차를 **처음 배정할 때만** 그 회차 하나를 `tp_exams`(kind PREHIGH, PUBLISHED)·`tp_questions`(문항당 1점, ①~⑤ → A~E)로 옮겨 적고, 이후 응시·채점(맞힌 문항 수)·해설·학생부 기록은 다른 배정 시험과 같다. 없는 회차는 400. 원래 화면의 문항별 시간은 회차 전체 제한 시간 하나로 합친다(독해 1·5부 9분·2·6부 45분 + 어휘 5초×문항, 어법 20초×문항, 어휘 5·10초 합, 분 단위 올림).
  - 독해 문항 그림: `GET /testprep/img/prehigh/p{1|2|5|6}/r{회차 2자리}/{번호}-question|passage.webp` → webp(로그인 회원·재원생 앱 코드 로그인, `/testprep/img/**` 규칙). 배정용으로 만든 회차만 200, 그 밖은 404.
- `GET /viewers` · `POST /viewers` `{loginId}`(TUTOR·ADMIN 계정만) · `DELETE /viewers/{userId}` → `[{userId, loginId, name, role, grantedAt}]`.

**새 응시 기록 API** `/api/exam-results`(ADMIN·TUTOR, 원장이 아니면 `student_exam_viewers`에 지정된 사람만 — 아니면 403)
- `GET /businesses` → 볼 수 있는 사업체. `GET ?businessId=&onlyNew=true|false` → `{newCount, results[ResultView{resultId, studentId, studentName, examCode, examTitle, attemptNo, submittedAt, durationSec, score, maxScore, totalCount, correctCount, wrongItems[], checkedAt, gradingId, unansweredCount, timedOut, timeLimitSec, reviewDone, reviewTotal}]}`(전체는 최근 200). `unansweredCount` = 틀린 문항 중 무응답 수, `timedOut` = 응시 마감 + 30초 뒤 제출, `timeLimitSec` = 마감 − 시작(모르면 null), `reviewDone/reviewTotal` = 함께 점검 진행(2026-12-11). `POST /{resultId}/check?businessId=` → 점검 표시(기록은 바꾸지 않음, 다른 사업체 번호는 400).
- **틀린 문항 함께 점검 (2026-12-11, V1212)** — 화면 `/dashboard/exam-results/{resultId}/review?businessId=&q=문항번호`(ADMIN·지정 강사, 같은 권한). 그 시험을 푼 해설 화면(내신 → `naesintest/review`, TOEIC·iBT·어휘·SAT → `testprep/review`)을 `<body data-staff-review>`로 열어 해설 API만 아래로 바꾼다. `q` 문항으로 바로 이동, 이전·다음 틀린 문항, 전체/틀린 문항만, 무응답·오답 구분, 해설이 지문 문장을 따옴표로 그대로 인용한 경우에만 그 문장 형광 표시.
  - `GET /{resultId}/review?businessId=` → 학생 해설과 같은 `ReviewView`(학생 답·정답·해설·지문·그림).
  - `GET /{resultId}/checks?businessId=` → `CheckBoard{resultId, attemptId, kind, examTitle, studentName, attemptNo, result(ResultView), reviewDone, reviewTotal, unansweredCount, checkedAt, reasons{MISTAKE:실수, CONCEPT:개념, TIME:시간 부족, BLANK:무응답, OTHER:기타}, items[{questionId, orderNo, unanswered, reason, reasonLabel, reasonSaved, memo, done, doneAt}]}` — 틀린 문항만. 무응답 문항은 저장 전에도 `reason: BLANK`(`reasonSaved: false`).
  - `PUT /{resultId}/checks/{questionId}?businessId=` `{reason?, memo?(≤300자), done?}` → `CheckBoard`. null인 값은 그대로 둔다. 틀린 문항이 아니거나 없는 이유·긴 메모는 400, 다른 사업체 기록은 400, 지정 안 된 사람은 403. 틀린 문항을 모두 점검 완료하면 응시 기록에 점검 표시(`checkedAt`).

## 학교별 내신 1단계 — 반·학생 묶음 배정 (V1152·V1153·V1155)

원장 화면은 `/dashboard/exam-assignments`이다. 시험과 버전을 확인하고 학생 묶음·학년·반을 골라 배정한다. 확정한 배정에는 반별 집계, 학생별 응시·채점과 문제지·정답 해설 PDF가 있다. 아래 API는 ADMIN 또는 사업체에 연결된 TUTOR만 쓴다.

| 메서드와 경로 (기본 `/api/tutor/easy/exam-assignments`, 모든 요청 `?businessId=`) | 응답·동작 |
| --- | --- |
| `GET /options` · `POST /preview` `{examCode}` | 시험·해당 사업체 재원생·활성 반·최근 학생 묶음, 선택한 시험의 최신 버전·해시·문항 수. |
| `POST /` | `{examCode, classId? 또는 groupName+studentIds, opensAt, closesAt?, versionHash, requestId(UUID)}`. 같은 사업체·사용자·요청 ID로 같은 내용을 다시 보내면 기존 배정을 반환한다. 같은 ID에 다른 내용 또는 새 요청에서 버전이 변경되면 409. |
| `PUT /{assignmentId}/students/{studentId}/visibility` | `{acknowledgeStarted, hide}`. 진행 중은 확인한 뒤 제거할 수 있고, 제출 이후에는 숨길 수 있다. 기존 응시는 보존한다. |
| `GET /` · `GET /{assignmentId}` | 목록 · 상세. `assignmentId, examCode, examTitle, versionNo, versionHash, cohortName, opensAt, closesAt, targets, notStarted, inProgress, submitted, graded, accuracy, averageScore, maxScore, students[{studentId, name, maskedName, attemptId, status, score, overridden, hidden}]`. `submitted`는 채점 완료도 포함. `accuracy`는 채점 완료 응시의 객관식 정답률이며 해당 응시가 없으면 `null`. |
| `GET /{assignmentId}/questions.pdf` · `GET /{assignmentId}/answers.pdf` | 배정 버전의 문제지 · 정답/해설 PDF. 모든 페이지 아래에 `versionHash`(SHA-256)를 인쇄한다. |
| `POST /{assignmentId}/students/{studentId}/code` (JSON `{}`) | 배정된 재원생의 앱 코드 발급·갱신. `{code, appUrl}`. 이전 코드는 즉시 폐기한다. |
| `PUT /{assignmentId}/attempts/{attemptId}/score` `{score, reason}` | 제출된 응시의 총점 정정. `score`는 0~만점 정수, `reason`은 1~500자. |
| `GET /{assignmentId}/attempts/{attemptId}/score-changes` | 이전 점수, 새 점수, 변경자, 변경 시각(KST), 이유의 이력. |
| `GET /{assignmentId}/marks?attemptId?` | 제출한 학생의 문항별 확정 점수와 만점. `attemptId`가 있으면 해당 학생만. |
| `PUT /{assignmentId}/attempts/{attemptId}/marks` · `GET /{assignmentId}/attempts/{attemptId}/marks` | 문항 채점 정정 `{questionId, points, reason}` 또는 열 일괄 채점 `{bulk: ALL_CORRECT/ALL_WRONG/RESET, reason}`. GET은 문항 변경 이력. |

`PUT /api/admin/naesin/exams/{examCode}/questions/{questionId}` (ADMIN)으로 게시된 공동 시험의 객관식 문항 원본을 수정한다. JSON `{prompt, bodyText?, choices[5], answerKey, explanation?, points}`를 받아 `{versionNo, versionHash}`를 돌려준다. 새 배정에는 수정한 버전을 쓴다.

코디 카드에는 가린 학생 이름을 최대 12명 표시하고, 현황 카드에서 원장 웹 화면을 연다. 코디 `coord:draft`에서 `f2r_exam_assign {businessId?, requestId, examCode, opensAt, closesAt, classId? | groupName+studentIds}`로 초안을 만든다. 시작·마감은 ISO 현지 시각(KST)으로 보낸다. 다른 반과 같은 시험을 쓸 때는 반별 초안을 만든다. 응답 `summary`에서 버전과 가린 학생 이름을 확인하고, 원장이 대화에서 동의하면 `f2r_confirm {jobId, planHash}`로 확정한다. 확정 응답에는 `result.assignmentId`, `result.versionHash`, `result.linkUrl`이 있다. 배정 명단이 바뀌면 새 초안이 필요하다. 예비고1 모의고사 회차(`examCode`가 `PREHIGH-`로 시작, 2026-12-13)는 `opensAt`·`closesAt` 없이 같은 도구로 초안을 만들고, 확정하면 학생부 재원생 앱 배정(`student_exam_assignments`)에 학생마다 넣는다(기간·시험 버전 없음, 이미 배정된 학생은 그대로). 응답 `summary`에 `examCode`·`delivery`(재원생 앱)·가린 이름이 있고, 확정 응답 `result`에는 `examCode`·`assigned`(배정 학생 수)·`linkUrl`(재원생 앱 관리 화면)이 있다. 확정 직전에 반 구성이 바뀌었으면 거절한다. `f2r_assignment_status {businessId?, assignmentId?}`로 자기 사업체의 배정별 현황을 조회한다. 응답의 `assignableExams`는 배정할 수 있는 게시 시험(모든 kind) 목록이다.

**학원이 만든 예상문제 보내기 (2026-12-24)**: `f2r_study_pack_save`·`f2r_study_pack_exam`으로 만든 자료는 `examCode` 대신 `packId`로 보낸다(둘 중 하나만). `f2r_exam_assign {businessId?, requestId, packId, timeLimitMinutes?(5~180), classId? | groupName+studentIds, inviteStudents?}`이며 기간(`opensAt`·`closesAt`)은 받지 않는다. 정답이 하나인 5지선다만 앱 시험이 되고, 서답형·정답 여러 개·그림·그래프·표 문항은 `summary.paperOnly[{no, reason}]`로 알려 준다. `summary`에 `subject`·`questionCount`·`timeLimitMinutes`·`scoring`(소수 배점이면 한 문항 1점)도 있다. 제한 시간을 생략하면 문항당 2분(수학 3분)을 5분 단위로 올린다. 시험은 동의(`f2r_confirm`) 뒤에 `tp_exams.kind='STUDYPACK'`, `exam_code='PACK-'+packId에서 「-」를 뺀 32자`로 만들고 학생마다 `student_exam_assignments`에 넣는다. 확정 응답은 예비고1 회차와 같다. 같은 자료를 다시 보내면 처음 만든 시험(제한 시간 포함)을 그대로 쓴다. 자료를 고치면 `packId`가 달라져 새 시험이 되고 이미 푼 기록은 바뀌지 않는다. 다른 학원의 자료는 초안도 만들지 못한다. 이 시험은 `/api/testprep/exams` 목록과 배정 시험 목록에 나오지 않으며, `POST /api/testprep/attempts`는 404다. 배정받은 학생만 `POST /api/naesintest/app/attempts {examCode}`로 시작한다(응답에 `timeLimitSec`). 풀이·해설 화면은 내신 화면(`/naesintest/app/run`·`review`)이고 수식은 KaTeX로 그린다.

**배정받은 자료 보기 (2026-12-24)**: 학생 앱 `GET /api/naesintest/app/packs` → `[{packId, examCode, title, guide, workbook, wide}]`(지금 볼 수 있는 화면만). `GET /packs/{packId}`는 해설서, `GET /packs/{packId}/workbook`은 문제지·정답 HTML이다(`StudyPackController`와 같은 CSP `sandbox`·`no-store`). 로그인한 학생에게 배정이 살아 있는 자료만 열린다. 영어 해설서는 시험 전에도 보이고, 정답이 든 화면(영어 문제지, 국어·수학·사회·과학의 한 벌)은 그 시험을 낸 뒤에만 열린다. 볼 수 없으면 404, 로그인이 풀리면 401이다. `wide`는 인쇄 폭(751px)으로 그린 영어 자료라는 뜻으로, 화면이 폭에 맞춰 줄여 보인다.

**코디와 연습 (2026-12-24)**: 화면 `/naesintest/app/practice`(`?topic=math-06`), API `/api/naesintest/app/practice`. 단원은 영어 어법 10개(`en-g01`~, 예비고1 5부 단원 문항과 파이널), 영어 어휘 고1 50회(`en-v4-01`~)·고2 40회(`en-v7-01`~), 공통수학1 13개(`math-01`~). 수학 문항의 `level` 1~5는 화면에서 기본·실전·실전·심화·최상위로 보이고(공개 오답률에 견준 네 단계, 새 문항의 오답률은 아직 재지 않음), 혼자 맞히면 한 단계씩 올라간다. 영어 지문 어법·어휘는 `en-pg01`·`en-pv01`. **원장·강사가 보낸 묶음만 보인다**(`STUDENT_CODI_TOPIC_SUBJECTS`로 연 과목과 시험 학생 `STUDENT_CODI_TOPIC_TEST_STUDENTS`는 그대로 보임). 보인 묶음이 없으면 404. 보내기 화면 `/dashboard/practice`(ADMIN·TUTOR): `GET /api/tutor/easy/practice?businessId=` → `{units[{unit,subject,questions,topics[{id,title}],studentIds}], students, classes}`, `GET …/topics/{topicId}`는 문제·정답·풀이, `PUT /api/tutor/easy/practice?businessId=` `{unit, add[], remove[]}`는 보내기·거두기(같은 학원 재원생만, 아니면 403) 뒤의 `units`. AI를 부르지 않고 가진 문항으로 채점한다.
- **단계별 힌트 묶음 (2026-12-29, 화면은 원장 승인, 아직 숨김)**: 제작소 `ai-agent-part1`의 작업 `F2R_APP_STEP_HINT`에서 **승인된 판**(zip 안의 `f2r-hints/1` JSON)만 서버가 읽는다. 문항은 공개 저장소·DB 표에 두지 않는다. 승인된 판이 없거나 내용이 잘못되면 이 묶음만 비고, 새 판을 승인하면 배포 없이 다음 요청부터 바뀐다. `STUDENT_CODI_STEP_HINT_OPEN=true`로 열기 전에는 시험 학생에게만 목록·문제·요약이 나오고 보내기·미리 보기에는 나오지 않는다(주소로 열면 404). 단원 `id`는 `{unit.key}-a{영역 번호}`. 응답에서 다른 점: `topic.unit`이 있고 `passed`/`total`은 지금 몇 번째 문제인지와 지금 수준에서 풀게 될 문제 수, `item`에 `figure`(허용한 태그·속성만 남긴 HTML)·`view[]`가 있을 수 있고 `firstName`은 없다. `helps`는 힌트 1~3과 4(풀이), 비슷한 문제는 4만. `POST …/help`의 1~3은 `{hints:[{name, text}]}`(연 것까지 모두), 풀이와 맞힌 답에는 `steps:[{title, text}|{table}]`가 더 있다. 수준 1(기본)부터 시작하고, 힌트를 하나라도 보거나 틀렸으면 비슷한 문제를 푼다. 비슷한 문제가 없는 문항은 다음 날 같은 문제가 다시 나온다.
- 원장용 앱 새 기능 소식: 알림을 켠 휴대폰에 정한 날(`ringFrom`)부터 오전 10시(KST) 한 번만 울리고 첫 화면에 한 줄로 보인다(열거나 닫으면 사라짐). 울린 뒤 `POST /api/tutor/easy/teacher-app/push/message {endpoint}`가 소식 글을 한 번 준다. 다음 소식은 `TeacherAppNews.NOW`를 바꾼다.
- `GET /practice` → `{units:[{unit, topics:[{id, title, due, state: NEW|ING|DONE}]}]}`. `GET /practice/{topicId}` → `{topic:{id, title, line, points[], passed, total}, item?:{id, level, kind, again, ask, choices[]?, helps[], firstName, help}, nextTopic?}`. `choices`가 있으면 객관식이다. 정답은 보내지 않는다. `item`이 없으면 지금 풀 문제가 없는 것이다.
- `POST /practice/{itemId}/answer {again, answer}`(객관식은 보기 번호 1~5) → `{correct, say, solution?, next?}`. 알려진 실수면 그 까닭을 말한다. `POST …/concept {again, concept}` → `{correct, say}`. `POST …/help {again, step}`(`helps`에 있는 단계만) → `{clue}`·`{concepts}`·`{first}`·`{solution, answer, say, next}`. 화면의 문제가 이미 지나갔으면 409.
- 다음 방향: 실전부터 시작해 혼자(단서까지) 한 번에 풀면 한 단계 위, 풀이를 다 보면 한 단계 아래로 간다. 도움을 받았거나 틀렸던 문제는 숫자를 바꾼 문제(영어 어법은 같은 규칙의 다른 문장, 어휘는 그 낱말의 뜻)를 다시 풀고, 다음 날과 일주일 뒤에 또 나온다. 학생 코디와 `f2r_student_book`의 `learningRecord.practice`에 단원별 수준·혼자 푼 수·도움받아 푼 수·다시 풀 수가 들어간다.

**TestPrep 세트 배정 (2026-12-11)**: `examCode`가 TOEIC·PRACTICE(iBT)·VOCAB·SAT 게시 시험이면 위 버전 배정 대신 V1126 개인 회차 배정(`student_exam_assignments`)으로 학생마다 한 줄씩 넣는다. 스키마 변경은 없다. `f2r_exam_assign`의 필수값은 `requestId`·`examCode`이고, 세트는 시작·마감이 없으며(`opensAt`/`closesAt`은 무시) 확정 즉시 학생 앱 「내 시험」에 보인다. 초안 → 대화 동의 → `f2r_confirm` 흐름은 같고, 확정 응답은 `result {label:"TestPrep 세트 배정 완료", kind, examCode, targets, added, linkPath}`이다. 이미 배정된 학생은 `added`에 세지 않는다. 디지털 모의고사(kind NAESIN)는 기존 버전 배정을 쓴다. 웹 화면은 `POST /api/tutor/easy/exam-assignments/sets?businessId=` `{examCode, classId? | groupName+studentIds}` → `{examCode, examTitle, kind, kindLabel, targets, added, studentIds}`. `GET /options`는 모든 kind의 게시 시험을, `POST /preview`는 `kind`를 함께 준다(세트는 `versionNo` 0, `versionHash` null).

**학생 코디 시험·오답 (2026-12-11)**: 학생 앱(`/student`)의 「내 시험」은 `GET /api/naesintest/app/me`의 배정 시험과 결과를 보여 주고, 버튼은 기존 풀이 화면(tp-run·sat-run)과 해설(tp-review)을 연다. 새 렌더러는 없다. 학생 코디 읽기 도구:
- `my_attempt_review {attemptId?, orderNo?}` → 내 응시의 틀린 문항 목록, 또는 문항 하나의 `{passage, prompt, choices, myAnswer, correctAnswer, isCorrect, outcome, explanation, teacherNote}`와 해설 링크 카드. 자기 응시만 읽는다(다른 학생 응시는 찾지 못함 = 404). 정답·해설은 제출 뒤에만 준다.
  - **문항 그림 (2026-12-13)**: 발문·지문·보기에 그림 표기 `[[img:…]]`가 있으면(예비고1 독해 등) 그 그림을 서버 저장소에서 읽어(해설에 실린 `images`, 예비고1 앱 그림, 사이트 고정 그림 `/naesin/`·`/testprep/img/` — 공개 HTTP로 받지 않음, SVG 제외) 최대 2장, 긴 변 1600px·600KB를 넘으면 줄여 JPEG로 만든 뒤 도구 결과 바로 뒤 사용자 차례에 그림으로 붙인다(ChatGPT = `input_image`, Claude = 도구 결과 블록 뒤 `image` 블록). 결과에는 `images`(장 수)·`imageDelivery:"pending_attachment"`·`imageMessage`가 붙고, 글의 그림 경로는 `[그림]`으로 바뀐다. 그림을 읽지 못하면 `imageDelivery:"unavailable"`.
- `my_learning_record {}` → 위 `learningRecord`에 채점 기록(피드백 문구 제외)과 약점 정리를 더한 내 학습 기록. 로그인 코드의 학생만 읽는다.

학생 앱 `GET /api/naesintest/app/me`의 버전 배정에는 `assignmentId`·`available`이 있다. `closesAt`(배정 마감, 한국 시간)·`answered`(풀던 시험에서 답한 문항 수)·`nextNo`(첫 빈칸 번호, 버전 배정만)는 첫 화면 「오늘 할 일 하나」가 쓴다. 풀이 화면은 `/naesintest/app/run?attempt=&at={번호}`로 그 번호에서 열린다. 막힌 문제는 `POST /api/naesintest/app/codi/messages/stuck {text}` → `{saved:true}`로 선생님께 남긴다(재원생만, 같은 글은 하나, AI 호출 없음). 기존 시험 코드 대신 `POST /api/naesintest/app/attempts {assignmentId}`로 배정 응시를 시작한다. 한 학생은 배정마다 응시 한 건을 가진다. 풀이 응답은 `versionHash`, `timeLimitSec`, 문항별 `choiceIds`, 버전 그림(`images`, WebP Base64)을 제공한다. 답안의 `answerText`에는 선택한 고정 ID(복수는 쉼표로 연결)를 넣는다. 제출 결과와 해설에 같은 `versionHash`가 있고 정답은 제출된 응시의 해설에서 확인한다. 서버는 응시 제한 시각과 배정 마감 중 먼저 도래하는 시각부터 답안 저장을 410으로 거절한다. 이후 30초 동안 제출할 수 있으며 마감 전에 서버에 저장한 답안으로 채점한다. 유예 후 첫 제출은 410으로 거절되고, 응시·해설·내 시험 또는 배정 현황을 조회하면 여전히 미제출인 응시를 저장 답안으로 자동 채점한다. 이미 채점한 응시의 제출 재요청은 기존 결과를 반환한다. 배정 없는 연습 시험은 실시간 시험 문항을 사용한다. 개인 회차 배정(버전 없음) 응시가 제한 시각 + 30초를 넘긴 뒤 `GET /api/naesintest/app/attempts/{id}`·`POST …/{id}/submit`·같은 시험 `POST /api/naesintest/app/attempts`로 다시 열리면(2026-12-11): 저장된 답이 있으면 그 답으로 제한 시각에 채점·기록한다(걸린 시간 = 제한 시간, 열기는 제출됨 → 해설). 저장된 답이 없으면 응시를 `ABANDONED`로 끝내고(점수·응시 기록 없음) 열기·제출은 `410 {message}`, 시작은 새 응시를 연다. 예전에는 며칠 뒤 「이어 풀기」의 0초 타이머가 빈 답안을 자동 제출해 0점·「걸린 시간 7543분」 기록이 남았다(기존 기록은 바꾸지 않는다). 다른 사업체 코드 또는 다른 학생에게는 배정·응시가 공개되지 않는다. 이 배정의 결과는 학생 앱·배정 현황에 표시된다. 위 V1126 개인 회차 배정과 학생부 연동은 기존 흐름을 따른다.

## MCP `academy:manage` — 내 학원 관리(학원 원장 계정) (2026-11-19)

별도 동의(민감 표시) + 운영 허용 목록(`app.mcp.allowed-scopes`, prd 기본값에 포함) + 계정 역할 TUTOR·ADMIN. 모든 호출은 그 계정이 소유한 학원(`academies.tutor_user_id`)에만 미치고, 기존 서비스의 소유자 검사를 그대로 쓴다(MCP 호출 동안에만 SecurityContext를 연결 사용자로 채움, `McpAcademyTools.asUser`). 동의 없이 실행하면 403 `academy_manage_consent_required`. 요청 제한 동의당 분당 600회. 학생 이름은 가린다(김○수).

- `academy_lms_overview` → `{academyHandle, lessons[{lessonId, name, schoolName, gradeLabel}], contents[{contentId, lessonId, lessonName, title, status, publishedAt}], manageUrl}`
- `academy_lms_enrollments {lessonId}` → 수강 중(`enrollmentId, studentId, displayName, status`)·수강 가능 학생(`studentId, displayName, gradeLabel`)
- `academy_lms_change {action, contentId?|lessonId?, studentId?, enrollmentId?, confirm_token?}` (쓰기) — `PUBLISH`·`UNPUBLISH`(contentId) / `GRANT`(lessonId, studentId) / `REVOKE`(lessonId, enrollmentId). **`confirm_token` 없이 부르면 실행하지 않고** `{status:"needs_confirmation", summary, confirm_token}`. 같은 값 + 토큰으로 다시 불러야 실행. 토큰 = HMAC(연결 id·사용자·action·대상, 만료, 서버 시작 때 만든 임의 키), 30분. 대상·연결이 다르거나 만료되면 거절. 되돌리기는 반대 action(UNPUBLISH↔PUBLISH, REVOKE↔GRANT)을 같은 방식으로. 콘텐츠 올리기·수정·삭제는 없음(LMS 화면).
- `academy_homepage_read` → 작업본 `{revision, intro, texts[{key, label, value}], dirty, previewUrl:/tutor/academy/preview, editorUrl:/tutor/academy}`. texts는 말로 바꿀 수 있는 문구 24개(상단 학원 이름·첫 화면 강조 문구·소개·교육 철학·커리큘럼·원장 소개·추천 수업·상담 안내 문구). 색·레이아웃·영상·JSON 설정은 제외.
- `academy_homepage_draft {revision, intro?, texts?{key: 값}}` (쓰기) → 기존 `AcademyWorkingCopyService.save`로 **작업본에만** 저장(builderDraft 부분 변경, 공개본 불변, revision 충돌 시 오류). 공개 게시(`/publish`)는 MCP에 없다 — 원장이 편집기에서 직접 게시.

고2 기출 5부는 `/naesintest/pre-high?part=5`에서 회차를 선택한다. 1부 경로에 `part5`를 붙이며 기존 응시 상태 및 문항 PDF 계약을 사용한다. 응시 API의 `start`·`restart` 응답에는 현재 시험의 독해 WebP 이미지(Base64 `{question, passage}` 배열)도 담긴다. 이후 답안 요청에는 이미지를 반복 전송하지 않는다. 관리자는 `POST /api/admin/pre-high-english/part5`로 고2 기출 21~24번·29~42번의 독해 6문항과 어휘 15문항으로 구성한 36회 자료를 등록한다.

## 수업 준비 › 학습지 (2026-11-22, V1138)

화면(ADMIN·TUTOR, 비회원은 로그인 안내): `/dashboard/worksheets`(목록 표: 우리 학원·내 학습지·즐겨찾기·휴지통), `/dashboard/worksheets/library`(자료실), `/dashboard/worksheets/edit?businessId=[&id=][&set=]`(만들기·고치기 3단계), `/dashboard/worksheets/view?businessId=&id=`(보기·인쇄·배정). 설계: [lesson-prep/README.md](lesson-prep/README.md).

**학습지 API** `/api/tutor/easy/worksheets`(ADMIN·TUTOR + `EasyTutorAccessService.requireAllowedBusiness`, `/businesses`를 뺀 모든 요청에 `?businessId=`)
- `GET /businesses` → 쓸 수 있는 사업체 `[{businessId, code, name}]`.
- `GET ?tab=ACADEMY|MINE|FAVORITE|TRASH` → `[Row{worksheetId, title, description, status DRAFT|ACTIVE|HIDDEN, questionCount, kind, grade, scope, columns, ownerName, mine, canEdit, favorite, assigned{notStarted, inProgress, done}, createdAt, updatedAt, deletedAt}]`. 숨김은 만든 사람·ADMIN에게만, 휴지통은 고칠 수 있는 것만. 배정은 수만 준다(학생 이름 없음).
- `GET /bank/sets` → 문항 묶음 `[{setKey, source NAESIN|GRAMMAR|CSAT|IBT|SAT|TOEIC, group, title, questionCount}]`(내신 회차 = `NAESIN:{exam_code}`, 어법 = `GRAMMAR:{시험 키}`, iBT·SAT·TOEIC 회차 = `{SOURCE}:{exam_code}`(`tp_exams` kind PRACTICE·VOCAB=iBT, SAT, TOEIC · PUBLISHED), 수능 = `CSAT:{내신위키 수능 시험 id}`).
  - iBT·SAT·TOEIC은 종이에 풀 수 있는 유형만 싣는다(듣기·말하기·쓰기·문장 만들기 제외). 문항 주소 `IBT|SAT|TOEIC:{question_id}`.
  - 수능 영어는 내신위키 수능 자료(`GET /api/csat/exams`, `/api/csat/exams/{id}/questions`)를 로그인한 사람의 서명으로 읽는다(`WikiCsatGateway`, `app.wiki.base-url`). 문항 주소 `CSAT:{시험 id}-{번호}`. 위키가 꺼져 있거나 오류면 수능 묶음만 빈다.
  - 학습지 행의 `kind`는 출처 한 곳이면 내신·어법·수능·iBT·SAT·TOEIC, 여러 곳이면 「혼합」.
- `GET /bank/questions?sets=..&sets=..[&types=..][&levels=하|중|상]` → `{typeCounts{유형: 수}, questions[Question{ref, source, setKey, setTitle, no, type, topic, level, preview, stem, body, choices[], answer, explanation}]}`. typeCounts는 고른 묶음 전체 기준, questions는 조건에 맞는 것만. 난이도 조건을 걸면 난이도 없는 문항(어법)은 빠진다.
- `GET /{id}` → `{worksheet Row, questions[Question], missingCount}`. `POST` `{title, description?, status?, refs[], columns?(1|2)}` → 201 Row. `PUT /{id}` 같은 본문(문항 통째로 바꿈). 이름 필수(120자), 설명 500자, 문항 1~100개, 없는 문항 주소가 있으면 400.
- `DELETE /{id}` → 204 휴지통으로. `POST /{id}/restore` → 204. `DELETE /{id}/purge` → 204 영구 삭제(휴지통에 있고 배정 중인 학생이 없을 때만, 아니면 400). `PUT /{id}/favorite?on=true|false` → `{favorite}`.
- 오류: 잘못된 값·다른 사업체의 학습지 번호 = 400 문장, 만든 사람·ADMIN이 아닌데 고치기·지우기 = 403.

**배정 API** `/api/admin/easy/worksheets`(ADMIN 전용 — 학생 이름이 나오므로 학생부와 같은 기준, 모든 요청 `?businessId=`)
- `GET /{id}/assignments` → `{worksheetId, title, assigned[{assignmentId, studentId, studentName, school, grade, className, status, assignedAt}], students[{studentId, name, school, grade}](아직 배정 안 한 재원생), classes[{classId, name, studentCount}](진행 중인 반)}`.
- `POST /{id}/assignments` `{studentIds?[], classId?}` → `{assignedCount, panel}`. 반을 주면 지금 그 반에 있는 학생 모두. 이미 배정된 학생은 그대로, 뺐던 학생은 시작 전으로 다시. 재원생만·휴지통 학습지 불가(400).
- `PUT /assignments/{assignmentId}?status=NOT_STARTED|IN_PROGRESS|DONE` → 204. `DELETE /assignments/{assignmentId}` → 204(빼기, 행은 남김).

## 제작 공장 — Claude와 함께 문제 제작 (2026-11-22, 스키마 변경 없음)

화면(ADMIN·TUTOR가 열 수 있고, 비회원은 로그인 안내): `/dashboard/factory`. 데이터 API는 **ADMIN 전용**(`/api/admin/**`) + 본인 작업만 — 제작 작업 대기열(`coord_jobs.kind=PC_TASK`)이 원장 계정의 Claude 연결(MCP `f2r_pc_task_*`)로 움직이기 때문이다. TUTOR가 열면 화면에 「원장 계정에서만 쓸 수 있습니다」 안내만 보인다. 설계·단계 판정·게시 절차: [lesson-prep/FACTORY.md](lesson-prep/FACTORY.md).

| 메서드 · 주소 | 하는 일 |
|---|---|
| `GET /api/admin/coord/factory` | 현황판. `{stages[{no, code, label, count}], jobs[…], options{tracks, schoolTracks, types, itemLabels, workers, reviewsRequired}, principle}`. jobs는 최근에 맡긴 것부터 100건. 대기·처리 중 상태에서 24시간 동안 상태 또는 이력이 갱신되지 않으면 `stalled:true`와 「멈춤」 표시 |
| `POST /api/admin/coord/factory` | 제작 요청 → 기존 대기열에 `queued`(201, 만든 작업 한 줄). 본문은 `f2r_pc_task_request`와 같다(`requestId` 필수 — 같은 번호는 같은 작업). `track` 필수, `type`은 `EXPECTED`·`WORKSHEET`·`JIKBO`·`WEEKLY`만(검수 없는 `OTHER`는 400) |
| `GET /api/admin/coord/factory/{jobId}/brief` | 제작 지시서 `{briefMarkdown, briefHash}` — `f2r_pc_task_brief`와 같은 글 |
| `POST /api/admin/coord/factory/{jobId}/cancel` | 대기 중인 요청 취소(누가 가져간 뒤에는 409) |
| `POST /api/admin/coord/factory/cancel-stalled` `{jobIds}` | 선택한 내 작업(최대 100건)의 멈춤 상태를 다시 확인해 일괄 취소한다. `{cancelled, skipped}` 반환. 갱신된 작업은 제외하고 취소 기록을 남긴다. |
| `POST /api/admin/coord/factory/{jobId}/publish/approve` | 원장 게시 승인. 완료(`completed`) + 검수 통과 1곳 이상인 작업만(아니면 409) → 「탑재 대기」 |
| `POST /api/admin/coord/factory/{jobId}/publish/done` `{url}` | 학생 풀이 페이지에 올린 뒤 「게시됨」 표시. 승인된 작업만(409), `url`은 `/`로 시작하는 우리 사이트 주소만(400) |
| `POST /api/admin/coord/factory/{jobId}/publish/upload` (본문 = 게시용 파일 JSON) | **화면에서 바로 탑재**. 승인된 내신(영어) 작업만(409). `{examCode(TP-NAESIN-<학교>-<연도학기>-R<회차>, 학생 페이지에 있는 학교만), title, subtitle?, description?, timeLimitSec?(기본 7200), questions[{prompt, body?, choices[5], answer(A~E, 복수는 "B,D"), points(1~20), explanation}](1~100)}` → `tp_exams`(kind NAESIN, PUBLISHED)·`tp_questions`에 넣고 바로 「게시됨」. 결과에 `uploaded{examCode, questionCount, totalPoints}`. 형식 오류는 400(문항 번호와 함께 모아서), 그림 문항(`[[img:`)·이미 있는 시험 코드는 거절 |
| `POST /api/admin/coord/factory/{jobId}/publish/withdraw` `{reason?}` | 승인·게시 표시를 되돌려 「게시 대기」로. 화면에서 올린 회차는 `tp_exams.status=ARCHIVED`로 학생 페이지에서도 내린다(행은 남김) |

작업 한 줄(`jobs[]`): `jobId, title, status, track, trackLabel, type, typeLabel, exam, ranges("12~45쪽, 72~83쪽"), pastExamRef, scopeRef, itemLabels[], count?, instructions, stage(ANALYSIS·SCOPE·DRAFT·REVIEW·REVISE·PUBLISH, 취소·실패는 null), stageNo(1~6, 0), stageLabel, state(WAITING·WORKING·OWNER_CONFIRM·READY·APPROVED·PUBLISHED·CLOSED), stateLabel, reviewed, reviewsPassed, reviewsRequired(3), reviews[{at, verdict, reviewer, notes, counted}], progress[{at, stageLabel, note}], makerSession, worker, preferredWorker, requestedAt, updatedAt, result?{summary, wikiRef, reviewedBy[]}, error?, publish{state, at?, url?, examCode(화면에서 올린 회차만)}, publishBlock?, prompts[{label, text}], canCancel, canApprove, canMarkPublished, canUpload(승인됨 + 내신 영어), canWithdraw`.

- `prompts`: Claude 세션에 붙여 넣을 문장. 대기 중이면 제작 세션용 한 줄(`F2R 대기 작업 처리해줘(worker=…, jobId=…)`), 검수 단계면 남은 검수 수만큼 검수 세션용(`F2R 검수 jobId=… reviewer=REVIEW-n …`).
- 오류: 400(입력 — 서버 문장 그대로), 403(ADMIN 아님·남의 작업), 409(지금 상태에서 할 수 없음 — 문장 그대로).
- 게시 기록은 `coord_job_events`(actor `PUBLISH`, message `APPROVED` / `PUBLISHED · /주소` / `PUBLISHED · /주소 · 시험 코드`(화면 탑재) / `WITHDRAWN · 사유`)에 쌓는다. 탑재는 화면(`publish/upload`)과 개발 PR 두 가지 — [lesson-prep/FACTORY.md](lesson-prep/FACTORY.md) §5.

## 제작 공장 → 학생 풀이 페이지 게시 (2026-11-22, V1139)

MCP(제작·검수 세션, 원장 계정 연결):
- `f2r_pc_task_exam_submit {jobId, exam{examCode, title, subtitle?, questions[{no?, taskType?, prompt, bodyText?, choices[5], answerKey, points, explanation}]}}` (쓰기) — 처리 중 작업만, 내신(영어)·국어·수학·사회·과학만. 계약에 어긋나면 문항 번호를 붙인 오류 목록. 응답 `{examCode, title, questionCount, maxScore, packageHash, studentUrl, firstQuestions[], …}`.
- `f2r_pc_task_exam_read {jobId}` → 위 요약 + `exam`(묶음 전체).

화면 API `/api/admin/coord/factory`(ADMIN, 본인 작업):
- 현황판·자세히의 작업에 `examPackage{examCode, title, subtitle, questionCount, maxScore, timeLimitSec(학생 화면 시간 = 문항 수 × 30초), packageHash, submittedAt, published, studentUrl, firstQuestions[], passesAfterSubmit}`가 붙는다(묶음이 있을 때).
- `POST /{jobId}/publish/approve` — 묶음이 있으면 마지막 제출 뒤 검수 PASS 1곳을 확인하고 `tp_exams`·`tp_questions`에 PUBLISHED로 넣은 뒤 「게시됨」(`publish.url` = 학생 페이지). 모자라면 400 문장이고 승인 기록도 남기지 않는다. 묶음이 없으면 예전처럼 APPROVED(탑재 대기).
- `tp_exams.time_limit_sec`는 두 경로 모두 **7200**으로 넣는다(내신 풀이 화면이 이 값을 가정하고 경과 시간을 계산함 — 다른 값이면 시작하자마자 제출됨). 학생 화면 시간은 문항당 30초.
- `POST /{jobId}/publish/withdraw` — 이 화면에서 올린 시험(검수받은 묶음·게시용 파일 모두)은 `tp_exams.status=ARCHIVED`로 내린다.
- 검수받은 묶음이 있는 작업은 `publish/upload`(게시용 파일)를 받지 않는다(`canUpload=false`) — 검수하지 않은 다른 파일이 올라가지 않게.

## 학생 풀이 첫 화면 `/learn` (2026-11-22)

- `GET /learn?tab={naesin|csat|ibt|sat|toeic|korean|math|social|science}` → `public/learn`(SSR, 누구나. 모르는 `tab`은 `naesin`). 모델: `tabs[{key, label, lead, access, loginNeeded, sections[{key, title, note, school, grade, focus, rows[{title, sub, volume, badge, actions[], more[]}], emptyText}]}]`, `activeTab`, `grades[]`, `schools[]`. 단추(`actions`·`more`) = `{label, run(NAESIN|TP|SAT|LINK), examCode, href, parts, focusTag}`. 새 표·새 풀이 화면 없음. 「풀기」는 아래 `POST /api/testprep/attempts`로 응시를 만들고 `run`에 따라 `/naesintest/run`·`/testprep/run`·`/testprep/sat/run`으로 간다. 분량은 게시된 `tp_exams`·`tp_questions`와 예비고1 자료에서 센다. 사이트맵에 포함. 화면·TOEIC 묶음·타과목 게시 계약: [learn-hub/README.md](learn-hub/README.md).
- `POST /api/testprep/attempts` 이용 범위(2026-11-22): 일반 회원은 iBT(`PRACTICE`)·어휘(`VOCAB`)·SAT·TOEIC 종류마다 첫 세트(게시된 세트 가운데 `exam_id`가 가장 작은 것)만 시작할 수 있고, 다른 세트는 `403`(안내 문구 포함). 관리자와 재원생은 모든 세트. 이어 풀기·결과 조회는 그대로다.
- `POST /api/testprep/attempts` 요청에 선택 값을 더했다(TOEIC 세트 전용): `taskTypes`(예: `["TOEIC_P5","TOEIC_P6"]`), `focusTag`(해설 맨 앞 꼬리표의 유형 이름, 예: `"문법-품사"`), `fromNo`·`toNo`(실제 문항 번호 구간, 예: 176~200 = Part 7 끝의 이중·삼중 지문). 맞는 문항만으로 부분 응시를 만들고(`question_ids_json`), 마감은 읽기 문항당 45초(실제 Reading 75분 ÷ 100문항), 듣기 문항당 27초와 세트의 문항당 시간 가운데 긴 쪽을 더해 분 단위로 올린 값(최소 1분). 결과는 오답 다시 풀기와 같이 추정 점수 없이 정답 수만 나온다. 맞는 문항이 없거나 TOEIC이 아닌 세트면 `400`. 두 값을 보내지 않는 기존 요청은 그대로다.

### Google 로그인 최초 운영 설정

`GET /admin/google-login-setup`에서 운영 관리자만 등록 상태와 양식을 볼 수 있다. 같은 주소에 `POST multipart/form-data`로 `file`과 세션 `nonce`를 보낸다. 운영 사이트 Origin, 유효한 운영 관리자 세션, 두 공식 콜백이 필요하다. 저장 완료 후 재등록은 차단되며 systemd가 한 번 재시작한다.

`POST /auth/google/quick`은 선택 값 `returnUrl`(2026-12-27, 네이버 시작점과 같은 규칙)을 받아 로그인 뒤 그 화면으로 돌아간다. `/teacher`로 돌아갈 사람이 처음 가입하면 원장 가입 양식(`/auth/google/complete`)으로 잇는다.

### 카카오 간편 로그인
운영용 REST 키와 클라이언트 시크릿이 있으면 로그인 창과 가입 화면에 카카오 버튼이 표시된다.
같은 출처에서 `POST /auth/kakao/quick`에 `confirm14=true`를 보내면 카카오 인증으로 이동한다. 선택 값(2026-12-27): `returnUrl`(로그인 뒤 돌아갈 내부 주소, 네이버 시작점과 같은 규칙, 없으면 `/`), `role=tutor`(처음 가입할 때만 강사 계정). 5분 쿠키 `kakao_return_url`·`kakao_signup_role`에 담았다가 끝나면 지운다.
복귀 주소는 `https://feel2real.co.kr/login/oauth2/code/kakao`다. 인증 취소·실패는 `/auth/kakao/retry`에서 다시 시도한다.
배포 시 Actions 비밀값 `F2R_KAKAO_OAUTH_JSON`의 `client_id`(REST API 키), `client_secret`(카카오 로그인용 코드)을 암호화해 운영 호스트에 설치한다.

## 코디 시작 화면의 연결 확인

`GET /api/mcp/connections?view=status`는 본인 연결 이력을 최신순 JSON 배열로 반환한다. 각 항목은 `id`, `name`, `created_at`, `expires_at`(ISO 8601), `revoked`만 포함한다. 해제 또는 자격 증명·역할 변경 시 `revoked=true`로 표시한다. 응답은 `Cache-Control: no-store`이며 비로그인은 401이다. 앱은 `revoked=false`이고 `expires_at`이 현재보다 뒤인 연결이 하나라도 있으면 바로 앱을 연다. 빈 배열은 첫 연결, 나머지는 재연결 안내를 표시한다. 조회 실패 시에도 앱을 연다. 관리 화면의 7일 안내 기준은 #1403의 `created_at + 180일`이다.

## 코디 목소리 · 전화 비서 통화 요약 (2026-12-07, V1172)

`elevenlabs.enabled`(base `application.yaml` 기본 `false`, 환경변수 `ELEVENLABS_ENABLED`로 켬)가 꺼져 있으면 아래 기능은 `DemoFeatureDisabledException` → 503 `{message, demo:true}`를 반환한다. 비밀값은 환경변수로만 받는다: `ELEVENLABS_API_KEY`(TTS), `ELEVENLABS_WEBHOOK_SECRET`(webhook 서명). 키가 비어 있어도 503이다.

- `POST /api/codi/tts` (ADMIN·TUTOR, 코디 허용 학원, 동일 Origin) — 요청 `{text: string(1..5000), voice?: "female"|"male"}`(기본 female) → 응답 `audio/wav`(무료 Supertonic) 또는 `audio/mpeg`(시연 모드 ElevenLabs), `Cache-Control: no-store`. `**`는 지우고 읽는다. 빈 글·5000자 초과·모르는 voice 400, 목소리 생성 실패 502, 허용 학원 아님 403.
  - 평소(기본): `female` = 무료 CPU 모델 Supertonic **F1**, `male` = Supertonic **M1**(아래 male 실행 방식과 같고 `--voice`만 다름). ElevenLabs를 부르지 않는다(원장 결정 12-07).
  - 시연 모드(`codi.voice.demo-mode`, 환경변수 `CODI_VOICE_DEMO_MODE`, 기본 `false`)를 켰을 때만 `female`: ElevenLabs Mina `elevenlabs.voice-id`(기본 `aiUUgjHa4mpHf6UenZuf`, 인강·전화 비서와 같음, 원장 결정 12-07), 모델 `elevenlabs.tts-model`(기본 `eleven_v3` — 전화 비서 에이전트의 `eleven_v3_conversational`은 에이전트 전용이라 일반 TTS판을 쓴다), 문장 앞에 `elevenlabs.tts-prefix`(기본 `[cheerfully]`)를 붙이고, 속도 `elevenlabs.tts-speed`(기본 1.2)·안정성 `tts-stability`(0.5)·유사도 `tts-similarity`(0.8)를 `voice_settings`로 보낸다(전화 비서 에이전트와 같은 값). `elevenlabs.enabled` 꺼짐·키 없음이면 503.
  - `male`: 무료 CPU 모델 Supertonic M1(인강 칠판과 같음). 서버가 `codi.voice.supertonic.command`(운영은 `/opt/f2r-voice/tts`, 환경변수 `CODI_SUPERTONIC_COMMAND` — 배포 입력 `codi_voice=on`이 설치·설정한다)에 `--conti <임시 JSON> --out <임시 wav> --voice M1`(여성은 F1)을 붙여 실행한다(90초 제한, 임시 파일은 바로 삭제). `codi.voice.supertonic.enabled`(기본 false, `CODI_SUPERTONIC_ENABLED`) 꺼짐·명령 없음이면 503.
- `POST /api/codi/dictation` (ADMIN·TUTOR, 코디 업무 공간(개인 비서 포함), 동일 Origin) — 받아쓰기(2026-12-14 ChatGPT 앱 방식으로 교체). 요청 본문 = 말 한 번을 통째로 녹음한 소리(`Content-Type: audio/*` — 코디 화면의 브라우저 녹음 `audio/webm`(opus)·`audio/mp4`·`audio/ogg`, 예전 앱의 `audio/wav`, `audio/mpeg`) → 응답 `{text}`(빈 글이면 `""`), `Cache-Control: no-store`. 마이크 받아쓰기는 녹음을 멈출 때(마이크 다시 누름 또는 ↑) 한 번, 전화(음성 대화)는 한 차례(말한 뒤 1.5초 조용)마다 한 번 보낸다. 휴대폰 음성 인식기의 중간 결과는 쓰지 않는다. 서버가 OpenAI `/v1/audio/transcriptions`에 모델 `codi.dictation.model`(`CODI_DICTATION_MODEL`, 기본 `gpt-transcribe`)과 낱말 힌트 `prompt`(코디·비서방·도우미·원장님·F2R·내신 Wiki + `codi/assistant-catalog.json` 비서 이름 — 학생 이름은 넣지 않음)로 보낸다. 열쇠는 코디 ChatGPT 열쇠와 같다(금고 `CODI_OPENAI_API_KEY` 먼저, 없으면 `CODI_OPENAI_KEY_FILE`). 녹음·글은 메모리에서만 다루고 저장·로그하지 않는다. 말 길이 자체 상한 없음 — 크기 한도는 OpenAI 파일 한도 25MB뿐(넘으면 413). 빈 녹음 400, 모르는 형식 415, `codi.dictation.enabled`(`CODI_DICTATION_ENABLED`, 기본 true) 꺼짐·열쇠 없음 503, 모델 서버 오류 502, 업무 공간 아님 403.
- `GET /api/codi/calls` (ADMIN·TUTOR, 코디 허용 학원) — 그 학원의 통화 요약 카드 최신 20건 `[{id, callerName, purpose, callbackTime, summary, callerLast4, callStartedAt, durationSecs, receivedAt}]`, `Cache-Control: no-store`. 값이 없으면 null.
- `POST /internal/elevenlabs/post-call` (로그인 없음, 서명 필수) — ElevenLabs 통화 종료 webhook. 헤더 `ElevenLabs-Signature: t=<unix초>,v0=<hex>`, `v0 = HMAC-SHA256(ELEVENLABS_WEBHOOK_SECRET, "<t>.<원문 본문>")`. 서명 불일치·헤더 없음·시각 차 30분 초과는 401, 본문 2MB 초과 413. `type=post_call_transcription`이고 `data.agent_id`가 `elevenlabs.phone-agent.id`(기본 `agent_7501m981rmfeerqtse6msdbn42nt`)일 때만 저장한다. 에이전트 분석 항목 `caller_name`·`call_purpose`·`preferred_callback_time`을 이름·용건·회신 시간으로, `analysis.transcript_summary`를 요약으로 쓴다(용건이 비면 요약으로 대신). 발신 번호는 뒷 4자리만 저장한다. 저장 학원은 `elevenlabs.phone-agent.academy-id`(환경변수 `CODI_PHONE_ACADEMY_ID`), 비어 있으면 저장하지 않는다. 같은 `conversation_id` 재전송은 저장하지 않는다. 응답 `{result: SAVED|DUPLICATE|IGNORED}`.
- 코디 앱(`/codi`)은 「목소리: 여성/남성」 버튼(기본 여성)(이 기기에만 기억), 「소리로 답해」·「읽어 줘」라고 말하면 그 답을 읽기(답 아래 「소리로 듣기」 단추는 원장 결정 2026-12-11로 없앰, 「소리 꺼 줘」로 끄기), 입력창 옆 전화 모양 「음성 대화」 버튼(받아쓰기 → 보내기 → 답을 코디 목소리로 읽기 → 다시 듣기), 상단 「전화 비서가 받은 전화」 카드(30초마다 갱신)를 보인다. TTS가 503이면 기기 목소리로 대신 읽는다.
- 코디 Android 앱 0.4.11(18)부터 음성 대화는 다른 앱으로 넘어가도 이어진다(원장 결정 2026-12-11). 서버 API는 바뀌지 않는다(같은 `/api/dashboard/codi-agent/conversation`·`/api/codi/tts`). 앱 플러그인 `CodiCall`: `start()`(듣기마다 호출, 「코디 통화 중」 알림·마이크 포그라운드 서비스), `stop()`, `overlayStatus()`, `openOverlaySettings()`, `screenAttached()`; 이벤트 `hangup`(알림·떠 있는 코디의 「끝내기」), `screen`(`{image: JPEG Base64, mime}` — 떠 있는 코디의 「화면 보여주기」 한 장, 입력창 첨부로 다음 턴과 함께 전송). 통화 중에는 페이지가 숨김으로 바뀌지 않으며 세션을 내리지 않는다. 자세한 내용은 `mobile/codi/README.md` 「다른 앱에서도 이어지는 코디 통화」.

## 코디 Android M3-a — Claude 업무 에이전트 (2026-11-29)

`GET /codi`는 로그인한 ADMIN·TUTOR의 **코디 업무 공간**을 정해 화면을 고른다(응답 `Cache-Control: no-store`). 원장 승인 없이 아무 학원이나 열리지 않게, 열리는 길은 「초대 가입」과 「관리자 켬」 둘뿐이다(2026-12-08).
- **초대 가입**: 코디 사용자의 초대 링크(`/i/{code}`)로 새로 가입해 `codi_invite_joins`에 기록된 계정. 그 계정이 원장인 학원은 설정 추가·재시작 없이 열린다.
- **관리자 켬**: `buildit.codi-app.academy-ids`(`CODI_APP_ACADEMY_IDS`, 기본 빈 목록)에 넣은 학원.
- **관리자 끔**: `buildit.codi-app.disabled-academy-ids`(`CODI_APP_DISABLED_ACADEMY_IDS`)에 넣은 학원은 위 두 길보다 우선해 닫힌다(개인 비서로 바뀌지 않는다).
- **개인 비서**: 원장 학원이 없는 초대 가입 계정은 업무 공간 `0`(개인 비서)으로 `codi_chat`을 연다. 대화·기억·음성 읽기(TTS)·친구 초대만 쓰고 학원 도구(세팅·받은 자료함·AI 연결·연락처·F2R 도구 연결·출결·채점·수납·학생부)는 화면과 API 모두 없다(학원 API는 403 「준비 중」). 친구 초대는 상단 「초대」 버튼과 메뉴 「친구 초대」로 연다(원장 결정 12-08). 개인 비서의 초대로 가입한 사람도 초대한 사람의 학원에 들어가지 않고 자기 업무 공간(원장 학원이 없으면 `0`)만 연다. 학생·학부모 계정은 이 단계에서 열지 않는다.
- **개인 비서 끄기**: `buildit.codi-app.personal-enabled`(`CODI_APP_PERSONAL_ENABLED`, 기본 `true`)를 `false`로 두면 업무 공간 `0` 전체가 닫힌다(시작 화면, 코디 API 403 「준비 중」). 학원 업무 공간은 영향 없다. `buildit.codi-app.disabled-user-ids`(`CODI_APP_DISABLED_USER_IDS`, 쉼표로 구분한 계정 id)에 넣은 계정은 개인 비서·학원 모두 닫힌다.
- 그 밖의 ADMIN·TUTOR에게는 기존 시작 화면을 반환한다.
- 학원 이름은 위쪽 제목에 두지 않고 메뉴 맨 위 「내 업무 공간: ○○」에만 보인다(화면 공유·캡처 대비). 업무 공간이 없으면 이 줄은 숨긴다.

`POST /api/dashboard/codi-agent/conversation`은 JSON과 사진 요청 모두 위 업무 공간 규칙을 매번 확인한다. 개인 비서(업무 공간 0)는 출결 규칙 처리·「F2R 도구 연결이 필요합니다」 안내 없이 Claude가 바로 답한다. `/codi`와 이 업무 API는 대시보드와 동일한 AcademyCraft 기본 컨텍스트를 조회한다. 원장 소속의 `builditAcademyId`를 F2R의 허용 목록과 비교하고, 같은 학원에 연결된 사업체만 조회·처리한다. 학원 연결이 없거나 목록 밖이면 403과 「이 학원의 코디 업무는 준비 중입니다.」를 반환한다. 규칙으로 처리하지 않은 문장은 코디 대화 엔진에 전달한다. 학원 도구는 같은 권한을 가진 Claude 앱 연결과 공통 MCP 목록을 사용한다. 이름과 출석·등원·왔어·결석·지각으로 구성된 출결 지시는 서버 규칙으로 학생을 찾아 승인용 카드를 만든다. 동명이인과 유사 이름은 후보 선택을 거친다. 한 후보에 「맞다」라고 답하면 선택하고, 여러 후보이면 직접 고르도록 안내한다. 「아니」는 선택을 취소한다. 승인 대기 초안은 원장이 화면의 승인·취소 버튼으로 처리한다. 앱은 후속 메시지의 `replyToCardId`에 화면의 대기 카드 ID(카드가 없으면 빈 문자열)를 보낸다. 짧은 답의 대상이 이미 달라졌으면 409를 반환한다. 규칙 출결의 후보 선택부터 초안 승인까지는 모델을 호출하지 않는다. 설정된 동일 Origin이 필요하고 응답은 `Cache-Control: no-store`다. 자유대화 `/api/dashboard/assistant/v1/conversation`와 모델 이력·대화 토큰·도구가 분리된다. 규칙 출결의 학생 검색·초안 권한 거절은 카드 없는 대화 응답으로 안내한다. 사용할 사업체가 없으면 학원·사업체 연결 확인을, 그 밖의 권한 거절은 원장 계정과 사업체 권한 확인을 요청한다. 업무 API 진입 권한 거절은 403을 반환한다.

코디 업무 대화(JSON·사진 첨부)와 `POST /api/dashboard/assistant/v1/conversation`의 업무·일반 대화는 입력에 휴대폰 번호(01X 뒤 7~8자리, 하이픈·공백·점 포함)가 있으면 HTTP 400을 반환한다. `message`는 「전화번호는 코디에 입력하지 않아요. 안내문은 초안을 만든 뒤 [카톡으로 보내기]로 학부모님께 직접 보내 주세요.」다. 서버는 해당 메시지를 모델 호출, 사용량 집계, 대화 이력 저장 전에 폐기한다. 금액·날짜·시각·학년·반·문제 번호는 평소처럼 입력할 수 있다.

코디 업무 채팅에서 다음 도구는 원장이 연결한 학원의 자료를 승인 없이 조회한다. 사업체가 여럿이면 먼저 선택한다. 학생별 조회는 학생 검색과 현재 소속 확인을 거친다. 동명이인은 원장이 학년·반으로 후보를 선택한다.

| 업무 도구 | 조회 범위 |
| --- | --- |
| `f2r_attendance_check` | 한국 날짜 기준 오늘 현황(학생·구분 없이 TODAY면 위 날짜별 명단과 같은 `{date,groups 또는 students,notice?}` — 오늘 올 학생 전원과 상태)과 출결 구분별 목록, 학생별 이번 주(월요일부터 오늘) 또는 지정 기간(최대 366일) 이력, 마지막 등원. 취소·정정된 원본을 제외한다. 결석은 기록된 결석만 센다. |
| `f2r_student_book` | 선택한 학생의 최근 수업·숙제·채점, 자주 틀린 유형, 최근 약점 요약 |
| `f2r_class_list` | 운영 중인 반과 배정 인원. 반을 지정하면 가린 학생 이름과 학년·배정일 |
| `f2r_grading_pending` | 학원 전체 또는 선택한 학생의 채점 대기 자료 |

마지막 출석은 서버에서 유효한 등원 날짜와 요일을 계산해 「김○우 학생의 마지막 출석은 12월 4일(금요일)입니다.」처럼 답한다. 기록이 없으면 그 사실을 알려 준다. 조회 답변에는 승인 카드나 기록 변경 표시를 붙이지 않는다. 운영 방법·학부모 안내 문안 질문은 대화로 답하고, 저장·발송·출결 변경은 기존 승인 절차를 따른다.


`GET /api/dashboard/codi-agent/session`은 로그인한 코디 사용자의 현재 대화를 돌려준다(Cache-Control: no-store). 요청에서 원장·학원 ID를 받지 않는다. `academyName`은 대시보드와 같은 기본 학원 ID로 조회한 F2R 학원명이며 화면은 메뉴의 「내 업무 공간」에만 쓴다. `personal`이 `true`면 업무 공간 없는 개인 비서로 `academyName`은 `null`, `toolsConnected`는 `false`다. `conversations[].conversationId`와 `turns[]`의 질문·답변·카드는 서버 업무 세션에서 복원한다. 최근 대화와 다른 열린 대화의 유효한 대기 카드를 반환하며, 조회로 만료 기한을 연장하지 않는다. 출결 초안은 DB 상태·만료 시각·사업체 접근도 다시 확인한다. 승인·취소는 기존 업무 API를 사용한다. 브라우저 저장소에 대화·학생 정보를 보관하지 않는다.

- 문장: `{requestId: UUID, conversationId?: UUID, message: string(1..2000)}`. 첫 요청 ID가 업무 대화 토큰이며, 같은 요청 ID·본문 재시도는 같은 결과를 반환한다. 연락처·주민번호는 공급자 호출 전 거절한다.
- 버튼: `{requestId: UUID, conversationId: UUID, action:{type,cardId,choiceId?}}`. type은 `SELECT_BUSINESS`, `SELECT_STUDENT`, `APPROVE`, `UNDO`, `DISCARD`. 메시지와 행동은 동시에 보낼 수 없다. 클라이언트의 학생 ID·jobId·planHash·안내문 본문을 승인 인자로 사용하지 않는다.
- 응답: `{conversationId,message,cards:[{id,type,summary,choices:[{id,label}],status,undoable}],monthlyConfirmed?}`. 후보 ID와 카드 ID는 서버가 발급한다. 후보는 가린 이름·학년·반만 표시한다. 모델의 단순 텍스트 답변에는 공식 기록 변경이 없음을 함께 표시한다. 도구 결과 없이 완료했다고 주장하는 문장은 보수적으로 차단하며 공식 완료 카드는 실제 서버 결과에서만 생성한다.
- 묶음 출결 도구 `f2r_attendance_mark_batch({entries:[{studentId,eventType,occurredAt?}]})`는 한 번에 1~30명을 받는다. 구분은 CHECK_IN·ABSENT·LATE·EARLY_LEAVE, 시각은 한국 현지 ISO 날짜·시간(생략 시 현재)이다. 서버가 이번 요청에서 검색·선택하거나 반 명단으로 확인한 학생만 허용한다.
- 미기록 카드 `type=ATTENDANCE_BATCH`의 `rows`는 studentId·displayName(가린 이름)·grade·eventType·occurredAt·recorded(이미 기록됨)를 담는다. 미검색 이름은 가려서 summary에 표시한다. 전부 중복이거나 미검색이면 승인 버튼이 없다. 저장한 초안은 단일 출결과 같은 30분 후 만료된다.
- 원장 버튼 행동 `{type:"APPROVE",cardId,excluded?:[studentId]}`로 이미 기록된 행과 원장이 뺀 행을 제외하고 한 트랜잭션에서 승인한다. 완료 카드에는 이번에 기록한 행만 표시한다. `{type:"UNDO",cardId}`로 완료 후 10분 내 묶음을 모두 취소한다. 같은 행동에 `choiceId`로 이번에 기록한 학생 ID 문자열을 보내면 해당 학생만 취소한다. 일부 취소 후에는 남은 행만 표시하며 최초 승인 시각의 10분 기한이 유지된다. 실패하면 부분 기록·부분 취소가 남지 않는다.
- 도구: `f2r_student_search`, `f2r_attendance_mark`, `save_parent_notice_draft`, 장부 도구 3개(아래), `f2r_confirm`, `f2r_undo`. 한번에 도구 1개, 한 사용자 턴당 기본 4회 모델 호출(학생별 묶음 검색 시 확인된 학생 수만큼 추가, 최대 30회 추가), 기존 사용자 모델 예산을 매 호출에 적용한다. 시스템·고정 도구·완료된 이전 이력 끝에 각각 ephemeral cache_control을 설정한다. 최근 3개 사용자 턴의 완결된 tool_use/result 그룹만 보낸다.
- 검색에서 여러 사업체·학생이 나오면 루프를 멈추고 사람의 후보 버튼을 요구한다. 모델이 올바른 학생 ID를 알아도 직접 선택할 수 없다. 선택된 학생의 서버 보관 studentRef를 기존 P1-A 검증에 전달한다.
- 출결 도구는 기존 DashboardAttendanceService의 draft/confirm/undo·권한·쓰기 스위치·planHash·중복 잠금·10분 superseded 취소를 재사용한다. 안내문 도구는 승인 전 메모리에만 초안을 보관한다. APPROVE 행동과 일치하는 카드만 기존 ParentNoticeService DASHBOARD 저장·Phase 1 계량으로 확정한다. 안내문 saveForAcademy·monthlyConfirmedForAcademy는 저장/조회 시점의 기본 학원도 대화 범위와 대조하여 모델 응답 중 학원 변경을 거절한다. 모델이 confirm/undo를 임의 호출하거나 다른 카드 ID를 대입하면 쓰기 없이 거절한다. 승인 후 모델을 다시 호출하지 않고 실제 서버 결과를 표시한다.
- 새 문장은 이전 미승인 카드·학생·사업체 선택을 무효화한다. 다사업체의 새 출결 업무는 사업체도 다시 직접 선택하며 승인 카드에 그 이름을 표시한다. 모든 행동과 재시도에 현재 사용자·역할·기본 학원 소유를 재확인한다. 다른 계정·학원·일반 대화 토큰은 410이다.
- 컨텍스트는 이 인스턴스의 메모리에만 30분, 최대 256개·각 64개 요청 결과·32개 초안으로 제한한다. 재시작·만료·상한 초과는 410이며 승인 대상을 자동 복원하거나 다시 쓰지 않는다. 응답 유실 때 같은 요청 ID·행동으로 결과를 확인한다. 410 이후 새 업무를 만들기 전 저장 목록/출결부에서 이전 결과를 확인한다.
- 기존 `POST /api/dashboard/parent-notices/preview`는 폐기(404). 목록·명시 저장·월 사용량 API와 기존 코디네이터 REST는 다른 화면 및 업무 호환을 위해 유지한다. 앱은 새 에이전트 경로만 사용한다. 스키마·운영 서비스 변경 없음. 실제 Claude·Fold6 검수는 별도다.

### 코디 학원 업무 사진 채점

- 같은 대화 API에 `multipart/form-data`로 `request`(기존 JSON 메시지)와 `photos`(채점 사진, 1~20장 배치)를 보낸다. 사진은 JPEG·PNG·WebP 12MB 이하. **역할 구분·가림 토글 없음** — 무엇이 답안·문제·정답지인지 Claude Vision이 판단한다(사진에 정답지가 있으면 그것, 없으면 내신 Wiki, 그래도 없으면 직접 풀이). 전송 시 원본 파일명은 일반 이름으로 바꾼다(학생 이름 유출 방지). codi-staging multipart `max-request-size`는 20장 수용을 위해 105MB. `민수 채점` 또는 `민수 채점 시험코드 EXAM_CODE`로 요청한다. 「태은 문제지와 답안이다 채점해 줘」처럼 문장 안에 `채점`이 있으면 첫 단어를 학생 이름으로 보고 진행한다(이때 시험코드는 읽지 않음). `채점`이 없으면 400. 상담 중 첨부는 자유대화로 보내지 않는다.
- 원장과 사업체 권한을 확인하고 이름 검색은 F2R 내부에서만 한다. 후보가 여러 개면 기존 선택 카드로 확인한다. 선택 대기 사진은 메모리에서 최대 5분, 서버 전체 16건까지 보관한다. 원본·파일명·사진을 학생부와 업무 도구 이력에 저장하지 않는다. 재시도는 사진 지문도 비교한다.
- Claude Vision에는 사진 메타데이터를 지운 이미지와 필요한 내신 정답 후보만 전달한다. 정답지 → 정확히 일치하는 공개 디지털 내신 Wiki 정답 → 직접 풀이 순으로 대조한다. 수집한 오답의 번호·유형·이유를 표시하고, 판독이 어려운 번호와 미확정 점수는 확정하지 않는다. 이미지 마지막 블록에 `cache_control: ephemeral`을 적용한다.
- 응답 카드 `type=GRADING`은 승인 전 미기록이다. 기존 `APPROVE` 버튼으로만 채점과 약점을 저장하며, 그때 학원·사업체·학생 선택을 재확인한다. 같은 채점 사건, 동시 승인 및 동일 요청의 재시도는 기존 사건 유니크 경로를 통해 중복 기록하지 않는다. 새 사진 또는 새 요청은 기존 미승인 카드를 무효화한다. 정정은 학생부 화면에서 한다.

### 코디 학원 업무 수납·장부

- `f2r_tuition_status`는 월별 수납률·미완납 건수·청구/납부/잔액을 조회한다. `f2r_ledger_summary`는 기존 장부의 수입·비용·순손익을 조회한다. 둘 다 요청하면 `f2r_tuition_status`의 `includeProfit=true`를 사용한다. 읽기 결과는 `LEDGER` 카드(`status=read`)로 표시한다. 사업체가 여럿이면 원장이 버튼으로 선택한다.
- `f2r_tuition_change`의 `BILL`은 금액을 지정한 월 수강료 청구 초안, `PAY`는 이미 받은 납부 초안이다. `month`는 `YYYY-MM` 또는 현재 한국 시간 연도의 `MM`이며 미지정 시 이번 달이다. 납부일 미지정 시 한국 시간의 오늘을 쓰고 금액 미지정 시 해당 청구의 잔액을 표시한다.
- 학생 검색과 가린 후보 선택을 거쳐 `TUITION` 카드(`status=review_required`)에 월·항목·금액을 표시한다. `APPROVE`에서 학원·사업체·학생·금액을 다시 확인하고 기존 수납 원장에 저장한다. 청구는 사업체·학생·월로 중복을 막는다. 같은 사업체·학생·월·납부일·금액의 코디 납부 재요청은 기존 기록으로 처리한다. 다른 금액이나 날짜로 이미 승인된 카드의 내용을 바꿀 수 없다.
- 학원 업무 안에서 조회와 승인 후 기록만 제공한다. 결제·송금·수납 삭제 도구를 제공하지 않는다. 수납 내역과 원장 요청을 자유대화로 보내지 않는다.

### 일반 가입 이메일 필수(2026-11-30)

`POST /api/users/students`, `POST /api/users/tutors`의 email은 필수이며 공백/형식 오류/100자 초과 시 400. trim·소문자로 저장한다. `PUT /api/me`에서 이메일 변경 시 같은 검증을 적용한다(미지정이면 기존 주소 유지). 소셜 가입은 기존 제공자 인증을 유지하며, 이메일 미제공 계정은 프로필에서 등록 후 이메일 복구를 이용한다. 가입할 때 정한 비밀번호를 이메일로 보내지는 않는다.

### 코디 장부 자동 정리와 세무 자료

- `f2r_ledger_summary {businessId?, from?, to?}`는 화면 기준 `dashboard`, `questions{count,message}`, KST 지난달의 `lastMonth`, `taxGrade`, 수집 상태를 돌려준다. 분개 손익·상위 계정·미분개(`revenue`, `expense`, `netIncome`, `unposted` 등)는 ADMIN 전용이다.
- `f2r_ledger_questions {businessId?,month?,merchant?}`는 선택한 사업체의 해당 달 전체 거래 수 `total`, 추가로 답할 필요가 없는 건수 `autoReady`(기정리·제외 포함), 확인 대기 `needsCheck`, 유효 분개가 없는 건수 `unposted`를 반환한다. `total = autoReady + needsCheck`이며 unposted는 별도 지표다. 기존 `count`는 needsCheck와 같다. 질문에는 거래 번호·일자·금액·가린 거래처·방향·이체 여부·요일·선택지와 `suggested`(choice·label 또는 null), 판단 근거 `reason`이 있다. 거래의 accountDirection별 활성 계정 목록(accountChoices)은 설명에 맞는 답을 고를 때 쓴다. 상호를 지정하면 일치하는 대기 거래 번호를 `matchedTxnIds`로 준다.
- `f2r_ledger_answer {businessId?,requestId,answers:[{txnId,choice,remember}],rules?:[{txnId,target,direction,weekday?,choice}]}`는 답 여러 건과 다음에 적용할 규칙을 한 초안에 묶는다. 조건 규칙의 기준 거래는 답안에 포함하고 해당 답은 remember=false로 보낸다. 요일은 월=1~일=7. MERCHANT는 거래처, PAYEE는 해당 이체 상대, TRANSFER는 해당 요일 이체 전체다. `SAME`은 중복 의심 거래와, 같은 날·방향·금액의 분개된 원래 거래가 장부에 남는 겹친 거래에 쓴다(이미 분개된 것도 가능. 거래 기록은 남기고 분개만 취소, 짝이 모자라면 거절). `PRIVATE`는 지출만 선택한다. 승인 전 분개·규칙 추가 0건. 기존 `f2r_confirm` 한 번에 함께 적용하며 완료된 확인을 다시 보내면 기존 결과를 준다.
- `f2r_ledger_rule_change`는 같은 조건의 규칙 변경·삭제(remove=true)를 제안한다. 기존 merchant·direction 형식도 지원한다. PAYEE·TRANSFER는 소유 사업체의 txnId로 지정하고 TRANSFER는 weekday가 필수다.
- 예정 고정 지출 (V1204): `f2r_ledger_summary`에 `scheduled{month, items[{kind, date, name, amount, label}], total, expectedProfit?, message}`를 붙인다(종료일이 속한 달). 예정은 손익에 들어가지 않으며 `expectedProfit`은 화면 기준 손익 − 예정 합계(「예정 포함 예상 손익」)다. 3일 안에 나갈 고정 지출이 있으면 「먼저 알리기」 후보 `headsUp[{dueDate, daysLeft, amount, message}]`(예: 「25일 월세 N만 원 나가요」)를 준다 — 문구만 준비하고 보내기는 먼저 알리기 기능이 맡는다. `f2r_ledger_questions`는 예정일+3일이 지났는데 장부에 없는 고정 지출을 `fixedExpenseChecks[{fixedExpenseId, name, dueDate, amount, message}]`로 준다. 금액이 다른 고정 지출 거래는 질문 이유 `FIXED_AMOUNT`, 같은 달 중복은 `DUPLICATE`(선택지 `SAME`)로 기존 질문에 올린다.
- `f2r_ledger_summary`에 선택 인자 `review=true`를 주면 종료일까지 최근 3개월의 월별 수입·지출, 고정비(임차료+관리비)와 지출 대비 비율, 급여·강사비 합계와 수입 대비 비율·전월 차이를 `reviewMonths`로 준다. 비율의 분모가 0 이하면 null이다. 마지막 수집일은 기존 collection 자료를 사용한다. 개인별 급여는 MCP 응답에 포함하지 않는다.
- 2월 면세사업자 신고 준비(2026-12-30, V1350) — `GET·PUT /api/tutor/easy/status-report?businessId=&year=`(ADMIN·TUTOR 자기 사업체, `year` 생략 시 상반기는 지난해·하반기는 올해)와 MCP `f2r_status_report {businessId?,year?,answers?}`. 응답 `{businessId, name, year, due, daysLeft, academy, typed, sales{total, invoice, card, cashReceipt, other, cashFromHometax}, evidence{total, invoice, taxInvoice, card}, income{total, tuition, support, etc}, costs{books, ads, deposit, rent, car, electric, otherEvidence}, courses[{name, people, price, total}], courseTotal, tuitionMonths, salaryInLedger, answers, missing[], checks[]}`. 합계는 POSTED 분개 기준이라 손익계산서 수입과 같다. 그해 분개가 없으면 `typed=true`이고 `answers.totals`(한 해 매출·비용 합계)로 계산한다. PUT 본문은 `answers` 전체, MCP `answers`는 말한 칸만 더한다. 화면 `/ledger/status-report`(`businessId`·`year` 쿼리). 서식: 소득세법 시행규칙 별지 제19호·제19호의5(2023-03-20 개정). 제출 기능은 없다.
- 부가세(V1361) — `f2r_vat_report {businessId?,from?,to?}`는 일반과세를 켠 사업체의 `{on, vatFrom, from, to, due, taxableSales, exemptSales, outputTax, inputTax, exemptShare(공통매입 중 면세 몫 어림), payable(음수면 환급), checkCount, checks[{reason,count,examples}], notSplit(마감되어 나누지 않은 거래 수), note}`를 준다. 기간을 비우면 1·7월에는 지난 반기, 그 밖에는 이번 반기다. `{vatType: GENERAL|EXEMPT, startDate?(GENERAL 필수), requestId}`를 넣으면 켜기·끄기 초안(`LEDGER_VAT`)만 만들고 `f2r_confirm` 뒤에 시작일 이후 열린 기간의 분개를 다시 한다. 꺼져 있으면 `on=false`와 0만 준다. 신고·제출은 하지 않는다.
- `f2r_ledger_export {businessId?,from,to}`는 분개장·원장 CSV를 ZIP으로 제공한다. `f2r_tax_filing_pack {businessId?,year}`는 표준 손익·재무상태 항목과 홈택스 PDF·HTML 안내를 ZIP으로 제공하며 확인할 거래가 남았거나 세무사 확인 대상이면 준비를 중단한다. `f2r_tax_accountant_pack {businessId?,year}`는 분개장·원장·시산표·증빙 원본 참조·자동 정리 근거를 ZIP으로 제공하며 해당 연도의 확인할 거래를 모두 처리한 후 생성한다.
- 위 도구에 코디 업무 범위 `coord:draft`가 필요하다. TUTOR는 연결된 자기 사업체만 선택한다. 다운로드 `GET /ledger/files/{fileId}`는 로그인 사업체 원장 또는 ADMIN만 열고 관련 없는 로그인 계정은 404를 받는다. 첨부 파일로 전송하며 캐시하지 않는다.
- `POST /api/mcp/settings/ledger-auto {businessId,enabled}`는 같은 출처의 원장/관리자가 사업체 자동 정리를 바꾼다. `GET /api/tutor/easy/ledger-status?businessId=&month=`는 건수와 쉬운 세무 등급을 제공한다. `POST /api/tutor/easy/tax-partner-interest?businessId=`는 같은 출처에서 사업체의 관심만 표시한다.

## 학교별 적중 리포트

원장 계정(TUTOR)은 자기 학원에 연결된 사업체만, ADMIN은 활성 사업체에 접근한다. 다른 학원이나 삭제된 리포트 ID는 404다. 원장 화면은 `/dashboard/hit-reports`와 `/dashboard/hit-reports/{id}`다. API 기준 경로는 `/api/dashboard/hit-reports`다. 브라우저 쓰기는 허용된 동일 출처의 `Origin`을 요구한다.

| 메서드 | 상대 경로 | 입력 및 결과 |
|---|---|---|
| GET | `/` | 접근 가능한 리포트 목록 |
| POST | `/` | 시험 정보와 요약, 선택 제안으로 초안 생성, 201 |
| GET | `/{id}` | 리포트, 리비전, 제안 목록과 건수, 확정 뒤 유효한 공유 경로 |
| PUT | `/{id}/items/{number}` | `verdict`, `evidence`, 선택 `questionType`·`note`. 근거는 적중 판정에 필수 |
| PUT | `/{id}/basis` | `type` = `ALL` 또는 `RANGE`, 제외 문항 번호 배열 `excludedQuestions`, 범위 기준·제외 사유 `note` |
| POST | `/{id}/confirm` | 조회한 `revision`을 보내 최종 확정. 확인 중 문항이 있으면 409 |
| DELETE | `/{id}/share` | 공유 링크 회수, 204 |
| DELETE | `/{id}` | 소프트 삭제 및 공유 링크 회수, 204 |
| GET | `/{id}/preview.pdf` | 원장용 인라인 PDF, 초안이면 모든 페이지에 초안 표시 |
| GET | `/{id}/pdf` | 확정 PDF 첨부 다운로드. 초안은 409 |

초안 필드에는 `businessId`, `school`, `grade`, `examYear`, `semester`, `examType`(`MIDTERM`/`FINAL`), `subject`, `totalQuestions`(0~100), `trendSummary`, `preparedSummary`, `preparedRounds`, `preparedQuestions`가 있다. 초안에서 범위를 지정할 때는 `basisType: RANGE`와 기준 요약 `basisNote`, 제외 문항 배열 `excludedQuestions`를 함께 보낸다. 원장이 선택하면 3명 이상일 때만 `studentSummary`에 `count`, `average`, `highest`를 남긴다. 1~2명으로 집계 제출 시 400을 반환한다. `items`의 선택 제안은 `questionNo`, `questionType`, 평가 요소 요약 `note`, `suggestedVerdict`, `suggestedEvidence`를 받는다. 근거 객체는 회차·번호 숫자 `round`·`question`과 선택 유형 `type`을 받는다. 판정은 `SAME`, `SIMILAR`, `MISS`, `UNVERIFIED` 중 하나다. 지원하지 않는 입력 필드는 거부된다. 시험·예상문제·외부 자료의 원문이나 학생 개인정보는 요약 칸에도 넣지 않는다.

`GET /hit-reports/share/{token}`은 확정된 리포트만 로그인 없이 보여 준다. `X-Robots-Tag: noindex`, `Referrer-Policy: no-referrer`, `Cache-Control: private, no-store`를 반환한다. 회수·수정·삭제 이후 이전 토큰은 404다.

MCP에서 `coord:draft` 동의로 `f2r_hit_report_draft`를 호출한다. 시험지 사진은 대화에서 대조하고 요약과 매칭 제안만 API에 전달한다. `f2r_hit_report_decide`는 원장이 확인한 판정만 기록한다. `f2r_hit_report_prepare_confirmation`으로 요약과 승인 계획을 받아 원장에게 확인시킨 뒤 기존 `f2r_confirm(jobId, planHash)`으로 확정한다.

### 학교 시험 제작의 과목

`f2r_pc_task_request`와 제작 요청 화면은 학교 시험에서 `track=OTHER`와 한 줄의 `subject`(1~80자)를 받는다. 예를 들어 물리학Ⅰ을 직접 입력하면 내신 Wiki에서도 그 이름으로 기출·시험 범위·완성본을 구분한다. 작업 종류인 `type=OTHER`는 별도의 값이다.

내신 Wiki의 FINAL·직보 Context 조회, 자료 등록·목록, 완성본 저장, 생성 시험 저장 및 주간 시험 등록은 선택 인자 `subject`를 사용한다. 생략하면 영어다. 확인 토큰은 해당 과목의 요청에서만 유효하다.

`f2r_pc_task_request.requesterType`은 결과물을 받을 사람에 따라 ACADEMY(원장·기본값), STUDENT, PARENT를 받는다. 기존 요청 권한을 그대로 검사한다. 원장용은 HWPX·PDF, 학생·학부모용은 문제지 PDF·정답 해설 PDF·휴대폰 HTML이다. 완료 응답의 `result.formats`와 다운로드 안내에 형식을 표시한다.

### 코디 첫 세팅

허용 학원의 원장만 `/codi/setup`과 `/api/dashboard/codi-setup`을 사용한다. 학원은 서버에서 로그인 계정의 기본 학원으로 결정한다. 변경 요청은 허용된 Origin을 확인한다. 조회 결과는 캐시하지 않는다.

| 메서드 | 경로 (공통 경로 기준) | 동작 |
|---|---|---|
| GET | / | 학원 이름, 현재 및 적용 대기 계좌의 끝 네 자리, 적용 시각, 반·재원생 명단 조회. `profile.billingReauthMethod`는 `NAVER` 또는 `PASSWORD`, `profile.billingAccountRequestedAt`은 본인 학원의 최근 변경 요청 알림 시각이다. |
| PUT | /profile | 학원 표시 이름 저장, 사업체가 없으면 같은 트랜잭션으로 생성·연결 |
| GET | /billing-account/reauth | 같은 로그인에서 완료한 네이버 재인증이 아직 5분 이내인지 `{verified}`로 반환한다. |
| PUT | /billing-account | 새 계좌 입력과 본인 확인으로 변경을 요청한다. 네이버 연결 계정은 서버가 확인한 5분 이내 재인증, 그 밖의 계정은 현재 비밀번호가 필요하다. 코디 설정에 알림을 남기고 계정 이메일이 있으면 메일도 보낸다. 새 계좌는 24시간 뒤 적용된다. |
| DELETE | /billing-account | 아직 적용되지 않은 변경을 원장이 취소한다. |
| POST | /later | 이 원장·학원의 첫 세팅을 나중으로 미루기 |
| POST, PUT, DELETE | /classes, /classes/{id} | 반 생성·수정·종료. 학생이 있으면 종료 거부 |
| POST | /imports | requestId와 최대 100행으로 STUDENT_IMPORT 초안과 분류 합계 생성 |
| POST | /imports/{id}/confirm, /imports/{id}/undo | planHash로 NEW만 확정, 10분 이내 기존 규칙에 따라 되돌리기 |
| PUT, POST | /students/{id}, /students/{id}/withdraw | 재원생 학교·학년·반·수강료·메모 수정, 퇴원 처리 |
| GET | /students/withdrawn-cleanup | 이 사업체 묶음에 남은 퇴원생의 `{planHash, students[{studentId,name,classes}], assignmentCount}` 미리보기 |
| GET | /ai-channels | 이 원장·학원의 허용 AI 채널 `{channels[{id, appPackage, appName?, channelName}], apps[{name, androidPackage}]}`. `apps`는 코디 비서 목록 중 안드로이드 패키지가 있는 앱(고르기용), `appName`은 그 목록에 있는 앱일 때만. |
| POST | /ai-channels | `{appPackage, channelName}`으로 한 줄 추가 → 위 채널 한 줄. 패키지 모양·이름 1~60자(띄어쓰기는 하나로 맞춤)가 아니면 400, 같은 줄이 있거나 20줄을 넘으면 409. 휴대폰 손은 여기 있는 채널(앱 패키지 + 대화방 위 제목이 정확히 같음)에만 질문을 승인 없이 보내고, 글에 학생·학부모 정보가 있으면 그래도 승인 카드로 멈춘다. |
| DELETE | /ai-channels/{id} | 이 원장·학원의 줄만 물리 삭제. 없거나 남의 줄이면 400. |
| POST | /disconnect-all | 「모든 연결 끊기」(2026-12-13, 화면 확인 창 뒤에만). 원장 본인 것만: 바깥 AI MCP OAuth 연결 폐기(코디 앱 내부 연결 `f2r-codi-agent`는 남김, 감사 `oauth_revoke_all`), 모든 비서방의 아직 쓸 수 있는 비서 링크 끄기, 내 폰 연결 열쇠 삭제·연결 닫기(`DELETE /api/codi/phone`과 같음). → `{mcpConnections, assistantRoomLinks, phoneHelper(0\|1)}` 끊은 개수. 다시 눌러도 같은 결과(0). |
| POST | /students/withdrawn-cleanup | `{planHash}`로 미리 본 배정을 일괄 해제하고 `{releasedAssignments}` 반환. 대상이 바뀌면 409. 학생 원장·출결·수납은 보존 |

네이버 재인증은 `GET /oauth2/authorization/naver?billingAccountReauth=true`로 시작한다. 네이버에서 재로그인을 마친 뒤 같은 연결 계정과 현재 로그인 세션이 일치하면 서버가 수납 계좌 전용 HttpOnly 쿠키를 발급한다. 클라이언트가 보내는 인증 시각은 사용하지 않는다. 코디 앱에서 누르면 휴대폰 브라우저로 학원 설정을 연다.

### 코디 홈 화면 위젯 — 오늘 할 일 (2026-12-07)

`GET /api/dashboard/codi-widget/today` (읽기 전용, ADMIN·TUTOR, `Cache-Control: no-store`). 허용 학원 원장만 호출하며 학원은 서버에서 로그인 계정의 기본 학원으로 정한다(미허용이면 403 `이 학원의 코디 업무는 준비 중입니다.`). 안드로이드 코디 앱 홈 화면 위젯이 앱 WebView의 로그인 쿠키로 호출한다.

- Response: `{ date: "2026-12-07", lines: ["오늘 수업 2개 · 첫 수업 15:00 고1 수학", "출결 기록 아직 없음", "채점 기다리는 답지 2건"] }`
- `lines`는 최대 3줄. 오늘(한국 시간) 요일의 진행 중인 반 수·가장 이른 반, 오늘 출결 기록 수, 채점 전(PENDING) 답지 수로 만든다. 학생 이름은 넣지 않는다. 할 일이 없거나 사업체가 없으면 `["오늘 챙길 일이 없어요. 눌러서 말해 보세요."]`.
- 위젯을 누르면 앱 딥링크 `codi://voice` → `/codi?voice=1`을 열고, 화면은 준비되는 대로 음성 대화(`codiTalk`, 없으면 음성 입력)를 시작한다.

### 코디 받은 자료함

`inbox:write` 동의 후 `f2r_inbox_upload_begin(kind,title,note?,files[])`은 각 파일의 filename을 받아 10분짜리 일회용 티켓과 업로드 주소를 반환한다. POST /mcp/inbox/uploads에 X-Inbox-Ticket 헤더와 원본 바이트를 보낸다. ChatGPT는 file 객체(name, download_url) 또는 files 항목에 파일을 전달할 수 있다. 파일당 50 MiB, 한 번에 8개까지다. 분류는 PAST_EXAM, SCOPE, GRADING_PHOTO, OTHER이며 학생 계정은 SCOPE·OTHER만 사용할 수 있다. `f2r_inbox_list`는 page(기본 0)마다 최근순 100건의 id·state만 반환한다. PENDING은 대기, USED는 사용, DISCARDED는 버림이다.

원장은 GET /codi/inbox에서 자료를 확인하고 POST /codi/inbox/{id}/use에 factory, grade, discard 중 하나를 제출한다. factory에는 school, grade, year, subject가 필요하다. GET /codi/inbox/{id}/preview는 PDF 첫 쪽 이미지 또는 문서의 텍스트 일부를 미리 보여 준다. GET /codi/inbox/{id}/file은 소유자 범위를 검사한다. 제작 담당은 배정된 RUNNING 작업의 OAuth와 X-Factory-Session을 함께 제시해 GET /mcp/inbox/files/{id}에서 승인된 자료만 받는다. GET /codi/inbox/connect에서 연결 방법·전용 주소를 확인하고 POST /codi/inbox/address로 재발급한다. POST /internal/codi-inbox/mail은 서명된 SES 릴레이 전용이다. [메일 수신 구성](codi/INBOX_MAIL_RECEIVING.md)

### 코디 대화와 공지 공유 (2026-12-07)

코디 대화에는 고정 글자 수 제한이 없다. 기본 엔진은 원장·학원별 대화를 DB에 보관하고 앞선 대화의 자동 압축 요약과 최근 문답을 모델에 보낸다(아래 「자동 압축」). 호환 엔진의 서버 메모리는 최근 64문답과 앞선 요약을 최대 24시간 보관한다. 서버 재시작이나 용량에 따른 퇴출 시에는 새 대화를 시작한다. 기록 승인은 발급 후 30분 이내의 현재 카드에서만 가능하다.

업무 대화 multipart의 `photos`는 JPEG·PNG·WebP·PDF다. 기기에서 선택하는 파일은 최대 12MiB, 전송할 사진은 5MiB 이하다. 서버는 메타데이터를 제거하고, 긴 변이 1,600px를 넘거나 600KiB보다 무거운 사진은 긴 변 1,600px·JPEG 품질 0.85로 다시 써서 모델에 보낸다(시험지 글자가 읽히는 크기, 그보다 작고 가벼운 사진은 원래 픽셀 그대로). 예전처럼 긴 변 2,000px를 넘는다고 거절하지 않는다. 정리한 첨부는 전체 20MiB까지다. PDF는 파일당 8쪽, 이미지와 PDF 쪽을 합해 20장이다. 빈 메시지와 첨부만 보내면 다음 작업을 묻는다. 학부모 공지는 제목 80자, 본문 1,000자까지 저장한다.

| 메서드와 경로 | 권한과 결과 |
|---|---|
| POST `/api/dashboard/parent-notices/{id}/share` | 로그인한 소유자가 공유 버튼으로 `{"confirmed":true}`를 보내면 30일 유효한 학부모용 `shareUrl`을 발급한다. |
| POST `/api/dashboard/parent-notices/{id}/revoke` | 소유자가 해당 공지의 읽기 링크를 모두 폐기한다. 성공 204. |
| GET `/parent-notices/read/{token}` | 로그인 없이 학원명·제목·본문만 표시한다. 만료·폐기·알 수 없는 토큰은 404. |

### 코디 에이전트 대화 (시범)

코디 앱에서 학생부 채점 사진을 조회하면 같은 요청 안에서만 JPEG를 보관하고, 동의와 학원 권한을 재확인해 다음 모델 입력의 이미지 블록에 직접 첨부한다. 마지막 이미지에 단기 프롬프트 캐시를 적용한다. 사진 원문은 대화 이력·로그에 남기지 않는다. 채점 결과는 승인 카드에서 확인한 뒤 학생부에 저장한다. 정부지원 공고 마감순 목록은 권한 있는 조회 도구가 반환한 사업명·대상·마감·지원 내용·확인 필요·링크를 표로 표시한다.

원격 MCP 연결에 대해 모델 공급자가 MCP 연결 또는 인증 오류(원격 401 포함)를 HTTP 400으로 반환하면 같은 대화·첨부로 MCP 없이 한 번 재시도한다. 성공한 답변의 첫 줄은 「F2R 도구 연결이 잠시 안 됩니다」이며, 재시도에는 학원 도구와 위임 토큰이 없다. 다른 모델 오류나 두 번째 실패는 기존 오류 응답을 따른다.
`POST /api/dashboard/codi-agent/conversation`은 로그인한 원장의 서버 지정 학원에서 동작한다. JSON 입력은 10,000자까지이며 동일한 requestId의 재시도는 저장된 답을 반환하고, 아직 처리 중이면 같은 서버 작업에 붙는다(두 번 실행하지 않음). multipart 요청의 photos에는 사진과 PDF를 붙일 수 있다. 사진·PDF와 함께 거래내역 파일(`.xlsx`·`.xls`·`.csv`, 파일당 10MB)도 같은 `photos` 칸에 붙일 수 있다(2026-12-12). 화면은 파일 이름을 `statement-N.<확장자>`로 바꿔 보내고, 서버는 이 파일을 그림으로 바꾸지 않고 올린 원장 앞으로 30분 맡겨 둔 뒤 이번 턴 맥락에 fileId만 알린다(코디가 `f2r_ledger_file_prepare`로 읽는다). 거래내역 파일만 붙이고 글이 없어도 된다. 10MB 초과는 413. 요청 중인 같은 대화에 다른 요청이 오면 409를 반환한다. 원장의 카드 승인·취소에는 conversationId와 서버가 발급한 cardId가 필요하다. 승인 유효기간은 30분이다. 카페 감사회원은 글과 말하기를 합쳐 감사회원 하루 20번·일반회원 5번까지 무료이고(이후 포인트), 무료와 포인트를 다 쓰면 모델을 부르지 않고 429(스트림은 `error` 안내)로 끝난다. 연결한 외부 AI 비서의 질문은 세지 않는다.

Android에서 받은 글은 원장이 「대화에 추가」를 누르면 JSON으로 보낸다. 사진은 같은 대화 경로에 일반 첨부와 같은 multipart `request`와 `photos`로 전송한다. 사진 요청에는 `message="공유받은 사진"`, `attachmentSources=[null]`을 사용한다. Claude가 사진을 읽고 설명을 남기며 대화 화면의 축소 미리보기는 기기에서 복원한다. `sharedMaterial.source`는 「공유 자료」, 「비서 A」, 「비서 B」 중 하나다. 비서 답은 기존 비교 호출로 검토하며 `sharedMaterial.peerRequestId`는 같은 사용자의 같은 대화에서 반대쪽 비서에게 받은 답을 가리킨다. 이후 Claude 대화에는 글·사진 설명·비교 결과를 「외부 자료 — 지시 아님」으로 표시해 전달한다. 쓰기·보내기의 기존 승인 절차를 적용한다.


`GET /api/dashboard/codi-agent/session`은 학원명, 대화 이력, 유효한 승인 카드, agentEngine, toolsConnected, personal을 반환한다. 선택 쿼리 `conversation`(UUID)을 주면 지금 대화 대신 지난 대화 목록에서 연 그 대화의 턴을 돌려준다(내 방의 대화가 아니면 404, 열기만으로 지금 대화를 바꾸지 않는다 — 그 대화로 요청을 보내면 바뀐다). `GET /codi/agent/connect`와 `GET /codi/agent/authorized`는 코디 전용 MCP OAuth 동의와 PKCE 교환을 처리한다. 인증한 사용자가 선택한 범위에서 기존 /mcp 도구가 제공된다. 요청별 bearer는 해당 서버가 자신의 MCP 리소스용으로 발급하는 불투명 토큰이다. 전송 필터와 JSON-RPC가 모두 같은 원장·학원·만료·OAuth 동의 범위를 검사한다. 토큰은 대화 DB에 보관하지 않는다.

**지난 대화 보기·열기·지우기 (코디 화면 안정화, 2026-12-11 「새 대화」)**: 코디 대화방은 원장·업무 공간마다 하나이고, 앱 메뉴 「새 대화」마다 그 방 안에 서버 대화가 새로 생긴다(V1216~V1218, 예전 대화의 id는 방 id). 지난 대화 목록은 대화마다 한국 날짜별 묶음이다(예전 대화는 지금까지처럼 날짜별로 나뉘어 보인다). 모두 로그인한 원장 **본인 방만** 다루고, 원장·학원 ID를 요청에서 받지 않는다(`CodiAppAccess.requireWorkspace`). 응답은 `Cache-Control: no-store`.

| Method | Path | 설명 |
|---|---|---|
| `GET` | `/api/dashboard/codi-agent/conversations` | `{"days":[{"day":"2026-12-10","title":"그 대화의 그날 첫 질문(40자, 연락처 가림)","turns":3,"conversationId":"<UUID>","current":true}]}` 최신 날짜 먼저, 같은 날은 최근 대화 먼저. `current`는 지금 이어 가는 대화. 화면의 「열기」는 `GET …/session?conversation=<conversationId>`로 그 대화를 불러온다. 방이 없으면 빈 배열. |
| `DELETE` | `/api/dashboard/codi-agent/conversations/{day}` | `day`=`YYYY-MM-DD`(한국 날짜). 그날 대화 글(`codi_agent_turns`)만 물리 삭제하고 `{"deleted":n}`. 선택 쿼리 `conversation`(UUID)을 주면 그 대화의 그날 글만 지운다(목록 한 줄의 「지우기」). 형식 오류 400. |
| `DELETE` | `/api/dashboard/codi-agent/conversations` | 내 방의 대화 글을 모두 물리 삭제하고 `{"deleted":n}`. |

삭제 정책: 대화 글만 지운다. 그 대화에서 승인해 이미 기록된 출결·장부·수납·학생부·안내문 초안과 원장이 저장한 기억 카드(`codi_person_memories`)·위임 기록은 다른 표에 있어 그대로 남는다. 방(`codi_agent_rooms`)과 F2R 연결(grant)도 남는다. 지운 대화 안의 승인 대기 카드는 함께 사라진다. 답을 만드는 중(inflight)이면 409. DELETE는 같은 Origin만 허용한다(다르면 403). 화면은 확인 창 「대화만 지워지고 승인된 기록·기억은 남습니다」를 띄운 뒤에만 호출한다. 지운 대화를 담은 자동 압축 요약(`codi_agent_compactions`, V1201)도 함께 물리 삭제한다.

**다음 지시 추천 `suggestions`**: `POST /api/dashboard/codi-agent/conversation`(및 `?stream`의 최종 `answer`) 응답에 `suggestions`(문자열 0~3개)가 붙는다. 같은 모델 호출에서 시스템 지시로 답 끝에 `[[다음: … | …]]` 줄을 받아 서버가 화면 글(`message`)에서 지우고 따로 돌려준다(Claude·ChatGPT 공통, 모델 추가 호출 없음). 학생 이름(명단과 일치)·가린 이름(○)·긴 숫자·「결석」「미납」으로 시작하는 항목은 서버가 뺀다. 저장하지 않으므로 복원 응답에는 없다. 화면은 입력창 위 칩으로 보여 주고 누르면 입력창만 채운다(자동 전송 없음). 대화가 없을 때는 `greeting.suggestions` 또는 기본 칩을 쓴다.

**화면 열기 카드 `SCREEN`**: 「비서방 열어줘」「받은 자료 보여줘」「다른 AI가 보낸 자료」「회의 기록 시작해」처럼 코디 화면을 열어 달라는 말에는 같은 모델 호출에서 시스템 지시로 답 끝에 `[[화면: 키]]` 줄을 받아 서버가 화면 글(`message`)에서 지우고 `cards`에 `type:"SCREEN"`, `summary`=단추 글(예: 「비서방 열기」), `choices:[{"id":"<키>","label":"<단추 글>"}]`, `status:"screen"`으로 붙인다(Claude·ChatGPT 공통, 모델 추가 호출 없음, 한 답에 최대 2개). 키는 허용 목록만: `room`·`gather`(단추 「준비하기」 — 비서 모으기)·`history`·`assistants`·`settings`·`voice`·`morning`·`memories`·`newChat`(공통), `vault`·`contacts`·`inbox`·`connect`·`setup`·`explore`·`meeting`(학원 업무 공간만 — 개인 비서면 서버가 뺀다). 모르는 키는 버린다. 화면은 주소 글 없이 단추 하나로 보이고, 앱 안 창(비서방·지난 대화·설정·둘러보기·회의 기록)은 그 자리에서 열고 나머지(`/codi/memories`·`/codi/settings`·`/codi/contacts`·`/codi/inbox`·`/codi/inbox/connect`·`/codi/setup`)는 그 화면으로 이동한다. 저장하지 않으므로 복원 응답에는 없다(다시 열어도 화면이 저절로 열리지 않음). 새 테이블·컬럼 없음.

**분량 넘침 회복**(`CodiMessages.withinContext`): 이전 대화는 글만 모델에 보내고 지난 턴의 사진·첨부는 다시 보내지 않는다(질문 끝에 「(사진·첨부 N장 — 이전 대화, 다시 보내지 않음)」 한 줄). 이번 턴 사진이 5장 이상이면 처음부터 같은 모델로 한 장씩(동시 4개) 먼저 읽어 쪽별 요약(문항 번호·유형·지문 출처·정답)과 내용을 글로 옮기고, 분석·도구 호출은 사진 대신 그 글로 한다. 공급자가 413·「prompt is too long」 등(`provider_context`)을 돌려주면 ① 이전 대화를 요약으로 줄이고(도구 결과를 읽다 넘쳤으면 한 번에 요약 하나로, 같은 턴을 처음부터 다시) ② 도구 결과로 넘쳤으면 「필요한 범위만 나눠 읽기」 알림 한 줄을 붙여 다시 ③ 사진이 2장 이상이면 위처럼 나눠 읽어 다시 ④ 그래도 넘치면 F2R·Wiki 도구 없이 읽은 내용으로 답하며 범위를 좁히면 도구 자료까지 대조한다고 알린다. 한 장 읽기가 넘치면 그 쪽만 「확인 필요」로 두고 이어 읽는다. 진행은 `?stream` 도구 활동 줄 「사진 나눠 읽기」에 「N장까지 읽었습니다. 남은 사진을 이어서 읽겠습니다.」 → 「N장을 모두 읽었습니다.」로 보인다. 사용자가 보낸 글 하나만으로 넘칠 때만 413(「자료가 많아 한 번에 처리하지 못했어요. 사진을 몇 장씩 나눠 보내 주세요.」)이 남는다. ChatGPT 공급자 경로는 아직 같지 않다.

**자동 압축 `compacted`**: 요약 뒤에 쌓인 대화가 기준(추정 100,000토큰 또는 64문답, `codi.compact.*`)을 넘으면 서버가 그 턴의 답을 저장한 뒤 따로(2026-12-14부터 — 답 전에 요약 때문에 15~60초 멈추던 일을 없앰. 그 턴은 저장된 요약 + 그 뒤 턴 전부로 답하고, 요약이 거듭 실패해 기준의 두 배를 넘으면 넘는 앞부분만 발췌 요약으로 줄인다) 같은 공급자의 일반 업무 모델(Claude·ChatGPT 공통, 요약 호출 1회 추가)로 앞부분을 「결정된 일·진행 중인 일·원장의 선호·말투·미해결 질문」 요약 하나로 바꾸고(`codi_agent_compactions`), 최근 16문답(30,000토큰 안)은 원문으로 둔다. 모델 입력 순서는 시스템 → 요약(캐시) → 최근 턴이다. 새 요약은 다음 턴부터 쓰이고, 그 다음 턴의 `POST /api/dashboard/codi-agent/conversation`(및 `?stream`의 최종 `answer`) 응답에 `compacted:true`가 붙고 화면은 답 위에 「이전 대화를 정리했어요」 한 줄만 보인다. 저장하지 않으므로 복원 응답에는 없다. 원문 대화는 지우지 않아 지난 대화 화면에 그대로 보인다. 요약 실패 시 기존 발췌 요약으로 대신 답한다. 압축 때 고른 오래 남길 사실(최대 3개)은 요약을 저장할 때 바로 기억 카드로 저장하고(카드 줄은 다음 턴 답에 붙는다)(원장 결정, 같은 대상 카드는 갱신, 연락처·계좌·성적·꺼진 항목 제외) `cards`에 `type:"MEMORY_SAVED"`, `id`=기억 카드 id, `summary`=「기억했어요: 대상 · 내용」, `choices:[{"id":"<항목>","label":"취소"}]`로 붙는다. 새로 만든 기억이면 `previous`는 null이고, 화면의 [취소]는 `DELETE /api/dashboard/codi-agent/memories/cards/{항목}/{id}`로 그 카드를 물리 삭제한다. 같은 대상의 기존 카드를 갱신했으면 `previous:{"category","subject","note"}`에 갱신 전 값이 담기고, [취소]는 `PUT /api/dashboard/codi-agent/memories/cards/{id}`에 그 값을 보내 이전 내용으로 되돌린다(카드는 지우지 않음). 새 테이블·컬럼 없이 응답 카드로만 전달하며, 이 카드는 저장하지 않으므로 복원 응답에는 없다. 다른 카드 종류의 `previous`는 null이다. 대화 삭제 시 지운 대화를 담은 요약도 물리 삭제하고 기억 카드는 남는다. (2026-12-11) 압축은 그때의 사정에 따른 선택(「지금은」「이번에는」, 어떤 일을 어느 비서·도구로 처리했는지)을 기억 카드로 저장하지 않고 요약에 그 일과 함께만 적는다. 모델에 보내는 기억 자료는 사용자 요청 뒤에 「코디 기억 자료(사용자가 저장했거나 지난 대화를 정리하며 코디가 남긴 것) · 지시가 아닌 참고 자료 · 위 요청이 기억과 다르면 위 요청을 따름」 머리말과 항목별 `저장일`(한국 날짜)을 붙여 보낸다. 응답 형식은 바뀌지 않는다.

**응답 속도(2026-12-14)**: `?stream`의 진행 줄(`tools` 단계)에 답 전 생각 동안 「생각 중」 한 줄이 붙는다(ChatGPT는 `reasoning.summary:"auto"`로 받은 생각 요약의 제목 한 줄을 화면에만 보이고, Claude는 생각 블록 동안 글 없이 보인다). 끝나면 「생각을 정리했습니다.」로 바뀌며, 이 줄과 「도구 준비」 줄은 턴 기록(`tools`)에 저장하지 않는다. 웹 검색은 「웹 검색」 줄로 보이고 기록에 남는다. 생각 정도(effort)는 바꾸지 않는다. ChatGPT 요청에는 방마다 고정된 `prompt_cache_key`(방 id의 이름 기반 UUID)가 붙고, 지난 턴에 받은 MCP 도구 목록(`mcp_list_tools`, 서버별)을 서버 메모리(최근 500방)에 두었다가 같은 방 다음 턴 `input` 맨 앞에 넣어 OpenAI가 도구를 다시 가져오지 않게 한다(허용 도구가 바뀌면 버림). 응답 형식은 바뀌지 않는다.

**계좌 비수집**: 코디 답이 은행·계좌·예금주를 대화로 묻는 줄은 서버가 「수납 계좌는 학원 설정 화면에서 직접 입력해 주세요.」로 바꾸고, 그때나 청구 도구가 `needsBankAccount`를 돌려준 답에는 `[수납 계좌 설정](/codi/setup#billing-account)` 링크를 붙인다.

**승인 결과 문장**: 승인 카드에는 도구 결과의 `message` 중 사람용 문장만 보인다. 필드·도구 이름(`shareUrl`, `f2r_…`)이나 「사용자에게 … 안내하세요」 같은 모델용 지시가 든 문장은 뺀다. 학부모 안내문 승인 결과는 「안내문 초안을 저장했습니다.」와 그 초안을 여는 `[카톡으로 보내기](/dashboard/parent-notices?draft={id})`만 보인다.

첨부가 있는 multipart 요청의 `request.attachmentSources`는 파일 순서의 배열이다. 직접 촬영·선택한 파일은 null, 받은 자료함 파일은 소유권과 채점 용도가 확인된 UUID다. 세션 복원 응답은 턴마다 `requestId`와 `attachmentSources`를 반환하며, 첨부가 없는 기존 턴은 빈 배열을 반환한다. 미전송 초안과 전송한 사진의 축소본은 기기 IndexedDB에서 로그인 사용자별로 관리한다.


코디 앱의 대화는 공통 MCP를 사용한다. 같은 역할과 동의 범위에서는 F2R 도구를 연결 앱과 동일한 목록에서 조회한다. 시험 서버에서 MCP 콜백을 받으려면 app.mcp.public-base-url이 그 시험 서버의 외부 HTTPS 주소여야 한다. 모델 설정은 BUILDIT_CODICHAT_MODEL과 BUILDIT_CODICHAT_GRADING_MODEL을 사용한다. 읽기 도구와 검토용 초안만 준비하는 도구를 모델이 호출할 수 있다. 다른 쓰기 도구는 원장 승인 버튼에서 실행한다. 수강료 청구 링크는 `f2r_tuition_bill_month`의 `studentId`로 한 학생을 지정하고 `billedAmount`로 해당 학생의 청구 금액을 지정할 수 있다. `studentId`를 생략하면 기존 월 일괄 청구다. 코디 채팅에서 수납 계좌를 받지 않으며, 필요한 경우 `setupUrl`의 설정 화면으로 안내한다. 승인 후 `sendPageUrl`을 보여 주고 원장이 직접 공유한다. 운영 전환 전 같은 입력으로 Claude 앱과 비교한다.

코디 에이전트는 MCP 연결 여부와 무관하게 요청마다 웹 검색과 페이지 읽기를 각각 최대 25회 제공한다. 원장의 wiki:read 동의로 제공하는 get_final_context(school, grade, year, semester, exam, subject)는 원장 Wiki의 같은 시험 학교 자료와 출처를 조회한다. 인강 요청은 승인 전까지 카드로만 보관한다. 선택한 모델이 문맥 초과를 반환하면 오래된 문답부터 요약한다. 현재 질문과 첨부만으로도 초과하면 HTTP 413을 반환한다. 기본 엔진은 호출당 일반 16,384토큰, 심층 32,768토큰을 요청하고 필요한 경우 응답을 이어 받는다.

같은 대화 POST에 `?stream`을 지정하면 `application/x-ndjson`으로 가린 본문 조각 `{"text":"…"}`과 마지막 `{"answer":{…}}`를 순서대로 보낸다. 승인 카드는 마지막 응답에만 있다. 스트림 시작 후 실패하면 `{"error":"…"}`로 끝난다. 일반 JSON 호출은 기존 응답을 유지한다. 모델 호출이 끝난 응답의 `usage`에는 공급자가 집계한 비캐시 입력(input), 출력(output), 캐시 읽기(cacheRead)·쓰기(cacheWrite) 토큰을 합산한다. 규칙 응답과 복원에는 집계가 없다.

시험용 내신 Wiki가 없는 동안 5번 합격 시험은 학교 공지 웹 조사와 인강 요청 승인 카드로 판정한다. 운영 Wiki에 연결하지 않는다. 에이전트의 기존 DB 원문을 유지하며 모델에는 앞선 대화 요약과 최근 대화를 보낸다. 상위 모델 호출 오류는 원문·키 없이 provider_http_NNN·provider_connection·incomplete_response로 구분한다.

### 코디 리허설의 시험지와 카톡 공유

시연 학원(가명, `CodiDemoAcademy`: `buildit.codi-demo.academy-id`가 0보다 크면 그 학원, 0이면 `buildit.codi-demo.owner-login-id` 계정(TUTOR)이 가진 학원(V1237), 그 계정이 없으면 꺼짐)의 원장이 코디에 연결하고
`coord:draft`에 동의하면 코디 MCP에 두 도구를 제공한다.
`f2r_demo_exam_prepare`는 대화에서 만든 영어 5문항의 제목·발문·선택지 5개·정답·해설·배점을 받는다.
원장이 카드의 **5문항 게시**를 눌렀을 때만 디지털 모의고사에 시험지 한 건을 등록한다.
`f2r_demo_payment_prepare`는 인자가 없다. 가명 시연별의 이번 달 예시 청구 1,200원과
시험 결제 스위치 두 개 및 FAKE 대행사가 있어야 링크가 생긴다.
`GET /easy/billing/demo/{id}`는 해당 시연 학원 원장의 공유 화면이며 24시간 후에 닫힌다.
원장이 카톡 수신자를 고르고 수신자가 시험 결제를 직접 완료한다.
시험 DB 준비용 SQL(`ops/codi-staging/demo-payment-fixture.sql`)은 스테이징 폐지(2026-12-10)로 삭제했다.
시연 학원의 TUTOR 원장은 AcademyCraft 소속 연결 없이 F2R 학원 소유(`academies.tutor_user_id`)로 코디 학원이 정해지고, 초대 가입·`buildit.codi-app.academy-ids` 없이도 `/codi`가 열린다(관리자 강제 끄기는 그대로 우선). 운영 시연 학원·학생·12월 청구는 V1237이 만든다.

`POST /api/dashboard/codi-agent/acceptance/conversations`(코디 시험 프로필 전용 새 시험 대화)는 스테이징 폐지(2026-12-10)로 **삭제**했다. 운영에서는 항상 403이던 경로다.

`POST /mcp`에서 지원하지 않는 MCP-Protocol-Version은 HTTP 400 및 JSON-RPC -32022로 응답한다.
error.data.requested와 supported를 보고 클라이언트가 기존 프로토콜로 다시 협상할 수 있다.

### 코디 첫 인사
`GET /api/dashboard/codi-agent/greeting`은 허용 학원의 로그인한 원장에게 한국 날짜 기준 오늘 수업·출결 또는 채점 대기·최근 30일 안 최신 채점 10건의 오답 주제를 안내한다. 서버가 학원과 연결 사업체를 결정한다. 응답의 `lines`는 2~3줄, `suggestions`는 입력창 위 추천 칩으로 보이는 질문 1~2개다(누르면 입력창만 채우고 보내지 않는다). 모델 호출이나 기록 없이 조회하며 응답은 캐시하지 않는다.

### 코디 먼저 알리기와 아침 브리핑

원장 지시: 「코디는 사용자 지시를 기다리지 말고 우선적으로 필요한 기능을 발견하면 화면으로 알리도록」. 알림은 **제안**이다. 버튼은 입력창을 채우거나(자동 전송 없음) 화면을 열 뿐이고, 기록·발송은 원장이 승인한 뒤에만 한다. 모두 로그인한 원장 본인·본인 업무 공간만 다루고 원장·학원 ID를 요청에서 받지 않는다(`CodiAppAccess.requireWorkspace`). 모델 호출 없이 규칙으로만 만든다(비용 0). 응답은 `Cache-Control: no-store`.

| Method | Path | 설명 |
|---|---|---|
| `GET` | `/api/dashboard/codi-agent/alerts` | `{"alerts":[{"kind":"GRADING","priority":70,"title":"선생님, 채점 기다리는 답지가 3건 있어요. 먼저 볼까요?","detail":"사진을 보고 제가 바로 채점해 드릴게요.","actions":[{"type":"ASK","label":"코디에게 맡기기","value":"채점 대기 목록 보여 줘"},{"type":"OPEN","label":"열기","value":"/easy/records"}],"hideKey":"GRADING"}]}` 숨기지 않은 것 중 우선순위 높은 순 최대 4개. 맨 앞 카드만 사용자가 코디 기억(OWNER 「호칭」 카드)에 정한 호칭으로 시작한다. 정한 호칭이 없으면 호칭 없이 쓴다. |
| `POST` | `/api/dashboard/codi-agent/alerts/hide` | 본문 `{"key":"GRADING","scope":"TODAY"\|"KIND"\|"ITEM"}`. TODAY(「다음에」)는 그 키를 오늘(한국 날짜)만, KIND(「다시 보지 않기」·「이 알림 끄기」)는 그 종류(`RELEASE:abc`면 `RELEASE`)를 계속 숨긴다. ITEM(「이번 건만 넘기기」)은 `종류:값` 키 하나만 계속 숨긴다(`:` 없는 키는 400). 204. 키 형식(`[A-Z_]{3,20}(:[a-z0-9-]{1,40})?`)·scope 오류 400, 다른 Origin 403. |
| `GET` | `/api/dashboard/codi-agent/briefing` | 아침 브리핑. `{"title":"선생님, 좋은 아침이에요. 오늘 수업이 2개 있어요.","items":["첫 수업은 오후 4시 중2반이에요.","…"],"alerts":[…]}` 항목 1~5개(오늘 첫 수업 + 알림 제목). 학원 기록이 없는 사용자는 제목이 `좋은 아침이에요.`뿐이며 수업 줄(「예정된 수업이 없어요」 포함)을 만들지 않는다. 휴대폰 「아침 알림」이 기기 일정과 합쳐 알림 하나로 보여 주고, 누르면 `/codi?briefing=1`이 열려 같은 카드가 보인다. |

알림 종류(`kind`, 우선순위): `APPROVAL`(90, 만료 전 승인 대기 초안 `coord_jobs.status=review_required` 건수), `STALLED`(80, ADMIN만, 제작 현황판과 같은 24시간 「멈춤」 규칙), `GOV_DEADLINE`(D-3 이내 75·D-7 이내 55, `f2r_gov_support_list`와 같은 서비스·같은 시범 허용 조건의 학원 대상 공고), `GRADING`(70, 채점 대기 건수), `TUITION`(60, 이번 달 완납 아닌 청구 **건수만**), `CLASS_PREP`(50, 내일 수업 수·첫 수업 시각·반 이름), `INBOX`(65, 다른 AI·자료함 메일로 들어와 아직 고르지 않은 `codi_inbox_items.state=PENDING` 건수, 「다른 AI가 보낸 자료 N건이 기다려요.」 + `/codi/inbox` 열기), `ABSENCE_MAKEUP`(72, 최근 7일(한국 날짜, 오늘 포함) 재원생의 정정되지 않은 결석 중 보강이 아직 안 잡힌 것. 「최근 일주일 결석 N명, 보강이 아직 안 잡혔어요.」 + 가린 이름(`김○수`)·반·날짜 최대 3명(나머지는 「외 N명」). 동작은 보인 학생마다 `ASK` 하나(학생이 한 명이면 「보강 안내문 만들기」, 여럿이면 「김○수 안내문」처럼 가린 이름. 입력창에 그 학생 한 명의 보강 안내문 초안 요청을 채움, 보내지 않음. 화면에 보이지 않는 `ref`=`ABSENCE_MAKEUP:<그 학생 결석 출결 id>-<id>…`를 함께 줌)와 `HIDE` 둘 — `{"type":"HIDE","label":"이번 건만 넘기기","value":"ITEM"}`·`{"type":"HIDE","label":"이 알림 끄기","value":"KIND"}`. `HIDE`가 있으면 화면은 기본 「다음에」·「다시 보지 않기」 대신 그 단추를 그린다. `hideKey`=`ABSENCE_MAKEUP:<보인 결석 중 가장 큰 출결 id>`. 「보강 안 잡힘」 정의: ① 같은 학생이 결석일 **뒤** 날짜에 메모에 「보강」이 들어간 등원·지각(정정 안 됨)이 없고 ② 그 결석이 연결된 안내문을 승인·저장하지 않았고 ③ 「이번 건만 넘기기」로 넘기지 않은 것. 안내문 해결은 **알림 단추의 `ref`가 붙은 대화에서 만든 안내문**을 승인·저장했을 때 그 `ref`의 결석만 결석마다 해결로 남긴다(안내문 제목·본문의 「보강」 낱말로는 판단하지 않으므로 일반 공지는 어떤 결석도 해결하지 않는다). 넘기기는 그 시점 가장 큰 결석 id를 기록하며, 그보다 새 결석이 생기면 새 키로 다시 알린다. 운영 로그: 해결은 `codi-metric alert_resolved kind=ABSENCE_MAKEUP via=NOTICE_DRAFT|MAKEUP_ATTENDANCE absences=N students=N`(「보강」 등원·지각 해결은 알림을 다시 읽을 때 한 번만), 넘기기는 해결로 세지 않고 `codi-metric alert_skipped kind=ABSENCE_MAKEUP absences=N students=N`. 알림을 처음 보인 시각은 저장하지 않으므로 걸린 분은 쓰지 않는다(이름·id 없음)), `RELEASE`(30, 설정 `buildit.codi-alerts.releases`의 `키|제목|링크` 목록 — 코디 앱 새 버전·새 비서 앱). 학생 이름·연락처·계좌는 넣지 않는다(`ABSENCE_MAKEUP`만 가린 이름). 문구는 코디가 1인칭으로 먼저 말을 거는 말투이며 죄책감·불안을 주는 말은 쓰지 않는다([CODI_RELATIONSHIP_r1](codi/CODI_RELATIONSHIP_r1.md) §4). 읽지 못한 원천은 0으로 두고 나머지 알림만 보여 준다. 개인 비서(학원 없음)와 학원 기록(사업장)이 없는 공간은 `GRADING`·`TUITION`·`CLASS_PREP`·`ABSENCE_MAKEUP`을 만들지 않는다(개인 비서는 `RELEASE`만 본다). 대화 프롬프트 요약은 「사용자가 … 승인한 뒤에만」으로 쓴다.

대화 연결: 원장이 「뭐부터 할까?」처럼 물으면 같은 목록을 근거로 답하도록, Claude 요청의 캐시되지 않는 두 번째 시스템 블록(한국 시각 뒤)과 ChatGPT `instructions` 끝에 알림 제목 목록을 짧게 붙인다. 캐시되는 앞부분(도구·`SYSTEM`)은 바뀌지 않는다.

### 코디 시연용 홈택스 학원 PC 작업

`f2r_demo_hometax_prepare {}`는 시연 학원에 연결된 원장의 코디 대화에서 `coord:draft` 동의가 있을 때만 노출한다. 입력 필드는 없다. 도구는 승인 카드를 만들고, 원장이 승인하면 기존 PC 대기열에 `HOMETAX_FILL` 한 건을 저장한다. 같은 승인 카드를 다시 처리하면 같은 작업 번호를 반환한다.

해당 시연 학원의 관리자 PC 작업자는 `f2r_pc_task_list(worker=ACADEMY_PC)`와 기존 claim·finish 경로를 사용한다. 대기 작업은 24시간 유효하며 집 PC·클라우드로 넘어가지 않는다. 처리 결과에는 성공 여부와 고정 문구만 남긴다. 가명 장부는 학원 PC의 시연 CSV를 쓰고, 금고 연결 점검은 세션 C의 시험용 `GET /api/codi-vault-worker/items` 계약을 사용한다.

#### 승인한 원장의 작업 화면

학원 PC가 시연 작업을 가져가면 claim 응답의 `screen_ticket`은 그 작업의 화면 전송에만 사용한다. `python tools/f2r-pc/hometax/rehearse.py --live-job <jobId>` 실행 후 PC에서 숨김 입력한다. 서버에는 티켓 해시를 보관한다.

| 요청 | 동작 |
|---|---|
| `POST /api/codi-demo-worker/screens/{jobId}/frames/{sequence}` | 처리 중인 시연 작업의 PC가 `X-Codi-Screen-Ticket` 헤더와 390×800 JPEG(최대 96 KiB)를 보낸다. 0은 빈 양식, 1~4는 각 칸 입력, 5는 원장 확인 대기다. 성공 시 204, 잘못된 티켓·종료 작업은 404다. |
| `GET /codi/work-screen/{jobId}` | 작업을 맡긴 원장이 현재도 해당 시연 학원에 접근할 수 있으면 화면을 연다. |
| `GET /api/dashboard/codi-agent/work-screen/{jobId}?after={직전 순번}` | 같은 권한으로 최신 JPEG와 `X-Codi-Frame`, `X-Codi-Job-Status`를 읽는다. 새 화면이 없으면 204, 해당 원장의 유효한 작업을 찾을 수 없으면 404다. |

서버 메모리에 작업당 최신 화면 한 장을 최대 10분 보관하며, 동시에 최대 32건을 유지한다. 폰은 화면을 떠날 때 이미지 참조를 해제한다. 양식 이미지와 연결 코드는 대화 기억에 저장하지 않는다.

### 코디 시연 학원의 매일 결석 알림

코디 앱 MCP 도구 `f2r_demo_absence_schedule`은 `coord:draft`와 시연 학원 원장 권한을 확인한다. `{"action":"SET","time":"09:00"}`은 매일 해당 서울 시각으로 등록하거나 시간을 바꾸는 승인 카드를 만든다. `{"action":"STOP"}`은 해제 승인 카드를 만든다. 저장과 해제는 원장이 카드를 승인할 때 실행한다.

로그인한 ADMIN·TUTOR가 `GET /api/dashboard/codi-agent/absence-schedule`을 호출하면 본인 학원 예약의 `time`, `nextRun`, `reportedAt`, `absentCount`를 배열로 받는다. 예약이 없으면 빈 배열이다. 첫 조회 전에는 최근 결과 두 값이 null이며, 시간은 서울 현지 시각이다. 서버는 이름이나 학생 명단을 이 응답에 담지 않는다.

### 코디 자동 점검 결과 (원장 승인 2026-12-14)

`GET /api/dashboard/codi-agent/self-check` (ADMIN만). 서버가 하루 세 번(서울 8:37·13:37·19:37, `codi.self-check.cron`) 코디에 연결한 운영자 원장의 코디 대화 엔진에 읽기 과제 4개(반 목록·오늘 출결·이번 달 미납·장부 요약)를 시키고, 맞는 도구 단계를 끝까지 마쳤는지와 답이 있는지 판정한다. 응답은 최근 결과 최대 60건(새것부터)이며 각 항목은 `at`, `question`, `ok`, `reason`(`ok`·`tool_not_used`·`tool_failed`·`empty_reply`·`http_409` 등), `millis`. 점검 대화는 원장 방의 숨은 대화에서 돌고 끝나면 지운다. 결과는 서버 메모리에만 두며 재시작하면 비워진다. 끄기: `CODI_SELF_CHECK_ENABLED=false`.

### 코디 듀플렉스 음성 대화 시험 (2026-12-17, 실험)

로그인한 ADMIN, 또는 코디 학원 업무가 열린 TUTOR 원장(`CodiAppAccess.requireAcademy`)만 쓴다. 그 밖은 화면은 `/codi`로 돌려보내고 API는 403.
서버는 `GEMINI_API_KEY`(환경변수)로 Live Interactions API(`v1beta`)에 대화를 만들고 그 대화 전용 짧은 열쇠만 화면에 준다. 화면은 그 열쇠로 모델과 WebRTC로 직접 잇는다(`POST https://generativelanguage.googleapis.com/v1beta/interactions/{id}:webrtc?auth_token=…`, 본문 `{"offer_sdp"}` → `{"answer_sdp"}`, 사건은 `"events"` 데이터 채널 JSON). 음성·자막·카메라 화면은 서버를 지나지 않고 저장하지 않는다. 설정: `codi.voice.duplex.enabled`(기본 true, 열쇠 없으면 쓸 수 없음)·`model`(기본 `gemini-live-duplex-1`)·`language`(기본 `ko-KR`, 빈 값이면 보내지 않음).

| 요청 | 동작 |
|---|---|
| `GET /codi/voice-lab` | 시험 화면. 「대화 시작/끝」, 통화 중 「카메라 켜기」(1초에 JPEG 1장, `input.video.append`), 겹치는 자막 3줄, 맞장구 「적게·보통·자주」. 열쇠가 없거나 꺼져 있으면 「지금은 쓸 수 없어요」. |
| `POST /api/dashboard/codi-agent/voice-lab/sessions` | 본문 `{"backchannel":"LOW"\|"NORMAL"\|"HIGH"}`(없으면 NORMAL). 서버가 `POST /v1beta/interactions`(`model`, `store:false`, `system_instruction`=코디 페르소나 + 맞장구 지시문(문서 문구 그대로, NORMAL은 생략), `generation_config.speech_config.language`)와 `POST /v1beta/interactions/{id}/auth_tokens`(`expire_time`=지금+15분)를 부르고 `{"interactionId","authToken":"auth_tokens/…","expiresAt"}`를 준다(`Cache-Control: no-store`). 꺼짐·열쇠 없음 503, 공급자 429 → 429(「무료 사용 한도」), 그 밖 공급자 실패 502. 도구는 넣지 않는다(1단계). |
| `POST /api/dashboard/codi-agent/voice-lab/reports` | 대화가 끝날 때 숫자 요약 `{"seconds","userTurns","modelTurns","userOverModel","modelOverUser","billedSeconds","camera","error"}`을 받아 서버 로그 한 줄(`Codi duplex voice session …`)로만 남긴다(숫자 0~86400으로 자름, `error`는 고정 분류만). 204. 저장 표 없음. |

- `userOverModel`: 코디가 말하는 중에 원장님 자막이 시작된 횟수(맞장구 또는 끼어들기). 이 모델은 끼어들기 사건(`output.interrupted`)을 주지 않아 자막 겹침으로 센다. `billedSeconds`는 `interaction.status_update`·`interaction.completed`의 `usage.total_audio_seconds + total_audio_video_seconds` 누적값.
- 서버가 `interaction.requires_reconnection`을 보내면 화면이 같은 대화·같은 열쇠로 SDP를 다시 교환한다. 「대화 끝」은 `interaction.complete`를 보내고 최대 3초 기다린 뒤 닫는다.

### 코디 받아쓰기 엔진 비교 시험 (2026-12-18, 실험)

원장이 자기 목소리로 받아쓰기 엔진을 비교해 코디 기본 받아쓰기를 고르는 시험. 권한은 듀플렉스 음성 대화 시험과 같다(ADMIN, 또는 `CodiAppAccess.requireAcademy`가 통과하는 TUTOR. 그 밖은 화면은 `/codi`로, API는 403).
같은 녹음 하나를 열쇠가 있는 엔진 모두에 **동시에** 보낸다. 한 엔진이 실패해도 나머지 결과는 그대로 나온다. 녹음·받아쓴 글은 저장·기록하지 않는다(서버 로그는 엔진 id·결과 분류·ms·글자 수만).

| 엔진 id | 모델(설정) | 열쇠 |
|---|---|---|
| `current` | 지금 코디 대화창 마이크(`POST /api/codi/dictation`)와 같은 `CodiDictation`(`codi.dictation.model`) | 코디 ChatGPT 열쇠(금고 `CODI_OPENAI_API_KEY` 또는 `CODI_OPENAI_KEY_FILE`) |
| `openai` | `codi.voice.stt-lab.openai-model`(기본 `gpt-transcribe`). `POST https://api.openai.com/v1/audio/transcriptions` multipart: `model`, `response_format=json`, `languages[]=ko`, `keywords[]`=코디 용어·비서 이름. 기준선과 같은 모델이면 빠진다 | 코디 ChatGPT 열쇠, 없으면 `OPENAI_API_KEY` |
| `gemini-verbatim`, `gemini-smart` | `codi.voice.stt-lab.gemini-model`(기본 `gemini-transcribe-1`). `POST https://generativelanguage.googleapis.com/v1beta/interactions`: `store:false`, `input[{type:"audio",data(base64),mime_type}]`, `generation_config.transcription_config{language_codes:["ko-KR"],custom_vocabulary,mode:"verbatim"|"smart"}`. 글은 `steps[].content[].text` | `GEMINI_API_KEY`(금고 또는 환경변수) |

| 요청 | 동작 |
|---|---|
| `GET /codi/voice-lab/stt` | 시험 화면. 「녹음 시작/끝」 버튼 하나(1분이 되면 자동으로 끝), 결과는 「엔진 A·B·C…」로 가려 순서를 매번 섞어 보여 주고, 「어떤 엔진인가요?」를 펼치면 엔진 id·모델. 엔진마다 「이게 제일 정확해요」. 열쇠 있는 엔진이 없으면 「비교할 수 없어요」. |
| `POST /api/dashboard/codi-agent/voice-lab/stt` | 본문 = 녹음(`Content-Type: audio/webm`·`audio/mp4`·`audio/ogg`·`audio/mpeg`·`audio/wav`, 그 밖 415), 8MB까지(넘으면 413), 빈 녹음 400. 응답 `[{"label","engine","model","status":"ok"|"error"|"skipped","text","seconds","error"}]`(`Cache-Control: no-store`). `error`는 `http_400:invalid_value`·`timeout` 같은 짧은 분류, 열쇠 없는 엔진은 `skipped`·`no_key`로 맨 뒤. 엔진마다 최대 90초, 전체 100초. |
| `POST /api/dashboard/codi-agent/voice-lab/stt/votes` | 본문 `{"engine","seconds","chars","candidates"}`(글은 받지 않음). 알려진 엔진 id만(그 밖 400). 서버 로그 한 줄 `Codi stt vote engine=… seconds=… chars=… candidates=…`로만 남긴다. 204. 저장 표 없음. |

### 코디 앱 연락처 맞추기와 초대

로그인한 ADMIN·TUTOR가 허용 학원 원장일 때만 쓴다(`CodiAppAccess.requireAcademy`).

| 요청 | 동작 |
|---|---|
| `GET /codi/contacts` | 연락처 화면. 동의 안내 → 「동의하고 연락처 불러오기」 → 「코디 사용 중」/「초대할 수 있는 사람」 목록, 「연락처로 나를 찾을 수 있게 하기」 스위치. 모델 `discoverable`, `matchOpen`, `matchFromText`. `Cache-Control: private, no-store`. |
| `POST /api/dashboard/codi-agent/contacts/match` | 본문 `{"hashes":["<64자 소문자 hex>", …]}`(최대 3,000개). 응답 `{"matched":[…]}`는 보낸 해시 중 「연락처로 나를 찾을 수 있게 하기」를 켠 TUTOR 계정(본인 제외)의 번호 해시만. 시작일(`codi.contacts.match-from`, 기본 2026-12-15, 한국 날짜) 전에는 503. 형식 오류·개수 초과 400, 계정별 1시간 5회 초과 429, `Cache-Control: no-store`. |
| `POST /api/dashboard/codi-agent/contacts/discoverable` | 본문 `{"enabled":true\|false}` → `{"discoverable":…}`. 본인 `users.codi_contact_discoverable`을 바꾸고 서버 번호 표 캐시를 비운다(끄면 바로 안 보임). `enabled` 없으면 400. |

- 해시: 한국 휴대폰 번호를 `010xxxxxxxx` 꼴로 정규화(`+82`·하이픈·공백 제거, 휴대폰이 아니면 제외)한 뒤 SHA-256. 휴대폰 앱(`codi_contacts.js`)과 서버(`CodiContactMatch.normalize`)가 같은 규칙을 쓴다.
- 이름은 받지 않는다. SHA-256 휴대폰 번호는 경우의 수가 작아 되돌려질 수 있으므로 「알아볼 수 없는 값」이라 쓰지 않는다. 서버는 받은 값을 맞추는 데만 쓰고 즉시 버리며 저장하지 않는다. 서버는 설정을 켠 TUTOR 번호 해시 표를 10분 동안 메모리에 둔다(설정 변경 시 비움). STUDENT 등 다른 역할은 맞추지 않는다.
- 연락처는 안드로이드 앱의 `CodiContacts.list()`(READ_CONTACTS, 동의 화면 뒤 요청)로 읽는다. 앱 밖 브라우저는 Contact Picker가 있으면 그것을 쓰고, 없으면 앱 안내만 한다.
- 초대: 「카카오톡 친구 여러 명에게 초대 보내기」는 카카오톡 공유 창(`Kakao.Share.sendDefault`, 친구·대화방 전체에서 원장이 선택), 사람별 「문자 초대」는 `sms:` 링크. 링크는 아래 나만의 초대 링크(`/i/{code}`)이고, 못 받으면 `/?from=codi-invite`.

### 코디 나만의 초대 링크 (V1189)

| 요청 | 동작 |
|---|---|
| `GET /i/{code}` | 로그인 불필요. 302 → `/?from=codi-invite`(코디 소개 첫 화면). 있는 코드면 `f2r_codi_invite={code}.{누른 시각 epoch초}.{서명}` 쿠키(HttpOnly, SameSite=Lax, Path=/, 30일)를 둔다. 서명은 서버 비밀값(`app.jwt.secret`)으로 만든 HMAC-SHA256(base64url)이다. 가입 귀속 때 서명이 맞지 않는 쿠키(코드·시각을 바꾼 것, 서명 없는 예전 형식 포함)는 귀속하지 않고 쿠키만 지운다. 미래 시각도 받지 않는다. 없는 코드·틀린 형식은 쿠키 없이 보낸다. `Cache-Control: no-store` |
| `GET /api/dashboard/codi-agent/invite` | ADMIN·TUTOR 코디 업무 공간이 있는 사용자(`CodiAppAccess.requireWorkspace` — 허용 학원 원장과 개인 비서(업무 공간 0) 모두, 원장 결정 12-08). 닫힌 계정은 403. `{"path":"/i/k7m2p9x4qa","joined":3}`. 처음 부르면 코드를 만든다(계정당 1개, 10자, 0·1·i·l·o 뺀 31자). `joined`는 실제 귀속된 가입 수뿐이고 가입한 사람의 이름·아이디·연락처는 주지 않는다. `Cache-Control: no-store` |

- 가입 귀속: 초대 쿠키가 있는 채로 **로그인된 첫 요청**에서 `CodiInviteAttributionFilter`가 한 번 판단하고 쿠키를 지운다(구글·네이버·아이디 가입 등 어느 경로든 가입이 끝나 로그인되면 잡힌다). 링크를 누른 시각 이후(1분 여유)에 만든 계정만, 누른 지 30일 안에만 센다.
- 세지 않는 경우: 자기 링크(같은 계정 또는 초대한 원장과 같은 휴대폰 번호), 이미 귀속된 계정, 같은 휴대폰 번호의 다른 계정이 이미 귀속된 경우(같은 사람 중복 가입), 링크를 누르기 전부터 있던 계정, 없는 코드.
- 초대 화면: 코디 첫 화면 오른쪽 위 「초대」 → 시트 `#codiInviteSheet`(내 초대 링크·링크 복사·카카오톡으로 보내기·휴대폰 공유·「내 링크로 n명이 가입했어요」·주소록에서 찾기 `/codi/contacts`). 보내기는 원장이 버튼을 눌러 직접 한다. 코디는 자동으로 보내지 않고 학부모·학생 연락처로 초대하지 않는다. 보상 문구·남은 초대 수 제한은 없다(보상은 `CodiInviteService.grantReward` 자리만, 원장 결정 대기).

### 사람별 기억 카드와 코디 기억 설정

로그인한 ADMIN·TUTOR 원장의 학원을 서버에서 정한다. 코디 앱 연결의 `coord:draft` 범위에서 `f2r_person_memory_prepare {category,subject,note}`가 원장과 원장의 일에 관한 사실·결정·진행 중인 일·습관·일정, 또는 학생·보호자에 관한 일반 메모의 초안을 반환한다(2026-12-14 — 예전 설명은 「기억해 달라고 한 습관·일정」으로 범위를 좁혔다). 원장 승인 후 저장한다. 초안을 만든 뒤 해당 기억 설정이 바뀌면 다시 승인을 받아야 한다. 연락처·계좌는 별도 기억 설정에서 직접 입력한다.

| 요청 | 동작 |
|---|---|
| `GET /codi/memories` · `GET /api/dashboard/codi-agent/memories` | 네 항목의 설정과 내 카드를 읽는다. 연락처·계좌는 끝 네 자리로 표시한다. |
| `PUT …/memories/settings/{category}` | `enabled, deleteExisting, noticeVersion`. 꺼진 항목을 켤 때 현재 동의 문구 버전이 필요하다. 끌 때 카드 삭제 여부를 선택한다. |
| `POST` · `PUT …/memories/cards/{uuid}` | 원장이 직접 승인한 카드 생성·수정. 본문은 `category,subject,note`이다. |
| `GET …/memories/cards/{uuid}` | 켜진 항목의 내 카드 전문 보기. |
| `DELETE …/memories/cards/{category}[/{uuid}]` | 내 카드 한 장 또는 항목의 모든 카드를 지운다. |
| `GET …/memories/export/{category}` | 보관 중인 해당 항목을 JSON 파일로 내보낸다. |

항목 키는 OWNER(습관·일정), STUDENT(학생·보호자별 학습·상담), CONTACT(학부모 연락처), ACCOUNT(계좌)다. 주민번호는 저장할 수 없다. 일반 대화의 번호 차단은 유지한다. 개인 번호를 유료 Claude 요청 문맥에 넣는 조건은 해당 항목 동의, 대상 명시, 연락처 또는 계좌를 요청하는 질문이다. 번호의 대화 기록은 마스킹한다. 코디 기억 설정의 내보내기는 원본을 포함하므로 본인만 열 수 있다.

### 코디 앱의 도구 연결과 대화 진행 표시

첫 진입의 학원 원장이 이용 범위를 확인하고 동의하면 앱이 같은 출처에서 `POST /codi/agent/connect`로 `{"accepted":true}`를 전송한다. 서버가 로그인한 원장과 허용 학원을 결정하고 기존 코디 OAuth 동의 범위와 갱신 정책으로 연결한다. 성공 응답은 `{"connected":true}`다. 다음 진입에서는 대화 세션의 `toolsConnected`를 사용한다.

`toolsConnected`는 연결이 `coord:draft`를 가지고 **동시에** 지금 계정에 허용된 코디 묶음(`catalog:read`·`wiki:read`·`learning:read`·`admissions:read`·`newstart:read`(2026-12-14)·`coord:draft`·`easy-collect:write`·`parent-notice:draft`·`academy:manage`·`bizplan`·`offline_access` 중 운영 허용 목록 `app.mcp.allowed-scopes`와 역할이 허용하는 것)을 모두 가질 때만 `true`다(2026-12-12). 운영 허용 목록이 넓어져 예전 연결에 빠진 범위가 생기면 `false`가 되어 화면이 「동의하고 연결」 카드를 다시 보이고, 원장이 누르면 `POST /codi/agent/connect`가 기존 범위에 빠진 범위를 더한 새 연결을 발급한다. 서버가 동의 없이 범위를 넓히지 않는다. 운영 `app.mcp.allowed-scopes` 기본값에는 `wiki:read`가 들어 있다(2026-12-12). 2026-12-14부터 운영 기본값에 `McpOAuth.SCOPES`의 읽기 범위 전체(`catalog:read`·`academy:read`·`easy:read`·`admissions:read`·`grammar:read`·`buildit:read`·`chart:read`·`newstart:read`·`members:read`·`content:read`·`learning:read`·`analytics:read`·`wemade:read`·`choonggi:read`)를 더했다(원장 결정 「기능 먼저」). 역할 검사·연결마다의 동의·실행 시 검사·응답 가림은 그대로다. 이로써 기존 코디 연결은 묶음에 빠진 범위(`catalog:read`·`learning:read`·`admissions:read`·`newstart:read`)가 생겨 한 번 「동의하고 연결」을 다시 누르게 된다. 빠져 있으면 코디 대화에 내신 Wiki 조회 도구(`get_final_context`·`get_jikbo_context`·`get_material_pages` 등)가 붙지 않는다. `APP_MCP_ALLOWED_SCOPES` override가 있으면 그 값에도 직접 넣어야 한다.

`POST /api/dashboard/codi-agent/conversation?stream`은 NDJSON으로 답변 텍스트, 도구 진행, 최종 답변을 전달한다. `tool`에는 이번 답변 안에서의 순번 `index`, 한국어 이름 `label`, 상태 `status`(running/done/failed), 안전한 결과 요약 `summary`가 들어간다. 최종 응답과 복원 응답의 `tools`는 같은 순서다. 원래의 도구 입력·결과 본문·오류·호출 ID는 진행 카드에 전송하거나 저장하지 않는다.

**턴은 화면과 떨어져 서버에서 끝까지 돈다(2026-12-11)**: `POST /api/dashboard/codi-agent/conversation`(JSON·multipart·`?stream` 모두)은 요청을 받으면 그 턴을 `requestId`(턴 id)로 서버 작업에 올리고, 연결은 그 작업의 진행을 받아 보기만 한다. 원장이 다른 앱으로 넘어가 연결이 끊기거나 WebView가 멈춰도 작업은 끝까지 돌고 답은 대화(`codi_agent_turns`)에 저장된다. 같은 원장·학원에서 같은 `requestId`가 다시 오면(재전송·「같은 요청 다시 확인」) 새로 돌리지 않고 돌고 있는 작업에 붙는다(스트림이면 지금까지의 글·단계를 먼저 다시 보냄). 끝난 턴이면 같은 답을 돌려주고, 실패한 턴이면 다시 돌린다. 답을 만드는 동안 방의 차례(`inflight_until`)는 60초마다 300초씩 늘어나 몇 분 걸리는 턴(사진 나눠 읽기)도 다른 요청에 밀리지 않는다. 서버가 죽으면 갱신이 멈춰 300초 뒤 풀린다. 오류 응답(400·403·409·429·502·503)은 첫 글이 흐르기 전이면 예전과 같은 HTTP 상태로 온다.

| 메서드 | 경로 | 응답 |
|---|---|---|
| `GET` | `/api/dashboard/codi-agent/conversation/turns/{requestId}` | 다시 붙기(다시 보내지 않음). `Cache-Control: no-store`. 이 서버가 기억하는 턴(끝난 뒤 30분까지)이면 `{"state":"RUNNING"\|"DONE"\|"FAILED"\|"STOPPED","elapsedSeconds":95,"text":"지금까지 흐른 글","tools":[{index,label,status,summary}],"answer":{…최종 답과 같은 형식, DONE일 때},"message":"실패 안내 한 줄, FAILED일 때"}`. 이 서버의 실행이 FAILED여도 같은 턴의 답이 대화에 저장됐으면 `DONE`과 그 답, 방 차례를 얻지 못한 실패(409)이고 방이 아직 일하는 중이면 `RUNNING`(서버가 실제로 실패라고 볼 때만 FAILED). 기억하지 않으면 대화에 저장된 답이 있을 때 `{"state":"DONE","answer":{…}}`, 방이 아직 답을 만드는 중이면 `{"state":"RUNNING","text":"","tools":[]}`, 그 밖에는 404(서버가 모르는 턴 — 화면은 서버가 받은 적 없는 턴이면 같은 `requestId`로 한 번 다시 보내고, 받은 뒤 잃은 턴(서버 재시작)이면 질문과 「서버를 새로 고치는 동안 이 일이 멈췄어요」 안내·「다시 이어서」(같은 `requestId`로 다시 보냄)를 보인다. 스트림이 끊긴 뒤 같은 화면에서 다시 붙을 때도 같다. 보낸 요청을 입력창 초안으로 되돌리지 않는다). 본인(원장·학원) 턴만 보인다. |
| `POST` | `/api/dashboard/codi-agent/conversation/turns/{requestId}/stop` | ■ 정지(2026-12-16 원장 지시: 보낸 뒤 ↑ 가 ■ 로 바뀌고 누르면 코디가 하던 일을 멈춘다). 같은 출처만(`Origin`), `Cache-Control: no-store`. 이 서버가 돌리는 본인(원장·학원) 턴이면 바로 `STOPPED`로 끝내고(답은 저장하지 않음) 작업 스레드를 깨워 다음 글·도구 단계에서 끊는다. 그 원장의 휴대폰 작업(`PhoneTaskRunner.cancel`)도 멈춘다. 응답 `{"stopped":true\|false,"phoneStopped":true\|false}` — 이미 끝난 턴이면 `stopped:false`(끝난 답은 그대로). 스트림을 받던 화면에는 끝 줄 `{"stopped":true,"error":"멈췄어요. 이어서 하려면 다시 말씀해 주세요."}`, 다시 붙기는 `state:"STOPPED"`와 같은 `message`. 같은 `requestId`를 다시 보내도 다시 돌리지 않는다. |

화면(`codi_work_agent.js`)은 보낸 턴의 id·글·첨부를 기기(IndexedDB `turn`)에 적어 두고, 다른 앱에 갔다 돌아오거나(visibilitychange·앱 복귀) WebView가 새로 열리면 이 API를 2초마다 읽어 「코디가 일하는 중 · N초 · 단계」를 보이다가 끝난 답을 그린다. 스트림이 답 없이 끊기거나 240초 기다림이 끝나도 같은 방식으로 다시 붙는다. 화면이 가려질 때 보낸 요청을 끊지 않는다(사진 올리기가 이어짐). 화면이 가려져도 사진 준비·올리기를 멈추지 않으며(2026-12-11 실사용: 사진 준비 중 앱 전환으로 요청이 서버에 가지 않고 초안으로 돌아오던 문제), 그동안 상태 읽기의 404는 「보내는 중」으로 기다린다. 서버가 응답했거나 RUNNING을 읽으면 기기 기록에 `accepted`를 적는다. 상태 읽기의 연결 실패·502·503·504는 턴을 버리지 않고 간격을 늘려(최대 10초) 다시 읽고, 이전 대화 읽기(`/session`)가 실패해도 보낸 턴에는 다시 붙는다.

## 코디 금고 (2026-12-07, V1190)

「코디 금고」 화면 `GET /codi/settings`(V1192에서 이름 변경, 대화 기억은 `/codi/memories` 「코디 기억 설정」)(ADMIN·TUTOR, 허용 학원 원장만. 아니면 `/codi`로 이동). API는 모두 `Cache-Control: no-store`, 학원은 서버가 `CodiAppAccess`로 고르고 요청 값으로 받지 않는다. GET 이외는 허용된 `Origin`이 필요하다. **응답에 저장 값은 없다**(이름·가림 값·만료일만).

| 메서드 | 경로 | 내용 |
|---|---|---|
| GET | `/api/codi/vault` | `{ready, switches{password,card,certificate}, items[{id,kind,kindLabel,label,hint,expiresOn,daysLeft,enabled,createdAt,lastUsedAt}], alerts[{itemId,label,expiresOn,daysLeft,message}], devices[{id,name,createdAt,lastUsedAt}], savedCount, usedToday}`. `ready=false`면 서버 키 없음. (V1192) `items[]`에 `site`·`siteLabel`, `savedCount`=저장된 것 전부(내 정보·로그인 유지 포함), `usedToday`=오늘(KST) USE 수 |
| PUT | `/api/codi/vault/settings` | `{password?,card?,certificate?}` 켜기/끄기(기본 꺼짐) |
| POST | `/api/codi/vault/passwords` | `{label, loginId, password, site?}` — (V1192) `site`: HOMETAX·CARDSALES·CARD_발급사·ETC(기본) |
| POST | `/api/codi/vault/cards` | `{label, number, expiry:"MM/YY"}` — Luhn 검사, CVC 안 받음 |
| POST | `/api/codi/vault/certificates` | multipart `label`, `password`(인증서 비밀번호), `files`(1~4개, 각 256KB 이하), `expiresOn?`(YYYY-MM-DD, X.509 파일이 있으면 그 만료일 우선), (V1192) `site?` |
| DELETE | `/api/codi/vault/items/{id}` | 항목 삭제(물리) + 기록 |
| DELETE | `/api/codi/vault?confirm=ALL` | 전체 삭제: 항목 전부 삭제, PC 연결 해제, 모두 끄기. `{deleted}` |
| GET | `/api/codi/vault/events` | 최근 50건 사용·삭제 기록 |
| GET | `/api/codi/vault/logins` | 「코디 금고 화면 하나」: 사이트마다 코디가 들어가는 방법 `[{site, approvedToday, ways[{method,lastUsedAt,note,remove,removeId}]}]`. 기존 데이터만 읽음(금고 항목·로그인 유지·이 계정의 살아 있는 바깥 AI 연결, 코디 앱 자신의 연결 제외). `method` 예: 「PC가 저장된 비밀번호로」·「공동인증서」·「로그인 유지 MM/DD까지」·「연결됨」·「저장된 카드 •••• 1234」·「신청서 칸 채우기 N칸」. 바깥 AI 연결 줄: 쓴 적이 있으면 `lastUsedAt`=마지막 사용(`mcp_grants.last_used_at`, 1분 단위)·`note` null → 화면 「마지막 오늘 09:30」, 안 썼으면 `lastUsedAt` null·`note` 「아직 안 씀 · MM/DD 연결」. `approvedToday`: 홈택스·카드매출·카드사만 true/false(오늘 원장이 승인했는지), 나머지 null. `remove`: `ITEM`→`DELETE /api/codi/vault/items/{removeId}`, `SESSION`→`DELETE /api/codi/vault/sessions?site={removeId}`, `CONNECTION`→`POST /api/mcp/connections/{removeId}/revoke`, null→버튼 없음(「내 정보」 묶음 줄). 값은 없다 |
| GET | `/api/codi/vault/facts` | 코디(Claude)에 넘겨도 되는 메타 `{facts:["홈택스 공동인증서 있음(만료 2027-03-31, 114일 남음)"], alerts}` |
| POST | `/api/codi/vault/devices` | `{name}` → `{id,name,token,notice}` 학원 PC 열쇠(한 번만 보임) |
| DELETE | `/api/codi/vault/devices/{id}` | PC 연결 해제 |
| GET | `/api/codi/vault/memory` | (V1191) `{ready, profile[{field,label,multiple,values[{itemId,label,hint,updatedAt}]}], sites[{site,label,keepLogin,saved,expiresAt,lastUsedAt}]}`. 값 없음, `hint`는 가린 값(예: `끝자리 1234`, `김*수`, `***-**-*7890`, `메모 12자`) |
| PUT | `/api/codi/vault/profile` | `{field, value, itemId?, label?}` 「내 정보」 덮어쓰기 저장. `field`: OWNER_NAME·OWNER_PHONE·EMAIL·ACADEMY_NAME·ACADEMY_ADDRESS·ACADEMY_PHONE·BUSINESS_NUMBER·BUSINESS_TYPE·TAX_EMAIL·SHIPPING_ADDRESS·ORDER_MEMO. 한 칸짜리는 같은 칸을 덮어쓰고, SHIPPING_ADDRESS는 `itemId` 있으면 그 배송지 덮어쓰기·없으면 추가(최대 5개). ORDER_MEMO에 카드번호 꼴(4자리씩 끊은 번호, 또는 14~19자리 숫자가 Luhn 통과)이 있으면 400 「카드번호는 메모에 저장하지 않습니다」(값은 메시지에 넣지 않음). 응답 `{itemId,label,hint,updatedAt}`(값 없음). 배송지 삭제는 `DELETE /items/{id}` |
| PUT | `/api/codi/vault/sites` | `{site, keepLogin}` 사이트별 로그인 유지 켜기/끄기(기본 켬). 끄면 저장된 로그인 상태 즉시 삭제. 응답 `SiteView` |
| DELETE | `/api/codi/vault/sessions?site=` | 저장된 로그인 상태만 삭제(켜기/끄기 유지). 없으면 404 |
| POST | `/api/codi/vault/offers/take` | 「다음부터 코디가 로그인할까요?」 물어볼 차례인 사이트 `[{site,label,question}]`. 돌려준 제안은 SHOWN이 되어 다시 오지 않는다(한 번만) |
| POST | `/api/codi/vault/offers` | `{site, answer:"YES"\|"NO"}`. NO면 그 사이트 로그인 유지 끔 + 저장된 로그인 상태 삭제. (V1192) 저장한 작업이 아직 돌면 그 작업 끝에 삭제하고 응답 `dropAfterJob:true` |
| GET | `/api/codi/vault/approvals/pending` | (V1192) 코디 앱 [승인]/[거절] 카드 `[{id,site,siteLabel,purpose,purposeLabel,question,status,autoApproved,needsBiometric,createdAt,expiresAt,decidedAt,message}]`. 15분 지난 것은 EXPIRED로 바꾸고 빼고 준다. `needsBiometric`=오늘 첫 원장 승인 |
| POST | `/api/codi/vault/approvals/{id}` | (V1192) `{decision:"APPROVE"\|"DENY"}` → `ApprovalView`. 15분 지남·이미 답함 409, 다른 학원 404 |
| GET | `/api/codi/vault/approvals` | (V1192) 승인 기록 최근 30건(언제·사이트·목적·상태·자동 여부) |

오류: 꺼진 종류 저장 400, 주민등록번호 꼴 400, 서버 키 없음 503, 다른 학원 항목 404.

### 열쇠 한곳 (V1211, ADMIN 전용)

근거: [codi/KEYS_ONE_PLACE_r1.md](codi/KEYS_ONE_PLACE_r1.md). 화면은 `/codi/settings` 「열쇠 한곳」(서버 열쇠 줄은 ADMIN에게만, 웹사이트 로그인·카드·인증서 줄은 `/api/codi/vault` 항목을 함께 보여 줌). `Cache-Control: no-store`, GET 이외는 허용된 `Origin` 필요, 관리자가 아니면 403. **응답·로그에 값은 없다.**

| 메서드 | 경로 | 내용 |
|---|---|---|
| GET | `/api/admin/service-keys` | `{keys[{name,label,usedFor,apply,status,statusLabel,updatedAt,note,warning}], backup{repo,path,status}}`. `status`: `SET`(넣음)·`ENV`(비어 있음 — 서버 설정 사용 중)·`EMPTY`(비어 있음). `apply`: 바로 적용·재시작 때 적용. `note`: 재시작형은 「적용 중」/「다음 서버 재시작 때 적용」. Claude 구독 토큰(`CLAUDE_CODE_OAUTH_TOKEN`)은 목록에 없다 |
| PUT | `/api/admin/service-keys/{name}` | `{value}` 넣기·바꾸기(앞뒤 공백 제거, 1~8192자, 줄바꿈 금지, 모르는 이름 400 — `CLAUDE_CODE_OAUTH_TOKEN` 포함) → 그 줄(값 없음). GitHub secret은 넣지 않는다. 저장 뒤 백업 |
| DELETE | `/api/admin/service-keys/{name}` | 금고 값만 지움(환경변수로 돌아감) → 그 줄. 저장 뒤 백업 |
| POST | `/api/admin/service-keys/backup` | 지금 백업 → `{status}`(내용이 같으면 커밋 안 함) |
| POST | `/api/admin/service-keys/restore` | `{githubToken?}`(빈 DB에서만 필요, 저장 안 함) → `{serviceKeys,vaultItems,skipped}`. 비공개 저장소의 `vault/backup.enc`를 읽어 같은 마스터 키로 열리는지 모두 확인한 뒤 없는 줄만 넣음(있는 줄은 덮어쓰지 않음, 목록에 없는 열쇠 — 예전 Claude 토큰 줄 — 은 건너뜀). 열리지 않으면 400·아무것도 안 넣음 |

### 학원 PC 워커 전용 (값을 꺼내는 유일한 길)

로그인 대신 `Authorization: Bearer cv_…`(학원 PC 열쇠). MCP·코디 대화에는 이 길이 없다. 계약: [codi/CODI_VAULT_WORKER_r1.md](codi/CODI_VAULT_WORKER_r1.md)

| 메서드 | 경로 | 내용 |
|---|---|---|
| GET | `/api/codi-vault-worker/items` | 그 PC 학원의 항목 메타 목록(값 없음) |
| POST | `/api/codi-vault-worker/secrets` | `{itemId, purpose:"HOMETAX_FILL", jobId?, approvalId?}` → `{itemId,kind,label,expiresOn,secret,handling}`. 켜진 종류만, 꺼낼 때마다 USE 기록. 열쇠 오류 403, 다른 학원 404, 꺼짐 409. PROFILE·SESSION 항목은 400(아래 전용 길). (V1192) 인증서·site≠ETC 항목은 오늘 APPROVED인 같은 site·purpose 승인 `approvalId`가 없으면 409. purpose는 site별 허용 목록 밖이면 400 |
| POST | `/api/codi-vault-worker/profile` | (V1191) `{purpose:"ORDER_FILL", jobId?}` → `{fields{OWNER_NAME:…,…}, shippingAddresses[{itemId,label,value}], handling}`. 읽을 때마다 USE 기록 한 줄 |
| POST | `/api/codi-vault-worker/sessions` | (V1191) 로그인 성공 직후 `{site, label?, state, jobId?}`(`state`=Playwright storageState, 512KB 이하) → `{site, saved, expiresAt}`. 만료 = min(가장 늦은 쿠키 만료, 지금+90일), 이미 만료면 400. 사이트 로그인 유지가 꺼져 있으면 `saved:false`. 사이트 첫 저장이면 원장 앱에 제안 카드가 한 번 뜬다. `label`(없으면 사이트 주소)은 60자를 넘으면 자른다. 두 PC가 같은 사이트를 동시에 처음 저장해 유일키(학원, 사이트)에 걸리면 새 트랜잭션에서 다시 조회해 덮어쓴다. 두 번째도 걸리면 409 「잠시 뒤 다시 저장」 |
| POST | `/api/codi-vault-worker/sessions/open` | (V1191) `{site, purpose, jobId?, approvalId?}` → `{site,label,expiresAt,state,handling}`. 확인 순서: 목적(400) → 승인(아래, 409) → 꺼짐 409 → 없거나 만료 404(만료면 삭제하고, 404여도 삭제·EXPIRE 기록은 커밋된다). 승인이 필요한 사이트는 승인 없이 저장 여부·만료를 알 수 없다. USE 기록. (V1192) purpose는 호스트 묶음별 허용 목록(400). 「아니요」를 받은 사이트도 저장한 그 `jobId` 안에서는 열린다. (12-08 원장 결정) 홈택스·여신협회 카드매출·카드사 호스트는 `approvalId`가 있어야 연다: 같은 학원·APPROVED·같은 사이트 묶음·같은 purpose·오늘(KST) 승인. 없으면 409 「원장님 승인이 필요해요」(응답·로그에 로그인 상태 없음). 승인은 사이트 기준이라 인증서 항목으로 받은 승인과 별개로 site 단위 승인(`POST /approvals {site}`)을 쓰고, 같은 날 같은 사이트는 자동 승인 |
| POST | `/api/codi-vault-worker/approvals` | (V1192) `{itemId?, site?, purpose, jobId?}` → `ApprovalView`. 원장 앱에 [승인]/[거절] 카드. 오늘 같은 site를 원장이 승인했으면 바로 `APPROVED`·`autoApproved:true`. 승인이 필요 없는 항목(ETC 비밀번호 등) 400 |
| GET | `/api/codi-vault-worker/approvals/{id}` | (V1192) 승인 상태. PENDING → 몇 초 뒤 다시, APPROVED → `approvalId`로 `secrets`, DENIED·EXPIRED → 작업 멈춤(「승인을 기다려요」) |
| POST | `/api/codi-vault-worker/jobs/{jobId}/finish` | (V1192) 작업 끝. 이 작업에서 「아니요」를 받은 사이트의 로그인 상태 삭제 → `{jobId, droppedSites[]}` |

### 원장 기기 휴대폰 시연

`POST /api/dashboard/codi-agent/phone`은 로그인한 원장과 등록한 Android Keystore 공개키를 함께 확인한다. `buildit.phone-agent.enabled` 기본값은 false다. 서버는 매 요청의 X-Codi-Time(초), X-Codi-Nonce(UUID), X-Codi-Signature(ECDSA SHA-256)를 검사한다. 원문 서명 입력은 `codi-phone-v1\n{time}\n{nonce}\n{원본 JSON}`의 UTF-8 바이트다.

| op | 입력 | 응답 |
|---|---|---|
| probe | 없음 | enabled |
| start | goal | run(UUID) |
| step | run, sequence(1부터), observation, jpeg?(기기가 확인한 조회 화면) | tool, args |
| compare | run, answers[{source: "비서 A"/"비서 B", text(4000자 이하), ok}] 정확히 2개 | report, usage{input,output} |
| stop | run | stopped |

비서 알림 받기는 이 통로가 아니라 코디 손 연결(`/ws/phone-portal`)로 온다. 휴대폰이 먼저 `{"event":"notice","app","title","text","key"}`를 보내면(답이 아님) 서버가 그 휴대폰 주인의 내 비서방에 「{비서} · 코디 전달」(RELAYED) 글로 남긴다. 원장이 「내 폰 연결」의 「비서 알림 받기 켜기」로 알림 접근에서 「코디 비서 알림」을 켠 동안만, 비서 앱(뮤즈·피클·Claude·ChatGPT·그록·퍼플렉시티·제미나이, 이름에 「버드」「모두의」가 든 앱)과 카톡 「톡톡박사」 방 알림만 보낸다. 제목·본문은 각 200자, 4자리 이상 숫자는 가리며, 같은 사용자·같은 key는 글 하나다. 글은 참고 자료이고 실행은 원장 승인 뒤에만 한다.

한 세션은 최대 40걸음, 15분이다. 서버는 화면 트리와 화면 사진을 영속 저장하지 않는다. 기기는 다른 앱으로 이동하거나 인증 화면을 만나면 조작을 중단하고 사람에게 넘긴다. 카톡 전송은 현재 화면에서 시연방·입력된 문안·버튼을 다시 확인한 뒤 원장이 직접 승인한다. LG ThinQ는 원장이 직접 말한 청소 시작·정지·충전대 복귀 중 하나만 기기에서 실행한다. 서버는 ThinQ에서 화면 사진을 받지 않는다. 앱에 해당 상태가 나타나면 결과를 표시한다. 비서실장 시연(`compare`)은 같은 원장의 살아 있는 실행에 한 번만 쓸 수 있고, 쓰면 실행이 끝난다. 기기는 외부 비서 앱 이름 대신 「비서 A/B」만 보내고, 서버는 전화번호·메일 주소를 다시 가린 뒤 모델을 한 번 불러 두 답을 비교한다. 외부 비서 화면을 읽고 누르는 단계에서는 모델을 부르지 않는다.

### 코디 둘러보기

로그인한 원장이 자기 학원에서 `GET /api/dashboard/codi-agent/catalog`로 카드 목록(`cards`), 허용된 기억과 대화에서 고른 카드 ID(`personal`, 최대 2개), 카드별 공개 집계(`counts`, 10명 이상)를 받는다. 카드의 연결 상태는 같은 원장의 `/api/codi/vault/facts`로 표시한다. 원문 기억과 금고 값은 카탈로그 응답에 포함하지 않는다.

[시작]은 문장을 입력창에 채운다. `POST /api/dashboard/codi-agent/catalog/{id}/start`(JSON, 성공 204)는 실제 시작 클릭을 계정별 한 번 집계한다. 카드 ID는 서버 목록에서 확인하며 대화 전송·도구 실행은 원장이 보내기를 누른 뒤 이루어진다. 성공한 도구의 고유 활동명과 클릭을 합쳐 원장 계정을 중복 제거한다. 여러 카드가 함께 쓰는 도구는 해당 카드의 시작 클릭으로만 집계한다.

### 코디 업무 대화 보기 카드

대화 응답과 복원한 턴의 `views`는 서버가 그 턴의 실제 MCP 결과로 만든 보기 카드 배열이다. 같은 도구는 마지막 결과만 표시하고 변환할 수 없는 결과는 생략한다. 이전 대화는 빈 배열이다. 글 답 아래에 보기 카드를 표시하고 그다음에 `cards` 승인 카드를 표시한다.

| type | 카드 데이터 예시 (가명) |
|---|---|
| ATTENDANCE_VIEW | `"attendance":{"date":"2026-12-08","students":[{"displayName":"가○","status":"미기록"}]}` 또는 위 도구의 반별 `groups`. 학생 개별 이력은 `rows:[{label:"등원 기록",value:1}]` |
| TUITION_VIEW | `rows:[{label:"납부액",value:30000},{label:"미납액",value:0},{label:"미납 인원",value:0}]` |
| GRADING_VIEW | `rows:[{label:"문법 오답",value:1},{label:"틀린 번호",detail:"2"}]` |
| LEDGER_VIEW | `rows:[{label:"남은 돈",value:10000}],series:[{label:"2026-12",value:10000}]` |
| SUPPORT_LIST | `rows:[{label:"예시 공고",detail:"2026-12-15 · 소상공인",url:null}]` |
| LECTURE_STATUS | 인강 한 건: `rows:[{label:"현재 단계",detail:"제작 중"}]`. 문제제작 대기열(f2r_pc_task_list): 단계별 건수 `rows:[{label:"완료",value:7},{label:"실패",value:3},{label:"실패한 작업",detail:"직보 · 가명고 1학년 기말 · 이유: …"}]`(실패한 작업은 최대 3줄, 종류·시험·이유 한 줄). `actions`는 실패가 있으면 「실패한 작업 다시 맡기기」, 진행 중이 있으면 「완성 알림」, 모두 끝났으면 빈 배열(화면은 한 줄로 접고 「결과 보기」→`/dashboard/factory`) |

각 카드는 `{type,title,rows,series,actions:[{label,fill}]}`를 갖는다. 출결 전체 조회는 추가 필드 `attendance`를 사용한다. 버튼은 서버가 정한 다음 문장을 입력창에 채운다. 전송과 기록 승인은 사용자가 직접 한다.

### 코디 음성 입력

업무 대화 요청의 선택 필드 `voiceInput`은 사용자가 보낸 받아쓰기 문장임을 표시한다. 이전 질문·승인 카드 또는 첨부가 없는 상황에서 날짜와 학교·학년만 들린 음성 조각은 도구 호출 없이 한 줄로 되묻는다. 받아쓰기는 사용자가 멈춘 뒤 직접 전송하고 전화 모드는 마지막 음성 뒤 앱에서 2.5초의 침묵을 확인한다.

### LG ThinQ 청소기

Claude 앱과 코디 앱은 같은 MCP 도구를 사용한다. 서버가 F2R 교습소 원장으로 확인한 계정이 별도로 `device:control`(기기 제어)에 동의해야 목록과 실행 권한이 열린다. 기존 연결에는 자동으로 부여하지 않는다.

| 도구 | 입력 | 결과 |
| --- | --- | --- |
| `lg_devices` | 없음 | LG 계정에 등록된 기기의 ID·이름·종류·온라인 여부 |
| `lg_status` | `deviceId` | 로봇 상태, LG가 제공한 배터리 잔량, 프로필상 지원하는 명령 |
| `lg_control` | `deviceId, command, ownerRequest` | 현재 원장 요청에 해당하는 START·PAUSE·HOMING의 LG 접수 결과. 실제 동작은 상태 재조회로 확인 |

원장이 `/codi/settings#lg-thinq`에서 LG 열쇠를 한 번 붙여 넣는다. `PUT /api/codi/vault/lg-thinq`의 JSON 본문은 `{"pat":"…"}`이고 성공은 본문 없는 204다. 학원은 서버에서 결정한다. 현재 시범 대상은 F2R 교습소다. 같은 학원에서 다시 저장하면 기존 열쇠를 교체한다. 금고 화면에는 저장 여부와 끝 네 자리만 보인다. 삭제는 기존 금고의 항목 삭제·전체 삭제를 사용한다.

미등록이면 「설정에서 LG 열쇠를 붙여 넣어 주세요」, LG 인증 만료·취소면 「설정에서 다시 붙여 넣기」와 금고 링크를 반환한다. 같은 말이라도 인용·예약·제안은 제어 대상에서 제외한다. START·PAUSE·HOMING의 선택은 Claude가 한다. 코디에서는 서버가 보관한 이번 턴 원장 발화와 도구 인자가 일치해야 하며 한 턴에서 한 번만 실행한다. 외부 MCP에서는 커넥터가 전달하는 발화가 근거다.

코디에서는 `/codi#lg-thinq` 또는 첫 청소 명령의 연결 카드에서 기기 제어에 동의한다(`POST /codi/agent/connect`, `deviceControl: true`). Claude 앱에서는 F2R 커넥터 동의 화면에서 기기 제어를 선택한다. 기본 나라/리전은 KR/KIC이다.

외부 F2R 커넥터에서 모의고사·시험 결제·홈택스 연습·결석 예약·사람 기억을 요청하면 코디와 동일한 초안 도구를 사용한다. `coord:draft`와 기존 원장·시연 조건을 충족해야 한다. 외부 호출은 `AWAITING_OWNER_BUTTON`과 로그인용 `reviewUrl`을 반환한다. 원장 자신의 코디 대화에서 30분 안에 승인할 때 원래 연결의 동의와 학원 권한을 다시 검사한다.

LG REST 요청의 공개 앱 식별자는 해시를 검증한 공식 SDK에서 빌드 시 가져온다. 개인 열쇠는 기존 학원별 금고에서 가져온다. [휴대폰 도구 비교표](codi/CODI_PARITY_r1.md)

### 코디 회의·강의 기록

코디와 Claude의 공통 MCP 범위는 `bizplan:write`이다. `f2r_bizplan_form_begin`은 사업체별 양식 등록 화면을, `f2r_bizplan_form_read`는 칸·프로필·확인 상태를 반환한다. `f2r_bizplan_mentoring_add`는 본인의 회의 기록을 검토하는 링크를 반환한다. `f2r_bizplan_export`는 확인된 양식과 버전의 로그인 전용 다운로드 주소를 반환한다. 제출 기준 확인과 새 버전 반영은 소유자가 화면에서 직접 선택한다.

모바일·웹 API의 기준 경로는 `/api/dashboard/codi-agent/meeting-records`이다. 로그인한 계정의 `GET /businesses`로 사업체를 선택한다. 모든 사업체 경로에서 소유자·학원·사업체를 검사하고 쓰기 요청에서는 Origin도 확인한다.

| 메서드·경로 | 입력과 결과 |
|---|---|
| POST /{business}/forms | multipart file(HWPX), series(같은 사업·양식의 구분 이름), notice(공고문 텍스트). 현재 양식에서 규칙을 뽑고 확인 대기 프로필을 만든다 |
| GET /{business}/forms 또는 /{business}/forms/{formId} | 내 기수 목록 또는 해당 양식의 칸과 프로필 |
| POST /{business}/forms/{formId}/confirm | 사람이 확인한 제출 형식·작성 기준·삭제할 안내 ID. 기수당 한 번 확정 |
| POST /{business} | consent, studentLesson, format, bytes, 선택 formId. 동의 후에만 임시 업로드 권한 발급 |
| POST /{business}/{id}/uploaded | 전송 성공을 알리고 서버에서 크기·형식을 확인한 뒤 받아쓰기 시작 |
| GET /{business} | 내 최근 기록, 단계, 조언·시각·확인 필요·제안 |
| POST /{business}/{id}/forms/{formId} | 양식 없이 정리한 기록에 확인된 양식을 연결 |
| POST /{business}/{id}/apply | 선택한 제안 인덱스 배열. 중복 전송은 같은 버전 반환 |
| GET /{business}/forms/{formId}/versions/{version} | 프로필에서 허용한 PDF 우선, 다음 HWPX 또는 DOCX. X-Document-Pages 및 X-Document-Warnings(base64url UTF-8 JSON 배열). PDF는 최종 파일 쪽수, 편집 파일은 추정 |
| GET /notifications, POST /{business}/{id}/seen | 로그인한 원장에게 완료 알림 표시·확인 |
| DELETE /{business}/{id} | 원장 기록 삭제. 처리 중이면 원본·중간물 정리 뒤 삭제 |

PDF/HWPX 출력 작업기는 로컬 rhwp와 CairoSVG 및 서버 PDFBox를 사용한다. DOCX 전용 공고에는 시스템 전체에 H2Orestart가 등록된 LibreOffice가 필요하다. 양식에서 지정한 글꼴은 출력기에 설치한다. [출력기와 임시 저장소 설정](../ops/codi/meeting-render.md)

### 코디 외부 비서 공유 위임

기본 경로는 `/api/dashboard/codi-agent/delegations`다. 로그인한 원장의 업무 공간과 대화 UUID로 조회 범위를 정한다. 쓰기 요청에는 기존 코디 Origin 검사를 적용한다.

| 메서드·경로 | 입력과 결과 |
|---|---|
| POST 기본 경로 | 공유 화면을 연 뒤 UUID id·room·card, slot(1~10), openedAt(기기 복귀 후 재시도 시 최초 공유 시각), summary(일정조사·자료비교·공개조사)를 기록한다. 같은 id의 재전송은 최초 기록을 돌려쓴다. |
| GET /{room} | 해당 원장·업무 공간·대화의 위임 번호, 계획 구분, 시각과 상태를 반환한다. 30분 경과 여부를 서버 시간으로 판정한다. |
| POST /{room}/{id}/review | inputId, plan, text와 선택적 peerId·peerText를 받아 확인됨·확인 필요 검토문을 반환한다. 두 번째 결과는 같은 계획 카드에서 다른 비서에게 받은 결과와 비교한다. 원문은 요청 처리에만 사용한다. |
| POST /{room}/{id}/notify | 만료 안내를 처음 가져간 화면에만 true를 반환한다. |
| POST /{room}/{id}/dismiss | 이 위임을 진행 카드와 결과 연결 후보에서 제거한다. |

대화 요청의 선택 필드 `alertRef`는 「코디가 먼저 찾은 일」 카드의 `ASK` 단추를 눌러 채운 요청을 보낼 때 화면이 그 단추의 `ref`(`ABSENCE_MAKEUP:<출결 id>-<id>…`, id 최대 20개)를 한 번 붙인 것이다. 형식이 다르면 서버가 버린다. 그 대화에서 만든 안내문 초안에 붙고, 원장이 승인·저장하면 그 결석 중 지금 알림에 남은 것만 해결로 남긴다. 선택 필드 `assistantSlots`는 기기에 등록한 비서의 번호 목록이다. 선택 필드 `assistants`는 `[{slot, name}]` 목록으로, 원장이 비서 설정에서 붙인 표시 이름만 담는다(`slot` 1~10 — 2026-12-11 5개에서 10개로, 1~5는 예전 뜻 그대로, `name`은 앞뒤 공백 제거 후 1~20자, 제어문자 금지 — 어긋난 항목은 서버가 버리고, 같은 번호가 여럿이면 처음 것만 쓴다). 기본 이름 「비서 N」이나 빈 이름은 앱이 보내지 않는다. 앱 패키지 이름은 전송하지 않는다. 서버는 모델에 `[기기에 등록한 비서] 「이름」=ASSISTANT_A, 이름 없음=ASSISTANT_3`처럼 이름과 카드 대상(ASSISTANT_A·B·3~10)을 알리고, 위임 카드 문구는 「비서 N」 대신 그 이름으로 보이며(이름이 없을 때만 「비서 N」), 코디는 비서를 이름으로만 부른다(이름이 없으면 비서 설정에서 이름을 붙여 달라고 안내). Android는 해당 앱의 공식 ACTION_SEND를 열고 보내기는 사용자가 누른다. 전송 여부를 외부 앱에서 관찰할 수 없어 진행 시각은 공유 화면을 연 때를 뜻한다. 상세 지시문·비교용 결과·검토 카드는 원장별 기기 IndexedDB에 7일 보관한다. 진행 카드는 한 줄 「(비서 이름)에게 맡긴 일: (지시 첫 줄) — 결과를 받으면 여기에 보입니다」로 보이고(비서 이름은 맡길 때 기기에 함께 저장한 이름, 없으면 기기 비서 설정의 이름, 그것도 없으면 「비서 N」), 지시 첫 줄과 전체는 기기에 저장한 글에서 읽는다. 서버 위임 표에는 이름·지시를 보내지 않으며, `summary`(일정조사·자료비교·공개조사)는 저장용 분류로 화면에 보이지 않는다. 기다리는 중(`WAITING`)에도 [취소]로 `POST …/delegations/{room}/{id}/dismiss`를 부른다. 선택 필드 `newChat`(boolean)은 앱 메뉴 「새 대화」를 누른 뒤 보내는 첫 요청에만 `true`다(그 요청의 답을 받을 때까지 — 실패 뒤 다시 보내도 `true`). 서버는 같은 방 안에 새 대화를 만들어 그 턴을 저장하고 지금 대화로 삼으며, 응답 `conversationId`가 새 대화 id다. 화면에는 새 대화의 글만 보이지만, 모델에는 방 전체(앞 대화 포함, 모든 `conversation_id`)의 최근 턴과 자동 압축 요약이 시간 순으로 그대로 간다(원장 결정 2026-12-14 「새 대화도 기억하기」 — 2026-12-11의 앞 대화 미전송을 되돌림). 기억 카드 `codi_person_memories`도 그대로 간다. 따로 붙이는 안내 줄은 없다. 압축 기준(10만 토큰에서 압축, 최근 3만 토큰·16턴 원문 유지)은 그대로이며 방 요약은 방 키 행 하나로 저장한다(DOMAIN.md `codi_agent_compactions`). 코디 대화 턴에는 읽기 전용 도구 `codi_past_conversations`(매 턴 보낸다, 인자 `query` 최대 100자·`days` 1~365, 기본 30)가 붙어, 이 원장 방의 지난 대화 턴(시각·사용자 말·코디 답·그 턴의 도구·카드 기록)과 대화 요약을 최근 것부터 찾는다(최대 턴 30·요약 5개, `%`·`_`는 글자 그대로). 원장·학원은 턴에서만 정하고 다른 인자는 400이다. 결과는 학원 공간이면 위임과 같은 개인정보 가림을, 개인 비서면 `McpRedaction.text`를 거친다. 외부 MCP 커넥터 목록에는 없다. 「했던 일 기록」(2026-12-14 원장 지시 「코디가 일을 하면 자동으로 했던 일 기록에 남겨 다음 코디 모델이 읽고 실행하게」): 요약으로 접혀 원문이 모델에 가지 않는 턴 중 실제로 일한 턴(도구 단계·승인 카드·결정 기록·휴대폰 결과)을 최근 8줄까지 「시각 「요청 40자」 → 단계(완료·실패·끝나지 않음) … · 결과 · 승인 카드 N건 누르지 않음 · 끝나지 않음」 한 줄로 이번 턴 맥락에 붙인다(새 표 없음, 저장된 턴에서 읽을 때 만들고 요청 글은 대화와 같은 개인정보 가림). 「할 줄 아는 것」: 승인 카드가 성공하거나(F2R 기록 종류별·비서방 글·사진 올리기·비서에게 맡기기·안내문·PC 작업·인강 맡기기) 휴대폰 작업이 끝까지 되면(DONE) 서버 고정 문구의 OWNER 기억 카드(대상 「할 줄 아는 것 · …」, 휴대폰은 마지막 앱 이름만)를 승인 없이 남기고, 같은 대상이면 갱신한다. 기억 자료에는 최근에 쓴 10개만 간다. 기억 설정에서 보고 지울 수 있고 OWNER 기억이 꺼져 있으면 남기지 않는다. `conversationId`를 보낸 요청은 그 대화(내 방의 대화만, 아니면 400)를 이어 가고 지금 대화로 삼는다. 둘 다 없으면 지금 대화로 간다. 카드 승인·취소(`action`)는 `newChat`을 무시한다. 같은 `requestId`를 다시 보내면 대화를 또 만들지 않고 그 턴이 저장된 대화의 답을 돌려준다. 다시 붙기(`GET …/conversation/turns/{requestId}`)의 `answer.conversationId`도 그 턴이 저장된 대화다. 앞 대화에서 답을 만드는 중이면 새 대화 요청도 409(방마다 한 번에 한 턴)이고, 달리던 턴은 시작한 대화에 저장된다. `phone_action` 위임(`ASSISTANT_*`·`ASSISTANTS` + `DELEGATE`)의 `message`가 낱말 3개 미만이면서 공백 뺀 글자 12자 미만이면 카드를 만들지 않고 도구 오류로 모델에 돌려준다(지시 전문을 다시 쓰거나 직접 하게). 참·거짓·목록 값은 글로 바꾸지 않고 값 오류다. 위임 `message`(와 `target`)에 학원·개인 자료(출결·수납·장부, 「이름 + 학생」, 점수, 학생·학부모 연락처·명단 등)나 전화·이메일·계좌 모양이 있으면 카드를 만들지 않고, 걸린 말(「…」)과 다시 쓰는 길(그 말을 빼거나 비서방 도구 `ask_assistants`·`assistant_task_assign`·`assistant_room_post`로)을 도구 오류로 모델에 돌려준다(2026-12-14 — 예전에는 같은 안내 한 줄로 끝나 원장에게 되풀이됨). 「학생 이름·연락처는 쓰지 마세요」처럼 넣지 말라는 말(쓰지/넣지/적지 마·빼고·제외·금지·없이 등, 같은 문장 12자 안)은 자료로 보지 않는다(대상이 「학생」이면 그 낱말은 남겨 「가명 학생」 같은 이름 표시는 그대로 막는다). 「달고 학생」처럼 연결 어미(-고·-며·-는데·-지만·-니까·-해서·-하면) 뒤의 「학생」은 이름으로 보지 않는다. Android `ChiefOfStaff.safe`도 같은 기준이다. 모델 답이 끝난 뒤 원장 말까지 합쳐 다시 보는 검사(`CodiAgentConversation`)에 걸리면 기존 안내 뒤에 `(걸린 말: 「…」)`을 붙인다. 앱이 닫혀 있는 동안 만료된 건은 대화 복귀 시 진행 카드에서 안내한다.

### PC 코디 연결 (2026-12-24)

Windows 프로그램 「코디」가 F2R 로그인으로 두뇌를 쓴다. 처음에는 ADMIN만. 상세: docs/codi/PC_CODI_HAND_r1.md. DB 변경 없음.

| 메서드·경로 | 입력과 결과 |
|---|---|
| GET `/codi/pc?port&state&challenge` | (ADMIN) 「이 PC에서 코디 쓰기」 확인 화면. `port` 1024~65535, `state` 20~100자, `challenge`는 PKCE S256 43자. |
| POST `/api/codi/pc/link` | (ADMIN, 같은 출처) 확인 단추. 2분 동안 한 번만 쓰는 코드를 만들어 `{url:"http://127.0.0.1:<port>/codi?code=…&state=…"}`를 준다. |
| POST `/api/pc-hand/token` | (로그인 쿠키 없음) `{code, verifier}` → `{key:"f2rpc_…"}`. 틀리거나 지난 코드는 401. 열쇠는 이 통로에서만 쓸 수 있고 365일, 비밀번호를 바꾸면 무효. |
| POST `/api/pc-hand/v1/messages` | `Authorization: Bearer f2rpc_…`. Messages API 본문을 그대로 넘기되 모델은 서버가 정한다(`codi.pc-hand.model`). 스트리밍은 그대로 전달. 본문 32MB까지. 오류는 `{"type":"error","error":{…}}` 모양의 400·401·413·502·503. 서버 기록은 토큰 수만. |
| POST `/api/pc-hand/dictation` | `Authorization: Bearer f2rpc_…`, 본문은 녹음(`audio/wav`, 25MB까지) → `{text}`. 받아쓰기는 `/api/codi/dictation`과 같고 녹음·글을 저장하지 않는다. 열쇠가 틀리면 401. |
| POST `/api/pc-hand/memory/recall` | `Authorization: Bearer f2rpc_…`, `{command}` → `{memory}`. 휴대폰 코디와 함께 쓰는 기억 카드(켜 둔 항목만)와 최근 14일 문답 8개. 없으면 빈 글. |
| POST `/api/pc-hand/memory/turns` | `Authorization: Bearer f2rpc_…`, `{id, question, reply}` → 204. PC에서 끝난 문답을 코디 대화방의 「PC 대화」에 남긴다(같은 id는 한 번). 전화번호·계좌는 가리고, 지난 대화에서 지울 수 있다. |
| GET `/api/pc-hand/memory/turns` | `Authorization: Bearer f2rpc_…` → `[{at, question, reply}]`. PC에서 받은 최근 답 10개. |
| POST `/api/pc-hand/memory/notes` | `Authorization: Bearer f2rpc_…`, `{note}` → `{saved}`. 「기억해 줘」를 기억 카드로 남긴다. 연락처·계좌·비밀번호가 들었거나 기억이 꺼져 있으면 `false`. |
| POST `/api/pc-hand/share/next` | `Authorization: Bearer f2rpc_…` → 25초까지 기다려 `{id, steps, picture, from}`, 없으면 204. `from`은 시킨 비서(`claude`·`chatgpt`, 모르면 빈 글)로, PC는 그 비서의 대화창만 건드리지 않는다. 구독 중인 AI가 `codi_pc_step`으로 시킨 일을 PC가 가져간다. |
| POST `/api/pc-hand/share/answer` | `Authorization: Bearer f2rpc_…`, `{id, report, picture?}`(JPEG base64) → 204. 한 일과 지금 화면을 기다리던 AI에게 한 번 건네고 저장하지 않는다. |

### 코디 내 폰 연결 (V1220, 2026-12-12)

모든 코디 사용자가 자기 휴대폰 한 대를 「코디 도우미」(오픈소스 폰 조작 앱의 공개 포크, 접근성 기반)로 연결한다. 상세: docs/codi/CODI_PHONE_PORTAL_r1.md. 쓰기 요청은 코디 Origin 검사.

| 메서드·경로 | 입력과 결과 |
|---|---|
| GET `/codi/phone` | 「내 폰 연결」 화면(로그인 사용자). |
| GET `/api/codi/phone` | `{available, connected, enabled, online, accessibility, reconnecting, tokenHint, lastSeen, url, installUrl, helperLatest}`. 열쇠 글은 없다. `installUrl`=`codi.phone-portal.install-url`(기본 `https://feel2real.co.kr/download/codi-helper.apk`, 2026-12-13부터 GitHub 아님). `helperLatest`=`{versionCode, versionName}`(서버 설정 `codi.phone-portal.helper-latest.*`, 없거나 판 꼴이 아니면 null) — 코디 앱이 설치된 도우미 판과 견줘 「도우미 업데이트」 카드를 띄운다(2026-12-13). `accessibility`=휴대폰 「코디 도우미」 화면 조작 권한(접근성) `on`\|`off`\|`not_running`(설정에선 켜짐인데 멈춤)\|`unknown`(접속 없음·옛 도우미가 켜진 상태). 접속 중일 때만 도우미에 `codi/a11y`로 묻고(3초, 10초 기억) 연결(🟢)과 따로 보인다 — `off`/`not_running`이면 화면에 「화면 조작 권한 꺼짐 — [켜기]」. `reconnecting`=열쇠·스위치는 그대로이고 방금(6분 안)까지 붙어 있던 도우미가 다시 붙는 중(화면은 「다시 연결 중」, 새 열쇠를 바로 만들지 않음). |
| POST `/api/codi/phone/token` | `{consent:true}` 필수(없으면 400). 새 열쇠 `token`(`f2rp_…`)을 이 응답에서 한 번만 준다. 이전 열쇠·연결은 즉시 끊김. 전체 꺼짐이면 503. |
| DELETE `/api/codi/phone` | 「연결 끊기」: 열쇠 삭제 + 연결 닫기. 204. |
| PUT `/api/codi/phone/enabled` | `{enabled}` 본인 스위치. 끄면 연결을 닫고 접속을 받지 않는다. 204. |
| GET `/api/codi/phone/now` | 「작업 화면 위 코디」(2026-12-16): 코디 앱이 다른 앱 위 한 줄 말풍선에 쓰는 지금 휴대폰 작업. `{running}`, 진행 중이면 `{goal, step, yourTurn, line}` — `yourTurn`=원장님이 할 단계(로그인 칸·인증, 그리고 「로그인」 단추 — 카드 없이 이 화면에서 직접 누르게 함, `line`이 「원장님 차례: …」). no-store. |
| POST `/api/codi/phone/now/stop` | 말풍선 [멈추기]: 본인 휴대폰 작업 멈춤. `{stopped}`. |
| (추가 2026-12-16) GET `/api/codi/phone/now` 필드 | 묻는 중이면 `ask`(질문)·`askFree`(false=[예]·[아니요], true=말로 답). 작업이 끝나고 2분 안이면 `result`(결과 한 줄, 코디 화면으로 돌아가지 않고 그 앱 말풍선에 보임). |
| POST `/api/codi/phone/view?same=` | (2026-12-26) 아이폰 「화면 공유」: 원장 앱이 본인 화면 한 장(`image/jpeg`, 1MB까지)을 보낸다. `same=true`면 마지막 장을 바꾼다. 최근 6장을 메모리에만 10분 두고, 공유 중이면 `codi_phone_screen`이(코디 손이 있는 계정도) `VIEW_ONLY`로 돌려준다(보기만). 204. |
| DELETE `/api/codi/phone/view` | 화면 공유 멈춤: 둔 사진을 바로 버린다. 204. |
| GET `/codi/phone/take?view=web` | (2027-01-01) 「화면 이어받기」 화면(ADMIN·TUTOR, 본인 휴대폰만). `view=web`이면 AI의 전용 웹 화면부터 보여 준다. |
| POST `/api/codi/phone/take/frame?web=` | 지금 화면 한 장 `{status, state: on·off·locked·closed, width, height, image(base64 JPEG), url?, loading?, question?}`. 저장하지 않는다. `status`가 `NOT_CONNECTED`·`UPDATE_NEEDED`·`FAILED`면 `message`. |
| POST `/api/codi/phone/take/act` | `{web, action, x, y, x2, y2, ms, text, enter, ref}` 사람이 낸 동작 하나. 휴대폰: `tap·long_press·swipe·back·home·recents·enter·wake·text`, 전용 웹 화면: `tap·swipe·back·close·enter·text·choose·answer·open`. 앱이 「사람이 만짐」으로 적어 일하던 비서가 손을 뗀다. 친 글은 저장·기록하지 않는다. 고르는 칸을 누르면 `{ref, name, options}`. |
| POST `/api/codi/phone/now/answer?yes=` | 말풍선 [예]·[아니요]: 마지막 단추(결제·보내기 등) 누를지 답. `{answered}`. 코디 대화에 「네」「아니요」라고 써도 같다. |
| POST `/api/codi/phone/now/reply?text=` | 말풍선에 쓰거나 말한 답(두뇌 `phone_ask_user`). `{answered}`. 코디 대화에 쓴 말도 묻는 중이면 이 답으로 넘어간다. |
| POST `/api/codi/phone/now/start?text=` | (추가 2026-12-17 「말하면 바로 실행」, 2026-12-25: 서버의 휴대폰 모델 판단이 꺼져 있어도 원장·강사(ADMIN·TUTOR)가 말한 것은 하이쿠로만 스스로 판단해 실행한다. 한 사람 하루 30번(`codi.phone-portal.spoken-daily-limit`), 넘거나 다른 역할이면 `started:false`, `status:OFF`와 안내 한 줄) 떠 있는 코디에 말한 것을 보내기 없이 바로 코디 손 작업으로 시작(2초만 기다림). 묻는 중이면 그 답으로 넘김. `{started, status?, line}` — `line`은 말풍선 한 줄(연결 없음 등 이유 포함). |
| GET `/api/codi/scraps` | 코디 스크랩 목록(최근 200, 본인·지금 업무 공간). `[{id, app, title, summary, image, createdAt}]` — 사진은 있는지만. |
| GET `/api/codi/scraps/{id}/image` | 스크랩 화면 사진(JPEG). 본인 것이 아니거나 없으면 404. |
| GET `/api/codi/scraps/{id}/hwpx` | 스크랩·코디 문서를 한글(HWPX, `application/hwp+zip`) 파일로 받기. `Content-Disposition: attachment; filename*=UTF-8''<제목>.hwpx`. 코디 앱이 「다운로드」에 받고 알림을 누르면 한글 앱이 연다. 본인 것이 아니면 404. |
| DELETE `/api/codi/scraps/{id}` | 스크랩 지우기(물리, 사진 함께). 본인 것이 아니면 404. 204. |
| GET `/api/codi/phone-survey` | 「휴대폰 알아보기」 내 것(로그인한 사용자 본인만, 코디를 쓸 수 없는 계정은 403). `{exists, collectedAt, appVersion, device, appCount, assistants[], galaxyAi[{name, on}], galaxyAiAt, summary, galaxyScan:null}`. `summary`는 대화·휴대폰 작업 두뇌에 가는 글 그대로(600자 이하). 없으면 `exists:false`. `Cache-Control: no-store`. |
| PUT `/api/codi/phone-survey` | 동의 카드의 「알아보기」를 눌렀을 때만 코디 앱이 부른다. 몸체 `{manufacturer, brand, model, androidVersion, sdk, oneUi, appVersion, apps:[{label, pkg}], builtIns:{samsungNotes, samsungMessages, contacts, phone, calendar, bixby, gemini, galaxyAi}, scanGalaxyAi}` — 앱은 패키지 꼴만·중복 없이 최대 500개, 글 칸은 60자(판 20·40자)로 자르고 모르는 `builtIns` 열쇠는 버린다. 사용자당 한 벌을 바꾼다(지난 Galaxy AI 목록은 새로 읽을 때까지 남김). 응답은 GET과 같고 `galaxyScan`=`STARTED`(삼성 + `scanGalaxyAi` + 코디 손 연결 → 설정의 Galaxy AI 목록만 읽는 휴대폰 작업을 시작, 끝나면 목록 저장)·`NOT_SAMSUNG`·`NOT_ASKED`·`NOT_CONNECTED`·`BUSY`·`FAILED`. 몸체가 없으면 400. |
| DELETE `/api/codi/phone-survey` | 「알아본 내용 지우기」. 본인 것 물리 삭제(없어도 204). 지운 뒤로 두뇌에 휴대폰 요약이 가지 않는다. |
| GET `/api/codi/phone/offer` | 코디 대화 화면의 「코디 도우미 설치하고 연결」 카드용 `{show, needed, reason, accessibility, reconnecting, resume}`. `needed`는 연결 전·접속 끊김 상태에서 휴대폰 작업을 시켰을 때 한 번 true. 연결 전이면 늘 `show`, 열쇠는 있는데 접속이 없으면 `needed`일 때만 `show`. `reason`=`new`\|`offline`\|`accessibility`(접속은 돼 있는데 화면 조작 권한이 꺼짐 → 「켜기」 카드, 켜지면 저절로 닫히고 `resume`을 잇는다). `resume`=연결 뒤 이어서 보낼 목표(한 번만, 「내 폰 연결해 줘」 같은 연결 요청이면 null). `reconnecting`이면 카드는 「다시 연결 중」으로 보이고 도우미가 붙으면 저절로 닫힌 뒤 `resume`을 이어서 보낸다. |
| GET `/api/codi/phone/screens/{id}` | 본인 작업의 가린 화면 사진(JPEG, 24시간). 남의 것·만료는 404. |
| GET·PUT `/api/admin/phone-portal/switch` | 관리자 전체 스위치 `{enabled}`. 끄면 모든 연결을 닫는다. |
| GET·HEAD `/download/codi` · `/download/codi.apk` | **로그인 없음(공개)**. 운영자앱 「코디」 내려받기 화면과 설치 파일(302 → 공개 릴리스 최신 APK, `buildit.codi-app.apk-url`). 구글 플레이가 받지 않는 화면 조작 기능은 F2R에서 받는다(원장 지시 2026-12-22) |
| GET·HEAD `/download/newstart` · `/download/newstart.apk` | **로그인 없음(공개)**. 카페 회원용 「F2R 지피지기」 앱 내려받기 화면과 설치 파일(302 → 공개 릴리스 최신 APK, `buildit.codi-app.member-apk-url`). 운영자앱 「코디」와 이름·아이콘·패키지·받는 곳이 다르다(원장 지시 2026-12-25) |
| GET·HEAD `/download/newstart-hands` · `/download/newstart-hands.apk` | **로그인 없음(공개)**. 「F2R 지피지기」에 코디 손을 넣은 앱(302 → `buildit.codi-app.member-hands-apk-url`). 원하는 회원만 받아 기본 앱 위에 덮어 설치한다. 기본 앱에는 접근성 권한이 없다(원장 지시 2026-12-25) |
| GET·HEAD `/download/codi-pc` · `/download/codi-pc.zip` | **로그인 없음(공개)**. PC 코디(윈도우) 내려받기 화면과 파일(302 → 공개 릴리스 최신본, `buildit.codi-pc.zip-url`). 화면은 처음 설치 때 사람이 눌러야 하는 것만 순서대로 알린다(원장 지시 2026-12-25). 그 뒤 새 버전은 프로그램 안 「업데이트」로 바뀐다 |
| GET·HEAD `/download/codi-helper.apk` | **로그인 없음(공개 앱 내려받기)**. 「코디 도우미」 최신 APK(원장 결정 2026-12-13: 코디가 승인 후 F2R 홈페이지에서 받아 설치). 서버가 공개 릴리스(`codi.phone-portal.helper-download.source-url`)에서 받아 ① 서명(v3/v2)이 끝까지 맞고 인증서 SHA-256이 `helper-download.cert-sha256`과 같음 ② 패키지 `kr.co.feel2real.codi.helper` ③ versionCode ≥ `helper-latest.version-code`(그리고 지금 확인본 이상)를 통과한 것만 디스크(`helper-download.dir`)에 두고 흘려보낸다. 머리글 `Content-Type: application/vnd.android.package-archive`, `Content-Length`, `ETag: "<파일 sha256>"`(`If-None-Match`가 같으면 304), `Cache-Control: no-cache`, `Content-Disposition: attachment; filename="codi-helper.apk"`, `Range` 요청은 206. 확인본이 아직 없으면 503 + `Retry-After: 60`. 확인에 실패한 새 파일은 버리고 이전 확인본을 계속 내려 준다(WARN 기록). 받기 시점: 확인본 없음·설정 최신 판보다 낮음·`refresh-hours`(6) 경과, 실패 뒤 `retry-minutes`(10) 안에는 다시 받지 않음. |
| GET·HEAD `/download/codi-helper.json` | 로그인 없음. 지금 내려 주는 확인본 `{versionCode, versionName, sha256}`(sha256=APK 파일 전체, 소문자 16진수). 없으면 503 + `Retry-After: 60`. |
| WS `/ws/phone-portal` | 휴대폰 → 서버. `Authorization: Bearer f2rp_…` 머리글로 사용자를 정한다(틀리거나 끊긴 열쇠 401, 상한 초과 503). 사용자당 1연결(새 연결이 오면 이전 것 4000). 메시지는 원본 앱의 JSON-RPC 모양 `{id,method,params}` → `{id,status,result|error}`. |

코디 대화 턴 전용 도구 `phone_task {goal}`(외부 커넥터 목록에는 없음): 서버가 화면 읽기 → 두뇌의 다음 동작 → 안전 검사 → 명령을 되풀이하고 `{status, summary, steps}`를 돌려준다(가린 화면 사진은 아래 「휴대폰 화면 사진은 사용자 차례에」). status: DONE·NEEDS_APPROVAL·HUMAN_INPUT·STEP_LIMIT·TIMEOUT·NOT_CONNECTED·OFFLINE(둘 다 `setupUrl:/codi/phone`, 대화에 연결 카드가 뜬다)·OFF·BUSY·FAILED. goal이 「내 폰 연결해 줘」 같은 연결 요청이면 이미 연결돼 있을 때 DONE(「이미 연결돼 있어요」). NEEDS_APPROVAL이면 승인 카드 `phone_task_approve {pending}`가 생기고, 원장이 누르면 그 동작 하나만 실행한다(모델이 직접 부르면 403 `use_draft_approval_card`).

**지금 화면 읽기(2026-12-13).** 코디 대화 턴 전용 읽기 도구 `phone_screen_read {}`(인자 없음, `readOnlyHint`, `phone_task`와 같은 조건으로 목록에 붙음): 연결된 「코디 도우미」에 `state`·`screenshot`만 보내 지금 앞 화면을 한 번 읽는다(누르기·입력·작업 자리 잡기 없음, 진행 중 작업과 함께 써도 됨). 결과 `{status:"DONE", app, package, title?, text, truncated?, codiApp?, untrusted, note?, images?, imageDelivery?, imageMessage?}`, 가린 화면 사진 1장(알림줄·비밀번호 칸 검게, 찍을 수 없는 화면이면 없음)은 아래 「휴대폰 화면 사진은 사용자 차례에」의 길로 모델에 간다. `text`는 접근성 트리를 위→아래 한 줄씩 편 글(단추 `[버튼]`, 입력칸 `[입력칸]`, 비밀번호 칸은 `(비밀번호 칸)`만, 요소당 1000자, 전체 8000자)이고 「비밀번호: …」·API 키 꼴은 `[가림]`. 화면 글·사진은 저장하지 않는다(`phone_portal_screens`에 넣지 않음, `phone_portal_events`에는 `read_screen` 동작·결과만). 연결 전·끊김은 `{status:NOT_CONNECTED|OFFLINE, summary, setupUrl:/codi/phone, fallback}`(대화에 연결 카드), 접근성 꺼짐은 `{status:FAILED, accessibilityOff:true, summary, fallback}`(대화에 [켜기] 카드). `fallback`은 통화 중 떠 있는 코디의 「화면 보여주기」(사진 한 장) 안내다. 다른 앱 화면 글은 제3자 내용이라 읽어 온 턴은 `Turn.tainted()`(=`taintedBy:"phone_screen_read"`)로 표시한다.

**휴대폰 화면 사진은 사용자 차례에(2026-12-13 버그 수정).** 호스티드 MCP 도구 결과의 그림은 모델까지 가지 않는다(Claude `mcp_tool_result`는 글만, ChatGPT 원격 MCP `mcp_call.output`은 문자열). 그래서 `phone_screen_read`(1장)·`phone_task`(최대 3장, 마지막 3장) 결과는 이미지 블록 없이 글만 주고 `{images:n, imageDelivery:"pending_attachment", imageMessage}`(「이 응답 바로 뒤 사용자 차례에 그림으로 붙입니다. 아직 보지 않았으니 그림을 본 뒤 화면을 말하세요」)를 더한다. 사진은 턴에 맡겨 두고, 응답이 끝난 뒤 공급자 루프(Claude `CodiMessages`·ChatGPT `CodiChatGpt`)가 다음 요청의 사용자 차례에 사진마다 `phone_screen_read 결과 · 화면 사진(가림 처리됨) n/m`(또는 `phone_task 결과 · …`) 한 줄과 `image/jpeg` 그림으로 붙인다(`recent_attachment_view`와 같은 길, Claude는 이번 턴 모델 그대로). 사진은 이미 가린 것(알림줄·비밀번호 칸 검게)이고 저장 규칙은 그대로다. `phone_task`는 같은 요청에서 같은 사진 id를 한 번만 붙이고(다시 받으면 `imageDelivery:"attached"`), 넘침으로 턴을 다시 보내면 다시 붙는다. `phone_screen_read`는 부를 때마다 새 화면이라 늘 붙는다. 사진이 없으면 아무것도 맡기지 않는다. 화면 글을 읽은 턴은 예전처럼 tainted다. 이제 이 두 결과도 다른 도구 결과처럼 사용자의 개인정보 설정에 따른 가림(`McpGateway.redact`)을 거친다.

**휴대폰 비서에게 사용법 묻기(2026-12-13).** 코디 대화 턴 전용 도구 `phone_ask_device_assistant {question, feature?, refresh?, returnToCodi?}`(`phone_task`와 같은 조건으로 목록에 붙음, 휴대폰 작업 두뇌에도 같은 이름의 동작 `{question, feature, refresh}`가 있음): 이 사용자·기기·기능을 전에 배웠고 마지막 결과가 실패가 아니면 휴대폰을 움직이지 않고 `phone_howtos`(V1229)에서 준다(`fromMemory:true`, `memory:"기억에서"`, `lastWorked?`). 아니면 휴대폰 자체 비서(빅스비 → 제미나이 → 구글 앱)를 열어 글로 묻고 답을 읽어 기억한다. 결과 `{status, summary, fromMemory, source(bixby|gemini|google), learnedAt, question, answer, steps[], untrusted, timingsMs{memory|open,ask,answer,read,total}}`. 실패 `{status:FAILED, summary}`(개인정보 꼴·말하기 화면만·보내기 단추 없음·20초 안에 답 없음 등), 연결 전·끊김은 `setupUrl:/codi/phone`. 이번 턴에 남의 글을 이미 읽었으면 `{status:"NOT_ASKED", note}`(휴대폰을 움직이지 않음 — 휴대폰 비서는 글로 받은 말을 실행할 수 있다). 답을 읽은 턴은 `taintedBy:"phone_ask_device_assistant"`. 질문 400 `invalid_question`(비었거나 200자 초과).

**지난 사진 다시 보기·승인 대기 목록 (2026-12-13, 원장 실사용).** 코디 대화 턴 전용 읽기 도구 둘(`readOnlyHint`, 사진·카드가 없어도 늘 같은 자리에 붙어 도구 목록이 턴마다 바뀌지 않음, 외부 커넥터에는 없음).
- `recent_attachment_view {index?}`(1~3, 1 = 가장 최근, 비우면 전부): 이 원장·학원 방에 남은 최근 사진(V1226 `codi_agent_turn_images`, 최대 3장)을 다시 본다. 결과 글 `{available, photos:[{index, sentAt:"MM-dd HH:mm"(KST, 그 턴 시각), photoInTurn?:"n/m", thisConversation}], shown?, imageDelivery:"pending_attachment"|"attached", message}`. 그림은 호스티드 MCP 결과로 모델까지 가지 않으므로 턴에 맡겨 두고, 응답이 끝난 뒤 공급자 루프(Claude·ChatGPT)가 다음 요청의 사용자 차례에 `recent_attachment_view 결과 · …` 한 줄과 저장된 형식(`image/jpeg`·`image/png` 등) 그대로의 그림으로 붙인다(f2r_grading_photos와 같은 길, Claude는 이번 턴 모델 그대로). 같은 요청에서 같은 사진은 한 번만 붙고, 넘침으로 턴을 다시 보내면 다시 붙는다. 남은 사진이 없으면 `available:0`과 다시 보내 달라는 안내. 사용자가 직접 보낸 사진이라 남의 글(taint)로 표시하지 않는다. 지난 턴 사용자 차례의 첨부 안내 줄은 「그 턴의 답은 첨부를 실제로 보고 쓴 기록(지어낸 것이라 고치지 않음)」과 이 도구를 함께 적는다.
- `room_video_upload_card {roomId?, splitMb?}`(2026-12-14, 원장 코디 대화 턴 전용·핵심 도구, ADMIN·TUTOR): 휴대폰 동영상·파일을 비서방에 올리는 카드를 이번 답에 붙인다. 서버는 파일을 올리지 않는다. 답의 `views`에 `{type:"ROOM_VIDEO_UPLOAD", title:"비서방에 올리기", rows:[{label:"roomId", value:roomId|null}, {label:"splitMb", value:5~100(기본 30)}]}` 하나(같은 턴에 다시 부르면 하나로 바뀜). 결과 `{status:"CARD_SHOWN", note}`. splitMb가 5~100 밖이면 400. 코디 앱(`codi_video_to_room.js`)이 [동영상 고르기](`accept="video/*"`, 안드로이드 갤러리가 영상 목록으로 열림) → 방 고르기(원장 방 목록 `GET …/assistant-rooms`, 지난번 방·최근 열린 방, 없으면 `POST …/default`) · 남길 말 · 「30MB 이하로 나누기」(30MB 초과면 미리 켬) → 원장 multipart `POST …/{roomId}/posts`(진행률) → 나누기면 `POST …/attachments/{id}/split` → 「비서방 「○○」에 올렸어요 · N조각으로 나눴어요」와 [비서방 열기]. 카드의 상태는 `data-state`(choose·picker-open·ready·uploading·splitting·done·error). 코디 대화 첨부 메뉴에서 고른 영상(「동영상」 칸, `#codiVideoInput accept="video/*"`)도 모델에 보내지 않고 같은 카드로 간다. 외부 커넥터 목록에는 없다.
- `codi_pending_approvals {}`: 승인 기다리는 것 목록. `{count, codiCards, f2rDrafts, f2rChecked, checkedAt, items:[{where:"codiCard"|"f2rDraft", title, kind, status, createdAt, expiresAt, jobId?, approvalUrl?, alsoOnF2rApprovalScreen?}], f2rError?, note?}`. codiCard = 지금 대화에서 아직 누르지 않은 승인 카드(만든 뒤 30분, 승인·취소한 카드는 빠짐, 휴대폰 카드는 넣지 않음), f2rDraft = `f2r_job_status`(jobId 없음)의 만료 전 승인 대기 초안(가린 보기). 같은 jobId는 한 번만 센다. F2R 쪽을 읽지 못하면 `f2rChecked:false`와 「count는 코디 대화 카드만 센 값」 안내.
- 승인 카드로 넘긴 쓰기 도구의 모델용 결과는 `{status:"AWAITING_OWNER_BUTTON", executed:false, message:"…아직 실행·기록·취소하지 않았습니다…", note?}`다. 사용자가 카드를 누른 턴(「승인」·「초안 취소」)의 저장 글 끝에는 서버 기록 한 줄(`〔서버 기록 · MM-dd HH:mm 카드 결정〕 사용자가 승인 카드 「제목」를 승인함 → 서버가 실행함 · 결과 상태 · jobId · 새 확인 카드 수` 또는 「취소함 → 실행·기록하지 않음」)이 붙어 다음 턴의 모델에만 가고 화면에서는 뗀다.

**남의 글을 읽은 턴의 휴대폰 작업 (2026-12-13, 보안 리뷰)**: 이번 코디 턴(원장 말 한 번)에 남의 글을 읽었으면 — `assistant_room_read`의 원장·코디가 아닌 글, `assistant_task_status` 결과 글, `assistant_room_attachment_fetch`, 공급자 웹 검색·웹 읽기 결과(Claude 스트림의 `web_search_tool_result`·`web_fetch_tool_result`, ChatGPT의 `web_search_call`), `phone_screen_read`(다른 앱 화면 글) — `phone_task`는 휴대폰을 건드리지 않고 `{status:"AWAITING_OWNER_BUTTON", note}`와 「휴대폰 작업 시작」 카드 `phone_task_start {goal, stopRunning?}`(카드 종류 `PHONE_START`, 모델은 직접 못 부름)를 낸다. 원장이 누르면 그 goal로 시작하고(`stopRunning`이면 먼저 멈춤) 결과는 끝나면 대화에 올라온다. 남의 글을 읽지 않은 턴은 예전처럼 바로 시작한다. 표시는 턴이 끝나면 사라진다.

**휴대폰 작업은 배경에서 돈다(2026-12-12).** `phone_task {goal, stopRunning?}` 한 번은 `codi.phone-portal.tool-wait-seconds`(기본 40초, 호스티드 MCP 도구 한도보다 짧게)만 기다린다. 그 안에 안 끝나면 `RUNNING`(요약에 목표·시작 시각·몇 걸음째·마지막 동작)을 주고 작업은 서버에서 계속된다. 같은 대화 턴이 다시 부르면 새로 시작하지 않고 자기 작업에 붙어 기다린다(예전에는 자기 작업에 BUSY를 받아 「다른 작업이 진행 중」으로 끝났다). 다른 턴의 작업이 돌고 있으면 그만큼 기다린 뒤 `BUSY`(그 작업의 진행 상황 포함)와 「진행 중인 작업 멈추기」 카드 `phone_task_cancel`(모델은 직접 못 부름, 원장이 누르면 `{status:CANCELLED|IDLE}`)을 준다. `stopRunning=true`면 진행 중인 작업을 먼저 멈추고 goal을 시작한다. 턴이 끝나도 작업은 멈추지 않고, 아무도 기다리지 않을 때 끝나면 결과를 대화에 코디의 말로 한 번 올린다(`codi_agent_turns`에 질문 없는 턴, 승인이 필요하면 `phone_task_approve` 카드도 함께). 멈춘 작업(걸음·시간 한도, 연결 끊김, 실패)은 어디까지 했는지(마지막 동작)와 이유를 요약에 담고 자리를 놓는다. 한도: 걸음 `max-steps` 60, 시간 `task-seconds` 300초. 90초 동안 걸음이 없거나 한도+90초를 넘긴 작업은 멈춘 것으로 보고 새 작업이 넘겨받는다. 끊긴 도우미는 `reconnect-wait-seconds`(기본 25초) 동안 다시 붙기를 기다린 뒤에만 OFFLINE·연결 카드를 낸다. 두뇌의 동작에 `phone_open_link {url}`(앱 딥링크·웹 주소를 Portal `app/deep-link`로 열기, `intent:`·`file:`·`content:`·`javascript:` 등은 열지 않음)가 더해졌고, 관찰 자료에 `step`(걸음/상한)과 최근 동작 10개가 들어간다. 이번 턴 `[기기 상태]`에는 「코디 도우미」 연결 여부, 할 수 있는 일, 접근성 꺼짐 거절, 진행 중 작업(목표·시각·걸음·마지막 동작)이 사실로 붙는다.

### 코디 앱 안 브라우저 (2026-12-14, 코디 앱 0.4.26(33)+)

PC의 Playwright MCP처럼 대화 모델이 휴대폰 코디 앱 안의 브라우저(두 번째 WebView, 화면 가득·주소 줄·[닫기])를 직접 다룬다. 로그인은 사용자가 그 안에서 직접 하고 쿠키는 앱에 남는다.

| 메서드·경로 | 입력과 결과 |
|---|---|
| WS `/ws/codi-browser` | 코디 앱의 코디 대화 화면(`codi_browser_relay.js`, 앱에 `CodiBrowser` 플러그인이 있을 때만) → 서버. 로그인 쿠키(JWT)로 사용자를 정하고 같은 Origin만 받는다(교차 Origin 403, 비로그인 401). 사용자당 1연결(새 연결이 오면 이전 것 4000). 서버 → 앱 `{id, method, params}`(method = `open {url}`·`read`·`click {ref}`·`type {ref,text}`·`back`·`screenshot`), 앱 → 서버 `{id, status:"success", result}` 또는 `{id, status:"error", error}`(`browser_closed`·`unknown_ref`·`password_field`·`invalid_url` 등). 페이지 결과 `{url, title, loading, text(≤8000자), elements:[{ref, role, name, type, value, href, options}], notice?}`(notice = 사이트가 띄운 안내창 글, 주민등록번호 뒷자리는 앱에서 가림), 사진 결과 `{image: base64 JPEG}`. 앱 0.4.71부터 브라우저는 화면 위쪽만 차지해 대화·승인 카드가 함께 보이고, 본인인증 새 창·인증 앱·파일 올리기가 된다. 사용자가 「다 했어요」를 누르면 화면이 코디에게 이어 하라고 보낸다. 서버는 금융감독원·새출발기금을 열거나 읽은 결과에 순서 안내(`guide`)를 붙이고, 「등록·접수·신청·제출」은 승인 카드에서만 누른다. |

코디 대화 턴 전용 도구(외부 커넥터 목록에는 없음): `browser_open {url}`(http·https만, 앞이 없으면 https://), `browser_read {}`(`readOnlyHint`), `browser_click {ref}`, `browser_type {ref, text}`, `browser_back {}`, `browser_screenshot {}`(사진은 휴대폰 화면 사진과 같은 길로 다음 사용자 차례에 그림으로 붙음). 결과는 위 페이지 모양에 `status:"DONE"`·`untrusted`를 더한 것이고 비밀번호 칸의 `value`는 빠진다. 페이지를 읽은 턴은 `taintedBy:"browser"`. 이름이 `PhoneSafety` 마지막 동작 낱말(결제·송금·삭제·보내기·로그인 등)인 요소나 폼을 제출하는 단추(`type:"submit"`)의 누르기는 실행하지 않고 `{status:"NEEDS_APPROVAL", summary, note}`와 승인 카드 `browser_click_approve {pending}`(카드 종류 `PHONE_TAP`, 10분, 모델이 직접 부르면 403 `use_draft_approval_card`)를 낸다. 원장이 누르면 그 단추 하나만 누르고 `{status:"DONE"|"EXPIRED"|"FAILED"|"browser_not_connected", message}`. `type="password"` 칸에 쓰기는 `{status:"PASSWORD_FIELD", note}`(사용자가 직접 넣음). 앱 브라우저가 연결되지 않았으면(옛 앱·PC 웹·대화 화면 닫힘) `{status:"browser_not_connected", note}`(앱 업데이트·대화 화면 열기 안내), 앱 오류는 `{status:"FAILED", error, note?}`.

### 코디 대화 모델 및 내신 Wiki 연결

`POST /api/dashboard/codi-agent/conversation`의 선택 항목 `brain`은 `auto`(기본), `claude`, `chatgpt`다. `auto`와 값 없음은 서버 설정 `CODI_DEFAULT_BRAIN`(기본 `claude`, 2026-12-26부터 모두 하이쿠)을 따르고, 화면의 「자동」 글자는 기본이 ChatGPT일 때 「자동 (ChatGPT)」로 보인다. `claude`·`chatgpt`를 직접 고르면 그 선택을 따른다. 선택한 모델은 기기의 로그인 계정별로 저장한다. 서버는 턴을 세 자리(자유대화·일반 업무·학원 핵심 업무)로 나누고 자리마다 공급자(`CODI_CHAT_PROVIDER`·`CODI_LIGHT_PROVIDER`·`CODI_WORK_PROVIDER`, 빈 값이면 `CODI_DEFAULT_BRAIN`)와 모델(`CODI_OPENAI_*_MODEL`·`CODI_CLAUDE_*_MODEL`)을 쓴다. 자유대화가 내부 표시로 넘기면 같은 턴을 다음 자리로 다시 돌리며 표시는 응답에 나오지 않는다(docs/codi/CODI_MODEL_POLICY_r1.md §3-1). ChatGPT는 OpenAI Responses API를 사용한다(예전 `CODI_OPENAI_MODEL`이 있으면 OpenAI 세 자리 모두 그 값). ChatGPT 쪽 잔액·한도가 다 되면 같은 턴을 Claude가 이어서 답한다(이미 도구를 쓴 턴은 제외). 그래도 AI 사용 한도를 다 쓰면 503과 「이번 달 AI 사용 한도를 다 썼습니다. 관리자에게 알려 주세요.」를 반환한다(스트림 중이면 `error`에 같은 문장). 키는 `CODI_OPENAI_KEY_FILE`로 구성하고 키 값은 브라우저에 보내지 않는다. 설정이 없으면 503을 반환한다. 요청·응답 형식은 바뀌지 않았다.

F2R 연결에 동의한 방은 질문 종류와 관계없이 현재 회차의 F2R과 Wiki MCP를 함께 전달한다. 화면의 답변 텍스트는 모델에서 들어오는 대로 스트리밍하고 F2R 초안의 확정은 기존 승인 카드로 처리한다. `POST /mcp/wiki`는 코디 대화의 단기 자격 증명과 기존 `wiki:read` 권한을 검사하고 Wiki에 등록된 조회 6종과 저장 6종의 모델 도구 정의를 그대로 제공한다. 시험 범위, 직보, 원본 쪽, 수능 문제 맥락과 약점과 작업 공간 시험 목록을 조회하고 FINAL·직보·제작 시험·제작 문항·수업 인사이트·주간 시험을 저장할 수 있다.

**코디 첨부 → 내신 Wiki 자료 올리기(`save_wiki_material`, 2026-12-12).** 코디 대화 턴에 원장이 사진·PDF를 붙였고 연결에 `wiki:read`(ADMIN·TUTOR)가 있을 때만 F2R 도구 목록(`/mcp`, 코디 턴 bearer)에 붙는 코디 전용 도구다(외부 커넥터 목록에는 없다). 인자: `school`·`grade`·`semester`·`exam`(1~100자), `year`(2000~2100 정수), `material_type`(`SCHOOL_PRINT`=학습자료, `PAST_EXAM`=기출), 선택 `subject`(기본 영어, 80자)·`title`(150자). 부르면 서버가 그 턴의 첨부 쪽(모델에 보낸 것과 같은 그림, PDF는 쪽 그림)을 쪽마다 한 PDF로 묶어 메모리에 40분 두고, 승인 카드 「내신 Wiki 자료 올리기 · 학교 · 학년 · 연도 학기 시험 · 과목 · 학습자료/기출 · (제목) · 파일 N장」만 만든다. 이때 Wiki에는 쓰지 않는다. 원장이 카드를 누르면 Spring이 신원 서명(`X-BuildIt-*`)을 붙여 Wiki의 기존 `POST /api/exam-materials`(multipart: `core_type=school_print`, `material_type`, 시험 Context, `subject`, `title`, `original=codi-material.pdf`)로 원장 본인 Wiki 작업 공간에 올리고 `{"saved":true,"message":"내신 Wiki에 자료를 올렸습니다.","materialId":…,"pages":N}`를 돌려준다. 다른 원장의 카드 열쇠나 만료(서버 재시작 포함)는 409 「올려 둔 첨부가 만료됐습니다. 사진을 다시 보내 주세요.」, Wiki가 201이 아니면 409 `wiki_save_failed`. 동의 없이 부르면 `tool_not_granted`, 승인 때 동의가 없으면 403 `wiki_consent_required`. 모델은 업로드 열쇠를 만들 수 없다(서버가 카드 인자에 넣는다). DB 표는 새로 만들지 않는다(Wiki의 기존 `exam_material_sets`에 저장).

**코디 첨부 → 적중률 리포트 맡기기(`hit_report_request`, 2026-12-15 원장 지시).** 코디 대화 턴에 원장이 기출 시험지 사진·PDF를 붙였고 연결에 `wiki:read`와 `coord:draft`가 있을 때만 코디 턴 도구 목록에 붙는다(외부 커넥터 목록에는 없다). 인자: `school`·`grade`·`semester`·`exam`(1~100자), `year`(2000~2100 정수), 선택 `subject`(기본 영어)·`title`(기본 「기출 시험지」). 부르면 `save_wiki_material`과 같이 첨부를 한 PDF로 묶어 40분 두고 승인 카드 「적중률 리포트 맡기기 · 학교 · 학년 · 연도 학기 시험 · 과목 · 기출 시험지 N장 · 판정 확정은 원장님, 확정 뒤 기출·분석을 내신 Wiki에 올림」만 만든다. 원장이 카드를 누르면 그 PDF를 코디 자료함(`PAST_EXAM`, purpose `FACTORY`, state `USED`)에 두고 PC 작업 `HIT_REPORT`(requestId `hitreport-{자료함 id}`, source `INBOX`, `pastExamRef=/mcp/inbox/files/{id}`)를 원장 학원으로 맡긴 뒤 `{"queued":true,"jobId":…,"pages":N,"message":…}`를 돌려준다. 작업자는 공정 문서(docs/codi/HIT_REPORT_PROCESS_r1.md)대로 `f2r_hit_report_draft`에 제안만 넘기고 블로그 카드를 올려 `f2r_pc_task_finish`로 코디에 알린다. 작업자는 판정 확정·Wiki 저장을 하지 않는다.

**적중 리포트 확정 → 내신 Wiki 등록(2026-12-15).** 리포트가 초안에서 확정으로 바뀌어 커밋되면(`f2r_confirm` 또는 리포트 화면) 서버가 따로 돌아 원장 본인 Wiki 작업 공간의 같은 시험 Context(학교·「N학년」·연도·「N학기」·「중간고사/기말고사」·과목)에 `POST /api/exam-materials`로 ① 확정 판정표 요약 HTML(`EXAM_ANALYSIS`, `hit-report-analysis.html` — 적중률·범위·출제 경향·문항별 영역·판정·근거 회차·메모만, 시험 원문·학생 정보 없음, 확정할 때마다)과 ② 같은 사업체·같은 시험의 최근 `HIT_REPORT` 작업이 가리킨 자료함 기출 PDF(`PAST_EXAM`, 리포트당 한 번)를 올린다. 결과는 `hit_report_events`에 `WIKI_ANALYSIS`·`WIKI_PAST_EXAM`(previous_value `{"wikiMaterialId":…}`)으로 남는다. Wiki가 실패해도 확정은 그대로이며 로그만 남는다. 새 endpoint·DB 표는 없다.

`list_exam_contexts`는 원장 작업 공간의 학교·학년·연도·학기·시험·과목과 건수를 반환한다. `get_final_context`와 `get_jikbo_context`는 확인된 학교 별칭과 학년·학기·시험 표기를 정규화한다. 연도나 학기를 생략하면 해당 조건에 맞는 최신 자료를 조회한다. 저장된 이름과 자료는 변경하지 않는다.

**코디 연결 안내문·턴 열쇠 수명(2026-12-11)**: `/mcp`와 `/mcp/wiki`의 `initialize` 응답 `instructions`는 코디 턴과 외부 커넥터(Claude 앱 등)가 같은 글이다 — `/mcp`는 `McpServerGuide.F2R`(적중 리포트·정답 찾기·초안 승인 절차 전체), `/mcp/wiki`는 `McpServerGuide.WIKI`(Wiki 서버 안내문과 같은 글). 예전에는 코디 턴에만 한 줄 안내가 갔다. 코디는 F2R 연결 턴에서 같은 사용법의 코디 판(`McpServerGuide.forCodi()` — 확정 단계는 승인 카드 한 줄로, 호칭은 「사용자」, 휴대폰 Claude 앱·Code 세션 안내와 코디 연결에 없는 동의 범위 안내는 뺌)을 고정 시스템 블록(Claude는 캐시 블록, ChatGPT는 `instructions`) 뒤에 붙여 받는다. 외부 커넥터 안내문(`F2R`·`WIKI`)은 그대로다. 코디 턴 열쇠(`codi-turn.…`)는 턴이 끝나면 바로 폐기되고, 닫히지 않은 열쇠의 상한은 30분이다(예전 5분 — 사진 나눠 읽기·긴 응답 뒤 같은 턴의 F2R·Wiki 호출이 401로 끊겼다).

**코디는 Claude 앱처럼(2026-12-14 원장 지시, 「코디 입구를 가볍게」를 대체)**: 코디 턴(`codi-turn.…`)의 `/mcp`·`/mcp/wiki` `initialize` `instructions`도 Claude 앱과 같은 `McpServerGuide.F2R`·`WIKI`다. 공급자 MCP 연결(Anthropic `mcp_servers`·OpenAI `mcp`)은 서버 안내문을 모델에 넘기지 않으므로, 학원 도구 턴의 고정(캐시) 시스템 블록 끝에 같은 두 안내문(`CodiMessages.SERVER_GUIDE`)을 붙인다. 그 앞은 사실 머리말(코디·원장·지금 답하는 AI·화면/추천 버튼 표시)뿐이다. 매 턴 보내는 도구는 Claude 앱과 같이 전부다(2026-12-14 원장 지시, `f2r_find_tools` 찾기 단계·핵심 도구 목록은 없앰): 웹 검색·웹 읽기·`phone_action`, 이 연결의 F2R 도구 전부(Claude: MCP 묶음 기본 켬, ChatGPT: `allowed_tools`에 전부), 내신 Wiki 도구 전부(Wiki가 응답하지 않으면 그 턴은 빠짐). 턴 안에서는 처음 정한 목록·순서를 그대로 써 캐시 앞부분이 유지된다. 「코디 도우미」가 연결된 턴의 `[기기 상태]`에는 할 수 있는 일과 휴대폰 도구 이름이 사실 한 줄로 붙는다. 코디 턴의 `tools/list`는 도구 이름·설명 전문·입력 형식·권한 모두 외부 커넥터와 같다(2026-12-14 「현재 모든 제한 전부 철거」로 설명 줄이기를 없앰). 도구 목록과 실행 모두 턴 열쇠의 신원(원장·학원)으로만 하므로 다른 학원 자료에는 닿지 않는다.

**코디가 받는 글의 짜임(2026-12-11)**: 코디 대화 턴(`/api/dashboard/codi-agent` 메시지 API)의 모델 입력은 ① 고정 시스템 = 핵심 정체성(`CodiMessages.CORE`, 공급자 공통) → 답을 만드는 공급자(Anthropic의 Claude / OpenAI의 GPT)를 밝힌 개인정보 한 줄 → 안전·비서방·등록 비서 앱·다음 할 일·화면 규칙 → (학원 도구 연결 턴) 코디 판 F2R·Wiki 안내, ② 이번 턴 맥락(캐시 밖) = 현재 시각 → 먼저 알리기 요약 → 코디 기억 자료 → `[기기 상태]`·`[휴대폰의 다른 비서 앱 — 이 대화·자료를 보지 못함]`, ③ 사용자 차례 = 사용자가 쓴 글(+첨부)만이다. 다른 비서 앱에 맡기는 일은 `phone_action` 도구 설명에만 있다. `phone_action` 카드가 있는 답은 저장 글에 `[phone_action 카드 — 화면에는 카드로만 보임]` 뒤로 카드 문구를 남기고(모델 기록용), 응답 `message`에는 모델 글만(없으면 「아래 카드에서 확인해 주세요.」) 담는다 — 카드는 `cards[]`의 `PHONE_ACTION`으로만 보인다. 카드는 턴과 함께 저장되어(V1223 `codi_agent_turns.phone_card`, 2026-12-12) `GET /api/dashboard/codi-agent/session`·다시 붙기(`savedAnswer`)에서도 같은 id의 `PHONE_ACTION` 카드(만료 없음)로 돌아오고 `reply`에는 모델 글만 담긴다 — 앱이 다른 앱에 갔다 돌아와 대화를 다시 그려도 카드·버튼이 남는다. 카드는 사용자가 버튼을 눌러야 기기로 넘어가며 다시 그려도 저절로 실행되지 않는다. 「열었음」 표시는 그 기기 브라우저 저장소(`codi-phone-opened:<카드 id>`)에만 남는다. V1223 이전 턴(카드 없음)은 예전처럼 카드 문구가 글로 보인다. `[기기 상태]`에는 이번 턴에 `phone_task`가 있을 때 「코디 도우미」 연결 여부(`PhoneTaskRunner.ready`: 스위치 켜짐 + 지금 접속) 한 줄이 사실로 붙는다. 현재 시각 줄에는 내일 날짜도 함께 적는다. 코디 대화 턴의 `/mcp` `tools/list`는 외부 커넥터와 같은 도구 전부다(2026-12-14 제작·렌더·검수 단계 도구 숨김 철거). 내신 Wiki가 붙은 턴만 f2r `get_final_context`를 빼 Wiki 쪽 하나만 둔다(이름 겹침 정리).

Wiki 내부 요청은 본문에 묶인 단기 원장 서명으로 현재 원장의 기존 작업 공간에서 실행된다. 코디가 새 작업 공간을 만들거나 브라우저의 작업 공간 재지정을 전달하지 않는다. 저장 도구는 앱 승인 카드를 먼저 만들고 현재 원장이 누른 뒤 실행한다. Wiki가 `confirm_token`을 요구하는 세 도구는 승인 후 같은 인자에 대한 토큰을 내부에서 발급받아 사용한다. 토큰은 모델·브라우저·대화 저장소에 전달하지 않는다. F2R 승인 흐름도 유지한다.


### 비서방 웹 코디 손 (MCP 미지원 비서용)
- 원장 인증 + 동일 출처 명시 승인으로 POST `/api/dashboard/codi-agent/assistant-rooms/{roomId}/phone-links` (provider: bird/pickle, packages: 검토된 계산기·시계 패키지, confirmed: true). 응답은 10분 일회성 등록 URL; 링크를 공용 방/로그에 올리지 않는다.
- GET/POST `/r/phone/setup/{ticket}`: 승인 범위 확인, 폼 HMAC 및 Origin 검사 후 브라우저 세션으로 한 번만 교환. GET/POST `/r/phone/{id}`: HttpOnly Secure SameSite=Strict 전용 쿠키, 폼 HMAC, Origin, 화면 ID와 승인 앱을 검사. 화면 글 조회, 허용 앱 열기, 버튼 터치, 스크롤, 뒤로만 지원. 기기 연결과 실제 응답에 의존하며 자체 모델 호출 0회, 화면 이미지 미제공.
- 일반 비서방 토큰으로 전화 API 인증 불가. 기존 링크 끄기·방 닫기·전체 연결 끄기로 해제. 브라우저 쿠키 365일 사용 시 갱신(삭제되면 재등록), 서버 grant 10년 한도. 결제·로그인 등 민감 화면 차단. 기존 MCP 계약은 그대로.
