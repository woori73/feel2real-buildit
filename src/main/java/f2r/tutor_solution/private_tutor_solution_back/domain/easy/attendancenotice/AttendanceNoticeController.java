package f2r.tutor_solution.private_tutor_solution_back.domain.easy.attendancenotice;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpOAuth;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/** 등·하원 학부모 알림 카톡 공유 화면. 원장(TUTOR)·관리자만, 자기 학원 출결만. */
@Controller
public class AttendanceNoticeController {
  private final AttendanceNotice notice;
  private final McpOAuth oauth;
  private final String kakaoKey;

  public AttendanceNoticeController(AttendanceNotice notice, McpOAuth oauth,
      @Value("${app.kakao.share.javascript-key:}") String kakaoKey) {
    this.notice = notice;
    this.oauth = oauth;
    this.kakaoKey = kakaoKey;
  }

  @GetMapping(AttendanceNotice.PATH + "{eventId}")
  public String page(@PathVariable long eventId, @AuthenticationPrincipal AuthenticatedPrincipal principal,
      Model model, HttpServletResponse response) {
    response.setHeader("Cache-Control", "private, no-store");
    response.setHeader("Referrer-Policy", "no-referrer");
    model.addAttribute("notice", notice.view(principal, eventId));
    model.addAttribute("baseUrl", oauth.base());
    model.addAttribute("kakaoKey", kakaoKey.strip());
    return "easy/attendance_notice";
  }
}
