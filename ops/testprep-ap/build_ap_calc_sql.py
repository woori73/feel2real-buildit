#!/usr/bin/env python3
"""확인을 마친 AP 미적분 AB·BC 객관식·서술형 묶음(JSON)을 시험 한 세트의 마이그레이션 SQL로 바꾼다.
사용: python3 build_ap_calc_sql.py 회차 MC.json FRQ.json > V번호__testprep_ap_calcab_NN.sql"""
import json, os, re, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "../testprep-sat"))
from build_sql import q
from build_ap_econ_sql import explain, image
from check_ap_calc import check

NAME = {"CALCAB": ("Calculus AB", "미적분 AB"), "CALCBC": ("Calculus BC", "미적분 BC")}

def mc_row(c, pre, x):
    body = "\n\n".join(p for p in (x.get("body"), image(x["figure"], f"{pre}_{x['no']}.svg") if x.get("figure") else None) if p) or None
    help_json = {k: x[k] for k in ("translation", "vocab", "solution", "strategy")}
    return "(@ap, 'MC', " + ", ".join([q(f"AP_{c}_MC"), q(x["prompt"]), q(body), "'NONE'", q(json.dumps(x["choices"], ensure_ascii=False)), q(x["answer"]), "1",
        q(explain(x)), str(x["no"]), q(json.dumps(help_json, ensure_ascii=False))]) + ")"

def frq_row(c, pre, x, mc=42):
    # 표는 자료 칸에서만 표로 그려지므로, (a) 앞의 상황 설명을 자료 칸으로 옮긴다
    lead, asks = x["prompt"].split("\n(a)", 1)
    body = "\n\n".join([lead, *([image(x["figure"], f"{pre}_frq{x['no']}.svg")] if x.get("figure") else [])])
    graphs = [image(f, f"{pre}_frq{x['no']}_key{i + 1}.svg") for i, f in enumerate(x.get("sample_figures") or [])]
    rubric = [f"{r['part']} [1점] {r['point']} — {r['ko']}".replace("\n", " ") for r in x["rubric"]]
    text = "\n\n".join([x["guide"], "채점 기준\n" + "\n".join(rubric), "만점 답안\n" + x["sample"], *graphs, "답안 해설\n" + x["sample_notes"], "해석\n" + x["translation"]])
    return "(@ap, 'ESSAY', " + ", ".join([q(f"AP_{c}_FRQ"), q(re.sub(r"\n(?=\([b-h]\) )", "\n\n", "(a)" + asks)), q(body), "'NONE'", "NULL", "NULL", "0", q(text), str(mc + x["no"]), "NULL"]) + ")"

def build(no, mc, frq):
    if mc["course"] != frq["course"]: raise SystemExit("과목이 다릅니다")
    for name, d in (("객관식", mc), ("서술형", frq)):
        if check(d): raise SystemExit(f"{name}: " + " / ".join(check(d)))
    c = mc["course"]; en, ko = NAME[c]; code, pre = f"TP-AP-{c}-{no:02d}", f"ap_{c.lower()}{no:02d}"
    rows = [mc_row(c, pre, x) for x in mc["questions"]] + [frq_row(c, pre, x) for x in frq["questions"]]
    return "\n".join([f"-- AP {ko} 실전 {no}회(객관식 42 + 서술형 6). 문항은 모두 새로 썼다. 만든 곳: ops/testprep-ap",
        "INSERT INTO tp_exams (exam_code, kind, title, subtitle, description, difficulty, time_limit_sec, status, created_by)",
        f"VALUES ({q(code)}, 'AP', {q(f'AP {en} Practice {no}')}, {q('42 multiple choice · 6 free response · 3 h 10 min')}, "
        + q(f"2027년 AP {ko}처럼 객관식 42문항(100분)과 서술형 6문항(90분)을 봅니다. 객관식 30~42번과 서술형 1~2번은 그래프 계산기를 씁니다. 풀이는 종이에 써서 사진으로 냅니다. 제출하면 서술형을 항목별로 채점합니다.") + ", NULL, 11400, 'PUBLISHED', NULL);",
        f"SET @ap = (SELECT exam_id FROM tp_exams WHERE exam_code = {q(code)});", "",
        "INSERT INTO tp_questions (exam_id, section, task_type, prompt, body_text, audio_mode, choices_json, answer_key, auto_score, explanation, order_no, ko_help_json) VALUES"]) + "\n" + ",\n".join(rows) + ";\n"

if __name__ == "__main__":
    print(build(int(sys.argv[1]), *[json.load(open(f, encoding="utf-8")) for f in sys.argv[2:4]]), end="")
