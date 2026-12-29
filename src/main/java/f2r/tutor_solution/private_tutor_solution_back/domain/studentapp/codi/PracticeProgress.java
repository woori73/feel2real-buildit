package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 「코디와 연습」의 다음 방향. 학생이 낸 답과 본 도움을 차례로 읽어 지금 단계와 다음 문제를 정한다(저장·화면과 무관한 계산).
 * 혼자 풀면 한 단계 올리고, 도움을 받았거나 한 번에 못 풀었으면 숫자를 바꾼 문제를 풀게 한다. 그 문제는 다음 날과 일주일 뒤에 다시 낸다.
 */
final class PracticeProgress {
  static final int START_LEVEL = 2;
  static final int CLUE = 1;
  static final int SOLUTION = 4;
  private static final int TOP_LEVEL = 5;

  record Slip(int answer, String say) {}

  /** 단계별 힌트의 이름과 글. */
  record Hint(String name, String text) {}

  /**
   * choices가 있으면 객관식이고 answer는 보기 번호(1부터), 없으면 답이 숫자다.
   * figure(그림·표 HTML)·view(〈보기〉)·steps(풀이 단계 {title, text} 또는 {table})는 단계별 힌트 문항에만 있다.
   */
  record Task(String ask, String solution, int answer, List<Slip> slips, List<String> choices,
      String figure, List<String> view, List<Map<String, Object>> steps) {
    Task(String ask, String solution, int answer, List<Slip> slips, List<String> choices) {
      this(ask, solution, answer, slips, choices, null, null, null);
    }
  }

  /**
   * topic은 수준을 재는 개념 하나, group은 학생이 고르는 단원. clue·concepts·first는 없을 수 있다. conceptHints는 고른 개념별 안내.
   * hints가 있으면 「단계별 힌트」 문항이고, 이때는 again이 없을 수 있다.
   */
  record Item(String id, String topic, int level, String clue, List<String> concepts, String concept, String conceptHint,
      String first, Task main, Task again, String group, Map<String, String> conceptHints, List<Hint> hints) {
    Item(String id, String topic, int level, String clue, List<String> concepts, String concept, String conceptHint,
        String first, Task main, Task again, String group, Map<String, String> conceptHints) {
      this(id, topic, level, clue, concepts, concept, conceptHint, first, main, again, group, conceptHints, null);
    }

    boolean hinted() {
      return hints != null;
    }

    /** 다시 풀 다른 문제가 없으면 같은 문제를 날을 바꿔 낸다. */
    boolean single() {
      return hinted() && again == null;
    }
  }

  /** day는 한국 날짜. */
  record Try(String item, String kind, int step, boolean correct, LocalDate day) {}

  enum Phase { MAIN, AGAIN, REVIEW, DONE }

  static final class State {
    Phase phase = Phase.MAIN;
    int wrong;
    int help;
    int round;
    LocalDate due;
    boolean alone;
    boolean single;

    /** 다시 풀기와 두 번째 복습은 숫자를 바꾼 문제로 낸다. */
    boolean again() {
      return !single && (phase == Phase.AGAIN || phase == Phase.REVIEW && round == 1);
    }

    private void move(Phase next, LocalDate dueDay) {
      phase = next;
      due = dueDay;
      wrong = 0;
      help = 0;
    }
  }

  private final Map<String, Item> byId = new HashMap<>();
  private final Map<String, List<Item>> groups = new HashMap<>();
  private final Map<String, State> states = new HashMap<>();
  private final Map<String, Integer> levels = new HashMap<>();
  private final java.util.Set<String> hinted = new java.util.HashSet<>();

  PracticeProgress(List<Item> items, List<Try> tries) {
    for (var i : items) {
      byId.put(i.id(), i);
      groups.computeIfAbsent(i.group(), k -> new ArrayList<>()).add(i);
      if (i.hinted()) hinted.add(i.topic());
    }
    tries.forEach(this::apply);
  }

  void apply(Try t) {
    var item = byId.get(t.item());
    if (item == null) return;
    var s = states.computeIfAbsent(item.id(), k -> new State());
    s.single = item.single();
    if (s.phase == Phase.DONE) return;
    if ("HELP".equals(t.kind())) {
      s.help = Math.max(s.help, t.step());
      if (t.step() < SOLUTION) return;
      if (s.phase == Phase.MAIN) {
        levels.put(item.topic(), Math.max(1, item.level() - 1));
        retry(s, t.day());
      } else {
        s.round = 0;
        s.move(Phase.REVIEW, t.day().plusDays(1));
      }
    } else if ("ANSWER".equals(t.kind())) {
      if (t.correct()) solved(item, s, t.day());
      else s.wrong++;
    }
  }

  private void solved(Item item, State s, LocalDate day) {
    switch (s.phase) {
      case MAIN -> {
        s.alone = s.wrong == 0 && s.help <= (item.hinted() ? 0 : CLUE); // 단계별 힌트는 하나만 봐도 혼자 푼 것이 아니다
        if (s.alone) levels.put(item.topic(), Math.min(TOP_LEVEL, Math.max(level(item.topic()), item.level() + 1)));
        if (s.alone) s.move(Phase.DONE, null);
        else retry(s, day);
      }
      case AGAIN -> s.move(Phase.REVIEW, day.plusDays(1));
      case REVIEW -> {
        if (++s.round == 2) s.move(Phase.DONE, null);
        else s.move(Phase.REVIEW, day.plusDays(7));
      }
      case DONE -> { }
    }
  }

  private static void retry(State s, LocalDate day) {
    if (s.single) s.move(Phase.REVIEW, day.plusDays(1));
    else s.move(Phase.AGAIN, null);
  }

  State state(String itemId) {
    return states.getOrDefault(itemId, new State());
  }

  int level(String topic) {
    return levels.getOrDefault(topic, hinted.contains(topic) ? 1 : START_LEVEL); // 단계별 힌트 묶음은 쉬운 문제부터
  }

  /** 풀던 문제 → 다시 풀 날이 된 문제 → 개념 차례대로 지금 수준의 새 문제. 없으면 이 단원은 끝이라 null. */
  Item next(String group, LocalDate today) {
    var mine = items(group);
    for (var i : mine) if (states.containsKey(i.id()) && (state(i.id()).phase == Phase.MAIN || state(i.id()).phase == Phase.AGAIN)) return i;
    for (var i : mine) if (due(i, today)) return i;
    Item best = null;
    for (var i : mine) {
      if (best != null && !best.topic().equals(i.topic())) break;
      if (!states.containsKey(i.id()) && i.level() >= level(i.topic()) && (best == null || i.level() < best.level())) best = i;
    }
    return best;
  }

  boolean started(String group) {
    return items(group).stream().anyMatch(i -> states.containsKey(i.id()));
  }

  long due(String group, LocalDate today) {
    return items(group).stream().filter(i -> due(i, today)).count();
  }

  long solved(String group, boolean alone) {
    return items(group).stream().map(i -> state(i.id()))
        .filter(s -> alone ? s.alone : !s.alone && (s.phase == Phase.REVIEW || s.phase == Phase.DONE)).count();
  }

  /** 단원 안의 개념 수와, 첫 문제를 지난 개념 수. */
  long topics(String group, boolean passed) {
    return items(group).stream().filter(i -> !passed || state(i.id()).phase != Phase.MAIN).map(Item::topic).distinct().count();
  }

  /** 첫 풀이를 지난 문제 수. */
  long passed(String group) {
    return items(group).stream().filter(i -> state(i.id()).phase != Phase.MAIN).count();
  }

  /** 지금 수준에서 앞으로 나올 새 문제 수(풀던 문제 포함). 혼자 맞히면 수준이 올라 줄 수 있다. */
  long ahead(String group) {
    return items(group).stream().filter(i -> state(i.id()).phase == Phase.MAIN && (states.containsKey(i.id()) || i.level() >= level(i.topic()))).count();
  }

  private List<Item> items(String group) {
    return groups.getOrDefault(group, List.of());
  }

  private boolean due(Item i, LocalDate today) {
    var s = state(i.id());
    return s.phase == Phase.REVIEW && !s.due.isAfter(today);
  }
}
