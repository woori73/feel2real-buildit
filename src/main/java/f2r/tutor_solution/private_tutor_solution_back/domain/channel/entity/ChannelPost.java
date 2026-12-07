package f2r.tutor_solution.private_tutor_solution_back.domain.channel.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 채널 하나에 올릴 영상 한 편. PREPARING(인강 제작 중) → REVIEW(미리보기 카드) → APPROVED(원장 「올려」 또는 자동 발행)
 * → PUBLISHING(인스타 처리 대기) → PUBLISHED. 실패는 FAILED, 버림은 DISCARDED.
 */
@Entity
@Table(name = "codi_channel_posts")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChannelPost {

  public enum Status { PREPARING, REVIEW, APPROVED, PUBLISHING, PUBLISHED, FAILED, DISCARDED }

  /** 문구를 누가 만들었나: Claude 초안 / 서버 기본 문안 / 원장이 고침. */
  public enum CopySource { CLAUDE, TEMPLATE, EDITED }

  public static final Set<Status> EDITABLE = EnumSet.of(Status.PREPARING, Status.REVIEW, Status.FAILED);

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "schedule_id")
  private Long scheduleId;

  @Column(name = "owner_user_id", nullable = false)
  private Long ownerUserId;

  @Enumerated(EnumType.STRING)
  @Column(name = "platform", nullable = false, length = 20)
  private ChannelPlatform platform;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private Status status;

  @Column(name = "planned_on")
  private LocalDate plannedOn;

  /** 홈페이지 게시 이벤트에서 온 게시물이면 그 eventId(같은 이벤트·채널은 한 번만). */
  @Column(name = "source_event_id", length = 100)
  private String sourceEventId;

  @Column(name = "episode_topic", length = 300)
  private String episodeTopic;

  @Column(name = "lecture_job_id", length = 36)
  private String lectureJobId;

  @Column(name = "video_file_id", length = 64)
  private String videoFileId;

  @Column(name = "title", length = 150)
  private String title;

  @Column(name = "description", columnDefinition = "TEXT")
  private String description;

  @Column(name = "hashtags", length = 600)
  private String hashtags;

  @Enumerated(EnumType.STRING)
  @Column(name = "copy_source", length = 20)
  private CopySource copySource;

  @Column(name = "note", length = 500)
  private String note;

  @Column(name = "media_token", length = 64)
  private String mediaToken;

  @Column(name = "container_id", length = 100)
  private String containerId;

  @Column(name = "external_id", length = 100)
  private String externalId;

  @Column(name = "external_url", length = 300)
  private String externalUrl;

  @Column(name = "publish_attempts", nullable = false)
  private int publishAttempts;

  @Column(name = "fail_reason", length = 500)
  private String failReason;

  @Column(name = "views")
  private Long views;

  @Column(name = "likes")
  private Long likes;

  @Column(name = "comments")
  private Long comments;

  @Column(name = "stats_at")
  private LocalDateTime statsAt;

  @Column(name = "approved_at")
  private LocalDateTime approvedAt;

  @Column(name = "published_at")
  private LocalDateTime publishedAt;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private LocalDateTime updatedAt;

  public static ChannelPost of(Long ownerUserId, Long scheduleId, ChannelPlatform platform, LocalDate plannedOn) {
    ChannelPost p = new ChannelPost();
    p.ownerUserId = ownerUserId;
    p.scheduleId = scheduleId;
    p.platform = platform;
    p.plannedOn = plannedOn;
    p.status = Status.PREPARING;
    return p;
  }

  public void fail(String reason) {
    status = Status.FAILED;
    failReason = reason == null ? "실패" : reason.length() > 500 ? reason.substring(0, 500) : reason;
  }

  @PrePersist
  void onCreate() {
    createdAt = ChannelTimes.now();
    updatedAt = createdAt;
  }

  @PreUpdate
  void onUpdate() {
    updatedAt = ChannelTimes.now();
  }
}
