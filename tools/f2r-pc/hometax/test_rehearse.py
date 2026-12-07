from datetime import date
from io import StringIO
from pathlib import Path
import unittest
from unittest.mock import patch

import rehearse


class RehearsalTest(unittest.TestCase):
    def setUp(self):
        self.csv = (Path(__file__).parent / "rehearsal.csv").read_text(encoding="utf-8")

    def test_given_easy_csv_when_loaded_then_income_and_expense_stay_separate(self):
        totals, count = rehearse.fixture_totals(StringIO(self.csv))
        self.assertEqual(2, count)
        self.assertEqual(totals, dict(income_supply=30000, income_vat=3000,
                                      expense_supply=10000, expense_vat=1000))

    def test_given_unmarked_or_mixed_ledger_when_loading_then_reject_entire_preview(self):
        for old in ["CODI_HOMETAX_DEMO", "솔빛시연학원(가명)", "33000", "30000", "2026-12-01"]:
            with self.subTest(old=old), self.assertRaises(ValueError):
                rehearse.fixture_totals(StringIO(self.csv.replace(old, "", 1)))

    def test_given_vault_items_when_checked_then_require_unique_enabled_unexpired_demo_certificate(self):
        item = dict(kind="CERTIFICATE", label="홈택스 시연", enabled=True, expiresOn="2026-12-16")
        today = date(2026, 12, 16)
        self.assertTrue(rehearse.vault_certificate_ready([item], today))
        for items in [[], [item, item], [item | {"expiresOn": "2026-12-15"}], [item | {"enabled": False}],
                      [item | {"kind": "PASSWORD"}], [item | {"label": "다른 항목"}]]:
            self.assertFalse(rehearse.vault_certificate_ready(items, today))

    @patch.dict("os.environ", {"F2R_VAULT_DEVICE_TOKEN": "cv_rehearsal"})
    @patch("http.client.HTTPSConnection")
    def test_given_remote_redirect_when_checking_vault_then_no_second_request(self, connection):
        client = connection.return_value
        client.getresponse.return_value.status = 302
        with self.assertRaises(ValueError):
            rehearse.check_staging_vault()
        connection.assert_called_once_with("codi-staging.feel2real.co.kr", timeout=8)
        client.request.assert_called_once_with("GET", "/api/codi-vault-worker/items",
                                               headers={"Authorization": "Bearer cv_rehearsal"})
