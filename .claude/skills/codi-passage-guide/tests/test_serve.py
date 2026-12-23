"""서버용 입구 시험 (given/when/then)."""
import copy
import json
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "scripts"))
import serve  # noqa: E402

GUIDE = json.loads((HERE / "sample.json").read_text(encoding="utf-8"))
SAMPLE = json.loads((HERE / "sample_pack.json").read_text(encoding="utf-8"))


def data(**more):
    return copy.deepcopy({"guide": GUIDE, "profile": SAMPLE["profile"], "pack": SAMPLE["pack"], **more})


def test_given_guide_only_when_build_then_only_guide_page():
    # given / when
    out = serve.build(copy.deepcopy({"guide": GUIDE}))
    # then
    assert out["problems"] == [] and out["workbookHtml"] is None
    assert "인쇄 · PDF 저장" in out["guideHtml"] and "width=751" in out["guideHtml"]


def test_given_full_data_when_build_then_both_pages():
    # given / when
    out = serve.build(data())
    # then
    assert out["problems"] == [] and "기출예상문제" in out["workbookHtml"]


def test_given_one_question_edited_when_build_then_only_that_question_reported():
    # given
    d = data(before=copy.deepcopy(SAMPLE["pack"]))
    d["pack"]["questions"][0]["why"] = "1번 문장의 뜻과 같다."
    # when
    out = serve.build(d)
    # then
    assert out["changed"] == ["1번 문항"]


def test_given_passage_differs_when_build_then_no_page():
    # given
    d = data()
    d["guide"]["passage"] += " More."
    # when
    out = serve.build(d)
    # then
    assert out["problems"] and "guideHtml" not in out


def test_given_no_profile_or_story_when_build_then_reason():
    # given
    no_profile, story = data(profile=None), data()
    story["guide"]["kind"] = "story"
    # when / then
    assert any("출제 방식" in p for p in serve.build(no_profile)["problems"])
    assert any("해설서만" in p for p in serve.build(story)["problems"])


def test_given_script_in_every_text_when_build_then_shown_as_text():
    # given
    bad = "<img src=x onerror=alert(1)>"
    d = data()
    q = d["pack"]["questions"][0]
    q["text"] = q["stem"] = q["each"] = q["why"] = d["pack"]["lead"] = d["profile"]["school"] = d["guide"]["gist"] = bad
    q["id"] = '1"' + bad
    q["note"] = bad
    # when
    out = serve.build(d)
    # then
    assert out["problems"] == []
    assert "<img" not in out["guideHtml"] + out["workbookHtml"]
    assert "<u>Small habits</u>" in out["workbookHtml"]


def test_given_missing_field_when_run_as_program_then_reason_not_crash():
    # given
    d = data()
    del d["pack"]["choices"]
    # when
    run = subprocess.run([sys.executable, str(HERE.parent / "scripts/serve.py")], input=json.dumps(d),
                         capture_output=True, text=True, check=True)
    # then
    assert json.loads(run.stdout)["problems"] == ["빠진 칸: choices"]
