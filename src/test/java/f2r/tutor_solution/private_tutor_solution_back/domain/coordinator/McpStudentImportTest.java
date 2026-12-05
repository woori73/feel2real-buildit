package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

class McpStudentImportTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private final EasyStudentRepository students = mock(EasyStudentRepository.class);
  private final CoordStudentImport action = new CoordStudentImport(students, mock(CoordStudentIdentity.class), null, null);

  @ParameterizedTest
  @ValueSource(strings = {"{}", "{\"name\":\"학생\",\"grade\":-1}", "{\"name\":\"학생\",\"grade\":1.5}",
      "{\"name\":\"학생\",\"monthlyFee\":-1}", "{\"name\":\"학생\",\"monthlyFee\":9223372036854775808}",
      "{\"name\":\"학생\",\"enrolledOn\":\"2026-02-31\"}", "{\"name\":\"학생\",\"memo\":[]}"})
  void givenUnreadableOrInvalidRow_whenPreviewed_thenFlagReasonAndExcludeFromWrites(String row) {
    var draft = action.prepare(CoordStudentImport.KIND, 1L, null, JSON.readTree("{\"rows\":[" + row + "]}"));
    var plan = JSON.valueToTree(draft.plan());
    assertThat(plan.at("/preview/0/status").asText()).isEqualTo("CHECK");
    assertThat(plan.at("/preview/0/reason").asText()).isNotBlank();
    assertThat(plan.path("newRows").size()).isZero();
  }

  @Test
  void givenContactOrEmptyList_whenDrafted_thenRejectWithoutLookingUpStudents() {
    for (String rows : List.of("[]", "[{\"name\":\"학생\",\"parentPhone\":\"비공개\"}]")) {
      assertThatThrownBy(() -> action.prepare(CoordStudentImport.KIND, 1L, null,
          JSON.readTree("{\"rows\":" + rows + "}"))).isInstanceOf(IllegalArgumentException.class)
          .hasMessageNotContaining("비공개");
    }
    verifyNoInteractions(students);
  }

  @Test
  void givenOneHundredRows_whenPrepared_thenAcceptAllAndKeepPrivateTextOutOfPreview() {
    var args = JSON.createObjectNode();
    var rows = args.putArray("rows");
    for (int i = 0; i < 100; i++) {
      rows.addObject().put("name", "학생" + i).put("memo", "비".repeat(500)).put("monthlyFee", Long.MAX_VALUE);
    }
    var draft = action.prepare(CoordStudentImport.KIND, 1L, null, args);
    var plan = JSON.valueToTree(draft.plan());
    assertThat(plan.at("/counts/newStudents").asInt()).isEqualTo(100);
    assertThat(plan.at("/newRows/0/monthlyFee").longValue()).isEqualTo(Long.MAX_VALUE);
    assertThat(plan.path("preview").toString()).doesNotContain("비비", "학생");
  }
}
