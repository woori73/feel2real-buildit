"""check_set.py 확인: python3 -m unittest test_check_set"""
import unittest
from check_set import check_invented, check_math_pair


def math(prompt):
    return {"kind": "MATH", "questions": [{"prompt": prompt}] * 22}


class MathPairTest(unittest.TestCase):
    def test_reports_missing_trigonometry(self):
        # given 삼각비가 없는 두 모듈
        sets = [math("What is x?"), math("What is the sine-like wave's cost?")]
        # when
        errs = check_math_pair(sets)
        # then
        self.assertEqual(1, len(errs))

    def test_passes_with_trigonometry_or_single_module(self):
        # given 한 모듈에 sin이 있는 두 모듈, 그리고 모듈 하나
        pair = [math("What is x?"), math("What is the value of sin *A*?")]
        # when / then
        self.assertEqual([], check_math_pair(pair))
        self.assertEqual([], check_math_pair(pair[:1]))


class InventedTest(unittest.TestCase):
    def test_reports_only_sourced_passage_with_invented_scene(self):
        # given 출처가 있는 지문 뒤에 가상 상황, 출처 없는 가상 연구, 사실만 쓴 지문
        qs = [{"no": 1, "source": "https://a", "passage": "Lewis described camas. Imagine two lists."},
              {"no": 2, "source": "", "passage": "Suppose a team compares two maps."},
              {"no": 3, "source": "https://b", "passage": "Lewis described camas in 1806."}]
        # when
        errs = check_invented(qs)
        # then
        self.assertEqual(1, len(errs))
        self.assertTrue(errs[0].startswith("1:"))
