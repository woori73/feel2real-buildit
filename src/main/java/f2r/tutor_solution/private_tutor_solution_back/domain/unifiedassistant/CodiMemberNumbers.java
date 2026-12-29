package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.phonebrowser.FilingSteps;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 회원 앱 실증 숫자(원장 지시 2026-12-27). 이름·질문·빚 내용은 담지 않고 수만 센다. 회원(STUDENT)만 세고 운영자는 뺀다.
 * 지원사업 신청서에는 「지원사업 신청 자료」에 동의한 회원이 동의한 뒤에 쓴 것(agreed)만 쓸 수 있다.
 */
@Component
public class CodiMemberNumbers implements FilingSteps {
  private static final Logger log = LoggerFactory.getLogger(CodiMemberNumbers.class);
  static final String OPEN = "OPEN", FAIL = "ANSWER_FAIL", SMS = "SMS_OPEN", ANSWER = "ANSWER", CHAT = "CHAT", PHOTO = "DEBT_PHOTO", TEXT = "FSS_TEXT", RATE = "RATE_VIEW";
  /** 화면이 알려 줄 수 있는 종류. 금감원 접수는 앱이 접수번호 화면을 읽었을 때만 보낸다(codi_filing.js). 새출발기금은 아직 서버가 본 것만 센다. */
  static final Set<String> FROM_SCREEN = Set.of(SMS, "FSS_START", "FSS_SUBMIT", "FSS_DONE", "FUND_START", RATE);

  record Step(long user, String kind, LocalDateTime at) {}

  private final JdbcTemplate db;
  private final String exclude;

  /** exclude: 숫자에서 뺄 회원 번호(원장·시험 계정). 쉼표로 나눈다. */
  CodiMemberNumbers(JdbcTemplate db, @Value("${buildit.codi-app.numbers-exclude:}") Set<Long> exclude) {
    this.db = db;
    this.exclude = exclude.isEmpty() ? "" : " AND u.user_id NOT IN (" + String.join(",", exclude.stream().map(String::valueOf).toList()) + ")";
  }

  /** 기록하지 못해도 회원이 하던 일은 그대로 간다. */
  public void record(Long userId, String kind) {
    if (userId == null || userId <= 0) return;
    try {
      db.update("INSERT INTO codi_member_events (user_id, kind, created_at) SELECT user_id, ?, ? FROM users WHERE user_id=? AND role='STUDENT'",
          kind, LocalDateTime.now(KstTime.ZONE), userId);
    } catch (RuntimeException failure) {
      log.warn("회원 앱 숫자를 남기지 못했습니다: {} {}", kind, failure.getClass().getSimpleName());
    }
  }

  @Override
  public void reached(long userId, String kind) {
    record(userId, kind);
  }

  /** from~to(한국 날짜, 둘 다 포함)의 숫자. */
  Map<String, Object> report(LocalDate from, LocalDate to) {
    var steps = steps(from.minusDays(1), to);
    var first = firstDays();
    var agreed = new HashMap<Long, LocalDateTime>();
    db.query("SELECT c.user_id, c.answered_at FROM codi_member_consents c WHERE c.report_ok=TRUE AND c.notice_version=?"
        + " AND c.id=(SELECT MAX(x.id) FROM codi_member_consents x WHERE x.user_id=c.user_id)",
        rs -> { agreed.put(rs.getLong(1), rs.getTimestamp(2).toInstant().atZone(KstTime.ZONE).toLocalDateTime()); },
        CodiMemberConsent.NOTICE_VERSION);
    var out = new LinkedHashMap<String, Object>();
    out.put("from", from.toString());
    out.put("to", to.toString());
    out.put("all", total(steps, first, from, to));
    var days = new ArrayList<Map<String, Object>>();
    for (var day = from; !day.isAfter(to); day = day.plusDays(1)) {
      var one = new LinkedHashMap<String, Object>();
      one.put("date", day.toString());
      one.putAll(day(steps, first, day));
      days.add(one);
    }
    out.put("days", days);
    var usable = steps.stream().filter(s -> agreed.containsKey(s.user()) && !s.at().isBefore(agreed.get(s.user()))).toList();
    out.put("agreedMembers", agreed.size());
    out.put("agreed", total(usable, first, from, to));
    out.put("note", "all은 운영용, agreed는 지원사업 신청 자료에 동의한 회원이 동의한 뒤 쓴 숫자입니다. 신청서에는 agreed만 씁니다."
        + " submitted는 마지막 단추를 누른 수, received는 접수 화면까지 확인한 수입니다.");
    return out;
  }

  /** 하루(한국 날짜)의 숫자. */
  public Map<String, Object> daily(LocalDate day) {
    return day(steps(day.minusDays(1), day), firstDays(), day);
  }

  private Map<Long, LocalDate> firstDays() {
    var first = new HashMap<Long, LocalDate>();
    db.query("SELECT user_id, MIN(created_at) FROM codi_member_events WHERE kind='OPEN' GROUP BY user_id",
        rs -> { first.put(rs.getLong(1), rs.getTimestamp(2).toLocalDateTime().toLocalDate()); });
    return first;
  }

  private List<Step> steps(LocalDate from, LocalDate to) {
    var start = from.atStartOfDay();
    var end = to.plusDays(1).atStartOfDay();
    var steps = new ArrayList<Step>();
    String member = " u.role='STUDENT'" + exclude;
    for (String table : List.of("codi_member_events", "codi_member_uses"))
      db.query("SELECT e.user_id, e.kind, e.created_at FROM " + table + " e JOIN users u ON u.user_id=e.user_id WHERE" + member
          + " AND e.created_at>=? AND e.created_at<?",
          rs -> { steps.add(new Step(rs.getLong(1), rs.getString(2), rs.getTimestamp(3).toLocalDateTime())); }, start, end);
    db.query("SELECT r.owner_id, t.created_at FROM codi_agent_turns t JOIN codi_agent_rooms r ON r.id=t.room_id JOIN users u ON u.user_id=r.owner_id"
        + " WHERE" + member + " AND t.model IS NOT NULL AND t.created_at>=? AND t.created_at<?",
        rs -> { steps.add(new Step(rs.getLong(1), ANSWER, rs.getTimestamp(2).toInstant().atZone(KstTime.ZONE).toLocalDateTime())); },
        Timestamp.from(start.atZone(KstTime.ZONE).toInstant()), Timestamp.from(end.atZone(KstTime.ZONE).toInstant()));
    db.query("SELECT m.user_id, m.created_at FROM newstart_chat_messages m JOIN users u ON u.user_id=m.user_id WHERE" + member
        + " AND m.deleted=FALSE AND m.created_at>=? AND m.created_at<?",
        rs -> { steps.add(new Step(rs.getLong(1), CHAT, KstTime.toKst(rs.getTimestamp(2).toLocalDateTime()))); },
        KstTime.fromKst(start), KstTime.fromKst(end));
    return steps;
  }

  static Map<String, Object> day(List<Step> steps, Map<Long, LocalDate> first, LocalDate day) {
    var today = on(steps, day, day);
    var out = counts(today);
    var visitors = users(today, null);
    out.put("newMembers", (int) visitors.stream().filter(u -> day.equals(first.get(u))).count());
    var yesterday = users(on(steps, day.minusDays(1), day.minusDays(1)), null);
    out.put("cameYesterdayToo", (int) visitors.stream().filter(yesterday::contains).count());
    return out;
  }

  static Map<String, Object> total(List<Step> all, Map<Long, LocalDate> first, LocalDate from, LocalDate to) {
    var steps = on(all, from, to);
    var out = counts(steps);
    // 처음 온 다음 날 다시 온 비율. 다음 날이 아직 지나지 않은 회원은 넣지 않는다.
    int base = 0, back = 0;
    for (long user : users(steps, null)) {
      var day = first.get(user);
      if (day == null || day.isBefore(from) || !day.isBefore(to)) continue;
      base++;
      if (!users(on(steps, day.plusDays(1), day.plusDays(1)), null).contains(user)) continue;
      back++;
    }
    out.put("newMembersWithNextDay", base);
    out.put("returnedNextDay", back);
    out.put("returnedNextDayPct", base == 0 ? null : Math.round(100f * back / base));
    out.put("complaintEffort", effort(steps, "FSS"));
    out.put("fundEffort", effort(steps, "FUND"));
    return out;
  }

  private static LinkedHashMap<String, Object> counts(List<Step> steps) {
    var out = new LinkedHashMap<String, Object>();
    int answers = count(steps, ANSWER), failed = count(steps, FAIL);
    out.put("visitors", users(steps, null).size());
    out.put("askers", users(steps, ANSWER).size());
    out.put("answers", answers);
    out.put("failedAnswers", failed);
    out.put("answerPct", answers + failed == 0 ? null : Math.round(100f * answers / (answers + failed)));
    out.put("chatMembers", users(steps, CHAT).size());
    out.put("chatMessages", count(steps, CHAT));
    out.put("debtPhotos", count(steps, PHOTO));
    out.put("complaintTexts", count(steps, TEXT));
    out.put("smsOpened", count(steps, SMS));
    out.put("rateMembers", users(steps, RATE).size());
    for (var site : Map.of("complaint", "FSS", "fund", "FUND").entrySet())
      out.put(site.getKey(), Map.of("startedMembers", users(steps, site.getValue() + "_START").size(),
          "submitted", count(steps, site.getValue() + "_SUBMIT"), "received", count(steps, site.getValue() + "_DONE")));
    return out;
  }

  /** 신청 한 건에 든 품: 화면을 연 때부터 마지막 단추까지 회원이 말한 횟수(평균)와 걸린 분(평균). */
  private static Map<String, Object> effort(List<Step> steps, String site) {
    int filings = 0, talks = 0;
    long minutes = 0;
    for (var done : steps) {
      if (!done.kind().equals(site + "_SUBMIT")) continue;
      var start = steps.stream().filter(s -> s.user() == done.user() && s.kind().equals(site + "_START") && !s.at().isAfter(done.at()))
          .map(Step::at).max(LocalDateTime::compareTo);
      if (start.isEmpty()) continue;
      filings++;
      minutes += Duration.between(start.get(), done.at()).toMinutes();
      talks += (int) steps.stream().filter(s -> s.user() == done.user() && s.kind().equals(ANSWER)
          && !s.at().isBefore(start.get()) && !s.at().isAfter(done.at())).count();
    }
    var out = new LinkedHashMap<String, Object>();
    out.put("filings", filings);
    out.put("avgTalks", filings == 0 ? null : Math.round(10f * talks / filings) / 10f);
    out.put("avgMinutes", filings == 0 ? null : Math.round(10f * minutes / filings) / 10f);
    return out;
  }

  private static List<Step> on(List<Step> steps, LocalDate from, LocalDate to) {
    return steps.stream().filter(s -> !s.at().toLocalDate().isBefore(from) && !s.at().toLocalDate().isAfter(to)).toList();
  }

  private static Set<Long> users(List<Step> steps, String kind) {
    var out = new HashSet<Long>();
    for (var s : steps) if (kind == null || s.kind().equals(kind)) out.add(s.user());
    return out;
  }

  private static int count(List<Step> steps, String kind) {
    return (int) steps.stream().filter(s -> s.kind().equals(kind)).count();
  }
}
