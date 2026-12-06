package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

class McpConnectionGuideTemplateTest {
  private final SpringTemplateEngine engine = new SpringTemplateEngine();

  McpConnectionGuideTemplateTest() {
    var resolver = new ClassLoaderTemplateResolver();
    resolver.setPrefix("templates/");
    resolver.setSuffix(".html");
    resolver.setCharacterEncoding("UTF-8");
    engine.setTemplateResolver(resolver);
  }

  @Test
  void givenLauncher_whenRendered_thenShowStartVersionStatusLinkAndConsentInstructions() {
    // given / when
    var page = Jsoup.parse(engine.process("codi_start", new Context()));
    // then
    assertEquals("코디에게 직접 말하기", page.selectFirst("#codiStart").text());
    assertEquals(16, page.select(".codi-cards button[data-say]").size());
    assertEquals("내 일을 해주는 AI 코디", page.selectFirst(".codi-hero h1").text());
    assertTrue(page.select(".codi-hero p").isEmpty(), "슬로건 외 머리 문구 없음(홈페이지와 동일)");
    assertNotNull(page.getElementById("codiOrbit"));
    // 2026-12-05 원장 지시: Claude를 열기 전 복사한 말·붙여넣기 순서 한 화면
    assertNotNull(page.getElementById("codiHandoff"));
    assertEquals(1, page.select("#codiHandoff [data-handoff-go]").size());
    assertEquals(1, page.select("#codiHandoff [data-handoff-steps]").size());
    assertEquals(1, page.select("#codiSetup [data-setup-go]").size());
    assertTrue(page.select("#codiWorkTab, #codiGeneralTab, textarea, script[src*=codi_work_agent]").isEmpty());
    assertTrue(page.select("footer a[href=/mcp/connections]").hasText());
    assertTrue(page.select("footer").text().contains("0.4.1"));
    assertEquals(5, page.select(".codi-steps li").size());
    assertEquals("https://feel2real.co.kr/mcp", page.selectFirst(".codi-steps [data-copy-value=url]").text());
    assertEquals("F2R 코디", page.selectFirst(".codi-steps [data-copy-value=name]").text());
    assertTrue(page.text().contains("맞춤 커넥터 추가"));
    assertEquals(4, page.select(".codi-steps img[src^=/img/agents/codi/connect/step]").size());
    assertTrue(page.text().contains("비밀번호를 바꾸면 커넥터를 다시 연결하세요."));
    assertTrue(page.text().contains("코디 연결하기를 누르세요"));
  }

  @Test
  void givenThreeConnectionStates_whenRendered_thenShowSharedGuideOnlyWhereReconnectionIsDue() {
    // given
    var now = Instant.parse("2026-12-04T00:00:00Z");
    var context = new Context();
    context.setVariable("checkedAt", now);
    context.setVariable("connections", List.of(
        new McpConnectionStatus("1", "첫째", false, now, now.plus(30, ChronoUnit.DAYS)),
        new McpConnectionStatus("2", "둘째", false, now.minus(178, ChronoUnit.DAYS), now.plus(2, ChronoUnit.DAYS)),
        new McpConnectionStatus("3", "셋째", true, now, now.plus(30, ChronoUnit.DAYS))));
    // when
    var page = Jsoup.parse(engine.process("studio/mcp-connections", context));
    // then
    var cards = page.select("article.card");
    assertEquals(3, cards.size());
    assertTrue(cards.get(0).text().contains("연결됨"));
    assertTrue(cards.get(0).select(".codi-steps").isEmpty());
    assertTrue(cards.get(1).text().contains("곧 다시 연결 2일 뒤 다시 연결 필요"));
    assertTrue(cards.get(2).text().contains("끊김"));
    assertEquals(2, page.select("article .codi-steps [data-copy-connector]").size());
  }
}
