package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 회원용 학생 앱(원장 지시 2026-12-25): 로그인한 회원 한 명에게 학생 앱 자리 하나를 만든다.
 *
 * <p>학생 앱 기능은 모두 사업체·학생 번호로 움직이므로 회원도 {@code easy_students} 한 줄을 갖되, 상태를 MEMBER로 두고
 * 장부에 보이지 않는 사업체({@link #BUSINESS_CODE})에 묶는다. 그래서 학원 명단·출결·수납에는 나오지 않는다.
 */
@Service
@RequiredArgsConstructor
public class MemberStudents {
  public static final String BUSINESS_CODE = "F2R_MEMBER";

  private final JdbcTemplate jdbc;
  private final EasyStudentRepository students;
  private final StudentAppCodeService codes;
  private final PointService points;

  /** 시작 화면에 미리 채울 학교·학년. 학년은 1~12(중1=7, 고1=10)이고 모르면 빈 값. */
  @Transactional(readOnly = true)
  public Map<String, Object> profile(long userId) {
    var mine = jdbc.queryForList("""
        SELECT s.school, s.grade FROM member_students m JOIN easy_students s ON s.student_id=m.student_id WHERE m.user_id=?""", userId);
    if (!mine.isEmpty()) return Map.of("member", userId, "started", true, "school", mine.getFirst().get("school"), "grade", mine.getFirst().get("grade"));
    var joined = jdbc.queryForList("SELECT school_name FROM students WHERE user_id=?", String.class, userId);
    return Map.of("member", userId, "started", false, "school", joined.isEmpty() || joined.getFirst() == null ? "" : joined.getFirst(), "grade", "");
  }

  /** 학생 앱 자리를 만들거나(처음) 학교·학년을 고치고, 로그인에 쓸 접속 코드를 돌려준다. */
  @Transactional
  public StudentAppCode start(long userId, String school, int grade) {
    String schoolName = school == null ? "" : school.strip();
    if (schoolName.isEmpty() || schoolName.length() > 30) throw new IllegalArgumentException("학교 이름을 30자 안으로 써 줘.");
    if (grade < 7 || grade > 12) throw new IllegalArgumentException("학년을 골라 줘.");
    var user = jdbc.queryForList("SELECT name FROM users WHERE user_id=? FOR UPDATE", String.class, userId);
    if (user.isEmpty()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "다시 로그인해 줘.");
    Long studentId = studentOf(userId);
    EasyStudent student;
    if (studentId == null) {
      student = students.save(EasyStudent.builder().name(user.getFirst()).school(schoolName).grade((byte) grade)
          .status(EasyStudentStatus.MEMBER).build());
      jdbc.update("INSERT INTO member_students (user_id, student_id, created_at) VALUES (?, ?, ?)", userId, student.getStudentId(),
          LocalDateTime.now(Clock.systemUTC()));
    } else {
      student = students.findById(studentId).orElseThrow();
      student.update(student.getName(), schoolName, (byte) grade, null, EasyStudentStatus.MEMBER, null, null);
    }
    long business = businessId();
    return codes.activeCode(business, student.getStudentId()).orElseGet(() -> {
      codes.issue(business, student.getStudentId(), userId);
      return codes.activeCode(business, student.getStudentId()).orElseThrow();
    });
  }

  /** 학생 앱 로그인의 회원 번호. 재원생이면 null. */
  public Long userOf(long studentId) {
    return first("SELECT user_id FROM member_students WHERE student_id=?", studentId);
  }

  /** 회원으로 시작한 학생 앱 로그인만 통과시키고 회원 번호를 돌려준다. */
  public long require(AuthenticatedPrincipal p) {
    var session = codes.activeSession(StudentAppPrincipals.codeId(p), StudentAppPrincipals.studentId(p))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "다시 로그인해 줘."));
    Long userId = userOf(session.getStudentId());
    if (userId == null) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "회원으로 시작한 앱에서 쓸 수 있어. 학원에 다니면 선생님께 말해 줘.");
    return userId;
  }

  /** 회원 탈퇴: 앱 로그인을 끊고 이름·학교를 지운다. 돌려줄 충전 금액이 남아 있으면 먼저 돌려받게 한다. */
  @Transactional
  public void leave(long userId) {
    int left = points.refundable(userId);
    if (left > 0) {
      throw new IllegalArgumentException("충전하고 쓰지 않은 " + String.format("%,d", left) + "원이 있습니다. 홈페이지에 적힌 연락처로 돌려받은 뒤 탈퇴해 주세요.");
    }
    Long studentId = studentOf(userId);
    if (studentId == null) return;
    codes.revoke(businessId(), studentId);
    students.findById(studentId).ifPresent(s ->
        s.update("탈퇴 회원", "", s.getGrade(), null, EasyStudentStatus.WITHDRAWN, null, null));
  }

  private Long studentOf(long userId) {
    return first("SELECT student_id FROM member_students WHERE user_id=?", userId);
  }

  private long businessId() {
    return jdbc.queryForObject("SELECT business_id FROM easy_businesses WHERE code=?", Long.class, BUSINESS_CODE);
  }

  private Long first(String sql, long id) {
    List<Long> found = jdbc.queryForList(sql, Long.class, id);
    return found.isEmpty() ? null : found.getFirst();
  }
}
