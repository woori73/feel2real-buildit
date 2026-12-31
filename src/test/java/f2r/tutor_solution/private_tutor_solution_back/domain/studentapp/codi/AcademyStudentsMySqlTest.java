package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAcademyProvisioning;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.AcademyStudents.State;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.MemberStudents;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

/** 학원 링크로 회원 학생 연결하기: 신청하고 받아야 이어지고, 다른 학원과 섞이지 않고, 연결 전 기록은 학원에 보이지 않는다. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.jwt.secret=12345678901234567890123456789012")
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class AcademyStudentsMySqlTest {
  private static final String CODI = "/api/naesintest/app/codi";
  @Autowired AcademyStudents links;
  @Autowired AcademyDay day;
  @Autowired AcademyService academyService;
  @Autowired MemberStudents members;
  @Autowired MemberCodi memberCodi;
  @Autowired UserRepository users;
  @Autowired AcademyRepository academies;
  @Autowired EasyAcademyProvisioning provisioning;
  @Autowired PointService points;
  @Autowired JdbcTemplate jdbc;
  @Autowired MockMvc mvc;
  AuthenticatedPrincipal owner;
  AuthenticatedPrincipal otherOwner;
  AuthenticatedPrincipal member;
  Long business;
  Long otherBusiness;

  @BeforeEach
  void academiesAndMember() {
    otherOwner = owner();
    otherBusiness = day.businesses(otherOwner, false).getFirst().businessId();
    member = principal(user(Role.STUDENT));
    owner = owner();
    business = day.businesses(owner, false).getFirst().businessId();
  }

  @AfterEach
  void signOut() {
    SecurityContextHolder.clearContext();
  }

  User user(Role role) {
    String id = "su" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    return users.saveAndFlush(User.builder().loginId(id).password("x").name("견본" + id.substring(2, 8)).nickname(id).role(role).build());
  }

  static AuthenticatedPrincipal principal(User u) {
    return as(new AuthenticatedPrincipal(u.getUserId(), u.getLoginId(), u.getRole().name(), null));
  }

  static AuthenticatedPrincipal as(AuthenticatedPrincipal p) {
    SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(p, null, List.of(new SimpleGrantedAuthority("ROLE_" + p.role()))));
    return p;
  }

  AuthenticatedPrincipal owner() {
    User u = user(Role.TUTOR);
    academies.saveAndFlush(Academy.builder().tutor(u).slug(u.getLoginId()).name("견본" + u.getLoginId()).intro("test").logoStorageKey("test")
        .status(AcademyStatus.PUBLISHED).visible(true).build());
    provisioning.ensureForOwner(u.getUserId());
    return principal(u);
  }

  static RequestPostProcessor login(AuthenticatedPrincipal p) {
    return authentication(new UsernamePasswordAuthenticationToken(p, null, List.of(new SimpleGrantedAuthority("ROLE_" + p.role()))));
  }

  String code(AuthenticatedPrincipal who, Long businessId) {
    return links.path(as(who), businessId).substring(3);
  }

  /** 학생이 신청하고 원장이 받는다. */
  Long join() {
    links.request(code(owner, business), member.userId(), "견본중", 8);
    Long id = links.list(as(owner), business).getFirst().linkId();
    links.accept(owner, business, id);
    return id;
  }

  /** 회원으로 받은 학생 앱 쿠키로 부른다. */
  RequestPostProcessor app(jakarta.servlet.http.Cookie[] cookies) {
    return request -> {
      request.setCookies(cookies);
      return request;
    };
  }

  @Test
  void 신청만으로는_이어지지_않고_원장이_받아야_명단에_들어간다() {
    // given
    String code = code(owner, business);
    assertThat(code(owner, business)).isEqualTo(code);
    assertThat(links.offer(code, null).state()).isEqualTo(State.OPEN);
    // when
    var seat = links.request(code, member.userId(), "견본중", 8);
    links.request(code, member.userId(), "견본중", 8); // 두 번 눌러도 신청은 하나
    // then
    assertThat(seat.getBusinessId()).isEqualTo(members.businessId());
    assertThat(links.offer(code, member.userId()).state()).isEqualTo(State.WAITING);
    assertThat(links.waiting(as(owner))).isEqualTo(1);
    assertThat(day.attendance(owner, business)).isEmpty();
    // when
    Long id = links.list(owner, business).getFirst().linkId();
    links.accept(owner, business, id);
    links.accept(owner, business, id);
    // then
    assertThat(links.waiting(owner)).isZero();
    assertThat(day.attendance(owner, business)).hasSize(1);
    assertThat(links.offer(code, member.userId()).state()).isEqualTo(State.CONNECTED);
    var connected = members.connected(member.userId()).orElseThrow();
    assertThat(connected.businessId()).isEqualTo(business);
    assertThat(connected.studentId()).isNotEqualTo(members.studentOf(member.userId()));
    assertThat(members.start(member.userId(), null, 0).getStudentId()).isEqualTo(connected.studentId());
  }

  @Test
  void 다른_학원은_신청도_학생도_보거나_받거나_끊지_못한다() {
    // given
    links.request(code(owner, business), member.userId(), "견본중", 8);
    Long id = links.list(as(owner), business).getFirst().linkId();
    as(otherOwner);
    // when / then
    assertThat(links.list(otherOwner, otherBusiness)).isEmpty();
    assertThat(links.waiting(otherOwner)).isZero();
    assertThatThrownBy(() -> links.list(otherOwner, business)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> links.path(otherOwner, business)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> links.accept(otherOwner, business, id)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> links.accept(otherOwner, otherBusiness, id)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> links.end(otherOwner, otherBusiness, id)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void 명단에_이름과_학년이_같은_학생이_한_명이면_그_학생과_잇는다() {
    // given
    String name = users.findById(member.userId()).orElseThrow().getName();
    Long listed = day.add(as(owner), business, new AcademyDay.NewStudent(name, "견본중", 8, 200_000L));
    links.request(code(owner, business), member.userId(), "견본중", 8);
    var row = links.list(owner, business).getFirst();
    // when
    links.accept(owner, business, row.linkId());
    // then
    assertThat(row.match()).isTrue();
    assertThat(members.connected(member.userId()).orElseThrow().studentId()).isEqualTo(listed);
    assertThat(day.attendance(owner, business)).hasSize(1);
  }

  @Test
  void 한_번에_한_학원만_연결하고_신청은_새_학원으로_바꿀_수_있다() {
    // given: 다른 학원에 먼저 신청했다가 바꾼다
    String other = code(otherOwner, otherBusiness);
    links.request(other, member.userId(), "견본중", 8);
    // when
    join();
    // then
    assertThat(links.list(as(otherOwner), otherBusiness)).isEmpty();
    assertThat(links.offer(other, member.userId()).state()).isEqualTo(State.ELSEWHERE);
    assertThatThrownBy(() -> links.request(other, member.userId(), "견본중", 8)).isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
  }

  @Test
  void 연결해도_하루_열_번과_포인트는_회원_그대로이고_교습소_학생은_세지_않는다() {
    // given
    long before = members.start(member.userId(), "견본중", 8).getStudentId();
    memberCodi.charge(before, MemberCodi.Kind.TALK);
    // when
    join();
    long after = members.connected(member.userId()).orElseThrow().studentId();
    // then: 연결 전에 쓴 횟수가 이어진다
    assertThat(memberCodi.covers(after)).isTrue();
    assertThat(memberCodi.status(after).freeLeft()).isEqualTo(9);
    assertThat(memberCodi.moved(before)).isTrue();
    assertThat(memberCodi.moved(after)).isFalse();
    // when / then: 회원 값을 받지 않는 학원(교습소)에 연결하면 재원생으로 본다
    memberCodi.setFreeAcademies(java.util.Set.of(business));
    try {
      assertThat(memberCodi.covers(after)).isFalse();
    } finally {
      memberCodi.setFreeAcademies(java.util.Set.of(1L));
    }
  }

  @Test
  void 우리_학원_원장이_추천한_학생이_연결되면_추천_포인트를_거둔다() {
    // given
    points.rewardInvite(owner.userId(), member.userId());
    int got = points.balance(owner.userId());
    // when
    join();
    // then
    assertThat(got).isEqualTo(1_500);
    assertThat(points.balance(owner.userId())).isZero();
  }

  @Test
  void 앱은_받은_뒤_학원_자리로_옮겨_타고_연결_전_대화는_학원_자리에_없다() throws Exception {
    // given: 학생이 링크에서 신청하고 앱을 쓴다
    String code = code(owner, business);
    mvc.perform(post("/j/" + code).with(login(member)).param("school", "견본중").param("grade", "8")).andExpect(status().isOk()); // 확인 칸을 비움
    assertThat(links.offer(code, member.userId()).state()).isEqualTo(State.OPEN);
    var cookies = mvc.perform(post("/j/" + code).with(login(member)).param("school", "견본중").param("grade", "8").param("ok", "true"))
        .andExpect(redirectedUrlPattern("/j/" + code + "*")).andReturn().getResponse().getCookies();
    mvc.perform(post(CODI + "/consent").with(app(cookies)).contentType("application/json").content("{\"age14Plus\":true,\"guardianConfirmed\":false}")).andExpect(status().isOk());
    String key = com.jayway.jsonpath.JsonPath.read(mvc.perform(get(CODI + "/home").with(app(cookies))).andExpect(jsonPath("$.moved").value(false))
        .andReturn().getResponse().getContentAsString(), "$.noteKey");
    // when: 원장이 받고, 학생이 앱을 다시 연다
    links.accept(as(owner), business, links.list(owner, business).getFirst().linkId());
    SecurityContextHolder.clearContext();
    mvc.perform(get(CODI + "/home").with(app(cookies))).andExpect(jsonPath("$.moved").value(true));
    var moved = mvc.perform(post(CODI + "/academy").with(app(cookies))).andExpect(status().isOk()).andReturn().getResponse().getCookies();
    // then: 학원 화면이고, 횟수와 오답노트 열쇠는 이어지고, 대화는 새로 시작한다
    mvc.perform(post(CODI + "/consent").with(app(moved)).contentType("application/json").content("{\"age14Plus\":true,\"guardianConfirmed\":false}")).andExpect(status().isOk());
    mvc.perform(get(CODI + "/home").with(app(moved))).andExpect(status().isOk()).andExpect(jsonPath("$.moved").value(false))
        .andExpect(jsonPath("$.connected").isNotEmpty()).andExpect(jsonPath("$.member.freeLeft").value(10)).andExpect(jsonPath("$.noteKey").value(key));
    mvc.perform(get(CODI + "/messages").with(app(moved))).andExpect(status().isOk());
    // when: 학생이 스스로 끊는다
    var back = mvc.perform(delete(CODI + "/academy").with(app(moved))).andExpect(status().isOk()).andReturn().getResponse().getCookies();
    // then: 학원 자리 로그인은 끝나고 회원 자리로 돌아온다
    mvc.perform(get(CODI + "/home").with(app(moved))).andExpect(status().isUnauthorized());
    mvc.perform(get(CODI + "/home").with(app(back))).andExpect(status().isOk()).andExpect(jsonPath("$.connected").isEmpty());
    assertThat(links.list(as(owner), business)).isEmpty();
  }

  @Test
  void 원장이_끊으면_회원으로_돌아가고_다시_신청하면_같은_학생과_이어진다() {
    // given
    Long id = join();
    Long seat = members.connected(member.userId()).orElseThrow().studentId();
    // when
    links.end(as(owner), business, id);
    // then
    assertThat(members.connected(member.userId())).isEmpty();
    assertThat(members.start(member.userId(), "견본중", 8).getBusinessId()).isEqualTo(members.businessId());
    assertThat(day.attendance(owner, business)).hasSize(1); // 학원 기록은 남는다
    // when / then
    join();
    assertThat(members.connected(member.userId()).orElseThrow().studentId()).isEqualTo(seat);
  }

  @Test
  void 이름_한_칸으로_학원을_등록하고_고치면_사업체_이름도_바뀐다() throws Exception {
    // given
    var fresh = principal(user(Role.TUTOR));
    assertThat(academyService.ownName(fresh.userId())).isNull();
    assertThat(links.waiting(fresh)).isZero(); // 학원이 없어도 앱 첫 화면은 열린다
    mvc.perform(get("/teacher").with(login(fresh))).andExpect(status().isOk());
    // when
    academyService.nameOwn(fresh.userId(), " 견본학원 ");
    academyService.nameOwn(fresh.userId(), "견본새학원");
    // then
    assertThat(academyService.ownName(fresh.userId())).isEqualTo("견본새학원");
    assertThat(day.businesses(as(fresh), false)).hasSize(1).first().matches(b -> "견본새학원".equals(b.name()));
    assertThatThrownBy(() -> academyService.nameOwn(fresh.userId(), " ")).isInstanceOf(ResponseStatusException.class);
  }
}
