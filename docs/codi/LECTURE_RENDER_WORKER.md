# 코디 인강 렌더 작업자 런북 ((가) 칠판형)

2026-12-02 · 설계 [LECTURE_VIDEO_SPEC_r2](LECTURE_VIDEO_SPEC_r2.md) · 전용 도구 PR #1298(1단계)·#1302(2단계) · 렌더러 `scripts/lecture/render_chalk.py`.

승인된 인강(`approved`)을 F2R 렌더 작업자(관리자 계정의 Claude Code 세션)가 가져가 (가) 칠판형으로 렌더하고, F2R에 올려 완성 링크를 남기는 절차. **GPU 불필요**(칠판·분필·합성은 CPU, 마스코트는 저장소 자산 재사용, 음성은 TTS). 승인 전에는 아무것도 하지 않는다.

## 흐름
1. **가져가기** — `f2r_lecture_claim {jobId, worker, session}` → 상태 `running`. 응답의 `scenes`(장면별 `sec`·`screen`·`narration`·`voice`)가 렌더 대상. 승인본만 넘어온다.
2. **내레이션(TTS)** — 각 장면 `narration`을 이어 붙여 한 음성으로 만든다(목소리 = 콘티 `voice`, 없으면 기본 한국어 여성). ElevenLabs 등으로 만들고 `narration.mp3`로 저장한다. **글자 수를 기록**(원가). 키·원본 URL은 로그에 남기지 않는다.
3. **렌더** — 콘티를 `conti.json`(아래 형식)으로 저장하고:
   ```
   python scripts/lecture/render_chalk.py --conti conti.json --narration narration.mp3 --out lecture.mp4
   ```
   stdout의 `actualSeconds`(완성본 길이)를 받아 둔다. 마스코트는 `src/main/resources/static/img/agents/codi/`를 자동으로 쓴다.
   - `conti.json` = `{"concept":"관계대명사","lengthSec":18,"scenes":[{"no":1,"sec":6,"screen":"who — 사람\nwhich — 사물","narration":"..."}]}`
4. **진행률(선택)** — 오래 걸리면 `f2r_lecture_progress {jobId, percent, note}`.
5. **올리기** — `lecture.mp4`를 F2R에 올려 **`https://feel2real.co.kr/` 링크**를 확보한다(Studio 업로드 `upload_studio_asset`/`begin_studio_upload`). 다른 사이트 링크는 받지 않는다.
6. **끝내기** — `f2r_lecture_finish {jobId, outcome:"DONE", summary, actualSeconds, downloads:[{label:"20초 인강 mp4", url}]}`. 서버가 요청자 이메일(`deliverTo`·없으면 계정)로 링크를 보내고 사용량(인강 분)을 기록한다. 실패 시 `outcome:"FAILED"` + 사유만(요금 차감 없음).

## (가) 칠판형 규칙
- 녹색 칠판 + 나무 테두리, 제목은 밑줄, 장면 내용은 앞 60%에 걸쳐 분필로 써진다. 마스코트는 오른쪽 아래(마지막 2초는 완료 몸짓).
- **저작권:** 콘티 내용만 칠판에 쓴다. 다른 회사 지문·문항·그림·캐릭터 금지. F2R 로고·새싹 코디 마스코트만 얹는다.
- **개인정보·비밀:** 학생 실명·연락처를 넣지 않는다. API 키·음성 원본 URL을 로그·결과에 남기지 않는다.
- 원가: GPU 사용 시각·초(이 형식은 0에 가까움)와 TTS 글자 수를 결과 summary에 적는다.

## 원가(2026-12-02 실측, (가))
음성(TTS)이 비용의 대부분 ≈ **분당 약 110원**, 칠판·마스코트는 CPU(≈0원). 20초 1편 ≈ 42원. 승인 요금 고지(`estimatedCostWon`)의 근거.

## 의존성
`python`(Pillow), `ffmpeg`/`ffprobe`. 폰트는 맑은 고딕(Windows)·나눔고딕/DejaVu(리눅스)를 자동 탐색. 네트워크·GPU 불필요.
