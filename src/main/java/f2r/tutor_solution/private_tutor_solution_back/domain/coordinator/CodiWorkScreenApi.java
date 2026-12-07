package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

@Controller
@RequiredArgsConstructor
class CodiWorkScreenApi {
  private final CodiWorkScreen screens;

  @GetMapping("/codi/work-screen/{id}")
  String page(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable UUID id, HttpServletResponse response) {
    screens.view(owner, id.toString());
    response.setHeader("Cache-Control", "no-store");
    return "codi_work_screen";
  }

  @PostMapping(value="/api/codi-demo-worker/screens/{id}/frames/{sequence}", consumes="image/jpeg")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void publish(@PathVariable UUID id, @PathVariable int sequence,
      @RequestHeader(value="X-Codi-Screen-Ticket", required=false) String ticket, HttpServletRequest request) throws IOException {
    screens.publish(id.toString(), ticket, sequence, request.getInputStream());
  }

  @GetMapping("/api/dashboard/codi-agent/work-screen/{id}")
  void read(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable UUID id,
      @RequestParam(defaultValue="-1") int after, HttpServletResponse response) throws IOException {
    var view = screens.view(owner, id.toString());
    response.setHeader("Cache-Control", "private, no-store");
    response.setHeader("X-Codi-Job-Status", view.status());
    var frame = view.frame();
    if (frame != null) response.setHeader("X-Codi-Frame", Integer.toString(frame.sequence()));
    if (frame == null || frame.sequence() == after) {
      response.setStatus(204);
      return;
    }
    response.setContentType("image/jpeg");
    response.getOutputStream().write(frame.jpeg());
  }
}
