import unittest
from check_ap_calc import formula

class FormulaTest(unittest.TestCase):
    def errors(self, s):
        e = []; formula(s, "t", e); return e

    def test_accepts_math_inside_marks(self):
        # given 수식 표시 안의 식과 소문항 기호
        good = ["함수 \\(f(x)=x^2\\)의 값", "(a) See graph.\n(i) \\[\\int_0^1 x\\,dx\\]"]
        # when / then
        for s in good: self.assertEqual([], self.errors(s))

    def test_reports_loose_or_broken_math(self):
        # given 표시 밖의 식, 짝이 안 맞는 중괄호, 수식 속 한글
        bad = ["값은 f(x)이다", "x^2이다", "\\(\\frac{1}{2\\)", "\\(\\text{넓이}\\)", "\\(x"]
        # when / then
        for s in bad: self.assertTrue(self.errors(s), s)

if __name__ == "__main__": unittest.main()
