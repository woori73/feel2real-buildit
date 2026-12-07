package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultRules.FileIn;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultService.Owner;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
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

/** 「코디 기억 설정」 금고 API. 학원은 서버가 CodiAppAccess로 고른다. 응답에는 값이 없다(메타만). */
@RestController
@RequestMapping("/api/codi/vault")
@PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
class CodiVaultController {
  private final CodiAppAccess access;
  private final CodiVaultService vault;
  private final List<String> origins;

  CodiVaultController(CodiAppAccess access, CodiVaultService vault,
      @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}") List<String> origins) {
    this.access = access;
    this.vault = vault;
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

  record SwitchInput(Boolean password, Boolean card, Boolean certificate) {}

  record PasswordInput(String label, String loginId, String password) {}

  record CardInput(String label, String number, String expiry) {}

  record DeviceInput(String name) {}

  @GetMapping
  CodiVaultService.Overview overview(@ModelAttribute(name = "owner", binding = false) Owner owner) {
    return vault.overview(owner);
  }

  @PutMapping("/settings")
  CodiVaultService.Switches settings(@ModelAttribute(name = "owner", binding = false) Owner owner,
      @RequestBody SwitchInput in) {
    return vault.updateSwitches(owner, in.password(), in.card(), in.certificate());
  }

  @PostMapping("/passwords")
  CodiVaultService.ItemView password(@ModelAttribute(name = "owner", binding = false) Owner owner,
      @RequestBody PasswordInput in) {
    return vault.savePassword(owner, in.label(), in.loginId(), in.password());
  }

  @PostMapping("/cards")
  CodiVaultService.ItemView card(@ModelAttribute(name = "owner", binding = false) Owner owner, @RequestBody CardInput in) {
    return vault.saveCard(owner, in.label(), in.number(), in.expiry());
  }

  @PostMapping(value = "/certificates", consumes = "multipart/form-data")
  CodiVaultService.ItemView certificate(@ModelAttribute(name = "owner", binding = false) Owner owner,
      @RequestParam String label, @RequestParam String password,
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
    return vault.saveCertificate(owner, label, password, expiresOn, in);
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
