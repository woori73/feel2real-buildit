package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class JdbcPhonePortalStore implements PhonePortalStore {
  private static final String DEVICE =
      "SELECT user_id,token_hash,token_hint,enabled,revoked_at,last_seen_at FROM phone_portal_devices";
  private final JdbcTemplate db;

  JdbcPhonePortalStore(JdbcTemplate db) {
    this.db = db;
  }

  private static Instant instant(Timestamp value) {
    return value == null ? null : value.toInstant();
  }

  private static Device device(ResultSet r, int n) throws SQLException {
    return new Device(r.getLong(1), r.getString(2), r.getString(3), r.getBoolean(4),
        instant(r.getTimestamp(5)), instant(r.getTimestamp(6)));
  }

  @Override
  public Optional<Device> device(long userId) {
    return db.query(DEVICE + " WHERE user_id=?", JdbcPhonePortalStore::device, userId).stream().findFirst();
  }

  @Override
  public Optional<Device> deviceByTokenHash(String tokenHash) {
    return db.query(DEVICE + " WHERE token_hash=?", JdbcPhonePortalStore::device, tokenHash).stream().findFirst();
  }

  @Override
  public void saveToken(long userId, String tokenHash, String tokenHint, Instant now) {
    var at = Timestamp.from(now);
    db.update("INSERT INTO phone_portal_devices(user_id,token_hash,token_hint,enabled,consented_at,created_at)"
            + " VALUES (?,?,?,TRUE,?,?) ON DUPLICATE KEY UPDATE token_hash=VALUES(token_hash),"
            + " token_hint=VALUES(token_hint), enabled=TRUE, consented_at=VALUES(consented_at), revoked_at=NULL",
        userId, tokenHash, tokenHint, at, at);
  }

  @Override
  public void revoke(long userId, Instant now) {
    db.update("UPDATE phone_portal_devices SET token_hash=NULL, token_hint=NULL, revoked_at=? WHERE user_id=?",
        Timestamp.from(now), userId);
  }

  @Override
  public void setEnabled(long userId, boolean enabled) {
    db.update("UPDATE phone_portal_devices SET enabled=? WHERE user_id=?", enabled, userId);
  }

  @Override
  public void touch(long userId, Instant now) {
    db.update("UPDATE phone_portal_devices SET last_seen_at=? WHERE user_id=?", Timestamp.from(now), userId);
  }

  @Override
  public boolean globalEnabled() {
    return db.query("SELECT enabled FROM phone_portal_switch WHERE id=1", (r, n) -> r.getBoolean(1))
        .stream().findFirst().orElse(false);
  }

  @Override
  public void setGlobal(boolean enabled, long adminId, Instant now) {
    db.update("INSERT INTO phone_portal_switch(id,enabled,updated_by,updated_at) VALUES (1,?,?,?)"
            + " ON DUPLICATE KEY UPDATE enabled=VALUES(enabled), updated_by=VALUES(updated_by), updated_at=VALUES(updated_at)",
        enabled, adminId, Timestamp.from(now));
  }

  @Override
  public void logEvent(long userId, String runId, int step, String action, String outcome, Instant now) {
    db.update("INSERT INTO phone_portal_events(user_id,run_id,step,action,outcome,created_at) VALUES (?,?,?,?,?,?)",
        userId, runId, step, action, outcome, Timestamp.from(now));
  }

  @Override
  public int eventsSince(long userId, String action, Instant since) {
    Integer count = db.queryForObject("SELECT COUNT(*) FROM phone_portal_events WHERE user_id=? AND created_at>=? AND action=?",
        Integer.class, userId, Timestamp.from(since), action);
    return count == null ? 0 : count;
  }

  @Override
  public void recordTrainStep(long userId, String runId, int step, String goal, String observation, String tool,
      String argsJson, String eye, Instant now) {
    db.update("INSERT INTO phone_train_steps(user_id,run_id,step,goal,observation,tool,args_json,eye,created_at)"
            + " VALUES (?,?,?,?,?,?,?,?,?)",
        userId, runId, step, goal, observation, tool, argsJson, eye, Timestamp.from(now));
    db.update("DELETE FROM phone_train_steps WHERE user_id=? AND created_at<? LIMIT 100",
        userId, Timestamp.from(now.minus(java.time.Duration.ofDays(TRAIN_KEEP_DAYS))));
  }

  /** 학습 기록 보관 일수. */
  static final int TRAIN_KEEP_DAYS = 120;

  @Override
  public void recordAiChannelSend(long userId, String runId, String appPackage, String channelName, String textSha256,
      int textLength, String question, Instant now) {
    db.update("INSERT INTO phone_ai_channel_sends(user_id,run_id,app_package,channel_name,text_sha256,text_length,question_text,created_at)"
            + " VALUES (?,?,?,?,?,?,?,?)",
        userId, runId, appPackage, channelName, textSha256, textLength, question, Timestamp.from(now));
  }

  @Override
  public void saveScreen(String id, long userId, String runId, byte[] jpeg, Instant now, Instant expiresAt) {
    db.update("INSERT INTO phone_portal_screens(id,user_id,run_id,image,created_at,expires_at) VALUES (?,?,?,?,?,?)",
        id, userId, runId, jpeg, Timestamp.from(now), Timestamp.from(expiresAt));
  }

  @Override
  public Optional<byte[]> screen(String id, long userId, Instant now) {
    return db.query("SELECT image FROM phone_portal_screens WHERE id=? AND user_id=? AND expires_at>?",
        (r, n) -> r.getBytes(1), id, userId, Timestamp.from(now)).stream().findFirst();
  }

  @Override
  public int purgeScreens(Instant now) {
    return db.update("DELETE FROM phone_portal_screens WHERE expires_at<=?", Timestamp.from(now));
  }
}
