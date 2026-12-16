package f2r.tutor_solution.private_tutor_solution_back.domain.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.TemporaryPasswordIssue;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.TemporaryPasswordIssueRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@DisplayName("TemporaryPasswordService — 관리자 발급·계정 찾기 재설정·변경 강제")
class TemporaryPasswordServiceTest {

  private static final ZoneId ZONE = ZoneId.systemDefault();
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 16, 12, 0);
  private static final AuthenticatedPrincipal ADMIN = new AuthenticatedPrincipal(1L, "admin", "ADMIN");

  private UserRepository users;
  private TemporaryPasswordIssueRepository issues;
  private PasswordEncoder encoder;
  private AccountMailService mail;
  private TemporaryPasswordService service;

  @BeforeEach
  void setUp() {
    users = mock(UserRepository.class);
    issues = mock(TemporaryPasswordIssueRepository.class);
    encoder = mock(PasswordEncoder.class);
    mail = mock(AccountMailService.class);
    when(encoder.encode(anyString())).thenAnswer(inv -> "hash:" + inv.getArgument(0));
    Clock clock = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
    service = new TemporaryPasswordService(users, issues, encoder, mail, new SecureRandom(), clock);
  }

  private User user(Long id, Role role) {
    User u = User.builder().loginId("u" + id).password("old").name("n").nickname("도도").email("student@example.com").role(role).build();
    ReflectionTestUtils.setField(u, "userId", id);
    when(users.findById(id)).thenReturn(Optional.of(u));
    return u;
  }

  @Test
  @DisplayName("given 학생 when 관리자가 발급 then 무작위 비밀번호를 해시로 저장·기간 제한 없음·메일 발송·기록(비밀번호 없음)")
  void issueByAdmin_success() {
    // given
    User stu = user(10L, Role.STUDENT);

    // when
    TemporaryPasswordService.AdminIssueResult r = service.issueByAdmin(ADMIN, 10L);

    // then
    ArgumentCaptor<String> raw = ArgumentCaptor.forClass(String.class);
    verify(mail).sendTemporaryPassword(eq("student@example.com"), eq("u10"), raw.capture());
    assertThat(raw.getValue()).hasSize(10);
    assertThat(r.emailSent()).isTrue();
    assertThat(r.loginId()).isEqualTo("u10");
    assertThat(stu.getPassword()).isEqualTo("hash:" + raw.getValue());
    assertThat(stu.isPasswordChangeRequired()).isTrue();
    assertThat(stu.getTempPasswordExpiresAt()).isNull();
    ArgumentCaptor<TemporaryPasswordIssue> cap = ArgumentCaptor.forClass(TemporaryPasswordIssue.class);
    verify(issues).save(cap.capture());
    assertThat(cap.getValue().getTargetUserId()).isEqualTo(10L);
    assertThat(cap.getValue().getIssuedByLoginId()).isEqualTo("admin");
    assertThat(cap.getValue().getIssuedAt()).isEqualTo(NOW);
    assertThat(cap.getValue().getExpiresAt()).isNull();
  }

  @Test
  @DisplayName("given 같은 회원 when 두 번 발급 then 매번 다른 비밀번호")
  void issueByAdmin_differentEachTime() {
    // given
    user(10L, Role.STUDENT);

    // when
    service.issueByAdmin(ADMIN, 10L);
    service.issueByAdmin(ADMIN, 10L);
    ArgumentCaptor<String> sent = ArgumentCaptor.forClass(String.class);
    verify(mail, times(2)).sendTemporaryPassword(anyString(), anyString(), sent.capture());
    String a = sent.getAllValues().get(0), b = sent.getAllValues().get(1);

    // then
    assertThat(a).isNotEqualTo(b);
  }

  @Test
  @DisplayName("given 관리자가 아닌 사람·관리자 계정·없는 회원 when 발급 then 거부하고 저장하지 않는다")
  void issueByAdmin_rejections() {
    // given
    user(10L, Role.STUDENT);
    user(2L, Role.ADMIN);
    when(users.findById(99L)).thenReturn(Optional.empty());

    // when & then
    assertThatThrownBy(() -> service.issueByAdmin(new AuthenticatedPrincipal(5L, "t", "TUTOR"), 10L))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> service.issueByAdmin(ADMIN, 2L)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.issueByAdmin(ADMIN, 99L)).isInstanceOf(IllegalArgumentException.class);
    verify(issues, never()).save(any());
  }

  @Test
  @DisplayName("given 회원 when 계정 찾기 재설정 then 고정값이 아닌 무작위 비밀번호·변경 강제")
  void issueForSelfReset() {
    // given
    User stu = user(10L, Role.STUDENT);

    // when
    service.issueForSelfReset(stu);
    ArgumentCaptor<String> sent = ArgumentCaptor.forClass(String.class);
    verify(mail).sendTemporaryPassword(eq(stu.getEmail()), eq(stu.getLoginId()), sent.capture());
    String raw = sent.getValue();

    // then
    assertThat(raw).hasSize(10).isNotEqualTo("reset1234");
    assertThat(stu.isPasswordChangeRequired()).isTrue();
    assertThat(stu.getTempPasswordExpiresAt()).isNull();
  }

  @Test
  @DisplayName("given 임시 비밀번호 상태 when 올바른 새 비밀번호 then 바뀌고 임시 상태가 끝난다")
  void change_success() {
    // given
    User stu = user(10L, Role.STUDENT);
    stu.issueTemporaryPassword("hash:temp", NOW.plusHours(1));
    when(encoder.matches("newpass12", "hash:temp")).thenReturn(false);

    // when
    User changed = service.changeTemporaryPassword(10L, "newpass12", "newpass12");

    // then
    assertThat(changed.getPassword()).isEqualTo("hash:newpass12");
    assertThat(changed.isPasswordChangeRequired()).isFalse();
  }

  @Test
  @DisplayName("given 여러 잘못된 경우 when 변경 then 각각 안내와 함께 거부")
  void change_rejections() {
    // given
    User stu = user(10L, Role.STUDENT);
    User normal = user(11L, Role.STUDENT);
    User expired = user(12L, Role.STUDENT);
    stu.issueTemporaryPassword("hash:temp", NOW.plusHours(1));
    expired.issueTemporaryPassword("hash:temp", NOW);
    when(encoder.matches("temp-same1", "hash:temp")).thenReturn(true);

    // when & then
    assertThatThrownBy(() -> service.changeTemporaryPassword(11L, "newpass12", "newpass12")).hasMessageContaining("이미");
    assertThatThrownBy(() -> service.changeTemporaryPassword(12L, "newpass12", "newpass12")).hasMessageContaining("유효기간");
    assertThatThrownBy(() -> service.changeTemporaryPassword(10L, "short", "short")).hasMessageContaining("8자");
    assertThatThrownBy(() -> service.changeTemporaryPassword(10L, "newpass12", "newpass13")).hasMessageContaining("일치");
    assertThatThrownBy(() -> service.changeTemporaryPassword(10L, "temp-same1", "temp-same1")).hasMessageContaining("다른");
    assertThat(stu.isPasswordChangeRequired()).isTrue();
    assertThat(normal.getPassword()).isEqualTo("old");
  }
  @Test
  void givenMissingEmail_whenIssue_thenPasswordAndAuditUnchanged() {
    // given
    User user = user(10L, Role.STUDENT);
    user.updateEmail(null);
    // when / then
    assertThatThrownBy(() -> service.issueByAdmin(ADMIN, 10L)).isInstanceOf(IllegalArgumentException.class);
    assertThat(user.getPassword()).isEqualTo("old");
    verifyNoInteractions(mail, issues);
  }

  @Test
  void givenMailFailure_whenIssue_thenPasswordAndAuditUnchanged() {
    // given
    User user = user(10L, Role.STUDENT);
    doThrow(new AccountMailService.DeliveryException("발송 실패")).when(mail)
        .sendTemporaryPassword(anyString(), anyString(), anyString());
    // when / then
    assertThatThrownBy(() -> service.issueByAdmin(ADMIN, 10L)).isInstanceOf(AccountMailService.DeliveryException.class);
    assertThat(user.getPassword()).isEqualTo("old");
    assertThat(user.isPasswordChangeRequired()).isFalse();
    verifyNoInteractions(issues);
  }

  @Test
  void givenNoExpiry_whenManyDaysPass_thenTemporaryPasswordCanBeChanged() {
    // given
    User user = user(10L, Role.STUDENT);
    service.issueByAdmin(ADMIN, 10L);
    assertThat(user.isTemporaryPasswordExpired(NOW.plusYears(10))).isFalse();
    // when
    service.changeTemporaryPassword(10L, "newpass12", "newpass12");
    // then
    assertThat(user.isPasswordChangeRequired()).isFalse();
    assertThat(user.getPassword()).isEqualTo("hash:newpass12");
  }



  @Test
  @DisplayName("given 가입 이메일 없음 when 관리자가 받는 주소를 넣어 발급 then 그 주소로 보내고 회원 이메일은 그대로·가린 주소 반환")
  void givenMissingEmailAndRecipient_whenIssue_thenSentToRecipientWithoutSavingIt() {
    // given
    User user = user(10L, Role.STUDENT);
    user.updateEmail(null);
    // when
    TemporaryPasswordService.AdminIssueResult r = service.issueByAdmin(ADMIN, 10L, " Sample01@Naver.com ");
    // then
    verify(mail).sendTemporaryPassword(eq("sample01@naver.com"), eq("u10"), anyString());
    assertThat(user.getEmail()).isNull();
    assertThat(user.isPasswordChangeRequired()).isTrue();
    assertThat(r.sentTo()).isEqualTo("sa******@naver.com");
    verify(issues).save(any(TemporaryPasswordIssue.class));
  }

  @Test
  @DisplayName("given 가입 이메일 없음 when 받는 주소가 잘못됨 then 발송·비밀번호·기록 모두 그대로")
  void givenMissingEmailAndInvalidRecipient_whenIssue_thenNothingChanges() {
    // given
    User user = user(10L, Role.STUDENT);
    user.updateEmail(null);
    // when / then
    assertThatThrownBy(() -> service.issueByAdmin(ADMIN, 10L, "not-an-email")).isInstanceOf(IllegalArgumentException.class);
    assertThat(user.getPassword()).isEqualTo("old");
    verifyNoInteractions(mail, issues);
  }

  @Test
  @DisplayName("given 가입 이메일 있음 when 다른 받는 주소를 넣음 then 가입 이메일로만 보낸다")
  void givenRegisteredEmail_whenRecipientGiven_thenRegisteredEmailWins() {
    // given
    user(10L, Role.STUDENT);
    // when
    service.issueByAdmin(ADMIN, 10L, "other@naver.com");
    // then
    verify(mail).sendTemporaryPassword(eq("student@example.com"), eq("u10"), anyString());
  }

  @Test
  @DisplayName("given 이메일 when 가리기 then 앞 두 글자와 도메인만 남긴다")
  void maskEmail() {
    // given / when / then
    assertThat(TemporaryPasswordService.maskEmail("sample01@naver.com")).isEqualTo("sa******@naver.com");
    assertThat(TemporaryPasswordService.maskEmail("a@b.com")).isEqualTo("a*@b.com");
  }
}
