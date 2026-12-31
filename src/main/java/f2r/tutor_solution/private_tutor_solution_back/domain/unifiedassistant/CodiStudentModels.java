package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.Base64ImageSource;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.ImageBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;
import com.anthropic.models.messages.TextBlockParam;
import com.anthropic.models.messages.Tool;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.ToolUseBlock;
import com.anthropic.models.messages.WebSearchTool20260318;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

/**
 * 학생 코디(F2R 학원 전용 코디)의 자리·공급자 선택(원장 결정 2026-12-10, CODI_MODEL_POLICY_r1 §3-1·§4).
 * 학생도 원장처럼 세 자리를 쓴다: 자유대화(CHAT, 기본 luna) → 넘기면 일반 업무(LIGHT, 기본 terra), 사진·비서 답 비교는
 * 학원 핵심 업무(WORK, 기본 sol). 학생에게 닫힌 것은 자료 범위다 — 원장 F2R 도구(다른 학생·장부·수납·학부모 연락처·학원 보관함·출결 쓰기)는
 * 붙지 않고, 학생 본인 자료만 읽는 학생 도구(Tools)와 웹 검색만 붙는다.
 * 지시문(학생 보호 규칙)과 학생 맥락은 호출한 쪽(studentapp.codi)이 그대로 만든다.
 */
@Component
public class CodiStudentModels {
  /** 학생에게 보이는 연결 오류(공급자 오류 원문은 학생 입력이 섞일 수 있어 돌려주지 않는다). */
  static final String RETRY = "코디 연결이 잠깐 끊겼어. 다시 눌러 줘.";
  /** 한 턴에서 도구를 부르고 다시 묻는 최대 횟수(무한 반복 방지만, 2026-12-14 「현재 모든 제한 전부 철거」로 6 → 20). */
  static final int MAX_TOOL_ROUNDS = 20;
  /** 센 답의 출력 상한(생각하는 몫 포함). */
  static final long STRONG_TOKENS = 16_000;

  public record Exchange(String question, String answer) {}

  /** tier: 실제로 답한 자리(light|work). 사용량은 도구 반복을 모두 더한 값. input은 캐시 읽기 제외. */
  public record Result(String text, String model, String tier, long input, long output, long cacheRead) {}

  /** 학생 도구 정의 한 개: 이름·설명·JSON 스키마(object). 두 공급자가 같은 정의를 쓴다. */
  public record ToolSpec(String name, String description, Map<String, Object> schema) {}

  /**
   * 학생 본인 범위의 도구 묶음(한 턴). 학생 번호는 로그인 정보로 이미 정해져 있고 모델 인자로 받지 않는다.
   * run은 모델에게 돌려줄 결과 글(JSON)을 낸다. 잘못된 요청은 예외 대신 오류 JSON으로 돌려준다.
   */
  public interface Tools {
    List<ToolSpec> specs();

    String run(String name, Map<String, Object> arguments);

    /**
     * 도구 실행 중 서버가 읽어 둔 그림(예: my_attempt_review의 문항 지문 그림)을 꺼내고 비운다. 도구 결과 글에는 그림이 없으므로
     * 두 공급자 루프가 도구 결과 바로 뒤 사용자 차례에 그림으로 붙인다(원장 코디 takeGradingPhotos와 같은 방식).
     */
    default List<Image> takeImages() {
      return List.of();
    }
  }

  /** 도구가 모델에게 보여 줄 그림 한 장: 그림 앞 한 줄 설명·형식(image/webp 등)·바이트. */
  public record Image(String label, String mimeType, byte[] bytes) {
    @Override
    public String toString() {
      return "Image[" + label + "]";
    }
  }

  /** 비서 답 비교 보고(학생 비서실장). */
  public record Report(String text, long input, long output) {}

  private final CodiBrain brain;
  private final CodiChatGpt chatGpt;
  private final ClaudeCodiChatEngine engine;
  private final CodiChiefCompare chief;

  CodiStudentModels(CodiBrain brain, CodiChatGpt chatGpt, ClaudeCodiChatEngine engine) {
    this.brain = brain;
    this.chatGpt = chatGpt;
    this.engine = engine;
    this.chief = new CodiChiefCompare(engine, chatGpt, brain);
  }

  public Result reply(String instructions, List<Exchange> history, String question, byte[] photo, String mime,
      BiFunction<String, String, MessageCreateParams> claude) {
    return reply(instructions, history, question, photo, mime, claude, null);
  }

  /**
   * 사진은 학원 핵심 업무 자리(원장과 같음), 그 밖에는 일반 업무 자리에서 한 번에 받는다(가벼운 첫 단계 없음, 원장 결정 2026-12-11).
   * 사용 한도 소진은 짧은 안내로 끝난다. 학생 도구(tools)는 두 자리 모두에서 쓸 수 있다.
   *
   * @param instructions 학생 지시문 + 학생 맥락(OpenAI용; Claude는 claude가 캐시 블록으로 만든다)
   * @param claude (모델, 덧붙일 지시 — 지금은 늘 null) → Claude 요청
   * @param tools 학생 본인 범위 도구(없으면 null)
   */
  public Result reply(String instructions, List<Exchange> history, String question, byte[] photo, String mime,
      BiFunction<String, String, MessageCreateParams> claude, Tools tools) {
    var tier = CodiBrain.studentRoute(photo != null).first();
    var exchanges = history == null ? List.<CodiMessages.Exchange>of()
        : history.stream().map(t -> new CodiMessages.Exchange(t.question(), t.answer())).toList();
    var done = call(brain.provider(tier), tier, instructions, exchanges, question, photo, mime, claude, tools);
    if (done == null || done.text().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, RETRY);
    return done;
  }

  /**
   * 정해 둔 Claude 모델 하나로 한 턴(수행평가 도움 첫 단계 = 하이쿠, 원장 지시 2026-12-20). Claude를 못 쓰거나 실패하면 null을 돌려
   * 부르는 쪽이 평소 자리(reply)로 넘어가게 한다.
   */
  public Result replyWithClaude(String claudeModel, BiFunction<String, String, MessageCreateParams> claude, Tools tools) {
    return replyWithClaude(claudeModel, claude, tools, "haiku", UnaryOperator.identity());
  }

  /**
   * 학생 코디의 센 답(사진 풀이·어려운 질문·문제 만들기). 클로드 소넷이 웹 검색까지 써서 답한다(원장 지시 2026-12-25 「앞으로는 클로드로」).
   * 설정에 OpenAI 모델 이름을 적으면 그 모델이 답한다. 실패하면 null을 돌려 부르는 쪽이 평소 자리(reply)로 넘어가게 한다.
   */
  public Result replyStrong(String model, String instructions, List<Exchange> history, String question, byte[] photo,
      String mime, BiFunction<String, String, MessageCreateParams> claude, Tools tools) {
    if (!model.startsWith("claude")) return replyWithOpenAi(model, instructions, history, question, photo, mime, tools);
    return replyWithClaude(model, claude, tools, "sonnet", base -> base.toBuilder().maxTokens(STRONG_TOKENS)
        .addTool(WebSearchTool20260318.builder().maxUses(CodiLimits.WEB_USES).build()).build());
  }

  private Result replyWithClaude(String claudeModel, BiFunction<String, String, MessageCreateParams> claude, Tools tools,
      String tier, UnaryOperator<MessageCreateParams> more) {
    try {
      engine.requireAvailable();
    } catch (RuntimeException unavailable) {
      return null;
    }
    try {
      var done = claudeTurn(more.apply(claude.apply(claudeModel, null)), tier, tools);
      return done == null || done.text().isBlank() ? null : done;
    } catch (RuntimeException e) {
      return null;  // 실패하면 평소 자리가 이어서 답한다.
    }
  }

  /**
   * 정해 둔 OpenAI 모델 하나로 한 턴(학생 코디의 솔 자리, 원장 지시 2026-12-22). 실패하거나 빈 답이면 null을 돌려
   * 부르는 쪽이 평소 자리(reply)로 넘어가게 한다.
   */
  public Result replyWithOpenAi(String model, String instructions, List<Exchange> history, String question, byte[] photo,
      String mime, Tools tools) {
    var exchanges = history == null ? List.<CodiMessages.Exchange>of()
        : history.stream().map(t -> new CodiMessages.Exchange(t.question(), t.answer())).toList();
    try {
      var done = chatGpt.studentWith(model, instructions, exchanges, question, photo, mime, tools);
      if (done == null || done.text().isBlank()) return null;
      return new Result(done.text(), done.model(), "sol", done.input() - done.cached(), done.output(), done.cached());
    } catch (RuntimeException e) {
      return null;
    }
  }

  /**
   * 학생 비서실장: 학생이 자기 외부 AI 비서 두 곳에 맡긴 일의 답을 비교한다(원장 비서실장과 같은 검사·같은 지시문, 학원 핵심 업무 자리).
   * 답은 「비서 A」「비서 B」 두 개만, 번호·메일은 가린다. 학원 자료는 넣지 않는다.
   */
  public Report compareAssistants(JsonNode answers) {
    var parsed = CodiChiefCompare.answers(answers);
    try {
      var report = chief.compare(parsed);
      return new Report(report.text(), report.input(), report.output());
    } catch (ResponseStatusException e) {
      throw e;
    } catch (RuntimeException e) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, RETRY);
    }
  }

  private static String label(CodiBrain.Tier tier) {
    return switch (tier) {
      case CHAT -> "chat";
      case LIGHT -> "light";
      case WORK -> "work";
    };
  }

  private Result call(String provider, CodiBrain.Tier tier, String instructions, List<CodiMessages.Exchange> history,
      String question, byte[] photo, String mime, BiFunction<String, String, MessageCreateParams> claude, Tools tools) {
    String label = label(tier);
    if (!CodiBrain.OPENAI.equals(provider)) engine.requireAvailable();
    try {
      if (CodiBrain.OPENAI.equals(provider)) {
        var done = chatGpt.student(tier, instructions, history, question, photo, mime, tools);
        if (done == null) return null;
        return new Result(done.text(), done.model(), label, done.input() - done.cached(), done.output(), done.cached());
      }
      return claudeTurn(claude.apply(brain.claudeModel(tier), null), label, tools);
    } catch (CodiMessages.ModelFailure failure) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, RETRY);
    } catch (ResponseStatusException e) {
      throw e;
    } catch (RuntimeException e) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, RETRY);
    }
  }

  /** Claude 한 턴: 도구 정의는 캐시(마지막 도구에 캐시 표시), 도구를 부르면 결과를 붙여 다시 묻는다. */
  private Result claudeTurn(MessageCreateParams base, String label, Tools tools) {
    var params = withTools(base, tools);
    long input = 0, output = 0, cacheRead = 0;
    for (int round = 0; round <= MAX_TOOL_ROUNDS; round++) {
      Message reply = engine.studentAttempt(params, true);
      var u = reply.usage();
      input += u.inputTokens() + u.cacheCreationInputTokens().orElse(0L);
      output += u.outputTokens();
      cacheRead += u.cacheReadInputTokens().orElse(0L);
      boolean toolUse = reply.stopReason().filter(StopReason.TOOL_USE::equals).isPresent();
      if (toolUse && tools != null && round < MAX_TOOL_ROUNDS) {
        var blocks = results(reply, tools);
        blocks.addAll(imageBlocks(tools.takeImages()));
        params = params.toBuilder().addMessage(MessageParam.builder().role(MessageParam.Role.ASSISTANT)
            .contentOfBlockParams(reply.content().stream().map(ContentBlock::toParam).toList()).build())
            .addUserMessageOfBlockParams(blocks).build();
        continue;
      }
      if (reply.stopReason().filter(StopReason.PAUSE_TURN::equals).isPresent()) {  // 웹 검색이 길어져 잠깐 멈춘 답은 이어서 받는다.
        params = params.toBuilder().addMessage(MessageParam.builder().role(MessageParam.Role.ASSISTANT)
            .contentOfBlockParams(reply.content().stream().map(ContentBlock::toParam).toList()).build()).build();
        continue;
      }
      boolean refused = reply.stopReason().filter(StopReason.REFUSAL::equals).isPresent();
      if (refused || reply.stopReason().filter(StopReason.END_TURN::equals).isEmpty())
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, RETRY);
      String text = answerText(reply.content());
      return new Result(text, reply.model().asString(), label, input, output, cacheRead);
    }
    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, RETRY);
  }

  /** 답 글. 웹 검색을 썼으면 마지막 검색 결과 뒤의 글만, 출처 때문에 잘게 나뉜 조각을 그대로 이어 붙인다. */
  static String answerText(List<ContentBlock> blocks) {
    int from = 0;
    for (int i = 0; i < blocks.size(); i++) if (blocks.get(i).webSearchToolResult().isPresent()) from = i + 1;
    return blocks.subList(from, blocks.size()).stream().flatMap(b -> b.text().stream()).map(TextBlock::text)
        .collect(Collectors.joining(from == 0 ? "\n\n" : "")).strip();
  }

  /**
   * 도구가 읽어 둔 그림을 도구 결과 블록 뒤(같은 사용자 차례)에 붙인다. 캐시 표시는 붙이지 않는다 — 학생 요청은 이미 캐시 표시 4개
   * (지시문 2·지난 대화 1·도구 정의 1)를 쓰고 있고, 이 그림은 그 뒤 접두로 같은 턴 다음 라운드에서 자동으로 재사용된다.
   */
  static List<ContentBlockParam> imageBlocks(List<Image> images) {
    var out = new ArrayList<ContentBlockParam>();
    if (images == null) return out;
    for (Image image : images) {
      out.add(ContentBlockParam.ofText(TextBlockParam.builder().text(image.label()).build()));
      out.add(ContentBlockParam.ofImage(ImageBlockParam.builder().source(Base64ImageSource.builder()
          .mediaType(mediaType(image.mimeType()))
          .data(java.util.Base64.getEncoder().encodeToString(image.bytes())).build()).build()));
    }
    return out;
  }

  static Base64ImageSource.MediaType mediaType(String mime) {
    return switch (mime == null ? "" : mime) {
      case "image/png" -> Base64ImageSource.MediaType.IMAGE_PNG;
      case "image/gif" -> Base64ImageSource.MediaType.IMAGE_GIF;
      case "image/webp" -> Base64ImageSource.MediaType.IMAGE_WEBP;
      default -> Base64ImageSource.MediaType.IMAGE_JPEG;
    };
  }

  private static List<ContentBlockParam> results(Message reply, Tools tools) {
    var out = new ArrayList<ContentBlockParam>();
    for (ToolUseBlock use : reply.content().stream().flatMap(b -> b.toolUse().stream()).toList()) {
      Map<String, Object> args = use._input().convert(new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {});
      out.add(ContentBlockParam.ofToolResult(ToolResultBlockParam.builder().toolUseId(use.id())
          .content(tools.run(use.name(), args == null ? Map.of() : args)).build()));
    }
    return out;
  }

  /** 학생 도구를 Claude 도구로 붙인다. 순서는 정의 순서 그대로, 마지막 도구에 캐시 표시(도구 정의 캐시). */
  static MessageCreateParams withTools(MessageCreateParams base, Tools tools) {
    if (tools == null || tools.specs().isEmpty()) return base;
    var builder = base.toBuilder();
    var specs = tools.specs();
    for (int i = 0; i < specs.size(); i++) {
      var tool = claudeTool(specs.get(i));
      builder.addTool(i == specs.size() - 1 ? tool.toBuilder().cacheControl(CacheControlEphemeral.builder().build()).build() : tool);
    }
    return builder.build();
  }

  @SuppressWarnings("unchecked")
  static Tool claudeTool(ToolSpec spec) {
    var props = Tool.InputSchema.Properties.builder();
    ((Map<String, Object>) spec.schema().getOrDefault("properties", Map.of()))
        .forEach((field, schema) -> props.putAdditionalProperty(field, JsonValue.from(schema)));
    var schema = Tool.InputSchema.builder().type(JsonValue.from("object")).properties(props.build())
        .required((List<String>) spec.schema().getOrDefault("required", List.of()))
        .putAdditionalProperty("additionalProperties", JsonValue.from(false)).build();
    return Tool.builder().name(spec.name()).description(spec.description()).inputSchema(schema).build();
  }

  /** OpenAI Responses API 함수 정의(같은 이름·스키마). */
  static Map<String, Object> openAiFunction(ToolSpec spec) {
    return Map.of("type", "function", "name", spec.name(), "description", spec.description(),
        "parameters", spec.schema(), "strict", false);
  }
}
