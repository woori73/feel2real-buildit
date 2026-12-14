package f2r.tutor_solution.private_tutor_solution_back.domain.parentnotice;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "parent_notice_links")
class ParentNoticeLink {
  @Id @Column(length = 64) String tokenHash;
  @Column(nullable = false, length = 36) String draftId;
  @Column(nullable = false, length = 100) String academyName;
  @Column(nullable = false) Instant expiresAt;

  protected ParentNoticeLink() {}
  ParentNoticeLink(String hash, String draft, String academy, Instant expires) {
    tokenHash = hash;
    draftId = draft;
    academyName = academy;
    expiresAt = expires;
  }
}
