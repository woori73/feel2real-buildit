package f2r.tutor_solution.private_tutor_solution_back.domain.assistantroom;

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

/**
 * 원장의 비서 고르기 설정 한 줄(V1240). catalogId가 있으면 선택 비서 켜기/끄기, 없으면 원장이 추가한 비서.
 * 추가한 비서를 지우면 줄을 바로 지운다(물리 삭제).
 */
@Entity
@Table(name = "codi_owner_assistants")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CodiOwnerAssistant {
  /** ROOM_LINK: 비서방 전용 링크로 들어와 글을 남김 · APP: 코디 도우미가 휴대폰 앱을 열어 대신 묻고 답을 옮김. */
  public enum Reach { ROOM_LINK, APP }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "owner_user_id", nullable = false)
  private Long ownerUserId;

  @Column(name = "catalog_id", length = 40)
  private String catalogId;

  @Column(length = 20)
  private String name;

  @Column(length = 10)
  private String reach;

  @Column(name = "android_package", length = 150)
  private String androidPackage;

  @Column(name = "app_name", length = 40)
  private String appName;

  @Column(name = "good_at", length = 60)
  private String goodAt;

  @Column(nullable = false)
  private boolean enabled;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private LocalDateTime updatedAt;

  static CodiOwnerAssistant optional(long owner, String catalogId, boolean enabled, LocalDateTime now) {
    var row = new CodiOwnerAssistant();
    row.ownerUserId = owner;
    row.catalogId = catalogId;
    row.enabled = enabled;
    row.createdAt = now;
    row.updatedAt = now;
    return row;
  }

  static CodiOwnerAssistant added(long owner, AssistantLineup.Form form, LocalDateTime now) {
    var row = new CodiOwnerAssistant();
    row.ownerUserId = owner;
    row.enabled = true;
    row.createdAt = now;
    row.edit(form, now);
    return row;
  }

  void edit(AssistantLineup.Form form, LocalDateTime now) {
    name = form.name();
    reach = form.reach().name();
    androidPackage = form.androidPackage();
    appName = form.appName();
    goodAt = form.goodAt();
    if (form.enabled() != null) enabled = form.enabled();
    updatedAt = now;
  }

  void switchTo(boolean on, LocalDateTime now) {
    enabled = on;
    updatedAt = now;
  }

  boolean added() {
    return catalogId == null;
  }
}
