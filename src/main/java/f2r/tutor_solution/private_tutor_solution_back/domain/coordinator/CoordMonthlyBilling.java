package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.EasyTuitionBillLinkRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.EasyTuitionDepositMatchRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionBillLinkService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionBillingSwitch;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionDepositMatchService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyPaymentRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTuitionService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInviteCipher;
import java.math.BigInteger;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
public class CoordMonthlyBilling {
  static final String BILL = "TUITION_BILL_MONTH";
  static final String CHECK = "TUITION_DEPOSIT_CHECK";
  static final String DECIDE = "TUITION_DEPOSIT_DECIDE";
  static final String SEND_PATH = "/easy/billing/send/";
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private final TuitionBillingSwitch billingSwitch;
  private final CoordIdentityRepository students;
  private final EasyTuitionService tuition;
  private final TuitionBillLinkService linkService;
  private final EasyTuitionBillLinkRepository links;
  private final StudentInviteCipher cipher;
  private final EasyTuitionDepositMatchRepository matchRepository;
  private final TuitionDepositMatchService deposits;
  private final JdbcTemplate db;

  void requireEnabled() {
    if (!billingSwitch.isEnabled()) throw new IllegalStateException("청구 링크 기능이 꺼져 있습니다.");
  }

  static boolean isKind(String kind) {
    return Set.of(BILL, CHECK, DECIDE).contains(kind);
  }

  private record Bank(String bankName, String bankAccountNo, String bankAccountHolder) {
    String masked() {
      String digits = bankAccountNo.replace("-", "");
      return bankName + " ****" + digits.substring(Math.max(0, digits.length() - 4));
    }
  }

  private static String reasonText(String reason) {
    return switch (reason) {
      case "CODE_AMOUNT" -> "확인 번호·금액 일치";
      case "NAME_AMOUNT" -> "학생 이름·금액 일치";
      case "AMOUNT_MISMATCH" -> "번호나 이름은 맞지만 금액이 다름";
      case "AMOUNT_ONLY" -> "금액만 같음";
      case "MULTIPLE_BILLS" -> "맞는 청구가 여러 개";
      case "MULTIPLE_DEPOSITS" -> "같은 청구에 맞는 입금이 여러 개";
      default -> reason;
    };
  }

  private Bank bank(long bid, JsonNode args) {
    if (args.has("bankName") || args.has("bankAccountNo") || args.has("bankAccountHolder")) {
      String name = args.path("bankName").asString("").strip();
      String account = args.path("bankAccountNo").asString("").strip();
      String holder = args.path("bankAccountHolder").asString("").strip();
      if (name.isEmpty()
          || name.length() > 40
          || holder.isEmpty()
          || holder.length() > 40
          || !account.matches("[0-9-]{6,40}")
          || account.replace("-", "").length() < 4)
        throw new IllegalArgumentException("은행·계좌번호·예금주를 모두 확인해 주세요.");
      return new Bank(name, account, holder);
    }
    List<Bank> configured = db.query("""
        SELECT billing_bank_name,billing_account_no,billing_account_holder FROM easy_businesses
        WHERE business_id=? AND billing_account_no IS NOT NULL
        """, (rs, index) -> new Bank(rs.getString(1), rs.getString(2), rs.getString(3)), bid);
    if (!configured.isEmpty()) return configured.getFirst();
    return links
        .findFirstByPayment_Business_BusinessIdOrderByLinkIdDesc(bid)
        .map(l -> new Bank(l.getBankName(), l.getBankAccountNo(), l.getBankAccountHolder()))
        .orElse(null);
  }

  static YearMonth month(String value) {
    if (value == null || !value.matches("[0-9]{4}-(0[1-9]|1[0-2])"))
      throw new IllegalArgumentException("대상 월은 YYYY-MM 형식입니다.");
    return YearMonth.parse(value);
  }

  private record Row(
      long studentId,
      String displayName,
      String status,
      Long amount,
      Long paymentId,
      boolean createLink) {}

  private List<Row> rows(long bid, String month, boolean withLinks, Long studentId, Long billedAmount) {
    var now = LocalDateTime.now();
    var roster = studentId == null ? students.monthlyRoster(bid, month, now)
        : students.monthlyRoster(bid, month, now, studentId);
    if (studentId != null && roster.isEmpty())
      throw new IllegalArgumentException("이 사업체의 재원생에서 청구 대상을 찾을 수 없습니다.");
    if (roster.size() > 300) throw new IllegalArgumentException("월 청구는 최대 300명입니다. 명단을 나눠 주세요.");
    return roster.stream()
        .map(
            s -> {
              if (billedAmount != null && s.getPaymentId() != null
                  && !Objects.equals(billedAmount, s.getBilledAmount()))
                throw new IllegalArgumentException("이미 다른 금액으로 청구되어 있습니다. 수납 화면에서 확인해 주세요.");
              Long fee = billedAmount == null ? s.getFee() : billedAmount;
              String status = fee == null && (studentId == null || s.getPaymentId() == null)
                  ? "NO_FEE" : s.getPaymentId() == null ? "NEW" : "EXISTS";
              Long amount = s.getPaymentId() == null ? fee : s.getBalance();
              return new Row(
                  s.getStudentId(),
                  CoordinatorService.maskName(s.getName()),
                  status,
                  amount,
                  s.getPaymentId(),
                  withLinks && !"NO_FEE".equals(status) && amount > 0 && s.getHasLink().intValue() == 0);
            })
        .toList();
  }

  CoordActions.Draft draft(long bid, JsonNode args) {
    String month = month(args.path("month").asString(null)).toString();
    int days = args.path("dueDays").asInt(14);
    if (args.has("dueDays")
            && (!args.get("dueDays").isIntegralNumber() || !args.get("dueDays").canConvertToInt())
        || days < 1
        || days > 60) throw new IllegalArgumentException("링크 기한은 1~60일입니다.");
    if (args.has("withLinks") && !args.get("withLinks").isBoolean())
      throw new IllegalArgumentException("withLinks는 true 또는 false입니다.");
    boolean withLinks = args.path("withLinks").asBoolean(true);
    Long studentId = billingNumber(args, "studentId", Long.MAX_VALUE);
    Long billedAmount = billingNumber(args, "billedAmount", CoordTuitionActions.MAX_AMOUNT);
    if (billedAmount != null && studentId == null)
      throw new IllegalArgumentException("한 명의 청구 금액을 지정하려면 학생을 골라 주세요.");
    List<Row> rows = rows(bid, month, withLinks, studentId, billedAmount);
    int fresh = 0, existing = 0, unset = 0, linkCount = 0;
    BigInteger total = BigInteger.ZERO;
    for (Row row : rows) {
      if (row.status.equals("NEW")) {
        fresh++;
        total = total.add(BigInteger.valueOf(row.amount));
      } else if (row.status.equals("EXISTS")) existing++;
      else unset++;
      if (row.createLink) linkCount++;
    }
    Bank bank = linkCount > 0 ? bank(bid, args) : null;
    String title =
        "%s월 청구 %d명 · 합계 %,d원 · 링크 %d개 · 이미 청구 %d명 · 수강료 미설정 %d명"
            .formatted(month.substring(5), fresh, total, linkCount, existing, unset);
    if (studentId != null) {
      var row = rows.getFirst();
      String amount = row.amount == null ? "수강료 미설정" : "%s %,d원"
          .formatted(row.paymentId == null ? "청구" : "미납 잔액", row.amount);
      title = "%s · %s월 %s · 안내 링크 %d개"
          .formatted(row.displayName, month.substring(5), amount, linkCount);
    } else if (bank != null) {
      title += " · 받는 계좌 " + bank.masked();
    }
    Map<String, Object> plan = new LinkedHashMap<>();
    plan.put("month", month);
    if (studentId != null) plan.put("studentId", studentId);
    if (billedAmount != null) plan.put("billedAmount", billedAmount);
    plan.put("withLinks", withLinks);
    plan.put("dueDays", days);
    plan.put("preview", rows);
    plan.put(
        "counts",
        Map.of(
            "newBills",
            fresh,
            "totalAmount",
            total,
            "links",
            linkCount,
            "existing",
            existing,
            "noFee",
            unset));
    plan.put("needsBankAccount", linkCount > 0 && bank == null);
    if (bank != null) plan.put("bank", bank);
    return new CoordActions.Draft(BILL, plan, title, title);
  }

  private static Long billingNumber(JsonNode args, String field, long max) {
    if (!args.has(field)) return null;
    var value = args.get(field);
    if (!value.isIntegralNumber() || !value.canConvertToLong() || value.longValue() < 1 || value.longValue() > max)
      throw new IllegalArgumentException(field.equals("studentId") ? "청구 대상 학생을 확인해 주세요." : "청구 금액을 확인해 주세요.");
    return value.longValue();
  }

  private void lockBusiness(long bid) {
    db.queryForObject(
        "SELECT business_id FROM easy_businesses WHERE business_id=? FOR UPDATE", Long.class, bid);
  }

  Map<String, Object> bill(long bid, String job, JsonNode plan) {
    requireEnabled();
    lockBusiness(bid);
    String month = plan.get("month").asText();
    var approved = plan.get("preview");
    // Lock the approved students and existing payments before rechecking fee, status and open
    // links.
    for (var row : approved) {
      db.queryForList(
          "SELECT student_id FROM easy_students WHERE student_id=? FOR UPDATE",
          Long.class,
          row.get("studentId").longValue());
      if (row.hasNonNull("paymentId"))
        db.queryForList(
            "SELECT payment_id FROM easy_tuition_payments WHERE payment_id=? FOR UPDATE",
            Long.class,
            row.get("paymentId").longValue());
    }
    var current = rows(bid, month, plan.get("withLinks").booleanValue(),
        billingNumber(plan, "studentId", Long.MAX_VALUE),
        billingNumber(plan, "billedAmount", CoordTuitionActions.MAX_AMOUNT));
    if (!current.equals(
        JSON.convertValue(approved, new tools.jackson.core.type.TypeReference<List<Row>>() {})))
      throw new IllegalStateException("청구 대상이나 금액·링크가 바뀌었습니다. 새 초안을 확인해 주세요.");
    var now = LocalDateTime.now();
    List<Long> linkIds = new ArrayList<>();
    for (Row row : current) {
      if (row.status.equals("NO_FEE")) continue;
      long payment =
          row.paymentId != null
              ? row.paymentId
              : tuition
                  .create(
                      new EasyPaymentRequest(
                          row.studentId, bid, month, row.amount, 0L, null, null, null))
                  .paymentId();
      if (row.createLink) {
        var bank = plan.get("bank");
        var link =
            linkService.create(
                new TuitionBillLinkService.CreateRequest(
                    payment,
                    bank.get("bankName").asText(),
                    bank.get("bankAccountNo").asText(),
                    bank.get("bankAccountHolder").asText(),
                    plan.get("dueDays").intValue()),
                now);
        links
            .getReferenceById(link.linkId())
            .keepForSharing(
                cipher.encrypt(link.token(), "tuition/" + job, link.linkId()), now.plusHours(24));
        linkIds.add(link.linkId());
      }
    }
    return Map.of(
        "label", "월 청구를 확인했습니다.", "linkIds", linkIds, "shareUntil", now.plusHours(24).toString());
  }

  private static final String MATCH_FROM =
      """
      FROM easy_tuition_deposit_matches m JOIN easy_transactions t ON t.txn_id=m.txn_id
      LEFT JOIN easy_tuition_payments p ON p.payment_id=m.payment_id
      LEFT JOIN easy_students s ON s.student_id=p.student_id
      WHERE (p.payment_id IS NULL OR p.business_id=t.business_id)
      """;

  long businessForMatch(long id) {
    var found =
        db.queryForList("SELECT t.business_id " + MATCH_FROM + " AND m.match_id=?", Long.class, id);
    if (found.isEmpty()) throw new IllegalArgumentException("입금 대조 기록을 찾을 수 없습니다.");
    return found.getFirst();
  }

  Map<String, Object> check(long bid, YearMonth month) {
    requireEnabled();
    lockBusiness(bid);
    var run =
        deposits.runWithDetails(bid, month.atDay(1), month.atEndOfMonth(), LocalDateTime.now());
    // Make the changes visible to the JDBC receipt query within this transaction.
    matchRepository.flush();
    List<Map<String, Object>> review = new ArrayList<>();
    db.query(
        "SELECT m.match_id,m.status,m.reason,m.amount,s.name "
            + MATCH_FROM
            + """
             AND t.business_id=? AND m.occurred_on BETWEEN ? AND ?
             AND m.status='REVIEW' ORDER BY m.match_id
            """,
        rs -> {
          Map<String, Object> line =
              Map.of(
                  "matchId",
                  rs.getLong("match_id"),
                  "displayName",
                  CoordinatorService.maskName(rs.getString("name")),
                  "reason",
                  rs.getString("reason"),
                  "reasonText",
                  reasonText(rs.getString("reason")),
                  "amount",
                  rs.getLong("amount"));
          review.add(line);
        },
        bid,
        month.atDay(1),
        month.atEndOfMonth());
    long unpaid =
        db.queryForObject(
            """
            SELECT COUNT(DISTINCT student_id) FROM easy_tuition_payments
            WHERE business_id=? AND target_month=? AND billed_amount>paid_amount
            """,
            Long.class,
            bid,
            month.toString());
    return Map.of(
        "label",
        "자동 기록 %d건 · 확인 필요 %d건 · 미납 %d명"
            .formatted(run.summary().autoRecorded(), review.size(), unpaid),
        "autoRecorded",
        run.recorded(),
        "review",
        review,
        "unpaidCount",
        unpaid,
        "month",
        month.toString());
  }

  CoordActions.Draft decision(long bid, long id, String decision) {
    if (!Set.of("CONFIRM", "DISMISS").contains(decision))
      throw new IllegalArgumentException("CONFIRM 또는 DISMISS를 골라 주세요.");
    var found =
        db.queryForList(
            "SELECT m.amount,m.payment_id,s.name,m.reason "
                + MATCH_FROM
                + " AND m.match_id=? AND t.business_id=? AND m.status='REVIEW'",
            id,
            bid);
    if (found.isEmpty()) throw new IllegalStateException("확인할 입금이 없거나 이미 처리됐습니다.");
    var row = found.getFirst();
    if (decision.equals("CONFIRM") && row.get("payment_id") == null)
      throw new IllegalArgumentException("후보 수납이 여러 개입니다. 수납 화면에서 대상을 골라 주세요.");
    String title =
        "%s %s원 · %s · %s"
            .formatted(
                CoordinatorService.maskName((String) row.get("name")),
                row.get("amount"),
                reasonText((String) row.get("reason")),
                decision.equals("CONFIRM") ? "납부 기록" : "수강료 아님");
    var plan = new LinkedHashMap<String, Object>();
    plan.put("matchId", id);
    plan.put("decision", decision);
    plan.put("paymentId", row.get("payment_id"));
    plan.put("amount", row.get("amount"));
    return new CoordActions.Draft(DECIDE, plan, title, title);
  }

  Map<String, Object> decide(long bid, JsonNode plan) {
    requireEnabled();
    lockBusiness(bid);
    long id = plan.get("matchId").longValue();
    db.queryForObject(
        "SELECT match_id FROM easy_tuition_deposit_matches WHERE match_id=? FOR UPDATE",
        Long.class,
        id);
    String decision = plan.get("decision").asText();
    var current = decision(bid, id, decision);
    for (String key : List.of("paymentId", "amount")) {
      if (!Objects.equals(
          plan.path(key).asString(null), Objects.toString(current.plan().get(key), null)))
        throw new IllegalStateException("입금 대조가 바뀌었습니다. 다시 확인해 주세요.");
    }
    if (decision.equals("CONFIRM")) deposits.confirm(id, null, LocalDateTime.now());
    else deposits.dismiss(id, LocalDateTime.now());
    return Map.of("label", decision.equals("CONFIRM") ? "납부로 기록했습니다." : "수강료가 아닌 입금으로 표시했습니다.");
  }
}
