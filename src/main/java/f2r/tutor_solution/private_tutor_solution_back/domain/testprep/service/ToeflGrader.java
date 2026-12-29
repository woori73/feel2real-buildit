package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.messages.Base64ImageSource;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.ImageBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;
import com.anthropic.models.messages.TextBlockParam;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.AiFix;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.AiPoint;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.ClaudeCodiChatEngine;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.claude.ClaudeClients;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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

  record Feedback(String why, List<String> good, List<AiFix> fix, String next, List<AiPoint> points) {
    Feedback(String why, List<String> good, List<AiFix> fix, String next) {
      this(why, good, fix, next, null);
    }
  }

  /** 녹음을 듣고 받아쓴다. 시험에서는 가짜로 바꾼다. */
  interface Listener {
    String listen(RecordedSpeech speech) throws Exception;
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
      @Value("${testprep.speech.dir:}") String speechDir) {
    this(dedicated ? ClaudeCodiChatEngine.dedicatedClient(keyFile) : enabled ? ClaudeClients.fromEnv() : null, model, new LocalSpeech(speechDir)::transcribe);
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
    String heard = listener.listen(speech);
    if (heard.isBlank()) return new Grade(0, "", new Feedback("영어로 말한 소리를 찾지 못했습니다.", List.of(), List.of(), "마이크 가까이에서 또렷하게 말해 보세요."));
    if (ToeflRubric.REPEAT.equals(taskType)) return repeat(body, heard);
    RecordedSpeech.Measure m = speech.measure();
    String felt = m == null ? "" : String.format(Locale.ROOT, "\n\n[말한 모습]\n녹음 %.0f초, 1분에 약 %.0f낱말, 1초 넘는 쉼 %d번", m.seconds(),
        words(heard) * 60 / Math.max(1, m.seconds()), m.longPauses());
    return ask(taskType, task(prompt, body) + felt + "\n\n[학생 답안을 받아쓴 글 · 낱말 " + words(heard) + "개]\n" + heard, heard);
  }

  /** 항목마다 1점인 AP 서술형. 글과 그림(그래프·종이 답안)을 함께 보낸다. explanation에는 채점 기준과 만점 답안이 있다. */
  Grade gradeFrq(String taskType, String prompt, String body, String explanation, String saved) throws Exception {
    var points = ApFrq.points(explanation);
    if (points.isEmpty()) throw new IllegalStateException("rubric_missing");
    var answer = ApFrq.answer(saved);
    var content = new ArrayList<ContentBlockParam>();
    content.add(textBlock(task(prompt, body) + "\n\n[채점 기준과 만점 답안]\n" + explanation));
    content.add(textBlock("[학생 답안 · 그림 " + answer.pictures().size() + "장]\n" + (answer.text().isBlank() ? "(글로 쓴 답 없음)" : answer.text())));
    for (var p : answer.pictures()) {
      content.add(ContentBlockParam.ofImage(ImageBlockParam.builder().source(Base64ImageSource.builder()
          .mediaType(Base64ImageSource.MediaType.of(p.mediaType())).data(p.base64()).build()).build()));
    }
    return readFrq(send(taskType, ApFrq.SYSTEM, content), points);
  }

  private static ContentBlockParam textBlock(String text) {
    return ContentBlockParam.ofText(TextBlockParam.builder().text(text).build());
  }

  /** 항목 수와 차례가 채점 기준과 같고 모두 0이나 1일 때만 받는다. 점수는 항목의 합이다. */
  static Grade readFrq(String text, List<ApFrq.Point> rubric) throws Exception {
    JsonNode n = object(text), given = n.path("points");
    if (given.size() != rubric.size()) throw new IllegalStateException("score_not_valid");
    var points = new ArrayList<AiPoint>();
    for (int i = 0; i < rubric.size(); i++) {
      JsonNode p = given.get(i), got = p.path("got");
      if (!rubric.get(i).part().equals(p.path("part").asText("").replace(" ", "")) || !got.isIntegralNumber() || got.intValue() < 0 || got.intValue() > 1)
        throw new IllegalStateException("score_not_valid");
      points.add(new AiPoint(rubric.get(i).part(), got.intValue(), p.path("why").asText("")));
    }
    return new Grade(points.stream().mapToInt(AiPoint::got).sum(), null,
        new Feedback(n.path("why").asText(""), strings(n.path("good"), 2), fixes(n), n.path("next").asText(""), points));
  }

  /** 따라 말하기는 낱말을 견주어 코드로 매긴다. */
  static Grade repeat(String sentence, String heard) {
    var r = ToeflRepeatScore.score(sentence, heard);
    var fix = new ArrayList<AiFix>();
    if (!r.missed().isEmpty()) fix.add(new AiFix("", String.join(", ", r.missed()), "빠졌거나 다르게 말한 낱말입니다."));
    if (r.added().size() > ToeflRepeatScore.words(sentence).size()) {
      fix.add(new AiFix("", "한 번만 따라 말하고 바로 「녹음 끝내기」 누르기", "문장보다 훨씬 길게 녹음되어 다른 말까지 점수에 들어갔습니다."));
    } else if (!r.added().isEmpty()) fix.add(new AiFix(String.join(", ", r.added()), "", "원래 문장에 없는 낱말입니다."));
    String why = switch (r.score()) {
      case 5 -> "문장을 그대로 따라 했습니다.";
      case 4 -> "뜻은 그대로인데 작은 차이가 있습니다.";
      case 3 -> "문장의 절반 넘게 살렸지만 뜻이 조금 달라졌습니다.";
      case 2 -> "문장의 큰 부분이 빠졌거나 알아듣기 어렵습니다.";
      case 1 -> "몇 낱말만 전해졌습니다.";
      default -> "원래 문장과 이어지는 말이 없습니다.";
    };
    return new Grade(r.score(), heard, new Feedback(why, List.of(), fix,
        r.score() == 5 ? "" : "문장을 뜻 덩어리로 나눠 듣고, 덩어리째 따라 말해 보세요."));
  }

  private static String task(String prompt, String body) {
    return "[과제]\n" + (prompt == null ? "" : prompt) + "\n\n" + (body == null ? "" : body);
  }

  private static int words(String text) {
    return text == null || text.isBlank() ? 0 : text.strip().split("\\s+").length;
  }

  private Grade ask(String taskType, String user, String heard) throws Exception {
    return read(send(taskType, ToeflRubric.SYSTEM.get(taskType), List.of(textBlock(user))), heard, ToeflRubric.max(taskType));
  }

  private String send(String taskType, String system, List<ContentBlockParam> user) {
    Message message = client.messages().create(MessageCreateParams.builder()
        .model(model).maxTokens(6000)
        .systemOfTextBlockParams(List.of(TextBlockParam.builder().text(system)
            .cacheControl(CacheControlEphemeral.builder().build()).build()))
        .addUserMessageOfBlockParams(user).build());
    LOG.info("Toefl score type={} model={} inputTokens={} cacheReadTokens={} outputTokens={}", taskType, model,
        message.usage().inputTokens(), message.usage().cacheReadInputTokens().orElse(0L), message.usage().outputTokens());
    if (message.stopReason().map(r -> r.equals(StopReason.REFUSAL) || r.equals(StopReason.MAX_TOKENS)).orElse(false))
      throw new IllegalStateException("score_not_finished");
    return message.content().stream().flatMap(b -> b.text().stream()).map(TextBlock::text).collect(Collectors.joining());
  }

  static Grade read(String text, String heard) throws Exception {
    return read(text, heard, 5);
  }

  /** 모델 답을 점수와 첨삭으로. 점수가 0~만점 정수가 아니면 실패로 본다. AP는 항목별 점수(rows)를 받아 합을 점수로 쓴다. */
  static Grade read(String text, String heard, int max) throws Exception {
    JsonNode n = object(text);
    if (n.has("rows")) return ap(n);
    JsonNode score = n.path("score");
    if (!score.isIntegralNumber() || score.intValue() < 0 || score.intValue() > max) throw new IllegalStateException("score_not_valid");
    return new Grade(score.intValue(), heard, new Feedback(n.path("why").asText(""), strings(n.path("good"), 2), fixes(n), n.path("next").asText("")));
  }

  private static List<AiFix> fixes(JsonNode n) {
    var fix = new ArrayList<AiFix>();
    for (JsonNode f : n.path("fix")) if (fix.size() < 4) fix.add(new AiFix(f.path("from").asText(""), f.path("to").asText(""), f.path("why").asText("")));
    return fix;
  }

  /** AP 에세이: 논지 0~1, 근거와 설명 0~4, 깊이 0~1. 어느 항목에서 몇 점인지 이유 앞에 적어 준다. */
  private static Grade ap(JsonNode n) {
    int thesis = row(n, "thesis", 1), evidence = row(n, "evidence", 4), depth = row(n, "sophistication", 1);
    String why = "논지 " + thesis + "/1 · 근거와 설명 " + evidence + "/4 · 깊이 " + depth + "/1. " + n.path("why").asText("");
    return new Grade(thesis + evidence + depth, null, new Feedback(why.strip(), strings(n.path("good"), 2), fixes(n), n.path("next").asText("")));
  }

  private static int row(JsonNode n, String name, int max) {
    JsonNode v = n.path("rows").path(name);
    if (!v.isIntegralNumber() || v.intValue() < 0 || v.intValue() > max) throw new IllegalStateException("score_not_valid");
    return v.intValue();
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
}
