"""Render a validated HWPX in the server-created private working directory."""
import argparse
import base64
import os
import resource
import subprocess
from pathlib import Path


def embedded_image(url, resource_type):
    # Diagrams may contain embedded images. Never resolve file names or remote URLs.
    header, sep, value = url.partition(",")
    if sep and header.lower() in {"data:image/png;base64", "data:image/jpeg;base64",
                                 "data:image/gif;base64", "data:image/webp;base64"}:
        return base64.b64decode(value, validate=True)
    raise ValueError("external resource")


def render(kind):
    from rhwp import parse
    from cairosvg.surface import PDFSurface

    doc = parse("form.hwpx")
    if not 0 < doc.page_count <= 512:
        raise ValueError("page count")
    if kind == "docx":
        # The worker image provides a system-wide H2Orestart filter. Each job has an empty office profile.
        profile = Path("office").absolute().as_uri()
        office_env = dict(os.environ, SAL_DISABLESKIA="1",
                          JAVA_TOOL_OPTIONS="-Xmx192m -Xms16m -XX:+UseSerialGC -XX:ActiveProcessorCount=2 "
                                            "-XX:ReservedCodeCacheSize=48m -XX:CompressedClassSpaceSize=48m")
        subprocess.run(["soffice", "-env:UserInstallation=" + profile, "--headless", "--norestore",
                        "--convert-to", "docx:Office Open XML Text", "--outdir", ".", "form.hwpx"],
                       env=office_env, check=True, timeout=55, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        if not Path("form.docx").is_file():
            raise ValueError("DOCX renderer unavailable")
    if kind == "pdf":
        for i in range(doc.page_count):
            PDFSurface.convert(bytestring=doc.render_svg(i).encode(), url_fetcher=embedded_image,
                               write_to=f"page-{i}.pdf")
    Path("pages").write_text(str(doc.page_count), encoding="ascii")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("kind", choices=("pdf", "hwpx", "docx"))
    args = parser.parse_args()
    resource.setrlimit(resource.RLIMIT_FSIZE, (96 << 20, 96 << 20))
    resource.setrlimit(resource.RLIMIT_CPU, (60, 65))
    resource.setrlimit(resource.RLIMIT_AS, (2 << 30, 2 << 30))
    os.umask(0o077)
    render(args.kind)
