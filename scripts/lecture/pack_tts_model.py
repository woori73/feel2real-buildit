#!/usr/bin/env python3
"""Build the licensed archive and its checksum from the official pinned revision."""
import argparse
from pathlib import Path

from tts_model import BUNDLE_SHA256, checksum, pack, snapshot

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", required=True, type=Path)
    args = parser.parse_args()
    archive = pack(snapshot(), args.out)
    if checksum(archive) != BUNDLE_SHA256:
        raise SystemExit("고정된 배포 SHA256과 다릅니다. 업로드를 중단하세요.")
    print(archive)
