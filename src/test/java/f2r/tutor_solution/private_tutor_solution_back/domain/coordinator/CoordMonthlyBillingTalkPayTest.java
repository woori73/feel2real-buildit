package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.CodiDemoTuition;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.EasyTuitionBillLinkRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.EasyTuitionTalkBill;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.EasyTuitionTalkBillRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.FakeTuitionTalkPaySender;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionBillingSwitch;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionTalkPayService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionTalkPaySwitch;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyPaymentRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyPaymentResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTuitionPayment;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyTuitionPaymentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTuitionService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 카톡 청구(delivery=TALKPAY) 초안·확정. 이름·번호는 모두 지어낸 것이다. */
class CoordMonthlyBillingTalkPayTest {
  private final CoordIdentityRepository roster = mock(CoordIdentityRepository.class);
  private final EasyTuitionBillLinkRepository links = mock(EasyTuitionBillLinkRepository.class);
  private final JdbcTemplate db = mock(JdbcTemplate.class);
  private final EasyTuitionService tuition = mock(EasyTuitionService.class);
  private final EasyTuitionTalkBillRepository bills = mock(EasyTuitionTalkBillRepository.class);
  private final EasyTuitionPaymentRepository payments = mock(EasyTuitionPaymentRepository.class);
  private final CodiDemoTuition demo = mock(CodiDemoTuition.class);
  private final TuitionBillingSwitch linkSwitch = new TuitionBillingSwitch(false, false);
  private final JsonMapper json = JsonMapper.builder().build();
  private final List<EasyTuitionTalkBill> saved = new ArrayList<>();

  private CoordMonthlyBilling billing(String provider) {
    var talkPay = new TuitionTalkPayService(new TuitionTalkPaySwitch(provider),
        new FakeTuitionTalkPaySender(), bills, payments,
        new f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.ParentPhones(""));
    return new CoordMonthlyBilling(linkSwitch, roster, tuition, null, links, null, null, null, db, talkPay, demo);
  }

  private static CoordIdentityRepository.MonthlyRow student(long id, String name, Long fee, Long paymentId,
      Long billed, Long balance) {
    var row = mock(CoordIdentityRepository.MonthlyRow.class);
    when(row.getStudentId()).thenReturn(id);
    when(row.getName()).thenReturn(name);
    when(row.getFee()).thenReturn(fee);
    when(row.getPaymentId()).thenReturn(paymentId);
    when(row.getBilledAmount()).thenReturn(billed);
    when(row.getBalance()).thenReturn(balance);
    when(row.getHasLink()).thenReturn(0);
    return row;
  }

  private static EasyTuitionPayment payment(long id, String name, String phone, long billed) {
    var business = EasyBusiness.builder().code("A").name("시험학원").active(true).build();
    ReflectionTestUtils.setField(business, "businessId", 8L);
    var student = EasyStudent.builder().name(name).grade((byte) 1).parentPhone(phone).build();
    var p = EasyTuitionPayment.builder().student(student).business(business).targetMonth("2026-12")
        .billedAmount(billed).paidAmount(0).build();
    ReflectionTestUtils.setField(p, "paymentId", id);
    return p;
  }

  private void threeStudents() {
    var a = student(11, "가나다", 350_000L, null, null, null);
    var b = student(12, "라마바", 300_000L, null, null, null);
    var c = student(13, "사아자", 200_000L, 23L, 200_000L, 200_000L);
    when(roster.monthlyRoster(eq(8L), eq("2026-12"), any())).thenReturn(List.of(a, b, c));
    when(db.queryForList(startsWith("SELECT student_id,parent_phone"), any(Object[].class)))
        .thenReturn(List.of(
            Map.of("student_id", 11L, "parent_phone", "010-1234-5678"),
            Map.of("student_id", 13L, "parent_phone", "010-5555-0000")));
  }

  @Test
  void givenTalkPayWithFake_whenDrafting_thenOnlyMaskedPhonesAndMissingFlagInPlan() {
    // given
    threeStudents();
    var args = json.createObjectNode().put("month", "2026-12").put("delivery", "TALKPAY");

    // when
    var draft = billing("FAKE").draft(8, args);
    JsonNode plan = json.valueToTree(draft.plan());

    // then
    assertThat(plan.at("/preview/0/phone").asString()).isEqualTo("****-5678");
    assertThat(plan.at("/preview/1/phoneMissing").asBoolean()).isTrue();
    assertThat(plan.at("/preview/2/phone").asString()).isEqualTo("****-0000");
    assertThat(plan.at("/preview/0/createLink").asBoolean()).isFalse();
    assertThat(plan.path("delivery").asString()).isEqualTo("TALKPAY");
    assertThat(plan.at("/counts/talkBills").asInt()).isEqualTo(2);
    assertThat(plan.at("/counts/phoneMissing").asInt()).isEqualTo(1);
    assertThat(draft.title()).contains("카톡 청구 2건").contains("번호 없음 1명");
    String everything = plan.toString() + draft.title() + draft.aiTitle();
    assertThat(everything).doesNotContain("1234-5678").doesNotContain("5555-0000").doesNotContain("010-");
    verifyNoInteractions(links, bills);
  }

  @Test
  void givenSingleStudent_whenDraftingTalkPay_thenTitleShowsMaskedNumber() {
    // given
    var a = student(11, "가나다", 350_000L, null, null, null);
    when(roster.monthlyRoster(eq(8L), eq("2026-12"), any(), eq(11L))).thenReturn(List.of(a));
    when(db.queryForList(startsWith("SELECT student_id,parent_phone"), any(Object[].class)))
        .thenReturn(List.of(Map.of("student_id", 11L, "parent_phone", "010-1234-5678")));
    var args = json.createObjectNode().put("month", "2026-12").put("studentId", 11).put("delivery", "TALKPAY");

    // when
    var draft = billing("FAKE").draft(8, args);

    // then
    assertThat(draft.title()).isEqualTo(CoordinatorService.maskName("가나다")
        + " · 12월 청구 350,000원 · 카톡 청구 1건(****-5678)");
  }

  @Test
  void givenSwitchOffAndRealAcademy_whenDraftingTalkPay_thenClearKoreanRejection() {
    // given
    when(demo.isDemoBusiness(8L)).thenReturn(false);
    var args = json.createObjectNode().put("month", "2026-12").put("delivery", "TALKPAY");

    // when / then
    assertThatThrownBy(() -> billing("OFF").draft(8, args))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("카톡 청구가 아직 연결되지 않았어요");
    verifyNoInteractions(roster, bills);
  }

  @Test
  void givenUnknownDelivery_whenDrafting_thenRejected() {
    // given
    var args = json.createObjectNode().put("month", "2026-12").put("delivery", "SMS");
    // when / then
    assertThatThrownBy(() -> billing("FAKE").draft(8, args)).hasMessageContaining("TALKPAY");
  }

  @Test
  void givenFake_whenConfirmingTalkPay_thenSendsBillsSkipsMissingAndCountsFailureHook() {
    // given
    threeStudents();
    var billing = billing("FAKE");
    JsonNode plan = json.valueToTree(billing.draft(8, json.createObjectNode()
        .put("month", "2026-12").put("delivery", "TALKPAY")).plan());
    when(tuition.create(any())).thenAnswer(inv -> {
      EasyPaymentRequest r = inv.getArgument(0);
      return new EasyPaymentResponse(r.studentId() + 10, r.studentId(), null, 8L, null, "2026-12",
          r.billedAmount(), 0, null, "", r.memo(), "UNPAID", r.billedAmount());
    });
    when(payments.findById(21L)).thenReturn(Optional.of(payment(21, "가나다", "010-1234-5678", 350_000)));
    when(payments.findById(22L)).thenReturn(Optional.of(payment(22, "라마바", null, 300_000)));
    when(payments.findById(23L)).thenReturn(Optional.of(payment(23, "사아자", "010-5555-0000", 200_000)));
    when(bills.save(any())).thenAnswer(inv -> {
      EasyTuitionTalkBill b = inv.getArgument(0);
      ReflectionTestUtils.setField(b, "talkBillId", 100L + saved.size());
      saved.add(b);
      return b;
    });

    // when
    var result = billing.bill(8, "job1", plan);

    // then
    assertThat(result.get("label")).isEqualTo("카톡 청구 1건 보냄 · 번호 없음 1명 · 실패 1건");
    assertThat(result.get("talkBillIds")).isEqualTo(List.of(100L));
    assertThat(result).doesNotContainKey("talkPayDemoPath");
    assertThat(saved).extracting(EasyTuitionTalkBill::getStatus)
        .containsExactly(EasyTuitionTalkBill.Status.SENT, EasyTuitionTalkBill.Status.FAILED);
    verify(tuition, times(2)).create(any());
    verifyNoInteractions(links);
  }

  @Test
  void givenDemoAcademyWithSwitchOff_whenDraftingAndConfirming_thenFakeNumberAndDemoPage() {
    // given
    when(demo.isDemoBusiness(8L)).thenReturn(true);
    var fixture = student(31, CodiDemoTuition.STUDENT, null, null, null, null);
    when(roster.monthlyRoster(eq(8L), eq("2026-12"), any(), eq(31L))).thenReturn(List.of(fixture));
    var billing = billing("OFF");
    var args = json.createObjectNode().put("month", "2026-12").put("studentId", 31).put("delivery", "TALKPAY");

    // when
    var draft = billing.draft(8, args);
    JsonNode plan = json.valueToTree(draft.plan());
    when(tuition.create(any())).thenAnswer(inv -> {
      EasyPaymentRequest r = inv.getArgument(0);
      assertThat(r.memo()).isEqualTo(CodiDemoTuition.MEMO);
      return new EasyPaymentResponse(41L, 31L, null, 8L, null, "2026-12", r.billedAmount(), 0, null, "",
          r.memo(), "UNPAID", r.billedAmount());
    });
    when(payments.findById(41L)).thenReturn(Optional.of(payment(41, CodiDemoTuition.STUDENT, null, CodiDemoTuition.AMOUNT)));
    when(bills.save(any())).thenAnswer(inv -> {
      EasyTuitionTalkBill b = inv.getArgument(0);
      ReflectionTestUtils.setField(b, "talkBillId", 77L);
      return b;
    });
    var result = billing.bill(8, "job1", plan);

    // then
    assertThat(plan.at("/preview/0/phone").asString()).isEqualTo("****-0001");
    assertThat(plan.at("/preview/0/amount").asLong()).isEqualTo(CodiDemoTuition.AMOUNT);
    assertThat(draft.title()).contains("****-0001").endsWith("시험 · 돈이 움직이지 않아요");
    assertThat(result.get("label").toString()).startsWith("카톡 청구 1건 보냄").endsWith("시험 · 돈이 움직이지 않아요");
    assertThat(result.get("talkPayDemoPath")).isEqualTo("/easy/billing/talkpay-demo/77");
    verify(db, never()).queryForList(startsWith("SELECT student_id,parent_phone"), any(Object[].class));
  }

  @Test
  void givenDemoAcademy_whenDraftingForOtherStudentOrAmount_thenRejected() {
    // given
    when(demo.isDemoBusiness(8L)).thenReturn(true);
    var other = student(32, "다른학생", 350_000L, null, null, null);
    when(roster.monthlyRoster(eq(8L), eq("2026-12"), any(), eq(32L))).thenReturn(List.of(other));
    var billing = billing("OFF");

    // when / then
    assertThatThrownBy(() -> billing.draft(8, json.createObjectNode().put("month", "2026-12")
        .put("studentId", 32).put("delivery", "TALKPAY"))).hasMessageContaining("시연 학생");
    assertThatThrownBy(() -> billing.draft(8, json.createObjectNode().put("month", "2026-12")
        .put("delivery", "TALKPAY"))).hasMessageContaining("시연 학생");
    assertThatThrownBy(() -> billing.draft(8, json.createObjectNode().put("month", "2026-12")
        .put("studentId", 32).put("billedAmount", 5000).put("delivery", "TALKPAY")))
        .hasMessageContaining("1,200원");
  }

  @Test
  void givenTalkPayArgs_whenCheckingGate_thenOnlyBillKindWithTalkPayBypassesLinkSwitch() {
    // given
    var talk = json.createObjectNode().put("delivery", "TALKPAY");
    var share = json.createObjectNode().put("delivery", "SHARE");
    // when / then
    assertThat(CoordMonthlyBilling.talkPayRequested(CoordMonthlyBilling.BILL, talk)).isTrue();
    assertThat(CoordMonthlyBilling.talkPayRequested(CoordMonthlyBilling.BILL, share)).isFalse();
    assertThat(CoordMonthlyBilling.talkPayRequested(CoordMonthlyBilling.CHECK, talk)).isFalse();
    assertThat(CoordMonthlyBilling.talkPayRequested(CoordMonthlyBilling.BILL, null)).isFalse();
  }
}
