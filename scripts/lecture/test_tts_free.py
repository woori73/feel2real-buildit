"""tts_free.py 단위 테스트 (given/when/then). 실행: python -m unittest scripts/lecture/test_tts_free.py
모델 없이 도는 부분(목소리 id·내레이션 조립)만 검사한다."""
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import tts_free as tf  # noqa: E402


class ParseVoiceTest(unittest.TestCase):
    def test_given_no_voice_when_parsed_then_default(self):
        # given 목소리 없음
        # when
        parts = tf.parse_voice(None)
        # then
        self.assertEqual([tf.DEFAULT_VOICE], parts)

    def test_given_lowercase_base_voice_when_parsed_then_normalized(self):
        # given 소문자·공백
        # when
        parts = tf.parse_voice(" m3 ")
        # then
        self.assertEqual(["M3"], parts)

    def test_given_mixed_voice_when_parsed_then_two_parts(self):
        # given 섞은 목소리
        # when
        parts = tf.parse_voice("F1 + F3")
        # then
        self.assertEqual(["F1", "F3"], parts)

    def test_given_unknown_voice_when_parsed_then_error(self):
        # given 없는 목소리(ElevenLabs 이름 등)
        # when / then
        with self.assertRaises(ValueError):
            tf.parse_voice("Mina")

    def test_given_removed_voice_when_parsed_then_error(self):
        # given 원장이 삭제한 목소리(F2·F5·M4·M5)
        for removed in ("F2", "F5", "M4", "M5", "F1+F5"):
            # when / then
            with self.assertRaises(ValueError):
                tf.parse_voice(removed)

    def test_given_three_voices_when_parsed_then_error(self):
        # given 세 개 섞기
        # when / then
        with self.assertRaises(ValueError):
            tf.parse_voice("F1+F2+F3")


class NarrationTextTest(unittest.TestCase):
    def test_given_unordered_scenes_when_joined_then_scene_order_and_blanks_skipped(self):
        # given 순서가 섞이고 빈 내레이션이 있는 콘티
        conti = {"scenes": [{"no": 2, "narration": "둘째."}, {"no": 1, "narration": " 첫째. "},
                            {"no": 3, "narration": ""}]}
        # when
        text = tf.narration_text(conti)
        # then
        self.assertEqual("첫째. 둘째.", text)

    def test_given_no_narration_when_joined_then_error(self):
        # given 내레이션 없는 콘티
        # when / then
        with self.assertRaises(ValueError):
            tf.narration_text({"scenes": [{"no": 1, "sec": 5}]})


if __name__ == "__main__":
    unittest.main()
