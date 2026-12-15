package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import static f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionBillingTestFixtures.NOW;
import static f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionBillingTestFixtures.payment;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiAppAccess;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class TuitionTalkPayDemoTest {

  private final CodiAppAccess access = mock(CodiAppAccess.class);
  private final CodiDemoTuition demo = mock(CodiDemoTuition.class);
  private final EasyTuitionTalkBillRepository bills = mock(EasyTuitionTalkBillRepository.class);
  private final TuitionTalkPayService talkPay = mock(TuitionTalkPayService.class);
  private final TuitionTalkPayDemo service = new TuitionTalkPayDemo(access, demo, bills, talkPay);
  private final AuthenticatedPrincipal owner = mock(AuthenticatedPrincipal.class);
  private EasyTuitionTalkBill bill;

  private EasyTuitionTalkBill bill(String studentName, String provider) {
    var p = payment(1L, studentName, CodiDemoTuition.AMOUNT, 0);
    return EasyTuitionTalkBill.builder().payment(p).provider(provider).orderId("order1")
        .amount(CodiDemoTuition.AMOUNT).phoneLast4("0001")
        .sent(new TuitionTalkPaySender.Sent(true, "fake_order1", null)).now(NOW).build();
  }

  @BeforeEach
  void setUp() {
    bill = bill(CodiDemoTuition.STUDENT, "FAKE");
    org.springframework.test.util.ReflectionTestUtils.setField(bill, "talkBillId", 7L);
    when(access.requireAcademy(owner)).thenReturn(5L);
    when(demo.available(5L)).thenReturn(true);
    when(demo.isDemoBusiness(1L)).thenReturn(true);
    when(bills.findById(7L)).thenReturn(Optional.of(bill));
  }

  @Test
  void givenDemoAcademyOwner_whenViewing_thenShowsParentBillWithMaskedFakeNumber() {
    // when
    var view = service.view(owner, 7L);
    // then
    assertThat(view.id()).isEqualTo(7L);
    assertThat(view.academyName()).isEqualTo("시험학원");
    assertThat(view.productName()).isEqualTo("11월 수강료");
    assertThat(view.amount()).isEqualTo(CodiDemoTuition.AMOUNT);
    assertThat(view.maskedPhone()).isEqualTo("****-0001");
    assertThat(view.paid()).isFalse();
  }

  @Test
  void givenOtherAcademyOrNonDemoBill_whenViewingOrPaying_then404() {
    // given
    when(demo.available(5L)).thenReturn(false);
    // when / then
    assertThatThrownBy(() -> service.view(owner, 7L)).isInstanceOf(ResponseStatusException.class);
    when(demo.available(5L)).thenReturn(true);
    when(bills.findById(8L)).thenReturn(Optional.of(bill("다른학생", "FAKE")));
    assertThatThrownBy(() -> service.pay(owner, 8L, NOW)).isInstanceOf(ResponseStatusException.class);
    when(bills.findById(9L)).thenReturn(Optional.of(bill(CodiDemoTuition.STUDENT, "REAL")));
    assertThatThrownBy(() -> service.view(owner, 9L)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> service.view(null, 7L)).isInstanceOf(ResponseStatusException.class);
    verify(talkPay, never()).markPaid(any(), any(), any(), any(), any());
  }

  @Test
  void givenDemoBill_whenPaying_thenSameMarkPaidPathAsProviderCallback() {
    // given
    when(talkPay.markPaid("FAKE", "order1", CodiDemoTuition.AMOUNT, "fake_pay_order1", NOW))
        .thenReturn(TuitionTalkPayService.Outcome.PAID);
    // when
    var outcome = service.pay(owner, 7L, NOW);
    // then
    assertThat(outcome).isEqualTo(TuitionTalkPayService.Outcome.PAID);
  }
}
