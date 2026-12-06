"""기존 hwp 문제지 → units.json 변환 (다시 조판할 때 사용).

hwp5proc(pyhwp)로 hwp 를 XML 로 바꾼 뒤 문단·표를 읽어 typeset.py 입력 형식으로 바꾼다.
    python from_hwp.py 문제.hwp units.json

규칙: 'N.' 으로 시작하는 문단=발문, '[a-b]'=공통 지문 지시문, ①~⑤=선택지,
1칸 표=지문 상자, ①이 들어간 여러 칸 표=선택지 표. 그림(PNG)은 같은 폴더에 저장한다.
"""
from __future__ import annotations

import json
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

CIRC = '①②③④⑤'


def _charshapes(root):
    return [dict(b=c.get('bold') == '1', u=c.get('underline') != 'none', i=c.get('italic') == '1')
            for c in root.iter('CharShape')]


def _markup(text: str, b: bool, u: bool, i: bool) -> str:
    t = text
    if i:
        t = '<i>%s</i>' % t
    if b:
        t = '<b>%s</b>' % t
    if u:
        t = '<u>%s</u>' % t
    return t


def _para(p, cs):
    s, tables, imgs = '', [], []
    for ls in p.findall('LineSeg'):
        for e in ls:
            if e.tag == 'Text':
                c = cs[int(e.get('charshape-id'))]
                s += _markup(e.text or '', c['b'], c['u'], c['i'])
            elif e.tag == 'ControlChar' and e.get('name') == 'LINE_BREAK':
                s += '\n'
            elif e.tag == 'TableControl':
                tables.append(_table(e, cs))
            elif e.tag == 'GShapeObjectControl':
                pic = [x for x in e.iter() if x.get('bindata-id')]
                if pic:
                    imgs.append(int(pic[0].get('bindata-id')))
    s = re.sub(r'</(b|u|i)><\1>', '', s)
    return s, tables, imgs


def _table(t, cs):
    rows = []
    for tr in t.find('TableBody').findall('TableRow'):
        rows.append(['\n'.join(_para(p, cs)[0] for p in c.findall('Paragraph')).strip() for c in tr.findall('TableCell')])
    return rows


def plain(s):
    return re.sub(r'</?(b|u|i)>', '', s)


def convert(xml_text: str, img_names: dict[int, str]) -> list[dict]:
    root = ET.fromstring(xml_text)
    cs = _charshapes(root)
    paras = [p for cset in root.iter('ColumnSet') for p in cset.findall('Paragraph')]
    items: list[dict] = []
    group = None
    q = None
    started = False
    for p in paras:
        text, tables, imgs = _para(p, cs)
        t = plain(text).strip()
        if not started:
            if re.match(r'^1\.\s', t):
                started = True
            else:
                continue
        m = re.match(r'^(\d+)\.\s*(.*)$', plain(text).strip(), re.S)
        g = re.match(r'^(\[\d+\s*[-~]\s*\d+\])\s*(.*)$', t)
        if m and not tables:
            body = re.sub(r'^\s*(<[bui]>)*\d+\.\s*(</[bui]>)*\s*', '', text)
            pts = re.search(r'\s*\[([\d.]+)\s*점\]', plain(body))
            src = None
            sm = re.search(r'\[[\d.]+\s*점\]\s*(\(.*\))\s*$', plain(body))
            if sm:
                src = sm.group(1)
            stem = re.sub(r'\s*\[[\d.]+\s*점\].*$', '', body, flags=re.S).strip()
            q = {'no': int(m.group(1)), 'stem': stem, 'points': pts.group(1) if pts else None}
            if src:
                q['source'] = src
            gl = group and group.get('_range')
            if gl and gl[0] <= q['no'] <= gl[1]:
                group['questions'].append(q)
            else:
                group = None
                items.append(q)
            continue
        if g:
            a, b = map(int, re.findall(r'\d+', g.group(1)))
            group = {'type': 'group', 'label': g.group(1).replace(' ', ''), 'text': g.group(2), 'passage': [],
                     'questions': [], '_range': (a, b)}
            items.append(group)
            q = None
            continue
        for im in imgs:
            if q is not None and im in img_names:
                q['image'] = img_names[im]
        if t[:1] in CIRC and not tables and q is not None:
            if len(t) > 1:
                q.setdefault('choices', []).append(text.strip())
            continue
        if t in ('⬇', '↓'):
            continue
        for tb in tables:
            cells = [c for r in tb for c in r]
            if len(tb) == 1 and len(tb[0]) == 1:
                paras_ = [x for x in tb[0][0].split('\n') if x.strip()]
                if q is None and group is not None and not group['passage']:
                    group['passage'] = paras_
                elif q is not None:
                    if q.get('passage') is None and '주어진 문장' in plain(q['stem']) and 'given' not in q \
                            and len(plain(tb[0][0])) < 300:
                        q['given'] = tb[0][0]
                    elif q.get('passage') is None:
                        q['passage'] = paras_
                    else:
                        # 요약문 상자(지문 → 요약문 → 화살표 → 선택지 표)
                        q['summary'] = paras_
            elif q is not None and any(plain(c)[:1] in CIRC for c in cells):
                if all(plain(c) == '' or plain(c)[:1] in CIRC for c in cells):
                    q['choices'] = [c for c in cells if plain(c).strip()[1:].strip()]
                else:
                    q['choices'] = {'header': tb[0], 'rows': tb[1:]}
    for it in items:
        it.pop('_range', None)
    return items


def main(argv):
    src, out = Path(argv[1]), Path(argv[2])
    xml_text = subprocess.run(['hwp5proc', 'xml', str(src)], capture_output=True, text=True, check=True).stdout
    img_names = {}
    ls = subprocess.run(['hwp5proc', 'ls', str(src)], capture_output=True, text=True).stdout.split()
    for name in ls:
        mm = re.match(r'BinData/BIN(\d+)\.png', name)
        if mm and int(mm.group(1)) > 1:   # BIN0001 = 기존 로고
            fn = '%s_img%s.png' % (out.stem, mm.group(1))
            data = subprocess.run(['hwp5proc', 'cat', str(src), name], capture_output=True).stdout
            (out.parent / fn).write_bytes(data)
            img_names[int(mm.group(1))] = fn
    items = convert(xml_text, img_names)
    out.write_text(json.dumps({'items': items}, ensure_ascii=False, indent=1), encoding='utf-8')
    print('questions', sum(1 for it in items if it.get('type') != 'group') +
          sum(len(it['questions']) for it in items if it.get('type') == 'group'))


if __name__ == '__main__':
    main(sys.argv)
