package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice(assignableTypes = {CodiWorkAgentController.class, UnifiedAssistantController.class})
class CodiChatPrivacy {
  static final String NOTICE = "전화번호는 코디에 입력하지 않아요. 안내문은 초안을 만든 뒤 [카톡으로 보내기]로 학부모님께 직접 보내 주세요.";
  private static final Pattern MOBILE = Pattern.compile(
      "(?<![0-9])01[0-9](?:[.\\s-]*[0-9]){7,8}(?![0-9])", Pattern.UNICODE_CHARACTER_CLASS);

  private static final Pattern EXPLICIT_CREDENTIAL =
      Pattern.compile("(?i)((?:비밀번호|암호|password|api[ _-]?key|api[ _-]?키|secret[ _-]?key) *[:=] *)[^\\s,;]+");
  private static final Pattern PROVIDER_KEY =
      Pattern.compile("(?<![A-Za-z0-9_-])(?:sk-[A-Za-z0-9_-]{16,}|AKIA[A-Z0-9]{16})(?![A-Za-z0-9_-])");

  static String withoutCredentials(String text) {
    String clean = EXPLICIT_CREDENTIAL.matcher(text).replaceAll("$1[가림]");
    return PROVIDER_KEY.matcher(clean).replaceAll("[가림]");
  }

  static void rejectMobileNumber(String message) {
    CodiMemories.rejectResident(message);
    if (message != null && MOBILE.matcher(message).find()) throw new MobileNumber();
  }

  static final class MobileNumber extends ResponseStatusException {
    private MobileNumber() { super(HttpStatus.BAD_REQUEST, NOTICE); }
  }

  @ExceptionHandler(MobileNumber.class)
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  Map<String, String> blocked() {
    return Map.of("message", NOTICE);
  }
}
