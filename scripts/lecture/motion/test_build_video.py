"""build_video.py 단위 테스트 (given/when/then). 실행: python -m unittest scripts/lecture/motion/test_build_video.py"""
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_video as bv  # noqa: E402


class SfxWaveTest(unittest.TestCase):
    def test_given_known_types_when_generated_then_short_and_within_range(self):
        # given 모든 효과음 종류
        for kind in bv.SFX_TYPES:
            # when
            w = bv.sfx_wave(kind)
            # then 1초 미만, 진폭 1 이하
            self.assertLess(len(w), bv.SR)
            self.assertLessEqual(abs(w).max(), 1.0)

    def test_given_unknown_type_when_generated_then_error(self):
        # given 없는 효과음
        # when / then
        with self.assertRaises(ValueError):
            bv.sfx_wave("explosion")


class SfxTrackTest(unittest.TestCase):
    def test_given_events_when_track_built_then_sound_only_after_event(self):
        # given 1초에 pop 하나, 길이 2초
        # when
        track = bv.sfx_track([{"t": 1.0, "type": "pop"}], 2.0)
        # then 길이 2초, 1초 전은 무음, 1초 뒤엔 소리
        self.assertEqual(2 * bv.SR, len(track))
        self.assertEqual(0.0, abs(track[: bv.SR - 10]).max())
        self.assertGreater(abs(track[bv.SR: bv.SR + 2000]).max(), 0.0)

    def test_given_event_outside_when_track_built_then_ignored_without_error(self):
        # given 영상 밖(음수·끝 뒤) 효과음, 끝에 걸친 효과음
        events = [{"t": -1, "type": "pop"}, {"t": 5, "type": "ding"}, {"t": 1.9, "type": "ding"}]
        # when
        track = bv.sfx_track(events, 2.0)
        # then 길이 유지
        self.assertEqual(2 * bv.SR, len(track))


if __name__ == "__main__":
    unittest.main()
