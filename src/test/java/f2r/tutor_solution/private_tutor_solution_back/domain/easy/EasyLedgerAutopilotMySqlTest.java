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
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTxnDirection;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyAccountRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyBusinessRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyCollectionRawRecordRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyTransactionRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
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
  @Autowired EasyBusinessRepository businesses;
  @Autowired EasyAccountRepository accounts;
  @Autowired EasyTransactionRepository transactions;
  @Autowired EasyCollectionRawRecordRepository raw;
  @Autowired EasyCollectionIngestService ingest;
  @Autowired EasyLedgerService ledger;
  @Autowired EasyLedgerAutopilot autopilot;
  @Autowired EasyFinancialStatementService financial;
  @Autowired EasyTaxReports reports;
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
