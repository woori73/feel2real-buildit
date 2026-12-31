"""문항 번호와 디렉션을 읽는 소리를 만든다. 화면이 문제 녹음 앞에 이어 튼다(testprep.js의 TP.introUrls).

  python ops/testprep-audio/intros.py <폴더> [0/4]   # 나눠서 동시에. src/main/resources/static/testprep/img/audio-intro

  7.m4a "Number 7." · 69-70.m4a "Questions 69 and 70." · 81-83.m4a "Questions 81 through 83." · conversation.m4a "Listen to a conversation."
"""
import os, re, sys

LAST = 100


def texts():
    """파일 이름 → 읽을 글. 번호는 1~100, 묶음은 2~4문항."""
    out = {str(n): f"Number {n}." for n in range(1, LAST + 1)}
    for size in (2, 3, 4):
        for a in range(1, LAST - size + 2):
            out[f"{a}-{a + size - 1}"] = f"Questions {a} {'and' if size == 2 else 'through'} {a + size - 1}."
    out.update(conversation="Listen to a conversation.", announcement="Listen to an announcement.", talk="Listen to a talk.")
    return out


def heard_as(heard):
    """받아쓰기가 "Questions 5-7"로 적은 것은 through로 읽은 것이다."""
    return re.sub(r"(\d)\s*[-–]\s*(\d)", r"\1 through \2", heard)


def spelled(text):
    """숫자를 말로 바꾼 글. 숫자 그대로 읽혔을 때 잘못 들리면 이것으로 다시 읽힌다."""
    from num2words import num2words
    return re.sub(r"\d+", lambda m: num2words(int(m[0])), text)


def main(folder, part="0/1"):
    import numpy as np, soundfile as sf
    from faster_whisper import WhisperModel
    from supertonic import TTS
    from loud import louder
    from make import score
    tts = TTS(model="supertonic-2")
    voice, sr = tts.get_voice_style("M3"), tts.sample_rate  # 토익 안내 말과 같은 목소리
    ears = [WhisperModel(m, compute_type="int8", cpu_threads=1) for m in ("base.en", "small.en")]

    def right(y, text):
        x16 = np.interp(np.arange(0, len(y), sr / 16000), np.arange(len(y)), y).astype("float32")
        x16 = np.concatenate((x16, np.zeros(8000, "float32")))
        heard = ""
        for w in ears:
            heard = " ".join(s.text for s in w.transcribe(x16, language="en", beam_size=1)[0])
            if score(heard_as(heard), text) == 1:
                return True, heard
        return False, heard

    os.makedirs(folder, exist_ok=True)
    k, n = map(int, part.split("/"))
    for name, text in list(texts().items())[k::n]:
        dst = os.path.join(folder, name + ".m4a")
        if os.path.exists(dst):
            continue
        for take in range(8):
            y = np.asarray(tts.synthesize(text if take < 2 else spelled(text), voice_style=voice, lang="en", speed=1.0 - 0.04 * (take % 4))[0]).squeeze()
            ok, heard = right(y, text)
            if ok:
                break
        if not ok:
            print("다르게 들림:", name, text, "→", heard, flush=True)
        loud = np.flatnonzero(np.abs(y) > 0.01)
        y = np.concatenate((np.zeros(int(sr * 0.1)), y[max(0, loud[0] - int(sr * 0.03)):loud[-1] + int(sr * 0.08)], np.zeros(int(sr * 0.3))))
        sf.write(dst + ".wav", y, sr)
        louder(dst + ".wav", dst)
        os.remove(dst + ".wav")


if __name__ == "__main__":
    main(*sys.argv[1:])
