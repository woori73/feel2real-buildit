package f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyCollectionRawStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyImportRow;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyImportRowStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EasyImportRowRepository extends JpaRepository<EasyImportRow, Long> {
  List<EasyImportRow> findByBatch_BatchIdOrderByRowNoAsc(Long batchId);

  List<EasyImportRow> findByBatch_BatchIdAndStatusOrderByRowNoAsc(
      Long batchId, EasyImportRowStatus status);

  List<EasyImportRow> findByBatch_BatchIdAndRowIdIn(Long batchId, List<Long> rowIds);

  List<EasyImportRow> findByCreatedTxn_TxnIdAndStatus(Long txnId, EasyImportRowStatus status);

  @Query("""
      select raw.dedupeKey from EasyCollectionRawRecord raw
      where raw.importRowId = :rowId and raw.status = :status
      """)
  List<String> findCollectionDedupeKeys(
      @Param("rowId") Long rowId,
      @Param("status") EasyCollectionRawStatus status);

  long countByBatch_BatchIdAndStatus(Long batchId, EasyImportRowStatus status);
}
