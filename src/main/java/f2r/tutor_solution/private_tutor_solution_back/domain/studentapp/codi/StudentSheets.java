package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.StudySheets.Item;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 종이 채점과 확인 시험(원장 승인 2027-01-01). 문항마다 맞음·틀림·못 풂을 적고, 유형별 익힘({@link MirrorMath#mastery})과
 * 확인 시험의 예상 등급을 폭으로 낸다. 주간지·변형문제에는 등급을 붙이지 않는다. 계산은 모두 코드이고 AI를 부르지 않는다.
 */
@RestController
@RequestMapping("/api/naesintest/app/codi/sheets")
public class StudentSheets {
  static final String RIGHT = "O", WRONG = "X", BLANK = "BLANK";
  static final int MAX_SKILLS = 5;

  private final StudentCodiService codi;
  private final StudySheets sheets;
  private final JdbcTemplate jdbc;
  private final Clock clock;

  @org.springframework.beans.factory.annotation.Autowired
  public StudentSheets(StudentCodiService codi, StudySheets sheets, JdbcTemplate jdbc) {
    this(codi, sheets, jdbc, Clock.systemUTC());
  }

  StudentSheets(StudentCodiService codi, StudySheets sheets, JdbcTemplate jdbc, Clock clock) {
    this.codi = codi;
    this.sheets = sheets;
    this.jdbc = jdbc;
    this.clock = clock;
  }

  record Mark(String sheet, String itemId, String subject, String tag, String result, LocalDate on) {}

  /** wrong·blank는 종이를 채점할 때 누른 문항(나머지는 맞음), answers는 확인 시험에서 고른 번호(1~5, 안 고르면 빼거나 null). */
  public record MarkForm(List<String> wrong, List<String> blank, Map<String, Integer> answers) {}

  /** 확인 시험 목록, 과목별 예상 등급, 다시 볼 유형. */
  @GetMapping
  public ResponseEntity<Map<String, Object>> view(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    var me = codi.consentedMe(p);
    return privateJson(summary(marks(me.businessId(), me.student().getStudentId()), me.student().getGrade()));
  }

  /** 한 쪽의 문항. 확인 시험은 문제와 보기까지 주고 정답은 낸 뒤에만 준다. */
  @GetMapping("/{sheet}")
  public ResponseEntity<Map<String, Object>> sheet(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String sheet) {
    var me = codi.consentedMe(p);
    var items = found(sheet);
    boolean check = sheet.startsWith(StudySheets.CHECK);
    var today = marks(me.businessId(), me.student().getStudentId()).stream().filter(m -> m.sheet().equals(sheet) && m.on().equals(today())).toList();
    var out = new LinkedHashMap<String, Object>();
    out.put("sheet", sheet);
    out.put("subject", items.getFirst().subject());
    if (check) out.put("minutes", sheets.minutes(items.getFirst().subject()));
    out.put("items", items.stream().map(i -> {
      var row = new LinkedHashMap<String, Object>();
      row.put("no", i.no(sheet));
      if (check) {
        row.put("html", i.html());
        row.put("choices", i.choices());
      } else {
        row.put("tag", i.tag());
        today.stream().filter(m -> m.itemId().equals(i.id())).findFirst().ifPresent(m -> row.put("result", m.result()));
      }
      return row;
    }).toList());
    return privateJson(out);
  }

  @PostMapping("/{sheet}")
  @Transactional
  public ResponseEntity<Map<String, Object>> mark(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String sheet, @RequestBody MarkForm form) {
    var me = codi.consentedMe(p);
    long business = me.businessId(), student = me.student().getStudentId();
    var items = found(sheet);
    boolean check = sheet.startsWith(StudySheets.CHECK);
    var results = check ? answered(sheet, items, form) : marked(sheet, items, form);
    boolean again = marks(business, student).stream().anyMatch(m -> m.sheet().equals(sheet));
    var now = LocalDateTime.now(clock.withZone(ZoneOffset.UTC));
    var today = today();
    // 확인 시험은 그날 처음 낸 답만 남는다(풀이를 본 뒤 다시 내도 바뀌지 않음). 종이 채점은 그날 안에 고칠 수 있다.
    String sql = (check ? "INSERT IGNORE" : "INSERT") + " INTO student_sheet_marks (business_id, student_id, sheet, item_id, subject, tag, result, marked_on, marked_at) VALUES (?,?,?,?,?,?,?,?,?)"
        + (check ? "" : " ON DUPLICATE KEY UPDATE result=VALUES(result), tag=VALUES(tag), marked_at=VALUES(marked_at)");
    jdbc.batchUpdate(sql, items.stream().map(i -> new Object[] {business, student, sheet, i.id(), i.subject(), i.tag(), results.get(i.id()), today, now}).toList());

    var all = marks(business, student);
    int right = (int) results.values().stream().filter(RIGHT::equals).count();
    var out = new LinkedHashMap<String, Object>(summary(all, me.student().getGrade()));
    out.put("right", right);
    out.put("total", items.size());
    var tags = items.stream().filter(i -> WRONG.equals(results.get(i.id()))).map(Item::tag).distinct().toList();
    String subject = items.getFirst().subject();
    out.put("wrongTags", tags.stream().map(t -> skill(subject, t, all)).toList());
    if (check) {
      var grades = sheets.grades(subject, items.size());
      // 답을 본 뒤 다시 푼 것으로는 등급을 말하지 않는다.
      if (!grades.isEmpty() && !again) out.put("grade", grades.get(right));
      out.put("items", items.stream().map(i -> Map.of("no", i.no(sheet), "tag", i.tag(), "result", results.get(i.id()),
          "answer", StudySheets.CHOICES.indexOf(i.answer()) + 1, "solution", i.solution())).toList());
    }
    return privateJson(out);
  }

  private static Map<String, String> answered(String sheet, List<Item> items, MarkForm form) {
    if (form == null || form.answers() == null) throw new IllegalArgumentException("답을 골라 줘.");
    var out = new LinkedHashMap<String, String>();
    for (var i : items) {
      Integer a = form.answers().get(i.no(sheet));
      if (a != null && (a < 1 || a > 5)) throw new IllegalArgumentException("답을 다시 골라 줘.");
      out.put(i.id(), a == null ? BLANK : a == StudySheets.CHOICES.indexOf(i.answer()) + 1 ? RIGHT : WRONG);
    }
    return out;
  }

  private static Map<String, String> marked(String sheet, List<Item> items, MarkForm form) {
    Set<String> wrong = new HashSet<>(form == null || form.wrong() == null ? List.of() : form.wrong());
    Set<String> blank = new HashSet<>(form == null || form.blank() == null ? List.of() : form.blank());
    var known = items.stream().map(i -> i.no(sheet)).toList();
    if (!known.containsAll(wrong) || !known.containsAll(blank) || wrong.stream().anyMatch(blank::contains)) throw new IllegalArgumentException("번호를 다시 골라 줘.");
    var out = new LinkedHashMap<String, String>();
    for (var i : items) out.put(i.id(), wrong.contains(i.no(sheet)) ? WRONG : blank.contains(i.no(sheet)) ? BLANK : RIGHT);
    return out;
  }

  Map<String, Object> summary(List<Mark> all, int grade) {
    var checks = new ArrayList<Map<String, Object>>();
    var grades = new LinkedHashMap<String, Object>();
    for (String sheet : sheets.checks(grade)) {
      var items = sheets.items(sheet);
      String subject = items.getFirst().subject();
      var row = new LinkedHashMap<String, Object>();
      row.put("sheet", sheet);
      row.put("subject", subject);
      row.put("count", items.size());
      row.put("minutes", sheets.minutes(subject));
      // 처음 본 날 결과로 등급을 정한다. 답을 본 뒤 다시 푼 것은 익힘에만 들어간다.
      all.stream().filter(m -> m.sheet().equals(sheet)).map(Mark::on).min(Comparator.naturalOrder()).ifPresent(first -> {
        int right = (int) all.stream().filter(m -> m.sheet().equals(sheet) && m.on().equals(first) && RIGHT.equals(m.result())).count();
        row.put("right", right);
        row.put("on", first.toString());
        var table = sheets.grades(subject, items.size());
        if (table.isEmpty()) return;
        row.put("grade", table.get(right));
        // 뒤에 있는 회차가 새 시험이라 그 과목의 등급을 덮는다.
        grades.put(subject, Map.of("right", right, "on", first.toString(), "table", table));
      });
      checks.add(row);
    }
    var skills = all.stream().filter(m -> WRONG.equals(m.result())).map(m -> List.of(m.subject(), m.tag())).distinct()
        .map(k -> skill(k.get(0), k.get(1), all)).filter(s -> !"높음".equals(s.get("level")))
        .sorted(Comparator.comparing((Map<String, Object> s) -> (Long) s.get("wrong")).reversed()).limit(MAX_SKILLS).toList();
    return Map.of("checks", checks, "grades", grades, "skills", skills);
  }

  /** 한 유형의 기록: 본 문항, 틀린 문항, 익힘(세 문항 미만이면 null), 먼저 할 유형(자기 자신이면 null). */
  Map<String, Object> skill(String subject, String tag, List<Mark> all) {
    var mine = of(subject, tag, all);
    var row = new LinkedHashMap<String, Object>();
    row.put("subject", subject);
    row.put("tag", tag);
    row.put("seen", mine.size());
    row.put("wrong", mine.stream().filter(m -> WRONG.equals(m.result())).count());
    row.put("level", level(subject, tag, all));
    String first = first(subject, tag, all, new HashSet<>());
    row.put("first", first.equals(tag) ? null : first);
    return row;
  }

  /** 못 푼 문항은 몰라서인지 시간이 없어서인지 알 수 없어 익힘에 넣지 않는다. */
  private static List<Mark> of(String subject, String tag, List<Mark> all) {
    return all.stream().filter(m -> m.subject().equals(subject) && m.tag().equals(tag) && !BLANK.equals(m.result())).toList();
  }

  private static String level(String subject, String tag, List<Mark> all) {
    return MirrorMath.level(MirrorMath.mastery(of(subject, tag, all).stream().map(m -> RIGHT.equals(m.result())).toList()));
  }

  /** 앞 단계를 거슬러 올라가 익힘이 낮거나, 틀린 적이 있고 아직 기록이 모자란 가장 앞 유형. 없으면 자기 자신. */
  String first(String subject, String tag, List<Mark> all, Set<String> passed) {
    if (!passed.add(tag)) return tag;
    for (String b : sheets.before(subject, tag)) {
      String level = level(subject, b, all), deeper = first(subject, b, all, passed);
      if (!deeper.equals(b)) return deeper;
      if ("낮음".equals(level) || level == null && of(subject, b, all).stream().anyMatch(m -> WRONG.equals(m.result()))) return b;
    }
    return tag;
  }

  private List<Mark> marks(long business, long student) {
    return jdbc.query("SELECT sheet, item_id, subject, tag, result, marked_on FROM student_sheet_marks WHERE business_id=? AND student_id=? ORDER BY marked_on, mark_id",
        (rs, i) -> new Mark(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getObject(6, LocalDate.class)), business, student);
  }

  private List<Item> found(String sheet) {
    var items = sheets.items(sheet);
    if (items.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "채점표가 아직 없는 쪽이야.");
    return items;
  }

  private LocalDate today() { return LocalDate.now(clock.withZone(KstTime.ZONE)); }

  private static ResponseEntity<Map<String, Object>> privateJson(Map<String, Object> body) {
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(body);
  }
}
