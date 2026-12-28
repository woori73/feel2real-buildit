#!/usr/bin/env python3
"""AP 영어 묶음(JSON) 확인. 사용: python3 check_ap.py 파일.json [...]  문제가 없으면 「통과」만 나온다."""
import json, re, sys
from collections import Counter

SKILLS = ["Rhetorical Situation", "Claims and Evidence", "Reasoning and Organization", "Style"]
PLAN = [("P1", "Reading", 1, 12, 430, 680), ("P2", "Reading", 13, 24, 430, 680), ("P3", "Writing", 25, 32, 230, 430),
        ("P4", "Writing", 33, 40, 230, 430), ("P5", "Writing", 41, 45, 160, 330)]
norm = lambda s: re.sub(r"\s+", " ", s.translate(str.maketrans("“”‘’", "\"\"''"))).lower()

def check_mc(d):
    e, qs, ps = [], d["questions"], {p["id"]: p for p in d["passages"]}
    if [q["no"] for q in qs] != list(range(1, 46)): e.append("문항이 1~45가 아님")
    if list(ps) != [p[0] for p in PLAN]: return e + ["지문은 P1~P5"]
    for pid, kind, lo, hi, wlo, whi in PLAN:
        p, n = ps[pid], len(ps[pid]["text"].split())
        if p["type"] != kind: e.append(f"{pid}: 종류가 {kind}가 아님")
        if not wlo <= n <= whi: e.append(f"{pid}: {n}단어({wlo}~{whi})")
        for k in ("intro", "source", "translation"):
            if not p.get(k): e.append(f"{pid}: {k} 비어 있음")
        if len(p.get("translation", "")) < n * 1.5: e.append(f"{pid}: 해석이 짧음")
        if kind == "Writing" and "(3)" not in p["text"]: e.append(f"{pid}: 문장 번호 없음")
        for q in qs[lo - 1:hi]:
            if q["passage"] != pid or q["domain"] != kind: e.append(f"{q['no']}: 지문 {pid}·{kind}이어야 함")
    for q in qs:
        n, a, c, w = q["no"], q["answer"], q["choices"], q.get("wrong", {})
        for k in ("prompt", "evidence", "solution", "translation", "vocab", "strategy", "difficulty"):
            if not q.get(k): e.append(f"{n}: {k} 비어 있음")
        if q["skill"] not in SKILLS: e.append(f"{n}: skill")
        if len(c) != 4 or len(set(c)) != 4 or a not in "ABCD": e.append(f"{n}: 보기·정답"); continue
        if sorted(w) != sorted(set("ABCD") - {a}): e.append(f"{n}: 오답 해설 글자")
        for k, v in w.items():
            if len(v) < 45 or "\n" in v: e.append(f"{n}: ({k}) 오답 해설은 45자 이상 한 줄")
        if len(q["solution"]) < 80: e.append(f"{n}: 풀이가 너무 짧음")
        if re.search(r"(^|\n)오답( 풀이)?\s*[:\n]", q["evidence"] + "\n" + q["solution"]): e.append(f"{n}: 근거·풀이에 「오답」 줄 금지")
        if re.search(r"정답은|정답이|\([A-D]\)", q["strategy"]): e.append(f"{n}: 전략에 정답이 드러남")
        if any(re.search(r"<[a-z/]|\*\*", s) for s in [q["prompt"], *c]): e.append(f"{n}: 허용하지 않는 서식")
        text = norm(ps[q["passage"]]["text"] if q["passage"] in ps else "")
        quoted = re.findall(r"[\"“]([A-Za-z][^\"“”]{14,}?)[\"”]", q["evidence"])
        for s in quoted:
            for part in re.split(r"\s*(?:…|\.\.\.)\s*", s):
                if len(part) > 12 and norm(part).strip(" .,;") not in text: e.append(f"{n}: 근거가 지문에 없음: {part[:40]}")
    short = [q["no"] for q in qs if sum(len(x.split()) for x in q["choices"]) / 4 < 5]
    mean = sum(len(x.split()) for q in qs for x in q["choices"]) / (4 * len(qs))
    if mean < 9 or len(short) > 6: e.append(f"보기가 짧음: 평균 {mean:.1f}단어(9 이상), 5단어 미만 {short}")
    if sum(v.count("고르기 쉽다") for q in qs for v in q.get("wrong", {}).values()) > 30: e.append("오답 해설이 같은 틀을 되풀이함")
    keys = Counter(q["answer"] for q in qs)
    if any(not 8 <= keys[L] <= 15 for L in "ABCD"): e.append(f"정답 글자 치우침 {dict(keys)}")
    run = "".join(q["answer"] for q in qs)
    if re.search(r"(.)\1{3}", run): e.append("같은 정답 글자가 4번 이어짐")
    longest = sum(len(q["choices"]["ABCD".index(q["answer"])]) == max(map(len, q["choices"])) for q in qs)
    if longest > 18: e.append(f"{longest}문항에서 정답이 가장 김(18 이하)")
    for kind in ("Reading", "Writing"):
        s = Counter(q["skill"] for q in qs if q["domain"] == kind)
        if any(not 4 <= s[k] <= 8 for k in SKILLS): e.append(f"{kind} 기술 비율 {dict(s)}")
    return e

def check_frq(d):
    e, qs = [], d["questions"]
    if [q["type"] for q in qs] != ["synthesis", "rhetorical", "argument"]: return ["에세이 차례는 synthesis, rhetorical, argument"]
    for q in qs:
        t = q["type"]
        for k in ("prompt", "source", "translation", "guide", "sample", "sample_notes"):
            if not q.get(k): e.append(f"{t}: {k} 비어 있음")
        n = len(q["sample"].split())
        if not 400 <= n <= 700: e.append(f"{t}: 예시 답안 {n}단어(400~700)")
        if len(q["guide"]) < 600: e.append(f"{t}: guide {len(q['guide'])}자(600 이상)")
        if len(q["sample_notes"]) < 200: e.append(f"{t}: sample_notes가 짧음")
    parts = re.split(r"(?m)^Source ([A-F])\b", qs[0]["body"])[1:]
    if parts[::2] != list("ABCDEF"): e.append("synthesis: Source A~F가 차례로 있어야 함")
    elif sum(len(x.split()) >= 270 for x in parts[1::2]) < 4: e.append("synthesis: 글 자료 4개는 300단어 안팎 이상")
    if "\n|" not in qs[0]["body"]: e.append("synthesis: 표 자료 없음")
    if len(set(re.findall(r"Source ([A-F])\b", qs[0]["sample"]))) < 3: e.append("synthesis: 예시 답안이 자료 3개 이상을 밝혀야 함")
    n = len(qs[1]["body"].split())
    if not 560 <= n <= 850: e.append(f"rhetorical: 지문 {n}단어(600~800)")
    return e

def check(d):
    return {"AP_MC": check_mc, "AP_FRQ": check_frq}[d["kind"]](d)

if __name__ == "__main__":
    bad = 0
    for f in sys.argv[1:]:
        errs = check(json.load(open(f, encoding="utf-8")))
        bad += bool(errs)
        print(f, "통과" if not errs else "\n  " + "\n  ".join(errs))
    sys.exit(bad)
