package f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelPost;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChannelPostRepository extends JpaRepository<ChannelPost, Long> {
  List<ChannelPost> findByStatusIn(Collection<ChannelPost.Status> statuses);

  List<ChannelPost> findTop50ByOwnerUserIdOrderByIdDesc(Long ownerUserId);

  List<ChannelPost> findTop50ByOwnerUserIdAndStatusOrderByIdDesc(Long ownerUserId, ChannelPost.Status status);

  List<ChannelPost> findTop20ByScheduleIdOrderByIdDesc(Long scheduleId);

  List<ChannelPost> findByStatusAndPublishedAtAfter(ChannelPost.Status status, LocalDateTime after);

  Optional<ChannelPost> findByMediaToken(String mediaToken);

  List<ChannelPost> findBySourceEventIdAndOwnerUserId(String sourceEventId, Long ownerUserId);
}
