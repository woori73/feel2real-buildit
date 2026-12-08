"""HOMETAX_FILL rehearsal on the academy PC. The only browser destination is a local preview."""
import argparse
import csv
from datetime import date, datetime, timedelta, timezone
from getpass import getpass
from uuid import UUID
import http.client
import json
import os
from pathlib import Path
import re
from time import monotonic

HERE = Path(__file__).resolve().parent
ACADEMY = "솔빛시연학원(가명)"
MARK = "CODI_HOMETAX_DEMO"


def fixture_totals(stream):
    rows = csv.DictReader(stream)
    fields = {"거래일", "사업체", "메모", "구분", "금액", "공급가액", "부가세"}
    if not fields <= set(rows.fieldnames or ()):
        raise ValueError("Easy 거래 CSV의 열을 확인해 주세요.")
    totals = dict(income_supply=0, income_vat=0, expense_supply=0, expense_vat=0)
    count = 0
    for row in rows:
        direction = {"수입": "income", "지출": "expense"}.get(row["구분"])
        if row["사업체"] != ACADEMY or row["메모"] != MARK or direction is None:
            raise ValueError("가명 시연 장부만 사용할 수 있습니다.")
        try:
            occurred = date.fromisoformat(row["거래일"])
        except (TypeError, ValueError):
            occurred = None
        if not occurred or (occurred.year, occurred.month) != (2026, 12):
            raise ValueError("2026년 12월 시연 장부를 확인해 주세요.")
        values = [row[k] for k in ("금액", "공급가액", "부가세")]
        if not all(isinstance(v, str) and re.fullmatch(r"[0-9]{1,12}", v) for v in values):
            raise ValueError("공급가액과 세액이 구분된 예시 거래가 필요합니다.")
        amount, supply, vat = map(int, values)
        if amount != supply + vat:
            raise ValueError("예시 거래 합계를 확인해 주세요.")
        totals[direction + "_supply"] += supply
        totals[direction + "_vat"] += vat
        count += 1
    if not count:
        raise ValueError("가명 장부에 거래가 없습니다.")
    return totals, count


def vault_certificate_ready(items, today):
    matches = [item for item in items if isinstance(item, dict) and item.get("kind") == "CERTIFICATE"
               and item.get("label") == "홈택스 시연" and item.get("enabled") is True]
    if len(matches) != 1:
        return False
    try:
        return date.fromisoformat(matches[0]["expiresOn"]) >= today
    except (ValueError, TypeError, KeyError):
        return False


def check_staging_vault():
    token = os.environ.get("F2R_VAULT_DEVICE_TOKEN", "")
    if not token.startswith("cv_") or not re.fullmatch(r"[A-Za-z0-9_-]+", token):
        raise ValueError("시험 학원 PC 연결을 확인해 주세요.")
    # Fixed staging origin. No redirects or transfers to the browser.
    connection = http.client.HTTPSConnection("codi-staging.feel2real.co.kr", timeout=8)
    try:
        connection.request("GET", "/api/codi-vault-worker/items",
                           headers={"Authorization": "Bearer " + token})
        response = connection.getresponse()
        if response.status == 200:
            body = response.read(262145)
            if len(body) > 262144:
                raise ValueError("시험 금고 응답을 확인해 주세요.")
            items = json.loads(body)
            if isinstance(items, list) and vault_certificate_ready(items, datetime.now(timezone(timedelta(hours=9))).date()):
                return
    except (OSError, http.client.HTTPException, ValueError):
        pass
    finally:
        connection.close()
    raise ValueError("시험 금고에서 사용 가능한 시연 인증서를 확인해 주세요.")


def live_publisher(job_id):
    id_text = str(UUID(job_id))
    ticket = os.environ.get("CODI_SCREEN_TICKET") or getpass("작업 화면 연결 코드: ")
    if not re.fullmatch(r"[a-f0-9-]{36}", ticket):
        raise ValueError("작업 화면 연결 코드를 확인해 주세요.")

    def publish(page, sequence):
        # Only this network-disabled, locally constructed rehearsal page is eligible.
        if page.url != "about:blank":
            raise ValueError("연습 화면만 공유할 수 있습니다.")
        jpeg = page.screenshot(type="jpeg", quality=70, animations="disabled")
        client = http.client.HTTPSConnection("codi-staging.feel2real.co.kr", timeout=5)
        try:
            client.request("POST", f"/api/codi-demo-worker/screens/{id_text}/frames/{sequence}", jpeg,
                           {"Content-Type": "image/jpeg", "X-Codi-Screen-Ticket": ticket})
            if client.getresponse().status != 204:
                raise ValueError("학원 PC 작업 화면을 연결하지 못했습니다.")
        finally:
            client.close()

    return publish


def show_preview(page, totals, count, publish=None):
    page.set_content((HERE / "preview.html").read_text(encoding="utf-8"))
    if publish:
        publish(page, 0)
    for sequence, (field, value) in enumerate(totals.items(), 1):
        page.locator("#" + field).evaluate("(input, value) => input.value = value", f"{value:,}")
        if publish:
            publish(page, sequence)
    page.locator("#status").evaluate("(status, text) => status.textContent = text",
                                     f"장부 {count}건 입력 완료 · 원장 확인 대기")
    if publish:
        publish(page, 5)


def main():
    from playwright.sync_api import sync_playwright
    parser = argparse.ArgumentParser(description="가명 학원 PC 홈택스 입력 연습")
    parser.add_argument("--ledger", type=Path, default=HERE / "rehearsal.csv")
    parser.add_argument("--screenshot", type=Path)
    parser.add_argument("--check-vault", action="store_true", help="시험 금고의 시연 인증서 준비 상태 확인")
    parser.add_argument("--chromium", help="설치된 Chromium 실행 파일")
    parser.add_argument("--live-job", help="승인 후 학원 PC가 가져간 시연 작업 번호")
    args = parser.parse_args()
    start = monotonic()
    with args.ledger.open(encoding="utf-8-sig", newline="") as stream:
        totals, count = fixture_totals(stream)
    if args.check_vault:
        check_staging_vault()
    publish = live_publisher(args.live_job) if args.live_job else None
    with sync_playwright() as pw:
        browser = pw.chromium.launch(executable_path=args.chromium, headless=bool(args.screenshot))
        context = browser.new_context(viewport={"width": 390, "height": 800}, offline=True)
        page = context.new_page()
        show_preview(page, totals, count, publish)
        print(f"원장 확인 대기 · {monotonic() - start:.3f}초", flush=True)
        if args.screenshot:
            page.screenshot(path=str(args.screenshot))
        else:
            input("확인을 마치면 Enter를 누르세요. ")
        browser.close()


if __name__ == "__main__":
    main()
