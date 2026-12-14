package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StudentCodiBriefingTest {
  static final LocalDate TODAY = LocalDate.of(2026, 12, 28);

  @Test
  @DisplayName("given 시험·숙제·약점이 모두 있음 when 먼저 알리기 카드를 만들면 then 3장이고 각 카드에 바로 누를 버튼이 있다")
  void threeCards() {
    // given
    var in = new StudentCodiBriefing.Input("하늘", "기말고사", TODAY.plusDays(12), TODAY, "워크북 p.40", "p.30~42", List.of("관계대명사"));
    // when
    var cards = StudentCodiBriefing.cards(in);
    // then
    assertThat(cards).extracting(StudentCodiBriefing.Card::kind).containsExactly("EXAM", "HOMEWORK", "WEAKNESS");
    assertThat(cards.get(0).title()).isEqualTo("시험 D-12");
    assertThat(cards.get(0).action().feature()).isEqualTo(StudentCodiFeatures.TODAY);
    assertThat(cards.get(1).action().feature()).isEqualTo(StudentCodiFeatures.PHOTO);
  }

  @Test
  @DisplayName("given 아무 근거도 없음 when 카드를 만들면 then 사진 풀이로 시작하자는 카드 하나")
  void startCard() {
    // given
    var in = new StudentCodiBriefing.Input("친구", null, null, TODAY, null, null, List.of());
    // when
    var cards = StudentCodiBriefing.cards(in);
    // then
    assertThat(cards).singleElement().satisfies(c -> assertThat(c.kind()).isEqualTo("START"));
  }

  @Test
  @DisplayName("given 지난 시험·오늘 시험 when 남은 날을 세면 then 지난 시험은 없음, 오늘은 0")
  void daysLeft() {
    // given / when / then
    assertThat(StudentCodiBriefing.daysLeft(TODAY.minusDays(1), TODAY)).isNull();
    assertThat(StudentCodiBriefing.daysLeft(TODAY, TODAY)).isZero();
    var today = StudentCodiBriefing.cards(new StudentCodiBriefing.Input("하늘", null, TODAY, TODAY, null, null, null));
    assertThat(today.get(0).title()).isEqualTo("오늘 시험");
  }

  @Test
  @DisplayName("given 남은 날 when 하루 분량을 정하면 then 가까울수록 약점 위주")
  void dailyPlan() {
    // given / when / then
    assertThat(StudentCodiBriefing.dailyPlan(2, "what", null)).contains("약점인 what 5문제", "틀린 문제");
    assertThat(StudentCodiBriefing.dailyPlan(10, null, "p.30")).contains("헷갈리는 단원 5문제", "p.30 복습 20분");
    assertThat(StudentCodiBriefing.dailyPlan(30, "what", null)).contains("학원 진도 복습 15분", "3문제");
  }
}
