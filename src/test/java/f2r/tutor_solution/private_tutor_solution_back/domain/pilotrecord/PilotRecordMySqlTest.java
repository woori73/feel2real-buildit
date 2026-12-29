package f2r.tutor_solution.private_tutor_solution_back.domain.pilotrecord;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
@TestPropertySource(properties = "app.jwt.secret=12345678901234567890123456789012")
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class PilotRecordMySqlTest {
  static final LocalDate DAY = LocalDate.of(2026, 12, 29);

  @Autowired PilotRecord record;
  @Autowired JdbcTemplate db;

  private JsonNode student() {
    return (JsonNode) record.saved(DAY, DAY).stream().filter(r -> "STUDENT:990001".equals(r.get("app"))).findFirst().orElseThrow().get("numbers");
  }

  @Test void givenSavedDay_whenOriginalsAreDeletedAndSavedAgain_thenNumbersStay() {
    // given: 학생 한 명이 29일(한국 시간)에 한 번 묻고 답을 받았다
    db.execute("SET FOREIGN_KEY_CHECKS=0");
    db.update("DELETE FROM pilot_daily_numbers");
    db.update("INSERT INTO student_codi_profiles (business_id, student_id, anon_id, created_at) VALUES (990001, 990002, 'pilot-a', '2026-12-29 02:00:00')");
    db.update("INSERT INTO student_codi_events (business_id, anon_id, feature, channel, outcome, latency_ms, input_tokens, output_tokens,"
        + " cache_read_tokens, cost_milliwon, created_at) VALUES (990001,'pilot-a','ASK_TYPED','TYPED','OK',1,0,0,0,0,'2026-12-29 03:00:00')");
    db.execute("SET FOREIGN_KEY_CHECKS=1");
    record.save(DAY);
    assertThat(student().path("answers").asInt()).isEqualTo(1);
    // when: 원본이 지워진 뒤 다시 돈다
    db.update("DELETE FROM student_codi_events WHERE anon_id='pilot-a'");
    record.save(DAY);
    // then
    assertThat(student().path("answers").asInt()).isEqualTo(1);
    assertThat(record.saved(PilotRecord.START, DAY)).extracting(r -> r.get("app")).filteredOn("MEMBER"::equals).hasSize(7);
  }
}
