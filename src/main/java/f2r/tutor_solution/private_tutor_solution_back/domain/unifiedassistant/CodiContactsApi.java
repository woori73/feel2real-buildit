package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academycrafthelp.HelpRateLimiter;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** 코디 연락처 화면과 「코디 사용 중」 맞추기 API. 이름과 번호 원본은 받지 않고, 받은 해시는 저장하지 않는다. */
@Controller
class CodiContactsApi {
  static final String API = "/api/dashboard/codi-agent/contacts/match";
  private final CodiContactMatch matcher;
  private final CodiAppAccess access;
  // 번호 해시를 대량으로 넣어 가입 여부를 캐는 것을 막는다: 한 사람당 1시간에 5번.
  private final HelpRateLimiter limiter = new HelpRateLimiter(5, 60 * 60 * 1000L);

  @Value("${app.kakao.share.javascript-key:}")
  private String kakaoKey = "";

  CodiContactsApi(CodiContactMatch matcher, CodiAppAccess access) { this.matcher = matcher; this.access = access; }

  record MatchRequest(List<String> hashes) {}
  record MatchResponse(Set<String> matched) {}

  @GetMapping("/codi/contacts")
  String page(@AuthenticationPrincipal AuthenticatedPrincipal owner, HttpServletResponse response, Model model) {
    access.requireAcademy(owner);
    response.setHeader("Cache-Control", "private, no-store");
    model.addAttribute("kakaoKey", kakaoKey.strip());
    return "codi_contacts";
  }

  @PostMapping(value = API, consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseBody
  ResponseEntity<MatchResponse> match(@AuthenticationPrincipal AuthenticatedPrincipal owner, @RequestBody MatchRequest request) {
    access.requireAcademy(owner);
    if (!limiter.tryAcquire(String.valueOf(owner.userId()), System.currentTimeMillis()))
      throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "잠시 뒤에 다시 맞춰 볼 수 있어요.");
    try {
      return ResponseEntity.ok().cacheControl(CacheControl.noStore())
          .body(new MatchResponse(matcher.match(owner.userId(), request == null ? null : request.hashes())));
    } catch (IllegalArgumentException e) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
    }
  }
}
