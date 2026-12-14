package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.CodiVaultRules.FileIn;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CodiVaultRulesTest {

  @Test
  @DisplayName("given 주민번호 꼴 문자열 when 검사하면 then 저장을 거부한다(가짜 번호)")
  void residentNumberRejected() {
    // given
    String fake = "900101-1234567";
    // when / then
    assertThatThrownBy(() -> CodiVaultRules.rejectResidentNumber("홈택스", fake))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("주민등록번호");
    assertThatThrownBy(() -> CodiVaultRules.rejectResidentNumber("9001011234567")).isInstanceOf(IllegalArgumentException.class);
    assertThatCode(() -> CodiVaultRules.rejectResidentNumber("4111111111111111", "fake-pass")).doesNotThrowAnyException();
  }

  @Test
  @DisplayName("given 테스트 카드번호 when 검사하면 then Luhn이 맞으면 숫자만 남기고 틀리면 거부한다")
  void cardNumber() {
    // given / when / then
    assertThat(CodiVaultRules.cardDigits("4111 1111-1111 1111")).isEqualTo("4111111111111111");
    assertThatThrownBy(() -> CodiVaultRules.cardDigits("4111111111111112")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CodiVaultRules.cardDigits("abcd")).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("given MM/YY when 읽으면 then 그 달 마지막 날이 만료일이다")
  void cardExpiry() {
    // given / when
    LocalDate d = CodiVaultRules.cardExpiry("02/28");
    // then
    assertThat(d).isEqualTo(LocalDate.of(2028, 2, 29));
    assertThatThrownBy(() -> CodiVaultRules.cardExpiry("13/28")).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("given 아이디 when 가리면 then 앞 두 글자만 보인다")
  void maskLogin() {
    // given / when / then
    assertThat(CodiVaultRules.maskLogin("demo-user")).isEqualTo("de***");
    assertThat(CodiVaultRules.maskLogin("a")).isEqualTo("a***");
  }

  @Test
  @DisplayName("given 경로가 섞인 파일 이름 when 정리하면 then 이름만 안전한 글자로 남는다")
  void safeFileName() {
    // given / when / then
    assertThat(CodiVaultRules.safeFileName("C:\\NPKI\\yessign\\signCert.der")).isEqualTo("signCert.der");
    assertThat(CodiVaultRules.safeFileName("../../인증서.pfx")).isEqualTo("___.pfx");
    assertThat(CodiVaultRules.safeFileName("..")).isEqualTo("file");
  }

  @Test
  @DisplayName("given 인증서로 못 읽는 파일 when 만료일을 구하면 then 입력한 날짜를 쓰고 없으면 묻는다")
  void certificateExpiryFallback() {
    // given
    List<FileIn> files = List.of(new FileIn("signPri.key", new byte[] {1, 2, 3}));
    // when / then
    assertThat(CodiVaultRules.certificateExpiry(files, LocalDate.of(2027, 3, 31))).isEqualTo(LocalDate.of(2027, 3, 31));
    assertThatThrownBy(() -> CodiVaultRules.certificateExpiry(files, null)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("given 파일이 없거나 너무 많거나 크면 when 검사하면 then 거부한다")
  void checkFiles() {
    // given
    FileIn small = new FileIn("a.der", new byte[] {1});
    // when / then
    assertThatThrownBy(() -> CodiVaultRules.checkFiles(List.of())).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CodiVaultRules.checkFiles(List.of(small, small, small, small, small)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CodiVaultRules.checkFiles(List.of(new FileIn("big", new byte[CodiVaultRules.MAX_FILE_BYTES + 1]))))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatCode(() -> CodiVaultRules.checkFiles(List.of(small))).doesNotThrowAnyException();
  }
}
