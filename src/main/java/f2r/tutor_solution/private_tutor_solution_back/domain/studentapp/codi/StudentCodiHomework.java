package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService.EventView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.GradingView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.LessonForm;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.LessonView;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 숙제 「다 했어요」(원장 지시 2026-12-24): 학생이 한 번 누르면 「선생님과 이야기」에 올라가고, 학원이 확인하면 학생부 숙제 확인으로 남는다.
 * AI를 부르지 않는다.
 */
@RestController
@RequestMapping("/api/naesintest/app/codi/messages/homework")
public class StudentCodiHomework {
  static final String HOMEWORK = "HOMEWORK";
  /** 학생 앱 「하는 중」이 보내는 글 앞부분(student_codi.js와 같다). */
  static final String DOING = "숙제 하는 중이에요: ";
  static final Set<String> RESULTS = Set.of("DONE", "PARTIAL");
  private final StudentCodiService codi;
  private final StudentCodiMessageRepository repository;
  private final StudentCodiMessages messages;
  private final EasyLessonRecordService lessons;
  private final Clock clock;

  @Autowired
  public StudentCodiHomework(StudentCodiService codi, StudentCodiMessageRepository repository, StudentCodiMessages messages,
      EasyLessonRecordService lessons) {
    this(codi, repository, messages, lessons, Clock.system(ZoneId.of("Asia/Seoul")));
  }

  StudentCodiHomework(StudentCodiService codi, StudentCodiMessageRepository repository, StudentCodiMessages messages,
      EasyLessonRecordService lessons, Clock clock) {
    this.codi = codi;
    this.repository = repository;
    this.messages = messages;
    this.lessons = lessons;
    this.clock = clock;
  }

  /** 지금 할 숙제. state: null(아직) · TOLD(알림) · DONE · PARTIAL. 숙제가 없으면 빈 답. */
  @GetMapping
  @Transactional(readOnly = true)
  public ResponseEntity<Map<String, Object>> current(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    var me = StudentCodiService.academyOnly(codi.consentedMe(p));
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store")
        .body(homework(me.businessId(), me.code().getStudentId(), book(me.businessId(), me.code().getStudentId())));
  }

  /** 다 했어요. 같은 숙제를 다시 눌러도 글은 하나다. */
  @PostMapping
  @Transactional
  public Map<String, Object> done(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    var me = StudentCodiService.academyOnly(codi.consentedMe(p));
    Long businessId = me.businessId(), studentId = me.code().getStudentId();
    var book = book(businessId, studentId);
    LessonView given = given(book);
    if (given == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "지금 할 숙제가 없어.");
    if (told(businessId, studentId, given) == null) {
      messages.write(businessId, studentId, false, "숙제 다 했어요: " + given.nextHomework()).about(HOMEWORK, given.lessonRecordId());
    }
    return homework(businessId, studentId, book);
  }

  /** 학원이 확인하면 오늘 학생부에 숙제 확인을 적는다. 이미 확인한 글은 다시 적지 않는다. */
  @Transactional
  void check(Long businessId, Long studentId, Long messageId, String result) {
    if (!RESULTS.contains(result == null ? "" : result)) throw new IllegalArgumentException("숙제 확인은 DONE이나 PARTIAL입니다.");
    var message = repository.findByMessageIdAndBusinessIdAndStudentId(messageId, businessId, studentId)
        .filter(m -> HOMEWORK.equals(m.getTaskKind()))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "숙제 알림을 찾을 수 없습니다."));
    if (message.getTaskResult() != null) return;
    String today = LocalDate.now(clock).toString();
    String note = "학생 앱에서 알림: " + message.getBody().replaceFirst("^숙제 다 했어요: ", "");
    var open = this.<LessonView>list(book(businessId, studentId), "lessons").stream()
        .filter(l -> today.equals(l.lessonDate()) && l.homeworkCheck() == null && !l.lessonRecordId().equals(message.getTaskRefId())
            && !StudentCodiStudyLog.SOURCE.equals(l.source())).findFirst().orElse(null);
    if (open == null) {
      lessons.createLesson(businessId, studentId, new LessonForm(null, today, null, result, note, null, null), "WEB");
    } else {
      lessons.updateLesson(businessId, open.lessonRecordId(), new LessonForm(open.classId(), today, open.lessonRange(), result,
          open.homeworkDoneNote() == null ? note : open.homeworkDoneNote(), open.nextHomework(), open.teacherNote()));
    }
    message.checked(result);
  }

  /** 선생님이 학생을 열면 맨 위에 보이는 것: 숙제, 마지막 공부 정리, 마지막 채점과 틀린 문제, 오늘 출결. */
  @Transactional(readOnly = true)
  Map<String, Object> glance(Long businessId, Long studentId) {
    var book = book(businessId, studentId);
    Map<String, Object> out = new LinkedHashMap<>();
    var given = homework(businessId, studentId, book);
    if (!given.isEmpty() && given.get("state") == null && repository.findTop100ByBusinessIdAndStudentIdOrderByMessageIdDesc(businessId, studentId)
        .stream().anyMatch(m -> !m.isFromAcademy() && (DOING + given.get("text")).equals(m.getBody()))) given.put("state", "DOING");
    out.put("homework", given);
    out.put("study", this.<LessonView>list(book, "lessons").stream()
        .filter(l -> StudentCodiStudyLog.SOURCE.equals(l.source()) && !StudentCodiBriefing.blank(l.lessonRange())).findFirst()
        .map(l -> Map.of("date", l.lessonDate(), "learned", l.lessonRange())).orElse(null));
    out.put("grading", this.<GradingView>list(book, "gradings").stream().filter(g -> "GRADED".equals(g.status())).findFirst()
        .map(StudentCodiRecords::row).orElse(null));
    String today = LocalDate.now(clock).toString();
    out.put("attendance", StudentCodiRecords.attendance(this.<EventView>list(book, "attendance")).stream()
        .filter(a -> today.equals(a.get("date"))).toList());
    return out;
  }

  private Map<String, Object> homework(Long businessId, Long studentId, Map<String, Object> book) {
    LessonView given = given(book);
    if (given == null) return Map.of();
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("text", given.nextHomework());
    out.put("date", given.lessonDate());
    var told = told(businessId, studentId, given);
    out.put("state", told == null ? null : told.getTaskResult() == null ? "TOLD" : told.getTaskResult());
    return out;
  }

  private StudentCodiMessage told(Long businessId, Long studentId, LessonView given) {
    return repository.findFirstByBusinessIdAndStudentIdAndTaskKindAndTaskRefIdOrderByMessageIdDesc(businessId, studentId, HOMEWORK,
        given.lessonRecordId()).orElse(null);
  }

  /** 가장 최근에 낸 숙제(최근 기록이 앞). */
  private LessonView given(Map<String, Object> book) {
    return this.<LessonView>list(book, "lessons").stream().filter(l -> !StudentCodiBriefing.blank(l.nextHomework())).findFirst().orElse(null);
  }

  private Map<String, Object> book(Long businessId, Long studentId) {
    return lessons.studentBook(businessId, studentId);
  }

  @SuppressWarnings("unchecked")
  private <T> List<T> list(Map<String, Object> book, String key) {
    return (List<T>) book.getOrDefault(key, List.of());
  }
}
