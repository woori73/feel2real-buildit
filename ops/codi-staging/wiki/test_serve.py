import hashlib
import hmac
import os
from pathlib import Path
import secrets
import sqlite3
from tempfile import TemporaryDirectory
import time
import unittest
from urllib.parse import urlencode
from unittest.mock import patch

from fastapi.testclient import TestClient

from serve import CONTEXT, create_app

PILOT_ID = "46"
QUERY = dict(school="다온시연중학교(가명)", grade="2", year=2026, semester="2", exam="기말", subject="영어")


class StagingWikiTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        directory = TemporaryDirectory()
        cls.addClassCleanup(directory.cleanup)
        cls.state = Path(directory.name)
        cls.key = secrets.token_bytes(24).hex()
        environment = patch.dict(os.environ, {"WIKI_IDENTITY_SECRET": cls.key})
        environment.start()
        cls.addClassCleanup(environment.stop)
        client = TestClient(create_app(cls.state, PILOT_ID))
        cls.client = client.__enter__()
        cls.addClassCleanup(client.__exit__, None, None, None)

    def read(self, *, user_id=PILOT_ID, login="codi-env-pilot", role="TUTOR", delegation=True,
             signed_target=None, **params):
        target = CONTEXT + "?" + urlencode(QUERY | params)
        timestamp = str(int(time.time()))

        def sign(payload):
            return hmac.new(self.key.encode(), payload.encode(), hashlib.sha256).hexdigest()

        headers = {
            "x-buildit-user-id": user_id, "x-buildit-login-id": login, "x-buildit-role": role,
            "x-buildit-timestamp": timestamp,
            "x-buildit-signature": sign(f"{user_id}\n{login}\n{role}\n{timestamp}"),
        }
        if delegation:
            headers["x-buildit-readonly-time"] = timestamp
            headers["x-buildit-readonly-signature"] = sign(
                f"mcp-read-only\n{user_id}\nGET\n{signed_target or target}\n{timestamp}")
        return self.client.get(target, headers=headers)

    def test_given_fresh_databases_when_pilot_reads_twice_then_only_one_synthetic_material(self):
        for _ in range(2):
            response = self.read()
            self.assertEqual(200, response.status_code)
            materials = response.json()["school_prints"]
            self.assertEqual(["시연용 영어 기말 범위 안내"], [row["title"] for row in materials])
            self.assertIn("3과 비교급", materials[0]["html_text"])
        for database in [self.state / "wiki.db", *self.state.glob("wiki.workspace-*.db")]:
            with sqlite3.connect(database) as db:
                self.assertEqual(0, db.execute("SELECT COUNT(*) FROM digital_twin_profiles").fetchone()[0])
                self.assertEqual(0, db.execute("SELECT COUNT(*) FROM students").fetchone()[0])

    def test_given_other_school_or_subject_when_pilot_reads_then_no_materials(self):
        for query in [dict(school="다른시연중학교"), dict(subject="수학")]:
            self.assertEqual([], self.read(**query).json()["school_prints"])

    def test_given_other_identity_or_invalid_delegation_when_read_then_denied(self):
        for args in [dict(user_id="47"), dict(login="other"), dict(role="ADMIN"),
                     dict(delegation=False), dict(signed_target="/elsewhere")]:
            self.assertEqual(403, self.read(**args).status_code)
        self.assertEqual(401, self.client.get(CONTEXT).status_code)

    def test_given_private_fixture_when_check_health_or_try_writes_then_only_health_is_open(self):
        self.assertEqual(200, self.client.get("/api/health").status_code)
        self.assertEqual(404, self.client.post("/api/exam-materials").status_code)
        self.assertEqual(404, self.client.get("/api/mcp").status_code)
