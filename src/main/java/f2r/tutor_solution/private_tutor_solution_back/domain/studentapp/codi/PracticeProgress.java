package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import java.time.LocalDate;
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
  private static final int TOP_LEVEL = 3;

  record Slip(int answer, String say) {}

  record Task(String ask, String solution, int answer, List<Slip> slips) {}

  record Item(String id, String topic, int level, String clue, List<String> concepts, String concept, String conceptHint,
      String first, Task main, Task again) {}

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

    /** 다시 풀기와 두 번째 복습은 숫자를 바꾼 문제로 낸다. */
    boolean again() {
      return phase == Phase.AGAIN || phase == Phase.REVIEW && round == 1;
    }

    private void move(Phase next, LocalDate dueDay) {
      phase = next;
      due = dueDay;
      wrong = 0;
      help = 0;
    }
  }

  private final List<Item> items;
  private final Map<String, State> states = new HashMap<>();
  private final Map<String, Integer> levels = new HashMap<>();

  PracticeProgress(List<Item> items, List<Try> tries) {
    this.items = items;
    tries.forEach(this::apply);
  }

  void apply(Try t) {
    var item = items.stream().filter(i -> i.id().equals(t.item())).findFirst().orElse(null);
    if (item == null) return;
    var s = states.computeIfAbsent(item.id(), k -> new State());
    if (s.phase == Phase.DONE) return;
    if ("HELP".equals(t.kind())) {
      s.help = Math.max(s.help, t.step());
      if (t.step() < SOLUTION) return;
      if (s.phase == Phase.MAIN) {
        levels.put(item.topic(), Math.max(1, item.level() - 1));
        s.move(Phase.AGAIN, null);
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
        s.alone = s.wrong == 0 && s.help <= CLUE;
        if (s.alone) levels.put(item.topic(), Math.min(TOP_LEVEL, Math.max(level(item.topic()), item.level() + 1)));
        s.move(s.alone ? Phase.DONE : Phase.AGAIN, null);
      }
      case AGAIN -> s.move(Phase.REVIEW, day.plusDays(1));
      case REVIEW -> {
        if (++s.round == 2) s.move(Phase.DONE, null);
        else s.move(Phase.REVIEW, day.plusDays(7));
      }
      case DONE -> { }
    }
  }

  State state(String itemId) {
    return states.getOrDefault(itemId, new State());
  }

  int level(String topic) {
    return levels.getOrDefault(topic, START_LEVEL);
  }

  /** 풀던 문제 → 다시 풀 날이 된 문제 → 지금 수준의 새 문제. 없으면 이 단원은 끝이라 null. */
  Item next(String topic, LocalDate today) {
    var mine = items.stream().filter(i -> i.topic().equals(topic)).toList();
    for (var i : mine) if (states.containsKey(i.id()) && (state(i.id()).phase == Phase.MAIN || state(i.id()).phase == Phase.AGAIN)) return i;
    for (var i : mine) if (due(i, today)) return i;
    return mine.stream().filter(i -> !states.containsKey(i.id()) && i.level() >= level(topic))
        .min(java.util.Comparator.comparingInt(Item::level)).orElse(null);
  }

  boolean started(String topic) {
    return items.stream().anyMatch(i -> i.topic().equals(topic) && states.containsKey(i.id()));
  }

  long due(String topic, LocalDate today) {
    return items.stream().filter(i -> i.topic().equals(topic) && due(i, today)).count();
  }

  long solved(String topic, boolean alone) {
    return items.stream().filter(i -> i.topic().equals(topic)).map(i -> state(i.id()))
        .filter(s -> alone ? s.alone : !s.alone && (s.phase == Phase.REVIEW || s.phase == Phase.DONE)).count();
  }

  private boolean due(Item i, LocalDate today) {
    var s = state(i.id());
    return s.phase == Phase.REVIEW && !s.due.isAfter(today);
  }
}
