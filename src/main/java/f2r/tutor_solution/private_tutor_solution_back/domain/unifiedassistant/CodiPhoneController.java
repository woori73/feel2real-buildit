package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@RestController
final class CodiPhoneController {
  private final CodiPhoneDevice device;
  private final CodiPhoneSession sessions;
  private final CodiAppAccess access;
  private final JsonMapper json;
  private final CodiAssistantNotices notices;

  CodiPhoneController(
      CodiPhoneDevice device,
      CodiPhoneSession sessions,
      CodiAppAccess access,
      JsonMapper json,
      CodiAssistantNotices notices) {
    this.device = device;
    this.sessions = sessions;
    this.access = access;
    this.json = json;
    this.notices = notices;
  }

  @PostMapping(value = "/api/dashboard/codi-agent/phone", consumes = "application/json")
  Object run(
      @AuthenticationPrincipal AuthenticatedPrincipal owner,
      @RequestHeader("X-Codi-Signature") String signature,
      @RequestHeader("X-Codi-Nonce") UUID nonce,
      @RequestHeader("X-Codi-Time") long timestamp,
      @RequestBody String body) {
    if (body.length() > 360000) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
    device.verify(owner, signature, nonce, timestamp, body);
    JsonNode data;
    try {
      data = json.readTree(body);
    } catch (RuntimeException invalid) {
      throw bad();
    }
    return switch (data.path("op").asText("")) {
      case "probe" -> {
        access.requireAcademy(owner);
        yield Map.of("enabled", true);
      }
      case "start" -> {
        access.requireAcademy(owner);
        yield Map.of("run", sessions.start(owner.userId(), data.path("goal").asText("")));
      }
      case "step" -> {
        var observation = data.path("observation");
        if (!observation.isObject()
            || observation.toString().length() > 24000
            || !data.path("sequence").isInt()) throw bad();
        String jpeg = data.path("jpeg").asText(null);
        if (jpeg != null
            && (!(Set.of("네이버 지도", "유튜브").contains(observation.path("app").asText("")))
                || !jpeg.startsWith("/9j/")
                || jpeg.length() > 330000)) throw bad();
        yield sessions.step(
            owner.userId(),
            runId(data),
            data.path("sequence").intValue(),
            observation.toString(),
            jpeg);
      }
      case "compare" -> {
        access.requireAcademy(owner);
        var answers = CodiChiefCompare.answers(data.path("answers"));
        var report = sessions.compare(owner.userId(), runId(data), answers);
        yield Map.of(
            "report",
            report.text(),
            "usage",
            Map.of("input", report.input(), "output", report.output()));
      }
      case "notice" -> {
        access.requireAcademy(owner);
        var post =
            notices.post(
                owner,
                data.path("app").asText(""),
                data.path("title").asText(""),
                data.path("text").asText(""),
                data.path("key").asText(""));
        yield Map.of("postId", post.postId());
      }
      case "stop" -> {
        sessions.stop(owner.userId(), runId(data));
        yield Map.of("stopped", true);
      }
      default -> throw bad();
    };
  }

  private static UUID runId(JsonNode data) {
    try {
      return UUID.fromString(data.path("run").asText(""));
    } catch (IllegalArgumentException invalid) {
      throw bad();
    }
  }

  private static ResponseStatusException bad() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST);
  }
}
