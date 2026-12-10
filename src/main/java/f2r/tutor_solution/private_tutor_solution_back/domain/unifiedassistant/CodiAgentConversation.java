package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.domain.thinq.LgThinQ;
import static f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiWorkAgent.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService.AttendanceRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.DashboardAttendanceService;
import java.sql.Timestamp;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiViewCards.View;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
@ConditionalOnProperty(name = "codi.engine", havingValue = "agent", matchIfMissing = true)
@RequiredArgsConstructor
class CodiAgentConversation implements CodiAgentMcp.OwnerDraftInbox {
  @org.springframework.beans.factory.annotation.Autowired private CodiChiefCompare sharedReview;
  private final CodiMemories memories;
  private static final String OWNER_ATTENDANCE = "OWNER_ATTENDANCE";
  private final DashboardAttendanceService ownerAttendance;
  private final CodiMessages messages;
  private final CodiStagingOpenAi openAi;
  private final CodiFirstSetup firstSetup;
  private final CodiStagingStudentWrites stagingWrites;
  private final CodiAgentMcp mcp;
  private final McpRateLimit rate;
  private final ObjectMapper json;
  private final JdbcTemplate db;
  private final TransactionTemplate tx;
  private final InstantSource clock;

  @org.springframework.beans.factory.annotation.Autowired
  private org.springframework.core.env.Environment environment;

  private boolean acceptanceOwner(AuthenticatedPrincipal p) {
    return "codi-env-pilot".equals(p.loginId())
        && environment.matchesProfiles("codi-staging");
  }

  private record Room(UUID id, String grant, UUID conversation, long firstTurn) {}
  // The authenticated room retains its OAuth grant. An empty question is reserved for a
  // staging conversation boundary; normal text and attachment-only requests always save a question.
  private static final String CONNECTOR_DRAFT = "MCP_OWNER_DRAFT";

  @Override
  public void store(AuthenticatedPrincipal owner, long academy, List<CodiAgentMcp.Decision> drafts) {
    if (drafts.size() != 1) throw invalid();
    tx.executeWithoutResult(status -> save(room(owner, academy, true), UUID.randomUUID(),
        "F2R 커넥터에서 요청한 초안", "내용을 확인하고 승인해 주세요.", CONNECTOR_DRAFT, drafts));
  }

  private static final String BOUNDARY = "ACCEPTANCE_START";

  private static final tools.jackson.databind.json.JsonMapper RECEIPTS = tools.jackson.databind.json.JsonMapper.builder().build();

  private record Turn(
      long id,
      String request,
      String question,
      String reply,
      String model,
      List<CodiAgentMcp.Decision> decisions,
      Instant created, List<CodiToolActivity.Step> tools, List<View> views, List<UUID> attachmentSources) {
    String displayReply() {
      if ("승인".equals(question) && reply.startsWith("처리 결과\n")) {
        try {
          return CodiApprovalReceipt.format(RECEIPTS.readTree(reply.substring("처리 결과\n".length())));
        } catch (tools.jackson.core.JacksonException ignored) {
          return CodiApprovalReceipt.DEFAULT;
        }
      }
      String visible = CodiToolPresentation.text(reply, decisions.stream().map(CodiAgentMcp.Decision::tool).toList(),
          decisions.stream().flatMap(d -> d.arguments().propertyNames().stream()).collect(java.util.stream.Collectors.toSet()));
      if (!visible.isBlank() || reply.isBlank()) return visible;
      return decisions.isEmpty() ? "도구 사용 내역을 확인해 주세요." : "아래 초안을 확인해 주세요.";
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
    String query = acceptanceOwner(p)
        ? """
          SELECT r.id,r.grant_id,t.request_id,t.id FROM codi_agent_rooms r
          LEFT JOIN codi_agent_turns t ON t.id=(SELECT MAX(b.id) FROM codi_agent_turns b
              WHERE b.room_id=r.id AND b.question='' AND b.model='ACCEPTANCE_START')
          WHERE r.owner_id=? AND r.academy_id=?
          """
        : "SELECT id,grant_id,NULL,0 FROM codi_agent_rooms WHERE owner_id=? AND academy_id=?";
    return db.query(query + (lock ? " FOR UPDATE" : ""),
            (r,n) -> new Room(UUID.fromString(r.getString(1)), r.getString(2),
                UUID.fromString(r.getString(3) == null ? r.getString(1) : r.getString(3)), r.getLong(4)),
            p.userId(), academy)
        .stream()
        .findFirst()
        .orElse(null);
  }

  private List<Turn> history(Room room) {
    return db.query(
        "SELECT id,request_id,question,reply,model,decisions,created_at,tool_steps,view_cards,attachment_sources FROM codi_agent_turns WHERE"
            + " room_id=? AND id>? ORDER BY id",
        (r, n) ->
            new Turn(
                r.getLong(1),
                r.getString(2),
                r.getString(3),
                r.getString(4),
                r.getString(5),
                List.of(json.readValue(r.getString(6), CodiAgentMcp.Decision[].class)),
                r.getTimestamp(7).toInstant(), r.getString(8) == null ? List.of() : List.of(json.readValue(r.getString(8), CodiToolActivity.Step[].class)),
                r.getString(9) == null ? List.of() : List.of(json.readValue(r.getString(9), View[].class)),
                r.getString(10) == null ? List.of() : java.util.Arrays.asList(json.readValue(r.getString(10), UUID[].class))),
        room.id().toString(), room.firstTurn());
  }

  private List<Card> cards(Turn t) {
    if (!clock.instant().isBefore(t.created().plus(Duration.ofMinutes(30)))) return List.of();
    return t.decisions().stream()
        .map(d -> new Card(d.id(), switch (d.tool()) {
          case CodiMemories.TOOL -> "PERSON_MEMORY";
          case CodiDemoTools.EXAM -> "DEMO_EXAM";
          case CodiDemoTools.PAYMENT -> "DEMO_PAYMENT";
          case CodiDemoTools.HOMETAX -> "DEMO_HOMETAX";
          default -> d.noticeDraft() ? "NOTICE" : "MCP";
        }, d.displaySummary(), List.of(), "review_required", false))
        .toList();
  }

  List<RestoredConversation> resume(AuthenticatedPrincipal p, long academy) {
    var room = room(p, academy, false);
    if (room == null) return List.of();
    return List.of(
        new RestoredConversation(
            room.conversation(),
            history(room).stream()
                .map(t -> new RestoredTurn(t.question(), t.displayReply(), cards(t), t.model(), t.tools(), t.views(), t.request(), t.attachmentSources()))
                .toList()));
  }

  UUID startAcceptance(AuthenticatedPrincipal owner, long academy) {
    if (!acceptanceOwner(owner)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    return tx.execute(status -> {
      var room = room(owner, academy, true);
      int busy = db.queryForObject("SELECT COUNT(*) FROM codi_agent_rooms WHERE id=? AND inflight_until>?",
          Integer.class, room.id().toString(), Timestamp.from(clock.instant()));
      if (busy != 0) throw new ResponseStatusException(HttpStatus.CONFLICT);
      var id = UUID.randomUUID();
      save(room, id, "", "", BOUNDARY, List.of());
      return id;
    });
  }

  boolean connected(AuthenticatedPrincipal p, long academy) {
    var room = room(p, academy, false);
    if (room == null || room.grant() == null) return false;
    try (var turn = mcp.open(p, academy, room.grant())) {
      return turn.hasCoordinatorAccess();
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
    if (openAi.enabled()) {
      if (!acceptanceOwner(p) || academy == CodiAppAccess.PERSONAL)
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "스테이징 시험 원장 계정으로 사용해 주세요.");
      var students = firstSetup.details(p.forCodiAcademy(academy)).students();
      long testStudent = stagingWrites.studentId();
      if (testStudent <= 0 || students.stream().noneMatch(student -> student.id() == testStudent))
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "가명 쓰기 전용 학생의 명단을 확인해 주세요.");
    }
    if (body.sharedMaterial() != null) body.sharedMaterial().validate(body, photos != null);
    String input = Objects.toString(body.message(), "");
    CodiChatPrivacy.rejectMobileNumber(input);
    if (body.action() == null && input.isBlank() && photos == null) throw invalid();
    input = McpRedaction.text(CodiMemories.maskAccountInput(input.strip()));
    final String cleanedInput = input;
    rate.check("codi-agent:" + p.userId(), 30);
    String lease = UUID.randomUUID().toString();
    var claim =
        tx.execute(
            status -> {
              var room = room(p, academy, true);
              if (body.conversationId() != null && !room.conversation().equals(body.conversationId()))
                throw invalid();
              var history = history(room);
              for (var previous : history)
                if (previous.request().equals(body.requestId().toString()))
                  return new Claim(
                      room,
                      history,
                      new Answer(
                          room.conversation(), previous.displayReply(), cards(previous), null, previous.model(), null, previous.tools(), previous.views()));
              var last = history.isEmpty() ? null : history.getLast();
              boolean awaitingAnswer = last != null && (last.reply().stripTrailing().endsWith("?")
                  || last.reply().stripTrailing().endsWith("？") || !cards(last).isEmpty());
              Instant now = clock.instant();
              int claimed =
                  db.update(
                      "UPDATE codi_agent_rooms SET inflight_id=?,inflight_until=? WHERE id=? AND"
                          + " (inflight_id IS NULL OR inflight_until<=?)",
                      lease,
                      Timestamp.from(now.plusSeconds(300)),
                      room.id().toString(),
                      Timestamp.from(now));
              if (claimed != 1)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "이전 답변을 마친 뒤 다시 보내 주세요.");
              if (body.voiceInput() && photos == null && body.action() == null && !awaitingAnswer
                  && incompleteVoicePhrase(cleanedInput)) {
                var answer = save(room, body.requestId(), cleanedInput, "이어서 말씀해 주시겠어요?", "규칙", List.of());
                release(room, lease);
                return new Claim(room, history, answer);
              }
              if (body.action() != null) {
                var answer = decide(p, academy, room, history, body);
                release(room, lease);
                return new Claim(room, history, answer);
              }
              return new Claim(room, history, null);
            });
    if (claim.answer() != null) return claim.answer();
    var room = claim.room();
    try {
      if (body.sharedMaterial() != null && photos == null) {
        var share = body.sharedMaterial();
        String peer = claim.history().stream()
            .filter(t -> share.peerRequestId() != null && t.request().equals(share.peerRequestId().toString())
                && share.peerLabel().equals(t.model()))
            .map(Turn::question).findFirst().orElse(null);
        String report = share.review(cleanedInput, peer, sharedReview);
        return tx.execute(status -> {
          checkLease(room, lease);
          return save(room, body.requestId(), cleanedInput, report, share.modelLabel(), List.of(),
              List.of(), List.of(), CodiSharedMaterial.IMAGE.equals(cleanedInput) ? Collections.singletonList(null) : List.of());
        });
      }
      return generate(p, academy, room, claim.history(), body, input, photos, lease, preview);
    } finally {
      release(room, lease);
    }
  }

  // A bare time and school/grade is a fragment. Complete requests and contextual replies take the normal path.
  static boolean incompleteVoicePhrase(String text) {
    return text.matches("(?:오늘|내일|어제)(?:\\s+[가-힣]{1,12}\\s*(?:초등학교|중학교|고등학교|초|중|고)(?:\\s*[1-6]\\s*학년)?)?");
  }

  private record Claim(Room room, List<Turn> history, Answer answer) {}

  private void release(Room room, String lease) {
    db.update(
        "UPDATE codi_agent_rooms SET inflight_id=NULL,inflight_until=NULL WHERE id=? AND"
            + " inflight_id=?",
        room.id().toString(),
        lease);
  }

  private Answer generate(
      AuthenticatedPrincipal p,
      long academy,
      Room room,
      List<Turn> history,
      Request body,
      String input,
      CodiGradingPhotos photos,
      String lease, java.util.function.Consumer<String> preview) {
    String question = input.isBlank() ? "무엇을 할까요? 첨부 자료를 확인하고 할 일을 제안해 주세요." : input;
    CodiAgentMcp.Turn turn = null;
    if (room.grant() != null) {
      try {
        turn = mcp.open(p, academy, room.grant());
        if (turn != null) turn.bindOwnerRequest(question);
      } catch (ResponseStatusException e) {
        if (e.getStatusCode().value() != 401) throw e;
      }
    }
    try (var active = turn) {
      var activity = preview instanceof CodiToolActivity live ? live : new CodiToolActivity(preview, ignored -> {});
      var decisions = new ArrayList<CodiAgentMcp.Decision>();
      var privateEntry = photos == null ? CodiMemories.privateEntry(question) : null;
      var reply = privateEntry != null
          ? new CodiMessages.Reply("원장님이 직접 입력해 주세요.\n[코디 기억 설정](/codi/memories#" + privateEntry.name() + ")", "기억 설정")
          : !openAi.enabled() && stagingWrites.studentId() == 0 && photos == null && academy != CodiAppAccess.PERSONAL
          ? attendance(p.forCodiAcademy(academy), active, question, body.requestId(), decisions) : null;
      if (reply == null && photos == null && LgThinQ.isRobotOrder(question)) {
        if (!LgThinQ.pilotAcademy(academy))
          reply = new CodiMessages.Reply("이 학원에서는 LG 기기 제어를 사용할 수 없어요.", null);
        else if (active == null || !active.hasDeviceControl())
          reply = new CodiMessages.Reply("청소기를 움직이려면 기기 제어에 동의해 주세요. [연결](/codi#lg-thinq)", null);
      }
      if (reply == null && academy != CodiAppAccess.PERSONAL && requiresAcademyData(question) && (active == null || !active.hasCoordinatorAccess()))
        reply = new CodiMessages.Reply("F2R 도구 연결이 필요합니다. [연결](/codi/agent/connect)", null);
      var recall = reply == null && !openAi.enabled() ? memories.context(p,question,history.isEmpty()) : new CodiMemories.Recall(question,List.of());
      if (reply == null) {
        var exchanges=modelHistory(history);
        // phone_action 은 항상 모델 도구에 있다. 직접 조작 가능 여부만 요청마다 알린다(꺼져 있으면 공유 카드만).
        String prompt = body.sharedMaterial() == null ? recall.prompt() : CodiSharedMaterial.DESCRIBE_IMAGE;
        reply = openAi.enabled()
            ? openAi.answer(exchanges, question, photos, active, activity, prompt, Boolean.TRUE.equals(body.phoneReady()))
            : Boolean.TRUE.equals(body.phoneReady())
            ? messages.answer(exchanges,question,photos,active,activity,prompt,true)
            : question.equals(prompt)
            ? messages.answer(exchanges,question,photos,active,activity)
            : messages.answer(exchanges,question,photos,active,activity,prompt);
      }
      activity.finish();
      var answer = reply;
      if (active != null) decisions.addAll(active.decisions());
      return tx.execute(
          status -> {
            checkLease(room, lease);
            var saved = save(
                room,
                body.requestId(),
                question,
                recall.forTranscript(answer.text()),
                body.sharedMaterial() == null ? answer.model() : body.sharedMaterial().modelLabel(),
                decisions, activity.steps(), active == null ? List.of() : active.views(), body.attachmentSources());
            return new Answer(saved.conversationId(), saved.message(), withPhoneCard(saved.cards(), answer.phone()),
                saved.monthlyConfirmed(), saved.model(), answer.usage(), saved.tools(), saved.views());
          });
    }
  }

  /**
   * phone_action 카드(공유 방식과 공용 형식): type=PHONE_ACTION, phone={app,action,target,message,record}, status=먼저 권할 방식.
   * 저장하지 않는다 — 지난 대화를 다시 열어도 기기로 넘어가지 않게, 방금 받은 답에만 붙는다.
   */
  static List<Card> withPhoneCard(List<Card> cards, CodiPhoneAction.Plan plan) {
    if (plan == null) return cards;
    var all = new ArrayList<Card>(cards == null ? List.of() : cards);
    all.add(new Card(UUID.randomUUID().toString(), CodiPhoneAction.CARD, plan.summary(), List.of(),
        plan.cardStatus(), false, List.of(), plan.device()));
    return List.copyOf(all);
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

  private List<CodiMessages.Exchange> modelHistory(List<Turn> turns) {
    var recent = new ArrayDeque<CodiMessages.Exchange>();
    String summary = "";

    for (var t : turns) {
      recent.addLast(CodiSharedMaterial.imported(t.model())
          ? CodiSharedMaterial.history(t.question(), t.displayReply(), t.model())
          : new CodiMessages.Exchange(t.question(), t.displayReply()));
      if (recent.size() > CodiLimits.HISTORY) {
        var earliest = recent.removeFirst();
        summary = CodiConversationSummary.add(summary, earliest.question(), earliest.answer());

      }
    }
    if (!summary.isEmpty()) recent.addFirst(new CodiMessages.Exchange("이전 대화 요약",summary));
    return List.copyOf(recent);
  }

  private CodiMessages.Reply attendance(AuthenticatedPrincipal owner, CodiAgentMcp.Turn turn,
      String question, UUID request, List<CodiAgentMcp.Decision> decisions) {
    var at =
        AssistantCommandParser.attendanceClock(
            question,
            clock.withZone(f2r.tutor_solution.private_tutor_solution_back.config.KstTime.ZONE));
    var cmd = at == null ? null : AssistantCommandParser.spokenAttendance(at.command());
    if (cmd == null) return null;
    try {
      var found =
          json.valueToTree(
              turn == null ? ownerAttendance.search(owner, new DashboardAttendanceService.Search(null, cmd.query())) : mcp.call(turn, "f2r_student_search", json.valueToTree(Map.of("query", cmd.query()))));
      var list = found.path("matches");
      if (list.size() != 1 || found.path("similarName").asBoolean(false)) return null;
      var student = list.get(0);
      var input = new AttendanceRequest(request.toString(), found.path("businessId").asLong(),
          student.path("studentId").asLong(), cmd.eventType(), null,
          at.time().format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME),
          student.path("studentRef").asText(), null, null);
      var arguments = json.createObjectNode().put("requestId", input.requestId())
          .put("businessId", input.businessId()).put("studentId", input.studentId())
          .put("studentRef", input.studentRef()).put("eventType", input.eventType())
          .put("occurredAt", input.occurredAt());
      var result = json.valueToTree(turn == null ? ownerAttendance.preview(owner, input)
          : mcp.call(turn, "f2r_attendance_mark", arguments));
      String verb =
          switch (cmd.eventType()) {
            case "ABSENT" -> "결석";
            case "LATE" -> "지각";
            case "CHECK_OUT" -> "하원";
            case "EARLY_LEAVE" -> "조퇴";
            default -> "등원";
          };
      if (turn == null && "review_required".equals(result.path("status").asText())) {
        var decision = new DashboardAttendanceService.Decision(result.get("jobId").asText(), result.get("planHash").asText());
        decisions.add(new CodiAgentMcp.Decision(UUID.randomUUID().toString(), null, OWNER_ATTENDANCE,
            json.valueToTree(decision), cmd.query() + " · " + at.time().toLocalTime() + " · " + verb));
      }
      if (turn == null ? decisions.isEmpty() : turn.decisions().isEmpty())
        return new CodiMessages.Reply(result.path("message").asText("출결 상태를 확인해 주세요."), "출결 규칙");
      return new CodiMessages.Reply(
          student.path("displayName").asText(cmd.query())
              + " "
              + at.time().toLocalTime()
              + " "
              + verb
              + " 초안입니다.",
          "출결 규칙");
    } catch (ResponseStatusException e) {
      if (e.getStatusCode().value() == 403) return null;
      throw e;
    } catch (Exception e) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "출결 초안을 확인하지 못했습니다.");
    }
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
          if (cards(t).isEmpty())
            throw new ResponseStatusException(HttpStatus.GONE, "승인 시간이 지났습니다.");
          String result = "초안을 취소했습니다.";
          if (a.type().equals("APPROVE")) {
            try {
              boolean localAttendance = OWNER_ATTENDANCE.equals(d.tool()) && d.grant() == null;
              if (localAttendance) stagingWrites.checkTool(p.userId(), "f2r_confirm", d.arguments());
              var receipt = localAttendance
                  ? ownerAttendance.confirm(p.forCodiAcademy(academy),
                      json.treeToValue(d.arguments(), DashboardAttendanceService.Decision.class))
                  : mcp.approve(p, academy, CONNECTOR_DRAFT.equals(t.model()) ? d.grant() : room.grant(), d);
              var response = json.valueToTree(receipt);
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
                            response.path("summary").path("title").asText("준비한 초안을 확인해 주세요.")));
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
                result = "안내문 초안을 저장했습니다.";
                if (response.hasNonNull("draftId"))
                  result += "\n[안내문 열기](/dashboard/parent-notices?draft=" + UUID.fromString(response.get("draftId").asText()) + ")";
              } else
                result = localAttendance || d.tool().equals("f2r_confirm") ? "승인한 내용을 기록했습니다." : CodiApprovalReceipt.format(response);
            } catch (ResponseStatusException e) {
              throw e;
            } catch (Exception e) {
              throw new ResponseStatusException(HttpStatus.CONFLICT, "처리 결과를 확인해 주세요.");
            }
          }
          db.update(
              "UPDATE codi_agent_turns SET decisions=? WHERE id=?",
              json.writeValueAsString(
                  t.decisions().stream().filter(x -> !x.id().equals(d.id())).toList()),
              t.id());
          return save(
              room,
              body.requestId(),
              a.type().equals("APPROVE") ? "승인" : "초안 취소",
              result,
              null,
              next);
        }
    throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 처리했거나 다른 대화의 카드입니다.");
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

  static boolean requiresAcademyData(String question) {
    return question.matches("(?s).*(우리\\s*학원|오늘.{0,10}(할\\s*일|수업|출결)|수강료|미납|미등원|장부|출결.{0,8}(현황|이력)).*");
  }

  private Answer save(Room room, UUID request, String question, String reply, String model,
      List<CodiAgentMcp.Decision> decisions, List<CodiToolActivity.Step> tools, List<View> views, List<UUID> sources) {
    Instant now = clock.instant();
    db.update(
        "INSERT INTO codi_agent_turns(room_id,request_id,question,reply,model,decisions,created_at,tool_steps,view_cards,attachment_sources)"
            + " VALUES (?,?,?,?,?,?,?,?,?,?)",
        room.id().toString(),
        request.toString(),
        question,
        reply,
        model,
        json.writeValueAsString(decisions),
        Timestamp.from(now), tools.isEmpty() ? null : json.writeValueAsString(tools),
        views.isEmpty() ? null : json.writeValueAsString(views),
        sources.isEmpty() ? null : json.writeValueAsString(sources));
    var turn = new Turn(0, request.toString(), question, reply, model, decisions, now, tools, views, sources);
    return new Answer(room.conversation(), turn.displayReply(), cards(turn), null, model, null, tools, views);
  }

  private static ResponseStatusException invalid() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, "대화 요청을 확인해 주세요.");
  }
}
