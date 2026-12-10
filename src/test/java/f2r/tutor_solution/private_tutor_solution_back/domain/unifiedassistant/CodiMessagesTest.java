package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiViewCards;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;

@org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
class CodiMessagesTest {
  @Test
  void givenF2rDraftTool_whenBuildingCodiRequest_thenCachedPromptDirectsApprovalToOwnerButton() {
    // given
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.invalid/mcp");
    when(turn.bearer()).thenReturn("test-bearer");
    var messages = new CodiMessages(null, "quick", "deep", clock);

    // when
    var request = messages.request(List.of(), "가명 학생이 오늘 3시에 왔어", null, turn);
    var system = request.system().orElseThrow().asBetaTextBlockParams().getFirst();

    // then
    assertThat(system.text()).contains("답 아래에 자동으로 붙습니다",
        "아래 카드에서 승인하시면 기록됩니다",
        "모델이 f2r_confirm을 직접 호출하거나 채팅에서 다시 기록 동의를 묻지 마세요");
    assertThat(system.cacheControl()).isPresent();
    assertThat(request.mcpServers().orElseThrow()).hasSize(1);
  }

  @Test
  void givenUpcomingExamWithoutPublishedScope_whenBuildingRequest_thenPromptAllowsAnUnconfirmedDraft() {
    // given
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.invalid/mcp");
    when(turn.bearer()).thenReturn("test-bearer");
    var messages = new CodiMessages(null, "quick", "deep", clock);

    // when
    var request = messages.request(List.of(), "가명중 다음 영어 시험 대비 인강 만들어줘. 범위 공지는 아직 없어.", null, turn);
    var system = request.system().orElseThrow().asBetaTextBlockParams().getFirst();

    // then
    assertThat(system.text()).contains("확인된 학교 공지 게시판 링크", "전부 또는 일부 미확인이라도",
        "답과 초안에 「확인 필요」", "f2r_lecture_request를 호출해 실제 승인 카드",
        "서울 기준 오늘 날짜보다 앞선 시험으로 확인되면");
    assertThat(system.cacheControl()).isPresent();
  }

  @Test
  void givenCodiTurn_whenBuildingRequest_thenViewHintRequiresAnActualCard() {
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.invalid/mcp");
    when(turn.bearer()).thenReturn("test-bearer");
    var hint = CodiViewCards.MODEL_HINT;
    var messages = new CodiMessages(null, "quick", "deep", clock);
    assertThat(messages.request(List.of(), "출결", null, turn).system().toString()).doesNotContain(hint);
    when(turn.views()).thenReturn(List.of(new CodiViewCards.View("ATTENDANCE_VIEW", "출결", List.of(), List.of(), List.of(), null)));
    assertThat(messages.request(List.of(), "출결", null, turn).system().toString()).contains(hint);
    assertThat(messages.request(List.of(), "안녕", null, null).system().toString()).doesNotContain(hint);
  }

  @Test
  void givenPromiseWithoutTools_whenStreaming_thenRequestResultOnceAndReturnIt() throws Exception {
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
      assertThat(transport.answer(List.of(), "오늘 할 일을 확인해 줘", null, null).text()).isEqualTo("확인된 결과입니다.");
      assertThat(bodies).hasSize(2);
      assertThat(bodies.getLast()).contains("다시 확인하겠습니다.", "지금 바로 확인해서 결과로 답하세요");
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

  @org.junit.jupiter.params.ParameterizedTest
  @org.junit.jupiter.params.provider.CsvSource({
      "true,400,Could not connect to MCP server,200,2",
      "true,400,Could not connect to MCP server,400,2",
      "true,400,MCP server returned HTTP 401 Unauthorized,200,2",
      "true,400,Invalid request,400,1",
      "false,400,Could not connect to MCP server,400,1"
  })
  void givenProviderFailure_whenSending_thenOnlyMcp400RetriesOnceWithoutTools(
      boolean connected, int status, String detail, int secondStatus, int expectedCalls) throws Exception {
    var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    var bodies = new java.util.concurrent.CopyOnWriteArrayList<String>();
    server.createContext("/v1/messages", exchange -> {
      bodies.add(new String(exchange.getRequestBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
      if (bodies.size() == 2 && secondStatus == 200) {
        CodiAgentTransportTest.sendStream(exchange, false);
      } else {
        var error = ("{\"type\":\"error\",\"error\":{\"type\":\"invalid_request_error\",\"message\":\"" + detail + "\"}}")
            .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, error.length);
        try (var out = exchange.getResponseBody()) { out.write(error); }
      }
    });
    var turn = connected ? mock(CodiAgentMcp.Turn.class) : null;
    if (connected) {
      when(turn.url()).thenReturn("https://example.invalid/mcp");
      when(turn.bearer()).thenReturn("pilot-test-bearer");
    }
    server.start();
    try (var transport = new CodiMessages(com.anthropic.client.okhttp.AnthropicOkHttpClient.builder()
        .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).apiKey("synthetic").build(),
        "quick", "deep", clock)) {
      var history = List.of(new CodiMessages.Exchange("이전 문장", "이전 답"));
      if (secondStatus == 200) {
        assertThat(transport.answer(history, "교정해 줘", null, turn).text())
            .isEqualTo("F2R 도구 연결이 잠시 안 됩니다\n\n최종 결과");
      } else {
        assertThatThrownBy(() -> transport.answer(history, "교정해 줘", null, turn))
            .isInstanceOf(CodiMessages.ModelFailure.class);
      }
      assertThat(bodies).hasSize(expectedCalls);
      if (expectedCalls == 2) {
        verify(turn).close();
        assertThat(bodies.get(0)).contains("mcp_servers", "pilot-test-bearer");
        assertThat(bodies.get(1)).contains("교정해 줘", "이전 문장", "web_search")
            .doesNotContain("mcp_servers","pilot-test-bearer","mcp_toolset");
      }
    } finally {
      server.stop(0);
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
      assertThat(images.get(3).path("text").asText()).contains("f2r_grading_save");
      assertThat(second.path("model").asText()).isEqualTo("deep");
      assertThat(reply.text()).isEqualTo("최종 결과");
    } finally { server.stop(0); }
  }

  @Test
  void givenModelEchoesStatusFromHistory_whenRenderingFallback_thenNoticeAppearsOnce() {
    String notice = CodiMessages.TOOL_OUTAGE;
    assertThat(CodiMessages.withOutageNotice(notice + "\n\n첫 문단\n\n둘째 문단"))
        .isEqualTo(notice + "\n\n첫 문단\n\n둘째 문단");
    assertThat(CodiMessages.withOutageNotice(notice)).isEqualTo(notice);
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
  void givenTwoToolsWhenOwnerRequestsJson_thenKeepAnswerJsonAndHideOnlyToolEnvelopes() throws Exception {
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
      assertThat(reply.text()).isEqualTo("조회가 끝났습니다.\n추가 확인은 필요 없습니다.\n" + good);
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

  @Test
  void givenWholeMcpAndWebToolInputs_whenNoJsonDeltaArrives_thenDeliverFinalAnswer() throws Exception {
    var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
    var blocks = List.of(
        Map.of("type","mcp_tool_use","server_name","f2r","name","get_final_context","id","m1","input",Map.of("school","가명중")),
        Map.of("type","server_tool_use","name","web_search","id","s1","input",Map.of("query","가명 학교 공지")),
        Map.of("type","text","text","학교 공지를 확인했습니다."));
    var body = mapper.writeValueAsBytes(Map.of("id","synthetic","type","message","role","assistant","model","deep",
        "content",blocks,"stop_reason","end_turn","usage",Map.of("input_tokens",4,"output_tokens",3)));
    var reply = CodiMessagesPhoneTest.withServer(new ArrayList<>(),
        (exchange, call) -> CodiAgentTransportTest.streamFixture(exchange, body, true),
        engine -> engine.answer(List.of(),"학교 공지 확인",null,null));
    assertThat(reply.text()).isEqualTo("학교 공지를 확인했습니다.");
  }

  @Test
  void givenFetchedDocumentCitation_whenRendering_thenRetainItsUrlWithoutUncitedSources() throws Exception {
    var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
    var blocks = new ArrayList<Map<String,Object>>();
    for (int i = 0; i < 2; i++) {
      blocks.add(Map.of("type","web_fetch_tool_result","tool_use_id","srv" + i, "content",Map.of(
          "type","web_fetch_result","url","https://example.invalid/notice/" + i,
          "content",Map.of("type","document","source",Map.of("type","text","media_type","text/plain","data","예시 자료")))));
    }
    blocks.add(Map.of("type","text","text","requestId=internal-only","citations",List.of(Map.of(
        "type","char_location","document_index",1,"document_title","공지","cited_text","자료","start_char_index",0,"end_char_index",2))));
    var body = mapper.writeValueAsBytes(Map.of("id","sample","type","message","role","assistant",
        "model","deep","content",blocks,"stop_reason","end_turn","usage",Map.of("input_tokens",4,"output_tokens",3)));
    var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),0);
    server.createContext("/v1/messages", exchange -> CodiAgentTransportTest.streamFixture(exchange, body));
    server.start();
    try (var transport = new CodiMessages(com.anthropic.client.okhttp.AnthropicOkHttpClient.builder()
        .baseUrl("http://127.0.0.1:"+server.getAddress().getPort()).apiKey("synthetic").build(),"quick","deep",clock)) {
      assertThat(transport.answer(List.of(),"압구정중 2학년 기말 영어 범위 찾아서 인강 만들어줘",null,null).text())
          .isEqualTo("도구 사용 내역을 확인해 주세요.\n\n출처\nhttps://example.invalid/notice/1");
    } finally { server.stop(0); }
  }

  @Test
  void givenTwoSuccessfulOfficialFetchesWithoutCitations_whenAnswerEnds_thenListBothSources() throws Exception {
    var urls = List.of("https://sample.sen.ms.kr/notice/1", "https://www.sen.go.kr/board/2");
    var blocks = new ArrayList<Map<String,Object>>();
    for (String url : urls) {
      blocks.add(Map.of("type", "web_fetch_tool_result", "tool_use_id", "srv" + blocks.size(), "content",
          Map.of("type", "web_fetch_result", "url", url, "content", Map.of("type", "document",
              "source", Map.of("type", "text", "media_type", "text/plain", "data", "시험 자료")))));
    }
    blocks.add(Map.of("type", "text", "text", "범위는 확인 필요입니다."));
    var fixture = CodiMessagesPhoneTest.MAPPER.writeValueAsBytes(Map.of("id", "response", "type", "message",
        "role", "assistant", "model", "deep", "content", blocks, "stop_reason", "end_turn",
        "usage", Map.of("input_tokens", 12, "output_tokens", 6)));
    var bodies = new ArrayList<com.fasterxml.jackson.databind.JsonNode>();
    var reply = CodiMessagesPhoneTest.withServer(bodies,
        (exchange, call) -> CodiAgentTransportTest.streamFixture(exchange, fixture),
        transport -> transport.answer(List.of(), "학교 시험 범위 확인", null, null));
    assertThat(reply.text()).isEqualTo("범위는 확인 필요입니다.\n\n출처\n" + String.join("\n", urls));
    var tools = bodies.getFirst().path("tools");
    assertThat(tools).anyMatch(tool -> "web_fetch".equals(tool.path("name").asText())
        && tool.at("/citations/enabled").asBoolean());
  }

  @org.junit.jupiter.params.ParameterizedTest
  @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
  void givenPromisedLectureCardWithoutDecision_whenAnswerEnds_thenRequestExactlyOnce(boolean createsCard)
      throws Exception {
    String promise = "인강 승인 카드를 만들어 드릴게요.";
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.invalid/mcp");
    when(turn.bearer()).thenReturn("test-only");
    var decisions = new java.util.concurrent.CopyOnWriteArrayList<CodiAgentMcp.Decision>();
    when(turn.decisions()).thenAnswer(invocation -> List.copyOf(decisions));
    var bodies = new ArrayList<com.fasterxml.jackson.databind.JsonNode>();
    var fixture = CodiMessagesPhoneTest.MAPPER.writeValueAsBytes(Map.of("id", "response", "type", "message",
        "role", "assistant", "model", "deep", "stop_reason", "end_turn", "usage", Map.of("input_tokens", 12, "output_tokens", 6),
        "content", List.of(Map.of("type", "mcp_tool_use", "id", "lecture", "server_name", "f2r",
                "name", "f2r_lecture_request", "input", Map.of()),
            Map.of("type", "mcp_tool_result", "tool_use_id", "lecture", "content", "승인 대기"),
            Map.of("type", "text", "text", "아래 초안을 확인해 주세요."))));
    var result = CodiMessagesPhoneTest.withServer(bodies, (exchange, call) -> {
      if (call == 2 && createsCard) {
        decisions.add(new CodiAgentMcp.Decision("draft", "grant", "f2r_lecture_request", null, "확인 필요"));
        CodiAgentTransportTest.streamFixture(exchange, fixture);
      } else {
        CodiAgentTransportTest.sendStream(exchange, false, call <= 2 ? promise : "예상 밖의 반복");
      }
    }, transport -> transport.answer(List.of(), "압구정중 2학년 기말 영어 범위 찾아서 인강 만들어줘", null, turn));
    assertThat(bodies).hasSize(2);
    assertThat(bodies.getLast().path("messages").toString()).contains(promise, "f2r_lecture_request로 실제로 만드세요");
    assertThat(turn.decisions()).hasSize(createsCard ? 1 : 0);
    assertThat(result.text()).isEqualTo(createsCard ? "아래 초안을 확인해 주세요." : promise);
  }

  final Clock clock = Clock.fixed(Instant.parse("2026-12-07T09:25:00Z"), ZoneOffset.UTC);
  final CodiMessages messages =
      new CodiMessages(false, false, "", "claude-haiku-5-5", "claude-sonnet-5-5", clock);

  @Test
  void givenLongLearningMemory_whenOwnerGreets_thenMemoryDoesNotSelectExpensiveModel() {
    String q="안녕";
    String withMemory=q+"\n참고 자료: "+"시험 분석과 채점 ".repeat(220);
    var req=messages.request(List.of(),q,null,null,withMemory);
    assertThat(req.model().asString()).isEqualTo("claude-haiku-5-5");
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
    assertThat(request.messages().toString()).contains("18:25", "Asia/Seoul", "Send me the report");
    assertThat(request.system().toString()).contains("무엇이든").doesNotContain("학원 업무만");
  }

  @Test
  void
      givenPriorTurnAndPhoto_whenBuildingMessage_thenAttachCompleteRemoteToolsetAndCacheBoundaries() {
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://feel2real.co.kr/mcp");
    when(turn.bearer()).thenReturn("synthetic");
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
    assertThat(request.mcpServers().orElseThrow()).hasSize(1);
    assertThat(request.tools().orElseThrow()).hasSize(4);
    var base = request.system().orElseThrow().asBetaTextBlockParams().getFirst();
    assertThat(base.text()).contains("답을 소리로 읽어", "전화 모드로 말로 대화", "phone_action");
    assertThat(base.cacheControl()).isPresent();
    assertThat(request.messages().toString()).contains("cacheControl", "이전 답");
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
      assertThat(body.path("tools").get(1).path("type").asText()).isEqualTo("web_search_20260318");
      assertThat(body.path("tools").get(2).path("type").asText()).isEqualTo("web_fetch_20260318");
      assertThat(body.path("tools").get(2).path("max_uses").asInt()).isEqualTo(CodiLimits.WEB_USES);
      assertThat(body.path("stream").asBoolean()).isTrue();
      assertThat(body.path("thinking").path("type").asText()).isEqualTo("adaptive");
      assertThat(body.path("mcp_servers").get(0).path("authorization_token").asText())
          .isEqualTo("synthetic-turn-only");
      assertThat(body.path("tools").get(0).path("mcp_server_name").asText()).isEqualTo("f2r");
    } finally {
      server.stop(0);
    }
  }
}
