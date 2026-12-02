package f2r.tutor_solution.private_tutor_solution_back.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doReturn;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.web.servlet.handler.SimpleUrlHandlerMapping;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

class LoginRedirectCountsTest {

  @Test
  void givenPrivateRouteValuesAndTwoKstDates_whenAggregating_thenKeepsOnlyPatternsFromSevenDates() {
    // given
    var views = mock(SimpleUrlHandlerMapping.class);
    doReturn(Map.of("/report/{token}", new Object(), "/dashboard", new Object())).when(views).getUrlMap();
    var factory = new StaticListableBeanFactory(Map.of("view", views));
    var clock = new TestClock();
    var counts = new LoginRedirectCounts(factory.getBeanProvider(RequestMappingHandlerMapping.class),
        factory.getBeanProvider(SimpleUrlHandlerMapping.class), clock);

    // when
    counts.record("/report/private-value");
    counts.record("/report/another-value");
    counts.record("/unknown/private-value");
    clock.now = clock.now.plusSeconds(6 * 86_400);
    counts.record("/dashboard");

    // then
    assertThat(counts.counts()).containsExactlyInAnyOrderEntriesOf(
        Map.of("/report/{token}", 2L, "(경로 미등록)", 1L, "/dashboard", 1L));
    clock.now = clock.now.plusSeconds(86_400);
    assertThat(counts.counts()).containsExactlyEntriesOf(Map.of("/dashboard", 1L));
  }

  private static class TestClock extends Clock {
    Instant now = Instant.parse("2026-12-01T15:10:00Z");

    @Override public ZoneId getZone() { return ZoneId.of("Asia/Seoul"); }
    @Override public Clock withZone(ZoneId zone) { return Clock.fixed(now, zone); }
    @Override public Instant instant() { return now; }
  }
}
