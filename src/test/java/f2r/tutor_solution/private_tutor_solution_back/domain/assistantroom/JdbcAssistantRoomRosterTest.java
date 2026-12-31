package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhoneStudentNames;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** 비서방 이름 가리기 명단: 원장 계정의 학원마다 휴대폰 개인정보 확인과 같은 학생 명단을 모은다. */
class JdbcAssistantRoomRosterTest {
  final JdbcTemplate db = mock(JdbcTemplate.class);

  @Test
  void givenOwnerWithTwoAcademies_whenReadingNames_thenBothRostersMergedWithoutDuplicates() {
    // given
    when(db.queryForList(contains("FROM academies WHERE tutor_user_id=?"), eq(Long.class), eq(7L)))
        .thenReturn(List.of(1L, 2L));
    PhoneStudentNames students = academy -> academy == 1L ? List.of("김민수", "이다") : List.of("이다", "박서준");

    // when
    var names = new JdbcAssistantRoomRoster(db, students).names(7L);

    // then
    assertThat(names).containsExactly("김민수", "이다", "박서준");
  }

  @Test
  void givenOwnerWithoutAcademy_whenReadingNames_thenEmpty() {
    // given
    when(db.queryForList(anyString(), eq(Long.class), eq(8L))).thenReturn(List.of());

    // when / then
    assertThat(new JdbcAssistantRoomRoster(db, academy -> List.of("김민수")).names(8L)).isEmpty();
  }

  @Test
  void givenOwnerName_whenReadingNames_thenOwnerNameComesFirstWithStudents() {
    // given: 원장 본인 이름(가상의 이름)과 학생 명단
    when(db.queryForList(contains("FROM academies WHERE tutor_user_id=?"), eq(Long.class), eq(7L))).thenReturn(List.of(1L));
    when(db.queryForList(contains("FROM users WHERE user_id=?"), eq(String.class), eq(7L))).thenReturn(List.of("홍원장"));

    // when
    var names = new JdbcAssistantRoomRoster(db, academy -> List.of("김민수")).names(7L);

    // then
    assertThat(names).containsExactly("홍원장", "김민수");
  }

  @Test
  void givenAdminOwnerWithoutAcademy_whenReadingNames_thenEveryStudentIncluded() {
    // given: 운영자는 학원을 갖지 않는다
    when(db.queryForList(contains("FROM academies WHERE tutor_user_id=?"), eq(Long.class), eq(9L))).thenReturn(List.of());
    when(db.queryForList(contains("u.role='ADMIN'"), eq(String.class), eq(9L))).thenReturn(List.of("김민수", "박서준"));

    // when
    var names = new JdbcAssistantRoomRoster(db, academy -> List.of()).names(9L);

    // then
    assertThat(names).containsExactly("김민수", "박서준");
  }

  @Test
  void givenRosterUnknown_whenReadingNames_thenFails() {
    // given
    when(db.queryForList(anyString(), eq(Long.class), eq(7L))).thenReturn(List.of(1L));

    // when / then
    assertThatThrownBy(() -> new JdbcAssistantRoomRoster(db, academy -> null).names(7L))
        .isInstanceOf(IllegalStateException.class);
  }
}
