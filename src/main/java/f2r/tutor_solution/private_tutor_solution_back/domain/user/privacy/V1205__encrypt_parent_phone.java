package f2r.tutor_solution.private_tutor_solution_back.domain.user.privacy;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.stereotype.Component;

@Component
public class V1205__encrypt_parent_phone extends BaseJavaMigration {
  private record Entry(long id, String value) {}
  private final ParentPhoneField field;

  public V1205__encrypt_parent_phone(ParentPhoneField field) {
    this.field = field;
  }

  @Override
  public void migrate(Context context) throws SQLException {
    for (String table : List.of("students", "easy_students")) backfill(context.getConnection(), table);
  }

  private void backfill(Connection connection, String table) throws SQLException {
    try (var select = connection.prepareStatement(
            "SELECT student_id,parent_phone FROM " + table
                + " WHERE student_id>? AND parent_phone IS NOT NULL ORDER BY student_id LIMIT 500");
        var update = connection.prepareStatement(
            "UPDATE " + table + " SET parent_phone=? WHERE student_id=? AND LEFT(parent_phone,5)<>'gcm1:'")) {
      long last = Long.MIN_VALUE;
      while (true) {
        var rows = new ArrayList<Entry>();
        select.setLong(1, last);
        try (var result = select.executeQuery()) {
          while (result.next()) rows.add(new Entry(result.getLong(1), result.getString(2)));
        }
        if (rows.isEmpty()) return;
        for (var row : rows) {
          if (row.value().startsWith(ParentPhoneField.PREFIX)) {
            field.convertToEntityAttribute(row.value());
            continue;
          }
          update.setString(1, field.encrypt(row.value()));
          update.setLong(2, row.id());
          update.addBatch();
        }
        update.executeBatch();
        last = rows.getLast().id();
      }
    }
  }
}
