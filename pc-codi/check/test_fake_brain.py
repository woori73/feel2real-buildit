import http.client
import json
import threading
import unittest
import urllib.error
import urllib.request
from http.server import ThreadingHTTPServer

import fake_brain


class FakeBrainTest(unittest.TestCase):
    def setUp(self):
        self.server = ThreadingHTTPServer(("127.0.0.1", 0), fake_brain.make_handler("안녕", lambda _: None))
        threading.Thread(target=self.server.serve_forever, daemon=True).start()

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()

    def ask(self, key, stream=True, path=fake_brain.PATH, body=None, origin=True):
        home = f"http://127.0.0.1:{self.server.server_port}"
        request = urllib.request.Request(home + path, json.dumps(body or {"stream": stream, "messages": []}).encode(),
                                         {"Authorization": key} | ({"Origin": home} if origin else {}))
        with urllib.request.build_opener(urllib.request.ProxyHandler({})).open(request) as response:
            return response.read().decode()

    def test_given_the_test_key_when_asked_three_times_then_it_opens_types_and_finishes(self):
        answers = [self.ask(fake_brain.KEY) for _ in range(3)]
        self.assertIn("open_app", answers[0])
        self.assertIn("안녕", answers[1])
        self.assertIn('\\"done\\": true', answers[2])

    def test_given_no_streaming_when_asked_then_json_is_returned(self):
        self.assertEqual("tool_use", json.loads(self.ask(fake_brain.KEY, stream=False))["stop_reason"])

    def test_given_no_origin_when_asked_then_it_is_refused_like_the_live_server(self):
        with self.assertRaises(urllib.error.HTTPError) as refused:
            self.ask(fake_brain.KEY, origin=False)
        self.assertEqual(403, refused.exception.code)

    def test_given_the_one_time_code_when_traded_then_the_test_key_comes_back(self):
        answer = self.ask("", path=fake_brain.TOKEN, body={"code": "one-time"})
        self.assertEqual(fake_brain.KEY, "Bearer " + json.loads(answer)["key"])

    def test_given_a_body_sent_in_parts_when_traded_then_it_is_read_like_the_live_server(self):
        home = f"127.0.0.1:{self.server.server_port}"
        connection = http.client.HTTPConnection(home)
        connection.request("POST", fake_brain.TOKEN, iter([b'{"code":', b'"one-time"}']), {"Origin": f"http://{home}"}, encode_chunked=True)
        self.assertEqual(200, connection.getresponse().status)
        connection.close()

    def test_given_a_finished_answer_when_kept_then_the_memory_has_it(self):
        memory = json.loads(self.ask(fake_brain.KEY, path=fake_brain.MEMORY + "recall", body={"command": "x"}))["memory"]
        self.ask(fake_brain.KEY, path=fake_brain.MEMORY + "turns", body={"id": "1", "question": "1번", "reply": "②"})
        home = f"http://127.0.0.1:{self.server.server_port}"
        request = urllib.request.Request(home + fake_brain.MEMORY + "turns", headers={"Authorization": fake_brain.KEY})
        with urllib.request.build_opener(urllib.request.ProxyHandler({})).open(request) as response:
            self.assertEqual("②", json.loads(response.read())[0]["reply"])
        self.assertEqual(fake_brain.SHARED, memory)

    def test_given_a_step_from_the_ai_when_the_pc_answers_then_the_ai_gets_it(self):
        from concurrent.futures import ThreadPoolExecutor
        with ThreadPoolExecutor() as pool:
            asked = pool.submit(self.ask, "", path=fake_brain.ASK, body={"steps": [{"op": "wait_ms"}]})
            order = json.loads(self.ask(fake_brain.KEY, path=fake_brain.SHARE + "next", body={}))
            self.ask(fake_brain.KEY, path=fake_brain.SHARE + "answer", body={"id": order["id"], "report": {"status": "DONE"}})
            self.assertEqual("DONE", json.loads(asked.result())["report"]["status"])
        self.assertEqual("wait_ms", order["steps"][0]["op"])

    def test_given_another_key_when_asked_then_it_is_refused(self):
        with self.assertRaises(urllib.error.HTTPError) as refused:
            self.ask("Bearer other")
        self.assertEqual(401, refused.exception.code)


if __name__ == "__main__":
    unittest.main()
