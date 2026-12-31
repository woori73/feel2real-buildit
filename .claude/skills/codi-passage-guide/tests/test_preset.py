"""학교 프리셋 시험 (given/when/then)."""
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
import preset  # noqa: E402

PRESET = json.loads((HERE / "sample_preset.json").read_text(encoding="utf-8"))
TEXT = "The quiet garden behind the old school keeps many small secrets from the busy street. " * 11


@pytest.fixture(autouse=True)
def plain_look():
    yield
    hwpx.dress(preset.Look())


def item(n, pattern="주제", **more):
    q = {"id": "1", "pattern": pattern, "points": 2.5, "stem": f"다음 글의 주제로 가장 적절한 것은 무엇인지 고르시오 {n}?", "why": "까닭",
         "options": [f"a fairly long choice number {k} that needs a second line in the column" for k in range(5)], "answer": 2, **more}
    return {"pack": {"lead": "[1] 다음 글을 읽고 물음에 답하시오.", "passage": TEXT, "questions": [q]}}


def exam(n, **layout):
    p = copy.deepcopy(PRESET)
    p["layout"].update(layout)
    return {"title": "시험", "profile": p, "items": [item(k) for k in range(n)]}


def section(made):
    with zipfile.ZipFile(io.BytesIO(made["data"])) as z:
        return z.read("Contents/section0.xml").decode(), z.read("Contents/header.xml").decode()


def texts(xml):
    return [re.sub("<[^>]+>", "", p) for p in re.findall(r"<hp:p .*?</hp:p>", xml, re.S)]


def test_given_sample_when_check_then_no_problem():
    assert preset.check(PRESET) == []


@pytest.mark.parametrize("layout, word", [
    ({"line": "wavy"}, "layout.line"), ({"none": 1}, "없는 칸"), ({"size": 30}, "layout.size"), ({"split": "yes"}, "layout.split"),
    ({"side": 1}, "layout.side"), ({"box": "보기"}, "layout.box"), ({"title": "가\n나"}, "layout.title"), ({"ratio": True}, "layout.ratio")])
def test_given_wrong_layout_when_check_then_names_the_field(layout, word):
    # given / when
    problems = preset.check({**PRESET, "layout": layout})
    # then
    assert len(problems) == 1 and word in problems[0]


def test_given_missing_or_repeated_pattern_when_check_then_reported():
    # given
    p = {**PRESET, "patterns": [{"id": "주제", "name": "주제"}, {"id": "주제", "name": "주제", "evidence": "1번"}], "spec": {"point": [3, 2], "x": 1}}
    # when
    problems = preset.check(p)
    # then
    assert len(problems) == 4


def test_given_exam_unlike_past_paper_when_compare_then_lists_differences():
    # given
    order = [{"id": "1", "pattern": "주제", "points": 5, "options": []}, {"id": "2", "pattern": "주제", "points": 2.2, "options": []}]
    # when
    whole = preset.compare(PRESET, order, ["one two three"], True)
    part = preset.compare(PRESET, order, ["one two three"], False)
    # then
    assert [w for w in ("1번 배점 5점", "3낱말", "선택형 2문항", "배점 합 7.2점", "「글의 주제」 2문항", "서답형 0문항") if not any(w in x for x in whole)] == []
    assert len(part) == 2


def test_given_school_layout_when_build_then_paper_follows_it():
    # given / when
    made = hwpx.build(exam(4))
    xml, head = section(made)
    lines = texts(xml)
    # then
    assert made["problems"] == [] and made["size"] == 10
    assert any("1학기 중간고사 대비 기출예상문제" in t for t in lines) and any("10점" == t for t in lines)
    assert 'type="DOT"' in xml and 'textBorder="PAPER"' in xml and "쪽 중 " in xml and "<hp:header " not in xml
    assert 'rowSpan="2"' not in xml  # 서답형이 없으면 한 줄
    assert made["pages"] > 1 and any("다음 면에 계속" in t for t in lines)
    assert re.search(r'<hh:ratio hangul="90"', head)
    first = next(k for k, t in enumerate(lines) if t.startswith("1. "))
    assert "The quiet garden" in lines[first + 1]  # 발문 다음에 지문


def test_given_point_alone_on_last_line_when_right_then_pushed_to_the_end():
    # given
    hwpx.dress(preset.Look(points="right"))
    p = hwpx.asked("1. ", [("가" * 21, hwpx.ask())], "2.5점", -1300)
    # when
    hwpx.measure(p, hwpx.COL_W, 1000)
    # then
    assert p.pushed and p.tabs and p.jumps[0] > hwpx.COL_W / 2


def test_given_split_layout_when_place_then_only_passages_cross_columns():
    # given
    hwpx.dress(preset.Look(**PRESET["layout"]))
    units = hwpx.read(exam(6))["make"]()
    # when
    cols, split = hwpx.place(units, hwpx.COL_H - 9000, 1000)
    # then
    assert split == [] and len(cols) > 2
    for u in units:
        after = u.paras[[p.flow for p in u.paras].index(True) + 1:]
        assert not any(p.brk for p in after[1:])


def test_given_passage_cut_from_its_options_when_spread_then_column_is_not_overfilled():
    # given: 앞 문항 뒤 간격이 큰데 다음 문항은 지문만 이 단에 남고 선택지는 다음 단으로 넘어간다
    hwpx.dress(preset.Look(split=True, gap="spread"))
    done, near = (hwpx.Unit([hwpx.Para([], prev=100, next=4000, keep=False)], n) for n in ("1", "2"))
    cols = [{"room": 20000, "used": 15000, "units": [done], "full": False, "cut": True},
            {"room": 20000, "used": 3000, "units": [near], "full": False},
            {"room": 20000, "used": 0, "units": [], "full": False}]
    # when
    hwpx.spread(cols)
    # then
    assert 15000 < cols[0]["used"] <= cols[0]["room"]


def test_given_every_gap_and_size_when_build_then_layout_never_stops():
    # given
    looks = [{"split": True, "stemFirst": True, "gap": "spread", "optionGap": o, "size": s, "spacing": 150, "columnGap": 4, "side": 12.2}
             for o in (True, False) for s in (8, 9, 10)]
    for look in looks:
        for n in (3, 6):
            # when
            made = hwpx.build({**exam(n), "profile": {**PRESET, "layout": look}})
            # then
            assert made["problems"] == []


def test_given_default_layout_after_school_layout_when_build_then_nothing_leaks():
    # given
    before = section(hwpx.build({**exam(2), "profile": {**PRESET, "layout": {}}}))[0]
    hwpx.build(exam(2))
    # when
    again = section(hwpx.build({**exam(2), "profile": {**PRESET, "layout": {}}}))[0]
    # then
    assert before == again


def test_given_lead_that_looks_like_a_number_when_build_then_not_counted_twice():
    # given
    d = {**exam(1), "profile": {**PRESET, "layout": {}}}
    d["items"][0]["pack"]["lead"] = "[서답형 1] 다음 글을 읽고 물음에 답하시오."
    q = d["items"][0]["pack"]["questions"][0]
    q.pop("options"), q.update(id="서답 1", answer="글", lines=1)
    # when / then
    assert hwpx.build(d)["problems"] == []


def test_given_passage_reaching_the_column_end_when_place_then_box_after_it_moves_to_next_page():
    # given: 지문이 안내 줄 자리까지 내려오면 그 뒤 묶음은 직접 다음 쪽으로 넘긴다
    hwpx.dress(preset.Look(**PRESET["layout"]))
    units = hwpx.read(exam(1))["make"]()
    line = 1600
    height = sum(hwpx.measure(p, hwpx.COL_W, 1000) for p in units[0].paras[:2])
    filler = hwpx.Unit([hwpx.Para([], prev=hwpx.COL_H - height - line, keep=False)], "빈 자리")
    filler.paras[0].prev -= hwpx.measure(hwpx.Para([]), hwpx.COL_W, 1000)
    page = hwpx.Unit([hwpx.Para([], prev=hwpx.COL_H - 5000, keep=False)], "앞 단")
    # when
    cols, _ = hwpx.place([page, filler, *units], hwpx.COL_H, 1000)
    # then
    after = units[0].paras[2:]
    assert after[0].brk == "page" and len(cols) == 3 and not cols[1]["full"]
