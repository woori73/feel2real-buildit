#!/usr/bin/env python3
"""디지털 모의고사 듣기 대본(scripts.json)을 무료 음성(Supertonic, CPU)으로 읽어 m4a로 만든다.

  pip install supertonic==1.3.1 faster-whisper soundfile numpy num2words   # ffmpeg 필요
  python make.py --out <폴더> [--part 0/3] [--only 이름,이름] [--accents <모델 폴더>]

문장마다 받아쓰기로 대본과 견주어, 낮으면 다시 읽혀 가장 잘 맞는 것을 쓴다. 결과는 <폴더>/report-*.jsonl.
"""
import argparse, difflib, json, os, re, subprocess, sys

SPEED = 1.0
PASS = 0.97
TAKES = 5
RMS_DB = -20.0


def words(text):
    """받아쓰기와 견줄 낱말 목록: 숫자는 말로, 부호·대소문자는 없앤다."""
    from num2words import num2words
    t = re.sub(r"\b(mr|ms|mrs|dr)\.", r"\1", text.lower().replace("’", "'"))
    t = re.sub(r"(\d),(\d{3})\b", r"\1\2", t)
    t = re.sub(r"\$(\d+)", lambda m: m[1] + (" dollar" if m[1] == "1" else " dollars"), t)
    t = re.sub(r"(\d)\.(\d)", r"\1 point \2", t).replace("%", " percent")
    t = re.sub(r"\b(1[1-9])(\d\d)(s?)\b", lambda m: num2words(int(m[1] + m[2]), to="year").replace("-", " ") + m[3], t)
    t = re.sub(r"\d+", lambda m: " " + num2words(int(m[0])).replace("-", " ").replace(" and ", " ") + " ", t)
    return re.sub(r"[^a-zé' ]", " ", t).replace("'", "").split()


def score(heard, text):
    a, b = "".join(words(heard)), "".join(words(text))
    return difflib.SequenceMatcher(None, a, b, autojunk=False).ratio()


def misheard(heard, text):
    """대본과 다르게 들린 곳의 수(빠진 말, 되풀이한 말, 다른 말). 붙여 쓰기나 비슷한 철자(labour·labor)는 세지 않는다."""
    a, b, n = words(text), words(heard), 0
    for op, i, j, k, l in difflib.SequenceMatcher(None, a, b, autojunk=False).get_opcodes():
        x, y = "".join(a[i:j]), "".join(b[k:l])
        if op != "equal" and difflib.SequenceMatcher(None, x, y).ratio() < 0.6:
            n += 1
    return n


def spoken(text):
    """소리 내어 읽을 글: 줄표는 쉼표로, 줄바꿈은 띄어쓰기로."""
    return re.sub(r"\s+", " ", re.sub(r"\s*—\s*", ", ", text)).strip()


def pieces(text, limit=160):
    """긴 글을 문장 끝에서 나눠 limit 글자 안팎의 묶음으로 만든다(길게 읽히면 짧은 낱말을 빼먹는다)."""
    out = []
    for s in re.split(r"(?<=[.?!])(?<!\b[A-Z][a-z]\.)(?<!\b[A-Z][a-z][a-z]\.) (?=[A-Z])", text):
        if out and len(out[-1]) + len(s) < limit:
            out[-1] += " " + s
        else:
            out.append(s)
    return out


def option(kind, text):
    """Part 1·2의 보기 머리("A. ")를 떼어 (글자, 나머지)로 준다. 보기가 아니면 (None, 글)."""
    m = re.match(r"([A-D])\. (.+)", text, re.S) if kind in ("TOEIC_P1", "TOEIC_P2") else None
    return (m[1], m[2]) if m else (None, text)


def pause(kind, i, turns):
    if kind == "TOEIC_P2":
        return 0.9 if i == 0 else 0.6
    if kind == "TOEIC_P1":
        return 0.7
    if i == 0 and turns[0][0] == "M3":
        return 0.9
    return 0.35


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", required=True)
    ap.add_argument("--part", default="0/1")
    ap.add_argument("--only", default="")
    ap.add_argument("--exam", default="", help="시험 코드에 이 글자가 든 것만")
    ap.add_argument("--accents", default="", help="토익의 네 나라 발음 모델 폴더(accents.py)")
    ap.add_argument("--seed", type=int, default=0, help="네 나라 발음을 다르게 다시 읽힐 때 바꾼다")
    a = ap.parse_args()
    import numpy as np, soundfile as sf
    from faster_whisper import WhisperModel
    from supertonic import TTS
    tts = TTS(model="supertonic-2")
    style = {v: tts.get_voice_style(v) for v in ("F1", "F3", "M1", "M2", "M3")}
    threads = int(os.environ.get("OMP_NUM_THREADS", "4"))
    ears = [WhisperModel(m, compute_type="int8", cpu_threads=threads) for m in ("base.en", "small.en")]
    sr = tts.sample_rate
    acc = None
    if a.accents:
        from accents import Accents
        acc = Accents(a.accents, threads)

    def read(say, voice, take):
        if voice in style:
            return np.asarray(tts.synthesize(say, voice_style=style[voice], lang="en", speed=SPEED - 0.03 * take)[0]).squeeze()
        y = acc.say(say, voice, seed=a.seed + take)
        return np.interp(np.arange(0, len(y), acc.sample_rate / sr), np.arange(len(y)), y)

    k, n = map(int, a.part.split("/"))
    here = os.path.dirname(os.path.abspath(__file__))
    items = json.load(open(os.path.join(here, "scripts.json"), encoding="utf8"))
    only = set(filter(None, a.only.split(",")))
    items = [x for x in items if x["name"] in only] if only else [x for x in items if a.exam in x["exam"]][k::n]
    os.makedirs(a.out, exist_ok=True)
    rep = open(os.path.join(a.out, f"report-{k}.jsonl"), "a", encoding="utf8")

    def level(y):
        loud = y[np.abs(y) > 0.02]
        return np.clip(y * (10 ** (RMS_DB / 20) / np.sqrt(np.mean(loud ** 2)) * 1.6), -0.95, 0.95)

    def letter(voice, name):
        """보기 머리 글자(letters/<성우>_<글자>.wav). 글자만 읽히면 불안정해 한 번 골라 둔 것을 쓴다."""
        y, r = sf.read(os.path.join(here, "letters", f"{voice}_{name}.wav"))
        return level(np.interp(np.arange(0, len(y), r / sr), np.arange(len(y)), y))

    def hear(y, say):
        """작은 받아쓰기로 먼저 듣고, 대본과 다르면 큰 받아쓰기로 다시 듣는다."""
        t = np.arange(0, len(y), sr / 16000)
        x16 = np.interp(t, np.arange(len(y)), y).astype("float32")
        for w in ears:
            h = " ".join(s.text for s in w.transcribe(x16, language="en", beam_size=1)[0])
            if score(h, say) >= PASS and not misheard(h, say):
                break
        return h

    for x in items:
        dst = os.path.join(a.out, x["name"] + ".m4a")
        if os.path.exists(dst) and not only:
            continue
        out, low = [np.zeros(int(sr * 0.3))], []
        heads = [option(x["type"], t) for _, t in x["turns"]]
        parts = [(i, v, p) for i, (v, _) in enumerate(x["turns"]) for p in pieces(heads[i][1])]
        for j, (i, voice, text) in enumerate(parts):
            say, best = spoken(text), ((-99, 0), None, "")
            for take in range(TAKES):
                y = read(say, voice, take)
                h = hear(y, say)
                s = (-misheard(h, say), score(h, say))
                if s > best[0]:
                    best = (s, y, h)
                if s >= (0, PASS):
                    break
            s, y, h = best
            if s < (0, PASS):
                low.append([i, s[0], round(s[1], 3), say, h])
            y = level(y)
            if heads[i][0] and (j == 0 or parts[j - 1][0] != i):
                out += [letter(voice, heads[i][0]), np.zeros(int(sr * 0.3))]
            more = j + 1 < len(parts) and parts[j + 1][0] == i
            out += [y, np.zeros(int(sr * (0.25 if more else pause(x["type"], i, x["turns"]))))]
        y = np.concatenate(out)
        wav = dst + ".wav"
        sf.write(wav, y, sr)
        subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", wav, "-ar", "24000", "-ac", "1", "-c:a", "aac", "-b:a", "32k",
                        "-movflags", "+faststart", dst], check=True)
        os.remove(wav)
        rep.write(json.dumps({"name": x["name"], "exam": x["exam"], "no": x["no"], "sec": round(len(y) / sr, 1), "low": low}, ensure_ascii=False) + "\n")
        rep.flush()


if __name__ == "__main__":
    main()
