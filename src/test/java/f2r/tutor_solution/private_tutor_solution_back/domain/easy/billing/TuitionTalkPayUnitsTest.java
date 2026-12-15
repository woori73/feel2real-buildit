package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class TuitionTalkPayUnitsTest {

  @Test
  void givenPhones_whenMasking_thenOnlyLastFourDigitsRemain() {
    // given
    String phone = "010-1234-5678";
    // when
    String masked = TuitionTalkPayPhones.mask(phone);
    // then
    assertThat(masked).isEqualTo("****-5678");
    assertThat(TuitionTalkPayPhones.last4("01012345678")).isEqualTo("5678");
    assertThat(TuitionTalkPayPhones.mask(null)).isNull();
    assertThat(TuitionTalkPayPhones.mask("  ")).isNull();
    assertThat(TuitionTalkPayPhones.mask("02-123-4567")).isNull();
    assertThat(TuitionTalkPayPhones.usable("010 9999 8888")).isTrue();
  }

  @Test
  void givenFakeSender_whenSending_thenAcceptsUnlessPhoneEndsWithFourZeros() {
    // given
    var sender = new FakeTuitionTalkPaySender();
    var ok = new TuitionTalkPaySender.SendRequest("o1", 350_000, "12월 수강료", "시험학원",
        "010-1234-5678", LocalDateTime.of(2026, 12, 29, 0, 0));
    var fail = new TuitionTalkPaySender.SendRequest("o2", 350_000, "12월 수강료", "시험학원",
        "010-1234-0000", LocalDateTime.of(2026, 12, 29, 0, 0));
    // when
    var accepted = sender.send(ok);
    var rejected = sender.send(fail);
    // then
    assertThat(sender.code()).isEqualTo("FAKE");
    assertThat(accepted.accepted()).isTrue();
    assertThat(accepted.externalId()).isEqualTo("fake_o1");
    assertThat(rejected.accepted()).isFalse();
    assertThat(rejected.failureCode()).isEqualTo("TEST_REJECTED");
  }

  @Test
  void givenSendRequest_whenPrinted_thenFullPhoneNeverAppears() {
    // given
    var request = new TuitionTalkPaySender.SendRequest("o1", 1, "12월 수강료", "시험학원",
        "010-1234-5678", null);
    // when
    String text = request.toString();
    // then
    assertThat(text).contains("****-5678").doesNotContain("1234-5678").doesNotContain("01012345678");
  }

  @Test
  void givenSwitchValues_whenReading_thenOnlyFakeTurnsItOn() {
    // given / when / then
    assertThat(new TuitionTalkPaySwitch("fake").isFake()).isTrue();
    assertThat(new TuitionTalkPaySwitch("OFF").isOff()).isTrue();
    assertThat(new TuitionTalkPaySwitch(null).provider()).isEqualTo("OFF");
    assertThat(new TuitionTalkPaySwitch("REAL").provider()).isEqualTo("OFF");
  }

  @Test
  void givenTargetMonth_whenNamingProduct_thenMonthWithoutLeadingZero() {
    // given / when / then
    assertThat(TuitionTalkPayService.productName("2026-12")).isEqualTo("12월 수강료");
    assertThat(TuitionTalkPayService.productName("2027-01")).isEqualTo("1월 수강료");
  }
}
