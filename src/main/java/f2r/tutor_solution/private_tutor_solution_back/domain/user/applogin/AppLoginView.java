package f2r.tutor_solution.private_tutor_solution_back.domain.user.applogin;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** 새 코디 앱(사용자 에이전트에 CodiApp/login1)이면 간편 로그인 단추를 크롬 로그인으로 바꾼다. */
@ControllerAdvice
public class AppLoginView {
  static final String UA_MARK = "CodiApp/login1";

  @ModelAttribute("codiAppLogin")
  public boolean codiAppLogin(HttpServletRequest req) {
    return isApp(req.getHeader("User-Agent"));
  }

  static boolean isApp(String userAgent) {
    return userAgent != null && userAgent.contains(UA_MARK);
  }
}
