package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultRules.FileIn;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultService.Owner;
import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpConnectionStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpOAuth;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** 「코디 금고」 금고 API. 학원은 서버가 CodiAppAccess로 고른다. 응답에는 값이 없다(메타만). */
@RestController
@RequestMapping("/api/codi/vault")
@PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
class CodiVaultController {
  private final CodiAppAccess access;
  private final CodiVaultService vault;
  private final CodiVaultMemoryService memory;
  private final CodiVaultApprovalService approvals;
  private final CodiVaultLogins logins;
  private final McpOAuth oauth;
  private final List<String> origins;

  CodiVaultController(CodiAppAccess access, CodiVaultService vault, CodiVaultMemoryService memory,
      CodiVaultApprovalService approvals, CodiVaultLogins logins, McpOAuth oauth,
      @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}") List<String> origins) {
    this.access = access;
    this.vault = vault;
    this.memory = memory;
    this.approvals = approvals;
    this.logins = logins;
    this.oauth = oauth;
    this.origins = origins;
  }

  @ModelAttribute(name = "owner", binding = false)
  Owner owner(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request,
      HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    if (!request.getMethod().equals("GET") && !origins.contains(Objects.toString(request.getHeader("Origin"), ""))) {
      throw new AccessDeniedException("코디 화면에서 다시 시도해 주세요.");
    }
    return new Owner(access.requireAcademy(principal), principal.userId());
  }

  record LgKeyInput(String pat) {
    @Override public String toString() { return "LgKeyInput[redacted]"; }
  }

  @PutMapping("/lg-thinq")
  @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
  void lgKey(@ModelAttribute(name = "owner", binding = false) Owner owner, @RequestBody LgKeyInput input) {
    vault.saveLgKey(owner, input.pat());
  }

  record SwitchInput(Boolean password, Boolean card, Boolean certificate) {}

  record PasswordInput(String label, String loginId, String password, String site) {}

  record CardInput(String label, String number, String expiry) {}

  record DeviceInput(String name) {}

  record ProfileInput(String field, String value, String itemId, String label) {}

  record SiteInput(String site, Boolean keepLogin) {}

  record OfferAnswer(String site, String answer) {}

  record Decision(String decision) {}

  @GetMapping
  CodiVaultService.Overview overview(@ModelAttribute(name = "owner", binding = false) Owner owner) {
    return vault.overview(owner);
  }

  /** 「코디 금고 화면 하나」: 사이트마다 코디가 들어가는 방법 한 줄씩. 값은 없다. */
  @GetMapping("/logins")
  List<CodiVaultLogins.Row> logins(@ModelAttribute(name = "owner", binding = false) Owner owner,
      @AuthenticationPrincipal AuthenticatedPrincipal principal) {
    return logins.rows(owner, connections(oauth.connectionStatus(principal), oauth.lastUsedAt(principal), Instant.now(),
        oauth::codiGrant));
  }

  /** 살아 있는 바깥 AI 연결만. 끊긴 것과 코디 앱 자신의 연결은 뺀다. lastUsed: 연결 id → 마지막으로 쓴 때(안 쓴 연결은 없음). */
  static List<CodiVaultLogins.Connection> connections(List<McpConnectionStatus> all, Map<String, Instant> lastUsed,
      Instant now, java.util.function.Predicate<String> codiGrant) {
    return all.stream()
        .filter(c -> !c.displayAt(now).label().equals("끊김") && !codiGrant.test(c.id()))
        .map(c -> new CodiVaultLogins.Connection(c.id(), c.name(),
            LocalDateTime.ofInstant(c.created_at(), KstTime.ZONE),
            lastUsed.containsKey(c.id()) ? LocalDateTime.ofInstant(lastUsed.get(c.id()), KstTime.ZONE) : null,
            c.displayAt(now).reconnect()))
        .toList();
  }

  @PutMapping("/settings")
  CodiVaultService.Switches settings(@ModelAttribute(name = "owner", binding = false) Owner owner,
      @RequestBody SwitchInput in) {
    return vault.updateSwitches(owner, in.password(), in.card(), in.certificate());
  }

  @PostMapping("/passwords")
  CodiVaultService.ItemView password(@ModelAttribute(name = "owner", binding = false) Owner owner,
      @RequestBody PasswordInput in) {
    return vault.savePassword(owner, in.label(), in.loginId(), in.password(), in.site());
  }

  @PostMapping("/cards")
  CodiVaultService.ItemView card(@ModelAttribute(name = "owner", binding = false) Owner owner, @RequestBody CardInput in) {
    return vault.saveCard(owner, in.label(), in.number(), in.expiry());
  }

  @PostMapping(value = "/certificates", consumes = "multipart/form-data")
  CodiVaultService.ItemView certificate(@ModelAttribute(name = "owner", binding = false) Owner owner,
      @RequestParam String label, @RequestParam String password, @RequestParam(required = false) String site,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expiresOn,
      @RequestParam("files") List<MultipartFile> files) {
    List<FileIn> in = new ArrayList<>();
    for (MultipartFile f : files == null ? List.<MultipartFile>of() : files) {
      if (f.getSize() > CodiVaultRules.MAX_FILE_BYTES) throw new IllegalArgumentException("인증서 파일 하나는 256KB 이하여야 합니다.");
      try {
        in.add(new FileIn(f.getOriginalFilename(), f.getBytes()));
      } catch (IOException e) {
        throw new UncheckedIOException("인증서 파일을 읽지 못했습니다.", e);
      }
    }
    return vault.saveCertificate(owner, label, password, expiresOn, in, site);
  }

  @DeleteMapping("/items/{id}")
  void delete(@ModelAttribute(name = "owner", binding = false) Owner owner, @PathVariable String id) {
    vault.delete(owner, id);
  }

  /** 전체 삭제. 실수 방지로 confirm=ALL 이 있어야 한다. */
  @DeleteMapping
  Map<String, Object> deleteAll(@ModelAttribute(name = "owner", binding = false) Owner owner,
      @RequestParam(defaultValue = "") String confirm) {
    if (!"ALL".equals(confirm)) throw new IllegalArgumentException("전체 삭제는 confirm=ALL 로 확인해 주세요.");
    return Map.of("deleted", vault.deleteAll(owner));
  }

  @GetMapping("/events")
  List<CodiVaultService.EventView> events(@ModelAttribute(name = "owner", binding = false) Owner owner) {
    return vault.events(owner);
  }

  /** 코디(Claude)에 넘겨도 되는 메타와 만료 알림. 값은 없다. */
  @GetMapping("/facts")
  Map<String, Object> facts(@ModelAttribute(name = "owner", binding = false) Owner owner) {
    return Map.of("facts", vault.codiFacts(owner.academyId()), "alerts", vault.alerts(owner.academyId()));
  }

  // ───── 내 정보·로그인 유지·저장 제안 (값은 응답에 없다) ─────

  @GetMapping("/memory")
  CodiVaultMemoryService.Memory memory(@ModelAttribute(name = "owner", binding = false) Owner owner) {
    return memory.memory(owner);
  }

  /** 덮어쓰기 저장. 한 칸짜리는 같은 칸을 바꾸고, 배송지는 itemId가 없으면 새로 더한다. */
  @PutMapping("/profile")
  CodiVaultMemoryService.ProfileValue profile(@ModelAttribute(name = "owner", binding = false) Owner owner,
      @RequestBody ProfileInput in) {
    return memory.saveProfile(owner, in.field(), in.value(), in.itemId(), in.label());
  }

  @PutMapping("/sites")
  CodiVaultMemoryService.SiteView site(@ModelAttribute(name = "owner", binding = false) Owner owner,
      @RequestBody SiteInput in) {
    if (in.keepLogin() == null) throw new IllegalArgumentException("keepLogin을 적어 주세요.");
    return memory.setKeepLogin(owner, in.site(), in.keepLogin());
  }

  @DeleteMapping("/sessions")
  void deleteSession(@ModelAttribute(name = "owner", binding = false) Owner owner, @RequestParam String site) {
    memory.deleteSession(owner, site);
  }

  /** 「다음부터 코디가 로그인할까요?」 — 한 번 돌려준 제안은 다시 오지 않는다(그래서 GET이 아닌 POST). */
  @PostMapping("/offers/take")
  List<CodiVaultMemoryService.Offer> takeOffers(@ModelAttribute(name = "owner", binding = false) Owner owner) {
    return memory.takeOffers(owner);
  }

  @PostMapping("/offers")
  CodiVaultMemoryService.SiteView answerOffer(@ModelAttribute(name = "owner", binding = false) Owner owner,
      @RequestBody OfferAnswer in) {
    return memory.answerOffer(owner, in.site(), in.answer());
  }

  // ───── 승인 한 번 (홈택스·카드사·인증서) ─────

  /** 코디 앱 [승인]/[거절] 카드. needsBiometric이면 앱이 지문·얼굴 확인 뒤 보낸다. */
  @GetMapping("/approvals/pending")
  List<CodiVaultApprovalService.ApprovalView> pendingApprovals(
      @ModelAttribute(name = "owner", binding = false) Owner owner) {
    return approvals.pending(owner);
  }

  @PostMapping("/approvals/{id}")
  CodiVaultApprovalService.ApprovalView decide(@ModelAttribute(name = "owner", binding = false) Owner owner,
      @PathVariable String id, @RequestBody Decision in) {
    return approvals.decide(owner, id, in.decision());
  }

  /** 승인 기록(언제·어느 사이트·무슨 목적·자동 여부). */
  @GetMapping("/approvals")
  List<CodiVaultApprovalService.ApprovalView> approvalHistory(
      @ModelAttribute(name = "owner", binding = false) Owner owner) {
    return approvals.history(owner);
  }

  @PostMapping("/devices")
  CodiVaultService.IssuedDevice addDevice(@ModelAttribute(name = "owner", binding = false) Owner owner,
      @RequestBody DeviceInput in) {
    return vault.issueDevice(owner, in.name());
  }

  @DeleteMapping("/devices/{id}")
  void removeDevice(@ModelAttribute(name = "owner", binding = false) Owner owner, @PathVariable String id) {
    vault.revokeDevice(owner, id);
  }
}
