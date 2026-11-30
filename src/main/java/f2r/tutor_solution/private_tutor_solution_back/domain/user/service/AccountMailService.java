package f2r.tutor_solution.private_tutor_solution_back.domain.user.service;

import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;

/** 계정 복구 메일. 자격 증명·수신자·메일 본문은 로그나 API 응답에 남기지 않는다. */
@Service
public class AccountMailService {
  private static final Pattern EMAIL = Pattern.compile("^[^\\s@,;<>]+@[^\\s@,;<>]+\\.[^\\s@,;<>]+$");
  private final ObjectProvider<JavaMailSender> senders;
  private final String from;

  public AccountMailService(ObjectProvider<JavaMailSender> senders,
      @Value("${app.account-mail.from:}") String from) {
    this.senders = senders;
    this.from = from;
  }

  public static String requireEmail(String value) {
    String email = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    if (email.length() > 100 || !EMAIL.matcher(email).matches()) {
      throw new IllegalArgumentException("비밀번호를 받을 이메일을 올바르게 입력해 주세요.");
    }
    return email;
  }

  public void sendTemporaryPassword(String email, String loginId, String password) {
    send(email, "[F2R] 임시 비밀번호 안내",
        "요청하신 F2R 임시 비밀번호입니다.\n\n아이디: " + safe(loginId)
            + "\n임시 비밀번호: " + password
            + "\n\n로그인: https://feel2real.co.kr/"
            + "\n유효기간 제한은 없습니다. 로그인하면 새 비밀번호를 설정해 주세요."
            + "\n다시 발급하면 이전 임시 비밀번호는 사용할 수 없습니다.\n");
  }

  public void sendResetLink(String email, String resetUrl) {
    send(email, "[F2R] 비밀번호 재설정 안내", "아래 링크에서 새 비밀번호를 설정해 주세요.\n\n" + resetUrl
        + "\n\n링크는 1시간 동안 한 번만 사용할 수 있습니다.\n");
  }

  private void send(String email, String subject, String text) {
    String recipient = requireEmail(email);
    JavaMailSender sender = senders.getIfAvailable();
    if (sender == null || from == null || from.isBlank()
        || (sender instanceof JavaMailSenderImpl smtp && (smtp.getHost() == null || smtp.getHost().isBlank()))) {
      throw new DeliveryException("이메일 발송 연결이 준비되지 않았습니다. 관리자에게 문의해 주세요.");
    }
    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(requireEmail(from));
    message.setTo(recipient);
    message.setSubject(subject);
    message.setText(text);
    try {
      sender.send(message);
    } catch (MailException ex) {
      // SMTP 오류에는 수신자·본문이 포함될 수 있어 원시 예외를 전달하지 않는다.
      throw new DeliveryException("이메일을 발송하지 못했습니다. 잠시 후 다시 요청해 주세요.");
    }
  }

  private static String safe(String value) {
    return value == null ? "" : value.replaceAll("[\\p{Cntrl}]", "");
  }

  public static class DeliveryException extends RuntimeException {
    public DeliveryException(String message) { super(message); }
  }
}
