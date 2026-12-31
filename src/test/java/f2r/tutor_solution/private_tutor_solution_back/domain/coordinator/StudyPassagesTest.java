package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StudyPassagesTest {
  @ParameterizedTest
  @CsvSource({"33,33,true", "33,33번,true", "41~42,42,true", "41~42,43,false", "3강 5번,3강5번,true", "3강 5~6번,3강 6번,true",
      "3강 5번,2강 5번,false", "3강 5번,5번,true", "미니 1회 7번,미니 1회 7,true", "5강 대표,5강 대표,true", "5강 대표,5,false", "33,3,false"})
  void givenStoredNumber_whenStudentAsks_thenOnlyThatItemMatches(String stored, String asked, boolean same) {
    // given / when / then
    assertThat(StudyPassages.sameNumber(stored, asked)).isEqualTo(same);
  }
}
