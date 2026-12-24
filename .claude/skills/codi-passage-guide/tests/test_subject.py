"""과목 판(수식·그래프·도형·표·문항) 시험 (given/when/then)."""
import base64
import json
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

import pytest

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "scripts"))
import subject  # noqa: E402
import tex  # noqa: E402

SAMPLE = json.loads((HERE / "sample_subject.json").read_text(encoding="utf-8"))
DOT = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==")


@pytest.mark.parametrize("src, piece", [
    (r"\frac{1}{2}", "<mfrac>"), (r"\sqrt[3]{16}", "<mroot>"), (r"\int_0^2 x\,dx", "∫"), (r"\lim_{x\to 0} f(x)", "lim"),
    (r"\sum_{k=1}^{n} k", "∑"), (r"\begin{cases}x&(x\ge0)\\-x&(x<0)\end{cases}", "cases"), (r"\begin{pmatrix}1&2\\3&4\end{pmatrix}", "<mtable"),
    (r"\ce{SO4^2-}", "<msubsup>"), (r"\ce{2H2 + O2 -> 2H2O}", "→"),
])
def test_given_math_or_chemistry_when_converted_then_well_formed_mathml(src, piece):
    # given / when
    out = tex.mathml(src)
    # then
    ET.fromstring(out)
    assert piece in out


@pytest.mark.parametrize("bad", [r"\nosuch{x}", r"\frac{1}", r"{x", r"\begin{tikz}x\end{tikz}"])
def test_given_unsupported_formula_when_converted_then_refused(bad):
    # given / when / then
    with pytest.raises(tex.TexError):
        tex.mathml(bad)


def test_given_odd_dollar_when_inline_then_refused():
    # given / when / then
    with pytest.raises(tex.TexError):
        tex.inline("값은 $x 이다")


def test_given_key_word_when_blank_then_hidden_else_marked():
    # given
    text = "[[응고화]]와 <b>"
    # when / then
    assert "<mark>응고화</mark>" in subject.rich(text) and "&lt;b&gt;" in subject.rich(text)
    assert "응고화" not in subject.rich(text, True)


def test_given_graph_expression_when_not_plain_math_then_refused():
    # given / when / then
    assert subject.formula("x**2 - 1")(3) == 8
    for bad in ("__import__('os')", "x.real", "[x]", "y + 1"):
        with pytest.raises(ValueError):
            subject.formula(bad)


def test_given_every_graph_part_when_drawn_then_well_formed_svg():
    # given
    g = {"x": [-1, 3], "y": [-1, 5], "curves": ["x**2"], "areas": [{"top": "x**2", "x": [0, 2]}], "points": [[2, 4, "P"]],
         "lines": [{"p": [[2, 0], [2, 4]], "dash": 1}], "bars": [{"x": 1, "y": 2}], "xt": [[2, "2"]], "yt": [[4, "4"]], "texts": [[0, 3, "a<b"]]}
    # when
    root = ET.fromstring(subject.graph(g))
    # then
    assert root.tag == "svg" and len(root.findall("circle")) == 1


def test_given_triangle_when_drawn_then_shape_keeps_ratio_and_labels():
    # given
    g = {"pts": {"A": [0, 3], "B": [0, 0], "C": [4, 0], "O": [2, 1.5]}, "seg": ["ABCA"], "circle": [["O", 2.5]], "right": ["ABC"],
         "angle": [["ACB", "θ"]], "len": [["AB", "3"]], "hide": ["O"], "fill": ["ABC"], "dash": ["AO"], "dot": ["A"]}
    # when
    root = ET.fromstring(subject.shape(g))
    # then
    assert [t.text for t in root.findall("text")] == ["θ", "3", "A", "B", "C"]
    a, b, c, _ = [tuple(map(float, p.split(","))) for p in root.findall("polyline")[0].get("points").split()]
    assert (c[0] - b[0]) / (b[1] - a[1]) == pytest.approx(4 / 3, abs=.01)


def test_given_unknown_point_when_drawn_then_told():
    # given / when / then
    with pytest.raises(ValueError):
        subject.shape({"pts": {"A": [0, 0], "B": [1, 0]}, "seg": ["AZ"]})


def test_given_picture_when_inside_folder_then_embedded_else_refused(tmp_path):
    # given
    (tmp_path / "in").mkdir()
    (tmp_path / "in" / "a.png").write_bytes(DOT)
    (tmp_path / "out.png").write_bytes(DOT)
    # when / then
    assert "data:image/png;base64," in subject.picture("a.png", tmp_path / "in")
    for bad in ("../out.png", "none.png", "a.svg"):
        with pytest.raises(ValueError):
            subject.picture(bad, tmp_path / "in")


def test_given_broken_question_when_checked_then_every_problem_told():
    # given
    d = {**SAMPLE, "exam": {"items": [{"ask": "?", "options": list("aabcd"), "answer": "3", "why": ["까닭"]}, {"ask": "?", "answer": "답", "why": ["까닭"]},
                                      {"ask": "?", "lines": 2, "answer": "답", "why": []}]}}
    # when / then
    assert len(subject.check(d)) == 5


def test_given_sample_when_built_then_four_parts_and_no_outside_link():
    # given / when
    page = subject.document(SAMPLE)
    # then
    assert page.count('<section class="sj') == 4 and "Codi Math" in page
    assert "http" not in page.replace("http://www.w3.org", "")


def test_given_wiki_topic_when_converted_then_guide_shows_and_workbook_hides():
    # given
    t = {"title": "정의", "line": "한 줄", "points": ["[[중립]]을 지킨다"], "table": [["비교", "가"], ["국가", "작다"], ["개인", "크다"]],
         "traps": ["주의"], "ox": [{"text": "맞다", "right": True, "why": "까닭"}]}
    # when
    guide, work, key = subject.from_topic(t)
    draw = lambda blocks: "".join(subject.block(b, HERE) for b in blocks)
    # then
    assert "중립" in draw(guide) and "중립" not in draw(work) and "중립" in draw(key)


def test_given_cli_when_run_then_file_or_reason(tmp_path):
    # given
    good, bad, out = tmp_path / "g.json", tmp_path / "b.json", tmp_path / "o.html"
    good.write_text(json.dumps(SAMPLE), encoding="utf-8")
    bad.write_text("{}", encoding="utf-8")
    run = lambda f: subprocess.run([sys.executable, str(HERE.parent / "scripts" / "subject.py"), str(f), "-o", str(out)], capture_output=True, text=True, encoding="utf-8")
    # when / then
    assert run(good).returncode == 0 and out.exists()
    assert run(bad).returncode == 1 and "빠진 칸" in run(bad).stderr


def test_given_try_block_when_drawn_then_numbered_with_room():
    # given / when
    out = subject.block({"try": {"items": ["$x+1$을 구하시오.", "둘째"], "room": 90}}, HERE)
    # then
    assert "--h:90px" in out and "<b>2.</b> 둘째" in out and "<math" in out


def test_given_expression_options_when_drawn_then_not_five_columns():
    # given
    q = {"ask": "식은?", "options": ["$-5x-7$", "$-x+9$", "$-x-7$", "$-5x+9$", "$-5x+5$"]}
    # when / then
    assert "--c:3" in subject.question(1, q, HERE)


def test_given_comma_after_formula_when_drawn_then_kept_on_same_line():
    # given / when
    out = subject.rich("상수 $a$, $b$의 값")
    # then
    assert "</math>,</span>" in out and "</math>의</span>" in out


def test_given_concept_drills_when_built_then_answers_only_in_key():
    # given / when
    parts = subject.document(SAMPLE).split('<section class="sj')
    work, key = parts[2], parts[4]
    # then
    assert "막힘없이" in work and "쓸 개념" in work and "②" in work
    assert "중근을 가진다" not in work and "구간마다 나누어" not in work
    assert "<b>② 정적분과 넓이</b>" in key and "중근을 가진다" in key and "구간마다 나누어" in key


@pytest.mark.parametrize("block, told", [
    ({"pick": {"from": ["가", "나"], "items": [{"ask": "?", "answer": ["가"], "why": "."}, {"ask": "?", "answer": ["나"], "why": "."}]}}, "개념 3~10개"),
    ({"pick": {"from": ["가", "나", "다"], "items": [{"ask": "?", "answer": ["라"], "why": "."}, {"ask": "?", "answer": ["나"], "why": "."}]}}, "1번: answer"),
    ({"pick": {"from": ["가", "나", "다"], "items": [{"ask": "?", "answer": ["가"], "why": "."}, {"ask": "?", "answer": ["나"]}]}}, "2번: 문제나"),
    ({"pick": {"from": ["가", "나", "다"], "items": [{"ask": "?", "answer": ["가"], "why": "."}, {"ask": "!", "answer": ["가"], "why": "."}]}}, "섞어야"),
    ({"recall": [{"topic": "주제"}]}, "백지 설명 1번"),
])
def test_given_broken_concept_drill_when_checked_then_told(block, told):
    # given
    d = {**SAMPLE, "workbook": [block]}
    # when
    problems = subject.check(d)
    # then
    assert len(problems) == 1 and told in problems[0]


def test_given_workbook_without_drills_when_checked_then_still_passes():
    # given
    d = {**SAMPLE, "workbook": SAMPLE["workbook"][:2], "wbkey": None}
    # when / then
    assert subject.check(d) == [] and "워크북 정답" not in subject.document(d)
