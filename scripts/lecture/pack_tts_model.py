#!/usr/bin/env python3
"""Build the licensed archive and its checksum from the official pinned revision."""
import argparse
from pathlib import Path

from tts_model import pack, snapshot

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", required=True, type=Path)
    args = parser.parse_args()
    print(pack(snapshot(), args.out))
