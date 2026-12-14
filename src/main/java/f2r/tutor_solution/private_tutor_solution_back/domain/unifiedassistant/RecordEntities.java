package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "codi_plan_forms")
class PlanForm {
  @Id String id;
  long ownerId, academyId, businessId;

  @Lob
  @Column(columnDefinition = "LONGBLOB")
  byte[] template;

  int revision;
  String seriesKey;
  Instant uploaded;
  boolean confirmed;

  @Column(columnDefinition = "LONGTEXT")
  String profileJson;
}

@Entity
@Table(name = "codi_plan_versions")
class PlanVersion {
  @Id String id;
  String formId;
  int revision;

  @Column(columnDefinition = "LONGTEXT")
  String changesJson;

  @Column(columnDefinition = "LONGTEXT")
  String evidenceJson;
}

@Entity
@Table(name = "codi_record_jobs")
class RecordJob {
  @Id String id;
  long ownerId, academyId, businessId, mediaBytes;
  String formId, format, phase, leaseId, uploadId;
  int formRevision;
  Instant consentAt, nextPoll, seenAt;

  @Column(columnDefinition = "LONGTEXT")
  String reportJson;

  Integer appliedRevision;

  String prefix() {
    return "meeting/" + businessId + "/" + ownerId + "/" + id + "/";
  }

  String inputKey() {
    return prefix() + "source." + format;
  }

  String outputKey() {
    return prefix() + "transcript.json";
  }

  String jobName() {
    return "codi-record-" + id;
  }
}
