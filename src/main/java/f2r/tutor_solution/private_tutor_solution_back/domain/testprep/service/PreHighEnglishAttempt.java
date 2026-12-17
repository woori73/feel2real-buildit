package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighEnglishStore.Mark;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighEnglishStore.Round;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public final class PreHighEnglishAttempt {
  public enum Phase { READING, WORD_READY, WORDS, REVIEW }
  public record Item(int number, String text, List<String> choices) {}
  /** 채점 결과 한 줄. 어휘 문항은 학생이 고른 보기 글자를 보여 주도록 보기(choices)도 담는다(독해는 그림이라 null). */
  public record Result(int number, int chosen, int answer, String explanation, String word, String meaning, List<Mark> marks,
      List<String> choices) {}
  public record State(UUID id, Phase phase, long remainingMillis, long elapsedMillis, int[] readingAnswers, int wordCount,
      Item word, List<Result> readingResults, List<Result> wordResults, boolean untimed, int wordSeconds) {}

  private final UUID id = UUID.randomUUID();
  private final Round round;
  private final int[] readingAnswers;
  private final int[] wordAnswers;
  private final int readingSeconds;
  private final int wordSeconds;
  private final boolean untimed;
  private final Instant startedAt;
  private Phase phase = Phase.READING;
  private Instant periodStart;
  private Instant deadline;
  private int wordIndex;
  private long elapsedMillis;

  /** 1부 제한 시간으로 푼다. */
  public PreHighEnglishAttempt(Round round, Instant now) {
    this(round, now, PreHighTimeLimits.readingSeconds(1), PreHighTimeLimits.wordSeconds(1), false);
  }

  /**
   * readingSeconds·wordSeconds: 부별 제한 시간(PreHighTimeLimits).
   * untimed: 「타이머 없이 풀기」 — 시간이 지나도 넘어가지 않고 걸린 시간만 잰다.
   */
  public PreHighEnglishAttempt(Round round, Instant now, int readingSeconds, int wordSeconds, boolean untimed) {
    this.round = round;
    this.readingSeconds = readingSeconds;
    this.wordSeconds = wordSeconds;
    this.untimed = untimed;
    this.startedAt = now;
    this.readingAnswers = new int[round.reading().size()];
    this.wordAnswers = new int[round.words().size()];
    startPeriod(now, readingSeconds);
  }

  public UUID id() { return id; }
  /** 응시를 시작한 때(새 응시 기록의 응시 일시·걸린 시간). */
  public Instant startedAt() { return startedAt; }
  public Round round() { return round; }
  public boolean untimed() { return untimed; }

  public synchronized State act(String action, int number, int choice, Instant now) {
    expire(now);
    switch (action) {
      case "state" -> { }
      case "read-answer" -> {
        if (phase == Phase.READING && choice >= 1 && choice <= 5 && number >= 1 && number <= readingAnswers.length) {
          readingAnswers[number - 1] = choice;
        }
      }
      case "reading-done" -> {
        if (phase == Phase.READING) finishReading(now);
      }
      case "words-start" -> {
        if (phase == Phase.WORD_READY) {
          phase = Phase.WORDS;
          startPeriod(now, wordSeconds);
        }
      }
      case "word-answer" -> {
        if (phase == Phase.WORDS && number == wordIndex + 1 && choice >= 1 && choice <= 5) {
          wordAnswers[wordIndex] = choice;
          advanceWord(now);
        }
      }
      default -> throw new IllegalArgumentException("지원하지 않는 요청입니다.");
    }
    return state(now);
  }

  private void startPeriod(Instant now, int seconds) {
    periodStart = now;
    deadline = now.plusSeconds(seconds);
  }

  private void expire(Instant now) {
    if (untimed || now.isBefore(deadline)) return;
    if (phase == Phase.READING) finishReading(now);
    else if (phase == Phase.WORDS) advanceWord(now);
  }

  private void finishReading(Instant now) {
    elapsedMillis += elapsedInPeriod(now, readingSeconds);
    phase = Phase.WORD_READY;
  }

  private long elapsedInPeriod(Instant now, int periodSeconds) {
    long elapsed = Math.max(0, now.toEpochMilli() - periodStart.toEpochMilli());
    return untimed ? elapsed : Math.min(elapsed, periodSeconds * 1000L);
  }

  private void advanceWord(Instant now) {
    elapsedMillis += elapsedInPeriod(now, wordSeconds);
    if (++wordIndex == wordAnswers.length) phase = Phase.REVIEW;
    else startPeriod(now, wordSeconds);
  }

  private State state(Instant now) {
    Item word = null;
    List<Result> readingResults = null;
    List<Result> wordResults = null;
    if (phase == Phase.WORDS) {
      var current = round.words().get(wordIndex);
      word = new Item(wordIndex + 1, current.text(), current.choices());
    }
    if (phase == Phase.REVIEW) {
      readingResults = java.util.stream.IntStream.range(0, readingAnswers.length).mapToObj(i -> {
        var item = round.reading().get(i);
        return new Result(i + 1, readingAnswers[i], item.answer(), item.explanation(), null, null, item.marks(), null);
      }).toList();
      wordResults = java.util.stream.IntStream.range(0, wordAnswers.length).mapToObj(i -> {
        var item = round.words().get(i);
        return new Result(i + 1, wordAnswers[i], item.answer(), null, item.text(), item.choices().get(item.answer() - 1), null,
            item.choices());
      }).toList();
    }
    boolean running = phase == Phase.READING || phase == Phase.WORDS;
    long remaining = running && !untimed ? deadline.toEpochMilli() - now.toEpochMilli() : 0;
    // 타이머 없이 풀 때는 지금까지 걸린 시간(진행 중인 구간 포함)을 보낸다.
    long elapsed = running && untimed ? elapsedMillis + elapsedInPeriod(now, 0) : elapsedMillis;
    return new State(id, phase, remaining, elapsed, Arrays.copyOf(readingAnswers, readingAnswers.length),
        wordAnswers.length, word, readingResults, wordResults, untimed, wordSeconds);
  }
}
