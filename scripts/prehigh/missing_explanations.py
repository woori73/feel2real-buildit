# -*- coding: utf-8 -*-
"""예비고1 디지털 영어 모의고사 1~7부에서 해설이 빠진 문항을 센다(2026-12-12).

채점 결과의 문항 상세는 해설이 없으면 「해설 준비 중」을 보여 준다. 이 스크립트는 그런 문항을 부 · 회차 · 문항으로 적는다.
독해는 해설이 있어도 오답 보기마다 「왜 틀렸나」 줄이 있는지 본다(2026-12-15, 오답 문항 페이지가 그 줄을 보여 준다).

- 2부·6부(실전 독해 18~45번 + 어휘 50): src/main/resources/prehigh-part2|6/rNN/round.json
  독해는 explanation, 어휘는 정답 보기(뜻)가 해설이다.
- 3부(어법): src/main/resources/pre-high-english/grammar/*.json — 완성 문장·해석·어법 원리·풀이 전략·판단 근거·보기별 해설.
  보기 해석(choiceTranslations)은 필요한 보기에만 있는 선택 항목이라 세지 않는다.
- 4부·7부(어휘): src/main/resources/pre-high-english/vocabulary|vocabulary-grade2/*.json — 뜻, 빈칸 문장은 번역.
- 1부·5부: 회차 자료가 저장소 밖(서버 app.pre-high-english.dir의 rounds.json · part5-revised.json)에 있다.
  --part1 / --part5로 그 파일을 주면 함께 센다. 주지 않으면 「저장소 밖 자료」로 적는다.

실행: python3 scripts/prehigh/missing_explanations.py [--part1 rounds.json] [--part5 part5-revised.json] [--out docs/temp/csat-missing-explanations.md]
"""
import argparse
import glob
import json
import os
import re

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
RES = os.path.join(ROOT, 'src', 'main', 'resources')
# PreHighGrammarBank.CHAPTER_ORDER: 화면 CH 번호(1~10) 순서의 원래 파일 번호.
CHAPTER_ORDER = [11, 9, 8, 6, 3, 5, 4, 7, 10, 12]
GRAMMAR_FIELDS = ['completed', 'translation', 'principle', 'strategy', 'evidence']
QUESTION_COUNT = 20


def blank(value):
    """글자가 없으면 True(None·빈칸·공백만)."""
    return value is None or str(value).strip() == ''


CIRCLED = '①②③④⑤'
LETTERS = 'ABCDE'
_LIST = re.compile(r'^([①-⑤](?:\s*[,·/및~∼-]?\s*[①-⑤])*)\s*([:：]?)\s*(.*)$')
_RANGE = re.compile(r'([①-⑤])\s*[~∼-]\s*([①-⑤])')


def why_wrong_line(explanation, index):
    """해설에서 보기 index(0부터)를 따로 설명한 줄. 없으면 None.

    학생 오답 화면(static/js/exam_check.js EC.whyWrongLine)과 같은 규칙: 「[오답 분석]」 아래 「② …」「①②: …」「①~③ …」
    「3) ③ …」 줄, 밑줄 문항의 「(b) …」(숫자 답이라 「(A)」「B.」는 보기로 보지 않는다). 오답 칸 밖의 줄은 오답 칸에 없을 때만 쓴다. 「정답 …」 줄은 건너뛴다.
    """
    if not explanation or not 0 <= index < 5:
        return None
    letter = LETTERS[index]

    def pick(line):
        body = re.sub(r'^\d{1,2}\)\s*', '', line)
        circled = _LIST.match(body)
        if circled:
            chosen = _RANGE.sub(lambda m: CIRCLED[CIRCLED.index(m.group(1)):CIRCLED.index(m.group(2)) + 1], circled.group(1))
            if CIRCLED[index] not in chosen:
                return None
            text = circled.group(3) if circled.group(2) else body
            return text if len(text) >= 4 else None
        # 보기가 ①~⑤인 독해에서는 밑줄 기호 「(b)」만 보기로 본다(「(A)」는 순서·요약 문항의 문단·빈칸 기호).
        head = '(' + letter.lower() + ')' if body.startswith('(' + letter.lower() + ')') else None
        if not head:
            return None
        after = body[len(head):]
        if re.match(r'^\s*[:：·\-–—]', after):
            text = re.sub(r'^[\s:：·\-–—]+', '', after).strip()
        elif re.match(r'^\s', after):
            text = after.strip()
        else:
            text = body
        return text if len(text) >= 4 else None

    in_wrong, fallback = False, None
    for line in (l.strip() for l in str(explanation).split('\n')):
        if not line:
            continue
        if re.match(r'^\[[^\]]*오답[^\]]*\]', line):
            in_wrong = True
            continue
        if line.startswith('['):
            in_wrong = False
            continue
        if re.match(r'^정답\s', line):
            continue
        hit = pick(line)
        if hit and in_wrong:
            return hit
        if hit and fallback is None:
            fallback = hit
    return fallback


def wrong_reason_missing(item):
    """독해 문항 한 개에서 「왜 틀렸나」 줄이 없는 오답 보기(①~⑤ 글자). 해설이 없거나 정답을 모르면 빈 글."""
    answer = item.get('answer')
    if blank(item.get('explanation')) or not isinstance(answer, int) or not 1 <= answer <= 5:
        return ''
    return ''.join(CIRCLED[i] for i in range(5) if i != answer - 1 and why_wrong_line(item['explanation'], i) is None)


def reading_missing(round_data, first_number):
    """독해·어휘 회차 한 개(rounds 형식)에서 해설이 빠진 문항. [('독해', 18), ('어휘', 3)] 꼴."""
    out = []
    for i, item in enumerate(round_data.get('reading') or []):
        if blank(item.get('explanation')):
            out.append(('독해', first_number + i))
        elif wrong_reason_missing(item):
            out.append((f'독해 오답 이유({wrong_reason_missing(item)})', first_number + i))
    for i, word in enumerate(round_data.get('words') or []):
        choices = word.get('choices') or []
        answer = word.get('answer') or 0
        meaning = choices[answer - 1] if 1 <= answer <= len(choices) else None
        if blank(meaning):
            out.append(('어휘', i + 1))
    return out


def grammar_missing(question):
    """어법 문항 한 개에서 빠진 해설 항목 이름 목록(없으면 빈 목록)."""
    missing = [field for field in GRAMMAR_FIELDS if blank(question.get(field))]
    reasons = question.get('reasons') or []
    if len(reasons) != len(question.get('choices') or []) or any(blank(r) for r in reasons):
        missing.append('reasons')
    return missing


def vocabulary_missing(question):
    """어휘 문항 한 개에서 빠진 해설 항목 이름 목록."""
    missing = []
    if blank(question.get('meaning')):
        missing.append('meaning')
    if question.get('sentence') is not None and blank(question.get('translation')):
        missing.append('translation')
    return missing


def scan_reading_part(label, directory):
    """2부·6부 폴더(rNN/round.json)를 모두 센다. (회차 수, 문항 수, 빠진 목록[(부, 회차, 문항)])."""
    rows, total = [], 0
    files = sorted(glob.glob(os.path.join(directory, 'r[0-9][0-9]', 'round.json')))
    for path in files:
        number = int(re.search(r'r(\d+)', os.path.basename(os.path.dirname(path))).group(1))
        with open(path, encoding='utf-8') as f:
            data = json.load(f)
        total += len(data.get('reading') or []) + len(data.get('words') or [])
        rows += [(label, f'{number}회', f'{kind} {no}번') for kind, no in reading_missing(data, 18)]
    return len(files), total, rows


def scan_package(label, path):
    """1부·5부 서버 자료(회차 목록 JSON). 독해는 1번부터."""
    with open(path, encoding='utf-8') as f:
        data = json.load(f)
    rows, total = [], 0
    for round_data in data:
        total += len(round_data.get('reading') or []) + len(round_data.get('words') or [])
        rows += [(label, f"{round_data.get('number')}회", f'{kind} {no}번') for kind, no in reading_missing(round_data, 1)]
    return len(data), total, rows


def scan_grammar(directory):
    """3부 어법: 단원(CH n · 1부/2부)과 실전(final)."""
    rows, total, exams = [], 0, 0
    for index, original in enumerate(CHAPTER_ORDER):
        path = os.path.join(directory, f'ch{original:02d}.json')
        with open(path, encoding='utf-8') as f:
            questions = json.load(f)['questions']
        exams += 2
        for i, question in enumerate(questions):
            total += 1
            missing = grammar_missing(question)
            if missing:
                rows.append(('3부', f'CH {index + 1} · {i // QUESTION_COUNT + 1}부', f'{i % QUESTION_COUNT + 1}번 ({", ".join(missing)})'))
    for path in sorted(glob.glob(os.path.join(directory, 'final[0-9][0-9].json'))):
        number = int(re.search(r'final(\d+)', path).group(1))
        with open(path, encoding='utf-8') as f:
            questions = json.load(f)['questions']
        exams += 1
        for i, question in enumerate(questions):
            total += 1
            missing = grammar_missing(question)
            if missing:
                rows.append(('3부', f'실전 {number}회', f'{i + 1}번 ({", ".join(missing)})'))
    return exams, total, rows


def scan_vocabulary(label, directory):
    """4부·7부 어휘: rounds-NN.json에 다섯 회차씩."""
    rows, total, rounds = [], 0, 0
    for path in sorted(glob.glob(os.path.join(directory, 'rounds-[0-9][0-9].json'))):
        start = int(re.search(r'rounds-(\d+)', path).group(1))
        with open(path, encoding='utf-8') as f:
            block = json.load(f)
        for offset, questions in enumerate(block):
            rounds += 1
            for i, question in enumerate(questions):
                total += 1
                missing = vocabulary_missing(question)
                if missing:
                    rows.append((label, f'{start + offset}회', f'{i + 1}번 ({", ".join(missing)})'))
    return rounds, total, rows


def report(summary, rows, outside):
    """마크다운 보고서. summary: [(부, 이름, 회차 수, 문항 수, 빠진 수)]."""
    lines = ['# 예비고1 디지털 영어 모의고사 1~7부 — 해설이 빠진 문항', '',
             '`python3 scripts/prehigh/missing_explanations.py`로 만든다. 해설이 빠진 문항은 채점 결과 문항 상세에 「해설 준비 중」으로 보인다.', '',
             '| 부 | 시험 | 회차 | 문항 | 해설·오답 이유 빠짐 |', '|---|---|---:|---:|---:|']
    for part, name, rounds, total, missing in summary:
        lines.append(f'| {part} | {name} | {rounds if rounds is not None else "-"} | {total if total is not None else "-"} | '
                     f'{missing if missing is not None else "저장소 밖 자료"} |')
    lines += ['', '## 빠진 문항 (부 · 회차 · 문항)', '']
    lines += [f'- {p} · {r} · {q}' for p, r, q in rows] or ['- 없음']
    if outside:
        lines += ['', '## 저장소 밖 자료', '']
        lines += [f'- {o}' for o in outside]
    lines += ['', '## 참고', '',
              '- 2부·6부 독해 해설, 1부·5부 독해 해설은 자료를 싣거나 등록할 때 빈칸이면 거절된다(PreHighPart2Store.validate · PreHighEnglishStore.readPackage).',
              '- 독해에 딸린 어휘 문항의 해설은 정답 보기(뜻)다. 오답 보기의 뜻은 화면에서 어휘 사전(PreHighWordGloss)으로 붙인다.',
              '- 「독해 오답 이유(②④)」: 해설은 있지만 그 오답 보기를 왜 틀렸는지 설명한 줄이 없다(학생 오답 화면의 EC.whyWrongLine과 같은 규칙).',
              '- 3부 보기 해석(choiceTranslations)은 필요한 보기에만 있는 선택 항목이라 세지 않는다.', '']
    return '\n'.join(lines)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument('--part1', help='서버 1부 자료(rounds.json)')
    parser.add_argument('--part5', help='서버 5부 자료(part5-revised.json)')
    parser.add_argument('--out', default=os.path.join(ROOT, 'docs', 'temp', 'csat-missing-explanations.md'))
    args = parser.parse_args(argv)
    summary, rows, outside = [], [], []
    for part, name, path in [('1부', '고1 독해 6 + 어휘', args.part1), ('5부', '고2 기출 6 + 어휘', args.part5)]:
        if path:
            n, total, found = scan_package(part, path)
            summary.append((part, name, n, total, len(found)))
            rows += found
        else:
            summary.append((part, name, None, None, None))
            outside.append(f'{part}: 서버 등록 자료라 저장소에서 셀 수 없다. 서버에서 `--{"part1" if part == "1부" else "part5"} <파일>`로 다시 돌린다.')
    for part, name, directory in [('2부', '고1 실전 독해 18~45 + 어휘 50', 'prehigh-part2'), ('6부', '고2 실전 독해 18~45 + 어휘 50', 'prehigh-part6')]:
        n, total, found = scan_reading_part(part, os.path.join(RES, directory))
        summary.append((part, name, n, total, len(found)))
        rows += found
    n, total, found = scan_grammar(os.path.join(RES, 'pre-high-english', 'grammar'))
    summary.append(('3부', '어법(단원 1·2부 + 실전)', n, total, len(found)))
    rows += found
    for part, name, directory in [('4부', '고1 어휘', 'vocabulary'), ('7부', '고2 어휘', 'vocabulary-grade2')]:
        n, total, found = scan_vocabulary(part, os.path.join(RES, 'pre-high-english', directory))
        summary.append((part, name, n, total, len(found)))
        rows += found
    summary.sort(key=lambda s: s[0])
    rows.sort(key=lambda r: r[0])
    os.makedirs(os.path.dirname(args.out), exist_ok=True)
    with open(args.out, 'w', encoding='utf-8') as f:
        f.write(report(summary, rows, outside))
    for part, name, rounds, total, missing in summary:
        print(part, name, rounds, total, missing)
    return summary


if __name__ == '__main__':
    main()
