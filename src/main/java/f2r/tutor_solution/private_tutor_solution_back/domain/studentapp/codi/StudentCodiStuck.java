package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTaxCalendar;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentLearningRecord;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 막힌 문제를 다음 수업으로(원장 승인 2026-12-29 「오늘 할 일 하나」): 학생이 「다음 수업에 물어보기」를 누른 문제와 시험에서 빈칸으로 둔 문제를
 * 선생님 화면의 「다음 수업 준비」에 모은다. 누르지 않은 코디 대화는 선생님께 보이지 않는다. AI를 부르지 않는다.
 */
@RestController
@RequestMapping("/api/naesintest/app/codi/messages/stuck")
public class StudentCodiStuck {
  static final String STUCK = "STUCK";
  static final String LEAD = "다음 수업에 물어볼래요: ";
  static final int MAX_TEXT = 300;
  /** 시험에서 비워 둔 문제를 보여 주는 날수. */
  static final int BLANK_DAYS = 7;
  private static final int MAX_EXAMS = 3;

  private final StudentCodiService codi;
  private final StudentCodiMessageRepository repository;
  private final StudentCodiMessages messages;
  private final StudentLearningRecord records;
  private final EasyAttendanceService attendance;
  private final EasyTaxCalendar calendar;
  private final Clock clock;

  @Autowired
  public StudentCodiStuck(StudentCodiService codi, StudentCodiMessageRepository repository, StudentCodiMessages messages,
      StudentLearningRecord records, EasyAttendanceService attendance, EasyTaxCalendar calendar) {
    this(codi, repository, messages, records, attendance, calendar, Clock.system(KstTime.ZONE));
  }

  StudentCodiStuck(StudentCodiService codi, StudentCodiMessageRepository repository, StudentCodiMessages messages,
      StudentLearningRecord records, EasyAttendanceService attendance, EasyTaxCalendar calendar, Clock clock) {
    this.codi = codi;
    this.repository = repository;
    this.messages = messages;
    this.records = records;
    this.attendance = attendance;
    this.calendar = calendar;
    this.clock = clock;
  }

  public record Stuck(String text) {}

  /** 다음 수업에 물어보기. 같은 문제를 다시 눌러도 하나다. */
  @PostMapping
  @Transactional
  public Map<String, Object> ask(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody Stuck stuck) {
    var me = StudentCodiService.academyOnly(codi.consentedMe(p));
    String text = stuck == null || stuck.text() == null ? "" : stuck.text().strip().replaceAll("\\s+", " ");
    if (text.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "어떤 문제인지 알 수 없어. 다시 눌러 줘.");
    String body = LEAD + (text.length() <= MAX_TEXT ? text : text.substring(0, MAX_TEXT - 1) + "…");
    Long businessId = me.businessId(), studentId = me.code().getStudentId();
    if (open(businessId, studentId).stream().noneMatch(m -> body.equals(m.getBody()))) {
      messages.write(businessId, studentId, false, body).about(STUCK, null);
    }
    return Map.of("saved", true);
  }

  /** 선생님이 수업에서 봤다. 「다음 수업 준비」에서 빠지고 글은 남는다. */
  @Transactional
  void seen(Long businessId, Long studentId, Long messageId) {
    repository.findByMessageIdAndBusinessIdAndStudentId(messageId, businessId, studentId).filter(m -> STUCK.equals(m.getTaskKind()))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "막힌 문제를 찾을 수 없습니다.")).checked("DONE");
  }

  /** 다음 수업 준비: 다음 수업 날, 막힌 문제, 비워 둔 문제, 아직 안 낸 시험. */
  @Transactional(readOnly = true)
  Map<String, Object> prep(Long businessId, Long studentId) {
    var record = records.build(businessId, studentId, false);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("nextClass", nextClass(businessId, studentId));
    out.put("stuck", open(businessId, studentId).stream()
        .map(m -> Map.of("id", m.getMessageId(), "text", m.getBody().substring(m.getBody().startsWith(LEAD) ? LEAD.length() : 0))).toList());
    out.put("blanks", blanks(rows(record, "attempts")));
    out.put("exams", unfinished(rows(record, "assignedUnfinished")));
    return out;
  }

  private List<StudentCodiMessage> open(Long businessId, Long studentId) {
    return repository.findTop20ByBusinessIdAndStudentIdAndTaskKindAndTaskResultIsNullOrderByMessageIdAsc(businessId, studentId, STUCK);
  }

  private List<Map<String, Object>> blanks(List<Map<String, Object>> attempts) {
    String since = LocalDateTime.now(clock).minusDays(BLANK_DAYS).withNano(0).toString();
    List<Map<String, Object>> out = new ArrayList<>();
    for (var a : attempts) {
      if (since.compareTo(String.valueOf(a.get("submittedAt"))) > 0) continue;
      var nos = rows(a, "wrongItems").stream().filter(w -> StudentLearningRecord.UNANSWERED.equals(w.get("outcome")))
          .map(w -> String.valueOf(w.get("no"))).toList();
      if (!nos.isEmpty()) out.add(Map.of("title", String.valueOf(a.get("title")), "nos", nos));
    }
    return out;
  }

  /** 지금 풀 수 있는 것만. 푸는 중인 시험, 마감이 가까운 시험 순. */
  private List<Map<String, Object>> unfinished(List<Map<String, Object>> exams) {
    String now = LocalDateTime.now(clock).withNano(0).toString();
    return exams.stream()
        .filter(e -> e.get("opensAt") == null || now.compareTo(e.get("opensAt").toString()) >= 0)
        .filter(e -> e.get("closesAt") == null || now.compareTo(e.get("closesAt").toString()) < 0)
        .sorted(java.util.Comparator.comparing((Map<String, Object> e) -> !"IN_PROGRESS".equals(e.get("status")))
            .thenComparing(e -> e.get("closesAt") == null ? "9" : e.get("closesAt").toString()))
        .limit(MAX_EXAMS).map(e -> {
          Map<String, Object> row = new LinkedHashMap<>();
          for (String key : List.of("title", "status", "answered", "total", "closesAt")) row.put(key, e.get(key));
          return row;
        }).toList();
  }

  /** 오늘부터 두 주 안에서 이 학생이 오는 첫날. 공휴일은 건너뛰고, 요일을 모르면 null. */
  private String nextClass(Long businessId, Long studentId) {
    LocalDate today = LocalDate.now(clock);
    var weekdays = attendance.studentOverview(businessId, today).stream().filter(r -> r.studentId().equals(studentId)).findFirst()
        .map(EasyAttendanceService.StudentOverviewRow::weekdays).orElse(null);
    if (weekdays == null || weekdays.isEmpty()) return null;
    return Stream.iterate(today, d -> d.plusDays(1)).limit(14)
        .filter(d -> weekdays.contains(d.getDayOfWeek().name().substring(0, 3)) && !calendar.isHoliday(d))
        .findFirst().map(LocalDate::toString).orElse(null);
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> rows(Map<String, Object> from, String key) {
    return (List<Map<String, Object>>) from.getOrDefault(key, List.of());
  }
}
