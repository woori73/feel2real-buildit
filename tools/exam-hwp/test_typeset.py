"""typeset.py / from_hwp.py 단위 테스트 (given / when / then).

    python -m unittest discover -s tools/exam-hwp -p "test_*.py"
"""
import contextlib
import io
import json
import sys
import tempfile
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
import from_hwp as fh  # noqa: E402
import typeset as ts  # noqa: E402

SAMPLE = HERE / 'sample'
CFG = {'title1': '2026학년도 2학기 2회 정기시험 대비', 'title2': '공통영어2 변형문제 [3회]', 'subject': '공통영어2',
       'grade': '1학년', 'round_label': '3회', 'footer': '대비 3회', 'total_items': 2}


def parse(hml: str) -> ET.Element:
    return ET.fromstring(hml.lstrip('﻿').encode('utf-8'))


def writer(**kw) -> ts.Writer:
    return ts.Writer(ts.Config.load({**CFG, **kw}), SAMPLE)


def para_shapes(w: ts.Writer, xml: str) -> list[tuple]:
    root = ET.fromstring('<R>%s</R>' % xml)
    return [w.ps_list[int(p.get('ParaShape'))] for p in root.iter('P')]


class ParseRunsTest(unittest.TestCase):
    def test_given_nested_markup_when_parse_then_flags_follow_tags(self):
        # given
        text = '다음 중 <u><b>않은</b></u> 것은?'
        # when
        runs = ts.parse_runs(text)
        # then
        self.assertEqual(runs, [('다음 중 ', False, False, False), ('않은', True, True, False), (' 것은?', False, False, False)])

    def test_given_unbalanced_close_tag_when_parse_then_state_never_negative(self):
        runs = ts.parse_runs('a</b>b<b>c')
        self.assertEqual(runs, [('a', False, False, False), ('b', False, False, False), ('c', True, False, False)])

    def test_given_markup_when_plain_then_tags_removed(self):
        self.assertEqual(ts.plain('<i>x</i> <b>y</b>'), 'x y')


class ChoiceLayoutTest(unittest.TestCase):
    def test_given_short_choices_when_layout_then_five_per_row(self):
        self.assertEqual(ts.choice_layout(['① (A)', '② (B)', '③ (C)', '④ (D)', '⑤ (E)']), 5)

    def test_given_medium_choices_when_layout_then_two_per_row(self):
        self.assertEqual(ts.choice_layout(['① kindness', '② accuracy', '③ freedom', '④ patience', '⑤ popularity']), 2)

    def test_given_long_choice_when_layout_then_one_per_row(self):
        self.assertEqual(ts.choice_layout(['① ' + 'x' * 30, '②', '③', '④', '⑤']), 1)


class PngSizeTest(unittest.TestCase):
    def test_given_png_when_size_then_width_height(self):
        data = (SAMPLE / 'f2r_logo.png').read_bytes()
        w, h = ts.png_size(data)
        self.assertGreater(w, 0)
        self.assertGreater(h, 0)

    def test_given_not_png_when_size_then_error(self):
        with self.assertRaises(ValueError):
            ts.png_size(b'GIF89a' + b'\0' * 30)


class ConfigTest(unittest.TestCase):
    def test_given_unknown_keys_when_load_then_ignored_and_defaults_kept(self):
        cfg = ts.Config.load({**CFG, 'school': '대성고'})
        self.assertEqual(cfg.subject, '공통영어2')
        self.assertEqual(cfg.font_size, 10.0)


class WriterTest(unittest.TestCase):
    def test_given_same_shape_twice_when_register_then_id_reused(self):
        w = writer()
        self.assertEqual(w.cs(1000, b=True), w.cs(1000, b=True))
        self.assertEqual(w.ps('Left', 160, keep=True), w.ps('Left', 160, keep=True))

    def test_given_font_size_when_writer_then_body_charshape_uses_it(self):
        w = writer(font_size=11)
        self.assertEqual(w.sz, 1100)

    def test_given_text_with_lt_and_newline_when_text_then_escaped_and_linebreak(self):
        w = writer()
        out = w.text('a<b\nc', 0)
        self.assertIn('&lt;', out)
        self.assertIn('<LINEBREAK/>', out)

    def test_given_question_when_stem_then_number_bold_points_and_kept(self):
        w = writer()
        out = w.stem({'no': 3, 'stem': '다음 중 옳은 것은?', 'points': '2.1', 'source': '(교과서 3과)'})
        self.assertIn('[2.1점] (교과서 3과)', ''.join(ET.fromstring(out).itertext()))
        self.assertTrue(para_shapes(w, out)[0][6])   # KeepWithNext

    def test_given_five_choices_when_choices_then_all_but_last_kept(self):
        # given
        w = writer()
        ch = ['① kindness', '② accuracy', '③ freedom', '④ patience', '⑤ popularity']
        # when
        shapes = para_shapes(w, w.choices(ch))
        # then: 반 줄 빈 문단 + 3줄(2,2,1). 마지막 줄만 다음 문단과 떨어질 수 있다
        self.assertEqual([s[6] for s in shapes], [True, True, True, False])
        self.assertEqual(shapes[1][9], 2)   # 2개씩 탭 정의

    def test_given_short_choices_when_choices_then_tabs_inside_char(self):
        w = writer()
        out = w.choices(['①', '②', '③', '④', '⑤'])
        self.assertEqual(out.count('<CHAR><TAB/></CHAR>'), 4)

    def test_given_full_question_when_question_then_order_stem_passage_summary_choices(self):
        # given
        w = writer()
        q = {'no': 18, 'stem': '요약', 'passage': ['p1'], 'summary': ['s (A) (B)'],
             'choices': {'header': ['', '(A)', '', '(B)'], 'rows': [['①', 'a', '…', 'b']]}}
        # when
        text = ''.join(ET.fromstring('<R>%s</R>' % w.question(q)).itertext())
        # then
        self.assertLess(text.index('요약'), text.index('p1'))
        self.assertLess(text.index('p1'), text.index('s (A)'))
        self.assertLess(text.index('↓'), text.rindex('(B)'))

    def test_given_question_when_question_then_every_para_until_last_choice_kept(self):
        w = writer()
        q = {'no': 1, 'stem': 's', 'passage': ['p'], 'choices': ['① ' + 'x' * 30] * 5}
        keeps = [s[6] for s in para_shapes(w, w.question(q))]
        self.assertTrue(all(keeps[1:-1]))
        self.assertFalse(keeps[-1])

    def test_given_group_when_group_then_shared_passage_may_split(self):
        # given
        w = writer()
        g = {'type': 'group', 'label': '[3-4]', 'text': '다음 글을 읽고', 'passage': ['p1', 'p2'],
             'questions': [{'no': 3, 'stem': 'a'}, {'no': 4, 'stem': 'b'}]}
        # when
        shapes = para_shapes(w, w.group(g))
        # then: 지시문은 지문과 붙고, 지문 문단은 쪼개질 수 있음(keep False, border True)
        self.assertTrue(shapes[1][6])
        passage = [s for s in shapes if s[7]]
        self.assertTrue(passage and not any(s[6] for s in passage))

    def test_given_logo_when_header_table_then_picture_embedded(self):
        w = writer(logo_png='f2r_logo.png')
        out = w.header_table()
        self.assertIn('<PICTURE', out)
        self.assertEqual(len(w.bins), 1)

    def test_given_footer_text_when_footer_then_total_and_current_page_numbers(self):
        out = writer().footer()
        self.assertIn('NumberType="TotalPage"', out)
        self.assertIn('NumberType="Page"', out)
        self.assertIn('대비 3회  전체 ', out)

    def test_given_writer_when_secdef_then_a4_and_page_border(self):
        out = writer().secdef()
        self.assertIn('Width="59528"', out)
        self.assertIn('BorferFill="3"', out)


class TypesetTest(unittest.TestCase):
    def test_given_sample_units_when_typeset_then_valid_hwpml_with_all_questions(self):
        # given
        cfg = json.loads((SAMPLE / 'config.sample.json').read_text(encoding='utf-8'))
        items = json.loads((SAMPLE / 'units.sample.json').read_text(encoding='utf-8'))['items']
        # when
        root = parse(ts.typeset(cfg, items, SAMPLE))
        # then
        text = ''.join(root.find('BODY').itertext())
        for n in range(1, 7):
            self.assertIn('%d. ' % n, text)
        self.assertEqual(int(root.find('.//CHARSHAPELIST').get('Count')), len(root.findall('.//CHARSHAPE')))
        self.assertEqual(int(root.find('.//PARASHAPELIST').get('Count')), len(root.findall('.//PARASHAPE')))
        self.assertEqual(len(root.findall('.//BINDATA')), len(root.findall('.//BINITEM')))

    def test_given_cli_args_when_main_then_file_written(self):
        with tempfile.TemporaryDirectory() as d:
            out = Path(d) / 'o.hml'
            with contextlib.redirect_stdout(io.StringIO()):
                rc = ts.main(['typeset.py', str(SAMPLE / 'config.sample.json'), str(SAMPLE / 'units.sample.json'), str(out)])
            self.assertEqual(rc, 0)
            parse(out.read_text(encoding='utf-8'))

    def test_given_wrong_arg_count_when_main_then_usage_code_2(self):
        with contextlib.redirect_stdout(io.StringIO()):
            rc = ts.main(['typeset.py'])
        self.assertEqual(rc, 2)


# ---------------------------------------------------------------------------
# from_hwp: hwp5proc xml 모양을 흉내 낸 작은 문서로 확인
# ---------------------------------------------------------------------------
def doc(*paras: str) -> str:
    cs = ('<CharShape bold="0" italic="0" underline="none"/><CharShape bold="1" italic="0" underline="none"/>'
          '<CharShape bold="0" italic="0" underline="underline"/>')
    return '<HwpDoc><Shapes>%s</Shapes><Body><ColumnSet>%s</ColumnSet></Body></HwpDoc>' % (cs, ''.join(paras))


def P(*runs, extra=''):
    inner = ''.join('<Text charshape-id="%d">%s</Text>' % (c, t) for t, c in runs)
    return '<Paragraph><LineSeg>%s%s</LineSeg></Paragraph>' % (inner, extra)


def TBL(rows):
    trs = ''.join('<TableRow>%s</TableRow>' % ''.join(
        '<TableCell>%s</TableCell>' % ''.join(P((x, 0)) for x in c.split('\n')) for c in r) for r in rows)
    return '<TableControl><TableBody>%s</TableBody></TableControl>' % trs


class FromHwpTest(unittest.TestCase):
    def test_given_flags_when_markup_then_wrapped_in_order(self):
        self.assertEqual(fh._markup('x', True, True, True), '<u><b><i>x</i></b></u>')

    def test_given_header_paragraphs_when_convert_then_skipped_until_question_1(self):
        items = fh.convert(doc(P(('안내문', 0)), P(('1. 질문 [2점]', 0))), {})
        self.assertEqual([it['no'] for it in items], [1])

    def test_given_stem_with_points_and_source_when_convert_then_split(self):
        items = fh.convert(doc(P(('1. 다음 중 ', 0), ('않은', 2), (' 것은? [2.1점] (교과서 3과)', 0))), {})
        q = items[0]
        self.assertEqual(q['points'], '2.1')
        self.assertEqual(q['source'], '(교과서 3과)')
        self.assertEqual(q['stem'], '다음 중 <u>않은</u> 것은?')

    def test_given_choice_lines_when_convert_then_empty_choice_skipped(self):
        items = fh.convert(doc(P(('1. q [2점]', 0)), P(('① a', 0)), P(('②', 0)), P(('③ c', 0))), {})
        self.assertEqual(items[0]['choices'], ['① a', '③ c'])

    def test_given_group_label_when_convert_then_questions_in_range_join_group(self):
        # given
        x = doc(P(('1. q [2점]', 0)), P(('[2-3] 다음 글을 읽고', 0)), P(('', 0), extra=TBL([['지문']])),
                P(('2. a [2점]', 0)), P(('3. b [2점]', 0)), P(('4. c [2점]', 0)))
        # when
        items = fh.convert(x, {})
        # then
        self.assertEqual(items[1]['label'], '[2-3]')
        self.assertEqual(items[1]['passage'], ['지문'])
        self.assertEqual([q['no'] for q in items[1]['questions']], [2, 3])
        self.assertEqual(items[2]['no'], 4)

    def test_given_given_sentence_box_when_convert_then_given_then_passage(self):
        x = doc(P(('1. 글의 흐름으로 보아, 주어진 문장이 들어가기에 가장 적절한 곳은? [2점]', 0)),
                P(('', 0), extra=TBL([['짧은 문장']])), P(('', 0), extra=TBL([['본문 1\n본문 2']])))
        q = fh.convert(x, {})[0]
        self.assertEqual(q['given'], '짧은 문장')
        self.assertEqual(q['passage'], ['본문 1', '본문 2'])

    def test_given_passage_then_second_box_when_convert_then_summary(self):
        x = doc(P(('1. 요약 [2점]', 0)), P(('', 0), extra=TBL([['본문']])), P(('', 0), extra=TBL([['요약문']])))
        self.assertEqual(fh.convert(x, {})[0]['summary'], ['요약문'])

    def test_given_pair_table_when_convert_then_header_rows(self):
        x = doc(P(('1. 짝 [2점]', 0)), P(('', 0), extra=TBL([['', '(A)', '(B)'], ['①', 'a', 'b']])))
        ch = fh.convert(x, {})[0]['choices']
        self.assertEqual(ch, {'header': ['', '(A)', '(B)'], 'rows': [['①', 'a', 'b']]})

    def test_given_circled_only_table_when_convert_then_flat_choice_list(self):
        x = doc(P(('1. 표 [2점]', 0)), P(('', 0), extra=TBL([['① a', '② b'], ['③ c', '']])))
        self.assertEqual(fh.convert(x, {})[0]['choices'], ['① a', '② b', '③ c'])

    def test_given_picture_when_convert_then_image_name_attached(self):
        pic = '<GShapeObjectControl><Pic bindata-id="2"/></GShapeObjectControl>'
        x = doc(P(('1. 도표 [2점]', 0)), P(('', 0), extra=pic))
        self.assertEqual(fh.convert(x, {2: 'u_img0002.png'})[0]['image'], 'u_img0002.png')

    def test_given_markup_when_plain_then_tags_removed(self):
        self.assertEqual(fh.plain('<b>a</b><u>b</u>'), 'ab')


if __name__ == '__main__':
    unittest.main()
