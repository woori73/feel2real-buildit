# 첫날 세팅 코디 — 학생 명단 일괄 등록 · 학생별 수강료 · 말로 청구·입금 확인 · 세팅 점검 (Codex 작업 지시서 r2)

> 원장 지적 2026-12-05: 「다른 사용자가 코디로 출결·장부를 활용하려면 학원정보와 학생부·장부 기본 사항을 F2R에 기록해야 코디가 읽고 기능을 함」
> 원장 결정 2026-12-05: **수강료는 반별이 아니라 학생별**로 정한다.
> 원장 결정 2026-12-05(r2): 청구는 **PG를 거치지 않는다**(수수료 약 3.4%). 1단계는 청구서 링크 + 원장 카톡 공유 + 통장 장부 입금 자동 대조, 카드는 2단계 밴사 직가맹 제휴 후.
> 작성: 차원연산4. 구현: Codex. 검수: 차원연산4. 머지는 원장 「머지」 지시로만.

## 0. 배경 — 지금의 벽

| 기본 자료 | 현재 | 문제 |
|---|---|---|
| 학원 정보 | 가입 시 `academyName` → 학원·Easy 사업체 자동 생성 | 없음 |
| 학생 명단 | `f2r_student_change {action:CREATE}` 1명씩 → `f2r_confirm` | 50명이면 50번 승인 |
| 반 배정 | `f2r_class_change` 1명씩 | 같은 문제 |
| 수강료 | `f2r_tuition_change {action:BILL}` 학생·월마다 | 기본 수강료 개념 없음 → 매달 학생 수만큼 청구 |
| 장부 | `save_easy_site_rows` | 없음 |

## 1. 완료 기준

### A. 학생 명단 일괄 등록 (최우선)
1. 원장이 출석부 사진·엑셀·카톡 명단을 Claude에 주면, Claude가 읽어서 새 MCP 도구 **`f2r_student_import`** 한 번으로 초안을 만든다.
   - 입력: `requestId`, `businessId`(사업체가 여럿일 때), `rows[]`(최대 100행): `{name(필수), school, grade, enrolledOn, className, monthlyFee, memo}`
   - 출력(아직 기록 안 함): 행별 상태 `NEW`(새 학생) / `EXISTS`(같은 이름·학년이 이미 있음 → 건너뜀) / `CHECK`(이름 비었음·학년 범위 밖·같은 이름이 명단 안에 두 번 등 → 저장 안 함, 이유 표시), 가린 이름(김○수)·학년·반·기본 수강료, 합계(`새 학생 n명 · 반 배정 m건 · 기본 수강료 k명`), `planHash`, `jobId`
2. 원장이 표를 보고 동의하면 **`f2r_confirm` 한 번**으로 `NEW` 행만 한 트랜잭션에 저장한다.
   - 학생 등록 + (className이 있으면) 그 반에 배정(반이 없으면 같은 트랜잭션에서 반 생성, 요일은 비워 둠) + (monthlyFee가 있으면) 학생별 기본 수강료 저장
   - 같은 `requestId`·`planHash` 재확정은 「이미 기록됨」(멱등). 10분 안 `f2r_undo`로 이번 일괄 등록 전체를 되돌릴 수 있다(학생은 WITHDRAWN이 아니라 이번에 만든 행 삭제, 다른 기록이 붙었으면 되돌리기 거부·사유 표시).
3. 이름은 추측하지 않는다. 사진에서 읽기 어려운 글자는 Claude가 `CHECK`로 보내도록 도구 설명에 적는다. 연락처(학생·학부모 전화)는 이 도구로 받지 않는다(입력 필드 없음).

### B. 학생별 기본 수강료 + 월 청구 → 청구서 링크 → 입금 자동 확인 (r2: 원장 결정 반영)

> 원장 결정 2026-12-05: PG(결제대행) 경유는 수수료(약 3.4%)가 커서 쓰지 않는다. 카드는 학원 단말기와 같은 **카드사 직가맹(밴사) 구조**만 검토(2단계 D). 그 전까지 **계좌 입금 + 장부 자동 대조**로 간다.
> 이미 있는 것(코드 확인): V1141 `easy_tuition_bill_links`(청구 링크, 토큰 해시만 저장, 입금자 확인번호 4자리), `easy_tuition_deposit_matches` + `TuitionDepositMatcher`(번호+금액/이름+금액 자동 기록, 애매하면 확인 목록), 웹 `/easy/billing`·학부모 `/pay/{토큰}`. 설계: [TUITION_PAYMENT_DESIGN.md](../easy/payment/TUITION_PAYMENT_DESIGN.md). **이번 작업은 이것을 코디(MCP)로 말 한마디에 쓰게 잇는 것**이다. 대조 규칙·링크 형식은 바꾸지 않는다.

1. **학생별 기본 수강료**: `easy_students`에 `monthly_fee BIGINT NULL`(0 이상, 원 단위, NULL=미설정). `f2r_student_change {action:UPDATE}`에 `monthlyFee`(변경·해제), A 일괄 등록에서도 설정. 반별 수강료는 만들지 않는다.
2. **월 청구 + 청구서 링크 일괄** — 새 도구 `f2r_tuition_bill_month {requestId, businessId, month(YYYY-MM), withLinks(기본 true), dueDays(기본 14, 최대 60)}`
   - 초안: 재원(ENROLLED)이고 `monthly_fee`가 있는 학생의 그 달 청구. 이미 그 달 청구가 있으면 `EXISTS`(금액 덮어쓰지 않음, 남은 금액이 있고 ACTIVE 링크가 없으면 링크만 새로 만듦), 미설정은 `NO_FEE` 목록(청구 안 함).
   - 받는 계좌: 그 사업체의 **가장 최근 청구 링크 계좌(은행·계좌·예금주)를 재사용**. 처음이라 없으면 초안에 `needsBankAccount=true`를 돌려주고, Claude가 원장에게 한 번 물어 `bankName·bankAccountNo·bankAccountHolder`를 같은 도구에 넣어 다시 부른다(새 테이블·컬럼 없음). 계좌는 학부모에게 보여 주는 학원 수납 계좌이며 비밀번호 등은 받지 않는다.
   - 요약: `12월 청구 n명 · 합계 ○○○원 · 링크 n개 · 이미 청구 m명 · 수강료 미설정 k명 · 받는 계좌 ○○은행 ****1234`
   - `f2r_confirm` 한 번으로 한 트랜잭션: 청구 행 생성 + 학생별 링크 생성(`TuitionBillLinkService.create` 재사용). 실제 결제·송금·문자·알림톡 발송은 하지 않는다.
   - 확정 결과: `sendPageUrl` 하나(아래 3).
3. **카톡으로 보내기 화면** — `GET /easy/billing/send/{batchId}` (로그인한 그 학원 원장만, 24시간 유효)
   - 학생별 한 줄: 가린 이름·금액·확인번호·「카톡으로 보내기」 버튼(Kakao 공유 SDK, 기존 `naesintest/invite_card.html` 방식). 원장이 카톡에서 학부모를 직접 고른다. **F2R은 학부모 연락처를 받지도 보내지도 않는다.**
   - 링크 원문을 다시 보여 주려면 원문이 필요하므로, 이번 묶음의 토큰 원문만 `StudentInviteCipher`와 같은 방식(AES-GCM, 기존 키 관리 재사용)으로 **암호화해 24시간만** 보관하고 지난 뒤 지운다(새 컬럼은 링크 테이블에 `share_token_enc VARBINARY NULL`, `share_until DATETIME NULL` — 마이그레이션 다음 순번). DB 평문 저장 금지는 그대로.
   - 버튼을 누른 행은 「보냄」 표시(브라우저 저장만, 서버 기록 없음).
4. **입금 자동 확인** — 새 도구 `f2r_tuition_deposit_check {requestId, businessId, month?}`
   - 기존 `TuitionDepositMatchService` 대조를 실행하고 결과를 돌려준다: `자동 기록 n건(가린 이름·금액) · 확인 필요 m건(사유) · 미납 k명`.
   - 자동 기록 규칙은 웹과 같다(유일한 번호+금액 / 이름+금액만 자동). 확인 필요 건은 원장이 대화에서 「김○수 맞아」라고 하면 `f2r_tuition_deposit_decide {matchId, decision: CONFIRM|DISMISS}` 초안 → `f2r_confirm`.
   - `save_easy_site_rows`로 통장 거래를 저장한 직후 응답에 「입금 확인도 할까요? → f2r_tuition_deposit_check」 안내 한 줄을 붙인다(자동 실행은 하지 않음).
   - 대상 입금은 기존 규칙 그대로(수입·계좌/계좌이체, 링크 생성일~기한).
5. 카드로 받고 싶은 학부모: 지금처럼 결제선생 바로가기(기존 §3.4)를 학부모 화면에 두지 않는다 — 원장 화면에만 둔다(변경 없음). 카드 납부는 원장이 「김○수 카드로 냈어」 → 기존 `f2r_tuition_change` 납부 기록.

### C. 세팅 점검
1. 새 읽기 도구 **`f2r_setup_status`**: 학원·사업체 연결 여부, 재원생 수, 반 수, 반 미배정 학생 수, 기본 수강료 미설정 학생 수, 이번 달 청구 여부, 최근 장부 수집일.
2. 각 항목에 `next`(다음에 원장이 할 말 예시)를 붙인다. 예: 학생 0명 → 「출석부 사진이나 명단을 보내 주세요」, 수강료 미설정 5명 → 「학생별 수강료를 알려 주세요(예: 김민수 30만 원)」.
3. MCP `initialize` instructions에 「원장이 '뭐부터 해?'·'처음인데'라고 하면 `f2r_setup_status`부터」를 한 줄 추가.

### D. 2단계 자리 — 카드 직가맹(밴사) 연동 (이번에는 만들지 않음)
- 제휴 대상 1순위 KICC(이지톡페이), 2순위 결제선생 파트너 API. 원장이 문의 중. **PG 방식(`FakeTuitionPaymentGateway` 경로)은 실제 대행사로 붙이지 않는다.**
- 이번 작업에서 할 것은 없다. 다만 3의 보내기 화면·학부모 `/pay` 화면에 카드 버튼을 넣지 말 것(제휴 전 혼란 방지).
- 제휴가 되면 별도 지시서로: 학원 가맹점 번호 연결(권한 위임) → 링크에 「카드 결제」 → 결과 통지(웹훅)로 납부 자동 기록. 돈은 카드사 → 학원 계좌 직행, F2R은 돈을 거치지 않는다.

## 2. 지킬 것
- 승인 전 「기록했다」 금지. 초안 → 요약 그대로 보여 주기 → 원장 동의 → `f2r_confirm`(기존 패턴).
- 자기 학원(사업체)만. 기존 학원 소유권·사업체 접근 검사 재사용(P1-A).
- 응답에는 가린 이름만. 서버 로그에 명단 원문·사진 내용을 남기지 않는다.
- 도구 범위(scope): A·B는 `coord:draft`, C는 읽기 전용으로 같은 scope. B의 청구·링크·입금 확인은 기존 청구 링크 스위치(`TuitionBillingSwitch`)가 꺼져 있으면 「청구 링크 기능이 꺼져 있습니다」로 거절. TUTOR·ADMIN 도구 목록(`ONBOARDING_COORD_TOOLS` 등)에 추가.
- 마이그레이션: `db/migration` 다음 순번(작업 시점 최신 번호 확인, `docs/WORKFLOW.md` §4). Entity + `docs/DOMAIN.md` 동시 수정.
- 한도: 일괄 등록 100행, 월 청구 300명. 넘으면 나눠 달라고 안내.

## 3. 테스트 (given/when/then)
- A: 새 학생·기존 학생·CHECK 행이 섞인 명단 → 초안 분류 / 확정 시 NEW만 저장·반 자동 생성·수강료 저장 / 재확정 멱등 / undo 전체 되돌림 / 다른 학원 사업체 거부 / 101행 거부
- B: 수강료 있는 학생만 청구 / 이미 청구된 달 건너뜀(남은 금액 있고 링크 없으면 링크만) / 미설정 학생 NO_FEE / 퇴원생 제외 / 합계 금액 정확 / 계좌 없음 → needsBankAccount / 최근 계좌 재사용 / 확정 시 청구+링크 한 트랜잭션 / 보내기 화면: 다른 학원 원장 403·24시간 뒤 만료·원문 평문 미저장 / 입금 확인: 자동 기록·확인 필요 분류가 웹과 동일, 같은 입금 두 번 기록 안 됨 / decide CONFIRM·DISMISS
- C: 빈 학원 → 모든 next 표시 / 세팅 완료 학원 → next 없음
- MySQL 통합 테스트 1개 이상(실제 unique key·트랜잭션)

## 4. 문서
- `docs/API.md`(새 MCP 도구 5개 `f2r_student_import`·`f2r_tuition_bill_month`·`f2r_tuition_deposit_check`·`f2r_tuition_deposit_decide`·`f2r_setup_status`, 보내기 화면), `docs/DOMAIN.md`(`monthly_fee`, 링크 `share_token_enc`·`share_until`), `docs/FLOWS.md`(첫날 세팅 + 말로 청구 → 카톡 공유 → 입금 확인 흐름), `docs/easy/payment/TUITION_PAYMENT_DESIGN.md` §6(MCP 연결 완료로 갱신), `docs/INDEX.md`(이 지시서 링크).

## 5. 범위 밖
- 학부모 연락처 수집(2026-12-05 원장 결정으로 [E 지시서](PARENT_PHONE_CODI_r1.md)에서 받기로 바뀜), 알림톡·문자 발송, PG 결제(수수료 문제로 제외), 카드 직가맹 연동(D, 제휴 후 별도) — 하지 않음.
- 입금 대조 자동 실행(통장 저장 시 안내만), 현금영수증 발급.
- 반별 수강료, 할인·형제 할인 규칙 — 필요해지면 별도.
