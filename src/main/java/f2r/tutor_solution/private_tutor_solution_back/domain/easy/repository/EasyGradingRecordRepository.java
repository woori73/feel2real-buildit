package f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyGradingRecord;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EasyGradingRecordRepository extends JpaRepository<EasyGradingRecord, Long> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select g from EasyGradingRecord g where g.business.businessId = :businessId and g.gradingId = :gradingId")
  Optional<EasyGradingRecord> lockResult(@Param("businessId") Long businessId, @Param("gradingId") Long gradingId);

  List<EasyGradingRecord> findByBusiness_BusinessIdAndStudent_StudentIdOrderByGradedOnDescGradingIdDesc(
      Long businessId, Long studentId);

  List<EasyGradingRecord> findByLessonRecord_LessonRecordId(Long lessonRecordId);

  List<EasyGradingRecord> findByBusiness_BusinessIdAndStatusOrderByGradedOnDescGradingIdDesc(Long businessId, String status);
}
