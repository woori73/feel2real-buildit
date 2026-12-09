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
  // Ignore URL parameters only for argument-key matching. Wire IDs and tool names are checked on the original line.
  private static final Pattern HTTP_URL = Pattern.compile("(?i)\\bhttps?://[^\\s<>\"\\\\`)}\\]]+");
  private static final Pattern MARKDOWN_LINK = Pattern.compile("^\\s*\\[[^\\]\\n]+\\]\\(https?://", Pattern.CASE_INSENSITIVE);
  private static final Pattern OBJECT = Pattern.compile("^\\s*\\[|\\{\\s*(?:$|\"|[a-zA-Z_][a-zA-Z0-9_]*\\s*=|\\})");

  public static String text(String value, Collection<String> usedTools, Collection<String> argumentKeys) {
    if (value == null || value.isEmpty()) return "";
    return text(value, usedTools, argumentKeys, java.util.Set.of());
  }

  public static String text(String value, Collection<String> usedTools, Collection<String> argumentKeys,
      Collection<String> citations) {
    if (value == null || value.isEmpty()) return "";
    var visible = new StringBuilder();
    var projection = new Preview(citations);
    projection.accept(value, usedTools, argumentKeys, visible::append);
    projection.finish(visible::append);
    String result = visible.toString();
    return result.equals(value) ? value : result.stripTrailing();
  }

  private static final Pattern PRIVATE_PARAM = Pattern.compile(
      "(?i)(?:^|[?&;])(?:requestId|planHash|tool_use_id|access_token|refresh_token|token|signature|x-amz-signature|api_key)=");

  public static boolean citationUrl(String url) {
    try {
      var uri = java.net.URI.create(url);
      return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null
          && !PRIVATE_PARAM.matcher(java.util.Objects.toString(uri.getQuery(), "")).find()
          && !PRIVATE_PARAM.matcher(java.util.Objects.toString(uri.getFragment(), "")).find()
          && url.chars().noneMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c));
    } catch (IllegalArgumentException invalid) {
      return false;
    }
  }

  // A public URL is evidence, even when its query uses the same field names as a tool.
  // Inspect adjacent prose separately. A credential-bearing URL is never used as evidence.
  private static final Pattern SCHOOL = Pattern.compile(
      "(?:.*\\.)?(?:(?:es|ms|hs|school)\\.kr|(?:moe|sen|goe|ice|pen|dge|gen|dje|use|sje|gwe|cbe|cne|jbe|jne|gbe|gne|jje|schoolinfo)\\.go\\.kr)");

  public static boolean schoolSourceUrl(String url) {
    return citationUrl(url) && schoolHost(url);
  }

  private static boolean schoolHost(String url) {
    return SCHOOL.matcher(java.net.URI.create(url).getHost().toLowerCase(java.util.Locale.ROOT)).matches();
  }

  private static String linkSentence(String line, Collection<String> names, Collection<String> keys,
      Collection<String> citations) {
    var links = HTTP_URL.matcher(line);
    var out = new StringBuilder();
    int end = 0;
    boolean publicLink = false;
    while (links.find()) {
      out.append(maskFields(line.substring(end, links.start()), names, keys));
      String url = links.group();
      if (citationUrl(url) && (citations.contains(url) || url.equals(line.strip())
          || schoolHost(url))) {
        out.append(links.group());
        publicLink = true;
      } else {
        out.append("[가림]");
      }
      end = links.end();
    }
    return publicLink ? out.append(maskFields(line.substring(end), names, keys)).toString() : "";
  }

  private static String maskFields(String segment, Collection<String> names, Collection<String> keys) {
    var fields = KEY.matcher(segment);
    var out = new StringBuilder();
    int end = 0;
    while (fields.find(end)) {
      String key = fields.group(1) == null ? fields.group(2) : fields.group(1);
      if (!keys.contains(key) && !WIRE.matcher(key).matches() && !names.contains(key)) {
        out.append(segment, end, fields.end());
        end = fields.end();
        continue;
      }
      out.append(segment, end, fields.start()).append("[가림]");
      end = fields.end();
      while (end < segment.length() && (segment.charAt(end) == ' ' || segment.charAt(end) == '\t')) end++;
      if (end < segment.length() && (segment.charAt(end) == '"' || segment.charAt(end) == '\'')) {
        char quote = segment.charAt(end++);
        while (end < segment.length()) {
          char c = segment.charAt(end++);
          if (c == '\\' && end < segment.length()) end++;
          else if (c == quote) break;
        }
      } else if (WIRE.matcher(key).matches() || (end < segment.length() && Character.isDigit(segment.charAt(end)))) {
        while (end < segment.length() && !Character.isWhitespace(segment.charAt(end))) end++;
      } else {
        // Unquoted free-form arguments may contain spaces. Keep the following link intact.
        while (end < segment.length() && segment.charAt(end) != '\n') end++;
      }
    }
    String result = WIRE.matcher(out.append(segment, end, segment.length())).replaceAll("[가림]");
    for (String name : names) result = result.replace(name, "[가림]");
    return result;
  }

  private static boolean internal(String line, Collection<String> names, Collection<String> keys) {
    if (WIRE.matcher(line).find() || names.stream().anyMatch(line::contains)) return true;
    var matcher = KEY.matcher(HTTP_URL.matcher(line).replaceAll(" "));
    while (matcher.find())
      if (keys.contains(matcher.group(1) == null ? matcher.group(2) : matcher.group(1))) return true;
    return false;
  }

  /** Hold a candidate block until even its last key has been inspected. Ordinary prose streams by line. */
  public static final class Preview {
    private final Collection<String> citations;
    private final StringBuilder block = new StringBuilder();

    public Preview() { this(java.util.Set.of()); }
    public Preview(Collection<String> citations) { this.citations = citations; }

    private int depth;
    private boolean quoted, escaped, fence, hidden;

    public void accept(String lines, Collection<String> tools, Collection<String> keys,
        java.util.function.Consumer<String> output) {
      if (lines.isEmpty()) return;
      for (String line : lines.split("(?<=\\n)")) {
        String stripped = line.strip();
        boolean openingFence = block.isEmpty() && stripped.matches("(?i)```(?:json)?");
        var object = OBJECT.matcher(line);
        if (block.isEmpty() && !openingFence) {
          boolean structured = object.find();
          if (structured && MARKDOWN_LINK.matcher(line).find()) structured = object.find();
          if (!structured) {
            output.accept(internal(line, tools, keys) ? linkSentence(line, tools, keys, citations) : line);
            continue;
          }
          // Preserve the human introduction to an inline payload. Inspect the payload as a whole.
          if (object.start() > 0 && HTTP_URL.matcher(line.substring(0, object.start())).find()) {
            String intro = line.substring(0, object.start());
            output.accept(internal(intro, tools, keys) ? linkSentence(intro, tools, keys, citations) : intro);
            line = line.substring(object.start());
          }
        }
        block.append(line);
        hidden |= internal(line, tools, keys);
        if (openingFence) fence = true;
        else if (fence) {
          if (stripped.equals("```")) finish(output);
        } else {
          int firstClose = -1;
          for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (escaped) escaped = false;
            else if (quoted && ch == '\\') escaped = true;
            else if (ch == '"') quoted = !quoted;
            else if (!quoted && (ch == '{' || ch == '[')) depth++;
            else if (!quoted && depth > 0 && (ch == '}' || ch == ']')) {
              depth--;
              if (depth == 0 && firstClose < 0) firstClose = i + 1;
            }
          }
          if (depth == 0) {
            String tail = hidden && firstClose >= 0 ? line.substring(firstClose) : "";
            finish(output);
            // A citation after a closed JSON echo belongs to the surrounding answer.
            if (HTTP_URL.matcher(tail).find() && !tail.contains("{")
                && (!OBJECT.matcher(tail).find() || MARKDOWN_LINK.matcher(tail).find())) {
              output.accept(linkSentence(tail, tools, keys, citations));
            }
          }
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
