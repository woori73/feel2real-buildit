package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * 비서방: 원장이 F2R에 연결한 외부 AI 비서들이 글을 올리고 서로 읽는 방(원장 지시 2026-12-10).
 * 방은 원장 계정 단위이며 다른 계정의 방은 없는 것처럼 404로 답한다.
 * 글 본문은 저장 전에 열쇠·전화번호·이메일 형태를 가린다. 글은 고치지 않는다.
 */
@Service
public class AssistantRoomService {
  public static final int BODY_LIMIT = 4000;
  public static final int TITLE_LIMIT = 100;
  public static final int TOPIC_LIMIT = 1000;
  public static final int LABEL_LIMIT = 20;
  public static final int PAGE = 50;
  public static final String OWNER_LABEL = "원장";
  public static final String CODI_LABEL = "코디";
  /** 사용자마다 하나씩 저절로 생기는 기본 방 이름과 주제. */
  public static final String DEFAULT_TITLE = "내 비서방";
  public static final String DEFAULT_TOPIC = "코디와 내가 부른 비서들이 함께 일을 나누고 결과를 모으는 방";
  /** 코디가 대신 올린 다른 비서의 글 이름 뒤에 붙는 표시. */
  public static final String RELAY_SUFFIX = " · 코디 전달";
  /** 비서 전용 글쓰기 링크 하나가 한 시간에 올릴 수 있는 글 수. */
  public static final int LINK_POSTS_PER_HOUR = 10;

  private static final Set<String> ROLES = Set.of("TUTOR", "ADMIN");
  private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}\\u2028\\u2029]");
  /** AI 이름 대조용 계열. 라벨과 연결 이름이 서로 다른 계열이면 다른 AI를 사칭한 것으로 본다. */
  private static final Map<String, Pattern> FAMILIES = familyPatterns();

  public record RoomView(long roomId, String title, String topic, String status, String createdAt,
      String updatedAt) {}

  /** attachments: 글에 붙은 파일 정보(V1219, 내용 없음). 첨부가 없으면 빈 목록. */
  public record PostView(long postId, String authorLabel, String authorKind, String mcpClientName,
      String body, Long replyTo, String createdAt, List<AssistantRoomAttachments.AttachmentView> attachments) {
    public PostView {
      attachments = attachments == null ? List.of() : List.copyOf(attachments);
    }

    public PostView(long postId, String authorLabel, String authorKind, String mcpClientName, String body, Long replyTo,
        String createdAt) {
      this(postId, authorLabel, authorKind, mcpClientName, body, replyTo, createdAt, List.of());
    }

    PostView withBody(String text) {
      return new PostView(postId, authorLabel, authorKind, mcpClientName, text, replyTo, createdAt, attachments);
    }

    PostView withAttachments(List<AssistantRoomAttachments.AttachmentView> files) {
      return new PostView(postId, authorLabel, authorKind, mcpClientName, body, replyTo, createdAt, files);
    }
  }

  public record Transcript(RoomView room, List<PostView> posts, boolean hasMore, Long nextAfterPostId) {}

  public record PostRequest(String requestId, String authorLabel, String body, Long replyTo) {}

  private final AssistantRoomRepository rooms;
  private final AssistantRoomPostRepository posts;
  private final Clock clock;
  /** 글 첨부(V1219). 단위 테스트처럼 없으면 첨부 없이 동작한다. */
  private AssistantRoomAttachments attachments;

  @Autowired(required = false)
  void setAttachments(AssistantRoomAttachments attachments) {
    this.attachments = attachments;
  }

  /** 새 글 알림(맡긴 일 판이 답글을 찾아 완료로 바꾼다). 없으면 알리지 않는다. */
  private org.springframework.context.ApplicationEventPublisher events;

  @Autowired(required = false)
  void setEvents(org.springframework.context.ApplicationEventPublisher events) {
    this.events = events;
  }

  /** 기본 방 옮기기를 한 트랜잭션으로 묶는다. 단위 테스트처럼 없으면 그대로 실행한다. */
  private org.springframework.transaction.support.TransactionTemplate transactions;

  @Autowired(required = false)
  void setTransactions(org.springframework.transaction.PlatformTransactionManager manager) {
    this.transactions = manager == null ? null : new org.springframework.transaction.support.TransactionTemplate(manager);
  }

  /** 방을 닫을 때 그 방의 글쓰기 링크를 끈다. 단위 테스트처럼 없으면 끄지 않는다. */
  private AssistantRoomLinkRepository links;

  @Autowired(required = false)
  void setLinks(AssistantRoomLinkRepository links) {
    this.links = links;
  }

  /** 학생 이름 가리기용 학원 명단. 단위 테스트처럼 없으면 이름은 가리지 않는다. */
  private AssistantRoomRoster roster;

  @Autowired(required = false)
  void setRoster(AssistantRoomRoster roster) {
    this.roster = roster;
  }

  @Autowired
  public AssistantRoomService(AssistantRoomRepository rooms, AssistantRoomPostRepository posts) {
    this(rooms, posts, Clock.systemUTC());
  }

  AssistantRoomService(AssistantRoomRepository rooms, AssistantRoomPostRepository posts, Clock clock) {
    this.rooms = rooms;
    this.posts = posts;
    this.clock = clock;
  }

  /** 방 목록(최근 활동 순, 최대 30개). openOnly면 열린 방만. */
  @Transactional(readOnly = true)
  public List<RoomView> list(AuthenticatedPrincipal owner, boolean openOnly) {
    long user = owner(owner);
    var found = openOnly
        ? rooms.findTop30ByOwnerUserIdAndStatusOrderByUpdatedAtDescIdDesc(user, AssistantRoom.Status.OPEN.name())
        : rooms.findTop30ByOwnerUserIdOrderByUpdatedAtDescIdDesc(user);
    return found.stream().map(AssistantRoomService::view).toList();
  }

  /** 방 만들기. requestId(UUID)를 주면 같은 요청의 재시도는 같은 방을 돌려준다. */
  @Transactional
  public RoomView create(AuthenticatedPrincipal owner, String title, String topic, String requestId) {
    long user = owner(owner);
    var names = rosterNames(user);
    String cleanTitle = McpRedaction.maskNames(clean(title, TITLE_LIMIT, "방 이름", false), names);
    String cleanTopic = topic == null || topic.isBlank() ? ""
        : McpRedaction.maskNames(clean(topic, TOPIC_LIMIT, "주제", true), names);
    String request = requestId == null || requestId.isBlank() ? null : requestId(requestId);
    if (request != null) {
      var existing = rooms.findByOwnerUserIdAndRequestId(user, request);
      if (existing.isPresent()) {
        var room = existing.get();
        if (!room.getTitle().equals(cleanTitle) || !room.getTopic().equals(cleanTopic))
          throw new ResponseStatusException(HttpStatus.CONFLICT, "같은 요청 ID에 다른 방이 있습니다.");
        return view(room);
      }
    }
    return view(rooms.save(AssistantRoom.open(user, cleanTitle, cleanTopic, request, now())));
  }

  /**
   * 사용자마다 하나뿐인 기본 방(원장 지시 2026-12-12). 처음 필요할 때(코디가 바깥 비서에게 일을 넘기거나 사용자가 ☰ 「비서방」을 열 때)
   * 정하고, 다시 불러도 같은 방을 돌려준다. 사용자별 고정 요청 ID(이름 기반 UUID)와 (owner_user_id, request_id) 유일 키로
   * 동시에 두 번 불려도 기본 방은 하나다. 원장이 닫은 기본 방은 닫힌 채로 돌려준다(코디가 방 목록을 볼 때 저절로 다시 열지 않는다 —
   * 다시 쓰려면 원장이 지우고 새로 정한다). 지우면 다음에 새로 정한다.
   * <p>이미 쓰던 열린 방이 있으면 새 빈 방을 만들지 않고 가장 최근에 활동한 열린 방을 기본 방으로 삼는다(이름은 그대로).
   * 앞선 버전이 쓰던 방을 두고 빈 「내 비서방」을 만든 사용자는, 그 빈 방을 닫고 글이 있는 가장 최근 방으로 기본 방을 옮긴다
   * (마이그레이션 없이 다음 열기에 고쳐진다. 빈 방은 지우지 않는다).
   * <p>동시 충돌을 잡아 이미 정해진 방을 돌려주도록 바깥 트랜잭션을 두지 않는다(바꾸기 한 번이 한 트랜잭션).
   */
  public RoomView ensureDefault(AuthenticatedPrincipal owner) {
    long user = owner(owner);
    String request = defaultRequestId(user);
    var existing = rooms.findByOwnerUserIdAndRequestId(user, request);
    if (existing.isPresent()) {
      var room = existing.get();
      var moved = emptyAutoRoom(room) ? activeRoomWithPosts(user, room.getId()) : java.util.Optional.<AssistantRoom>empty();
      if (moved.isPresent()) return switchDefault(user, request, room, moved.get());
      return view(room);
    }
    var open = rooms.findTop30ByOwnerUserIdAndStatusOrderByUpdatedAtDescIdDesc(user, AssistantRoom.Status.OPEN.name());
    try {
      if (!open.isEmpty()) {
        var adopted = open.getFirst();
        return view(inTransaction(() -> {
          adopted.assignRequestId(request);
          return rooms.saveAndFlush(adopted);
        }));
      }
      return view(rooms.saveAndFlush(AssistantRoom.open(user, DEFAULT_TITLE, DEFAULT_TOPIC, request, now())));
    } catch (DataIntegrityViolationException race) {
      return view(rooms.findByOwnerUserIdAndRequestId(user, request).orElseThrow(() -> race));
    }
  }

  /** 앞선 버전이 저절로 만든 빈 기본 방인가(이름·주제가 기본값 그대로이고 글이 하나도 없다). */
  private boolean emptyAutoRoom(AssistantRoom room) {
    return DEFAULT_TITLE.equals(room.getTitle()) && DEFAULT_TOPIC.equals(room.getTopic())
        && !posts.existsByRoomId(room.getId());
  }

  /** 기본 방이 아닌 열린 방 가운데 글이 있는 가장 최근 활동 방. */
  private java.util.Optional<AssistantRoom> activeRoomWithPosts(long user, long defaultRoomId) {
    return rooms.findTop30ByOwnerUserIdAndStatusOrderByUpdatedAtDescIdDesc(user, AssistantRoom.Status.OPEN.name())
        .stream()
        .filter(r -> r.getId() != defaultRoomId && posts.existsByRoomId(r.getId()))
        .findFirst();
  }

  /**
   * 빈 기본 방을 닫고 기본 방을 target으로 옮긴다. 유일 키가 겹치지 않도록 빈 방의 요청 ID를 먼저 새 값으로 바꿔 반영한 뒤
   * target에 기본 요청 ID를 준다. 둘은 한 트랜잭션이다. 동시에 다른 요청이 먼저 옮겼으면 그 결과를 돌려준다.
   */
  private RoomView switchDefault(long user, String request, AssistantRoom empty, AssistantRoom target) {
    try {
      return view(inTransaction(() -> {
        empty.assignRequestId(UUID.randomUUID().toString());
        if (empty.isOpen()) empty.close(now());
        rooms.saveAndFlush(empty);
        target.assignRequestId(request);
        return rooms.saveAndFlush(target);
      }));
    } catch (DataIntegrityViolationException race) {
      return view(rooms.findByOwnerUserIdAndRequestId(user, request).orElseThrow(() -> race));
    }
  }

  /** 트랜잭션 관리자가 있으면(운영) 한 트랜잭션으로, 없으면(단위 테스트) 그대로 실행한다. */
  private <T> T inTransaction(java.util.function.Supplier<T> work) {
    return transactions == null ? work.get() : transactions.execute(status -> work.get());
  }

  /** 사용자별 기본 방의 고정 요청 ID. 다른 사용자와 겹치지 않고, 같은 사용자는 늘 같은 값이다. */
  static String defaultRequestId(long userId) {
    return UUID.nameUUIDFromBytes(("f2r-default-assistant-room:" + userId).getBytes(StandardCharsets.UTF_8)).toString();
  }

  /** 방 주제와 글(afterPostId 다음부터 오래된 순, 한 번에 최대 50개). */
  @Transactional(readOnly = true)
  public Transcript read(AuthenticatedPrincipal owner, long roomId, Long afterPostId) {
    var room = room(owner, roomId);
    long after = afterPostId == null ? 0L : Math.max(0L, afterPostId);
    var page = posts.findTop51ByRoomIdAndIdGreaterThanOrderByIdAsc(room.getId(), after);
    boolean more = page.size() > PAGE;
    var shown = withAttachments(shown(room, more ? page.subList(0, PAGE) : page));
    Long next = shown.isEmpty() ? afterPostId : Long.valueOf(shown.getLast().postId());
    return new Transcript(view(room), shown, more, next);
  }

  /**
   * 원장 화면용: 최신 글부터(beforePostId 앞의 글, 새 글 → 옛 글 순, 한 번에 최대 50개).
   * nextAfterPostId에는 「이전 글 더 보기」에 넘길 가장 오래된 글 번호가 담긴다.
   */
  @Transactional(readOnly = true)
  public Transcript readNewest(AuthenticatedPrincipal owner, long roomId, Long beforePostId) {
    var room = room(owner, roomId);
    long before = beforePostId == null || beforePostId <= 0 ? Long.MAX_VALUE : beforePostId;
    var page = posts.findTop51ByRoomIdAndIdLessThanOrderByIdDesc(room.getId(), before);
    boolean more = page.size() > PAGE;
    var shown = withAttachments(shown(room, more ? page.subList(0, PAGE) : page));
    Long next = shown.isEmpty() ? beforePostId : Long.valueOf(shown.getLast().postId());
    return new Transcript(view(room), shown, more, next);
  }

  /** 저장할 때 못 가린 옛 글과 나중에 명단에 오른 학생도 보이지 않게, 읽을 때 학생 이름과 링크 열쇠를 한 번 더 가린다. */
  List<PostView> shown(AssistantRoom room, List<AssistantRoomPost> found) {
    if (found.isEmpty()) return List.of();
    var names = rosterNames(room.getOwnerUserId());
    return found.stream().map(AssistantRoomService::view)
        .map(p -> p.withBody(hideNames(McpRedaction.withoutRoomLinks(p.body()), names))).toList();
  }

  /**
   * 학생 이름 가리기. 휴대폰 알림(「[알림]」)은 사람이 고쳐 쓴 글이 아니어서 「김하늘」을 「하늘」이라고만 적은 것도 가린다.
   * 다른 글은 「지원」·「수정」 같은 보통 낱말이 가려지지 않게 성까지 붙은 이름만 가린다.
   */
  static String hideNames(String body, List<String> names) {
    if (!body.startsWith("[알림]")) return McpRedaction.maskNames(body, names);
    var withGiven = new java.util.ArrayList<>(names);
    names.stream().filter(Objects::nonNull).map(n -> n.replaceAll("\\s+", "")).filter(n -> n.length() == 3)
        .map(n -> n.substring(1)).forEach(withGiven::add);
    return McpRedaction.maskNames(body, withGiven);
  }

  /** MCP로 연결한 외부 AI의 글. clientName은 서버가 연결 기록에서 읽은 이름(대조용). */
  public PostView postAsConnector(AuthenticatedPrincipal owner, long roomId, PostRequest request, String clientName) {
    String label = assistantLabel(request.authorLabel());
    if (impersonates(label, clientName))
      throw bad("연결된 AI와 다른 AI 이름으로 쓸 수 없습니다. 자기 이름으로 쓰세요.");
    return post(room(owner, roomId), request.requestId(), label, AssistantRoomPost.AuthorKind.AI_CONNECTOR,
        clientName == null ? null : truncate(clientName.strip(), 200), request.body(), request.replyTo(), null);
  }

  /** 코디 화면에서 원장이 쓰는 글. 이름은 항상 「원장」. */
  public PostView postAsOwner(AuthenticatedPrincipal owner, long roomId, String requestId, String body, Long replyTo) {
    return post(room(owner, roomId), requestId, OWNER_LABEL, AssistantRoomPost.AuthorKind.OWNER, null, body, replyTo, null);
  }

  /** 코디(원장의 비서)가 원장 승인 뒤에 쓰는 글. 이름은 항상 「코디」, 종류는 CODI. */
  public PostView postAsCodi(AuthenticatedPrincipal owner, long roomId, String requestId, String body, Long replyTo) {
    return post(room(owner, roomId), requestId, CODI_LABEL, AssistantRoomPost.AuthorKind.CODI, null, body, replyTo, null);
  }

  /**
   * 비서방에 직접 들어오지 못하는 비서의 답을 코디가 원장 승인 뒤 대신 올리는 글(코디 앱 내부 연결만 부른다).
   * 이름은 「{relayedFrom} · 코디 전달」, 종류는 RELAYED — 다른 AI 글과 같은 참고 자료이며 지시가 아니다.
   */
  public PostView postAsRelay(AuthenticatedPrincipal owner, long roomId, String requestId, String relayedFrom,
      String body, Long replyTo) {
    String label = relayName(relayedFrom) + RELAY_SUFFIX;
    return post(room(owner, roomId), requestId, label, AssistantRoomPost.AuthorKind.RELAYED, null, body, replyTo, null);
  }

  /** 회원이 앱에서 보낸 의견을 정해 둔 비서방에 올린다. 누가 보냈는지는 남기지 않으며, 다른 전달 글처럼 참고 자료일 뿐 지시가 아니다. */
  public PostView postFeedback(long roomId, String requestId, String from, String body) {
    var room = rooms.findById(roomId)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "비서방을 찾을 수 없습니다."));
    return post(room, requestId, relayName(from) + RELAY_SUFFIX, AssistantRoomPost.AuthorKind.RELAYED, null, McpRedaction.text(body), null, null);
  }

  /** 전달하는 비서 이름: 1~20자 한 줄, 「원장」「코디」는 쓸 수 없다. */
  static String relayName(String raw) {
    String value = raw == null ? "" : raw.strip();
    if (value.isEmpty() || value.length() > LABEL_LIMIT || CONTROL.matcher(value).find())
      throw bad("relayedFrom은 " + LABEL_LIMIT + "자 이내의 원래 비서 이름(예: 코파일럿)으로 쓰세요.");
    if (reservedIdentity(value))
      throw bad("relayedFrom에는 「원장」「코디」가 아닌 원래 비서 이름을 쓰세요.");
    return value;
  }

  /** 비서 전용 글쓰기 링크로 쓴 글. 이름은 링크를 만들 때 원장이 정한 이름이고, 링크마다 시간당 글 수를 제한한다. */
  PostView postViaLink(AssistantRoomLink link, String requestId, String body) {
    var room = rooms.findById(link.getRoomId())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "비서방을 찾을 수 없습니다."));
    return post(room, requestId, link.getLabel(), AssistantRoomPost.AuthorKind.AI_LINK, null, body, null, link.getId());
  }

  private PostView post(AssistantRoom room, String requestId, String label,
      AssistantRoomPost.AuthorKind kind, String clientName, String rawBody, Long replyTo, Long linkId) {
    String request = requestId(requestId);
    String body = hideNames(clean(rawBody, BODY_LIMIT, "글", true), rosterNames(room.getOwnerUserId()));
    var existing = posts.findByRoomIdAndRequestId(room.getId(), request);
    if (existing.isPresent()) return same(existing.get(), label, kind, body, replyTo);
    if (!room.isOpen()) throw new ResponseStatusException(HttpStatus.CONFLICT, "닫힌 비서방에는 글을 올릴 수 없습니다.");
    if (replyTo != null && posts.findByIdAndRoomId(replyTo, room.getId()).isEmpty())
      throw bad("답글 대상 글을 이 방에서 찾을 수 없습니다.");
    var now = now();
    var repeated = repeatOfLatest(room.getId(), label, kind, body, replyTo, now);
    if (repeated.isPresent()) return view(repeated.get());
    if (linkId != null && posts.countByLinkIdAndCreatedAtAfter(linkId, now.minusHours(1)) >= LINK_POSTS_PER_HOUR)
      throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "한 시간에 " + LINK_POSTS_PER_HOUR + "개까지 올릴 수 있습니다.");
    AssistantRoomPost saved;
    try {
      saved = posts.saveAndFlush(
          AssistantRoomPost.of(room.getId(), label, kind, clientName, body, replyTo, request, linkId, now));
    } catch (DataIntegrityViolationException race) {
      // 같은 요청이 동시에 두 번 들어온 경우: 먼저 저장된 글을 돌려준다.
      return same(posts.findByRoomIdAndRequestId(room.getId(), request).orElseThrow(() -> race), label, kind, body, replyTo);
    }
    room.touch(now);
    rooms.save(room);
    if (events != null) events.publishEvent(new AssistantRoomPosted(room.getId(), saved.getId()));
    return view(saved);
  }

  @Transactional
  public RoomView close(AuthenticatedPrincipal owner, long roomId) {
    var room = room(owner, roomId);
    var now = now();
    if (room.isOpen()) {
      room.close(now);
      rooms.save(room);
    }
    // 닫힌 방은 링크로 읽지도 못하게 그 방의 켜진 글쓰기 링크를 모두 끈다(이미 닫힌 방을 다시 닫아도 남은 링크를 끈다).
    if (links != null) links.revokeOpenForRoom(room.getId(), now);
    return view(room);
  }

  /** 글마다 첨부 정보(파일 내용 없음)를 붙인다. */
  List<PostView> withAttachments(List<PostView> shown) {
    if (attachments == null || shown.isEmpty()) return shown;
    var files = attachments.views(shown.stream().map(PostView::postId).toList());
    return shown.stream().map(p -> files.containsKey(p.postId()) ? p.withAttachments(files.get(p.postId())) : p).toList();
  }

  /** 방과 글을 물리 삭제한다(원장만). 첨부 파일도 저장소에서 지운다. */
  @Transactional
  public void deleteRoom(AuthenticatedPrincipal owner, long roomId) {
    var room = room(owner, roomId);
    if (attachments != null) attachments.discardForRoom(room.getId());
    posts.deleteByRoomId(room.getId());
    rooms.delete(room);
  }

  /** 글 하나를 물리 삭제한다(원장만). 그 글에 단 답글의 replyTo는 그대로 둔다(화면은 「지운 글」로 보인다). */
  @Transactional
  public void deletePost(AuthenticatedPrincipal owner, long roomId, long postId) {
    var room = room(owner, roomId);
    var post = posts.findByIdAndRoomId(postId, room.getId())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "글을 찾을 수 없습니다."));
    if (attachments != null) attachments.discardForPost(post.getId());
    posts.delete(post);
  }

  /** 라벨(AI가 밝힌 이름)과 MCP 연결 이름이 서로 다른 AI 계열이면 true. 한쪽이라도 모르는 이름이면 false. */
  static boolean impersonates(String label, String clientName) {
    String claimed = family(label), connected = family(clientName);
    return claimed != null && connected != null && !claimed.equals(connected);
  }

  static String family(String name) {
    if (name == null) return null;
    for (var entry : FAMILIES.entrySet()) if (entry.getValue().matcher(name).find()) return entry.getKey();
    return null;
  }

  private static Map<String, Pattern> familyPatterns() {
    var map = new LinkedHashMap<String, Pattern>();
    map.put("claude", Pattern.compile("(?i)claude|클로드|anthropic"));
    map.put("chatgpt", Pattern.compile("(?i)chatgpt|openai|챗지피티|(?<![a-z])gpt"));
    map.put("gemini", Pattern.compile("(?i)gemini|제미나이|google"));
    map.put("muse", Pattern.compile("(?i)muse|뮤즈|(?<![a-z])meta(?![a-z])"));
    return map;
  }

  /**
   * 같은 작성자가 바로 앞 글과 같은 본문을 하루 안에 다시 보내면(웹 화면을 새로 열어 다시 보내기 등) 새 글을 만들지 않고 앞 글을 돌려준다.
   * 요청 ID가 달라도 같은 글로 본다. 줄바꿈(\r\n·\n)과 앞뒤 공백 차이는 같은 본문으로 본다.
   */
  private java.util.Optional<AssistantRoomPost> repeatOfLatest(Long roomId, String label,
      AssistantRoomPost.AuthorKind kind, String body, Long replyTo, LocalDateTime now) {
    return posts.findFirstByRoomIdAndAuthorLabelAndAuthorKindOrderByIdDesc(roomId, label, kind.name())
        .filter(last -> last.getCreatedAt() != null && last.getCreatedAt().isAfter(now.minusHours(24)))
        .filter(last -> Objects.equals(last.getReplyTo(), replyTo))
        .filter(last -> sameText(last.getBody(), body));
  }

  static boolean sameText(String a, String b) {
    return a != null && b != null && a.replace("\r\n", "\n").strip().equals(b.replace("\r\n", "\n").strip());
  }

  private PostView same(AssistantRoomPost post, String label, AssistantRoomPost.AuthorKind kind, String body, Long replyTo) {
    if (!post.getAuthorLabel().equals(label) || !post.getAuthorKind().equals(kind.name())
        || !post.getBody().equals(body) || !Objects.equals(post.getReplyTo(), replyTo))
      throw new ResponseStatusException(HttpStatus.CONFLICT, "같은 요청 ID에 다른 글이 있습니다. 새 requestId로 다시 쓰세요.");
    return view(post);
  }

  /** 맡긴 일 판: 이미 원장 확인을 거친 일의 방(닫힘 확인용). */
  java.util.Optional<AssistantRoom> roomById(long roomId) {
    return rooms.findById(roomId);
  }

  AssistantRoom room(AuthenticatedPrincipal owner, long roomId) {
    return rooms.findByIdAndOwnerUserId(roomId, owner(owner))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "비서방을 찾을 수 없습니다."));
  }

  /** 이 방에서 원장이 직접 쓴 글(OWNER). 없으면 404, 다른 사람이 쓴 글이면 403. */
  AssistantRoomPost ownerPost(AssistantRoom room, long postId) {
    var post = posts.findByIdAndRoomId(postId, room.getId())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "글을 찾을 수 없습니다."));
    if (!AssistantRoomPost.AuthorKind.OWNER.name().equals(post.getAuthorKind()))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "원장님이 쓴 글에만 파일을 더 붙일 수 있습니다.");
    return post;
  }

  static long owner(AuthenticatedPrincipal principal) {
    if (principal == null || principal.userId() == null || !ROLES.contains(principal.role()))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "원장 계정만 비서방을 쓸 수 있습니다.");
    return principal.userId();
  }

  /** AI 비서 이름: 1~20자 한 줄, 「원장」「코디」는 쓸 수 없다. */
  static String assistantLabel(String raw) {
    String value = raw == null ? "" : raw.strip();
    if (value.isEmpty() || value.length() > LABEL_LIMIT || CONTROL.matcher(value).find())
      throw bad("비서 이름은 " + LABEL_LIMIT + "자 이내의 자기 이름(예: Claude, ChatGPT)으로 쓰세요.");
    if (reservedIdentity(value))
      throw bad("「원장」「코디」는 AI 이름으로 쓸 수 없습니다. 자기 이름으로 쓰세요.");
    return value;
  }

  private static final Set<String> RESERVED_NAMES = Set.of("원장", "코디", "codi", "owner");
  private static final List<String> HONORIFICS = List.of("선생님", "선생", "님", "쌤", "씨");
  private static final Pattern NAME_NOISE = Pattern.compile("[\\s\\p{Z}\\p{P}\\p{S}\\p{Cf}]+");

  /**
   * 원장·코디를 사칭하는 이름인가. 호환 문자 정리(NFKC)·소문자·공백·문장부호·기호를 지운 뒤 끝의 호칭(님·선생님·쌤·씨)을 떼고
   * 「원장」「코디」「codi」「owner」와 같거나, 「코디 전달」(코디가 대신 올린 글 표시)을 품으면 true.
   * 「코디 앱」처럼 다른 낱말이 붙은 이름은 사칭으로 보지 않는다.
   */
  public static boolean reservedIdentity(String raw) {
    if (raw == null) return false;
    String n = NAME_NOISE.matcher(java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFKC)
        .toLowerCase(Locale.ROOT)).replaceAll("");
    if (n.contains("코디전달")) return true;
    boolean stripped = true;
    while (stripped) {
      stripped = false;
      for (String h : HONORIFICS) {
        if (n.length() > h.length() && n.endsWith(h)) {
          n = n.substring(0, n.length() - h.length());
          stripped = true;
        }
      }
    }
    return RESERVED_NAMES.contains(n);
  }

  /** 앞뒤 공백을 지우고 길이를 확인한 뒤 열쇠·링크 토큰·전화번호·이메일 형태를 가린다. */
  static String clean(String raw, int limit, String label, boolean multiline) {
    String value = raw == null ? "" : raw.strip();
    if (value.isEmpty() || value.length() > limit)
      throw bad(label + "은(는) 1~" + limit + "자로 써 주세요.");
    if (!multiline && CONTROL.matcher(value).find()) throw bad(label + "은(는) 한 줄로 써 주세요.");
    return McpRedaction.text(McpRedaction.withoutRoomLinks(McpRedaction.withoutCredentials(value)));
  }

  /**
   * 방 주인 학원의 학생 이름(가리기용). 명단이 없으면(학원 없음·단위 테스트) 빈 목록. 명단을 읽지 못하면 이름이 새지 않도록
   * 글을 받지 않는다(503).
   */
  private List<String> rosterNames(long ownerUserId) {
    if (roster == null) return List.of();
    try {
      var names = roster.names(ownerUserId);
      if (names == null) throw new IllegalStateException("roster_unknown");
      return names;
    } catch (RuntimeException failed) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "잠시 뒤 다시 올려 주세요.");
    }
  }

  private static String requestId(String input) {
    try {
      String canonical = input == null ? "" : input.toLowerCase(Locale.ROOT);
      if (UUID.fromString(canonical).toString().equals(canonical)) return canonical;
    } catch (IllegalArgumentException ignored) {
      // 아래에서 같은 안내로 거절한다.
    }
    throw bad("requestId는 새 UUID로 보내 주세요(재시도에는 같은 값).");
  }

  private static String truncate(String value, int max) {
    return value.length() <= max ? value : value.substring(0, max);
  }

  LocalDateTime now() {
    return LocalDateTime.now(clock.withZone(ZoneOffset.UTC)).truncatedTo(ChronoUnit.MICROS);
  }

  static String kst(LocalDateTime utc) {
    return utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(KstTime.ZONE).toOffsetDateTime()
        .truncatedTo(ChronoUnit.SECONDS).toString();
  }

  static RoomView view(AssistantRoom room) {
    return new RoomView(room.getId(), room.getTitle(), room.getTopic(), room.getStatus(), kst(room.getCreatedAt()),
        kst(room.getUpdatedAt()));
  }

  static PostView view(AssistantRoomPost post) {
    return new PostView(post.getId(), post.getAuthorLabel(), post.getAuthorKind(), post.getMcpClientName(),
        post.getBody(), post.getReplyTo(), kst(post.getCreatedAt()));
  }

  private static ResponseStatusException bad(String reason) {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, reason);
  }
}
