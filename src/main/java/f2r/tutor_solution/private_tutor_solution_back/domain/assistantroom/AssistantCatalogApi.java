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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 코디 「비서 모으기」: 바깥 비서 목록과 [방에 초대](내 비서방 + 그 비서용 한 줄 지시문). */
@RestController
@RequestMapping(AssistantCatalogApi.API)
@PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
@RequiredArgsConstructor
class AssistantCatalogApi {
  static final String API = "/api/dashboard/codi-agent/assistant-catalog";

  private final AssistantCatalog catalog;
  private final AssistantInvites invites;

  @Value("${app.mcp.public-base-url:https://feel2real.co.kr}")
  private String base = "https://feel2real.co.kr";

  @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins = List.of();

  @GetMapping
  AssistantCatalog.View list(HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    return catalog.view();
  }

  /** 링크는 이 응답에서 한 번만 보인다(서버는 토큰 해시만 저장). */
  @PostMapping("/{assistantId}/invite")
  AssistantInvites.Invite invite(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable String assistantId,
      HttpServletRequest req, HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    String origin = req.getHeader("Origin");
    if (origin == null || !origins.contains(origin))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
    return invites.invite(owner, assistantId, base);
  }
}
