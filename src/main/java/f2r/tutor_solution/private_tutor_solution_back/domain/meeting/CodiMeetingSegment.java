package f2r.tutor_solution.private_tutor_solution_back.domain.meeting;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;

/** 받아쓰기 한 줄(확정된 결과만). speaker = HOST/GUEST. */
@Entity
@Table(name = "codi_meeting_segments")
@Getter
public class CodiMeetingSegment {
  @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
  private String meetingId;
  private String speaker;
  private String text;
  private Instant spokenAt;

  protected CodiMeetingSegment() {}

  CodiMeetingSegment(String meetingId, String speaker, String text, Instant spokenAt) {
    this.meetingId = meetingId;
    this.speaker = speaker;
    this.text = text;
    this.spokenAt = spokenAt;
  }
}
