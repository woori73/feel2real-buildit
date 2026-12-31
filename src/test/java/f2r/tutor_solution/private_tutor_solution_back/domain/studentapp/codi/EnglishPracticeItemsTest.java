package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighGrammarBank;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighVocabularyBank;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 예비고1 어법·어휘 자료가 빠짐없이 연습 문항이 되고, 보기와 안내에 답이 새지 않는지. */
class EnglishPracticeItemsTest {
  static final EnglishPracticeItems ENGLISH = load();

  private static EnglishPracticeItems load() {
    try {
      var json = new ObjectMapper();
      return new EnglishPracticeItems(new PreHighGrammarBank(json), new PreHighVocabularyBank(json));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Test
  void givenBanks_whenMade_thenEveryChapterAndRoundIsThere() {
    // given / when
    var grammar = ENGLISH.items.stream().filter(i -> i.group().startsWith("en-g")).toList();
    // then: 단원마다 기본 개념 8개와 심화 개념 5개, 개념마다 두 문항
    assertThat(ENGLISH.groups).hasSize(102);
    assertThat(grammar).hasSize(10 * 13 * 2);
    for (int c = 1; c <= 10; c++) {
      String group = String.format("en-g%02d", c);
      assertThat(grammar.stream().filter(i -> i.group().equals(group) && i.level() == 2)).hasSize(16);
      assertThat(grammar.stream().filter(i -> i.group().equals(group) && i.level() == 3)).hasSize(10);
    }
    assertThat(ENGLISH.items.stream().filter(i -> i.group().startsWith("en-v4"))).hasSize(1000);
    assertThat(ENGLISH.items.stream().filter(i -> i.group().startsWith("en-v7"))).hasSize(800);
  }

  @Test
  void givenAllItems_whenChecked_thenChoicesAreSoundAndNothingLeaksTheAnswer() {
    // given
    var ids = new HashSet<String>();
    // when / then
    for (var i : ENGLISH.items) {
      assertThat(ids.add(i.id())).isTrue();
      assertThat(i.id().length()).isLessThanOrEqualTo(30);
      if (i.concepts() != null) {
        assertThat(i.concepts()).hasSize(3).doesNotHaveDuplicates().contains(i.concept());
        assertThat(i.conceptHints().keySet()).containsAll(i.concepts());
      }
      for (var t : List.of(i.main(), i.again())) {
        assertThat(t.choices()).as(i.id()).hasSize(5).doesNotHaveDuplicates();
        assertThat(t.answer()).isBetween(1, 5);
        assertThat(t.ask()).doesNotContain("$");
        String right = t.choices().get(t.answer() - 1);
        for (var s : t.slips()) {
          assertThat(s.answer()).isNotEqualTo(t.answer());
          if (i.concepts() != null) assertThat(s.say().toLowerCase()).as(i.id()).doesNotContain(right.toLowerCase());
        }
      }
      assertThat(i.main().ask()).as(i.id()).isNotEqualTo(i.again().ask());
    }
  }

  @Test
  void givenPassages_whenMade_thenShowsUnderlinedWordsAndKeepsAnswerOutOfClue() {
    // given / when
    var passages = ENGLISH.items.stream().filter(i -> i.group().startsWith("en-p")).toList();
    // then
    assertThat(passages).hasSize(6).allSatisfy(i -> {
      assertThat(i.clue()).isNotBlank().isNotEqualTo(i.first());
      for (var t : List.of(i.main(), i.again())) {
        assertThat(t.slips()).hasSize(4);
        assertThat(t.solution()).startsWith("①②③④⑤".charAt(t.answer() - 1) + " " + t.choices().get(t.answer() - 1) + " → [[");
        for (int c = 0; c < 5; c++) assertThat(t.ask()).contains("①②③④⑤".charAt(c) + " [[" + t.choices().get(c) + "]]");
      }
    });
  }

  @Test
  void givenHardGrammar_whenMade_thenAnswerRevealingReasonsAreDropped() {
    // given / when: 파이널 자료의 오답 설명은 「알맞은 표현은 …이다」로 답을 적고 있다
    var hard = ENGLISH.items.stream().filter(i -> i.group().startsWith("en-g") && i.level() == 3).toList();
    // then
    assertThat(hard).allSatisfy(i -> assertThat(i.main().slips()).isEmpty());
  }
}
