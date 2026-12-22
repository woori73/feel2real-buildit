import copy
import json
import sys
from pathlib import Path

HERE = Path(__file__).parent
sys.path.insert(0, str(HERE.parent / "scripts"))
import workbook as wb  # noqa: E402

GUIDE = json.loads((HERE / "sample.json").read_text(encoding="utf-8"))
SET = json.loads((HERE / "sample_pack.json").read_text(encoding="utf-8"))


def load():
    return copy.deepcopy(SET["pack"]), copy.deepcopy(GUIDE), copy.deepcopy(SET["profile"])


def test_words_and_bare():
    # given 기호가 든 글 / when 정리하면 / then 낱말과 본문만 남는다
    assert wb.words("Small habits, don't!") == ["small", "habits", "don't"]
    assert wb.bare("ⓐ<u>Small</u> (a)<u>habits</u>") == "Small habits"


def test_check_passes_sample():
    # given 바른 데이터 / when 검사하면 / then 문제가 없다
    assert wb.check(*load()) == []


def test_check_finds_mismatch_with_school_and_passage():
    # given 학교 구성과 다르고, 본문과 다르며, 없는 문장을 가리키는 데이터
    pack, guide, profile = load()
    profile["recipe"] = ["요약문"]
    pack["passage"] = "Another text."
    pack["rebuild"] = [9]
    pack["choices"][0]["right"] = "shaped"
    # when
    out = "\n".join(wb.check(pack, guide, profile))
    # then
    for word in ("출제 구성", "본문과 다름", "없는 문장 번호 9", "한 번만"):
        assert word in out


def test_check_question_finds_errors():
    # given 어휘 정답이 ①이고 까닭이 모자라며 금지어가 있는 문항, 낱말이 어긋난 영작
    pack, guide, _ = load()
    choice, writing = pack["questions"]
    choice.update(pattern="어휘", answer=1, stem="원문과 같은 것은?")
    writing["bank"].append("extra")
    writing["fix"] = [["missing", "found"]]
    writing["text"] = "Small habits."
    # when
    a = "\n".join(wb.check_question(choice, guide["passage"]))
    b = "\n".join(wb.check_question(writing, guide["passage"]))
    # then
    assert "①일 수 없음" in a and "원문" in a and "까닭" in a
    assert "맞지 않음" in b and "찾을 수 없음" in b


def test_changed_lists_only_edited_items():
    # given 한 문항만 고친 데이터 / when 비교하면 / then 그 문항만 나온다
    old, _, _ = load()
    new = copy.deepcopy(old)
    new["questions"][1]["points"] = 5
    assert wb.changed(old, new) == ["서답 1번 문항"]
    assert wb.changed(old, old) == []


def test_shuffled_is_stable_and_complete():
    # given 문장 / when 섞으면 / then 낱말은 그대로이고 언제나 같은 순서다
    a = wb.shuffled("Small habits shape the day.")
    assert sorted(a) == ["day", "habits", "shape", "small", "the"] and a == wb.shuffled("Small habits shape the day.")


def test_pages_hide_answers_from_students():
    # given 바른 데이터 / when 쪽을 그리면 / then 정답은 해설 쪽에만 있다
    args = load()
    assert "4단계 서답형 연습" in wb.workbook(*args) and "부분 점수" in wb.workbook(*args)
    assert "예상문제" in wb.exam(*args) and "Habits shape the day." not in wb.exam(*args)
    out = wb.answers(*args)
    assert "Habits shape the day." in out and "중간 1번" in out
    assert wb.document(*args).count("<article>") == 3


def test_question_and_head():
    # given 짧은 선택지 / when 그리면 / then 한 줄로 놓이고 배점이 보인다
    pack, guide, _ = load()
    q = pack["questions"][0]
    q["options"] = ["1개", "2개", "3개", "4개", "5개"]
    assert 'class="op sh"' in wb.question(q) and "2.5점" in wb.question(q)
    assert "작은 습관의 힘" in wb.head(guide, "워크북", "")


def test_main_writes_html_and_reports_change(tmp_path, capsys):
    # given 저장된 데이터 / when 실행하면 / then HTML을 만들고 달라진 곳을 알린다
    pack, guide, profile = load()
    for name, d in (("p", pack), ("g", guide), ("s", profile)):
        (tmp_path / f"{name}.json").write_text(json.dumps(d), encoding="utf-8")
    p = str(tmp_path / "p.json")
    argv = [p, "--guide", str(tmp_path / "g.json"), "--profile", str(tmp_path / "s.json"), "-o", str(tmp_path / "o.html")]
    assert wb.main([*argv, "--before", p]) == 0
    assert (tmp_path / "o.html").exists() and "달라진 곳: 없음" in capsys.readouterr().out
    # when 틀린 데이터면 / then 만들지 않는다
    pack["rebuild"] = [9]
    (tmp_path / "p.json").write_text(json.dumps(pack), encoding="utf-8")
    assert wb.main(argv) == 1
