package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** V1202 학원 전용 코디 기록 표의 Entity 모음. 쓰기·집계는 {@link StudentCodiUsage}가 JDBC로 한다(스키마 검증용 매핑). */
final class StudentCodiRecords {
  private StudentCodiRecords() {}

  /** 기능 사용 한 건(student_codi_events). 대화 원문·사진은 넣지 않는다. */
  @Entity(name = "StudentCodiEvent")
  @Table(name = "student_codi_events")
  @Getter
  @NoArgsConstructor(access = AccessLevel.PROTECTED)
  static class Event {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "event_id") private Long eventId;
    @Column(name = "business_id", nullable = false) private Long businessId;
    @Column(name = "anon_id", nullable = false, length = 16) private String anonId;
    @Column(name = "grade") private Integer grade;
    @Column(name = "feature", nullable = false, length = 32) private String feature;
    @Column(name = "channel", length = 10) private String channel;
    @Column(name = "outcome", nullable = false, length = 10) private String outcome;
    @Column(name = "latency_ms", nullable = false) private int latencyMs;
    @Column(name = "input_tokens", nullable = false) private int inputTokens;
    @Column(name = "output_tokens", nullable = false) private int outputTokens;
    @Column(name = "cache_read_tokens", nullable = false) private int cacheReadTokens;
    @Column(name = "cost_milliwon", nullable = false) private long costMilliwon;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt;
  }

  @Embeddable
  @EqualsAndHashCode
  @Getter
  @NoArgsConstructor(access = AccessLevel.PROTECTED)
  static class WeekKey implements Serializable {
    @Column(name = "business_id") private Long businessId;
    @Column(name = "week_start") private LocalDate weekStart;
    @Column(name = "feature", length = 32) private String feature;
  }

  /** 주간 집계(student_codi_usage_weekly). 원본을 지워도 남는다. */
  @Entity(name = "StudentCodiWeeklyUsage")
  @Table(name = "student_codi_usage_weekly")
  @Getter
  @NoArgsConstructor(access = AccessLevel.PROTECTED)
  static class WeeklyUsage {
    @EmbeddedId private WeekKey key;
    @Column(name = "uses", nullable = false) private int uses;
    @Column(name = "fails", nullable = false) private int fails;
    @Column(name = "abandons", nullable = false) private int abandons;
    @Column(name = "latency_ms_total", nullable = false) private long latencyMsTotal;
    @Column(name = "cost_milliwon_total", nullable = false) private long costMilliwonTotal;
  }

  /** 함께 만들기 기여(student_codi_contributions). */
  @Entity(name = "StudentCodiContribution")
  @Table(name = "student_codi_contributions")
  @Getter
  @NoArgsConstructor(access = AccessLevel.PROTECTED)
  static class Contribution {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(name = "contribution_id") private Long contributionId;
    @Column(name = "business_id", nullable = false) private Long businessId;
    @Column(name = "anon_id", nullable = false, length = 16) private String anonId;
    @Column(name = "grade") private Integer grade;
    @Column(name = "kind", nullable = false, length = 12) private String kind;
    @Column(name = "summary", nullable = false, length = 200) private String summary;
    @Column(name = "rating") private Integer rating;
    @Column(name = "status", nullable = false, length = 10) private String status;
    @Column(name = "feature_key", length = 32) private String featureKey;
    @Column(name = "release_ref", length = 60) private String releaseRef;
    @Column(name = "reflected_on") private LocalDate reflectedOn;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt;
  }

  @Embeddable
  @EqualsAndHashCode
  @Getter
  @NoArgsConstructor(access = AccessLevel.PROTECTED)
  static class VoteKey implements Serializable {
    @Column(name = "business_id") private Long businessId;
    @Column(name = "week_start") private LocalDate weekStart;
    @Column(name = "anon_id", length = 16) private String anonId;
    @Column(name = "candidate_key", length = 48) private String candidateKey;
  }

  /** 주간 개선 후보 투표(student_codi_votes). 학생 1명은 후보마다 한 표. */
  @Entity(name = "StudentCodiVote")
  @Table(name = "student_codi_votes")
  @Getter
  @NoArgsConstructor(access = AccessLevel.PROTECTED)
  static class Vote {
    @EmbeddedId private VoteKey key;
    @Column(name = "created_at", nullable = false) private LocalDateTime createdAt;
  }
}
