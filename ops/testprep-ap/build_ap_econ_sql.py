#!/usr/bin/env python3
"""확인을 마친 AP 미시·거시경제 객관식·서술형 묶음(JSON)을 시험 한 세트의 마이그레이션 SQL로 바꾼다.
사용: python3 build_ap_econ_sql.py 회차 MC.json FRQ.json > V번호__testprep_ap_micro_NN.sql"""
import json, os, re, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "../testprep-sat"))
from build_sql import IMG, q
from check_ap_econ import LETTERS, check
from figure import svg

NAME = {"MICRO": ("Microeconomics", "미시경제"), "MACRO": ("Macroeconomics", "거시경제")}

def image(figure, name):
    with open(os.path.join(IMG, name), "w", encoding="utf-8") as f: f.write(svg(figure))
    return f"[[img:/testprep/img/{name}]]"

def explain(x):
    """build_sql의 explanation은 보기 4개용이라 다섯째 보기까지 쓴다."""
    head = f"정답 ({x['answer']}) {x['choices'][LETTERS.index(x['answer'])]}"
    one = lambda s: s.replace("\n", " ")
    return "\n".join([head, "근거: " + one(x["evidence"]), "풀이: " + one(x["solution"]), "오답 풀이",
        *[f"({k}) {x['wrong'][k]}" for k in sorted(x["wrong"])], "[어휘] " + ", ".join(f"{e} {k}" for e, k in x["vocab"])])

def build(no, mc, frq):
    if mc["course"] != frq["course"]: raise SystemExit("과목이 다릅니다")
    for name, d in (("객관식", mc), ("서술형", frq)):
        if check(d): raise SystemExit(f"{name}: " + " / ".join(check(d)))
    c = mc["course"]; en, ko = NAME[c]; code, pre = f"TP-AP-{c}-{no:02d}", f"ap_{c.lower()}{no:02d}"
    out = [f"-- AP {ko} 실전 {no}회(객관식 60 + 서술형 3). 문항은 모두 새로 썼다. 만든 곳: ops/testprep-ap",
        "INSERT INTO tp_exams (exam_code, kind, title, subtitle, description, difficulty, time_limit_sec, status, created_by)",
        f"VALUES ({q(code)}, 'AP', {q(f'AP {en} Practice {no}')}, {q('60 multiple choice · 3 free response · 2 h 10 min')}, "
        + q(f"실제 AP {ko}처럼 객관식 60문항(70분)과 서술형 3문항(60분)을 봅니다. 그래프는 화면에 그리거나 종이에 써서 사진으로 냅니다. 제출하면 서술형을 항목별로 채점합니다.") + ", NULL, 7800, 'PUBLISHED', NULL);",
        f"SET @ap = (SELECT exam_id FROM tp_exams WHERE exam_code = {q(code)});", "",
        "INSERT INTO tp_questions (exam_id, section, task_type, prompt, body_text, audio_mode, choices_json, answer_key, auto_score, explanation, order_no, ko_help_json) VALUES"]
    st, rows, seen = {}, [], set()
    for s in mc.get("stimuli", []):
        parts = [s.get("text"), image(s["figure"], f"{pre}_{s['id'].lower()}.svg") if s.get("figure") else None]
        st[s["id"]] = ("\n\n".join(p for p in parts if p), s.get("translation", ""))
    for x in mc["questions"]:
        body, ko_body = st.get(x.get("stimulus"), (None, ""))
        first = "자료 해석\n" + ko_body + "\n\n" if ko_body and x["stimulus"] not in seen else ""
        seen.add(x.get("stimulus"))
        help_json = {"translation": first + x["translation"], "vocab": x["vocab"], "solution": x["solution"], "strategy": x["strategy"]}
        rows.append("(@ap, 'MC', " + ", ".join([q(f"AP_{c}_MC"), q(x["prompt"]), q(body), "'NONE'", q(json.dumps(x["choices"], ensure_ascii=False)), q(x["answer"]), "1",
            q(explain(x)), str(x["no"]), q(json.dumps(help_json, ensure_ascii=False))]) + ")")
    for x in frq["questions"]:
        # 표는 자료 칸에서만 표로 그려지므로, (a) 앞의 상황 설명을 자료 칸으로 옮긴다
        lead, asks = x["prompt"].split("\n(a)", 1)
        body = "\n\n".join([lead, *([image(x["figure"], f"{pre}_frq{x['no']}.svg")] if x.get("figure") else [])])
        graphs = [image(f, f"{pre}_frq{x['no']}_key{i + 1}.svg") for i, f in enumerate(x.get("sample_figures") or [])]
        rubric = [f"{r['part']} [1점] {r['point']} — {r['ko']}".replace("\n", " ") for r in x["rubric"]]
        text = "\n\n".join([x["guide"], "채점 기준\n" + "\n".join(rubric), "만점 답안\n" + x["sample"], *graphs, "답안 해설\n" + x["sample_notes"], "해석\n" + x["translation"]])
        rows.append("(@ap, 'ESSAY', " + ", ".join([q(f"AP_{c}_FRQ"), q(re.sub(r"\n(?=\([b-h]\) )", "\n\n", "(a)" + asks)), q(body), "'NONE'", "NULL", "NULL", "0", q(text), str(60 + x["no"]), "NULL"]) + ")")
    return "\n".join(out) + "\n" + ",\n".join(rows) + ";\n"

if __name__ == "__main__":
    print(build(int(sys.argv[1]), *[json.load(open(f, encoding="utf-8")) for f in sys.argv[2:4]]), end="")
