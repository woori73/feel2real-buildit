package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import java.util.Collection;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;

/** Presentation only. The original, grant-bound arguments are used for approval. */
public final class CodiToolPresentation {
  private CodiToolPresentation() {}

  private static final Pattern WIRE = Pattern.compile(
      "\\b(?:requestId|planHash|tool_use_id|mcp_tool_use|mcp_tool_result)\\b"
      + "|\\b[a-z][a-z0-9]*(?:_[a-z0-9]+)+\\s*[`*]*\\s*[·:(]\\s*\\{");
  private static final Pattern STRUCTURE = Pattern.compile(
      "(?m)^[ \\t]*(?:```json|\\{|\\[)[ \\t]*$|\\{\\s*(?:\"|[a-zA-Z][a-zA-Z0-9_]*=|\\})|\\[\\s*\\{");

  public static String text(String value, Collection<String> usedTools, boolean toolResult) {
    if (value == null || value.isEmpty()) return "";
    var wire = WIRE.matcher(value);
    int cut = wire.find() ? wire.start() : value.length();
    for (String name : usedTools) {
      int at = value.indexOf(name);
      if (at >= 0) cut = Math.min(cut, at);
    }
    if (toolResult || cut < value.length()) {
      var object = STRUCTURE.matcher(value);
      if (object.find()) cut = Math.min(cut, object.start());
    }
    if (cut == value.length()) return value;
    return value.substring(0, value.lastIndexOf('\n', cut) + 1).stripTrailing();
  }

  /** Filter complete lines before streaming them. Once a payload begins, withhold its continuations. */
  public static final class Preview {
    private boolean payload;

    public void emit(String lines, Collection<String> usedTools, java.util.function.Consumer<String> output) {
      if (payload) return;
      String visible = text(lines, usedTools, !usedTools.isEmpty());
      payload = !visible.equals(lines);
      if (!visible.isEmpty()) output.accept(McpRedaction.text(visible));
    }
  }

  private static String field(String tool, JsonNode args, String key) {
    if (args == null || !args.path(key).isString()) return "";
    return McpRedaction.text(text(args.get(key).asText(), java.util.List.of(tool), true))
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
