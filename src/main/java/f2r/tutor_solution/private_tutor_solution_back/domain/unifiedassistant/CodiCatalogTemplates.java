package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiCatalogTemplate.Visibility.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiCatalogTemplate.Visibility;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiTemplateOutline.Kind;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiTemplateOutline.Outline;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
class CodiCatalogTemplates {
  // An unpublished outline can only be read by its author. Private contracts are identified by server-side membership.
  private static final String VISIBLE = """
      (t.visibility='PUBLIC' OR (t.owner_id=? AND t.academy_id=?) OR (
        t.visibility='CONTRACT' AND EXISTS (
          SELECT 1 FROM codi_template_contract_members h JOIN codi_template_contract_members m USING (contract_id)
          WHERE h.academy_id=t.academy_id AND h.headquarters=TRUE AND m.academy_id=?)))
      """;
  private static final String SELECT_CARD = """
      SELECT t.id,t.kind,t.outline,t.visibility,(t.owner_id=? AND t.academy_id=?) AS own,
        (SELECT COUNT(DISTINCT c.owner_id) FROM codi_catalog_template_copies c WHERE c.source_id=t.id) AS uses
      FROM codi_catalog_templates t WHERE
      """;

  private final CodiAppAccess access;
  private final JdbcTemplate db;
  private final ObjectMapper json;
  private final CodiTemplateContext context;
  private final ClaudeCodiChatEngine model;
  private final CodiTemplateApproval approval;

  record PublishRequest(Kind kind, String source, Visibility visibility) {
    @Override public String toString() { return "CodiTemplatePublishRequest"; }
  }
  record ApproveRequest(String body, String approval) {
    @Override public String toString() { return "CodiTemplateApproveRequest"; }
  }
  record Card(String id, Kind kind, String title, List<String> outline, boolean pinned, Long count,
      String sourceUrl, Visibility visibility, boolean own) {}
  record Copy(String id, String title, String body, String sourceUrl) {}
  record Listing(List<Card> cards, List<Card> own, List<Copy> saved, boolean canPin) {}
  record Draft(String body, String approval) {}

  Listing list(AuthenticatedPrincipal owner) {
    long academy = access.requireAcademy(owner);
    var shared = db.query(SELECT_CARD + " t.visibility<>'PRIVATE' AND " + VISIBLE
        + " ORDER BY (t.visibility='CONTRACT') DESC, t.revised_at DESC, t.id", this::card,
        owner.userId(), academy, owner.userId(), academy, academy);
    var own = db.query(SELECT_CARD + " t.owner_id=? AND t.academy_id=? ORDER BY t.revised_at DESC, t.id", this::card,
        owner.userId(), academy, owner.userId(), academy);
    var saved = db.query("""
        SELECT id,kind,body,source_id FROM codi_catalog_template_copies WHERE academy_id=? AND owner_id=?
        ORDER BY created_at DESC,id
        """, (rs, n) -> new Copy(rs.getString("id"), Kind.valueOf(rs.getString("kind")).label,
        rs.getString("body"), sourceUrl(rs.getString("source_id"))), academy, owner.userId());
    return new Listing(shared, own, saved, headquarters(academy));
  }

  Outline preview(AuthenticatedPrincipal owner, PublishRequest request) {
    access.requireAcademy(owner);
    return extract(request);
  }

  @Transactional
  Card save(AuthenticatedPrincipal owner, UUID id, PublishRequest request) {
    long academy = access.requireAcademy(owner);
    Visibility visibility = request.visibility() == null ? PRIVATE : request.visibility();
    if (visibility == CONTRACT && !headquarters(academy)) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "본사 계정에서 지점 고정을 설정할 수 있어요.");
    }
    if (id == null) {
      var outline = extract(request);
      String key = UUID.randomUUID().toString();
      db.update("""
          INSERT INTO codi_catalog_templates (id,owner_id,academy_id,kind,outline,visibility,revised_at)
          VALUES (?,?,?,?,?,?,CURRENT_TIMESTAMP(6))
          """, key, owner.userId(), academy, outline.kind().name(), json.writeValueAsString(outline), visibility.name());
      return visible(owner, academy, key);
    }
    String key = id.toString();
    int writes;
    if (request.source() == null) {
      writes = db.update("""
          UPDATE codi_catalog_templates SET visibility=?,revised_at=CURRENT_TIMESTAMP(6)
          WHERE id=? AND owner_id=? AND academy_id=?
          """, visibility.name(), key, owner.userId(), academy);
    } else {
      var outline = extract(request);
      writes = db.update("""
          UPDATE codi_catalog_templates SET kind=?,outline=?,visibility=?,revised_at=CURRENT_TIMESTAMP(6)
          WHERE id=? AND owner_id=? AND academy_id=?
          """, outline.kind().name(), json.writeValueAsString(outline), visibility.name(), key, owner.userId(), academy);
    }
    if (writes == 0) throw missing();
    return visible(owner, academy, key);
  }

  Card get(AuthenticatedPrincipal owner, UUID id) {
    return visible(owner, access.requireAcademy(owner), id.toString());
  }

  Draft adapt(AuthenticatedPrincipal owner, UUID id) {
    long academy = access.requireAcademy(owner);
    Card source = visible(owner, academy, id.toString());
    String body = model.adaptCatalogOutline(source.title(), source.outline(), () -> json.writeValueAsString(context.read(owner, academy)));
    if (body == null || body.isBlank() || body.length() > 16_000) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "우리 학원 초안을 완성하지 못했어요. 다시 만들어 주세요.");
    }
    return new Draft(body, approval.issue(academy, owner.userId(), source.id(), source.kind(), body));
  }

  @Transactional
  Copy approve(AuthenticatedPrincipal owner, UUID source, ApproveRequest request) {
    long academy = access.requireAcademy(owner);
    String key = source.toString();
    if (request.body() == null || request.body().isBlank() || request.body().length() > 16_000) throw invalid();
    var verified = approval.open(academy, owner.userId(), key, request.body(), request.approval());
    var existing = copy(academy, owner.userId(), verified.id());
    if (existing != null) return existing;
    visible(owner, academy, key);
    db.update("""
        INSERT INTO codi_catalog_template_copies (id,academy_id,owner_id,source_id,kind,body,created_at)
        VALUES (?,?,?,?,?,?,CURRENT_TIMESTAMP(6)) ON DUPLICATE KEY UPDATE id=id
        """, verified.id(), academy, owner.userId(), key, verified.kind().name(), request.body());
    return new Copy(verified.id(), verified.kind().label, request.body(), sourceUrl(key));
  }

  private Copy copy(long academy, long owner, String id) {
    return db.query("SELECT kind,body,source_id FROM codi_catalog_template_copies WHERE id=? AND academy_id=? AND owner_id=?",
        (rs, n) -> new Copy(id, Kind.valueOf(rs.getString("kind")).label, rs.getString("body"), sourceUrl(rs.getString("source_id"))),
        id, academy, owner).stream().findFirst().orElse(null);
  }

  private Card visible(AuthenticatedPrincipal owner, long academy, String id) {
    return db.query(SELECT_CARD + " t.id=? AND " + VISIBLE, this::card,
        owner.userId(), academy, id, owner.userId(), academy, academy).stream().findFirst().orElseThrow(CodiCatalogTemplates::missing);
  }

  private Card card(ResultSet row, int index) throws SQLException {
    String id = row.getString("id");
    var outline = json.readValue(row.getString("outline"), Outline.class);
    var visibility = Visibility.valueOf(row.getString("visibility"));
    long uses = row.getLong("uses");
    return new Card(id, outline.kind(), outline.kind().label, outline.sentences(), visibility == CONTRACT,
        uses >= 10 ? uses : null, sourceUrl(id), visibility, row.getBoolean("own"));
  }

  private boolean headquarters(long academy) {
    return Boolean.TRUE.equals(db.queryForObject("""
        SELECT EXISTS(SELECT 1 FROM codi_template_contract_members WHERE academy_id=? AND headquarters=TRUE)
        """, Boolean.class, academy));
  }

  private static Outline extract(PublishRequest request) {
    if (request.kind() == null || request.source() == null || request.source().isBlank() || request.source().length() > 16_000) throw invalid();
    var result = CodiTemplateOutline.from(request.kind(), request.source());
    if (result.blocks().isEmpty()) throw invalid();
    return result;
  }

  private static String sourceUrl(String id) { return "/codi?template=" + id; }

  private static ResponseStatusException invalid() {
    return new ResponseStatusException(HttpStatus.BAD_REQUEST, "틀의 종류와 내용을 확인해 주세요.");
  }

  private static ResponseStatusException missing() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, "이 틀을 찾을 수 없어요.");
  }
}
