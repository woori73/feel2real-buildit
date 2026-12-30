package f2r.tutor_solution.private_tutor_solution_back.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.health.autoconfigure.contributor.HealthContributorAutoConfiguration;
import org.springframework.boot.mail.autoconfigure.MailHealthContributorAutoConfiguration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/** 상태 점검이 메일 서버 사정에 흔들리지 않는지 본다. */
class HealthCheckMailTest {

  private final ApplicationContextRunner runner = new ApplicationContextRunner()
      .withConfiguration(AutoConfigurations.of(
          HealthContributorAutoConfiguration.class, MailHealthContributorAutoConfiguration.class))
      .withBean(JavaMailSenderImpl.class);

  @Test
  @DisplayName("앱 설정으로 띄우면 상태 점검에 메일 서버 접속이 들어가지 않는다")
  void givenAppSettings_whenStarted_thenHealthDoesNotAskMailServer() throws Exception {
    // given
    Object enabled = new YamlPropertySourceLoader()
        .load("app", new ClassPathResource("application.yaml")).stream()
        .map(source -> source.getProperty("management.health.mail.enabled"))
        .filter(java.util.Objects::nonNull).findFirst().orElse("true");

    // when
    runner.withPropertyValues("management.health.mail.enabled=" + enabled)
        // then
        .run(context -> assertThat(context.getBeansOfType(HealthIndicator.class))
            .doesNotContainKey("mailHealthContributor"));
  }

  @Test
  @DisplayName("그 설정이 없으면 메일 점검이 들어간다(이 시험이 실제로 걸러 내는지 확인)")
  void givenNoSetting_whenStarted_thenMailIsChecked() {
    // given / when
    runner.run(context ->
        // then
        assertThat(context.getBeansOfType(HealthIndicator.class)).containsKey("mailHealthContributor"));
  }
}
