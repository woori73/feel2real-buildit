package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;

final class McpCodiApps {
  private static final String PREFIX = "ui://f2r-codi/";
  private static final Map<String, String> CARDS = Map.of(
      "f2r_ledger_summary", "ledger-summary",
      "f2r_attendance_mark", "attendance",
      "f2r_grading_save", "grading",
      "f2r_student_book", "grading",
      "testprep_overview", "testprep",
      "f2r_pc_task_list", "production",
      "academy_homepage_read", "homepage",
      "academy_homepage_publish", "homepage");

  private McpCodiApps() {}

  /** Additional display data is delivered in MCP metadata, separate from the existing text JSON. */
  record Result(Map<String, Object> text, Map<String, ?> card) {}

  static Map<String, Object> withResource(Map<String, Object> tool) {
    String card = CARDS.get(tool.get("name"));
    if (card == null) return tool;
    var app = new LinkedHashMap<>(tool);
    app.put("_meta", Map.of("ui", Map.of("resourceUri", PREFIX + card, "visibility", List.of("model"))));
    return app;
  }

  static Map<String, Object> resource(String uri) {
    if (!uri.startsWith(PREFIX)) return null;
    String card = uri.substring(PREFIX.length());
    if (!CARDS.containsValue(card)) return null;
    return Map.of("contents", List.of(Map.of(
        "uri", uri,
        "mimeType", "text/html;profile=mcp-app",
        "text", Template.HTML.replace("__CARD_KIND__", card),
        "_meta", Map.of("ui", Map.of("csp", Map.of())))));
  }

  private static final class Template {
    private static final String HTML = load();

    private static String load() {
      try {
        String script = new ClassPathResource("mcp/apps/codi-cards.js").getContentAsString(StandardCharsets.UTF_8);
        String hash = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256")
            .digest(script.getBytes(StandardCharsets.UTF_8)));
        return new ClassPathResource("mcp/apps/codi-card.html").getContentAsString(StandardCharsets.UTF_8)
            .replace("__SCRIPT_HASH__", hash)
            .replace("__CARD_SCRIPT__", script)
            .replace("__F2R_LOGO__", image("F2R_logo_pure.png", "png"))
            .replace("__CODI_MASCOT__", image("agents/codi/idle.webp", "webp"));
      } catch (IOException | NoSuchAlgorithmException e) {
        throw new IllegalStateException("Cannot load F2R card template", e);
      }
    }

    private static String image(String path, String format) throws IOException {
      byte[] bytes = new ClassPathResource("static/img/" + path).getContentAsByteArray();
      return "data:image/" + format + ";base64," + Base64.getEncoder().encodeToString(bytes);
    }
  }
}
