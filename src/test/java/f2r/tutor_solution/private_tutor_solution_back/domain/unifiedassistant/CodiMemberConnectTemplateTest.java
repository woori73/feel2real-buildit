package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTaxCalendar;
import f2r.tutor_solution.private_tutor_solution_back.domain.govsupport.SmallBizSupport2027;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.*;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.StringTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;

class CodiMemberConnectTemplateTest {
  @Test
  void givenMemberAddress_whenGuideRendered_thenConnectLinksCarryNameAndAddress() throws Exception {
    // given: 회원 첫 화면의 몸통
    var page = Files.readString(Path.of("src/main/resources/templates/codi_member_home.html"));
    var box = org.jsoup.Jsoup.parse(page).body().html();
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(new StringTemplateResolver());
    var servlet = new MockServletContext();
    var exchange = JakartaServletWebApplication.buildApplication(servlet)
        .buildExchange(new MockHttpServletRequest(servlet), new MockHttpServletResponse());
    String address = "https://feel2real.co.kr/mcp/jipijigi";

    // when
    var out = org.jsoup.Jsoup.parse(engine.process(box, new WebContext(exchange, java.util.Locale.KOREA,
        Map.of("mcpUrl", address, "memberPhone", false, "thanks", true, "left", ""))));
    var links = out.select("a.codi-member-go").eachAttr("href").stream()
        .map(h -> URLDecoder.decode(h, StandardCharsets.UTF_8)).toList();

    // then
    assertThat(links).containsExactly(
        "https://play.google.com/store/apps/details?id=com.facebook.aura",
        "https://gemini.google.com/customize/connectors?mcp_url=" + address,
        "https://claude.ai/customize/connectors?modal=add-custom-connector&connectorName=F2R 지피지기&connectorUrl=" + address,
        "https://chatgpt.com/plugins");
    assertThat(out.getElementById("codiMuseAsk").text()).contains("F2R 지피지기", address);
    // 뮤즈는 이 값을 직접 넣어야 연결된다. 서버에 등록된 값과 같아야 한다.
    assertThat(Files.readString(Path.of("src/main/resources/db/migration/V1215__mcp_meta_ai_client.sql")))
        .contains("'" + out.getElementById("codiMuseId").text() + "'");
  }

  @Test
  void givenMemberApp_whenReadingFirstScreen_thenNoHomepageLinksAndOnlyCafeRemains() throws Exception {
    // given: 원장 지시 2026-12-27 「뉴스타트 연결링크는 모두 없애고, 카페 연결만 남기기」
    var page = org.jsoup.Jsoup.parse(Files.readString(Path.of("src/main/resources/templates/codi_member_home.html")));
    // when
    var links = page.select("a[href]").eachAttr("href");
    // then
    assertThat(links).noneMatch(href -> href.startsWith("/newstart")).contains("https://cafe.naver.com/newhopero");
    assertThat(links.stream().filter(href -> href.startsWith("/")).toList())
        .allMatch(href -> href.startsWith("/codi") || href.equals("/points?from=debt") || href.equals("/policies/privacy?from=debt")
            || href.equals("/download/newstart") || href.startsWith("/auth/naver/start"));
    assertThat(page.select(".cmh-tabs a").eachAttr("data-tab")).containsExactly("home", "help", "debt", "talk", "me");
  }

  @Test
  void givenMemberAndOwner_whenChatRendered_thenMemberSeesDebtAppAndOwnerSeesCodi() throws Exception {
    // given: 대화 화면은 하나를 함께 쓴다. 원장 화면에는 member 값이 없을 수 있다(있어야만 열리면 503이 난다).
    var page = Files.readString(Path.of("src/main/resources/templates/codi_chat.html"));
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(new StringTemplateResolver());
    var servlet = new MockServletContext();
    // 요청마다 새로 만든다: 같은 요청을 다시 쓰면 앞에서 넣은 member 값이 남는다.
    java.util.function.Supplier<org.thymeleaf.web.IWebExchange> request = () -> JakartaServletWebApplication.buildApplication(servlet)
        .buildExchange(new MockHttpServletRequest(servlet), new MockHttpServletResponse());

    // when
    var member = org.jsoup.Jsoup.parse(engine.process(page, new WebContext(request.get(), java.util.Locale.KOREA, Map.of("member", true, "personal", true))));
    var owner = org.jsoup.Jsoup.parse(engine.process(page, new WebContext(request.get(), java.util.Locale.KOREA, Map.of("personal", false))));

    // then
    assertThat(member.title()).isEqualTo("F2R 지피지기");
    assertThat(member.select(".codi-bar h1").text()).isEqualTo("F2R 지피지기");
    assertThat(member.select(".codi-bar a[href=/codi/in]").text()).isEqualTo("‹ 뒤로");
    assertThat(member.getElementById("codiFace")).isNull();
    // 해외 AI 회사 안내는 「자세히」를 눌러야 보이고(원장 2026-12-27), 학원 이야기는 없다
    var more = member.selectFirst("details.codi-member-note");
    assertThat(more.hasAttr("open")).isFalse();
    assertThat(more.selectFirst("summary").text()).isEqualTo("주민번호·계좌번호는 쓰지 마세요. 자세히");
    assertThat(more.text()).contains("미국 AI 회사").doesNotContain("학원", "학생");
    assertThat(owner.title()).isEqualTo("F2R 코디");
    assertThat(owner.select(".codi-bar h1").text()).isEqualTo("코디");
    assertThat(owner.getElementById("codiFace")).isNotNull();
    assertThat(owner.select("a[href=/codi/in]")).isEmpty();
  }

  @Test
  void givenNewYear_whenMemberHomeRendered_thenSupportsAndTaxDatesAreInsideTheApp() throws Exception {
    // given: 1월 2일, 회원 첫 화면
    var page = org.jsoup.Jsoup.parse(Files.readString(Path.of("src/main/resources/templates/codi_member_home.html"))).body().html();
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(new StringTemplateResolver());
    var servlet = new MockServletContext();
    var exchange = JakartaServletWebApplication.buildApplication(servlet).buildExchange(new MockHttpServletRequest(servlet), new MockHttpServletResponse());
    var today = java.time.LocalDate.of(2027, 1, 2);
    var values = new java.util.HashMap<String, Object>(Map.of("mcpUrl", "x", "memberPhone", false, "thanks", false, "left", "", "today", today));
    values.put("supports", SmallBizSupport2027.firstFor(SmallBizSupport2027.supports(), "희망리턴패키지"));
    values.put("loans", SmallBizSupport2027.firstFor(SmallBizSupport2027.loans(), "재도전 특별자금"));
    values.put("nextSupport", SmallBizSupport2027.next(today));
    values.put("taxDates", new EasyTaxCalendar().shop(today));

    // when
    var out = org.jsoup.Jsoup.parse(engine.process(page, new WebContext(exchange, java.util.Locale.KOREA, values)));

    // then
    assertThat(out.select("a[href=#support] small").text()).isEqualTo("대환대출 1월 4일 시작 · 2일 남음");
    var rows = out.select("[data-view=support] details");
    assertThat(rows).hasSize(SmallBizSupport2027.supports().size() + SmallBizSupport2027.loans().size());
    assertThat(rows.getFirst().text()).contains("희망리턴패키지", "새출발기금 약정자 전용");
    assertThat(rows.get(SmallBizSupport2027.supports().size()).text()).contains("재도전 특별자금", "1월 11일 시작");
    assertThat(rows.select("button[data-support-ask]").eachAttr("data-name")).doesNotContain("").hasSize(rows.size());
    assertThat(out.select("#taxList li").getFirst().text()).contains("1월 11일", "원천세", "직원 있음");
    assertThat(out.select("#taxList li[data-who=general]").getFirst().text()).contains("1월 25일", "부가세 신고");
  }
}
