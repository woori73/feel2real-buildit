import copy
import json
import sys
from pathlib import Path

HERE = Path(__file__).parent
sys.path.insert(0, str(HERE.parent / "scripts"))
import render  # noqa: E402

SAMPLE = json.loads((HERE / "sample.json").read_text(encoding="utf-8"))


def sample():
    return copy.deepcopy(SAMPLE)


def test_plain_and_squash():
    # given 표시가 든 영어 / when 표시를 지우면 / then 원문만 남는다
    assert render.squash(render.plain("<<However>>,  [they **grow** {{slowly}}].")) == "However, they grow slowly."


def test_check_passes_sample():
    # given 바른 데이터 / when 검사하면 / then 문제가 없다
    assert render.check(sample()) == []


def test_check_reports_missing_field():
    # given 어휘 칸이 없는 데이터
    d = sample()
    del d["vocab"]
    # when 검사하면 / then 빠진 칸을 알려 준다
    assert render.check(d) == ["빠진 칸: vocab"]


def test_check_finds_changed_word():
    # given 원문과 낱말 하나가 다른 분석
    d = sample()
    d["sentences"][1]["chunks"][0]["en"] = "<<However>>, they **grew** slowly."
    # when / then
    assert any("원문과 다름" in m and "grew" in m for m in render.check(d))


def test_check_finds_broken_references_and_answers():
    # given 없는 문장 번호, 근거 없는 요소, 선택지에 없는 답, 닫히지 않은 표시
    d = sample()
    d["grammar"][0]["s"] = 9
    d["exam"][0]["why"] = ""
    d["quiz"][0]["a"] = "shaped"
    d["sentences"][1]["chunks"][0]["en"] = "<<However>>, they **grow slowly."
    # when
    out = "\n".join(render.check(d))
    # then
    for word in ("없는 문장 번호 9", "근거 없음", "선택지에 없음", "닫히지 않음"):
        assert word in out


def test_english_marks_and_escapes():
    # given 표시와 특수문자 / when 바꾸면 / then 표시만 태그가 된다
    out = render.english("<<But>> [a < b **is** {{x}}]")
    assert '<span class="sig">But</span>' in out and "a &lt; b" in out
    assert '<b class="v">is</b>' in out and '<mark class="x">x</mark>' in out
    assert out.count('class="br"') == 2


def test_span():
    # given 범위 글자 / when 풀면 / then 문장 번호 목록이다
    assert render.span("4~7") == [4, 5, 6, 7] and render.span("8") == [8]


def test_check_finds_flow_gap():
    # given 2번 문장이 빠진 흐름
    d = sample()
    d["flow"].pop()
    # when / then
    assert any("글의 흐름" in m for m in render.check(d))


def story():
    return {"kind": "story", "source": "자체 제작", "type": "이야기", "title_ko": "비", "title_en": "Rain", "gist": "함께 쓴 우산",
            "passage": "Mina saw Jun. She waved.", "people": [{"name": "Mina", "desc": "학생"}],
            "sentences": [{"n": 1, "en": "Mina saw Jun.", "ko": "미나는 준을 보았다."}, {"n": 2, "en": "{{She}} waved.", "ko": "손을 흔들었다."}],
            "plot": [{"part": "(A)", "range": "1~2", "title": "만남", "text": "인사", "mood": "반가움"}],
            "refer": [{"word": "She", "s": 2, "who": "Mina", "why": "본 사람"}],
            "facts": [{"q": "미나는 준을 못 보았다.", "ok": False, "s": 1, "why": "보았다"}], "vocab": [{"en": "wave", "ko": "손을 흔들다"}]}


def test_long_passage_skips_quiz_and_moves_translation():
    # given 확인 문제가 없는 긴 지문
    d = sample()
    del d["quiz"]
    assert render.check(d) == ["빠진 칸: quiz"]
    d["kind"] = "long"
    # when / then 검사를 통과하고, 해석은 2쪽에 있으며, 확인 문제가 없다
    assert render.check(d) == []
    out = render.page(d)
    assert "확인 문제" not in out and out.index("side back") < out.index("글의 흐름과 전문 해석")


def test_story_page_focuses_on_content():
    # given 이야기 지문 / when 그리면 / then 어법 대신 줄거리·지칭·내용 확인이 나온다
    assert render.check(story()) == []
    out = render.page(story())
    for title in ("등장인물", "줄거리와 심경 변화", "누구를 가리키나", "내용 확인"):
        assert title in out
    assert "구문·어법" not in out and "×" in out


def test_check_story_finds_errors():
    # given 표시 없는 지칭, 빠진 범위, 달라진 원문, 없는 문장 번호
    d = story()
    d["sentences"][1]["en"] = "She waves."
    d["plot"][0]["range"] = "1"
    d["facts"][0]["s"] = 7
    # when
    out = "\n".join(render.check_story(d))
    # then
    for word in ("원문과 다름", "줄거리", "표시가 없음", "없는 문장 번호 7"):
        assert word in out


def test_same_text_vocab_head():
    # given / when / then 같은 원문은 통과, 번호가 어긋나면 알려 주고, 제목·어휘는 값을 담는다
    d = sample()
    assert render.same_text(d, d["passage"]) == []
    d["sentences"][0]["n"] = 5
    assert any("차례" in m for m in render.same_text(d, d["passage"]))
    assert "notice" in render.vocab(d) and "작은 습관의 힘" in render.head(d, "")


def test_num_and_section():
    # given 값 / when 그리면 / then 정해진 모양이다
    assert render.num(3) == '<span class="n">3</span>'
    assert render.numbered(3, '<mark class="x">She</mark> ran') == (
        '<span class="nw"><span class="n">3</span><mark class="x">She</mark></span> ran')
    assert render.section("어휘", "x", "keep") == '<section class="keep"><h2>어휘</h2>x</section>'


def test_page_and_document_have_all_sections():
    # given 지문 두 개 / when 문서로 만들면 / then 다섯 부분이 지문마다 있다
    out = render.document([sample(), sample()])
    for title in ("글의 흐름과 전문 해석", "구문·어법", "내신에 나올 요소", "어휘", "확인 문제"):
        assert out.count(f"<h2>{title}</h2>") == 2
    assert render.page(sample()).startswith("<article>")


def test_main_writes_only_valid_data(tmp_path):
    # given 바른 파일과 잘못된 파일
    good, bad, out = tmp_path / "g.json", tmp_path / "b.json", tmp_path / "o.html"
    good.write_text(json.dumps(sample()), encoding="utf-8")
    d = sample()
    d["passage"] += " More."
    bad.write_text(json.dumps(d), encoding="utf-8")
    # when 잘못된 파일이 섞이면 / then 만들지 않는다
    assert render.main([str(good), str(bad), "-o", str(out)]) == 1 and not out.exists()
    # when 바른 파일만 주면 / then 만든다
    assert render.main([str(good), "-o", str(out)]) == 0 and "작은 습관의 힘" in out.read_text(encoding="utf-8")
