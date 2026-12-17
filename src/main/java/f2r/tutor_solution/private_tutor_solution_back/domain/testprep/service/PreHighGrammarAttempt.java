package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighGrammarBank.Exam;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighGrammarBank.Question;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

public final class PreHighGrammarAttempt {
  public record Item(int number, String instruction, String text, List<String> choices) {}
  public record Result(int number, int chosen, Question question) {}
  public record State(UUID id, long remainingMillis, long elapsedMillis, int count, Item item, List<Result> results,
      boolean untimed) {}

  private final UUID id = UUID.randomUUID();
  private final Exam exam;
  private final int[] answers;
  private final Instant startedAt;
  private final boolean untimed;
  private Instant periodStart;
  private Instant deadline;
  private int index;
  private long elapsedMillis;

  public PreHighGrammarAttempt(Exam exam, Instant now) {
    this(exam, now, false);
  }

  /** untimed: 「타이머 없이 풀기」 — 문항 시간이 지나도 넘어가지 않는다. */
  public PreHighGrammarAttempt(Exam exam, Instant now, boolean untimed) {
    this.exam = exam;
    this.startedAt = now;
    this.untimed = untimed;
    answers = new int[exam.questions().size()];
    startQuestion(now);
  }

  public UUID id() { return id; }
  /** 응시를 시작한 때(새 응시 기록의 응시 일시·걸린 시간). */
  public Instant startedAt() { return startedAt; }
  public boolean finished() { return index == answers.length; }
  public boolean untimed() { return untimed; }

  public State act(String action, int number, int choice, Instant now) {
    boolean expired = !untimed && !finished() && !now.isBefore(deadline);
    if (expired) advance(deadline, now);
    switch (action) {
      case "state" -> { }
      case "answer" -> {
        if (choice < 1 || choice > 5) throw new IllegalArgumentException("답안 번호는 1~5입니다.");
        if (!expired && !finished() && number == index + 1) {
          answers[index] = choice;
          advance(now, now);
        }
      }
      default -> throw new IllegalArgumentException("지원하지 않는 요청입니다.");
    }
    if (finished()) {
      List<Result> results = IntStream.range(0, answers.length)
          .mapToObj(i -> new Result(i + 1, answers[i], exam.questions().get(i))).toList();
      return new State(id, 0, elapsedMillis, answers.length, null, results, untimed);
    }
    Question question = exam.questions().get(index);
    long remaining = untimed ? 0 : deadline.toEpochMilli() - now.toEpochMilli();
    long elapsed = untimed ? elapsedMillis + Math.max(0, now.toEpochMilli() - periodStart.toEpochMilli()) : elapsedMillis;
    return new State(id, remaining, elapsed, answers.length,
        new Item(index + 1, question.instruction(), question.text(), question.choices()), null, untimed);
  }

  private void advance(Instant answeredAt, Instant nextStartsAt) {
    elapsedMillis += answeredAt.toEpochMilli() - periodStart.toEpochMilli();
    index++;
    startQuestion(nextStartsAt);
  }

  private void startQuestion(Instant now) {
    periodStart = now;
    deadline = now.plusSeconds(PreHighTimeLimits.GRAMMAR_SECONDS);
  }
}
