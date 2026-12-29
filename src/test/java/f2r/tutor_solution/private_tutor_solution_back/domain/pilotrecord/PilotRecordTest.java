package f2r.tutor_solution.private_tutor_solution_back.domain.pilotrecord;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.StudentCodiReport;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiMemberNumbers;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

class PilotRecordTest {
  @Test void givenOneAppCannotBeCounted_whenSaving_thenTheOtherAppIsStillKept() {
    // given
    var db = mock(JdbcTemplate.class);
    var members = mock(CodiMemberNumbers.class);
    var students = mock(StudentCodiReport.class);
    when(db.queryForList(anyString(), eq(Long.class))).thenReturn(List.of(7L));
    when(members.daily(any())).thenThrow(new DataAccessResourceFailureException("down"));
    when(students.daily(7L, PilotRecord.START)).thenReturn(Map.of("visitedStudents", 2));
    // when
    assertThatCode(() -> new PilotRecord(db, members, students, new ObjectMapper()).save(PilotRecord.START)).doesNotThrowAnyException();
    // then
    verify(db).update(contains("INSERT IGNORE"), eq(PilotRecord.START), eq("STUDENT:7"), eq("{\"visitedStudents\":2}"), any());
  }
}
