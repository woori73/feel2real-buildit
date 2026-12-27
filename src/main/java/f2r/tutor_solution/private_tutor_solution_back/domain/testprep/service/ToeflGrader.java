package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;
import com.anthropic.models.messages.TextBlockParam;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.ServiceKey;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.ServiceKeys;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.AiFix;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.ClaudeCodiChatEngine;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.claude.ClaudeClients;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 토플 답안 한 개를 채점한다. 저장은 하지 않는다. 모델은 설정값(testprep.ai-score.*)으로 바꾼다. 로그에는 답안을 남기지 않는다. */
@Component
class ToeflGrader {
  record Grade(int score, String heard, Feedback feedback) {}

  record Feedback(String why, List<String> good, List<AiFix> fix, String next) {}

  record Heard(String transcript, int clarity, String pace, List<String> unclear) {}

  /** 녹음을 듣고 받아쓴다. 시험에서는 가짜로 바꾼다. */
  interface Listener {
    Heard listen(RecordedSpeech speech) throws Exception;
  }

  private static final Logger LOG = LoggerFactory.getLogger(ToeflGrader.class);
  private static final ObjectMapper JSON = new ObjectMapper();

  private final AnthropicClient client;
  private final String model;
  private final Listener listener;

  /** 운영은 전체 스위치(anthropic.enabled)가 꺼져 있고 코디 전용 열쇠만 켜져 있다. 학생 코디와 같은 열쇠를 쓴다. */
  @Autowired
  ToeflGrader(@Value("${anthropic.enabled:false}") boolean enabled,
      @Value("${buildit.codi-chat.dedicated:false}") boolean dedicated,
      @Value("${buildit.codi-chat.key-file:}") String keyFile,
      @Value("${testprep.ai-score.model:claude-sonnet-5-6}") String model,
      @Value("${testprep.ai-score.listen-model:gemini-3.5-flash}") String listenModel) {
    this(dedicated ? ClaudeCodiChatEngine.dedicatedClient(keyFile) : enabled ? ClaudeClients.fromEnv() : null, model, speech -> listen(listenModel, speech));
  }

  ToeflGrader(AnthropicClient client, String model, Listener listener) {
    this.client = client;
    this.model = model;
    this.listener = listener;
  }

  boolean available() {
    return client != null;
  }

  Grade grade(String taskType, String prompt, String body, String answer) throws Exception {
    if (!ToeflRubric.spoken(taskType)) return ask(taskType, task(prompt, body) + "\n\n[학생 답안 · 낱말 " + words(answer) + "개]\n" + answer, null);
    RecordedSpeech speech = RecordedSpeech.parse(answer);
    if (speech == null) return new Grade(0, "", new Feedback("녹음된 말이 없습니다.", List.of(), List.of(), "녹음 단추를 누르고 바로 말해 보세요."));
    Heard heard = listener.listen(speech);
    if (heard.transcript().isBlank()) return new Grade(0, "", new Feedback("영어로 말한 소리를 찾지 못했습니다.", List.of(), List.of(), "마이크 가까이에서 또렷하게 말해 보세요."));
    if (ToeflRubric.REPEAT.equals(taskType)) return repeat(body, heard);
    RecordedSpeech.Measure m = speech.measure();
    String felt = "알아듣기 " + heard.clarity() + "/5, " + heard.pace()
        + (heard.unclear().isEmpty() ? "" : ", 알아듣기 어려운 낱말: " + String.join(", ", heard.unclear()))
        + (m == null ? "" : String.format(Locale.ROOT, ", 녹음 %.0f초, 1초 넘는 쉼 %d번", m.seconds(), m.longPauses()));
    return ask(taskType, task(prompt, body) + "\n\n[들은 느낌]\n" + felt + "\n\n[학생 답안을 받아쓴 글 · 낱말 "
        + words(heard.transcript()) + "개]\n" + heard.transcript(), heard.transcript());
  }

  /** 따라 말하기는 낱말을 견주어 코드로 매긴다. */
  static Grade repeat(String sentence, Heard heard) {
    var r = ToeflRepeatScore.score(sentence, heard.transcript(), heard.clarity());
    var fix = new ArrayList<AiFix>();
    if (!r.missed().isEmpty()) fix.add(new AiFix("", String.join(", ", r.missed()), "빠졌거나 다르게 말한 낱말입니다."));
    if (!r.added().isEmpty()) fix.add(new AiFix(String.join(", ", r.added()), "", "원래 문장에 없는 낱말입니다."));
    if (!heard.unclear().isEmpty()) fix.add(new AiFix("", String.join(", ", heard.unclear()), "소리가 또렷하지 않았던 낱말입니다."));
    String why = switch (r.score()) {
      case 5 -> "문장을 그대로, 또렷하게 따라 했습니다.";
      case 4 -> "뜻은 그대로인데 작은 차이가 있습니다.";
      case 3 -> "문장의 절반 넘게 살렸지만 뜻이 조금 달라졌습니다.";
      case 2 -> "문장의 큰 부분이 빠졌거나 알아듣기 어렵습니다.";
      case 1 -> "몇 낱말만 전해졌습니다.";
      default -> "원래 문장과 이어지는 말이 없습니다.";
    };
    return new Grade(r.score(), heard.transcript(), new Feedback(why, List.of(), fix,
        r.score() == 5 ? "" : "문장을 뜻 덩어리로 나눠 듣고, 덩어리째 따라 말해 보세요."));
  }

  private static String task(String prompt, String body) {
    return "[과제]\n" + (prompt == null ? "" : prompt) + "\n\n" + (body == null ? "" : body);
  }

  private static int words(String text) {
    return text == null || text.isBlank() ? 0 : text.strip().split("\\s+").length;
  }

  private Grade ask(String taskType, String user, String heard) throws Exception {
    Message message = client.messages().create(MessageCreateParams.builder()
        .model(model).maxTokens(6000)
        .systemOfTextBlockParams(List.of(TextBlockParam.builder().text(ToeflRubric.SYSTEM.get(taskType))
            .cacheControl(CacheControlEphemeral.builder().build()).build()))
        .addUserMessage(user).build());
    LOG.info("Toefl score type={} model={} inputTokens={} cacheReadTokens={} outputTokens={}", taskType, model,
        message.usage().inputTokens(), message.usage().cacheReadInputTokens().orElse(0L), message.usage().outputTokens());
    if (message.stopReason().map(r -> r.equals(StopReason.REFUSAL) || r.equals(StopReason.MAX_TOKENS)).orElse(false))
      throw new IllegalStateException("score_not_finished");
    return read(message.content().stream().flatMap(b -> b.text().stream()).map(TextBlock::text).collect(Collectors.joining()), heard);
  }

  /** 모델 답을 점수와 첨삭으로. 점수가 0~5 정수가 아니면 실패로 본다. */
  static Grade read(String text, String heard) throws Exception {
    JsonNode n = object(text);
    JsonNode score = n.path("score");
    if (!score.isIntegralNumber() || score.intValue() < 0 || score.intValue() > 5) throw new IllegalStateException("score_not_valid");
    var fix = new ArrayList<AiFix>();
    for (JsonNode f : n.path("fix")) if (fix.size() < 4) fix.add(new AiFix(f.path("from").asText(""), f.path("to").asText(""), f.path("why").asText("")));
    return new Grade(score.intValue(), heard, new Feedback(n.path("why").asText(""), strings(n.path("good"), 2), fix, n.path("next").asText("")));
  }

  private static JsonNode object(String text) throws Exception {
    int from = text == null ? -1 : text.indexOf('{'), to = text == null ? -1 : text.lastIndexOf('}');
    if (from < 0 || to < from) throw new IllegalStateException("score_not_json");
    return JSON.readTree(text.substring(from, to + 1));
  }

  private static List<String> strings(JsonNode array, int max) {
    var out = new ArrayList<String>();
    for (JsonNode s : array) if (out.size() < max && !s.asText("").isBlank()) out.add(s.asText().strip());
    return out;
  }

  private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

  private static Heard listen(String model, RecordedSpeech speech) throws Exception {
    String key = ServiceKeys.lookup(ServiceKey.GEMINI_API_KEY, System.getenv("GEMINI_API_KEY"));
    if (key == null || key.isBlank()) throw new IllegalStateException("listen_no_key");
    String body = JSON.writeValueAsString(Map.of(
        "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", ToeflRubric.LISTEN),
            Map.of("inline_data", Map.of("mime_type", speech.mediaType(), "data", Base64.getEncoder().encodeToString(speech.audio())))))),
        "generationConfig", Map.of("temperature", 0, "responseMimeType", "application/json")));
    HttpResponse<String> reply = HTTP.send(HttpRequest.newBuilder(
            URI.create("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent"))
        .timeout(Duration.ofSeconds(90)).header("Content-Type", "application/json").header("x-goog-api-key", key)
        .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    if (reply.statusCode() / 100 != 2) throw new IllegalStateException("listen_http_" + reply.statusCode());
    var text = new StringBuilder();
    for (JsonNode part : JSON.readTree(reply.body()).path("candidates").path(0).path("content").path("parts")) text.append(part.path("text").asText(""));
    return heard(text.toString());
  }

  static Heard heard(String text) throws Exception {
    JsonNode n = object(text);
    if (!n.path("transcript").isTextual()) throw new IllegalStateException("listen_not_valid");
    return new Heard(n.path("transcript").asText().strip(), Math.max(0, Math.min(5, n.path("clarity").asInt(5))),
        n.path("pace").asText(""), strings(n.path("unclear"), 5));
  }
}
