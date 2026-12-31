package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.net.URI;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class McpOAuthController {
  /** 동의 화면의 항목 이름. 도구 권한 오류 문장(McpToolErrors)도 같은 이름을 쓴다. */
  static final Map<String, String> SCOPE_LABELS =
      Map.ofEntries(
          Map.entry("catalog:read", "전체 서비스·페이지 목록"),
          Map.entry("studio:read", "AI AGENT 제작 자료"),
          Map.entry("academy:read", "AcademyCraft 학생·반·출결·상담·공지"),
          Map.entry("easy:read", "F2R 장부 금융·거래 자료"),
          Map.entry("admissions:read", "입시상담 자료와 상담 이력"),
          Map.entry("wiki:read", "내신·모의고사 위키 자료"),
          Map.entry("grammar:read", "문법 문제은행"),
          Map.entry("buildit:read", "BUILD IT 홈페이지·작업 이력"),
          Map.entry("chart:read", "BUILD IT CHART"),
          Map.entry("newstart:read", "NewStart·지피지기 자료"),
          Map.entry("members:read", "회원·학원 정보"),
          Map.entry("content:read", "콘텐츠·상담·공지·출판 자료"),
          Map.entry("learning:read", "수업·학습·시험·영상 자료"),
          Map.entry("analytics:read", "서비스 이용 현황"),
          Map.entry("wemade:read", "위메이드 저장 분석 자료"),
          Map.entry("choonggi:read", "CHOONGGI 콘텐츠"),
          Map.entry("originals:read", "원본·이미지 파생본을 마스킹 없이 외부 AI에 제공 (별도 경고 확인 필요)"),
          Map.entry(
              "studio:propose",
              "AI AGENT 제작소에 검수 의견·수정 작업·새 버전 파일 등록 (등록하면 바로 승인본, 삭제 불가, 별도 경고 확인 필요)"),
          Map.entry("academy-move:write", "학원이사 글 등록·AI 정리·대화 읽기 (관리자 전용, 원문 파일 제외)"),
          Map.entry("student-roster:read", "학생명단(시간표) 집계로 학원 발전 방안 논의 (관리자 전용, 실명·원본 파일 제외, 가명 S001…)"),
          Map.entry("easy-collect:write", "F2R 장부: 직접 로그인한 은행·카드·홈택스·여신협회 사이트에서 받은 거래 저장 (원장은 자기 학원만, 이체·삭제 불가)"),
          Map.entry("cafe:write", "카페 글 등록: 개인워크아웃 게시판에 새 글 등록·등록 이력 조회 (관리자 전용, 외부 카페에 게시, 수정·삭제 불가)"),
          Map.entry("bizplan:write","내 사업체의 회의 기록·양식을 확인하고 고른 조언을 문서에 반영"),
          Map.entry("inbox:write","내 코디 자료함에 파일 보내기와 처리 상태 확인"),
          Map.entry("device:control", "기기 제어 · 내 학원 LG 청소기의 상태를 확인하고 요청한 동작 실행"),
          Map.entry("coord:draft", "F2R 코디네이터: 학생 검색·등록 초안, 제작 요청·사용량 조회 (자기 학원만). 출결·채점 사진·수납은 관리자와 허용된 시험 원장"),
          Map.entry("academy:manage", "내 학원 관리: LMS 강의 공개·비공개와 수강 허용·회수(대화에서 확인한 뒤 실행), 홈페이지 문구는 작업본에만 저장(공개 게시는 편집기에서 직접) — 학원 원장 계정, 자기 학원만"),
          Map.entry("assistant-room:write", "비서방 읽기·글쓰기 — 원장님이 만든 비서방에만 (방 만들기·글 올리기·다른 AI 글 읽기, 글 수정·삭제 불가)"),
          Map.entry("parent-notice:draft", "내 학부모 카카오톡 안내문 초안 저장 (관리자·학원 원장, 연락처 조회 및 발송 권한 없음)"),
          Map.entry(McpOAuth.PHONE_MEMBER, "코디 손: 내가 직접 켜고 고른 앱에서만 화면을 읽고 누르기 (보내기·결제·삭제는 내가 직접)"),
          Map.entry("offline_access", "30일 동안 연결 자동 갱신"));

  private final McpOAuth oauth;
  private final f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiSettingsService settings;

  @GetMapping({
    "/.well-known/oauth-protected-resource",
    "/.well-known/oauth-protected-resource/mcp"
  })
  @ResponseBody
  public Object resource() {
    oauth.enabled();
    return Map.of(
        "resource",
        oauth.resource(),
        "resource_name",
        McpController.SERVER_NAME,
        "authorization_servers",
        List.of(oauth.base()),
        "scopes_supported",
        oauth.scopes(),
        "bearer_methods_supported",
        List.of("header"));
  }

  /** 지피지기 전용 주소의 자원 안내(RFC 9728). */
  @GetMapping("/.well-known/oauth-protected-resource" + McpOAuth.JIPIJIGI_PATH)
  @ResponseBody
  public Object jipijigiResource() {
    oauth.enabled();
    return Map.of(
        "resource", oauth.jipijigiResource(),
        "resource_name", McpController.JIPIJIGI_NAME,
        "authorization_servers", List.of(oauth.base()),
        "scopes_supported", memberScopes(oauth.scopes()),
        "bearer_methods_supported", List.of("header"));
  }

  /** PC 코디 전용 주소의 자원 안내(RFC 9728). */
  @GetMapping("/.well-known/oauth-protected-resource" + McpOAuth.PC_PATH)
  @ResponseBody
  public Object pcResource() {
    oauth.enabled();
    return Map.of(
        "resource", oauth.pcResource(),
        "resource_name", McpController.PC_NAME,
        "authorization_servers", List.of(oauth.base()),
        "scopes_supported", List.of(McpOAuth.COORD_DRAFT, "offline_access"),
        "bearer_methods_supported", List.of("header"));
  }

  @GetMapping("/.well-known/oauth-authorization-server")
  @ResponseBody
  public Object metadata() {
    return oauth.metadata();
  }

  @PostMapping("/mcp/oauth/register")
  @ResponseBody
  public Object register(@RequestBody Map<String, Object> body) {
    return oauth.register(body);
  }

  @PostMapping(value = "/mcp/oauth/token", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
  @ResponseBody
  public Object token(
      @RequestParam Map<String, String> params,
      @org.springframework.web.bind.annotation.RequestHeader(value = "Authorization", required = false)
          String authorization) {
    return oauth.token(McpOAuth.publicClientParams(params, authorization));
  }

  @PostMapping(value = "/mcp/oauth/revoke", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
  @ResponseBody
  public ResponseEntity<Void> revoke(@RequestParam String token) {
    oauth.revoke(token);
    return ResponseEntity.ok().build();
  }

  @org.springframework.beans.factory.annotation.Autowired(required = false)
  private org.springframework.beans.factory.ObjectProvider<f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiMemberGate> codiMembers;

  @org.springframework.beans.factory.annotation.Autowired(required = false)
  private org.springframework.beans.factory.ObjectProvider<f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiMemberPhone> memberPhone;

  @GetMapping("/mcp/oauth/authorize")
  public String consent(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestParam Map<String, String> q,
      Model model,
      HttpServletResponse response) {
    oauth.enabled();
    oauth.validateAuthorization(q);
    if (p == null)
      return "redirect:/?login=required&returnUrl="
          + McpOAuth.encode(
              "/mcp/oauth/authorize?"
                  + q.entrySet().stream()
                      .map(e -> McpOAuth.encode(e.getKey()) + "=" + McpOAuth.encode(e.getValue()))
                      .collect(java.util.stream.Collectors.joining("&")));
    var details = oauth.validateAuthorization(q);
    response.setHeader("Cache-Control", "no-store");
    // 동의 POST의 303 응답이 등록된 callback으로 가므로, 그 origin만 form-action에 더한다(브라우저는 리디렉션에도 적용).
    response.setHeader(
        "Content-Security-Policy",
        "frame-ancestors 'none'; form-action 'self' " + formActionTargets(details.get("redirect_uri")));
    model.addAttribute("adminAccount", "ADMIN".equals(p.role()));
    // 회원 계정은 어느 주소로 와도 지피지기 화면만 본다(원장 승인 2026-12-23).
    boolean jipijigi = oauth.jipijigiResource().equals(details.get("resource")) || oauth.memberAccount(p);
    model.addAttribute("jipijigi", jipijigi);
    boolean pc = oauth.pcResource().equals(details.get("resource"));
    model.addAttribute("pc", pc);
    model.addAttribute("serverName", jipijigi ? McpController.JIPIJIGI_NAME
        : pc ? McpController.PC_NAME : McpController.SERVER_NAME);
    model.addAttribute("clientName", details.get("client_name"));
    model.addAttribute("nonce", oauth.pending(p, q));
    model.addAttribute("scopeLabels", SCOPE_LABELS);
    // 요청 scope와 상관없이 이 계정이 허용할 수 있는 범위를 모두 보여 주고, 요청한 범위는 미리 체크한다.
    // (scope 칸이 없는 비서는 scopes_supported의 첫 항목 하나만 보내기도 한다 — 원장이 화면에서 고른다.)
    var phone = memberPhone == null ? null : memberPhone.getIfAvailable();
    boolean hand = phone != null && phone.open(p);
    List<String> scopes = oauth.scopes(p).stream().filter(scope -> hand || !McpOAuth.PHONE_MEMBER.equals(scope)).toList();
    model.addAttribute("scopes", scopes);
    boolean member = codiMembers != null && codiMembers.getIfAvailable() != null
        && codiMembers.getIfAvailable().thanks(p);
    // 지피지기 전용 주소에서는 원장에게도 지피지기 단추 하나만 보인다. 회원이 아니면 회원 확인 안내만 나온다.
    if (jipijigi && "ADMIN".equals(p.role())) member = true;
    model.addAttribute("checkedScopes", member ? memberScopes(scopes) : preChecked(details.get("scope"), scopes));
    // 카페 감사회원은 어느 비서로 와도 「지피지기 연결하기」 단추 하나로 읽기만 허용한다.
    model.addAttribute("memberScopes", member ? memberScopes(scopes) : List.of());
    // 「코디 연결하기」 한 번 버튼은 그 버튼을 만든 대상(Claude 앱 맞춤 커넥터·코디 앱)에만. 다른 비서는 목록을 펼쳐 직접 고른다.
    model.addAttribute(
        "codiScopes",
        // PC 코디 전용 주소는 필요한 두 가지만 단추 하나로(어느 비서로 와도 같다).
        !jipijigi && pc ? pcScopes(scopes)
            : !jipijigi && codiQuickClient(details.get("client_id"), details.get("redirect_uri")) ? codiScopes(scopes) : List.of());
    return "studio/mcp-consent";
  }

  @PostMapping("/mcp/oauth/authorize")
  public ResponseEntity<Void> authorize(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestParam String nonce,
      @RequestParam(required = false) Set<String> scopes,
      @RequestParam(defaultValue = "false") boolean sensitiveAcknowledged,
      @RequestParam(defaultValue = "false") boolean deny,
      HttpServletRequest req) {
    sameOrigin(req);
    String location =
        deny
            ? oauth.deny(p, nonce)
            : oauth.authorize(p, nonce, scopes == null ? Set.of() : scopes, sensitiveAcknowledged);
    return ResponseEntity.status(303).location(URI.create(location)).build();
  }

  /**
   * 「코디 연결하기」 한 번에 함께 허용하는 범위(2026-12-05 원장 지시: 체크칸 없이 버튼 하나).
   * 코디 15가지 일에 필요한 것만. 원본 파일·제작소 등록·카페·학원이사·학생명단 집계·관리자 원자료 읽기는 넣지 않는다.
   * 지피지기(newstart:read)·입시상담(admissions:read)은 커넥터 묶음에 함께 넣는다(2026-12-14 원장 지시). 지피지기 사례 도구는 관리자만 쓴다.
   * 비서방 읽기·글쓰기(assistant-room:write)도 묶음에 넣는다(2026-12-15 원장 지시: 비서들이 비서방을 읽고 쓰게).
   */
  static final List<String> CODI_PRESET =
      List.of(
          "catalog:read",
          "wiki:read",
          "learning:read",
          "admissions:read",
          "newstart:read",
          McpOAuth.COORD_DRAFT,
          McpOAuth.EASY_COLLECT_WRITE,
          McpOAuth.PARENT_NOTICE_DRAFT,
          McpOAuth.ACADEMY_MANAGE,
          McpOAuth.BIZPLAN,
          McpOAuth.ASSISTANT_ROOM_WRITE,
          "offline_access");

  /** 요청이 scope를 비워 보냈을 때 미리 체크하는 기본 범위. */
  static final List<String> DEFAULT_CHECKED = List.of("catalog:read", "studio:read");

  /**
   * 동의 화면에서 미리 체크할 범위: 요청한 범위(없으면 기본 범위) ∩ 허용 가능 범위, 그리고 「30일 동안 연결 자동 갱신」.
   * 원장이 체크를 바꾸면 고른 범위 그대로 발급한다(OAuth는 요청과 다른 범위를 발급할 수 있다).
   */
  static Set<String> preChecked(String requested, List<String> grantable) {
    var wanted = new LinkedHashSet<String>(
        requested == null || requested.isBlank() ? DEFAULT_CHECKED : List.of(requested.trim().split(" +")));
    wanted.add("offline_access");
    wanted.retainAll(grantable);
    return wanted;
  }

  /** Claude 앱 맞춤 커넥터 callback(동적 등록 client라 id 대신 검증된 callback으로 구분). */
  static final String CLAUDE_CALLBACK = "https://claude.ai/api/mcp/auth_callback";

  /** 「코디 연결하기」 묶음 버튼을 보여 줄 연결인가: Claude 앱 맞춤 커넥터 또는 코디 앱 고정 client. */
  static boolean codiQuickClient(String clientId, String redirect) {
    return CodiAgentConsent.CLIENT.equals(clientId) || CLAUDE_CALLBACK.equals(redirect);
  }

  /** 카페 감사회원 연결 범위: 지피지기 읽기와 연결 유지만. */
  static List<String> memberScopes(List<String> allowed) {
    if (!allowed.contains(McpNewstartTools.SCOPE)) return List.of();
    return java.util.stream.Stream.of(McpNewstartTools.SCOPE, McpOAuth.PHONE_MEMBER, "offline_access").filter(allowed::contains).toList();
  }

  /** PC 코디 전용 연결 범위: PC 도구와 연결 유지만. PC 도구 권한이 없는 계정이면 빈 목록. */
  static List<String> pcScopes(List<String> allowed) {
    if (!allowed.contains(McpOAuth.COORD_DRAFT)) return List.of();
    return java.util.stream.Stream.of(McpOAuth.COORD_DRAFT, "offline_access").filter(allowed::contains).toList();
  }

  /** 이 계정이 받을 수 있는 범위 중 코디 묶음만, 묶음 순서대로. */
  static List<String> codiScopes(List<String> allowed) {
    return CODI_PRESET.stream().filter(allowed::contains).toList();
  }

  /**
   * 동의 POST 뒤 브라우저가 지나가는 곳. Google 중계 주소는 한 번 더 Google 쪽(gemini.google.com 등)으로 넘기므로
   * 그 두 번째 이동까지 form-action에 넣는다(넣지 않으면 브라우저가 막아 제미나이가 토큰을 받지 못함).
   */
  static String formActionTargets(String redirect) {
    return McpOAuth.googleRelay(redirect)
        ? origin(redirect) + " https://*.google.com"
        : origin(redirect);
  }

  /** 검증된 callback의 scheme://host[:port]. */
  static String origin(String redirect) {
    var uri = URI.create(redirect);
    return uri.getScheme() + "://" + uri.getHost() + (uri.getPort() == -1 ? "" : ":" + uri.getPort());
  }

  @org.springframework.beans.factory.annotation.Autowired
  private f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService ledgerAccess;

  @org.springframework.beans.factory.annotation.Autowired
  private f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLedgerAutopilot ledger;

  record LedgerSetting(Long businessId, String name, boolean enabled) {}

  /** 「자동 제작 연결」(관리자만). 없으면 화면에 섹션을 그리지 않는다. */
  @org.springframework.beans.factory.annotation.Autowired(required = false)
  private f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiWorkerConnection workerConnection;

  @org.springframework.beans.factory.annotation.Autowired(required = false)
  private f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiWorkerDispatch workerDispatch;

  @GetMapping("/mcp/connections")
  public String connections(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      Model model,
      HttpServletResponse response) {
    oauth.enabled();
    if (p == null) return "redirect:/?login=required&returnUrl=%2Fmcp%2Fconnections";
    response.setHeader("Cache-Control", "no-store");
    model.addAttribute("connections", oauth.connectionStatus(p));
    model.addAttribute("checkedAt", java.time.Instant.now());
    model.addAttribute("connectorUrl", oauth.resource());
    model.addAttribute("wikiAutoSave", settings.wikiAutoSave(p.userId()));
    if ("ADMIN".equals(p.role()) && workerConnection != null)
      model.addAttribute("workerConnection", workerConnection.status(p));
    if (canSetStudentInvite(p)) {
      model.addAttribute("studentInvite", settings.studentInvite(p.userId()));
      try {
        model.addAttribute("ledgerSettings", ledgerAccess.allowedBusinesses(p).stream()
            .map(row -> {
              var business = ledgerAccess.requireAllowedBusiness(p, row.businessId());
              return new LedgerSetting(row.businessId(), row.name(), business.isAutoLedger());
            }).toList());
      } catch (org.springframework.security.access.AccessDeniedException ex) {
        model.addAttribute("ledgerSettings", java.util.List.of());
      }
    }
    return "studio/mcp-connections";
  }

  @GetMapping(value = "/api/mcp/connections", params = "view=status", produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<List<McpConnectionStatus>> connectionStatus(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(oauth.connectionStatus(p));
  }

  @GetMapping("/api/mcp/connections")
  @ResponseBody
  public Object list(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return oauth.connections(p);
  }

  @PostMapping("/api/mcp/connections/{id}/revoke")
  @ResponseBody
  public void disconnect(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable String id,
      HttpServletRequest req) {
    sameOrigin(req);
    oauth.disconnect(p, id);
  }

  /** 코디 설정: 제작 완료 후 내신 Wiki 자동 저장 켜기/끄기. 본인 계정만. */
  @PostMapping("/api/mcp/settings/wiki-auto-save")
  @ResponseBody
  public Map<String, Object> wikiAutoSave(
      @AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestBody Map<String, Object> body,
      HttpServletRequest req) {
    sameOrigin(req);
    if (p == null) throw McpOAuth.error(401, "login_required");
    if (!(body.get("enabled") instanceof Boolean enabled)) throw McpOAuth.error(400, "enabled_boolean_required");
    return Map.of("wikiAutoSave", settings.updateWikiAutoSave(p.userId(), enabled));
  }

  @PostMapping("/api/mcp/settings/student-invite")
  @ResponseBody
  public Map<String, Object> studentInvite(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestBody Map<String, Object> body, HttpServletRequest req) {
    sameOrigin(req);
    if (p == null) throw McpOAuth.error(401, "login_required");
    if (!canSetStudentInvite(p)) throw McpOAuth.error(403, "academy_owner_required");
    if (!(body.get("enabled") instanceof Boolean enabled)) throw McpOAuth.error(400, "enabled_boolean_required");
    return Map.of("studentInvite", settings.updateStudentInvite(p.userId(), enabled));
  }

  @PostMapping("/api/mcp/settings/ledger-auto")
  @ResponseBody
  public Map<String, Object> ledgerAuto(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestBody Map<String, Object> body, HttpServletRequest req) {
    sameOrigin(req);
    if (p == null) throw McpOAuth.error(401, "login_required");
    if (!canSetStudentInvite(p)) throw McpOAuth.error(403, "academy_owner_required");
    if (!(body.get("enabled") instanceof Boolean enabled)
        || !(body.get("businessId") instanceof Integer || body.get("businessId") instanceof Long))
      throw McpOAuth.error(400, "business_and_enabled_required");
    long businessId = ((Number) body.get("businessId")).longValue();
    ledgerAccess.requireAllowedBusiness(p, businessId);
    ledger.configure(businessId, enabled);
    return Map.of("businessId", businessId, "enabled", enabled);
  }

  /** 「자동 제작 연결」 상태 한 줄(연결됨/끊김 + 이유). 토큰 값은 돌려주지 않는다. */
  @GetMapping(value = "/api/mcp/worker-connection", produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<?> workerConnectionStatus(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(requireWorkerConnection().status(p));
  }

  /**
   * GitHub 호출 토큰 붙여 넣기(처음·다시 연결). 저장 직후 작업자 저장소를 볼 수 있는지 확인하고 상태를 돌려준다.
   * Claude 토큰 필드가 값과 함께 오면 저장하지 않고 400(F2R은 Claude 구독 토큰을 받지 않는다).
   */
  @PostMapping(value = "/api/mcp/worker-connection", produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<?> workerConnectionSave(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestBody Map<String, Object> body, HttpServletRequest req) {
    sameOrigin(req);
    return ResponseEntity.ok().cacheControl(CacheControl.noStore())
        .body(requireWorkerConnection().save(p, body));
  }

  /** 「시험 실행」: 해 없는 시험 작업을 보낸다. */
  @PostMapping(value = "/api/mcp/worker-connection/test", produces = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<?> workerConnectionTest(@AuthenticationPrincipal AuthenticatedPrincipal p, HttpServletRequest req) {
    sameOrigin(req);
    requireWorkerConnection();
    if (workerDispatch == null) throw McpOAuth.error(503, "worker_dispatch_unavailable");
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(workerDispatch.dispatchTest(p));
  }

  private f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiWorkerConnection requireWorkerConnection() {
    if (workerConnection == null) throw McpOAuth.error(503, "worker_connection_unavailable");
    return workerConnection;
  }

  private static boolean canSetStudentInvite(AuthenticatedPrincipal p) {
    return "ADMIN".equals(p.role()) || "TUTOR".equals(p.role());
  }

  private void sameOrigin(HttpServletRequest req) {
    if (!oauth.base().equals(req.getHeader("Origin")))
      throw McpOAuth.error(403, "same_origin_required");
  }

  @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
  @ResponseBody
  public ResponseEntity<?> error(
      org.springframework.web.server.ResponseStatusException e, HttpServletRequest request) {
    // 실패 원인 코드만 남긴다(토큰·code·client 메타데이터 값은 기록하지 않는다). 외부 AI 연결 실패 진단용.
    log.warn(
        "MCP OAuth {} {} -> {} {}",
        request.getMethod(),
        request.getRequestURI(),
        e.getStatusCode().value(),
        e.getReason());
    return ResponseEntity.status(e.getStatusCode())
        .cacheControl(CacheControl.noStore())
        .body(Map.of("error", e.getReason() == null ? "invalid_request" : e.getReason()));
  }
}
