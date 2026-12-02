package f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTransaction;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTxnDirection;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyJournalStatus;
import jakarta.persistence.LockModeType;

public interface EasyTransactionRepository extends JpaRepository<EasyTransaction, Long> {
  Optional<EasyTransaction> findByTxnIdAndBusiness_BusinessId(Long txnId, Long businessId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<EasyTransaction> findLockedByTxnIdAndBusiness_BusinessId(
      Long txnId, Long businessId);

  List<EasyTransaction> findByBusiness_BusinessIdAndOccurredOnBetweenOrderByOccurredOnDescTxnIdDesc(
      Long businessId, LocalDate from, LocalDate to);

  List<EasyTransaction> findByOccurredOnBetweenOrderByOccurredOnDescTxnIdDesc(
      LocalDate from, LocalDate to);

  List<EasyTransaction> findTop10ByBusiness_BusinessIdInOrderByOccurredOnDescTxnIdDesc(
      List<Long> businessIds);

  List<EasyTransaction> findTop10ByOrderByOccurredOnDescTxnIdDesc();

  List<EasyTransaction> findByBusiness_BusinessIdAndFingerprintIsNotNull(Long businessId);

  List<EasyTransaction> findByFingerprintIsNotNull();

  @Query(value = "select txn_id from easy_transactions where business_id = :bid and fingerprint = :fingerprint for update",
      nativeQuery = true)
  List<Long> lockFingerprint(@Param("bid") Long businessId, @Param("fingerprint") String fingerprint);

  @Query("select t from EasyTransaction t where t.business.businessId = :bid and t.direction = :direction"
      + " and t.txnId <> :id and (t.ledgerMerchantKey = :merchant or (t.ledgerMerchantKey is null and t.counterparty = :label))"
      + " and ((t.ledgerAccountSelected = true and t.ledgerQuestion is null)"
      + " or (t.ledgerMerchantKey is null and (t.sourceKind is null or upper(t.sourceKind) = 'MANUAL')))"
      + " and exists (select 1 from EasyJournalEntry e where e.txn = t and e.status = :posted)")
  List<EasyTransaction> ledgerHistory(@Param("bid") Long businessId, @Param("direction") EasyTxnDirection direction,
      @Param("id") Long txnId, @Param("merchant") String merchant, @Param("label") String label,
      @Param("posted") EasyJournalStatus posted);

  @Query("select distinct e.txn.txnId from EasyJournalEntry e where e.business.businessId = :bid and e.status = :posted"
      + " and (e.txn.sourceKind is null or upper(e.txn.sourceKind) = 'MANUAL')")
  List<Long> postedManualTxnIds(@Param("bid") Long businessId, @Param("posted") EasyJournalStatus posted);

  @Query("select t from EasyTransaction t where t.business.businessId = :bid and t.occurredOn = :day"
      + " and t.direction = :direction and t.amount = :amount and t.txnId <> :id"
      + " and (t.sourceKind is null or upper(t.sourceKind) = 'MANUAL')"
      + " and exists (select 1 from EasyJournalEntry e where e.txn = t and e.status = :posted)")
  List<EasyTransaction> postedDirectMatches(@Param("bid") Long businessId, @Param("day") LocalDate day,
      @Param("direction") EasyTxnDirection direction, @Param("amount") long amount, @Param("id") Long txnId,
      @Param("posted") EasyJournalStatus posted);

  List<EasyTransaction> findByBusiness_BusinessIdAndLedgerQuestionIsNotNullAndOccurredOnBetweenOrderByOccurredOnAscTxnIdAsc(
      Long businessId, LocalDate from, LocalDate to, org.springframework.data.domain.Pageable limit);

  long countByBusiness_BusinessIdAndLedgerQuestionIsNotNullAndOccurredOnBetween(
      Long businessId, LocalDate from, LocalDate to);

  /**
   * Phase 5A.2: Find posted transactions for historical exact match recommendation.
   * Used to find consistent account usage for same merchant within a business.
   */
  List<EasyTransaction> findByBusiness_BusinessIdAndDirectionAndCounterparty(
      Long businessId, EasyTxnDirection direction, String counterparty);

  /**
   * 기간 안에 저장됐지만 아직 장부에 기입(유효 분개)되지 않은 거래: [건수, 금액 합계]. 손익 요약에 안 잡히는 거래를 알리려고 센다.
   */
  @Query("select count(t), coalesce(sum(t.amount), 0) from EasyTransaction t"
      + " where t.business.businessId = :bid and t.occurredOn between :from and :to"
      + " and not exists (select 1 from EasyJournalEntry e where e.txn = t and e.status = :posted)")
  List<Object[]> unpostedSummary(@Param("bid") Long businessId, @Param("from") LocalDate from,
      @Param("to") LocalDate to, @Param("posted") EasyJournalStatus posted);
}
