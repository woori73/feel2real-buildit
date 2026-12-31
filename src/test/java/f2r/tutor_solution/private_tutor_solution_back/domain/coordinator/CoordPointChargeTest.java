package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService.WaitingCharge;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.json.JsonMapper;

class CoordPointChargeTest {
  private static final LocalDateTime AT = LocalDateTime.of(2026, 12, 29, 10, 5);
  private final AuthenticatedPrincipal admin = new AuthenticatedPrincipal(1L, "owner", "ADMIN");
  private final PointService points = mock(PointService.class);
  private final CoordPointCharge tool = new CoordPointCharge(points);

  @Test
  void given_이름과_금액이_같은_신청_한_건_when_말하면_then_그_신청만_충전한다() {
    // given
    when(points.waitingCharges()).thenReturn(List.of(
        new WaitingCharge(7, "sample01", 10_000, "김 견본", AT), new WaitingCharge(8, "sample02", 5_000, "김견본", AT)));
    // when
    var draft = tool.prepare(admin, " 김견본", 10_000, null);
    var json = new JsonMapper();
    var result = tool.execute(admin, json.readTree(json.writeValueAsString(draft.plan())));
    // then
    assertThat(draft.title()).contains("10,000").contains("sam***").doesNotContain("sample01");
    verify(points).decideCharge(1L, 7L, true);
    assertThat(result.get("label")).isEqualTo("김 견본 님께 10,000포인트를 충전했습니다.");
  }

  @Test
  void given_같은_신청이_둘_when_말하면_then_고르게_하고_번호를_주면_그것만_잡는다() {
    // given
    when(points.waitingCharges()).thenReturn(List.of(
        new WaitingCharge(7, "sample01", 10_000, "김견본", AT), new WaitingCharge(9, "sample03", 10_000, "김견본", AT)));
    // when / then
    assertThatThrownBy(() -> tool.prepare(admin, "김견본", 10_000, null)).hasMessageContaining("2건").hasMessageContaining("chargeId 9");
    assertThat(tool.prepare(admin, "김견본", 10_000, 9L).title()).contains("sam***");
    verify(points, never()).decideCharge(anyLong(), anyLong(), anyBoolean());
  }

  @Test
  void given_맞는_신청이_없음_when_말하면_then_기다리는_신청을_알려_준다() {
    // given
    when(points.waitingCharges()).thenReturn(List.of(new WaitingCharge(7, "sample01", 10_000, "이견본", AT)), List.of());
    // when / then
    assertThatThrownBy(() -> tool.prepare(admin, "김견본", 10_000, null)).hasMessageContaining("이견본 10,000원");
    assertThatThrownBy(() -> tool.prepare(admin, "김견본", 10_000, null)).hasMessageContaining("먼저 해야");
  }

  @Test
  void given_관리자가_아님_when_부르면_then_막는다() {
    // given
    var tutor = new AuthenticatedPrincipal(5L, "t", "TUTOR");
    // when / then
    assertThatThrownBy(() -> tool.prepare(tutor, "김견본", 10_000, null)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> tool.execute(tutor, null)).isInstanceOf(AccessDeniedException.class);
  }
}
