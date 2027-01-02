package f2r.tutor_solution.private_tutor_solution_back.domain.easy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyTxnRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpGateway;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpOAuth;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** 일반과세 장부를 가짜 사업체로 실제 MySQL에서 확인한다. */
@SpringBootTest
@Transactional
class EasyVatMySqlTest {

  private static final LocalDate START = LocalDate.of(2026, 7, 1);
  private static final LocalDate DAY = LocalDate.of(2026, 10, 5);
  private static final LocalDate END = LocalDate.of(2026, 12, 31);

  @Autowired EasyBusinessRepository businesses;
  @Autowired EasyAccountRepository accounts;
  @Autowired EasyTransactionRepository transactions;
  @Autowired EasyJournalEntryRepository entries;
  @Autowired EasyLedgerService ledger;
  @Autowired EasyJournalService journal;
  @Autowired EasyFinancialStatementService financial;
  @Autowired EasyReportService reports;
  @Autowired EasyVatService vat;
  @Autowired CoordinatorService codi;
  @Autowired UserRepository users;
  @Autowired McpGateway gateway;
  @Autowired org.springframework.jdbc.core.JdbcTemplate db;
  @Autowired jakarta.persistence.EntityManager entities;

  @Test
  void givenExemptBusiness_whenPosting_thenNothingChanges() {
    // given
    long bid = business();
    fixture(bid);
    // when
    var income = financial.incomeStatement(bid, START, END);
    var sheet = financial.balanceSheet(bid, END);
    // then 받은 돈·쓴 돈 전체가 그대로 손익이고 부가세 계정은 없다
    assertThat(income.revenue()).isEqualTo(20_300_000);
    assertThat(income.expense()).isEqualTo(7_040_000);
    assertThat(income.trialBalanced()).isTrue();
    assertThat(sheet.liabilities()).isZero();
    assertThat(sheet.assetLines()).extracting(EasyFinancialStatementService.BalanceLine::accountCode).containsExactly("SETTLEMENT");
    assertThat(lines(bid)).isEqualTo(2 * 8);
    assertThat(ledgerVats(bid)).isZero();
    var report = vat.report(bid, START, END, DAY);
    assertThat(report.on()).isFalse();
    assertThat(report.payable()).isZero();
  }

  @Test
  void givenApprovedDraft_whenTurningOnAndOff_thenOnlyConfirmRepostsAndBothBooksAgree() {
    // given
    long bid = business();
    fixture(bid);
    var owner = admin();
    var args = JsonMapper.builder().build().valueToTree(Map.of("vatType", "GENERAL", "startDate", START.toString()));
    // when 초안만 만들면
    var draft = codi.requestLedgerChange(owner, "test", "LEDGER_VAT", "vat-turn-on-one", bid, args, "");
    // then 장부는 그대로다
    assertThat(draft.toString()).contains("거래 5건을 다시 정리");
    assertThat(financial.incomeStatement(bid, START, END).revenue()).isEqualTo(20_300_000);
    // when 승인하면
    codi.confirmFromChat(owner, (String) draft.get("jobId"), (String) draft.get("planHash"), "");
    flush();
    // then 손익은 부가세를 뺀 금액이고 차변·대변이 맞는다
    var income = financial.incomeStatement(bid, START, END);
    assertThat(income.revenue()).isEqualTo(19_000_000);
    assertThat(income.expense()).isEqualTo(6_450_000);
    assertThat(income.trialBalanced()).isTrue();
    var sheet = financial.balanceSheet(bid, END);
    assertThat(balance(sheet.assetLines(), "VAT_PAID")).isEqualTo(590_000);
    assertThat(balance(sheet.liabilityLines(), "VAT_RECEIVED")).isEqualTo(1_300_000);
    assertThat(balance(sheet.assetLines(), "SETTLEMENT")).isEqualTo(20_300_000 - 7_040_000);
    assertThat(sheet.balancedIncludingUnclosed()).isTrue();
    var year = reports.yearPl(bid, 2026);
    assertThat(year.income()).isEqualTo(19_000_000);
    assertThat(year.expense()).isEqualTo(6_450_000);
    assertThat(year.matchesLedger()).isTrue();
    assertThat(year.byAccount()).extracting("direction").containsOnly("INCOME", "EXPENSE");
    // then 집계가 장부와 같다(공개 계산기로도 같은 값)
    var report = vat.report(bid, START, END, DAY);
    assertThat(report.taxableSales()).isEqualTo(13_000_000);
    assertThat(report.exemptSales()).isEqualTo(6_000_000);
    assertThat(report.outputTax()).isEqualTo(1_300_000);
    assertThat(report.inputTax()).isEqualTo(590_000);
    assertThat(report.exemptShare()).isEqualTo(186_315);
    assertThat(report.payable()).isEqualTo(896_315);
    assertThat(report.due()).isEqualTo("2027-01-25");
    assertThat(report.checkCount()).isEqualTo(2);
    // when 다시 면세로 돌리면
    vat.apply(bid, false, null);
    flush();
    // then 처음 숫자로 돌아온다
    assertThat(financial.incomeStatement(bid, START, END).revenue()).isEqualTo(20_300_000);
    assertThat(financial.incomeStatement(bid, START, END).expense()).isEqualTo(7_040_000);
    assertThat(ledgerVats(bid)).isZero();
  }

  @Test
  void givenGeneralBusiness_whenVatIsFilledInLater_thenTheEntryIsPostedAgain() {
    // given
    long bid = business();
    vat.apply(bid, true, START);
    long id = saved(bid, DAY, "문구점", 330_000, "EXPENSE", "EXPENSE_SUPPLIES", null, "CREDIT_CARD");
    assertThat(vat.report(bid, START, END, DAY).inputTax()).isZero();
    // when
    ledger.updateTxn(id, request(bid, DAY, "문구점", 330_000, "EXPENSE", "EXPENSE_SUPPLIES", 30_000L, "CREDIT_CARD"));
    flush();
    // then
    assertThat(vat.report(bid, START, END, DAY).inputTax()).isEqualTo(30_000);
    assertThat(vat.report(bid, START, END, DAY).checkCount()).isZero();
    assertThat(financial.incomeStatement(bid, START, END).expense()).isEqualTo(300_000);
  }

  @Test
  void givenTransactionsBeforeStartOrInClosedYear_whenTurningOn_thenTheyStayAsTheyWere() {
    // given
    long bid = business();
    saved(bid, LocalDate.of(2025, 12, 1), "가게", 1_100_000, "INCOME", "INCOME_OTHER", null, null);
    saved(bid, START.minusDays(1), "가게", 1_100_000, "INCOME", "INCOME_OTHER", null, null);
    saved(bid, START, "가게", 1_100_000, "INCOME", "INCOME_OTHER", null, null);
    db.update("insert into easy_annual_closings (business_id, fiscal_year, status) values (?, 2025, 'CLOSED')", bid);
    // when
    var closed = vat.preview(bid, true, LocalDate.of(2025, 1, 1));
    var change = vat.apply(bid, true, START);
    flush();
    // then
    assertThat(closed).isEqualTo(new EasyVatService.Change(2, 1));
    assertThat(change).isEqualTo(new EasyVatService.Change(1, 0));
    assertThat(financial.incomeStatement(bid, LocalDate.of(2025, 1, 1), END).revenue()).isEqualTo(3_200_000);
    assertThatThrownBy(() -> vat.preview(bid, true, null)).hasMessageContaining("시작한 날짜");
  }

  @Test
  void givenOwnerTalksToTheTool_whenReadingAndAskingToTurnOn_thenReportAndDraftComeBack() throws Exception {
    // given
    long bid = business();
    var identity = new McpOAuth.Identity("test", admin(), java.util.Set.of(McpOAuth.COORD_DRAFT));
    var json = JsonMapper.builder().build();
    // when
    var report = gateway.execute(identity, "f2r_vat_report",
        json.valueToTree(Map.of("businessId", bid, "from", START.toString(), "to", END.toString())));
    var draft = gateway.execute(identity, "f2r_vat_report", json.valueToTree(Map.of("businessId", bid,
        "vatType", "GENERAL", "startDate", START.toString(), "requestId", "vat-turn-on-two")));
    // then 초안만 생기고 사업체는 아직 면세다
    assertThat(json.valueToTree(report).toString()).contains("\"on\":false").contains("홈택스에서 직접");
    assertThat(json.valueToTree(draft).toString()).contains("planHash").contains("일반과세");
    assertThat(businesses.findById(bid).orElseThrow().getVatType()).isEqualTo("EXEMPT");
  }

  /** 과세 매출 1,430만(부가세 포함)·면세 책 600만, 매입 공제 59만. */
  private void fixture(long bid) {
    saved(bid, DAY, "제작 의뢰처", 11_000_000, "INCOME", "INCOME_OTHER", null, null);
    saved(bid, DAY, "출판 의뢰처", 3_300_000, "INCOME", "INCOME_BOOK_PRODUCTION", 300_000L, null);
    saved(bid, DAY, "서점", 6_000_000, "INCOME", "INCOME_BOOKS", null, null);
    saved(bid, DAY, "인쇄소", 5_500_000, "EXPENSE", "EXPENSE_PRINT", 500_000L, "TAX_INVOICE");
    saved(bid, DAY, "문구점", 1_100_000, "EXPENSE", "EXPENSE_SUPPLIES", 100_000L, "CREDIT_CARD");
    saved(bid, DAY, "식당", 220_000, "EXPENSE", "EXPENSE_ENTERTAIN", 20_000L, "CREDIT_CARD");
    saved(bid, DAY, "가구점", 330_000, "EXPENSE", "EXPENSE_SUPPLIES", null, "CREDIT_CARD");
    // 카드 취소: 원거래와 같은 방향으로 저장된다
    var cancel = transactions.save(EasyTransaction.builder().business(businesses.findById(bid).orElseThrow())
        .occurredOn(DAY).direction(EasyTxnDirection.EXPENSE).amount(110_000).vatAmount(10_000L).counterparty("문구점")
        .account(accounts.findByCode("EXPENSE_SUPPLIES").orElseThrow()).evidenceType(EasyEvidenceType.CREDIT_CARD)
        .expenseReversal(true).build());
    journal.repost(cancel);
    flush();
  }

  private long saved(long bid, LocalDate date, String merchant, long amount, String direction, String account, Long vatAmount,
      String evidence) {
    long id = ledger.createTxn(request(bid, date, merchant, amount, direction, account, vatAmount, evidence)).txnId();
    flush();
    return id;
  }

  private EasyTxnRequest request(long bid, LocalDate date, String merchant, long amount, String direction, String account,
      Long vatAmount, String evidence) {
    return new EasyTxnRequest(bid, date, direction, amount, null, merchant, "테스트", "CARD", null, null,
        accounts.findByCode(account).orElseThrow().getAccountId(), null, vatAmount, evidence);
  }

  private void flush() {
    entities.flush();
  }

  private long business() {
    return businesses.saveAndFlush(EasyBusiness.builder().code("VAT-" + UUID.randomUUID().toString().substring(0, 12))
        .name("합성 출판사").active(true).sortOrder(100).build()).getBusinessId();
  }

  private AuthenticatedPrincipal admin() {
    String login = "vat-" + UUID.randomUUID().toString().substring(0, 10);
    var user = users.saveAndFlush(User.builder().loginId(login).name("테스트").email(login + "@example.invalid")
        .password("test").role(Role.ADMIN).build());
    return new AuthenticatedPrincipal(user.getUserId(), login, "ADMIN");
  }

  private static long balance(java.util.List<EasyFinancialStatementService.BalanceLine> lines, String code) {
    return lines.stream().filter(line -> code.equals(line.accountCode())).findFirst().orElseThrow().balance();
  }

  private int lines(long bid) {
    return db.queryForObject("select count(*) from easy_journal_lines l join easy_journal_entries e on e.entry_id = l.entry_id"
        + " where e.business_id = ? and e.status = 'POSTED'", Integer.class, bid);
  }

  private int ledgerVats(long bid) {
    return db.queryForObject("select count(*) from easy_transactions where business_id = ? and ledger_vat is not null", Integer.class, bid);
  }
}
