package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ExamListItem;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NaesinTestPageControllerTest {

  private static ExamListItem exam(String code, String title, String subtitle, long count) {
    return new ExamListItem(1L, code, "NAESIN", title, subtitle, null, null, 7200, count);
  }

  @Test
  void givenPublishedDemo_whenSchoolListOpens_thenOnePaperIsVisibleUnderDemoSchool() {
    var exams = List.of(exam("TP-NAESIN-DEMO-ABC-R01", "시연 시험", "", 5));
    var rows = NaesinTestPageController.schoolRows(exams);
    assertThat(rows).filteredOn(r -> r.school().slug().equals("codi-demo"))
        .singleElement().satisfies(r -> assertThat(r.rounds()).isEqualTo(1));
    assertThat(NaesinTestPageController.toRow(exams.getFirst()).questionCount()).isEqualTo(5);
  }

  @Test
  @DisplayName("given 내신 회차 제목·부제, when toRow면 회차·세트명·묶음·범위·시간·만점을 나눈다")
  void toRowSplitsTitle() {
    // given
    ExamListItem e = exam("R11", "압구정중 2학년 2학기 기말 11회 · Lesson 7·8 종합 예상문제 1회",
        "Lesson 7·8 학습지 필기본 1~23쪽 · 70문항 · 35분 · 237점", 70);
    // when
    NaesinTestPageController.Row r = NaesinTestPageController.toRow(e);
    // then
    assertThat(r.round()).isEqualTo("11회");
    assertThat(r.setName()).isEqualTo("Lesson 7·8 종합 예상문제 1회");
    assertThat(r.group()).isEqualTo("Lesson 7·8 종합");
    assertThat(r.scope()).isEqualTo("Lesson 7·8 학습지 필기본 1~23쪽");
    assertThat(r.minutes()).isEqualTo(35);
    assertThat(r.maxPoints()).isEqualTo(237);
  }

  @Test
  @DisplayName("given 여러 회차, when group이면 같은 범위끼리 나온 순서대로 묶는다")
  void groupKeepsOrder() {
    // given
    List<ExamListItem> exams = List.of(
        exam("R01", "압구정중 2학년 2학기 기말 1회 · Lesson 7 예상문제 1회", "Lesson 7 학습지 필기본 1~11쪽 · 40문항 · 20분 · 134점", 40),
        exam("R02", "압구정중 2학년 2학기 기말 2회 · Lesson 7 예상문제 2회", "Lesson 7 학습지 필기본 1~11쪽 · 40문항 · 20분 · 134점", 40),
        exam("R14", "압구정중 2학년 2학기 기말 14회 · Final 예상문제 1회", "Lesson 7·8 학습지 필기본 전 범위 · 40문항 · 20분 · 137점", 40));
    // when
    List<NaesinTestPageController.Group> groups = NaesinTestPageController.group(exams);
    // then
    assertThat(groups).extracting(NaesinTestPageController.Group::name).containsExactly("Lesson 7", "Final");
    assertThat(groups.get(0).rows()).hasSize(2);
    assertThat(groups.get(0).rows().get(0).minutes()).isEqualTo(20);
  }

  @Test
  @DisplayName("given 여러 학교 시험, when schoolRows면 학교 4곳 순서대로 시험 코드 앞부분이 맞는 회차 수를 센다")
  void schoolRowsCountByPrefix() {
    // given
    List<ExamListItem> exams = List.of(
        exam("TP-NAESIN-APM2-2602-R01", "압구정중 2학년 2학기 기말 1회 · Lesson 7 예상문제 1회", "s · 40문항 · 20분 · 134점", 40),
        exam("TP-NAESIN-APM2-2602-R02", "압구정중 2학년 2학기 기말 2회 · Lesson 7 예상문제 2회", "s · 40문항 · 20분 · 134점", 40),
        exam("TP-NAESIN-APM1-2602-R01", "압구정중 1학년 2학기 기말 1회 · Lesson 5 예상문제 1회", "s · 40문항 · 20분 · 130점", 40));
    // when
    List<NaesinTestPageController.SchoolRow> rows = NaesinTestPageController.schoolRows(exams);
    // then
    assertThat(rows).extracting(r -> r.school().slug()).containsExactly("apgujeong-m2", "singu-m2", "apgujeong-m1", "deokmyeong-m2");
    assertThat(rows).extracting(NaesinTestPageController.SchoolRow::rounds).containsExactly(2, 0, 1, 0);
  }

  @Test
  @DisplayName("given 압구정중1 회차 제목·부제, when toRow면 묶음은 Lesson 3~5, 범위는 교과서·학습지 필기본, 20분·100점이다")
  void toRowSplitsApgujeongM1Title() {
    // given
    ExamListItem e = exam("TP-NAESIN-APM1-2602-R07", "압구정중 1학년 2학기 기말 7회 · Lesson 3~5 예상문제 7회",
        "Lesson 3~5 교과서·학습지 필기본 · 40문항 · 20분 · 100점", 40);
    // when
    NaesinTestPageController.Row r = NaesinTestPageController.toRow(e);
    // then
    assertThat(r.round()).isEqualTo("7회");
    assertThat(r.group()).isEqualTo("Lesson 3~5");
    assertThat(r.scope()).isEqualTo("Lesson 3~5 교과서·학습지 필기본");
    assertThat(r.minutes()).isEqualTo(20);
    assertThat(r.maxPoints()).isEqualTo(100);
  }

  @Test
  @DisplayName("given 학교 목록, when 압구정중1을 찾으면 then 범위 표시는 Lesson 3~5다")
  void apgujeongM1ScopeIsLessonThreeToFive() {
    // given / when
    NaesinTestPageController.School s = NaesinTestPageController.SCHOOLS.stream()
        .filter(x -> x.slug().equals("apgujeong-m1")).findFirst().orElseThrow();
    // then
    assertThat(s.scope()).isEqualTo("Lesson 3~5");
  }

  @Test
  @DisplayName("given 학교 목록, when 덕명여중2를 찾으면 then 시험 코드 머리는 TP-NAESIN-DMM2-, 범위는 Lesson 5~7이다")
  void deokmyeongM2IsListed() {
    // given / when
    NaesinTestPageController.School s = NaesinTestPageController.SCHOOLS.stream()
        .filter(x -> x.slug().equals("deokmyeong-m2")).findFirst().orElseThrow();
    // then
    assertThat(s.name()).isEqualTo("덕명여자중학교");
    assertThat(s.grade()).isEqualTo("2학년");
    assertThat(s.codePrefix()).isEqualTo("TP-NAESIN-DMM2-");
    assertThat(s.scope()).isEqualTo("Lesson 5~7");
  }

  @Test
  void givenSchoolWithRounds_whenJsonLdBuilt_thenFaqCourseAndBreadcrumbUseScreenValues() throws Exception {
    // given
    var school = NaesinTestPageController.SCHOOLS.get(0);
    var groups = java.util.List.of(
        new NaesinTestPageController.Group("Lesson 7", java.util.List.of(row(), row())),
        new NaesinTestPageController.Group("Final", java.util.List.of(row())));
    // when
    String json = NaesinTestPageController.schoolJsonLd(school, 3, groups);
    // then: 올바른 JSON이고, 화면과 같은 학교·범위·회차가 들어 있으며 </script>를 끊는 문자열이 없다
    var tree = new com.fasterxml.jackson.databind.ObjectMapper().readTree(json);
    org.assertj.core.api.Assertions.assertThat(tree.get("@graph").size()).isEqualTo(3);
    org.assertj.core.api.Assertions.assertThat(json)
        .contains("압구정중학교 2학년", "Lesson 7·8", "총 3회입니다. Lesson 7 2회, Final 1회로 구성됩니다.",
            "https://feel2real.co.kr/naesintest/school/apgujeong-m2")
        .doesNotContain("</");
  }

  private static NaesinTestPageController.Row row() {
    return new NaesinTestPageController.Row("C", "1회", "S", "G", "Lesson 7", 40, 20, 100, false);
  }

  @Test
  void givenSingleGroup_whenJsonLdBuilt_thenOnlyTotalRoundsWithoutRepeatingGroupName() {
    // given: 회차 이름이 학교 이름을 그대로 담은 한 묶음뿐인 학교
    var school = NaesinTestPageController.SCHOOLS.get(3);
    var groups = java.util.List.of(new NaesinTestPageController.Group("덕명여중 2학년 2학기 기말 · Lesson 5~7", java.util.List.of(row(), row())));
    // when
    String json = NaesinTestPageController.schoolJsonLd(school, 2, groups);
    // then
    org.assertj.core.api.Assertions.assertThat(json).contains("\"총 2회입니다.\"").doesNotContain("기말 · Lesson 5~7 2회");
  }
}
