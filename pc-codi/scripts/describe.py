"""새 버전 파일의 안내(codi-pc.json)를 만든다. PC 코디가 이것을 읽고 받은 파일이 맞는지 본다.

쓰는 법: describe.py <zip> <버전> <파일이 놓일 주소(끝이 /)> <만들 json>
"""
import hashlib
import json
import pathlib
import sys


def describe(archive, version, folder):
    data = pathlib.Path(archive).read_bytes()
    name = pathlib.Path(archive).name
    return {
        "format": 1,
        "product": "CodiPC",
        "version": version,
        "files": [{
            "platform": "win-x64",
            "name": name,
            "url": folder + name,
            "size": len(data),
            "sha256": hashlib.sha256(data).hexdigest(),
        }],
    }


if __name__ == "__main__":
    archive, version, folder, out = sys.argv[1:]
    pathlib.Path(out).write_text(json.dumps(describe(archive, version, folder)), encoding="utf-8")
