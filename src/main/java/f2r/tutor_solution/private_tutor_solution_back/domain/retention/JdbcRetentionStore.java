package f2r.tutor_solution.private_tutor_solution_back.domain.retention;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class JdbcRetentionStore implements RetentionStore {
  private final JdbcTemplate db;

  JdbcRetentionStore(JdbcTemplate db) {
    this.db = db;
  }

  /** 비서방 글의 created_at은 UTC LocalDateTime으로 저장된다(AssistantRoomService.now). */
  private static Timestamp utc(Instant cutoff) {
    return Timestamp.valueOf(LocalDateTime.ofInstant(cutoff, ZoneOffset.UTC));
  }

  private static String marks(int n) {
    return String.join(",", Collections.nCopies(n, "?"));
  }

  @Override
  public List<Long> oldAssistantRoomPostIds(Instant cutoff, int limit) {
    return db.queryForList("SELECT id FROM assistant_room_posts WHERE created_at<? ORDER BY created_at,id LIMIT ?",
        Long.class, utc(cutoff), limit);
  }

  @Override
  public List<String> attachmentStorageKeys(List<Long> postIds) {
    if (postIds.isEmpty()) return List.of();
    return db.queryForList("SELECT storage_key FROM assistant_room_attachments WHERE storage_key IS NOT NULL AND post_id IN ("
        + marks(postIds.size()) + ")", String.class, postIds.toArray());
  }

  @Override
  public int deleteAssistantRoomPosts(List<Long> postIds) {
    if (postIds.isEmpty()) return 0;
    return db.update("DELETE FROM assistant_room_posts WHERE id IN (" + marks(postIds.size()) + ")", postIds.toArray());
  }

  /** 휴대폰 기록은 Timestamp.from(instant)으로 넣으므로 같은 방식으로 비교한다(JdbcPhonePortalStore). */
  @Override
  public int deletePhonePortalEvents(Instant cutoff, int limit) {
    return db.update("DELETE FROM phone_portal_events WHERE created_at<? LIMIT ?", Timestamp.from(cutoff), limit);
  }

  @Override
  public int deletePhoneAiChannelSends(Instant cutoff, int limit) {
    return db.update("DELETE FROM phone_ai_channel_sends WHERE created_at<? LIMIT ?", Timestamp.from(cutoff), limit);
  }

  /** 묻기 표의 created_at도 UTC LocalDateTime(CodiAskAssistants.now). 답 줄 글을 먼저, 그다음 묻기 줄 글을 비운다. */
  @Override
  public int clearCodiAskTexts(Instant cutoff, int limit) {
    List<Long> ids = db.queryForList(
        "SELECT id FROM codi_ask_runs WHERE created_at<? AND texts_cleared_at IS NULL ORDER BY created_at,id LIMIT ?",
        Long.class, utc(cutoff), limit);
    if (ids.isEmpty()) return 0;
    db.update("UPDATE codi_ask_answers SET note=NULL, adoption_reason=NULL WHERE run_id IN (" + marks(ids.size()) + ")",
        ids.toArray());
    var args = new java.util.ArrayList<Object>();
    args.add(Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC)));
    args.addAll(ids);
    return db.update("UPDATE codi_ask_runs SET question=NULL, summary_text=NULL, texts_cleared_at=? WHERE id IN ("
        + marks(ids.size()) + ")", args.toArray());
  }
}
