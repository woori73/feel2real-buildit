package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentAppCodeRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInvites;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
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

  public TeacherAppController(EasyTutorAccessService access, StudentAppCodeRepository codes, EasyStudentRepository students,
      StudentCodiMessageRepository repository, StudentCodiMessages messages, StudentCodiPush push, StudentInvites invites,
      @Value("${buildit.student-codi.preview-student-id:0}") Long previewStudentId) {
    this.access = access;
    this.codes = codes;
    this.students = students;
    this.repository = repository;
    this.messages = messages;
    this.push = push;
    this.invites = invites;
    this.previewStudentId = previewStudentId;
  }

  public record Row(Long businessId, Long studentId, String name, String grade, long unread, String last, String lastAt) {}

  /** 앱 링크를 받은 재원생. 최근에 이야기한 학생이 위로 온다. */
  @GetMapping("/students")
  public ResponseEntity<Map<String, Object>> list(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    var rows = new ArrayList<Row>();
    boolean preview = false;
    for (var business : access.allowedBusinesses(p)) {
      Long id = business.businessId();
      var studentIds = codes.findByBusinessIdAndStatus(id, StudentAppCode.ACTIVE).stream().map(StudentAppCode::getStudentId).distinct().toList();
      for (EasyStudent s : students.findAllById(studentIds)) {
        if (s.getStudentId().equals(previewStudentId)) preview = true;
        var last = repository.findFirstByBusinessIdAndStudentIdOrderByMessageIdDesc(id, s.getStudentId());
        rows.add(new Row(id, s.getStudentId(), s.getName(), StudentCodiAdmissions.gradeLabel(s.getSchool(), s.getGrade() == null ? null : s.getGrade().intValue()),
            repository.countByBusinessIdAndStudentIdAndFromAcademyAndReadAtIsNull(id, s.getStudentId(), false),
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

  private void requireStudent(AuthenticatedPrincipal p, Long businessId, Long studentId) {
    access.requireAllowedBusiness(p, businessId);
    if (codes.findByBusinessIdAndStudentIdAndStatus(businessId, studentId, StudentAppCode.ACTIVE).isEmpty()) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "앱을 쓰는 학생이 아닙니다.");
    }
  }
}
