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
@org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
@Transactional
@EnabledIfEnvironmentVariable(named = "F2R_STUDIO_MYSQL_TEST", matches = "true")
@TestPropertySource(properties = {
    "spring.datasource.url=${CODI_ONBOARDING_TEST_URL:jdbc:mysql://127.0.0.1:3318/f2r_studio_test?useUnicode=true&characterEncoding=UTF-8&connectionCollation=utf8mb4_unicode_ci}",
    "spring.datasource.username=${CODI_ONBOARDING_TEST_USER:f2r_test}", "spring.datasource.password=${CODI_ONBOARDING_TEST_PASSWORD:isolated_test_password}",
    "spring.flyway.locations=classpath:db/migration",
    "app.jwt.secret=12345678901234567890123456789012", "app.mcp.enabled=true",
    "app.payment.enabled=true", "app.mcp.allowed-scopes=coord:draft easy-collect:write", "app.mcp.tutor-user-ids="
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
  @Autowired jakarta.persistence.EntityManager entityManager;
  @Autowired org.springframework.test.web.servlet.MockMvc mvc;
  @Autowired f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider jwt;

  private org.springframework.test.web.servlet.ResultActions sendPage(AuthenticatedPrincipal owner,String batch) throws Exception {
    var cookie = new jakarta.servlet.http.Cookie("ACCESS_TOKEN",jwt.issue(owner.userId(),owner.loginId(),owner.role()));
    return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/easy/billing/send/"+batch).cookie(cookie));
  }
  @Autowired f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionSharePage sharePage;
  @org.springframework.test.context.bean.override.mockito.MockitoSpyBean
  f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInviteCipher shareCipher;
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
    var completed = JSON.createObjectNode().put("outcome", "DONE").put("summary", "검수 완료");
    var downloads = completed.putArray("downloads");
    downloads.addObject().put("label", "한글 시험지 HWPX").put("url", "https://feel2real.co.kr/test/exam.hwpx");
    downloads.addObject().put("label", "인쇄용 PDF").put("url", "https://feel2real.co.kr/test/exam.pdf");
    tasks.finish(actor, job, completed);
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
  void givenOwnPassage_whenMakingAndEditingStudyPack_thenOnlyThatAcademyOpensIt() throws Exception {
    // given
    var owner = signup("해설서 시험 학원");
    var other = signup("해설서 다른 학원");
    var identity = consent(owner);
    var guide = call(identity, "f2r_study_pack_format", JSON.createObjectNode().put("part", "GUIDE")).get("sample");
    var workbook = call(identity, "f2r_study_pack_format", JSON.createObjectNode().put("part", "WORKBOOK")).get("sample");
    var request = JSON.createObjectNode();
    request.set("guide", guide);
    request.set("profile", workbook.get("profile"));
    request.set("pack", workbook.get("pack"));

    // when
    var bad = call(identity, "f2r_study_pack_save", JSON.createObjectNode()
        .set("guide", ((ObjectNode) guide.deepCopy()).put("passage", "Other text.")));
    var made = call(identity, "f2r_study_pack_save", request);
    var again = call(identity, "f2r_study_pack_save", request);
    var edit = JSON.createObjectNode().put("packId", made.path("packId").asText());
    edit.putArray("questions").add(((ObjectNode) workbook.at("/pack/questions/0").deepCopy()).put("stem", "빈칸에 들어갈 말은?"));
    var edited = call(identity, "f2r_study_pack_save", edit);

    // then
    assertThat(bad.path("ok").asBoolean()).isFalse();
    assertThat(bad.path("problems").get(0).asText()).contains("원문과 다름");
    assertThat(made.path("ok").asBoolean()).isTrue();
    assertThat(again.path("packId")).isEqualTo(made.path("packId"));
    assertThat(edited.path("changed").get(0).asText()).isEqualTo("1번 문항");
    assertThat(edited.path("changed").size()).isOne();
    assertThat(edited.path("previousId")).isEqualTo(made.path("packId"));
    var bundle = JSON.createObjectNode().put("title", "실전 연습");
    bundle.putArray("packs").addObject().put("packId", edited.path("packId").asText()).putArray("questions").add("1");
    var exam = call(identity, "f2r_study_pack_exam", bundle);
    assertThat(exam.path("questionCount").asInt()).isOne();
    assertThat(exam.has("guideUrl")).isFalse();
    assertThat(call(consent(other), "f2r_study_pack_exam", bundle).path("error").asText()).contains("찾지 못했습니다");
    var mine = call(identity, "f2r_study_pack_read", JSON.createObjectNode());
    assertThat(mine.path("packs").size()).isEqualTo(3);
    assertThat(call(consent(other), "f2r_study_pack_read", JSON.createObjectNode()).path("packs").size()).isZero();
    assertThat(call(consent(other), "f2r_study_pack_read", JSON.createObjectNode().put("packId", made.path("packId").asText()))
        .path("error").asText()).contains("찾지 못했습니다");

    var status = org.springframework.test.web.servlet.result.MockMvcResultMatchers.status();
    String path = java.net.URI.create(edited.path("workbookUrl").asText()).getPath();
    var page = open(owner, path).andExpect(status.isOk()).andReturn().getResponse();
    assertThat(page.getContentAsString(java.nio.charset.StandardCharsets.UTF_8)).contains("빈칸에 들어갈 말은?", "인쇄 · PDF 저장");
    assertThat(page.getHeader("Content-Security-Policy")).startsWith("sandbox").doesNotContain("allow-same-origin");
    open(owner, java.net.URI.create(edited.path("guideUrl").asText()).getPath()).andExpect(status.isOk());
    open(other, path).andExpect(status.isNotFound());
    for (var made2 : java.util.List.of(edited, exam)) {
      String hwpx = java.net.URI.create(made2.path("examHwpxUrl").asText()).getPath();
      var file = open(owner, hwpx).andExpect(status.isOk()).andReturn().getResponse();
      assertThat(file.getHeader("Content-Disposition")).startsWith("attachment").contains(".hwpx");
      assertThat(new String(file.getContentAsByteArray(), 0, 80, java.nio.charset.StandardCharsets.ISO_8859_1))
          .startsWith("PK").contains("mimetypeapplication/hwp+zip");
      open(other, hwpx).andExpect(status.isNotFound());
      open(owner, java.net.URI.create(made2.path("answerHwpxUrl").asText()).getPath()).andExpect(status.isOk());
    }
    var anonymous = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(path)
        .accept("text/html")).andReturn().getResponse();
    assertThat(anonymous.getRedirectedUrl()).startsWith("/?login=required&returnUrl=");
  }

  @Test
  void givenSchoolPreset_whenUserAsksForChanges_thenNextPaperFollowsAndOtherAcademySeesNothing() throws Exception {
    // given
    var owner = signup("프리셋 시험 학원");
    var other = signup("프리셋 다른 학원");
    var identity = consent(owner);
    var sample = call(identity, "f2r_study_pack_format", JSON.createObjectNode().put("part", "PRESET")).get("sample");
    var workbook = call(identity, "f2r_study_pack_format", JSON.createObjectNode().put("part", "WORKBOOK")).get("sample");
    var guide = call(identity, "f2r_study_pack_format", JSON.createObjectNode().put("part", "GUIDE")).get("sample");
    var preset = (ObjectNode) sample.deepCopy();
    preset.set("patterns", workbook.at("/profile/patterns"));

    // when
    var wrong = (ObjectNode) preset.deepCopy();
    ((ObjectNode) wrong.get("layout")).put("line", "wavy");
    var bad = call(identity, "f2r_school_preset_save", JSON.createObjectNode().set("preset", wrong));
    var saved = call(identity, "f2r_school_preset_save", JSON.createObjectNode().set("preset", preset));
    String id = saved.path("presetId").asText();
    var again = call(identity, "f2r_school_preset_save", JSON.createObjectNode().set("preset", preset));
    var all = JSON.createObjectNode().put("allSchools", true).put("note", "배점은 문장 끝에 붙여 주세요.");
    all.putObject("change").putObject("layout").put("points", "inline");
    call(identity, "f2r_school_preset_note", all);
    var one = JSON.createObjectNode().put("presetId", id).put("note", "가운데 줄은 실선으로 해 주세요.");
    one.putObject("change").putObject("layout").put("line", "solid");
    var noted = call(identity, "f2r_school_preset_note", one);
    var phone = call(identity, "f2r_school_preset_note", JSON.createObjectNode().put("presetId", id).put("note", "010-0000-0000으로 연락"));

    // then
    assertThat(bad.path("ok").asBoolean()).isFalse();
    assertThat(bad.path("problems").get(0).asText()).contains("layout.line");
    assertThat(saved.path("version").asInt()).isOne();
    assertThat(again.path("presetId").asText()).isEqualTo(id);
    assertThat(again.path("version").asInt()).isEqualTo(2);
    assertThat(noted.at("/preset/layout/line").asText()).isEqualTo("solid");
    assertThat(noted.at("/preset/layout/points").asText()).isEqualTo("inline");
    assertThat(noted.at("/preset/prefs").size()).isEqualTo(2);
    assertThat(phone.path("error").asText()).contains("연락처");

    var request = JSON.createObjectNode().put("presetId", id);
    request.set("guide", guide);
    request.set("pack", workbook.get("pack"));
    var made = call(identity, "f2r_study_pack_save", request);
    var bundle = JSON.createObjectNode().put("title", "실전 연습").put("presetId", id);
    bundle.putArray("packs").addObject().put("packId", made.path("packId").asText());
    var exam = call(identity, "f2r_study_pack_exam", bundle);
    assertThat(made.path("ok").asBoolean()).isTrue();
    assertThat(made.path("school").asText()).isEqualTo("견본고 고2");
    assertThat(exam.path("presetCheck").toString()).contains("기출 4문항");
    assertThat(sectionOf(owner, exam)).contains("type=\"SOLID\" width=\"0.12 mm\"", "1학기 중간고사 대비 기출예상문제");

    long noteId = noted.path("notes").get(1).path("noteId").asLong();
    call(identity, "f2r_school_preset_note", JSON.createObjectNode().put("removeNoteId", noteId));
    var restored = call(identity, "f2r_school_preset_read", JSON.createObjectNode().put("presetId", id));
    assertThat(restored.at("/preset/layout/line").asText()).isEqualTo("dot");
    assertThat(restored.path("notes").size()).isOne();

    var stranger = consent(other);
    assertThat(call(stranger, "f2r_school_preset_read", JSON.createObjectNode()).path("presets").size()).isZero();
    assertThat(call(stranger, "f2r_school_preset_read", JSON.createObjectNode()).path("allSchoolNotes").size()).isZero();
    assertThat(call(stranger, "f2r_school_preset_read", JSON.createObjectNode().put("presetId", id)).path("error").asText()).contains("찾지 못했습니다");
    assertThat(call(stranger, "f2r_school_preset_note", JSON.createObjectNode().put("removeNoteId",
        restored.path("notes").get(0).path("noteId").asLong())).path("error").asText()).contains("찾지 못했습니다");
    assertThat(call(stranger, "f2r_study_pack_save", request).path("error").asText()).contains("찾지 못했습니다");

    call(identity, "f2r_school_preset_save", JSON.createObjectNode().put("presetId", id).put("remove", true));
    assertThat(call(identity, "f2r_school_preset_read", JSON.createObjectNode()).path("presets").size()).isZero();
    var back = call(identity, "f2r_school_preset_save", JSON.createObjectNode().set("preset", preset));
    assertThat(back.path("presetId").asText()).isEqualTo(id);
    assertThat(back.path("notes").size()).isOne();
  }

  @Test
  void givenStoredTextbookKey_whenGradingPhotos_thenSavedAtOnceUndoableAndKeptAfterTheKeyIsDeleted() throws Exception {
    // given: 원장이 답안지를 한 번 등록한다
    var owner = signup("교재 답안지 학원");
    var stranger = consent(signup("교재 다른 학원"));
    var identity = consent(owner);
    long business = business(owner);
    long student = billingStudent(business, "가명 새싹", null, "ENROLLED");
    var register = JSON.createObjectNode().put("title", "Sample Grammar Starter B");
    register.putArray("studentIds").add(student);
    var unit = register.putArray("units").addObject().put("unit", "Unit 1-1");
    unit.putArray("answers").add(answer("A-1", "③")).add(answer("A-2", "①")).add(answer("B-1", "went")).add(answer("B-2", "gone"));

    // when
    var book = call(identity, "f2r_textbook_save", register);
    var fix = JSON.createObjectNode().put("title", "sample grammar  starter b");
    fix.putArray("units").addObject().put("unit", "unit 1-1").putArray("answers").add(answer("A-2", "②"));
    var fixed = call(identity, "f2r_textbook_save", fix);
    var found = call(identity, "f2r_textbook_find", JSON.createObjectNode().put("studentId", student));
    long keyId = found.at("/textbooks/0/units/0/keyId").asLong();
    var stored = call(identity, "f2r_textbook_find", JSON.createObjectNode().put("keyId", keyId));

    // then: 같은 교재·단원에 보낸 번호만 고쳐진다
    assertThat(book.path("saved").asBoolean()).as(book.toString()).isTrue();
    assertThat(fixed.path("textbookId").asLong()).isEqualTo(book.path("textbookId").asLong());
    assertThat(fixed.at("/changedAnswers/0/before").asText()).isEqualTo("①");
    assertThat(found.at("/textbooks/0/students/0/displayName").asText()).doesNotContain("가명 새싹");
    assertThat(stored.path("answers").size()).isEqualTo(4);
    assertThat(stored.at("/answers/1/answer").asText()).isEqualTo("②");

    // when: 같은 날 두 쪽을 채점하고 첫 쪽을 한 번 더 보낸다
    var pageOne = grade(student, keyId).put("gradedOn", "2026-12-24");
    pageOne.putArray("items").add(item("A-1", "3", "정답")).add(item("A-2", "1", "정답"));
    var pageTwo = grade(student, keyId).put("gradedOn", "2026-12-24");
    pageTwo.putArray("items").add(item("B-1", "went", "오답")).add(item("B-2", "", "확인 필요"));
    var first = call(identity, "f2r_textbook_grade", pageOne);
    var second = call(identity, "f2r_textbook_grade", pageTwo);
    var again = call(identity, "f2r_textbook_grade", pageOne.deepCopy().put("requestId", requestId()));

    // then: 확인 단계 없이 바로 저장되고, 같은 쪽은 한 번만 남는다
    assertThat(first.path("saved").asBoolean()).as(first.toString()).isTrue();
    assertThat(first.path("status").asText()).isEqualTo("completed");
    assertThat(first.path("correct").asInt() + "/" + first.path("total").asInt()).isEqualTo("1/2");
    assertThat(second.path("correct").asInt() + "/" + second.path("total").asInt()).isEqualTo("1/1");
    assertThat(second.at("/needsCheck/0/no").asText()).isEqualTo("B-2");
    assertThat(again.path("saved").asBoolean()).isFalse();
    assertThat(again.at("/result/reused").asBoolean()).isTrue();
    assertThat(gradings(student)).isEqualTo(2);
    assertThat(jdbc.queryForObject("SELECT feedback FROM easy_grading_records WHERE grading_id=?", String.class,
        second.at("/result/gradingId").asLong())).contains("확인 필요(총점에서 뺌): B-2");

    // when / then: 못 읽은 답뿐이면 저장하지 않고, 다른 학원은 답안지도 학생도 못 쓴다
    var blank = grade(student, keyId);
    blank.putArray("items").add(item("Z-1", "1", "정답"));
    assertThat(call(identity, "f2r_textbook_grade", blank).path("error").asText()).contains("저장하지 않았습니다");
    assertThat(call(stranger, "f2r_textbook_find", JSON.createObjectNode()).path("textbooks").size()).isZero();
    assertThat(call(stranger, "f2r_textbook_grade", pageOne.deepCopy()).path("error").asText()).contains("찾지 못했습니다");
    var link = JSON.createObjectNode().put("title", "남의 학생");
    link.putArray("studentIds").add(student);
    assertThat(call(stranger, "f2r_textbook_save", link).has("error")).isTrue();

    // when / then: F2R 관리자가 이 사업체에 넣은 답안지는 원장에게도 보인다
    long adminId = jdbc.queryForObject("SELECT MIN(user_id) FROM users WHERE role='ADMIN'", Long.class);
    var admin = new McpOAuth.Identity("admin-fixture", new AuthenticatedPrincipal(adminId, "admin", "ADMIN"), Set.of(McpOAuth.COORD_DRAFT));
    var byAdmin = JSON.createObjectNode().put("title", "관리자가 넣은 교재").put("businessId", business);
    byAdmin.putArray("units").addObject().put("unit", "1").putArray("answers").add(answer("1", "①"));
    assertThat(call(admin, "f2r_textbook_save", byAdmin).path("saved").asBoolean()).isTrue();
    assertThat(call(identity, "f2r_textbook_find", JSON.createObjectNode().put("query", "관리자가")).path("textbooks").size()).isOne();

    // when: 원장이 첫 쪽을 취소하고 교재를 지운다
    var undone = call(identity, "f2r_undo", JSON.createObjectNode().put("jobId", first.path("jobId").asText()));
    var remove = JSON.createObjectNode().put("textbookId", book.path("textbookId").asLong()).put("remove", true);
    var preview = call(identity, "f2r_textbook_save", remove);
    var before = call(identity, "f2r_textbook_find", JSON.createObjectNode().put("studentId", student));
    call(identity, "f2r_textbook_save", remove.deepCopy().put("confirm", true));

    // then: 취소한 채점만 사라지고, 교재를 지워도 남은 채점은 그대로다
    assertThat(undone.path("status").asText()).as(undone.toString()).isEqualTo("cancelled");
    assertThat(preview.path("needsConfirmation").asBoolean()).isTrue();
    assertThat(before.path("textbooks").size()).isOne();
    assertThat(call(identity, "f2r_textbook_find", JSON.createObjectNode().put("studentId", student)).path("textbooks").size()).isZero();
    assertThat(gradings(student)).isEqualTo(1);
  }

  private static ObjectNode answer(String no, String answer) {
    return JSON.createObjectNode().put("no", no).put("answer", answer);
  }

  private static ObjectNode item(String no, String said, String verdict) {
    return JSON.createObjectNode().put("no", no).put("studentAnswer", said).put("verdict", verdict);
  }

  private static ObjectNode grade(long student, long keyId) {
    return JSON.createObjectNode().put("requestId", requestId()).put("studentId", student).put("keyId", keyId).put("subjectArea", "문법");
  }

  private int gradings(long student) {
    entityManager.flush();
    return jdbc.queryForObject("SELECT COUNT(*) FROM easy_grading_records WHERE student_id=?", Integer.class, student);
  }

  private String sectionOf(AuthenticatedPrincipal owner, JsonNode made) throws Exception {
    var file = open(owner, java.net.URI.create(made.path("examHwpxUrl").asText()).getPath()).andReturn().getResponse().getContentAsByteArray();
    try (var zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(file))) {
      for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
        if (entry.getName().equals("Contents/section0.xml")) return new String(zip.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
      }
    }
    throw new AssertionError("section0.xml");
  }

  @Test
  void givenSubjectSheet_whenMakingAndEditingOneItem_thenOnlyThatItemChangesAndOtherAcademyCannotOpen() throws Exception {
    // given
    var owner = signup("과목 판 시험 학원");
    var other = signup("과목 판 다른 학원");
    var identity = consent(owner);
    var sheet = call(identity, "f2r_study_pack_format", JSON.createObjectNode().put("part", "SUBJECT")).get("sample");

    // when
    var made = call(identity, "f2r_study_pack_save", JSON.createObjectNode().set("sheet", sheet));
    var edit = JSON.createObjectNode().put("packId", made.path("packId").asText());
    edit.putArray("questions").add(((ObjectNode) sheet.at("/exam/items/0").deepCopy()).put("no", 1).put("ask", "새로 바꾼 물음은?"));
    var edited = call(identity, "f2r_study_pack_save", edit);
    var renamed = call(identity, "f2r_study_pack_save", JSON.createObjectNode().put("packId", edited.path("packId").asText())
        .set("sheet", JSON.createObjectNode().put("title", "새 제목")));
    var outOfRange = JSON.createObjectNode().put("packId", made.path("packId").asText());
    outOfRange.putArray("questions").addObject().put("no", 99);

    // then
    assertThat(made.path("ok").asBoolean()).isTrue();
    assertThat(made.path("subject").asText()).isEqualTo(sheet.path("subject").asText());
    assertThat(made.has("workbookUrl")).isFalse();
    assertThat(made.has("examHwpxUrl")).as("그림이 든 문항은 아직 한글 파일이 없다").isFalse();
    assertThat(edited.path("changed").size()).isOne();
    assertThat(edited.path("changed").get(0).asText()).isEqualTo("1번 문항");
    assertThat(renamed.path("title").asText()).isEqualTo("새 제목");
    assertThat(renamed.path("changed").size()).isOne();
    assertThat(call(identity, "f2r_study_pack_save", outOfRange).path("error").asText()).contains("번호");
    var status = org.springframework.test.web.servlet.result.MockMvcResultMatchers.status();
    String path = java.net.URI.create(renamed.path("guideUrl").asText()).getPath();
    var page = open(owner, path).andExpect(status.isOk()).andReturn().getResponse();
    assertThat(page.getContentAsString(java.nio.charset.StandardCharsets.UTF_8)).contains("새로 바꾼 물음은?", "새 제목");
    assertThat(page.getHeader("Content-Security-Policy")).startsWith("sandbox").contains("font-src data:");
    open(other, path).andExpect(status.isNotFound());
  }

  @Test
  void givenAnyNewOwner_whenFindingStudyTopic_thenConceptComesBackAndFeedsASheet() throws Exception {
    // given
    var identity = consent(signup("개념 찾기 시험 학원"));

    // when
    var found = call(identity, "f2r_study_topic", JSON.createObjectNode().put("query", "사씨남정기 인물"));
    var contents = call(identity, "f2r_study_topic", JSON.createObjectNode().put("subject", "통합과학"));
    var topic = found.path("topics").get(0);
    var sheet = JSON.createObjectNode().put("subject", "국어").put("title", topic.path("title").asText());
    sheet.putArray("guide").add(JSON.createObjectNode().put("gist", topic.path("line").asText()))
        .add(JSON.createObjectNode().set("ul", topic.path("points")));
    sheet.putArray("workbook").add(((ObjectNode) JSON.createObjectNode().set("ol", topic.path("points"))).put("blank", true));
    sheet.set("exam", call(identity, "f2r_study_pack_format", JSON.createObjectNode().put("part", "SUBJECT")).at("/sample/exam"));
    var made = call(identity, "f2r_study_pack_save", JSON.createObjectNode().set("sheet", sheet));

    // then
    assertThat(topic.path("title").asText()).isEqualTo("사씨남정기");
    assertThat(contents.path("units").size()).isGreaterThan(5);
    assertThat(made.path("ok").asBoolean()).as(made.toString()).isTrue();
  }

  private org.springframework.test.web.servlet.ResultActions open(AuthenticatedPrincipal p, String path) throws Exception {
    return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(path)
        .cookie(new jakarta.servlet.http.Cookie("ACCESS_TOKEN", jwt.issue(p.userId(), p.loginId(), p.role()))));
  }

  @Test
  void givenTwoPseudonymStudents_whenOneTuitionBillIsApproved_thenOnlyThatStudentGetsTheLink() throws Exception {
    // given
    var owner = signup("한 명 청구 시험 학원");
    var actor = consent(owner);
    long business = business(owner);
    long selected = billingStudent(business, "가명 새싹", 8000L, "ENROLLED");
    long other = billingStudent(business, "가명 나무", 9000L, "ENROLLED");
    String month = "2026-12";
    var req = billRequest(business, month).put("studentId", selected).put("billedAmount", 1000);
    var definition = gateway.tools(actor).stream().filter(tool -> "f2r_tuition_bill_month".equals(tool.get("name")))
        .findFirst().orElseThrow();
    var properties = JSON.valueToTree(definition).path("inputSchema").path("properties").propertyNames();
    assertThat(properties).contains("studentId", "billedAmount").doesNotContain("bankName", "bankAccountNo", "bankAccountHolder");
    var needsSetup = call(actor, "f2r_tuition_bill_month", req);
    assertThat(needsSetup.path("setupUrl").asText()).endsWith("/codi/setup#billing-account");
    assertThat(needsSetup.has("jobId")).isFalse();
    jdbc.update("UPDATE easy_businesses SET billing_bank_name=?,billing_account_no=?,billing_account_holder=? WHERE business_id=?",
        "가명 은행", "000-000-0000", "가명 예금주", business);
    // Setup is committed before the next request in the app. Drop the test transaction’s old account snapshot.
    entityManager.flush();
    entityManager.clear();

    // when
    var draft = call(actor, "f2r_tuition_bill_month", req);
    assertThat(draft.path("jobId").asText()).isNotBlank();
    assertThat(draft.at("/summary/counts/totalAmount").asLong()).isEqualTo(1000L);
    assertThat(draft.at("/summary/counts/links").asLong()).isOne();
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_tuition_payments WHERE business_id=? AND target_month=?",
        Long.class, business, month)).isZero();
    var confirmed = call(actor, "f2r_confirm", approval(draft));
    var retried = call(actor, "f2r_confirm", approval(draft));

    // then
    assertThat(confirmed.path("sendPageUrl").asText())
        .as("청구 승인 상태 %s, 오류 %s", confirmed.path("status").asText(""), confirmed.path("error").asText(""))
        .contains("/easy/billing/send/");
    assertThat(retried.path("sendPageUrl")).isEqualTo(confirmed.path("sendPageUrl"));
    assertThat(jdbc.queryForObject("SELECT billed_amount FROM easy_tuition_payments WHERE business_id=? AND student_id=? AND target_month=?",
        Long.class, business, selected, month)).isEqualTo(1000L);
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM easy_tuition_payments WHERE business_id=? AND student_id=? AND target_month=?",
        Long.class, business, other, month)).isZero();
    assertThat(jdbc.queryForObject("""
        SELECT l.bank_account_no FROM easy_tuition_bill_links l JOIN easy_tuition_payments p USING (payment_id)
        WHERE p.business_id=? AND p.student_id=? AND p.target_month=?
        """, String.class, business, selected, month)).isEqualTo("000-000-0000");
    var page = sendPage(owner, draft.path("jobId").asText())
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk()).andReturn();
    @SuppressWarnings("unchecked")
    var shared = (List<f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionSharePage.Row>)
        page.getModelAndView().getModel().get("rows");
    assertThat(shared).singleElement().satisfies(link -> assertThat(link.amount()).isEqualTo(1000L));
    assertThat(confirmed.toString()).doesNotContain("000-000-0000", "가명 새싹", "가명 나무");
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

  @Test
  void givenOwnerWithOneAcademy_whenBillingOneStudentWithoutBusinessId_thenDraftsInsteadOfServerError() throws Exception {
    // given: 일일 점검과 같은 호출 — businessId 없이 month·studentId만 보낸다.
    var owner = signup("사업체 생략 청구 시험 학원");
    var actor = consent(owner);
    long business = business(owner);
    long student = billingStudent(business, "가명 하늘", 7000L, "ENROLLED");
    var noAccount = JSON.createObjectNode().put("requestId", requestId()).put("month", "2026-12").put("studentId", student);

    // when: 수납 계좌가 없을 때
    var needsSetup = call(actor, "f2r_tuition_bill_month", noAccount);

    // then: 서버 오류가 아니라 계좌 설정 안내
    assertThat(needsSetup.path("needsBankAccount").asBoolean()).isTrue();
    assertThat(needsSetup.path("setupUrl").asText()).endsWith("/codi/setup#billing-account");

    // given: 계좌를 등록한 뒤 새 요청
    registerTestAccount(business);
    entityManager.flush();
    entityManager.clear();
    var req = JSON.createObjectNode().put("requestId", requestId()).put("month", "2026-12").put("studentId", student);

    // when: 같은 requestId로 두 번 부른다
    var draft = call(actor, "f2r_tuition_bill_month", req);
    var replay = call(actor, "f2r_tuition_bill_month", req.deepCopy());

    // then: 원장의 하나뿐인 학원으로 초안이 생기고 재시도는 같은 초안을 돌려준다
    assertThat(draft.path("jobId").asText()).isNotBlank();
    assertThat(draft.at("/summary/target/businessId").asLong()).isEqualTo(business);
    assertThat(draft.at("/summary/counts/totalAmount").asLong()).isEqualTo(7000L);
    assertThat(replay.path("jobId").asText()).isEqualTo(draft.path("jobId").asText());
  }

  private long billingStudent(long business, String name, Long fee, String status) {
    jdbc.update(
        "INSERT INTO easy_students(name,school,grade,status,monthly_fee) VALUES (?,'',1,?,?)",
        name,
        status,
        fee);
    long id =
        jdbc.queryForObject(
            "SELECT MAX(student_id) FROM easy_students WHERE name=?", Long.class, name);
    jdbc.update(
        "INSERT INTO easy_student_weekday_schedules(student_id,business_id) VALUES (?,?)",
        id,
        business);
    return id;
  }

  private ObjectNode billRequest(long bid, String month) {
    return JSON.createObjectNode()
        .put("requestId", requestId())
        .put("businessId", bid)
        .put("month", month);
  }

  private void registerTestAccount(long business) {
    jdbc.update("UPDATE easy_businesses SET billing_bank_name=?, billing_account_no=?, billing_account_holder=? WHERE business_id=?",
        "테스트은행", "0".repeat(6) + "5678", "수납계좌", business);
  }

  @Test
  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
  void givenMixedFeesAndExistingBill_whenApproved_thenOnlyNewAmountsAndMissingLinksAreCreated()
      throws Exception {
    var owner = signup("월 청구 검증");
    long bid = business(owner);
    var actor = consent(owner);
    var other = signup("다른 청구 학원");
    billingStudent(business(other), "다른원생", 900L, "ENROLLED");
    long first = billingStudent(bid, "기본학생", 30000L, "ENROLLED");
    long existing = billingStudent(bid, "기존청구학생", 50000L, "ENROLLED");
    billingStudent(bid, "미정학생", null, "ENROLLED");
    billingStudent(bid, "퇴원학생", 1000L, "WITHDRAWN");
    String month = "2026-12";
    jdbc.update(
        "INSERT INTO easy_tuition_payments(student_id,business_id,target_month,billed_amount,paid_amount) VALUES (?,?,?,?,?)",
        existing,
        bid,
        month,
        24000,
        4000);
    assertThat(
            call(actor, "f2r_tuition_bill_month", billRequest(bid, month).put("dueDays", 61))
                .path("error")
                .asText())
        .contains("60");
    var noLinks =
        call(actor, "f2r_tuition_bill_month", billRequest(bid, month).put("withLinks", false));
    assertThat(noLinks.path("needsBankAccount").asBoolean(true)).isFalse();
    assertThat(noLinks.at("/summary/counts/links").asInt()).isZero();
    var req = billRequest(bid, month);
    var incomplete = call(actor, "f2r_tuition_bill_month", req);
    assertThat(incomplete.path("needsBankAccount").asBoolean()).isTrue();
    assertThat(incomplete.has("jobId")).isFalse();
    registerTestAccount(bid);
    var draft = call(actor, "f2r_tuition_bill_month", req);
    assertThat(draft.at("/summary/counts/newBills").asInt()).as(draft.toString()).isOne();
    assertThat(draft.at("/summary/counts/totalAmount").asLong()).isEqualTo(30000);
    assertThat(draft.at("/summary/counts/existing").asInt()).isOne();
    assertThat(draft.at("/summary/counts/noFee").asInt()).isOne();
    assertThat(draft.at("/summary/counts/links").asInt()).isEqualTo(2);
    assertThat(draft.toString()).doesNotContain("123-45678", "퇴원학생", "기본학생", "다른원생");
    var done = call(actor, "f2r_confirm", approval(draft));
    assertThat(done.path("sendPageUrl").asText())
        .as(done.toString())
        .endsWith("/easy/billing/send/" + draft.get("jobId").asText());
    assertThat(call(actor, "f2r_confirm", approval(draft)).path("sendPageUrl"))
        .isEqualTo(done.get("sendPageUrl"));
    assertThat(
            jdbc.queryForObject(
                "SELECT billed_amount FROM easy_tuition_payments WHERE business_id=? AND student_id=?",
                Long.class,
                bid,
                existing))
        .isEqualTo(24000);
    var repeated = call(actor, "f2r_tuition_bill_month", billRequest(bid, month));
    assertThat(repeated.at("/summary/counts/links").asInt()).isZero();
    var next = call(actor, "f2r_tuition_bill_month", billRequest(bid, "2027-01"));
    assertThat(next.at("/summary/title").asText()).contains("테스트은행 ****5678");

    String job = draft.get("jobId").asText();
    var status = org.springframework.test.web.servlet.result.MockMvcResultMatchers.status();
    var response = sendPage(owner, job).andExpect(status.isOk()).andReturn();
    @SuppressWarnings("unchecked")
    var page =
        (List<
                f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionSharePage
                    .Row>)
            response.getModelAndView().getModel().get("rows");
    assertThat(page).hasSize(2);
    var row = page.getFirst();
    String token = row.path().substring("/pay/".length());
    assertThat(row.code()).matches("[0-9]{4}");
    assertThat(row.maskedName()).contains("*");
    byte[] enc =
        jdbc.queryForObject(
            "SELECT share_token_enc FROM easy_tuition_bill_links WHERE link_id=?",
            byte[].class,
            row.id());
    assertThat(enc).isNotEmpty();
    assertThat(new String(enc, java.nio.charset.StandardCharsets.ISO_8859_1)).doesNotContain(token);
    assertThat(
            jdbc.queryForObject(
                "SELECT CONCAT(plan_json,result_json) FROM coord_jobs WHERE job_id=?",
                String.class,
                job))
        .doesNotContain(token);
    var html = response.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    assertThat(html)
        .contains("카톡으로 보내기", row.maskedName(), row.code(), row.path())
        .doesNotContain("기본학생", "카드 결제");
    sendPage(other, job).andExpect(status.isForbidden());
    assertThatThrownBy(() -> sharePage.rows(other, job)).isInstanceOf(AccessDeniedException.class);
    jdbc.update(
        "UPDATE coord_jobs SET result_json=JSON_SET(result_json,'$.shareUntil','2020-01-01T00:00:00') WHERE job_id=?",
        job);
    sendPage(owner, job).andExpect(status.isGone());
    jdbc.update(
        "UPDATE easy_tuition_bill_links SET share_until=NOW()-INTERVAL 1 SECOND WHERE link_id=?",
        row.id());
    sharePage.clearExpired();
    assertThat(
            jdbc.queryForObject(
                "SELECT share_token_enc IS NULL AND share_until IS NULL FROM easy_tuition_bill_links WHERE link_id=?",
                Boolean.class,
                row.id()))
        .isTrue();

    var fee =
        JSON.createObjectNode()
            .put("requestId", requestId())
            .put("businessId", bid)
            .put("studentId", first)
            .put("action", "UPDATE")
            .put("monthlyFee", 123);
    var change = call(actor, "f2r_student_change", fee);
    assertThat(call(actor, "f2r_confirm", approval(change)).path("status").asText())
        .isEqualTo("completed");
    assertThat(
            jdbc.queryForObject(
                "SELECT monthly_fee FROM easy_students WHERE student_id=?", Long.class, first))
        .isEqualTo(123);
    fee.put("requestId", requestId()).putNull("monthlyFee");
    assertThat(
            call(actor, "f2r_confirm", approval(call(actor, "f2r_student_change", fee)))
                .path("status")
                .asText())
        .isEqualTo("completed");
    assertThat(
            jdbc.queryForObject(
                "SELECT monthly_fee FROM easy_students WHERE student_id=?", Long.class, first))
        .isNull();
  }

  @Test
  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
  void givenTwoBills_whenSecondShareFails_thenAllPaymentsAndLinksRollBack() throws Exception {
    var owner = signup("링크 원자성 검증");
    var actor = consent(owner);
    long bid = business(owner);
    billingStudent(bid, "검증첫째", 100L, "ENROLLED");
    billingStudent(bid, "검증둘째", 200L, "ENROLLED");
    registerTestAccount(bid);
    var draft = call(actor, "f2r_tuition_bill_month", billRequest(bid, "2026-12"));
    org.mockito.Mockito.doCallRealMethod()
        .doThrow(new IllegalStateException("암호화 실패 검증"))
        .when(shareCipher)
        .encrypt(
            org.mockito.ArgumentMatchers.anyString(),
            org.mockito.ArgumentMatchers.startsWith("tuition/"),
            org.mockito.ArgumentMatchers.anyLong());
    assertThat(call(actor, "f2r_confirm", approval(draft)).path("error").asText())
        .contains("암호화 실패");
    assertThat(
            jdbc.queryForObject(
                "SELECT COUNT(*) FROM easy_tuition_payments WHERE business_id=?", Long.class, bid))
        .isZero();
    assertThat(
            jdbc.queryForObject(
                "SELECT status FROM coord_jobs WHERE job_id=?",
                String.class,
                draft.get("jobId").asText()))
        .isEqualTo("review_required");
  }

  @Test
  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
  void givenDeposits_whenCheckedAndDecided_thenUniqueMatchesApplyOnceAndReviewsNeedConfirmation()
      throws Exception {
    var owner = signup("입금 대조 검증");
    var actor = consent(owner);
    long bid = business(owner);
    for (int i = 1; i <= 3; i++) billingStudent(bid, "수납학생" + i, (long) i * 100, "ENROLLED");
    var today = java.time.LocalDate.now();
    String month = java.time.YearMonth.from(today).toString();
    registerTestAccount(bid);
    var bill = call(actor, "f2r_tuition_bill_month", billRequest(bid, month));
    assertThat(call(actor, "f2r_confirm", approval(bill)).path("status").asText())
        .isEqualTo("completed");
    var req =
        JSON.createObjectNode()
            .put("businessId", bid)
            .put("siteCode", "KB_BANK")
            .put("dataset", "BANK_ACCOUNT")
            .put("accountRef", "테스트")
            .put("from", today.toString())
            .put("to", today.toString())
            .put("expectedCount", 3)
            .put("expectedTotal", 600)
            .put("idempotencyKey", requestId());
    var rows = req.putArray("rows");
    for (int i = 1; i <= 3; i++)
      rows.addObject()
          .put("date", today.toString())
          .put("direction", "IN")
          .put("amount", 100 * i)
          .put("counterparty", i == 1 ? "수납학생1" : "입금자");
    var saved = call(actor, "save_easy_site_rows", req);
    assertThat(saved.path("next").asText()).as(saved.toString()).contains("입금 확인도 할까요?");
    assertThat(
            jdbc.queryForObject(
                "SELECT SUM(paid_amount) FROM easy_tuition_payments WHERE business_id=?",
                Long.class,
                bid))
        .isZero();
    var checkReq = billRequest(bid, month);
    var response = call(actor, "f2r_tuition_deposit_check", checkReq);
    var receipt = response.path("depositSummary");
    assertThat(receipt.path("autoRecorded").size()).as(response.toString()).isOne();
    assertThat(receipt.toString()).doesNotContain("수납학생1", "입금자");
    assertThat(receipt.path("review").size()).isEqualTo(2);
    assertThat(receipt.path("review").get(0).path("reason").asText()).isEqualTo("AMOUNT_ONLY");
    assertThat(receipt.path("unpaidCount").asInt()).isEqualTo(2);
    assertThat(call(actor, "f2r_tuition_deposit_check", checkReq).get("depositSummary"))
        .isEqualTo(receipt);
    assertThat(
            call(actor, "f2r_tuition_deposit_check", billRequest(bid, month))
                .at("/depositSummary/autoRecorded")
                .size())
        .isZero();
    int i = 0;
    for (var match : receipt.get("review")) {
      String action = i++ == 0 ? "CONFIRM" : "DISMISS";
      var decision =
          JSON.createObjectNode()
              .put("matchId", match.get("matchId").longValue())
              .put("decision", action);
      var draft = call(actor, "f2r_tuition_deposit_decide", decision);
      assertThat(draft.path("status").asText()).as(draft.toString()).isEqualTo("review_required");
      assertThat(
              jdbc.queryForObject(
                  "SELECT status FROM easy_tuition_deposit_matches WHERE match_id=?",
                  String.class,
                  match.get("matchId").longValue()))
          .isEqualTo("REVIEW");
      assertThat(call(actor, "f2r_confirm", approval(draft)).path("status").asText())
          .isEqualTo("completed");
      assertThat(
              jdbc.queryForObject(
                  "SELECT status FROM easy_tuition_deposit_matches WHERE match_id=?",
                  String.class,
                  match.get("matchId").longValue()))
          .isEqualTo(action.equals("CONFIRM") ? "CONFIRMED" : "DISMISSED");
    }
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
