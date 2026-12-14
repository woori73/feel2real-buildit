package f2r.tutor_solution.private_tutor_solution_back.domain.codivoice;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface CodiCallSummaryRepository extends JpaRepository<CodiCallSummary, Long> {
  boolean existsByConversationId(String conversationId);

  List<CodiCallSummary> findTop20ByAcademyIdOrderByReceivedAtDesc(Long academyId);
}
