import importlib.util
import sys
import unittest
from pathlib import Path
from unittest.mock import patch

# The policy uses only the SES receipt event. CI does not need AWS credentials.
spec = importlib.util.spec_from_file_location("relay", Path(__file__).with_name("ses_relay.py"))
relay = importlib.util.module_from_spec(spec)
with patch.dict(sys.modules, {"boto3": object()}):
    spec.loader.exec_module(relay)


class ReceiptPolicyTest(unittest.TestCase):
    domain = "inbox.example.test"
    address = "inbox-" + "a" * 48 + "@" + domain

    def receipt(self):
        return {"receipt": {"recipients": [self.address], "spamVerdict": {"status": "PASS"},
                            "virusVerdict": {"status": "PASS"}}}

    def test_given_scanned_single_recipient_when_routing_then_only_the_envelope_address_is_used(self):
        event = self.receipt()
        event["mail"] = {"destination": ["not-the-recipient@example.test"]}
        self.assertEqual(self.address, relay.accepted_recipient(event, self.domain))

    def test_given_failed_or_absent_verdict_when_routing_then_drop(self):
        for verdict in ("virusVerdict", "spamVerdict"):
            for status in ("FAIL", "GRAY", "PROCESSING_FAILED", None):
                with self.subTest(verdict=verdict, status=status):
                    event = self.receipt()
                    event["receipt"][verdict] = {"status": status}
                    self.assertIsNone(relay.accepted_recipient(event, self.domain))

    def test_given_multiple_or_foreign_recipients_when_routing_then_drop(self):
        for recipients in ([self.address, self.address], ["unknown@" + self.domain], ["wrong@example.test"]):
            event = self.receipt()
            event["receipt"]["recipients"] = recipients
            self.assertIsNone(relay.accepted_recipient(event, self.domain))

