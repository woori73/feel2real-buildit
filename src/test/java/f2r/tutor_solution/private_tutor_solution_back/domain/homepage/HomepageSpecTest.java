package f2r.tutor_solution.private_tutor_solution_back.domain.homepage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class HomepageSpecTest {
  static final String T1 = "1".repeat(32), T2 = "2".repeat(32), T3 = "3".repeat(32);

  static HomepageSpec sample() {
    return HomepageSpec.checked(new HomepageSpec("NOTE", "NAVY", "틀린 문제는\n다시 읽습니다", "다시", "견본동에서 한 반 4명씩 가르칩니다.", T1, List.of("faq", "steps"),
        "수업", List.of(new HomepageSpec.Program("중등부", "내신 수학", "교과서부터")), "이렇게", List.of(new HomepageSpec.Step("먼저 풉니다", "혼자", T2)),
        "원장이 가르칩니다", "", "", List.of("견본대 수학과"), List.of(new HomepageSpec.Info("교습비", "월 28만원")), List.of(new HomepageSpec.Faq("언제 하나요?", "월수금")),
        List.of(T3), "02-000-0000", "신고 제1호", "sample-math"));
  }

  @Test
  void givenGoodPage_whenSavedAndRead_thenSameAndEveryPartHasAPlace() {
    // given
    var spec = sample();
    // when
    var again = HomepageSpec.read(spec.json());
    // then
    assertThat(again).isEqualTo(spec);
    assertThat(again.order()).containsExactly("faq", "steps", "programs", "teacher", "info");
    assertThat(again.placed()).containsExactlyInAnyOrder(T1, T2);
  }

  @Test
  void givenWrongValues_whenChecked_thenOnlySafeOnesRemain() {
    // given
    var s = sample();
    var odd = new HomepageSpec("NEON", "url(x)", s.title(), "없는 말", s.lead(), "../../etc/passwd", List.of("script"), s.programsTitle(), null, s.stepsTitle(), null, "", "", "javascript:1",
        null, null, null, List.of("x"), "<b>02</b>", "", "../admin");
    // when
    var safe = HomepageSpec.checked(odd);
    // then
    assertThat(safe.look()).isEqualTo("NOTE");
    assertThat(safe.color()).isEqualTo("NAVY");
    assertThat(List.of(safe.mark(), safe.heroPhoto(), safe.teacherPhoto(), safe.address())).containsOnly("");
    assertThat(safe.phone()).isEqualTo("02");
    assertThat(safe.gallery()).isEmpty();
  }

  @Test
  void givenMissingOrTooLong_whenRead_thenRefused() {
    // given / when / then
    assertThatThrownBy(() -> HomepageSpec.read("{\"title\":\"\",\"lead\":\"a\"}")).hasMessageContaining("큰 제목");
    assertThatThrownBy(() -> HomepageSpec.read("{\"title\":\"" + "가".repeat(61) + "\",\"lead\":\"a\"}")).hasMessageContaining("60자");
    assertThatThrownBy(() -> HomepageSpec.read("아니오")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> HomepageSpec.read(null)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void givenPage_whenDressed_thenOnlyLookChanges() {
    // given
    var s = sample();
    // when
    var d = s.dressed("POSTER", null);
    // then
    assertThat(d.look()).isEqualTo("POSTER");
    assertThat(d.color()).isEqualTo("NAVY");
    assertThat(d.words()).isEqualTo(s.words());
  }
}
