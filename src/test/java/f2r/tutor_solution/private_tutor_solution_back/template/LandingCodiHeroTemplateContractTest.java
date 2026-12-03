package f2r.tutor_solution.private_tutor_solution_back.template;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 홈 첫 화면 계약(2026-12-03 원장 선택 시안 C2, F2R 코디 디자인 시스템).
 * 주인공은 새싹 코디(무대 한가운데), 세븐은 뒤 배경, 말풍선·상태창은 보조, 상태창 숫자는 실증 구역의 실제 기록과 같다.
 */
class LandingCodiHeroTemplateContractTest {

  private static String read(String path) throws IOException {
    try (InputStream in = LandingCodiHeroTemplateContractTest.class.getClassLoader().getResourceAsStream(path)) {
      assertThat(in).as(path).isNotNull();
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  @Test
  @DisplayName("given 홈 템플릿 when 첫 화면을 보면 then 무대가 글보다 먼저 오고, 코디가 말풍선과 상태창 사이 한가운데 있고, 세븐은 장식(aria-hidden) 배경이다")
  void givenHome_whenHeroRead_thenCodiIsCenterStageAndSevenIsBackground() throws IOException {
    // given
    String html = read("templates/public/landing_codi.html");
    // when
    String hero = html.substring(html.indexOf("id=\"coordinator\""), html.indexOf("id=\"how\""));
    // then
    assertThat(hero.indexOf("class=\"f2r-stage\"")).isLessThan(hero.indexOf("id=\"hero-title\""));
    int talk = hero.indexOf("class=\"f2r-stage-talk\"");
    int codi = hero.indexOf("class=\"f2r-stage-codi\"");
    int status = hero.indexOf("class=\"f2r-status\"");
    assertThat(talk).isPositive().isLessThan(codi);
    assertThat(codi).isLessThan(status);
    assertThat(hero).contains("<div class=\"f2r-hero-seven\" aria-hidden=\"true\">", "alt=\"F2R 코디\"");
    assertThat(hero.indexOf("f2r-hero-seven")).isLessThan(hero.indexOf("f2r-hero-grid"));
  }

  @Test
  @DisplayName("given 첫 화면 상태창·말풍선 when 숫자를 보면 then 상태창 숫자는 실증 구역 기록과 같고, 화면 어디에도 「예시」라는 말이 없다(2026-12-03 원장 지시)")
  void givenHero_whenNumbersRead_thenStatusMatchesProofAndExampleIsMarked() throws IOException {
    // given
    String html = read("templates/public/landing_codi.html");
    // when
    String hero = html.substring(html.indexOf("id=\"coordinator\""), html.indexOf("id=\"how\""));
    String proof = html.substring(html.indexOf("id=\"proof\""), html.indexOf("id=\"students\""));
    // then
    assertThat(hero).contains("<dd>2<small>분</small></dd>", "<dd>93~97<small>%</small></dd>", "<dd>5<small>분</small></dd>");
    assertThat(html).doesNotContain("예시");
    assertThat(proof).contains("<dd>2<small>분</small></dd>", "<dd>93~97<small>%</small></dd>", "<dd>5<small>분</small></dd>");
  }

  @Test
  @DisplayName("given 홈 CSS when 디자인 시스템 적용분을 보면 then 토큰 값과 코디 우선 규칙(z-index), 밝은 종이 바탕, Pretendard 글꼴이 있다")
  void givenHomeCss_whenRead_thenDesignSystemTokensAndCodiRulesExist() throws IOException {
    // given
    String css = read("static/css/f2r_home.css");
    String html = read("templates/public/landing_codi.html");
    // when / then
    assertThat(css).contains("--bg-000: #0b1418", "--holo: #3fe0d0", "--action: #1a7a6a", "--lamp: #f2b866",
        ".f2r-hero .f2r-stage-codi { z-index: 2;", ".f2r-hero-seven { position: absolute; inset: 0; z-index: 0;",
        "--paper-000: #fafbf7", ".f2r-header { background: #fff;", ".f2r-proof { background: var(--paper-200);");
    assertThat(html).contains("orioncactus/pretendard@v1.3.9/dist/web/variable/pretendardvariable-dynamic-subset.min.css");
  }
}
