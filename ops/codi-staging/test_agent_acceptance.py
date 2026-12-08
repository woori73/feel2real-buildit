import importlib.util
import json
from pathlib import Path
import unittest
from unittest.mock import patch
from uuid import uuid4

spec = importlib.util.spec_from_file_location("pilot_acceptance", Path(__file__).with_name("agent-acceptance.py"))
runner = importlib.util.module_from_spec(spec)
spec.loader.exec_module(runner)


class AcceptanceIsolationTest(unittest.TestCase):
    def test_given_prior_turns_when_starting_a_case_then_do_not_send_the_question(self):
        room = str(uuid4())
        replies = [json.dumps({"conversationId": room}), json.dumps({
            "conversations": [{"conversationId": room, "turns": [{"reply": "fixture"}]}]})]
        with patch.object(runner, "request", side_effect=replies) as request:
            with self.assertRaises(runner.Failed):
                runner.conversation("영어 이메일")
            self.assertEqual(request.call_count, 2)

    def test_given_fresh_room_when_sending_then_bind_input_and_result_to_same_room(self):
        room = str(uuid4())
        replies = [json.dumps({"conversationId": room}), json.dumps({
            "conversations": [{"conversationId": room, "turns": []}]}),
            json.dumps({"conversationId": str(uuid4()), "message": "fixture"})]
        with patch.object(runner, "request", side_effect=replies) as request:
            with self.assertRaises(runner.Failed):
                runner.conversation("영어 이메일")
            self.assertEqual(request.call_args.args[2]["conversationId"], room)

    def test_given_email_when_a_school_tool_runs_then_report_the_unexpected_call(self):
        self.assertEqual(runner.unexpected_tools("영어 이메일", {"PILOT_MCP_TOOL f2r_student_search": 1}),
                         ["f2r_student_search"])
        self.assertEqual(runner.unexpected_tools("정부지원", {"PILOT_MCP_TOOL f2r_gov_support_list": 1}), [])
