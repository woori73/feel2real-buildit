package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpServletRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class McpLedgerAppTest {
  private final JsonMapper json = JsonMapper.builder().build();
  private final McpOAuth oauth = mock(McpOAuth.class);
  private final McpGateway gateway = mock(McpGateway.class);
  private final McpOAuth.Identity identity = new McpOAuth.Identity(
      "grant", new AuthenticatedPrincipal(7L, "owner", "ADMIN"), Set.of(McpOAuth.COORD_DRAFT));
  private final McpController controller =
      new McpController(oauth, gateway, mock(McpRateLimit.class), json, new McpConcurrency(1));

  @Test
  void givenLedgerTool_whenListedAndResourceRead_thenReturnReadOnlyCard() {
    var catalogOAuth = new McpOAuth(null, null, null, null);
    org.springframework.test.util.ReflectionTestUtils.setField(catalogOAuth, "allowedScopes", McpOAuth.COORD_DRAFT);
    var catalog = new McpGateway(null, catalogOAuth, null, null, null, null, null);
    var bridge = mock(CodiAgentMcp.class);
    org.springframework.test.util.ReflectionTestUtils.setField(controller, "codi", bridge);
    when(bridge.tools(null, identity)).thenReturn(catalog.tools(identity));

    var tools = rpc("tools/list", Map.of()).path("result").path("tools");
    var ledger = tools.values().stream()
        .filter(tool -> "f2r_ledger_summary".equals(tool.path("name").asText()))
        .findFirst().orElseThrow();
    var uri = ledger.at("/_meta/ui/resourceUri").asText();
    assertThat(uri).isEqualTo("ui://f2r-codi/ledger-summary");
    assertThat(ledger.at("/annotations/readOnlyHint").asBoolean()).isTrue();

    var resource = rpc("resources/read", Map.of("uri", uri)).at("/result/contents/0");
    assertThat(resource.path("uri").asText()).isEqualTo(uri);
    assertThat(resource.path("mimeType").asText()).isEqualTo("text/html;profile=mcp-app");
    assertThat(resource.path("text").asText())
        .contains("data:image/png;base64,", "ui/notifications/tool-result", "(prefers-reduced-motion: no-preference)")
        .doesNotContain("tools/call", "__F2R_LOGO__");
    assertThat(rpc("resources/read", Map.of("uri", uri + "/unknown")).at("/error/code").asInt())
        .isEqualTo(-32002);
  }

  @Test
  void givenA320PixelQuestionCard_whenOwnerChooses_thenHostReceivesOnlyADraftRequest() throws Exception {
    String browser = System.getenv("F2R_TEST_CHROMIUM");
    if (browser == null) browser = System.getenv("SE_BROWSER_PATH");
    if ("true".equals(System.getenv("CI"))) assertThat(browser).as("320px CI browser").isNotBlank();
    org.junit.jupiter.api.Assumptions.assumeTrue(browser != null, "Chromium test environment");
    // given
    String resource = rpc("resources/read", Map.of("uri", "ui://f2r-codi/ledger-questions"))
        .at("/result/contents/0/text").asText();
    String card = Base64.getEncoder().encodeToString(resource.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    var question = Map.of("businessId", 7, "month", "2026-11", "count", 1, "questions", List.of(Map.of(
        "txnId", 4, "date", "2026-11-20", "merchant", "준비물점", "amount", 34000,
        "message", "어떤 거래인가요?", "canRemember", true,
        "choices", List.of(Map.of("choice", "EXPENSE_SUPPLIES", "label", "학원 물품")))));
    String host = """
        <!doctype html><meta charset="utf-8"><iframe id="card" style="width:320px;height:600px;border:0"></iframe>
        <script>
        const frame = document.getElementById('card');
        window.calls = [];
        const send = m => frame.contentWindow.postMessage({jsonrpc:'2.0', ...m}, '*');
        window.addEventListener('message', ({data}) => {
          if (data.method === 'ui/initialize') send({id:data.id, result:{
            protocolVersion:data.params.protocolVersion, hostCapabilities:{message:{}}, hostContext:{theme:'dark'}}});
          if (data.method === 'ui/notifications/initialized') send({
            method:'ui/notifications/tool-result', params:{content:[{type:'text',text:JSON.stringify(%s)}]}});
          if (data.method === 'ui/message') {
            window.calls.push(data);
            send({id:data.id, result:{}});
          }
        });
        frame.srcdoc = new TextDecoder().decode(Uint8Array.from(atob('%s'), x => x.charCodeAt(0)));
        </script>
        """.formatted(json.writeValueAsString(question), card);
    var options = new org.openqa.selenium.chrome.ChromeOptions();
    options.setBinary(browser);
    options.addArguments("--headless=new", "--no-sandbox", "--disable-dev-shm-usage");
    var driver = new org.openqa.selenium.chrome.ChromeDriver(options);
    try {
      driver.get("about:blank");
      driver.executeScript("document.open(); document.write(arguments[0]); document.close();", host);
      var wait = new org.openqa.selenium.support.ui.WebDriverWait(driver, java.time.Duration.ofSeconds(10));
      wait.until(org.openqa.selenium.support.ui.ExpectedConditions.frameToBeAvailableAndSwitchToIt(
          org.openqa.selenium.By.id("card")));
      var answer = wait.until(d -> d.findElement(org.openqa.selenium.By.xpath("//button[text()='학원 물품']")));
      assertThat(driver.executeScript("return innerWidth")).isEqualTo(320L);
      assertThat(driver.executeScript("return document.documentElement.scrollWidth <= innerWidth")).isEqualTo(true);
      assertThat(driver.executeScript("return document.documentElement.dataset.theme")).isEqualTo("dark");
      // when
      driver.findElement(org.openqa.selenium.By.cssSelector("input[type=checkbox]")).click();
      answer.click();
      wait.until(d -> d.findElement(org.openqa.selenium.By.tagName("body")).getText().contains("초안을 확인해 주세요"));
      driver.switchTo().defaultContent();
      // then
      var sent = (List<?>) driver.executeScript("return window.calls");
      assertThat(sent).hasSize(1);
      assertThat(sent.toString()).contains("ui/message", "f2r_ledger_answer 초안", "remember=true")
          .doesNotContain("f2r_confirm", "tools/call");
    } finally {
      driver.quit();
    }
  }

  @Test
  void givenTextOnlyClient_whenLedgerToolSucceeds_thenReturnUnchangedTextResult() throws Exception {
    var data = Map.of(
        "revenue", 1200, "expense", 200, "netIncome", 1000,
        "collection", List.of(Map.of("label", "카드", "statusText", "미수집")),
        "updateNote", "직접 로그인해 수집해야 업데이트됩니다.");
    when(gateway.execute(identity, "f2r_ledger_summary", json.createObjectNode())).thenReturn(data);

    var result = rpc("tools/call", Map.of("name", "f2r_ledger_summary")).path("result");
    assertThat(result.path("isError").asBoolean()).isFalse();
    assertThat(result.path("content"))
        .isEqualTo(json.valueToTree(List.of(Map.of("type", "text", "text", json.writeValueAsString(data)))));
    assertThat(rpc("initialize", Map.of()).at("/result/serverInfo"))
        .isEqualTo(json.valueToTree(Map.of("name", "F2R 코디", "title", "F2R 코디", "version", "1.1.0")));
  }

  @Test
  @org.junit.jupiter.api.DisplayName("given 장부 카드 when 리소스 읽기 then 장부 화면 기준 숫자를 먼저, 분개 마친 금액은 따로 보여 주는 스크립트가 들어 있다")
  void givenLedgerCard_whenRead_thenShowsScreenBasisFirst() {
    // given
    String uri = "ui://f2r-codi/ledger-summary";

    // when
    var text = rpc("resources/read", Map.of("uri", uri)).at("/result/contents/0/text").asText();

    // then
    assertThat(text).contains("장부 화면 기준", "data.dashboard", "분개 마친 금액");
    assertThat(text.indexOf("장부 화면 기준")).isLessThan(text.indexOf("분개 마친 금액"));
  }

  @Test
  @org.junit.jupiter.api.DisplayName("given 정답지 없이 채점 요청 when 서버 안내 읽기 then 내신 Wiki에서 먼저 정답을 찾고 없으면 묻지 않고 Claude가 풀어 채점한다")
  void givenNoAnswerSheet_whenInitialized_thenInstructionsSearchWikiFirstThenSolve() {
    // given / when
    String instructions = rpc("initialize", Map.of()).at("/result/instructions").asText();

    // then: 묻기 대본 없이 바로 풀어 채점하고 근거를 밝힌다(2026-12-14 제한 철거)
    assertThat(instructions).contains("묻지 말고 먼저 정답을 자동으로 찾습니다", "f2r_naesin_answer_key", "내신 Wiki",
        "Claude가 직접 풀어 채점", "Claude 풀이 기준")
        .doesNotContain("Claude가 직접 풀어서 채점할까요?", "동의한 뒤에만", "학생 이름 수정·메모·동일인 처리를 하지 않습니다");
    assertThat(instructions.indexOf("자동으로 찾습니다")).isLessThan(instructions.indexOf("Claude가 직접 풀어 채점"));
  }

  @Test
  void givenSupportedTools_whenListed_thenEachCardHasAnInlineResource() {
    var catalog = new McpGateway(null, null, null, null, null, null, null);
    var expected = Map.ofEntries(
        Map.entry("f2r_ledger_questions", "ledger-questions"),
        Map.entry("f2r_attendance_mark", "attendance"),
        Map.entry("f2r_student_change", "student-registration"),
        Map.entry("f2r_grading_save", "grading"),
        Map.entry("f2r_student_book", "grading"),
        Map.entry("testprep_overview", "testprep"),
        Map.entry("f2r_pc_task_list", "production"),
        Map.entry("academy_homepage_read", "homepage"),
        Map.entry("academy_homepage_publish", "homepage"),
        Map.entry("f2r_exam_assign", "exam-assign"),
        Map.entry("f2r_assignment_status", "assignment-status"));
    var tools = catalog.tools();
    for (var entry : expected.entrySet()) {
      var tool = tools.stream().filter(t -> entry.getKey().equals(t.get("name")))
          .findFirst().orElseThrow();
      String uri = "ui://f2r-codi/" + entry.getValue();
      assertThat(json.valueToTree(tool).at("/_meta/ui/resourceUri").asText()).isEqualTo(uri);
      assertThat(json.valueToTree(tool).at("/_meta/ui/visibility/0").asText()).isEqualTo("model");
      var resource = rpc("resources/read", Map.of("uri", uri)).at("/result/contents/0");
      assertThat(resource.path("mimeType").asText()).isEqualTo("text/html;profile=mcp-app");
      assertThat(resource.path("text").asText())
          .contains("data-card=\"" + entry.getValue() + "\"", "2026-01-26", "표시할 수 없음")
          .doesNotContain("tools/call", "__CARD_SCRIPT__", "__SCRIPT_HASH__");
    }
  }

  @Test
  void givenGradingDraft_whenCalled_thenKeepLegacyTextAndAddOnlyCardMetadata() throws Exception {
    var legacy = Map.<String, Object>of("status", "REVIEW_REQUIRED", "planHash", "example");
    var card = Map.of("displayName", "김○수", "correctCount", 8, "totalCount", 10);
    when(gateway.execute(identity, "f2r_grading_save", json.createObjectNode()))
        .thenReturn(new McpCodiApps.Result(legacy, card));

    var result = rpc("tools/call", Map.of("name", "f2r_grading_save")).path("result");
    assertThat(json.readTree(result.at("/content/0/text").asText())).isEqualTo(json.valueToTree(legacy));
    assertThat(result.at("/_meta/f2r~1card")).isEqualTo(json.valueToTree(card));
    assertThat(result.at("/_meta/f2r~1card").has("planHash")).isFalse();
  }

  @ParameterizedTest
  @MethodSource("cardOutcomes")
  void givenCardOutcome_whenToolCalled_thenEmbedOnlyTheSelectedPose(String tool, Map<String, Object> data, String pose)
      throws Exception {
    when(gateway.execute(identity, tool, json.createObjectNode())).thenReturn(data);

    var result = rpc("tools/call", Map.of("name", tool)).path("result");

    assertThat(result.path("isError").asBoolean()).isFalse();
    assertThat(json.readTree(result.at("/content/0/text").asText())).isEqualTo(json.valueToTree(data));
    assertMascot(result, pose);
  }

  static Stream<Arguments> cardOutcomes() {
    return Stream.of(
        Arguments.of("f2r_ledger_summary", Map.of("revenue", 1200), "result"),
        Arguments.of("testprep_overview", Map.of("totalQuestions", 1200), "result"),
        Arguments.of("f2r_pc_task_list", Map.of(
            "open", List.of(Map.of("status", "running")),
            "done", List.of(Map.of("status", "completed"))), "work"),
        Arguments.of("f2r_pc_task_list", Map.of("open", List.of(), "done", List.of(Map.of("status", "completed"))), "result"),
        Arguments.of("f2r_pc_task_list", Map.of(
            "open", List.of(Map.of("status", "queued")),
            "done", List.of(Map.of("status", "completed"))), "idle"),
        Arguments.of("f2r_pc_task_list", Map.of("open", List.of(), "done", List.of()), "idle"),
        Arguments.of("f2r_attendance_mark", Map.of("status", "review_required"), "input"),
        Arguments.of("f2r_exam_assign", Map.of("status", "review_required"), "input"),
        Arguments.of("f2r_assignment_status", Map.of("assignments", List.of(Map.of("targets", 3, "graded", 1))), "work"),
        Arguments.of("f2r_assignment_status", Map.of("assignments", List.of(Map.of("targets", 3, "graded", 3))), "result"),
        Arguments.of("f2r_attendance_mark", Map.of("status", "ALREADY_RECORDED"), "idle"),
        Arguments.of("f2r_student_change", Map.of("status", "review_required", "kind", "STUDENT_CREATE"), "input"),
        Arguments.of("f2r_student_change", Map.of("status", "review_required", "kind", "STUDENT_UPDATE"), "idle"),
        Arguments.of("f2r_grading_save", Map.of(), "read"),
        Arguments.of("f2r_student_book", Map.of(), "read"),
        Arguments.of("academy_homepage_read", Map.of(), "idle"),
        Arguments.of("academy_homepage_publish", Map.of(), "idle"),
        Arguments.of("f2r_ledger_summary", Map.of("error", "조회 실패"), "error"));
  }

  @Test
  void givenCardToolThrows_whenReturningError_thenKeepTextAndEmbedErrorPose() throws Exception {
    when(gateway.execute(identity, "f2r_attendance_mark", json.createObjectNode())).thenThrow(
        new org.springframework.web.server.ResponseStatusException(
            org.springframework.http.HttpStatus.FORBIDDEN, "권한 없음"));

    var result = rpc("tools/call", Map.of("name", "f2r_attendance_mark")).path("result");

    assertThat(result.path("isError").asBoolean()).isTrue();
    assertThat(result.at("/content/0/text").asText()).isEqualTo("권한 없음");
    assertMascot(result, "error");
  }

  @Test
  void givenAttendanceDraft_whenSerializingCardResponse_thenStayWithinInputImageAndResponseBudgets() throws Exception {
    var draft = Map.of(
        "jobId", "00000000-0000-0000-0000-000000000001",
        "kind", "ATTENDANCE",
        "status", "review_required",
        "approvalUrl", "https://f2r.test/admin/coord/approvals?id=00000000-0000-0000-0000-000000000001",
        "expiresAt", "2026-12-02T17:30",
        "planHash", "0".repeat(64),
        "summary", Map.of("student", "김○수", "grade", 2, "classes", List.of("화목 중2"),
            "eventType", "CHECK_IN", "occurredAt", "2026-12-02T17:00"));
    when(gateway.execute(identity, "f2r_attendance_mark", json.createObjectNode())).thenReturn(draft);

    var response = rpc("tools/call", Map.of("name", "f2r_attendance_mark"));
    var image = response.at("/result/_meta/f2r~1mascot/animated").asText();
    int imageBytes = Base64.getDecoder().decode(image.substring(image.indexOf(',') + 1)).length;
    int responseBytes = json.writeValueAsBytes(response).length;

    assertThat(imageBytes).as("input animation bytes").isBetween(1, 100_000);
    // The JSON carries base64 for both the animation and its reduced-motion still.
    assertThat(responseBytes).as("uncompressed JSON-RPC response bytes").isLessThanOrEqualTo(170_000);
    System.out.printf("Attendance card response: %,d bytes (input animation: %,d bytes)%n", responseBytes, imageBytes);
  }

  @Test
  void givenConfirmationTool_whenCalled_thenDoNotAttachCardMetadata() throws Exception {
    var data = Map.of("status", "completed");
    when(gateway.execute(identity, "f2r_confirm", json.createObjectNode())).thenReturn(data);

    var result = rpc("tools/call", Map.of("name", "f2r_confirm")).path("result");

    assertThat(result.has("_meta")).isFalse();
    assertThat(json.readTree(result.at("/content/0/text").asText())).isEqualTo(json.valueToTree(data));
  }

  private void assertMascot(JsonNode result, String pose) throws Exception {
    var mascot = result.at("/_meta/f2r~1mascot");
    assertThat(mascot.propertyNames()).containsExactlyInAnyOrder("pose", "animated", "still");
    assertThat(mascot.path("pose").asText()).isEqualTo(pose);
    assertThat(mascot.path("animated").asText()).isEqualTo(mascotImage(pose + "-loop"));
    assertThat(mascot.path("still").asText()).isEqualTo(mascotImage(pose));
  }

  private static String mascotImage(String name) throws Exception {
    var resource = new ClassPathResource("static/img/agents/codi/" + name + ".webp");
    return "data:image/webp;base64," + Base64.getEncoder().encodeToString(resource.getContentAsByteArray());
  }

  private JsonNode rpc(String method, Map<String, Object> params) {
    when(oauth.authenticate("Bearer example")).thenReturn(identity);
    var http = new MockHttpServletRequest();
    http.addHeader("Authorization", "Bearer example");
    return json.valueToTree(controller.rpc(
        json.valueToTree(Map.of("jsonrpc", "2.0", "id", 1, "method", method, "params", params)), http).getBody());
  }
}
