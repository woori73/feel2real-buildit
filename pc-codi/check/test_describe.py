import hashlib
import pathlib
import sys
import tempfile
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).parent.parent / "scripts"))
import describe  # noqa: E402


class DescribeTest(unittest.TestCase):
    def test_given_a_zip_when_described_then_size_hash_and_address_are_right(self):
        # given
        with tempfile.TemporaryDirectory() as folder:
            archive = pathlib.Path(folder) / "CodiPC-1.0.7.zip"
            archive.write_bytes(b"new version")
            # when
            told = describe.describe(archive, "1.0.7", "https://example.test/")
        # then
        self.assertEqual(("CodiPC", "1.0.7"), (told["product"], told["version"]))
        self.assertEqual("https://example.test/CodiPC-1.0.7.zip", told["files"][0]["url"])
        self.assertEqual((11, hashlib.sha256(b"new version").hexdigest()), (told["files"][0]["size"], told["files"][0]["sha256"]))
