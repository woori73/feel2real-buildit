package f2r.tutor_solution.private_tutor_solution_back.domain.easy.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.LedgerCollectService;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 「장부 수집」 화면의 자료. 사업체 권한은 서비스가 확인한다. */
@RestController
@RequestMapping("/api/tutor/easy/ledger-collect")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'TUTOR')")
public class LedgerCollectController {
  private final LedgerCollectService collect;

  @GetMapping
  public List<LedgerCollectService.Status> status(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
    return collect.status(principal);
  }

  @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public Map<String, Object> preview(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam long businessId, @RequestPart("file") MultipartFile file) throws IOException {
    return collect.preview(principal, businessId, file.getBytes(), file.getOriginalFilename());
  }

  @PostMapping(value = "/save", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public Map<String, Object> save(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam long businessId, @RequestParam int count, @RequestParam long netTotal,
      @RequestPart("file") MultipartFile file) throws IOException {
    return collect.save(principal, businessId, file.getBytes(), file.getOriginalFilename(), count, netTotal);
  }
}
