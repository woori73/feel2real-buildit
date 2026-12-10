package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import static f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionBillingTestFixtures.NOW;
import static f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionBillingTestFixtures.link;
import static f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionBillingTestFixtures.payment;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionBillLinkService.CreateRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTuitionPayment;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyBusinessRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyTuitionPaymentRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class TuitionBillLinkServiceTest {

  private final EasyTuitionBillLinkRepository links = mock(EasyTuitionBillLinkRepository.class);
  private final EasyTuitionPaymentRepository payments = mock(EasyTuitionPaymentRepository.class);
  private final EasyBusinessRepository businesses = mock(EasyBusinessRepository.class);
  private final TuitionBillLinkService service = new TuitionBillLinkService(links, payments, businesses);

  private void stubPayment(EasyTuitionPayment payment) {
    when(payments.findBillingBusinessId(payment.getPaymentId())).thenReturn(Optional.of(1L));
    when(businesses.lockById(1L)).thenReturn(Optional.of(payment.getBusiness()));
    when(payments.findLockedByPaymentId(payment.getPaymentId())).thenReturn(Optional.of(payment));
  }

  private CreateRequest request(Integer ttl) {
    return new CreateRequest(1L, ttl);
  }

  @Test
  @DisplayName("given 미납 수납과 이전 링크 when 링크 만들기 then 이전 링크는 회수되고 토큰은 해시로만 저장된다")
  void createStoresHashAndRevokesOld() {
    // given
    EasyTuitionPayment payment = payment(1L, "가나다", 300_000, 0);
    EasyTuitionBillLink old = link(5L, payment, TuitionBillTokens.newToken(), "1111");
    stubPayment(payment);
    when(links.findByPayment_PaymentIdAndStatus(1L, EasyTuitionBillLink.Status.ACTIVE))
        .thenReturn(List.of(old));
    when(links.save(any())).thenAnswer(inv -> inv.getArgument(0));
    // when
    TuitionBillLinkService.CreatedLink created = service.create(request(null), NOW);
    // then
    ArgumentCaptor<EasyTuitionBillLink> saved = ArgumentCaptor.forClass(EasyTuitionBillLink.class);
    verify(links).save(saved.capture());
    assertThat(old.getStatus()).isEqualTo(EasyTuitionBillLink.Status.REVOKED);
    assertThat(created.token()).hasSize(43);
    assertThat(saved.getValue().getTokenHash()).isEqualTo(TuitionBillTokens.hash(created.token()))
        .isNotEqualTo(created.token());
    assertThat(created.depositorCode()).matches("[1-9][0-9]{3}");
    assertThat(created.expiresAt()).isEqualTo(NOW.plusDays(TuitionBillLinkService.DEFAULT_TTL_DAYS));
  }

  @Test
  @DisplayName("given 완납 수납·잘못된 기한 when 링크 만들기 then 거절하고 저장하지 않는다")
  void createRejectsInvalid() {
    // given
    stubPayment(payment(1L, "가나다", 300_000, 300_000));
    stubPayment(payment(2L, "가나다", 300_000, 0));
    // when / then
    assertThatThrownBy(() -> service.create(request(null), NOW))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("남은 청구 금액");
    assertThatThrownBy(() -> service.create(new CreateRequest(2L, 61), NOW))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("기한");
    assertThatThrownBy(() -> service.create(new CreateRequest(null, null), NOW))
        .isInstanceOf(IllegalArgumentException.class);
    verify(links, never()).save(any());
  }

  @Test
  @DisplayName("given 변경 요청 when 즉시 및 24시간 뒤 발급 then 기존 계좌와 새 계좌가 각각 저장된다")
  void createUsesAccountEffectiveAtIssueTime() {
    // given
    var payment = payment(1L, "가나다", 300_000, 0);
    var next = EasyBusiness.BillingAccount.validated("다음은행", TuitionBillingTestFixtures.NEXT_ACCOUNT, "시험학원");
    payment.getBusiness().scheduleBillingAccount(next, NOW);
    stubPayment(payment);
    when(links.save(any())).thenAnswer(inv -> inv.getArgument(0));
    // when
    service.create(request(null), NOW);
    service.create(request(null), NOW.plusHours(24));
    // then
    var snapshots = ArgumentCaptor.forClass(EasyTuitionBillLink.class);
    verify(links, org.mockito.Mockito.times(2)).save(snapshots.capture());
    assertThat(snapshots.getAllValues()).extracting(EasyTuitionBillLink::getBankName)
        .containsExactly("시험은행", "다음은행");
  }

  @Test
  @DisplayName("given 변경된 등록 계좌와 예전 링크 when 공개 조회 then 원장 확인 대기이며 계좌 복사 불가")
  void oldLinkWaitsForReviewWithoutChangingSnapshot() {
    // given
    var token = TuitionBillTokens.newToken();
    var payment = payment(1L, "가나다", 300_000, 0);
    var link = link(1L, payment, token, "4821");
    payment.getBusiness().scheduleBillingAccount(
        new EasyBusiness.BillingAccount("다음은행", TuitionBillingTestFixtures.NEXT_ACCOUNT, "시험학원"), NOW);
    when(links.findByTokenHash(TuitionBillTokens.hash(token))).thenReturn(Optional.of(link));
    // when / then
    assertThat(service.publicView(token, NOW).orElseThrow().accountReviewPending()).isFalse();
    var waiting = service.publicView(token, NOW.plusHours(24)).orElseThrow();
    assertThat(waiting.accountReviewPending()).isTrue();
    assertThat(waiting.bankAccountNo()).isNull();
    assertThat(service.accountForCopy(token, NOW.plusHours(24))).isEmpty();
    assertThat(link.getBankName()).isEqualTo("시험은행");
  }

  @Test
  @DisplayName("given 열린 링크 when 공개 화면 조회 then 이름은 가려지고 실명·연락처가 없다")
  void publicViewMasksName() {
    // given
    String token = TuitionBillTokens.newToken();
    EasyTuitionBillLink link = link(1L, payment(1L, "가나다", 300_000, 100_000), token, "4821");
    when(links.findByTokenHash(TuitionBillTokens.hash(token))).thenReturn(Optional.of(link));
    // when
    TuitionBillLinkService.PublicBill bill = service.publicView(token, NOW).orElseThrow();
    // then
    assertThat(bill.maskedStudentName()).isEqualTo("가*다");
    assertThat(bill.toString()).doesNotContain("가나다").doesNotContain("010-0000-0000");
    assertThat(bill.bankAccountNo()).isEqualTo("****5678");
    assertThat(bill.balance()).isEqualTo(200_000);
    assertThat(bill.paid()).isFalse();
    assertThat(bill.depositorCode()).isEqualTo("4821");
    assertThat(bill.academyName()).isEqualTo("시험학원");
  }

  @Test
  @DisplayName("given 없는·형식이 틀린·만료된·회수된 토큰 when 공개 화면 조회 then 모두 비어 있다")
  void publicViewHidesClosedLinks() {
    // given
    String expiredToken = TuitionBillTokens.newToken();
    String revokedToken = TuitionBillTokens.newToken();
    EasyTuitionBillLink expired = link(1L, payment(1L, "가나다", 300_000, 0), expiredToken, "4821");
    EasyTuitionBillLink revoked = link(2L, payment(2L, "가나다", 300_000, 0), revokedToken, "4822");
    revoked.revoke(NOW);
    when(links.findByTokenHash(TuitionBillTokens.hash(expiredToken))).thenReturn(Optional.of(expired));
    when(links.findByTokenHash(TuitionBillTokens.hash(revokedToken))).thenReturn(Optional.of(revoked));
    // when / then
    assertThat(service.publicView(expiredToken, NOW.plusDays(15))).isEmpty();
    assertThat(service.publicView(revokedToken, NOW)).isEmpty();
    assertThat(service.publicView(TuitionBillTokens.newToken(), NOW)).isEmpty();
    assertThat(service.publicView("../etc", NOW)).isEmpty();
  }

  @Test
  @DisplayName("given 대상 월 수납 when 목록 조회 then 가장 최근 링크 상태가 붙는다")
  void listForMonth() {
    // given
    EasyTuitionPayment withLink = payment(1L, "가나다", 300_000, 0);
    EasyTuitionPayment noLink = payment(2L, "라마바", 200_000, 0);
    when(payments.findByTargetMonthOrderByStudent_NameAsc("2026-11"))
        .thenReturn(List.of(withLink, noLink));
    when(links.findByPayment_PaymentIdInOrderByLinkIdDesc(List.of(1L, 2L)))
        .thenReturn(List.of(link(9L, withLink, TuitionBillTokens.newToken(), "4821")));
    // when
    List<TuitionBillLinkService.AdminRow> rows = service.listForMonth("2026-11", NOW);
    // then
    assertThat(rows).extracting(TuitionBillLinkService.AdminRow::linkState)
        .containsExactly("ACTIVE", "NONE");
    assertThat(rows.get(0).linkId()).isEqualTo(9L);
    assertThatThrownBy(() -> service.listForMonth("2026-13", NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("given 열린 링크 when 회수 then 상태만 REVOKED로 바뀌고 행은 남는다")
  void revoke() {
    // given
    EasyTuitionBillLink link = link(1L, payment(1L, "가나다", 300_000, 0),
        TuitionBillTokens.newToken(), "4821");
    when(links.findById(1L)).thenReturn(Optional.of(link));
    // when
    service.revoke(1L, NOW);
    // then
    assertThat(link.getStatus()).isEqualTo(EasyTuitionBillLink.Status.REVOKED);
    verify(links, never()).delete(any());
    assertThatThrownBy(() -> service.revoke(99L, NOW)).isInstanceOf(IllegalArgumentException.class);
  }
}
