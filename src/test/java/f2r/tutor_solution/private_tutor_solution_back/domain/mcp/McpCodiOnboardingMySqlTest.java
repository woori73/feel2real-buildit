package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordPcTaskService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.AcademyEasyBusinessLinkRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.dto.CreateTutorRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.UserService;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@SpringBootTest
@Transactional
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:mysql://127.0.0.1:3318/f2r_studio_test?useUnicode=true&characterEncoding=UTF-8&connectionCollation=utf8mb4_unicode_ci",
    "spring.datasource.username=f2r_test", "spring.datasource.password=isolated_test_password",
    "spring.flyway.locations=classpath:db/migration",
    "app.jwt.secret=12345678901234567890123456789012", "app.mcp.enabled=true",
    "app.mcp.allowed-scopes=coord:draft easy-collect:write", "app.mcp.tutor-user-ids="
})
class McpCodiOnboardingMySqlTest {
  private static final JsonMapper JSON = JsonMapper.builder().build();
  @Autowired UserService users;
  @Autowired AcademyRepository academies;
  @Autowired AcademyEasyBusinessLinkRepository links;
  @Autowired McpOAuth oauth;
  @Autowired McpGateway gateway;
  @Autowired CoordPcTaskService tasks;
  @Autowired JdbcTemplate jdbc;
  @MockitoBean f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.FactoryResultMailer mailer;

  @Test
  void givenNewOwners_whenSigningUpConsentingAndUsingCodi_thenOnlyOwnAcademyIsUpdated() throws Exception {
    var owner = signup("코디 검증 학원");
    var other = signup("코디 검증 다른 학원");
    var academy = academies.findByTutor_UserId(owner.userId()).orElseThrow();
    assertThat(academy.getStatus()).isEqualTo(AcademyStatus.DRAFT);
    long business = business(owner);
    long away = business(other);
    assertThat(business).isNotEqualTo(away);

    var identity = consent(owner);
    assertThat(business(owner)).isEqualTo(business);
    var sites = call(identity, "easy_collection_sites", JSON.createObjectNode());
    assertThat(sites.path("businesses").valueStream().map(row -> row.path("businessId").asLong()))
        .containsExactly(business);

    var importRequest = JSON.createObjectNode().put("businessId", business).put("siteCode", "CREFIA_CARDSALES")
        .put("dataset", "CARD_SALES").put("accountRef", "가맹점").put("from", "2026-12-01").put("to", "2026-12-01")
        .put("expectedCount", 1).put("expectedTotal", 10000).put("idempotencyKey", requestId());
    importRequest.putArray("rows").addObject().put("date", "2026-12-01").put("direction", "IN")
        .put("amount", 10000).put("description", "수강료 카드매출");
    var saved = call(identity, "save_easy_site_rows", importRequest);
    assertThat(saved.path("run").path("businessId").asLong()).isEqualTo(business);
    assertThat(saved.path("rowErrors").size()).isZero();
    assertThat(saved.at("/run/ledgerSavedCount").asInt()).isOne();
    assertThat(saved.at("/run/ledgerClassifiedCount").asInt()).isOne();
    assertThat(call(identity, "save_easy_site_rows", importRequest).at("/run/runId").asLong())
        .isEqualTo(saved.at("/run/runId").asLong());

    String name = "온보딩확인학생";
    var draft = call(identity, "f2r_student_change", JSON.createObjectNode().put("requestId", requestId())
        .put("action", "CREATE").put("name", name).put("grade", 2));
    assertThat(draft.path("status").asText()).isEqualTo("review_required");
    assertThat(studentCount(name)).isZero();
    assertThat(draft.toString()).doesNotContain(name);
    var done = call(identity, "f2r_confirm", JSON.createObjectNode().put("jobId", draft.path("jobId").asText())
        .put("planHash", draft.path("planHash").asText()));
    assertThat(done.path("status").asText()).isEqualTo("completed");
    assertThat(studentCount(name)).isOne();
    assertThat(call(identity, "f2r_student_search", JSON.createObjectNode().put("query", name)).path("matches").size()).isOne();
    assertThat(call(consent(other), "f2r_student_search", JSON.createObjectNode().put("query", name)).path("matches").size()).isZero();

    var actor = new AuthenticatedPrincipal(1L, "worker", "ADMIN");
    var taskRequest = JSON.createObjectNode().put("requestId", requestId()).put("type", "EXPECTED")
        .put("school", "검증중").put("grade", "2학년").put("year", 2026);
    var task = call(identity, "f2r_pc_task_request", taskRequest);
    String job = task.path("jobId").asText();
    assertThat(call(identity, "f2r_pc_task_request", taskRequest).path("jobId").asText()).isEqualTo(job);
    assertThat(call(identity, "f2r_usage_summary", JSON.createObjectNode()).path("examSets").asLong()).isZero();

    assertThat(JSON.valueToTree(tasks.list(actor, false, "CLOUD")).path("open").valueStream()
        .map(row -> row.path("jobId").asText())).contains(job);
    tasks.claim(actor, job, "CLOUD", "MAKER");
    String hash = (String) tasks.brief(actor, job).get("briefHash");
    for (int index = 1; index <= 3; index++) {
      var review = JSON.createObjectNode().put("reviewer", "REVIEW-" + index)
          .put("verdict", "PASS").put("briefHash", hash);
      var checks = review.putObject("checks");
      List.of("pastExamStyle", "modelHtml", "operatorRequest", "logo", "original")
          .forEach(check -> checks.put(check, true));
      tasks.review(actor, job, review);
    }
    tasks.finish(actor, job, JSON.createObjectNode().put("outcome", "DONE").put("summary", "검수 완료"));
    var cancelled = call(identity, "f2r_pc_task_request", taskRequest.deepCopy().put("requestId", requestId()));
    call(identity, "f2r_pc_task_cancel", JSON.createObjectNode().put("jobId", cancelled.path("jobId").asText()));
    var failed = call(identity, "f2r_pc_task_request", taskRequest.deepCopy().put("requestId", requestId()));
    String failedId = failed.path("jobId").asText();
    tasks.claim(actor, failedId, "CLOUD", "MAKER");
    tasks.finish(actor, failedId, JSON.createObjectNode().put("outcome", "FAILED").put("summary", "자료 없음"));
    String lecture = requestId();
    var workerIdentity = new McpOAuth.Identity("worker", actor, Set.of(McpOAuth.COORD_DRAFT));
    var report = JSON.createObjectNode().put("academyId", academy.getAcademyId()).put("jobId", lecture).put("actualSeconds", 75);
    call(workerIdentity, "f2r_lecture_usage_record", report);
    call(workerIdentity, "f2r_lecture_usage_record", report);

    var mine = call(identity, "f2r_usage_summary", JSON.createObjectNode());
    assertThat(mine.path("examSets").asLong()).isOne();
    assertThat(mine.path("lectureSeconds").asLong()).isEqualTo(75);
    var theirs = call(consent(other), "f2r_usage_summary", JSON.createObjectNode());
    assertThat(theirs.path("examSets").asLong()).isZero();
    assertThat(theirs.path("lectureSeconds").asLong()).isZero();

    assertThatThrownBy(() -> call(identity, "save_easy_site_rows", importRequest.deepCopy().put("businessId", away)))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> call(identity, "f2r_student_change", JSON.createObjectNode().put("requestId", requestId())
        .put("action", "CREATE").put("name", "테스트").put("businessId", away)))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void givenMixedRoster_whenConfirmedTwiceAndUndone_thenOnlyNewRowsAndOwnedClassAreReversed() throws Exception {
    var owner = signup("명단 검증 학원");
    var actor = consent(owner);
    long bid = business(owner);
    var initial = JSON.createObjectNode().put("requestId", requestId()).put("businessId", bid);
    initial.putArray("rows").addObject().put("name", "기존학생").put("grade", 4).put("className", "기존반");
    var first = call(actor, "f2r_student_import", initial);
    assertThat(call(actor, "f2r_confirm", approval(first)).path("status").asText()).isEqualTo("completed");

    var request = JSON.createObjectNode().put("requestId", requestId());
    var rows = request.putArray("rows");
    rows.addObject().put("name", "기존학생").put("grade", 4).put("monthlyFee", 5);
    rows.addObject().put("name", "한새별").put("grade", 4).put("school", "시험학교").put("memo", "시험메모")
        .put("enrolledOn", "2026-12-01").put("className", "새반").put("monthlyFee", 300000);
    rows.addObject().put("name", "두새별").put("className", "새반").put("monthlyFee", 0);
    rows.addObject().put("name", "반없는학생");
    rows.addObject().put("name", "배정학생").put("className", "기존반");
    rows.addObject().put("name", "중복학생").put("grade", 1);
    rows.addObject().put("name", "중복학생").put("grade", 2);
    rows.addObject().put("name", "범위오류").put("grade", 13);
    rows.addObject().put("name", "");
    var draft = call(actor, "f2r_student_import", request);
    assertThat(draft.toString()).doesNotContain("한새별", "시험학교", "시험메모");
    assertThat(draft.at("/summary/rows/1/displayName").asText()).isEqualTo("한○별");
    assertThat(draft.at("/summary/rows").valueStream().map(r -> r.path("status").asText()))
        .containsExactly("EXISTS", "NEW", "NEW", "NEW", "NEW", "CHECK", "CHECK", "CHECK", "CHECK");
    assertThat(draft.at("/summary/counts")).isEqualTo(JSON.readTree("{\"newStudents\":4,\"assignments\":3,\"monthlyFees\":2}"));
    assertThat(studentCount("한새별")).isZero();
    assertThat(call(actor, "f2r_student_import", request).get("jobId")).isEqualTo(draft.get("jobId"));

    var confirm = approval(draft);
    assertThat(call(actor, "f2r_confirm", confirm).path("status").asText()).isEqualTo("completed");
    assertThat(call(actor, "f2r_confirm", confirm).path("message").asText()).contains("이미");
    assertThat(studentCount("한새별")).isOne();
    assertThat(jdbc.queryForObject("SELECT monthly_fee FROM easy_students WHERE name='한새별'", Long.class)).isEqualTo(300000);
    assertThat(jdbc.queryForObject("SELECT monthly_fee FROM easy_students WHERE name='두새별'", Long.class)).isZero();
    assertThat(jdbc.queryForObject("SELECT monthly_fee FROM easy_students WHERE name='기존학생'", Long.class)).isNull();
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_class_members m JOIN easy_classes c USING(class_id) WHERE c.business_id=? AND c.name='새반' AND weekdays IS NULL", Integer.class, bid)).isEqualTo(2);
    assertThat(jdbc.queryForList("SELECT message FROM coord_job_events WHERE job_id=?", String.class, draft.get("jobId").asText()).toString())
        .doesNotContain("한새별", "시험메모", "시험학교");

    var undo = JSON.createObjectNode().put("jobId", draft.get("jobId").asText());
    assertThat(call(actor, "f2r_undo", undo).path("status").asText()).isEqualTo("cancelled");
    assertThat(studentCount("한새별") + studentCount("반없는학생") + studentCount("배정학생") + studentCount("두새별")).isZero();
    assertThat(studentCount("기존학생")).isOne();
    assertThat(jdbc.queryForList("SELECT name FROM easy_classes WHERE business_id=?", String.class, bid)).containsExactly("기존반");
  }

  @Test
  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
  void givenFullClassOrLaterDependentRecord_whenApplyingOrUndoing_thenWholeTransactionRollsBack() throws Exception {
    var owner = signup("트랜잭션 검증");
    var actor = consent(owner);
    long bid = business(owner);
    String suffix = requestId().substring(0, 8);
    String first = "검증가" + suffix, last = "검증나" + suffix;
    jdbc.update("INSERT INTO easy_classes (business_id,name,capacity) VALUES (?,'한자리반',1)", bid);
    var request = JSON.createObjectNode().put("requestId", requestId());
    var rows = request.putArray("rows");
    rows.addObject().put("name", first).put("className", "한자리반");
    rows.addObject().put("name", last).put("className", "한자리반");
    var draft = call(actor, "f2r_student_import", request);
    var approve = approval(draft);
    assertThat(call(actor, "f2r_confirm", approve).path("error").asText()).contains("정원");
    assertThat(studentCount(first) + studentCount(last)).isZero();
    jdbc.update("UPDATE easy_classes SET capacity=2 WHERE business_id=? AND name='한자리반'", bid);
    assertThat(call(actor, "f2r_confirm", approve).path("status").asText()).isEqualTo("completed");
    jdbc.update("""
        INSERT INTO easy_attendance_events(business_id, student_id, occurred_on, occurred_at, event_type)
        SELECT ?,student_id,CURRENT_DATE,CURRENT_TIMESTAMP,'CHECK_IN' FROM easy_students WHERE name=?
        """, bid, last);
    var undo = JSON.createObjectNode().put("jobId", draft.get("jobId").asText());
    assertThat(call(actor, "f2r_undo", undo).path("error").asText()).contains("다른 기록");
    assertThat(studentCount(first) + studentCount(last)).isEqualTo(2);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_class_members m JOIN easy_classes c USING(class_id) WHERE c.business_id=?", Integer.class, bid)).isEqualTo(2);
    // A tuition payment cascades on student deletion, so an FK rejection alone is insufficient.
    jdbc.update("DELETE FROM easy_attendance_events WHERE business_id=?", bid);
    jdbc.update("""
        INSERT INTO easy_tuition_payments(student_id,business_id,target_month,billed_amount)
        SELECT student_id,?,'2026-12',1 FROM easy_students WHERE name=?
        """, bid, last);
    assertThat(call(actor, "f2r_undo", undo).path("error").asText()).contains("다른 기록");
    assertThat(studentCount(first) + studentCount(last)).isEqualTo(2);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_tuition_payments WHERE business_id=?", Integer.class, bid)).isOne();
    jdbc.update("UPDATE coord_jobs SET updated_at=DATE_SUB(NOW(),INTERVAL 11 MINUTE) WHERE job_id=?", draft.get("jobId").asText());
    assertThat(call(actor, "f2r_undo", undo).path("error").asText()).contains("10분");
  }

  @Test
  void givenAnotherBusinessOrOversizedRoster_whenDrafting_thenRejectBeforeSaving() throws Exception {
    var owner = signup("범위 검증");
    var other = signup("다른 범위 검증");
    var actor = consent(owner);
    var request = JSON.createObjectNode().put("requestId", requestId()).put("businessId", business(other));
    var rows = request.putArray("rows");
    for (int i = 0; i < 101; i++) rows.addObject().put("name", "학생" + i);
    assertThatThrownBy(() -> call(actor, "f2r_student_import", request)).isInstanceOf(AccessDeniedException.class);
    request.put("businessId", business(owner));
    assertThat(call(actor, "f2r_student_import", request).path("error").asText()).contains("100행");
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM coord_jobs WHERE request_id=?", Integer.class,
        request.get("requestId").asText())).isZero();
  }

  @Test
  void givenAStudentLinkedOnlyToAnotherAcademy_whenImportingSameNameAndGrade_thenNewHere() throws Exception {
    var other = consent(signup("기존 학원"));
    var request = JSON.createObjectNode().put("requestId", requestId());
    request.putArray("rows").addObject().put("name", "다른학원학생").put("grade", 5);
    var initial = call(other, "f2r_student_import", request);
    assertThat(call(other, "f2r_confirm", approval(initial)).path("status").asText()).isEqualTo("completed");

    var mine = consent(signup("신규 학원"));
    var draft = call(mine, "f2r_student_import", request);
    assertThat(draft.at("/summary/rows/0/status").asText()).isEqualTo("NEW");
    assertThatThrownBy(() -> call(mine, "f2r_confirm", approval(initial))).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void givenConcurrentDrafts_whenAnotherImportConfirmsFirst_thenRequireFreshApproval() throws Exception {
    var actor = consent(signup("중복 방지 학원"));
    var request = JSON.createObjectNode().put("requestId", requestId());
    request.putArray("rows").addObject().put("name", "새초안학생");
    var first = call(actor, "f2r_student_import", request);
    var second = call(actor, "f2r_student_import", request.put("requestId", requestId()));
    assertThat(call(actor, "f2r_confirm", approval(first)).path("status").asText()).isEqualTo("completed");
    assertThat(call(actor, "f2r_confirm", approval(second)).path("error").asText()).contains("새 요청");
    assertThat(studentCount("새초안학생")).isOne();
  }

  @Test
  void givenFullSizePrivateMemos_whenDraftingOneHundredRows_thenStoreCompleteApprovalPlanOnly() throws Exception {
    var actor = consent(signup("백행 검증 학원"));
    var request = JSON.createObjectNode().put("requestId", requestId());
    var rows = request.putArray("rows");
    for (int i = 0; i < 100; i++)
      rows.addObject().put("name", "백행학습자" + i).put("memo", "가".repeat(500));
    var draft = call(actor, "f2r_student_import", request);
    assertThat(draft.at("/summary/rows").size()).isEqualTo(100);
    assertThat(draft.toString()).doesNotContain("가가", "백행학습자");
    assertThat(jdbc.queryForObject("SELECT OCTET_LENGTH(plan_json) FROM coord_jobs WHERE job_id=?", Integer.class,
        draft.path("jobId").asText())).isGreaterThan(65535);
    assertThat(studentCount("백행학습자0")).isZero();
  }

  private ObjectNode approval(JsonNode draft) {
    return JSON.createObjectNode().put("jobId", draft.path("jobId").asText())
        .put("planHash", draft.path("planHash").asText());
  }

  private AuthenticatedPrincipal signup(String academyName) {
    String login = "codi" + requestId().substring(0, 8);
    var user = users.createTutor(new CreateTutorRequest(login, "sample-Test-123", "검증원장", login,
        login + "@example.test", null, academyName));
    return new AuthenticatedPrincipal(user.userId(), login, "TUTOR");
  }

  private long business(AuthenticatedPrincipal p) {
    var academy = academies.findByTutor_UserId(p.userId()).orElseThrow();
    var assigned = links.findAllByAcademy_AcademyIdOrderByBusiness_SortOrderAsc(academy.getAcademyId());
    assertThat(assigned).hasSize(1);
    return assigned.getFirst().getBusiness().getBusinessId();
  }

  private McpOAuth.Identity consent(AuthenticatedPrincipal p) {
    // Obtain a grant through the existing PKCE flow using the authenticated browser principal.
    var previous = SecurityContextHolder.getContext();
    var context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(new UsernamePasswordAuthenticationToken(p, null));
    SecurityContextHolder.setContext(context);
    try {
      String redirect = "https://claude.ai/api/mcp/auth_callback";
      String client = (String) oauth.register(Map.of("client_name", "Codi test", "redirect_uris", List.of(redirect))).get("client_id");
      String verifier = "v".repeat(43);
      var scopes = Set.of(McpOAuth.COORD_DRAFT, McpOAuth.EASY_COLLECT_WRITE);
      String nonce = oauth.pending(p, Map.of("client_id", client, "redirect_uri", redirect, "response_type", "code",
          "code_challenge_method", "S256", "code_challenge", McpOAuth.challenge(verifier), "state", "ci-state",
          "resource", oauth.resource(), "scope", String.join(" ", scopes)));
      String callback = oauth.authorize(p, nonce, scopes, true);
      String code = callback.substring(callback.indexOf("?code=") + 6, callback.indexOf("&state="));
      var token = oauth.token(Map.of("grant_type", "authorization_code", "code", code, "code_verifier", verifier,
          "client_id", client, "redirect_uri", redirect, "resource", oauth.resource()));
      return oauth.authenticate("Bearer " + token.get("access_token"));
    } finally {
      SecurityContextHolder.setContext(previous);
    }
  }

  private JsonNode call(McpOAuth.Identity identity, String tool, ObjectNode request) throws Exception {
    return JSON.valueToTree(gateway.execute(identity, tool, request));
  }

  private int studentCount(String name) {
    return jdbc.queryForObject("SELECT COUNT(*) FROM easy_students WHERE name=?", Integer.class, name);
  }

  private static String requestId() {
    return UUID.randomUUID().toString();
  }
}
