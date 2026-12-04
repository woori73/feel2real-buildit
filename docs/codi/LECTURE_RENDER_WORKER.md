# 코디 인강 렌더 작업자 런북 ((가) 칠판형)

2026-12-02 · 설계 [LECTURE_VIDEO_SPEC_r2](LECTURE_VIDEO_SPEC_r2.md) · 전용 도구 PR #1298(1단계)·#1302(2단계) · 렌더러 `scripts/lecture/render_chalk.py`.

승인된 인강(`approved`)을 F2R 렌더 작업자(관리자 계정의 Claude Code 세션)가 가져가 (가) 칠판형으로 렌더하고, F2R에 올려 완성 링크를 남기는 절차. **GPU 불필요**(칠판·분필·합성은 CPU, 마스코트는 저장소 자산 재사용, 음성은 TTS). 승인 전에는 아무것도 하지 않는다.

> **⚠️ ElevenLabs는 목소리(TTS)만 만든다 — 영상·립싱크·아바타 생성 금지.** (2026-12-03 원장 지시: 다른 세션이 ElevenLabs 영상 생성으로 크레딧 약 128,000(≈$23)을 한 번에 소진)
> - 칠판·분필·마스코트·합성은 이 런북의 `render_chalk.py`(CPU, 0원)로만 만든다.
> - 서수니 얼굴이 나오는 인강은 **우리 GPU(gcube)에서 MuseTalk 립싱크**로 만든다. GPU를 켜기 전에 예상 사용 시간·금액을 원장께 알리고 승인을 받는다.
> - ElevenLabs를 부르기 전에 남은 크레딧을 확인하고, 예상 사용량(글자 수 → 크레딧)을 원장께 알린다. 예상이 남은 크레딧을 넘으면 멈추고 보고한다.
> - **설정으로 막음:** 저장소 `.claude/settings.json`이 ElevenLabs 커넥터의 영상·흐름 실행 도구(`creative_generate_video`·`creative_generate_in_flow`·`creative_run_flow_nodes`·`creative_run_app`)를 거부한다. 목소리는 `creative_generate_speech`만 쓴다.
> - **목소리 기본값 = 무료 CPU 모델 Supertonic**(2026-12-04 원장 결정: 「인강과 전화상담 받는 목소리 모두 무료 cpu 모델로」). `scripts/lecture/tts_free.py`로 만든다. 가입·키·GPU가 필요 없고 원가는 0원이다. 목소리 id는 F1·F3·F4(여성)·M1·M2·M3(남성)(F2·F5·M4·M5는 원장 결정으로 삭제), 목소리 섞기는 기계음이 나서 쓰지 않는다. 비우면 M1(남성, 원장 선택)이다. 모델 라이선스는 OpenRAIL-M이다. 상업적으로 쓸 수 있지만, 실제 사람을 흉내 내거나 속이는 용도로는 쓰지 않는다.
> - CosyVoice2(GPU)·ElevenLabs는 쓰지 않는다. 무료 모델로 만들 수 없는 경우에만 원장께 보고하고 승인을 받은 뒤 쓴다.

## 흐름
1. **가져가기** — `f2r_lecture_claim {jobId, worker, session}` → 상태 `running`. 응답의 `scenes`(장면별 `sec`·`screen`·`narration`·`voice`)가 렌더 대상. 승인본만 넘어온다. 응답의 **`upload_session`을 저장**해 둔다(5단계에 필요, 이 연결에서만 유효).
2. **내레이션(TTS)** — 각 장면 `narration`을 이어 붙여 한 음성으로 만든다. 목소리는 콘티 `voice`를 쓰고, 없으면 M1이다.
   ```
   pip install supertonic==1.3.1   # 처음 한 번만
   python scripts/lecture/tts_free.py --conti conti.json --out narration.mp3
   ```
   - CPU에서 돌고, 1분짜리 음성을 몇 초 안에 만든다. stdout에 나오는 `chars`(글자 수)를 원가 기록으로 남긴다.
   - 영어 단어가 섞인 문장은 받아쓰기(whisper)와 직접 들어서 발음을 확인한다. 영어 문장이 어색하면 `--model supertonic-3`로 다시 만들어 비교한다.
   - 콘티 `voice`가 위 목소리가 아니면(ElevenLabs 이름 등) 스크립트가 멈춘다. 이때는 원장께 목소리를 확인받는다.
3. **렌더** — 콘티를 `conti.json`(아래 형식)으로 저장하고:
   ```
   python scripts/lecture/render_chalk.py --conti conti.json --narration narration.mp3 --out lecture.mp4
   ```
   stdout의 `actualSeconds`(완성본 길이)를 받아 둔다. 마스코트는 `src/main/resources/static/img/agents/codi/`를 자동으로 쓴다.
   - **한글 글꼴이 없으면 렌더가 멈춘다**(□ 글씨 영상 방지). 글꼴을 설치하거나 `--font 경로`로 지정한다.
   - stdout에 `warning`이 있으면(실제 길이가 계획보다 20% 넘게 김) 그대로 올리지 말고 내레이션을 줄여 다시 렌더한다. 줄일 수 없으면 실패(FAILED)로 끝내고 콘티를 다시 승인받는다.
   - `conti.json` = `{"concept":"관계대명사","lengthSec":18,"scenes":[{"no":1,"sec":6,"screen":"who — 사람\nwhich — 사물","narration":"..."}]}`
4. **진행률(선택)** — 오래 걸리면 `f2r_lecture_progress {jobId, percent, note}`.
5. **올리기** — `f2r_lecture_upload_begin {jobId, filename:"lecture.mp4", label:"20초 인강", upload_session}`으로 1회용 티켓(10분)을 받고, 응답의 `curl`대로 `--data-binary @lecture.mp4`를 보낸다. 응답 `{fileId, url}`의 `url`(`https://feel2real.co.kr/factory/files/…`)이 완성 링크다. mp4·50 MiB 이하만 받는다.
   - **Studio(`upload_studio_asset`/`begin_studio_upload`)에 올리지 않는다** — Studio 링크는 학원 원장이 메일에서 열 수 없다. 서버도 finish에서 이 경로의 링크만 받는다.
6. **끝내기** — `f2r_lecture_finish {jobId, outcome:"DONE", summary, actualSeconds, downloads:[{label:"20초 인강 mp4", url: 5단계 url}]}`. 서버가 요청자 이메일(`deliverTo`·없으면 계정)로 링크를 보내고 사용량(인강 분)을 기록한다. 실패 시 `outcome:"FAILED"` + 사유만(요금 차감 없음).

## (가) 칠판형 규칙
- 녹색 칠판 + 나무 테두리, 제목은 밑줄, 장면 내용은 앞 60%에 걸쳐 분필로 써진다. 마스코트는 오른쪽 아래(마지막 2초는 완료 몸짓).
- **저작권:** 콘티 내용만 칠판에 쓴다. 다른 회사 지문·문항·그림·캐릭터 금지. F2R 로고·새싹 코디 마스코트만 얹는다.
- **개인정보·비밀:** 학생 실명·연락처를 넣지 않는다. API 키·음성 원본 URL을 로그·결과에 남기지 않는다.
- 원가: GPU 사용 시각·초(이 형식은 0에 가까움)와 TTS 글자 수를 결과 summary에 적는다. 무료 목소리라 TTS 금액은 0원이다.

## 원가(2026-12-02 실측, (가))
음성(TTS)이 비용의 대부분 ≈ **분당 약 110원**, 칠판·마스코트는 CPU(≈0원). 20초 1편 ≈ 42원. 승인 요금 고지(`estimatedCostWon`)의 근거.
- 2026-12-04부터 무료 CPU 목소리를 쓰므로 실제 원가는 거의 0원이다. 요금 고지 금액(`WON_PER_MINUTE`=110)을 바꿀지는 원장님이 요금제로 정한다(이번 변경에서 그대로 둠).

## 의존성
`python`(Pillow, `supertonic==1.3.1`), `ffmpeg`/`ffprobe`. 한글 글꼴은 맑은 고딕(Windows)·나눔고딕/Noto Sans CJK(리눅스)·Apple SD 고딕 Neo(macOS)를 자동 탐색하고, 한글 글꼴이 없으면 멈춘다. 렌더 자체는 네트워크·GPU 불필요(올리기만 네트워크).
단위 테스트: `python -m unittest scripts/lecture/test_render_chalk.py scripts/lecture/test_tts_free.py`.
