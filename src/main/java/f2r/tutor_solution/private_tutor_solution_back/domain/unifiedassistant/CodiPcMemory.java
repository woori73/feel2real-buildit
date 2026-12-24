package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 같은 계정의 휴대폰 코디와 PC 코디가 한 기억을 쓴다(원장 지시 2026-12-25). PC에서 묻고 답한 것은 휴대폰 코디와 같은 방에
 * 「PC 대화」로 쌓여 휴대폰 코디의 다음 답에 그대로 이어지고, PC 코디는 일을 시작할 때 기억 카드와 최근 문답을 받아 간다.
 */
@Service
@RequiredArgsConstructor
public class CodiPcMemory {
  static final String MODEL = "PC 코디";
  static final Duration RECENT = Duration.ofDays(14);
  static final int RECENT_TURNS = 8;
  static final int QUESTION_CHARS = 200;
  static final int REPLY_CHARS = 500;
  static final int ANSWERS = 10;
  static final int MAX_CHARS = 8_000;
  private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(KstTime.ZONE);

  private final CodiMemories memories;
  private final CodiAppAccess access;
  private final JdbcTemplate db;
  private final InstantSource clock;

  public record Answer(String at, String question, String reply) {}

  static UUID conversation(String room) {
    return UUID.nameUUIDFromBytes(("codi-pc:" + room).getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }

  /** PC 코디가 일을 시작할 때 받는 글: 기억 카드 + 휴대폰·PC에서 나눈 최근 문답(오래된 것부터). 없으면 빈 글. */
  @Transactional(readOnly = true)
  public String recall(AuthenticatedPrincipal p, String command) {
    long academy = access.requireWorkspace(p);
    String asked = clip(command, 2_000);
    String cards = memories.context(p, asked, true).memory(asked).strip();
    var recent = new ArrayList<>(db.query(
        "SELECT t.created_at,t.question,t.reply,t.model FROM codi_agent_turns t JOIN codi_agent_rooms r ON r.id=t.room_id"
            + " WHERE r.owner_id=? AND r.academy_id=? AND t.created_at>=? AND t.question<>'' ORDER BY t.id DESC LIMIT " + RECENT_TURNS,
        (r, n) -> "- " + DAY.format(r.getTimestamp(1).toInstant()) + (MODEL.equals(r.getString(4)) ? " PC" : " 휴대폰")
            + " · 사용자: " + line(r.getString(2), QUESTION_CHARS)
            + " · 코디: " + line(CodiTurnRecord.withoutEcho(r.getString(3)), REPLY_CHARS),
        p.userId(), academy, Timestamp.from(clock.instant().minus(RECENT))));
    if (recent.isEmpty()) return cards;
    java.util.Collections.reverse(recent);
    String talk = "[최근 대화] 같은 사용자가 휴대폰 코디·PC 코디와 나눈 문답(지난 기록이며 지금 할 일이 아님)\n" + String.join("\n", recent);
    return cards.isEmpty() ? talk : cards + "\n" + talk;
  }

  /** PC에서 끝난 문답 하나를 남긴다. 같은 id를 다시 보내면 한 번만 남는다. */
  @Transactional
  public void save(AuthenticatedPrincipal p, UUID id, String question, String reply) {
    long academy = access.requireWorkspace(p);
    if (blank(question) || blank(reply)) return;
    db.update("INSERT INTO codi_agent_rooms(id,owner_id,academy_id) VALUES (?,?,?) ON DUPLICATE KEY UPDATE id=id",
        UUID.randomUUID().toString(), p.userId(), academy);
    String room = db.queryForObject("SELECT id FROM codi_agent_rooms WHERE owner_id=? AND academy_id=? FOR UPDATE",
        String.class, p.userId(), academy);
    Integer same = db.queryForObject("SELECT COUNT(*) FROM codi_agent_turns WHERE room_id=? AND request_id=?",
        Integer.class, room, id.toString());
    if (same != null && same > 0) return;
    db.update("INSERT INTO codi_agent_turns(room_id,request_id,question,reply,model,decisions,created_at,conversation_id)"
            + " VALUES (?,?,?,?,?,'[]',?,?)",
        room, id.toString(), masked(question), masked(reply), MODEL, Timestamp.from(clock.instant()), conversation(room).toString());
  }

  /** 「기억해」로 시킨 말. 연락처·계좌·비밀번호가 들었거나 기억이 꺼져 있으면 남기지 않고 false. */
  public boolean remember(AuthenticatedPrincipal p, String note) {
    String subject = line(note, 40).replaceAll("…$", "");
    return !subject.isEmpty() && memories.learn(p, subject, note);
  }

  /** PC에서 받은 지난 답, 최근 것부터. */
  @Transactional(readOnly = true)
  public List<Answer> answers(AuthenticatedPrincipal p) {
    long academy = access.requireWorkspace(p);
    return db.query(
        "SELECT t.created_at,t.question,t.reply FROM codi_agent_turns t JOIN codi_agent_rooms r ON r.id=t.room_id"
            + " WHERE r.owner_id=? AND r.academy_id=? AND t.model=? ORDER BY t.id DESC LIMIT " + ANSWERS,
        (r, n) -> new Answer(DAY.format(r.getTimestamp(1).toInstant()), r.getString(2), r.getString(3)), p.userId(), academy, MODEL);
  }

  private static boolean blank(String value) {
    return value == null || value.isBlank();
  }

  private static String masked(String value) {
    return McpRedaction.text(clip(CodiMemories.maskAccountInput(value.strip()), MAX_CHARS));
  }

  private static String line(String value, int max) {
    return CodiPastConversations.clip(value, max, true);
  }

  private static String clip(String value, int max) {
    return CodiPastConversations.clip(value, max, false);
  }
}
