package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * 「내 폰 연결」 화면과 API. 모든 코디 사용자가 자기 계정에 자기 휴대폰 한 대를 연결한다(다른 사람 것은 보이지도 않는다).
 * 관리자 전체 스위치는 /api/admin/phone-portal/switch(관리자만, SecurityConfig의 /api/admin/**).
 */
@Controller
class PhonePortalController {
  /**
   * 설치 주소 기본값: 오픈소스 원본의 공식 릴리스(Play 스토어에 없음, 2026-12-12 확인).
   * 「코디 도우미」 포크를 공개 배포하면 codi.phone-portal.install-url(Play 페이지 또는 포크 릴리스)로 바꾼다.
   */
  static final String OFFICIAL_RELEASE = "https://github.com/droidrun/mobilerun-portal/releases/latest";

  private final PhonePortalAccess access;
  private final PhoneScreenshots screenshots;
  private final List<String> origins;
  private final String publicUrl;
  private final String installOverride;
  private final Map<String, Object> helperLatest;

  PhonePortalController(PhonePortalAccess access, PhoneScreenshots screenshots,
      @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}") List<String> origins,
      @Value("${codi.phone-portal.public-url:}") String publicUrl,
      @Value("${codi.phone-portal.install-url:}") String installUrl,
      @Value("${codi.phone-portal.helper-latest.version-code:0}") long helperLatestCode,
      @Value("${codi.phone-portal.helper-latest.version-name:}") String helperLatestName) {
    this.access = access;
    this.screenshots = screenshots;
    this.origins = origins;
    this.publicUrl = publicUrl == null ? "" : publicUrl.strip();
    this.installOverride = installUrl == null ? "" : installUrl.strip();
    this.helperLatest = helperLatest(helperLatestCode, helperLatestName);
  }

  /**
   * 코디 도우미 최신 판 {versionCode, versionName}(원장 2026-12-13, 「도우미 업데이트」 카드). 도우미 릴리스 때 설정값으로 올린다.
   * 판 번호가 없거나 이름이 판 꼴(숫자.숫자…)이 아니면 null — 화면은 카드를 띄우지 않는다(잘못된 값으로 업데이트를 조르지 않게).
   */
  static Map<String, Object> helperLatest(long versionCode, String versionName) {
    String name = versionName == null ? "" : versionName.strip();
    if (versionCode <= 0 || !name.matches("\\d+(\\.\\d+){1,3}")) return null;
    return Map.of("versionCode", versionCode, "versionName", name);
  }

  Map<String, Object> helperLatest() {
    return helperLatest;
  }

  @GetMapping("/codi/phone")
  String page(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response, Model model) {
    response.setHeader("Cache-Control", "no-store");
    model.addAttribute("installUrl", installUrl());
    model.addAttribute("fromPlay", installUrl().startsWith("https://play.google.com/"));
    model.addAttribute("canTake", principal != null && java.util.Set.of("ADMIN", "TUTOR").contains(principal.role()));
    return "codi_phone";
  }

  String installUrl() {
    return installOverride.isEmpty() ? OFFICIAL_RELEASE : installOverride;
  }

  /** 휴대폰 앱에 넣을 주소: 설정값이 있으면 그 값, 없으면 지금 접속한 주소의 wss 판. */
  String socketUrl(HttpServletRequest request) {
    if (!publicUrl.isEmpty()) return publicUrl;
    String scheme = "https".equalsIgnoreCase(request.getScheme()) ? "wss" : "ws";
    int port = request.getServerPort();
    boolean defaultPort = port <= 0 || port == 80 || port == 443;
    return scheme + "://" + request.getServerName() + (defaultPort ? "" : ":" + port) + PhonePortalSocket.PATH;
  }

  private void sameSite(HttpServletRequest request) {
    if (!origins.contains(Objects.toString(request.getHeader("Origin"), "")))
      throw new AccessDeniedException("코디 화면에서 다시 시도해 주세요.");
  }

  private Map<String, Object> view(long userId, HttpServletRequest request) {
    var status = access.status(userId);
    var body = new LinkedHashMap<String, Object>();
    body.put("available", status.available());
    body.put("connected", status.issued());
    body.put("enabled", status.enabled());
    body.put("online", status.online());
    // 연결(🟢)과 따로: 휴대폰 「코디 도우미」의 화면 조작 권한(접근성). on · off · not_running · unknown.
    body.put("accessibility", status.online() ? access.accessibility(userId) : PhonePortalAccess.A11Y_UNKNOWN);
    body.put("reconnecting", access.reconnecting(status));
    body.put("tokenHint", status.tokenHint());
    body.put("lastSeen", status.lastSeen() == null ? null : status.lastSeen().toString());
    body.put("url", socketUrl(request));
    body.put("installUrl", installUrl());
    body.put("helperLatest", helperLatest);
    return body;
  }

  /**
   * 코디 대화 화면의 「코디 도우미 설치하고 연결」 카드용. 연결 전이면 늘 show, 열쇠는 있는데 휴대폰이 접속해 있지 않으면 휴대폰 작업이
   * 막 필요했을 때(needed)만 show. reason=new(처음 연결)|offline(다시 잇기). resume=연결 뒤 이어서 할 목표(한 번만, 없으면 null).
   * reconnecting=방금까지 붙어 있던 도우미가 스스로 다시 붙는 중(카드는 「다시 연결 중」으로 보이고 붙으면 저절로 닫힌다).
   * reason=accessibility: 연결은 돼 있는데 화면 조작 권한(접근성)이 꺼짐 → 「켜기」 카드(켜지면 저절로 닫히고 하던 일을 잇는다).
   */
  @GetMapping("/api/codi/phone/offer")
  @ResponseBody
  ResponseEntity<Map<String, Object>> offer(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
    var status = access.status(principal.userId());
    boolean needed = access.takeNeeded(principal.userId());
    boolean offline = status.issued() && !status.online();
    String accessibility = status.online() ? access.accessibility(principal.userId()) : PhonePortalAccess.A11Y_UNKNOWN;
    boolean a11yBlocked = status.available() && PhonePortalAccess.accessibilityBlocked(accessibility);
    var body = new LinkedHashMap<String, Object>();
    body.put("show", status.available() && (!status.issued() || (needed && offline) || a11yBlocked));
    body.put("needed", needed);
    body.put("reason", a11yBlocked ? "accessibility" : status.issued() ? "offline" : "new");
    body.put("accessibility", accessibility);
    body.put("reconnecting", access.reconnecting(status));
    body.put("resume", needed ? access.takeResume(principal.userId()) : null);
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
  }

  @GetMapping("/api/codi/phone")
  @ResponseBody
  ResponseEntity<Map<String, Object>> status(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      HttpServletRequest request) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(view(principal.userId(), request));
  }

  record TokenInput(Boolean consent) {}

  /** 동의 뒤 열쇠 발급. 열쇠 글은 이 응답에서 한 번만 나온다. */
  @PostMapping("/api/codi/phone/token")
  @ResponseBody
  ResponseEntity<Map<String, Object>> issue(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      HttpServletRequest request, @RequestBody TokenInput input) {
    sameSite(request);
    PhonePortalAccess.Issued issued;
    try {
      issued = access.issue(principal.userId(), input != null && Boolean.TRUE.equals(input.consent()));
    } catch (IllegalArgumentException missingConsent) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "먼저 내용을 읽고 동의해 주세요.");
    } catch (IllegalStateException off) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "휴대폰 조작이 지금 꺼져 있어요.");
    }
    var body = view(principal.userId(), request);
    body.put("token", issued.token());
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
  }

  /** 「연결 끊기」. */
  @DeleteMapping("/api/codi/phone")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void revoke(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request) {
    sameSite(request);
    access.revoke(principal.userId());
  }

  record SwitchInput(boolean enabled) {}

  /** 본인 스위치(끄면 휴대폰 접속을 받지 않는다). */
  @PutMapping("/api/codi/phone/enabled")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void enable(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request,
      @RequestBody SwitchInput input) {
    sameSite(request);
    access.setEnabled(principal.userId(), input.enabled());
  }

  /** 가린 화면 사진(본인 것, 24시간). */
  @GetMapping("/api/codi/phone/screens/{id}")
  ResponseEntity<byte[]> screen(@AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable String id) {
    if (!id.matches("[0-9a-f-]{36}")) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return screenshots.read(principal.userId(), id)
        .map(bytes -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.IMAGE_JPEG).body(bytes))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
  }

  @GetMapping("/api/admin/phone-portal/switch")
  @ResponseBody
  Map<String, Object> globalSwitch() {
    return Map.of("enabled", access.globalEnabled());
  }

  @PutMapping("/api/admin/phone-portal/switch")
  @ResponseBody
  Map<String, Object> setGlobalSwitch(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request,
      @RequestBody SwitchInput input) {
    sameSite(request);
    if (!"ADMIN".equals(principal.role())) throw new AccessDeniedException("관리자만 바꿀 수 있어요.");
    access.setGlobal(principal.userId(), input.enabled());
    return Map.of("enabled", access.globalEnabled());
  }
}
