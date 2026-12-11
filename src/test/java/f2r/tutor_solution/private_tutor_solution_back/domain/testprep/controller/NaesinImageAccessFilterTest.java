package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.NaesinAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.NaesinImageViewerAccess;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/** 내신 2회부터의 그림: 전 회차 권한이 없어도 지정 강사는 그 학원 응시 기록의 시험 그림만 본다. */
class NaesinImageAccessFilterTest {

  private static final String IMG = "/naesin/demo-m2-2026-2/r03/q01.webp";
  private final NaesinAccessService access = mock(NaesinAccessService.class);
  private final NaesinImageViewerAccess viewers = mock(NaesinImageViewerAccess.class);
  private final AuthenticatedPrincipal tutor = new AuthenticatedPrincipal(21L, "tutor", "TUTOR", null);

  @SuppressWarnings("unchecked")
  private NaesinImageAccessFilter filter() {
    ObjectProvider<NaesinAccessService> a = mock(ObjectProvider.class);
    ObjectProvider<NaesinImageViewerAccess> v = mock(ObjectProvider.class);
    when(a.getIfAvailable()).thenReturn(access);
    when(v.getIfAvailable()).thenReturn(viewers);
    return new NaesinImageAccessFilter(a, v);
  }

  private MockHttpServletResponse run(String uri) throws Exception {
    SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(tutor, null, java.util.List.of()));
    MockHttpServletRequest req = new MockHttpServletRequest("GET", uri);
    MockHttpServletResponse res = new MockHttpServletResponse();
    filter().doFilter(req, res, new MockFilterChain());
    return res;
  }

  @AfterEach
  void clear() {
    SecurityContextHolder.clearContext();
  }

  @Test
  @DisplayName("given 전 회차 권한 없는 지정 강사·그 학원 기록의 그림 when 2회 그림을 요청하면 then 통과")
  void designatedViewer_passes() throws Exception {
    // given
    when(access.hasFullAccess(tutor)).thenReturn(false);
    when(viewers.canView(tutor, IMG)).thenReturn(true);
    // when
    MockHttpServletResponse res = run(IMG);
    // then
    assertThat(res.getStatus()).isEqualTo(200);
  }

  @Test
  @DisplayName("given 지정 안 된 강사(또는 다른 학원 시험 그림) when 2회 그림을 요청하면 then 403")
  void notDesignated_forbidden() throws Exception {
    // given
    when(access.hasFullAccess(tutor)).thenReturn(false);
    when(viewers.canView(tutor, IMG)).thenReturn(false);
    // when
    MockHttpServletResponse res = run(IMG);
    // then
    assertThat(res.getStatus()).isEqualTo(403);
  }

  @Test
  @DisplayName("given 1회 그림 when 요청하면 then 지정 여부와 상관없이 통과(기존 규칙)")
  void firstRound_passes() throws Exception {
    // given / when
    MockHttpServletResponse res = run("/naesin/demo-m2-2026-2/r01/q01.webp");
    // then
    assertThat(res.getStatus()).isEqualTo(200);
  }
}
