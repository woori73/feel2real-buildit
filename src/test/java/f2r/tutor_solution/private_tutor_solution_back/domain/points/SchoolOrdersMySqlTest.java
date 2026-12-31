package f2r.tutor_solution.private_tutor_solution_back.domain.points;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

/** 우리 학교 예상문제 의뢰: 포인트 내기, 만든 파일 넣기, 보내기, 돌려주기, 남의 의뢰 막기. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.jwt.secret=12345678901234567890123456789012")
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class SchoolOrdersMySqlTest {
  static final byte[] PDF = "%PDF-1.4 sample".getBytes(StandardCharsets.UTF_8);
  @Autowired SchoolOrders orders;
  @Autowired PointService points;
  @Autowired UserRepository users;
  @Autowired JdbcTemplate jdbc;
  @Autowired MockMvc mvc;
  long member;
  long friend;
  long admin;

  @BeforeEach
  void setUp() {
    member = user(Role.STUDENT);
    friend = user(Role.STUDENT);
    admin = user(Role.ADMIN);
  }

  long user(Role role) {
    String id = "so" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    return users.save(User.builder().loginId(id).password("x").name("견본").nickname(id).role(role).build()).getUserId();
  }

  void charge(int amount) {
    points.requestCharge(member, amount, "견본", true);
    points.decideCharge(admin, jdbc.queryForObject("SELECT MAX(charge_id) FROM point_charges WHERE user_id=?", Long.class, member), true);
  }

  static SchoolOrders.Form form(int count, boolean rights) {
    return new SchoolOrders.Form("견본고", 10, "영어", "2학기 기말", "2027-07-02", count, "3과, 9월 모의고사 20~30번", "관계사 강조", rights);
  }

  static MockMultipartFile pdf(String field) {
    return new MockMultipartFile(field, "시험지.pdf", "application/pdf", PDF);
  }

  RequestPostProcessor app(long user) throws Exception {
    var cookies = mvc.perform(post("/api/member-app/start").with(as(new AuthenticatedPrincipal(user, "m", "STUDENT", null)))
        .contentType("application/json").content("{\"school\":\"견본고\",\"grade\":10}")).andExpect(status().isOk()).andReturn().getResponse().getCookies();
    return request -> {
      request.setCookies(cookies);
      return request;
    };
  }

  static RequestPostProcessor as(AuthenticatedPrincipal p) {
    return authentication(new UsernamePasswordAuthenticationToken(p, null, List.of(new SimpleGrantedAuthority("ROLE_" + p.role()))));
  }

  @Test
  void 포인트를_낸_만큼_빠지고_모자라거나_확인하지_않으면_의뢰되지_않는다() {
    // given
    charge(10_000);
    // when / then
    assertThatThrownBy(() -> orders.order(member, form(40, false), List.of(), List.of())).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> orders.order(member, form(50, true), List.of(), List.of())).isInstanceOf(ResponseStatusException.class);
    assertThat(points.balance(member)).isEqualTo(10_000);
    orders.order(member, form(40, true), List.of(pdf("exams")), List.of());
    assertThat(points.balance(member)).isEqualTo(4_000);
    assertThatThrownBy(() -> orders.order(member, form(80, true), List.of(), List.of())).isInstanceOf(ResponseStatusException.class).hasMessageContaining("402");
    assertThat(orders.mine(member)).hasSize(1);
    Object id = orders.mine(member).getFirst().get("id");
    assertThat(orders.all()).filteredOn(o -> id.equals(o.get("id"))).singleElement()
        .satisfies(o -> assertThat(o.get("examDate")).isEqualTo("2027-07-02")); // 날짜 뒤에 시각이 붙지 않는다
    assertThat(orders.newest(PointService.now().minusMinutes(1))).containsEntry("school", "견본고");
  }

  @Test
  void 문제지와_해설지가_다_있어야_보내고_보낸_뒤에만_본인이_받는다() throws Exception {
    // given
    charge(6_000);
    long id = orders.order(member, form(40, true), List.of(pdf("exams")), List.of(pdf("notes")));
    orders.addResult(id, SchoolOrders.QUESTION, PDF);
    // when / then
    assertThatThrownBy(() -> orders.send(admin, id)).isInstanceOf(ResponseStatusException.class);
    orders.addResult(id, SchoolOrders.ANSWER, PDF);
    orders.addResult(id, SchoolOrders.ANSWER, PDF); // 다시 넣으면 바뀐다
    long file = jdbc.queryForObject("SELECT file_id FROM school_order_files WHERE order_id=? AND kind='ANSWER'", Long.class, id);
    String url = "/api/naesintest/app/orders/files/" + file;
    mvc.perform(get(url).with(app(member))).andExpect(status().isNotFound());
    orders.send(admin, id);
    mvc.perform(get(url).with(app(member))).andExpect(status().isOk());
    mvc.perform(get(url).with(app(friend))).andExpect(status().isNotFound());
    long exam = jdbc.queryForObject("SELECT file_id FROM school_order_files WHERE order_id=? AND kind='EXAM'", Long.class, id);
    assertThatThrownBy(() -> orders.result(member, exam)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> orders.giveBack(admin, id, "늦음")).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void 만들_수_없으면_낸_포인트를_모두_돌려주고_계좌_환불_금액도_그대로다() {
    // given
    charge(6_000);
    long id = orders.order(member, form(40, true), List.of(), List.of());
    assertThat(points.refundable(member)).isZero();
    // when
    orders.giveBack(admin, id, "시험 범위 자료가 없어 만들기 어려워요.");
    // then
    assertThat(points.balance(member)).isEqualTo(6_000);
    assertThat(points.refundable(member)).isEqualTo(6_000);
    assertThat(orders.mine(member).getFirst()).containsEntry("status", "REFUNDED").containsEntry("files", List.of());
    assertThatThrownBy(() -> orders.giveBack(admin, id, "두 번")).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void 앱에서_의뢰하고_관리_화면은_관리자만_연다() throws Exception {
    // given
    charge(10_000);
    // when / then
    mvc.perform(multipart("/api/naesintest/app/orders").file(pdf("exams")).param("school", "견본고").param("grade", "10")
        .param("subject", "영어").param("term", "2학기 기말").param("count", "80").param("range", "3과").param("rights", "true")
        .with(app(member))).andExpect(status().isOk());
    mvc.perform(get("/api/naesintest/app/orders").with(app(member))).andExpect(status().isOk())
        .andExpect(jsonPath("$.points").value(0)).andExpect(jsonPath("$.orders[0].status").value("PAID"));
    mvc.perform(get("/api/admin/points/orders").with(app(member))).andExpect(status().is4xxClientError());
    mvc.perform(get("/api/admin/points/orders").with(as(new AuthenticatedPrincipal(admin, "a", "ADMIN", null)))).andExpect(status().isOk());
    mvc.perform(get("/mcp/csat-bank/school-orders")).andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.error").exists());
    long id = PointService.number(orders.mine(member).getFirst(), "id");
    mvc.perform(post("/api/admin/points/orders/" + id + "/give-back").with(app(member)).contentType("application/json").content("{}")).andExpect(status().is4xxClientError());
    assertThat(Map.copyOf(SchoolOrders.PRICES)).containsEntry(80, 10_000);
  }
}
