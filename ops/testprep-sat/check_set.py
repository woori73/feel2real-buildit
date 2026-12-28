#!/usr/bin/env python3
"""SAT·AP 묶음(JSON) 확인. 사용: python3 check_set.py 파일.json [...]  문제가 없으면 「통과」만 나온다."""
import json, re, sys
from collections import Counter
from fractions import Fraction

LENGTH = {"Words in Context": (40, 95), "Text Structure and Purpose": (65, 140), "Cross-Text Connections": (120, 190),
          "Central Ideas and Details": (65, 150), "Command of Evidence (Textual)": (50, 140), "Command of Evidence (Quantitative)": (60, 160),
          "Inferences": (65, 140), "Boundaries": (28, 75), "Form, Structure, and Sense": (28, 75), "Transitions": (40, 95), "Rhetorical Synthesis": (45, 110)}
RW = ["Craft and Structure", "Information and Ideas", "Standard English Conventions", "Expression of Ideas"]
MATH = {"Algebra": (6, 9), "Advanced Math": (6, 9), "Problem-Solving and Data Analysis": (2, 4), "Geometry and Trigonometry": (2, 4)}
HYPE = ["최정예", "총력전", "융합", "함정 그대로"]

def num(s):
    s = s.strip()
    return Fraction(s) if re.fullmatch(r"-?\d+(\.\d+)?|-?\d+/\d+|-?\.\d+", s) else None

def check(d):
    e, qs, kind = [], d["questions"], d["kind"]
    want = {"RW": 27, "MATH": 22, "AP_MC": 45}[kind]
    if len(qs) != want: e.append(f"문항 {len(qs)}개(필요 {want})")
    if [q["no"] for q in qs] != list(range(1, len(qs) + 1)): e.append("번호가 1부터 이어지지 않음")
    for q in qs:
        n, need = q["no"], ["domain", "skill", "difficulty", "prompt", "answer", "evidence", "solution", "translation", "vocab", "strategy"]
        for k in need:
            if not q.get(k): e.append(f"{n}: {k} 비어 있음")
        text = json.dumps(q, ensure_ascii=False)
        if any(h in text for h in HYPE): e.append(f"{n}: 쓰지 않는 말")
        for v in q.values():
            if isinstance(v, str) and re.search(r"<[a-z/]|\$\$|\\\(|\\d?frac\{[^{}]*\{", v): e.append(f"{n}: 허용하지 않는 서식")
        if re.search(r"정답은|정답이|\([A-D]\)", q.get("strategy", "")): e.append(f"{n}: 전략에 정답이 드러남")
        if q.get("choices"):
            c, a, w = q["choices"], q["answer"], q.get("wrong", {})
            L = "ABCD"
            if len(c) != 4 or len(set(c)) != 4: e.append(f"{n}: 보기 4개가 서로 달라야 함")
            if a not in L: e.append(f"{n}: 정답 글자"); continue
            if sorted(w) != sorted(set(L) - {a}): e.append(f"{n}: 오답 해설 글자가 맞지 않음")
            for k, v in w.items():
                if len(v) < 45: e.append(f"{n}: ({k}) 오답 해설이 너무 짧음({len(v)}자)")
                if "\n" in v: e.append(f"{n}: ({k}) 오답 해설은 한 줄")
        else:
            if kind != "MATH": e.append(f"{n}: 보기 없음")
            for a in q["answer"].split("|"):
                if num(a) is None or len(a) > (6 if a.startswith("-") else 5): e.append(f"{n}: 직접 입력 답 형식 {a}")
        if len(q.get("solution", "")) < 80: e.append(f"{n}: 풀이가 너무 짧음")
        for k in ("evidence", "solution"):
            if re.search(r"(^|\n)오답( 풀이)?\s*[:\n]", q.get(k, "")): e.append(f"{n}: {k}에 「오답」 줄 금지")
        if kind == "RW":
            words, (lo, hi) = len(q.get("passage", "").split()), LENGTH.get(q["skill"], (28, 190))
            if not lo <= words <= hi: e.append(f"{n}: {q['skill']} 지문 {words}단어({lo}~{hi})")
    dom = Counter(q["domain"] for q in qs)
    if kind == "RW":
        mean = sum(len(q.get("passage", "").split()) for q in qs) / len(qs)
        for q in qs:
            need = 15 if q["skill"] == "Rhetorical Synthesis" else 0 if q["domain"] in (RW[2],) or q["skill"] in ("Words in Context", "Transitions") else 10
            size = sum(len(x.split()) for x in q["choices"]) / 4
            if size < need: e.append(f"{q['no']}: 보기 평균 {size:.0f}단어({need} 이상)")
        if mean < 68: e.append(f"지문 평균 {mean:.0f}단어(68 이상)")
        ends = Counter(re.split(r"(?<=다\.)\s+", q.get("solution", "").strip())[-1] for q in qs)
        if max(ends.values()) > 2: e.append("풀이 끝에 같은 문장을 되풀이함")
        if sum(v.count("고르기 쉽다") for q in qs for v in q.get("wrong", {}).values()) > 25: e.append("오답 해설이 같은 틀(「고르기 쉽다」)을 되풀이함")
        order = [RW.index(q["domain"]) if q["domain"] in RW else -1 for q in qs]
        if -1 in order or order != sorted(order): e.append("영역 차례가 실제 시험과 다름")
        for k, (lo, hi) in zip(RW, [(6, 8), (6, 8), (5, 8), (4, 7)]):
            if not lo <= dom[k] <= hi: e.append(f"{k} {dom[k]}문항({lo}~{hi})")
    if kind == "MATH":
        for k, (lo, hi) in MATH.items():
            if not lo <= dom[k] <= hi: e.append(f"{k} {dom[k]}문항({lo}~{hi})")
        spr = sum(not q.get("choices") for q in qs)
        if not 5 <= spr <= 6: e.append(f"직접 입력 {spr}문항(5~6)")
    keys = Counter(q["answer"] for q in qs if q.get("choices"))
    mc = sum(keys.values())
    for L in "ABCD":
        if not mc * .15 <= keys[L] <= mc * .36: e.append(f"정답 {L}가 {keys[L]}개로 치우침")
    run = [q["answer"] for q in qs if q.get("choices")]
    if any(run[i] == run[i+1] == run[i+2] == run[i+3] for i in range(len(run) - 3)): e.append("같은 정답 글자가 4번 이어짐")
    longest = sum(len(q["choices"]["ABCD".index(q["answer"])]) == max(map(len, q["choices"])) for q in qs if q.get("choices") and max(map(len, q["choices"])) > 40)
    longs = sum(1 for q in qs if q.get("choices") and max(map(len, q["choices"])) > 40)
    if longs >= 8 and longest > longs * .45: e.append(f"긴 보기 {longs}문항 중 {longest}문항에서 정답이 가장 김")
    return e

if __name__ == "__main__":
    bad = 0
    for f in sys.argv[1:]:
        errs = check(json.load(open(f, encoding="utf-8")))
        bad += bool(errs)
        print(f, "통과" if not errs else "\n  " + "\n  ".join(errs))
    sys.exit(bad)
