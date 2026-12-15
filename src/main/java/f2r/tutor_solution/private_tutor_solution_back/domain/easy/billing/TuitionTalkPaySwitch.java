package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 카톡 결제 청구 연결 스위치 {@code buildit.tuition.talkpay.provider} = OFF | FAKE. 기본 OFF.
 * 운영은 OFF다(가짜 「보냄」을 실제 학원에 보여 주면 거짓이 된다). 시연 학원의 시연 학생만 OFF에서도 FAKE로 보인다.
 */
@Component
public class TuitionTalkPaySwitch {

  public static final String OFF = "OFF";
  public static final String FAKE = "FAKE";

  private final String provider;

  public TuitionTalkPaySwitch(@Value("${buildit.tuition.talkpay.provider:OFF}") String provider) {
    String value = provider == null ? OFF : provider.strip().toUpperCase(Locale.ROOT);
    this.provider = FAKE.equals(value) ? FAKE : OFF;
  }

  public String provider() {
    return provider;
  }

  public boolean isFake() {
    return FAKE.equals(provider);
  }

  public boolean isOff() {
    return OFF.equals(provider);
  }
}
