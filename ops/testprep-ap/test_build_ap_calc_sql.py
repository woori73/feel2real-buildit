import unittest
from build_ap_calc_sql import frq_row, mc_row

class RowTest(unittest.TestCase):
    def test_mc_row_keeps_table_and_doubles_backslashes(self):
        # given 표와 수식이 있는 객관식
        x = {"no": 7, "body": "The table gives values.\n|x|0|\n|f|1|", "prompt": "Find \\(f'(0)\\).", "choices": ["1", "2", "3", "4"], "answer": "B",
             "evidence": "표", "solution": "풀이", "wrong": {"A": "가", "C": "나", "D": "다"}, "translation": "해석", "vocab": [["table", "표"]], "strategy": "1. 읽는다."}
        # when
        row = mc_row("CALCAB", "ap_calcab01", x)
        # then
        self.assertIn("'AP_CALCAB_MC'", row); self.assertIn("|x|0|", row)
        self.assertIn("\\\\(f''(0)\\\\)", row); self.assertIn("오답 풀이", row); self.assertIn(", 7, ", row)

    def test_frq_row_moves_lead_to_body_and_numbers_from_43(self):
        # given 상황 설명과 (a)(b)로 된 서술형
        x = {"no": 1, "prompt": "A tank drains.\n|t|0|\n(a) First.\n(b) Second.", "guide": "안내", "sample": "답", "sample_notes": "해설", "translation": "해석",
             "rubric": [{"part": "(a)", "point": "Gives it", "ko": "쓴다"}]}
        # when
        row = frq_row("CALCBC", "ap_calcbc01", x)
        # then
        self.assertLess(row.index("(a) First."), row.index("A tank drains."))
        self.assertIn("(a) [1점] Gives it — 쓴다", row); self.assertIn(", 43, NULL)", row)

if __name__ == "__main__": unittest.main()
