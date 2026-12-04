package f2r.tutor_solution.private_tutor_solution_back.template;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 홈 글자 크기(2026-12-04 원장 지시). 첫 화면 큰 제목 크기(최대 4.2rem)는 .f2r-hero h1에만 쓴다.
 * 섹션 라벨(.f2r-kicker)·버튼·메뉴·「자세히 보기」가 제목 크기로 커지던 쉼표 버그(#1357)를 막는다.
 */
class HomeFontSizeCssContractTest {

  private static String read(String path) throws IOException {
    try (InputStream in = HomeFontSizeCssContractTest.class.getClassLoader().getResourceAsStream(path)) {
      assertThat(in).as(path).isNotNull();
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  @Test
  @DisplayName("given 홈 CSS when 제목 크기 규칙을 보면 then 큰 글자 크기는 첫 화면 제목에만 있고 라벨·버튼 묶음에는 크기가 없다")
  void givenHomeCss_whenHeroSizeRuleRead_thenOnlyHeroTitleIsLarge() throws IOException {
    // given
    String css = read("static/css/f2r_home.css");
    // when
    String groupRule = css.substring(css.indexOf(".f2r-label, .f2r-kicker {"));
    groupRule = groupRule.substring(0, groupRule.indexOf('}'));
    // then
    assertThat(groupRule).doesNotContain("font-size");
    assertThat(css).doesNotContain(".f2r-kicker,\n.f2r-hero h1")
        .contains(".f2r-hero h1 { line-height: 1.18; font-size: clamp(2.3rem, 5.6vw, 4.2rem); }");
  }
}
