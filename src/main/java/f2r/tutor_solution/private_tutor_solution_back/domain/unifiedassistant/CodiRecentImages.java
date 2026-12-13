package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import com.anthropic.models.messages.Base64ImageSource;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 코디 대화의 최근 사진(V1226 codi_agent_turn_images). 사진을 보낸 뒤 「방금 사진 다시 확인해 줘」처럼 이어 묻는 턴에서 모델이
 * 실제 사진을 다시 보게 한다(2026-12-13 원장 실사용: 지난 턴 사진이 글 한 줄로만 가서 「보인다」「안 보인다」가 엇갈림).
 *
 * <p>모델에 보낸 크기(CodiGradingPhotos.forModel)의 사진만, 방마다 가장 최근 KEEP장까지 둔다. 새 사진이 저장되면 그보다 오래된 사진은
 * 바로 물리 삭제하고, 턴을 지우면 FK CASCADE로 함께 지워진다. 다시 붙이는 범위는 지금 대화의 최근 WINDOW_TURNS턴 안이다.
 * 그 밖(요약으로 접힌 턴·창 밖 턴·앞 대화)의 남은 사진은 모델이 recent_attachment_view로 골라 다시 본다({@link #recent(long, long)}).
 */
@Component
class CodiRecentImages implements f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp.RecentAttachments {
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CodiRecentImages.class);
  /** 다시 붙이는 사진 수(방마다 이만큼만 남긴다). */
  static final int KEEP = 3;
  /** 이만큼 지난 턴의 사진은 다시 붙이지 않는다(글 기록만 남음). */
  static final int WINDOW_TURNS = 10;

  record Stored(long turnId, int position, CodiGradingPhotos.Photo photo) {}

  private final JdbcTemplate db;

  CodiRecentImages(JdbcTemplate db) {
    this.db = db;
  }

  /**
   * 방금 저장한 턴(room·requestId)의 사진 중 마지막 KEEP장을 남기고, 방의 사진을 최근 KEEP장으로 줄인다. 답 저장과 같은 트랜잭션 안에서
   * 부른다. 실패해도 답 저장은 막지 않는다(다음 턴에 그 사진이 글 한 줄로만 갈 뿐).
   */
  void keep(String room, String requestId, CodiGradingPhotos photos, Instant now) {
    if (photos == null || photos.items().isEmpty()) return;
    try {
      var items = photos.items();
      for (int i = Math.max(0, items.size() - KEEP); i < items.size(); i++) {
        var photo = items.get(i);
        db.update("INSERT INTO codi_agent_turn_images(room_id,turn_id,position,media_type,bytes,created_at)"
                + " SELECT ?,id,?,?,?,? FROM codi_agent_turns WHERE room_id=? AND request_id=?",
            room, i, photo.mediaType().asString(), photo.bytes(), Timestamp.from(now), room, requestId);
      }
      db.update("DELETE FROM codi_agent_turn_images WHERE room_id=? AND id NOT IN (SELECT id FROM ("
          + "SELECT id FROM codi_agent_turn_images WHERE room_id=? ORDER BY turn_id DESC, position DESC LIMIT " + KEEP
          + ") newest)", room, room);
    } catch (RuntimeException failure) {
      LOG.warn("Codi recent images skipped: {}", failure.getClass().getSimpleName());
    }
  }

  /** 이 턴들(지금 대화의 최근 턴 중 첨부가 있던 것)에 남은 사진 중 가장 최근 KEEP장. 턴 id → 그 턴의 사진(보낸 순서). */
  Map<Long, List<CodiGradingPhotos.Photo>> recent(String room, List<Long> turnIds) {
    if (turnIds == null || turnIds.isEmpty()) return Map.of();
    try {
      String marks = String.join(",", Collections.nCopies(turnIds.size(), "?"));
      var args = new ArrayList<Object>();
      args.add(room);
      args.addAll(turnIds);
      var rows = db.query("SELECT turn_id,position,media_type,bytes FROM codi_agent_turn_images WHERE room_id=? AND turn_id IN ("
              + marks + ")",
          (r, n) -> new Stored(r.getLong(1), r.getInt(2), new CodiGradingPhotos.Photo("지난 사진",
              r.getBytes(4), Base64ImageSource.MediaType.of(r.getString(3)))),
          args.toArray());
      return pick(rows, KEEP);
    } catch (RuntimeException failure) {
      LOG.warn("Codi recent images unavailable: {}", failure.getClass().getSimpleName());
      return Map.of();
    }
  }

  /**
   * recent_attachment_view: 이 사용자·학원 방에 남은 사진(가장 최근이 앞, 최대 KEEP장). 방은 서버가 연 턴의 사용자·학원으로만 찾는다.
   * 시각은 그 턴의 시각(지난 턴 서버 기록과 같은 시각)이고, 그 턴의 사진 수·순서와 지금 대화의 사진인지를 함께 준다.
   */
  @Override
  public List<f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp.RecentAttachment> recent(long owner, long academy) {
    try {
      var rows = db.query("SELECT i.position,i.media_type,i.bytes,t.created_at,"
              + " (SELECT COALESCE(MAX(s.position),0)+1 FROM codi_agent_turn_images s WHERE s.turn_id=i.turn_id),"
              + " t.conversation_id=COALESCE(r.conversation_id,r.id)"
              + " FROM codi_agent_turn_images i JOIN codi_agent_turns t ON t.id=i.turn_id"
              + " JOIN codi_agent_rooms r ON r.id=i.room_id WHERE r.owner_id=? AND r.academy_id=?"
              + " ORDER BY i.turn_id DESC, i.position DESC LIMIT " + KEEP,
          (r, n) -> new Row(r.getInt(1), r.getString(2), r.getBytes(3), r.getTimestamp(4).toInstant(), r.getInt(5),
              r.getBoolean(6)),
          owner, academy);
      return rows.stream().map(Row::attachment).toList();
    } catch (RuntimeException failure) {
      LOG.warn("Codi recent images unavailable: {}", failure.getClass().getSimpleName());
      return List.of();
    }
  }

  /**
   * 한 줄. sent: 그 턴에 남은 사진의 가장 큰 순서+1(오래된 사진부터 지우므로 그 턴의 마지막 사진은 남아 있어 보낸 장수와 같다).
   */
  record Row(int position, String mediaType, byte[] bytes, Instant sentAt, int sent, boolean thisConversation) {
    f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp.RecentAttachment attachment() {
      return new f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp.RecentAttachment(sentAt, position + 1,
          Math.max(sent, position + 1), mediaType, bytes, thisConversation);
    }
  }

  /** 가장 최근(턴 id·순서가 큰) keep장을 고르고, 턴별로 보낸 순서대로 묶는다. */
  static Map<Long, List<CodiGradingPhotos.Photo>> pick(List<Stored> rows, int keep) {
    var newest = rows.stream()
        .sorted(Comparator.comparingLong(Stored::turnId).thenComparingInt(Stored::position).reversed())
        .limit(Math.max(0, keep)).toList();
    var byTurn = new TreeMap<Long, List<Stored>>();
    for (var row : newest) byTurn.computeIfAbsent(row.turnId(), id -> new ArrayList<>()).add(row);
    var out = new LinkedHashMap<Long, List<CodiGradingPhotos.Photo>>();
    byTurn.forEach((turn, list) -> out.put(turn,
        list.stream().sorted(Comparator.comparingInt(Stored::position)).map(Stored::photo).toList()));
    return out;
  }

  /** 다시 붙일 사진을 찾을 턴: 대화의 마지막 WINDOW_TURNS턴 중 첨부가 있던 턴. turns: (턴 id, 첨부 수)를 오래된 순서로. */
  static List<Long> window(List<long[]> turns) {
    var out = new ArrayList<Long>();
    for (var turn : turns.subList(Math.max(0, turns.size() - WINDOW_TURNS), turns.size()))
      if (turn[1] > 0) out.add(turn[0]);
    return out;
  }
}
