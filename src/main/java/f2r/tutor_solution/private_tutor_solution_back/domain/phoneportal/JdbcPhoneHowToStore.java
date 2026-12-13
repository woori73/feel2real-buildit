package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class JdbcPhoneHowToStore implements PhoneHowToStore {
  private final JdbcTemplate db;

  JdbcPhoneHowToStore(JdbcTemplate db) {
    this.db = db;
  }

  @Override
  public Optional<Row> find(long userId, String deviceKey, String featureKey) {
    return db.query("SELECT id,question,steps_text,answer_text,source,last_success,success_count,fail_count,updated_at"
            + " FROM phone_howtos WHERE user_id=? AND device_key=? AND feature_key=?",
        (r, n) -> {
          boolean known = r.getObject(6) != null;
          return new Row(r.getLong(1), r.getString(2), steps(r.getString(3)), r.getString(4), r.getString(5),
              known ? r.getBoolean(6) : null, r.getInt(7), r.getInt(8), r.getTimestamp(9).toInstant());
        },
        userId, deviceKey, featureKey).stream().findFirst();
  }

  static List<String> steps(String text) {
    return text == null || text.isBlank() ? List.of() : Arrays.stream(text.split("\n")).filter(s -> !s.isBlank()).toList();
  }

  @Override
  public long save(long userId, String deviceKey, String featureKey, String question, List<String> steps, String answer,
      String source, Instant now) {
    var at = Timestamp.from(now);
    db.update("INSERT INTO phone_howtos(user_id,device_key,feature_key,question,steps_text,answer_text,source,created_at,updated_at)"
            + " VALUES (?,?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE question=VALUES(question), steps_text=VALUES(steps_text),"
            + " answer_text=VALUES(answer_text), source=VALUES(source), last_success=NULL, updated_at=VALUES(updated_at)",
        userId, deviceKey, featureKey, question, String.join("\n", steps), answer, source, at, at);
    return db.queryForObject("SELECT id FROM phone_howtos WHERE user_id=? AND device_key=? AND feature_key=?", Long.class,
        userId, deviceKey, featureKey);
  }

  @Override
  public void outcome(long userId, long id, boolean success, Instant now) {
    db.update("UPDATE phone_howtos SET last_success=?, " + (success ? "success_count=success_count+1" : "fail_count=fail_count+1")
        + ", updated_at=? WHERE id=? AND user_id=?", success, Timestamp.from(now), id, userId);
  }
}
