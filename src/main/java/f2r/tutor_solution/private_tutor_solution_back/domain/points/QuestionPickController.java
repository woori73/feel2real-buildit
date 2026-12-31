package f2r.tutor_solution.private_tutor_solution_back.domain.points;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;

/** 변형문제 골라 받기({@code /library/pick}, 로그인 회원). 앱과 웹이 같은 화면을 쓴다. */
@Controller
@RequiredArgsConstructor
public class QuestionPickController {
  private final QuestionPicks picks;

  public record Buy(List<Long> items, int points) {}

  @GetMapping("/library/pick")
  public String page(@AuthenticationPrincipal AuthenticatedPrincipal me, Model model) {
    model.addAttribute("teacher", !"STUDENT".equals(me.role()));
    return "public/question_pick";
  }

  @GetMapping("/api/library/pick")
  @ResponseBody
  public ResponseEntity<Map<String, Object>> shelf(@AuthenticationPrincipal AuthenticatedPrincipal me) {
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(picks.shelf(me.userId(), admin(me)));
  }

  @PostMapping("/api/library/pick")
  @ResponseBody
  public Map<String, Object> buy(@AuthenticationPrincipal AuthenticatedPrincipal me, @RequestBody Buy body) {
    picks.buy(me.userId(), body.items() == null ? List.of() : body.items(), body.points(), admin(me));
    return Map.of("ok", true);
  }

  @GetMapping("/library/pick.pdf")
  public ResponseEntity<byte[]> paper(@AuthenticationPrincipal AuthenticatedPrincipal me, @RequestParam("items") List<Long> items) {
    return PointController.file(picks.paper(me.userId(), items, admin(me)));
  }

  private static boolean admin(AuthenticatedPrincipal me) {
    return "ADMIN".equals(me.role());
  }

  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<Map<String, Object>> refused(ResponseStatusException e) {
    return ResponseEntity.status(e.getStatusCode())
        .body(Map.of("message", e.getReason() == null ? "찾지 못했습니다. 화면을 새로 고쳐 주세요." : e.getReason()));
  }
}
