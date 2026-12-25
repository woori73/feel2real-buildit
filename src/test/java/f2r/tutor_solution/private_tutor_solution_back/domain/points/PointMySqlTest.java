package f2r.tutor_solution.private_tutor_solution_back.domain.points;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.hamcrest.Matchers;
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
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {"app.jwt.secret=12345678901234567890123456789012", "app.home.bank-transfer-public=true"})
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class PointMySqlTest {
  @Autowired PointService points;
  @Autowired UserRepository users;
  @Autowired JdbcTemplate jdbc;
  @Autowired MockMvc mvc;
  long student;
  long friend;
  long admin;
  String school;

  @BeforeEach
  void setUp() {
    student = user(Role.STUDENT);
    friend = user(Role.STUDENT);
    admin = user(Role.ADMIN);
    school = "견본" + UUID.randomUUID().toString().substring(0, 8) + "고";
  }

  long user(Role role) {
    String id = "pt" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    return users.save(User.builder().loginId(id).password("x").name("견본").nickname(id).role(role).build()).getUserId();
  }

  static MultipartFile pdf() {
    return new MockMultipartFile("files", "시험지.pdf", "application/pdf", ("%PDF-1.4 " + UUID.randomUUID()).getBytes(StandardCharsets.UTF_8));
  }

  long waitingCharge(long user) {
    return jdbc.queryForObject("SELECT MAX(charge_id) FROM point_charges WHERE user_id=?", Long.class, user);
  }

  long lastExam(long user) {
    return jdbc.queryForObject("SELECT MAX(exam_id) FROM point_exams WHERE user_id=?", Long.class, user);
  }

  void charge(long user, int amount) {
    points.requestCharge(user, amount, "견본", true);
    points.decideCharge(admin, waitingCharge(user), true);
  }

  long product(int questions) throws Exception {
    String title = "견본 변형 문제 " + UUID.randomUUID();
    long id = points.addProduct(admin, new PointService.Item(title, questions, null, null, null, null, null, null, null), pdf().getBytes(), null);
    points.showProduct(id, true);
    return id;
  }

  @Test
  void 입금을_확인해야_한_번만_쌓인다() {
    // given
    points.requestCharge(student, 10_000, "견본", true);
    long id = waitingCharge(student);
    assertThat(points.balance(student)).isZero();
    // when
    points.decideCharge(admin, id, true);
    // then
    assertThat(points.balance(student)).isEqualTo(10_000);
    assertThatThrownBy(() -> points.decideCharge(admin, id, true)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> points.cancelCharge(student, id)).isInstanceOf(ResponseStatusException.class);
    assertThat(points.balance(student)).isEqualTo(10_000);
  }

  @Test
  void 보호자_동의를_확인하지_않으면_충전을_신청하지_못한다() {
    // given / when / then
    assertThatThrownBy(() -> points.requestCharge(student, 3_000, "견본", false)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void 다른_회원의_신청은_취소하지_못하고_금액은_천원_단위다() {
    // given
    points.requestCharge(student, 3_000, "견본", true);
    // when / then
    assertThatThrownBy(() -> points.cancelCharge(friend, waitingCharge(student))).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> points.requestCharge(student, 1_500, "견본", true)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> points.requestCharge(student, -1_000, "견본", true)).isInstanceOf(ResponseStatusException.class);
    points.cancelCharge(student, waitingCharge(student));
    assertThat(points.balance(student)).isZero();
  }

  @Test
  void 변형_문제는_문항당_150포인트이고_다시_받아도_더_빠지지_않는다() throws Exception {
    // given
    charge(student, 10_000);
    long id = product(40);
    // when
    points.buy(student, id);
    points.buy(student, id);
    // then
    assertThat(points.balance(student)).isEqualTo(4_000);
    assertThat(points.product(student, id, false).mediaType()).isEqualTo("application/pdf");
    assertThatThrownBy(() -> points.product(friend, id, false)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> points.buy(friend, id)).hasMessageContaining("모자랍니다");
  }

  @Test
  void 동시에_눌러도_잔액보다_많이_쓰지_못한다() throws Exception {
    // given: 한 개만 살 수 있는 포인트와 서로 다른 두 개
    charge(student, 6_000);
    long first = product(40);
    long second = product(40);
    Callable<Boolean> a = () -> bought(first);
    Callable<Boolean> b = () -> bought(second);
    // when
    long done;
    try (var pool = Executors.newFixedThreadPool(2)) {
      done = pool.invokeAll(List.of(a, b)).stream().filter(f -> f.resultNow()).count();
    }
    // then
    assertThat(done).isEqualTo(1);
    assertThat(points.balance(student)).isZero();
  }

  boolean bought(long product) {
    try {
      points.buy(student, product);
      return true;
    } catch (ResponseStatusException e) {
      return false;
    }
  }

  @Test
  void 기출은_과목마다_1500포인트이고_같은_시험은_먼저_확인한_한_명만_받는다() {
    // given: 같은 시험을 학교 이름만 다르게 적어 두 사람이 올렸다
    points.submitExam(student, school + "등학교", 1, "수학", "1학기 중간", List.of(pdf()));
    points.submitExam(friend, school, 1, "수학", "1학기 중간", List.of(pdf()));
    points.submitExam(student, school, 1, "국어", "1학기 중간", List.of(pdf()));
    // when
    points.acceptExam(admin, lastExam(student));
    points.acceptExam(admin, jdbc.queryForObject("SELECT MIN(exam_id) FROM point_exams WHERE user_id=?", Long.class, student));
    // then
    assertThat(points.balance(student)).isEqualTo(3_000);
    assertThatThrownBy(() -> points.acceptExam(admin, lastExam(friend))).hasMessageContaining("이미 드렸습니다");
    points.rejectExam(admin, lastExam(friend), "먼저 올린 분이 있습니다.");
    assertThat(points.balance(friend)).isZero();
    assertThatThrownBy(() -> points.submitExam(friend, school, 1, "수학", "1학기 중간", List.of(pdf()))).hasMessageContaining("이미 받은 시험");
  }

  @Test
  void 같은_파일과_받지_않는_과목_학년_형식은_거른다() {
    // given
    MultipartFile file = pdf();
    points.submitExam(student, school, 2, "영어", "2학기 기말", List.of(file));
    // when / then
    assertThatThrownBy(() -> points.submitExam(friend, school, 1, "영어", "2학기 중간", List.of(file))).hasMessageContaining("이미 받은 시험지");
    assertThatThrownBy(() -> points.submitExam(friend, school, 3, "영어", "2학기 중간", List.of(pdf()))).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> points.submitExam(friend, school, 1, "물리학", "2학기 중간", List.of(pdf()))).isInstanceOf(ResponseStatusException.class);
    var text = new MockMultipartFile("files", "시험지.pdf", "application/pdf", "안녕".getBytes(StandardCharsets.UTF_8));
    assertThatThrownBy(() -> points.submitExam(friend, school, 1, "영어", "2학기 중간", List.of(text))).hasMessageContaining("PDF만");
  }

  @Test
  void 친구_추천은_한_명당_한_번이고_학생_앱_번호는_지나간다() {
    // given / when
    points.rewardInvite(student, friend);
    points.rewardInvite(-5, admin);
    // then
    assertThat(points.balance(student)).isEqualTo(1_500);
    assertThatThrownBy(() -> points.rewardInvite(student, friend)).isInstanceOf(RuntimeException.class);
    assertThat(points.balance(student)).isEqualTo(1_500);
  }

  @Test
  void 원장은_다른_학원_원장을_추천했을_때만_받는다() throws Exception {
    // given: 원장이 추천한 학생 한 명과 아직 학원을 등록하지 않은 원장 한 명
    long owner = user(Role.TUTOR);
    long other = user(Role.TUTOR);
    for (long invitee : new long[] {friend, other}) {
      jdbc.update("INSERT INTO codi_invite_joins (inviter_user_id, invitee_user_id, joined_at) VALUES (?, ?, NOW(6))", owner, invitee);
      points.rewardInvite(owner, invitee);
    }
    points.rewardInvitedOwners(owner);
    assertThat(points.balance(owner)).isZero();
    // when: 추천받은 원장이 자기 학원을 등록하고, 추천한 원장이 포인트를 두 번 연다
    jdbc.update("INSERT INTO academies (tutor_user_id, slug, name, logo_storage_key, intro, status, is_visible) VALUES (?, ?, '견본학원', 'logo', 'intro', 'PUBLISHED', TRUE)",
        other, "sample-" + UUID.randomUUID());
    for (int i = 0; i < 2; i++) {
      mvc.perform(get("/api/points").with(as(owner, "TUTOR"))).andExpect(status().isOk()).andExpect(jsonPath("$.balance").value(1_500));
    }
    // then: 한 번만 들어오고, 화면 이름도 원장용이다
    mvc.perform(get("/points").with(as(owner, "TUTOR"))).andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("다른 원장님 추천")));
    mvc.perform(get("/points").with(as(student, "STUDENT"))).andExpect(content().string(Matchers.containsString("친구 추천")));
  }

  @Test
  void 돌려줄_수_있는_것은_충전한_돈에서_남은_만큼이다() throws Exception {
    // given: 충전 10,000 + 추천 1,500 에서 6,000을 썼다
    charge(student, 10_000);
    points.rewardInvite(student, friend);
    points.buy(student, product(40));
    assertThat(points.refundable(student)).isEqualTo(5_500);
    assertThatThrownBy(() -> points.refund(admin, student, 5_501, UUID.randomUUID().toString())).isInstanceOf(ResponseStatusException.class);
    // when: 같은 요청이 두 번 와도
    String request = UUID.randomUUID().toString();
    points.refund(admin, student, 5_000, request);
    points.refund(admin, student, 5_000, request);
    // then
    assertThat(points.balance(student)).isEqualTo(500);
    // 추천으로만 받은 포인트는 돈으로 돌려주지 않는다
    points.rewardInvite(friend, admin);
    assertThat(points.refundable(friend)).isZero();
  }

  @Test
  void 화면은_로그인한_회원에게_관리자_화면은_관리자에게만_열린다() throws Exception {
    // given / when / then
    mvc.perform(get("/api/points")).andExpect(status().isUnauthorized());
    for (String page : List.of("/points", "/admin/points")) {
      mvc.perform(get(page).accept("text/html")).andExpect(status().is3xxRedirection())
          .andExpect(redirectedUrlPattern("/?login=required&returnUrl=*"));
    }
    mvc.perform(get("/points").with(as(student, "STUDENT"))).andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("한 명당 1,500포인트")));
    mvc.perform(get("/api/points").with(as(student, "STUDENT"))).andExpect(status().isOk()).andExpect(jsonPath("$.balance").value(0));
    mvc.perform(get("/api/admin/points").with(as(student, "STUDENT"))).andExpect(status().isForbidden());
    mvc.perform(get("/api/admin/points").with(as(student, "TUTOR"))).andExpect(status().isForbidden());
    mvc.perform(get("/admin/points").with(as(admin, "ADMIN"))).andExpect(status().isOk());
    mvc.perform(get("/api/admin/points").with(as(admin, "ADMIN"))).andExpect(status().isOk());
    mvc.perform(post("/api/points/charges").with(as(student, "STUDENT")).contentType("application/json")
        .content("{\"amount\":500,\"depositor\":\"견본\",\"guardianOk\":true}")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
  }

  RequestPostProcessor as(long userId, String role) {
    var me = new AuthenticatedPrincipal(userId, "u" + userId, role, null);
    return authentication(new UsernamePasswordAuthenticationToken(me, null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
  }
}
