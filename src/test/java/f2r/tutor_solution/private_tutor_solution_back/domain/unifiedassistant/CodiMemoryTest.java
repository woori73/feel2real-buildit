package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

class CodiMemoryTest {
  @Test
  void givenResidentNumber_whenPreparingMemory_thenNoDigitsRemainRegardlessOfCategory() {
    assertThat(CodiMemory.clean("시험 ９９０１０１ - １２３４５６７")).isEqualTo("시험 [개인번호 가림]");
  }

  @Test
  void givenAmbiguousMemory_whenEitherCategoryIsDisabled_thenCannotRetainAsOtherCategory() {
    assertThat(CodiMemory.tags("민수는 왼손잡이야", "알겠습니다"))
        .contains(CodiMemory.Category.OWNER, CodiMemory.Category.STUDENT);
  }

  @Test
  void givenMixedSensitiveInput_whenCategorized_thenContactAndAccountAreBothIdentified() {
    assertThat(CodiMemory.tags("어머님 연락처 010-0000-0046, 계좌도 기억해", ""))
        .contains(CodiMemory.Category.CONTACT, CodiMemory.Category.ACCOUNT);
  }

  @Test
  void givenEncryptedContact_whenASeparateOwnerAttemptsToRead_thenAuthenticationFails() {
    var vault = new CodiMemoryVault(Base64.getEncoder().encodeToString(new byte[32]));
    byte[] ciphertext = vault.seal("one:request:CONTACT", "가명 연락처");
    assertThat(vault.open("one:request:CONTACT", ciphertext)).isEqualTo("가명 연락처");
    assertThatThrownBy(() -> vault.open("another:request:CONTACT", ciphertext))
        .isInstanceOf(IllegalStateException.class);
  }
}
