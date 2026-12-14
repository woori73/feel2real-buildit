"""Resolve user spellings to stored Wiki context keys without changing the source data."""
import re
import unicodedata

_SCHOOL_ALIASES = {'덕명중': '덕명여중'}


def _compact(value):
    return re.sub(r'\s+', '', unicodedata.normalize('NFKC', str(value or ''))).casefold()


def _school(value):
    name = _compact(value)
    name = re.sub(r'여자(?=[중고]학교$)', '여', name)
    name = re.sub(r'([초중고])학교$', r'\1', name)
    return _SCHOOL_ALIASES.get(name, name)


def _grade(value, school):
    grade = _compact(value)
    match = re.fullmatch(r'([초중고])?(\d+)(?:학년)?', grade)
    if not match:
        return grade
    level, number = match.groups()
    if level and school and school[-1] in '초중고' and level != school[-1]:
        return grade
    return str(int(number))


def _semester(value):
    return _compact(value).removesuffix('학기')


def _exam(value):
    return _compact(value).removesuffix('고사')


def resolve_exam_context(contexts, school, grade, year, semester, exam, subject):
    normalized_school = _school(school)
    matches = [
        row for row in contexts
        if _school(row['school']) == normalized_school
        and _grade(row['grade'], normalized_school) == _grade(grade, normalized_school)
        and (year is None or row['year'] == year)
        and (not semester or _semester(row['semester']) == _semester(semester))
        and (not exam or _exam(row['exam']) == _exam(exam))
        and _compact(row['subject']) == _compact(subject)
    ]
    if not matches:
        return None
    return max(matches, key=lambda row: (
        row['year'] or 0, _semester(row['semester']),
        sum(row[key] for key in ('school_print', 'past_exam', 'exam_analysis', 'final', 'weekly')),
        row['updated_at'], row['school'], row['grade'], row['exam']))
