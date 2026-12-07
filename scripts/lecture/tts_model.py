"""Pinned Supertonic 2 files shared by the release packer and render workers."""
import gzip
import hashlib
import http.client
import os
from pathlib import Path
import re
import shutil
import sys
import tarfile
import tempfile
from urllib.error import URLError
from urllib.request import urlopen

MODEL = "supertonic-2"
REVISION = "75e6727618a02f323c720cba9478152d4bc16ca4"
BUNDLE = f"{MODEL}-{REVISION[:12]}.tar.gz"
URL = f"https://feel2real.co.kr/models/{MODEL}/{BUNDLE}"
LIMIT = 1024 ** 3
REQUIRED = {"LICENSE", "config.json", "onnx/tts.json", "onnx/unicode_indexer.json",
            *(f"onnx/{name}.onnx" for name in ("duration_predictor", "text_encoder", "vector_estimator", "vocoder")),
            *(f"voice_styles/{voice}.json" for voice in ("F1", "F3", "F4", "M1", "M2", "M3"))}
ALLOWED = re.compile(r"(?:config\.json|LICENSE|(?:onnx|voice_styles)/[A-Za-z0-9._-]+\.(?:onnx|json))")


def snapshot():
    from huggingface_hub import snapshot_download
    return Path(snapshot_download(repo_id=f"Supertone/{MODEL}", revision=REVISION,
                                  allow_patterns=["config.json", "LICENSE", "onnx/*", "voice_styles/*"]))


def complete(folder):
    return all((folder / name).is_file() and (folder / name).stat().st_size > 0 for name in REQUIRED)


def model_files(folder):
    if not complete(folder):
        raise ValueError("모델 필수 파일 또는 LICENSE가 없습니다")
    return sorted(p.relative_to(folder).as_posix() for p in folder.rglob("*")
                  if p.is_file() and ALLOWED.fullmatch(p.relative_to(folder).as_posix()))


def checksum(path):
    with path.open("rb") as source:
        digest = hashlib.sha256()
        for chunk in iter(lambda: source.read(1024 * 1024), b""):
            digest.update(chunk)
        return digest.hexdigest()


def pack(folder, output):
    files = model_files(folder)
    output.mkdir(parents=True, exist_ok=True)
    target = output / BUNDLE
    with tempfile.TemporaryDirectory(dir=output) as temp:
        archive = Path(temp) / BUNDLE
        with archive.open("wb") as raw, gzip.GzipFile(filename="", fileobj=raw, mode="wb", compresslevel=9, mtime=0) as gz:
            with tarfile.open(fileobj=gz, mode="w|") as tar:
                for name in files:
                    info = tarfile.TarInfo(name)
                    info.size = (folder / name).stat().st_size
                    with (folder / name).open("rb") as source:
                        tar.addfile(info, source)
        sidecar = Path(temp) / (BUNDLE + ".sha256")
        sidecar.write_text(f"{checksum(archive)}  {BUNDLE}\n", encoding="ascii")
        archive.replace(target)
        sidecar.replace(output / sidecar.name)
    return target


def download(url, archive):
    with urlopen(url + ".sha256", timeout=30) as response:
        sidecar = response.read(257)
    if len(sidecar) > 256 or not re.fullmatch(rb"[0-9A-Fa-f]{64}(?:[ \t]+\*?[^\s]+)?\s*", sidecar):
        raise ValueError("모델 체크섬 형식 오류")
    with urlopen(url, timeout=90) as response, archive.open("wb") as target:
        size = 0
        for block in iter(lambda: response.read(1024 * 1024), b""):
            size += len(block)
            if size > LIMIT:
                raise ValueError("모델 묶음 크기 초과")
            target.write(block)
    if checksum(archive) != sidecar[:64].decode("ascii").lower():
        raise ValueError("모델 SHA256 불일치")


def unpack(archive, folder):
    size = 0
    with tarfile.open(archive, "r|gz") as tar:
        for member in tar:
            if not member.isfile() or not ALLOWED.fullmatch(member.name):
                raise ValueError("모델 묶음에 허용되지 않은 파일")
            size += member.size
            if size > LIMIT:
                raise ValueError("모델 파일 크기 초과")
            path = folder / member.name
            path.parent.mkdir(parents=True, exist_ok=True)
            with path.open("xb") as target, tar.extractfile(member) as source:
                shutil.copyfileobj(source, target)


def ensure_model(cache_dir, *, hf_fallback=True):
    from filelock import FileLock  # installed with huggingface_hub; supports Windows and Linux
    root = Path(cache_dir).expanduser()
    target = root / f"{MODEL}-{REVISION[:12]}"
    root.mkdir(parents=True, exist_ok=True)
    with FileLock(str(target) + ".lock"):
        if complete(target):
            return target
        with tempfile.TemporaryDirectory(dir=root) as work:
            folder, archive = Path(work) / "model", Path(work) / BUNDLE
            folder.mkdir()
            try:
                download(os.environ.get("F2R_TTS_MODEL_URL", URL), archive)
            except (URLError, TimeoutError, ConnectionError, http.client.IncompleteRead) as exc:
                if not hf_fallback:
                    raise RuntimeError("F2R 모델 서버에 연결할 수 없습니다") from exc
                print("F2R 모델 다운로드 실패. 공식 고정 리비전을 받습니다.", file=sys.stderr)
                src = snapshot()
                for name in model_files(src):
                    dest = folder / name
                    dest.parent.mkdir(parents=True, exist_ok=True)
                    shutil.copyfile(src / name, dest)
            else:
                unpack(archive, folder)
            if not complete(folder):
                raise ValueError("모델 필수 파일 또는 LICENSE가 없습니다")
            if target.exists():
                target.rename(Path(work) / "incomplete")
            folder.rename(target)
    return target
