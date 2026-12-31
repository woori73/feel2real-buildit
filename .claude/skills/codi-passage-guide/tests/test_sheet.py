"""여러 지문을 한 벌로 묶기 시험 (given/when/then)."""
import copy
import json
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "scripts"))
import serve  # noqa: E402
import sheet  # noqa: E402

GUIDE = json.loads((HERE / "sample.json").read_text(encoding="utf-8"))
SAMPLE = json.loads((HERE / "sample_pack.json").read_text(encoding="utf-8"))


def q(i, stem="다음 글의 주제는?", **more):
    out = {"id": str(i), "pattern": "a", "points": 2, "stem": stem, "options": list("abcde"), "answer": 2, "why": "까닭"}
    return {**out, "text": f"글 {i}", **more}


def written(i):
    return {"id": f"서답 {i}", "pattern": "a", "points": 5, "stem": "쓰시오.", "answer": "a", "why": "까닭"}


def test_given_lead_when_reading_ids_then_choice_and_written_split():
    # given / when / then
    assert sheet.lead_ids("[선택형 1~3, 6, 서답형 2] 다음 글을") == {"1", "2", "3", "6", "서답 2"}


def test_given_numbers_when_joining_then_ranges():
    # given / when / then
    assert sheet.spans([1, 2, 3, 6]) == "1~3, 6"


def test_given_two_passages_when_combined_then_renumbered_and_written_last():
    # given
    a = {"lead": "[1~2] 다음 글을 읽으시오.", "passage": "A", "questions": [q(1), q(2), written(1), q(3, "[1~2]의 글을 요약하면?")]}
    b = {"lead": "[1] 다음 글을 읽으시오.", "passage": "B", "questions": [q(1, "윗글의 제목은?"), q(2, "다음 빈칸은?")]}
    # when
    groups, tail, order, problems = sheet.combine([{"pack": a}, {"pack": b, "questions": ["1", "2"]}])
    # then
    assert problems == []
    assert [x["id"] for x in order] == ["1", "2", "3", "4", "5", "서답 1"] and tail[0]["id"] == "서답 1"
    assert groups[0][0]["lead"].startswith("[1~2]") and groups[1][0]["lead"].startswith("[4]")
    assert order[2]["stem"] == "[1~2]의 글을 요약하면?"
    assert a["questions"][3]["id"] == "3"


def test_given_missing_id_repeat_and_wrong_points_when_combined_then_told():
    # given
    a = {"lead": "[1] 글", "passage": "A", "questions": [q(1), q(2)]}
    # when
    problems = sheet.combine([{"pack": a, "questions": ["2", "9"]}, {"pack": copy.deepcopy(a), "questions": ["2"]}], [1])[3]
    # then
    assert len(problems) == 3


def test_given_saved_pack_when_building_sheet_then_page_with_count():
    # given
    d = {"title": "2과 모의", "profile": SAMPLE["profile"], "items": [{"guide": GUIDE, "pack": SAMPLE["pack"]}]}
    # when
    out = serve.build_sheet(copy.deepcopy(d))
    # then
    assert out["problems"] == [] and out["count"] == len(SAMPLE["pack"]["questions"])
    assert out["total"] == round(sum(x["points"] for x in SAMPLE["pack"]["questions"]), 1)
    assert "2과 모의" in out["workbookHtml"] and "인쇄 · PDF 저장" in out["workbookHtml"]
