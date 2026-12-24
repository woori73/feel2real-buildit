"""학교 프리셋: 받은 기출에서 확인한 출제 방식과 시험지 모양. 검사하고, 만든 문제지와 기출의 다른 점을 찾는다."""
import re
from dataclasses import dataclass, fields

CHOICES = {
    "head": ("basic", "score"),
    "line": ("solid", "dot", "none"),
    "stem": ("gothic", "serif"),
    "points": ("inline", "right"),
    "frame": ("paper", "text", "none"),
    "gap": ("spread", "pack"),
    "pageForm": ("basic", "grade"),
}


@dataclass(frozen=True)
class Look:
    """시험지 모양(profile.layout). 적지 않은 칸은 F2R 기본 모양이다."""
    head: str = "basic"  # score: 학년·과목·문항유형·문항번호·배점·총점 표
    title: str = ""  # 머리 표 첫 줄(score)
    grade: str = ""  # 학년 숫자
    frame: str = "paper"  # 테두리. text: 본문을 바짝 감쌈
    line: str = "solid"  # 두 단 사이 줄
    stem: str = "gothic"  # 발문 글꼴
    stemBold: bool = False
    points: str = "inline"  # right: 배점이 다음 줄로 넘어가면 오른쪽 끝에
    pointsForm: str = "[{}]"
    written: str = "[서답형 {}]"
    box: str = "< {} >"  # 보기·조건 상자 제목
    size: float = 0  # 본문 글자 크기(pt). 0이면 쪽 수에 맞춰 저절로
    ratio: int = 100  # 글자 폭(장평 %)
    side: float = 14.0  # 종이 끝에서 본문까지 좌우 여백(mm)
    top: float = 24.0
    bottom: float = 25.0
    columnGap: float = 8.0  # 두 단 사이(mm)
    spacing: int = 165  # 지문 줄 간격(%)
    optionGap: bool = False  # 지문·상자와 선택지 사이 한 줄
    gap: str = "spread"  # 문항 사이: 단에 꽉 차게 벌림 / 붙임
    split: bool = False  # 긴 지문이 다음 단으로 이어져도 됨(보기·선택지는 함께 옮김)
    stemFirst: bool = False  # 문항이 하나 딸린 지문은 발문 → 지문 → 선택지 차례
    next: str = ""  # 쪽 끝 안내(「다음 면에 계속」)
    header: bool = True  # 둘째 쪽부터 머리글
    pageForm: str = "basic"  # grade: ( 2 )학년 ( 영어Ⅰ ) ( 12쪽 중 1쪽 )


RANGE = {"spacing": (120, 200), "ratio": (80, 110), "side": (7, 30), "top": (12, 40), "bottom": (15, 40), "columnGap": (3, 15)}
KINDS = {f.name: type(f.default) for f in fields(Look)}


def look(profile):
    return Look(**(profile or {}).get("layout", {}))


def check(profile):
    """잘못 적은 칸을 모두 알려 준다. 빈 목록이면 통과."""
    out = [f"{k} 칸이 필요함" for k in ("school", "patterns") if not profile.get(k)]
    ids = [p.get("id") for p in profile.get("patterns", [])]
    out += [f"출제 방식 {n}번째에 id·name·evidence가 필요함" for n, p in enumerate(profile.get("patterns", []), 1)
            if not all(p.get(k) for k in ("id", "name", "evidence"))]
    out += [f"출제 방식 「{i}」이 두 번 나옴" for i in dict.fromkeys(ids) if i and ids.count(i) > 1]
    out += [f"rules는 문장 목록이어야 함"] if not isinstance(profile.get("rules", []), list) else []
    out += check_layout(profile.get("layout", {}))
    spec = profile.get("spec", {})
    for k, v in spec.items():
        if k in ("picked", "written", "pages") and not (type(v) is int and v >= 0):
            out.append(f"spec.{k}: 0 이상의 정수")
        elif k in ("pickedPoints", "writtenPoints") and not (isinstance(v, (int, float)) and v >= 0):
            out.append(f"spec.{k}: 0 이상의 수")
        elif k in ("point", "words") and not (isinstance(v, list) and len(v) == 2 and all(isinstance(x, (int, float)) for x in v) and v[0] <= v[1]):
            out.append(f"spec.{k}: [가장 작은 값, 가장 큰 값]")
        elif k not in ("picked", "written", "pages", "pickedPoints", "writtenPoints", "point", "words"):
            out.append(f"spec에 없는 칸 「{k}」")
    return out


def check_layout(layout):
    out = []
    for k, v in layout.items():
        if k not in KINDS:
            out.append(f"layout에 없는 칸 「{k}」 (쓸 수 있는 칸: {', '.join(KINDS)})")
        elif k in CHOICES and v not in CHOICES[k]:
            out.append(f"layout.{k}: {' 또는 '.join(CHOICES[k])}")
        elif KINDS[k] is bool and not isinstance(v, bool):
            out.append(f"layout.{k}: true 또는 false")
        elif KINDS[k] is str and (not isinstance(v, str) or len(v) > 60 or re.search(r"[\x00-\x1f]", v)):
            out.append(f"layout.{k}: 60자 이내의 한 줄")
        elif k in ("pointsForm", "written", "box") and v.count("{}") != 1:
            out.append(f"layout.{k}: 값이 들어갈 자리 {{}}가 하나 필요함")
        elif k == "size" and not (type(v) in (int, float) and (v == 0 or 8 <= v <= 13)):
            out.append("layout.size: 8~13 (0이면 저절로)")
        elif k in RANGE and not (type(v) in (KINDS[k], int) and RANGE[k][0] <= v <= RANGE[k][1]):
            out.append(f"layout.{k}: {RANGE[k][0]}~{RANGE[k][1]}")
    return out


def compare(profile, order, passages, whole):
    """기출과 다른 점. 한 벌(whole)이면 문항 수·배점 합·유형별 문항 수까지, 지문 하나면 배점과 지문 길이만 본다."""
    spec, out = profile.get("spec", {}), []
    points = [(q["id"], q["points"]) for q in order if "points" in q and "options" in q]
    if spec.get("point"):
        low, high = spec["point"]
        out += [f"{i}번 배점 {p}점 (기출 선택형은 {low}~{high}점)" for i, p in points if not low <= p <= high]
    if spec.get("words"):
        low, high = spec["words"]
        for n, text in enumerate(passages, 1):
            count = len(re.findall(r"[A-Za-z][A-Za-z'’-]*", text))
            if count and not low <= count <= high:
                out.append(f"{n}번째 지문 {count}낱말 (기출은 {low}~{high}낱말)")
    if not whole:
        return out
    for key, name, mine in (("picked", "선택형", [q for q in order if "options" in q]), ("written", "서답형", [q for q in order if "options" not in q])):
        if key in spec and spec[key] != len(mine):
            out.append(f"{name} {len(mine)}문항 (기출 {spec[key]}문항)")
        if key + "Points" in spec and all("points" in q for q in mine):
            total = round(sum(q["points"] for q in mine), 1)
            if total != spec[key + "Points"]:
                out.append(f"{name} 배점 합 {total:g}점 (기출 {spec[key + 'Points']:g}점)")
    for p in profile["patterns"]:
        n = sum(q["pattern"] == p["id"] for q in order)
        if "count" in p and p["count"] != n:
            out.append(f"「{p['name']}」 {n}문항 (기출 {p['count']}문항)")
    return out
