package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class JdbcPhoneRecipeStore implements PhoneRecipeStore {
  private static final String COLUMNS =
      "id,app_package,feature_key,app_version,steps_json,success_count,fail_count,last_success_at FROM phone_app_recipes";
  private final JdbcTemplate db;

  JdbcPhoneRecipeStore(JdbcTemplate db) {
    this.db = db;
  }

  @Override
  public Optional<Row> find(String appPackage, String featureKey, String deviceFamily) {
    if (appPackage == null)
      return db.query("SELECT " + COLUMNS + " WHERE feature_key=? AND device_family=? ORDER BY success_count DESC, id LIMIT 1",
          JdbcPhoneRecipeStore::row, featureKey, deviceFamily).stream().findFirst();
    return db.query("SELECT " + COLUMNS + " WHERE app_package=? AND feature_key=? AND device_family=?",
        JdbcPhoneRecipeStore::row, appPackage, featureKey, deviceFamily).stream().findFirst();
  }

  private static Row row(ResultSet r, int n) throws SQLException {
    var last = r.getTimestamp(8);
    return new Row(r.getLong(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5), r.getInt(6), r.getInt(7),
        last == null ? null : last.toInstant());
  }

  @Override
  public long saveSuccess(String appPackage, String featureKey, String deviceFamily, String appVersion, String stepsJson,
      Instant now) {
    var at = Timestamp.from(now);
    db.update("INSERT INTO phone_app_recipes(app_package,feature_key,device_family,app_version,steps_json,success_count,"
            + "last_success_at,created_at,updated_at) VALUES (?,?,?,?,?,1,?,?,?) ON DUPLICATE KEY UPDATE"
            + " app_version=VALUES(app_version), steps_json=VALUES(steps_json), success_count=success_count+1,"
            + " last_success_at=VALUES(last_success_at), updated_at=VALUES(updated_at)",
        appPackage, featureKey, deviceFamily, appVersion, stepsJson, at, at, at);
    return db.queryForObject("SELECT id FROM phone_app_recipes WHERE app_package=? AND feature_key=? AND device_family=?",
        Long.class, appPackage, featureKey, deviceFamily);
  }

  @Override
  public void outcome(long id, boolean success, Instant now) {
    var at = Timestamp.from(now);
    db.update(success
        ? "UPDATE phone_app_recipes SET success_count=success_count+1, last_success_at=?, updated_at=? WHERE id=?"
        : "UPDATE phone_app_recipes SET fail_count=fail_count+1, last_fail_at=?, updated_at=? WHERE id=?", at, at, id);
  }
}
