package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyTaxCalendarResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyTaxCalendarResponse.Item;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 학원(면세 개인사업자) 세무 달력.
 *
 * <p>기한 항목과 공휴일은 {@code easy/tax-rules/tax-calendar.json}에 근거 조문과 함께 둔다.
 * 기한이 토·일요일·공휴일이면 다음 날로 미룬다(국세기본법 제5조①). 공휴일표가 없는 해는
 * 주말만 반영하고 {@code holidayChecked=false}로 표시한다.
 */
@Component
public class EasyTaxCalendar {

  static final String RULES_PATH = "easy/tax-rules/tax-calendar.json";
  static final long MAX_DAYS = 400;

  /**
   * @param sincereCheck 성실신고확인대상이면 종소세 기한이 6월 30일
   * @param semiAnnualWithholding 원천세 반기납부 승인을 받았으면 매월 대신 1월·7월
   */
  public record Options(boolean sincereCheck, boolean semiAnnualWithholding) {}

  record Rule(String key, Integer month, String day, String title, String basis, String note,
      boolean onlySincere, boolean skipWhenSincere,
      boolean onlySemiAnnual, boolean skipWhenSemiAnnual) {}

  private final Set<LocalDate> holidays = new HashSet<>();
  private final Set<Integer> holidayYears = new HashSet<>();
  private final List<Rule> monthly = new ArrayList<>();
  private final List<Rule> yearly = new ArrayList<>();
  private final List<ShopRule> shop = new ArrayList<>();
  private final String rollForwardBasis;

  /** @param month 비어 있으면 매달. @param who general 일반과세, simple 간이과세, exempt 면세, staff 직원 있음, all 모두. */
  record ShopRule(Integer month, String day, String who, String title, String note) {}

  /** 일반 가게(회원 앱)의 세금 날짜 하나. */
  public record ShopDate(LocalDate date, String who, String title, String note) {
    public String day() {
      return date.getMonthValue() + "월 " + date.getDayOfMonth() + "일";
    }
  }

  public EasyTaxCalendar() {
    this(readRules());
  }

  EasyTaxCalendar(JsonNode root) {
    for (JsonNode h : root.path("holidays")) {
      holidays.add(LocalDate.parse(h.path("date").asText()));
    }
    for (JsonNode y : root.path("holidayYears")) {
      holidayYears.add(y.asInt());
    }
    for (JsonNode r : root.path("monthly")) {
      monthly.add(rule(r, null));
    }
    for (JsonNode r : root.path("yearly")) {
      yearly.add(rule(r, r.path("month").asInt()));
    }
    for (JsonNode r : root.path("shop")) {
      shop.add(new ShopRule(r.hasNonNull("month") ? r.path("month").asInt() : null, r.path("day").asText(),
          r.path("who").asText(), r.path("title").asText(), r.path("note").asText()));
    }
    rollForwardBasis = root.path("rollForwardBasis").asText();
  }

  public EasyTaxCalendarResponse between(LocalDate from, LocalDate to, Options options) {
    if (from == null || to == null || to.isBefore(from)) {
      throw new IllegalArgumentException("기간이 올바르지 않습니다.");
    }
    if (ChronoUnit.DAYS.between(from, to) > MAX_DAYS) {
      throw new IllegalArgumentException("한 번에 " + MAX_DAYS + "일까지만 볼 수 있습니다.");
    }
    List<Item> items = new ArrayList<>();
    // 미뤄진 기한이 기간 안으로 들어올 수 있어 한 달 앞부터 본다.
    YearMonth month = YearMonth.from(from).minusMonths(1);
    YearMonth last = YearMonth.from(to);
    for (; !month.isAfter(last); month = month.plusMonths(1)) {
      for (Rule rule : monthly) {
        add(items, rule, month, from, to, options);
      }
      for (Rule rule : yearly) {
        if (rule.month() == month.getMonthValue()) {
          add(items, rule, month, from, to, options);
        }
      }
    }
    items.sort(Comparator.comparing(Item::date).thenComparing(Item::key));

    List<String> notes = new ArrayList<>();
    notes.add("기한이 토·일요일·공휴일이면 다음 날입니다 (" + rollForwardBasis + ").");
    notes.add("학원 교습은 부가가치세 면세라 부가세 기한은 넣지 않았습니다. 과세 사업을 함께 하면 "
        + "부가세 기한을 따로 확인하세요.");
    if (items.stream().anyMatch(item -> !item.holidayChecked())) {
      notes.add("공휴일표가 없는 해는 주말만 반영했습니다. 그해 공휴일을 홈택스에서 확인하세요.");
    }
    notes.add("정부가 나중에 지정하는 임시공휴일은 반영되지 않을 수 있습니다.");
    return new EasyTaxCalendarResponse(from, to, List.copyOf(items), List.copyOf(notes));
  }

  /** 오늘부터 돌아오는 세금 날짜를 항목마다 하나씩, 가까운 순서로. 기한이 쉬는 날이면 다음 날이다. */
  public List<ShopDate> shop(LocalDate today) {
    return shop.stream().map(r -> {
      YearMonth month = YearMonth.from(today).minusMonths(1);
      for (;; month = month.plusMonths(1)) {
        if (r.month() != null && r.month() != month.getMonthValue()) continue;
        LocalDate due = rollForward(month.atDay(Integer.parseInt(r.day())));
        if (!due.isBefore(today)) return new ShopDate(due, r.who(), r.title(), r.note());
      }
    }).sorted(Comparator.comparing(ShopDate::date)).toList();
  }

  LocalDate rollForward(LocalDate date) {
    LocalDate d = date;
    while (isRestDay(d)) {
      d = d.plusDays(1);
    }
    return d;
  }

  /** 공휴일·대체공휴일·노동절인가(주말은 세지 않는다). 공휴일표에 없는 해나 나중에 정한 임시공휴일은 false. */
  public boolean isHoliday(LocalDate date) {
    return holidays.contains(date);
  }

  boolean isRestDay(LocalDate date) {
    DayOfWeek dow = date.getDayOfWeek();
    return dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY || holidays.contains(date);
  }

  private void add(List<Item> items, Rule rule, YearMonth month, LocalDate from, LocalDate to,
      Options options) {
    if (rule.onlySincere() && !options.sincereCheck()
        || rule.skipWhenSincere() && options.sincereCheck()
        || rule.onlySemiAnnual() && !options.semiAnnualWithholding()
        || rule.skipWhenSemiAnnual() && options.semiAnnualWithholding()) {
      return;
    }
    LocalDate original = "END".equals(rule.day())
        ? month.atEndOfMonth() : month.atDay(Integer.parseInt(rule.day()));
    LocalDate due = rollForward(original);
    if (due.isBefore(from) || due.isAfter(to)) {
      return;
    }
    boolean checked = holidayYears.contains(original.getYear())
        && holidayYears.contains(due.getYear());
    items.add(new Item(due, original, !due.equals(original), rule.key(), rule.title(),
        rule.basis(), rule.note(), checked));
  }

  private static Rule rule(JsonNode r, Integer month) {
    return new Rule(r.path("key").asText(), month, r.path("day").asText(),
        r.path("title").asText(), r.path("basis").asText(),
        r.hasNonNull("note") ? r.path("note").asText() : null,
        r.path("onlySincere").asBoolean(), r.path("skipWhenSincere").asBoolean(),
        r.path("onlySemiAnnual").asBoolean(), r.path("skipWhenSemiAnnual").asBoolean());
  }

  private static JsonNode readRules() {
    try (InputStream in = EasyTaxCalendar.class.getClassLoader().getResourceAsStream(RULES_PATH)) {
      if (in == null) {
        throw new IllegalStateException("세무 달력 규칙이 없습니다: " + RULES_PATH);
      }
      return new ObjectMapper().readTree(in);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
