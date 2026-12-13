package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.NaesinImageViewerAccess;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 지정 강사의 내신 문항 그림 보기(틀린 문항 함께 점검, 2026-12-11). 원장(ADMIN)은 이미 전 회차를 본다.
 * 지정된 사람(강사)은 자기가 지정된(해제되지 않은) 학원의 응시 기록에 있는 시험의 문항이 그 그림을 쓸 때만 본다.
 * 지정 안 된 회원·다른 학원·응시 기록에 없는 시험·재원생 앱 계정은 그대로 막힌다.
 */
@Component
public class StudentExamImageAccess implements NaesinImageViewerAccess {

  /** 지정이 하나도 없는 회원(대부분)은 그림마다 무거운 조회를 하지 않는다. */
  static final String VIEWER_SQL = "SELECT COUNT(*) FROM student_exam_viewers WHERE user_id = ? AND revoked_at IS NULL";

  /**
   * tp_exams는 V1076에서 정렬 규칙을 적지 않아 DB 기본값(새 MySQL 8 DB면 utf8mb4_0900_ai_ci)을 따르고,
   * student_exam_results는 utf8mb4_unicode_ci다. 그래서 시험 코드 비교에 정렬 규칙을 명시한다(없으면 Illegal mix of collations).
   */
  static final String SQL = "SELECT COUNT(*) FROM student_exam_viewers v"
      + " JOIN student_exam_results r ON r.business_id = v.business_id"
      + " JOIN tp_exams e ON e.exam_code = r.exam_code COLLATE utf8mb4_unicode_ci"
      + " JOIN tp_questions q ON q.exam_id = e.exam_id"
      + " WHERE v.user_id = ? AND v.revoked_at IS NULL"
      + " AND (q.prompt LIKE ? ESCAPE '!' OR q.body_text LIKE ? ESCAPE '!' OR q.choices_json LIKE ? ESCAPE '!'"
      + " OR q.explanation LIKE ? ESCAPE '!')";

  private final JdbcTemplate jdbc;

  public StudentExamImageAccess(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public boolean canView(AuthenticatedPrincipal p, String imagePath) {
    // 응시 기록 열람 규칙(StudentExamAdminService.requireViewer)과 같이 해제되지 않은 지정만 본다. 재원생 앱 계정(음수 id)은 지정될 수 없다.
    if (p == null || p.userId() == null || p.userId() <= 0 || StudentAppPrincipals.ROLE.equals(p.role())) return false;
    if (imagePath == null || !imagePath.startsWith("/naesin/") || imagePath.contains("..")) return false;
    Long viewer = jdbc.queryForObject(VIEWER_SQL, Long.class, p.userId());
    if (viewer == null || viewer == 0) return false;
    String like = "%" + escapeLike(imagePath) + "%";
    Long n = jdbc.queryForObject(SQL, Long.class, p.userId(), like, like, like, like);
    return n != null && n > 0;
  }

  /** LIKE 특수 문자(%·_)를 글자 그대로 찾게 한다. 그림 파일 이름에는 _가 흔하다. */
  static String escapeLike(String v) {
    return v.replace("!", "!!").replace("%", "!%").replace("_", "!_");
  }
}
