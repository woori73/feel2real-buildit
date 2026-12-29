#!/usr/bin/env python3
"""AP 미시·거시경제 묶음(JSON) 확인. 사용: python3 check_ap_econ.py 파일.json [...]  문제가 없으면 「통과」만 나온다."""
import json, os, re, sys
from collections import Counter
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "../testprep-sat"))
from figure import svg

LETTERS = "ABCDE"
# 공식 과정 설명서(2026)의 단원 비율을 60문항으로 바꾼 범위
UNITS = {"MICRO": {1: (7, 9), 2: (12, 15), 3: (13, 15), 4: (9, 13), 5: (6, 8), 6: (5, 8)},
         "MACRO": {1: (3, 6), 2: (7, 10), 3: (10, 16), 4: (11, 14), 5: (12, 18), 6: (6, 8)}}
SKILLS = {"MICRO": {1: (18, 25), 2: (22, 28), 3: (10, 15)}, "MACRO": {1: (18, 24), 2: (15, 19), 3: (18, 24)}}
NUMERIC = {"MICRO": (12, 18), "MACRO": (10, 12)}
POINTS = [10, 5, 5]
TASKS = {"assert", "explain", "calculate", "graph"}
# 서술형 20점에서 종류마다 차지하는 점수(공식 비율)
SHARE = {"MICRO": {"assert": (2, 4), "explain": (5, 7), "calculate": (3, 6), "graph": (6, 10)},
         "MACRO": {"assert": (2, 4), "explain": (5, 7), "calculate": (2, 5), "graph": (6, 10)}}

# 되풀이되는 틀과 뜻 없는 문장
FRAME = re.compile(r"잘못 읽었다|선택에는 다음 오류|선택 시 |문제의 상황에 맞는 표현|다른 전제에서 내린")

def sentences(s):
    return [x.strip() for x in re.split(r"(?<=다\.)\s", s) if len(x.strip()) > 14]

def check_words(qs, st, e):
    """해설이 틀에 맞춘 글이 아닌지, 낱말이 그 문항에 나온 것인지."""
    used = Counter(x for q in qs for w in q["wrong"].values() for x in sentences(w))
    for q in qs:
        n, seen = q["no"], sentences(q["solution"])
        for k, w in q["wrong"].items():
            if FRAME.search(w): e.append(f"{n}: ({k}) 오답 풀이가 되풀이되는 틀")
            if any(x in seen or used[x] > 1 for x in sentences(w)): e.append(f"{n}: ({k}) 풀이나 다른 오답 풀이의 문장을 그대로 붙임")
        if FRAME.search(q["solution"]): e.append(f"{n}: 풀이에 뜻 없는 문장")
        text = " ".join([st.get(q.get("stimulus"), {}).get("text") or "", json.dumps(st.get(q.get("stimulus"), {}).get("figure") or ""), q["prompt"], *q["choices"]]).lower()
        if not 2 <= len(q["vocab"]) <= 5: e.append(f"{n}: 낱말 2~5개")
        for v in q["vocab"]:
            if len(v) != 2: e.append(f"{n}: 낱말은 [영어, 뜻] 두 칸 {v}")
            elif v[0].lower() not in text: e.append(f"{n}: 문항에 없는 낱말 {v[0]}")
        if len(re.findall(r"[A-Za-z][A-Za-z’'-]*", q["evidence"])) > 12: e.append(f"{n}: evidence는 답을 가르는 구절만(영어 12낱말 이하)")

def drawn(f, name, e):
    try: svg(f)
    except Exception as x: e.append(f"{name}: 그림을 그릴 수 없음({x})")

def between(got, want, name, e):
    for k, (lo, hi) in want.items():
        if not lo <= got[k] <= hi: e.append(f"{name} {k}: {got[k]}개({lo}~{hi})")

def check_mc(d):
    e, qs, c, st = [], d["questions"], d["course"], {s["id"]: s for s in d.get("stimuli", [])}
    if [q["no"] for q in qs] != list(range(1, 61)): return ["문항이 1~60이 아님"]
    for s in st.values():
        if not (s.get("text") or s.get("figure")): e.append(f"{s['id']}: 자료가 비어 있음")
        if s.get("figure"): drawn(s["figure"], s["id"], e)
        nos = [q["no"] for q in qs if q.get("stimulus") == s["id"]]
        if not nos or nos != list(range(nos[0], nos[0] + len(nos))): e.append(f"{s['id']}: 쓰는 문항이 없거나 이어지지 않음 {nos}")
    for q in qs:
        n, a, ch, w = q["no"], q["answer"], q["choices"], q.get("wrong", {})
        for k in ("prompt", "evidence", "solution", "translation", "vocab", "strategy", "topic"):
            if not q.get(k): e.append(f"{n}: {k} 비어 있음")
        if q.get("difficulty") not in ("easy", "medium", "hard"): e.append(f"{n}: difficulty")
        if q.get("stimulus") and q["stimulus"] not in st: e.append(f"{n}: 없는 자료 {q['stimulus']}")
        if not str(q["topic"]).startswith(f"{q['unit']}."): e.append(f"{n}: topic은 「{q['unit']}.번호 이름」")
        if len(ch) != 5 or len(set(ch)) != 5 or a not in LETTERS: e.append(f"{n}: 보기 5개·정답"); continue
        if sorted(w) != sorted(set(LETTERS) - {a}): e.append(f"{n}: 오답 해설 글자")
        for k, v in w.items():
            if len(v) < 30 or "\n" in v: e.append(f"{n}: ({k}) 오답 해설은 30자 이상 한 줄")
        if len(q["solution"]) < 80: e.append(f"{n}: 풀이가 너무 짧음")
        if re.search(r"정답은|정답이|\([A-E]\)", q["strategy"]): e.append(f"{n}: 전략에 정답이 드러남")
        if any(re.search(r"<[a-z/]|\*\*|all of the above|none of the above", s, re.I) for s in [q["prompt"], *ch]): e.append(f"{n}: 허용하지 않는 서식·보기")
    check_words(qs, st, e)
    between(Counter(q["unit"] for q in qs), UNITS[c], "단원", e)
    between(Counter(q["skill"] for q in qs), SKILLS[c], "능력", e)
    lo, hi = NUMERIC[c]; k = sum(bool(q.get("numeric")) for q in qs)
    if not lo <= k <= hi: e.append(f"숫자 문항 {k}개({lo}~{hi})")
    k = sum(bool(st.get(q.get("stimulus"), {}).get("figure")) for q in qs)
    if not 10 <= k <= 20: e.append(f"그래프를 보고 푸는 문항 {k}개(10~20)")
    keys = Counter(q["answer"] for q in qs); run = "".join(q["answer"] for q in qs)
    if any(not 9 <= keys[L] <= 15 for L in LETTERS): e.append(f"정답 글자 치우침 {dict(keys)}")
    if re.search(r"(.)\1{3}", run): e.append("같은 정답 글자가 4번 이어짐")
    size = [(len(q["choices"][LETTERS.index(q["answer"])]), sorted(map(len, q["choices"]))) for q in qs if len(q["choices"]) == 5]
    k = sum(a == s[4] > s[3] for a, s in size)
    if k > 18: e.append(f"{k}문항에서 정답만 가장 김(18 이하)")
    return e

def check_frq(d):
    e, qs, share = [], d["questions"], Counter()
    if [q["no"] for q in qs] != [1, 2, 3]: return ["서술형은 1~3번"]
    for q, points in zip(qs, POINTS):
        n = q["no"]
        for k in ("prompt", "translation", "guide", "sample", "sample_notes"):
            if not q.get(k): e.append(f"{n}: {k} 비어 있음")
        if q.get("figure"): drawn(q["figure"], f"{n} 자료", e)
        if q["prompt"].count("\n(a)") != 1: e.append(f"{n}: 상황 설명 다음 줄을 (a)로 시작")
        elif "\n|" in q["prompt"].split("\n(a)")[1]: e.append(f"{n}: 표는 (a) 앞에 둔다")
        r = q["rubric"]
        if len(r) != points: e.append(f"{n}: 채점 항목 {len(r)}개({points}개, 하나에 1점)")
        for x in r:
            if x.get("task") not in TASKS or not x.get("part") or len(x.get("point", "")) < 30: e.append(f"{n}: 채점 항목 {x.get('part')}")
            share[x.get("task")] += 1
            if not x.get("ko"): e.append(f"{n}: {x.get('part')} 한국어 설명 없음")
        for part in {re.match(r"\((\w)\)", x["part"])[1] for x in r if re.match(r"\((\w)\)", x["part"])}:
            if f"({part})" not in q["prompt"]: e.append(f"{n}: 문제에 ({part})가 없음")
        graph = any(x.get("task") == "graph" for x in r)
        if graph and not q.get("sample_figures"): e.append(f"{n}: 그래프 문제인데 모범 그래프(sample_figures)가 없음")
        for i, f in enumerate(q.get("sample_figures") or []): drawn(f, f"{n} 모범 그래프 {i + 1}", e)
        if len(q["guide"]) < 400: e.append(f"{n}: guide {len(q['guide'])}자(400 이상)")
    between(share, SHARE[d["course"]], "서술형 점수", e)
    return e

def check(d):
    return {"AP_ECON_MC": check_mc, "AP_ECON_FRQ": check_frq}[d["kind"]](d)

if __name__ == "__main__":
    bad = 0
    for f in sys.argv[1:]:
        errs = check(json.load(open(f, encoding="utf-8")))
        bad += bool(errs)
        print(f, "통과" if not errs else "\n  " + "\n  ".join(errs))
    sys.exit(bad)
