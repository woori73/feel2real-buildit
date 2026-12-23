package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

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
        Map.of("mcpUrl", address, "memberPhone", false))));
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
}
