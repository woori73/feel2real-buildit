package f2r.tutor_solution.private_tutor_solution_back.domain.govsupport;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 기업마당 등 공식 출처에서 받은 정부 지원 공고 한 건. 사용자가 만들지 않고 수집 스케줄만 쓰고 지운다. */
@Entity
@Table(name = "gov_support_announcements",
    uniqueConstraints = @UniqueConstraint(name = "uk_gov_support_source_external", columnNames = {"source", "external_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GovSupportAnnouncement {

  public static final String SOURCE_BIZINFO = "BIZINFO";

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 20)
  private String source;

  @Column(name = "external_id", nullable = false, length = 100)
  private String externalId;

  @Column(nullable = false, length = 500)
  private String title;

  @Column(length = 1000)
  private String url;

  @Column(length = 200)
  private String ministry;

  @Column(length = 200)
  private String agency;

  @Column(name = "apply_period_text", length = 200)
  private String applyPeriodText;

  @Column(name = "apply_end_date")
  private LocalDate applyEndDate;

  @Column(name = "target_text", length = 500)
  private String targetText;

  @Column(name = "summary_text", columnDefinition = "TEXT")
  private String summaryText;

  @Column(length = 100)
  private String field;

  @Column(length = 1000)
  private String hashtags;

  @Column(name = "posted_at")
  private LocalDateTime postedAt;

  @Column(name = "matched_profiles", length = 50)
  private String matchedProfiles;

  @Column(name = "match_keywords", length = 500)
  private String matchKeywords;

  @Column(name = "first_seen_at", nullable = false)
  private LocalDateTime firstSeenAt;

  @Column(name = "last_seen_at", nullable = false)
  private LocalDateTime lastSeenAt;

  public GovSupportAnnouncement(String source, BizinfoParser.Notice notice, GovSupportMatcher.Match match,
      LocalDateTime now) {
    this.source = source;
    this.externalId = notice.externalId();
    this.firstSeenAt = now;
    refresh(notice, match, now);
  }

  /** 같은 공고가 다시 오면 본문 필드와 last_seen_at만 갱신한다(first_seen_at은 그대로). */
  public void refresh(BizinfoParser.Notice notice, GovSupportMatcher.Match match, LocalDateTime now) {
    this.title = cut(notice.title(), 500);
    this.url = cut(notice.url(), 1000);
    this.ministry = cut(notice.ministry(), 200);
    this.agency = cut(notice.agency(), 200);
    this.applyPeriodText = cut(notice.applyPeriodText(), 200);
    this.applyEndDate = notice.applyEndDate();
    this.targetText = cut(notice.targetText(), 500);
    this.summaryText = notice.summaryText();
    this.field = cut(notice.field(), 100);
    this.hashtags = cut(notice.hashtags(), 1000);
    this.postedAt = notice.postedAt();
    this.matchedProfiles = match.profiles().isEmpty() ? null : String.join(",", match.profiles());
    this.matchKeywords = match.keywords().isEmpty() ? null : cut(String.join(",", match.keywords()), 500);
    this.lastSeenAt = now;
  }

  static String cut(String value, int max) {
    return value == null || value.length() <= max ? value : value.substring(0, max);
  }
}
