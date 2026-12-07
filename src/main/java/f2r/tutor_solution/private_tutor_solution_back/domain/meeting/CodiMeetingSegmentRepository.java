package f2r.tutor_solution.private_tutor_solution_back.domain.meeting;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CodiMeetingSegmentRepository extends JpaRepository<CodiMeetingSegment, Long> {
  List<CodiMeetingSegment> findByMeetingIdOrderBySpokenAtAscIdAsc(String meetingId);
}
