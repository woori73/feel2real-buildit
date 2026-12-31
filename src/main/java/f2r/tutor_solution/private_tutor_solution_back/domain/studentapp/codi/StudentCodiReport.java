package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.StudentCodiInsights.Demand;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.StudentCodiInsights.FeatureUse;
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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 원장용 주간 리포트와 「코디 함께 만들기」 관리. 숫자·학년·익명 ID 끝 4자리만 보이고 학생 실명은 넣지 않는다.
 * (보호자 동의 확인 목록만 원장 본인 화면이라 가린 이름을 쓴다.)
 */
@Service
@Transactional(readOnly = true)
public class StudentCodiReport {
  static final Set<String> STATUSES = Set.of("NEW", "ADOPTED", "REFLECTED", "DECLINED");

  private final JdbcTemplate jdbc;
  private final StudentCodiUsage usage;
  private final StudentCodiProfileRepository profiles;
  private final long previewStudentId;

  public StudentCodiReport(JdbcTemplate jdbc, StudentCodiUsage usage, StudentCodiProfileRepository profiles,
      @Value("${buildit.student-codi.preview-student-id:0}") long previewStudentId) {
    this.jdbc = jdbc;
    this.usage = usage;
    this.profiles = profiles;
    this.previewStudentId = previewStudentId;
  }

  record Activity(String anonId, LocalDateTime at, String channel) {}

  /** 학생별 사용한 날 수(한국 날짜). */
  static Map<String, Integer> activeDays(List<Activity> rows) {
    Map<String, Set<LocalDate>> days = new HashMap<>();
    for (Activity a : rows) days.computeIfAbsent(a.anonId(), k -> new HashSet<>()).add(KstTime.toKst(a.at()).toLocalDate());
    Map<String, Integer> out = new HashMap<>();
    days.forEach((k, v) -> out.put(k, v.size()));
    return out;
  }

  static Integer median(List<Long> values) {
    if (values.isEmpty()) return null;
    var sorted = values.stream().sorted().toList();
    int mid = sorted.size() / 2;
    long m = sorted.size() % 2 == 1 ? sorted.get(mid) : (sorted.get(mid - 1) + sorted.get(mid)) / 2;
    return (int) m;
  }

  public Map<String, Object> weekly(Long businessId, LocalDate weekOf) {
    LocalDate start = StudentCodiUsage.weekStart(weekOf == null ? usage.todayKst() : weekOf);
    LocalDate end = start.plusDays(7);
    Timestamp from = Timestamp.valueOf(KstTime.fromKst(start.atStartOfDay()));
    Timestamp to = Timestamp.valueOf(KstTime.fromKst(end.atStartOfDay()));

    int invited = count("select count(*) from student_app_codes where business_id=? and status='ACTIVE'", businessId);
    List<StudentCodiProfile> all = profiles.findByBusinessId(businessId);
    List<StudentCodiProfile> joined = all.stream().filter(StudentCodiProfile::consented).toList();

    List<Activity> rows = jdbc.query("""
        select anon_id, created_at, channel from student_codi_events
        where business_id=? and created_at>=? and created_at<? and outcome='OK'""",
        (rs, i) -> new Activity(rs.getString(1), rs.getTimestamp(2).toLocalDateTime(), rs.getString(3)),
        businessId, from, to);
    Map<String, Integer> days = activeDays(rows);
    int active3 = (int) days.values().stream().filter(d -> d >= 3).count();

    LocalDateTime cohortCut = KstTime.fromKst(end.minusDays(28).atStartOfDay());
    var cohort = joined.stream().filter(p -> !p.getConsentAt().isAfter(cohortCut)).toList();
    Integer retention = cohort.isEmpty() ? null
        : (int) Math.round(100.0 * cohort.stream().filter(p -> days.containsKey(p.getAnonId())).count() / cohort.size());

    List<FeatureUse> ranking = jdbc.query("""
        select feature, uses, fails, abandons, latency_ms_total from student_codi_usage_weekly
        where business_id=? and week_start=? order by uses desc, feature""",
        (rs, i) -> new FeatureUse(rs.getString(1), StudentCodiFeatures.label(rs.getString(1)), rs.getInt(2), rs.getInt(3),
            rs.getInt(4), rs.getInt(2) == 0 ? 0 : rs.getLong(5) / rs.getInt(2)),
        businessId, java.sql.Date.valueOf(start));
    Long costMilli = jdbc.queryForObject("""
        select coalesce(sum(cost_milliwon_total),0) from student_codi_usage_weekly where business_id=? and week_start=?""",
        Long.class, businessId, java.sql.Date.valueOf(start));
    long costPerPerson = days.isEmpty() || costMilli == null ? 0 : Math.round(costMilli / 1000.0 / days.size());

    Map<String, Integer> channels = new LinkedHashMap<>(Map.of("BUTTON", 0, "PHOTO", 0, "TYPED", 0, "VOICE", 0));
    rows.forEach(r -> { if (r.channel() != null) channels.merge(r.channel(), 1, Integer::sum); });
    int asked = channels.values().stream().mapToInt(Integer::intValue).sum();
    int buttonPct = asked == 0 ? 0 : (int) Math.round(100.0 * (channels.get("BUTTON") + channels.get("PHOTO")) / asked);

    List<Long> firstUse = joined.stream().filter(p -> p.getFirstUseAt() != null)
        .map(p -> Math.max(0, Duration.between(p.getConsentAt(), p.getFirstUseAt()).toMinutes())).toList();

    Map<String, Integer> requestCounts = new HashMap<>();
    jdbc.query("""
        select summary, count(*) from student_codi_contributions
        where business_id=? and kind='REQUEST' and status='NEW' and created_at>=? group by summary""",
        rs -> { requestCounts.put(rs.getString(1), rs.getInt(2)); },
        businessId, Timestamp.valueOf(KstTime.fromKst(end.minusDays(28).atStartOfDay())));
    List<Demand> demands = StudentCodiDemand.all().stream()
        .map(c -> new Demand(c.key(), c.label(), c.existing(), requestCounts.getOrDefault(c.key(), 0)))
        .filter(d -> d.count() > 0)
        .sorted((a, b) -> Integer.compare(b.count(), a.count())).toList();

    Map<String, Integer> votes = new HashMap<>();
    jdbc.query("""
        select candidate_key, count(*) from student_codi_votes where business_id=? and week_start=? group by candidate_key""",
        rs -> { votes.put(rs.getString(1), rs.getInt(2)); }, businessId, java.sql.Date.valueOf(start));

    List<Map<String, Object>> voices = jdbc.query("""
        select contribution_id, kind, summary, rating, grade, anon_id, status, created_at from student_codi_contributions
        where business_id=? and kind<>'REQUEST' order by created_at desc limit 30""",
        (rs, i) -> row(rs.getLong(1), rs.getString(2), rs.getString(3), (Integer) rs.getObject(4), (Integer) rs.getObject(5),
            rs.getString(6), rs.getString(7), rs.getTimestamp(8).toLocalDateTime()),
        businessId);

    List<Map<String, Object>> reflected = reflected(businessId);
    var numbers = new StudentCodiInsights.Numbers(invited, joined.size(), days.size(), active3, retention, costPerPerson,
        median(firstUse), buttonPct, reflected.size());

    Map<String, Object> out = new LinkedHashMap<>();
    out.put("weekStart", start.toString());
    out.put("invited", invited);
    out.put("joined", joined.size());
    out.put("activeWeek", days.size());
    out.put("active3PerWeek", active3);
    out.put("retention4wPct", retention);
    out.put("costPerPersonWon", costPerPerson);
    out.put("costTotalWon", costMilli == null ? 0 : Math.round(costMilli / 1000.0));
    out.put("monthBudget", usage.monthBudget(businessId));
    out.put("firstUseMedianMin", numbers.firstUseMedianMin());
    out.put("channels", channels);
    out.put("buttonPct", buttonPct);
    out.put("featureRanking", ranking);
    out.put("dropoffs", StudentCodiInsights.dropoffs(ranking));
    out.put("missingRequests", demands.stream().filter(d -> !d.existing()).toList());
    out.put("topDemands", demands);
    out.put("voices", voices);
    out.put("reflected", reflected);
    out.put("reflectedCount", reflected.size());
    out.put("candidates", StudentCodiInsights.candidates(ranking, demands, votes));
    out.put("candidateMethod", "RULES");
    out.put("summary", StudentCodiInsights.summary(numbers));
    out.put("promo", promo(businessId, joined));
    return out;
  }

  /** 학생이 코디에게 묻고 답을 받는 기능. */
  static final Set<String> QUESTIONS = java.util.stream.Stream.concat(StudentCodiFeatures.AI.stream(),
      java.util.stream.Stream.of(StudentCodiFeatures.ADMISSIONS, StudentCodiFeatures.ROOM))
      .collect(java.util.stream.Collectors.toUnmodifiableSet());

  record Use(String anonId, String feature, String outcome) {}

  /** 하루 기록 → 숫자. 학생 구분 값은 세는 데만 쓰고 내보내지 않는다. */
  static Map<String, Object> dailyNumbers(List<Use> rows) {
    Set<String> visited = new HashSet<>();
    Set<String> asked = new HashSet<>();
    Set<String> answered = new HashSet<>();
    Map<String, int[]> byFeature = new java.util.TreeMap<>();
    int questions = 0;
    int answers = 0;
    for (Use u : rows) {
      visited.add(u.anonId());
      int[] n = byFeature.computeIfAbsent(u.feature(), k -> new int[3]);
      n["OK".equals(u.outcome()) ? 0 : "FAIL".equals(u.outcome()) ? 1 : 2]++;
      if (!QUESTIONS.contains(u.feature())) continue;
      asked.add(u.anonId());
      questions++;
      if (!"OK".equals(u.outcome())) continue;
      answered.add(u.anonId());
      answers++;
    }
    List<Map<String, Object>> features = new ArrayList<>();
    byFeature.forEach((key, n) -> {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("feature", StudentCodiFeatures.label(key));
      m.put("ok", n[0]);
      m.put("failed", n[1]);
      m.put("abandoned", n[2]);
      features.add(m);
    });
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("visitedStudents", visited.size());
    out.put("askedStudents", asked.size());
    out.put("answeredStudents", answered.size());
    out.put("questions", questions);
    out.put("answers", answers);
    out.put("answerPct", questions == 0 ? null : (int) Math.round(100.0 * answers / questions));
    out.put("features", features);
    return out;
  }

  /** 하루 실증 숫자(한국 날짜). 연습 학생은 빼고, 이름·글 내용은 넣지 않는다. */
  public Map<String, Object> daily(Long businessId, LocalDate date) {
    LocalDate day = date == null ? usage.todayKst() : date;
    Timestamp from = Timestamp.valueOf(KstTime.fromKst(day.atStartOfDay()));
    Timestamp to = Timestamp.valueOf(KstTime.fromKst(day.plusDays(1).atStartOfDay()));
    String notPreview = " and anon_id not in (select p.anon_id from student_codi_profiles p where p.business_id=? and p.student_id=?)";

    List<Use> rows = jdbc.query("select anon_id, feature, outcome from student_codi_events"
            + " where business_id=? and created_at>=? and created_at<?" + notPreview,
        (rs, i) -> new Use(rs.getString(1), rs.getString(2), rs.getString(3)),
        businessId, from, to, businessId, previewStudentId);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("date", day.toString());
    out.putAll(dailyNumbers(rows));
    String rated = "select count(*) from student_codi_contributions where business_id=? and created_at>=? and created_at<?"
        + notPreview + " and rating";
    out.put("ratedGood", count(rated + ">0", businessId, from, to, businessId, previewStudentId));
    out.put("ratedBad", count(rated + "<0", businessId, from, to, businessId, previewStudentId));
    String messages = "select count(*) from student_codi_messages where business_id=? and created_at>=? and created_at<?"
        + " and student_id<>? and from_academy=? and by_codi=false";
    out.put("studentMessages", count(messages, businessId, from, to, previewStudentId, false));
    out.put("teacherMessages", count(messages, businessId, from, to, previewStudentId, true));
    return out;
  }

  /**
   * 홍보용 성과 요약: 학생(만 14세 미만은 보호자)이 홍보에 동의한 학생의 성과만 숫자로. 실명·별명 없음.
   * 미니앱·판과 대회 참가는 아직 기능이 없어 0으로 둔다(향후).
   */
  Map<String, Object> promo(Long businessId, List<StudentCodiProfile> joined) {
    var agreed = joined.stream().filter(StudentCodiProfile::isPromoOk).map(StudentCodiProfile::getAnonId).toList();
    int users = agreed.isEmpty() ? 0 : count("select count(distinct anon_id) from student_codi_events where business_id=? and outcome='OK' and anon_id in ("
        + String.join(",", agreed.stream().map(a -> "?").toList()) + ")", concat(businessId, agreed));
    int reflected = agreed.isEmpty() ? 0 : count("select count(*) from student_codi_contributions where business_id=? and status='REFLECTED' and anon_id in ("
        + String.join(",", agreed.stream().map(a -> "?").toList()) + ")", concat(businessId, agreed));
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("agreedStudents", agreed.size());
    m.put("activeStudents", users);
    m.put("reflectedIdeas", reflected);
    m.put("miniApps", 0);
    m.put("contestEntries", 0);
    m.put("lines", List.of(
        "학원 전용 AI 코디를 쓰는 학생 " + users + "명(홍보 동의 학생 기준)",
        "학생 제안으로 개선한 기능 " + reflected + "건",
        "학생이 만든 미니앱·판 0개 · 대회 참가 0명(준비 중)"));
    return m;
  }

  private static Object[] concat(Long businessId, List<String> ids) {
    Object[] args = new Object[ids.size() + 1];
    args[0] = businessId;
    for (int i = 0; i < ids.size(); i++) args[i + 1] = ids.get(i);
    return args;
  }

  /** 「학생 제안 → 반영됨」. 별명은 학생이 표시에 동의했을 때만. */
  List<Map<String, Object>> reflected(Long businessId) {
    List<Map<String, Object>> list = jdbc.query("""
        select c.summary, c.feature_key, c.release_ref, c.reflected_on, p.nickname, p.credit_ok
        from student_codi_contributions c left join student_codi_profiles p on p.anon_id=c.anon_id
        where c.business_id=? and c.status='REFLECTED' order by c.reflected_on desc, c.contribution_id desc""",
        (rs, i) -> {
          Map<String, Object> m = new LinkedHashMap<>();
          m.put("summary", rs.getString(1));
          m.put("featureKey", rs.getString(2));
          m.put("releaseRef", rs.getString(3));
          m.put("reflectedOn", rs.getDate(4) == null ? null : rs.getDate(4).toLocalDate().toString());
          m.put("credit", rs.getBoolean(6) && rs.getString(5) != null ? rs.getString(5) + " 학생 제안으로 만들었어요" : null);
          return m;
        }, businessId);
    return list;
  }

  private static Map<String, Object> row(long id, String kind, String summary, Integer rating, Integer grade, String anonId,
      String status, LocalDateTime at) {
    Map<String, Object> m = new LinkedHashMap<>();
    m.put("id", id);
    m.put("kind", kind);
    m.put("summary", summary);
    m.put("rating", rating);
    m.put("grade", grade);
    m.put("who", "학생-" + anonId.substring(Math.max(0, anonId.length() - 4)));
    m.put("status", status);
    m.put("at", KstTime.toKst(at).withNano(0).toString());
    return m;
  }

  public record Decision(String status, String featureKey, String releaseRef, String reflectedOn) {}

  /** 원장이 제안을 채택·반영·보류로 표시한다(반영 날짜·관련 PR·릴리스 번호). */
  @Transactional
  public void decide(Long businessId, Long contributionId, Decision d) {
    if (d == null || !STATUSES.contains(d.status())) throw new IllegalArgumentException("상태를 확인해 주세요.");
    String feature = blankToNull(d.featureKey());
    if (feature != null && !StudentCodiFeatures.LABELS.containsKey(feature)) throw new IllegalArgumentException("기능 이름을 확인해 주세요.");
    String ref = blankToNull(d.releaseRef());
    if (ref != null && (ref.length() > 60 || !ref.matches("[#A-Za-z0-9._/ -]+"))) {
      throw new IllegalArgumentException("관련 번호는 PR·릴리스 번호만 적어 주세요.");
    }
    LocalDate on = "REFLECTED".equals(d.status())
        ? (blankToNull(d.reflectedOn()) == null ? usage.todayKst() : LocalDate.parse(d.reflectedOn())) : null;
    int n = jdbc.update("""
        update student_codi_contributions set status=?, feature_key=?, release_ref=?, reflected_on=?
        where contribution_id=? and business_id=? and kind<>'REQUEST'""",
        d.status(), feature, ref, on == null ? null : java.sql.Date.valueOf(on), contributionId, businessId);
    if (n == 0) throw new IllegalArgumentException("제안을 찾을 수 없습니다.");
  }

  /** 초대받은 재원생의 보호자 동의 상태(원장 본인 화면 — 가린 이름). */
  public List<Map<String, Object>> consents(Long businessId) {
    return jdbc.query("""
        select s.student_id, s.name, s.grade, p.consent_kind, p.feature_flags from student_app_codes c
        join easy_students s on s.student_id=c.student_id
        left join student_codi_profiles p on p.business_id=c.business_id and p.student_id=c.student_id
        where c.business_id=? and c.status='ACTIVE' and s.status='ENROLLED' order by s.grade, s.student_id""",
        (rs, i) -> {
          Map<String, Object> m = new LinkedHashMap<>();
          m.put("studentId", rs.getLong(1));
          m.put("maskedName", CoordinatorService.maskName(rs.getString(2)));
          m.put("grade", rs.getObject(3));
          m.put("consent", rs.getString(4));
          m.put("features", StudentCodiFeatures.switches(rs.getString(5)));
          return m;
        }, businessId);
  }

  private int count(String sql, Object... args) {
    Integer n = jdbc.queryForObject(sql, Integer.class, args);
    return n == null ? 0 : n;
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s.strip();
  }

  static List<String> candidateKeys(List<StudentCodiInsights.Candidate> list) {
    return new ArrayList<>(list.stream().map(StudentCodiInsights.Candidate::key).toList());
  }
}
