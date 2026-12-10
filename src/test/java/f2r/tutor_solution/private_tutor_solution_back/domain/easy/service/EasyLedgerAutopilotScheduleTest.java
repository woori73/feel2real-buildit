package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyAccount;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyAccountDirection;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyFixedExpense;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyJournalEntry;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyJournalStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTransaction;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTxnDirection;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyAccountRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyAnnualClosingRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyBusinessRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyFixedExpenseRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyJournalEntryRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyJournalLineRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyLedgerMerchantRuleRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyTransactionRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 원장 결정 2026-12-10 — 미래 날짜 지출은 「예정」(손익 제외), 이미 분개된 25일 월세는 그대로 두고 은행 이체가 들어오면 중복 분개하지 않는다.
 * 금액·이름은 모두 가짜 값.
 */
class EasyLedgerAutopilotScheduleTest {

  static final long BID = 7L;
  static final long RENT_AMOUNT = 1_230_000L;
  static final LocalDate DUE = LocalDate.of(2026, 12, 25);

  final EasyBusinessRepository businesses = mock(EasyBusinessRepository.class);
  final EasyTransactionRepository txns = mock(EasyTransactionRepository.class);
  final EasyAccountRepository accounts = mock(EasyAccountRepository.class);
  final EasyLedgerMerchantRuleRepository rules = mock(EasyLedgerMerchantRuleRepository.class);
  final EasyJournalService journal = mock(EasyJournalService.class);
  final EasyCorrectionService corrections = mock(EasyCorrectionService.class);
  final EasyFixedExpenseRepository fixedRepository = mock(EasyFixedExpenseRepository.class);
  final EasyFixedExpenseService fixedExpenses = new EasyFixedExpenseService(fixedRepository, txns, accounts,
      mock(EasyBusinessScopeGuard.class));
  final EasyLedgerAutopilot autopilot = new EasyLedgerAutopilot(businesses, txns, accounts, rules, journal,
      corrections, fixedExpenses);

  final List<EasyTransaction> ledger = new ArrayList<>();
  EasyBusiness business;
  EasyAccount rent;

  @BeforeEach
  void setUp() {
    business = EasyBusiness.builder().code("TEST").name("가짜 학원").active(true).build();
    ReflectionTestUtils.setField(business, "businessId", BID);
    rent = EasyAccount.builder().code("EXPENSE_RENT").name("임차료").direction(EasyAccountDirection.EXPENSE).active(true).build();
    ReflectionTestUtils.setField(rent, "accountId", 11L);
    var monthlyRent = new EasyFixedExpense(BID, "월세", rent, RENT_AMOUNT, 25, "월세", YearMonth.of(2026, 11));
    ReflectionTestUtils.setField(monthlyRent, "fixedExpenseId", 1L);
    when(fixedRepository.findByBusinessIdOrderByDayOfMonthAscFixedExpenseIdAsc(BID)).thenReturn(List.of(monthlyRent));
    when(txns.findByBusiness_BusinessIdAndDirectionAndOccurredOnBetween(eq(BID), eq(EasyTxnDirection.EXPENSE), any(), any()))
        .thenAnswer(inv -> {
          LocalDate from = inv.getArgument(2);
          LocalDate to = inv.getArgument(3);
          return ledger.stream().filter(t -> !t.getOccurredOn().isBefore(from) && !t.getOccurredOn().isAfter(to)).toList();
        });
    when(txns.duplicateCandidates(anyLong(), any(), any(), anyLong(), any(), anyBoolean(), any())).thenReturn(List.of());
    when(rules.findByBusinessIdAndDirectionAndMerchantKeyIn(anyLong(), any(), any())).thenReturn(List.of());
    when(businesses.lockById(BID)).thenReturn(Optional.of(business));
    today(LocalDate.of(2026, 12, 10));
  }

  void today(LocalDate day) {
    autopilot.useClock(Clock.fixed(day.atStartOfDay(KstTime.ZONE).toInstant().plusSeconds(3600), KstTime.ZONE));
  }

  EasyTransaction txn(long id, LocalDate day, long amount, String counterparty, String description, EasyAccount account,
      String sourceKind) {
    EasyTransaction txn = EasyTransaction.builder().business(business).occurredOn(day).direction(EasyTxnDirection.EXPENSE)
        .amount(amount).counterparty(counterparty).description(description).payMethod("계좌이체").account(account)
        .sourceKind(sourceKind).build();
    ReflectionTestUtils.setField(txn, "txnId", id);
    ledger.add(txn);
    return txn;
  }

  @Test
  @DisplayName("given 오늘(12/10)보다 미래인 12/25 지출 직접 입력 when 저장 then 예정으로 두고 분개하지 않는다")
  void givenFutureManualExpense_whenSaved_thenScheduledWithoutPosting() {
    // given
    EasyTransaction manual = txn(1L, DUE, RENT_AMOUNT, "임대인", "1월 월세", rent, null);

    // when
    autopilot.saved(manual, false, true, false, null);

    // then
    assertThat(manual.isLedgerScheduled()).isTrue();
    assertThat(manual.getLedgerQuestion()).isNull();
    verify(journal, never()).repost(any());
  }

  @Test
  @DisplayName("given 미래 날짜 수집 행(카드·은행·파일) when 자동 분개 then 예정으로 막는다")
  void givenFutureCollectedRow_whenSaved_thenNotAutoPosted() {
    // given
    EasyTransaction collected = txn(2L, LocalDate.of(2026, 12, 11), 5_000L, "가게", "카드", null, "MCP_SITE");

    // when
    autopilot.saved(collected, true, false, false, "SOURCE:TEST");

    // then
    assertThat(collected.isLedgerScheduled()).isTrue();
    verify(journal, never()).repost(any());
  }

  @Test
  @DisplayName("given 오늘 날짜 지출 when 저장 then 예정이 아니다(오늘까지는 실제 거래)")
  void givenTodayExpense_whenSaved_thenNotScheduled() {
    // given
    EasyTransaction todayTxn = txn(3L, LocalDate.of(2026, 12, 10), 5_000L, "가게", "카드", rent, null);

    // when
    autopilot.saved(todayTxn, false, true, false, null);

    // then
    assertThat(todayTxn.isLedgerScheduled()).isFalse();
    verify(journal).repost(todayTxn);
  }

  @Test
  @DisplayName("given 이미 분개된 12/25 월세(원장 결정: 그대로 둠) when 12/25 은행 이체가 수집됨 then 중복 확인으로 올리고 두 번 분개하지 않는다")
  void givenLegacyPostedRent_whenBankTransferCollected_thenDuplicateQuestionWithoutSecondPosting() {
    // given — 고정 지출 등록 전에 직접 입력해 분개까지 된 12/25 임차료. 손대지 않는다.
    EasyTransaction legacy = txn(10L, DUE, RENT_AMOUNT, "임대인", "12월 월세", rent, null);
    today(DUE.plusDays(1));
    EasyTransaction bank = txn(11L, DUE, RENT_AMOUNT, "가명 임대인", "월세 이체", null, "MCP_SITE");

    // when
    autopilot.saved(bank, true, false, false, null);

    // then
    assertThat(bank.getLedgerQuestion()).isEqualTo(EasyLedgerAutopilot.DUPLICATE);
    assertThat(bank.getFixedExpenseId()).isEqualTo(1L);
    assertThat(legacy.getLedgerQuestion()).isNull();
    assertThat(legacy.isLedgerScheduled()).isFalse();
    verify(journal, never()).repost(any());
  }

  @Test
  @DisplayName("given 같은 달 월세 거래 없음 when 예정일+2일 은행 이체 수집 then 고정 지출로 짝지어 한 번 분개한다")
  void givenNoRentYet_whenMatchingBankTransfer_thenPostedOnceAsFixed() {
    // given
    today(DUE.plusDays(3));
    EasyTransaction bank = txn(12L, DUE.plusDays(2), RENT_AMOUNT, "가명 임대인", "월세 이체", null, "MCP_SITE");

    // when
    autopilot.saved(bank, true, false, false, null);

    // then
    assertThat(bank.getLedgerQuestion()).isNull();
    assertThat(bank.getAccount()).isSameAs(rent);
    assertThat(bank.getLedgerAutoBasis()).isEqualTo("FIXED:1");
    verify(journal, times(1)).repost(bank);
  }

  @Test
  @DisplayName("given 금액이 다른 월세 이체 when 수집 then 금액 확인 질문(기존 ledger questions 흐름)으로 올린다")
  void givenDifferentAmount_whenCollected_thenFixedAmountQuestion() {
    // given
    today(DUE.plusDays(1));
    EasyTransaction bank = txn(13L, DUE, RENT_AMOUNT + 10_000, "가명 임대인", "월세 이체", null, "MCP_SITE");

    // when
    autopilot.saved(bank, true, false, false, null);
    when(txns.findByBusiness_BusinessIdAndLedgerQuestionIsNotNullAndOccurredOnBetweenOrderByOccurredOnAscTxnIdAsc(
        eq(BID), any(), any(), any())).thenReturn(List.of(bank));
    var question = autopilot.questions(BID, DUE.withDayOfMonth(1), DUE).getFirst();

    // then
    assertThat(bank.getLedgerQuestion()).isEqualTo(EasyLedgerAutopilot.FIXED_AMOUNT);
    assertThat(question.message()).contains("금액이 달라요");
    assertThat(question.suggested().choice()).isEqualTo("EXPENSE_RENT");
    verify(journal, never()).repost(any());
  }

  @Test
  @DisplayName("given 예정 거래 when 그날이 되어 releaseDue then 장부 규칙대로 분개한다")
  void givenScheduledTxn_whenDateArrives_thenPosted() {
    // given
    EasyTransaction manual = txn(14L, DUE, RENT_AMOUNT, "임대인", "1월 월세", rent, null);
    autopilot.saved(manual, false, true, false, null);
    today(DUE);
    when(txns.findByLedgerScheduledTrueAndOccurredOnLessThanEqualOrderByTxnIdAsc(DUE)).thenReturn(List.of(manual));

    // when
    int released = autopilot.releaseDue();

    // then
    assertThat(released).isEqualTo(1);
    assertThat(manual.isLedgerScheduled()).isFalse();
    verify(journal, times(1)).repost(manual);
  }

  @Test
  @DisplayName("given 예정 거래 when 분개 엔진 repost then 기존 분개만 무효화하고 새 분개를 만들지 않는다")
  void givenScheduledTxn_whenRepost_thenNoNewEntry() {
    // given
    var entries = mock(EasyJournalEntryRepository.class);
    var lines = mock(EasyJournalLineRepository.class);
    var engine = new EasyJournalService(entries, lines, accounts, mock(EasyAnnualClosingRepository.class));
    EasyTransaction manual = txn(15L, DUE, RENT_AMOUNT, "임대인", "1월 월세", rent, null);
    manual.markScheduled();
    EasyJournalEntry old = mock(EasyJournalEntry.class);
    when(entries.findByTxn_TxnIdAndStatusOrderByEntryIdDesc(15L, EasyJournalStatus.POSTED)).thenReturn(List.of(old));

    // when
    engine.repost(manual);

    // then
    verify(old).voidEntry();
    verify(entries, never()).save(any());
  }
}
