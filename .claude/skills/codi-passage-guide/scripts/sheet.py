"""여러 지문의 문항을 한 벌의 기출예상문제지로 묶는다. 번호·지문 묶음·쪽 나누기를 다시 맞춘다."""
import copy
import re

from render import esc, section
from workbook import CIRCLE, CSS, FIT, blanks, exam_head, keys, question

LABEL = re.compile(r"^\[[^\]]*\]")

# 넘치는 문항을 다음 쪽으로 넘긴다. 글자 크기 맞춤(FIT)보다 먼저 돈다.
FLOW = """<script>document.fonts.ready.then(()=>{document.documentElement.style.setProperty('--fs','10.8pt');
let p=document.querySelector('.paper');const L=[p];
for(;;){const c=p.querySelector('.cols'),q=[...c.querySelectorAll('.q')],go=c.querySelector('.go'),move=[];
while(c.scrollWidth>c.clientWidth+1&&q.length-move.length>1)move.unshift(q[q.length-1-move.length]),move[0].remove();
let last=c.querySelector('.q:last-of-type')||q[0];if(move.length&&last.classList.contains('set')&&c.querySelectorAll('.q').length>1){last.remove();move.unshift(last)}
if(!move.length)break;const n=p.cloneNode(true);n.querySelector('.hd')?.remove();n.querySelector('.rh')?.remove();
const r=document.querySelector('template').content.cloneNode(true),b=n.querySelector('.cols');n.prepend(r);b.replaceChildren(...move,go.cloneNode(true));p.after(n);p=n;L.push(p)}
L.forEach((e,i)=>{e.querySelector('.go').textContent=i==L.length-1?'- 끝 -':i%2?'- 다음 장 계속 -':'- 뒷면 계속 -';e.querySelector('.pn').textContent=`(${i+1}/${L.length})쪽`})})</script>"""


def spans(ns):
    """[1,2,3,6] → 1~3, 6"""
    out = []
    for n in ns:
        if out and out[-1][1] == n - 1:
            out[-1][1] = n
        else:
            out.append([n, n])
    return ", ".join(str(a) if a == b else f"{a}~{b}" for a, b in out)


def lead_ids(lead):
    """지문 안내 「[선택형 1~4, 서답형 2]」에 적힌 문항 번호."""
    ids, kind = set(), ""
    for part in LABEL.match(lead).group()[1:-1].split(",") if LABEL.match(lead) else []:
        kind = "서답 " if "서답" in part else "" if "선택" in part else kind
        n = [int(x) for x in re.findall(r"\d+", part)]
        ids |= {f"{kind}{i}" for i in range(n[0], n[-1] + 1)} if n else set()
    return ids


def combine(items, points=None):
    """[{pack, questions?}] → 지문 묶음별 문항. 지문이 딸리지 않은 서답형은 맨 뒤로 보낸다."""
    groups, tail, seen, problems = [], [], set(), []
    for k, it in enumerate(items, 1):
        pack = copy.deepcopy(it["pack"])
        have = [q["id"] for q in pack["questions"]]
        want = [str(i) for i in it.get("questions") or have]
        problems += [f"{k}번째 지문: 고른 문항 「{i}」이 없음" for i in want if i not in have]
        shared, qs = lead_ids(pack["lead"]), [q for q in pack["questions"] if q["id"] in want]
        near = [q for q in qs if q["id"] in shared or "윗글" in q["stem"] or LABEL.match(q["stem"])]
        rest = [q for q in qs if q not in near]
        for q in qs:
            key = (q["stem"], q.get("text"), str(q.get("options")))
            if q not in near and key in seen:
                problems.append(f"{k}번째 지문: {q['id']}번이 앞 지문의 문항과 같음")
            seen.add(key)
        groups.append((pack if near else None, near, [q for q in rest if "options" in q]))
        tail += [q for q in rest if "options" not in q]
    n = {True: 0, False: 0}

    def number(q):
        n["options" in q] += 1
        q["id"] = str(n[True]) if "options" in q else f"서답 {n[False]}"
    for pack, near, rest in groups:
        for q in near + rest:
            number(q)
        if pack:
            on = [q["id"] for q in near if not LABEL.match(q["stem"])] or [q["id"] for q in near]
            pick, write = ([int(i.split()[-1]) for i in on if i.startswith("서답") is w] for w in (False, True))
            label = f"선택형 {spans(pick)}, 서답형 {spans(write)}" if pick and write else f"서답형 {spans(write)}" if write else spans(pick)
            pack["lead"] = f"[{label}] {LABEL.sub('', pack['lead']).strip()}"
            for q in near:
                q["stem"] = LABEL.sub(f"[{label}]", q["stem"])
    for q in tail:
        number(q)
    order = [q for _, near, rest in groups for q in near + rest] + tail
    if not order:
        problems.append("문항이 없음")
    if points:
        if len(points) != len(order):
            problems.append(f"배점 {len(points)}개와 문항 {len(order)}개가 맞지 않음")
        for q, p in zip(order, points):
            q["points"] = p
            q.pop("each", None)
    return groups, tail, order, problems


def total(order):
    """each로 적은 문항은 points가 없을 수 있어 그때는 합계를 내지 않는다."""
    return round(sum(q["points"] for q in order), 1) if all("points" in q for q in order) else None


def document(title, profile, groups, tail, order):
    body = ""
    for pack, near, rest in groups:
        if pack:
            body += (f'<div class="q set"><p class="st set">{esc(pack["lead"])}</p>'
                     f'<div class="pas">{blanks(pack["passage"])}</div></div>')
        body += "".join(map(question, near + rest))
    body += "".join(map(question, tail))
    rules = "<br>".join(map(esc, profile["rules"]))
    note = f'<div class="note"><b>• 서답형 답안 작성 시 유의 사항 •</b>{rules}</div>' if rules and any("options" not in q for q in order) else ""
    run = f'<p class="rh"><span>기출예상문제</span><span>{esc(profile.get("subject", "영어"))}</span><span>{esc(profile["school"])} 대비</span></p>'
    pat, sol, rows = {p["id"]: p for p in profile["patterns"]}, "", ""
    for q in order:
        ans = "".join(CIRCLE[i - 1] for i in keys(q)) if "options" in q else esc(q["answer"])
        wrong = " ".join(f"{CIRCLE[int(k) - 1]} {esc(v)}" for k, v in q.get("wrong", {}).items())
        sol += f'<li><span class="no">{esc(q["id"])}</span><b>{ans}</b> {esc(q["why"])}{f"<p>{wrong}</p>" if wrong else ""}</li>'
        rows += f'<tr><td>{esc(q["id"])}</td><td>{esc(pat[q["pattern"]]["name"])}</td><td>{esc(pat[q["pattern"]]["evidence"])}</td></tr>'
    table = f'<table class="tb"><tr><th>문항</th><th>출제 방식</th><th>기출에서 확인한 곳</th></tr>{rows}</table>'
    return (f'<!doctype html><html lang="ko"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">'
            f'<title>{esc(title)}</title><style>{CSS}.q.set{{break-after:avoid}}</style></head><body><template>{run}</template>'
            f'<article><div class="side paper">{exam_head({"questions": order}, profile)}<div class="cols">{note}{body}<p class="go"></p></div>'
            f'<p class="ft">연습용으로 새로 만든 문제이며 학교 공식 시험지가 아닙니다.<br><span class="pn"></span></p></div></article>'
            f'<article><div class="side flow"><header><p class="src"><strong>정답과 해설</strong><span>{esc(profile["school"])} 맞춤</span></p>'
            f'<h1>{esc(title)}</h1></header>{section("기출예상문제", f"""<ol class="so">{sol}</ol>""")}'
            f'{section("문항마다 따른 학교 출제 방식", table)}</div></article>{FLOW}{FIT}</body></html>')
