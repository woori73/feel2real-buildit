package f2r.tutor_solution.private_tutor_solution_back.domain.inbox;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "codi_inbox_addresses")
class InboxAddress {
  @Id Long academyId;
  Long ownerId;
  String localPart;
  LocalDate quotaDay;
  int messagesToday;
}
