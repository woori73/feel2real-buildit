package f2r.tutor_solution.private_tutor_solution_back.domain.user.privacy;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.FlywayRepairConfig;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.migration.Context;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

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
  void givenProductionWithoutAKey_whenStartingAndWriting_thenStartupSucceedsAndContactWriteFailsVisibly() {
    var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(ParentPhoneField.class);
    var events = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
    events.start();
    logger.addAppender(events);
    try {
      var missing = new ParentPhoneField("", "unused-test-fallback", true);
      assertThat(missing.ready()).isFalse();
      assertThat(missing.convertToDatabaseColumn(null)).isNull();
      assertThatThrownBy(() -> missing.convertToDatabaseColumn(SAMPLE))
          .isInstanceOf(org.springframework.web.server.ResponseStatusException.class)
          .hasMessageContaining("503")
          .hasMessageNotContaining(SAMPLE);
      assertThat(events.list).anyMatch(event -> event.getLevel() == ch.qos.logback.classic.Level.ERROR
          && event.getFormattedMessage().contains("PARENT_PHONE_ENCRYPTION_KEY"));
    } finally {
      logger.detachAppender(events);
      events.stop();
    }
  }

  @Test
  void givenProdProfileAndNoKey_whenFlywayStartsWithLegacyData_thenContextStartsAndBackfillWaits(@TempDir Path migrations)
      throws Exception {
    // given
    var path = migrations.resolve("V1204__expand_phone_columns.sql");
    Files.writeString(path, """
        CREATE TABLE students (student_id BIGINT PRIMARY KEY, parent_phone VARCHAR(192));
        CREATE TABLE easy_students (student_id BIGINT PRIMARY KEY, parent_phone VARCHAR(192));
        INSERT INTO students VALUES (46, 'fixture-contact');
        """);
    String url = "jdbc:h2:mem:phone_missing_key_startup;DB_CLOSE_DELAY=-1";
    new ApplicationContextRunner()
        .withInitializer(context -> context.getEnvironment().setActiveProfiles("prd"))
        .withPropertyValues("app.jwt.secret=local-test-key", "app.parent-phone.secret=")
        .withUserConfiguration(FlywayRepairConfig.class, ParentPhoneField.class)
        .withBean(StartupProbe.class, () -> new StartupProbe())
        .withBean(Flyway.class, () -> Flyway.configure().dataSource(url, "sa", "")
            .locations("filesystem:" + migrations)
            .javaMigrations(new V1205__encrypt_parent_phone(new ParentPhoneField("", "", true)))
            .load())
        .run(context -> {
          // when / then
          assertThat(context).hasNotFailed();
          assertThat(context.getBean(Flyway.class).info().current().getVersion().getVersion()).isEqualTo("1204");
          assertThat(context.getBean(Flyway.class).info().pending()).anyMatch(migration ->
              "1205".equals(migration.getVersion().getVersion()));
        });
  }

  static class StartupProbe {
    @org.springframework.beans.factory.annotation.Autowired
    void migrate(FlywayMigrationStrategy strategy, Flyway flyway) {
      strategy.migrate(flyway);
    }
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
