package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 원장용 앱 알림을 켠 휴대폰(V1273). 학원마다 한 줄. */
@Entity
@Table(name = "teacher_app_push")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TeacherAppPushTarget {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "push_id")
  private Long pushId;

  @Column(name = "user_id", nullable = false)
  private Long userId;

  @Column(name = "business_id", nullable = false)
  private Long businessId;

  @Column(name = "endpoint", nullable = false, length = 1000)
  private String endpoint;

  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(name = "endpoint_hash", nullable = false, length = 64)
  private String endpointHash;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  /** 마지막으로 알린 새 기능 소식(V1276). */
  @Column(name = "news_id", length = 40)
  private String newsId;

  @Column(name = "news_shown_at")
  private LocalDateTime newsShownAt;

  void newsTold(String id) {
    newsId = id;
    newsShownAt = null;
  }

  void newsShown(LocalDateTime at) { newsShownAt = at; }

  TeacherAppPushTarget(Long userId, Long businessId, String endpoint, String endpointHash, LocalDateTime now) {
    this.userId = userId;
    this.businessId = businessId;
    this.endpoint = endpoint;
    this.endpointHash = endpointHash;
    this.createdAt = now;
  }
}
