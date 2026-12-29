import unittest
from build_ap_calc_sql import frq_row
from build_ap_set_sql import COURSES
from check_ap_set import SPECS, check

UNITS = [1] * 11 + [2] * 9 + [3] * 9 + [4] * 7 + [5] * 6
SKILLS = ["1.A"] * 3 + ["2.C"] * 11 + ["3.E"] * 14 + ["4.F"] * 14
FIG = {"type": "dot", "x": [0, 5, 1], "counts": {"3": 2}}
TABLE = "The table gives counts.\n|a|b|\n|1|2|"

def mc():
    qs = []
    for i in range(42):
        q = {"no": i + 1, "unit": UNITS[i], "topic": f"{UNITS[i]}.1 Name", "skill": SKILLS[i], "difficulty": "easy", "prompt": f"What does sample {i} show?",
             "choices": ["first one", "other two", "third row", "forth way"], "answer": "ABCD"[i % 4], "evidence": "근거", "solution": "풀이 " * 30, "translation": "해석", "vocab": [["sample", "표본"]], "strategy": "1. 읽는다."}
        q["wrong"] = {k: f"{k}번 보기는 표본과 모집단을 헷갈렸을 때 고르게 되는 답이라서 맞지 않는다." for k in "ABCD" if k != q["answer"]}
        if i < 6: q.update(body=TABLE, set="S" + str(i // 2 + 1))
        elif i < 14: q["figure"] = FIG
        qs.append(q)
    return {"kind": "AP_STAT_MC", "set": 1, "questions": qs}

def frq():
    point = {"part": "(a)", "task": "method", "point": "Names the correct procedure.", "ko": "방법을 쓴다"}
    return {"kind": "AP_STAT_FRQ", "set": 1, "questions": [{"no": n, "prompt": "A shop took a sample.\n(a) Identify it.\n(b) Explain.", "translation": "해석", "guide": "안내 " * 110,
        "sample": "답", "sample_notes": "해설", "rubric": [dict(point) for _ in range(10)]} for n in range(1, 5)]}

class StatTest(unittest.TestCase):
    def test_good_set_passes(self):
        # given
        a, b = mc(), frq()
        # when
        found = check(a) + check(b)
        # then
        self.assertEqual([], found)

    def test_reports_dropped_topic_split_set_and_missing_point(self):
        # given 빠진 내용, 자료가 다른 묶음, 9점짜리 서술형
        a, b = mc(), frq()
        a["questions"][20]["prompt"] = "Which goodness-of-fit sample is used?"
        a["questions"][1]["body"] += " More."
        b["questions"][2]["rubric"].pop()
        # when
        text = " ".join(check(a) + check(b))
        # then
        for word in ("시험 범위가 아닌 내용", "묶음 S1", "채점 항목 9개"): self.assertIn(word, text)

    def test_drawing_question_needs_a_model_drawing(self):
        # given 힘 그림을 그리는 물리 서술형
        b = frq(); b["kind"] = "AP_PHYS1_FRQ"; b["questions"][0]["rubric"][0]["task"] = "draw"
        # when
        before = " ".join(check(b)); b["questions"][0]["sample_figures"] = [FIG]
        # then
        self.assertIn("1: 그리는 문제인데", before); self.assertNotIn("그리는 문제인데", " ".join(check(b)))

class BuildTest(unittest.TestCase):
    def test_frq_numbers_follow_the_multiple_choice(self):
        # given / when 객관식이 75문항인 과목의 서술형 1번
        row = frq_row("PSYCH", "ap_psych01", frq()["questions"][0], 75)
        # then
        self.assertIn(", 76, NULL)", row)

    def test_every_course_has_a_name_and_matching_format(self):
        self.assertEqual(set(SPECS), set(COURSES))

if __name__ == "__main__": unittest.main()
