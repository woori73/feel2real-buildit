package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import com.anthropic.core.JsonValue;
import com.anthropic.models.messages.Tool;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Tool contract for one Contributor request. The server chooses which operations to offer. */
final class MuseSparkCodiTools {
  private static final ObjectMapper JSON = new ObjectMapper()
      .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
      .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
  // These operations require no student identifiers. Lookup, selection and human approval stay local.
  private static final Set<String> PUBLIC_TOOLS = Set.of(
      "save_parent_notice_draft", "f2r_tuition_status", "f2r_ledger_summary");
  private final List<Tool> tools;

  MuseSparkCodiTools(Set<String> offered) {
    if (offered.isEmpty() || !PUBLIC_TOOLS.containsAll(offered)) {
      throw new IllegalArgumentException("지원하지 않는 코디 업무입니다.");
    }
    tools = CodiAgentPrompt.tools().stream().filter(tool -> offered.contains(tool.name())).toList();
  }

  List<Map<String, Object>> definitions() {
    return tools.stream().map(tool -> Map.<String, Object>of("type", "function", "function", Map.of(
        "name", tool.name(), "description", tool.description().orElseThrow(),
        "parameters", JsonValue.from(tool.inputSchema()).convert(new TypeReference<Map<String, Object>>() {})))).toList();
  }

  CodiAgentModel.Part readReply(byte[] body, String forcedTool) {
    try {
      JsonNode root = JSON.readTree(body);
      if (root == null) throw invalidReply();
      JsonNode choices = root.path("choices");
      if (!choices.isArray() || choices.size() != 1) throw invalidReply();
      JsonNode choice = choices.get(0);
      JsonNode message = choice.path("message");
      if (!"assistant".equals(message.path("role").asText())) throw invalidReply();
      JsonNode calls = message.path("tool_calls");
      if ("stop".equals(choice.path("finish_reason").asText()) && forcedTool == null
          && (calls.isMissingNode() || calls.isNull() || calls.isArray() && calls.isEmpty())) {
        JsonNode content = message.path("content");
        if (!content.isTextual() || content.textValue().isBlank() || content.textValue().length() > 6000) {
          throw invalidReply();
        }
        return CodiAgentModel.Part.text(content.textValue());
      }
      if (!"tool_calls".equals(choice.path("finish_reason").asText())
          || !calls.isArray() || calls.size() != 1) throw invalidReply();
      JsonNode call = calls.get(0);
      JsonNode function = call.path("function");
      String name = function.path("name").asText("");
      if (!"function".equals(call.path("type").asText()) || (forcedTool != null && !forcedTool.equals(name))) {
        throw invalidReply();
      }
      Tool tool = tools.stream().filter(candidate -> candidate.name().equals(name)).findFirst()
          .orElseThrow(MuseSparkCodiTools::invalidReply);
      String id = call.path("id").asText("");
      String encoded = function.path("arguments").textValue();
      if (!id.matches("[a-zA-Z0-9_-]{1,128}") || encoded == null || encoded.length() > 6000) throw invalidReply();
      JsonNode args = JSON.readTree(encoded);
      if (args == null || !args.isObject()) throw invalidReply();
      var properties = tool.inputSchema().properties().orElseThrow()._additionalProperties();
      for (String field : tool.inputSchema().required().orElse(List.of())) {
        if (!args.hasNonNull(field)) throw invalidReply();
      }
      for (var entry : args.properties()) {
        var field = properties.get(entry.getKey());
        if (field == null) throw invalidReply();
        String type = field.convert(JsonNode.class).path("type").asText();
        JsonNode value = entry.getValue();
        if (!(("string".equals(type) && value.isTextual() && !value.textValue().isBlank())
            || ("boolean".equals(type) && value.isBoolean()))) throw invalidReply();
      }
      return CodiAgentModel.Part.call(id, name, JSON.convertValue(args, new TypeReference<>() {}));
    } catch (IOException e) {
      // Parse errors may quote the provider body. Never propagate that body or the cause.
      throw invalidReply();
    }
  }

  private static IllegalArgumentException invalidReply() {
    return new IllegalArgumentException("코디 업무 응답을 확인할 수 없습니다.");
  }
}
