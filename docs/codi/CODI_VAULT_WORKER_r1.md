# 코디 금고 — 학원 PC 워커 계약 r1

> 2026-12-07. 코디 금고(비밀번호·카드·공동인증서)의 값을 **학원 PC 작업(Playwright)만** 꺼내 쓰는 규칙. 원장 확정: [DEMO_FEATURES_r1](DEMO_FEATURES_r1.md) §0 코디 금고·§1 11번. API: [API.md](../API.md) 「코디 금고」.

## 0. 한 줄 요약
코디(Claude)는 「홈택스 인증서 있음(만료 …)」만 안다. 실제 값은 학원 PC 워커가 금고 API에서 직접 받아 칸에 채우고, 인증서는 임시 폴더에 풀었다가 작업이 끝나면 바로 지운다. 제출 버튼은 원장이 누른다.

## 1. 값이 가면 안 되는 곳
- Claude 프롬프트·대화·도구 결과(MCP 응답 포함), 코디 화면, 작업 요약(`f2r_pc_task_finish` 등)
- 로그(stdout·파일·Playwright trace·스크린샷·HAR·영상), 예외 메시지, 디스크의 영구 파일
- 워커를 Claude 세션이 돌리는 경우: Claude는 **워커 스크립트를 실행만** 하고, 스크립트는 값을 출력하지 않는다. 스크립트 출력은 `성공/실패 + 단계 이름`만.

## 2. 연결
1. 원장: 「코디 금고」(/codi/settings) → 학원 PC 연결 → 열쇠(`cv_…`)가 한 번 보인다.
2. 학원 PC: 열쇠를 환경변수 `F2R_VAULT_DEVICE_TOKEN`에만 둔다(사용자 전용 env 파일, 권한 600). 저장소·대화·메신저에 붙이지 않는다.
3. 잃어버렸거나 PC를 바꾸면 화면에서 「연결 해제」 후 새로 만든다. 「금고 전체 삭제」는 모든 PC 연결도 끊는다.

## 3. 작업 순서 (HOMETAX_FILL 예)
1. 작업 지시에는 값이 아니라 **항목 이름**만 온다(예: `vaultLabel: "홈택스"`, `kind: CERTIFICATE`).
2. `GET /api/codi-vault-worker/items` → 같은 이름·종류의 `id`를 찾는다(값 없음). `enabled=false`면 「코디 금고에서 켜 주세요」로 멈춘다.
3. `POST /api/codi-vault-worker/secrets {itemId, purpose:"HOMETAX_FILL", jobId}` → 메모리에서만 쓴다. 호출마다 금고 사용 기록이 남는다(원장 화면에 보임).
4. 비밀번호·카드: Playwright `fill()`로 칸에 바로 넣는다. trace·스크린샷은 값 칸이 보이는 동안 끄거나 가린다.
5. 공동인증서:
   - `mkdtemp`(권한 700)로 임시 폴더를 만들고 `files[].base64`를 그 안에만 쓴다(권한 600, 파일명은 응답 `name` 그대로).
   - 홈택스 인증서 로그인 창에서 그 폴더를 고르고 인증서 비밀번호를 채운다.
   - **`finally`에서 폴더를 지운다**(성공·실패·중단 모두). 시작할 때 지난 실행이 남긴 `f2r-vault-*` 임시 폴더가 있으면 먼저 지운다.
6. 신고서 칸을 채우고 **제출 직전 화면에서 멈춘다.** 제출·결제·송금 버튼은 원장이 누른다.
7. 작업 결과에는 「인증서로 로그인함 · 칸 N개 채움 · 제출 대기」 같은 사실만 남긴다.

## 3-1. 로그인 유지 (V1191)
1. 사이트 작업 시작 전 `POST /api/codi-vault-worker/sessions/open {site, purpose, jobId, approvalId}`.
   - 홈택스·여신협회 카드매출·카드사 호스트는 먼저 `POST /approvals {site:"HOMETAX", purpose, jobId}`로 승인을 받고 그 `approvalId`를 보낸다(§3-3). 없거나 다른 사이트·다른 목적·어제 승인이면 409 「원장님 승인이 필요해요」. 같은 날 같은 사이트는 자동 승인이라 원장이 누르는 건 사이트마다 하루 1번이다.
   - 200이면 `state`를 `browser.newContext({ storageState: state })`에 바로 넣는다(파일로 쓰지 않음). 로그인 화면이 다시 나오면 아래 2로.
   - 404(없음·만료)·409(원장이 끔)면 평소처럼 금고 비밀번호·인증서로 로그인한다(409면 저장도 하지 않는다).
   - 서버는 승인부터 본다. 승인이 필요한 사이트에서 승인 없이 부르면 저장 여부와 상관없이 409 「원장님 승인이 필요해요」만 온다.
2. 로그인에 성공하면 `POST /api/codi-vault-worker/sessions {site, label, state: await context.storageState()}`.
   - `label`은 60자를 넘으면 서버가 자른다. 다른 PC와 동시에 처음 저장해 409 「잠시 뒤 다시 저장」이 오면 한 번만 다시 보낸다.
   - `saved:false`(원장이 끔)면 그대로 진행. 첫 저장이면 원장 앱에 「다음부터 코디가 로그인할까요?」 카드가 한 번 뜬다(아니요 → 지워짐).
3. `state`도 비밀번호와 같이 다룬다: 로그·trace·HAR·스크린샷·대화·작업 요약에 넣지 않는다.

## 3-2. 내 정보 (V1191)
- 주문서·신청서 칸 채우기 전에 `POST /api/codi-vault-worker/profile {purpose:"ORDER_FILL", jobId}` → `fields`·`shippingAddresses`를 메모리에서만 쓴다.
- 결제·제출 마지막 버튼은 원장이 누른다. 결과에는 「배송지·연락처 칸 채움 · 결제 대기」 같은 사실만.

## 3-3. 승인 한 번 · 목적 제한 (V1192)
1. 인증서이거나 `site`가 HOMETAX·CARDSALES·CARD_*인 항목은 값을 꺼내기 전에 `POST /api/codi-vault-worker/approvals {itemId, purpose, jobId}`. 그 사이트 로그인 유지를 열 때는 `{site, purpose, jobId}`(항목 없이 사이트 단위)로 받는다.
   - `APPROVED`(오늘 같은 사이트를 원장이 승인했으면 `autoApproved:true`로 바로 옴) → `secrets`에 `approvalId`를 함께 보낸다.
   - `PENDING` → 원장 앱에 「홈택스에 공동인증서로 들어갈까요?」 카드가 떴다. `GET /approvals/{id}`를 몇 초마다 본다.
   - `DENIED`·`EXPIRED`(15분 무응답) → 작업을 「승인을 기다려요」로 멈추고 결과에 그 사실만 남긴다.
2. purpose 허용 목록: HOMETAX `HOMETAX_VIEW`·`HOMETAX_FILL`, CARDSALES·CARD_* `CARD_SALES_VIEW`·`CARD_STATEMENT_DOWNLOAD`. 결제·이체·한도·해지·제출 목적은 400 — 그 화면은 원장이 직접 한다.
3. 간편인증·문자·OTP는 원장이 직접 한다. 제출·결제 마지막 버튼도 원장이 누른다.
4. 로그인 상태를 저장할 때 `jobId`를 함께 보내고, 작업이 끝나면(성공·실패·중단 모두) `POST /api/codi-vault-worker/jobs/{jobId}/finish`. 원장이 「아니요」라고 했으면 이때 지워진다.

## 4. 서버 쪽 보장
- 학원 격리: 열쇠의 학원 항목만 열린다(다른 학원 id는 404). 암호문 AAD에 학원·종류·항목 id가 묶여 있다.
- 꺼진 종류는 409로 막는다. 열쇠가 틀리거나 끊겼으면 403.
- 응답은 `Cache-Control: no-store`. 서버는 값을 로그에 쓰지 않는다.
- 주민등록번호는 저장하지 않는다(입력 거부).

## 5. 남은 일
- 코디 엔진(#1496) 머지 후: 대화 맥락에 `CodiVaultService.codiFacts(academyId)`·`alerts(academyId)`(메타만)를 넣고, 먼저 말 걸기에 만료 30일 전 알림을 연결.
- HOMETAX_FILL PC 작업(9번) 구현 시 위 3절 순서를 따른다.
