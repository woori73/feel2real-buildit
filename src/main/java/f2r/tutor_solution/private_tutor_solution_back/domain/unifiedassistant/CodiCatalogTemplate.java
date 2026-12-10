package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "codi_catalog_templates")
class CodiCatalogTemplate {
  enum Visibility { PRIVATE, PUBLIC, CONTRACT }

  @Id @Column(length = 36) String id;
  @Column(nullable = false) Long ownerId;
  @Column(nullable = false) Long academyId;
  @Enumerated(EnumType.STRING) @Column(nullable = false, length = 24) CodiTemplateOutline.Kind kind;
  @Column(nullable = false, columnDefinition = "json") String outline;
  @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) Visibility visibility;
  @Column(nullable = false) LocalDateTime revisedAt;
}

@Entity
@Table(name = "codi_catalog_template_copies")
class CodiCatalogTemplateCopy {
  @Id @Column(length = 36) String id;
  @Column(nullable = false) Long academyId;
  @Column(nullable = false) Long ownerId;
  @Column(nullable = false, length = 36) String sourceId;
  @Enumerated(EnumType.STRING) @Column(nullable = false, length = 24) CodiTemplateOutline.Kind kind;
  @Column(nullable = false, columnDefinition = "text") String body;
  @Column(nullable = false) LocalDateTime createdAt;
}

@Entity
@Table(name = "codi_template_contract_members")
class CodiTemplateContractMember {
  @Id Long academyId;
  @Column(nullable = false, length = 36) String contractId;
  @Column(nullable = false) boolean headquarters;
}
