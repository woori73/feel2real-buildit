package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class CodiVaultCipherTest {
  static final String TEST_KEY = Base64.getEncoder().encodeToString(new byte[32]);

  @Test
  @DisplayName("given 서버 키 when 봉인 후 같은 AAD로 열면 then 원래 값이 나오고 암호문엔 평문이 없다")
  void sealAndOpen() {
    // given
    CodiVaultCipher cipher = new CodiVaultCipher(TEST_KEY);
    byte[] plain = "fake-password-123".getBytes(StandardCharsets.UTF_8);
    // when
    String sealed = cipher.seal(plain, "codi-vault:v1:7:PASSWORD:a");
    // then
    assertThat(sealed).doesNotContain("fake-password");
    assertThat(new String(Base64.getDecoder().decode(sealed), StandardCharsets.ISO_8859_1)).doesNotContain("fake-password");
    assertThat(cipher.open(sealed, "codi-vault:v1:7:PASSWORD:a")).isEqualTo(plain);
  }

  @Test
  @DisplayName("given 다른 학원 AAD when 암호문을 옮겨 열면 then 열리지 않는다")
  void otherAcademyCannotOpen() {
    // given
    CodiVaultCipher cipher = new CodiVaultCipher(TEST_KEY);
    String sealed = cipher.seal("x".getBytes(StandardCharsets.UTF_8), "codi-vault:v1:7:CARD:a");
    // when / then
    assertThatThrownBy(() -> cipher.open(sealed, "codi-vault:v1:8:CARD:a"))
        .isInstanceOf(IllegalStateException.class).hasMessage("VAULT_OBJECT_TAMPERED");
  }

  @Test
  @DisplayName("given 키 없음 when 부팅하면 then 준비 안 됨이고 봉인은 503으로 막힌다")
  void missingKey() {
    // given
    CodiVaultCipher cipher = new CodiVaultCipher("");
    // when / then
    assertThat(cipher.ready()).isFalse();
    assertThatThrownBy(() -> cipher.seal(new byte[] {1}, "a")).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  @DisplayName("given 길이가 틀린 키 when 부팅하면 then 거부한다")
  void wrongKeyLength() {
    // given
    String shortKey = Base64.getEncoder().encodeToString(new byte[16]);
    // when / then
    assertThatThrownBy(() -> new CodiVaultCipher(shortKey)).isInstanceOf(IllegalStateException.class);
  }
}
