#!/usr/bin/env python3
"""번호(PR)를 올릴 때 바뀐 파일과 관련된 시험만 고른다. main에서는 늘 전부 돌린다(배포 전 확인은 그대로).

    related_tests.py run -- ./gradlew test --no-daemon --tests A --tests B   관련된 --tests만 남겨 실행
    related_tests.py plan mysql-integration-test      count=돌릴 시험 수(0이면 준비도 건너뜀), full=전부인지, tools=위키·배포 파일도 만들지

고르는 법: 시험이 바뀐 클래스를 직접 쓰거나, 바뀐 클래스를 쓰는 클래스를 쓰거나, 바뀐 화면·자료 파일 이름을 적어 두었거나,
서버를 통째로 띄우는 시험이면 같은 영역(domain/○○)일 때 돌린다. 무엇과 관련됐는지 알 수 없는 파일이 바뀌면 전부 돌린다.
"""
import collections
import fnmatch
import os
import re
import subprocess
import sys
from pathlib import Path

WORKFLOW = ".github/workflows/build-check.yml"
MAIN, TEST = "src/main/java/", "src/test/java/"
RESOURCE = "src/main/resources/"
MIGRATION = RESOURCE + "db/"
# 시험 결과에 영향을 주지 않거나, 이 작업들 안의 다른 단계·다른 검사가 늘 살피는 파일
APART = ("docs/", "mobile/", "e2e/", "ops/", "scripts/", "problem-generator/", "src/test/js/", ".github/workflows/", ".claude/")
# 어디에 영향을 주는지 좁힐 수 없는 파일
EVERYTHING = (WORKFLOW, "scripts/ci/", "src/main/java/f2r/tutor_solution/private_tutor_solution_back/config/", RESOURCE + "application",
              "src/test/resources/application")
# 바뀌면 위키 화면과 배포 파일(bootJar)도 만들어 보는 것
TOOLS = ("problem-generator/", "scripts/", "ops/", ".github/workflows/")
# 표를 바꾸면 처음부터 끝까지 표를 만들어 보는 시험은 늘 돌린다
SCHEMA = re.compile("Flyway|Migration|Schema")
WORD = re.compile(r"\b[A-Z]\w*")


def area(path):
    found = re.search(r"/domain/(\w+)/", path)
    return found.group(1) if found else None


def whole_server(text):
    return "@SpringBootTest" in text


def needs_everything(path):
    if path.startswith(EVERYTHING) or path.startswith("private/"):
        return True
    if path.startswith(APART) or path.endswith(".md"):
        return False
    return not path.startswith((MAIN, TEST, RESOURCE, "src/test/resources/"))


def select(changed, sources, filters):
    """changed: 바뀐 경로들, sources: {자바 경로: 글}, filters: --tests 값들. 돌릴 filters와 까닭(전부면 그 파일)을 돌려준다."""
    for path in changed:
        if needs_everything(path):
            return list(filters), path
    java = {path for path in changed if path.endswith(".java")}
    migration = any(path.startswith(MIGRATION) for path in changed)
    named = {name for path in changed if path.startswith((RESOURCE, "src/test/resources/")) and not path.startswith(MIGRATION)
             for name in (os.path.basename(path), os.path.splitext(os.path.basename(path))[0]) if len(name) > 3}
    words = {path: set(WORD.findall(text)) for path, text in sources.items()}
    touched = {Path(path).stem for path in java}
    if named:  # 화면·자료를 부르는 클래스도 바뀐 것으로 본다
        mention = re.compile("|".join(r"(?<![\w-])" + re.escape(name) + r"(?![\w-])" for name in sorted(named, key=len, reverse=True)))
        mentions = {path for path, text in sources.items() if mention.search(text)}
        touched |= {Path(path).stem for path in mentions if path.startswith(MAIN)}
    else:
        mentions = set()
    near = touched | {Path(path).stem for path, used in words.items() if path.startswith(MAIN) and used & touched}
    areas = {area(path) for path in java if path.startswith(MAIN)} | {area(path) for path in mentions if path.startswith(MAIN)}
    areas.discard(None)
    # 영역이 없는 서버 시험(첫 화면·접근 권한)은 어느 화면이든 부르므로 서버 코드나 화면이 바뀌면 늘 돌린다
    served = any(path.startswith((MAIN, RESOURCE)) for path in changed if not path.startswith(MIGRATION))
    wanted = set()
    for path, used in words.items():
        if not path.startswith(TEST):
            continue
        if (path in java or path in mentions or used & near
                or (whole_server(sources[path]) and (area(path) in areas or (served and area(path) is None))) or (migration and SCHEMA.search(path))):
            wanted.add(path[len(TEST):-len(".java")].replace("/", "."))
    return [rule for rule in filters if any(matches(rule, name) for name in wanted)], None


def matches(rule, name):
    """gradle의 --tests 규칙: 클래스(전체 이름이나 짧은 이름)에 맞거나, 그 안의 시험 이름까지 적었으면 클래스 부분만 견준다."""
    simple = name.rsplit(".", 1)[-1]
    parts = rule.split(".")
    shorter = ".".join(parts[:-1]) if len(parts) > 1 and parts[-1][:1].islower() else rule
    return any(fnmatch.fnmatchcase(target, one) for one in {rule, shorter} for target in (name, simple))


def rules(arguments):
    return [arguments[i + 1] for i, word in enumerate(arguments[:-1]) if word == "--tests"]


def keep(arguments, chosen):
    """명령에서 고르지 않은 --tests만 뺀다."""
    out, i = [], 0
    while i < len(arguments):
        if arguments[i] == "--tests":
            if arguments[i + 1] in chosen:
                out += arguments[i:i + 2]
            i += 2
        else:
            out.append(arguments[i])
            i += 1
    return out


def job_rules(workflow, job):
    """워크플로 글에서 한 작업의 --tests 값들."""
    block = re.split(r"\n  (?=[\w-]+:\n)", workflow.split("\njobs:\n", 1)[1])
    text = next(part for part in block if part.strip().startswith(job + ":"))
    return re.findall(r'--tests ["\']([^"\']+)["\']', text)


def changes():
    """이 번호에서 바뀐 경로들. PR이 아니거나 견줄 수 없으면 None(전부 돌린다)."""
    if os.environ.get("GITHUB_EVENT_NAME") != "pull_request":
        return None
    done = subprocess.run(["git", "diff", "--name-only", "--no-renames", "-z", "HEAD^1", "HEAD"], capture_output=True, text=True)
    return [path for path in done.stdout.split("\0") if path] if done.returncode == 0 else None


def java_sources():
    return {path.as_posix(): path.read_text(encoding="utf-8") for root in (MAIN, TEST) for path in Path(root).rglob("*.java")}


def choose(filters, changed):
    if changed is None:
        print("전부 돌립니다(main이거나 견줄 수 없음).", file=sys.stderr)
        return list(filters)
    chosen, why = select(changed, java_sources(), filters)
    print(f"바뀐 파일 {len(changed)}개 → 시험 {len(chosen)}/{len(filters)}개" + (f" (전부: {why})" if why else ""), file=sys.stderr)
    return chosen


def makes_tools(changed):
    return changed is None or any(path.startswith(TOOLS) or needs_everything(path) for path in changed)


def main(arguments):
    changed = changes()
    if arguments[0] == "plan":
        filters = job_rules(Path(WORKFLOW).read_text(encoding="utf-8"), arguments[1])
        chosen = choose(filters, changed)
        print(f"count={len(chosen)}\nfull={str(len(chosen) == len(filters)).lower()}\ntools={str(makes_tools(changed)).lower()}")
        return 0
    command = arguments[arguments.index("--") + 1:]
    chosen = choose(rules(command), changed)
    if not chosen:
        print("관련된 시험이 없어 코드가 만들어지는지만 봅니다. main에서는 전부 돌립니다.")
        command = [command[0], "testClasses", "--no-daemon"]
    return subprocess.run(keep(command, set(chosen))).returncode


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
