package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.AcademyEasyBusinessLinkRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyTuitionPaymentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInviteCipher;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiDemoAcademy;
import java.time.LocalDateTime;
import java.time.YearMonth;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CodiDemoTuition {
  public static final String STUDENT = "시연별";
  public static final long AMOUNT = 1200;
  public static final String MEMO = "CODI_DEMO_ONLY";
  private final CodiAppAccess access;
  private final TuitionBillingSwitch billing;
  private final TuitionBillLinkService service;
  private final EasyTuitionBillLinkRepository links;
  private final EasyTuitionPaymentRepository payments;
  private final AcademyEasyBusinessLinkRepository academies;
  private final StudentInviteCipher cipher;
  private final TuitionPaymentGateway gateway;
  private final CodiDemoAcademy demoAcademy;

  public boolean available(long academy) { return demoAcademy.is(academy); }

  /** 이 사업체가 시연 학원에 연결되어 있는가(카톡 청구 시연은 이 사업체의 시연 학생에게만 가짜 연결로 보낸다). */
  public boolean isDemoBusiness(long businessId) {
    long demo = demoAcademy.id();
    return demo > 0 && academies.existsByAcademy_AcademyIdAndBusiness_BusinessId(demo, businessId);
  }
  public boolean fakeCheckout() {
    return billing.isCardTestEnabled() && FakeTuitionPaymentGateway.CODE.equals(gateway.code());
  }

  private static ResponseStatusException missing() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, "이번 달 시연용 예시 청구를 확인해 주세요.");
  }

  @Transactional
  public long prepare(long academy) {
    if (!available(academy) || !fakeCheckout()) throw missing();
    var ids = academies.findAllByAcademy_AcademyIdOrderByBusiness_SortOrderAsc(academy)
        .stream().map(link -> link.getBusiness().getBusinessId()).toList();
    var fixtures = payments.findByBusiness_BusinessIdInAndTargetMonthAndMemo(
        ids, YearMonth.now(f2r.tutor_solution.private_tutor_solution_back.config.KstTime.ZONE).toString(), "CODI_DEMO_ONLY");
    if (fixtures.size() != 1) throw missing();
    var fixture = fixtures.getFirst();
    if (!ids.contains(fixture.getBusiness().getBusinessId()) || !STUDENT.equals(fixture.getStudent().getName())
        || !"CODI_DEMO_ONLY".equals(fixture.getMemo()) || fixture.getBalance() != AMOUNT
        || fixture.getBilledAmount() != AMOUNT) throw missing();
    var now = LocalDateTime.now();
    var created = service.create(new TuitionBillLinkService.CreateRequest(fixture.getPaymentId(), 1), now);
    var link = links.findById(created.linkId()).orElseThrow();
    link.keepForSharing(cipher.encrypt(created.token(), "demo/" + academy, created.linkId()), now.plusHours(24));
    return created.linkId();
  }

  @Transactional(readOnly = true)
  public TuitionSharePage.Row share(AuthenticatedPrincipal owner, long id) {
    long academy = access.requireAcademy(owner);
    if (!available(academy) || !fakeCheckout()) throw missing();
    var now = LocalDateTime.now();
    var link = links.findById(id).filter(l -> l.isOpen(now) && service.matchesRegisteredAccount(l, now) && l.getShareTokenEnc() != null
        && l.getShareUntil() != null && now.isBefore(l.getShareUntil())
        && "CODI_DEMO_ONLY".equals(l.getPayment().getMemo())
        && academies.existsByAcademy_AcademyIdAndBusiness_BusinessId(academy, l.getPayment().getBusiness().getBusinessId()))
        .orElseThrow(CodiDemoTuition::missing);
    return new TuitionSharePage.Row(id, STUDENT + " (가명)", AMOUNT, link.getDepositorCode(),
        "/pay/" + cipher.decrypt(link.getShareTokenEnc(), "demo/" + academy, id));
  }
}
