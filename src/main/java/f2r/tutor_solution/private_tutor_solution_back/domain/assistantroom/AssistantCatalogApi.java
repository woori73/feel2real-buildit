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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
  private final AssistantMenu menu;
  private final AssistantLineup lineup;

  @Value("${app.mcp.public-base-url:https://feel2real.co.kr}")
  private String base = "https://feel2real.co.kr";

  @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins = List.of();

  @GetMapping
  AssistantCatalog.View list(HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    return catalog.view();
  }

  /** 사이드 메뉴 「권장 비서」: 목록 + 이 사용자의 활동 표시 + 코디 도우미 연결 여부. */
  @GetMapping("/mine")
  AssistantMenu.Mine mine(@AuthenticationPrincipal AuthenticatedPrincipal owner, HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    return menu.mine(owner);
  }

  /** 메뉴에서 설치 안 된 비서를 누름: 설치 길(코디 도우미·사용자)과 스토어 주소. 코디 도우미면 휴대폰 작업을 뒤에서 시작한다. */
  @PostMapping("/{assistantId}/install")
  AssistantMenu.InstallPlan install(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable String assistantId,
      HttpServletRequest req, HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    sameOrigin(req);
    return menu.install(owner, assistantId);
  }

  /** 링크로 읽기만 하는 비서(READ)의 답을 사용자가 붙여 넣고 눌렀을 때: 내 비서방에 「{방 이름} · 코디 전달」로 올린다. */
  @PostMapping("/{assistantId}/relay")
  AssistantRoomService.PostView relay(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable String assistantId,
      @RequestBody RelayRequest body, HttpServletRequest req, HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    sameOrigin(req);
    return invites.relay(owner, assistantId, body == null ? null : body.requestId(), body == null ? null : body.body());
  }

  record RelayRequest(String requestId, String body) {}

  private void sameOrigin(HttpServletRequest req) {
    String origin = req.getHeader("Origin");
    if (origin == null || !origins.contains(origin))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
  }

  /** 링크는 이 응답에서 한 번만 보인다(서버는 토큰 해시만 저장). */
  @PostMapping("/{assistantId}/invite")
  AssistantInvites.Invite invite(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable String assistantId,
      HttpServletRequest req, HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    sameOrigin(req);
    return menu.deliver(owner, invites.invite(owner, assistantId, base));
  }

  // ---------------------------------------------------------------- 비서 고르기 설정(원장 결정 2026-12-15)

  /** 설정 「비서」: 고정 비서 7곳 · 선택 비서(켜기/끄기) · 내가 추가한 비서. */
  @GetMapping("/lineup")
  AssistantLineup.View lineup(@AuthenticationPrincipal AuthenticatedPrincipal owner, HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    return lineup.view(owner.userId());
  }

  record SwitchRequest(Boolean enabled) {}

  @PutMapping("/lineup/optional/{assistantId}")
  AssistantLineup.View switchOptional(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable String assistantId,
      @RequestBody SwitchRequest body, HttpServletRequest req, HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    sameOrigin(req);
    if (body == null || body.enabled() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "enabled가 필요합니다.");
    return lineup.setOptional(owner.userId(), assistantId, body.enabled());
  }

  @PostMapping("/lineup/added")
  AssistantLineup.View addAssistant(@AuthenticationPrincipal AuthenticatedPrincipal owner,
      @RequestBody AssistantLineup.Form body, HttpServletRequest req, HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    sameOrigin(req);
    return lineup.add(owner.userId(), body);
  }

  @PutMapping("/lineup/added/{id}")
  AssistantLineup.View editAssistant(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable String id,
      @RequestBody AssistantLineup.Form body, HttpServletRequest req, HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    sameOrigin(req);
    return lineup.edit(owner.userId(), id, body);
  }

  /** 추가한 비서 지우기(물리 삭제). */
  @DeleteMapping("/lineup/added/{id}")
  AssistantLineup.View deleteAssistant(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable String id,
      HttpServletRequest req, HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    sameOrigin(req);
    return lineup.delete(owner.userId(), id);
  }
}
