# KICC 읽기 전용 연결 설계 r1 — 카드 결제 확인으로 수납 대조 돕기

2026-12-11 · 원장 결정 반영([CODI_CHIEF_OF_STAFF_r1](CODI_CHIEF_OF_STAFF_r1.md) 「원장 결정 2026-12-11」) · **설계만, 코드 없음**

> 공개 저장소 문서다. 학원 이름·가맹점 번호·열쇠 값·학생 실명은 적지 않는다.

## 0. 결론 먼저

- 코디가 원하는 말: 「이번 달 미납 3명, 카드 결제 확인 2건」.
- 이 말에 필요한 것은 **날짜 범위로 우리 학원 카드 승인 목록을 읽는 API**다.
- 공개 KICC 문서에서는 이런 API를 **찾지 못했다**(1절). 공개된 KICC API는 결제를 **만들고·취소하고·방금 만든 결제 한 건의 상태를 확인하는** 용도다.
- 그래서 이번 PR은 **설계 문서만** 낸다. KICC 클라이언트·코디 도구·마이그레이션은 만들지 않는다.
- 대신 **지금 바로 되는 길**이 있다. 여신금융협회 카드매출 자료(모든 단말기 승인 포함)를 원장이 내려받아 장부에 올리는 경로가 F2R에 이미 있다(4절). KICC 단말기 결제도 여기에 들어온다.
- 원장이 KICC에서 받아 올 것: 7절 목록.

## 1. 조사 결과 — 공개 문서에서 확인된 것

> 조사 방법: 웹 검색 결과의 공식 문서 요약. 이 세션 네트워크에서 KICC 도메인 원문을 직접 열지 못했다(접속 허용 목록 밖). 아래 경로·필드는 **검색 결과에 나온 공식 문서 기준**이며, 구현 전에 원문으로 다시 확인한다.

### 1-1. 이지페이 온라인 결제(PG) — EasyPay Developer Center

| API | 용도 | 읽기 전용? | F2R에 쓸 수 있나 |
|---|---|---|---|
| 승인 요청 | 결제 만들기 | 아니오(돈) | 아니오 — F2R은 돈을 다루지 않는다 |
| 취소 요청 (`/api/trades/revise`, 구형 `cancel.do`) | 전체·부분 취소, 환불 | 아니오(돈) | 아니오 — 사람이 한다 |
| **거래상태 조회** (`retrieveTransaction`, 구형 `tradeStatus.do`) | 응답을 못 받은 거래 한 건의 상태 확인 | 예 | **사실상 아니오** — 아래 |

거래상태 조회의 공개 내용:
- 테스트 서버 `testpgapi.easypay.co.kr`, 운영 서버 `pgapi.easypay.co.kr`, HTTP POST.
- 요청 필드: `mallId`(가맹점 ID), `shopTransactionId`(가맹점이 만든 거래 고유번호), `transactionDate`(yyyyMMdd).
- **전일~당일 거래만** 조회된다.
- 응답에 메시지 인증값(`msgAuthValue`)이 없다(승인·취소 응답에는 HmacSHA256 인증값이 있고, Secret Key는 영업 담당자에게 받는다).
- 응답 대기 30초 권장.

왜 못 쓰나: `shopTransactionId`는 **결제를 만든 쪽(가맹점 시스템)이 붙이는 번호**다. 학원의 카드 결제는 단말기나 학원이 따로 계약한 결제창에서 생기고, F2R은 결제를 만들지 않으므로 이 번호를 모른다. 날짜 범위 목록도 없고 이틀치만 된다.

### 1-2. KICC VAN 간편결제 — docs.kicc.co.kr

- 결제 승인·취소·망취소(Net-Cancel, `/smpy/kiccpay/reqCancel` 등) API가 공개돼 있다. 필드: 단말기 ID(`tid`), 가맹점 거래일련번호(`mercTrxNo`), VAN 거래 고유번호(`vanTrxNo`).
- 결제 시험용 **Playground(샌드박스)**가 공개돼 있다. 다만 결제 흐름용이고 조회용이 아니다.
- **날짜별 승인 조회·정산 조회·단말기 승인 내역 조회 API는 공개 문서에서 확인되지 않았다.**

### 1-3. 단말기 승인 내역

- 학원 카드 단말기 매출은 KICC 가맹점용 웹·앱(예: 앱 스토어의 「EasyPay Biz」)에서 **사람이 로그인해 본다**. 공개 API는 확인되지 않았다.
- 이지페이 홈페이지의 「거래내역조회」는 결제한 사람(카드 소지자)이 결제일자·금액·승인번호로 한 건을 찾는 화면이다.

### 1-4. 항목별 요약

| 항목 | 결과 |
|---|---|
| 날짜별 승인(거래) 조회 | 공개 문서에 없음. 한 건 상태 조회(전일~당일)만 있음 |
| 정산 조회 | 공개 문서에 없음 |
| 단말기 승인 내역 | 공개 API 없음. 가맹점 웹·앱에서 사람이 조회 |
| 인증 방식 | 가맹점 ID(`mallId`) + Secret Key 기반 HmacSHA256 메시지 인증(승인·취소). Secret Key는 영업 담당자 발급 |
| 호출 한도 | 공개 문서에서 확인 못 함. 응답 대기 30초 권장만 있음 |
| 테스트 환경 | PG 테스트 서버(`testpgapi`)와 간편결제 Playground 있음(결제용) |

### 1-5. 출처

- 거래상태 조회: https://developer.easypay.co.kr/change-inquiry/transactionStatusInquiry
- 결제(승인·취소·상태조회 목록): https://developer.easypay.co.kr/easypay/payment
- 취소 요청: https://developer.easypay.co.kr/change-inquiry/cancellationRequest
- 통합 승인 요청(HmacSHA256 규칙): https://developer.easypay.co.kr/integrated-api/approvalRequest
- 개발자센터 개요: https://developer.easypay.co.kr/easypay/easyPayOverview
- VAN 간편결제 승인: https://docs.kicc.co.kr/docs/van-payment/simple/approve-payment/
- VAN 간편결제 취소: https://docs.kicc.co.kr/en/docs/van-payment/simple/cancel/
- 간편결제 Playground: https://docs.kicc.co.kr/en/docs/sandbox/playground-simple/
- 메시지 인증 용어: https://docs.kicc.co.kr/en/docs/support/glossary/message-authentication/
- 소비자 거래내역조회 화면: https://www.easypay.co.kr/common/TradeCardAction.do
- 가맹점 앱: https://apps.apple.com/us/app/-/id1073805877
- 여신금융협회 가맹점 매출 API 포털: https://openapi.crefia.or.kr/main

## 2. 원장 결정(지킬 것)

- 학원마다 KICC와 **따로** 계약한다. F2R이 대신 계약하지 않는다.
- F2R은 **돈을 다루지 않는다**: 결제·환불·취소·송금을 코디가 하지 않는다. 그래서 KICC 연결은 **읽기 전용**만 한다.
- KICC 열쇠는 원장이 **금고**에 넣는다. 대화·서버 설정 파일·로그에 열쇠를 두지 않는다.

## 3. 금고에 넣을 값 (이름만)

KICC가 가맹점 조회 API를 열어 주면 아래 이름으로 금고에 저장한다. 실제 값은 원장이 금고 화면에만 넣는다.

| 이름 | 무엇 | 비고 |
|---|---|---|
| `KICC_MALL_ID` | 가맹점 ID(MID) | 학원별 |
| `KICC_SECRET_KEY` | 메시지 인증용 Secret Key | 영업 담당자 발급 |
| `KICC_TERMINAL_IDS` | 단말기 ID 목록(`tid`) | 단말기 승인 조회가 단말기 단위일 때 |
| `KICC_API_ENV` | `TEST` / `PROD` | 처음엔 TEST |
| (조회 전용 키가 따로 있으면) `KICC_INQUIRY_KEY` | 조회 전용 인증값 | 결제 키와 분리 발급을 요청 |

- 열쇠 보관: 「열쇠 한곳」(PR #1691, vault 우선 `ServiceKeys`)이 main에 들어오면 그것을 쓴다. 들어오기 전 구현이라면 환경변수로 받고 `TODO(ServiceKeys)`를 남긴다.
- **조회 전용 키**를 요청한다. 결제·취소 권한이 있는 키를 코디 쪽에 두지 않는다.

## 4. 지금 바로 되는 길 — 여신금융협회 카드매출 (이미 F2R에 있음)

- 여신금융협회 카드매출 자료는 **어느 VAN 단말기로 결제했든** 가맹점 카드 승인·매입을 모아 보여 준다. KICC 단말기 결제도 들어 있다.
- F2R 장부에 이미 있는 경로:
  - `easy_collection_sites`의 `CREFIA_CARDSALES` — 원장이 공식 사이트에 직접 로그인해 파일을 내려받는다.
  - `save_easy_site_rows` — 내려받은 카드 매출을 장부 거래(결제수단 「카드」, 수입)로 저장한다.
  - 자동 수집 클라이언트(`CrefiaCardsalesClient`/`CrefiaCardsalesAdapter`)도 있으나 이용기관 승인 전까지 막혀 있다([09_CARDSALES_PROVIDER_VERDICT](../easy/auto-collection/09_CARDSALES_PROVIDER_VERDICT_2026-09-21.md)).
- 그래서 **5절 대조 설계는 자료 출처와 무관하게** 장부의 「카드」 수입 거래를 쓴다. KICC 직접 API가 생기면 같은 장부 거래로 넣기만 하면 된다.

## 5. F2R에 맞추는 법 — 카드 승인 ↔ 수강료 청구 대조

### 5-1. 지금 대조가 하는 일

- `f2r_tuition_deposit_check` → `TuitionDepositMatchService`는 장부의 **계좌이체 입금**만 본다(`BANK_PAY_METHODS` = 계좌·계좌이체).
- 입금자 표시 코드(청구 링크의 `depositorCode`)와 금액이 맞으면 자동 기록, 아니면 「확인 필요」.

### 5-2. 카드 결제를 더할 때 (설계)

| 단계 | 내용 |
|---|---|
| 후보 | 장부의 수입·결제수단 「카드」 거래(카드 매출 내려받기, 나중엔 KICC 조회) |
| 짝 찾기 | 같은 학원(`businessId`)의 열린 청구 중 **남은 금액 = 승인 금액**, 승인일이 청구 링크 기간 안. 후보가 하나면 「추천」, 여럿이면 「여럿」 |
| 자동 기록 | **하지 않는다.** 카드 승인에는 입금자 코드가 없어 누구 돈인지 확정할 수 없다. 항상 `REVIEW` |
| 확정 | `f2r_tuition_deposit_decide`(CONFIRM/DISMISS) 초안 → 가린 이름·금액·승인일·「카드」 표시 → 원장 동의 → `f2r_confirm` |
| 결제수단 | 카드 짝을 확정하면 납부 기록의 결제수단은 「카드」로 남긴다(지금 `confirm`은 「계좌이체」로 고정 — 구현 때 바꿀 곳) |
| 두 번 잡기 방지 | 카드사가 통장에 넣는 정산 입금(은행 거래)은 수강료 입금이 아니다. 카드사 이름이 거래처인 은행 입금은 「카드 정산」으로 보고 청구에 짝짓지 않는다 |
| 취소된 승인 | 같은 승인번호의 취소 행이 있으면 후보에서 뺀다 |

### 5-3. 코디가 말하는 모습

- `f2r_tuition_status`(미납·일부) + 대조 결과(자동 기록 n, 카드 추천 m, 확인 필요 k)를 합쳐 한 줄:
  「이번 달 미납 3명, 카드 결제 확인 2건 — 확인할까요?」
- 카드 추천 카드: 가린 이름 · 청구 월 · 남은 금액 · 승인일 · 카드사 · 승인번호 끝 4자리. [맞아요] [아니에요].
- 규칙·낱말 목록으로 말을 정하지 않는다. 코디는 도구가 준 숫자를 보고 스스로 말한다.

### 5-4. 나중에 KICC 조회 도구가 생기면 (모양만)

- 도구: `f2r_kicc_approvals {from, to, businessId?}` — 읽기 전용.
- 돌려줄 것: 승인일시·금액·할부·카드사·**가린 카드번호**(앞 6·뒤 4 외 `*`)·승인번호·단말기 별칭·취소 여부.
- 열쇠가 없으면: 오류 대신 「KICC가 아직 연결되지 않았습니다. 금고에 KICC 열쇠를 넣으면 볼 수 있어요」와 금고 화면 주소.
- 학원 범위: 로그인한 원장의 학원 열쇠로만 부른다. 다른 학원 `businessId`는 거절.
- 저장: 조회 결과는 대화에만 쓰고, 원장이 원하면 장부 거래로 저장(기존 `save_easy_site_rows`와 같은 확인 흐름).

## 6. 개인정보

- 카드번호는 **처음부터 가린 값만** 받고 저장한다. 전체 번호가 오면 받자마자 가리고 원본은 버린다(메모리에도 남기지 않음, 로그 금지).
- 저장하는 것: 승인번호, 금액, 승인일시, 카드사, 가린 번호. 카드 소지자 이름은 저장하지 않는다.
- 학생과의 짝은 원장이 확정한 뒤에만 남긴다.
- 외부 비서에는 넘기지 않는다([CODI_CHIEF_OF_STAFF_r1](CODI_CHIEF_OF_STAFF_r1.md) §6).

## 7. 사람이 하는 일

- 결제 취소·환불·부분 취소
- 정산 금액 이의·차액 문의
- KICC 계약·조회 키 발급 신청·해지
- 카드 결제와 청구의 짝 확정(코디는 추천만)

## 8. 원장이 KICC에서 받아 올 것

1. **가맹점 대상 「거래(승인) 내역 조회 API」가 있는지**, 있다면 연동 문서. 조건: 날짜 범위(최소 한 달)로 우리 가맹점의 모든 승인·취소 목록.
2. **단말기(VAN) 승인 내역**도 같은 API로 오는지, 단말기 ID 단위인지.
3. **정산(입금 예정·입금 완료) 조회 API** 유무.
4. **조회 전용 인증값** 발급 가능 여부(결제·취소 권한 없는 키). 인증 방식(HmacSHA256 / 토큰)과 IP 등록 필요 여부.
5. **계약 형태**: 우리 학원 가맹점 계약에 API 조회가 포함되는지, 별도 신청·수수료가 있는지.
6. **호출 한도**(분·일)와 조회 가능 기간(과거 몇 개월).
7. **테스트 환경**: 조회 API용 테스트 서버·테스트 가맹점 ID.
8. 카드번호가 **가려진 상태**로 오는지.
9. 가맹점 ID(MID)·단말기 ID — 금고에만 넣는다(대화·메일로 F2R에 보내지 않음).

> KICC가 조회 API를 주지 않으면: 4절 길(카드매출 내려받기)로 충분히 같은 말을 할 수 있다. 여신금융협회 이용기관 승인이 나면 자동 수집으로 바뀐다.

## 9. 구현 순서 (KICC가 조회 API를 줄 때)

1. 5-2 카드 후보 대조(자료 출처 무관) — 마이그레이션 없이 `REVIEW` 사유 값 추가로 가능한지 먼저 확인. 스키마가 바뀌면 `db/migration` 다음 번호(열린 PR 확인 필수, [WORKFLOW.md](../WORKFLOW.md) §4) + Entity + [DOMAIN.md](../DOMAIN.md).
2. KICC 읽기 클라이언트(금고 열쇠, 조회 전용) + `f2r_kicc_approvals`.
3. 시험(given/when/then): 열쇠 없음 → 「연결 안 됨」 안내 · 카드번호 가림 · 다른 학원 거절 · 카드 짝은 `f2r_confirm` 전 기록 0건.

## 관련

- [CODI_CHIEF_OF_STAFF_r1](CODI_CHIEF_OF_STAFF_r1.md) · [M3B_LEDGER_SPEC_r1](M3B_LEDGER_SPEC_r1.md) · [EASY_LEDGER_AUTOPILOT_r1](EASY_LEDGER_AUTOPILOT_r1.md)
- 카드매출 경로 판정: [09_CARDSALES_PROVIDER_VERDICT_2026-09-21](../easy/auto-collection/09_CARDSALES_PROVIDER_VERDICT_2026-09-21.md)
- 열쇠 한곳: PR #1691
