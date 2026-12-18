package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 휴대폰 작업이 화면에서 읽은 글을 모은다(원장 실사용 2026-12-16: 블로그를 읽다 멈추면 그때까지 읽은 것으로 정리,
 * 같은 글을 되풀이해 읽으면 멈춤). 같은 줄은 한 번만, 글자 상한 안에서. 새 줄이 없던 걸음 수를 센다.
 */
final class PhoneReadLog {
  private final int limit;
  private final Set<String> lines = new LinkedHashSet<>();
  private int chars;
  private int stale;

  PhoneReadLog(int limit) {
    this.limit = limit;
  }

  /** 한 화면의 글 줄을 더한다. 새 줄이 하나도 없으면 되풀이 걸음으로 센다(빈 화면은 세지 않는다). */
  synchronized void add(List<String> screen) {
    if (screen == null || screen.isEmpty()) return;
    boolean fresh = false;
    for (String raw : screen) {
      String line = raw == null ? "" : raw.strip();
      if (line.length() < 2 || lines.contains(line)) continue;
      if (chars + line.length() + 1 > limit) {
        fresh = true;
        continue;
      }
      lines.add(line);
      chars += line.length() + 1;
      fresh = true;
    }
    stale = fresh ? 0 : stale + 1;
  }

  /** 글은 같아도 화면이 실제로 바뀌었다(코디 손이 알려 준 화면 변화: 끌어 옮기기 성공 등). 되풀이 걸음을 0으로 되돌린다. */
  synchronized void moved() {
    stale = 0;
  }

  synchronized int staleSteps() {
    return stale;
  }

  synchronized String text() {
    return String.join("\n", lines);
  }
}
