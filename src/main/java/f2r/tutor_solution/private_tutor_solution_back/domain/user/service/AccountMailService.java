package f2r.tutor_solution.private_tutor_solution_back.domain.user.service;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.ServiceKey;
import f2r.tutor_solution.private_tutor_solution_back.domain.codivault.ServiceKeys;
import org.springframework.beans.factory.annotation.Autowired;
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
  private final JavaMailSender sender;
  private final String from;
  private final String envPassword;

  @Autowired
  public AccountMailService(
      @Value("${app.account-mail.host:}") String host,
      @Value("${app.account-mail.port:587}") int port,
      @Value("${app.account-mail.username:}") String username,
      @Value("${app.account-mail.password:}") String password,
      @Value("${app.account-mail.starttls:true}") boolean startTls,
      @Value("${app.account-mail.ssl:false}") boolean ssl,
      @Value("${app.account-mail.from:}") String from) {
    this(configureSender(host, port, username, password, startTls, ssl), from, password);
  }

  AccountMailService(JavaMailSender sender, String from) {
    this(sender, from, null);
  }

  AccountMailService(JavaMailSender sender, String from, String envPassword) {
    this.sender = sender;
    this.from = from;
    this.envPassword = envPassword;
  }

  // A private transport keeps account credentials and TLS policy separate from exam notifications.
  private static JavaMailSender configureSender(String host, int port, String username,
      String password, boolean startTls, boolean ssl) {
    // 비밀번호는 「열쇠 한곳」(금고)에 있을 수 있으므로 보낼 때 정한다(send).
    if (host.isBlank() || username.isBlank() || (!startTls && !ssl)) {
      return null;
    }

    var sender = new JavaMailSenderImpl();
    sender.setHost(host);
    sender.setPort(port);
    sender.setUsername(username);
    sender.setPassword(password);
    sender.setDefaultEncoding("UTF-8");

    var properties = sender.getJavaMailProperties();
    properties.setProperty("mail.smtp.auth", "true");
    properties.setProperty("mail.smtp.starttls.enable", String.valueOf(startTls));
    properties.setProperty("mail.smtp.starttls.required", String.valueOf(startTls));
    properties.setProperty("mail.smtp.ssl.enable", String.valueOf(ssl));
    properties.setProperty("mail.smtp.ssl.checkserveridentity", "true");
    for (String timeout : List.of("connectiontimeout", "timeout", "writetimeout")) {
      properties.setProperty("mail.smtp." + timeout, "5000");
    }
    return sender;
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

  /** 계정 외 F2R 업무 알림(문제제작 완료 등). 같은 발송 연결·같은 안전 규칙(원시 SMTP 오류 비노출)을 쓴다. */
  public void sendNotice(String email, String subject, String text) {
    send(email, safe(subject), text);
  }

  private void send(String email, String subject, String text) {
    String recipient = requireEmail(email);
    if (sender == null || from == null || from.isBlank()) {
      throw new DeliveryException("이메일 발송 연결이 준비되지 않았습니다. 관리자에게 문의해 주세요.");
    }
    if (sender instanceof JavaMailSenderImpl impl) {
      // 금고 값이 먼저, 없으면 서버 설정(ACCOUNT_MAIL_PASSWORD/NEWSTART_SMTP_PASSWORD). 바꾸면 다음 메일부터 쓴다.
      String password = ServiceKeys.lookup(ServiceKey.SMTP_PASSWORD, envPassword);
      if (password == null || password.isBlank()) {
        throw new DeliveryException("이메일 발송 연결이 준비되지 않았습니다. 관리자에게 문의해 주세요.");
      }
      impl.setPassword(password);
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
