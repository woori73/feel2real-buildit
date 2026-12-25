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
 * 학생 코디(원장 결정 2026-12-10·12-11): 글은 terra, 사진·비서 비교는 sol(가벼운 첫 단계 없음), 학생 도구 세 개, 원장 F2R 도구 없음.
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
  void givenStudentMockExamQuestion_whenAsked_thenTerraAnswersFirstWithStudentContextAndOnlyStudentTools() throws Exception {
    // given: 가벼운 첫 단계(CHAT)는 없다(원장 결정 2026-12-11)
    texts.put("terra", "3회 모의고사는 금요일이야!");
    var models = new CodiStudentModels(new CodiBrain("chatgpt"), openAi(), engine);
    // when
    var result = models.reply(INSTRUCTIONS, List.of(), "디지털 모의고사 언제야?", null, null, claudeParams);
    // then
    assertThat(models()).containsExactly("terra");
    assertThat(result.tier()).isEqualTo("light");
    assertThat(result.text()).isEqualTo("3회 모의고사는 금요일이야!");
    var request = requests.getFirst();
    assertThat(request.path("instructions").asText()).startsWith(INSTRUCTIONS);
    assertThat(request.path("tools")).hasSize(1);
    assertThat(request.path("tools").get(0).path("type").asText()).isEqualTo("web_search");
    assertThat(request.path("store").asBoolean(true)).isFalse();
    verifyNoInteractions(engine);
  }

  @Test
  void givenStudentProblemPhoto_whenAsked_thenSolSolvesItLikeOwners() throws Exception {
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
  }

  @Test
  void givenStudentHistory_whenAsked_thenTerraAnswersInOneCallAndUsageExcludesCacheReads() throws Exception {
    // given
    texts.put("terra", "단계별로 보자.");
    var models = new CodiStudentModels(new CodiBrain("chatgpt"), openAi(), engine);
    // when
    var result = models.reply(INSTRUCTIONS, List.of(new CodiStudentModels.Exchange("안녕", "안녕!")), "이차함수 설명해 줘",
        null, null, claudeParams);
    // then
    assertThat(models()).containsExactly("terra");
    assertThat(result.text()).isEqualTo("단계별로 보자.");
    assertThat(result.input()).isEqualTo(6);
    assertThat(result.cacheRead()).isEqualTo(4);
  }

  @Test
  void givenWorkOnAnotherProvider_whenStudentTextTurn_thenItGoesToLightNotWork() throws Exception {
    // given: 학생 글 턴은 학원 도구가 없는 턴이라 일반 업무(terra) — 원장의 비학원 턴과 같다
    var brain = new CodiBrain("chatgpt", "", "", "claude", "claude-chat", "claude-light", "claude-work");
    var models = new CodiStudentModels(brain, openAi(), engine);
    // when
    models.reply(INSTRUCTIONS, List.of(), "질문", null, null, claudeParams);
    // then
    assertThat(models()).containsExactly("terra");
    verifyNoInteractions(engine);
  }

  @Test
  void givenStudentMockExamQuestion_whenTerraCallsTheTool_thenStudentMockExamsRunsOnLightTier() throws Exception {
    // given: terra가 student_mock_exams를 부르고(인자에 다른 학생 번호를 넣어도) 결과를 받아 답한다
    calls.put("terra", "student_mock_exams");
    texts.put("terra", "3회는 아직 안 봤어. 링크 눌러서 시작해!");
    var tools = new RecordingTools();
    var models = new CodiStudentModels(new CodiBrain("chatgpt"), openAi(), engine);
    // when
    var result = models.reply(INSTRUCTIONS, List.of(), "내 디지털 모의고사 뭐 남았어?", null, null, claudeParams, tools);
    // then
    assertThat(models()).containsExactly("terra", "terra");
    assertThat(result.tier()).isEqualTo("light");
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
  void givenClaudeStudentCallsMockExamTool_whenAsked_thenToolResultGoesBackAndToolDefinitionsAreCached() {
    // given
    var brain = new CodiBrain("claude", "", "", "", "claude-chat", "claude-light", "claude-work");
    var use = claudeToolUse("student_mock_exams");
    var done = claudeReply("3회 남았어!", "claude-light");
    var seen = new java.util.ArrayList<MessageCreateParams>();
    when(engine.studentAttempt(any(), eq(true))).thenAnswer(inv -> {
      seen.add(inv.getArgument(0));
      return seen.size() == 1 ? use : done;
    });
    var tools = new RecordingTools();
    var models = new CodiStudentModels(brain, mock(CodiChatGpt.class), engine);
    // when
    var result = models.reply(INSTRUCTIONS, List.of(), "내 모의고사 점수 알려 줘", null, null, claudeParams, tools);
    // then
    assertThat(result.text()).isEqualTo("3회 남았어!");
    assertThat(result.tier()).isEqualTo("light");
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
  void givenDefaultBrainClaude_whenStudentAsks_thenClaudeLightModelAnswersAndOpenAiIsNotCalled() throws Exception {
    // given
    var brain = new CodiBrain("claude", "", "", "", "claude-chat", "claude-light", "claude-work");
    var gpt = mock(CodiChatGpt.class);
    var reply = claudeReply("안녕 하늘!", "claude-light");
    when(engine.studentAttempt(any(), anyBoolean())).thenReturn(reply);
    var models = new CodiStudentModels(brain, gpt, engine);
    // when
    var result = models.reply(INSTRUCTIONS, List.of(), "안녕", null, null, (model, rule) -> {
      assertThat(model).isEqualTo("claude-light");
      return claudeParams.apply(model, rule);
    });
    // then
    assertThat(result.model()).isEqualTo("claude-light");
    verify(engine).studentAttempt(any(), eq(true));
    verify(gpt, org.mockito.Mockito.never()).student(any(), any(), any(), any(), any(), any(), any());
  }

  /** my_attempt_review 흉내: 부르면 문항 그림 한 장을 줄 세운다(서버 저장소에서 읽은 것처럼). */
  static final class ImageTools implements CodiStudentModels.Tools {
    final java.util.List<CodiStudentModels.Image> pending = new java.util.ArrayList<>();

    @Override
    public List<CodiStudentModels.ToolSpec> specs() {
      var schema = Map.<String, Object>of("type", "object", "properties", Map.of(), "required", List.of(),
          "additionalProperties", false);
      return List.of(new CodiStudentModels.ToolSpec("my_attempt_review", "내 응시", schema));
    }

    @Override
    public String run(String name, Map<String, Object> args) {
      pending.add(new CodiStudentModels.Image("2번 문항 그림 1/1", "image/webp", new byte[] {7, 7, 7}));
      return "{\"item\":{\"orderNo\":2},\"imageDelivery\":\"pending_attachment\"}";
    }

    @Override
    public List<CodiStudentModels.Image> takeImages() {
      var out = List.copyOf(pending);
      pending.clear();
      return out;
    }
  }

  @Test
  void givenChatGptStudentReviewsImageItem_whenToolQueuesPassageImage_thenNextRequestCarriesItAsInputImage() throws Exception {
    // given: 학생 코디가 ChatGPT일 때, my_attempt_review가 지문 그림을 줄 세운다
    calls.put("terra", "my_attempt_review");
    texts.put("terra", "그림 속 지문을 보면 주제는 환경이야.");
    var models = new CodiStudentModels(new CodiBrain("chatgpt"), openAi(), engine);
    var tools = new ImageTools();

    // when
    var result = models.reply(INSTRUCTIONS, List.of(), "2번 지문 설명해 줘", null, null, claudeParams, tools);

    // then: 함수 결과 바로 뒤 사용자 차례에 그림(input_image)이 붙고, 줄은 비워진다
    assertThat(result.text()).contains("지문");
    var input = requests.get(1).path("input");
    var last = input.get(input.size() - 1);
    assertThat(last.path("role").asText()).isEqualTo("user");
    assertThat(last.path("content").get(0).path("text").asText()).isEqualTo("2번 문항 그림 1/1");
    assertThat(last.path("content").get(1).path("type").asText()).isEqualTo("input_image");
    assertThat(last.path("content").get(1).path("image_url").asText()).startsWith("data:image/webp;base64,BwcH");
    assertThat(input.get(input.size() - 2).path("type").asText()).isEqualTo("function_call_output");
    assertThat(tools.pending).isEmpty();
  }

  @Test
  void givenClaudeStudentReviewsImageItem_whenToolQueuesPassageImage_thenImageFollowsToolResultInSameUserTurn() {
    // given: 학생 코디가 Claude일 때
    var brain = new CodiBrain("claude", "", "", "", "claude-chat", "claude-light", "claude-work");
    var use = claudeToolUse("my_attempt_review");
    var done = claudeReply("그림 속 지문을 보면 주제는 환경이야.", "claude-light");
    var seen = new java.util.ArrayList<MessageCreateParams>();
    when(engine.studentAttempt(any(), eq(true))).thenAnswer(inv -> {
      seen.add(inv.getArgument(0));
      return seen.size() == 1 ? use : done;
    });
    var models = new CodiStudentModels(brain, mock(CodiChatGpt.class), engine);

    // when
    var result = models.reply(INSTRUCTIONS, List.of(), "2번 지문 설명해 줘", null, null, claudeParams, new ImageTools());

    // then: 도구 결과 블록이 먼저, 그 뒤 그림 설명 한 줄과 webp 그림 블록
    assertThat(result.text()).contains("지문");
    var blocks = seen.get(1).messages().getLast().content().asBlockParams();
    assertThat(blocks).hasSize(3);
    assertThat(blocks.get(0).isToolResult()).isTrue();
    assertThat(blocks.get(1).asText().text()).isEqualTo("2번 문항 그림 1/1");
    var image = blocks.get(2).asImage().source().asBase64();
    assertThat(image.mediaType()).isEqualTo(com.anthropic.models.messages.Base64ImageSource.MediaType.IMAGE_WEBP);
    assertThat(image.data()).isEqualTo("BwcH");
  }

  @Test
  void givenMimeTypes_whenMappedForClaude_thenKnownTypesKeptAndOthersBecomeJpeg() {
    // given & when & then
    assertThat(CodiStudentModels.mediaType("image/png")).isEqualTo(com.anthropic.models.messages.Base64ImageSource.MediaType.IMAGE_PNG);
    assertThat(CodiStudentModels.mediaType("image/webp")).isEqualTo(com.anthropic.models.messages.Base64ImageSource.MediaType.IMAGE_WEBP);
    assertThat(CodiStudentModels.mediaType("image/gif")).isEqualTo(com.anthropic.models.messages.Base64ImageSource.MediaType.IMAGE_GIF);
    assertThat(CodiStudentModels.mediaType("image/jpeg")).isEqualTo(com.anthropic.models.messages.Base64ImageSource.MediaType.IMAGE_JPEG);
    assertThat(CodiStudentModels.mediaType(null)).isEqualTo(com.anthropic.models.messages.Base64ImageSource.MediaType.IMAGE_JPEG);
    assertThat(CodiStudentModels.imageBlocks(null)).isEmpty();
  }

  @Test
  void givenClaudeStrongModel_whenAsked_thenSonnetAnswersWithWebSearchAndMoreRoom() throws Exception {
    // given
    var sent = new java.util.concurrent.atomic.AtomicReference<com.anthropic.models.messages.MessageCreateParams>();
    var answer = claudeReply("정답은 e-2", "claude-sonnet-5-6");
    when(engine.studentAttempt(any(), eq(true))).thenAnswer(inv -> {
      sent.set(inv.getArgument(0));
      return answer;
    });
    var models = new CodiStudentModels(new CodiBrain("chatgpt"), openAi(), engine);
    // when
    var result = models.replyStrong("claude-sonnet-5-6", INSTRUCTIONS, List.of(), "풀어 줘", null, null,
        (model, rule) -> com.anthropic.models.messages.MessageCreateParams.builder().model(model).maxTokens(100).addUserMessage("풀어 줘").build(), null);
    // then
    assertThat(result.tier()).isEqualTo("sonnet");
    assertThat(result.text()).isEqualTo("정답은 e-2");
    assertThat(sent.get().model().asString()).isEqualTo("claude-sonnet-5-6");
    assertThat(sent.get().maxTokens()).isEqualTo(CodiStudentModels.STRONG_TOKENS);
    assertThat(sent.get().tools().orElseThrow().toString()).contains("web_search");
    assertThat(requests).isEmpty();
  }

  @Test
  void givenOpenAiStrongModel_whenAsked_thenThatModelAnswers() throws Exception {
    // given
    texts.put("picked-sol", "정답은 3이야.");
    var models = new CodiStudentModels(new CodiBrain("chatgpt"), openAi(), engine);
    // when
    var result = models.replyStrong("picked-sol", INSTRUCTIONS, List.of(), "풀어 줘", null, null, null, null);
    // then
    assertThat(result.tier()).isEqualTo("sol");
  }

  @Test
  void givenSearchSplitsAnswer_whenJoined_thenOnlyTextAfterSearchWithoutBreaks() {
    // given
    var before = claudeReply("찾아볼게.", "m").content().getFirst();
    var search = mock(ContentBlock.class);
    when(search.webSearchToolResult()).thenReturn(Optional.of(mock(com.anthropic.models.messages.WebSearchToolResultBlock.class)));
    var one = claudeReply("시험은 ", "m").content().getFirst();
    var two = claudeReply("3월이야.", "m").content().getFirst();
    // when / then
    assertThat(CodiStudentModels.answerText(List.of(before, search, one, two))).isEqualTo("시험은 3월이야.");
    assertThat(CodiStudentModels.answerText(List.of(one, two))).isEqualTo("시험은 \n\n3월이야.");
  }

  @Test
  void givenChosenOpenAiModel_whenPhotoTurn_thenThatModelAnswersWithPhoto() throws Exception {
    // given
    texts.put("picked-sol", "정답은 3이야.");
    var models = new CodiStudentModels(new CodiBrain("chatgpt"), openAi(), engine);
    // when
    var result = models.replyWithOpenAi("picked-sol", INSTRUCTIONS, List.of(), "풀어 줘", new byte[] {1, 2}, "image/jpeg", null);
    // then
    assertThat(models()).containsExactly("picked-sol");
    assertThat(result.tier()).isEqualTo("sol");
    assertThat(result.input()).isEqualTo(6);
    assertThat(requests.getFirst().path("input").toString()).contains("input_image");
  }

  @Test
  void givenChosenOpenAiModelReturnsBlankOrFails_whenAsked_thenNullSoCallerFallsBack() throws Exception {
    // given
    texts.put("picked-sol", " ");
    var models = new CodiStudentModels(new CodiBrain("chatgpt"), openAi(), engine);
    // when
    var blank = models.replyWithOpenAi("picked-sol", INSTRUCTIONS, null, "안녕", null, null, null);
    server.stop(0);
    var failed = models.replyWithOpenAi("picked-sol", INSTRUCTIONS, null, "안녕", null, null, null);
    // then
    assertThat(blank).isNull();
    assertThat(failed).isNull();
  }

  @Test
  void givenOpenAiQuotaUsedUp_whenStudentAsks_thenItThrowsSoCallerCanSwitchToHaiku() throws Exception {
    // given: 사용 한도 소진은 안내 글(정상 답)이 아니라 예외로 와야 학생 코디가 하이쿠로 넘길 수 있다.
    server.removeContext("/v1/responses");
    server.createContext("/v1/responses", exchange -> {
      byte[] out = "{\"error\":{\"type\":\"insufficient_quota\",\"code\":\"insufficient_quota\"}}".getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(429, out.length);
      try (var stream = exchange.getResponseBody()) { stream.write(out); }
    });
    var chatGpt = openAi();
    var models = new CodiStudentModels(new CodiBrain("chatgpt"), chatGpt, engine);
    // when
    var failure = org.assertj.core.api.Assertions.catchThrowable(
        () -> models.reply(INSTRUCTIONS, List.of(), "affect 뜻", null, null, claudeParams));
    // then
    assertThat(CodiQuota.isExhausted(failure)).isTrue();
    assertThat(models.replyWithOpenAi("sol", INSTRUCTIONS, List.of(), "affect 뜻", null, null, null)).isNull();
  }
}
