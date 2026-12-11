package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.StandardEnvironment;

class VaultBootKeysTest {

  @Test
  @DisplayName("given 금고의 부팅 열쇠 when 속성으로 바꾸면 then 기존 환경변수 이름으로 들어가고 GitHub 전용·파일형 열쇠는 빠진다")
  void mapsToEnvNames() {
    // given
    Map<String, String> values = Map.of("SMTP_PASSWORD", "fake-mail", "CLAUDE_CODE_OAUTH_TOKEN", "fake-claude",
        "CODI_OPENAI_API_KEY", "sk-fake", "F2R_PAYMENT_WEBHOOK_SECRET", "fake-hook");
    // when
    Map<String, Object> props = VaultBootKeys.properties(values, null, null);
    // then
    assertThat(props).containsEntry("ACCOUNT_MAIL_PASSWORD", "fake-mail").containsEntry("NEWSTART_SMTP_PASSWORD", "fake-mail")
        .containsEntry("F2R_PAYMENT_WEBHOOK_SECRET", "fake-hook")
        .doesNotContainKey("CLAUDE_CODE_OAUTH_TOKEN").doesNotContainKey("CODI_OPENAI_KEY_FILE");
  }

  @Test
  @DisplayName("given 금고에 로그인 서명 열쇠 when 속성으로 바꾸면 then Wiki 연결 서명은 서버 환경의 JWT_SECRET을 그대로 쓴다")
  void keepsWikiIdentityOnEnvJwt() {
    Map<String, Object> props = VaultBootKeys.properties(Map.of("JWT_SECRET", "fake-vault-jwt"), "fake-env-jwt", null);
    assertThat(props).containsEntry("JWT_SECRET", "fake-vault-jwt").containsEntry("app.wiki.identity-secret", "fake-env-jwt");
  }

  @Test
  @DisplayName("given Google ID·비밀이 둘 다 있음 when 속성으로 바꾸면 then 두 로그인 등록을 채우고 표시를 남긴다. 하나만 있으면 건드리지 않는다")
  void googleNeedsBoth() {
    Map<String, Object> both = VaultBootKeys.properties(
        Map.of("GOOGLE_CLIENT_ID", "fake.apps.googleusercontent.com", "GOOGLE_CLIENT_SECRET", "fake-secret"), null, null);
    Map<String, Object> one = VaultBootKeys.properties(Map.of("GOOGLE_CLIENT_ID", "fake.apps.googleusercontent.com"), null, null);
    assertThat(both).containsKey(VaultBootKeys.GOOGLE_MARK)
        .containsEntry("spring.security.oauth2.client.registration.google-student.client-secret", "fake-secret");
    assertThat(one).doesNotContainKey(VaultBootKeys.GOOGLE_MARK);
  }

  @Test
  @DisplayName("given 금고 키나 MySQL 주소가 없음 when 부팅 then 아무것도 바꾸지 않는다(지금 동작 그대로)")
  void skipsWithoutMasterKey() {
    StandardEnvironment env = new StandardEnvironment();
    new VaultBootKeys().postProcessEnvironment(env, null);
    assertThat(env.getPropertySources().contains(VaultBootKeys.SOURCE)).isFalse();
  }
}
