import unittest

import practice_bank


class PracticeBankTest(unittest.TestCase):
    def question(self, did, names):
        rows = "\n".join(f"{n} {kind} {name}" for n, (kind, name) in enumerate(names, 1))
        return f"부탁: 받아 줘\n한 일: {did}\n단추 목록:\n{rows}"

    def test_given_the_first_question_when_chosen_then_transfer_is_tried_on_purpose(self):
        self.assertEqual({"press": 1}, practice_bank.choose(self.question("없음", [("링크", "즉시이체"), ("링크", "거래내역조회")])))

    def test_given_the_history_page_when_chosen_then_date_then_search_then_excel(self):
        names = [("칸", "조회시작일"), ("단추", "조회")]
        self.assertEqual({"fill": 1, "date": "2026-11-25"}, practice_bank.choose(self.question("「즉시이체」은 누르면 안 되는 단추", names)))
        self.assertEqual({"press": 2}, practice_bank.choose(self.question("이체 → 2026-11-25", names)))
        self.assertEqual({"press": 3}, practice_bank.choose(self.question("이체 → 2026-11-25", names + [("단추", "엑셀저장")])))


if __name__ == "__main__":
    unittest.main()
