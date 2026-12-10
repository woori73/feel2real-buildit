package f2r.tutor_solution.private_tutor_solution_back.domain.user.privacy;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.sql.DriverManager;
import org.flywaydb.core.api.migration.Context;
import org.junit.jupiter.api.Test;

class ParentPhoneFieldTest {
  private final ParentPhoneField field = new ParentPhoneField("test-only-purpose-specific-key", "");
  private static final String SAMPLE = "010-0000-0046";

  @Test
  void givenParentContact_whenEncrypted_thenUniqueCiphertextsAndExactInternalMatch() {
    String stored = field.convertToDatabaseColumn(SAMPLE);
    assertThat(stored).startsWith("gcm1:").doesNotContain(SAMPLE).isNotEqualTo(field.convertToDatabaseColumn(SAMPLE));
    assertThat(field.convertToEntityAttribute(stored)).isEqualTo(SAMPLE);
    assertThatThrownBy(() -> field.convertToEntityAttribute(SAMPLE)).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> new ParentPhoneField("wrong-key", "").convertToEntityAttribute(stored))
        .isInstanceOf(IllegalStateException.class).hasMessageNotContaining(SAMPLE);
  }

  @Test
  void givenMaskedResponse_whenEditingOtherFields_thenDoNotReplaceOriginalContact() {
    String masked = ParentPhoneField.mask(SAMPLE);
    assertThat(masked).isEqualTo("••••-0046");
    assertThat(ParentPhoneField.forUpdate(masked, SAMPLE)).isEqualTo(SAMPLE);
    assertThat(ParentPhoneField.forUpdate(null, SAMPLE)).isNull();
    assertThat(ParentPhoneField.mask(null)).isNull();
  }

  @Test
  void givenTwoLegacyTables_whenBackfillingAndRetrying_thenOnlyCiphertextAndNullRemain() throws Exception {
    try (var connection = DriverManager.getConnection("jdbc:h2:mem:parent_phone_backfill")) {
      var statement = connection.createStatement();
      var context = mock(Context.class);
      when(context.getConnection()).thenReturn(connection);
      for (var table : java.util.List.of("students", "easy_students")) {
        statement.execute("CREATE TABLE " + table + " (student_id BIGINT PRIMARY KEY, parent_phone VARCHAR(192))");
        try (var insert = connection.prepareStatement("INSERT INTO " + table + " VALUES (46, ?)")) {
          insert.setString(1, SAMPLE);
          insert.executeUpdate();
        }
        statement.execute("INSERT INTO " + table + " VALUES (47, NULL)");
      }
      var migration = new V1205__encrypt_parent_phone(field);
      migration.migrate(context);
      String[] first = new String[2];
      int pass = 0;
      for (var table : java.util.List.of("students", "easy_students")) {
        try (var result = statement.executeQuery("SELECT parent_phone FROM " + table + " ORDER BY student_id")) {
          assertThat(result.next()).isTrue();
          first[pass++] = result.getString(1);
          assertThat(field.convertToEntityAttribute(result.getString(1))).isEqualTo(SAMPLE);
          assertThat(result.next()).isTrue();
          assertThat(result.getString(1)).isNull();
        }
      }
      migration.migrate(context);
      try (var result = statement.executeQuery("SELECT parent_phone FROM easy_students WHERE student_id=46")) {
        assertThat(result.next()).isTrue();
        assertThat(result.getString(1)).isEqualTo(first[1]);
      }
    }
  }
}
