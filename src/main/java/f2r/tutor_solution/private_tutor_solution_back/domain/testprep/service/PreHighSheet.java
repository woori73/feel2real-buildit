package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 예비고1 디지털 영어 모의고사(1~7부) 한 응시가 끝났을 때의 답안지(2026-12-12). 새 응시 기록에 남길 때 쓴다.
 * <ul>
 *   <li>part: 1~7부. round: 회차 번호(3부 어법은 「1-1」「final-3」 같은 시험 이름).</li>
 *   <li>answers: 문항별 고른 답(0 = 무응답)·정답. 화면 순서(독해 → 어휘)대로. 시간이 끝나 넘어간 문항은 무응답이다.</li>
 *   <li>elapsedMillis: 실제로 푼 시간(독해·어휘 사이 쉬는 시간 제외). 모르면 null(시작~끝으로 잰다).</li>
 * </ul>
 */
public record PreHighSheet(int part, String round, UUID attemptId, Instant startedAt, Instant finishedAt,
    Long elapsedMillis, List<Answer> answers) {

  public static final String READING = "READING";
  public static final String WORD = "WORD";
  public static final String GRAMMAR = "GRAMMAR";
  public static final String VOCAB = "VOCAB";

  /** section: READING(독해)·WORD(1·2·5·6부 어휘)·GRAMMAR(3부 어법)·VOCAB(4·7부 어휘). number: 부 안의 문항 순번(1부터). */
  public record Answer(String section, int number, int chosen, int answer) {
    public boolean correct() {
      return chosen == answer;
    }
  }

  public PreHighSheet {
    answers = List.copyOf(answers);
  }

  /** 1·2·5·6부(독해 + 어휘). 채점 결과(REVIEW)가 있을 때만. */
  public static PreHighSheet of(int part, int round, PreHighEnglishAttempt attempt, PreHighEnglishAttempt.State state,
      Instant now) {
    if (state.phase() != PreHighEnglishAttempt.Phase.REVIEW) return null;
    List<Answer> list = new ArrayList<>();
    state.readingResults().forEach(r -> list.add(new Answer(READING, r.number(), r.chosen(), r.answer())));
    state.wordResults().forEach(r -> list.add(new Answer(WORD, r.number(), r.chosen(), r.answer())));
    return new PreHighSheet(part, String.valueOf(round), attempt.id(), attempt.startedAt(), now, state.elapsedMillis(), list);
  }

  /** 3부 어법. 다 끝났을 때만. */
  public static PreHighSheet of(String exam, PreHighGrammarAttempt attempt, PreHighGrammarAttempt.State state, Instant now) {
    if (state.results() == null) return null;
    List<Answer> list = state.results().stream()
        .map(r -> new Answer(GRAMMAR, r.number(), r.chosen(), r.question().answer())).toList();
    return new PreHighSheet(3, exam, attempt.id(), attempt.startedAt(), now, state.elapsedMillis(), list);
  }

  /** 4·7부 어휘. 다 끝났을 때만. */
  public static PreHighSheet of(int part, int round, PreHighVocabularyAttempt attempt, PreHighVocabularyAttempt.State state,
      Instant now) {
    if (state.results() == null) return null;
    List<Answer> list = state.results().stream()
        .map(r -> new Answer(VOCAB, r.number(), r.chosen(), r.question().answer())).toList();
    return new PreHighSheet(part, String.valueOf(round), attempt.id(), attempt.startedAt(), now, null, list);
  }
}
