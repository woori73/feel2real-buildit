## 학생 초대 (V1159)

- `users.codi_student_invite`가 NULL이면 기본 켜짐이다.
- `student_invite_batches`에 사업체, 선택 배정, 제목, 마감(KST), 카드 공유 만료와 링크 입장 만료(둘 다 10년 = 사실상 기한 없음, V1264. V1264는 원장 지시로 2026-12-23에 만든 링크도 끝낸다)를 UTC 기준으로 저장한다. `student_invite_links`는 대상 학생·가린 이름·상태와 학생 앱 코드 ID, 별도 난수 토큰의 SHA-256, AES-GCM 암호문을 저장한다.
- AES-GCM 키는 환경변수 `STUDENT_INVITE_ENCRYPTION_KEY`를 쓰며, 미설정이면 JWT 비밀에서 용도별 키를 파생하고 시작 로그에 경고를 남긴다. 매번 다른 nonce를 쓰고 카드·학생을 암호문에 묶는다.
- 24시간이 지나면 카드 조회 및 1분 주기 정리에서 암호문을 삭제한다. 첫 성공 입장, 7일 경과, 같은 사업체·학생에게 새 링크 발급 시 토큰 해시와 암호문을 정리한다. 학생 앱 접속 코드의 유효성은 계속 별도로 확인한다.

# 도메인 모델

## 코디 시연 학원 (V1237)

- 카톡 수강료 청구 시연(2026-12-16, 원장 승인)용 가명 학원. 데이터 마이그레이션만 있고 새 테이블·컬럼은 없다.
- 로그인 ID가 정확히 설정 `buildit.codi-demo.owner-login-id` 기본값인 Google 간편가입 계정 **한 개**에만 작동하고, 그 계정이 없으면(로컬·시험 DB) 아무것도 바꾸지 않는다. 멱등.
- 만드는 것: 그 계정 `users.role` STUDENT→TUTOR, `academies` 「시연 학원」(DRAFT·handle 없음·slug `codi-demo-{user_id}` — 공개 목록에 나오지 않음), `easy_businesses` `ACADEMY-{academy_id}` + `academy_easy_business_links`, 가명 학생 `easy_students` 「시연별」(학부모 번호 없음), `easy_tuition_payments` 2026-12 청구 1,200원(메모 `CODI_DEMO_ONLY`). 학생은 이 청구로 사업체에 묶인다(학생 원부 공유 규칙).
- 시연 학원 id: `buildit.codi-demo.academy-id`가 0보다 크면 그 값, 0이면 위 로그인 ID 계정(TUTOR)이 가진 학원(`CodiDemoAcademy`). 이 학원의 TUTOR 원장은 AcademyCraft 소속 연결 없이 F2R 학원 소유로 코디 학원을 정하고(`AcademyAssistantAdapter.codiOwnerAcademyId`), 초대·관리자 켬 목록 없이도 코디가 열린다(`CodiAppAccess`). 다른 학원·계정의 권한은 바뀌지 않는다.
- 지우기: 계정 탈퇴 시 학원·연결은 CASCADE. 사업체·학생·청구는 남으며 운영자가 수납 화면에서 정리한다(되돌릴 수 없는 일이라 자동 삭제하지 않음).

## 코디 전화 비서 통화 요약 — codi_call_summaries (V1172)

- ElevenLabs 전화 비서 통화 종료 webhook 한 건 = 한 행. `conversation_id`(UNIQUE, 재전송 중복 방지), `academy_id`, `caller_name`·`purpose`·`callback_time`(에이전트 분석 항목), `summary`(통화 요약), `caller_last4`(발신 번호 뒷 4자리만, 전체 번호·녹취·전사 원문은 저장하지 않음), `call_started_at`, `duration_secs`, `received_at`.
- 생성은 서명 검증된 webhook만, 조회는 그 학원 원장(코디 허용 학원)만. 화면 수정·삭제는 v1 시연판 범위 밖(필요 시 확인 처리·삭제 추가).

## 재원생 가입 승인 (V1143)

`enrolled_signup_approvals`는 재원생·사업체·승인자·확인 방식·안내 버전·승인 시각을 기록한다. 단회 코드와 승인 이메일은 검증용 해시로 보관하고 사용 시 지운다. 미사용 승인은 48시간 유효하고 철회·재발급·자동 만료를 지원한다. 사용 시 가입한 회원을 연결해 탈퇴 시 승인 기록도 삭제한다.

## Google 가입 프로필 (V1142)

`google_signup_profiles`는 회원 ID별 1행이고 탈퇴 시 함께 삭제한다. 학생은 학교·학년, 강사·원장은 학원명·과목·지역·연락처·사업자 여부, 학부모·일반은 유형과 안내 버전만 기록한다. Google 계정 식별자와 이메일 연결은 기존 `user_social_accounts`에 기록한다.

## TESTPREP 문항 배점 · 내신 실전 연습 (V1115·V1116)

- `tp_questions.points` INT NULL(V1115): 문항 배점. 내신 실전 연습(`kind='NAESIN'`)만 채우고 SAT·TOEFL 문항은 `NULL`. Entity `TpQuestion.points`.
- V1116: 압구정중 2학년 2026학년도 2학기 기말 대비 F2R 예상문제 16회분. `tp_exams` 16행(`TP-NAESIN-APM2-2602-R01`~`R16`, `kind='NAESIN'`, `time_limit_sec=7200`) + `tp_questions` 730행(1~10회·14~16회 40문항, 종합 11~13회 70문항, `section='EN'`, `task_type='NAESIN_MC5'`, ①~⑤ → `answer_key` A~E). 문항은 원본 문제지 PDF를 문항 단위로 자른 그림(`static/naesin/apgujeong-m2-2026-2/rNN/qNN.webp`, 공통 지문은 `pAA-BB.webp`)을 `prompt`/`body_text`에 `[[img:경로]]`로 담는다. 회차별 배점 합계 = 문제지 표지 총점.
- V1120: 신구중 2학년 2026학년도 2학기 기말 대비 F2R 예상문제 Lesson 7 1~5회·Lesson 8 6~10회. `tp_exams` 10행(`TP-NAESIN-SGM2-2602-R01`~`R10`) + `tp_questions` 400행(회당 40문항·100점). "모두 고르면" 문항은 `task_type='NAESIN_MC5_MULTI'`, `answer_key`는 `B,D`처럼 쉼표로 잇는다. 그림은 `static/naesin/singu-m2-2026-2/rNN/`.
- V1121: 신구중 2학년 2학기 기말 대비 F2R 예상문제 11회(Lesson 7·8 종합 Final). `tp_exams` 1행(`TP-NAESIN-SGM2-2602-R11`) + `tp_questions` 40행(100점, 모두 고르기 5문항). 그림은 `static/naesin/singu-m2-2026-2/r11/`.
- V1136: 신구중 2학년 2학기 기말 대비 F2R 예상문제 12회(Lesson 7·8 종합 Final 2회). `tp_exams` 1행(`TP-NAESIN-SGM2-2602-R12`) + `tp_questions` 40행(100점: 5점×3·4점×4·3점×3·2점×30, 모두 고르기 4문항 7·10·21·37번). 열 구성·시험 행 설정은 V1121과 같다. 그림은 `static/naesin/singu-m2-2026-2/r12/`(`q01`~`q40`, 공통 지문 9장). 스키마 변경 없음.
- V1137: 압구정중 2학년 16회 40번 해설 정리. V1116에서 해설 뒤에 함께 들어간 「기말고사 총정리 · 교사용」 글(약 3만 7천 자)을 잘라 내고 해설 본문만 남긴다(`tp_questions.explanation` 1행 UPDATE). 정답·배점·그림·스키마 변경 없음.
- V1127: 압구정중 1학년 2026학년도 2학기 기말 대비 F2R 예상문제 1~7회. `tp_exams` 7행(`TP-NAESIN-APM1-2602-R01`~`R07`) + `tp_questions` 280행(회당 40문항·100점, 2점×25·3점×10·4점×5, 모두 `NAESIN_MC5`). 그림은 `static/naesin/apgujeong-m1-2026-2/rNN/`.
- V1128: 압구정중1 2학기 기말 예상문제 2회 12번 해설 첫 줄의 발문을 다른 회와 같은 「밑줄 친 곳이 ⓐ와 같은 쓰임으로 사용된 것은?」으로 고침(문항 그림도 다시 만듦, 정답·배점 그대로). 스키마 변경 없음.
- V1117: 발음부호 문항 24개 해설 수정(정답 보기를 강세가 아닌 발음부호 오류로 바꿈, 정답·배점 그대로). 스키마 변경 없음.
- 내신 이용 범위: 일반 회원은 학교마다 1회만, 관리자·재원생(출결 학생부 `easy_students` ENROLLED와 이름 또는 휴대전화가 같은 회원)은 전 회차. 스키마 변경 없음(`NaesinAccessService`).
- 내신 채점: 섹션 `scaled` = 맞힌 문항 배점 합, `scaleMax` = 배점 합계. 화면 `/naesintest`는 [design/naesintest.md](design/naesintest.md).

## TESTPREP TOEIC 세트 (V1131~V1133)

- 스키마 변경 없음. 기존 `tp_exams`/`tp_questions`에 `kind='TOEIC'` 행만 추가한다. 설계: [design/testprep-toeic.md](design/testprep-toeic.md)
- AP 영어(2026-12-29, 스키마 변경 없음): `tp_exams.kind='AP'`, 시험 코드 `TP-AP-LANG-NN`, `time_limit_sec=11700`. `tp_questions` 48행 — `section='MC'` 45행(`AP_LANG_READING`/`AP_LANG_WRITING`, 같은 지문은 `body_text`를 똑같이 되풀이, 보기 4개), `section='ESSAY'` 3행(`AP_LANG_SYNTHESIS`/`AP_LANG_RHETORICAL`/`AP_LANG_ARGUMENT`, `auto_score=0`). 만드는 도구 `ops/testprep-ap`.
- AP 경제(스키마 변경 없음): 시험 코드 `TP-AP-MICRO-NN`·`TP-AP-MACRO-NN`, `time_limit_sec=7800`. `tp_questions` 63행 — `section='MC'` 60행(보기 5개), `section='ESSAY'` 3행(`AP_MICRO_FRQ`/`AP_MACRO_FRQ`, `auto_score=0`). 서술형 `explanation`의 `(a)(i) [1점] …` 줄이 채점 기준이고 줄 수가 만점이다(`ApFrq`). 서술형 답은 `tp_attempt_answers`에 글·그림 JSON으로 저장한다. 만드는 도구 `ops/testprep-ap/build_ap_econ_sql.py`.
- AP 미적분(스키마 변경 없음): 시험 코드 `TP-AP-CALCAB-NN`·`TP-AP-CALCBC-NN`, `time_limit_sec=11400`. `tp_questions` 48행 — `section='MC'` 42행(`AP_CALCAB_MC`/`AP_CALCBC_MC`, 보기 4개, 30~42번은 계산기 사용), `section='ESSAY'` 6행(`AP_CALCAB_FRQ`/`AP_CALCBC_FRQ`, 9점씩, 앞의 2문항은 계산기 사용). 글 속 `\(…\)`는 화면에서 수식으로 그린다. 만드는 도구 `ops/testprep-ap/build_ap_calc_sql.py`.
- AP 통계·심리학·화학·물리 1(스키마 변경 없음): 시험 코드 `TP-AP-<STAT|PSYCH|CHEM|PHYS1>-NN`. `section='MC'`(`AP_<과목>_MC`, 보기 4개) 다음에 `section='ESSAY'`(`AP_<과목>_FRQ`, 채점 항목마다 1점)가 이어진다. 문항 수·시간은 [API.md](API.md). 만드는 도구 `ops/testprep-ap/build_ap_set_sql.py`.
- V1321: `TP-SAT-FULL-01` SAT 실전 1회(실제 길이) — `tp_exams` 1행(`time_limit_sec=12600`, 화면은 모듈별 32·32·35·35분으로 끊는다) + `tp_questions` 98행(읽기·쓰기 27×2, 수학 22×2). 그림은 `static/testprep/img/sat_full01_q*.svg`. 스키마 변경 없음.
- V1322: `TP-AP-LANG-01` AP 영어 1회 — `tp_exams` 1행 + `tp_questions` 48행(객관식 45, 에세이 3). 발문의 `__글__`은 화면에서 밑줄로 보인다. 그림은 `static/testprep/img/ap_lang01_source_f.svg`. 스키마 변경 없음.
- V1323: `TP-SAT-FULL-02` SAT 실전 2회 — 1회와 같은 구성(98문항). 그림은 `static/testprep/img/sat_full02_q*.svg`. 스키마 변경 없음.
- V1324: `TP-AP-LANG-02` AP 영어 2회 — 1회와 같은 구성(48문항). 그림은 `static/testprep/img/ap_lang02_source_f.svg`. 스키마 변경 없음.
- V1325: `TP-SAT-FULL-03` SAT 실전 3회 — 1회와 같은 구성(98문항). 그림은 `static/testprep/img/sat_full03_q*.svg`. 스키마 변경 없음.
- V1326: `TP-AP-LANG-03` AP 영어 3회 — 1회와 같은 구성(48문항). 그림은 `static/testprep/img/ap_lang03_source_f.svg`. 스키마 변경 없음.
- V1327: `TP-SAT-FULL-04` SAT 실전 4회 — 1회와 같은 구성(98문항). 그림은 `static/testprep/img/sat_full04_q*.svg`. 스키마 변경 없음.
- V1328: `TP-AP-LANG-04` AP 영어 4회 — 1회와 같은 구성(48문항). 그림은 `static/testprep/img/ap_lang04_source_f.svg`. 스키마 변경 없음.
- V1335: `TP-AP-MICRO-01` AP 미시경제 1회 — `tp_exams` 1행 + `tp_questions` 63행(객관식 60, 서술형 3). 그림은 `static/testprep/img/ap_micro01_*.svg`. 스키마 변경 없음. 검수 기록 [design/testprep-ap-micro01-review.md](design/testprep-ap-micro01-review.md).
- V1336: `TP-AP-MACRO-01` AP 거시경제 1회 — `tp_exams` 1행 + `tp_questions` 63행(객관식 60, 서술형 3). 그림은 `static/testprep/img/ap_macro01_*.svg`. 스키마 변경 없음. 검수 기록 [design/testprep-ap-macro01-review.md](design/testprep-ap-macro01-review.md).
- V1337: `TP-AP-CALCAB-01` AP 미적분 AB 1회 — `tp_exams` 1행 + `tp_questions` 48행(객관식 42, 서술형 6). 그림은 `static/testprep/img/ap_calcab01_*.svg`. 스키마 변경 없음. 검수 기록 [design/testprep-ap-calc01-review.md](design/testprep-ap-calc01-review.md).
- V1338: `TP-AP-CALCBC-01` AP 미적분 BC 1회 — `tp_exams` 1행 + `tp_questions` 48행(객관식 42, 서술형 6). 그림은 `static/testprep/img/ap_calcbc01_*.svg`. 스키마 변경 없음. 검수 기록 [design/testprep-ap-calc01-review.md](design/testprep-ap-calc01-review.md).
- V1340: `TP-AP-STAT-01` AP 통계 1회 — `tp_exams` 1행 + `tp_questions` 46행(객관식 42, 서술형 4). 그림은 `static/testprep/img/ap_stat01_*.svg`. 스키마 변경 없음. 검수 기록 [design/testprep-ap-stat01-review.md](design/testprep-ap-stat01-review.md).
- V1341: `TP-AP-PSYCH-01` AP 심리학 1회 — `tp_exams` 1행 + `tp_questions` 77행(객관식 75, 서술형 2). 그림은 `static/testprep/img/ap_psych01_*.svg`. 스키마 변경 없음. 검수 기록 [design/testprep-ap-psych01-review.md](design/testprep-ap-psych01-review.md).
- V1342: `TP-AP-CHEM-01` AP 화학 1회 — `tp_exams` 1행 + `tp_questions` 67행(객관식 60, 서술형 7). 그림은 `static/testprep/img/ap_chem01_*.svg`. 스키마 변경 없음. 검수 기록 [design/testprep-ap-chem01-review.md](design/testprep-ap-chem01-review.md).
- V1343: `TP-AP-PHYS1-01` AP 물리 1 1회 — `tp_exams` 1행 + `tp_questions` 46행(객관식 42, 서술형 4). 그림은 `static/testprep/img/ap_phys101_*.svg`. 스키마 변경 없음. 검수 기록 [design/testprep-ap-phys01-review.md](design/testprep-ap-phys01-review.md).
- 타과목 디지털 모의고사(국어·수학·사회·과학)의 시험 코드 규칙(2026-11-22, 스키마 변경 없음): `tp_exams.kind='NAESIN'` + `exam_code` 머리 `TP-NAESIN-KOR-` / `TP-NAESIN-MATH-` / `TP-NAESIN-SOC-` / `TP-NAESIN-SCI-`. `PUBLISHED`면 `/learn`의 그 과목 탭에 나온다. 문항·채점은 내신과 같고, 이용 범위는 로그인한 회원 누구나 전 회차다(그림 폴더는 `kor-`/`math-`/`soc-`/`sci-`로 시작). 게시 계약: [learn-hub/README.md](learn-hub/README.md) 4장.
- TOEIC 파트·유형 묶음(2026-11-22, 스키마 변경 없음): 파트 = `tp_questions.task_type`, 유형 = `explanation` 맨 앞 `[…]` 꼬리표(괄호 안과 `PartN-` 머리를 뗀 이름). `/learn` TOEIC 탭과 `POST /api/testprep/attempts`의 `taskTypes`·`focusTag`가 이 값을 쓴다(`ToeicFocus`). 문항 번호 구간(`fromNo`·`toNo`)은 `order_no`(실제 TOEIC 번호)로 가른다 — Part 7 끝부분 = 176~200.
- V1131: `TP-TOEIC-FULL-01` 기출 유사 1회분 — `tp_exams` 1행(`time_limit_sec=7200`) + `tp_questions` 194행(듣기 Part 2 25·Part 3 39·Part 4 30, 읽기 Part 5 30·Part 6 16·Part 7 54). Part 1(사진 묘사)은 없다.
- V1135: 그림·표 문항(스키마 변경 없음) — `TP-TOEIC-FULL-01`에 Part 1 6행 INSERT(`TOEIC_P1`, `order_no` 1~6, 선 그림 SVG)와 그래픽 묶음 15행(62~70·95~100번) UPDATE, `tp_exams` subtitle·description UPDATE → 200행. `TP-SAT-PRAC-01`의 12·29·33·39번 UPDATE(그림 문항). 그림 파일은 `static/testprep/img/`.
- V1140: `TP-TOEIC-FULL-01` Part 1(1~6번)의 그림 줄을 선 그림 `toeic_full01_p1_0N.svg`에서 F2R이 AI로 만든 사진 `toeic_full01_p1_0N.webp`로 바꾸고, 해설의 '그림'을 '사진'으로, 세트 설명 문장을 고쳤다. 스키마 변경 없음.
- V1132·V1133: `TP-TOEIC-RC-01`, `TP-TOEIC-RC-02` 독해 추가 세트 — 각 `tp_exams` 1행(`time_limit_sec=4500`) + `tp_questions` 100행(Part 5 30·Part 6 16·Part 7 54).
- V1248·V1249: `TP-TOEIC-RC-03`, `TP-TOEIC-RC-04` 독해 추가 세트(원장 제공 원고) — 각 `tp_exams` 1행(`time_limit_sec=4500`) + `tp_questions` 100행(Part 5 30·Part 6 16·Part 7 54, `order_no` 101~200). 해설은 꼬리표·`정답 (X)`·오답 글자마다 이유·`포인트:` 줄. 검수 기록 [design/testprep-toeic-rc03-04-review.md](design/testprep-toeic-rc03-04-review.md).
- V1332: `TP-TOEIC-RC-05` 독해 추가 세트(F2R 제작) — `tp_exams` 1행(`time_limit_sec=4500`) + `tp_questions` 100행(Part 5 30·Part 6 16·Part 7 54, `order_no` 101~200). 스키마 변경 없음. 검수 기록 [design/testprep-toeic-rc05-review.md](design/testprep-toeic-rc05-review.md).
- V1333: `TP-TOEIC-RC-06` 독해 추가 세트(F2R 제작) — `tp_exams` 1행(`time_limit_sec=4500`) + `tp_questions` 100행(Part 5 30·Part 6 16·Part 7 54, `order_no` 101~200). 스키마 변경 없음. 검수 기록 [design/testprep-toeic-rc06-review.md](design/testprep-toeic-rc06-review.md).
- V1347: `TP-TOEIC-FULL-01` 듣기 100행의 `ko_help_json`(대본 해석·어휘)과 `explanation`(근거 문장을 “…”로)을 채움. 스키마 변경 없음.
- V1348: `TP-TOEIC-LC-01` 듣기 추가 세트(F2R 제작) — `tp_exams` 1행(`time_limit_sec=2700`) + `tp_questions` 100행(Part 1 6·Part 2 25·Part 3 39·Part 4 30, `order_no` 1~100). 스키마 변경 없음. 검수 기록 [design/testprep-toeic-lc01-review.md](design/testprep-toeic-lc01-review.md).
- V1349: `TP-TOEIC-FULL-01` 세트 설명을 녹음 음성에 맞춤. 스키마 변경 없음.
- V1304: `TP-TOEIC-DRILL-01`~`TP-TOEIC-DRILL-11` 단어·문법 10문제 연습 — 각 `tp_exams` 1행(`time_limit_sec=600`) + `tp_questions` 10행(Part 5, `order_no` 1~10). 스키마 변경 없음.
- `section` = `LISTENING`/`READING`, `task_type` = `TOEIC_P1`~`TOEIC_P7`, `order_no` = 실제 TOEIC 문항 번호(1~200), 듣기는 `audio_mode='TTS'`(대본을 브라우저 음성으로 읽음), `choices_json` 4개(Part 1은 빈 문자열 4개, Part 2는 빈 문자열 3개), `explanation` = 한국어 해설(`[유형] 정답 … 오답 …`), `ko_help_json`·`points`는 `NULL`.
- TOEIC 채점: 섹션 `scaled` = `5 + round(정답비율×98)×5`(5~495, F2R 내부 추정치), `scaleMax` = 495. `overall_band`는 `NULL`. `section_scores_json`의 영역 순서는 듣기 → 읽기.
- TOEIC 부분 응시(오답만 다시 풀기, `tp_attempts.question_ids_json`이 `NULL`이 아닌 응시): `section_scores_json`의 `scaled`·`scaleMax`를 비운다(`null`). 정답 수·정답률만 남는다.

## TESTPREP 문항 해설란 · Digital SAT 세트 (V1112·V1113)

- `tp_questions.ko_help_json` MEDIUMTEXT NULL(V1112): 해설란 한글 도움 자료 JSON `{translation, vocab: [[영어, 뜻]], solution, strategy}`. Entity `TpQuestion.koHelpJson`. 응시·복습 응답의 `koHelpJson`으로 내려가며, SAT·AP 시험 화면은 실전 1~2회에서 "해설"을 누를 때만 보여 준다(3회부터는 풀이 중 내려보내지 않음)(여는 동안 모듈 시간 정지).
- V1113: `tp_exams` 1행(`TP-SAT-MINI-01`, `kind='SAT'`, `time_limit_sec=7200`) + `tp_questions` 18행(`section` RW 10·MATH 8, `task_type` `SAT_RW_MC`/`SAT_MATH_MC`/`SAT_MATH_SPR`). 스키마 변경 없음.
- V1114: Practice Test Player에서 옮긴 SAT 세트 2개 — `TP-SAT-MINI-02`(영어 21문항), `TP-SAT-KO-01`(한국어 21문항, 해설란 첫 칸 `translationTitle: "영어 원문"`). 스키마 변경 없음.
- V1129: SAT 연습 세트 `TP-SAT-PRAC-01` — `tp_exams` 1행 + `tp_questions` 49행(RW 27·MATH 22, 실제 모듈 1개 길이). 공개 SAT 기출 9~11회의 유형·길이·난이도에 맞춰 F2R이 새로 쓴 문항. 스키마 변경 없음.
- V1130: iBT 연습 세트 `TP-PRACTICE-2026-SET09` — `tp_questions` 120행(기존 세트 02~08과 같은 줄 수). `COMPLETE_THE_WORDS`는 `body_text`에 문단, `READ_DAILY_LIFE`는 같은 글을 문항마다 되풀이하고 `prompt`에 질문, `BUILD_SENTENCE`는 고정 부분을 `prompt`에 둔다. 스키마 변경 없음.
- V1245·V1246: iBT 연습 세트 `TP-PRACTICE-2026-SET10`·`SET11` — 각 `tp_questions` 120행(세트 09와 같은 구성·묶음). `explanation`은 오답 노트에 그대로 보이도록 객관식은 「정답 (X) … / 근거: … / 오답 풀이 (A)…」로 정답 근거와 오답 보기별 이유를, 서술형·말하기는 채점 기준과 모범 답안을 한국어로 담는다. 스키마 변경 없음.
- V1247: 세트 10 28번(어휘 waive) 정답 선택지 `cancel` → `not charge`, 해설 첫 줄·근거 함께 수정(행 수·정답 글자 C 그대로).
- V1250: iBT(MINI·SET02~11)·SAT 해설 보강 — `explanation` 뒤에 CONCAT_WS로 덧붙임(기존 글·정답 불변). 정답만 있던 759문항에 한국어 `근거:`·`풀이:`·`오답:` 줄, 1,270문항에 어려운 낱말 뜻 줄 `[어휘] word 뜻 · …`. SET08 23번 해설의 요일 오기(Friday → Tuesday) 수정. 예비고1 2부 `round.json` 44문항(44·45번)에도 `[어휘]` 줄 추가.
- V1291·V1292·V1293: iBT 연습 세트 `TP-PRACTICE-2026-SET12`·`SET13`·`SET14` — 각 `tp_questions` 120행. Reading 50·Listening 47은 세트 11과 같은 구성·묶음, Writing·Speaking은 ETS 2026 공개 연습 시험(Test 3~5)과 같게 `BUILD_SENTENCE` 10 · `WRITE_EMAIL` 1 · `WRITE_DISCUSSION` 1 · `SPEAK_REPEAT` 7 · `SPEAK_INTERVIEW` 4. 인터뷰는 `audio_mode='TTS'`(면접관 대본 `Interviewer: …`을 듣고 답함). 객관식 `explanation`은 「정답 (X) … / 근거: "본문 인용" (해석) / 풀이: … / 오답 풀이 / (A) 이유 한 줄씩 / [어휘] …」, 말하기는 `대본:`·`해석:` 줄을 담는다. 복습 화면(`testprep_review.js`)은 학생이 고른 오답 보기 줄을 「내가 고른 (X)가 틀린 이유」 칸으로 따로 보여 준다(`TP.pickedWrongReason`, 기존 세트의 「오답: (B) …」 한 줄 형식도 읽음). 스키마 변경 없음.
- V1294: iBT 연습 세트 1~11회(`TP-PRACTICE-2026-MINI`·`SET02`~`SET11`) 보강 — 행을 지우지 않고 (exam_code, order_no)로 UPDATE(`tp_attempt_answers` FK RESTRICT). 읽기·듣기 1~97번은 자리·유형·지문 묶음 유지, 오답 보기를 더 그럴듯하게·일부 추론 문항화, 해설은 세트 12~14와 같은 「정답 / 근거 / 풀이 / 오답 풀이(보기마다 한 줄) / [어휘]」. 98~120번은 실전 구성(문장 만들기 10 · 이메일 1 · 토론 1 · 따라 말하기 7 · 인터뷰 4 TTS)으로 바꾸고 말하기 해설에 `대본:`·`해석:` 줄. 낱말 완성 발문은 문장 속 빈칸을 쓸 수 있고 해설 첫 줄은 `정답 (X) se → research`.
- V1303: iBT 1~14회(`TP-PRACTICE-2026-MINI`·`SET02`~`SET14`) 읽기 「Complete the Words」 198문항을 실전처럼 서답형으로 — `choices_json` NULL, `answer_key`는 `빠진 글자|완성 낱말`(예: `ve|university`)로 둘 중 하나와 같으면 정답(대소문자·띄어쓰기·밑줄 무시, `TestPrepService.isTypedWordCorrect`). 해설 첫 줄은 `정답: ve → university`, 보기별 오답 풀이는 「헷갈리기 쉬운 답」 목록. 응시 화면은 빈칸마다 글자 입력 칸, 같은 지문의 빈칸은 한 화면에 묶는다.
- V1312·V1313·V1314·V1315: iBT 연습 세트 `TP-PRACTICE-2026-SET15`·`SET16`·`SET17`과 시험 전 족보 `TP-PRACTICE-2026-JOKBO01` — 각 `tp_exams` 1행 + `tp_questions` 120행, 세트 14와 같은 실전 구성(Reading 50·Listening 47·`BUILD_SENTENCE` 10·`WRITE_EMAIL` 1·`WRITE_DISCUSSION` 1·`SPEAK_REPEAT` 7·`SPEAK_INTERVIEW` 4, 인터뷰 TTS). 「Complete the Words」는 V1303과 같은 서답형(`choices_json` NULL, `answer_key` `빠진 글자|완성 낱말`). 15~17회는 2026 응시 후기 경향(주제 분야·유형별 체감 난이도)을 반영해 부제에 「2026 출제 경향 반영」, 족보는 1~12월 응시 후기 소재를 실제 시험처럼 각색해 부제 「시험 전 족보 · 2026 출제 후기 각색」이고 해설 마지막 줄 `[출제 경향]`에 해당 후기 달과 풀이 팁을 둔다. 실제 시험 문항은 옮기지 않았다.
- V1346: `tp_start_records` — SAT·AP 「처음부터」 푼 기록. `user_id` BIGINT PK(회원 한 명에 한 줄), `state_json` TEXT, `updated_at` DATETIME(6). Entity `TpStartRecord`. 회원이 다시 풀면 덮어쓰고, 지우는 기능은 없다.
- V1134(`V1134__testprep_sets_01_08_fixes.sql`): iBT 연습 세트 01~08(`TP-PRACTICE-2026-MINI`, `TP-PRACTICE-2026-SET02`~`SET08`)과 어휘 퀴즈 3세트(`TP-VOCAB-EASY/MEDIUM/HARD`) 문항 보정 — `tp_questions` 520행 `UPDATE`. ① 발문 보정 342행: 일반 지시문만 있던 `READ_DAILY_LIFE`·`LISTEN_CONVERSATION`·`LISTEN_ANNOUNCEMENT`·`LISTEN_TALK` 287문항의 `prompt`에 실제 질문을 넣고(세트 09와 같은 꼴), 다른 어순도 성립하던 `BUILD_SENTENCE` 55문항의 `prompt`에 시작·끝 낱말 조건을 더했다. ② 전 문항 재풀이 점검의 결함 193문항: 빈칸 자리가 틀렸던 `COMPLETE_THE_WORDS` 28문항의 `prompt`, 세트 01의 질문·지문 누락, 정답 표기 오류·복수 정답·정답과 지문 불일치(`choices_json`), 대본·지문의 내부 모순과 영어·사실 오류(`body_text`, 같은 지문을 쓰는 묶음 전체), 그에 맞춘 `explanation`, 새로 쓴 SET08 48~50 지문, 들려주는 말과 맞지 않던 `LISTEN_RESPONSE` 발문 5문항. ③ 정답 위치 재배치 94문항: 선택지 문구는 그대로 두고 순서만 바꿔(`choices_json` 재배열 + `answer_key` + 해설의 선택지 글자 언급) 유형 묶음에서 한 글자 40% 이하·같은 글자 4연속 없음·시험 전체 글자별 20~30%로 맞췄다. 열별 행 수: `prompt` 393 · `choices_json` 146 · `body_text` 113 · `answer_key` 95 · `explanation` 46. 재배치 문항의 기존 응시 답 글자를 함께 옮김: 같은 파일에서 문항마다 `tp_attempt_answers.answer_text`의 두 글자를 맞바꾸는 `UPDATE` 94행(`is_correct`·`updated_at`은 그대로) — 지난 결과의 "내 답"과 풀던 중인 응시의 채점이 새 순서와 맞는다. 스키마 변경 없음.
- 기존 `tp_*` 스키마·TOEFL 세트(kind PRACTICE/VOCAB)는 바꾸지 않는다. 설계: [design/testprep-digital-sat.md](design/testprep-digital-sat.md)

## 개인워크아웃 카페 글쓰기 (V1109)

기존 회원 로그인·지피지기 원문·승인 상태는 변경하지 않는다. 신규 빈 테이블 두 개를 추가하며 JPA 스키마 검증 매핑 `CafeConnection`, `CafePublication`과 JDBC 쓰기 레코드 `CafeService.Post`/`Prepared`를 함께 둔다.

| 테이블 | 핵심 칸 | 정책 |
|---|---|---|
| newstart_cafe_connections | owner_id(PK/FK users), board_ids(TEXT), access_token_enc/refresh_token_enc(TEXT nullable), token_expires_at, state_hash/state_expires_at, connection_epoch, updated_at | 관리자별 별도 글쓰기 앱 토큰. 별도 AES-256-GCM 키·계정별 AAD, 응답/로그 미노출. state 한 번 사용·재연결 경합 차단. 연결 해제 시 토큰 제거·게시판 번호 보존 |
| newstart_cafe_publications | id(UUID), owner_id, grant_id, cafe_id, menu_id, board_key, key_hash, payload_hash, title, content(TEXT), state, article_id/article_url, created_at/updated_at | PENDING→POSTED 또는 UNKNOWN. (owner,key_hash)·(cafe,menu,payload_hash) unique, owner+created index. 외부 전송 전에 이력 커밋. 같은 내용 자동 재전송 금지·이력 보존 |

네이버 카페 ID는 31312978로 고정한다. 원문 자료를 자동 공개하지 않고 운영자 요청으로 정리한 본문만 저장·게시한다. 기존 글 수정·삭제 기능은 없다. [계약과 운영](newstart/CAFE_MCP.md).

## 내신 제작소 — 기존 Studio 엔진 재사용 (2026-10-26)

새 테이블/마이그레이션/Entity 없음. `studio_projects.id=naesin-<uuid>`로 교육 프로젝트를 구분하고 `project-profile/original` JOB 리비전에 학교·중등/고등 학년·시험 범위·division(MIDDLE/HIGH)·선택 importKey를 고정한다. 이전 profile에 division이 없으면 기존 학년에서 판독하며 저장된 원문은 변경하지 않는다. `studio_files`의 원본/SHA/프로젝트별 중복 제약, `StudioRevision`의 불변 부모 연결, `studio_items` head/approved 포인터와 프로젝트 잠금, 기존 권한·보관 상태를 그대로 사용한다. 기존 AI AGENT 데이터와 코드는 수정하지 않는다.

리비전 content의 category는 SOURCE(출처·이용 권한·SHA), WORK/RESULT/HANDOFF(담당 AI·목표·지시·모델·도구·원재료·참조·결과·오류·다음 작업), EXTRACTION(원재료·추출 본문·실패)이다. `studio_events`에 NAESIN_CHECK(리비전별 4개 검수, 마지막 판정 유효), NAESIN_PUBLISH(관리자 승인된 고정 완성본)만 추가 사용한다. 기존 스키마 길이/제약 안에서 저장하며 이전 이벤트를 수정·삭제하지 않는다. 게시 목록은 해당 이벤트와 불변 리비전/파일을 조인하여 프롬프트나 원재료를 공개하지 않는다. 중등부·고등부는 같은 엔진을 사용하되 프로젝트 목록·선택·검색·게시 목록을 profile의 학교급으로 분리한다. 원본·리비전·승인 포인터를 이동/삭제하지 않는다. importKey 멱등 ID는 학교급을 포함한다.

## NewStart Official Updates V1 (V988)

`newstart_official_updates`는 NewStart Knowledge/RAG와 분리된 공식 업데이트 게시 모델이다.
수동 등록 후보는 `REVIEW`로 시작하며 관리자 승인 전에는 공개 API에 노출되지 않는다. discovery 자동 수집 항목은 2026-09-23 정책으로 즉시 `PUBLISHED` 된다(아래 discovery 문단 참조).

| 컬럼 | 의미 |
|---|---|
| `update_id` | 공식 업데이트 식별자 |
| `source_type` / `source_name` | 새출발기금·금융위원회·신용회복위원회 등 출처 |
| `title` / `summary` | 홈과 목록에 표시할 제목·짧은 요약 |
| `original_url` | 검증된 공식 원문 URL. 게시 시 필수 |
| `official_document_id` | 공식 문서 식별자(선택) |
| `published_at` | 공식기관 발표 시각. `effective_from`과 별개 |
| `effective_from` / `effective_to` | 정책 적용 기간 |
| `category` | POLICY / ELIGIBILITY / APPLICATION / DEBT_ADJUSTMENT / NOTICE / OTHER |
| `review_status` | REVIEW / PUBLISHED / REJECTED / ARCHIVED |
| `featured` | 게시 자료의 주요 업데이트 여부 |
| `dedup_key` | 문서 ID → 정규화 URL → 제목+발표일 순으로 계산한 중복 키 |
| `reviewed_by` / `reviewed_at` | 관리자 검토자·검토 시각 |
| `relevance_priority` | CRITICAL / HIGH / NORMAL / IRRELEVANT (V991, discovery 우선순위) |
| `discovered_at` | discovery로 발견된 시각. 수동 등록은 NULL (V991) |

### newstart_official_discovery_run (V991)

discovery 실행 이력. 소스·실행별 관측과 반복 실행 안전성 확인용.

| 컬럼 | 의미 |
|---|---|
| `run_id` | 실행 식별자 |
| `run_started_at` / `run_finished_at` | 실행 시작·종료 시각 |
| `source_type` | 대상 출처 |
| `status` | RUNNING / COMPLETED / FAILED (NOT_IMPLEMENTED·파싱 실패는 FAILED로 기록) |
| `discovered_count` / `new_review_count` / `duplicate_count` / `irrelevant_count` | 실행 결과 집계 — 자동 게시 정책 이후 `new_review_count`는 PUBLISHED 등록 수, `irrelevant_count`는 최소 기술 차단(제목·URL 결손) 생략 수 (컬럼명 유지) |
| `error_message` | 실패 사유 |

discovery는 정상 수집 항목(제목·원문 URL 확보)을 중요도 무관 즉시 `PUBLISHED`(`reviewed_by=AUTO_DISCOVERY`)로 등록하며, 관리자는 사후 `reject`/`archive`(게시취소)로 정리한다(2026-09-23 자동 게시 정책). 최소 기술 차단: 조회·파싱 실패/제목·URL 결손/`NOT_IMPLEMENTED`/dedup 중복. 자동 게시는 뉴스 게시판까지이며 Knowledge `ACTIVE`/`OFFICIAL_CURRENT` 승격과 완전히 분리된다(승격 경로 없음). 스케줄러(11:00/21:00 KST)는 `app.newstart.discovery.scheduler-enabled=true` 명시 환경에서만 동작한다.

`PUBLISHED`만 공개 피드와 NewStart 홈 최신 3건에 포함된다. 뉴스 자동 게시와 무관하게 Knowledge ACTIVE 승격·Canonical/OFFICIAL_CURRENT promotion은 이 모델에 포함하지 않는다(완전 분리).
 (Domain Model)

> 과외 솔루션 DB 테이블 스키마. 마이그레이션 파일(`db/migration`)·Entity와 항상 동일해야 한다.
> 상위 개요: [MVP.md](MVP.md) · 플로우: [FLOWS.md](FLOWS.md)

## 4. 도메인 모델

### Wiki SQLite: 고3 수능 영어 저장소

Wiki FastAPI의 기존 SQLite 데이터에 additive 방식으로 `csat_question_sources`, `csat_questions`, `csat_wrong_answers`를 추가한다. Spring/JPA 운영 스키마와 별도인 Wiki 저장소이므로 Flyway 번호는 사용하지 않는다.

- `csat_question_sources`: `exam_kind`, 원본 파일명, SHA-256 `source_hash`, 시험 메타데이터 JSON, parser, 추출 원문, 원본 저장 여부(현재 항상 false), owner scope(현재 `shared`), 생성 시각을 보관한다. `(source_hash, exam_kind)`로 중복 업로드를 막는다. 바이너리 원본 자체는 저장하지 않는다.
- `csat_questions`: source FK, half/full, 18~45 번호, 표준 유형 id/name, passage, prompt, choices JSON, answer/solution, footnote, group, source reference, 유형 불일치 flag/reason, raw JSON을 보관한다.
- `csat_wrong_answers`: 학생, 시험, 번호, 표준 유형, 오답, 정답, 메모, 원본 파일명을 보관한다. 기존 `student_wrong_notes`와 FK나 overwrite 관계가 없다.

### Wiki SQLite: 수능영어 Wiki V1 (평가원 기출 + 출제 DNA)

내신Wiki의 학교 `digital_twin` DNA와 완전히 별도인 평가원 중심 저장소다. SOURCE(원본)와 ANALYSIS(DNA)를 분리하고, 모든 DNA 행은 CLAIM+EVIDENCE 구조이며 evidence의 `question_no`로 실제 문항에 도착한다. 강사 분석(EXPERT_ANALYSIS)은 실제 기출보다 우선할 수 없고, 기록 없이 평가원의 공식 출제 의도로 표시하지 않는다(§14: 근거 없는 출제 예측 단정 금지).

- `csat_exams`: 평가 1차 식별값. `exam_year`(학년도) + `exam_type`(CSAT/JUNE_MOCK/SEPTEMBER_MOCK) + `subject`(기본 ENGLISH)가 UNIQUE, `exam_date`/`label`/`created_at`. 시행일을 표지로 검증한 뒤 등록한다(파일명만 근거로 연도 판단 금지).
- `csat_exam_resources`: exam FK + `resource_type`(QUESTION_PAPER/ANSWER/ANALYSIS/TEACHER_NOTE) + `original_name`/`original_type`과 원본 바이트를 그대로 담은 `original_blob`. `/original` 엔드포인트로 동일성 검증(업로드-다운로드 바이트 일치)이 가능한다.
- `csat_questions.exam_id`: nullable FK → `csat_exams.id`. 평가원 회차 문항은 `POST /api/csat/exams/{id}/questions`로 등록하며 회당 `csat_question_sources`(parser `csat-exam-v1`) 1건에 연결된다.
- `csat_expert_sources`: LEVEL-2 강사 분석의 출처 테이블. `expert`(예: 이명학) + `target_exam_id`(FK → `csat_exams.id`) + `source_type`(현재 `EXPERT_ANALYSIS`만) + `video_url`(YouTube watch 링크) + `video_title`/`published_at`/`verified_note`/`created_at`. `(expert, video_url)` UNIQUE. **자막 전문·영상 파일은 저장하지 않는다** — URL·메타데이터·구간(초)만 근거로 보존하고, `verified_note`에 실제 재생 대조 결과를 기록한다.
- `csat_question_dna`: 문항별 DNA/TRAP 태그 행. `question_id`(FK)·`exam_id`(스킬 복원용 convenience FK), `entry_type`(DNA|TRAP), `tag`(DNA는 16개 차원, TRAP은 10개 함정 — `main.py`의 `CSAT_DNA_DIMENSIONS`/`CSAT_TRAP_TAGS`가 정본), TRAP의 `choice_no`(1~7), `note`, `evidence_json`, `importance`(1~3), `provenance`(ACTUAL_EXAM/OFFICIAL_SOURCE/EXPERT_ANALYSIS/WIKI_SYNTHESIS), `expert`/`agreement`, 강사 분석 근거 4컬럼 `expert_source_id`(FK → `csat_expert_sources.id`)/`timestamp_start`/`timestamp_end`(초)/`agreement_kind`(AGREEMENT/DIFFERENT_EMPHASIS/EXPERT_ONLY/UNKNOWN), 교정 워크플로우 `status`(AI_PROPOSED→TEACHER_CONFIRMED/TEACHER_EDITED, 오기 REJECTED는 조회·집계에서 제외), `updated_by`. `(question_id, entry_type, tag, choice_no, provenance)` dup 금지 — provenance가 키에 들어 있어 평가원 근거와 강사 분석이 같은 태그에서도 별개 행으로 공존한다(덮어쓰기 불가). `provenance=EXPERT_ANALYSIS` 행은 expert·출처·구간·agreement_kind·evidence 5종이 모두 있어야 저장된다(API 게이트).
- `csat_dna_claims`: 시험 수준 CLAIM. `exam_id`(FK) + `claim_type`(CORE_TRAIT/REPEATED_SKILL/MAJOR_TRAP/HIGH_DIFFICULTY/SKILL_DEMAND) + `tag`(DNA∪TRAP, 선택) + `claim_text` 필수 + evidence + 강사 분석 4컬럼(`expert_source_id`/`timestamp_start`/`timestamp_end`/`agreement_kind`). UNIQUE 제약이 없으므로 작성 클라이언트가 `(claim_type, tag, provenance, expert_source_id)` 선조회로 멱등성을 확보한다.
- `csat_dna_comparisons`: 두 시험 비교(예: 6월↔9월). `exam_a_id`/`exam_b_id`(서로 다른 실존 평가 필수), `tag`, `verdict`(REPEATED/STRENGTHENED/REDUCED/NEW/CHANGED), `claim_text`, `evidence_json`(필수), provenance/expert/agreement/status + 강사 분석 4컬럼. `(exam_a, exam_b, tag, verdict)` dup 금지. `importance` 컬럼은 없다. 강사 판정이 기존 비교와 달라야 할 때는 새 verdict 행으로 **관점 차이로 보존**하고 기존 행을 수정하지 않는다.
- 4컬럼은 additive다: `init_db()`가 `CREATE TABLE IF NOT EXISTS`에 포함하고, DAY-1에 만들어진 로컬 DB에는 `PRAGMA table_info` 확인 후 `ALTER TABLE ADD COLUMN`으로 보강한다(기존 행·provenance 값 변경 없음). Wiki SQLite이므로 Flyway 번호정책(`db/migration`)과 무관하다.
- DAY-2 연결 계약(학생 데이터): `csat_wrong_answers.question_id` → `csat_questions.id`(+`exam_id` → `csat_exams`)로 학생·시험 회차·문항번호·선택 오답·정답을 잡고, 같은 `question_id`의 `entry_type='TRAP'` 행에서 학생이 실제 고른 선지(`choice_no` ↔ `wrong_answer`)로 함정 DNA에 접속한다. 거기서 `tag`(dimension) → `csat_dna_claims`/`csat_dna_comparisons` → `expert_source_id` → 출처 영상으로 이어진다. 학생 약점은 오답 개수가 아니라 **반복되는 dimension 태그 + 실제 선택한 trap**을 근거로 도출하며, 사진 원본·OCR 전문은 저장하지 않고 `source_filename` 참조만 남긴다.
- `csat_bank_items`(⑥ 유형별 문제은행): `bank_key` UNIQUE, `type_name`, `hard`/`hard_reason`, `level`(예: `고2 수준`), `source_label`, `other_sources_json`, `final_same`, `prompt`, `passage`, `script`(듣기 대본), `answer`, `variant_json`(풀이전략 변형 문항·정답해설 JSON, 원문 재업로드에도 유지. 도표 문항은 `chart`{kind bar|table, title, unit, categories, series[{name, values}]}를 담아 화면이 막대·표로 그린다), `sort_order`, `audio_name`/`audio_blob`(듣기 mp3), `workspace_id`. 처음 쓸 때 `CREATE TABLE IF NOT EXISTS`로 만들고 빠진 `level`·`variant_json`은 `ALTER TABLE ADD COLUMN`으로 보강한다. 원장 작업 공간 DB에만 들어가며 평가원 기출 표와 FK가 없다.
- 1차 범위: 평가원 기출 등록 + 평가원 DNA + 이명학 공개 분석(EXPERT_ANALYSIS). 학생 오답·학생 약점 DNA·개인별 대비(⑤⑥⑦)는 미구현 placeholder이며, DAY-2용 학생 workspace는 LOCAL fixture로만 검증하고 production에 학생 오답 사진을 넣지 않는다.

### Wiki SQLite: Generated Question Store (MCP 생성문항)

기존 Wiki SQLite에 additive로 `source_materials`, `generated_tests`를 추가하고 `generated_questions`에 `test_id` 컬럼을 더한다. `Source Material → Generated Test → Questions → Answer/Explanation` 관계로, MCP `save_generated_test`가 유일한 write 경로다.

- `source_materials`: Wiki 전체에서 재사용하는 학습자료 registry. `school`, `grade`, `title`, `publisher`, `lesson`, `material_type`, 선택적 `school_print_material_id`(→ `exam_material_sets.id`, 추적용), 생성 시각. `(school, grade, title)` UNIQUE로 저장 시 upsert하여 같은 자료가 시험마다 중복 생성되지 않는다.
- `generated_tests`: 생성 시험 1건. `external_id`(idempotency, `<> ''`일 때 UNIQUE — 같은 요청 재시도 시 재삽입 대신 기존 test 반환), `source_material_id`(FK, 필수), `source_page`, 시험 Context(school/grade/year/semester/exam), `test_type`, `title`, `twin_id`(→ `digital_twin_profiles.id`, nullable) + `twin_label` + `twin_pattern`, `difficulty`, `target_vocabulary`/`target_grammar`(JSON 배열), `target_passage`, `generation_source`(기본 `'mcp'`), `question_count`, `raw_request_json`.
- `generated_questions.test_id`: nullable FK → `generated_tests.id`. 기존 신규·변형·`save_generated_questions` 저장 row는 NULL 유지. `save_generated_test` 저장분만 세팅되며 문항 자체는 기존 canonical 계약(`mode='mcp'`) 그대로다.
- 저장은 all-or-nothing: 문항 계약 검증을 어떤 쓰기보다 먼저 하고, 트랜잭션 도중 실패 시 롤백 후 생성 성공과 구분되는 오류를 낸다.

### 핵심 설계 원칙
1. **`questions`는 모든 문제의 단일 저장소다.**
   - 1차 단계에서는 시험지에서 LLM이 추출한 문제(`source=READFILE`)만 INSERT된다. 후속 단계에서 LLM 생성(`GENERATED`) / Admin 직접 입력(`MANUAL`) 흐름이 추가된다.
   - `questions`는 재사용 풀이 아닌 **출제 기록**이다. 시험지 단위로 새 row를 생성하며 시험 간 내용 중복은 허용한다.
   - `category_id`를 통해 카테고리별 정오답 집계(취약점 분석)가 가능하다.
2. **답안은 `student_answers` 하나로 통합한다.**
   - 1차에서는 시험지 답안(`exam_id` 채워짐)만 들어온다. 후속 단계의 진단/숙제 답안도 본 테이블에 합쳐 관리한다.
3. **대화 세션(`conversations`)은 첨부 파일이 스코프를 결정한다.**
   - 한 대화에 첨부된 파일들만 해당 세션의 LLM 컨텍스트로 사용된다.
   - 새 대화 = 새 파일 스코프. 기존 대화 재입장 = 히스토리 + 파일 이어서 사용.
4. **시험지는 `exams` 마스터로 정규화하되, dedup은 "best-effort"다.**
   - dedup 매칭 키: `(school_name, grade, exam_type, exam_year, exam_semester, subject_id)` — DB에는 **`INDEX idx_exams_dedup_key`** (UNIQUE 아님)
   - **중복 row를 허용**한다. 학생/LLM 메타가 다르게 추출되면 동일 시험이라도 별도 `exam_id` 생성 가능.
   - 학생의 questions access는 자기 `student_answers`/`student_scores`가 자기 `exam_id`를 가리키므로 항상 보장됨.
   - 같은 시험 중복은 추후 **배치 dedup**으로 정리(예: `exams.canonical_exam_id` self-FK로 soft-merge). 1차 미구현.
   - 학생의 raw 파일(`sources`)은 학생별로 보관 (dedup 안 함).

> **📌 BaseEntity 공통 컬럼 (모든 테이블에 자동 적용)**
>
> 아래 §4.1~§4.22 표에는 도메인 컬럼만 적었다. 실제 DB(Flyway 마이그레이션 `src/main/resources/db/migration/V1__init_schema.sql`) + Entity는 거의 모든 테이블에 다음 컬럼을 추가로 가진다:
> - `created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP`
> - `updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP`
> - `created_by VARCHAR(50)` — `AuditorAware`로 자동 세팅 (loginId)
> - `updated_by VARCHAR(50)`
>
> 예외: `conversation_sources`, `conversation_messages`, `student_answers` 등 일부 매핑/이력성 테이블은 일부만 보유. 정확한 컬럼 구성은 `V1__init_schema.sql` 참고.

---

### 4.1 users

| 컬럼 | 타입 | 설명 |
|------|------|------|
| user_id | BIGINT PK | |
| login_id | VARCHAR(50) UNIQUE | 로그인 ID |
| password | VARCHAR(255) | 암호화 비밀번호 |
| name | VARCHAR(30) | 이름 |
| nickname | VARCHAR(50) | 사용자 표시 닉네임. 필수, 중복 허용. 기존 사용자는 `login_id`로 backfill |
| email | VARCHAR(100) | 이메일 (알림 발송용) |
| phone | VARCHAR(20) | 전화번호 |
| role | ENUM | STUDENT / ADMIN / **TUTOR** |
| password_change_required | TINYINT(1) | 임시 비밀번호 상태(V1118). 1이면 로그인 직후 새 비밀번호 설정 화면만 쓸 수 있다. 회원이 비밀번호를 바꾸면 0 |
| temp_password_expires_at | DATETIME(6) NULL | V1148 이후 NULL(기간 제한 없음). 기존 임시 상태의 만료값도 마이그레이션에서 제거 |
| codi_contact_discoverable | TINYINT(1) NOT NULL DEFAULT 0 | 코디 「연락처로 나를 찾을 수 있게 하기」(V1187). 1인 TUTOR만 연락처 맞추기 결과(「코디 사용 중」)에 나온다. 기본 꺼짐 |
| codi_wiki_auto_save | TINYINT(1) DEFAULT 1 | 코디 설정(V1156). 1이면 문제제작 결과가 검수 1곳 PASS 뒤(2026-12-09 3곳 → 1곳) 묻지 않고 내신 Wiki에 저장된다. 요청 때 plan.wikiAutoSave로 고정. 학생 풀이 페이지 게시는 이 값과 상관없이 원장 승인 |

### 4.1-b codi_invite_codes · codi_invite_joins (V1189)

코디 나만의 초대 링크(`/i/{code}`)와 「누가 데려왔는지」. **전화번호·이름은 두지 않는다.** 초대 메시지는 원장이 공유 버튼으로 직접 보낸다.

`codi_invite_codes` — 원장 계정당 한 행. 초대 화면을 처음 열 때 만든다. 수정·삭제 API 없음(코드를 바꾸면 이미 보낸 링크가 깨진다).

| 컬럼 | 타입 | 설명 |
|------|------|------|
| user_id | BIGINT PK | 초대 링크 주인(users.user_id, FK 없음) |
| code | VARCHAR(16) UNIQUE | 10자 무작위(SecureRandom, `23456789abcdefghjkmnpqrstuvwxyz`) |
| created_at | DATETIME(6) NOT NULL | |

`codi_invite_joins` — 귀속된 가입 한 건당 한 행. Create-only(가입 기록). 계정 하나는 한 번만 귀속(`invitee_user_id` UNIQUE).

| 컬럼 | 타입 | 설명 |
|------|------|------|
| id | BIGINT PK | |
| inviter_user_id | BIGINT NOT NULL, INDEX | 초대한 계정 |
| invitee_user_id | BIGINT NOT NULL UNIQUE | 가입한 계정 |
| joined_at | DATETIME(6) NOT NULL | 귀속 시각(한국 시각) |

- 세지 않음: 자기 초대(같은 계정·초대한 원장과 같은 휴대폰), 이미 귀속된 계정, 같은 휴대폰의 다른 계정이 이미 귀속(같은 사람 중복 가입, 비교는 `users.phone`으로만 하고 이 표에 번호를 복사하지 않는다), 링크를 누르기 전부터 있던 계정.
- 보상: 정책 미정(원장 결정 대기). `CodiInviteService.grantReward`는 아무것도 하지 않는다. 남은 초대 수 제한 없음.
- **코디 자동 열기(2026-12-08)**: 이 표에 `invitee_user_id`로 있는 계정은 코디가 설정 추가·재시작 없이 열린다(원장 학원이 있으면 그 학원, 없으면 업무 공간 0 = 개인 비서). 초대 없이 가입한 학원은 관리자 켬(`buildit.codi-app.academy-ids`)에 넣어야 열린다. 관리자 끔(`buildit.codi-app.disabled-academy-ids`)이 둘보다 우선한다. 개인 비서는 `personal-enabled=false`(전체)·`disabled-user-ids`(계정별)로 끈다. 초대받은 사람은 초대한 사람의 학원에 들어가지 않는다(개인 비서의 초대도 같음). 귀속은 서버가 서명한 쿠키(HMAC)로만 한다. 학생·학부모 계정은 열지 않는다. 스키마 변경 없음.

### 4.1-a temporary_password_issues (V1118)

관리자 임시 비밀번호 발급 기록(누가·언제·어느 회원에게). **비밀번호는 담지 않는다.** 회원이 탈퇴해도 기록이 남도록 FK 없이 아이디를 함께 적는다. Create-only(감사 기록이라 수정·삭제 API 없음).

| 컬럼 | 타입 | 설명 |
|------|------|------|
| issue_id | BIGINT PK | |
| target_user_id / target_login_id | BIGINT / VARCHAR(50) | 발급 대상 회원 |
| issued_by_user_id / issued_by_login_id | BIGINT / VARCHAR(50) | 발급한 관리자 |
| issued_at | DATETIME(6) NOT NULL | 발급 시각(서버 시간대) |
| expires_at | DATETIME(6) NULL | V1148 이후 새 발급은 NULL(기간 제한 없음). 과거 발급의 감사 기록 값은 보존 |

### 4.2 password_reset_tokens

비밀번호 재설정 링크용 1회성 토큰. 원문 토큰은 저장하지 않고 SHA-256 해시만 저장한다.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| password_reset_token_id | BIGINT PK | |
| user_id | BIGINT FK | users.user_id, 사용자 삭제 시 cascade |
| token_hash | VARCHAR(64) UNIQUE | reset token SHA-256 hex digest |
| expires_at | TIMESTAMP | 생성 후 60분 만료 |
| used_at | TIMESTAMP NULL | 사용 완료 시각. NULL이면 미사용 |
| created_at / updated_at / created_by / updated_by | audit | 공통 audit 컬럼 |

### 4.3 students
`users`와 1:1. 학생 추가 정보 + 학부모 연락처.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| student_id | BIGINT PK | |
| user_id | BIGINT FK UNIQUE | users.user_id |
| school_name | VARCHAR(100) | 학교명 |
| grade | TINYINT | 학년 |
| parent_name | VARCHAR(30) | 학부모 이름 |
| parent_phone | VARCHAR(20) | 학부모 전화번호 |

### 4.4 subjects
과목 마스터. MVP는 영어만 사용.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| subject_id | INT PK | |
| name_ko | VARCHAR(50) UNIQUE | 한글명 |
| name_en | VARCHAR(50) UNIQUE | 영문명 |

### 4.4 question_categories
영어 카테고리 (취약점 분석 집계 기준).

| 컬럼 | 타입 | 설명 |
|------|------|------|
| category_id | BIGINT PK | |
| subject_id | INT FK | |
| category_name_ko | VARCHAR(50) | |
| category_name_en | VARCHAR(50) | |

> **시드 데이터 (영어):** 어휘(Vocabulary) / 문법(Grammar) / 암기(Memorization) / 독해(Reading Comprehension) / 기타(Other)
> `other`는 듣기·작문·말하기 등 4종에 정확히 끼지 않는 영역의 폴백. LLM이 명확하게 분류하지 못하면 `other` 또는 null로 응답한다. lookup 키는 `category_name_en` (`vocabulary` / `grammar` / `memorization` / `reading` / `other`).

### 4.5 sources ⭐ 업로드 자료 원본 저장소
학생·Admin이 올리는 모든 파일. 형식 무관 (시험지, 교재, 필기, 문제지, 해설지 등).

| 컬럼 | 타입 | 설명 |
|------|------|------|
| source_id | BIGINT PK | |
| uploaded_by | BIGINT FK | users.user_id |
| original_file_name | VARCHAR(255) | 원본 파일명 |
| storage_key | VARCHAR(500) | 로컬 저장 경로 (IMAGE: 단일 JPEG 경로 / PDF: 페이지 디렉터리) |
| file_type | VARCHAR(10) | PDF / IMAGE / UNKNOWN |
| file_size | BIGINT | byte |
| source_type | ENUM | STUDENT_MATERIAL(학생 업로드) / HOMEWORK_PROBLEM(강사 부여 숙제 문제) / HOMEWORK_ANSWER(학생 숙제 제출) / TUTOR_MATERIAL(강사 시험대비 참고자료, 제출 불필요) / **HOMEWORK_FEEDBACK(강사 피드백 PDF, V11 추가 — PR2 엔드포인트 구현 완료)** / WRONG_NOTE(오답노트 수동 업로드, V904) / **CONSULTATION(강사/Admin 상담 피드백 자료, V911)** |
| **content_kind** | ENUM | **GENERAL / EXAM_BLANK / EXAM_GRADED / UNCLASSIFIED** — 학생 폼은 GENERAL/EXAM_BLANK만 보낼 수 있다. EXAM_GRADED는 분석 단계에서 채점 흔적 감지 시 서버가 promote (§5.0 4단계). UNCLASSIFIED는 폼 비어 들어왔을 때의 폴백. |
| **processing_status** | ENUM | **PENDING / ANALYZING / PENDING_REVIEW / COMPLETED / FAILED** — 분석 워크플로 상태. 채팅은 첨부 source가 모두 COMPLETED일 때만 허용. PENDING_REVIEW는 EXAM_GRADED만 진입. |
| **analysis_result** | JSON | 시험지 분석 결과 (meta + questions[].student_answer/is_correct + matched_exam_id + total/correct). EXAM_GRADED일 때만 채워지고, 학생 확정 시 `student_answers`/`student_scores`로 풀어서 INSERT된다. GENERAL/EXAM_BLANK는 NULL. |
| exam_id | BIGINT FK | nullable — 시험지로 분류 + 메타 합성 후 연결되는 시험 마스터 (`exams.exam_id`) |
| uploaded_at | DATETIME | |

> **`TUTOR_MATERIAL`** (V10, `feature/conversation-sidebar-nav`): 강사/Admin이 학생에게 '제출 불필요 참고자료'(시험대비 자료)를 올릴 때의 source_type. 전용 엔드포인트 `POST /api/conversations/{id}/tutor-materials`로 업로드되며 ContentKind=GENERAL 고정. 기존 3종(STUDENT_MATERIAL=학생 업로드, HOMEWORK_PROBLEM/HOMEWORK_ANSWER=숙제 부여/제출)이 모두 제출·학생 소유 축이라 '강사가 주는 비숙제 자료'를 담을 값이 없어 추가됨.

> **`CONSULTATION`** (V911, `feature/consultation-feedback`): 강사/Admin이 conversation 대시보드 "개별 상담 및 피드백" 카드에 직접 올리는 상담 자료(파일만, 텍스트 코멘트 없음). 숙제(LearningMaterial)·시험 매칭 없이 `conversation_sources`로 conversation에 직접 매핑된다. 전용 엔드포인트 `POST/DELETE /api/conversations/{id}/consultation-materials`로 업로드/삭제하며 ContentKind=GENERAL 고정. 권한: 강사=본인 담당 conversation 업로드+삭제, 학생=조회+다운로드(삭제 불가), Admin=전부. Update 없음(삭제 후 재업로드). 물리삭제. 조회는 conversation detail의 `sources`를 `source_type=CONSULTATION`으로 필터, 썸네일/다운로드는 `GET /api/sources/{id}/file|download` 재활용(`verifyOwnsSource` conversation-scoped).

### 4.5.2 problem_generator_question_sets / problem_generator_set_questions ⭐ 생성 문제 저장소

`/problem-generator`에서 Gemini가 만든 문제를 사용자별로 저장하는 묶음/매핑 테이블. 긴 paragraph/지문과 개별 문제는 기존 `passages` / `questions`를 재사용한다.

- `problem_generator_question_sets`: owner, 연결 Digital Twin 자료, 생성 프롬프트, raw Gemini JSON, visibility를 저장한다.
- `problem_generator_set_questions`: 저장 묶음과 `questions(question_id)`를 순서대로 연결한다.
- 생성 문제는 `questions.source=GENERATED`로 저장한다.
- 생성 시 입력한 긴 지문/paragraph는 `passages`에 1건 저장하고 해당 묶음의 문항들이 같은 `passage_id`를 공유한다.
- 조회 범위는 Digital Twin 자료와 동일하게 내 PRIVATE 묶음 + PUBLIC 묶음이다.
- 수정(Update)은 LLM 결과 보정 목적상 1단계에 포함한다: 공유 지문, 발문, 선택지, 정답, 해설, 배점을 수정할 수 있다.
- 삭제(Delete)는 묶음 삭제 시 이 묶음에서 생성한 GENERATED `questions`와 공유 `passages`를 함께 정리하는 물리 삭제다.

### 4.5.1 problem_generator_materials ⭐ Problem Generator 자료 저장소

`/problem-generator` 1단계의 Digital Twin 자료 업로드 전용 테이블. 기존 `sources` / `conversation_sources`를 재사용하지 않고, 문제 생성 스튜디오 안에서 독립적으로 접근 제어한다.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| material_id | BIGINT PK | |
| uploaded_by | BIGINT FK | `users.user_id`, 사용자 삭제 시 CASCADE |
| title | VARCHAR(150) | 자료 제목. 다중 파일 업로드 시 `제목 · 원본파일명`으로 파생하되 150자 이내로 자른다 |
| original_file_name | VARCHAR(255) | 원본 파일명 |
| storage_key | VARCHAR(500) | `FileStorage` 저장 키. `UploadedFileIngestor`가 생성 |
| file_type | VARCHAR(10) | IMAGE / PDF / UNKNOWN 저장 파이프라인 값. 1단계 API는 Digital Twin 이미지 업로드만 허용 |
| file_size | BIGINT | 저장 후 크기 byte |
| visibility | ENUM | PRIVATE / PUBLIC. PRIVATE는 업로더 본인만, PUBLIC은 전체 로그인 사용자가 조회 가능 |
| created_at / updated_at / created_by / updated_by | audit | `BaseEntity` 공통 audit 컬럼 |

권한:
- STUDENT/TUTOR/ADMIN은 `/problem-generator/**` 화면에 접근 가능하다.
- `POST /api/problem-generator/materials`는 항상 PRIVATE 자료를 만든다.
- PUBLIC 등록 및 visibility 변경은 ADMIN 전용(`/api/admin/problem-generator/**`).
- Delete는 업로더 본인 또는 ADMIN만 가능하며, DB row 삭제 후 storage 객체를 best-effort 삭제한다.
- 1단계는 자료 업로드/조회, BYO Gemini 키 기반 문제 생성, 생성 문제의 사용자별 저장/조회/수정/삭제까지 실동작한다.

### 4.5.3 grammar_tags / grammar_question_profiles / question_grammar_tags / grammar_collections / grammar_collection_items / grammar_question_variants ⭐ 영어 문법 문제은행

`/problem-generator`(내신위키)의 '문법 문제은행' 화면이 쓰는 확장 테이블. 문제 본문은 기존 `questions`(subject=영어, category=문법)를 그대로 재사용하고, 학년·문법 유형·형식·검수 상태는 별도 프로필/태그로 관리한다. 마이그레이션 V1090~V1092.

- `grammar_tags`: 문법 유형 사전(시제/조동사/수동태…기타 14종 시드). `aliases`는 용어 등장 기반 1차 자동 분류 키워드.
- `grammar_question_profiles`: `questions` 1:1 확장. `school_level`(M1~H3/COMMON/UNKNOWN), `question_format`(객관식·어법상 옳은/틀린·밑줄·빈칸·배열·영작·전환·오류수정), `difficulty`, `review_status`(AUTO/NEEDS_REVIEW/APPROVED/REJECTED), `rights_status`, 자동 분류 JSON·신뢰도, 원본 추적(`material_id` FK→problem_generator_materials, `source_position`, `external_ref`), 중복 방지용 `content_hash`(UNIQUE)·(material_id, external_ref) UNIQUE.
- 검토본 메타데이터는 기존 `auto_classification` JSON에 저장한다(새 DDL 없음). `review_metadata`는 전체 수입본을 불변 스냅샷으로 보관하며 원본 grade·concept_code·원본 ID·보기별 해설·검수 근거 등을 유지한다. 루트 `recommended_grade`(M1~H3/null/UNKNOWN)는 현재 권장 학습 학년이고 `school_level`과 별개다. `review_history`에 권장 학년 변경 전후·사용자·시각을 누적한다. 기존 JSON은 권장 학년 미분류로 취급한다. 권장 학년 필터는 MySQL JSON_EXTRACT를 사용한다. 검토본 import는 영어 subject 행 잠금으로 동일 경로 동시 수입을 직렬화하고 external_ref 전역 대조 후 충돌을 차단한다(기존 UNIQUE 제약은 유지).
- `question_grammar_tags`: 문제-문법 유형 N:M 다중 태그(`is_primary`, `is_auto`, `confidence`).
- `grammar_collections` / `grammar_collection_items`: 문제 선택함(BASKET)·문제집 제작 목록(BOOK)과 순서(`order_num`), DesignCraft 전달 시 `designcraft_job_id`·`publish_options` 저장. 소유자 격리.
- `grammar_question_variants`: AI/강사 수정 문항을 원본과 별도 `questions` 행(GENERATED)으로 두고 base↔variant와 승인상태(PENDING/APPROVED/REJECTED)를 연결. 승인 전 원본은 변경하지 않는다.
- REJECTED는 기본 검색에서 제외(검수 화면은 `reviewStatus=REJECTED`로 조회). 수입 파이프라인은 `GrammarBankImportService`(CSV/JSON, 저신뢰·용어무매칭은 NEEDS_REVIEW 보류함).

### 4.6 conversations ⭐ LLM 대화 세션 (신규)
학생 또는 강사의 Claude 대화 세션. 창(탭) 1개 = 대화 1개. 기존 대화는 이어서 사용 가능.

V925부터 `student_id`와 `tutor_user_id`는 둘 다 nullable이지만 **정확히 하나만** 채워야 한다(exact-one-owner). DB `CHECK chk_conversations_exact_one_owner`와 Entity 생성자에서 같은 규칙을 검증한다. Entity 생성은 `Conversation.forStudent(...)` / `Conversation.forTutor(...)`만 사용한다.

V925 migration: `student_id` nullable 변경, `tutor_user_id` 추가, `fk_conversations_tutor_user`(`users.user_id`, ON DELETE CASCADE), `chk_conversations_exact_one_owner`, `idx_conversations_tutor_user_recent(tutor_user_id,last_message_at,created_at)` 추가.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| conversation_id | BIGINT PK | |
| student_id | BIGINT FK NULL | 학생 소유 대화일 때만 값 존재 |
| tutor_user_id | BIGINT FK NULL | 강사 소유 기록일 때만 값 존재. V925 `fk_conversations_tutor_user` → `users.user_id`, `idx_conversations_tutor_user_recent` |
| title | VARCHAR(200) | 대화 제목 (첫 메시지 기반 자동 생성) |
| metadata | JSON | 학생 대화 메타데이터 — 학생정보 스냅샷, 과목, 연결된 source 요약, LLM 분석 결과 요약 등. 강사 소유 기록은 현재 NULL |
| created_at | DATETIME | |
| last_message_at | DATETIME | |

소유권 분리:
- student-owned: 기존 `/conversation/*`, `/api/conversations/**` 학생형 플로우. TUTOR는 담당 학생 read guard로 조회 가능하지만 생성/PATCH/DELETE 관리는 금지.
- tutor-owned: `/tutor/conversation_dashboard`, `/api/tutor/conversations/**` 강사 개인 기록. owning TUTOR만 접근 가능하며 학생/Admin/다른 강사는 403.

### 4.7 conversation_sources
대화 ↔ 첨부 파일 M:N 매핑. 이 테이블에 연결된 파일들이 해당 세션의 LLM 컨텍스트가 된다.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| conversation_id | BIGINT FK | |
| source_id | BIGINT FK | |

### 4.8 conversation_messages
대화 메시지 히스토리. 기존 대화 재입장 시 전체를 Claude API에 전달한다.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| message_id | BIGINT PK | |
| conversation_id | BIGINT FK | |
| role | ENUM | USER / ASSISTANT |
| content | TEXT | |
| created_at | DATETIME | |

### 4.9 passages
독해 지문 마스터. 한 시험 안에서 여러 문제가 공유하는 본문을 정규화해 저장한다.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| passage_id | BIGINT PK | |
| subject_id | INT FK | |
| title | VARCHAR(255) | nullable — **§5.0 4단계에서 자동 채움**. content의 첫 줄 일부를 잘라 사용 (최대 60자, 너무 길면 `...`). LLM은 본문만 응답하면 됨. |
| content | LONGTEXT | 본문 (LLM이 추출) |
| source_origin | VARCHAR(255) | nullable — **§5.0 4단계에서 자동 채움**. 해당 지문이 속한 `exams.display_name` (예: "00중학교 1학년 2024 1학기 중간고사"). |

> **1차 단계에서 자동 채워짐.** 시험지 추출 시 LLM이 `passages` 마스터 배열을 별도로 응답하고, 각 question은 `passage_ref`(임시 id)로 참조한다. 한 시험 내에서만 dedup하며 시험 간 dedup은 안 한다 (출제 기록 성격).

### 4.10 questions ⭐ 문제 마스터
모든 문제의 단일 저장소. 1차 단계에서는 시험지 파일에서 추출된 문제만 INSERT되며 (`source=READFILE`, `exam_id` 채워짐), 카테고리별 취약점 분석의 기반이 된다.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| question_id | BIGINT PK | |
| subject_id | INT FK | |
| category_id | BIGINT FK | nullable — 취약점 분석 집계 기준. **§5.0 4단계에서 자동 채워짐**: LLM이 응답한 `vocabulary`/`grammar`/`memorization`/`reading`/`other` 5종 중 하나를 `question_categories.category_name_en`로 lookup. 못 고르면 null. |
| passage_id | BIGINT FK | nullable — 독해 문제 등 공유 지문 참조. **§5.0 4단계에서 자동 채워짐**: LLM이 응답한 `passages` 마스터 배열을 먼저 INSERT한 뒤, 각 question의 `passage_ref`로 lookup해 매핑. 한 문제에만 딸린 짧은 본문은 `question_text` 안에 포함되어 별도 passage가 안 만들어진다. |
| exam_id | BIGINT FK | nullable — 시험지에서 추출된 문제 (`exams.exam_id`). 1차 단계에서는 항상 채워짐. |
| question_type | ENUM | MULTIPLE_CHOICE / SHORT_ANSWER |
| question_text | TEXT | 문제 본문 |
| choices | JSON | 객관식 보기 배열 (단답형이면 NULL) |
| correct_answer | VARCHAR(500) | 정답 |
| explanation | TEXT | 해설 (nullable) |
| source | ENUM | **READFILE** (1차: 파일 추출) / GENERATED (후속: LLM 생성) / MANUAL (후속: Admin 직접 입력) |
| order_num | INT | 세션 내 출제 순번 (정렬용) |
| question_label | VARCHAR(50) | nullable — 시험지에 적힌 그대로의 문항 라벨 (예: "1", "24", "[서답형 1] (1)"). 검증 페이지/표시용. 정렬은 `order_num`이 담당. |
| point | INT NOT NULL DEFAULT 0 | 문항 배점. LLM이 시험지의 "(3점)" 표기를 추출해 채움. 학생 검증 단계에서 수정 가능. **0이면 배점 미명시 문제** — `student_scores`의 점수 합산에서 제외하고 정답률만 표시한다. |

> 시험지는 `exam_id` 단위로 dedup되어 시험당 1세트만 존재 (§4 핵심 설계 원칙 4).
> 학생이 검증 단계에서 배점을 수정하면 **같은 `exam_id`를 공유하는 모든 학생의 questions에 반영**된다 (1차 단순화 — last-write-wins). 다만 다른 학생의 `student_scores`는 이미 확정 시점의 값으로 저장되어 있어 소급 변경되지 않는다.

### 4.11 student_answers ⭐ 학생 답안
1차 단계에서는 시험지 답안(`exam_id` 채워짐)만 들어온다. 후속 단계에서 진단/숙제 흐름이 도입되면 그쪽 답안도 본 테이블에 합쳐진다.
`questions.category_id`와 조인하면 카테고리별 취약점 집계가 가능하다.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| answer_id | BIGINT PK | |
| student_id | BIGINT FK | |
| question_id | BIGINT FK | |
| exam_id | BIGINT FK | nullable — 시험지 답안일 때 (`exams.exam_id`). 1차 단계에서는 항상 채워짐. |
| student_answer | VARCHAR(500) | |
| is_correct | BOOLEAN | 자동 채점 결과 (학생 검증 단계에서 보정될 수 있음) |

**취약점 분석 쿼리 예시:**
```sql
-- 학생이 카테고리별로 몇 % 맞췄는지
SELECT q.category_id, COUNT(*) total, SUM(sa.is_correct) correct
FROM student_answers sa
JOIN questions q ON sa.question_id = q.question_id
WHERE sa.student_id = ?
GROUP BY q.category_id
```

### 4.12 student_scores ⭐ 시험지 점수

학생이 시험지를 업로드하면 LLM이 메타·문제·답안을 추출 → 학생이 메타+채점 검증 페이지(§5.0 5단계)에서 확정 → **확정 시점에 row 1개 INSERT**.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| score_id | BIGINT PK | |
| student_id | BIGINT FK | |
| exam_id | BIGINT FK | 어느 시험에 대한 점수인가 (`exams.exam_id`) — 시험 메타는 여기서 JOIN으로 조회 |
| source_id | BIGINT FK | 학생이 업로드한 시험지 파일(학생별 사본, sources 참조) |
| total_questions | INT | 총 문항 수 (배점 0 문제도 포함한 전체 카운트) |
| correct_count | INT | 정답 개수 (배점 0 문제도 포함) |
| total_points | INT | nullable — `questions.point` 합계. 신규 시험지부터 채워짐. NULL이면 구 데이터(정답률만 표시). 0이면 모든 문제 배점이 0(=배점 미명시 시험). |
| earned_points | INT | nullable — 맞은 문항의 `questions.point` 합계. `total_points`와 같이 NULL/non-NULL. |
| confirmed_at | DATETIME | 학생이 확정한 시각 |
| created_at / updated_at | TIMESTAMP | |

> **점수 표시 방식**: `total_points > 0`이면 **"75/100 (75.0%)"** 형식. `total_points`가 NULL이거나 0이면 정답률 **"8/10 (80.0%)"** 형식으로 폴백.
> 기존 PRD의 `student_scores` 부활본. 차이점: **수동 입력이 아니라 LLM 추출 + 학생 검수 방식**.
> 시험 메타(`school_name`, `grade`, `exam_type`, `exam_year`, `exam_semester`, `exam_date`, `subject_id`)는 모두 `exams` 테이블에서 JOIN으로 조회한다. → §4.13 참고.

### 4.13 exams ⭐ 시험 마스터

학생 무관한 **시험 식별 단위**. 같은 (학교, 학년, 시험종류, 연도, 학기, 과목) 조합은 가능한 한 row 1개로 dedup 시도 — 단 메타 NULL 등으로 인해 **중복 row가 허용된다 (§4 핵심 설계 원칙 4)**.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| exam_id | BIGINT PK | |
| school_name | VARCHAR(100) NOT NULL | 예: "00중학교" |
| grade | TINYINT NOT NULL | 학년 1~6 |
| exam_type | ENUM NOT NULL | MIDTERM / FINAL / MOCK / OTHER |
| exam_year | SMALLINT | 연도 (nullable — 시험지에 없을 수도) |
| exam_semester | TINYINT | 학기 1 or 2 (nullable) |
| subject_id | INT FK NOT NULL | `subjects.subject_id` |
| display_name | VARCHAR(200) | 표시용 자동 조합값 (예: "00중학교 1학년 2024 1학기 중간고사") |
| exam_date | DATE | 시험 시행일 (nullable) |

**INDEX:** `idx_exams_dedup_key (school_name, grade, exam_type, exam_year, exam_semester, subject_id)` — **UNIQUE 아님**. dedup 검색 가속용. NULL 메타나 LLM 추출 편차로 동일 시험이 별도 row로 들어오는 것을 허용한다.

> dedup 매칭 흐름은 §5.0 4~6단계 참고 (학생 폼 메타 + LLM 유추 합성 → INDEX 검색 → 매치 시 재사용, 비매치 시 INSERT).
> 동일 시험의 중복 row 정리는 추후 **배치 dedup**(soft-merge via `canonical_exam_id`)에서 수행한다. 1차 미구현.


### 4.14 academies ✅

TUTOR가 소유하는 공개 강사/학원 페이지. 한 TUTOR는 Academy를 1개만 가진다.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| academy_id | BIGINT PK | |
| tutor_user_id | BIGINT FK UNIQUE | `users.user_id`, `Role.TUTOR` 사용자 |
| slug | VARCHAR(100) UNIQUE | 공개 URL 식별자(한글 허용, 내부 식별·경로형 URL) |
| handle | VARCHAR(30) UNIQUE NULL | 영문 서브도메인 식별자 `{handle}.feel2real.co.kr`(V926). nullable=전환기 fallback(없으면 경로형 유지) |
| name | VARCHAR(100) | Academy 이름 |
| logo_storage_key | VARCHAR(500) | 필수 로고 이미지 저장 key. 사용자 업로드가 없으면 서버가 기본 로고를 저장해 채우며, API 응답에는 노출하지 않음 |
| cover_storage_key | VARCHAR(500) | 선택 커버 이미지 저장 key. API 응답에는 노출하지 않음 |
| principal_photo_storage_key | VARCHAR(500) NULL | 히어로(V8 시안) 원장 대표사진 저장 key(V940). logo/cover와 별개 슬롯 — 개별 관리 방침에 따라 재사용하지 않음. API 응답에는 노출하지 않음 |
| textbook_cover1~3_storage_key | VARCHAR(500) NULL | 히어로 대표 교재 표지 3장 저장 key(V940). 시안이 3장 고정 배치라 가변 테이블 대신 슬롯 컬럼 3개. API 응답에는 노출하지 않음 |
| schedule_image_storage_key | VARCHAR(500) NULL | 개설 시간표(`sec-lessons` 하단 `.lesson-schedule-inner`) 달력 이미지 저장 key(V948). **이 섹션의 유일한 본문**이라 값이 없으면 공개 페이지에서 시간표 섹션이 렌더되지 않는다. 수업상품에서 파생하던 행 목록(`.schedule-list`)이 달력형으로 보이지 않아 걷어내고 이 이미지로 대체했다. 히어로는 아니지만 단일 이미지 슬롯이라 업로드/서빙 경로를 공유한다(`HeroMediaSlot.SCHEDULE`). API 응답에는 노출하지 않음 |
| intro | TEXT | 소개문 |
| lecture_minute_limit | INT NULL | 코디 인강 월 한도(분). null이면 설정 `codi.lecture.default-monthly-minute-limit`(기본 60분)을 쓰고, 0 이하면 무제한. F2R 내부 academy_id=0은 코드에서 항상 무제한. 사용/예약은 `codi_usage_counter`(LECTURE_MINUTE)로 집계(V1157) |
| status | ENUM | DRAFT / PUBLISHED. 현재 생성 시 PUBLISHED |
| page_settings | JSON NULL | 공개페이지 표시전용 설정(blogUrl/storeUrl/naverMapUrl/heroYoutubeUrl/sectionVisibility/sectionOrder/builderDraft/businessInfo). 쿼리 대상 아님(V924). `sectionOrder`는 공개 섹션 전체 순서 배열이며 canonical default는 `sec-hero`, `sec-linklist`, `sec-featured`, `sec-intro`, `sec-principal`, `sec-philosophy`, `sec-videos`, `sec-reviews`, `sec-lessons`, `sec-curriculum`, `sec-effect`, `sec-digitaltwin`, `sec-market`, `sec-payment`, `sec-social`. hero는 항상 index 0. 저장 시 빠진 관리 섹션은 canonical 위치로 채워 완전한 순서로 정규화한다(옛/캐시된 클라이언트 호환 — 예전 size-lock 400 제거). `sec-featured`(시즌/Featured 프로그램)·`sec-digitaltwin`(AI Native 교육 과정)은 opt-in 섹션이라 `sectionVisibility[id] === true`일 때만 렌더되고(기본 OFF, 기존 사이트 불변), 나머지 데이터 섹션은 명시적 `false`일 때만 숨는다. builderDraft는 허용 key 기반 Builder 상세 소개/커리큘럼 문구와 히어로 지표(`monthlyTuition`, `scoreImprovement`, `operationYears`), Education Storefront 문구(`featured*`, `aiProcess*` — 재사용 가능한 generic key, 학교명·연도·학원명 하드코딩 없음), 섹션별 독립 제목(`videosSectionTitle`·`socialSectionTitle` — 미설정 시 학원명 파생값/고정 문구 fallback) key-value이며 홈페이지 업로드 영상 참조는 양의 정수 문자열 `heroVideoId`/`principalVideoId`로 저장한다. 가변 리스트(원장 약력 `principalCareer`, 학원 특징 `introFeatures`)는 개행 결합 문자열 1개 key로 저장하며 long key 상한은 2000자다. `businessInfo`의 직접 저장값은 상호명·대표·주소·사업자등록번호·통신판매업신고번호·전화·이메일 7개다. `businessInfoUrl` record field는 legacy JSON 호환용이며 server가 사업자등록번호 숫자 10자리에서 canonical FTC URL로 파생한다. Null/blank raw는 공개 홈·블로그 목록·상세에서 필드별 마스킹 dummy로 표시하되 저장값으로 역유입하지 않는다. Footer는 `sectionOrder`/`sectionVisibility` 밖 fixed page chrome이라 항상 ordered sections 다음에 존재한다. |

#### 시드 Academy (edu-holic)

`handle='edu-holic'`인 Academy는 V928이 시드한 데이터다. **특별 취급은 없다** — 렌더도 편집 권한도
다른 Academy와 완전히 동일하다.

과거에는 전용 정적 템플릿(`public/academy_edu_holic`)으로 서빙하고 소유자 편집도 403으로 막는
예외 케이스였으나, 히어로/학원 소개 개편에 방해가 되어 템플릿·분기·`DemoAcademy` 상수를 모두 제거했다.
시드 row 자체는 남아 있으므로 `is_visible=TRUE`로 `/academies` 공개 목록·사이트맵에 노출되며,
목록 클릭 시 `AcademyPathRedirectInterceptor`가 서브도메인으로 301 한다.

#### ALB 요청 기반 학원 접근 통계 (V942)

`handle`은 사용자가 바꿀 수 있으므로 통계의 영속 식별자로 쓰지 않는다. ALB 로그의 요청 시점
`{handle}.feel2real.co.kr`을 `academy_handle_histories`의 유효기간으로 `academy_id`에 매핑한 뒤,
누적과 KST 일별 요청 수를 별도 테이블에 적재한다. Academy 삭제 시 관련 통계와 handle 이력은
`ON DELETE CASCADE`로 삭제한다.

| 테이블 | 핵심 컬럼 | 설명 |
|---|---|---|
| `academy_handle_histories` | `academy_id`, `handle`, `valid_from_utc`, `valid_to_utc` | handle 변경 전후 로그를 같은 Academy로 귀속시키는 유효기간 이력 |
| `academy_access_statistics` | `academy_id` PK, `total_request_count`, `last_log_at` | 성공한 공개 루트 문서 요청의 누적값 |
| `academy_access_daily_statistics` | `(academy_id, access_date)` PK, `request_count` | `Asia/Seoul` 날짜별 요청 수 |
| `alb_access_log_imports` | `object_key_hash` PK, `object_key`, `etag`, `imported_request_count` | 같은 S3 ALB 로그 객체 재처리 시 중복 가산을 막는 처리 원장 |

집계 대상은 ALB status `200~399`인 `GET https://{handle}.feel2real.co.kr/` 요청이다. query string은
허용하지만 정적 파일·하위 경로·실패 응답은 제외한다. IP, user-agent, 로그인 ID는 저장하지 않는다.
이 값은 **요청 수**이며 사람 수·순방문자·세션 수가 아니다.

### 4.15 academy_subjects ✅

Academy ↔ 과목 M:N 매핑. 현재 UI는 단일 선택처럼 동작하지만 schema는 복수 과목을 허용한다.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| academy_id | BIGINT FK | `academies.academy_id` |
| subject_id | INT FK | `subjects.subject_id` |

### 4.16 academy_target_groups ✅

Academy 대상 학생군.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| academy_id | BIGINT FK | |
| target_group | ENUM | ELEMENTARY / MIDDLE / HIGH / UNIVERSITY / ADULT |

### 4.17 academy_regions ✅

Academy 운영 지역. 최대 3개까지 입력한다. `district='ALL'`이면 해당 city 전 지역을 뜻한다.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| region_id | BIGINT PK | |
| academy_id | BIGINT FK | |
| city | VARCHAR(50) | 예: 서울시 |
| district | VARCHAR(50) | 예: 서초구, 또는 ALL |
| display_name | VARCHAR(100) | 예: 서울시 전 지역 / 서울시 서초구 |

**UNIQUE:** `(academy_id, city, district)`

### 4.18 lesson_products ✅

Academy에 노출되는 수업 상품. “주 3회”, “한 달”, “100만원 이하”, “가능 요일” 같은 후속 검색 필터를 위해 가격/일정/요일을 구조화해서 저장한다. V931은 기존 row를 backfill하지 않고 전용 편집기의 공개 문구/theme/생성 key/작성 revision 컬럼을 nullable로 추가했다. V944는 LMS 강좌관리 표와 편집기가 공유하는 학교·학년 자유문구를 nullable로 추가하며 기존 row는 backfill하지 않는다.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| lesson_id | BIGINT PK | |
| academy_id | BIGINT FK | `academies.academy_id` |
| name | VARCHAR(100) | 수업명 |
| description | TEXT | 수업 설명 |
| school_name | VARCHAR(100) NULL | 학교 자유문구. blank는 null로 정규화하며 학교 master와 연결하지 않는다 |
| grade_label | VARCHAR(50) NULL | 학년 자유문구. blank는 null로 정규화하며 enum/filter 계약을 만들지 않는다 |
| lesson_type | ENUM NULL | SUBSCRIPTION / SHORT_TERM. V932에서 NOT NULL 해제 — 편집기가 받지 않는다 |
| target_group | ENUM NULL | Academy `TargetGroup`과 동일: ELEMENTARY / MIDDLE / HIGH / UNIVERSITY / ADULT. V927이 기존 데이터를 HIGH로 backfill한 뒤 NOT NULL DEFAULT 'HIGH'로 두었으나, V932에서 제약과 기본값을 모두 해제 — 지정하지 않은 대상이 공개 카드·검색 필터에 노출되지 않게 한다 |
| price_amount | INT | 가격. `price_unit=NEGOTIABLE`이면 NULL 가능 |
| price_unit | ENUM NULL | MONTH / COURSE / NEGOTIABLE. V932에서 NOT NULL 해제 |
| price_summary | VARCHAR(100) NULL | 표시용 가격 문구. V932에서 NOT NULL 해제 |
| max_capacity | INT NULL | 정원. V932에서 NOT NULL 해제. **NULL은 무제한 접수**를 뜻하며 `isFull()`은 false, `remainingCapacity()`는 null |
| current_count | INT | 현재 승인 신청 인원. `lesson_applications.status=APPROVED` 신청/취소와 함께 증감 |
| schedule_type | ENUM NULL | WEEKLY / PERIOD / CONSULTATION. V932에서 NOT NULL 해제 |
| weekly_count | INT | 주간 수업 횟수 |
| start_date | DATE | 기간형 시작일 |
| end_date | DATE | 기간형 종료일 |
| duration_weeks | INT | 기간형 기간(주) |
| duration_months | INT | 기간형 기간(개월) |
| schedule_summary | VARCHAR(200) NULL | 표시용 일정 문구. V932에서 NOT NULL 해제 |
| status | ENUM | DRAFT / PUBLISHED / HIDDEN |
| is_visible | BOOLEAN | 공개 노출 여부. Admin visibility 변경과 신청 인원 변경은 authoring revision에 영향 없음 |
| tab_guidance_label | VARCHAR(120) NULL | 편집기 탭 안내 문구 |
| tab_short_name | VARCHAR(80) NULL | 편집기 탭 짧은 이름 |
| kicker | VARCHAR(200) NULL | 마케팅 상단 보조 문구 |
| highlight | VARCHAR(300) NULL | 핵심 강조 문구 |
| learner_need | VARCHAR(300) NULL | 학습자 요구 문구 |
| core_detail_title | VARCHAR(200) NULL | 핵심 상세 제목 |
| explanation_1 | VARCHAR(500) NULL | 상세 설명 1 |
| explanation_2 | VARCHAR(500) NULL | 상세 설명 2 |
| explanation_3 | VARCHAR(500) NULL | 상세 설명 3 |
| theme_key | VARCHAR(20) NULL | NAVY / TEAL / PURPLE / ORANGE / SKY / PINK / GREEN. 레거시 NULL 응답 기본값은 NAVY |
| creation_key | VARCHAR(36) NULL | 편집기 신규 항목의 안정적 UUID 키. Academy 범위에서만 유일 |
| authoring_revision | BIGINT NULL | 작성 필드 낙관적 revision. 레거시 NULL의 유효값은 0 |
| media_image_key | VARCHAR(500) NULL | 대표 미디어 이미지의 FileStorage key. `media_video_id`와 배타 |
| media_video_id | BIGINT NULL FK | 대표 미디어 영상 `academy_videos.video_id`. `media_image_key`와 배타 |
| ot_video_id | BIGINT NULL FK | 수업 OT 영상 `academy_videos.video_id`. 대표 미디어와 독립 |

**UNIQUE/INDEX:**
- `uk_lesson_products_academy_creation_key (academy_id, creation_key)` — nullable 복합 UNIQUE. 서로 다른 Academy는 같은 creation key를 사용할 수 있음
- `idx_lesson_products_media_video (media_video_id)`
- `idx_lesson_products_ot_video (ot_video_id)`
- `fk_lesson_products_media_video` → `academy_videos(video_id)` **ON DELETE SET NULL**
- `fk_lesson_products_ot_video` → `academy_videos(video_id)` **ON DELETE SET NULL**

**대표 미디어(히어로) 규칙:**
- **XOR 불변식**: `media_image_key`와 `media_video_id`는 동시에 non-null일 수 없다. 둘 다 null이면 "미디어 없음"이다. 엔티티(`updateAuthoringDetails`)와 collection 저장 양쪽에서 검증한다.
- **OT 영상은 별도 객체**: `ot_video_id`는 대표 이미지/영상과 독립적으로 저장·교체·해제한다. 대표 미디어 XOR에 포함하지 않으며 같은 학원 소유 영상만 참조할 수 있다.
- **`media_type` 컬럼은 없다.** 위 두 컬럼에서 파생하며 응답 DTO(`LessonResponse.mediaType`)에서만 표현한다. 컬럼으로 만들면 동기화 지점만 늘어난다.
- **영상은 학원 풀 공유**: durable upload 예약과 외부 링크 영상(`source_kind='EXTERNAL_LINK'`)을 포함해 Academy당 최대 30개다. `academy_videos`에 `lesson_id`를 두는 양방향 참조는 쓰지 않는다 — 두 컬럼이 서로 다른 동시성 계약으로 쓰이는데 화해자가 없어 드리프트가 남는다.
- **FK가 RESTRICT가 아닌 이유**: `lesson_products`(V3)와 `academy_videos`(V930)가 **둘 다** `academies`에서 `ON DELETE CASCADE`다. 여기에 RESTRICT를 걸면 InnoDB가 형제 캐스케이드 순서를 보장하지 않아 `DELETE FROM academies`가 errno 1451로 실패한다. 회원 탈퇴(`UserService.withdraw()`)는 `users → academies` 2단계라 함께 깨지고, `Academy`에 `@OneToMany`가 없어 JPA로 순서를 조정할 seam도 없다.
- **사용자 대면 삭제 차단은 서비스 계층**: `AcademyVideoService.delete()`가 대표 미디어 또는 OT 영상으로 참조 중인 수업상품이 있으면 `400`으로 막는다. 그 판정이 read-then-write라 해당 메서드만 `@Transactional`이고 참조 행에 락을 잡는다. FK는 최후 방어선일 뿐이다.
- **silent detach 경로**: 서비스를 우회한 직접 SQL로 영상 row를 지우면 참조가 조용히 null이 되어 "미디어 없음"으로 degrade된다. 현재 프로덕션 경로 중 그런 것은 없다(학원/회원 삭제는 두 테이블을 함께 캐스케이드하고, `db/dev-seed/R__*`에는 DELETE/TRUNCATE가 없다). 네 번째 경로를 추가하지 말 것.
- **공개 노출**: 이미지 storage key는 공개 응답에 싣지 않는다. `GET /api/academies/{slug}/lessons/{id}/hero-image`로만 나간다. 대표 영상과 별도 OT 영상은 각각 썸네일만 렌더하고 클릭 시에만 `/stream`을 붙인다(`app.video.serve-permits`=4가 전체 공개 트래픽 상한이다).
- 공개 학원 페이지의 영상 섹션도 최대 10개이며, 대표 영상은 `videoId`로 같은 Academy 영상 풀을 직접 참조한다.

**작성 상태/revision 규칙:**
- canonical 작성 상태는 운영 필드(이름/설명/**학교·학년**/유형/대상/가격/정원/일정), 공개 문구, theme, status를 포함한다. `current_count`, `is_visible`, audit timestamp, `creation_key`, revision 자체는 제외한다. 학교·학년만 달라져도 변경으로 분류해 revision을 한 번 증가시키며 trim 후 같은 값 또는 blank→null 재시도는 replay다.
- collection 신규 생성은 `authoring_revision=1`로 시작한다. 기존 수업은 canonical 작성 상태 또는 hide 상태가 실제로 달라질 때 한 번 증가한다. 상태가 같은 재시도는 증가하지 않는다.
- 신청/취소의 `current_count`와 Admin의 `is_visible` 변경은 revision 중립이다. Tutor hide는 `status=HIDDEN` 변경 때문에 처음 한 번만 증가한다.
- nullable 레거시 `theme_key`/`authoring_revision`은 읽을 때 각각 NAVY/0으로 해석한다. 저장 요청에 포함된 수업만 lazy normalization하며, 요청에서 빠진 수업은 수정하지 않는다.
- `creation_key`는 신규 draft 재시도 식별자다. 같은 Academy 안에서 같은 key와 같은 canonical 상태는 replay로 처리하고, 다른 상태면 binding conflict로 거부한다.
- 강사용 `LessonResponse`는 non-null 학교·학년을 반환하지만 공개 `LessonResponse.fromPublic()`은 두 property 자체를 생략한다. LMS 강좌관리 API는 별도 최소 DTO만 사용한다.

**기존 row writer 잠금 규칙:**
- collection 저장은 creation-key binding을 entity가 아닌 scalar projection으로 해석하고, 대상 lesson ID 합집합을 `lesson_id ASC` 순서의 `PESSIMISTIC_WRITE` query로 처음 hydrate한다. 잠금 뒤에 revision/canonical 상태를 비교한다.
- legacy 단일 PUT, Tutor hide, Admin visibility도 `findForUpdateByLessonId`로 같은 row lock을 획득한다.
- 학생 신청/취소는 기존 pessimistic lock을 유지한다. 이 writer들과 Admin visibility는 revision을 올리지 않지만, 동일 row lock으로 작성 저장과의 덮어쓰기를 막는다.

### 4.19 lesson_weekdays ✅

수업 상품의 반복 요일.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| lesson_id | BIGINT FK | `lesson_products.lesson_id` |
| weekday | ENUM | MONDAY / TUESDAY / WEDNESDAY / THURSDAY / FRIDAY / SATURDAY / SUNDAY |

---


### 4.20 lesson_applications ✅

학생이 공개 수업 상품에 신청한 상태. MVP는 강사 승인/거절 없이 정원 검증 후 즉시 승인한다. 같은 학생이 같은 수업에 중복 신청하지 못하도록 1 row만 유지한다.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| application_id | BIGINT PK | |
| lesson_id | BIGINT NOT NULL FK | `lesson_products.lesson_id` |
| student_id | BIGINT NOT NULL FK | `students.student_id` |
| conversation_id | BIGINT NULL FK | `conversations.conversation_id`. 수업 신청 시 연결된 학습 대화 (V9 추가). nullable — 신규 신청 시 자동 생성되거나 학생이 선택. ON DELETE SET NULL. |
| status | ENUM | APPROVED / CANCELED. PENDING/REJECTED는 MVP 제외 |
| applied_at | TIMESTAMP NOT NULL | 신청/재신청 시각 |
| canceled_at | TIMESTAMP | 취소 시각 |

**UNIQUE/INDEX:**
- `UNIQUE (student_id, lesson_id)` — 동일 학생의 동일 수업 중복 신청 방지
- `INDEX (student_id, status)` — 학생 신청 목록
- `INDEX (lesson_id, status)` — 수업별 승인 인원/강사 목록

**상태/매핑 규칙:**
- 신청 성공: 정원 검증 후 즉시 `APPROVED`, `lesson_products.current_count += 1`. `conversationId`를 전달하면 소유 학생 검증 후 연결, null이면 "{수업명} 학습 대화" 제목으로 자동 생성.
- 중복 신청: 기존 row가 `APPROVED`면 거부. `CANCELED`면 같은 row를 `APPROVED`로 재활성화 + conversation 연결.
- 취소: `CANCELED`, `current_count -= 1`. conversation 연결은 이력 보존을 위해 유지 (끊지 않음).
- **TUTOR 권한 가드 SoT**: `lesson_applications.status=APPROVED` 기반 (`tutor_student_map` 호출 제거 — V9 이후).

### 4.21 tutor_student_map ⭐ 강사-학생 매핑 (Phase 2 부활)

원래 PRD에서 제거됐다가 Phase 2 §5.5에서 부활. TUTOR가 학생 conversation·자료에 접근할 때의 권한 가드 기반이다.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| mapping_id | BIGINT PK | |
| tutor_user_id | BIGINT NOT NULL FK | `users.user_id` (TUTOR role) — `academies.tutor_user_id`와 명명 통일 |
| student_id | BIGINT NOT NULL FK | `students.student_id` |
| is_active | BOOLEAN NOT NULL DEFAULT TRUE | 활성 매핑만 가드 통과 |

**INDEX/UNIQUE:**
- `UNIQUE (tutor_user_id, student_id)` — 동일 쌍 중복 금지
- `INDEX (tutor_user_id, is_active)` — 강사 진입 시 매핑 학생 조회
- `INDEX (student_id, is_active)` — 학생 자료 접근 시 매핑 강사 조회

> Phase 2 단순화:
> - 과목 분리 안 함 (MVP는 영어 단일). 다과목 도입 시 별도 매핑 테이블이 더 깔끔.
> - 매핑 자체의 CRUD UI는 미구현 — `db/dev-seed/V901`로만 시드 (또는 운영에서 SQL 직접). 추후 admin UI 추가.
> - 3차 매칭 플랫폼화(§0)에서 자동 매칭 흐름으로 대체될 예정.
>
> **⚠️ V9 이후 변경사항**: TUTOR 권한 가드의 SoT가 `tutor_student_map.is_active` → `lesson_applications.status=APPROVED`로 이전됨 (`AuthenticatedUserResolver` 교체). `activate/deactivateTutorStudentMap` 호출은 `LessonApplicationService`에서 제거됨. **테이블/엔티티/레포는 유지** — 별도 cleanup PR에서 DROP 예정.

### 4.22 learning_materials ⭐ 학습자료 (Phase 2)

Admin 또는 TUTOR가 학생에게 부여한 학습자료. 한 conversation 컨텍스트 안에서 부여한다. 문제 PDF는 **선택**이며, 없으면 title·description만으로 부여할 수 있다(V13).

| 컬럼 | 타입 | 설명 |
|------|------|------|
| material_id | BIGINT PK | |
| student_id | BIGINT NOT NULL FK | `students.student_id` |
| conversation_id | BIGINT NOT NULL FK | `conversations.conversation_id` — 부여 컨텍스트 |
| problem_source_id | BIGINT **NULL** FK | `sources.source_id`. `source_type=HOMEWORK_PROBLEM`, `file_type=UNKNOWN`(raw PDF). **V13에서 NOT NULL → NULL 허용** — PDF 없이 부여 시 NULL (nullable FK) |
| assigned_by | BIGINT NOT NULL FK | `users.user_id` (Admin 또는 TUTOR). role 무관 |
| title | VARCHAR(200) NOT NULL | 학생에게 보이는 제목 |
| description | TEXT | 안내 메시지 (nullable) |
| status | ENUM | `ASSIGNED` / `COMPLETED`. 학생이 풀이 결과를 올리면 COMPLETED로 전이 |
| assigned_at | DATETIME NOT NULL | 부여 시각 |
| completed_at | DATETIME | 풀이 결과 업로드 시각 |
| **reviewed** | BOOLEAN NOT NULL DEFAULT FALSE | 강사/Admin 확인(채점 완료) 여부 (V11) |
| **reviewed_at** | DATETIME NULL | 확인 시각 (V11) |
| **reviewed_by** | BIGINT NULL FK | `users.user_id` ON DELETE SET NULL — 확인한 사용자 (V11) |

**INDEX:** `idx_learning_materials_student_status (student_id, status)`, `idx_learning_materials_conversation (conversation_id)`

> 문제 PDF는 `FileStorage.saveRaw`로 raw 보관 → 학생이 PDF로 그대로 다운로드 가능. LLM 분석은 안 함.
>
> **PDF 없는 부여 (V13)**: `assign`에서 `file`이 없으면 `problem_source_id=NULL`로 저장하고 source 생성/`conversation_sources` 링크를 스킵한다. 이 숙제는 `/view`·`/download`가 404를 반환하므로 프론트는 응답의 `hasProblemFile=false`로 문제 PDF 뷰어/다운로드 버튼을 숨기고 description을 본문에 노출한다.
>
> **`reviewed` 상태 머신**: 강사/Admin이 `PATCH /api/learning-materials/{id}/reviewed` body `{reviewed:true}`로 확인 완료 표시. 학생이 재제출(`complete`)하면 자동으로 `reviewed=false` 리셋.

### 4.23 learning_material_answers ⭐ 학생 풀이 결과물 매핑 (Phase 2)

한 학습자료에 학생이 올린 풀이 파일(이미지/PDF) 매핑.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| answer_id | BIGINT PK | |
| material_id | BIGINT NOT NULL FK | `learning_materials.material_id` (ON DELETE CASCADE) |
| source_id | BIGINT NOT NULL FK | `sources.source_id`. `source_type=HOMEWORK_ANSWER`, `file_type=UNKNOWN` |
| order_num | INT NOT NULL | 업로드 순서 (1부터) |

**INDEX:** `idx_learning_material_answers_material (material_id)`

> 재업로드는 row 전체 삭제 후 재INSERT (대치 모드). 부분 수정 안 함 — UX/구현 모두 단순.
>
> **conversation_sources 연동 (PR1)**: 업로드 시 `source_type=HOMEWORK_ANSWER` source를 `conversation_sources`에 링크 + `metadata` SourceSummary append → AI Chat 접근 가능. 재업로드 시 기존 answer source 링크 먼저 제거(FK-safe) 후 신규 링크.

### 4.24 learning_material_feedbacks ✅ 강사 피드백 매핑 (V11 스키마, PR2 엔티티/엔드포인트 구현)

강사가 학생 풀이에 붙여주는 채점·피드백 PDF 매핑. 스키마(V11) + JPA 엔티티(`LearningMaterialFeedback`) + 엔드포인트 모두 구현 완료.

| 컬럼 | 타입 | 설명 |
|------|------|------|
| feedback_id | BIGINT PK | |
| material_id | BIGINT NOT NULL FK | `learning_materials.material_id` (ON DELETE CASCADE) |
| source_id | BIGINT NOT NULL FK | `sources.source_id`. `source_type=HOMEWORK_FEEDBACK` (ON DELETE CASCADE) |
| order_num | INT NOT NULL | 업로드 순서 (1부터) |
| created_at / updated_at / created_by / updated_by | BaseEntity 감사 컬럼 | |

**INDEX:** `idx_learning_material_feedbacks_material (material_id)`

> `learning_material_answers` 구조를 미러. `source_type=HOMEWORK_FEEDBACK`(V11 추가)인 source를 material에 연결.
> PR2 구현 완료: `LearningMaterialFeedback` 엔티티, 피드백 업로드(`POST .../feedback`) / 미리보기(`GET .../feedback/{fid}/file`) / 삭제(`DELETE .../feedback/{fid}`) 엔드포인트.
> 피드백 source는 `conversation_sources`에 편입 — AI Chat 접근 가능. 학생 재제출 시 기존 피드백 전체 삭제(stale 정리). material 삭제 시 피드백 source/storage/링크도 cascade 정리.

---


### 4.25 academy_blog_posts ✅

Academy별 공개/비공개 블로그 글. 공개 상태(`PUBLISHED` + `is_visible=true`)이고 Academy도 공개 상태인 글만 public API와 `/academy-posts`에 노출한다.

| column | type | note |
|---|---|---|
| post_id | BIGINT PK | |
| academy_id | BIGINT FK | `academies.academy_id` |
| title | VARCHAR(200) | |
| slug | VARCHAR(160) | Academy 내 unique |
| summary | VARCHAR(500) | |
| content_json | LONGTEXT | Tiptap JSON 원본 |
| content_html | LONGTEXT | sanitizer 적용 HTML |
| meta_title / meta_description | VARCHAR | SEO 메타 |
| status | ENUM | `DRAFT`, `PUBLISHED` |
| is_visible | BOOLEAN | public 노출 여부 |
| published_at | TIMESTAMP nullable | 발행 시각 |

### 4.26 academy_blog_source ✅

Academy 블로그 본문 이미지 메타데이터. 기존 FileStorage를 재사용하고, public 글에 연결된 이미지는 public inline 조회를 허용한다.

| column | type | note |
|---|---|---|
| source_id | BIGINT PK | |
| academy_id | BIGINT FK | `academies.academy_id` |
| post_id | BIGINT nullable FK | 작성 중 이미지는 null 가능 |
| source_type | ENUM | 현재 `IMAGE` |
| original_filename / stored_filename | VARCHAR | |
| storage_key | VARCHAR(500) | FileStorage key |
| file_url | VARCHAR(500) | public image URL |
| content_type | VARCHAR(100) | sanitizer 후 `image/jpeg` |
| file_size | BIGINT | bytes |
| sort_order | INT | 본문 삽입 순서 |

### 4.27 academy_blog_post_likes ✅

공개 Academy 블로그 글 추천/좋아요. 로그인 사용자만 누를 수 있고 사용자별 글 1회 unique 제약을 둔다. 다시 누르면 row를 삭제해 취소한다. 추천 가능 기간은 application 설정 `app.academy-blog.like-allowed-days` 기본 30일이다.

| column | type | note |
|---|---|---|
| like_id | BIGINT PK | |
| post_id | BIGINT FK | `academy_blog_posts.post_id`, cascade delete |
| user_id | BIGINT FK | `users.user_id`, cascade delete |
| created_at / updated_at | TIMESTAMP | 추천 시각 / 감사 |

제약/인덱스:
- `UNIQUE(post_id, user_id)`로 사용자별 1회 제한
- `(post_id, created_at)` 인덱스로 최근 추천순 집계

### 4.28 academy_page_layouts ✅ (Academy Builder Phase 1)

Academy 한 곳당 1개의 페이지 레이아웃을 보존한다(Academy Builder 토대). `layout_json`은 raw HTML/CSS가 아닌 **allowlist 기반 semantic JSON**만 담는다. Academy 삭제 시 FK `ON DELETE CASCADE`로 함께 제거된다. (V921)

| column | type | note |
|---|---|---|
| layout_id | BIGINT PK | |
| academy_id | BIGINT FK UNIQUE | `academies.academy_id`, cascade delete. 1 Academy ↔ 1 layout |
| layout_version | INT NOT NULL | 스키마 버전, 기본 1 |
| layout_json | LONGTEXT NOT NULL | semantic 레이아웃 직렬화 JSON |
| created_at / updated_at / created_by / updated_by | | 감사 |

제약/인덱스:
- `UNIQUE(academy_id)`로 Academy당 레이아웃 1건 보장

**Semantic Layout Contract** — `layout_json`은 `{ "version": int, "blocks": [ { "type", "order", "config" } ] }` 형태. `type`은 allowlist 만 허용:
`topNav`, `hero`, `quote`, `teachers`, `curriculum`, `consultationCta`, `blogPreview`. 자유 HTML/CSS·기타 타입은 거부된다. 기본 레이아웃 block 순서는 위 나열 순. `consultationCta`는 Phase 1에서 `state=PREPARING, enabled=false`(결제/CRM 액션 타깃 없음), 아직 콘텐츠 없는 영역(teachers 등)은 `placeholder=true`. 텍스트 값은 user-generated content로 보고 공개 렌더 단계에서 escape/sanitize한다.

**Legacy fallback (Phase 2):** `AcademyPageLayoutService.resolveLayoutSchema(academy)`는 저장 레이아웃이 있으면 역직렬화해 반환하고, 없으면(레이아웃 생성 전 레거시 Academy) `AcademyDefaultLayoutFactory`로 기본 레이아웃을 결정적으로 생성해 반환한다. read-only(저장 안 함) — 공개 렌더가 레거시 row도 안전하게 그릴 수 있게 한다.

**공개 렌더 (Phase 3):** `AcademyLayoutPageController`가 `GET /academies/{slug}/preview`에서 `resolveLayoutSchema`로 얻은 block을 order대로 Thymeleaf(`public/academy_layout_preview`)로 SSR한다. 기존 CSR 페이지(`/academies/{slug}`)는 그대로 두고 신규 경로로 병행한다. block 텍스트는 `th:text`로 escape하며, `placeholder=true`·`consultationCta.state=PREPARING`은 안전한 안내 영역으로 렌더한다. `blogPreview`는 `AcademyBlogService.listPublic(slug)`을 config `limit`개로 잘라 노출한다.

**생성/수정 API (Phase 4 백엔드):** `AcademyLayoutApiController`가 `GET/PUT/DELETE /api/tutor/academy/layout`로 본인 Academy 레이아웃을 조회/upsert/삭제한다(owner guard = `AcademyService.requireMyAcademy`). PUT은 전체 schema upsert(`saveLayout`, 1 Academy 1 레이아웃, allowlist 위반 400), DELETE는 물리 삭제 후 기본 레이아웃 fallback. 빌더 UI(화면단)는 이 API를 호출하는 별도 작업으로 이어진다.

> Phase 1 범위: 보존 모델 + 기본 레이아웃 생성기 + allowlist 검증. Phase 2: legacy fallback resolver. Phase 3: 공개 렌더(SSR, 신규 라우트 병행). Phase 4: 생성/수정/삭제 API. 빌더 UI(Thymeleaf+JS)는 이후 작업.

### 4.30 lesson_community_categories ✅

Lesson 단위 커뮤니티의 강사/Admin 생성 커스텀 탭. 기존 DB 호환상 테이블명은 categories를 유지하지만 UI 용어는 “탭”으로 통일한다. 기본 탭(`전체글`, `일반글`, `Q&A`, `공지`)은 코드/쿼리로 제공하며 이 테이블에는 커스텀 탭만 저장한다.

| column | type | note |
|---|---|---|
| category_id | BIGINT PK | |
| lesson_id | BIGINT FK | `lesson_products.lesson_id` |
| name | VARCHAR(50) | lesson 내 unique |
| sort_order | INT | 기본 0 |
| is_visible | BOOLEAN | 레거시 호환 필드. 현재 탭 삭제는 하드 삭제이며 삭제 전 글은 일반글로 이동 |

### 4.31 lesson_community_posts ✅

Lesson 단위 커뮤니티 게시글. 일반글/Q&A/공지 유형을 가진다.

| column | type | note |
|---|---|---|
| post_id | BIGINT PK | |
| lesson_id | BIGINT FK | `lesson_products.lesson_id` |
| category_id | BIGINT nullable FK | `lesson_community_categories.category_id` |
| author_user_id | BIGINT FK | 작성자 `users.user_id` |
| post_type | VARCHAR(20) | `GENERAL`, `QNA`, `NOTICE` |
| title | VARCHAR(150) | |
| content | TEXT | 최대 5000자 app validation |
| qna_public | BOOLEAN | Q&A 공개 여부. Q&A가 아니면 false |
| is_visible | BOOLEAN | 삭제는 물리 삭제가 아니라 false 숨김 |
| hidden_at / hidden_by_user_id | DATETIME / BIGINT | 숨김 처리 감사 정보 |

권한 정책:
- lesson 소유 강사, 해당 lesson APPROVED 학생, ADMIN만 접근한다.
- Q&A 비공개 글은 작성 학생 + lesson 소유 강사 + ADMIN만 읽는다.
- 글 수정은 작성자만 가능하다.
- 글 숨김은 작성자, lesson 소유 강사, ADMIN이 가능하다.

### 4.32 lesson_community_comments ✅

Lesson community 게시글의 댓글. 부모 글 읽기 권한과 동일한 범위에서 노출한다.

| column | type | note |
|---|---|---|
| comment_id | BIGINT PK | |
| post_id | BIGINT FK | `lesson_community_posts.post_id` |
| author_user_id | BIGINT FK | 작성자 |
| content | TEXT | 최대 5000자 app validation |
| is_visible | BOOLEAN | 삭제는 물리 삭제가 아니라 false 숨김 |
| hidden_at / hidden_by_user_id | DATETIME / BIGINT | 숨김 처리 감사 정보 |

댓글 수정은 작성자만 가능하고, 숨김은 작성자/lesson 소유 강사/ADMIN이 가능하다.

### 4.33 lesson_community_attachments ✅

Lesson community 전용 첨부파일. conversation source/homework와 자동으로 섞지 않는다.

| column | type | note |
|---|---|---|
| attachment_id | BIGINT PK | |
| post_id | BIGINT nullable FK | 게시글 첨부일 때 사용 |
| comment_id | BIGINT nullable FK | 댓글 첨부일 때 사용 |
| uploader_user_id | BIGINT FK | 업로더 |
| original_file_name | VARCHAR(255) | 원본 파일명 |
| content_type | VARCHAR(100) | 응답 Content-Type |
| file_size | BIGINT | bytes |
| storage_key | VARCHAR(500) | FileStorage key |
| is_visible | BOOLEAN | 부모 글/댓글 숨김 시 UI 미노출 |

첨부는 글/댓글 작성 시 최대 10개까지 저장한다. 파일 용량/이미지 degrade 정책은 서비스 공통 업로드 정책 후속으로 분리한다.

### 4.34 community_posts ✅ 공개 커뮤니티 질문(Question) (V914 → V915 Q&A전환 → V916 게시판모델)

lesson_community와 별개의 **공개 Q&A 공간**(`/community`). 2계층: 질문(community_posts) → 답변(answers). (V917에서 댓글 폐기 — 답변과 겹침.) 읽기는 비로그인 포함 누구나, 작성/답변/좋아요=로그인, 수정=작성자, 삭제=작성자/Admin soft hide. (테이블명은 레거시 호환으로 community_posts/post_id 유지 — 의미상 Question.)

**게시판 모델(V916)**: dev-topic 카테고리 enum을 폐기하고 `board_type` + `subject_id`로 전환. 탭 = 전체(필터 없음) / 자유게시판(`FREE`) / Q&A(`QNA`) / 과목(`SUBJECT`, `subjects` 테이블 동적 참조 — 현재 영어, 추후 국어·수학 등). `SUBJECT`일 때만 `subject_id` 세팅, 그 외 NULL.

| column | type | note |
|---|---|---|
| post_id | BIGINT PK | =question id |
| author_user_id | BIGINT FK users NOT NULL | 작성자 |
| board_type | VARCHAR(20) NOT NULL | enum name() 저장. F2R 커뮤니티: `FREE`(자유게시판) / `QNA`(Q&A) / `SUBJECT`(과목). 공개 BuildIt Wiki(/wiki): `EXAM_REVIEW`(시험 후기) / `VARIANT`(변형문제) / `MATERIAL`(자료 공유·요청). 같은 테이블, 목록은 `scope`(community/wiki)로 분리. enum 값 추가는 마이그레이션 불필요(CHECK 없음). UI에 한글 라벨 |
| subject_id | INT NULL FK subjects(subject_id) | `board_type=SUBJECT`일 때만. UI 라벨=과목 한글명(name_ko) |
| title | VARCHAR(150) NOT NULL | **keyword 검색 대상(lower(title))** |
| content_json | LONGTEXT NOT NULL | Tiptap 원본 JSON |
| content_html | LONGTEXT NOT NULL | sanitize된 HTML. ⚠ LOB라 lower() 검색 금지(FunctionArgumentException) → keyword는 title만 |
| is_visible | BOOLEAN NOT NULL DEFAULT TRUE | soft hide |
| hidden_at / hidden_by_user_id | DATETIME(6) / BIGINT FK users NULL | 숨김 시각/주체 |
| (BaseEntity) | created_at/updated_at/created_by/updated_by | |

인덱스: `idx_community_posts_board_subject_visible(board_type, subject_id, is_visible, created_at, post_id)`(게시판/과목 탭+최신), `idx_community_posts_visible_created(is_visible, created_at, post_id)`, `idx_community_posts_author`.

### 4.35 answers ✅ 질문에 대한 답변 (V914)

질문당 N개. Tiptap 본문. 작성=로그인, 수정=작성자, 삭제=작성자/Admin soft hide.

| column | type | note |
|---|---|---|
| answer_id | BIGINT PK | |
| question_id | BIGINT FK community_posts(post_id) (ON DELETE CASCADE) | soft-hide라 CASCADE 휴면 |
| author_user_id | BIGINT FK users NOT NULL | |
| content_json / content_html | LONGTEXT | Tiptap, sanitize |
| is_visible / hidden_at / hidden_by_user_id | | soft hide |
| (BaseEntity) | | |

인덱스: `idx_answers_question_visible_created(question_id, is_visible, created_at)`(답변 목록), `idx_answers_author`.

### 4.36 community_comments ❌ 폐기 (V914 생성 → V917 DROP)

공개 커뮤니티는 **질문→답변 2계층**으로 단순화(댓글 폐기). 답변(Tiptap 서식/이미지)이 plain text 댓글과 기능상 겹쳐 댓글 계층 제거. V917에서 `DROP TABLE community_comments`. (lesson_community_comments는 별개 도메인 — 유지.)

### 4.37 community_post_likes ✅ 질문 좋아요(추천) (V914)

질문에만. 사용자-질문당 1회(UNIQUE), 토글. 작성 후 N일(`app.community.like-allowed-days`, 기본 30, **운영자 설정 변경 가능**) 이내만. 추천순=최근 `app.community.recommendation-window-days`(기본 7)일 좋아요 수.

| column | type | note |
|---|---|---|
| like_id | BIGINT PK | |
| post_id | BIGINT FK community_posts (ON DELETE CASCADE) | MVP soft-hide라 CASCADE 휴면 |
| user_id | BIGINT FK users (ON DELETE CASCADE) | |
| (BaseEntity) | created_at 등 | 추천순 윈도우 집계 기준 |

UNIQUE `uk_community_post_likes_post_user(post_id, user_id)`, 인덱스 `idx_community_post_likes_post_created(post_id, created_at)`.

### 4.38 academy_videos ✅ 비동기 학원 홍보 영상 (V930 → V936~V938)

승인된 raw를 즉시 공개하고, durable DB job이 나중에 H.264/AAC MP4와 poster를 만든다.
공개 가능 lifecycle과 최적화 상태는 분리한다. 모든 소유권 검사는 별도 owner 컬럼 없이
`academy_videos.academy_id → academies.tutor_user_id`로만 파생한다.

| column | type | note |
|---|---|---|
| video_id | BIGINT PK | |
| academy_id | BIGINT FK academies (RESTRICT) | 영상·세션·cleanup이 남아 있는 Academy 물리 삭제 차단 |
| original_filename | VARCHAR(255) | 표시용 원본명 |
| lifecycle_status | VARCHAR(20) NOT NULL | `READY` / `DELETING` / migration-only `UNAVAILABLE` |
| active_source | VARCHAR(20) NOT NULL | `RAW` / `NORMALIZED` |
| raw_storage_key / raw_media_type / raw_size_bytes | | 승인 raw의 불투명 key, canonical media type, 양수 크기 |
| normalized_storage_key / normalized_media_type / normalized_size_bytes | | 성공 산출물. media type은 `video/mp4` |
| thumbnail_key | VARCHAR(500) NULL | RAW 공개 중에는 nullable, NORMALIZED에는 필수 |
| duration_ms | BIGINT | 밀리초 정밀도. `<=120000` 허용 |
| width / height | INT | 검증된 source metadata |
| source_version | BIGINT NOT NULL | lifecycle/source 전이 CAS용 명시 버전(`>=0`), JPA `@Version` 아님 |
| raw_cleanup_status | VARCHAR(20) NOT NULL | `NOT_REQUIRED` / `PENDING` / `DONE` |
| created_at / updated_at / created_by / updated_by | | 감사 |

**source 불변식:** 공개 `RAW`는 READY이며 raw key/type/양수 size와 `NOT_REQUIRED`가 필수다.
삭제 tombstone인 `DELETING + RAW`는 같은 raw metadata와 `PENDING` cleanup을 유지한다.
`NORMALIZED`는 mp4 key/type/양수 size/thumbnail이 필수다. source-switch 직후에는 raw metadata와
`PENDING` cleanup을 함께 유지하고, 저장소 삭제가 확인된 뒤에만 raw 필드를 비우고 `DONE`으로 바꾼다.
`source_version`은 active source 또는 lifecycle 전이마다 증가한다.

**legacy 보존:** V930 `READY`는 `READY + NORMALIZED + SUCCEEDED + DONE`,
V930 `FAILED`는 공개하지 않는 `UNAVAILABLE + NORMALIZED + FAILED + DONE`으로 이관한다.
인덱스는 공개 목록용 `idx_academy_videos_academy_lifecycle_created(academy_id, lifecycle_status, created_at DESC)`와 bounded cleanup reconciliation용 `idx_academy_videos_cleanup_reconcile(lifecycle_status, active_source, raw_cleanup_status, video_id)`를 둔다.

**durable raw 제한값** (`app.video.*`, 시작 시 정확한 product invariant로 검증):
raw `<=209715200` bytes, duration `<=120000ms`, 한 Academy의 non-DELETING 영상(직접 업로드 + 외부 링크) +
만료되지 않은 `INITIATED|COMPLETING` 예약 합계 최대 30개, workflow deadline 180000ms.
정규화 산출물 상한은 기존 100MiB를 유지한다. 클라이언트 사전검증은 UX용일 뿐이고
저장소 Head/stream counter/ffprobe와 DB `CURRENT_TIMESTAMP(6)`가 최종 판정한다.

#### academy_video_upload_sessions (V936)

서버가 정한 staging key/multipart upload ID를 가진 180초 업로드 예약이다. 상태는
`INITIATED / COMPLETING / ACCEPTED / REJECTED / ABORTED / EXPIRED`.
`session_id`, `academy_id`, 요청 파일명/선언 크기, part 크기/예상 개수, `deadline_at` 외에
완료 saga의 `finalization_token`, immutable `part_manifest_json`/`manifest_hash`,
`next_finalize_attempt_at`, recovery owner/lease, 시작/종료 시각, completed-object ETag/크기,
UNIQUE `accepted_video_id`, 안전한 오류 코드를 보존한다. COMPLETING만 token+manifest를 가지며,
terminal 상태가 token을 무효화한다. recovery lease는 COMPLETING에서 owner/expiry가 함께 있을 때만
유효하다. `(academy_id,state,deadline_at)`는 live quota reservation 계산에 사용한다.

#### academy_video_optimization_jobs (V936)

`video_id` UNIQUE로 영상당 job은 최대 하나다. 상태는
`PENDING / PROCESSING / RETRY_WAIT / SUCCEEDED / FAILED / CANCELLED`, `attempt_count`는 `0..2`.
PROCESSING은 attempt 1 또는 2와 lease owner/token/expiry/heartbeat를 모두 요구하며 다른 상태는
lease 필드를 모두 비운다. `next_attempt_at`, progress/start/finish 시각, 안전한 error code와
500자 diagnostic summary를 보존한다.

#### academy_video_asset_cleanups (V936)

storage 삭제를 best-effort 메모리 보상으로 끝내지 않는 durable outbox다.
`dedupe_key` UNIQUE, 선택적인 session/video/job FK, asset class/key/reason, 상태
`PENDING / PROCESSING / DONE`, attempts/next-attempt 및 lease/error 필드를 가진다.
source switch는 raw cleanup row와 `PENDING`을 같은 트랜잭션에 기록하고, 삭제 tombstone은 알려진
모든 asset cleanup을 같은 트랜잭션에 MySQL `INSERT IGNORE` 기반 atomic dedupe insert한다(read-then-insert 금지).
일반 object는 delete 뒤 Head에서 부재를 확인하고, multipart는 abort 성공 또는 확정 `NoSuchUpload`/404만 확인으로 인정한 뒤 DONE 처리한다. unknown/transient abort는 retry한다. raw field는 matching cleanup DONE과 같은 트랜잭션에서만 비운다.
모든 cleanup 완료 전 video/session/job 물리 삭제와 부모 Academy 삭제를 허용하지 않는다. DB reconciliation은
`app.video.cleanup-reconciliation-batch-size`로 제한된 indexed first-page query만 수행하고 저장소 orphan list도 같은 상한을 쓴다. cleanup poll/reconcile scheduler와 executor는 optimization heartbeat/recovery와 분리한다.

**노출/삭제 의미:** READY+RAW는 최적화가 PENDING/PROCESSING/RETRY_WAIT/FAILED여도 공개 가능하다.
DELETING/UNAVAILABLE은 강사·공개 목록과 새 source resolution에서 제외한다. 삭제는 복구 가능한
soft delete가 아니라 cleanup 완료 뒤 물리 삭제되는 내부 tombstone이다.

**운영 경계:** S3 lifecycle은 incomplete multipart 최후 방어만 담당하며 active raw/normalized/attempt
자산을 시간 기반으로 삭제하지 않는다. instance profile, CORS `ETag`, ALB, temp disk, ffmpeg 및
관찰성 계약은 [AWS_DEPLOYMENT.md](AWS_DEPLOYMENT.md)가 단일 출처다.

### 4.39 landing_video_slots ✅ 랜딩 고정 영상 슬롯 (V933)

랜딩 페이지(`/`)의 서로 다른 의미를 가진 영상 3개를 빌드 없이 교체·숨김·복원하기 위한 현재 상태 테이블이다.
슬롯은 `HERO_BACKGROUND`, `ACADEMY_SHORTS_DEMO`, `PARENT_REPORT_DEMO`로 고정하며 임의 생성·삭제·정렬은 하지 않는다.
V933이 세 row를 공개 상태이면서 managed asset이 없는 상태로 초기화한다.

| column | type | note |
|---|---|---|
| slot | VARCHAR(40) PK | 고정 enum 식별자 |
| original_filename | VARCHAR(255) NULL | 관리자 표시용 업로드 원본 파일명 |
| storage_key | VARCHAR(500) NULL | 변환된 mp4의 불투명 `FileStorage` key |
| thumbnail_key | VARCHAR(500) NULL | poster jpg의 불투명 `FileStorage` key |
| duration_sec | INT NULL | 변환 후 길이 |
| size_bytes | BIGINT NULL | 변환된 mp4의 실제 바이트 크기 |
| width / height | INT NULL | 변환 후 해상도 |
| is_visible | BOOLEAN NOT NULL DEFAULT TRUE | 공개 랜딩 노출 여부. asset 교체와 독립적으로 유지 |
| created_at / updated_at | DATETIME(6) NOT NULL | `BaseEntity` 감사 시각 |
| created_by / updated_by | VARCHAR(50) NULL | `BaseEntity` 감사 사용자 |

**상태 해석:**
- row가 없거나 `is_visible=true`이면서 `storage_key`가 없으면 기존 번들 mp4를 사용한다.
- `is_visible=false`이면 asset 유무와 무관하게 공개 랜딩에 media element를 렌더하지 않는다.
- `is_visible=true`이면서 managed asset이 있으면 공개 proxy stream을 사용한다.
- 업로드 교체는 기존 `is_visible` 값을 보존한다. 물리 삭제 UI는 제공하지 않고 교체 성공 뒤 이전 asset만 best-effort로 정리한다.

**저장소/전송 제한:** 랜딩 영상은 `FileStorage.readSingleLimited`로만 읽는다. 기본값은 업로드 100MB,
변환 산출물 30MB, 썸네일 2MB, 동시 전송 3개이며 Local/S3 구현 모두 metadata와 실제 stream을 확인하고
최대 `상한 + 1 byte`만 할당해 초과 여부를 판정한다. S3 SDK 조회 실패는 key/cause 없는 checked storage
exception으로 정규화한다. API와 로그에는 storage key나 로컬 절대경로를 노출하지 않는다.

### 4.40 beta_comments ✅ 랜딩 베타 참여자 의견 (V939)

랜딩(`/`)의 "베타 서비스에 한마디 남겨주세요" 폼으로 로그인 사용자가 남긴 의견과, 어드민 승인을 통과한
것만 같은 페이지 "베타 참여자들의 목소리" 캐러셀에 노출하기 위한 모더레이션 테이블이다.

| column | type | note |
|---|---|---|
| id | BIGINT PK AUTO_INCREMENT | |
| user_id | BIGINT NOT NULL | FK → `users(user_id)` ON DELETE CASCADE |
| nickname | VARCHAR(12) NOT NULL | 작성 시점 별명 스냅샷 |
| participant_type | VARCHAR(20) NOT NULL | `BetaParticipantType` — 원장/강사/공부방/교습소/기타 |
| comment | VARCHAR(80) NOT NULL | 의견 본문 |
| status | VARCHAR(20) NOT NULL DEFAULT 'PENDING' | `PENDING` / `APPROVED` / `HIDDEN`. **등록은 `APPROVED`로 시작한다** — 컬럼 DEFAULT는 쓰이지 않는다(JPA가 항상 명시). §등록 정책 참고 |
| highlight_label | VARCHAR(20) NULL | `NEW` / `REVIEWING` / `APPLYING` / `APPLIED`. NULL이면 뱃지 미노출 |
| created_at / updated_at | DATETIME(6) | `BaseEntity` 감사 시각 |
| created_by / updated_by | VARCHAR(50) NULL | `BaseEntity` 감사 사용자 |

인덱스: `idx_beta_comments_status_created(status, created_at)` — 랜딩의 "APPROVED 최신순 10건" 조회와
어드민 상태별 목록을 함께 태운다.

**표시모드 테이블이 없는 이유:** 초기 설계에는 `DUMMY`/`REAL`을 어드민이 수동 전환하는
`beta_landing_setting` 단일행 테이블이 있었으나 채택하지 않았다. 설정값과 실제 승인 데이터가 어긋난
상태(REAL인데 승인 0건 등)를 만들지 않기 위해 **전환을 승인 건수에서 파생**시킨다.

**캐러셀 렌더 분기** (`BetaCommentService.renderCarousel()`):

| 승인 건수 | 렌더 | 애니메이션 |
|---|---|---|
| 0건 | 자리표시 더미 5장 (`BetaCommentService.DUMMY_CARDS`) | 있음 |
| 1~4건 | 실데이터 N장 | **없음. 정적 가운데 정렬** |
| 5건 이상 | 실데이터 최신순 최대 10장 | 있음 |

- 승인이 1건이라도 생기면 더미는 사라지며 더미와 실데이터를 **섞지 않는다.**
- ⚠ `landing.css`의 `@keyframes feedback-scroll`이 `translateX(calc(-50% - 8px))`이라 트랙은 **정확히
  동일한 두 절반**이어야 한다. 애니메이션을 켤 때 원본 N장 + `aria-hidden` 복제본 N장을 만드는 책임은
  `BetaCommentCarousel.of()`에 있고 경계값(0/1/4/5/10)은 `BetaCommentServiceTest`가 고정한다.
- ⚠ 1~4건에서 애니메이션을 끄는 이유는 `.feedback-card`가 고정 310px이라 4장(1240px + gap)이어도 넓은
  화면에서 트랙이 `.feedback-window`보다 좁아져 빈 구간을 스크롤하기 때문이다. 이 구간은
  `.feedback-window.is-static`이 자동 스크롤과 좌우 페이드를 함께 끈다.

**등록 정책:** 로그인 필수(`/api/**` catch-all이 `.authenticated()`), **횟수 제한 없음**.
`user_id` unique 제약을 두지 않으므로 1인 다건이 허용된다. 등록은 `BetaComment.INITIAL_STATUS`(현재
`APPROVED`)로 시작해 **사전 승인 없이 바로 노출**되며, 어드민은 사후에 숨기는 역할이다. 즉 지금은
노출을 막는 사전 게이트가 없다. 스팸이나 부적절한 의견이 문제가 되면 그 상수를 `PENDING`으로
되돌리는 것만으로 승인 대기 흐름이 되살아난다 — 어드민의 대기 큐와 승인 액션은 그대로 유지돼 있다. 길이·enum 검증은 클라이언트 `maxlength`가 아니라 `BetaComment` 팩토리가
단일 지점에서 판정한다. 폼 안내의 "개인정보나 학생 이름은 적지 마세요"는 안내일 뿐 강제 수단이 없다.

**상태 전이:** `APPROVED ↔ HIDDEN`이 현재의 주 경로이고, 사전 모더레이션을 켜면 `PENDING → APPROVED`가
추가된다. **`PENDING`으로는 되돌릴 수
없다**(`BetaComment.updateStatus`가 거절) — 이미 검토한 의견이 미검토 큐로 섞여 들어가는 것을 막는다.
`nickname`은 `users.nickname`과 별개인 스냅샷이라 회원정보 변경에 연동하지 않는다 — 어드민이 승인 시점에
본 문구가 그대로 노출되어야 한다.

### 4.41 academy_daily_visits ✅ 학원 홈페이지 일별 방문 집계 (V941)

공개 Academy 홈페이지의 `오늘`, `누적`, 최근 7일 방문 횟수를 즉시 표시하기 위한 1st-party 집계다.
GA4는 유입 채널·행동 분석용으로 유지하고, 공개 화면은 외부 API 지연·쿼터·자격증명에 의존하지 않는다.

| column | type | note |
|---|---|---|
| daily_visit_id | BIGINT PK AUTO_INCREMENT | |
| academy_id | BIGINT NOT NULL | FK → `academies(academy_id)` ON DELETE CASCADE |
| visit_date | DATE NOT NULL | `Asia/Seoul` 기준 집계일 |
| visit_count | BIGINT NOT NULL DEFAULT 0 | 해당 날짜의 세션 기준 방문 횟수 |
| created_at / updated_at | DATETIME(6) | `BaseEntity` 감사 시각 |
| created_by / updated_by | VARCHAR(50) NULL | `BaseEntity` 감사 사용자 |

`UNIQUE(academy_id, visit_date)`로 학원·날짜당 한 row만 두고 MySQL upsert로 원자 증가시킨다. 원시 IP,
User-Agent, 브라우저 식별자는 저장하지 않는다. 같은 HTTP 세션의 같은 학원·같은 날짜 요청은 한 번만
증가하므로 새로고침은 중복 집계하지 않는다. 누적값은 일별 `visit_count` 합이며 사람의 영구 고유 수가 아니다.

### 4.42 buildit_chart ✅ BUILD IT CHART Google Discovery V2 (V947)

BUILD IT 홈페이지의 공개 `/chart`와 ADMIN 전용 `/admin/chart`를 위한 지역 영어교육자 발굴/승인/공개 차트 스키마다.
복구본의 Google Educator Discovery V2 흐름을 Spring/JPA로 이식했으며, 1차 실행 권역은 `apgujeong-sinsa`(압구정·신사)만 허용한다.
AI 결과는 곧바로 공개 차트에 들어가지 않고 **후보 → 관리자 승인 → Educator DB → 공개 Ranking** 순서를 따른다.

#### `chart_discovery_settings`

관리자가 `/admin/chart`에서 바꾸는 검색 설정 singleton(`id='default'`).

| column | type | note |
|---|---|---|
| id | VARCHAR(40) PK | 현재 `default` 1행 |
| search_zone | VARCHAR(60) | 기본 `apgujeong-sinsa`; 실행은 압구정·신사만 허용 |
| include_activities | TEXT | 수업/내신/시험분석/교육칼럼/YouTube/Shorts 등 포함 활동 |
| excluded_targets | TEXT | 대형학원/프랜차이즈/인강 중심 강사 등 제외 지시 |
| candidate_limit | INT | 1~10명으로 clamp |
| deep_search_enabled | BIT | 후보별 Deep Search 사용 여부 |
| extra_instruction | TEXT | 추가 검색 지시 |
| created_at / updated_at / created_by / updated_by | audit | `BaseEntity` |

#### `chart_candidates`

Google V2가 발견한 관리자 검토 후보. 후보는 `DISCOVERED`로 저장되고, 관리자 액션으로만 `APPROVED` 또는 `REJECTED`가 된다.

| column | type | note |
|---|---|---|
| candidate_id | BIGINT PK AUTO_INCREMENT | |
| zone_id | VARCHAR(60) | 검색권역 ID |
| person_key | VARCHAR(180) | 정규화 `이름|활동지역` |
| name / role / academy_name / activity_region | VARCHAR | 개인 교육자 후보 정보 |
| content_type / content_summary | VARCHAR/TEXT | 처음 발견된 교육활동 콘텐츠 |
| source_url | VARCHAR(1000) | 원문 링크. 프론트는 [원문 확인]으로만 사용 |
| source_url_hash | VARCHAR(64) | URL SHA-256. 긴 URL unique index 용도 |
| source_title | VARCHAR(500) NULL | Grounding title이 있으면 저장 |
| discovery_reason | TEXT | CONTENT → PERSON 후보 판단 근거 |
| deep_search_result | TEXT | 후보별 Deep Search 요약 JSON/문구 |
| exclusion_check | TEXT | VERIFIED/REVIEW_REQUIRED/제외 판단 이유 |
| verification_status | VARCHAR(30) | `VERIFIED` / `REVIEW_REQUIRED` |
| status | VARCHAR(30) | `DISCOVERED` / `APPROVED` / `REJECTED` |
| google_query | VARCHAR(500) | 실행 prompt 앞부분. 키/비밀값 없음 |
| discovered_at | DATETIME(6) | 발견 시각 |
| audit columns | | `BaseEntity` |

인덱스:
- `uk_chart_candidate_zone_person_source(zone_id, person_key, source_url_hash)` — 같은 사람/같은 원문 중복 저장 방지
- `idx_chart_candidates_zone_status(zone_id, status)`

#### `chart_candidate_activities`

후보별 원문 근거 목록. CONTENT 발견 근거와 Deep Search에서 수집한 복수 활동 근거를 저장한다.

| column | type | note |
|---|---|---|
| activity_id | BIGINT PK AUTO_INCREMENT | |
| candidate_id | BIGINT FK | `chart_candidates(candidate_id)` |
| content_type | VARCHAR(80) | 글/칼럼/수업/YouTube/Shorts 등 |
| content_summary | TEXT | 활동 요약 |
| source_url | VARCHAR(1000) | 원문 링크 |
| discovered_at | DATETIME(6) | 발견 시각 |

`UNIQUE(candidate_id, source_url(255))`로 같은 후보의 동일 링크 중복을 막는다.

#### `chart_educators`

관리자가 승인한 교육자 DB. 공개 `/chart`는 이 테이블만 읽는다.

| column | type | note |
|---|---|---|
| educator_id | BIGINT PK AUTO_INCREMENT | |
| person_key | VARCHAR(180) UNIQUE | 같은 사람 재승인 시 갱신 |
| name / role / academy_name / activity_region | VARCHAR | 공개 Chart 정보 |
| zone_id | VARCHAR(60) | 현재 공개 권역 |
| approved_from_candidate_id | BIGINT FK | 승인 원본 후보 |
| approved_at | DATETIME(6) | 최초 승인 시각 |
| audit columns | | `BaseEntity` |

Ranking 1차 구현은 `approved_at DESC` 기준으로 최대 100명을 공개한다. AI 자동 등록 경로는 없다.

### 4.43 buildit_chart 전국 Living Archive 조사 (V949 초안 → V951/V952 전국 전환, PR-A)

AI가 전국의 원장·강사를 공개 웹에서 조사해 교육철학·커리큘럼을 근거와 함께 축적하는 Living Archive다. 초기 전국 구축 단계에서는 관리자 사전 승인 없이 정상 조사 파이프라인 완료 시 서버가 자동 발행한다(별도 AI/WebMCP publish tool 없음).

- `chart_regions`: 대한민국 전국 시·군·구 조사 registry(V952 일괄 seed, region_id = `<시도>-<시군구>` roman). `UNRESEARCHED`, `IN_PROGRESS`, `RESEARCHED`, `DUE`, `ERROR`. 운영자 확정 조사 완료 = 서울특별시 25개 구 전체 + 부산 해운대구 + 분당구 = 27개 → `RESEARCHED`(선정 0명인 구도 완료). `RESEARCHED` → `next_research_at`(기본 `chart.re-research-days`=90일) 뒤 `DUE`. `get_next_regions`는 신규/재조사 대상만 반환하며 지역 추가는 migration seed로만 한다.
- `chart_candidates` 추가 nullable 필드(V951): `education_philosophy_summary`, `curriculum_summary`, `distinctive_teaching_summary`, `recent_activity_summary`, `strengths_json`, `improvement_suggestions_json`, `profile_image_url`, `profile_image_source_url`, `legacy_source`, `legacy_metadata_json`, `excluded_from_chart`/`excluded_reason`/`excluded_at`. 조사 1회로 저장한 이 값이 그대로 상세 프로필에 쓰인다(같은 교육자 재조사 없음). V949의 `education_philosophy`/`curriculum_features` 등 구 필드는 그대로 두되 신규 저장은 `*_summary` 컬럼을 사용한다.
- `chart_candidate_activities` 추가 nullable 필드: 활동일, evidence 종류, 교육적 정보성, 조사일. 전화·이메일·개인주소는 저장하지 않는다.
- `chart_score_snapshots`: 서버 결정론 Score breakdown 과 실제 근거(`evidence_json` = 활동·공개 채널·철학/커리큘럼 근거), 기준 버전, 계산일, 검토 상태(`AUTO_PUBLISHED`/`AUDIT_RECORDED`/…)를 저장한다. AI는 점수를 입력하지 않는다.
- `chart_review_batches`: 초기 자동발행 단계에서 관리자 사전 승인 gate가 아니라 "누가·어떤 근거로·어떤 Score로 선정했는지" audit record. status 값 `AUTO_PUBLISHED`/`AUDIT_RECORDED`/`RESEARCHED_ZERO`(0명 조사 완료)/`REVERTED`(사후 되돌림) 추가(VARCHAR, 스키마 변경 없음). 기존 `PENDING_ADMIN_REVIEW` 행은 그대로 읽힌다.
- **조사 파이프라인 = 정보 아카이브 우선(V954, PR-A)**: `eligibility_status` 는 이제 `EVALUATABLE`(점수·TOP100 대상) / `RESEARCH_PENDING`(저장·공개 검색 노출, 점수 제외, 향후 Evidence 보강 대상 — 폐기 아님) 두 값을 쓴다(VARCHAR, 스키마 변경 없음). 기존 `'ELIGIBLE'` 50건은 V954에서 `EVALUATABLE` 로 승계. `save_research_drafts` 는 **최소 게이트**(① 교육자 개인 식별 ② 현재 초·중·고 현장 영어교육 범위를 명백히 벗어나지 않음 = `exclusionFree` ③ 공개 근거 URL) 만 통과하면 저장하고, 실패 시에만 `REJECTED`/422(행 없음). **평가 게이트**(현재 오프라인 활동·최근 연도 근거·교육철학·커리큘럼·비광고 교육 근거) 실패는 `RESEARCH_PENDING` 으로 저장. `previewScore`/`writeScoreSnapshot`/`completeRegion` 선정은 `EVALUATABLE`(또는 Legacy grandfather)만 허용. **학원 규모·프랜차이즈 소속·광고량·유명세는 제외·감점 사유가 아니다**(`score()` 산식 불변). "현재 오프라인 활동 미확인"(단순 미확인 → 보류)과 "명백히 현장 교육자 아님"(`exclusionFree=false` → 거부)을 구분한다. 범위: 대한민국 초·중·고 영어교육만.
- **선정 범위 규칙**: `complete_region` 은 `selectedCandidateIds` 로 넘어온 후보만 이 지역 선정자로 인정한다(각 후보는 이 지역 `zone_id` 소속·`EVALUATABLE`·미제외·서술가능이어야 함). `save_research_drafts` 저장은 후보 풀 등록일 뿐 선정이 아니며 서버가 `zone_id` 로 재유도하지 않는다. `autoPublishNationwide` 는 "직전 PUBLISHED snapshot 교육자 ∪ 이번 명시 선정자"(제외자 제거) 기준으로 새 snapshot 을 만든다 — Score snapshot 이 있는 모든 후보를 재유입시키지 않는다.
- `chart_publications` / `chart_publication_entries`(V951 완화): `week_start` UNIQUE 제거(같은 날/주 여러 지역 발행 가능), `review_batch_id` NULL 허용, `scope`('NATIONWIDE') 추가. publication = 그 시점 전국 유효 교육자 전체 snapshot이며 현행 Score로 재정렬한다. entry_type `RANKED`(최대 100) / `DISCOVERED`(순위 밖) / `PROMISING`(순위 밖 + potential signals). `chart_rank` NULL 허용. 새 발행 시 직전 PUBLISHED는 `SUPERSEDED`로 보존(삭제 없음). current publication = 가장 최근 `PUBLISHED` 1건(`published_at DESC, publication_id DESC`).
- `chart_web_draft_requests`: 교육자 동의 시각과 Chart 프로필 snapshot payload를 기록하는 Chart → BuildIt Web 계약이다. 자동 홈페이지 생성이나 Score 가산은 하지 않는다.
- **Legacy V3 승계(V953, PR-B)**: 최초 BuildIt Chart 선정 43명(서울 auto 37 + 강남/부산 수동 6)을 `chart_candidates`에 `legacy_source IN ('V3_AUTO','V3_MANUAL')`로 import. 전화·이메일·상세주소 제외(스캔·치환), Legacy placeholder Score(2.0) 미저장 — 현행 Score는 서버가 재계산. 확보된 정보(`content_summary`·`discovery_reason`·근거 URL 1개)까지만 저장하고 없는 교육철학·커리큘럼은 비운다(생성 금지). `legacy_metadata_json`에 `v3Score`(`v3ScoreIsCurrent:false`) 등 이력 보존. 현행 강화 Hard Gate는 `legacy_source` 보유 시 grandfather.
- **최초 publication 부트스트랩**: `ChartInitialPublicationRunner`가 앱 시작 시 `PUBLISHED` publication 0건 + 공개 가능한 선정 교육자 존재 시 1회 `rebuildNationwidePublication` 호출(멱등). 이후에는 `complete_region`이 갱신. 관리자 수동 재생성은 `POST /api/admin/chart/tools/publications/rebuild`.
- **잘못 발행 batch 사후 복구**: `inspectReviewBatch(id)`(읽기 전용, WebMCP `inspect_chart_review_batch`)로 batch 의 candidate·zoneId·activityRegion·snapshot·entry 확인 후 `revertReviewBatch(id)`(WebMCP `revert_chart_review_batch`, `ROLE_ADMIN`) 실행. 해당 batch 의 `chart_publication_entries`·`chart_score_snapshots` 만 삭제하고 batch → `REVERTED`, 이어서 전국 publication 을 직전 정상 명단으로 재생성한다(별도 rebuild 불필요). entry 가 빠진 candidate 중 **다른 정상 batch snapshot(`review_batch_id IS NOT NULL`)이 남아 PUBLISHABLE 한 사람은 재게시**되고, 이 batch 로만 유입된 사람만 빠진다. `chart_candidates`·activity·Legacy·Score 산식·`chart_regions` 상태는 불변. 이미 `REVERTED` 면 무변경(idempotent).
- **기존 교육자 Educator Intelligence 보완(PR-D, `ChartCandidateEnrichmentService`)**: `POST /api/admin/chart/candidates/{candidateId}/enrichment` (스키마 변경 없음). 신규 발굴 저장(`saveDraft` = INSERT)과 분리된 **기존 `candidate_id` 전용 UPDATE**로, Legacy import 처럼 요약이 빈 교육자를 이후 재조사해 채워 넣는 경로. 수정 범위는 `education_philosophy_summary`·`curriculum_summary`·`distinctive_teaching_summary`·`recent_activity_summary`·`strengths_json`·`improvement_suggestions_json` 과 `chart_candidate_activities` Evidence 추가뿐. 병합: 요약은 빈 필드만 채우고 값이 있으면 `overwrite:true` 일 때만 교체(null/blank 로 삭제 불가), 리스트는 합집합 누적, Evidence 는 원 출처 URL 만 누적(네이버 AI/검색·grounding redirect·placeholder 거부, `(candidate_id, source_url)` 중복 무시, 기존 Evidence 삭제 안 함). **Score·Ranking·`eligibility_status`·publication·`excluded_from_chart`·`legacy_source`·identity 는 불변**(요청 DTO 에 해당 필드가 없음). 재평가가 아니므로 `saveDraft` 의 교육철학·커리큘럼 평가 게이트를 적용하지 않는다.

파이프라인 순서: 정보 수집 → 정보 구조화(저장) → 검색/발견 → **평가 가능 여부 판단** → 점수화 → TOP100. 저장 **최소 게이트**(개인 식별 · 현장 영어교육 범위 · 공개 근거 URL) 실패만 `REJECTED`/422. **평가 게이트**(현재 오프라인 활동 · 최근 연도 근거 · **교육철학** 2~3문장(광고 문구 불가) · **커리큘럼/고유 수업 구조** 2~3문장(과목 나열 불가) · 광고 아닌 실제 교육 정보 근거) 실패는 `RESEARCH_PENDING` 으로 저장하며 낮은 Score 를 주지 않는다 — 점수·TOP100 대상은 `EVALUATABLE` 뿐. 지역별 선정 인원 목표는 없다(0명도 정상). Legacy V3 Score(대부분 placeholder 2.0)는 현행 Score로 사용하지 않으며 `legacy_source` 보유자는 평가 게이트를 grandfather 로 통과한다. 공개 검색 API(`RESEARCH_PENDING` 포함)와 UI 는 PR-B/PR-C.

BuildIt Score `buildit-chart-v1`은 최대 100점이다: 교육자 고유성 35, 수업·교육 실천 20, 교육 콘텐츠 지속성 15, 전문성 15, 검증 근거 10, 지역 활동 5. 검색량·광고량·규모·유명세·BuildIt 가입 여부는 입력하지 않는다.

- **RESEARCH_PENDING 재평가 (`reevaluateEligibility`, 스키마 변경 없음)**: `POST /api/admin/chart/tools/candidates/{candidateId}/reevaluate` (기본 `dryRun=true`). 저장된 profile/evidence를 최초 판정과 동일한 `assess` 기준으로 다시 평가하며, PASS일 때만 `EVALUATABLE`로 전환하고 FAIL이면 유지한다. enrichment만으로는 승격되지 않는다. 승격 시에도 `eligibility_status`·`eligibility_reasons_json`·`updated_at` 세 컬럼만 변경한다.
- **Stale snapshot 감지 (`rescoreRequired`, 읽기 전용, 스키마 변경 없음)**: `GET /api/admin/chart/tools/scores/stale`. 최신 profile/evidence 변경(`updated_at`/`researched_at`)이 최신 Score snapshot(`calculated_at`)보다 새로울 때 review → snapshot → publication 후속 처리 대상을 식별한다. enrichment는 Score를 바꾸지 않으므로 이 목록이 후속 처리의 진입점이다.

Legacy V3는 현행 도메인 테이블이 아니다. read-only exporter가 VERIFIED 43명을 `PENDING_CURRENT_RESEARCH` 전송 형식으로 만들 뿐이며 `chart_candidates`, `chart_educators`, Score snapshot 또는 publication에 직접 넣지 않는다. 전화·이메일·상세주소는 전송 형식에 없고, Legacy Score는 `legacy_score_is_current_score=false`인 역사 메타데이터로만 보존한다.

### 4.44 wiki_exam_originals ✅ 공개 BuildIt Wiki 모의고사 자료 (V956, 회차 구조 V1093)

공개 `/wiki` 의 모의고사 자료(문제지/정답지/문제풀이 해설/구문독해) 저장소. `exam_analyses`(HTML 분석 리포트, sandbox iframe 렌더)와 목적이 달라 별도 테이블. 파일은 `FileStorage.saveRaw` 로 원본 그대로 저장하고 `/api/wiki/originals/{id}/download`(attachment) + `/api/wiki/originals/{id}/view`(HTML·이미지 인라인, CSP sandbox)로 제공한다. CRUD는 ADMIN, 공개 조회는 grade/회차(연도·월)/종류 필터.

| column | type | note |
|---|---|---|
| wiki_exam_original_id | BIGINT PK AUTO_INCREMENT | |
| title | VARCHAR(200) NOT NULL | |
| grade | INT NOT NULL | 1\|2\|3 (고1/고2/고3) |
| exam_year | INT NULL | 회차 연도 (V1093, 기존 행은 exam_label에서 백필) |
| exam_month | INT NULL | 회차 월 1~12 (V1093) |
| exam_label | VARCHAR(100) NOT NULL | 예: "2026 9월 모의고사". 연도·월 입력 시 서버가 합성 |
| doc_type | VARCHAR(20) NOT NULL | enum name(): `QUESTION`(문제지) / `ANSWER`(정답지) / `EXPLANATION`(문제풀이 해설) / `SYNTAX`(구문독해) |
| subject | VARCHAR(20) NOT NULL DEFAULT 'ENGLISH' | 과목(V1282): `ENGLISH` / `KOREAN` / `MATH` / `SOCIAL`(통합사회) / `SCIENCE`(통합과학). 그 전 자료는 영어 |
| original_file_name | VARCHAR(255) NOT NULL | 업로드 원본 파일명(다운로드 시 사용) |
| storage_key | VARCHAR(500) NOT NULL | FileStorage 불투명 키 |
| file_size | BIGINT NOT NULL | |
| is_visible | BIT(1) NOT NULL | 공개 여부 (false = 임시저장/비공개) |
| is_deleted | BIT(1) NOT NULL DEFAULT b'0' | soft delete(삭제 시 visible=false 동반) |
| (BaseEntity) | created_at/updated_at/created_by/updated_by | |

인덱스: `idx_wiki_exam_originals_public(is_deleted, is_visible, grade, created_at, wiki_exam_original_id)`, `idx_wiki_exam_originals_round(exam_year, exam_month, is_deleted, is_visible)` (V1093).

### 4.44-1 wiki_exam_rounds ✅ 모의고사 위키 회차(연도·월) 메타 (V1093)

월별 회차를 코드 수정 없이 운영하기 위한 메타 테이블. 관리자가 메인 회차(is_current)를 지정하면 그 회차가 `/wiki` 메인이 되고 나머지 공개 회차는 `/wiki/archive` 아카이브에서 열람한다. 자료는 `wiki_exam_originals.exam_year/exam_month`로 회차에 속한다. 시드: 2026년 9월(아카이브)·10월(메인, 배너 `/images/wiki/banner-2026-10.png`).

| column | type | note |
|---|---|---|
| wiki_exam_round_id | BIGINT PK AUTO_INCREMENT | |
| exam_year | INT NOT NULL | UNIQUE(exam_year, exam_month) |
| exam_month | INT NOT NULL | 1~12 |
| title | VARCHAR(200) NOT NULL | 예: "2026년 10월 모의고사 해설 자료" |
| subtitle | VARCHAR(300) NULL | |
| banner_path | VARCHAR(500) NULL | 정적 경로 또는 서빙 경로. 비면 텍스트 히어로 |
| is_current | BIT(1) NOT NULL DEFAULT b'0' | 메인 회차 (서비스가 단일성 유지) |
| is_published | BIT(1) NOT NULL DEFAULT b'1' | 공개 여부 |
| is_deleted | BIT(1) NOT NULL DEFAULT b'0' | soft delete |
| (BaseEntity) | created_at/updated_at/created_by/updated_by | |

### 4.45 wiki_analysis_materials ✅ 공개 BuildIt Wiki 분석 자료 문서 (V957)

공개 `/wiki` 의 분석 자료 **문서 파일**(PDF/HWP/HWPX/DOC/DOCX/XLS/XLSX/PPT/PPTX/ZIP). `exam_analyses`(/analyzes, HTML 콘텐츠)와 완전히 분리된 별도 시스템(`domain/wikianalysis/*`). `FileStorage.saveRaw` 원본 저장, `/api/wiki/analysis-materials/{id}/download` attachment 다운로드. CRUD는 ADMIN.

| column | type | note |
|---|---|---|
| wiki_analysis_material_id | BIGINT PK AUTO_INCREMENT | |
| title | VARCHAR(200) NOT NULL | |
| description | VARCHAR(1000) NULL | 선택 |
| school_name | VARCHAR(100) NULL | 자유 입력(전국이면 비움) |
| grade | INT NOT NULL | 1\|2\|3 |
| exam_year | INT NOT NULL | (엔티티 필드명 `year`; H2 예약어 회피로 컬럼은 `exam_year`) |
| semester | VARCHAR(20) NOT NULL | 자유 입력 |
| exam_type | VARCHAR(40) NOT NULL | |
| subject | VARCHAR(60) NULL | blank→서비스에서 "영어" |
| content_type | VARCHAR(100) NOT NULL | 확장자로 추론(`DocumentUploadValidator.contentType`) |
| original_file_name / storage_key / file_size | VARCHAR(255) / VARCHAR(500) / BIGINT | |
| is_visible / is_deleted | BIT(1) NOT NULL / BIT(1) NOT NULL DEFAULT b'0' | soft delete |
| (BaseEntity) | created_at/updated_at/created_by/updated_by | |

인덱스: `idx_wiki_analysis_materials_public(is_deleted, is_visible, grade, created_at, wiki_analysis_material_id)`.

### 4.46 community_post_attachments ✅ 공개 커뮤니티 게시글 문서 첨부 (V958)

open-community 게시글의 원본 문서·이미지 첨부. BuildIt Wiki 변형문제·자료 공유·요청(`VARIANT`/`MATERIAL`) 게시판에서만 사용(`EXAM_REVIEW`는 텍스트 전용). `lesson_community_attachments`와 형태는 같지만 별개 테이블이다. 본문 이미지(`community_images`, 인라인·재인코딩)와도 별개 — 원본 그대로 보관.

허용 형식: 문서(`pdf/hwp/hwpx/doc/docx/xls/xlsx/ppt/pptx/zip`) + 이미지(`jpg/jpeg/png/webp`). `DocumentUploadValidator.validateAttachment` — 확장자 화이트리스트 + 매직바이트 교차검증(이미지는 JPEG `FF D8 FF` / PNG 8B 시그니처 / WebP `RIFF…WEBP`) + 실행파일(MZ/ELF/`#!`) 위장 차단. 글+첨부는 `POST /api/open-community/posts`(multipart)로 **한 트랜잭션에서 원자적 생성** — 첨부 실패 시 글도 롤백(고아 글 방지).

| column | type | note |
|---|---|---|
| attachment_id | BIGINT PK AUTO_INCREMENT | |
| post_id | BIGINT NOT NULL FK community_posts(post_id) ON DELETE CASCADE | |
| uploader_user_id | BIGINT NOT NULL FK users(user_id) | |
| original_file_name / content_type / file_size / storage_key | VARCHAR(255) / VARCHAR(100) / BIGINT / VARCHAR(500) | |
| is_visible | BIT(1) NOT NULL DEFAULT b'1' | 글 숨김 시 목록·serve에서 제외(스토리지는 명시적 삭제 시에만 정리) |
| (audit) | created_at/updated_at/created_by/updated_by | |

인덱스: `idx_cpa_post(post_id, is_visible, attachment_id)`. 게시글당 최대 10개, 파일당 20MB, `DocumentUploadValidator` 통과 필수.

### 4.47 question_wikis + THREAD ✅ 공개 BuildIt Wiki 문항별 Question Wiki (V959)

한 모의고사 문항을 장기적으로 진화하는 Knowledge Unit 으로 취급한다. 모든 하위 데이터는 안정적 `question_wiki_id` 로 연결되어, 향후 AI 가 문항 전체 Context 를 한 번에(`GET /api/wiki/questions/{id}/context`) 읽는다. 기존 `/wiki` 커뮤니티(`community_posts` scope=wiki)·자료실(`wiki_exam_originals`/`wiki_analysis_materials`)은 건드리지 않는다.

- **`question_wikis`** — 문항. `UNIQUE(subject, grade, exam_year, exam_label, question_number)`. `passage_group_key` 로 공동지문(41-42 등) 묶음. seed: 2026년 9월 전국연합학력평가 고1·고2 영어, 문항 20~24 / 29~42(38행).
- **`question_wiki_material_links`** — 문항 ↔ `wiki_exam_originals`/`wiki_analysis_materials` 링크(참조만). ADMIN 관리.
- **`question_thread_posts`** — THREAD 글(+ `parent_post_id` 1단계 답글). 두 축을 저장: `category`(질문/해석·구문/어법/어휘/출제포인트/예상문제/변형문제/풀이·해설/해설개선/수업인사이트/기타) + `data_kind`(`DISCUSSION` 커뮤니티 지식 / `GENERATED_PRACTICE` 사용자 제작 문제 / `EXAM_EVIDENCE` 실제 기출 증거). `author_role` 은 작성 시점 스냅샷(공개 participant type = 교육자/학생/운영자). soft-hide(`is_visible`+`hidden_by`). **단순화된 UI 는 분류를 사용자에게 요구하지 않아 `category` 미지정 글은 `ETC` 로 저장되고, 두 필드 모두 향후 Browser AI 자동분류가 갱신한다(스키마·enum 은 그대로 유지).**
- **`question_thread_variant_details`** — `GENERATED_PRACTICE` 1:1. `question_text/question_type/answer/explanation/source_sentence/source_question/difficulty` 구조화 저장(향후 문제 DB/WORKBOOK 승격 대비).
- **`question_thread_exam_evidence`** — `EXAM_EVIDENCE` 1:1. `school_name/grade_label/exam_period/related_sentence/exam_question_type/exam_point/description` + 향후 `exam_id` 선택 연결. 예상과 절대 같은 데이터로 취급하지 않는다.
- **`question_thread_attachments`** — `lesson_community_attachments` 형태. 글당 10개, 파일당 10MB, `DocumentUploadValidator.validateAttachment`.
- **`question_ai_summaries`** — 버전형 AI 종합(v1→v2). `status DRAFT|APPROVED`. 이번 PR 에는 write 경로 없음(빈 테이블) — Context 응답에 최신 `APPROVED` 포함만. AI Suggestion → Human Approval → New Version.

권한: 읽기 공개(비로그인), write(글/답글/수정/삭제/첨부)는 인증(STUDENT/TUTOR/ADMIN 누구나). 작성자만 수정, 작성자·ADMIN 만 숨김. 전부 `@AuthenticationPrincipal` 기준 — request body user id 불신뢰.

### 4.48 site_page_visits / wiki_download_logs ✅ 관리자 통합 Analytics (V962, V964~V966)

`docs/API.md §19` 참고. `academy_daily_visits`(§4.41)와 달리 날짜당 집계 row가 아니라 **1건 = 1 이벤트** 로그다 — PV는 row 수, UV는 `visitor_key` distinct count로 계산한다. 기존 `wiki_daily_visits`(V960, Wiki 운영 현황 카드 전용)는 그대로 유지되며 이 테이블들과 무관하게 독립 동작한다.

**`site_page_visits`** — F2R 전체 실제 페이지 진입(PV). `SiteVisitFilter`가 정적 리소스/API를 제외하고 응답이 `200` + `text/html`인 GET에서만 기록.

| column | type | note |
|---|---|---|
| site_page_visit_id | BIGINT PK AUTO_INCREMENT | |
| visit_date | DATE NOT NULL | `Asia/Seoul` 기준, 기간 집계용 |
| visited_at | DATETIME(6) NOT NULL | 최근 방문 목록 정렬용 |
| is_wiki | BIT(1) NOT NULL DEFAULT 0 | `path`가 `/wiki`로 시작하면 true(F2R 전체 집계에도 포함되는 부분집합) |
| path | VARCHAR(255) NOT NULL | 쿼리스트링 제외 |
| user_id | BIGINT NULL | 비로그인 NULL. FK 제약 없음(스냅샷 로그) |
| role | VARCHAR(20) NOT NULL | STUDENT\|TUTOR\|ADMIN\|GUEST |
| display_name | VARCHAR(60) NOT NULL | 방문 시점 `users.name`(실명) 스냅샷, 비회원 "비회원" |
| visitor_key | VARCHAR(64) NOT NULL | UV 식별자: 로그인 `"U:{userId}"`, 비로그인 `"V:{90일 cookie UUID}"`; legacy `"S:{session id}"` 호환. IP/fingerprint 미저장 |
| service_area | VARCHAR(16) NOT NULL | HOME\|CHART\|WEB\|ACADEMY\|WIKI\|NEWSTART\|OTHER. 기존 row는 path로 backfill (NewStart 분리 재분류 = V1020) |
| traffic_kind | VARCHAR(10) NOT NULL | HUMAN\|BOT. 일반 UV/PV는 HUMAN만, BOT 요청 수는 별도 집계 |

**`wiki_download_logs`** — Wiki 자료(ORIGINAL/ANALYSIS/LEARNING) 다운로드 이벤트. 다운로드 endpoint가 파일을 정상적으로 읽어온 시점에만 기록(버튼 클릭 카운트 아님).

| column | type | note |
|---|---|---|
| wiki_download_log_id | BIGINT PK AUTO_INCREMENT | |
| download_date | DATE NOT NULL | 기간 집계용 |
| downloaded_at | DATETIME(6) NOT NULL | 최근 다운로드 목록 정렬용 |
| material_category | VARCHAR(20) NOT NULL | ORIGINAL\|ANALYSIS\|LEARNING |
| material_id | BIGINT NOT NULL | 각 카테고리 테이블의 PK(FK 제약 없음) |
| material_title | VARCHAR(255) NOT NULL | 다운로드 시점 제목 스냅샷 |
| user_id | BIGINT NULL | 비회원 다운로드 허용 자료(ORIGINAL/ANALYSIS)는 NULL 가능 |
| role | VARCHAR(20) NOT NULL | STUDENT\|TUTOR\|ADMIN\|GUEST |
| display_name | VARCHAR(60) NOT NULL | 다운로드 시점 `users.name`(실명) 스냅샷 |

인덱스: `site_page_visits`는 기존 인덱스에 `(service_area, traffic_kind, visit_date)`, `(traffic_kind, visit_date)`가 추가된다. `wiki_download_logs`는 `(download_date)`, `(material_category, material_id)`, `(user_id)` — 관리자 화면 집계 쿼리가 기존 페이지 응답을 늦추지 않도록.

### 4.48-1 site_events ✅ 홈페이지 섹션 노출·클릭·서비스 이동·시작 이벤트 (V1087, 신규 테이블)

`site_page_visits`(PV)와 **별개 지표**이며 서로 합산하지 않는다. 브라우저 행동을 `site_events.js`가 허용된 항목만 `POST /api/analytics/events`로 보낸다.

| 컬럼 | 설명 |
|---|---|
| event_id | PK |
| event_date / occurred_at | Asia/Seoul 날짜·시각 |
| event_type | `SECTION_VIEW`·`CLICK`·`SERVICE_MOVE`·`FLOW_START` (서버 카탈로그 `AnalyticsEventCatalog`에 있는 것만) |
| target | 섹션 id·버튼 key·서비스 key (카탈로그) |
| section | 버튼이 속한 섹션(카탈로그가 정한 값, 클라이언트 값 아님) |
| page_key | `home` / `academy_public` (URL을 받지 않음) |
| view_id | 페이지를 열 때마다 만드는 무작위 UUID — **같은 방문 내 중복 방지** 전용(신원 아님) |
| seq | 클릭·서비스 이동 방문당 0~4, 노출·시작은 0 고정 |
| visitor_key | `site_page_visits`와 같은 규칙(`AnalyticsVisitorIdentity`): 로그인 `U:{id}`, 비로그인 `V:{쿠키 UUID}`, Bot `B:BOT`. 쿠키 없으면 저장 안 함 |
| traffic_kind | HUMAN / BOT (Bot 제외 집계) |
| is_internal | ADMIN 계정 트래픽 1 (집계 제외) |

- 유니크 `(view_id, event_type, target, seq)` + `INSERT IGNORE` → 중복 저장 불가. 인덱스 `(event_date, event_type, target)`, `(event_date, visitor_key)`.
- **개인정보 없음**: 이름·연락처·입력값·문의 내용·URL·IP를 저장하지 않는다(컬럼 자체가 없고 테스트로 고정).
- **보관**: `app.analytics.events.retention-days`(기본 395일) 초과분을 매일 04:20(KST) `SiteEventRetentionJob`이 5,000건 배치로 삭제.
- 상담신청 **완료**는 이벤트가 아니라 `academy_inquiries` 건수로 센다(`AdminAnalyticsEventsService`).
- 클릭률 = (같은 방문에서 해당 섹션을 본 뒤 클릭한 방문 수) ÷ (섹션이 노출된 방문 수). 섹션 밖 버튼은 계산하지 않음.

### 4.49 easy_* ✅ Easy 회계·학생원장 v1 (V973)

ADMIN 전용(`/easy` 화면 + `/api/admin/easy/**`). Wiki `users`와 연결하지 않는 독립 원장이다. 금액은 전부 BIGINT(원) — 부동소수점 금지. 수납 상태(미납/일부납/완납)는 저장하지 않고 청구/납부 기준 앱에서 자동 계산한다.

| table | key columns |
|---|---|
| `easy_businesses` | `business_id` PK, `code` UNIQUE(ACADEMY/PUBLISHING 시드 — 추가 확장 가능), `name`, `active`, `sort_order` |
| `easy_students` | `student_id` PK, `name`, `school`, `grade`(초1=1 … 중1=7 … 고3=12, 0=모름. 예전 값에는 학교 안 학년 1~3도 있어 화면은 `StudentGrade`가 학교 이름과 함께 중2·고1로 바꾼다), `phone?`, `parent_phone?`(옛 평문 — 키가 있으면 앱 시작 때 암호화로 옮기고 비움, 다음 마이그레이션에서 삭제), `parent_phone_enc VARBINARY(256)?`(AES-GCM, AAD `parent-phone/{student_id}`), `parent_phone_last4 CHAR(4)?`, `parent_phone_hash CHAR(64)?`(HMAC, 같은 번호 찾기), `parent_phone_source?`(TUTOR/PARENT/LEGACY), `parent_phone_consent?`(동의 목적 `BILLING,ATTENDANCE`), `parent_phone_consent_at?`, `parent_phone_updated_at?` (V1255 — 퇴원 시 모두 NULL), `status`(ENROLLED/WITHDRAWN/GRADUATED/MEMBER — MEMBER는 회원용 학생 앱, 장부·명단에 나오지 않음, V1283), `enrolled_on?`, `memo?`, `monthly_fee BIGINT NULL`(학생별 기본 수강료, 0 이상 원 단위, NULL은 미설정) |
| `easy_transactions` | `txn_id` PK, `business_id` FK NOT NULL(반드시 사업체 연결), `occurred_on`, `direction`(INCOME/EXPENSE), `amount` BIGINT CHECK≥0, `category`, `counterparty`, `description`, `pay_method`, `memo?`, `receipt_ref?`(증빙 참조 텍스트만) |
| `easy_tuition_payments` | `payment_id` PK, `student_id` FK CASCADE, `business_id` FK, `target_month` CHAR(7) YYYY-MM, `billed_amount`/`paid_amount` BIGINT CHECK≥0, `paid_on?`, `pay_method`, UNIQUE(`student_id`,`business_id`,`target_month`) |
| `easy_tuition_bill_links` (V1141) | `link_id` PK, `payment_id` FK CASCADE, `token_hash` UNIQUE(토큰 원문의 SHA-256, 원문 미저장), `depositor_code`(입금자명 확인 숫자 4자리), `bank_name`/`bank_account_no`/`bank_account_holder`(학원 수납 계좌 안내용), `status`(ACTIVE/REVOKED — 만료는 `expires_at`으로 계산), `expires_at`, `revoked_at?`. 수정 없음·삭제 대신 회수 |
| `easy_tuition_deposit_matches` (V1141) | `match_id` PK, `txn_id` UNIQUE(`easy_transactions` 입금 1건당 1행 = 중복 기록 방지, 장부 거래는 읽기만), `payment_id?` FK CASCADE, `amount`, `occurred_on`, `status`(REVIEW/AUTO_CONFIRMED/CONFIRMED/DISMISSED), `reason`(CODE_AMOUNT/NAME_AMOUNT/AMOUNT_MISMATCH/AMOUNT_ONLY/MULTIPLE_BILLS/MULTIPLE_DEPOSITS), `decided_at?` |
| `easy_tuition_pg_orders` (V1141, 시험) | `order_pk` PK, `order_id` UNIQUE(서버 생성), `link_id` FK CASCADE, `payment_id` FK CASCADE, `amount` CHECK>0(주문 시점 서버 청구 잔액), `gateway`(FAKE), `status`(READY/PAID/FAILED), `payment_key?` UNIQUE, `paid_at?`. 카드 정보 컬럼 없음 |
| `easy_tuition_talk_bills` (V1235, 카톡 결제 청구 1단계) | `talk_bill_id` PK, `payment_id` FK → `easy_tuition_payments` CASCADE, `provider`(FAKE), `order_id` UNIQUE(서버 생성), `amount` CHECK>0(보낼 때 서버 청구 잔액), `phone_last4` CHAR(4)(**전체 번호 저장 안 함** — 번호는 `easy_students.parent_phone`에서 보낼 때만 읽음), `status`(SENT/FAILED/PAID), `external_id?`, `failure_code?`, `sent_at?`, `paid_at?`. 고치기·지우기 API 없음(상태만 SENT→PAID), 수납이 지워지면 같이 지워짐. 엔티티 `EasyTuitionTalkBill`. 설계: [easy/payment/TUITION_PAYMENT_DESIGN.md](easy/payment/TUITION_PAYMENT_DESIGN.md) §7 |
| `kicc_appcard_payments` (V1244, V1289) | 비공개 결제 모듈이 쓰는 카드 결제 기록. `kicc_payment_id` PK, `business_id?`(포인트 충전이면 NULL), `point_charge_id?`, `payment_id?`·`link_id?` FK SET NULL, `shop_transaction_id` UNIQUE, `amount` CHECK>0, `status`. 카드 원번호·비밀번호 컬럼 없음. 상세 설명은 비공개 모듈 문서 |

V1165는 `easy_tuition_bill_links`에 `share_token_enc VARBINARY(256) NULL`과 `share_until DATETIME(6) NULL`을 추가한다. 월 청구로 새로 만든 링크만 기존 초대 암호키로 AES-GCM 암호화하고 청구 묶음 ID·링크 ID에 묶는다. 24시간이 지나면 공유 조회를 차단하고 매분 만료 암호문과 기한을 지운다. 회수 시에도 즉시 지운다. 기존 학부모 링크는 토큰 해시로 검증한다. `coord_jobs`에는 발급한 링크 ID와 화면 기한을 보관한다.

수강료 청구 링크·입금 대조(V1141, 스위치 `app.payment.enabled` 기본 OFF)는 [easy/payment/TUITION_PAYMENT_DESIGN.md](easy/payment/TUITION_PAYMENT_DESIGN.md) 참조. 확실한 입금·시험 결제 확인분은 `easy_tuition_payments.paid_amount`에 더한다(`applyDeposit`), 취소는 뺀다(`revertDeposit`).

미수금 = `SUM(billed - paid)` (잔액>0만). 대시보드 `businessId` null이면 전체 합산. 복식부기 확장 시 분개 테이블을 추가하되 v1 단식 구조는 유지한다.

### 4.50 easy_* import 기반 (V974) ✅ 계정·공급/부가세·증빙·매핑·staging

V973과 backward compatible — 신규 테이블 + `easy_transactions` NULL 컬럼만 추가한다.
세율 자동계산 없음 (세법 확정 전). 구조 발상 참고: korean-jangbu-for (Apache-2.0),
AICassa (공급/부가세 분리·증빙유형), SBS (적격증빙) — 코드 복사 없음.

| table | key columns |
|---|---|
| `easy_accounts` | `account_id` PK, `code` UNIQUE, `name`, `direction`(INCOME/EXPENSE/ASSET), `sort_order`, `active` — Work 실데이터 전 잠정 seed 15건(V978: 접대비 보험료 여비교통비 추가)종 |
| `easy_account_mappings` | `mapping_id` PK, `account_id` FK, `external_code`/`external_name`(이지샵), `standard_code`/`standard_name`(NTS, 확정 전), UNIQUE(`account_id`,`external_code`) |
| `easy_classification_rules` | `rule_id` PK, `pattern_type`(COUNTERPARTY_EXACT/REGEX, DESCRIPTION_REGEX), `pattern`, `account_id` FK, `priority`, `amount_min/max?`, `direction?`, `active` |
| `easy_import_batches` | `batch_id` PK, `business_id` FK, `source_name`, `source_kind`, `status`(STAGED/CONFIRMED/DISCARDED), `total_rows`, `confirmed_rows` |
| `easy_import_rows` | `row_id` PK, `batch_id` FK CASCADE, `row_no`, 원본 필드(날짜/방향/금액/거래처/적요/수단/공급/부가세/증빙/`raw_data`), `status`(PENDING/READY/ERROR/IMPORTED), `error?`, `matched_account_id`+`confidence?`, `created_txn_id?`, UNIQUE(`batch_id`,`row_no`) |
| `easy_transactions` 추가 | `account_id` FK NULL(SET NULL), `supply_amount`? / `vat_amount`? (CHECK≥0), `evidence_type`? — 합계(`amount`) 집계 불변 |

### 4.51 easy_* AI 자동장부 기반 (V975) ✅ 경영 대시보드·검토큐·원천징수·마감

V973/V974와 backward compatible — 신규 테이블 + `easy_transactions` NULL 컬럼만 추가한다.
세법 자동판정 없음 ("확인 필요"만), 중복 자동합치기 없음 (의심 탐지만), 종소세 계산 없음.
설계 발상 참고: korean-jangbu-for (Apache-2.0, source/source_ref·rule 우선·사용자 확인) — 코드 복사 없음.

| table | key columns |
|---|---|
| `easy_transactions` 추가 | `source_kind`?/`source_ref`? (출처 추적), `fingerprint`? VARCHAR(64) SHA-256 (의심 탐지용), `evidence_review`?(UNKNOWN/NEEDS_REVIEW/VERIFIED/MISSING/NOT_REQUIRED), `withholding_review`?(NONE/NEEDS_REVIEW/CHECKED) |
| `easy_review_items` | `review_id` PK, `business_id` FK, `kind`(UNCLASSIFIED/EVIDENCE/BUSINESS/WITHHOLDING/DUPLICATE_SUSPECT/IMPORT_UNCONFIRMED), `status`(OPEN/RESOLVED/IGNORED), `txn_id`?/`import_row_id`?/`batch_id`? (CASCADE, 셋 중 하나 필수), `title`, `detail?`, `amount?`, `occurred_on?`, `resolution?`/`resolved_by?`/`resolved_at?` |
| `easy_withholding_records` | `record_id` PK, `business_id` FK, `payee`, `gross_amount` BIGINT CHECK≥0, `net_amount`?/`withholding_amount`?, `paid_on?`, `txn_id`? FK SET NULL(같은 사업체만), `filing_checked`, `statement_checked`, `memo?` |
| `easy_annual_closings` | `closing_id` PK, `business_id` FK, `fiscal_year` INT, `status`(OPEN/REVIEW/CLOSED), `checklist_snapshot`? TEXT(JSON), `note?`, `closed_at?`, UNIQUE(`business_id`,`fiscal_year`) |

상세 흐름·단계 구분은 [docs/easy/AI_ACCOUNTING_ARCHITECTURE.md](easy/AI_ACCOUNTING_ARCHITECTURE.md).

### 4.52 easy_* EasyShop 파이프라인 (V976) ✅ 복식분개·신고대조·수정로그

V973~V975 불변 — 신규 테이블 + `easy_import_rows` NULL 확장(`external_account`, status `DUPLICATE` 추가)만.
분개는 확정 장부의 이중 표현 (거래당 활성 1건, void+재분개). 신고대조 역산 금지.

| table | key columns |
|---|---|
| `easy_accounts` seed | `SETTLEMENT` 자금정산 (ASSET) — 내부 정산 장치, 세무 계정 아님 |
| `easy_journal_entries` | `entry_id` PK, `business_id` FK, `occurred_on`, `txn_id`? FK SET NULL, `status`(POSTED/VOIDED), `memo?`, `reversed_entry_id`? self FK SET NULL |
| `easy_journal_lines` | `line_id` PK, `entry_id` FK CASCADE, `account_id` FK, `debit`/`credit` BIGINT CHECK≥0 + 단면 CHECK, sort |
| `easy_filing_references` | `ref_id` PK, `business_id` FK, `fiscal_year` INT, `revenue`?/`expense`?/`income_amount`?, `source`, `note?`, UNIQUE(`business_id`,`fiscal_year`) |
| `easy_correction_logs` | `log_id` PK, `business_id` FK, `txn_id`? FK SET NULL, `action`, `before_json`/`after_json` TEXT, `requested_by`?/`confirmed_by`? (append-only) |

### 4.52b easy_* Phase A1 실계정 복식 foundation (V1002)

V973~V1000 불변 — 신규 테이블 + `easy_accounts` ENUM(EQUITY)·seed 13건 + `easy_transactions.tax_class` NULL 컬럼만.
신규 정상분개는 실계정 쌍으로만 전기한다 (SETTLEMENT 신규 사용 금지 — 기존 분개는 불변 보존).
미분류 은행거래도 관리자 확정 시 REVIEW 표시로 장부에 적재한다 (HOLD 금지 — EASY 운영 원칙).
단, 수집→자동확정(auto-confirm)은 여전히 금지이며 적재는 관리자 confirm 경계 뒤에서만 일어난다.
세무구분은 회계분류와 분리 저장하며 세법 확정 전 단정 금지.

| table | key columns |
|---|---|
| `easy_accounts` seed (V1001) | ASSET: `CASH`/`BANK_SHINHAN`/`BANK_KB`/`ACCT_RECV`/`CARD_SETTLE_RECV`, LIABILITY: `CARD_PAY_SHINHAN`/`CARD_PAY_KB`/`ACCT_PAYABLE`/`UNEARNED_REVENUE`/`LOAN_PAYABLE`, EQUITY: `OWNER_CAPITAL`/`RETAINED_EARNINGS`, EXPENSE: `EXPENSE_INTEREST` |
| `easy_accounts` seed (V1270) | INCOME: `INCOME_BOOK_PRODUCTION` 교재제작 — 출판사 수입 항목(교재비와 나란히) |
| `easy_bank_account_maps` | `map_id` PK, `business_id` FK, `bank_provider`, `safe_account_identifier`(원번호 아님), `masked_account`?, `accounting_account_id` FK, `active_from`/`active_to`?, `status`, UNIQUE(`business_id`,`safe_account_identifier`) — 과거계좌 삭제 금지 |
| `easy_card_payment_maps` | `map_id` PK, `business_id` FK, `instrument_id` FK, `card_payable_account_id` FK, `payment_bank_map_id` FK, `active_from`/`active_to`?, `status`, UNIQUE(`business_id`,`instrument_id`) — issuer→은행 추론 금지 |
| `easy_transactions` 추가 | `tax_class`? (INCOME_INCLUDED/EXPENSE_DEDUCTIBLE_CANDIDATE/NON_DEDUCTIBLE/NOT_INCOME/NOT_EXPENSE/REVIEW_REQUIRED, NULL=REVIEW_REQUIRED) |

### 4.52c easy_* Phase A2 원장·시산표·마감·개시 (V1003)

V973~V1002 불변 — 신규 테이블 `easy_cutovers`만. 마감은 기존 `easy_annual_closings`(OPEN/REVIEW/CLOSED) 재사용.
신규 전기는 postLegs/repost 중앙 경로에서 CLOSED 귀속연도를 차단한다 (ACCOUNTING_PERIOD_CLOSED).
GL/TB/감사는 journal_entries + journal_lines에서 계산하며 수치를 별도 저장하지 않는다.
개시잔액은 복식분개로만 표현하고 DRAFT → APPROVED cut-over로 확정한다 (AI 추정 금지).

| table | key columns |
|---|---|
| `easy_cutovers` | `cutover_id` PK, `business_id` FK UNIQUE, `cutover_date`, `opening_entry_id`? FK, `status`(DRAFT/APPROVED) |

### 4.52d easy audit column hotfix (V1006)

V1002/V1003의 신규 테이블 3건(`easy_bank_account_maps`/`easy_card_payment_maps`/`easy_cutovers`)이 `BaseEntity`가 요구하는 `created_by`/`updated_by` 없이 생성되어 fresh MySQL 부트 시 Hibernate schema validation이 실패한다. V1006이 nullable 컬럼만 추가(데이터 UPDATE 없음, 기존 회계 이력 불변)하고, 이미 적용된 V1002/V1003 파일은 수정하지 않는다.

# 내신 Wiki V1 최소 데이터 확장

- `exam_material_sets`: 학교 프린트와 학생 오답의 원본 BLOB + canonical JSON 세트. `core_type`과
  `school/grade/year/semester/exam`, 선택적 `student_id`로 기존 시험·학생 관계를 보존한다.
- `educator_insights`: 기존 row를 유지하며 nullable `year`, `semester`, `exam`과
  `source(director/school_teacher)`를 추가한다. 기존 인사이트는 `source=director`, Context 미지정으로 호환한다.
### 4.53 newstart_chat_messages ✅ NewStart 회원 채팅 (V981)

공용방 1개 텍스트 채팅(회원 ↔ 회원) 메시지. NewStart AI와 별개이며 회원 대화는 AI 학습·RAG에 사용하지 않는다. 작성자는 서버 principal(JWT)에서만 결정 — 요청값으로 userId를 받지 않는다. 삭제는 soft delete(`deleted=true` + 본문 비움)로 pagination id 안정성을 유지한다. 표시 이름은 저장하지 않고 조회 시 `users.display_name` 규칙(nickname 우선 → loginId, ADMIN=관리자)으로 resolve한다.

- `message_id` PK, `user_id` FK → `users.user_id`(ON DELETE CASCADE), `message` VARCHAR(500) NOT NULL, `deleted` BOOLEAN DEFAULT FALSE, BaseEntity auditing(created_at/updated_at/created_by/updated_by). INDEX `idx_newstart_chat_recent(message_id)` — 최근순/구간 조회.

### 4.54 user_social_accounts ✅ 소셜 로그인 신원 연결 (V982)

Feel2Real 회원(`users`)과 외부 PROVIDER 신원을 1:N으로 연결하는 공용 테이블/모델이다. 별도 회원
시스템이 아니라 기존 `users`/JWT 로그인을 그대로 재사용하고, 이 테이블은 "어떤 provider 신원이
어느 회원을 가리키는지"만 저장한다.

- `social_account_id` PK, `user_id` BIGINT NOT NULL FK → `users.user_id`(ON DELETE CASCADE), `provider` VARCHAR(20)(대문자 enum 문자열 — 현재 `SocialProvider`에는 `NAVER` 하나뿐), `provider_user_id` VARCHAR(64)(provider별 안정 식별자), BaseEntity auditing.
- UNIQUE `uq_social_provider_identity`(provider, provider_user_id) — provider 신원 1개가 두 회원에 동시 연결되는 것을 차단.
- UNIQUE `uq_social_user_provider`(user_id, provider) — 한 회원에 같은 provider 연결 1개.
- 이메일로 자동 병합하지 않는다. 연결 키는 (provider, provider_user_id)뿐이며 `users.email`은 조회·비교 대상이 아니다.
- **2026-09-21 cleanup**: 네이버 로그인 구현(V1 `/oauth/naver/*`, V2 `/auth/naver/v2/*`, 그리고
  미병합 공식 Spring Security OAuth2 Client 시도)을 전부 제거해 현재 이 테이블을 채우는 코드가
  없다 — 스키마와 `SocialAccount`/`SocialAccountRepository`/`SocialProvider` 엔티티는 다음 로그인
  구현(네이버 재구현 포함, 다른 provider 확장도 가능)을 위해 그대로 보존한다. 과거 시도 중 생성된
  행이 남아있을 수 있으며 이번 cleanup에서 삭제하지 않았다.

### 4.55 easy_collection_* ✅ 자동수집 foundation (V983)

EASY 회계 파이프라인 앞단의 공통 수집 기반 — 회계 transaction이 아니라 **수집 provenance**다. 원문은 `easy_transactions`가 아니라 `easy_collection_raw_records`에 불변 보존되고, 장부 진입은 반드시 기존 `EasyImportService.stage()` 경계를 통해서만 이루어진다(confirm과 무관). credential(ID/PW·공동인증서·OTP·token)은 어떤 컬럼에도 저장하지 않으며 `connection_ref`는 참조자(connectedId/동의ID류) 전용이다(대법 2020도9972).

- `easy_collection_sources`: 수집원 카탈로그. `source_id` PK, `code` UNIQUE(`EXCEL_FILE`/`CARDSALES`/`HOMETAX`/`BANK`/`BUSINESS_CARD`/`PG`), `name`, `adapter_type`, `active`. PHASE 1 시드에서 active는 `EXCEL_FILE`뿐.
- `easy_collection_connections`: 사업장↔수집원 연결. `business_id`+`source_id`+`label` UNIQUE, `status`(ACTIVE/DISABLED), `connection_ref`(참조자만), `last_success_at`.
- `easy_collection_runs`: 실행 이력. `trigger_type`(MANUAL), `status`(RUNNING/SUCCESS/PARTIAL/FAILED), `source_filename`, `adapter_code`/`adapter_version`, `fetched_count`/`accepted_count`/`duplicate_count`/`error_count`, `import_batch_id`(만들어진 staging 배치), `error_summary`, `started_at`/`completed_at`.
- `easy_collection_raw_records`: 원문 불변 보존. **`dedupe_key` VARCHAR(160) UNIQUE**(1차 방어 — 재수집 멱등), `external_record_id`, `tuple_hash`(SHA-256), `raw_payload`(TEXT, 원문 JSON), `raw_hash`, `source_occurred_on`, `status`(STORED/IMPORT_LINKED/LEDGER_DUPLICATE_EXCLUDED/ERROR), `import_batch_id`/`import_row_id`(raw↔staging row 역링크), INDEX `(business_id, source_code, tuple_hash)`.
- dedupe 키: `EXT` = `{source}:{businessId}:EXT:{normalize(외부ID)}`, `T` = `{source}:{businessId}:T:{tupleHash 앞16}:{파일 내 등장 순번}` — 정규화는 NFKC+trim+공백축소+소문자.

### 4.56 NewStart 부실차주 Wiki 지식 베이스 ✅ newstartknowledge (V985)

NewStart AI 답변의 근거가 되는 공식/감사/전자책/카페/사례/규칙 지식을 운영자가 관리하는 **ADMIN 전용**
베이스. 테이블 4개(`newstart_knowledge_items`, `newstart_empirical_cases`,
`newstart_knowledge_relations`, `newstart_knowledge_status_log`)를 `V985__add_newstart_knowledge_wiki.sql`
이 생성하고, 코드는 `domain/newstartknowledge/`에 있다.

- **retrieval은 `ACTIVE`만 읽는다**(`NewstartKnowledgeRetrievalService`의 모든 Criteria predicate가
  `status='ACTIVE'` 고정). `REVIEW`는 ADMIN 검증 전용 상태이며 자동 승격 경로가 없다.
- `newstart_knowledge_items` — `knowledge_id` PK, `source_type` enum(STRING):
  `OFFICIAL_CURRENT|OFFICIAL_HISTORICAL|AUDIT|EBOOK|CAFE_ARTICLE|CAFE_COMMENT|CASE|OPERATOR_KNOWLEDGE|DERIVED_RULE`,
  `category`/`title` NOT NULL, `summary`/`content`(LONGTEXT), `authority`, `tags`, `source_url`,
  `source_date`, `effective_from`/`effective_to`, `version` DEFAULT 1, `status` enum
  `DRAFT|REVIEW|ACTIVE|ARCHIVED` DEFAULT `'DRAFT'`, `confidence` `HIGH|MEDIUM|LOW`(UNKNOWN도 사용),
  `related_case_ids`/`related_rule_ids`(쉼표 구분 — REVIEW ingest에서는 evidence id를 `related_rule_ids`에 저장),
  BaseEntity auditing. INDEX 5개(status+source_type, category, effective, source_date, created_at).
  ⚠ SQL 주석의 `OFFICIAL|AUDIT|...|RULE` 목록은 Entity enum과 다르다 — Entity가 기준.
- `newstart_empirical_cases` — 감면율 카페 게시글 1건 = 1행. `article_id` **UNIQUE**(재collect 멱등 키),
  `board_name` NOT NULL DEFAULT '감면율', 채무/자산/가구/소득/감면율/확정금액 컬럼, JSON 컬럼
  (`debt_breakdown`, `manager_prediction`, `prediction_vs_actual`, `special_circumstances`, `key_insights`).
- `newstart_knowledge_relations` — 지식 간 연결. `relation_type`
  `CASE|RULE|PREREQUISITE|SIMILAR|CONTRADICTS`, UNIQUE(from,to,type)로 중복 관계 방지.
  `CONTRADICTS`는 공식자료 내부 충돌(연체 10일 vs 31일)을 추론으로 해소하지 않고 보존하는 용도.
- `newstart_knowledge_status_log` — 상태 변경 감사 이력(`from_status`/`to_status`/`changed_by`/`change_reason`).
  승인 계약(Java, migration 없음): 허용 전이는 `DRAFT→REVIEW/ARCHIVED`,
  `REVIEW→ACTIVE/ARCHIVED/DRAFT`, `ACTIVE→ARCHIVED`, `ARCHIVED→DRAFT/REVIEW`만 통과하고
  `DRAFT→ACTIVE` 직행·`update()` 경유 ACTIVE 우회는 거부된다. `ACTIVE`/`ARCHIVED` 전환에는
  `reason` 필수이며 모든 전이는 status_log에 기록된다(`keepReview`는 `REVIEW→REVIEW` 메모 기록).
  `DELETE`는 하드 삭제가 아니라 `ARCHIVED` 처리다.
- REVIEW 승인 6종 경고(`CONFLICT_RISK|UNKNOWN_RISK|MISSING_SOURCE|HISTORICAL|CASE_DERIVED|
  UNCLEAR_AUTHORITY`)는 기존 필드에서 파생하며 차단이 아니라 관리자 확인 대상이다 —
  `OFFICIAL`/`CASE`/`EBOOK` 모두 동일 `approve(…, confirmed)` workflow로 `ACTIVE` 승격 가능하고,
  `CONFLICT_REVIEW` 태그·`CONTRADICTS` relation은 승인 후에도 보존된다.
  경고가 있는데 `confirmed` 없이 승인하면 409(`CONFIRMATION_REQUIRED`).
  `findEffective()`는 `ACTIVE`로 한정된다(ADMIN 검토함은 `findByStatus(REVIEW)` 별도 경로).
- REVIEW ingest(`NewstartOfficialReviewIngestService`)는 `docs/newstart/research-official/`만 읽고
  저장 시 `status`를 강제로 `REVIEW`로 둔다(비-REVIEW raw status는 downgraded 카운트). 동일 `title`
  재ingest는 skip(멱등). `top10_questions.json`·`MANIFEST.md`·`source_registry.json`은 ingest하지 않는다.

## Wiki workspace isolation (FastAPI SQLite)

`wiki_workspaces` and `wiki_workspace_members` live in the Wiki workspace catalog SQLite file. The fixed `legacy` workspace points to the existing Production Wiki database and has only the authenticated `admin` and `modu` members. A non-legacy member receives a deterministic private workspace ID and a separate empty SQLite database on first access.

Every user-owned Wiki table is migrated idempotently with a nullable `workspace_id` column, backfilled without changing row counts, indexed, and protected by an insert trigger that writes the database workspace ID. The isolated database file is the primary security boundary; therefore a resource ID from another workspace cannot resolve even if numeric IDs collide.

Covered tables: `digital_twin_profiles`, `generated_questions`, `exam_papers`, `exam_draft`, `students`, `student_wrong_notes`, `educator_insights`, `exam_material_sets`, `final_deliverables`, CSAT source/question/wrong/assessment/item/usage tables, 수능영어 Wiki V1의 `csat_exams`/`csat_exam_resources`/`csat_question_dna`/`csat_dna_claims`/`csat_dna_comparisons`/`csat_expert_sources`/`csat_bank_items` tables, `source_materials`, `generated_tests`, and `ai_ab_evaluations`.

### exam_material_sets — PAST_EXAM + AI_WORK_LOG 확장

기존 workspace별 원본 BLOB 저장 계약을 유지한다. `material_type`은 `SCHOOL_PRINT`, `STUDENT_WRONG_NOTE`, `PAST_EXAM`, `AI_WORK_LOG`를 구분하고, 기존 행은 core_type에 따라 안전하게 backfill한다. `PAST_EXAM`은 실제 시행된 학교 기출 원본이며 `year`가 시험연도, `uploaded_by`와 `created_at`이 업로더/업로드 시각 provenance다. 같은 학교·학년·학기·시험에서도 연도별·파일별 독립 행을 저장하므로 새 업로드가 이전 기출을 덮어쓰지 않는다.

`body_text`/`body_format` 컬럼은 업로드에서 추출한 본문과 포맷(`html`|`markdown`|`text`)을 담는다. HTML은 `_sanitize_exam_html`(표준 라이브러리 `html.parser` 기반 allowlist 정제기, idempotent)로 `<script>`/`<style>`/편집기 toolbar·화면전용 UI를 제거하고 제목·문항·지문·선택지·표·보기·밑줄/강조·서답형 작성요령만 남긴 정제본을 저장한다. MD/TXT는 원문 그대로다. `PAST_EXAM` HTML/MD와 `AI_WORK_LOG`(MD/MARKDOWN/TXT/HTML, 파일당 10MB)가 이 컬럼을 채우고, PDF·이미지·HWP(X)는 빈 값으로 둔다. **원본 파일(`original_blob`)은 정제와 무관하게 그대로 보존한다.** `AI_WORK_LOG`는 Claude/ChatGPT 등이 시험 준비 과정에서 남긴 작업 로그로, FINAL Context의 `ai_work_logs`로 노출되어 다음 세션에서 MCP가 이어서 읽는다.

FINAL Context는 `past_exams`+`ai_work_logs` 본문을 항목당 200,000자·합산 600,000자(`_CONTEXT_BODY_TOTAL_BUDGET`)로 제한하고 저장 순서(year DESC, id DESC)대로 deterministic 하게 배분하며, 축약·제외분을 응답 `context_budget.truncated_items`/`omitted_items`로 명시한다(silent omission 금지). SQLite 시작 migration은 컬럼 추가와 backfill만 수행하며 기존 자료/경로를 변경하지 않는다. `body_text` 저장 계약 이전의 legacy PAST_EXAM row는 `POST /api/exam-materials/{id}/reprocess-body`(admin 전용)로 `original_blob`을 재추출해 `body_text`/`body_format`만 복구한다(id·원본 불변, 새 migration 없음). IMAGE(JPG/JPEG/PNG)도 동일 endpoint에서 기존 `generate_multimodal` 1회 추출→구조화 HTML(`body_format=html`) 저장→이후 Context/MCP 재사용 원칙으로 처리한다.


### weekly_exam_sets / weekly_exam_audit

학교별 주간 실전 모의고사 완성 세트와 승인 이력을 저장하는 workspace 소유 SQLite 테이블이다. `exam_material_sets`는 학교자료·기출·오답·AI 작업기록의 Living Context이므로 산출물 상태를 섞지 않는다. 세트는 school/grade/year/semester/exam/round/set_type/question_count, 문제지·정답해설·검수 MD 본문과 SHA-256, source material ID 목록, immutable context_snapshot/context_hash, version/status, 생성·검토·공개 주체/시각을 가진다. status는 REVIEW, CHANGES_REQUESTED, REJECTED, APPROVED, FINAL, PUBLISHED이며 승인 전이는 서버 ADMIN Gate를 거친다. `weekly_exam_audit`는 등록과 상태 전이를 append-only로 기록한다.


## Weekly Exam compatibility

- (2026-12-02) 전체 모음은 기존 SQLite 테이블의 `round=0, set_type=STD`를 예약해 사용하며 스키마 변경은 없다. 1회 이상 기존 자료와 구분한다. `context_snapshot`에 `materialScope`·`paperLayout`을 기록한다(기존 snapshot은 변경하지 않고 기본 separate로 읽음). 합본은 student_paper_*에 한 파일만 저장하고 answer_explanation_*는 빈 값으로 둔다. PDF 외 HWP·HWPX·DOC·DOCX도 기존 *_html TEXT에 MIME별 base64 envelope로 보관해 원본 bytes를 보존한다. 전체 모음 이름은 기존 round_label을 재사용하고 동일 Context의 중복은 기존 unique/version 정책으로 처리한다.
`weekly_exam_sets`와 `weekly_exam_audit`를 그대로 사용한다. 데이터 migration 없이 legacy 상태를 DRAFT/FINAL로 해석한다. 원문 3종, source IDs, hashes, snapshot과 기존 audit는 변경·삭제하지 않는다. 신규 audit action은 CREATED, FINALIZED, REOPENED다.

- (2026-11-24) `weekly_exam_sets.round_label TEXT NOT NULL DEFAULT ''` 추가(시작 시 `ALTER TABLE`, 기존 행은 빈 값). 화면·다운로드 파일 이름에 쓰는 회차 이름(예 「1-7회」). 비면 「{round}회」. 유일 키·정렬은 숫자 `round` 그대로.

**2026-11-22 승인 단계 제거**: 스키마·CHECK 제약·상태 값은 그대로다(migration 없음). 새 세트는 예전처럼 `REVIEW`로 저장하지만 승인 없이 곧바로 보인다 — 조회 조건을 `REJECTED`를 뺀 모든 상태(`weekly_exam.VISIBLE_STATUSES`)로 넓혔고, 응답의 표시 상태는 `FINAL`이다(`weekly_exam.display_status`). `EFFECTIVE_STATUS`(DRAFT/FINAL)는 이제 보이는지가 아니라 삭제·교체 방식(DRAFT 계열=삭제·제자리 교체, FINAL 계열=교체 시 새 버전)만 가른다.


### wrong_mock_rounds / wrong_mock_photos / wrong_mock_audit

고3 오답 모의고사 회차(예: 오답 24회)와 원본 사진·완성 artifact를 저장하는 workspace 소유 SQLite 테이블이다. `exam_material_sets`를 재사용하지 않는다 — 회차/상태/편집잠금 개념이 없고, `student_wrong_note` 경로는 `student_id`+JSON을 강제하며(오답모의고사 사진은 회차 귀속), 수집 중 사진이 Living Context(`student_errors`)를 오염시키기 때문이다. `wrong_mock_rounds`는 school/grade/year/semester/exam/round(Context 내 UNIQUE), title, question_count(기본 20), status(`COLLECTING` 사진 등록 중 → `READY` 제작대기 → `COMPLETED` 제작완료), 문제지/간략해설 HTML 본문·파일명·SHA-256, 제작규격 `spec_json`, `edit_locked`, 생성·완성 주체/시각을 가진다. `wrong_mock_photos`는 회차 귀속 원본 사진으로 제목 metadata(원본 그대로 보존)·파일명·MIME·BLOB·SHA-256(중복 검사)·순서를 가지며, 사진 개수와 문항 개수를 동일시하는 constraint가 없다(UNIQUE 없음). 원본 사진은 제작완료 후에도 삭제하지 않는 영구 Source다. `edit_locked`는 READY/COMPLETED 전이 시 자동 잠금되며, 잠금 상태의 사진·artifact 수정은 409로 거부된다(편집 ON으로 풀어야 수정 가능). 회차 자체 삭제는 `COLLECTING` 상태에서만 허용된다. `wrong_mock_audit`는 생성·사진 변경·상태 전이·편집 잠금을 append-only로 기록한다.신규 audit action은 CREATED, PHOTOS_ADDED, PHOTO_RENAMED, PHOTOS_REORDERED, PHOTO_DELETED, PHOTO_REPLACED, PHOTOS_COMPLETED, ARTIFACTS_UPDATED, COMPLETED, EDIT_LOCKED, EDIT_UNLOCKED다.

### 4.57 EASY 자동수집 Phase 3A 안전 불변식

- `easy_collection_runs.trigger_type`은 기존 `VARCHAR(10)`에 `MANUAL` 또는 `SCHEDULED`만 기록한다.
- provider fetch는 transaction 밖에서 실행하고, run 시작·성공·실패와 raw/staging 저장만 짧은 transaction으로 처리한다.
- 실패 run의 `error_summary`는 typed error code와 고정된 안전 문구만 저장한다. `AUTH_REQUIRED`만 `easy_collection_connections.status=NEEDS_REAUTH`를 만든다.
- V983 schema는 변경하지 않는다. 새 migration은 없다.
- CREFIA source는 inactive이고 real API는 미활성이다. 공식 endpoint 계약과 카드매출 lifecycle 승인 전에는 APPROVAL/PURCHASE/DEPOSIT을 독립 INCOME으로 staging하지 않는다.
- collection raw/import provenance는 유지되며, transaction/journal 생성은 기존 관리자 confirm 경계 뒤에서만 일어난다.



### 4.58 EASY 자동수집 Phase 3B lifecycle/checkpoint 불변식

- provider event는 회계 transaction이 아니다. `APPROVAL`, `PURCHASE`, `DEPOSIT`은 하나의 `easy_collection_economic_sales` 항목에 연결될 수 있으며 각각을 독립 INCOME으로 만들지 않는다.
- `easy_collection_events`는 connection, dataset type, provider external ID, economic key, 원본 raw 참조, 발생시각, provider cursor/version, 취소·정정 원 event 관계를 보존한다.
- `CANCELLATION`은 원 event를 `REVERSED`로, `CORRECTION`은 원 event를 `SUPERSEDED`로 표시하는 lifecycle 관찰이다. 부분취소 금액 계산은 공식 계약 전에는 구현하지 않는다.
- `easy_collection_checkpoints`는 connection+dataset 단위다. event persistence 전체가 성공한 같은 짧은 transaction의 마지막 단계에서만 cursor/checkpoint를 advance한다. 실패 시 이전 checkpoint에서 재시도한다.
- 기존 raw/import/ledger 3-stage dedupe와 사용자 confirm 경계를 유지한다. lifecycle 관찰은 import row나 transaction을 자동 생성하지 않으며 auto-confirm은 금지된다.
- CREFIA real API와 ACTIVE external collection은 비활성 상태다. 공식 endpoint와 dataset 의미가 확인될 때까지 Phase 3A fail-closed를 유지한다.


### 4.59 EASY 자동수집 Phase 3C readiness 불변식

- connection management 응답은 connection reference의 존재 여부만 제공한다. 원문 credential/reference/token/secret은 write-only이며 GET DTO에 존재하지 않는다.
- provider readiness는 `READY`, `NOT_CONFIGURED`, `DISABLED`, `UNVERIFIED`, `NEEDS_REAUTH`로 분리한다. source active와 connection active만으로 READY가 되지 않으며 명시적인 provider verification policy가 필요하다.
- production verification allow-list는 공식 계약·endpoint·credential·lifecycle 승인이 있기 전까지 비어 있다. CREFIA는 `UNVERIFIED`이며 manual/scheduled network 호출로 진입할 수 없다.
- manual collection은 ADMIN, 소유 business, ACTIVE connection, active source, configured reference, verified provider, non-NEEDS_REAUTH, non-RUNNING 조건을 모두 만족해야 한다. 성공 경로는 기존 ingest pipeline의 `MANUAL` provenance와 짧은 transaction 경계를 재사용한다.
- checkpoint 조회는 dataset, 존재 여부, hasCursor, 성공/갱신시각만 노출하며 cursor와 checkpoint 원문 수정 API는 제공하지 않는다.
- Phase 3B lifecycle과 3-stage dedupe를 그대로 유지한다. provider event는 회계 transaction이 아니며 AUTO CONFIRM은 금지된다.


### 4.60 EASY 자동수집 Phase 4 run ownership

- `easy_collection_runs`의 nullable lease 필드 `lease_token`, `lease_acquired_at`, `lease_expires_at`, `heartbeat_at`은 provider credential이 아닌 실행 소유권 메타데이터다. management DTO에는 노출하지 않는다.
- 동일 connection의 실행 claim source of truth는 DB connection 행 lock이다. readiness → stale recovery → active RUNNING 검사 → 신규 claim이 하나의 짧은 transaction에서 수행되어 여러 application instance에서도 owner가 하나만 성립한다.
- 정상 heartbeat는 동일 run/connection/token과 RUNNING 상태를 검증한 뒤 expiry를 연장한다. terminal run 또는 다른 token은 거부한다.
- lease가 만료된 RUNNING은 FAILED로 종료되고 `STALE_RUN_RECOVERED` 안전 진단을 남긴다. 이전 schema의 lease-null RUNNING은 15분 age threshold 뒤에만 복구한다.
- provider fetch는 계속 DB transaction 밖에서 실행된다. orchestration deadline 초과는 FAILED이며 checkpoint, lifecycle event, import/transaction/ledger를 성공 처리하지 않는다.
- Phase 3B의 connection+dataset checkpoint는 성공 persistence transaction에서만 advance한다. provider event는 accounting transaction이 아니며 AUTO CONFIRM은 금지된다.
- CREFIA verification allow-list는 비어 있고 UNVERIFIED 상태를 유지한다.


### 4.60b EASY 자동수집 — 수집 즉시 중앙 장부 저장 + 은행 연결 (V1105)

운영 원칙(`docs/operating-principles/EASY_LEDGER_OPERATING_PRINCIPLES.md`) 순서: **수집 → 원본 보존 → 최소 중복 방지 → 중앙 장부 저장 → 자동분류 → 예외 검토**. 이 절은 4.55·4.57~4.59의 "자동 collect ≠ 자동 confirm / 승인 전 장부 0건" 방침을 **대체**한다. 수집한 정상 실거래는 사람 승인 없이 `EasyImportService.saveCollectedBatch`(HTTP 매핑 없음, MANDATORY 트랜잭션)로 `easy_transactions`에 저장되며, 계정이 불명확하면 `account=NULL`·category `미분류`·`tax_class=REVIEW_REQUIRED`·`evidence_review=NEEDS_REVIEW`로 저장되고 분개는 생략된다. 분류된 거래만 기존 분개 엔진(`repost`)을 탄다(거래 저장 ≠ 확정 분개·손익).

- `easy_collection_connections` 추가: `provider_config` VARCHAR(500)(비민감 조회 조건 JSON — 기관코드·고객구분·계좌번호. 비밀번호·인증서·OTP 금지, 화면 응답에는 계좌 뒤 4자리만), `last_error_code` VARCHAR(40)(AUTH_REQUIRED 등 분류 코드만), `disconnected_at`. `status`에 `DISCONNECTED` 추가 — 연결 해제 = 조회 중단 + `connection_ref=NULL`. 장부·증빙·원본·수집 이력은 삭제하지 않는다. 새 인증 참조 등록 시 `DISABLED`로 돌아오고 켜기는 readiness `READY`일 때만.
- `easy_collection_runs` 추가: `fetched_at`(기관 API 응답 수신 — 저장 롤백과 무관하게 기록), `ledger_saved_through` DATE(중앙 장부 저장까지 끝난 마지막 조회일), `ledger_saved_at`, `ledger_saved_count`/`ledger_review_count`/`ledger_classified_count`. 보고 형식: 수집 N(`fetched_count`) / 장부 저장 N / 기존 중복 N(`duplicate_count`) / 미분류·검토 N / 분류 완료 N / 실패 N(`error_count`).
- `easy_collection_raw_records.status`에 `LEDGER_SAVED` 추가(import 행이 장부 거래가 됨). 날짜·금액 해석 실패 행은 `ERROR`로 원문·사유만 남고 장부에 넣지 않는다.
- `easy_collection_checkpoints.dataset_type`에 `BANK_TRANSACTION` 추가. `checkpoint_value`는 장부 저장이 커밋된 마지막 조회일(yyyy-MM-dd). 기간 어댑터는 [커서일, 오늘]을 기관 1회 최대 기간(31일)으로 나눠 구간마다 조회(트랜잭션 밖) → 저장·커서 전진(한 트랜잭션). 저장 실패 구간은 롤백되고 커서는 그대로다. 커서일 당일은 다시 조회하며 원본 키로 중복 제거된다. 한 구간이 요청 한도(5,000건)를 넘으면 반으로 나눠 다시 조회한다.
- `easy_transactions.original_txn_id` BIGINT NULL + INDEX: 취소·부분취소 거래의 원거래. 취소 행은 `is_expense_reversal=TRUE`로 저장하고 원거래는 수정하지 않는다. 원거래를 아직 못 받았으면 저장하되 검토 메모를 남긴다.
- `easy_collection_sources`에 `CODEF_BANK`(은행 입출금, CODEF 수시입출 거래내역) 추가. readiness는 `easy.collection.verified-sources`(기본 빈 값)에 코드가 있어야 `READY` — 계약·키·검증 전에는 `UNVERIFIED`로 보이고 자동 실행되지 않는다.
- **중복 방지(최소)**: ① 원본 키 `dedupe_key` UNIQUE — 은행은 고유번호가 없어 `TR:{sha256(기관|계좌|일자|시각|출금|입금|거래후잔액|비고1~3)[0:32]}#{응답 내 등장순번}`. ② 수집 외 경로로 들어온 기존 장부 거래와 내용 fingerprint가 같으면 **그 건수만큼만** 제외(`LEDGER_DUPLICATE_EXCLUDED`), 초과분은 저장 — 날짜·금액이 같은 서로 다른 실제 거래를 합치지 않는다. ③ 수집 거래의 `fingerprint`는 원본 키를 포함해 원본 단위로 한 번만 저장된다.
- **중복 회계 방지(원천 판정 `primary_disposition`)**: 카드대금 은행 출금 `CARD_PAYMENT` → `NOT_EXPENSE`, 카드사 정산입금 `CARD_SETTLEMENT` → `NOT_INCOME`(카드매출과 대사는 검토), 정책자금·대출 입금 `LOAN_INFLOW` → `NOT_INCOME`, 고용지원금 `GOV_SUBSIDY` → `REVIEW_REQUIRED`. 판정 근거: 운영 원칙 §8, `docs/easy/ACADEMY_TAX_CHECKLIST.md`.
- **분류 우선순위**: 원본 계정 매핑(이지샵 계정명, confidence 1.0) → 과거 장부(같은 사업체·방향·거래처가 한 계정으로만 쓰였으면 그 계정, 0.95) → 명시 규칙 → 미분류(REVIEW). GPT 루나 추천은 저장 후 미분류 거래에만 참고용으로 조회하며 저장·확정하지 않는다.
- 학원(`ACADEMY`)·출판사(`PUBLISHING`) 분리: 수집 거래는 연결이 속한 사업체 장부에만 저장한다(원문 마커로 다른 사업체로 옮기지 않음).

### 4.61 EASY 사업용 카드 회계 foundation (Phase 5A)

- `easy_card_events`는 provider-neutral 관찰이며 `APPROVAL/PURCHASE/CANCELLATION/CORRECTION/BILLING/PAYMENT_SETTLEMENT`을 구분한다. raw/provider event는 `easy_transactions`가 아니다.
- 카드 식별은 provider-safe token의 SHA-256, masked identifier, last4만 저장한다. full PAN과 credential은 저장하지 않는다.
- PURCHASE는 review 상태의 expense candidate와 `easy_card_payables` 의무를 만든다. PAYMENT_SETTLEMENT은 payable을 줄일 뿐 새 expense를 만들지 않는다.
- payable은 OPEN/PARTIALLY_SETTLED/SETTLED/CANCELLED 상태와 `original = cancelled + settled + outstanding` 불변식을 가진다.
- `easy_card_settlement_allocations`은 은행 카드대금 출금과 payable의 many-to-many/부분결제를 지원한다. billing group은 묶음 관찰일 뿐 비용이 아니다.
- 모든 event는 기본 `PENDING_REVIEW`다. Phase 5A는 자동 transaction/journal posting 및 AUTO CONFIRM을 제공하지 않는다.
- `CARD_PAYABLE`은 LIABILITY 계정 foundation이다. 기존 INCOME/EXPENSE/ASSET transaction posting은 변경하지 않는다.
- CREFIA와 BUSINESS_CARD 실제 provider는 계속 비활성/미구현이며 외부 network call은 없다.


## CHOONGGI Creator

- `choonggi_posts` (V991): episode_code, title, unique slug, body, DRAFT/PUBLISHED status, published_at, deleted_at and audit timestamps.
- `choonggi_media` (V991): post FK, opaque storage_key, PHOTO/VIDEO type, MIME, original filename, byte size, optional dimensions/duration, sort order, cover flag and deleted_at.
- Media binary is never stored in MySQL or Git. Existing FileStorage selects local disk in development and S3 in production.

## NewStart 지피지기 Agent V1 (V1004·V1005)

운영자 수동 명령 → 조사 → 초안 → 승인 워크플로 보조 도메인. Agent는 게시하지 않는다 —
게시 주체는 언제나 운영자이고 V1은 NAVER write 연동이 없다.
**작동 규칙(검색 순서·축적·출처 분리)의 정본은
[`newstart/jipijigi/OPERATING_PRINCIPLES_2026-09-23.md`](newstart/jipijigi/OPERATING_PRINCIPLES_2026-09-23.md).**

### newstart_jipijigi_target_boards
게시 대상 게시판 서버측 allowlist. `club_id`는 실측값(새출발기금 부실차주 라이브러리 31312978)이고
`menu_id`는 NAVER에서 확인한 실제 값만 저장한다 — 미확인 행은 `menu_id NULL` 유지이며
`isPostable() = enabled && menuId != null`이 false가 되어 게시가 원천 차단된다. 추측·자동 채움 금지.

### newstart_jipijigi_commands
운영자 자연어 명령 원문(`instruction`)과 분류(`command_type` = RECENT_QUESTIONS|CCRS_RESEARCH|INTRO_POST|CUSTOM),
실행 상태(RECEIVED|RUNNING|DONE|FAILED). 자동 스케줄러는 없으며 전부 명령 접수형이다.

### newstart_jipijigi_questions
실제로 수집한 카페 질문만 저장(`uk_jipijigi_question_article(club_id, article_id)` 멱등).
본문을 읽지 못한 행은 발명하지 않고 `body_status=UNREADABLE`로 표시한다.
`comments_json`은 수집 원본이고, 재노출 시 닉네임·연락처는 `JipijigiSanitizer`로 마스킹한다.

### newstart_jipijigi_drafts
초안 생명주기 `DRAFT → READY_FOR_REVIEW → APPROVED → PUBLISHED / REJECTED`.
V1에서 `PUBLISHED` 전이는 ① `app.newstart.jipijigi.publish-enabled=false` ② allowlist `isPostable()`
③ NAVER 게시 클라이언트 부재로 3중 차단된다. `published_url`은 항상 NULL이다.

### newstart_jipijigi_draft_status_log
상태 전이별 actor·reason 이력(provenance). 승인/보관에는 사유가 필수다.

### newstart_jipijigi_research_traces
질문·초안별 STEP 근거 추적. `step_no` 1 내부 DB/RAG · 2 신복위(CCRS) 카페 · 3 부실차주 카페 ·
4 공식 검증 · 5 추가 기관, `source_class` OFFICIAL_RULE|INTERNAL_CASE|CCRS_CAFE_CASE|BORROWER_CAFE_CASE|OPERATOR_MATERIAL|OTHER,
`ref_type` KNOWLEDGE_ITEM|EMPIRICAL_CASE|OFFICIAL_UPDATE|CAFE_ARTICLE|EXTERNAL_URL|ANSWER_SESSION|NONE.
근거가 없으면 같은 step에 `ref_id='GAP'` + `note`로 "없음"을 명시한다(빈 STEP을 침묵으로 넘기지 않음).

### newstart_jipijigi_answer_sessions
답변 세션 축적 원장(V1000). 초안 생성 성공 시 **게시 여부와 무관하게** 1행이 자동 저장된다.
원 질문(`question_text` + `question_id`/`source_club_id`/`source_article_id`), 최종 답변
(`answer_title`/`answer_body`/`answered_at`), 질문 유형·주제(`question_type`/`question_topic` = 운영원칙 §3의 9개 축),
출처별 근거(`evidence_internal`/`evidence_ccrs`/`evidence_borrower`/`evidence_official` — source_class별 분리 보관),
`db_hits`(STEP별 건수), `external_searched`, `confidence`, `operator_edited`,
`published_as`/`published_url`/`source_comment_id`(V1은 운영자 보고 값만 저장),
`follow_up_ref`(이후 회원 후속 댓글·실제 결과 연결).
`fingerprint` = SHA-256(정규화 질문+근거 ref 세트) UNIQUE로 동일 질문·동일 근거 중복 저장을 막고,
`draft_id` UNIQUE로 한 초안은 한 번만 축적된다. **`review_state=ACCEPTED`(운영자 승인) 행만 STEP1 RAG에 재사용**되며
재사용 시 분류는 `INTERNAL_CASE`+`ANSWER_SESSION` 고정 — Agent 답변을 공식 사실로 승격하는 경로는 없다.

## 학원 LMS 콘텐츠/수강권 (Phase 1, V1013)

에듀홀릭 LMS "재원생 시험 전 복습수업"(§`academy-lms-design.md`의 8개 화면 MOCK 프로토타입과는 별개로
실 DB/API가 붙은 첫 영역이다). 두 신규 도메인 패키지 `domain.lmscontent`/`domain.lmsenrollment`.

- `lms_contents`(`LmsContent`): `LessonProduct`(강좌) 하위 학습 콘텐츠. `academy_id`/`lesson_id` FK
  (둘 다 `ON DELETE CASCADE`), title/description, `content_type`(현재 `VIDEO`만), `storage_key`/
  `thumbnail_key`(단일 정규화 mp4 — `AcademyVideo`와 달리 raw/normalized 이중 소스나 CAS 버전 없음),
  duration/size/width/height, 콘텐츠 단위 school/grade/exam/unit 태그, `display_order`,
  `status`(UPLOADING·READY·PUBLISHED·HIDDEN·FAILED — UPLOADING/FAILED는 향후 비동기 AI 가공
  파이프라인 자리, Phase 1은 동기 업로드라 READY에서 시작), `published_at`.
  저장/재생은 `AcademyVideo`가 쓰는 `FileStorage`/`VideoTranscoder`/`AcademyVideoDeliveryStorage`
  (범용 컴포넌트)만 재사용하고 `academy_videos` 행과는 완전히 분리한다 — 정책(길이 상한 30분
  `app.lms.content.*`, 공개 대상)이 다르기 때문이다.
- `lms_enrollments`(`LmsEnrollment`): 학생의 강좌 수강권. `student_id`/`academy_id`/`lesson_id` FK,
  `(student_id, lesson_id)` unique, `status`(ACTIVE/REVOKED/EXPIRED — EXPIRED는 예약값, 만료는
  `expires_at` 타임스탬프로 판정하고 별도 배치가 status를 옮기지 않는다), `grant_source`
  (ACADEMY/ADMIN — Phase 1은 이 둘만 실사용, `PURCHASE`는 향후 유료 강좌 PG 연동을 위한 예약값),
  `granted_at`/`expires_at`(nullable). 기존 `lesson_applications`(신청)을 확장하지 않는다 — 배정
  후보만 그 테이블에서 뽑고(`LmsEnrollmentService.getView`) 별도 행으로 관리한다.
- 접근 판정은 `LmsLearnerAccessService` 한 곳(owner=`academy.tutor` 소유권, 학생=ACTIVE·미만료
  `LmsEnrollment`)에서만 하고, SSR 화면(`/lms/{handle}/review/{lessonId}`)·콘텐츠 목록 API·스트리밍
  API가 모두 이 게이트 하나를 공유한다.
- Builder "LMS 설정"(`lmsEnabled`/`lmsDisplayName`/`lmsMainTitle`/`lmsIntro`/`lmsSectionName`)은
  신규 컬럼 없이 기존 `academies.page_settings.builderDraft`(Map&lt;String,String&gt;) JSON에 5개
  키로 저장한다(`LmsBuilderSettingsService`, `PUT /api/tutor/academy/lms-settings` — 기존
   `/api/tutor/academy/page-settings`는 의도적으로 builderDraft를 받지 않으므로 별도 엔드포인트).

## NewStart 본인채무 상태창 (V1009)

- `newstart_member_debt_status` — `/newstart#ns-status-panel`(기존 상태창)의 서버 정본. `user_id`를 그대로 PK로 쓰는 1:1 row(V984 프로필과 동일 패턴, 식별자 재사용·FK `users` ON DELETE CASCADE).
- 컬럼: 확인 플래그 6종(Credit4U 확인 완료/채권기관/개인대출/연체 등록/채무보증/채권자 변동) + `debt_summary`(사용자 정리 메모, ≤1000자) + `stage`(화면 select allowlist) + BaseEntity 감사 4컬럼(DDL에 created_by/updated_by 포함 — EASY V1002/V1003 감사컬럼 결함 재발 방지 계약 테스트 있음).
- 수명 주기: upsert 전용. DELETE가 아니라 값을 비운 저장으로 초기화한다. 중복 상태 테이블/화면 금지 — 상태창이 유일한 저장 지점이다.
- 파생 상태(`NOT_STARTED|IN_PROGRESS|COMPLETED`)는 저장하지 않고 플래그+메모에서 계산해 HOME 카드 배지에만 쓴다(새 상태 체계 금지).
- 흐름: HOME [채무 확인] → `/newstart/tools/credit4u`(전자책 제5장 연체 기산/장기연체 등록 실전 팁 + Credit4U 공식 메뉴 9단계 안내; 특정 코드=자격 확정 단정 금지, 지원대상 여부는 공식 기준·심사 결과 우선 문구 명시) → CTA `/newstart#ns-status-panel`(해시 복귀 시 자동 펼침) → 저장 → [내 채무상황으로 지피지기에게 물어보기]가 메모·단계를 AI 질문 문구에 실제 포함 → `/api/newstart/ai/chat`.
- 개인정보: Credit4U 인증정보·주민번호·OTP 절대 미수신·미저장, 대신 로그인 없음. ai/chat 서버의 채무 row 자동 주입은 미구현(후속).

## NewStart 회원 실행 권한 grant (V1011)

`newstart_member_grants` — NewStart **실행형 기능**(지피지기 AI 질문, 금감원 Agent 세션/민원 초안 정리)을 쓸 수 있는 회원 목록의 DB 정본. 질문요청 게시판은 여기에 포함되지 않는다 — 2026-09-29 운영정책으로 일반회원 기본 기능(인증 회원 전체 쓰기)으로 확정되었다(§5 참조).

- 컬럼: `grant_id` PK(AI), `user_id` FK → `users.user_id`(ON DELETE CASCADE), `capability` VARCHAR(40), `granted_by`(운영자 식별), BaseEntity 감사 4컬럼. `UNIQUE(user_id, capability)` — 같은 회원에 같은 권한 중복 row 불가, 다른 capability는 같은 user_id로 공존.
- **row 1건 = grant 1회, row DELETE = 회수.** `revoked_at` 같은 nullable 칼럼을 쓰지 않는 이유: MySQL UNIQUE는 NULL을 중복으로 허용해 "(user, capability, NULL)" 회수 이력이 무한 적립되어 재부여 판정을 오염한다. 감사 필요 시 `granted_by`/감사 컬럼과 운영 로그로 남긴다.
- `capability`는 enum(STRING) `NewStartCapability` + DDL은 VARCHAR — 새 권한 추가 시 마이그레이션 없이 값만 늘린다. 현재 값은 `THANKS_MEMBER` 하나(운영자·전자책 기반 유료 세션 회원).
- **`users.role`을 건드리지 않는다.** `Role` enum(STUDENT/TUTOR/CREATOR/ADMIN)은 BuildIt 전체 기능의 전역 역할이라, NewStart 전용 gating을 위해 전역 역할을 바꾸거나 hard-coded 사용자 목록을 만드는 것은 금지. 판정 단일 지점은 `NewStartEntitlementService`(ADMIN은 row 없이 통과).
- 운영 앱 경로(2026-09-28 추가): `AdminNewStartGrantController`(`/api/admin/newstart/grants`, ADMIN)가 같은 row를 넣고 뺀다 — SQL 접속 없이 부여·회수가 가능하고, `NewStartGrantService.grant()`은 기존 row가 있으면 그것을 반환해 재실행해도 row가 늘지 않는다. 판정 규칙은 여전히 `NewStartEntitlementService` 단일 지점이고 grant service에 허용 조건을 중복 정의하지 않는다.
- 부여·회수는 SQL 1문으로도 가능(배포 불필요): `INSERT INTO newstart_member_grants(user_id, capability, granted_by) VALUES(?, 'THANKS_MEMBER', 'operator')` / `DELETE ... WHERE user_id=? AND capability='THANKS_MEMBER'`. 마이그레이션에는 seed row를 넣지 않는다(운영 부여 데이터와 스키마 분리).
- **일괄 부치는 idempotent 문형**(재실행해도 row가 늘지 않는다): `INSERT IGNORE INTO newstart_member_grants(user_id, capability, granted_by) SELECT u.user_id, 'THANKS_MEMBER', 'operator' FROM users u WHERE u.user_id IN (<운영자가 넘긴 user_id 목록>)`. `INSERT IGNORE`/`UNIQUE(user_id, capability)`가 중복을 걸러주고, user_id 목록은 email·실명 등 PII가 아니라 숫자 키만 넘긴다(PII를 SQL·저장소에 커밋 금지). 대상 선정을 모를 때는 `newstart-prod-census-readonly.yml`(read-only 집계)로 먼저 실측하고, write는 운영자 손으로만 실행한다.
- 강제 지점은 API/컨트롤러다(읽기 화면에서 버튼을 숨기는 것만으로 처리하지 않음): 미부여 회원의 실행 호출은 `403` + `NewStartEntitlementService.DENIAL_MESSAGE`. 거절 번역은 `NewStartEntitlementExceptionHandler`(newstart 패키지 한정)가 `{status:"error", errorMessage}`로 내보내고, 프론트는 그 문구를 그대로 보여준다.
- 설명·읽기는 공개 유지: A to Z, `/newstart/fss`의 14단계 안내(`GET /api/newstart/fss/agent/workflow`는 익명 permitAll), 공식 기관 링크.

## NewStart 오픈 전 감사회원 사전자격명부 (V1015)

`newstart_thanks_roster` — 오픈 **전** Cafe Studio `memberLevel=150`(감사멤버) 명부를 스냅샷으로 보존하는 **사전자격(pre-entitlement)** 테이블. `newstart_member_grants`(실제 `THANKS_MEMBER` 실행 권한)와 역할이 다르다: 이 테이블은 "Cafe 에서 감사멤버였음"이라는 사실만 담고, 실행 권한 부여는 오픈 후 확정 매칭된 계정에 대해서만 기존 grant 경로로 수행한다.

`newstart_thanks_verifications`(V1017) — 감사회원 셀프 인증 시도·예외 기록. `user_id`(FK users, CASCADE), `roster_id`(NULL 허용, FK roster RESTRICT), `nickname_input`, `provider_user_id`(시도 시점 네이버 subject 스냅샷, 운영자 처리 시 재확인), `outcome`(`AUTO_APPROVED|FAILED|EXCEPTION`), `exception_reason`(`EMAIL_MISSING|EMAIL_NOT_NAVER|AMBIGUOUS_CANDIDATES|ROSTER_ALREADY_LINKED|DUPLICATE_OAUTH_LINK|REPEATED_FAILURE|CONCURRENT_CONFLICT`), `status`(`DONE|OPEN|RESOLVED|DISMISSED`), `email_status`(운영자 알림 `SENT|FAILED|NOT_CONFIGURED`), `resolved_by/at/note`. 닉네임 정확 일치·네이버 이메일(@naver.com) 로컬파트 == roster 접두부·양쪽 미연결·후보 1명을 모두 만족하면 운영자 없이 자동 연결+THANKS_MEMBER(AUTO_APPROVED)이고, 자동 처리 불가능한 경우만 EXCEPTION(운영자 알림). V1017은 `user_social_accounts.provider_email`(로그인마다 갱신되는 OAuth 이메일, 판정 전용)을 추가하고 `newstart_thanks_roster.linked_user_id`/`linked_provider_user_id`에 UNIQUE를 추가해 roster ↔ 회원 1:1을 DB에서 강제한다(roster 원본 값은 불변). ADMIN은 이 절차를 거치지 않는다.
`newstart_thanks_preregistrations`(V1017) — 신규 감사회원 사전등록(카페 roster 503명에 없는 회원). `email`(UNIQUE, 소문자 `@naver.com`, 공개 화면 노출 금지), `memo`, 운영자가 동일인으로 확인한 카페 identity(`cafe_nickname`, `naver_id_prefix`, `cafe_member_tag` UNIQUE, `member_grade` — 모두 선택, roster 와 중복 불가, 인증 판정에는 쓰지 않음), `linked_user_id`(UNIQUE, FK users RESTRICT)/`linked_provider_user_id`(UNIQUE)/`linked_at`. 운영자가 `/api/admin/newstart/thanks-preregistrations`로 등록하고, 해당 회원의 Naver OAuth 이메일(`provider_email`)이 등록값과 정확히 일치할 때만 1:1 연결 + THANKS_MEMBER(grantedBy=`thanks-prereg`). 회원이 이메일을 입력하는 경로는 없다. 연결된 건은 삭제 불가.


- 컬럼: `roster_id` PK(AI), `cafe_member_tag`(Cafe Studio 화면 식별자, 32), `naver_id_prefix`(V1016, 네이버 ID 접두부, 64), `nickname`, `grade`, `grade_changed_at` DATE NULL, `member_level`(150=감사멤버), `source`(기본 `NAVER_CAFE`), `snapshot_date`, `source_url`, `source_file`, `match_status`(기본 `UNMATCHED`), `linked_user_id` FK → `users.user_id`(ON DELETE SET NULL), `linked_provider_user_id`(네이버 OAuth subject), BaseEntity 감사 4컬럼. `UNIQUE(snapshot_date, cafe_member_tag)`.
- **`cafe_member_tag` ≠ 네이버 `provider_user_id`.** Cafe 태그와 네이버 OAuth subject 를 연결하는 기존 crosswalk/컬럼은 없다. 따라서 매칭 전에는 `match_status='UNMATCHED'`, `linked_user_id`/`linked_provider_user_id`는 NULL이며, **닉네임만으로 계정을 추측 매칭하지 않는다**.
- **`naver_id_prefix`(V1016)는 본인확인 보조정보이지 확정 식별자가 아니다.** Cafe Studio 는 네이버 로그인 ID 를 마스킹해 노출하므로(`maskedMemberId`, 예 `ssgw****`) 전체 네이버 ID 는 화면·내부 API 어디에도 없다. `naver_id_prefix` 는 그 마스킹 값에서 후행 `*` 를 제거한, 실제 노출 접두부(예 `ssgw`, `to`)만 담는다 — **전체 ID 가 아니고 네이버 OAuth `provider_user_id` 와도 다르다**. 같은 접두부가 여러 네이버 ID 에 존재할 수 있어(503명 중 distinct 477) **이 값만으로 `THANKS_MEMBER` 를 자동 부여하지 않는다**. 보완 수집 원본은 `data/newstart-cafe/thanks-members/naver-id-prefix-2026-10-01/`(ROSTER 503 / TAG MATCHED 503 / UNMATCHED 0).
- **`grade_changed_at`은 "최근 등급변경일"이지 최초 감사멤버 승인일이 아니다.** 신규 감사멤버 판정 근거로 쓰지 않는다.
- 오픈 후 연결 흐름: 로그인 사용자가 감사회원임이 확정 매칭되면 이 사전자격명부 → `confirmed user` → 기존 `newstart_member_grants`(`THANKS_MEMBER`) 순서로 연결한다. 자동 매칭 알고리즘은 이번 범위에 없다.
- 초기 적재는 `V1015`의 1회성 seed(2026-10-01 스냅샷 503건, `ON DUPLICATE KEY UPDATE`로 idempotent). 원본은 repository `data/newstart-cafe/thanks-members/roster-2026-10-01/`(RAW 503 / UNIQUE 503 / DUPLICATE 0).
- `V1016` 은 nullable 컬럼 `naver_id_prefix` 를 추가하고(기존 row 무관) 503건을 `(snapshot_date, cafe_member_tag)` 로 찾아 갱신한다 — V1015/RAW/roster 는 수정하지 않는다. 이 단계에서 `THANKS_MEMBER` grant 는 일절 부여하지 않는다.

## NewStart 질문요청 게시판 (V1012)

`newstart_requests` + `newstart_request_status_logs` — 설계 §5의 [질문·조사 요청] / [사이트 개선 요청] 인박스.

- 두 kind를 한 테이블에: `kind` VARCHAR(20)(`QUESTION`/`SITE_IMPROVEMENT`) — 검토 주체와 상태 흐름이 같아 테이블을 분리하지 않는다. 개선 요청 전용 칼럼(`screen_location`, `a_to_z_step`)은 `SITE_IMPROVEMENT`에서만 채워지고 엔티티 생성자가 나머지 kind에서는 강제로 null화한다(화면·서버 오탈자 방지).
- `a_to_z_step`은 `"13-2"` 형태 정규식 검증만 허용 — A to Z STEP 번호를 자유 텍스트로 두면 운영 반영 위치를 특정할 수 없다.
- 상태 8종은 enum(STRING) 단일 정본: `RECEIVED→REVIEWING→ANSWERED→ACCEPTED→IN_PROGRESS→RESOLVED`(+ 종단 `REJECTED`/`DUPLICATE`). 이동마다 `newstart_request_status_logs`에 from/to row를 남긴다(첫 접수는 from=null). 거절·중복은 회원에게 설명할 사유가 필요하므로 `reason` 필수 검증이 service에 있다.
- 작성자 userId는 요청 body가 아니라 서버 principal에서만 채워진다. 표시 이름은 저장하지 않고 조회 시점 `User`에서 resolve(chat과 동일한 규칙) — 계정 정리 시 "회원"으로 대체한다.
- **삭제는 soft delete + 원문 파기**: `problem`/`answer`에 채무·기관 정보가 남을 수 있어 취소 시 `title`/`problem`/`proposal`을 비우고 `deleted` flag만 세운다(row 삭제 아님 — 검토 이력의 `request_id` 연결을 보존). 삭제된 요청은 상세·취소 모두 "찾을 수 없습니다"로 응답한다.
- 권한(2026-09-29 운영정책): 읽기·쓰기(작성·취소) 모두 **인증 회원 전체**. 질문요청은 일반회원 기본 기능이고 THANKS_MEMBER grant가 필요하지 않다 — grant 표에서 질문요청을 제외했고, 컨트롤러의 `entitlementService.require(...)` 호출을 제거했다(비로그인은 `SecurityConfig`의 `/api/**` `.authenticated()`가 401). 상태 관리 = `/api/admin/**`(hasRole ADMIN). cancel은 본인/ADMIN만(service의 principal 검증). GitHub issue 자동 생성은 없고 `github_ref`/`resolved_version`은 운영자가 수기 기입한다.
- 화면 입력은 [요청 유형][제목][내용][등록]로 단순화했지만 서버 contract와 DB 칼럼(`proposal`, `screen_location`, `a_to_z_step`)은 그대로 보존한다 — 기존 항목의 상세 렌더와 이후 kind 확장 근거.
- `newstart_knowledge_items.dedup_key` VARCHAR(191) UNIQUE도 V1012에 함께 추가 — 갈무리 feed(P2-3)이 채팅·질문요청·사례에서 뽑은 항목을 중복 저장하지 않는 키. 컬럼 길이 191은 MySQL utf8mb4 인덱스 한도(767바이트) 때문.

## NewStart 갈무리 = 지식 항목 회원 feed (V1012 확장)

`newstart_knowledge_items`를 그대로 읽는 **노출 레이어**(설계 §6). 테이블·게시판 구조를 새로 만들지 않고, 회원이 글을 쓰는 공간도 아니다(쓰기 endpoint 없음).

- 갈무리 자격 = `status=ACTIVE` **AND** 오늘이 `effective_from`~`effective_to` 구간 **AND** `source_type`이 community 계보. RAG(`JipijigiResearchService`)가 ACTIVE만 검색하는 안전선과 같은 기준이라, 화면에 보이는 것과 AI가 인용하는 근거가 같은 집합에서 나온다. REVIEW/DRAFT는 운영자 검토함, 만료 항목은 [공식·과거] 재분류 전까지 feed에서 빠진다.
- **source 교정(2026-09-29)**: 갈무리는 Wiki 목록이 아니다. product 정의상 [AI가 하루 단위로 커뮤니티 유용 정보를 추려 정리한 digest]이고, Wiki(`OFFICIAL_CURRENT`/`OFFICIAL_PAST`/`AUDIT`/`EBOOK`/`DERIVED_RULE`/`OPERATOR_KNOWLEDGE`)는 RAG의 사실 확인·링크·중복 제거에 쓰이는 보조 KB일 뿐이다. 그래서 `NewStartGalmuriService.FEED_SOURCE_TYPES = {CASE, CAFE_ARTICLE, CAFE_COMMENT, CHAT_DISCOVERY, REQUEST_DISCOVERY}`를 feed 쿼리(`findFeed`/`findFeedByCategory`)와 상세 양쪽에 강제한다. 상세는 allowlist 밖 ACTIVE 항목도 "갈무리 항목을 찾을 수 없습니다"로 404 — 기존 117건 Wiki 항목은 배포 후 갈무리 화면에서 사라지지만 RAG·운영자 검토함에는 그대로 남는다(status/data 변경 없음).
- 파이프라인 단계: **PHASE 1(이번 작업)** = 잘못된 Wiki 노출 제거 + 정직한 빈 상태 문구 + source 모델/API 확정. **PHASE 2(후속, 별도 승인)** =매일 AI 수집(채팅·질문요청+운영자 답변·지피지기 Q&A·실제 사례) → PII 제거 → ADMIN preview → 검토 → publish. 자동 게시는 금지하고, 생성된 항목은 `CHAT_DISCOVERY`/`REQUEST_DISCOVERY`/`CASE` source_type로만 들어온다.
- `SourceType`에 `CHAT_DISCOVERY`(회원 공용방 채팅 갈무리)·`REQUEST_DISCOVERY`(질문요청 갈무리) 추가 — 원 출처를 숨기지 않으면서 "사례를 공식 규칙처럼" 취급하지 않도록 분류 가능. RAG에서는 `CASE`와 같은 `INTERNAL_CASE` 등급(= OFFICIAL_RULE로 인용 금지).
- 신뢰 라벨(§4)은 `source_type`에서 서버가 결정: `[공식·현재]`/`[공식·과거]`/`[운영자 실제 경험]`/`[사례 참고]`/`[전자책·운영 정리]`. 설계 3라벨에 두 칸을 더 둔 이유 — 만료 공식 자료를 "사례"로 취급하면 부정확하고, 2차 정리 자료(전자책·도출 규칙)를 "운영자 실제 경험"이라 쓰면 경험 단정이 된다.
- `dedup_key`는 적재 파이프라인의 중복 제거 앵커. 기존 행은 NULL(MySQL UNIQUE는 NULL 중복 허용)이고 신규 적재분부터 기입 — 소급 갱신은 별도 운영 작업.
- 자동 적재(scheduler/Agent)·production 자동 write는 미구현, 별도 승인 (§8). 현재 배선 범위는 읽기 API(`/api/newstart/galmuri`)와 화면(`/newstart/galmuri`)까지.

## NewStart HOME 진입점 (설계 §2)

HOME practical grid는 5개 진입점으로 고정: 금감원 민원·추심 대응(`/newstart/fss-helper`) → A to Z(`/newstart/a-to-z`) → 지피지기 질문(`#ns-ai`) → 질문요청 게시판(`/newstart/questions`) → 갈무리(`/newstart/galmuri`).

- 중복 카드였던 `/newstart/tools/{credit4u,application,status,court}` 4종은 **HOME에서만 제거**했다. 컨트롤러·API는 그대로 두고, A to Z가 각 STEP에서 같은 도우미를 계속 참조하므로(reference audit) 화면 진입점은 줄고 기능은 그대로다. 상태창 `#ns-status-panel`의 Credit4U 재진입 링크도 유지.
- 카드 제거 시 `#ns-debt-home-state`(채무상태 배지)까지 사라지면 Credit4U 복귀 flash 모션이 목적소를 잃는다 — 배지는 practical grid에서 MY DEBT 진입행(`.ns-row`)으로 옮겨 보존. 모션 토큰·reveal 훅 자체는 #431 baseline 그대로다.
- 지피지기는 전용 라우트가 없어 HOME 앵커(`#ns-ai`)가 진입점이며, 실행(질문 전송)은 §7에 따라 API에서 THANKS_MEMBER 강제. 설명·열람은 공개, 카피에는 "승인 회원이 이용합니다"만 표기(버튼 숨김으로 권한을 대신하지 않음).

## NewStart 접속상태 + 내부 쪽지 (V1017)

`newstart_member_presence` + `newstart_direct_messages` — PC 왼쪽 패널·모바일 슬라이드에서 접속 회원 목록과 1:1 내부 쪽지(네이버 카페 쪽지와 무관). GRANT/OAuth/THANKS 판정·RAG·AI 학습과 무관한 별도 기능이다.

- `newstart_member_presence`: PK = `users.user_id`(별도 식별자 없음). `last_seen_at`(heartbeat 최종 시각), `hide_online`(접속상태 숨김), `dm_blocked`(쪽지 수신 거부). 행은 첫 ping 시 생성. 온라인 = `last_seen_at >= now - 5분 AND hide_online=false`. ping은 60초 이내 중복 쓰기를 생략한다.
- `newstart_direct_messages`: `message_id` PK, `sender_user_id`/`receiver_user_id` FK → `users.user_id`(ON DELETE CASCADE), `message` VARCHAR(1000), `is_read` DEFAULT FALSE. 송수신자는 서버 principal·회원 존재 여부로만 결정하고 닉네임 문자열·loginId 저장을 금지 — 표시명은 조회 시 `NewStartMemberProfileService`로 resolve(채팅과 동일 정책). 삭제는 수신자 본인의 받은함 정리용 row 삭제(1:1 단일 복사본이라 발신 측에도 함께 사라진다).
- 수신 거부 상대·본인·없는 회원 전송은 거부, 도배 방지 10건/1분(429). 목록·상대는 로그인 회원에게만 노출(비로그인 401) — 숨김 회원은 목록에서 제외.

## NewStart 감사회원 1:1 비공개 상담 (V1019)

감사회원과 운영자 사이의 개인 상담 스레드. 카카오톡 감사회원 상담방(공개 가능한 질문·경험 나눔)과 명확히 분리하고, 개인 채무정보·개인 상담은 이 NewStart 안에서만 오간다(설계 §1·§6). 기존 내부 쪽지(`newstart_direct_messages`, V1017)는 단발·1:1 단일복사본·회원 상호 DM이라 상담 스레드로 재사용하지 않고 그대로 보존하며, 새 두 테이블에 스레드·상태를 담는다(§9 기존 데이터 보존).

- `newstart_consultations`: `consultation_id` PK(AI), `member_user_id` FK → `users.user_id`(ON DELETE CASCADE), `status`(`NEW|AWAITING_ANSWER|OPERATOR_ANSWERED|MEMBER_FOLLOWUP`), `link_debt`(본인 채무상황을 이 상담에 연결 허용 플래그), `atoz_step` INT NULL(생성 시 질문에서 **결정적 키워드**로 연결한 A to Z 단계 0..13, 신호 없으면 NULL — AI 판단·단계 창작 없음), `member_last_seen_message_id`/`operator_last_seen_message_id`(읽음 커서), `created_at/updated_at`, `last_message_at`(목록 정렬 시각). 인덱스 `(member_user_id, consultation_id)`, `(status, last_message_at)`.
- `newstart_consultation_messages`: `message_id` PK(AI), `consultation_id` FK(ON DELETE CASCADE), `author_role`(`MEMBER|OPERATOR|AI_RESEARCH`), `content` TEXT, `created_at`. 인덱스 `(consultation_id, message_id)`.
- **HARD GATE(§8)**: 화면 숨김이 아니라 조회 자체에서 강제. 회원 경로는 `findById` + 소유자 비교(`member_user_id == principal.userId()`)로 본인 상담만 읽고, 타인 것은 `AccessDeniedException`(403)/없으면 404. 발신 주체는 서버 principal에서만 결정하고 요청값으로 userId·authorRole을 받지 않는다. 운영자 경로는 `SecurityConfig` `/api/admin/**` `hasRole('ADMIN')` + 서비스 `requireAdmin` 이중 확인(직접 호출 방어). 운영자 상담 접근 권한은 ADMIN뿐(별도 상담 역할·권한 없음).
- **AI는 회원에게 자동 답변하지 않는다(§5)**: `AI_RESEARCH` 메시지는 회원 스레드 조회에서 원천 제외(`MessageAuthorRole.visibleToMember()`=false, 리포지토리 `In(MEMBER,OPERATOR)` 필터)하고, `[지피지기에게 조사시키기]`는 상담 상태·`last_message_at`을 건드리지 않는다. 회원에게 전달되는 유일한 경로는 `[회원에게 답변]`(OPERATOR 메시지)뿐.
- **조사 익명화(§4)**: `[지피지기에게 조사시키기]`는 회원 최신 질문을 `JipijigiSanitizer.mask(질문, [이름·닉네임·표시별명])`로 마스킹한 뒤(연락처·주민번호·계좌·이메일·닉네임 → 마스킹) `NewStartAiChatService.ask`/`askOfficial`에 넘긴다 — 개인 식별정보를 검색어에 그대로 넣지 않는다. 조사는 지피지기 원칙 순서(전자책·실제 사례→현재 규정 확인)를 그대로 따른다(RAG 답변 순서 반전 금지).
- **채무 최소 노출(§1·§8)**: `link_debt=true`일 때만 운영자 상세에 `NewStartMemberDebtStatusService.findMine` 결과를 붙이고, 원본을 복사하지 않는다. 로그에 상담 본문·채무 원본을 남기지 않는다. 표시 닉네임은 `NewStartMemberProfileService`로 조회 시 resolve(닉네임·loginId·이메일 저장 금지).
- **상태 전이(§2, 결정적·AI 없음)**: 회원 첫 질문→NEW. 운영자가 열면→AWAITING_ANSWER. 운영자 답변→OPERATOR_ANSWERED. 답변 뒤 회원 추가 질문→MEMBER_FOLLOWUP. 회원 목록/배지는 아직 못 본 OPERATOR 답변 수(`member_last_seen_message_id` 커서 기준)로 "새 답변 N건" 표시.
- 관련 화면: 회원 `/newstart/consultations`(공개 셸 + `window.refreshAccountArea` 인증, 감사회원만 API 통과), 운영자 `/admin/newstart/consultations`(ROLE_ADMIN). 홈 `ns-service-consult` 카드 + `newstart-consult-unread.js` 배지.

### academy_inquiries ✅ 학원 상담신청 접수 (V1086)
공개 홈페이지 '상담 신청'으로 들어온 문의. `inquiry_id` PK, `academy_id` FK(ON DELETE CASCADE, 학원별 격리 키), `name`/`phone`/`message`(NULL 허용 — 향후 개인정보 삭제 요청 시 행을 지우지 않고 값만 비우는 익명화용), `status`(NEW|IN_PROGRESS|DONE), `consent_version`/`consented_at`(개인정보 수집·이용 동의 증빙), `retention_until`(접수일+365일), `anonymized_at`, `handled_by_user_id`/`handled_at`, 감사 컬럼. 인덱스: `(academy_id,status,created_at)`, `retention_until`. 엔티티 `AcademyInquiry`. 조회·변경은 항상 academy_id 조건으로만 한다.

### academy_working_copy ✅ BuildIt 통합 화면 작업본 (V1060)

공개 홈페이지(`academies.intro`, `academies.page_settings`)와 분리된 **편집용 복사본**. 대화 수정은 여기에만 쓰이고, 공개본은 게시(`POST /api/tutor/academy/working-copy/publish`)에서만 바뀐다. 설계: [BUILDIT_UNIFIED_CHAT_UI_DESIGN.md](BUILDIT_UNIFIED_CHAT_UI_DESIGN.md).

**academy_working_copy**: `working_copy_id` PK, `academy_id` FK(UNIQUE, ON DELETE CASCADE), `revision`(@Version, 낙관적 잠금), `intro`, `page_settings_json`(AcademyPageSettings JSON, 키 순서 고정), `base_fingerprint`(작업본이 기준으로 삼은 공개 내용의 SHA-256 — 게시 시 공개 내용이 그 사이 바뀌었는지 비교), `created_by`/`updated_by`, `created_at`/`updated_at`.

불변식: 작업본 저장·버리기·버전 불러오기는 공개 테이블을 쓰지 않는다. `homepage.renderMode`(시각 편집기 게시 상태)는 작업본이 바꿀 수 없고 항상 공개본 값을 따른다. 시각 편집기 계층은 기존 `academy_visual_editor_draft/published`를 그대로 쓴다(중복 저장 없음). 기존 데이터 변경·삭제 없음(신규 테이블만).

### academy_assistant_message ✅ BuildIt 통합 화면 대화 기록 (V1061)

학원당 AI 대화 한 줄기. **academy_assistant_message**: `message_id` PK, `academy_id` FK(ON DELETE CASCADE), `role`(USER/ASSISTANT), `kind`(TEXT/RESULT/QUESTION/EDIT/UNDO/PUBLISHED/ADOPTED/RESTORED), `content`, `payload_json`(결과 카드의 revision·프리셋·안내), `created_at`. 인덱스 `(academy_id, message_id)`. 신규 테이블만 추가한다.

**AI 제작 학원 판정(스키마 변경 없음)**: `kind`가 `RESULT`(대화로 최초 생성) 또는 `ADOPTED`(기존 학원을 'AI로 이어서 만들기'로 명시 전환)인 기록이 있는 학원만 AI 제작 학원이다(`AssistantAcademyMode`). `kind`는 VARCHAR(20)이라 `ADOPTED` 추가에 마이그레이션이 필요 없다. 그 밖의 기록(TEXT/EDIT/UNDO/PUBLISHED/RESTORED)만 있는 학원은 기존 방식 학원이며 화면 모드가 바뀌지 않는다.

**디자인 자산 연동(스키마 변경 없음)**: `builderDraft`에 `motionStyle`(`none`/`fade`/`slide`, 미설정=기존 reveal 기본값)과 `designAsset`(마지막으로 적용한 레시피 id) 키를 추가했다. 값 검증은 `AcademyService.validateBuilderDraft`. 자산 목록의 원본은 `src/main/resources/design-assets/catalog.json`(BuildIt2 `3582696` 기준, DB 없음)이다.

**작업본 이미지 예약(S3, V1064)**: `academy_working_copy.staged_media_json TEXT NULL`(JSON `{slot: storageKey}`, 빈 문자열=비우기, NULL=예약 없음)을 추가했다. 새 테이블은 없고 기존 행은 NULL이라 동작이 바뀌지 않는다. 공개 슬롯은 `publish` 트랜잭션에서만 바뀌며, EDIT 메시지 payload에 `mediaUndo`(slot→이전 예약 값, null=예약 없었음)를 남겨 되돌린다. 작업본 `dirty`는 내용 차이 또는 예약이 있으면 true다.

**2-C(S1) 추가 kind (스키마 변경 없음)**: `EDIT`(수정 1회; payload `{revisionBefore, revisionAfter, undo{introChanged,introBefore,draftBefore,visibilityBefore,orderBefore}, changes[]}`), `UNDO`(payload `{undoes:<EDIT message_id>, revision}`), `PUBLISHED`(payload `{revisionAfter}`). 되돌리기 스택 = EDIT push, UNDO가 `undoes` 항목 pop, PUBLISHED는 스택을 비운다. 현재 작업본 revision이 마지막 기록의 revision과 다르면 되돌리기를 거부한다.

**최초 게시 규칙**: 코드에 DRAFT→PUBLISHED 전환 경로가 따로 없었다(`createDraft`는 "공개는 별도 발행"이라고만 명시). 이제 `POST /api/tutor/academy/assistant/publish`가 작업본 게시와 `Academy.publishIfDraft()`를 한 트랜잭션으로 처리한다. `visible` 스위치는 건드리지 않는다.

### academy_admin_working_copy / academy_admin_audit ✅ 관리자 홈페이지 관리 (V1062)

**academy_admin_working_copy**: 관리자가 대상 학원에 쓰는 비공개 작업본. 구조는 `academy_working_copy`와 같다(`academy_id` UNIQUE FK ON DELETE CASCADE, `revision`@Version, `intro`, `page_settings_json`, `base_fingerprint`, `created_by`/`updated_by`). 회원 작업본과 **별개 테이블**이라 관리자의 미게시 수정이 회원 화면·회원의 게시에 섞이지 않는다.

**academy_admin_audit**: 관리자 작업 감사 기록(추가 전용). `audit_id` PK, `actor_user_id`/`actor_login_id`, `academy_id`(FK 없음 — 학원이 삭제돼도 기록 보존), `owner_user_id`, `action`(ACCESS/SAVE/PUBLISH/RESTORE/DISCARD), `working_copy_revision`, `published`, `summary`, `details_json`(변경 항목 전/후, 값 길이 제한; URL·사업자 정보 같은 설정은 필드 이름만), `created_at`. 인덱스 `(academy_id, audit_id)`, `(actor_user_id, audit_id)`. 회원 API로 노출하지 않는다.

**V1063 (추가 전용 ALTER)**: `academy_admin_working_copy`에 `base_intro TEXT NULL`, `base_page_settings_json MEDIUMTEXT NULL` — 작업본을 만든 시점의 공개 내용(필드 단위 병합의 기준). 컬럼이 NULL인 행(V1062로 만들어진 작업본)은 기준을 알 수 없으므로 병합 시 공개 값을 우선하고 다른 항목은 충돌로 알린다.

**강사진(`builderDraft.teachersJson`, `teachersSectionTitle`)**: 스키마 변경 없이 기존 `page_settings.builderDraft` 문자열 키로 저장한다(계약·제한은 API.md '강사진' 절). 작업본·게시·버전·감사·충돌 보호는 키 단위로 기존 구조를 그대로 탄다.

**링크 목록(`builderDraft.linkListJson`, 2026-12-12)**: 스키마 변경 없이 `page_settings.builderDraft` 문자열 키(JSON 객체)로 저장한다(계약·제한은 API.md '링크 목록' 절). 섹션 `sec-linklist`는 `sec-hero` 바로 뒤이며 값이 없으면 렌더되지 않는다.

불변식: 관리자 수정·미리보기·복원·되돌리기는 공개 테이블(`academies`)을 쓰지 않는다. 공개본은 `POST /api/admin/academies/{id}/builder/publish`에서만 바뀌며, 그때 직전 공개 내용이 `academy_page_versions`에 보관된다. 감사 기록과 변경은 한 트랜잭션이다.

### academy_visual_editor_proposal / academy_visual_editor_agent_token ✅ 시각 편집기 AI 제안 (V1058)

> 시각 편집기(`academy_visual_editor_draft`/`_published`)와 같은 격리 원칙: 기존 테이블 변경 없음, `academies` FK(CASCADE)뿐. 제안은 승인 전까지 초안·게시본·`page_settings`에 어떤 영향도 주지 않는다.
> 설계: [BUILDIT_AI_AGENT_PROPOSAL_FINAL_DESIGN.md](BUILDIT_AI_AGENT_PROPOSAL_FINAL_DESIGN.md)

**academy_visual_editor_proposal**: `proposal_id` PK, `academy_id` FK, `version`(@Version), `status`(PENDING/APPLIED/REJECTED/EXPIRED/STALE), `base_revision`, `summary`(≤500), `changes_json`(검증된 changes[]), `created_by_kind`(AGENT/AI), `created_by_ref`, `expires_at`(생성+14일), `applied_revision`/`applied_by`/`applied_at`, `decided_at`, `stale_reason`, `created_at`/`updated_at`. 인덱스 `(academy_id, status, created_at)`. 모든 조회는 `academy_id` 조건 필수(Repository에 id만으로 조회하는 사용 금지 — `ProposalRepositoryAccessTest`).

**academy_visual_editor_agent_token**: `token_id` PK, `academy_id` FK, `token_hash` CHAR(64) UNIQUE(SHA-256), `label`, `scopes`(`ve:read,ve:propose`), `created_by`, `expires_at`(90일), `last_used_at`, `revoked_at`. 평문은 저장하지 않는다. 학원당 활성 5개 제한.

상태 전이: PENDING→APPLIED(저장 트랜잭션 안, `appliedRevision`은 DB revision), PENDING→REJECTED, PENDING→EXPIRED(조회 시 정리), PENDING→STALE(저장된 초안에 대상 요소가 없을 때만). 종결 상태는 재전이 불가.


## academy_easy_business_links (V1072)

Academy와 Easy 사업체의 권한 연결표다. `link_id` PK, `academy_id` FK → `academies`, `business_id` FK → `easy_businesses`, `(academy_id, business_id)` UNIQUE, 감사시각을 저장한다. 양쪽 FK는 삭제 시 연결 row만 CASCADE한다. 기존 Easy 사업체는 연결 row가 없어도 ADMIN API에서 그대로 동작한다. TUTOR 접근은 활성·공개 Academy의 소유자이고 활성 EasyBusiness 연결 row가 있을 때만 허용한다.
- V1221(2026-12-12): 교습소(business 1)와 연결된 학원에 출판사 장부(business 2)를 연결하는 데이터 행 하나를 넣는다(대상이 없거나 이미 있으면 무변경).


## F2R 출결부 — easy_classes / easy_class_members / easy_attendance_events (V1106)

AcademyCraft 반별 출결부 기능을 F2R 장부 안으로 옮긴 모델이다. ADMIN 전용, 학생은 기존 `easy_students`(장부 학생 원장)를 그대로 쓴다.

- `easy_classes`: `class_id` PK, `business_id` FK → `easy_businesses`, `name`(60), `teacher_name`, `description`, `weekdays`(`MON,WED`), `start_time`/`end_time`(TIME), `room`, `capacity`(NULL=제한 없음), `status` ACTIVE/ENDED, `ended_at`. **삭제 없음** — 종료하면 배정이 모두 해제(CLASS_ENDED)되고 출결은 남는다.
- `easy_class_members`: `member_id` PK, `class_id` FK, `student_id` FK, `assigned_on`, `released_on`(NULL=배정 중), `release_reason` REMOVED/MOVED/CLASS_ENDED. 해제해도 행을 지우지 않는다. 같은 반 중복 배정·정원 초과·퇴원(WITHDRAWN) 학생 배정은 서비스가 거절한다.
- `easy_attendance_events`: `event_id` PK, `business_id` FK, `class_id` FK NULL(진행표처럼 반 없이 들어온 기록), `student_id` FK, `occurred_on`(DATE), `occurred_at`(DATETIME, KST 그대로), `event_type` CHECK_IN/CHECK_OUT/ABSENT/LATE/EARLY_LEAVE, `note`, `source` MANUAL/ROSTER_IMPORT, `source_key` UNIQUE(가져오기 중복 방지, `ROSTER:{business}:{year}:{student}:{date}`), `corrects_event_id` FK self, `correction_reason`, `superseded`. **삭제 없음** — 정정은 사유 필수, 새 행을 만들고 이전 행은 `superseded=TRUE`로 남긴다. 현재 상태 조회는 `superseded=FALSE`만 쓴다. 예외: AI 코디네이터 대화창 취소(기록 뒤 10분 안)는 새 행 없이 `superseded=TRUE`만 남기고, 사유는 `coord_job_events`에 둔다.
- **학생부 (V1124, 2026-11-19, 관리자 전용)** — 수정·삭제 가능(사용자 결정). 채점은 F2R 서버가 하지 않는다: 원장이 채점 전에 문제지·정답지·학생 답안 사진을 올리면(PENDING) 휴대폰 Claude가 MCP로 사진을 받아 채점하고 결과를 바로 저장한다(GRADED). 이미 채점된 답지를 대화에 올려 기록하는 경로도 있다.
  - `easy_lesson_records`: `lesson_record_id` PK, `business_id` FK, `student_id` FK, `class_id` FK NULL, `lesson_date` DATE, `lesson_range`(수업 범위), `homework_check` DONE/PARTIAL/NOT_DONE/NULL(지난 숙제 확인), `homework_done_note`(해 온 숙제·과제), `next_homework`(낸 숙제), `teacher_note`, `source` WEB/MCP. 삭제하면 연결된 채점 기록은 남기고 연결(`lesson_record_id`)만 NULL.
  - `easy_grading_records`: `grading_id` PK, `business_id` FK, `student_id` FK, `lesson_record_id` FK NULL, `graded_on` DATE, `subject_area`(분야), `material`(교재·범위), `total_count`·`correct_count`(맞은 수 ≤ 전체), `wrong_items` TEXT JSON `[{no, topic, reason}]`(오답 기록, 200개까지), `feedback`, `status` PENDING(사진만, 채점 전)/GRADED/TIMEOUT·NOT_TAKEN(디지털 모의고사 정리로만 씀 — 아래 「채점 기록 정리」), `source` WEB/MCP/APP. 오답 기록 화면은 `topic`(없으면 분야)별 틀린 횟수를 모은다.
  - `coord_grading_events` (V1147): `event_key` CHAR(64) PK는 사업체·학생·출처 MCP·시험 식별자(없으면 수업 날짜)의 SHA-256입니다. `grading_id`는 `easy_grading_records`를 참조하는 UNIQUE FK이며 채점 삭제 시 같이 삭제됩니다. 한 트랜잭션에서 키를 선점하고 채점 ID를 연결합니다. 기존 MCP 기록은 학생·사업체·날짜별 최초 ID에 연결합니다.
  - 교재 답안지(V1281, JdbcTemplate `TextbookKeys`): `easy_textbooks`(`textbook_id` PK, `business_id` FK, `title`, `title_key` 띄어쓰기·대소문자를 없앤 제목, 사업체·`title_key` 유일, `created_by`), `easy_textbook_keys`(`key_id` PK, `textbook_id` FK CASCADE, `unit`, `unit_key`, 교재·`unit_key` 유일, `answers` JSON `[{no, answer}]`, `updated_by`), `easy_textbook_students`(`textbook_id`·`student_id` PK, 둘 다 FK CASCADE — 그 학생이 쓰는 교재). 책 내용과 사진은 저장하지 않는다. 채점 기록과 잇지 않아 답안지를 지워도(물리 삭제) 채점은 남는다. 교재 채점의 시험 식별자(`examRef`)는 `TB:{key_id}:{채점일}:{문항 번호 묶음 해시}`라서 같은 날 다른 쪽은 따로 저장되고 같은 쪽은 한 번만 저장된다.
  - `easy_grading_photos`: `photo_id` PK, `grading_id` FK, `kind` QUESTION(문제지)/ANSWER_KEY(정답지)/STUDENT(학생 답안)/GRADED(채점된 답지), `storage_key`(FileStorage 로컬/S3), `content_type`(항상 image/jpeg), `size_bytes`. 받는 형식 JPEG·PNG·WebP(앞 바이트로 판별)·10MB 이하·채점 1건당 10장 → `ImageSanitizer`로 긴 변 1600px JPEG 재인코딩(위치 등 메타데이터 제거) 후 저장. 채점 기록을 지우면 사진 행을 지우고 파일은 커밋 뒤 삭제.
  - `easy_student_weakness_notes`: `note_id` PK, `business_id` FK, `student_id` FK, `summary`(3000자), `topics` TEXT JSON `[{topic, level HIGH/MEDIUM/LOW, evidence}]`, `source` WEB/MCP. 쌓아 두고 최신 것이 현재 약점 정리(학생부에 최신 + 이전 9건). 삭제 가능.
- 출결부(반+날짜)는 그날 배정돼 있던 학생과, 그 반 기록 + 반 없는 기록을 보여 준다. 월별(반+연월)은 날짜별 구분과 구분별 횟수다.
- 학생명단(시간표) 진행표 가져오기: 진행표에 이름이 있는 날 = CHECK_IN, 그날 수업 수는 메모, **오늘 이후(예정) 날짜는 넣지 않는다.** 미리보기 해시가 달라지면 적용을 거절한다. 이름→학생 연결은 관리자가 고르고(기존 연결/새로 등록/건너뛰기), 새 학생은 `memo="{연도} 진행표에서 등록"`으로 만들어 다시 적용해도 중복 생성하지 않는다. 실명은 서버 안에서만 쓴다.
- AcademyCraft 게이트웨이(`/academycraft/**`)는 그대로 두며, 두 출결 데이터는 서로 연결·동기화하지 않는다.

## 재원생 앱(디지털 모의고사) — student_app_codes / student_exam_assignments / student_exam_results / student_exam_viewers (V1126, 2026-11-21)

홈페이지 개편 지시서 6번. 재원생이 휴대폰에 학생용 앱(PWA, `/student`, manifest `manifest-student.json` — 원장 앱·디지털 모의고사와 따로)을 설치하고 원장이 발급한 접속 코드로만 들어온다. 이름·연락처는 받지 않는다. 사용자 결정(2026-11-21): 코드 재발급·폐기 가능 / 학생이 그만두어도 응시 기록은 남김 / '새 응시 기록'은 원장과 원장이 지정한 사람만.

- `student_app_codes`: `code_id` PK, `business_id` FK, `student_id` FK(easy_students), `code_hash` CHAR(64) UNIQUE(SHA-256, 원문 저장 안 함), `code_tail`(끝 2글자 표시용), `status` ACTIVE/REPLACED/REVOKED, `issued_by`, `issued_at`, `revoked_at`, `last_used_at`. 학생마다 ACTIVE 하나(재발급하면 이전 코드는 REPLACED이며 이전 링크·로그인이 새 코드로 이어진다. 폐기하면 모두 REVOKED로 막힌다, V1264). 코드 8글자(0·O·1·I 제외). 로그인은 재원 중(ENROLLED) 학생만. 삭제 없음.
- `student_exam_assignments`: `assignment_id` PK, `business_id`, `student_id`, `exam_code`(tp_exams PUBLISHED — kind NAESIN·TOEIC·PRACTICE·VOCAB·SAT, 2026-11-24 전에는 NAESIN만; 2026-12-12부터 예비고1 모의고사 1~7부 `PREHIGH-…`도 — 처음 배정할 때 그 회차만 `tp_exams.kind='PREHIGH'`·`tp_questions`로 옮겨 적는다; 2026-12-24부터 학원이 만든 예상문제 `PACK-{packId에서 「-」를 뺀 32자}`도 — 확정할 때 `study_packs` 한 벌을 `tp_exams.kind='STUDYPACK'`·`tp_questions`(`task_type` PACK_MC5 영어 / PACK_MC5_TEX 수식 있는 과목, `section`=과목)로 옮겨 적는다; 스키마 변경 없음), `assigned_by`, `assigned_at`, `removed_at`(빼기 = 표시만). UNIQUE(business_id, student_id, exam_code) — 다시 넣으면 removed_at을 비운다. 2026-12-11부터 원장 배정 화면·코디 `f2r_exam_assign`에서 반/학생 묶음으로 TestPrep 세트(TOEIC·PRACTICE·VOCAB·SAT)를 고르면 학생마다 이 표에 한 줄씩 넣는다(기간 없음, 스키마 변경 없음). 디지털 모의고사(NAESIN)는 `tp_exam_assignments` 버전 배정을 쓴다.
- `student_exam_results`: `result_id` PK, `business_id`, `student_id`, `attempt_id` UNIQUE FK(tp_attempts), `grading_id` FK NULL(easy_grading_records, ON DELETE SET NULL), `exam_code`, `exam_title`, `attempt_no`(같은 회차 몇 번째 응시), `started_at`, `submitted_at`, `duration_sec`, `score`/`max_score`(배점 합), `total_count`, `correct_count`, `wrong_items` TEXT JSON `[{no, topic, reason}]`(topic = 해설의 '어법 포인트' 또는 첫 줄 유형, reason = 내 답·정답), `checked_by`/`checked_at`(NULL이면 '새 응시 기록'), `created_at`. 제출하면 바로 만들어지고 지우는 기능은 없다(퇴원 후에도 남음).
- `student_exam_results` 예비고1 기록 (V1224, 2026-12-12 원장 승인 「예비고1 응시를 새 응시 기록에」): `attempt_id`를 NULL 허용으로 바꾸고(예비고1 응시는 `tp_attempts`가 없다 — 브라우저 세션 응시), `attempt_key` VARCHAR(64) NULL UNIQUE(예비고1 세션 응시 UUID — 같은 응시는 한 줄), `answer_sheet` MEDIUMTEXT NULL(JSON `[{section READING/WORD/GRAMMAR/VOCAB, number, chosen(0=무응답), answer}]`, 시험지 순서)을 더했다. 예비고1 줄은 `attempt_id` NULL·`attempt_key`·`answer_sheet`가 있고 `exam_code` = `prehigh:p{부}:r{회}`(3부 `prehigh:p3:{exam}`), `grading_id` NULL(학생부 채점 기록은 만들지 않는다). 해설은 `answer_sheet` + 현재 문항 자료로 다시 만든다. 학원 연결 = `enrolled_signup_approvals.used_by`가 로그인 회원이고 `used_at`이 있으며 재원생 ENROLLED·사업체 active(가장 최근 연결 하나). 틀린 문항 점검(`student_exam_item_checks`)의 `question_id`는 시험지 순서 번호 1..N이다. 기존 시험 줄(`attempt_id` 있음)은 그대로다.
- `student_exam_viewers`: `viewer_id` PK, `business_id`, `user_id` FK(users, TUTOR·ADMIN만 지정), `granted_by`, `granted_at`, `revoked_at`(해제 = 표시만). UNIQUE(business_id, user_id).
- `student_exam_item_checks` (V1212, 2026-12-11 원장 요청 「틀린 문항을 누르면 강사와 학생 함께 점검」): `check_id` PK, `result_id` FK(student_exam_results), `question_id`(tp_questions 또는 버전 스냅숏 문항 id), `order_no`(화면 문항 번호), `reason` MISTAKE(실수)/CONCEPT(개념)/TIME(시간 부족)/BLANK(무응답)/OTHER(기타) NULL, `memo` VARCHAR(300) NULL, `done_by`/`done_at`(점검 완료, NULL이면 점검 중), `updated_by`, `created_at`, `updated_at`. UNIQUE(result_id, question_id). 틀린 문항(정답 키가 있는 자동 채점 문항 중 맞지 않은 것, 무응답 포함)에만 만든다. 무응답 문항은 처음 저장할 때 이유를 BLANK로 채운다. 틀린 문항을 모두 점검 완료하면 `student_exam_results.checked_at`을 채운다(기존 점검 표시). 지우는 기능 없음. 학생은 자기 응시의 줄만 읽는다.
- 응시 기록의 읽기 파생 값(DB 변경 없음, `ResultView`): `unansweredCount`(틀린 문항 이유가 「내 답 없음」으로 시작 = 무응답), `timedOut`(`tp_attempts.deadline_at` + 30초 뒤 제출 — 학생부 `TIMEOUT`과 같은 규칙), `timeLimitSec`(마감 − 시작), `reviewDone`/`reviewTotal`(점검 완료 수/틀린 문항 수). 화면은 맞은 0·모두 무응답이면 점수 대신 「미응시 / 시간 초과」(제때 냈으면 「미응시(답 없음)」), 시간 초과면 걸린 시간 대신 「시간 초과(제한 N분 지나 제출)」로 보인다. 저장된 `duration_sec`·`score`는 바꾸지 않는다.
- `tp_ai_scores`(V1302, JDBC 전용·엔티티 없음): 토플 말하기·쓰기 답안 하나에 채점 하나. (`attempt_id`, `question_id`) PK, `status` PENDING/DONE/FAILED, `score` 0~5(AP 에세이 `AP_LANG_*`는 0~6, 서술형 `AP_*_FRQ`는 0~항목 수) NULL, `heard_text`(녹음을 받아쓴 글. 서버 안 오픈소스 모델 `LocalSpeech`가 적으며 녹음은 밖으로 보내지 않는다. 모델은 처음 한 번 내려받아 `testprep.speech.dir`(기본 임시 폴더)에 둔다), `feedback_json`(why·good·fix·next), `tries`(최대 3), `created_at`·`updated_at`. 응시가 지워지면 함께 지워진다. 녹음과 답 원본은 `tp_attempt_answers`에만 있다.
- 응시 자체는 기존 `tp_attempts`/`tp_attempt_answers`를 쓴다. 앱 학생의 `tp_attempts.user_id`는 **-student_id**(회원 번호와 겹치지 않는 음수, FK 없음).
- 시간이 지난 개인 회차 배정 응시(버전 없음, 2026-12-11, 스키마 변경 없음): 마감(`deadline_at`) + 30초 뒤 다시 열리거나 제출되면 저장된 답이 있을 때 `submitted_at = deadline_at`으로 채점·기록하고(걸린 시간 = 제한 시간), 답이 없으면 `tp_attempts.status = ABANDONED`(채점·`student_exam_results` 없음)로 끝낸다. 학생은 같은 시험을 새 응시로 시작한다. 버전 배정 응시·이미 만들어진 기록은 그대로다.
- 내신 그림 열람 예외(스키마 변경 없음): `student_exam_viewers`의 해제 안 된 지정자는 그 학원 `student_exam_results.exam_code` 시험의 `tp_questions`(prompt·body_text·choices_json·explanation)가 쓰는 `/naesin/…` 그림만 받는다.
- 학생부 연동: 제출할 때 `easy_grading_records`에 `source='APP'`, `subject_area='디지털 모의고사'`, `material='{시험 제목} · N번째 응시'`, `graded_on`=제출일, 정답 수·오답·피드백(점수·걸린 시간)으로 한 줄 넣는다. 오답 기록(`wrongTopics`)은 종이 시험 채점과 합쳐 유형별로 모인다. 정답 키가 없는 문항(녹음·서술형, `auto_score=false` 또는 정답 없음)은 전체·맞은 수·틀린 문항에 넣지 않고 피드백에 「채점 대상 아님 N문항」으로만 적는다(2026-12-11).
  - 학생부 읽기 파생 상태(DB `status`는 GRADED 그대로, 마이그레이션 없음): APP 기록 중 응시 마감(`tp_attempts.deadline_at`) + 30초 뒤에 제출된 것은 `TIMEOUT`(시간 초과), 정답 있는 문항을 하나도 풀지 않은 것(맞은 0, 틀린 문항 이유가 모두 「내 답 없음」)은 `NOT_TAKEN`(미응시)으로 보이고 `totalCount`·`correctCount`·`wrongItems`를 비워 점수·오답 집계에서 뺀다. 예전 기록의 「… · 정답 없음」 틀린 문항도 읽을 때 빼고 전체 수에서 덜어 낸다.
  - **채점 기록 정리 (V1208·V1213, 2026-12-11, 원장 승인)** — MCP `f2r_grading_cleanup` 초안(건수만) → 대화 동의 → `f2r_confirm`으로 예전 저장값을 위 읽기 판정과 같게 고친다(`CoordGradingCleanup`, coord_jobs.kind `GRADING_CLEANUP`). 범위: 그 학원의 `source='APP'`·`status='GRADED'` 채점 기록과 연결된 `student_exam_results`만. 한 트랜잭션.
    - 시간 초과·미응시: `easy_grading_records.status`를 `TIMEOUT`/`NOT_TAKEN`으로 바꾸고 `total_count`·`correct_count`를 NULL, `wrong_items`를 `[]`로(피드백은 그대로). 평균·오답 집계(`status='GRADED'`만 셈)에서 빠진다. 학생부 읽기 판정은 그대로 두며 정리 뒤에도 같은 모양으로 보인다.
    - 정답 없는 문항(이유가 「정답 없음」으로 끝남): `wrong_items`에서 빼고 `total_count`에서 그 수만큼 덜어 낸다. 연결된 `student_exam_results`도 `total_count`·`wrong_items`를 같게 고친다(`correct_count`·`score`·`max_score`는 그대로 — 정답 없는 문항은 원래 맞은 수·득점에 들어가지 않았다). 응시 기록에는 상태 칸이 없어 시간 초과·미응시 표시는 채점 기록에만 남는다.
    - 약점 정리는 고치지 않는다. 확인 결과 `weaknessStudentIds`(바뀐 기록이 있고 약점 정리가 있는 학생 ID)를 받아 AI가 `f2r_student_book` → `f2r_weakness_save`로 다시 정리한다.
    - 다시 실행하면 0건(`NOTHING_TO_CLEAN`).
  - `grading_cleanup_backups` (V1208): `backup_id` PK, `batch_id`(확인 한 번의 묶음 UUID = coord_jobs.result_json.batchId), `business_id`, `target_table` easy_grading_records/student_exam_results, `row_id`, `status`(채점 기록만), `total_count`, `correct_count`, `wrong_items` MEDIUMTEXT, `after_hash` CHAR(64) NULL(V1213), `created_at`. 고치기 전 값과 고친 뒤 값의 지문을 남기고 지우지 않는다.
    - `after_hash` = 정리 직후 값의 SHA-256(hex): JSON 배열 `[status, total_count, correct_count, wrong_items]`를 공백 없이 쓴 문자열(응시 기록은 status=null). MySQL로는 `SHA2(CONCAT('[',IFNULL(JSON_QUOTE(status),'null'),',',IFNULL(total_count,'null'),',',IFNULL(correct_count,'null'),',',IFNULL(JSON_QUOTE(wrong_items),'null'),']'),256)`과 같다(utf8mb4 연결). V1213 전 백업은 NULL.
    - 되돌리기: 확인 뒤 10분 안에는 관리자가 `f2r_undo`. **줄마다 지금 값의 지문이 `after_hash`와 같을 때만** 백업 값으로 돌린다 — 정리 뒤 선생님이 고친 기록은 덮어쓰지 않는다. `after_hash`가 NULL인 예전 백업은 안전한지 알 수 없어 돌리지 않는다. 결과 `undoCounts {restored, skippedChanged, skippedOldBackup}`와 건너뛴 수를 쓴 문구를 돌려준다(지워진 줄·다른 학원 줄도 skippedChanged).
    - 10분 뒤에는 운영자가 아래 SQL로(`?` = batch_id). 같은 조건(지금 값 지문 = `after_hash`)을 걸어 선생님이 고친 줄은 건드리지 않는다:
      `UPDATE easy_grading_records g JOIN grading_cleanup_backups b ON b.target_table='easy_grading_records' AND b.row_id=g.grading_id AND b.business_id=g.business_id SET g.status=b.status, g.total_count=b.total_count, g.correct_count=b.correct_count, g.wrong_items=b.wrong_items WHERE b.batch_id=? AND b.after_hash=SHA2(CONCAT('[',IFNULL(JSON_QUOTE(g.status),'null'),',',IFNULL(g.total_count,'null'),',',IFNULL(g.correct_count,'null'),',',IFNULL(JSON_QUOTE(g.wrong_items),'null'),']'),256);`
      `UPDATE student_exam_results r JOIN grading_cleanup_backups b ON b.target_table='student_exam_results' AND b.row_id=r.result_id AND b.business_id=r.business_id SET r.total_count=b.total_count, r.correct_count=b.correct_count, r.wrong_items=b.wrong_items WHERE b.batch_id=? AND b.after_hash=SHA2(CONCAT('[null,',IFNULL(r.total_count,'null'),',',IFNULL(r.correct_count,'null'),',',IFNULL(JSON_QUOTE(r.wrong_items),'null'),']'),256);`

## 학원 전용 코디(학생용 파일럿) — student_codi_* (V1202, 2026-12-26 파일럿)

재원생이 초대 링크(`/s/{code}`)로 들어오면 `/student`(학생 앱)가 첫 화면이다. 학생 식별은 접속 코드(`student_app_codes`)로만 정하며, 학생 API는 학생·사업체 번호를 받지 않는다. 학원 학생부(`EasyLessonRecordService.studentBook`)에서는 학생 본인의 수업 범위·다음 숙제·약점만 읽는다(원장 메모·출결·다른 학생 없음). 대화 원문과 사진은 서버에 저장하지 않는다.

- `student_codi_profiles`: `profile_id` PK, `business_id`, `student_id`, `anon_id` VARCHAR(16) UNIQUE(리포트·사용 기록용 익명 ID, 학생이 기록을 지우면 새로 바뀜), `nickname`(학생이 정한 별명, 표시 허락용), `credit_ok`(「○○ 학생 제안으로 만들었어요」에 별명 표시 허락), `beta_ok`, `promo_ok`(홍보용 성과 요약 포함 허락), `consent_kind` SELF/GUARDIAN/ACADEMY_PAPER(만 14세 미만은 보호자 확인 또는 원장이 서면 동의 확인), `consent_at`, `exam_title`·`exam_date`(학생이 입력한 다음 시험), `created_at`, `first_use_at`, `feature_flags` VARCHAR(200)(V1254 학생별 기능 스위치: 원장이 켜고 끈 기능 중 기본값과 다른 것만 `+KEY,-KEY`로, NULL이면 모두 기본값. 키는 `StudentCodiFeatures.SWITCHES`: STUDY 비슷한 문제·오답노트, ADMISSIONS 입시상담·입시 뉴스). UNIQUE(business_id, student_id).
- `student_codi_events`: 익명 사용 기록 원본. `anon_id`, `grade`, `feature`(정해진 기능 이름만), `channel` BUTTON/PHOTO/TYPED/VOICE, `outcome` OK/FAIL/ABANDON, `latency_ms`, 토큰 수, `cost_milliwon`, `created_at`. 대화 원문·사진 없음. 저절로 지우지 않고 계속 쌓는다(원장 확정 2026-12-29). 학생이 「내 기록 지우기」로 직접 삭제 가능.
- `student_codi_usage_weekly`: 주(월요일)·기능별 집계(uses·fails·abandons·응답 시간 합·비용 합). PK(business_id, week_start, feature). 원본을 지워도 남는다(학생 식별 정보 없음).
- `student_codi_usage_monthly`(V1232): 학원·월(한국 시간 1일) 추정 AI 비용 합 `cost_milliwon_total`. PK(business_id, month_start). 월 비용 상한(`buildit.student-codi.monthly-cost-cap-krw`, 기본 130,000원)에 닿으면 학생 AI 질문을 모델 호출 전 429로 막는다. 비용이 있는 기록에서만 더하고, 학생이 원본을 지워도 줄지 않는다. 자동 삭제 없음. JdbcTemplate로만 쓰므로 Entity 없음(다른 student_codi_* 집계 표와 같음).
- `student_codi_contributions`: 코디 함께 만들기 — `kind` FEEDBACK/SUGGESTION/ISSUE/REQUEST(대화에서 감지한 요구 분류 이름만), `summary`(전화번호·메일 가림, 1,000자, V1307), `rating` ±1, `status` NEW/ADOPTED/REFLECTED/DECLINED, `feature_key`, `release_ref`(PR·릴리스 번호), `reflected_on`. 학년·익명 ID로만.
- `student_codi_push`(V1263): 숙제 알림을 켠 휴대폰. `push_id` PK, `business_id`, `student_id`, `endpoint`(브라우저 회사 알림 서버 주소), `endpoint_hash` UNIQUE, `homework_hash`(마지막으로 알린 숙제, 내용은 없음), `reminded_on`(수업 전날 알림을 보낸 날), `exam_told_at`(V1268, 마지막으로 알린 학원 예상문제의 배정 시각), `created_at`. 없어진 주소(404·410)는 지운다.
- `student_codi_push_key`(V1263): 알림 서명 열쇠 1줄. `key_id`=1, `public_key`, `private_key_enc`(학생 초대 암호화 열쇠로 암호화).
- `teacher_app_push`의 새 기능 소식 칸(V1276): `news_id`(마지막으로 알린 소식), `news_shown_at`(그 글을 알림에 보여 준 시각).
- `teacher_app_push`(V1273): 학생 글 알림을 켠 선생님 휴대폰. `push_id` PK, `user_id`, `business_id`, `endpoint`, `endpoint_hash`, `created_at`. (`endpoint_hash`, `business_id`) UNIQUE. 내용은 두지 않고, 없어진 주소(404·410)는 지운다.
- `student_codi_messages`(V1271): 학원(원장용 앱)과 학생이 주고받은 글. `message_id` PK, `business_id`, `student_id`(FK 없음), `from_academy`, `body`(1000자), `created_at`, `read_at`(받는 쪽이 연 시각), `notified_at`(학생 휴대폰에 알린 시각), V1272 `task_kind`(알린 일: HOMEWORK, 다음 수업에 물어볼 막힌 문제 STUCK), `task_ref_id`(HOMEWORK = 숙제를 낸 `lesson_record_id`), `task_result`(학원이 확인한 DONE·PARTIAL). 확인하면 `easy_lesson_records`에 숙제 확인을 적고, 글을 지워도 그 기록은 남는다. 보낸 쪽만 지우며 물리 삭제한다. V1275 `by_codi`: 코디가 쓴 글(`from_academy`=1, `notified_at`은 쓴 시각).
- `student_codi_votes`: 주간 개선 후보 투표. PK(business_id, week_start, anon_id, candidate_key) — 학생당 후보별 1표.

## 회원 포인트 — point_* (V1280, 2026-12-25)

1포인트 = 1원. 원장 확정: 변형 문제(해설 포함 1문항 150원)·회원 코디 대화(무료 10번 뒤 10포인트, 센 모델 50포인트, 비슷한 문제 만들기 늘 100포인트)·우리 학교 예상문제(40문항 6,000, 80문항 10,000)에 쓴다. 주간지·EBS 영어 해설지·워크북은 포인트 없이 무료. 엔티티 없이 `PointService`가 SQL로 다룬다.

- `point_entries`: 장부. `entry_id` PK, `user_id`(V1283부터 FK 없음 — 탈퇴해도 장부는 남는다), `kind` CHARGE/REWARD/USE/REFUND, `amount`(들어오면 +, 나가면 −), `ref_key` UNIQUE(같은 일이 두 번 기록되지 않게 함), `memo`, `created_by`, `created_at`(UTC). Create-only이고 잔액은 장부를 차례로 읽어 센, 기한이 남은 포인트다(`PointLots`, 원장 확정 2026-12-27): CHARGE 1년, REWARD 한 달, 기한이 가까운 것부터 쓴다. 기한은 저장하지 않으며 2026-12-28 전에 받은 것은 그날부터 센다. 되돌린 포인트는 원래 포인트로 돌아가고 적어도 한 달은 쓸 수 있다. 쓰기·환불은 회원 행을 잠근 뒤 잔액을 센다.
  - `ref_key`: `CHARGE:{신청}` · `USE:{회원}:{상품}` · `REFUND:{요청 UUID}` · `REFUND-LATE:{요청 UUID}`(1년 지난 충전 포인트) · `REWARD:2026:{학교}:{학년}:{과목}:{시험}` · `INVITE:{가입한 회원}` · `SIGNUP:{회원}`
  - 환불할 수 있는 포인트 = 1년이 지나지 않은 충전 포인트의 남은 만큼(전액). 1년이 지나면 충전한 날부터 5년 안에 90%(한 번에 5만 원 넘게 충전한 것은 95%). 받은 포인트(REWARD)는 돈으로 돌려주지 않는다.
- `point_charges`: 충전 신청. `status` WAITING/CARD(카드 결제 중)/DONE/CANCELING(카드 취소 확인 중, 포인트는 먼저 뺌)/CANCELED. `refund_contact`(일부 쓴 카드 충전의 환불 부탁 연락처, 처리하면 NULL, V1339). 카드는 승인되면 저절로 DONE. 본인은 WAITING일 때 취소, 관리자가 입금을 확인하면 DONE. `guardian_ok`(만 19세 이상 또는 보호자 동의, V1283).
- `point_exams`: 회원이 올린 2026년 고1·고2 시험지(국어·영어·수학·통합사회·통합과학). 관리자가 확인하면 과목당 1,500포인트. 같은 학교·학년·과목·시험은 한 번만(`ref_key`). `status` WAITING/DONE/REJECTED, `reply`(받지 않은 까닭).
- `point_exam_files`: 그 파일(사진·PDF, 10MB, 10개까지). `sha256`으로 이미 받은 파일을 거른다. 관리자만 연다.
- `point_products`: 포인트로 받는 자료 PDF. `price`는 관리자가 정하고 비우면 문항 수 × 150. V1284부터 `audience`(STUDENT 학생용 / TEACHER 원장·강사용), `kind`, `grade`(7~12), `subject`, `book`, `unit`, `preview`(첫 쪽 JPEG), `answer`(따로 주는 정답 PDF). V1296부터 `hwpx`(원장·강사용에만 붙이는 한글 파일, 문제와 정답·해설이 함께 든다). `visible`이 꺼지면 목록에서 사라지지만 이미 받은 회원은 계속 내려받는다. 삭제 없음.
- 가입 선물(원장 확정 2026-12-30): 회원이 직접 가입하면 저장되는 순간 1,500포인트(REWARD, 한 달). 가입하는 자리에서 `User.joined()`를 붙이면 `PointService.rewardSignup`이 받는다. 전부터 있던 회원과 관리자가 만든 계정에는 주지 않는다. 추천으로 가입하면 추천한 회원도 아래처럼 함께 받는다.
- 친구 추천: 새 표 없이 `codi_invite_codes`·`codi_invite_joins`(V1189)를 쓴다. 귀속될 때 `CodiInviteService.grantReward`가 추천한 회원에게 역할과 상관없이 1,500포인트를 준다. 원장·강사가 추천한 사람이 나중에 같은 학원에 연결되면 연결하는 쪽이 `PointService.cancelInviteReward(추천한 사람, 가입한 사람)`를 불러 그 추천으로 받은 포인트에서 아직 쓰지 않은 만큼만 한 번 거둔다(가입 선물·다른 추천은 그대로)(`INVITE-CANCEL:` 열쇠, 충전한 돈은 그대로). 학생 앱 초대(음수 번호)는 회원 계정이 없어 쌓이지 않는다.

## 회원 앱 실증 숫자 — codi_member_events (V1297, 2026-12-27)

| 열 | 뜻 |
|---|---|
| event_id | PK |
| user_id | 회원(STUDENT만 남김). 탈퇴하면 함께 지운다 |
| kind | `OPEN` 앱 첫 화면 / `ANSWER_FAIL` 답이 막힘 / `SMS_OPEN` 문자로 보내기 누름 / `FSS_`·`FUND_` + `START` 신청 화면 엶, `SUBMIT` 승인하고 마지막 단추 누름, `DONE` 접수 화면 확인 / `RATE_VIEW` 감면율 예측 봄 |
| created_at | 한국 시간 |

글·빚 내용은 담지 않는다. 엔티티 없이 `CodiMemberNumbers`가 JDBC로 쓴다(`codi_member_uses`와 같음).

## 날마다 굳히는 실증 기록 — pilot_daily_numbers (V1334, 2026-12-29)

| 열 | 뜻 |
|---|---|
| day, scope | PK. 한국 날짜와 앱(`MEMBER` 소상공인 앱 / `STUDENT:{사업체}` 재원생 앱) |
| numbers | 그날 합계 JSON. 이름·글 내용·사람을 알아볼 값은 없다 |
| saved_at | 굳힌 시각(한국 시간) |

`PilotRecord`가 매시 5분에 어제까지 빠진 날을 채운다(2026-12-23부터). Create-only: 회원이 대화를 지우거나 탈퇴해도, 원본 보관 기간이 지나도 고치거나 지우지 않는다. 엔티티 없이 JDBC로 쓴다.

## 회원이 남긴 감면율 — member_rate_results (V1306, 2026-12-28)

회원이 스스로 남긴 새출발기금 감면율과 그때 적은 조건(만원 단위 빚·소득·재산, 가족 수, 취약계층, 지역, 신청한 달, 나이대 `age` 20~70(V1308, 예전 줄은 비어 있음)). `kind`는 FINAL 확정안 / TEMP 임시안. 누가 남겼는지는 담지 않고, `entry_key`(휴대폰이 만든 UUID, UNIQUE)를 가진 휴대폰만 고치거나 지운다(물리 삭제). 회원 번호가 없어 탈퇴해도 남는다. 엔티티 없이 `MemberRateResults`가 JDBC로 쓴다.

## 소상공인 앱 AI 스위치 — codi_member_ai_switch (V1311, 2026-12-28)

한 줄(`id=1`): `opens_at` 여는 시각(UTC, 지나면 저절로 열림, 비어 있으면 닫힘. 처음 값은 한국 시간 2026-12-29 오후 7시), `updated_by` 바꾼 운영자, `updated_at`. 엔티티 없이 `CodiMemberAi`가 JDBC로 쓴다.

## 회원 앱에서 코디가 해 준 일 — codi_member_uses (V1286, 2026-12-26)

| 열 | 뜻 |
|---|---|
| use_id | PK |
| user_id | 회원. 탈퇴하면 함께 지운다 |
| kind | `DEBT_PHOTO` 채무 사진 정리 / `FSS_TEXT` 금감원 민원 글 |
| created_at | 한국 시간 |

하루 무료 횟수는 이 표와 오늘 받은 답(`codi_agent_turns`)을 합쳐 센다. 내용은 저장하지 않는다. 0시 초기화는 따로 하지 않고 오늘 것만 센다. 무료 뒤의 값은 `point_entries`에 `CODI-APP:{요청}`으로 쓴다.
## 학생 초대와 학원 연결 — academy_join_codes · academy_student_links (V1288, 2026-12-26)

- `academy_join_codes`: 학원마다 하나인 학생 초대 링크. `business_id` PK·FK, `code` UNIQUE(여러 학생이 함께 쓰므로 원문 저장. 이 링크만으로는 아무 기록도 볼 수 없고 신청만 된다).
- `academy_student_links`: 회원 학생과 학원의 연결. `link_id` PK, `business_id`·`user_id` FK, `student_id?`(원장이 받은 뒤 그 학원 학생부의 학생), `status` REQUESTED → ACTIVE → ENDED, `requested_at`·`joined_at`·`ended_at`. 회원 자리(`member_students`)는 그대로 남아 연결 전 대화는 학원 학생부로 옮기지 않는다. 학원에서 그만둔 학생으로 바꾸면 연결도 풀린 것으로 본다.

## 선생님 초대와 권한 — academy_staff (V1285, 2026-12-26)

- `academy_staff`: 원장이 초대한 선생님. `staff_id` PK, `business_id` FK, `user_id?` FK CASCADE(받기 전 NULL), `name`(원장이 적은 이름), `token_hash` UNIQUE(링크 원문은 저장하지 않음), `status` INVITED → ACTIVE → ENDED, `can_attendance`·`can_tuition`(처음에 꺼짐), `invited_by`, `invited_at`·`joined_at`·`ended_at`(한국 시간). 끊어도 줄은 남고 권한은 꺼진다.
- 장부 권한 칸은 없다(원장만, 원장 확정). `EasyTutorAccessService`는 원장 권한 그대로이고, 출결·수납·학생과 이야기만 `AcademyStaff`로 확인한다.

## 영어 지문 해설 — study_passages (V1290, 2026-12-26)

- F2R이 만든 해설서 내용(문장별 해석·흐름·어법·출제 포인트·어휘·확인 문제)을 지문 하나에 한 줄로 둔다. 학생 코디(`passage_guide`)가 답의 근거로 찾는다.
- `book`(학생이 고르는 시험·책 이름), `source`+`item_no`(유일), `title`, `passage`(지문 문장으로 찾기), `body`(JSON 원본).
- 지문이 들어 있어 저장소에는 두지 않고 관리자 연결의 표(`POST /mcp/csat-bank/passages`)로만 넣는다. JdbcTemplate으로 읽고 쓰며 Entity는 두지 않는다.

## 회원용 학생 앱 — member_students / member_codi_uses / school_orders / school_order_files (V1283, 2026-12-25)

- 회원 학생은 비활성 사업체 `F2R_MEMBER`의 `easy_students`(status MEMBER) 한 줄로 재원생 앱 화면을 그대로 쓴다. 비활성이라 학원 명단·출결·장부에 나오지 않는다.
- `member_students`: 회원과 그 학생 줄의 연결. 탈퇴하면 접속 코드를 폐기하고 이름을 「탈퇴 회원」으로 바꾼다. 돌려줄 충전 금액이 남아 있으면 먼저 환불해야 탈퇴할 수 있다.
- `member_codi_uses`: 코디 대화 사용. `week_start`(월요일, 한국 시간)와 `paid`(무료 0, 포인트 1). 하루 무료 횟수는 `created_at`(UTC)으로 센다. 대화 내용은 저장하지 않는다.
- `school_orders`: 우리 학교 예상문제 의뢰. 학교·학년·과목·시험·범위·팁·문항 수·포인트, `status` PAID → SENT 또는 REFUNDED. 의뢰할 때 포인트를 빼고, 돌려주면 전부 되돌린다. 삭제 없음.
- `school_order_files`: `kind` EXAM(기출)·NOTE(필기)·QUESTION(문제지)·ANSWER(해설지). 학생에게는 보낸 뒤 결과 파일만, 올린 자료는 본인과 관리자만.

## 학교별 내신 1단계 — 시험 버전·반별 배정 (V1152·V1153·V1155)

- `tp_exam_versions`: `version_id` PK, `exam_id` FK, 시험별 증가하는 `version_no`, `content_hash` SHA-256, `snapshot_json`, `created_at`. JSON은 문항 ID·순서·발문·지문·고정 보기 ID·정답·배점·해설과 F2R 문항 그림의 바이트를 고정한다. 제작 공장 두 게시 경로와 관리자의 원본 문항 수정 API에서 저장한다. 이미 게시된 시험 및 DB 마이그레이션으로 반영된 문항 수정은 다음 배정 초안 시 원본을 비교해 기록한다. 같은 내용이면 최신 버전을 재사용한다.
- `tp_exam_version_questions`: 원본 문항 ID를 참조한다. 배정을 만들기 전부터 기존 답안 FK가 쓸 원본 ID를 보존한다. 원본 문항 내용은 갱신할 수 있고 기존 버전은 보존한다.
- `tp_exam_assignments`: `assignment_id` PK, `version_id` FK, `business_id` FK, `class_id` FK(NULL이면 학생 묶음), `cohort_name`, 시작·마감(웹에서 미설정 가능)·작성자·작성 시각. `tp_exam_assignment_students(assignment_id, student_id)`는 확정한 명단. V1153의 `removed_at`은 배정 철회, `hidden_at`은 제출 후 목록에서 숨기기이며 원본 응시는 보존한다. 원장의 학원↔사업체 연결을 검증한다.
- V1155의 `web_request_id`·`web_request_hash`는 웹 확정 요청의 UUID와 내용 해시다. 사업체 행을 잠근 뒤 요청을 확인하고 UNIQUE(`business_id, created_by, web_request_id`)로 재전송을 막는다. 기존 배정과 코디 확정의 두 값은 NULL이다.
- `tp_attempts`의 nullable `assignment_id`, `exam_version_id`, `teacher_score`: 버전 배정 응시는 학생의 명단 행을 잠그고 생성하므로 중복 시작에도 한 응시를 유지한다. 기존 응시는 세 값이 NULL이다. `tp_attempt_answers`는 기존 문항·응시를 참조하며 버전 응시의 객관식 답안은 보기 ID를 담는다. 제출 때 응시를 잠가 중복 채점을 막는다. `deadline_at`은 응시 시작 시 시험 제한 시각과 배정 마감 중 이른 시각이며, 이 시각부터 답안 저장을 거절한다. 30초 제출 유예 동안에는 마감 전 저장한 답안으로 채점한다. 유예가 끝난 미제출 응시는 학생 조회 또는 배정 현황 조회가 응시 행을 잠그고 같은 버전으로 자동 채점한다. 자동 제출 시각은 마감 시각으로 기록하며 채점 결과는 반별 집계에 포함한다.
- `tp_attempt_score_changes`: `change_id` PK, `attempt_id` FK, 이전·새 총점, 변경자·시각(KST), 이유. 이력과 현재 총점 정정을 한 트랜잭션에 기록한다. 객관식 원 채점 결과는 보존한다.
- `tp_attempt_question_marks`: V1153 문항별 교사 채점 변경 이력. 응시·문항 FK, 이전·새 배점(서술형 미채점이면 NULL), 담당자·시각·이유를 저장한다. 최신 이력을 반영한 점수와 정답률을 배정 현황에 표시한다.


## 학생별 등원 요일 수정 — easy_student_weekday_schedules (V1110)

`business_id` + `student_id` UNIQUE, 각각 기존 사업체·학생 FK. `schedule_id` PK, `weekdays`(nullable VARCHAR40), `version`(@Version), 공통 생성·수정 시각/사용자. `weekdays=NULL`은 기존 자료 기준, 빈 문자열은 정기 등원 요일 미정, 그 외 월~일 순서 코드(`MON,WED`). 직접 수정(MANUAL) → 최근 4주 등원(ATTENDANCE) → 반 요일(CLASS) 순으로 학생 요약·요일별 명단·MCP 집계에 반영한다. 원본 진행표·기존 출결·반 배정은 변경하지 않는다. 되돌리기는 행 삭제 없이 `weekdays=NULL`로 저장한다. revision 불일치·동시 생성은 409이며 다른 창의 수정값을 덮지 않는다.

## easy_agent_sessions / easy_agent_messages / easy_agent_actions (V1073)

Easy 대화형 Agent의 홈페이지 채팅과 분리된 전용 감사 모델이다.

- `easy_agent_sessions`: `business_id`와 `owner_user_id`로 대화 소유권을 고정한다.
- `easy_agent_messages`: USER/ASSISTANT 원문과 서버가 생성한 결과·제안 payload를 순서대로 보존한다.
- `easy_agent_actions`: 계정 변경(`SELECT_ACCOUNT`)과 import 확정(`CONFIRM_IMPORT`) 제안을 보존한다. 상태는 `PROPOSED → APPLIED|REJECTED|STALE|EXPIRED|FAILED` 단방향이다.
- 승인 시 row/batch를 사업체 범위에서 다시 찾고 제안 당시 account/status 및 READY/미분개 조건을 재검증한다. 변경되거나 만료된 제안은 적용하지 않는다.
- LLM 출력은 권한, 금액, 거래일, 원본 데이터의 source of truth가 아니며 서버 allowlist 의도와 기존 Easy 서비스 호출에만 사용한다.


## 입시자료 전체 승격 제외 규칙 (admissions activate-all)

입시 공식자료·학과·전형·일정의 학년도 전체 ACTIVE 승격(`AdmissionsActivationService.activateAll`)에는 자료 단위 제외 규칙이 있다.

- 제외 키는 공식자료의 `file_key`(= 적재 시드의 `document_key`)다. 제외된 자료는 상태가 DRAFT/REVIEW여도 승격되지 않고 그대로 남는다.
- 제외는 출처를 따라 전파된다: 제외 자료를 `source`로 삼는 학과·전형·일정도 함께 승격에서 제외된다. 출처가 없는 행은 제외 근거가 없어 승격 대상에 남는다.
- 제외는 승격 단계에서 원천 적용한다. "전체 승격 후 특정 자료만 비활성화"하는 방식은 쓰지 않는다(승인 이력·검색 근거 일관성 때문).
- 제외 건수는 자료 수와 하위 행 수를 구분해 결과·응답·감사 로그에 남긴다. 제외를 지정하지 않으면 기존 정책(해당 학년도 전체 ACTIVE)이 그대로 적용된다.
- 대표 용도: 공식 원본이 확보되지 않은 미러본 자료(예: 중앙대 수시 `doc_cau_2027_susi`)를 검증 완료 전까지 ACTIVE로 올리지 않는 것.

## 입시 지식 항목 생성·임베딩 파이프라인 (admissions_knowledge_items / admissions_knowledge_embeddings)

적재된 구조화 입시 자료를 상담 검색(RAG)의 근거로 연결하는 변환·색인 계층이다. 새 테이블은 만들지 않고 기존 `admissions_knowledge_items`·`admissions_knowledge_embeddings`를 그대로 쓴다.

- **항목 생성** (`AdmissionsKnowledgeBuildService.buildAll`): 전형(`admissions_types`)·일정(`admissions_schedules`)행 1건 → 지식 항목 1건. 제목은 "{대학명} {학년도}학년도 {전형명}", 일정은 "… 일정: {제목}", 자료는 "… 공식자료: {제목}" 형식. 본문 첫 줄은 제목, 이어서 전형 details(모집인원·지원자격·전형방법·수능최저)·일정 원문(note)·자료 메타(발행처·발행일·원문 URL)를 싣고, 출처가 있으면 "근거 자료: {자료 제목}" 줄로 provenance를 남긴다. `source_class=OFFICIAL`, `role=FACT`, `source` FK는 출처 공식자료, `source_url`은 그 원문 URL.
- **멱등·버전**: `dedup_key`가 자연키다 — `type:{university_id}:{academic_year}:{admission_type_id}`, `schedule:{university_id}:{academic_year}:{schedule_id}`, `material:{material_id}`. 재실행 시 본문이 같으면 건드리지 않고, 다르면 제목·본문·분류·태그·출처만 갱신하고 `version`을 1 올린다. **승격 상태(status)는 갱신 대상이 아니다** — 이미 ACTIVE인 항목이 DRAFT로 되돌아가지 않는다.
- **상태 전이**: 생성 항목은 DRAFT로 시작한다. ACTIVE 승격은 기존 경로(지식 검수 API·전체 승격)만 사용하며 이 파이프라인은 자동 승격을 하지 않는다. 학년도는 2027=확정(`year_confirmed=true`), 2028=계획(false)으로 구분해 검색 STEP1/STEP2가 섞지 않는다. 전형명에 캠퍼스 표기(예: `[세종캠퍼스]`)가 있으면 태그에 보존한다.
- **임베딩 쓰기** (`AdmissionsEmbeddingService`): 제목+본문을 임베딩 서비스(`app.admissions.embedding.service-url`, 모델 `embeddinggemma-2`, 768차원)로 보내고, L2 정규화한 벡터를 float32 little-endian 바이트로 `admissions_knowledge_embeddings`에 저장한다. `(knowledge_id, model_version)` 기준 upsert — 재색인해도 행이 중복되지 않고 모델 버전이 바뀌면 새 세대가 쌓인다. 모드는 MISSING(ACTIVE 중 임베딩 없는 항목만)·ALL·ITEM(단건). 실패(비활성·무응답·차원 불일치·항목 없음)는 항목별 사유로 반환하며 성공으로 위장하지 않는다.
- **인덱스 반영**: 저장이 끝나면 `AdmissionsVectorIndex.reload()`로 인메모리 인덱스를 다시 읽는다. reload는 트랜잭션 커밋 이후에 실행한다 — 커밋 전에 읽으면 방금 저장한 행의 `knowledge_id`(insertable=false 컬럼)가 비어 인덱스에서 누락되기 때문이다. 인덱스가 비어 있으면 검색은 기존처럼 LIKE로 폴백한다.

- **시드로 넣는 지식 항목**(2026-11): 원본 행이 없는 항목은 시드에서 바로 넣는다. `youtube:{id}`(sourceClass=YOUTUBE, 유튜브 해석)와 `official:{id}`(sourceClass=OFFICIAL, role=FACT, 교육부·평가원·대교협 등 공식 기관의 제도 발표 정리 — 예: 2028 내신 5등급제·통합형 수능·전국 모집 규모). official 항목은 `source`(공식자료 행)가 없고 `source_url`로 원문을 가리킨다. 2027은 `year_confirmed=true`, 2028은 false. 두 종류 모두 DRAFT로 들어가고 같은 학년도 전체 승격(activate-all) 때 함께 ACTIVE가 된다. 스키마 변경은 없다(컬럼 그대로, dedup_key 값만 추가).

> 정정(v3.3 수정 PR): 공식자료(material)는 지식 항목으로 변환하지 않는다. 항목은 근거 전형·일정 행이 ACTIVE일 때만 검색 대상이며, 검색은 대학·캠퍼스·수시/정시·학년도 필터 후 키워드/벡터 관련성 하한을 통과한 항목만 근거로 반환한다.

## 지난해 입시결과 (admissions_prior_results, V1099)

대학 입학처가 공식 게시한 **2026학년도(지난해) 입시결과**(경쟁률·충원·등록자 성적)를 대학·전형·모집단위별로 보관한다. 상담에서 경쟁률·입결·충원·등급컷을 물을 때 근거로 쓴다.

- **출처 규칙**: 각 대학 입학처의 공식 "입시결과" 파일(PDF/HWP/XLSX/HTML)만. 대학어디가(adiga.kr)·수능 사이트는 자동 수집하지 않고 링크·메타만 남긴다. 사설 배치표·학원·커뮤니티 수치는 넣지 않는다. 수집은 buildit-admissions(`scripts/ipsi_fetch.py` RobotsGate 통과)에서 하고, 결과는 시드 최상위 `prior_results`로 들어온다.
- **행 모양**: 한 행 = (대학, 결과학년도, 트랙 `SUSI|JEONGSI|OTHER`, 군, 전형명, 모집단위명, 지표명). `OTHER`는 원문에 수시·정시 구분이 없는 학교(예: 한국예술종합학교 — 대교협 수시·정시 체계 밖 자체 입시)다. 상담·탐색에서 "수시·정시 구분 없음"으로 표시하고 수시·정시 어느 질문·필터에서도 빼지 않는다. 컬럼은 VARCHAR(10) 그대로(마이그레이션 없음). 지난해 모집단위명이 `학과 / 세부모집`(예: 한예종 "연기과 / 연기(여)")이면 앞의 학과 부분이 2027 학과명과 정확히 같을 때 같은 학과로 본다(상담 검색 학과 매칭·탐색 상세 조회). 연결명(linked_department_name)이 있는 행은 연결명이 우선.
  - 기본 행(`metric_label=''`): `recruit_count`·`applicant_count`·`competition_rate`·`extra_admitted_count`만 담는다(원문에 없으면 NULL, 추정·역산 금지).
  - 지표 행: `metric_label`(대학 원문 지표명 그대로, 예 "최종등록자 교과등급 70%컷")·`metric_unit`(GRADE/PERCENTILE/SCORE/OTHER)·`metric_value`·`raw_value_text`(원문 셀 문자열). 서로 다른 지표를 합치거나 환산하지 않는다.
  - `extra_admitted_count`는 **충원 인원**일 때만 채운다. 원문이 "마지막 예비번호(충원합격순위·추합 번호)"만 주면 인원 칸은 NULL로 두고 그 값을 원문 이름의 지표 행(OTHER)으로 남긴다.
- **학년도 두 개**: `academic_year`=상담 학년도(2027, 승격 단위), `result_year`=결과 학년도(2026). 전형·모집단위명은 원문 그대로 저장하고, 2027 이름과 정확히 같을 때만 `linked_type_name`·`linked_department_name`에 적는다.
- **올해 원서접수 경쟁률**: `result_year`가 `academic_year`와 같은 행(예: 2027 상담 자료로 들어온 2027학년도 수시 최종 경쟁률)은 지난해 결과가 아니라 **올해 원서접수 최종 경쟁률**로 다룬다(2026-11). 상담 근거 제목은 `○○대학교 2027학년도(올해 원서접수) 수시 경쟁률: 전형 모집단위`, 답변 첫머리 안내는 "아래 경쟁률은 2027학년도(올해) 원서접수 최종 경쟁률이며, 합격·등록 결과가 아닙니다.", 출처 종류는 "공식 경쟁률 (올해 원서접수)". 같은 전형·모집단위라도 결과 학년도가 다르면 근거를 따로 만든다. 질문이 한 학년도만 가리키면("작년·지난해·전년도·2026" 또는 "올해·금년·2027") 다른 학년도 근거를 빼고(남는 근거가 없으면 그대로 둔다), 두 학년도를 함께 쓴 답변은 "아래에는 2027학년도(올해) 원서접수 최종 경쟁률(합격·등록 결과 아님)과 2026학년도(지난해) 결과가 함께 있습니다…" 안내 하나만 붙인다.
- **출처 종류(2026-11-13)**: 입학처 원문이 아닌 행은 원문 주소 도메인(uwayapply.com·jinhakapply.com·adiga.kr)이나 기관명 괄호 표기(유웨이·진학어플라이·대학어디가·사설/학원/배치표·언론/신문 등)로 출처 종류를 정한다(`AdmissionsFactSearchService.priorSourceLabel`, 스키마 변경 없음). 상담 근거 제목 끝에 `〔출처: 유웨이 경쟁률 서비스〕`처럼 붙이고, 출처 종류 이름은 "경쟁률 (올해 원서접수, 유웨이 경쟁률 서비스)"·"입시결과 (지난해, 대학어디가)"처럼 쓰며, 답변에서 대학 입학처 공식 자료라고 부르지 않는다. 사설 추정치를 쓰면 답변 첫머리에 "대학이 공개한 결과가 아니라 사설 기관의 추정치" 안내를 붙인다.
- **자연키·멱등**: `natural_key`=SHA-256(결과학년도|트랙|군|전형|모집단위|지표명), `UNIQUE(university_id, natural_key)`. 재적재 시 같은 키는 새 행을 만들지 않고, 값·출처가 바뀐 행만 갱신해 DRAFT로 되돌린다(같으면 승인 상태 유지).
- **출처 연결**: `source_id`→`admissions_official_materials`(시드 `ipsi_documents`의 "…2026학년도 수시/정시 입시결과" 문서, document_key `doc_{대학키}_2026_{susi|jeongsi}_result`, applicable_academic_year 2027). `source_url`(원문 파일 주소)·`institution_name`·`published_at`·`evidence_pages`도 행에 남긴다.
- **상태**: DRAFT로 들어오고 activate-all(2027)이 공식자료와 함께 ACTIVE로 올린다(자료 제외 키 규칙 동일 적용). 상담 검색은 행과 출처 자료가 모두 ACTIVE일 때만 쓴다.
- **지식 항목**: 만들지 않는다(2026-11 개정). 상담은 입시결과 질문일 때 행에서 직접 근거를 만들고, 일반 RAG 검색에는 섞지 않는다(올해 질문에 지난해 숫자가 섞이지 않게). 이전에 만든 `prior:` 항목은 재색인 대상·검색 인덱스에서 제외된다.
- **대량 처리**: 승격은 입시결과 행을 엔티티로 읽지 않고 한 문장(bulk update)으로 바꾸고, 적재 중복 판정은 시드에 나온 대학의 행만 읽는다(187개교면 수십만 행).
- **CRUD 범위**: 생성·갱신은 시드 적재로만, 삭제 API 없음(Create/Update-only). 잘못된 행은 원본 수집본을 고쳐 재적재하면 갱신되고 DRAFT로 돌아간다. 시드에서 빠진 행을 자동 보관하는 규칙은 아직 없다(향후 authoritative 규칙 확장 시 추가).

## 정시 수능 환산 계산식 (admissions_jeongsi_formulas, V1100)

대학 정시 모집요강의 **수능 반영 방법**(반영비율·활용지표·영어/한국사 등급표·가산점·소수점 처리)을 계산식과 등급표로 옮겨 둔다. 학생 성적을 넣으면 그 대학 기준 수능 환산점수를 계산한다. 합격 판정은 하지 않는다.

- **형식**: buildit-admissions `docs/schema/JEONGSI_FORMULA.md`(jeongsi_formula/v1). `expression`은 허용 문법만 쓰는 수식(사칙연산·비교·and/or/not·max/min/sum/top_sum/cond/table/round/trunc), `tables_json`은 등급표(`{"ENG":{"1":100,…,"9":0}}`).
- **계산기**: `JeongsiFormulaEvaluator`(서버). buildit-admissions `scripts/jeongsi_formula.py`와 같은 결과를 내야 하며, 실제 계산식 전부로 만든 일치 검사 자료(`src/test/resources/admissions/jeongsi_formula_conformance.json`)로 확인한다.
- **한 행** = (대학, 학년도, `formula_key`). `type_names`(적용 전형명 JSON 배열, 2027 전형명 그대로)·`department_names`(적용 모집단위명, 비면 전형 전체)·`unit_scope_text`(원문 모집단위 문구)·`csat_points`(원문 수능 만점)·`raw_text`(근거 원문 발췌)·`evidence_pages`·`uncertain_json`(해석이 들어간 부분).
- **확인 필요**: `needs_review_reason`이 있으면 원문에 없는 환산 방법을 정했거나 해석에 따라 점수가 크게 달라지는 계산식이다. 승격은 되지만 계산 API는 점수를 내지 않고 사유만 돌려준다.
- **성적 발표 뒤 값**: 전국 최고 표준점수(`*_STD_MAX`)·대학 변환표준점수(`INQ*_CONV`, `INQ*_CONV_MAX`)는 2027 수능 성적 통지(2026-12-11) 뒤 정해진다. 값이 없으면 계산 API는 점수 대신 `pendingInputs`로 알린다.
- **멱등**: `UNIQUE(university_id, academic_year, formula_key)`. 시드 행 전체의 sha256(`content_hash`)과 출처 자료가 같으면 그대로 두고, 바뀌면 갱신해 DRAFT로 되돌린다. 해석되지 않는 계산식이 있으면 시드 전체를 거절한다(롤백).
- **출처 연결**: `source_id`→`admissions_official_materials`(그 대학의 기존 2027 정시 모집요강 자료, document_key `doc_{대학키}_2027_jeongsi`), `source_url`=계산식 근거 원문 파일 주소(대학 입학처).
- **상태**: DRAFT로 들어오고 activate-all(2027)이 ACTIVE로 올린다(제외 자료 규칙 동일). 계산 API는 ACTIVE만 쓴다. 지식 항목·임베딩은 만들지 않는다.
- **CRUD 범위**: 생성·갱신은 시드 적재로만, 삭제 API 없음(Create/Update-only). 고칠 때는 buildit-admissions 계산식 파일을 고쳐 재적재한다.

## 수시 수능최저학력기준 (admissions_susi_minimums, V1101)

대학 수시 모집요강의 **수능최저학력기준**을 조건식으로 옮겨 둔다. 학생 등급(가채점 포함)을 넣으면 전형·모집단위별 충족 여부를 알려 준다. 합격 여부는 판단하지 않는다.

- **형식**: buildit-admissions `docs/schema/SUSI_MINIMUM.md`(susi_minimum/v1). `condition_expr`는 정시 계산식과 같은 수식 언어(등급 변수·선택 표시만, `low_sum` 등)이고 참이면 충족.
- **한 행** = (대학, 학년도, `rule_key`). `rule_kind`=`RULE`(조건식 있음) 또는 `NO_MINIMUM`(최저 없는 전형 — 원문 근거만, 조건식 없음). `type_names`·`department_names`(JSON 배열, 2027 이름 그대로)·`unit_scope_text`·`required_areas_text`(응시 필수 영역 원문)·`raw_text`·`evidence_pages`·`uncertain_json`·`needs_review_reason`.
- **적용 순서**: 모집단위를 주면, 그 모집단위를 `department_names`로 지정한 규칙이 있는 전형에서는 전형 전체 규칙(`department_names` 비어 있음)을 쓰지 않는다(예: "전체(의예과 제외)" / "의예과"). 모집단위를 모르면 그 대학 규칙을 모두 돌려준다.
- **확인 필요**: `needs_review_reason`이 있으면 판정하지 않고 사유만 돌려준다.
- **멱등·거절·출처·상태·CRUD**: 정시 계산식과 같다(`content_hash`, 해석 안 되는 조건식·알 수 없는 `rule_kind`면 시드 전체 거절, `source_id`=그 대학 2027 수시 모집요강 자료, DRAFT→activate-all→ACTIVE, 시드 적재로만 생성·갱신).

## AI AGENT 제작 스튜디오 · MCP Gateway (V1094, 미배포)

- `studio_projects` / `studio_members`: 1부 프로젝트와 명시적인 VIEWER·EDITOR·APPROVER 권한. ADMIN만 개설·멤버 변경. 회차 1~14, EP01 컷 1~68은 서버 검증 범위이며 실제 각본·컷 파일을 시드하지 않는다.
- `studio_files`: 원본 불변 메타데이터. project+SHA-256 유일성, 기존 FileStorage local/S3 재사용. 공개 storage key·공유 다운로드 URL 없음. `StudioFile` immutable Entity가 스키마를 검증한다.
- `studio_items` / `studio_revisions`: 자료별 head·approved 포인터와 append-only 버전. **자동 승인(원장 지시 2026-12-29)**: REVIEW·READY 버전을 등록하면 같은 트랜잭션에서 `approved_id`가 새 버전으로 옮겨지고 `studio_events`에 `AUTO_APPROVE`가 남는다(사람 승인은 `APPROVE`). WAITING·WORKING·FAILED 버전과 `naesin-*`(검수표 4항목 필요)·`student-roster`·`academy-relocation` 프로젝트는 제외한다. 그 전에 등록된 미승인 자료는 그대로다. `StudioRevision` immutable Entity 및 `StudioService.Revision` 명령 DTO. 프로젝트 행 잠금과 parentId 비교로 경합 차단. SCRIPT/STORYBOARD/CHARACTER/VIDEO/JOB/REVIEW, ORIGINAL/AI_PROPOSAL/USER_EDIT를 구분한다.
- `studio_events`: 업로드·새 버전·승인·반려·권한 변경 감사 이력. 덮어쓰기 API는 없다. 삭제는 V1108의 폐지 자료 2단계 정리(보관 → 14일 뒤 감독 확인 영구 삭제)로만 한다. AI 협업 이벤트 `AI_REVIEW`·`AI_UPLOAD`·`TASK_CREATE`·`TASK_STATUS`를 JSON note로 남긴다.
- `studio_reviews`(V1096): 버전별 검수 보고서. verdict PASS/NEEDS_CHANGES/COMMENT, issues_json, author_type HUMAN/AI_CONNECTOR, ai_client·model_reported(자기 신고값)·mcp_grant_id·실제 user_id, 프로젝트별 idempotency_key+request_sha256(같은 키 다른 내용 409). 승인이 아니며 `approved_id`를 바꾸지 않는다.
- `studio_tasks`(V1096): 작업 ID(item_key)별 수정 작업. assignee CLAUDE/CHATGPT/HUMAN, status OPEN→IN_PROGRESS→DONE/CANCELLED(종료 후 불변), review_id·revision_id·result_revision_id 연결. 상태 변경은 `TASK_STATUS` 이벤트로 이력 보존.
- `studio_revisions.archived_at`·`archived_by`·`archive_reason`·`archive_scope`(V1108): 폐지 자료 1단계 보관(숨김). NULL이면 일반 버전이다. 값이 있으면 목록(`/api/studio/revisions`, catalog `versions=all`)과 `get_asset_versions`에서 빠지고, 승인할 수 없다(409). 보관함에서 되살리면 NULL로 돌아간다. archive_scope는 VERSION(앞선 버전 하나) 또는 ITEM(감독이 지정한 작업 ID 전체, 최신본 포함)이다. ITEM으로 최신본까지 보관하면 head 기준 조회(catalog latest, `list_studio_assets`, 컷 보드, 승인 대기함)에서도 빠진다. `StudioRevision`은 archived_by·archive_reason을 매핑하고, archived_at은 created_at처럼 JDBC로만 다룬다.
- `studio_cleanup_log`(V1108): ARCHIVE·RESTORE·PURGE 실행 기록(append-only). 버전 ID·작업 ID·버전 라벨·fileId·지운 용량(bytes_freed)·후보 사유·감독 확인 메모·실행자(actor_id, ADMIN). 버전 행을 영구 삭제한 뒤에도 남는다. `StudioCleanupLog` immutable Entity. 같은 실행은 `studio_events`에도 `CLEANUP_ARCHIVE`·`CLEANUP_RESTORE`·`CLEANUP_PURGE`로 남는다.
- **폐지 자료 삭제 정책(2026-11-12 감독 지시)**: 보관한 뒤에만 물리 삭제하고, 참조가 있으면 막는다.
  - ① 보관: 감독이 확인한 버전만 숨긴다. 되살릴 수 있다.
  - ② 영구 삭제: 보관한 지 14일이 지난 버전 가운데 감독이 확인한 목록만 지운다. 버전 행과 그 버전의 studio_reviews를 지우고, 다음 버전의 parent_id는 지운 버전의 부모로 다시 잇는다.
  - 파일(studio_files 행과 저장소 객체)은 다른 버전의 file_id가 쓰지 않고, 다른 자료의 content·dialogue·direction에도 fileId가 없을 때만 지운다. 저장소 객체는 DB 커밋 뒤에 지운다.
  - 최신본 보호 예외(감독 결정 2026-11-12): 감독이 지정한 작업 ID는 최신본까지 전체 보관(ITEM)할 수 있다. 다른 차단 사유는 그대로이고, 버전 하나라도 막히면 그 작업 ID는 통째로 제외한다. 같은 작업 ID 안에서의 상호 언급은 참조로 세지 않는다. ITEM 범위의 최신본을 영구 삭제하면 head를 부모로 옮기고, 마지막 버전까지 지우면 `studio_items` 행도 지운다. 자동 승인본은 ITEM 보관을 막지 않으며, 보관할 때 `approved_id`를 비우고 되살리면 최신본에 다시 붙인다(승인 해제·반려된 것은 제외).
  - 자동 차단(보관·삭제 공통): 최신본(head, ITEM 예외 제외), 승인본(자동 승인본은 ITEM 예외 제외, 사람이 승인한 앞 버전은 포인터가 옮겨 가도 계속 막음), 원본(`source-*` 또는 origin ORIGINAL), 진행 중인 JOB(WAITING·WORKING·REVIEW), 현재 기준 자료(`project-memory`, 작업 ID에 PRINCIPLES·CONTI·BLOCKING_MAP·FACE_SHEET·_REF·HANDOFF·PRODUCTION_LOG가 들어간 것), studio_tasks가 참조하는 버전과 그 검수 보고서, 다른 자료 본문이 버전 ID를 적어 둔 버전.
  - 정리 대상에서 빠지는 프로젝트: `naesin-*`, `student-roster`, `academy-relocation`(다른 서비스가 같은 표를 쓰기 때문).
- `mcp_clients`, `mcp_pending`, `mcp_grants`, `mcp_codes`, `mcp_tokens`: 사용자 OAuth 동의, S256 PKCE, 일회용 코드, hash-only opaque token, 15분 access·최대 30일 갱신·refresh 재사용 시 연결 폐기. 사용자 role·자격 증명 stamp를 매 호출 재검사한다. OAuth 행은 제한된 JDBC 명령으로 관리하며 외부 DTO에 비밀값을 넣지 않는다. 고정 공개 클라이언트(마이그레이션으로 넣음): `f2r-codi-agent`(코디 앱, V1180), `f2r-meta-ai`(Muse(Meta AI), callback `https://agent.meta.ai/api/hatch/oauth/callback`, V1215). `mcp_grants.last_used_at`(V1230, TIMESTAMP NULL): 바깥 AI가 이 연결의 access token으로 들어온 마지막 때. `McpOAuth.authenticate` 성공 시 연결마다 1분에 한 번만 고친다(메모리 + SQL 조건, 기록 실패는 연결을 막지 않음). NULL = 아직 안 씀. 기존 연결은 `mcp_audit`의 허용된 도구 호출(연결 끊기 기록 제외) 마지막 때로 채웠다. 「코디 금고 화면 하나」의 「마지막 사용」에 쓴다.
- `codi_worker_connections`(V1209, 2026-12-11 · V1214에서 Claude 토큰 칸 삭제): 「자동 제작 연결」. `user_id` PK·FK users(관리자), `github_token_sealed`(GitHub 호출 토큰, 코디 금고 키 AES-256-GCM 봉투, AAD `worker-connection:{userId}:github` — 원문 저장 없음), `status`(`CONNECTED`/`DISCONNECTED`), `status_reason`(끊긴 이유 한 줄, 값 없음), `test_sent_at`·`test_passed_at`(시험 실행), `updated_at`. 관리자 본인만 저장·교체(같은 행 덮어씀). 삭제 API 없음 — 끊으려면 토큰을 GitHub에서 폐기하면 다음 호출에서 끊김이 된다. **Claude 구독 토큰(`CLAUDE_CODE_OAUTH_TOKEN`)은 F2R이 받거나 저장하지 않는다**(V1214가 예전 `claude_token_sealed`·`secret_synced_at` 칸을 지움). 원장이 작업자 저장소 GitHub secret에 직접 넣는다.
- `codi_worker_legacy_claude_secret`(V1214): 예전에 F2R이 작업자 저장소에 넣었던 Claude 토큰 secret을 한 번 치우기 위한 한 줄(값 없음). `id`(늘 1), `f2r_synced_at`(F2R이 마지막으로 그 secret을 넣은 시각, KST), `state`(`PENDING`/`DELETED`/`OWNER_KEPT`/`ABSENT`/`UNKNOWN`), `note`(원장에게 보일 한 줄), `checked_at`. F2R이 넣은 기록이 없으면 행이 없다. `CodiWorkerLegacySecretCleanup`이 GitHub secret의 `updated_at`이 `f2r_synced_at`+2분 이하일 때만 지우고(그 뒤 바뀌었으면 원장 값이라 그대로), 확인할 수 없으면 지우지 않고 `note`만 남긴다.
- `codi_worker_job_tokens`(V1209): 작업마다 서버가 만드는 작업 열쇠. `token_hash` CHAR(64) PK(SHA-256, 원문 저장 없음), `grant_key` UNIQUE(MCP 감사용 연결 id `w-…`), `job_id`(coord_jobs.job_id 또는 시험 `TEST-…`), `kind`(`PC_TASK`/`LECTURE`/`TEST`), `user_id` FK users(연결 주인), `academy_id`(그 작업 plan_json.academyId), `expires_at`(만든 때 + 3시간, 시험 45분), `revoked_at`(결과 알림·보내기 실패·작업 종료 확인 시 설정, 행 삭제 없음), `created_at`. 그 작업이 대기·승인·처리 중일 때만 유효. MCP Identity 범위는 연결 주인의 일반 OAuth 연결과 같다(따로 좁히지 않음). 설계: [codi/WORKER_WORKFLOW_r1.md](codi/WORKER_WORKFLOW_r1.md).
- `mcp_audit`, `mcp_rate_limits`: 원문/토큰/검색문을 제외한 감사 이력과 DB 기반 호출 상한. 새 RDS·서버·유료 AI/임베딩 API 없음.

설계·실측·실제 연결 미검증 범위: [통합 보고서](ai-agent-studio/REPORT.md). 운영 DB에 이 마이그레이션을 적용하지 않았다. 병합 직전 최신 main과 V번호 충돌을 재확인한다.

## 학생명단 이름 ↔ AcademyCraft 학생 연결 (academy_roster_student_links, V1107)

엔티티 `domain/academyhome/AcademyRosterStudentLink`. 학생명단(시간표) 자료실(Studio 프로젝트 `student-roster`)의 연도별 이름을 선택 학원의 AcademyCraft 학생(`rea_students.id`, 다른 DB)에 원장이 확인해 연결한 기록이다.

| 컬럼 | 의미 |
|---|---|
| `id` | 자동증가 PK |
| `academy_id` | AcademyCraft 학원 ID(게이트웨이 연결 문맥의 `academyId`) |
| `roster_year` | 학생명단 연도 |
| `roster_name` | 명단 이름(NFC·공백 정리, 최대 40자) |
| `link_status` | `LINKED`(학생 연결) / `EXCLUDED`(명단에서 제외) |
| `rea_student_id` | LINKED일 때 AcademyCraft 학생 ID, EXCLUDED면 NULL |
| `confirmed_by`, `confirmed_at` | 확인한 BuildIt 사용자·시각 |

- 유니크 `(academy_id, roster_year, roster_name)` — 같은 이름을 다시 확인하면 덮어쓴다(재처리 중복 없음). 이름만 같은 학생을 자동으로 넣지 않으며, 원장 연결(`ACADEMY_OWNER`) 계정의 명시적 확인만 저장한다.
- 삭제 API 없음(확인 변경은 덮어쓰기). 학생 생성·삭제는 하지 않는다. 학생 등록은 기존 통합 AI 업무 비서 초안 승인 경로만 쓴다.
- 신규 테이블이라 1단계 마이그레이션. 원본 파일·원문·연락처는 저장하지 않는다.

## 통합 AI 업무 비서 (작업 A, 로컬 프로토타입)

`V1094__unified_assistant.sql`과 `domain/unifiedassistant/`의 엔티티를 함께 추가했다.

| 테이블 / 엔티티 | 범위 |
|---|---|
| `unified_assistant_progress` / `AssistantProgress` | `user_id` PK, 역할, 안내 단계 0~5, 완료 여부, 낙관적 `version`. 사용자별 안내 재개 |
| `unified_assistant_drafts` / `AssistantDraft` | UUID PK, 사용자·역할, 학원 또는 사업체, 업무 종류, 입력/미리보기 JSON, 계획 해시·대상 지문, 상태·결과·생성/만료 시각. 최신 30개 조회 |
| `unified_assistant_audit` / `AssistantAudit` | 자동증가 PK, 사용자·초안 ID, 이벤트, 시각. 앱에서 추가·조회만 제공하며 수정/삭제 API 없음 |

기존 학원·학생·반·출결·상담·사업체·거래 테이블의 권한/생성 정책은 그대로다. 학원 데이터는 서명 게이트웨이/기존 업무 API, 거래·증빙은 기존 Easy import와 장부 서비스를 통해 처리한다. 새 감사행에는 이름·연락처·인증키·원본 파일 내용을 넣지 않는다. 상태 전이와 격리 정책은 [작업 A 분석 보고서](unified-ai-assistant/README.md)를 참고한다.

통합 초안 상태는 PENDING/EXECUTING/VERIFIED/REVIEW_REQUIRED/FAILED/UNKNOWN/CANCELLED/EXPIRED/INVALIDATED다. FAILED는 원격 쓰기 요청의 명확한 거절이며, 성공 후 조회 실패는 UNKNOWN으로 보존한다. 대화·파일 분석은 기존 초안 저장소를 사용하고 별도 학생/거래 복제 테이블을 만들지 않는다. 대화 입력 원문은 영속화하지 않으며 새로고침 시 승인 기록만 현재 권한으로 복원한다.

스튜디오 복원은 기존 revision/file 행을 수정하지 않고 새 revision 및 RESTORE 이벤트를 추가한다. 복원한 새 버전은 자동 승인된다. JSON/ZIP 일괄 등록도 원본 sourceFileId/SHA를 보존하고 68개 revision과 BULK_IMPORT 이력을 추가한다. 별도 데이터/권한 테이블을 복제하지 않는다. #854는 V1094, #855는 V1095이며 신규 운영 스키마 적용은 하지 않았다. 관리자 외부 제공 위험 확인은 기존 mcp_audit의 SENSITIVE_ACK로 기록한다.

`unified_assistant_audit`에 `operation`, `academy_id`, `business_id`(모두 nullable)가 추가됐다(V1094는 main·운영에 미적용 상태라 같은 파일에서 수정). 초안 관련 이벤트는 업무 종류와 학원/사업체 범위를 함께 남긴다. 이벤트 `RECOVERED_UNKNOWN`은 중단된 `EXECUTING` 초안을 `UNKNOWN`으로 전환했음을 뜻한다.

### 제작 원본 출처 이관 (#863)

스키마 추가 없이 `studio_files`의 프로젝트/SHA 고유키와 `studio_revisions`의 append-only 구조를 재사용한다. 고정 Git 커밋의 536경로는 경로 해시 기반 `source-09d62dee-*` item으로 각각 보관하며 content에 전체 경로·원본 SHA·bytes·폴더 버전·repository·commit을 기록한다. 316고유 파일을 공유해도 220중복 경로의 출처를 잃지 않는다. `ep01-cut-01`~`68`은 source-r14/source-r5 버전과 원본 러프 파일을 참조한다. `character-approved-*` 5개만 기존 승인 근거를 APPROVE 이벤트로 이관한다. `project-memory` 초기 JOB 버전은 마지막 결정·담당 AI·미해결·다음 작업·PR/SHA·인계 파일 ID를 저장한다. 사용자 편집/결정은 후속 버전으로 보존하며 원본 파일·기존 revision은 갱신하지 않는다.

### 공동 작업 기억과 컷별 검수

새 테이블/마이그레이션 없이 기존 `studio_revisions`의 `project-memory` JOB에 구조화한 작업 기억을 append-only로 저장한다. 입력 expectedRevisionId는 기존 parent/head CAS와 동일하며 이전 버전과 승인본을 수정하지 않는다. 댓글은 `studio_events(action=COMMENT)`의 JSON note에 body/authorType/sharedAi/sourceFileId, actor_id에는 실제 로그인 사용자를 기록한다. 사람이 올린 AI 자료는 HUMAN_SHARED_AI_MATERIAL이고 AI 직접 인증과 구분한다. 댓글 스레드는 동일 project/item_key의 전체 revision을 묶고 각 label을 보존한다. REQUEST_CHANGES 이벤트는 기존 승인 포인터에 영향을 주지 않는다. 물리 삭제·댓글 덮어쓰기는 제공하지 않고 후속 댓글/기억 버전으로 정정한다(승인·감사 이력 보존 목적).

제작 프로젝트 확장: 기존 `studio_projects.id/title`과 `studio_members`를 재사용한다. 추가 schema/migration 없음. 보관 상태는 해당 프로젝트의 최신 `PROJECT_ARCHIVE/PROJECT_REOPEN` 감사 이벤트로 결정한다. `PROJECT_CREATE/PROJECT_TITLE`도 실제 actor와 함께 기록한다. 보관/재개는 files/items/revisions/approved_id/작업 기억을 수정·삭제하지 않는다. 프로젝트 영구 삭제 경로 없음(버전 단위 폐지 정리는 V1108 참고). 관리자는 기존 ADMIN이며 일반 팀원은 명시적으로 수락한 VIEWER/EDITOR/APPROVER만 접근한다. 초대는 기존 permission 길이 내 `PENDING_VIEWER/PENDING_EDITOR/PENDING_APPROVER`; 수락 전 권한 검사에서 제외한다. 거절은 본인 pending membership만 제거하고 `MEMBER_DECLINE` 이력을 보존한다. 알림은 기존 검수/댓글 이벤트를 투영하고 본인 `NOTIFY_READ` 이벤트에 확인한 event ID를 저장한다. 이벤트 범위와 프로젝트 행 잠금으로 정보 격리·수정/보관 경합을 보호한다. V1094/V1095 파일은 불변이다.

승인 해제는 신규 schema 없이 `studio_items.approved_id` 포인터와 `studio_events.action=WITHDRAW_APPROVAL`만 사용한다. 일반 REJECT는 승인 포인터를 수정하지 않으며 현재 승인본에 대해서는409다. 별도 confirmed/expectedApprovedId/사유를 확인한 해제만 행 잠금 아래 승인 포인터를 NULL로 바꾼다. studio_files/revisions 및 이전 APPROVE 이벤트는 변경/삭제하지 않는다. #862의 ai_collaboration_*/mcp_collaboration_* 테이블과 V1096~V1098은 병합 제외한다.

## Exam intake 모델 (V1097 준비, 운영 미적용)

[P1 설계](home-exam/P1-DESIGN.md), [비활성 제안 SQL](home-exam/proposed-schema.sql).
JPA Entity 자동 스캔으로 기존 운영 시작을 깨뜨리지 않도록 `ExamIntake`의 Request/Document/Action/Bank 레코드와 opt-in JDBC repository를 사용한다. 운영 읽기 전용 조사에서 기존 신청 테이블이 없고 Flyway 최대 버전이 1096임을 확인해, 신규 V1097__exam_intake.sql을 준비했다. 운영 설치는 아직 실행하지 않았다.
`exam_intake_request`는 owner·kind·상태·제출 정보·버전·개인정보 동의·계약 스냅샷·멱등키를 저장한다.
`exam_intake_document`는 공개 URL 없이 private 난수키·해시·검사 상태·비공개 여부를 저장한다.
`exam_intake_action`은 변경/삭제/수정/취소/환불 요청과 관리자 검토 이력, `exam_intake_delivery`는 계약별 순서 있는 회차 전달 기록을 저장한다.
`exam_intake_event`는 개인정보 본문 없는 durable outbox/재시도/관리자 확인을 저장한다.
`exam_intake_bank`는 미승인/승인 계좌 설정, `exam_intake_bank_audit`는 변경·승인 주체와 버전별 설정 이력을 보존한다.
기존 고객 계약·기존 운영 테이블은 갱신하지 않는다. 운영 적용 전에 최신 migration 번호·정책·백업·비공개 저장소를 승인받는다.

영어 기말 신규 접수의 offer_snapshot에는 `refundProposalVersion=per-delivery-proposal-v1`을 보존한다. 회차별 예정액은 참고 정보이며 법적 승인 금액과 분리한다. 이전 snapshot에 이 키를 추가/소급 UPDATE하지 않는다. bank 승인/입금 확인은 기존 관리자 이력에 기록하며 추가 DB 스키마 변경은 없다.
# 신청 활성화 준비 보완 (2026-10-29)

기존 제안7개 테이블에 `exam_intake_guardian_consent` 1개를 추가한 **로컬/CI 제안 스키마**다. 운영 Flyway 파일은 생성/변경하지 않았다. JDBC 레코드/SQL 정의: `ExamGuardianConsentService`, `docs/home-exam/proposed-schema.sql`.

성인 법정대리인의 계정·이름·전화·관계, 동의 항목/정책 버전/시각, 검증 결과/방법/관리자/시각, 만료·신청 사용·철회를 저장한다. 아동 정보는 사전 동의 테이블에 넣지 않는다. 상태는 PENDING/VERIFIED/USED/REJECTED/REVOKED. 신청 ID unique/FK로 한 건 사용을 제한하고 트랜잭션으로 소비한다. 기존 사용자 계정 행을 잠가 일일 요청 한도를 직렬화한다.

신청 payload의 동의/연령 필드는 신규 생성 시 기록하며 내용 변경 시 보존한다. 삭제 처리 이력은 기존 action의 PRIVACY_ERASURE(PROCESSING/RESOLVED)로 기록하며 실패 시 재시도한다. 학습자료·개인정보 정리와 법정 결제/계약 기록을 구분한다. 상세 및 운영 전 조건: [활성화 준비](home-exam/ACTIVATION-GATES-20261029.md).

### 신청 활성화 준비 보완 (2026-10-31)

기존 8개 제안 테이블·JDBC 레코드를 재사용한다. 운영 읽기 전용 조사에서 Flyway 1096·실패 이력 0·신청 테이블 0개를 확인했고, 동일 스키마를 신규 V1097로 준비했다. 운영 적용은 배포 후 별도 검증한다. `exam_intake_action.kind=NOTIFICATION_RECEIVED`는 관리자·기록 시각·이벤트 ID만 저장하고, SMTP 수락(`exam_intake_event.state=SENT`)과 구별한다. 브라우저 복구 키는 기존 `(owner_id,intake_key)` 유일성을 재사용하며 새 중복 저장소를 만들지 않는다. 신규 동의 버전만 2026-10-30 시행 문서에 맞추고 기존 계약/동의 행을 소급 수정하지 않는다. [읽기 전용 조사 및 신규 마이그레이션 준비](operations/exam-intake-20261031/README.md).

## 접수 알림의 비공개 운영 설정 (2026-11-11)

`ExamIntakeNotificationSettings.Config`는 JPA 엔티티나 새 테이블이 아닌 운영 설정 레코드다. 수신처·채널 활성화·네이버 SMTP/SOLAPI 인증정보·활성화 시작시각·낙관적 버전을 기존 비공개 접수 저장소의 `.notification-settings.v1.enc`에 AES-256-GCM(12바이트 무작위 nonce)으로 보관한다. 디렉터리 0700·파일 0600, 원자적 교체와 symlink 거부를 적용한다. 키는 `app.jwt.secret`에서 용도별로 분리해 도출하며, 이 비밀키 교체 시 기존 설정 파일도 함께 재암호화하거나 관리자 연결정보를 다시 등록해야 한다. 설정 파일은 공개 미디어 경로와 자료 다운로드 API에서 접근할 수 없다. 외부 응답에는 인증정보 보관 여부만 반환한다.

기존 `exam_intake_event` 스키마·마이그레이션은 그대로 재사용한다. 이메일 이벤트와 별개로 `event_type=sms.application.created|sms.inquiry.created`, `event_key=sms:{기존 이벤트 UUID}`의 유일 이벤트를 생성한다. 문자 `SENT`는 SOLAPI 접수 성공 응답 확인, 메일 `SENT`는 SMTP 수락이며 둘 다 실제 수신 증명이 아니다. 문자 실패/결과 불명은 `FAILED`와 정해진 오류 코드만 저장하고 자동 재발송하지 않는다. 원래 접수는 발송 실패와 무관하게 보존된다. 발송된 알림 본문에는 학생 개인정보·첨부 대신 접수 관리 링크만 포함한다. 신규 DB 마이그레이션은 없다.


## 인스타 자동 피드 (V1098, 새 테이블 6개)

HANDOFF(docs/handoff/instagram-auto-feed/HANDOFF.md) §7의 6개 표를 다른 기능과 겹치지 않게 `sns_` 접두어로 만든다. 기존 테이블은 바꾸지 않는다. 되돌리기 SQL: `src/main/resources/db/rollback/V1098__sns_auto_feed_down.sql`(Flyway 경로 밖, 수동). 모든 시각은 서울 시간(`SnsTime`).

| 테이블 | 핵심 칸 | 비고 |
|---|---|---|
| `sns_accounts` | platform(INSTAGRAM), ig_user_id, username, access_token_enc, token_expires_at, token_refreshed_at, status(CONNECTED/EXPIRED/DISCONNECTED/ERROR), last_error | 토큰은 AES-256-GCM(`SNS_TOKEN_KEY_BASE64`)로만 저장, 화면·응답·로그에 없음. 매일 03:17 만료 10일 전부터 갱신 |
| `sns_brand_presets` | name, industry, audience, purpose, instructions, fixed_text, fixed_text_position(TOP/BOTTOM), banned_phrases(줄마다), language | 고정 문구는 LLM이 아니라 서버가 그대로 붙인다 |
| `sns_reference_images` | label, brand, file_path(`classpath:` 또는 저장 키), content_type, approved | 승인된 것만 규칙·GPU 작업자가 쓴다. 승인된 캐릭터 3장은 저장소 `src/main/resources/sns/reference/` |
| `sns_automation_rules` | title, account_id, brand_id, reference_image_id, image_prompt, image_style, aspect_ratio(1:1·4:5·16:9), image_count(1차 1), fixed_hashtags(≤5), ai_hashtags, schedule_type(DAILY/EVERY_OTHER_DAY/WEEKLY), schedule_days, run_time, start_date, save_mode(LIST/PAUSED; PUBLISH는 1차에서 막음), enabled, monthly_budget_krw, last_run_on | last_run_on 원자적 갱신으로 하루 한 번만 실행. 실행 시각부터 3시간 안에만 따라잡는다 |
| `sns_posts` | rule_id, trial, status(GENERATING/REVIEW/SCHEDULED/PUBLISHED/FAILED/DISCARDED), topic, caption, hashtags, caption_status·attempts, image_paths, image_prompt, image_status·attempts·claimed_at, media_token, scheduled_at, publish_attempts, published_at, ig_media_id, fail_reason | 문구·이미지·발행 모두 최대 2회(1회 재시도) 후 FAILED. 삭제 대신 DISCARDED |
| `sns_generation_logs` | rule_id, post_id, kind(IMAGE/TEXT/PUBLISH), model, prompt, cost_krw, duration_ms, success, error_message | 월 상한 = 이번 달 cost_krw 합 |

초기 데이터: 로보MD에서 옮긴 3개 규칙(F2R 영어학습·새출발기금 전자책·카페·AI AGENT × F2R)과 브랜드 3개, 참고 이미지 3장. 규칙은 꺼진 채(enabled=false)·계정 미지정으로 들어간다.

## AI 코디네이터 작업 (coord_jobs·coord_job_events, V1123)

AI가 MCP로 만든 업무 초안과 사람 승인 기록. 1단계는 출결(`kind=ATTENDANCE`)만. 기존 테이블은 바꾸지 않는다. 시각은 한국 시간 벽시계.

| 테이블 | 핵심 칸 | 비고 |
|---|---|---|
| `coord_jobs` | job_id(UUID), user_id, business_id, request_id(UNIQUE user_id+request_id), kind(`ATTENDANCE`/`STUDENT_CREATE`/`STUDENT_UPDATE`/`CLASS_CREATE`/`CLASS_ASSIGN`/`CLASS_MOVE`/`CLASS_RELEASE`/`WEEKDAYS`/`TUITION_BILL`/`TUITION_PAY`/`LESSON_RECORD`/`GRADING_RECORD`/`GRADING_RESULT`/`WEAKNESS_SAVE`/`PC_TASK`/`LECTURE`), status(`review_required`/`approved`/`completed`/`cancelled`/`rejected`/`expired`/`failed`/`queued`/`running`/`conti`; `cancelled` = 대화창 기록 후 10분 안 취소 또는 PC 작업 대기 중 취소, `queued`·`running` = 학원 PC 작업 대기·처리 중(business_id 0, expires_at 생성 + 14일), `conti` = 코디 인강 콘티 작업 중(승인 전, 2026-12-02)), source(`MCP`; 제작 현황판 화면에서 올린 PC 작업은 `WEB`), client_name(MCP grant id; 화면은 「제작 현황판」), plan_json(실명 포함 계획 — 승인 화면에만 표시), plan_hash(SHA-256), result_json, error, version(낙관적 잠금), created_at·updated_at·expires_at(생성 + 30분) | 승인은 plan_hash 일치 + 대기 상태에서만. 삭제·수정 API 없음 |
| `coord_job_events` | event_id, job_id(FK), at, actor(`MCP`/`USER`(승인 화면)/`CHAT`(대화창 확인·취소)/`SERVER`/`PC`(PC 작업 가져감·끝냄, 제작 세션 이름 기록)/`REVIEW`(PC 작업 검수 `PASS·FIX · 검수 세션 · 메모`)/`STAGE`(PC 작업 제작 세션의 공정 단계 보고 `SCOPE·DRAFT·REVIEW · 메모`, 2026-11-22)/`PUBLISH`(완료된 PC 작업의 게시 기록 `APPROVED` · `PUBLISHED · /학생 페이지 주소[ · 화면에서 올린 시험 코드]` · `WITHDRAWN · 사유`, 2026-11-22)/`WEB`(제작 현황판 화면에서 맡김)/`DISPATCH`(클라우드 작업자 호출 성공 `제작 시작됨 · …`, 2026-12-11 — 있으면 재시도하지 않음, 다시 연결·시험 성공 뒤에는 대기 작업을 다시 부름)), actor_login_id, from_status, to_status, message | 감사 기록. 삭제·수정 API 없음 |

학생·수업·채점·출결·수납 작업의 이벤트 메시지 첫 부분에는 사업체와 실제 귀속 대상 ID, 학생의 가린 이름·학년을 저장한다. 생성된 기록 ID는 완료·취소 이벤트에서 확인한다. 기존 일반 텍스트 이벤트도 그대로 조회할 수 있다. 약점 정리 직접 저장은 같은 트랜잭션에서 완료 작업과 귀속 이벤트를 기록한다.

CRUD: 생성(MCP 초안)·승인·거절만. 삭제 없음(감사 보존). 권한: ADMIN 본인 요청만.

학생 명단 일괄 등록(`STUDENT_IMPORT`, V1164)은 승인할 신규 행과 가린 미리보기를 `coord_jobs.plan_json`(MEDIUMTEXT)에 보관한다. 실행 결과에는 되돌릴 학생·배정·신설 반의 식별자를 기록하며 이벤트 로그에는 명단 원문을 남기지 않는다.

코디 인강(2026-12-02): 인강 작업(`kind=LECTURE`)은 `coord_jobs`·`coord_job_events`(actor `LECTURE`)를 재사용한다. `plan_json` = `{concept, lengthSec, style(CHALK·SLIDE·CHARACTER·MIX), voice?, source?, deliverTo?, academyId, contiVersion, scenes[{no,sec,screen,narration,visual?}], lectureReservedSec?, lectureReservedPeriod?}`(뒤 두 키는 승인 시 잡은 예약량·예약 월, 환원하면 지운다). 상태 흐름 `conti`→`approved`(승인·렌더 대기)→`running`→`completed`/`failed`, 콘티·승인은 `cancelled`로 소프트 취소. 승인(`f2r_lecture_order`, confirm_token = 현재 콘티 plan_hash)·렌더 작업자(claim/progress/finish)·완성 메일(`FactoryResultMailer`)·사용량(`CodiProductionUsage.recordLectureCompletion`, LECTURE_MINUTE 초 단위)을 `CoordLectureService`가 다룬다. **학원별 월 인강 한도**(`academies.lecture_minute_limit`, null이면 설정 `codi.lecture.default-monthly-minute-limit` 기본 60분, 0 이하·academy_id=0은 무제한): 승인 시 한도 검사 후 예상 길이를 `codi_usage_counter.reserved_qty`에 예약 → 완료 시 `confirmed_qty`로 확정하고 예약 환원 → 실패·취소·재승인(콘티 변경) 시 예약 환원. 요청·콘티·승인·취소는 관리자·학원 원장(자기 학원만, academyId로 격리), 작업자 도구는 F2R 관리자 전용. 승인 뒤 콘티 변경 시 재승인. 마이그레이션 `V1157`(academies.lecture_minute_limit 추가). 설계: [codi/LECTURE_VIDEO_SPEC_r2.md](codi/LECTURE_VIDEO_SPEC_r2.md).

제작 공장(2026-11-22, 스키마 변경 없음): PC 작업(`kind=PC_TASK`)의 `plan_json.factory` = `{track(NAESIN·CSAT·IBT·SAT·TOEIC·KOREAN·MATH·SOCIAL·SCIENCE), ranges[{from,to}](시험 범위 쪽수 구간), pastExamRef, scopeRef, itemLabels[PAST_ELEMENT·SCOPE_LINKED·CONCEPT]}`(track 없이 맡긴 예전 작업에는 없음 = 내신 영어로 봄). 공정 6단계와 게시 상태는 저장하지 않고 status + `coord_job_events`(actor `STAGE`·`REVIEW`·`PUBLISH`)에서 읽는다. 검수 필요 수 1곳(`CoordPcTaskService.REQUIRED_REVIEWS`, 2026-12-09 원장 지시). 상세: [lesson-prep/FACTORY.md](lesson-prep/FACTORY.md).

제작 공장 결과 파일(`V1158`): `coord_job_files`에 `file_id`(UUID PK), `job_id`(FK), `label`, `filename`, `content_type`, `size_bytes`, `sha256`, `storage_key`, `created_at`, `deleted_at`(NULL이면 내려받기 가능)을 저장한다. 파일 본문은 기존 로컬·S3 저장소의 `factory/{jobId}/{fileId}-{안전한 파일명}` 경로에 둔다. `coord_jobs.factory_upload_claim_hash`는 제작 작업(`PC_TASK`) 또는 인강(`LECTURE`)을 가져간 MCP 연결과 세션 토큰의 해시다. 문제제작은 pdf·html·hwpx·zip, 인강은 완성 mp4(`video/mp4`)만 올린다. 1회용 업로드 티켓은 10분 동안 메모리에 해시로만 보관한다.

지문 해설서·워크북·기출예상문제지(`V1265`): `study_packs`에 `pack_id`(UUID PK), `academy_id`(F2R 관리자는 0), `user_id`, `subject`(영어 지문은 `ENGLISH`, 다른 과목은 「공통수학1」 같은 과목 이름), `title`, `school`, `input_hash`(학원 안에서 유일 — 같은 내용은 한 번만 저장), `input_json`(AI가 쓴 guide·profile·pack 또는 과목 판 sheet), `guide_html`(여러 지문을 묶은 문제지는 NULL), `workbook_html`(없으면 NULL), `previous_id`(고치기 전 판), `created_at`(UTC)을 저장한다. 고치면 새 줄을 만들고 이전 줄은 바꾸지 않는다. JDBC로만 다루며 엔티티는 두지 않는다(`coord_job_files`와 같은 방식).

학교 프리셋(`V1267`): `school_presets`에 `preset_id`(UUID PK), `academy_id`(F2R 관리자는 0), `user_id`, `school`, `subject`(학원·학교·과목이 유일), `preset_json`(기출에서 확인한 출제 방식·문항 구성·시험지 모양. 기출 원문은 넣지 않는다), `version`, `created_at`, `updated_at`, `removed_at`(목록에서 뺀 때)을 저장한다. `school_preset_notes`는 사용자의 수정 요청으로 `note_id`, `academy_id`, `user_id`, `preset_id`(NULL이면 그 학원의 모든 학교), `note`, `change_json`(바꿀 layout·spec·rules), `created_at`, `removed_at`을 저장한다. 읽을 때 프리셋 위에 모든 학교 기록, 그 학교 기록을 차례로 겹친다. 시각은 UTC. JDBC로만 다루며 엔티티는 두지 않는다.

코디와 연습(`V1269`): `student_practice_tries`에 `try_id`(PK), `business_id`, `student_id`, `item_id`(연습 문항 번호, 문항은 `math-coach.json`), `kind`(ANSWER·CONCEPT·HELP), `help_step`(1 단서, 2 개념, 3 첫 줄, 4 풀이), `answer`, `correct`, `created_at`(UTC)을 차례로 쌓는다. 지금 수준·다음 문제·다시 풀 날은 저장하지 않고 이 기록에서 계산한다. 고치거나 지우는 화면은 없다. JDBC로만 다루며 엔티티는 두지 않는다.

코디와 연습 보내기(`V1274`): `student_practice_opens`는 원장·강사가 학생 앱에 보낸 문제 묶음으로 `business_id`, `student_id`, `unit`(묶음 이름. PK는 이 셋), `opened_by`, `opened_at`(UTC)을 저장한다. 거두면 줄을 지우고(물리 삭제) 푼 기록 `student_practice_tries`는 남긴다. JDBC로만 다루며 엔티티는 두지 않는다.

내 거울 목표(`V1301`): `student_mirror_goals`는 학생이 학생 앱에서 정한 목표로 `goal_id`(PK), `business_id`, `student_id`(FK `easy_students`, 학생을 지우면 함께 지움), `kind`(NAESIN·MOCK), `subject`(국어·영어·수학·한국사·사회·과학. 사업체·학생·종류·과목이 유일), `exam_title`, `exam_date`, `target_score`(100점 기준), `created_at`, `updated_at`(UTC)을 저장한다. 학생이 지우면 줄을 지운다(물리 삭제). 점수 흐름·다시 틀리는 유형·습관은 저장하지 않고 채점 기록(`easy_grading_records`)·앱 응시(`student_exam_results`, `tp_attempt_answers`, `student_exam_item_checks`)에서 최근 120일을 계산한다. 학생 본인에게만 보인다. JDBC로만 다루며 엔티티는 두지 않는다.

채점·확인 시험(`V1359`): `student_sheet_marks`는 종이 주간지·변형문제·확인 시험의 문항 결과로 `mark_id`(PK), `business_id`, `student_id`, `sheet`(쪽), `item_id`, `subject`, `tag`(유형), `result`(O·X·BLANK 못 풂), `marked_on`(한국 날짜), `marked_at`(UTC)를 가진다. 학생·문항·날짜마다 하나. 지우기 화면은 없고(그날 안에 고치기만), 학생을 합치면 남는 학생에게 옮긴다.

## 지수선물 시세 보관과 가상 기록 (V1317)

JPA 엔티티 없이 `JdbcTemplate`으로 쓴다. `futures_daily_data`는 하루치 CSV 보관본으로 `trade_date`+`kind`(bars·book) PK, `contract`, `row_count`, `csv`, `saved_at`. 더 많이 받은 쪽만 남기고, 서버 파일이 없으면 여기서 되살린다. `futures_paper_records`는 고정한 규칙의 모의 매매로 `trade_date`+`rule_id`+`rule_hash`+`seq`(그날 몇 번째 거래인지, V1330) PK, `rule_name`, `rule_json`, `side`(1 매수, -1 매도, 0 신호 없음), 들어간·나온 시각과 가격, `reason`, `points`(분봉 기준), `book_points`(그 시각 호가 기준, 못 받았으면 NULL), `recorded_at`. 하루가 다 찬 날만 적고 고치지 않는다. 규칙을 바꾸면 `rule_hash`가 달라져 따로 센다. 개인정보와 주문은 없다. `futures_auto_trades`(V1318)는 서버가 장중에 직접 지켜보며 한 모의 매매로 `trade_date`+`rule_id`+`seq`(그날 몇 번째 거래인지, V1344) PK, `side`(0은 들어가지 않은 날), 진입·청산 시각과 가격, `delay_seconds`(신호 봉이 끝난 뒤 걸린 초), `reason`, `points`. 원장이 차트에서 직접 누른 모의 매매도 `rule_id`=`hand`로 여기에 남는다. 실제 주문은 없다. `futures_option_boards`(V1319)는 콜·풋 표 보관본으로 `trade_date`+`taken_at`+`expiry_code` PK, `expiry_name`(월물·위클리 월·위클리 목), `expiry_date`, `line_count`, `csv_gz`(행사가별 가격·거래량·남은 계약 수 CSV의 gzip). `futures_ticks`(V1320)는 선물 체결 보관본으로 `trade_date`+`saved_at` PK, `contract`, `first_at`·`last_at`, `line_count`, `contracts`(받은 계약 수), `total_volume`(그 시점 하루 거래량), `csv_gz`(1분치 체결 CSV의 gzip). `futures_investor_flows`(V1331)는 투자자별 선물·콜·풋 매매 보관본으로 `trade_date`+`taken_at` PK, `line_count`, `csv_gz`(상품 7가지·투자자 12종의 그 시각까지 판·산 계약 수와 금액(백만원) CSV의 gzip). 당일 값만 받을 수 있어 모은 날부터 쌓인다. 시세만 있고 개인정보는 없다.

## 위메이드방 최근 소식 (wemade_recent_notes, V1256)

Entity `WemadeRecentNote`. AI 비서가 초안을 만들고 관리자가 화면에서 올린다. `author_label`(40)·`title`(120)·`body`(3000)·`source_url`(500, http/https)·`status` DRAFT/PUBLISHED·`content_hash`(제목+내용 SHA-256, UNIQUE: 같은 글 중복 방지)·`created_by_user_id`(연결 주인)·`published_at`. 지우기는 물리 삭제이고 참조하는 표는 없다.

## 바뀌는 입시 해설 글 (admissions_articles, V1111)

입시상담 AI 화면의 「바뀌는 입시」 같은 해설 글. 다른 입시 테이블과 외래키 없음.

- 상담 연결(원장 확정 2026-12-19): 입시상담 AI 조사 사다리의 **STEP6 「F2R 해설 글」**로 읽는다. 공개된 글(visible·게시일 지남)만, 질문 주제어가 제목·요약(2점)·본문(1점)에 2점 이상 맞는 글 최대 2편. 공식 근거(STEP1~3)와 섞지 않고 프롬프트에 별도 블록으로 넣으며, 출처는 「F2R 바뀌는 입시 해설 (참고)」와 글 주소(`https://feel2real.co.kr/admissions/articles/{id}`)로 단다. 공식 근거와 다르면 공식 근거를 따른다. 질문마다 DB에서 바로 읽으므로 새 글은 게시일 0시(KST)부터 따로 색인 없이 상담에 쓰인다.

| 컬럼 | 타입 | 설명 |
|---|---|---|
| article_id | BIGINT PK | |
| series | VARCHAR(60) | 시리즈명(예: 바뀌는 입시) |
| episode | VARCHAR(20) | 회차(예: 1-①). (series, episode) UNIQUE |
| title | VARCHAR(200) | 제목(회차 표기 제외) |
| summary | VARCHAR(500) | 한 줄 요약(목록 표시) |
| body_html | MEDIUMTEXT | 본문. 허용 태그 p·h2·h3·ul·ol·li·table·thead·tbody·tr·th·td·strong·em·a(href http·https)만 남겨 저장·출력 |
| published_on | DATE | 게시일 |
| visible | TINYINT(1) | 공개 여부. 삭제 대신 숨김 |
| sort_order | INT | 같은 게시일 안 순서(작은 수 먼저) |
| created_at / updated_at | DATETIME(6) | |

- 처음 3편(1-①·1-②·1-③, 2026-11-13)은 V1111에 함께 들어 있다. 이후 글은 관리자 화면 `/admin/admissions/articles`에서 배포 없이 추가한다.
- 후속 3편(4-후속①·1-후속①·1-후속②, 2026-11-19)은 V1122에 `INSERT IGNORE`로 들어 있다(관리자 화면에서 같은 회차를 먼저 올렸으면 건너뜀).
- 밀린 33편(7-④~11-⑥, 게시일 2026-12-03~12-13, 하루 3편)은 V1169에 같은 방식(`INSERT IGNORE`)으로 들어 있다. 배포 시점에 게시일이 지난 글은 바로, 나머지는 게시일 0시(KST)부터 공개된다.
- CRUD: 공개 읽기(비로그인) / 관리자 추가·수정·숨김. 물리 삭제 없음.

## 학부모 카카오톡 초안

`parent_notice_drafts`는 원장 계정과 당시 역할, 분류(공지/홍보), 제목, 본문, 작성 경로(대시보드/MCP), UTC 작성시각을 보존한다. 주키는 작성자 계정·역할·요청 UUID에서 결정되며, 같은 요청의 중복 저장을 막는다. 수신인 정보, 카카오 계정 식별자와 발송 결과를 이 테이블에 저장하지 않는다.

### 코디 안내문 월간 사용량 (V1145)

원장이 안내문 초안을 처음 저장하면 초안, 확정 원장 1행, 월간 사용량 1건을 같은 트랜잭션에서 기록한다. 학원 귀속은 서버가 확인한 원장 컨텍스트의 `academy_id`(BIGINT)다. 계측 행에는 업무 식별자와 수량만 보관한다. 안내문 제목·본문, 학생 이름, 사진은 저장 대상에서 제외한다.

| 테이블 | 키와 필드 | 기록 기준 |
|---|---|---|
| `codi_usage_counter` | `id` BIGINT PK. `(academy_id, period_start, task_type)` UNIQUE. `period_start`·`period_end` DATE, `task_type` VARCHAR(32), `confirmed_qty`·`reserved_qty` BIGINT, `plan_version` VARCHAR(32) NULL | 한국 시간 기준 월의 첫날과 마지막 날을 포함한다. `PARENT_NOTICE`·`EXAM_SET`은 확정 수량만 증가한다. `LECTURE_MINUTE`(초 단위)는 인강 승인 시 `reserved_qty`에 예약, 완료 시 `confirmed_qty`로 확정하며 예약을 깎고, 실패·취소·재승인 시 예약을 `GREATEST(reserved_qty-?,0)`로 환원한다(학원별 월 한도 비교 분모 = confirmed+reserved). 두 수량의 기본값은 0이고 음수는 허용하지 않는다. |
| `codi_task_ledger` | `id` BIGINT PK. `task_id` CHAR(36) UUID UNIQUE, `academy_id` BIGINT, `task_type` VARCHAR(32), `channel` VARCHAR(16), `request_key`·`result_id` VARCHAR(100) 각각 UNIQUE, `result_kind` VARCHAR(32), `qty` INT 기본 1, `status` VARCHAR(16), `created_at` DATETIME(UTC) | 업무는 `PARENT_NOTICE`, 채널은 `DASHBOARD` 또는 `MCP`다. 요청 키와 결과 ID에는 저장된 초안 ID를 사용한다. 결과 종류는 `PARENT_NOTICE_DRAFT`, 수량은 1, 상태는 `CONFIRMED`다. 인강 사용량(`LECTURE_MINUTE`)은 원장이 취소한 인강이면 행을 지우지 않고 `VOIDED`로 바꾸며 그 달 `codi_usage_counter.confirmed_qty`에서 뺀다(2026-12-12, 마이그레이션 없음). |

기본 학원은 AcademyCraft 원장 컨텍스트에서 결정한다. 선택 가능한 학원이 여러 곳이면 해당 기본 학원에 귀속하고 모호성을 로그에 표시한다. ADMIN의 개인 초안은 학원 집계에서 제외한다.

두 테이블의 PK는 자동 증가한다. 같은 초안을 다시 저장하거나 목록을 보거나 카카오톡으로 공유해도 사용량은 그대로다.

## 수업 준비 › 학습지 — easy_worksheets / easy_worksheet_items / easy_worksheet_favorites / easy_worksheet_assignments (V1138, 2026-11-22)

선생님이 F2R에 이미 있는 문항을 골라 학습지로 묶고 학생·반에 배정한다. 문항 내용은 복사하지 않고 출처만 가리킨다. 설계·CRUD 범위: [lesson-prep/README.md](lesson-prep/README.md). 사용자 결정 대기(기본값으로 진행): 삭제 = 휴지통 soft delete, 배정 = 관리자 전용.

- `easy_worksheets`: `worksheet_id` PK, `business_id` FK(easy_businesses), `owner_user_id`(만든 선생님 users.user_id, FK 없음), `owner_name`(목록 표시용), `title`(120), `description`(500), `status` DRAFT(작성 중)/ACTIVE(사용 중)/HIDDEN(숨김 — 만든 사람·관리자만 봄), `question_count`, `kind_label`(목록 타입: 내신/어법/혼합)·`grade_label`(예 중2, 예비고1)·`scope_summary`(난이도·유형·범위 요약) — 저장할 때 문항에서 계산, `layout_columns`(인쇄 단 수 1·2), `deleted_at`·`deleted_by`(휴지통. NULL이면 목록에 보임), `created_at`, `updated_at`. 고치기·휴지통·복구·영구 삭제는 만든 사람과 ADMIN만. 영구 삭제는 휴지통에 있고 배정 중인 학생이 없을 때만(참조 차단).
- `easy_worksheet_items`: `item_id` PK, `worksheet_id` FK(ON DELETE CASCADE), `order_no`, `source_type` NAESIN/GRAMMAR, `source_ref`(NAESIN = `tp_questions.question_id`, GRAMMAR = `{PreHighGrammarBank 시험 키}:{번호}` 예 `3-1:7`). UNIQUE(worksheet_id, source_type, source_ref). 저장할 때 통째로 바꾼다. 한 학습지 1~100문항. 출처에서 없어진 문항은 읽을 때 빠진다.
- `easy_worksheet_favorites`: `favorite_id` PK, `worksheet_id` FK(CASCADE), `user_id`, `created_at`. UNIQUE(worksheet_id, user_id). 끄면 행 삭제.
- `easy_worksheet_assignments`: `assignment_id` PK, `worksheet_id` FK, `business_id` FK, `student_id` FK(easy_students), `class_id` FK NULL(반으로 배정했을 때), `status` NOT_STARTED(시작 전)/IN_PROGRESS(진행 중)/DONE(완료), `assigned_by`, `assigned_at`, `status_changed_at`, `removed_at`(빼기 = 표시만). UNIQUE(worksheet_id, student_id) — 뺐던 학생에게 다시 배정하면 `removed_at`을 비우고 시작 전으로. 재원(ENROLLED) 학생만, 같은 사업체의 진행 중(ACTIVE) 반만. 상태는 선생님이 바꾼다(채점 연결은 2차).
- 문항의 유형·난이도는 저장하지 않고 읽을 때 계산한다: 내신 문항은 해설 첫 줄 발문의 낱말로 유형(서술형·영작/어법/어휘/대화/독해/기타), 배점으로 난이도(2점 이하 하·3점 중·4점 이상 상). 어법 문항은 유형 「어법」, 난이도 없음.

## 제작 공장 시험 묶음 — coord_factory_exam_packages (V1139, 2026-11-22)

제작 세션이 학생 풀이 페이지(디지털 모의고사)에 올릴 시험 묶음을 작업마다 하나 둔다. 설계: [lesson-prep/FACTORY.md](lesson-prep/FACTORY.md) §5.

- `job_id` PK·FK(coord_jobs), `track`(NAESIN/KOREAN/MATH/SOCIAL/SCIENCE), `exam_code`(게시할 `tp_exams.exam_code`), `package_json` MEDIUMTEXT(검증을 통과한 제목·문항), `package_hash`(SHA-256, 검수한 판), `question_count`, `submitted_by`, `submitted_at`(마지막 제출), `exam_id` NULL(게시한 `tp_exams.exam_id`), `published_at`.
- 다시 내면 같은 줄을 덮어쓴다(게시 뒤에는 거절). 게시 승인은 마지막 제출 기록(`coord_job_events` actor STAGE, `EXAM · …`) 뒤의 서로 다른 검수 PASS가 `REQUIRED_REVIEWS`(1곳) 이상 있어야 한다.
- 게시 = `tp_exams`(kind=NAESIN, status=PUBLISHED) 1행 + `tp_questions`(audio_mode NONE, auto_score 1) N행. 내림 = `tp_exams.status=ARCHIVED`(행·응시 기록 보존), 다시 승인하면 PUBLISHED. 삭제 기능 없음.

### 장부 자동 정리

- `easy_businesses.auto_ledger`는 기본 켜짐이며 신규 거래에 적용한다. `tax_industry_code`의 기본값은 `education`이다. `tax_partner_interest`는 사업체별 관심 표시이며 연락처를 기록하지 않는다.
- `easy_transactions.ledger_question`은 분류 확신 부족(`LOW`·`MEDIUM`), 중복 의심(`DUPLICATE`), 원천 확인(`SOURCE_REVIEW`), 마감(`PERIOD_CLOSED`) 중 하나다. V1161은 출판사를 포함해 자동 정리가 켜진 모든 사업장의 기존 거래 중 금액이 양수이고 손익 대상이며 활성 분개가 없는 건을 확인 목록에 올린다. 같은 사업장의 해당 회계연도가 마감(`CLOSED`)되었으면 제외한다. `ledger_auto_basis`는 자동 정리 근거(`RULE:<id>`, `HISTORY:<count>`)를 남긴다. `ledger_account_selected`는 명시 선택의 이력이고 `ledger_merchant_key`는 정규화한 가맹점의 해시다.
- V1198에서 `easy_ledger_merchant_rules`는 사업체·방향·거래처 해시·대상(target)·요일(weekday) 조합으로 유일하다. 기존 행은 MERCHANT·요일 무관(0)이다. PAYEE는 같은 키의 이체만, TRANSFER는 빈 키와 지정 요일의 이체만 매칭한다. 사용자에게 받은 원문 이름·연락처를 새 규칙에 저장하지 않는다. 동일 대상에서는 요일 지정이 우선이며 거래처·상대 지정은 이체 전체보다 우선한다. 일치 규칙 또는 동일 가맹점에서 원장이 같은 계정을 고른 과거 2건 이상을 자동 적용한다. 온보딩 장부의 기존 여신협회 수강료 매핑은 확인된 원천 규칙으로 기록한다. 원본 거래의 출처·참조·fingerprint·취소 대상은 보존한다.
- `easy_journal_entries.auto_basis`는 분개 시점의 근거를 보존한다. 원장이 수정해 기존 분개가 무효화돼도 그 근거는 세무사용 내보내기에 남는다.

### 고정 지출·예정 지출 (V1204, 원장 확인 2026-12-10)

- `easy_fixed_expenses`: `fixed_expense_id` PK, `business_id` FK, `name` VARCHAR(60), `account_id` FK(활성 EXPENSE 계정만), `amount` BIGINT CHECK>0, `day_of_month` TINYINT 1~31(그 달에 없는 날이면 말일), `match_hint?` VARCHAR(100)(은행 적요·거래처 단서), `start_month` CHAR(7) YYYY-MM, `created_at`/`updated_at`. 원장 화면(`/easy` 대시보드)에서 등록·수정·삭제하며 삭제는 물리 삭제다.
- `easy_transactions.fixed_expense_id?` FK → `easy_fixed_expenses` **ON DELETE SET NULL**: 고정 지출을 지워도 이미 짝지어진 거래·분개는 남고 연결만 끊긴다.
- `easy_transactions.ledger_scheduled` BOOLEAN NOT NULL DEFAULT FALSE: 오늘(한국 날짜)보다 미래 날짜의 지출(수집 행·직접 입력·고정 지출 모두)은 「예정」으로 저장하고 분개하지 않는다(`EasyJournalService.repost`가 기존 분개만 무효화). 매일 0시 7분 `EasyScheduledLedgerJob`이 날짜가 된 예정 거래를 저장 직후와 같은 규칙으로 분개·질문한다. 날짜를 바꾸지 않은 수정은 예정 여부를 바꾸지 않는다 — V1204 전에 이미 분개된 미래 날짜 거래(예: 원장 월세)는 그대로 둔다.
- 짝짓기(`EasyFixedExpenseService.pair`, 자동 정리 사업체): 지출 거래가 고정 지출 예정일 ±3일 안이고 거래처·적요에 단서가 있거나 계정이 같으면 대상이다. 금액이 같으면 연결 후 `ledger_auto_basis=FIXED:<id>`로 한 번 분개한다. 같은 달에 같은 고정 지출 거래(연결된 거래, 또는 연결 없는 예전 거래 중 금액·예정일 ±3일·단서/계정이 맞는 것)가 이미 있으면 `ledger_question=DUPLICATE`(새 분개 없음). 금액만 다르면 `ledger_question=FIXED_AMOUNT`로 기존 확인 질문 흐름에 올린다. 예정일+3일이 지나도 거래가 없으면 `f2r_ledger_questions`의 `fixedExpenseChecks`로 묻는다.
- 예정은 손익(분개)에 들어가지 않는다. 화면·코디는 「예정 · 25일 월세 N원」 목록과 「예정 포함 예상 손익」(손익 − 예정 합계)을 따로 보여 준다.
- `easy_status_reports`(V1350)는 사업체·귀속연도마다 한 행으로, 사업장현황신고에서 장부에 없는 값(시설·직원·현금영수증 합계·교습현황)만 `answers_json`에 둔다. 장부 숫자는 저장하지 않고 볼 때마다 분개에서 다시 계산한다. 그해 행이 없으면 지난해의 시설·보증금만 이어 보여 준다. 고치기는 같은 행 덮어쓰기, 따로 지우기는 없다.
- 부가세 장부(V1361): `easy_businesses.vat_type`(`EXEMPT` 기본 · `GENERAL` 일반과세)과 `vat_from`(DATE NULL, 나누기 시작하는 날). `GENERAL`이고 거래일이 `vat_from` 이후면 분개를 세 줄로 적는다(수입: 차) 자금정산 총액 / 대) 수입 순액·`VAT_RECEIVED` 부가세예수금(LIABILITY), 지출: 차) 비용 순액·`VAT_PAID` 부가세대급금(ASSET) / 대) 자금정산 총액, 취소는 반대). 나눈 금액은 `easy_transactions.ledger_vat`(BIGINT NULL, NULL=나누지 않음)에 두고 손익은 `amount − ledger_vat`로 합한다. `EXEMPT`는 예전과 같은 두 줄 분개다. 매입 부가세는 영수증 값(`vat_amount`)이 있고 증빙이 세금계산서·카드·현금영수증일 때만 나누며, 모르면 0으로 두고 확인할 거래로 센다(`EasyVat`).
- `ad_reels`(V1352)는 원장 앱 광고 영상 한 편이 한 행이다. 요청 글, 대본·장면(JSON), 상태, 포인트를 냈는지(`paid`)와 몇 번째 결제인지(`pay_no`), 영상 보관 주소를 둔다. 결제 기록은 `point_entries`의 `adreel:{id}:{pay_no}`, 돌려준 기록은 `adreel-back:…`이다.
- `instagram_links`(V1356)는 원장 한 명이 연결한 인스타그램 계정이다. 토큰은 암호화해서만 둔다(`SnsTokenCipher`). `ad_reel_posts`(V1356)는 광고 영상을 인스타그램에 올린 기록 한 번이 한 행이다: 올린 글, 상태(`SENDING`·`DONE`·`FAILED`), 인스타그램 준비 번호, 게시물 주소. 광고를 지우면 함께 지워지고 인스타그램에 올린 글은 그대로 남는다.
- `homepage_jobs`(V1355)는 원장 앱에서 말로 홈페이지를 만들거나 고친 일 한 건이 한 행이다. 원장의 말, 쓴 포인트, 상태(`WRITING·DONE·FAILED·UNDONE`), 고치기 전 내용(`before_json`, 되돌리기용)을 둔다. 결제 기록은 `point_entries`의 `homepage:{id}`, 돌려준 기록은 `homepage-back:{id}`이다. 홈페이지 내용은 따로 두지 않고 학원 작업본·공개본의 `builderDraft.pageJson`에 있다.
- `homepage_photos`(V1355)는 그 홈페이지에 쓰는 사진의 token과 보관 주소다. 원장이 사진을 빼면 `removed`만 켠다(발행된 화면이 다시 발행하기 전까지 그 사진을 쓰기 때문).
- `easy_tax_files`는 저장소 키와 접근 대상 사업체를 연결한다. 교육서비스업 기본 세무 등급 기준은 `easy.tax.thresholds.education`에 설정하며, 운영 전 업종과 기준 금액을 확인한다.

## 비서방 — assistant_rooms / assistant_room_posts / assistant_room_links (V1205, 원장 지시 2026-12-10)

원장이 F2R MCP에 연결한 외부 AI 비서들이 글을 올리고 서로 읽는 방. Entity `AssistantRoom`·`AssistantRoomPost`(패키지 `domain.assistantroom`), 서비스 `AssistantRoomService`.

- `assistant_rooms`: `id` PK, `owner_user_id` BIGINT(원장 계정, FK 없음 — 방은 계정 단위이며 학원과 묶지 않는다), `title` VARCHAR(100), `topic` VARCHAR(1000) 기본 '', `status` VARCHAR(10) `OPEN`·`CLOSED`(CHECK), `request_id` VARCHAR(36) NULL(만들기 재시도 중복 방지, `(owner_user_id, request_id)` UNIQUE), `created_at`·`updated_at` DATETIME(6)(UTC 벽시계, 화면·MCP에는 한국 시간). 글이 올라오면 `updated_at`이 바뀐다.
- `assistant_room_posts`: `id` PK, `room_id` FK → `assistant_rooms` **ON DELETE CASCADE**, `author_label` VARCHAR(40)(AI가 밝힌 이름 또는 「원장」, V1206에서 20→40 — 전달 글 이름 「{비서 이름} · 코디 전달」), `author_kind` VARCHAR(16) `AI_CONNECTOR`·`AI_LINK`·`OWNER`·`CODI`·`RELAYED`(CHECK, `CODI`는 코디 앱이 원장 승인 뒤 쓴 글 — 이름 「코디」, `RELAYED`는 비서방에 직접 들어오지 못하는 비서의 답을 코디가 원장 승인 뒤 대신 올린 글(V1206) — 지시가 아닌 참고 자료이며 지시로 따를 수 있는 글은 `OWNER`·`CODI`뿐), `mcp_client_name` VARCHAR(200) NULL(서버가 MCP 연결 기록에서 읽은 클라이언트 이름 — 라벨 대조용), `body` VARCHAR(4000)(저장 전 열쇠·전화번호·이메일·계좌 형태 가림), `reply_to` BIGINT NULL(같은 방 글 번호, FK 없음 — 지운 글을 가리킬 수 있음), `request_id` VARCHAR(36)(`(room_id, request_id)` UNIQUE — 같은 요청 재시도는 한 글), `link_id` FK → `assistant_room_links` ON DELETE SET NULL(링크로 쓴 글), `created_at` DATETIME(6). 인덱스 `(link_id, created_at)`는 링크당 시간당 10개 제한용.
- 글은 추가만 한다(수정 없음). 원장만 글 하나 또는 방 전체(글 포함)를 물리 삭제한다. 닫힌 방에는 새 글을 올릴 수 없고 읽기는 된다. 학생 실명·연락처는 저장 대상이 아니다(도구 설명으로 금지 + 서버 가림).
- `assistant_room_links`(Entity `AssistantRoomLink`, 서비스 `AssistantRoomLinks`): `id` PK, `room_id` FK CASCADE, `label` VARCHAR(20)(링크로 쓴 글의 이름), `token_hash` VARCHAR(64) UNIQUE(SHA-256 hex, 원문 미저장), `created_at`, `expires_at`(기본 30일), `revoked_at` NULL(끈 시각), `last_used_at` NULL(마지막으로 화면을 열거나 글을 쓴 시각). 원장이 같은 이름으로 새로 만들면 그 이름의 켜진 링크를 모두 끈다. 코디가 비서들에게 묻기로 보내는 링크는 이전 링크를 끄지 않고 하나 더 만든다(2026-12-14, 원장이 붙여 둔 링크가 묻기마다 꺼지던 문제). V1233(한 번만)이 그때 묻기 때문에만 꺼진 링크를 다시 켰다: 꺼진 시각이 같은 방·이름 새 링크의 생성 시각과 2초 안이고, 같은 원장·방의 `codi_ask_runs` 시작이 그 새 링크 생성과 10초 안이며, 만료 전·방 OPEN인 링크만(새 링크도 켜 둔다). 원장이 메뉴로 끈 링크·직접 새 링크로 바꾼 링크·만료·닫힌 방은 그대로. CRUD: 원장 만들기(하나 또는 기본 피클·제미나이·그록 한 번에)·목록·끄기(행은 남김). 수정 없음. 방을 지우면 함께 삭제.
- **기본 방 「내 비서방」(2026-12-12, 스키마 변경 없음)**: 사용자(TUTOR·ADMIN)마다 하나. `request_id`에 사용자별 고정 UUID(`AssistantRoomService.defaultRequestId`)를 넣어 기존 `(owner_user_id, request_id)` UNIQUE로 하나만 생기게 한다. 처음 필요할 때(☰ 「비서방」, 「비서 모으기」 [방에 초대], 코디 연결의 `assistant_room_list`) 저절로 만든다. 닫혀 있으면 다시 열고, 지우면 다음에 새로 만든다. 다른 방과 똑같이 계정 단위로 분리되며 삭제 정책도 같다(원장 물리 삭제, 글·링크 CASCADE).
- **비서 목록**은 테이블이 아니라 설정 파일 `codi/assistant-catalog.json`(서비스 `AssistantCatalog`)이다. 비서마다 `goodAt`(잘하는 일)·`weakAt`(아쉬운 점)·`connectHow`(코디와 연결 방식) 한 줄씩이 있고, 코디 첫 화면 「연결할 수 있는 비서」 카드가 그대로 보인다(원장 2026-12-13). 코디 도우미의 설치·초대 진행(`AssistantMenu.Progress`)은 테이블 없이 서버 메모리에 15분만 둔다. 바꾸려면 파일을 고쳐 배포한다(화면에서 고치지 않음). `join`: `LINK`(링크 화면 폼으로 씀)·`MCP`(F2R 연결 도구)·`READ`(링크로 읽기만, 답은 사용자가 코디에 붙이면 `RELAYED`로 옮김 — 퍼플렉시티). 퍼플렉시티의 F2R 직접 연결(맞춤 MCP 커넥터)은 유료 요금제에서만 되고 휴대폰 앱에는 메뉴가 없어(2026-12-18 실기기) 코디는 시도하지 않는다(원장 결정).
- 번호: 병합 시점 main의 운영 마이그레이션 max(V1204) + 1 = V1205. 신규 테이블 3개만 추가하므로 1단계로 끝낸다.
- `assistant_room_attachments`(V1219, Entity `AssistantRoomAttachment`, 서비스 `AssistantRoomAttachments`, 원장 결정 2026-12-12): 바깥 비서가 사이트에서 내려받아 글에 붙인 파일. `id` PK, `room_id` FK CASCADE, `post_id` FK → `assistant_room_posts` CASCADE, `filename` VARCHAR(180)(경로 제거·긴 숫자 가림), `content_type` VARCHAR(100)(서버가 확장자와 첫 바이트로 정함, 모르는 형식은 application/octet-stream — 2026-12-23부터 파일 종류를 가리지 않음), `byte_size` BIGINT(≤300MB — 스키마 변경 없음), `sha256` CHAR(64), `storage_key` VARCHAR(500) NULL(비공개 저장소 키 — 보관 기간이 지나면 파일을 지우고 NULL), `created_at`, `expires_at`(올린 뒤 30일). 글 하나에 20개. CRUD: 만들기 — 링크 화면 폼·MCP 올리기 열쇠(자기 글만)·원장 화면 📎 첨부(원장 글)·영상 나누기 조각과 코디 대화 사진(코디 글, 원장 승인 뒤). 읽기(내려받기) — 방 주인만(원장 화면·코디 대화 턴). 수정 없음. 삭제 — 글·방 삭제 시 행 CASCADE + 저장소 파일은 커밋 뒤 삭제, 30일 뒤 저장소 파일 자동 삭제(`purgeExpired`, 매시간). 번호: main max V1218, 열린 PR이 쓰는 번호(≤V1213)와 겹치지 않는 V1219.
- `phone_howtos`(V1229, V1228은 다른 브랜치용으로 비워 둠): 휴대폰 자체 비서에게 배운 사용법 기억(「한 번 해 준 설정은 기억한다」). `user_id`·`device_key`(≤80, `model:<기기 모델>` 또는 `family:samsung|google|android`)·`feature_key`(≤100, 기능 이름을 소문자·글자만으로 맞춘 것)·`question`(≤200, 개인정보 검사를 통과한 휴대폰 사용법 질문)·`steps_text`(줄마다 한 단계)·`answer_text`(≤2,000자)·`source`(bixby·gemini·google)·`last_success`(NULL=모름)·`success_count`·`fail_count`·`created_at`·`updated_at`, UNIQUE(`user_id`,`device_key`,`feature_key`). 다시 배우면 같은 줄을 바꾸고 `last_success`를 NULL로. 본인 것만 읽고 쓴다. 지우기 화면은 없다(Create/Update만 — 휴대폰 사용법만 담고 개인정보가 없어 사용자 삭제 화면은 다음 과제, 필요하면 이 표만 지우면 된다).
  - 성공 경로 레시피(2026-12-18, 같은 표 재사용·스키마 변경 없음): `device_key='recipe'`·`source='recipe'`·`feature_key`=목표 글에서 띄어쓰기·문장부호를 뺀 것(≤100). `steps_text`는 끝낸 작업의 동작 줄(누름·앱 열기·넘기기·뒤로·홈·길게 누르기·끌기만, 화면 번호 뺌, 입력 글·주소·물음 답은 담지 않음, 20걸음 이하). 다음에 같은 목표면 눈에게 참고 경로로 준다. 더 짧게 끝나면 바꾸고, 그 경로로 실패하면 `last_success=false`가 되어 다음엔 쓰지 않는다.
- `phone_slips`(V1357): 코디 손이 막힌 동작(원장 2026-12-31). `user_id`·`app_package`·`action`·`outcome`·`target`·`seen_on`(서울 날짜) 한 줄에 `times`를 더하고 `last_at`을 남긴다. `target`은 20자 이하 단추 이름만(긴 숫자·메일은 가림), 대화·연락처·메일 앱은 비운다. 화면 글·사진·넣은 글·주소는 담지 않는다.
- `phone_rules`(V1357): AI 비서가 남긴 요령. `user_id`·`app_package`(빈 값=모든 앱)·`rule_text`(≤300)·`created_at`·`updated_at`. 본인 비서에게만 보인다. 지우면 행을 지운다.
- `phone_checks`(V1357): 예전에 되던 일의 시험. (`user_id`,`name`) 유일·`steps_json`(동작 묶음)·`expect_text`(끝났을 때 보여야 할 글)·`last_ok`·`last_stop`·`ok_count`·`fail_count`·`last_ran_at`. 같은 이름으로 다시 남기면 결과는 다시 모름.
- **보관 기간(원장 승인 2026-12-13, V1227)**: 비서방 글(`assistant_room_posts`, `RELAYED` 포함)은 쓴 뒤 1년(`buildit.retention.assistant-room-posts-days`, 기본 365)이 지나면 `RetentionCleanup`(패키지 `domain.retention`, 매시간)이 물리 삭제한다. 첨부 행은 FK CASCADE로 함께 지워지고, 저장소에 남은 첨부 파일(30일 자동 삭제가 실패한 것)도 지운다. 방(`assistant_rooms`)·링크는 남긴다. `reply_to`·`assistant_tasks.task_post_id`·`result_post_id`는 FK가 없어 지운 글을 가리킬 수 있다(화면은 빈 결과로 처리). 지우기는 `created_at` 인덱스(`idx_assistant_room_post_created`)로 1,000줄씩, 한 번에 100묶음까지 나눠 한다.

## 코디 비서들에게 묻기 — codi_ask_runs / codi_ask_answers (V1231, 원장 지시 2026-12-13)

원장 질문 하나를 휴대폰의 비서 앱 여러 곳에 보내고 비서방에 올라온 답을 모아 코디가 종합 의견을 쓴다. Entity `CodiAskRun`·`CodiAskAnswer`(패키지 `domain.assistantroom`), 서비스 `CodiAskAssistants`, 규칙 `CodiAsk`. 상세: [docs/codi/CODI_ASK_ASSISTANTS_r1.md](codi/CODI_ASK_ASSISTANTS_r1.md).

- `codi_ask_runs`(묻기 한 번): `id` PK, `owner_user_id`(원장 계정, FK 없음), `academy_id`, `room_id`·`question_post_id`(비서방 방·질문 글, **FK 없음** — 방을 지워도 통계가 남게), `code` VARCHAR(12)(질문 표시 `#질문-{code}`, 6자리 16진), `request_id` UUID(승인 카드 재시도 멱등), `question` VARCHAR(1000) NULL, `category` VARCHAR(24) NULL(코디가 붙인 분류 slug: general·research·writing·study·academy·planning·tech·life·other), `status` ASKING·SUMMARIZING·DONE, `wait_seconds`·`cap_seconds`(만든 때의 기다림·상한), `summary_text` TEXT NULL(종합 의견), 시각 `created_at`·`first_dispatch_at`·`first_answer_at`·`all_answered_at`·`summary_started_at`·`summary_done_at`·`texts_cleared_at`(모두 UTC). UNIQUE(`owner_user_id`,`request_id`), UNIQUE(`owner_user_id`,`code`), INDEX(`owner_user_id`,`created_at`), INDEX(`created_at`).
- `codi_ask_answers`(비서 한 곳): `id` PK, `run_id` FK → `codi_ask_runs` **ON DELETE CASCADE**, `assistant_id`·`assistant_name`(비서 목록 id·이름), `route` HELPER·HANDOFF·RELAY(코디 도우미가 앱에 대신 묻고 답을 옮김 — V1236에서 검사 조건에 추가), `state` WAITING·SENDING·SENT·HANDOFF·STOPPED·ANSWERED·TIMEOUT, `note` VARCHAR(300) NULL(넘기기 까닭·도우미가 멈춘 까닭), `dispatch_started_at`·`sent_at`, `answer_post_id`(비서방 답 글, FK 없음 — 답 본문은 이 표에 없다)·`answered_at`·`answer_seconds`(보내기 시작부터, 없으면 묻기 시작부터)·`answer_length`, `adoption` ADOPTED·PARTIAL·NOT_USED NULL + `adoption_reason` VARCHAR(200)(종합 의견에서의 채택), `rating` UP·DOWN NULL(원장 👍/👎), `late_noticed`(종합 뒤 늦은 답을 알렸는가). UNIQUE(`run_id`,`assistant_id`), INDEX(`assistant_id`).
- **CRUD**: 만들기 — 원장이 코디 승인 카드 [비서들에게 묻기]를 누를 때만(서버). 고치기 — 서버가 상태·시각·채택을 적고, 원장은 화면에서 👍/👎만 바꾼다(지우기 포함). 삭제 — 화면에 없음(통계 보존). 다른 계정의 묻기는 404.
- **답 판정**: 비서방 글 중 서버가 정한 글쓴이 표지(링크 이름·MCP 클라이언트 계열·「· 코디 전달」)가 그 비서와 맞는 글만 답으로 본다. 글쓴이가 스스로 밝힌 이름은 쓰지 않는다.
- **보관(원장 지시 2026-12-13)**: 글 없는 통계 칸(상태·시각·초·길이·채택 구분·평가·분류)은 계속 둔다. 글(`question`·`summary_text`·`note`·`adoption_reason`)은 비서방 글 1년 규칙(`buildit.retention.assistant-room-posts-days`)과 같이 `RetentionCleanup`이 비우고 `texts_cleared_at`을 적는다(`created_at` 인덱스로 1,000줄씩).
- 통계는 원장 본인만 본다(`GET /api/codi/ask/stats`). 공개하려면 충분한 표본·공개한 방법·원장 승인이 필요하다.
- 번호: 병합 순서상 V1229(#1780)·V1230 다음이라 V1231. 새 표 2개만 더하므로 1단계로 끝낸다.

## 비서방 맡긴 일·서버 작업 사용량 — assistant_tasks / server_task_usage (V1222)

- `assistant_tasks`(Entity `AssistantTask`, 서비스 `AssistantTaskBoard`): `id` PK, `owner_user_id` BIGINT, `room_id` FK → `assistant_rooms` ON DELETE CASCADE, `task_post_id` BIGINT(맡긴 글), `code` VARCHAR(12)(`#작업-<code>`, `(owner_user_id, code)` UNIQUE), `assignee` VARCHAR(20), `instruction` VARCHAR(1000), `expected_output` `TEXT`·`FILE`·`LEDGER_FILE`(CHECK), `status` `REQUESTED`·`IN_PROGRESS`·`DONE`·`FAILED`·`TIMED_OUT`(CHECK), `result_post_id` BIGINT NULL, `request_id` VARCHAR(36)(`(owner_user_id, request_id)` UNIQUE), `due_at`, `created_at`, `updated_at` DATETIME(6)(UTC). CRUD: 만들기(MCP `assistant_task_assign`)·읽기·상태 변경(보냄·그만두기·답글 자동 완료·시간 초과). 수정·삭제 API 없음 — 방을 지우면 함께 삭제.
- `server_task_usage`(서비스 `ServerTaskUsage`): `job_id` PK FK → `coord_jobs`, `user_id`, `input_tokens`·`output_tokens`·`cache_read_tokens`·`cache_write_tokens` BIGINT, `steps` INT, `cost_krw` DECIMAL(12,2), `created_at`, `updated_at`. 인덱스 `(user_id, created_at)`(월 합계). 단계마다 더하기만 한다.
- `coord_jobs.kind=SERVER_TASK`(서비스 `ServerTaskService`): `business_id=0`, `plan_json` `{academyId, action, type(LEDGER|WIKI), title, instructions, source, grant, role}`, `result_json` `{summary, approvals}`. 상태 queued → running → completed/failed. 이벤트 actor `SERVER`.
- `AssistantRoomService`는 새 글을 저장하면 `AssistantRoomPosted(roomId, postId)` 이벤트를 낸다(맡긴 일 완료 판정용).
- 비서 앱 방문(`CodiAssistantVisits`, 테이블 추가 없음): 15분마다(`codi.assistant-visit.every-ms`, 서울 7~23시, `codi.assistant-visit.enabled`) 휴대폰이 놀고 있으면(홈 화면·코디, 진행 중 휴대폰 일 없음) 링크형 비서(피클·Grok·Perplexity·Gemini) 앱에 맡긴 일을 사용자당 한 건씩 처리한다. `REQUESTED`는 앱을 열어 지시서를 남기고(미리 승인된 보내기 `SendGrant`) `IN_PROGRESS`로 바꾸며(`AssistantTaskBoard.sentByCodi`), `IN_PROGRESS`는 30분 간격으로 다시 들러 답을 읽어 `#작업-code` 답글(`RELAYED`)로 비서방에 옮겨 완료시킨다.

## 학교별 적중 리포트 (V1162)

- `hit_reports`는 `easy_businesses` 소속 시험 정보, 분석 및 준비 요약, 3명 이상인 선택 집계 JSON, `ALL`/`RANGE` 기준과 사유, `DRAFT`/`CONFIRMED` 상태, 확정자·시각 및 리비전을 저장한다. `share_token`은 nullable unique이며 소프트 삭제와 회수 시 비운다.
- `hit_report_items`는 리포트 내 문항 번호가 유일하다. 문항 유형, 평가 요소 요약, 기준 포함 여부, 원장이 확정한 판정·근거 및 판정자·시각을 저장한다. 제안 판정·회차·번호·유형은 별도 칼럼으로 저장한다. 시험·예상문제의 원문을 저장하는 칼럼은 없다.
- `hit_report_events`는 판정·기준 변경 전의 값과 수정자 및 시각, 공유 회수 및 삭제 기록을 보존한다. 2026-12-15부터 확정 뒤 내신 Wiki 등록 결과도 `WIKI_ANALYSIS`(확정 분석)·`WIKI_PAST_EXAM`(기출 원본, 리포트당 한 번) 행으로 남긴다(previous_value에 Wiki 자료 id). 문항·기준 변경은 리포트 행 잠금 안에서 상태와 공유 토큰을 함께 갱신한다.
- 기준 적중률은 기준 문항 중 확정된 `SAME` 및 `SIMILAR`만 분자로 삼는다. `RANGE`에는 시험 전체 대비 적중률을 추가한다. 분모가 0인 비율은 표시하지 않는다. 범위 밖 문항을 포함해 `UNVERIFIED`가 하나라도 남으면 발행할 수 없다.

## 정부 지원 공고 (V1163)

- `gov_support_announcements`는 기업마당 공식 API(`source=BIZINFO`)에서 받은 공고다. `(source, external_id)`가 유일하다(`external_id`=`pblancId`). 제목, 절대 주소 `url`, 소관·수행 기관, 신청 기간 원문과 파싱된 `apply_end_date`(상시·예산 소진 시는 NULL), 대상, HTML을 지운 2,000자 이하 요약, 분야, 해시태그, 등록 시각을 저장한다.
- `matched_profiles`(`ACADEMY`·`STARTUP` 쉼표 목록)와 `match_keywords`는 서버 규칙 매칭 결과다(LLM 없음, 키워드는 `GovSupportMatcher` 상수가 단일 출처). 매칭되지 않거나 제외된 공고는 NULL이며 코디 도구에 나오지 않는다. 매칭은 후보일 뿐 자격 판정이 아니다.
- 같은 공고가 다시 오면 본문 필드·매칭과 `last_seen_at`만 갱신하고 `first_seen_at`은 유지한다(upsert). 사용자가 만들거나 고치는 객체가 아니며, 마감 후 180일이 지난 공고는 수집 스케줄(월·목 07:10 KST)에서 물리 삭제한다.
- `gov_support_collection_runs`는 수집 1회의 시작·종료 시각, 받은 건수, 새 건수, 결과(`OK`/`FAILED`/`SKIPPED`)와 실패 사유를 남긴다. 키(`BIZINFO_API_KEY`)가 없으면 `SKIPPED`·`skipped: no key`다. 인증키와 키가 든 요청 주소는 저장하지 않는다(사유의 `crtfcKey`는 가린다).

### 내신 Wiki의 학교 시험 과목

작업공간별 SQLite에서 학교 자료·완성본·Digital Twin·수업 인사이트·생성 문항·생성 시험·원자료·주간 시험에 `subject`를 보관한다. 이전 행의 기본값은 영어다. 원자료 식별 키, 생성 시험 external_id 및 주간 회차의 버전 키에 과목을 포함한다.

### 코디 첫 세팅의 수납 계좌

V1166에서 `easy_businesses`에 선택 입력인 `billing_bank_name`, `billing_account_no`, `billing_account_holder`를 추가한다. 세 값은 한 계좌로 함께 저장한다. V1200은 `billing_account_effective_at`과 `pending_billing_bank_name`, `pending_billing_account_no`, `pending_billing_account_holder`, `pending_billing_effective_at`을 모두 nullable로 추가한다. 기존 학원 설정의 등록 계좌는 현재 계좌로 이어진다. 기존 청구 링크의 계좌를 등록 계좌로 가져오지 않는다.

원장의 비밀번호와 계정 이메일 알림을 확인한 변경 요청은 등록 시각부터 24시간 대기한다. 적용 전에는 기존 계좌가 유효하고 원장은 요청을 취소할 수 있다. 적용 시각부터 새 계좌를 조회·발급에 사용한다. 이후 다음 변경을 등록할 때 기존 대기열의 적용 계좌를 현재 계좌로 정리한다. 청구 링크의 발급 당시 계좌는 보존한다. 계좌가 현재 등록과 달라진 링크는 공개 화면에서 원장 확인 대기로 표시한다.

### 코디 받은 자료함 (V1167)

`codi_inbox_items`는 소유자, 서버가 정한 학원(학생은 NULL), 분류, 제목·메모, 보낸 클라이언트, 파일명, 저장소 키와 수신 시각을 기록한다. 상태는 PENDING에서 사용 승인 시 USED, 버리면 DISCARDED로 바뀐다. 버린 지 30일 후 원본을 정리하고 저장소 키를 비운다. 제작 승인 시 기존 작업 ID, 채점 승인 시 사용 목적을 기록한다. 파일 바이트는 FileStorage에 둔다.

재원생 코디(2026-12-20)의 「학교 자료 올리기」·「수행평가 기록」도 이 표에 들어간다: 소유자 = 학생 학원(`academy_easy_business_links` → `academies.tutor_user_id`)의 원장, `client_name` = 학교 자료는 `student-codi:{student_id}`(학생이 자기 자료 목록·원장 확인 전 취소에 씀, 하루 60장까지), 수행평가 기록은 `student-codi-coach:{student_id}`(학원 관리용, 학생 목록·취소에서 빠짐). 스키마 변경 없음.

`codi_inbox_addresses`는 학원당 하나의 수신 주소·원장·일별 수신량을 관리한다. `codi_inbox_mail_receipts`는 SES 메시지 ID와 처리 시각으로 중복 전달을 막는다.

### 학부모 공지 읽기 링크 (V1179)
`parent_notice_drafts.body`는 VARCHAR(1000)이다. 별도 `parent_notice_links`는 명시적 공유마다 무작위 토큰의 SHA-256, 초안 FK, 공유 당시 학원명, UTC 만료시각을 저장한다. 초안 저장은 링크를 만들지 않는다. 링크 폐기는 해당 초안의 링크만 삭제하며 원본 공지는 보존한다.

### 코디 대화 이력 (V1180)
codi_agent_rooms는 사용자와 서버에서 조회한 학원 조합마다 한 개의 대화방을 둔다. V1216~V1218(원장 결정 2026-12-11 「새 대화」): 방 안에 대화가 여럿 있다. `codi_agent_rooms.conversation_id`(nullable)는 지금 이어 가는 대화이고 NULL이면 예전 대화(= 방 id)다. `codi_agent_turns.conversation_id`(NOT NULL, 기존 행은 방 id로 채움, 인덱스 `(room_id, conversation_id, id)`)는 턴이 속한 대화다. 앱 메뉴 「새 대화」 뒤 첫 요청은 새 대화 id를 만들고, 대화 id를 보낸 요청은 그 대화를 이어 가며, 둘 다 지금 대화를 바꾼다. 화면에는 그 대화의 턴만 보이고, 모델에는 방 전체(모든 대화)의 최근 턴과 방 요약이 시간 순으로 간다(원장 결정 2026-12-14 「새 대화도 기억하기」 — 2026-12-11의 대화별 분리를 되돌림). 별도 대화 표는 두지 않는다(턴이 남은 대화만 목록에 보인다). 대화 삭제 정책은 기존과 같다(글만 물리 삭제, 날짜 또는 대화+날짜 단위). `academy_id=0`은 업무 공간 없는 개인 비서(초대 가입했지만 원장 학원이 없는 계정)의 대화방이다(학원 id는 1부터, FK 없음). 이 방에는 grant_id가 없어 학원 도구가 붙지 않는다. grant_id는 코디 전용 OAuth 동의 식별자다. inflight_id와 inflight_until은 모델 응답을 기다리는 동안 DB 잠금을 놓고 중복 처리를 방지한다. codi_agent_turns는 대화방별 질문·답변·모델·요청 식별자와 만료 전 승인할 도구 인수를 보관한다. 승인 또는 폐기한 인수는 지운다. V1223의 nullable JSON 컬럼 `phone_card`에는 그 턴의 휴대폰 카드 하나(`{id,type:PHONE_ACTION,summary,status,phone{app,action,target,message,record,when?,minutes?,subject?}}`)를 저장해 다시 그려도 카드로 복원한다(만료 없음, 실행은 사용자가 버튼을 누를 때만). 번호·주소는 카드 값에 들어가지 않는다(`CodiPhoneAction.noContacts`). 기존 행은 NULL이다. V1234의 nullable JSON 컬럼 `memory_cards`에는 그 턴에 자동 압축이 바로 저장한 기억의 「기억했어요」 카드 목록(`[{id(기억 카드 id),type:MEMORY_SAVED,summary,choices[{id:항목,label:취소}],status:saved,previous?{category,subject,note}}]`)을 저장해 다른 앱에 갔다 돌아와 다시 그려도 카드와 [취소]가 남는다(2026-12-14 원장 실사용). 내용은 그 턴 대화에서 고른 것이며 연락처·계좌 항목은 애초에 자동 저장되지 않는다. 다시 그릴 때 지금 기억(`codi_person_memories`)과 맞춰 그대로면 [취소]를 두고, 지웠거나 이전 값으로 돌아갔으면 `status=cancelled`(「취소됨」), 그 뒤 고쳤으면 `status=changed`로 선택지 없이 보인다. 카드 행을 따로 고치지 않으며 기존 행은 NULL이다. V1194의 nullable JSON 컬럼 `view_cards`에는 실제 도구 결과에서 추린 보기 카드(가린 학생 이름·출결 상태·시각·집계 등)를 저장한다. 조회 때 NULL은 빈 카드 목록으로 복원한다. V1183의 tool_steps에는 호출 순번·표시용 도구명·처리 상태·결과 건수 또는 정해진 안내만 담는다. 기존 행은 NULL이다. 사진 원본과 MCP 접근 토큰은 이 테이블에 저장하지 않는다. V1226의 `codi_agent_turn_images`(id, room_id, turn_id FK→`codi_agent_turns.id` ON DELETE CASCADE, position, media_type, bytes MEDIUMBLOB, created_at; UNIQUE(turn_id, position), INDEX(room_id, turn_id))는 다음 턴에서 모델이 지난 사진을 다시 보게 하려고 모델에 보낸 크기(긴 변 1600px 이하 JPEG 등)의 사진만 방마다 가장 최근 3장까지 둔다(2026-12-13 원장 실사용). 새 사진이 저장되면 그보다 오래된 사진은 바로 물리 삭제하고, 턴을 지우면 함께 지워진다. 원본 파일·파일 이름은 두지 않는다. 모델에는 지금 대화의 최근 10턴 안의 사진만 그 턴의 사용자 차례에 다시 붙고, 그 밖의 지난 사진은 「이번 요청에 들어 있지 않음, 그 턴의 답은 첨부를 실제로 보고 쓴 기록」 한 줄로 가며, 남은 사진은 모델이 코디 턴 전용 읽기 도구 `recent_attachment_view`로 골라 다시 본다(2026-12-13 2차 실사용, 보관 장수·삭제 규칙은 같다). 카드를 누른 턴(「승인」·「초안 취소」)의 reply 끝에는 모델용 서버 기록 한 줄(무엇을 승인·취소했고 결과 상태·jobId)이 저장되고 화면에서는 뗀다. 대화 이력은 앱 재실행 뒤에도 원장 본인 화면에서 이어진다. 승인 초안의 기존 JSON에 처리 모델·요청 시작 시각·중간 승인 횟수를 담아 다음 승인으로 잇는다. 완료·승인·취소·실패 시 기존 앱 활동 로그에 모델, 결과, 서버로 들어온 승인·취소 클릭 수, 경과 밀리초를 기록한다. 활동 로그에는 사용자 식별자·도구 인수·대화 원문을 담지 않는다.

V1196의 `attachment_sources`는 보낸 첨부 순서대로 받은 자료함 UUID 또는 직접 첨부를 뜻하는 null을 담는다. 사진·PDF 본문, 축소본, 원래 파일명은 이 컬럼에 저장하지 않는다. 기기의 전송 전 초안은 24시간, 전송 후 축소 미리보기는 7일 동안 같은 사용자에게만 제공한다.


PC 코디의 문답(2026-12-25, 스키마 변경 없음)도 같은 방의 `codi_agent_turns`에 `model='PC 코디'`, 대화 id는 방마다 하나(`nameUUIDFromBytes("codi-pc:"+방 id)`)로 쌓인다. 휴대폰 코디의 지금 대화는 바뀌지 않고, 최근 턴·요약·기억·지난 대화 삭제는 다른 턴과 같다.

### 코디 결석 알림 예약 (V1181)

`codi_absence_schedules`는 (원장, 학원)마다 서울 시각의 일일 알림 하나를 보관한다. `minute_of_day`는 자정부터 센 분, `next_run`은 다음 조회 시각이다. 완료 후 `reported_at`과 `absent_count`에 마지막 조회 시각과 서로 다른 결석 학생 수를 함께 저장한다. 해제하면 해당 예약과 마지막 집계를 삭제한다. 원 출결 기록은 기존 출결부에 있다.

### 코디 자동 압축 요약 (V1201)

- `codi_agent_compactions`는 코디 대화마다 한 행이다(V1218부터 기본키 `conversation_id`, 예전 대화는 방 id. 그 전에는 방마다 한 행). `room_id`는 FK(방 삭제 시 CASCADE)와 인덱스로 남는다. 2026-12-14부터 코디 대화가 새로 저장하는 요약은 방마다 한 행으로, `conversation_id`=방 키(`UUID.nameUUIDFromBytes("codi-room-summary:"+방 id)`, `CodiCompaction.roomKey`)이며 방의 모든 대화의 턴을 요약한다(스키마 변경 없음). 방 키 행이 아직 없으면 예전 대화 행(방 id)을, 그 범위 안에 다른 대화의 턴이 없을 때만 이어 쓴다. 대화별로 저장된 다른 행은 읽지 않고 남겨 둔다(방·날짜 삭제 때 함께 지운다). `through_turn_id` 이하의 `codi_agent_turns`를 같은 모델이 요약한 글(`summary`), 요약한 공급자(`model`), 갱신 시각을 둔다. 방을 지우면 함께 삭제된다(FK CASCADE).
- 요약 뒤에 쌓인 턴의 추정 토큰이 `codi.compact.trigger-tokens`(기본 100,000) 또는 64문답을 넘으면 최근 `keep-turns`(16)문답·`keep-tokens`(30,000) 안쪽만 원문으로 두고 앞부분을 요약에 합쳐 이 행을 덮어쓴다. 모델 입력 순서는 시스템 → 요약 → 최근 턴이다.
- 요약은 모델에 보내기 전 기존 providerPrivacy·자격 정보 제거를 거친 글로 만들고, 저장 전에 다시 연락처·계좌·자격 정보를 가린다. 원문 대화(`codi_agent_turns`)는 압축으로 지우지 않는다.
- 원장이 대화를 모두 지우면 이 행을 물리 삭제한다. 날짜별로 지울 때는 지운 대화가 요약 범위(`through_turn_id` 이하)에 있으면 물리 삭제한다. 다음 호출에서 남은 대화로 다시 요약한다. 기억 카드(`codi_person_memories`)는 남는다.
- 압축 때 모델이 고른 오래 남길 사실(최대 3개: 선호·운영 규칙·반복 지시·사람·관계·호칭·말투 예시·자주 쓰는 표현·판단 기준·목표)은 승인 카드 없이 **바로** `codi_person_memories`에 저장한다(원장 결정 2026-12-10, 「승인된 것만 기록」의 예외: 기억은 업무 기록이 아니라 사용자를 아는 것이고 언제든 취소·삭제할 수 있다). 답 아래 「기억했어요: 대상 · 내용」 줄의 [취소]는 새 카드면 물리 삭제하고, 기존 카드를 갱신한 경우면 카드에 담긴 이전 값으로 되돌리며(카드는 V1234 `codi_agent_turns.memory_cards`에 턴과 함께 저장돼 다시 그려도 남는다), 기억 화면에서 언제든 보고·고치고·지울 수 있다. 같은 항목·대상 카드가 있으면 새 카드를 만들지 않고 그 카드를 갱신한다. 연락처·계좌·꺼진 항목·기존 검사(긴 숫자·주민번호·비밀값)에 걸린 값·학생 성적 원문은 저장하지 않는다. 목표(반복해서 바라는 목표·고민)는 OWNER 항목 안에 대상 「목표 · 짧은 이름」으로 둔다(따로 켜고 끄는 설정 없음).
- V1242 `codi_scraps`(id VARCHAR36 PK, owner_id FK→users ON DELETE CASCADE, academy_id(0=개인, FK 없음), source_app, title VARCHAR200, summary TEXT, has_image, created_at; INDEX(owner_id, academy_id, created_at))와 `codi_scrap_images`(scrap_id PK FK→codi_scraps ON DELETE CASCADE, jpeg MEDIUMBLOB)는 코디 스크랩이다(원장 2026-12-16 「인스타·스레드·유튜브에서 좋은 글을 시키면 캡처해서 기억」). 휴대폰 작업 두뇌가 `phone_keep(title, summary)`를 부르면 그 걸음의 화면 JPEG(900KB 이하만, 넘거나 캡처를 막는 앱이면 글만)과 요약을 남긴다. 시킨 말이 곧 승인이라 따로 묻지 않는다. 대화에서 「저장해 둔·스크랩·기억해 둔…」을 물으면 낱말이 맞는 것부터 최근 5건 요약이 기억 자료 뒤 `[코디 스크랩]`으로 모델에 간다. 삭제는 원장 본인만, 물리 삭제(사진 함께). 비밀번호·연락처·계좌는 요약에 넣지 않도록 두뇌 지시에 둔다. 코디 대화 도구 `codi_document_make(title, body)`(코디 대화 턴 전용)는 정리한 글을 `source_app='코디 문서'`로 같은 표에 남긴다(본문 2만 자까지, 대화 자료로 붙일 때는 4천 자로 자른다). 한글 파일은 따로 저장하지 않고 받을 때 시험지 틀(`exam-hwpx/base.hwpx`)의 글꼴·문단 모양으로 제목+문단을 새로 쓴다(`CodiHwpx`).
- V1258 `codi_member_consents`(id BIGINT PK, user_id FK→users ON DELETE CASCADE, notice_version INT, improve_ok·report_ok·train_ok BOOLEAN, answered_at DATETIME(6); INDEX(user_id, id))는 카페 감사회원의 사용 기록 이용 동의다(원장 2026-12-22). Entity `CodiMemberConsent`. 답할 때마다 새 줄을 쌓고(수정·개별 삭제 없음, 바꾼 이력이 증빙) 가장 최근 줄이 지금 상태다. 회원 대화를 개선·신청 자료·학습에 쓰기 전에 해당 칸이 true인지 이 표로 확인한다. 계정을 지우면 함께 지워진다.
- V1261 `codi_jipijigi_records`(id BIGINT PK, user_id FK→users ON DELETE CASCADE, assistant VARCHAR(80), kind `SEARCH`|`RESULT`, question VARCHAR(400), knowledge_ids VARCHAR(200), outcome `해결됨`|`아직`|NULL, note VARCHAR(1200), created_at DATETIME(6))는 연결한 비서(뮤즈·제미나이 등)가 지피지기에서 찾은 질문과 해결 결과다(원장 2026-12-23). Entity `JipijigiRecord`. 글은 가린 뒤 저장한다. 관리자 자신의 연결과, 현재 안내문(버전 2)으로 `improve_ok`에 동의한 회원만 쌓는다. 회원이 「코디 고치기」를 빼면 그 회원의 줄을 지우고, 3년이 지난 줄과 마지막 동의에서 3년이 지난 회원의 줄은 다음 저장 때 지운다. 회원 기록은 처리방침 시행일인 2026-12-30(한국 시각)부터 쌓는다. 지피지기 자료에는 자동으로 넣지 않는다.
- V1259 `codi_member_phones`(user_id BIGINT PK FK→users ON DELETE CASCADE, enabled BOOLEAN 기본 false, apps TEXT(JSON `{패키지: 이름}`), updated_at DATETIME(6))는 회원용 코디 손 설정이다(원장 2026-12-22). Entity `CodiMemberPhoneSetting`. 회원이 「허용」을 누르면 줄이 생기거나 바뀌고, 「끄기」는 enabled=false로 두되 고른 앱은 남긴다. 줄이 없으면 꺼진 것이다. 은행·카드·간편결제·설정·설치 앱은 저장할 때와 읽을 때 모두 뺀다. 원장·관리자 휴대폰은 이 표를 쓰지 않는다. 계정을 지우면 함께 지워진다.
- V1243 `codi_phone_surveys`(user_id BIGINT PK FK→users ON DELETE CASCADE, survey_enc MEDIUMBLOB NOT NULL, galaxy_ai_enc BLOB NULL, collected_at DATETIME(6) NOT NULL, galaxy_ai_at DATETIME(6) NULL)는 코디 「휴대폰 알아보기」다(원장 2026-12-18 「설치하면 사용자 동의 하에 휴대폰 내장 기능과 삼성 AI 기능을 익혀 기억하고 세븐에게 보내기」). Entity `CodiPhoneSurvey`. 사용자가 동의 카드(처음 설치 뒤 한 번, 코디 앱 판이 바뀌면 다시, 설정 「휴대폰 알아보기」)의 「알아보기」를 눌렀을 때만 코디 앱이 기종·Android·One UI 판·홈 화면 앱 이름과 패키지·내장 앱 표시를 보낸다. 사용자당 최신 한 벌을 바꾸고(생성·교체), 본인만 읽고, 「알아본 내용 지우기」는 물리 삭제다. 값은 JSON을 AES-GCM 암호문으로만 두며 추가 인증 데이터에 용도(`codi-phone-survey/v1`·`codi-phone-survey-galaxy/v1`)와 사용자 id를 묶는다. 삼성 휴대폰이고 코디 손이 연결돼 있으면 서버가 읽기 전용 휴대폰 작업(설정 → Galaxy AI 목록 화면만 넘기며 기능 이름·켜짐/꺼짐 읽기, 하위 메뉴·스위치·설정 변경 금지)을 한 번 시키고, 끝나면 「기능 이름: 켜짐/꺼짐」 줄을 최대 30개 `galaxy_ai_enc`에 둔다. 두뇌에는 600자 이하 요약(기종·OS·삼성 여부·내장 앱·Galaxy AI·AI 비서 앱·설치 앱 수)만 간다: 코디 대화는 이번 턴 맥락 블록 맨 앞(`[이 휴대폰]`), 휴대폰 작업 두뇌는 목표 글 뒤(`PhoneProfile`). 앱 목록은 다른 비서·외부로 보내지 않는다.
- 할 줄 아는 것(2026-12-14, 스키마 변경 없음): 승인 카드가 성공하거나 휴대폰 작업이 끝까지 되면 코디가 성공한 길을 OWNER 카드(대상 「할 줄 아는 것 · 짧은 이름」, 내용은 서버 고정 문구, 휴대폰은 마지막으로 본 앱 이름만)로 바로 저장하거나 같은 대상 카드를 갱신한다(`CodiMemories.learn`, 대화 저장 확정 뒤 별도 트랜잭션). 사람 이름·금액·화면 글은 넣지 않고 기존 검사를 그대로 거친다. 기억 자료에는 최근에 갱신한 10개만 간다. 했던 일 기록은 따로 저장하지 않고 `codi_agent_turns`(질문·`tool_steps`·`decisions`·`phone_card`·결정 기록 줄)에서 요약 범위(`through_turn_id` 이하)에 들어간 일한 턴만 최근 8줄로 만들어 이번 턴 맥락에 붙인다.

### 코디 사람별 기억 (V1182)

- 기억 표의 `academy_id`도 업무 공간 id다. 개인 비서는 `0`으로 저장한다(사용자별로 owner_id가 달라 섞이지 않음).
- `codi_person_memories`는 원장·학원·항목별 카드다. 대상 이름은 표시용이며 카드 UUID로 수정·삭제한다. 내용은 매번 새 nonce로 암호화하고 학원·원장·카드·항목을 AES-GCM 추가 인증 데이터에 바인딩한다. 카드 삭제는 물리 삭제한다.
- `codi_memory_choices`는 원장·학원·항목별 변경 이력이다. 최신 행을 적용한다. 켤 때 동의한 문구 버전과 시각을 남긴다. 이력이 없으면 습관·일정과 학생 특징·학습 기록만 켜진다. 끈 뒤 남겨 둔 카드는 다음 요청의 모델 문맥에서 제외한다.

### 코디 금고 (V1190)

원장이 「코디 기억 설정」에서 켠 항목만 저장하는 학원(academy) 단위 금고다. 값은 서버 키(`CODI_VAULT_KEY`, base64 32바이트) AES-256-GCM 암호문만 DB에 두고, AAD에 `학원·종류·항목 id`를 묶어 다른 학원 행으로 옮기면 열리지 않는다. 주민등록번호 꼴 입력은 어느 칸이든 거부한다. 카드 CVC·카드 비밀번호는 받지 않는다.

- `codi_vault_settings`: 학원당 한 행. `password_enabled`·`card_enabled`·`certificate_enabled`(기본 FALSE, 행이 없으면 모두 꺼짐). 꺼진 종류는 저장·PC 사용이 막힌다(이미 저장된 항목은 남고 「사용 꺼짐」으로 보인다).
- `codi_vault_items`: `kind`(PASSWORD·CARD·CERTIFICATE), `label`(예: 홈택스), `hint`(화면용 가림 값: 아이디 앞 두 글자, 카드 끝 4자리, 인증서 파일 수), `expires_on`(카드 유효기간 말일·인증서 만료일), `key_version`, `cipher_text`(봉투 base64: 버전 1바이트 + nonce 12바이트 + 암호문·태그). 암호문 안: 비밀번호=`loginId·password`, 카드=`number·expiry`, 인증서=`password·files[{name,base64}]`. 삭제는 물리 삭제.

LG 청소기 열쇠는 학원별로 기존 `codi_vault_items`에 한 건을 저장한다. 종류는 `LG_PAT`, 사이트는 `LG_THINQ`다. 학원 행을 잠근 뒤 저장·교체하며 AES-GCM AAD에 학원·종류·항목 ID를 묶는다. `hint`에는 저장 여부와 끝 네 자리만 둔다. 학원 PC와 대화용 금고 사실 목록에는 제공하지 않는다. 기존 VARCHAR 컬럼을 그대로 사용한다.

- `codi_vault_events`: SAVE·USE·DELETE·DELETE_ALL·SETTING·DEVICE_ADD·DEVICE_REMOVE 기록. 항목 id·종류·이름·목적(`purpose`, 예: HOMETAX_FILL)·PC 작업 id·행위자(`USER:{id}` / `DEVICE:{PC 이름}`)만 남기고 값은 남기지 않는다. 전체 삭제 뒤에도 남는다.
- `codi_vault_devices`: 금고 값을 받을 수 있는 학원 PC. 발급 때 한 번만 보여 주는 열쇠(`cv_…`)의 sha256만 `token_hash`에 둔다. 연결 해제·전체 삭제 시 `revoked_at`.
- 인증서 만료 알림: 만료 30일 이내(지난 것 포함) 인증서를 `alerts`로 계산한다(저장 없음). 코디가 먼저 말 걸기에서 이 값을 쓴다.

#### 내 정보·로그인 유지 (V1191)

원장 원칙 「정보를 저장해 두어야 편하고, 편해야 매일 쓴다」 — 한 번 알려 준 것은 다시 묻지 않는다. 저장 방식은 위 금고와 같다(AES-256-GCM, 학원 격리, 화면엔 가린 힌트, 평문은 학원 PC 워커만).

- `codi_vault_items` 추가 칸: `field`(PROFILE 칸 이름), `site`(SESSION 사이트 호스트), `expires_at`(SESSION 만료 시각), `updated_at`(덮어쓴 시각). `kind`에 `PROFILE`(내 정보)·`SESSION`(로그인 유지) 추가. 켜기/끄기 3종(`codi_vault_settings`)과 무관하게 저장된다.
  - PROFILE: 칸마다 한 행(OWNER_NAME·OWNER_PHONE·EMAIL·ACADEMY_NAME·ACADEMY_ADDRESS·ACADEMY_PHONE·BUSINESS_NUMBER·BUSINESS_TYPE·TAX_EMAIL·ORDER_MEMO), SHIPPING_ADDRESS만 최대 5행. 암호문 안 `{field, value}`. 수정은 **같은 행 덮어쓰기**(같은 id·AAD로 다시 봉인, 이벤트 UPDATE). 값은 다시 보여 주지 않는다.
  - SESSION: 사이트마다 한 행. 암호문 안 Playwright storageState(cookies·origins). `expires_at` = min(가장 늦은 쿠키 만료, 저장 시각+90일). `created_by`=0(학원 PC가 저장). 만료 행은 매시간 정리(이벤트 EXPIRE)하고, 꺼낼 때 만료면 바로 지운다.
- `codi_vault_sites`: 학원·사이트당 한 행(값 없음). `keep_login`(기본 TRUE, 끄면 저장된 SESSION 즉시 삭제·이후 저장 안 함), `offer_state`: NULL → PENDING(첫 저장) → SHOWN(앱에 한 번 보여 줌) → YES/NO. NO면 SESSION 삭제 + `keep_login`=FALSE.
- 이벤트 추가: UPDATE·SESSION_SAVE·SESSION_OFF·EXPIRE·KEEP_ON·KEEP_OFF·OFFER_YES·OFFER_NO. 「내 정보」 읽기는 `kind=PROFILE`, `label="내 정보 n칸"`인 USE 한 줄.
- 코디(Claude) 사실(`codiFacts`): 「내 정보 저장됨: 원장 이름, 사업자번호…」(칸 이름만), 「홈택스 로그인 유지 중(2027-03-07까지)」. 값·쿠키는 넣지 않는다.
- 전체 삭제는 PROFILE·SESSION 행과 `codi_vault_sites`도 지운다.

#### 열쇠 한곳 (V1211)

근거: [codi/KEYS_ONE_PLACE_r1.md](codi/KEYS_ONE_PLACE_r1.md). 서버 API 열쇠·비밀값·비공개 작업자 저장소 secret을 코디 금고 키(CODI_VAULT_KEY, AES-256-GCM)로 봉인해 한곳에 둔다. 쓰는 곳은 「금고 값 먼저, 비어 있으면 기존 환경변수」.

- `service_keys`: 열쇠 하나당 한 행. `key_name`(PK, `ServiceKey` 이름: ANTHROPIC_API_KEY·CODI_OPENAI_API_KEY·OPENROUTER_API_KEY·NVIDIA_API_KEY·META_VISION_API_KEY·META_JIPJIGI_API_KEY·NEWSTART_CAFE_NAVER_CLIENT_ID/SECRET·SNS_META_APP_ID/SECRET·SMTP_PASSWORD·F2R_WORKER_GITHUB_TOKEN·JWT_SECRET·SNS_TOKEN_KEY_BASE64·NEWSTART_CAFE_TOKEN_KEY_BASE64·GOOGLE_CLIENT_ID/SECRET·F2R_PAYMENT_WEBHOOK_SECRET), `key_version`, `cipher_text`(봉투 base64, AAD `service-key:v1:{key_name}`; **NULL = 지움 → 환경변수 사용**, 바꾼 날은 남김), `updated_by`, `updated_at`, `github_synced_at`·`github_status`(예전 GitHub 전용 열쇠용, 지금은 쓰지 않음 — F2R은 GitHub secret을 넣지 않는다). 엔티티 `ServiceKeySecret`. Claude 구독 토큰(`CLAUDE_CODE_OAUTH_TOKEN`) 행은 V1214가 지웠고 다시 넣을 수 없다(모르는 이름 400).
- 지우기는 값만 비운다(행·바꾼 날 유지). 관리자(ADMIN)만 넣기·바꾸기·지우기. 화면·API·로그에 값은 없다.
- 백업: 바뀔 때마다 비공개 작업자 저장소 `vault/backup.enc`에 `service_keys`(값 있고 `ServiceKey` 목록에 있는 줄 — 예전 Claude 토큰 줄은 백업·되살리기 모두에서 빠짐)와 `codi_vault_items`(SESSION 제외)의 암호문·메타만 올린다. 「백업에서 되살리기」는 같은 마스터 키로 열리는지 먼저 본 뒤 없는 줄만 넣는다.

#### 승인 한 번 · 로그인 뒤 한 번 묻기 · 목적 제한 (V1192)

근거: [codi/CODI_LOGIN_HANDOFF_r1.md](codi/CODI_LOGIN_HANDOFF_r1.md) §0-1·§2·§3-2·§4. 매번 입력은 불편하니 저장해 두고, 홈택스·카드사·인증서는 원장 승인 한 번 뒤에만 학원 PC가 쓴다.

- `codi_vault_items.site_code`: 비밀번호·인증서가 쓰일 사이트 묶음 `HOMETAX`·`CARDSALES`(여신금융협회 카드매출)·`CARD_발급사`(예: `CARD_SHINHAN`)·`ETC`(NULL=ETC). 값 아님. SESSION은 호스트로 묶음을 정한다(hometax.go.kr→HOMETAX, cardsales.or.kr→CARDSALES, shinhancard.com→CARD_SHINHAN 등, 모르는 호스트 ETC).
- 목적(purpose) 허용 목록: HOMETAX는 `HOMETAX_VIEW`·`HOMETAX_FILL`만, CARDSALES·CARD_*는 `CARD_SALES_VIEW`·`CARD_STATEMENT_DOWNLOAD`만(결제·이체·한도·해지 400), ETC는 자유 형식(대문자_밑줄). 값 꺼내기(`secrets`)·로그인 유지 열기(`sessions/open`)·승인 요청에 같이 적용.
- `codi_vault_approvals`: `id`(UUID), `academy_id`, `item_id`(NULL이면 site 단위), `site`(묶음 코드), `purpose`, `job_id`, `status` PENDING → APPROVED/DENIED/EXPIRED, `auto_approved`, `question`(예: 「홈택스에 공동인증서로 들어갈까요?」), `requested_by`(`DEVICE:{PC 이름}`), `created_at`, `expires_at`(요청+15분), `decided_at`, `decided_by`(`USER:{id}`·`AUTO`·`SYSTEM`). 값 없음. 삭제하지 않는다(전체 삭제 뒤에도 남는 기록).
  - 인증서 전부, 그리고 site가 ETC가 아닌 항목은 `secrets` 호출에 유효한 승인 id가 있어야 값이 나간다(없으면 409). 유효 = APPROVED + 같은 site·purpose + (항목을 정했으면 같은 항목) + **오늘(KST)** 승인.
  - (12-08 원장 결정) 로그인 유지 열기(`sessions/open`)도 홈택스·여신협회 카드매출·카드사 호스트면 같은 승인 id가 필요하다. 유효 = 같은 학원·APPROVED·같은 site·같은 purpose·오늘(KST) 승인(항목은 보지 않음). 없으면 409. 스키마 변경 없음.
  - (#1547 리뷰 후속) 승인 확인은 세션 조회보다 먼저 한다. 만료 세션 삭제·EXPIRE 기록은 404를 던져도 롤백하지 않는다. `codi_vault_sites.label`(60자)은 저장 때 자른다. 같은 (학원, 사이트) 첫 저장 경합은 새 트랜잭션에서 재조회로 처리한다. ORDER_MEMO는 카드번호 꼴을 거절한다. 스키마 변경 없음.
  - 같은 날 같은 site에 원장이 직접 승인한 기록이 있으면 새 요청은 바로 APPROVED·`auto_approved=TRUE`(「자동 승인(오늘 승인됨)」). 다음 날은 다시 묻는다.
  - PENDING이 15분 지나면 EXPIRED(매분 정리, 조회 때도 바로 바꿈). 워커는 「승인을 기다려요」로 멈춘다.
  - 그날 첫 원장 승인이면 `needsBiometric=true` — 앱은 생체인증 플러그인이 있을 때 지문·얼굴 확인 뒤 보낸다(웹은 버튼만). 서버는 그 결과를 저장하지 않는다.
- `codi_vault_sites.last_job_id`(로그인 상태를 저장한 작업, 작업 끝에 비움)·`drop_job_id`: 「다음부터 코디가 로그인할까요?」에 **아니요**면 `keep_login`=FALSE로 바꾸고, 저장한 작업이 아직 돌면 그 작업이 끝날 때(`jobs/{id}/finish`) SESSION을 지운다(그 작업 안에서는 계속 쓸 수 있음). 작업이 이미 끝났거나 jobId 없이 저장했으면 바로 지운다. 끝 신호가 12시간 안 오면 매시간 정리에서 지운다. 원장이 로그인 유지를 다시 켜면 `drop_job_id`를 비운다.
- 이벤트 추가: APPROVE_ASK·APPROVE·APPROVE_AUTO·DENY·APPROVE_EXPIRE·JOB_DROP. 화면 요약 「저장된 것 N개 · 오늘 코디가 M번 썼어요」의 M = 오늘(KST) USE 기록 수.

### 코디 둘러보기 시작 기록

`V1193__codi_task_starts.sql`의 `codi_task_starts`는 서버 카탈로그 카드 ID와 원장 사용자 ID를 한 쌍으로 보관한다. 같은 계정의 반복 클릭은 한 건이며 사용자 삭제 시 함께 삭제한다. 질문·기억·학생 정보는 보관하지 않는다. 표시용 집계는 완료된 `codi_agent_turns.tool_steps`와 시작 기록의 서로 다른 원장 수이고 10명부터 공개한다. V1193는 머지 시 번호를 재확인한다.

### 회의·강의 기록과 공고 프로필

V1197의 `codi_plan_forms`는 원장·학원·사업체별 빈 HWPX, 양식 구분 이름, 등록 시각, 확인 상태, 공고 프로필을 보관한다. 새 기수 등록은 별도 행이다. 현재 양식의 칸 주소는 기수 사이에 복사하지 않는다. 확인 후에는 해당 프로필을 고정한다.

`codi_record_jobs`는 참석자 동의 시각, 입력 형식, 처리 단계, 작업 임대, 본인용 별칭 기록·요약과 알림 확인 시각을 보관한다. 원본 미디어는 DB에 저장하지 않는다. `codi_plan_versions`는 양식별 버전 번호, 사용자가 선택한 칸 변경과 조언의 시각·인용을 보관한다. 기록 삭제 이후에도 사용자가 반영한 문서 버전은 유지한다.

### 코디 먼저 알리기 숨김

V1203의 `codi_alert_hides`와 Entity `CodiAlertHide`는 「코디가 먼저 찾은 일」 카드에서 사용자가 숨긴 것만 보관한다: 사용자(`owner_id`)·업무 공간(`academy_id`, 개인 비서는 0)·`scope`·`hide_key`·`hidden_on`(한국 날짜). `scope=DAY`(「다음에」)는 `hidden_on` 그날만 그 키를 숨기고, `scope=KIND`(「다시 보지 않기」)는 그 종류(`APPROVAL`, `RELEASE` 등)를 계속 숨긴다. 「이번 건만 넘기기」(API scope `ITEM`)는 표를 바꾸지 않고 `scope=KIND` 줄에 종류 대신 전체 키(예: `ABSENCE_MAKEUP:42`)를 넣어 그 키 하나만 계속 숨긴다. 보강 알림(`ABSENCE_MAKEUP`)은 이 줄들 중 가장 큰 숫자(= 넘긴 마지막 결석 `easy_attendance_events.event_id`)보다 새 결석만 다시 알린다. 결석 하나를 해결로 남길 때(알림 단추에서 시작해 승인·저장한 안내문, 또는 「보강」 등원·지각)는 `scope=KIND` 줄에 `ABSENCE_MAKEUP:event-<event_id>`를 결석마다 넣어 그 결석만 빼며, 이 줄은 넘기기 기준 숫자로 읽지 않는다(새 마이그레이션 없음). 같은 사용자·공간·scope·키는 한 줄이며 다시 숨기면 날짜만 바뀐다. 알림 내용·건수·학생 정보는 저장하지 않는다(알림은 매번 기존 기록에서 규칙으로 다시 만든다). 삭제·되살리기 화면은 아직 없다(향후). 번호는 병합 시점 main의 운영 마이그레이션 max(V1202) + 1인 V1203이다. 카드 첫 줄의 호칭은 코디 기억의 OWNER 「호칭」 카드에서 읽고(없으면 호칭 없이), 학원 기록이 없는 사용자에게는 수업·수납·채점 카드와 줄을 만들지 않는다.

### 코디 내 폰 연결 (V1220)

JPA Entity 없이 JDBC(`JdbcPhonePortalStore`)로만 쓴다. 상세: docs/codi/CODI_PHONE_PORTAL_r1.md.
- `phone_portal_devices`: 사용자(`user_id` PK)당 한 줄. `token_hash`(SHA-256, UNIQUE, 끊으면 NULL)·`token_hint`(끝 4자)·`enabled`(본인 스위치)·`consented_at`·`created_at`·`revoked_at`·`last_seen_at`(최대 5분마다 갱신). 열쇠 원문은 저장하지 않는다.
- `phone_portal_events`: 휴대폰 동작 기록. `user_id`·`run_id`·`step`·`action`(tap·type·scroll·back·open_app·pause_tap 등)·`outcome`·`created_at`. 화면 글은 넣지 않는다.
- `phone_train_steps`(V1252, 원장 승인 2026-12-19): 코디 손 학습 기록. 걸음마다 `user_id`·`run_id`·`step`·`goal`·`observation`(두뇌가 본 화면 글)·`tool`·`args_json`·`eye`·`created_at`. 전화번호·긴 숫자·메일은 `[번호]`·`[메일]`로 가려 넣는다. 결과는 같은 `run_id`의 `phone_portal_events`로 잇는다. 쓸 때 같은 사용자의 120일 지난 줄을 지운다. 1월 오픈 모델 시험 학습 자료.
- `phone_portal_screens`: 가린 화면 사진(JPEG `MEDIUMBLOB`)·`user_id`·`run_id`·`expires_at`(24시간). 시간마다 지운다. 본인만 읽는다.
- `phone_portal_switch`: 관리자 전체 스위치 한 줄(`id=1`).
- `phone_ai_channel_sends`(V1225): 미리 허용한 AI 비서 채널에 코디가 승인 없이 보낸 질문 한 건당 한 줄. `user_id`·`run_id`·`app_package`·`channel_name`·`text_sha256`·`text_length`·`question_text`(개인정보 검사를 통과한 질문만, NULL 가능)·`created_at`. 보내기 전에 먼저 기록하고, 기록에 실패하면 보내지 않고 승인 카드로 멈춘다.
- `phone_ai_channels`(V1225): 원장이 코디 설정 「허용한 AI 채널」에서 넣은 허용 목록. `user_id`·`academy_id`·`app_package`(≤200)·`channel_name`(≤60, 띄어쓰기 하나로 맞춤)·`created_at`, UNIQUE(`user_id`,`academy_id`,`app_package`,`channel_name`). 원장·학원당 20줄까지. 삭제는 물리 삭제. 넣기·지우기는 `phone_portal_events`에 `ai_channel_add`·`ai_channel_delete`(run_id `settings`)로 남기고 앱·이름은 남기지 않는다. 비어 있으면 모든 보내기가 승인(휴대폰 자체 비서 앱만 예외 — 코드 상수 `PhoneAiChannels.DEVICE_ASSISTANTS`, 표에는 넣지 않는다).
- **보관 기간(원장 승인 2026-12-13, V1227)**: `phone_portal_events`(`buildit.retention.phone-portal-events-days`)와 `phone_ai_channel_sends`(`buildit.retention.phone-ai-channel-sends-days`)는 쓴 뒤 90일이 지나면 `RetentionCleanup`(매시간)이 행째 물리 삭제한다. `phone_ai_channel_sends`는 `question_text`만 비우지 않고 행을 지운다 — 이 표를 읽어 세는 화면·감사·한도가 없고(쓰기 전용 기록), sha256·길이만 남겨도 쓸 곳이 없기 때문이다. 두 표 모두 `created_at` 인덱스(V1227)로 `DELETE … LIMIT 1000`을 나눠 돌린다.
연결 목록·승인 대기(10분)·「설치 카드 다시 보이기」 표시는 서버 메모리에만 있다(EC2 한 대 전제).

### 코디 외부 비서 위임

V1199의 `codi_delegations`와 Entity `CodiDelegation`은 위임 1회마다 원장·학원·대화·계획 카드 UUID, 비서 번호(1~10, V1207에서 1~5 CHECK를 `ck_codi_delegations_slot` 1~10으로 넓힘), 계획의 구분 요약, 공유 화면을 연 시각을 보관한다. 같은 위임 UUID 재전송은 최초 시각을 유지한다. 설치 앱 이름·패키지·별칭은 기기에만 있다. 위임 표에는 지시문과 결과 원문을 넣는 열이 없다.

상태는 WAITING, RETURNED, EXPIRED다. 30분이 지나면 EXPIRED로 표시한다. 늦은 결과는 원장이 위임을 직접 골라 연결할 수 있다. 취소는 dismissed로 표시하고 후보에서 뺀다. 같은 원장·학원에서 하나의 수신 UUID는 하나의 위임에만 연결된다. notified는 같은 건의 시간 초과 안내를 한 번만 표시하기 위한 값이다.


### 비서방 웹 코디 손 grant
기존 `assistant_room_links` 행을 재사용하고 별도 prefix/서버 발급 토큰 해시로 일반 글쓰기 링크와 구별한다. 승인 앱 목록은 토큰 해시에 결합되어 변조할 수 없다. 짧은 등록 티켓은 DB 행 잠금으로 단 1회 교환되며, 이후 브라우저 전용 쿠키로 인증한다. 토큰 원문은 DB에 저장하지 않고 기존 해제/닫힘/전체 끄기 수명주기를 이용한다. 동일 비서 재등록은 이전 grant 폐기. 휴대폰 조작은 소유자와 grant·최신 화면·허용 앱을 다시 확인한다.
