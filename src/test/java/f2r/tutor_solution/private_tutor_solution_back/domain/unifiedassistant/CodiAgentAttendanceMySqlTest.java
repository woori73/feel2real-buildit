package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.dto.CreateTutorRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT,
    properties = {
      "server.address=127.0.0.1",
      "server.port=18179",
      "app.jwt.secure-cookie=false",
      "buildit.unified-assistant.allowed-origins=http://127.0.0.1:18179",
      "app.mcp.enabled=true",
      "app.payment.enabled=true",
      "app.payment.card-test=true",
      "app.mcp.allowed-scopes=coord:draft,academy:manage",
      "app.jwt.secret=12345678901234567890123456789012",
      "spring.datasource.url=${CODI_AGENT_TEST_URL}",
      "spring.datasource.username=${CODI_ONBOARDING_TEST_USER:f2r_test}",
      "spring.datasource.password=${CODI_ONBOARDING_TEST_PASSWORD:isolated_test_password}",
      "spring.flyway.locations=classpath:db/migration"
    })
@EnabledIfEnvironmentVariable(named = "CODI_AGENT_TEST_URL", matches = ".+")
class CodiAgentAttendanceMySqlTest {
  @Autowired CodiAgentConversation pilot;
  @Autowired f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp bridge;
  @Autowired CodiAppAccess access;
  @Autowired f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider tokens;
  @Autowired CodiFirstSetup setup;
  @Autowired UserService users;
  @Autowired AcademyRepository academies;
  @Autowired AdminSessionValidator stamps;
  @Autowired EasyAttendanceService attendance;
  @Autowired JdbcTemplate db;
  @MockitoBean AcademyAssistantAdapter academyCraft;
  @MockitoBean CodiMessages messages;

  @Autowired f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.CodiDemoTuition demo;
  @Autowired tools.jackson.databind.ObjectMapper json;

  @Autowired CodiMemories memories;

  @Test
  void givenCombinedHomepageAndFakeOwner_whenRehearsingOnPhone_thenOnlyReviewedDraftIsPublic() throws Exception {
    assertThat(db.queryForObject("SELECT DATABASE()",String.class)).startsWith("codi_agent_");
    String login = "show" + UUID.randomUUID().toString().substring(0,8);
    var user = users.createTutor(new CreateTutorRequest(login,"sample-Test-123","시연 원장",login,
        login+"@example.test",null,"가명 달빛학원"));
    var owner = new AuthenticatedPrincipal(user.userId(),login,"TUTOR",stamps.stampFor(user.userId()));
    long academy = academies.findByTutor_UserId(owner.userId()).orElseThrow().getAcademyId();
    when(academyCraft.codiOwnerAcademyId(any())).thenReturn(academy);
    ReflectionTestUtils.setField(access,"academyIds",Set.of(academy));
    String grant = UUID.randomUUID().toString(), room = UUID.randomUUID().toString();
    db.update("INSERT INTO mcp_grants(id,user_id,client_id,credential_stamp,user_role,scopes,expires_at) VALUES (?,?,'f2r-codi-agent',?,'TUTOR','coord:draft academy:manage',NOW()+INTERVAL 1 DAY)",
        grant,user.userId(),owner.credentialStamp());
    db.update("INSERT INTO codi_agent_rooms(id,owner_id,academy_id,grant_id) VALUES (?,?,?,?)",room,user.userId(),academy,grant);
    assertThat(pilot.connected(owner, academy)).isTrue();
    db.update("UPDATE academies SET status='DRAFT' WHERE academy_id=?",academy);
    memories.save(owner,UUID.randomUUID(),new CodiMemories.Draft(CodiMemories.Category.OWNER,"홈페이지 색상","남색을 선호합니다"),null,false);
    org.mockito.stubbing.Answer<CodiMessages.Reply> homepageTurn = call -> {
      String q = call.getArgument(1);
      var turn = (f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp.Turn)call.getArgument(3);
      var args = json.createObjectNode();
      String tool, answer;
      if (q.contains("만들어")) {
        assertThat((String)call.getArgument(5)).contains("남색");
        bridge.call(turn,"academy_homepage_read",args);
        tool = "academy_homepage_generate"; args.put("intro","가명 달빛학원에서 함께 배웁니다.");
        args.putObject("colors").put("primary","#223355");
        answer = "첫 작업본을 만들었어요.";
      } else if (q.contains("상담")) {
        tool = "academy_homepage_design";
        args.putObject("colors").put("primary","#30785a");
        args.putObject("cta").put("title","상담 신청");
        answer = "색과 상담 버튼을 바꿨어요.";
      } else if (q.contains("사진")) {
        assertThat(call.<CodiGradingPhotos>getArgument(2).singleImage()).isNotNull();
        tool = "academy_homepage_photo"; args.put("slot","principal"); answer = "첨부 사진을 넣었어요.";
      } else if (q.contains("취소")) {
        tool = "academy_homepage_undo"; answer = "직전 사진을 되돌렸어요.";
      } else {
        tool = "academy_homepage_publish"; answer = "작업본을 확인하고 게시해 주세요.";
      }
      args.put("revision",db.queryForObject("SELECT revision FROM academy_working_copy WHERE academy_id=?",Long.class,academy));
      var receipt = bridge.call(turn,tool,args);
      assertThat(json.valueToTree(receipt).has("error")).isFalse();
      if (tool.endsWith("_photo")) assertThat(json.valueToTree(receipt).path("status").asText()).isEqualTo("draft_updated");
      if (tool.endsWith("_undo")) assertThat(db.queryForObject("SELECT COALESCE(staged_media_json, JSON_OBJECT()) FROM academy_working_copy WHERE academy_id=?",String.class,academy)).isEqualTo("{}");
      assertThat(academies.findById(academy).orElseThrow().getStatus().name()).isEqualTo("DRAFT");
      return new CodiMessages.Reply(answer,"mock");
    };
    when(messages.answer(anyList(),anyString(),nullable(CodiGradingPhotos.class),any(),any())).thenAnswer(homepageTurn);
    when(messages.answer(anyList(),anyString(),nullable(CodiGradingPhotos.class),any(),any(),anyString())).thenAnswer(homepageTurn);
    var capture=new ProcessBuilder("node","e2e/unified-assistant/codi-homepage-combined.cjs");
    capture.environment().put("CODI_TEST_SESSION",tokens.issue(owner.userId(),login,owner.role(),owner.credentialStamp()));
    capture.environment().put("CODI_TEST_SETUP",owner.userId()+"-"+academy);
    var proc=capture.redirectErrorStream(true).start();
    if (!proc.waitFor(110,java.util.concurrent.TimeUnit.SECONDS)) proc.destroyForcibly().waitFor();
    assertThat(proc.exitValue()).as(new String(proc.getInputStream().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8)).isZero();
    var published=academies.findById(academy).orElseThrow();
    assertThat(published.getStatus().name()).isEqualTo("PUBLISHED");
    assertThat(published.getIntro()).contains("가명 달빛학원");
    assertThat(published.getPrincipalPhotoStorageKey()).isNull();
    assertThat(published.getPageSettings().builderDraft()).containsEntry("colorPrimary","#30785a").containsEntry("ctaTitle","상담 신청");
  }

  @Test
  void givenFakeOwner_whenApprovingRememberingAndChangingConsent_thenFreshChatAnd390pxScreenUseOnlyAllowedCards() throws Exception {
    assertThat(db.queryForObject("SELECT DATABASE()",String.class)).startsWith("codi_agent_");
    String login = "memo" + UUID.randomUUID().toString().substring(0,8);
    var u = users.createTutor(new CreateTutorRequest(login,"sample-Test-123","가명 원장",login,
        login+"@example.test",null,"가명 별빛학원"));
    var owner = new AuthenticatedPrincipal(u.userId(),login,"TUTOR",stamps.stampFor(u.userId()));
    long academy = academies.findByTutor_UserId(owner.userId()).orElseThrow().getAcademyId();
    when(academyCraft.codiOwnerAcademyId(any())).thenReturn(academy);
    ReflectionTestUtils.setField(access,"academyIds",Set.of(academy));
    String room=UUID.randomUUID().toString(), grant=UUID.randomUUID().toString();
    db.update("INSERT INTO mcp_grants(id,user_id,client_id,credential_stamp,user_role,scopes,expires_at) VALUES (?,?,'f2r-codi-agent',?,'TUTOR','coord:draft',NOW()+INTERVAL 1 DAY)",
        grant,u.userId(),owner.credentialStamp());
    db.update("INSERT INTO codi_agent_rooms(id,owner_id,academy_id,grant_id) VALUES (?,?,?,?)",room,u.userId(),academy,grant);
    var args=json.createObjectNode().put("category","STUDENT").put("subject","시연별 어머님").put("note","전화 상담을 선호해요.");
    try(var active=bridge.open(owner,academy,grant)) {
      assertThat(bridge.call(active,CodiMemories.TOOL,args).toString()).contains("AWAITING_OWNER_BUTTON");
      assertThat(memories.settings(owner).cards()).isEmpty();
      var approval=active.decisions().getFirst();
      bridge.approve(owner,academy,grant,approval);
      bridge.approve(owner,academy,grant,approval);
    }
    assertThat(memories.settings(owner).cards()).hasSize(1);
    var other=new AuthenticatedPrincipal(461L,"other-demo","ADMIN");
    UUID card=UUID.fromString(memories.settings(owner).cards().getFirst().id());
    assertThatThrownBy(()->memories.reveal(other,card)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    assertThat(memories.settings(other).cards()).isEmpty();
    // A fresh conversation has no messages, so this fact can come only from the approved memory.
    when(messages.answer(anyList(),anyString(),isNull(),any(),any(),anyString())).thenAnswer(call -> {
      assertThat((List<?>)call.getArgument(0)).isEmpty();
      assertThat((String)call.getArgument(1)).isEqualTo("시연별 어머님 상담 준비해 줘");
      assertThat((String)call.getArgument(5)).contains("전화 상담을 선호해요.");
      return new CodiMessages.Reply("시연별 어머님께는 전화 상담을 제안하세요.","mock");
    });
    var answer=pilot.send(owner,academy,new CodiWorkAgent.Request(UUID.randomUUID(),null,"시연별 어머님 상담 준비해 줘",null),null);
    assertThat(answer.message()).contains("전화 상담");
    var capture=new ProcessBuilder("node","e2e/unified-assistant/codi-memory-live.cjs");
    capture.environment().put("CODI_TEST_SESSION",tokens.issue(owner.userId(),login,owner.role(),owner.credentialStamp()));
    var process=capture.redirectErrorStream(true).start();
    if (!process.waitFor(60,java.util.concurrent.TimeUnit.SECONDS)) process.destroyForcibly().waitFor();
    assertThat(process.exitValue()).as(new String(process.getInputStream().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8)).isZero();
    var contact=CodiMemories.Category.CONTACT;
    assertThat(memories.export(owner,contact)).hasSize(1);
    assertThat(memories.settings(owner).cards().stream().filter(c->c.category()==contact).findFirst().orElseThrow().note())
        .isEqualTo("•••• 0046");
    String phone="01000000046";
    assertThat(memories.context(owner,"시연별 어머님 연락처 알려 줘",false).prompt()).contains(phone);
    assertThat(memories.context(owner,"다른 분 연락처 알려 줘",false).prompt()).doesNotContain(phone);
    assertThat(db.queryForObject("SELECT COUNT(*) FROM codi_memory_choices WHERE owner_id=? AND category='CONTACT' AND enabled AND notice_version=?",
        Integer.class,u.userId(),CodiMemories.VERSION)).isOne();
    memories.configure(owner,contact,false,false,null);
    assertThat(memories.context(owner,"시연별 어머님 연락처 알려 줘",true).prompt()).doesNotContain(phone);
    assertThat(memories.export(owner,contact)).hasSize(1);
    memories.erase(owner,contact,null);
    assertThat(memories.export(owner,contact)).isEmpty();
    memories.configure(owner,CodiMemories.Category.STUDENT,false,true,null);
    assertThat(memories.settings(owner).cards()).isEmpty();
  }

  @Autowired f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiHometaxJobs hometax;
  @Autowired f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordPcTaskService pc;

  @Test
  void givenApprovedFakeAcademyJob_whenPcSendsActualBrowserFrames_thenOwnersPhoneShowsTheForm() throws Exception {
    assertThat(db.queryForObject("SELECT DATABASE()",String.class)).startsWith("codi_agent_");
    String login = "screen" + UUID.randomUUID().toString().substring(0,8);
    var u = users.createTutor(new CreateTutorRequest(login,"sample-Test-123","시연 원장",login,
        login + "@example.test",null,"가명 화면 학원"));
    var owner = new AuthenticatedPrincipal(u.userId(),login,"TUTOR",stamps.stampFor(u.userId()));
    long academy = academies.findByTutor_UserId(u.userId()).orElseThrow().getAcademyId();
    var worker = new AuthenticatedPrincipal(901L,"demo-screen-worker","ADMIN");
    when(academyCraft.codiOwnerAcademyId(any())).thenReturn(academy);
    ReflectionTestUtils.setField(access,"academyIds",Set.of(academy));
    ReflectionTestUtils.setField(demo,"demoAcademy",academy);
    setup.saveProfile(owner.forCodiAcademy(academy),new CodiFirstSetup.Profile("가명 화면 학원",null));
    var job = (String) hometax.queue(owner,academy,UUID.randomUUID().toString()).get("jobId");
    var claim = pc.claim(worker,job,"ACADEMY_PC","시연 PC");
    var browser = new ProcessBuilder("node","e2e/unified-assistant/codi-work-screen-live.cjs");
    browser.environment().put("CODI_SCREEN_JOB",job);
    browser.environment().put("CODI_SCREEN_TICKET",(String) claim.get("screen_ticket"));
    browser.environment().put("CODI_TEST_SESSION",tokens.issue(owner.userId(),login,owner.role(),owner.credentialStamp()));
    var process = browser.redirectErrorStream(true).start();
    if (!process.waitFor(60,java.util.concurrent.TimeUnit.SECONDS)) process.destroyForcibly().waitFor();
    assertThat(process.exitValue()).as(new String(process.getInputStream().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8)).isZero();
    pc.finish(worker,job,json.createObjectNode().put("outcome","DONE"));
  }

  @Test
  void givenFakeAcademy_whenDraftChangesAfterReview_thenOnlyFreshOwnerCardPublishes() throws Exception {
    assertThat(db.queryForObject("SELECT DATABASE()",String.class)).startsWith("codi_agent_");
    String login = "web" + UUID.randomUUID().toString().substring(0,8);
    var user = users.createTutor(new CreateTutorRequest(login,"sample-Test-123","시연 원장",login,
        login + "@example.test",null,"가명 달빛학원"));
    var owner = new AuthenticatedPrincipal(user.userId(),login,"TUTOR",stamps.stampFor(user.userId()));
    long academy = academies.findByTutor_UserId(owner.userId()).orElseThrow().getAcademyId();
    when(academyCraft.codiOwnerAcademyId(any())).thenReturn(academy);
    ReflectionTestUtils.setField(access,"academyIds",Set.of(academy));
    String grant = UUID.randomUUID().toString(), room = UUID.randomUUID().toString();
    db.update("INSERT INTO mcp_grants(id,user_id,client_id,credential_stamp,user_role,scopes,expires_at) VALUES (?,?,'f2r-codi-agent',?,'TUTOR','academy:manage',NOW()+INTERVAL 1 DAY)",
        grant,user.userId(),owner.credentialStamp());
    db.update("INSERT INTO codi_agent_rooms(id,owner_id,academy_id,grant_id) VALUES (?,?,?,?)",
        room,user.userId(),academy,grant);
    java.util.function.Supplier<Long> revision = () -> db.queryForObject(
        "SELECT revision FROM academy_working_copy WHERE academy_id=?",Long.class,academy);
    java.util.function.Supplier<String> live = () -> academies.findById(academy).orElseThrow().getIntro();
    db.update("UPDATE academies SET status='DRAFT' WHERE academy_id=?",academy);
    String first = "가명 달빛학원 첫 소개", finalText = "가명 달빛학원 수정한 소개";
    try(var turn = bridge.open(owner,academy,grant)) {
      bridge.call(turn,"academy_homepage_read",json.createObjectNode());
      bridge.call(turn,"academy_homepage_draft",json.createObjectNode().put("revision",revision.get()).put("intro",first));
      assertThat(live.get()).isNotEqualTo(first);
      bridge.call(turn,"academy_homepage_publish",json.createObjectNode().put("revision",revision.get()));
      var stale = turn.decisions().getFirst();
      bridge.call(turn,"academy_homepage_draft",json.createObjectNode().put("revision",revision.get()).put("intro",finalText));
      assertThatThrownBy(() -> bridge.approve(owner,academy,grant,stale)).isInstanceOf(IllegalStateException.class);
      assertThat(live.get()).isNotEqualTo(finalText);
    }
    when(messages.answer(anyList(),anyString(),isNull(),any(),any())).thenAnswer(call -> {
      bridge.call(call.getArgument(3),"academy_homepage_publish",json.createObjectNode().put("revision",revision.get()));
      return new CodiMessages.Reply("작업본을 확인해 주세요.","mock");
    });
    var answer = pilot.send(owner,academy,new CodiWorkAgent.Request(UUID.randomUUID(),null,"홈페이지 게시해 줘",null),null);
    var card = answer.cards().getFirst();
    assertThat(card.type()).isEqualTo("HOMEPAGE_PUBLISH");
    assertThat(card.summary()).contains("학원 소개").doesNotContain("confirm_token");
    assertThat(live.get()).isNotEqualTo(finalText);
    var capture = new ProcessBuilder("node","e2e/unified-assistant/codi-homepage-live.cjs");
    capture.environment().put("CODI_TEST_SESSION",tokens.issue(owner.userId(),login,owner.role(),owner.credentialStamp()));
    capture.environment().put("CODI_TEST_SETUP",owner.userId()+"-"+academy);
    var process = capture.redirectErrorStream(true).start();
    if (!process.waitFor(60,java.util.concurrent.TimeUnit.SECONDS)) process.destroyForcibly().waitFor();
    assertThat(process.exitValue()).as(new String(process.getInputStream().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8)).isZero();
    assertThat(live.get()).isEqualTo(finalText);
    assertThat(academies.findById(academy).orElseThrow().getStatus().name()).isEqualTo("PUBLISHED");
    assertThat(pilot.resume(owner,academy).stream().flatMap(c -> c.turns().stream()).flatMap(t -> t.cards().stream()))
        .isEmpty();
  }

  @Test
  void givenDemoOwner_whenReviewingFiveQuestionsAndFakeBill_thenOnlyOwnerCanPublishAndOpenShare() throws Exception {
    assertThat(db.queryForObject("SELECT DATABASE()", String.class)).startsWith("codi_agent_");
    var login = "demo" + UUID.randomUUID().toString().substring(0, 8);
    var user = users.createTutor(new CreateTutorRequest(login,"sample-Test-123","시연 원장",login,
        login + "@example.test",null,"시연 학원"));
    var owner = new AuthenticatedPrincipal(user.userId(),login,"TUTOR",stamps.stampFor(user.userId()));
    long academy = academies.findByTutor_UserId(owner.userId()).orElseThrow().getAcademyId();
    when(academyCraft.codiOwnerAcademyId(owner)).thenReturn(academy);
    when(academyCraft.codiOwnerAcademyId(owner.forCodiAcademy(academy))).thenReturn(academy);
    ReflectionTestUtils.setField(access,"academyIds",Set.of(academy));
    ReflectionTestUtils.setField(demo,"demoAcademy",academy);
    setup.saveProfile(owner.forCodiAcademy(academy),new CodiFirstSetup.Profile("시연 학원",null));
    long business = db.queryForObject("SELECT business_id FROM academy_easy_business_links WHERE academy_id=?",Long.class,academy);
    db.update("INSERT INTO easy_students(name,memo) VALUES ('시연별',?)",login);
    long student = db.queryForObject("SELECT student_id FROM easy_students WHERE memo=?",Long.class,login);
    db.update("INSERT INTO easy_tuition_payments(student_id,business_id,target_month,billed_amount,memo) VALUES (?,?,?,?,?)",
        student,business,java.time.YearMonth.now(f2r.tutor_solution.private_tutor_solution_back.config.KstTime.ZONE).toString(),1200,"CODI_DEMO_ONLY");
    String grant = UUID.randomUUID().toString();
    db.update("INSERT INTO mcp_grants(id,user_id,client_id,credential_stamp,user_role,scopes,expires_at) VALUES (?,?,'f2r-codi-agent',?,'TUTOR','coord:draft',NOW()+INTERVAL 1 DAY)",
        grant,owner.userId(),owner.credentialStamp());
    var args = json.createObjectNode().put("title","시연 영어 5문항 " + login.substring(4,8));
    String title = args.get("title").asText();
    var questions = args.putArray("questions");
    for(int n=1;n<=5;n++) {
      var q = questions.addObject().put("prompt","시연 질문 "+n).put("answerKey","A")
          .put("explanation","정답 A · 예시").put("points",2);
      q.putArray("choices").add("one").add("two").add("three").add("four").add("five");
    }
    try(var turn = bridge.open(owner,academy,grant)) {
      bridge.call(turn,"f2r_demo_exam_prepare",args);
      bridge.call(turn,"f2r_demo_payment_prepare",json.createObjectNode());
      assertThat(turn.decisions()).hasSize(2);
      assertThat(db.queryForObject("SELECT COUNT(*) FROM tp_exams WHERE title=?",Integer.class,title)).isZero();
      bridge.approve(owner,academy,grant,turn.decisions().getFirst());
      assertThat(db.queryForList("SELECT q.prompt FROM tp_questions q JOIN tp_exams e ON e.exam_id=q.exam_id WHERE e.title=? AND e.status='PUBLISHED' ORDER BY q.order_no",String.class,title))
          .containsExactly("시연 질문 1","시연 질문 2","시연 질문 3","시연 질문 4","시연 질문 5");
      var receipt = json.valueToTree(bridge.approve(owner,academy,grant,turn.decisions().getLast()));
      String url = receipt.path("url").asText();
      var row = demo.share(owner,Long.parseLong(url.substring(url.lastIndexOf('/')+1)));
      var screenshot = new ProcessBuilder("node", "e2e/unified-assistant/codi-demo-receipts.cjs");
      screenshot.environment().put("CODI_TEST_SESSION", tokens.issue(owner.userId(),owner.loginId(),owner.role(),owner.credentialStamp()));
      screenshot.environment().put("CODI_TEST_TITLE", title);
      screenshot.environment().put("CODI_SHARE_PATH", java.net.URI.create(url).getPath());
      var process = screenshot.redirectErrorStream(true).start();
      if (!process.waitFor(60, java.util.concurrent.TimeUnit.SECONDS)) process.destroyForcibly().waitFor();
      var output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
      assertThat(process.exitValue()).as(output).isZero();
      System.out.print(output);
      assertThat(row.amount()).isEqualTo(1200);
      assertThat(row.path()).startsWith("/pay/");
      assertThat(db.queryForObject("SELECT paid_amount FROM easy_tuition_payments WHERE student_id=?",Long.class,student)).isZero();
    }
  }

  @Test
  void
      givenStudent46_whenOwnerSaysThreeAndApprovesOnce_thenOneRecordAtFifteenAndResumeSameConversation()
          throws Exception {
    assertThat(db.queryForObject("SELECT DATABASE()", String.class)).startsWith("codi_agent_");
    var login = "pilot" + UUID.randomUUID().toString().substring(0, 8);
    var u =
        users.createTutor(
            new CreateTutorRequest(
                login, "sample-Test-123", "시험원장", login, login + "@example.test", null, "시험 학원"));
    var owner = new AuthenticatedPrincipal(u.userId(), login, "TUTOR", stamps.stampFor(u.userId()));
    var academy = academies.findByTutor_UserId(owner.userId()).orElseThrow().getAcademyId();
    when(academyCraft.codiOwnerAcademyId(any())).thenReturn(academy);
    ReflectionTestUtils.setField(access, "academyIds", Set.of(academy));
    setup.saveProfile(owner.forCodiAcademy(academy), new CodiFirstSetup.Profile("시험 학원", null));
    long bid =
        db.queryForObject(
            "SELECT business_id FROM academy_easy_business_links WHERE academy_id=?",
            Long.class,
            academy);
    var clazz =
        attendance.createClass(
            bid,
            new EasyAttendanceService.ClassForm(
                "시험반", null, null, List.of(), null, null, null, null));
    if (db.queryForObject("SELECT COUNT(*) FROM easy_students WHERE student_id=46", Integer.class)
        == 0)
      db.update(
          "INSERT INTO easy_students(student_id,name,school,grade,status,created_at,updated_at)"
              + " VALUES (46,'준호','코디 통합시험 전용',2,'ENROLLED',NOW(),NOW())");
    assertThat(
            db.queryForObject("SELECT school FROM easy_students WHERE student_id=46", String.class))
        .isEqualTo("코디 통합시험 전용");
    attendance.assign(bid, clazz.classId(), 46L);
    var grant = UUID.randomUUID().toString();
    db.update(
        "INSERT INTO mcp_grants(id,user_id,client_id,credential_stamp,user_role,scopes,expires_at)"
            + " VALUES (?,?,'f2r-codi-agent',?,'TUTOR','coord:draft',NOW()+INTERVAL 1 DAY)",
        grant,
        owner.userId(),
        owner.credentialStamp());
    db.update(
        "INSERT INTO codi_agent_rooms(id,owner_id,academy_id,grant_id) VALUES (?,?,?,?)",
        UUID.randomUUID().toString(),
        owner.userId(),
        academy,
        grant);

    // A real HTTP request must pass both the transport filter and the JSON-RPC controller.
    try (var turn = bridge.open(owner, academy, grant)) {
      var http = java.net.http.HttpClient.newHttpClient();
      var req = java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://127.0.0.1:18179/mcp"))
          .header("Authorization", "Bearer " + turn.bearer()).header("Content-Type", "application/json")
          .POST(java.net.http.HttpRequest.BodyPublishers.ofString(
              "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{}}")).build();
      var reply = http.send(req, java.net.http.HttpResponse.BodyHandlers.ofString());
      assertThat(reply.statusCode()).isEqualTo(200);
      assertThat(reply.body()).contains("protocolVersion", "f2r_grading_photos", "f2r_grading_save", "확인 필요");
    }
    browser(owner, academy, "draft");
    assertThat(count(bid)).isZero();
    // A fresh browser reopens the stored card, approves once, and retries the same request.
    browser(owner, academy, "approve");
    assertThat(count(bid)).isOne();
    assertThat(
            db.queryForObject(
                "SELECT DATE_FORMAT(occurred_at,'%H:%i') FROM easy_attendance_events WHERE"
                    + " business_id=? AND student_id=46",
                String.class, bid))
        .isEqualTo("15:00");
    assertThat(pilot.resume(owner, academy).getFirst().turns()).hasSize(2);
    verifyNoInteractions(messages);
  }

  private void browser(AuthenticatedPrincipal owner, long academy, String phase) throws Exception {
    var process =
        new ProcessBuilder("node", "e2e/unified-assistant/codi-agent-acceptance.cjs", phase);
    process
        .environment()
        .put("CODI_TEST_SESSION", tokens.issue(owner.userId(), owner.loginId(), owner.role()));
    process.environment().put("CODI_TEST_SETUP", owner.userId() + "-" + academy);
    process.environment().put("CODI_TEST_PORT", "18179");
    var browser = process.redirectErrorStream(true).start();
    if (!browser.waitFor(60, java.util.concurrent.TimeUnit.SECONDS))
      browser.destroyForcibly().waitFor();
    String output =
        new String(
            browser.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
    assertThat(browser.exitValue()).as(output).isZero();
    System.out.print(output);
  }

  private int count(long bid) {
    return db.queryForObject(
        "SELECT COUNT(*) FROM easy_attendance_events WHERE business_id=? AND student_id=46",
        Integer.class,
        bid);
  }
}
