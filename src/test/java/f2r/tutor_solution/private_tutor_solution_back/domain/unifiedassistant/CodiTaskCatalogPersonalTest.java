package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class CodiTaskCatalogPersonalTest {
  private static CodiTaskCatalog.Card card(String chip, String title, List<String> tools, String connect) {
    return new CodiTaskCatalog.Card("c", chip, title, "", "", tools, connect);
  }

  @Test void givenGeneralCard_whenPersonalUser_thenShown() {
    // given
    var memo = card("기억", "기억해 둘 일 정리", List.of("f2r_person_memory_prepare"), "READY");
    // when / then
    assertThat(CodiTaskCatalog.personalCard(memo)).isTrue();
  }

  @Test void givenAcademyToolWordOrUnreadyCard_whenPersonalUser_thenHidden() {
    // given
    var academyTool = card("출결", "오늘 출결", List.of("f2r_attendance_mark"), "READY");
    var academyWord = card("기억", "학생 상담 기억", List.of("f2r_person_memory_prepare"), "READY");
    var notReady = card("기억", "기억해 둘 일", List.of("f2r_person_memory_prepare"), "SOON");
    // when / then
    assertThat(CodiTaskCatalog.personalCard(academyTool)).isFalse();
    assertThat(CodiTaskCatalog.personalCard(academyWord)).isFalse();
    assertThat(CodiTaskCatalog.personalCard(notReady)).isFalse();
  }
}
