import build_inquiry_math as m


def test_given_topics_when_formulas_then_collected_once_from_every_field():
    # given
    topics = [{"line": "$x$와 $y^2$", "points": ["[[$x$]]"], "ox": [{"text": "$z$", "right": True}]}]
    # when / then
    assert m.formulas(topics) == ["x", "y^2", "z"]
    assert m.strings({"a": ["b", {"c": "d"}], "e": 1}) == ["b", "d"]


def test_given_formula_when_convert_then_mathml_without_namespace():
    # given / when
    out = m.convert([{"line": "$x^2$"}])["x^2"]
    # then
    assert out.startswith("<math>") and "<msup>" in out and "xmlns" not in out
