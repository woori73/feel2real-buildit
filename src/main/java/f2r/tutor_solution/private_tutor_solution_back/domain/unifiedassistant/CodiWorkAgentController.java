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
  @org.springframework.beans.factory.annotation.Autowired private f2r.tutor_solution.private_tutor_solution_back.domain.inbox.InboxService inbox;
  @org.springframework.beans.factory.annotation.Autowired private CodiDelegations delegations;
  @org.springframework.beans.factory.annotation.Autowired private CodiProactiveAlerts proactiveAlerts;
  private final CodiAgentConversation conversation;
  private final ImageSanitizer images;
  private final CodiAppAccess access;
  @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins;

  @PostMapping("/delegations")
  public void startDelegation(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody CodiDelegations.Start body,
      HttpServletRequest req,HttpServletResponse res) {
    requireOrigin(req,res);
    long academy = access.requireWorkspace(p);
    if (body == null || body.room() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    if (!conversation.ownsHandoffRoom(p, academy, body.room())) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    delegations.start(p.userId(),academy,body);
  }

  @GetMapping("/delegations/{room}")
  public List<CodiDelegations.Receipt> delegations(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable java.util.UUID room,HttpServletResponse res) {
    res.setHeader("Cache-Control","no-store");
    return delegations.list(p.userId(),access.requireWorkspace(p),room);
  }

  @PostMapping("/delegations/{room}/{id}/notify")
  public boolean notifyDelegation(@AuthenticationPrincipal AuthenticatedPrincipal p,@PathVariable java.util.UUID room,
      @PathVariable java.util.UUID id,HttpServletRequest req,HttpServletResponse res) {
    requireOrigin(req,res);
    return delegations.notifyOnce(p.userId(),access.requireWorkspace(p),room,id);
  }

  @PostMapping("/delegations/{room}/{id}/dismiss")
  public void dismissDelegation(@AuthenticationPrincipal AuthenticatedPrincipal p,@PathVariable java.util.UUID room,
      @PathVariable java.util.UUID id,HttpServletRequest req,HttpServletResponse res) {
    requireOrigin(req,res);
    delegations.dismiss(p.userId(),access.requireWorkspace(p),room,id);
  }

  @PostMapping("/delegations/{room}/{id}/review")
  public Map<String,String> reviewDelegation(@AuthenticationPrincipal AuthenticatedPrincipal p,@PathVariable java.util.UUID room,
      @PathVariable java.util.UUID id,@RequestBody CodiDelegations.Material body,HttpServletRequest req,HttpServletResponse res) {
    requireOrigin(req,res);
    return Map.of("report",delegations.review(p.userId(),access.requireWorkspace(p),room,id,body));
  }

  /** 코디가 먼저 찾은 일(규칙 기반, 모델 호출 없음). 숨긴 카드는 빼고 최대 4개. */
  @GetMapping("/alerts")
  public Map<String, List<CodiProactiveAlerts.Alert>> alerts(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    return Map.of("alerts", proactiveAlerts.read(principal));
  }

  public record AlertHide(String key, String scope) {}

  /** 「다음에」(TODAY)는 오늘만, 「다시 보지 않기」(KIND)는 이 종류를 계속 숨긴다. */
  @PostMapping("/alerts/hide")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void hideAlert(@AuthenticationPrincipal AuthenticatedPrincipal principal, @RequestBody AlertHide body,
      HttpServletRequest request, HttpServletResponse response) {
    requireOrigin(request, response);
    if (body == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    try {
      proactiveAlerts.hide(principal, body.key(), body.scope());
    } catch (IllegalArgumentException invalid) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, invalid.getMessage());
    }
  }

  /** 아침 브리핑: 제목 1줄 + 항목 3~5개. 휴대폰 아침 알림이 기기 일정과 합쳐 보여 준다. */
  @GetMapping("/briefing")
  public CodiProactiveAlerts.Briefing briefing(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    return proactiveAlerts.briefing(principal);
  }

  @PostMapping("/acceptance/conversations")
  public Map<String,java.util.UUID> newAcceptanceConversation(
      @AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request, HttpServletResponse response) {
    requireOrigin(request, response);
    return Map.of("conversationId", conversation.startAcceptance(principal, access.requireAcademy(principal)));
  }

  /** 지난 대화 목록(한국 날짜별). 본인 방만. */
  @GetMapping("/conversations")
  public Map<String, List<CodiConversationDays.Day>> conversations(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    return Map.of("days", conversation.days(principal, access.requireWorkspace(principal)));
  }

  /** 그날 대화 글만 지운다. 승인된 기록·기억 카드는 남는다. */
  @DeleteMapping("/conversations/{day}")
  public Map<String, Integer> deleteConversation(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable String day, HttpServletRequest request, HttpServletResponse response) {
    requireOrigin(request, response);
    java.time.LocalDate date;
    try {
      date = java.time.LocalDate.parse(day);
    } catch (java.time.format.DateTimeParseException invalid) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "날짜를 확인해 주세요.");
    }
    return Map.of("deleted", conversation.deleteTurns(principal, access.requireWorkspace(principal), date));
  }

  /** 내 대화 글을 모두 지운다. 승인된 기록·기억 카드는 남는다. */
  @DeleteMapping("/conversations")
  public Map<String, Integer> deleteConversations(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      HttpServletRequest request, HttpServletResponse response) {
    requireOrigin(request, response);
    return Map.of("deleted", conversation.deleteTurns(principal, access.requireWorkspace(principal), null));
  }

  @PostMapping(value = "/conversation", consumes = MediaType.APPLICATION_JSON_VALUE)
  public CodiWorkAgent.Answer send(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestBody CodiWorkAgent.Request body, HttpServletRequest request, HttpServletResponse response) {
    requireOrigin(request, response);
    long academy = access.requireWorkspace(principal);
    checkReferences(principal, body, List.of());
    return conversation.send(principal, academy, body, null);
  }

  @PostMapping(value = "/conversation", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public CodiWorkAgent.Answer grade(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestPart("request") CodiWorkAgent.Request body,
      @RequestPart("photos") List<MultipartFile> photos,
      HttpServletRequest request, HttpServletResponse response) {
    requireOrigin(request, response);
    long academy = access.requireWorkspace(principal);
    CodiChatPrivacy.rejectMobileNumber(body.message());
    checkReferences(principal, body, photos);
    var attachments = CodiGradingPhotos.read(images, photos);
    return conversation.send(principal, academy, body, attachments);
  }

  @PostMapping(value = "/conversation", params = "stream", consumes = MediaType.APPLICATION_JSON_VALUE)
  public void stream(@AuthenticationPrincipal AuthenticatedPrincipal principal, @RequestBody CodiWorkAgent.Request body,
      HttpServletRequest request, HttpServletResponse response) throws java.io.IOException {
    requireOrigin(request, response);
    long academy = access.requireWorkspace(principal);
    checkReferences(principal, body, List.of());
    stream(principal, academy, body, null, response);
  }

  @PostMapping(value = "/conversation", params = "stream", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public void streamPhoto(@AuthenticationPrincipal AuthenticatedPrincipal principal, @RequestPart("request") CodiWorkAgent.Request body,
      @RequestPart("photos") List<MultipartFile> photos, HttpServletRequest request, HttpServletResponse response)
      throws java.io.IOException {
    requireOrigin(request, response);
    long academy = access.requireWorkspace(principal);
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
      var answer = conversation.send(principal, academy, body, photos, new CodiToolActivity(
              text -> { writer.println(JSON.writeValueAsString(Map.of("text", text))); writer.flush(); },
              step -> { writer.println(JSON.writeValueAsString(Map.of("tool", step))); writer.flush(); }));
      writer.println(JSON.writeValueAsString(Map.of("answer", answer)));
    } catch (RuntimeException failure) {
      if (!response.isCommitted()) {
        response.resetBuffer();
        response.setContentType("application/json");
        throw failure;
      }
      // 사용 한도 소진은 이미 글이 흐른 뒤에도 같은 안내를 보인다.
      writer.println(JSON.writeValueAsString(Map.of("error",
          CodiQuota.isExhausted(failure) ? CodiQuota.MESSAGE : "답변을 완료하지 못했습니다.")));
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

  private void requireOrigin(HttpServletRequest request, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    if (!origins.contains(request.getHeader("Origin") == null ? "" : request.getHeader("Origin"))) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
    }
  }
}
