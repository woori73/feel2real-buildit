#!/usr/bin/env python3
"""확인을 마친 AP 통계·심리학·화학·물리 1 객관식·서술형 묶음(JSON)을 시험 한 세트의 마이그레이션 SQL로 바꾼다.
사용: python3 build_ap_set_sql.py 회차 MC.json FRQ.json > V번호__testprep_ap_과목_NN.sql"""
import json, os, sys
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "../testprep-sat"))
from build_sql import q
from build_ap_calc_sql import frq_row, mc_row
from check_ap_set import SPECS, check

# 영어 이름, 한국어 이름, 객관식·서술형 시간(분), 과목마다 덧붙이는 안내
COURSES = {
    "STAT": ("Statistics", "통계", 90, 90, "그래프 계산기를 처음부터 끝까지 쓸 수 있습니다. 서술형 답은 화면에 쓰거나 종이에 써서 사진으로 냅니다."),
    "PSYCH": ("Psychology", "심리학", 90, 70, "서술형 1번은 연구 하나를 읽고 분석하는 문제, 2번은 자료 세 편을 근거로 주장을 쓰는 문제입니다. 답은 영어 문장으로 씁니다."),
    "CHEM": ("Chemistry", "화학", 90, 105, "과학용이나 그래프 계산기를 처음부터 끝까지 쓸 수 있습니다. 서술형 풀이는 종이에 써서 사진으로 냅니다."),
    "PHYS1": ("Physics 1", "물리 1", 85, 95, "계산기를 처음부터 끝까지 쓸 수 있습니다. 서술형 풀이와 그림은 종이에 써서 사진으로 냅니다."),
}

def build(no, mc, frq):
    c = mc["kind"].split("_")[1]
    if frq["kind"] != f"AP_{c}_FRQ": raise SystemExit("과목이 다릅니다")
    for name, d in (("객관식", mc), ("서술형", frq)):
        if check(d): raise SystemExit(f"{name}: " + " / ".join(check(d)))
    en, ko, mc_min, frq_min, note = COURSES[c]; n, f = SPECS[c]["mc"], len(SPECS[c]["frq"])
    code, pre, total = f"TP-AP-{c}-{no:02d}", f"ap_{c.lower()}{no:02d}", mc_min + frq_min
    length = f"{total // 60} h" + (f" {total % 60} min" if total % 60 else "")
    rows = [mc_row(c, pre, x) for x in mc["questions"]] + [frq_row(c, pre, x, n) for x in frq["questions"]]
    return "\n".join([f"-- AP {ko} 실전 {no}회(객관식 {n} + 서술형 {f}). 문항은 모두 새로 썼다. 만든 곳: ops/testprep-ap",
        "INSERT INTO tp_exams (exam_code, kind, title, subtitle, description, difficulty, time_limit_sec, status, created_by)",
        f"VALUES ({q(code)}, 'AP', {q(f'AP {en} Practice {no}')}, {q(f'{n} multiple choice · {f} free response · {length}')}, "
        + q(f"2027년 AP {ko} 시험처럼 객관식 {n}문항({mc_min}분)과 서술형 {f}문항({frq_min}분)을 봅니다. {note} 제출하면 서술형을 항목별로 채점합니다.") + f", NULL, {total * 60}, 'PUBLISHED', NULL);",
        f"SET @ap = (SELECT exam_id FROM tp_exams WHERE exam_code = {q(code)});", "",
        "INSERT INTO tp_questions (exam_id, section, task_type, prompt, body_text, audio_mode, choices_json, answer_key, auto_score, explanation, order_no, ko_help_json) VALUES"]) + "\n" + ",\n".join(rows) + ";\n"

if __name__ == "__main__":
    print(build(int(sys.argv[1]), *[json.load(open(f, encoding="utf-8")) for f in sys.argv[2:4]]), end="")
