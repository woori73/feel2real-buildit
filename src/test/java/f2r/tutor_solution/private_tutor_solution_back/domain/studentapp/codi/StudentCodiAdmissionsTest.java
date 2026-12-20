package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service.AdmissionsArticleService.Summary;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StudentCodiAdmissionsTest {

  @Test
  @DisplayName("given 공개 글 5편 when 입시 뉴스 then 최신 3편만 앱 주소와 함께, 전체 수도 준다")
  @SuppressWarnings("unchecked")
  void newsTopThree() {
    // given
    var all = List.of(
        new Summary(5L, "바뀌는 입시", "17-②", "다섯", "요약", LocalDate.of(2026, 12, 20)),
        new Summary(4L, "바뀌는 입시", "17-①", "넷", null, LocalDate.of(2026, 12, 20)),
        new Summary(3L, "바뀌는 입시", "16-⑧", "셋", null, LocalDate.of(2026, 12, 20)),
        new Summary(2L, null, null, "둘", null, LocalDate.of(2026, 12, 19)),
        new Summary(1L, null, null, "하나", null, null));
    // when
    var news = StudentCodiAdmissions.news(all);
    // then
    var items = (List<Map<String, Object>>) news.get("items");
    assertThat(items).hasSize(3);
    assertThat(items.get(0)).containsEntry("url", "/admissions/articles/5").containsEntry("label", "바뀌는 입시 17-②")
        .containsEntry("publishedOn", "2026-12-20");
    assertThat(news).containsEntry("total", 5).containsEntry("moreUrl", "/admissions/articles");
  }

  @Test
  @DisplayName("given 학년·고른 학년도·질문 when year then 질문의 학년도 > 고른 학년도 > 학년(고3=2027)")
  void yearChoice() {
    // when / then
    assertThat(StudentCodiAdmissions.year("수시 원서 몇 장?", null, "고3")).isEqualTo(2027);
    assertThat(StudentCodiAdmissions.year("수시 원서 몇 장?", null, "고2")).isEqualTo(2028);
    assertThat(StudentCodiAdmissions.year("수시 원서 몇 장?", 2027, "고1")).isEqualTo(2027);
    assertThat(StudentCodiAdmissions.year("2028학년도 수시 원서", 2027, "고3")).isEqualTo(2028);
  }

  @Test
  @DisplayName("given 1~12 학년 또는 학교 안 학년 when 학년 이름을 만들면 then 중·고 학년으로 바꾼다")
  void koreanGradeLabel() {
    // given / when / then
    assertThat(StudentCodiAdmissions.gradeLabel("", 8)).isEqualTo("중2");
    assertThat(StudentCodiAdmissions.gradeLabel("", 12)).isEqualTo("고3");
    assertThat(StudentCodiAdmissions.gradeLabel("압구정고", 2)).isEqualTo("고2");
    assertThat(StudentCodiAdmissions.gradeLabel("신사중학교", 1)).isEqualTo("중1");
    assertThat(StudentCodiAdmissions.gradeLabel("", 3)).isEqualTo("3학년");
    assertThat(StudentCodiAdmissions.gradeLabel("", null)).isNull();
  }
}
