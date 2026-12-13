package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighGrammarBank;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * 예비고1 응시 기록(V1224) 실제 MySQL 흐름. 기록은 새 트랜잭션(REQUIRES_NEW)으로 남으므로
 * 테스트 전체를 한 트랜잭션으로 묶지 않고, 끝나면 만든 행을 지운다. 이름은 모두 가명이다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false",
    "buildit.unified-assistant.allowed-origins=http://localhost:8080"
})
class PreHighExamRecordMySqlTest {
  private static final String ORIGIN = "http://localhost:8080";
  private static final String GRAMMAR = "/api/naesintest/pre-high/grammar/1-1";

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired JwtTokenProvider jwt;
  @Autowired JdbcTemplate jdbc;
  @Autowired PreHighGrammarBank grammar;

  private final List<Long> userIds = new ArrayList<>();
  private final List<Long> studentIds = new ArrayList<>();
  private final List<Long> businessIds = new ArrayList<>();

  @AfterEach
  void cleanUp() {
    for (Long b : businessIds) {
      jdbc.update("DELETE c FROM student_exam_item_checks c JOIN student_exam_results r ON r.result_id = c.result_id"
          + " WHERE r.business_id = ?", b);
      jdbc.update("DELETE FROM student_exam_results WHERE business_id = ?", b);
      jdbc.update("DELETE FROM enrolled_signup_approvals WHERE business_id = ?", b);
    }
    for (Long s : studentIds) jdbc.update("DELETE FROM easy_students WHERE student_id = ?", s);
    for (Long b : businessIds) jdbc.update("DELETE FROM easy_businesses WHERE business_id = ?", b);
    for (Long u : userIds) jdbc.update("DELETE FROM users WHERE user_id = ?", u);
  }

  @Test
  @DisplayName("given 학원에 연결된 학생 when 3부 어법을 끝내면 then 새 응시 기록에 한 줄 남고 원장이 틀린 문항을 점검하며 학생은 읽기만 한다")
  void linkedStudent_finishGrammar_recordsOnceAndTutorChecks() throws Exception {
    // given: 가명 학원·학생과, 그 학생으로 가입한 사용자
    String tag = UUID.randomUUID().toString().substring(0, 8);
    long admin = user("ph-admin-" + tag, "ADMIN");
    long business = business("ph-" + tag, "가명 점검학원 " + tag);
    long student = student("가명학생");
    long learner = user("ph-student-" + tag, "STUDENT");
    link(student, business, admin, learner);
    Cookie me = cookie(learner, "ph-student-" + tag, "STUDENT");
    Cookie owner = cookie(admin, "ph-admin-" + tag, "ADMIN");
    var questions = grammar.get("1-1").questions();

    // when: 1번은 맞히고 2번은 틀리고, 나머지는 정답으로 끝낸다
    MockHttpSession session = new MockHttpSession();
    JsonNode state = act(me, session, Map.of("action", "start"));
    String attempt = state.get("id").asText();
    for (int n = 1; n <= questions.size(); n++) {
      int answer = questions.get(n - 1).answer();
      int choice = n == 2 ? (answer % 5) + 1 : answer;
      state = act(me, session, Map.of("action", "answer", "attempt", attempt, "number", n, "choice", choice));
    }
    // 결과 화면 새로 고침도 같은 응시다
    act(me, session, Map.of("action", "start"));

    // then: 한 줄만, 시험 코드와 답안지가 남는다
    assertThat(state.get("results")).hasSize(questions.size());
    List<Map<String, Object>> rows = jdbc.queryForList(
        "SELECT result_id, exam_code, attempt_id, attempt_key, score, max_score, correct_count, total_count, answer_sheet"
            + " FROM student_exam_results WHERE business_id = ?", business);
    assertThat(rows).hasSize(1);
    var row = rows.get(0);
    assertThat(row.get("exam_code")).isEqualTo("prehigh:p3:1-1");
    assertThat(row.get("attempt_id")).isNull();
    assertThat(row.get("attempt_key")).isEqualTo(attempt);
    assertThat(((Number) row.get("correct_count")).intValue()).isEqualTo(questions.size() - 1);
    assertThat(row.get("answer_sheet").toString()).contains("\"chosen\"");
    long resultId = ((Number) row.get("result_id")).longValue();

    // then: 원장 '새 응시 기록'에 틀린 문항 2번이 보인다
    JsonNode list = body(mvc.perform(get("/api/exam-results").param("businessId", "" + business).cookie(owner))
        .andExpect(status().isOk()).andReturn());
    JsonNode result = list.get("results").get(0);
    assertThat(result.get("examCode").asText()).isEqualTo("prehigh:p3:1-1");
    assertThat(result.get("wrongItems")).hasSize(1);
    assertThat(result.get("wrongItems").get(0).get("no").asText()).isEqualTo("2");

    // then: 해설은 ✘ 내 답 / ✔ 정답이 갈리고, 점검판에는 틀린 문항 1개
    JsonNode review = body(mvc.perform(get("/api/exam-results/" + resultId + "/review")
        .param("businessId", "" + business).cookie(owner)).andExpect(status().isOk()).andReturn());
    assertThat(review.get("kind").asText()).isEqualTo("NAESIN");
    JsonNode second = review.get("items").get(1);
    assertThat(second.get("orderNo").asInt()).isEqualTo(2);
    assertThat(second.get("isCorrect").asBoolean()).isFalse();
    assertThat(second.get("yourAnswer").asText()).isNotEqualTo(second.get("correctAnswer").asText());
    JsonNode board = body(mvc.perform(put("/api/exam-results/" + resultId + "/checks/2")
        .param("businessId", "" + business).cookie(owner).contentType(MediaType.APPLICATION_JSON)
        .content("{\"reason\":\"CONCEPT\",\"memo\":\"관계사 복습\",\"done\":true}"))
        .andExpect(status().isOk()).andReturn());
    assertThat(board.get("reviewTotal").asInt()).isEqualTo(1);
    assertThat(board.get("reviewDone").asInt()).isEqualTo(1);
    assertThat(jdbc.queryForObject("SELECT checked_at IS NOT NULL FROM student_exam_results WHERE result_id = ?",
        Boolean.class, resultId)).isTrue();

    // then: 학생은 내 기록·해설·점검(읽기)을 보고, 다른 학생은 못 본다
    JsonNode mine = body(mvc.perform(get("/api/naesintest/pre-high/records").cookie(me))
        .andExpect(status().isOk()).andReturn());
    assertThat(mine).hasSize(1);
    assertThat(mine.get(0).get("wrongCount").asInt()).isEqualTo(1);
    mvc.perform(get("/api/naesintest/pre-high/records/" + resultId + "/review").cookie(me)).andExpect(status().isOk());
    JsonNode notes = body(mvc.perform(get("/api/naesintest/pre-high/records/" + resultId + "/checks").cookie(me))
        .andExpect(status().isOk()).andReturn());
    assertThat(notes.toString()).contains("관계사 복습");
    long other = user("ph-other-" + tag, "STUDENT");
    mvc.perform(get("/api/naesintest/pre-high/records/" + resultId + "/review")
        .cookie(cookie(other, "ph-other-" + tag, "STUDENT"))).andExpect(status().isNotFound());
  }

  @Test
  @DisplayName("given 학원에 연결되지 않은 학생 when 3부 어법을 끝내면 then 응시 기록이 남지 않는다")
  void unlinkedStudent_finishGrammar_notRecorded() throws Exception {
    // given
    String tag = UUID.randomUUID().toString().substring(0, 8);
    long learner = user("ph-free-" + tag, "STUDENT");
    Cookie me = cookie(learner, "ph-free-" + tag, "STUDENT");
    var questions = grammar.get("1-1").questions();
    long before = jdbc.queryForObject("SELECT COUNT(*) FROM student_exam_results", Long.class);

    // when
    MockHttpSession session = new MockHttpSession();
    String attempt = act(me, session, Map.of("action", "start")).get("id").asText();
    for (int n = 1; n <= questions.size(); n++) {
      act(me, session, Map.of("action", "answer", "attempt", attempt, "number", n, "choice", 1));
    }

    // then
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM student_exam_results WHERE attempt_key = ?", Long.class, attempt))
        .isZero();
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM student_exam_results", Long.class)).isEqualTo(before);
    assertThat(body(mvc.perform(get("/api/naesintest/pre-high/records").cookie(me)).andExpect(status().isOk()).andReturn()))
        .isEmpty();
  }

  @Test
  @DisplayName("given 로그인한 학생의 세션 응시 when 같은 세션으로 응시·화면 요청을 보내면 then 세션 ID가 바뀌지 않아 동시에 연 화면도 같은 응시를 이어 간다")
  void loggedInRequests_keepTheSessionId() throws Exception {
    // given
    String tag = UUID.randomUUID().toString().substring(0, 8);
    long learner = user("ph-keep-" + tag, "STUDENT");
    Cookie me = cookie(learner, "ph-keep-" + tag, "STUDENT");
    MockHttpSession session = new MockHttpSession();
    String attempt = act(me, session, Map.of("action", "start")).get("id").asText();
    String id = session.getId();

    // when
    mvc.perform(get("/naesintest/pre-high/grammar/1-1").cookie(me).session(session)).andExpect(status().isOk());
    JsonNode again = act(me, session, Map.of("action", "start"));

    // then
    assertThat(session.getId()).isEqualTo(id);
    assertThat(again.get("id").asText()).isEqualTo(attempt);
  }

  private JsonNode act(Cookie cookie, MockHttpSession session, Map<String, Object> command) throws Exception {
    return body(mvc.perform(post(GRAMMAR).cookie(cookie).session(session).header("Origin", ORIGIN)
        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(command)))
        .andExpect(status().isOk()).andReturn());
  }

  private JsonNode body(MvcResult result) throws Exception {
    return json.readTree(result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
  }

  private Cookie cookie(long userId, String loginId, String role) {
    return new Cookie("ACCESS_TOKEN", jwt.issue(userId, loginId, role));
  }

  private long user(String loginId, String role) {
    jdbc.update("INSERT INTO users (login_id, password, name, nickname, role) VALUES (?, 'encoded', '가명', ?, ?)",
        loginId, loginId, role);
    long id = jdbc.queryForObject("SELECT user_id FROM users WHERE login_id = ?", Long.class, loginId);
    userIds.add(id);
    return id;
  }

  private long business(String code, String name) {
    jdbc.update("INSERT INTO easy_businesses (code, name, active, sort_order) VALUES (?, ?, 1, 1)", code, name);
    long id = jdbc.queryForObject("SELECT business_id FROM easy_businesses WHERE code = ?", Long.class, code);
    businessIds.add(id);
    return id;
  }

  private long student(String name) {
    jdbc.update("INSERT INTO easy_students (name, grade, status) VALUES (?, 1, 'ENROLLED')", name);
    long id = jdbc.queryForObject("SELECT MAX(student_id) FROM easy_students WHERE name = ?", Long.class, name);
    studentIds.add(id);
    return id;
  }

  private void link(long student, long business, long approvedBy, long usedBy) {
    jdbc.update("INSERT INTO enrolled_signup_approvals (student_id, business_id, approved_by, method, notice_version,"
        + " expires_at, used_at, used_by) VALUES (?, ?, ?, 'paper', '2026-11-24', NOW() + INTERVAL 1 DAY, NOW(), ?)",
        student, business, approvedBy, usedBy);
  }
}
