package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighEnglishStore.Reading;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighEnglishStore.Round;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighEnglishStore.Word;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighSheet.Answer;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 예비고1 응시 → 답안지: 끝나기 전에는 없음, 끝나면 문항별 고른 답(무응답 0)·정답, 시작 시각·푼 시간. */
class PreHighSheetTest {

  private static final Instant START = Instant.parse("2026-12-12T01:00:00Z");
  private static final List<String> CHOICES = List.of("고르다", "읽다", "보다", "듣다", "쓰다");
  private static final Round ROUND = new Round(3, Collections.nCopies(2, new Reading("image", null, 2, "해설", List.of())),
      List.of(new Word("read", CHOICES, 2)));

  @Test
  @DisplayName("given 독해 중인 응시 when 답안지를 만들면 then 아직 없다(null)")
  void english_notFinished_isNull() {
    // given
    var attempt = new PreHighEnglishAttempt(ROUND, START);
    // when
    var sheet = PreHighSheet.of(1, 3, attempt, attempt.act("state", 0, 0, START), START);
    // then
    assertThat(sheet).isNull();
  }

  @Test
  @DisplayName("given 독해 1번만 맞히고 어휘는 시간이 지나 넘어간 응시 when 답안지를 만들면 then 독해 → 어휘 순서, 무응답은 0")
  void english_finished_listsReadingThenWords() {
    // given
    var attempt = new PreHighEnglishAttempt(ROUND, START);
    attempt.act("read-answer", 1, 2, START);
    attempt.act("reading-done", 0, 0, START.plusSeconds(60));
    attempt.act("words-start", 0, 0, START.plusSeconds(70));
    var done = attempt.act("state", 0, 0, START.plusSeconds(80));
    // when
    var sheet = PreHighSheet.of(5, 3, attempt, done, START.plusSeconds(80));
    // then
    assertThat(sheet.part()).isEqualTo(5);
    assertThat(sheet.round()).isEqualTo("3");
    assertThat(sheet.attemptId()).isEqualTo(attempt.id());
    assertThat(sheet.startedAt()).isEqualTo(START);
    assertThat(sheet.elapsedMillis()).isEqualTo(65_000L);
    assertThat(sheet.answers()).containsExactly(new Answer(PreHighSheet.READING, 1, 2, 2),
        new Answer(PreHighSheet.READING, 2, 0, 2), new Answer(PreHighSheet.WORD, 1, 0, 2));
    assertThat(sheet.answers().get(0).correct()).isTrue();
  }

  @Test
  @DisplayName("given 어법 20문항을 모두 ①로 푼 응시 when 답안지를 만들면 then 3부, 시험 이름이 회차, 20문항")
  void grammar_finished() throws Exception {
    // given
    var exam = new PreHighGrammarBank(new ObjectMapper()).get("1-1");
    var attempt = new PreHighGrammarAttempt(exam, START);
    PreHighGrammarAttempt.State state = attempt.act("state", 0, 0, START);
    assertThat(PreHighSheet.of("1-1", attempt, state, START)).isNull();
    for (int n = 1; n <= exam.questions().size(); n++) state = attempt.act("answer", n, 1, START.plusSeconds(n));
    // when
    var sheet = PreHighSheet.of("1-1", attempt, state, START.plusSeconds(30));
    // then
    assertThat(sheet.part()).isEqualTo(3);
    assertThat(sheet.round()).isEqualTo("1-1");
    assertThat(sheet.answers()).hasSize(20).allMatch(a -> a.section().equals(PreHighSheet.GRAMMAR) && a.chosen() == 1);
    assertThat(sheet.answers().get(0).answer()).isEqualTo(exam.questions().get(0).answer());
  }

  @Test
  @DisplayName("given 어휘 50문항을 끝낸 응시 when 답안지를 만들면 then 4·7부 어휘(VOCAB), 푼 시간은 모름(null)")
  void vocabulary_finished() throws Exception {
    // given
    var questions = new PreHighVocabularyBank(new ObjectMapper()).get(7, 2);
    var attempt = new PreHighVocabularyAttempt(questions, START);
    assertThat(PreHighSheet.of(7, 2, attempt, attempt.state(START), START)).isNull();
    PreHighVocabularyAttempt.State state = null;
    for (int n = 1; n <= questions.size(); n++) state = attempt.answer(n, 3, START.plusSeconds(n));
    // when
    var sheet = PreHighSheet.of(7, 2, attempt, state, START.plusSeconds(60));
    // then
    assertThat(sheet.part()).isEqualTo(7);
    assertThat(sheet.elapsedMillis()).isNull();
    assertThat(sheet.answers()).hasSize(50).allMatch(a -> a.section().equals(PreHighSheet.VOCAB) && a.chosen() == 3);
  }
}
