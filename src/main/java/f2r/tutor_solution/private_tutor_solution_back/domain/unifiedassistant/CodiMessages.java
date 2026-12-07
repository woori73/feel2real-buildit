package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.helpers.BetaMessageAccumulator;
import com.anthropic.models.beta.messages.*;
import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
class CodiMessages implements AutoCloseable {
  static final String SYSTEM =
      "원장님의 친구 같은 비서 코디. 무엇이든 돕고, 먼저 해 주고, 꼭 필요할 때만 한 줄로 묻는다. 기록은 승인 버튼으로 확정.";

  record Exchange(String question, String answer) {}

  record Reply(String text, String model) {}

  private final AnthropicClient client;
  private final String quick, deep;
  private final InstantSource clock;

  CodiMessages(
      @Value("${anthropic.enabled:false}") boolean global,
      @Value("${buildit.codi-chat.dedicated:false}") boolean dedicated,
      @Value("${buildit.codi-chat.key-file:}") String keyFile,
      @Value("${buildit.codi-chat.model:claude-haiku-5-5}") String quick,
      @Value("${buildit.codi-chat.grading-model:claude-sonnet-5-5}") String deep,
      InstantSource clock) {
    this.client =
        dedicated
            ? ClaudeCodiChatEngine.dedicatedClient(keyFile)
            : global ? AnthropicOkHttpClient.fromEnv() : null;
    this.quick = quick;
    this.deep = deep;
    this.clock = clock;
  }

  MessageCreateParams request(
      List<Exchange> history, String question, CodiGradingPhotos photos, CodiAgentMcp.Turn turn) {
    boolean advanced =
        photos != null
            || ClaudeCodiChatEngine.longTask(question)
            || question.contains("채점")
            || question.contains("분석");
    var cache = BetaCacheControlEphemeral.builder().build();
    var b =
        MessageCreateParams.builder()
            .model(advanced ? deep : quick)
            .maxTokens(advanced ? 16384 : 8192)
            .systemOfBetaTextBlockParams(
                List.of(BetaTextBlockParam.builder().text(SYSTEM).cacheControl(cache).build()));
    if (advanced) b.thinking(BetaThinkingConfigAdaptive.builder().build());
    if (turn != null)
      b.addBeta("mcp-client-2025-11-20")
          .addMcpServer(
              BetaRequestMcpServerUrlDefinition.builder()
                  .name("f2r")
                  .url(turn.url())
                  .authorizationToken(turn.bearer())
                  .build())
          .addTool(BetaMcpToolset.builder().mcpServerName("f2r").cacheControl(cache).build());
    for (int n = 0; n < history.size(); n++) {
      var exchange = history.get(n);
      b.addUserMessage(exchange.question());
      var reply = BetaTextBlockParam.builder().text(exchange.answer());
      if (n + 1 == history.size()) reply.cacheControl(cache);
      b.addAssistantMessageOfBetaContentBlockParams(
          List.of(BetaContentBlockParam.ofText(reply.build())));
    }
    var blocks = new ArrayList<BetaContentBlockParam>();
    if (photos != null)
      for (var p : photos.items()) {
        var source =
            BetaBase64ImageSource.builder()
                .mediaType(BetaBase64ImageSource.MediaType.of(p.mediaType().asString()))
                .data(Base64.getEncoder().encodeToString(p.bytes()))
                .build();
        var image = BetaImageBlockParam.builder().source(source);
        if (blocks.size() + 1 == photos.items().size()) image.cacheControl(cache);
        blocks.add(BetaContentBlockParam.ofImage(image.build()));
      }
    String context =
        "현재 한국 시각 " + ZonedDateTime.now(clock.withZone(KstTime.ZONE)) + "\n" + question;
    blocks.add(BetaContentBlockParam.ofText(BetaTextBlockParam.builder().text(context).build()));
    return b.addUserMessageOfBetaContentBlockParams(blocks).build();
  }

  Reply answer(
      List<Exchange> history, String question, CodiGradingPhotos photos, CodiAgentMcp.Turn turn) {
    if (client == null)
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "코디 AI 연결을 확인해 주세요.");
    var params = request(history, question, photos, turn);
    var messages =
        client.withOptions(o -> o.timeout(Duration.ofSeconds(210)).maxRetries(0)).beta().messages();
    var accumulator = BetaMessageAccumulator.create();
    try (var stream = messages.createStreaming(params)) {
      stream.stream().forEachOrdered(accumulator::accumulate);
      var response = accumulator.message();
      if (response.stopReason().filter(BetaStopReason.END_TURN::equals).isEmpty())
        throw new IllegalStateException();
      String text =
          response.content().stream()
              .flatMap(b -> b.text().stream())
              .map(BetaTextBlock::text)
              .collect(java.util.stream.Collectors.joining("\n"));
      if (text.isBlank() && (turn == null || turn.decisions().isEmpty()))
        throw new IllegalStateException();
      return new Reply(text.isBlank() ? "승인할 내용을 확인해 주세요." : text, response.model().asString());
    } catch (RuntimeException e) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "코디 답변을 완료하지 못했습니다.");
    }
  }

  public void close() {
    if (client != null) client.close();
  }
}
