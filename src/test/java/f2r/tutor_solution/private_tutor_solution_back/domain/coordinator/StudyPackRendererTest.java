package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class StudyPackRendererTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private final StudyPackRenderer renderer = new StudyPackRenderer("python3");

  private ObjectNode sample() {
    var pack = JSON.readTree(renderer.resource("sample_pack.json"));
    var input = JSON.createObjectNode();
    input.set("guide", JSON.readTree(renderer.resource("sample.json")));
    input.set("profile", pack.get("profile"));
    input.set("pack", pack.get("pack"));
    return input;
  }

  @Test
  @DisplayName("given 견본 지문과 문항 when 만들기 then 해설서와 워크북·문제지 화면이 나온다")
  void givenSample_whenRendering_thenBothPages() {
    // given
    var input = sample();
    // when
    var made = renderer.render(input);
    // then
    assertThat(made.path("problems").isEmpty()).isTrue();
    assertThat(made.path("guideHtml").asString()).contains("작은 습관의 힘", "인쇄 · PDF 저장");
    assertThat(made.path("workbookHtml").asString()).contains("기출예상문제", "견본고 고1 대비");
  }

  @Test
  @DisplayName("given 문제를 만드는 작성법 when 읽기 then 과목을 가리지 않고 공개 오답률 기준이 함께 온다")
  void givenQuestionGuides_whenRead_thenDifficultyStandardIsAttached() {
    // given
    var service = new StudyPackService(null, null, renderer, null);
    // when / then
    for (String part : java.util.List.of("SUBJECT", "WORKBOOK")) {
      assertThat(service.howTo(part).get("manual").toString()).contains("난이도 맞추는 법", "통합사회", "최상위", "목표 단계");
    }
    assertThat(service.howTo("SUBJECT").get("manual").toString()).startsWith("# 과목 판 만드는 법");
    assertThat(service.howTo("GUIDE").get("manual").toString()).doesNotContain("난이도 맞추는 법");
  }

  @Test
  @DisplayName("given 원문과 다른 분석 when 만들기 then 이유만 돌려주고 화면은 없다")
  void givenChangedPassage_whenRendering_thenProblemsOnly() {
    // given
    var input = sample();
    ((ObjectNode) input.get("guide")).put("passage", "Another text.");
    // when
    var made = renderer.render(input);
    // then
    assertThat(made.path("problems").get(0).asString()).contains("원문과 다름");
    assertThat(made.has("guideHtml")).isFalse();
  }

  @Test
  @DisplayName("given 수학 과목 판 when 만들기 then 해설부터 정답까지 한 화면에 수식 글꼴과 함께 나온다")
  void givenSubjectSheet_whenRendering_thenOnePage() {
    // given
    var input = JSON.createObjectNode();
    input.set("sheet", JSON.readTree(renderer.resource("sample_subject.json")));
    // when
    var made = renderer.render(input);
    // then
    assertThat(made.path("problems").isEmpty()).isTrue();
    assertThat(made.path("guideHtml").asString()).contains("워크북", "기출예상문제", "정답과 해설", "data:font/woff2", "인쇄 · PDF 저장");
    assertThat(made.path("workbookHtml").isNull()).isTrue();
  }

  @Test
  @DisplayName("given 견본 문항 when 한글 파일 만들기 then 양식이 함께 실려 HWPX가 나온다")
  void givenSample_whenRenderingHwpx_thenFile() {
    // given
    var input = sample().put("hwpx", "exam");
    // when
    var made = renderer.render(input);
    // then
    assertThat(made.path("problems").isEmpty()).isTrue();
    assertThat(made.path("count").asInt()).isEqualTo(2);
    assertThat(java.util.Base64.getDecoder().decode(made.path("data").asString())).startsWith((byte) 'P', (byte) 'K');
  }

  @Test
  @DisplayName("given 실행할 수 없는 조판기 when 만들기 then 내부 경로 없이 안내한다")
  void givenMissingPython_whenRendering_thenPlainMessage() {
    // given
    var broken = new StudyPackRenderer("/no/such/python");
    // when / then
    assertThatThrownBy(() -> broken.render(sample())).isInstanceOf(IllegalStateException.class)
        .hasMessage("해설서를 만들지 못했습니다. 잠시 뒤 다시 해 주세요.");
  }
}
