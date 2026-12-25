package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface CoordIdentityRepository extends Repository<EasyStudent, Long> {
  java.util.Optional<EasyStudent> findById(Long id);
  /** 회원 학생(MEMBER)은 학원 학생이 아니라 이름으로 찾지 않는다. */
  @Query("select s from EasyStudent s where s.name = ?1 and s.status <> f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus.MEMBER order by s.studentId")
  List<EasyStudent> findByNameOrderByStudentIdAsc(String name);

  interface Row {
    Long getStudentId();
    String getClassName();
  }

  String BUSINESS_LINKS = """
      links AS (
        SELECT m.student_id, c.business_id FROM easy_class_members m
          JOIN wanted w ON w.student_id=m.student_id JOIN easy_classes c ON c.class_id=m.class_id
        UNION ALL SELECT t.student_id,t.business_id FROM easy_tuition_payments t JOIN wanted w ON w.student_id=t.student_id
        UNION ALL SELECT a.student_id,a.business_id FROM easy_attendance_events a JOIN wanted w ON w.student_id=a.student_id
        UNION ALL SELECT s.student_id,s.business_id FROM easy_student_weekday_schedules s JOIN wanted w ON w.student_id=s.student_id
        UNION ALL SELECT l.student_id,l.business_id FROM easy_lesson_records l JOIN wanted w ON w.student_id=l.student_id
        UNION ALL SELECT g.student_id,g.business_id FROM easy_grading_records g JOIN wanted w ON w.student_id=g.student_id
        UNION ALL SELECT n.student_id,n.business_id FROM easy_student_weakness_notes n JOIN wanted w ON w.student_id=n.student_id
        UNION ALL SELECT x.student_id,x.business_id FROM easy_worksheet_assignments x JOIN wanted w ON w.student_id=x.student_id
        UNION ALL SELECT e.student_id,e.business_id FROM enrolled_signup_approvals e JOIN wanted w ON w.student_id=e.student_id
        UNION ALL SELECT a.student_id,a.business_id FROM student_app_codes a JOIN wanted w ON w.student_id=a.student_id
        UNION ALL SELECT a.student_id,a.business_id FROM student_exam_assignments a JOIN wanted w ON w.student_id=a.student_id
        UNION ALL SELECT r.student_id,r.business_id FROM student_exam_results r JOIN wanted w ON w.student_id=r.student_id
      )
      """;

  // EASY keeps a shared student master. A student with no business record can still receive a first record.
  @Query(value = """
      WITH wanted AS (SELECT student_id FROM easy_students WHERE student_id IN (:ids)),
      """ + BUSINESS_LINKS + """
      ,
      active_classes AS (
        SELECT m.student_id,c.name FROM easy_class_members m JOIN wanted w ON w.student_id=m.student_id
          JOIN easy_classes c ON c.class_id=m.class_id
          WHERE c.business_id=:businessId AND c.status='ACTIVE' AND m.released_on IS NULL
      )
      SELECT DISTINCT w.student_id AS studentId, c.name AS className
      FROM wanted w LEFT JOIN active_classes c ON c.student_id=w.student_id
      WHERE EXISTS (SELECT 1 FROM links b WHERE b.student_id=w.student_id AND b.business_id=:businessId)
         OR (:includeUnassigned = true AND NOT EXISTS (SELECT 1 FROM links b WHERE b.student_id=w.student_id))
      """, nativeQuery = true)
  List<Row> rows(@Param("businessId") Long businessId, @Param("ids") Collection<Long> ids,
      @Param("includeUnassigned") boolean includeUnassigned);

  /** 이 학생에 기록(반·수납·출결·학생부·배정 등)이 있는 모든 사업체. 학생 원부는 학원 사이에 공유된다. */
  @Query(value = """
      WITH wanted AS (SELECT student_id FROM easy_students WHERE student_id = :studentId),
      """ + BUSINESS_LINKS + """
      SELECT DISTINCT business_id FROM links
      """, nativeQuery = true)
  List<Long> linkedBusinessIds(@Param("studentId") Long studentId);

  @Query(value = """
      WITH wanted AS (SELECT student_id FROM easy_students),
      """ + BUSINESS_LINKS + """
      SELECT DISTINCT s.name FROM easy_students s JOIN links l ON l.student_id=s.student_id WHERE l.business_id=:bid
      """, nativeQuery = true)
  List<String> linkedNames(@Param("bid") long businessId);

  interface SetupCounts {
    long getEnrolled();
    long getUnassigned();
    long getNoFee();
    long getClasses();
    long getBills();
  }

  @Query(value = """
      WITH wanted AS (SELECT student_id FROM easy_students WHERE status='ENROLLED'),
      """ + BUSINESS_LINKS + """
      , assigned AS (
        SELECT DISTINCT m.student_id FROM easy_class_members m JOIN easy_classes c ON c.class_id=m.class_id
        WHERE c.business_id=:bid AND c.status='ACTIVE' AND m.released_on IS NULL
      )
      SELECT COUNT(*) AS enrolled, COUNT(*)-COUNT(a.student_id) AS unassigned,
             COUNT(*)-COUNT(s.monthly_fee) AS noFee,
             (SELECT COUNT(*) FROM easy_classes WHERE business_id=:bid AND status='ACTIVE') AS classes,
             (SELECT COUNT(*) FROM easy_tuition_payments WHERE business_id=:bid AND target_month=:month) AS bills
      FROM (SELECT DISTINCT student_id FROM links WHERE business_id=:bid) b
      JOIN easy_students s ON s.student_id=b.student_id LEFT JOIN assigned a ON a.student_id=b.student_id
      """, nativeQuery = true)
  SetupCounts setupCounts(@Param("bid") long businessId, @Param("month") String month);

  @Query(value = """
      WITH wanted AS (SELECT student_id FROM easy_students WHERE status='ENROLLED'),
      """ + BUSINESS_LINKS + """
      SELECT DISTINCT student_id FROM links WHERE business_id=:bid
      """, nativeQuery = true)
  List<Long> enrolledIds(@Param("bid") long businessId);

  @Query(value = """
      WITH wanted AS (SELECT student_id FROM easy_students WHERE student_id=:id),
      """ + BUSINESS_LINKS + """
      SELECT DISTINCT business_id FROM links
      """, nativeQuery = true)
  List<Long> studentBusinesses(@Param("id") long studentId);

  interface MonthlyRow {
    Long getStudentId();
    String getName();
    Long getFee();
    Long getPaymentId();
    Long getBilledAmount();
    Long getBalance();
    Number getHasLink();
  }

  @Query(value = """
      WITH wanted AS (SELECT student_id FROM easy_students
                      WHERE status='ENROLLED' AND (:studentId IS NULL OR student_id=:studentId)),
      """ + BUSINESS_LINKS + """
      SELECT s.student_id AS studentId,s.name,s.monthly_fee AS fee,p.payment_id AS paymentId,
             p.billed_amount AS billedAmount, GREATEST(p.billed_amount-p.paid_amount,0) AS balance,
             EXISTS(SELECT 1 FROM easy_tuition_bill_links l WHERE l.payment_id=p.payment_id
                    AND l.status='ACTIVE' AND l.expires_at>:now
                    AND CAST(l.bank_name AS BINARY) = CAST((CASE WHEN eb.pending_billing_effective_at <= :now
                         THEN eb.pending_billing_bank_name ELSE eb.billing_bank_name END) AS BINARY)
                    AND REPLACE(l.bank_account_no, '-', '') = REPLACE((CASE WHEN eb.pending_billing_effective_at <= :now
                         THEN eb.pending_billing_account_no ELSE eb.billing_account_no END), '-', '')
                    AND CAST(l.bank_account_holder AS BINARY) = CAST((CASE WHEN eb.pending_billing_effective_at <= :now
                         THEN eb.pending_billing_account_holder ELSE eb.billing_account_holder END) AS BINARY)) AS hasLink
      FROM easy_students s JOIN (SELECT DISTINCT student_id FROM links WHERE business_id=:bid) b
        ON s.student_id=b.student_id
      JOIN easy_businesses eb ON eb.business_id=:bid
      LEFT JOIN easy_tuition_payments p ON p.business_id=:bid AND p.student_id=s.student_id AND p.target_month=:month
      ORDER BY s.student_id LIMIT 301
      """, nativeQuery = true)
  List<MonthlyRow> monthlyRoster(@Param("bid") long bid, @Param("month") String month,
      @Param("now") java.time.LocalDateTime now, @Param("studentId") Long studentId);

  default List<MonthlyRow> monthlyRoster(long bid, String month, java.time.LocalDateTime now) {
    return monthlyRoster(bid, month, now, null);
  }

  default List<Row> rows(Long businessId, Collection<Long> ids) {
    return rows(businessId, ids, true);
  }
}
