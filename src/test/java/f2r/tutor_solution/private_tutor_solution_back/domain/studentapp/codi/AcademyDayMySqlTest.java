package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyPaymentRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAcademyProvisioning;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTuitionService;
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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.server.ResponseStatusException;

/** 원장·강사 앱 출결·수납: 한 번 눌러 적기·취소, 두 학원 자료가 섞이지 않기. */
@SpringBootTest
@TestPropertySource(properties = "app.jwt.secret=12345678901234567890123456789012")
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
class AcademyDayMySqlTest {
  record Owner(AuthenticatedPrincipal p, Long business) {}

  @Autowired AcademyDay day;
  @Autowired UserRepository users;
  @Autowired AcademyRepository academies;
  @Autowired EasyAcademyProvisioning provisioning;
  @Autowired EasyTuitionService tuition;
  Owner a;
  Owner b;

  @BeforeEach
  void twoAcademies() {
    a = owner();
    b = owner();
  }

  @AfterEach
  void signOut() {
    SecurityContextHolder.clearContext();
  }

  Owner owner() {
    String id = "ad" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
    User tutor = users.saveAndFlush(User.builder().loginId(id).password("x").name("견본 원장").nickname(id).role(Role.TUTOR).build());
    academies.saveAndFlush(Academy.builder().tutor(tutor).slug(id).name("견본" + id).intro("test").logoStorageKey("test")
        .status(AcademyStatus.PUBLISHED).visible(true).build());
    provisioning.ensureForOwner(tutor.getUserId());
    var p = new AuthenticatedPrincipal(tutor.getUserId(), id, "TUTOR", null);
    signIn(p);
    return new Owner(p, day.businesses(p, false).getFirst().businessId());
  }

  static void signIn(AuthenticatedPrincipal p) {
    SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(p, null, List.of(new SimpleGrantedAuthority("ROLE_" + p.role()))));
  }

  Long add(Owner o, String name, Long fee) {
    signIn(o.p());
    return day.add(o.p(), o.business(), new AcademyDay.NewStudent(name, "견본중", 8, fee));
  }

  @Test
  void 등원을_두_번_눌러도_하나만_남고_취소하면_지워진다() {
    // given
    Long id = add(a, "견본일", 200_000L);
    // when
    day.mark(a.p(), a.business(), id, "CHECK_IN");
    day.mark(a.p(), a.business(), id, "CHECK_IN");
    // then
    var marks = day.attendance(a.p(), a.business()).getFirst().marks();
    assertThat(marks).singleElement().satisfies(m -> assertThat(m.label()).isEqualTo("등원"));
    // when
    day.unmark(a.p(), a.business(), marks.getFirst().eventId());
    // then
    assertThat(day.attendance(a.p(), a.business()).getFirst().marks()).isEmpty();
  }

  @Test
  void 요일을_모르는_학생은_다른_학생이_먼저_등원해도_오늘_목록에_남는다() {
    // given
    Long first = add(a, "견본일", null);
    Long second = add(a, "견본이", null);
    // when
    day.mark(a.p(), a.business(), first, "CHECK_IN");
    // then
    assertThat(day.attendance(a.p(), a.business())).filteredOn(r -> r.studentId().equals(second)).singleElement()
        .satisfies(r -> assertThat(r.today()).isTrue());
  }

  @Test
  void 다른_학원의_학생은_보이지도_고쳐지지도_않는다() {
    // given
    Long mine = add(a, "견본일", 200_000L);
    Long others = add(b, "견본이", 300_000L);
    day.mark(b.p(), b.business(), others, "CHECK_IN");
    Long othersEvent = day.attendance(b.p(), b.business()).getFirst().marks().getFirst().eventId();
    // when
    signIn(a.p());
    // then
    assertThat(day.attendance(a.p(), a.business())).extracting(AcademyDay.AttendanceRow::studentId).containsExactly(mine);
    assertThat(day.tuition(a.p(), a.business(), null)).extracting(AcademyDay.TuitionRow::studentId).containsExactly(mine);
    assertThatThrownBy(() -> day.attendance(a.p(), b.business())).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> day.mark(a.p(), a.business(), others, "CHECK_IN")).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> day.paid(a.p(), a.business(), others, null)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> day.edit(a.p(), a.business(), others, new AcademyDay.NewStudent("바꿈", "", 8, null))).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> day.leave(a.p(), a.business(), others)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> day.unmark(a.p(), a.business(), othersEvent)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void 냈어요를_누르면_수강료_전액으로_적히고_취소하면_안_낸_것으로_돌아간다() {
    // given
    Long id = add(a, "견본일", 200_000L);
    // when
    day.paid(a.p(), a.business(), id, "2026-12");
    day.paid(a.p(), a.business(), id, "2026-12");
    // then
    assertThat(day.tuition(a.p(), a.business(), "2026-12")).singleElement().satisfies(r -> {
      assertThat(r.state()).isEqualTo("PAID");
      assertThat(r.paid()).isEqualTo(200_000L);
      assertThat(r.canUndo()).isTrue();
    });
    assertThat(day.tuition(a.p(), a.business(), "2026-11").getFirst().state()).isEqualTo("UNPAID");
    // when
    day.unpaid(a.p(), a.business(), id, "2026-12");
    // then
    assertThat(day.tuition(a.p(), a.business(), "2026-12").getFirst().state()).isEqualTo("UNPAID");
  }

  @Test
  void 일부_낸_수납은_나머지를_받아도_취소로_앞서_받은_돈을_지우지_않는다() {
    // given
    Long id = add(a, "견본일", 200_000L);
    tuition.create(new EasyPaymentRequest(id, a.business(), "2026-12", 200_000L, 50_000L, null, "계좌", null));
    // when
    day.paid(a.p(), a.business(), id, "2026-12");
    // then
    var row = day.tuition(a.p(), a.business(), "2026-12").getFirst();
    assertThat(row.state()).isEqualTo("PAID");
    assertThat(row.canUndo()).isFalse();
    assertThatThrownBy(() -> day.unpaid(a.p(), a.business(), id, "2026-12")).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void 수강료를_안_적었으면_냈어요를_누를_수_없고_적으면_된다() {
    // given
    Long id = add(a, "견본일", null);
    assertThatThrownBy(() -> day.paid(a.p(), a.business(), id, null)).hasMessageContaining("수강료를 먼저");
    // when
    day.fee(a.p(), a.business(), id, 150_000L);
    day.paid(a.p(), a.business(), id, null);
    // then
    assertThat(day.tuition(a.p(), a.business(), null).getFirst().paid()).isEqualTo(150_000L);
  }

  @Test
  void 그만둔_학생은_목록에서_빠지고_같은_이름과_학년은_두_번_등록되지_않는다() {
    // given
    Long id = add(a, "견본일", null);
    assertThatThrownBy(() -> add(a, "견본일", null)).hasMessageContaining("이미 있어요");
    // when
    day.leave(a.p(), a.business(), id);
    // then
    assertThat(day.attendance(a.p(), a.business())).isEmpty();
  }
}
