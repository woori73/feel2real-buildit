package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiWorkAgent.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.DashboardAttendanceService;
import java.sql.Timestamp;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiViewCards.View;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
class CodiAgentConversation implements CodiAgentMcp.OwnerDraftInbox {
  @org.springframework.beans.factory.annotation.Autowired private CodiChiefCompare sharedReview;
  /** 휴대폰 작업이 원장에게 묻는 중이면 대화에 쓴 말을 그 답으로 넘긴다(원장 2026-12-16 「대화로 사용자와 소통」). */
  @org.springframework.beans.factory.annotation.Autowired(required = false)
  private f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner phoneTasks;

  /** 코디 스크랩(휴대폰에서 「기억해 둬」로 남긴 글). 없으면 붙이지 않는다. */
  @org.springframework.beans.factory.annotation.Autowired(required = false)
  CodiScraps scraps;

  /** 「저장해 둔 글」을 물으면 맞는 스크랩 요약을 기억 자료 뒤에 붙인다. */
  CodiMemories.Recall withScraps(CodiMemories.Recall recall, long userId, long academy, String question) {
    return withScraps(scraps, recall, userId, academy, question);
  }

  static CodiMemories.Recall withScraps(CodiScraps scraps, CodiMemories.Recall recall, long userId, long academy,
      String question) {
    if (scraps == null) return recall;
    String extra = scraps.recall(userId, academy, question);
    return extra.isEmpty() ? recall : new CodiMemories.Recall(recall.prompt() + extra, recall.privateValues());
  }
  @org.springframework.beans.factory.annotation.Autowired private f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiWorkReads handoffPrivacy;
  private final CodiMemories memories;
  private static final String OWNER_ATTENDANCE = "OWNER_ATTENDANCE";
  private final DashboardAttendanceService ownerAttendance;
  private final CodiMessages messages;
  @org.springframework.beans.factory.annotation.Autowired private CodiChatGpt chatGpt;
  @org.springframework.beans.factory.annotation.Autowired private CodiBrain brain;
  @org.springframework.beans.factory.annotation.Autowired private CodiTurns turns;
  @org.springframework.beans.factory.annotation.Autowired(required = false) private CodiProactiveAlerts proactiveAlerts;
  @org.springframework.beans.factory.annotation.Autowired private CodiCompaction compaction;
  @org.springframework.beans.factory.annotation.Autowired(required = false) private CodiRecentImages recentImages;
  /** 「휴대폰 알아보기」 요약(기종·OS·내장 앱·Galaxy AI·비서 앱)을 이번 턴 맥락 맨 앞에 붙인다. */
  @org.springframework.beans.factory.annotation.Autowired(required = false) private CodiPhoneSurveys phoneSurveys;
  @org.springframework.beans.factory.annotation.Autowired(required = false) private CodiMemberGate members;
  @org.springframework.beans.factory.annotation.Autowired(required = false) private CodiMemberChat memberChat;
  @org.springframework.beans.factory.annotation.Autowired(required = false) private f2r.tutor_solution.private_tutor_solution_back.domain.mcp.JipijigiFirst jipijigi;
  @org.springframework.beans.factory.annotation.Autowired(required = false) private f2r.tutor_solution.private_tutor_solution_back.domain.mcp.AdmissionsFirst admissionsFirst;
  /** codi_past_conversations(2026-12-14): 이 방의 지난 대화 찾기. */
  @org.springframework.beans.factory.annotation.Autowired(required = false) private CodiPastConversations pastConversations;
  @org.springframework.beans.factory.annotation.Autowired(required = false)
  private f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordStatementFiles statementFiles;
  private final CodiAgentMcp mcp;
  private final McpRateLimit rate;
  private final ObjectMapper json;
  private final JdbcTemplate db;
  private final TransactionTemplate tx;
  private final InstantSource clock;

  /**
   * conversation: 이 요청이 이어 가는 대화. 방(원장+업무 공간)은 하나이고 「새 대화」마다 대화 id가 새로 생긴다(V1216~V1218).
   * 예전 대화의 id는 방 id다.
   */
  private record Room(UUID id, String grant, UUID conversation, long firstTurn) {
    Room in(UUID other) {
      return new Room(id, grant, other, firstTurn);
    }
  }
  // The authenticated room retains its OAuth grant. Normal text and attachment-only requests always save a question.
  private static final String CONNECTOR_DRAFT = "MCP_OWNER_DRAFT";

  @Override
  public void store(AuthenticatedPrincipal owner, long academy, List<CodiAgentMcp.Decision> drafts) {
    store(owner, academy, drafts, "F2R 커넥터에서 요청한 초안", "내용을 확인하고 승인해 주세요.");
  }

  @Override
  public void store(AuthenticatedPrincipal owner, long academy, List<CodiAgentMcp.Decision> drafts, String question,
      String reply) {
    if (drafts.size() != 1) throw invalid();
    tx.executeWithoutResult(status -> save(room(owner, academy, true), UUID.randomUUID(), question, reply,
        CONNECTOR_DRAFT, drafts));
  }

  /** 대화 턴이 끝난 뒤 끝난 휴대폰 작업의 결과(와 승인 카드)를 코디의 말로 올린다. 사용자 말풍선은 없다(question ""). */
  @Override
  public void post(AuthenticatedPrincipal owner, long academy, String reply, List<CodiAgentMcp.Decision> drafts) {
    if (reply == null || reply.isBlank() || drafts.size() > 1) throw invalid();
    tx.executeWithoutResult(status -> save(room(owner, academy, true), UUID.randomUUID(), "", reply, CONNECTOR_DRAFT,
        List.copyOf(drafts)));
  }

  /**
   * codi_pending_approvals: 지금 대화에서 아직 누르지 않은 승인 카드(만든 뒤 30분 안, 승인·취소한 카드는 턴에서 이미 빠짐). 카드 승인도 지금 대화의
   * 카드만 받으므로(decide) 같은 범위다. 휴대폰 카드(만료 없음, 누르기 전에는 아무것도 실행하지 않음)는 승인 대기가 아니라 넣지 않는다.
   */
  @Override
  public List<CodiAgentMcp.PendingCard> pendingCards(AuthenticatedPrincipal owner, long academy) {
    var room = room(owner, academy, false);
    if (room == null) return List.of();
    Instant now = clock.instant();
    var cards = new ArrayList<CodiAgentMcp.PendingCard>();
    for (var t : db.query(TURNS + " AND conversation_id=? AND id>? AND created_at>? ORDER BY id", (r, n) -> turn(r),
        room.id().toString(), room.conversation().toString(), room.firstTurn(), Timestamp.from(now.minus(CARD_LIFETIME)))) {
      for (var card : draftCards(t)) {
        var d = t.decisions().stream().filter(x -> x.id().equals(card.id())).findFirst().orElseThrow();
        String job = "f2r_confirm".equals(d.tool()) && d.arguments().hasNonNull("jobId")
            ? d.arguments().get("jobId").asText() : null;
        cards.add(new CodiAgentMcp.PendingCard(card.id(), card.type(), card.summary(), t.created(),
            t.created().plus(CARD_LIFETIME), job));
      }
    }
    return List.copyOf(cards);
  }

  /** 승인 카드가 유효한 시간(지나면 화면에서 사라지고 승인할 수 없다). */
  static final Duration CARD_LIFETIME = Duration.ofMinutes(30);

  private static final tools.jackson.databind.json.JsonMapper RECEIPTS = tools.jackson.databind.json.JsonMapper.builder().build();

  private record Turn(
      long id,
      String request,
      String question,
      String reply,
      String model,
      List<CodiAgentMcp.Decision> decisions,
      Instant created, List<CodiToolActivity.Step> tools, List<View> views, List<UUID> attachmentSources, UUID conversation,
      Card phoneCard, List<Card> memoryCards) {
    String displayReply() {
      // 카드 결정 턴의 서버 기록 줄(모델용)은 화면에 보이지 않는다.
      String reply = CodiTurnRecord.withoutEcho(this.reply);
      if ("승인".equals(question) && reply.startsWith("처리 결과\n")) {
        try {
          return CodiApprovalReceipt.format(RECEIPTS.readTree(reply.substring("처리 결과\n".length())));
        } catch (tools.jackson.core.JacksonException ignored) {
          return CodiApprovalReceipt.DEFAULT;
        }
      }
      if ("승인".equals(question)) return CodiApprovalReceipt.stored(reply);
      // 휴대폰 카드가 저장된 턴(V1223)은 다시 열어도 카드로 보이므로 카드 문구를 글에서 뗀다. 예전 턴(카드 없음)만 글로 남긴다.
      return CodiPhoneAction.visibleReply(reply, phoneCard != null);
    }

    /** 방금 받은 답: 휴대폰 카드가 함께 나가므로 카드 문구는 글에서 뗀다. */
    String liveReply() {
      return "승인".equals(question) ? displayReply() : CodiPhoneAction.visibleReply(CodiTurnRecord.withoutEcho(reply), true);
    }
  }

  private Room room(AuthenticatedPrincipal p, long academy, boolean lock) {
    if (lock)
      db.update(
          "INSERT INTO codi_agent_rooms(id,owner_id,academy_id) VALUES (?,?,?) ON DUPLICATE KEY"
              + " UPDATE id=id",
          UUID.randomUUID().toString(),
          p.userId(),
          academy);
    String query = "SELECT id,grant_id,conversation_id,0 FROM codi_agent_rooms WHERE owner_id=? AND academy_id=?";
    return db.query(query + (lock ? " FOR UPDATE" : ""),
            (r,n) -> new Room(UUID.fromString(r.getString(1)), r.getString(2),
                UUID.fromString(r.getString(3) == null ? r.getString(1) : r.getString(3)), r.getLong(4)),
            p.userId(), academy)
        .stream()
        .findFirst()
        .orElse(null);
  }

  private static final String TURNS =
      "SELECT id,request_id,question,reply,model,decisions,created_at,tool_steps,view_cards,attachment_sources,conversation_id,phone_card,"
          + "memory_cards FROM codi_agent_turns WHERE room_id=?";

  private Turn turn(java.sql.ResultSet r) throws java.sql.SQLException {
    return new Turn(
        r.getLong(1),
        r.getString(2),
        r.getString(3),
        r.getString(4),
        r.getString(5),
        List.of(json.readValue(r.getString(6), CodiAgentMcp.Decision[].class)),
        r.getTimestamp(7).toInstant(), r.getString(8) == null ? List.of() : List.of(json.readValue(r.getString(8), CodiToolActivity.Step[].class)),
        r.getString(9) == null ? List.of() : List.of(json.readValue(r.getString(9), View[].class)),
        r.getString(10) == null ? List.of() : java.util.Arrays.asList(json.readValue(r.getString(10), UUID[].class)),
        UUID.fromString(r.getString(11)),
        r.getString(12) == null ? null : json.readValue(r.getString(12), Card.class),
        r.getString(13) == null ? List.of() : List.of(json.readValue(r.getString(13), Card[].class)));
  }

  /** 이 대화(room.conversation)의 턴만: 화면(다시 열기)과 카드 승인·취소에 쓴다. */
  private List<Turn> history(Room room) {
    return db.query(TURNS + " AND conversation_id=? AND id>? ORDER BY id", (r, n) -> turn(r),
        room.id().toString(), room.conversation().toString(), room.firstTurn());
  }

  /**
   * 모델에 보낼 턴: 이 방(원장+업무 공간)의 모든 대화를 시간 순으로. 「새 대화」는 화면만 새로 열고 기억은 이어진다(원장 결정 2026-12-14
   * 「기억 지우기 없애고 기억하기」). 몇 턴을 넣고 무엇을 요약할지는 방 전체 요약과 함께 CodiCompaction이 정한다.
   */
  private List<Turn> roomHistory(Room room) {
    return db.query(TURNS + " AND id>? ORDER BY id", (r, n) -> turn(r), room.id().toString(), room.firstTurn());
  }

  /** 이 방에 저장된 requestId의 턴(어느 대화든). 다시 붙기·같은 요청 재전송은 그 턴의 대화로 돌아간다. */
  private Turn answered(Room room, String requestId) {
    if (requestId == null) return null;
    return db.query(TURNS + " AND request_id=?", (r, n) -> turn(r), room.id().toString(), requestId)
        .stream().findFirst().orElse(null);
  }

  /** 이 방의 대화인가: 예전 대화(방 id)·지금 대화·턴이 남은 지난 대화. */
  private boolean owns(Room room, UUID conversation) {
    if (conversation.equals(room.id()) || conversation.equals(room.conversation())) return true;
    Integer turns = db.queryForObject("SELECT COUNT(*) FROM codi_agent_turns WHERE room_id=? AND conversation_id=?",
        Integer.class, room.id().toString(), conversation.toString());
    return turns != null && turns > 0;
  }

  /**
   * 이 요청이 이어 갈 대화: 「새 대화」 뒤 첫 요청(newChat)이면 새 대화, 대화 id를 보냈으면 그 대화(이 방의 것만), 없으면 지금 대화.
   * 카드 승인·취소(action)는 카드가 있는 그 대화에서만 한다.
   */
  /** 자동 점검 대화: 방마다 하나로 정해진 숨은 대화. 원장이 보던 대화를 바꾸지 않고, 점검이 끝나면 지운다. */
  static UUID selfCheckConversation(UUID room) {
    return UUID.nameUUIDFromBytes(("codi-self-check:" + room).getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }

  /** 훈련 대화(2026-12-16): 개발 Claude가 원장 코디와 주고받는 숨은 대화. 원장이 보던 대화를 바꾸지 않는다. */
  static UUID trainingConversation(UUID room) {
    return UUID.nameUUIDFromBytes(("codi-training:" + room).getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }

  private UUID chosen(Room room, Request body) {
    if (selfCheckConversation(room.id()).equals(body.conversationId())) return body.conversationId();
    if (trainingConversation(room.id()).equals(body.conversationId())) return body.conversationId();
    if (body.action() == null && Boolean.TRUE.equals(body.newChat())) return UUID.randomUUID();
    if (body.conversationId() == null) return room.conversation();
    if (!owns(room, body.conversationId())) throw invalid();
    return body.conversationId();
  }

  /** 승인 초안 카드(30분 뒤 만료) + 저장된 휴대폰 카드(만료 없음: 누르기 전에는 아무것도 실행하지 않는 카드다). */
  private List<Card> cards(Turn t) {
    var drafts = draftCards(t);
    if (t.phoneCard() == null && t.memoryCards().isEmpty()) return drafts;
    var all = new ArrayList<Card>(drafts);
    if (t.phoneCard() != null) all.add(t.phoneCard());
    all.addAll(t.memoryCards());
    return List.copyOf(all);
  }

  private List<Card> draftCards(Turn t) {
    if (!clock.instant().isBefore(t.created().plus(CARD_LIFETIME))) return List.of();
    return t.decisions().stream()
        .map(d -> new Card(d.id(), cardType(d.tool(), d.noticeDraft()), d.displaySummary(), List.of(), "review_required", false))
        .toList();
  }

  /**
   * 승인 카드 종류(화면의 단추 글을 정한다). 휴대폰 화면의 단추 하나를 누를지 묻는 카드는 PHONE_TAP — 장부 기록이 아니므로
   * 「승인하고 기록」·「미기록」 대신 「눌러도 돼요」·「취소」로 보인다(2026-12-13 폴드6 실기기).
   */
  static String cardType(String tool, boolean noticeDraft) {
    return switch (tool) {
      case CodiMemories.TOOL -> "PERSON_MEMORY";
      case CodiDemoTools.EXAM -> "DEMO_EXAM";
      case CodiDemoTools.PAYMENT -> "DEMO_PAYMENT";
      case CodiDemoTools.HOMETAX -> "DEMO_HOMETAX";
      case CodiAgentMcp.PHONE_CANCEL -> "PHONE_CANCEL";
      case CodiAgentMcp.PHONE_APPROVE,
          f2r.tutor_solution.private_tutor_solution_back.domain.phonebrowser.BrowserTools.APPROVE -> "PHONE_TAP";
      case CodiAgentMcp.PHONE_START -> "PHONE_START";
      case CodiAgentMcp.ASK_START -> "ASK_ASSISTANTS";
      case CodiAgentMcp.UNDO_CARD -> "UNDO";
      default -> noticeDraft ? "NOTICE" : "MCP";
    };
  }

  /** 위임의 room 값은 대화 id다. 지난 대화에서 맡긴 일도 그 대화를 열어 이어 갈 수 있게 이 방의 대화면 받는다. */
  boolean ownsHandoffRoom(AuthenticatedPrincipal owner,long academy,UUID conversation) {
    var current = room(owner,academy,false);
    return current != null && conversation != null && owns(current, conversation);
  }

  List<RestoredConversation> resume(AuthenticatedPrincipal p, long academy) {
    return resume(p, academy, null);
  }

  /** conversation=null이면 지금 대화, 아니면 지난 대화 목록에서 연 그 대화(이 방의 것이 아니면 404). 열기만으로 지금 대화를 바꾸지 않는다. */
  List<RestoredConversation> resume(AuthenticatedPrincipal p, long academy, UUID conversation) {
    var current = room(p, academy, false);
    if (current == null) {
      if (conversation != null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "대화를 찾지 못했습니다.");
      return List.of();
    }
    if (conversation != null && !owns(current, conversation))
      throw new ResponseStatusException(HttpStatus.NOT_FOUND, "대화를 찾지 못했습니다.");
    var room = conversation == null ? current : current.in(conversation);
    var turns = history(room);
    var memoryNow = rememberedNow(p, turns);
    return List.of(
        new RestoredConversation(
            room.conversation(),
            turns.stream()
                .map(t -> new RestoredTurn(t.question(), t.displayReply(), restoredCards(t, memoryNow), t.model(), t.tools(), t.views(),
                    t.request(), t.attachmentSources()))
                .toList()));
  }

  /**
   * 다시 그린 대화의 「기억했어요」 카드가 가리키는 기억의 지금 값(id → 내용). 기억을 읽지 못하면 null — 그때는 저장한 카드를 그대로 보인다
   * ([취소]가 실패하면 화면이 「기억 화면에서 지워 주세요」로 안내한다).
   */
  private Map<String, CodiMemories.Card> rememberedNow(AuthenticatedPrincipal p, List<Turn> turns) {
    var ids = turns.stream().flatMap(t -> t.memoryCards().stream()).map(Card::id).collect(java.util.stream.Collectors.toSet());
    if (ids.isEmpty()) return Map.of();
    try {
      return memories.current(p, ids);
    } catch (RuntimeException failure) {
      org.slf4j.LoggerFactory.getLogger(CodiAgentConversation.class)
          .warn("Codi remembered card state skipped: {}", failure.getClass().getSimpleName());
      return null;
    }
  }

  /** 다시 그릴 때의 카드: 승인·휴대폰 카드 + 기억 카드(지금 기억 상태에 맞춘 것). memoryNow=null이면 저장한 그대로. */
  private List<Card> restoredCards(Turn t, Map<String, CodiMemories.Card> memoryNow) {
    if (t.memoryCards().isEmpty() || memoryNow == null) return cards(t);
    var shown = cards(t);
    var all = new ArrayList<Card>(shown.subList(0, shown.size() - t.memoryCards().size()));
    for (var card : t.memoryCards()) all.add(rememberedState(card, memoryNow.get(card.id())));
    return List.copyOf(all);
  }

  /** 지난 대화 목록: 내 방의 대화를 대화마다 한국 날짜별로 묶는다. */
  List<CodiConversationDays.Day> days(AuthenticatedPrincipal p, long academy) {
    var room = room(p, academy, false);
    if (room == null) return List.of();
    return CodiConversationDays.group(db.query(
        "SELECT created_at,question,conversation_id FROM codi_agent_turns WHERE room_id=? ORDER BY id",
        (r, n) -> new CodiConversationDays.Row(r.getTimestamp(1).toInstant(), r.getString(2), r.getString(3)),
        room.id().toString()), room.conversation().toString());
  }

  /**
   * 대화 글만 물리 삭제한다(day=null이면 전체). 승인으로 이미 기록된 출결·장부·학생부와 원장이 저장한 기억 카드는
   * 다른 표에 있어 그대로 남는다. 본인 방만 지우고, 답을 만드는 중이면 409.
   */
  int deleteTurns(AuthenticatedPrincipal p, long academy, java.time.LocalDate day) {
    return deleteTurns(p, academy, day, null);
  }

  /** conversation이 있으면 그 대화의 그날 글만 지운다(지난 대화 목록의 한 줄). */
  int deleteTurns(AuthenticatedPrincipal p, long academy, java.time.LocalDate day, UUID conversation) {
    Integer deleted = tx.execute(status -> {
      var rooms = db.query("SELECT id,inflight_id,inflight_until FROM codi_agent_rooms WHERE owner_id=? AND academy_id=? FOR UPDATE",
          (r, n) -> new Object[] {r.getString(1), r.getString(2), r.getTimestamp(3)}, p.userId(), academy);
      if (rooms.isEmpty()) return 0;
      var row = rooms.getFirst();
      if (row[1] != null && row[2] != null && ((Timestamp) row[2]).toInstant().isAfter(clock.instant()))
        throw new ResponseStatusException(HttpStatus.CONFLICT, "답변을 마친 뒤 다시 지워 주세요.");
      // 지운 대화를 담은 자동 압축 요약도 물리 삭제한다. 기억 카드는 다른 표라 남고, 다음 호출에서 남은 대화로 다시 요약한다.
      if (day == null) {
        compaction.forget((String) row[0]);
        return db.update("DELETE FROM codi_agent_turns WHERE room_id=?", row[0]);
      }
      var range = CodiConversationDays.range(day);
      compaction.forget((String) row[0], Timestamp.from(range.from()), Timestamp.from(range.until()));
      if (conversation != null)
        return db.update("DELETE FROM codi_agent_turns WHERE room_id=? AND conversation_id=? AND created_at>=? AND created_at<?",
            row[0], conversation.toString(), Timestamp.from(range.from()), Timestamp.from(range.until()));
      return db.update("DELETE FROM codi_agent_turns WHERE room_id=? AND created_at>=? AND created_at<?",
          row[0], Timestamp.from(range.from()), Timestamp.from(range.until()));
    });
    return deleted == null ? 0 : deleted;
  }

  boolean connected(AuthenticatedPrincipal p, long academy) {
    var room = room(p, academy, false);
    if (room == null || room.grant() == null) return false;
    try (var turn = mcp.open(p, academy, room.grant())) {
      // 코디 묶음 중 빠진 범위가 있으면(예: 운영에서 새로 연 wiki:read) 연결 카드를 다시 보여 원장이 동의하게 한다.
      return turn.hasCoordinatorAccess() && turn.hasCodiPreset();
    } catch (ResponseStatusException e) {
      if (e.getStatusCode().value() == 401) return false;
      throw e;
    }
  }

  public Answer send(
      AuthenticatedPrincipal p, long academy, Request body, CodiGradingPhotos photos) {
    return send(p, academy, body, photos, ignored -> {});
  }

  Answer send(AuthenticatedPrincipal p, long academy, Request body, CodiGradingPhotos photos,
      java.util.function.Consumer<String> preview) {
    if (body == null || body.requestId() == null) throw invalid();
    if (body.sharedMaterial() != null) body.sharedMaterial().validate(body, photos != null);
    String input = Objects.toString(body.message(), "");
    CodiChatPrivacy.rejectMobileNumber(input);
    if (body.action() == null && input.isBlank() && photos == null && statements(p, body).isEmpty()) throw invalid();
    input = McpRedaction.text(CodiMemories.maskAccountInput(McpRedaction.withoutCredentials(input.strip())));
    final String cleanedInput = input;
    rate.check("codi-agent:" + p.userId(), 30);
    String lease = UUID.randomUUID().toString();
    Claim claim;
    try {
      claim =
        tx.execute(
            status -> {
              var current = room(p, academy, true);
              // 같은 요청을 다시 보내면(재시도·다시 붙기) 그 턴이 저장된 대화의 답을 돌려준다. 새 대화를 또 만들지 않는다.
              var previous = answered(current, body.requestId().toString());
              if (previous != null)
                return new Claim(current.in(previous.conversation()), List.of(),
                    new Answer(previous.conversation(), previous.displayReply(), cards(previous), null, previous.model(), null,
                        previous.tools(), previous.views()));
              Instant now = clock.instant();
              int claimed =
                  db.update(
                      "UPDATE codi_agent_rooms SET inflight_id=?,inflight_until=? WHERE id=? AND"
                          + " (inflight_id IS NULL OR inflight_until<=?)",
                      lease,
                      Timestamp.from(now.plusSeconds(300)),
                      current.id().toString(),
                      Timestamp.from(now));
              if (claimed != 1)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "이전 답변을 마친 뒤 다시 보내 주세요.");
              // 이 턴은 처음 고른 대화에 저장된다(답을 만드는 동안 다른 대화로 바뀌어도). 다시 열면 이 대화가 이어진다.
              var conversation = chosen(current, body);
              if (!conversation.equals(current.conversation()) && !conversation.equals(selfCheckConversation(current.id()))
                  && !conversation.equals(trainingConversation(current.id())))
                db.update("UPDATE codi_agent_rooms SET conversation_id=? WHERE id=?", conversation.toString(), current.id().toString());
              var room = current.in(conversation);
              if (body.action() != null) {
                var history = history(room);
                var answer = decide(p, academy, room, history, body);
                release(room, lease);
                return new Claim(room, history, answer);
              }
              return new Claim(room, roomHistory(room), null);
            });
    } catch (CardFailed failed) {
      // 위 트랜잭션은 되돌려졌다(카드도 그대로). 새 트랜잭션에서 그 카드만 빼고 무엇이 안 됐는지 대화에 남긴다.
      return tx.execute(status -> dropFailedCard(p, academy, body, failed));
    }
    if (claim.answer() != null) return claim.answer();
    var room = claim.room();
    Instant started = clock.instant();
    // 사진 나눠 읽기처럼 몇 분 걸리는 턴도 끝까지 이 요청의 차례로 둔다. 서버가 죽으면 갱신이 멈춰 300초 뒤 풀린다.
    var keeper = LEASE_KEEPER.scheduleWithFixedDelay(() -> renewLease(room.id(), lease),
        LEASE_RENEW.toSeconds(), LEASE_RENEW.toSeconds(), java.util.concurrent.TimeUnit.SECONDS);
    try {
      String phoneQuestion = phoneTasks == null || body.sharedMaterial() != null || photos != null || cleanedInput.isBlank()
          ? null : phoneTasks.asking(p.userId());
      if (phoneQuestion != null && phoneTasks.reply(p.userId(), cleanedInput)) {
        String said = phoneReply(phoneQuestion, cleanedInput);
        return tx.execute(status -> {
          checkLease(room, lease);
          return save(room, body.requestId(), cleanedInput, said, "codi", List.of(), List.of(), List.of(), List.of());
        });
      }
      if (body.sharedMaterial() != null && photos == null) {
        var share = body.sharedMaterial();
        // 비교할 앞 답은 지난 대화에 있을 수도 있다(새 대화 전에 맡긴 일).
        var earlier = share.peerRequestId() == null ? null : answered(room, share.peerRequestId().toString());
        String peer = earlier != null && share.peerLabel().equals(earlier.model()) ? earlier.question() : null;
        String report = share.review(cleanedInput, peer, sharedReview);
        return tx.execute(status -> {
          checkLease(room, lease);
          return save(room, body.requestId(), cleanedInput, report, share.modelLabel(), List.of(),
              List.of(), List.of(), CodiSharedMaterial.IMAGE.equals(cleanedInput) ? Collections.singletonList(null) : List.of());
        });
      }
      return CodiFailureLog.withRequest(body.requestId(),
          () -> generate(p, academy, room, claim.history(), body, cleanedInput, photos, lease, preview, started));
    } catch (RuntimeException failure) {
      if (body.sharedMaterial() == null || photos != null)
        CodiToolActivity.record(provider(body), CodiToolActivity.Outcome.FAILED, 0, started, clock.instant());
      logGatewayFailure(failure, body, preview, started);
      throw failure;
    } finally {
      keeper.cancel(false);
      release(room, lease);
    }
  }

  /** 휴대폰 작업 질문에 답을 넘긴 뒤 대화에 남기는 한 줄. */
  static String phoneReply(String question, String answer) {
    if (question.endsWith(" 누를까요?"))
      return f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.isYes(answer)
          ? "알겠어요. 휴대폰에서 " + question.substring(0, question.length() - " 누를까요?".length()) + "을(를) 누르고 이어서 할게요."
          : "알겠어요. 누르지 않고 멈출게요.";
    return "알겠어요. 휴대폰에서 이어서 할게요.";
  }

  /**
   * 코디 자동 점검 한 번: 실제 코디 대화 엔진(모델·F2R 도구)에 과제를 시키고 답을 돌려준다. 원장 방의 숨은 점검 대화에서 돌리고
   * 끝나면 그 대화를 지운다(원장 대화 목록·지금 대화는 그대로). 원장이 그때 대화 중이면 409(CONFLICT)로 끝난다.
   */
  Answer selfCheck(AuthenticatedPrincipal p, long academy, String question) {
    var room = room(p, academy, false);
    if (room == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "코디 방이 없습니다.");
    UUID conversation = selfCheckConversation(room.id());
    var body = new Request(UUID.randomUUID(), conversation, question, null, null, false, List.of(), false, null, List.of(), null);
    try {
      return send(p, academy, body, null);
    } finally {
      db.update("DELETE FROM codi_agent_turns WHERE room_id=? AND conversation_id=?", room.id().toString(), conversation.toString());
    }
  }

  /** 코디 시험지(CodiExam)에 쓸, 원장 코디 대화 한 턴이 받는 도구 정의 전부. 도구를 실행하지 않는다. */
  List<Map<String, Object>> examTools(AuthenticatedPrincipal p, long academy) {
    var room = room(p, academy, false);
    if (room == null || room.grant() == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "코디 연결이 없습니다.");
    try (var turn = mcp.open(p, academy, room.grant())) {
      var out = new ArrayList<Map<String, Object>>();
      out.add(CodiPhoneAction.definition());
      out.addAll(mcp.definitions(turn));
      return out;
    }
  }

  /** 훈련 통로에서 개발 Claude가 누를 수 있는 카드. 결제·송금·삭제·보내기·기록(PHONE_TAP·MCP 등)은 원장만 누른다. */
  static final Set<String> TRAINING_CARDS = Set.of("ASK_ASSISTANTS", "PHONE_START", "PHONE_CANCEL");

  /** 훈련 통로: 원장 코디의 숨은 훈련 대화에 말을 보낸다(휴대폰 손 사용 가능). */
  Answer training(AuthenticatedPrincipal p, long academy, String message) {
    var room = room(p, academy, true);
    var body = new Request(UUID.randomUUID(), trainingConversation(room.id()), message, null, null, false, List.of(), true,
        null, List.of(), null, null, null, null);
    return send(p, academy, body, null);
  }

  /** 훈련 대화의 카드 하나를 누른다. 허용된 종류(TRAINING_CARDS)만, 나머지는 원장 몫이라 거절한다. */
  Answer trainingApprove(AuthenticatedPrincipal p, long academy, String cardId) {
    var room = room(p, academy, false);
    if (room == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "코디 방이 없습니다.");
    var training = room.in(trainingConversation(room.id()));
    String type = null;
    for (var t : history(training))
      for (var c : cards(t))
        if (c.id().equals(cardId)) type = c.type();
    if (type == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "훈련 대화에 그 카드가 없습니다.");
    if (!TRAINING_CARDS.contains(type))
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "이 카드(" + type + ")는 원장님이 직접 누르셔야 합니다.");
    var body = new Request(UUID.randomUUID(), training.conversation(), null, new CodiWorkAgent.Action("APPROVE", cardId, null),
        null, false, List.of(), true, null, List.of(), null, null, null, null);
    return send(p, academy, body, null);
  }

  /** 답 뒤에 따로 끝난 압축 결과(방 id → 새 요약을 만들었는가·저장한 기억). 다음 턴 답이 한 번 가져가 화면에 알린다. */
  record FinishedCompaction(boolean compacted, List<CodiMemories.Remembered> remembered) {}
  private final Map<String, FinishedCompaction> finishedCompactions = new java.util.concurrent.ConcurrentHashMap<>();

  /** 답을 저장한 뒤 접기: 요약 모델을 부르고 요약을 저장한다(대화를 그새 지웠으면 저장하지 않는다). 실패하면 다음 턴 뒤에 다시 한다. */
  void compactLater(AuthenticatedPrincipal p, String roomId, CodiCompaction.Stored stored,
      List<CodiCompaction.Item> pending, CodiCompaction.Summarizer summarizer, String model) {
    compaction.later(roomId, () -> {
      boolean[] saved = {false};
      var done = compaction.context(stored, pending, summarizer, () -> memories.subjects(p),
          next -> tx.executeWithoutResult(status -> {
            if (!compaction.turnExists(roomId, next.throughTurnId())) return;
            compaction.storeRoom(roomId, next, model);
            saved[0] = true;
          }));
      List<CodiMemories.Remembered> remembered = List.of();
      if (saved[0] && !done.memories().isEmpty()) {
        try {
          remembered = memories.remember(p, done.memories());
        } catch (RuntimeException failure) {
          org.slf4j.LoggerFactory.getLogger(CodiAgentConversation.class)
              .warn("Codi compaction memory skipped: {}", failure.getClass().getSimpleName());
        }
      }
      if (saved[0]) finishedCompactions.put(roomId, new FinishedCompaction(true, remembered));
    });
  }

  /** 답을 만드는 동안 차례(lease)를 늘리는 간격. 차례 길이(300초)보다 짧아야 한다. */
  static final Duration LEASE_RENEW = Duration.ofSeconds(60);
  private static final java.util.concurrent.ScheduledExecutorService LEASE_KEEPER =
      java.util.concurrent.Executors.newSingleThreadScheduledExecutor(task -> {
        var thread = new Thread(task, "codi-lease-keeper");
        thread.setDaemon(true);
        return thread;
      });

  /** 아직 이 요청이 차례를 쥐고 있으면 300초 더 늘린다. 다른 요청이 가져갔으면 아무것도 바꾸지 않는다. */
  boolean renewLease(UUID room, String lease) {
    try {
      return db.update("UPDATE codi_agent_rooms SET inflight_until=? WHERE id=? AND inflight_id=?",
          Timestamp.from(clock.instant().plusSeconds(300)), room.toString(), lease) == 1;
    } catch (RuntimeException failure) {
      org.slf4j.LoggerFactory.getLogger(CodiAgentConversation.class)
          .warn("Codi lease renewal skipped: {}", failure.getClass().getSimpleName());
      return false;
    }
  }

  /** 다시 붙기: 이 requestId의 답이 대화에 저장됐으면 화면에 보일 답, 아니면 null. */
  Answer savedAnswer(AuthenticatedPrincipal p, long academy, UUID requestId) {
    var room = room(p, academy, false);
    if (room == null) return null;
    // 턴이 저장된 그 대화로 답한다(그 사이 「새 대화」를 눌렀어도 앞 대화의 턴은 앞 대화에 남는다).
    var t = answered(room, requestId.toString());
    return t == null ? null
        : new Answer(t.conversation(), t.displayReply(), cards(t), null, t.model(), null, t.tools(), t.views());
  }

  /** 내 방에서 지금 답을 만드는 요청이 있는지(차례가 아직 유효한지). 다른 서버가 돌리는 턴도 여기서 보인다. */
  boolean working(AuthenticatedPrincipal p, long academy) {
    var until = db.query("SELECT inflight_until FROM codi_agent_rooms WHERE owner_id=? AND academy_id=? AND inflight_id IS NOT NULL",
        (r, n) -> r.getTimestamp(1), p.userId(), academy);
    return !until.isEmpty() && until.getFirst() != null && until.getFirst().toInstant().isAfter(clock.instant());
  }

  /**
   * 공급자 호출 밖(도구 연결·공유 검토 등)에서 생긴 502·503·504도 원인 한 줄을 남긴다. 공급자 실패(ModelFailure)와
   * 설정 없음·한도 소진(CodiFailureLog.Logged)은 이미 그 자리에서 한 줄을 남겼으므로 건너뛴다.
   */
  private void logGatewayFailure(RuntimeException failure, Request body,
      java.util.function.Consumer<String> preview, Instant started) {
    if (!(failure instanceof ResponseStatusException status) || failure instanceof CodiMessages.ModelFailure
        || failure instanceof CodiFailureLog.Logged) return;
    int code = status.getStatusCode().value();
    if (code != 502 && code != 503 && code != 504) return;
    int tools = preview instanceof CodiToolActivity activity ? activity.steps().size() : 0;
    long elapsed = Math.max(0, java.time.Duration.between(started, clock.instant()).toMillis());
    CodiFailureLog.withRequest(body.requestId(), () -> {
      CodiFailureLog.warn(code, "conversation", "gateway_" + code, provider(body), elapsed, tools, failure);
      return null;
    });
  }

  private record Claim(Room room, List<Turn> history, Answer answer) {}

  private void release(Room room, String lease) {
    db.update(
        "UPDATE codi_agent_rooms SET inflight_id=NULL,inflight_until=NULL WHERE id=? AND"
            + " inflight_id=?",
        room.id().toString(),
        lease);
  }

  /** 화면 선택이 auto·없음이면 서버 기본값(codi.default-brain)을 따른다. */
  private String provider(Request body) {
    return brain.provider(body.brain());
  }

  /** 이 턴의 자리(학원 도구·첨부·카드 답 = WORK, 그 밖 = LIGHT, 가벼운 첫 단계 없음). 근거: CODI_MODEL_POLICY_r1 §3-1. */
  static CodiBrain.Route route(long academy, CodiAgentMcp.Turn turn, CodiGradingPhotos photos, Request body) {
    return CodiBrain.route(academy != CodiAppAccess.PERSONAL && turn != null && turn.hasCoordinatorAccess(),
        photos != null || !body.attachmentSources().isEmpty(),
        body.replyToCardId() != null && !body.replyToCardId().isBlank());
  }

  private Answer generate(
      AuthenticatedPrincipal p,
      long academy,
      Room room,
      List<Turn> history,
      Request body,
      String input,
      CodiGradingPhotos photos,
      String lease, java.util.function.Consumer<String> preview, Instant started) {
    var price = memberChat == null ? CodiMemberChat.Price.NONE
        : memberChat.price(p, clock.instant(), photos != null || !body.attachmentSources().isEmpty());
    var statements = statements(p, body);
    String question = !input.isBlank() ? input : photos == null && !statements.isEmpty()
        ? "첨부한 거래내역 파일을 확인해 주세요." : "무엇을 할까요? 첨부 자료를 확인하고 할 일을 제안해 주세요.";
    CodiAgentMcp.Turn turn = null;
    // 카페 감사회원의 앱 대화는 지피지기와 앱 안 브라우저를 서버가 이어 준다(연결 카드 없음).
    String grant = memberTurn(p, academy, body) ? mcp.memberGrant(p) : room.grant();
    if (grant != null) {
      try {
        turn = mcp.open(p, academy, grant);
        if (turn != null) turn.bindOwnerRequest(question);
        if (turn != null && photos != null)
          turn.bindAttachments(photos.items().stream().map(CodiGradingPhotos.Photo::bytes).toList());
      } catch (ResponseStatusException e) {
        if (e.getStatusCode().value() != 401) throw e;
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "F2R 연결을 다시 확인해 주세요.");
      }
    }
    try (var active = turn) {
      var activity = preview instanceof CodiToolActivity live ? live : new CodiToolActivity(preview, ignored -> {});
      var decisions = new ArrayList<CodiAgentMcp.Decision>();
      var recall = withScraps(memories.context(p, question, history.isEmpty()), p.userId(), academy, question);
      var providerPrivacy = academy == CodiAppAccess.PERSONAL
          ? (java.util.function.UnaryOperator<String>) McpRedaction::text
          : handoffPrivacy.providerPrivacy(p.forCodiAcademy(academy));
      var stored = compaction.loadRoom(room.id().toString());
      if (stored != null && stored.throughTurnId() <= room.firstTurn()) stored = null;
      long through = stored == null ? room.firstTurn() : stored.throughTurnId();
      var pending = modelHistory(history.stream().filter(t -> t.id() > through).toList(), recentImages(room, history))
          .stream()
          .map(e -> e.withText(
              providerPrivacy.apply(McpRedaction.withoutCredentials(e.question())),
              providerPrivacy.apply(McpRedaction.withoutCredentials(e.answer())))).toList();
      // 카페 감사회원은 정한 날부터 하이쿠로 답한다(요약도 하이쿠).
      boolean haiku = memberChat != null && memberChat.haiku(p, clock.instant());
      String brainChoice = haiku ? CodiBrain.CLAUDE : body.brain();
      // 자동 압축 요약·기억 후보는 백그라운드 호출이다. 일반 업무(LIGHT) 자리의 공급자·모델로 보낸다.
      boolean chatSummary = CodiBrain.OPENAI.equals(brain.provider(CodiBrain.Tier.LIGHT, brainChoice));
      String summaryModel = brain.claudeModel(haiku ? CodiBrain.Tier.CHAT : CodiBrain.Tier.LIGHT);
      CodiCompaction.Summarizer summarizer = chatSummary ? chatGpt::summarize
          : (instruction, transcript) -> messages.summarize(instruction, transcript, summaryModel);
      // 답 전에는 요약 모델을 부르지 않는다: 저장된 요약 + 그 뒤 턴으로 바로 답하고, 접기는 답을 저장한 뒤 따로 한다.
      String roomId = room.id().toString();
      var compacted = compaction.current(stored, pending);
      var earlier = finishedCompactions.remove(roomId);
      var exchanges = compacted.exchanges();
      String contentForModel = body.sharedMaterial() == null ? question
          : CodiSharedMaterial.history(question, "", body.sharedMaterial().modelLabel()).question();
      // 사용자 차례에는 사용자가 쓴 글만 간다. 기억·기기 상태·등록 비서 앱·먼저 알리기 요약은 이번 턴 맥락(캐시 밖 시스템 블록)으로 간다.
      String prompt = providerPrivacy.apply(McpRedaction.withoutCredentials(recall.forTranscript(contentForModel)));
      String memory = body.sharedMaterial() == null
          ? providerPrivacy.apply(McpRedaction.withoutCredentials(recall.forTranscript(recall.memory(question))))
              + workLog(history, room.firstTurn(), through, providerPrivacy) : "";
      String alerts = proactiveAlerts == null ? "" : proactiveAlerts.promptSummary(p, academy);
      String phoneProfile = phoneSurveys == null ? "" : phoneSurveys.note(p.userId());
      // 카페 감사회원: 채무조정 질문이면 서버가 먼저 지피지기를 찾아 맥락에 넣는다. 맞는 자료가 없으면 답 아래에 알린다.
      var found = jipijigi(p, body, question, history);
      // 도구가 이어진 회원 턴이면 금감원·새출발기금 신청을 앱 안 브라우저로 열게 한 줄 붙인다.
      String siteHint = active != null && memberTurn(p, academy, body)
          ? f2r.tutor_solution.private_tutor_solution_back.domain.phonebrowser.SiteGuides.hint(question,
              history.stream().skip(Math.max(0, history.size() - 12)).map(Turn::question).toList()) : "";
      // 원장·강사: 입시 질문이면 서버가 먼저 입시상담 DB를 찾아 맥락에 넣는다.
      String admissionsNote = admissionsFirst == null || active == null || memberTurn(p, academy, body) ? "" : admissionsFirst.note(question);
      String situation = phoneProfile + found.note() + admissionsNote + siteHint + turnContext(alerts, memory, body, mcp.phoneHelper(active))
          + f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordStatementFiles.note(statements);
      // 외부 비서에게 넘기는 글(DELEGATE message)에 학원 명단 이름이 있으면 phone_action이 도구 오류로 돌려준다(답을 바꾸지 않음).
      java.util.function.UnaryOperator<String> rosterMask = academy == CodiAppAccess.PERSONAL ? null
          : text -> handoffPrivacy.maskAttachmentText(p.forCodiAcademy(academy), text);
      var reply = CodiPhoneAction.withRosterMask(rosterMask, () -> CodiMessages.withSituation(situation,
          () -> CodiChatGpt.inRoom(roomId, () -> turns.answer(brainChoice,
          haiku ? new CodiBrain.Route(CodiBrain.Tier.CHAT, CodiBrain.Tier.CHAT) : route(academy, active, photos, body), exchanges, question, prompt, photos, active, activity,
          Boolean.TRUE.equals(body.phoneReady())))));
      activity.finish();
      var answer = reply;
      var assistantNames = body.assistantNameMap();
      // 위임 카드는 글만 넘긴다. 이번 턴에 첨부가 있었으면 그 첨부가 함께 가지 않는다는 사실을 글과 카드에 붙인다.
      boolean attached = photos != null || !body.attachmentSources().isEmpty();
      // 추천 줄은 화면 글에서 떼어 버튼으로만 보이고, 계좌를 묻는 줄은 설정 화면 링크로 바꾼다.
      var tail = CodiNextSteps.split(CodiPhoneAction.withAttachmentNote(
          CodiPhoneAction.named(answer.text(), answer.phone(), assistantNames), answer.phone(), attached), providerPrivacy);
      // 「비서방 열어줘」 같은 화면 줄은 글에서 떼어 「열기」 버튼 카드로만 보인다(CodiScreens).
      var screens = CodiScreens.split(tail.text(), academy == CodiAppAccess.PERSONAL);
      String visible = CodiTurnRecord.withoutEcho(
          CodiNextSteps.finished(screens.text(), academy != CodiAppAccess.PERSONAL, active != null && active.billingAccountMissing())) + found.footer()
          + (memberChat == null ? "" : memberChat.connectNote(p, history.isEmpty()) + memberChat.note(p, price));
      String model = CodiToolActivity.modelLabel(answer.model(), brain.provider(brainChoice));
      boolean deviceConsent = active != null && active.deviceConsentRequested();
      if (active != null)
        active.decisions().forEach(d -> decisions.add(d.withProcessing(model, started, 0)));
      // 지난 답 뒤에 따로 끝난 압축이 고른 기억(이미 저장됨)은 이번 답 아래에 「기억했어요」 줄과 [취소]로 붙이고,
      // 턴과 함께 저장해 다시 그려도 카드가 남는다(2026-12-14 실사용).
      final var rememberedCards = withRememberedCards(List.of(),
          earlier == null ? List.<CodiMemories.Remembered>of() : earlier.remembered());
      var persisted = tx.execute(
          status -> {
            checkLease(room, lease);
            // 휴대폰 카드는 턴과 함께 저장한다: 앱이 다른 앱에 갔다 돌아와 대화를 다시 그려도 카드와 버튼이 남는다(2026-12-12 실사용).
            var saved = save(
                room,
                body.requestId(),
                question,
                recall.forTranscript(McpRedaction.withoutCredentials(visible)),
                body.sharedMaterial() == null ? answer.model() : body.sharedMaterial().modelLabel(),
                decisions, activity.steps(), active == null ? List.of() : active.views(), body.attachmentSources(),
                phoneCard(answer.phone(), assistantNames, attached), rememberedCards);
            if (memberChat != null) memberChat.charge(p, price, body.requestId());
            // 이번 턴 사진은 다음 턴에 다시 볼 수 있게 최근 몇 장만 남긴다(방마다 CodiRecentImages.KEEP장).
            if (recentImages != null && photos != null)
              recentImages.keep(room.id().toString(), body.requestId().toString(), photos, clock.instant());
            var cards = CodiScreens.withScreenCards(saved.cards(), screens.screens());
            if (deviceConsent) {
              cards = new ArrayList<>(cards);
              cards.add(new Card(UUID.randomUUID().toString(), "DEVICE_CONSENT",
                  "LG ThinQ 기기 제어에 동의하면 청소기와 연결할 수 있어요.", List.of(), "consent_required", false));
            }
            return new Answer(saved.conversationId(), saved.message(), cards,
                saved.monthlyConfirmed(), saved.model(), answer.usage(), saved.tools(), saved.views(), tail.suggestions(),
                earlier != null && earlier.compacted());
          });
      // 답을 저장한 뒤: 기준을 넘었으면 접어 요약을 저장한다(다음 턴이 씀). 고른 기억은 바로 저장하고 다음 답에 알린다.
      if (compaction.due(stored, pending))
        compactLater(p, roomId, stored, pending, summarizer, chatSummary ? "ChatGPT" : "Claude");
      if (decisions.isEmpty() && !deviceConsent && answer.phone() == null) {
        boolean failed = activity.steps().stream().anyMatch(step -> "failed".equals(step.status()));
        CodiToolActivity.record(model, failed ? CodiToolActivity.Outcome.FAILED : CodiToolActivity.Outcome.COMPLETED,
            0, started, clock.instant());
      }
      return persisted;
    }
  }

  private boolean memberTurn(AuthenticatedPrincipal p, long academy, Request body) {
    return academy == CodiAppAccess.PERSONAL && body.sharedMaterial() == null && members != null && members.allows(p);
  }

  /** 회원이 아니거나 공유 자료 검토면 찾지 않는다. */
  private f2r.tutor_solution.private_tutor_solution_back.domain.mcp.JipijigiFirst.Found jipijigi(
      AuthenticatedPrincipal p, Request body, String question, List<Turn> history) {
    if (jipijigi == null || members == null || body.sharedMaterial() != null || !members.allows(p))
      return f2r.tutor_solution.private_tutor_solution_back.domain.mcp.JipijigiFirst.Found.NONE;
    return jipijigi.look(question, history.isEmpty() ? "" : history.getLast().question());
  }

  /** 이 요청을 보낸 기기의 휴대폰 조작 준비 상태와 등록한 비서 이름·번호(CodiWorkAgent와 같은 문구). */
  static String deviceNote(Request body) {
    return deviceNote(body, null);
  }

  /** helper: 이번 턴의 「코디 도우미」 상태(CodiAgentMcp.phoneHelper). null이면 그 줄이 없다. */
  static String deviceNote(Request body,
      f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Snapshot helper) {
    return CodiPhoneAction.readinessNote(Boolean.TRUE.equals(body.phoneReady()), helper) + body.assistantsNote();
  }

  /** 이번 턴 맥락(시스템의 캐시 밖 블록, 현재 시각 뒤): 먼저 알리기 요약 → 기억 자료 → 기기 상태·등록 비서 앱. 「새 대화」는 대화를 실제로 나누므로 따로 알리는 줄이 없다. */
  /** 이번 턴에 첨부한 거래내역 파일(엑셀·CSV). 파일은 컨트롤러가 미리 맡겨 둔다. */
  private List<f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordStatementFiles.Staged> statements(
      AuthenticatedPrincipal p, Request body) {
    return statementFiles == null || body.requestId() == null ? List.of()
        : statementFiles.forTurn(p.userId(), body.requestId().toString());
  }

  static String turnContext(String alerts, String memory, Request body) {
    return turnContext(alerts, memory, body, null);
  }

  static String turnContext(String alerts, String memory, Request body,
      f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneTaskRunner.Snapshot helper) {
    return (alerts == null ? "" : alerts) + (memory == null ? "" : memory) + deviceNote(body, helper);
  }

  /**
   * phone_action 카드(공유 방식과 공용 형식): type=PHONE_ACTION, phone={app,action,target,message,record}, status=먼저 권할 방식.
   * 턴과 함께 저장해 다시 그려도 카드로 보인다(V1223). 카드는 사용자가 버튼을 눌러야 기기로 넘어가며 다시 그려도 저절로 실행되지 않는다.
   */
  static List<Card> withPhoneCard(List<Card> cards, CodiPhoneAction.Plan plan) {
    return withPhoneCard(cards, plan, Map.of());
  }

  /** names: 원장이 붙인 비서 이름(칸 번호 → 이름). 위임 카드는 「비서 N」 대신 그 이름으로 보인다. */
  static List<Card> withPhoneCard(List<Card> cards, CodiPhoneAction.Plan plan, Map<Integer, String> names) {
    return withPhoneCard(cards, plan, names, false);
  }

  /** attached: 이번 턴에 사진·파일을 첨부했는가. 위임 카드면 그 첨부가 함께 가지 않는다는 줄이 붙는다. */
  static List<Card> withPhoneCard(List<Card> cards, CodiPhoneAction.Plan plan, Map<Integer, String> names, boolean attached) {
    if (plan == null) return cards;
    var all = new ArrayList<Card>(cards == null ? List.of() : cards);
    all.add(phoneCard(plan, names, attached));
    return List.copyOf(all);
  }

  /** 이 턴의 휴대폰 카드 하나(없으면 null). id는 저장돼 다시 그릴 때도 같다(화면이 「열었음」 상태를 이 id로 기억한다). */
  static Card phoneCard(CodiPhoneAction.Plan plan, Map<Integer, String> names, boolean attached) {
    if (plan == null) return null;
    return new Card(UUID.randomUUID().toString(), CodiPhoneAction.CARD,
        CodiPhoneAction.withAttachmentNote(plan.summary(names), plan, attached), List.of(),
        plan.cardStatus(), false, List.of(), plan.device());
  }

  static final String MEMORY_SAVED = "MEMORY_SAVED";

  /**
   * 자동 저장한 기억 카드마다 「기억했어요: 대상 · 내용」 줄. choices 하나(id=항목, label=취소).
   * [취소]: 새 카드면 기억 삭제 API(DELETE /memories/cards/{항목}/{id})로 물리 삭제하고, 기존 카드를 갱신했으면
   * previous(이전 대상·내용)로 기억 수정 API(PUT /memories/cards/{id})를 불러 되돌린다. 턴의 memory_cards(V1234)에 함께 저장해
   * 다시 그려도 보이고, 그때는 rememberedState가 지금 기억 상태에 맞춘다.
   */
  static List<Card> withRememberedCards(List<Card> cards, List<CodiMemories.Remembered> remembered) {
    if (remembered == null || remembered.isEmpty()) return cards;
    var all = new ArrayList<Card>(cards == null ? List.of() : cards);
    for (var entry : remembered) {
      var memory = entry.card();
      var before = entry.previous() == null ? null : Map.of("category", entry.previous().category().name(),
          "subject", entry.previous().subject(), "note", entry.previous().note());
      all.add(new Card(memory.id(), MEMORY_SAVED, rememberedSummary(memory.subject(), memory.note()),
          List.of(new CodiWorkAgent.Choice(memory.category().name(), "취소")), "saved", true, List.of(), null, before));
    }
    return List.copyOf(all);
  }

  static String rememberedSummary(String subject, String note) {
    return "기억했어요: " + subject + " · " + note;
  }

  /** 다시 그린 기억 카드: 이미 취소했다(지움·이전 값으로 되돌림). [취소] 없이 「취소됨」으로 보인다. */
  static final String MEMORY_CANCELLED = "cancelled";
  /** 다시 그린 기억 카드: 그 뒤 기억 화면이나 다른 대화에서 고쳤다. 되돌리면 고친 값을 덮으므로 [취소]를 두지 않는다. */
  static final String MEMORY_CHANGED = "changed";

  /**
   * 저장한 「기억했어요」 카드를 지금 기억(now, 지웠으면 null)에 맞춘다. 그대로면 [취소]가 남고, 지웠거나 이전 값으로 돌아갔으면 cancelled,
   * 그 밖에 바뀌었으면 changed(둘 다 선택지 없음). 문구는 저장할 때 그대로 둔다.
   */
  static Card rememberedState(Card saved, CodiMemories.Card now) {
    if (!MEMORY_SAVED.equals(saved.type())) return saved;
    if (now != null && rememberedSummary(now.subject(), now.note()).equals(saved.summary())) return saved;
    var before = saved.previous();
    boolean restored = now != null && before != null && Objects.equals(before.get("subject"), now.subject())
        && Objects.equals(before.get("note"), now.note());
    String state = now == null || restored ? MEMORY_CANCELLED : MEMORY_CHANGED;
    return new Card(saved.id(), saved.type(), saved.summary(), List.of(), state, false, List.of(), null, saved.previous());
  }

  private void checkLease(Room room, String lease) {
    String current =
        db.queryForObject(
            "SELECT inflight_id FROM codi_agent_rooms WHERE id=? FOR UPDATE",
            String.class,
            room.id().toString());
    if (!lease.equals(current))
      throw new ResponseStatusException(HttpStatus.CONFLICT, "새 대화 요청이 먼저 처리되었습니다.");
  }

  /** 지금 대화의 최근 턴(CodiRecentImages.WINDOW_TURNS) 중 첨부가 있던 턴에 남은 사진(가장 최근 KEEP장). */
  private Map<Long, List<CodiGradingPhotos.Photo>> recentImages(Room room, List<Turn> history) {
    if (recentImages == null || history.isEmpty()) return Map.of();
    var turns = history.stream().map(t -> new long[] {t.id(), t.attachmentSources().size()}).toList();
    return recentImages.recent(room.id().toString(), CodiRecentImages.window(turns));
  }

  /** 모델에 보낼 턴 원문(id 포함). 몇 턴을 넣고 무엇을 요약할지는 CodiCompaction이 정한다. images: 턴 id → 다시 붙일 사진. */
  private static List<CodiCompaction.Item> modelHistory(List<Turn> turns, Map<Long, List<CodiGradingPhotos.Photo>> images) {
    return turns.stream().map(t -> {
      boolean imported = CodiSharedMaterial.imported(t.model());
      // 카드 승인·취소 턴(서버가 쓴 글): 화면 글 + 그때 저장한 결정 기록 줄(무엇을 승인·취소했고 결과 상태가 무엇인지).
      boolean decision = !imported && t.model() == null && ("승인".equals(t.question()) || "초안 취소".equals(t.question()));
      var e = imported
          ? CodiSharedMaterial.history(t.question(), t.displayReply(), t.model())
          : new CodiMessages.Exchange(t.question(), decision ? t.displayReply() + CodiTurnRecord.recorded(t.reply())
              : "승인".equals(t.question()) ? t.displayReply() : t.reply());
      // 모델이 답한 턴에는 그 턴에 실제로 한 일(도구 결과·카드)을 시각과 함께 붙인다. 승인 영수증·연결 초안·가져온 자료는 서버 글이라 붙이지 않는다.
      boolean answered = !imported && !decision && !"승인".equals(t.question()) && !CONNECTOR_DRAFT.equals(t.model());
      String answer = answered
          ? e.answer() + CodiTurnRecord.of(t.created(), t.tools(), t.decisions().size(), t.phoneCard() != null)
          : e.answer();
      return new CodiCompaction.Item(t.id(), e.question(), answer, t.attachmentSources().size(),
          images.getOrDefault(t.id(), List.of()));
    }).toList();
  }

  /**
   * 했던 일 기록(2026-12-14): 요약으로 접혀 원문이 모델에 가지 않는 턴(id ≤ folded) 중 실제로 일한 턴의 서버 기록. 새 저장소 없이 저장된 턴에서 만든다.
   * 요청 글은 모델에 가는 대화와 같은 가림(providerPrivacy)을 거친다. 접힌 턴이 없으면 빈 글(최근 턴은 원문과 서버 기록 줄이 이미 간다).
   */
  static String workLog(List<Turn> history, long firstTurn, long folded, java.util.function.UnaryOperator<String> privacy) {
    var entries = new ArrayList<CodiWorkLog.Entry>();
    for (var t : history) {
      if (t.id() <= firstTurn || t.id() > folded || CodiSharedMaterial.imported(t.model())) continue;
      boolean decision = t.model() == null && ("승인".equals(t.question()) || "초안 취소".equals(t.question()));
      String request = decision || CONNECTOR_DRAFT.equals(t.model()) ? "" : t.question();
      String result = decision ? CodiWorkLog.decisionFact(CodiTurnRecord.recorded(t.reply()))
          : CONNECTOR_DRAFT.equals(t.model()) ? CodiTurnRecord.withoutEcho(t.reply()).strip().split("\n", 2)[0] : null;
      entries.add(new CodiWorkLog.Entry(t.created(), privacy.apply(McpRedaction.withoutCredentials(request)), t.tools(),
          decision ? 0 : t.decisions().size(), t.phoneCard() != null,
          result == null ? null : privacy.apply(McpRedaction.withoutCredentials(result))));
    }
    return CodiWorkLog.block(entries);
  }

  /** 할 줄 아는 것: 대화 저장이 확정된 뒤 기억 카드에 남긴다(실패해도 대화는 그대로). */
  private void learnAfterCommit(AuthenticatedPrincipal p, CodiWorkLog.Skill skill) {
    if (skill == null) return;
    Runnable learn = () -> {
      try {
        memories.learn(p, skill.subject(), skill.note());
      } catch (RuntimeException failure) {
        org.slf4j.LoggerFactory.getLogger(CodiAgentConversation.class)
            .info("Codi know-how skipped: {}", failure.getClass().getSimpleName());
      }
    };
    if (!org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
      learn.run();
      return;
    }
    org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
        new org.springframework.transaction.support.TransactionSynchronization() {
          @Override public void afterCommit() { learn.run(); }
        });
  }

  /** 휴대폰 작업이 끝났다(DONE): 그 앱을 다루는 길을 할 줄 아는 것에 남긴다. */
  @Override
  public void phoneDone(AuthenticatedPrincipal owner, long academy, String screen) {
    learnAfterCommit(owner, CodiWorkLog.phone(screen));
  }

  /** codi_past_conversations: 이 사용자·업무 공간의 방에서만 찾는다(방은 서버가 연 턴의 사용자·학원으로 찾는다). */
  @Override
  public Map<String, Object> pastConversations(AuthenticatedPrincipal owner, long academy, String query, Integer days) {
    if (pastConversations == null) return null;
    var room = room(owner, academy, false);
    if (room == null) return Map.of("days", days == null ? CodiPastConversations.DEFAULT_DAYS : days, "summaries", List.of(),
        "turns", List.of(), "count", 0, "note", "아직 지난 대화가 없습니다.");
    java.util.function.UnaryOperator<String> privacy = academy == CodiAppAccess.PERSONAL
        ? McpRedaction::text : handoffPrivacy.providerPrivacy(owner.forCodiAcademy(academy));
    return pastConversations.search(room.id().toString(), room.conversation().toString(), query, days, clock.instant(),
        text -> privacy.apply(McpRedaction.withoutCredentials(text)));
  }

  /** 지난 턴 첨부 안내(다시 붙이지 않은 경우). */
  static String withEarlierAttachments(String question, int count) {
    return withEarlierAttachments(question, count, 0);
  }

  /**
   * 지난 턴의 사진·첨부 안내 한 줄. resent: 이번 요청에 그 턴 사진을 몇 장 다시 붙였는가(CodiRecentImages, 최근 몇 장만).
   * 2026-12-13 원장 실사용(1차): 다시 붙이지 않은 사진을 보이는 척 지어냈다 → 이번 요청에 들어 있지 않다는 사실을 적는다.
   * 2026-12-13 원장 실사용(2차): 「지금은 볼 수 없음」만 보고 그 턴에 맞게 한 사진 설명을 지어낸 것이라며 거두었다 →
   * 그 턴의 답은 첨부를 실제로 보고 쓴 기록이라는 사실과, 남은 사진을 다시 여는 도구(recent_attachment_view)를 함께 적는다.
   */
  static String withEarlierAttachments(String question, int count, int resent) {
    if (count <= 0) return question;
    int shown = Math.max(0, Math.min(resent, count));
    String head = "(사진·첨부 " + count + "장 — 지난 턴에 보낸 것.";
    String seen = " 이 턴의 답은 그 첨부를 실제로 보고 쓴 것이므로, 답에 적은 첨부 내용은 본 것에 근거한 기록입니다"
        + "(지금 그림이 없다는 이유만으로 지어낸 것이라 고치지 않습니다).";
    String note;
    if (shown == 0)
      note = head + seen + " 이번 요청에는 그 사진이 들어 있지 않습니다. 다시 봐야 하면 recent_attachment_view로 서버에 남은 최근 사진(최대 "
          + CodiRecentImages.KEEP + "장)을 다시 보고, 남은 사진이 없으면 사용자에게 다시 보내 달라고 합니다.)";
    else if (shown == count)
      note = head + " 이 메시지에 그 사진을 다시 붙였습니다.)";
    else
      note = head + seen + " 그중 마지막 " + shown + "장은 이 메시지에 다시 붙였고, 나머지 " + (count - shown)
          + "장은 이번 요청에 들어 있지 않습니다(서버에도 남아 있지 않아 다시 보려면 사용자가 다시 보내야 합니다).)";
    return question == null || question.isBlank() ? note : question + "\n" + note;
  }

  /** 요약 모델에 넣을 첨부 사실(요약 모델은 사진을 보지 않는다). 그 턴의 답이 첨부를 보고 쓴 것이라는 사실만 남긴다. */
  static String withAttachmentFact(String question, int count) {
    if (count <= 0) return question;
    String note = "(사진·첨부 " + count + "장 — 지난 턴에 보낸 것. 그 턴의 답은 첨부를 실제로 보고 쓴 것)";
    return question == null || question.isBlank() ? note : question + "\n" + note;
  }

  private Answer decide(
      AuthenticatedPrincipal p, long academy, Room room, List<Turn> history, Request body) {
    var a = body.action();
    if (body.conversationId() == null || !Set.of("APPROVE", "DISCARD").contains(a.type()))
      throw invalid();
    for (var t : history)
      for (var d : t.decisions())
        if (d.id().equals(a.cardId())) {
          List<CodiAgentMcp.Decision> next = List.of();
          int clicks = d.approvalClicks() + 1;
          if (cards(t).isEmpty()) {
            CodiToolActivity.record(d.processingModel(), CodiToolActivity.Outcome.FAILED, clicks, d.startedAt(), clock.instant());
            throw new ResponseStatusException(HttpStatus.GONE, "승인 시간이 지났습니다.");
          }
          String result = "초안을 취소했습니다.";
          String outcomeStatus = null, outcomeJob = null;
          if (a.type().equals("APPROVE")) {
            try {
              boolean localAttendance = OWNER_ATTENDANCE.equals(d.tool()) && d.grant() == null;
              var receipt = localAttendance
                  ? ownerAttendance.confirm(p.forCodiAcademy(academy),
                      json.treeToValue(d.arguments(), DashboardAttendanceService.Decision.class))
                  : mcp.approve(p, academy, CONNECTOR_DRAFT.equals(t.model()) ? d.grant() : room.grant(), d);
              var response = json.valueToTree(receipt);
              learnAfterCommit(p, localAttendance ? CodiWorkLog.recorded("ATTENDANCE") : CodiWorkLog.approved(d.tool(), response));
              outcomeStatus = response.path("status").asText("");
              outcomeJob = response.hasNonNull("jobId") ? response.get("jobId").asText()
                  : d.arguments().hasNonNull("jobId") ? d.arguments().get("jobId").asText() : null;
              if (response.hasNonNull("jobId")
                  && response.hasNonNull("planHash")
                  && !d.tool().equals("f2r_confirm") && !localAttendance) {
                var confirmation =
                    json.createObjectNode()
                        .put("jobId", response.get("jobId").asText())
                        .put("planHash", response.get("planHash").asText());
                next =
                    List.of(
                        new CodiAgentMcp.Decision(
                            UUID.randomUUID().toString(),
                            d.grant(),
                            "f2r_confirm",
                            confirmation,
                            response.path("summary").path("title").asText("준비한 초안을 확인해 주세요."))
                            .withProcessing(d.processingModel(), d.startedAt(), clicks));
                result = "초안을 만들었습니다.";
              } else if (CodiMemories.TOOL.equals(d.tool())) {
                result = "기억 카드에 저장했어요.";
              } else if (CodiDemoTools.HOMETAX.equals(d.tool())) {
                result = "학원 PC에 부가세 입력 연습을 맡겼습니다.\n[작업 화면 보기](/codi/work-screen/" + response.get("jobId").asText() + ")";
              } else if (CodiScheduledAbsences.TOOL.equals(d.tool())) {
                result = response.get("scheduleMessage").asText();
              } else if (CodiDemoTools.EXAM.equals(d.tool())) {
                result = "다섯 문항을 게시했습니다. [디지털 모의고사 열기](" + response.get("url").asText() + ")";
              } else if (CodiDemoTools.PAYMENT.equals(d.tool())) {
                result = "시연별 (가명) · 예시 수강료 1,200원\n[카톡 공유 화면 열기](" + response.get("url").asText() + ")";
              } else if (d.noticeDraft()) {
                result = CodiApprovalReceipt.notice(response);
              } else
                result = localAttendance || d.tool().equals("f2r_confirm")
                    ? CodiApprovalReceipt.recorded(response) : CodiApprovalReceipt.format(response);
            } catch (Exception e) {
              CodiToolActivity.record(d.processingModel(), CodiToolActivity.Outcome.FAILED, clicks, d.startedAt(), clock.instant());
              if (e instanceof ResponseStatusException status) throw status;
              // 서버 쪽 실패(저장 막힘 등): 409로 끝내면 카드가 그대로 남아 다시 눌러도 같은 409, 새로 물어도 「이미 대기 중」이 됐다
              // (2026-12-15 실사용 「셋에게 물어봐」). 카드를 정리하고 무엇이 안 됐는지 대화에 남긴다.
              org.slf4j.LoggerFactory.getLogger(CodiAgentConversation.class)
                  .warn("codi card approve failed tool={} card={}", d.tool(), d.id(), e);
              throw new CardFailed(d.id(), d.displaySummary(), e);
            }
          }
          db.update(
              "UPDATE codi_agent_turns SET decisions=? WHERE id=?",
              json.writeValueAsString(
                  t.decisions().stream().filter(x -> !x.id().equals(d.id())).toList()),
              t.id());
          if (next.isEmpty()) {
            var outcome = a.type().equals("APPROVE") ? CodiToolActivity.Outcome.APPROVED : CodiToolActivity.Outcome.CANCELLED;
            Instant end = clock.instant();
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                  @Override public void afterCommit() {
                    CodiToolActivity.record(d.processingModel(), outcome, clicks, d.startedAt(), end);
                  }
                });
          }
          // 다음 턴의 모델이 「무엇을 승인·취소했고 결과가 무엇인지」를 지어내지 않게 서버 기록 한 줄을 붙인다(화면에는 안 보인다).
          String record = CodiTurnRecord.decision(clock.instant(), a.type().equals("APPROVE"), d.displaySummary(), outcomeStatus,
              outcomeJob, next.size());
          return save(
              room,
              body.requestId(),
              a.type().equals("APPROVE") ? "승인" : "초안 취소",
              result + record,
              null,
              next);
        }
    throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 처리했거나 다른 대화의 카드입니다.");
  }

  /** 승인한 카드가 서버 오류로 실행되지 못함(decide에서 던지고 send가 받는다). 그 트랜잭션은 되돌린다. */
  static final class CardFailed extends RuntimeException {
    final String cardId;
    final String summary;

    CardFailed(String cardId, String summary, Throwable cause) {
      super("card approve failed", cause);
      this.cardId = cardId;
      this.summary = summary;
    }
  }

  /**
   * 실행하지 못한 카드를 이 대화에서 빼고(같은 카드를 다시 눌러 같은 오류가 나는 고리를 끊는다) 안내 한 줄과 서버 기록을 남긴다.
   * 같은 요청(requestId)을 다시 보내면 저장된 이 답을 돌려준다. 같은 일을 다시 말하면 모델이 새 카드를 만든다.
   */
  private Answer dropFailedCard(AuthenticatedPrincipal p, long academy, Request body, CardFailed failed) {
    var current = room(p, academy, true);
    var previous = answered(current, body.requestId().toString());
    if (previous != null)
      return new Answer(previous.conversation(), previous.displayReply(), cards(previous), null, previous.model(), null,
          previous.tools(), previous.views());
    var room = current.in(chosen(current, body));
    for (var t : history(room))
      if (t.decisions().stream().anyMatch(x -> x.id().equals(failed.cardId)))
        db.update("UPDATE codi_agent_turns SET decisions=? WHERE id=?",
            json.writeValueAsString(t.decisions().stream().filter(x -> !x.id().equals(failed.cardId)).toList()), t.id());
    return save(room, body.requestId(), "승인", cardFailedReply(failed.summary) + CodiTurnRecord.failed(clock.instant(), failed.summary),
        null, List.of());
  }

  /** 실행하지 못한 카드의 안내(사용자에게 보이는 글). 카드 요약의 첫 줄(예: 「비서들에게 묻기」)로 무엇이 안 됐는지 밝힌다. */
  static String cardFailedReply(String summary) {
    String first = summary == null ? "" : summary.strip().lines().findFirst().orElse("").strip();
    String what = first.isEmpty() ? "승인한 작업" : "「" + (first.length() > 40 ? first.substring(0, 40) + "…" : first) + "」";
    return what + "을(를) 서버 오류로 시작하지 못했습니다. 아무것도 보내거나 기록하지 않았고, 이 카드는 정리했어요."
        + " 같은 요청을 다시 말씀해 주시면 새 카드를 만들게요.";
  }

  private Answer save(
      Room room,
      UUID request,
      String question,
      String reply,
      String model,
      List<CodiAgentMcp.Decision> decisions) {
    return save(room, request, question, reply, model, decisions, List.of(), List.of(), List.of());
  }

  private Answer save(Room room, UUID request, String question, String reply, String model,
      List<CodiAgentMcp.Decision> decisions, List<CodiToolActivity.Step> tools, List<View> views, List<UUID> sources) {
    return save(room, request, question, reply, model, decisions, tools, views, sources, null, List.of());
  }

  private Answer save(Room room, UUID request, String question, String reply, String model,
      List<CodiAgentMcp.Decision> decisions, List<CodiToolActivity.Step> tools, List<View> views, List<UUID> sources,
      Card phoneCard, List<Card> memoryCards) {
    Instant now = clock.instant();
    db.update(
        "INSERT INTO codi_agent_turns(room_id,request_id,question,reply,model,decisions,created_at,tool_steps,view_cards,attachment_sources,conversation_id,phone_card,"
            + "memory_cards) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)",
        room.id().toString(),
        request.toString(),
        question,
        reply,
        model,
        json.writeValueAsString(decisions),
        Timestamp.from(now), tools.isEmpty() ? null : json.writeValueAsString(tools),
        views.isEmpty() ? null : json.writeValueAsString(views),
        sources.isEmpty() ? null : json.writeValueAsString(sources), room.conversation().toString(),
        phoneCard == null ? null : json.writeValueAsString(phoneCard),
        memoryCards.isEmpty() ? null : json.writeValueAsString(memoryCards));
    var turn = new Turn(0, request.toString(), question, reply, model, decisions, now, tools, views, sources, room.conversation(),
        phoneCard, memoryCards);
    return new Answer(room.conversation(), turn.liveReply(), cards(turn), null, model, null, tools, views);
  }

  private static ResponseStatusException invalid() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, "대화 요청을 확인해 주세요.");
  }
}
