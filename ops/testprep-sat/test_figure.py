import unittest, xml.dom.minidom as xml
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

    def test_rejects_code_and_points_outside(self):
        # given
        outside = {"type": "xy", "x": [0, 4, 1], "y": [0, 4, 1], "items": [{"points": [[9, 9]]}]}
        # when, then
        with self.assertRaises(ValueError): function("__import__('os')")
        with self.assertRaises(ValueError): svg(outside)

if __name__ == "__main__": unittest.main()
