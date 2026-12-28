"""tts_free.py 단위 테스트 (given/when/then). 실행: python -m unittest scripts/lecture/test_tts_free.py
모델 없이 도는 부분(목소리 id·표시법·속도 규칙·받아쓰기 채점·시각표)만 검사한다."""
import os
import sys
import unittest
import subprocess
import tempfile
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import tts_free as tf  # noqa: E402


import tts_model as model


class ParseVoiceTest(unittest.TestCase):
    def test_given_no_voice_when_parsed_then_default_m1(self):
        # given 목소리 없음
        # when
        voice = tf.parse_voice(None)
        # then
        self.assertEqual("M1", voice)

    def test_given_lowercase_voice_when_parsed_then_normalized(self):
        # given 소문자·공백
        # when
        voice = tf.parse_voice(" m3 ")
        # then
        self.assertEqual("M3", voice)

    def test_given_gender_words_when_parsed_then_default_voices(self):
        # given 「여성」「female」「남성」
        # when
        voices = [tf.parse_voice(x) for x in ("여성", "female", "남성")]
        # then 여성 = 경쾌하고 분명한 F1, 남성 = M1
        self.assertEqual(["F1", "F1", "M1"], voices)

    def test_given_mixed_voice_when_parsed_then_error(self):
        # given 섞은 목소리(기계음이 나서 금지)
        # when / then
        with self.assertRaises(ValueError):
            tf.parse_voice("F1+F3")

    def test_given_removed_or_unknown_voice_when_parsed_then_error(self):
        # given 원장이 삭제한 목소리·ElevenLabs 이름
        for bad in ("F2", "F5", "M4", "M5", "Mina"):
            # when / then
            with self.assertRaises(ValueError):
                tf.parse_voice(bad)


class ParseUnitsTest(unittest.TestCase):
    def test_given_marked_narration_when_parsed_then_units_with_flags(self):
        # given 한국어 | 영어 | 강조
        narration = "대표적으로, | @make, have, and let. | *주의하세요!"
        # when
        units = tf.parse_units(narration)
        # then
        self.assertEqual([
            {"text": "대표적으로,", "emph": False, "lang": "ko"},
            {"text": "make, have, and let.", "emph": False, "lang": "en"},
            {"text": "주의하세요!", "emph": True, "lang": "ko"},
        ], units)

    def test_given_whole_sentence_when_parsed_then_single_unit(self):
        # given 표시 없는 한 문장(통째로 읽어야 연음이 산다)
        # when
        units = tf.parse_units("안녕하세요, 코디 영어입니다! 오늘은 사역동사를 배워요.")
        # then
        self.assertEqual(1, len(units))

    def test_given_markers_when_plain_text_then_markers_removed(self):
        # given 표시가 섞인 내레이션
        # when
        text = tf.plain_text("*정답은, 고! | @Go, or to go?")
        # then
        self.assertEqual("정답은, 고! Go, or to go?", text)

    def test_given_empty_pieces_when_parsed_then_skipped(self):
        # given 빈 조각
        # when
        units = tf.parse_units(" | 문장. || ")
        # then
        self.assertEqual(["문장."], [u["text"] for u in units])


class UnitSpeedTest(unittest.TestCase):
    def test_given_normal_units_when_speed_then_fast_and_alternating(self):
        # given 일반 문장 둘
        u = {"text": "사역동사는 시키는 동사예요.", "emph": False, "lang": "ko"}
        # when
        speeds = [tf.unit_speed(u, 0), tf.unit_speed(u, 1)]
        # then 빠르고, 서로 다르다(일률적이지 않음)
        self.assertTrue(all(s > 1.2 for s in speeds))
        self.assertNotEqual(speeds[0], speeds[1])

    def test_given_emphasis_when_speed_then_slower_than_normal(self):
        # given 강조 문장
        u = {"text": "주의하세요!", "emph": True, "lang": "ko"}
        # when
        speed = tf.unit_speed(u, 0)
        # then
        self.assertLess(speed, min(tf.FAST_SPEEDS))

    def test_given_long_english_when_speed_then_not_fast(self):
        # given 긴 영어 문장(빠르면 clean 같은 단어가 빠짐)
        u = {"text": "My mom made me clean my room.", "emph": False, "lang": "en"}
        # when
        speed = tf.unit_speed(u, 1)
        # then
        self.assertLessEqual(speed, 1.0)


class RetrySpeedTest(unittest.TestCase):
    def test_given_english_retries_when_speed_then_slower_but_floor(self):
        # given 영어 문장 0.95배로 여러 번 다시 만듦
        # when
        speeds = [tf.retry_speed(0.95, k, "en") for k in range(8)]
        # then 점점 느려지되 0.85 아래로는 안 감
        self.assertEqual(0.95, speeds[0])
        self.assertTrue(all(a >= b for a, b in zip(speeds, speeds[1:])))
        self.assertEqual(0.85, min(speeds))

    def test_given_korean_retry_when_speed_then_unchanged(self):
        # given 한국어 문장
        # when
        speed = tf.retry_speed(1.24, 4, "ko")
        # then
        self.assertEqual(1.24, speed)


class ScoreHeardTest(unittest.TestCase):
    def test_given_english_missing_word_when_scored_then_fails(self):
        # given clean이 빠진 받아쓰기
        # when
        score = tf.score_heard("My mom made me my room.", "My mom made me clean my room.", "en")
        # then
        self.assertLess(score, tf.PASS_SCORE["en"])

    def test_given_english_all_words_when_scored_then_passes(self):
        # given 모든 단어가 들림(대소문자·문장부호 무시)
        # when
        score = tf.score_heard(" my mom made me clean my room", "My mom made me clean my room.", "en")
        # then
        self.assertEqual(1.0, score)

    def test_given_korean_close_when_scored_then_high(self):
        # given 거의 같은 한국어
        # when
        score = tf.score_heard("사역동사는 누군가에게 무엇을 시키는 동사예요", "사역동사는, 누군가에게 무엇을 시키는 동사예요.", "ko")
        # then
        self.assertGreaterEqual(score, tf.PASS_SCORE["ko"])


class TimelineTest(unittest.TestCase):
    def test_given_scenes_when_timeline_built_then_starts_accumulate_with_gaps(self):
        # given 장면 2개(길이 2초·3초, 쉼 0.3·1.0)
        # when
        tl = tf.build_timeline([1, 2], [2.0, 3.0], [0.3, 1.0], ["가", "나"])
        # then
        self.assertEqual(tf.LEAD_IN, tl["segs"][0]["start"])
        self.assertAlmostEqual(tf.LEAD_IN + 2.3, tl["segs"][1]["start"])
        self.assertAlmostEqual(tf.LEAD_IN + 6.3, tl["total"])

    def test_given_caption_when_timeline_built_then_cap_used_else_text(self):
        # given 장면1만 자막 지정(한글로 읽은 영어를 자막에선 영어로)
        # when
        tl = tf.build_timeline([1, 2], [1.0, 1.0], [0.3, 0.3], ["메이드가 사역동사", "나"], ["made가 사역동사", None])
        # then
        self.assertEqual(["made가 사역동사", "나"], [s["cap"] for s in tl["segs"]])


class ScenesTest(unittest.TestCase):
    def test_given_unordered_scenes_when_ordered_then_by_no_and_blank_skipped(self):
        # given 순서가 섞이고 빈 내레이션이 있는 콘티
        conti = {"scenes": [{"no": 2, "narration": "둘째."}, {"no": 1, "narration": "첫째."}, {"no": 3, "narration": ""}]}
        # when
        scenes = tf.scenes_in_order(conti)
        # then
        self.assertEqual([1, 2], [s["no"] for s in scenes])

    def test_given_no_narration_when_ordered_then_error(self):
        # given 내레이션 없는 콘티
        # when / then
        with self.assertRaises(ValueError):
            tf.scenes_in_order({"scenes": [{"no": 1, "sec": 5}]})


class ModelReleaseTest(unittest.TestCase):
    def test_given_approved_voices_when_rendering_by_default_then_use_supertonic_2_revision(self):
        self.assertEqual("supertonic-2", tf.DEFAULT_MODEL)
        self.assertEqual("75e6727618a02f323c720cba9478152d4bc16ca4", model.REVISION)
        self.assertEqual("supertonic-2-75e6727618a0.tar.gz", model.BUNDLE)
        self.assertEqual("M1", tf.parse_voice(None))
        self.assertEqual("F1", tf.parse_voice("여성"))
        for voice in tf.BASE_VOICES:
            self.assertIn(f"voice_styles/{voice}.json", model.REQUIRED)


class ModelCacheTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.cache = self.root / "cache"
        self.source = self.root / "source"
        for name in model.REQUIRED:
            p = self.source / name
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_bytes(name.encode())
        self.bundle = model.pack(self.source, self.root / "release")
        # Unit tests use a tiny artificial archive; CI separately verifies the real pinned snapshot.
        self.enterContext(patch.object(model, "BUNDLE_SHA256", model.checksum(self.bundle)))
        self.env = patch.dict(os.environ, F2R_TTS_MODEL_URL=self.bundle.as_uri())
        self.env.start()
        self.addCleanup(self.env.stop)

    def test_given_model_cache_when_render_prepares_again_then_no_network(self):
        target = tf.ensure_model(self.cache)
        with patch.object(model, "urlopen") as request, patch.object(model, "snapshot") as hf:
            self.assertEqual(target, tf.ensure_model(self.cache))
            request.assert_not_called()
            hf.assert_not_called()

    def test_given_complete_bundle_when_empty_cache_then_one_archive_and_no_hub(self):
        with patch.object(model, "urlopen", wraps=model.urlopen) as request, patch.object(model, "snapshot") as hf:
            path = tf.ensure_model(self.cache)
        self.assertEqual([c.args[0] for c in request.call_args_list],
                         [self.bundle.as_uri()])
        self.assertTrue(model.complete(path))
        hf.assert_not_called()

    def test_given_bad_digest_when_preparing_then_no_partial_cache_or_fallback(self):
        self.bundle.write_bytes(b"damaged")
        # Even a server that replaces both files cannot change the worker's expected digest.
        self.bundle.with_name(self.bundle.name + ".sha256").write_text(model.checksum(self.bundle))
        with patch.object(model, "snapshot") as hf, self.assertRaisesRegex(ValueError, "SHA256"):
            tf.ensure_model(self.cache)
        self.assertFalse(any(p.is_dir() for p in self.cache.iterdir()))
        hf.assert_not_called()

    def test_given_server_unavailable_when_preparing_then_pinned_hub_used_once(self):
        self.bundle.unlink()
        with patch.object(model, "snapshot", return_value=self.source) as hub:
            target = tf.ensure_model(self.cache)
            self.assertTrue(model.complete(target))
            self.assertEqual(target, tf.ensure_model(self.cache))
            hub.assert_called_once_with()

    def test_given_server_down_when_cli_forbids_fallback_then_nonzero(self):
        self.bundle.unlink()
        conti = self.root / "conti.json"
        conti.write_text('{"scenes":[{"no":1,"narration":"Hello"}]}')
        env = dict(os.environ, SUPERTONIC_CACHE_DIR=str(self.cache))
        run = subprocess.run([sys.executable, tf.__file__, "--conti", str(conti), "--no-hf-fallback",
                              "--out", str(self.root / "out.wav")], env=env, capture_output=True)
        self.assertNotEqual(0, run.returncode)
        self.assertIn("F2R 모델 서버", run.stderr.decode())


if __name__ == "__main__":
    unittest.main()
