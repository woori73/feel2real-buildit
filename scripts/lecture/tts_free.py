#!/usr/bin/env python3
"""코디 무료 목소리(TTS) — 콘티 내레이션을 CPU에서 음성 파일로 만든다. 가입·키·GPU 불필요.

엔진: Supertonic(Supertone, ONNX, CPU). 모델 라이선스 OpenRAIL-M(상업 사용 가능, 사칭·기만 등 금지 용도 있음).
설계: docs/codi/LECTURE_RENDER_WORKER.md (목소리 기본값), docs/codi/CODI_CALL_INBOUND_SPEC_r1.md (전화 응대 목소리)

사용:
  pip install supertonic==1.3.1        # 첫 실행 때 모델을 Hugging Face에서 내려받는다(약 250~400MB)
  python tts_free.py --conti conti.json --out narration.mp3 [--voice F1] [--model supertonic-2]

목소리 id (콘티 `voice`):
  - 기본 목소리: F1·F3·F4(여성), M1·M2·M3(남성)  ※ F2·F5·M4·M5는 원장 결정으로 삭제
  - 섞은 목소리: "F1+F3"처럼 같은 모델의 목소리 두 개를 반씩 섞는다(새 샘플 목소리)
  - 비우면 DEFAULT_VOICE
출력: 음성 파일 + stdout에 {"out","seconds","chars","voice","model"} JSON(chars는 원가 기록용 글자 수).
"""
import argparse
import json
import os
import subprocess
import sys

DEFAULT_MODEL = "supertonic-2"
DEFAULT_VOICE = "F1"
# 2026-12-04 원장 결정: F2·F5·M4·M5는 쓰지 않는다(샘플 비교 후 삭제).
BASE_VOICES = ("F1", "F3", "F4", "M1", "M2", "M3")
MODELS = ("supertonic-2", "supertonic-3")


def parse_voice(voice):
    """목소리 id → 섞을 기본 목소리 목록. 'F1' → ['F1'], 'F1+F3' → ['F1','F3']. 모르는 id는 ValueError."""
    v = (voice or DEFAULT_VOICE).strip().upper().replace(" ", "")
    parts = v.split("+")
    if len(parts) > 2 or any(p not in BASE_VOICES for p in parts):
        raise ValueError(f"모르는 목소리: {voice!r}. 사용 가능: {', '.join(BASE_VOICES)} 또는 'F1+F3' 형식")
    return parts


def narration_text(conti):
    """장면 번호 순서대로 내레이션을 이어 붙인다. 빈 내레이션은 건너뛴다."""
    scenes = sorted(conti.get("scenes", []), key=lambda s: s.get("no", 0))
    lines = [str(s.get("narration") or "").strip() for s in scenes]
    text = " ".join(x for x in lines if x)
    if not text:
        raise ValueError("콘티에 내레이션이 없습니다")
    return text


def load_style(tts, parts):
    """기본 목소리 하나는 그대로, 두 개면 스타일 벡터를 반씩 섞는다."""
    if len(parts) == 1:
        return tts.get_voice_style(parts[0])
    from supertonic.core import Style
    a, b = (tts.get_voice_style(p) for p in parts)
    return Style((a.ttl + b.ttl) / 2, (a.dp + b.dp) / 2)


def synthesize(text, voice, model, out, lang="ko"):
    from supertonic import TTS
    parts = parse_voice(voice)
    tts = TTS(model=model)
    wav, duration = tts.synthesize(text, voice_style=load_style(tts, parts), lang=lang)
    wav_path = out if out.lower().endswith(".wav") else out + ".tmp.wav"
    tts.save_audio(wav, wav_path)
    if wav_path != out:
        # 음량을 맞춰(-17 LUFS, 피크 -1.5 dBTP) mp3로 저장
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", wav_path,
                        "-af", "loudnorm=I=-17:TP=-1.5", "-ar", "44100", "-b:a", "128k", out], check=True)
        os.remove(wav_path)
    return float(duration[0]), "+".join(parts)


def main():
    ap = argparse.ArgumentParser(description="코디 무료 목소리(CPU TTS)")
    ap.add_argument("--conti", required=True, help="콘티 JSON(scenes[].narration)")
    ap.add_argument("--out", required=True, help="출력 음성(.mp3/.wav)")
    ap.add_argument("--voice", help="목소리 id. 없으면 콘티 voice, 그것도 없으면 " + DEFAULT_VOICE)
    ap.add_argument("--model", default=DEFAULT_MODEL, choices=MODELS)
    a = ap.parse_args()
    with open(a.conti, encoding="utf-8") as f:
        conti = json.load(f)
    text = narration_text(conti)
    seconds, voice = synthesize(text, a.voice or conti.get("voice"), a.model, a.out)
    print(json.dumps({"out": a.out, "seconds": round(seconds, 2), "chars": len(text),
                      "voice": voice, "model": a.model}, ensure_ascii=False))


if __name__ == "__main__":
    try:
        main()
    except ValueError as e:
        sys.exit(str(e))
