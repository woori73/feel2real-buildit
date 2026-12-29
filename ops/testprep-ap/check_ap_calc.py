#!/usr/bin/env python3
"""AP 미적분 AB·BC 묶음(JSON) 확인. 사용: python3 check_ap_calc.py 파일.json [...]  문제가 없으면 「통과」만 나온다."""
import json, os, re, sys
from collections import Counter
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "../testprep-sat"))
from figure import svg

LETTERS = "ABCD"
# 공식 과정 설명서(2026년 7월)의 단원 비율을 42문항으로 바꾼 범위
UNITS = {"CALCAB": {1: (5, 6), 2: (5, 6), 3: (3, 4), 4: (5, 6), 5: (7, 8), 6: (7, 8), 7: (3, 4), 8: (5, 6)},
         "CALCBC": {1: (3, 4), 2: (3, 4), 3: (3, 4), 4: (3, 4), 5: (5, 6), 6: (7, 8), 7: (3, 4), 8: (3, 4), 9: (5, 6), 10: (7, 8)}}
SKILLS = {1: (21, 29), 2: (7, 12), 3: (5, 8)}
SHARE = {"justify": (10, 18), "interpret": (2, 6)}
TASKS = {"setup", "compute", "justify", "interpret"}
FRAME = re.compile(r"잘못 읽었다|선택에는 다음 오류|선택 시 |문제의 상황에 맞는 표현")
MATH = re.compile(r"\\\((.+?)\\\)|\\\[(.+?)\\\]", re.S)

def between(got, want, name, e):
    for k, (lo, hi) in want.items():
        if not lo <= got[k] <= hi: e.append(f"{name} {k}: {got[k]}개({lo}~{hi})")

def formula(s, name, e):
    """수식 여닫음과 중괄호 짝, 수식 밖에 남은 LaTeX를 본다."""
    if s.count("\\(") != s.count("\\)") or s.count("\\[") != s.count("\\]"): e.append(f"{name}: 수식 여닫음이 맞지 않음")
    for m in MATH.finditer(s):
        t = re.sub(r"\\[{}]", "", m[1] or m[2])
        if t.count("{") != t.count("}"): e.append(f"{name}: 중괄호 짝 {m[0][:40]}")
        if re.search(r"[가-힣]", t): e.append(f"{name}: 수식 안의 한글 {m[0][:40]}")
    rest = MATH.sub("", s)
    if re.search(r"\\[a-zA-Z]+|\^|(?<![\w가-힣])[a-z]'?\([a-z0-9]\)", rest): e.append(f"{name}: 수식 표시 밖의 식 「{re.search(r'.{0,15}(?:[a-zA-Z]+|^|[a-z].?[(][a-z0-9][)])', rest)[0][:40]}」")
    if re.search(r"<[a-z/]|\*\*", rest): e.append(f"{name}: 허용하지 않는 서식")

def drawn(f, name, e):
    try: svg(f)
    except Exception as x: e.append(f"{name}: 그림을 그릴 수 없음({x})")

def check_mc(d):
    e, qs = [], d["questions"]
    if [q["no"] for q in qs] != list(range(1, 43)): return ["문항이 1~42가 아님"]
    for q in qs:
        n, a, ch, w = q["no"], q["answer"], q["choices"], q.get("wrong", {})
        for k in ("prompt", "evidence", "solution", "translation", "vocab", "strategy", "topic"):
            if not q.get(k): e.append(f"{n}: {k} 비어 있음")
        if q.get("part") != ("A" if n < 30 else "B"): e.append(f"{n}: part는 1~29 A, 30~42 B")
        if q.get("difficulty") not in ("easy", "medium", "hard"): e.append(f"{n}: difficulty")
        if not str(q["topic"]).startswith(f"{q['unit']}."): e.append(f"{n}: topic은 「{q['unit']}.번호 이름」")
        if len(ch) != 4 or len(set(ch)) != 4 or a not in LETTERS: e.append(f"{n}: 보기 4개·정답"); continue
        if sorted(w) != sorted(set(LETTERS) - {a}): e.append(f"{n}: 오답 해설 글자")
        if len(set(w.values())) != len(w): e.append(f"{n}: 같은 오답 해설")
        for k, v in w.items():
            if len(v) < 25 or "\n" in v or FRAME.search(v): e.append(f"{n}: ({k}) 오답 해설은 25자 이상 한 줄, 되풀이되는 틀 금지")
        if len(q["solution"]) < 80: e.append(f"{n}: 풀이가 너무 짧음")
        if re.search(r"정답은|정답이|\([A-D]\)", q["strategy"]): e.append(f"{n}: 전략에 정답이 드러남")
        if any(re.search(r"(all|none) of the above", s, re.I) for s in ch): e.append(f"{n}: 쓰지 않는 보기")
        if not 1 <= len(q["vocab"]) <= 4 or any(len(v) != 2 for v in q["vocab"]): e.append(f"{n}: 낱말 1~4개, [영어, 뜻]")
        text = " ".join([q.get("body") or "", q["prompt"], *ch]).lower()
        for v in q["vocab"]:
            # 수식 낱말은 긴 수식의 한 부분이어도 된다
            if v[0].lower() not in text and re.sub(r"^\\\(|\\\)$", "", v[0]).lower() not in text: e.append(f"{n}: 문항에 없는 낱말 {v[0]}")
        for k in ("body", "prompt", "evidence", "solution", "translation", "strategy"): formula(q.get(k) or "", f"{n} {k}", e)
        for i, s in enumerate(ch): formula(s, f"{n} 보기 {LETTERS[i]}", e)
        for k, s in w.items(): formula(s, f"{n} 오답 {k}", e)
        if q.get("figure"): drawn(q["figure"], n, e)
    between(Counter(q["unit"] for q in qs), UNITS[d["course"]], "단원", e)
    between(Counter(q["skill"] for q in qs), SKILLS, "능력", e)
    between({"그래프": sum(bool(q.get("figure")) for q in qs), "표": sum("\n|" in "\n" + (q.get("body") or "") for q in qs), "상황": sum(bool(q.get("context")) for q in qs)},
            {"그래프": (6, 12), "표": (3, 6), "상황": (5, 8)}, "문항", e)
    between(Counter(q["answer"] for q in qs), {L: (8, 13) for L in LETTERS}, "정답 글자", e)
    if re.search(r"(.)\1{3}", "".join(q["answer"] for q in qs)): e.append("같은 정답 글자가 4번 이어짐")
    k = sum(len(q["choices"][LETTERS.index(q["answer"])]) > max(len(c) for i, c in enumerate(q["choices"]) if LETTERS[i] != q["answer"]) for q in qs if len(q["choices"]) == 4)
    if k > 12: e.append(f"{k}문항에서 정답만 가장 김(12 이하)")
    return e

def check_frq(d):
    e, qs, share = [], d["questions"], Counter()
    if [q["no"] for q in qs] != list(range(1, 7)): return ["서술형은 1~6번"]
    for q in qs:
        n = q["no"]
        for k in ("prompt", "translation", "guide", "sample", "sample_notes"):
            if not q.get(k): e.append(f"{n}: {k} 비어 있음")
            formula(q.get(k) or "", f"{n} {k}", e)
        if bool(q.get("calculator")) != (n < 3): e.append(f"{n}: 계산기는 1·2번만")
        if q.get("figure"): drawn(q["figure"], n, e)
        if q["prompt"].count("\n(a)") != 1: e.append(f"{n}: 상황 설명 다음 줄을 (a)로 시작")
        elif "\n|" in q["prompt"].split("\n(a)")[1]: e.append(f"{n}: 표는 (a) 앞에 둔다")
        if len(q["rubric"]) != 9: e.append(f"{n}: 채점 항목 {len(q['rubric'])}개(9개, 하나에 1점)")
        for x in q["rubric"]:
            part = re.fullmatch(r"\((\w)\)(?:\(\w+\))?", x.get("part", ""))
            if x.get("task") not in TASKS or not part or len(x.get("point", "")) < 20 or not x.get("ko"): e.append(f"{n}: 채점 항목 {x.get('part')}")
            elif f"({part[1]})" not in q["prompt"]: e.append(f"{n}: 문제에 ({part[1]})가 없음")
            for k in ("point", "ko"): formula(x.get(k) or "", f"{n} 채점 {x.get('part')}", e)
            share[x.get("task")] += 1
        if len(q["guide"]) < 300: e.append(f"{n}: guide {len(q['guide'])}자(300 이상)")
    if sum(bool(q.get("context")) for q in qs) < 2: e.append("실제 상황 서술형 2개 이상")
    between(share, SHARE, "서술형 점수", e)
    return e

def check(d):
    return {"AP_CALC_MC": check_mc, "AP_CALC_FRQ": check_frq}[d["kind"]](d)

if __name__ == "__main__":
    bad = 0
    for f in sys.argv[1:]:
        errs = check(json.load(open(f, encoding="utf-8")))
        bad += bool(errs)
        print(f, "통과" if not errs else "\n  " + "\n  ".join(errs))
    sys.exit(bad)
