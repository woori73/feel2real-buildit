package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.image.ImageSanitizer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/dashboard/codi-agent")
@PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
@RequiredArgsConstructor
public class CodiWorkAgentController {
  @org.springframework.beans.factory.annotation.Autowired(required=false) private CodiAgentConversation pilot;
  @org.springframework.beans.factory.annotation.Autowired private f2r.tutor_solution.private_tutor_solution_back.domain.inbox.InboxService inbox;
  @org.springframework.beans.factory.annotation.Autowired private CodiDelegations delegations;
  private final CodiWorkAgent agent;
  private final ImageSanitizer images;
  private final CodiAppAccess access;
  @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins;

  @PostMapping("/delegations")
  public void startDelegation(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody CodiDelegations.Start body,
      HttpServletRequest req,HttpServletResponse res) {
    requireOrigin(req,res);
    long academy = workspace(p);
    if (body == null || body.room() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    boolean owned = pilot != null ? pilot.ownsHandoffRoom(p,academy,body.room()) :
        agent.resume(p,academy).stream().anyMatch(r -> r.conversationId().equals(body.room()));
    if (!owned) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    delegations.start(p.userId(),academy,body);
  }

  @PostMapping("/delegations/consent")
  public List<String> approveDelegation(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestBody CodiDelegations.Consent body, HttpServletRequest req, HttpServletResponse res) {
    requireOrigin(req, res);
    long academy = workspace(p);
    if (body == null || body.room() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    boolean owned = pilot != null ? pilot.ownsHandoffRoom(p, academy, body.room())
        : agent.resume(p, academy).stream().anyMatch(r -> r.conversationId().equals(body.room()));
    if (!owned) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return delegations.approve(p.userId(), academy, body);
  }

  @GetMapping("/delegations/{room}/history")
  public List<CodiDelegations.Receipt> delegationHistory(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable java.util.UUID room, HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    return delegations.history(p.userId(), workspace(p), room);
  }

  @GetMapping("/delegations/{room}")
  public List<CodiDelegations.Receipt> delegations(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable java.util.UUID room,HttpServletResponse res) {
    res.setHeader("Cache-Control","no-store");
    return delegations.list(p.userId(),workspace(p),room);
  }

  @PostMapping("/delegations/{room}/{id}/notify")
  public boolean notifyDelegation(@AuthenticationPrincipal AuthenticatedPrincipal p,@PathVariable java.util.UUID room,
      @PathVariable java.util.UUID id,HttpServletRequest req,HttpServletResponse res) {
    requireOrigin(req,res);
    return delegations.notifyOnce(p.userId(),workspace(p),room,id);
  }

  @PostMapping("/delegations/{room}/{id}/dismiss")
  public void dismissDelegation(@AuthenticationPrincipal AuthenticatedPrincipal p,@PathVariable java.util.UUID room,
      @PathVariable java.util.UUID id,HttpServletRequest req,HttpServletResponse res) {
    requireOrigin(req,res);
    delegations.dismiss(p.userId(),workspace(p),room,id);
  }

  @PostMapping("/delegations/{room}/{id}/review")
  public Map<String,String> reviewDelegation(@AuthenticationPrincipal AuthenticatedPrincipal p,@PathVariable java.util.UUID room,
      @PathVariable java.util.UUID id,@RequestBody CodiDelegations.Material body,HttpServletRequest req,HttpServletResponse res) {
    requireOrigin(req,res);
    return Map.of("report",delegations.review(p.userId(),workspace(p),room,id,body));
  }

  @PostMapping("/acceptance/conversations")
  public Map<String,java.util.UUID> newAcceptanceConversation(
      @AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request, HttpServletResponse response) {
    requireOrigin(request, response);
    if (pilot == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return Map.of("conversationId", pilot.startAcceptance(principal, access.requireAcademy(principal)));
  }

  @PostMapping(value = "/conversation", consumes = MediaType.APPLICATION_JSON_VALUE)
  public CodiWorkAgent.Answer send(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody CodiWorkAgent.Request body, HttpServletRequest request, HttpServletResponse response) {
    requireOrigin(request, response);
    long academy = workspace(principal);
    checkReferences(principal, body, List.of());
    return pilot == null ? agent.sendInAcademy(principal, academy, body, null) : pilot.send(principal, academy, body, null);
  }

  @PostMapping(value = "/conversation", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public CodiWorkAgent.Answer grade(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestPart("request") CodiWorkAgent.Request body,
      @RequestPart("photos") List<MultipartFile> photos,
      HttpServletRequest request, HttpServletResponse response) {
    requireOrigin(request, response);
    long academy = workspace(principal);
    CodiChatPrivacy.rejectMobileNumber(body.message());
    checkReferences(principal, body, photos);
    var attachments = CodiGradingPhotos.read(images, photos);
    return pilot == null ? agent.sendInAcademy(principal, academy, body, attachments) : pilot.send(principal, academy, body, attachments);
  }

  @PostMapping(value = "/conversation", params = "stream", consumes = MediaType.APPLICATION_JSON_VALUE)
  public void stream(@AuthenticationPrincipal AuthenticatedPrincipal principal, @RequestBody CodiWorkAgent.Request body,
      HttpServletRequest request, HttpServletResponse response) throws java.io.IOException {
    requireOrigin(request, response);
    long academy = workspace(principal);
    checkReferences(principal, body, List.of());
    stream(principal, academy, body, null, response);
  }

  @PostMapping(value = "/conversation", params = "stream", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public void streamPhoto(@AuthenticationPrincipal AuthenticatedPrincipal principal, @RequestPart("request") CodiWorkAgent.Request body,
      @RequestPart("photos") List<MultipartFile> photos, HttpServletRequest request, HttpServletResponse response)
      throws java.io.IOException {
    requireOrigin(request, response);
    long academy = workspace(principal);
    CodiChatPrivacy.rejectMobileNumber(body.message());
    checkReferences(principal, body, photos);
    stream(principal, academy, body, CodiGradingPhotos.read(images, photos), response);
  }

  private void checkReferences(AuthenticatedPrincipal owner, CodiWorkAgent.Request request, List<MultipartFile> files) {
    if (request == null || request.attachmentSources().isEmpty()) return;
    var refs = request.attachmentSources();
    if (refs.size() > CodiGradingPhotos.MAX_PHOTOS || refs.size() != files.stream().filter(f -> !f.isEmpty()).count())
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "첨부 목록을 확인해 주세요.");
    refs.stream().filter(java.util.Objects::nonNull).distinct().forEach(id -> inbox.requireGradingReference(owner, id.toString()));
  }

  private static final tools.jackson.databind.ObjectMapper JSON = tools.jackson.databind.json.JsonMapper.builder().build();

  private void stream(AuthenticatedPrincipal principal, long academy, CodiWorkAgent.Request body,
      CodiGradingPhotos photos, HttpServletResponse response) throws java.io.IOException {
    response.setHeader("X-Accel-Buffering", "no");
    response.setCharacterEncoding("UTF-8");
    response.setContentType("application/x-ndjson");
    var writer = new java.io.PrintWriter(response.getOutputStream(), false, java.nio.charset.StandardCharsets.UTF_8);
    try {
      var answer = pilot == null ? agent.sendInAcademy(principal, academy, body, photos)
          : pilot.send(principal, academy, body, photos, new CodiToolActivity(
              text -> { writer.println(JSON.writeValueAsString(Map.of("text", text))); writer.flush(); },
              step -> { writer.println(JSON.writeValueAsString(Map.of("tool", step))); writer.flush(); }));
      writer.println(JSON.writeValueAsString(Map.of("answer", answer)));
    } catch (RuntimeException failure) {
      if (!response.isCommitted()) {
        response.resetBuffer();
        response.setContentType("application/json");
        throw failure;
      }
      writer.println(JSON.writeValueAsString(Map.of("error", "답변을 완료하지 못했습니다.")));
    }
    writer.flush();
  }

  @ExceptionHandler(CodiMessages.ModelFailure.class)
  @ResponseStatus(HttpStatus.BAD_GATEWAY)
  public Map<String, String> modelFailure(CodiMessages.ModelFailure failure) {
    return Map.of("code",failure.code,"message","코디 답변을 완료하지 못했습니다.");
  }

  @ExceptionHandler(CodiAppAccess.NotReady.class)
  @ResponseStatus(HttpStatus.FORBIDDEN)
  public Map<String, String> preparing() {
    return Map.of("code", "CODI_APP_NOT_READY", "message", CodiAppAccess.PREPARING);
  }

  /** 대화는 업무 공간이 없어도(개인 비서) 연다. 예전 엔진은 학원 전용이라 그때는 학원만. */
  private long workspace(AuthenticatedPrincipal principal) {
    long id = access.requireWorkspace(principal);
    if (pilot == null && id == CodiAppAccess.PERSONAL) throw new CodiAppAccess.NotReady();
    return id;
  }

  private void requireOrigin(HttpServletRequest request, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    if (!origins.contains(request.getHeader("Origin") == null ? "" : request.getHeader("Origin"))) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
    }
  }
}
