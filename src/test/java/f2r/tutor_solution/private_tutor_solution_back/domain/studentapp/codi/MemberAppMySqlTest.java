package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.MemberCodi.Kind;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordIdentityRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.MemberStudents;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppCodeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiInviteCodeRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.web.server.ResponseStatusException;

/** 회원용 학생 앱: 들어가기, 학원 명단과 섞이지 않기, 주 10회 무료와 포인트, 탈퇴. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.jwt.secret=12345678901234567890123456789012")
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class MemberAppMySqlTest {
  /** 2026-12-25(금) 21:00 한국 시간. */
  static final Instant FRIDAY = Instant.parse("2026-12-25T12:00:00Z");

  @Autowired MemberStudents members;
  @Autowired PointService points;
  @Autowired UserRepository users;
  @Autowired EasyStudentRepository students;
  @Autowired CoordIdentityRepository identities;
  @Autowired StudentAppCodeService codes;
  @Autowired CodiInviteCodeRepository invites;
  @Autowired JdbcTemplate jdbc;
  @Autowired EasyLessonRecordService records;
  @Autowired MockMvc mvc;
  String name;
  long member;

  @BeforeEach
  void setUp() {
    String id = "mb" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    name = "견본" + id.substring(2, 8);
    member = users.save(User.builder().loginId(id).password("x").name(name).nickname(id).role(Role.STUDENT).build()).getUserId();
  }

  MemberCodi codi(Instant now) {
    return new MemberCodi(jdbc, members, points, Clock.fixed(now, ZoneOffset.UTC));
  }

  void give(long user, int amount) {
    jdbc.update("INSERT INTO point_entries (user_id, kind, amount, ref_key, memo, created_by, created_at) VALUES (?, 'CHARGE', ?, ?, '견본', ?, NOW(6))",
        user, amount, "TEST:" + UUID.randomUUID(), user);
  }

  static RequestPostProcessor as(AuthenticatedPrincipal p) {
    return authentication(new UsernamePasswordAuthenticationToken(p, null, List.of(new SimpleGrantedAuthority("ROLE_" + p.role()))));
  }

  /** 홈페이지 로그인으로 시작해 받은 학생 앱 쿠키로 부른다. */
  RequestPostProcessor app(long user) throws Exception {
    var cookies = mvc.perform(post("/api/member-app/start").with(as(new AuthenticatedPrincipal(user, "m", "STUDENT", null)))
        .contentType("application/json").content("{\"school\":\"견본고\",\"grade\":10}")).andExpect(status().isOk()).andReturn().getResponse().getCookies();
    return request -> {
      request.setCookies(cookies);
      return request;
    };
  }

  @Test
  void 회원은_학교와_학년만_정하면_들어가고_학원_명단에는_나오지_않는다() {
    // given / when
    StudentAppCode first = members.start(member, " 견본고 ", 10);
    StudentAppCode again = members.start(member, "견본고", 11);
    // then
    assertThat(again.getCodeId()).isEqualTo(first.getCodeId());
    assertThat(codes.activeSession(first.getCodeId(), first.getStudentId())).isPresent();
    assertThat(members.userOf(first.getStudentId())).isEqualTo(member);
    assertThat(members.profile(member)).containsEntry("started", true).containsEntry("school", "견본고");
    assertThat(((Number) members.profile(member).get("grade")).intValue()).isEqualTo(11);
    assertThat(students.findAllByOrderByNameAsc()).noneMatch(s -> s.getStudentId().equals(first.getStudentId()));
    assertThat(students.findByNameIn(List.of(name))).isEmpty();
    assertThat(identities.findByNameOrderByStudentIdAsc(name)).isEmpty();
  }

  @Test
  void 학교나_학년이_없으면_들어가지_못한다() {
    // given / when / then
    assertThatThrownBy(() -> members.start(member, " ", 10)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> members.start(member, "견본고", 3)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void 대화는_한_주에_열_번_무료이고_그_뒤에는_10포인트_센_모델은_50포인트다() {
    // given
    long student = members.start(member, "견본고", 10).getStudentId();
    var friday = codi(FRIDAY);
    for (int i = 0; i < 10; i++) friday.charge(student, i % 2 == 0 ? Kind.TALK : Kind.STRONG);
    // when / then: 무료를 다 쓰고 포인트가 없으면 묻지 못한다
    assertThat(friday.status(student).freeLeft()).isZero();
    assertThatThrownBy(() -> friday.require(student, Kind.TALK)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("402");
    // when / then: 보통 대화 10, 센 모델 50
    give(member, 70);
    friday.require(student, Kind.STRONG);
    assertThat(friday.charge(student, Kind.STRONG)).returns(20, MemberCodi.Status::points).returns(50, MemberCodi.Status::spent);
    assertThatThrownBy(() -> friday.require(student, Kind.STRONG)).isInstanceOf(ResponseStatusException.class);
    // when / then: 이미 준 답은 포인트가 모자라도 잔액을 음수로 만들지 않는다
    assertThat(friday.charge(student, Kind.STRONG)).returns(20, MemberCodi.Status::points).returns(0, MemberCodi.Status::spent);
    friday.require(student, Kind.TALK);
    assertThat(friday.charge(student, Kind.TALK).points()).isEqualTo(10);
    // when / then: 일요일 밤까지는 그대로, 월요일 0시(한국)에 다시 10번
    assertThat(codi(Instant.parse("2026-12-27T14:59:00Z")).status(student).freeLeft()).isZero();
    assertThat(codi(Instant.parse("2026-12-27T15:00:00Z")).status(student).freeLeft()).isEqualTo(10);
  }

  @Test
  void 비슷한_문제_만들기는_무료_횟수가_남아도_100포인트다() {
    // given
    long student = members.start(member, "견본고", 10).getStudentId();
    var friday = codi(FRIDAY);
    // when / then
    assertThatThrownBy(() -> friday.require(student, Kind.MAKE)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("402");
    give(member, 110);
    friday.require(student, Kind.MAKE);
    assertThat(friday.charge(student, Kind.MAKE)).returns(10, MemberCodi.Status::points).returns(10, MemberCodi.Status::freeLeft);
  }

  @Test
  void 홈페이지_로그인으로_시작하면_학생_앱_로그인_쿠키를_받는다() throws Exception {
    // given
    var login = as(new AuthenticatedPrincipal(member, "m", "STUDENT", null));
    // when / then
    mvc.perform(get("/api/member-app")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/member-app").with(login)).andExpect(status().isOk()).andExpect(jsonPath("$.started").value(false));
    mvc.perform(get("/api/naesintest/app/codi/home").with(app(member))).andExpect(status().isOk())
        .andExpect(jsonPath("$.consented").value(false));
  }

  @Test
  void 회원의_첫_화면에는_남은_횟수가_있고_학원_전용_기능은_막힌다() throws Exception {
    // given
    var app = app(member);
    String codi = "/api/naesintest/app/codi";
    // when / then
    mvc.perform(post(codi + "/consent").with(app).contentType("application/json").content("{\"age14Plus\":true,\"guardianConfirmed\":false}")).andExpect(status().isOk());
    mvc.perform(get(codi + "/home").with(app)).andExpect(status().isOk())
        .andExpect(jsonPath("$.member.freeLeft").value(10)).andExpect(jsonPath("$.features.MATERIALS").value(false));
    mvc.perform(get(codi + "/messages").with(app)).andExpect(status().isForbidden());
    assertThat(records.studentBook(members.start(member, "견본고", 10).getBusinessId(), members.start(member, "견본고", 10).getStudentId()))
        .containsEntry("attendance", List.of()); // 코디 도구(학습 자료·학습 기록)가 읽는 학생부도 비어 있을 뿐 막히지 않는다
    mvc.perform(get("/api/naesintest/app/practice").with(app)).andExpect(status().isOk());
    // when / then: 친구 추천은 회원 번호로 이어져 1,500포인트를 받는다
    mvc.perform(get(codi + "/invite").with(app)).andExpect(status().isOk());
    assertThat(invites.findById(member)).isPresent();
  }

  @Test
  void 탈퇴하면_앱_로그인이_끊기고_이름이_지워지며_돌려줄_돈이_있으면_먼저_돌려받는다() {
    // given
    var code = members.start(member, "견본고", 10);
    give(member, 1_000);
    // when / then
    assertThatThrownBy(() -> members.leave(member)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("1,000원");
    points.spend(member, 1_000, "TEST:" + UUID.randomUUID(), "견본");
    members.leave(member);
    users.deleteById(member); // 포인트 기록이 있어도 회원 줄이 지워진다
    assertThat(codes.activeSession(code.getCodeId(), code.getStudentId())).isEmpty();
    assertThat(students.findById(code.getStudentId()).orElseThrow().getName()).isEqualTo("탈퇴 회원");
  }
}
