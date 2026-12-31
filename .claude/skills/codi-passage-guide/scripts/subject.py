#!/usr/bin/env python3
"""코디 과목 판: 수학·국어·통합사회·통합과학 해설·워크북·기출예상문제를 JSON 하나로 만든다."""
import argparse
import ast
import base64
import json
import math
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import render
import tex

CIRCLE = "①②③④⑤"
NUMBER = CIRCLE + "⑥⑦⑧⑨⑩"  # 개념 고르기의 개념 목록
HERE = Path(__file__).resolve().parent
FONT = next((p for p in (HERE / "stix-math.woff2", HERE.parent / "assets" / "stix-math.woff2") if p.is_file()), None)  # 서버에서는 같은 폴더
COLOR = ("#1b6549", "#b3432b", "#2f5d9b", "#8a5a00")
CSS = render.CSS + """
math{font-family:'Codi Math','STIX Two Math','Cambria Math',math;font-size:1.08em;math-style:normal;text-indent:0;white-space:nowrap;word-break:normal}math math,mfrac>*{math-style:inherit}math[display=block]{margin:6px 0}
mtable mtd{padding:.12em .42em}.ol{border-top:1px solid;padding-top:.08em}mtable.cases mtd,mtable.aligned mtd{text-align:left;padding:.15em .5em .15em 0}
.sj{max-width:695px;margin:0 auto;font-size:var(--fs,10pt);line-height:1.6;word-break:keep-all;overflow-wrap:anywhere}.sj+.sj{break-before:page;margin-top:28px}
.sj h1{font-size:19pt;margin:2px 0}.sj .top{border-bottom:2.5px solid var(--leaf);padding-bottom:7px;margin-bottom:10px}.sj .top small{color:var(--leaf);font-weight:700}
.sj h2{font-size:12.5pt;color:var(--leaf);margin:14px 0 5px;break-after:avoid}.sj h3{font-size:10.5pt;margin:9px 0 3px;break-after:avoid}
.sj .gp{break-inside:avoid}.sj ul{margin:0;padding-left:20px;list-style:disc}.sj ol{margin:0;padding-left:22px;list-style:decimal}.sj li{margin:3px 0;break-inside:avoid}.sj p{margin:4px 0}.sj mark{background:#fdeeb0;color:inherit;font-weight:700;padding:0 2px;border-radius:3px}
.sj .gist{background:var(--soft);border-radius:7px;padding:7px 12px;font-weight:700}.sj .trap{border-left:4px solid #b3432b;background:#fbf1ee;padding:5px 11px;margin:6px 0;break-inside:avoid}
.sj table{width:calc(100% - 1px);border-collapse:collapse;margin:6px 0;break-inside:avoid;font-size:.94em}.sj th,.sj td{border:1px solid #cfd6d2;padding:4px 7px;text-align:left;vertical-align:top}.sj thead th{background:#edf4f0}.sj .kx tr>:first-child{white-space:nowrap}
.sj figure{margin:6px 0;text-align:center;break-inside:avoid}.sj figure svg,.sj figure img{max-width:100%;height:auto}.sj figcaption{font-size:.85em;color:#555}
.sj .step{display:grid;grid-template-columns:58px 1fr;gap:3px 9px;margin:4px 0}.sj .step b{color:var(--leaf)}
.sj .bl{display:inline-block;min-width:5.2em;border-bottom:1px solid #333}.sj .ln{border-bottom:1px solid #b9ae9f;height:25px}
.sj .par{display:grid;grid-template-columns:1fr 148px;gap:4px 13px;border-top:1px solid #dcd6cb;padding:7px 0;break-inside:avoid}.sj .par .tx{font-family:'Noto Serif KR','Noto Serif CJK KR',serif;text-align:justify;text-indent:1em}
.sj .par h3{grid-column:1/-1;margin:0}.sj .par aside{font-size:.88em;color:#46514b;border-left:2px solid #cfe0d7;padding-left:8px}.sj .par .nt{grid-column:1/-1;font-size:.92em;background:#f5f7f6;border-radius:6px;padding:4px 10px}
.ex{font-family:'HCR Batang','Noto Serif KR','Noto Serif CJK KR',serif;color:#111}.ex .top{border-bottom:2px solid #111;text-align:center}.ex .top small{color:#111}
.ex .qs{columns:2;column-gap:26px;column-rule:1px solid #111}.ex .q{break-inside:avoid;padding-bottom:var(--room,26px)}.ex .q>p:first-child{padding-left:1.5em;text-indent:-1.5em}.ex .q .no{font-weight:700;margin-right:.4em}
.ex .bx{border:1px solid #111;padding:6px 9px;margin:6px 0}.ex .bogi::before{content:'< 보 기 >';display:block;text-align:center}.ex .bx p{padding-left:1.4em;text-indent:-1.4em}
.ex .op{display:grid;grid-template-columns:repeat(var(--c,5),auto);justify-content:space-between;gap:4px 10px;padding:0;list-style:none;margin-top:6px}.ex .op li{margin:0;padding-left:1.35em;text-indent:-1.35em}.ex .rd{column-span:all;border:1px solid #111;padding:9px 13px;margin-bottom:12px;columns:2;column-gap:24px;text-align:justify}.ex .rd p{text-indent:1em}
.nb{white-space:nowrap}.sj .tr{display:grid;grid-template-columns:1fr 1fr;border-top:1px solid #cfd6d2}.sj .tr>div{min-height:var(--h);padding:7px 12px 7px 0;border-bottom:1px solid #cfd6d2;break-inside:avoid}.sj .tr>div:nth-child(2n){padding:7px 0 7px 12px;border-left:1px solid #cfd6d2}.sj .tr b{color:var(--leaf)}
.sj .cb{display:flex;flex-wrap:wrap;gap:5px 18px;background:var(--soft);border-radius:7px;padding:7px 12px;margin:6px 0;break-inside:avoid;break-after:avoid}.sj .cb span{white-space:nowrap}
.sj .pk{break-inside:auto;table-layout:fixed}.sj .pk tr{break-inside:avoid}.sj .pk th:nth-child(1){width:30px}.sj .pk th:nth-child(3){width:76px}.sj .pk th:nth-child(4){width:34%}.sj .pk td{height:58px}.sj .pk td:first-child{font-weight:700;color:var(--leaf)}
.sj .rc{break-inside:avoid;border:1px solid #cfd6d2;border-radius:7px;padding:7px 12px 12px;margin:8px 0}.sj .rc p{display:flex;justify-content:space-between;gap:10px;margin:0}.sj .rc b{color:var(--leaf)}.sj .rc small{color:#555;white-space:nowrap}.sj ul.ck{list-style:'☐  '}
.sj .an{break-inside:avoid;border-top:1px solid #dcd6cb;padding:7px 0}.sj .an>b{color:var(--leaf)}
@media(max-width:600px){.nb{white-space:normal}.sj{padding:0 12px}.ex .qs,.ex .rd{columns:1}.sj .tr{grid-template-columns:1fr}.sj .tr>div:nth-child(2n){padding-left:0;border-left:0}.sj .par{grid-template-columns:1fr}.sj table{font-size:.84em}.sj th,.sj td{padding:3px 5px}}
@media print{body{margin:0;padding:0}.sj:last-of-type{margin-bottom:0}.sj figure:last-child{margin-bottom:0}.sj+.sj{margin-top:0}}
"""


# 마지막 쪽에 몇 줄만 남으면 조금(최대 16%) 줄여 앞쪽에 담는다.
FIT = """<script>addEventListener('load',()=>document.fonts.ready.then(()=>{if(innerWidth<700)return;document.querySelectorAll('.sj').forEach(e=>{
const P=995,h=()=>e.getBoundingClientRect().height,n=Math.floor(h()/P);if(n<1||h()%P>P*.3)return;let z=1;const set=()=>{e.style.zoom=z;e.style.maxWidth=695/z+'px'};
while(h()>n*P&&z>.845){z-=.01;set()}if(h()>n*P){z=1;set()}})}))</script>"""


def rich(text, blank=False):
    """[[핵심어]]는 형광(또는 빈칸), $수식$은 MathML."""
    out = []
    for k, part in enumerate(re.split(r"\[\[|\]\]", text)):
        body = re.sub(r"(\d) (?=(?:[mkcμ]?[mglLNJWVAsKΩ]|mL|Hz|kWh)(?![A-Za-z]))", "\\1\u00a0", tex.inline(part))
        out.append(f'<span class="bl">&nbsp;</span>' if k % 2 and blank else f"<mark>{body}</mark>" if k % 2 else body)
    # 수식 바로 뒤의 쉼표·조사가 다음 줄로 혼자 넘어가지 않게 붙인다
    return re.sub(r"(<math(?:(?!</math>).)*</math>)([^\s<]{1,6})(?=[\s<]|$)", r'<span class="nb">\1\2</span>', "".join(out), flags=re.S).replace("\n", "<br>")


SAFE = {"sin": math.sin, "cos": math.cos, "tan": math.tan, "exp": math.exp, "log": math.log, "sqrt": math.sqrt, "abs": abs, "pi": math.pi}


def formula(expr):
    """그래프 식을 계산 함수로. 사칙·거듭제곱과 정해진 함수만 받는다."""
    tree = ast.parse(expr, mode="eval")
    ok = (ast.Expression, ast.BinOp, ast.UnaryOp, ast.Constant, ast.Name, ast.Load, ast.Call, ast.Add, ast.Sub, ast.Mult,
          ast.Div, ast.Pow, ast.USub)
    for n in ast.walk(tree):
        if not isinstance(n, ok) or isinstance(n, ast.Name) and n.id not in {*SAFE, "x"} or isinstance(n, ast.Call) and n.keywords:
            raise ValueError(f"그래프 식에 쓸 수 없는 것이 있습니다: {expr}")
        if isinstance(n, ast.Constant):
            if type(n.value) not in (int, float):
                raise ValueError(f"그래프 식에 쓸 수 없는 것이 있습니다: {expr}")
            n.value = float(n.value)  # 큰 거듭제곱이 끝없이 계산되지 않게 한다
    code = compile(tree, "graph", "eval")
    return lambda x: eval(code, {"__builtins__": {}}, {**SAFE, "x": x})


def graph(g):
    """좌표 그래프 SVG. 곡선(curves)·꺾은선(lines)·넓이(areas)·점(points)·막대(bars)·글자(texts)."""
    W, H = g.get("size", (330, 230))
    (x0, x1), (y0, y1) = g["x"], g["y"]
    L, R, T, B = 34, 14, 14, 40 if len(g.get("xl", "x")) > 6 else 28
    X = lambda v: L + (v - x0) / (x1 - x0) * (W - L - R)
    Y = lambda v: H - B - (v - y0) / (y1 - y0) * (H - T - B)
    e = lambda s: render.html.escape(str(s))
    ax, ay = min(max(0, x0), x1), min(max(0, y0), y1)
    s = [f'<svg viewBox="0 0 {W} {H}" width="{W}" role="img" aria-label="{e(g.get("alt", "그래프"))}" font-size="11.5" font-family="Noto Sans KR,Noto Sans CJK KR,sans-serif">']

    def path(f, a, b):
        pts, n = [], 160
        for k in range(n + 1):
            x = a + (b - a) * k / n
            pts.append((x, f(x)))
        return pts
    for a in g.get("areas", []):
        up, dn = formula(a["top"]), formula(a.get("bottom", "0*x"))
        p = path(up, *a["x"]) + path(dn, *a["x"])[::-1]
        s.append('<polygon fill="#cfe0d7" points="' + " ".join(f"{X(x):.1f},{Y(y):.1f}" for x, y in p) + '"/>')
    for b in g.get("bars", []):
        w = b.get("w", .6)
        s.append(f'<rect x="{X(b["x"] - w / 2):.1f}" y="{Y(b["y"]):.1f}" width="{X(w) - X(0):.1f}" height="{Y(y0) - Y(b["y"]):.1f}" fill="{COLOR[b.get("c", 0)]}"/>')
    s.append(f'<g stroke="#222" fill="none"><path d="M{L - 6},{Y(ay):.1f}H{W - 6}m-6,-3l6,3l-6,3"/><path d="M{X(ax):.1f},{H - B + 6}V6m-3,6l3,-6l3,6"/></g>')
    s.append(f'<text x="{W - 6}" y="{Y(ay) + (29 if B == 40 else 16):.1f}" text-anchor="end">{e(g.get("xl", "x"))}</text><text x="{X(ax) + 7:.1f}" y="13">{e(g.get("yl", "y"))}</text>')
    for v, t in g.get("xt", []):
        s.append(f'<path d="M{X(v):.1f},{Y(ay) - 3:.1f}v6" stroke="#222"/><text x="{X(v):.1f}" y="{Y(ay) + 16:.1f}" text-anchor="middle">{e(t)}</text>')
    for v, t in g.get("yt", []):
        s.append(f'<path d="M{X(ax) - 3:.1f},{Y(v):.1f}h6" stroke="#222"/><text x="{X(ax) - 6:.1f}" y="{Y(v) + 4:.1f}" text-anchor="end">{e(t)}</text>')
    for k, c in enumerate(g.get("curves", [])):
        c = c if isinstance(c, dict) else {"f": c}
        run, runs = [], []
        for x, y in path(formula(c["f"]), *c.get("x", (x0, x1))):
            if y0 <= y <= y1:
                run.append(f"{X(x):.1f},{Y(y):.1f}")
            elif run:
                runs.append(run)
                run = []
        s += [f'<polyline fill="none" stroke="{COLOR[k % 4]}" stroke-width="2" points="{" ".join(r)}"/>' for r in runs + [run] if r]
    for k, ln in enumerate(g.get("lines", [])):
        dash = ' stroke-dasharray="4 3" stroke="#777"' if ln.get("dash") else f' stroke="{COLOR[ln.get("c", k) % 4]}" stroke-width="2"'
        s.append(f'<polyline fill="none"{dash} points="' + " ".join(f"{X(x):.1f},{Y(y):.1f}" for x, y in ln["p"]) + '"/>')
    for x, y, *t in g.get("points", []):
        s.append(f'<circle cx="{X(x):.1f}" cy="{Y(y):.1f}" r="3.2"/>' + (f'<text x="{X(x) + 6:.1f}" y="{Y(y) - 6:.1f}">{e(t[0])}</text>' if t else ""))
    s += [f'<text x="{X(x):.1f}" y="{Y(y):.1f}">{e(t)}</text>' for x, y, t in g.get("texts", [])]
    return "".join(s) + "</svg>"


def shape(g):
    """도형 SVG. 점(pts)·선분(seg)·점선(dash)·원(circle)·칠(fill)·각(angle)·직각(right)·길이(len). 비율은 좌표 그대로다."""
    pts, size, pad = g["pts"], g.get("size", 210), 24
    names = lambda t: re.findall(r"[A-Za-z]\d*′?", t)
    try:
        at = {k: (float(x), float(y)) for k, (x, y) in pts.items()}
        rings = [(*at[c], float(r)) for c, r in g.get("circle", [])]
        xs = [x for x, _ in at.values()] + [x + k * r for x, _, r in rings for k in (-1, 1)]
        ys = [y for _, y in at.values()] + [y + k * r for _, y, r in rings for k in (-1, 1)]
        z = size / max(max(xs) - min(xs), max(ys) - min(ys))
        P = {k: (pad + (x - min(xs)) * z, pad + (max(ys) - y) * z) for k, (x, y) in at.items()}
        W, H = 2 * pad + (max(xs) - min(xs)) * z, 2 * pad + (max(ys) - min(ys)) * z
        mid = (sum(x for x, _ in P.values()) / len(P), sum(y for _, y in P.values()) / len(P))
        e = lambda t: render.html.escape(str(t))
        way = lambda a, b: ((b[0] - a[0]) / math.dist(a, b), (b[1] - a[1]) / math.dist(a, b))
        poly = lambda t: " ".join(f"{P[n][0]:.1f},{P[n][1]:.1f}" for n in names(t))
        s = [f'<svg viewBox="0 0 {W:.0f} {H:.0f}" width="{W:.0f}" role="img" aria-label="{e(g.get("alt", "도형"))}" font-size="13" '
             'font-family="STIX Two Text,Noto Serif KR,Noto Serif CJK KR,serif" text-anchor="middle" fill="#111">']
        s += [f'<polygon fill="#e1e7e4" points="{poly(t)}"/>' for t in g.get("fill", [])]
        s += [f'<circle cx="{pad + (x - min(xs)) * z:.1f}" cy="{pad + (max(ys) - y) * z:.1f}" r="{r * z:.1f}" fill="none" stroke="#111"/>' for x, y, r in rings]
        s += [f'<polyline fill="none" stroke="#111" points="{poly(t)}"/>' for t in g.get("seg", [])]
        s += [f'<polyline fill="none" stroke="#111" stroke-dasharray="4 3" points="{poly(t)}"/>' for t in g.get("dash", [])]
        for t in g.get("right", []):
            a, o, b = (P[n] for n in names(t))
            u, v = way(o, a), way(o, b)
            s.append(f'<polyline fill="none" stroke="#111" points="{o[0] + 9 * u[0]:.1f},{o[1] + 9 * u[1]:.1f} {o[0] + 9 * (u[0] + v[0]):.1f},{o[1] + 9 * (u[1] + v[1]):.1f} {o[0] + 9 * v[0]:.1f},{o[1] + 9 * v[1]:.1f}"/>')
        for t, label in g.get("angle", []):
            a, o, b = (P[n] for n in names(t))
            u, v = way(o, a), way(o, b)
            m = math.hypot(u[0] + v[0], u[1] + v[1]) or 1
            turn = 1 if u[0] * v[1] - u[1] * v[0] > 0 else 0
            s.append(f'<path fill="none" stroke="#111" d="M{o[0] + 18 * u[0]:.1f},{o[1] + 18 * u[1]:.1f}A18,18 0 0 {turn} {o[0] + 18 * v[0]:.1f},{o[1] + 18 * v[1]:.1f}"/>'
                     f'<text x="{o[0] + 33 * (u[0] + v[0]) / m:.1f}" y="{o[1] + 33 * (u[1] + v[1]) / m + 4:.1f}">{e(label)}</text>')
        for t, label in g.get("len", []):
            a, b = (P[n] for n in names(t))
            u, c = way(a, b), ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2)
            k = 12 if (c[0] - mid[0]) * -u[1] + (c[1] - mid[1]) * u[0] >= 0 else -12
            s.append(f'<text x="{c[0] - k * u[1]:.1f}" y="{c[1] + k * u[0] + 4:.1f}">{e(label)}</text>')
        for n, q in P.items():
            if n in g.get("hide", []):
                continue
            u = way(mid, q) if math.dist(mid, q) > 1 else (0, 1)
            s.append((f'<circle cx="{q[0]:.1f}" cy="{q[1]:.1f}" r="2"/>' if n in g.get("dot", []) else "")
                     + f'<text x="{q[0] + 12 * u[0]:.1f}" y="{q[1] + 12 * u[1] + 4:.1f}">{e(n)}</text>')
    except (KeyError, ZeroDivisionError) as x:
        raise ValueError(f"도형의 점을 확인하세요: {x}") from x
    return "".join(s) + "</svg>"


def picture(path, root):
    """그림 파일을 문서 안에 넣는다. 묶음 폴더 밖의 파일은 받지 않는다."""
    f = (root / path).resolve()
    kind = {".png": "png", ".jpg": "jpeg", ".jpeg": "jpeg", ".webp": "webp"}.get(f.suffix.lower())
    if not kind or root.resolve() not in f.parents or not f.is_file():
        raise ValueError(f"그림 파일을 쓸 수 없습니다: {path}")
    return f'<img alt="" src="data:image/{kind};base64,{base64.b64encode(f.read_bytes()).decode()}">'


def table(rows, blank=False):
    head, *body = rows
    cell = lambda r, tag="td": "".join(f"<{tag}>{rich(c, blank)}</{tag}>" for c in r)
    kind = ' class="kx"' if all(len(re.sub(r"\[\[|\]\]", "", r[0])) < 9 and "$" not in r[0] for r in rows) else ""
    return f"<table{kind}><thead><tr>{cell(head, 'th')}</tr></thead><tbody>{''.join(f'<tr>{cell(r)}</tr>' for r in body)}</tbody></table>"


def block(b, root):
    """한 칸(제목·글·목록·표·그림·풀이 단계·문단 분석·개념 고르기·백지 설명·쓰는 줄)을 그린다."""
    (kind, v), = ((k, b[k]) for k in b if k not in ("cap", "blank"))
    blank = b.get("blank", False)
    items = lambda tag: f"<{tag}>" + "".join(f"<li>{rich(x, blank)}</li>" for x in v) + f"</{tag}>"
    if kind in ("h2", "h3", "p"):
        return f"<{kind}>{rich(v, blank)}</{kind}>"
    if kind in ("gist", "trap"):
        return f'<div class="{kind}">{rich(v, blank)}</div>'
    if kind in ("ul", "ol"):
        return items(kind)
    if kind == "table":
        return table(v, blank)
    if kind in ("graph", "shape", "image"):
        cap = f"<figcaption>{rich(b['cap'])}</figcaption>" if b.get("cap") else ""
        return f"<figure>{graph(v) if kind == 'graph' else shape(v) if kind == 'shape' else picture(v, root)}{cap}</figure>"
    if kind == "steps":
        return "".join(f'<div class="step"><b>{rich(a)}</b><div>{rich(t, blank)}</div></div>' for a, t in v)
    if kind == "para":
        return (f'<div class="par"><h3>{rich(v["head"])}</h3><div class="tx">{rich(v["text"], blank)}</div><aside>{rich(v["side"])}</aside>'
                f'<div class="nt">{rich(v["note"])}</div></div>')
    if kind == "try":
        return f'<div class="tr" style="--h:{v.get("room", 120)}px">' + "".join(
            f"<div><b>{n}.</b> {rich(t)}</div>" for n, t in enumerate(v["items"], 1)) + "</div>"
    if kind == "pick":
        rows = "".join(f"<tr><td>{n}</td><td>{rich(q['ask'])}</td><td></td><td></td></tr>" for n, q in enumerate(v["items"], 1))
        return ('<div class="cb">' + "".join(f"<span>{c} {rich(t)}</span>" for c, t in zip(NUMBER, v["from"])) + "</div>"
                f'<table class="pk"><thead><tr><th></th><th>문제</th><th>쓸 개념</th><th>그렇게 고른 단서</th></tr></thead><tbody>{rows}</tbody></table>')
    if kind == "recall":
        return "".join(f'<div class="rc"><p><b>{n}. {rich(t["topic"])}</b><small>책 덮고 1분 · 막힘없이 ☐　막힘 ☐</small></p>'
                       + '<div class="ln"></div>' * t.get("lines", 4) + "</div>" for n, t in enumerate(v, 1))
    if kind == "lines":
        return '<div class="ln"></div>' * v
    raise ValueError(f"모르는 칸: {kind}")


def grouped(blocks, root):
    """큰 제목부터 다음 큰 제목 앞까지를 한 덩어리로 묶어 되도록 쪽이 갈리지 않게 한다."""
    out = ""
    for k, b in enumerate(blocks):
        if k == 0 or "h2" in b:
            out += ("</div>" if k else "") + '<div class="gp">'
        out += block(b, root)
    return out + ("</div>" if blocks else "")


def question(n, q, root):
    point = f" [{q['pt']}점]" if q.get("pt") else ""
    body = f'<p><span class="no">{n}.</span>{rich(q["ask"])}{point}</p>'
    body += "".join(block(b, root) for b in q.get("show", []))
    if q.get("view"):
        body += '<div class="bx bogi">' + "".join(f"<p>{m}. {rich(t)}</p>" for m, t in zip("ㄱㄴㄷㄹ", q["view"])) + "</div>"
    if q.get("options"):
        longest = max(len(re.sub(r"\\[a-z]+|[${}]", "", o)) for o in q["options"])
        cols = 5 if longest < 5 else 3 if longest < 9 else 1
        body += f'<ul class="op" style="--c:{cols}">' + "".join(f"<li>{c} {rich(o)}</li>" for c, o in zip(CIRCLE, q["options"])) + "</ul>"
    if q.get("lines"):
        body += '<div class="ln"></div>' * q["lines"]
    return f'<div class="q">{body}</div>'


def listed(d, kind):
    """워크북에 든 「개념 고르기」(pick)나 「백지 설명」(recall) 칸."""
    return [b[kind] for b in d.get("workbook") or [] if isinstance(b, dict) and kind in b]


def drill_problems(d):
    """개념 고르기는 목록에 있는 개념만 답이 되고, 여러 개념이 섞여야 고르는 연습이 된다."""
    out = []
    for v in listed(d, "pick"):
        names, items = v.get("from") or [], v.get("items") or []
        if not 3 <= len(names) <= len(NUMBER) or len(set(names)) != len(names):
            out.append(f"개념 고르기: 서로 다른 개념 3~{len(NUMBER)}개가 아님")
        for n, q in enumerate(items, 1):
            ans = q.get("answer")
            if not isinstance(ans, list) or not ans or any(a not in names for a in ans):
                out.append(f"개념 고르기 {n}번: answer가 from에 있는 개념의 목록이 아님")
            if not q.get("ask") or not q.get("why"):
                out.append(f"개념 고르기 {n}번: 문제나 고르는 단서(why) 없음")
        if len({str(q.get("answer")) for q in items}) < 2:
            out.append("개념 고르기: 답이 모두 같거나 문제가 하나뿐임. 여러 개념을 섞어야 함")
    for v in listed(d, "recall"):
        out += [f"백지 설명 {n}번: 주제(topic)나 꼭 들어갈 말(say) 없음" for n, t in enumerate(v, 1) if not t.get("topic") or not t.get("say")]
    return out


def drill_key(d):
    """개념 고르기 정답과 백지 설명 확인표. 워크북 칸에서 저절로 만들어 답이 어긋나지 않는다."""
    out = ""
    for v in listed(d, "pick"):
        name = lambda a: f"{NUMBER[v['from'].index(a)]} {rich(a)}"
        out += "<h3>개념 고르기</h3><ol>" + "".join(f"<li><b>{', '.join(map(name, q['answer']))}</b> — {rich(q['why'])}</li>" for q in v["items"]) + "</ol>"
    for v in listed(d, "recall"):
        out += "<h3>백지 설명 확인표</h3><p>설명할 때 빠뜨린 말에 표시하고, 그 부분만 해설에서 다시 읽는다.</p>" + "".join(
            f'<div class="gp"><b>{n}. {rich(t["topic"])}</b><ul class="ck">' + "".join(f"<li>{rich(s)}</li>" for s in t["say"]) + "</ul></div>" for n, t in enumerate(v, 1))
    return out


def check(d):
    """빠지거나 어긋난 곳을 모두 돌려준다. 비어 있으면 통과."""
    out = [f"빠진 칸: {k}" for k in ("subject", "title", "guide", "workbook", "exam") if not d.get(k)]
    for n, q in enumerate((d.get("exam") or {}).get("items", []), 1):
        if not q.get("answer") or not q.get("why"):
            out.append(f"{n}번: 정답이나 해설 없음")
        if q.get("options"):
            if len(q["options"]) != 5 or len(set(q["options"])) != 5:
                out.append(f"{n}번: 서로 다른 선택지 5개가 아님")
            if q.get("answer") not in list(CIRCLE):
                out.append(f"{n}번: 정답이 ①~⑤가 아님")
        elif not q.get("lines") and not q.get("short"):
            out.append(f"{n}번: 선택지도 쓰는 줄도 없음")
        if q.get("lines") and not q.get("rubric"):
            out.append(f"{n}번: 서술형 채점 기준 없음")
    return out + drill_problems(d)


def document(d, root=Path(".")):
    """해설 → 워크북 → 기출예상문제 → 정답과 해설 HTML."""
    problems = check(d)
    if problems:
        raise ValueError("\n".join(problems))
    top = lambda name: f'<div class="top"><small>{rich(d["subject"])} · {name}</small><h1>{rich(d["title"])}</h1></div>'
    part = lambda name, blocks: f'<section class="sj">{top(name)}{grouped(blocks, root)}</section>'
    ex, items = d["exam"], d["exam"]["items"]
    read = '<div class="rd">' + "".join(f"<p>{rich(p)}</p>" for p in ex["passage"]) + "</div>" if ex.get("passage") else ""
    paper = (f'<section class="sj ex" style="--room:{ex.get("room", 26)}px">{top("기출예상문제")}<div class="qs">{read}'
             + "".join(question(n, q, root) for n, q in enumerate(items, 1)) + "</div></section>")
    quick = [items[k:k + 5] for k in range(0, len(items), 5)]
    keys = "".join(f"{k * 5 + j}.&nbsp;{rich(q['answer'])}　" for k, row in enumerate(quick) for j, q in enumerate(row, 1) if not q.get("lines"))
    ans = f'<section class="sj">{top("정답과 해설")}<div class="gist">{keys}</div>'
    drill = drill_key(d)
    if d.get("wbkey") or drill:
        ans += f"<h2>워크북 정답</h2>{''.join(block(b, root) for b in d.get('wbkey') or [])}{drill}<h2>기출예상문제 해설</h2>"
    for n, q in enumerate(items, 1):
        ans += f'<div class="an"><b>{n}. 정답 {rich(q["answer"])}</b>' + "".join(f"<p>{rich(w)}</p>" for w in q["why"])
        ans += (table([["채점 기준", "배점"], *q["rubric"]]) if q.get("rubric") else "") + "</div>"
    font = (f"@font-face{{font-family:'Codi Math';src:url(data:font/woff2;base64,{base64.b64encode(FONT.read_bytes()).decode()})}}"
            if "<math" in ans + paper + "".join(block(b, root) for b in d["guide"] + d["workbook"]) else "")
    title = render.html.escape(f'{d["subject"]} {d["title"]}')
    return (f'<!doctype html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">'
            f'<title>{title}</title><style>{font}{CSS}</style></head><body>{part("해설", d["guide"])}{part("워크북", d["workbook"])}{paper}{ans}</section>{FIT}</body></html>')


def from_topic(t):
    """암기 정리 주제 하나로 해설 칸·워크북 칸·워크북 정답을 만든다."""
    guide = [{"h2": t["title"]}, {"gist": t["line"]}, {"ul": t["points"]}, *([{"table": t["table"]}] if t["table"] else []),
             *({"trap": x} for x in t["traps"])]
    hide = [[c if j == 0 else f"[[{c}]]" if (i + j) % 2 else c for j, c in enumerate(r)] for i, r in enumerate(t["table"][1:])]
    work = [{"h2": t["title"]}, {"h3": "빈칸 채우기"}, {"ol": t["points"], "blank": True},
            *([{"h3": "표 완성하기"}, {"table": [t["table"][0], *hide], "blank": True}] if hide else []),
            {"h3": "맞으면 O, 틀리면 X를 쓰고 틀린 까닭 쓰기"}, {"ol": [f"{o['text']} (　　)" for o in t["ox"]]}]
    key = [{"h3": t["title"]}, {"p": "빈칸: " + " / ".join(w for p in t["points"] for w in re.findall(r"\[\[(.+?)\]\]", p))},
           {"ol": [f"{'O' if o['right'] else 'X'} — {o['why']}" for o in t["ox"]]}]
    return guide, work, key


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("data", help="과목 판 JSON")
    ap.add_argument("-o", "--out", default="과목판.html")
    a = ap.parse_args()
    src = Path(a.data)
    try:
        page = document(json.loads(src.read_text(encoding="utf-8")), src.parent)
    except ValueError as e:
        sys.exit(str(e))
    Path(a.out).write_text(page, encoding="utf-8")


if __name__ == "__main__":
    main()
