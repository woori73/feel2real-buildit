package f2r.tutor_solution.private_tutor_solution_back.domain.inbox;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import jakarta.mail.*;
import jakarta.mail.internet.MimeMessage;
import jakarta.persistence.*;
import java.io.*;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InboxMail {
  static final int MAX_RAW = 32 * 1024 * 1024, DAILY = 30, FILES = 8;
  private final EntityManager db;
  private final InboxService inbox;
  private final UserRepository users;
  private final String domain;
  private static final SecureRandom RANDOM = new SecureRandom();

  InboxMail(
      EntityManager db,
      InboxService inbox,
      UserRepository users,
      @Value("${app.codi-inbox.mail-domain:}") String domain) {
    this.db = db;
    this.inbox = inbox;
    this.users = users;
    this.domain = domain.trim().toLowerCase(Locale.ROOT);
  }

  boolean enabled() {
    return !domain.isEmpty();
  }

  static String randomPart() {
    byte[] b = new byte[24];
    RANDOM.nextBytes(b);
    return "inbox-" + HexFormat.of().formatHex(b);
  }

  @Transactional
  public String address(AuthenticatedPrincipal p, boolean rotate) {
    var owner = inbox.owner(p);
    if (owner.academyId() == null) throw InboxService.denied();
    if (!enabled()) return "";
    db.createNativeQuery(
            "INSERT INTO codi_inbox_addresses (academy_id,owner_id,local_part,messages_today)"
                + " VALUES (?1,?2,?3,0) ON DUPLICATE KEY UPDATE academy_id=academy_id")
        .setParameter(1, owner.academyId())
        .setParameter(2, owner.userId())
        .setParameter(3, randomPart())
        .executeUpdate();
    var address = db.find(InboxAddress.class, owner.academyId(), LockModeType.PESSIMISTIC_WRITE);
    if (!address.ownerId.equals(owner.userId())) throw InboxService.denied();
    if (rotate) address.localPart = randomPart();
    return address.localPart + "@" + domain;
  }

  @Transactional(rollbackFor = Exception.class)
  public void receive(String recipient, String messageId, byte[] raw) throws Exception {
    String[] parts = recipient.toLowerCase(Locale.ROOT).split("@", -1);
    if (!enabled()
        || parts.length != 2
        || !domain.equals(parts[1])
        || !parts[0].matches("inbox-[0-9a-f]{48}")) throw InboxService.denied();
    var address =
        db
            .createQuery("from InboxAddress where localPart=:local", InboxAddress.class)
            .setParameter("local", parts[0])
            .setLockMode(LockModeType.PESSIMISTIC_WRITE)
            .getResultList()
            .stream()
            .findFirst()
            .orElseThrow(InboxService::denied);
    var user = users.findById(address.ownerId).orElseThrow(InboxService::denied);
    var owner =
        inbox.owner(
            new AuthenticatedPrincipal(user.getUserId(), user.getLoginId(), user.getRole().name()));
    if (!address.academyId.equals(owner.academyId())) throw InboxService.denied();
    if (db.find(MailReceipt.class, messageId) != null) return;
    LocalDate day = LocalDate.now(ZoneId.of("Asia/Seoul"));
    if (!day.equals(address.quotaDay)) {
      address.messagesToday = 0;
      address.quotaDay = day;
    }
    if (address.messagesToday >= DAILY)
      throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
    var message =
        new MimeMessage(Session.getInstance(new Properties()), new ByteArrayInputStream(raw));
    var content = new Content();
    content.walk(message, 0);
    if (content.attachments.isEmpty()) throw InboxFiles.invalid();
    String title = Objects.toString(message.getSubject(), "메일 첨부").strip();
    if (title.isEmpty()) title = "메일 첨부";
    for (var part : content.attachments) {
      try (var in = part.getInputStream()) {
        inbox.receive(
            owner,
            "OTHER",
            title.substring(0, Math.min(180, title.length())),
            content.note,
            "메일",
            part.getFileName(),
            in);
      }
    }
    address.messagesToday++;
    db.persist(new MailReceipt(messageId));
  }

  static class Content {
    List<Part> attachments = new ArrayList<>();
    String note = "";
    int parts;

    void walk(Part part, int depth) throws Exception {
      if (++parts > 64 || depth > 8) throw InboxFiles.invalid();
      if (Part.INLINE.equalsIgnoreCase(part.getDisposition())) return;
      if (part.getFileName() != null || Part.ATTACHMENT.equalsIgnoreCase(part.getDisposition())) {
        InboxFiles.ext(part.getFileName());
        if (attachments.size() >= FILES) throw InboxFiles.invalid();
        attachments.add(part);
      } else if (part.isMimeType("multipart/*")) {
        Multipart m = (Multipart) part.getContent();
        if (m.getCount() > 64) throw InboxFiles.invalid();
        for (int i = 0; i < m.getCount(); i++) walk(m.getBodyPart(i), depth + 1);
      } else if (part.isMimeType("text/plain") || part.isMimeType("text/html") && note.isEmpty()) {
        String text = Objects.toString(part.getContent(), "");
        note = text.substring(0, Math.min(2000, text.length()));
      }
    }
  }
}
