package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * 두 공급자(OpenAI·Claude)에 같은 규칙: 사용 한도 소진은 다시 시도·모델 넘기기 없이 짧은 안내로 끝내고,
 * 「이 모델을 쓸 수 없음」 4xx만 다음 자리로 넘긴다(CODI_MODEL_POLICY_r1 §3-1).
 */
final class CodiQuota {
  private CodiQuota() {}

  /** 사용 한도 소진 안내(학생·원장 공통, 짧고 쉬운 말). */
  static final String MESSAGE = "이번 달 AI 사용 한도를 다 썼습니다. 관리자에게 알려 주세요.";
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CodiQuota.class);
  private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

  /** OpenAI 한도 소진 코드(insufficient_quota·billing_hard_limit_reached) 또는 null. 일반 429(rate_limit_exceeded)는 null. */
  static String openAiCode(int status, String detail) {
    if (detail == null || status < 400 || status >= 500) return null;
    for (String code : java.util.List.of("insufficient_quota", "billing_hard_limit_reached"))
      if (detail.contains(code)) return code;
    return null;
  }

  /** Claude 오류 코드(CodiMessages.providerErrorCode)가 크레딧·결제 소진인가. */
  static boolean claudeExhausted(String code) {
    return code != null && code.endsWith("_billing");
  }

  /** 안내 예외를 만들고 공급자·코드별로 한 번만 WARN을 남긴다. */
  static ResponseStatusException exhausted(String provider, String code) {
    if (LOGGED.add(provider + ":" + code)) LOG.warn("Codi {} quota exhausted: {}", provider, code);
    return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, MESSAGE);
  }

  static boolean isExhausted(Throwable failure) {
    return failure instanceof ResponseStatusException status && MESSAGE.equals(status.getReason());
  }

  /** 모델을 쓸 수 없다는 4xx(프로젝트·계정이 허용하지 않음·모델 없음). 공급자 접두어(openai_)는 무시한다. */
  static boolean modelUnavailable(String code) {
    if (code == null) return false;
    String plain = code.startsWith("openai_") ? code.substring(7) : code;
    return plain.matches("provider_http_4\\d\\d_model_access")
        || plain.equals("provider_http_403") || plain.equals("provider_http_404");
  }
}
