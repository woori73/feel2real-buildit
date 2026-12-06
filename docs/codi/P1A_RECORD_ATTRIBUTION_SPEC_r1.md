# F2R 학원 기록 정확 귀속 — P1-A 빌드 스펙 r1

2026-11-28 KST · 차원연산4(기획·검수) · 구현 인계용 · 전제: Phase 1(안내문 계량, V1145 main 반영) 원칙 확장
근거: 코디네이터 코드맵(읽기 전용 탐색). 패키지 `src/main/java/f2r/tutor_solution/private_tutor_solution_back/domain/coordinator/`, 진입 `domain/mcp/`.

## 0. 범위 (딱 이것만 — 현재 코드의 실제 약점만 보강)
현 코디네이터(draft→confirm, token=`planHash` SHA-256, `requestId` 멱등)는 **출결·수강료에서 이미 견고**하다:
- 출결: `requestId` 멱등 + `activeEventOn`(draft·execute 2중) + 기록 후 재조회 검증.
- 수강료: `requestId` 멱등 + BILL 월 중복검사 + PAY 낙관검사(`beforePaid`).
→ **이 둘은 건드리지 않는다(관찰만 추가).** P1-A는 "정확 귀속"의 **실제 구멍 3곳만** 외과적으로 메운다.

| # | 구멍(코드 근거) | 위험 |
|---|---|---|
| **G1** | **동명이인 하드 가드 부재** — `CoordinatorService.searchStudents`의 `duplicateName`·학년/반 안내는 **note(권고)뿐**. 쓰기 draft `requireStudent()`는 **"사용자가 후보 중 고른 studentId"임을 강제하지 않음** | 모델이 조용히 틀린 `studentId` 선택 → **오귀속** |
| **G2** | **채점 멱등·신원확인 약함** — `f2r_grading_save`는 dedup 없음·confirm 우회(고정 `gradingId` 덮어쓰기), `f2r_record_change{GRADING}`은 **내용 dedup 없음**(다른 `requestId`=중복 채점행). 저장 전 **귀속 학생 신원 확인 표면 없음** | **중복 채점행** · 틀린 학생 학생부 귀속을 사람이 못 잡음 |
| **G3** | **귀속 관찰 부재** — 각 쓰기가 실제로 어떤 `studentId/classId/paymentId`에 묶였는지 **일관 기록·요약 표면 없음** | 오귀속을 confirm 단계에서 잡기 어려움 |

## 1. 불변식 (목표)
모든 F2R 쓰기 기록은 **정확한 학생·반·과목·날짜·거래**에 묶이고, **동명이인은 사용자의 명시 선택으로만** 확정되며, **같은 실제 사건은 중복 기록되지 않는다(멱등)**. 사람이 confirm 전에 **가린 신원으로 귀속 대상을 눈으로 확인**한다.

## 2. 구현 — 3개 훅 (최소 변경, 근거 파일 명시)

### G1 — 동명이인 하드 가드 (오귀속 차단, 서버 검증형)
- 지점: `CoordinatorService.searchStudents`(lines 100–126) + 쓰기 `prepare()`의 `requireStudent()`(`CoordRecordActions`/`CoordTuitionActions` 및 attendance 인라인).
- 변경(권고→강제, **동명이인에서만** 작동):
  1. 쓰기 대상 `studentId`의 이름이 그 business 안에서 **≥2명 공유**(동명)일 때, 쓰기 호출(`f2r_record_change`·`f2r_attendance_mark`·`f2r_tuition_change`)은 **식별 근거 필드**(예: `studentGrade`+`studentClass`, 또는 검색이 준 compact `studentRef`)를 **필수**로 요구한다.
  2. 서버가 그 식별 근거가 **해당 `studentId`의 실제 학년·반과 일치**하는지 검증. **불일치/누락 → draft 거부(409) + 후보 목록**("동명이인입니다 — 학년·반으로 고르세요")을 에러로 반환 → 모델이 **반드시 사용자에게 되묻게** 된다.
  3. **단일 매치(동명 없음)는 종전대로 통과**(마찰 0).
- 원칙: 서버가 검증 가능한 최소 신호(학년·반)만 요구. 모델이 후보를 실제로 본 경우에만 그 값을 채울 수 있음.

### G2 — 채점 귀속 멱등 + 신원 확인
- `f2r_record_change{GRADING}` **내용 dedup**: 채점 사건 키 = `(businessId, studentId, lessonDate 또는 examRef, source)` **유니크 가드**(Phase 1의 `request_key` 패턴 재사용) → 같은 채점 사건은 **1건**. 다른 `requestId`라도 같은 사건이면 기존 기록 반환.
- `f2r_grading_save`: 고정 `gradingId` 덮어쓰기 자체는 유지하되, **동일 결과 재저장은 no-op**(감사 잡음 방지), 그리고 저장 **직전 summary에 귀속 학생 신원 표면**.
- 공통: 채점 쓰기의 **confirm/summary에 `가린 이름·학년·반·과목·날짜`** 표시 → 원장이 **틀린 학생**을 눈으로 차단.

### G3 — 귀속 관찰 원장 (audit, 기존 패턴 재사용)
- **새 테이블 지양**: 기존 `coord_job_events` 감사 이벤트에 **bound target(`studentId/classId/paymentId`) + 가린 신원 스냅샷**이 항상 담기도록 보강. 불가피할 때만 경량 원장 추가.
- 관찰 전용(G1/G2 외 집행 없음).

## 3. 비범위 (명시)
- 출결·수강료의 **기존 2중 멱등·낙관검사 변경 금지**(이미 견고 — 회귀만 보장).
- 물리적 오탑재(원장이 틀린 학생 학생부에 사진 업로드) **자동교정 불가** → G2 신원 표면으로 **사람이 잡게**만 한다.
- 실제 결제·송금 — 종전대로 안 함.
- 보안(개인정보 암호화·접근통제·감사 강화)·앱 빠른로그인 = **후속 P1 슬라이스**(이 스펙 아님).

## 4. 검수 기준 (given/when/then, 연산4) — 전부 PASS해야 완료
1. 동명이인 2명 중 쓰기 → **식별정보 없으면 409 + 후보목록**, 올바른 식별정보면 정확 귀속.
2. 동명이인에 **틀린 학년·반** 식별정보 → **거부**(오귀속 차단).
3. **동명 없는 단일 학생** → 종전대로 **마찰 없이** 통과.
4. **같은 채점 사건 2회**(같은 student+date/examRef) → **1건**(dedup), 중복 채점행 없음.
5. 채점 confirm/summary에 **가린 이름·학년·반·과목·날짜** 표시(귀속 확인 가능).
6. **출결·수강료 기존 멱등·낙관검사 회귀 무손상**(기존 테스트 그대로 통과).
7. 귀속 감사: 각 쓰기 이벤트에 **bound target id + 가린 신원 스냅샷** 기록.
> given/when/then 단위테스트 필수(CLAUDE.md). 민감정보(실명·연락처·사진) 저장 금지 — 신원은 **가린 이름**만.

## 5. 마이그레이션 번호 (주의 — WORKFLOW §4)
- 스키마 변경(G2 유니크 가드 등)이 필요하면 **다음 순차 V번호**. 현재 main=**V1145**(Phase 1). **SIP PR #1247이 V1146 예정**이므로, P1-A 마이그레이션은 **머지 시점에 빈 번호를 확인해 할당**(V1146/V1147…)하고 중복·역행 금지.
- **마이그레이션 최소화 우선**: G1은 무스키마(검증 로직), G3는 `coord_job_events` 재사용 → 가능하면 G2 유니크 가드 1개로 한정.

## 6. 분담
- **구현**: Codex — 스키마 변경 시 V파일 + Entity + `docs/DOMAIN.md` **3동기**. 변경은 §2 3훅으로 한정(외과적).
- **검수**: 차원연산4 — §4 7항목 PASS/NEEDS_CHANGES.
