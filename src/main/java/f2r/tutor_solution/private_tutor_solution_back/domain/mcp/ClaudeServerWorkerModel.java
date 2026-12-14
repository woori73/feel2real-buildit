package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import com.anthropic.client.AnthropicClient;
import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.ContentBlock;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.TextBlockParam;
import com.anthropic.models.messages.Tool;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.ToolUseBlockParam;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.ServerTaskUsage;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAgentModel;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.claude.ClaudeClients;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 서버 작업자 모델(Claude). server-worker.enabled(없으면 anthropic.enabled)가 false면 클라이언트를 만들지 않는다
 * (키 없이 부팅, 작업은 「지금 처리할 수 없음」으로 끝남). 다른 Claude 서비스와 따로 켤 수 있다.
 * 시스템·도구 목록·직전 대화까지 캐시한다(같은 작업의 다음 단계에서 다시 읽음).
 */
@Component
class ClaudeServerWorkerModel implements ServerWorkerModel, AutoCloseable {
  static final long MAX_TOKENS = 8192;
  private final AnthropicClient client;
  private final String model;

  @Autowired
  ClaudeServerWorkerModel(@Value("${server-worker.enabled:${anthropic.enabled:false}}") boolean enabled,
      @Value("${server-worker.model:claude-sonnet-5-5}") String model) {
    this(enabled ? clientOrNull() : null, model);
  }

  /** 열쇠·설정이 없어 클라이언트를 못 만들면 부팅을 멈추지 않고 작업자만 꺼 둔다(작업은 「지금 처리할 수 없음」). */
  static AnthropicClient clientOrNull() {
    try {
      return ClaudeClients.fromEnv();
    } catch (RuntimeException e) {
      org.slf4j.LoggerFactory.getLogger(ClaudeServerWorkerModel.class).warn("server worker model unavailable: {}",
          e.getClass().getSimpleName());
      return null;
    }
  }

  ClaudeServerWorkerModel(AnthropicClient client, String model) {
    this.client = client;
    this.model = model;
  }

  @Override
  public boolean available() {
    return client != null;
  }

  @Override
  public Step step(String system, List<Map<String, Object>> tools, List<CodiAgentModel.Turn> turns) {
    if (client == null) throw new IllegalStateException("model_unavailable");
    Message response = client.withOptions(o -> o.timeout(Duration.ofSeconds(180)).maxRetries(1)).messages()
        .create(params(model, system, tools, turns));
    var parts = new ArrayList<CodiAgentModel.Part>();
    for (ContentBlock block : response.content()) {
      block.text().ifPresent(text -> parts.add(CodiAgentModel.Part.text(text.text())));
      block.toolUse().ifPresent(use -> parts.add(CodiAgentModel.Part.call(use.id(), use.name(),
          use._input().convert(new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {}))));
    }
    var usage = response.usage();
    return new Step(List.copyOf(parts), new ServerTaskUsage.Tokens(usage.inputTokens(), usage.outputTokens(),
        usage.cacheReadInputTokens().orElse(0L), usage.cacheCreationInputTokens().orElse(0L)));
  }

  /** 캐시 경계: 시스템, 마지막 도구, 마지막 메시지의 마지막 블록. */
  static MessageCreateParams params(String model, String system, List<Map<String, Object>> tools,
      List<CodiAgentModel.Turn> turns) {
    var cache = CacheControlEphemeral.builder().build();
    var builder = MessageCreateParams.builder().model(model).maxTokens(MAX_TOKENS)
        .systemOfTextBlockParams(List.of(TextBlockParam.builder().text(system).cacheControl(cache).build()));
    for (int i = 0; i < tools.size(); i++) {
      Tool tool = tool(tools.get(i));
      builder.addTool(i == tools.size() - 1 ? tool.toBuilder().cacheControl(cache).build() : tool);
    }
    for (int i = 0; i < turns.size(); i++) {
      var turn = turns.get(i);
      var content = new ArrayList<ContentBlockParam>();
      for (int j = 0; j < turn.parts().size(); j++) {
        var part = turn.parts().get(j);
        boolean cached = i == turns.size() - 1 && j == turn.parts().size() - 1;
        switch (part.type()) {
          case "tool_use" -> {
            var input = ToolUseBlockParam.Input.builder();
            part.input().forEach((key, value) -> input.putAdditionalProperty(key, JsonValue.from(value)));
            var block = ToolUseBlockParam.builder().id(part.id()).name(part.name()).input(input.build());
            if (cached) block.cacheControl(cache);
            content.add(ContentBlockParam.ofToolUse(block.build()));
          }
          case "tool_result" -> {
            var block = ToolResultBlockParam.builder().toolUseId(part.id()).content(part.text()).isError(part.error());
            if (cached) block.cacheControl(cache);
            content.add(ContentBlockParam.ofToolResult(block.build()));
          }
          default -> {
            if (part.text() == null || part.text().isBlank()) continue;
            var block = TextBlockParam.builder().text(part.text());
            if (cached) block.cacheControl(cache);
            content.add(ContentBlockParam.ofText(block.build()));
          }
        }
      }
      if (content.isEmpty()) content.add(ContentBlockParam.ofText(TextBlockParam.builder().text("…").build()));
      builder.addMessage(MessageParam.builder()
          .role("user".equals(turn.role()) ? MessageParam.Role.USER : MessageParam.Role.ASSISTANT)
          .contentOfBlockParams(content).build());
    }
    return builder.build();
  }

  @SuppressWarnings("unchecked")
  static Tool tool(Map<String, Object> definition) {
    var schema = definition.get("inputSchema") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.<String, Object>of();
    var properties = Tool.InputSchema.Properties.builder();
    if (schema.get("properties") instanceof Map<?, ?> props)
      props.forEach((key, value) -> properties.putAdditionalProperty(String.valueOf(key), JsonValue.from(value)));
    var input = Tool.InputSchema.builder().properties(properties.build());
    if (schema.get("required") instanceof List<?> required) input.required(required.stream().map(String::valueOf).toList());
    return Tool.builder().name(String.valueOf(definition.get("name")))
        .description(String.valueOf(definition.getOrDefault("description", ""))).inputSchema(input.build()).build();
  }

  @Override
  public void close() {
    if (client != null) client.close();
  }
}
