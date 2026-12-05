package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.*;

import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.StringTemplateResolver;

class McpConsentTemplateTest {
  @Test
  void givenScopeDescriptions_whenConsentRendered_thenEveryCheckboxHasItsDescription()
      throws Exception {
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(new StringTemplateResolver());
    var context = new Context();
    context.setVariable("scopes", List.of("studio:read", "originals:read"));
    context.setVariable(
        "scopeLabels", Map.of("studio:read", "AI AGENT 제작 자료", "originals:read", "원본 파일 외부 제공"));
    context.setVariable("clientName", "Synthetic client");
    context.setVariable("nonce", "synthetic");
    context.setVariable("adminAccount", true);
    String template =
        Files.readString(Path.of("src/main/resources/templates/studio/mcp-consent.html"));
    template =
        template.replace("<th:block th:replace=\"~{fragments/_head :: favicon}\"></th:block>", "");
    String result = engine.process(template, context);
    assertThat(result).contains("AI AGENT 제작 자료", "원본 파일 외부 제공", "Synthetic client");
  }

  private String render(List<String> scopes, List<String> codiScopes) throws Exception {
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(new StringTemplateResolver());
    var context = new Context();
    context.setVariable("scopes", scopes);
    context.setVariable("codiScopes", codiScopes);
    context.setVariable("scopeLabels", Map.of());
    context.setVariable("clientName", "Synthetic client");
    context.setVariable("nonce", "synthetic");
    context.setVariable("adminAccount", false);
    String template =
        Files.readString(Path.of("src/main/resources/templates/studio/mcp-consent.html"))
            .replace("<th:block th:replace=\"~{fragments/_head :: favicon}\"></th:block>", "");
    return engine.process(template, context);
  }

  @Test
  void givenCodiScopes_whenConsentRendered_thenOneButtonSendsThemWithConsentAndChooserIsFolded()
      throws Exception {
    // given
    var codi = List.of("coord:draft", "offline_access");
    // when
    var page = org.jsoup.Jsoup.parse(render(List.of("catalog:read", "coord:draft", "offline_access"), codi));
    // then
    var quick = page.selectFirst(".codi-quick form");
    assertThat(quick.select("input[name=scopes]").eachAttr("value")).containsExactly("coord:draft", "offline_access");
    assertThat(quick.selectFirst("input[name=sensitiveAcknowledged]").val()).isEqualTo("true");
    assertThat(quick.selectFirst("button").text()).isEqualTo("코디 연결하기");
    assertThat(page.selectFirst("details.panel").hasAttr("open")).isFalse();
    assertThat(page.selectFirst(".codi-quick-terms a").attr("href")).isEqualTo("#codiScopeDetail");
    assertThat(page.getElementById("codiScopeDetail")).isNotNull();
  }

  @Test
  void givenNoCodiScopes_whenConsentRendered_thenNoQuickButtonAndChooserIsOpen() throws Exception {
    // given
    List<String> codi = List.of();
    // when
    var page = org.jsoup.Jsoup.parse(render(List.of("catalog:read"), codi));
    // then
    assertThat(page.select(".codi-quick")).isEmpty();
    assertThat(page.selectFirst("details.panel").hasAttr("open")).isTrue();
  }
}
