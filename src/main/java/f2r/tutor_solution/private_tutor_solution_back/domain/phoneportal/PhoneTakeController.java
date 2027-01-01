package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/** 「화면 이어받기」 화면과 API. 로그인한 본인 휴대폰만(원장·관리자, SecurityConfig). */
@Controller
class PhoneTakeController {
  private final PhoneTake take;
  private final List<String> origins;

  PhoneTakeController(PhoneTake take,
      @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}") List<String> origins) {
    this.take = take;
    this.origins = origins;
  }

  @GetMapping("/codi/phone/take")
  String page(HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    return "codi_phone_take";
  }

  @PostMapping("/api/codi/phone/take/frame")
  @ResponseBody
  ResponseEntity<Map<String, Object>> frame(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request,
      @RequestParam(defaultValue = "false") boolean web) {
    sameSite(request);
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(take.frame(principal.userId(), web));
  }

  @PostMapping("/api/codi/phone/take/act")
  @ResponseBody
  ResponseEntity<Map<String, Object>> act(@AuthenticationPrincipal AuthenticatedPrincipal principal, HttpServletRequest request,
      @RequestBody PhoneTake.Act act) {
    sameSite(request);
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(take.act(principal.userId(), act));
  }

  private void sameSite(HttpServletRequest request) {
    if (!origins.contains(Objects.toString(request.getHeader("Origin"), "")))
      throw new AccessDeniedException("코디 화면에서 다시 시도해 주세요.");
  }
}
