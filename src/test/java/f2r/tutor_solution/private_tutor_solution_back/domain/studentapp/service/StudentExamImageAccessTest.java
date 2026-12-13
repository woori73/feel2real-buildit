package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** 지정 강사의 내신 그림 보기: 지정된 학원의 응시 기록에 있는 시험 그림만. */
class StudentExamImageAccessTest {

  private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
  private final StudentExamImageAccess access = new StudentExamImageAccess(jdbc);
  private static final String IMG = "/naesin/demo-m2-2026-2/r03/q01_a.webp";
  private final AuthenticatedPrincipal tutor = new AuthenticatedPrincipal(21L, "tutor", "TUTOR", null);

  @Test
  @DisplayName("given 지정 강사이고 그 학원 응시 기록의 시험이 이 그림을 씀 when 확인하면 then 허용")
  void designatedTutor_imageInAcademyResults_allowed() {
    // given
    String like = "%/naesin/demo-m2-2026-2/r03/q01!_a.webp%";
    when(jdbc.queryForObject(StudentExamImageAccess.VIEWER_SQL, Long.class, 21L)).thenReturn(1L);
    when(jdbc.queryForObject(StudentExamImageAccess.SQL, Long.class, 21L, like, like, like, like)).thenReturn(1L);
    // when / then
    assertThat(access.canView(tutor, IMG)).isTrue();
  }

  @Test
  @DisplayName("given 지정 안 된 회원이거나 해제됐거나 다른 학원 시험의 그림(조회 0건) when 확인하면 then 거부")
  void notDesignatedOrOtherAcademy_denied() {
    // given
    when(jdbc.queryForObject(StudentExamImageAccess.VIEWER_SQL, Long.class, 21L)).thenReturn(1L);
    when(jdbc.queryForObject(eq(StudentExamImageAccess.SQL), eq(Long.class), any(Object[].class))).thenReturn(0L);
    // when / then
    assertThat(access.canView(tutor, IMG)).isFalse();
  }

  @Test
  @DisplayName("given 어느 학원에도 지정되지 않은 회원 when 그림을 확인하면 then 시험 문항 조회 없이 거부한다")
  void noViewerRow_deniedWithoutJoinQuery() {
    // given
    when(jdbc.queryForObject(StudentExamImageAccess.VIEWER_SQL, Long.class, 21L)).thenReturn(0L);
    // when / then
    assertThat(access.canView(tutor, IMG)).isFalse();
    verify(jdbc, never()).queryForObject(eq(StudentExamImageAccess.SQL), eq(Long.class), any(Object[].class));
  }

  @Test
  @DisplayName("given 재원생 앱 계정·로그인 없음 when 확인하면 then DB를 보지 않고 거부")
  void appOrAnonymous_deniedWithoutQuery() {
    // given
    AuthenticatedPrincipal app = new AuthenticatedPrincipal(-7L, "app:3", "STUDENT_APP", null);
    // when / then
    assertThat(access.canView(app, IMG)).isFalse();
    assertThat(access.canView(null, IMG)).isFalse();
    verify(jdbc, never()).queryForObject(anyString(), eq(Long.class), any(Object[].class));
  }

  @Test
  @DisplayName("given 내신 그림이 아닌 경로·상위 폴더(..) when 확인하면 then 거부")
  void badPaths_denied() {
    // given / when / then
    assertThat(access.canView(tutor, "/uploads/x.webp")).isFalse();
    assertThat(access.canView(tutor, "/naesin/a/../r03/q01.webp")).isFalse();
    assertThat(access.canView(tutor, null)).isFalse();
  }

  @Test
  @DisplayName("given %·_·! 가 든 경로 when LIKE 패턴을 만들면 then 글자 그대로 찾도록 이스케이프한다")
  void escapeLike_literal() {
    // given / when / then
    assertThat(StudentExamImageAccess.escapeLike("a_b%c!d")).isEqualTo("a!_b!%c!!d");
  }
}
