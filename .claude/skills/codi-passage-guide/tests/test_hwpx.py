"""한글 문제지 조판 시험 (given/when/then)."""
import copy
import io
import json
import re
import sys
import zipfile
from pathlib import Path

import pytest

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "scripts"))
import hwpx  # noqa: E402
import serve  # noqa: E402

SAMPLE = json.loads((HERE / "sample_pack.json").read_text(encoding="utf-8"))
GUIDE = json.loads((HERE / "sample.json").read_text(encoding="utf-8"))
SUBJECT = json.loads((HERE / "sample_subject.json").read_text(encoding="utf-8"))


def english(n=1, **more):
    d = copy.deepcopy({"guide": GUIDE, "profile": SAMPLE["profile"], "pack": SAMPLE["pack"]})
    first, last = d["pack"]["questions"]
    d["pack"]["questions"] = [{**first, "id": str(k), **more} for k in range(1, n + 1)] + [last]
    return d


def subject(*items, passage=None):
    d = copy.deepcopy(SUBJECT)
    base = {"ask": "옳은 것은?", "pt": 3, "options": ["가", "나", "다", "라", "마"], "answer": "①", "why": ["까닭"]}
    d["exam"] = {"items": [{**base, **i} for i in items], **({"passage": passage} if passage else {})}
    return {"sheet": d}


def section(made):
    with zipfile.ZipFile(io.BytesIO(made["data"])) as z:
        return z.read("Contents/section0.xml").decode()


def test_given_english_pack_when_build_then_valid_hangul_file_without_logo():
    # given / when
    made = hwpx.build(english())
    # then
    assert made["problems"] == [] and (made["count"], made["total"], made["pages"]) == (2, 5.5, 1)
    with zipfile.ZipFile(io.BytesIO(made["data"])) as z:
        assert z.namelist()[0] == "mimetype" and z.infolist()[0].compress_type == zipfile.ZIP_STORED
        assert not [n for n in z.namelist() if n.startswith(("BinData/", "Preview/"))]
        assert "image1" not in z.read("Contents/content.hpf").decode()
        head = z.read("Contents/header.xml").decode()
    for tag, one in (("charProperties", "charPr"), ("paraProperties", "paraPr"), ("tabProperties", "tabPr"), ("borderFills", "borderFill")):
        assert int(re.search(rf'<hh:{tag} itemCnt="(\d+)"', head)[1]) == len(re.findall(rf"<hh:{one} id=", head))
    text = section(made)
    assert "견본고 고1 대비" in text and "linesegarray" not in text and "[서답형 1] " in text


def test_given_many_questions_when_build_then_each_turn_starts_at_a_question():
    # given / when
    made = hwpx.build(english(24))
    # then
    turns = re.findall(r'<hp:p [^>]*pageBreak="(\d)" columnBreak="(\d)"[^>]*>(.*?)</hp:t>', section(made), re.S)
    starts = [re.sub(r"<[^>]+>", "", body) for page, col, body in turns if "1" in (page, col)]
    assert made["problems"] == [] and made["pages"] > 1 and len(starts) >= made["pages"]
    assert all(re.match(r"\d+\. |\[서답형 \d+\] ", s) for s in starts)


def test_given_question_longer_than_a_column_when_build_then_refused():
    # given
    long = english(1, text="Habits shape the day. " * 700)
    # when
    made = hwpx.build(long)
    # then
    assert "data" not in made and "갈라짐" in made["problems"][0]


def test_given_lost_question_when_check_then_file_is_not_released():
    # given
    r = hwpx.read(english(3))
    data, info = hwpx.write(lambda: r["make"]()[:-1], None, "", ("", ""))
    # when
    problems = hwpx.check(data, r, info, False)
    # then
    assert any("이어지지 않음" in p for p in problems)


def test_given_long_shared_passage_when_build_then_it_flows_and_questions_stay_whole():
    # given
    d = subject(*({} for _ in range(4)), passage=["새벽 시장의 불빛은 사람보다 먼저 깨어난다. " * 60])
    # when
    made = hwpx.build(d)
    # then
    assert made["problems"] == [] and "[1~4] " in section(made)


def test_given_formula_table_and_view_when_build_then_editable_formula():
    # given
    d = subject({"ask": r"$\frac{1}{2}+\sqrt{3}$의 값은?", "view": ["하나", "둘"], "show": [{"table": [["가", "나"], ["1", "$x^2$"]]}]})
    # when
    text = section(hwpx.build(d))
    # then
    assert "<hp:script>{1} over {2} + sqrt {3}</hp:script>" in text and "&lt; 보기 &gt;" in text and 'colCnt="2"' in text


@pytest.mark.parametrize("src, want", [
    (r"x_1^2", "x _{1} ^{2}"), (r"\overline{AB}", "bar {AB}"), (r"\sqrt[3]{x}", "root {3} of {x}"),
    (r"\begin{cases}x=1\\y=2\end{cases}", "cases {x=1 # y=2}"), (r"\left(\frac{a}{b}\right)", "LEFT ( {a} over {b} RIGHT )"),
    (r"\ce{H2O}", "{rm H} _{2} {rm O}"), (r"a\le b", "a LEQ b")])
def test_given_tex_when_equation_then_hangul_script(src, want):
    # given / when
    made = hwpx.equation(src)
    # then
    assert made.script == want and made.w > 0 and made.h >= 1


def test_given_picture_question_when_build_then_plain_reason():
    # given / when
    made = hwpx.build({"sheet": copy.deepcopy(SUBJECT)})
    # then
    assert "그림이 든 문항" in made["problems"][0]


def test_given_known_widths_when_measure_then_same_lines_as_hangul():
    # given: 한 줄에 한글 10자, 빈칸은 반 글자
    p = hwpx.Para([("가나다라 마바사아자 차", hwpx.Char())], ls=100)
    # when
    height = hwpx.measure(p, 10_000, 1000)
    # then: 4 + 0.5 + 5 = 9.5칸, 「차」는 다음 줄
    assert height == 2000 and p.starts == [0, 11]


def test_given_point_label_cut_at_line_end_when_measure_then_moves_whole():
    # given
    p = hwpx.Para([("가나다라마바 ", hwpx.ASK), ("알맞은", hwpx.ASK), (" [2.1점]", hwpx.ASK)], ls=100, mark="[2.1점]")
    # when
    hwpx.measure(p, 12_000, 1000)
    # then
    assert p.snap and p.starts[-1] == 11


def test_given_short_middle_long_options_when_options_then_five_three_one_per_row():
    # given
    rows = lambda word: len(hwpx.options([word] * 5))
    # when / then
    assert (rows("go"), rows("purpose"), rows("the value of finding one's own way home")) == (1, 2, 5)


def test_given_answer_mode_when_build_then_answers_and_reasons():
    # given / when
    text = section(hwpx.build(english(), True))
    # then
    assert "정답과 해설" in text and "Habits shape the day." in text and "더할 낱말은 shape다." in text


def test_given_server_entry_when_hwpx_then_base64():
    # given / when
    out = serve.build_hwpx({**english(), "hwpx": "exam"})
    # then
    assert out["problems"] == [] and out["data"].startswith("UEsDB")


@pytest.mark.parametrize("src, wide, high", [
    ("a=2", 2.125, 1.02), ("y=10x", 3.147, 1.02), (r"\frac{1}{8}", 1.0, 2.345), (r"m-4", 2.325, 1.02), (r"x^6", .9, 1.19),
    (r"\frac{x^2-1}{x-1}", 2.95, 2.5), (r"\sum_{k=1}^{5}a_k", 2.35, 2.69), (r"f(x)=\frac{x^2-1}{x-1}", 6.1, 2.5)])
def test_given_formula_when_equation_then_size_like_hangul(src, wide, high):
    # given / when: 한글이 저장한 폭·높이(글자 크기 1 기준)
    made = hwpx.equation(src)
    # then: 좁으면 뒤 글자와 겹치고 너무 넓으면 벌어진다
    assert wide - .05 <= made.w <= wide + .4 and abs(made.h - high) < .2


def test_given_listed_box_when_measure_then_second_line_starts_under_first_word():
    # given
    box = hwpx.box(hwpx.paras("(a) short\n(b) " + "a much longer line that turns " * 3))
    # when
    hwpx.measure(box, 9000, 1000)
    # then: (b)와 빈칸의 폭 = 333 + 500 + 333 + 500
    item = box.table.rows[0][0].paras[1]
    assert (item.align, item.indent) == ("LEFT", -1666) and len(item.lines) > 1


def test_given_single_marker_when_box_then_paragraph_is_kept():
    # given / when
    box = hwpx.box(hwpx.paras("(a) only one"))
    # then
    assert box.table.rows[0][0].paras[0].indent == 0


def test_given_answer_mode_when_build_then_answer_bar_and_labels_are_coloured():
    # given / when
    made = hwpx.build(english(), True)
    with zipfile.ZipFile(io.BytesIO(made["data"])) as z:
        head = z.read("Contents/header.xml").decode()
    # then
    assert f'faceColor="{hwpx.NAVY}"' in head and f'textColor="{hwpx.TONE["해설"]}"' in head
    assert "해설 " in section(made) and "오답 " in section(made)
