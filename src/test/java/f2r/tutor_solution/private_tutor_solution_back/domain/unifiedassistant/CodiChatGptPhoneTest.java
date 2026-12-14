package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.sun.net.httpserver.HttpServer;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** OpenAI 경로의 휴대폰 카드(phone_action) — Claude 경로(CodiMessages.phoneTool·receive)와 같은 도구·같은 카드. */
class CodiChatGptPhoneTest {
  @TempDir Path directory;
  final JsonMapper json = JsonMapper.builder().build();
  final Clock clock = Clock.fixed(Instant.parse("2026-12-10T09:25:00Z"), ZoneOffset.UTC);
  final List<JsonNode> requests = new CopyOnWriteArrayList<>();
  /** 차례대로 돌려줄 응답 output 배열(JSON). 비면 「네」 메시지. */
  final ConcurrentLinkedQueue<String> outputs = new ConcurrentLinkedQueue<>();
  HttpServer server;

  static final CodiBrain.Route FREE = CodiBrain.route(false, false, false);
  static final CodiBrain.Route ACADEMY = CodiBrain.route(true, false, false);

  @BeforeEach
  void start() throws Exception {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/v1/responses", exchange -> {
      var body = json.readTree(exchange.getRequestBody());
      requests.add(body);
      String output = outputs.poll();
      if (output == null) output = message("네");
      byte[] out = ("data: {\"type\":\"response.completed\",\"response\":{\"model\":\""
          + body.path("model").asText() + "\",\"usage\":{\"input_tokens\":10,\"output_tokens\":2,"
          + "\"input_tokens_details\":{\"cached_tokens\":4}},\"output\":" + output + "}}\n\n")
          .getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
      exchange.sendResponseHeaders(200, out.length);
      try (var stream = exchange.getResponseBody()) { stream.write(out); }
    });
    server.start();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  private String message(String text) {
    return "[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":" + json.writeValueAsString(text) + "}]}]";
  }

  private String phoneCall(String callId, Map<String, Object> args) {
    return "[{\"type\":\"function_call\",\"call_id\":\"" + callId + "\",\"name\":\"" + CodiPhoneAction.TOOL
        + "\",\"arguments\":" + json.writeValueAsString(json.writeValueAsString(args)) + "}]";
  }

  private CodiChatGpt provider() throws Exception {
    var key = Files.writeString(directory.resolve("key"), "sk-fixture");
    return new CodiChatGpt("luna", "terra", "sol", key.toString(), clock, json, HttpClient.newHttpClient(),
        URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/responses"));
  }

  private static CodiTurns turns(CodiChatGpt provider) {
    return new CodiTurns(new CodiBrain("chatgpt"), provider, mock(CodiMessages.class));
  }

  private static CodiToolActivity quiet() {
    return new CodiToolActivity(ignored -> {}, ignored -> {});
  }

  /** 사용자 차례 바로 앞 developer 메시지(이번 턴 맥락). */
  private static String turnContext(JsonNode request) {
    var input = request.path("input");
    var item = input.get(input.size() - 2);
    assertThat(item.path("role").asText()).isEqualTo("developer");
    return item.path("content").asText();
  }

  /** 마지막 사용자 차례. */
  private static String userTurn(JsonNode request) {
    var input = request.path("input");
    return input.get(input.size() - 1).toString();
  }

  private static JsonNode phoneFunction(JsonNode request) {
    for (var tool : request.path("tools"))
      if ("function".equals(tool.path("type").asText()) && CodiPhoneAction.TOOL.equals(tool.path("name").asText()))
        return tool;
    return null;
  }

  @Test
  void givenLightAndWorkTiers_whenAnswering_thenPhoneFunctionMatchesClaudePhoneTool() throws Exception {
    // given
    var provider = provider();
    var claudeTool = CodiMessages.phoneTool();
    // when
    provider.answer(List.of(), "안녕", null, null, quiet(), CodiBrain.Tier.LIGHT, true);
    provider.answer(List.of(), "안녕", null, null, quiet(), CodiBrain.Tier.WORK, true);
    // then
    for (var request : requests) {
      var tool = phoneFunction(request);
      assertThat(tool).isNotNull();
      assertThat(tool.path("name").asText()).isEqualTo(claudeTool.name());
      assertThat(tool.path("description").asText()).isEqualTo(claudeTool.description().orElseThrow());
      assertThat(tool.path("strict").asBoolean()).isFalse();
      var properties = new ArrayList<String>();
      tool.path("parameters").path("properties").propertyNames().forEach(properties::add);
      assertThat(properties).containsExactlyElementsOf(CodiPhoneAction.schema().keySet());
      assertThat(tool.path("parameters").path("required").toString()).isEqualTo("[\"app\",\"action\"]");
      // 웹 검색은 그대로 앞에 있고 휴대폰 함수는 마지막 도구다.
      assertThat(request.path("tools").get(0).path("type").asText()).isEqualTo("web_search");
      assertThat(request.path("tools").get(request.path("tools").size() - 1)).isEqualTo(tool);
    }
  }

  @Test
  void givenCameraFrameWithQuestion_whenAnswering_thenFrameQuestionAndWebSearchGoInOneRequest() throws Exception {
    // given: 「보여 주며 묻기」 장면 한 장 + 질문(일반 사진 첨부와 같은 길)
    var provider = provider();
    var frame = new CodiGradingPhotos(List.of(new CodiGradingPhotos.Photo("사진", new byte[] {(byte) 0xff, (byte) 0xd8})), "frame");
    // when
    provider.answer(List.of(), "이거 어떻게 써?", frame, null, quiet(), CodiBrain.Tier.WORK, true);
    // then: 모델이 장면을 보고, 검색할지는 모델이 정한다(웹 검색 도구가 붙어 있고 고정 지시에 공식 설명서·출처 방식이 있다)
    var request = requests.getFirst();
    assertThat(userTurn(request)).contains("이거 어떻게 써?", "input_image", "data:image/jpeg;base64,/9g=");
    assertThat(request.path("tools").get(0).path("type").asText()).isEqualTo("web_search");
    assertThat(request.path("instructions").asText()).startsWith(CodiMessages.HEADER);
  }

  @Test
  void givenPhoneScreenPhotosQueued_whenAnswering_thenEachFollowsAsLabeledUserImageInNextRequest() throws Exception {
    // given: 첫 응답 동안 phone_screen_read 한 장과 phone_task 한 장이 턴에 맡겨졌다(호스티드 MCP 결과는 글만 모델에 간다)
    var provider = provider();
    var turn = mock(CodiAgentMcp.Turn.class);
    when(turn.url()).thenReturn("https://example.test/mcp");
    when(turn.bearer()).thenReturn("fixture-turn");
    var screen = new CodiAgentMcp.GradingImages(0, List.of("화면 사진(가림 처리됨) 1/1"), List.of(new byte[] {(byte) 0xff, (byte) 0xd8}),
        CodiAgentMcp.PHONE_SCREEN_READ, List.of("image/jpeg"));
    var task = new CodiAgentMcp.GradingImages(0, List.of("화면 사진(가림 처리됨) 1/1"), List.of(new byte[] {1, 2}),
        CodiAgentMcp.PHONE_TASK, List.of("image/jpeg"));
    when(turn.takeGradingPhotos()).thenReturn(List.of(screen, task)).thenReturn(List.of());
    outputs.add(message("화면을 읽었어요."));
    outputs.add(message("카카오톡 대화방이 열려 있어요."));

    // when
    var reply = provider.answer(List.of(), "지금 화면에 뭐 떠 있어?", null, turn, quiet(), CodiBrain.Tier.WORK, true);

    // then: 두 번째 요청 끝에 사진마다 사용자 차례(머리줄 + 그림)가 붙고, 답은 그림을 본 뒤의 답이다
    assertThat(requests).hasSize(2);
    var input = requests.get(1).path("input");
    var screenTurn = input.get(input.size() - 2);
    var taskTurn = input.get(input.size() - 1);
    assertThat(screenTurn.path("role").asText()).isEqualTo("user");
    assertThat(screenTurn.path("content").get(0).path("text").asText()).isEqualTo("phone_screen_read 결과 · 화면 사진(가림 처리됨) 1/1");
    assertThat(screenTurn.path("content").get(1).path("type").asText()).isEqualTo("input_image");
    assertThat(screenTurn.path("content").get(1).path("image_url").asText()).isEqualTo("data:image/jpeg;base64,/9g=");
    assertThat(taskTurn.path("content").get(0).path("text").asText()).isEqualTo("phone_task 결과 · 화면 사진(가림 처리됨) 1/1");
    assertThat(taskTurn.path("content").get(1).path("image_url").asText()).isEqualTo("data:image/jpeg;base64,AQI=");
    assertThat(requests.get(1).path("model").asText()).isEqualTo(requests.get(0).path("model").asText());
    assertThat(reply.text()).isEqualTo("카카오톡 대화방이 열려 있어요.");
  }

  @Test
  void givenAlarmFunctionCall_whenAnswering_thenSameCardPlanAsClaudeAndTurnCompletes() throws Exception {
    // given
    Map<String, Object> args = Map.of("app", "ALARM", "action", "SET", "when", "07:00", "target", "기상");
    outputs.add(phoneCall("call_1", args));
    var provider = provider();
    // when
    var reply = provider.answer(List.of(), "내일 7시 알람", null, null, quiet(), CodiBrain.Tier.LIGHT, true);
    // then
    var expected = CodiPhoneAction.parse(args, true);
    assertThat(reply.phone()).isEqualTo(expected);
    assertThat(reply.text()).isEqualTo(CodiPhoneAction.withCard("", expected));
    assertThat(CodiPhoneAction.visibleReply(reply.text(), true)).isEqualTo(CodiPhoneAction.CARD_BELOW);
    assertThat(reply.model()).isEqualTo("terra");
    assertThat(requests).hasSize(1);
    var cards = CodiAgentConversation.withPhoneCard(List.of(), reply.phone());
    assertThat(cards).singleElement().satisfies(card -> {
      assertThat(card.type()).isEqualTo(CodiPhoneAction.CARD);
      assertThat(card.status()).isEqualTo("phone_intent");
      assertThat(card.phone()).containsEntry("app", "ALARM").containsEntry("when", "07:00");
    });
  }

  @Test
  void givenInvalidKakaoCall_whenAnswering_thenFunctionCallOutputCarriesReasonAndModelFinishes() throws Exception {
    // given
    outputs.add(phoneCall("call_k", Map.of("app", "KAKAOTALK", "action", "SEND", "message", "늦어요")));
    outputs.add(message("어느 채팅방에 보낼까요?"));
    var provider = provider();
    // when
    var reply = provider.answer(List.of(), "카톡 보내 줘", null, null, quiet(), CodiBrain.Tier.LIGHT, true);
    // then
    assertThat(reply.phone()).isNull();
    assertThat(reply.text()).isEqualTo("어느 채팅방에 보낼까요?");
    assertThat(requests).hasSize(2);
    JsonNode output = null;
    for (var item : requests.get(1).path("input"))
      if ("function_call_output".equals(item.path("type").asText())) output = item;
    assertThat(output).isNotNull();
    assertThat(output.path("call_id").asText()).isEqualTo("call_k");
    assertThat(output.path("output").asText()).isEqualTo("보낼 채팅방 이름을 알려 주세요.");
  }

  @Test
  void givenDelegationWithOneWordNo_whenAnswering_thenFunctionOutputAsksForFullInstructionAndNoCard() throws Exception {
    // given: 운영(2026-12-11) 「Claude에게 맡길 지시: [코디 위임] NO」. 모델은 도구 오류를 듣고 직접 답한다.
    outputs.add(phoneCall("call_no", Map.of("app", "ASSISTANT_A", "action", "DELEGATE", "message", "NO")));
    outputs.add(message("오늘 수업 정리입니다."));
    var provider = provider();
    // when
    var reply = provider.answer(List.of(), "오늘 수업 정리해 줘", null, null, quiet(), CodiBrain.Tier.WORK, true);
    // then
    assertThat(reply.phone()).isNull();
    assertThat(reply.text()).isEqualTo("오늘 수업 정리입니다.");
    assertThat(requests).hasSize(2);
    JsonNode output = null;
    for (var item : requests.get(1).path("input"))
      if ("function_call_output".equals(item.path("type").asText())) output = item;
    assertThat(output).isNotNull();
    assertThat(output.path("call_id").asText()).isEqualTo("call_no");
    assertThat(output.path("output").asText()).contains("지시 전문", "「NO」, 낱말 1개", "코디가 직접 할 수 있습니다");
  }

  @Test
  void givenHelperConnected_whenTurnIsSentToChatGpt_thenTurnContextSaysPhoneTaskCanDoItAndUserTurnIsOnlyUserText() throws Exception {
    // given: 「코디 도우미」가 접속해 있는 턴
    var body = new CodiWorkAgent.Request(UUID.randomUUID(), null, "내일 오후 3시에 상담 일정 만들어 줘", null, null, false, List.of(),
        true, null, List.of());
    String situation = CodiAgentConversation.turnContext("", "", body,
        f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Snapshot.of(true));
    var provider = provider();
    // when
    CodiMessages.withSituation(situation, () -> turns(provider).answer("auto", ACADEMY, List.of(), "내일 오후 3시에 상담 일정 만들어 줘",
        "내일 오후 3시에 상담 일정 만들어 줘", null, null, quiet(), true));
    // then
    var request = requests.getFirst();
    assertThat(turnContext(request))
        .contains("현재 한국 시간", "(내일 ", "[기기 상태] 「코디 도우미」 연결됨.");
    assertThat(userTurn(request)).doesNotContain("[기기 상태]", "코디 도우미");
  }

  @Test
  void givenAssistantSlotsAndPhoneReady_whenTurnIsSent_thenDeviceLinesAreInTurnContextAndUserTurnIsOnlyTheUserText() throws Exception {
    // given
    var body = new CodiWorkAgent.Request(UUID.randomUUID(), null, "휴대폰 기능 찾아보겠니", null, null, false, List.of(),
        true, null, List.of(3, 1));
    String situation = CodiAgentConversation.turnContext("", "", body);
    var provider = provider();
    // when
    CodiMessages.withSituation(situation, () -> turns(provider).answer("auto", ACADEMY, List.of(), "휴대폰 기능 찾아보겠니",
        "휴대폰 기능 찾아보겠니", null, null, quiet(), true));
    // then: 기기 상태·등록 비서 앱 줄은 이번 턴 맥락(사용자 차례 앞 developer 메시지)에, 사용자 차례에는 사용자 글만
    assertThat(CodiAgentConversation.deviceNote(body))
        .isEqualTo(CodiPhoneAction.readinessNote(true) + "\n[휴대폰의 다른 비서 앱 — 이 대화·자료를 보지 못함] 이름 없음=ASSISTANT_A, 이름 없음=ASSISTANT_3");
    var request = requests.getFirst();
    assertThat(request.path("instructions").asText()).startsWith(CodiMessages.HEADER).doesNotContain("[기기 상태]");
    assertThat(turnContext(request))
        .contains(CodiPhoneAction.readinessNote(true).strip(),
            "[휴대폰의 다른 비서 앱 — 이 대화·자료를 보지 못함] 이름 없음=ASSISTANT_A, 이름 없음=ASSISTANT_3");
    String input = userTurn(request);
    assertThat(input).contains("휴대폰 기능 찾아보겠니").doesNotContain("[기기 상태]", "다른 비서 앱");
  }

  @Test
  void givenFreeTurnPhoneRequest_whenLightTierCallsPhoneFunction_thenCardInOneCallWithNoChatFirst() throws Exception {
    // given
    Map<String, Object> args = Map.of("app", "TIMER", "action", "START", "minutes", 10);
    outputs.add(phoneCall("call_t", args));
    var provider = provider();
    // when
    var reply = turns(provider).answer("auto", FREE, List.of(), "10분 타이머", "10분 타이머", null, null, quiet(), false);
    // then
    assertThat(requests).hasSize(1);
    assertThat(requests.getFirst().path("model").asText()).isEqualTo("terra");
    assertThat(phoneFunction(requests.getFirst())).isNotNull();
    assertThat(reply.phone()).isEqualTo(CodiPhoneAction.parse(args, false));
    assertThat(reply.text()).isEqualTo(CodiPhoneAction.withCard("", reply.phone()));
  }
}
