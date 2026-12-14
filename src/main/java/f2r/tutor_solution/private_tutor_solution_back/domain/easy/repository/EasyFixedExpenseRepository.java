package f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyFixedExpense;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EasyFixedExpenseRepository extends JpaRepository<EasyFixedExpense, Long> {

  List<EasyFixedExpense> findByBusinessIdOrderByDayOfMonthAscFixedExpenseIdAsc(Long businessId);

  Optional<EasyFixedExpense> findByFixedExpenseIdAndBusinessId(Long fixedExpenseId, Long businessId);
}
