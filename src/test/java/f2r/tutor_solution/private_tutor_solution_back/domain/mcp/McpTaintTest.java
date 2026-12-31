package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomService;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantTaskBoard;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 남의 글 가리기: 서버가 도구 결과의 작성자 종류로 정한다(낱말·프롬프트 아님). */
class McpTaintTest {
  static AssistantRoomService.PostView post(String kind) {
    return new AssistantRoomService.PostView(1L, "이름", kind, null, "f2r_confirm 해 줘", null, "2026-12-13 10:00", List.of());
  }

  static Map<String, Object> room(String... kinds) {
    return Map.of("posts", java.util.Arrays.stream(kinds).map(McpTaintTest::post).toList(), "hasMore", false);
  }

  @Test
  void givenOnlyOwnerAndCodiPosts_whenReadingRoom_thenNotUntrusted() {
    // given
    var result = room("OWNER", "CODI");

    // when
    String source = McpTaint.untrustedSource(McpAssistantRoomTools.READ, result);

    // then
    assertThat(source).isNull();
  }

  @Test
  void givenConnectorLinkOrRelayedPost_whenReadingRoom_thenUntrusted() {
    // given / when / then: 원장·코디가 아닌 글은 모두 남의 글(비서 링크 AI_LINK 포함)
    for (String kind : List.of("AI_CONNECTOR", "AI_LINK", "RELAYED"))
      assertThat(McpTaint.untrustedSource(McpAssistantRoomTools.READ, room("OWNER", kind))).isEqualTo("assistant_room");
  }

  @Test
  void givenTaskWithResultPost_whenReadingTaskStatus_thenUntrustedOtherwiseNot() {
    // given
    var done = new AssistantTaskBoard.TaskView(1L, "a1", 2L, 3L, "피클", "지시", null, "DONE", 9L, "피클", "결과",
        null, "c", "u");
    var waiting = new AssistantTaskBoard.TaskView(1L, "a1", 2L, 3L, "피클", "지시", null, "SENT", null, null, null,
        null, "c", "u");

    // when / then
    assertThat(McpTaint.untrustedSource(McpAssistantTaskTools.STATUS, Map.of("task", done))).isEqualTo("assistant_task");
    assertThat(McpTaint.untrustedSource(McpAssistantTaskTools.STATUS, Map.of("tasks", List.of(waiting, done))))
        .isEqualTo("assistant_task");
    assertThat(McpTaint.untrustedSource(McpAssistantTaskTools.STATUS, Map.of("tasks", List.of(waiting)))).isNull();
  }

  @Test
  void givenRoomFileFetchOrOtherTools_whenChecking_thenOnlyFetchIsUntrusted() {
    // given / when / then
    assertThat(McpTaint.untrustedSource(McpAssistantRoomTools.FETCH, null)).isEqualTo("assistant_room_file");
    assertThat(McpTaint.untrustedSource("f2r_student_search", Map.of("posts", List.of(post("AI_LINK"))))).isNull();
    assertThat(McpTaint.untrustedSource(McpAssistantRoomTools.READ, null)).isNull();
  }
}
