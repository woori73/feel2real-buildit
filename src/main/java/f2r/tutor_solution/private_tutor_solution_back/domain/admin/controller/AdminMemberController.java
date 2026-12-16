package f2r.tutor_solution.private_tutor_solution_back.domain.admin.controller;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.admin.dto.AdminMemberResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.TemporaryPasswordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.TemporaryPasswordService.AdminIssueResult;
import org.springframework.http.CacheControl;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 관리자 "회원 전체 보기" — 기존 회원 DB({@code users})를 그대로 읽는다.
 * {@code /api/admin/**} → ROLE_ADMIN (SecurityConfig). 복잡한 CRM 기능은 만들지 않는다.
 */
@RestController
@RequiredArgsConstructor
public class AdminMemberController {

  private final UserRepository userRepository;
  private final TemporaryPasswordService temporaryPasswordService;

  @GetMapping("/api/admin/members")
  public ResponseEntity<List<AdminMemberResponse>> list() {
    List<AdminMemberResponse> members = userRepository
        .findAll(Sort.by(Sort.Direction.DESC, "createdAt"))
        .stream()
        .map(AdminMemberResponse::of)
        .toList();
    return ResponseEntity.ok(members);
  }

  /**
   * 가입 이메일로 임시 비밀번호를 발송한다. 기간 제한 없이 로그인 후 변경을 강제한다.
   * 가입 이메일이 없으면 관리자가 확인한 받는 주소(본문 email)로 보낸다(회원 정보에는 저장하지 않음).
   * 원문을 응답하지 않으며, 이메일 누락·발송 실패면 기존 비밀번호를 유지한다.
   */
  @PostMapping("/api/admin/members/{userId}/temporary-password")
  public ResponseEntity<AdminIssueResult> issueTemporaryPassword(
      @AuthenticationPrincipal AuthenticatedPrincipal principal, @PathVariable Long userId,
      @RequestBody(required = false) IssueRequest request) {
    String recipient = request == null ? null : request.email();
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(temporaryPasswordService.issueByAdmin(principal, userId, recipient));
  }

  /** 가입 이메일이 없는 회원에게만 쓰는 받는 주소. 가입 이메일이 있으면 무시한다. */
  public record IssueRequest(String email) {}
}
