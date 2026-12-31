package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.service.WemadeRecentNoteService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** 위메이드방 「최근 소식」: 회원은 올라간 글을 보고, 관리자는 초안을 올리거나 지운다. */
@RestController
@RequestMapping("/api/wemade/notes")
@RequiredArgsConstructor
public class WemadeRecentNoteController {
  private final WemadeRecentNoteService notes;

  @GetMapping
  public ResponseEntity<Map<String, Object>> list(@AuthenticationPrincipal AuthenticatedPrincipal principal) {
    if (principal == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "login_required");
    return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "private, no-store").body(notes.view(admin(principal)));
  }

  @PostMapping("/{id}/publish")
  public Map<String, Object> publish(@AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable long id) {
    requireAdmin(principal);
    notes.publish(id);
    return Map.of("published", true);
  }

  @DeleteMapping("/{id}")
  public Map<String, Object> delete(@AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable long id) {
    requireAdmin(principal);
    notes.delete(id);
    return Map.of("deleted", true);
  }

  private static boolean admin(AuthenticatedPrincipal p) {
    return p != null && "ADMIN".equals(p.role());
  }

  private static void requireAdmin(AuthenticatedPrincipal p) {
    if (!admin(p)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "admin_only");
  }
}
