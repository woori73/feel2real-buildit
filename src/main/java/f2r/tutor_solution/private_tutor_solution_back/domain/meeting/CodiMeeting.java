package f2r.tutor_solution.private_tutor_solution_back.domain.meeting;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;

/** 화상 만남 한 건. 두 참여자(HOST·GUEST)가 각자 토큰 링크로 들어온다. 원문 받아쓰기는 {@link CodiMeetingSegment}. */
@Entity
@Table(name = "codi_meetings")
@Getter
public class CodiMeeting {
  public enum Purpose { LESSON, MENTORING }
  public enum Status { SCHEDULED, RECORDING, DECLINED, ENDED, SUMMARIZED }
  public enum Role { HOST, GUEST }

  @Id private String id;
  private Long hostUserId;
  private Long businessId;
  private Long studentId;
  private Long guestUserId;
  @Enumerated(EnumType.STRING) private Purpose purpose;
  private String title;
  private String hostLabel;
  private String guestLabel;
  private Instant startsAt;
  private String meetUri;
  private String meetSpace;
  private String hostToken;
  private String guestToken;
  private String hostConsent;
  private String guestConsent;
  @Enumerated(EnumType.STRING) private Status status;
  private String transcriptSource;
  @Column(columnDefinition = "MEDIUMTEXT") private String summaryJson;
  private Long lessonRecordId;
  private Instant createdAt;
  private Instant endedAt;

  protected CodiMeeting() {}

  CodiMeeting(Long hostUserId, Long businessId, Long studentId, Long guestUserId, Purpose purpose, String title,
      String hostLabel, String guestLabel, Instant startsAt, String meetUri, String meetSpace,
      String hostToken, String guestToken, Instant now) {
    this.id = UUID.randomUUID().toString();
    this.hostUserId = hostUserId;
    this.businessId = businessId;
    this.studentId = studentId;
    this.guestUserId = guestUserId;
    this.purpose = purpose;
    this.title = title;
    this.hostLabel = hostLabel;
    this.guestLabel = guestLabel;
    this.startsAt = startsAt;
    this.meetUri = meetUri;
    this.meetSpace = meetSpace;
    this.hostToken = hostToken;
    this.guestToken = guestToken;
    this.status = Status.SCHEDULED;
    this.createdAt = now;
  }

  /** 토큰이 가리키는 역할. 맞지 않으면 null. */
  Role roleOf(String token) {
    if (token == null || token.isBlank()) return null;
    if (token.equals(hostToken)) return Role.HOST;
    if (token.equals(guestToken)) return Role.GUEST;
    return null;
  }

  /** 동의·거부를 기록한다. 한쪽이라도 거부하면 DECLINED(기록 안 함), 둘 다 동의하면 RECORDING. */
  void consent(Role role, boolean agree) {
    if (status != Status.SCHEDULED && status != Status.RECORDING)
      throw new IllegalStateException("이미 끝났거나 기록하지 않기로 한 만남입니다.");
    String value = agree ? "AGREED" : "DECLINED";
    if (role == Role.HOST) hostConsent = value; else guestConsent = value;
    if (!agree) status = Status.DECLINED;
    else if ("AGREED".equals(hostConsent) && "AGREED".equals(guestConsent)) status = Status.RECORDING;
  }

  boolean recordingAllowed() {
    return status == Status.RECORDING;
  }

  void end(Instant now) {
    if (endedAt == null) endedAt = now;
    if (status != Status.SUMMARIZED) status = status == Status.DECLINED ? Status.DECLINED : Status.ENDED;
  }

  void summarized(String source, String json, Long lessonRecordId) {
    this.transcriptSource = source;
    this.summaryJson = json;
    this.lessonRecordId = lessonRecordId;
    this.status = Status.SUMMARIZED;
  }

  String labelOf(Role role) {
    return role == Role.HOST ? hostLabel : guestLabel;
  }
}
