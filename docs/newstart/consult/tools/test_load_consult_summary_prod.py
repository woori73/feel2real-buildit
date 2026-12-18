"""load_consult_summary_prod 순수 함수 given/when/then 테스트(네트워크 없음)."""
import json
import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import load_consult_summary_prod as loader  # noqa: E402

SUMMARY = pathlib.Path(__file__).resolve().parent.parent / "nontaemyeon_consult_summary_2026-12-18.json"


class ExpectedCountsTest(unittest.TestCase):
    def test_repository_summary_counts_45(self):
        # given: 저장소 정리본
        doc = json.loads(SUMMARY.read_text(encoding="utf-8"))
        # when
        counts = loader.expected_counts(doc)
        # then
        self.assertEqual(counts, {"ownerRules": 8, "topics": 8, "openChecks": 1,
                                  "consults": 28, "planned": 45})


class CheckReportTest(unittest.TestCase):
    def setUp(self):
        self.expected = {"ownerRules": 8, "topics": 8, "openChecks": 1, "consults": 28, "planned": 45}
        self.ok = {"dryRun": True, "planned": 45, "created": 45, "skipped": 0, "ownerRules": 8,
                   "topics": 8, "openChecks": 1, "consults": 28, "needsCheck": 2,
                   "activeCreated": 0, "errors": []}

    def test_matching_dry_run_passes(self):
        # given / when
        problems = loader.check_report(self.ok, self.expected, write=False)
        # then
        self.assertEqual(problems, [])

    def test_wrong_count_or_active_fails(self):
        # given
        bad = dict(self.ok, planned=44, activeCreated=1)
        # when
        problems = loader.check_report(bad, self.expected, write=False)
        # then
        self.assertTrue(any(p.startswith("planned=44") for p in problems))
        self.assertTrue(any(p.startswith("activeCreated=1") for p in problems))

    def test_dry_run_response_in_write_mode_fails(self):
        # given: 쓰기 모드인데 서버가 dryRun=true로 답함
        # when
        problems = loader.check_report(self.ok, self.expected, write=True)
        # then
        self.assertTrue(any(p.startswith("dryRun=") for p in problems))

    def test_second_write_run_all_skipped_passes(self):
        # given: 이미 적재된 뒤 다시 쓰기 실행
        again = dict(self.ok, dryRun=False, created=0, skipped=45)
        # when
        problems = loader.check_report(again, self.expected, write=True)
        # then
        self.assertEqual(problems, [])


if __name__ == "__main__":
    unittest.main()
