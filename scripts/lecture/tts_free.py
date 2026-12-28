#!/usr/bin/env python3
"""코디 무료 목소리(TTS) — 콘티 내레이션을 CPU에서 자연스러운 강의 음성으로 만든다. 가입·키·GPU 불필요.

엔진: Supertonic(Supertone, ONNX, CPU). 모델 라이선스 OpenRAIL-M(상업 사용 가능, 사칭·기만 등 금지 용도 있음).
설계: docs/codi/LECTURE_RENDER_WORKER.md (목소리 규칙), docs/codi/CODI_CALL_INBOUND_SPEC_r1.md (전화 응대 목소리)

사용:
  pip install supertonic==1.3.1                 # 첫 실행 때 F2R에서 모델을 받는다
  pip install faster-whisper librosa            # --check(받아쓰기 검사)를 쓸 때만
  python tts_free.py --conti conti.json --out narration.wav --timeline timeline.json [--check]

내레이션 표시법 (2026-12-04 원장 확정: 「이 방식대로 진행」)
  - 문장은 통째로 읽는다. 구절마다 자르면 연음이 끊겨 뚝뚝 끊긴다(원장 지적). `|`는 한국어↔영어가 바뀌는 곳,
    또는 강조 문장 앞뒤에만 쓴다.
  - `*문장*`(앞에 *): 강조 문장. 느리게(1.05배) 읽고 2dB 키운다. 강의 1분에 1~2곳만.
  - `@문장`(앞에 @): 영어 문장. 영어 모드로 읽고, 긴 영어 문장은 0.95배로 읽는다(빠르면 단어가 빠짐).
  - 나머지 문장은 빠르게(1.24배·1.32배 번갈아) 읽는다. 1분 분량 대본이 약 50초가 된다.
  - 소리를 만든 뒤 음 높이·속도를 가공하지 않는다(기계음 금지). 강조는 문장 끝 '!'과 속도로만 낸다.
  예: "대표적으로, | @make, have, and let. | 이렇게 세 개예요."   "*주의하세요! | 사역동사 뒤에는 투를 붙이지 않아요."

목소리 id (콘티 `voice`): F1·F3·F4(여성), M1·M2·M3(남성). 비우면 M1.
  「여성」이라고만 하면 경쾌하고 분명한 F1, 「남성」이면 M1.
  ※ F2·F5·M4·M5 삭제, 목소리 섞기 금지(기계음) — 2026-12-04 원장 결정.
출력: 음성 파일 + 장면별 시각(timeline.json, 칠판 글씨를 목소리에 맞출 때 씀)
     + stdout에 {"out","seconds","chars","voice","model","lowScores"} JSON(chars는 원가 기록용 글자 수).
"""
import argparse
import difflib
import json
import os
import re
import subprocess
import sys

from pathlib import Path

from tts_model import MODEL as DEFAULT_MODEL, ensure_model
DEFAULT_VOICE = "M1"  # 2026-12-04 원장 결정: 첫 샘플의 남성 M1
# 2026-12-04 원장 결정: F2·F5·M4·M5는 쓰지 않는다(샘플 비교 후 삭제). 목소리 섞기도 쓰지 않는다(기계음).
BASE_VOICES = ("F1", "F3", "F4", "M1", "M2", "M3")
MODELS = ("supertonic-2", "supertonic-3")
# 「여성」·「남성」으로만 말하면 쓰는 목소리. 여성 = 경쾌하고 분명한 F1(2026-12-04 원장 지시,
# 같은 강의 문장 측정: 받아쓰기 일치 F1 0.94 > F3 0.88 > F4 0.82, 소리 밝기도 F1이 가장 높음).
VOICE_ALIASES = {"여성": "F1", "여자": "F1", "FEMALE": "F1", "WOMAN": "F1",
                 "남성": "M1", "남자": "M1", "MALE": "M1", "MAN": "M1"}

FAST_SPEEDS = (1.24, 1.32)   # 일반 문장: 번갈아 써서 일률적이지 않게
EMPH_SPEED = 1.05            # 강조 문장
EMPH_GAIN_DB = 2.0
EN_LONG_SPEED = 0.95         # 긴 영어 문장
EN_MAX_SPEED = 1.10          # 짧은 영어 구절
EN_LONG_CHARS = 15
UNIT_GAP = 0.12              # 한 장면 안 문장 사이 쉼(초)
SCENE_GAP = 0.30             # 장면 사이 쉼(초). 장면에 gap을 주면 그 값(퀴즈 생각 시간 등)
LEAD_IN = 0.5                # 맨 앞 무음
MAX_TAKES = {"ko": 5, "en": 8}
PASS_SCORE = {"ko": 0.88, "en": 1.0}


def parse_voice(voice):
    """목소리 id 확인. 'm1' → 'M1', '여성' → 'F1', '남성' → 'M1'. 모르는 id·섞은 목소리('F1+F3')는 ValueError."""
    v = (voice or DEFAULT_VOICE).strip().upper().replace(" ", "")
    v = VOICE_ALIASES.get(v, v)
    if v not in BASE_VOICES:
        raise ValueError(f"모르는 목소리: {voice!r}. 사용 가능: {', '.join(BASE_VOICES)}")
    return v


def parse_units(narration):
    """내레이션 → [{text, emph, lang}]. '|'로 나누고 앞의 '*'=강조, '@'=영어. 빈 조각은 버린다."""
    units = []
    for raw in str(narration or "").split("|"):
        s = raw.strip()
        emph = s.startswith("*")
        s = s.lstrip("*").strip()
        lang = "en" if s.startswith("@") else "ko"
        s = s.lstrip("@").strip().rstrip("*").strip()
        if s:
            units.append({"text": s, "emph": emph, "lang": lang})
    return units


def plain_text(narration):
    """자막·칠판 맞춤용 글자: 표시(|, *, @)를 빼고 공백을 정리한다."""
    return " ".join(u["text"] for u in parse_units(narration))


def unit_speed(unit, index):
    """문장 속도: 강조는 느리게, 영어는 단어가 빠지지 않게, 나머지는 빠르게 번갈아."""
    if unit["lang"] == "en":
        return EN_LONG_SPEED if len(unit["text"]) > EN_LONG_CHARS else min(FAST_SPEEDS[index % 2], EN_MAX_SPEED)
    if unit["emph"]:
        return EMPH_SPEED
    return FAST_SPEEDS[index % 2]


def retry_speed(speed, take, lang):
    """다시 만들 때 영어는 조금씩 느리게(단어가 빠지는 것을 줄임, 최저 0.85배). 한국어는 그대로."""
    if lang != "en":
        return speed
    return max(0.85, round(speed * (1 - 0.04 * take), 3))


def scenes_in_order(conti):
    scenes = sorted(conti.get("scenes", []), key=lambda s: s.get("no", 0))
    out = [s for s in scenes if parse_units(s.get("narration"))]
    if not out:
        raise ValueError("콘티에 내레이션이 없습니다")
    return out


def _norm(x):
    return re.sub(r"[^0-9a-z가-힣]", "", x.lower())


def score_heard(heard, text, lang):
    """받아쓰기 결과 채점(0~1). 영어는 대본 단어가 하나라도 빠지면 1 미만(clean 빠짐 같은 사고를 막음)."""
    if lang == "en":
        want = re.findall(r"[a-z']+", text.lower())
        got = set(re.findall(r"[a-z']+", heard.lower()))
        missing = [w for w in want if w not in got]
        return 1.0 if not missing else max(0.0, 0.6 - 0.1 * len(missing))
    if len(_norm(text)) <= 3:
        return 1.0  # 아주 짧은 말은 받아쓰기가 원래 못 알아듣는다 — 검사 생략
    return difflib.SequenceMatcher(None, _norm(heard), _norm(text)).ratio()


def trim(w, sr, threshold=0.004, pre=0.05, post=0.06):
    """앞뒤 무음을 자른다(첫 자음이 잘리지 않게 앞을 조금 남김)."""
    import numpy as np
    nz = np.where(np.abs(w) > threshold)[0]
    if len(nz) == 0:
        return w
    return w[max(nz[0] - int(pre * sr), 0): nz[-1] + int(post * sr)]


def build_timeline(scene_ids, durations, gaps, texts, captions=None):
    """장면별 시작·길이(초). 칠판 글씨·자막을 목소리에 맞출 때 쓴다. cap은 자막(없으면 읽은 글자)."""
    t, segs = LEAD_IN, []
    captions = captions or [None] * len(texts)
    for sid, d, g, txt, cap in zip(scene_ids, durations, gaps, texts, captions):
        segs.append({"id": sid, "start": round(t, 3), "dur": round(d, 3), "text": txt, "cap": cap or txt})
        t += d + g
    return {"total": round(t, 3), "segs": segs}


class Narrator:
    def __init__(self, voice, model, check, hf_fallback=True):
        if model == DEFAULT_MODEL:
            cache = os.environ.get("SUPERTONIC_CACHE_DIR") or Path.home() / ".cache" / "f2r-tts"
            model_dir = ensure_model(cache, hf_fallback=hf_fallback)
            from supertonic import TTS
            self.tts = TTS(model=model, model_dir=model_dir, auto_download=False)
        else:
            from supertonic import TTS
            self.tts = TTS(model=model, auto_download=hf_fallback)
        self.style = self.tts.get_voice_style(parse_voice(voice))
        self.sr = self.tts.sample_rate
        self.check = check
        self._whisper = None

    def heard(self, w, lang):
        import librosa
        if self._whisper is None:
            from faster_whisper import WhisperModel
            self._whisper = WhisperModel("small", device="cpu", compute_type="int8")
        y = librosa.resample(w, orig_sr=self.sr, target_sr=16000)
        segs, _ = self._whisper.transcribe(y, language=lang, beam_size=5)
        return "".join(s.text for s in segs)

    def unit(self, unit, index):
        """한 문장을 만든다. --check면 여러 번 만들어 받아쓰기 점수가 가장 높은 것을 고른다."""
        import numpy as np
        speed, lang = unit_speed(unit, index), unit["lang"]
        best_w, best_s = None, -1.0
        for take in range(MAX_TAKES[lang] if self.check else 1):
            sp = retry_speed(speed, take, lang)
            wav, _ = self.tts.synthesize(unit["text"], voice_style=self.style, lang=lang, speed=sp)
            w = np.asarray(wav, dtype=np.float32).reshape(-1)
            s = score_heard(self.heard(w, lang), unit["text"], lang) if self.check else 1.0
            if s > best_s:
                best_w, best_s = w, s
            if s >= PASS_SCORE[lang]:
                break
        w = trim(best_w, self.sr)
        if unit["emph"]:
            w = w * (10 ** (EMPH_GAIN_DB / 20))  # 음량만(음 높이 가공 없음)
        return w, best_s


def narrate(conti, voice, model, out, timeline_path=None, check=False, hf_fallback=True):
    nar = Narrator(voice, model, check, hf_fallback)
    import numpy as np
    import soundfile as sf
    sr, k = nar.sr, 0
    pieces = [np.zeros(int(LEAD_IN * sr), np.float32)]
    ids, durs, gaps, texts, caps, low, chars = [], [], [], [], [], [], 0
    for scene in scenes_in_order(conti):
        parts = []
        for u in parse_units(scene.get("narration")):
            w, s = nar.unit(u, k)
            k += 1
            chars += len(u["text"])
            if s < PASS_SCORE[u["lang"]]:
                low.append({"text": u["text"], "score": round(s, 2)})
            parts += [w, np.zeros(int(UNIT_GAP * sr), np.float32)]
        w = np.concatenate(parts[:-1])
        gap = float(scene.get("gap", SCENE_GAP))
        pieces += [w, np.zeros(int(gap * sr), np.float32)]
        ids.append(scene.get("no"))
        durs.append(len(w) / sr)
        gaps.append(gap)
        texts.append(plain_text(scene.get("narration")))
        caps.append(scene.get("caption"))  # 한글로 읽힌 영어(메이드)를 자막에선 made로
    audio = np.concatenate(pieces)
    wav_path = out if out.lower().endswith(".wav") else out + ".tmp.wav"
    sf.write(wav_path, audio, sr)
    if wav_path != out:
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", wav_path,
                        "-af", "loudnorm=I=-16:TP=-1.5", "-ar", "44100", "-b:a", "160k", out], check=True)
        os.remove(wav_path)
    timeline = build_timeline(ids, durs, gaps, texts, caps)
    if timeline_path:
        with open(timeline_path, "w", encoding="utf-8") as f:
            json.dump(timeline, f, ensure_ascii=False, indent=1)
    return timeline["total"], chars, low


def main():
    ap = argparse.ArgumentParser(description="코디 무료 목소리(CPU TTS)")
    ap.add_argument("--conti", required=True, help="콘티 JSON(scenes[].narration, 선택 scenes[].gap·caption)")
    ap.add_argument("--out", required=True, help="출력 음성(.wav/.mp3)")
    ap.add_argument("--timeline", help="장면별 시각 JSON 출력 경로(모션 그래픽 렌더에 씀)")
    ap.add_argument("--voice", help="목소리 id. 없으면 콘티 voice, 그것도 없으면 " + DEFAULT_VOICE)
    ap.add_argument("--model", default=DEFAULT_MODEL, choices=MODELS)
    ap.add_argument("--check", action="store_true", help="받아쓰기로 빠진 단어를 검사하고 다시 만든다(권장)")
    ap.add_argument("--no-hf-fallback", action="store_true", help="F2R 모델 다운로드 실패 시 중단")
    a = ap.parse_args()
    with open(a.conti, encoding="utf-8") as f:
        conti = json.load(f)
    voice = parse_voice(a.voice or conti.get("voice"))
    seconds, chars, low = narrate(conti, voice, a.model, a.out, a.timeline, a.check, not a.no_hf_fallback)
    print(json.dumps({"out": a.out, "seconds": seconds, "chars": chars, "voice": voice,
                      "model": a.model, "lowScores": low}, ensure_ascii=False))


if __name__ == "__main__":
    try:
        main()
    except (ValueError, RuntimeError) as e:
        sys.exit(str(e))
