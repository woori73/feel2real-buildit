package f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyLedgerMerchantRule;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTxnDirection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EasyLedgerMerchantRuleRepository extends JpaRepository<EasyLedgerMerchantRule, Long> {

  java.util.List<EasyLedgerMerchantRule> findByBusinessIdAndDirectionAndMerchantKeyIn(
      Long businessId, EasyTxnDirection direction, java.util.Collection<String> keys);

  Optional<EasyLedgerMerchantRule> findByBusinessIdAndDirectionAndMerchantKeyAndTargetAndWeekday(
      Long businessId, EasyTxnDirection direction, String merchantKey, EasyLedgerMerchantRule.Target target, int weekday);

  default Optional<EasyLedgerMerchantRule> findByBusinessIdAndDirectionAndMerchantKey(
      Long businessId, EasyTxnDirection direction, String merchantKey) {
    return findByBusinessIdAndDirectionAndMerchantKeyAndTargetAndWeekday(
        businessId, direction, merchantKey, EasyLedgerMerchantRule.Target.MERCHANT, 0);
  }
}
