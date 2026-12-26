package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAcademyProvisioning;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi.AcademyStaff.Right;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.server.ResponseStatusException;

/** 선생님 초대와 권한: 출결·수납은 원장이 켠 것만, 장부는 언제나 원장만, 다른 학원과 섞이지 않기. */
@SpringBootTest
@TestPropertySource(properties = "app.jwt.secret=12345678901234567890123456789012")
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class AcademyStaffMySqlTest {
  @Autowired AcademyStaff staff;
  @Autowired AcademyDay day;
  @Autowired EasyTutorAccessService access;
  @Autowired UserRepository users;
  @Autowired AcademyRepository academies;
  @Autowired EasyAcademyProvisioning provisioning;
  @Autowired TeacherAppPushTargetRepository phones;
  @Autowired PointService points;
  AuthenticatedPrincipal owner;
  AuthenticatedPrincipal otherOwner;
  AuthenticatedPrincipal teacher;
  Long business;
  Long otherBusiness;
  Long student;

  @BeforeEach
  void academiesAndTeacher() {
    otherOwner = owner();
    otherBusiness = day.businesses(otherOwner, false).getFirst().businessId();
    owner = owner();
    business = day.businesses(owner, false).getFirst().businessId();
    student = day.add(owner, business, new AcademyDay.NewStudent("견본일", "견본중", 8, 200_000L));
    teacher = principal(user(Role.TUTOR));
  }

  @AfterEach
  void signOut() {
    SecurityContextHolder.clearContext();
  }

  User user(Role role) {
    String id = "st" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    return users.saveAndFlush(User.builder().loginId(id).password("x").name("견본").nickname(id).role(role).build());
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

  /** 원장이 초대하고 선생님이 받는다. */
  Long join(AuthenticatedPrincipal who) {
    var invite = staff.invite(as(owner), business, "김견본");
    assertThat(staff.accept(invite.path().substring(3), who.userId())).isPresent();
    return invite.staffId();
  }

  @Test
  void 초대를_받으면_학생과_이야기만_되고_출결_수납_장부는_막힌다() {
    // given / when
    join(teacher);
    as(teacher);
    // then
    assertThat(staff.places(teacher, Right.TALK)).containsExactly(new AcademyStaff.Place(business, staff.places(teacher, Right.TALK).getFirst().name(), false));
    assertThat(staff.menu(teacher)).isEqualTo(new AcademyStaff.Menu(false, false, false));
    assertThat(day.businesses(teacher, false)).isEmpty();
    assertThatThrownBy(() -> day.attendance(teacher, business)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> day.mark(teacher, business, student, "CHECK_IN")).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> day.tuition(teacher, business, null)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> access.requireAllowedBusiness(teacher, business)).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void 원장이_출결만_켜면_출결만_되고_학생_등록과_수납과_장부는_여전히_막힌다() {
    // given
    Long id = join(teacher);
    // when
    staff.allow(as(owner), business, id, true, false);
    as(teacher);
    day.mark(teacher, business, student, "CHECK_IN");
    // then
    assertThat(day.attendance(teacher, business).getFirst().marks()).hasSize(1);
    assertThatThrownBy(() -> day.paid(teacher, business, student, null)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> day.fee(teacher, business, student, 1L)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> day.add(teacher, business, new AcademyDay.NewStudent("견본이", "", 8, null))).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> day.leave(teacher, business, student)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> access.requireAllowedBusiness(teacher, business)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> staff.allow(teacher, business, id, true, true)).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void 수납을_켠_선생님은_냈어요를_누를_수_있지만_수강료_금액은_못_바꾼다() {
    // given
    Long id = join(teacher);
    staff.allow(as(owner), business, id, false, true);
    as(teacher);
    // when
    day.paid(teacher, business, student, "2026-12");
    // then
    assertThat(day.tuition(teacher, business, "2026-12").getFirst().state()).isEqualTo("PAID");
    assertThatThrownBy(() -> day.fee(teacher, business, student, 1L)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> day.attendance(teacher, business)).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void 다른_학원은_우리_선생님을_보거나_고칠_수_없고_선생님도_다른_학원을_못_본다() {
    // given
    Long id = join(teacher);
    staff.allow(as(owner), business, id, true, true);
    // when
    as(otherOwner);
    // then
    assertThat(staff.list(otherOwner, otherBusiness)).isEmpty();
    assertThatThrownBy(() -> staff.list(otherOwner, business)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> staff.end(otherOwner, otherBusiness, id)).isInstanceOf(ResponseStatusException.class);
    as(teacher);
    assertThatThrownBy(() -> day.attendance(teacher, otherBusiness)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> day.tuition(teacher, otherBusiness, null)).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void 끊으면_바로_막히고_알림도_가지_않는다() {
    // given
    Long id = join(teacher);
    staff.allow(as(owner), business, id, true, true);
    phones.saveAndFlush(new TeacherAppPushTarget(teacher.userId(), business, "https://fcm.googleapis.com/x", "a".repeat(64), LocalDateTime.now()));
    // when
    staff.end(as(owner), business, id);
    as(teacher);
    // then
    assertThatThrownBy(() -> day.attendance(teacher, business)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> staff.require(teacher, business, Right.TALK)).isInstanceOf(AccessDeniedException.class);
    assertThat(phones.findByBusinessId(business)).isEmpty();
    assertThat(staff.list(as(owner), business)).isEmpty();
  }

  @Test
  void 링크는_한_사람만_쓰고_새로_만들면_앞_링크는_열리지_않는다() {
    // given
    var first = staff.invite(as(owner), business, "김견본");
    var second = staff.again(owner, business, first.staffId());
    User late = user(Role.TUTOR);
    // when / then
    assertThat(staff.accept(first.path().substring(3), teacher.userId())).isEmpty();
    assertThat(staff.accept(second.path().substring(3), teacher.userId())).isPresent();
    assertThat(staff.accept(second.path().substring(3), teacher.userId())).isPresent();
    assertThat(staff.accept(second.path().substring(3), late.getUserId())).isEmpty();
    assertThat(staff.offer(second.path().substring(3), late.getUserId()).state()).isEqualTo(AcademyStaff.State.GONE);
    assertThat(staff.offer(second.path().substring(3), teacher.userId()).state()).isEqualTo(AcademyStaff.State.MINE);
  }

  @Test
  void 학생_계정으로_받으면_선생님_계정이_되고_원장은_자기_초대를_받을_수_없다() {
    // given
    User member = user(Role.STUDENT);
    var invite = staff.invite(as(owner), business, "김견본");
    // when / then
    assertThatThrownBy(() -> staff.accept(invite.path().substring(3), owner.userId())).hasMessageContaining("원장 계정");
    assertThat(staff.accept(invite.path().substring(3), member.getUserId())).isPresent();
    assertThat(users.findById(member.getUserId()).orElseThrow().getRole()).isEqualTo(Role.TUTOR);
  }

  @Test
  void 자기_학원이_있는_원장이_다른_학원_선생님이_되어도_자기_학원은_그대로_쓴다() {
    // given
    Long id = join(otherOwner);
    staff.allow(as(owner), business, id, true, false);
    // when
    as(otherOwner);
    // then
    assertThat(staff.menu(otherOwner).owner()).isTrue();
    assertThat(day.businesses(otherOwner, false)).extracting(AcademyStaff.Place::owner).containsExactly(true, false);
    assertThat(day.businesses(otherOwner, true)).extracting(AcademyStaff.Place::businessId).containsExactly(otherBusiness);
  }

  @Test
  void 원장이_추천한_사람이_우리_선생님이_되면_추천_포인트를_거두고_다른_원장의_추천은_그대로다() {
    // given
    User mine = user(Role.TUTOR);
    User theirs = user(Role.TUTOR);
    points.rewardInvite(owner.userId(), mine.getUserId());
    points.rewardInvite(otherOwner.userId(), theirs.getUserId());
    // when
    join(principal(mine));
    join(principal(theirs));
    // then
    assertThat(points.balance(owner.userId())).isZero();
    assertThat(points.balance(otherOwner.userId())).isEqualTo(1_500);
  }
}
