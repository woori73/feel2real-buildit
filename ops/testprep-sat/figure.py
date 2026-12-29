#!/usr/bin/env python3
"""문항의 figure(JSON 설명)를 시험지 모양 SVG로 그린다. 사용: python3 figure.py 묶음.json 저장폴더  (그림마다 qNN.svg)
type 여덟 가지
 xy   {"type":"xy","x":[최소,최대,눈금],"y":[…],"xlabel":"","ylabel":"","items":[{"fn":"x**2-3","from":-2,"to":3},{"line":[[0,1],[4,5]]},{"points":[[1,2]]},{"label":[1,2,"P"]}]}
      그 밖의 항목: {"path":[[x,y],…]} 이은 선, {"open":[[x,y]]} 빈 점, {"area":[[x,y],…]} 색칠한 영역, {"slope":"x-y","step":1} 기울기장. 선에 "solid":true면 늘 실선
 bar·line {"type":"bar","title":"","xlabel":"","ylabel":"","y":[0,최대,눈금],"categories":["2018"],"series":[{"name":"","values":[3]}]}
 dot  {"type":"dot","xlabel":"","x":[최소,최대,눈금],"counts":{"3":2}}
 geo  {"type":"geo","points":{"A":[0,0]},"names":["A"],"segments":[["A","B"]],"circles":[["O",5]],"right":[["A","B","C"]],"labels":[[1,2,"12"]]}  (right의 가운데가 직각)
      물리에 쓰는 항목: "arrows":[["A","B"]] A에서 B로 가는 화살표(힘·속도), "dashed":[["A","B"]] 점선. 화살표·선의 이름은 labels로 적는다
 particles {"type":"particles","boxes":[{"name":"Before","atoms":[[20,30,"X"],[30,30,"Y"]]}],"key":{"X":"H","Y":"Cl"}}   입자 그림. 좌표 0~100, 지름은 10이므로 붙은 원자는 10쯤 떨어지게 둔다. 종류는 X·Y·Z
 hist {"type":"hist","xlabel":"","ylabel":"Frequency","edges":[0,10,20,30],"counts":[3,8,2],"y":[0,10,2]}   막대가 붙은 히스토그램. 칸의 너비는 모두 같다
 box  {"type":"box","xlabel":"","x":[0,100,10],"boxes":[{"name":"A","five":[12,30,41,55,80],"out":[97]}]}   five = 최소·Q1·중앙값·Q3·최대(이상점을 뺀 수염 끝), out = 이상점
 econ {"type":"econ","title":"","xlabel":"Quantity","ylabel":"Price","curves":[{"points":[[10,90],[90,10]],"label":"D","smooth":false}],"guides":[{"at":[50,50],"x":"Q_1","y":"P_1"}],"dots":[[50,50,"E"]],"areas":[{"points":[[0,90],[0,50],[50,50]],"label":"A"}]}
      좌표는 가로·세로 모두 0~100. 「Q_1」은 아래 첨자. 그래프 둘을 나란히 두려면 {"type":"econ","panels":[그래프, 그래프]}"""
import ast, json, math, os, re, sys
from html import escape

W, H, INK = 360, 280, "#1f2933"
FILL = ["#4a5568", "#a0aec0", "#e2e8f0"]
DASH = ["", "6 4", "2 3"]
OPS = (ast.Expression, ast.BinOp, ast.UnaryOp, ast.Constant, ast.Name, ast.Load, ast.Add, ast.Sub, ast.Mult, ast.Div, ast.Pow, ast.USub, ast.Call)
FN = {"sqrt": math.sqrt, "abs": abs, "sin": math.sin, "cos": math.cos, "pi": math.pi, "exp": math.exp, "log": math.log}

def function(src, names=("x",)):
    tree = ast.parse(src, mode="eval")
    for n in ast.walk(tree):
        if not isinstance(n, OPS) or (isinstance(n, ast.Name) and n.id not in (*FN, *names)): raise ValueError(f"쓸 수 없는 식 {src}")
    code = compile(tree, "fn", "eval")
    return lambda *v: eval(code, {"__builtins__": {}}, {**FN, **dict(zip(names, v))})

def num(v):
    return f"{v:g}".replace("-", "−")

def text(x, y, s, size=12, anchor="middle", extra=""):
    s = re.sub(r"\*([^*]+)\*", r'<tspan font-style="italic">\1</tspan>', escape(str(s)))
    return f'<text x="{x:.1f}" y="{y:.1f}" font-size="{size}" text-anchor="{anchor}" fill="{INK}" {extra}>{s}</text>'

def seg(a, b, w=1.6, color=INK, dash=""):
    return f'<line x1="{a[0]:.1f}" y1="{a[1]:.1f}" x2="{b[0]:.1f}" y2="{b[1]:.1f}" stroke="{color}" stroke-width="{w}"' + (f' stroke-dasharray="{dash}"' if dash else "") + "/>"

def ticks(lo, hi, step):
    return [lo + i * step for i in range(int(round((hi - lo) / step)) + 1)]

def wrap(body, w=W, h=H):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {w} {h}" width="{w}" height="{h}" font-family="Georgia, \'Times New Roman\', serif">'
            f'<rect width="{w}" height="{h}" fill="#fff"/>' + "".join(body) + "</svg>\n")

# 눈금 숫자 둘레의 격자선만 지우는 흰 테(축·곡선보다 아래에 그린다)
HALO = 'stroke="#fff" stroke-width="3" paint-order="stroke"'

def draw_xy(f):
    (x0, x1, sx), (y0, y1, sy) = f["x"], f["y"]
    L, R, T, B = 52, 344, 16, 236
    px = lambda x: L + (x - x0) / (x1 - x0) * (R - L)
    py = lambda y: B - (y - y0) / (y1 - y0) * (B - T)
    out = [seg((px(t), T), (px(t), B), .7, "#cbd5e0") for t in ticks(x0, x1, sx)] + [seg((L, py(t)), (R, py(t)), .7, "#cbd5e0") for t in ticks(y0, y1, sy)]
    ax, ay = min(max(0, y0), y1), min(max(0, x0), x1)
    low = x0 >= 0 and y0 < 0 < y1 and bool(f.get("xlabel"))  # 재거나 셈한 값이 음수까지 내려가는 그래프는 가로 숫자를 맨 아래에 적는다
    inside = not low and (x0 < 0 < x1 or y0 < 0 < y1)
    pts = [(px(x), py(y)) for it in f["items"] for x, y in it.get("points", []) + it.get("open", [])]
    names = []
    for t in ticks(x0, x1, sx):
        if inside and abs(t) < 1e-9: continue
        x, y = px(t), (B if low else py(ax)) + 15
        if any(abs(a - x) < 7 and abs(b - y + 4) < 9 for a, b in pts): x += 9
        names.append((x, y, num(t), 11, "middle", ""))
    names += [(px(ay) - 6, py(t) + 4, num(t), 11, "end", "") for t in ticks(y0, y1, sy) if not (inside and abs(t) < 1e-9)]
    if inside: names.append((px(ay) - 8, py(ax) + 13, "O", 11, "end", 'font-style="italic"'))
    halo = [text(*n[:5], n[5] + " " + HALO).replace(INK, "#fff") for n in names]
    out += [f'<polygon points="{" ".join(f"{px(x):.1f},{py(y):.1f}" for x, y in it["area"])}" fill="#cbd5e0" stroke="none"/>' for it in f["items"] if "area" in it]
    out += halo + [seg((L, py(ax)), (R, py(ax)), 1.4), seg((px(ay), T), (px(ay), B), 1.4)]
    k, dots = 0, []
    for it in f["items"]:
        dash = "" if it.get("solid") else DASH[k % 3]
        if "fn" in it:
            fn, a, b, run = function(it["fn"]), it.get("from", x0), it.get("to", x1), []
            for i in range(241):
                x = a + (b - a) * i / 240
                try: y = fn(x)
                except (ValueError, ZeroDivisionError): y = None
                if isinstance(y, (int, float)) and y0 - 1e-9 <= y <= y1 + 1e-9: run.append(f"{px(x):.1f},{py(y):.1f}")
                elif run: out.append(poly(run, dash)); run = []
            if run: out.append(poly(run, dash))
            k += 1
        elif "line" in it:
            out.append(seg(*[(px(x), py(y)) for x, y in it["line"]], 2, INK, dash)); k += 1
        elif "path" in it:
            if not all(x0 - 1e-9 <= x <= x1 + 1e-9 and y0 - 1e-9 <= y <= y1 + 1e-9 for x, y in it["path"]): raise ValueError("path가 그림 밖")
            out.append(poly([f"{px(x):.1f},{py(y):.1f}" for x, y in it["path"]], dash)); k += 1
        elif "area" in it: pass
        elif "slope" in it:
            fn, step, r = function(it["slope"], ("x", "y")), it.get("step", 1), 6
            for x in ticks(x0, x1, step):
                for y in ticks(y0, y1, step):
                    try: m = fn(x, y)
                    except (ValueError, ZeroDivisionError): continue
                    a = math.atan2(-m * (B - T) / (y1 - y0), (R - L) / (x1 - x0))
                    out.append(seg((px(x) - r * math.cos(a), py(y) - r * math.sin(a)), (px(x) + r * math.cos(a), py(y) + r * math.sin(a)), 1.4))
        elif "points" in it or "open" in it:
            for x, y in it.get("points", []) + it.get("open", []):
                if not (x0 <= x <= x1 and y0 <= y <= y1): raise ValueError(f"점 ({x}, {y})이 그림 밖")
                dots.append(f'<circle cx="{px(x):.1f}" cy="{py(y):.1f}" r="3.2" fill="{INK if [x, y] in it.get('points', []) else '#fff'}" stroke="{INK}" stroke-width="{0 if [x, y] in it.get('points', []) else 1.6}"/>')
        elif "label" in it:
            x, y, s = it["label"]; out.append(text(px(x), py(y), s, 13))
        else: raise ValueError(f"모르는 항목 {it}")
    xname, yname = [(f.get(k) or "").strip("*") for k in ("xlabel", "ylabel")]
    # 변수 이름(x, t, f')은 교과서처럼 축 끝에 바로 세워 적고, 긴 이름은 축 옆에 적는다
    short = lambda s: re.fullmatch(r"[A-Za-z]?'*", s)
    if short(xname): out.append(text(R + 9, py(ax) + 4, xname or "x", 13, extra='font-style="italic"'))
    if short(yname): out.append(text(px(ay) + 9, T - 3, yname or "y", 13, extra='font-style="italic"'))
    out += dots + [text(*n) for n in names]
    if not short(xname): out.append(text((L + R) / 2, H - 8, f["xlabel"]))
    if not short(yname): out.append(text(0, 0, f["ylabel"], extra=f'transform="translate(14 {(T + B) / 2}) rotate(-90)"'))
    return wrap(out)

def poly(run, dash=""):
    return f'<polyline points="{" ".join(run)}" fill="none" stroke="{INK}" stroke-width="2"' + (f' stroke-dasharray="{dash}"' if dash else "") + "/>"

def draw_series(f):
    y0, y1, sy = f["y"]; cats, series = f["categories"], f["series"]
    w, h, L, T = 440, 310, 60, 38
    R, B = w - 14, h - (78 if len(series) > 1 else 56)
    py = lambda y: B - (y - y0) / (y1 - y0) * (B - T)
    out = [text(w / 2, 20, f["title"], 14, extra='font-weight="bold"')]
    for t in ticks(y0, y1, sy): out += [seg((L, py(t)), (R, py(t)), .7, "#cbd5e0"), text(L - 6, py(t) + 4, num(t), 11, "end")]
    slot = (R - L) / len(cats)
    for i, c in enumerate(cats): out.append(text(L + slot * (i + .5), B + 16, c, 11))
    for j, s in enumerate(series):
        if len(s["values"]) != len(cats) or not all(y0 <= v <= y1 for v in s["values"]): raise ValueError(f"값의 수나 범위가 맞지 않음: {s['name']}")
        if f["type"] == "bar":
            bw = slot * .7 / len(series)
            for i, v in enumerate(s["values"]):
                x = L + slot * i + slot * .15 + bw * j
                out.append(f'<rect x="{x:.1f}" y="{py(v):.1f}" width="{bw:.1f}" height="{py(y0) - py(v):.1f}" fill="{FILL[j]}" stroke="{INK}" stroke-width=".8"/>')
        else:
            pts = [(L + slot * (i + .5), py(v)) for i, v in enumerate(s["values"])]
            out.append(poly([f"{x:.1f},{y:.1f}" for x, y in pts], DASH[j]))
            out += [f'<circle cx="{x:.1f}" cy="{y:.1f}" r="3" fill="{INK}"/>' for x, y in pts]
    out += [seg((L, B), (R, B), 1.4), seg((L, T), (L, B), 1.4), text((L + R) / 2, B + 34, f.get("xlabel", "")),
            text(0, 0, f.get("ylabel", ""), extra=f'transform="translate(16 {(T + B) / 2}) rotate(-90)"')]
    if len(series) > 1:
        cell = (w - 20) / len(series)
        for j, s in enumerate(series):
            x = 14 + cell * j
            out.append(f'<rect x="{x:.1f}" y="{h - 24}" width="12" height="12" fill="{FILL[j]}" stroke="{INK}" stroke-width=".8"/>' if f["type"] == "bar" else seg((x, h - 18), (x + 26, h - 18), 2, INK, DASH[j]))
            out.append(text(x + (18 if f["type"] == "bar" else 32), h - 14, s["name"], 11, "start"))
    return wrap(out, w, h)

def draw_dot(f):
    x0, x1, sx = f["x"]; most = max(f["counts"].values()); h = 70 + 16 * most
    px = lambda x: 24 + (x - x0) / (x1 - x0) * (W - 48)
    out = [seg((14, h - 46), (W - 14, h - 46), 1.4), text(W / 2, h - 8, f.get("xlabel", ""))]
    for t in ticks(x0, x1, sx): out += [seg((px(t), h - 50), (px(t), h - 42), 1), text(px(t), h - 28, num(t), 11)]
    for v, n in f["counts"].items():
        if not x0 <= float(v) <= x1: raise ValueError(f"값 {v}이 그림 밖")
        out += [f'<circle cx="{px(float(v)):.1f}" cy="{h - 58 - 16 * i}" r="5" fill="{INK}"/>' for i in range(n)]
    return wrap(out, W, h)

def arrow(a, b):
    d = math.dist(a, b); ux, uy = (b[0] - a[0]) / d, (b[1] - a[1]) / d; c = (b[0] - ux * 9, b[1] - uy * 9)
    tip = [b, (c[0] - uy * 4, c[1] + ux * 4), (c[0] + uy * 4, c[1] - ux * 4)]
    return [seg(a, c, 2), f'<polygon points="{" ".join(f"{x:.1f},{y:.1f}" for x, y in tip)}" fill="{INK}"/>']

def draw_particles(f):
    kinds, side, out = ["X", "Y", "Z"], 170, []
    ball = lambda x, y, k: f'<circle cx="{x:.1f}" cy="{y:.1f}" r="8.5" fill="{["#4a5568", "#fff", "#a0aec0"][kinds.index(k)]}" stroke="{INK}" stroke-width="1.4"/>'
    for i, b in enumerate(f["boxes"]):
        L = 14 + i * (side + 24)
        out += [text(L + side / 2, 20, b.get("name", ""), 13), f'<rect x="{L}" y="30" width="{side}" height="{side}" fill="none" stroke="{INK}" stroke-width="1.6"/>']
        for x, y, k in b["atoms"]:
            if not (5 <= x <= 95 and 5 <= y <= 95): raise ValueError(f"입자 ({x}, {y})가 상자 밖")
            out.append(ball(L + x * side / 100, 30 + side - y * side / 100, k))
    w = max(28 + len(f["boxes"]) * (side + 24) - 24, 210)
    for i, (k, name) in enumerate(f["key"].items()): out += [ball(30 + i * 64, 222, k), text(44 + i * 64, 227, name, 13, "start")]
    return wrap(out, w, 240)

def draw_geo(f):
    P = f["points"]; box = [tuple(p) for p in P.values()]
    for o, r in f.get("circles", []): box += [(P[o][0] - r, P[o][1] - r), (P[o][0] + r, P[o][1] + r)]
    x0, x1, y0, y1 = min(p[0] for p in box), max(p[0] for p in box), min(p[1] for p in box), max(p[1] for p in box)
    k = min(270 / max(x1 - x0, 1e-9), 190 / max(y1 - y0, 1e-9)); w, h = (x1 - x0) * k + 80, (y1 - y0) * k + (90 if f.get("not_to_scale") else 70)
    at = lambda p: (40 + (p[0] - x0) * k, 30 + (y1 - p[1]) * k)
    out = [f'<circle cx="{at(P[o])[0]:.1f}" cy="{at(P[o])[1]:.1f}" r="{r * k:.1f}" fill="none" stroke="{INK}" stroke-width="1.6"/>' for o, r in f.get("circles", [])]
    out += [seg(at(P[a]), at(P[b])) for a, b in f.get("segments", [])] + [seg(at(P[a]), at(P[b]), 1.2, INK, "4 4") for a, b in f.get("dashed", [])]
    for a, b in f.get("arrows", []): out += arrow(at(P[a]), at(P[b]))
    cx, cy = sum(p[0] for p in P.values()) / len(P), sum(p[1] for p in P.values()) / len(P)
    for a, b, c in f.get("right", []):
        B, sides = at(P[b]), []
        for q in (at(P[a]), at(P[c])):
            d = math.dist(B, q); sides.append(((q[0] - B[0]) / d * 10, (q[1] - B[1]) / d * 10))
        (ux, uy), (vx, vy) = sides
        if abs(ux * vx + uy * vy) > 3: raise ValueError(f"직각이 아님 {a}{b}{c}")
        out.append(poly([f"{B[0] + ux:.1f},{B[1] + uy:.1f}", f"{B[0] + ux + vx:.1f},{B[1] + uy + vy:.1f}", f"{B[0] + vx:.1f},{B[1] + vy:.1f}"]))
    for n in f.get("names", list(P)):
        x, y = at(P[n]); dx, dy = P[n][0] - cx, P[n][1] - cy; d = math.hypot(dx, dy) or 1
        out += [f'<circle cx="{x:.1f}" cy="{y:.1f}" r="2" fill="{INK}"/>', text(x + 15 * dx / d, y - 15 * dy / d + 5 + (12 if not (dx or dy) else 0), n, 14, extra='font-style="italic"')]
    for x, y, s in f.get("labels", []): out.append(text(*at((x, y)), s, 13))
    out.append(text(w / 2, h - 6, "Note: Figure not drawn to scale.", 11)) if f.get("not_to_scale") else None
    return wrap(out, round(max(w, 200)), round(h))

def sub(s):
    """「Q_1」의 밑줄 뒤 글자를 아래 첨자로."""
    return re.sub(r"_(\w+)", r'<tspan dy="3" font-size="9">\1</tspan>', escape(str(s)))

def label(x, y, s, anchor="middle", size=12):
    return f'<text x="{x:.1f}" y="{y:.1f}" font-size="{size}" text-anchor="{anchor}" fill="{INK}" {HALO}>{sub(s)}</text>'

def smooth(points):
    """점을 지나는 부드러운 곡선(Catmull-Rom)."""
    p, out = [points[0], *points, points[-1]], []
    for i in range(1, len(p) - 2):
        for k in range(16):
            t = k / 16
            out.append(tuple(.5 * (2 * p[i][j] + (p[i + 1][j] - p[i - 1][j]) * t + (2 * p[i - 1][j] - 5 * p[i][j] + 4 * p[i + 1][j] - p[i + 2][j]) * t * t
                                   + (3 * p[i][j] - p[i - 1][j] - 3 * p[i + 1][j] + p[i + 2][j]) * t ** 3) for j in (0, 1)))
    return out + [tuple(points[-1])]

def econ_panel(f, left):
    L, R, T, B = left + 56, left + 320, 34, 250
    def at(p):
        if not (0 <= p[0] <= 100 and 0 <= p[1] <= 100): raise ValueError(f"좌표 {p}가 0~100 밖")
        return L + p[0] / 100 * (R - L), B - p[1] / 100 * (B - T)
    out, names = [], []
    for a in f.get("areas", []):
        pts = [at(p) for p in a["points"]]
        if a.get("shade"): out.append('<polygon points="' + " ".join(f"{x:.1f},{y:.1f}" for x, y in pts) + '" fill="#d8dee6"/>')
        if a.get("label"): names.append(label(sum(x for x, _ in pts) / len(pts), sum(y for _, y in pts) / len(pts) + 4, a["label"]))
    for g in f.get("guides", []):
        x, y = at(g["at"])
        if g.get("y"): out.append(seg((L, y), (x, y), 1, INK, "3 3")); names.append(label(L - 6, y + 4, g["y"], "end"))
        if g.get("x"): out.append(seg((x, B), (x, y), 1, INK, "3 3")); names.append(label(x, B + 16, g["x"]))
    for c in f["curves"]:
        pts = [at(p) for p in c["points"]]
        out.append(poly([f"{x:.1f},{y:.1f}" for x, y in (smooth(pts) if c.get("smooth") else pts)], DASH[c.get("dash", 0)]))
        x, y = pts[-1]
        if c.get("label"): names.append(label(x + 5, y + 4, c["label"], "start") if x < R - 6 or not y < T + 4 else label(x, y - 6, c["label"]))
    for x, y, *s in f.get("dots", []):
        X, Y = at((x, y)); out.append(f'<circle cx="{X:.1f}" cy="{Y:.1f}" r="3.2" fill="{INK}"/>')
        if s: names.append(label(X + 8, Y - 7, s[0], "start"))
    out += [seg((L, B), (R, B), 1.4), seg((L, T), (L, B), 1.4), *names, label((L + R) / 2, B + 36, f["xlabel"]), label(L - 6, B + 14, "0", "end", 11),
            f'<text transform="translate({left + 14} {(T + B) / 2}) rotate(-90)" font-size="12" text-anchor="middle" fill="{INK}">{escape(f["ylabel"])}</text>']
    if f.get("title"): out.append(text((L + R) / 2, 16, f["title"], 13, extra='font-weight="bold"'))
    return out

def draw_econ(f):
    panels = f.get("panels") or [f]
    return wrap([x for i, p in enumerate(panels) for x in econ_panel(p, 372 * i)], 372 * len(panels), 294)

def draw_hist(f):
    e, c, (y0, y1, sy) = f["edges"], f["counts"], f["y"]
    if len(e) != len(c) + 1 or len({round(b - a, 9) for a, b in zip(e, e[1:])}) != 1: raise ValueError("히스토그램 칸의 수나 너비가 맞지 않음")
    if y0 != 0 or not all(0 <= v <= y1 for v in c): raise ValueError("히스토그램 값이 그림 밖")
    L, R, T, B = 60, 344, 16, 232
    px = lambda x: L + (x - e[0]) / (e[-1] - e[0]) * (R - L)
    py = lambda v: B - v / y1 * (B - T)
    out = []
    for t in ticks(0, y1, sy): out += [seg((L, py(t)), (R, py(t)), .7, "#cbd5e0"), text(L - 6, py(t) + 4, num(t), 11, "end")]
    out += [f'<rect x="{px(a):.1f}" y="{py(v):.1f}" width="{px(b) - px(a):.1f}" height="{B - py(v):.1f}" fill="{FILL[1]}" stroke="{INK}" stroke-width="1"/>' for a, b, v in zip(e, e[1:], c) if v]
    out += [seg((L, B), (R, B), 1.4), seg((L, T), (L, B), 1.4)] + [text(px(a), B + 16, num(a), 11) for a in e]
    return wrap(out + [text((L + R) / 2, H - 8, f.get("xlabel", "")), text(0, 0, f.get("ylabel", ""), extra=f'transform="translate(16 {(T + B) / 2}) rotate(-90)"')])

def draw_box(f):
    (x0, x1, sx), rows = f["x"], f["boxes"]
    L, R, h = 24 + max(7 * len(b.get("name", "")) for b in rows), 420, 70 + 56 * len(rows)
    px = lambda x: L + (x - x0) / (x1 - x0) * (R - L)
    B = h - 46
    out = [seg((px(t), 10), (px(t), B), .7, "#cbd5e0") for t in ticks(x0, x1, sx)] + [text(px(t), B + 16, num(t), 11) for t in ticks(x0, x1, sx)] + [seg((L, B), (R, B), 1.4)]
    for i, b in enumerate(rows):
        five, far, y = b["five"], b.get("out", []), 38 + 56 * i
        if len(five) != 5 or list(five) != sorted(five) or not all(x0 <= v <= x1 for v in [*five, *far]): raise ValueError(f"상자그림 값이 맞지 않음: {b}")
        lo, q1, md, q3, hi = map(px, five)
        out += [seg((lo, y), (q1, y)), seg((q3, y), (hi, y)), seg((lo, y - 7), (lo, y + 7)), seg((hi, y - 7), (hi, y + 7)),
                f'<rect x="{q1:.1f}" y="{y - 15}" width="{q3 - q1:.1f}" height="30" fill="{FILL[2]}" stroke="{INK}" stroke-width="1.6"/>', seg((md, y - 15), (md, y + 15), 2.4)]
        out += [f'<circle cx="{px(v):.1f}" cy="{y}" r="3" fill="{INK}"/>' for v in far] + [text(L - 10, y + 4, b.get("name", ""), 12, "end")]
    return wrap(out + [text((L + R) / 2, h - 8, f.get("xlabel", ""))], 440, h)

def svg(f):
    return {"particles": draw_particles, "hist": draw_hist, "box": draw_box, "econ": draw_econ, "xy": draw_xy, "bar": draw_series, "line": draw_series, "dot": draw_dot, "geo": draw_geo}[f["type"]](f)

if __name__ == "__main__":
    os.makedirs(sys.argv[2], exist_ok=True)
    for q in json.load(open(sys.argv[1], encoding="utf-8"))["questions"]:
        if q.get("figure"): open(os.path.join(sys.argv[2], f"q{q['no']:02d}.svg"), "w", encoding="utf-8").write(svg(q["figure"]))
