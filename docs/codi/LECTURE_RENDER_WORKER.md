# 코디 인강 렌더 작업자 런북 ((나) 모션 그래픽형 기본 · (가) 칠판형)

2026-12-02 · 설계 [LECTURE_VIDEO_SPEC_r2](LECTURE_VIDEO_SPEC_r2.md) · 전용 도구 PR #1298(1단계)·#1302(2단계) · 렌더러 `scripts/lecture/render_chalk.py`.

승인된 인강(`approved`)을 F2R 렌더 작업자(관리자 계정의 Claude Code 세션)가 가져가 (가) 칠판형으로 렌더하고, F2R에 올려 완성 링크를 남기는 절차. **GPU 불필요**(칠판·분필·합성은 CPU, 마스코트는 저장소 자산 재사용, 음성은 TTS). 승인 전에는 아무것도 하지 않는다.

> **⚠️ ElevenLabs는 목소리(TTS)만 만든다 — 영상·립싱크·아바타 생성 금지.** (2026-12-03 원장 지시: 다른 세션이 ElevenLabs 영상 생성으로 크레딧 약 128,000(≈$23)을 한 번에 소진)
> - 칠판·분필·마스코트·합성은 이 런북의 모션 그래픽(`scripts/lecture/motion/`)이나 `render_chalk.py`(CPU, 0원)로만 만든다.
> - 서수니 얼굴이 나오는 인강은 **우리 GPU(gcube)에서 MuseTalk 립싱크**로 만든다. GPU를 켜기 전에 예상 사용 시간·금액을 원장께 알리고 승인을 받는다.
> - ElevenLabs를 부르기 전에 남은 크레딧을 확인하고, 예상 사용량(글자 수 → 크레딧)을 원장께 알린다. 예상이 남은 크레딧을 넘으면 멈추고 보고한다.
> - **설정으로 막음:** 저장소 `.claude/settings.json`이 ElevenLabs 커넥터의 영상·흐름 실행 도구(`creative_generate_video`·`creative_generate_in_flow`·`creative_run_flow_nodes`·`creative_run_app`)를 거부한다. 목소리는 `creative_generate_speech`만 쓴다.
> - **목소리 기본값 = 무료 CPU 모델 Supertonic**(2026-12-04 원장 결정: 「인강과 전화상담 받는 목소리 모두 무료 cpu 모델로」). `scripts/lecture/tts_free.py`로 만든다. 가입·키·GPU가 필요 없고 원가는 0원이다. 목소리 id는 F1·F3·F4(여성)·M1·M2·M3(남성)(F2·F5·M4·M5는 원장 결정으로 삭제), 목소리 섞기는 기계음이 나서 쓰지 않는다. 비우면 M1(남성, 원장 선택)이다. 원장이 여성 목소리를 원하면 경쾌하고 분명한 F1을 쓴다(콘티 `voice`에 「여성」이라고만 적어도 F1). 모델 라이선스는 OpenRAIL-M이다. 상업적으로 쓸 수 있지만, 실제 사람을 흉내 내거나 속이는 용도로는 쓰지 않는다.
> - CosyVoice2(GPU)·ElevenLabs는 쓰지 않는다. 무료 모델로 만들 수 없는 경우에만 원장께 보고하고 승인을 받은 뒤 쓴다.

## 흐름
1. **가져가기** — `f2r_lecture_claim {jobId, worker, session}` → 상태 `running`. 응답의 `scenes`(장면별 `sec`·`screen`·`narration`·`voice`)가 렌더 대상. 승인본만 넘어온다. 응답의 **`upload_session`을 저장**해 둔다(5단계에 필요, 이 연결에서만 유효).
2. **내레이션(TTS)** — 장면 순서대로 음성과 장면별 시각표를 만든다. 목소리는 콘티 `voice`를 쓰고, 없으면 M1이다.
   ```
   pip install supertonic==1.3.1 faster-whisper librosa soundfile   # 처음 한 번만
   python scripts/lecture/tts_free.py --conti conti.json --out narration.wav --timeline timeline.json --check
   ```
   - **말하는 방식(2026-12-04 원장 확정 「이 방식대로 진행」)**
     - 문장은 통째로 읽는다. 구절마다 자르면 연음이 끊겨 뚝뚝 끊긴다. `|`는 한국어↔영어가 바뀌는 곳이나 강조 문장 앞뒤에만 쓴다.
     - 일반 문장은 빠르게 읽는다(1.24배·1.32배 번갈아). 1분 분량 대본이 약 50초가 된다.
     - 강조는 `*문장` 표시로, 강의 1분에 1~2곳만 한다. 강조 문장은 1.05배로 느리게, 2dB 크게 읽는다.
     - 영어 문장은 `@문장`으로 표시한다. 영어 모드로, 보통 속도로 읽는다(빠르면 단어가 빠진다).
     - 소리를 만든 뒤 음 높이·속도를 가공하지 않는다. 가공하면 기계음이 난다.
     - 한국어 문장 속 짧은 영어 단어는 한글로 적는다(메이드가, 투를). 자막은 장면 `caption`에 영어로 적는다.
   - `--check`는 문장마다 받아쓰기를 한다. 대본과 다르면 다시 만든다(한국어 최대 5번, 영어 최대 8번, 영어는 단어가 하나라도 빠지면 탈락). 50초 강의에 약 2~3분 걸린다.
   - stdout `lowScores`에 문장이 남으면 그 문장은 끝까지 통과하지 못한 것이다. 문장을 조금 바꿔 다시 만들거나, 원장께 들어 보시라고 알린다.
   - stdout `chars`(글자 수)를 원가 기록으로 남긴다. TTS 금액은 0원이다.
   - 콘티 `voice`가 위 목소리가 아니면(ElevenLabs 이름 등) 스크립트가 멈춘다. 이때는 원장께 목소리를 확인받는다.
3. **렌더 — (나) 모션 그래픽형이 기본**(2026-12-04 원장 확정). 칠판 글씨·도형·카드가 목소리에 맞춰 나오는 유튜브식 영상이다.
   1. 콘티를 보고 칠판 HTML을 새로 쓴다. 예시 `scripts/lecture/motion/example_causative.html`(콘티 `example_causative.conti.json`)을 본뜬다.
      - 장면 n의 시작·길이는 `SEG['s'+n]`이고, 문장 속 단어 시각은 `at('s3','make')`로 구한다. 글씨가 그 말을 할 때 써지게 한다.
      - 모든 움직임은 Web Animations(`el.animate`)로 만든다. 끝에서 전부 멈추고 `window.seek(t)`와 `window.READY=true`를 둔다. 효과음 시각은 `window.SFX`에 남긴다.
      - 쓰는 기법: 분필 글씨 쓰기(clip-path), 카드 튀어나오기(스프링), 동그라미·밑줄·화살표 그리기(SVG), 화면 살짝 확대, 장 표시, 진행 막대, 자막, 마스코트. F2R 로고와 새싹 코디만 쓴다.
   2. 프레임을 찍는다. 실시간 녹화가 아니라 한 장씩 멈춰 찍으므로 목소리와 정확히 맞는다(1분 ≈ 3분 소요).
      ```
      node scripts/lecture/motion/record.js --html board.html --timeline timeline.json --out frames
      python scripts/lecture/motion/build_video.py --frames frames --narration narration.wav --timeline timeline.json --out lecture.mp4
      ```
      - stdout의 `actualSeconds`를 받아 둔다. 효과음은 코드로 만들고(저작권 없음), 음량은 -16 LUFS·피크 -1.5 dBTP로 맞춘다.
      - 글꼴은 Google Fonts(Gaegu·Black Han Sans·Noto Sans KR, OFL)를 불러온다. 그래서 렌더할 때 네트워크가 필요하다.
      - 찍기 전에 `shot`으로 장면마다 1장씩 확인한다. 글씨 줄바꿈, 겹침, 화면 밖으로 나가는지 본다.
   3. (가) 단순 칠판형(`render_chalk.py`)은 HTML을 쓸 수 없을 때만 쓴다.
      ```
      python scripts/lecture/render_chalk.py --conti conti.json --narration narration.wav --out lecture.mp4
      ```
   stdout의 `actualSeconds`(완성본 길이)를 받아 둔다. 마스코트는 `src/main/resources/static/img/agents/codi/`를 자동으로 쓴다.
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
`python`(Pillow, `supertonic==1.3.1`, `faster-whisper`·`librosa`·`soundfile`(받아쓰기 검사)), `node`+`playwright`(모션 그래픽 녹화), `ffmpeg`/`ffprobe`. 한글 글꼴은 맑은 고딕(Windows)·나눔고딕/Noto Sans CJK(리눅스)·Apple SD 고딕 Neo(macOS)를 자동 탐색하고, 한글 글꼴이 없으면 멈춘다. GPU는 필요 없다. 네트워크는 올리기와 모션 그래픽 글꼴 불러오기에만 쓴다.
단위 테스트: `python -m unittest scripts/lecture/test_render_chalk.py scripts/lecture/test_tts_free.py scripts/lecture/motion/test_build_video.py`.

## 목소리 모델 설치와 배포

클라우드와 학원 PC 모두 위의 내레이션 명령을 쓴다. 기본 모델은 12월 4일 원장이 M1·F1을 선택한 **Supertonic-2**다. 공식 리비전은 `75e6727618a02f323c720cba9478152d4bc16ca4`이다. 첫 실행에서 묶음을 받아 렌더러에 고정한 SHA256과 비교한 뒤 설치한다. 이후에는 로컬 파일을 사용한다. 기본 캐시 루트는 사용자 홈의 `.cache/f2r-tts`이고 `SUPERTONIC_CACHE_DIR`로 바꿀 수 있다. 각 리비전은 별도 폴더에 담긴다.

F2R 연결이 실패하면 같은 공식 리비전에서 받는다. `--no-hf-fallback`을 주면 그 자리에서 종료한다. 체크섬 불일치는 즉시 실패한다. `F2R_TTS_MODEL_URL`로 다운로드 위치를 바꿔도 검증 기준은 같다. `--check`의 Whisper 모델은 별도다. Supertonic-3 기본값 전환은 원장이 음성 샘플을 듣고 승인한 뒤 별도 PR에서 진행한다.

### 운영 담당자 배포 절차

1. 검토가 끝난 PR의 코드로 Linux·Python 3.12에서 묶음을 만든다. 패커는 묶음 안에 원본 LICENSE를 포함하고 배포 SHA256을 확인한다.

   ```sh
   python -m pip install supertonic==1.3.1
   python scripts/lecture/pack_tts_model.py --out dist/tts
   ```

2. 원장 승인 후 `supertonic-2-75e6727618a0.tar.gz` 한 파일을 기존 운영 전송 경로로 서버의 임시 작업 폴더에 복사한다. 다음 명령은 그 폴더에서 실행한다. 모델 디렉터리는 root:root 0755, 파일은 root:root 0644로 앱 계정이 읽기만 할 수 있게 한다. 공개 전 같은 파일시스템에서 SHA256을 다시 확인하고 최종 이름으로 이동한다.

   ```sh
   set -eu
   bundle=supertonic-2-75e6727618a0.tar.gz
   expected=1b9f3a037616c02ffa66e761c74e02c30b4b6801ee03ea5c64de5246ed55a1b3
   dest=/var/lib/f2r-models/supertonic-2
   sudo install -d -o root -g root -m 0755 "$dest"
   staged=$(sudo mktemp "$dest/.upload.XXXXXXXX")
   trap 'sudo rm -f -- "$staged"' EXIT
   sudo install -o root -g root -m 0644 "$bundle" "$staged"
   printf '%s  %s\n' "$expected" "$staged" | sudo sha256sum -c -
   sudo mv -T -- "$staged" "$dest/$bundle"
   ```

3. 배포된 앱에서 로그인 없이 공개 주소를 GET해 200과 같은 해시를 확인한다. 디렉터리와 다른 파일명은 404여야 한다. 패커가 남기는 `.sha256` 파일은 작업자 로컬 확인용이다.

   ```sh
   base=https://feel2real.co.kr/models/supertonic-2
   curl -fsS "$base/$bundle" -o "$bundle.download"
   printf '%s  %s\n' "$expected" "$bundle.download" | sha256sum -c -
   curl -sS -o /dev/null -w '%{http_code}\n' "$base/"
   curl -sS -o /dev/null -w '%{http_code}\n' "$base/other.tar.gz"
   ```
