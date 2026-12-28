package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.MemberRateResults.Result;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

class MemberRateResultsTest {
  static final String OURS = "https://feel2real.co.kr";
  final JdbcTemplate db = mock(JdbcTemplate.class);
  final MemberRateResults api = new MemberRateResults(db, List.of(OURS));
  final UUID key = UUID.randomUUID();

  static Result result(String kind, Integer rate, String month, int debt, String region) {
    return new Result(kind, rate, month, debt, 180, 2, false, region, 500, 50);
  }

  @Test void givenGoodResult_whenSaving_thenStoredByPhoneKey() {
    // given
    var good = result("FINAL", 70, "2026-09", 8000, "metro");
    // when
    api.save(OURS, key, good);
    // then
    verify(db).update(contains("INSERT INTO member_rate_results"), eq(key.toString()), eq("FINAL"), eq(70), eq("2026-09"), eq(8000), eq(180), eq(2),
        eq(false), eq("metro"), eq(500), eq(50), any());
  }

  @Test void givenWrongNumbersOrOtherSite_whenSaving_thenRefused() {
    // given
    var wrong = List.of(result("ETC", 70, null, 8000, "etc"), result("FINAL", 101, null, 8000, "etc"), result("FINAL", null, null, 8000, "etc"),
        result("FINAL", 70, "2026-13", 8000, "etc"), result("FINAL", 70, null, 0, "etc"), result("FINAL", 70, null, 8000, "busan"),
        new Result("FINAL", 70, null, 8000, 180, 2, false, "etc", 500, 45));
    // when / then
    for (var one : wrong) assertThatThrownBy(() -> api.save(OURS, key, one)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> api.save("https://other.example", key, result("FINAL", 70, null, 8000, "etc"))).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> api.remove("", key)).isInstanceOf(ResponseStatusException.class);
    verifyNoInteractions(db);
  }

  @Test void givenOldScreenWithoutAge_whenSaving_thenStillAccepted() {
    // given / when / then
    assertThat(new Result("TEMP", 74, null, 8000, 180, 2, false, "etc", 500, null).valid()).isTrue();
  }

  @Test void givenKey_whenRemoving_thenOnlyThatRowIsDeleted() {
    // when
    api.remove(OURS, key);
    // then
    verify(db).update("DELETE FROM member_rate_results WHERE entry_key=?", key.toString());
  }

  @Test void givenTable_whenReadingColumns_thenNothingPointsToTheMember() throws Exception {
    // given
    var sql = Files.readString(Path.of("src/main/resources/db/migration/V1306__member_rate_results.sql"));
    // when / then
    assertThat(sql).doesNotContain("user_id").contains("UNIQUE KEY uk_member_rate_results_key (entry_key)");
  }
}
