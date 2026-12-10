package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.sql.ResultSet;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

class CodiStagingStudentWritesTest {
  private final JsonMapper json = JsonMapper.builder().build();

  @Test
  void givenFiveFakeStudents_whenWriting_thenAllowTheDesignatedIdAndRejectOtherIdsAndBulkWrites() {
    var db = mock(JdbcTemplate.class);
    when(db.query(eq("SELECT student_id FROM easy_grading_records WHERE grading_id=?"),
        org.mockito.ArgumentMatchers.<RowMapper<Long>>any(), eq(12L))).thenReturn(List.of(2L));
    var guard = new CodiStagingStudentWrites(settings("codi-staging"), db, json);
    var permitted = json.createObjectNode().put("studentId", 1);
    var another = json.createObjectNode().put("studentId", 2);
    for (String tool : List.of("f2r_attendance_mark", "f2r_record_change", "f2r_tuition_change")) {
      assertThatCode(() -> guard.checkTool(7, tool, permitted)).doesNotThrowAnyException();
      assertThatThrownBy(() -> guard.checkTool(7, tool, another)).isInstanceOf(ResponseStatusException.class);
    }
    assertThatThrownBy(() -> guard.checkTool(7, "f2r_tuition_bill_month", permitted)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> guard.checkTool(7, "f2r_grading_save", json.createObjectNode().put("gradingId", 12)))
        .isInstanceOf(ResponseStatusException.class);
    assertThatCode(() -> new CodiStagingStudentWrites(settings("prd"), db, json)
        .checkTool(7, "f2r_attendance_mark", another)).doesNotThrowAnyException();
  }

  @Test
  void givenOldDraft_whenApproving_thenResolveTheStoredStudentBeforeWriting() throws Exception {
    var db = mock(JdbcTemplate.class);
    var target = mock(ResultSet.class);
    when(target.getString(1)).thenReturn("TUITION_PAY");
    when(target.getString(2)).thenReturn("{\"studentId\":2}", "{\"studentId\":1}");
    String job = "28227cb6-6d11-45a8-811a-6e1a81b08948";
    String hash = "a".repeat(64);
    when(db.query(eq("SELECT kind,plan_json FROM coord_jobs WHERE job_id=? AND user_id=? AND plan_hash=?"),
        org.mockito.ArgumentMatchers.<RowMapper<Object>>any(), eq(job), eq(7L), eq(hash)))
        .thenAnswer(call -> List.of(call.<RowMapper<Object>>getArgument(1).mapRow(target, 0)));
    var guard = new CodiStagingStudentWrites(settings("codi-staging"), db, json);
    var card = json.createObjectNode().put("jobId", job).put("planHash", hash);
    assertThatThrownBy(() -> guard.checkTool(7, "f2r_confirm", card)).isInstanceOf(ResponseStatusException.class);
    assertThatCode(() -> guard.checkTool(7, "f2r_confirm", card)).doesNotThrowAnyException();
  }

  private static MockEnvironment settings(String profile) {
    var env = new MockEnvironment().withProperty("codi.staging-write-student-id", "1");
    env.setActiveProfiles(profile);
    return env;
  }
}
