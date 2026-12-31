package f2r.tutor_solution.private_tutor_solution_back.domain.wemade.entity;

import f2r.tutor_solution.private_tutor_solution_back.domain.BaseEntity;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.*;

/** 위메이드방 「최근 소식」 글. AI 비서는 DRAFT만 만들고, 관리자가 PUBLISHED로 올린다. */
@Entity
@Table(name = "wemade_recent_notes")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class WemadeRecentNote extends BaseEntity {
  public static final String DRAFT = "DRAFT";
  public static final String PUBLISHED = "PUBLISHED";

  @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;
  @Column(length = 40, nullable = false)
  private String authorLabel;
  @Column(length = 120, nullable = false)
  private String title;
  @Column(length = 3000, nullable = false)
  private String body;
  @Column(length = 500)
  private String sourceUrl;
  @Column(length = 12, nullable = false)
  private String status;
  @Column(length = 64, nullable = false, unique = true, columnDefinition = "CHAR(64)")
  private String contentHash;
  @Column(nullable = false)
  private Long createdByUserId;
  private LocalDateTime publishedAt;
}
