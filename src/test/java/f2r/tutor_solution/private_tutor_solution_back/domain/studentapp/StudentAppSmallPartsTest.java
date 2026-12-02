package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.QrSvg;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppLoginThrottle;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppPrincipals;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 재원생 앱 작은 부품: 로그인 표시·QR·로그인 시도 제한. */
class StudentAppSmallPartsTest {

  @Test
  @DisplayName("given 앱 로그인 표시 when 읽으면 then 학생 번호(음수 userId의 반대)·코드 번호가 나오고, 일반 회원은 앱 학생이 아니다")
  void principals() {
    // given
    AuthenticatedPrincipal app = new AuthenticatedPrincipal(-7L, "app:3", "STUDENT_APP", null);
    AuthenticatedPrincipal member = new AuthenticatedPrincipal(7L, "app:3", "STUDENT", null);
    // when / then
    assertThat(StudentAppPrincipals.is(app)).isTrue();
    assertThat(StudentAppPrincipals.studentId(app)).isEqualTo(7L);
    assertThat(StudentAppPrincipals.codeId(app)).isEqualTo(3L);
    assertThat(StudentAppPrincipals.is(member)).isFalse();
    assertThat(StudentAppPrincipals.studentId(member)).isNull();
    assertThat(StudentAppPrincipals.codeId(new AuthenticatedPrincipal(-7L, "app:x", "STUDENT_APP", null))).isNull();
  }

  @Test
  @DisplayName("given 앱 주소 when QR로 그리면 then 외부 서비스 없이 SVG 한 장이 나온다")
  void qrSvg() {
    // given / when
    String svg = QrSvg.of("https://feel2real.co.kr/naesintest/app#code=AB2CDE3F");
    // then
    assertThat(svg).startsWith("<svg").contains("viewBox=\"0 0 ").contains("<path").doesNotContain("http://chart");
  }

  @Test
  @DisplayName("given 같은 IP when 실패 10건 뒤에 또 시도하면 then 10분간 제한하고 성공한 시도는 세지 않는다")
  void throttle() {
    // given
    var throttle = new StudentAppLoginThrottle();
    String ip = "192.0.2.1";
    // when / then
    for (int i = 0; i < 20; i++) {
      assertThat(throttle.authenticate(ip, 1000, () -> Optional.of("student")).value()).contains("student");
    }
    for (int i = 0; i < 10; i++) {
      assertThat(throttle.authenticate(ip, 1000 + i, Optional::empty).limited()).isFalse();
    }
    assertThat(throttle.authenticate(ip, 2000, () -> { throw new AssertionError("limited"); }).limited()).isTrue();
    assertThat(throttle.authenticate("192.0.2.2", 2000, Optional::empty).limited()).isFalse();
    assertThat(throttle.authenticate(ip, 601_010, () -> Optional.of("student")).value()).contains("student");
  }
}
