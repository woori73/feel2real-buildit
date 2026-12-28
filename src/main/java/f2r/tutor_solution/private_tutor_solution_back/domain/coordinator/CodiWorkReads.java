package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyAttendanceEvent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyAttendanceEventRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Read-only bindings for the work chat. Only projected fields enter the conversation history. */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CodiWorkReads {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("M월 d일(EEEE)", Locale.KOREAN);
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
  private final EasyTutorAccessService access;
  private final CoordStudentIdentity identities;
  private final EasyAttendanceEventRepository events;
  private final CoordRecordActions records;
  private final CoordStudentActions classes;
  private final CoordIdentityRepository roster;
  private final DailyAttendance daily;

  public String maskAttachmentText(AuthenticatedPrincipal owner, String text) {
    return providerPrivacy(owner).apply(text);
  }

  public java.util.function.UnaryOperator<String> providerPrivacy(AuthenticatedPrincipal owner) {
    var names = access.allowedBusinesses(owner).stream()
        .flatMap(business -> roster.linkedNames(business.businessId()).stream())
        .filter(name -> name != null && !name.isBlank())
        .distinct().sorted(Comparator.comparingInt(String::length).reversed()).toList();
    return text -> {
      String clean = McpRedaction.text(text);
      for (String name : names) {
        String alias = CoordinatorService.maskName(name);
        clean = clean.replace(name, alias);
        if (name.length() > 1)
          clean = clean.replace(String.join(" ", name.split("")), alias);
      }
      return clean;
    };
  }

  public record Result(Map<String, Object> data, String answer) {}

  public Result read(AuthenticatedPrincipal owner, long business, String tool, Long student, String ref, Map<String, Object> args) {
    if (owner.codiAcademyId() == null) throw new AccessDeniedException("학원 연결을 확인해 주세요.");
    access.requireAllowedBusiness(owner, business);
    var selected = student == null ? null : identities.requireCurrentSelection(business, student, ref, true);
    if ("f2r_attendance_check".equals(tool)) return attendance(business, selected, args, LocalDate.now(KstTime.ZONE));
    var names = roster.linkedNames(business).stream().filter(n -> n != null && !n.isBlank())
        .sorted(Comparator.comparingInt(String::length).reversed()).toList();
    Map<String, Object> data = new LinkedHashMap<>();
    switch (tool) {
      case "f2r_student_book" -> {
        if (selected == null) throw new IllegalArgumentException("먼저 학생을 선택해 주세요.");
        var book = records.book(business, student);
        data.put("displayName", selected.displayName());
        rows(data, book, "lessons", names, 5, "lessonDate", "lessonRange", "homeworkCheckLabel", "nextHomework");
        rows(data, book, "gradings", names, 5, "gradedOn", "subjectArea", "correctCount", "totalCount", "status");
        rows(data, book, "wrongTopics", names, 5, "topic", "count");
        if (book.get("weakness") != null) data.put("weakness", fields(book.get("weakness"), names, "summary"));
        if (book.get("learningRecord") != null) data.put("learningRecord", masked(book.get("learningRecord"), names));
        if (book.get("reviewPath") != null) data.put("latestReviewPath", book.get("reviewPath"));
      }
      case "f2r_grading_pending" -> rows(data, records.pending(business, student), "pending", names, 50,
          "displayName", "gradedOn", "subjectArea", "material");
      case "f2r_class_list" -> {
        Long classId = args.containsKey("classId") ? positiveId(args.get("classId")) : null;
        var list = classes.classes(business, classId, false);
        if (classId == null) rows(data, list, "classes", names, 100, "classId", "name", "memberCount");
        else rows(data, list, "members", names, 100, "studentId", "displayName", "grade", "gradeLabel", "assignedOn");
      }
      default -> throw new IllegalArgumentException("지원하지 않는 조회입니다.");
    }
    return new Result(data, null);
  }

  /** Resolve the same class-list members used by the read tool to current, scoped student references. */
  public List<CoordStudentIdentity.Candidate> classRoster(AuthenticatedPrincipal owner, long business, String className) {
    if (owner.codiAcademyId() == null) throw new AccessDeniedException("학원 연결을 확인해 주세요.");
    access.requireAllowedBusiness(owner, business);
    List<?> available = (List<?>) classes.classes(business, null, false).get("classes");
    var matches = available.stream().map(Map.class::cast).filter(row -> className.equals(row.get("name"))).toList();
    if (matches.size() != 1) throw new IllegalArgumentException("반 이름을 확인해 주세요. 아직 기록하지 않았습니다.");
    long classId = positiveId(matches.getFirst().get("classId"));
    List<?> members = (List<?>) classes.classes(business, classId, false).get("members");
    if (members.size() > CodiBatchAttendance.LIMIT) throw new IllegalArgumentException("한 번에 30명까지 출결을 요청해 주세요.");
    return members.stream().map(row -> identities.requireLinkedStudent(business,
        positiveId(((Map<?, ?>) row).get("studentId")))).toList();
  }

  private static long positiveId(Object value) {
    if (value instanceof Number n && n.longValue() > 0 && n.longValue() == n.doubleValue()) return n.longValue();
    throw new IllegalArgumentException("반을 다시 선택해 주세요.");
  }

  private static void rows(Map<String, Object> data, Map<String, Object> source, String key, List<String> names,
      int limit, String... keys) {
    List<?> list = (List<?>) source.get(key);
    data.put(key + "Total", list.size());
    data.put(key, list.stream().limit(limit).map(row -> fields(row, names, keys)).toList());
  }

  /** 학습 기록(시험 제목·유형 태그·선생님 메모): 학생 실명이 섞였으면 가린 이름으로 바꾼다. */
  static Object masked(Object value, List<String> names) {
    String text = JSON.writeValueAsString(value);
    for (String name : names) text = text.replace(name, CoordinatorService.maskName(name));
    return JSON.readValue(text, Object.class);
  }

  private static Map<String, Object> fields(Object row, List<String> names, String... keys) {
    var json = JSON.valueToTree(row);
    Map<String, Object> out = new LinkedHashMap<>();
    for (String key : keys) {
      var value = json.path(key);
      if (value.isNumber()) out.put(key, value.numberValue());
      else if (value.isString()) {
        String text = value.asString();
        for (String name : names) text = text.replace(name, CoordinatorService.maskName(name));
        text = McpRedaction.text(text);
        out.put(key, text.length() <= 200 ? text : text.substring(0, 200) + "…");
      }
    }
    return out;
  }

  Result attendance(long business, CoordStudentIdentity.Candidate selected, Map<String, Object> args, LocalDate today) {
    String period = Objects.toString(args.get("period"), "");
    if (selected == null && !"TODAY".equals(period)) throw new IllegalArgumentException("학생을 먼저 찾아 주세요.");
    if ("LAST_CHECK_IN".equals(period)) {
      var last = events.findFirstByBusiness_BusinessIdAndStudent_StudentIdAndEventTypeAndSupersededFalseOrderByOccurredAtDesc(
          business, selected.studentId(), EasyAttendanceEvent.Type.CHECK_IN);
      String answer = selected.displayName() + " 학생의 " + last.map(e -> "마지막 출석은 " + DAY.format(e.getOccurredOn()) + "입니다.")
          .orElse("출석 기록이 없습니다.");
      return new Result(Map.of("answer", answer), answer);
    }
    LocalDate from = today, to = today;
    switch (period) {
      case "TODAY" -> { }
      case "THIS_WEEK" -> from = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
      case "RANGE" -> {
        try {
          from = LocalDate.parse(Objects.toString(args.get("from"), ""));
          to = LocalDate.parse(Objects.toString(args.get("to"), ""));
        } catch (DateTimeParseException e) { throw new IllegalArgumentException("조회 날짜를 확인해 주세요."); }
        if (to.isBefore(from) || to.toEpochDay() - from.toEpochDay() > 365) throw new IllegalArgumentException("조회 기간을 확인해 주세요.");
      }
      default -> throw new IllegalArgumentException("조회 기간을 확인해 주세요.");
    }
    var type = args.containsKey("eventType") ? EasyAttendanceEvent.Type.valueOf(String.valueOf(args.get("eventType"))) : null;
    if (selected == null && type == null) {
      // 오늘 학원 전체: 기록된 사람만이 아니라 오늘 올 학생 전원(현황판과 같은 요일 근거)과 그 상태를 준다.
      Map<String, Object> sheet = JSON.convertValue(daily.read(business, today, null), new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
      return new Result(sheet, null);
    }
    var history = selected == null ? events.findByBusiness_BusinessIdAndOccurredOnAndSupersededFalseOrderByOccurredAtDesc(business, today)
        : events.findByBusiness_BusinessIdAndStudent_StudentIdAndOccurredOnBetweenAndSupersededFalseOrderByOccurredAtDesc(
            business, selected.studentId(), from, to);
    var matches = history.stream().filter(e -> type == null || type == e.getEventType()).toList();
    var rows = matches.stream().limit(100).map(e -> Map.of("displayName", CoordinatorService.maskName(e.getStudent().getName()),
        "date", e.getOccurredOn().toString(), "time", e.getOccurredAt().toLocalTime().format(TIME),
        "label", e.getEventType().label())).toList();
    return new Result(Map.of("from", from.toString(), "to", to.toString(), "total", matches.size(), "events", rows), null);
  }
}
