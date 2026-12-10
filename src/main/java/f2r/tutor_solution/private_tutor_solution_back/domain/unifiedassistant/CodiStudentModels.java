package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;
import com.anthropic.models.messages.Tool;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.ToolUseBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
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
  /** 한 턴에서 도구를 부르고 다시 묻는 최대 횟수(무한 반복 방지). */
  static final int MAX_TOOL_ROUNDS = 6;

  public record Exchange(String question, String answer) {}

  /** tier: 실제로 답한 자리(chat|light|work). 사용량은 넘긴 경우·도구 반복을 모두 더한 값. input은 캐시 읽기 제외. */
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
   * 사진은 바로 학원 핵심 업무 자리(원장과 같음), 긴 여러 단계 풀이(기존 longTask 신호)는 일반 업무 자리, 그 밖에는 자유대화가 먼저 답하고
   * <<ESCALATE>>·빈 답·거절이거나 그 모델을 쓸 수 없으면 일반 업무 자리로 다시 돌린다. 사용 한도 소진은 넘기지 않고 짧은 안내로 끝난다.
   * 학생 도구(tools)는 세 자리 모두에서 쓸 수 있다.
   *
   * @param instructions 학생 지시문 + 학생 맥락(OpenAI용; Claude는 claude가 캐시 블록으로 만든다)
   * @param claude (모델, 자유대화 약속 또는 null) → Claude 요청
   * @param tools 학생 본인 범위 도구(없으면 null)
   */
  public Result reply(String instructions, List<Exchange> history, String question, byte[] photo, String mime,
      BiFunction<String, String, MessageCreateParams> claude, Tools tools) {
    var route = CodiBrain.studentRoute(photo != null, ClaudeCodiChatEngine.longTask(question));
    var exchanges = history == null ? List.<CodiMessages.Exchange>of()
        : history.stream().map(t -> new CodiMessages.Exchange(t.question(), t.answer())).toList();
    Result chat = null;
    if (route.first() == CodiBrain.Tier.CHAT) {
      String provider = brain.provider(CodiBrain.Tier.CHAT);
      String model = model(provider, CodiBrain.Tier.CHAT);
      var next = route.escalation();
      if (!model.isBlank() && !(provider.equals(brain.provider(next)) && model.equals(model(provider, next)))) {
        chat = call(provider, CodiBrain.Tier.CHAT, instructions, exchanges, question, null, null, claude, tools);
        if (chat != null && !CodiEscalation.escalates(chat.text())) return chat;
      }
    }
    var tier = route.first() == CodiBrain.Tier.CHAT ? route.escalation() : route.first();
    var done = call(brain.provider(tier), tier, instructions, exchanges, question, photo, mime, claude, tools);
    if (done.text().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, RETRY);
    return chat == null ? done : new Result(done.text(), done.model(), done.tier(), done.input() + chat.input(),
        done.output() + chat.output(), done.cacheRead() + chat.cacheRead());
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

  private String model(String provider, CodiBrain.Tier tier) {
    return CodiBrain.OPENAI.equals(provider) ? chatGpt.model(tier) : brain.claudeModel(tier);
  }

  private static String label(CodiBrain.Tier tier) {
    return switch (tier) {
      case CHAT -> "chat";
      case LIGHT -> "light";
      case WORK -> "work";
    };
  }

  /** CHAT 자리를 쓸 수 없으면 null. */
  private Result call(String provider, CodiBrain.Tier tier, String instructions, List<CodiMessages.Exchange> history,
      String question, byte[] photo, String mime, BiFunction<String, String, MessageCreateParams> claude, Tools tools) {
    boolean chat = tier == CodiBrain.Tier.CHAT;
    String label = label(tier);
    if (!CodiBrain.OPENAI.equals(provider)) engine.requireAvailable();
    try {
      if (CodiBrain.OPENAI.equals(provider)) {
        var done = chatGpt.student(tier, instructions, history, question, photo, mime, tools);
        if (done == null) return null;
        return new Result(done.text(), done.model(), label, done.input() - done.cached(), done.output(), done.cached());
      }
      return claudeTurn(claude.apply(brain.claudeModel(tier), chat ? CodiEscalation.STUDENT_RULE : null), !chat, chat,
          label, tools);
    } catch (CodiMessages.ModelFailure failure) {
      if (chat && CodiQuota.modelUnavailable(failure.code)) return null;
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, RETRY);
    } catch (ResponseStatusException e) {
      throw e;
    } catch (RuntimeException e) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, RETRY);
    }
  }

  /** Claude 한 턴: 도구 정의는 캐시(마지막 도구에 캐시 표시), 도구를 부르면 결과를 붙여 다시 묻는다. */
  private Result claudeTurn(MessageCreateParams base, boolean deep, boolean chat, String label, Tools tools) {
    var params = withTools(base, tools);
    long input = 0, output = 0, cacheRead = 0;
    for (int round = 0; round <= MAX_TOOL_ROUNDS; round++) {
      Message reply = engine.studentAttempt(params, deep);
      var u = reply.usage();
      input += u.inputTokens() + u.cacheCreationInputTokens().orElse(0L);
      output += u.outputTokens();
      cacheRead += u.cacheReadInputTokens().orElse(0L);
      boolean toolUse = reply.stopReason().filter(StopReason.TOOL_USE::equals).isPresent();
      if (toolUse && tools != null && round < MAX_TOOL_ROUNDS) {
        params = params.toBuilder().addMessage(MessageParam.builder().role(MessageParam.Role.ASSISTANT)
            .contentOfBlockParams(reply.content().stream().map(ContentBlock::toParam).toList()).build())
            .addUserMessageOfBlockParams(results(reply, tools)).build();
        continue;
      }
      boolean refused = reply.stopReason().filter(StopReason.REFUSAL::equals).isPresent();
      if (!refused && reply.stopReason().filter(StopReason.END_TURN::equals).isEmpty())
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, RETRY);
      if (refused && !chat) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, RETRY);
      String text = refused ? "" : reply.content().stream().flatMap(b -> b.text().stream()).map(TextBlock::text)
          .collect(Collectors.joining("\n\n")).strip();
      return new Result(text, reply.model().asString(), label, input, output, cacheRead);
    }
    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, RETRY);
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
