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
@PreAuthorize("hasAnyRole('ADMIN','TUTOR') or @codiMemberGate.allows(principal)")
@RequiredArgsConstructor
public class CodiWorkAgentController {
  @org.springframework.beans.factory.annotation.Autowired private f2r.tutor_solution.private_tutor_solution_back.domain.inbox.InboxService inbox;
  @org.springframework.beans.factory.annotation.Autowired private CodiDelegations delegations;
  @org.springframework.beans.factory.annotation.Autowired private CodiProactiveAlerts proactiveAlerts;
  @org.springframework.beans.factory.annotation.Autowired private CodiTurnJobs jobs = new CodiTurnJobs();
  @org.springframework.beans.factory.annotation.Autowired(required = false)
  private f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordStatementFiles statementFiles;
  @org.springframework.beans.factory.annotation.Autowired(required = false)
  private f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner phone;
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

  /**
   * 코디 손 첫 화면용(2026-12-19): 지금 대화에서 아직 누르지 않은 승인 카드 수. 대화창이 숨어 있어도 원장이 카드가 온 것을 알게 한다.
   */
  @GetMapping("/pending-cards")
  public Map<String, Integer> pendingCards(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    return Map.of("count", conversation.pendingCards(principal, access.requireWorkspace(principal)).size());
  }

  /** 코디가 먼저 찾은 일(규칙 기반, 모델 호출 없음). 숨긴 카드는 빼고 최대 4개. */
  @GetMapping("/alerts")
  public Map<String, List<CodiProactiveAlerts.Alert>> alerts(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    return Map.of("alerts", proactiveAlerts.read(principal));
  }

  public record AlertHide(String key, String scope) {}

  /** 「다음에」(TODAY)는 오늘만, 「다시 보지 않기」(KIND)는 이 종류를, 「이번 건만 넘기기」(ITEM)는 그 키 하나를 계속 숨긴다. */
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

  /** 지난 대화 목록(대화마다 한국 날짜별). 본인 방만. */
  @GetMapping("/conversations")
  public Map<String, List<CodiConversationDays.Day>> conversations(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    return Map.of("days", conversation.days(principal, access.requireWorkspace(principal)));
  }

  /** 그날 대화 글만 지운다(conversation이 있으면 그 대화의 그날 글만). 승인된 기록·기억 카드는 남는다. */
  @DeleteMapping("/conversations/{day}")
  public Map<String, Integer> deleteConversation(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable String day, @RequestParam(name = "conversation", required = false) java.util.UUID chat,
      HttpServletRequest request, HttpServletResponse response) {
    requireOrigin(request, response);
    java.time.LocalDate date;
    try {
      date = java.time.LocalDate.parse(day);
    } catch (java.time.format.DateTimeParseException invalid) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "날짜를 확인해 주세요.");
    }
    return Map.of("deleted", conversation.deleteTurns(principal, access.requireWorkspace(principal), date, chat));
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
    return job(principal, academy, body, null).await();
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
    var attachments = attachments(principal, body, photos);
    return job(principal, academy, body, attachments).await();
  }

  /**
   * 다시 붙기: 화면이 다른 앱에서 돌아오거나 연결이 끊긴 뒤, 보낸 턴(requestId)의 상태만 읽는다. 다시 보내지 않는다.
   * 이 서버가 돌리는 중이면 RUNNING과 지금까지의 글·단계, 끝났으면 DONE과 답, 실패면 FAILED와 안내 한 줄.
   * 서버 메모리에 없으면 대화에 저장된 답(DONE) → 방이 아직 일하는 중(RUNNING) → 모름(404) 순으로 확인한다.
   */
  @GetMapping("/conversation/turns/{requestId}")
  public Map<String, Object> turn(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable java.util.UUID requestId, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    long academy = access.requireWorkspace(principal);
    var job = jobs.find(new CodiTurnJobs.Key(principal.userId(), academy, requestId));
    if (job != null) {
      var now = job.snapshot();
      if (now.state() == CodiTurnJobs.State.FAILED) {
        // 이 실행은 실패했어도 같은 턴의 답이 대화에 저장됐으면(다른 실행·다른 서버가 끝냄) 그 답이 사실이다.
        var saved = conversation.savedAnswer(principal, academy, requestId);
        if (saved != null) return Map.of("state", CodiTurnJobs.State.DONE.name(), "answer", saved);
        // 방을 다른 실행이 쥐고 있어 이 실행만 시작하지 못했다(같은 턴이 아직 도는 중) → 실패가 아니라 일하는 중.
        if (busy(now.failure()) && conversation.working(principal, academy))
          return Map.of("state", CodiTurnJobs.State.RUNNING.name(), "text", now.text(), "tools", now.tools());
      }
      var body = new java.util.LinkedHashMap<String, Object>();
      body.put("state", now.state().name());
      body.put("elapsedSeconds", now.elapsedSeconds());
      body.put("text", now.text());
      body.put("tools", now.tools());
      if (now.answer() != null) body.put("answer", now.answer());
      if (now.failure() != null) body.put("message", failureMessage(now.failure()));
      return body;
    }
    var saved = conversation.savedAnswer(principal, academy, requestId);
    if (saved != null) return Map.of("state", CodiTurnJobs.State.DONE.name(), "answer", saved);
    if (conversation.working(principal, academy))
      return Map.of("state", CodiTurnJobs.State.RUNNING.name(), "text", "", "tools", List.of());
    throw new ResponseStatusException(HttpStatus.NOT_FOUND, "이 요청을 찾지 못했습니다. 다시 보내 주세요.");
  }

  /**
   * ■ 정지: 원장이 보낸 턴을 멈춘다. 돌던 답 만들기를 끝내고(답은 저장하지 않음), 그 턴이 시킨 휴대폰 작업도 멈춘다.
   * 이미 끝난 턴이어도 휴대폰 작업은 멈춘다(원장이 멈추라고 했으므로). stopped = 돌던 턴을 멈췄는지.
   */
  @PostMapping("/conversation/turns/{requestId}/stop")
  public Map<String, Object> stop(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @PathVariable java.util.UUID requestId, HttpServletRequest request, HttpServletResponse response) {
    requireOrigin(request, response);
    long academy = access.requireWorkspace(principal);
    var job = jobs.find(new CodiTurnJobs.Key(principal.userId(), academy, requestId));
    boolean stopped = job != null && job.stop();
    boolean phoneStopped = phone != null && phone.cancel(principal.userId());
    return Map.of("stopped", stopped, "phoneStopped", phoneStopped);
  }

  /** 이 턴을 서버 작업으로 돌린다(같은 requestId면 같은 작업). 화면 연결이 끊겨도 답은 끝까지 만들어 저장한다. */
  private CodiTurnJobs.Job job(AuthenticatedPrincipal principal, long academy, CodiWorkAgent.Request body,
      CodiGradingPhotos photos) {
    if (body == null || body.requestId() == null)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "대화 요청을 확인해 주세요.");
    return jobs.start(new CodiTurnJobs.Key(principal.userId(), academy, body.requestId()),
        activity -> {
          try {
            return conversation.send(principal, academy, body, photos, activity);
          } catch (RuntimeException failure) {
            // 회원 앱에서 답이 막힌 수(실증 숫자). 무료를 다 쓴 안내·직접 멈춤·차례 기다림은 막힌 것이 아니다.
            if (numbers != null && academy == CodiAppAccess.PERSONAL && blocked(failure) && failedOnce.add(body.requestId()))
              numbers.record(principal.userId(), CodiMemberNumbers.FAIL);
            throw failure;
          }
        });
  }

  @org.springframework.beans.factory.annotation.Autowired(required = false) private CodiMemberNumbers numbers;

  /** 화면이 같은 질문을 스스로 다시 보내도 막힌 질문은 한 번만 센다. 최근 500개만 기억한다. */
  private final java.util.Set<java.util.UUID> failedOnce = java.util.Collections.synchronizedSet(
      java.util.Collections.newSetFromMap(new java.util.LinkedHashMap<>() {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<java.util.UUID, Boolean> eldest) {
          return size() > 500;
        }
      }));

  static boolean blocked(RuntimeException failure) {
    return !(failure instanceof CodiMemberChat.DailyFull) && !(failure instanceof CodiTurnJobs.Stopped)
        && !Thread.currentThread().isInterrupted() && !busy(failure);
  }

  static final String STOPPED_MESSAGE = "멈췄어요. 이어서 하려면 다시 말씀해 주세요.";

  /** 방 차례(lease)를 얻지 못한 실패(409). 이 턴이 실패한 것이 아니라 다른 실행이 방을 쓰는 중이다. */
  static boolean busy(RuntimeException failure) {
    return failure instanceof ResponseStatusException status
        && status.getStatusCode().value() == HttpStatus.CONFLICT.value();
  }

  private static String failureMessage(RuntimeException failure) {
    if (failure instanceof CodiTurnJobs.Stopped) return STOPPED_MESSAGE;
    if (failure instanceof CodiMemberChat.DailyFull full) return full.getReason();
    return CodiQuota.isExhausted(failure) ? CodiQuota.MESSAGE : "답변을 완료하지 못했습니다.";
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
    stream(principal, academy, body, attachments(principal, body, photos), response);
  }

  /**
   * 첨부를 두 갈래로 나눈다. 거래내역 파일(.xlsx·.xls·.csv)은 그림으로 바꾸지 않고 올린 사람 앞으로 잠깐 맡겨 두어 코디가 장부
   * 초안 도구로 읽게 하고, 사진·PDF는 지금처럼 그림으로 읽는다. 사진·PDF가 없으면 null.
   */
  CodiGradingPhotos attachments(AuthenticatedPrincipal principal, CodiWorkAgent.Request body, List<MultipartFile> files) {
    var rest = new java.util.ArrayList<MultipartFile>();
    int staged = 0;
    for (MultipartFile file : files == null ? List.<MultipartFile>of() : files) {
      String extension = file == null || file.isEmpty() || statementFiles == null || body == null || body.requestId() == null
          ? null : f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordStatementFiles.extension(file.getOriginalFilename());
      if (extension == null) {
        rest.add(file);
        continue;
      }
      if (file.getSize() > f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordStatementFiles.MAX_BYTES)
        throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "거래내역 파일은 10MB까지 읽습니다.");
      try {
        statementFiles.stage(principal.userId(), body.requestId().toString(), extension, file.getBytes());
        staged++;
      } catch (java.io.IOException | IllegalArgumentException e) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "거래내역 파일(.xlsx·.xls·.csv)을 확인해 주세요.");
      }
    }
    if (staged > 0 && rest.stream().allMatch(file -> file == null || file.isEmpty())) return null;
    return CodiGradingPhotos.read(images, rest);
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
    var job = job(principal, academy, body, photos);
    response.setHeader("X-Accel-Buffering", "no");
    response.setCharacterEncoding("UTF-8");
    response.setContentType("application/x-ndjson");
    var writer = new java.io.PrintWriter(response.getOutputStream(), false, java.nio.charset.StandardCharsets.UTF_8);
    var events = job.subscribe();
    try {
      while (true) {
        CodiTurnJobs.Event event;
        try {
          event = events.take();
        } catch (InterruptedException stopping) {
          Thread.currentThread().interrupt();
          return;
        }
        if (event.end()) {
          if (event.failure() instanceof CodiTurnJobs.Stopped)
            writer.println(JSON.writeValueAsString(Map.of("stopped", true, "error", STOPPED_MESSAGE)));
          else if (event.failure() instanceof CodiMemberChat.DailyFull full) // 회원 안내 글은 화면에 그대로 보인다(429면 글이 사라진다)
            writer.println(JSON.writeValueAsString(Map.of("error", full.getReason())));
          else if (event.failure() == null) writer.println(JSON.writeValueAsString(Map.of("answer", event.answer())));
          else if (!response.isCommitted()) {
            response.resetBuffer();
            response.setContentType("application/json");
            throw event.failure();
          } else {
            // 사용 한도 소진은 이미 글이 흐른 뒤에도 같은 안내를 보인다.
            writer.println(JSON.writeValueAsString(Map.of("error", failureMessage(event.failure()))));
          }
          writer.flush();
          return;
        }
        writer.println(JSON.writeValueAsString(event.text() != null ? Map.of("text", event.text()) : Map.of("tool", event.tool())));
        writer.flush();
        // 화면이 떠났다(다른 앱·연결 끊김). 작업은 서버에서 계속 돌아 답을 저장하고, 화면은 돌아와 다시 붙는다.
        if (writer.checkError()) return;
      }
    } finally {
      job.unsubscribe(events);
    }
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
