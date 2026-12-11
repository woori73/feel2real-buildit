package f2r.tutor_solution.private_tutor_solution_back.domain.codidevice;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** 학원 기기 한 대(codi_academy_devices). 비밀값은 없고 금고 항목 이름만 둔다. */
@Entity
@Table(name = "codi_academy_devices")
class CodiAcademyDevice {
  @Id
  @Column(length = 36)
  String id;

  long academyId;
  String name;
  String kind;
  String makerModel;
  String location;
  LocalDate installedOn;
  LocalDate warrantyUntil;
  String serviceContact;
  String contractNote;
  String usageNote;

  @Column(columnDefinition = "TEXT")
  String troubleshootingNote;

  String vaultItemName;
  /** 코디 자료함 id JSON 배열. */
  String attachmentIds;

  /** 칸별 출처 JSON 배열. */
  @Column(columnDefinition = "TEXT")
  String sources;

  long createdBy;
  Instant createdAt;
  Instant updatedAt;
}

interface CodiAcademyDeviceRepository extends JpaRepository<CodiAcademyDevice, String> {
  List<CodiAcademyDevice> findByAcademyIdOrderByNameAscIdAsc(long academyId);

  Optional<CodiAcademyDevice> findByIdAndAcademyId(String id, long academyId);

  long countByAcademyId(long academyId);
}
