"""녹음 파일 목록(testprep_audio.js)을 만든다. 녹음 파일이 있는 대본만 들어간다.

  python3 ops/testprep-audio/index.py
"""
import json, os

HERE = os.path.dirname(os.path.abspath(__file__))
STATIC = os.path.join(HERE, "../../src/main/resources/static")


def index(scripts, names):
    """대본 이름 → 줄마다 읽은 성우("M-Au,W-Am,…"). 나라를 나누지 않은 iBT는 빈 글이다."""
    out = {}
    for x in scripts:
        if x["name"] in names:
            out[x["name"]] = ",".join(t[0] for t in x["turns"]) if x["type"].startswith("TOEIC") else ""
    return out


if __name__ == "__main__":
    scripts = json.load(open(os.path.join(HERE, "scripts.json"), encoding="utf-8"))
    names = {f[:-4] for f in os.listdir(os.path.join(STATIC, "testprep/img/audio")) if f.endswith(".m4a")}
    found = index(scripts, names)
    with open(os.path.join(STATIC, "js/testprep_audio.js"), "w", encoding="utf-8") as f:
        f.write("// ops/testprep-audio/index.py가 만든 파일. 손으로 고치지 않는다.\n// 녹음 이름 → 줄마다 읽은 성우(TOEIC). iBT는 빈 글.\nwindow.TPAudio = "
                + json.dumps(found, separators=(",", ":")).replace('","', '",\n"') + ";\n")
    print(len(found), "/", len(scripts), "남는 파일", sorted(names - set(found)))
