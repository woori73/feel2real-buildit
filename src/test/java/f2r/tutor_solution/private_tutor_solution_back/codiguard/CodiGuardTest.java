package f2r.tutor_solution.private_tutor_solution_back.codiguard;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CodiGuardTest {
  private static String snapshot(String section, String text) {
    return CodiGuard.MARK + "owner | " + section + "\n" + text + "\n";
  }

  private static String text(int length) {
    return "가".repeat(length);
  }

  @Test
  void givenHeadAddsProhibitionPhrase_whenComparing_thenFailsNamingSectionAndPhrase() {
    // given
    String base = snapshot("CodiMessages.RULES", text(1000) + "\n결과로 답하세요.");
    String head = snapshot("CodiMessages.RULES", text(1000) + "\n결과로 답하세요. 추측하지 마세요.");

    // when
    var result = CodiGuard.compare(base, head);

    // then
    assertThat(result.failed()).isTrue();
    assertThat(result.headCounts().get("지 마세요")).isEqualTo(1);
    assertThat(result.problems()).anyMatch(p -> p.contains("「지 마세요」 0 → 1"))
        .anyMatch(p -> p.contains("owner | CodiMessages.RULES"))
        .anyMatch(p -> p.contains("추가된 문구") && p.contains("추측하지 마세요"));
  }

  @Test
  void givenHeadAddsEnglishProhibition_whenComparing_thenFails() {
    // given
    String base = snapshot("tool x", text(1000) + "\nReads the screen.");
    String head = snapshot("tool x", text(1000) + "\nReads the screen. Do NOT tap.");

    // when
    var result = CodiGuard.compare(base, head);

    // then
    assertThat(result.failed()).isTrue();
    assertThat(result.problems()).anyMatch(p -> p.contains("「do not」"));
  }

  @Test
  void givenHeadShrinksAndRemovesRule_whenComparing_thenPasses() {
    // given
    String base = snapshot("CodiMessages.RULES", text(1000) + "\n절대 추측하지 마세요.");
    String head = snapshot("CodiMessages.RULES", text(800));

    // when
    var result = CodiGuard.compare(base, head);

    // then
    assertThat(result.failed()).isFalse();
    assertThat(result.headChars()).isLessThan(result.baseChars());
  }

  @Test
  void givenHeadGrowsOnePercent_whenComparing_thenPasses() {
    // given
    String base = snapshot("CodiMessages.CORE", text(1000));
    String head = snapshot("CodiMessages.CORE", text(1010));

    // when
    var result = CodiGuard.compare(base, head);

    // then
    assertThat(result.failed()).isFalse();
    assertThat(result.problems()).isEmpty();
  }

  @Test
  void givenHeadGrowsThreePercent_whenComparing_thenFailsNamingGrownSection() {
    // given
    String base = snapshot("CodiMessages.CORE", text(1000));
    String head = snapshot("CodiMessages.CORE", text(1030));

    // when
    var result = CodiGuard.compare(base, head);

    // then
    assertThat(result.failed()).isTrue();
    assertThat(result.problems()).anyMatch(p -> p.contains("1,000 → 1,030"))
        .anyMatch(p -> p.contains("owner | CodiMessages.CORE +30자"));
  }

  @Test
  void givenWordContainingDoNot_whenCounting_thenOnlyWholeWordsCount() {
    // given
    String head = snapshot("tool x", "Do nothing here. Never mind. don’t");

    // when
    var counts = CodiGuard.compare(head, head).headCounts();

    // then
    assertThat(counts.get("do not")).isZero();
    assertThat(counts.get("never")).isEqualTo(1);
    assertThat(counts.get("don't")).isEqualTo(1);
  }
}
