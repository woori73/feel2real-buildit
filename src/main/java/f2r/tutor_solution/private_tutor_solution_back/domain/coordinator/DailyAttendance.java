package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import com.fasterxml.jackson.annotation.JsonInclude;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService.StudentOverviewRow;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A day sheet has two independent sources: expected lessons and attendance actually recorded.
 *
 * <p>Expected students come from the same weekday rule as the admin dashboard and student search
 * ({@link EasyAttendanceService#studentOverview(Long, LocalDate)}): a manual weekday override wins;
 * otherwise a class meeting that day or the student's recent check-in weekdays both make the student
 * expected, so a regular who stopped coming still shows up as unrecorded.
 */
@Service
public class DailyAttendance {
  private final JdbcTemplate db;
  private final CoordIdentityRepository identities;
  private final EasyAttendanceService overview;

  public DailyAttendance(
      JdbcTemplate db, CoordIdentityRepository identities, EasyAttendanceService overview) {
    this.db = db;
    this.identities = identities;
    this.overview = overview;
  }

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Student(String displayName, String status, String time) {}

  public record Group(
      String className,
      long present,
      long absent,
      long late,
      long unrecorded,
      List<Student> students) {}

  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Sheet(String date, List<Student> students, List<Group> groups, String notice) {}

  /**
   * One class seat (or a class-less row when group is null). studentDays are the student's own
   * weekdays from the shared rule; manual means the owner fixed them and class days are ignored.
   */
  record Lesson(
      long student, String name, Long group, String studentDays, String classDays, boolean manual) {
    boolean classMeets(String weekday) {
      return !manual && has(classDays, weekday);
    }

    boolean studentComes(String weekday) {
      return has(studentDays, weekday);
    }

    private static boolean has(String days, String weekday) {
      return days != null && Arrays.asList(days.split(",")).contains(weekday);
    }
  }

  record Event(long student, String name, Long group, String type, LocalTime at) {}

  record Seat(Long group, long student) {}

  record ClassSeat(long student, String name, long group, String classDays) {}

  /**
   * Joins class seats with each student's weekdays from the shared rule. Students without a class
   * get one class-less row; the overview only gives them weekdays from this business's own data.
   */
  static List<Lesson> lessons(List<ClassSeat> seats, List<StudentOverviewRow> students) {
    Map<Long, StudentOverviewRow> byId = new HashMap<>();
    for (StudentOverviewRow row : students) byId.put(row.studentId(), row);
    var out = new ArrayList<Lesson>();
    Set<Long> seated = new HashSet<>();
    for (ClassSeat seat : seats) {
      seated.add(seat.student());
      var row = byId.get(seat.student());
      out.add(new Lesson(seat.student(), seat.name(), seat.group(), ownDays(row), seat.classDays(),
          row != null && "MANUAL".equals(row.weekdaySource())));
    }
    for (StudentOverviewRow row : students) {
      String days = ownDays(row);
      if (seated.contains(row.studentId()) || days == null) continue;
      out.add(new Lesson(row.studentId(), row.name(), null, days, null,
          "MANUAL".equals(row.weekdaySource())));
    }
    return out;
  }

  /** CLASS-sourced weekdays are already the seat's class days; only own weekdays are kept here. */
  private static String ownDays(StudentOverviewRow row) {
    if (row == null || row.weekdays() == null || row.weekdays().isEmpty()) return null;
    if (!"MANUAL".equals(row.weekdaySource()) && !"ATTENDANCE".equals(row.weekdaySource())) return null;
    return String.join(",", row.weekdays());
  }

  @Transactional(readOnly = true)
  public Sheet read(long business, LocalDate date, Long filter) {
    Map<Long, String> classes = new LinkedHashMap<>();
    db.query(
        """
        SELECT c.class_id,c.name FROM easy_classes c WHERE c.business_id=?
          AND (c.status='ACTIVE' OR (c.status='ENDED' AND DATE(c.ended_at)>=?)) AND (
          (DATE(c.created_at)<=? AND (c.ended_at IS NULL OR DATE(c.ended_at)>=?))
          OR EXISTS (SELECT 1 FROM easy_class_members m WHERE m.class_id=c.class_id
              AND m.assigned_on<=? AND (m.released_on IS NULL OR m.released_on>?))
          OR EXISTS (SELECT 1 FROM easy_attendance_events e WHERE e.business_id=c.business_id
              AND e.class_id=c.class_id AND e.occurred_on=? AND e.superseded=FALSE))
          ORDER BY c.name,c.class_id
        """,
        rs -> {
          classes.put(rs.getLong(1), rs.getString(2));
        },
        business,
        date,
        date,
        date,
        date,
        date,
        date);
    if (filter != null) {
      if (classes.isEmpty()) return new Sheet(date.toString(), List.of(), null, "반이 없는 학원입니다");
      if (!classes.containsKey(filter)) throw new AccessDeniedException("이 학원의 반만 조회할 수 있습니다.");
    }
    // Class seats are tenant scoped. Never start with the shared easy_students master.
    var seats =
        db.query(
            """
SELECT DISTINCT m.student_id,s.name,c.class_id,c.weekdays FROM easy_class_members m
JOIN easy_classes c ON c.class_id=m.class_id JOIN easy_students s ON s.student_id=m.student_id
WHERE c.business_id=? AND m.assigned_on<=? AND (m.released_on IS NULL OR m.released_on>?)
AND (c.status='ACTIVE' OR (c.status='ENDED' AND DATE(c.ended_at)>=?))
AND s.status='ENROLLED' AND (s.enrolled_on IS NULL OR s.enrolled_on<=?)
ORDER BY s.name,m.student_id,c.class_id
""",
            (rs, i) ->
                new ClassSeat(rs.getLong(1), rs.getString(2), rs.getLong(3), rs.getString(4)),
            business,
            date,
            date,
            date,
            date);
    var lessons = lessons(seats, overview.studentOverview(business, date));
    var events =
        db.query(
            """
SELECT e.student_id,s.name,e.class_id,e.event_type,e.occurred_at
FROM easy_attendance_events e JOIN easy_students s ON s.student_id=e.student_id
WHERE e.business_id=? AND e.occurred_on=? AND e.superseded=FALSE ORDER BY e.occurred_at,e.event_id
""",
            (rs, i) ->
                new Event(
                    rs.getLong(1),
                    rs.getString(2),
                    rs.getObject(3, Long.class),
                    rs.getString(4),
                    rs.getTimestamp(5).toLocalDateTime().toLocalTime()),
            business,
            date);
    if (!classes.isEmpty()) {
      var names = identities.linkedNames(business);
      classes.replaceAll((id, name) -> classLabel(name, names));
    }
    return assemble(date, filter, classes, lessons, events);
  }

  private static String classLabel(String label, List<String> names) {
    if (!label.matches("[가-힣a-zA-Z0-9 ○_-]{1,60}") || label.replaceAll("[^0-9]", "").length() >= 7)
      return "수업반";
    for (String name : names)
      if (!name.isBlank()) label = label.replace(name, CoordinatorService.maskName(name));
    return label;
  }

  static Sheet assemble(
      LocalDate date,
      Long filter,
      Map<Long, String> classes,
      List<Lesson> lessons,
      List<Event> events) {
    String weekday = date.getDayOfWeek().name().substring(0, 3);
    Map<Long, List<Long>> memberships = new HashMap<>();
    Map<Long, List<Long>> plannedGroups = new HashMap<>();
    Map<Seat, Student> students = new LinkedHashMap<>();
    Set<Long> classToday = new HashSet<>();
    for (Lesson lesson : lessons) if (lesson.classMeets(weekday)) classToday.add(lesson.student());
    for (Lesson lesson : lessons) {
      if (lesson.group() != null)
        memberships
            .computeIfAbsent(lesson.student(), unused -> new ArrayList<>())
            .add(lesson.group());
      // A class meeting today seats the student there. Own weekdays (manual or recent check-ins)
      // seat the student in every class they belong to, or class-less when they have none.
      boolean expected =
          lesson.manual()
              ? lesson.studentComes(weekday)
              : lesson.classMeets(weekday)
                  || (lesson.studentComes(weekday) && !classToday.contains(lesson.student()));
      if (!expected) continue;
      if (lesson.group() != null)
        plannedGroups
            .computeIfAbsent(lesson.student(), unused -> new ArrayList<>())
            .add(lesson.group());
      if (filter == null || filter.equals(lesson.group()))
        students.put(
            new Seat(lesson.group(), lesson.student()),
            new Student(CoordinatorService.maskName(lesson.name()), "미기록", null));
    }
    boolean scheduled = !students.isEmpty();
    for (Event event : events) {
      String status =
          switch (event.type()) {
            case "LATE" -> "지각";
            case "ABSENT" -> "결석";
            case "CHECK_IN", "CHECK_OUT", "EARLY_LEAVE" -> "등원";
            default -> throw new IllegalArgumentException("알 수 없는 출결 구분");
          };
      for (Long group : eventGroups(event, memberships, plannedGroups)) {
        if (filter != null && !filter.equals(group)) continue;
        var seat = new Seat(group != null && classes.containsKey(group) ? group : null, event.student());
        // A departure alone establishes attendance. It never replaces the arrival time or erases
        // lateness.
        Student prior = students.get(seat);
        if (("CHECK_OUT".equals(event.type()) || "EARLY_LEAVE".equals(event.type()))
            && prior != null
            && ("등원".equals(prior.status()) || "지각".equals(prior.status()))) continue;
        students.put(
            seat,
            new Student(
                CoordinatorService.maskName(event.name()),
                status,
                event.at().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))));
      }
    }
    String notice = scheduled ? null : "오늘 예정된 학생 정보 없음";
    if (classes.isEmpty())
      return new Sheet(date.toString(), List.copyOf(students.values()), null, notice);
    Map<Long, List<Student>> groups = new LinkedHashMap<>();
    students.forEach(
        (seat, student) ->
            groups.computeIfAbsent(seat.group(), unused -> new ArrayList<>()).add(student));
    var result = new ArrayList<Group>();
    classes.forEach(
        (id, name) -> {
          if (groups.containsKey(id)) result.add(group(name, groups.get(id)));
        });
    if (groups.containsKey(null)) result.add(group("반 없음", groups.get(null)));
    return new Sheet(date.toString(), null, List.copyOf(result), notice);
  }

  private static List<Long> eventGroups(
      Event event, Map<Long, List<Long>> memberships, Map<Long, List<Long>> plannedGroups) {
    if (event.group() != null) return List.of(event.group());
    var planned = plannedGroups.getOrDefault(event.student(), List.of());
    if (planned.size() == 1 || (!planned.isEmpty() && !"ABSENT".equals(event.type())))
      return planned;
    var assigned = memberships.getOrDefault(event.student(), List.of());
    return assigned.size() == 1 ? assigned : Collections.singletonList(null);
  }

  private static Group group(String name, List<Student> students) {
    long late = students.stream().filter(s -> s.status().equals("지각")).count();
    long present = late + students.stream().filter(s -> s.status().equals("등원")).count();
    long absent = students.stream().filter(s -> s.status().equals("결석")).count();
    return new Group(
        name, present, absent, late, students.size() - present - absent, List.copyOf(students));
  }
}
