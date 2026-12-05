package f2r.tutor_solution.private_tutor_solution_back.domain.easy.parentphone;

import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class ParentPhoneCsrf {
  private static final String KEY = "parentPhoneCsrf";

  private ParentPhoneCsrf() {}

  public static String token(HttpServletRequest request) {
    var session = request.getSession();
    synchronized (session) {
      if (session.getAttribute(KEY) == null)
        session.setAttribute(KEY, UUID.randomUUID().toString());
      return (String) session.getAttribute(KEY);
    }
  }

  public static void check(HttpServletRequest request) {
    var session = request.getSession(false);
    String supplied = request.getHeader("X-F2R-CSRF");
    if (session == null || supplied == null || !supplied.equals(session.getAttribute(KEY)))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN);
  }
}
