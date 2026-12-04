package f2r.tutor_solution.private_tutor_solution_back.domain.govsupport;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GovSupportCollectionRunRepository extends JpaRepository<GovSupportCollectionRun, Long> {

  Optional<GovSupportCollectionRun> findFirstByOrderByStartedAtDescIdDesc();
}
