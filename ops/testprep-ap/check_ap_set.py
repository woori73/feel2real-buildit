#!/usr/bin/env python3
"""AP 통계·심리학·화학·물리 1 묶음(JSON) 확인. 사용: python3 check_ap_set.py 파일.json [...]  문제가 없으면 「통과」만 나온다."""
import json, re, sys
from collections import Counter
from check_ap_calc import FRAME, LETTERS, between, drawn, formula

# 과목마다 공식 과정 설명서의 문항 수와 비율. units·skills·make는 (최소, 최대) 문항 수, frq는 서술형마다의 점수, gone은 시험 범위가 아닌 말
SPECS = {
    "STAT": {"mc": 42, "frq": [10, 10, 10, 10], "units": {1: (9, 12), 2: (7, 10), 3: (7, 10), 4: (5, 8), 5: (5, 8)},
             "skills": {"1": (2, 4), "2": (9, 12), "3": (11, 14), "4": (11, 14)}, "skill": r"1\.A|2\.[A-E]|3\.[A-E]|4\.[A-G]",
             "make": {"그림": (7, 12), "표": (5, 10), "묶음": (3, 4)}, "tasks": {"identify", "method", "compute", "interpret", "justify"},
             "gone": r"geometric distribution|goodness[- ]of[- ]fit|interval for (?:the|a) slope|test for (?:the|a) slope|influential point|high[- ]leverage|cumulative relative frequency|logarithm"},
    "PSYCH": {"mc": 75, "frq": [7, 7], "units": {u: (11, 19) for u in range(1, 6)},
              "skills": {"1": (45, 53), "2": (16, 21), "3": (6, 10)}, "skill": r"1\.[AB]|2\.[A-D]|3\.[A-C]",
              "make": {"그림": (4, 8), "표": (3, 8), "묶음": (5, 9)}, "tasks": {"identify", "define", "interpret", "ethics", "generalize", "claim", "evidence", "argue"},
              "gone": r"Maslow|hierarchy of needs|psychosexual|expectancy theory|James[-–]Lange|Cannon[-–]Bard|Schachter|genotype|phenotype|chromosome|dominant gene|recessive gene|zygote|embryo|fetus|sodium.potassium|pragmatics|(?:delayed|trace|simultaneous|backward) conditioning"},
    "CHEM": {"mc": 60, "frq": [10, 10, 10, 4, 4, 4, 4], "units": {1: (4, 6), 2: (4, 6), 3: (11, 14), 4: (4, 6), 5: (4, 6), 6: (4, 6), 7: (4, 6), 8: (7, 9), 9: (4, 6)},
             "skills": {"1": (5, 8), "2": (5, 8), "4": (14, 18), "5": (21, 26), "6": (5, 8)}, "skill": r"1\.[AB]|2\.[A-F]|4\.[A-D]|5\.[A-F]|6\.[A-G]",
             "make": {"그림": (10, 18), "표": (6, 12), "묶음": (4, 7)}, "tasks": {"identify", "represent", "method", "compute", "explain", "justify"},
             "gone": r"Arrhenius equation|colligative|molality|quantum number|molecular orbital|phase diagram|Lewis (?:acid|base)|state function|reducing agent|oxidizing agent|sp3d|crystal structure"},
    "PHYS1": {"mc": 42, "frq": [10, 12, 10, 8], "units": {1: (4, 6), 2: (8, 10), 3: (8, 10), 4: (4, 6), 5: (4, 6), 6: (2, 3), 7: (2, 3), 8: (4, 6)},
              "skills": {"2.A": (6, 8), "2.B": (8, 11), "2.C": (4, 6), "2.D": (4, 6), "3.B": (8, 11), "3.C": (2, 4)}, "skill": r"2\.[A-D]|3\.[BC]",
              "make": {"그림": (14, 24), "표": (2, 6), "묶음": (0, 3)}, "tasks": {"draw", "derive", "compute", "method", "plot", "claim", "justify"},
              "gone": r"Kepler.s (?:first|second)|rolling friction|right-hand rule|electric (?:charge|field|force)|resistor|circuit|sound wave|standing wave|Doppler"},
}

def check_mc(d, spec):
    e, qs, total, gone = [], d["questions"], spec["mc"], re.compile(spec["gone"], re.I)
    if [q["no"] for q in qs] != list(range(1, total + 1)): return [f"문항이 1~{total}이 아님"]
    for q in qs:
        n, a, ch, w = q["no"], q["answer"], q["choices"], q.get("wrong", {})
        for k in ("prompt", "evidence", "solution", "translation", "vocab", "strategy", "topic"):
            if not q.get(k): e.append(f"{n}: {k} 비어 있음")
        if q.get("difficulty") not in ("easy", "medium", "hard"): e.append(f"{n}: difficulty")
        if not str(q["topic"]).startswith(f"{q['unit']}."): e.append(f"{n}: topic은 「{q['unit']}.번호 이름」")
        if not re.fullmatch(spec["skill"], str(q.get("skill"))): e.append(f"{n}: 없는 skill {q.get('skill')}")
        if len(ch) != 4 or len(set(ch)) != 4 or a not in LETTERS: e.append(f"{n}: 보기 4개·정답"); continue
        if sorted(w) != sorted(set(LETTERS) - {a}): e.append(f"{n}: 오답 해설 글자")
        if len(set(w.values())) != len(w): e.append(f"{n}: 같은 오답 해설")
        for k, v in w.items():
            if len(v) < 25 or "\n" in v or FRAME.search(v): e.append(f"{n}: ({k}) 오답 해설은 25자 이상 한 줄, 되풀이되는 틀 금지")
        if len(q["solution"]) < 80: e.append(f"{n}: 풀이가 너무 짧음")
        if re.search(r"정답은|정답이|\([A-D]\)", q["strategy"]): e.append(f"{n}: 전략에 정답이 드러남")
        if any(re.search(r"(all|none) of the above", s, re.I) for s in ch): e.append(f"{n}: 쓰지 않는 보기")
        if not 1 <= len(q["vocab"]) <= 4 or any(len(v) != 2 for v in q["vocab"]): e.append(f"{n}: 낱말 1~4개, [영어, 뜻]")
        text = " ".join([q.get("body") or "", q["prompt"], *ch])
        if gone.search(text): e.append(f"{n}: 시험 범위가 아닌 내용 「{gone.search(text)[0]}」")
        for v in q["vocab"]:
            if v[0].lower() not in text.lower(): e.append(f"{n}: 문항에 없는 낱말 {v[0]}")
        for k in ("body", "prompt", "evidence", "solution", "translation", "strategy"): formula(q.get(k) or "", f"{n} {k}", e)
        for i, s in enumerate(ch): formula(s, f"{n} 보기 {LETTERS[i]}", e)
        for k, s in w.items(): formula(s, f"{n} 오답 {k}", e)
        if q.get("figure"): drawn(q["figure"], n, e)
    between(Counter(q["unit"] for q in qs), spec["units"], "단원", e)
    between({k: sum(str(q["skill"]).startswith(k) for q in qs) for k in spec["skills"]}, spec["skills"], "능력", e)
    # 묶음: 같은 set 글자를 쓰는 이어진 문항, 자료(body·figure)는 모두 같다
    sets = {}
    for q in qs:
        if q.get("set"): sets.setdefault(q["set"], []).append(q)
    between({"그림": sum(bool(q.get("figure")) for q in qs), "표": sum("\n|" in "\n" + (q.get("body") or "") for q in qs), "묶음": len(sets)}, spec["make"], "문항", e)
    for s, xs in sets.items():
        ns = [x["no"] for x in xs]
        if ns != list(range(ns[0], ns[0] + len(ns))) or not 2 <= len(ns) <= 3: e.append(f"묶음 {s}: 이어진 2~3문항")
        if len({json.dumps([x.get("body"), x.get("figure")]) for x in xs}) != 1 or not xs[0].get("body"): e.append(f"묶음 {s}: 자료가 서로 다르거나 없음")
    between(Counter(q["answer"] for q in qs), {L: (round(total * .19), round(total * .31)) for L in LETTERS}, "정답 글자", e)
    if re.search(r"(.)\1{3}", "".join(q["answer"] for q in qs)): e.append("같은 정답 글자가 4번 이어짐")
    k = sum(len(q["choices"][LETTERS.index(q["answer"])]) > max(len(c) for i, c in enumerate(q["choices"]) if LETTERS[i] != q["answer"]) for q in qs if len(q["choices"]) == 4)
    if k > total * .3: e.append(f"{k}문항에서 정답만 가장 김({int(total * .3)} 이하)")
    return e

def check_frq(d, spec):
    e, qs, gone = [], d["questions"], re.compile(spec["gone"], re.I)
    if [q["no"] for q in qs] != list(range(1, len(spec["frq"]) + 1)): return [f"서술형은 1~{len(spec['frq'])}번"]
    for q in qs:
        n = q["no"]
        for k in ("prompt", "translation", "guide", "sample", "sample_notes"):
            if not q.get(k): e.append(f"{n}: {k} 비어 있음")
            formula(q.get(k) or "", f"{n} {k}", e)
        if gone.search(q["prompt"]): e.append(f"{n}: 시험 범위가 아닌 내용 「{gone.search(q['prompt'])[0]}」")
        if q.get("figure"): drawn(q["figure"], n, e)
        for i, f in enumerate(q.get("sample_figures") or []): drawn(f, f"{n} 모범 그림 {i + 1}", e)
        if {"draw", "plot"} & {x.get("task") for x in q["rubric"]} and not q.get("sample_figures"): e.append(f"{n}: 그리는 문제인데 모범 그림(sample_figures)이 없음")
        if q["prompt"].count("\n(a)") != 1: e.append(f"{n}: 상황 설명 다음 줄을 (a)로 시작")
        elif "\n|" in q["prompt"].split("\n(a)")[1]: e.append(f"{n}: 표는 (a) 앞에 둔다")
        if len(q["rubric"]) != spec["frq"][n - 1]: e.append(f"{n}: 채점 항목 {len(q['rubric'])}개({spec['frq'][n - 1]}개, 하나에 1점)")
        for x in q["rubric"]:
            part = re.fullmatch(r"\((\w)\)(?:\((\w+)\))?", x.get("part", ""))
            if x.get("task") not in spec["tasks"] or not part or len(x.get("point", "")) < 20 or not x.get("ko"): e.append(f"{n}: 채점 항목 {x.get('part')}")
            elif f"({part[1]})" not in q["prompt"] or (part[2] and f"({part[2]})" not in q["prompt"]): e.append(f"{n}: 문제에 {x['part']}가 없음")
            for k in ("point", "ko"): formula(x.get(k) or "", f"{n} 채점 {x.get('part')}", e)
        if len(q["guide"]) < 300: e.append(f"{n}: guide {len(q['guide'])}자(300 이상)")
    return e

def check(d):
    course, part = re.fullmatch(r"AP_(\w+)_(MC|FRQ)", d["kind"]).groups()
    return (check_mc if part == "MC" else check_frq)(d, SPECS[course])

if __name__ == "__main__":
    bad = 0
    for f in sys.argv[1:]:
        errs = check(json.load(open(f, encoding="utf-8")))
        bad += bool(errs)
        print(f, "통과" if not errs else "\n  " + "\n  ".join(errs))
    sys.exit(bad)
