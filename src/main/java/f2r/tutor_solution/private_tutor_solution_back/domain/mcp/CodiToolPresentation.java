package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import java.util.Collection;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;

/** Presentation only. The original, grant-bound arguments are used for approval. */
public final class CodiToolPresentation {
  private CodiToolPresentation() {}

  private static final Pattern WIRE = Pattern.compile(
      "\\b(?:requestId|planHash|tool_use_id|mcp_tool_use|mcp_tool_result)\\b");
  private static final Pattern KEY = Pattern.compile("(?:\"([^\"\\\\]+)\"|([a-zA-Z_][a-zA-Z0-9_]*))\\s*[:=]");
  private static final Pattern OBJECT = Pattern.compile("^\\s*\\[|\\{\\s*(?:$|\"|[a-zA-Z_][a-zA-Z0-9_]*\\s*=|\\})");

  public static String text(String value, Collection<String> usedTools, Collection<String> argumentKeys) {
    if (value == null || value.isEmpty()) return "";
    var visible = new StringBuilder();
    var projection = new Preview();
    projection.accept(value, usedTools, argumentKeys, visible::append);
    projection.finish(visible::append);
    String result = visible.toString();
    return result.equals(value) ? value : result.stripTrailing();
  }

  private static boolean internal(String line, Collection<String> names, Collection<String> keys) {
    if (WIRE.matcher(line).find() || names.stream().anyMatch(line::contains)) return true;
    var matcher = KEY.matcher(line);
    while (matcher.find())
      if (keys.contains(matcher.group(1) == null ? matcher.group(2) : matcher.group(1))) return true;
    return false;
  }

  /** Hold a candidate block until even its last key has been inspected. Ordinary prose streams by line. */
  public static final class Preview {
    private final StringBuilder block = new StringBuilder();
    private int depth;
    private boolean quoted, escaped, fence, hidden;

    public void accept(String lines, Collection<String> tools, Collection<String> keys,
        java.util.function.Consumer<String> output) {
      if (lines.isEmpty()) return;
      for (String line : lines.split("(?<=\\n)")) {
        String stripped = line.strip();
        boolean openingFence = block.isEmpty() && stripped.matches("(?i)```(?:json)?");
        if (block.isEmpty() && !openingFence && !OBJECT.matcher(line).find()) {
          if (!internal(line, tools, keys)) output.accept(line);
          continue;
        }
        block.append(line);
        hidden |= internal(line, tools, keys);
        if (openingFence) fence = true;
        else if (fence) {
          if (stripped.equals("```")) finish(output);
        } else {
          for (char ch : line.toCharArray()) {
            if (escaped) escaped = false;
            else if (quoted && ch == '\\') escaped = true;
            else if (ch == '"') quoted = !quoted;
            else if (!quoted && (ch == '{' || ch == '[')) depth++;
            else if (!quoted && depth > 0 && (ch == '}' || ch == ']')) depth--;
          }
          if (depth == 0) finish(output);
        }
      }
    }

    public void finish(java.util.function.Consumer<String> output) {
      if (!hidden && !block.isEmpty()) output.accept(block.toString());
      block.setLength(0);
      depth = 0;
      quoted = escaped = fence = hidden = false;
    }
  }

  private static String field(String tool, JsonNode args, String key) {
    if (args == null || !args.path(key).isString()) return "";
    return McpRedaction.text(text(args.get(key).asText(), java.util.List.of(tool), java.util.Set.of()))
        .replace("\\n", "\n").strip();
  }

  static String draft(String tool, JsonNode args) {
    return draft(tool, args, "");
  }

  static String draft(String tool, JsonNode args, String description) {
    String title = field(tool, args, "title");
    if (McpGateway.SAVE_PARENT_NOTICE_DRAFT.equals(tool)) {
      return (title.isEmpty() ? "학부모 안내문" : title.replace('\n',' ')) + "\n" + field(tool, args, "body");
    }
    String action = McpGateway.TOOL_TITLES.get(tool);
    if (action == null) {
      String first = description.split("[.\\n]", 2)[0];
      action = first.matches(".*[가-힣].*") && !first.contains("_") ? first : "요청한 작업 확인";
    }
    var lines = new java.util.ArrayList<String>();
    lines.add(action);
    if (!title.isEmpty()) lines.add(title);
    // 비서방 글은 원장이 올릴 본문을 그대로 보고 승인한다.
    // 다른 비서의 답을 코디가 대신 올리면 원래 비서 이름을 함께 보인다.
    if (McpAssistantRoomTools.POST.equals(tool)) {
      String relayedFrom = field(tool, args, "relayedFrom");
      if (!relayedFrom.isEmpty()) lines.add("작성자: " + relayedFrom.replace('\n', ' ') + " · 코디 전달");
      lines.add(field(tool, args, "body"));
    }
    String month = field(tool, args, "month");
    if (!month.isEmpty()) lines.add("대상 월 · " + month);
    for (String key : java.util.List.of("amount", "paidAmount", "billedAmount")) {
      if (args != null && args.path(key).isIntegralNumber()) {
        String label = switch (key) { case "paidAmount" -> "납부액"; case "billedAmount" -> "청구액"; default -> "금액"; };
        lines.add(label + " · " + args.get(key).asLong() + "원");
      }
    }
    return String.join("\n", lines);
  }
}
