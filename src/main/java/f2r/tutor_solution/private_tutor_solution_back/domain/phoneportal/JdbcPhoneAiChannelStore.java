package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
class JdbcPhoneAiChannelStore implements PhoneAiChannelStore {
  private final JdbcTemplate db;

  JdbcPhoneAiChannelStore(JdbcTemplate db) {
    this.db = db;
  }

  @Override
  public List<Row> list(long userId, long academyId) {
    return db.query("SELECT id,app_package,channel_name,created_at FROM phone_ai_channels WHERE user_id=? AND academy_id=? ORDER BY id",
        (r, n) -> new Row(r.getLong(1), r.getString(2), r.getString(3), r.getTimestamp(4).toInstant()), userId, academyId);
  }

  @Override
  public long add(long userId, long academyId, String appPackage, String channelName, Instant now) {
    var keys = new GeneratedKeyHolder();
    try {
      db.update(connection -> {
        var statement = connection.prepareStatement("INSERT INTO phone_ai_channels(user_id,academy_id,app_package,channel_name,created_at)"
            + " VALUES (?,?,?,?,?)", new String[] {"id"});
        statement.setLong(1, userId);
        statement.setLong(2, academyId);
        statement.setString(3, appPackage);
        statement.setString(4, channelName);
        statement.setTimestamp(5, Timestamp.from(now));
        return statement;
      }, keys);
    } catch (DuplicateKeyException duplicate) {
      throw new IllegalStateException("이미 허용한 채널이에요.");
    }
    return keys.getKey().longValue();
  }

  @Override
  public boolean delete(long userId, long academyId, long id) {
    return db.update("DELETE FROM phone_ai_channels WHERE id=? AND user_id=? AND academy_id=?", id, userId, academyId) == 1;
  }
}
