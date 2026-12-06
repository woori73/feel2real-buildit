package f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "easy_tax_files")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EasyTaxFile {

  @Id
  private String fileId;
  private Long businessId;
  private String filename;
  private String storageKey;
  private long sizeBytes;
  private Instant createdAt;

  public EasyTaxFile(String fileId, Long businessId, String filename, String storageKey, long sizeBytes, Instant createdAt) {
    this.fileId = fileId;
    this.businessId = businessId;
    this.filename = filename;
    this.storageKey = storageKey;
    this.sizeBytes = sizeBytes;
    this.createdAt = createdAt;
  }
}
