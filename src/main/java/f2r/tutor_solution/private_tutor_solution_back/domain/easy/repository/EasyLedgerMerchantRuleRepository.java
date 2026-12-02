package f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyLedgerMerchantRule;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTxnDirection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EasyLedgerMerchantRuleRepository extends JpaRepository<EasyLedgerMerchantRule, Long> {

  Optional<EasyLedgerMerchantRule> findByBusinessIdAndDirectionAndMerchantKey(
      Long businessId, EasyTxnDirection direction, String merchantKey);
}
