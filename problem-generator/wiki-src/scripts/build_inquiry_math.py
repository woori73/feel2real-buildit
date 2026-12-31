#!/usr/bin/env python3
"""inquiry-math.json의 $수식$을 MathML로 미리 바꿔 같은 파일의 mathml에 넣는다. 주제를 고친 뒤 다시 실행한다."""
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / ".claude/skills/codi-passage-guide/scripts"))
import tex  # noqa: E402

DATA = Path(__file__).resolve().parents[1] / "src/data/inquiry-math.json"


def formulas(topics):
    """주제 글 전체에서 $ 사이의 수식을 겹치지 않게 모은다."""
    return sorted(set(re.findall(r"\$(.+?)\$", "\n".join(strings(topics)))))


def strings(value):
    if isinstance(value, str):
        return [value]
    items = value.values() if isinstance(value, dict) else value if isinstance(value, list) else []
    return [s for v in items for s in strings(v)]


def convert(topics):
    return {f: tex.inline("$" + f + "$").replace(' xmlns="http://www.w3.org/1998/Math/MathML"', "") for f in formulas(topics)}


if __name__ == "__main__":
    topics = json.loads(DATA.read_text(encoding="utf-8"))["topics"]
    table = convert(topics)
    line = lambda v: json.dumps(v, ensure_ascii=False)  # noqa: E731
    DATA.write_text('{"topics":[\n' + ",\n".join("  " + line(t) for t in topics) + '\n],"mathml":{\n'
                    + ",\n".join(f"  {line(k)}: {line(v)}" for k, v in table.items()) + "\n}}\n", encoding="utf-8")
    print(len(topics), "주제", len(table), "수식")
