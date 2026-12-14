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
  private static final Map<String, String> CARDS = Map.ofEntries(
      Map.entry("f2r_ledger_summary", "ledger-summary"),
      Map.entry("f2r_ledger_questions", "ledger-questions"),
      Map.entry("f2r_attendance_mark", "attendance"),
      Map.entry("f2r_student_change", "student-registration"),
      Map.entry("f2r_grading_save", "grading"),
      Map.entry("f2r_student_book", "grading"),
      Map.entry("testprep_overview", "testprep"),
      Map.entry("f2r_pc_task_list", "production"),
      Map.entry("academy_homepage_read", "homepage"),
      Map.entry("academy_homepage_publish", "homepage"),
      Map.entry("f2r_exam_assign", "exam-assign"),
      Map.entry("f2r_assignment_status", "assignment-status"));

  private McpCodiApps() {}

  /** Additional display data is delivered in MCP metadata, separate from the existing text JSON. */
  record Result(Map<String, Object> text, Map<String, ?> card) {}

  static Map<String, Object> withResource(Map<String, Object> tool) {
    String card = CARDS.get(tool.get("name"));
    if (card == null) return tool;
    var app = new LinkedHashMap<>(tool);
    var metadata = new LinkedHashMap<String, Object>();
    if (tool.get("_meta") instanceof Map<?, ?> existing)
      existing.forEach((key, value) -> metadata.put((String) key, value));
    metadata.put("ui", Map.of("resourceUri", PREFIX + card, "visibility", List.of("model")));
    app.put("_meta", metadata);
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

  static Map<String, Object> withMascot(String tool, Object value, Map<String, Object> response) {
    String card = CARDS.get(tool);
    if (card == null) return response;
    var metadata = new LinkedHashMap<String, Object>();
    if (response.get("_meta") instanceof Map<?, ?> current) {
      current.forEach((key, item) -> metadata.put((String) key, item));
    }
    var data = value instanceof Map<?, ?> map ? map : Map.of();
    Pose pose = Boolean.TRUE.equals(response.get("isError")) || data.containsKey("error")
        ? Pose.ERROR : pose(card, data);
    metadata.put("f2r/mascot", pose.assets);
    var decorated = new LinkedHashMap<>(response);
    decorated.put("_meta", metadata);
    return decorated;
  }

  private static Pose pose(String card, Map<?, ?> data) {
    return switch (card) {
      case "ledger-summary", "testprep" -> Pose.RESULT;
      case "grading" -> Pose.READ;
      case "ledger-questions" -> data.get("count") instanceof Number n && n.longValue() > 0 ? Pose.INPUT : Pose.RESULT;
      case "exam-assign", "attendance" -> draft(data) ? Pose.INPUT : Pose.IDLE;
      case "student-registration" ->
          draft(data) && "STUDENT_CREATE".equals(data.get("kind")) ? Pose.INPUT : Pose.IDLE;
      case "production" -> productionPose(data);
      case "assignment-status" -> assignmentPose(data);
      default -> Pose.IDLE;
    };
  }

  private static boolean draft(Map<?, ?> data) {
    return "review_required".equalsIgnoreCase(String.valueOf(data.get("status")));
  }

  private static Pose assignmentPose(Map<?, ?> data) {
    if (!(data.get("assignments") instanceof List<?> rows) || rows.isEmpty()) return Pose.IDLE;
    boolean completed = rows.stream().allMatch(row -> row instanceof Map<?, ?> a
        && a.get("targets") instanceof Number targets && targets.intValue() > 0
        && a.get("graded") instanceof Number graded && graded.intValue() == targets.intValue());
    return completed ? Pose.RESULT : Pose.WORK;
  }

  private static Pose productionPose(Map<?, ?> data) {
    if (data.get("open") instanceof List<?> open && !open.isEmpty()) {
      return open.stream().anyMatch(row -> row instanceof Map<?, ?> job
          && "running".equalsIgnoreCase(String.valueOf(job.get("status")))) ? Pose.WORK : Pose.IDLE;
    }
    return data.get("done") instanceof List<?> done && !done.isEmpty() ? Pose.RESULT : Pose.IDLE;
  }

  private enum Pose {
    RESULT("result"), WORK("work"), INPUT("input"), READ("read"), ERROR("error"), IDLE("idle");

    private final Map<String, String> assets;

    Pose(String name) {
      String path = "agents/codi/" + name;
      try {
        assets = Map.of("pose", name, "animated", image(path + "-loop.webp", "webp"),
            "still", image(path + ".webp", "webp"));
      } catch (IOException e) {
        throw new IllegalStateException("Cannot load F2R card mascot: " + name, e);
      }
    }
  }

  private static String image(String path, String format) throws IOException {
    byte[] bytes = new ClassPathResource("static/img/" + path).getContentAsByteArray();
    return "data:image/" + format + ";base64," + Base64.getEncoder().encodeToString(bytes);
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
            .replace("__F2R_LOGO__", image("F2R_logo_pure.png", "png"));
      } catch (IOException | NoSuchAlgorithmException e) {
        throw new IllegalStateException("Cannot load F2R card template", e);
      }
    }

  }
}
