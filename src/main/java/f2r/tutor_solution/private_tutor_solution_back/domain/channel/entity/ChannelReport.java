package f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 주 1회 채널 보고(조회수·좋아요·댓글 요약). 코디가 다음 대화에서 먼저 보여 준다. */
@Entity
@Table(name = "codi_channel_reports")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChannelReport {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "owner_user_id", nullable = false)
  private Long ownerUserId;

  @Column(name = "week_start", nullable = false)
  private LocalDate weekStart;

  @Column(name = "summary_text", nullable = false, columnDefinition = "TEXT")
  private String summaryText;

  @Column(name = "summary_json", nullable = false, columnDefinition = "TEXT")
  private String summaryJson;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  public static ChannelReport of(Long ownerUserId, LocalDate weekStart, String text, String json) {
    ChannelReport r = new ChannelReport();
    r.ownerUserId = ownerUserId;
    r.weekStart = weekStart;
    r.summaryText = text;
    r.summaryJson = json;
    return r;
  }

  @PrePersist
  void onCreate() {
    createdAt = ChannelTimes.now();
  }
}
