package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRange;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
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
  private final AssistantRoomOwnerFiles ownerFiles;
  private final AssistantRoomVideoSplit videoSplit;

  @Value("${app.mcp.public-base-url:https://feel2real.co.kr}")
  private String base = "https://feel2real.co.kr";

  @Value("${buildit.unified-assistant.allowed-origins:http://localhost:8080,https://feel2real.co.kr}")
  private List<String> origins = List.of();

  record Create(String title, String topic, String requestId) {}

  record Post(String requestId, String body, Long replyTo) {}

  record LinkRequest(String label) {}

  record SplitRequest(Integer targetMb) {}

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
      @RequestParam(required = false) Long after, @RequestParam(required = false) Long before,
      @RequestParam(defaultValue = "false") boolean newest, HttpServletResponse res) {
    res.setHeader("Cache-Control", "no-store");
    return newest ? rooms.readNewest(owner, roomId, before) : rooms.read(owner, roomId, after);
  }

  @PostMapping(value = "/{roomId}/posts", consumes = MediaType.APPLICATION_JSON_VALUE)
  AssistantRoomService.PostView post(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long roomId,
      @RequestBody Post body, HttpServletRequest req, HttpServletResponse res) {
    requireOrigin(req, res);
    return rooms.postAsOwner(owner, roomId, body.requestId(), body.body(), body.replyTo());
  }

  /**
   * 원장 글 + 파일(원장 결정 2026-12-14, 코디 앱 비서방 📎 첨부). multipart: requestId·body·replyTo·files(0~5개).
   * 파일 종류는 가리지 않고 하나 300MB까지. 하나라도 어긋나면 글도 만들지 않는다.
   */
  @PostMapping(value = "/{roomId}/posts", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  AssistantRoomService.PostView postWithFiles(@AuthenticationPrincipal AuthenticatedPrincipal owner,
      @PathVariable long roomId, @RequestParam(required = false) String requestId,
      @RequestParam(required = false) String body, @RequestParam(required = false) Long replyTo,
      @RequestParam(name = "files", required = false) List<MultipartFile> files, HttpServletRequest req,
      HttpServletResponse res) {
    requireOrigin(req, res);
    return ownerFiles.post(owner, roomId, requestId, body, replyTo, files);
  }

  /** 원장이 쓴 글에 파일을 더 붙인다(큰 영상 여러 개를 요청 여러 번에 나눠 보낼 때). 글 하나에 모두 5개까지. */
  @PostMapping(value = "/{roomId}/posts/{postId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  List<AssistantRoomAttachments.AttachmentView> attachToPost(@AuthenticationPrincipal AuthenticatedPrincipal owner,
      @PathVariable long roomId, @PathVariable long postId,
      @RequestParam(name = "files", required = false) List<MultipartFile> files, HttpServletRequest req,
      HttpServletResponse res) {
    requireOrigin(req, res);
    return ownerFiles.attach(owner, roomId, postId, files);
  }

  /** 영상 첨부를 targetMb(기본 30, 5~100) 이하 조각으로 나눠 같은 방의 새 글에 붙인다. ffmpeg가 없으면 503. */
  @PostMapping("/{roomId}/attachments/{attachmentId}/split")
  AssistantRoomVideoSplit.Result split(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long roomId,
      @PathVariable long attachmentId, @RequestBody(required = false) SplitRequest body, HttpServletRequest req,
      HttpServletResponse res) {
    requireOrigin(req, res);
    return videoSplit.split(owner, roomId, attachmentId, body == null ? null : body.targetMb());
  }

  @PostMapping("/{roomId}/close")
  AssistantRoomService.RoomView close(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long roomId,
      HttpServletRequest req, HttpServletResponse res) {
    requireOrigin(req, res);
    return rooms.close(owner, roomId);
  }

  /**
   * 글 첨부 내려받기·재생(V1219, 원장만). 다른 계정의 방은 404, 보관 기간이 지났으면 410.
   * 저장소에서 흘려 보낸다(300MB 영상도 메모리에 올리지 않음). Range(한 구간)를 받으면 206으로 그 구간만 준다 — 휴대폰 영상 재생용.
   * 영상은 &lt;video&gt;가 재생하도록 제 형식·inline으로(download=true면 내려받기), 그 밖은 항상 내려받기(octet-stream)로 준다.
   * 모두 nosniff·sandbox·no-store.
   */
  @GetMapping("/{roomId}/attachments/{attachmentId}")
  void download(@AuthenticationPrincipal AuthenticatedPrincipal owner, @PathVariable long roomId,
      @PathVariable long attachmentId, @RequestParam(defaultValue = "false") boolean download,
      @RequestHeader(value = HttpHeaders.RANGE, required = false) String range, HttpServletResponse response)
      throws IOException {
    var file = attachments.stored(owner, roomId, attachmentId);
    send(attachments, file, file.video() && !download, range, response);
  }

  /** 파일을 저장소에서 흘려 보낸다. inline이면 제 형식으로 화면에, 아니면 내려받기로 준다. */
  static void send(AssistantRoomAttachments attachments, AssistantRoomAttachments.Stored file, boolean inline, String range,
      HttpServletResponse response) throws IOException {
    response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
    response.setHeader("X-Content-Type-Options", "nosniff");
    response.setHeader("Content-Security-Policy", "sandbox; default-src 'none'");
    response.setHeader(HttpHeaders.ACCEPT_RANGES, "bytes");
    long[] window = window(range, file.size());
    if (window == null) {
      response.setStatus(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE.value());
      response.setHeader(HttpHeaders.CONTENT_RANGE, "bytes */" + file.size());
      return;
    }
    response.setContentType(inline ? file.contentType() : MediaType.APPLICATION_OCTET_STREAM_VALUE);
    response.setHeader(HttpHeaders.CONTENT_DISPOSITION, (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
        .filename(file.filename(), StandardCharsets.UTF_8).build().toString());
    long length = window[1] - window[0] + 1;
    response.setContentLengthLong(length);
    if (range != null) {
      response.setStatus(HttpStatus.PARTIAL_CONTENT.value());
      response.setHeader(HttpHeaders.CONTENT_RANGE, "bytes " + window[0] + "-" + window[1] + "/" + file.size());
    }
    try (InputStream in = attachments.openRange(file, window[0], window[1])) {
      var out = response.getOutputStream();
      byte[] buffer = new byte[65536];
      long remaining = length;
      while (remaining > 0) {
        int n = in.read(buffer, 0, (int) Math.min(buffer.length, remaining));
        if (n < 0) break;
        out.write(buffer, 0, n);
        remaining -= n;
      }
      response.flushBuffer();
    }
  }

  /**
   * 보낼 구간 [start, end]. Range가 없으면 전체, 「bytes=a-b」「bytes=a-」「bytes=-n」 한 구간만 받는다. 맞지 않는 구간이면 null(416).
   */
  static long[] window(String range, long size) {
    if (range == null || range.isBlank()) return new long[] {0, Math.max(0, size - 1)};
    try {
      var ranges = HttpRange.parseRanges(range);
      if (ranges.size() != 1 || size <= 0) return null;
      long start = ranges.getFirst().getRangeStart(size);
      long end = ranges.getFirst().getRangeEnd(size);
      if (start < 0 || start >= size || end < start) return null;
      return new long[] {start, end};
    } catch (IllegalArgumentException invalid) {
      return null;
    }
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
