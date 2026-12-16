package f2r.tutor_solution.private_tutor_solution_back.domain.user.service;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.TemporaryPasswordIssue;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.TemporaryPasswordIssueRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 임시 비밀번호 발급과 "로그인 후 새 비밀번호 설정".
 *
 * <ul>
 *   <li>관리자 발급: 가입 이메일로 자동 발송하고, 발급 기록(누가·언제·누구에게)만 남긴다.
 *   <li>계정 찾기 재설정: 아이디+이메일 확인 뒤 같은 방식(무작위·기간 제한 없음·변경 강제)으로 바꾼다.
 *   <li>비밀번호는 해시로만 저장하며 로그·기록 표에 남기지 않는다.
 * </ul>
 */
@Slf4j
@Service
@Transactional(readOnly = true)
public class TemporaryPasswordService {

  static final int MIN_PASSWORD_LENGTH = 8;

  private final UserRepository userRepository;
  private final TemporaryPasswordIssueRepository issueRepository;
  private final PasswordEncoder passwordEncoder;
  private final AccountMailService accountMail;
  private final SecureRandom random;
  private final Clock clock;

  @Autowired
  public TemporaryPasswordService(UserRepository userRepository, TemporaryPasswordIssueRepository issueRepository,
      PasswordEncoder passwordEncoder, AccountMailService accountMail) {
    this(userRepository, issueRepository, passwordEncoder, accountMail, new SecureRandom(), Clock.systemDefaultZone());
  }

  TemporaryPasswordService(UserRepository userRepository, TemporaryPasswordIssueRepository issueRepository,
      PasswordEncoder passwordEncoder, AccountMailService accountMail, SecureRandom random, Clock clock) {
    this.userRepository = userRepository;
    this.issueRepository = issueRepository;
    this.passwordEncoder = passwordEncoder;
    this.accountMail = accountMail;
    this.random = random;
    this.clock = clock;
  }

  /** 메일 발송 완료 응답. 비밀번호 원문은 이메일에만 전달한다. */
  public record AdminIssueResult(Long userId, String loginId, String displayName, boolean emailSent, String sentTo) {}

  /** 관리자가 회원 한 명에게 임시 비밀번호를 발급한다. 관리자 계정에는 발급하지 않는다. */
  @Transactional
  public AdminIssueResult issueByAdmin(AuthenticatedPrincipal admin, Long targetUserId) {
    return issueByAdmin(admin, targetUserId, null);
  }

  /**
   * 가입 이메일이 있으면 그 주소로, 없으면 관리자가 확인해 입력한 받는 주소(recipient)로 보낸다.
   * 받는 주소는 이번 발송에만 쓰고 회원 정보에 저장하지 않는다. 비밀번호 원문은 메일로만 나간다.
   */
  @Transactional
  public AdminIssueResult issueByAdmin(AuthenticatedPrincipal admin, Long targetUserId, String recipient) {
    if (admin == null || !"ADMIN".equals(admin.role())) throw new AccessDeniedException("관리자만 발급할 수 있습니다.");
    User target = userRepository.findById(targetUserId)
        .orElseThrow(() -> new IllegalArgumentException("회원을 찾을 수 없습니다."));
    if (target.getRole() == Role.ADMIN) {
      throw new IllegalArgumentException("관리자 계정에는 임시 비밀번호를 발급하지 않습니다. 관리자 로그인 화면의 비밀번호 변경을 써 주세요.");
    }
    String to = AccountMailService.requireEmail(hasText(target.getEmail()) ? target.getEmail() : recipient);
    LocalDateTime now = LocalDateTime.now(clock);
    String raw = TemporaryPasswordGenerator.generate(random);
    // SMTP 접수 실패면 비밀번호·발급 기록 모두 바꾸지 않는다.
    accountMail.sendTemporaryPassword(to, target.getLoginId(), raw);
    apply(target, raw);
    issueRepository.save(new TemporaryPasswordIssue(
        target.getUserId(), target.getLoginId(), admin.userId(), admin.loginId(), now, null));
    log.info("임시 비밀번호 발급: by={} target={}", admin.loginId(), target.getLoginId());
    return new AdminIssueResult(target.getUserId(), target.getLoginId(), target.getDisplayName(), true, maskEmail(to));
  }

  private static boolean hasText(String v) {
    return v != null && !v.isBlank();
  }

  /** "sample01@naver.com" → "sa******@naver.com". 화면에 받는 주소를 확인용으로만 보여 준다. */
  public static String maskEmail(String email) {
    int at = email.indexOf('@');
    if (at <= 0) return "***";
    String local = email.substring(0, at);
    int keep = Math.min(2, local.length());
    return local.substring(0, keep) + "*".repeat(Math.max(1, local.length() - keep)) + email.substring(at);
  }

  /** 계정 찾기 재설정용. 가입 이메일 발송이 접수된 뒤에만 비밀번호를 바꾼다. */
  @Transactional
  public void issueForSelfReset(User user) {
    if (user.getRole() == Role.ADMIN) throw new IllegalArgumentException("관리자는 전용 비밀번호 변경을 이용해 주세요.");
    AccountMailService.requireEmail(user.getEmail());
    String raw = TemporaryPasswordGenerator.generate(random);
    accountMail.sendTemporaryPassword(user.getEmail(), user.getLoginId(), raw);
    apply(user, raw);
  }

  /** 임시 비밀번호로 로그인한 회원이 새 비밀번호를 정한다. 성공하면 임시 상태가 끝난다. */
  @Transactional
  public User changeTemporaryPassword(Long userId, String newPassword, String confirmPassword) {
    User user = userRepository.findById(userId)
        .orElseThrow(() -> new IllegalArgumentException("회원을 찾을 수 없습니다."));
    if (!user.isPasswordChangeRequired()) {
      throw new IllegalArgumentException("이미 새 비밀번호로 바꾼 계정입니다. 다시 로그인해 주세요.");
    }
    if (user.isTemporaryPasswordExpired(LocalDateTime.now(clock))) {
      throw new IllegalArgumentException("임시 비밀번호 유효기간이 지났습니다. 관리자에게 다시 발급을 요청해 주세요.");
    }
    if (newPassword == null || newPassword.length() < MIN_PASSWORD_LENGTH) {
      throw new IllegalArgumentException("새 비밀번호는 8자 이상이어야 합니다.");
    }
    if (!newPassword.equals(confirmPassword)) {
      throw new IllegalArgumentException("새 비밀번호 확인이 일치하지 않습니다.");
    }
    if (passwordEncoder.matches(newPassword, user.getPassword())) {
      throw new IllegalArgumentException("임시 비밀번호와 다른 비밀번호를 정해 주세요.");
    }
    user.updatePassword(passwordEncoder.encode(newPassword));
    return user;
  }

  private void apply(User user, String raw) {
    user.issueTemporaryPassword(passwordEncoder.encode(raw), null);
  }
}
