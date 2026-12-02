package f2r.tutor_solution.private_tutor_solution_back.domain.easy.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLedgerAutopilot;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTaxGrade;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/tutor/easy")
@RequiredArgsConstructor
public class EasyLedgerOptionsController {

  private final EasyTutorAccessService access;
  private final EasyLedgerAutopilot ledger;
  private final EasyTaxGrade taxGrade;

  @GetMapping("/ledger-status")
  public Map<String, Object> status(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam long businessId, @RequestParam String month) {
    var business = access.requireAllowedBusiness(principal, businessId);
    var range = YearMonth.parse(month);
    long count = ledger.count(businessId, range.atDay(1), range.atEndOfMonth());
    var tax = taxGrade.assess(businessId, LocalDate.now(EasyTaxGrade.SEOUL));
    return Map.of("questions", count, "taxGrade", tax.label(), "accountantRequired", tax.accountantRequired(),
        "partnerInterest", business.isTaxPartnerInterest(), "autoLedger", business.isAutoLedger());
  }

  @PostMapping("/tax-partner-interest")
  @Transactional
  public Map<String, Object> expressInterest(@AuthenticationPrincipal AuthenticatedPrincipal principal,
      @RequestParam long businessId, HttpServletRequest request) {
    if (!"same-origin".equals(request.getHeader("Sec-Fetch-Site")))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    access.requireAllowedBusiness(principal, businessId);
    ledger.lockBusiness(businessId).expressTaxPartnerInterest();
    return Map.of("partnerInterest", true);
  }
}
