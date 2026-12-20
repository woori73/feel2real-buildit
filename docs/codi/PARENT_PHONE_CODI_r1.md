# 학부모 번호 받기 — 암호화 저장·가린 표시·청구 알림톡 준비 (Codex 작업 지시서 E r1)

> 원장 결정 2026-12-05: **학부모 번호를 받는다.** 이 결정 전의 「F2R은 학부모 연락처를 받지 않는다」 원칙(ONBOARDING_SETUP_CODI_r1 5절, STUDENT_INVITE_KAKAO_SHARE_r1 범위 밖)은 이 문서로 바뀐다.
> 목적은 **수강료 청구 알림톡(KICC 이지톡페이, D안)** 하나다. 공지 알림톡 등 다른 용도는 이번 범위 밖이며 따로 정한다.
> 번호는 **Claude 대화(MCP)로 받지 않고 내보내지도 않는다.** 대화로 오가면 번호가 외부 AI를 거친다.

## 0. 지금 상태

| 위치 | 현재 | 문제 |
|---|---|---|
| `easy_students.parent_phone` VARCHAR(20) | 관리자 Easy 화면(`/api/admin/easy/students`)에서 평문 저장·조회 | 암호화 없음, 원장(TUTOR) 화면 없음 |
| `students.parent_phone`(학생 회원) | 학생 회원 프로필 | **이번 범위 밖**(손대지 않음) |
| MCP 도구 | 번호 필드 없음, 서버 안내문에 「학부모 연락처를 요구하지 마세요」 | 유지 |

## 1. 완료 기준

### E1. 암호화 저장
1. 새 마이그레이션 `V1166__easy_student_parent_phone_enc.sql`(작업 시점 main의 마지막 번호 다음으로, 중복·역행 금지 — WORKFLOW §4):
   - `easy_students`에 `parent_phone_enc VARBINARY(256) NULL`, `parent_phone_last4 CHAR(4) NULL`, `parent_phone_source VARCHAR(10) NULL`(`PARENT`|`TUTOR`|`LEGACY`), `parent_phone_consent_at DATETIME(6) NULL`, `parent_phone_updated_at DATETIME(6) NULL`.
   - 평문 `parent_phone` 컬럼은 이번에 지우지 않는다(다음 마이그레이션에서 삭제).
2. `ParentPhoneCipher`(AES-GCM, `StudentInviteCipher`와 같은 방식): 키는 환경변수 `PARENT_PHONE_ENCRYPTION_KEY`(32바이트 Base64). **JWT 비밀값으로 대신 만들지 않는다.** 키가 없으면 번호 저장·조회 기능만 꺼지고(503 + 「학부모 번호 기능 준비 중」) 앱은 정상 부팅한다. AAD는 `parent-phone/{studentId}`.
3. 정규화: 숫자만 남겨 `01[016789]` + 7~8자리(10~11자리)만 허용. 저장 값은 숫자만, 화면 표시는 `010-****-1234`.
4. 기존 평문 이전: 앱 시작 후 한 번 도는 이전 작업(멱등). `parent_phone`이 있고 `parent_phone_enc`가 비어 있으면 정규화 → 암호화 저장(`source=LEGACY`, `consent_at`은 비워 둠) → 평문 칸 NULL. 형식이 틀린 값은 옮기지 않고 평문만 지운 뒤 건수만 로그에 남긴다(번호 자체는 로그 금지). 키가 없으면 이전하지 않는다.
5. 기존 관리자 API(`EasyStudentRequest/Response.parentPhone`): 요청은 새 저장 경로로 보내고(`source=TUTOR`), 응답은 **가린 값만** 돌려준다. 평문 컬럼에는 더 이상 쓰지 않는다.

### E2. 학부모가 직접 입력 — 청구서 화면 `/pay/{token}`
1. 청구서 아래에 접힌 칸 하나: 「다음부터 알림톡으로 받기」 → 번호 입력 + 동의 체크 1개 + 「저장」.
   - 동의 문구(원장 확정 2026-12-20, `ParentPhones.CONSENT_TEXT`): 「수강료 청구 안내와 자녀 등·하원 안내를 받기 위해 학부모 휴대전화번호를 학원에 제공합니다. 발송은 알림 발송 업체(카카오 알림톡·문자)에 맡기며, 학생이 퇴원하면 지웁니다.」
2. `POST /pay/{token}/parent-phone` {phone, consent=true}: 링크 토큰이 열려 있을 때만, 그 청구의 학생에만 저장(`source=PARENT`, `consent_at=now`). 같은 토큰에서 10분에 5회 넘게 시도하면 429.
3. `POST /pay/{token}/parent-phone/delete`: 학부모가 직접 지운다(enc·last4·consent 모두 NULL).
4. 이미 번호가 있으면 「알림톡 받는 번호 ****1234 · 바꾸기 · 지우기」만 보여 준다.
5. 응답·로그·오류 메시지에 번호를 넣지 않는다.

### E3. 원장이 입력 — F2R 화면
1. 새 화면 `GET /codi/parent-phones`(ADMIN·TUTOR, 사업체 권한은 `EasyTutorAccessService.requireAllowedBusiness`): 재원생 목록에 가린 이름·학년·「번호 있음 ****1234 / 없음」, 학생마다 입력칸·저장·지우기.
2. 붙여넣기 한 번에 넣기: 「이름 번호」 줄들을 붙여넣으면 미리보기(이름이 한 명과만 맞으면 OK, 동명이인·없음은 「확인 필요」로 저장 안 함) → 「저장」 한 번. 최대 300줄.
3. 원장 입력은 `source=TUTOR`. 화면에 한 줄: 「학부모에게 청구 안내 목적을 알리고 받은 번호만 넣어 주세요.」
4. 코디 앱 「시작하기」에는 단계를 늘리지 않는다. 학생 단계 완료 뒤 학생 화면에 이 화면 링크만 둔다(원장 지시: 단계·설명 최소).

### E4. 대화(MCP)·외부로 내보내지 않음
1. MCP 도구는 번호를 받지도 돌려주지도 않는다. 학생 조회류 결과에 `parentPhone: "있음(1234)"|"없음"`만 넣을 수 있다.
2. `f2r_student_import`·`f2r_student_change` 입력 스키마에 번호 필드를 추가하지 않는다(`additionalProperties:false` 유지).
3. 서버 안내문 「학부모 연락처를 요구하지 마세요」 유지 + 한 줄 추가: 「학부모 번호는 원장이 F2R 화면(/codi/parent-phones)이나 학부모가 청구서 화면에서 직접 넣습니다.」

### E5. 지우기
1. 학생이 퇴원(WITHDRAWN)하면 같은 트랜잭션에서 번호 칸을 모두 NULL로.
2. 학생 삭제(일괄 등록 되돌리기 포함)도 행과 함께 사라진다.

### E6. 쓰는 곳(이번에는 자리만)
1. `ParentPhoneReader.forBilling(studentId)`: 동의(`consent_at`) 또는 원장 입력(`TUTOR`)인 번호만 복호화해 돌려준다. `LEGACY`는 원장이 화면에서 한 번 「확인」 저장해야 쓴다.
2. 실제 발송(KICC 알림톡)은 D안 지시서에서 붙인다. 이번에는 호출하는 곳이 없다.

## 2. 지킬 것
- 번호는 로그·예외 메시지·감사 기록·MCP 결과·화면 HTML 소스(가린 값 제외)에 남기지 않는다.
- 평문을 메모리 밖(캐시·세션·파일)에 두지 않는다.
- 다른 학원 학생의 번호를 읽거나 쓸 수 없다(사업체 권한 검사).
- 공개 화면(`/pay/**`)의 새 POST는 CSRF·rate limit·토큰 유효성 검사를 기존 `/pay/{token}/check`와 같은 수준으로.

## 3. 테스트 (given/when/then)
1. Cipher: 같은 번호 두 번 암호화 → 다른 암호문, 복호화 일치. 다른 studentId AAD로는 복호화 실패. 키 없음 → 기능 비활성 예외.
2. 정규화: `010-1234-5678`, `01012345678` OK / `02-123-4567`, `0101234`, 문자 섞임 거부.
3. 이전 작업: 평문 → enc·last4·LEGACY, 평문 NULL. 두 번 돌려도 그대로. 형식 오류 값은 평문만 지움.
4. `/pay/{token}/parent-phone`: 동의 없으면 400, 닫힌 토큰 404, 6번째 시도 429, 저장 후 화면에 `****5678`만. 지우기 후 모두 NULL.
5. `/codi/parent-phones`: 다른 학원 학생 저장 시도 403. 붙여넣기 동명이인 → 확인 필요로 저장 안 됨.
6. 퇴원 → 번호 칸 NULL.
7. MCP: 학생 조회 결과 JSON에 번호 숫자 7자리 이상 연속이 없음. 도구 입력 스키마에 phone 계열 필드 없음.
8. 기존 관리자 API 응답이 가린 값만 돌려줌.

## 4. 문서
- `docs/DOMAIN.md`: easy_students 새 컬럼, 평문 칸 지움 예정.
- `docs/API.md`: `/pay/{token}/parent-phone`(+delete), `/codi/parent-phones`(+저장·붙여넣기 API), 관리자 학생 API 응답 가림.
- `docs/FLOWS.md`: 학부모 번호 받기 두 경로.
- `docs/WORKFLOW.md`의 비밀값 목록에 `PARENT_PHONE_ENCRYPTION_KEY`(값은 문서에 쓰지 않음).

## 5. 범위 밖
- 실제 알림톡 발송(D안), 공지 알림톡, 문자 발송.
- 학생 회원 `students.parent_phone` 정리.
- 평문 `easy_students.parent_phone` 컬럼 삭제(다음 마이그레이션).

## 6. 운영 준비 (원장)
- EC2 `/etc/f2r/env`에 `PARENT_PHONE_ENCRYPTION_KEY`를 넣어야 기능이 켜진다. 키는 원장이 직접 만들어 넣고 채팅·PR에 쓰지 않는다.
- 학원 개인정보처리방침에 추가할 문구 초안(확정 전 검토 필요):
  > 수집 항목: 학부모 휴대전화번호 / 목적: 수강료 청구 안내, 자녀 등·하원 안내 / 보유 기간: 학생 퇴원 시까지(퇴원 시 지체 없이 파기) / 처리 위탁: 에프투알(F2R, 학원 관리 시스템 운영), 한국정보통신(KICC, 청구 알림톡 발송 — 발송 시작 시), 알림 발송 업체(등·하원 알림톡·문자 — 발송 시작 시)

> 2026-12-20 구현(V1255): E1(암호화·이전·관리자 API 가림)·E5(퇴원 시 지움)·E6(`ParentPhones.forPurpose`, 목적 BILLING·ATTENDANCE) 완료. 마이그레이션 번호는 V1166 대신 V1255. E2(청구서 화면 학부모 입력)·E3(원장 전용 화면)은 다음 단계.
