package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordJob;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordJobRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInviteCipher;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class TuitionSharePage {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private final CoordJobRepository jobs;
  private final EasyTuitionBillLinkRepository links;
  private final EasyTutorAccessService access;
  private final TuitionBillingSwitch billing;
  private final TuitionBillLinkService linkService;
  private final StudentInviteCipher cipher;

  public record Row(long id, String maskedName, long amount, String code, String path) {}

  @Transactional(readOnly = true)
  public List<Row> rows(AuthenticatedPrincipal principal, String batchId) {
    billing.requireEnabled();
    var job =
        jobs.findById(batchId)
            .filter(
                j ->
                    "TUITION_BILL_MONTH".equals(j.getKind())
                        && CoordJob.COMPLETED.equals(j.getStatus()))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    if (principal == null || !job.getUserId().equals(principal.userId()))
      throw new AccessDeniedException("이 청구를 만든 학원 원장만 열 수 있습니다.");
    access.requireAllowedBusiness(principal, job.getBusinessId());
    var receipt = JSON.readTree(job.getResultJson());
    var now = LocalDateTime.now();
    if (!now.isBefore(LocalDateTime.parse(receipt.get("shareUntil").asText())))
      throw new ResponseStatusException(HttpStatus.GONE, "보내기 화면 유효기간이 지났습니다.");
    var ids = receipt.path("linkIds").valueStream().map(n -> n.longValue()).toList();
    return links.findAllById(ids).stream()
        .filter(
            l ->
                l.getPayment().getBusiness().getBusinessId().equals(job.getBusinessId())
                    && l.getShareUntil() != null
                    && now.isBefore(l.getShareUntil())
                    && l.isOpen(now)
                    && linkService.matchesRegisteredAccount(l, now)
                    && l.getShareTokenEnc() != null)
        .map(
            l ->
                new Row(
                    l.getLinkId(),
                    TuitionNameMasker.mask(l.getPayment().getStudent().getName()),
                    l.getPayment().getBalance(),
                    l.getDepositorCode(),
                    "/pay/"
                        + cipher.decrypt(
                            l.getShareTokenEnc(), "tuition/" + batchId, l.getLinkId())))
        .toList();
  }

  @Scheduled(fixedDelay = 60000)
  @Transactional
  public void clearExpired() {
    links.clearExpiredShares(LocalDateTime.now());
  }
}
