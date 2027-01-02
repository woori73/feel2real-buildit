package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * 면세사업자 사업장현황신고(다음 해 2월 10일) 준비. 장부와 수납 기록으로 신고서(별지 제19호)와 학원사업자 수입금액
 * 검토표(별지 제19호의5)의 칸을 채우고, 장부에 없는 숫자만 원장에게 묻는다. 제출은 사업자가 홈택스에서 직접 한다.
 * 수입·비용은 손익계산서와 같은 기준(POSTED 분개)이라 장부 화면의 합계와 맞는다.
 */
@Service
public class EasyStatusReport {

  /** 원장이 직접 적는 값. 비어 있으면(null) 아직 안 적은 것, 0은 「없음」이다. 면적은 ㎡. */
  public record Answers(Double roomArea, Integer roomCount, Double officeArea, Integer deskCount, Double loungeArea,
      Integer busCount, Integer courseCount, Integer teacherCount, Long teacherPay, Integer staffCount, Long staffPay,
      Long cashReceiptSales, Long employmentSupport, Long deposit, Long carCost, Long electricCost,
      List<Course> courses, Totals totals) {
    static final Answers EMPTY = new Answers(null, null, null, null, null, null, null, null, null, null, null, null, null,
        null, null, null, null, null);

    /** 지난해 신고에서 그대로 이어 쓸 만한 것은 시설뿐이다. */
    Answers facilities() {
      return new Answers(roomArea, roomCount, officeArea, deskCount, loungeArea, busCount, courseCount,
          null, null, null, null, null, null, deposit, null, null, null, null);
    }
  }

  /** 장부가 비어 있을 때만 쓰는 한 해 합계(처음 온 원장이 홈택스 조회 숫자를 바로 적는다). etcIncome은 매출 합계 가운데 수강료가 아닌 몫. */
  public record Totals(Long cardSales, Long invoiceSales, Long otherSales, Long etcIncome, Long rent, Long books, Long ads,
      Long gotTaxInvoice, Long gotInvoice, Long gotCard) {
    static final Totals EMPTY = new Totals(null, null, null, null, null, null, null, null, null, null);
  }

  /** 교습현황 한 줄: 과목(과정)명 · 매월 수강 인원의 합 · 월 수강료. */
  public record Course(String name, long people, long price) {
    long total() { return Math.multiplyExact(people, price); }
  }

  /** 신고서 ② 수입금액 구성. cashFromHometax는 현금영수증 칸이 원장이 적은 홈택스 합계인지. */
  public record Sales(long total, long invoice, long card, long cashReceipt, long other, boolean cashFromHometax) {}

  /** 신고서 ③ 적격증명 수취. */
  public record Evidence(long total, long invoice, long taxInvoice, long card) {}

  /** 검토표 4. 총수입금액 명세. */
  public record Income(long total, long tuition, long support, long etc) {}

  /** 검토표 5. 주요 기본경비. null은 장부로 알 수 없어 원장이 적을 칸. */
  public record Costs(long books, long ads, Long deposit, long rent, Long car, Long electric, long otherEvidence) {}

  public record CourseLine(String name, long people, long price, long total) {}

  public record Report(long businessId, String name, int year, String due, long daysLeft, boolean academy, boolean typed,
      Sales sales, Evidence evidence, Income income, Costs costs, List<CourseLine> courses, long courseTotal,
      int tuitionMonths, long salaryInLedger, Answers answers, List<String> missing, List<String> checks) {}

  /** 분개를 증빙별로 모은 한 줄. */
  record Line(boolean income, String code, String account, String evidence, String payMethod, long amount) {}

  /** 장부 밖 사정: 확인할 거래 수, 수입으로 넣지 않은 입금 건수·합계. */
  record Open(long questions, long unpostedIncome, long unpostedAmount) {}

  private final EasyTutorAccessService access;
  private final EasyLedgerAutopilot autopilot;
  private final EasyTaxCalendar calendar;
  private final JdbcTemplate db;
  private final Clock clock;
  private final JsonMapper json = JsonMapper.builder().build();

  @Autowired
  public EasyStatusReport(EasyTutorAccessService access, EasyLedgerAutopilot autopilot, EasyTaxCalendar calendar,
      JdbcTemplate db) {
    this(access, autopilot, calendar, db, Clock.system(KstTime.ZONE));
  }

  EasyStatusReport(EasyTutorAccessService access, EasyLedgerAutopilot autopilot, EasyTaxCalendar calendar,
      JdbcTemplate db, Clock clock) {
    this.access = access;
    this.autopilot = autopilot;
    this.calendar = calendar;
    this.db = db;
    this.clock = clock;
  }

  /** 지금 준비할 귀속연도: 상반기에는 지난해, 하반기에는 올해. */
  static int defaultYear(LocalDate today) {
    return today.getMonthValue() <= 6 ? today.getYear() - 1 : today.getYear();
  }

  @Transactional(readOnly = true)
  public Report read(AuthenticatedPrincipal principal, Long businessId, Integer year) {
    EasyBusiness business = access.requireAllowedBusiness(principal, businessId);
    int target = checked(year);
    return report(business, target, saved(businessId, target));
  }

  @Transactional
  public Report save(AuthenticatedPrincipal principal, Long businessId, Integer year, Answers answers) {
    EasyBusiness business = access.requireAllowedBusiness(principal, businessId);
    int target = checked(year);
    Answers clean = valid(answers);
    db.update("insert into easy_status_reports (business_id, report_year, answers_json, updated_at) values (?,?,?,?)"
            + " on duplicate key update answers_json = values(answers_json), updated_at = values(updated_at)",
        businessId, target, json.writeValueAsString(clean), LocalDateTime.now(clock));
    return report(business, target, clean);
  }

  /** 대화로 말한 값만 더한다. 이미 적은 다른 값은 그대로 둔다. */
  @Transactional
  public Report fill(AuthenticatedPrincipal principal, Long businessId, Integer year, JsonNode said) {
    if (said == null || !said.isObject() || said.isEmpty()) return read(principal, businessId, year);
    access.requireAllowedBusiness(principal, businessId);
    return save(principal, businessId, year, merge(json, saved(businessId, checked(year)), said));
  }

  static Answers merge(JsonMapper json, Answers before, JsonNode said) {
    ObjectNode all = json.valueToTree(before);
    for (var entry : said.properties()) {
      if (!all.has(entry.getKey())) throw new IllegalArgumentException("알 수 없는 칸입니다: " + entry.getKey());
      if ("totals".equals(entry.getKey()) && all.get("totals") instanceof ObjectNode kept && entry.getValue() instanceof ObjectNode more)
        kept.setAll(more);
      else all.set(entry.getKey(), entry.getValue());
    }
    try {
      return json.treeToValue(all, Answers.class);
    } catch (JacksonException e) {
      throw new IllegalArgumentException("숫자와 과목을 다시 확인해 주세요.");
    }
  }

  private int checked(Integer year) {
    LocalDate today = LocalDate.now(clock);
    int target = year == null ? defaultYear(today) : year;
    if (target < 2020 || target > today.getYear()) throw new IllegalArgumentException("신고할 연도를 확인해 주세요.");
    return target;
  }

  static Answers valid(Answers a) {
    if (a == null) return Answers.EMPTY;
    for (Number n : new Number[] {a.roomArea, a.roomCount, a.officeArea, a.deskCount, a.loungeArea, a.busCount,
        a.courseCount, a.teacherCount, a.teacherPay, a.staffCount, a.staffPay, a.cashReceiptSales, a.employmentSupport,
        a.deposit, a.carCost, a.electricCost})
      if (n != null && !(n.doubleValue() >= 0 && n.doubleValue() <= 100_000_000_000d))
        throw new IllegalArgumentException("숫자는 0 이상으로 적어 주세요.");
    Totals t = a.totals == null ? Totals.EMPTY : a.totals;
    for (Long n : new Long[] {t.cardSales, t.invoiceSales, t.otherSales, t.etcIncome, t.rent, t.books, t.ads, t.gotTaxInvoice,
        t.gotInvoice, t.gotCard})
      if (n != null && (n < 0 || n > 100_000_000_000L)) throw new IllegalArgumentException("숫자는 0 이상으로 적어 주세요.");
    if (a.courses == null) return a;
    if (a.courses.size() > 100) throw new IllegalArgumentException("과목은 100줄까지 적을 수 있습니다.");
    for (Course c : a.courses)
      if (c == null || c.name == null || c.name.isBlank() || c.name.length() > 60 || c.people < 0 || c.people > 1_000_000
          || c.price < 0 || c.price > 1_000_000_000)
        throw new IllegalArgumentException("과목 이름, 인원, 수강료를 확인해 주세요.");
    return a;
  }

  /** 올해 적은 값이 없으면 지난해 시설만 이어 쓴다. */
  private Answers saved(long businessId, int year) {
    var rows = db.query("select report_year, answers_json from easy_status_reports where business_id = ?"
            + " and report_year in (?, ?) order by report_year desc",
        (rs, i) -> java.util.Map.entry(rs.getInt(1), json.readValue(rs.getString(2), Answers.class)),
        businessId, year, year - 1);
    if (rows.isEmpty()) return Answers.EMPTY;
    var latest = rows.getFirst();
    return latest.getKey() == year ? latest.getValue() : latest.getValue().facilities();
  }

  private Report report(EasyBusiness business, int year, Answers answers) {
    long bid = business.getBusinessId();
    LocalDate from = LocalDate.of(year, 1, 1);
    LocalDate to = LocalDate.of(year, 12, 31);
    List<Line> lines = db.query("select a.direction, a.code, a.name, t.evidence_type, t.pay_method,"
            + " sum(case when a.direction = 'INCOME' then l.credit - l.debit else l.debit - l.credit end)"
            + " from easy_journal_lines l join easy_journal_entries e on e.entry_id = l.entry_id"
            + " join easy_accounts a on a.account_id = l.account_id left join easy_transactions t on t.txn_id = e.txn_id"
            + " where e.business_id = ? and e.status = 'POSTED' and e.occurred_on between ? and ?"
            + " and a.direction in ('INCOME', 'EXPENSE')"
            + " group by a.direction, a.code, a.name, t.evidence_type, t.pay_method",
        (rs, i) -> new Line("INCOME".equals(rs.getString(1)), rs.getString(2), rs.getString(3), rs.getString(4),
            rs.getString(5), rs.getLong(6)), bid, from, to);
    List<Course> billed = db.query("select course, billed_amount, count(*) from (select p.billed_amount,"
            + " coalesce((select max(c.name) from easy_class_members m join easy_classes c on c.class_id = m.class_id"
            + " where m.student_id = p.student_id and c.business_id = p.business_id and m.released_on is null), '수강료') course"
            + " from easy_tuition_payments p where p.business_id = ? and p.billed_amount > 0"
            + " and p.target_month between ? and ?) x group by course, billed_amount order by course, billed_amount",
        (rs, i) -> new Course(rs.getString(1), rs.getLong(3), rs.getLong(2)), bid, year + "-01", year + "-12");
    int months = db.queryForObject("select count(distinct target_month) from easy_tuition_payments where business_id = ?"
        + " and billed_amount > 0 and target_month between ? and ?", Integer.class, bid, year + "-01", year + "-12");
    Open open = db.queryForObject("select count(*), coalesce(sum(t.amount), 0) from easy_transactions t"
            + " where t.business_id = ? and t.direction = 'INCOME' and t.occurred_on between ? and ?"
            + " and t.original_txn_id is null and coalesce(t.is_expense_reversal, 0) = 0"
            + " and coalesce(t.tax_class, '') <> 'NOT_INCOME'"
            + " and not exists (select 1 from easy_journal_entries e where e.txn_id = t.txn_id and e.status = 'POSTED')",
        (rs, i) -> new Open(autopilot.count(bid, from, to), rs.getLong(1), rs.getLong(2)), bid, from, to);
    boolean academy = !"PUBLISHING".equals(business.getCode()) && "education".equals(business.getTaxIndustryCode());
    LocalDate due = calendar.between(LocalDate.of(year + 1, 2, 1), LocalDate.of(year + 1, 2, 28),
            new EasyTaxCalendar.Options(false, false)).items().stream()
        .filter(i -> "BUSINESS_STATUS_REPORT".equals(i.key())).findFirst().orElseThrow().date();
    return build(bid, business.getName(), year, due, LocalDate.now(clock), academy, lines, billed, months, open, answers);
  }

  static Report build(long businessId, String name, int year, LocalDate due, LocalDate today, boolean academy,
      List<Line> posted, List<Course> billed, int tuitionMonths, Open open, Answers a) {
    boolean typed = posted.isEmpty();
    Totals t = a.totals == null ? Totals.EMPTY : a.totals;
    List<Line> lines = typed ? typedLines(t, a.cashReceiptSales) : posted;
    long total = 0, invoice = 0, card = 0, cash = 0, tuition = 0;
    long gotInvoice = 0, gotTaxInvoice = 0, gotCard = 0;
    long books = 0, ads = 0, rent = 0, car = 0, electric = 0, salary = 0, otherEvidence = 0;
    for (Line line : lines) {
      String proof = proof(line);
      long amount = line.amount;
      if (line.income) {
        total += amount;
        switch (proof) {
          case "INVOICE" -> invoice += amount;
          case "CARD" -> card += amount;
          case "CASH" -> cash += amount;
          default -> { }
        }
        if ("INCOME_TUITION".equals(line.code)) tuition += amount;
        continue;
      }
      switch (proof) {
        case "INVOICE" -> gotInvoice += amount;
        case "TAX" -> gotTaxInvoice += amount;
        case "CARD", "CASH" -> gotCard += amount;
        default -> { }
      }
      if ("EXPENSE_PRINT".equals(line.code)) books += amount;
      else if ("EXPENSE_AD".equals(line.code)) ads += amount;
      else if ("EXPENSE_RENT".equals(line.code)) rent += amount;
      else if ("EXPENSE_SALARY".equals(line.code)) salary += amount;
      else if (line.account.contains("차량")) car += amount;
      else if (line.account.contains("전기")) electric += amount;
      else if (!"NONE".equals(proof)) otherEvidence += amount;
    }
    boolean fromHometax = a.cashReceiptSales != null;
    if (fromHometax) cash = a.cashReceiptSales;
    long other = total - invoice - card - cash;
    long support = a.employmentSupport == null ? 0 : a.employmentSupport;
    List<Course> courses = a.courses != null ? a.courses : billed;
    List<CourseLine> courseLines = courses.stream().map(c -> new CourseLine(c.name, c.people, c.price, c.total())).toList();
    long courseTotal = courseLines.stream().mapToLong(CourseLine::total).sum();
    Long carCost = car > 0 ? Long.valueOf(car) : a.carCost;
    Long electricCost = electric > 0 ? Long.valueOf(electric) : a.electricCost;

    if (typed) {
      gotTaxInvoice = zero(t.gotTaxInvoice);
      gotInvoice = zero(t.gotInvoice);
      gotCard = zero(t.gotCard);
      otherEvidence = Math.max(0, gotTaxInvoice + gotInvoice + gotCard - books - ads - rent - zero(carCost) - zero(electricCost));
    }

    List<String> missing = new ArrayList<>();
    if (!fromHometax) missing.add("cashReceiptSales");
    if (typed) {
      need(missing, "totals.cardSales", t.cardSales);
      need(missing, "totals.invoiceSales", t.invoiceSales);
      need(missing, "totals.otherSales", t.otherSales);
      need(missing, "totals.gotTaxInvoice", t.gotTaxInvoice);
      need(missing, "totals.gotInvoice", t.gotInvoice);
      need(missing, "totals.gotCard", t.gotCard);
      if (academy) {
        need(missing, "totals.etcIncome", t.etcIncome);
        need(missing, "totals.rent", t.rent);
        need(missing, "totals.books", t.books);
        need(missing, "totals.ads", t.ads);
      }
    }
    if (academy) {
      need(missing, "roomArea", a.roomArea);
      need(missing, "roomCount", a.roomCount);
      need(missing, "officeArea", a.officeArea);
      need(missing, "deskCount", a.deskCount);
      need(missing, "loungeArea", a.loungeArea);
      need(missing, "busCount", a.busCount);
      need(missing, "courseCount", a.courseCount);
      need(missing, "teacherCount", a.teacherCount);
      need(missing, "teacherPay", a.teacherPay);
      need(missing, "staffCount", a.staffCount);
      need(missing, "staffPay", a.staffPay);
      need(missing, "employmentSupport", a.employmentSupport);
      need(missing, "deposit", a.deposit);
      need(missing, "carCost", carCost);
      need(missing, "electricCost", electricCost);
      if (a.courses == null) missing.add("courses");
    }

    List<String> checks = new ArrayList<>();
    if (!today.isAfter(LocalDate.of(year, 12, 31)))
      checks.add(year + "년이 아직 끝나지 않았어요. 12월 31일까지의 " + (typed ? "금액으로 다시 적어 주세요." : "거래를 넣으면 숫자가 바뀝니다."));
    if (open.questions > 0) checks.add("장부에 확인할 거래가 " + open.questions + "건 있어요. 먼저 정리하면 숫자가 정확해집니다.");
    if (open.unpostedIncome > 0)
      checks.add("장부 수입에 넣지 않은 입금이 " + open.unpostedIncome + "건, " + won(open.unpostedAmount)
          + " 있어요. 수강료가 빠지지 않았는지 봐 주세요.");
    if (other < 0)
      checks.add("현금영수증 금액이 장부에서 카드·계산서를 뺀 수입보다 " + won(-other) + " 많아요. 장부에 빠진 수입이 있는지 확인해 주세요.");
    if (academy && !courses.isEmpty() && courseTotal != tuition && !(typed && missing.contains("totals.cardSales")))
      checks.add("교습현황 합계가 " + (typed ? "적은" : "장부") + " 수강료보다 " + won(Math.abs(courseTotal - tuition))
          + (courseTotal > tuition ? " 많아요." : " 적어요.") + " 할인·환불이나 빠진 달이 있는지 봐 주세요.");
    if (typed && zero(t.etcIncome) > total) checks.add("수강료가 아닌 수입이 전체 수입보다 많아요. 다시 봐 주세요.");
    if (!typed && academy && a.teacherPay != null && a.staffPay != null && a.teacherPay + a.staffPay != salary)
      checks.add("적은 급여 합계가 장부의 급여·강사비 " + won(salary) + "와 달라요. 지급명세서와 같은 금액인지 확인해 주세요.");
    if (support > total - tuition)
      checks.add("고용보험 지원금이 " + (typed ? "적은" : "장부의") + " 수강료 외 수입보다 많아요. 지원금이 " + (typed ? "그 안에" : "장부에") + " 들어 있는지 봐 주세요.");

    return new Report(businessId, name, year, due.toString(), ChronoUnit.DAYS.between(today, due), academy, typed,
        new Sales(total, invoice, card, cash, other, fromHometax),
        new Evidence(gotInvoice + gotTaxInvoice + gotCard, gotInvoice, gotTaxInvoice, gotCard),
        new Income(total, tuition, support, Math.max(0, total - tuition - support)),
        new Costs(books, ads, a.deposit, rent, carCost, electricCost, otherEvidence),
        courseLines, courseTotal, tuitionMonths, salary, a, missing, checks);
  }

  /** 적은 합계를 장부 한 줄처럼 바꾼다. 수강료가 아닌 몫은 수강료에서 빼 기타수입으로 옮긴다. */
  private static List<Line> typedLines(Totals t, Long cash) {
    String tuition = "INCOME_TUITION";
    return List.of(new Line(true, tuition, "", "CREDIT_CARD", null, zero(t.cardSales)),
        new Line(true, tuition, "", "INVOICE", null, zero(t.invoiceSales)),
        new Line(true, tuition, "", "CASH_RECEIPT", null, zero(cash)),
        new Line(true, tuition, "", "NONE", null, zero(t.otherSales) - zero(t.etcIncome)),
        new Line(true, "INCOME_ETC", "", "NONE", null, zero(t.etcIncome)),
        new Line(false, "EXPENSE_RENT", "", "NONE", null, zero(t.rent)),
        new Line(false, "EXPENSE_PRINT", "", "NONE", null, zero(t.books)),
        new Line(false, "EXPENSE_AD", "", "NONE", null, zero(t.ads)));
  }

  private static long zero(Long n) {
    return n == null ? 0 : n;
  }

  private static void need(List<String> missing, String key, Object value) {
    if (value == null) missing.add(key);
  }

  /** 증빙 칸이 있으면 그것으로, 없으면 결제수단으로 본다. 통장 입금·이체는 증빙이 없는 것으로 둔다. */
  static String proof(Line line) {
    String evidence = line.evidence == null ? "" : line.evidence;
    switch (evidence) {
      case "INVOICE": return "INVOICE";
      case "TAX_INVOICE": return "TAX";
      case "CREDIT_CARD": return "CARD";
      case "CASH_RECEIPT": return "CASH";
      case "NONE", "OTHER": return "NONE";
      default: break;
    }
    String pay = line.payMethod == null ? "" : line.payMethod.toUpperCase(java.util.Locale.ROOT);
    if (pay.contains("현금영수증")) return "CASH";
    return pay.contains("카드") || pay.contains("CARD") ? "CARD" : "NONE";
  }

  private static String won(long amount) {
    return String.format(java.util.Locale.KOREA, "%,d원", amount);
  }
}
