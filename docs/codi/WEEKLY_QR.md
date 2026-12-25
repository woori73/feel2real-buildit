# 주간지 QR — 종이에서 해설·칠판 인강으로

2026-12-25 · 원장 요청: 주간지에 QR을 달아 누르면 바로 해설이나 칠판 인강이 나오게 한다.

## 주소 (인쇄되므로 바꾸지 않는다)
- `https://feel2real.co.kr/study/w/{시즌}-{호}` — 그 호의 목록(표지 QR)
- `https://feel2real.co.kr/study/w/{시즌}-{호}-{과목}{요일}` — 한 쪽. 뒤에 `-{문항}`을 붙이면 그 문항부터 연다(문항마다 붙은 QR, 예: `1-1-en1-3`). 통합사회·통합과학 3·4번(○✕)은 `-3` 하나로 연다
  - 과목: `ko` 국어, `en` 영어, `ma` 수학, `so` 통합사회, `sc` 통합과학 · 요일: 1~5 = 월~금
- `https://feel2real.co.kr/wiki/weekly/{시즌}-{호}/question.pdf`·`answer.pdf` — 문제지·해설지 내려받기. 로그인 회원만(비로그인은 로그인한 뒤 이어서 받는다)
- 모의고사 위키 「예비고1 주간지」(`/wiki#weekly`)에서도 들어온다. 새 호는 `wiki.html`의 그 칸에 카드 하나를 더한다.
- QR 화면과 미리 보기는 로그인이 필요 없다. 검색에는 나오지 않게 한다(`noindex`).

## 화면
- 문항마다 칠판 인강이 위에, 그 문항의 정답과 해설이 아래에 있다. 위의 번호를 누르면 다른 문항으로 바뀐다.
- 칠판의 줄을 누르면 그 설명으로 돌아간다. 10초 뒤로, 빠르기(0.8~1.5배).
- 영상 파일이 아니라 소리(문항마다 m4a)에 맞춰 글씨를 보여 준다. 한 문항이 약 150~250KB라 휴대폰 데이터로도 바로 열린다.

## 새 호 넣기
| 파일 | 내용 |
|---|---|
| `src/main/resources/weekly/{시즌}-{호}.json` | `{title, period, samples(미리 보기 쪽수), pages:{ma1:{day, subject, title, items:[{no, label, html, lecture}]}}}`. `html`은 그 문항의 정답과 해설. `lecture`는 줄 배열 `{at(초), html, kind}`. `kind`는 빈 값, `key`(노란 분필), `ans`(답 상자) |
| `static/video/weekly/{시즌}-{호}/{쪽}-{문항}.m4a` | 문항별 소리. `scripts/lecture/tts_free.py`의 무료 목소리 M1, -16 LUFS |
| `static/images/weekly/{시즌}-{호}/p{쪽}.webp` | 누구나 보는 미리 보기(앞에서부터 `samples`쪽) |
| `src/main/resources/weekly/files/{시즌}-{호}-question.pdf`, `-answer.pdf` | 문제지·해설지. `static/` 아래에 두지 않는다(로그인 없이 열린다) |
| `static/fonts/weekly/{시즌}-{호}.woff2` | 칠판에 쓰인 글자만 담은 Gaegu(OFL) |

- 내용은 우리가 새로 쓴 문항·해설만 넣는다. 다른 회사 교재와 기출 원문은 넣지 않는다.
- 말로 읽는 1은 「하나를」로 적는다. 「일을」은 「이를」(2)과 소리가 같다.
- 인쇄 전에 모든 QR을 300dpi 그림에서 다시 읽어 주소가 맞는지 확인한다.
