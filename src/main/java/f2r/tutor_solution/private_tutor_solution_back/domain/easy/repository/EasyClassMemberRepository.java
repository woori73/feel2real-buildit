package f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyClassMember;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EasyClassMemberRepository extends JpaRepository<EasyClassMember, Long> {
  List<EasyClassMember> findAllByEasyClass_ClassIdOrderByMemberIdAsc(Long classId);

  List<EasyClassMember> findAllByEasyClass_ClassIdAndReleasedOnIsNull(Long classId);

  List<EasyClassMember> findAllByStudent_StudentIdAndReleasedOnIsNull(Long studentId);

  interface WithdrawnAssignment {
    Long getMemberId();
    Long getStudentId();
    String getStudentName();
    String getClassName();
  }

  @Query(value = """
      SELECT m.member_id AS memberId, s.student_id AS studentId,
             s.name AS studentName, c.name AS className
        FROM easy_class_members m
        JOIN easy_classes c ON c.class_id = m.class_id
        JOIN easy_students s ON s.student_id = m.student_id
       WHERE c.business_id = :businessId AND m.released_on IS NULL AND s.status = 'WITHDRAWN'
       ORDER BY m.member_id
      """, nativeQuery = true)
  List<WithdrawnAssignment> withdrawnAssignments(@Param("businessId") long businessId);

  @Modifying
  @Query(value = """
      UPDATE easy_class_members m
        JOIN easy_classes c ON c.class_id = m.class_id
        JOIN easy_students s ON s.student_id = m.student_id
         SET m.released_on = GREATEST(m.assigned_on, :day),
             m.release_reason = 'WITHDRAWN', m.updated_by = :actor
       WHERE m.member_id IN (:memberIds) AND c.business_id = :businessId
         AND m.released_on IS NULL AND s.status = 'WITHDRAWN'
      """, nativeQuery = true)
  int releaseWithdrawnAssignments(@Param("businessId") long businessId, @Param("memberIds") List<Long> memberIds,
      @Param("day") LocalDate day, @Param("actor") String actor);
}
