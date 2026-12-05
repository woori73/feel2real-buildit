"""기출 시험지 형식 한글 조판 엔진.

문항 데이터(units.json)를 받아 기출 시험지와 같은 모양의 HWPML(.hml) 문서를 만든다.
.hml 은 한글 2007 이상(한글 2020 포함)에서 열리고, 한글에서 '다른 이름으로 저장 → 한글 문서(*.hwp)'
로 저장하면 납품용 hwp 가 된다.

조판 규칙(기출 기준)은 이 파일 안에 고정되어 있고, 요청마다 바뀌는 것은 config 값뿐이다.
- A4, 2단, 가운데 점선, 쪽 테두리, 1쪽 머리 표, 쪽 하단 '전체 N쪽 가운데 n쪽'
- 한 문항(발문~마지막 선택지)은 한 단에 넣는다. 넘치면 한글이 문항 전체를 다음 단으로 옮긴다
  (다음 문단과 함께 + 문단 보호). 지문이 하나인 문항은 지문 상자까지 함께 묶는다.
- 여러 문항이 함께 쓰는 지문([2-4] 등)은 단을 넘어가도 된다. 단, 지시문은 지문 첫 줄과 붙인다.
- 발문과 선택지 사이는 반 줄 띄운다.
- 선택지는 길이에 따라 한 줄에 5개 / 2개씩 / 한 줄에 하나로 자동 배치(탭 정렬, 표 사용 안 함).

사용법:
    python typeset.py config.json units.json out.hml
"""
from __future__ import annotations

import base64
import json
import re
import struct
import sys
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any
from xml.sax.saxutils import escape

MM = 283.465  # 1mm in HWPUNIT


# ---------------------------------------------------------------------------
# 인라인 표기: <b>굵게</b> <u>밑줄</u> <i>기울임</i> (중첩 가능), 줄바꿈은 \n
# ---------------------------------------------------------------------------
_TAG = re.compile(r'</?(b|u|i)>')


def parse_runs(text: str) -> list[tuple[str, bool, bool, bool]]:
    """'다음 중 <u><b>않은</b></u> 것은?' → [(text, bold, underline, italic), ...]"""
    runs: list[tuple[str, bool, bool, bool]] = []
    state = {'b': 0, 'u': 0, 'i': 0}
    pos = 0
    for m in _TAG.finditer(text):
        if m.start() > pos:
            runs.append((text[pos:m.start()], state['b'] > 0, state['u'] > 0, state['i'] > 0))
        tag = m.group(1)
        state[tag] += -1 if m.group(0).startswith('</') else 1
        state[tag] = max(state[tag], 0)
        pos = m.end()
    if pos < len(text):
        runs.append((text[pos:], state['b'] > 0, state['u'] > 0, state['i'] > 0))
    return [r for r in runs if r[0]]


def plain(text: str) -> str:
    return _TAG.sub('', text)


def choice_layout(choices: list[str]) -> int:
    """선택지 5개의 한 줄 배치 개수: 짧으면 5, 중간이면 2, 길면 1."""
    longest = max(len(plain(c)) for c in choices)
    if longest <= 9:
        return 5
    if longest <= 24:
        return 2
    return 1


def png_size(data: bytes) -> tuple[int, int]:
    if data[:8] != b'\x89PNG\r\n\x1a\n':
        raise ValueError('PNG 그림만 지원합니다')
    w, h = struct.unpack('>II', data[16:24])
    return w, h


# ---------------------------------------------------------------------------
# 설정
# ---------------------------------------------------------------------------
@dataclass
class Config:
    title1: str                     # '2026학년도 2학기 2회 정기시험 대비'
    title2: str                     # '공통영어2 변형문제 [1회]'
    subject: str = ''               # 과목명 칸
    grade: str = ''                 # 대상 학년 칸
    round_label: str = ''           # 회차 칸
    footer: str = ''                # 쪽 하단 문구(뒤에 '전체 N쪽 가운데 n쪽'이 붙는다)
    total_items: int = 0            # 안내 상자의 '선택형 N문항'
    total_score: str = '100'
    logo_png: str | None = None     # 1쪽 오른쪽 위 로고(PNG)
    font_size: float = 10.0         # 본문 글자 크기(pt)
    passage_line: int = 170         # 지문 줄 간격(%)
    question_gap: float = 1.5       # 문항 사이 빈 줄(줄 수)
    # 학교 형식 선택(기본값은 처음 만든 고등학교 형식)
    page_header: str = ''           # 쪽마다 맨 위 가운데 굵은 시험명 줄(머리말). 비우면 없음
    footer_style: str = 'total'     # 'total' = '문구 전체 N쪽 가운데 n쪽' / 'page_of' = '[ 현재쪽 n / 총쪽수 N ]'
    first_block: str = 'head_table' # 'head_table' = 머리 표+안내 상자 / 'name_line' = 왼쪽 로고 + 오른쪽 반·번호·이름 줄
    name_line: str = ''             # first_block='name_line' 일 때 오른쪽 글('2학년 (  )반 (  )번  이름 (      )')
    logo_width_mm: float = 30.0     # first_block='name_line' 일 때 로고 너비(mm)
    column_line: str = 'dash'       # 가운데 단 구분선: 'dash'(점선) / 'solid'(실선)

    @staticmethod
    def load(d: dict[str, Any]) -> 'Config':
        return Config(**{k: v for k, v in d.items() if k in Config.__dataclass_fields__})


# ---------------------------------------------------------------------------
# HWPML 쓰기
# ---------------------------------------------------------------------------
FONTS = ['바탕', '돋움', 'Times New Roman']
K_B, K_D, L_T = 0, 1, 2


class Writer:
    PAGE_W, PAGE_H = 59528, 84186
    ML = MR = int(14 * MM)
    MT = int(13 * MM)
    MB = int(12 * MM)
    MF = int(8 * MM)
    GAP = int(8 * MM)

    def __init__(self, cfg: Config, base_dir: Path):
        self.cfg = cfg
        self.base = base_dir
        # 머리말 줄이 있으면 위 여백을 머리말(시험명 줄) 자리와 본문 자리로 나눈다
        self.MH = int(9 * MM) if cfg.page_header else 0
        self.MT = int(9 * MM) if cfg.page_header else self.MT
        self.text_w = self.PAGE_W - self.ML - self.MR
        self.col_w = (self.text_w - self.GAP) // 2
        self.sz = int(cfg.font_size * 100)
        self.cs_list: list[tuple] = []
        self.ps_list: list[tuple] = []
        self.bins: list[bytes] = []
        self.inst = 5000
        self.cs()
        self.ps()
        tw = self.col_w - 250
        # 한글의 탭 위치 값은 화면 길이의 절반 단위로 들어간다(한글 2007에서 확인)
        self.tabdefs = [
            [(tw * k // 10, 'Left', 'None') for k in range(1, 5)],   # 1: 한 줄 5개
            [(tw // 4, 'Left', 'None')],                             # 2: 한 줄 2개
            [((self.col_w - 300) // 2, 'Right', 'Solid')],          # 3: 서술형 답 줄(단 끝까지 밑줄)
            [((self.col_w - 900) // 2, 'Right', 'Solid')],          # 4: 서술형 답 줄(끝에 . ? 를 둘 자리)
        ]

    # -- registries --------------------------------------------------------
    def cs(self, size=None, kf=K_B, lf=L_T, b=False, u=False, i=False) -> int:
        key = (size or self.sz, kf, lf, bool(b), bool(u), bool(i))
        if key not in self.cs_list:
            self.cs_list.append(key)
        return self.cs_list.index(key)

    def ps(self, align='Justify', ls=160, left=0, indent=0, prev=0, nxt=0, keep=False,
           border=False, right=0, tab=0, protect=None) -> int:
        if protect is None:
            protect = keep or not border
        key = (align, ls, left, indent, prev, nxt, keep, border, right, tab, protect)
        if key not in self.ps_list:
            self.ps_list.append(key)
        return self.ps_list.index(key)

    def iid(self) -> int:
        self.inst += 1
        return self.inst

    # -- primitives ----------------------------------------------------------
    def text(self, s: str, c: int) -> str:
        parts = s.replace('\t', ' ').split('\n')
        out = '<TEXT CharShape="%d">' % c
        for k, p in enumerate(parts):
            if k:
                out += '<LINEBREAK/>'
            if p:
                out += '<CHAR>%s</CHAR>' % escape(p)
        return out + '</TEXT>'

    def runs(self, markup: str, kf=K_B, lf=L_T, size=None) -> str:
        return ''.join(self.text(t, self.cs(size, kf, lf, b, u, i)) for t, b, u, i in parse_runs(markup))

    def para(self, inner: str, p: int, colbreak=False) -> str:
        return '<P ColumnBreak="%s" InstId="%d" PageBreak="false" ParaShape="%d" Style="0">%s</P>' % (
            'true' if colbreak else 'false', self.iid(), p, inner or '<TEXT CharShape="0"/>')

    def blank(self, pt: float, keep=False) -> str:
        return self.para(self.text('', self.cs(int(pt * 100))), self.ps('Left', 100, keep=keep))

    def cell(self, row, col, w, h, paras, bf=1, colspan=1, rowspan=1, m=(0, 0, 0, 0)) -> str:
        l, r, t, b = m
        return ('<CELL BorderFill="%d" ColAddr="%d" ColSpan="%d" Dirty="false" Editable="false" HasMargin="true" '
                'Header="false" Height="%d" Protect="false" RowAddr="%d" RowSpan="%d" Width="%d">'
                '<CELLMARGIN Bottom="%d" Left="%d" Right="%d" Top="%d"/><PARALIST LineWrap="Break" LinkListID="0" '
                'LinkListIDNext="0" TextDirection="0" VertAlign="Center">%s</PARALIST></CELL>') % (
            bf, col, colspan, h, row, rowspan, w, b, l, r, t, ''.join(paras))

    def table(self, rows: list[str], ncol: int, w: int, h: int, bf=1, om=(0, 0, 0, 0)) -> str:
        l, r, t, b = om
        return ('<TEXT CharShape="0"><TABLE BorderFill="%d" CellSpacing="0" ColCount="%d" PageBreak="Cell" '
                'RepeatHeader="false" RowCount="%d"><SHAPEOBJECT InstId="%d" Lock="false" NumberingType="Table" '
                'ZOrder="0"><SIZE Height="%d" HeightRelTo="Absolute" Protect="false" Width="%d" WidthRelTo="Absolute"/>'
                '<POSITION AffectLSpacing="false" AllowOverlap="false" FlowWithText="true" HoldAnchorAndSO="false" '
                'HorzAlign="Left" HorzOffset="0" HorzRelTo="Column" TreatAsChar="true" VertAlign="Top" VertOffset="0" '
                'VertRelTo="Para"/><OUTSIDEMARGIN Bottom="%d" Left="%d" Right="%d" Top="%d"/></SHAPEOBJECT>'
                '<INSIDEMARGIN Bottom="0" Left="0" Right="0" Top="0"/>%s</TABLE><CHAR/></TEXT>') % (
            bf, ncol, len(rows), self.iid(), h, w, b, l, r, t, ''.join('<ROW>%s</ROW>' % x for x in rows))

    def picture(self, png: bytes, w: int) -> str:
        pw, ph = png_size(png)
        h = int(w * ph / pw)
        self.bins.append(png)
        item = len(self.bins)
        return ('<TEXT CharShape="0"><PICTURE Reverse="false"><SHAPEOBJECT InstId="%d" Lock="false" NumberingType="Figure" '
                'ZOrder="1"><SIZE Height="%d" HeightRelTo="Absolute" Protect="false" Width="%d" WidthRelTo="Absolute"/>'
                '<POSITION AffectLSpacing="false" AllowOverlap="false" FlowWithText="true" HoldAnchorAndSO="false" '
                'HorzAlign="Left" HorzOffset="0" HorzRelTo="Column" TreatAsChar="true" VertAlign="Top" VertOffset="0" '
                'VertRelTo="Para"/><OUTSIDEMARGIN Bottom="0" Left="0" Right="0" Top="0"/></SHAPEOBJECT>'
                '<SHAPECOMPONENT GroupLevel="0" HorzFlip="false" InstID="%d" OriHeight="%d" OriWidth="%d" VertFlip="false" '
                'XPos="0" YPos="0"><ROTATIONINFO Angle="0" CenterX="%d" CenterY="%d"/><RENDERINGINFO>'
                '<TRANSMATRIX E1="1.00000" E2="0.00000" E3="0.00000" E4="0.00000" E5="1.00000" E6="0.00000"/>'
                '<SCAMATRIX E1="1.00000" E2="0.00000" E3="0.00000" E4="0.00000" E5="1.00000" E6="0.00000"/>'
                '<ROTMATRIX E1="1.00000" E2="0.00000" E3="0.00000" E4="0.00000" E5="1.00000" E6="0.00000"/>'
                '</RENDERINGINFO></SHAPECOMPONENT><IMAGERECT X0="0" X1="%d" X2="%d" X3="0" Y0="0" Y1="0" Y2="%d" Y3="%d"/>'
                '<IMAGECLIP Bottom="%d" Left="0" Right="%d" Top="0"/><INSIDEMARGIN Bottom="0" Left="0" Right="0" Top="0"/>'
                '<IMAGE Alpha="0" BinItem="%d" Bright="0" Contrast="0" Effect="RealPic"/></PICTURE><CHAR/></TEXT>') % (
            self.iid(), h, w, 188069380 + self.iid(), h, w, w // 2, h // 2, w, w, h, h, ph * 75, pw * 75, item)

    # -- 조판 단위 -------------------------------------------------------------
    def gap_before_item(self, lines: float | None = None) -> str:
        """문항·지시문 앞 빈 줄(기출: 약 한 줄 반). 항목에 'gap'(줄 수)을 주면 그 값으로 바꾼다(빈 단 채우기용)."""
        g = self.cfg.question_gap if lines is None else lines
        return self.para(self.text('', self.cs()), self.ps('Left', max(int(100 * g), 1)))

    def stem(self, q: dict) -> str:
        s = '%d. %s' % (q['no'], q['stem'])
        if q.get('points'):
            s += ' [%s점]' % q['points']
        if q.get('source'):
            s += ' %s' % q['source']
        num = '%d. ' % q['no']
        body = s[len(num):]
        inner = self.text(num, self.cs(None, K_D, L_T, True)) + self.runs(body, K_D, L_T)
        return self.para(inner, self.ps('Justify', 155, 0, -1300, 0, 0, keep=True))

    def box(self, paras: list[str], keep: bool, indent_first=True) -> str:
        """얇은 선 지문 상자(문단 테두리). keep=True 면 상자를 쪼개지 않는다."""
        out = [self.blank(4, keep)]
        for p in paras:
            if isinstance(p, dict) and 'image' in p:
                png = (self.base / p['image']).read_bytes()
                out.append(self.para(self.picture(png, self.col_w - 2000),
                                     self.ps('Center', 100, 700, 0, 0, 0, keep, True, 700)))
                continue
            if plain(p).strip() == '<조건>':
                out.append(self.para(self.runs(p.strip()), self.ps('Center', self.cfg.passage_line, 700, 0, 0, 0, keep, True, 700)))
                continue
            if plain(p).lstrip()[:1] in '○◦·•':   # 조건 항목: 둘째 줄을 글머리 뒤에 맞춘다
                out.append(self.para(self.runs(p.strip()),
                                     self.ps('Justify', self.cfg.passage_line, 1700, -1000, 0, 0, keep, True, 700)))
                continue
            ind = 1000 if indent_first and len(plain(p)) > 120 and not re.match(r'^\s*(\(|[A-Z][a-z]+:)', plain(p)) else 0
            out.append(self.para(self.runs(p.lstrip() if ind else p),
                                 self.ps('Justify', self.cfg.passage_line, 700, ind, 0, 0, keep, True, 700)))
        out.append(self.blank(4, keep))
        return ''.join(out)

    def choices(self, ch: list[str], keep_last=False) -> str:
        """선택지 5개: 길이에 따라 5개/2개/1개씩 한 줄."""
        n = choice_layout(ch)
        marks = '①②③④⑤'
        items = [c if c[:1] in marks else '%s %s' % (marks[k], c) for k, c in enumerate(ch)]
        out = [self.blank(self.cfg.font_size * 0.5, True)]   # 발문과 선택지 사이 반 줄
        if n == 1:
            for k, c in enumerate(items):
                out.append(self.para(self.runs(c), self.ps('Left', 160, 600, -1100, 0, 60, keep=k < 4 or keep_last)))
            return ''.join(out)
        rows = [items[i:i + n] for i in range(0, 5, n)]
        tab_id = 1 if n == 5 else 2
        for r, row in enumerate(rows):
            inner = ''
            for k, c in enumerate(row):
                if k:
                    inner += '<TEXT CharShape="%d"><CHAR><TAB/></CHAR></TEXT>' % self.cs()
                inner += self.runs(c)
            out.append(self.para(inner, self.ps('Left', 160, 250, 0, 0, 0, keep=r < len(rows) - 1 or keep_last, tab=tab_id)))
        return ''.join(out)

    def choice_table(self, t: dict) -> str:
        """(A)(B) 짝 선택지 등: header + rows 를 테두리 없는 표로."""
        rows_data = ([t['header']] if t.get('header') else []) + t['rows']
        ncol = max(len(r) for r in rows_data)
        w = self.col_w - 600
        cw = w // ncol
        rows = []
        for ri, r in enumerate(rows_data):
            cells = ''
            for ci in range(ncol):
                val = r[ci] if ci < len(r) else ''
                al = 'Left' if (len(plain(val)) > 16 or val[:1] in '①②③④⑤') else 'Center'
                cells += self.cell(ri, ci, cw if ci < ncol - 1 else w - cw * (ncol - 1), 1000,
                                   [self.para(self.runs(val), self.ps(al, 140))], m=(100, 100, 30, 30))
            rows.append(cells)
        return (self.blank(self.cfg.font_size * 0.5, True) +
                self.para(self.table(rows, ncol, w, 1000 * len(rows), om=(0, 0, 40, 40)), self.ps('Left', 100, 300)))

    def question(self, q: dict) -> str:
        """발문 → (그림) → (주어진 문장) → (지문) → (요약문 ↓) → 선택지. 전부 한 단에 묶는다."""
        out = [self.gap_before_item(q.get('gap')), self.stem(q)]
        if q.get('image'):
            png = (self.base / q['image']).read_bytes()
            out.append(self.para(self.picture(png, self.col_w - 300), self.ps('Center', 100, 0, 0, 100, 100, keep=True)))
        if q.get('given'):
            out.append(self.box([q['given']], keep=True, indent_first=False))
        if q.get('passage'):
            out.append(self.box(q['passage'], keep=True))
        if q.get('summary'):
            arrow = self.para(self.text('↓', self.cs(self.sz + 100, K_B, L_T, True)),
                              self.ps('Center', 120, 0, 0, 60, 60, keep=True))
            if q.get('passage'):
                out.append(self.box(q['summary'], keep=True, indent_first=False))
                out.append(arrow)
            else:   # 공통 지문 뒤 요약문: 발문 → ↓ → 요약문 상자 → 선택지 (기출 모양)
                out.append(arrow)
                out.append(self.box(q['summary'], keep=True, indent_first=False))
        if isinstance(q.get('choices'), list):
            out.append(self.choices(q['choices']))
        elif isinstance(q.get('choices'), dict):
            out.append(self.choice_table(q['choices']))
        return ''.join(out)

    def group(self, g: dict) -> str:
        """[2-4] 지시문 + 공통 지문(단을 넘어가도 됨) + 문항들."""
        label = g['label']
        out = [self.gap_before_item(g.get('gap')),
               self.para(self.text(label + ' ', self.cs(None, K_D, L_T, True)) + self.runs(g['text'], K_D, L_T),
                         self.ps('Justify', 155, 0, 0, 0, 250, keep=True))]
        out.append(self.box(g['passage'], keep=False))
        for q in g['questions']:
            out.append(self.essay(q) if q.get('type') == 'essay' else self.question(q))
        return ''.join(out)

    def answer_line(self, line: str, keep: bool) -> str:
        """서술형 답 줄: '(1) My uncle told us ____ .' → 앞 글 + 단 끝까지 밑줄(탭) + 끝 문장부호.
        밑줄을 글자(____)로 쓰지 않으므로 줄이 넘어가 글과 밑줄이 떨어지는 일이 없다."""
        m = re.match(r'^(.*?)_{3,}\s*(.*)$', line.strip(), re.S)
        if not m:
            return self.para(self.runs(line), self.ps('Left', 160, 300, 0, 300, 0, keep=keep))
        head, tail = m.group(1), m.group(2).strip()
        inner = (self.runs(head) if head else '') + '<TEXT CharShape="%d"><CHAR><TAB/></CHAR></TEXT>' % self.cs()
        if tail:
            inner += self.runs(' ' + tail)
        return self.para(inner, self.ps('Left', 160, 300, 0, 500, 0, keep=keep, tab=4 if tail else 3))

    def essay(self, e: dict) -> str:
        """서술형: 【서술형N】 발문 [점수] → 상자들(질문·주어진 문장·<조건>) → 답 줄. 한 단에 묶는다."""
        stem = e['stem'] + (' [%s]' % e['points'] if e.get('points') else '')
        out = [self.gap_before_item(e.get('gap')),
               self.para(self.text(e['label'] + ' ', self.cs(None, K_D, L_T, True)) + self.runs(stem, K_D, L_T),
                         self.ps('Justify', 155, 0, 0, 0, 0, keep=True))]
        for b in e.get('boxes', []):
            out.append(self.box(b, keep=True, indent_first=False))
        lines = e.get('lines', [])
        for k, ln in enumerate(lines):
            out.append(self.answer_line(ln, keep=k < len(lines) - 1))
        return ''.join(out)

    # -- 머리·꼬리 -----------------------------------------------------------
    def name_block(self) -> str:
        """1쪽 맨 위: 왼쪽 로고, 오른쪽 '2학년 (  )반 (  )번  이름 (   )' (테두리 없는 표 한 줄)."""
        c = self.cfg
        lw = int(c.logo_width_mm * MM) + 600
        rw = self.text_w - lw
        left = [self.para(self.text('', self.cs()), self.ps('Left', 100))]
        h = 3200
        if c.logo_png:
            png = (self.base / c.logo_png).read_bytes()
            pw, ph = png_size(png)
            h = max(h, int((lw - 600) * ph / pw) + 400)
            left = [self.para(self.picture(png, lw - 600), self.ps('Left', 100))]
        right = [self.para(self.text(c.name_line, self.cs(None, K_D, K_D, True)), self.ps('Right', 130))]
        row = (self.cell(0, 0, lw, h, left, bf=1, m=(0, 0, 100, 100)) +
               self.cell(0, 1, rw, h, right, bf=1, m=(0, 200, 100, 100)))
        return self.table([row], 2, self.text_w, h, bf=1, om=(0, 0, 0, 0))

    def page_header(self) -> str:
        inner = self.runs(self.cfg.page_header, K_D, K_D, 1050)
        inner = inner.replace('CharShape="%d"' % self.cs(1050, K_D, K_D), 'CharShape="%d"' % self.cs(1050, K_D, K_D, True))
        return ('<HEADER ApplyPageType="Both"><PARALIST HasNumRef="false" HasTextRef="false" LineWrap="Break" '
                'LinkListID="0" LinkListIDNext="0" TextDirection="0" TextHeight="%d" TextWidth="%d" VertAlign="Bottom">'
                '%s</PARALIST></HEADER>') % (self.MH, self.text_w, self.para(inner, self.ps('Center', 100)))

    def header_table(self) -> str:
        c = self.cfg
        hb = lambda t, sz=1000, b=False: self.para(self.text(t, self.cs(sz, K_D, K_D, b)), self.ps('Center', 130))
        LW = 27700
        RW = self.text_w - LW
        c1, c2, c3, c4 = 1800, 4200, 7600, 4600
        c5 = LW - c1 - c2 - c3 - c4
        right = [hb('')]
        if c.logo_png:
            right = [self.para(self.picture((self.base / c.logo_png).read_bytes(), 13000), self.ps('Center', 130))]
        rows = [
            self.cell(0, 0, LW, 4300, [hb(c.title1, 1400, True), hb(c.title2, 1300, True)], bf=2, colspan=5,
                      m=(283, 283, 283, 283)) +
            self.cell(0, 5, RW, 7700, right, bf=2, rowspan=3, m=(283, 283, 200, 200)),
            self.cell(1, 0, c1, 3400, [hb('과'), hb('목')], bf=2, rowspan=2) +
            self.cell(1, 1, c2, 1700, [hb('과목명')], bf=2) + self.cell(1, 2, c3, 1700, [hb(c.subject)], bf=2) +
            self.cell(1, 3, c4, 3400, [hb('대상'), hb('학년')], bf=2, rowspan=2) +
            self.cell(1, 4, c5, 3400, [hb(c.grade)], bf=2, rowspan=2),
            self.cell(2, 1, c2, 1700, [hb('회차')], bf=2) + self.cell(2, 2, c3, 1700, [hb(c.round_label)], bf=2),
        ]
        return self.table(rows, 6, self.text_w, 7700, bf=2)

    def instruction_box(self) -> str:
        c = self.cfg
        pr = lambda t, b=False: self.para(self.text(t, self.cs(None, K_D, L_T, b)), self.ps('Left', 150))
        paras = [self.para(self.text('다음 물음에 알맞은 답의 번호를 답안카드에 컴퓨터용 사인펜으로 정확히 표시하시오.',
                                     self.cs(None, K_D, L_T, True)), self.ps('Justify', 150)),
                 pr('□ 전체 : 선택형 %d문항(%s점)' % (c.total_items, c.total_score)),
                 pr('■ 총점 : %s점 만점' % c.total_score)]
        rows = [self.cell(0, 0, self.col_w, 4000, paras, bf=2, m=(340, 340, 283, 283))]
        star = self.para(self.text('※ 1~%d번 문항은 선택형 문제입니다. 제시된 자료를 읽고 물음에 답하시오.' % c.total_items,
                                   self.cs(None, K_D, L_T, True)), self.ps('Justify', 150, 0, 0, 100, 100))
        return self.para(self.table(rows, 1, self.col_w, 4000, bf=2, om=(0, 0, 0, 200)), self.ps('Left', 100)) + star

    def footer(self) -> str:
        c9 = self.cs(900, K_D, K_D, True)
        num = lambda kind: ('<TEXT CharShape="%d"><AUTONUM Number="1" NumberType="%s"><AUTONUMFORMAT Superscript="false" '
                            'Type="Digit"/></AUTONUM></TEXT>') % (c9, kind)
        if self.cfg.footer_style == 'page_of':
            c9 = self.cs(1000, K_D, K_D, True)
            inner = (self.text('[ 현재쪽 ', c9) + num('Page').replace('CharShape="%d"' % self.cs(900, K_D, K_D, True),
                                                                  'CharShape="%d"' % c9) +
                     self.text(' / 총쪽수 ', c9) +
                     num('TotalPage').replace('CharShape="%d"' % self.cs(900, K_D, K_D, True), 'CharShape="%d"' % c9) +
                     self.text(' ]', c9))
        else:
            inner = (self.text('%s  전체 ' % self.cfg.footer, c9) + num('TotalPage') + self.text('쪽 가운데 ', c9) +
                     num('Page') + self.text('쪽', c9))
        return ('<FOOTER ApplyPageType="Both"><PARALIST HasNumRef="false" HasTextRef="false" LineWrap="Break" '
                'LinkListID="0" LinkListIDNext="0" TextDirection="0" TextHeight="%d" TextWidth="%d" VertAlign="Bottom">'
                '%s</PARALIST></FOOTER>') % (self.MF, self.text_w, self.para(inner, self.ps('Center', 100)))

    def secdef(self) -> str:
        pbf = ''.join(('<PAGEBORDERFILL BorferFill="3" FillArea="Paper" FooterInside="false" HeaderInside="false" '
                       'TextBorder="true" Type="%s"><PAGEOFFSET Bottom="567" Left="567" Right="567" Top="567"/>'
                       '</PAGEBORDERFILL>') % t for t in ('Both', 'Even', 'Odd'))
        return ('<SECDEF CharGrid="0" FirstBorder="false" FirstFill="false" LineGrid="0" OutlineShape="1" SpaceColumns="%d" '
                'TabStop="8000" TextDirection="0" TextVerticalWidthHead="0"><STARTNUMBER Equation="0" Figure="0" Page="0" '
                'PageStartsOn="Both" Table="0"/><HIDE Border="false" EmptyLine="false" Fill="false" Footer="false" '
                'Header="false" MasterPage="false" PageNumPos="false"/><PAGEDEF GutterType="LeftOnly" Height="%d" '
                'Landscape="0" Width="%d"><PAGEMARGIN Bottom="%d" Footer="%d" Gutter="0" Header="%d" Left="%d" Right="%d" '
                'Top="%d"/></PAGEDEF>%s</SECDEF>') % (self.GAP, self.PAGE_H, self.PAGE_W, self.MB, self.MF, self.MH, self.ML,
                                                    self.MR, self.MT, pbf)

    # -- head ------------------------------------------------------------
    def head(self) -> str:
        langs = ['Hangul', 'Latin', 'Hanja', 'Japanese', 'Other', 'Symbol', 'User']
        ff = ''.join('<FONTFACE Count="%d" Lang="%s">%s</FONTFACE>' % (
            len(FONTS), lg, ''.join('<FONT Id="%d" Name="%s" Type="ttf"/>' % (k, f) for k, f in enumerate(FONTS)))
            for lg in langs)
        one = lambda v: ' '.join('%s="%s"' % (x, v) for x in langs)
        css = ''
        for k, (size, kf, lf, b, u, it) in enumerate(self.cs_list):
            fid = 'Hangul="{k}" Hanja="{k}" Japanese="{k}" Latin="{l}" Other="{l}" Symbol="{k}" User="{k}"'.format(k=kf, l=lf)
            css += ('<CHARSHAPE BorderFillId="1" Height="%d" Id="%d" ShadeColor="4294967295" SymMark="0" TextColor="0" '
                    'UseFontSpace="false" UseKerning="false"><FONTID %s/><RATIO %s/><CHARSPACING %s/><RELSIZE %s/>'
                    '<CHAROFFSET %s/>%s%s%s</CHARSHAPE>') % (
                size, k, fid, one(100), one(-3 if kf != L_T else 0), one(100), one(0),
                '<ITALIC/>' if it else '', '<BOLD/>' if b else '',
                '<UNDERLINE Color="0" Shape="Solid" Type="Bottom"/>' if u else '')
        pss = ''
        for k, (al, ls, left, ind, prev, nxt, keep, border, right, tab, protect) in enumerate(self.ps_list):
            pss += ('<PARASHAPE Align="%s" BreakLatinWord="KeepWord" BreakNonLatinWord="true" Condense="0" '
                    'FontLineHeight="false" HeadingType="None" Id="%d" KeepLines="%s" KeepWithNext="%s" Level="0" '
                    'LineWrap="Break" PageBreakBefore="false" SnapToGrid="false" TabDef="%d" VerAlign="Baseline" '
                    'WidowOrphan="false"><PARAMARGIN Indent="%d" Left="%d" LineSpacing="%d" LineSpacingType="Percent" '
                    'Next="%d" Prev="%d" Right="%d"/>%s</PARASHAPE>') % (
                al, k, 'true' if protect else 'false', 'true' if keep else 'false', tab, ind, left, ls, nxt, prev, right,
                '<PARABORDER BorderFill="2" Connect="true" IgnoreMargin="false" OffsetBottom="340" OffsetLeft="480" '
                'OffsetRight="480" OffsetTop="340"/>' if border else
                '<PARABORDER BorderFill="1" Connect="false" IgnoreMargin="false"/>')
        bf = ''.join(
            ('<BORDERFILL BackSlash="0" BreakCellSeparateLine="0" CounterBackSlash="0" CounterSlash="0" CrookedSlash="0" '
             'Id="%d" Shadow="false" Slash="0" ThreeD="false">%s<DIAGONAL Type="Solid" Width="0.1mm"/></BORDERFILL>') % (
                i, ''.join('<%s Type="%s" Width="%s"/>' % (s, t, w) for s in
                           ('LEFTBORDER', 'RIGHTBORDER', 'TOPBORDER', 'BOTTOMBORDER')))
            for i, t, w in ((1, 'None', '0.1mm'), (2, 'Solid', '0.12mm'), (3, 'Solid', '0.4mm')))
        tabs = '<TABDEF AutoTabLeft="false" AutoTabRight="false" Id="0"/>' + ''.join(
            '<TABDEF AutoTabLeft="false" AutoTabRight="false" Id="%d">%s</TABDEF>' % (
                k + 1, ''.join('<TABITEM Leader="%s" Pos="%d" Type="%s"/>' % (ld, p, ty) for p, ty, ld in pos))
            for k, pos in enumerate(self.tabdefs))
        bins = ''.join('<BINITEM BinData="%d" Format="png" Type="Embedding"/>' % (k + 1) for k in range(len(self.bins)))
        return ('<HEAD SecCnt="1"><DOCSUMMARY><AUTHOR>F2R</AUTHOR></DOCSUMMARY><DOCSETTING><BEGINNUMBER Endnote="1" '
                'Equation="1" Footnote="1" Page="1" Picture="1" Table="1"/><CARETPOS List="0" Para="0" Pos="0"/></DOCSETTING>'
                '<MAPPINGTABLE><BINDATALIST Count="%d">%s</BINDATALIST><FACENAMELIST>%s</FACENAMELIST>'
                '<BORDERFILLLIST Count="3">%s</BORDERFILLLIST><CHARSHAPELIST Count="%d">%s</CHARSHAPELIST>'
                '<TABDEFLIST Count="%d">%s</TABDEFLIST><PARASHAPELIST Count="%d">%s</PARASHAPELIST>'
                '<STYLELIST Count="1"><STYLE CharShape="0" EngName="Normal" Id="0" LangId="1042" LockForm="0" Name="바탕글" '
                'NextStyle="0" ParaShape="0" Type="Para"/></STYLELIST></MAPPINGTABLE></HEAD>') % (
            len(self.bins), bins, ff, bf, len(self.cs_list), css, len(self.tabdefs) + 1, tabs, len(self.ps_list), pss)

    # -- 전체 -------------------------------------------------------------
    def build(self, items: list[dict]) -> str:
        name_line = self.cfg.first_block == 'name_line'
        heads = (self.page_header() if self.cfg.page_header else '') + self.footer()
        first = self.para('<TEXT CharShape="0">%s<COLDEF Count="1" Layout="Left" SameGap="%d" SameSize="true" '
                          'Type="Newspaper"/>%s</TEXT>' % (self.secdef(), self.GAP, heads) +
                          (self.name_block() if name_line else self.header_table()),
                          self.ps('Left', 100, 0, 0, 0, 120 if name_line else 250))
        line_type = 1 if self.cfg.column_line == 'solid' else 2
        col2 = self.para('<TEXT CharShape="%d"><COLDEF Count="2" Layout="Left" SameGap="%d" SameSize="true" '
                         'Type="Newspaper"><COLUMNLINE Type="%d" Width="1"/></COLDEF><CHAR/></TEXT>' % (
                             self.cs(200), self.GAP, line_type), self.ps('Left', 100))
        body = [first, col2] + ([] if name_line else [self.instruction_box()])
        for it in items:
            kind = it.get('type')
            if kind == 'note':   # 끝맺음 문구 등 가운데 한 줄
                body.append(self.gap_before_item() + self.para(self.runs(it['text'], K_D, L_T), self.ps('Center', 160)))
                continue
            body.append(self.group(it) if kind == 'group' else self.essay(it) if kind == 'essay' else self.question(it))
        head = self.head()   # 본문을 다 만든 뒤 (글자·문단 모양 목록 확정)
        store = ''.join('<BINDATA Encoding="Base64" Id="%d" Size="%d">%s</BINDATA>' % (
            k + 1, len(b), base64.encodebytes(b).decode().strip()) for k, b in enumerate(self.bins))
        return ('﻿<?xml version="1.0" encoding="UTF-8" standalone="no" ?><HWPML Style="embed" SubVersion="7.0.0.0" '
                'Version="2.7">%s<BODY><SECTION Id="0">%s</SECTION></BODY><TAIL><BINDATASTORAGE>%s</BINDATASTORAGE>'
                '</TAIL></HWPML>') % (head, ''.join(body), store)


def typeset(config: dict, items: list[dict], base_dir: Path = Path('.')) -> str:
    return Writer(Config.load(config), base_dir).build(items)


def main(argv: list[str]) -> int:
    if len(argv) != 4:
        print(__doc__)
        return 2
    cfg_path, units_path, out_path = map(Path, argv[1:])
    cfg = json.loads(cfg_path.read_text(encoding='utf-8'))
    units = json.loads(units_path.read_text(encoding='utf-8'))
    items = units['items'] if isinstance(units, dict) else units
    Path(out_path).write_text(typeset(cfg, items, units_path.parent), encoding='utf-8')
    print('written', out_path)
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv))
