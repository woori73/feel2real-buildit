package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping(AssistantRoomApi.API)
@PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
@RequiredArgsConstructor
class AssistantRoomPhoneOwnerApi {
  private final AssistantRoomPhoneLinks phoneLinks;

  @Value("${app.mcp.public-base-url:https://feel2real.co.kr}")
  private String base = "https://feel2real.co.kr";
  @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins = List.of();

  record Request(String provider, List<String> packages, boolean confirmed) {}
  record Reply(long linkId, String label, String url, String expiresAt, boolean phoneControl) {}

  @PostMapping("/{roomId}/phone-links")
  Reply issue(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long roomId,
      @RequestBody Request body, HttpServletRequest req, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    String origin = req.getHeader("Origin");
    if (origin == null || !origins.contains(origin) || body == null || !body.confirmed())
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "원장님의 동일 출처 직접 승인이 필요합니다.");
    var link = phoneLinks.issue(owner, roomId, body.provider(), body.packages());
    return new Reply(link.linkId(), link.label(), base + link.path(), link.expiresAt(), true);
  }
}
