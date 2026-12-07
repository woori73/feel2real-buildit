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
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 댓글 하나에 대한 답글 초안. 원장이 승인해야 게시한다. 댓글 작성자 이름은 저장하지 않는다. */
@Entity
@Table(name = "codi_channel_comment_replies")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChannelCommentReply {

  public enum Status { DRAFT, POSTED, DISCARDED, FAILED }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "post_id", nullable = false)
  private Long postId;

  @Column(name = "owner_user_id", nullable = false)
  private Long ownerUserId;

  @Enumerated(EnumType.STRING)
  @Column(name = "platform", nullable = false, length = 20)
  private ChannelPlatform platform;

  @Column(name = "comment_id", nullable = false, length = 100)
  private String commentId;

  @Column(name = "comment_text", nullable = false, length = 1000)
  private String commentText;

  @Column(name = "draft_reply", nullable = false, length = 1000)
  private String draftReply;

  @Enumerated(EnumType.STRING)
  @Column(name = "draft_source", nullable = false, length = 20)
  private ChannelPost.CopySource draftSource;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private Status status;

  @Column(name = "external_reply_id", length = 100)
  private String externalReplyId;

  @Column(name = "fail_reason", length = 500)
  private String failReason;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private LocalDateTime updatedAt;

  public static ChannelCommentReply draft(ChannelPost post, String commentId, String commentText, String reply,
      ChannelPost.CopySource source) {
    ChannelCommentReply r = new ChannelCommentReply();
    r.postId = post.getId();
    r.ownerUserId = post.getOwnerUserId();
    r.platform = post.getPlatform();
    r.commentId = commentId;
    r.commentText = clip(commentText, 1000);
    r.draftReply = clip(reply, 1000);
    r.draftSource = source;
    r.status = Status.DRAFT;
    return r;
  }

  static String clip(String s, int max) {
    if (s == null) return "";
    return s.length() > max ? s.substring(0, max) : s;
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
