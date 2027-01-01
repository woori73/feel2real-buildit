package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.StudentSheets.MarkForm;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

/** 채점·확인 시험을 실제 DB에 적고 읽는다. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.jwt.secret=12345678901234567890123456789012")
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class StudentSheetsMySqlTest {
  @Autowired JdbcTemplate jdbc;
  @Autowired MockMvc mvc;
  final long student = ThreadLocalRandom.current().nextLong(1_000_000_000L, 2_000_000_000L);

  private StudentSheets at(long student, String when) throws Exception {
    var codi = mock(StudentCodiService.class);
    var me = mock(StudentCodiService.Me.class, RETURNS_DEEP_STUBS);
    when(me.businessId()).thenReturn(1L);
    when(me.student().getStudentId()).thenReturn(student);
    when(me.student().getGrade()).thenReturn((byte) 9);
    when(codi.consentedMe(any())).thenReturn(me);
    return new StudentSheets(codi, new StudySheets(new ClassPathResource("study-sheets/sample.json")), jdbc, Clock.fixed(Instant.parse(when), ZoneOffset.UTC));
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> list(Map<String, Object> body, String key) { return (List<Map<String, Object>>) body.get(key); }

  @Test
  void 종이_채점은_누르지_않은_번호를_맞음으로_적고_그날은_고칠_수_있다() throws Exception {
    // given
    var day = at(student, "2027-01-04T01:00:00Z");
    // when 3번 틀림, 4번 못 풂 → 같은 날 3번만 못 풂으로 고침
    var first = day.mark(null, "1-1-ma1", new MarkForm(List.of("3"), List.of("4"), null)).getBody();
    day.mark(null, "1-1-ma1", new MarkForm(List.of(), List.of("3"), null));
    // then
    assertThat(first).containsEntry("right", 2).containsEntry("total", 4).doesNotContainKey("grade");
    assertThat(list(first, "wrongTags")).extracting(t -> t.get("tag")).containsExactly("나머지정리");
    assertThat(list(day.sheet(null, "1-1-ma1").getBody(), "items")).extracting(i -> i.get("result")).containsExactly("O", "O", "BLANK", "O");
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM student_sheet_marks WHERE student_id=?", Integer.class, student)).isEqualTo(4);
    // 다음 날 펴면 새로 채점한다
    assertThat(list(at(student, "2027-01-05T01:00:00Z").sheet(null, "1-1-ma1").getBody(), "items")).allSatisfy(i -> assertThat(i).doesNotContainKey("result"));
  }

  @Test
  void 확인_시험은_정답을_낸_뒤에만_주고_처음_낸_답으로_등급을_정한다() throws Exception {
    // given 문항 i의 정답은 i%5+1
    var day = at(student, "2027-01-04T01:00:00Z");
    assertThat(list(day.sheet(null, "check-ma-1").getBody(), "items")).allSatisfy(i -> assertThat(i).containsKeys("html", "choices").doesNotContainKeys("answer", "solution", "tag"));
    var answers = new HashMap<String, Integer>();
    for (int i = 0; i < 7; i++) answers.put("" + (i + 1), i % 5 + 1);
    answers.put("8", 1);
    // when 일곱 맞음, 하나 틀림, 둘 못 풂
    var out = day.mark(null, "check-ma-1", new MarkForm(null, null, answers)).getBody();
    for (int i = 7; i < 10; i++) answers.put("" + (i + 1), i % 5 + 1);
    var again = day.mark(null, "check-ma-1", new MarkForm(null, null, answers)).getBody();
    // then
    assertThat(out).containsEntry("right", 7).containsEntry("grade", new StudySheets.Grade(2, 1, 3));
    assertThat(list(out, "items")).extracting(i -> i.get("result")).containsExactly("O", "O", "O", "O", "O", "O", "O", "X", "BLANK", "BLANK");
    assertThat(list(again, "checks").getFirst()).containsEntry("right", 7);
    assertThat(again).containsEntry("right", 10).doesNotContainKey("grade");
  }

  @Test
  void 남의_기록은_보이지_않고_없는_쪽과_이상한_번호는_받지_않는다() throws Exception {
    // given
    var mine = at(student, "2027-01-04T01:00:00Z");
    mine.mark(null, "1-1-ma1", new MarkForm(List.of("1"), null, null));
    // when·then
    assertThat(list(at(student + 1, "2027-01-04T01:00:00Z").view(null).getBody(), "skills")).isEmpty();
    assertThatThrownBy(() -> mine.sheet(null, "9-9-ma1")).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> mine.mark(null, "1-1-ma1", new MarkForm(List.of("9"), null, null))).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> mine.mark(null, "1-1-ma1", new MarkForm(List.of("1"), List.of("1"), null))).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> mine.mark(null, "check-ma-1", new MarkForm(null, null, Map.of("1", 6)))).isInstanceOf(IllegalArgumentException.class);
    mvc.perform(get("/api/naesintest/app/codi/sheets")).andExpect(status().is4xxClientError());
  }
}
