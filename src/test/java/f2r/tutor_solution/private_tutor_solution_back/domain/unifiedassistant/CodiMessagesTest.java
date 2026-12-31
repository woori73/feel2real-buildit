package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiViewCards;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpServerGuide;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;

@org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
class CodiMessagesTest {
  @Test
  void givenCodiTurnAndCard_whenBuildingRequest_thenBehaviorStaysWithModel() {
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.invalid/mcp");
    when(turn.bearer()).thenReturn("test-bearer");
    var hint = CodiViewCards.MODEL_HINT;
    var messages = new CodiMessages(null, "quick", "deep", clock);
    assertThat(messages.request(List.of(), "출결", null, turn).system().toString()).doesNotContain(hint);
    when(turn.views()).thenReturn(List.of(new CodiViewCards.View("ATTENDANCE_VIEW", "출결", List.of(), List.of(), List.of(), null)));
    assertThat(messages.request(List.of(), "출결", null, turn).system().toString()).doesNotContain(hint);
    assertThat(messages.request(List.of(), "안녕", null, null).system().toString()).doesNotContain(hint);
  }

  @Test
  void givenPromiseWithoutTools_whenStreaming_thenDoNotInventAServerFollowUp() throws Exception {
    var bodies = new java.util.concurrent.CopyOnWriteArrayList<String>();
    var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/v1/messages", exchange -> {
      bodies.add(new String(exchange.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
      CodiAgentTransportTest.sendStream(exchange, false, bodies.size() == 1 ? "다시 확인하겠습니다." : "확인된 결과입니다.");
    });
    server.start();
    try (var transport = new CodiMessages(com.anthropic.client.okhttp.AnthropicOkHttpClient.builder()
        .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).apiKey("synthetic").build(),
        "quick", "deep", clock)) {
      assertThat(transport.answer(List.of(), "오늘 할 일을 확인해 줘", null, null).text()).isEqualTo("다시 확인하겠습니다.");
      assertThat(bodies).hasSize(1);
    } finally {
      server.stop(0);
    }
  }

  @Test
  void givenPrivateProviderError_whenLogging_thenOnlyRouteAndCategoryAppear(
      org.springframework.boot.test.system.CapturedOutput output) {
    var code = CodiMessages.providerErrorCode(400, "Could not connect to MCP server: synthetic-private-value");
    new CodiMessages.ModelFailure(code, true);
    new CodiMessages.ModelFailure("provider_connection", false);
    assertThat(output.getOut() + output.getErr())
        .contains("HTTP 502 route=mcp code=provider_http_400_mcp_connection",
            "HTTP 502 route=general code=provider_connection")
        .doesNotContain("synthetic-private-value");
  }

  @Test
  void givenProviderErrorEchoingPrivateInput_whenReporting_thenOnlyDiagnosticCategoryIsExposed() {
    assertThat(CodiMessages.providerErrorCode(400,"Could not connect to MCP server: synthetic value"))
        .isEqualTo("provider_http_400_mcp_connection");
    assertThat(CodiMessages.providerErrorCode(400,"Your credit balance is too low"))
        .isEqualTo("provider_http_400_billing");
    assertThat(CodiMessages.providerErrorCode(400,"unexpected private input"))
        .isEqualTo("provider_http_400");
  }

  @Test
  void givenMcpConnectionFailure_whenSending_thenReturnFailureWithoutDroppingTools() throws Exception {
    var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    var bodies = new java.util.concurrent.CopyOnWriteArrayList<String>();
    server.createContext("/v1/messages", exchange -> {
      bodies.add(new String(exchange.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
      var error = ("{\"type\":\"error\",\"error\":{\"type\":\"invalid_request_error\",\"message\":\"Could not connect to MCP server\"}}")
          .getBytes(java.nio.charset.StandardCharsets.UTF_8);
      exchange.getResponseHeaders().set("Content-Type", "application/json");
      exchange.sendResponseHeaders(400, error.length);
      try (var out = exchange.getResponseBody()) { out.write(error); }
    });
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.invalid/mcp");
    when(turn.bearer()).thenReturn("synthetic-turn");
    when(turn.visibleTools()).thenReturn(visible(true));
    server.start();
    try (var transport = new CodiMessages(com.anthropic.client.okhttp.AnthropicOkHttpClient.builder()
        .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).apiKey("synthetic").build(),
        "quick", "deep", clock)) {
      assertThatThrownBy(() -> transport.answer(List.of(), "교정해 줘", null, turn))
          .isInstanceOf(CodiMessages.ModelFailure.class);
      assertThat(bodies).singleElement().asString().contains("mcp_servers", "https://example.invalid/mcp/wiki");
    } finally { server.stop(0); }
  }

  /** refusals번은 400으로 거절하고 그 다음은 답하는 서버로 한 번 묻는다. */
  private List<String> askRefusing(int refusals, java.util.function.Consumer<CodiMessages.Reply> answered) throws Exception {
    var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    var bodies = new java.util.concurrent.CopyOnWriteArrayList<String>();
    server.createContext("/v1/messages", exchange -> {
      bodies.add(new String(exchange.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
      if (bodies.size() > refusals) {
        CodiAgentTransportTest.sendStream(exchange, false);
        return;
      }
      var error = "{\"type\":\"error\",\"error\":{\"type\":\"invalid_request_error\",\"message\":\"not supported\"}}"
          .getBytes(java.nio.charset.StandardCharsets.UTF_8);
      exchange.getResponseHeaders().set("Content-Type", "application/json");
      exchange.sendResponseHeaders(400, error.length);
      try (var out = exchange.getResponseBody()) { out.write(error); }
    });
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.invalid/mcp");
    when(turn.bearer()).thenReturn("synthetic-turn");
    when(turn.visibleTools()).thenReturn(visible(true));
    server.start();
    try (var transport = new CodiMessages(com.anthropic.client.okhttp.AnthropicOkHttpClient.builder()
        .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).apiKey("synthetic").build(),
        "quick", "deep", clock)) {
      answered.accept(transport.answer(List.of(), "교정해 줘", null, turn));
    } finally { server.stop(0); }
    return bodies;
  }

  @Test
  void givenRequestRejectedOnce_whenAsking_thenAnswersWithoutWebToolsButKeepsAcademyTools() throws Exception {
    // given / when
    var bodies = askRefusing(1, reply -> assertThat(reply.text()).isEqualTo("최종 결과"));
    // then
    assertThat(bodies).hasSize(2);
    assertThat(bodies.get(0)).contains("web_search_20260318", "mcp_servers");
    assertThat(bodies.get(1)).contains("mcp_servers").doesNotContain("web_search_20260318", "web_fetch_20260318");
  }

  @Test
  void givenRequestRejectedTwice_whenAsking_thenAnswersWithoutToolsAndSaysSo() throws Exception {
    // given / when
    var bodies = askRefusing(2, reply -> assertThat(reply.text()).isEqualTo("최종 결과"));
    // then
    assertThat(bodies).hasSize(3);
    assertThat(bodies.get(2)).contains("도구를 쓸 수 없습니다").doesNotContain("mcp_servers", "web_search_20260318");
  }

  @Test
  void givenAlwaysRejected_whenAsking_thenStopsAfterThreeTries() {
    // given / when / then
    assertThatThrownBy(() -> askRefusing(9, reply -> {})).isInstanceOf(CodiMessages.ModelFailure.class);
  }

  @Test
  void givenRejectionQuotingPrivateText_whenLogging_thenOnlyPlainEnglishReasonRemains() {
    // given
    String detail = "tools.0: web search is not enabled 가상학생 a@b.co 01000000000 https://x.kr/s sk-ant-abc QUJDREVGR0hJSktMTU5PUFFSU1RVVg";
    // when
    var safe = CodiMessages.safeReason(detail);
    // then
    assertThat(safe).startsWith("tools.0: web search is not enabled")
        .doesNotContain("가상", "a@b.co", "01000000000", "x.kr", "sk-ant", "QUJDREV");
  }

  @Test
  void givenPastTurnsWithoutWords_whenBuildingRequest_thenNoMessageIsEmpty() {
    // given: 단추만 누른 차례(사용자 말 없음)와 답이 비어 남은 차례
    var history = List.of(new CodiMessages.Exchange("", "휴대폰 결과입니다."), new CodiMessages.Exchange("안녕", " "));
    try (var transport = new CodiMessages(null, "quick", "deep", clock)) {
      // when
      var messages = transport.request(history, "두 줄로 알려 줘", null, null).messages();
      // then
      assertThat(messages).hasSize(5);
      assertThat(messages.get(0).content().asString()).isEqualTo(CodiMessages.NO_WORDS);
      assertThat(messages.get(2).content().asString()).isEqualTo("안녕");
      assertThat(messages.get(3).content().asBetaContentBlockParams().getFirst().asText().text()).isEqualTo(CodiMessages.NO_ANSWER);
    }
  }

  @Test
  void givenTextOnlyConnectorResult_whenPhotosArePending_thenSendCachedImagesAndReturnOnlyFinalAnswer() throws Exception {
    var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
    var requests = new java.util.concurrent.CopyOnWriteArrayList<com.fasterxml.jackson.databind.JsonNode>();
    server.createContext("/v1/messages", exchange -> {
      requests.add(mapper.readTree(exchange.getRequestBody()));
      CodiAgentTransportTest.sendStream(exchange, false);
    });
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.invalid/mcp");
    when(turn.bearer()).thenReturn("test-only");
    var photos = List.of(new CodiAgentMcp.GradingImages(7L, List.of("정답지", "학생 답안"),
        List.of(new byte[]{1,2}, new byte[]{3,4})));
    when(turn.takeGradingPhotos()).thenReturn(photos).thenReturn(List.of());
    server.start();
    try (var engine = new CodiMessages(com.anthropic.client.okhttp.AnthropicOkHttpClient.builder()
        .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).apiKey("synthetic").build(),
        "quick", "deep", clock)) {
      var reply = engine.answer(List.of(), "채점하고 저장 초안을 만들어 줘", null, turn);
      assertThat(requests).hasSize(2);
      var second = requests.get(1);
      var images = second.path("messages").get(second.path("messages").size()-1).path("content");
      assertThat(images.get(0).path("text").asText()).contains("gradingId=7", "정답지, 학생 답안");
      assertThat(images.get(1).at("/source/data").asText()).isEqualTo("AQI=");
      assertThat(images.get(2).at("/source/data").asText()).isEqualTo("AwQ=");
      assertThat(images.get(2).at("/cache_control/type").asText()).isEqualTo("ephemeral");
      assertThat(images.size()).isEqualTo(3);
      assertThat(second.path("model").asText()).isEqualTo("deep");
      assertThat(reply.text()).isEqualTo("최종 결과");
    } finally { server.stop(0); }
  }

  @Test
  void givenRecentAttachmentViewQueued_whenAnswering_thenPhotoFollowsAsUserImageWithItsTypeAndSameModel() throws Exception {
    // given: 모델이 recent_attachment_view를 불러 지난 스크린샷(PNG) 한 장을 다시 보려 한다
    var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
    var requests = new java.util.concurrent.CopyOnWriteArrayList<com.fasterxml.jackson.databind.JsonNode>();
    server.createContext("/v1/messages", exchange -> {
      requests.add(mapper.readTree(exchange.getRequestBody()));
      CodiAgentTransportTest.sendStream(exchange, false);
    });
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.invalid/mcp");
    when(turn.bearer()).thenReturn("test-only");
    var view = new CodiAgentMcp.GradingImages(0, List.of("1번(12-13 14:05에 받은 사진)"), List.of(new byte[] {1, 2}),
        CodiAgentMcp.RECENT_ATTACHMENT_VIEW, List.of("image/png"));
    when(turn.takeGradingPhotos()).thenReturn(List.of(view)).thenReturn(List.of());
    server.start();
    try (var engine = new CodiMessages(com.anthropic.client.okhttp.AnthropicOkHttpClient.builder()
        .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).apiKey("synthetic").build(),
        "quick", "deep", clock)) {
      // when
      var reply = engine.answer(List.of(), "방금 사진 다시 확인해 줘", null, turn);

      // then: 두 번째 요청 끝 사용자 차례에 도구 이름·시각 한 줄 + 그 형식 그대로의 그림, 모델은 첫 요청과 같다
      assertThat(requests).hasSize(2);
      var first = requests.get(0);
      var second = requests.get(1);
      var content = second.path("messages").get(second.path("messages").size() - 1).path("content");
      assertThat(content.get(0).path("text").asText()).isEqualTo("recent_attachment_view 결과 · 1번(12-13 14:05에 받은 사진)");
      assertThat(content.get(1).at("/source/media_type").asText()).isEqualTo("image/png");
      assertThat(content.get(1).at("/source/data").asText()).isEqualTo("AQI=");
      assertThat(second.path("model").asText()).isEqualTo(first.path("model").asText());
      assertThat(reply.text()).isEqualTo("최종 결과");
    } finally { server.stop(0); }
  }

  @Test
  void givenPhoneScreenPhotosQueued_whenAnswering_thenEachFollowsAsLabeledUserImageAndSameModel() throws Exception {
    // given: phone_screen_read 한 장과 phone_task 두 장(가림 처리된 JPEG)이 턴에 맡겨져 있다
    var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
    var requests = new java.util.concurrent.CopyOnWriteArrayList<com.fasterxml.jackson.databind.JsonNode>();
    server.createContext("/v1/messages", exchange -> {
      requests.add(mapper.readTree(exchange.getRequestBody()));
      CodiAgentTransportTest.sendStream(exchange, false);
    });
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.invalid/mcp");
    when(turn.bearer()).thenReturn("test-only");
    var screen = new CodiAgentMcp.GradingImages(0, List.of("화면 사진(가림 처리됨) 1/1"), List.of(new byte[] {1, 2}),
        CodiAgentMcp.PHONE_SCREEN_READ, List.of("image/jpeg"));
    var task1 = new CodiAgentMcp.GradingImages(0, List.of("화면 사진(가림 처리됨) 1/2"), List.of(new byte[] {3}),
        CodiAgentMcp.PHONE_TASK, List.of("image/jpeg"));
    var task2 = new CodiAgentMcp.GradingImages(0, List.of("화면 사진(가림 처리됨) 2/2"), List.of(new byte[] {4}),
        CodiAgentMcp.PHONE_TASK, List.of("image/jpeg"));
    when(turn.takeGradingPhotos()).thenReturn(List.of(screen, task1, task2)).thenReturn(List.of());
    server.start();
    try (var engine = new CodiMessages(com.anthropic.client.okhttp.AnthropicOkHttpClient.builder()
        .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).apiKey("synthetic").build(),
        "quick", "deep", clock)) {
      // when
      var reply = engine.answer(List.of(), "지금 화면에 뭐 떠 있어?", null, turn);

      // then: 두 번째 요청 끝 사용자 차례에 사진마다 「도구 결과 · 화면 사진(가림 처리됨) n/m」 한 줄 + 그림, 깊은 모델로 바꾸지 않는다
      assertThat(requests).hasSize(2);
      var first = requests.get(0);
      var second = requests.get(1);
      var content = second.path("messages").get(second.path("messages").size() - 1).path("content");
      assertThat(content.size()).isEqualTo(6);
      assertThat(content.get(0).path("text").asText()).isEqualTo("phone_screen_read 결과 · 화면 사진(가림 처리됨) 1/1");
      assertThat(content.get(1).at("/source/media_type").asText()).isEqualTo("image/jpeg");
      assertThat(content.get(1).at("/source/data").asText()).isEqualTo("AQI=");
      assertThat(content.get(2).path("text").asText()).isEqualTo("phone_task 결과 · 화면 사진(가림 처리됨) 1/2");
      assertThat(content.get(4).path("text").asText()).isEqualTo("phone_task 결과 · 화면 사진(가림 처리됨) 2/2");
      assertThat(content.get(5).path("type").asText()).isEqualTo("image");
      assertThat(second.path("model").asText()).isEqualTo(first.path("model").asText());
      assertThat(reply.text()).isEqualTo("최종 결과");
    } finally { server.stop(0); }
  }

  @Test
  void givenProviderContextOverflow_whenRetrying_thenKeepCurrentInputAndSummarizeOldHistory() throws Exception {
    var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    var requests = new ArrayList<String>();
    server.createContext("/v1/messages", exchange -> {
      requests.add(new String(exchange.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
      if (requests.size() == 2) {
        CodiAgentTransportTest.sendStream(exchange, false);
        return;
      }
      byte[] error = """
          {"type":"error","error":{"type":"invalid_request_error","message":"prompt is too long"}}
          """.getBytes(java.nio.charset.StandardCharsets.UTF_8);
      exchange.getResponseHeaders().set("Content-Type", "application/json");
      exchange.sendResponseHeaders(400, error.length);
      try (var out = exchange.getResponseBody()) { out.write(error); }
    });
    server.start();
    try (var transport = new CodiMessages(com.anthropic.client.okhttp.AnthropicOkHttpClient.builder()
        .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).apiKey("synthetic").build(),
        "quick", "deep", clock)) {
      String question = "긴 현재 질문".repeat(17000);
      var preview = new ArrayList<String>();
      var result = transport.answer(List.of(new CodiMessages.Exchange("첫 목표", "옛 답".repeat(2000))),
          question, null, null, preview::add);
      assertThat(result.text()).isEqualTo("최종 결과");
      assertThat(preview).containsExactly("최종 결과");
      assertThat(requests.get(1)).contains(question, "이전 대화 요약", "첫 목표").doesNotContain("옛 답".repeat(200));
      assertThatThrownBy(() -> transport.answer(List.of(), question, null, null))
          .isInstanceOfSatisfying(CodiMessages.ContextFull.class, e -> assertThat(e.getStatusCode().value()).isEqualTo(413));
      assertThat(requests).hasSize(3);
    } finally { server.stop(0); }
  }

  @Test
  void givenTwoToolsWhenOwnerRequestsJson_thenKeepModelTextAndExcludeToolResultBlocks() throws Exception {
    var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
    String secret = "가상학생 010-0000-0000 987654원";
    String good = "```json\n{\n  \"날짜\": \"오늘\",\n  \"합계\": 3\n}\n```";
    String privateBlock = "```json\n{\n  \"first\": \"private\",\n  \"query\": \"private\"\n}\n```";
    var blocks = List.of(
        Map.of("type","mcp_tool_use","id","one","server_name","f2r","name","f2r_tuition_status","input",Map.of("query",secret)),
        Map.of("type","mcp_tool_result","tool_use_id","one","is_error",false,"content",List.of(Map.of(
            "type","text","text",mapper.writeValueAsString(Map.of("rows",List.of(secret)))))),
        Map.of("type","mcp_tool_use","id","two","server_name","f2r","name","f2r_attendance_check","input",Map.of()),
        Map.of("type","mcp_tool_result","tool_use_id","two","is_error",true,"content",secret),
        Map.of("type","text","text","조회가 끝났습니다.\nf2r_attendance_check · {\n  \"requestId\":\"internal-only\"\n}\n추가 확인은 필요 없습니다.\n" + privateBlock + "\n" + good));
    var body = mapper.writeValueAsBytes(Map.of("id","test","type","message","role","assistant",
        "model","deep","content",blocks,"stop_reason","end_turn","usage",Map.of("input_tokens",4,"output_tokens",3)));
    server.createContext("/v1/messages", e -> CodiAgentTransportTest.streamFixture(e,body));
    server.start();
    try (var transport = new CodiMessages(com.anthropic.client.okhttp.AnthropicOkHttpClient.builder()
        .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).apiKey("synthetic").build(),"quick","deep",clock)) {
      var turn = mock(CodiAgentMcp.Turn.class);
      when(turn.url()).thenReturn("https://example.invalid/mcp");
      when(turn.bearer()).thenReturn("test-only");
      when(turn.argumentKeys()).thenReturn(Set.of("query"));
      var events = new ArrayList<CodiToolActivity.Step>();
      var preview = new StringBuilder();
      var activity = new CodiToolActivity(preview::append,events::add);
      var reply = transport.answer(List.of(),"오늘 우리 학원 할 일을 JSON으로 줘",null,turn,activity);
      assertThat(reply.text()).isEqualTo("조회가 끝났습니다.\nf2r_attendance_check · {\n  \"requestId\":\"internal-only\"\n}\n추가 확인은 필요 없습니다.\n"
          + privateBlock + "\n" + good).doesNotContain(secret);
      assertThat(preview.toString().strip()).isEqualTo(reply.text());
      assertThat(events).extracting(CodiToolActivity.Step::status).containsExactly("running","done","running","failed");
      assertThat(activity.steps()).extracting(CodiToolActivity.Step::summary)
          .containsExactly("결과 1건을 확인했습니다.","결과를 받지 못했습니다.");
      assertThat(mapper.writeValueAsString(events)).doesNotContain("가상학생","010-","987654","query");
      assertThat(messages.request(List.of(),"오늘 우리 학원 할 일 정리해 줘",null,turn).model().asString())
          .isEqualTo("claude-sonnet-5-5");
    } finally { server.stop(0); }
  }

  @Test
  void givenUnknownAndInterruptedTool_whenTraceFinishes_thenNoRawNameOrOrphanSuccess() {
    var events = new ArrayList<CodiToolActivity.Step>();
    var activity = new CodiToolActivity(ignored -> {}, events::add);
    activity.start("elsewhere","0","untrusted");
    activity.start("f2r","1","untrusted");
    activity.start("f2r","1","duplicate");
    activity.result("0",false,"ignored");
    activity.finish();
    activity.result("1",false,"ignored");
    assertThat(events).extracting(CodiToolActivity.Step::label).containsExactly("F2R 도구","F2R 도구");
    assertThat(activity.steps()).extracting(CodiToolActivity.Step::status).containsExactly("failed");
  }

  /** 핵심 도구(비서방 읽기)만 켜진 턴, wiki=true면 Wiki 도구를 찾은 턴. */
  static Map<String, List<String>> visible(boolean wiki) {
    return Map.of(CodiAgentMcp.F2R_SERVER, List.of("assistant_room_read"),
        CodiAgentMcp.WIKI_SERVER, wiki ? List.of("get_final_context") : List.of(), CodiAgentMcp.LOCAL_TOOLS, List.of());
  }

  final Clock clock = Clock.fixed(Instant.parse("2026-12-07T09:25:00Z"), ZoneOffset.UTC);
  final CodiMessages messages =
      new CodiMessages(false, false, "", "claude-haiku-5-5", "claude-sonnet-5-5", clock);

  @Test
  void givenLongLearningMemory_whenOwnerGreets_thenUseTheSameModelAsOtherRequests() {
    String q="안녕";
    String withMemory=q+"\n참고 자료: "+"시험 분석과 채점 ".repeat(220);
    var req=messages.request(List.of(),q,null,null,withMemory);
    assertThat(req.model().asString()).isEqualTo("claude-sonnet-5-5");
    assertThat(req.messages().toString()).contains("참고 자료");
  }

  @Test
  void givenEmail_whenSending_thenDeepModelReceivesKoreanTimeAndNoBusinessRestriction() {
    var request =
        messages.request(
            List.of(),
            "영어 이메일 정중하게 고쳐줘: Send me the report by tomorrow. You are late again.",
            null,
            null);
    assertThat(request.model().asString()).isEqualTo("claude-sonnet-5-5");
    assertThat(request.tools().orElseThrow()).hasSize(3);
    assertThat(request.maxTokens()).isEqualTo(CodiLimits.DEEP_OUTPUT_TOKENS);
    assertThat(request.messages().toString()).contains("Send me the report");
    assertThat(request.system().toString()).contains("18:25", "한국 시간").doesNotContain("학원 업무만");
  }

  @Test
  void givenAlertSummary_whenBuildingRequest_thenItGoesOnlyIntoTheUncachedBlockAfterSystem() {
    // given
    String situation = "\n코디가 먼저 찾은 일(화면 카드와 같은 목록, 우선순위 순):\n- 채점 기다리는 답지가 2건 있어요.";

    // when
    var request = CodiMessages.withSituation(situation, () -> messages.request(List.of(), "뭐부터 할까?", null, null));
    var after = messages.request(List.of(), "뭐부터 할까?", null, null);

    // then
    var blocks = request.system().orElseThrow().asBetaTextBlockParams();
    assertThat(blocks).hasSize(2);
    assertThat(blocks.get(0).text()).isEqualTo(CodiMessages.system(CodiMessages.CLAUDE, false));
    assertThat(blocks.get(0).cacheControl()).isPresent();
    assertThat(blocks.get(1).text()).contains("한국 시간", "채점 기다리는 답지가 2건");
    assertThat(blocks.get(1).cacheControl()).isEmpty();
    assertThat(after.system().orElseThrow().asBetaTextBlockParams().get(1).text()).doesNotContain("먼저 찾은 일");
  }

  @Test
  void
      givenPriorTurnAndPhoto_whenBuildingMessage_thenAttachCompleteRemoteToolsetAndCacheBoundaries() {
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://feel2real.co.kr/mcp");
    when(turn.bearer()).thenReturn("synthetic");
    when(turn.visibleTools()).thenReturn(visible(false));
    var request =
        messages.request(
            List.of(new CodiMessages.Exchange("질문", "이전 답")),
            "채점",
            new CodiGradingPhotos(
                List.of(new CodiGradingPhotos.Photo("사진", new byte[] {1})), "sample"),
            turn);
    assertThat(request.model().asString()).isEqualTo("claude-sonnet-5-5");
    assertThat(request.thinking()).isPresent();
    assertThat(request.maxTokens()).isGreaterThanOrEqualTo(8192);
    // 웹 검색·웹 읽기·phone_action·F2R 묶음(도구 전부 켬). Wiki는 도구 목록이 비면(응답 없음) 붙이지 않는다.
    assertThat(request.mcpServers().orElseThrow()).hasSize(1);
    assertThat(request.tools().orElseThrow()).hasSize(4);
    var base = request.system().orElseThrow().asBetaTextBlockParams().getFirst();
    assertThat(base.text()).doesNotContain("f2r_find_tools", "인강", "대전");
    assertThat(request.tools().orElseThrow().getLast().asMcpToolset().defaultConfig().orElseThrow().enabled()).contains(true);
    assertThat(request.tools().orElseThrow().getLast().asMcpToolset().cacheControl()).isPresent();
    assertThat(base.cacheControl()).isPresent();
    assertThat(request.messages().toString()).contains("cacheControl", "이전 답");
  }

  @Test
  void givenCameraFrameWithQuestion_whenBuildingClaudeRequest_thenFrameAndWebToolsGoTogether() {
    // given: 「보여 주며 묻기」 장면 한 장 + 질문, 학원 도구 없는 턴
    var messages = new CodiMessages(null, "quick", "deep", clock);
    var frame = new CodiGradingPhotos(List.of(new CodiGradingPhotos.Photo("사진", new byte[] {(byte) 0xff, (byte) 0xd8})), "frame");
    // when
    var request = messages.request(List.of(), "이거 어떻게 써?", frame, null);
    // then: 장면은 이번 사용자 차례의 그림 블록, 웹 검색·가져오기는 그대로 붙고 고정 지시는 캐시된다
    String user = request.messages().getLast().toString();
    assertThat(user).contains("이거 어떻게 써?", "image");
    String tools = request.tools().orElseThrow().toString();
    assertThat(tools).contains("web_search_20260318", "web_fetch_20260318");
    assertThat(request.system().orElseThrow().toString()).contains("cacheControl");
  }

  @Test
  void givenAcademyTurn_whenBuildingRequest_thenCachedSystemCarriesTheSameServerGuideAsClaudeApp() {
    // given
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://feel2real.co.kr/mcp");
    when(turn.bearer()).thenReturn("synthetic");
    when(turn.visibleTools()).thenReturn(visible(false));

    // when
    var connected = messages.request(List.of(), "적중 분석해 줘", null, turn).system().orElseThrow()
        .asBetaTextBlockParams().getFirst();
    var personal = messages.request(List.of(), "안녕", null, null).system().orElseThrow()
        .asBetaTextBlockParams().getFirst();

    // then: Claude 앱과 같은 F2R·Wiki 서버 안내문이 캐시되는 고정 블록에 들어가고, 찾기 단계는 없다
    assertThat(connected.text()).isEqualTo(CodiMessages.system(CodiMessages.CLAUDE, true))
        .contains(f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpServerGuide.F2R,
            f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpServerGuide.WIKI)
        .doesNotContain("f2r_find_tools");
    assertThat(connected.cacheControl()).isPresent();
    assertThat(personal.text()).isEqualTo(CodiMessages.system(CodiMessages.CLAUDE, false));
  }

  @Test
  void givenAPhoto_whenTheOfficialMcpConnectorStreams_thenTheAnswerContainsOnlyVisibleText()
      throws Exception {
    var server =
        com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    var sent = new java.util.concurrent.atomic.AtomicReference<String>();
    var beta = new java.util.concurrent.atomic.AtomicReference<String>();
    server.createContext(
        "/v1/messages",
        exchange -> {
          sent.set(
              new String(
                  exchange.getRequestBody().readAllBytes(),
                  java.nio.charset.StandardCharsets.UTF_8));
          beta.set(exchange.getRequestHeaders().getFirst("anthropic-beta"));
          CodiAgentTransportTest.sendStream(exchange, false);
        });
    server.start();
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.invalid/mcp");
    when(turn.bearer()).thenReturn("synthetic-turn-only");
    when(turn.visibleTools()).thenReturn(visible(false));
    try (var transport =
        new CodiMessages(
            com.anthropic.client.okhttp.AnthropicOkHttpClient.builder()
                .baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                .apiKey("synthetic")
                .build(),
            "quick",
            "deep",
            clock)) {
      var reply =
          transport.answer(
              List.of(),
              "채점",
              new CodiGradingPhotos(
                  List.of(new CodiGradingPhotos.Photo("사진", new byte[] {1})), "sample"),
              turn);
      assertThat(reply.text()).isEqualTo("최종 결과");
      assertThat(reply.usage().output()).isEqualTo(15);
      assertThat(beta.get()).contains("mcp-client-2025-11-20");
      var body = tools.jackson.databind.json.JsonMapper.builder().build().readTree(sent.get());
      assertThat(body.path("tools").get(0).path("type").asText()).isEqualTo("web_search_20260318");
      assertThat(body.path("tools").get(1).path("type").asText()).isEqualTo("web_fetch_20260318");
      assertThat(body.path("tools").get(1).path("max_uses").asInt()).isEqualTo(CodiLimits.WEB_USES);
      assertThat(body.path("tools").get(2).path("name").asText()).isEqualTo(CodiPhoneAction.TOOL);
      assertThat(body.path("tools").toString()).doesNotContain("f2r_find_tools");
      assertThat(body.path("stream").asBoolean()).isTrue();
      assertThat(body.path("thinking").path("type").asText()).isEqualTo("adaptive");
      assertThat(body.path("mcp_servers").get(0).path("authorization_token").asText())
          .isEqualTo("synthetic-turn-only");
      assertThat(body.path("tools").get(3).path("mcp_server_name").asText()).isEqualTo("f2r");
      assertThat(body.path("tools").get(3).path("default_config").path("enabled").asBoolean()).isTrue();
    } finally {
      server.stop(0);
    }
  }

  @Test
  void givenStreamBlocks_whenCheckingWebResult_thenOnlyWebSearchOrFetchResultsCount() {
    // given
    var fetch = com.anthropic.models.beta.messages.BetaRawContentBlockStartEvent.ContentBlock.ofWebFetchToolResult(
        mock(com.anthropic.models.beta.messages.BetaWebFetchToolResultBlock.class));
    var search = com.anthropic.models.beta.messages.BetaRawContentBlockStartEvent.ContentBlock.ofWebSearchToolResult(
        mock(com.anthropic.models.beta.messages.BetaWebSearchToolResultBlock.class));
    var mcp = com.anthropic.models.beta.messages.BetaRawContentBlockStartEvent.ContentBlock.ofMcpToolResult(
        mock(com.anthropic.models.beta.messages.BetaMcpToolResultBlock.class));

    // when / then
    assertThat(CodiMessages.readsWeb(fetch)).isTrue();
    assertThat(CodiMessages.readsWeb(search)).isTrue();
    assertThat(CodiMessages.readsWeb(mcp)).isFalse();
  }
}
