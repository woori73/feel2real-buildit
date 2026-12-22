#!/usr/bin/env python3
"""해설서 데이터 + 학교 출제 방식 + 문항 데이터로 워크북·예상문제·정답 해설을 만든다."""
import argparse
import json
import random
import re
import subprocess
import sys
from collections import Counter
from pathlib import Path

import render
from render import esc, num, plain, section, squash

CIRCLE = "①②③④⑤"
NOT_FIRST = ("순서", "삽입", "어휘")
BANNED = ("예시", "원문", "변형")

CSS = render.CSS + """
.side+.side{break-before:page}.side section:first-of-type{margin-top:10px}
.w{border-bottom:1px solid var(--muted);flex:1;min-width:60px}
.wv{display:grid;grid-template-columns:1fr 1fr;gap:0 24px}.wv li{display:flex;gap:10px;padding:4px 0}.wv b{min-width:92px}
.en{font-family:'Source Sans 3','Segoe UI','Helvetica Neue',Arial,sans-serif;font-size:10.6pt;line-height:1.5}
.tr li{padding:4px 0 0 20px;break-inside:avoid;position:relative}.tr li>.n{position:absolute;left:0;top:8px}
.sl{color:var(--leaf);font-weight:700;margin:0 5px}.ln{border-bottom:1px solid #b9ae9f;height:23px}
.pick{font-weight:700;color:var(--leaf);white-space:nowrap}.bank{border:1px solid var(--line);border-radius:5px;padding:3px 9px;margin:3px 0}
.tip{background:var(--soft);border-radius:5px;padding:4px 10px;margin-top:6px;font-size:8.6pt}
.two{columns:2;column-gap:26px;column-rule:1px solid var(--line);margin-top:8px}
.q{break-inside:avoid;margin-bottom:15px}.q>.st{font-weight:600;margin-bottom:4px}.q .no{color:var(--leaf);font-size:12pt;font-weight:800;margin-right:6px}
.pt2{color:var(--muted);font-weight:400;font-size:8.2pt;white-space:nowrap}
.box{border:1px solid var(--ink);padding:7px 10px;margin:4px 0 6px;font-size:10.2pt;word-break:normal}
.box p+p{margin-top:2px}.box u{text-underline-offset:3px}.op li{padding:2px 0 2px 18px;text-indent:-18px}.op.sh{display:flex;flex-wrap:wrap;gap:0 20px}
.tb{width:100%;border-collapse:collapse;font-size:8.7pt}.tb th,.tb td{border-bottom:1px solid var(--line);padding:3px 8px 3px 0;text-align:left;vertical-align:top}
.tb th{color:var(--leaf);white-space:nowrap}.so li{padding:5px 0;border-bottom:1px solid var(--line);break-inside:avoid}
.so .no{color:var(--leaf);font-weight:800;margin-right:8px}.so p{color:var(--muted);font-size:8.7pt}
"""


def words(t):
    return re.findall(r"[a-z'’-]+", t.lower())


def bare(t):
    """밑줄과 ⓐ 같은 기호를 지운 글."""
    return squash(re.sub(r"</?u>|[ⓐ-ⓩ]|\([a-e]\)", "", t))


def check(pack, guide, profile):
    """문제가 되는 점을 모두 돌려준다. 빈 목록이면 통과."""
    out = []
    qs, known = pack["questions"], {p["id"] for p in profile["patterns"]}
    if [q["pattern"] for q in qs] != profile["recipe"]:
        out.append("문항 구성이 학교 출제 구성(recipe)과 다름")
    out += [f"{q['id']}번: 학교 출제 방식에 없는 「{q['pattern']}」" for q in qs if q["pattern"] not in known]
    text = {s["n"]: squash(plain(" ".join(c["en"] for c in s["chunks"]))) for s in guide["sentences"]}
    for c in pack["choices"]:
        if len(re.findall(rf"\b{re.escape(c['right'])}\b", text.get(c["s"], ""))) != 1:
            out.append(f"워크북 고르기 {c['s']}번 문장: 「{c['right']}」가 한 번만 나와야 함")
    out += [f"워크북 영작: 없는 문장 번호 {n}" for n in pack["rebuild"] if n not in text]
    passage = squash(guide["passage"])
    if "passage" in pack:
        want = passage.replace(pack["blank"], "______") if pack.get("blank") else passage
        if bare(pack["passage"]) != want:
            out.append("예상문제 지문이 본문과 다름")
    for q in qs:
        out += check_question(q, passage)
    return out


def check_question(q, passage):
    out, tag = [], f"{q['id']}번"
    if "options" in q:
        if len(q["options"]) != 5 or q["answer"] not in range(1, 6):
            out.append(f"{tag}: 선택지 5개와 정답 1~5가 필요함")
        if len(q.get("wrong", {})) != 4 or str(q["answer"]) in q.get("wrong", {}):
            out.append(f"{tag}: 정답을 뺀 선택지 4개의 까닭이 필요함")
        if q["answer"] == 1 and any(k in q["pattern"] for k in NOT_FIRST):
            out.append(f"{tag}: 순서·삽입·어휘는 정답이 ①일 수 없음")
    if "bank" in q:
        extra = Counter(words(q["answer"])) - Counter(words(" ".join(q["bank"])))
        unused = Counter(words(" ".join(q["bank"]))) - Counter(words(q["answer"]))
        if unused or sum(extra.values()) != q["extra"]:
            out.append(f"{tag}: 보기와 정답의 낱말이 맞지 않음 (남음 {list(unused)}, 추가 {list(extra)})")
        out += [f"{tag}: 추가 낱말 「{w}」가 본문에 없음" for w in extra if w not in words(passage)]
    for bad, good in q.get("fix", []):
        if bad == good or bad not in q["text"]:
            out.append(f"{tag}: 틀린 곳 「{bad}」를 글에서 찾을 수 없음")
    seen = " ".join([q["stem"], q.get("text", ""), *q.get("options", [])])
    out += [f"{tag}: 학생에게 보이는 글에 「{w}」" for w in BANNED if w in seen]
    if not q.get("why"):
        out.append(f"{tag}: 해설 없음")
    return out


def changed(old, new):
    """수정 전후를 비교해 달라진 문항 번호와 칸만 돌려준다."""
    a, b = ({q["id"]: q for q in d["questions"]} for d in (old, new))
    out = [f"{i}번 문항" for i in dict.fromkeys([*a, *b]) if a.get(i) != b.get(i)]
    return out + [k for k in dict.fromkeys([*old, *new]) if k != "questions" and old.get(k) != new.get(k)]


def shuffled(text):
    """낱말을 섞는다. 같은 문장은 언제나 같은 순서로 섞인다."""
    w = [x.strip(".,;:?!") for x in text.split()]
    w[0] = w[0] if w[0] == "I" else w[0].lower()
    mixed = w[:]
    random.Random(text).shuffle(mixed)
    return mixed


def head(guide, label, sub):
    return (f'<header><p class="src"><strong>{esc(label)}</strong><span>{esc(sub)}</span></p>'
            f'<h1>{esc(guide["title_ko"])}<small>{esc(guide["title_en"])}</small></h1></header>')


def workbook(pack, guide, profile):
    sents = {s["n"]: s for s in guide["sentences"]}
    full = {n: squash(plain(" ".join(c["en"] for c in s["chunks"]))) for n, s in sents.items()}
    voc = "".join(f'<li><b>{esc(v["en"])}</b><span class="w"></span></li>' for v in guide["vocab"])
    tr = "".join(f'<li>{num(n)}<p class="en">'
                 + '<i class="sl">/</i>'.join(esc(plain(c["en"])) for c in s["chunks"])
                 + '</p><div class="ln"></div></li>' for n, s in sents.items())
    pick = ""
    for i, c in enumerate(pack["choices"]):
        pair = [c["right"], c["wrong"]][:: 1 if i % 3 == 1 else -1]
        t = re.sub(rf"\b{re.escape(c['right'])}\b", lambda _: f'<b class="pick">[ {esc(" / ".join(pair))} ]</b>',
                   esc(full[c["s"]]), count=1)
        pick += f'<li>{num(c["s"])}<p class="en">{t}</p></li>'
    build = "".join(f'<li>{num(n)}<p>{esc(sents[n]["ko"])}</p><p class="bank en">{esc(" / ".join(shuffled(full[n])))}</p>'
                    '<div class="ln"></div><div class="ln"></div></li>' for n in pack["rebuild"])
    rules = "".join(f"<br>· {esc(r)}" for r in profile["rules"])
    sub = f'{profile["school"]} 맞춤'
    return (f'<div class="side">{head(guide, "워크북", sub)}{section("1단계 어휘: 뜻 쓰기", f"""<ul class="wv">{voc}</ul>""")}'
            f'{section("2단계 해석: 끊어 읽고 우리말로 쓰기", f"""<ol class="tr">{tr}</ol>""")}</div>'
            f'<div class="side">{section("3단계 어법·어휘: 알맞은 것 고르기", f"""<ol class="tr">{pick}</ol>""")}'
            f'{section("4단계 서답형 연습: 주어진 낱말을 모두 써서 문장 완성하기", f"""<ol class="tr">{build}</ol>""")}'
            f'<p class="tip"><b>채점 기준</b>{rules}</p></div>')


def question(q):
    text = f'<div class="box en">{"".join(f"<p>{p}</p>" for p in q["text"].split(chr(10)))}</div>' if q.get("text") else ""
    bank = f'<p class="bank en">{esc(" / ".join(q["bank"]))}</p>' if "bank" in q else ""
    ops = "".join(f"<li>{CIRCLE[i]} {esc(o)}</li>" for i, o in enumerate(q.get("options", [])))
    short = " sh" if max(map(len, q.get("options", [""]))) < 6 else ""
    body = f'<ul class="op{short}">{ops}</ul>' if ops else '<div class="ln"></div>' * q.get("lines", 1)
    return (f'<div class="q" id="q{q["id"]}"><p class="st"><span class="no">{q["id"]}</span>{esc(q["stem"])} '
            f'<span class="pt2">[{q["points"]}점]</span></p>{text}{bank}{body}</div>')


def exam(pack, guide, profile):
    pages, cur = [], []
    for q in pack["questions"]:
        if q.get("break"):
            pages.append(cur)
            cur = []
        cur.append(question(q))
    pages.append(cur)
    first = f'<div class="q"><p class="st">{esc(pack["lead"])}</p><div class="box en">{pack["passage"]}</div></div>'
    out = ""
    for i, p in enumerate(pages):
        h = head(guide, "기출예상문제", f'{profile["school"]} 맞춤 · 이름 ______________') if i == 0 else ""
        out += f'<div class="side">{h}<div class="two">{first if i == 0 else ""}{"".join(p)}</div></div>'
    return out


def answers(pack, guide, profile):
    pat = {p["id"]: p for p in profile["patterns"]}
    rows = "".join(f'<tr><td>{q["id"]}</td><td>{esc(pat[q["pattern"]]["name"])}</td><td>{esc(pat[q["pattern"]]["evidence"])}</td></tr>'
                   for q in pack["questions"])
    sol = ""
    for q in pack["questions"]:
        ans = CIRCLE[q["answer"] - 1] if "options" in q else esc(q["answer"])
        wrong = " ".join(f"{CIRCLE[int(k) - 1]} {esc(v)}" for k, v in q.get("wrong", {}).items())
        sol += f'<li><span class="no">{q["id"]}</span><b>{ans}</b> {esc(q["why"])}{f"<p>{wrong}</p>" if wrong else ""}</li>'
    voc = " · ".join(f'{esc(v["en"])} {esc(v["ko"])}' for v in guide["vocab"])
    pick = " ".join(f'{num(c["s"])}<b>{esc(c["right"])}</b>&ensp;' for c in pack["choices"])
    table = f'<table class="tb"><tr><th>문항</th><th>출제 방식</th><th>기출에서 확인한 곳</th></tr>{rows}</table>'
    return (f'<div class="side">{head(guide, "정답과 해설", profile["school"] + " 맞춤")}'
            f'{section("기출예상문제", f"""<ol class="so">{sol}</ol>""")}'
            f'{section("워크북", f"<p><b>1단계</b> {voc}</p><p><b>2단계·4단계</b> 해설서의 해석과 본문</p><p><b>3단계</b> {pick}</p>")}'
            f'{section("문항마다 따른 학교 출제 방식", table)}</div>')


def document(pack, guide, profile):
    parts = "".join(f"<article>{f(pack, guide, profile)}</article>" for f in (workbook, exam, answers))
    return (f'<!doctype html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" '
            f'content="width=device-width,initial-scale=1"><title>{esc(guide["title_ko"])} 워크북</title>'
            f'<style>{CSS}</style></head><body>{parts}</body></html>')


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("pack")
    ap.add_argument("--guide", required=True, help="해설서 JSON")
    ap.add_argument("--profile", required=True, help="학교 출제 방식 JSON")
    ap.add_argument("--before", help="수정 전 문항 JSON. 달라진 곳만 알려 준다")
    ap.add_argument("-o", "--out", default="워크북.html")
    ap.add_argument("--pdf", action="store_true")
    a = ap.parse_args(argv)
    load = lambda f: json.loads(Path(f).read_text(encoding="utf-8"))  # noqa: E731
    pack, guide, profile = load(a.pack), load(a.guide), load(a.profile)
    bad = render.check(guide) + check(pack, guide, profile)
    if bad:
        print("\n".join(bad), file=sys.stderr)
        return 1
    if a.before:
        print("달라진 곳: " + (", ".join(changed(load(a.before), pack)) or "없음"))
    out = Path(a.out).resolve()
    out.write_text(document(pack, guide, profile), encoding="utf-8")
    print(out)
    if a.pdf:
        js = render.PDF_JS.replace("코디 지문 해설서", "코디 워크북·기출예상문제")
        js = js.replace("`${Math.floor(i/2)+1}번째 지문 ${i%2+1}쪽`", "`${i+1}쪽`")
        pdf = out.with_suffix(".pdf")
        if subprocess.run(["node", "-e", js, str(out), str(pdf)]).returncode:
            return 2
        print(pdf)
    return 0


if __name__ == "__main__":
    sys.exit(main())
