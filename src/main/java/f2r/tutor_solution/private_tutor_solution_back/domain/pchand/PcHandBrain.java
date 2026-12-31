package f2r.tutor_solution.private_tutor_solution_back.domain.pchand;

import com.anthropic.client.AnthropicClient;
import com.anthropic.core.JsonValue;
import com.anthropic.core.ObjectMappers;
import com.anthropic.core.http.HttpResponse;
import com.anthropic.models.messages.MessageCreateParams;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.node.ObjectNode;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.ClaudeCodiChatEngine;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.claude.ClaudeClients;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * PC 코디의 두뇌 통로. PC 프로그램이 만든 요청을 그대로 넘기되 모델만 서버가 정한다. 열쇠는 서버 밖으로 나가지 않는다.
 * Prompt Caching 표시는 PC 프로그램이 시스템 글·도구에 이미 붙여 보내며 그대로 전달된다.
 */
@Component
class PcHandBrain {
  private static final Pattern BETA = Pattern.compile("[A-Za-z0-9,._ -]{1,400}");

  private final AnthropicClient client;
  private final String model;

  @Autowired
  PcHandBrain(@Value("${anthropic.enabled:true}") boolean globalEnabled,
      @Value("${buildit.codi-chat.dedicated:false}") boolean dedicated,
      @Value("${buildit.codi-chat.key-file:}") String keyFile,
      @Value("${codi.pc-hand.model:${buildit.codi-chat.model:claude-haiku-5-5}}") String model) {
    this(dedicated ? ClaudeCodiChatEngine.dedicatedClient(keyFile) : globalEnabled ? ClaudeClients.fromEnv() : null, model);
  }

  PcHandBrain(AnthropicClient client, String model) {
    this.client = client;
    this.model = model;
  }

  boolean available() {
    return client != null;
  }

  String model() {
    return model;
  }

  record Call(MessageCreateParams params, boolean stream) {}

  /** 요청 글을 읽어 모델을 바꾼 호출로 만든다. 형식이 틀리면 IllegalArgumentException. */
  Call prepare(byte[] body, String beta) {
    try {
      var json = ObjectMappers.jsonMapper().readTree(body);
      if (!(json instanceof ObjectNode node) || !node.path("messages").isArray() || !node.path("max_tokens").isInt())
        throw new IllegalArgumentException("body");
      boolean stream = node.path("stream").asBoolean(false);
      node.remove("stream"); // SDK가 통로에 맞게 붙인다.
      node.put("model", model);
      var params = MessageCreateParams.builder()
          .body(ObjectMappers.jsonMapper().treeToValue(node, MessageCreateParams.Body.class));
      if (beta != null && BETA.matcher(beta).matches()) params.putAdditionalHeader("anthropic-beta", beta);
      return new Call(params.build(), stream);
    } catch (JsonProcessingException e) {
      throw new IllegalArgumentException("body");
    } catch (java.io.IOException e) {
      throw new IllegalArgumentException("body");
    }
  }

  /** 모델을 부른다. 호출한 쪽이 응답을 닫는다. */
  HttpResponse send(Call call) {
    var raw = client.messages().withRawResponse();
    return call.stream() ? raw.createStreaming(call.params()) : raw.create(call.params());
  }

  /** 모델 쪽 오류를 PC 프로그램이 아는 형식으로. 내용은 그대로 두되 비어 있으면 짧은 글을 넣는다. */
  static byte[] errorBody(JsonValue body, int status) {
    try {
      var tree = ObjectMappers.jsonMapper().valueToTree(body);
      if (tree.path("error").isObject()) return ObjectMappers.jsonMapper().writeValueAsBytes(tree);
    } catch (JsonProcessingException | IllegalArgumentException ignored) {
      // 아래 기본 글로 답한다.
    }
    return errorBody("api_error", "upstream " + status);
  }

  static byte[] errorBody(String type, String message) {
    var root = ObjectMappers.jsonMapper().createObjectNode().put("type", "error");
    root.putObject("error").put("type", type).put("message", message);
    return root.toString().getBytes(StandardCharsets.UTF_8);
  }
}
