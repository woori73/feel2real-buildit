package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CodiVaultDeviceRepository extends JpaRepository<CodiVaultDevice, String> {
  List<CodiVaultDevice> findByAcademyIdAndRevokedAtIsNullOrderByCreatedAtDesc(Long academyId);
  Optional<CodiVaultDevice> findByTokenHash(String tokenHash);
  Optional<CodiVaultDevice> findByTokenHashAndRevokedAtIsNull(String tokenHash);
  Optional<CodiVaultDevice> findByIdAndAcademyId(String id, Long academyId);
}
