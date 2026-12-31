"""녹음의 소리 크기를 휴대폰에서 잘 들리게 맞춘다(-13 LUFS 안팎, 찌그러지지 않게 큰 소리는 눌러 둔다).

  python3 ops/testprep-audio/loud.py <파일.m4a> …        # 그 자리에서 바꾼다. ffmpeg 필요
"""
import os, re, subprocess, sys
from concurrent.futures import ThreadPoolExecutor

TARGET = -13.0
SQUEEZE = "acompressor=threshold=-24dB:ratio=3:attack=5:release=120"


def loudness(report):
    """ffmpeg ebur128 보고의 마지막 전체 크기(LUFS)."""
    return float(re.findall(r"\bI:\s+(-?[\d.]+) LUFS", report)[-1])


def filters(now):
    """지금 크기(now LUFS)를 TARGET으로 올리는 ffmpeg 필터."""
    return f"{SQUEEZE},volume={TARGET - now:.1f}dB,aresample=96000,alimiter=limit=0.7:level=false:attack=2:release=50,aresample=24000"


def louder(src, dst):
    run = lambda *a: subprocess.run(["ffmpeg", "-nostdin", "-hide_banner", "-y", "-i", src, *a], check=True, capture_output=True, text=True).stderr
    now = loudness(run("-af", SQUEEZE + ",apad=whole_dur=1,ebur128", "-f", "null", "-"))  # 1초보다 짧으면 크기를 재지 못해 뒤를 늘려 잰다
    run("-af", filters(now), "-ac", "1", "-c:a", "aac", "-b:a", "40k", "-movflags", "+faststart", "-f", "ipod", dst)


def replace(path):
    louder(path, path + ".tmp")
    os.replace(path + ".tmp", path)


if __name__ == "__main__":
    with ThreadPoolExecutor(os.cpu_count()) as pool:
        print(len(list(pool.map(replace, sys.argv[1:]))), "개")
