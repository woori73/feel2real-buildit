#!/usr/bin/env python3
"""비대면 상담 정리본 운영 적재 도구 (기본 dry-run).

운영 서버에는 docs/가 배포되지 않으므로, 저장소의 정리본 JSON을 관리자 API
POST /api/admin/newstart/wiki/ingest/consult-summary/upload 본문으로 보낸다.

- 기본(dry-run): ?dryRun=true — 운영 DB를 읽어 생성·건너뜀 예정 수만 받는다. 쓰기 없음.
- --write: ?dryRun=false — 없는 항목만 REVIEW로 만든다. ACTIVE 승인은 하지 않는다.
- --approve: 원장 승인(2026-12-18)에 따라 이 정리본에서 온 REVIEW 항목만 골라
  /review/{id}/approve로 하나씩 ACTIVE 승인한다. 검토함에서 sourceUrl이 정리본
  경로와 같은 항목이 정확히 정리본 건수(45)일 때만 시작하고, 하나라도 실패하면
  그 자리에서 멈춘다. 다른 출처의 REVIEW 항목은 건드리지 않는다.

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
WIKI = BASE_URL + "/api/admin/newstart/wiki"
UPLOAD = WIKI + "/ingest/consult-summary/upload"
# 정리본 항목의 sourceUrl(NewstartConsultSummaryIngestService 기본 출처와 같음).
SUMMARY_SOURCE = "docs/newstart/consult/nontaemyeon_consult_summary_2026-12-18.json"
APPROVE_REASON = "원장 승인 2026-12-18: 비대면 상담 정리본 45건 공개(확인 필요 표시는 그대로 둠)"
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


def select_summary_review_items(items: list[dict], source: str) -> list[dict]:
    """검토함 항목 중 이 정리본에서 온 REVIEW 항목만 고른다(id 중복 제거, id 순)."""
    picked = {}
    for item in items:
        if item.get("sourceUrl") == source and item.get("status") == "REVIEW" and item.get("knowledgeId") is not None:
            picked[item["knowledgeId"]] = item
    return [picked[k] for k in sorted(picked)]


def approval_gate(selected: list[dict], expected_planned: int) -> list[str]:
    """승인을 시작해도 되는지. 빈 목록이면 시작한다."""
    if len(selected) != expected_planned:
        return [f"review items from summary={len(selected)} expected {expected_planned}"]
    return []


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

    def _get(self, url: str):
        req = urllib.request.Request(url, headers=self.headers, method="GET")
        try:
            with self.opener.open(req, timeout=60) as resp:
                raw = resp.read()
                return json.loads(raw.decode("utf-8")) if raw else None
        except urllib.error.HTTPError as e:
            raise RuntimeError(f"HTTP {e.code} for GET {urllib.parse.urlsplit(url).path}") from None
        except (urllib.error.URLError, TimeoutError) as e:
            raise RuntimeError(f"network error for GET {urllib.parse.urlsplit(url).path}: {type(e).__name__}") from None

    def review_items(self, size: int = 100) -> list[dict]:
        """검토함(REVIEW) 전체를 쪽 단위로 읽는다."""
        items, page = [], 0
        while True:
            query = urllib.parse.urlencode({"page": page, "size": size, "sort": "oldest"})
            data = self._get(WIKI + "/review?" + query)
            if not isinstance(data, dict):
                raise RuntimeError("unexpected review response")
            content = data.get("content") or []
            items.extend(content)
            if not content or data.get("last", True):
                return items
            page += 1
            if page > 500:
                raise RuntimeError("review queue paging did not end")

    def item_status(self, kid: int):
        data = self._get(f"{WIKI}/{kid}")
        return data.get("status") if isinstance(data, dict) else None

    def approve(self, kid: int, reason: str):
        body = json.dumps({"reason": reason, "confirmed": True}, ensure_ascii=False).encode("utf-8")
        return self._post(f"{WIKI}/review/{kid}/approve", body)

    def upload(self, body: bytes, dry_run: bool) -> dict:
        query = urllib.parse.urlencode({"dryRun": "true" if dry_run else "false"})
        return self._post(UPLOAD + "?" + query, body)


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--summary", required=True, help="정리본 JSON 경로")
    ap.add_argument("--write", action="store_true", help="없는 항목만 REVIEW로 적재(기본은 dry-run)")
    ap.add_argument("--approve", action="store_true", help="이 정리본의 REVIEW 항목만 ACTIVE로 승인")
    args = ap.parse_args()
    if args.write and args.approve:
        raise RuntimeError("--write and --approve are separate runs")

    body = pathlib.Path(args.summary).read_bytes()
    expected = expected_counts(json.loads(body.decode("utf-8")))
    print("EXPECTED " + " ".join(f"{k}={v}" for k, v in expected.items()))

    login_id = os.environ.get("NEWSTART_SEED_ADMIN_LOGIN_ID", "")
    password = os.environ.get("NEWSTART_SEED_ADMIN_PASSWORD", "")
    if not login_id or not password:
        raise RuntimeError("required ADMIN secrets are not configured")

    api = Api(login_id, password)
    if args.approve:
        return run_approve(api, expected["planned"])

    report = api.upload(body, dry_run=not args.write)
    print("MODE " + ("WRITE_REVIEW" if args.write else "DRY_RUN"))
    print("RESULT " + " ".join(f"{k}={report.get(k)}" for k in COUNT_FIELDS))
    problems = check_report(report, expected, args.write)
    for p in problems:
        print(f"CHECK_FAIL {p}")
    if not problems:
        print("CHECK_OK" + ("" if args.write else " DRY_RUN_ONLY no production records changed"))
    return 1 if problems else 0


def run_approve(api: "Api", expected_planned: int) -> int:
    """정리본 REVIEW 항목만 승인. 건수가 다르면 시작하지 않고, 실패하면 바로 멈춘다."""
    print("MODE APPROVE_ACTIVE")
    selected = select_summary_review_items(api.review_items(), SUMMARY_SOURCE)
    print(f"SELECTED reviewFromSummary={len(selected)}")
    problems = approval_gate(selected, expected_planned)
    if problems:
        for p in problems:
            print(f"CHECK_FAIL {p}")
        print("STOPPED no item approved")
        return 1
    approved = 0
    for item in selected:
        kid = item["knowledgeId"]
        try:
            api.approve(kid, APPROVE_REASON)
        except RuntimeError as exc:
            print(f"CHECK_FAIL approve id={kid}: {exc}")
            print(f"STOPPED approved={approved} remaining={len(selected) - approved}")
            return 1
        approved += 1
    active = sum(1 for item in selected if api.item_status(item["knowledgeId"]) == "ACTIVE")
    left = len(select_summary_review_items(api.review_items(), SUMMARY_SOURCE))
    print(f"RESULT approved={approved} nowActive={active} stillReview={left}")
    if active != expected_planned or left != 0:
        print(f"CHECK_FAIL nowActive={active} stillReview={left} expected {expected_planned}/0")
        return 1
    print("CHECK_OK")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except Exception as exc:
        print(f"FATAL {type(exc).__name__}: {exc}", file=sys.stderr)
        raise SystemExit(2)
