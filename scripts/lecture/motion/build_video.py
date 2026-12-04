#!/usr/bin/env python3
"""코디 인강 모션 그래픽 마무리: 프레임 + 내레이션 + 효과음 → mp4.

사용: python build_video.py --frames frames --narration narration.wav --timeline timeline.json --out lecture.mp4
- 효과음은 저작권 걱정이 없도록 코드로 직접 만든다(pop·tick·ding·buzz·whoosh). 음량은 내레이션보다 작게.
- 최종 음량: -16 LUFS, 피크 -1.5 dBTP(유튜브 기준).
출력: stdout에 {"out","actualSeconds"} JSON(f2r_lecture_finish의 actualSeconds로 쓴다).
"""
import argparse
import json
import os
import subprocess
import sys

SR = 44100
SFX_VOLUME = 0.35
SFX_TYPES = ("pop", "tick", "ding", "buzz", "whoosh")


def sfx_wave(kind, sr=SR):
    """효과음 한 개(모노 float). 모르는 종류는 ValueError."""
    import numpy as np

    def env(n, dec):
        return np.exp(-np.linspace(0, dec, n))
    if kind == "pop":
        n = int(.09 * sr); f = np.linspace(500, 950, n)
        return .5 * np.sin(2 * np.pi * np.cumsum(f) / sr) * env(n, 7)
    if kind == "tick":
        n = int(.035 * sr); t = np.arange(n) / sr
        return .35 * np.sin(2 * np.pi * 1600 * t) * env(n, 9)
    if kind == "ding":
        n = int(.6 * sr); t = np.arange(n) / sr
        return .3 * (np.sin(2 * np.pi * 1318 * t) + .6 * np.sin(2 * np.pi * 1976 * t)) * env(n, 6)
    if kind == "buzz":
        n = int(.22 * sr); t = np.arange(n) / sr
        return .18 * np.sign(np.sin(2 * np.pi * 140 * t)) * env(n, 4)
    if kind == "whoosh":
        n = int(.3 * sr); x = np.random.default_rng(1).standard_normal(n)
        x = np.convolve(x, np.ones(40) / 40, "same")
        return .35 * x * np.sin(np.linspace(0, np.pi, n))
    raise ValueError(f"모르는 효과음: {kind!r} (가능: {', '.join(SFX_TYPES)})")


def sfx_track(events, total, sr=SR):
    """[{t,type}] → total초 길이 효과음 트랙. 범위를 벗어난 소리는 잘라 낸다."""
    import numpy as np
    out = np.zeros(int(sr * total), dtype=np.float64)
    for e in events:
        i = int(float(e["t"]) * sr)
        if i < 0 or i >= len(out):
            continue
        w = sfx_wave(e["type"], sr)
        out[i:i + len(w)] += w[:len(out) - i]
    return np.clip(out * 0.5, -1, 1)


def build(frames, narration, timeline, out, fps=30):
    import numpy as np
    import soundfile as sf
    total = json.load(open(timeline, encoding="utf-8"))["total"]
    events = json.load(open(os.path.join(frames, "sfx.json"), encoding="utf-8"))
    sfx_path = os.path.join(frames, "sfx.wav")
    sf.write(sfx_path, sfx_track(events, total).astype(np.float32), SR)
    mix = os.path.join(frames, "mix.wav")
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", narration, "-i", sfx_path, "-filter_complex",
                    f"[1]volume={SFX_VOLUME}[s];[0][s]amix=inputs=2:duration=longest:normalize=0,apad=pad_dur=4,"
                    f"loudnorm=I=-16:TP=-1.5,aresample={SR}[a]", "-map", "[a]", "-t", str(total), mix], check=True)
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-framerate", str(fps), "-i", os.path.join(frames, "%05d.jpg"),
                    "-i", mix, "-c:v", "libx264", "-preset", "medium", "-crf", "20", "-pix_fmt", "yuv420p",
                    "-c:a", "aac", "-b:a", "160k", "-t", str(total), "-movflags", "+faststart", out], check=True)
    dur = float(subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", out],
                               capture_output=True, text=True, check=True).stdout.strip())
    return round(dur, 2)


def main():
    ap = argparse.ArgumentParser(description="코디 인강 모션 그래픽 mp4 합성")
    ap.add_argument("--frames", required=True, help="record.js 출력 폴더(프레임·sfx.json)")
    ap.add_argument("--narration", required=True, help="tts_free.py 음성")
    ap.add_argument("--timeline", required=True, help="tts_free.py --timeline 출력")
    ap.add_argument("--out", required=True)
    ap.add_argument("--fps", type=int, default=30)
    a = ap.parse_args()
    print(json.dumps({"out": a.out, "actualSeconds": build(a.frames, a.narration, a.timeline, a.out, a.fps)}))


if __name__ == "__main__":
    try:
        main()
    except ValueError as e:
        sys.exit(str(e))
