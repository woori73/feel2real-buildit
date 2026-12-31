package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import jakarta.servlet.http.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class McpController {
  private final McpOAuth oauth;
  private final McpGateway gateway;
  private final McpRateLimit rate;
  private final ObjectMapper json;
  private final McpConcurrency concurrency;
  @org.springframework.beans.factory.annotation.Autowired private CodiAgentMcp codi;
  @org.springframework.beans.factory.annotation.Autowired(required = false) private McpWorkerJobTokens jobTokens;
  @org.springframework.beans.factory.annotation.Autowired
  private f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiWorkReads codiPrivacy;
  static final String SERVER_NAME = "F2R 코디";
  static final String JIPIJIGI_NAME = "F2R 지피지기";
  static final String PC_NAME = "F2R PC 코디";
  private static final List<String> VERSIONS = List.of("2025-03-26", "2025-06-18", "2025-11-25");

  @PostMapping(
      value = {"/mcp", "/mcp/wiki", McpOAuth.JIPIJIGI_PATH, McpOAuth.PC_PATH},
      consumes = MediaType.APPLICATION_JSON_VALUE,
      produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<?> rpc(@RequestBody JsonNode request, HttpServletRequest http) {
    boolean wiki = http.getRequestURI().equals(http.getContextPath() + "/mcp/wiki");
    boolean jipijigi = http.getRequestURI().equals(http.getContextPath() + McpOAuth.JIPIJIGI_PATH);
    boolean pc = http.getRequestURI().equals(http.getContextPath() + McpOAuth.PC_PATH);
    CodiAgentMcp.Turn turn;
    McpOAuth.Identity identity;
    try {
      String bearer = http.getHeader("Authorization");
      var caller = McpRequestIdentity.resolve(oauth, codi, bearer, "controller");
      turn = caller.turn();
      identity = caller.identity();
      if (wiki && turn == null) throw McpOAuth.error(403, "codi_session_required");
      if (jipijigi) identity = jipijigiIdentity(identity);
      if (pc && !McpGateway.trainingAllowed(identity)) throw McpOAuth.error(403, "admin_only");
      rate.check("user:" + identity.principal().userId(), McpRateLimit.PER_USER);
    } catch (org.springframework.web.server.ResponseStatusException e) {
      oauth.audit(null, "authentication", null, "DENY", 0);
      if (e.getStatusCode().value() == 429)
        return ResponseEntity.status(429)
            .header("Retry-After", "60")
            .body(Map.of("error", e.getReason()));
      return ResponseEntity.status(e.getStatusCode())
          .header(
              "WWW-Authenticate",
              "Bearer resource_metadata=\""
                  + oauth.resourceMetadata(http.getRequestURI())
                  + "\", error=\"invalid_token\"")
          .body(Map.of("error", e.getReason()));
    }
    if (!concurrency.tryAcquire())
      return ResponseEntity.status(429)
          .header("Retry-After", "1")
          .body(Map.of("error", "server_concurrency_limit"));
    try {
      JsonNode id = request.get("id");
      if (!request.isObject()
          || !"2.0".equals(request.path("jsonrpc").asText())
          || !request.path("method").isTextual()
          || (id != null && !id.isTextual() && !id.isNumber()))
        return ResponseEntity.ok(error(id, -32600, "Invalid Request"));
      String method = request.get("method").asText();
      String protocol = http.getHeader("MCP-Protocol-Version");
      if (protocol != null && !VERSIONS.contains(protocol))
        return ResponseEntity.badRequest().body(unsupportedVersion(id, protocol));
      if (id == null) {
        if (method.equals("notifications/initialized") || method.equals("notifications/cancelled"))
          return ResponseEntity.accepted().build();
        return ResponseEntity.badRequest().body(Map.of("error", "invalid_notification"));
      }
      Object result;
      switch (method) {
        case "initialize":
          String requested = request.path("params").path("protocolVersion").asText("2025-06-18");
          result =
              Map.of(
                  "protocolVersion",
                  VERSIONS.contains(requested) ? requested : "2025-11-25",
                  "capabilities",
                  Map.of("tools", Map.of("listChanged", false), "resources", Map.of()),
                  "serverInfo",
                  Map.of("name", wiki ? "BuildIt Wiki" : jipijigi ? JIPIJIGI_NAME : pc ? PC_NAME : SERVER_NAME, "title", wiki ? "내신 Wiki" : jipijigi ? JIPIJIGI_NAME : pc ? PC_NAME : SERVER_NAME, "version", wiki ? "1.2.0" : "1.1.0"),
                  "instructions",
                  wiki ? McpServerGuide.WIKI : pc ? McpServerGuide.PC
                      : jipijigi || !"ADMIN".equals(identity.principal().role()) && McpNewstartTools.newstartOnly(identity.scopes())
                          ? McpServerGuide.JIPIJIGI : McpServerGuide.F2R);
          break;
        case "ping":
          result = Map.of();
          break;
        case "tools/list":
          try {
            result = Map.of("tools", wiki ? codi.wikiTools(identity)
                : jipijigi ? codi.tools(turn, identity).stream().filter(t -> jipijigiTool((String) t.get("name"))).toList()
                : pc ? codi.tools(turn, identity).stream().filter(t -> McpPcTool.NAME.equals(t.get("name"))).toList()
                : codi.tools(turn, identity));
          } catch (Exception e) {
            String message = e instanceof org.springframework.web.server.ResponseStatusException r
                ? r.getReason() : "내신 Wiki 연결을 확인해 주세요.";
            return ResponseEntity.ok(error(id, -32000, message));
          }
          break;
        case "resources/list":
          // The UI resource is discovered through the ledger tool's metadata.
          result = Map.of("resources", List.of());
          break;
        case "resources/read":
          String uri = request.path("params").path("uri").asText();
          var resource = McpCodiApps.resource(uri);
          if (resource == null) return ResponseEntity.ok(error(id, -32002, "Resource not found"));
          result = resource;
          break;
        case "tools/call":
          String name = request.path("params").path("name").asText("");
          JsonNode args = request.path("params").path("arguments");
          if (args.isMissingNode()) args = json.createObjectNode();
          if (!args.isObject())
            return ResponseEntity.ok(error(id, -32602, "arguments must be an object"));
          long start = System.nanoTime();
          String endpoint = args.path("endpointId").asText("");
          if (name.length() > 80 || endpoint.length() > 150)
            return ResponseEntity.ok(error(id, -32602, "arguments too long"));
          Map<String, Object> toolResult;
          Object value = null;
          if (jipijigi && !jipijigiTool(name) || pc && !McpPcTool.NAME.equals(name)) {
            oauth.audit(identity, name, endpoint, "DENY", 0);
            result = Map.of("content", List.of(Map.of("type", "text", "text", "tool_not_granted")), "isError", true);
            break;
          }
          if (!workerJobAllowed(identity, args)) {
            // 작업 열쇠는 자기 작업과 같은 학원의 작업만 다룬다(도구는 원장 연결과 같다).
            oauth.audit(identity, name, endpoint, "DENY", 0);
            result = Map.of("content", List.of(Map.of("type", "text", "text", "worker_job_other_academy")), "isError", true);
            break;
          }
          try {
            if (wiki) {
              var wikiResult = codi.wikiCall(turn, identity, name, args);
              oauth.audit(identity, name, "", wikiResult.path("isError").asBoolean() ? "DENY" : "ALLOW",
                  (System.nanoTime() - start) / 1000000);
              result = wikiResult;
              break;
            }
            var reply = turn == null ? null : codi.callForModel(turn, name, args);
            if (turn != null) value = reply.value();
            else if (CodiAgentMcp.ownerDraftTool(name)) value = codi.connectorDraft(identity, name, args);
            else {
              // 외부 연결: 대화에서 받은 동의(f2r_confirm)로 끝낸다. 기록되면 원장 코디 화면에 알림과 취소 카드를 올린다.
              args = McpGateway.connectorNumbers(gateway.tools(), name, args);
              value = gateway.execute(identity, name, args);
              if (codi != null) codi.connectorObserve(identity, name, value);
            }
            oauth.audit(identity, name, endpoint, "ALLOW", (System.nanoTime() - start) / 1000000);
            var card = value instanceof McpCodiApps.Result app ? app : null;
            if (card != null) value = card.text();
            if (turn != null && !(value instanceof McpGateway.MultiImageBlocks) && !(value instanceof McpGateway.ImageBlocks))
              value = gateway.redact(json.valueToTree(value), turn.personal()
                  ? McpRedaction::text : codiPrivacy.providerPrivacy(identity.principal()));
            toolResult = new LinkedHashMap<>();
            toolResult.put("content",
                    value instanceof McpGateway.MultiImageBlocks multi
                        ? multiImageContent(multi)
                        : value instanceof McpGateway.ImageBlocks image
                        ? List.of(
                            Map.of("type", "text", "text", json.writeValueAsString(value)),
                            Map.of(
                                "type",
                                "image",
                                "mimeType",
                                "image/jpeg",
                                "data",
                                java.util.Base64.getEncoder().encodeToString(image.image())))
                        : List.of(Map.of("type", "text", "text", json.writeValueAsString(value))));
            String notice = oauth.renewalNotice(identity.grantId());
            if (notice != null) {
              var content = new ArrayList<Object>((List<?>) toolResult.get("content"));
              content.add(Map.of("type", "text", "text", notice));
              toolResult.put("content", content);
            }
            toolResult.put("isError", false);
            if (card != null) toolResult.put("_meta", Map.of("f2r/card", card.card()));
          } catch (f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordStudentIdentity.AmbiguousStudent e) {
            oauth.audit(identity, name, endpoint, "DENY", (System.nanoTime() - start) / 1000000);
            var details = e.details();
            toolResult = Map.of("isError", true, "structuredContent", details,
                "content", List.of(Map.of("type", "text", "text", json.writeValueAsString(details))));
          } catch (Exception e) {
            oauth.audit(identity, name, endpoint, "DENY", (System.nanoTime() - start) / 1000000);
            if (!(e instanceof org.springframework.web.server.ResponseStatusException))
              log.warn("MCP tool failed tool={} type={}", name, e.getClass().getName(), e);
            else if (turn != null)
              log.warn("Codi MCP tool denied tool={} status={} reason={}", name,
                  ((org.springframework.web.server.ResponseStatusException) e).getStatusCode().value(),
                  deniedCode(((org.springframework.web.server.ResponseStatusException) e).getReason()));
            String message = McpToolErrors.message(e);
            toolResult = Map.of(
                "content", List.of(Map.of("type", "text", "text", message)), "isError", true);
          }
          result = McpCodiApps.withMascot(name, value, toolResult);
          break;
        default:
          return ResponseEntity.ok(error(id, -32601, "Method not found"));
      }
      return ResponseEntity.ok()
          .cacheControl(CacheControl.noStore())
          .body(Map.of("jsonrpc", "2.0", "id", id, "result", result));
    } finally {
      concurrency.release();
    }
  }

  /** 지피지기 전용 주소에서 쓰는 도구: 찾기·읽기와, 회원이 동의한 코디 손(범위 검사는 도구 쪽). */
  static boolean jipijigiTool(String name) {
    return McpNewstartTools.TOOLS.contains(name) || CodiAgentMcp.EXT_PHONE_STEP.equals(name);
  }

  /** 지피지기 전용 주소로 부르면, 넓은 범위의 연결이라도 지피지기 범위로 줄여 쓴다. */
  static McpOAuth.Identity jipijigiIdentity(McpOAuth.Identity identity) {
    if (!identity.scopes().contains(McpNewstartTools.SCOPE)) throw McpOAuth.error(403, "newstart_scope_required");
    return new McpOAuth.Identity(identity.grantId(), identity.principal(),
        java.util.Set.copyOf(McpOAuthController.memberScopes(List.copyOf(identity.scopes()))));
  }

  /** 작업 열쇠 연결이 jobId를 넘기면 그 작업이 열쇠의 작업과 같은 학원이어야 한다. 다른 연결은 그대로. */
  boolean workerJobAllowed(McpOAuth.Identity identity, JsonNode args) {
    if (!McpWorkerJobTokens.isWorkerGrant(identity.grantId()) || !args.path("jobId").isTextual()) return true;
    return jobTokens != null && jobTokens.allowsJob(identity.grantId(), args.path("jobId").asText());
  }

  // MCP 2026-07-28, UnsupportedProtocolVersionError. Legacy clients can retry initialize.
  static Map<String, Object> unsupportedVersion(JsonNode id, String requested) {
    var body = new LinkedHashMap<String, Object>();
    body.put("jsonrpc", "2.0");
    body.put("id", id);
    body.put("error", Map.of("code", -32022, "message", "Unsupported protocol version",
        "data", Map.of("requested", requested, "supported", VERSIONS)));
    return body;
  }

  private Map<String, Object> error(JsonNode id, int code, String message) {
    var result = new LinkedHashMap<String, Object>();
    result.put("jsonrpc", "2.0");
    result.put("id", id);
    result.put("error", Map.of("code", code, "message", message));
    return result;
  }

  @RequestMapping(
      value = {"/mcp", "/mcp/wiki", McpOAuth.JIPIJIGI_PATH, McpOAuth.PC_PATH},
      method = {RequestMethod.GET, RequestMethod.DELETE, RequestMethod.PUT, RequestMethod.PATCH})
  public ResponseEntity<?> unsupported() {
    // 본문 없이 돌려준다. SSE Accept(text/event-stream) 요청에 JSON 본문을 쓰면 406이 되어 클라이언트가 오판한다.
    return ResponseEntity.status(405).header("Allow", "POST, OPTIONS").build();
  }

  /** 텍스트(메타데이터) 1개 + JPEG 이미지 여러 개. */
  private List<Map<String, Object>> multiImageContent(McpGateway.MultiImageBlocks multi) throws Exception {
    List<Map<String, Object>> out = new java.util.ArrayList<>();
    out.add(Map.of("type", "text", "text", json.writeValueAsString(multi)));
    for (byte[] img : multi.images()) {
      out.add(Map.of("type", "image", "mimeType", "image/jpeg", "data", java.util.Base64.getEncoder().encodeToString(img)));
    }
    return out;
  }

  /** 거절 사유가 고정 코드(tool_not_granted 등)일 때만 그대로, 문장이면 "message"로 남긴다. */
  static String deniedCode(String reason) {
    return reason != null && reason.matches("[a-z0-9_]{1,60}") ? reason : "message";
  }
}
