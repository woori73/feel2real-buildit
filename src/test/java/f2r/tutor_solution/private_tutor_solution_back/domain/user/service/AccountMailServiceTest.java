package f2r.tutor_solution.private_tutor_solution_back.domain.user.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

class AccountMailServiceTest {
  @Test
  void givenRegisteredEmail_whenSend_thenSingleRecipientAndNoExpiry() {
    // given
    var sender = mock(JavaMailSender.class);
    var service = new AccountMailService(sender, "support@example.com");
    // when
    service.sendTemporaryPassword(" Member@Example.com ", "member", "random-secret");
    // then
    var message = ArgumentCaptor.forClass(SimpleMailMessage.class);
    verify(sender).send(message.capture());
    assertThat(message.getValue().getTo()).containsExactly("member@example.com");
    assertThat(message.getValue().getText()).contains("random-secret", "유효기간 제한은 없습니다", "새 비밀번호");
    assertThat(message.getValue().getBcc()).isNull();
    assertThat(message.getValue().getCc()).isNull();
  }

  @Test
  void givenMissingTransport_whenSend_thenActionableFailure() {
    // given
    var service = new AccountMailService(null, "support@example.com");
    // when / then
    assertThatThrownBy(() -> service.sendTemporaryPassword("member@example.com", "m", "secret"))
        .isInstanceOf(AccountMailService.DeliveryException.class).hasMessageContaining("연결");
  }

  @Test
  void givenUnencryptedSmtp_whenSend_thenCredentialsCannotLeaveTheApplication() {
    var service = new AccountMailService("localhost", 2525, "user", "password",
        false, false, "support@example.com");

    assertThatThrownBy(() -> service.sendTemporaryPassword("member@example.com", "m", "secret"))
        .isInstanceOf(AccountMailService.DeliveryException.class).hasMessageContaining("연결");
  }

  @Test
  void givenSmtpFailure_whenSend_thenRawRecipientAndCredentialErrorNotExposed() {
    // given
    var sender = mock(JavaMailSender.class);
    doThrow(new MailSendException("secret member@example.com SMTP password"))
        .when(sender).send(any(SimpleMailMessage.class));
    var service = new AccountMailService(sender, "support@example.com");
    // when / then
    assertThatThrownBy(() -> service.sendTemporaryPassword("member@example.com", "m", "secret"))
        .isInstanceOf(AccountMailService.DeliveryException.class)
        .hasMessageNotContaining("secret").hasMessageNotContaining("member@example.com").hasNoCause();
  }

  @Test
  void givenHeaderInjectionOrMultipleRecipients_whenSend_thenRejectedBeforeTransport() {
    // given
    var sender = mock(JavaMailSender.class);
    var service = new AccountMailService(sender, "support@example.com");
    // when / then
    for (String email : new String[] {"a@b.com\r\nBcc:evil@b.com", "a@b.com,b@c.com", "", "x"}) {
      assertThatThrownBy(() -> service.sendTemporaryPassword(email, "m", "secret"))
          .isInstanceOf(IllegalArgumentException.class);
    }
    verifyNoInteractions(sender);
  }
}
