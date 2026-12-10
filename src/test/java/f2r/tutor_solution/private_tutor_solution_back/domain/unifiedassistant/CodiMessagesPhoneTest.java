package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;

/**
 * 실제 사용 엔진(codi.engine=agent → CodiAgentConversation → CodiMessages)의 phone_action. 모델 응답은 로컬 스트림 서버로 흉내 낸다. 시험
 * 값은 모두 가명이다.
 */
class CodiMessagesPhoneTest {
  static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-09T09:00:00Z"), ZoneOffset.UTC);
  static final ObjectMapper MAPPER = new ObjectMapper();
  static final Map<String, Object> KAKAO = Map.of("app", "KAKAOTALK", "action", "SEND",
      "target", "중2 예시반 공지방", "message", "내일 수업은 휴강입니다. 보강 일정은 따로 안내드릴게요.");

  /** 모델이 phone_action 을 부르는(stop_reason=tool_use) 스트림 응답. */
  static void sendToolUse(com.sun.net.httpserver.HttpExchange exchange, Map<String, Object> input) throws java.io.IOException {
    var events = new StringBuilder();
    java.util.function.BiConsumer<String, Object> emit = (name, data) -> {
      try {
        events.append("event: ").append(name).append("\ndata: ").append(MAPPER.writeValueAsString(data)).append("\n\n");
      } catch (Exception e) { throw new IllegalStateException(e); }
    };
    emit.accept("message_start", Map.of("type", "message_start", "message", Map.of("id", "m", "type", "message", "role", "assistant",
        "model", "claude-sonnet-5-5", "content", List.of(), "usage", Map.of("input_tokens", 10, "output_tokens", 1))));
    emit.accept("content_block_start", Map.of("type", "content_block_start", "index", 0,
        "content_block", Map.of("type", "tool_use", "id", "t1", "name", CodiPhoneAction.TOOL, "input", Map.of())));
    try {
      emit.accept("content_block_delta", Map.of("type", "content_block_delta", "index", 0,
          "delta", Map.of("type", "input_json_delta", "partial_json", MAPPER.writeValueAsString(input))));
    } catch (Exception e) { throw new IllegalStateException(e); }
    emit.accept("content_block_stop", Map.of("type", "content_block_stop", "index", 0));
    emit.accept("message_delta", Map.of("type", "message_delta", "delta", Map.of("stop_reason", "tool_use"), "usage", Map.of("output_tokens", 9)));
    emit.accept("message_stop", Map.of("type", "message_stop"));
    byte[] bytes = events.toString().getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
    exchange.sendResponseHeaders(200, bytes.length);
    try (var out = exchange.getResponseBody()) { out.write(bytes); }
  }

  interface Responder { void respond(com.sun.net.httpserver.HttpExchange exchange, int call) throws java.io.IOException; }

  static <T> T withServer(List<JsonNode> bodies, Responder responder, java.util.function.Function<CodiMessages, T> run) throws Exception {
    var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/v1/messages", exchange -> {
      bodies.add(MAPPER.readTree(exchange.getRequestBody()));
      responder.respond(exchange, bodies.size());
    });
    server.start();
    try (var transport = new CodiMessages(com.anthropic.client.okhttp.AnthropicOkHttpClient.builder()
        .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).apiKey("synthetic").build(), "quick", "deep", CLOCK)) {
      return run.apply(transport);
    } finally {
      server.stop(0);
    }
  }

  static String lastUserText(JsonNode body) {
    var content = body.path("messages").get(body.path("messages").size() - 1).path("content");
    return content.get(content.size() - 1).path("text").asText();
  }

  @Test
  void givenPhoneReady_whenSixParaphrases_thenEachReachesModelWithToolAndSamePhoneCard() throws Exception {
    // given: 같은 뜻의 여러 말투. 서버에 낱말 검사가 없고 모두 모델에 그대로 간다.
    var paraphrases = List.of(
        "휴강 안내 카톡으로 넣어 줘",
        "단톡방에 공지 올려",
        "중2 예시반 방에 내일 휴강이라고 전해 줘",
        "내일 휴강이라고 카카오톡 공지방에 남겨 줄래?",
        "예시반 단체방에 휴강 소식 좀 알려 줘",
        "공지방에 내일 수업 없다고 써 줘");
    var bodies = new CopyOnWriteArrayList<JsonNode>();
    var plans = withServer(bodies, (exchange, call) -> sendToolUse(exchange, KAKAO), transport ->
        paraphrases.stream().map(text -> transport.answer(List.of(), text, null, null, ignored -> {}, text, true)).toList());
    // then: 모두 같은 구조화 카드, 아직 보내지 않음, 직접 실행을 먼저 권함
    var first = plans.getFirst().phone();
    assertThat(first).isNotNull();
    for (var reply : plans) {
      assertThat(reply.phone().device()).isEqualTo(first.device());
      assertThat(reply.phone().cardStatus()).isEqualTo("phone_direct");
      assertThat(reply.text()).contains("중2 예시반 공지방").contains("아직 보내지 않았습니다");
    }
    assertThat(first.device()).containsOnlyKeys("app", "action", "target", "message", "record");
    // 도구와 시스템 문구는 모든 요청에서 같다(캐시 유지). 사용자 문장은 그대로 전달한다.
    String tools = bodies.getFirst().path("tools").toString();
    String system = bodies.getFirst().path("system").toString();
    for (int i = 0; i < paraphrases.size(); i++) {
      var body = bodies.get(i);
      assertThat(body.path("tools").toString()).isEqualTo(tools);
      assertThat(body.path("system").toString()).isEqualTo(system);
      assertThat(body.at("/system/0/cache_control/type").asText()).isEqualTo("ephemeral");
      assertThat(lastUserText(body)).isEqualTo(paraphrases.get(i));
      assertThat(body.path("tools").get(body.path("tools").size() - 1).path("description").asText())
          .contains("카카오톡", "공유로 엽니다");
    }
    var toolList = bodies.getFirst().path("tools");
    assertThat(toolList.get(toolList.size() - 1).path("name").asText()).isEqualTo(CodiPhoneAction.TOOL);
    assertThat(system).doesNotContain("조작 사용 가능");
  }

  @Test
  void givenStoreAppWithoutPhoneControl_whenSameRequest_thenShareOnlyCard() throws Exception {
    var bodies = new CopyOnWriteArrayList<JsonNode>();
    var reply = withServer(bodies, (exchange, call) -> sendToolUse(exchange, KAKAO),
        transport -> transport.answer(List.of(), "단톡방에 공지 올려", null, null));
    // then: 같은 도구 목록, 카드는 공유만
    var toolList = bodies.getFirst().path("tools");
    assertThat(toolList.get(toolList.size() - 1).path("name").asText()).isEqualTo(CodiPhoneAction.TOOL);
    assertThat(lastUserText(bodies.getFirst())).isEqualTo("단톡방에 공지 올려");
    assertThat(reply.phone().cardStatus()).isEqualTo("phone_share_only");
    assertThat(reply.text()).contains("[공유로 보내기]").doesNotContain("직접 실행");
  }

  @Test
  void givenShareWording_whenModelChoosesShare_thenShareSuggestedFirst() throws Exception {
    var share = new HashMap<>(KAKAO);
    share.put("mode", "SHARE");
    var reply = withServer(new CopyOnWriteArrayList<>(), (exchange, call) -> sendToolUse(exchange, share),
        transport -> transport.answer(List.of(), "공유로 단톡방에 공지 올려", null, null, ignored -> {}, "공유로 단톡방에 공지 올려", true));
    assertThat(reply.phone().cardStatus()).isEqualTo("phone_share");
    // 방식과 무관하게 기기로 넘기는 값은 같다.
    assertThat(reply.phone().device()).doesNotContainKey("mode");
  }

  @Test
  void givenInvalidInput_whenModelCallsTool_thenErrorReturnedToModelAndNoCard() throws Exception {
    // given: 방 이름 없이 부름 → 도구 오류를 모델에 돌려주고, 모델은 방 이름을 묻는다.
    var bodies = new CopyOnWriteArrayList<JsonNode>();
    var noRoom = new HashMap<>(KAKAO);
    noRoom.put("target", "");
    var reply = withServer(bodies, (exchange, call) -> {
      if (call == 1) sendToolUse(exchange, noRoom);
      else CodiAgentTransportTest.sendStream(exchange, false, "어느 단체방에 보낼까요?");
    }, transport -> transport.answer(List.of(), "공지 올려", null, null, ignored -> {}, "공지 올려", true));
    // then
    assertThat(reply.phone()).isNull();
    assertThat(reply.text()).isEqualTo("어느 단체방에 보낼까요?");
    assertThat(bodies).hasSize(2);
    assertThat(bodies.get(1).toString()).contains("tool_result", "보낼 채팅방 이름을 알려 주세요");
  }

  @Test
  void givenPlan_whenAttachingToAnswer_thenSharedCardFormat() {
    var plan = CodiPhoneAction.parse(KAKAO, true);
    var cards = CodiAgentConversation.withPhoneCard(List.of(), plan);
    assertThat(cards).hasSize(1);
    var card = cards.getFirst();
    assertThat(card.type()).isEqualTo("PHONE_ACTION");
    assertThat(card.status()).isEqualTo("phone_direct");
    assertThat(card.phone()).containsExactly(
        Map.entry("app", "KAKAOTALK"), Map.entry("action", "SEND"), Map.entry("target", "중2 예시반 공지방"),
        Map.entry("message", "내일 수업은 휴강입니다. 보강 일정은 따로 안내드릴게요."), Map.entry("record", "false"));
    assertThat(CodiAgentConversation.withPhoneCard(List.of(), null)).isEmpty();
  }

  @Test
  void givenStoreApp_whenAlarmParaphrases_thenSameIntentCardOnAgentEngine() throws Exception {
    // given: 직접 조작이 없는 앱에서도 알람은 기본 앱으로 연다. 여러 말투 → 같은 카드.
    var alarm = Map.<String, Object>of("app", "ALARM", "action", "SET", "when", "07:30", "target", "등원 준비");
    var bodies = new CopyOnWriteArrayList<JsonNode>();
    var replies = withServer(bodies, (exchange, call) -> sendToolUse(exchange, alarm), transport ->
        List.of("내일 7시 반에 깨워 줘", "7시 30분 알람 맞춰", "아침 7시 반 등원 준비 알람").stream()
            .map(text -> transport.answer(List.of(), text, null, null)).toList());
    // then
    for (var reply : replies) {
      assertThat(reply.phone().cardStatus()).isEqualTo("phone_intent");
      assertThat(reply.phone().device()).containsEntry("app", "ALARM").containsEntry("when", "07:30");
    }
    assertThat(lastUserText(bodies.getFirst())).isEqualTo("내일 7시 반에 깨워 줘");
    var tools = bodies.getFirst().path("tools");
    assertThat(tools.get(tools.size() - 1).path("description").asText())
        .contains("알람·타이머·일정", "권한이 없어도");
  }

  @Test
  void givenStoreApp_whenOwnerAsksToOpenApp_thenOpenAppCardCarriesOnlyTheSpokenName() throws Exception {
    // given: 「배달앱 켜 줘」 → 모델이 APP OPEN 을 부른다. 서버로는 말한 이름만 오고 설치된 앱 목록은 오지 않는다.
    var open = Map.<String, Object>of("app", "APP", "action", "OPEN", "target", "배달앱");
    var bodies = new CopyOnWriteArrayList<JsonNode>();
    // when
    var reply = withServer(bodies, (exchange, call) -> sendToolUse(exchange, open), transport ->
        transport.answer(List.of(), "배달앱 켜 줘", null, null));
    var cards = CodiAgentConversation.withPhoneCard(List.of(), reply.phone());
    // then
    assertThat(reply.phone().cardStatus()).isEqualTo("phone_open_app");
    assertThat(reply.text()).contains("앱 열기", "배달앱");
    assertThat(cards.getFirst().type()).isEqualTo("PHONE_ACTION");
    assertThat(cards.getFirst().status()).isEqualTo("phone_open_app");
    assertThat(cards.getFirst().phone()).containsEntry("app", "APP").containsEntry("action", "OPEN")
        .containsEntry("target", "배달앱");
    var tools = bodies.getFirst().path("tools");
    assertThat(tools.get(tools.size() - 1).path("description").asText()).contains("app=APP");
  }
}
