package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class CodiAgentTransportTest {
  @Test void givenWorkToolHistory_whenCallingSdk_thenStableSystemToolsAndCompletedPrefixCachedWithoutPublicSearch() throws Exception {
    // given: local HTTP server, not a real provider or key.
    var mapper = new ObjectMapper(); var captured = new AtomicReference<JsonNode>();
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
    server.createContext("/v1/messages", exchange -> {
      captured.set(mapper.readTree(exchange.getRequestBody()));
      byte[] bytes = """
          {"id":"msg_work","type":"message","role":"assistant","model":"claude-haiku-5-5",
          "content":[{"type":"tool_use","id":"call_notice","name":"save_parent_notice_draft","input":{"title":"휴원","body":"금요일 휴원"}}],
          "stop_reason":"tool_use","usage":{"input_tokens":1,"output_tokens":1}}
          """.getBytes(StandardCharsets.UTF_8);
      CodiAgentTransportTest.streamFixture(exchange, bytes);
    });
    server.start();
    var client = AnthropicOkHttpClient.builder().apiKey("local-test-key")
        .baseUrl("http://127.0.0.1:"+server.getAddress().getPort()).build();
    try {
      var engine = new ClaudeCodiChatEngine(client,"claude-haiku-5-5","claude-sonnet-4-6");
      var history = List.of(CodiAgentModel.Turn.text("user","휴원 안내"),
          new CodiAgentModel.Turn("assistant",List.of(CodiAgentModel.Part.call("call_1","save_parent_notice_draft",Map.of("title","휴원","body","금요일 휴원")))),
          new CodiAgentModel.Turn("user",List.of(CodiAgentModel.Part.result("call_1","{\"draftId\":\"draft-1\"}",false))),
          CodiAgentModel.Turn.text("assistant","승인 전 · 미기록"), CodiAgentModel.Turn.text("user","APPROVE draft-1"));
      // when
      var output = engine.workReply(history,3,"f2r_confirm"); var request = captured.get();
      // then: exactly three cache breakpoints, no contacts/roster/free history or web tool.
      assertThat(request.path("model").asText()).isEqualTo("claude-haiku-5-5");
      assertThat(request.at("/system/0/cache_control/type").asText()).isEqualTo("ephemeral");
      assertThat(request.path("max_tokens").asInt()).isEqualTo(CodiLimits.OUTPUT_TOKENS);
      assertThat(request.path("tools").size()).isEqualTo(14);
      // phone_action 은 기기 상태와 상관없이 항상 같은 자리에 있어 도구 캐시가 깨지지 않는다.
      assertThat(request.at("/tools/11/name").asText()).isEqualTo("phone_action");
      var batch = request.path("tools").get(10);
      assertThat(batch.path("name").asText()).isEqualTo("f2r_attendance_mark_batch");
      assertThat(batch.at("/input_schema/properties/entries/maxItems").asInt()).isEqualTo(30);
      assertThat(batch.at("/input_schema/properties/entries/items/properties/eventType/enum").toString())
          .contains("CHECK_IN", "ABSENT", "LATE", "EARLY_LEAVE");
      assertThat(request.at("/system/0/text").asText()).contains("이름마다", "반 전원", "카드 한 장", "모두 기록 승인");
      assertThat(request.at("/tools/3/name").asText()).isEqualTo("f2r_tuition_status");
      assertThat(request.at("/tools/4/name").asText()).isEqualTo("f2r_ledger_summary");
      assertThat(request.at("/tools/5/name").asText()).isEqualTo("f2r_tuition_change");
      var reads = List.of("f2r_attendance_check", "f2r_student_book", "f2r_class_list", "f2r_grading_pending");
      for (int i = 0; i < reads.size(); i++) {
        var tool = request.path("tools").get(6 + i);
        assertThat(tool.path("name").asText()).isEqualTo(reads.get(i));
        assertThat(tool.at("/input_schema/properties").has("businessId")).isFalse();
      }
      assertThat(request.at("/tools/6/input_schema/properties/period/enum").toString())
          .contains("TODAY", "THIS_WEEK", "RANGE", "LAST_CHECK_IN");
      assertThat(request.at("/tools/7/input_schema/required/0").asText()).isEqualTo("studentId");
      assertThat(request.at("/system/0/text").asText()).contains("오늘 누가 결석했어?", "민수 이번 주 출결 보여줘",
          "출결 취소는 어떻게 해?", "결석 학생 학부모에게 뭐라고 안내하면 좋을까?", "LAST_CHECK_IN", "마크다운");
      assertThat(request.at("/tools/13/cache_control/type").asText()).isEqualTo("ephemeral");
      assertThat(request.at("/messages/3/content/0/cache_control/type").asText()).isEqualTo("ephemeral");
      assertThat(request.at("/messages/4/content/0").has("cache_control")).isFalse();
      assertThat(request.at("/messages/1/content/0/type").asText()).isEqualTo("tool_use");
      assertThat(request.at("/messages/2/content/0/tool_use_id").asText()).isEqualTo("call_1");
      assertThat(request.at("/tool_choice/name").asText()).isEqualTo("f2r_confirm");
      assertThat(request.at("/tool_choice/disable_parallel_tool_use").asBoolean()).isTrue();
      assertThat(output.getFirst().input()).containsEntry("title","휴원");
      assertThat(request.toString()).doesNotContain("web_search", "API_KEY");
    } finally { client.close(); server.stop(0); }
  }

  @Test void givenHaikuAndVerifiedStudents_whenMockServerProposesMixedAttendance_thenOneBatchCallAndNoConfirm() throws Exception {
    // given
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
    var request = new AtomicReference<JsonNode>();
    server.createContext("/v1/messages", exchange -> {
      request.set(new ObjectMapper().readTree(exchange.getRequestBody()));
      byte[] body = """
          {"id":"msg_batch","type":"message","role":"assistant","model":"claude-haiku-5-5",
           "content":[{"type":"tool_use","id":"batch","name":"f2r_attendance_mark_batch","input":{"entries":[
           {"studentId":1,"eventType":"CHECK_IN"},{"studentId":2,"eventType":"CHECK_IN"},{"studentId":3,"eventType":"ABSENT"}]}}],
           "stop_reason":"tool_use","usage":{"input_tokens":1,"output_tokens":1}}
          """.getBytes(StandardCharsets.UTF_8);
      CodiAgentTransportTest.streamFixture(exchange, body);
    });
    server.start();
    try (var engine = new ClaudeCodiChatEngine(AnthropicOkHttpClient.builder().apiKey("local-test-key")
        .baseUrl("http://127.0.0.1:"+server.getAddress().getPort()).build(),"claude-haiku-5-5","claude-sonnet-4-6")) {
      // when
      var parts = engine.workReply(List.of(CodiAgentModel.Turn.text("user","민수 지우 출석하고 하늘은 결석")), -1, null);
      // then
      assertThat(request.get().path("model").asText()).isEqualTo("claude-haiku-5-5");
      assertThat(request.get().at("/system/0/text").asText()).contains("모두 기록 승인", "모델의 의사로 승인할 수 없습니다");
      assertThat(parts).singleElement().satisfies(call -> {
        assertThat(call.name()).isEqualTo("f2r_attendance_mark_batch");
        assertThat((List<?>)call.input().get("entries")).hasSize(3);
      });
    } finally { server.stop(0); }
  }

  @Test void givenGradingImages_whenCallingSdk_thenImagesAreCachedAndNoWriteToolsOrRosterAreSent() throws Exception {
    // given: the provider is replaced only at the HTTP transport.
    var mapper = new ObjectMapper();
    var captured = new AtomicReference<JsonNode>();
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/v1/messages", exchange -> {
      captured.set(mapper.readTree(exchange.getRequestBody()));
      sendStream(exchange, true);
    });
    server.start();
    try (var engine = new ClaudeCodiChatEngine(AnthropicOkHttpClient.builder().apiKey("local-test-key")
        .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).build(), "claude-haiku-5-5", "claude-sonnet-5-5")) {
      var photos = new CodiGradingPhotos(List.of(new CodiGradingPhotos.Photo("학생 답안", new byte[]{1}),
          new CodiGradingPhotos.Photo("정답지", new byte[]{2})), "digest");

      // when / then
      assertThat(engine.grade(photos, Map.of())).containsEntry("source", "KEY");
      var request = captured.get();
      assertThat(request.path("model").asText()).isEqualTo("claude-sonnet-5-5");
      assertThat(request.at("/messages/0/content/1/source/media_type").asText()).isEqualTo("image/jpeg");
      assertThat(request.at("/messages/0/content/3/cache_control/type").asText()).isEqualTo("ephemeral");
      assertThat(request.path("tools").size()).isEqualTo(1);
      assertThat(request.at("/tool_choice/type").asText()).isEqualTo("auto");
      assertThat(request.at("/tools/0/name").asText()).isEqualTo("report_grading_analysis");
      assertThat(request.at("/thinking/type").asText()).isEqualTo("adaptive");
      assertThat(request.path("stream").asBoolean()).isTrue();
      assertThat(request.path("max_tokens").asInt()).isGreaterThanOrEqualTo(8192);
      assertThat(request.toString()).doesNotContain("studentId", "studentRef", "f2r_confirm", "web_search");
    } finally {
      server.stop(0);
    }
  }
  @Test void givenMonthlyBillingQuestion_whenRequestingWorkReply_thenHaikuReceivesNoThinking() throws Exception {
    // given
    var captured = new AtomicReference<JsonNode>();
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
    server.createContext("/v1/messages", exchange -> {
      captured.set(new ObjectMapper().readTree(exchange.getRequestBody()));
      byte[] response = """
          {"id":"short","type":"message","role":"assistant","model":"claude-haiku-5-5",
           "content":[{"type":"text","text":"조회 결과"}],"stop_reason":"end_turn","usage":{"input_tokens":1,"output_tokens":1}}
          """.getBytes(StandardCharsets.UTF_8);
      CodiAgentTransportTest.streamFixture(exchange, response);
    });
    server.start();
    try (var engine = new ClaudeCodiChatEngine(AnthropicOkHttpClient.builder().apiKey("local-test-key")
        .baseUrl("http://127.0.0.1:"+server.getAddress().getPort()).build(),"claude-haiku-5-5","claude-sonnet-5-5")) {
      // when: a detailed preceding request must not change this short request's model
      var parts = engine.workReply(List.of(CodiAgentModel.Turn.text("user","상담 문구 자세히 써줘"),
          CodiAgentModel.Turn.text("assistant","이전 결과"),CodiAgentModel.Turn.text("user","12월 수납 현황")),1,null);
      // then
      assertThat(captured.get().path("model").asText()).isEqualTo("claude-haiku-5-5");
      assertThat(captured.get().has("thinking")).isFalse();
      assertThat(parts.getFirst().model()).isEqualTo("claude-haiku-5-5");
    } finally { server.stop(0); }
  }

  @Test void givenDetailedWorkRequest_whenStreaming_thenUseSonnetAndExposeOnlyFinalText() throws Exception {
    // given
    var mapper = new ObjectMapper();
    var captured = new AtomicReference<JsonNode>();
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
    server.createContext("/v1/messages", exchange -> {
      captured.set(mapper.readTree(exchange.getRequestBody()));
      sendStream(exchange,false);
    });
    server.start();
    try (var engine = new ClaudeCodiChatEngine(AnthropicOkHttpClient.builder().apiKey("local-test-key")
        .baseUrl("http://127.0.0.1:"+server.getAddress().getPort()).build(),"claude-haiku-5-5","claude-sonnet-5-5")) {
      // when
      var turns = List.of(CodiAgentModel.Turn.text("user","상담 문구 자세히 써줘"));
      var parts = engine.workReply(turns,-1,null);
      // then
      assertThat(captured.get().at("/model").asText()).isEqualTo("claude-sonnet-5-5");
      assertThat(captured.get().at("/thinking/type").asText()).isEqualTo("adaptive");
      assertThat(captured.get().at("/system/0/cache_control/type").asText()).isEqualTo("ephemeral");
      assertThat(parts.stream().filter(part -> part.text()!=null).map(CodiAgentModel.Part::text)).containsExactly("최종 결과");
      var reply = engine.reply(List.of(),"상담 계획서",false);
      assertThat(reply.text()).isEqualTo("최종 결과");
      assertThat(reply.model()).isEqualTo("claude-sonnet-5-5");
    } finally { server.stop(0); }
  }

  @Test void givenShortAndLongKoreanText_whenRouting_thenUseOnlyThisQuestionAndCharacterCount() {
    assertThat(ClaudeCodiChatEngine.longTask("12월 수납 현황")).isFalse();
    assertThat(ClaudeCodiChatEngine.longTask("가".repeat(1499))).isFalse();
    assertThat(ClaudeCodiChatEngine.longTask("가".repeat(1500))).isTrue();
    assertThat(ClaudeCodiChatEngine.longTask("계획서로 정리해서 써줘")).isTrue();
  }

  static void streamFixture(com.sun.net.httpserver.HttpExchange exchange, byte[] message) throws java.io.IOException {
    streamFixture(exchange, message, false);
  }

  static void streamFixture(com.sun.net.httpserver.HttpExchange exchange, byte[] message, boolean wholeToolInput) throws java.io.IOException {
    var mapper = new ObjectMapper();
    var start = (com.fasterxml.jackson.databind.node.ObjectNode) mapper.readTree(message);
    var blocks = start.remove("content");
    var reason = start.remove("stop_reason");
    start.putArray("content");
    var frames = new java.util.ArrayList<Object>();
    frames.add(Map.of("type", "message_start", "message", start));
    for (int i = 0; i < blocks.size(); i++) {
      var block = (com.fasterxml.jackson.databind.node.ObjectNode) blocks.get(i);
      var input = wholeToolInput ? null : block.remove("input");
      if (input != null) block.putObject("input");
      var text = "text".equals(block.path("type").asText()) ? block.remove("text") : null;
      if (text != null) block.put("text","");
      frames.add(Map.of("type","content_block_start","index",i,"content_block",block));
      if (text != null) {
        for (String line : text.asText().split("(?<=\n)"))
          frames.add(Map.of("type","content_block_delta","index",i,"delta",Map.of("type","text_delta","text",line)));
      }
      if (input != null) frames.add(Map.of("type","content_block_delta","index",i,
          "delta",Map.of("type","input_json_delta","partial_json",input.toString())));
      frames.add(Map.of("type","content_block_stop","index",i));
    }
    frames.add(Map.of("type","message_delta","delta",Map.of("stop_reason", reason),"usage",Map.of("output_tokens",1)));
    frames.add(Map.of("type","message_stop"));
    var events = new StringBuilder();
    for (var frame : frames) {
      var tree = mapper.valueToTree(frame);
      events.append("event: ").append(tree.get("type").asText()).append("\ndata: ")
          .append(mapper.writeValueAsString(frame)).append("\n\n");
    }
    var bytes = events.toString().getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type","text/event-stream");
    exchange.sendResponseHeaders(200, bytes.length);
    try (var out = exchange.getResponseBody()) { out.write(bytes); }
  }

  static void sendStream(com.sun.net.httpserver.HttpExchange exchange, boolean grading) throws java.io.IOException {
    sendStream(exchange, grading, "최종 결과");
  }

  static void sendStream(com.sun.net.httpserver.HttpExchange exchange, boolean grading, String reply) throws java.io.IOException {
    var mapper = new ObjectMapper();
    var events = new StringBuilder();
    java.util.function.BiConsumer<String,String> emit = (name,data) ->
        events.append("event: ").append(name).append("\ndata: ").append(data).append("\n\n");
    emit.accept("message_start","""
        {"type":"message_start","message":{"id":"test","type":"message","role":"assistant","model":"claude-sonnet-5-5","content":[],"stop_reason":null,"usage":{"input_tokens":12,"output_tokens":1}}}""");
    emit.accept("content_block_start","""
        {"type":"content_block_start","index":0,"content_block":{"type":"thinking","thinking":"","signature":""}}""");
    emit.accept("content_block_delta","""
        {"type":"content_block_delta","index":0,"delta":{"type":"thinking_delta","thinking":"화면에 보내지 않을 내용"}}""");
    emit.accept("content_block_delta","""
        {"type":"content_block_delta","index":0,"delta":{"type":"signature_delta","signature":"test-signature"}}""");
    emit.accept("content_block_stop",mapper.writeValueAsString(Map.of("type","content_block_stop","index",0)));
    if (grading) {
      emit.accept("content_block_start","""
          {"type":"content_block_start","index":1,"content_block":{"type":"tool_use","id":"g1","name":"report_grading_analysis","input":{}}}""");
      emit.accept("content_block_delta",mapper.writeValueAsString(Map.of("type","content_block_delta","index",1,
          "delta",Map.of("type","input_json_delta","partial_json",mapper.writeValueAsString(Map.of("source","KEY"))))));
    } else {
      emit.accept("content_block_start","""
          {"type":"content_block_start","index":1,"content_block":{"type":"text","text":""}}""");
      emit.accept("content_block_delta", mapper.writeValueAsString(Map.of("type", "content_block_delta", "index", 1,
          "delta", Map.of("type", "text_delta", "text", reply))));
    }
    emit.accept("content_block_stop",mapper.writeValueAsString(Map.of("type","content_block_stop","index",1)));
    emit.accept("message_delta",mapper.writeValueAsString(Map.of("type","message_delta","delta",Map.of("stop_reason",grading?"tool_use":"end_turn"),"usage",Map.of("output_tokens",15))));
    emit.accept("message_stop",mapper.writeValueAsString(Map.of("type","message_stop")));
    byte[] bytes = events.toString().getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type","text/event-stream");
    exchange.sendResponseHeaders(200,bytes.length);
    try (var out=exchange.getResponseBody()) { out.write(bytes); }
  }
}
