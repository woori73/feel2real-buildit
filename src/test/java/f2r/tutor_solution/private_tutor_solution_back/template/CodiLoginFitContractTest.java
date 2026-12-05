package f2r.tutor_solution.private_tutor_solution_back.template;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("코디 앱 로그인 창 — 큰 글씨에서도 화면 폭 안에 표시")
class CodiLoginFitContractTest {

  private static final Path ROOT = Path.of("src/main/resources/static");

  @Test
  @DisplayName("given 코디 로그인 CSS when 읽으면 then 로그인 중 뒤 페이지를 숨기고 카드 폭을 화면 안으로 제한한다")
  void cssKeepsCardInsideViewport() throws Exception {
    // given
    String css = Files.readString(ROOT.resolve("css/account_menu.css"));

    // when & then
    assertThat(css).contains("html.codi-login-open, html.codi-login-open body { overflow: hidden; max-width: 100%; }",
        "html.codi-login-open body > :not([data-login-modal]) { display: none !important; }",
        "width: min(380px, 100%);");
  }

  @Test
  @DisplayName("given 로그인 창 스크립트 when 읽으면 then 코디 로그인을 열 때 표시를 켜고 닫을 때 끈다")
  void scriptTogglesOpenMarker() throws Exception {
    // given
    String js = Files.readString(ROOT.resolve("js/account_menu.js"));

    // when & then
    assertThat(js).contains(
        "document.documentElement.classList.toggle('codi-login-open', node.classList.contains('codi-login'));",
        "document.documentElement.classList.remove('codi-login-open');");
  }
}
