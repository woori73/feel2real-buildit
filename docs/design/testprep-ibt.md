# TestPrep iBT 연습 세트 구성

> 작성 2026-12-28 · 대상 `tp_exams.kind = 'PRACTICE'`, exam_code `TP-PRACTICE-2026-*` · 스키마·화면 변경 없음

## 1. 기준

ETS 2026 TOEFL iBT 명세서의 유형별 문항 수를 따른다. Reading 50 · Listening 47 · Writing 12 · Speaking 11, 시간은 세트 전체 5400초다.

## 2. 읽기 「Complete the Words」는 30문항 (원장 승인 2026-12-28)

ETS 명세서는 Complete the Words를 30문항으로 둔다. 지금까지의 세트(1~17회, 시험 전 족보 1회)는 15문항(문단 3개 × 빈칸 5개)이었다. 원장이 「30 승인」으로 정했으므로 **앞으로 새로 만드는 세트는 30문항**으로 만든다.

| 구간 | 지금까지 (1~17회·족보 1회) | 새 세트부터 |
|---|---|---|
| Complete the Words | 15 (문단 3 × 빈칸 5) | **30 (문단 3 × 빈칸 10)** |
| Read in Daily Life | 20 | 10 (2문항·3문항 묶음, 명세서 5~15) |
| Read an Academic Passage | 15 (지문 3 × 5문항) | 10 (지문 2 × 5문항, 명세서 5~15) |
| Reading 합계 | 50 | 50 |

- Listening·Writing·Speaking 구성과 시간은 그대로다.
- 서답형 규칙은 V1303과 같다: `choices_json` NULL, `answer_key`는 `빠진 글자|완성 낱말`, 해설 첫 줄은 `정답: 빠진 글자 → 완성 낱말`.
- 화면·채점은 문항 수에 묶여 있지 않다. 같은 `body_text`를 쓰는 빈칸을 한 화면에 묶고(`testprep.js`), 낱말 완성 채점(`TestPrepService`)도 문항마다 따로 한다. 그래서 코드를 바꾸지 않는다.
- 이미 올린 세트는 고치지 않는다. 학생 답(`tp_attempt_answers`)이 문항을 참조해 행을 지울 수 없고, 읽기 문항을 바꾸면 지난 점수와 비교가 어긋난다. 바꾸려면 원장 승인을 따로 받는다.

## 3. 해설

객관식 해설은 `정답 (X) …` → `근거:` → `풀이:` → `오답 풀이` 아래 보기마다 한 줄 → `[어휘]` 순서다. 복습 화면은 학생이 고른 보기 줄을 「내가 고른 (X)가 틀린 이유」로 따로 보여 준다(`TP.pickedWrongReason`). 시험 전 족보는 마지막 줄 `[출제 경향]`에 해당 후기 달과 풀이 팁을 둔다.

## 4. 검증

- 세트마다 답을 보지 않은 별도 풀이로 객관식 정답을 대조한다.
- `TestPrepFlowMySqlIntegrationTest`의 세트 구성·해설 테스트에 새 exam_code를 더한다. 30문항 세트는 Complete the Words 30개, Reading 합계 50을 확인한다.

## 듣기 녹음(2026-12-30, 원장 지시)

- Listening 대본 481개는 미리 만든 녹음(미국 발음, 화자마다 다른 목소리)으로 들려준다. 만드는 법과 파일 이름 규칙은 [`ops/testprep-audio/README.md`](../../ops/testprep-audio/README.md).
- 문제 앞에 번호와 디렉션을 읽는다(2026-12-31, 원장 지시). 한 문항은 "Number 51.", 묶음은 "Questions 69 and 70. Listen to a conversation.". 번호는 화면에 보이는 번호와 같다(`TP.introUrls`). 소리 크기는 -13 LUFS 안팎으로 맞췄다.
- Speaking 문항과 녹음이 없는 새 대본은 지금처럼 브라우저 음성이 읽는다.
