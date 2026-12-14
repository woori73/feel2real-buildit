package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 휴대폰 홈 화면 코디 위젯이 읽는 오늘 할 일. 앱 WebView 로그인 쿠키로 호출한다. */
@RestController
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
class CodiWidgetApi {
  private final CodiAppAccess access;
  private final CodiWidgetToday today;

  @GetMapping("/api/dashboard/codi-widget/today")
  CodiWidgetToday.Today today(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    return today.read(principal.forCodiAcademy(access.requireAcademy(principal)));
  }
}
