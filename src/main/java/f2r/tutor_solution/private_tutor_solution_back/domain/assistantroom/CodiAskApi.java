package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** 코디 「비서들에게 묻기」 패널(2초마다 조회)·넘기기 열림·👍👎·비서별 모음(원장 본인만). */
@RestController
@PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
@RequiredArgsConstructor
class CodiAskApi {
  static final String API = "/api/codi/ask";

  private final CodiAskAssistants asks;

  @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins = List.of();

  @GetMapping(API + "/{askId}")
  CodiAskAssistants.RunView view(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long askId,
      HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    return asks.view(owner, askId);
  }

  /** [지시 채우기]로 그 비서 앱을 열었음: 이 비서의 답을 기다린다. */
  @PostMapping(API + "/{askId}/handoff")
  CodiAskAssistants.RunView handoff(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long askId,
      @RequestBody AssistantRequest body, HttpServletRequest req, HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    sameOrigin(req);
    return asks.handoffOpened(owner, askId, body == null ? null : body.assistantId());
  }

  /** 답 카드 👍·👎. rating: UP·DOWN, 빈 값이면 지움. */
  @PostMapping(API + "/{askId}/rating")
  ResponseEntity<Void> rate(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long askId,
      @RequestBody RatingRequest body, HttpServletRequest req) {
    sameOrigin(req);
    asks.rate(owner, askId, body == null ? null : body.assistantId(), body == null ? null : body.rating());
    return ResponseEntity.noContent().build();
  }

  /** 비서별 모음(답 수·중앙값 초·답률·채택률·👍 비율). 공개용이 아니다. */
  @GetMapping(API + "/stats")
  CodiAskAssistants.StatsView stats(@AuthenticationPrincipal AuthenticatedPrincipal owner,
      @RequestParam(required = false) String category, HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    return asks.stats(owner, category);
  }

  record AssistantRequest(String assistantId) {}

  record RatingRequest(String assistantId, String rating) {}

  private void sameOrigin(HttpServletRequest req) {
    String origin = req.getHeader("Origin");
    if (origin == null || !origins.contains(origin))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
  }
}
