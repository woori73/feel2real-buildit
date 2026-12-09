import unittest
from response_latency import attendance_allowed, measure_frames


class ResponseLatencyTest(unittest.TestCase):
    def test_progress_is_not_answer_text_and_finished_tool_is_counted_once(self):
        frames = [b'{"tool":{"index":1}}', b'{"text":" "}', b'{"text":"A"}', b'{"tool":{"index":1}}',
                  b'{"answer":{"conversationId":"test","message":"A","tools":[{"index":1}],"usage":{"cacheRead":0}}}']
        result = measure_frames(frames, "test", 10, iter([10.5, 12]).__next__)
        self.assertEqual((result["first_ms"], result["total_ms"], result["f2r_calls"], result["cache_read"]),
                         (500, 2000, 1, 0))

    def test_final_only_answer_and_unknown_cache(self):
        result = measure_frames([b'{"answer":{"conversationId":"test","message":"Hi"}}'], "test", 1, lambda:2)
        self.assertEqual(result["first_ms"], result["total_ms"])
        self.assertIsNone(result["cache_read"])

    def test_incomplete_or_different_room_is_not_a_success(self):
        for frames in [[b'{"text":"Hi"}'], [b'{"answer":{"conversationId":"other","message":"Hi"}}']]:
            with self.assertRaises(ValueError):
                measure_frames(frames, "test", 0)

    def test_only_unambiguous_pilot_student_46_is_eligible(self):
        student = {"id":46, "name":"준호"}
        self.assertTrue(attendance_allowed([student]))
        for roster in [[], [{"id":47,"name":"준호"}], [student, {"id":99, "name":"김준호"}]]:
            self.assertFalse(attendance_allowed(roster))
