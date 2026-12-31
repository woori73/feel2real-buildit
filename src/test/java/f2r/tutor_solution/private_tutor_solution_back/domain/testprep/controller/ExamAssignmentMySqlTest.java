package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.config.security.StudentAppTokenFilter;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiSettingsService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentInvites;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyClass;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyClassMember;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyBusinessRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyClassMemberRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyClassRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppCodeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpQuestion;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpQuestionRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.ExamAssignments;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.Map;
import java.util.UUID;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionTemplate;
import org.openqa.selenium.By;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false",
    "app.kakao.share.javascript-key=synthetic-kakao-key",
    "buildit.student-codi.topic-subjects=수학"
})
class ExamAssignmentMySqlTest {
  private static final String API = "/api/tutor/easy/exam-assignments";
  private static final String APP = "/api/naesintest/app";
  private static final ZoneId KST = ZoneId.of("Asia/Seoul");

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JwtTokenProvider jwt;
  @Autowired JdbcTemplate jdbc;
  @Autowired EntityManager em;
  @Autowired EasyBusinessRepository businesses;
  @Autowired EasyStudentRepository students;
  @Autowired EasyClassRepository classes;
  @Autowired EasyClassMemberRepository members;
  @Autowired UserRepository users;
  @Autowired AcademyRepository academies;
  @Autowired EasyTutorAccessService access;
  @Autowired TpExamRepository exams;
  @Autowired TpQuestionRepository questions;
  @Autowired StudentAppCodeService codes;
  @Autowired CoordinatorService codi;
  @Autowired CodiSettingsService settings;
  @Autowired TransactionTemplate tx;
  @Autowired f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentLearningRecord learning;
  @Autowired f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudyPackAppExams packs;
  @LocalServerPort int port;

  @Test
  void givenDefaultAssignmentWithNewAndActiveStudents_whenConfirmed_thenSharesAnOpaqueCardAndSkipsActiveUsers() throws Exception {
    Owner own = owner("invite");
    Owner foreign = owner("foreign");
    var fresh = student("초대가나다");
    var active = student("접속라마바");
    var group = clazz(own, "초대 반", fresh, active);
    String activeAppCode = codes.issue(own.id(), active.getStudentId(), own.principal().userId()).code();
    codes.login(activeAppCode).orElseThrow();
    var request = request(own, simpleExam(), group.getClassId(), null);
    var draft = as(own, () -> codi.requestExamAssignment(own.principal(), "test-grant", "invite-default", request, ""));
    assertThat(draft.toString()).contains("학생 링크 만들기", "앱 사용 중 1명");
    assertThat(currentCount(own)).isZero();
    assertThat(jdbc.queryForObject("select count(*) from student_invite_batches where business_id=?", Integer.class, own.id())).isZero();

    var confirmed = as(own, () -> confirmResult(own, draft));
    String card = confirmed.path("inviteCardUrl").asText();
    assertThat(confirmed.path("created").asInt()).isEqualTo(1);
    assertThat(confirmed.path("skippedActive").asInt()).isEqualTo(1);
    mvc.perform(get(card).accept(MediaType.TEXT_HTML)).andExpect(status().isFound());
    mvc.perform(get(card).cookie(foreign.cookie())).andExpect(status().isNotFound());
    String source = cardHtml(card, own);
    assertThat(source).contains("초○○○다", "앱에서 새 시험이 보입니다", "카톡으로 보내기", "링크 복사");
    String invitePath = firstInvitePath(source);
    String inviteToken = invitePath.substring(invitePath.lastIndexOf('/') + 1);
    assertThat(confirmed.toString()).doesNotContain("/s/", "초대가나다", "접속라마바", activeAppCode, inviteToken);
    // A link preview and third-party form cannot spend the invite.
    var preview = mvc.perform(get(invitePath)).andExpect(status().isOk()).andReturn().getResponse();
    assertThat(preview.getCookie(StudentAppTokenFilter.COOKIE)).isNull();
    assertThat(mvc.perform(post(invitePath).header("Sec-Fetch-Site", "cross-site"))
        .andReturn().getResponse().getRedirectedUrl()).isEqualTo("/s/expired");
    var destination = redeem(invitePath, "192.0.2.20");
    assertThat(destination.getRedirectedUrl()).isEqualTo("/student");
    assertThat(destination.getHeader("Referrer-Policy")).isEqualTo("no-referrer");
    assertThat(redeem(invitePath, "192.0.2.20").getRedirectedUrl()).isEqualTo("/student");
    var iphone = mvc.perform(fromIp(post(invitePath), "192.0.2.20").header("Sec-Fetch-Site", "same-origin")
        .header("User-Agent", "Mozilla/5.0 (iPhone; CPU iPhone OS 19_0) Safari/604")).andReturn().getResponse();
    assertThat(iphone.getRedirectedUrl()).isEqualTo("/student#i=" + inviteToken);
    assertThat(mvc.perform(get(invitePath + ".webmanifest")).andExpect(status().isOk()).andReturn().getResponse()
        .getContentAsString()).contains("\"start_url\":\"" + invitePath + "\"", "codi-maskable-512.png", "\"purpose\":\"maskable\"");
    em.clear(); // The next request reads the entered link in a fresh persistence context in production.
    assertThat(cardHtml(card, own)).contains("입장 완료", invitePath);
    var cookie = destination.getCookie(StudentAppTokenFilter.COOKIE);
    assertThat(cookie).isNotNull();
    assertThat(response(mvc.perform(get(APP + "/me").cookie(cookie)).andExpect(status().isOk()).andReturn())
        .path("exams").get(0).path("title").asText()).isEqualTo("초대 검증 시험");
    start(cookie, confirmed.path("assignmentId").asLong());
    assertThat(cardHtml(card + "?notStarted=true", own)).doesNotContain(invitePath);

    String batchId = card.substring(card.lastIndexOf('/') + 1);
    jdbc.update("update student_invite_batches set expires_at='2000-01-01' where batch_id=?", batchId);
    em.clear();
    assertThat(cardHtml(card, own)).contains("안내 카드 만료됨").doesNotContain(invitePath);
    assertThat(jdbc.queryForObject("""
        select count(*) from student_invite_links where batch_id=? and encrypted_token is not null
        """, Integer.class, batchId)).isZero();
  }

  @Test
  void givenPreHighRoundForClass_whenDraftedWithoutWindowAndConfirmedInChat_thenStudentAppShowsRoundAndNoTimedAssignment() throws Exception {
    // given
    Owner own = owner("prehigh");
    var first = student("예비가나다");
    var second = student("예비라마바");
    var group = clazz(own, "예비고1 반", first, second);
    var request = new ExamAssignments.Request(own.id(), "PREHIGH-P4-R01", group.getClassId(), null, null, null, null);

    // when
    var draft = as(own, () -> codi.requestExamAssignment(own.principal(), "test-grant", "prehigh-draft", request, false, ""));
    int beforeConfirm = jdbc.queryForObject("select count(*) from student_exam_assignments where business_id=?", Integer.class, own.id());
    var result = as(own, () -> codi.confirmFromChat(own.principal(), (String) draft.get("jobId"), (String) draft.get("planHash"), ""));

    // then
    assertThat(draft.toString()).contains("PREHIGH-P4-R01", "재원생 앱(기간 없음)", "2명").doesNotContain("예비가나다", "예비라마바");
    assertThat(beforeConfirm).isZero();
    assertThat(((Map<?, ?>) result.get("result")).get("assigned")).isEqualTo(2);
    assertThat(jdbc.queryForList("select student_id from student_exam_assignments where business_id=? and exam_code=?",
        Long.class, own.id(), "PREHIGH-P4-R01"))
        .containsExactlyInAnyOrder(first.getStudentId(), second.getStudentId());
    assertThat(currentCount(own)).isZero();
    var me = response(mvc.perform(get(APP + "/me").cookie(app(own, first))).andExpect(status().isOk()).andReturn());
    assertThat(me.path("exams").toString()).contains("PREHIGH-P4-R01");
  }

  @Test
  void givenStudyPack_whenSentByPackId_thenOnlyAssignedStudentsOfThatAcademySolveItAndOldAttemptsStay() throws Exception {
    // given: 우리 학원이 만든 예상문제 한 벌과, 그 자료를 볼 수 없는 다른 학원
    Owner own = owner("pack");
    Owner other = owner("pack-other");
    var first = student("예상가나다");
    var outsider = student("예상라마바");
    var group = clazz(own, "예상문제 반", first);
    var otherGroup = clazz(other, "다른 반", outsider);
    String packId = studyPack(own, "sample_pack.json");
    var request = new ExamAssignments.Request(own.id(), null, group.getClassId(), null, null, null, null);
    var foreign = new ExamAssignments.Request(other.id(), null, otherGroup.getClassId(), null, null, null, null);
    String code = "PACK-" + packId.replace("-", ""); // exam_code 칸이 40자라 「-」를 뺀다

    // when / then: 다른 학원은 초안도 만들 수 없다
    assertThatThrownBy(() -> as(other, () -> codi.requestStudyPackAssignment(other.principal(), "test-grant", "pack-foreign",
        packId, null, foreign, false, "")));
    // when: 초안에는 문항 수·시간·종이로 풀 번호가 보이고 시험은 아직 없다
    var draft = as(own, () -> codi.requestStudyPackAssignment(own.principal(), "test-grant", "pack-draft", packId, 10, request, false, ""));
    assertThat(draft.toString()).contains("앱 1문항", "제한 시간 10분", "서답 1", "1명").doesNotContain("예상가나다");
    assertThat(jdbc.queryForObject("select count(*) from tp_exams where exam_code=?", Integer.class, code)).isZero();
    var result = as(own, () -> codi.confirmFromChat(own.principal(), (String) draft.get("jobId"), (String) draft.get("planHash"), ""));
    assertThat(((Map<?, ?>) result.get("result")).get("assigned")).isEqualTo(1);

    // then: 배정받은 학생은 풀고 채점받는다
    Cookie app = app(own, first);
    var mine = response(mvc.perform(get(APP + "/me").cookie(app)).andExpect(status().isOk()).andReturn()).path("exams").get(0);
    assertThat(mine.path("examCode").asText()).isEqualTo(code);
    assertThat(mine.path("kind").asText()).isEqualTo("STUDYPACK");
    // 내기 전에는 정답이 든 문제지를 열 수 없고, 다른 학생은 해설서도 열 수 없다
    String sheet = APP + "/packs/" + packId;
    mvc.perform(get(sheet).cookie(app)).andExpect(status().isOk())
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
            .string("Content-Security-Policy", org.hamcrest.Matchers.startsWith("sandbox")))
        .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("X-Frame-Options", "SAMEORIGIN"));
    mvc.perform(get(sheet + "/workbook").cookie(app)).andExpect(status().isNotFound());
    mvc.perform(get(sheet).cookie(app(other, outsider))).andExpect(status().isNotFound());
    // 휴대폰 알림이 읽는 「풀 문제」에는 낼 때까지만 있다
    assertThat(packs.waiting(own.id(), first.getStudentId())).hasSize(1);
    assertThat(packs.waiting(other.id(), outsider.getStudentId())).isEmpty();
    var attempt = response(mvc.perform(post(APP + "/attempts").cookie(app).contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(Map.of("examCode", code)))).andExpect(status().isOk()).andReturn());
    assertThat(attempt.path("timeLimitSec").asLong()).isEqualTo(600);
    assertThat(attempt.toString()).doesNotContain("answerKey", "오답 분석");
    long question = attempt.path("questions").get(0).path("questionId").asLong();
    long attemptId = attempt.path("attemptId").asLong();
    submit(app, attemptId, List.of(Map.of("questionId", question, "answerText", "B")));
    mvc.perform(get(sheet + "/workbook").cookie(app)).andExpect(status().isOk());
    assertThat(review(app, attemptId).path("items").get(0).path("isCorrect").asBoolean()).isTrue();
    assertThat(packs.waiting(own.id(), first.getStudentId())).isEmpty();
    String before = review(app, attemptId).toString();
    assertThat(before).contains("STUDYPACK", "오답 분석");

    // then: 다른 학원 학생은 앱에서도, 일반 회원은 시험 코드로도 시작할 수 없고 목록에도 없다
    assertThat(response(mvc.perform(get(APP + "/me").cookie(app(other, outsider))).andReturn()).toString()).doesNotContain(code);
    mvc.perform(post(APP + "/attempts").cookie(app(other, outsider)).contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(Map.of("examCode", code)))).andExpect(status().isForbidden());
    mvc.perform(post("/api/testprep/attempts").cookie(other.cookie()).contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(Map.of("examCode", code)))).andExpect(status().isNotFound());

    // when: 자료를 고치면 새 자료가 되고, 이미 푼 기록은 그대로다
    studyPack(own, "sample_pack.json");
    assertThat(review(app, attemptId).toString()).isEqualTo(before);
  }

  @Test
  void givenTwoStudents_whenPractisingWithCodi_thenGradedAtOnceAndEachKeepsOwnRecord() throws Exception {
    // given
    Owner own = owner("practice");
    var first = student("연습가나다");
    var second = student("연습라마바");
    clazz(own, "수학 연습 반", first, second);
    Cookie app = app(own, first);
    String url = APP + "/practice/";
    mvc.perform(get("/naesintest/app/practice")).andExpect(status().isOk());
    mvc.perform(get(APP + "/practice")).andExpect(status().isUnauthorized());
    String id = response(mvc.perform(get(url + "math-06").cookie(app)).andExpect(status().isOk()).andReturn()).at("/item/id").asText();

    // when: 틀리고, 단서를 보고, 맞힌다
    var wrong = practice(app, url + id + "/answer", Map.of("again", false, "answer", 5));
    var clue = practice(app, url + id + "/help", Map.of("again", false, "step", 1));
    var right = practice(app, url + id + "/answer", Map.of("again", false, "answer", -1));

    // then: 바로 까닭을 말하고, 한 번에 못 풀었으니 숫자를 바꾼 문제로 간다
    assertThat(wrong.path("correct").asBoolean()).isFalse();
    assertThat(wrong.path("say").asText()).contains("합은 빼야 해");
    assertThat(clue.path("clue").asText()).isNotBlank();
    assertThat(right.path("correct").asBoolean()).isTrue();
    assertThat(right.at("/next/item/again").asBoolean()).isTrue();
    mvc.perform(post(url + id + "/answer").cookie(app).contentType(MediaType.APPLICATION_JSON)
        .content("{\"again\":false,\"answer\":-1}")).andExpect(status().isConflict());
    mvc.perform(post(url + id + "/answer").cookie(app).contentType(MediaType.APPLICATION_JSON)
        .content("{\"again\":true}")).andExpect(status().isBadRequest());
    practice(app, url + id + "/answer", Map.of("again", true, "answer", -4));
    assertThat(learning.build(own.id(), first.getStudentId(), false).get("practice").toString())
        .contains("판별식과 근과 계수의 관계", "solvedWithHelp=1", "solvedAlone=0");
    // 영어는 선생님이 이 학생에게 보내야 보이고, 같은 기록에 쌓인다
    String send = "/api/tutor/easy/practice?businessId=" + own.id();
    mvc.perform(get(url + "en-g01").cookie(app)).andExpect(status().isNotFound());
    sendPractice(own, send, Map.of("unit", "영어 어법", "add", List.of(first.getStudentId())), 200);
    sendPractice(own, send, Map.of("unit", "영어 어법", "add", List.of(first.getStudentId())), 200); // 두 번 눌러도 한 줄
    assertThat(jdbc.queryForObject("select count(*) from student_practice_opens where business_id=?", Integer.class, own.id())).isEqualTo(1);
    mvc.perform(get(url + "en-g01").cookie(app(own, second))).andExpect(status().isNotFound());
    // 다른 학원 강사와 학생은 보내지 못하고, 다른 학원 학생에게도 가지 않는다
    Owner other = owner("practice-other");
    var stranger = student("연습사아자");
    clazz(other, "다른 반", stranger);
    sendPractice(other, send, Map.of("unit", "영어 어법", "add", List.of(first.getStudentId())), 403);
    sendPractice(own, send, Map.of("unit", "영어 어법", "add", List.of(stranger.getStudentId())), 403);
    mvc.perform(get(send).cookie(app)).andExpect(status().isUnauthorized());
    assertThat(mvc.perform(get("/teacher?app=1").cookie(own.cookie())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).contains("연습 문제 보내기", "/dashboard/practice?from=teacher");
    assertThat(mvc.perform(get("/dashboard/practice?from=teacher").cookie(own.cookie())).andReturn().getResponse().getContentAsString()).contains("원장용 앱으로");
    assertThat(mvc.perform(get("/dashboard/practice").cookie(own.cookie())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).contains("코디와 연습 보내기", "value=\"" + own.id() + "\"");
    String word = response(mvc.perform(get(url + "en-g01").cookie(app)).andExpect(status().isOk()).andReturn()).at("/item/id").asText();
    assertThat(practice(app, url + word + "/answer", Map.of("again", false, "answer", 3)).path("correct").asBoolean()).isTrue();
    assertThat(learning.build(own.id(), first.getStudentId(), false).get("practice").toString()).contains("영어 어법 수일치·시제 일치", "solvedAlone=1");
    // 거두면 앱에서 사라지고 기록은 남는다
    sendPractice(own, send, Map.of("unit", "영어 어법", "remove", List.of(first.getStudentId())), 200);
    mvc.perform(get(url + "en-g01").cookie(app)).andExpect(status().isNotFound());
    assertThat(learning.build(own.id(), first.getStudentId(), false).get("practice").toString()).contains("영어 어법 수일치·시제 일치");
    // 다른 학생에게는 아무 기록도 없다
    assertThat(learning.build(own.id(), second.getStudentId(), false)).doesNotContainKey("practice");
    assertThat(response(mvc.perform(get(url + "math-06").cookie(app(own, second))).andReturn()).at("/item/again").asBoolean()).isFalse();
  }

  private void sendPractice(Owner by, String url, Map<String, Object> body, int expected) throws Exception {
    mvc.perform(put(url).cookie(by.cookie()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).andExpect(status().is(expected));
  }

  private JsonNode practice(Cookie app, String url, Map<String, Object> body) throws Exception {
    return response(mvc.perform(post(url).cookie(app).contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(body))).andExpect(status().isOk()).andReturn());
  }

  @Test
  void givenPackMadeByF2rAdmin_whenRead_thenOnlyF2rBusinessCanSendIt() throws Exception {
    // given: 관리자가 만든 자료는 학원 번호 0으로 저장되고 사업체 연결 줄이 없다
    Owner own = owner("pack-admin");
    String packId = studyPack(0L, own.principal().userId(), "sample_pack.json");
    // when / then
    assertThat(packs.draft(1L, 0L, packId, null).questionCount()).isEqualTo(1);
    assertThatThrownBy(() -> packs.draft(own.id(), 0L, packId, null)).hasMessageContaining("찾지 못했습니다");
    assertThat(packs.ensure(own.id(), "PACK-" + packId.replace("-", ""), null)).isEmpty();
  }

  private String studyPack(Owner owner, String sample) throws Exception {
    return studyPack(jdbc.queryForObject("select academy_id from academy_easy_business_links where business_id=?", Long.class,
        owner.id()), owner.principal().userId(), sample);
  }

  private String studyPack(Long academy, Long user, String sample) throws Exception {
    String id = UUID.randomUUID().toString();
    jdbc.update("insert into study_packs(pack_id,academy_id,user_id,subject,title,school,input_hash,input_json,guide_html,workbook_html,created_at)"
            + " values(?,?,?,'ENGLISH','견본 예상문제','',?,?,'<p>해설서</p>','<p>문제지</p>',now())", id, academy, user,
        UUID.randomUUID().toString().replace("-", "").repeat(2),
        java.nio.file.Files.readString(java.nio.file.Path.of(".claude/skills/codi-passage-guide/tests/" + sample)));
    return id;
  }

  @Test
  void givenPreHighDraft_whenClassRosterChangesBeforeConfirm_thenConfirmIsRejectedAndNothingIsAssigned() {
    // given
    Owner own = owner("prehigh-roster");
    var first = student("명단가나다");
    var group = clazz(own, "명단 반", first);
    var request = new ExamAssignments.Request(own.id(), "PREHIGH-P4-R01", group.getClassId(), null, null, null, null);
    var draft = as(own, () -> codi.requestExamAssignment(own.principal(), "test-grant", "prehigh-roster", request, false, ""));
    members.save(new EasyClassMember(group, student("명단라마바"), LocalDate.now(KST)));
    em.flush();

    // when / then
    assertThatThrownBy(() -> as(own, () -> codi.confirmFromChat(own.principal(), (String) draft.get("jobId"),
        (String) draft.get("planHash"), ""))).hasMessageContaining("배정 대상이 바뀌었습니다");
    assertThat(jdbc.queryForObject("select count(*) from student_exam_assignments where business_id=?", Integer.class, own.id()))
        .isZero();
  }

  @Test
  void givenUnknownPreHighCode_whenDrafted_thenRejectedWithoutCreatingExam() {
    // given
    Owner own = owner("prehigh-unknown");
    var group = clazz(own, "없는 회차 반", student("없음가나다"));
    var request = new ExamAssignments.Request(own.id(), "PREHIGH-P9-R99", group.getClassId(), null, null, null, null);

    // when / then
    assertThatThrownBy(() -> as(own, () -> codi.requestExamAssignment(own.principal(), "test-grant", "prehigh-unknown", request, false, "")))
        .hasMessageContaining("예비고1 모의고사 회차가 아닙니다");
    assertThat(jdbc.queryForObject("select count(*) from tp_exams where exam_code=?", Integer.class, "PREHIGH-P9-R99")).isZero();
  }

  @Test
  void givenDisabledDefaultAndAnOldInvite_whenReissued_thenInvalidatesUnusedInviteAndKeepsAppSession() throws Exception {
    Owner own = owner("reissue");
    var student = student("다시초대");
    var group = clazz(own, "다시 반", student);
    settings.updateStudentInvite(own.principal().userId(), false);
    var request = request(own, simpleExam(), group.getClassId(), null);
    var exam = as(own, () -> codi.requestExamAssignment(own.principal(), "test-grant", "disabled-invites", request, ""));
    assertThat(exam.toString()).doesNotContain("학생 링크 만들기");
    assertThat(as(own, () -> confirmResult(own, exam)).has("inviteCardUrl")).isFalse();

    String originalAppCode = codes.issue(own.id(), student.getStudentId(), own.principal().userId()).code();
    var draft = as(own, () -> codi.requestStudentInvite(own.principal(), "test-grant", "old-invite", own.id(), null,
        List.of(student.getStudentId()), StudentInvites.Mode.MISSING_ONLY, ""));
    String oldCard = as(own, () -> confirmResult(own, draft)).path("inviteCardUrl").asText();
    String oldLink = firstInvitePath(cardHtml(oldCard, own));
    Cookie existingSession = login(originalAppCode);
    var renew = as(own, () -> codi.requestStudentInvite(own.principal(), "test-grant", "reissue-invite", own.id(),
        group.getClassId(), List.of(), StudentInvites.Mode.REISSUE, ""));
    assertThat(renew.toString()).contains("이전 링크도 계속");
    String newCard = as(own, () -> confirmResult(own, renew)).path("inviteCardUrl").asText();
    String newLink = firstInvitePath(cardHtml(newCard, own));
    assertThat(newLink).isNotEqualTo(oldLink);
    var old = redeem(oldLink, "192.0.2.21");
    assertThat(old.getRedirectedUrl()).isEqualTo("/student");
    assertThat(old.getCookie(StudentAppTokenFilter.COOKIE)).isNotNull();
    assertThat(mvc.perform(get("/s/expired").cookie(existingSession)).andReturn().getResponse().getRedirectedUrl())
        .isEqualTo("/student");
    mvc.perform(get("/s/expired")).andExpect(status().isOk());
    mvc.perform(get(APP + "/me").cookie(existingSession)).andExpect(status().isOk());
    assertThat(redeem(newLink, "192.0.2.21").getRedirectedUrl()).isEqualTo("/student");
    assertThat(login(originalAppCode)).isNotNull();
    // 코드를 재발급해도 이전 링크·로그인은 이어지고, 폐기하면 모두 막힌다.
    codes.issue(own.id(), student.getStudentId(), own.principal().userId());
    assertThat(redeem(oldLink, "192.0.2.21").getRedirectedUrl()).isEqualTo("/student");
    mvc.perform(get(APP + "/me").cookie(existingSession)).andExpect(status().isOk());
    codes.revoke(own.id(), student.getStudentId());
    assertThat(redeem(oldLink, "192.0.2.21").getRedirectedUrl()).isEqualTo("/s/expired");
    for (int i = 0; i < 10; i++) {
      mvc.perform(fromIp(post(APP + "/login"), "192.0.2.22")
          .contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"invalid\"}"))
          .andExpect(status().isUnauthorized());
    }
    assertThat(redeem("/s/invalid", "192.0.2.22").getRedirectedUrl()).isEqualTo("/s/expired");
    mvc.perform(fromIp(post(APP + "/login"), "192.0.2.22").contentType(MediaType.APPLICATION_JSON)
        .content("{\"code\":\"invalid\"}")).andExpect(status().isTooManyRequests());
    mvc.perform(get("/s/wait")).andExpect(status().isTooManyRequests());
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  void givenTwentyStudentsOnTheSameWifi_whenTheyEnterSimultaneously_thenBothLoginMethodsAcceptAllValidCredentials() throws Exception {
    // given
    record Classroom(Owner owner, String card, List<String> appCodes) {}
    var classroom = tx.execute(status -> {
      Owner owner = owner("wifi");
      var roster = new EasyStudent[20];
      for (int i = 0; i < roster.length; i++) roster[i] = student("와이파이" + i);
      var group = clazz(owner, "같은 와이파이", roster);
      List<String> appCodes = new ArrayList<>();
      for (var student : roster) appCodes.add(codes.issue(owner.id(), student.getStudentId(), owner.principal().userId()).code());
      var draft = as(owner, () -> codi.requestStudentInvite(owner.principal(), "test-grant", "classroom-invite",
          owner.id(), group.getClassId(), List.of(), StudentInvites.Mode.MISSING_ONLY, ""));
      return new Classroom(owner, as(owner, () -> confirmResult(owner, draft)).path("inviteCardUrl").asText(), appCodes);
    });
    var links = org.jsoup.Jsoup.parse(cardHtml(classroom.card(), classroom.owner())).select("[data-invite-url]").stream()
        .map(row -> java.net.URI.create(row.attr("data-invite-url")).getPath()).toList();
    assertThat(links).hasSize(20);

    // when / then
    String wifi = "192.0.2.23";
    List<Callable<MockHttpServletResponse>> entrances = new ArrayList<>();
    for (String link : links) entrances.add(() -> redeem(link, wifi));
    var results = concurrently(entrances);
    assertThat(results).filteredOn(result -> "/student".equals(result.getRedirectedUrl())).hasSize(20)
        .allSatisfy(result -> assertThat(result.getCookie(StudentAppTokenFilter.COOKIE)).isNotNull());
    assertThat(redeem(links.getFirst(), "192.0.2.24").getRedirectedUrl()).isEqualTo("/student");

    List<Callable<MockHttpServletResponse>> codeLogins = new ArrayList<>();
    for (String code : classroom.appCodes()) {
      codeLogins.add(() -> mvc.perform(fromIp(post(APP + "/login"), wifi).contentType(MediaType.APPLICATION_JSON)
          .content(json.writeValueAsString(Map.of("code", code))))
          .andReturn().getResponse());
    }
    assertThat(concurrently(codeLogins)).hasSize(20).allSatisfy(result -> {
      assertThat(result.getStatus()).isEqualTo(200);
      assertThat(result.getCookie(StudentAppTokenFilter.COOKIE)).isNotNull();
    });
  }

  @Test
  void givenTwoUnopenedLinks_whenCardCiphertextFailsAndOneLinkIsAMonthOld_thenOnlyThoseRowsOrLinksFail() throws Exception {
    // given
    Owner owner = owner("expiry");
    var first = student("암호실패");
    var second = student("정상초대");
    var group = clazz(owner, "만료 반", first, second);
    var request = as(owner, () -> codi.requestStudentInvite(owner.principal(), "test-grant", "expiry-fixture",
        owner.id(), group.getClassId(), List.of(), StudentInvites.Mode.MISSING_ONLY, ""));
    String card = as(owner, () -> confirmResult(owner, request)).path("inviteCardUrl").asText();
    String batch = card.substring(card.lastIndexOf('/') + 1);
    String validLink = org.jsoup.Jsoup.parse(cardHtml(card, owner)).select("[data-invite-url]").stream()
        .filter(row -> row.text().contains("암○○패"))
        .map(row -> java.net.URI.create(row.attr("data-invite-url")).getPath()).findFirst().orElseThrow();
    // when / then
    jdbc.update("update student_invite_links set encrypted_token=X'01' where batch_id=? and student_id=?",
        batch, second.getStudentId());
    em.clear();
    assertThat(cardHtml(card, owner)).contains(validLink, "만료됨 — 다시 만들기 필요");
    jdbc.update("update student_invite_batches set expires_at=utc_timestamp(6) - interval 1 second where batch_id=?", batch);
    em.clear();
    assertThat(cardHtml(card, owner)).doesNotContain(validLink);
    assertThat(redeem(validLink, "192.0.2.25").getRedirectedUrl()).isEqualTo("/student");
    var draft = as(owner, () -> codi.requestStudentInvite(owner.principal(), "test-grant", "expiry-renewed",
        owner.id(), null, List.of(first.getStudentId()), StudentInvites.Mode.REISSUE, ""));
    String renewedCard = as(owner, () -> confirmResult(owner, draft)).path("inviteCardUrl").asText();
    String oldLink = firstInvitePath(cardHtml(renewedCard, owner));
    jdbc.update("update student_invite_batches set link_expires_at=utc_timestamp(6) where batch_id=?",
        renewedCard.substring(renewedCard.lastIndexOf('/') + 1));
    em.clear();
    assertThat(redeem(oldLink, "192.0.2.25").getRedirectedUrl()).isEqualTo("/s/expired");
  }

  @Test
  void givenAStudentAlreadyUsingTheApp_whenTheOwnerAsksForTheLink_thenOneTapEntersAndABlockedStudentGetsANewLink() throws Exception {
    // given
    Owner own = owner("link");
    Owner foreign = owner("link-foreign");
    var student = student("링크학생");
    clazz(own, "링크 반", student);
    codes.login(codes.issue(own.id(), student.getStudentId(), own.principal().userId()).code()).orElseThrow();
    // when
    String link = appLink(own, own, student);
    // then
    assertThat(appLink(own, own, student)).isEqualTo(link);
    var entered = redeem(link, "192.0.2.31");
    assertThat(entered.getRedirectedUrl()).isEqualTo("/student");
    mvc.perform(get(APP + "/me").cookie(entered.getCookie(StudentAppTokenFilter.COOKIE))).andExpect(status().isOk());
    assertThat(appLink(own, own, student)).isEqualTo(link);
    mvc.perform(appLinkRequest(foreign, own, student)).andExpect(status().isForbidden());
    mvc.perform(appLinkRequest(foreign, foreign, student)).andExpect(status().isForbidden());
    // 대화창에서 달라고 해도 같은 링크가 바로 나온다(초안·승인 없음). 다른 학원 원장은 받지 못한다.
    var chat = as(own, () -> codi.studentLinks(own.principal(), own.id(), null, List.of(student.getStudentId()), "https://example.invalid"));
    assertThat(chat.toString()).contains("https://example.invalid" + link, "alreadyUsingApp=true").doesNotContain("jobId", student.getName());
    assertThatThrownBy(() -> as(foreign, () -> codi.studentLinks(foreign.principal(), foreign.id(), null, List.of(student.getStudentId()), "https://example.invalid")))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    codes.revoke(own.id(), student.getStudentId());
    assertThat(redeem(link, "192.0.2.31").getRedirectedUrl()).isEqualTo("/s/expired");
    String renewed = appLink(own, own, student);
    assertThat(renewed).isNotEqualTo(link);
    assertThat(redeem(renewed, "192.0.2.31").getRedirectedUrl()).isEqualTo("/student");
  }

  private static MockHttpServletRequestBuilder appLinkRequest(Owner caller, Owner academy, EasyStudent student) {
    return post("/api/tutor/easy/students/" + student.getStudentId() + "/app-link").cookie(caller.cookie())
        .param("businessId", academy.id().toString());
  }

  private String appLink(Owner caller, Owner academy, EasyStudent student) throws Exception {
    var result = mvc.perform(appLinkRequest(caller, academy, student)).andExpect(status().isOk()).andReturn();
    assertThat(result.getResponse().getHeader("Cache-Control")).contains("no-store");
    return java.net.URI.create(response(result).path("url").asText()).getPath();
  }

  private MockHttpServletResponse redeem(String link, String ip) throws Exception {
    return mvc.perform(fromIp(post(link), ip).header("Sec-Fetch-Site", "same-origin"))
        .andExpect(status().isFound()).andReturn().getResponse();
  }

  private static MockHttpServletRequestBuilder fromIp(MockHttpServletRequestBuilder request, String ip) {
    return request.with(req -> { req.setRemoteAddr(ip); return req; });
  }

  private static <T> List<T> concurrently(List<Callable<T>> actions) throws Exception {
    var start = new CountDownLatch(1);
    try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
      var submitted = actions.stream().map(action -> pool.submit(() -> {
        start.await();
        return action.call();
      })).toList();
      start.countDown();
      List<T> results = new ArrayList<>();
      for (var future : submitted) results.add(future.get(30, TimeUnit.SECONDS));
      return results;
    }
  }

  @Test
  @Transactional(propagation = Propagation.NOT_SUPPORTED)
  void givenMobileOwner_whenSharingAndOpeningInvite_thenKakaoAndCopyUseTheStudentLinkAndExamListOpens() {
    record BrowserFixture(Owner owner, String card) {}
    var fixture = tx.execute(status -> {
      Owner own = owner("mobile-invite");
      var group = clazz(own, "휴대폰 반", student("모바일초대"));
      var request = request(own, simpleExam(), group.getClassId(), null);
      var draft = as(own, () -> codi.requestExamAssignment(own.principal(), "test-grant", "mobile-invite", request, ""));
      return new BrowserFixture(own, as(own, () -> confirmResult(own, draft)).path("inviteCardUrl").asText());
    });
    var options = new ChromeOptions();
    options.addArguments("--headless=new", "--no-sandbox", "--disable-dev-shm-usage", "--window-size=320,780");
    var driver = new ChromeDriver(options);
    try {
      driver.manage().window().setSize(new Dimension(320, 780));
      driver.executeCdpCommand("Emulation.setDeviceMetricsOverride", Map.of(
          "width", 320, "height", 780, "deviceScaleFactor", 1, "mobile", true));
      driver.executeCdpCommand("Network.enable", Map.of());
      driver.executeCdpCommand("Network.setBlockedURLs", Map.of("urls", List.of("https://*")));
      driver.executeCdpCommand("Page.addScriptToEvaluateOnNewDocument", Map.of("source", """
          window.Kakao = {isInitialized: () => false, init() {}, Share: {sendDefault(data) { window.sharePayload = data; }}};
          Object.defineProperty(navigator, 'clipboard', {value: {writeText(text) { window.copied = text; return Promise.resolve(); }}});
          """));
      String base = "http://127.0.0.1:" + port;
      driver.get(base + "/actuator/health");
      driver.manage().addCookie(new org.openqa.selenium.Cookie("ACCESS_TOKEN", fixture.owner().cookie().getValue()));
      driver.get(base + fixture.card());
      var wait = new WebDriverWait(driver, java.time.Duration.ofSeconds(10));
      var share = wait.until(d -> d.findElement(By.cssSelector("[data-kakao-share]")));
      assertThat(driver.executeScript("return document.documentElement.scrollWidth <= innerWidth")).isEqualTo(true);
      assertThat(driver.executeScript("return window.sharePayload || null")).isNull();
      share.click();
      String shared = (String) driver.executeScript("return window.sharePayload.link.mobileWebUrl");
      assertThat((String) driver.executeScript("return window.sharePayload.text")).contains("초대 검증 시험", "마감", "이 링크로 언제든 다시 들어올 수 있어요");
      driver.findElement(By.cssSelector("[data-copy-invite]")).click();
      assertThat(driver.executeScript("return window.copied")).isEqualTo(shared);
      // Open the invitation as a student without the issuer's authenticated session.
      driver.manage().deleteAllCookies();
      driver.executeScript("localStorage.clear();sessionStorage.clear()");
      driver.get(base + java.net.URI.create(shared).getPath());
      // 초대 링크는 학원 전용 코디로 들어오고(2026-12-26 파일럿), 배정 시험은 기존 앱 화면에 그대로 있다.
      wait.until(d -> d.getCurrentUrl().equals(base + "/student"));
      wait.until(d -> d.findElement(By.id("scConsent")).isDisplayed());
      driver.findElement(By.cssSelector("input[value='14plus']")).click();
      driver.findElement(By.id("scConsentBtn")).click();
      openExams(wait);
      wait.until(d -> d.findElement(By.id("scExams")).getText().contains("초대 검증 시험"));
      assertThat(driver.findElement(By.cssSelector("#scAcademyLinks a")).getDomAttribute("href"))
          .isEqualTo("/academies/" + fixture.owner().principal().loginId()); // 시험 환경은 base-domain이 없어 경로형. 다니는 학원의 slug
      assertThat(driver.executeScript("return document.documentElement.scrollWidth <= innerWidth")).isEqualTo(true);
      driver.get(base + "/naesintest/app?exams=1");
      wait.until(d -> d.findElement(By.id("naExams")).getText().contains("초대 검증 시험"));
      driver.navigate().refresh();
      wait.until(d -> d.findElement(By.id("naExams")).getText().contains("초대 검증 시험"));
      driver.get(base + "/student");
      openExams(wait);
      wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector("#scExams li button"))).click();
      wait.until(d -> d.findElement(By.cssSelector(".nt-pick [data-pick]"))).click();
      assertThat(driver.findElement(By.id("paper")).getText()).doesNotContain("모의 해설");
      driver.findElement(By.id("nt-omr-toggle")).click();
      // The mobile OMR drawer is displayed before its slide-in transition ends.
      wait.until(d -> Boolean.TRUE.equals(driver.executeScript(
          "return getComputedStyle(document.querySelector('.nt-omr')).transform === 'none'")));
      driver.findElement(By.id("nt-submit")).click();
      driver.findElement(By.id("nt-confirm-ok")).click();
      wait.until(d -> d.findElement(By.cssSelector("article[data-order='1']")).getText().contains("모의 해설"));
      String review = driver.getCurrentUrl();
      assertThat(review).startsWith(base + "/naesintest/app/review?attempt=");
      driver.get(review + "&q=1");
      wait.until(d -> d.findElement(By.cssSelector("article[data-order='1']")).getText().contains("모의 해설"));
    } finally {
      driver.quit();
    }
  }

  /** 「내 시험」은 더보기 → 시험·공부 안에 있다(홈은 지금 할 것 하나만, 2026-12-24). */
  private static void openExams(WebDriverWait wait) {
    wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector(".sc-tab[data-go='more']"))).click();
    wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector(".sc-tile[data-go='study']"))).click();
  }

  @Test
  void givenIbtSetDraftConfirmedForClass_whenStudentSubmitsBlank_thenAppListsItAndOwnerBookLinksOnlyOwnAcademyReview()
      throws Exception {
    // given: 학원 A의 반에 iBT 세트를 코디 초안 → 대화 동의 → 확정으로 배정(기간 없음)
    Owner own = owner("set");
    Owner foreign = owner("set-foreign");
    var student = student("세트가나다");
    var group = clazz(own, "세트 반", student);
    String code = "SET-" + UUID.randomUUID().toString().substring(0, 8);
    var set = exams.saveAndFlush(TpExam.create(code, "PRACTICE", "iBT 검증 세트", null, null, 900, "PUBLISHED"));
    var item = TpQuestion.create(set.getExamId(), "READING", "MC4",
        "모의 문항", "모의 지문", "[\"A\",\"B\",\"C\",\"D\"]", "B", "모의 해설", 1, 1);
    item.setAutoScore(true);
    questions.saveAndFlush(item);
    var req = new ExamAssignments.Request(own.id(), code, group.getClassId(), null, null, null, null);
    var draft = as(own, () -> codi.requestExamAssignment(own.principal(), "test-grant", "set-draft", req, false, ""));
    assertThat(draft.toString()).contains("iBT 세트", "기간 없이");
    assertThat(jdbc.queryForObject("select count(*) from student_exam_assignments where exam_code=?", Integer.class, code)).isZero();
    var confirmed = as(own, () -> confirmResult(own, draft));
    assertThat(confirmed.path("examCode").asText()).isEqualTo(code);

    // when: 학생 앱 목록에서 시작하고 답 없이 제출
    Cookie cookie = app(own, student);
    var me = response(mvc.perform(get(APP + "/me").cookie(cookie)).andExpect(status().isOk()).andReturn());
    assertThat(me.path("exams").get(0).path("kind").asText()).isEqualTo("PRACTICE");
    long attempt = response(mvc.perform(post(APP + "/attempts").cookie(cookie).contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(Map.of("examCode", code)))).andExpect(status().isOk()).andReturn())
        .path("attemptId").asLong();
    mvc.perform(post(APP + "/attempts/" + attempt + "/submit").cookie(cookie).contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(Map.of("answers", List.of())))).andExpect(status().isOk());
    em.flush();

    // then: 학습 기록에 무응답 문항, 원장 학생부에 이 학원 결과 검토 링크. 다른 학원은 학생부를 못 본다.
    var record = learning.build(own.id(), student.getStudentId(), true);
    assertThat(record.get("attempts").toString()).contains("iBT 검증 세트", "UNANSWERED");
    assertThat(learning.build(foreign.id(), student.getStudentId(), false).get("attempts").toString()).isEqualTo("[]");
    var book = as(own, () -> codi.studentBook(own.principal(), own.id(), student.getStudentId(), "https://f2r.test"));
    assertThat(book.get("latestReviewUrl")).isEqualTo("https://f2r.test/dashboard/exam-results?businessId=" + own.id()
        + "&attempt=" + attempt + "&q=1");
    assertThatThrownBy(() -> as(foreign, () -> codi.studentBook(foreign.principal(), own.id(), student.getStudentId(), "")))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  void givenClassNaesinAssignmentNotStarted_whenLearningRecordIsRead_thenItIsAssignedUnfinished() {
    // given
    Owner own = owner("record");
    var student = student("기록가나다");
    var group = clazz(own, "기록 반", student);
    assign(own, request(own, simpleExam(), group.getClassId(), null), "record-unfinished");
    em.flush();

    // when
    var record = learning.build(own.id(), student.getStudentId(), false);

    // then
    assertThat(record.get("assignedUnfinished").toString()).contains("초대 검증 시험", "NOT_STARTED");
    assertThat(record.get("attempts").toString()).isEqualTo("[]");
  }

  @Test
  void givenClassNaesinAssignmentSubmittedBlank_whenLearningRecordIsRead_thenVersionedAttemptHasUnansweredItem()
      throws Exception {
    // given
    Owner own = owner("record-done");
    var student = student("제출가나다");
    var group = clazz(own, "제출 반", student);
    long assignment = assign(own, request(own, simpleExam(), group.getClassId(), null), "record-done");
    Cookie cookie = app(own, student);
    long attempt = start(cookie, assignment).path("attemptId").asLong();
    submit(cookie, attempt, List.of());
    em.flush();

    // when
    var record = learning.build(own.id(), student.getStudentId(), false);

    // then
    assertThat(record.get("attempts").toString()).contains("CLASS", "assignmentId=" + assignment, "UNANSWERED");
    assertThat(record.get("assignedUnfinished").toString()).isEqualTo("[]");
  }

  private String simpleExam() {
    String code = "INVITE-" + UUID.randomUUID().toString().substring(0, 8);
    var exam = exams.saveAndFlush(TpExam.create(code, "NAESIN", "초대 검증 시험", null, null, 900, "PUBLISHED"));
    questions.saveAndFlush(TpQuestion.create(exam.getExamId(), "EN", "NAESIN_MC5",
        "모의 문항", null, "[\"A\",\"B\",\"C\",\"D\",\"E\"]", "B", "모의 해설", 1, 4));
    return code;
  }

  private JsonNode confirmResult(Owner owner, Map<String, Object> draft) {
    var result = codi.confirmFromChat(owner.principal(), (String) draft.get("jobId"), (String) draft.get("planHash"), "");
    return json.valueToTree(result.get("result"));
  }

  private String cardHtml(String card, Owner owner) throws Exception {
    return mvc.perform(get(card).cookie(owner.cookie())).andExpect(status().isOk()).andReturn()
        .getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
  }

  private static String firstInvitePath(String html) {
    String url = org.jsoup.Jsoup.parse(html).selectFirst("[data-invite-url]").attr("data-invite-url");
    return java.net.URI.create(url).getPath();
  }


  @Test
  void givenTwoClasses_whenAssignedAndLiveExamChanges_thenPdfWebAndGradingSharePinnedVersionAndRoster() throws Exception {
    // given: two cohorts of one academy, a different academy, and an original exam.
    Owner own = owner("one");
    Owner foreign = owner("two");
    var first = student("테스트하나");
    var second = student("테스트두리");
    var absent = student("테스트세나");
    var a = clazz(own, "A반", first, absent);
    var b = clazz(own, "B반", second);
    var otherClass = clazz(foreign, "다른 학원 반", student("테스트네나"));
    Cookie alternateBusiness = app(foreign, first);
    String code = "TEST-ASSIGN-" + UUID.randomUUID().toString().substring(0, 8);
    var exam = exams.saveAndFlush(TpExam.create(code, "NAESIN", "자체 제작 시험", null, null, 900, "PUBLISHED"));
    var q = questions.saveAndFlush(TpQuestion.create(exam.getExamId(), "EN", "NAESIN_MC5", "기존 <u>발문</u>",
        null, "[\"첫째 보기\",\"둘째 보기\",\"셋째 보기\",\"넷째 보기\",\"다섯째 보기\"]", "B", "기존 해설", 1, 4));
    var illustrated = questions.saveAndFlush(TpQuestion.create(exam.getExamId(), "EN", "NAESIN_MC5_MULTI",
        "그림을 보고 고르세요", "[[img:/naesin/apgujeong-m1-2026-2/r01/q01.webp]]",
        "[\"가\",\"나\",\"다\",\"라\",\"마\"]", "A,C", "그림 해설", 2, 6));

    // when: the draft creates no assignment. Only the originating user's chat confirmation creates it.
    var req = request(own, code, a.getClassId(), null);
    var draft = as(own, () -> codi.requestExamAssignment(own.principal(), "test-grant", "first-draft", req, ""));
    assertThat(draft.get("status")).isEqualTo("review_required");
    assertThat(draft.toString()).contains("A반", "테○○○나").doesNotContain("테스트하나");
    assertThat(currentCount(own)).isZero();
    assertThatThrownBy(() -> as(foreign, () -> confirm(foreign, draft))).isInstanceOf(AccessDeniedException.class);
    long aId = as(own, () -> confirm(own, draft));
    String assignmentLink = "/dashboard/exam-assignments?businessId=" + own.id() + "&assignmentId=" + aId;
    mvc.perform(get(assignmentLink).cookie(own.cookie())).andExpect(status().isOk());
    mvc.perform(get(assignmentLink).cookie(foreign.cookie())).andExpect(status().isForbidden());
    var options = response(mvc.perform(get(API + "/options").cookie(own.cookie()).param("businessId", own.id().toString()))
        .andExpect(status().isOk()).andReturn());
    assertThat(options.path("students").toString()).contains("테스트두리").doesNotContain("테스트네나");
    var preview = response(mvc.perform(post(API + "/preview").cookie(own.cookie())
        .param("businessId", own.id().toString()).contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(Map.of("examCode", code)))).andExpect(status().isOk()).andReturn());
    var web = request(own, code, b.getClassId(), null);
    String requestId = UUID.randomUUID().toString();
    var webPayload = new java.util.HashMap<>(Map.of("examCode", code, "classId", b.getClassId(),
        "opensAt", web.opensAt().toString(), "versionHash", preview.path("versionHash").asText(), "requestId", requestId));
    var secondAssignment = webAssignment(own, webPayload);
    assertThat(secondAssignment.path("closesAt").isNull()).isTrue();
    long bId = secondAssignment.path("assignmentId").asLong();
    // The same click retried reuses the assignment. The same ID cannot be used for another class.
    assertThat(webAssignment(own, webPayload).path("assignmentId").asLong()).isEqualTo(bId);
    assertThat(currentCount(own)).isEqualTo(2);
    webPayload.put("classId", a.getClassId());
    mvc.perform(post(API).cookie(own.cookie()).param("businessId", own.id().toString())
        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(webPayload)))
        .andExpect(status().isConflict());
    Cookie sa = login(issue(own, aId, first.getStudentId()));
    Cookie sb = login(issue(own, bId, second.getStudentId()));
    var firstRun = start(sa, aId);
    var secondRun = start(sb, bId);
    String hash = firstRun.path("versionHash").asText();
    long attempt = firstRun.path("attemptId").asLong();

    // then: same snapshot, same PDFs, answer withheld until submission, independent group progress.
    assertThat(hash).hasSize(64);
    assertThat(secondRun.path("versionHash").asText()).isEqualTo(hash);
    assertThat(secondRun.path("questions")).isEqualTo(firstRun.path("questions"));
    assertThat(firstRun.path("questions").get(0).has("answerKey")).isFalse();
    assertThat(firstRun.path("images").size()).isEqualTo(1);
    assertThat(firstRun.path("timeLimitSec").asLong()).isEqualTo(900);
    assertThat(start(sa, aId).path("attemptId").asLong()).isEqualTo(attempt);
    assertThat(pdfText(pdf(own, aId, "questions"), hash))
        .isEqualTo(pdfText(pdf(own, bId, "questions"), hash)).contains("기존 발문", "둘째 보기").doesNotContain("정답 ②");
    assertThat(pdfText(pdf(own, aId, "answers"), hash))
        .isEqualTo(pdfText(pdf(own, bId, "answers"), hash)).contains("정답 ②", "정답 ①, ③", "기존 해설");
    assertThat(readStatus(own, aId).path("notStarted").asInt()).isEqualTo(1);
    assertThat(readStatus(own, bId).path("notStarted").asInt()).isZero();

    // when: the source changes, and the same student is newly assigned in an explicit group.
    String editUrl = "/api/admin/naesin/exams/" + code + "/questions/" + q.getQuestionId();
    String edit = json.writeValueAsString(Map.of("prompt", "새 발문",
        "choices", List.of("둘째 보기", "첫째 보기", "셋째 보기", "넷째 보기", "다섯째 보기"),
        "answerKey", "A", "explanation", "새 해설", "points", 4));
    var admin = new Cookie("ACCESS_TOKEN", jwt.issue(1L, "owner", "ADMIN"));
    mvc.perform(put(editUrl).cookie(own.cookie()).contentType(MediaType.APPLICATION_JSON).content(edit))
        .andExpect(status().isForbidden());
    var revised = response(mvc.perform(put(editUrl).cookie(admin).contentType(MediaType.APPLICATION_JSON).content(edit))
        .andExpect(status().isOk()).andReturn());
    assertThat(revised.path("versionNo").asInt()).isEqualTo(2);
    long newer = assign(own, request(own, code, null, List.of(first.getStudentId())), "newer-draft");
    var fresh = start(sa, newer);
    var resumed = response(mvc.perform(get(APP + "/attempts/" + attempt).cookie(sa)).andExpect(status().isOk()).andReturn());
    assertThat(fresh.path("versionHash").asText()).hasSize(64).isNotEqualTo(hash)
        .isEqualTo(revised.path("versionHash").asText());
    assertThat(fresh.path("questions").get(0).path("prompt").asText()).isEqualTo("새 발문");
    assertThat(resumed.path("questions")).isEqualTo(firstRun.path("questions"));

    // then: reversed multi-choice IDs grade against the previous version and replay returns the same receipt.
    String answer = firstRun.path("questions").get(0).path("choiceIds").get(1).asText();
    var multi = firstRun.path("questions").get(1).path("choiceIds");
    var receipt = submit(sa, attempt, List.of(Map.of("questionId", q.getQuestionId(), "answerText", answer),
        Map.of("questionId", illustrated.getQuestionId(), "answerText", multi.get(2).asText() + "," + multi.get(0).asText())));
    assertThat(receipt.path("totalScaled").asInt()).isEqualTo(10);
    assertThat(receipt.path("versionHash").asText()).isEqualTo(hash);
    assertThat(submit(sa, attempt, List.of(Map.of("questionId", q.getQuestionId(), "answerText", "wrong"))))
        .isEqualTo(receipt);
    var review = review(sa, attempt);
    assertThat(review.path("versionHash").asText()).isEqualTo(hash);
    assertThat(review.path("items").get(0).path("correctAnswer").asText()).isEqualTo("B");
    assertThat(review.path("items").get(1).path("correctAnswer").asText()).isEqualTo("A,C");
    assertThat(readStatus(own, aId).path("graded").asInt()).isEqualTo(1);
    assertThat(readStatus(own, aId).path("accuracy").asDouble()).isEqualTo(100);
    assertThat(readStatus(own, bId).path("inProgress").asInt()).isEqualTo(1);
    assertThat(readStatus(own, bId).path("accuracy").isNull()).isTrue();

    // when: an authorized tutor overrides the score. Other academies and other students remain out of scope.
    mvc.perform(put(API + "/" + aId + "/attempts/" + attempt + "/score").cookie(own.cookie())
        .param("businessId", own.id().toString()).contentType(MediaType.APPLICATION_JSON)
        .content("{\"score\":8,\"reason\":\"부분 점수 검토\"}")).andExpect(status().isOk());
    var audit = response(mvc.perform(get(API + "/" + aId + "/attempts/" + attempt + "/score-changes")
        .cookie(own.cookie()).param("businessId", own.id().toString())).andExpect(status().isOk()).andReturn());
    assertThat(audit).hasSize(1);
    assertThat(audit.get(0).path("changedBy").asLong()).isEqualTo(own.principal().userId());
    assertThat(audit.get(0).path("previousScore").asInt()).isEqualTo(10);
    assertThat(audit.get(0).path("newScore").asInt()).isEqualTo(8);
    assertThat(audit.get(0).path("reason").asText()).isEqualTo("부분 점수 검토");
    assertThat(audit.get(0).path("changedAt").asText()).isNotBlank();
    assertThat(review(sa, attempt).path("totalScaled").asInt()).isEqualTo(8);
    var dashboard = mvc.perform(get("/dashboard/exam-assignments").cookie(own.cookie())
        .param("businessId", own.id().toString()).param("assignmentId", Long.toString(aId)))
        .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    assertThat(dashboard).contains("A반", "B반", "채점 완료", "테스트하나", "그룹 채점표").doesNotContain("테스트네나");
    var cardData = as(own, () -> codi.examAssignmentStatus(own.principal(), own.id(), aId, "https://feel2real.co.kr"));
    assertThat(cardData.toString()).contains("테○○○나").doesNotContain("테스트하나");
    var grid = response(mvc.perform(get(API + "/" + aId + "/marks").cookie(own.cookie())
        .param("businessId", own.id().toString())).andExpect(status().isOk()).andReturn());
    assertThat(grid.path("columns")).hasSize(1);
    assertThat(grid.path("columns").get(0).path("cells")).hasSize(2);
    String markUrl = API + "/" + aId + "/attempts/" + attempt + "/marks";
    mvc.perform(put(markUrl).cookie(own.cookie()).param("businessId", own.id().toString())
        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
            Map.of("questionId", q.getQuestionId(), "points", 0, "reason", "교사 문항 검토"))))
        .andExpect(status().isNoContent());
    assertThat(review(sa, attempt).path("items").get(0).path("isCorrect").asBoolean()).isFalse();
    assertThat(readStatus(own, aId).path("accuracy").asDouble()).isEqualTo(50.0);
    var markHistory = response(mvc.perform(get(markUrl).cookie(own.cookie()).param("businessId", own.id().toString()))
        .andExpect(status().isOk()).andReturn());
    assertThat(markHistory).hasSize(1);
    assertThat(markHistory.get(0).path("reason").asText()).isEqualTo("교사 문항 검토");
    mvc.perform(get(API + "/" + aId).cookie(foreign.cookie()).param("businessId", own.id().toString()))
        .andExpect(status().isForbidden());
    mvc.perform(get(API + "/" + aId + "/answers.pdf").cookie(foreign.cookie()).param("businessId", foreign.id().toString()))
        .andExpect(status().isNotFound());
    mvc.perform(get(APP + "/attempts/" + attempt + "/review").cookie(alternateBusiness)).andExpect(status().isNotFound());
    mvc.perform(get(APP + "/attempts/" + attempt + "/review").cookie(sb)).andExpect(status().isNotFound());
    String removal = API + "/" + bId + "/students/" + second.getStudentId() + "/visibility";
    mvc.perform(put(removal).cookie(own.cookie()).param("businessId", own.id().toString())
        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("acknowledgeStarted", false, "hide", false))))
        .andExpect(status().isConflict());
    mvc.perform(put(removal).cookie(own.cookie()).param("businessId", own.id().toString())
        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("acknowledgeStarted", true, "hide", false))))
        .andExpect(status().isNoContent());
    long secondId = secondRun.path("attemptId").asLong();
    mvc.perform(get(APP + "/attempts/" + secondId).cookie(sb)).andExpect(status().isNotFound());
    assertThat(jdbc.queryForObject("select count(*) from tp_attempts where attempt_id=?", Integer.class, secondId)).isEqualTo(1);
    assertThatThrownBy(() -> assign(own, request(own, code, otherClass.getClassId(), null), "foreign-draft"))
        .isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
  }

  @Test
  void givenSavedAnswers_whenGraceOrExpiredReadsFinalize_thenUsePreDeadlineAnswersAndCountResultsOnce() throws Exception {
    // given: three students start the same assigned exam and save their answers before the cutoff.
    Owner own = owner("deadline");
    var grace = student("제출유예");
    var inactive = student("현황자동제출");
    var self = student("조회자동제출");
    var clazz = clazz(own, "마감 반", grace, inactive, self);
    String code = "TEST-TIMER-" + UUID.randomUUID().toString().substring(0, 8);
    var exam = exams.saveAndFlush(TpExam.create(code, "NAESIN", "마감 검증", null, null, 7200, "PUBLISHED"));
    var q = questions.saveAndFlush(TpQuestion.create(exam.getExamId(), "EN", "NAESIN_MC5", "발문",
        null, "[\"가\",\"나\"]", "A", "해설", 1, 4));
    LocalDateTime now = LocalDateTime.now(KST).withNano(0);
    var req = new ExamAssignments.Request(own.id(), code, clazz.getClassId(), null, null, now.minusHours(1), now.plusMinutes(20));
    long assignmentId = assign(own, req, "deadline-draft");
    Cookie graceCookie = login(issue(own, assignmentId, grace.getStudentId()));
    Cookie inactiveCookie = login(issue(own, assignmentId, inactive.getStudentId()));
    Cookie selfCookie = login(issue(own, assignmentId, self.getStudentId()));
    var run = start(graceCookie, assignmentId);
    long graceId = run.path("attemptId").asLong();
    long inactiveId = start(inactiveCookie, assignmentId).path("attemptId").asLong();
    long selfId = start(selfCookie, assignmentId).path("attemptId").asLong();
    assertThat(run.path("timeLimitSec").asLong()).isBetween(1L, 1_200L);
    saveAnswer(graceCookie, graceId, q.getQuestionId(), "A");
    saveAnswer(inactiveCookie, inactiveId, q.getQuestionId(), "A");
    saveAnswer(selfCookie, selfId, q.getQuestionId(), "B");

    // when: reads during the grace window leave the attempt open, but answers cannot change.
    LocalDateTime graceDeadline = LocalDateTime.now(KST).minusSeconds(1);
    setDeadline(graceId, graceDeadline);
    assertThat(readStatus(own, assignmentId).path("submitted").asInt()).isZero();
    mvc.perform(put(APP + "/attempts/" + graceId + "/answers").cookie(graceCookie)
        .contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(Map.of("questionId", q.getQuestionId(), "answerText", q.getQuestionId() + "-B"))))
        .andExpect(status().isGone());
    var replacement = List.of(Map.<String, Object>of("questionId", q.getQuestionId(), "answerText", q.getQuestionId() + "-B"));
    assertThat(submit(graceCookie, graceId, replacement).path("totalScaled").asInt()).isEqualTo(4);

    // when: the two other attempts pass their grace windows without a submission.
    LocalDateTime expiredDeadline = LocalDateTime.now(KST).minusMinutes(2).withNano(0);
    setDeadline(inactiveId, expiredDeadline);
    setDeadline(selfId, expiredDeadline);
    mvc.perform(post(APP + "/attempts/" + inactiveId + "/submit").cookie(inactiveCookie)
        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("answers", replacement))))
        .andExpect(status().isGone());
    assertThat(review(selfCookie, selfId).path("totalScaled").asInt()).isZero();

    // then: the owner report finalizes the abandoned attempt and includes all three results.
    var report = readStatus(own, assignmentId);
    assertThat(report.path("submitted").asInt()).isEqualTo(3);
    assertThat(report.path("graded").asInt()).isEqualTo(3);
    assertThat(report.path("averageScore").decimalValue()).isEqualByComparingTo("2.67");
    assertThat(review(inactiveCookie, inactiveId).path("totalScaled").asInt()).isEqualTo(4);
    assertThat(submit(inactiveCookie, inactiveId, replacement).path("totalScaled").asInt()).isEqualTo(4);
    assertThat(readStatus(own, assignmentId).path("graded").asInt()).isEqualTo(3);
    assertThat(jdbc.queryForObject("select submitted_at from tp_attempts where attempt_id=?", LocalDateTime.class, inactiveId))
        .isEqualTo(expiredDeadline);
  }

  private void saveAnswer(Cookie student, long attempt, long question, String choice) throws Exception {
    mvc.perform(put(APP + "/attempts/" + attempt + "/answers").cookie(student)
        .contentType(MediaType.APPLICATION_JSON)
        .content(json.writeValueAsString(Map.of("questionId", question, "answerText", question + "-" + choice))))
        .andExpect(status().isNoContent());
  }

  private void setDeadline(long attempt, LocalDateTime deadline) {
    em.flush();
    jdbc.update("update tp_attempts set started_at=?, deadline_at=? where attempt_id=?", deadline.minusMinutes(10), deadline, attempt);
    jdbc.update("update tp_attempt_answers set answered_at=?, updated_at=? where attempt_id=?",
        deadline.minusSeconds(2), deadline.minusSeconds(2), attempt);
    em.clear();
  }

  private JsonNode webAssignment(Owner owner, Map<String, ?> payload) throws Exception {
    return response(mvc.perform(post(API).cookie(owner.cookie()).param("businessId", owner.id().toString())
        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(payload)))
        .andExpect(status().isOk()).andReturn());
  }

  private record Owner(AuthenticatedPrincipal principal, EasyBusiness business, Cookie cookie) {
    Long id() { return business.getBusinessId(); }
  }

  private Owner owner(String name) {
    String slug = "assignment-" + name + "-" + UUID.randomUUID().toString().substring(0, 8);
    var tutor = users.saveAndFlush(User.builder().loginId(slug).password("encoded").name(name).role(Role.TUTOR).build());
    var academy = academies.saveAndFlush(Academy.builder().tutor(tutor).slug(slug).name(name).logoStorageKey("test-logo")
        .intro("test").status(AcademyStatus.PUBLISHED).visible(true).build());
    var business = businesses.saveAndFlush(EasyBusiness.builder().code(slug).name(name).active(true).sortOrder(1).build());
    access.link(academy.getAcademyId(), business.getBusinessId());
    em.flush();
    var p = new AuthenticatedPrincipal(tutor.getUserId(), slug, "TUTOR");
    return new Owner(p, business, new Cookie("ACCESS_TOKEN", jwt.issue(p.userId(), p.loginId(), p.role())));
  }

  private EasyStudent student(String name) {
    return students.saveAndFlush(EasyStudent.builder().name(name).grade((byte) 2).build());
  }

  private EasyClass clazz(Owner owner, String name, EasyStudent... roster) {
    var clazz = classes.saveAndFlush(EasyClass.builder().business(owner.business()).name(name).build());
    for (var student : roster) members.save(new EasyClassMember(clazz, student, LocalDate.now(KST)));
    em.flush();
    return clazz;
  }

  private Cookie app(Owner owner, EasyStudent student) throws Exception {
    return login(codes.issue(owner.id(), student.getStudentId(), owner.principal().userId()).code());
  }

  private String issue(Owner owner, long assignmentId, Long studentId) throws Exception {
    return response(mvc.perform(post(API + "/" + assignmentId + "/students/" + studentId + "/code")
        .cookie(owner.cookie()).param("businessId", owner.id().toString())
        .contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isOk()).andReturn()).path("code").asText();
  }

  private Cookie login(String accessCode) throws Exception {
    return mvc.perform(post(APP + "/login").contentType(MediaType.APPLICATION_JSON)
            .content(json.writeValueAsString(Map.of("code", accessCode))))
        .andExpect(status().isOk()).andReturn().getResponse().getCookie(StudentAppTokenFilter.COOKIE);
  }

  private int currentCount(Owner owner) {
    return jdbc.queryForObject("select count(*) from tp_exam_assignments where business_id=?", Integer.class, owner.id());
  }

  private ExamAssignments.Request request(Owner owner, String code, Long clazz, List<Long> group) {
    LocalDateTime now = LocalDateTime.now(KST);
    return new ExamAssignments.Request(owner.id(), code, clazz, group == null ? null : "새 학생 묶음", group,
        now.minusHours(1), now.plusHours(1));
  }

  private <T> T as(Owner owner, java.util.function.Supplier<T> action) {
    var context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(new UsernamePasswordAuthenticationToken(owner.principal(), null,
        List.of(new SimpleGrantedAuthority("ROLE_TUTOR"))));
    SecurityContextHolder.setContext(context);
    try {
      return action.get();
    } finally {
      SecurityContextHolder.clearContext();
    }
  }

  private long assign(Owner owner, ExamAssignments.Request req, String requestId) {
    return as(owner, () -> confirm(owner, codi.requestExamAssignment(owner.principal(), "test-grant", requestId, req, "")));
  }

  private long confirm(Owner owner, Map<String, Object> draft) {
    var result = codi.confirmFromChat(owner.principal(), (String) draft.get("jobId"), (String) draft.get("planHash"), "");
    return ((Number) ((Map<?, ?>) result.get("result")).get("assignmentId")).longValue();
  }

  private JsonNode start(Cookie student, long assignmentId) throws Exception {
    return response(mvc.perform(post(APP + "/attempts").cookie(student)
        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("assignmentId", assignmentId))))
        .andExpect(status().isOk()).andReturn());
  }

  private JsonNode submit(Cookie student, long id, List<Map<String, Object>> answers) throws Exception {
    return response(mvc.perform(post(APP + "/attempts/" + id + "/submit").cookie(student)
        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("answers", answers))))
        .andExpect(status().isOk()).andReturn());
  }

  private JsonNode review(Cookie student, long id) throws Exception {
    return response(mvc.perform(get(APP + "/attempts/" + id + "/review").cookie(student))
        .andExpect(status().isOk()).andReturn());
  }

  private JsonNode readStatus(Owner owner, long assignmentId) throws Exception {
    return response(mvc.perform(get(API + "/" + assignmentId).cookie(owner.cookie()).param("businessId", owner.id().toString()))
        .andExpect(status().isOk()).andReturn());
  }

  private byte[] pdf(Owner owner, long assignmentId, String type) throws Exception {
    return mvc.perform(get(API + "/" + assignmentId + "/" + type + ".pdf")
        .cookie(owner.cookie()).param("businessId", owner.id().toString())).andExpect(status().isOk())
        .andReturn().getResponse().getContentAsByteArray();
  }

  private String pdfText(byte[] pdf, String hash) throws Exception {
    try (var doc = Loader.loadPDF(pdf)) {
      assertThat(doc.getDocumentInformation().getCustomMetadataValue("ExamVersionSHA256")).isEqualTo(hash);
      var stripper = new PDFTextStripper();
      for (int i = 1; i <= doc.getNumberOfPages(); ++i) {
        stripper.setStartPage(i);
        stripper.setEndPage(i);
        assertThat(stripper.getText(doc)).contains("SHA-256 " + hash);
      }
      return new PDFTextStripper().getText(doc);
    }
  }

  private JsonNode response(MvcResult result) throws Exception {
    return json.readTree(result.getResponse().getContentAsByteArray());
  }
}
