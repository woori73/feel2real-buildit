package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;
import com.anthropic.models.messages.Usage;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 학생 코디(원장 결정 2026-12-10): 원장과 같은 세 자리(자유대화 luna → 넘기면 terra, 사진·비서 비교 sol), 학생 도구 세 개, 원장 F2R 도구 없음.
 * 두 공급자 모두. OpenAI는 로컬 서버로 흉내 낸다.
 */
class CodiStudentModelsTest {
  @TempDir Path directory;
  final JsonMapper json = JsonMapper.builder().build();
  final Clock clock = Clock.fixed(Instant.parse("2026-12-28T09:00:00Z"), ZoneOffset.UTC);
  final List<JsonNode> requests = new CopyOnWriteArrayList<>();
  final Map<String, String> texts = new ConcurrentHashMap<>();
  /** 모델 → 처음 부를 함수 이름(함수 결과를 받으면 texts의 글로 답한다). */
  final Map<String, String> calls = new ConcurrentHashMap<>();
  final ClaudeCodiChatEngine engine = mock(ClaudeCodiChatEngine.class);
  final BiFunction<String, String, MessageCreateParams> claudeParams = (model, rule) -> MessageCreateParams.builder()
      .model(model).maxTokens(10).addUserMessage(rule == null ? "q" : rule).build();
  static final String INSTRUCTIONS = "[학생]\n- 호칭: 하늘\n[우리 학교 자료]\n- 2학기 디지털 모의고사 3회";
  HttpServer server;

  @BeforeEach
  void start() throws Exception {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/v1/responses", exchange -> {
      var body = json.readTree(exchange.getRequestBody());
      requests.add(body);
      String model = body.path("model").asText();
      boolean answered = body.path("input").toString().contains("function_call_output");
      String output = calls.containsKey(model) && !answered
          ? "[{\"type\":\"function_call\",\"call_id\":\"call_1\",\"name\":\"" + calls.get(model)
              + "\",\"arguments\":\"{\\\"studentId\\\":99}\"}]"
          : "[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":"
              + json.writeValueAsString(texts.getOrDefault(model, "응!")) + "}]}]";
      byte[] out = ("{\"model\":\"" + model + "\",\"usage\":{\"input_tokens\":10,\"output_tokens\":2,"
          + "\"input_tokens_details\":{\"cached_tokens\":4}},\"output\":" + output + "}").getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().set("Content-Type", "application/json");
      exchange.sendResponseHeaders(200, out.length);
      try (var stream = exchange.getResponseBody()) { stream.write(out); }
    });
    server.start();
  }

  @AfterEach
  void stop() {
    server.stop(0);
  }

  private CodiChatGpt openAi() throws Exception {
    var key = Files.writeString(directory.resolve("key"), "sk-fixture");
    return new CodiChatGpt("luna", "terra", "sol", key.toString(), clock, json, HttpClient.newHttpClient(),
        URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/responses"));
  }

  private List<String> models() {
    return requests.stream().map(r -> r.path("model").asText()).toList();
  }

  private static Message claudeReply(String text, String model) {
    Message m = mock(Message.class);
    ContentBlock block = mock(ContentBlock.class);
    TextBlock t = mock(TextBlock.class);
    when(t.text()).thenReturn(text);
    when(block.text()).thenReturn(Optional.of(t));
    when(m.content()).thenReturn(List.of(block));
    when(m.stopReason()).thenReturn(Optional.of(StopReason.END_TURN));
    when(m.model()).thenReturn(com.anthropic.models.messages.Model.of(model));
    Usage u = mock(Usage.class);
    when(u.inputTokens()).thenReturn(100L);
    when(u.outputTokens()).thenReturn(10L);
    when(u.cacheReadInputTokens()).thenReturn(Optional.of(0L));
    when(u.cacheCreationInputTokens()).thenReturn(Optional.of(0L));
    when(m.usage()).thenReturn(u);
    return m;
  }

  /** 학생 도구 흉내: 부른 이름·인자만 적고, 학생 본인 자료 모양의 결과를 돌려준다. */
  static final class RecordingTools implements CodiStudentModels.Tools {
    final List<String> ran = new CopyOnWriteArrayList<>();
    final List<Map<String, Object>> arguments = new CopyOnWriteArrayList<>();

    @Override
    public List<CodiStudentModels.ToolSpec> specs() {
      var schema = Map.<String, Object>of("type", "object", "properties", Map.of(), "required", List.of(),
          "additionalProperties", false);
      return List.of(new CodiStudentModels.ToolSpec("student_mock_exams", "내 디지털 모의고사", schema),
          new CodiStudentModels.ToolSpec("student_materials", "내 학습 자료", schema),
          new CodiStudentModels.ToolSpec("student_phone_action", "휴대폰 카드", schema));
    }

    @Override
    public String run(String name, Map<String, Object> args) {
      ran.add(name);
      arguments.add(args);
      return "{\"exams\":[{\"title\":\"3회\",\"status\":\"NOT_STARTED\"}]}";
    }
  }

  private static Message claudeToolUse(String name) {
    Message m = mock(Message.class);
    ContentBlock block = mock(ContentBlock.class);
    var input = com.anthropic.core.JsonValue.from(Map.of("studentId", 99));
    var use = mock(com.anthropic.models.messages.ToolUseBlock.class);
    when(use.id()).thenReturn("tool_use_1");
    when(use.name()).thenReturn(name);
    when(use._input()).thenReturn(input);
    when(block.toolUse()).thenReturn(Optional.of(use));
    when(block.text()).thenReturn(Optional.empty());
    when(block.toParam()).thenReturn(com.anthropic.models.messages.ContentBlockParam.ofToolUse(
        com.anthropic.models.messages.ToolUseBlockParam.builder().id("tool_use_1").name(name).input(input).build()));
    when(m.content()).thenReturn(List.of(block));
    when(m.stopReason()).thenReturn(Optional.of(StopReason.TOOL_USE));
    Usage u = mock(Usage.class);
    when(u.inputTokens()).thenReturn(100L);
    when(u.outputTokens()).thenReturn(10L);
    when(u.cacheReadInputTokens()).thenReturn(Optional.of(0L));
    when(u.cacheCreationInputTokens()).thenReturn(Optional.of(0L));
    when(m.usage()).thenReturn(u);
    return m;
  }

  @Test
  void givenStudentMockExamQuestion_whenAsked_thenLunaAnswersWithStudentContextAndOnlyStudentTools() throws Exception {
    // given
    texts.put("luna", "3회 모의고사는 금요일이야!");
    var models = new CodiStudentModels(new CodiBrain("chatgpt"), openAi(), engine);
    // when
    var result = models.reply(INSTRUCTIONS, List.of(), "디지털 모의고사 언제야?", null, null, claudeParams);
    // then
    assertThat(models()).containsExactly("luna");
    assertThat(result.tier()).isEqualTo("chat");
    assertThat(result.text()).isEqualTo("3회 모의고사는 금요일이야!");
    var request = requests.getFirst();
    assertThat(request.path("instructions").asText()).startsWith(INSTRUCTIONS).endsWith(CodiEscalation.STUDENT_RULE);
    assertThat(request.path("tools")).hasSize(1);
    assertThat(request.path("tools").get(0).path("type").asText()).isEqualTo("web_search");
    assertThat(request.path("store").asBoolean(true)).isFalse();
    verifyNoInteractions(engine);
  }

  @Test
  void givenStudentProblemPhoto_whenAsked_thenSolSolvesItLikeOwnersWithoutLuna() throws Exception {
    // given
    texts.put("sol", "① 힌트 ② 풀이 ③ 정답");
    var models = new CodiStudentModels(new CodiBrain("chatgpt"), openAi(), engine);
    // when
    var result = models.reply(INSTRUCTIONS, List.of(), "이 문제 풀어 줘", new byte[] {1, 2, 3}, "image/jpeg", claudeParams);
    // then
    assertThat(models()).containsExactly("sol");
    assertThat(result.tier()).isEqualTo("work");
    var content = requests.getFirst().path("input").get(0).path("content");
    assertThat(content.get(0).path("type").asText()).isEqualTo("input_image");
    assertThat(requests.getFirst().path("instructions").asText()).doesNotContain(CodiEscalation.MARKER);
  }

  @Test
  void givenLunaEscalatesFromAcademyFreeStudentContext_whenAsked_thenTerraAnswersAndUsageIsSummed() throws Exception {
    // given
    texts.put("luna", CodiEscalation.MARKER);
    texts.put("terra", "단계별로 보자.");
    var models = new CodiStudentModels(new CodiBrain("chatgpt"), openAi(), engine);
    // when
    var result = models.reply(INSTRUCTIONS, List.of(new CodiStudentModels.Exchange("안녕", "안녕!")), "이차함수 설명해 줘",
        null, null, claudeParams);
    // then
    assertThat(models()).containsExactly("luna", "terra");
    assertThat(result.text()).isEqualTo("단계별로 보자.");
    assertThat(result.input()).isEqualTo(12);
    assertThat(result.cacheRead()).isEqualTo(8);
  }

  @Test
  void givenStudentEscalates_whenAsked_thenItGoesToLightNotWorkEvenIfWorkIsAnotherProvider() throws Exception {
    // given: 학생 글 턴은 학원 도구가 없는 턴이라 넘기면 일반 업무(terra) — 원장의 비학원 턴과 같다
    texts.put("luna", CodiEscalation.MARKER);
    var brain = new CodiBrain("chatgpt", "", "", "claude", "claude-chat", "claude-light", "claude-work");
    var models = new CodiStudentModels(brain, openAi(), engine);
    // when
    models.reply(INSTRUCTIONS, List.of(), "질문", null, null, claudeParams);
    // then
    assertThat(models()).containsExactly("luna", "terra");
    verifyNoInteractions(engine);
  }

  @Test
  void givenStudentMockExamQuestion_whenLunaCallsTheTool_thenStudentMockExamsRunsOnChatTier() throws Exception {
    // given: luna가 student_mock_exams를 부르고(인자에 다른 학생 번호를 넣어도) 결과를 받아 답한다
    calls.put("luna", "student_mock_exams");
    texts.put("luna", "3회는 아직 안 봤어. 링크 눌러서 시작해!");
    var tools = new RecordingTools();
    var models = new CodiStudentModels(new CodiBrain("chatgpt"), openAi(), engine);
    // when
    var result = models.reply(INSTRUCTIONS, List.of(), "내 디지털 모의고사 뭐 남았어?", null, null, claudeParams, tools);
    // then
    assertThat(models()).containsExactly("luna", "luna");
    assertThat(result.tier()).isEqualTo("chat");
    assertThat(result.text()).contains("3회");
    assertThat(tools.ran).containsExactly("student_mock_exams");
    assertThat(tools.arguments.getFirst()).containsEntry("studentId", 99);
    var second = requests.get(1);
    assertThat(second.path("input").toString()).contains("function_call_output").contains("call_1").contains("exams");
    assertThat(second.path("include").toString()).contains("reasoning.encrypted_content");
    assertThat(result.input()).isEqualTo(12);
  }

  @Test
  void givenStudentTools_whenRequestIsBuilt_thenOnlyWebSearchAndStudentFunctionsNeverOwnerF2rTools() throws Exception {
    // given
    var models = new CodiStudentModels(new CodiBrain("chatgpt"), openAi(), engine);
    // when
    models.reply(INSTRUCTIONS, List.of(), "안녕", null, null, claudeParams, new RecordingTools());
    // then
    var tools = requests.getFirst().path("tools");
    assertThat(tools).hasSize(4);
    for (var tool : tools) assertThat(tool.path("type").asText()).isIn("web_search", "function");
    assertThat(tools.toString()).doesNotContain("\"mcp\"").doesNotContain("server_url").doesNotContain("f2r_");
    assertThat(tools.get(1).path("name").asText()).isEqualTo("student_mock_exams");
    assertThat(tools.get(3).path("name").asText()).isEqualTo("student_phone_action");
  }

  @Test
  void givenStudentDelegatedToTwoAssistants_whenComparing_thenSolComparesAndPhoneNumbersAreMasked() throws Exception {
    // given
    texts.put("sol", "둘 다 금요일이라고 해. (둘 다)");
    var models = new CodiStudentModels(new CodiBrain("chatgpt"), openAi(), engine);
    var answers = json.readTree("[{\"source\":\"비서 A\",\"text\":\"금요일 010-1234-5678\",\"ok\":true},"
        + "{\"source\":\"비서 B\",\"text\":\"금요일\",\"ok\":true}]");
    // when
    var report = models.compareAssistants(answers);
    // then
    assertThat(models()).containsExactly("sol");
    assertThat(report.text()).contains("금요일");
    assertThat(requests.getFirst().path("input").asText()).doesNotContain("010-1234-5678").contains("가림");
  }

  @Test
  void givenClaudeStudentChatCallsMockExamTool_whenAsked_thenToolResultGoesBackAndToolDefinitionsAreCached() {
    // given
    var brain = new CodiBrain("claude", "", "", "", "claude-chat", "claude-light", "claude-work");
    var use = claudeToolUse("student_mock_exams");
    var done = claudeReply("3회 남았어!", "claude-chat");
    var seen = new java.util.ArrayList<MessageCreateParams>();
    when(engine.studentAttempt(any(), eq(false))).thenAnswer(inv -> {
      seen.add(inv.getArgument(0));
      return seen.size() == 1 ? use : done;
    });
    var tools = new RecordingTools();
    var models = new CodiStudentModels(brain, mock(CodiChatGpt.class), engine);
    // when
    var result = models.reply(INSTRUCTIONS, List.of(), "내 모의고사 점수 알려 줘", null, null, claudeParams, tools);
    // then
    assertThat(result.text()).isEqualTo("3회 남았어!");
    assertThat(result.tier()).isEqualTo("chat");
    assertThat(tools.ran).containsExactly("student_mock_exams");
    var first = seen.get(0);
    assertThat(first.tools().orElseThrow()).hasSize(3);
    var last = first.tools().orElseThrow().getLast().asTool();
    assertThat(last.name()).isEqualTo("student_phone_action");
    assertThat(last.cacheControl()).isPresent();
    assertThat(seen.get(1).messages().getLast().toString()).contains("tool_use_1").contains("exams");
    assertThat(result.input()).isEqualTo(200);
  }

  @Test
  void givenDefaultBrainClaude_whenStudentAsks_thenClaudeChatModelAnswersAndOpenAiIsNotCalled() throws Exception {
    // given
    var brain = new CodiBrain("claude", "", "", "", "claude-chat", "claude-light", "claude-work");
    var gpt = mock(CodiChatGpt.class);
    var reply = claudeReply("안녕 하늘!", "claude-chat");
    when(engine.studentAttempt(any(), anyBoolean())).thenReturn(reply);
    var models = new CodiStudentModels(brain, gpt, engine);
    // when
    var result = models.reply(INSTRUCTIONS, List.of(), "안녕", null, null, claudeParams);
    // then
    assertThat(result.model()).isEqualTo("claude-chat");
    verify(engine).studentAttempt(any(), eq(false));
    verify(gpt, org.mockito.Mockito.never()).student(any(), any(), any(), any(), any(), any(), any());
  }

  @Test
  void givenClaudeStudentChatEscalates_whenAsked_thenClaudeLightModelAnswers() {
    // given
    var brain = new CodiBrain("claude", "", "", "", "claude-chat", "claude-light", "claude-work");
    var marker = claudeReply(CodiEscalation.MARKER, "claude-chat");
    var light = claudeReply("풀이야.", "claude-light");
    when(engine.studentAttempt(any(), eq(false))).thenReturn(marker);
    when(engine.studentAttempt(any(), eq(true))).thenReturn(light);
    var models = new CodiStudentModels(brain, mock(CodiChatGpt.class), engine);
    // when
    var result = models.reply(INSTRUCTIONS, List.of(), "질문", null, null, (model, rule) -> {
      assertThat(model).isNotEqualTo("claude-work");
      return claudeParams.apply(model, rule);
    });
    // then
    assertThat(result.model()).isEqualTo("claude-light");
    assertThat(result.input()).isEqualTo(200);
  }
}
