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
  void givenPcConnection_whenConsentRendered_thenButtonSaysPcConnect() throws Exception {
    // given
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(new StringTemplateResolver());
    var context = new Context();
    context.setVariables(Map.of("scopes", List.of("coord:draft", "offline_access"), "scopeLabels", Map.of(),
        "codiScopes", List.of("coord:draft", "offline_access"), "clientName", "ChatGPT", "nonce", "synthetic",
        "adminAccount", true, "pc", true));
    String template = Files.readString(Path.of("src/main/resources/templates/studio/mcp-consent.html"))
        .replace("<th:block th:replace=\"~{fragments/_head :: favicon}\"></th:block>", "");
    // when
    var page = org.jsoup.Jsoup.parse(engine.process(template, context));
    // then
    assertThat(page.selectFirst(".codi-quick button").text()).isEqualTo("PC 연결하기");
    assertThat(page.selectFirst("details.panel").hasAttr("open")).isFalse();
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

  @Test
  void givenCheckedScopes_whenConsentRendered_thenOnlyThoseCheckboxesArePreChecked() throws Exception {
    // given: 요청은 studio:read 하나지만 화면에는 허용 가능한 범위가 모두 나온다
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(new StringTemplateResolver());
    var context = new Context();
    context.setVariable("scopes", List.of("catalog:read", "studio:read", "coord:draft", "offline_access"));
    context.setVariable("checkedScopes", Set.of("studio:read", "offline_access"));
    context.setVariable("codiScopes", List.of());
    context.setVariable("scopeLabels", Map.of());
    context.setVariable("clientName", "Synthetic client");
    context.setVariable("nonce", "synthetic");
    context.setVariable("adminAccount", false);
    String template =
        Files.readString(Path.of("src/main/resources/templates/studio/mcp-consent.html"))
            .replace("<th:block th:replace=\"~{fragments/_head :: favicon}\"></th:block>", "");

    // when
    var page = org.jsoup.Jsoup.parse(engine.process(template, context));

    // then
    var boxes = page.select("input[type=checkbox][name=scopes]");
    assertThat(boxes.eachAttr("value")).containsExactly("catalog:read", "studio:read", "coord:draft", "offline_access");
    assertThat(boxes.select("[checked]").eachAttr("value")).containsExactly("studio:read", "offline_access");
  }

  @Test
  void givenOutsideClientWithoutCodiPreset_whenConsentRendered_thenNoQuickButtonListOpenAndRequestedPreChecked()
      throws Exception {
    // given: Muse 같은 외부 비서 — 컨트롤러가 codiScopes를 비워 넘긴다
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(new StringTemplateResolver());
    var context = new Context();
    context.setVariable("scopes", List.of("catalog:read", "studio:read", "coord:draft", "offline_access"));
    context.setVariable("checkedScopes", Set.of("studio:read", "offline_access"));
    context.setVariable("codiScopes", List.of());
    context.setVariable("scopeLabels", Map.of());
    context.setVariable("clientName", "Synthetic outside assistant");
    context.setVariable("nonce", "synthetic");
    context.setVariable("adminAccount", false);
    String template =
        Files.readString(Path.of("src/main/resources/templates/studio/mcp-consent.html"))
            .replace("<th:block th:replace=\"~{fragments/_head :: favicon}\"></th:block>", "");

    // when
    var page = org.jsoup.Jsoup.parse(engine.process(template, context));

    // then
    assertThat(page.select(".codi-quick")).isEmpty();
    assertThat(page.text()).doesNotContain("코디 연결하기");
    assertThat(page.selectFirst("details#codiScopeDetail").hasAttr("open")).isTrue();
    assertThat(page.select("input[type=checkbox][name=scopes]").eachAttr("value")).hasSize(4);
    assertThat(page.select("input[type=checkbox][name=scopes][checked]").eachAttr("value"))
        .containsExactly("studio:read", "offline_access");
  }

  @Test
  void givenMemberScopes_whenConsentRendered_thenOnlyReadOnlyButtonAndChooserFolded() throws Exception {
    // given
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(new StringTemplateResolver());
    var context = new Context();
    context.setVariable("scopes", List.of("catalog:read", "newstart:read", "offline_access"));
    context.setVariable("memberScopes", List.of("newstart:read", "offline_access"));
    context.setVariable("codiScopes", List.of("catalog:read"));
    context.setVariable("scopeLabels", Map.of());
    context.setVariable("clientName", "Synthetic client");
    context.setVariable("nonce", "synthetic");
    context.setVariable("adminAccount", false);
    String template = Files.readString(Path.of("src/main/resources/templates/studio/mcp-consent.html"))
        .replace("<th:block th:replace=\"~{fragments/_head :: favicon}\"></th:block>", "");
    // when
    var page = org.jsoup.Jsoup.parse(engine.process(template, context));
    // then
    assertThat(page.select(".codi-quick form")).hasSize(1);
    assertThat(page.select(".codi-quick input[name=scopes]").eachAttr("value")).containsExactly("newstart:read", "offline_access");
    assertThat(page.selectFirst(".codi-quick button").text()).isEqualTo("지피지기 연결하기");
    assertThat(page.selectFirst("details").hasAttr("open")).isFalse();
    // 코디 손을 열어 준 회원에게도 체크하지 않은 칸으로만 묻는다
    context.setVariable("memberScopes", List.of("newstart:read", "phone:member", "offline_access"));
    var hand = org.jsoup.Jsoup.parse(engine.process(template, context));
    assertThat(hand.select(".codi-quick input[type=hidden][name=scopes]").eachAttr("value")).containsExactly("newstart:read", "offline_access");
    assertThat(hand.select(".codi-quick input[type=checkbox]").eachAttr("value")).containsExactly("phone:member");
    assertThat(hand.select(".codi-quick input[checked]")).isEmpty();
  }

  private org.jsoup.nodes.Document jipijigi(List<String> memberScopes) throws Exception {
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(new StringTemplateResolver());
    var context = new Context();
    context.setVariable("jipijigi", true);
    context.setVariable("serverName", "F2R 지피지기");
    context.setVariable("scopes", List.of("catalog:read", "newstart:read", "offline_access"));
    context.setVariable("memberScopes", memberScopes);
    context.setVariable("codiScopes", List.of());
    context.setVariable("scopeLabels", Map.of());
    context.setVariable("clientName", "Synthetic client");
    context.setVariable("nonce", "synthetic");
    context.setVariable("adminAccount", true);
    return org.jsoup.Jsoup.parse(engine.process(
        Files.readString(Path.of("src/main/resources/templates/studio/mcp-consent.html"))
            .replace("<th:block th:replace=\"~{fragments/_head :: favicon}\"></th:block>", ""), context));
  }

  @Test
  void givenJipijigiAddress_whenConsentRendered_thenOneButtonWithoutChooser() throws Exception {
    // given / when
    var page = jipijigi(List.of("newstart:read", "offline_access"));

    // then
    assertThat(page.selectFirst("h1").text()).isEqualTo("F2R 지피지기");
    assertThat(page.selectFirst(".hero").text()).contains("지피지기를 연결합니다");
    assertThat(page.selectFirst(".codi-quick-go").text()).isEqualTo("지피지기 연결하기");
    assertThat(page.select("input[name=scopes]").eachAttr("value")).containsExactly("newstart:read", "offline_access");
    assertThat(page.select("input[name=sensitiveAcknowledged]")).hasSize(1);
    assertThat(page.getElementById("codiScopeDetail")).isNull();
  }

  @Test
  void givenNonMemberAtJipijigiAddress_whenConsentRendered_thenMemberCheckIsExplained() throws Exception {
    // given / when
    var page = jipijigi(List.of());

    // then
    assertThat(page.select(".codi-quick-go")).isEmpty();
    assertThat(page.select("a[href=/newstart/thanks-guide]")).hasSize(1);
  }
}
