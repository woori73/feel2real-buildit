package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomService;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantTaskBoard;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 남의 글을 읽은 연결 표시: 서버가 도구 결과의 작성자 종류로 정한다(낱말·프롬프트 아님). */
class McpTaintTest {
  static final Instant T0 = Instant.parse("2026-12-13T01:00:00Z");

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

  @Test
  void givenDraftResults_whenFindingJob_thenOnlyJobWithPlanHash() {
    // given / when / then
    assertThat(McpTaint.draftJob(Map.of("jobId", "j1", "planHash", "h"))).isEqualTo("j1");
    assertThat(McpTaint.draftJob(new McpCodiApps.Result(Map.of("jobId", "j2", "planHash", "h"), Map.of()))).isEqualTo("j2");
    assertThat(McpTaint.draftJob(Map.of("jobId", "j3"))).isNull();
    assertThat(McpTaint.draftJob("text")).isNull();
  }

  @Test
  void givenConnectionReadOthersPost_whenDraftingAndConfirming_thenHeldUntilWindowEndsButDraftStaysHeld() {
    // given
    var taint = new McpTaint();
    taint.observe("ext", McpAssistantRoomTools.READ, room("AI_CONNECTOR"), T0);

    // when: 읽은 뒤 초안을 만든다
    taint.observe("ext", "f2r_attendance_mark", Map.of("jobId", "j1", "planHash", "h"), T0.plusSeconds(60));

    // then: 연결과 초안 모두 표시
    assertThat(taint.tainted("ext", T0.plusSeconds(120))).isTrue();
    assertThat(taint.holdConfirm("ext", "j1", T0.plusSeconds(120))).isTrue();
    // then: 읽은 지 30분이 지나면 연결은 풀리지만 그동안 만든 초안은 여전히 원장 카드로 간다
    Instant later = T0.plus(McpTaint.WINDOW).plusSeconds(1);
    assertThat(taint.tainted("ext", later)).isFalse();
    assertThat(taint.holdConfirm("ext", "j1", later)).isTrue();
    // then: 다른 연결·다른 초안은 영향 없음
    assertThat(taint.holdConfirm("claude-app", "j2", T0.plusSeconds(120))).isFalse();
  }

  @Test
  void givenUntaintedConnection_whenDraftingAndConfirming_thenNotHeld() {
    // given
    var taint = new McpTaint();
    taint.observe("ext", McpAssistantRoomTools.READ, room("OWNER"), T0);

    // when
    taint.observe("ext", "f2r_attendance_mark", Map.of("jobId", "j1", "planHash", "h"), T0.plusSeconds(10));

    // then
    assertThat(taint.holdConfirm("ext", "j1", T0.plusSeconds(20))).isFalse();
  }

  @Test
  void givenCardPostedForDraft_whenAskedAgainWithinWindow_thenOnlyFirstTimeAndAgainAfterWindowOrNewHash() {
    // given
    var taint = new McpTaint();

    // when
    boolean first = taint.firstCard("j1", "h1", T0);
    boolean repeat = taint.firstCard("j1", "h1", T0.plusSeconds(60));
    boolean otherHash = taint.firstCard("j1", "h2", T0.plusSeconds(60));
    boolean afterWindow = taint.firstCard("j1", "h1", T0.plus(McpTaint.WINDOW).plusSeconds(1));

    // then
    assertThat(first).isTrue();
    assertThat(repeat).isFalse();
    assertThat(otherHash).isTrue();
    assertThat(afterWindow).isTrue();
    assertThat(taint.firstCard(null, "h1", T0)).isTrue();
  }
}
