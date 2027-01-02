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
      + " and (:imported = false or t.sourceKind is null or upper(t.sourceKind) = 'MANUAL')"
      + " and (t.ledgerQuestion is not null or exists (select 1 from EasyJournalEntry e where e.txn = t and e.status = :posted))")
  @Lock(LockModeType.PESSIMISTIC_READ)
  List<EasyTransaction> duplicateCandidates(@Param("bid") Long businessId, @Param("day") LocalDate day,
      @Param("direction") EasyTxnDirection direction, @Param("amount") long amount, @Param("id") Long txnId, @Param("imported") boolean imported,
      @Param("posted") EasyJournalStatus posted);

  /** 같은 날·방향·금액으로 이미 분개된 거래 수. 지금 빼려는 거래(removed)와 취소 거래는 세지 않는다. */
  @Query("select count(t) from EasyTransaction t where t.business.businessId = :bid and t.occurredOn = :day"
      + " and t.direction = :direction and t.amount = :amount and t.txnId not in :removed"
      + " and t.originalTxnId is null and coalesce(t.expenseReversal, false) = false"
      + " and exists (select 1 from EasyJournalEntry e where e.txn = t and e.status = :posted)")
  long countPostedSame(@Param("bid") Long businessId, @Param("day") LocalDate day,
      @Param("direction") EasyTxnDirection direction, @Param("amount") long amount,
      @Param("removed") java.util.Collection<Long> removed, @Param("posted") EasyJournalStatus posted);

  /** 고정 지출 짝짓기·예정 표시용 — 기간 안 같은 방향 거래. */
  List<EasyTransaction> findByBusiness_BusinessIdAndDirectionAndOccurredOnBetween(
      Long businessId, EasyTxnDirection direction, LocalDate from, LocalDate to);

  /** 날짜가 된 예정 거래(분개 대상). */
  List<EasyTransaction> findByLedgerScheduledTrueAndOccurredOnLessThanEqualOrderByTxnIdAsc(LocalDate day);

  List<EasyTransaction> findByBusiness_BusinessIdAndLedgerQuestionIsNotNullAndOccurredOnBetweenOrderByOccurredOnAscTxnIdAsc(
      Long businessId, LocalDate from, LocalDate to, org.springframework.data.domain.Pageable limit);

  long countByBusiness_BusinessIdAndOccurredOnBetween(Long businessId, LocalDate from, LocalDate to);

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

  /**
   * 장부에 들어온 카드 사용(지출) 거래의 마지막 저장 시각과 마지막 거래일. 직접 로그인 수집 기록이 없을 때 수집 상태 점검이 쓴다.
   * 원장이 카드사 파일을 내려받아 넣거나 대화로 등록한 경우도 「자료가 들어왔다」로 본다(2026-12-02: 12/1 신한·국민 자료가 출처 없이 저장돼 빠졌다).
   */
  @org.springframework.data.jpa.repository.Query("""
      select max(t.createdAt), max(t.occurredOn) from EasyTransaction t
      where t.business.businessId = :businessId and t.occurredOn <= :today
        and t.direction = f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTxnDirection.EXPENSE
        and (t.evidenceType = f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyEvidenceType.CREDIT_CARD
             or t.payMethod like '%카드%')
      """)
  List<Object[]> latestImportedCardPurchase(@org.springframework.data.repository.query.Param("businessId") Long businessId,
      @org.springframework.data.repository.query.Param("today") LocalDate today);

  /** 장부에 들어온 은행 계좌 거래(입출금)의 마지막 저장 시각과 마지막 거래일. 원장 지시 2026-12-02: 은행 자료도 수집 상태에 반영. */
  @org.springframework.data.jpa.repository.Query("""
      select max(t.createdAt), max(t.occurredOn) from EasyTransaction t
      where t.business.businessId = :businessId and t.occurredOn <= :today
        and (t.payMethod like '%계좌%' or t.payMethod like '%이체%' or t.payMethod like '%은행%')
      """)
  List<Object[]> latestImportedBankAccount(@org.springframework.data.repository.query.Param("businessId") Long businessId,
      @org.springframework.data.repository.query.Param("today") LocalDate today);
}
