package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.NaesinAccessService;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

/** 토플·SAT 값: 재원생 무료, 나머지는 세트마다 한 번 포인트. */
class OpenExamPointsTest {
  private final MemberStudents members = mock(MemberStudents.class);
  private final PointService points = mock(PointService.class);
  private final NaesinAccessService access = mock(NaesinAccessService.class);
  private final OpenExamPoints prices = new OpenExamPoints(members, points, access, Set.of(1L));

  @Test
  @DisplayName("given 세트 길이 when 값을 보면 then 토플 실전 6,000 · SAT 49문항 3,000 · SAT 실전 6,000 · 토익 실전 6,000 · 토익 읽기 3,000 · 짧은 세트 0")
  void listPrice() {
    // given / when / then
    assertThat(OpenExamPoints.listPrice("PRACTICE", 120)).isEqualTo(6000);
    assertThat(OpenExamPoints.listPrice("PRACTICE", 18)).isZero();
    assertThat(OpenExamPoints.listPrice("SAT", 49)).isEqualTo(3000);
    assertThat(OpenExamPoints.listPrice("SAT", 98)).isEqualTo(6000);
    assertThat(OpenExamPoints.listPrice("SAT", 21)).isZero();
    assertThat(OpenExamPoints.listPrice("AP", 48)).isEqualTo(6000);
    assertThat(OpenExamPoints.listPrice("TOEIC", 200)).isEqualTo(6000);
    assertThat(OpenExamPoints.listPrice("TOEIC", 100)).isEqualTo(3000);
  }

  @Test
  @DisplayName("given F2R 재원생(링크로만 쓰는 학생과 회원 자리로 들어온 재원생) when 토플을 고르면 then 무료이고 포인트를 쓰지 않는다")
  void ourStudentsAreFree() {
    // given
    when(members.userOf(8L)).thenReturn(80L);
    when(members.connected(80L)).thenReturn(Optional.of(new MemberStudents.Connected(1L, 7L, "F2R")));
    // when / then
    for (var payer : new OpenExamPoints.Payer[] {prices.payer(1L, 7L), prices.payer(3L, 8L)}) {
      int price = prices.price(payer, "TP-2", "PRACTICE", 120);
      assertThat(price).isZero();
      prices.buy(payer, "TP-2", price, null, "Set 02");
    }
    verify(points, never()).spend(anyLong(), anyInt(), any(), any());
  }

  @Test
  @DisplayName("given 개인 회원 when 값을 보고 시작하면 then 한 번만 포인트를 쓰고, 산 세트는 다음부터 0이다")
  void memberPaysOnce() {
    // given
    when(members.userOf(8L)).thenReturn(80L);
    when(members.connected(80L)).thenReturn(Optional.empty());
    when(points.balance(80L)).thenReturn(7000);
    var payer = prices.payer(3L, 8L);
    // when
    prices.buy(payer, "TP-2", prices.price(payer, "TP-2", "PRACTICE", 120), 6000, "Set 02");
    // then
    verify(points).spend(80L, 6000, "EXAM:80:TP-2", "모의고사 · Set 02");
    when(points.used("EXAM:80:TP-2")).thenReturn(true);
    assertThat(prices.price(payer, "TP-2", "PRACTICE", 120)).isZero();
  }

  @Test
  @DisplayName("given 값을 못 본 요청·모자란 포인트·회원이 아닌 다른 학원 학생 when 시작하면 then 이유를 알리고 포인트를 쓰지 않는다")
  void refusesWithoutSpending() {
    // given
    when(members.userOf(8L)).thenReturn(80L);
    when(members.connected(80L)).thenReturn(Optional.of(new MemberStudents.Connected(5L, 8L, "다른 학원")));
    when(points.balance(80L)).thenReturn(100);
    var member = prices.payer(5L, 8L);
    when(members.userOf(9L)).thenReturn(null);
    var linkOnly = prices.payer(5L, 9L);
    // when / then
    assertThatThrownBy(() -> prices.buy(member, "TP-2", 6000, null, "t")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("값을 확인");
    assertThatThrownBy(() -> prices.buy(member, "TP-2", 6000, 6000, "t")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("모자라요");
    assertThatThrownBy(() -> prices.buy(linkOnly, "TP-2", 6000, 6000, "t")).isInstanceOf(ResponseStatusException.class).hasMessageContaining("회원으로");
    verify(points, never()).spend(anyLong(), anyInt(), any(), any());
  }

  @Test
  @DisplayName("given 홈페이지 일반 회원과 강사 when 쓰기를 다시 채점받으면 then 회원만 200포인트를 쓴다")
  void rewriteOnWeb() {
    // given
    var student = new AuthenticatedPrincipal(80L, "s", "STUDENT", null);
    var tutor = new AuthenticatedPrincipal(90L, "t", "TUTOR", null);
    when(points.balance(80L)).thenReturn(500);
    // when
    prices.requireRewrite(student, 200);
    prices.chargeRewrite(student);
    prices.requireRewrite(tutor, null);
    prices.chargeRewrite(tutor);
    // then
    verify(points).spend(eq(80L), eq(200), any(), any());
    assertThat(prices.wallet(student)).isEqualTo(new OpenExamPoints.Wallet(200, 500));
    assertThat(prices.wallet(tutor)).isEqualTo(new OpenExamPoints.Wallet(0, null));
  }
}
