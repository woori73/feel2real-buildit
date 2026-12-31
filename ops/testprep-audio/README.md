# 토익·iBT 듣기 녹음

듣기 대본 589개(iBT 481, 토익 108)를 무료 음성으로 읽어 `static/testprep/img/audio/<이름>.m4a`로 만든다. 돈이 들지 않고 CPU로 돈다.

| 파일 | 하는 일 |
| --- | --- |
| `scripts.json` | 대본마다 누가 무엇을 읽는지. `name`은 읽을 글의 해시(`TP.audioName`) |
| `make.py` | 대본을 읽어 녹음하고, 받아쓰기로 원문과 같은지 잰다(97% 미만이면 최대 5번 다시 읽고, 그래도 낮으면 `report-*.jsonl`의 `low`에 남긴다) |
| `accents.py` | 토익의 네 나라 발음 |
| `letters/` | Part 1·2 보기 머리 A~D를 성우마다 한 번 골라 둔 소리. 실제 시험처럼 「A」부터 들린다 |
| `loud.py` | 소리 크기를 -13 LUFS 안팎으로 맞춘다. `make.py`와 `intros.py`가 쓴다 |
| `intros.py` | 문제 녹음 앞에 이어 트는 번호·디렉션("Number 7.", "Questions 69 and 70.", "Listen to a conversation.")을 `static/testprep/img/audio-intro/`에 만든다. 번호는 화면에 보이는 번호와 같다(`TP.introUrls`). 토익 Part 3·4는 녹음이 이미 안내로 시작해 붙이지 않는다 |
| `index.py` | 녹음이 있는 대본 목록 `static/js/testprep_audio.js`를 만든다 |

## 목소리

| 표기 | 목소리 | 엔진 |
| --- | --- | --- |
| F1·F3·M1·M2·M3 | 미국 발음. M3은 토익의 안내 말 | Supertonic (`supertonic==1.3.1`, 모델 OpenRAIL-M) |
| M-Au | 호주 남자(VCTK p326) | Chatterbox Turbo ONNX (MIT) |
| M-Cn | 캐나다 남자(VCTK p302) | 〃 |
| W-Am | 미국 여자(VCTK p294) | 〃 |
| W-Br | 영국 여자(VCTK p228) | 〃 |

나라는 VCTK의 화자 정보에 적힌 것이다. VCTK Corpus(에든버러대 CSTR)는 CC BY 4.0이라 토익 화면에 출처를 적었다.

## 만드는 순서

```sh
pip install supertonic==1.3.1 onnxruntime onnx tokenizers soundfile faster-whisper   # ffmpeg도 필요
# <모델 폴더>: huggingface.co/ResembleAI/chatterbox-turbo-ONNX 의 onnx/{speech_encoder,embed_tokens,conditional_decoder,language_model_quantized}.onnx(+_data)와 tokenizer.json,
#             huggingface.co/kyutai/tts-voices 의 vctk/{p326,p302,p294,p228}_023_mic1.wav → M-Au.wav, M-Cn.wav, W-Am.wav, W-Br.wav
python ops/testprep-audio/make.py --out <폴더> --exam PRACTICE --part 0/3        # iBT, 나눠서 동시에
python ops/testprep-audio/make.py --out <폴더> --exam TOEIC --accents <모델 폴더>
cp <폴더>/*.m4a src/main/resources/static/testprep/img/audio/
python3 ops/testprep-audio/index.py
```

녹음을 바꿔 넣으면 `testprep.js`의 `AUDIO_VERSION`을 올린다(브라우저에 남은 옛 소리가 나오지 않게).

대본을 고치면 이름이 달라져 옛 녹음은 붙지 않고 브라우저 음성으로 읽는다. `scripts.json`의 그 줄과 녹음을 새로 만든다.
