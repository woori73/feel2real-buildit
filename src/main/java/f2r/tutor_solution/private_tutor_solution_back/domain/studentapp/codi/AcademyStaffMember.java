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

/** 원장이 초대한 선생님 한 명(V1285). 장부 권한은 없다. */
@Entity
@Table(name = "academy_staff")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AcademyStaffMember {
  public static final String INVITED = "INVITED";
  public static final String ACTIVE = "ACTIVE";
  public static final String ENDED = "ENDED";

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "staff_id")
  private Long staffId;

  @Column(name = "business_id", nullable = false)
  private Long businessId;

  @Column(name = "user_id")
  private Long userId;

  @Column(name = "name", nullable = false, length = 30)
  private String name;

  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(name = "token_hash", nullable = false, length = 64)
  private String tokenHash;

  @Column(name = "status", nullable = false, length = 10)
  private String status;

  @Column(name = "can_attendance", nullable = false)
  private boolean canAttendance;

  @Column(name = "can_tuition", nullable = false)
  private boolean canTuition;

  @Column(name = "invited_by", nullable = false)
  private Long invitedBy;

  @Column(name = "invited_at", nullable = false)
  private LocalDateTime invitedAt;

  @Column(name = "joined_at")
  private LocalDateTime joinedAt;

  @Column(name = "ended_at")
  private LocalDateTime endedAt;

  AcademyStaffMember(Long businessId, String name, String tokenHash, Long invitedBy, LocalDateTime now) {
    this.businessId = businessId;
    this.name = name;
    this.tokenHash = tokenHash;
    this.invitedBy = invitedBy;
    this.invitedAt = now;
    this.status = INVITED;
  }

  void newLink(String hash) { tokenHash = hash; }

  void join(Long user, LocalDateTime now) {
    userId = user;
    joinedAt = now;
    status = ACTIVE;
  }

  void allow(boolean attendance, boolean tuition) {
    canAttendance = attendance;
    canTuition = tuition;
  }

  /** 끊으면 권한도 함께 꺼진다. */
  void end(LocalDateTime now) {
    status = ENDED;
    endedAt = now;
    allow(false, false);
  }
}
