"""render_chalk.py 단위 테스트 (given/when/then). 실행: python -m unittest scripts/lecture/test_render_chalk.py"""
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import render_chalk as rc  # noqa: E402


def first_existing(paths):
    return next((p for p in paths if os.path.exists(p)), None)


class LengthWarningTest(unittest.TestCase):
    def test_given_actual_within_20_percent_when_checked_then_no_warning(self):
        # given 계획 20초, 실제 24초(정확히 20%)
        # when
        warning = rc.length_warning(20, 24.0)
        # then
        self.assertIsNone(warning)

    def test_given_actual_over_20_percent_when_checked_then_warns_with_percent(self):
        # given 계획 20초, 실제 25초(25%)
        # when
        warning = rc.length_warning(20, 25.0)
        # then
        self.assertIsNotNone(warning)
        self.assertIn("25%", warning)

    def test_given_zero_plan_when_checked_then_no_warning(self):
        # given + when + then
        self.assertIsNone(rc.length_warning(0, 10.0))


class FontTest(unittest.TestCase):
    def test_given_no_font_files_when_finding_then_stops_render(self):
        # given 존재하지 않는 경로만
        with tempfile.TemporaryDirectory() as d:
            missing = [os.path.join(d, "none.ttf")]
            # when + then
            with self.assertRaises(SystemExit) as stop:
                rc.find_font_path(candidates=missing)
            self.assertIn("한글 글꼴", str(stop.exception.code))

    def test_given_font_without_hangul_when_finding_then_stops_render(self):
        # given 한글이 없는 글꼴(DejaVu·Arial 등)만 있음
        latin = first_existing(["/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", "C:/Windows/Fonts/arial.ttf"])
        if not latin:
            self.skipTest("라틴 전용 글꼴 없음")
        # when + then
        with self.assertRaises(SystemExit):
            rc.find_font_path(candidates=[latin])

    def test_given_hangul_font_when_finding_then_returns_its_path(self):
        # given
        hangul = first_existing(rc.HANGUL_FONTS)
        if not hangul:
            self.skipTest("이 기기에 한글 글꼴 없음")
        # when
        found = rc.find_font_path()
        # then
        self.assertTrue(os.path.exists(found))
        self.assertTrue(rc.has_hangul(rc.ImageFont.truetype(found, 32)))

    def test_given_explicit_font_without_hangul_when_finding_then_does_not_fall_back(self):
        # given --font로 한글 없는 글꼴을 직접 지정
        latin = first_existing(["/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", "C:/Windows/Fonts/arial.ttf"])
        if not latin:
            self.skipTest("라틴 전용 글꼴 없음")
        # when + then (자동 탐색으로 넘어가지 않고 멈춘다)
        with self.assertRaises(SystemExit):
            rc.find_font_path(explicit=latin)


class WrapTest(unittest.TestCase):
    def test_given_long_line_when_wrapping_then_each_line_fits_width(self):
        # given
        font_path = first_existing(rc.HANGUL_FONTS)
        if not font_path:
            self.skipTest("이 기기에 한글 글꼴 없음")
        font = rc.ImageFont.truetype(font_path, 32)
        draw = rc.ImageDraw.Draw(rc.Image.new("RGB", (10, 10)))
        text = "관계대명사 who는 사람을 꾸미고 which는 사물을 꾸밉니다 that은 둘 다"
        # when
        lines = rc.wrap(draw, text, font, 300)
        # then
        self.assertGreater(len(lines), 1)
        for line in lines:
            self.assertTrue(draw.textlength(line, font=font) <= 300 or " " not in line)


if __name__ == "__main__":
    unittest.main()
