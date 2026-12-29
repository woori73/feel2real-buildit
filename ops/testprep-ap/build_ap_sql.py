#!/usr/bin/env python3
"""확인을 마친 AP 영어 객관식·에세이 묶음(JSON)을 시험 한 세트의 마이그레이션 SQL로 바꾼다.
사용: python3 build_ap_sql.py 회차 MC.json FRQ.json > V번호__testprep_ap_lang_NN.sql"""
import json, os, re, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "../testprep-sat"))
from build_sql import IMG, explanation, q
from figure import svg
from check_ap import check

TASK = {"synthesis": "AP_LANG_SYNTHESIS", "rhetorical": "AP_LANG_RHETORICAL", "argument": "AP_LANG_ARGUMENT"}

def help_json(translation, vocab, solution, strategy):
    return q(json.dumps({"translation": translation, "vocab": vocab, "solution": solution, "strategy": strategy}, ensure_ascii=False))

def essay_body(x, no):
    """figures에 적은 자료(E·F)를 SVG로 저장하고 그 자료 글 끝에 그림 줄을 넣는다."""
    text = x["body"]
    for k, f in (x.get("figures") or {}).items():
        name = f"ap_lang{no:02d}_source_{k.lower()}.svg"
        with open(os.path.join(IMG, name), "w", encoding="utf-8") as out: out.write(svg(f))
        text = re.sub(rf"(?ms)^(Source {k}\b.*?)(?=\n+Source [A-F]\b|\Z)", lambda m: m[1].rstrip() + f"\n\n[[img:/testprep/img/{name}]]", text, count=1)
    return text or None

def build(no, mc, frq):
    for name, d in (("객관식", mc), ("에세이", frq)):
        if check(d): raise SystemExit(f"{name}: " + " / ".join(check(d)))
    code = f"TP-AP-LANG-{no:02d}"
    out = [f"-- AP 영어(언어와 작문) 실전 {no}회(객관식 45 + 에세이 3). 문항은 모두 새로 썼다. 만든 곳: ops/testprep-ap",
        "INSERT INTO tp_exams (exam_code, kind, title, subtitle, description, difficulty, time_limit_sec, status, created_by)",
        f"VALUES ({q(code)}, 'AP', {q(f'AP English Language Practice {no}')}, {q('45 multiple choice · 3 essays · 3 h 15 min')}, "
        + q("실제 AP 영어(언어와 작문)처럼 객관식 45문항(60분)과 에세이 3편(135분)을 봅니다. 에세이는 제출하면 6점 기준으로 채점하고 첨삭합니다.") + ", NULL, 11700, 'PUBLISHED', 'system');",
        f"SET @ap = (SELECT exam_id FROM tp_exams WHERE exam_code = {q(code)});", "",
        "INSERT INTO tp_questions (exam_id, section, task_type, prompt, body_text, audio_mode, choices_json, answer_key, auto_score, explanation, order_no, ko_help_json) VALUES"]
    ps, rows, seen = {p["id"]: p for p in mc["passages"]}, [], set()
    for x in mc["questions"]:
        p = ps[x["passage"]]
        body = p["intro"] + "\n\n" + p["text"]
        first = "" if p["id"] in seen else "지문 해석\n" + p["translation"] + "\n\n"
        seen.add(p["id"])
        rows.append("(@ap, 'MC', " + ", ".join([q("AP_LANG_" + p["type"].upper()), q(x["prompt"]), q(body), "'NONE'", q(json.dumps(x["choices"], ensure_ascii=False)),
            q(x["answer"]), "1", q(explanation(x)), str(x["no"]), help_json(first + x["translation"], x["vocab"], x["solution"], x["strategy"])]) + ")")
    for x in frq["questions"]:
        text = x["guide"] + "\n\n예시 답안\n" + x["sample"] + "\n\n예시 답안 채점\n" + x["sample_notes"] + "\n\n해석\n" + x["translation"]
        rows.append("(@ap, 'ESSAY', " + ", ".join([q(TASK[x["type"]]), q(x["prompt"]), q(essay_body(x, no)), "'NONE'", "NULL", "NULL", "0", q(text), str(45 + x["no"]), "NULL"]) + ")")
    return "\n".join(out) + "\n" + ",\n".join(rows) + ";\n"

if __name__ == "__main__":
    print(build(int(sys.argv[1]), *[json.load(open(f, encoding="utf-8")) for f in sys.argv[2:4]]), end="")
