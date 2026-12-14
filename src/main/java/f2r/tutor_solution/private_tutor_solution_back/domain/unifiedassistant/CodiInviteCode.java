package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** 원장 계정 하나에 초대 코드 하나. 링크는 /i/{code}. (V1189) */
@Entity
@Table(name = "codi_invite_codes")
public class CodiInviteCode {
  @Id
  @Column(name = "user_id")
  private Long userId;
  @Column(nullable = false, length = 16, unique = true)
  private String code;
  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  protected CodiInviteCode() {}

  CodiInviteCode(Long userId, String code, LocalDateTime createdAt) {
    this.userId = userId;
    this.code = code;
    this.createdAt = createdAt;
  }

  public Long getUserId() { return userId; }
  public String getCode() { return code; }
  public LocalDateTime getCreatedAt() { return createdAt; }
}
