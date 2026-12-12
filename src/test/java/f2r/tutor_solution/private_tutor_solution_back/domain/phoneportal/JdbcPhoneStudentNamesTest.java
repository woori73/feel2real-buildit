package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordIdentityRepository;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class JdbcPhoneStudentNamesTest {
  @Test
  void givenAcademyWithTwoBusinesses_whenReadingNames_thenNamesOfBothWithoutBlanksOrDuplicates() {
    // given
    var db = mock(JdbcTemplate.class);
    var roster = mock(CoordIdentityRepository.class);
    when(db.queryForList(anyString(), eq(Long.class), eq(12L))).thenReturn(List.of(3L, 4L));
    when(roster.linkedNames(3L)).thenReturn(Arrays.asList("홍길동", " ", null));
    when(roster.linkedNames(4L)).thenReturn(List.of("홍길동", "김가상"));

    // when
    var names = new JdbcPhoneStudentNames(db, roster).names(12L);

    // then
    assertThat(names).containsExactly("홍길동", "김가상");
  }
}
