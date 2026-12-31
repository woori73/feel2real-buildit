"""python3 -m unittest discover -s ops/testprep-audio (num2words 필요)"""
import unittest

from index import index
from intros import heard_as, spelled, texts
from loud import filters, loudness
from make import misheard, option, pieces, score


class MakeTest(unittest.TestCase):
    def test_misheard_counts_dropped_and_repeated_words(self):
        # given
        text = "Sampling came in, and it became clear in labour costs of $40."
        # when, then
        self.assertEqual(0, misheard("sampling came in and it became clear in labor costs of $40", text))
        self.assertEqual(1, misheard("Sampling came in, and it became clear it became clear in labour costs of $40.", text))
        self.assertEqual(1, misheard("Sampling came in, and became clear in labour costs of $40.", text))

    def test_score_ignores_number_style(self):
        # given, when, then
        self.assertEqual(1.0, score("Room 12 is open", "Room twelve is open."))
        self.assertEqual(1.0, score("It is $15, 30% off, pH 8.1, in 1980", "It is fifteen dollars, thirty percent off, pH eight point one, in nineteen eighty."))

    def test_pieces_split_at_sentence_ends_and_keep_every_word(self):
        # given
        text = "Hi, Ms. Hall. It's Rob from the store. We were supposed to start tomorrow. The carpet is late."
        # when
        out = pieces(text, 40)
        # then
        self.assertEqual(text, " ".join(out))
        self.assertTrue(len(out) > 1 and all(not p.endswith("Ms.") for p in out))

    def test_option_splits_letter_only_in_part_1_and_2(self):
        # given, when, then
        self.assertEqual(("B", "They left around noon."), option("TOEIC_P2", "B. They left around noon."))
        self.assertEqual((None, "When does it open?"), option("TOEIC_P2", "When does it open?"))
        self.assertEqual((None, "A. Smith called."), option("TOEIC_P3", "A. Smith called."))

    def test_index_lists_recorded_scripts_with_toeic_voices(self):
        # given
        scripts = [{"name": "a", "type": "TOEIC_P2", "turns": [["M-Au", "Hi"], ["W-Br", "A."]]},
                   {"name": "b", "type": "LISTEN_TALK", "turns": [["F1", "Hi"]]},
                   {"name": "c", "type": "LISTEN_TALK", "turns": [["F1", "Hi"]]}]
        # when, then
        self.assertEqual({"a": "M-Au,W-Br", "b": ""}, index(scripts, {"a", "b"}))

    def test_loudness_reads_last_total_and_filters_raise_to_target(self):
        # given
        report = "t: 1 I: -30.0 LUFS\nSummary:\n    I:         -20.4 LUFS\n"
        # when, then
        self.assertEqual(-20.4, loudness(report))
        self.assertIn("volume=7.4dB", filters(-20.4))

    def test_intro_texts_cover_numbers_and_groups(self):
        # given, when
        out = texts()
        # then
        self.assertEqual("Number 7.", out["7"])
        self.assertEqual("Questions 69 and 70.", out["69-70"])
        self.assertEqual("Questions 97 through 100.", out["97-100"])
        self.assertNotIn("98-101", out)
        self.assertEqual("Questions 5 through 7.", heard_as("Questions 5-7."))
        self.assertEqual("Number forty-two.", spelled("Number 42."))
        self.assertEqual(100 + 99 + 98 + 97 + 3, len(out))


if __name__ == "__main__":
    unittest.main()
