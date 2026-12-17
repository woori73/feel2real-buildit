package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighVocabularyBank.Question;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

public final class PreHighVocabularyAttempt {
  public record Item(int number, boolean cloze, String prompt, List<String> choices, int seconds, int selected) {}
  /** explanation: 보기별 오답 이유가 든 해설(PreHighWordGloss). 풀이 객체는 비워 두고 화면으로 보낼 때 채운다. */
  public record Result(int number, int chosen, Question question, String completed, String explanation) {
    public Result(int number, int chosen, Question question, String completed) {
      this(number, chosen, question, completed, null);
    }

    boolean correct() { return chosen == question.answer(); }
  }
  public record State(UUID id, long remainingMillis, int count, Item item, Integer score, List<Result> results,
      boolean untimed) {}

  private final UUID id = UUID.randomUUID();
  private final List<Question> questions;
  private final int[] answers;
  private final Instant startedAt;
  private final boolean gradeTwo;
  private final boolean untimed;
  private int index;
  private Instant deadline;

  public PreHighVocabularyAttempt(List<Question> questions, Instant now) {
    this(questions, now, false, false);
  }

  /** gradeTwo: 7부(고2) 제한 시간. untimed: 「타이머 없이 풀기」 — 시간이 지나도 넘어가지 않는다. */
  public PreHighVocabularyAttempt(List<Question> questions, Instant now, boolean gradeTwo, boolean untimed) {
    this.questions = List.copyOf(questions);
    this.answers = new int[questions.size()];
    this.startedAt = now;
    this.gradeTwo = gradeTwo;
    this.untimed = untimed;
    deadline = now.plusSeconds(seconds(questions.getFirst()));
  }

  public UUID id() { return id; }
  /** 응시를 시작한 때(새 응시 기록의 응시 일시·걸린 시간). */
  public Instant startedAt() { return startedAt; }
  public boolean finished() { return index == answers.length; }
  public boolean untimed() { return untimed; }

  private int seconds(Question question) {
    return PreHighTimeLimits.vocabularySeconds(gradeTwo, question.sentence() != null);
  }

  public State state(Instant now) {
    if (!untimed && !finished() && !now.isBefore(deadline)) advance(now);
    if (finished()) {
      var results = IntStream.range(0, answers.length)
          .mapToObj(i -> new Result(i + 1, answers[i], questions.get(i), questions.get(i).completed()))
          .toList();
      int correct = (int) results.stream().filter(Result::correct).count();
      return new State(id, 0, answers.length, null, correct * 2, results, untimed);
    }
    Question question = questions.get(index);
    boolean cloze = question.sentence() != null;
    var item = new Item(index + 1, cloze, cloze ? question.sentence() : question.term(),
        question.choices(), seconds(question), answers[index]);
    long remaining = untimed ? 0 : Duration.between(now, deadline).toMillis();
    return new State(id, remaining, answers.length, item, null, null, untimed);
  }

  public State answer(int number, int choice, Instant now) {
    if (choice < 1 || choice > 5) throw new IllegalArgumentException("답안 번호는 1~5입니다.");
    if (!finished() && number == index + 1 && (untimed || now.isBefore(deadline))) {
      answers[index] = choice;
      advance(now);
    }
    return state(now);
  }

  private void advance(Instant now) {
    index++;
    if (!finished()) deadline = now.plusSeconds(seconds(questions.get(index)));
  }
}
