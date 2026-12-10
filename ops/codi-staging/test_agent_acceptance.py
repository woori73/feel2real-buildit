import importlib.util
import json
from contextlib import redirect_stdout
from io import StringIO
from pathlib import Path
import unittest
from unittest.mock import patch
from uuid import uuid4

spec = importlib.util.spec_from_file_location("pilot_acceptance", Path(__file__).with_name("agent-acceptance.py"))
runner = importlib.util.module_from_spec(spec)
spec.loader.exec_module(runner)


class AcceptanceIsolationTest(unittest.TestCase):
    def test_given_two_notices_on_one_host_and_a_repeated_footer_when_counted_then_two_links(self):
        url = "https://fake.sen.ms.kr/board?seq="
        urls = runner.public_links(f"[공지]({url}1) {url}2\n\n출처\n{url}1\nhttps://elsewhere.example/")
        self.assertEqual(len(urls), 3)
        self.assertEqual(sum(runner.school_notice(link) for link in urls), 2)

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

    def test_given_pending_lecture_and_school_link_when_summarised_then_no_query_is_logged(self):
        answer = {"cards": [{"type": "MCP", "status": "review_required", "summary": "인강 제작 요청 · 가명 예시"}],
                  "message": "[예시 학교](https://example.sen.ms.kr/board?private=example)"}
        self.assertEqual(runner.lecture_evidence(answer), (True, ["example.sen.ms.kr"]))
        answer["cards"][0]["status"] = "recorded"
        self.assertFalse(runner.lecture_evidence(answer)[0])

    def test_given_private_wiki_and_blog_when_checked_then_neither_is_school_evidence(self):
        self.assertEqual(runner.lecture_evidence({"message": "/problem-generator/wiki https://example.com https://x.sen.ms.kr.example.com"}), (False, []))

    def test_given_configured_wiki_when_lecture_requested_then_no_model_call(self):
        with patch.dict(runner.os.environ, {"CODI_STAGING_WIKI_URL": "invalid"}), patch.object(runner, "conversation") as chat:
            with self.assertRaises(runner.Failed):
                runner.lecture_test()
            chat.assert_not_called()

    def test_given_past_and_upcoming_exams_when_measured_then_use_separate_inputs_and_require_real_buttons(self):
        from collections import Counter
        past = {"message": "영어 시험은 끝났습니다. https://apgujeong.sen.ms.kr/board/list.do",
                "cards": [{"status": "choice_required", "choices": [{"label": label} for label in
                    ("겨울방학 복습", "3학년 1학기 대비", "그래도 이 범위로")]}]}
        upcoming = {"tools": [{"label": "인강 제작 요청 준비", "status": "done"}], "message": "범위 확인 필요 https://apgujeong.sen.ms.kr/board/list.do",
                    "cards": [{"type": "MCP", "status": "review_required", "summary": "인강 제작 요청 · 가명"}]}
        with patch.dict(runner.os.environ, {"CODI_STAGING_WIKI_URL": ""}), patch.object(
                runner, "conversation", side_effect=[("a", past), ("b", upcoming)]) as chat, patch.object(
                runner, "observation", return_value=Counter()):
            runner.lecture_test()
            self.assertEqual(chat.call_count, 2)
            self.assertNotEqual(chat.call_args_list[0], chat.call_args_list[1])
        with patch.object(runner, "conversation", return_value=("a", {**past, "cards": []})), patch.object(
                runner, "observation", return_value=Counter()):
            self.assertFalse(runner.measure_lecture("A", "가명 입력"))

    def test_given_billing_error_when_running_A_then_pause_before_sending_B(self):
        output = StringIO()
        with patch.dict(runner.os.environ, {"CODI_STAGING_WIKI_URL": ""}), patch.object(
                runner, "conversation", side_effect=runner.Failed("HTTP 502 provider_http_400_billing")) as chat:
            with self.assertRaisesRegex(runner.LectureBillingPaused, "^A$"), redirect_stdout(output):
                runner.lecture_test()
        chat.assert_called_once()
        self.assertNotIn("미통과", output.getvalue())

    def test_given_usage_when_recording_lecture_then_print_only_billable_counters_and_model(self):
        from collections import Counter
        output = StringIO()
        answer = {"model": "claude-sonnet-5-5", "message": "가명 답변",
                  "usage": {"input": 1400, "output": 450, "cacheRead": 250, "cacheWrite": 550,
                            "webSearches": 12, "webFetches": 4}}
        with patch.object(runner, "conversation", return_value=("fixture", answer)), patch.object(
                runner, "observation", return_value=Counter()), redirect_stdout(output):
            runner.measure_lecture("A", "가명 입력")
        record = json.loads(output.getvalue().removeprefix("OBS LECTURE "))
        self.assertEqual(record["model"], "claude-sonnet-5-5")
        self.assertEqual([record[key] for key in ("input_tokens", "output_tokens", "cache_read_input_tokens",
                                                   "cache_creation_input_tokens", "searches", "fetches")],
                         [1400, 450, 250, 550, 12, 4])
        self.assertNotIn("가명 답변", output.getvalue())
