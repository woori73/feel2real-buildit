package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

/** 시험지를 푸는 두 엔진: 도구를 부르면 시험용 결과를 돌려주고 이어서 답을 받는다. */
class CodiExamEnginesTest {
  @TempDir Path dir;

  private static final List<Map<String, Object>> TOOLS = List.of(Map.of("name", "f2r_tuition_status", "description", "수납 현황",
      "inputSchema", Map.of("type", "object", "properties", Map.of("month", Map.of("type", "string")), "required", List.of())));
  private static final CodiExam.Question QUESTION = new CodiExam.Question("Q", "수강료", "", "누가 안 냈어?",
      List.of(new CodiExam.Past("안녕", "네")), true, Map.of(), List.of(), List.of(), List.of(), List.of());

  private static HttpServer server(List<String> requests, String type, List<String> replies) throws Exception {
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/", exchange -> {
      requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      byte[] body = replies.get(requests.size() - 1).getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().add("Content-Type", type);
      exchange.sendResponseHeaders(200, body.length);
      exchange.getResponseBody().write(body);
      exchange.close();
    });
    server.start();
    return server;
  }

  @Test
  void openAiReturnsToolResultAndCountsTokens() throws Exception {
    // given
    var key = Files.writeString(dir.resolve("key"), "sk-test");
    var requests = new ArrayList<String>();
    var server = server(requests, "application/json", List.of(
        "{\"output\":[{\"type\":\"function_call\",\"call_id\":\"c1\",\"name\":\"f2r_tuition_status\",\"arguments\":\"{\\\"month\\\":\\\"2026-12\\\"}\"}],"
            + "\"usage\":{\"input_tokens\":100,\"output_tokens\":5,\"input_tokens_details\":{\"cached_tokens\":40}}}",
        "{\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"두 명이에요\"}]}],\"usage\":{\"input_tokens\":120,\"output_tokens\":7}}"));
    try {
      var engine = new CodiChatGpt("gpt-6.1-terra", key.toString(), InstantSource.system(), JsonMapper.builder().build(),
          HttpClient.newHttpClient(), URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/"));

      // when
      var solved = engine.exam("gpt-6.1-terra", "시험 시각", QUESTION, TOOLS, (tool, args) -> "시험용 결과");

      // then
      assertThat(solved.text()).isEqualTo("두 명이에요");
      assertThat(solved.calls()).containsExactly(new CodiExam.Call("f2r_tuition_status", Map.of("month", "2026-12")));
      assertThat(solved.tokens().getFirst()).isEqualTo(new CodiExam.Tokens(60, 5, 40, 0));
      assertThat(requests.get(0)).contains("시험 시각", "누가 안 냈어?", "f2r_tuition_status");
      assertThat(requests.get(1)).contains("function_call_output", "시험용 결과");
    } finally {
      server.stop(0);
    }
  }

  private static String sse(String block, String delta, String stop) {
    return "event: message_start\ndata: {\"type\":\"message_start\",\"message\":{\"id\":\"m\",\"type\":\"message\",\"role\":\"assistant\","
        + "\"model\":\"claude-haiku-5-5\",\"content\":[],\"stop_reason\":null,\"stop_sequence\":null,\"usage\":{\"input_tokens\":10,\"output_tokens\":1,"
        + "\"cache_read_input_tokens\":30,\"cache_creation_input_tokens\":0}}}\n\n"
        + "event: content_block_start\ndata: {\"type\":\"content_block_start\",\"index\":0,\"content_block\":" + block + "}\n\n"
        + "event: content_block_delta\ndata: {\"type\":\"content_block_delta\",\"index\":0,\"delta\":" + delta + "}\n\n"
        + "event: content_block_stop\ndata: {\"type\":\"content_block_stop\",\"index\":0}\n\n"
        + "event: message_delta\ndata: {\"type\":\"message_delta\",\"delta\":{\"stop_reason\":\"" + stop + "\",\"stop_sequence\":null},"
        + "\"usage\":{\"output_tokens\":6}}\n\nevent: message_stop\ndata: {\"type\":\"message_stop\"}\n\n";
  }

  @Test
  void claudeReturnsToolResultAndCachesTheSystemText() throws Exception {
    // given
    var requests = new ArrayList<String>();
    var server = server(requests, "text/event-stream", List.of(
        sse("{\"type\":\"tool_use\",\"id\":\"t1\",\"name\":\"f2r_tuition_status\",\"input\":{}}",
            "{\"type\":\"input_json_delta\",\"partial_json\":\"{\\\"month\\\":\\\"2026-12\\\"}\"}", "tool_use"),
        sse("{\"type\":\"text\",\"text\":\"\"}", "{\"type\":\"text_delta\",\"text\":\"두 명이에요\"}", "end_turn")));
    var client = com.anthropic.client.okhttp.AnthropicOkHttpClient.builder().apiKey("test")
        .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).build();
    try (var engine = new CodiMessages(client, "claude-haiku-5-5", "claude-sonnet-5-5", InstantSource.system())) {
      // when
      var solved = engine.exam("claude-haiku-5-5", "시험 시각", QUESTION, TOOLS, (tool, args) -> "시험용 결과");

      // then
      assertThat(solved.text()).isEqualTo("두 명이에요");
      assertThat(solved.calls()).containsExactly(new CodiExam.Call("f2r_tuition_status", Map.of("month", "2026-12")));
      assertThat(solved.tokens()).hasSize(2);
      assertThat(solved.tokens().getFirst().cacheRead()).isEqualTo(30);
      assertThat(requests.get(0)).contains("cache_control", "시험 시각", "누가 안 냈어?");
      assertThat(requests.get(1)).contains("tool_result", "시험용 결과");
    } finally {
      server.stop(0);
    }
  }

  @Test
  void claudeToolCallWithoutArgumentsIsReadAsEmpty() throws Exception {
    // given: 넣을 값이 없는 도구를 부르면 스트림에 빈 글만 온다
    var requests = new ArrayList<String>();
    var server = server(requests, "text/event-stream", List.of(
        sse("{\"type\":\"tool_use\",\"id\":\"t1\",\"name\":\"f2r_tuition_status\",\"input\":{}}",
            "{\"type\":\"input_json_delta\",\"partial_json\":\"\"}", "tool_use"),
        sse("{\"type\":\"text\",\"text\":\"\"}", "{\"type\":\"text_delta\",\"text\":\"두 명이에요\"}", "end_turn")));
    var client = com.anthropic.client.okhttp.AnthropicOkHttpClient.builder().apiKey("test")
        .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).build();
    try (var engine = new CodiMessages(client, "claude-haiku-5-5", "claude-sonnet-5-5", InstantSource.system())) {
      // when
      var solved = engine.exam("claude-haiku-5-5", "시험 시각", QUESTION, TOOLS, (tool, args) -> "시험용 결과");

      // then
      assertThat(solved.calls()).containsExactly(new CodiExam.Call("f2r_tuition_status", Map.of()));
      assertThat(solved.text()).isEqualTo("두 명이에요");
      assertThat(requests.get(1)).contains("\"input\":{}");
    } finally {
      server.stop(0);
    }
  }
}
