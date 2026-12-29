import re, unittest, xml.dom.minidom as xml
from figure import function, svg

class FigureTest(unittest.TestCase):
    def test_every_type_draws_valid_svg(self):
        # given
        figs = [{"type": "xy", "x": [-4, 4, 1], "y": [-4, 6, 2], "items": [{"fn": "x**2-3"}, {"points": [[1, -2]]}]},
                {"type": "bar", "title": "T", "y": [0, 10, 5], "categories": ["a & b"], "series": [{"name": "s", "values": [3]}]},
                {"type": "dot", "x": [0, 5, 1], "counts": {"3": 2}},
                {"type": "geo", "points": {"A": [0, 3], "B": [0, 0], "C": [4, 0]}, "segments": [["A", "B"], ["B", "C"], ["C", "A"]], "right": [["A", "B", "C"]]}]
        # when
        out = [svg(f) for f in figs]
        # then
        for s in out: self.assertEqual("svg", xml.parseString(s).documentElement.tagName)

    def test_histogram_and_boxplot(self):
        # given
        hist = {"type": "hist", "edges": [0, 10, 20, 30], "counts": [3, 0, 2], "y": [0, 4, 1], "xlabel": "Time"}
        box = {"type": "box", "x": [0, 100, 20], "boxes": [{"name": "A", "five": [10, 30, 40, 55, 80], "out": [97]}]}
        # when
        drawn = [svg(hist), svg(box)]
        # then 0인 칸은 막대가 없고, 상자 하나와 이상점 하나가 있다
        self.assertEqual(2, drawn[0].count('stroke-width="1"/>'))
        self.assertEqual((1, 1), (drawn[1].count("<rect x"), drawn[1].count("<circle")))
        for s in drawn: xml.parseString(s)

    def test_histogram_and_boxplot_reject_bad_values(self):
        # given 너비가 다른 칸, 차례가 틀린 다섯 수
        bad = [{"type": "hist", "edges": [0, 10, 25], "counts": [3, 2], "y": [0, 4, 1]},
               {"type": "box", "x": [0, 100, 20], "boxes": [{"name": "A", "five": [10, 40, 30, 55, 80]}]}]
        # when / then
        for f in bad:
            with self.assertRaises(ValueError): svg(f)

    def test_arrows_and_particles(self):
        # given 힘 화살표 하나와 원자 셋
        force = {"type": "geo", "points": {"A": [0, 0], "B": [0, -4], "C": [6, 0]}, "names": [], "segments": [["A", "C"]], "arrows": [["A", "B"]]}
        box = {"type": "particles", "boxes": [{"name": "Before", "atoms": [[20, 30, "X"], [30, 30, "Y"], [60, 70, "X"]]}], "key": {"X": "H", "Y": "Cl"}}
        # when
        drawn = [svg(force), svg(box)]
        # then
        self.assertEqual(1, drawn[0].count("<polygon")); self.assertEqual(3 + 2, drawn[1].count("<circle"))
        for s in drawn: xml.parseString(s)
        with self.assertRaises(ValueError): svg({**box, "boxes": [{"name": "", "atoms": [[99, 1, "X"]]}]})

    def test_unlabelled_axes_get_x_and_y(self):
        # given 이름 없는 축과 이름 있는 축
        # given 가로는 0부터, 세로는 음수까지인 측정 그래프 when 그리면 then 가로 숫자가 모두 맨 아래 한 줄에 놓인다
        low = svg({"type": "xy", "x": [0, 3, 1], "y": [-2, 2, 1], "xlabel": "d", "ylabel": "E", "items": [{"fn": "x-2"}]})
        rows = re.findall(r'<text x="[\d.]+" y="([\d.]+)" font-size="11" text-anchor="middle"[^>]*>3<', low)
        self.assertTrue(rows and all(float(y) > 200 for y in rows), low[:900])
        plain = {"type": "xy", "x": [-2, 2, 1], "y": [-2, 2, 1], "items": [{"fn": "x"}]}
        named = {**plain, "xlabel": "Age", "ylabel": "Height"}
        # when / then
        self.assertIn(">x</text>", svg(plain)); self.assertIn(">y</text>", svg(plain))
        self.assertNotIn(">x</text>", svg(named)); self.assertNotIn(">y</text>", svg(named))

    def test_short_axis_names_stay_upright(self):
        # given 변수 하나로 된 축 이름
        f = {"type": "xy", "x": [0, 4, 1], "y": [0, 4, 1], "xlabel": "t", "ylabel": "f'", "items": [{"fn": "x"}]}
        # when
        out = svg(f)
        # then
        self.assertIn(">t</text>", out); self.assertNotIn("rotate(-90)", out)

    def test_rejects_code_and_points_outside(self):
        # given
        outside = {"type": "xy", "x": [0, 4, 1], "y": [0, 4, 1], "items": [{"points": [[9, 9]]}]}
        # when, then
        with self.assertRaises(ValueError): function("__import__('os')")
        with self.assertRaises(ValueError): svg(outside)

if __name__ == "__main__": unittest.main()
