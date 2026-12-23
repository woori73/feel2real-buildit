package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.FileStorage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

/**
 * 비서방 글 첨부(V1219, 원장 결정 2026-12-12). 바깥 비서가 사이트에서 직접 내려받은 파일(카드·은행 내역 등)을 글에 붙여 F2R로 돌려준다.
 * 파일은 비공개 저장소에 둔다. 방 주인(원장)은 모두 받고, 이 방의 다른 비서는 문서(한글·워드·PDF 등)만 받는다({@link #shared}, 원장 지시 2026-12-23).
 * 엑셀·CSV·사진·영상·압축 파일은 장부·답안지처럼 개인정보가 들기 쉬워 다른 비서에게는 개수와 이름만 보인다.
 * 보관은 올린 뒤 30일. 글·방을 지우면 저장소 파일도 지운다.
 */
@Service
public class AssistantRoomAttachments {
  public static final Duration RETENTION = Duration.ofDays(30);
  /** 연결된 AI가 자기 글에 파일을 붙일 수 있는 시간(글을 올린 뒤). */
  static final Duration CONNECTOR_WINDOW = Duration.ofHours(24);

  /** 첨부 하나의 화면·도구용 정보. 파일 내용은 들어 있지 않다. available=false면 보관 기간이 지나 파일을 지운 것. */
  public record AttachmentView(long attachmentId, String filename, String contentType, long byteSize,
      boolean available, String expiresAt, boolean shared) {
    public AttachmentView(long attachmentId, String filename, String contentType, long byteSize, boolean available,
        String expiresAt) {
      this(attachmentId, filename, contentType, byteSize, available, expiresAt, false);
    }
  }

  /** 이 방의 모든 비서가 받을 수 있는 문서. */
  static final java.util.Set<String> SHARED_EXT = java.util.Set.of("hwpx", "hwp", "pdf", "doc", "docx", "ppt", "pptx", "txt", "md");
  /** 2026-12-23 0시(한국). 그전 파일은 「원장님만 내려받는다」고 안내하고 받은 것이라 열지 않는다. */
  static final LocalDateTime SHARED_SINCE = LocalDateTime.of(2026, 12, 22, 15, 0);

  static boolean shared(AssistantRoomAttachment a, LocalDateTime now) {
    return a.available(now) && !a.getCreatedAt().isBefore(SHARED_SINCE)
        && SHARED_EXT.contains(AssistantRoomFiles.ext(a.getFilename()));
  }

  /**
   * 원장이 받는 파일. postId·authorLabel은 어느 글(누가 올린)의 첨부인지(출처 표시용), postHint는 그 글 앞부분(120자) —
   * 「교습소 11월 카드매출」처럼 어느 사업체·기간 파일인지 코디가 가릴 단서.
   */
  public record Download(String filename, String contentType, byte[] bytes, String sha256, long postId,
      String authorLabel, String postHint) {
    public Download(String filename, String contentType, byte[] bytes, String sha256, long postId, String authorLabel) {
      this(filename, contentType, bytes, sha256, postId, authorLabel, null);
    }

    /** 「비서방 #12 · 피클」 같은 출처 표시. */
    public String origin() {
      return "비서방 #" + postId + (authorLabel == null || authorLabel.isBlank() ? "" : " · " + authorLabel);
    }

    @Override
    public String toString() {
      return "Download[" + filename + "]";
    }
  }

  private final AssistantRoomRepository rooms;
  private final AssistantRoomPostRepository posts;
  private final AssistantRoomAttachmentRepository attachments;
  private final FileStorage storage;
  private final Clock clock;

  @Autowired
  public AssistantRoomAttachments(AssistantRoomRepository rooms, AssistantRoomPostRepository posts,
      AssistantRoomAttachmentRepository attachments, FileStorage storage) {
    this(rooms, posts, attachments, storage, Clock.systemUTC());
  }

  AssistantRoomAttachments(AssistantRoomRepository rooms, AssistantRoomPostRepository posts,
      AssistantRoomAttachmentRepository attachments, FileStorage storage, Clock clock) {
    this.rooms = rooms;
    this.posts = posts;
    this.attachments = attachments;
    this.storage = storage;
    this.clock = clock;
  }

  /** 글 번호별 첨부 정보(올린 순). */
  Map<Long, List<AttachmentView>> views(Collection<Long> postIds) {
    var out = new LinkedHashMap<Long, List<AttachmentView>>();
    if (postIds.isEmpty()) return out;
    var now = now();
    for (var a : attachments.findByPostIdInOrderByIdAsc(postIds))
      out.computeIfAbsent(a.getPostId(), id -> new ArrayList<>()).add(view(a, now));
    return out;
  }

  /** 검사를 마친 파일들을 글에 붙인다. 글 하나에 모두 20개까지. 저장소 저장 뒤 행 저장이 실패하면 저장소 파일을 지운다. */
  List<AttachmentView> attach(AssistantRoom room, long postId, List<AssistantRoomFiles.Staged> files) throws IOException {
    if (attachments.countByPostId(postId) + files.size() > AssistantRoomFiles.MAX_PER_POST) throw AssistantRoomFiles.tooMany();
    var now = now();
    var saved = new ArrayList<AttachmentView>();
    for (var file : files) {
      String key;
      try (InputStream in = Files.newInputStream(file.path())) {
        key = storage.saveRaw(room.getOwnerUserId(),
            UUID.randomUUID() + "." + AssistantRoomFiles.ext(file.filename()), in, file.size());
      }
      try {
        var row = attachments.save(AssistantRoomAttachment.of(room.getId(), postId, file.filename(), file.contentType(),
            file.size(), file.sha256(), key, now, now.plus(RETENTION)));
        saved.add(view(row, now));
      } catch (RuntimeException e) {
        storage.deleteReported(key, "UNKNOWN");
        throw e;
      }
    }
    return saved;
  }

  /**
   * MCP로 연결한 AI가 파일을 올리기 전 확인: 원장의 열린 방, 그 AI가 24시간 안에 쓴 자기 글(연결 이름이 같음), 개수 20개 이내.
   * 돌려주는 값은 가린 파일 이름들.
   */
  @Transactional(readOnly = true)
  public List<String> checkConnectorUpload(AuthenticatedPrincipal owner, long roomId, long postId, String clientName,
      List<String> filenames) {
    var post = connectorPost(owner, roomId, postId, clientName);
    if (filenames.isEmpty() || attachments.countByPostId(post.getId()) + filenames.size() > AssistantRoomFiles.MAX_PER_POST)
      throw AssistantRoomFiles.tooMany();
    return filenames.stream().map(AssistantRoomFiles::filename).toList();
  }

  /** MCP로 연결한 AI가 올린 파일 하나를 받아 자기 글에 붙인다(올리기 열쇠를 쓸 때 다시 확인한다). */
  @Transactional
  public AttachmentView receiveFromConnector(AuthenticatedPrincipal owner, long roomId, long postId, String clientName,
      String filename, InputStream body) throws IOException {
    var post = connectorPost(owner, roomId, postId, clientName);
    var room = rooms.findById(post.getRoomId()).orElseThrow(AssistantRoomAttachments::missing);
    try (var staged = AssistantRoomFiles.stage(filename, body)) {
      return attach(room, post.getId(), List.of(staged)).getFirst();
    }
  }

  private AssistantRoomPost connectorPost(AuthenticatedPrincipal owner, long roomId, long postId, String clientName) {
    var room = rooms.findByIdAndOwnerUserId(roomId, AssistantRoomService.owner(owner)).orElseThrow(AssistantRoomAttachments::missing);
    if (!room.isOpen()) throw new ResponseStatusException(HttpStatus.CONFLICT, "닫힌 비서방에는 파일을 올릴 수 없습니다.");
    var post = posts.findByIdAndRoomId(postId, room.getId())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "글을 찾을 수 없습니다."));
    String client = clientName == null ? null : clientName.strip();
    if (client != null && client.length() > 200) client = client.substring(0, 200);
    if (!AssistantRoomPost.AuthorKind.AI_CONNECTOR.name().equals(post.getAuthorKind())
        || !Objects.equals(post.getMcpClientName(), client))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "내가 올린 글에만 파일을 붙일 수 있습니다. 먼저 assistant_room_post로 글을 올리세요.");
    if (post.getCreatedAt().isBefore(now().minus(CONNECTOR_WINDOW)))
      throw new ResponseStatusException(HttpStatus.CONFLICT, "글을 올린 지 24시간이 지났습니다. 새 글을 올리고 그 글에 붙이세요.");
    return post;
  }

  /** 방 주인(원장)만 파일을 받는다(원장 화면 내려받기·코디 대화 턴). 다른 계정의 방은 404, 보관 기간이 지났으면 410. */
  @Transactional(readOnly = true)
  public Download download(AuthenticatedPrincipal owner, long roomId, long attachmentId) throws IOException {
    var room = rooms.findByIdAndOwnerUserId(roomId, AssistantRoomService.owner(owner)).orElseThrow(AssistantRoomAttachments::missing);
    var a = attachments.findByIdAndRoomId(attachmentId, room.getId())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "첨부 파일을 찾을 수 없습니다."));
    if (!a.available(now()))
      throw new ResponseStatusException(HttpStatus.GONE, "보관 기간(30일)이 지나 파일을 지웠습니다. 비서에게 다시 받아 달라고 하세요.");
    if (a.getByteSize() > AssistantRoomFiles.MAX_BYTES)
      throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
          "10MB가 넘는 파일은 대화 첨부로 받지 않습니다. 비서방 화면에서 재생하거나 내려받으세요.");
    byte[] bytes = storage.readSingleLimited(a.getStorageKey(), "UNKNOWN", AssistantRoomFiles.MAX_BYTES);
    var post = posts.findById(a.getPostId());
    return new Download(a.getFilename(), a.getContentType(), bytes, a.getSha256(), a.getPostId(),
        post.map(AssistantRoomPost::getAuthorLabel).orElse(null), post.map(p -> hint(p.getBody())).orElse(null));
  }

  /** 흘려 보낼 첨부 하나(내용 없음). 파일 내용은 {@link #openRange(Stored, long, long)}로 필요한 구간만 연다. */
  public record Stored(long attachmentId, long roomId, long postId, String filename, String contentType, long size,
      String storageKey) {
    public boolean video() {
      return contentType != null && contentType.startsWith("video/");
    }

    @Override
    public String toString() {
      return "Stored[" + attachmentId + "]";
    }
  }

  /**
   * 방 주인(원장)이 받을 첨부의 정보(다른 계정의 방은 404, 보관 기간이 지났으면 410). 300MB 영상도 메모리에 올리지 않도록
   * 내용은 읽지 않고 저장 위치만 돌려준다 — 원장 화면 내려받기·재생(Range)과 영상 나누기가 쓴다.
   */
  @Transactional(readOnly = true)
  public Stored stored(AuthenticatedPrincipal owner, long roomId, long attachmentId) {
    var room = rooms.findByIdAndOwnerUserId(roomId, AssistantRoomService.owner(owner)).orElseThrow(AssistantRoomAttachments::missing);
    var a = attachments.findByIdAndRoomId(attachmentId, room.getId())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "첨부 파일을 찾을 수 없습니다."));
    if (!a.available(now()))
      throw new ResponseStatusException(HttpStatus.GONE, "보관 기간(30일)이 지나 파일을 지웠습니다. 비서에게 다시 받아 달라고 하세요.");
    return new Stored(a.getId(), a.getRoomId(), a.getPostId(), a.getFilename(), a.getContentType(), a.getByteSize(),
        a.getStorageKey());
  }

  /** 이 방의 비서가 받을 문서. 방이 다르거나 비서에게 열지 않은 파일이면 같은 404. */
  @Transactional(readOnly = true)
  public Stored sharedFile(long roomId, long attachmentId) {
    var a = attachments.findByIdAndRoomId(attachmentId, roomId).filter(row -> shared(row, now()))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "내려받을 수 있는 파일이 아닙니다."));
    return new Stored(a.getId(), a.getRoomId(), a.getPostId(), a.getFilename(), a.getContentType(), a.getByteSize(),
        a.getStorageKey());
  }

  /** 첨부의 [start, end] 구간(양끝 포함)을 저장소에서 흘려 읽는다. 호출자가 닫는다. */
  public InputStream openRange(Stored file, long start, long end) throws IOException {
    return storage.openRange(file.storageKey(), start, end);
  }

  /** 글 번호 없이 고른 후보 하나. 파일 내용은 들어 있지 않다. */
  public record Candidate(long roomId, long attachmentId, long postId, String authorLabel, String filename,
      String uploadedAt, String postHint) {}

  /** 한 번에 보여 줄 후보 수(「11·12월 둘 다」, 사업체 둘 × 두 달 같은 경우). */
  static final int MAX_CANDIDATES = 10;

  /**
   * 원장이 「비서방에 피클이 올린 카드매출 파일」처럼 글 번호 없이 말할 때 쓸 첨부를 찾는다.
   * 원장의 방(roomId가 있으면 그 방, 없으면 최근 방 30개)에서 아직 보관 중인 첨부를 최신순으로 보고, 작성자 이름(포함, 대소문자·띄어쓰기 무시)과
   * 파일 종류(spreadsheet·xlsx·xls·csv·pdf·image·video)에 맞는 가장 최근 글을 고른다. 돌려주는 목록은 그 글에서 맞는 파일들이다 —
   * 1개면 바로 쓰고, 여러 개면 코디가 글 앞부분·파일 이름으로 가리거나 원장에게 묻는다. all=true면 글을 가리지 않고 맞는 파일을
   * 최근 {@value #MAX_CANDIDATES}개까지 돌려준다(여러 파일을 한 번에 넣으라는 지시). 맞는 파일이 없으면 404.
   */
  @Transactional(readOnly = true)
  public List<Candidate> latestMatches(AuthenticatedPrincipal owner, Long roomId, String author, String fileType,
      boolean all) {
    long ownerId = AssistantRoomService.owner(owner);
    List<Long> roomIds = roomId != null
        ? rooms.findByIdAndOwnerUserId(roomId, ownerId).map(r -> List.of(r.getId())).orElseThrow(AssistantRoomAttachments::missing)
        : rooms.findTop30ByOwnerUserIdOrderByUpdatedAtDescIdDesc(ownerId).stream().map(AssistantRoom::getId).toList();
    if (roomIds.isEmpty()) throw noMatch();
    var now = now();
    var rows = attachments.findTop100ByRoomIdInAndStorageKeyIsNotNullOrderByIdDesc(roomIds).stream()
        .filter(a -> a.available(now) && typeMatches(a.getFilename(), fileType)).toList();
    var byId = new LinkedHashMap<Long, AssistantRoomPost>();
    for (var p : posts.findAllById(rows.stream().map(AssistantRoomAttachment::getPostId).distinct().toList()))
      byId.put(p.getId(), p);
    String wanted = squash(author);
    Long chosenPost = null;
    var out = new ArrayList<Candidate>();
    for (var a : rows) {
      var post = byId.get(a.getPostId());
      String label = post == null ? null : post.getAuthorLabel();
      if (!wanted.isEmpty() && !squash(label).contains(wanted)) continue;
      if (chosenPost == null) chosenPost = a.getPostId();
      if (!all && !chosenPost.equals(a.getPostId())) continue;
      if (out.size() >= MAX_CANDIDATES) break;
      out.add(new Candidate(a.getRoomId(), a.getId(), a.getPostId(), label, a.getFilename(),
          AssistantRoomService.kst(a.getCreatedAt()), post == null ? null : hint(post.getBody())));
    }
    if (out.isEmpty()) throw noMatch();
    return out.reversed();
  }

  /** 파일 종류 말을 확장자 묶음과 맞춘다. 비었으면 모두. 엑셀·표·장부류는 xlsx·xls·csv, 사진은 jpg·png. */
  static boolean typeMatches(String filename, String fileType) {
    String want = squash(fileType);
    if (want.isEmpty()) return true;
    String ext = AssistantRoomFiles.ext(filename);
    if (want.startsWith(".")) want = want.substring(1);
    return switch (want) {
      case "spreadsheet", "excel", "엑셀", "표", "sheet" -> List.of("xlsx", "xls", "csv").contains(ext);
      case "image", "photo", "사진", "이미지", "jpg", "jpeg" -> List.of("jpg", "jpeg", "png").contains(ext);
      case "video", "영상", "동영상" -> List.of("mp4", "mov", "webm").contains(ext);
      default -> want.equals(ext);
    };
  }

  /** 글 앞부분 120자(줄바꿈은 띄어쓰기로). */
  static String hint(String body) {
    if (body == null) return null;
    String flat = body.replaceAll("\\s+", " ").strip();
    return flat.length() <= 120 ? flat : flat.substring(0, 120) + "…";
  }

  private static String squash(String s) {
    return s == null ? "" : s.replaceAll("\\s+", "").toLowerCase(java.util.Locale.ROOT);
  }

  private static ResponseStatusException noMatch() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND,
        "맞는 첨부 파일이 없습니다. 비서방에 그 비서가 파일을 올렸는지 확인하세요.");
  }

  /** 글 하나를 지우기 전에 부른다. 행은 CASCADE로 지워지고, 저장소 파일은 커밋 뒤 지운다. */
  void discardForPost(long postId) {
    discard(attachments.findByPostIdOrderByIdAsc(postId));
  }

  /** 방을 지우기 전에 부른다. */
  void discardForRoom(long roomId) {
    discard(attachments.findByRoomId(roomId));
  }

  private void discard(List<AssistantRoomAttachment> rows) {
    var keys = rows.stream().map(AssistantRoomAttachment::getStorageKey).filter(Objects::nonNull).toList();
    if (keys.isEmpty()) return;
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override
        public void afterCommit() {
          keys.forEach(key -> storage.deleteReported(key, "UNKNOWN"));
        }
      });
    } else keys.forEach(key -> storage.deleteReported(key, "UNKNOWN"));
  }

  /** 보관 기간(30일)이 지난 첨부의 저장소 파일을 지운다. 행은 「기간 지남」 표시로 남긴다. */
  @Scheduled(fixedDelayString = "PT1H")
  @Transactional
  public void purgeExpired() {
    for (var a : attachments.findTop100ByExpiresAtBeforeAndStorageKeyIsNotNullOrderByExpiresAtAsc(now())) {
      if (storage.deleteReported(a.getStorageKey(), "UNKNOWN")) {
        a.expire();
        attachments.save(a);
      }
    }
  }

  private static AttachmentView view(AssistantRoomAttachment a, LocalDateTime now) {
    return new AttachmentView(a.getId(), a.getFilename(), a.getContentType(), a.getByteSize(), a.available(now),
        AssistantRoomService.kst(a.getExpiresAt()), shared(a, now));
  }

  LocalDateTime now() {
    return LocalDateTime.now(clock.withZone(ZoneOffset.UTC)).truncatedTo(ChronoUnit.MICROS);
  }

  private static ResponseStatusException missing() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, "비서방을 찾을 수 없습니다.");
  }
}
