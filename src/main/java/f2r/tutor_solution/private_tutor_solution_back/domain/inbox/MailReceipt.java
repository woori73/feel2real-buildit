package f2r.tutor_solution.private_tutor_solution_back.domain.inbox;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "codi_inbox_mail_receipts")
class MailReceipt {
  @Id String messageId;
  Instant receivedAt;

  protected MailReceipt() {}

  MailReceipt(String id) {
    messageId = id;
    receivedAt = Instant.now();
  }
}
