# -*- coding: utf-8 -*-
"""missing_explanations.py 단위 테스트(given/when/then). 실행: python3 -m unittest discover -s scripts/prehigh -p "test_missing_explanations.py" """
import json
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import missing_explanations as lib  # noqa: E402


def word(answer=2, meaning='뜻'):
    choices = ['a', 'b', 'c', 'd', 'e']
    choices[answer - 1] = meaning
    return {'text': 'w', 'choices': choices, 'answer': answer}


def grammar_question(**over):
    base = {'choices': ['a', 'b', 'c', 'd', 'e'], 'answer': 1, 'completed': '완성', 'translation': '해석',
            'principle': '원리', 'strategy': '전략', 'evidence': '근거', 'reasons': ['1', '2', '3', '4', '5'],
            'choiceTranslations': ['', '', '', '', '']}
    base.update(over)
    return base


class BlankTest(unittest.TestCase):
    def test_given_none_or_spaces_when_blank_then_true(self):
        # given / when / then
        self.assertTrue(lib.blank(None))
        self.assertTrue(lib.blank('  '))
        self.assertFalse(lib.blank('해설'))


class ReadingMissingTest(unittest.TestCase):
    def test_given_round_with_blank_explanation_and_meaning_when_scan_then_numbers_from_first(self):
        # given
        data = {'reading': [{'explanation': '해설'}, {'explanation': ' '}], 'words': [word(), word(meaning='')]}
        # when
        out = lib.reading_missing(data, 18)
        # then
        self.assertEqual(out, [('독해', 19), ('어휘', 2)])


class WrongReasonTest(unittest.TestCase):
    def test_given_wrong_analysis_lines_when_why_wrong_then_same_rule_as_screen(self):
        # given
        exp = '정답 ③ · 빈칸 (2점)\n[풀이 과정]\n1) ② 앞 문장과 반대입니다.\n[오답 분석]\n①~② 글의 흐름과 무관합니다.\n(d) 가리키는 사람이 다릅니다.\n[어휘] a'
        # when / then
        self.assertEqual(lib.why_wrong_line(exp, 0), '①~② 글의 흐름과 무관합니다.')
        self.assertEqual(lib.why_wrong_line(exp, 1), '①~② 글의 흐름과 무관합니다.')
        self.assertEqual(lib.why_wrong_line(exp, 3), '가리키는 사람이 다릅니다.')
        self.assertIsNone(lib.why_wrong_line(exp, 4))
        self.assertIsNone(lib.why_wrong_line('[오답 분석]\n(A)를 먼저 놓으면 흐름이 끊깁니다.', 0))

    def test_given_item_when_wrong_reason_missing_then_lists_uncovered_wrong_choices(self):
        # given
        item = {'answer': 3, 'explanation': '정답 ③ · 순서\n[오답 분석]\n① 연결이 끊깁니다.\n②④ 지시어가 맞지 않습니다.'}
        # when / then
        self.assertEqual(lib.wrong_reason_missing(item), '⑤')
        self.assertEqual(lib.wrong_reason_missing({'answer': None, 'explanation': 'x'}), '')

    def test_given_round_with_partial_reasons_when_scan_then_reason_row(self):
        # given
        data = {'reading': [{'answer': 1, 'explanation': '[오답 분석]\n②③④ 다릅니다.'}], 'words': []}
        # when / then
        self.assertEqual(lib.reading_missing(data, 18), [('독해 오답 이유(⑤)', 18)])


class GrammarMissingTest(unittest.TestCase):
    def test_given_full_question_when_check_then_nothing_missing_and_choice_translations_ignored(self):
        # given
        q = grammar_question()
        # when / then
        self.assertEqual(lib.grammar_missing(q), [])

    def test_given_blank_fields_and_reason_when_check_then_names_listed(self):
        # given
        q = grammar_question(principle='', reasons=['1', '', '3', '4', '5'])
        # when
        out = lib.grammar_missing(q)
        # then
        self.assertEqual(out, ['principle', 'reasons'])


class VocabularyMissingTest(unittest.TestCase):
    def test_given_cloze_without_translation_when_check_then_translation_missing(self):
        # given
        meaning_only = {'meaning': '뜻', 'sentence': None, 'translation': None}
        cloze = {'meaning': '뜻', 'sentence': 'I ____ it.', 'translation': ''}
        # when / then
        self.assertEqual(lib.vocabulary_missing(meaning_only), [])
        self.assertEqual(lib.vocabulary_missing(cloze), ['translation'])
        self.assertEqual(lib.vocabulary_missing({'meaning': '', 'sentence': None}), ['meaning'])


class ScanTest(unittest.TestCase):
    def test_given_reading_part_folder_when_scan_then_rounds_items_and_rows(self):
        # given
        with tempfile.TemporaryDirectory() as tmp:
            os.makedirs(os.path.join(tmp, 'r03'))
            with open(os.path.join(tmp, 'r03', 'round.json'), 'w', encoding='utf-8') as f:
                json.dump({'reading': [{'explanation': ''}], 'words': [word()]}, f)
            # when
            rounds, total, rows = lib.scan_reading_part('6부', tmp)
        # then
        self.assertEqual((rounds, total), (1, 2))
        self.assertEqual(rows, [('6부', '3회', '독해 18번')])

    def test_given_server_package_when_scan_then_reading_starts_at_one(self):
        # given
        with tempfile.TemporaryDirectory() as tmp:
            path = os.path.join(tmp, 'rounds.json')
            with open(path, 'w', encoding='utf-8') as f:
                json.dump([{'number': 2, 'reading': [{'explanation': 'x'}, {'explanation': None}], 'words': []}], f)
            # when
            rounds, total, rows = lib.scan_package('1부', path)
        # then
        self.assertEqual((rounds, total, rows), (1, 2, [('1부', '2회', '독해 2번')]))

    def test_given_vocabulary_block_when_scan_then_round_number_from_file_start(self):
        # given
        with tempfile.TemporaryDirectory() as tmp:
            with open(os.path.join(tmp, 'rounds-06.json'), 'w', encoding='utf-8') as f:
                json.dump([[{'meaning': '뜻'}], [{'meaning': ''}]], f)
            # when
            rounds, total, rows = lib.scan_vocabulary('4부', tmp)
        # then
        self.assertEqual((rounds, total), (2, 2))
        self.assertEqual(rows, [('4부', '7회', '1번 (meaning)')])


class ReportTest(unittest.TestCase):
    def test_given_summary_without_rows_when_report_then_table_and_none_and_outside_note(self):
        # given
        summary = [('1부', '고1', None, None, None), ('2부', '실전', 22, 1716, 0)]
        # when
        md = lib.report(summary, [], ['1부: 서버 자료'])
        # then
        self.assertIn('| 1부 | 고1 | - | - | 저장소 밖 자료 |', md)
        self.assertIn('| 2부 | 실전 | 22 | 1716 | 0 |', md)
        self.assertIn('- 없음', md)
        self.assertIn('## 저장소 밖 자료', md)


class RepositoryDataTest(unittest.TestCase):
    def test_given_repository_data_when_main_then_every_repo_part_is_counted(self):
        # given
        with tempfile.TemporaryDirectory() as tmp:
            out = os.path.join(tmp, 'report.md')
            # when
            summary = lib.main(['--out', out])
            # then
            parts = {s[0]: s for s in summary}
            self.assertEqual(parts['2부'][2], 22)
            self.assertEqual(parts['3부'][3], 600)
            self.assertEqual(parts['4부'][3], 2500)
            self.assertIsNone(parts['1부'][4])
            self.assertTrue(os.path.isfile(out))


if __name__ == '__main__':
    unittest.main()
