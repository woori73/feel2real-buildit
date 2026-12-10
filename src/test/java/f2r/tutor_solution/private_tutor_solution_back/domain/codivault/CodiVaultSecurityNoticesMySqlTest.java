package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultService.Owner;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.dto.CreateTutorRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AccountMailService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.UserService;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(properties = {
    "spring.flyway.locations=classpath:db/migration",
    "spring.datasource.url=${CODI_VAULT_TEST_JDBC_URL}",
    "spring.datasource.username=${CODI_VAULT_TEST_USER}",
    "spring.datasource.password=${CODI_VAULT_TEST_PASSWORD}"
})
@EnabledIfEnvironmentVariable(named = "CODI_VAULT_TEST_JDBC_URL", matches = ".+")
class CodiVaultSecurityNoticesMySqlTest {
  @org.springframework.test.context.DynamicPropertySource
  static void properties(org.springframework.test.context.DynamicPropertyRegistry registry) {
    registry.add("codi.vault.key-base64", () -> CodiVaultCipherTest.TEST_KEY);
  }

  @Autowired UserService users;
  @Autowired AcademyRepository academies;
  @Autowired CodiVaultService vault;
  @Autowired CodiVaultSecurityNotices notices;
  @Autowired JdbcTemplate jdbc;
  @MockitoBean AccountMailService mail;

  @Test
  @DisplayName("given 같은 학원과 사이트 when 저장·차단·삭제 then 같은 날 알림 한 건과 모든 기록")
  void groupsSiteEventsAndBlocksUnknownDevice() {
    // given
    String login = "vault" + UUID.randomUUID().toString().substring(0, 8);
    String email = login + "@example.test";
    var user = users.createTutor(new CreateTutorRequest(login, "sample-Test-123", "시험원장",
        login, email, null, "금고 시험 학원"));
    long academy = academies.findByTutor_UserId(user.userId()).orElseThrow().getAcademyId();
    var owner = new Owner(academy, user.userId());
    vault.updateSwitches(owner, true, false, false);
    var item = vault.savePassword(owner, "시험 홈택스", "sample-login", "synthetic-password", "HOMETAX");
    // when
    assertThatThrownBy(() -> vault.workerSecret("cv_unregistered", item.id(), "HOMETAX_VIEW", null))
        .isInstanceOf(AccessDeniedException.class);
    vault.delete(owner, item.id());
    notices.sendNext();
    notices.sendNext();
    // then
    assertThat(jdbc.queryForObject("""
        SELECT event_count FROM codi_vault_daily_notices WHERE academy_id=? AND site='HOMETAX'
        """, Long.class, academy)).isEqualTo(3);
    assertThat(jdbc.queryForObject("""
        SELECT blocked_count FROM codi_vault_daily_notices WHERE academy_id=? AND site='HOMETAX'
        """, Long.class, academy)).isOne();
    assertThat(vault.events(owner)).extracting(CodiVaultService.EventView::action)
        .contains("SAVE", "DEVICE_DENIED", "DELETE").doesNotContain("USE");
    verify(mail).sendNotice(eq(email), anyString(), org.mockito.ArgumentMatchers.argThat(
        body -> body.contains("대상: 홈택스") && !body.contains("synthetic-password")));
  }
}
