package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.GradingForm;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.WrongItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.MemberStudents;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** 내 거울: 목표 저장·고치기·지우기, 자기 기록만 비추기. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.jwt.secret=12345678901234567890123456789012")
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class StudentMirrorMySqlTest {
  static final String URL = "/api/naesintest/app/codi/mirror";
  static final LocalDate TODAY = LocalDate.now(KstTime.ZONE);

  @Autowired MemberStudents members;
  @Autowired UserRepository users;
  @Autowired EasyLessonRecordService records;
  @Autowired JdbcTemplate jdbc;
  @Autowired MockMvc mvc;

  private long member() {
    String id = "mr" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    return users.save(User.builder().loginId(id).password("x").name("견본" + id.substring(2, 8)).nickname(id).role(Role.STUDENT).build()).getUserId();
  }

  /** 홈페이지 로그인으로 시작해 동의까지 마친 학생. */
  private RequestPostProcessor app(long user) throws Exception {
    var p = new AuthenticatedPrincipal(user, "m", "STUDENT", null);
    var cookies = mvc.perform(post("/api/member-app/start")
        .with(authentication(new UsernamePasswordAuthenticationToken(p, null, List.of(new SimpleGrantedAuthority("ROLE_STUDENT")))))
        .contentType("application/json").content("{\"school\":\"견본고\",\"grade\":10}")).andExpect(status().isOk()).andReturn().getResponse().getCookies();
    RequestPostProcessor as = request -> {
      request.setCookies(cookies);
      return request;
    };
    mvc.perform(post("/api/naesintest/app/codi/consent").with(as).contentType("application/json").content("{\"age14Plus\":true,\"guardianConfirmed\":false}"))
        .andExpect(status().isOk());
    return as;
  }

  private void grade(long user, int daysAgo, int correct, String... wrong) {
    long student = members.start(user, "견본고", 10).getStudentId();
    long business = jdbc.queryForObject("SELECT business_id FROM easy_businesses WHERE code=?", Long.class, MemberStudents.BUSINESS_CODE);
    records.createGrading(business, student, new GradingForm(null, TODAY.minusDays(daysAgo).toString(), "영어", "견본 시험", 20, correct,
        java.util.Arrays.stream(wrong).map(t -> new WrongItem("1", t, "내 답 ①")).toList(), null, "GRADED"), "WEB");
  }

  @Test
  void 목표를_정하면_남은_점수를_보이고_다시_정하면_고친다() throws Exception {
    // given
    long user = member();
    var app = app(user);
    grade(user, 20, 14, "관계사", "가주어");
    grade(user, 10, 16, "관계사", "관계사");
    grade(user, 1, 18, "어휘");
    // when 영어 모의고사 1등급을 목표로
    mvc.perform(put(URL + "/goals").with(app).contentType("application/json")
            .content("{\"kind\":\"MOCK\",\"subject\":\"영어\",\"examDate\":\"" + TODAY.plusDays(17) + "\",\"targetGrade\":1}"))
        // then
        .andExpect(status().isOk()).andExpect(jsonPath("$.goals[0].targetScore").value(90)).andExpect(jsonPath("$.goals[0].recent").value(80))
        .andExpect(jsonPath("$.goals[0].recentGrade").value(2)).andExpect(jsonPath("$.goals[0].daysLeft").value(17))
        .andExpect(jsonPath("$.subjects[0].points.length()").value(3))
        .andExpect(jsonPath("$.repeats.length()").value(1)).andExpect(jsonPath("$.repeats[0].tag").value("관계사"))
        .andExpect(jsonPath("$.repeats[0].wrong").value(3)).andExpect(jsonPath("$.repeats[0].days.length()").value(2))
        .andExpect(jsonPath("$.habits[0].state").value("NONE"));
    // when / then 같은 시험·과목은 한 줄
    mvc.perform(put(URL + "/goals").with(app).contentType("application/json").content("{\"kind\":\"MOCK\",\"subject\":\"영어\",\"targetScore\":95}"))
        .andExpect(status().isOk()).andExpect(jsonPath("$.goals.length()").value(1)).andExpect(jsonPath("$.goals[0].targetScore").value(95));
  }

  @Test
  void 다른_학생의_목표는_보이지도_지워지지도_않는다() throws Exception {
    // given
    var mine = app(member());
    var other = app(member());
    mvc.perform(put(URL + "/goals").with(mine).contentType("application/json").content("{\"kind\":\"NAESIN\",\"subject\":\"수학\",\"targetScore\":92}"))
        .andExpect(status().isOk());
    long goal = jdbc.queryForObject("SELECT MAX(goal_id) FROM student_mirror_goals", Long.class);
    // when / then
    mvc.perform(get(URL).with(other)).andExpect(status().isOk()).andExpect(jsonPath("$.goals.length()").value(0));
    mvc.perform(delete(URL + "/goals/" + goal).with(other)).andExpect(status().isNotFound());
    mvc.perform(delete(URL + "/goals/" + goal).with(mine)).andExpect(status().isOk()).andExpect(jsonPath("$.goals.length()").value(0));
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM student_mirror_goals WHERE goal_id=?", Integer.class, goal)).isZero();
  }

  @Test
  void 맞지_않는_목표는_저장하지_않는다() throws Exception {
    // given
    var app = app(member());
    for (String bad : List.of("{\"kind\":\"NAESIN\",\"subject\":\"수학\"}", "{\"kind\":\"NAESIN\",\"subject\":\"수학\",\"targetScore\":101}",
        "{\"kind\":\"MOCK\",\"subject\":\"수학\",\"targetGrade\":1}", "{\"kind\":\"NAESIN\",\"subject\":\"주식\",\"targetScore\":90}",
        "{\"kind\":\"NAESIN\",\"subject\":\"수학\",\"targetScore\":90,\"examDate\":\"2020-01-01\"}")) {
      // when / then
      mvc.perform(put(URL + "/goals").with(app).contentType("application/json").content(bad)).andExpect(status().isBadRequest());
    }
  }

  @Test
  void 로그인하지_않으면_열리지_않는다() throws Exception {
    // given / when / then
    mvc.perform(get(URL)).andExpect(status().is4xxClientError());
  }
}
