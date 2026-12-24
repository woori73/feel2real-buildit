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

    def ask(self, key, stream=True):
        request = urllib.request.Request(f"http://127.0.0.1:{self.server.server_port}{fake_brain.PATH}",
                                         json.dumps({"stream": stream, "messages": []}).encode(), {"Authorization": key})
        with urllib.request.build_opener(urllib.request.ProxyHandler({})).open(request) as response:
            return response.read().decode()

    def test_given_the_test_key_when_asked_three_times_then_it_opens_types_and_finishes(self):
        answers = [self.ask(fake_brain.KEY) for _ in range(3)]
        self.assertIn("open_app", answers[0])
        self.assertIn("안녕", answers[1])
        self.assertIn('\\"done\\": true', answers[2])

    def test_given_no_streaming_when_asked_then_json_is_returned(self):
        self.assertEqual("tool_use", json.loads(self.ask(fake_brain.KEY, stream=False))["stop_reason"])

    def test_given_another_key_when_asked_then_it_is_refused(self):
        with self.assertRaises(urllib.error.HTTPError) as refused:
            self.ask("Bearer other")
        self.assertEqual(401, refused.exception.code)


if __name__ == "__main__":
    unittest.main()
