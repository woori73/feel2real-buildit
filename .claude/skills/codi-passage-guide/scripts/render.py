#!/usr/bin/env python3
"""코디 지문 해설서: 분석 JSON을 검사하고 HTML(과 PDF)로 만든다."""
import argparse
import html
import json
import re
import subprocess
import sys
from pathlib import Path

REQUIRED = ("source", "type", "title_ko", "title_en", "gist", "passage",
            "sentences", "flow", "grammar", "vocab", "exam", "quiz")
MARKS = (("**", "**", "b", "v"), ("{{", "}}", "mark", "x"), ("<<", ">>", "span", "sig"))


def plain(en):
    """표시 기호를 지운 영어."""
    return re.sub(r"\*\*|\{\{|\}\}|<<|>>|\[|\]", "", en)


def squash(text):
    return re.sub(r"\s+", " ", text).strip()


def check(d):
    """문제 목록을 돌려준다. 비어 있으면 통과."""
    missing = [k for k in REQUIRED if not d.get(k)]
    if missing:
        return ["빠진 칸: " + ", ".join(missing)]
    out = []
    joined = squash(" ".join(plain(c["en"]) for s in d["sentences"] for c in s["chunks"]))
    want = squash(d["passage"])
    if joined != want:
        a, b = joined.split(), want.split()
        i = next((k for k, (x, y) in enumerate(zip(a, b)) if x != y), min(len(a), len(b)))
        out.append(f"원문과 다름: {i + 1}번째 낱말 근처 — 분석 「{' '.join(a[i:i + 5])}」 / 원문 「{' '.join(b[i:i + 5])}」")
    nums = [s["n"] for s in d["sentences"]]
    if nums != list(range(1, len(nums) + 1)):
        out.append("문장 번호가 1부터 차례대로가 아님")
    for s in d["sentences"]:
        if not s.get("ko"):
            out.append(f"{s['n']}번 문장: 완성 번역 없음")
        text = " ".join(c["en"] for c in s["chunks"])
        for o, c in (("[", "]"), ("{{", "}}"), ("<<", ">>")):
            if text.count(o) != text.count(c):
                out.append(f"{s['n']}번 문장: {o} {c} 짝이 안 맞음")
        for c in s["chunks"]:
            if not c.get("ko"):
                out.append(f"{s['n']}번 문장: 「{plain(c['en'])}」 번역 없음")
            if any(c["en"].count(o) != c["en"].count(e) or c["en"].count("**") % 2
                   for o, e, _, _ in MARKS[1:]):
                out.append(f"{s['n']}번 문장: 표시가 덩어리 안에서 닫히지 않음 「{c['en']}」")
    if [n for f in d["flow"] for n in span(f["range"])] != nums:
        out.append("글의 흐름: 범위가 모든 문장을 차례대로 한 번씩 덮지 않음")
    for g in d["grammar"]:
        if g["s"] not in nums:
            out.append(f"어법 「{g['point']}」: 없는 문장 번호 {g['s']}")
    for e in d["exam"]:
        if not e.get("why"):
            out.append(f"내신 요소 「{e['type']}」: 근거 없음")
        if any(n not in nums for n in e["s"]):
            out.append(f"내신 요소 「{e['type']}」: 없는 문장 번호 {e['s']}")
    for i, q in enumerate(d["quiz"], 1):
        opts = re.findall(r"\[([^\]]+ / [^\]]+)\]", q["q"])
        answers = [a.strip() for a in q["a"].split(",")]
        if opts and (len(opts) != len(answers) or
                     any(a not in [x.strip() for x in o.split(" / ")] for o, a in zip(opts, answers))):
            out.append(f"확인 문제 {i}: 답 「{q['a']}」이 선택지에 없음")
    return out


def esc(t):
    return html.escape(str(t), quote=False)


def english(en):
    """표시 기호를 화면 표시로 바꾼다."""
    t = esc(en).replace("&lt;&lt;", "<<").replace("&gt;&gt;", ">>")
    for o, c, tag, cls in MARKS:
        t = re.sub(re.escape(o) + r"(.+?)" + re.escape(c), rf'<{tag} class="{cls}">\1</{tag}>', t)
    return re.sub(r"[\[\]]", lambda m: f'<i class="br">{m[0]}</i>', t)


def span(text):
    """「4~7」을 [4, 5, 6, 7]로 바꾼다."""
    ends = [int(x) for x in str(text).split("~")]
    return list(range(ends[0], ends[-1] + 1))


def num(n):
    return f'<span class="n">{n}</span>'


def section(title, body, cls=""):
    return f'<section class="{cls}"><h2>{title}</h2>{body}</section>'


def page(d):
    """지문 하나의 HTML."""
    sents = []
    for s in d["sentences"]:
        chunks = "".join(
            '<span class="c">' + (f'<small class="t">{esc(c["tag"])}</small>' if c.get("tag") else "")
            + f'<span class="e">{"" if i else num(s["n"])}{english(c["en"])}</span><small class="k">{esc(c["ko"])}</small></span>'
            for i, c in enumerate(s["chunks"]))
        role = f'<em class="role">{esc(s["role"])}</em>' if s.get("role") else ""
        sents.append(f'<div class="s{" key" if role else ""}">{role}{chunks}</div>')
    ko = {s["n"]: s["ko"] for s in d["sentences"]}
    flow = "".join(
        f'<li><p class="fh"><b>{esc(f["label"])}</b>{esc(f["text"])}</p>'
        f'<p>{" ".join(num(n) + esc(ko[n]) for n in span(f["range"]))}</p></li>' for f in d["flow"])
    # 해석이 긴 칸을 넓게 잡아 세 칸의 높이를 맞춘다.
    cols = " ".join(f'{max(8, sum(len(ko[n]) for n in span(f["range"])) ** 0.6):.0f}fr' for f in d["flow"])
    gram = "".join(
        f'<li>{num(g["s"])}<div><b>{esc(g["point"])}</b><p>{esc(g["explain"])}</p>'
        + (f'<p class="trap"><em>바꿔 내면</em>{esc(g["trap"])}</p>' if g.get("trap") else "") + "</div></li>"
        for g in d["grammar"])
    voc = "".join(f'<li><b>{esc(v["en"])}</b><span>{esc(v["ko"])}</span><small>{esc(v.get("rel", ""))}</small></li>'
                  for v in d["vocab"])
    exam = "".join(f'<li><p><em>{esc(e["type"])}</em>{"".join(num(n) for n in e["s"])}<b>{esc(e["what"])}</b></p>'
                   f'<p class="why">{esc(e["why"])}</p></li>' for e in d["exam"])
    quiz = "".join(f'<li><em>{esc(q["kind"])}</em><p>{esc(q["q"])}</p></li>' for q in d["quiz"])
    ans = " ".join(f"<b>{i}</b> {esc(q['a'])}" for i, q in enumerate(d["quiz"], 1))
    no = f'<strong>{esc(d["no"])}</strong>' if d.get("no") else ""
    return f"""<article>
<div class="side front">
<header><p class="src">{no}<span>{esc(d["type"])}</span><span>{esc(d["source"])}</span>
<span class="legend"><b class="v">동사</b><mark class="x">시험에 나올 곳</mark><span class="sig">신호어</span>
<span><i class="br">[ ]</i> 절·구 묶음</span></span></p>
<h1>{esc(d["title_ko"])}<small>{esc(d["title_en"])}</small></h1>
<p class="gist"><b>한 줄 요지</b>{esc(d["gist"])}</p></header>
<div class="read">{"".join(sents)}</div>
{section("글의 흐름과 전문 해석", f'<ol class="flow" style="--cols:{cols}">{flow}</ol>')}
</div>
<div class="side back">
{section("구문·어법", f'<ul class="gram">{gram}</ul>')}
{section("내신에 나올 요소", f'<ul class="exam">{exam}</ul>')}
{section("어휘", f'<ul class="voc">{voc}</ul>')}
{section("확인 문제", f'<ol class="quiz">{quiz}</ol><p class="ans"><em>정답</em>{ans}</p>', "keep")}
</div>
</article>"""


CSS = """
@page{size:A4;margin:9mm 12mm 11mm}
:root{--ink:#2a2521;--muted:#5e554c;--line:#e4dccf;--leaf:#207a58;--soft:#e3f1ea;--warn:#a8402f;--hl:#fbe7a6}
*{box-sizing:border-box;margin:0;padding:0}
body{font:9.4pt/1.55 'Pretendard','Noto Sans KR','Noto Sans CJK KR','Apple SD Gothic Neo','Malgun Gothic',sans-serif;
color:var(--ink);background:#fff;word-break:keep-all;-webkit-print-color-adjust:exact;print-color-adjust:exact}
article{max-width:186mm;margin:0 auto}.back,article+article{break-before:page}
em,i{font-style:normal}ul,ol{list-style:none}
.src{display:flex;gap:8px;align-items:center;color:var(--muted);font-size:8.6pt;flex-wrap:wrap}
.src strong{background:var(--leaf);color:#fff;border-radius:4px;padding:0 9px;font-size:10.5pt}
.legend{display:flex;gap:12px;margin-left:auto;font-size:7.8pt}
h1{font-size:15pt;line-height:1.35;margin-top:4px}h1 small{font-size:9.4pt;font-weight:400;color:var(--muted);margin-left:10px}
.gist{background:var(--soft);border-radius:5px;padding:4px 10px;margin:4px 0 5px;font-weight:600}
.gist b{color:var(--leaf);margin-right:10px;font-size:8.6pt}
.n{display:inline-flex;align-items:center;justify-content:center;width:14px;height:14px;border-radius:50%;
background:var(--leaf);color:#fff;font-size:7pt;font-weight:700;line-height:1;flex:none;margin-right:4px;vertical-align:1px}
.s{padding:3px 6px 0 25px;margin-bottom:3px;break-inside:avoid;border-left:3px solid transparent}
.s.key{border-left-color:var(--leaf);background:#f6faf8}
.role{float:right;color:var(--leaf);font-size:7.8pt;font-weight:700;border:1px solid var(--leaf);border-radius:4px;
padding:0 6px;margin-left:10px;line-height:1.5}
.c{display:inline-flex;flex-direction:column;vertical-align:bottom;margin:0 12px 4px 0;max-width:100%}
.c small{font-size:7.3pt;line-height:1.3}.t{color:var(--leaf);font-weight:700}
.e{position:relative;font-family:'Source Sans 3','Segoe UI','Helvetica Neue',Arial,sans-serif;font-size:10.8pt;line-height:1.38}
.e>.n{position:absolute;left:-19px;top:3px}.c .k{font-size:7.9pt;color:var(--muted)}
.v{font-weight:700;border-bottom:1.5px solid var(--leaf)}.x{background:var(--hl);color:inherit;padding:0 2px;border-radius:2px}
.sig{background:var(--ink);color:#fff;border-radius:3px;padding:0 4px;margin-right:2px}.br{color:var(--leaf);font-weight:700}
section{margin-top:12px}.front section{margin-top:7px}.keep{break-inside:avoid}
h2{font-size:11pt;color:var(--leaf);border-bottom:1.5px solid var(--leaf);padding-bottom:1px;margin-bottom:6px;break-after:avoid}
.flow{display:grid;grid-template-columns:var(--cols);gap:16px;font-size:8.7pt}
.flow li{border:1px solid var(--line);border-radius:5px;padding:5px 9px;position:relative}
.flow li+li::before{content:'→';position:absolute;left:-15px;top:40%;color:var(--leaf);font-weight:700}
.fh{font-weight:600;border-bottom:1px solid var(--line);padding-bottom:3px;margin-bottom:3px}.fh b{color:var(--leaf);margin-right:7px}
.gram,.exam{display:grid;grid-template-columns:1fr 1fr;gap:0 24px}
.gram li,.exam li{padding:5px 0;border-bottom:1px solid var(--line);break-inside:avoid}
.gram li{display:flex;gap:4px}.gram .n{margin-top:3px}
.trap{color:var(--warn)}.trap em{font-weight:700;margin-right:8px;font-size:8.2pt}
.exam em{color:var(--warn);font-weight:700;margin-right:8px}.exam b{margin-left:3px}.why{color:var(--muted)}
.voc{columns:2;column-gap:24px}.voc li{display:flex;gap:8px;align-items:baseline;padding:2px 0;border-bottom:1px solid var(--line);
break-inside:avoid}.voc b{min-width:82px}.voc small{margin-left:auto;color:var(--muted);text-align:right}
.quiz{counter-reset:q}.quiz li{counter-increment:q;padding:2px 0 4px 20px;position:relative}
.quiz li::before{content:counter(q);position:absolute;left:0;font-weight:700;color:var(--leaf)}
.quiz em{color:var(--muted);font-size:8.2pt}
.ans{border-top:1px solid var(--line);margin-top:4px;padding-top:4px;font-size:8.2pt;color:var(--muted)}.ans em{margin-right:10px}
.ans b{color:var(--leaf);margin-left:8px}
@media screen{body{padding:20px 16px}.back{margin-top:28px}}
@media screen and (max-width:600px){.flow,.gram,.exam{grid-template-columns:1fr}.flow li+li::before{content:'↓';left:48%;top:-19px}
.voc{columns:1}.legend{margin-left:0;flex-wrap:wrap}h1 small{display:block;margin:0}}
"""

PDF_JS = """const {chromium}=require('playwright');const {pathToFileURL}=require('url');
(async()=>{const b=await chromium.launch();const p=await b.newPage();
await p.setViewportSize({width:703,height:1046});await p.emulateMedia({media:'print'});
await p.goto(pathToFileURL(process.argv[1]).href);
const over=await p.evaluate(()=>{const bad=[];document.querySelectorAll('.side').forEach((e,i)=>{let z=1;
while(e.getBoundingClientRect().height>1036&&z>.8){z-=.01;e.style.zoom=z}
if(e.getBoundingClientRect().height>1036)bad.push(`${Math.floor(i/2)+1}번째 지문 ${i%2+1}쪽`)});return bad});
if(over.length)console.error('한 쪽에 다 들어가지 않아 쪽이 늘어남: '+over.join(', '));
await p.pdf({path:process.argv[2],preferCSSPageSize:true,printBackground:true,
displayHeaderFooter:true,headerTemplate:'<i></i>',footerTemplate:'<div style="width:100%;padding:0 12mm;font-size:7px;color:#5e554c;'+
'display:flex;justify-content:space-between"><span>Feel to Real · 코디 지문 해설서</span><span class="pageNumber"></span></div>'});
await b.close()})().catch(e=>{console.error(e.message);process.exit(1)})"""


def document(items):
    title = esc(items[0]["title_ko"])
    return (f'<!doctype html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" '
            f'content="width=device-width,initial-scale=1"><title>{title}</title><style>{CSS}</style></head>'
            f'<body>{"".join(page(d) for d in items)}</body></html>')


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("files", nargs="+")
    ap.add_argument("-o", "--out", default="해설서.html")
    ap.add_argument("--pdf", action="store_true")
    a = ap.parse_args(argv)
    items, bad = [], False
    for f in a.files:
        d = json.loads(Path(f).read_text(encoding="utf-8"))
        for m in check(d):
            bad = True
            print(f"{f}: {m}", file=sys.stderr)
        items.append(d)
    if bad:
        return 1
    out = Path(a.out).resolve()
    out.write_text(document(items), encoding="utf-8")
    print(out)
    if a.pdf:
        pdf = out.with_suffix(".pdf")
        if subprocess.run(["node", "-e", PDF_JS, str(out), str(pdf)]).returncode:
            return 2
        print(pdf)
    return 0


if __name__ == "__main__":
    sys.exit(main())
