package f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlock;
import com.anthropic.models.messages.TextBlockParam;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.claude.ClaudeClients;
import java.util.List;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 입시상담 답변용 Claude 하이쿠 통로(원장 지시 2026-12-20 「모델을 하이쿠 5.5로 변경」). 검색·프롬프트는 부르는 쪽이 만든다.
 * 시스템 프롬프트는 매번 같으므로 캐시한다. 실패·거절이면 retryable 실패를 돌려 부르는 쪽 예비(GPT)로 넘어가게 한다.
 */
@Component
public class ClaudeHaikuLlmTransport implements NewStartLlmTransport {
  private static final Logger log = LoggerFactory.getLogger(ClaudeHaikuLlmTransport.class);
  private static final String ERROR = "AI 서비스 연결에 실패했습니다. 잠시 후 다시 시도해 주세요.";
  private final AnthropicClient client;
  private final String model;

  @Autowired
  public ClaudeHaikuLlmTransport(@Value("${anthropic.enabled:false}") boolean enabled,
      @Value("${app.admissions.llm.haiku-model:claude-haiku-5-5}") String model) {
    this(enabled ? ClaudeClients.fromEnv() : null, model);
  }

  ClaudeHaikuLlmTransport(AnthropicClient client, String model) {
    this.client = client;
    this.model = model;
  }

  @Override
  public String name() { return "claude-haiku"; }

  public boolean available() { return client != null; }

  @Override
  public NewStartLlmCompletion complete(String systemPrompt, String prompt, int maxOutputChars) {
    if (client == null) return NewStartLlmCompletion.failed(ERROR, false);
    try {
      Message message = client.messages().create(MessageCreateParams.builder()
          .model(model)
          .maxTokens(8000)
          .systemOfTextBlockParams(List.of(TextBlockParam.builder()
              .text(systemPrompt == null || systemPrompt.isBlank() ? " " : systemPrompt)
              .cacheControl(CacheControlEphemeral.builder().build())
              .build()))
          .addUserMessage(prompt == null || prompt.isBlank() ? " " : prompt)
          .build());
      return parse(message, maxOutputChars);
    } catch (RuntimeException e) {
      log.info("claude-haiku failed type={}", e.getClass().getSimpleName());
      return NewStartLlmCompletion.failed(ERROR, true);
    }
  }

  NewStartLlmCompletion parse(Message message, int maxOutputChars) {
    if (message.stopReason().map(r -> r.equals(StopReason.REFUSAL)).orElse(false)) {
      return NewStartLlmCompletion.failed(ERROR, true);
    }
    String answer = message.content().stream()
        .flatMap(block -> block.text().stream())
        .map(TextBlock::text)
        .collect(Collectors.joining())
        .strip();
    if (answer.isBlank()) return NewStartLlmCompletion.failed(ERROR, true);
    log.info("claude-haiku model={} inputTokens={} cacheReadTokens={} outputTokens={}", model,
        message.usage().inputTokens(), message.usage().cacheReadInputTokens().orElse(0L),
        message.usage().outputTokens());
    if (maxOutputChars > 0 && answer.length() > maxOutputChars) answer = answer.substring(0, maxOutputChars);
    return NewStartLlmCompletion.success(answer, name(), model);
  }
}
