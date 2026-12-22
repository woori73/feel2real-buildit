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


def test_blanks_stem_and_legend_follow_exam_style():
    # given 빈칸과 놓치기 쉬운 말이 든 글 / when 시험지 모양으로 바꾸면 / then 기호는 밑줄 안에, 부정어는 밑줄로 나온다
    out = wb.blanks("more (A)______ and (1)______ to ______.")
    assert '<span class="bl">(A)</span>' in out and '<span class="bl">(1)</span>' in out and "bl lo" in out and "__" not in out
    assert "<u>않은</u>" in wb.stem("적절하지 않은 것은?") and "&lt;조건&gt;에</span>" in wb.stem("<조건>에 맞게")
    assert "&lt; 보기 &gt;" in wb.legend("보기", "a")


def test_passage_box_by_kind():
    # given 필기, 제목 상자, 테두리 없는 지문, 글 없음 / when 그리면 / then 종류마다 모양이 다르다
    memo = wb.passage_box({"note": "Lecture Note", "text": "○ title\n• idea\n└ ⓐ detail"})
    assert "<h4>Lecture Note</h4>" in memo and 'class="d1"' in memo and 'class="d2"' in memo
    assert "요약문" in wb.passage_box({"box": "요약문", "text": "a"})
    assert 'class="pas"' in wb.passage_box({"plain": True, "text": "a"})
    assert 'class="box"' in wb.passage_box({"text": "a"}) and wb.passage_box({}) == ""


def test_option_list_puts_pairs_in_columns():
    # given (A)(B) 짝 선택지와 보통 선택지 / when 그리면 / then 짝은 두 칸 표로 놓인다
    assert "<td>(B)</td>" in wb.option_list(["a …… b"] * 5) and "op ab" not in wb.option_list(["long option"] * 5)


def test_answer_space_matches_question_kind():
    # given 고치기, 영작, 낱말 채우기, 보통 서답형 / when 답란을 그리면 / then 알맞은 칸이 나온다
    assert "옳게 고친 것" in wb.answer_space({"fix": [["a", "b"]]})
    assert wb.answer_space({"bank": ["a"], "answer": "I like it."}).count("<i>") == 3
    assert wb.answer_space({"cells": 4}).count('class="k"') == 4
    assert wb.answer_space({"lines": 2}).count("ln") == 2


def test_exam_looks_like_school_paper():
    # given 바른 데이터 / when 문제지를 그리면 / then 머리 표, 두 단, 쪽 번호와 안내가 있다
    pack, guide, profile = load()
    pack["questions"][1]["break"] = True
    out = wb.exam(pack, guide, profile)
    assert out.count('class="cols"') == 2 and "- 뒷면 계속 -" in out and "- 끝 -" in out and "(2/2)쪽" in out
    assert "학교 공식 시험지가 아닙니다" in out and "[서답형1]" in out
    assert "1문항" in wb.exam_head(pack, profile) and "선택형" in wb.exam_head(pack, profile)


def test_multi_answer_question():
    # given 정답이 둘인 「모두」 문항
    pack, guide, profile = load()
    q = pack["questions"][0]
    q.update(pattern="어법", stem="어법상 틀린 것을 모두 고르시오.", answer=[1, 3], wrong={"2": "맞다", "4": "맞다", "5": "맞다"})
    # when / then 검사를 통과하고 정답표에 두 번호가 함께 나온다
    assert wb.keys(q) == [1, 3] and wb.keys({"answer": 2}) == [2]
    assert wb.check_question(q, guide["passage"]) == []
    profile["patterns"].append({"id": "어법", "name": "어법", "evidence": "중간 5번"})
    assert "<b>①③</b>" in wb.answers(pack, guide, profile)
    # when 발문에 개수를 알리는 말이 없으면 / then 알려 준다
    q["stem"] = "어법상 틀린 것은?"
    assert "모두" in "".join(wb.check_question(q, guide["passage"]))


def test_bank_forms_and_three_columns():
    # given 형태를 바꿔 쓰는 배열 영작
    q = {"id": "서답 1", "stem": "배열하시오.", "why": "과거", "bank": ["be", "it", "small"], "forms": {"be": "was"}, "extra": 0,
         "answer": "It was small"}
    # when / then 바꾼 꼴로 맞춰 보고, 바꾸지 않으면 어긋난다
    assert wb.check_question(q, "text") == []
    del q["forms"]
    assert "맞지 않음" in "".join(wb.check_question(q, "text"))
    # given 세 칸 짝 선택지 / when 그리면 / then (C)까지 나온다
    html = wb.option_list(["a …… b …… c"] * 5)
    assert "(C)" in html and "(D)" not in html
    # given 선택지가 지문의 밑줄 번호뿐이면 / then 되풀이해 싣지 않고, 첫 글자 빈칸은 줄이 나뉘지 않는다
    assert wb.option_list(list("①②③④⑤")) == ""
    assert wb.blanks("a m______").startswith('a <span class="nw">m')


def test_exam_without_written_questions():
    # given 서답형이 없는 학교
    pack, guide, profile = load()
    pack["questions"] = pack["questions"][:1]
    profile["rules"] = []
    # when 문제지와 워크북을 만들면 / then 서답형 칸과 채점 기준이 없다
    page = wb.exam(pack, guide, profile)
    assert "서답형" not in page
    book = wb.workbook(pack, guide, profile)
    assert "서답형" not in book and "채점 기준" not in book


def test_given_sentence_box():
    # given 문장 삽입 문항 / when 그리면 / then 주어진 문장이 지문보다 먼저 상자로 나온다
    html = wb.question({"id": "3", "points": 0.9, "stem": "들어갈 곳은?", "given": "Then it rained.", "text": "Sun. ( ① ) Wet.",
                        "plain": True, "options": list("①②③④⑤"), "answer": 3})
    assert html.index("Then it rained.") < html.index("Sun.") and '<div class="box">Then' in html
