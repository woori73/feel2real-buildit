package f2r.tutor_solution.private_tutor_solution_back.domain.easy.attendancenotice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpOAuth;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ExtendedModelMap;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

class AttendanceNoticeControllerTest {

  @Test
  @DisplayName("given 등원 기록 when 알림 화면을 열면 then 문구·카톡 버튼·키를 그리고 캐시하지 않는다")
  void rendersNoticePage() {
    // given
    var notice = mock(AttendanceNotice.class);
    var oauth = mock(McpOAuth.class);
    var tutor = new AuthenticatedPrincipal(5L, "tutor", "TUTOR");
    when(notice.view(tutor, 3L)).thenReturn(new AttendanceNotice.View("가나다", "등원", "[가짜학원] 가나다 학생이 도착<script>"));
    when(oauth.base()).thenReturn("https://f2r.test");
    var controller = new AttendanceNoticeController(notice, oauth, " js-key ");
    var model = new ExtendedModelMap();
    var response = new MockHttpServletResponse();
    // when
    String view = controller.page(3L, tutor, model, response);
    var resolver = new ClassLoaderTemplateResolver();
    resolver.setPrefix("templates/");
    resolver.setSuffix(".html");
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(resolver);
    var doc = Jsoup.parse(engine.process(view, new Context(java.util.Locale.KOREAN, model)));
    // then
    assertThat(view).isEqualTo("easy/attendance_notice");
    assertThat(response.getHeader("Cache-Control")).isEqualTo("private, no-store");
    assertThat(doc.selectFirst("h1").text()).isEqualTo("등원 알림 보내기");
    assertThat(doc.getElementById("noticeText").text()).isEqualTo("[가짜학원] 가나다 학생이 도착<script>");
    assertThat(doc.select("textarea script")).isEmpty();
    assertThat(doc.body().attr("data-kakao-key")).isEqualTo("js-key");
    assertThat(doc.body().attr("data-url")).isEqualTo("https://f2r.test");
    assertThat(doc.getElementById("noticeKakao").text()).isEqualTo("카톡으로 보내기");
  }
}
