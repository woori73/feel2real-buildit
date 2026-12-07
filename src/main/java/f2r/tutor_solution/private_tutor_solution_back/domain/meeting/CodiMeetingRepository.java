package f2r.tutor_solution.private_tutor_solution_back.domain.meeting;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CodiMeetingRepository extends JpaRepository<CodiMeeting, String> {
  List<CodiMeeting> findTop50ByHostUserIdOrGuestUserIdOrderByStartsAtDesc(Long hostUserId, Long guestUserId);

  Optional<CodiMeeting> findByHostToken(String token);

  Optional<CodiMeeting> findByGuestToken(String token);
}
