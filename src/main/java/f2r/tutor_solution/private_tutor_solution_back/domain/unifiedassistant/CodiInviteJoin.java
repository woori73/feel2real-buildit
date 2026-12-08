package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** 「누가 데려왔는지」: 초대한 계정·가입한 계정·시각만. 전화번호·이름은 두지 않는다. (V1189) */
@Entity
@Table(name = "codi_invite_joins")
public class CodiInviteJoin {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;
  @Column(name = "inviter_user_id", nullable = false)
  private Long inviterUserId;
  @Column(name = "invitee_user_id", nullable = false, unique = true)
  private Long inviteeUserId;
  @Column(name = "joined_at", nullable = false)
  private LocalDateTime joinedAt;

  protected CodiInviteJoin() {}

  CodiInviteJoin(Long inviterUserId, Long inviteeUserId, LocalDateTime joinedAt) {
    this.inviterUserId = inviterUserId;
    this.inviteeUserId = inviteeUserId;
    this.joinedAt = joinedAt;
  }

  public Long getId() { return id; }
  public Long getInviterUserId() { return inviterUserId; }
  public Long getInviteeUserId() { return inviteeUserId; }
  public LocalDateTime getJoinedAt() { return joinedAt; }
}
