#!/usr/bin/env python3
"""비대면 상담 정리본 운영 적재 도구 (기본 dry-run).

운영 서버에는 docs/가 배포되지 않으므로, 저장소의 정리본 JSON을 관리자 API
POST /api/admin/newstart/wiki/ingest/consult-summary/upload 본문으로 보낸다.

- 기본(dry-run): ?dryRun=true — 운영 DB를 읽어 생성·건너뜀 예정 수만 받는다. 쓰기 없음.
- --write: ?dryRun=false — 없는 항목만 REVIEW로 만든다. ACTIVE 승인은 하지 않는다.

응답 본문은 건수만 출력한다. 자격 증명·쿠키는 출력하지 않는다.
"""
from __future__ import annotations

import argparse
import http.cookiejar
import json
import os
import pathlib
import sys
import urllib.error
import urllib.parse
import urllib.request

BASE_URL = "https://feel2real.co.kr"
UPLOAD = BASE_URL + "/api/admin/newstart/wiki/ingest/consult-summary/upload"
LOGIN = BASE_URL + "/api/auth/login"
COUNT_FIELDS = ("planned", "created", "skipped", "ownerRules", "topics",
                "openChecks", "consults", "needsCheck", "activeCreated")


def expected_counts(doc: dict) -> dict:
    """정리본 JSON에서 적재될 건수를 센다(원장 기준 + 주제 + 남은 확인 1 + 상담)."""
    owner = len(doc.get("ownerRules") or [])
    topics = len(doc.get("topics") or [])
    consults = len(doc.get("consults") or [])
    checks = 1 if doc.get("openChecks") else 0
    return {"ownerRules": owner, "topics": topics, "openChecks": checks,
            "consults": consults, "planned": owner + topics + checks + consults}


def check_report(report: dict, expected: dict, write: bool) -> list[str]:
    """응답이 기대와 맞지 않는 이유 목록. 빈 목록이면 통과."""
    problems = []
    if report.get("errors"):
        problems.append(f"server errors={len(report['errors'])}")
    if bool(report.get("dryRun")) == write:
        problems.append(f"dryRun={report.get('dryRun')} but mode={'WRITE_REVIEW' if write else 'DRY_RUN'}")
    for key, value in expected.items():
        if report.get(key) != value:
            problems.append(f"{key}={report.get(key)} expected {value}")
    if report.get("activeCreated") != 0:
        problems.append(f"activeCreated={report.get('activeCreated')} expected 0")
    if (report.get("created") or 0) + (report.get("skipped") or 0) != expected["planned"]:
        problems.append("created+skipped != planned")
    return problems


class Api:
    def __init__(self, login_id: str, password: str):
        self.jar = http.cookiejar.CookieJar()
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar))
        self.headers = {
            "Content-Type": "application/json; charset=utf-8",
            "Accept": "application/json",
            "Origin": BASE_URL,
            "Referer": BASE_URL + "/",
        }
        self._post(LOGIN, json.dumps({"loginId": login_id, "password": password}).encode("utf-8"))
        if not any(c.name == "ACCESS_TOKEN" for c in self.jar):
            raise RuntimeError("ADMIN login succeeded without ACCESS_TOKEN cookie")

    def _post(self, url: str, data: bytes):
        req = urllib.request.Request(url, data=data, headers=self.headers, method="POST")
        try:
            with self.opener.open(req, timeout=60) as resp:
                raw = resp.read()
                return json.loads(raw.decode("utf-8")) if raw else None
        except urllib.error.HTTPError as e:
            # 응답 본문은 출력하지 않는다(원문이 되돌아올 수 있음).
            raise RuntimeError(f"HTTP {e.code} for POST {urllib.parse.urlsplit(url).path}") from None
        except (urllib.error.URLError, TimeoutError) as e:
            raise RuntimeError(f"network error for POST {urllib.parse.urlsplit(url).path}: {type(e).__name__}") from None

    def upload(self, body: bytes, dry_run: bool) -> dict:
        query = urllib.parse.urlencode({"dryRun": "true" if dry_run else "false"})
        return self._post(UPLOAD + "?" + query, body)


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--summary", required=True, help="정리본 JSON 경로")
    ap.add_argument("--write", action="store_true", help="없는 항목만 REVIEW로 적재(기본은 dry-run)")
    args = ap.parse_args()

    body = pathlib.Path(args.summary).read_bytes()
    expected = expected_counts(json.loads(body.decode("utf-8")))
    print("EXPECTED " + " ".join(f"{k}={v}" for k, v in expected.items()))

    login_id = os.environ.get("NEWSTART_SEED_ADMIN_LOGIN_ID", "")
    password = os.environ.get("NEWSTART_SEED_ADMIN_PASSWORD", "")
    if not login_id or not password:
        raise RuntimeError("required ADMIN secrets are not configured")

    report = Api(login_id, password).upload(body, dry_run=not args.write)
    print("MODE " + ("WRITE_REVIEW" if args.write else "DRY_RUN"))
    print("RESULT " + " ".join(f"{k}={report.get(k)}" for k in COUNT_FIELDS))
    problems = check_report(report, expected, args.write)
    for p in problems:
        print(f"CHECK_FAIL {p}")
    if not problems:
        print("CHECK_OK" + ("" if args.write else " DRY_RUN_ONLY no production records changed"))
    return 1 if problems else 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except Exception as exc:
        print(f"FATAL {type(exc).__name__}: {exc}", file=sys.stderr)
        raise SystemExit(2)
