package f2r.tutor_solution.private_tutor_solution_back.domain.easy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.CollectionParsedRow;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyTxnRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyAnnualClosing;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTransaction;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTxnDirection;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyAccountRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyBusinessRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyCollectionRawRecordRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyTransactionRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyReviewResolveRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyTaxClassificationRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTaxClassification;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyLedgerMerchantRule;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyCorrectionLogRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyLedgerMerchantRuleRepository;
import jakarta.servlet.http.Cookie;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;

@SpringBootTest
@AutoConfigureMockMvc
class EasyLedgerAutopilotMySqlTest {

  private static final LocalDate NOVEMBER = LocalDate.of(2026, 11, 20);
  private static final String SUPPLIES = "EXPENSE_SUPPLIES";
  @Autowired EasyAuditService audit;
  @Autowired org.springframework.jdbc.core.JdbcTemplate db;
  @Autowired jakarta.persistence.EntityManager entities;
  @Autowired EasyCorrectionLogRepository corrections;
  @Autowired EasyLedgerMerchantRuleRepository rules;
  @Autowired EasyBusinessRepository businesses;
  @Autowired EasyAccountRepository accounts;
  @Autowired EasyTransactionRepository transactions;
  @Autowired EasyCollectionRawRecordRepository raw;
  @Autowired EasyCollectionIngestService ingest;
  @Autowired EasyLedgerService ledger;
  @Autowired EasyLedgerAutopilot autopilot;
  @Autowired EasyFinancialStatementService financial;
  @Autowired EasyTaxReports reports;
  @Autowired EasyStatusReport statusReport;
  @Autowired EasyTaxFiles files;
  @Autowired CoordinatorService codi;
  @Autowired UserRepository users;
  @Autowired JwtTokenProvider jwt;
  @Autowired MockMvc mvc;
  @MockitoSpyBean EasyTutorAccessService access;

  @Test
  @Transactional
  void givenOwnRule_whenCollecting_thenPostedWithRawReferenceAndDashboardMatchesJournal() {
    // given
    var business = business();
    long bid = business.getBusinessId();
    autopilot.applyRule(bid, EasyTxnDirection.EXPENSE, "가게", SUPPLIES, false);
    saved(bid, NOVEMBER, "기존 수입", 7_705_000, "INCOME", "INCOME_TUITION");
    saved(bid, NOVEMBER, "기존 지출", 4_433_838, "EXPENSE", SUPPLIES);
    // when
    var result = ingest.ingestSiteRows(bid, "test-card", "rule-", "rule-card.csv",
        List.of(row(NOVEMBER, "가게", 3_576_856, "ref-one", "카드 1건")));
    // then
    var item = rows(bid).stream().filter(t -> "가게".equals(t.getCounterparty())).findFirst().orElseThrow();
    assertThat(item.getLedgerAutoBasis()).startsWith("RULE:");
    assertThat(item.getLedgerQuestion()).isNull();
    assertThat(item.getSourceRef()).contains("rule-card.csv");
    assertThat(raw.findAllByRun_RunIdOrderByRawIdAsc(result.run().runId()).getFirst().getImportRowId()).isNotNull();
    var screen = ledger.profit(bid, NOVEMBER.withDayOfMonth(1), NOVEMBER.plusDays(10));
    var journal = financial.incomeStatement(bid, NOVEMBER.withDayOfMonth(1), NOVEMBER.plusDays(10));
    assertThat(screen.income()).isEqualTo(journal.revenue()).isEqualTo(7_705_000);
    assertThat(screen.expense()).isEqualTo(journal.expense()).isEqualTo(8_010_694);
  }

  @Test
  @Transactional
  void givenOneThenTwoPastSelections_whenNewTransactionsArrive_thenOnlyTwoAreHigh() {
    // given
    long bid = business().getBusinessId();
    saved(bid, NOVEMBER.minusDays(2), "준비물점", 100, "EXPENSE", SUPPLIES);
    // when
    long one = saved(bid, NOVEMBER.minusDays(1), "준비물점", 200, "EXPENSE", null);
    saved(bid, NOVEMBER, "준비물점", 300, "EXPENSE", SUPPLIES);
    long two = saved(bid, NOVEMBER.plusDays(1), " 준비물점 ", 400, "EXPENSE", null);
    // then
    assertThat(transactions.findById(one).orElseThrow().getLedgerQuestion()).isNotBlank();
    assertThat(transactions.findById(two).orElseThrow().getLedgerAutoBasis()).isEqualTo("HISTORY:2");
  }

  @Test
  @Transactional
  void givenPostedDirectTransaction_whenCollectedCopyIsAnswered_thenNoDuplicatePostingAndTenantSummaryIsScoped() throws Exception {
    // given
    var business = business();
    long bid = business.getBusinessId();
    var owner = actor("TUTOR");
    doReturn(business).when(access).requireAllowedBusiness(owner, bid);
    doReturn(List.of(f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse.from(business)))
        .when(access).allowedBusinesses(owner);
    var other = actor("TUTOR");
    doThrow(new AccessDeniedException("다른 사업체")).when(access).requireAllowedBusiness(other, bid);
    saved(bid, NOVEMBER, "마트", 34_000, "EXPENSE", SUPPLIES);
    ingest.ingestSiteRows(bid, "test-card", "dupe-", "dupe-card.csv",
        List.of(row(NOVEMBER, "마트", 34_000, "ref-copy", "테스트")));
    var question = autopilot.questions(bid, NOVEMBER, NOVEMBER).getFirst();
    assertThat(question.duplicate()).isTrue();
    assertThat(journalExpense(bid)).isEqualTo(34_000);
    // when
    var args = JsonMapper.builder().build().valueToTree(Map.of(
        "answers", List.of(Map.of("txnId", question.txnId(), "choice", "SAME", "remember", false))));
    var draft = codi.requestLedgerChange(owner, "test-grant", "LEDGER_ANSWER", "dupe-001", bid, args, "");
    // then
    assertThat(journalExpense(bid)).isEqualTo(34_000);
    assertThat(autopilot.count(bid, NOVEMBER, NOVEMBER)).isEqualTo(1);
    assertThatThrownBy(() -> codi.ledgerQuestions(other, bid, "2026-11")).isInstanceOf(AccessDeniedException.class);
    var confirmed = codi.confirmFromChat(owner, (String) draft.get("jobId"), (String) draft.get("planHash"), "");
    assertThat(confirmed.get("status")).isEqualTo("completed");
    assertThat(codi.confirmFromChat(owner, (String) draft.get("jobId"), (String) draft.get("planHash"), ""))
        .containsEntry("status", "completed");
    assertThat(journalExpense(bid)).isEqualTo(34_000);
    assertThat(autopilot.count(bid, NOVEMBER, NOVEMBER)).isZero();
    assertThat(codi.ledgerSummary(owner, bid, "2026-11-01", "2026-11-30"))
        .containsKeys("dashboard", "questions").doesNotContainKeys("revenue", "expense", "netIncome", "unposted");
    assertThat(codi.ledgerSummary(actor("ADMIN"), bid, "2026-11-01", "2026-11-30")).containsKey("revenue");
  }

  @Test
  @Transactional
  void givenPendingTransaction_whenOwnerRemembersAnswer_thenFilingMatchesJournalAndPackIsPrivate() throws Exception {
    // given
    var business = business();
    long bid = business.getBusinessId();
    long txn = saved(bid, NOVEMBER, "재료점", 4_300, "EXPENSE", null);
    assertThatThrownBy(() -> reports.filing(bid, 2026)).hasMessageContaining("확인할 거래 1건");
    // when
    var admin = actor("ADMIN");
    var args = JsonMapper.builder().build().valueToTree(Map.of(
        "answers", List.of(Map.of("txnId", txn, "choice", SUPPLIES, "remember", true))));
    var draft = codi.requestLedgerChange(admin, "test-grant", "LEDGER_ANSWER", "learn-001", bid, args, "");
    assertThat(journalExpense(bid)).isZero();
    codi.confirmFromChat(admin, (String) draft.get("jobId"), (String) draft.get("planHash"), "");
    saved(bid, NOVEMBER, "재료점", 700, "EXPENSE", null);
    // then
    assertThat(journalExpense(bid)).isEqualTo(5_000);
    var filing = unzip(reports.filing(bid, 2026).bytes());
    assertThat(filing).containsKeys("hometax-guide.pdf", "hometax-guide.html", "balance-sheet.csv");
    assertThat(new String(filing.get("income-statement.csv"), StandardCharsets.UTF_8)).contains("소모품비", "\"5000\"");
    assertThat(new String(filing.get("hometax-guide.pdf"), 0, 4, StandardCharsets.US_ASCII)).isEqualTo("%PDF");
    var pack = reports.accountant(bid, 2026);
    assertThat(unzip(pack.bytes())).containsOnlyKeys("journal.csv", "general-ledger.csv", "trial-balance.csv",
        "evidence-references.csv", "automatic-basis.csv");
    String route = files.save(bid, pack.filename(), pack.bytes());
    var owner = actor("TUTOR");
    var other = actor("TUTOR");
    doReturn(business).when(access).requireAllowedBusiness(owner, bid);
    doThrow(new AccessDeniedException("다른 사업체")).when(access).requireAllowedBusiness(other, bid);
    mvc.perform(get(route).cookie(cookie(owner))).andExpect(status().isOk());
    mvc.perform(get(route).cookie(cookie(other))).andExpect(status().isNotFound());
    mvc.perform(get(route).cookie(cookie(actor("STUDENT")))).andExpect(status().isNotFound());
  }

  @Test
  void givenTwoConcurrentImports_whenSameRawRowArrives_thenOneTransactionIsPosted() throws Exception {
    // given
    long bid = business().getBusinessId();
    autopilot.applyRule(bid, EasyTxnDirection.EXPENSE, "동시수집", SUPPLIES, false);
    var same = row(NOVEMBER, "동시수집", 5000, "same-external", "동시 실행 합성 거래");
    var start = new CountDownLatch(1);
    // when
    try (var pool = Executors.newFixedThreadPool(2)) {
      var first = pool.submit(() -> { start.await(); return ingest.ingestSiteRows(bid, "same-source", "a-", "a-run", List.of(same)); });
      var second = pool.submit(() -> { start.await(); return ingest.ingestSiteRows(bid, "same-source", "b-", "b-run", List.of(same)); });
      start.countDown();
      first.get(30, TimeUnit.SECONDS);
      second.get(30, TimeUnit.SECONDS);
    }
    // then
    assertThat(rows(bid)).hasSize(1);
    assertThat(journalExpense(bid)).isEqualTo(5_000);
  }

  @Test
  @Transactional
  void excludingPostedTransactionVoidsItsJournalAndLegacyResolutionsClearQuestions() {
    long bid = business().getBusinessId();
    long id = saved(bid, NOVEMBER, "검토", 4200, "EXPENSE", SUPPLIES);
    var txn = transactions.findById(id).orElseThrow();
    txn.askLedgerQuestion("MEDIUM"); // A legacy review can coexist with an active posting.
    autopilot.applyAnswers(bid, List.of(new EasyLedgerAutopilot.Answer(id, "PRIVATE", false)));
    assertThat(journalExpense(bid)).isZero();
    assertThat(ledger.profit(bid, NOVEMBER, NOVEMBER).expense()).isZero();

    long next = saved(bid, NOVEMBER, "교재점", 4300, "EXPENSE", null);
    long review = audit.flagBusinessCheck(next, "확인").reviewId();
    long account = accounts.findByCode(SUPPLIES).orElseThrow().getAccountId();
    audit.resolve(review, new EasyReviewResolveRequest("학원 물품", bid, account, null, null, false), "owner");
    assertThat(autopilot.count(bid, NOVEMBER, NOVEMBER)).isZero();
    assertThat(journalExpense(bid)).isEqualTo(4300);

    transactions.findById(next).orElseThrow().askLedgerQuestion("MEDIUM");
    ledger.assignTaxClassification(next, new EasyTaxClassificationRequest("NOT_EXPENSE"));
    assertThat(autopilot.count(bid, NOVEMBER, NOVEMBER)).isZero();
    assertThat(ledger.profit(bid, NOVEMBER, NOVEMBER).expense()).isEqualTo(journalExpense(bid)).isZero();
    ledger.assignTaxClassification(next, new EasyTaxClassificationRequest("EXPENSE_DEDUCTIBLE_CANDIDATE"));
    assertThat(ledger.profit(bid, NOVEMBER, NOVEMBER).expense()).isEqualTo(journalExpense(bid)).isEqualTo(4300);
  }

  @Test
  @Transactional
  void memoKeepsRuleBasisAndManualDuplicateWaitsEvenAfterAccountEdit() {
    long bid = business().getBusinessId();
    autopilot.applyRule(bid, EasyTxnDirection.EXPENSE, "문구점", SUPPLIES, false);
    ingest.ingestSiteRows(bid, "test-card", "edit-", "edit.csv", List.of(row(NOVEMBER, "문구점", 880, "edit1", "원본")));
    var original = rows(bid).getFirst();
    String basis = original.getLedgerAutoBasis();
    Long account = original.getAccount().getAccountId();
    ledger.updateTxn(original.getTxnId(), new EasyTxnRequest(bid, NOVEMBER, "EXPENSE", 880L, original.getCategory(),
        "문구점", original.getDescription(), original.getPayMethod(), "메모만 변경", null, account, null, null, "CREDIT_CARD"));
    assertThat(original.getLedgerAutoBasis()).isEqualTo(basis).startsWith("RULE:");
    assertThat(original.isLedgerAccountSelected()).isFalse();
    assertThat(db.queryForObject("select count(*) from easy_journal_entries where txn_id=?", Long.class, original.getTxnId()))
        .isEqualTo(1);
    long copy = saved(bid, NOVEMBER, "문구점", 880, "EXPENSE", SUPPLIES);
    Long changed = accounts.findByCode("EXPENSE_FEE").orElseThrow().getAccountId();
    ledger.updateTxn(copy, new EasyTxnRequest(bid, NOVEMBER, "EXPENSE", 880L, null,
        "문구점", "설명", "CARD", null, null, changed, null, null, "CREDIT_CARD"));
    assertThat(transactions.findById(copy).orElseThrow().getLedgerQuestion()).isEqualTo("DUPLICATE");
    assertThat(ledger.profit(bid, NOVEMBER, NOVEMBER).expense()).isEqualTo(journalExpense(bid)).isEqualTo(880);
    autopilot.applyAnswers(bid, List.of(new EasyLedgerAutopilot.Answer(copy, "EXPENSE_FEE", false)));
    assertThat(journalExpense(bid)).isEqualTo(1760);
    ledger.updateTxn(original.getTxnId(), new EasyTxnRequest(bid, NOVEMBER, "EXPENSE", 880L, null,
        "문구점", original.getDescription(), "CARD", "계정 변경", null, changed, null, null, "CREDIT_CARD"));
    assertThat(original.isLedgerAccountSelected()).isTrue();
    assertThat(original.getLedgerAutoBasis()).isNull();
    assertThat(journalExpense(bid)).isEqualTo(1760);
  }

  @Test
  @Transactional
  void automaticRuleRecordsReviewChangeAndAcademyCardSalesPostToTuition() {
    long bid = businesses.saveAndFlush(EasyBusiness.builder().code("ACADEMY-876543211").name("테스트 학원")
        .active(true).build()).getBusinessId();
    autopilot.applyRule(bid, EasyTxnDirection.EXPENSE, "가게", SUPPLIES, false);
    ingest.ingestSiteRows(bid, "test-card", "log-", "log.csv", List.of(row(NOVEMBER, "가게", 330, "log1", "구입")));
    var expense = rows(bid).getFirst();
    assertThat(corrections.findByTxn_TxnIdOrderByLogIdDesc(expense.getTxnId())).singleElement().satisfies(log -> {
      assertThat(log.getBeforeJson()).contains("\"taxClassification\":\"REVIEW_REQUIRED\"");
      assertThat(log.getAfterJson()).contains("\"taxClassification\":null");
      assertThat(log.getRequestedBy()).isEqualTo("autopilot");
    });
    String rawSale = "{\"site\":\"CREFIA_CARDSALES\",\"dataset\":\"CARD_SALES\"}";
    ingest.ingestSiteRows(bid, "crefia-sale", "sale-", "sale.csv", List.of(new CollectionParsedRow(1, Map.of(),
        rawSale, NOVEMBER, "INCOME", 900L, "학생", "카드매출", "CARD", null, null, "CREDIT_CARD", null, "sale1", null)));
    var sale = rows(bid).stream().filter(t -> t.getDirection() == EasyTxnDirection.INCOME).findFirst().orElseThrow();
    assertThat(sale.getAccount().getCode()).isEqualTo("INCOME_TUITION");
    assertThat(sale.getLedgerAutoBasis()).isEqualTo("SOURCE:CREFIA_CARDSALES");
    assertThat(financial.incomeStatement(bid, NOVEMBER, NOVEMBER).revenue()).isEqualTo(900);
  }

  @Test
  @Transactional
  @org.junit.jupiter.api.DisplayName("given 카드매출 항목을 교재비로 정한 사업체 when 카드사 이름이 다른 카드매출 저장 then 묻지 않고 교재비로 분개한다")
  void cardSalesFollowTheAccountChosenForTheBusiness() {
    // given
    long bid = business().getBusinessId();
    autopilot.applyRule(bid, EasyTxnDirection.INCOME, "여신 카드매출", "INCOME_BOOKS", false);
    String raw = "{\"site\":\"CREFIA_CARDSALES\",\"dataset\":\"CARD_SALES\"}";

    // when
    ingest.ingestSiteRows(bid, "crefia-books", "books-", "books.csv", List.of(new CollectionParsedRow(1, Map.of(),
        raw, NOVEMBER, "INCOME", 700L, "삼성카드", "카드매출", "카드", null, null, "CREDIT_CARD", null, "books1", null)));

    // then
    var sale = rows(bid).getFirst();
    assertThat(sale.getAccount().getCode()).isEqualTo("INCOME_BOOKS");
    assertThat(sale.getLedgerQuestion()).isNull();
  }

  @Test
  @Transactional
  @org.junit.jupiter.api.DisplayName("given 출판사 수입 when 교재제작으로 답함 then 교재제작 매출로 분개한다")
  void incomeCanBeBookedAsBookProduction() {
    // given
    long bid = business().getBusinessId();
    long txn = saved(bid, NOVEMBER, "제작의뢰", 500, "INCOME", null);

    // when
    autopilot.applyAnswers(bid, List.of(new EasyLedgerAutopilot.Answer(txn, "INCOME_BOOK_PRODUCTION", false)));

    // then
    assertThat(transactions.findById(txn).orElseThrow().getAccount().getName()).isEqualTo("교재제작");
    assertThat(financial.incomeStatement(bid, NOVEMBER, NOVEMBER).revenue()).isEqualTo(500);
  }

  @Test
  @Transactional
  @org.junit.jupiter.api.DisplayName("given 전에 수강료로 분개한 카드사 when 학원 카드매출을 또 저장 then 다시 묻지 않고 수강료로 분개한다")
  void academyCardSalesFromKnownCardCompanyArePostedWithoutAsking() {
    // given
    long bid = businesses.saveAndFlush(EasyBusiness.builder().code("ACADEMY-876543212").name("테스트 학원")
        .active(true).build()).getBusinessId();
    String raw = "{\"site\":\"CREFIA_CARDSALES\",\"dataset\":\"CARD_SALES\"}";
    ingest.ingestSiteRows(bid, "crefia-known", "known1-", "known1.csv", List.of(new CollectionParsedRow(1, Map.of(),
        raw, NOVEMBER, "INCOME", 900L, "삼성카드", "카드매출", "카드", null, null, "CREDIT_CARD", null, "known1", null)));

    // when
    ingest.ingestSiteRows(bid, "crefia-known", "known2-", "known2.csv", List.of(new CollectionParsedRow(1, Map.of(),
        raw, NOVEMBER, "INCOME", 800L, "삼성카드", "카드매출", "카드", null, null, "CREDIT_CARD", null, "known2", null)));

    // then
    assertThat(rows(bid)).hasSize(2).allSatisfy(sale -> {
      assertThat(sale.getAccount().getCode()).isEqualTo("INCOME_TUITION");
      assertThat(sale.getLedgerQuestion()).isNull();
    });
  }

  @Test
  @Transactional
  void incomePrivateRuleAndAnswerAreRejectedAndExistingBadRuleRequiresReview() {
    long bid = business().getBusinessId();
    long first = saved(bid, NOVEMBER, "수입처", 100, "INCOME", null);
    assertThat(autopilot.questions(bid, NOVEMBER, NOVEMBER).getFirst().choices())
        .extracting(EasyLedgerAutopilot.Choice::choice).doesNotContain("PRIVATE");
    var bad = new EasyLedgerMerchantRule(bid, EasyTxnDirection.INCOME,
        transactions.findById(first).orElseThrow().getLedgerMerchantKey());
    bad.select(null, true);
    rules.save(bad);
    long next = saved(bid, NOVEMBER, "수입처", 200, "INCOME", null);
    var txn = transactions.findById(next).orElseThrow();
    assertThat(txn.getLedgerQuestion()).isNotNull();
    assertThat(txn.getTaxClassification()).isNotEqualTo(EasyTaxClassification.NOT_INCOME);
    assertThatThrownBy(() -> autopilot.validateRule(EasyTxnDirection.INCOME, "수입처", "PRIVATE", false))
        .isInstanceOf(IllegalArgumentException.class);
    var answers = List.of(new EasyLedgerAutopilot.Answer(next, "PRIVATE", true));
    assertThatThrownBy(() -> autopilot.validateAnswers(bid, answers)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> autopilot.applyAnswers(bid, answers)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @Transactional
  void migrationQueuesUnpostedAcademyRowsAndBlocksBothAnnualPacks() throws Exception {
    var business = businesses.saveAndFlush(EasyBusiness.builder().code("ACADEMY-876543212").name("기존 학원").active(true).build());
    long bid = business.getBusinessId();
    long pending = saved(bid, NOVEMBER, "미분개", 550, "EXPENSE", null);
    transactions.findById(pending).orElseThrow().clearLedgerQuestion();
    saved(bid, NOVEMBER, "분개 완료", 660, "EXPENSE", SUPPLIES);
    long excluded = saved(bid, NOVEMBER, "개인", 770, "EXPENSE", SUPPLIES);
    ledger.assignTaxClassification(excluded, new EasyTaxClassificationRequest("NOT_EXPENSE"));
    runLegacyBackfill();
    assertThat(autopilot.questions(bid, NOVEMBER, NOVEMBER)).extracting(EasyLedgerAutopilot.Question::txnId)
        .containsExactly(pending);
    assertThatThrownBy(() -> reports.filing(bid, 2026)).hasMessageContaining("확인할 거래 1건");
    assertThatThrownBy(() -> reports.accountant(bid, 2026)).hasMessageContaining("확인할 거래 1건");
    autopilot.applyAnswers(bid, List.of(new EasyLedgerAutopilot.Answer(pending, SUPPLIES, false)));
    assertThat(reports.accountant(bid, 2026).bytes()).isNotEmpty();
    assertThat(reports.filing(bid, 2026).bytes()).isNotEmpty();
  }

  @Test
  @Transactional
  void migrationQueuesPublisherIncomeUntilItAppearsInPostedProfit() throws Exception {
    var publisher = businesses.saveAndFlush(EasyBusiness.builder().code("TEST-PRESS").name("출판사").active(true).build());
    long bid = publisher.getBusinessId();
    var books = accounts.findByCode("INCOME_BOOKS").orElseThrow();
    long sale = transactions.save(EasyTransaction.builder().business(publisher).occurredOn(NOVEMBER)
        .direction(EasyTxnDirection.INCOME).account(books).amount(48_000L).build()).getTxnId();

    runLegacyBackfill();

    assertThat(autopilot.questions(bid, NOVEMBER, NOVEMBER)).singleElement().satisfies(question -> {
      assertThat(question.txnId()).isEqualTo(sale);
      assertThat(question.amount()).isEqualTo(48_000L);
      assertThat(question.choices()).extracting(EasyLedgerAutopilot.Choice::choice).contains("INCOME_BOOKS");
    });
    assertThat(ledger.profit(bid, NOVEMBER, NOVEMBER).income()).isZero();
    assertThatThrownBy(() -> reports.accountant(bid, NOVEMBER.getYear())).hasMessageContaining("확인할 거래 1건");
    autopilot.applyAnswers(bid, List.of(new EasyLedgerAutopilot.Answer(sale, "INCOME_BOOKS", false)));
    assertThat(autopilot.count(bid, NOVEMBER, NOVEMBER)).isZero();
    assertThat(ledger.profit(bid, NOVEMBER, NOVEMBER).income()).isEqualTo(48_000L);
    assertThat(financial.incomeStatement(bid, NOVEMBER, NOVEMBER).revenue()).isEqualTo(48_000L);
  }

  @Test
  @Transactional
  void migrationSkipsOnlyTheClosedBusinessYear() throws Exception {
    var academy = businesses.saveAndFlush(EasyBusiness.builder().code("ACADEMY-876543213").name("마감 학원").active(true).build());
    var other = business();
    var nextYear = NOVEMBER.plusYears(1);
    var closed = EasyAnnualClosing.builder().business(academy).fiscalYear(NOVEMBER.getYear()).build();
    closed.close("{}", "연도 마감");
    entities.persist(closed);
    var review = EasyAnnualClosing.builder().business(academy).fiscalYear(nextYear.getYear()).build();
    review.markReview();
    entities.persist(review);
    long closedTxn = legacyExpense(academy, NOVEMBER);
    long reviewTxn = legacyExpense(academy, nextYear);
    long otherTxn = legacyExpense(other, NOVEMBER);

    runLegacyBackfill();

    long bid = academy.getBusinessId();
    assertThat(transactions.findById(closedTxn).orElseThrow().getLedgerQuestion()).isNull();
    assertThat(autopilot.count(bid, NOVEMBER, NOVEMBER)).isZero();
    assertThat(reports.accountant(bid, NOVEMBER.getYear()).bytes()).isNotEmpty();
    assertThat(autopilot.questions(bid, nextYear, nextYear)).extracting(EasyLedgerAutopilot.Question::txnId)
        .containsExactly(reviewTxn);
    assertThat(autopilot.questions(other.getBusinessId(), NOVEMBER, NOVEMBER)).extracting(EasyLedgerAutopilot.Question::txnId)
        .containsExactly(otherTxn);
  }

  private long legacyExpense(EasyBusiness business, LocalDate day) {
    return transactions.save(EasyTransaction.builder().business(business).occurredOn(day)
        .direction(EasyTxnDirection.EXPENSE).amount(500L).build()).getTxnId();
  }

  private void runLegacyBackfill() throws Exception {
    entities.flush();
    entities.clear();
    String migration = new org.springframework.core.io.ClassPathResource("db/migration/V1161__easy_ledger_autopilot.sql")
        .getContentAsString(StandardCharsets.UTF_8);
    String backfill = migration.substring(migration.indexOf("UPDATE easy_transactions"));
    db.update(backfill);
    assertThat(db.update(backfill)).isZero();
  }

  private EasyBusiness business() {
    return businesses.saveAndFlush(EasyBusiness.builder().code("TEST-" + UUID.randomUUID().toString().substring(0, 12))
        .name("합성 학원").active(true).sortOrder(100).build());
  }

  private AuthenticatedPrincipal actor(String role) {
    String login = "ledger-" + UUID.randomUUID().toString().substring(0, 10);
    User user = users.saveAndFlush(User.builder().loginId(login).name("테스트").email(login + "@example.invalid")
        .password("test").role(Role.valueOf(role)).build());
    return new AuthenticatedPrincipal(user.getUserId(), login, role);
  }

  private Cookie cookie(AuthenticatedPrincipal actor) {
    return new Cookie("ACCESS_TOKEN", jwt.issue(actor.userId(), actor.loginId(), actor.role()));
  }

  @Test
  @Transactional
  void givenTwelvePendingAndTwoRules_whenOwnerConfirmsOnce_thenBooksAndRulesCommitOnce() {
    // given: two unrelated synthetic counterparties, plus a transaction at another business.
    long bid = business().getBusinessId(), foreign = business().getBusinessId();
    var owner = actor("ADMIN");
    var saturday = LocalDate.of(2026,11,7);
    var answers = new ArrayList<Map<String,Object>>();
    var proposed = new ArrayList<Map<String,Object>>();
    long foreignId = saved(foreign,saturday,"가명 상점",700,"EXPENSE",null);
    for (int index = 0; index < 12; index++) {
      boolean bank = index < 6;
      String item = bank ? "EXPENSE_SALARY" : SUPPLIES;
      long id = bank ? transfer(bid,saturday,"가명 상대",100 + index)
          : saved(bid,saturday,"가명 상점",100 + index,"EXPENSE",null);
      answers.add(Map.of("txnId",id,"choice",item,"remember",false));
      if (index == 0 || index == 6) proposed.add(Map.of("txnId",id,"choice",item,"direction","EXPENSE",
          "target",bank ? "PAYEE" : "MERCHANT","weekday",6));
    }
    var review = codi.ledgerQuestions(owner,bid,"2026-11","가명 상대");
    assertThat(review).containsEntry("total",12L).containsEntry("needsCheck",12).containsEntry("autoReady",0L)
        .containsEntry("unposted",12L);
    assertThat((List<?>)review.get("matchedTxnIds")).hasSize(6);
    assertThat(autopilot.questions(bid,saturday,saturday)).allSatisfy(row -> {
      assertThat(row.txnId()).isNotEqualTo(foreignId);
      assertThat(row.merchant()).doesNotContain("가명");
      assertThat(row.reason()).isNotBlank();
    });
    var mapper = JsonMapper.builder().build();
    var draft = codi.requestLedgerChange(owner,"test","LEDGER_ANSWER","batch-one",bid,
        mapper.valueToTree(Map.of("answers",answers,"rules",proposed)),"");
    assertThat(journalExpense(bid)).isZero();
    assertThat(ruleCount(bid)).isZero();

    // when: the same confirmation is delivered twice
    for (int n=0; n<2; n++) assertThat(codi.confirmFromChat(owner,(String)draft.get("jobId"),
        (String)draft.get("planHash"),"")).containsEntry("status","completed");

    // then
    assertThat(journalExpense(bid)).isEqualTo(1266);
    assertThat(ruleCount(bid)).isEqualTo(2);
    assertThat(codi.ledgerQuestions(owner,bid,"2026-11")).containsEntry("autoReady",12L);
    var next = LocalDate.of(2026,12,5);
    assertThat(transactions.findById(transfer(bid,next,"가명 상대",500)).orElseThrow().getLedgerAutoBasis()).startsWith("RULE:");
    for (long id : List.of(transfer(bid,next.plusDays(1),"가명 상대",510),
        transfer(bid,next,"다른 상대",520),saved(bid,next,"가명 상대",530,"EXPENSE",null))) {
      assertThat(transactions.findById(id).orElseThrow().getLedgerQuestion()).isNotBlank();
    }
    assertThat(ruleCount(foreign)).isZero();
    assertThat(journalExpense(foreign)).isZero();
  }

  @Test
  @Transactional
  void givenCopiedSalesPostedAndPending_whenAnsweredSame_thenOnlyCopiesLeaveIncomeAndRowsRemain() {
    // given: 원래 매출 2건, 겹쳐 들어와 이미 분개된 1건과 아직 분개되지 않은 1건
    var business = business();
    long bid = business.getBusinessId();
    var owner = actor("TUTOR");
    doReturn(business).when(access).requireAllowedBusiness(owner, bid);
    long original = saved(bid, NOVEMBER, "원래 카드사", 350_000, "INCOME", "INCOME_TUITION");
    long other = saved(bid, NOVEMBER.plusDays(1), "원래 카드사", 480_000, "INCOME", "INCOME_TUITION");
    long posted = saved(bid, NOVEMBER, "다른 표기", 350_000, "INCOME", "INCOME_TUITION");
    long pending = saved(bid, NOVEMBER.plusDays(1), "또 다른 표기", 480_000, "INCOME", null);
    assertThat(transactions.findById(posted).orElseThrow().getLedgerQuestion()).isNull();
    assertThat(transactions.findById(pending).orElseThrow().getLedgerQuestion()).isNotBlank();
    var answers = List.of(new EasyLedgerAutopilot.Answer(posted, "SAME", false),
        new EasyLedgerAutopilot.Answer(pending, "SAME", false));
    // when
    autopilot.validateAnswers(bid, answers);
    autopilot.applyAnswers(bid, answers);
    entities.flush();
    // then
    assertThat(financial.incomeStatement(bid, NOVEMBER, NOVEMBER.plusDays(1)).revenue()).isEqualTo(830_000);
    assertThat(ledger.profit(bid, NOVEMBER, NOVEMBER.plusDays(1)).income()).isEqualTo(830_000);
    assertThat(autopilot.count(bid, NOVEMBER, NOVEMBER.plusDays(1))).isZero();
    assertThat(transactions.findAllById(List.of(original, other, posted, pending))).hasSize(4);
    assertThat(String.join("\n", statusReport.read(owner, bid, 2026).checks())).doesNotContain("수입에 넣지 않은 입금");
    assertThatThrownBy(() -> autopilot.applyAnswers(bid, answers)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @Transactional
  void givenNotEnoughOriginals_whenAnsweredSame_thenRefusedAndIncomeKept() {
    // given: 같은 금액 2건 가운데 2건을 모두 빼려는 경우와, 짝이 없는 경우
    long bid = business().getBusinessId();
    long one = saved(bid, NOVEMBER, "카드사", 350_000, "INCOME", "INCOME_TUITION");
    long two = saved(bid, NOVEMBER, "다른 표기", 350_000, "INCOME", "INCOME_TUITION");
    long alone = saved(bid, NOVEMBER, "카드사", 90_000, "INCOME", "INCOME_TUITION");
    var both = List.of(new EasyLedgerAutopilot.Answer(one, "SAME", false),
        new EasyLedgerAutopilot.Answer(two, "SAME", false));
    // when / then
    assertThatThrownBy(() -> autopilot.applyAnswers(bid, both)).hasMessageContaining("모자라");
    assertThatThrownBy(() -> autopilot.validateAnswers(bid,
        List.of(new EasyLedgerAutopilot.Answer(alone, "SAME", false)))).hasMessageContaining("모자라");
    assertThat(financial.incomeStatement(bid, NOVEMBER, NOVEMBER).revenue()).isEqualTo(790_000);
  }

  @Test
  @Transactional
  void givenOnePreviouslyChosenAccount_whenReviewingNextTransaction_thenSuggestionNamesItsBasis() {
    long bid = business().getBusinessId();
    saved(bid,NOVEMBER.minusDays(1),"가상상점",200,"EXPENSE",SUPPLIES);
    saved(bid,NOVEMBER,"가상상점",300,"EXPENSE",null);
    var q = autopilot.questions(bid,NOVEMBER,NOVEMBER).getFirst();
    assertThat(q.suggested().choice()).isEqualTo(SUPPLIES);
    assertThat(q.reason()).contains("지난 1번","학원 물품");
    var alternatives = JsonMapper.builder().build().valueToTree(autopilot.review(bid,NOVEMBER,NOVEMBER,null))
        .at("/accountChoices/EXPENSE");
    assertThat(alternatives.toString()).contains("EXPENSE_PRINT");
    autopilot.applyAnswers(bid,List.of(new EasyLedgerAutopilot.Answer(q.txnId(),"EXPENSE_PRINT",false)));
    assertThat(transactions.findById(q.txnId()).orElseThrow().getAccount().getCode()).isEqualTo("EXPENSE_PRINT");
  }

  @Test
  @Transactional
  void givenSaturdayTransferRule_whenNextMonthHasNewPayees_thenOnlyMatchingTransfersArePosted() {
    long bid = business().getBusinessId();
    var owner = actor("ADMIN");
    long example = transfer(bid,LocalDate.of(2026,11,7),"가명 상대",100);
    var args = JsonMapper.builder().build().valueToTree(Map.of("txnId",example,"direction","EXPENSE",
        "target","TRANSFER","weekday",6,"choice","EXPENSE_SALARY"));
    var draft = codi.requestLedgerChange(owner,"test","LEDGER_RULE","saturday-transfers",bid,args,"");
    assertThat(ruleCount(bid)).isZero();
    codi.confirmFromChat(owner,(String)draft.get("jobId"),(String)draft.get("planHash"),"");
    var sat = LocalDate.of(2026,12,5);
    long payroll = transfer(bid,sat,"새 가명 상대",600);
    assertThat(transactions.findById(payroll).orElseThrow().getLedgerAutoBasis()).startsWith("RULE:");
    assertThat(transactions.findById(transfer(bid,sat.plusDays(1),"새 가명 상대",800)).orElseThrow()
        .getLedgerQuestion()).isNotNull();
    assertThat(transactions.findById(saved(bid,sat,"새 가명 상대",700,"EXPENSE",null)).orElseThrow()
        .getLedgerQuestion()).isNotNull();
    var summary = codi.ledgerSummary(owner,bid,"2026-12-01","2026-12-20",true);
    var months = JsonMapper.builder().build().valueToTree(summary.get("reviewMonths"));
    assertThat(months.size()).isEqualTo(3);
    assertThat(months.get(2).path("payroll").asLong()).isEqualTo(600);
    assertThat(months.get(2).path("payrollChange").asLong()).isEqualTo(600);
    assertThat(months.get(2).path("payrollShareOfIncomePct").isNull()).isTrue();
    assertThat(months.toString()).doesNotContain("새 가명 상대");
  }

  private long ruleCount(long bid) {
    return db.queryForObject("select count(*) from easy_ledger_merchant_rules where business_id=?", Long.class,bid);
  }

  private long transfer(long bid,LocalDate day,String label,long amount) {
    return ledger.createTxn(new EasyTxnRequest(bid,day,"EXPENSE",amount,null,label,"시험 이체",
        "계좌이체",null,null,null,null,null,null)).txnId();
  }

  private long saved(long bid, LocalDate date, String merchant, long amount, String direction, String accountCode) {
    Long account = accountCode == null ? null : accounts.findByCode(accountCode).orElseThrow().getAccountId();
    return ledger.createTxn(new EasyTxnRequest(bid, date, direction, amount, null, merchant, "테스트",
        "CARD", null, null, account, null, null, "CREDIT_CARD")).txnId();
  }

  private static CollectionParsedRow row(LocalDate date, String merchant, long amount, String ref, String description) {
    return new CollectionParsedRow(1, Map.of("data", "fixture"), "{\"data\":\"fixture\"}", date, "EXPENSE", amount,
        merchant, description, "CARD", null, null, "CREDIT_CARD", null, ref, null);
  }

  private List<f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTransaction> rows(long bid) {
    return transactions.findByBusiness_BusinessIdAndOccurredOnBetweenOrderByOccurredOnDescTxnIdDesc(
        bid, NOVEMBER.minusDays(5), NOVEMBER.plusDays(5));
  }

  private long journalExpense(long bid) {
    return financial.incomeStatement(bid, NOVEMBER.withDayOfMonth(1), NOVEMBER.plusDays(10)).expense();
  }

  private static Map<String, byte[]> unzip(byte[] bytes) throws Exception {
    Map<String, byte[]> result = new HashMap<>();
    try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
      for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry())
        result.put(entry.getName(), zip.readAllBytes());
    }
    return result;
  }
}
