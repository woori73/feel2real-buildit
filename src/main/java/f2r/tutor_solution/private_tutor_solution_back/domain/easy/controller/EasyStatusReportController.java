package f2r.tutor_solution.private_tutor_solution_back.domain.easy.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyStatusReport;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 「2월 면세사업자 신고」 준비 화면의 자료. 사업체 권한은 서비스가 확인한다. */
@RestController
@RequestMapping("/api/tutor/easy/status-report")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'TUTOR')")
public class EasyStatusReportController {
  private final EasyStatusReport reports;

  @GetMapping
  public EasyStatusReport.Report read(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam Long businessId, @RequestParam(required = false) Integer year) {
    return reports.read(principal, businessId, year);
  }

  @PutMapping
  public EasyStatusReport.Report save(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam Long businessId, @RequestParam(required = false) Integer year,
      @RequestBody EasyStatusReport.Answers answers) {
    return reports.save(principal, businessId, year, answers);
  }
}
