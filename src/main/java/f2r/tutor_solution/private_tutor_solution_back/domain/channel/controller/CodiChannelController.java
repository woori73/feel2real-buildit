package f2r.tutor_solution.private_tutor_solution_back.domain.channel.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.config.ChannelProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPost;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.service.ChannelAccountService;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.service.ChannelHomepageEvents;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.service.ChannelInsightsService;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.service.ChannelPipeline;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.service.ChannelScheduleService;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * 코디 채널 관리 API(원장·관리자). 코디 앱 카드와 코디 MCP 도구(McpChannelTools)가 같은 서비스를 쓴다.
 * 기능 스위치(app.codi-channel.enabled)가 꺼져 있으면 503. 계정 연결은 계정 주인이 Google/Meta 화면에서 직접 한다.
 */
@RestController
@RequestMapping("/api/codi/channel")
public class CodiChannelController {

  private final ChannelProperties properties;
  private final ChannelAccountService accounts;
  private final ChannelScheduleService schedules;
  private final ChannelPipeline pipeline;
  private final ChannelInsightsService insights;
  private final ChannelHomepageEvents homepage;

  public CodiChannelController(ChannelProperties properties, ChannelAccountService accounts, ChannelScheduleService schedules,
      ChannelPipeline pipeline, ChannelInsightsService insights, ChannelHomepageEvents homepage) {
    this.properties = properties;
    this.accounts = accounts;
    this.schedules = schedules;
    this.pipeline = pipeline;
    this.insights = insights;
    this.homepage = homepage;
  }

  // ---- 홈페이지 게시 이벤트(세션 D) ----

  /** 홈페이지 게시 화면이 「인스타·유튜브에도 함께 올리기」 체크 기본값을 묻는다. */
  @GetMapping("/homepage/cross-post")
  public Map<String, Object> crossPostDefault(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return homepage.crossPostDefault(owner(p));
  }

  /** 홈페이지 게시 완료 이벤트. 같은 eventId는 한 번만 처리. */
  @PostMapping("/events/homepage-published")
  public Map<String, Object> homepagePublished(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestBody Map<String, Object> body) {
    String kind = ChannelRequests.str(body, "kind");
    var platforms = body.get("platforms") == null ? null
        : ChannelRequests.spec(Map.of("platforms", body.get("platforms"))).platforms();
    return homepage.onPublished(owner(p), new ChannelHomepageEvents.Published(ChannelRequests.str(body, "eventId"),
        kind == null ? null : ChannelHomepageEvents.Kind.valueOf(kind.trim().toUpperCase()),
        ChannelRequests.str(body, "title"), ChannelRequests.str(body, "summary"), ChannelRequests.str(body, "url"),
        ChannelRequests.str(body, "lectureJobId"), !Boolean.FALSE.equals(ChannelRequests.bool(body, "crossPost")), platforms));
  }

  // ---- 상태·계정 ----

  @GetMapping("/status")
  public Map<String, Object> status(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    Long owner = owner(p);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("accounts", accounts.views(owner));
    out.put("schedules", schedules.list(owner).stream().map(ChannelScheduleService::view).toList());
    out.put("reviewCount", pipeline.list(owner, ChannelPost.Status.REVIEW).size());
    out.put("replyDraftCount", insights.drafts(owner).size());
    insights.latest(owner).ifPresent(r -> out.put("latestReport", ChannelInsightsService.view(r)));
    return out;
  }

  @PostMapping("/accounts/{platform}/connect")
  public Map<String, Object> connect(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String platform) {
    ChannelPlatform pf = ChannelPlatform.parse(platform);
    return Map.of("authorizeUrl", accounts.authorizeUrl(owner(p), pf),
        "message", pf.label() + " 계정 주인이 이 주소를 열어 직접 로그인·동의해 주세요. 코디는 비밀번호를 받지 않습니다.");
  }

  /** Google/Meta가 돌려보내는 주소. 로그인한 같은 원장 브라우저에서 열리고, state 서명으로 주인·채널을 확인한다. */
  @GetMapping("/oauth/{platform}/callback")
  public ResponseEntity<Void> callback(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String platform,
      @RequestParam(required = false) String code, @RequestParam(required = false) String state,
      @RequestParam(required = false) String error) {
    ChannelPlatform pf = ChannelPlatform.parse(platform);
    String result;
    if (error != null || code == null) {
      result = "denied";
    } else {
      try {
        accounts.connect(pf, state, code, owner(p));
        result = "connected";
      } catch (RuntimeException e) {
        result = "failed";
      }
    }
    return ResponseEntity.status(HttpStatus.FOUND)
        .location(URI.create("/codi?channel=" + pf.name().toLowerCase() + "-" + result)).build();
  }

  @DeleteMapping("/accounts/{platform}")
  public Map<String, Object> disconnect(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable String platform) {
    accounts.disconnect(owner(p), ChannelPlatform.parse(platform));
    return Map.of("accounts", accounts.views(owner(p)));
  }

  // ---- 예약 ----

  /** 말 한마디 → 초안(저장 안 함). */
  @PostMapping("/schedules/draft")
  public Map<String, Object> draft(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody Map<String, Object> body) {
    Long owner = owner(p);
    if (body.get("text") != null) return schedules.draftFromText(owner, String.valueOf(body.get("text")));
    return schedules.draft(owner, ChannelRequests.spec(body));
  }

  @PostMapping("/schedules")
  public Map<String, Object> create(@AuthenticationPrincipal AuthenticatedPrincipal p, @RequestBody Map<String, Object> body) {
    var s = schedules.create(owner(p), ChannelRequests.spec(body), ChannelRequests.str(body, "confirmToken"));
    Map<String, Object> out = ChannelScheduleService.view(s);
    out.put("message", "예약했습니다. 회차마다 미리보기 카드를 보여 드리고 「올려」라고 하시면 올립니다.");
    return out;
  }

  @GetMapping("/schedules")
  public List<Map<String, Object>> schedules(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return schedules.list(owner(p)).stream().map(ChannelScheduleService::view).toList();
  }

  /** 켜기/끄기·자동 발행 토글(기본 꺼짐)·요일·시각·주제·채널 바꾸기. */
  @PatchMapping("/schedules/{id}")
  public Map<String, Object> update(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long id,
      @RequestBody Map<String, Object> body) {
    var s = schedules.update(owner(p), id, ChannelRequests.bool(body, "enabled"), ChannelRequests.bool(body, "autoPublish"),
        ChannelRequests.patch(body));
    return ChannelScheduleService.view(s);
  }

  @DeleteMapping("/schedules/{id}")
  public Map<String, Object> delete(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long id) {
    schedules.delete(owner(p), id);
    return Map.of("deleted", id);
  }

  @PostMapping("/schedules/{id}/run-now")
  public List<Map<String, Object>> runNow(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long id) {
    Long owner = owner(p);
    return pipeline.runNow(owner, schedules.requireOwn(owner, id)).stream().map(pipeline::card).toList();
  }

  // ---- 게시물(미리보기 카드) ----

  @GetMapping("/posts")
  public List<Map<String, Object>> posts(@AuthenticationPrincipal AuthenticatedPrincipal p,
      @RequestParam(required = false) String status) {
    ChannelPost.Status st = status == null || status.isBlank() ? null : ChannelPost.Status.valueOf(status.trim().toUpperCase());
    return pipeline.list(owner(p), st).stream().map(pipeline::card).toList();
  }

  @GetMapping("/posts/{id}")
  public Map<String, Object> post(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long id) {
    return pipeline.card(pipeline.requireOwn(owner(p), id));
  }

  @PatchMapping("/posts/{id}")
  public Map<String, Object> edit(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long id,
      @RequestBody Map<String, Object> body) {
    return pipeline.card(pipeline.edit(owner(p), id, ChannelRequests.str(body, "title"), ChannelRequests.str(body, "description"),
        ChannelRequests.str(body, "hashtags")));
  }

  /** 원장 「올려」: confirmToken 없이 → 카드, 카드의 confirmToken으로 → 승인(발행 시작). */
  @PostMapping("/posts/{id}/approve")
  public Map<String, Object> approve(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long id,
      @RequestBody(required = false) Map<String, Object> body) {
    return pipeline.approve(owner(p), id, body == null ? null : ChannelRequests.str(body, "confirmToken"));
  }

  @PostMapping("/posts/{id}/discard")
  public Map<String, Object> discard(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long id) {
    return pipeline.card(pipeline.discard(owner(p), id));
  }

  @PostMapping("/posts/{id}/attach-lecture")
  public Map<String, Object> attach(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long id,
      @RequestBody Map<String, Object> body) {
    return pipeline.card(pipeline.attachLecture(owner(p), id, ChannelRequests.str(body, "lectureJobId")));
  }

  // ---- 관리: 주간 보고·답글 ----

  @GetMapping("/reports/latest")
  public Map<String, Object> latestReport(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return insights.latest(owner(p)).map(ChannelInsightsService::view)
        .orElse(Map.of("text", "아직 보고가 없습니다. 영상을 올리면 매주 월요일 아침에 정리해 드립니다."));
  }

  @PostMapping("/reports/refresh")
  public Map<String, Object> refreshReport(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return ChannelInsightsService.view(insights.refresh(owner(p)));
  }

  @GetMapping("/replies")
  public List<Map<String, Object>> replies(@AuthenticationPrincipal AuthenticatedPrincipal p) {
    return insights.drafts(owner(p)).stream().map(insights::replyView).toList();
  }

  @PatchMapping("/replies/{id}")
  public Map<String, Object> editReply(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long id,
      @RequestBody Map<String, Object> body) {
    return insights.replyView(insights.editReply(owner(p), id, ChannelRequests.str(body, "reply")));
  }

  @PostMapping("/replies/{id}/approve")
  public Map<String, Object> approveReply(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long id,
      @RequestBody(required = false) Map<String, Object> body) {
    return insights.approveReply(owner(p), id, body == null ? null : ChannelRequests.str(body, "confirmToken"));
  }

  @PostMapping("/replies/{id}/discard")
  public Map<String, Object> discardReply(@AuthenticationPrincipal AuthenticatedPrincipal p, @PathVariable Long id) {
    return insights.replyView(insights.discardReply(owner(p), id));
  }

  // ----

  private Long owner(AuthenticatedPrincipal p) {
    if (!properties.isEnabled()) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "코디 채널 관리 기능이 꺼져 있습니다(시연 준비 중).");
    }
    if (p == null || !("TUTOR".equals(p.role()) || "ADMIN".equals(p.role()))) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "학원 원장·관리자만 쓸 수 있습니다.");
    }
    return p.userId();
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException e) {
    return ResponseEntity.badRequest().body(Map.of("error", String.valueOf(e.getMessage())));
  }

  @ExceptionHandler(IllegalStateException.class)
  public ResponseEntity<Map<String, String>> conflict(IllegalStateException e) {
    return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", String.valueOf(e.getMessage())));
  }
}
