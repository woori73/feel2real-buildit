# exam-hwp — 기출 형식 한글 시험지 조판 엔진

문항 데이터(`units.json`)와 요청별 설정(`config.json`)을 받아 **기출 시험지와 같은 모양의 한글 문서(HWPML `.hml`)**를 만든다.
`.hml`은 한글 2007 이상(한글 2020 포함)에서 바로 열리고, `다른 이름으로 저장 → 한글 문서(*.hwp)`로 저장하면 납품용 hwp가 된다.

조판 규칙은 [docs/exam/내신_시험지_제작원칙.md](../../docs/exam/내신_시험지_제작원칙.md) §10(한글 조판)에 따르며 `typeset.py`에 고정되어 있다.
학교마다 형식이 거의 같으므로 요청마다 바꾸는 것은 `config.json` 값뿐이다.

## 사용법

```bash
# 1) 문항 데이터 → 한글 문서
python typeset.py sample/config.sample.json sample/units.sample.json out.hml

# 2) (선택) 기존 hwp 문제지를 다시 조판할 때: hwp → units.json  (pyhwp 의 hwp5proc 필요)
python from_hwp.py 기존문제.hwp units.json

# 테스트
python -m unittest discover -s tools/exam-hwp -p "test_*.py"
```

## config.json (요청마다 바뀌는 값)

| 키 | 뜻 | 예 |
|---|---|---|
| `title1`, `title2` | 1쪽 머리 표 제목 두 줄 | `2026학년도 2학기 2회 정기시험 대비`, `공통영어2 변형문제 [3회]` |
| `subject`, `round_label`, `grade` | 머리 표의 과목명·회차·대상 학년 | `공통영어2`, `3회`, `1학년` |
| `footer` | 쪽 아래 문구 (뒤에 `전체 N쪽 가운데 n쪽` 자동) | |
| `total_items`, `total_score` | 안내 상자의 문항 수·총점 | `40`, `100` |
| `logo_png` | 1쪽 오른쪽 위 로고 (units.json 기준 상대 경로) | `f2r_logo.png` |
| `font_size` | 본문 글자 크기(pt), 기본 10 | |
| `passage_line` | 지문 줄 간격(%), 기본 170 | |
| `question_gap` | 문항 사이 빈 줄(줄 수), 기본 1.5 | |

## units.json (문항 데이터)

`{"items": [...]}`. 글자 꾸밈은 `<b>굵게</b> <u>밑줄</u> <i>기울임</i>`, 줄바꿈은 `\n`.

- 일반 문항: `no, stem, points?, source?, image?, given?, passage?[], summary?[], choices`
  - `choices`: 선택지 5개 배열(길이에 따라 한 줄 5개/2개/1개 자동) 또는 `{"header": [...], "rows": [[...]]}` 짝 선택지 표
  - 배치 순서: 발문 → 그림 → 주어진 문장 → 지문 → 요약문·↓ → 선택지
- 공통 지문 묶음: `{"type": "group", "label": "[2-3]", "text": "다음 글을 읽고…", "passage": [...], "questions": [...]}`

예시는 `sample/units.sample.json` (가상 문항).

## 확인한 것

- 한글 2007에서 열기 → 인쇄(PDF) 확인: 2단·점선·쪽 테두리·머리 표·로고, `전체 N쪽 가운데 n쪽` 자동 번호,
  문항 단위 단 넘김(발문~선택지가 갈라지지 않음), 공통 지문의 단 넘김, 그림·요약문·짝 선택지 표.
- 아직: 한글 2020에서의 직접 확인, hwpx 직접 출력, 화면 미리보기(HTML/PDF).
