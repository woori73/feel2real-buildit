"""F2R 서버용 입구: 표준 입력으로 JSON을 받아 검사하고, 브라우저에서 바로 인쇄할 HTML을 돌려준다."""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import render  # noqa: E402
import sheet  # noqa: E402
import workbook  # noqa: E402

# 화면에서도 인쇄 폭(703px)으로 그려 글자 맞춤이 PDF와 같게 한다. 한 쪽을 넘치면 80%까지 줄인다.
SCREEN = """<style>@media screen{html{background:#eee}body{width:751px;margin:0 auto;padding:20px 24px;background:#fff}
.side+.side,article+article{margin-top:34px}.bar{position:sticky;top:0;z-index:9;display:flex;justify-content:flex-end;padding:6px 0}
.bar button{border:0;border-radius:8px;background:#207a58;color:#fff;font:700 16px/1 sans-serif;padding:13px 20px}}
@media print{.bar{display:none}}</style>"""
BAR = '<div class="bar"><button type="button" onclick="print()">인쇄 · PDF 저장</button></div>'
SHRINK = """<script>document.fonts.ready.then(()=>document.querySelectorAll('.side:not(.flow)').forEach(e=>{let z=1;
while(e.getBoundingClientRect().height>1036&&z>.8){z-=.01;e.style.zoom=z}}))</script>"""


def web(page):
    """완성된 문서를 휴대폰에서도 인쇄 모양 그대로 보이게 한다."""
    page = page.replace("width=device-width,initial-scale=1", "width=751", 1)
    page = page.replace("</head><body>", f"{SCREEN}</head><body>{BAR}", 1)
    return page.replace("</body></html>", f"{SHRINK}</body></html>")


def build(d):
    """problems가 있으면 아무것도 만들지 않는다."""
    guide, pack, profile = d["guide"], d.get("pack"), d.get("profile")
    problems = render.check(guide)
    if pack and not profile:
        problems.append("워크북·예상문제에는 학교 출제 방식(profile)이 필요함")
    if pack and guide.get("kind") == "story":
        problems.append("이야기 지문(43~45번)은 해설서만 만들 수 있음")
    if pack and not problems:
        problems = workbook.check(pack, guide, profile)
    if problems:
        return {"problems": problems}
    old = d.get("before")
    return {"problems": [], "changed": workbook.changed(old, pack) if old and pack else [],
            "guideHtml": web(render.document([guide])),
            "workbookHtml": web(workbook.document(pack, guide, profile)) if pack else None}


def build_sheet(d):
    """저장해 둔 여러 지문의 문항을 한 벌로 묶는다."""
    profile, items = d["profile"], d["items"]
    problems = []
    for k, it in enumerate(items, 1):
        bad = workbook.check(it["pack"], it["guide"], {**profile, "recipe": [q["pattern"] for q in it["pack"]["questions"]]})
        problems += [f"{k}번째 지문: {b}" for b in bad]
    if problems:
        return {"problems": problems}
    groups, tail, order, problems = sheet.combine(items, d.get("points"))
    if problems:
        return {"problems": problems}
    return {"problems": [], "count": len(order), "total": sheet.total(order),
            "workbookHtml": web(sheet.document(d["title"], profile, groups, tail, order))}


def main():
    try:
        d = json.load(sys.stdin)
        out = build_sheet(d) if "items" in d else build(d)
    except KeyError as e:
        out = {"problems": [f"빠진 칸: {e.args[0]}"]}
    except (AttributeError, IndexError, TypeError, ValueError) as e:
        out = {"problems": [f"데이터 형식이 다름: {e}"]}
    json.dump(out, sys.stdout, ensure_ascii=True)


if __name__ == "__main__":
    main()
