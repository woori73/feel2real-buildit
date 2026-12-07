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
      exchange.getResponseHeaders().add("Content-Type","application/json"); exchange.sendResponseHeaders(200,bytes.length);
      try (var output=exchange.getResponseBody()) { output.write(bytes); }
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
      assertThat(request.path("max_tokens").asInt()).isEqualTo(4096);
      assertThat(request.path("tools").size()).isEqualTo(13);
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
      assertThat(request.at("/tools/12/cache_control/type").asText()).isEqualTo("ephemeral");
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
      exchange.getResponseHeaders().add("Content-Type","application/json");
      exchange.sendResponseHeaders(200,body.length);
      try (var out = exchange.getResponseBody()) { out.write(body); }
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
      byte[] bytes = """
          {"id":"msg_grade","type":"message","role":"assistant","model":"claude-sonnet-4-6",
          "content":[{"type":"tool_use","id":"grade_1","name":"report_grading_analysis","input":{"source":"KEY",
          "wrong":[],"reviewNumbers":[],"unreadableNumbers":false}}],
          "stop_reason":"tool_use","usage":{"input_tokens":1,"output_tokens":1}}
          """.getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().add("Content-Type", "application/json");
      exchange.sendResponseHeaders(200, bytes.length);
      try (var output = exchange.getResponseBody()) { output.write(bytes); }
    });
    server.start();
    try (var engine = new ClaudeCodiChatEngine(AnthropicOkHttpClient.builder().apiKey("local-test-key")
        .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).build(), "claude-haiku-5-5", "claude-sonnet-4-6")) {
      var photos = new CodiGradingPhotos(List.of(new CodiGradingPhotos.Photo("학생 답안", new byte[]{1}),
          new CodiGradingPhotos.Photo("정답지", new byte[]{2})), "digest");

      // when / then
      assertThat(engine.grade(photos, Map.of())).containsEntry("source", "KEY");
      var request = captured.get();
      assertThat(request.path("model").asText()).isEqualTo("claude-sonnet-4-6");
      assertThat(request.at("/messages/0/content/1/source/media_type").asText()).isEqualTo("image/jpeg");
      assertThat(request.at("/messages/0/content/3/cache_control/type").asText()).isEqualTo("ephemeral");
      assertThat(request.path("tools").size()).isEqualTo(1);
      assertThat(request.at("/tool_choice/name").asText()).isEqualTo("report_grading_analysis");
      assertThat(request.toString()).doesNotContain("studentId", "studentRef", "f2r_confirm", "web_search");
    } finally {
      server.stop(0);
    }
  }
}
