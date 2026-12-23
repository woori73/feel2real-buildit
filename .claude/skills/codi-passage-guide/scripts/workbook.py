#!/usr/bin/env python3
"""해설서 데이터 + 학교 출제 방식 + 문항 데이터로 워크북·예상문제·정답 해설을 만든다."""
import argparse
import html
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
.wbk .tr li,.wbk .wv li{padding-top:var(--g,4px);padding-bottom:var(--g,4px)}.wbk .tr li>.n{top:calc(var(--g,4px) + 4px)}
.paper{height:1030px;display:flex;flex-direction:column;color:#111;font:var(--fs,12pt)/1.5 'HCR Batang','Batang','Noto Serif KR','Noto Serif CJK KR',serif}
.paper table{border-collapse:collapse;width:100%}.hd td{border:1px solid #111;text-align:center;padding:3px 4px;font:600 10.5pt/1.35 'Noto Sans KR','Noto Sans CJK KR',sans-serif}
.hd{border:2.5px solid #111;margin-bottom:6px}.rh{display:flex;justify-content:space-between;font:9.5pt/1.6 'Noto Sans KR','Noto Sans CJK KR',sans-serif}
.cols{flex:1;min-height:0;border:1px solid #111;padding:9px 11px;columns:2;column-gap:22px;column-rule:1px solid #111;column-fill:auto}
.ft{text-align:center;font:8pt/1.5 'Noto Sans KR','Noto Sans CJK KR',sans-serif;padding-top:3px}.go{text-align:center;font-weight:700;padding-top:6px}
.note{border:1px dashed #111;padding:4px 8px;font-size:.86em;margin-bottom:12px;break-inside:avoid}.note b{display:block;text-align:center}
.q{margin-bottom:17px}.st{padding-left:1.5em;text-indent:-1.5em;break-inside:avoid;break-after:avoid;margin-bottom:5px}.st.set{font-weight:700;padding:0;text-indent:0}
.st .no{font-style:italic;font-weight:700;margin-right:.45em}.st u,.box u,.pas u{text-underline-offset:3px}.pt2{white-space:nowrap}
.pas,.box,.op{text-align:justify;word-break:normal}.pas{text-indent:1em}.box{border:1px solid #111;padding:6px 9px;margin:4px 0 7px;break-inside:avoid}
.lg{position:relative;margin-top:14px;padding-top:11px}.lg>b{position:absolute;top:-.8em;left:0;right:0;text-align:center;font-weight:400;text-indent:0}.lg>b span{background:#fff;padding:0 8px}
.cond p{padding-left:1.2em;text-indent:-1.2em;text-align:left}.mid{text-align:center}
.memo p{text-align:left;font-family:'Noto Sans KR','Noto Sans CJK KR',sans-serif;font-size:.9em}.memo h4{text-align:center;font:italic 500 1.15em 'Noto Sans KR','Noto Sans CJK KR',sans-serif;margin-bottom:3px}
.memo .d1{padding-left:.7em}.memo .d2{padding-left:2.5em;text-indent:-1.1em}
.bl{display:inline-block;min-width:4.6em;border-bottom:1px solid #111;text-align:center;line-height:1.15;text-indent:0;font-size:.9em}.bl.lo{min-width:6em}
.op li{padding-left:1.35em;text-indent:-1.35em;break-inside:avoid}.ci{display:inline-block;width:1.35em;text-indent:0;text-align:left}.op.sh{display:flex;justify-content:space-between;padding-right:8%}.op.ab td{padding:1px 0}.op.ab{width:88%!important}
.cell{margin-top:6px}.cell td{border:1px solid #111;height:27px;text-align:center}.cell td.k{width:13%}.slots{display:flex;flex-wrap:wrap;gap:9px 9px;padding-left:2.2em;position:relative;margin-top:7px}
.slots::before{content:'답 :';position:absolute;left:0}.slots i{flex:0 0 calc(25% - 7px);min-width:0;border-bottom:1px solid #111;height:22px;text-align:center}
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


def keys(q):
    """정답 번호 목록. 「모두 고르시오」는 정답이 여러 개다."""
    return q["answer"] if isinstance(q["answer"], list) else [q["answer"]]


def check_question(q, passage):
    out, tag = [], f"{q['id']}번"
    if "options" in q:
        ans, wrong = keys(q), q.get("wrong", {})
        if len(q["options"]) != 5 or not ans or not set(ans) <= set(range(1, 6)):
            out.append(f"{tag}: 선택지 5개와 정답 1~5가 필요함")
        if set(wrong) != {str(n) for n in range(1, 6) if n not in ans}:
            out.append(f"{tag}: 정답을 뺀 선택지 {5 - len(ans)}개의 까닭이 필요함")
        if len(ans) > 1 and "모두" not in q["stem"] and f"{len(ans)}개" not in q["stem"]:
            out.append(f"{tag}: 정답이 {len(ans)}개인데 발문에 「모두」나 개수가 없음")
        if ans == [1] and any(k in q["pattern"] for k in NOT_FIRST):
            out.append(f"{tag}: 순서·삽입·어휘는 정답이 ①일 수 없음")
    if "bank" in q:
        given = Counter(words(" ".join(q.get("forms", {}).get(w, w) for w in q["bank"])))
        extra = Counter(words(q["answer"])) - given
        unused = given - Counter(words(q["answer"]))
        if unused or sum(extra.values()) != q["extra"]:
            out.append(f"{tag}: 보기와 정답의 낱말이 맞지 않음 (남음 {list(unused)}, 추가 {list(extra)})")
        out += [f"{tag}: 추가 낱말 「{w}」가 본문에 없음" for w in extra if w not in words(passage)]
    for bad, good in q.get("fix", []):
        if bad == good or bad not in q["text"]:
            out.append(f"{tag}: 틀린 곳 「{bad}」를 글에서 찾을 수 없음")
    seen = " ".join([q["stem"], q.get("text", ""), *q.get("options", []), *q.get("conditions", [])])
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
    tip = f'<p class="tip"><b>채점 기준</b>{rules}</p>' if rules else ""
    step4 = "4단계 서답형 연습" if any("options" not in q for q in pack["questions"]) else "4단계 문장 쓰기"
    sub = f'{profile["school"]} 맞춤'
    return (f'<div class="side wbk">{head(guide, "워크북", sub)}{section("1단계 어휘: 뜻 쓰기", f"""<ul class="wv">{voc}</ul>""")}'
            f'{section("2단계 해석: 끊어 읽고 우리말로 쓰기", f"""<ol class="tr">{tr}</ol>""")}</div>'
            f'<div class="side wbk">{section("3단계 어법·어휘: 알맞은 것 고르기", f"""<ol class="tr">{pick}</ol>""")}'
            f'{section(f"{step4}: 주어진 낱말을 모두 써서 문장 완성하기", f"""<ol class="tr">{build}</ol>""")}'
            f'{tip}</div>')


def safe(t):
    """밑줄 <u>만 남기고 나머지는 글자 그대로 보이게 한다."""
    return re.sub(r"&lt;(/?u)&gt;", r"<\1>", esc(t))


def blanks(t):
    """(A)______ 는 시험지처럼 밑줄 안에 기호를 넣고, 홀로 있는 빈칸은 길게 긋는다."""
    t = safe(t)
    t = re.sub(r"\b([a-z])(_{3,})", r'<span class="nw">\1\2</span>', t)
    t = re.sub(r"\((\w)\)_{3,}", r'<span class="bl">(\1)</span>', t)
    t = re.sub(r"\( ([①-⑤]) \)", "(\u00a0\\1\u00a0)", t)
    return re.sub(r"_{3,}([.,?!”]*)", r'<span class="nw"><span class="bl lo">&nbsp;</span>\1</span>', t)


def stem(t):
    """발문에서 놓치기 쉬운 말에 밑줄을 긋는다."""
    t = re.sub(r"(&lt;\w+&gt;\w*)", r'<span class="nw">\1</span>', esc(t))
    return re.sub(r"(않[은는]|틀린|없는|한 단어|모두|\d개)", r"<u>\1</u>", t)


def legend(title, body, cls=""):
    return f'<div class="box lg {cls}"><b><span>&lt; {title} &gt;</span></b>{body}</div>'


def passage_box(q):
    """문항에 딸린 글: 필기(note), 제목 있는 상자(box), 테두리 없는 지문(plain), 상자."""
    if not q.get("text"):
        return ""
    lines = [blanks(p) for p in q["text"].split(chr(10))]
    if q.get("note"):
        depth = {"•": "d1", "└": "d2"}
        rows = "".join(f'<p class="{depth.get(p[0], "d0")}">{p}</p>' for p in lines)
        return f'<div class="box memo"><h4>{esc(q["note"])}</h4>{rows}</div>'
    rows = "".join(f"<p>{p}</p>" for p in lines)
    if q.get("box"):
        return legend(esc(q["box"]), rows)
    return f'<div class="pas">{rows}</div>' if q.get("plain") else f'<div class="box">{rows}</div>'


def option_list(ops):
    if ops == list(CIRCLE):  # 지문의 밑줄 번호가 곧 선택지인 문항
        return ""
    if all("……" in o for o in ops):
        cells = [[esc(x.strip()) for x in o.split("……")] for o in ops]
        rows = "".join(f"<tr><td>{CIRCLE[i]}</td><td>{'</td><td>…</td><td>'.join(c)}</td></tr>" for i, c in enumerate(cells))
        top = "</td><td></td><td>".join(f"({x})" for x in "ABCDE"[:len(cells[0])])
        return f'<table class="op ab"><tr><td></td><td>{top}</td></tr>{rows}</table>'
    short = " sh" if max(map(len, ops)) < 6 else ""
    rows = "".join(f'<li><span class="ci">{CIRCLE[i]}</span>{esc(o)}</li>' for i, o in enumerate(ops))
    return f'<ul class="op{short}">{rows}</ul>'


def answer_space(q):
    """서답형 답란: 고치기는 표, 영작은 낱말 수만큼 빈칸, 낱말 채우기는 번호 칸, 나머지는 줄."""
    if "fix" in q:
        rows = "".join(f'<tr><td class="k">({i + 1})</td><td></td><td class="k">→</td><td></td></tr>' for i in range(len(q["fix"])))
        return f'<table class="cell"><tr><td class="k"></td><td>틀린 부분</td><td class="k"></td><td>옳게 고친 것</td></tr>{rows}</table>'
    if "bank" in q:
        return f'<div class="slots">{"<i></i>" * len(words(q["answer"]))}</div>'
    if q.get("cells"):
        tds = [f'<td class="k">({i + 1})</td><td></td>' for i in range(q["cells"])]
        return f'<table class="cell">{"".join(f"<tr>{chr(32).join(tds[i:i + 2])}</tr>" for i in range(0, len(tds), 2))}</table>'
    return '<div class="ln"></div>' * q.get("lines", 1)


def question(q):
    label = f'[서답형{esc(q["id"].split()[-1])}]' if q["id"].startswith("서답") else f'{esc(q["id"])}.'
    point = esc(q.get("each") or f'{q["points"]}점')
    cond = legend("조건", "".join(f"<p>■ {esc(c)}</p>" for c in q["conditions"]), "cond") if q.get("conditions") else ""
    bank = legend("보기", f'<p class="mid">{esc(" / ".join(q["bank"]))}</p>') if "bank" in q else ""
    given = f'<div class="box">{esc(q["given"])}</div>' if q.get("given") else ""
    body = option_list(q["options"]) if q.get("options") else answer_space(q)
    return (f'<div class="q" id="q{html.escape(q["id"].replace(" ", ""))}"><p class="st"><span class="no">{label}</span>{stem(q["stem"])} '
            f'<span class="pt2">[{point}]</span></p>{given}{passage_box(q)}{cond}{bank}{body}</div>')


def exam_head(pack, profile):
    """첫 쪽 머리 표."""
    n = [sum(("options" in q) == k for q in pack["questions"]) for k in (True, False)]
    count = [f"{c}문항 (1 ~ {c}번)" if c > 1 else f"{c}문항" for c in n]
    written = f'<td>서답형</td><td>{count[1]}</td>' if n[1] else ""
    return (f'<table class="hd"><tr><td colspan="2">기출예상문제</td><td colspan="2">{esc(profile.get("subject", "영어"))}</td>'
            f'<td>{esc(profile["school"])} 대비</td></tr><tr><td>선택형</td><td{"" if n[1] else " colspan=3"}>{count[0]}</td>{written}'
            '<td>(&emsp;)반 (&emsp;)번 성명 (&emsp;&emsp;&emsp;&emsp;)</td></tr></table>')


def exam(pack, guide, profile):
    """학교 시험지 모양: 머리 표, 테두리, 가운데 줄, 두 단."""
    pages = [[]]
    for q in pack["questions"]:
        if q.get("break"):
            pages.append([])
        pages[-1].append(question(q))
    notice = "".join(f"<br>{esc(r)}" for r in profile["rules"])
    note = f'<div class="note"><b>• 서답형 답안 작성 시 유의 사항 •</b>{notice.removeprefix("<br>")}</div>' if notice else ""
    first = (f'{note}<div class="q set"><p class="st set">{esc(pack["lead"])}</p>'
             f'<div class="pas">{blanks(pack["passage"])}</div></div>')
    run = f'<p class="rh"><span>기출예상문제</span><span>{esc(profile.get("subject", "영어"))}</span><span>{esc(profile["school"])} 대비</span></p>'
    out = ""
    for i, p in enumerate(pages):
        end = "- 끝 -" if i == len(pages) - 1 else "- 다음 장 계속 -" if i % 2 else "- 뒷면 계속 -"
        out += (f'<div class="side paper">{run if i else exam_head(pack, profile)}<div class="cols">{"" if i else first}{"".join(p)}'
                f'<p class="go">{end}</p></div><p class="ft">연습용으로 새로 만든 문제이며 학교 공식 시험지가 아닙니다.<br>({i + 1}/{len(pages)})쪽</p></div>')
    return out


# 글자를 두 단에 꽉 차는 크기로 맞추고, 워크북은 쓰는 칸을 넓혀 쪽 아래를 비우지 않는다.
FIT = """<script>document.fonts.ready.then(()=>{const R=document.documentElement.style,C=[...document.querySelectorAll('.cols')];
let f=13;const over=()=>C.some(c=>c.scrollWidth>c.clientWidth+1);R.setProperty('--fs',f+'pt');
const cut=()=>[...document.querySelectorAll('.cols .q')].filter(q=>q.getClientRects().length>1).length;
while(f>9&&over()||f>11.4&&cut()){f-=.1;R.setProperty('--fs',f+'pt')}
C.forEach(c=>{const g={},z=c.getBoundingClientRect();[...c.querySelectorAll('.q')].forEach(q=>{for(const r of q.getClientRects())(g[Math.round(r.left)]??=[]).push([q,r.bottom])});
const n=cut();Object.values(g).forEach(a=>{const free=z.bottom-24-(a.at(-1)[0].nextElementSibling?.matches('.go')?34:0)-a.at(-1)[1];
for(let k=1;a.length>1&&free>0&&k>=0;k-=.25){a.slice(0,-1).forEach(([q])=>{q.style.marginBottom=17+k*Math.min(48,free/(a.length-1))+'px'});if(!over()&&cut()<=n)break}})});
if(over())document.body.dataset.over='문제지';
document.querySelectorAll('.wbk').forEach(e=>{let g=4;while(e.getBoundingClientRect().height<1020&&g<16){g+=.5;e.style.setProperty('--g',g+'px')}
if(e.getBoundingClientRect().height>1030)e.style.setProperty('--g',g-.5+'px')});document.body.dataset.fit=f.toFixed(1)})</script>"""


def answers(pack, guide, profile):
    pat = {p["id"]: p for p in profile["patterns"]}
    rows = "".join(f'<tr><td>{esc(q["id"])}</td><td>{esc(pat[q["pattern"]]["name"])}</td><td>{esc(pat[q["pattern"]]["evidence"])}</td></tr>'
                   for q in pack["questions"])
    sol = ""
    for q in pack["questions"]:
        ans = "".join(CIRCLE[n - 1] for n in keys(q)) if "options" in q else esc(q["answer"])
        wrong = " ".join(f"{CIRCLE[int(k) - 1]} {esc(v)}" for k, v in q.get("wrong", {}).items())
        sol += f'<li><span class="no">{esc(q["id"])}</span><b>{ans}</b> {esc(q["why"])}{f"<p>{wrong}</p>" if wrong else ""}</li>'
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
            f'<style>{CSS}</style></head><body>{parts}{FIT}</body></html>')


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
        js = js.replace("const over=", "await p.waitForFunction(()=>document.body.dataset.fit);const long=await p.evaluate(()=>"
                        "document.body.dataset.over);if(long)console.error(long+'가 두 단을 넘침: break로 쪽을 나누세요');const over=", 1)
        pdf = out.with_suffix(".pdf")
        if subprocess.run(["node", "-e", js, str(out), str(pdf)]).returncode:
            return 2
        print(pdf)
    return 0


if __name__ == "__main__":
    sys.exit(main())
