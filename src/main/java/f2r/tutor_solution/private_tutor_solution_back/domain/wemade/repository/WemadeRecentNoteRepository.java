package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.entity.WemadeRecentNote;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WemadeRecentNoteRepository extends JpaRepository<WemadeRecentNote, Long> {
  Optional<WemadeRecentNote> findByContentHash(String contentHash);

  List<WemadeRecentNote> findTop20ByStatusOrderByIdDesc(String status);

  List<WemadeRecentNote> findTop20ByStatusOrderByPublishedAtDesc(String status);
}
