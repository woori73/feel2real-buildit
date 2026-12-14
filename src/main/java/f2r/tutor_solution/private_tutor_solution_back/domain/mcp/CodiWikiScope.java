package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.problemgenerator.service.WikiIdentitySigner;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import org.jsoup.Jsoup;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
class CodiWikiScope {
  private static final List<String> FIELDS = List.of("school","grade","year","semester","exam","subject");
  private final WikiIdentitySigner signer;
  private final ObjectMapper json;
  private final String base;
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();

  CodiWikiScope(WikiIdentitySigner signer, ObjectMapper json,
      @Value("${app.wiki.base-url:http://127.0.0.1:8000}") String base) {
    this.signer = signer;
    this.json = json;
    this.base = base;
  }

  Object read(AuthenticatedPrincipal owner, JsonNode args) throws Exception {
    var query = new StringJoiner("&");
    for (String field : FIELDS) {
      String value = args.path(field).asText(field.equals("subject") ? "영어" : "").strip();
      if (value.isEmpty() || value.length() > 100) throw McpOAuth.error(400, "invalid_exam_context");
      query.add(field + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20"));
    }
    String target = "/api/workspaces/final/context?" + query;
    var request = HttpRequest.newBuilder(URI.create(base + target)).timeout(Duration.ofSeconds(15)).GET();
    signer.sign(request, owner);
    signer.signReadOnly(request, owner, target);
    var response = http.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
    try (var stream = response.body()) {
      if (response.statusCode() != 200) throw McpOAuth.error(502, "wiki_context_unavailable");
      byte[] bytes = stream.readNBytes(4 * 1024 * 1024 + 1);
      if (bytes.length > 4 * 1024 * 1024) throw McpOAuth.error(422, "wiki_context_too_large");
      return evidence(json.readTree(bytes), "/problem-generator/wiki" + target);
    }
  }

  JsonNode rpc(McpOAuth.Identity identity, String phase, String tool, JsonNode args) throws Exception {
    if (!identity.scopes().contains("wiki:read")
        || !Set.of("ADMIN", "TUTOR").contains(identity.principal().role()))
      throw McpOAuth.error(403, "wiki_consent_required");
    byte[] bytes = json.writeValueAsBytes(Map.of("phase", phase, "tool", tool, "arguments", args));
    var request = HttpRequest.newBuilder(URI.create(base + "/api/codi/mcp"))
        .timeout(Duration.ofSeconds(30)).header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofByteArray(bytes));
    signer.signCodiRpc(request, identity.principal(), bytes);
    var response = http.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
    try (var stream = response.body()) {
      if (response.statusCode() == 409) throw McpOAuth.error(409, "wiki_workspace_not_provisioned");
      if (response.statusCode() != 200) throw McpOAuth.error(502, "wiki_connection_unavailable");
      byte[] result = stream.readNBytes(32 * 1024 * 1024 + 1);
      if (result.length > 32 * 1024 * 1024) throw McpOAuth.error(422, "wiki_response_too_large");
      return json.readTree(result);
    }
  }

  static Object evidence(JsonNode context, String source) {
    var materials = new ArrayList<Map<String,String>>();
    for (var item : context.path("school_prints")) {
      if (item.hasNonNull("student_id")) continue;
      String text = Jsoup.parse(item.path("html_text").asText("")).text();
      materials.add(Map.of("title", McpRedaction.text(item.path("title").asText("")),
          "excerpt", McpRedaction.text(text.substring(0, Math.min(1200, text.length())))));
      if (materials.size() == 20) break;
    }
    return Map.of("source", source, "schoolMaterials", materials, "exam", context.path("exam_context"));
  }
}
