package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.ParentPhones;
import static f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionBillingTestFixtures.NOW;
import static f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionBillingTestFixtures.payment;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionTalkPayService.Outcome;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTuitionPayment;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyTuitionPaymentRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

class TuitionTalkPayServiceTest {

  private final EasyTuitionTalkBillRepository bills = mock(EasyTuitionTalkBillRepository.class);
  private final EasyTuitionPaymentRepository payments = mock(EasyTuitionPaymentRepository.class);
  private final TuitionTalkPaySender sender = mock(TuitionTalkPaySender.class);
  private EasyTuitionPayment payment;

  private TuitionTalkPayService service(String provider, TuitionTalkPaySender s) {
    return new TuitionTalkPayService(new TuitionTalkPaySwitch(provider), s, bills, payments, new ParentPhones(""));
  }

  private static void phone(EasyTuitionPayment p, String phone) {
    ReflectionTestUtils.setField(p.getStudent(), "parentPhone", phone);
  }

  @BeforeEach
  void setUp() {
    payment = payment(1L, "가나다", 350_000, 0);
    phone(payment, "010-1234-5678");
    when(payments.findById(1L)).thenReturn(Optional.of(payment));
    when(payments.findLockedByPaymentId(1L)).thenReturn(Optional.of(payment));
    when(bills.save(any())).thenAnswer(inv -> {
      EasyTuitionTalkBill b = inv.getArgument(0);
      ReflectionTestUtils.setField(b, "talkBillId", 90L);
      return b;
    });
  }

  @Test
  void givenSwitchOff_whenSendingForRealAcademy_thenRejectWithoutCallingProvider() {
    // given
    var service = service("OFF", sender);
    // when / then
    assertThatThrownBy(() -> service.send(1L, false, NOW))
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("아직 연결되지 않았어요");
    verify(sender, never()).send(any());
    verify(bills, never()).save(any());
  }

  @Test
  void givenFakeSwitch_whenSending_thenSavesOnlyLastFourAndServerAmount() {
    // given
    var service = service("FAKE", new FakeTuitionTalkPaySender());
    // when
    var result = service.send(1L, false, NOW);
    // then
    var saved = ArgumentCaptor.forClass(EasyTuitionTalkBill.class);
    verify(bills).save(saved.capture());
    assertThat(result.status()).isEqualTo(EasyTuitionTalkBill.Status.SENT);
    assertThat(result.maskedPhone()).isEqualTo("****-5678");
    assertThat(saved.getValue().getPhoneLast4()).isEqualTo("5678");
    assertThat(saved.getValue().getAmount()).isEqualTo(350_000);
    assertThat(saved.getValue().getProvider()).isEqualTo("FAKE");
    assertThat(saved.getValue().getSentAt()).isEqualTo(NOW);
  }

  @Test
  void givenSendRequest_whenSending_thenProviderGetsProductAcademyAndExpiry() {
    // given
    when(sender.code()).thenReturn("FAKE");
    when(sender.send(any())).thenReturn(new TuitionTalkPaySender.Sent(true, "x1", null));
    var service = service("FAKE", sender);
    // when
    service.send(1L, false, NOW);
    // then
    var request = ArgumentCaptor.forClass(TuitionTalkPaySender.SendRequest.class);
    verify(sender).send(request.capture());
    assertThat(request.getValue().productName()).isEqualTo("11월 수강료");
    assertThat(request.getValue().academyName()).isEqualTo("시험학원");
    assertThat(request.getValue().amount()).isEqualTo(350_000);
    assertThat(request.getValue().expiresAt()).isEqualTo(NOW.plusDays(14));
  }

  @Test
  void givenPhoneEndingWithFourZeros_whenSendingWithFake_thenRecordedAsFailed() {
    // given
    phone(payment, "010-1234-0000");
    var service = service("FAKE", new FakeTuitionTalkPaySender());
    // when
    var result = service.send(1L, false, NOW);
    // then
    assertThat(result.status()).isEqualTo(EasyTuitionTalkBill.Status.FAILED);
    var saved = ArgumentCaptor.forClass(EasyTuitionTalkBill.class);
    verify(bills).save(saved.capture());
    assertThat(saved.getValue().getFailureCode()).isEqualTo("TEST_REJECTED");
    assertThat(saved.getValue().getSentAt()).isNull();
  }

  @Test
  void givenProviderThrows_whenSending_thenFailureCodeOnlyAndNoPhoneInError() {
    // given
    when(sender.code()).thenReturn("FAKE");
    when(sender.send(any())).thenThrow(new RuntimeException("bad 010-1234-5678"));
    var service = service("FAKE", sender);
    // when
    var result = service.send(1L, false, NOW);
    // then
    assertThat(result.status()).isEqualTo(EasyTuitionTalkBill.Status.FAILED);
    var saved = ArgumentCaptor.forClass(EasyTuitionTalkBill.class);
    verify(bills).save(saved.capture());
    assertThat(saved.getValue().getFailureCode()).isEqualTo("SEND_ERROR");
  }

  @Test
  void givenMissingPhone_whenSending_thenNothingSentAndPhoneMissing() {
    // given
    phone(payment, null);
    var service = service("FAKE", sender);
    // when
    var result = service.send(1L, false, NOW);
    // then
    assertThat(result.phoneMissing()).isTrue();
    assertThat(result.talkBillId()).isNull();
    verify(sender, never()).send(any());
  }

  @Test
  void givenDemoWhileSwitchOff_whenSending_thenUsesBuiltInFakeNumberNotStudentRecord() {
    // given
    phone(payment, null);
    var service = service("OFF", new FakeTuitionTalkPaySender());
    // when
    var result = service.send(1L, true, NOW);
    // then
    assertThat(result.status()).isEqualTo(EasyTuitionTalkBill.Status.SENT);
    assertThat(result.maskedPhone()).isEqualTo("****-0001");
    assertThat(payment.getStudent().getParentPhone()).isNull();
  }

  private EasyTuitionTalkBill sentBill() {
    var bill = EasyTuitionTalkBill.builder().payment(payment).provider("FAKE").orderId("order1")
        .amount(350_000).phoneLast4("5678").sent(new TuitionTalkPaySender.Sent(true, "fake_order1", null))
        .now(NOW).build();
    when(bills.findLockedByOrderId("order1")).thenReturn(Optional.of(bill));
    return bill;
  }

  @Test
  void givenSentBill_whenPaidTwice_thenRecordedOnceWithTalkPayMethod() {
    // given
    var bill = sentBill();
    var service = service("FAKE", sender);
    // when
    var first = service.markPaid("FAKE", "order1", 350_000L, "pay1", NOW);
    var second = service.markPaid("FAKE", "order1", 350_000L, "pay1", NOW);
    // then
    assertThat(first).isEqualTo(Outcome.PAID);
    assertThat(second).isEqualTo(Outcome.ALREADY_PAID);
    assertThat(payment.getPaidAmount()).isEqualTo(350_000);
    assertThat(payment.getPayMethod()).isEqualTo("카드(카톡 청구)");
    assertThat(bill.getStatus()).isEqualTo(EasyTuitionTalkBill.Status.PAID);
    assertThat(bill.getExternalId()).isEqualTo("pay1");
  }

  @Test
  void givenDifferentAmount_whenMarkingPaid_thenNotRecorded() {
    // given
    var bill = sentBill();
    var service = service("FAKE", sender);
    // when
    var outcome = service.markPaid("FAKE", "order1", 1_000L, "pay1", NOW);
    // then
    assertThat(outcome).isEqualTo(Outcome.AMOUNT_MISMATCH);
    assertThat(payment.getPaidAmount()).isZero();
    assertThat(bill.getStatus()).isEqualTo(EasyTuitionTalkBill.Status.SENT);
  }

  @Test
  void givenUnknownOrderOtherProviderOrChangedBill_whenMarkingPaid_thenNotRecorded() {
    // given
    sentBill();
    var service = service("FAKE", sender);
    // when / then
    assertThat(service.markPaid("FAKE", "nope", 350_000L, "p", NOW)).isEqualTo(Outcome.NOT_FOUND);
    assertThat(service.markPaid("OTHER", "order1", 350_000L, "p", NOW)).isEqualTo(Outcome.NOT_FOUND);
    assertThat(service.markPaid("FAKE", "order1", null, "p", NOW)).isEqualTo(Outcome.NOT_FOUND);
    payment.applyDeposit(50_000, NOW.toLocalDate(), "계좌");
    assertThat(service.markPaid("FAKE", "order1", 350_000L, "p", NOW)).isEqualTo(Outcome.BILL_CHANGED);
    assertThat(payment.getPaidAmount()).isEqualTo(50_000);
  }

  @Test
  void givenFailedBill_whenMarkingPaid_thenNotSent() {
    // given
    var bill = EasyTuitionTalkBill.builder().payment(payment).provider("FAKE").orderId("order2")
        .amount(350_000).phoneLast4("0000").sent(new TuitionTalkPaySender.Sent(false, null, "TEST_REJECTED"))
        .now(NOW).build();
    when(bills.findLockedByOrderId("order2")).thenReturn(Optional.of(bill));
    // when
    var outcome = service("FAKE", sender).markPaid("FAKE", "order2", 350_000L, "p", NOW);
    // then
    assertThat(outcome).isEqualTo(Outcome.NOT_SENT);
    assertThat(payment.getPaidAmount()).isZero();
  }
}
