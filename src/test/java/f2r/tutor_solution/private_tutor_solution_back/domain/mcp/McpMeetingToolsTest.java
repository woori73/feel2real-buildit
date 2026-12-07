package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.meeting.CodiMeetingService;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@DisplayName("McpMeetingTools — 화상 만남 MCP 도구 목록·권한·위임")
class McpMeetingToolsTest {
  static final JsonMapper JSON = JsonMapper.builder().build();
  static final AuthenticatedPrincipal TUTOR = new AuthenticatedPrincipal(7L, "tutor", "TUTOR", "s");

  @Test
  @DisplayName("스위치가 꺼져 있으면 목록에 없고, 불러도 503")
  void disabled() {
    // given
    var service = mock(CodiMeetingService.class);
    when(service.enabled()).thenReturn(false);
    var tools = new McpMeetingTools(service);
    var identity = new McpOAuth.Identity("g", TUTOR, Set.of(McpOAuth.COORD_DRAFT));
    // when / then
    assertThat(tools.definitions()).isEmpty();
    assertThatThrownBy(() -> tools.call(identity, McpMeetingTools.CREATE, JSON.createObjectNode(), "b"))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("503");
  }

  @Test
  @DisplayName("켜져 있으면 세 도구가 나오고 coord:draft 동의가 없으면 403")
  void scopes() {
    // given
    var service = mock(CodiMeetingService.class);
    when(service.enabled()).thenReturn(true);
    var tools = new McpMeetingTools(service);
    var noScope = new McpOAuth.Identity("g", TUTOR, Set.of());
    // when / then
    assertThat(tools.definitions()).extracting(t -> t.get("name"))
        .containsExactly("f2r_meeting_create", "f2r_meeting_status", "f2r_meeting_finish");
    assertThat(tools.handles("f2r_meeting_finish")).isTrue();
    assertThatThrownBy(() -> tools.call(noScope, McpMeetingTools.STATUS, JSON.createObjectNode(), "b"))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("403");
  }

  @Test
  @DisplayName("만남 잡기는 인자를 그대로 서비스에 넘긴다")
  void create() {
    // given
    var service = mock(CodiMeetingService.class);
    when(service.enabled()).thenReturn(true);
    when(service.create(eq(TUTOR), any(), eq("https://f2r"))).thenAnswer(i -> {
      CodiMeetingService.CreateCommand c = i.getArgument(1);
      return Map.of("title", c.title(), "studentId", c.studentId(), "startsAt", c.startsAt());
    });
    var tools = new McpMeetingTools(service);
    var identity = new McpOAuth.Identity("g", TUTOR, Set.of(McpOAuth.COORD_DRAFT));
    var args = JSON.createObjectNode().put("title", "영어 화상 수업").put("startsAt", "2026-12-08T16:00").put("studentId", 11);
    // when
    @SuppressWarnings("unchecked")
    var result = (Map<String, Object>) tools.call(identity, McpMeetingTools.CREATE, args, "https://f2r");
    // then
    assertThat(result).containsEntry("title", "영어 화상 수업").containsEntry("studentId", 11L);
  }
}
