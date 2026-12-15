package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/** 공용 사용법 저장소의 SQL 고르기(실제 DB 왕복은 운영 마이그레이션으로 확인). 사용자 칸을 쓰지 않는다. */
class JdbcPhoneRecipeStoreTest {
  final JdbcTemplate db = mock(JdbcTemplate.class);
  final JdbcPhoneRecipeStore store = new JdbcPhoneRecipeStore(db);

  @Test
  void givenUnknownPackage_whenFinding_thenMostSuccessfulRowOfFeature() {
    // given
    var sql = ArgumentCaptor.forClass(String.class);

    // when
    store.find(null, "ask:adot-all", "");

    // then
    verify(db).query(sql.capture(), any(RowMapper.class), eq("ask:adot-all"), eq(""));
    assertThat(sql.getValue()).contains("ORDER BY success_count DESC").doesNotContain("user_id");
  }

  @Test
  void givenKnownPackage_whenFinding_thenExactKey() {
    // given
    var sql = ArgumentCaptor.forClass(String.class);

    // when
    store.find("com.kakao.talk", "ask:kakao-toktok", "");

    // then
    verify(db).query(sql.capture(), any(RowMapper.class), eq("com.kakao.talk"), eq("ask:kakao-toktok"), eq(""));
    assertThat(sql.getValue()).contains("app_package=?");
  }

  @Test
  void givenFailure_whenRecordingOutcome_thenFailCountAndTimeUpdated() {
    // given
    var sql = ArgumentCaptor.forClass(String.class);

    // when
    store.outcome(5, false, Instant.parse("2026-12-15T00:00:00Z"));

    // then
    verify(db).update(sql.capture(), any(), any(), eq(5L));
    assertThat(sql.getValue()).contains("fail_count=fail_count+1").contains("last_fail_at");
  }

  @Test
  void givenSuccessfulPath_whenSaving_thenUpsertBumpsSuccess() {
    // given
    var sql = ArgumentCaptor.forClass(String.class);
    when(db.queryForObject(anyString(), eq(Long.class), eq("com.test"), eq("ask:x"), eq(""))).thenReturn(3L);

    // when
    long id = store.saveSuccess("com.test", "ask:x", "", null, "[]", Instant.parse("2026-12-15T00:00:00Z"));

    // then
    verify(db).update(sql.capture(), eq("com.test"), eq("ask:x"), eq(""), eq(null), eq("[]"), any(), any(), any());
    assertThat(sql.getValue()).contains("ON DUPLICATE KEY UPDATE").contains("success_count=success_count+1");
    assertThat(id).isEqualTo(3L);
  }
}
