package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class CodiToolPresentationTest {
  private static final List<String> TOOLS = List.of("f2r_lecture_request");
  private static final Set<String> KEYS = Set.of("year", "exam");

  @Test
  void givenPublicLinkWithArgumentNamesInQuery_whenDisplayed_thenSourceLineIsPreserved() {
    String line = "학교 공지: [기말 범위](https://school.example/notice?year=2026&exam=2)";
    assertThat(CodiToolPresentation.text(line, TOOLS, KEYS)).isEqualTo(line);
  }

  @Test
  void givenToolDataBesideLink_whenDisplayed_thenInternalLineIsStillHidden() {
    String url = "https://school.example/notice?year=2026";
    for (String line : List.of(url + " exam=2", url + "?requestId=42", url + " f2r_lecture_request",
        "{\"url\":\"" + url + "\",\"exam\":2}")) {
      assertThat(CodiToolPresentation.text(line, TOOLS, KEYS)).as(line).isEmpty();
    }
  }
}
