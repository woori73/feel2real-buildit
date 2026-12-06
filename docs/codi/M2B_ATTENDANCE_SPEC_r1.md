# 코디 M2-b — 「학원 업무」 출결 end-to-end 연결 빌드 스펙 r1

2026-11-29 KST · 차원연산4(기획·검수) · 구현 인계용 · 착수 조건: **M2-a 폴드6 PASS 후**
전제: 백엔드(출결 draft→confirm + P1-A 동명이인 하드 가드)는 **이미 main에 있음** → M2-b는 **앱↔REST 연결 + 동명이인 되묻기 UX**가 핵심. M2-a(안내문) 패턴을 그대로 따른다.

## 0. 범위 (딱 이것만 — 외과적)
앱 「학원 업무」에서 **말 → (동명이인이면 가린 후보 되묻기) → 출결 초안 → 원장 승인 → 기록 → 결과 표시**. 새 로직 최소화: **기존 coord 출결·P1-A G1 재사용**.
- 재사용(이미 있음): `CoordinatorService.requestAttendance`(초안)·`confirmFromChat`(기록)·`EasyAttendanceService.record`·`CoordStudentIdentity`(동명이인 가린 후보/서명 ref)·`activeEventOn`(중복 방지)·`undo`(10분).
- 신규(얇게): 앱이 부를 **대시보드 REST 레이어**(MCP가 아니라 WebView용) + 프론트 되묻기/승인 UI.

## 1. REST 설계 (M2-a `ParentNoticeController` 미러)
새 컨트롤러(예: `/api/dashboard/attendance`), `@PreAuthorize ADMIN/TUTOR` + `requireOwner` + `requireOrigin`(동일 출처) + 모델 호출 시 `AssistantModelBudget`.
1. **`POST /search`**: 이름 → 가린 후보 목록(`studentId`·가린 이름·학년·반·`studentRef`). 단일이면 후보 1. (= `searchStudents` 재사용.)
2. **`POST /preview`**: {선택 studentId + (동명이인이면)studentRef/학년·반, eventType(CHECK_IN·ABSENT·LATE·EARLY_LEAVE), occurredAt} → **출결 초안**(저장 안 함). 내부에서 `requestAttendance` → **동명이인 식별 누락/불일치면 `AMBIGUOUS_STUDENT`(409)+가린 후보** 반환(= P1-A G1). 중복이면 `ALREADY_RECORDED`. 응답: `requestId/jobId`, `planHash`, summary(가린 이름·학년·구분·시각).
3. **`POST /` (승인)**: {jobId, planHash, 동결된 요청} → `confirmFromChat` → `EasyAttendanceService.record`. **승인 시에만 기록.**
4. **`GET /today`**(선택): 오늘 등원/결석 요약 표시용.
> 민감정보: 가린 이름만. 실명·연락처 미반환.

## 2. 프론트 (M2-a `codi_notices.js` 패턴 그대로)
- **탭**: 「학원 업무」 안에서 안내문/출결 중 선택(또는 입력 의도 분기). 자유대화와 **격리 유지**.
- **되묻기 UI**: 409 `AMBIGUOUS_STUDENT` → **가린 후보(학년·반) 버튼 목록** 표시, 원장이 고름 → 그 `studentRef`로 preview 재요청. **임의 선택 금지**(모델이 아니라 사람이 고름).
- **승인 전 '기록됨' 금지**: preview = "초안입니다. 원장님이 승인하면 기록됩니다." 승인 submit에서만 기록.
- **멱등/격리/스테일 가드(M2-a 동일)**: 계정 변경 시 `clear()`, 늦은 응답 `version` 가드, 저장 유실 시 `jobId/planHash` 동결 후 재시도(= 중복 기록 0, `activeEventOn` 2중 안전), `pending/owner` 콜백 가드.
- **마스코트 포즈**: 처리 중/완료/오류 반응.

## 3. 비범위
- 출결 외 업무(장부·채점)는 M3. 음성 입력은 휴대폰 키보드 음성(앱 자체 STT 아님).
- 출결 테이블/계량 스키마 변경 **없을 것**(기존 사용). 불가피하면 **`V1148+`**(main=V1147).

## 4. 검수 기준 (given/when/then, 연산4) — 전부 PASS
1. **동명이인 "결석"** → 가린 후보 목록 반환 → 원장 선택 → **정확 귀속 기록**.
2. **식별정보 누락/틀림** → `AMBIGUOUS_STUDENT`(409)+후보, **기록 안 됨**.
3. **동명 없는 단일 학생** → 바로 초안(마찰 0).
4. **승인 전 '기록됨' 금지** → 승인 submit에서만 `EasyAttendanceService.record`.
5. **그날 같은 구분 중복** → `ALREADY_RECORDED`(중복 기록 0).
6. **격리·멱등**: 계정 변경 시 업무 입력 초기화 · 늦은 응답 덮어쓰기 방지 · 저장 유실 재시도 시 **단일 기록**(jobId/planHash·activeEventOn).
7. **undo 10분** → 출결행 superseded(삭제 아님).
8. **자유대화 격리** 유지(출결 데이터 무료 엔진 미투입).
> given/when/then 단위테스트 + 360px 화면 시험 필수(M2-a와 동일 수준). 민감정보 미저장.

## 5. 제약
- dev 브랜치 `claude/happy-maxwell-3a487n`. **main 직접 머지 금지**(연산4 검수→PR). 스키마 변경 시 **V1148+**. 생성·검증 분리. 운영(8080) 무접촉.
- 완료 시 **연산4에 PR·커밋 통보 → 독립 검수** → 시험서버 배포 → 폴드6 검증.

## 분담
- 구현: Codex. 검수: 차원연산4(§4 8항목). 착수: **M2-a 폴드6 PASS 후.**
