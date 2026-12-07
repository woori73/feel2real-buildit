package f2r.tutor_solution.private_tutor_solution_back.domain.channel.repository;

import f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity.ChannelCommentReply;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChannelCommentReplyRepository extends JpaRepository<ChannelCommentReply, Long> {
  boolean existsByPostIdAndCommentId(Long postId, String commentId);

  List<ChannelCommentReply> findTop50ByOwnerUserIdAndStatusOrderByIdDesc(Long ownerUserId, ChannelCommentReply.Status status);
}
