package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.StudentSheets.Mark;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.StudySheets.Grade;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

/** 문항표 읽기와 익힘·먼저 할 유형·예상 등급 셈(DB 없이). */
class StudentSheetsTest {
  static final LocalDate DAY = LocalDate.of(2027, 1, 4);
  final StudySheets sheets = new StudySheets(new ClassPathResource("study-sheets/sample.json"));
  final StudentSheets service = new StudentSheets(null, sheets, null, null);

  StudentSheetsTest() throws Exception {}

  private static List<Mark> marks(String tag, String... results) {
    var out = new ArrayList<Mark>();
    for (String r : results) out.add(new Mark("1-1-ma1", "x-" + out.size(), "수학", tag, r, DAY));
    return out;
  }

  /** 확인 시험을 그날 right문항 맞힌 기록. */
  private List<Mark> check(LocalDate on, int right) {
    var out = new ArrayList<Mark>();
    for (var i : sheets.items("check-ma-1")) out.add(new Mark("check-ma-1", i.id(), "수학", i.tag(), out.size() < right ? "O" : "X", on));
    return out;
  }

  @Test
  void 실제_문항표는_모두_읽히고_등급표와_문항수가_맞는다() throws Exception {
    // given·when: 운영에 들어가는 파일
    var real = new StudySheets();
    // then
    for (int grade = 7; grade <= 12; grade++) for (String sheet : real.checks(grade)) assertThat(real.grades(real.items(sheet).getFirst().subject(), real.items(sheet).size())).as(sheet).isNotEmpty();
  }

  @Test
  void 문항_번호로_쪽을_나누고_확인_시험만_따로_낸다() {
    assertThat(sheets.items("1-1-ma1")).extracting(i -> i.no("1-1-ma1")).containsExactly("1", "2", "3", "4");
    assertThat(sheets.checks(9)).containsExactly("check-ma-1");
    assertThat(sheets.checks(12)).isEmpty(); // 견본은 중3·고1용
    assertThat(sheets.grades("수학", 10).get(7)).isEqualTo(new Grade(2, 1, 3));
    assertThat(sheets.grades("수학", 9)).isEmpty();
    assertThat(sheets.minutes("수학")).isEqualTo(25);
  }

  @Test
  void 정답이나_보기가_빠진_확인_시험과_번호가_겹친_표는_읽지_않는다() {
    // given
    String item = "{\"id\":\"check-ma-9-1\",\"subject\":\"수학\",\"tag\":\"가\",\"answer\":\"6\",\"html\":\"가\",\"choices\":[\"1\",\"2\",\"3\",\"4\",\"5\"],\"solution\":\"가\"}";
    String paper = "{\"id\":\"1-1-ma1-1\",\"subject\":\"수학\",\"tag\":\"가\"}";
    // when·then
    for (String body : List.of(item, paper + "," + paper, "{\"id\":\"1-1-ma1-1\",\"subject\":\"체육\",\"tag\":\"가\"}")) {
      var file = new ByteArrayResource(("{\"items\":[" + body + "]}").getBytes(StandardCharsets.UTF_8));
      assertThatThrownBy(() -> new StudySheets(file)).isInstanceOf(IllegalStateException.class);
    }
  }

  @Test
  void 약한_앞_단계가_있으면_그것부터_권하고_없으면_자기_자신이다() {
    // given 나머지정리를 틀렸고, 앞 단계 항등식은 익혔고 다항식의 나눗셈은 계속 틀림
    var all = marks("나머지정리", "X", "X", "X");
    all.addAll(marks("항등식", "O", "O", "O", "O"));
    assertThat(service.first("수학", "나머지정리", all, new HashSet<>())).isEqualTo("나머지정리");
    // when
    all.addAll(marks("다항식의 나눗셈", "X", "X", "X"));
    // then 인수정리 → 나머지정리 → 다항식의 나눗셈까지 거슬러 간다
    assertThat(service.first("수학", "나머지정리", all, new HashSet<>())).isEqualTo("다항식의 나눗셈");
    assertThat(service.first("수학", "인수정리", all, new HashSet<>())).isEqualTo("다항식의 나눗셈");
  }

  @Test
  void 세_문항보다_적으면_익힘을_말하지_않고_못_푼_문항은_빼고_센다() {
    // given
    var all = marks("항등식", "X", "X", "BLANK", "BLANK");
    // when
    Map<String, Object> skill = service.skill("수학", "항등식", all);
    // then
    assertThat(skill).containsEntry("seen", 2).containsEntry("wrong", 2L).containsEntry("level", null);
    assertThat(service.skill("수학", "항등식", marks("항등식", "X", "X", "X"))).containsEntry("level", "낮음");
  }

  @Test
  @SuppressWarnings("unchecked")
  void 예상_등급은_처음_본_날로_정하고_다시_풀어도_그대로다() {
    // given 첫날 7문항, 이틀 뒤 답을 알고 10문항
    var all = new ArrayList<>(check(DAY, 7));
    all.addAll(check(DAY.plusDays(2), 10));
    // when
    var out = service.summary(all, 9);
    // then
    var row = ((List<Map<String, Object>>) out.get("checks")).getFirst();
    assertThat(row).containsEntry("right", 7).containsEntry("grade", new Grade(2, 1, 3)).containsEntry("on", "2027-01-04");
    assertThat(((Map<String, Map<String, Object>>) out.get("grades")).get("수학")).containsEntry("right", 7);
    assertThat(service.summary(List.of(), 9).get("grades")).isEqualTo(Map.of());
  }

  @Test
  @SuppressWarnings("unchecked")
  void 다시_볼_유형은_틀린_것만_많이_틀린_순서로_익힌_것은_뺀다() {
    // given
    var all = marks("나머지정리", "X", "X", "X");
    all.addAll(marks("항등식", "X"));
    all.addAll(marks("곱셈 공식", "X", "O", "O", "O", "O", "O"));
    all.addAll(marks("복소수의 계산", "O"));
    // when
    var skills = (List<Map<String, Object>>) service.summary(all, 9).get("skills");
    // then
    assertThat(skills).extracting(s -> s.get("tag")).containsExactly("나머지정리", "항등식");
    assertThat(skills.getFirst()).containsEntry("first", "항등식");
  }
}
