#!/usr/bin/env python3
"""코디 인강 (가) 칠판형 렌더러 — 승인된 콘티(scenes)를 받아 칠판·분필·내레이션·마스코트 mp4를 만든다.

설계: docs/codi/LECTURE_VIDEO_SPEC_r2.md / 작업자 런북: docs/codi/LECTURE_RENDER_WORKER.md
GPU 불필요(칠판·분필·합성은 CPU, 마스코트는 저장소 자산 재사용). 내레이션 음성은 작업자가 미리 만들어 넘긴다.

사용:
  python render_chalk.py --conti conti.json --narration narration.mp3 --out lecture.mp4
conti.json = {"concept": "...", "lengthSec": 20,
  "scenes": [{"no":1, "sec":8, "screen":"관계대명사\\nwho — 사람", "narration":"...", "visual":"..."}]}
출력: mp4 + stdout에 {"out","actualSeconds","plannedSec","scenes"} JSON(작업자가 f2r_lecture_finish의 actualSeconds로 쓴다).

- 저작권: 다른 회사 지문·문항·그림·캐릭터를 넣지 않는다(콘티 내용만 칠판에 쓴다). F2R 로고·마스코트만 얹는다.
- 비밀값(키·음성 원본 URL)을 로그로 남기지 않는다.
"""
import argparse
import json
import os
import subprocess
import sys

try:
    from PIL import Image, ImageDraw, ImageFont
except ImportError:
    sys.exit("Pillow가 필요합니다: pip install pillow")

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.abspath(os.path.join(HERE, "..", ".."))
DEFAULT_MASCOT = os.path.join(REPO, "src", "main", "resources", "static", "img", "agents", "codi")
KEY = (34, 52, 43)       # 칠판 녹색
CHALK = (238, 244, 238)
HILITE = (248, 236, 120)  # 강조 분필(노랑)


# 한글 글꼴만 둔다. 한글이 없는 글꼴(DejaVu·기본 글꼴)로 그리면 칠판 글씨가 □로 깨진다(차원연산4 검수 2026-12-02).
HANGUL_FONTS = (
    "C:/Windows/Fonts/malgunbd.ttf", "C:/Windows/Fonts/malgun.ttf",
    "/usr/share/fonts/truetype/nanum/NanumGothicBold.ttf",
    "/usr/share/fonts/truetype/nanum/NanumGothic.ttf",
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc",
    "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
    "/usr/share/fonts/noto-cjk/NotoSansCJK-Regular.ttc",
    "/System/Library/Fonts/AppleSDGothicNeo.ttc",
)
LENGTH_WARN_RATIO = 1.2  # 실제 길이가 계획보다 20% 넘게 길면 경고(한도 예약보다 많이 확정될 수 있음)


def has_hangul(font):
    """글꼴에 한글 글자가 있는지: '가'가 없는 글자(사용자 영역 U+F0000)와 같은 모양(□)이면 한글 없음."""
    probe = font.getmask("가")
    missing = font.getmask("\U000F0000")
    if probe.getbbox() is None:
        return False
    return probe.size != missing.size or bytes(probe) != bytes(missing)


def find_font_path(candidates=HANGUL_FONTS, explicit=None):
    """한글을 그릴 수 있는 글꼴 경로. 못 찾으면 렌더를 멈춘다(□ 글씨 영상을 만들지 않음)."""
    paths = [explicit] if explicit else list(candidates)
    for c in paths:
        if c and os.path.exists(c):
            try:
                if has_hangul(ImageFont.truetype(c, 32)):
                    return c
            except OSError:
                continue
    sys.exit("한글 글꼴을 찾지 못해 렌더를 멈춥니다(글씨가 □로 깨짐). 맑은 고딕·나눔고딕·Noto Sans CJK를 설치하거나"
             " --font로 한글 글꼴(.ttf/.ttc) 경로를 주세요.")


def length_warning(planned, actual, ratio=LENGTH_WARN_RATIO):
    """실제 길이가 계획(장면 합)보다 ratio배 넘게 길면 경고 문구, 아니면 None."""
    if planned > 0 and actual > planned * ratio:
        return (f"실제 길이 {actual:.1f}초가 계획 {planned}초보다 {round((actual / planned - 1) * 100)}% 깁니다"
                f"(기준 {round((ratio - 1) * 100)}%). 내레이션을 줄이거나 콘티 길이를 다시 승인받으세요.")
    return None


def load_mascot(mascot_dir, name, size):
    path = os.path.join(mascot_dir, name)
    if not os.path.exists(path):
        return []
    im = Image.open(path)
    out = []
    for i in range(getattr(im, "n_frames", 1)):
        im.seek(i)
        out.append(im.convert("RGBA").resize((size, size), Image.LANCZOS))
    return out


def dur(path):
    r = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration",
                        "-of", "csv=p=0", path], capture_output=True, text=True)
    try:
        return float(r.stdout.strip())
    except ValueError:
        return 0.0


def wrap(draw, text, font, maxw):
    lines = []
    for raw in text.split("\n"):
        cur = ""
        for word in raw.split(" "):
            t = (cur + " " + word).strip()
            if draw.textlength(t, font=font) <= maxw or not cur:
                cur = t
            else:
                lines.append(cur)
                cur = word
        lines.append(cur)
    return lines


def board(size, border_font):
    w, h = size
    im = Image.new("RGB", (w, h), KEY)
    d = ImageDraw.Draw(im)
    d.rectangle([14, 14, w - 14, h - 14], outline=(120, 92, 60), width=16)
    return im


def render(conti, narration, out, mascot_dir, fps, size, font_path=None):
    w, h = size
    font_path = font_path or find_font_path()
    title_font = ImageFont.truetype(font_path, max(28, h // 11))
    body_font = ImageFont.truetype(font_path, max(22, h // 18))
    scenes = conti.get("scenes") or []
    if not scenes:
        sys.exit("conti.scenes가 비어 있습니다.")
    concept = conti.get("concept", "")
    planned = sum(int(s.get("sec", 0)) for s in scenes)
    if planned <= 0:
        sys.exit("장면 시간(sec) 합이 0입니다.")
    narr_dur = dur(narration) if narration else 0.0
    total = max(planned, narr_dur, 1.0)
    nframes = int(round(total * fps))

    idle = load_mascot(mascot_dir, "idle-loop.webp", max(120, h // 4))
    result = load_mascot(mascot_dir, "result-loop.webp", max(120, h // 4)) or idle

    frames_dir = os.path.join(os.path.dirname(os.path.abspath(out)), "_frames")
    os.makedirs(frames_dir, exist_ok=True)
    for f in os.listdir(frames_dir):
        os.remove(os.path.join(frames_dir, f))

    # 장면 경계(초)
    bounds = []
    acc = 0
    for s in scenes:
        bounds.append((acc, acc + int(s.get("sec", 0)), s))
        acc += int(s.get("sec", 0))

    md = ImageDraw.Draw(Image.new("RGB", (10, 10)))
    for fi in range(nframes):
        t = fi / fps
        im = board(size, None)
        d = ImageDraw.Draw(im)
        if concept:
            d.text((70, 60), concept, font=title_font, fill=CHALK)
            d.line([70, 60 + title_font.size + 12, min(w - 70, 70 + md.textlength(concept, font=title_font) + 20),
                    60 + title_font.size + 12], fill=(200, 210, 200), width=4)
        # 현재 장면
        cur = next((b for b in bounds if b[0] <= t < b[1]), bounds[-1])
        s0, s1, s = cur
        screen = s.get("screen", "") or ""
        reveal = min(1.0, max(0.0, (t - s0) / max(0.5, (s1 - s0) * 0.6)))  # 앞 60%에 걸쳐 써진다
        y = 60 + title_font.size + 40
        for line in wrap(d, screen, body_font, w - 180):
            n = max(1, int(round(len(line) * reveal)))
            d.text((100, y), line[:n], font=body_font, fill=CHALK)
            y += body_font.size + 16
        # 마스코트(오른쪽 아래). 마지막 장면은 완료 몸짓.
        frames = result if (t >= total - 2.2 and result) else idle
        if frames:
            fr = frames[int(t * 16) % len(frames)]
            im = im.convert("RGBA")
            im.alpha_composite(fr, (w - fr.width - 24, h - fr.height - 20))
            im = im.convert("RGB")
        im.save(os.path.join(frames_dir, f"{fi:05d}.png"))

    # 합성: 프레임 → 영상(+ 내레이션)
    cmd = ["ffmpeg", "-y", "-loglevel", "error", "-r", str(fps), "-i", os.path.join(frames_dir, "%05d.png")]
    if narration:
        cmd += ["-i", narration, "-c:a", "aac", "-b:a", "160k",
                "-filter_complex", f"[1:a]apad=whole_dur={total:.2f}[a]", "-map", "0:v", "-map", "[a]"]
    cmd += ["-c:v", "libx264", "-pix_fmt", "yuv420p", "-t", f"{total:.2f}", out]
    subprocess.run(cmd, check=True)
    for f in os.listdir(frames_dir):
        os.remove(os.path.join(frames_dir, f))
    os.rmdir(frames_dir)
    actual = round(dur(out), 2)
    info = {"out": out, "actualSeconds": actual, "plannedSec": planned, "scenes": len(scenes)}
    warning = length_warning(planned, actual)
    if warning:
        info["warning"] = warning
        print("경고: " + warning, file=sys.stderr)
    return info


def main():
    ap = argparse.ArgumentParser(description="코디 인강 (가) 칠판형 렌더러")
    ap.add_argument("--conti", required=True, help="콘티 JSON 파일(scenes 포함)")
    ap.add_argument("--narration", help="내레이션 음성 파일(mp3/wav). 없으면 무음 길이=장면 합")
    ap.add_argument("--out", required=True, help="출력 mp4 경로")
    ap.add_argument("--mascot-dir", default=DEFAULT_MASCOT, help="마스코트 webp 폴더(기본: 저장소 static)")
    ap.add_argument("--fps", type=int, default=24)
    ap.add_argument("--size", default="1280x720")
    ap.add_argument("--font", help="한글 글꼴 경로(.ttf/.ttc). 없으면 자동 탐색, 한글 글꼴이 없으면 중단")
    a = ap.parse_args()
    font_path = find_font_path(explicit=a.font)  # 프레임을 그리기 전에 먼저 확인
    with open(a.conti, encoding="utf-8") as f:
        conti = json.load(f)
    w, h = (int(x) for x in a.size.lower().split("x"))
    info = render(conti, a.narration, a.out, a.mascot_dir, a.fps, (w, h), font_path)
    print(json.dumps(info, ensure_ascii=False))


if __name__ == "__main__":
    main()
