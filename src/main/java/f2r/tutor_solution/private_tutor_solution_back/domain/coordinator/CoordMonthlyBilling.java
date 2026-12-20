package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.CodiDemoTuition;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.EasyTuitionBillLinkRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.EasyTuitionDepositMatchRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionBillLinkService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionBillingSwitch;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionDepositMatchService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.EasyTuitionTalkBill;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionTalkPayPhones;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionTalkPayService;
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
  static final String SHARE = "SHARE";
  static final String TALKPAY = "TALKPAY";
  static final String TALKPAY_DEMO_PATH = "/easy/billing/talkpay-demo/";
  static final String DEMO_NOTE = " · 시험 · 돈이 움직이지 않아요";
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
  private final TuitionTalkPayService talkPay;
  private final CodiDemoTuition demoTuition;

  void requireEnabled() {
    if (!billingSwitch.isEnabled()) throw new IllegalStateException("청구 링크 기능이 꺼져 있습니다.");
  }

  /** 카톡 청구(TALKPAY)는 청구 링크 스위치 대신 카톡 청구 연결(또는 시연 학원)로 연다. */
  static boolean talkPayRequested(String kind, JsonNode args) {
    return BILL.equals(kind) && args != null && TALKPAY.equals(args.path("delivery").asString(""));
  }

  static String delivery(JsonNode args) {
    if (!args.has("delivery")) return SHARE;
    String value = args.get("delivery").asString("");
    if (!SHARE.equals(value) && !TALKPAY.equals(value))
      throw new IllegalArgumentException("delivery는 SHARE 또는 TALKPAY입니다.");
    return value;
  }

  static boolean isKind(String kind) {
    return Set.of(BILL, CHECK, DECIDE).contains(kind);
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
      boolean createLink,
      String phone,
      boolean phoneMissing) {}

  /** 카톡 청구에 보낼 수 있는 행(새 청구·기존 미납, 금액 0 초과). */
  private static boolean billable(Row row) {
    return !"NO_FEE".equals(row.status) && row.amount != null && row.amount > 0;
  }

  private List<Row> rows(long bid, String month, boolean withLinks, Long studentId, Long billedAmount) {
    return rows(bid, month, withLinks, studentId, billedAmount, false, false);
  }

  /** talk=true면 받는 번호를 끝 4자리로만 붙인다. demo면 실제 번호 대신 시연용 가짜 번호를 쓴다. */
  private List<Row> rows(long bid, String month, boolean withLinks, Long studentId, Long billedAmount,
      boolean talk, boolean demo) {
    var now = LocalDateTime.now();
    var roster = studentId == null ? students.monthlyRoster(bid, month, now)
        : students.monthlyRoster(bid, month, now, studentId);
    if (studentId != null && roster.isEmpty())
      throw new IllegalArgumentException("이 사업체의 재원생에서 청구 대상을 찾을 수 없습니다.");
    if (roster.size() > 300) throw new IllegalArgumentException("월 청구는 최대 300명입니다. 명단을 나눠 주세요.");
    if (demo && roster.stream().anyMatch(s -> !CodiDemoTuition.STUDENT.equals(s.getName())))
      throw new IllegalArgumentException("시연에서는 시연 학생 한 명만 카톡 청구를 보낼 수 있어요.");
    Map<Long, String> phones = talk && !demo ? parentPhones(roster.stream()
        .map(CoordIdentityRepository.MonthlyRow::getStudentId).toList()) : Map.of();
    List<Row> out = roster.stream()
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
                  withLinks && !"NO_FEE".equals(status) && amount > 0 && s.getHasLink().intValue() == 0,
                  null,
                  false);
            })
        .toList();
    if (!talk) return out;
    return out.stream()
        .map(r -> {
          if (!billable(r)) return r;
          String masked = TuitionTalkPayPhones.mask(
              demo ? TuitionTalkPayPhones.DEMO_PHONE : phones.get(r.studentId));
          return new Row(r.studentId, r.displayName, r.status, r.amount, r.paymentId, false,
              masked, masked == null);
        })
        .toList();
  }

  /** 학부모 번호는 서버 안에서만 읽고, 행에는 끝 4자리만 남긴다. */
  private Map<Long, String> parentPhones(List<Long> ids) {
    if (ids.isEmpty()) return Map.of();
    String marks = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
    Map<Long, String> out = new LinkedHashMap<>();
    for (var row : db.queryForList(
        "SELECT student_id,parent_phone,parent_phone_enc FROM easy_students WHERE student_id IN (" + marks + ")",
        ids.toArray())) {
      long id = ((Number) row.get("student_id")).longValue();
      Object plain = row.get("parent_phone");
      talkPay.parentPhones().read(id, (byte[]) row.get("parent_phone_enc"), plain == null ? null : plain.toString())
          .ifPresent(phone -> out.put(id, phone));
    }
    return out;
  }

  /** 카톡 청구를 지금 보낼 수 있는지 보고, 시연(연결 OFF + 시연 학원)인지 돌려준다. */
  private boolean requireTalkPay(long bid) {
    boolean demo = !talkPay.allowed(false) && demoTuition.isDemoBusiness(bid);
    if (!talkPay.allowed(demo)) throw new IllegalStateException(TuitionTalkPayService.NOT_CONNECTED);
    return demo;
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
    boolean talk = TALKPAY.equals(delivery(args));
    boolean withLinks = !talk && args.path("withLinks").asBoolean(true);
    Long studentId = billingNumber(args, "studentId", Long.MAX_VALUE);
    Long billedAmount = billingNumber(args, "billedAmount", CoordTuitionActions.MAX_AMOUNT);
    if (billedAmount != null && studentId == null)
      throw new IllegalArgumentException("한 명의 청구 금액을 지정하려면 학생을 골라 주세요.");
    boolean demo = talk && requireTalkPay(bid);
    if (demo) {
      if (studentId == null)
        throw new IllegalArgumentException("시연에서는 시연 학생 한 명만 카톡 청구를 보낼 수 있어요.");
      if (billedAmount == null) billedAmount = CodiDemoTuition.AMOUNT;
      if (billedAmount != CodiDemoTuition.AMOUNT)
        throw new IllegalArgumentException("시연 청구 금액은 %,d원으로 정해져 있어요.".formatted(CodiDemoTuition.AMOUNT));
    }
    List<Row> rows = rows(bid, month, withLinks, studentId, billedAmount, talk, demo);
    int fresh = 0, existing = 0, unset = 0, linkCount = 0, talkCount = 0, phoneMissing = 0;
    BigInteger total = BigInteger.ZERO;
    for (Row row : rows) {
      if (row.status.equals("NEW")) {
        fresh++;
        total = total.add(BigInteger.valueOf(row.amount));
      } else if (row.status.equals("EXISTS")) existing++;
      else unset++;
      if (row.createLink) linkCount++;
      if (talk && billable(row)) {
        if (row.phoneMissing) phoneMissing++;
        else talkCount++;
      }
    }
    var bank = linkCount > 0 ? linkService.registeredAccount(bid, LocalDateTime.now()).orElse(null) : null;
    String title =
        "%s월 청구 %d명 · 합계 %,d원 · 링크 %d개 · 이미 청구 %d명 · 수강료 미설정 %d명"
            .formatted(month.substring(5), fresh, total, linkCount, existing, unset);
    if (studentId != null) {
      var row = rows.getFirst();
      String amount = row.amount == null ? "수강료 미설정" : "%s %,d원"
          .formatted(row.paymentId == null ? "청구" : "미납 잔액", row.amount);
      title = talk
          ? "%s · %s월 %s · 카톡 청구 %s".formatted(row.displayName, month.substring(5), amount,
              row.phoneMissing ? "못 보냄(학부모 번호 없음 — 학생 화면에서 넣어 주세요)"
                  : billable(row) ? "1건(" + row.phone + ")" : "0건")
          : "%s · %s월 %s · 안내 링크 %d개"
              .formatted(row.displayName, month.substring(5), amount, linkCount);
    } else if (talk) {
      title = "%s월 청구 %d명 · 합계 %,d원 · 카톡 청구 %d건 · 번호 없음 %d명 · 이미 청구 %d명 · 수강료 미설정 %d명"
          .formatted(month.substring(5), fresh, total, talkCount, phoneMissing, existing, unset);
    }
    if (bank != null) title += " · 받는 계좌 " + bank.display();
    if (demo) title += DEMO_NOTE;
    Map<String, Object> plan = new LinkedHashMap<>();
    plan.put("month", month);
    if (studentId != null) plan.put("studentId", studentId);
    if (billedAmount != null) plan.put("billedAmount", billedAmount);
    plan.put("withLinks", withLinks);
    plan.put("dueDays", days);
    if (talk) {
      plan.put("delivery", TALKPAY);
      plan.put("demo", demo);
    }
    plan.put("preview", rows);
    Map<String, Object> counts = new LinkedHashMap<>();
    counts.put("newBills", fresh);
    counts.put("totalAmount", total);
    counts.put("links", linkCount);
    counts.put("existing", existing);
    counts.put("noFee", unset);
    if (talk) {
      counts.put("talkBills", talkCount);
      counts.put("phoneMissing", phoneMissing);
    }
    plan.put("counts", counts);
    plan.put("needsBankAccount", linkCount > 0 && bank == null);
    if (bank != null) plan.put("bankRevision", bank.revision());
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
    boolean talk = TALKPAY.equals(plan.path("delivery").asString(SHARE));
    boolean demo = talk && plan.path("demo").asBoolean(false);
    if (!talk) requireEnabled();
    else if (requireTalkPay(bid) != demo)
      throw new IllegalStateException("카톡 청구 연결 상태가 바뀌었습니다. 새 초안을 확인해 주세요.");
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
        billingNumber(plan, "billedAmount", CoordTuitionActions.MAX_AMOUNT), talk, demo);
    if (!current.equals(
        JSON.convertValue(approved, new tools.jackson.core.type.TypeReference<List<Row>>() {})))
      throw new IllegalStateException("청구 대상이나 금액·링크가 바뀌었습니다. 새 초안을 확인해 주세요.");
    var now = LocalDateTime.now();
    if (current.stream().anyMatch(Row::createLink)
        && linkService.registeredAccount(bid, now)
            .filter(bank -> bank.revision().equals(plan.path("bankRevision").asString(""))).isEmpty()) {
      throw new IllegalStateException("수납 계좌가 바뀌었습니다. 새 초안을 확인해 주세요.");
    }
    List<Long> linkIds = new ArrayList<>();
    List<Long> talkBillIds = new ArrayList<>();
    int sent = 0, missing = 0, failed = 0;
    for (Row row : current) {
      if (row.status.equals("NO_FEE")) continue;
      long payment =
          row.paymentId != null
              ? row.paymentId
              : tuition
                  .create(
                      new EasyPaymentRequest(
                          row.studentId, bid, month, row.amount, 0L, null, null,
                          demo ? CodiDemoTuition.MEMO : null))
                  .paymentId();
      if (talk && billable(row)) {
        if (row.phoneMissing) {
          missing++;
          continue;
        }
        var result = talkPay.send(payment, demo, now);
        if (result.phoneMissing()) missing++;
        else if (result.status() == EasyTuitionTalkBill.Status.SENT) {
          sent++;
          talkBillIds.add(result.talkBillId());
        } else failed++;
      }
      if (row.createLink) {
        var link = linkService.create(
            new TuitionBillLinkService.CreateRequest(payment, plan.get("dueDays").intValue()), now);
        links
            .getReferenceById(link.linkId())
            .keepForSharing(
                cipher.encrypt(link.token(), "tuition/" + job, link.linkId()), now.plusHours(24));
        linkIds.add(link.linkId());
      }
    }
    if (talk) {
      Map<String, Object> out = new LinkedHashMap<>();
      out.put("label", "카톡 청구 %d건 보냄 · 번호 없음 %d명 · 실패 %d건".formatted(sent, missing, failed)
          + (demo ? DEMO_NOTE : ""));
      out.put("delivery", TALKPAY);
      out.put("talkBillIds", talkBillIds);
      out.put("linkIds", linkIds);
      out.put("shareUntil", now.plusHours(24).toString());
      if (demo && !talkBillIds.isEmpty())
        out.put("talkPayDemoPath", TALKPAY_DEMO_PATH + talkBillIds.getFirst());
      return out;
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
