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

  @Test
  void givenOfficialSchoolLinkBesideWireData_whenDisplayed_thenOnlyInternalPartsAreMasked() {
    String link = "[학교 공지](https://sample.sen.ms.kr/board?year=2026&exam=2)";
    String line = link + " requestId=hidden-id, 시험 범위를 확인하세요. f2r_lecture_request";
    assertThat(CodiToolPresentation.text(line, TOOLS, KEYS))
        .isEqualTo(link + " [가림] 시험 범위를 확인하세요. [가림]");
    assertThat(CodiToolPresentation.text(link + " {\"exam\":\"비공개\"}", TOOLS, KEYS))
        .isEqualTo(link);
    assertThat(CodiToolPresentation.text("{\"exam\":\"비공개\"} " + link, TOOLS, KEYS))
        .isEqualTo(" " + link);
  }

  @Test
  void givenCitationOnAnotherDomain_whenArgumentLeaks_thenKeepCitationAndSurroundingProse() {
    String url = "https://example.invalid/board?exam=2";
    String line = "자료 " + url + " exam=2 다시 확인해 주세요.";
    assertThat(CodiToolPresentation.text(line, TOOLS, KEYS, Set.of(url)))
        .isEqualTo("자료 " + url + " [가림] 다시 확인해 주세요.");
  }

  @Test
  void givenSensitiveOrInvalidCitation_whenCollectingSources_thenExcludeIt() {
    for (String url : List.of("http://example.invalid/", "https://u:p@example.invalid/",
        "https://example.invalid/?%72equestId=secret", "https://example.invalid/?token=secret",
        "https://example.invalid/#access_token=secret", "https://example.invalid/\n새 줄")) {
      assertThat(CodiToolPresentation.citationUrl(url)).as(url).isFalse();
    }
  }
}
