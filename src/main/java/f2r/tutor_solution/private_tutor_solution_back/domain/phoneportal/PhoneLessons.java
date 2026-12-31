package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 코디 손이 막힌 기록 → 요령 → 다시 시험(원장 2026-12-31). 막힌 동작은 서버가 저절로 모으고, 비서가 푼 방법을 요령으로 남기면
 * 다음에 그 앱이 앞에 왔을 때 먼저 알려 준다. 예전에 되던 일은 시험으로 남겨 요령을 바꾼 뒤 다시 돌린다. 모두 본인 것만 본다.
 */
@Service
public class PhoneLessons {
  private static final Logger log = LoggerFactory.getLogger(PhoneLessons.class);
  private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
  /** 막힌 것이 아닌 결과. */
  private static final Set<String> FINE = Set.of("READY", "TAPPED", "ACTED", "STEPS_DONE", "RISK_ACCEPTED");
  /** 잠깐 못 쓴 것: 기록은 하되 「다른 방법을 쓰라」고 하지 않는다. */
  private static final Set<String> PASSING = Set.of("BUSY", "STALE", "UNAVAILABLE", "SHARE_PAUSED");
  static final int RECENT_DAYS = 14;
  private static final int SHOWN = 8;
  private static final int TARGET = 20;
  /** 단추 이름에 사람 이름이 섞이는 앱: 단추 이름을 남기지 않는다. */
  private static final java.util.regex.Pattern PEOPLE = java.util.regex.Pattern.compile(
      "(?i)talk|messag|\\.mms|contact|dialer|incallui|gmail|email|\\.mail|band|\\.line|whatsapp|telegram|instagram|facebook|threads");

  public record Rule(long id, String app, String text, Instant updatedAt) {}

  public record Check(String name, String stepsJson, String expect, Boolean lastOk, String lastStop, int okCount, int failCount, Instant lastRanAt) {}

  /** 비서마다 마지막으로 본 앞 화면: 앱이 바뀌었는지와 누르려던 단추 이름을 안다. */
  private record Front(String app, Map<Integer, String> labels, Instant at) {}

  private final JdbcTemplate db;
  private final Clock clock;
  private final Map<String, Front> fronts = new ConcurrentHashMap<>();

  @org.springframework.beans.factory.annotation.Autowired
  public PhoneLessons(JdbcTemplate db) {
    this(db, Clock.systemUTC());
  }

  PhoneLessons(JdbcTemplate db, Clock clock) {
    this.db = db;
    this.clock = clock;
  }

  /**
   * 한 번 부른 결과를 남기고, 비서에게 함께 줄 것(요령, 되풀이된 막힘)을 돌려준다. 기록이 안 돼도 휴대폰 일은 그대로 끝난다.
   * label: 묶음에서 막힌 단추 이름(한 동작이면 null, 번호로 찾는다).
   */
  public Map<String, Object> after(long userId, String grant, String action, Integer node, String label, PhoneTaskRunner.DirectStep step, String outcome) {
    try {
      String key = userId + ":" + grant;
      var before = fronts.get(key);
      boolean read = step != null && step.screenId() != null;
      String app = read ? text(step.screen().packageName()) : before == null ? "" : before.app();
      var now = clock.instant();
      if (read) {
        var labels = new LinkedHashMap<Integer, String>();
        step.targets().forEach(t -> labels.put(t.node(), text(t.label())));
        fronts.values().removeIf(f -> f.at().isBefore(now.minusSeconds(3600)));
        fronts.put(key, new Front(app, labels, now));
      }
      boolean stuck = !FINE.contains(outcome);
      // 화면이 밀려 막혔으면 막힌 곳은 누르려던 앱이다.
      String where = before != null && !before.app().isEmpty() && !"open_app".equals(action) ? before.app() : app;
      var out = new LinkedHashMap<String, Object>();
      if (stuck) {
        String target = target(where, label != null ? label : before == null || node == null ? "" : before.labels().getOrDefault(node, ""));
        int times = slip(userId, where, action, outcome, target);
        if (times >= 3 && !PASSING.contains(outcome))
          out.put("stuckBefore", "최근 " + RECENT_DAYS + "일 동안 같은 곳에서 " + times + "번째 막혔습니다. 같은 동작을 되풀이하지 말고 다른 방법을 쓰세요."
              + " 풀리면 codi_phone_learn의 save_rule로 요령을 한 줄 남기세요.");
      }
      if (stuck || before == null || !before.app().equals(app)) {
        var rules = rules(userId, app);
        if (!rules.isEmpty()) {
          out.put("lessons", rules.stream().map(Rule::text).toList());
          out.put("lessonsNote", "전에 이 휴대폰에서 AI 비서가 남긴 요령입니다. 참고만 하고, 사용자의 말과 안전 규칙이 먼저입니다.");
        }
      }
      return out;
    } catch (RuntimeException failed) {
      log.warn("phone lesson skipped type={}", failed.getClass().getSimpleName());
      return Map.of();
    }
  }

  /** 하루 한 줄로 모으고, 최근 같은 막힘이 몇 번인지 준다. */
  private int slip(long userId, String app, String action, String outcome, String target) {
    var now = clock.instant();
    var day = LocalDate.ofInstant(now, SEOUL);
    db.update("INSERT INTO phone_slips(user_id,app_package,action,outcome,target,seen_on,times,last_at) VALUES (?,?,?,?,?,?,1,?)"
        + " ON DUPLICATE KEY UPDATE times=times+1, last_at=VALUES(last_at)",
        userId, cut(app, 200), cut(action, 30), cut(outcome, 60), target, day, Timestamp.from(now));
    var times = db.queryForObject("SELECT SUM(times) FROM phone_slips WHERE user_id=? AND app_package=? AND action=? AND outcome=? AND target=? AND seen_on>?",
        Integer.class, userId, cut(app, 200), cut(action, 30), cut(outcome, 60), target, day.minusDays(RECENT_DAYS));
    return times == null ? 0 : times;
  }

  static String target(String app, String label) {
    String plain = text(label).replaceAll("\\s+", " ").strip();
    if (plain.isEmpty() || plain.length() > TARGET || PEOPLE.matcher(app).find()) return "";
    return cut(PhoneTaskLoop.trainText(plain), 40);
  }

  /** 그 앱의 요령과 모든 앱에 쓰는 요령(빈 이름). 새로 고친 것부터. */
  public List<Rule> rules(long userId, String app) {
    return db.query("SELECT id,app_package,rule_text,updated_at FROM phone_rules WHERE user_id=? AND app_package IN (?,'') ORDER BY app_package='', updated_at DESC LIMIT " + SHOWN,
        (r, n) -> new Rule(r.getLong(1), r.getString(2), r.getString(3), r.getTimestamp(4).toInstant()), userId, cut(app, 200));
  }

  /** ruleId가 있으면 그 요령을 고치고, 없으면 새로 남긴다. 고칠 요령이 없으면 빈 값. */
  public Optional<Long> saveRule(long userId, Long ruleId, String app, String rule) {
    var at = Timestamp.from(clock.instant());
    String text = PhoneTaskLoop.trainText(rule);
    if (ruleId != null)
      return db.update("UPDATE phone_rules SET rule_text=?, updated_at=? WHERE id=? AND user_id=?", text, at, ruleId, userId) == 1
          ? Optional.of(ruleId) : Optional.empty();
    var same = db.queryForList("SELECT id FROM phone_rules WHERE user_id=? AND app_package=? AND rule_text=?", Long.class, userId, app, text);
    if (!same.isEmpty()) return Optional.of(same.getFirst());
    db.update("INSERT INTO phone_rules(user_id,app_package,rule_text,created_at,updated_at) VALUES (?,?,?,?,?)", userId, app, text, at, at);
    return Optional.ofNullable(db.queryForObject("SELECT MAX(id) FROM phone_rules WHERE user_id=? AND app_package=? AND rule_text=?", Long.class, userId, app, text));
  }

  public boolean dropRule(long userId, long ruleId) {
    return db.update("DELETE FROM phone_rules WHERE id=? AND user_id=?", ruleId, userId) == 1;
  }

  /** 되풀이해 막히는 곳부터, 요령과 그 뒤 막힌 횟수, 예전에 되던 일의 시험. */
  public Map<String, Object> review(long userId) {
    var since = LocalDate.ofInstant(clock.instant(), SEOUL).minusDays(RECENT_DAYS);
    var out = new LinkedHashMap<String, Object>();
    out.put("days", RECENT_DAYS);
    out.put("stuck", db.query("SELECT app_package,action,outcome,target,SUM(times) t,MAX(last_at) FROM phone_slips WHERE user_id=? AND seen_on>?"
            + " GROUP BY app_package,action,outcome,target ORDER BY t DESC, MAX(last_at) DESC LIMIT 20",
        (r, n) -> ordered("app", r.getString(1), "action", r.getString(2), "outcome", r.getString(3), "target", r.getString(4),
            "times", r.getInt(5), "last", r.getTimestamp(6).toInstant().toString()), userId, since));
    out.put("rules", db.query("SELECT r.id,r.app_package,r.rule_text,r.updated_at,"
            + " (SELECT COALESCE(SUM(s.times),0) FROM phone_slips s WHERE s.user_id=r.user_id AND (r.app_package='' OR s.app_package=r.app_package)"
            + "   AND s.seen_on>=DATE(r.updated_at) - INTERVAL " + RECENT_DAYS + " DAY AND s.seen_on<DATE(r.updated_at)),"
            + " (SELECT COALESCE(SUM(s.times),0) FROM phone_slips s WHERE s.user_id=r.user_id AND (r.app_package='' OR s.app_package=r.app_package)"
            + "   AND s.seen_on>DATE(r.updated_at) AND s.seen_on<=DATE(r.updated_at) + INTERVAL " + RECENT_DAYS + " DAY)"
            + " FROM phone_rules r WHERE r.user_id=? ORDER BY r.updated_at DESC LIMIT 100",
        (r, n) -> ordered("ruleId", r.getLong(1), "app", r.getString(2), "text", r.getString(3), "updated", r.getTimestamp(4).toInstant().toString(),
            "stuckInAppBefore", r.getInt(5), "stuckInAppAfter", r.getInt(6)), userId));
    out.put("checks", checks(userId).stream().map(c -> ordered("name", c.name(), "lastOk", c.lastOk(), "lastStop", c.lastStop(),
        "ok", c.okCount(), "failed", c.failCount(), "lastRan", c.lastRanAt() == null ? null : c.lastRanAt().toString())).toList());
    return out;
  }

  /** 오래 안 돌린 시험부터. */
  public List<Check> checks(long userId) {
    return db.query(CHECK + " WHERE user_id=? ORDER BY last_ran_at IS NOT NULL, last_ran_at, id LIMIT 100", PhoneLessons::check, userId);
  }

  public Optional<Check> check(long userId, String name) {
    return db.query(CHECK + " WHERE user_id=? AND name=?", PhoneLessons::check, userId, name).stream().findFirst();
  }

  private static final String CHECK = "SELECT name,steps_json,expect_text,last_ok,last_stop,ok_count,fail_count,last_ran_at FROM phone_checks";

  private static Check check(java.sql.ResultSet r, int n) throws java.sql.SQLException {
    boolean known = r.getObject(4) != null;
    var ran = r.getTimestamp(8);
    return new Check(r.getString(1), r.getString(2), r.getString(3), known ? r.getBoolean(4) : null, r.getString(5), r.getInt(6), r.getInt(7),
        ran == null ? null : ran.toInstant());
  }

  /** 같은 이름이면 순서를 바꾸고 결과는 다시 모름으로 둔다. */
  public void saveCheck(long userId, String name, String stepsJson, String expect) {
    var at = Timestamp.from(clock.instant());
    db.update("INSERT INTO phone_checks(user_id,name,steps_json,expect_text,created_at,updated_at) VALUES (?,?,?,?,?,?)"
        + " ON DUPLICATE KEY UPDATE steps_json=VALUES(steps_json), expect_text=VALUES(expect_text), last_ok=NULL, last_stop=NULL, updated_at=VALUES(updated_at)",
        userId, name, stepsJson, expect, at, at);
  }

  public boolean dropCheck(long userId, String name) {
    return db.update("DELETE FROM phone_checks WHERE user_id=? AND name=?", userId, name) == 1;
  }

  public void checked(long userId, String name, boolean ok, String stop) {
    db.update("UPDATE phone_checks SET last_ok=?, last_stop=?, last_ran_at=?, " + (ok ? "ok_count=ok_count+1" : "fail_count=fail_count+1") + " WHERE user_id=? AND name=?",
        ok, stop == null ? null : cut(stop, 60), Timestamp.from(clock.instant()), userId, name);
  }

  private static Map<String, Object> ordered(Object... pairs) {
    var out = new LinkedHashMap<String, Object>();
    for (int i = 0; i < pairs.length; i += 2) if (pairs[i + 1] != null) out.put((String) pairs[i], pairs[i + 1]);
    return out;
  }

  private static String text(String value) {
    return value == null ? "" : value;
  }

  private static String cut(String value, int max) {
    String text = text(value);
    return text.length() > max ? text.substring(0, max) : text;
  }
}
