package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PhoneSafetyTest {
  static PhoneScreen.Node button(String label) {
    return new PhoneScreen.Node(1, "Button", label, "", "", 0, 0, 10, 10, true, false, false, false);
  }

  @Test
  void givenPaidAppPriceButtons_whenChecking_thenNeedsPerson() {
    // given / when / then: 유료 앱 가격 단추는 누르기 전에 멈춘다
    assertThat(PhoneSafety.finalAction(button("₩3,300"))).isTrue();
    assertThat(PhoneSafety.finalAction(button("$ 4.99"))).isTrue();
    assertThat(PhoneSafety.finalAction(button("1,100원"))).isTrue();
  }

  @Test
  void givenAccountPicker_whenChecking_thenNeedsPerson() {
    // given / when / then
    assertThat(PhoneSafety.finalAction(button("계정 선택"))).isTrue();
    assertThat(PhoneSafety.finalAction(button("Choose an account"))).isTrue();
  }

  @Test
  void givenFreeInstallButton_whenChecking_thenHelperMayTap() {
    // given / when / then: 무료 「설치」·「열기」와 원장 같은 낱말은 막지 않는다
    assertThat(PhoneSafety.finalAction(button("설치"))).isFalse();
    assertThat(PhoneSafety.finalAction(button("Install"))).isFalse();
    assertThat(PhoneSafety.finalAction(button("열기"))).isFalse();
    assertThat(PhoneSafety.finalAction(button("원장님 메모"))).isFalse();
  }
}
