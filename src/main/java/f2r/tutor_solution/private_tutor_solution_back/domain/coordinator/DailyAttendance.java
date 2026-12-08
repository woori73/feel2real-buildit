package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** A day sheet has two independent sources: expected lessons and attendance actually recorded. */
@Service
public class DailyAttendance {
  private final JdbcTemplate db;
  private final CoordIdentityRepository identities;

  public DailyAttendance(JdbcTemplate db, CoordIdentityRepository identities) {
    this.db = db;
    this.identities = identities;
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

  record Lesson(long student, String name, Long group, String personalDays, String classDays) {
    boolean expected(String weekday) {
      String days = personalDays != null ? personalDays : classDays;
      return days != null && Arrays.asList(days.split(",")).contains(weekday);
    }
  }

  record Event(long student, String name, Long group, String type, LocalTime at) {}

  record Seat(Long group, long student) {}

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
    // Both sides of the union are tenant scoped. Never start with the shared easy_students master.
    var lessons =
        db.query(
            """
WITH members AS (
  SELECT DISTINCT m.student_id,c.class_id,c.weekdays FROM easy_class_members m
  JOIN easy_classes c ON c.class_id=m.class_id WHERE c.business_id=? AND m.assigned_on<=?
  AND (m.released_on IS NULL OR m.released_on>?) AND (c.status='ACTIVE' OR (c.status='ENDED' AND DATE(c.ended_at)>=?))
), personal AS (SELECT student_id,weekdays FROM easy_student_weekday_schedules WHERE business_id=?),
roster AS (SELECT student_id FROM members UNION SELECT student_id FROM personal)
SELECT s.student_id,s.name,m.class_id,p.weekdays,m.weekdays FROM roster r
JOIN easy_students s ON s.student_id=r.student_id LEFT JOIN members m ON m.student_id=r.student_id
LEFT JOIN personal p ON p.student_id=r.student_id
WHERE s.status='ENROLLED' AND (s.enrolled_on IS NULL OR s.enrolled_on<=?) ORDER BY s.name,s.student_id,m.class_id
""",
            (rs, i) ->
                new Lesson(
                    rs.getLong(1),
                    rs.getString(2),
                    rs.getObject(3, Long.class),
                    rs.getString(4),
                    rs.getString(5)),
            business,
            date,
            date,
            date,
            business,
            date);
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
    for (Lesson lesson : lessons) {
      if (lesson.group() != null)
        memberships
            .computeIfAbsent(lesson.student(), unused -> new ArrayList<>())
            .add(lesson.group());
      if (!lesson.expected(weekday)) continue;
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
