package f2r.tutor_solution.private_tutor_solution_back.domain.inbox;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "codi_inbox_items")
public class InboxItem {
  @Id String id;
  Long ownerId, academyId;
  String kind, title, note, clientName, filename, storageKey, state, purpose, jobId;
  long byteSize;
  Instant receivedAt, discardedAt;

  protected InboxItem() {}

  InboxItem(
      InboxService.Owner owner,
      String kind,
      String title,
      String note,
      String client,
      String filename,
      String key,
      long size) {
    id = UUID.randomUUID().toString();
    ownerId = owner.userId();
    academyId = owner.academyId();
    this.kind = kind;
    this.title = title;
    this.note = note;
    this.clientName = client;
    this.filename = filename;
    storageKey = key;
    byteSize = size;
    state = "PENDING";
    receivedAt = Instant.now();
  }
}
