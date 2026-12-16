package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AccountMailService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.TemporaryPasswordService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * 코디 도구 「회원 임시 비밀번호 메일 발송」(원장 지시 2026-12-16). 관리자 화면 발급과 같은 서비스를 부른다.
 * 초안에는 아이디·가린 받는 주소만 보이고, 원장이 대화에서 동의해야 발송한다. 비밀번호 원문은 메일로만 나간다.
 */
@Component
public class CoordMemberTempPassword {

  static final String KIND = "MEMBER_TEMP_PASSWORD";

  private final UserRepository users;
  private final TemporaryPasswordService temporaryPasswords;

  public CoordMemberTempPassword(UserRepository users, TemporaryPasswordService temporaryPasswords) {
    this.users = users;
    this.temporaryPasswords = temporaryPasswords;
  }

  /** 아이디로 회원 한 명을 찾고 받는 주소를 정한다. 가입 이메일이 있으면 그 주소, 없으면 email(기본 「아이디@naver.com」). */
  CoordActions.Draft prepare(AuthenticatedPrincipal p, String loginId, String email) {
    requireAdmin(p);
    String id = loginId == null ? "" : loginId.trim();
    if (id.isEmpty()) throw new IllegalArgumentException("loginId(회원 아이디)를 알려 주세요.");
    User user = users.findByLoginId(id)
        .orElseThrow(() -> new IllegalArgumentException("아이디가 정확히 같은 회원이 없습니다."));
    if (user.getRole() == Role.ADMIN) throw new IllegalArgumentException("관리자 계정에는 임시 비밀번호를 발급하지 않습니다.");
    boolean registered = user.getEmail() != null && !user.getEmail().isBlank();
    String recipient = registered ? null
        : AccountMailService.requireEmail(email == null || email.isBlank() ? id + "@naver.com" : email);
    String sentTo = TemporaryPasswordService.maskEmail(registered ? user.getEmail().trim() : recipient);
    Map<String, Object> plan = new LinkedHashMap<>();
    plan.put("userId", user.getUserId());
    plan.put("loginId", user.getLoginId());
    plan.put("registeredEmail", registered);
    if (recipient != null) plan.put("recipient", recipient);
    plan.put("sentTo", sentTo);
    String title = "임시 비밀번호 메일 발송 · 아이디 " + user.getLoginId() + " · 받는 주소 " + sentTo
        + (registered ? " (가입 이메일)" : " (가입 이메일 없음)")
        + " · 발송되면 지금 비밀번호는 더 이상 쓸 수 없고, 로그인하면 새 비밀번호를 정해야 합니다.";
    return new CoordActions.Draft(KIND, plan, title, title);
  }

  /** 원장 동의 뒤 발송. 결과에는 가린 주소만 남긴다. */
  Map<String, Object> execute(AuthenticatedPrincipal p, JsonNode plan) {
    requireAdmin(p);
    var r = temporaryPasswords.issueByAdmin(p, plan.path("userId").asLong(), plan.path("recipient").asString(null));
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("label", "임시 비밀번호 메일 발송");
    result.put("loginId", r.loginId());
    result.put("sentTo", r.sentTo());
    return result;
  }

  private static void requireAdmin(AuthenticatedPrincipal p) {
    if (p == null || !"ADMIN".equals(p.role())) throw new AccessDeniedException("관리자만 쓸 수 있습니다.");
  }
}
