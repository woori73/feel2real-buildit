#!/usr/bin/env python3
"""기출예상문제지·정답을 한글에서 고칠 수 있는 HWPX로 조판한다(표준 라이브러리만). AI는 부르지 않는다.

한글이 줄을 나누는 방식 그대로 글자 폭을 재서(빈칸 반 글자, 한글 한 글자, 영문은 Times New Roman 폭) 문항 높이를 구하고,
한 문항이 두 단으로 갈라지지 않도록 단 나누기를 직접 넣는다. 남는 자리는 문항 사이에 고르게 나눈다.
"""
import argparse
import io
import itertools
import json
import re
import sys
import zipfile
from dataclasses import dataclass, field, replace
from html import escape
from pathlib import Path
from xml.etree import ElementTree

import preset
import sheet
import tex
from sheet import LABEL
from workbook import CIRCLE, keys, words

HERE = Path(__file__).resolve().parent
PAGE_W, PAGE_H, FOOT = 59528, 84189, 2835
SIZES = (1050, 1000, 950)
GOTHIC, SERIF, TIMES = 0, 1, 2
LOOK = preset.Look()  # 지금 만드는 시험지의 모양. dress가 학교 프리셋으로 바꾼다


def dress(look):
    """시험지 모양을 바꾸고 여백에 맞춰 단의 폭과 높이를 다시 정한다(1mm = 283.465)."""
    global LOOK, TEXT_W, GAP, COL_W, COL_H, TOP, BOTTOM, HEAD
    mm = lambda v: round(v * 283.465)
    LOOK, HEAD = look, 2551 if look.header else 0
    TOP, BOTTOM = mm(look.top) - HEAD, mm(look.bottom) - FOOT
    TEXT_W, GAP = PAGE_W - 2 * mm(look.side), mm(look.columnGap)
    COL_W = (TEXT_W - GAP) // 2
    COL_H = PAGE_H - TOP - BOTTOM - HEAD - FOOT - 1000  # 쪽 번호 위로 조금 띄운다


_REG = [int(x) for x in "250 333 408 500 500 833 778 180 333 333 500 564 250 333 250 278 500 500 500 500 500 500 500 500 500 500 278 278 564 564 564 444 921 722 667 667 722 611 556 722 722 333 389 722 611 889 722 722 556 722 667 556 611 722 722 944 722 722 611 333 278 333 469 500 333 444 500 444 500 444 333 500 500 278 278 500 278 778 500 500 500 500 333 389 278 500 500 722 500 500 444 480 200 480 541".split()]
_BOLD = [int(x) for x in "250 333 555 500 500 1000 833 278 333 333 500 570 250 333 250 278 500 500 500 500 500 500 500 500 500 500 333 333 570 570 570 500 930 722 667 722 722 667 611 778 778 389 500 778 667 944 722 778 611 778 722 556 667 722 722 1000 722 722 667 333 278 333 581 500 333 500 556 444 556 444 333 500 556 278 333 556 278 833 556 500 556 556 444 389 333 556 500 722 500 500 444 394 220 394 520".split()]


dress(LOOK)


@dataclass(frozen=True)
class Char:
    size: int = 0  # 0이면 본문 크기
    font: int = SERIF
    bold: bool = False
    under: bool = False
    color: str = "#000000"


@dataclass
class Para:
    """runs: (글, Char) 또는 (Eq, Char). table이 있으면 표 한 개짜리 문단."""
    runs: list
    align: str = "JUSTIFY"
    ls: int = 155
    left: int = 0
    indent: int = 0
    prev: int = 0
    next: int = 0
    keep: bool = True
    tabs: tuple = ()
    table: object = None
    flow: bool = False  # 단을 넘어가도 되는 공통 지문
    brk: str = ""
    lines: list = field(default_factory=list)
    starts: list = field(default_factory=list)  # 줄마다 첫 글자 자리(미리 보기용)
    jumps: list = field(default_factory=list)  # 탭마다 건너뛴 폭
    height: int = 0
    mark: str = ""  # 줄 끝에서 갈라지지 않게 할 배점
    snap: bool = False
    pushed: bool = False  # 배점을 오른쪽 끝으로 밀었는지
    y: int = 0
    wide: int = 0
    full_at: int = -1  # 이 줄부터 다음 단


@dataclass(frozen=True)
class Eq:
    script: str
    w: float  # 글자 크기 1을 기준으로 한 폭·높이·기준선 위 높이
    h: float
    up: float


@dataclass
class Table:
    widths: list
    rows: list  # [[Cell | None]]
    border: str = "box"
    pad: tuple = (510, 510, 227, 227)
    min_h: int = 0
    heights: list = field(default_factory=list)


@dataclass
class Cell:
    paras: list
    span: int = 1
    fill: str = ""  # 바탕색
    down: int = 1  # 아래로 합친 칸 수


@dataclass
class Unit:
    """단 안에서 함께 움직이는 덩어리(문항 하나, 또는 안내+지문)."""
    paras: list
    name: str = ""
    height: int = 0


# ---- 글 → 조각 ----

def width(ch, c, size):
    k, size = ord(ch), size * LOOK.ratio / 100
    if ch in " \u00a0":
        return size / 2
    if 32 < k < 127:
        return (_BOLD if c.bold else _REG)[k - 32] * size / 1000
    if ch in "‘’":
        return size / 3
    if ch in "“”":
        return size * 0.444
    return size


def english(text, c=Char()):
    """<u>밑줄</u>과 (A)______ 빈칸."""
    text = re.sub(r"\((\w)\)_{3,}", r"___(\1)___", text)
    text = re.sub(r"(?<![_)])_{3,}(?!\()", "_" * 12, text)
    text = re.sub(r"\( ([①-⑤]) \)", "(\u00a0\\1\u00a0)", text)
    out, under = [], False
    for part in re.split(r"(</?u>)", text):
        if part in ("<u>", "</u>"):
            under = part == "<u>"
        elif part:
            out.append((part, replace(c, under=under)))
    return out


def stem(text, c):
    """놓치기 쉬운 말에 밑줄."""
    out = []
    for k, part in enumerate(re.split(r"(않[은는]|틀린|없는|한 단어|모두|\d개)", text)):
        if part:
            out.append((part, replace(c, under=k % 2 == 1)))
    return out


def rich(text, c=Char()):
    """[[핵심어]]는 굵게, $수식$은 한글 수식."""
    out = []
    for k, part in enumerate(re.split(r"\[\[|\]\]", text)):
        cc = replace(c, bold=c.bold or k % 2 == 1)
        for block, one, plain in re.findall(r"\$\$(.+?)\$\$|\$(.+?)\$|([^$]+)", part, re.S):
            if plain:
                out.append((plain.replace("\n", " "), cc))
            else:
                out.append((equation(block or one, bool(block)), c))
    return out


def paras(text, make=english, c=Char(), **kw):
    return [Para(make(line, c), **kw) for line in text.split("\n")]


# ---- 수식: tex.py가 만든 MathML을 한글 수식 글로 ----

SIGN = {"×": " TIMES ", "÷": " DIV ", "±": " +- ", "∓": " -+ ", "⋅": " cdot ", "≤": " LEQ ", "≥": " GEQ ", "≠": " != ", "≈": " ≈ ",
        "→": " -> ", "⇒": " ⇒ ", "⇔": " ⇔ ", "↔": " ↔ ", "∈": " ∈ ", "∉": " ∉ ", "⊂": " ⊂ ", "∩": " ∩ ",
        "∪": " ∪ ", "⋯": " CDOTS ", "…": " LDOTS ", "⊥": " ⊥ ", "∥": " ∥ ", "∴": " THEREFORE ", "∵": " BECAUSE ",
        "∝": " ∝ ", "≡": " ≡ ", "∼": " ∼ ", "↑": " ↑ ", "↓": " ↓ ", "∞": " INF ", "∅": " ∅ ",
        "∘": " CIRC ", "′": " prime ", "∠": " ANGLE ", "△": " TRIANGLE ", "∑": " sum ", "∏": " prod ", "∫": " int ", "∮": " oint ",
        "α": " alpha ", "β": " beta ", "γ": " gamma ", "δ": " delta ", "Δ": " DELTA ", "θ": " theta ", "λ": " lambda ", "μ": " mu ",
        "π": " pi ", "ρ": " rho ", "σ": " sigma ", "φ": " phi ", "ω": " omega ", "Ω": " OMEGA ", "ε": " epsilon ", "ℓ": " ℓ ",
        "−": "-", "∗": "*", "<": " < ", ">": " > ", "=": "="}


# 한글은 파일에 적힌 수식 폭을 그대로 쓴다(열 때 다시 재지 않는다). 아래 값은 한글이 저장한 수식 1,175가지와 한글 화면에서 구했다. 단위는 글자 크기.
UP, DOWN, SMALL = .87, .15, .75
GLYPH = {**dict.fromkeys("bc", .43), **dict.fromkeys("il", .28), "t": .36, "m": .84, "w": .7, "x": .55, "n": .56, "h": .57, "f": .54, "k": .52,
         **dict.fromkeys("ABDGHKNOQUVXY", .75), **dict.fromkeys("CR", .7), **dict.fromkeys("EFLPSTZ", .64), "M": .89, "W": .97, "I": .4,
         **dict.fromkeys("()", .47), **dict.fromkeys("[]{}|", .4), ",": .35, ".": .28, "=": 1.13, "+": 1.0, "-": 1.0, "−": 1.0, "±": 1.0, "×": 1.0,
         "÷": 1.0, "⋅": .5, "<": 1.22, ">": 1.22, "≤": 1.35, "≥": 1.35, "≠": 1.25, "→": 1.0, "∞": 1.0, "′": .25, "∘": .4, "%": .85,
         "⋯": 1.1, "…": 1.1, "∠": .8, "△": .9, "α": .65, "β": .57, "θ": .5, "π": .57, " ": .5}


def _wide(t):
    return sum(GLYPH.get(c, .55 if ord(c) < 128 and c.isalpha() else .48 if ord(c) < 128 else .65 if "α" <= c <= "ω" else 1.04 if "가" <= c <= "힣" else 1.25)
               for c in t)


def _join(boxes):
    up = max((b[2] for b in boxes), default=UP)
    down = max((b[3] for b in boxes), default=DOWN)
    return "".join(b[0] for b in boxes), sum(b[1] for b in boxes), up, down


def _math(e):
    """MathML 한 마디 → (한글 수식 글, 폭, 기준선 위, 아래). 단위는 글자 크기."""
    tag, kids = e.tag.split("}")[-1], [k for k in e]
    if tag in ("math", "mrow", "mtd"):
        inner = [_math(k) for k in kids]
        script, w, up, down = _join(inner)
        if e.get("class") == "ol":
            return f" bar {{{script}}} ", w + .2, up + .2, down
        if kids and kids[0].get("fence") and len(kids) > 1:
            left = (kids[0].text or "").strip()
            right = (kids[-1].text or "").strip() if kids[-1].get("fence") else ""
            mid = _join(inner[1:-1] if right else inner[1:])
            if left == "{" and not right and "matrix" in mid[0]:
                return mid[0].replace(" matrix ", " cases ", 1), mid[1] + .45, mid[2], mid[3]
            side = lambda s: {"{": "LBRACE", "}": "RBRACE", "": "."}.get(s, s)
            return f" LEFT {side(left)} {mid[0]} RIGHT {side(right)} ", mid[1] + .8, mid[2] + .02, mid[3] + .02
        return script, w, up, down
    if tag in ("mi", "mn", "mo", "mtext"):
        t = e.text or ""
        w = _wide(t)
        if tag == "mtext":
            out = " {rm " + re.sub(r"\s", "~", t) + "} " if re.search("[A-Za-z]", t) else f' "{t}" ' if re.search("[가-힣]", t) else t
        elif tag == "mi" and (len(t) > 1 or e.get("mathvariant") == "normal"):
            out = f" {t} " if t in tex.FUN or t in ("lim", "max", "min") else f" {{rm {t}}} "
        elif t in ("{", "}"):
            out = " LBRACE " if t == "{" else " RBRACE "
        else:
            out = "".join(SIGN.get(c, c) for c in t) if tag != "mi" or t in SIGN else t
            if t == "lim":
                out = " lim "
        if t and t in "∑∏":
            return out, 1.2, 1.25, .5
        if t and t in "∫∮":
            return out, 1.15, 1.3, .7
        return out, w, UP, DOWN
    if tag == "mspace":
        n = float(e.get("width", "0").removesuffix("em") or 0)
        many = max(1, round(n / .5))
        return ("`", .13, UP, DOWN) if n < .2 else ("~" * many, .5 * many, UP, DOWN)
    if tag == "mfrac":
        a, b = _math(kids[0]), _math(kids[1])
        if e.get("linethickness") == "0":
            return f" {{{a[0]}}} atop {{{b[0]}}} ", max(a[1], b[1]) + .65, a[2] + a[3] + .42, b[2] + b[3] - .31
        return f" {{{a[0]}}} over {{{b[0]}}} ", max(a[1], b[1]) + .52, a[2] + a[3] + .5, b[2] + b[3] - .2
    if tag == "msqrt":
        s = _join([_math(k) for k in kids])
        return f" sqrt {{{s[0]}}} ", s[1] + .85, s[2] + .15, s[3]
    if tag == "mroot":
        a, n = _math(kids[0]), _math(kids[1])
        return f" root {{{n[0]}}} of {{{a[0]}}} ", a[1] + .95, a[2] + .17, a[3]
    if tag == "mover":
        a, mark = _math(kids[0]), (kids[1].text or "")
        if e.get("accent"):
            return f" {({'→': 'vec', '^': 'hat', '˙': 'dot'}).get(mark, 'hat')} {{{a[0]}}} ", a[1] + .2, a[2] + .2, a[3]
    if tag in ("msub", "msup", "msubsup", "munder", "mover", "munderover"):
        base, rest = _math(kids[0]), [_math(k) for k in kids[1:]]
        sub = rest[0] if tag in ("msub", "msubsup", "munder", "munderover") else None
        sup = rest[-1] if tag in ("msup", "msubsup", "mover", "munderover") else None
        out = (base[0] or "{}") + (f" _{{{sub[0]}}}" if sub else "") + (f" ^{{{sup[0]}}}" if sup else "") + " "
        side, tall = max(SMALL * r[1] for r in rest), lambda r: SMALL * (r[2] + r[3])
        if base[0].strip() in ("sum", "prod", "lim", "max", "min"):  # 한글은 위아래에 붙인다
            return out, max(base[1], side), base[2] + (tall(sup) - .3 if sup else 0), max(base[3], .17) + (tall(sub) - .15 if sub else 0)
        if base[0].strip() in ("int", "oint"):
            return out, base[1] + side, base[2] + (tall(sup) - .47 if sup else 0), base[3] + (tall(sub) - .47 if sub else 0)
        return out, base[1] + side, base[2] + (tall(sup) - .59 if sup else 0), base[3] + (tall(sub) - .55 if sub else 0)
    if tag == "mmultiscripts":
        n = [_math(k) for k in kids if k.tag.split("}")[-1] == "mn"]
        return f" {{}} _{{{n[0][0]}}} ^{{{n[-1][0]}}} ", SMALL * max(x[1] for x in n), 1.04, .36
    if tag == "mtable":
        rows = [[_math(c) for c in r] for r in kids]
        cols = max(len(r) for r in rows)
        w = sum(max(r[k][1] for r in rows if k < len(r)) for k in range(cols)) + .3 * (cols - 1)
        h = sum(max(c[2] + c[3] for c in r) for r in rows) + .15 * (len(rows) - 1)
        kind = "eqalign" if e.get("class") == "aligned" else "matrix"
        return f" {kind} {{" + " # ".join(" & ".join(c[0] for c in r) for r in rows) + "} ", w, h / 2 + .36, h / 2 - .36
    raise ValueError(f"한글 수식으로 옮기지 못한 기호: {tag}")


def equation(src, block=False):
    root = ElementTree.fromstring(re.sub(r"&(?!amp;|lt;|gt;|quot;|#)\w+;", " ", tex.mathml(src, block)))
    script, w, up, down = _math(root)
    return Eq(re.sub(r" {2,}", " ", script).strip(), w + .05, up + down, up)


# ---- 재기 ----

OPEN, CLOSE = "([{「『“‘<", ")]}」』”’>.,?!:;~%"


def korean(p):
    """우리말이 많은 문단은 시험지처럼 글자에서, 영어 글은 낱말에서 줄을 바꾼다."""
    text = "".join(o for o, _ in p.runs if isinstance(o, str))
    return len(re.findall("[가-힣]", text)) * 2 > len(re.findall("[A-Za-z]", text))


def measure(p, w, body):
    """한글처럼 낱말 단위로 줄을 나눠 문단 높이를 구한다."""
    p.wide = w
    if p.indent < 0:  # 둘째 줄은 번호 다음 글자에 맞춘다
        head = "".join(o for o, _ in p.runs if isinstance(o, str)).split(" ")[0]
        p.indent = -round(sum(width(ch, p.runs[0][1], p.runs[0][1].size or body) for ch in head + " "))
    if p.table:
        t, total = p.table, 0
        t.heights = []
        for row in t.rows:
            h, k = t.min_h, 0
            for cell in row:
                if not cell:  # 위 칸에 합쳐진 자리
                    k += 1
                    continue
                inner = sum(t.widths[k:k + cell.span]) - t.pad[0] - t.pad[1]
                h = max(h, (sum(measure(q, inner, body) for q in cell.paras) + t.pad[2] + t.pad[3]) / cell.down)
                k += cell.span
            t.heights.append(int(h))
        total = sum(t.heights)
        p.lines, p.starts, p.height = [total], [0], p.prev + total + p.next
        return p.height
    first = w - p.left - max(p.indent, 0)
    others = w - p.left - max(-p.indent, 0)
    units, word, tall, last, at, begin, old, cut = [], 0, 0, body, 0, 0, "", korean(p)
    for obj, c in p.runs:
        size = c.size or body
        last = size
        if isinstance(obj, Eq):
            word += obj.w * size + 112
            tall = max(tall, obj.h * size)
            at += 8
            continue
        for ch in obj:
            if ch in " \t":
                units.append((word, tall, width(" ", c, size) if ch == " " else "\t", begin))
                word = tall = 0
                at += 8 if ch == "\t" else 1
                begin = at
            else:
                if cut and word and ch not in CLOSE and old not in OPEN and ("가" <= ch <= "힣" or "가" <= old <= "힣"):
                    units.append((word, tall, 0, begin))
                    word, tall, begin = 0, 0, at
                word += width(ch, c, size)
                tall = max(tall, size)
                at += 1
            old = ch
    units.append((word, tall, 0, begin))
    p.starts, p.jumps, p.pushed = [0], [], False
    lines, x, high, limit = [], 0, 0, first
    for word, tall, space, begin in units:
        if x and x + word > limit:
            lines.append(high)
            x, high, limit = 0, 0, others
            p.starts.append(begin)
        while word > limit:
            lines.append(max(high, tall))
            p.starts.append(begin + round(limit / word * (at - begin)))
            word -= limit
            limit = others
        x += word
        high = max(high, tall)
        if space == "\t":
            stop = next((t for t in p.tabs if t > x), x + body)
            p.jumps.append(int(stop - x))
            x = stop
        else:
            x += space
    lines.append(high)
    p.lines = [int(max(h, last) + last * (p.ls - 100) / 100) for h in lines]
    text = "".join(o if isinstance(o, str) else "\0" * 8 for o, _ in p.runs)
    mark = len(text) - len(p.mark)
    p.snap = bool(p.mark and mark < p.starts[-1])
    if p.snap:  # 「[2.1점]」이 줄 끝에서 갈라지면 통째로 마지막 줄에 둔다
        p.starts[-1] = mark
    if p.mark and LOOK.points == "right" and p.starts[-1] == mark:  # 배점만 다음 줄에 남으면 오른쪽 끝으로 민다
        c = p.runs[-1][1]
        stop = int(others - sum(width(ch, c, c.size or body) for ch in p.mark) - 100)
        p.snap, p.tabs, p.jumps, p.pushed = True, (stop + p.left + max(-p.indent, 0),), [stop], True
    p.height = p.prev + sum(p.lines) + p.next
    return p.height


# ---- 문항 → 문단 ----

BOLD = Char(font=GOTHIC, bold=True)
ASK = Char(font=GOTHIC)


def ask():
    return Char(font=GOTHIC if LOOK.stem == "gothic" else SERIF, bold=LOOK.stemBold)


def asked(label, runs, point, indent):
    """번호 + 발문 + 배점."""
    mark = LOOK.pointsForm.format(point) if point else ""
    return Para([(label, replace(ask(), bold=True)), *runs, *([(f" {mark}", ask())] if mark else [])], indent=indent, mark=mark)


MARK = re.compile(r"(\([a-z]\)|[①-⑮ⓐ-ⓩ㉠-㉯•└■]|[ㄱ-ㅎ]\.) ")


def box(inner, title=None):
    """네모 상자. (a), ⓐ, •로 시작하는 항목이 이어지면 둘째 줄을 첫 낱말에 맞춘다."""
    if title:
        inner = [Para([(LOOK.box.format(title), BOLD)], "CENTER", 140), *inner]
    listed = [p for p in inner if MARK.match(p.runs[0][0] if p.runs and isinstance(p.runs[0][0], str) else "")]
    for p in inner:
        p.keep = False
    for p in listed if len(listed) > 1 else []:
        p.align, p.indent = "LEFT", -1
    return Para([], "LEFT", 100, prev=250, next=250, table=Table([COL_W - 60], [[Cell(inner)]]))


def spaced(ops, after):
    if ops and after and LOOK.optionGap:
        ops[0].prev += 1000
    return ops


def options(ops, make=english):
    if ops == list(CIRCLE):
        return []
    body = SIZES[0]
    if all("……" in o for o in ops):
        cells = [[x.strip() for x in o.split("……")] for o in ops]
        n = len(cells[0])
        rows = [["", *" ".join(f"({x})" for x in "ABCDE"[:n]).replace(" ", " \0 ").split(" ")]]
        rows = [[t.replace("\0", "") for t in rows[0]], *([CIRCLE[k], *" \0 ".join(["%s"] * n).split(" ")] for k in range(5))]
        for k, r in enumerate(cells, 1):
            words_ = iter(r)
            rows[k] = [next(words_) if t == "%s" else "…" if t == "\0" else t for t in rows[k]]
        wide = (COL_W - 60 - 1500 - 1200 * (n - 1)) // n
        if all(sum(width(ch, Char(), body) for ch in x) < wide - 250 for r in cells for x in r):
            cell = lambda t: Cell([Para(make(t) if t else [], "LEFT", 130, keep=False)])
            return [Para([], "LEFT", 100, prev=200, table=Table([1500, wide, *[1200, wide] * (n - 1)], [[cell(t) for t in r] for r in rows], "none", (60, 60, 60, 60)))]
    pieces = [[(f"{CIRCLE[k]} ", Char()), *make(o)] for k, o in enumerate(ops)]
    longest = 0
    for r in pieces:
        longest = max(longest, sum(o.w * body + 112 if isinstance(o, Eq) else sum(width(ch, c, body) for ch in o) for o, c in r))
    n = next((n for n in (5, 3) if longest < COL_W / n - 350), 1)
    if n == 1:
        return [Para(r, "LEFT", 150, indent=-1500, prev=200 if k == 0 else 0) for k, r in enumerate(pieces)]
    tabs = tuple(COL_W * k // n for k in range(1, n))
    out = []
    for k in range(0, 5, n):
        row = []
        for j, r in enumerate(pieces[k:k + n]):
            row += ([("\t", Char())] if j else []) + r
        out.append(Para(row, "LEFT", 150, tabs=tabs, prev=200 if k == 0 else 0))
    return out


def grid(widths, rows, h=1900):
    cell = lambda t: Cell([Para([(t, ASK)], "CENTER", 130, keep=False)])
    return Para([], "LEFT", 100, prev=300, next=200, table=Table(widths, [[cell(t) for t in r] for r in rows], pad=(100, 100, 100, 100), min_h=h))


def write_lines(n):
    return Para([], "LEFT", 100, prev=100, next=200,
                table=Table([COL_W - 60], [[Cell([Para([], "LEFT", 100, keep=False)])] for _ in range(n)], "line", min_h=2500))


def named(name):
    return f"{LOOK.written.format(name.split()[-1])} " if name.startswith("서답") else f"{name}. "


def english_question(q, passage=None):
    """passage: 이 문항에만 딸린 지문. 발문 바로 아래에 둔다."""
    written = q["id"].startswith("서답")
    label = named(q["id"])
    point = q.get("each") or f"{q['points']}점"
    out = [asked(label, stem(q["stem"], ask()), point, 0 if written else -1300), *(passage or [])]
    if q.get("given"):
        out.append(box(paras(q["given"], ls=160)))
    if q.get("text"):
        if q.get("note"):
            depth = {"•": 700, "└": 1700}
            inner = [Para(english(t, ASK), "LEFT", 150, left=depth.get(t[:1], 0)) for t in q["text"].split("\n")]
            out.append(box([Para([(q["note"], BOLD)], "CENTER", 150), *inner]))
        elif q.get("plain"):
            out += paras(q["text"], ls=LOOK.spacing, keep=False, flow=LOOK.split, indent=1000 if len(q["text"]) > 160 else 0)
            out[1].prev = 200
        else:
            out.append(box(paras(q["text"], ls=160), q.get("box")))
    if q.get("conditions"):
        out.append(box([Para([(f"■ {c}", ASK)], "LEFT", 145, indent=-1500) for c in q["conditions"]], "조건"))
    if "bank" in q:
        out.append(box([Para(english(" / ".join(q["bank"])), "CENTER", 150)], "보기"))
    if q.get("options"):
        return out + spaced(options(q["options"]), len(out) > 1)
    w = COL_W - 60
    if "fix" in q:
        a = [2200, (w - 4000) // 2, 1800]
        rows = [["", "틀린 부분", "", "옳게 고친 것"], *([f"({k + 1})", "", "→", ""] for k in range(len(q["fix"])))]
        out.append(grid([*a, w - sum(a)], rows))
    elif "bank" in q:
        n = len(words(q["answer"]))
        for k in range(0, n, 4):
            slots = "  ".join("_" * 9 for _ in range(min(4, n - k)))
            out.append(Para([("답 : " if k == 0 else "     ", ASK), (slots, Char())], "LEFT", 210))
    elif q.get("cells"):
        a = [2200, w // 2 - 2200, 2200]
        tds = [[f"({k + 1})", ""] for k in range(q["cells"])] + ([["", ""]] if q["cells"] % 2 else [])
        out.append(grid([*a, w - sum(a)], [tds[k] + tds[k + 1] for k in range(0, len(tds), 2)]))
    else:
        out.append(write_lines(q.get("lines", 1)))
    return out


def subject_block(b, n):
    """과목 문항에 딸린 칸(글·목록·표)."""
    (kind, v), = ((k, b[k]) for k in b if k not in ("cap", "blank"))
    if kind in ("h2", "h3"):
        return [Para(rich(v, BOLD), "LEFT", 150, prev=200)]
    if kind == "p":
        return paras(v, rich, ls=160)
    if kind in ("gist", "trap"):
        return [box(paras(v, rich, ls=155))]
    if kind in ("ul", "ol"):
        return [box([Para([("• " if kind == "ul" else f"{k}. ", Char()), *rich(t)], "LEFT", 150, indent=-1200) for k, t in enumerate(v, 1)])]
    if kind == "table":
        cols, w = len(v[0]), COL_W - 60
        size = [max(3, min(16, max(len(re.sub(r"[\[\]$\\{}]", "", r[k])) for r in v))) for k in range(cols)]
        ws = [w * s // sum(size) for s in size]
        ws[-1] += w - sum(ws)
        rows = [[Cell([Para(rich(c, BOLD if i == 0 else Char()), "CENTER" if len(c) < 14 else "LEFT", 135, keep=False)]) for c in r]
                for i, r in enumerate(v)]
        return [Para([], "LEFT", 100, prev=250, next=250, table=Table(ws, rows, pad=(200, 200, 141, 141)))]
    if kind == "lines":
        return [write_lines(v)]
    raise ValueError(f"{n}번: 그림이 든 문항은 아직 한글 파일로 만들지 못합니다. 화면 판을 인쇄해 주세요.")


def subject_question(n, q):
    out = [asked(f"{n}. ", rich(q["ask"], ask()), f"{q['pt']}점" if q.get("pt") else "", -1300)]
    for b in q.get("show", []):
        out += subject_block(b, n)
    if q.get("view"):
        out.append(box([Para([(f"{m}. ", Char()), *rich(t)], "LEFT", 150, indent=-1400) for m, t in zip("ㄱㄴㄷㄹ", q["view"])], "보기"))
    if q.get("options"):
        return out + spaced(options(q["options"], rich), len(out) > 1)
    if q.get("lines"):
        out.append(write_lines(q["lines"]))
    else:
        out.append(Para([("답 : ", ASK), ("_" * 24, Char())], "LEFT", 200, prev=200))
    return out


# ---- 단 나누기 ----

NEXT_H = 2600  # 쪽 끝 안내 한 줄과 여유


def over(p, h, used, col, size):
    """이 줄이 단을 넘는가. 단 끝 줄은 줄 사이 간격이 잘려도 된다."""
    return used + h - size * (p.ls - 100) / 100 > col["deep"] if p.flow else used + h > col["room"]


def place(units, first, size):
    """덩어리를 단에 차례로 놓는다. [단마다 {used, units, full}]와 갈라진 문항 이름을 돌려준다."""
    # room: 문항을 놓는 높이. deep: 지문이 저절로 다음 단으로 넘어가는 실제 높이
    column = lambda k: {"room": (first if k < 2 else COL_H) - (NEXT_H if LOOK.next and k % 2 else 0),
                        "deep": first if k < 2 else COL_H + 1000, "used": 0, "units": [], "full": False}
    cols = [column(0)]
    split = []

    def fresh(p):
        p.brk = "page" if len(cols) % 2 == 0 else "column"
        cols[-1]["end"] = p
        cols.append(column(len(cols)))
    for u in units:
        for p in u.paras:
            p.brk = ""
            measure(p, COL_W, size)
        u.height = sum(p.height for p in u.paras)
        col = cols[-1]
        flow = any(p.flow for p in u.paras) or u.height > COL_H or LOOK.split
        # 마지막 문단 뒤 간격은 단 끝에서 잘려도 된다
        if not flow and col["used"] and col["used"] + u.height - u.paras[-1].next > col["room"]:
            fresh(u.paras[0])
            col = cols[-1]
        if not flow:
            col["used"] += u.height
            col["units"].append(u)
            continue
        if LOOK.split:
            for p in u.paras:
                p.keep = not p.flow
        elif not any(p.flow for p in u.paras):
            split.append(u.name)
        head = 0
        for p in u.paras:
            head += p.height if not p.flow else p.prev + sum(p.lines[:4])
            if p.flow:
                break
        if col["used"] and col["used"] + head > col["room"]:
            fresh(u.paras[0])
        for k, p in enumerate(u.paras):
            if LOOK.split and k and not p.flow and u.paras[k - 1].flow:  # 지문 뒤의 보기·선택지는 한 덩어리로 옮긴다
                rest = list(itertools.takewhile(lambda x: not x.flow, u.paras[k:]))
                if cols[-1]["used"] + sum(x.height for x in rest) - rest[-1].next > cols[-1]["room"]:
                    cols[-1]["cut"] = True
                    fresh(p)
            cols[-1]["used"] += p.prev
            for h in p.lines:
                if over(p, h, cols[-1]["used"], cols[-1], size):
                    cols[-1]["full"] = True
                    cols.append(column(len(cols)))
                cols[-1]["used"] += h
            cols[-1]["used"] += p.next
        cols[-1]["units"].append(u)
    return cols, split


def spread(cols):
    """단 아래에 남은 자리를 문항 사이에 고르게 나눈다. 마지막 쪽은 앞에서부터 채운 그대로 둔다."""
    last = (len(cols) - 1) // 2
    for k, c in enumerate(cols):
        if LOOK.gap == "pack":
            break
        cut = c.get("cut")  # 마지막 문항이 지문에서 잘려 다음 단으로 이어진 단. used에 그 지문이 이미 들어 있다
        gaps = c["units"] if cut else c["units"][:-1]
        if c["full"] or not gaps or k // 2 == last:
            continue
        free = c["room"] - c["used"] + (0 if cut else c["units"][-1].paras[-1].next)
        extra = int(min(free * .92 / len(gaps), 5200))
        for u in gaps:
            u.paras[-1].next += max(0, extra)
            c["used"] += max(0, extra)


def locate(units, cols, size):
    """문단마다 단 안의 세로 자리."""
    k = y = 0
    for p in (p for u in units for p in u.paras):
        if p.brk:
            k, y = k + 1, 0
        p.y, p.full_at = y, -1
        y += p.prev
        for i, h in enumerate(p.lines):
            if p.flow and over(p, h, y, cols[k], size):
                k, y, p.full_at = k + 1, 0, i
            y += h
        y += p.next
        inside(p)


def inside(p):
    """표 칸 안의 문단은 칸 위에서부터 잰다."""
    for cell in (c for row in p.table.rows for c in row if c) if p.table else ():
        y = 0
        for q in cell.paras:
            q.y = y
            y += q.height
            inside(q)


def fit(make, first):
    """쪽 수가 같으면 큰 글자를 쓰고, 마지막 쪽에 몇 줄만 남으면 조금 줄여 앞쪽에 담는다."""
    best = None
    for size in (round(LOOK.size * 100),) if LOOK.size else SIZES:
        units = make()
        cols, split = place(units, first, size)
        pages = (len(cols) + 1) // 2
        if best is None or pages < best[0]:
            tail = sum(c["used"] for c in cols[(pages - 1) * 2:]) / (2 * COL_H)
            best = (pages, size, units, cols, split)
            if pages == 1 or tail > .35 and size < SIZES[0]:
                break
    spread(best[3])
    go_on(best[2], best[3])
    locate(best[2], best[3], best[1])
    return best


def go_on(units, cols):
    """마지막 쪽을 뺀 오른쪽 단 끝에 「다음 면에 계속」을 넣는다. 지문이 다음 쪽으로 이어지는 단에는 넣을 자리가 없다."""
    for c in cols[1:(len(cols) - 1) // 2 * 2:2] if LOOK.next else ():
        if "end" not in c:
            continue
        p = Para([(LOOK.next, Char(font=GOTHIC, bold=True))], "RIGHT", 130, keep=False)
        measure(p, COL_W, 1000)
        p.prev = int(c["room"] + NEXT_H - 1100 - p.height - c["used"])
        if p.prev < 0:
            continue
        p.height += p.prev
        at = next(k for k, u in enumerate(units) if any(x is c["end"] for x in u.paras))
        i = next(i for i, x in enumerate(units[at].paras) if x is c["end"])
        (units[at].paras.insert(i, p) if i else units[at - 1].paras.append(p))


# ---- HWPX 쓰기 ----

class Book:
    def __init__(self, base, size):
        self.parts = {n: base.read(n) for n in base.namelist()}
        self.head = self.parts["Contents/header.xml"].decode()
        self.size, self.id = size, 100
        self.chars, self.shapes, self.tabs, self.borders = {}, {}, {}, {}
        self.n = {t: int(re.search(rf'<hh:{t} itemCnt="(\d+)"', self.head)[1])
                  for t in ("borderFills", "charProperties", "tabProperties", "paraProperties")}

    def _new(self, store, tag, key, xml):
        if key not in store:
            store[key] = (self.n[tag] + len(store), xml)
        return store[key][0]

    def border(self, kind, fill=""):
        """box=네 변, line=아래 변, none=없음. fill은 바탕색."""
        if (kind, fill) in self.borders:
            return self.borders[kind, fill][0]
        on = {"box": "left right top bottom", "line": "bottom", "none": ""}[kind].split()
        sides = "".join(f'<hh:{s}Border type="{"SOLID" if s in on else "NONE"}" width="0.12 mm" color="#000000"/>'
                        for s in ("left", "right", "top", "bottom"))
        key = self.n["borderFills"] + 1 + len(self.borders)
        paint = f'<hc:fillBrush><hc:winBrush faceColor="{fill}" hatchColor="#999999" alpha="0"/></hc:fillBrush>' if fill else ""
        self.borders[kind, fill] = (key, f'<hh:borderFill id="{key}" threeD="0" shadow="0" centerLine="NONE" breakCellSeparateLine="0">'
                                   '<hh:slash type="NONE" Crooked="0" isCounter="0"/><hh:backSlash type="NONE" Crooked="0" isCounter="0"/>'
                                   f'{sides}<hh:diagonal type="SOLID" width="0.1 mm" color="#000000"/>{paint}</hh:borderFill>')
        return key

    def char(self, c):
        each = lambda v: " ".join(f'{k}="{v}"' for k in ("hangul", "latin", "hanja", "japanese", "other", "symbol", "user"))
        fonts = f'hangul="{c.font}" latin="{TIMES}" ' + " ".join(f'{k}="{c.font}"' for k in ("hanja", "japanese", "other", "symbol", "user"))
        xml = (f'<hh:charPr id="@" height="{c.size or self.size}" textColor="{c.color}" shadeColor="none" useFontSpace="0" useKerning="0" '
               f'symMark="NONE" borderFillIDRef="2"><hh:fontRef {fonts}/><hh:ratio {each(LOOK.ratio)}/><hh:spacing {each(0)}/><hh:relSz {each(100)}/>'
               f'<hh:offset {each(0)}/>{"<hh:bold/>" if c.bold else ""}<hh:underline type="{"BOTTOM" if c.under else "NONE"}" shape="SOLID" '
               'color="#000000"/><hh:strikeout shape="NONE" color="#000000"/><hh:outline type="NONE"/>'
               '<hh:shadow type="NONE" color="#C0C0C0" offsetX="10" offsetY="10"/></hh:charPr>')
        return self._new(self.chars, "charProperties", c, xml)

    def tab(self, stops):
        if not stops:
            return 0
        item = lambda x, u: f'<hh:tabItem pos="{x}" type="LEFT" leader="NONE"{u}/>'
        xml = '<hh:tabPr id="@" autoTabLeft="0" autoTabRight="0">' + "".join(
            '<hp:switch><hp:case hp:required-namespace="http://www.hancom.co.kr/hwpml/2016/HwpUnitChar">'
            + item(x, ' unit="HWPUNIT"') + "</hp:case><hp:default>" + item(x * 2, "") + "</hp:default></hp:switch>" for x in stops) + "</hh:tabPr>"
        return self._new(self.tabs, "tabProperties", stops, xml)

    def shape(self, p, more):
        """more: 같은 문항의 다음 문단이 있으면 한글에서 글을 고쳐도 함께 움직이게 묶는다."""
        cut = korean(p)
        if p.align == "JUSTIFY" and any(isinstance(o, Eq) for o, _ in p.runs):
            p = replace(p, align="LEFT")  # 수식이 있는 줄은 벌리지 않는다
        key = (p.align, p.ls, p.left, p.indent, p.prev, p.next, more, p.flow, p.tabs, cut)

        def margin(k):
            one = lambda name, v: f'<hc:{name} value="{int(v * k)}" unit="HWPUNIT"/>'
            return ("<hh:margin>" + one("intent", p.indent) + one("left", p.left) + one("right", 0) + one("prev", p.prev) + one("next", p.next)
                    + f'</hh:margin><hh:lineSpacing type="PERCENT" value="{p.ls}" unit="HWPUNIT"/>')
        xml = (f'<hh:paraPr id="@" tabPrIDRef="{self.tab(p.tabs)}" condense="0" fontLineHeight="0" snapToGrid="0" suppressLineNumbers="0" checked="0">'
               f'<hh:align horizontal="{p.align}" vertical="BASELINE"/><hh:heading type="NONE" idRef="0" level="0"/>'
               f'<hh:breakSetting breakLatinWord="KEEP_WORD" breakNonLatinWord="{"BREAK_WORD" if cut else "KEEP_WORD"}" widowOrphan="0" keepWithNext="{int(more)}" '
               f'keepLines="{int(not p.flow)}" pageBreakBefore="0" lineWrap="BREAK"/><hh:autoSpacing eAsianEng="0" eAsianNum="0"/>'
               f'<hp:switch><hp:case hp:required-namespace="http://www.hancom.co.kr/hwpml/2016/HwpUnitChar">{margin(1)}</hp:case>'
               f'<hp:default>{margin(2)}</hp:default></hp:switch>'
               '<hh:border borderFillIDRef="2" offsetLeft="0" offsetRight="0" offsetTop="0" offsetBottom="0" connect="0" ignoreMargin="0"/></hh:paraPr>')
        return self._new(self.shapes, "paraProperties", key, xml)

    def next_id(self):
        self.id += 1
        return self.id

    def para(self, p, more=False, before=""):
        body, jumps = before, iter(p.jumps)
        if p.table:
            body += f'<hp:run charPrIDRef="0">{self.table(p.table)}<hp:t/></hp:run>'
        for k, (obj, c) in enumerate(p.runs):
            ref = self.char(c)
            if isinstance(obj, Eq):
                body += f'<hp:run charPrIDRef="{ref}">{self.equation(obj, c.size or self.size)}<hp:t/></hp:run>'
            else:
                text = escape(obj, quote=False).replace("\u00a0", "<hp:nbSpace/>")
                text = re.sub("\t", lambda _: f'<hp:tab width="{next(jumps, 1000)}" leader="0" type="1"/>', text)
                if p.snap and k == len(p.runs) - 1:
                    push = f'<hp:tab width="{next(jumps, 1000)}" leader="0" type="1"/>' if p.pushed else ""
                    text = "<hp:lineBreak/>" + push + text.lstrip()
                body += f'<hp:run charPrIDRef="{ref}"><hp:t>{text}</hp:t></hp:run>'
        if not body:
            body = f'<hp:run charPrIDRef="{self.char(Char())}"/>'
        return (f'<hp:p id="{self.next_id()}" paraPrIDRef="{self.shape(p, more)}" styleIDRef="0" pageBreak="{int(p.brk == "page")}" '
                f'columnBreak="{int(p.brk == "column")}" merged="0">{body}{self.preview(p) if PREVIEW else ""}</hp:p>')

    def preview(self, p):
        """줄 자리. 한글은 열 때 스스로 다시 계산하므로 미리 보기 그림을 만들 때만 넣는다."""
        out, y = "", p.y + p.prev
        for k, h in enumerate(p.lines):
            text = h if p.table else h - self.size * (p.ls - 100) // 100
            if p.full_at == k:
                y = 0
            out += (f'<hp:lineseg textpos="{p.starts[k]}" vertpos="{int(y)}" vertsize="{int(text)}" textheight="{int(text)}" '
                    f'baseline="{int(text * .85)}" spacing="{int(h - text)}" horzpos="{p.left + (max(p.indent, 0) if k == 0 else max(-p.indent, 0))}" '
                    f'horzsize="{int(p.wide - p.left - (max(p.indent, 0) if k == 0 else max(-p.indent, 0)))}" flags="393216"/>')
            y += h
        return f"<hp:linesegarray>{out}</hp:linesegarray>"

    def _place(self, w, h, margin=0):
        return (f'<hp:sz width="{int(w)}" widthRelTo="ABSOLUTE" height="{int(h)}" heightRelTo="ABSOLUTE" protect="0"/>'
                '<hp:pos treatAsChar="1" affectLSpacing="0" flowWithText="1" allowOverlap="0" holdAnchorAndSO="0" vertRelTo="PARA" '
                'horzRelTo="PARA" vertAlign="TOP" horzAlign="LEFT" vertOffset="0" horzOffset="0"/>'
                f'<hp:outMargin left="{margin}" right="{margin}" top="0" bottom="0"/>')

    def equation(self, e, size):
        return (f'<hp:equation id="{self.next_id()}" zOrder="0" numberingType="EQUATION" textWrap="TOP_AND_BOTTOM" textFlow="BOTH_SIDES" '
                f'lock="0" dropcapstyle="None" version="Equation Version 60" baseLine="{round(e.up / e.h * 100)}" textColor="#000000" '
                f'baseUnit="{size}" lineMode="CHAR" font="HancomEQN">{self._place(e.w * size, e.h * size, 56)}'
                f'<hp:shapeComment>수식</hp:shapeComment><hp:script>{escape(e.script, quote=False)}</hp:script></hp:equation>')

    def table(self, t):
        ref = self.border(t.border)
        l, r, top, bottom = t.pad
        mark = f'left="{l}" right="{r}" top="{top}" bottom="{bottom}"'
        out = ""
        for i, row in enumerate(t.rows):
            col, cells = 0, ""
            for cell in row:
                if not cell:
                    col += 1
                    continue
                w = sum(t.widths[col:col + cell.span])
                cells += (f'<hp:tc name="" header="0" hasMargin="0" protect="0" editable="0" dirty="0" borderFillIDRef="{self.border(t.border, cell.fill)}">'
                          '<hp:subList id="" textDirection="HORIZONTAL" lineWrap="BREAK" vertAlign="CENTER" linkListIDRef="0" '
                          'linkListNextIDRef="0" textWidth="0" textHeight="0" hasTextRef="0" hasNumRef="0">'
                          + "".join(self.para(p) for p in cell.paras)
                          + f'</hp:subList><hp:cellAddr colAddr="{col}" rowAddr="{i}"/><hp:cellSpan colSpan="{cell.span}" rowSpan="{cell.down}"/>'
                          f'<hp:cellSz width="{w}" height="{sum(t.heights[i:i + cell.down])}"/><hp:cellMargin {mark}/></hp:tc>')
                col += cell.span
            out += f"<hp:tr>{cells}</hp:tr>"
        return (f'<hp:tbl id="{self.next_id()}" zOrder="0" numberingType="TABLE" textWrap="TOP_AND_BOTTOM" textFlow="BOTH_SIDES" lock="0" '
                f'dropcapstyle="None" pageBreak="NONE" repeatHeader="0" rowCnt="{len(t.rows)}" colCnt="{len(t.widths)}" cellSpacing="0" '
                f'borderFillIDRef="{ref}" noAdjust="0">{self._place(sum(t.widths), sum(t.heights))}<hp:inMargin {mark}/>{out}</hp:tbl>')

    def save(self, section):
        for tag, store, end in (("charProperties", self.chars, ""), ("tabProperties", self.tabs, ""), ("paraProperties", self.shapes, "")):
            more = "".join(xml.replace('id="@"', f'id="{n}"', 1) for n, xml in store.values())
            self._append(tag, len(store), more)
        self._append("borderFills", len(self.borders), "".join(x for _, x in self.borders.values()))
        parts = {**self.parts, "Contents/header.xml": self.head.encode(), "Contents/section0.xml": section.encode()}
        # 견본 양식의 로고·미리 보기는 다른 학원 시험지에 남기지 않는다
        parts = {n: b for n, b in parts.items() if not n.startswith(("Preview/", "BinData/"))}
        hpf = re.sub(r'<opf:item id="image1"[^>]*/>', "", parts["Contents/content.hpf"].decode())
        parts["Contents/content.hpf"] = hpf.replace('content="text">rhwp<', 'content="text">F2R<').encode()
        out = io.BytesIO()
        with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
            for name in ["mimetype", *(n for n in parts if n != "mimetype")]:
                info = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0))
                info.compress_type = zipfile.ZIP_STORED if name == "mimetype" else zipfile.ZIP_DEFLATED
                z.writestr(info, parts[name])
        return out.getvalue()

    def _append(self, tag, count, xml):
        self.head = self.head.replace(f'<hh:{tag} itemCnt="{self.n[tag]}"', f'<hh:{tag} itemCnt="{self.n[tag] + count}"', 1)
        self.head = self.head.replace(f"</hh:{tag}>", f"{xml}</hh:{tag}>", 1)


def base_file():
    """양식 원본: 서버에서는 옆에, 저장소에서는 리소스 폴더에 있다."""
    near = HERE / "base.hwpx"
    return near if near.is_file() else HERE.parents[3] / "src/main/resources/exam-hwpx/base.hwpx"


def write(units_of, top, running, foot):
    """단 배치 → 한글 파일. top은 첫 쪽 머리 표(없으면 None)."""
    head_h = measure(top, TEXT_W, 1000) if top else 0
    if top:
        inside(top)
    first = COL_H - head_h - 2200  # 머리 표 아래 간격은 뷰어마다 달라 넉넉히 비운다
    pages, size, units, cols, split = fit(units_of, first)
    with zipfile.ZipFile(base_file()) as base:
        book = Book(base, size)
        section = book.parts["Contents/section0.xml"].decode()
        small = Char(850, GOTHIC)
        start = section.index("<hp:p ")
        sec = re.search(r"<hp:secPr .*?</hp:secPr>", section, re.S)[0]
        side = (PAGE_W - TEXT_W) // 2
        if LOOK.frame == "none":
            sec = sec.replace('type="BOTH" borderFillIDRef="5"', 'type="BOTH" borderFillIDRef="1"')
        elif LOOK.frame == "text":  # 본문을 감싸는 테두리: 종이 끝에서 잰다
            sec = re.sub(r'(type="BOTH" borderFillIDRef="5" textBorder=)"CONTENT"(.*?)<hp:offset [^>]*/>',
                         rf'\1"PAPER"\2<hp:offset left="{side - 300}" right="{side - 300}" top="{TOP + HEAD - 300}" bottom="{BOTTOM + FOOT - 300}"/>', sec, count=1)
        sec = re.sub(r"<hp:margin [^>]*/>", f'<hp:margin header="{HEAD}" footer="{FOOT}" gutter="0" left="{side}" right="{side}" top="{TOP}" bottom="{BOTTOM}"/>', sec, count=1)
        if top:
            sec = sec.replace('hideFirstHeader="0"', 'hideFirstHeader="1"')
        ctrl = lambda kind, inner, at, h: (
            f'<hp:ctrl><hp:{kind} id="{book.next_id()}" applyPageType="BOTH"><hp:subList id="" textDirection="HORIZONTAL" lineWrap="BREAK" '
            f'vertAlign="{at}" linkListIDRef="0" linkListNextIDRef="0" textWidth="{TEXT_W}" textHeight="{h}" hasTextRef="0" hasNumRef="0">'
            f'{inner}</hp:subList></hp:{kind}></hp:ctrl>')
        run = book.para(Para([(running, Char(1000, GOTHIC, True))], "CENTER", 130, keep=False))
        ref = book.char(small)
        num = ('<hp:ctrl><hp:autoNum num="1" numType="PAGE"><hp:autoNumFormat type="DIGIT" userChar="" prefixChar="" suffixChar="" '
               'supscript="0"/></hp:autoNum></hp:ctrl>')
        left, right = page_form(foot, pages)
        tail = book.para(Para([], "CENTER", 130, keep=False),
                         before=f'<hp:run charPrIDRef="{ref}"><hp:t>{escape(left)}</hp:t>{num}<hp:t>{escape(right)}</hp:t></hp:run>')
        col = lambda n, line: (f'<hp:ctrl><hp:colPr id="" type="NEWSPAPER" layout="LEFT" colCount="{n}" sameSz="1" sameGap="{GAP if n > 1 else 0}">'
                               f'{line}</hp:colPr></hp:ctrl>').replace("></hp:colPr>", "/>") if not line else (
            f'<hp:ctrl><hp:colPr id="" type="NEWSPAPER" layout="LEFT" colCount="{n}" sameSz="1" sameGap="{GAP}">{line}</hp:colPr></hp:ctrl>')
        lead = (f'<hp:run charPrIDRef="0">{sec}{col(1, "") if top else col(2, COL_LINE[LOOK.line])}</hp:run>'
                f'<hp:run charPrIDRef="0">{ctrl("header", run, "TOP", HEAD) if LOOK.header else ""}{ctrl("footer", tail, "BOTTOM", FOOT)}</hp:run>')
        body = ""
        if top:
            thin = Para([("", Char(100))], "LEFT", 100, keep=False)
            measure(thin, TEXT_W, 100)
            top.y = 100
            body = book.para(thin, before=lead) + book.para(top)
            lead = f'<hp:run charPrIDRef="0">{col(2, COL_LINE[LOOK.line])}</hp:run>'
        for k, u in enumerate(units):
            for j, p in enumerate(u.paras):
                before = lead if k == j == 0 else ""
                body += book.para(p, j < len(u.paras) - 1 and p.keep and u.name not in split, before)
        data = book.save(section[:start] + body + "</hs:sec>")
    return data, {"pages": pages, "size": size / 100, "columns": len(cols), "split": split}


PREVIEW = False
COL_LINE = {k: f'<hp:colLine type="{t}" width="0.12 mm" color="#000000"/>' for k, t in (("solid", "SOLID"), ("dot", "DOT"), ("none", "NONE"))}


def page_form(foot, pages):
    """쪽 번호 앞뒤의 글."""
    if LOOK.pageForm == "grade":
        return f"( {LOOK.grade or '  '} )학년  ( {foot[0]} )  ( {pages}쪽 중 ", f"쪽 )   {foot[1]}"
    return f"{foot[1]}  (", f" / {pages})쪽"


def score_table(subject, head, picked, written, points):
    """학년·과목·문항유형·문항번호·배점·총점이 든 머리 표."""
    c = lambda t, b=False, s=1000: [Para([(t, Char(s, GOTHIC, b))], "CENTER", 130, keep=False)]
    a = [4600, 21000, 8000, 8200, 5200]
    rows = [("선택형", picked, points[0]), ("서답형", written, points[1])] if picked and written else \
        [("서답형" if written else "선택형", written or picked, points[1] if written else points[0])]
    all_ = f"{sum(points):g}점" if None not in points else ""
    k = len(rows)
    out = [[Cell(c(LOOK.title or f"{head} 기출예상문제", True, 1500), 6)],
           [Cell(c(t, True)) for t in ("학년", "과목명", "문항유형", "문항번호", "배점", "총점")]]
    for i, (kind, n, p) in enumerate(rows):
        mid = [Cell(c(kind)), Cell(c(f"1번 ~ {n}번" if n > 1 else "1번")), Cell(c(f"{p:g}점" if p is not None else ""))]
        out.append([Cell(c(LOOK.grade, True, 1300), down=k), Cell(c(subject, True, 1400), down=k), *mid, Cell(c(all_, True), down=k)] if i == 0
                   else [None, None, *mid, None])
    return Para([], "LEFT", 100, next=500, keep=False, table=Table([*a, TEXT_W - sum(a)], out, min_h=1900))


def head_table(subject, head, picked, written):
    c = lambda t, b=False, s=1000: [Para([(t, Char(s, GOTHIC, b))], "CENTER", 130, keep=False)]
    span = lambda n: f"{n}문항 (1 ~ {n}번)" if n > 1 else f"{n}문항"
    a = [5200, 9800, 5200, 9800]
    counts = [Cell(c("선택형")), Cell(c(span(picked))), Cell(c("서답형")), Cell(c(span(written)))] if written and picked else \
        [Cell(c("서답형" if written else "선택형")), Cell(c(span(written or picked)), 3)]
    rows = [[Cell(c("기출예상문제", True, 1300), 2), Cell(c(subject, True, 1300), 2), Cell(c(head, True, 1100))],
            [*counts, Cell(c("(    )반 (    )번 성명 (            )"))]]
    return Para([], "LEFT", 100, next=500, keep=False, table=Table([*a, TEXT_W - sum(a)], rows, min_h=2300))


FOOTNOTE = "연습용으로 새로 만든 문제이며 학교 공식 시험지가 아닙니다."
UNIT_GAP = 1700


def unit(paras_, name):
    paras_[-1].next += UNIT_GAP
    return Unit(paras_, name)


def add(points):
    """배점 합. 하나라도 없으면 None."""
    return round(sum(points), 1) if all(isinstance(p, (int, float)) for p in points) else None


def body_of(pack):
    return paras(pack["passage"], ls=LOOK.spacing, indent=1000, keep=False, flow=True)


def read(d):
    """세 가지 자료(지문 하나 / 여러 지문 묶음 / 과목 한 벌)를 같은 모양으로 읽는다."""
    if "sheet" in d:
        s = d["sheet"]
        items = s["exam"]["items"]
        picked = sum(bool(q.get("options")) for q in items)

        def make():
            out = []
            if s["exam"].get("passage"):
                body = [p for t in s["exam"]["passage"] for p in paras(t, rich, ls=LOOK.spacing, indent=1000, keep=False, flow=True)]
                n = len(items)
                out.append(unit([Para([(f"[1~{n}] " if n > 1 else "[1] ", BOLD), ("다음 글을 읽고 물음에 답하시오.", ASK)], next=250), *body], "지문"))
            return out + [unit(subject_question(n, q), str(n)) for n, q in enumerate(items, 1)]
        answers = [(str(n), q["answer"], [*q["why"], *(("채점", f"{a} ({b})") for a, b in q.get("rubric") or [])], rich) for n, q in enumerate(items, 1)]
        points = [q.get("pt") for q in items]
        # 선택형 뒤에 서답형이 오지 않는 과목 판은 문항 수를 합쳐 적는다
        return {"title": s["title"], "subject": s["subject"], "school": (d.get("profile") or {}).get("school", ""), "make": make, "answers": answers, "points": points,
                "count": (picked, len(items) - picked), "names": [str(n) for n in range(1, len(items) + 1)], "rules": [],
                "sums": [add([q.get("pt") for q in items if bool(q.get("options")) is kind]) for kind in (True, False)]}
    if "items" in d:
        groups, tail, order, problems = sheet.combine(d["items"], d.get("points"))
        if problems:
            raise ValueError(" / ".join(problems))
        title = d["title"]
    else:
        pack = d["pack"]
        groups, tail, order, title = [(pack, pack["questions"], [])], [], pack["questions"], d["guide"].get("title_ko", "")
    profile = d["profile"]
    both = lambda kind: [q.get("points") for q in order if ("options" in q) is kind]
    written = [q for q in order if "options" not in q]

    def make():
        out = []
        if written and profile.get("rules"):
            out.append(unit([box([Para([(f"• {r}", ASK)], "LEFT", 140, indent=-1000) for r in profile["rules"]], "서답형 답안 작성 시 유의 사항")], "유의"))
        for pack, near, rest in groups:
            qs = near + rest
            if pack and LOOK.stemFirst and len(near) == 1 and not LABEL.match(near[0]["stem"]):
                out.append(unit(english_question(near[0], body_of(pack)), near[0]["id"]))
                qs = rest
            elif pack:
                body = body_of(pack)
                out.append(unit([Para([(pack["lead"], BOLD)], next=250), *body], "지문"))
            out += [unit(english_question(q), q["id"]) for q in qs]
        return out + [unit(english_question(q), q["id"]) for q in tail]
    answers = []
    for q in order:
        good = "".join(CIRCLE[i - 1] for i in keys(q)) if "options" in q else str(q["answer"])
        wrong = [("오답", f"{CIRCLE[int(k) - 1]} {v}") for k, v in q.get("wrong", {}).items()]
        answers.append((q["id"], good, [q["why"], *wrong], english))
    return {"title": title, "subject": profile.get("subject", "영어"), "school": profile["school"], "make": make, "answers": answers,
            "points": [q.get("points") for q in order], "count": (len(order) - len(written), len(written)),
            "names": [q["id"] for q in order], "leads": {pack["lead"] for pack, _, _ in groups if pack}, "rules": profile.get("rules", []), "sums": [add(both(True)), add(both(False))]}


NAVY, PALE = "#1F3A68", "#E8EEF8"
TONE = {"해설": "#0B6B62", "오답": "#B4480A", "채점": "#6B3FA0"}  # 흑백으로 뽑아도 이름표와 굵은 글씨로 구분된다


def answer_units(r):
    """정답은 남색 번호 칸, 해설·오답·채점은 색 이름표로 나눈다."""
    white, navy = Char(1050, GOTHIC, True, color="#FFFFFF"), Char(1050, GOTHIC, True, color=NAVY)
    cell = lambda runs, fill="", align="CENTER": Cell([Para(runs, align, 130, keep=False)], fill=fill)

    def make():
        short = [(n, a) for n, a, _, _ in r["answers"] if len(a) <= 3 and a[:1] in CIRCLE]
        out = [Unit([Para([("정답과 해설", Char(1400, GOTHIC, True, color=NAVY))], "LEFT", 140), Para([(r["title"], ASK)], "LEFT", 140, next=300)], "제목")]
        if short:
            w = (COL_W - 60) // 10
            rows = [[c for n, a in [*short[k:k + 5], *[("", "")] * 4][:5] for c in (cell([(n, navy)], PALE if n else ""), cell([(a, BOLD)]))]
                    for k in range(0, len(short), 5)]
            out.append(Unit([Para([], "LEFT", 100, next=1100, table=Table([w - 200, w + 200] * 5, rows, pad=(60, 60, 140, 140)))], "정답표"))
        for n, a, why, make_ in r["answers"]:
            wide = round(sum(width(c, white, 1050) for c in n)) + 900
            body = [Para([], "LEFT", 100, next=400, table=Table([wide, COL_W - 60 - wide], [[
                cell([(n, white)], NAVY), cell([("정답  ", navy), *make_(a, BOLD)], PALE, "LEFT")]], pad=(300, 300, 170, 170)))]
            last = ""
            for t in why:
                kind, text = ("해설", t) if isinstance(t, str) else t
                for line in text.split("\n"):
                    tag = Char(1000, GOTHIC, True, color=TONE[kind])
                    body.append(Para([(f"{kind} ", tag), *make_(line)], "LEFT", 150, indent=-1) if kind != last else Para(make_(line), "LEFT", 150, left=2500))
                    last = kind
            out.append(Unit(body, n))
            body[-1].next += 900
        return out
    return make


def check(data, r, info, answer):
    """만든 파일을 다시 열어 확인한다. 하나라도 어긋나면 파일을 내보내지 않는다."""
    bad = [f"{n}번 문항이 한 단보다 길어 갈라짐" for n in info["split"]] if not answer else []
    with zipfile.ZipFile(io.BytesIO(data)) as z:
        names = z.namelist()
        head, sec = (ElementTree.fromstring(z.read(f"Contents/{n}.xml")) for n in ("header", "section0"))
        first = z.infolist()[0]
    if names[0] != "mimetype" or first.compress_type != zipfile.ZIP_STORED:
        bad.append("한글 파일 묶음 순서가 다름")
    tag = lambda e: e.tag.split("}")[-1]
    ids = {t: {e.get("id") for e in head.iter() if tag(e) == t} for t in ("charPr", "paraPr", "tabPr", "borderFill")}
    for e in [*sec.iter(), *head.iter()]:
        for attr, kind in (("charPrIDRef", "charPr"), ("paraPrIDRef", "paraPr"), ("tabPrIDRef", "tabPr"), ("borderFillIDRef", "borderFill")):
            if e.get(attr) is not None and e.get(attr) not in ids[kind] and e.get(attr) not in ("0", "4294967295"):
                bad.append(f"없는 모양 번호 {attr} {e.get(attr)}")
    text = ["".join(t.itertext()) for t in (p for p in sec.iter() if tag(p) == "p")]
    label = lambda n: f"{n}. " if answer else named(n)
    seen = [n for t in text if t not in r.get("leads", ()) for n in r["names"] if t.startswith(label(n))]
    want = r["names"]
    if not answer and seen != want:
        bad.append(f"문항 번호가 이어지지 않음: {', '.join(seen)}")
    turns = sum(p.get("columnBreak") == "1" or p.get("pageBreak") == "1" for p in sec.iter() if tag(p) == "p")
    if turns >= info["columns"]:
        bad.append("단 나누기 수가 맞지 않음")
    return sorted(set(bad))


def build(d, answer=False):
    """{problems, data, pages, count, total}. problems가 있으면 data가 없다."""
    profile = d.get("profile") or {}
    bad = preset.check_layout(profile.get("layout", {}))
    if bad:
        return {"problems": bad}
    dress(preset.Look() if answer else preset.look(profile))
    try:
        r = read(d)
        name = f'{r["subject"]}  {r["school"]} 대비' if r["school"] else r["subject"]
        if answer:
            data, info = write(answer_units(r), None, f"정답과 해설   {name}", ("", r["title"]))
        else:
            head = f'{r["school"]} 대비' if r["school"] else r["title"]
            top = score_table(r["subject"], head, *r["count"], r["sums"]) if LOOK.head == "score" else head_table(r["subject"], head, *r["count"])
            data, info = write(r["make"], top, f"기출예상문제   {name}", (r["subject"], FOOTNOTE))
    except ValueError as e:
        return {"problems": [str(e)]}
    problems = check(data, r, info, answer)
    if problems:
        return {"problems": problems}
    total = add(r["points"])
    return {"problems": [], "data": data, "pages": info["pages"], "size": info["size"], "count": len(r["names"]), "total": total}


def main(argv=None):
    a = argparse.ArgumentParser(description=__doc__)
    a.add_argument("input", type=Path)
    a.add_argument("out", type=Path)
    a.add_argument("--answer", action="store_true")
    a.add_argument("--preview", action="store_true", help="다른 뷰어에서 그림으로 확인할 때만")
    a = a.parse_args(argv)
    global PREVIEW
    PREVIEW = a.preview
    made = build(json.loads(a.input.read_text(encoding="utf-8")), a.answer)
    if made["problems"]:
        print("\n".join(made["problems"]), file=sys.stderr)
        return 1
    a.out.write_bytes(made.pop("data"))
    print(made)
    return 0


if __name__ == "__main__":
    sys.exit(main())
