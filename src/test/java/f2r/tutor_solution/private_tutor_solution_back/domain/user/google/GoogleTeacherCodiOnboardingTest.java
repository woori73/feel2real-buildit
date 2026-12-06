package f2r.tutor_solution.private_tutor_solution_back.domain.user.google;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.SocialAccount;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.SocialAccountRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

@DisplayName("Google 원장 가입 — 학원 이름으로 비공개 학원·장부를 만든다(코디 온보딩)")
class GoogleTeacherCodiOnboardingTest {

  UserRepository users;
  SocialAccountRepository accounts;
  JdbcTemplate db;
  AcademyService academyService;
  GoogleEnrollment enrollment;
  final GoogleEnrollment.Identity id = new GoogleEnrollment.Identity("sub-1", "owner@example.org", "김원장");

  @BeforeEach
  @SuppressWarnings("unchecked")
  void setUp() {
    users = mock(UserRepository.class);
    accounts = mock(SocialAccountRepository.class);
    db = mock(JdbcTemplate.class);
    academyService = mock(AcademyService.class);
    when(accounts.findByProviderAndProviderUserId(any(), anyString())).thenReturn(Optional.empty());
    when(db.queryForList(anyString(), eq(Long.class), any(), any())).thenReturn(List.of());
    when(users.saveAndFlush(any(User.class))).thenAnswer(i -> i.getArgument(0));
    when(accounts.saveAndFlush(any(SocialAccount.class))).thenAnswer(i -> i.getArgument(0));
    PasswordEncoder encoder = mock(PasswordEncoder.class);
    when(encoder.encode(anyString())).thenReturn("x");
    enrollment = new GoogleEnrollment(users, accounts, db, encoder);
    ObjectProvider<AcademyService> provider = mock(ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(academyService);
    enrollment.setAcademies(provider);
  }

  @Test
  @DisplayName("given 새 원장(teacher) 가입 when finish then 입력한 학원 이름으로 코디 학원을 만든다")
  void teacherSignupRegistersCodiAcademy() {
    // given
    var form = new GoogleEnrollment.Form("teacher", null, null, " 시험 교습소 ", "영어", "강남", "010-0000-0000", "yes");

    // when
    User user = enrollment.finish(id, form, null);

    // then
    verify(academyService).registerCodiAcademy(user, "시험 교습소");
    assertThat(user.getRole().name()).isEqualTo("TUTOR");
  }

  @Test
  @DisplayName("given 학생 가입 when finish then 학원을 만들지 않는다")
  void studentSignupDoesNotCreateAcademy() {
    // given
    var form = new GoogleEnrollment.Form("student", "신구중", "2", null, null, null, null, null);

    // when
    enrollment.finish(id, form, null);

    // then
    verify(academyService, never()).registerCodiAcademy(any(), any());
  }

  @Test
  @DisplayName("given 원장 가입 when 의뢰 자료 저장 동의 없음·있음 then 없으면 400, 있으면 통과·학생은 동의 불필요")
  void teacherMustConsentToMaterialStorage() {
    // given
    var none = java.util.Map.<String, String>of();
    var agreed = java.util.Map.of("materialConsent", "true");

    // when & then
    org.assertj.core.api.Assertions.assertThatThrownBy(() -> GoogleJoinController.requireMaterialConsent("teacher", none))
        .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    GoogleJoinController.requireMaterialConsent("teacher", agreed);
    GoogleJoinController.requireMaterialConsent("student", none);
    assertThat(GoogleEnrollment.TEACHER_NOTICE_VERSION).isEqualTo("2026-12-02");
  }
}
