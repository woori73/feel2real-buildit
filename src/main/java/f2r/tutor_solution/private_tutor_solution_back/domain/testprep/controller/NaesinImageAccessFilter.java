package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.NaesinAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.NaesinImageViewerAccess;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 내신 문항 그림(/naesin/{세트}/rNN/...) 이용 범위. 로그인 여부는 SecurityConfig가 먼저 막고,
 * 여기서는 2회부터(r02~)의 그림을 관리자·재원생에게만 보낸다. 1회(r01) 그림과 타과목 폴더(kor-·math-·soc-·sci-)의 그림은 로그인 회원 누구나.
 * 예외(2026-12-11): 원장이 지정한 응시 기록 열람 강사는 그 학원 응시 기록에 있는 시험의 그림만 본다(NaesinImageViewerAccess).
 */
@Component
@RequiredArgsConstructor
public class NaesinImageAccessFilter extends OncePerRequestFilter {

  private static final Pattern ROUND_IMAGE = Pattern.compile("^/naesin/([^/]+)/r(\\d+)/[^/]+$");

  // 필터는 WebMvc 슬라이스 테스트에도 올라오므로 서비스는 요청 때 꺼낸다(슬라이스에 없으면 그림 검사를 건너뛴다).
  private final ObjectProvider<NaesinAccessService> naesinAccessService;
  private final ObjectProvider<NaesinImageViewerAccess> viewerAccess;

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return !request.getRequestURI().startsWith("/naesin/");
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    Matcher m = ROUND_IMAGE.matcher(request.getRequestURI());
    NaesinAccessService access = naesinAccessService.getIfAvailable();
    if (access != null && m.matches() && Integer.parseInt(m.group(2)) != 1
        && !NaesinAccessService.isSubjectImageFolder(m.group(1)) && !access.hasFullAccess(principal())
        && !designatedViewer(request.getRequestURI())) {
      response.sendError(HttpServletResponse.SC_FORBIDDEN);
      return;
    }
    chain.doFilter(request, response);
  }

  private boolean designatedViewer(String path) {
    NaesinImageViewerAccess viewers = viewerAccess.getIfAvailable();
    return viewers != null && viewers.canView(principal(), path);
  }

  private static AuthenticatedPrincipal principal() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    return auth != null && auth.getPrincipal() instanceof AuthenticatedPrincipal p ? p : null;
  }
}
