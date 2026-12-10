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

/** 학생 코디: 자유대화(luna)·공부(terra)만, 학원 핵심 업무(sol) 없음. 두 공급자 모두. OpenAI는 로컬 서버로 흉내 낸다. */
class CodiStudentModelsTest {
  @TempDir Path directory;
  final JsonMapper json = JsonMapper.builder().build();
  final Clock clock = Clock.fixed(Instant.parse("2026-12-28T09:00:00Z"), ZoneOffset.UTC);
  final List<JsonNode> requests = new CopyOnWriteArrayList<>();
  final Map<String, String> texts = new ConcurrentHashMap<>();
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
      byte[] out = ("{\"model\":\"" + model + "\",\"usage\":{\"input_tokens\":10,\"output_tokens\":2,"
          + "\"input_tokens_details\":{\"cached_tokens\":4}},\"output\":[{\"type\":\"message\",\"content\":"
          + "[{\"type\":\"output_text\",\"text\":" + json.writeValueAsString(texts.getOrDefault(model, "응!"))
          + "}]}]}").getBytes(StandardCharsets.UTF_8);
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
  void givenStudentProblemPhoto_whenAsked_thenTerraSolvesItWithoutLuna() throws Exception {
    // given
    texts.put("terra", "① 힌트 ② 풀이 ③ 정답");
    var models = new CodiStudentModels(new CodiBrain("chatgpt"), openAi(), engine);
    // when
    var result = models.reply(INSTRUCTIONS, List.of(), "이 문제 풀어 줘", new byte[] {1, 2, 3}, "image/jpeg", claudeParams);
    // then
    assertThat(models()).containsExactly("terra");
    assertThat(result.tier()).isEqualTo("light");
    var content = requests.getFirst().path("input").get(0).path("content");
    assertThat(content.get(0).path("type").asText()).isEqualTo("input_image");
    assertThat(requests.getFirst().path("instructions").asText()).doesNotContain(CodiEscalation.MARKER);
  }

  @Test
  void givenLunaEscalatesForAStudent_whenAsked_thenTerraAnswersNeverSolAndUsageIsSummed() throws Exception {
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
  void givenWorkTierOnEitherProvider_whenStudentEscalates_thenStudentNeverReachesWork() throws Exception {
    // given: 학원 핵심 업무 자리를 Claude로 바꿔도 학생은 그 자리를 쓰지 않는다
    texts.put("luna", CodiEscalation.MARKER);
    var brain = new CodiBrain("chatgpt", "", "", "claude", "claude-chat", "claude-light", "claude-work");
    var models = new CodiStudentModels(brain, openAi(), engine);
    // when
    models.reply(INSTRUCTIONS, List.of(), "질문", null, null, claudeParams);
    // then
    assertThat(models()).containsExactly("luna", "terra").doesNotContain("sol");
    verifyNoInteractions(engine);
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
    verify(gpt, org.mockito.Mockito.never()).student(any(), any(), any(), any(), any(), any());
  }

  @Test
  void givenClaudeStudentChatEscalates_whenAsked_thenClaudeLightModelAnswersNotWork() {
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
