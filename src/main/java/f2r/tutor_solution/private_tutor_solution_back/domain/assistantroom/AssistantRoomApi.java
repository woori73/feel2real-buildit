package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** 코디 화면(/codi) 「비서방」: 원장이 방 목록·글을 보고, 「원장」으로 글을 쓰고, 방을 닫거나 지운다. */
@RestController
@RequestMapping(AssistantRoomApi.API)
@PreAuthorize("hasAnyRole('ADMIN','TUTOR')")
@RequiredArgsConstructor
class AssistantRoomApi {
  static final String API = "/api/dashboard/codi-agent/assistant-rooms";

  private final AssistantRoomService rooms;
  private final AssistantRoomLinks links;
  private final AssistantRoomAttachments attachments;

  @Value("${app.mcp.public-base-url:https://feel2real.co.kr}")
  private String base = "https://feel2real.co.kr";

  @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins = List.of();

  record Create(String title, String topic, String requestId) {}

  record Post(String requestId, String body, Long replyTo) {}

  record LinkRequest(String label) {}

  /** 새 링크. url은 이 응답에서 한 번만 보인다(서버는 토큰의 해시만 저장). */
  record IssuedLink(long linkId, String label, String url, String expiresAt) {}

  @GetMapping
  List<AssistantRoomService.RoomView> list(@AuthenticationPrincipal AuthenticatedPrincipal owner, HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    return rooms.list(owner, false);
  }

  @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
  AssistantRoomService.RoomView create(@AuthenticationPrincipal AuthenticatedPrincipal owner, @RequestBody Create body,
      HttpServletRequest req, HttpServletResponse res) {
    requireOrigin(req, res);
    return rooms.create(owner, body.title(), body.topic(), body.requestId());
  }

  /** 「내 비서방」: 사용자의 기본 방을 (없으면 만들어) 돌려준다. 여러 번 불러도 같은 방. */
  @PostMapping("/default")
  AssistantRoomService.RoomView ensureDefault(@AuthenticationPrincipal AuthenticatedPrincipal owner,
      HttpServletRequest req, HttpServletResponse res) {
    requireOrigin(req, res);
    return rooms.ensureDefault(owner);
  }

  @GetMapping("/{roomId}")
  AssistantRoomService.Transcript read(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long roomId,
      @RequestParam(required = false) Long after, HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    return rooms.read(owner, roomId, after);
  }

  /**
   * 최신 글부터 한 쪽(원장 지시 2026-12-14: 비서방을 열면 가장 최신 글이 먼저). 처음엔 최근 30개,
   * 「이전 글 더 보기」는 olderBeforePostId를 beforePostId로 넘긴다. 새 글 확인은 GET /{roomId}?after=(오래된 순)를 쓴다.
   */
  @GetMapping("/{roomId}/posts")
  AssistantRoomService.RecentPosts recent(@AuthenticationPrincipal AuthenticatedPrincipal owner,
      @PathVariable long roomId, @RequestParam(required = false) Long beforePostId,
      @RequestParam(required = false) Integer limit, HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    return rooms.recent(owner, roomId, beforePostId, limit);
  }

  @PostMapping(value = "/{roomId}/posts", consumes = MediaType.APPLICATION_JSON_VALUE)
  AssistantRoomService.PostView post(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long roomId,
      @RequestBody Post body, HttpServletRequest req, HttpServletResponse res) {
    requireOrigin(req, res);
    return rooms.postAsOwner(owner, roomId, body.requestId(), body.body(), body.replyTo());
  }

  @PostMapping("/{roomId}/close")
  AssistantRoomService.RoomView close(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long roomId,
      HttpServletRequest req, HttpServletResponse res) {
    requireOrigin(req, res);
    return rooms.close(owner, roomId);
  }

  /**
   * 글 첨부 내려받기(V1219, 원장만). 다른 계정의 방은 404, 보관 기간이 지났으면 410.
   * 브라우저가 열거나 실행하지 않게 항상 내려받기(octet-stream·nosniff·sandbox)로 준다.
   */
  @GetMapping("/{roomId}/attachments/{attachmentId}")
  ResponseEntity<byte[]> download(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long roomId,
      @PathVariable long attachmentId) throws IOException {
    var file = attachments.download(owner, roomId, attachmentId);
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .contentType(MediaType.APPLICATION_OCTET_STREAM)
        .header("X-Content-Type-Options", "nosniff")
        .header("Content-Security-Policy", "sandbox; default-src 'none'")
        .header("Content-Disposition", ContentDisposition.attachment()
            .filename(file.filename(), StandardCharsets.UTF_8).build().toString())
        .body(file.bytes());
  }

  @DeleteMapping("/{roomId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void delete(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long roomId,
      HttpServletRequest req, HttpServletResponse res) {
    requireOrigin(req, res);
    rooms.deleteRoom(owner, roomId);
  }

  @DeleteMapping("/{roomId}/posts/{postId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void deletePost(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long roomId,
      @PathVariable long postId, HttpServletRequest req, HttpServletResponse res) {
    requireOrigin(req, res);
    rooms.deletePost(owner, roomId, postId);
  }

  @PostMapping(value = "/{roomId}/links", consumes = MediaType.APPLICATION_JSON_VALUE)
  IssuedLink issueLink(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long roomId,
      @RequestBody LinkRequest body, HttpServletRequest req, HttpServletResponse res) {
    requireOrigin(req, res);
    return url(links.issue(owner, roomId, body.label()));
  }

  /** 「비서 링크 한 번에 만들기」: 피클·제미나이·그록 링크를 한 번에. 같은 이름의 이전 링크는 꺼진다. */
  @PostMapping("/{roomId}/links/defaults")
  List<IssuedLink> issueDefaultLinks(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long roomId,
      HttpServletRequest req, HttpServletResponse res) {
    requireOrigin(req, res);
    return links.issueDefaults(owner, roomId).stream().map(this::url).toList();
  }

  private IssuedLink url(AssistantRoomLinks.Issued issued) {
    return new IssuedLink(issued.linkId(), issued.label(), base + issued.path(), issued.expiresAt());
  }

  @GetMapping("/{roomId}/links")
  List<AssistantRoomLinks.LinkView> links(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long roomId,
      HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    return links.list(owner, roomId);
  }

  @DeleteMapping("/{roomId}/links/{linkId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void revokeLink(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long roomId,
      @PathVariable long linkId, HttpServletRequest req, HttpServletResponse res) {
    requireOrigin(req, res);
    links.revoke(owner, roomId, linkId);
  }

  private void requireOrigin(HttpServletRequest request, HttpServletResponse response) {
    response.setHeader("Cache-Control", "no-store");
    String origin = request.getHeader("Origin");
    if (origin == null || !origins.contains(origin))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "동일 출처 요청만 허용합니다.");
  }
}
