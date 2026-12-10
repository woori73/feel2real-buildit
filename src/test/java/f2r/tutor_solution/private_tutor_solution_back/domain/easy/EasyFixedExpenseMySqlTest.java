package f2r.tutor_solution.private_tutor_solution_back.domain.easy;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.CollectionParsedRow;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyTxnRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTransaction;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyAccountRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyBusinessRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyTransactionRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyCollectionIngestService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyFinancialStatementService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyFixedExpenseService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLedgerAutopilot;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLedgerService;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 고정 지출 — 실제 저장 경로(직접 입력·수집·분개 엔진·FK)로 확인한다. 금액·이름은 모두 가짜 값. */
@SpringBootTest
class EasyFixedExpenseMySqlTest {

  private static final LocalDate DUE = LocalDate.of(2026, 11, 25);
  private static final long RENT = 1_230_000L;

  @Autowired EasyBusinessRepository businesses;
  @Autowired EasyAccountRepository accounts;
  @Autowired EasyTransactionRepository transactions;
  @Autowired EasyCollectionIngestService ingest;
  @Autowired EasyLedgerService ledger;
  @Autowired EasyFixedExpenseService fixedExpenses;
  @Autowired EasyFinancialStatementService financial;
  @Autowired jakarta.persistence.EntityManager entities;

  @Test
  @Transactional
  void givenRentAlreadyPostedByDirectInput_whenBankTransferCollected_thenOnePostingAndDuplicateQuestion() {
    // given — 고정 지출 등록 전에 직접 입력해 분개까지 끝난 월세(원장 결정: 그대로 둔다)
    long bid = business().getBusinessId();
    long rentAccount = accounts.findByCode("EXPENSE_RENT").orElseThrow().getAccountId();
    long legacy = ledger.createTxn(new EasyTxnRequest(bid, DUE, "EXPENSE", RENT, null, "가명 임대인", "11월 월세",
        "계좌이체", null, null, rentAccount, null, null, null)).txnId();
    var fixed = fixedExpenses.create(new EasyFixedExpenseService.Request(bid, "월세", rentAccount, RENT, 25, "월세", "2026-11"));

    // when — 같은 날 은행 이체가 수집됨
    ingest.ingestSiteRows(bid, "test-bank", "rent-", "rent-bank.csv", List.of(bankRow(DUE, RENT, "rent-1")));

    // then
    var bank = rows(bid).stream().filter(t -> t.getTxnId() != legacy).findFirst().orElseThrow();
    assertThat(bank.getLedgerQuestion()).isEqualTo(EasyLedgerAutopilot.DUPLICATE);
    assertThat(bank.getFixedExpenseId()).isEqualTo(fixed.fixedExpenseId());
    assertThat(financial.incomeStatement(bid, DUE.withDayOfMonth(1), DUE.plusDays(5)).expense()).isEqualTo(RENT);
    assertThat(fixedExpenses.upcoming(bid, YearMonth.from(DUE), DUE).items()).isEmpty();
  }

  @Test
  @Transactional
  void givenFutureDirectInput_whenSaved_thenScheduledOutsideProfitAndShownAsUpcoming() {
    // given
    long bid = business().getBusinessId();
    long rentAccount = accounts.findByCode("EXPENSE_RENT").orElseThrow().getAccountId();
    LocalDate today = LocalDate.now(KstTime.ZONE);
    LocalDate future = today.plusDays(5);

    // when
    long id = ledger.createTxn(new EasyTxnRequest(bid, future, "EXPENSE", 50_000L, null, "가명 거래처", "예정 지출",
        "계좌이체", null, null, rentAccount, null, null, null)).txnId();

    // then
    assertThat(transactions.findById(id).orElseThrow().isLedgerScheduled()).isTrue();
    assertThat(financial.incomeStatement(bid, future, future).expense()).isZero();
    assertThat(fixedExpenses.upcoming(bid, YearMonth.from(future), today).items())
        .extracting(EasyFixedExpenseService.Item::kind).containsExactly("SCHEDULED");
  }

  @Test
  @Transactional
  void givenPairedFixedExpense_whenDeleted_thenTransactionAndPostingRemain() {
    // given
    long bid = business().getBusinessId();
    long rentAccount = accounts.findByCode("EXPENSE_RENT").orElseThrow().getAccountId();
    var fixed = fixedExpenses.create(new EasyFixedExpenseService.Request(bid, "월세", rentAccount, RENT, 25, "월세", "2026-11"));
    ingest.ingestSiteRows(bid, "test-bank", "rent-del-", "rent-del.csv", List.of(bankRow(DUE, RENT, "rent-2")));
    var paired = rows(bid).getFirst();
    assertThat(paired.getFixedExpenseId()).isEqualTo(fixed.fixedExpenseId());

    // when
    fixedExpenses.delete(bid, fixed.fixedExpenseId());
    entities.flush();
    entities.clear();

    // then
    assertThat(transactions.findById(paired.getTxnId()).orElseThrow().getFixedExpenseId()).isNull();
    assertThat(financial.incomeStatement(bid, DUE.withDayOfMonth(1), DUE.plusDays(5)).expense()).isEqualTo(RENT);
    assertThat(fixedExpenses.list(bid)).isEmpty();
  }

  private EasyBusiness business() {
    return businesses.saveAndFlush(EasyBusiness.builder().code("TEST-" + UUID.randomUUID().toString().substring(0, 12))
        .name("합성 학원").active(true).sortOrder(100).build());
  }

  private List<EasyTransaction> rows(long bid) {
    return transactions.findByBusiness_BusinessIdAndOccurredOnBetweenOrderByOccurredOnDescTxnIdDesc(
        bid, LocalDate.of(2000, 1, 1), LocalDate.of(2100, 1, 1));
  }

  private static CollectionParsedRow bankRow(LocalDate date, long amount, String ref) {
    return new CollectionParsedRow(1, Map.of("data", "fixture"), "{\"data\":\"fixture\"}", date, "EXPENSE", amount,
        "가명 건물주", "월세 이체", "계좌이체", null, null, null, null, ref, null);
  }
}
