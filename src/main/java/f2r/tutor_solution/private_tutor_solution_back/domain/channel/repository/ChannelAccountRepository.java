package f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelAccount;
import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPlatform;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChannelAccountRepository extends JpaRepository<ChannelAccount, Long> {
  Optional<ChannelAccount> findByOwnerUserIdAndPlatform(Long ownerUserId, ChannelPlatform platform);

  List<ChannelAccount> findByOwnerUserId(Long ownerUserId);
}
