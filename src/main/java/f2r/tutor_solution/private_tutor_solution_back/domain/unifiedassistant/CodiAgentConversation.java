package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiWorkAgent.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService.AttendanceRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.DashboardAttendanceService;
import java.sql.Timestamp;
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
class CodiAgentConversation {
  private static final String OWNER_ATTENDANCE = "OWNER_ATTENDANCE";
  private final DashboardAttendanceService ownerAttendance;
  private final CodiMessages messages;
  private final CodiMemory memory;
  private final CodiAgentMcp mcp;
  private final McpRateLimit rate;
  private final ObjectMapper json;
  private final JdbcTemplate db;
  private final TransactionTemplate tx;
  private final InstantSource clock;

  private record Room(UUID id, String grant) {}

  private record Turn(
      long id,
      String request,
      String question,
      String reply,
      String model,
      List<CodiAgentMcp.Decision> decisions,
      Instant created, String category) {}

  private Room room(AuthenticatedPrincipal p, long academy, boolean lock) {
    if (lock)
      db.update(
          "INSERT INTO codi_agent_rooms(id,owner_id,academy_id) VALUES (?,?,?) ON DUPLICATE KEY"
              + " UPDATE id=id",
          UUID.randomUUID().toString(),
          p.userId(),
          academy);
    return db
        .query(
            "SELECT id,grant_id FROM codi_agent_rooms WHERE owner_id=? AND academy_id=?"
                + (lock ? " FOR UPDATE" : ""),
            (r, n) -> new Room(UUID.fromString(r.getString(1)), r.getString(2)),
            p.userId(),
            academy)
        .stream()
        .findFirst()
        .orElse(null);
  }

  private List<Turn> history(Room room) {
    return db.query(
        "SELECT id,request_id,question,reply,model,decisions,created_at,memory_category FROM codi_agent_turns WHERE"
            + " room_id=? ORDER BY id",
        (r, n) ->
            new Turn(
                r.getLong(1),
                r.getString(2),
                r.getString(3),
                r.getString(4),
                r.getString(5),
                List.of(json.readValue(r.getString(6), CodiAgentMcp.Decision[].class)),
                r.getTimestamp(7).toInstant(), r.getString(8)),
        room.id().toString());
  }

  private List<Card> cards(Turn t) {
    if (!clock.instant().isBefore(t.created().plus(Duration.ofMinutes(30)))) return List.of();
    return t.decisions().stream()
        .map(d -> new Card(d.id(), "MCP", d.summary(), List.of(), "review_required", false))
        .toList();
  }

  List<RestoredConversation> resume(AuthenticatedPrincipal p, long academy) {
    var room = room(p, academy, false);
    if (room == null) return List.of();
    return List.of(
        new RestoredConversation(
            room.id(),
            history(room).stream()
                .map(t -> new RestoredTurn(t.question(), t.reply(), cards(t), t.model()))
                .toList()));
  }

  boolean connected(AuthenticatedPrincipal p, long academy) {
    var room = room(p, academy, false);
    if (room == null || room.grant() == null) return false;
    try (var turn = mcp.open(p, academy, room.grant())) {
      return true;
    } catch (ResponseStatusException e) {
      if (e.getStatusCode().value() == 401) return false;
      throw e;
    }
  }

  public Answer send(
      AuthenticatedPrincipal p, long academy, Request body, CodiGradingPhotos photos) {
    if (body == null || body.requestId() == null) throw invalid();
    String input = Objects.toString(body.message(), "");
    if (input.matches("(?si).*(비밀번호|카드\\s*번호|인증서\\s*암호|password|cvv|cvc)\\s*[:=은는]?\\s*\\S+.*"))
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "인증 정보는 대화에 입력하지 마세요.");
    input = CodiMemory.clean(input);
    if (input.length() > CodiLimits.INPUT
        || body.action() == null && input.isBlank() && photos == null) throw invalid();
    input = input.strip();
    rate.check("codi-agent:" + p.userId(), 30);
    String lease = UUID.randomUUID().toString();
    var claim =
        tx.execute(
            status -> {
              var room = room(p, academy, true);
              if (body.conversationId() != null && !room.id().equals(body.conversationId()))
                throw invalid();
              var history = history(room);
              for (var previous : history)
                if (previous.request().equals(body.requestId().toString()))
                  return new Claim(
                      room,
                      history,
                      new Answer(
                          room.id(), previous.reply(), cards(previous), null, previous.model()));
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
      return generate(p, academy, room, claim.history(), body, input, photos, lease);
    } finally {
      release(room, lease);
    }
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
      String lease) {
    String rawQuestion = input.isBlank() ? "무엇을 할까요? 첨부 자료를 확인하고 할 일을 제안해 주세요." : input;
    String roomId = room.id().toString();
    var enabled = memory.settings(roomId);
    var kind = CodiMemory.category(rawQuestion);
    if (kind.sensitive()) {
      if (CodiMemory.tags(rawQuestion,"").containsAll(EnumSet.of(CodiMemory.Category.CONTACT,CodiMemory.Category.ACCOUNT)))
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "연락처와 계좌는 따로 기억해 주세요.");
      boolean hasNumber = rawQuestion.matches("(?s).*\\d(?:[- .]*\\d){6,}.*");
      if (hasNumber && !enabled.get(kind)) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, kind.label + " 기억이 꺼져 있습니다.");
      }
      if (hasNumber && (rawQuestion.contains("기억") || rawQuestion.contains("저장")) && photos == null) {
        return tx.execute(status -> {
          lockLease(roomId, lease);
          if (!memory.settings(roomId).get(kind)) throw new ResponseStatusException(HttpStatus.CONFLICT, "기억 설정이 변경되었습니다.");
          var result = save(room, body.requestId(), kind.label + " 기억 요청", kind.label + "를 기억했습니다.", "코디 기억", List.of());
          memory.tag(roomId, body.requestId(), kind, rawQuestion, true);
          return result;
        });
      }
      if (hasNumber) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "민감한 번호는 기억해 달라고 요청할 때만 입력해 주세요.");
      if (enabled.get(kind) && photos == null && rawQuestion.matches("(?s).*(알려|뭐|기억|찾아|보여|어떻게 돼).*")) {
        return tx.execute(status -> {
          lockLease(roomId, lease);
          if (!memory.settings(roomId).get(kind)) throw new ResponseStatusException(HttpStatus.CONFLICT, "기억 설정이 변경되었습니다.");
          var terms=Arrays.stream(rawQuestion.split("[^가-힣a-zA-Z0-9]+"))
              .map(t -> t.replaceFirst("(이의|에게|이네|의|이|네)$", ""))
              .filter(t -> t.length()>1 && !t.matches("연락처.*|전화.*|학부모.*|어머.*|번호.*|계좌.*|계산.*|알려.*|기억.*|보여.*|저장.*")).toList();
          var matches=memory.entries(roomId,kind).stream().map(CodiMemory.Entry::question)
              .filter(q -> terms.stream().anyMatch(q::contains)).distinct().toList();
          String display=matches.size()==1 ? matches.getFirst() : matches.isEmpty() ? "누구의 "+kind.label+"를 찾을까요?" : "어느 기억인지 조금 더 알려 주세요.";
          var result=save(room,body.requestId(),kind.label+" 조회", "기억을 확인했습니다.", "코디 기억", List.of());
          memory.tag(roomId,body.requestId(),kind,null,false);
          return new Answer(result.conversationId(),display,List.of(),null,result.model());
        });
      }
    }
    CodiChatPrivacy.rejectMobileNumber(rawQuestion);
    String question = McpRedaction.text(rawQuestion);
    CodiAgentMcp.Turn turn = null;
    if (room.grant() != null) {
      try {
        turn = mcp.open(p, academy, room.grant());
      } catch (ResponseStatusException e) {
        if (e.getStatusCode().value() != 401) throw e;
      }
    }
    try (var active = turn) {
      var decisions = new ArrayList<CodiAgentMcp.Decision>();
      var reply = photos == null
          ? attendance(p.forCodiAcademy(academy), active, question, body.requestId(), decisions) : null;
      if (reply == null)
        reply =
            messages.answer(
                modelHistory(history, enabled),
                question,
                photos,
                active);
      var answer = reply;
      if (active != null) decisions.addAll(active.decisions());
      return tx.execute(
          status -> {
            lockLease(roomId, lease);
            String cleanReply = McpRedaction.text(CodiMemory.clean(answer.text()));
            var tags = CodiMemory.tags(question, cleanReply);
            var latest = memory.settings(roomId);
            boolean keep = tags.stream().allMatch(c -> latest.get(c) && !c.sensitive());
            save(room, body.requestId(), keep ? question : CodiMemory.OMITTED,
                keep ? cleanReply : CodiMemory.OMITTED, answer.model(), decisions);
            memory.tag(roomId,body.requestId(),tags,null,keep);
            return new Answer(room.id(),cleanReply,
                cards(new Turn(0,"","","",answer.model(),decisions,clock.instant(),null)),null,answer.model());
          });
    }
  }

  private void lockLease(String room, String lease) {
    var current = db.queryForObject("SELECT inflight_id FROM codi_agent_rooms WHERE id=? FOR UPDATE",String.class,room);
    if (!lease.equals(current)) throw new ResponseStatusException(HttpStatus.CONFLICT,"대화 상태가 변경되었습니다.");
  }

  private List<CodiMessages.Exchange> modelHistory(List<Turn> history, Map<CodiMemory.Category,Boolean> enabled) {
    var recent = new ArrayDeque<CodiMessages.Exchange>();
    String summary = "";
    int chars = 0;
    for (var t : history) {
      if ("ERASED".equals(t.category())) continue;
      var tags = t.category()==null ? CodiMemory.tags(t.question(),t.reply()) : CodiMemory.decode(t.category());
      if (tags.stream().anyMatch(c -> c.sensitive() || !enabled.get(c))) continue;
      var item = new CodiMessages.Exchange(CodiMemory.clean(t.question()),CodiMemory.clean(t.reply()));
      recent.add(item);
      chars += item.question().length()+item.answer().length();
      while (chars > 48000 && !recent.isEmpty()) {
        var oldest=recent.removeFirst();
        summary=CodiConversationSummary.add(summary,oldest.question(),oldest.answer());
        chars-=oldest.question().length()+oldest.answer().length();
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
              var receipt = localAttendance
                  ? ownerAttendance.confirm(p.forCodiAcademy(academy),
                      json.treeToValue(d.arguments(), DashboardAttendanceService.Decision.class))
                  : mcp.approve(p, academy, room.grant(), d);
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
              } else
                result = localAttendance || d.tool().equals("f2r_confirm") ? "승인한 내용을 기록했습니다." : "처리 결과\n" + response;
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
    Instant now = clock.instant();
    db.update(
        "INSERT INTO codi_agent_turns(room_id,request_id,question,reply,model,decisions,created_at)"
            + " VALUES (?,?,?,?,?,?,?)",
        room.id().toString(),
        request.toString(),
        question,
        reply,
        model,
        json.writeValueAsString(decisions),
        Timestamp.from(now));
    var turn = new Turn(0, request.toString(), question, reply, model, decisions, now, null);
    return new Answer(room.id(), reply, cards(turn), null, model);
  }

  private static ResponseStatusException invalid() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, "대화 요청을 확인해 주세요.");
  }
}
