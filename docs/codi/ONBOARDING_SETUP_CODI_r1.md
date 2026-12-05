# 첫날 세팅 코디 — 학생 명단 일괄 등록 · 학생별 기본 수강료 · 세팅 점검 (Codex 작업 지시서 r1)

> 원장 지적 2026-12-05: 「다른 사용자가 코디로 출결·장부를 활용하려면 학원정보와 학생부·장부 기본 사항을 F2R에 기록해야 코디가 읽고 기능을 함」
> 원장 결정 2026-12-05: **수강료는 반별이 아니라 학생별**로 정한다.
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

### B. 학생별 기본 수강료 + 월 청구 일괄
1. `easy_students`에 `monthly_fee BIGINT NULL`(0 이상, 원 단위) 추가. NULL = 미설정.
2. `f2r_student_change {action:UPDATE}`에 `monthlyFee` 필드 추가(학생별 변경·해제). A의 일괄 등록에서도 설정.
3. 새 도구 **`f2r_tuition_bill_month`**: `{requestId, businessId, month(YYYY-MM)}` → 재원(ENROLLED) 학생 중 `monthly_fee`가 있는 학생의 그 달 청구 초안.
   - 이미 그 달 청구가 있는 학생(`uk_easy_pay_student_business_month`)은 `EXISTS`로 건너뜀(금액 덮어쓰지 않음)
   - 기본 수강료 미설정 학생은 `NO_FEE` 목록으로 따로 보여 줌(청구 안 함)
   - 요약: `12월 청구 n명 · 합계 ○○○원 · 이미 청구 m명 · 수강료 미설정 k명`
   - `f2r_confirm` 한 번으로 `easy_tuition_payments`에 일괄 생성. 실제 결제·송금·알림 발송은 하지 않는다.
4. 반별 수강료는 만들지 않는다(원장 결정).

### C. 세팅 점검
1. 새 읽기 도구 **`f2r_setup_status`**: 학원·사업체 연결 여부, 재원생 수, 반 수, 반 미배정 학생 수, 기본 수강료 미설정 학생 수, 이번 달 청구 여부, 최근 장부 수집일.
2. 각 항목에 `next`(다음에 원장이 할 말 예시)를 붙인다. 예: 학생 0명 → 「출석부 사진이나 명단을 보내 주세요」, 수강료 미설정 5명 → 「학생별 수강료를 알려 주세요(예: 김민수 30만 원)」.
3. MCP `initialize` instructions에 「원장이 '뭐부터 해?'·'처음인데'라고 하면 `f2r_setup_status`부터」를 한 줄 추가.

## 2. 지킬 것
- 승인 전 「기록했다」 금지. 초안 → 요약 그대로 보여 주기 → 원장 동의 → `f2r_confirm`(기존 패턴).
- 자기 학원(사업체)만. 기존 학원 소유권·사업체 접근 검사 재사용(P1-A).
- 응답에는 가린 이름만. 서버 로그에 명단 원문·사진 내용을 남기지 않는다.
- 도구 범위(scope): A·B는 `coord:draft`, C는 읽기 전용으로 같은 scope. TUTOR·ADMIN 도구 목록(`ONBOARDING_COORD_TOOLS` 등)에 추가.
- 마이그레이션: `db/migration` 다음 순번(작업 시점 최신 번호 확인, `docs/WORKFLOW.md` §4). Entity + `docs/DOMAIN.md` 동시 수정.
- 한도: 일괄 등록 100행, 월 청구 300명. 넘으면 나눠 달라고 안내.

## 3. 테스트 (given/when/then)
- A: 새 학생·기존 학생·CHECK 행이 섞인 명단 → 초안 분류 / 확정 시 NEW만 저장·반 자동 생성·수강료 저장 / 재확정 멱등 / undo 전체 되돌림 / 다른 학원 사업체 거부 / 101행 거부
- B: 수강료 있는 학생만 청구 / 이미 청구된 달 건너뜀 / 미설정 학생 NO_FEE / 퇴원생 제외 / 합계 금액 정확
- C: 빈 학원 → 모든 next 표시 / 세팅 완료 학원 → next 없음
- MySQL 통합 테스트 1개 이상(실제 unique key·트랜잭션)

## 4. 문서
- `docs/API.md`(새 MCP 도구 3개·필드), `docs/DOMAIN.md`(`monthly_fee`), `docs/FLOWS.md`(첫날 세팅 흐름), `docs/INDEX.md`(이 지시서 링크).

## 5. 범위 밖
- 학부모 연락처 수집, 알림톡·문자 발송, 실제 결제(PG) — 하지 않음.
- 반별 수강료, 할인·형제 할인 규칙 — 필요해지면 별도.
