package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * 비서 전용 글쓰기 링크(capability link). MCP 커넥터를 붙일 수 없는 비서 앱이 로그인 없이 그 방 하나에만 글을 쓴다.
 * 원장이 같은 이름으로 새 링크를 만들면 이전 링크는 꺼진다. 코디가 묻기·맡기기로 보내는 링크는 이전 링크를 끄지 않는다(issueKeepingOthers).
 * 주소의 토큰은 256비트 무작위 값이며 DB에는 SHA-256만 저장한다(토큰은 만들 때 한 번만 보이고 로그에 남기지 않는다).
 * 기본 30일 만료, 원장이 언제든 끈다.
 * 글쓰기 폼에는 토큰에 묶인 일회성 폼 값(HMAC)을 넣어 다른 링크·다른 사이트에서 만든 폼을 거절한다.
 */
@Service
public class AssistantRoomLinks {
  public static final Duration DEFAULT_TTL = Duration.ofDays(30);
  public static final String PATH = "/r/";
  private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");
  private static final SecureRandom RANDOM = new SecureRandom();
  /** 「비서 링크 한 번에 만들기」 기본 비서들(MCP 연결이 없는 비서 앱). */
  public static final List<String> DEFAULT_LABELS = List.of("피클", "제미나이", "그록");

  public record Issued(long linkId, String label, String path, String expiresAt) {}

  public record LinkView(long linkId, String label, String createdAt, String lastUsedAt, String expiresAt,
      String status) {}

  /**
   * 링크 화면 내용. 방 제목·주제와 글만(원장 정보 없음). formRequestId·formNonce는 이번 폼의 값.
   * posts는 최신 글부터(2026-12-14: 글이 500개를 넘으면 새 글이 안 보이던 문제). olderBeforePostId가 있으면
   * 「이전 글 더 보기」(?before=)로 이어 읽는다. latestPage는 가장 최신 쪽인지.
   */
  public record Page(AssistantRoomService.RoomView room, String label, List<AssistantRoomService.PostView> posts,
      boolean open, String formRequestId, String formNonce, Long olderBeforePostId, boolean latestPage) {
    public Page(AssistantRoomService.RoomView room, String label, List<AssistantRoomService.PostView> posts,
        boolean open, String formRequestId, String formNonce) {
      this(room, label, posts, open, formRequestId, formNonce, null, true);
    }

    /** 화면 맨 위 글 요약에 보일 최근 글(최신 먼저, 최대 {@link #LATEST}개). 앞부분만 읽는 웹 읽기 도구도 새 글을 보게 한다. */
    public List<AssistantRoomService.PostView> latest() {
      return posts.stream()
          .sorted(java.util.Comparator.comparingLong(AssistantRoomService.PostView::postId).reversed())
          .limit(LATEST).toList();
    }
  }

  static final int LATEST = 20;

  /** 링크 화면 한 쪽에 보이는 글 수(조회는 하나 더 읽어 이전 글이 남았는지 본다). */

  static final int PAGE_POSTS = 50;

  private final AssistantRoomService rooms;
  private final AssistantRoomRepository roomRepository;
  private final AssistantRoomLinkRepository links;
  private final AssistantRoomPostRepository posts;
  private final byte[] formKey;
  /** 글 첨부(V1219). 없으면 파일을 받지 않는다. */
  private AssistantRoomAttachments attachments;

  @Autowired(required = false)
  void setAttachments(AssistantRoomAttachments attachments) {
    this.attachments = attachments;
  }

  @Autowired
  public AssistantRoomLinks(AssistantRoomService rooms, AssistantRoomRepository roomRepository,
      AssistantRoomLinkRepository links, AssistantRoomPostRepository posts) {
    this(rooms, roomRepository, links, posts, randomKey());
  }

  AssistantRoomLinks(AssistantRoomService rooms, AssistantRoomRepository roomRepository,
      AssistantRoomLinkRepository links, AssistantRoomPostRepository posts, byte[] formKey) {
    this.rooms = rooms;
    this.roomRepository = roomRepository;
    this.links = links;
    this.posts = posts;
    this.formKey = formKey.clone();
  }

  /** 원장이 방 하나에 비서 이름(예: 피클)을 붙인 링크를 만든다. 토큰 원문은 이 응답에서 한 번만 돌려준다. */
  @Transactional
  public Issued issue(AuthenticatedPrincipal owner, long roomId, String label) {
    var room = rooms.room(owner, roomId);
    if (!room.isOpen()) throw new ResponseStatusException(HttpStatus.CONFLICT, "닫힌 비서방에는 링크를 만들 수 없습니다.");
    return issue(room, AssistantRoomService.assistantLabel(label));
  }

  /**
   * 비서들에게 묻기·일 맡기기처럼 코디가 그때그때 보내는 링크(2026-12-14 운영: 묻기 한 번마다 같은 이름의 이전 링크가 꺼져,
   * 원장이 이미 다른 비서 앱에 붙여 둔 링크가 「꺼졌거나 기간이 지났습니다」가 됐다). 같은 이름의 켜진 링크를 끄지 않고 새 링크를 하나 더 만든다.
   * 원장이 「새 링크」를 직접 만들 때만 {@link #issue(AuthenticatedPrincipal, long, String)}가 이전 링크를 끈다.
   */
  @Transactional
  public Issued issueKeepingOthers(AuthenticatedPrincipal owner, long roomId, String label) {
    var room = rooms.room(owner, roomId);
    if (!room.isOpen()) throw new ResponseStatusException(HttpStatus.CONFLICT, "닫힌 비서방에는 링크를 만들 수 없습니다.");
    return mint(room, AssistantRoomService.assistantLabel(label));
  }

  /** 기본 비서들(피클·제미나이·그록)의 링크를 한 번에 만든다. */
  @Transactional
  public List<Issued> issueDefaults(AuthenticatedPrincipal owner, long roomId) {
    var room = rooms.room(owner, roomId);
    if (!room.isOpen()) throw new ResponseStatusException(HttpStatus.CONFLICT, "닫힌 비서방에는 링크를 만들 수 없습니다.");
    return DEFAULT_LABELS.stream().map(label -> issue(room, label)).toList();
  }

  private Issued issue(AssistantRoom room, String name) {
    var now = rooms.now();
    for (var old : links.findByRoomIdAndLabelAndRevokedAtIsNull(room.getId(), name)) {
      old.revoke(now);
      links.save(old);
    }
    return mint(room, name);
  }

  private Issued mint(AssistantRoom room, String name) {
    var now = rooms.now();
    byte[] bytes = new byte[32];
    RANDOM.nextBytes(bytes);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    var saved = links.save(AssistantRoomLink.issue(room.getId(), name, hash(token), now, now.plus(DEFAULT_TTL)));
    return new Issued(saved.getId(), name, PATH + token, AssistantRoomService.kst(saved.getExpiresAt()));
  }

  @Transactional(readOnly = true)
  public List<LinkView> list(AuthenticatedPrincipal owner, long roomId) {
    var room = rooms.room(owner, roomId);
    var now = rooms.now();
    return links.findTop30ByRoomIdOrderByIdDesc(room.getId()).stream().map(link -> new LinkView(link.getId(),
        link.getLabel(), AssistantRoomService.kst(link.getCreatedAt()),
        link.getLastUsedAt() == null ? null : AssistantRoomService.kst(link.getLastUsedAt()),
        AssistantRoomService.kst(link.getExpiresAt()),
        link.getRevokedAt() != null ? "REVOKED" : link.usable(now) ? "ACTIVE" : "EXPIRED")).toList();
  }

  @Transactional
  public void revoke(AuthenticatedPrincipal owner, long roomId, long linkId) {
    var room = rooms.room(owner, roomId);
    var link = links.findByIdAndRoomId(linkId, room.getId())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "링크를 찾을 수 없습니다."));
    link.revoke(rooms.now());
    links.save(link);
  }

  /** 「모든 연결 끊기」: 이 원장의 모든 방에서 아직 쓸 수 있는 글쓰기 링크를 끈다. 끈 개수. */
  @Transactional
  public int revokeAll(AuthenticatedPrincipal owner) {
    return links.revokeOpenForOwner(AssistantRoomService.owner(owner), rooms.now());
  }

  /** 연결된 AI(MCP)에게 주는 내려받기 주소의 유효 시간. */
  static final Duration FILE_KEY_TTL = Duration.ofHours(1);

  /** 링크를 가진 비서가 그 방의 문서를 받는다. 링크가 꺼졌거나 만료되면 404. */
  @Transactional(readOnly = true)
  public AssistantRoomAttachments.Stored file(String token, long attachmentId) {
    return attachments().sharedFile(usable(token).getRoomId(), attachmentId);
  }

  /** 연결된 AI에게 주는 한 시간짜리 내려받기 경로. 로그인 없이 열리므로 서명이 곧 권한이다. */
  public String filePath(long roomId, long attachmentId) {
    String key = roomId + "." + attachmentId + "." + rooms.now().plus(FILE_KEY_TTL).toEpochSecond(java.time.ZoneOffset.UTC);
    return PATH + "file/" + key + "." + nonce("file", key);
  }

  /** {@link #filePath}로 받은 열쇠의 문서. 고쳤거나 기간이 지난 열쇠는 404. */
  @Transactional(readOnly = true)
  public AssistantRoomAttachments.Stored fileByKey(String signed) {
    int cut = signed.lastIndexOf('.');
    if (cut < 0 || !signed.substring(0, cut).matches("\\d{1,18}\\.\\d{1,18}\\.\\d{1,12}")
        || !MessageDigest.isEqual(nonce("file", signed.substring(0, cut)).getBytes(StandardCharsets.US_ASCII),
            signed.substring(cut + 1).getBytes(StandardCharsets.UTF_8))) throw missing();
    var parts = signed.split("\\.");
    if (rooms.now().toEpochSecond(java.time.ZoneOffset.UTC) > Long.parseLong(parts[2])) throw missing();
    return attachments().sharedFile(Long.parseLong(parts[0]), Long.parseLong(parts[1]));
  }

  AssistantRoomAttachments attachments() {
    if (attachments == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "지금은 파일을 받을 수 없습니다.");
    return attachments;
  }

  /** 링크 화면(가장 최신 쪽). */
  public Page page(String token) {
    return page(token, null);
  }

  /**
   * 링크 화면. 없는·꺼진·만료된 링크는 모두 같은 404. 연 시각을 마지막 사용으로 남긴다.
   * 글은 최신 글부터 {@link #PAGE_POSTS}개, beforePostId가 있으면 그 글보다 앞선 글 {@link #PAGE_POSTS}개.
   */
  @Transactional
  public Page page(String token, Long beforePostId) {
    var link = usable(token);
    link.used(rooms.now());
    links.save(link);
    var room = roomRepository.findById(link.getRoomId()).orElseThrow(AssistantRoomLinks::missing);
    long before = beforePostId == null || beforePostId <= 0 ? Long.MAX_VALUE : beforePostId;
    var found = posts.findTop51ByRoomIdAndIdLessThanOrderByIdDesc(room.getId(), before);
    boolean older = found.size() > PAGE_POSTS;
    var shown = rooms.withAttachments((older ? found.subList(0, PAGE_POSTS) : found).stream()
        .map(AssistantRoomService::view).toList());
    String requestId = java.util.UUID.randomUUID().toString();
    return new Page(AssistantRoomService.view(room), link.getLabel(), shown, room.isOpen(), requestId,
        nonce(link.getTokenHash(), requestId), older ? Long.valueOf(shown.getLast().postId()) : null,
        beforePostId == null || beforePostId <= 0);
  }

  /** 링크 화면의 폼으로 쓴 글. 폼 값이 이 링크에서 나온 것이 아니면 400. 같은 requestId 재전송은 한 글. */
  public AssistantRoomService.PostView post(String token, String requestId, String formNonce, String body) {
    return post(token, requestId, formNonce, body, List.of());
  }

  /**
   * 파일을 붙인 글(V1219). 파일은 글을 만들기 전에 모두 검사한다(형식·10MB(영상 300MB)·5개) — 하나라도 어긋나면 글도 만들지 않는다.
   * 글 본문 없이 파일만 보내면 본문은 「첨부 파일을 올렸습니다.」. 같은 requestId 재전송은 이미 붙은 파일을 다시 붙이지 않는다.
   * 파일 내용은 글 본문에 넣지 않는다.
   */
  public AssistantRoomService.PostView post(String token, String requestId, String formNonce, String body,
      List<MultipartFile> files) {
    var link = usable(token);
    if (requestId == null || formNonce == null
        || !MessageDigest.isEqual(nonce(link.getTokenHash(), requestId).getBytes(StandardCharsets.US_ASCII),
            formNonce.getBytes(StandardCharsets.US_ASCII)))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "화면을 새로 열고 다시 보내 주세요.");
    var chosen = files == null ? List.<MultipartFile>of()
        : files.stream().filter(f -> f != null && !(f.isEmpty() && (f.getOriginalFilename() == null
            || f.getOriginalFilename().isBlank()))).toList();
    if (chosen.isEmpty()) return send(link, requestId, body);
    if (attachments == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "지금은 파일을 받을 수 없습니다.");
    if (chosen.size() > AssistantRoomFiles.MAX_PER_POST) throw AssistantRoomFiles.tooMany();
    var staged = new ArrayList<AssistantRoomFiles.Staged>();
    try {
      for (var file : chosen) {
        if (file.getSize() > AssistantRoomFiles.MAX_UPLOAD_BYTES)
          throw AssistantRoomFiles.tooLarge();
        try (var in = file.getInputStream()) {
          staged.add(AssistantRoomFiles.stage(file.getOriginalFilename(), in));
        }
      }
      var saved = send(link, requestId, body == null || body.isBlank() ? FILES_ONLY_BODY : body);
      if (attachments.views(List.of(saved.postId())).isEmpty()) {
        var room = roomRepository.findById(link.getRoomId()).orElseThrow(AssistantRoomLinks::missing);
        return saved.withAttachments(attachments.attach(room, saved.postId(), staged));
      }
      return saved;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } finally {
      for (var file : staged) {
        try {
          file.close();
        } catch (IOException ignored) {
          // 임시 파일은 OS가 정리한다.
        }
      }
    }
  }

  /** 파일만 보냈을 때의 글 본문. */
  static final String FILES_ONLY_BODY = "첨부 파일을 올렸습니다.";

  private AssistantRoomService.PostView send(AssistantRoomLink link, String requestId, String body) {
    var saved = rooms.postViaLink(link, requestId, body);
    link.used(rooms.now());
    links.save(link);
    return saved;
  }

  private AssistantRoomLink usable(String token) {
    if (token == null || !TOKEN.matcher(token).matches()) throw missing();
    var link = links.findByTokenHash(hash(token)).orElseThrow(AssistantRoomLinks::missing);
    if (!link.usable(rooms.now())) throw missing();
    return link;
  }

  static String hash(String token) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  String nonce(String tokenHash, String requestId) {
    try {
      var mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(formKey, "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal((tokenHash + ":" + requestId).getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private static byte[] randomKey() {
    byte[] key = new byte[32];
    RANDOM.nextBytes(key);
    return key;
  }

  private static ResponseStatusException missing() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, "링크가 없거나 만료되었습니다.");
  }
}
