package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom.AssistantRoomService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentAppCodeRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInvites;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 원장용 앱(/teacher, 원장 지시 2026-12-24 「실제 일은 Claude 앱, 원장용 앱은 학생 앱 화면 확인과 소통용」). 자기 학원 학생만 보인다.
 * 학생 화면은 실제 학생이 아닌 연습 학생으로 연다.
 */
@RestController
@RequestMapping("/api/tutor/easy/teacher-app")
public class TeacherAppController {
  private final EasyTutorAccessService access;
  private final StudentAppCodeRepository codes;
  private final EasyStudentRepository students;
  private final StudentCodiMessageRepository repository;
  private final StudentCodiMessages messages;
  private final StudentCodiPush push;
  private final StudentInvites invites;
  private final Long previewStudentId;
  private final AssistantRoomService rooms;
  private final long feedbackRoomId;
  private final StudentCodiHomework homework;
  private final AcademyStaff staff;
  private final StudentCodiStuck stuck;

  public TeacherAppController(EasyTutorAccessService access, StudentAppCodeRepository codes, EasyStudentRepository students,
      StudentCodiMessageRepository repository, StudentCodiMessages messages, StudentCodiPush push, StudentInvites invites,
      @Value("${buildit.student-codi.preview-student-id:0}") Long previewStudentId,
      AssistantRoomService rooms, @Value("${buildit.codi-app.feedback-room-id:1}") long feedbackRoomId,
      StudentCodiHomework homework, AcademyStaff staff, StudentCodiStuck stuck) {
    this.access = access;
    this.codes = codes;
    this.students = students;
    this.repository = repository;
    this.messages = messages;
    this.push = push;
    this.invites = invites;
    this.previewStudentId = previewStudentId;
    this.rooms = rooms;
    this.feedbackRoomId = feedbackRoomId;
    this.homework = homework;
    this.staff = staff;
    this.stuck = stuck;
  }

  public record Row(Long businessId, Long studentId, String name, String grade, long unread, boolean waiting, String last, String lastAt) {}

  /** 앱 링크를 받은 재원생. waiting = 안 읽은 글이나 확인할 숙제가 있어 맨 위에 보일 학생. 최근에 이야기한 학생이 위로 온다. */
  @GetMapping("/students")
  public ResponseEntity<Map<String, Object>> list(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    var rows = new ArrayList<Row>();
    boolean preview = false;
    for (var business : staff.places(p, AcademyStaff.Right.TALK)) {
      Long id = business.businessId();
      var studentIds = codes.findByBusinessIdAndStatus(id, StudentAppCode.ACTIVE).stream().map(StudentAppCode::getStudentId).distinct().toList();
      for (EasyStudent s : students.findAllById(studentIds)) {
        if (business.owner() && s.getStudentId().equals(previewStudentId)) preview = true;
        var last = repository.findFirstByBusinessIdAndStudentIdOrderByMessageIdDesc(id, s.getStudentId());
        long unread = repository.countByBusinessIdAndStudentIdAndFromAcademyAndReadAtIsNull(id, s.getStudentId(), false);
        rows.add(new Row(id, s.getStudentId(), s.getName(), StudentCodiAdmissions.gradeLabel(s.getSchool(), s.getGrade() == null ? null : s.getGrade().intValue()),
            unread, unread > 0 || repository.countByBusinessIdAndStudentIdAndTaskKindIsNotNullAndTaskResultIsNull(id, s.getStudentId()) > 0,
            last.map(StudentCodiMessage::getBody).orElse(null), last.map(m -> m.getCreatedAt().toString()).orElse(null)));
      }
    }
    rows.sort(Comparator.comparing(Row::lastAt, Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(Row::name));
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(Map.of("students", rows, "preview", preview));
  }

  @GetMapping("/students/{studentId}/messages")
  public ResponseEntity<List<StudentCodiMessages.View>> thread(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable Long studentId, @RequestParam Long businessId) {
    requireStudent(p, businessId, studentId);
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(messages.thread(businessId, studentId, true));
  }

  /** 글을 저장한 뒤 학생 휴대폰에 알린다. 알림이 안 가도 글은 남는다. */
  @PostMapping("/students/{studentId}/messages")
  public List<StudentCodiMessages.View> send(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long studentId,
      @RequestParam Long businessId, @RequestBody StudentCodiMessages.Send send) {
    requireStudent(p, businessId, studentId);
    messages.write(businessId, studentId, true, send == null ? null : send.body());
    push.tellMessage(businessId, studentId);
    return messages.thread(businessId, studentId, true);
  }

  @DeleteMapping("/students/{studentId}/messages/{id}")
  public List<StudentCodiMessages.View> remove(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long studentId,
      @PathVariable Long id, @RequestParam Long businessId) {
    requireStudent(p, businessId, studentId);
    messages.delete(id, businessId, studentId, true);
    return messages.thread(businessId, studentId, true);
  }

  /** 학생 한 명을 한 화면에: 다음 수업 준비·숙제·공부 정리·틀린 문제·오늘 출결. */
  @GetMapping("/students/{studentId}/glance")
  public ResponseEntity<Map<String, Object>> glance(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @PathVariable Long studentId, @RequestParam Long businessId) {
    requireStudent(p, businessId, studentId);
    var all = new java.util.LinkedHashMap<>(homework.glance(businessId, studentId));
    all.put("prep", stuck.prep(businessId, studentId));
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(glance(p, businessId, all));
  }

  /** 출결 권한을 받지 못한 선생님에게는 오늘 출결을 빼고 준다. */
  private Map<String, Object> glance(AuthenticatedPrincipal p, Long businessId, Map<String, Object> all) {
    if (staff.places(p, AcademyStaff.Right.ATTENDANCE).stream().anyMatch(b -> b.businessId().equals(businessId))) return all;
    var out = new java.util.LinkedHashMap<>(all);
    out.remove("attendance");
    return out;
  }

  public record Check(String result) {}

  /** 학생이 알린 숙제를 확인한다. 학생부 숙제 확인으로 남는다. */
  @PostMapping("/students/{studentId}/messages/{id}/homework")
  public List<StudentCodiMessages.View> checkHomework(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long studentId,
      @PathVariable Long id, @RequestParam Long businessId, @RequestBody Check check) {
    requireStudent(p, businessId, studentId);
    homework.check(businessId, studentId, id, check.result());
    return messages.thread(businessId, studentId, true);
  }

  /** 막힌 문제를 수업에서 봤다. 「다음 수업 준비」에서 뺀다. */
  @PostMapping("/students/{studentId}/messages/{id}/stuck")
  public List<StudentCodiMessages.View> seenStuck(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long studentId,
      @PathVariable Long id, @RequestParam Long businessId) {
    requireStudent(p, businessId, studentId);
    stuck.seen(businessId, studentId, id);
    return messages.thread(businessId, studentId, true);
  }

  public record LinkRow(Long businessId, Long studentId, String name, String grade, boolean entered) {}

  /** 앱 링크를 보낼 학생 목록(원장 지시 2026-12-25). 아직 안 들어온 학생이 위로 온다. 링크는 고른 학생 것만 따로 만든다. */
  @GetMapping("/links")
  public ResponseEntity<List<LinkRow>> links(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    var rows = access.allowedBusinesses(p).stream().flatMap(b -> invites.linkable(p, b.businessId()).stream())
        .filter(s -> !s.studentId().equals(previewStudentId))
        .map(s -> new LinkRow(s.businessId(), s.studentId(), s.name(), StudentCodiAdmissions.gradeLabel(s.school(), s.grade()), s.entered()))
        .sorted(Comparator.comparing(LinkRow::entered).thenComparing(LinkRow::name)).toList();
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(rows);
  }

  /** 학생 화면 보기: 연습 학생의 앱 링크. */
  @PostMapping("/preview")
  public Map<String, String> preview(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    for (var business : access.allowedBusinesses(p)) {
      if (!codes.findByBusinessIdAndStudentIdAndStatus(business.businessId(), previewStudentId, StudentAppCode.ACTIVE).isEmpty()) {
        return Map.of("path", invites.linkFor(p, business.businessId(), previewStudentId));
      }
    }
    throw new ResponseStatusException(HttpStatus.NOT_FOUND, "연습 학생이 아직 없습니다.");
  }

  public record Feedback(String text, String requestId) {}

  /** 매일 쓰면서 불편한 점을 비서방으로 보낸다(원장 지시 2026-12-24). 전화번호는 비서방이, 학생 이름은 여기서 가린다. */
  @PostMapping("/feedback")
  public Map<String, Boolean> feedback(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody Feedback feedback) {
    if (staff.places(p, AcademyStaff.Right.TALK).isEmpty()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "학원 계정만 보낼 수 있습니다.");
    String text = feedback.text() == null ? "" : feedback.text().strip();
    if (text.isEmpty() || text.length() > 1000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "1~1000자로 써 주세요.");
    rooms.postFeedback(feedbackRoomId, feedback.requestId(), "원장용 앱 의견", "[학생 앱·원장용 앱 사용 의견]\n" + hideStudents(text));
    return Map.of("sent", true);
  }

  /** 방 주인 명단에 없는 학원의 학생도 가린다. 「김하늘」은 「하늘」이라고만 써도 가린다. */
  private String hideStudents(String text) {
    var names = students.findAllByOrderByNameAsc().stream().map(EasyStudent::getName).filter(n -> n != null)
        .map(n -> n.replaceAll("\\s+", "")).flatMap(n -> n.length() == 3 ? Stream.of(n, n.substring(1)) : Stream.of(n)).toList();
    return McpRedaction.maskNames(text, names);
  }

  private void requireStudent(AuthenticatedPrincipal p, Long businessId, Long studentId) {
    staff.require(p, businessId, AcademyStaff.Right.TALK);
    if (codes.findByBusinessIdAndStudentIdAndStatus(businessId, studentId, StudentAppCode.ACTIVE).isEmpty()) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "앱을 쓰는 학생이 아닙니다.");
    }
  }
}
