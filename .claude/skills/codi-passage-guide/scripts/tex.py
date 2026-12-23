#!/usr/bin/env python3
"""LaTeX식 수식 글을 브라우저가 그대로 그리는 MathML로 바꾼다(표준 라이브러리만). 화학식은 \\ce{...}."""
import html
import re

SYM = {"alpha": "α", "beta": "β", "gamma": "γ", "delta": "δ", "Delta": "Δ", "theta": "θ", "lambda": "λ", "mu": "μ", "pi": "π",
       "rho": "ρ", "sigma": "σ", "phi": "φ", "omega": "ω", "Omega": "Ω", "epsilon": "ε", "infty": "∞", "ell": "ℓ", "emptyset": "∅",
       "circ": "∘", "prime": "′", "angle": "∠", "triangle": "△"}
OPS = {"times": "×", "div": "÷", "pm": "±", "mp": "∓", "cdot": "⋅", "le": "≤", "ge": "≥", "ne": "≠", "approx": "≈", "to": "→",
       "rightarrow": "→", "Rightarrow": "⇒", "Leftrightarrow": "⇔", "leftrightarrow": "↔", "rightleftharpoons": "⇌", "in": "∈",
       "notin": "∉", "subset": "⊂", "cap": "∩", "cup": "∪", "cdots": "⋯", "ldots": "…", "perp": "⊥", "parallel": "∥", "mid": "|",
       "therefore": "∴", "because": "∵", "propto": "∝", "equiv": "≡", "sim": "∼", "uparrow": "↑", "downarrow": "↓",
       "{": "{", "}": "}", "lbrace": "{", "rbrace": "}", "|": "‖"}
BIG = {"sum": "∑", "prod": "∏", "int": "∫", "oint": "∮", "lim": "lim", "max": "max", "min": "min"}
FUN = ("sin", "cos", "tan", "sec", "csc", "cot", "log", "ln")
ACC = {"vec": "→", "hat": "^", "dot": "˙"}
SPACE = {",": ".17em", ";": ".28em", "quad": "1em", "qquad": "2em", " ": ".25em"}
FENCE = {"pmatrix": ("(", ")"), "bmatrix": ("[", "]"), "vmatrix": ("|", "|"), "matrix": ("", ""), "cases": ("{", ""), "aligned": ("", "")}
TOKEN = re.compile(r"\\begin\{\w+\}|\\end\{\w+\}|\\[A-Za-z]+|\\.|\d+(?:\.\d+)?|[가-힣]+|\s+|.", re.S)


class TexError(ValueError):
    pass


def _o(ch, extra=""):
    return f"<mo{extra}>{html.escape(ch)}</mo>"


def _row(parts):
    return parts[0] if len(parts) == 1 else "<mrow>" + "".join(parts) + "</mrow>"


class _Parser:
    def __init__(self, src, block):
        self.src, self.block, self.i = src, block, 0
        self.t = [x for x in TOKEN.findall(src) if not x.isspace()]

    def peek(self):
        return self.t[self.i] if self.i < len(self.t) else None

    def next(self):
        tok = self.peek()
        if tok is None:
            raise TexError(f"수식이 중간에 끝났습니다: {self.src}")
        self.i += 1
        return tok

    def raw(self):
        """{...} 안의 글자를 그대로 읽는다."""
        start = self.src_pos()
        depth, j = 0, start
        while j < len(self.src):
            depth += {"{": 1, "}": -1}.get(self.src[j], 0)
            j += 1
            if depth == 0:
                break
        else:
            raise TexError(f"중괄호 짝이 안 맞음: {self.src}")
        used = len([x for x in TOKEN.findall(self.src[start:j]) if not x.isspace()])
        self.i += used
        return self.src[start + 1:j - 1]

    def src_pos(self):
        seen = pos = 0
        for m in TOKEN.finditer(self.src):
            if m[0].isspace():
                continue
            if seen == self.i:
                pos = m.start()
                break
            seen += 1
        if self.src[pos:pos + 1] != "{":
            raise TexError(f"{{ 가 필요합니다: {self.src}")
        return pos

    def group(self):
        if self.peek() == "{":
            self.next()
            out = self.many(("}",))
            self.next()
            return out
        return self.atom()

    def many(self, stop):
        out = []
        while self.peek() not in stop:
            if self.peek() is None:
                raise TexError(f"닫는 기호 {' '.join(stop)} 가 없음: {self.src}")
            if self.peek() == "}":
                raise TexError(f"중괄호 짝이 안 맞음: {self.src}")
            out.append(self.script())
        return _row(out) if out else "<mrow></mrow>"

    def script(self):
        big = self.peek() and self.peek()[1:] in BIG and self.peek()[0] == "\\"
        under = big and self.peek() not in ("\\int", "\\oint") and (self.block or self.peek() in ("\\lim",))
        base = "<mrow></mrow>" if self.peek() in ("^", "_") else self.atom()
        sub = sup = None
        while self.peek() in ("^", "_", "'"):
            tok = self.next()
            if tok == "'":
                sup = (sup or "") + _o("′", ' lspace="0" rspace="0"')
                continue
            val = self.group()
            if tok == "_":
                sub = val
            else:
                sup = (sup or "") + val
        if sup:
            sup = f"<mrow>{sup}</mrow>"
        a, b, c = ("munder", "mover", "munderover") if under else ("msub", "msup", "msubsup")
        if sub and sup:
            return f"<{c}>{base}{sub}{sup}</{c}>"
        if sub:
            return f"<{a}>{base}{sub}</{a}>"
        return f"<{b}>{base}{sup}</{b}>" if sup else base

    def table(self, name):
        if name not in FENCE:
            raise TexError(f"지원하지 않는 환경: {name}")
        rows, cells = [], []
        while True:
            cells.append(self.many(("&", "\\\\", f"\\end{{{name}}}")))
            tok = self.next()
            if tok != "&":
                rows.append(cells)
                cells = []
            if tok.startswith("\\end"):
                break
        left, right = FENCE[name]
        align = ' columnalign="left"' if name in ("cases", "aligned") else ""
        body = "".join("<mtr>" + "".join(f"<mtd>{c}</mtd>" for c in r) + "</mtr>" for r in rows)
        fence = ' stretchy="true" fence="true"'
        return ("<mrow>" + (_o(left, fence) if left else "") + f'<mtable class="{name}"{align}>{body}</mtable>'
                + (_o(right, fence) if right else "") + "</mrow>")

    def atom(self):
        tok = self.next()
        if tok == "{":
            out = self.many(("}",))
            self.next()
            return out
        if re.match(r"\d", tok):
            return f"<mn>{tok}</mn>"
        if re.match(r"[가-힣]", tok):
            return f"<mtext>{tok}</mtext>"
        if tok.startswith("\\begin"):
            return self.table(tok[7:-1])
        if tok[0] != "\\" or len(tok) == 1:
            if tok.isalpha():
                return f"<mi>{tok}</mi>"
            before = self.t[self.i - 2] if self.i > 1 else "("
            if tok in "+-" and (before in "(=<>[{|,&^_+-" or before in ("\\\\", "\\le", "\\ge", "\\ne", "\\times", "\\left", "\\to", "\\ ", "\\{")):
                return _o("−" if tok == "-" else "+", ' form="prefix" lspace="0" rspace="0"')
            return _o({"-": "−", "*": "∗"}.get(tok, tok), ' stretchy="false"' if tok in "()[]|" else "")
        name = tok[1:]
        if name in SPACE:
            return f'<mspace width="{SPACE[name]}"/>'
        if name in ("frac", "dfrac", "tfrac"):
            return f"<mfrac>{self.group()}{self.group()}</mfrac>"
        if name == "binom":
            return f'<mrow>{_o("(")}<mfrac linethickness="0">{self.group()}{self.group()}</mfrac>{_o(")")}</mrow>'
        if name == "sqrt":
            if self.peek() == "[":
                self.next()
                n = self.many(("]",))
                self.next()
                return f"<mroot>{self.group()}{n}</mroot>"
            return f"<msqrt>{self.group()}</msqrt>"
        if name in ("overline", "bar"):
            return f'<mrow class="ol">{self.group()}</mrow>'
        if name in ACC:
            return f'<mover accent="true">{self.group()}{_o(ACC[name])}</mover>'
        if name in ("text", "mathrm"):
            return f'<mtext>{html.escape(self.raw())}</mtext>'
        if name == "ce":
            return chem(self.raw())
        if name == "left":
            left = self.next()
            body = self.many(("\\right",))
            self.next()
            right = self.next()
            side = [_o(OPS.get(x[1:], x) if x[0] == "\\" else x, ' stretchy="true" fence="true"') if x != "." else "" for x in (left, right)]
            return f"<mrow>{side[0]}{body}{side[1]}</mrow>"
        if name in BIG:
            return _o(BIG[name], ' movablelimits="false" largeop="true"' if name in ("sum", "prod", "int", "oint") else "")
        if name in FUN:
            return f'<mi>{name}</mi><mspace width=".12em"/>' if self.peek() not in ("^", "_") else f"<mi>{name}</mi>"
        if name in SYM:
            return f"<mi>{SYM[name]}</mi>"
        if name in OPS:
            return _o(OPS[name])
        raise TexError(f"지원하지 않는 수식 기호: \\{name}")


def chem(src):
    """화학식: 2H2O, SO4^2-, ^{14}_{6}C, A + B -> C, 침전 v·기체 ^."""
    out = []
    for part in src.split():
        arrow = {"->": "→", "<->": "⇌", "+": "+", "v": "↓", "^": "↑"}.get(part)
        if arrow:
            out.append(f'<mspace width=".22em"/>{_o(arrow)}<mspace width=".22em"/>')
            continue
        iso = re.match(r"\^\{?(\d+)\}?_\{?(\d+)\}?", part)
        if iso:
            part = part[iso.end():]
            out.append(f"<mmultiscripts><mrow></mrow><mprescripts/><mn>{iso[2]}</mn><mn>{iso[1]}</mn></mmultiscripts>")
        coef = re.match(r"\d+", part)
        if coef:
            out.append(f"<mn>{coef[0]}</mn>")
            part = part[coef.end():]
        body, _, charge = part.partition("^")
        units = re.findall(r"([A-Z][a-z]?|[()\[\]])(\d*)|(e)|\((\w+)\)", body)
        if not units or "".join(a + b + c + d for a, b, c, d in units) != body:
            raise TexError(f"화학식을 읽지 못했습니다: {src}")
        for k, (el, n, electron, _) in enumerate(units):
            sym = f'<mi mathvariant="normal">{el or electron}</mi>' if (el or electron).isalpha() else _o(el, ' stretchy="false"')
            up = charge.strip("{}").replace("-", "−") if k == len(units) - 1 else ""
            down = f"<mn>{n}</mn>" if n else ""
            up = f"<mtext>{html.escape(up)}</mtext>" if up else ""
            out.append(f"<msubsup>{sym}{down}{up}</msubsup>" if down and up else f"<msub>{sym}{down}</msub>" if down
                       else f"<msup>{sym}{up}</msup>" if up else sym)
    return "<mrow>" + "".join(out) + "</mrow>"


def mathml(src, block=False):
    """수식 하나를 MathML로. 모르는 기호가 있으면 TexError(조용히 깨진 채 내보내지 않는다)."""
    p = _Parser(src, block)
    out = []
    while p.peek() is not None:
        if p.peek() == "}":
            raise TexError(f"중괄호 짝이 안 맞음: {src}")
        out.append(p.script())
    mode = ' display="block"' if block else ""
    return f'<math xmlns="http://www.w3.org/1998/Math/MathML"{mode}><mrow>{"".join(out)}</mrow></math>'


def inline(text):
    """글 속의 $$...$$(한 줄 수식)과 $...$를 바꾸고 나머지는 안전하게 옮긴다."""
    if text.replace("$$", "").count("$") % 2 or text.count("$$") % 2:
        raise TexError(f"$ 짝이 안 맞음: {text[:60]}")
    out = []
    for k, part in enumerate(re.split(r"(\$\$.+?\$\$|\$.+?\$)", text, flags=re.S)):
        if k % 2:
            out.append(mathml(part.strip("$"), part.startswith("$$")))
        else:
            out.append(html.escape(part, quote=False))
    return "".join(out)
