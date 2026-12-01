package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;

final class McpLedgerApp {
  static final String URI = "ui://f2r-codi/ledger-summary";

  private McpLedgerApp() {}

  static Map<String, Object> resource() {
    return Map.of("contents", List.of(Map.of(
        "uri", URI,
        "mimeType", "text/html;profile=mcp-app",
        "text", Template.HTML,
        "_meta", Map.of("ui", Map.of("csp", Map.of())))));
  }

  private static final class Template {
    // Embed the existing feel2real.co.kr static assets so rendering needs no network.
    private static final String HTML = load();

    private static String load() {
      try {
        return new ClassPathResource("mcp/apps/ledger-summary.html")
            .getContentAsString(StandardCharsets.UTF_8)
            .replace("__F2R_LOGO__", image("F2R_logo_pure.png", "png"))
            .replace("__CODI_MASCOT__", image("agents/codi/idle.webp", "webp"));
      } catch (IOException e) {
        throw new IllegalStateException("Cannot load F2R ledger card", e);
      }
    }

    private static String image(String path, String format) throws IOException {
      byte[] bytes = new ClassPathResource("static/img/" + path).getContentAsByteArray();
      return "data:image/" + format + ";base64," + Base64.getEncoder().encodeToString(bytes);
    }
  }
}
