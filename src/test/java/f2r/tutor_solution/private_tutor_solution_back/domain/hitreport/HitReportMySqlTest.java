package f2r.tutor_solution.private_tutor_solution_back.domain.hitreport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.AcademyEasyBusinessLink;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyBusinessRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpGateway;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpOAuth;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@SpringBootTest(properties = "anthropic.enabled=false")
@AutoConfigureMockMvc
@Transactional
class HitReportMySqlTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired HitReports reports;
  @Autowired McpGateway mcp;
  @Autowired CoordinatorService coordinator;
  @Autowired EasyBusinessRepository businesses;
  @Autowired UserRepository users;
  @Autowired EntityManager entities;
  @Autowired JdbcTemplate jdbc;
  @Autowired JwtTokenProvider jwt;
  @Autowired MockMvc mvc;

  @Test
  void unverifiedItemsBlockConfirmationSharingAndPdfEvenOutsideBasis() throws Exception {
    // given: one proposed hit, one excluded question
    var admin = actor(Role.ADMIN);
    long id = draft(admin, business()).report().heading().id();
    reports.decide(admin, id, 1, hit());
    var draft = reports.basis(admin, id, new HitReports.Basis(HitReports.BasisType.RANGE, "대화문 제외", Set.of(2)));
    // when / then
    assertThat(draft.report().rate().display()).isEqualTo("1/1 · 100.0%");
    assertThat(draft.report().unverified()).isEqualTo(1);
    assertThat(draft.sharePath()).isNull();
    assertThatThrownBy(() -> reports.confirm(admin, id, draft.revision()))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
    assertThatThrownBy(() -> coordinator.requestHitReportConfirmation(admin, "test", UUID.randomUUID().toString(), id, ""))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("409");
    mvc.perform(get("/api/dashboard/hit-reports/{id}/pdf", id).cookie(cookie(admin))).andExpect(status().isConflict());
    byte[] preview = mvc.perform(get("/api/dashboard/hit-reports/{id}/preview.pdf", id).cookie(cookie(admin)))
        .andExpect(status().isOk()).andExpect(header().string("Content-Disposition", "inline"))
        .andReturn().getResponse().getContentAsByteArray();
    try (var pdf = Loader.loadPDF(preview)) {
      assertThat(new PDFTextStripper().getText(pdf)).contains("초안", "확인 중 1문항");
    }
    mvc.perform(get("/dashboard/hit-reports/{id}", id).cookie(cookie(admin)))
        .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("초안 — 확인 중 1문항")));
  }

  @ParameterizedTest
  @EnumSource(value = Role.class, names = {"ADMIN", "TUTOR"})
  void approvalPublishesOnlyDecisionsAndEditsRevokeTheLink(Role role) throws Exception {
    // given
    var business = business();
    var owner = role == Role.TUTOR ? tutor(business) : actor(role);
    var identity = new McpOAuth.Identity(UUID.randomUUID().toString(), owner, Set.of(McpOAuth.COORD_DRAFT));
    var draftRequest = (ObjectNode) JSON.valueToTree(request(business));
    draftRequest.remove(List.of("basisType", "basisNote", "excludedQuestions"));
    var created = tool(identity, "f2r_hit_report_draft", draftRequest);
    long id = created.path("reportId").asLong();
    assertThat(created.path("summary").path("suggestedHits").asLong()).isEqualTo(1);
    assertThat(created.path("summary").path("confirmedHits").asLong()).isZero();

    // when
    for (int number = 1; number <= 2; number++) {
      var decision = JSON.createObjectNode().put("reportId", id).put("questionNo", number);
      decision.set("decision", JSON.valueToTree(number == 1 ? hit() : miss()));
      assertThat(tool(identity, "f2r_hit_report_decide", decision).has("error")).isFalse();
    }
    var job = tool(identity, "f2r_hit_report_prepare_confirmation",
        JSON.createObjectNode().put("reportId", id).put("requestId", UUID.randomUUID().toString()));
    var run = tool(identity, "f2r_confirm", JSON.createObjectNode()
        .put("jobId", job.path("jobId").asText()).put("planHash", job.path("planHash").asText()));
    var link = run.path("shareUrl").asText().replaceFirst("^https?://[^/]+", "");
    // then
    assertThat(link).startsWith("/hit-reports/share/");
    mvc.perform(get(link)).andExpect(status().isOk())
        .andExpect(header().string("X-Robots-Tag", "noindex"))
        .andExpect(header().string("Referrer-Policy", "no-referrer"))
        .andExpect(content().string(org.hamcrest.Matchers.containsString("1/2 · 50.0%")))
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("매칭 제안"))));
    assertThat(jdbc.queryForObject("select confirmed_by from hit_reports where id = ?", Long.class, id))
        .isEqualTo(owner.userId());
    mvc.perform(get("/api/dashboard/hit-reports/{id}/pdf", id).cookie(cookie(owner)))
        .andExpect(status().isOk()).andExpect(content().contentType("application/pdf"));
    var correction = JSON.createObjectNode().put("reportId", id).put("questionNo", 1);
    correction.set("decision", JSON.valueToTree(miss()));
    assertThat(tool(identity, "f2r_hit_report_decide", correction).has("error")).isFalse();
    mvc.perform(get("/api/dashboard/hit-reports/{id}", id).cookie(cookie(owner)))
        .andExpect(status().isOk()).andExpect(jsonPath("$.report.heading.status").value("DRAFT"));
    mvc.perform(get(link)).andExpect(status().isNotFound());
    assertThat(jdbc.queryForObject("select count(*) from hit_report_events where report_id = ? and action = 'DECISION'",
        Integer.class, id)).isEqualTo(3);
  }

  @Test
  void foreignOwnerGetsNotFoundAndRevokedOrDeletedLinksStopResolving() throws Exception {
    // given
    var admin = actor(Role.ADMIN);
    var mine = business();
    var ownTutor = tutor(mine);
    var away = tutor(business());
    var confirmed = confirm(admin, mine);
    long id = confirmed.report().heading().id();
    // when / then
    mvc.perform(get("/api/dashboard/hit-reports/{id}", id).cookie(cookie(ownTutor))).andExpect(status().isOk());
    mvc.perform(get("/api/dashboard/hit-reports/{id}", id).cookie(cookie(away))).andExpect(status().isNotFound());
    reports.revoke(admin, id);
    mvc.perform(get(confirmed.sharePath())).andExpect(status().isNotFound());
    var revoked = reports.get(admin, id);
    assertThat(reports.confirm(admin, id, revoked.revision()).sharePath()).isNull();
    var revised = reports.decide(admin, id, 2, miss());
    var reissued = reports.confirm(admin, id, revised.revision());
    assertThat(reissued.sharePath()).isNotNull().isNotEqualTo(confirmed.sharePath());
    mvc.perform(get(reissued.sharePath())).andExpect(status().isOk());
    mvc.perform(get(confirmed.sharePath())).andExpect(status().isNotFound());

    var second = confirm(admin, mine);
    reports.delete(admin, second.report().heading().id());
    mvc.perform(get(second.sharePath())).andExpect(status().isNotFound());
    assertThat(reports.list(admin)).extracting(HitReports.Heading::id).doesNotContain(second.report().heading().id());
    assertThat(jdbc.queryForObject("select deleted from hit_reports where id = ?", Boolean.class,
        second.report().heading().id())).isTrue();
  }

  @Test
  void onlyPublishedConfirmedReportsAreListedIndexableAndUnpublishingHidesThem() throws Exception {
    // given
    var admin = actor(Role.ADMIN);
    var business = business();
    var identity = new McpOAuth.Identity(UUID.randomUUID().toString(), admin, Set.of(McpOAuth.COORD_DRAFT));
    var confirmed = confirm(admin, business);
    long id = confirmed.report().heading().id();
    String path = "/hit-reports/" + id;
    var draftId = draft(admin, business).report().heading().id();

    // when / then — 확정만 했고 공개는 고르지 않았다: 목록·상세·홈 어디에도 없다(기본 비공개)
    assertThat(confirmed.publicPath()).isNull();
    mvc.perform(get("/hit-reports")).andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("href=\"" + path + "\""))));
    mvc.perform(get(path)).andExpect(status().isNotFound());
    assertThat(reports.published(50)).extracting(HitReports.PublicCard::id).doesNotContain(id);

    // when / then — 초안은 공개할 수 없다
    assertThatThrownBy(() -> reports.publish(admin, draftId, true))
        .isInstanceOf(ResponseStatusException.class).hasMessageContaining("확정한 리포트만");

    // when — 원장이 동의해 코디가 공개
    var published = tool(identity, "f2r_hit_report_publish", JSON.createObjectNode().put("reportId", id).put("publish", true));

    // then — 목록에 적중률과 함께 보이고, 상세는 noindex 없이 열리며 수강생 집계는 없다
    assertThat(published.path("publicUrl").asText()).endsWith(path);
    mvc.perform(get("/hit-reports")).andExpect(status().isOk())
        .andExpect(header().doesNotExist("X-Robots-Tag"))
        .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"" + path + "\"")))
        .andExpect(content().string(org.hamcrest.Matchers.containsString("1/2 · 50.0%")))
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("noindex"))));
    mvc.perform(get(path)).andExpect(status().isOk())
        .andExpect(header().doesNotExist("X-Robots-Tag"))
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("noindex"))))
        .andExpect(content().string(org.hamcrest.Matchers.containsString("1/2 · 50.0%")))
        .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("수강생 결과"))));
    mvc.perform(get("/")).andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"hit-reports\"")))
        .andExpect(content().string(org.hamcrest.Matchers.containsString("href=\"" + path + "\"")));
    // 공유 링크는 그대로 noindex
    mvc.perform(get(confirmed.sharePath())).andExpect(header().string("X-Robots-Tag", "noindex"));

    // when / then — 공개 내리기
    tool(identity, "f2r_hit_report_publish", JSON.createObjectNode().put("reportId", id).put("publish", false));
    mvc.perform(get(path)).andExpect(status().isNotFound());
    assertThat(reports.published(50)).extracting(HitReports.PublicCard::id).doesNotContain(id);

    // when / then — 다시 공개한 뒤 판정을 고치면(확정 해제) 공개도 자동으로 내려간다
    reports.publish(admin, id, true);
    mvc.perform(get(path)).andExpect(status().isOk());
    reports.decide(admin, id, 2, hit());
    mvc.perform(get(path)).andExpect(status().isNotFound());
    assertThat(jdbc.queryForObject("select published_at from hit_reports where id = ?", java.sql.Timestamp.class, id)).isNull();
    assertThat(jdbc.queryForObject("select count(*) from hit_report_events where report_id = ? and action in ('PUBLISH','UNPUBLISH')",
        Integer.class, id)).isEqualTo(3);
  }

  @Test
  void mysqlRejectsDuplicateShareToken() {
    // given
    var admin = actor(Role.ADMIN);
    var business = business();
    var first = confirm(admin, business);
    var second = confirm(admin, business);
    var token = first.sharePath().substring("/hit-reports/share/".length());
    // when / then
    assertThatThrownBy(() -> jdbc.update("update hit_reports set share_token = ? where id = ?", token,
        second.report().heading().id())).isInstanceOf(DataIntegrityViolationException.class);
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 2})
  void smallStudentScoreGroupsCannotBeStored(int count) throws Exception {
    // given
    var admin = actor(Role.ADMIN);
    var business = business();
    var request = JSON.valueToTree(request(business));
    ((ObjectNode) request.path("studentSummary")).put("count", count);
    // when
    mvc.perform(post("/api/dashboard/hit-reports").cookie(cookie(admin))
        .header("Origin", "http://localhost:8080").contentType("application/json").content(request.toString()))
        .andExpect(status().isBadRequest());
    // then
    assertThat(jdbc.queryForObject("select count(*) from hit_reports where business_id = ?", Integer.class,
        business.getBusinessId())).isZero();
  }

  @Test
  void draftToolAcceptsRangeAndAdvertisesSummaryLimits() throws Exception {
    // given
    var admin = actor(Role.ADMIN);
    var identity = new McpOAuth.Identity(UUID.randomUUID().toString(), admin, Set.of(McpOAuth.COORD_DRAFT));
    var schema = JSON.valueToTree(mcp.tools(identity));
    var draftTool = schema.valueStream().filter(node -> node.path("name").asText().equals("f2r_hit_report_draft"))
        .findFirst().orElseThrow();
    var decideTool = schema.valueStream().filter(node -> node.path("name").asText().equals("f2r_hit_report_decide"))
        .findFirst().orElseThrow();
    var confirmTool = schema.valueStream().filter(node -> node.path("name").asText().equals("f2r_confirm"))
        .findFirst().orElseThrow();
    var draftFields = draftTool.at("/inputSchema/properties");
    assertSummaryField(draftFields.path("trendSummary"), 360);
    assertSummaryField(draftFields.path("preparedSummary"), 280);
    assertSummaryField(draftFields.path("basisNote"), 160);
    var itemFields = draftFields.at("/items/items/properties");
    assertSummaryField(itemFields.path("questionType"), 32);
    assertSummaryField(itemFields.path("note"), 80);
    var decisionFields = decideTool.at("/inputSchema/properties/decision/properties");
    assertSummaryField(decisionFields.path("questionType"), 32);
    assertSummaryField(decisionFields.path("note"), 80);
    assertThat(draftFields.at("/studentSummary/properties/count/minimum").asInt()).isEqualTo(3);
    assertThat(confirmTool.path("description").asText()).contains("f2r_hit_report_prepare_confirmation");

    // when
    var request = (ObjectNode) JSON.valueToTree(request(business()));
    request.put("basisType", "RANGE").put("basisNote", "대화문 제외").putArray("excludedQuestions").add(2);
    var created = tool(identity, "f2r_hit_report_draft", request);
    // then
    assertThat(created.at("/summary/basis").asText()).isEqualTo("대화문 제외");
    assertThat(created.at("/summary/basisQuestions").asInt()).isEqualTo(1);
  }

  private void assertSummaryField(JsonNode field, int length) {
    assertThat(field.path("maxLength").asInt()).isEqualTo(length);
    assertThat(field.path("description").asText()).contains("원문 금지, 요약만");
  }

  private HitReports.Workspace confirm(AuthenticatedPrincipal admin, EasyBusiness business) {
    long id = draft(admin, business).report().heading().id();
    reports.decide(admin, id, 1, hit());
    var decided = reports.decide(admin, id, 2, miss());
    return reports.confirm(admin, id, decided.revision());
  }

  private HitReports.Workspace draft(AuthenticatedPrincipal admin, EasyBusiness business) {
    return reports.create(admin, request(business));
  }

  private HitReports.Create request(EasyBusiness business) {
    return new HitReports.Create(business.getBusinessId(), "시험중", 3, 2026, 2,
        HitReports.ExamType.FINAL, "영어", 2, "기출 문법 비중", "관계대명사", 1, 30,
        new HitReports.StudentSummary(3, BigDecimal.valueOf(90), BigDecimal.valueOf(99)),
        List.of(new HitReports.Proposal(1, "문법", "관계대명사", HitReports.Verdict.SAME, new HitReports.Evidence(1, 3, "문법"))), null, null, null);
  }

  private HitReports.Decision hit() {
    return new HitReports.Decision(HitReports.Verdict.SAME, new HitReports.Evidence(1, 3, "문법"), null, null);
  }

  private HitReports.Decision miss() {
    return new HitReports.Decision(HitReports.Verdict.MISS, null, null, null);
  }

  private EasyBusiness business() {
    return businesses.saveAndFlush(EasyBusiness.builder().code("HIT-" + UUID.randomUUID().toString().substring(0, 12))
        .name("합성 학원").active(true).sortOrder(100).build());
  }

  private AuthenticatedPrincipal actor(Role role) {
    String login = "hit-" + UUID.randomUUID().toString().substring(0, 12);
    var user = users.saveAndFlush(User.builder().loginId(login).name("테스트").email(login + "@example.invalid")
        .password("test").role(role).build());
    return new AuthenticatedPrincipal(user.getUserId(), login, role.name());
  }

  private AuthenticatedPrincipal tutor(EasyBusiness business) {
    var owner = actor(Role.TUTOR);
    var academy = Academy.builder().tutor(entities.find(User.class, owner.userId())).slug(owner.loginId())
        .name("시험 학원").logoStorageKey("test-only").intro("시험").build();
    entities.persist(academy);
    entities.persist(new AcademyEasyBusinessLink(academy, business));
    entities.flush();
    return owner;
  }

  private JsonNode tool(McpOAuth.Identity identity, String name, JsonNode args) throws Exception {
    return JSON.valueToTree(mcp.execute(identity, name, args));
  }

  private Cookie cookie(AuthenticatedPrincipal actor) {
    return new Cookie("ACCESS_TOKEN", jwt.issue(actor.userId(), actor.loginId(), actor.role()));
  }
}
