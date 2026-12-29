#!/usr/bin/env python3
"""확인을 마친 SAT 모듈 4개(JSON)를 시험 한 세트의 마이그레이션 SQL로 바꾼다.
사용: python3 build_sql.py 회차 RW1.json RW2.json MATH1.json MATH2.json > V번호__testprep_sat_full_NN.sql"""
import json, os, sys
from check_set import check
from figure import svg

IMG = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../src/main/resources/static/testprep/img")

def q(s):
    return "NULL" if s is None else "'" + s.replace("\\", "\\\\").replace("'", "''") + "'"

def explanation(x):
    a = x["answer"]
    head = f"정답 ({a}) {x['choices']['ABCD'.index(a)]}" if x["choices"] else "정답 " + " 또는 ".join(a.split("|"))
    out = [head, "근거: " + x["evidence"].replace("\n", " "), "풀이: " + x["solution"].replace("\n", " ")]
    if x["choices"]:
        out += ["오답 풀이"] + [f"({k}) {x['wrong'][k]}" for k in sorted(x["wrong"])]
    out.append("[어휘] " + ", ".join(f"{e} {k}" for e, k in x["vocab"]))
    return "\n".join(out)

def task(kind, x):
    return "SAT_RW_MC" if kind == "RW" else "SAT_MATH_MC" if x["choices"] else "SAT_MATH_SPR"

def body(x, name):
    """그림이 있으면 SVG 파일로 저장하고 지문 맨 앞에 그림 줄을 넣는다."""
    if not x.get("figure"): return x.get("passage") or None
    with open(os.path.join(IMG, name), "w", encoding="utf-8") as f: f.write(svg(x["figure"]))
    return f"[[img:/testprep/img/{name}]]" + ("\n\n" + x["passage"] if x.get("passage") else "")

def build(no, mods):
    code = f"TP-SAT-FULL-{no:02d}"
    kinds = [(m["kind"], m["module"]) for m in mods]
    if kinds != [("RW", 1), ("RW", 2), ("MATH", 1), ("MATH", 2)]: raise SystemExit(f"모듈 차례가 다릅니다: {kinds}")
    for m in mods:
        if check(m): raise SystemExit(f"{m['kind']} 모듈 {m['module']}: " + " / ".join(check(m)))
    out = [f"-- SAT 실전 {no}회(98문항, 모듈 4개). 문항은 모두 새로 썼다. 만든 곳: ops/testprep-sat",
        "INSERT INTO tp_exams (exam_code, kind, title, subtitle, description, difficulty, time_limit_sec, status, created_by)",
        f"VALUES ({q(code)}, 'SAT', {q(f'Digital SAT Full Practice {no}')}, {q('98 questions · 4 modules · 2 h 14 min')}, "
        + q("실제 디지털 SAT처럼 읽기·쓰기 두 모듈(27문항씩)과 수학 두 모듈(22문항씩)을 이어서 봅니다. 문항마다 근거·풀이와 보기별 오답 이유가 있습니다.") + ", NULL, 12600, 'PUBLISHED', 'system');",
        f"SET @sat = (SELECT exam_id FROM tp_exams WHERE exam_code = {q(code)});", ""]
    rows, n = [], 0
    for m in mods:
        for x in m["questions"]:
            n += 1
            help_json = {"translation": x["translation"], "vocab": x["vocab"], "solution": x["solution"], "strategy": x["strategy"]}
            rows.append("(@sat, " + ", ".join([q(m["kind"]), q(task(m["kind"], x)), q(x["prompt"]), q(body(x, f"sat_full{no:02d}_q{n:02d}.svg")), "'NONE'",
                q(json.dumps(x["choices"], ensure_ascii=False)) if x["choices"] else "NULL", q(x["answer"]), "1", q(explanation(x)), str(n),
                q(json.dumps(help_json, ensure_ascii=False))]) + ")")
    out.append("INSERT INTO tp_questions (exam_id, section, task_type, prompt, body_text, audio_mode, choices_json, answer_key, auto_score, explanation, order_no, ko_help_json) VALUES")
    return "\n".join(out) + "\n" + ",\n".join(rows) + ";\n"

if __name__ == "__main__":
    print(build(int(sys.argv[1]), [json.load(open(f, encoding="utf-8")) for f in sys.argv[2:]]), end="")
