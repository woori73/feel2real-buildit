package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CodiWikiScopeTest {
  @Test
  void
      givenSchoolPrintAndStudentWork_whenReadingLectureEvidence_thenOnlySchoolMaterialIsReturned() {
    var json = JsonMapper.builder().build();
    var context =
        json.readTree(
            """
            {"exam_context":{"subject":"영어"},"student_errors":[{"name":"개인자료"}],
             "school_prints":[{"title":"범위 공지","html_text":"<p>가상 범위 3과</p>"},
             {"title":"개별 기록","student_id":46}]}
            """);
    assertThat(CodiWikiScope.evidence(context, "/source").toString())
        .contains("범위 공지", "가상 범위 3과", "/source")
        .doesNotContain("개인자료", "개별 기록", "student_errors");
  }
}
