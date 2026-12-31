package f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyCollectionRawRecord;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EasyCollectionRawRecordRepository
    extends JpaRepository<EasyCollectionRawRecord, Long> {

  Optional<EasyCollectionRawRecord> findByDedupeKey(String dedupeKey);

  List<EasyCollectionRawRecord> findAllByRun_RunIdOrderByRawIdAsc(Long runId);

  /** 화면 표시용: 실행의 첫 원본 1건(직접 로그인 수집의 기관 코드를 읽는다). */
  Optional<EasyCollectionRawRecord> findFirstByRun_RunIdOrderByRawIdAsc(Long runId);

  /** 연결의 가장 최근 원본 1건. 마지막 실행이 전부 중복이라 원본이 없어도 기관·자료 종류를 읽는다. */
  Optional<EasyCollectionRawRecord> findFirstByConnection_ConnectionIdOrderByRawIdDesc(Long connectionId);

  List<EasyCollectionRawRecord>
      findByBusiness_BusinessIdAndSourceOccurredOnBetweenOrderByRawIdDesc(
          Long businessId, LocalDate from, LocalDate to);

  /** 이 연결로 들어온 원본 거래 중 가장 늦은 거래일(수집이 어디까지 되었는지 보여 줄 때 쓴다). 없으면 null. */
  @org.springframework.data.jpa.repository.Query(
      "select max(r.sourceOccurredOn) from EasyCollectionRawRecord r where r.connection.connectionId = :connectionId and r.sourceOccurredOn <= :today")
  LocalDate findLatestOccurredOn(
      @org.springframework.data.repository.query.Param("connectionId") Long connectionId,
      @org.springframework.data.repository.query.Param("today") LocalDate today);

  /** 기간 안 원본의 장부 거래 id·상태·원문. 장부 거래가 어느 승인번호로 들어왔는지 확인할 때 쓴다. */
  @org.springframework.data.jpa.repository.Query("""
      select t.txnId as txnId, r.status as status, r.rawPayload as rawPayload
      from EasyCollectionRawRecord r
      left join EasyImportRow i on i.rowId = r.importRowId
      left join i.createdTxn t
      where r.business.businessId = :businessId and r.sourceOccurredOn between :from and :to
      order by r.rawId
      """)
  List<CollectedOrigin> findCollectedOrigins(
      @org.springframework.data.repository.query.Param("businessId") Long businessId,
      @org.springframework.data.repository.query.Param("from") LocalDate from,
      @org.springframework.data.repository.query.Param("to") LocalDate to);

  /** {@link #findCollectedOrigins} 한 줄. */
  interface CollectedOrigin {
    Long getTxnId();

    f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyCollectionRawStatus getStatus();

    String getRawPayload();
  }
}
