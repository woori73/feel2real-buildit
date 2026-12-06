package f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EasyBusinessRepository extends JpaRepository<EasyBusiness, Long> {
  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @org.springframework.data.jpa.repository.Query("select b from EasyBusiness b where b.businessId = :id")
  java.util.Optional<EasyBusiness> lockById(@org.springframework.data.repository.query.Param("id") Long id);

  java.util.Optional<EasyBusiness> findByCode(String code);

  List<EasyBusiness> findAllByActiveTrueOrderBySortOrderAsc();
}
