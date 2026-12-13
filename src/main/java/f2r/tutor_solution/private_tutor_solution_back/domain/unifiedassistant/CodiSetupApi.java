package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantCatalog;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneAiChannelStore;
import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneAiChannels;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.oauth.NaverBillingReauth;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/dashboard/codi-setup")
@PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
class CodiSetupApi {
  private final CodiAppAccess access;
  private final CodiFirstSetup setup;
  private final NaverBillingReauth naverReauth;
  private final PhoneAiChannels aiChannels;
  private final AssistantCatalog catalog;
  private final CodiDisconnectAll disconnectAll;
  @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins;

  @ModelAttribute(name = "owner", binding = false)
  AuthenticatedPrincipal owner(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request,
      HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    if (!request.getMethod().equals("GET") && !origins.contains(java.util.Objects.toString(request.getHeader("Origin"), "")))
      throw new AccessDeniedException("원장 화면에서 다시 시도해 주세요.");
    return principal.forCodiAcademy(access.requireAcademy(principal));
  }
  @GetMapping
  CodiFirstSetup.Details details(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner) { return setup.details(owner); }

  @GetMapping("/billing-account/reauth")
  Map<String, Boolean> billingReauth(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner,
      HttpServletRequest request) {
    return Map.of("verified", naverReauth.recentlyVerified(request, owner.userId()));
  }

  @PostMapping("/later")
  void later(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner, HttpServletResponse response, HttpServletRequest request) {
    response.addHeader("Set-Cookie", ResponseCookie.from("codi_setup_later", owner.userId() + "-" + owner.codiAcademyId())
        .httpOnly(true).secure(request.isSecure()).sameSite("Lax").path("/codi").maxAge(java.time.Duration.ofDays(365)).build().toString());
  }

  @PutMapping("/profile")
  void profile(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner, @RequestBody CodiFirstSetup.ProfileInput data) {
    setup.saveProfile(owner, data);
  }
  @PutMapping("/billing-account")
  void requestBillingAccount(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner,
      @RequestBody CodiFirstSetup.AccountChange input, HttpServletRequest request) {
    setup.requestBillingAccount(owner, input, naverReauth.recentlyVerified(request, owner.userId()));
  }

  @DeleteMapping("/billing-account")
  void cancelBillingAccount(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner) {
    setup.cancelBillingAccount(owner);
  }

  @PostMapping("/classes")
  void addClass(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner, @RequestBody CodiFirstSetup.ClassInput data) { setup.saveClass(owner, null, data); }
  @PutMapping("/classes/{id}")
  void editClass(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner, @PathVariable long id, @RequestBody CodiFirstSetup.ClassInput data) {
    setup.saveClass(owner, id, data);
  }
  @DeleteMapping("/classes/{id}")
  void removeClass(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner, @PathVariable long id) { setup.removeClass(owner, id); }

  @PostMapping("/imports")
  Map<String,Object> preview(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner, @RequestBody JsonNode body) {
    return setup.preview(owner, body.path("requestId").asText(""), body);
  }
  record Confirmation(String planHash) {}
  @PostMapping("/imports/{id}/confirm")
  Map<String,Object> confirm(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner, @PathVariable String id, @RequestBody Confirmation body) {
    return setup.confirm(owner, id, body.planHash(), false);
  }
  @PostMapping("/imports/{id}/undo")
  Map<String,Object> undo(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner, @PathVariable String id) {
    return setup.confirm(owner, id, null, true);
  }
  @GetMapping("/students/withdrawn-cleanup")
  CodiFirstSetup.WithdrawnPreview previewWithdrawnCleanup(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner) {
    return setup.previewWithdrawnCleanup(owner);
  }
  @PostMapping("/students/withdrawn-cleanup")
  Map<String,Integer> confirmWithdrawnCleanup(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner,
      @RequestBody Confirmation body) {
    return Map.of("releasedAssignments", setup.confirmWithdrawnCleanup(owner, body.planHash()));
  }
  @PutMapping("/students/{id}")
  void edit(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner, @PathVariable long id, @RequestBody CodiFirstSetup.StudentEdit edit) {
    setup.editStudent(owner, id, edit, false);
  }
  @PostMapping("/students/{id}/withdraw")
  void withdraw(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner, @PathVariable long id) { setup.editStudent(owner, id, null, true); }

  /* ---------- 허용한 AI 채널(원장 결정 B안): 여기 있는 채널에는 코디 휴대폰 손이 질문을 승인 없이 보낸다 ---------- */

  record AiChannelInput(String appPackage, String channelName) {}
  record AiChannelView(long id, String appPackage, String appName, String channelName) {}
  record AiApp(String name, String androidPackage) {}
  record AiChannels(List<AiChannelView> channels, List<AiApp> apps) {}

  /** 이 원장·학원의 허용 채널 + 앱 고르기 목록(코디가 아는 비서 앱 중 안드로이드 패키지가 있는 것). */
  @GetMapping("/ai-channels")
  AiChannels aiChannels(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner) {
    var apps = catalog.entries().stream().filter(e -> e.androidPackage() != null)
        .map(e -> new AiApp(e.name(), e.androidPackage())).toList();
    var rows = aiChannels.list(owner.userId(), owner.codiAcademyId()).stream().map(r -> view(r, apps)).toList();
    return new AiChannels(rows, apps);
  }

  @PostMapping("/ai-channels")
  AiChannelView addAiChannel(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner,
      @RequestBody AiChannelInput input) {
    var apps = catalog.entries().stream().filter(e -> e.androidPackage() != null)
        .map(e -> new AiApp(e.name(), e.androidPackage())).toList();
    return view(aiChannels.add(owner.userId(), owner.codiAcademyId(), input.appPackage(), input.channelName()), apps);
  }

  @DeleteMapping("/ai-channels/{id}")
  void removeAiChannel(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner, @PathVariable long id) {
    aiChannels.remove(owner.userId(), owner.codiAcademyId(), id);
  }

  /** 「모든 연결 끊기」: 화면에서 확인 창을 거친 뒤 부른다. 바깥 AI 연결·비서방 링크·내 폰 연결 열쇠를 끊고 개수를 돌려준다. */
  @PostMapping("/disconnect-all")
  CodiDisconnectAll.Result disconnectAll(@ModelAttribute(name = "owner", binding = false) AuthenticatedPrincipal owner) {
    return disconnectAll.run(owner);
  }

  private static AiChannelView view(PhoneAiChannelStore.Row row, List<AiApp> apps) {
    String name = apps.stream().filter(a -> a.androidPackage().equals(row.appPackage())).map(AiApp::name).findFirst().orElse(null);
    return new AiChannelView(row.id(), row.appPackage(), name, row.channelName());
  }

  @ExceptionHandler(CodiFirstSetup.BillingReauthRequired.class)
  @ResponseStatus(HttpStatus.FORBIDDEN)
  Map<String, String> verifyBillingAccount(CodiFirstSetup.BillingReauthRequired error) {
    return Map.of("message", error.getMessage());
  }

  @ExceptionHandler(IllegalArgumentException.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  Map<String,String> invalid() { return Map.of("message", "입력한 값과 명단을 확인해 주세요."); }
  @ExceptionHandler(IllegalStateException.class)
  @ResponseStatus(HttpStatus.CONFLICT)
  Map<String,String> conflict(IllegalStateException e) { return Map.of("message", e.getMessage()); }
}
