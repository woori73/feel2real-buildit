package f2r.tutor_solution.private_tutor_solution_back.domain.screens;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("화면 목록 — 검색·역할 걸러내기·가는 길")
class ScreenCatalogueTest {
  final ScreenCatalogue catalogue = new ScreenCatalogue();

  @Test
  @DisplayName("given 원장 when 「오답」을 찾으면 then 학생 시험 결과·오답 화면이 첫 번째다")
  void wrongAnswersRanksExamResultsFirst() {
    // given
    String role = "ADMIN";
    // when
    var found = catalogue.find("오답", role, 3);
    // then
    assertThat(found).isNotEmpty();
    assertThat(found.getFirst().path()).isEqualTo("/dashboard/exam-results");
  }

  @Test
  @DisplayName("given 강사 when 「학생 오답 어디서 봐?」처럼 말로 물으면 then 같은 화면이 첫 번째다")
  void naturalQuestionRanksExamResultsFirst() {
    // given
    String role = "TUTOR";
    // when
    var found = catalogue.find("학생 오답 어디서 봐?", role, 3);
    // then
    assertThat(found.getFirst().path()).isEqualTo("/dashboard/exam-results");
  }

  @Test
  @DisplayName("given 흔한 말 when 찾으면 then 그 일을 하는 화면이 첫 번째다")
  void obviousQueriesRankTheirScreenFirst() {
    // given / when / then
    assertThat(catalogue.find("출결부", "ADMIN", 1).getFirst().path()).isEqualTo("/easy/attendance");
    assertThat(catalogue.find("학습지", "TUTOR", 1).getFirst().path()).isEqualTo("/dashboard/worksheets");
    assertThat(catalogue.find("미납", "ADMIN", 1).getFirst().path()).isEqualTo("/easy/payments");
    assertThat(catalogue.find("학부모 카톡", "TUTOR", 1).getFirst().path()).isEqualTo("/dashboard/parent-notices");
  }

  @Test
  @DisplayName("given 학생 when 목록의 모든 찾는 말로 찾으면 then 원장·강사 화면은 하나도 나오지 않는다")
  void studentNeverSeesStaffScreens() {
    // given
    var queries = catalogue.screens().stream().flatMap(s -> s.keywords().stream()).distinct().toList();
    // when
    var found = queries.stream().flatMap(q -> catalogue.find(q, "STUDENT", 10).stream()).toList();
    // then
    assertThat(found).isNotEmpty().allSatisfy(s -> assertThat(s.roles()).contains("STUDENT"));
    assertThat(found).noneMatch(s -> s.path().startsWith("/admin/") || s.path().startsWith("/easy"));
    assertThat(catalogue.find("오답", "STUDENT", 1).getFirst().path()).isEqualTo("/naesintest/app/review");
  }

  @Test
  @DisplayName("given 강사 when 묶음을 보면 then 관리자 전용 화면은 빠진다")
  void tutorSectionsExcludeAdminOnly() {
    // given
    String role = "TUTOR";
    // when
    var screens = catalogue.sections(role).stream().flatMap(s -> s.screens().stream()).toList();
    // then
    assertThat(screens).extracting(ScreenCatalogue.Screen::path).contains("/dashboard/exam-results", "/easy/records")
        .doesNotContain("/easy", "/admin/hub", "/admin/account");
  }

  @Test
  @DisplayName("given 역할 없음 when 찾거나 묶음을 보면 then 아무것도 없다")
  void noRoleSeesNothing() {
    // given / when / then
    assertThat(catalogue.find("오답", null, 3)).isEmpty();
    assertThat(catalogue.sections(null)).isEmpty();
  }

  @Test
  @DisplayName("given 가는 길이 적히지 않은 화면 when 가는 길을 물으면 then 「전체 기능」 묶음에서 찾는 길을 준다")
  void defaultStepsGoThroughAllFeatures() {
    // given
    var screen = catalogue.byId("transactions").orElseThrow();
    // when
    var steps = catalogue.steps(screen);
    // then
    assertThat(steps).hasSize(2);
    assertThat(steps.get(0)).contains("전체 기능");
    assertThat(steps.get(1)).contains("돈·장부", "거래 관리");
  }

  @Test
  @DisplayName("given 같은 주소가 두 번 있는 목록 when 만들면 then 거절한다")
  void rejectsDuplicatePath() {
    // given
    var group = new ScreenCatalogue.Group("g", "묶음");
    var a = screen("a", "/x");
    var b = screen("b", "/x");
    // when / then
    assertThatThrownBy(() -> new ScreenCatalogue(new ScreenCatalogue.Data(List.of(group), List.of(a, b))))
        .hasMessageContaining("duplicate path");
  }

  @Test
  @DisplayName("given 학생 화면인데 가는 길이 없는 목록 when 만들면 then 거절한다")
  void studentScreenNeedsSteps() {
    // given
    var group = new ScreenCatalogue.Group("g", "묶음");
    var s = new ScreenCatalogue.Screen("s", "/s", "이름", "하는 일", List.of(), List.of("STUDENT"), "g", List.of(),
        List.of(), List.of(), null);
    // when / then
    assertThatThrownBy(() -> new ScreenCatalogue(new ScreenCatalogue.Data(List.of(group), List.of(s))))
        .hasMessageContaining("needs steps");
  }

  @Test
  @DisplayName("given 실제 목록 when 읽으면 then 모든 화면에 이름·하는 일·버튼·찾는 말이 있다")
  void everyEntryIsComplete() {
    // given / when
    var screens = catalogue.screens();
    // then
    assertThat(screens).hasSizeGreaterThan(90).allSatisfy(s -> {
      assertThat(s.actions()).as(s.id()).isNotEmpty();
      assertThat(s.keywords()).as(s.id()).isNotEmpty();
    });
  }

  private static ScreenCatalogue.Screen screen(String id, String path) {
    return new ScreenCatalogue.Screen(id, path, "이름", "하는 일", List.of("열기"), List.of("ADMIN"), "g", List.of(),
        List.of(), List.of("말"), null);
  }
}
