package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;
import java.util.List;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * 학생 코디(F2R 학원 전용 코디)의 자리·공급자 선택(원장 결정 2026-12-10, CODI_MODEL_POLICY_r1 §3-1·§4).
 * 학생은 자유대화(CHAT, 기본 luna)와 공부(LIGHT, 기본 terra)만 쓴다 — 학원 핵심 업무(WORK)와 원장 도구는 쓰지 않는다.
 * 지시문(학생 보호 규칙)과 학생 맥락은 호출한 쪽(studentapp.codi)이 그대로 만든다.
 */
@Component
public class CodiStudentModels {
  /** 학생에게 보이는 연결 오류(공급자 오류 원문은 학생 입력이 섞일 수 있어 돌려주지 않는다). */
  static final String RETRY = "코디 연결이 잠깐 끊겼어. 다시 눌러 줘.";

  public record Exchange(String question, String answer) {}

  /** tier: 실제로 답한 자리(chat|light). 사용량은 넘긴 경우 두 호출을 더한 값. input은 캐시 읽기 제외. */
  public record Result(String text, String model, String tier, long input, long output, long cacheRead) {}

  private final CodiBrain brain;
  private final CodiChatGpt chatGpt;
  private final ClaudeCodiChatEngine engine;

  CodiStudentModels(CodiBrain brain, CodiChatGpt chatGpt, ClaudeCodiChatEngine engine) {
    this.brain = brain;
    this.chatGpt = chatGpt;
    this.engine = engine;
  }

  /**
   * 사진·긴 여러 단계 풀이(기존 longTask 신호)는 바로 공부 자리, 그 밖에는 자유대화가 먼저 답하고 <<ESCALATE>>·빈 답·거절이거나
   * 그 모델을 쓸 수 없으면 공부 자리로 다시 돌린다. 사용 한도 소진은 넘기지 않고 짧은 안내로 끝난다.
   *
   * @param instructions 학생 지시문 + 학생 맥락(OpenAI용; Claude는 claude가 캐시 블록으로 만든다)
   * @param claude (모델, 자유대화 약속 또는 null) → Claude 요청
   */
  public Result reply(String instructions, List<Exchange> history, String question, byte[] photo, String mime,
      BiFunction<String, String, MessageCreateParams> claude) {
    var route = CodiBrain.studentRoute(photo != null, ClaudeCodiChatEngine.longTask(question));
    var exchanges = history == null ? List.<CodiMessages.Exchange>of()
        : history.stream().map(t -> new CodiMessages.Exchange(t.question(), t.answer())).toList();
    Result chat = null;
    if (route.first() == CodiBrain.Tier.CHAT) {
      String provider = brain.provider(CodiBrain.Tier.CHAT);
      String model = model(provider, CodiBrain.Tier.CHAT);
      if (!model.isBlank() && !(provider.equals(brain.provider(CodiBrain.Tier.LIGHT))
          && model.equals(model(provider, CodiBrain.Tier.LIGHT)))) {
        chat = call(provider, CodiBrain.Tier.CHAT, instructions, exchanges, question, null, null, claude);
        if (chat != null && !CodiEscalation.escalates(chat.text())) return chat;
      }
    }
    var done = call(brain.provider(CodiBrain.Tier.LIGHT), CodiBrain.Tier.LIGHT, instructions, exchanges, question,
        photo, mime, claude);
    if (done.text().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, RETRY);
    return chat == null ? done : new Result(done.text(), done.model(), done.tier(), done.input() + chat.input(),
        done.output() + chat.output(), done.cacheRead() + chat.cacheRead());
  }

  private String model(String provider, CodiBrain.Tier tier) {
    return CodiBrain.OPENAI.equals(provider) ? chatGpt.model(tier) : brain.claudeModel(tier);
  }

  /** CHAT 자리를 쓸 수 없으면 null. */
  private Result call(String provider, CodiBrain.Tier tier, String instructions, List<CodiMessages.Exchange> history,
      String question, byte[] photo, String mime, BiFunction<String, String, MessageCreateParams> claude) {
    boolean chat = tier == CodiBrain.Tier.CHAT;
    String label = chat ? "chat" : "light";
    if (!CodiBrain.OPENAI.equals(provider)) engine.requireAvailable();
    try {
      if (CodiBrain.OPENAI.equals(provider)) {
        var done = chatGpt.student(tier, instructions, history, question, photo, mime);
        if (done == null) return null;
        return new Result(done.text(), done.model(), label, done.input() - done.cached(), done.output(), done.cached());
      }
      Message reply = engine.studentAttempt(claude.apply(brain.claudeModel(tier), chat ? CodiEscalation.STUDENT_RULE : null),
          !chat);
      boolean refused = reply.stopReason().filter(StopReason.REFUSAL::equals).isPresent();
      if (!refused && reply.stopReason().filter(StopReason.END_TURN::equals).isEmpty())
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, RETRY);
      if (refused && !chat) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, RETRY);
      String text = refused ? "" : reply.content().stream().flatMap(b -> b.text().stream()).map(TextBlock::text)
          .collect(Collectors.joining("\n\n")).strip();
      var u = reply.usage();
      return new Result(text, reply.model().asString(), label,
          u.inputTokens() + u.cacheCreationInputTokens().orElse(0L), u.outputTokens(), u.cacheReadInputTokens().orElse(0L));
    } catch (CodiMessages.ModelFailure failure) {
      if (chat && CodiQuota.modelUnavailable(failure.code)) return null;
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, RETRY);
    } catch (ResponseStatusException e) {
      throw e;
    } catch (RuntimeException e) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, RETRY);
    }
  }
}
