package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorMcpPolicy;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomService;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class McpOAuth {
  private final JdbcTemplate db;
  private final UserRepository users;
  private final AdminSessionValidator stamps;
  private final ObjectMapper json;

  @Value("${app.mcp.enabled:false}")
  private boolean enabled;

  @Value("${app.mcp.public-base-url:https://feel2real.co.kr}")
  private String base;

  @Value("${app.mcp.redirect-uris:https://claude.ai/api/mcp/auth_callback}")
  private List<String> redirects;

  /**
   * 새 비서 앱(예: 사용자 지정 커넥터를 쓰는 비서)의 OAuth callback. 비밀값이 아닌 정확한 https 주소 목록이다(와일드카드 불가).
   * 배포 스크립트가 덮어쓰는 app.mcp.redirect-uris와 따로 두어, 비서를 추가할 때 이 목록에만 정확한 주소를 더한다.
   */
  @Value("${app.mcp.assistant-redirect-uris:}")
  private List<String> assistantRedirects = List.of();

  /**
   * 코드에 고정한 비서 callback. 운영 env(APP_MCP_ASSISTANT_REDIRECT_URIS)가 비어 있거나 다른 비서 주소만 들어 있어도
   * 사라지지 않도록 설정 목록과 합쳐서 본다. 정확한 https 주소만(와일드카드·다른 경로 불가).
   * Muse(Meta AI) 사용자 지정 커넥터 — 고정 공개 클라이언트 f2r-meta-ai(V1215).
   */
  static final List<String> BUILT_IN_ASSISTANT_REDIRECTS =
      List.of("https://agent.meta.ai/api/hatch/oauth/callback",
          // 원장 제미나이 커넥터(원장 2026-12-20 「리디렉션 URI 복사」 값 그대로, 사용자 묶음 주소)
          "https://oauth-redirect.googleusercontent.com/r/user_bound_custom-mcp-5de915a41405defa844be276",
          // Perplexity 공식 client metadata: https://www.perplexity.ai/.well-known/mcp-client.json
          "https://www.perplexity.ai/rest/connections/oauth_callback",
          "https://www.perplexity.com/rest/connections/oauth_callback",
          "https://enterprise.perplexity.ai/rest/connections/oauth_callback",
          "https://enterprise.perplexity.com/rest/connections/oauth_callback",
          "https://staging.perplexity.ai/rest/connections/oauth_callback",
          "https://staging.perplexity.com/rest/connections/oauth_callback",
          "https://testing.perplexity.ai/rest/connections/oauth_callback",
          "https://testing.perplexity.com/rest/connections/oauth_callback");

  // Grok/Grok Bot 공식 client metadata: https://grok.com/oauth/mcp-client.json
  // 및 https://cursor.com/oauth/mcp-client.json. HTTPS 웹 callback만 실제 인가 대상으로 쓴다.
  static final Set<String> GROK_HTTPS_REDIRECTS =
      Set.of("https://grok.com/connectors-oauth-exchange-code/",
          "https://console.x.ai/connectors-oauth-exchange-code/",
          "https://www.cursor.com/agents/mcp/oauth/callback",
          "https://www.cursor.com/bot/mcp/oauth/callback");

  // Grok Bot은 웹·네이티브 경로를 함께 광고할 수 있다. 확인된 HTTPS callback과 함께
  // 요청된 아래 보조 주소는 DCR 응답 및 DB에서 제외한다. 인가·토큰 단계에서는 계속 거부한다.
  static final Set<String> GROK_NATIVE_REGISTRATION_HINTS =
      Set.of("http://localhost:8787/callback", "http://127.0.0.1:8787/callback",
          "cursor://anysphere.cursor-mcp/oauth/callback");

  static final int MAX_REGISTER_REDIRECTS = 20;

  /** 등록 요청에서 받아 주는 토큰 인증 방식. 발급은 언제나 "none"(공개 클라이언트). */
  static final java.util.Set<String> PUBLIC_AUTH_REQUESTS =
      java.util.Set.of("none", "client_secret_post", "client_secret_basic");

  /**
   * 제미나이 맞춤 MCP 연결의 Google 공식 OAuth 중계 주소(developers.google.com/connected-apps/mcp/oauth 허용 목록
   * oauth-redirect[-sandbox|-test].googleusercontent.com/r/* · /a/*). 경로 한 칸만, 쿼리·조각 없이.
   */
  static final java.util.regex.Pattern GOOGLE_RELAY =
      java.util.regex.Pattern.compile("https://oauth-redirect(-sandbox|-test)?\\.googleusercontent\\.com/[ra]/[A-Za-z0-9_-]{1,200}");

  static boolean googleRelay(String value) {
    return value != null && GOOGLE_RELAY.matcher(value).matches();
  }

  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(McpOAuth.class);
  /** 거절한 callback host는 host마다 한 번만 WARN으로 남긴다(토큰·쿼리는 남기지 않음). */
  private final Set<String> rejectedHosts = java.util.concurrent.ConcurrentHashMap.newKeySet();

  /**
   * 운영에서 외부 AI에 열어 줄 scope 허용 목록(공백 구분). 비어 있으면 전체. 목록 밖 scope는 메타데이터·동의 화면·도구 목록에서
   * 빠지고, 이전에 발급된 grant에 있어도 실행 시 무시된다.
   */
  @Value("${app.mcp.allowed-scopes:}")
  private String allowedScopes = "";

  @org.springframework.beans.factory.annotation.Autowired
  private CoordinatorMcpPolicy tutorPolicy =
      new CoordinatorMcpPolicy("");

  @org.springframework.beans.factory.annotation.Autowired
  private f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAcademyProvisioning easyProvisioning;

  @org.springframework.beans.factory.annotation.Autowired
  private f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService academyAccess;

  public boolean coordinatorAllowed(AuthenticatedPrincipal p) {
    return tutorPolicy.allows(p);
  }

  public boolean pilotAllowed(AuthenticatedPrincipal p) {
    return tutorPolicy.allowsPilot(p);
  }

  public boolean noticeAllowed(AuthenticatedPrincipal p) {
    return tutorPolicy.allowsNotice(p);
  }

  /** 일반 회원·감사회원·재원생 계정이 외부 비서 연결로 받을 수 있는 범위(원장 승인 2026-12-23): 지피지기와 직접 켠 코디 손만. */
  static final Set<String> MEMBER_SCOPES = Set.of("newstart:read", "phone:member", "offline_access");

  @org.springframework.beans.factory.annotation.Autowired(required = false)
  private f2r.tutor_solution.private_tutor_solution_back.domain.studio.StudioAccessGuard studioGuard;

  /** 회원 계정인가. 원장(TUTOR)·관리자·콘텐츠 운영자와 제작소 운영 계정은 아니다. */
  boolean memberAccount(AuthenticatedPrincipal p) {
    return "STUDENT".equals(p.role()) && !studioOperator(p);
  }

  /** 제작소 운영 계정은 등급이 STUDENT여도 제작소 연결을 계속 쓴다. */
  boolean studioOperator(AuthenticatedPrincipal p) {
    return studioGuard != null && studioGuard.isOperator(p);
  }

  private boolean actorScopeAllowed(String scope, AuthenticatedPrincipal p) {
    return (!memberAccount(p) || MEMBER_SCOPES.contains(scope))
        && (!(DEVICE_CONTROL.equals(scope) || BIZPLAN.equals(scope) || ASSISTANT_ROOM_WRITE.equals(scope))
            || Set.of("TUTOR","ADMIN").contains(p.role()))
        && (!PHONE_MEMBER.equals(scope) || "STUDENT".equals(p.role()))
        && (!INBOX_WRITE.equals(scope) || Set.of("STUDENT","TUTOR","ADMIN").contains(p.role()))
        && (!(COORD_DRAFT.equals(scope) || EASY_COLLECT_WRITE.equals(scope))
            || CoordinatorMcpPolicy.allowsOnboarding(p))
        && (!PARENT_NOTICE_DRAFT.equals(scope) || noticeAllowed(p));
  }

  public List<String> scopes(AuthenticatedPrincipal p) {
    return scopes().stream().filter(s -> actorScopeAllowed(s, p)).toList();
  }

  public boolean scopeAllowed(String scope) {
    String configured = allowedScopes == null ? "" : allowedScopes.trim();
    return configured.isEmpty() || List.of(configured.split("[\\s,]+")).contains(scope);
  }

  public static final Set<String> SCOPES =
      Collections.unmodifiableSet(
          new TreeSet<>(
              Set.of(
                  "catalog:read",
                  "studio:read",
                  "academy:read",
                  "easy:read",
                  "admissions:read",
                  "wiki:read",
                  "grammar:read",
                  "buildit:read",
                  "chart:read",
                  "newstart:read",
                  "members:read",
                  "content:read",
                  "learning:read",
                  "analytics:read",
                  "wemade:read",
                  "choonggi:read")));

  /** 제작소 검수 보고서·수정 작업·새 버전 등록만 허용. 승인·삭제·복원·배포는 어떤 scope로도 불가. */
  public static final String STUDIO_PROPOSE = "studio:propose";
  public static final String ACADEMY_MOVE_WRITE = "academy-move:write";
  /** 학생명단(시간표) 이름 없는 집계 읽기. 관리자 전용·별도 동의. 원본 파일·실명은 어떤 scope로도 제공하지 않는다. */
  public static final String STUDENT_ROSTER_READ = "student-roster:read";
  /** 관리자가 직접 로그인한 기관 사이트에서 받은 거래를 F2R 장부에 저장. 이체·삭제·승인은 불가. */
  public static final String EASY_COLLECT_WRITE = "easy-collect:write";
  /** 카페 31312978의 설정된 게시판에 새 글 등록. 관리자 별도 동의, 기존 글 수정·삭제 불가. */
  public static final String CAFE_WRITE = "cafe:write";
  public static final String PARENT_NOTICE_DRAFT = "parent-notice:draft";
  /** F2R AI Coordinator: 학생 검색·출결 조회·출결 기록(대화에서 사용자가 확인하거나 승인 화면에서 승인해야 실행, 10분 안 취소). 관리자 또는 명시적으로 허용된 시험 원장, 자기 학원만. */
  public static final String BIZPLAN="bizplan:write";
  public static final String DEVICE_CONTROL = "device:control";
  public static final String INBOX_WRITE = "inbox:write";
  public static final String COORD_DRAFT = "coord:draft";
  /** 내 학원 관리(학원 원장 계정): LMS 강의 공개·수강 허용(대화 확인 후), 홈페이지 문구는 작업본에만. 자기 학원만. */
  public static final String ACADEMY_MANAGE = "academy:manage";
  /** 비서방: 연결한 AI가 원장의 비서방을 만들고 글을 올리고 읽는다(원장 계정만, 자기 방만, 글 수정·삭제 불가). */
  public static final String ASSISTANT_ROOM_WRITE = "assistant-room:write";

  /** 회원용 코디 손(원장 승인 2026-12-22): 회원이 직접 켜고 고른 앱에서만. 보내기·결제·삭제는 누르지 않는다. */
  public static final String PHONE_MEMBER = "phone:member";

  public record Identity(String grantId, AuthenticatedPrincipal principal, Set<String> scopes) {}

  /** 쓰는 동안 연결 유지: 마지막 갱신 뒤 이 기간 동안 안 쓰면 끊긴다. */
  static final java.time.Duration IDLE_LIMIT = java.time.Duration.ofDays(30);
  /** 보안상 처음 연결한 날부터 이 기간이 지나면 한 번 다시 연결한다. */
  static final java.time.Duration MAX_LIFETIME = java.time.Duration.ofDays(180);
  /** 최대 기간 만료 이만큼 전부터 도구 결과에 다시 연결 안내를 붙인다. */
  static final java.time.Duration NOTICE_BEFORE = java.time.Duration.ofDays(7);

  static Instant slidingExpiry(Instant createdAt, Instant now) {
    Instant idle = now.plus(IDLE_LIMIT), max = createdAt.plus(MAX_LIFETIME);
    return idle.isBefore(max) ? idle : max;
  }

  static String renewalNotice(Instant createdAt, Instant now) {
    Instant max = createdAt.plus(MAX_LIFETIME);
    if (!now.isBefore(max) || now.isBefore(max.minus(NOTICE_BEFORE))) return null;
    long days = Math.max(1, (java.time.Duration.between(now, max).toHours() + 23) / 24);
    return "[F2R 코디 연결 안내 — 사용자에게 그대로 전해 주세요] F2R 코디 연결이 "
        + days
        + "일 뒤 끝납니다. 보안을 위해 처음 연결한 날부터 180일마다 한 번 다시 연결합니다."
        + " Claude 앱 설정 → 커넥터 → F2R 코디에서 「연결 해제」 후 다시 연결해 주세요.";
  }

  /** 이 연결이 곧 최대 기간에 닿으면 안내 문구, 아니면 null. */
  public String renewalNotice(String grantId) {
    var rows = db.queryForList("SELECT created_at FROM mcp_grants WHERE id=?", grantId);
    if (rows.isEmpty() || !(rows.getFirst().get("created_at") instanceof Timestamp c)) return null;
    return renewalNotice(c.toInstant(), Instant.now());
  }

  public void enabled() {
    if (!enabled) throw error(503, "MCP_DISABLED");
  }

  public String base() {
    return base.replaceAll("/+$", "");
  }

  public String resource() {
    return base() + "/mcp";
  }

  /** 지피지기 전용 연결 주소(원장 지시 2026-12-23 「F2R 지피지기」). 지피지기 읽기(와 회원이 고른 코디 손)만 연다. */
  static final String JIPIJIGI_PATH = "/mcp/jipijigi";

  public String jipijigiResource() {
    return base() + JIPIJIGI_PATH;
  }

  /** PC 코디 전용 연결 주소. 도구가 하나뿐이라 도구 목록을 다 받지 못하는 비서도 쓸 수 있다. */
  static final String PC_PATH = "/mcp/pc";

  public String pcResource() {
    return base() + PC_PATH;
  }

  private boolean knownResource(String value) {
    return resource().equals(value) || jipijigiResource().equals(value) || pcResource().equals(value);
  }

  /** 401에 붙이는 자원 안내 주소. 부른 주소와 같은 자원을 알려 줘야 비서가 그 주소로 로그인한다. */
  String resourceMetadata(String requestUri) {
    return base() + "/.well-known/oauth-protected-resource"
        + (requestUri != null && requestUri.endsWith(JIPIJIGI_PATH) ? JIPIJIGI_PATH
            : requestUri != null && requestUri.endsWith(PC_PATH) ? PC_PATH : "/mcp");
  }

  static String random() {
    byte[] b = new byte[32];
    new SecureRandom().nextBytes(b);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
  }

  public static String hash(String s) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  static String challenge(String s) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(HexFormat.of().parseHex(hash(s)));
  }

  static ResponseStatusException error(int status, String text) {
    return new ResponseStatusException(HttpStatus.valueOf(status), text);
  }

  public Map<String, Object> metadata() {
    enabled();
    var out = new LinkedHashMap<String, Object>();
    out.put("issuer", base());
    out.put("authorization_endpoint", base() + "/mcp/oauth/authorize");
    out.put("token_endpoint", base() + "/mcp/oauth/token");
    out.put("registration_endpoint", base() + "/mcp/oauth/register");
    out.put("revocation_endpoint", base() + "/mcp/oauth/revoke");
    out.put("response_types_supported", List.of("code"));
    out.put("grant_types_supported", List.of("authorization_code", "refresh_token"));
    out.put("code_challenge_methods_supported", List.of("S256"));
    out.put("token_endpoint_auth_methods_supported", List.of("none"));
    out.put("scopes_supported", scopes());
    // RFC 9207: 모든 인가 응답(성공·거절)에 iss를 붙인다. ChatGPT는 이 값이 true일 때 고정 callback
    // (https://chatgpt.com/connector_platform_oauth_redirect)을 쓰고, 아니면 연결마다 다른 callback ID를 쓴다.
    out.put("authorization_response_iss_parameter_supported", true);
    return out;
  }

  public List<String> scopes() {
    var all = knownScopes();
    all.removeIf(scope -> !scopeAllowed(scope));
    return all;
  }

  private static List<String> knownScopes() {
    var all = new ArrayList<>(SCOPES);
    all.add("offline_access");
    all.add("originals:read");
    all.add(STUDIO_PROPOSE);
    all.add(ACADEMY_MOVE_WRITE);
    all.add(STUDENT_ROSTER_READ);
    all.add(EASY_COLLECT_WRITE);
    all.add(CAFE_WRITE);
    all.add(PARENT_NOTICE_DRAFT);
    all.add(COORD_DRAFT);
    all.add(INBOX_WRITE);
    all.add(DEVICE_CONTROL);
    all.add(BIZPLAN);
    all.add(ACADEMY_MANAGE);
    all.add(ASSISTANT_ROOM_WRITE);
    all.add(PHONE_MEMBER);
    return all;
  }

  boolean allowedRedirect(String value) {
    boolean allowed = isAllowedRedirect(value);
    if (!allowed) warnRejected(value);
    return allowed;
  }

  private boolean isAllowedRedirect(String value) {
    return knownRedirect(value) || assistantRedirect(value) || googleRelay(value);
  }

  /** 설정한 비서 callback과 정확히 같고, https·host 있음·와일드카드/fragment 없음일 때만. */
  boolean assistantRedirect(String value) {
    if (value == null
        || !(BUILT_IN_ASSISTANT_REDIRECTS.contains(value)
            || GROK_HTTPS_REDIRECTS.contains(value)
            || (assistantRedirects != null && assistantRedirects.contains(value)))
        || value.contains("*") || value.contains("#")) return false;
    try {
      var uri = java.net.URI.create(value);
      return "https".equals(uri.getScheme()) && uri.getHost() != null && !uri.getHost().isBlank() && uri.getUserInfo() == null;
    } catch (IllegalArgumentException e) {
      return false;
    }
  }

  private void warnRejected(String value) {
    String host;
    try {
      host = value == null ? "(none)" : java.util.Objects.toString(java.net.URI.create(value).getHost(), "(no-host)");
    } catch (IllegalArgumentException e) {
      host = "(invalid)";
    }
    host = host.length() > 100 ? host.substring(0, 100) : host;
    if (rejectedHosts.size() < 200 && rejectedHosts.add(host))
      LOG.warn("MCP OAuth redirect rejected host={} (add the exact callback to app.mcp.assistant-redirect-uris to allow)", host);
  }

  private boolean knownRedirect(String value) {
    if (value == null || !redirects.contains(value)) return false;
    // Callback IDs come from the product's management page. No host/path wildcard registration.
    return value.equals("https://claude.ai/api/mcp/auth_callback")
        || value.matches("https://chatgpt\\.com/connector/oauth/[A-Za-z0-9_-]{1,200}")
        || value.equals("https://chatgpt.com/connector_platform_oauth_redirect");
  }

  @Transactional
  public Map<String, Object> register(Map<String, Object> body) {
    enabled();
    // 모두 PKCE로 확인한다. 비밀값 방식을 요청한 비서(제미나이 등)에게는 비밀값을 발급해 돌려주고(registration),
    // 토큰 요청의 비밀값은 publicClientParams가 버린다.
    if (!PUBLIC_AUTH_REQUESTS.contains(String.valueOf(body.getOrDefault("token_endpoint_auth_method", "none"))))
      throw error(400, "invalid_client_metadata");
    Object r = body.get("redirect_uris");
    if (!(r instanceof List<?> list) || list.isEmpty() || list.size() > MAX_REGISTER_REDIRECTS) {
      LOG.warn("MCP OAuth registration rejected redirect_uri_count={} reason=invalid_count",
          r instanceof List<?> values ? values.size() : 0);
      throw error(400, "invalid_redirect_uri");
    }
    // 복수 중계 주소는 개별 검증한다. 알려진 Grok/Cursor 네이티브 보조 주소는
    // 공식 HTTPS callback과 함께 온 경우에도 절대 DB/응답의 인가 대상에는 넣지 않는다.
    var registeredRedirects = new ArrayList<String>();
    boolean nativeHint = false;
    for (Object value : list) {
      if (value instanceof String uri && GROK_NATIVE_REGISTRATION_HINTS.contains(uri)) {
        nativeHint = true;
      } else if (value instanceof String uri && isAllowedRedirect(uri)) {
        registeredRedirects.add(uri);
      } else {
        LOG.warn("MCP OAuth registration rejected redirect_uri_count={} reason=unverified_callback", list.size());
        if (value instanceof String uri) warnRejected(uri);
        throw error(400, "invalid_redirect_uri");
      }
    }
    if (registeredRedirects.isEmpty()
        || (nativeHint && !registeredRedirects.stream().allMatch(GROK_HTTPS_REDIRECTS::contains))) {
      LOG.warn("MCP OAuth registration rejected redirect_uri_count={} reason=no_verified_web_callback", list.size());
      throw error(400, "invalid_redirect_uri");
    }
    if (db.queryForObject("SELECT COUNT(*) FROM mcp_clients", Long.class) > 5000)
      throw error(429, "registration_limit");
    String name = String.valueOf(body.getOrDefault("client_name", "MCP client"));
    if (name.length() > 100 || AssistantRoomService.reservedIdentity(name)) throw error(400, "invalid_client_metadata");
    String id = random();
    db.update(
        "INSERT INTO mcp_clients(id,name,redirect_uris) VALUES (?,?,?)",
        id,
        name,
        json.writeValueAsString(registeredRedirects));
    return registration(id, name, registeredRedirects, String.valueOf(body.getOrDefault("token_endpoint_auth_method", "none")), random());
  }

  /**
   * 등록 응답. 비밀값 방식을 요청한 비서(제미나이)는 응답에 client_secret이 없으면 「리디렉션 거부」로 멈추므로 요청한 방식과
   * 비밀값을 그대로 돌려준다. 토큰 요청의 비밀값은 publicClientParams가 버리고 PKCE·등록된 주소로 확인한다(공개 클라이언트와 같은 보안).
   */
  static Map<String, Object> registration(String id, String name, Object redirects, String method, String secret) {
    var out = new LinkedHashMap<String, Object>();
    out.put("client_id", id);
    out.put("client_name", name);
    out.put("redirect_uris", redirects);
    out.put("token_endpoint_auth_method", "none".equals(method) ? "none" : method);
    if (!"none".equals(method)) {
      out.put("client_secret", secret);
      out.put("client_secret_expires_at", 0);
    }
    out.put("grant_types", List.of("authorization_code", "refresh_token"));
    out.put("response_types", List.of("code"));
    return out;
  }

  /** 구글 중계가 보내는 state는 암호화한 긴 값이라 1,000자를 넘을 수 있다. OAuth 표준에는 길이 상한이 없다. */
  static final int MAX_STATE = 8000;

  /** 인가 요청에서 맞지 않는 칸의 이름. 문제가 없으면 null. */
  private String requestProblem(Map<String, String> q) {
    String state = q.getOrDefault("state", "");
    if (!"code".equals(q.get("response_type"))) return "response_type";
    if (!"S256".equals(q.get("code_challenge_method"))) return "code_challenge_method";
    if (!q.getOrDefault("code_challenge", "").matches("[A-Za-z0-9_-]{43}")) return "code_challenge";
    if (state.isEmpty() || state.length() > MAX_STATE) return "state";
    return knownResource(q.get("resource")) ? null : "resource";
  }

  /** 기록에 남길 자원 주소. 쿼리는 빼고 주소에 쓰는 글자만 200자까지 남긴다. */
  static String loggable(String value) {
    if (value == null) return "(none)";
    String plain = value.replaceAll("[?#].*", "").replaceAll("[^A-Za-z0-9:/._-]", "_");
    return plain.length() > 200 ? plain.substring(0, 200) : plain;
  }

  public Map<String, String> validateAuthorization(Map<String, String> q) {
    enabled();
    String client = q.get("client_id"),
        redirect = q.get("redirect_uri"),
        scope = q.getOrDefault("scope", "");
    var c = db.queryForList("SELECT * FROM mcp_clients WHERE id=?", client);
    if (c.isEmpty()
        || !(CodiAgentConsent.CLIENT.equals(client)
            ? (base() + CodiAgentConsent.CALLBACK).equals(redirect)
            : allowedRedirect(redirect) && json.readTree((String) c.getFirst().get("redirect_uris"))
                .valueStream().anyMatch(n -> redirect.equals(n.asText())))) throw error(400, "invalid_redirect_uri");
    String problem = requestProblem(q);
    if (problem != null) {
      LOG.warn("MCP OAuth authorize rejected reason={} state_length={} resource={}",
          problem, q.getOrDefault("state", "").length(), loggable(q.get("resource")));
      throw error(400, "invalid_request");
    }
    var granted = new ArrayList<String>();
    for (String s : scope.split(" +")) {
      if (s.isBlank()) continue;
      if (!knownScopes().contains(s)) throw error(400, "invalid_scope");
      // 운영 허용 목록 밖의 알려진 scope는 오류 대신 발급 범위에서 뺀다(OAuth는 요청보다 좁게 발급할 수 있다).
      if (scopeAllowed(s)) granted.add(s);
    }
    scope = String.join(" ", granted);
    return Map.of(
        "client_id",
        client,
        "client_name",
        (String) c.getFirst().get("name"),
        "redirect_uri",
        redirect,
        "code_challenge",
        q.get("code_challenge"),
        "resource",
        q.get("resource"),
        "state",
        q.get("state"),
        "scope",
        scope);
  }

  @Transactional
  public String pending(AuthenticatedPrincipal p, Map<String, String> q) {
    if (p == null) throw error(401, "login_required");
    String nonce = random();
    db.update(
        "INSERT INTO mcp_pending(hash,user_id,request_json,expires_at) VALUES (?,?,?,?)",
        hash(nonce),
        p.userId(),
        json.writeValueAsString(validateAuthorization(q)),
        Timestamp.from(Instant.now().plusSeconds(600)));
    return nonce;
  }

  @Transactional
  public String authorize(AuthenticatedPrincipal p, String nonce, Set<String> selected) {
    return authorize(p, nonce, selected, false);
  }

  @Transactional
  public String authorize(
      AuthenticatedPrincipal p, String nonce, Set<String> selected, boolean sensitiveAcknowledged) {
    enabled();
    if (p == null) throw error(401, "login_required");
    boolean sensitive =
        selected.contains("originals:read")
            || selected.contains(STUDIO_PROPOSE)
            || selected.contains(ACADEMY_MOVE_WRITE)
            || selected.contains(STUDENT_ROSTER_READ)
            || selected.contains(EASY_COLLECT_WRITE)
            || selected.contains(CAFE_WRITE)
            || selected.contains(PARENT_NOTICE_DRAFT)
            || selected.contains(DEVICE_CONTROL)
            || selected.contains(INBOX_WRITE)
            || selected.contains(COORD_DRAFT)
            || selected.contains(ACADEMY_MANAGE)
            || selected.contains(ASSISTANT_ROOM_WRITE)
            || "ADMIN".equals(p.role())
                && selected.stream()
                    .anyMatch(
                        s ->
                            !Set.of(
                                    "catalog:read",
                                    "studio:read",
                                    "chart:read",
                                    "grammar:read",
                                    "offline_access")
                                .contains(s));
    if (sensitive && !sensitiveAcknowledged)
      throw error(400, "sensitive_data_acknowledgement_required");
    var rows =
        db.queryForList(
            "SELECT * FROM mcp_pending WHERE hash=? AND user_id=? AND expires_at>? FOR UPDATE",
            hash(nonce),
            p.userId(),
            Timestamp.from(Instant.now()));
    if (rows.isEmpty()) throw error(400, "consent_expired");
    var q = json.readTree((String) rows.getFirst().get("request_json"));
    // 원장이 동의 화면에서 고른 범위를 그대로 발급한다. 요청 scope의 부분집합일 필요는 없다
    // (RFC 6749 §3.3: 요청과 다른 범위를 발급할 수 있고, 토큰 응답의 scope에 실제 범위를 적는다).
    // 이 계정이 허용할 수 있는 범위(운영 허용 목록·역할 포함) 밖이거나 알 수 없는 scope는 거절한다.
    if (selected.isEmpty() || !scopes(p).containsAll(selected)) throw error(400, "invalid_scope");
    String resource = q.path("resource").asText(resource());
    // 지피지기 전용 주소로 온 연결에는 지피지기 범위만 발급한다.
    if (jipijigiResource().equals(resource) && !McpNewstartTools.newstartOnly(selected)) throw error(400, "invalid_scope");
    var user = users.findById(p.userId()).orElseThrow(() -> error(401, "invalid_user"));
    if (!user.getRole().name().equals(p.role())) throw error(401, "reauthenticate");
    if ("TUTOR".equals(p.role()) && (selected.contains(COORD_DRAFT) || selected.contains(EASY_COLLECT_WRITE))) {
      if (easyProvisioning != null) easyProvisioning.ensureForOwner(p.userId());
      if (academyAccess == null || academyAccess.allowedBusinesses(p).isEmpty())
        throw error(403, "owned_academy_business_required");
    }
    String id = UUID.randomUUID().toString(), code = random();
    db.update(
        "INSERT INTO mcp_grants(id,user_id,client_id,credential_stamp,user_role,scopes,expires_at)"
            + " VALUES (?,?,?,?,?,?,?)",
        id,
        p.userId(),
        q.get("client_id").asText(),
        stamps.stampFor(p.userId()),
        p.role(),
        String.join(" ", new TreeSet<>(selected)),
        Timestamp.from(Instant.now().plusSeconds(30L * 86400)));
    db.update(
        "INSERT INTO mcp_codes(hash,grant_id,redirect_uri,challenge,resource,expires_at) VALUES"
            + " (?,?,?,?,?,?)",
        hash(code),
        id,
        q.get("redirect_uri").asText(),
        q.get("code_challenge").asText(),
        resource,
        Timestamp.from(Instant.now().plusSeconds(120)));
    db.update("DELETE FROM mcp_pending WHERE hash=?", hash(nonce));
    audit(
        new Identity(id, p, selected),
        "oauth_consent",
        null,
        sensitive ? "SENSITIVE_ACK" : "ALLOW",
        0);
    return q.get("redirect_uri").asText()
        + "?code="
        + encode(code)
        + "&state="
        + encode(q.get("state").asText())
        + "&iss="
        + encode(base());
  }

  /** 사용자가 동의 화면에서 거절: 대기 요청을 지우고 RFC 6749 access_denied + RFC 9207 iss로 돌려보낸다. */
  @Transactional
  public String deny(AuthenticatedPrincipal p, String nonce) {
    enabled();
    if (p == null) throw error(401, "login_required");
    var rows =
        db.queryForList(
            "SELECT * FROM mcp_pending WHERE hash=? AND user_id=? AND expires_at>? FOR UPDATE",
            hash(nonce),
            p.userId(),
            Timestamp.from(Instant.now()));
    if (rows.isEmpty()) throw error(400, "consent_expired");
    var q = json.readTree((String) rows.getFirst().get("request_json"));
    db.update("DELETE FROM mcp_pending WHERE hash=?", hash(nonce));
    audit(new Identity(null, p, Set.of()), "oauth_consent", null, "USER_DENIED", 0);
    return q.get("redirect_uri").asText()
        + "?error=access_denied&state="
        + encode(q.get("state").asText())
        + "&iss="
        + encode(base());
  }

  /**
   * 토큰 요청의 클라이언트 인증 정리. 우리 클라이언트는 모두 공개 클라이언트(PKCE)라 비밀값을 발급하지 않는다.
   * 비서 앱이 빈 값이나 임의 값을 client_secret(client_secret_post) 또는 Authorization: Basic(client_secret_basic)으로
   * 보내도 그것만으로 거절하지 않고 비밀값은 버린다. Basic에서는 client_id만 읽는다. 양쪽 client_id가 다르면 거절.
   * PKCE·redirect_uri·resource·code와 client 일치 검사는 token()에서 그대로 한다.
   */
  static Map<String, String> publicClientParams(Map<String, String> params, String authorization) {
    var out = new LinkedHashMap<>(params);
    out.remove("client_secret");
    if (authorization == null || !authorization.regionMatches(true, 0, "Basic ", 0, 6)) return out;
    String id;
    try {
      String decoded = new String(Base64.getDecoder().decode(authorization.substring(6).trim()), StandardCharsets.UTF_8);
      int colon = decoded.indexOf(':');
      id = java.net.URLDecoder.decode(colon < 0 ? decoded : decoded.substring(0, colon), StandardCharsets.UTF_8);
    } catch (IllegalArgumentException e) {
      throw error(400, "invalid_client");
    }
    if (id.isBlank() || (out.containsKey("client_id") && !id.equals(out.get("client_id"))))
      throw error(400, "invalid_client");
    out.put("client_id", id);
    return out;
  }

  @Transactional(noRollbackFor = ResponseStatusException.class)
  public Map<String, Object> token(Map<String, String> q) {
    enabled();
    String kind = q.get("grant_type"), grant;
    if ("authorization_code".equals(kind)) {
      var rows =
          db.queryForList(
              "SELECT * FROM mcp_codes WHERE hash=? AND expires_at>? FOR UPDATE",
              hash(q.getOrDefault("code", "")),
              Timestamp.from(Instant.now()));
      if (rows.isEmpty()) throw error(400, "invalid_grant");
      var c = rows.getFirst();
      String verifier = q.getOrDefault("code_verifier", "");
      if (!verifier.matches("[A-Za-z0-9._~-]{43,128}")
          || !constant(challenge(verifier), (String) c.get("challenge"))
          || !Objects.equals(c.get("redirect_uri"), q.get("redirect_uri"))
          || !knownResource(q.get("resource"))
          || !Objects.equals(c.get("resource"), q.get("resource"))) throw error(400, "invalid_grant");
      grant = (String) c.get("grant_id");
      var g = grant(grant);
      if (!Objects.equals(g.get("client_id"), q.get("client_id")))
        throw error(400, "invalid_client");
      db.update("DELETE FROM mcp_codes WHERE hash=?", c.get("hash"));
    } else if ("refresh_token".equals(kind)) {
      var rows =
          db.queryForList(
              "SELECT * FROM mcp_tokens WHERE hash=? FOR UPDATE",
              hash(q.getOrDefault("refresh_token", "")));
      if (rows.isEmpty()) throw error(400, "invalid_grant");
      var t = rows.getFirst();
      grant = (String) t.get("grant_id");
      var g = grant(grant);
      if (!Objects.equals(g.get("client_id"), q.get("client_id"))
          || !knownResource(q.get("resource"))) throw error(400, "invalid_grant");
      if ("USED".equals(t.get("kind"))) {
        db.update("UPDATE mcp_grants SET revoked=TRUE WHERE id=?", grant);
        throw error(400, "invalid_grant");
      }
      if (!"REFRESH".equals(t.get("kind"))
          || ((Timestamp) t.get("expires_at")).toInstant().isBefore(Instant.now()))
        throw error(400, "invalid_grant");
      db.update("UPDATE mcp_tokens SET kind='USED' WHERE hash=?", t.get("hash"));
      db.update(
          "UPDATE mcp_grants SET expires_at=? WHERE id=?",
          Timestamp.from(
              slidingExpiry(((Timestamp) g.get("created_at")).toInstant(), Instant.now())),
          grant);
    } else throw error(400, "unsupported_grant_type");
    Identity identity = identity(grant);
    String access = random();
    db.update(
        "INSERT INTO mcp_tokens VALUES (?,?,?,?)",
        hash(access),
        grant,
        "ACCESS",
        Timestamp.from(Instant.now().plusSeconds(900)));
    Map<String, Object> out =
        new LinkedHashMap<>(
            Map.of(
                "access_token",
                access,
                "token_type",
                "Bearer",
                "expires_in",
                900,
                "scope",
                String.join(" ", new TreeSet<>(identity.scopes()))));
    if (identity.scopes().contains("offline_access")) {
      String refresh = random();
      db.update(
          "INSERT INTO mcp_tokens VALUES (?,?,?,?)",
          hash(refresh),
          grant,
          "REFRESH",
          grant(grant).get("expires_at"));
      out.put("refresh_token", refresh);
    }
    return out;
  }

  private Map<String, Object> grant(String id) {
    return db.queryForList("SELECT * FROM mcp_grants WHERE id=?", id).stream()
        .findFirst()
        .orElseThrow(() -> error(401, "invalid_token"));
  }

  Identity refreshTicketIdentity(String grantId) {
    enabled();
    return identity(grantId);
  }

  private Identity identity(String id) {
    var g = grant(id);
    if (Boolean.TRUE.equals(g.get("revoked"))
        || ((Timestamp) g.get("expires_at")).toInstant().isBefore(Instant.now()))
      throw error(401, "invalid_token");
    long uid = ((Number) g.get("user_id")).longValue();
    var u = users.findById(uid).orElseThrow(() -> error(401, "invalid_token"));
    if (!u.getRole().name().equals(g.get("user_role"))
        || !constant(stamps.stampFor(uid), (String) g.get("credential_stamp")))
      throw error(401, "invalid_token");
    return new Identity(
        id,
        new AuthenticatedPrincipal(
            uid, u.getLoginId(), u.getRole().name(), (String) g.get("credential_stamp")),
        List.of(((String) g.get("scopes")).split(" +")).stream()
            .filter(this::scopeAllowed)
            .filter(s -> actorScopeAllowed(s,
                new AuthenticatedPrincipal(uid, u.getLoginId(), u.getRole().name())))
            .collect(java.util.stream.Collectors.toUnmodifiableSet()));
  }

  /** 작업 열쇠(f2rj_…, 작업마다 서버가 만듦). 연결 주인(관리자) 계정, 범위는 그 계정의 일반 연결과 같다. */
  @org.springframework.beans.factory.annotation.Autowired(required = false)
  private McpWorkerJobTokens jobTokens;

  Identity authenticateWorker(String header) {
    enabled();
    if (jobTokens == null) throw error(401, "invalid_token");
    var grant = jobTokens.verify(header);
    return new Identity(grant.grantKey(), grant.owner(), Set.copyOf(scopes(grant.owner())));
  }

  public Identity authenticate(String header) {
    enabled();
    if (header == null || !header.startsWith("Bearer ") || header.length() > 200)
      throw error(401, "invalid_token");
    var t =
        db.queryForList(
            "SELECT grant_id FROM mcp_tokens WHERE hash=? AND kind='ACCESS' AND expires_at>?",
            hash(header.substring(7)),
            Timestamp.from(Instant.now()));
    if (t.isEmpty()) throw error(401, "invalid_token");
    Identity identity = identity((String) t.getFirst().get("grant_id"));
    touch(identity.grantId(), Instant.now());
    return identity;
  }

  /** 마지막 사용 기록 간격: 연결마다 이 간격 안에서는 다시 쓰지 않는다(호출마다 DB 쓰기를 막는다). */
  static final java.time.Duration LAST_USED_STEP = java.time.Duration.ofMinutes(1);
  private final Map<String, Instant> lastTouched = new java.util.concurrent.ConcurrentHashMap<>();

  /**
   * 바깥 AI가 이 연결의 열쇠로 들어온 때를 mcp_grants.last_used_at에 남긴다. 같은 서버에서는 메모리로, 여러 서버 사이에서는
   * SQL 조건으로 1분에 한 번만 쓴다. expires_at=expires_at은 만료 시각이 같이 바뀌지 않게 한다. 기록 실패는 연결을 막지 않는다(화면의 「마지막 사용」만 늦어진다).
   */
  void touch(String grantId, Instant now) {
    Instant before = lastTouched.get(grantId);
    if (before != null && now.isBefore(before.plus(LAST_USED_STEP))) return;
    lastTouched.put(grantId, now);
    try {
      db.update("UPDATE mcp_grants SET last_used_at=?, expires_at=expires_at WHERE id=? AND (last_used_at IS NULL OR last_used_at<?)",
          Timestamp.from(now), grantId, Timestamp.from(now.minus(LAST_USED_STEP)));
    } catch (org.springframework.dao.DataAccessException e) {
      LOG.warn("MCP last_used_at not recorded type={}", e.getClass().getSimpleName());
    }
  }

  /** 이 계정 연결마다 바깥 AI가 마지막으로 쓴 때. 한 번도 안 쓴 연결은 빠진다. */
  public Map<String, Instant> lastUsedAt(AuthenticatedPrincipal p) {
    if (p == null) throw error(401, "login_required");
    Map<String, Instant> out = new HashMap<>();
    db.query("SELECT id, last_used_at FROM mcp_grants WHERE user_id=? AND last_used_at IS NOT NULL",
        (org.springframework.jdbc.core.RowCallbackHandler) row ->
            out.put(row.getString("id"), row.getTimestamp("last_used_at").toInstant()), p.userId());
    return out;
  }

  public void revoke(String token) {
    enabled();
    db.update(
        "UPDATE mcp_grants SET revoked=TRUE WHERE id IN (SELECT grant_id FROM mcp_tokens WHERE"
            + " hash=?)",
        hash(token));
  }

  public List<McpConnectionStatus> connectionStatus(AuthenticatedPrincipal p) {
    if (p == null) throw error(401, "login_required");
    String stamp = stamps.stampFor(p.userId());
    // 열 끼리 비교는 Java에서 한다: 운영 DB는 users(utf8mb4_unicode_ci)와 mcp_grants(서버 기본)의
    // collation이 달라 SQL에서 비교하면 "Illegal mix of collations" 오류가 난다.
    return db.query("""
        SELECT g.id, c.name, g.created_at, g.expires_at, g.revoked, g.user_role, g.credential_stamp,
            u.role AS account_role
        FROM mcp_grants g JOIN mcp_clients c ON c.id=g.client_id JOIN users u ON u.user_id=g.user_id
        WHERE g.user_id=? ORDER BY g.created_at DESC
        """, (row, index) -> new McpConnectionStatus(row.getString("id"), row.getString("name"),
            disconnected(row.getBoolean("revoked"), row.getString("user_role"),
                row.getString("account_role"), row.getString("credential_stamp"), p.role(), stamp),
            row.getTimestamp("created_at").toInstant(),
            row.getTimestamp("expires_at").toInstant()), p.userId());
  }

  static boolean disconnected(boolean revoked, String grantRole, String currentRole,
      String grantStamp, String principalRole, String currentStamp) {
    return revoked
        || grantRole == null
        || !grantRole.equals(currentRole)
        || !grantRole.equals(principalRole)
        || grantStamp == null
        || !grantStamp.equals(currentStamp);
  }

  public List<Map<String, Object>> connections(AuthenticatedPrincipal p) {
    if (p == null) throw error(401, "login_required");
    return db.queryForList(
        "SELECT g.id,c.name,g.scopes,g.expires_at,g.revoked,g.created_at FROM mcp_grants g JOIN"
            + " mcp_clients c ON c.id=g.client_id WHERE g.user_id=? ORDER BY g.created_at DESC"
            + " LIMIT 100",
        p.userId());
  }

  public void disconnect(AuthenticatedPrincipal p, String id) {
    if (p == null) throw error(401, "login_required");
    db.update("UPDATE mcp_grants SET revoked=TRUE WHERE id=? AND user_id=?", id, p.userId());
    audit(new Identity(id, p, Set.of()), "oauth_revoke", null, "ALLOW", 0);
  }

  /**
   * 「모든 연결 끊기」: 이 원장의 바깥 AI 연결(OAuth grant)을 모두 폐기한다. 코디 앱 내부 연결(client_id=f2r-codi-agent)은
   * 바깥 비서가 아니므로 남긴다. 끊은 개수.
   */
  public int disconnectAll(AuthenticatedPrincipal p) {
    if (p == null) throw error(401, "login_required");
    var ids = db.queryForList("SELECT id FROM mcp_grants WHERE user_id=? AND revoked=FALSE AND client_id<>?",
        String.class, p.userId(), CodiAgentConsent.CLIENT);
    int count = 0;
    for (String id : ids) {
      if (db.update("UPDATE mcp_grants SET revoked=TRUE WHERE id=? AND user_id=? AND revoked=FALSE", id, p.userId()) > 0) {
        count++;
        audit(new Identity(id, p, Set.of()), "oauth_revoke_all", null, "ALLOW", 0);
      }
    }
    return count;
  }

  public void audit(Identity i, String tool, String endpoint, String outcome, long ms) {
    db.update(
        "INSERT INTO mcp_audit(grant_id,user_id,tool,endpoint_id,outcome,duration_ms) VALUES"
            + " (?,?,?,?,?,?)",
        i == null ? null : i.grantId(),
        i == null ? null : i.principal().userId(),
        tool,
        endpoint,
        outcome,
        ms);
  }

  /**
   * 등록 client 이름(예: ChatGPT). 클라이언트가 스스로 신고한 값이며 모델 추론의 증명은 아니다.
   * 원장·코디를 사칭하는 이름(예전에 등록된 것 포함)은 「MCP client」로 보인다.
   */
  public String clientName(String grantId) {
    return db
        .query(
            "SELECT c.name FROM mcp_grants g JOIN mcp_clients c ON c.id=g.client_id WHERE g.id=?",
            (rs, n) -> rs.getString(1),
            grantId)
        .stream()
        .findFirst()
        .filter(name -> !AssistantRoomService.reservedIdentity(name))
        .orElse("MCP client");
  }

  /** 이 연결(grant)이 코디 앱 내부 연결(client_id=f2r-codi-agent)인가. 클라이언트 이름이 아닌 등록 id로 판단한다. */
  public boolean codiGrant(String grantId) {
    return grantId != null && db != null
        && db.query("SELECT client_id FROM mcp_grants WHERE id=?", (rs, n) -> rs.getString(1), grantId)
            .stream().anyMatch(CodiAgentConsent.CLIENT::equals);
  }

  /** Muse(Meta AI) 사용자 지정 커넥터의 고정 client id(V1215). */
  static final String MUSE_CLIENT = "f2r-meta-ai";

  /** 이 연결이 원장이 연결한 뮤즈인가. 스스로 신고한 이름이 아니라 등록 id로 판단한다. */
  /** 코디 앱 대화가 스스로 이은 연결인가. */
  boolean appGrant(String grantId) {
    return issuedTo(grantId, CodiAgentConsent.CLIENT);
  }

  public boolean museGrant(String grantId) {
    return issuedTo(grantId, MUSE_CLIENT);
  }

  private boolean issuedTo(String grantId, String client) {
    return grantId != null && db != null
        && db.query("SELECT client_id FROM mcp_grants WHERE id=?", (rs, n) -> rs.getString(1), grantId)
            .stream().anyMatch(client::equals);
  }

  public List<Map<String, Object>> history(Identity i) {
    var rows = db.queryForList(
        "SELECT id,tool,endpoint_id,outcome,duration_ms,created_at FROM mcp_audit WHERE user_id=?"
            + " ORDER BY id DESC LIMIT 100",
        i.principal().userId());
    rows.forEach(row -> row.put("created_at", kst(row.get("created_at"))));
    return rows;
  }

  /** 기록 시각을 한국 시간(+09:00)으로 보인다(원장 2026-12-16 「AWS 세계표준시 대신 한국 시간」). 서버 저장값은 그대로. */
  static Object kst(Object at) {
    if (!(at instanceof java.sql.Timestamp t)) return at;
    return t.toInstant().atZone(f2r.tutor_solution.private_tutor_solution_back.config.KstTime.ZONE)
        .toOffsetDateTime().withNano(0).toString();
  }

  static boolean constant(String a, String b) {
    return a != null
        && b != null
        && MessageDigest.isEqual(
            a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
  }

  static String encode(String s) {
    return java.net.URLEncoder.encode(s, StandardCharsets.UTF_8);
  }
}
