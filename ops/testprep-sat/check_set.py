#!/usr/bin/env python3
"""SAT·AP 묶음(JSON) 확인. 사용: python3 check_set.py 파일.json [...]  문제가 없으면 「통과」만 나온다."""
import json, re, sys
from collections import Counter
from fractions import Fraction
try: from figure import svg
except ImportError: svg = None

LENGTH = {"Words in Context": (40, 95), "Text Structure and Purpose": (65, 140), "Cross-Text Connections": (120, 190),
          "Central Ideas and Details": (65, 150), "Command of Evidence (Textual)": (50, 140), "Command of Evidence (Quantitative)": (60, 160),
          "Inferences": (65, 140), "Boundaries": (28, 75), "Form, Structure, and Sense": (28, 75), "Transitions": (40, 95), "Rhetorical Synthesis": (45, 110)}
RW = ["Craft and Structure", "Information and Ideas", "Standard English Conventions", "Expression of Ideas"]
MATH = {"Algebra": (6, 9), "Advanced Math": (6, 9), "Problem-Solving and Data Analysis": (2, 4), "Geometry and Trigonometry": (2, 4)}
HYPE = ["최정예", "총력전", "융합", "함정 그대로"]

STEM = {"Rhetorical Synthesis": "most effectively uses relevant information from the notes to accomplish this goal", "Command of Evidence (Quantitative)": "most effectively uses data from the",
        "Words in Context": "most logical and precise word or phrase", "Transitions": "most logical transition", "Inferences": "most logically completes the text",
        "Boundaries": "conforms to the conventions of Standard English", "Form, Structure, and Sense": "conforms to the conventions of Standard English"}
STATS = r"mean|median|range|standard deviation|dot plot|histogram|frequency"

def value(s):
    """보기 하나가 수이면 그 값(순서 확인용), 아니면 None."""
    s = s.replace("−", "-").replace(",", "").strip().lstrip("$").rstrip("%°")
    m = re.fullmatch(r"(-?)\\frac\{(-?\d+)\}\{(\d+)\}", s)
    if m: return Fraction(int(m[2]), int(m[3])) * (-1 if m[1] else 1)
    return num(s)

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
            if isinstance(v, str) and re.search(r"(^|\n)\{", v): e.append(f"{n}: 위·아래첨자 표시(^ 또는 _)가 빠지고 줄이 바뀜")
            if isinstance(v, str) and any(l.startswith("|") and not l.endswith("|") for l in v.split("\n")): e.append(f"{n}: 표의 줄 끝에 | 없음")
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
        if q.get("figure") and svg:
            try: svg(q["figure"])
            except Exception as x: e.append(f"{n}: figure를 그릴 수 없음({x})")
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
        for q in qs:
            if q["skill"] in STEM and STEM[q["skill"]] not in re.sub(r"\s+", " ", q["prompt"]) and not (q["skill"] == "Words in Context" and "As used in the text" in q["prompt"]): e.append(f"{q['no']}: 질문 문구가 실제 시험과 다름(있어야 할 말: {STEM[q['skill']]})")
            if q["skill"] == "Rhetorical Synthesis" and "The student wants to" not in q["prompt"]: e.append(f"{q['no']}: The student wants to … 목적이 없음")
        e += check_invented(qs) + check_official_form(qs)
        named = [q["no"] for q in qs if q.get("source")]
        if len(named) < 17: e.append(f"실제 인물·작품·장소가 나오고 source를 적은 문항 {len(named)}개(17 이상)")
        if not any(q.get("figure") or (q["skill"].endswith("(Quantitative)") and "|" in q["passage"]) for q in qs): e.append("표나 그래프(figure) 문항이 없음(1 이상)")
        order = [RW.index(q["domain"]) if q["domain"] in RW else -1 for q in qs]
        if -1 in order or order != sorted(order): e.append("영역 차례가 실제 시험과 다름")
        e += check_order(qs)
        for k, (lo, hi) in zip(RW, [(6, 8), (6, 8), (5, 8), (4, 7)]):
            if not lo <= dom[k] <= hi: e.append(f"{k} {dom[k]}문항({lo}~{hi})")
    if kind == "MATH":
        for k, (lo, hi) in MATH.items():
            if not lo <= dom[k] <= hi: e.append(f"{k} {dom[k]}문항({lo}~{hi})")
        mcq = [q for q in qs if q.get("choices")]
        for q in mcq:
            v = [value(c) for c in q["choices"]]
            if None not in v and v != sorted(v) and v != sorted(v, reverse=True): e.append(f"{q['no']}: 수 보기는 크기순으로")
        words = [q["no"] for q in mcq if any(value(c) is None for c in q["choices"])]
        if len(words) < 7: e.append(f"보기가 식·방정식·문장·점인 문항 {len(words)}개(7 이상)")
        figs = [q["no"] for q in qs if q.get("figure")]
        if not 4 <= len(figs) <= 7: e.append(f"그림(figure) 문항 {len(figs)}개(4~7)")
        if not any(re.search(STATS, q["prompt"] + q.get("passage", "")) for q in qs): e.append("자료 하나의 대푯값·퍼짐을 묻는 문항이 없음")
        for q in qs:
            if re.search(r"[a-z]\*? · \*?[a-z]", q["prompt"] + q.get("passage", "")): e.append(f"{q['no']}: 곱은 ax처럼 붙여 씀")
        spr = sum(not q.get("choices") for q in qs)
        if not 5 <= spr <= 6: e.append(f"직접 입력 {spr}문항(5~6)")
    keys = Counter(q["answer"] for q in qs if q.get("choices"))
    mc = sum(keys.values())
    for L in "ABCD":
        if not mc * .15 <= keys[L] <= mc * .36: e.append(f"정답 {L}가 {keys[L]}개로 치우침")
    run = [q["answer"] for q in qs if q.get("choices")]
    if any(run[i] == run[i+1] == run[i+2] == run[i+3] for i in range(len(run) - 3)): e.append("같은 정답 글자가 4번 이어짐")
    longest = sum(len(q["choices"]["ABCD".index(q["answer"])]) == max(map(len, q["choices"])) for q in qs if q.get("choices") and max(map(len, q["choices"])) > 40)
    big = [(len(q["choices"]["ABCD".index(q["answer"])]), sorted(map(len, q["choices"]))) for q in qs if q.get("choices") and max(map(len, q["choices"])) > 40]
    if len(big) >= 8:
        short = sum(a == s[0] < s[1] for a, s in big)
        if short > len(big) * .3: e.append(f"긴 보기 {len(big)}문항 중 {short}문항에서 정답이 가장 짧음(30% 이하)")
        if not any(a == s[3] for a, s in big): e.append("긴 보기에서 정답이 가장 긴 문항이 하나도 없음")
    longs = sum(1 for q in qs if q.get("choices") and max(map(len, q["choices"])) > 40)
    if longs >= 8 and longest > longs * .45: e.append(f"긴 보기 {longs}문항 중 {longest}문항에서 정답이 가장 김")
    return e

LEVEL = ["easy", "medium", "hard"]

def check_order(qs):
    """공식 설명서: 문법은 유형과 관계없이, 나머지는 같은 유형 안에서 쉬운 것부터 놓는다."""
    key = lambda q: "문법" if q["domain"] == RW[2] else q["skill"].split(" (")[0]
    return [f"{y['no']}: 같은 묶음({key(y)}) 안에서는 쉬운 문항이 먼저" for x, y in zip(qs, qs[1:])
            if key(x) == key(y) and LEVEL.index(x["difficulty"]) > LEVEL.index(y["difficulty"])]

INVENTED = r"\b(Suppose|Imagine|Consider a|hypothetical)\b"

def check_invented(qs):
    """실제 자료(source) 뒤에 가상 상황을 붙인 지문을 찾는다. 실제 시험에는 없는 방식이다."""
    return [f"{q['no']}: 실제 자료에 가상 상황을 붙임(Suppose·Imagine·hypothetical)" for q in qs
            if q.get("source") and re.search(INVENTED, q.get("passage", ""))]

def check_official_form(qs):
    """공개 시험에 없는 꼴(긴 연결어, 지어낸 메모, 표와 그래프를 함께 싣기, 굵은 문장)을 찾는다."""
    e = []
    for q in qs:
        n = q["no"]
        if q["skill"] == "Transitions" and max(len(c.split()) for c in q["choices"]) > 4: e.append(f"{n}: 연결어 보기는 네 낱말 이하")
        if q["skill"] == "Rhetorical Synthesis" and not q.get("source"): e.append(f"{n}: 메모 문항은 실제 소재와 source가 있어야 함")
        if q.get("figure") and re.search(r"(^|\n)\|", q.get("passage", "")): e.append(f"{n}: 표와 그래프를 함께 싣지 않음")
        if "bolded" in q["prompt"]: e.append(f"{n}: 문장 표시는 밑줄(underlined)")
    return e

def check_math_pair(sets):
    """두 수학 모듈을 함께 볼 때만 아는 것: 삼각비 문항이 하나는 있어야 한다."""
    qs = [q for d in sets if d["kind"] == "MATH" for q in d["questions"]]
    if len(qs) < 44 or any(re.search(r"\b(sin|cos|tan)\b", q["prompt"]) for q in qs): return []
    return ["수학 두 모듈에 삼각비(sin·cos·tan) 문항이 없음(1 이상)"]

if __name__ == "__main__":
    bad, sets = 0, []
    for f in sys.argv[1:]:
        sets.append(json.load(open(f, encoding="utf-8")))
        errs = check(sets[-1])
        bad += bool(errs)
        print(f, "통과" if not errs else "\n  " + "\n  ".join(errs))
    for x in check_math_pair(sets): print(x); bad += 1
    sys.exit(bad)
