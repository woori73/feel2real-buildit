package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyAccount;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyAccountDirection;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyFixedExpense;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTransaction;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTxnDirection;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyAccountRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyFixedExpenseRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyTransactionRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyFixedExpenseService.Pairing;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/** 고정 지출 — 예정 표시·손익 제외·짝짓기 ±3일·중복 방지·금액 불일치·확인 질문·먼저 알리기 문구. 금액·이름은 모두 가짜 값. */
class EasyFixedExpenseServiceTest {

  static final long BID = 7L;
  static final long RENT_AMOUNT = 1_230_000L;
  static final LocalDate DUE = LocalDate.of(2026, 12, 25);

  final EasyFixedExpenseRepository repository = mock(EasyFixedExpenseRepository.class);
  final EasyTransactionRepository txns = mock(EasyTransactionRepository.class);
  final EasyAccountRepository accounts = mock(EasyAccountRepository.class);
  final EasyBusinessScopeGuard scope = mock(EasyBusinessScopeGuard.class);
  final EasyFixedExpenseService service = new EasyFixedExpenseService(repository, txns, accounts, scope);

  final List<EasyTransaction> ledger = new ArrayList<>();
  EasyBusiness business;
  EasyAccount rent;
  EasyAccount supplies;
  EasyFixedExpense monthlyRent;

  @BeforeEach
  void setUp() {
    business = EasyBusiness.builder().code("TEST").name("가짜 학원").active(true).build();
    ReflectionTestUtils.setField(business, "businessId", BID);
    rent = account(11L, "EXPENSE_RENT", "임차료", EasyAccountDirection.EXPENSE);
    supplies = account(12L, "EXPENSE_SUPPLIES", "소모품비", EasyAccountDirection.EXPENSE);
    monthlyRent = new EasyFixedExpense(BID, "월세", rent, RENT_AMOUNT, 25, "월세", YearMonth.of(2026, 11));
    ReflectionTestUtils.setField(monthlyRent, "fixedExpenseId", 1L);
    when(repository.findByBusinessIdOrderByDayOfMonthAscFixedExpenseIdAsc(BID)).thenReturn(List.of(monthlyRent));
    when(txns.findByBusiness_BusinessIdAndDirectionAndOccurredOnBetween(eq(BID), eq(EasyTxnDirection.EXPENSE), any(), any()))
        .thenAnswer(inv -> {
          LocalDate from = inv.getArgument(2);
          LocalDate to = inv.getArgument(3);
          return ledger.stream().filter(t -> !t.getOccurredOn().isBefore(from) && !t.getOccurredOn().isAfter(to)).toList();
        });
  }

  static EasyAccount account(long id, String code, String name, EasyAccountDirection direction) {
    EasyAccount account = EasyAccount.builder().code(code).name(name).direction(direction).active(true).build();
    ReflectionTestUtils.setField(account, "accountId", id);
    return account;
  }

  EasyTransaction txn(long id, LocalDate day, long amount, String counterparty, String description, EasyAccount account) {
    EasyTransaction txn = EasyTransaction.builder().business(business).occurredOn(day).direction(EasyTxnDirection.EXPENSE)
        .amount(amount).counterparty(counterparty).description(description).payMethod("계좌이체").account(account).build();
    ReflectionTestUtils.setField(txn, "txnId", id);
    return txn;
  }

  @Test
  @DisplayName("given 이번 달 월세 거래가 아직 없음 when 예정 조회 then 「예정 · 25일 월세」 한 줄과 합계를 준다")
  void givenRentNotPaidYet_whenUpcoming_thenScheduledLine() {
    // given
    LocalDate today = LocalDate.of(2026, 12, 10);

    // when
    var upcoming = service.upcoming(BID, YearMonth.of(2026, 12), today);

    // then
    assertThat(upcoming.items()).extracting(EasyFixedExpenseService.Item::label)
        .containsExactly("예정 · 25일 월세 1,230,000원");
    assertThat(upcoming.total()).isEqualTo(RENT_AMOUNT);
  }

  @Test
  @DisplayName("given 등록 전에 직접 입력해 둔 25일 월세 분개 when 예정 조회 then 예정을 따로 세지 않는다(같은 돈은 하나)")
  void givenLegacyRentAlreadyBooked_whenUpcoming_thenNoScheduledLine() {
    // given
    ledger.add(txn(100L, DUE, RENT_AMOUNT, "임대인", "12월 월세", rent));

    // when
    var upcoming = service.upcoming(BID, YearMonth.of(2026, 12), LocalDate.of(2026, 12, 10));

    // then
    assertThat(upcoming.items()).isEmpty();
    assertThat(upcoming.total()).isZero();
  }

  @Test
  @DisplayName("given 예정일+3일 안의 은행 이체(적요 단서 포함) when 짝짓기 then MATCHED로 고정 지출과 계정을 연결한다")
  void givenBankTransferWithinThreeDays_whenPair_thenMatched() {
    // given
    EasyTransaction bank = txn(200L, DUE.plusDays(3), RENT_AMOUNT, "가명 임대인", "월세 이체", null);

    // when
    var result = service.pair(bank);

    // then
    assertThat(result.pairing()).isEqualTo(Pairing.MATCHED);
    assertThat(bank.getFixedExpenseId()).isEqualTo(1L);
    assertThat(bank.getAccount()).isSameAs(rent);
  }

  @Test
  @DisplayName("given 예정일에서 4일 떨어진 이체 when 짝짓기 then 고정 지출로 보지 않는다")
  void givenTransferFourDaysAway_whenPair_thenNone() {
    // given
    EasyTransaction bank = txn(201L, DUE.plusDays(4), RENT_AMOUNT, "가명 임대인", "월세 이체", null);

    // when
    var result = service.pair(bank);

    // then
    assertThat(result.pairing()).isEqualTo(Pairing.NONE);
    assertThat(bank.getFixedExpenseId()).isNull();
  }

  @Test
  @DisplayName("given 적요 단서도 계정도 맞지 않는 같은 금액 지출 when 짝짓기 then NONE")
  void givenUnrelatedSameAmount_whenPair_thenNone() {
    // given
    EasyTransaction other = txn(202L, DUE, RENT_AMOUNT, "문구점", "복사지", supplies);

    // when / then
    assertThat(service.pair(other).pairing()).isEqualTo(Pairing.NONE);
  }

  @Test
  @DisplayName("given 같은 달 월세가 이미 장부에 있음 when 은행 이체 짝짓기 then DUPLICATE(새 분개 없이 확인할 거래)")
  void givenRentAlreadyBookedThisMonth_whenPair_thenDuplicate() {
    // given
    ledger.add(txn(100L, DUE, RENT_AMOUNT, "임대인", "12월 월세", rent));
    EasyTransaction bank = txn(203L, DUE, RENT_AMOUNT, "가명 임대인", "월세 이체", null);
    ledger.add(bank);

    // when
    var result = service.pair(bank);

    // then
    assertThat(result.pairing()).isEqualTo(Pairing.DUPLICATE);
    assertThat(bank.getAccount()).isNull();
  }

  @Test
  @DisplayName("given 날짜·단서는 맞는데 금액이 다름 when 짝짓기 then AMOUNT_MISMATCH(확인 질문)와 추천 계정")
  void givenDifferentAmount_whenPair_thenAmountMismatch() {
    // given
    EasyTransaction bank = txn(204L, DUE, RENT_AMOUNT + 50_000, "가명 임대인", "월세 이체", null);

    // when
    var result = service.pair(bank);

    // then
    assertThat(result.pairing()).isEqualTo(Pairing.AMOUNT_MISMATCH);
    assertThat(bank.getAccount()).isSameAs(rent);
  }

  @Test
  @DisplayName("given 예정일+3일이 지났는데 거래 없음 when 확인 질문 then 은행 수집 확인을 묻는 한 건")
  void givenDuePassedWithoutTxn_whenChecks_thenQuestion() {
    // given
    LocalDate today = DUE.plusDays(4);

    // when
    var checks = service.checks(BID, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31), today);

    // then
    assertThat(checks).singleElement().satisfies(check -> {
      assertThat(check.dueDate()).isEqualTo(DUE);
      assertThat(check.message()).contains("12월 25일 월세 1,230,000원").contains("은행 자료");
    });
    assertThat(service.upcoming(BID, YearMonth.of(2026, 12), today).items()).isEmpty();
  }

  @Test
  @DisplayName("given 예정일 3일 전 when 먼저 알리기 후보 then 「25일 월세 123만 원 나가요」")
  void givenThreeDaysBefore_whenHeadsUps_thenMessage() {
    // given
    LocalDate today = DUE.minusDays(3);

    // when
    var heads = service.headsUps(BID, today);

    // then
    assertThat(heads).singleElement().satisfies(h -> {
      assertThat(h.message()).isEqualTo("25일 월세 123만 원 나가요");
      assertThat(h.daysLeft()).isEqualTo(3);
    });
    assertThat(service.headsUps(BID, DUE.minusDays(4))).isEmpty();
  }

  @Test
  @DisplayName("given 수입 항목 when 고정 지출 등록 then 거절하고 저장하지 않는다")
  void givenIncomeAccount_whenCreate_thenRejected() {
    // given
    EasyAccount tuition = account(21L, "INCOME_TUITION", "수강료", EasyAccountDirection.INCOME);
    when(accounts.findById(21L)).thenReturn(Optional.of(tuition));
    var request = new EasyFixedExpenseService.Request(BID, "월세", 21L, RENT_AMOUNT, 25, "월세", "2026-12");

    // when / then
    assertThatThrownBy(() -> service.create(request)).isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("지출 항목");
    verify(repository, never()).save(any());
  }

  @Test
  @DisplayName("given 등록·수정 요청 when 저장 then 이름·금액·날짜·단서·시작월이 바뀐다")
  void givenValidRequest_whenCreateAndUpdate_thenSavedAndChanged() {
    // given
    when(accounts.findById(11L)).thenReturn(Optional.of(rent));
    when(repository.save(any())).thenAnswer(inv -> {
      EasyFixedExpense saved = inv.getArgument(0);
      ReflectionTestUtils.setField(saved, "fixedExpenseId", 9L);
      return saved;
    });
    var created = service.create(new EasyFixedExpenseService.Request(BID, " 관리비 ", 11L, 100_000L, 31, " ", "2026-12"));
    when(repository.findByFixedExpenseIdAndBusinessId(9L, BID)).thenReturn(Optional.of(monthlyRent));

    // when
    var updated = service.update(9L, new EasyFixedExpenseService.Request(BID, "월세", 11L, 1_240_000L, 24, "임대", "2027-01"));

    // then
    assertThat(created.name()).isEqualTo("관리비");
    assertThat(created.matchHint()).isNull();
    assertThat(updated.amount()).isEqualTo(1_240_000L);
    assertThat(updated.dayOfMonth()).isEqualTo(24);
    assertThat(updated.startMonth()).isEqualTo("2027-01");
  }

  @Test
  @DisplayName("given 등록된 고정 지출 when 삭제 then 물리 삭제(짝지어진 거래는 FK SET NULL로 남는다)")
  void givenFixedExpense_whenDelete_thenPhysicalDelete() {
    // given
    when(repository.findByFixedExpenseIdAndBusinessId(1L, BID)).thenReturn(Optional.of(monthlyRent));

    // when
    service.delete(BID, 1L);

    // then
    verify(repository).delete(monthlyRent);
    verify(txns, never()).delete(any());
  }

  @Test
  @DisplayName("given 31일 등록 when 30일까지인 달 then 말일을 예정일로 본다")
  void givenDay31_whenShortMonth_thenLastDay() {
    // given
    var fe = new EasyFixedExpense(BID, "관리비", rent, 1L, 31, null, YearMonth.of(2026, 1));

    // when / then
    assertThat(fe.dueDate(YearMonth.of(2026, 11))).isEqualTo(LocalDate.of(2026, 11, 30));
    assertThat(EasyFixedExpenseService.nearestDue(fe, LocalDate.of(2026, 12, 2))).isEqualTo(LocalDate.of(2026, 11, 30));
  }
}
