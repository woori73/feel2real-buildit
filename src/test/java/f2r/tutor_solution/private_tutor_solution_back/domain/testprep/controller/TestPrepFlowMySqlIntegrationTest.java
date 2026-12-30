package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.ParameterizedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

/**
 * TESTPREP 2단계 — 응시·답안·제출·채점·결과·오답 전 과정 MySQL 통합 테스트.
 *
 * <p>실제 V1076(스키마)+V1077(콘텐츠)가 Flyway로 적용된 DB에서, 기존 feel2real SSO(JWT ACCESS_TOKEN 쿠키)를
 * 재사용해 다음 불변식을 확인한다:
 * <ul>
 *   <li>목록 → 응시 시작 → 답안 저장 → 제출(자동채점) → 결과 조회 → 오답 조회가 순서대로 동작한다.</li>
 *   <li>미로그인 요청은 401로 차단된다.</li>
 *   <li>타인의 응시 기록은 존재를 노출하지 않고 404로 차단된다.</li>
 * </ul>
 * tp_attempts.user_id에는 FK가 없으므로 실제 User 행 없이 합성 userId로 응시자를 표현한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false"
})
@DisplayName("TESTPREP 2단계 MySQL 통합 — 응시·제출·채점·오답·접근 차단")
class TestPrepFlowMySqlIntegrationTest {

  private static final String API = "/api/testprep";
  private static final String VOCAB_EXAM = "TP-VOCAB-EASY";
  private static final long OWNER_ID = 900101L;
  private static final long OTHER_ID = 900202L;
  private static final String BAND_DISCLAIMER =
      "TestPrep internal band estimate — not an official ETS TOEFL iBT score.";
  private static final String SAT_EXAM = "TP-SAT-MINI-01";
  private static final String SAT_DISCLAIMER =
      "F2R internal score estimate — not an official College Board SAT score.";

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private JwtTokenProvider tokenProvider;
  @Autowired private JdbcTemplate jdbc;

  private Cookie auth(long userId) {
    return new Cookie("ACCESS_TOKEN", tokenProvider.issue(userId, "tp_" + userId, "STUDENT"));
  }

  /** 전 세트 이용자(관리자). 일반 회원은 종류마다 첫 세트만 풀 수 있어, 다른 세트를 푸는 테스트는 이 쿠키를 쓴다. */
  private Cookie full(long userId) {
    return new Cookie("ACCESS_TOKEN", tokenProvider.issue(userId, "tp_" + userId, "ADMIN"));
  }

  private JsonNode json(MvcResult r) throws Exception {
    return objectMapper.readTree(r.getResponse().getContentAsString());
  }

  private Map<Long, String> answerKeys() {
    Long examId = jdbc.queryForObject(
        "SELECT exam_id FROM tp_exams WHERE exam_code = ?", Long.class, VOCAB_EXAM);
    Map<Long, String> keys = new LinkedHashMap<>();
    jdbc.query(
        "SELECT question_id, answer_key FROM tp_questions WHERE exam_id = ? ORDER BY order_no",
        (java.sql.ResultSet rs) -> { keys.put(rs.getLong("question_id"), rs.getString("answer_key")); },
        examId);
    return keys;
  }

  private long startAttempt(long userId) throws Exception {
    MvcResult r = mockMvc.perform(post(API + "/attempts").cookie(auth(userId))
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("examCode", VOCAB_EXAM))))
        .andReturn();
    assertThat(r.getResponse().getStatus()).isEqualTo(200);
    return json(r).get("attemptId").asLong();
  }

  @Test
  @DisplayName("목록→응시→답안저장→제출→결과→오답조회 전체 흐름 (전원 정답)")
  void fullFlow_allCorrect() throws Exception {
    // 1) 시험 목록 (kind=VOCAB)
    MvcResult list = mockMvc.perform(get(API + "/exams").param("kind", "VOCAB").cookie(auth(OWNER_ID)))
        .andReturn();
    assertThat(list.getResponse().getStatus()).isEqualTo(200);
    JsonNode exams = json(list);
    List<String> codes = new ArrayList<>();
    exams.forEach(e -> codes.add(e.get("examCode").asText()));
    assertThat(codes).contains(VOCAB_EXAM);

    // 2) 응시 시작
    MvcResult start = mockMvc.perform(post(API + "/attempts").cookie(auth(OWNER_ID))
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("examCode", VOCAB_EXAM))))
        .andReturn();
    assertThat(start.getResponse().getStatus()).isEqualTo(200);
    JsonNode view = json(start);
    long attemptId = view.get("attemptId").asLong();
    assertThat(view.get("examCode").asText()).isEqualTo(VOCAB_EXAM);
    assertThat(view.get("questions")).hasSize(8);
    assertThat(view.get("bandDisclaimer").asText()).isEqualTo(BAND_DISCLAIMER);

    // 3) 답안 저장 — 실제 정답 키로每题 PUT
    Map<Long, String> keys = answerKeys();
    for (Map.Entry<Long, String> en : keys.entrySet()) {
      MvcResult put = mockMvc.perform(put(API + "/attempts/" + attemptId + "/answers").cookie(auth(OWNER_ID))
              .contentType(MediaType.APPLICATION_JSON)
              .content(objectMapper.writeValueAsString(
                  Map.of("questionId", en.getKey(), "answerText", en.getValue()))))
          .andReturn();
      assertThat(put.getResponse().getStatus()).isEqualTo(204);
    }

    // 4~5) 제출 + 자동채점
    MvcResult submit = mockMvc.perform(post(API + "/attempts/" + attemptId + "/submit")
            .cookie(auth(OWNER_ID)).contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andReturn();
    assertThat(submit.getResponse().getStatus()).isEqualTo(200);
    JsonNode card = json(submit);
    assertThat(card.get("accuracy").asDouble()).isEqualTo(100.0);
    assertThat(card.get("overallBand").asDouble()).isEqualTo(6.0);
    assertThat(card.get("bandDisclaimer").asText()).isEqualTo(BAND_DISCLAIMER);

    // 6) 결과(오답) 조회 — review
    MvcResult review = mockMvc.perform(get(API + "/attempts/" + attemptId + "/review").cookie(auth(OWNER_ID)))
        .andReturn();
    assertThat(review.getResponse().getStatus()).isEqualTo(200);
    JsonNode items = json(review).get("items");
    assertThat(items).hasSize(8);
    items.forEach(it -> assertThat(it.get("isCorrect").asBoolean()).isTrue());

    // 응시 이력
    MvcResult hist = mockMvc.perform(get(API + "/attempts").cookie(auth(OWNER_ID))).andReturn();
    assertThat(hist.getResponse().getStatus()).isEqualTo(200);
    JsonNode h = json(hist).get(0);
    assertThat(h.get("attemptId").asLong()).isEqualTo(attemptId);
    assertThat(h.get("status").asText()).isEqualTo("SUBMITTED");

    // 7) 오답Bank (learning) — 전원 정답이면 오답 0건
    MvcResult learning = mockMvc.perform(get(API + "/learning").cookie(auth(OWNER_ID))).andReturn();
    assertThat(learning.getResponse().getStatus()).isEqualTo(200);
    JsonNode lv = json(learning);
    assertThat(lv.get("wrongCount").asLong()).isEqualTo(0);
    assertThat(lv.get("bestBand").asDouble()).isEqualTo(6.0);
  }

  @Test
  @DisplayName("전원 오답 → 오답Bank에 8건 적재 및 오답 다시풀기 응시")
  void wrongAnswers_bankAndRetry() throws Exception {
    long attemptId = startAttempt(OWNER_ID);
    Map<Long, String> keys = answerKeys();
    List<Long> ids = new ArrayList<>();
    for (Map.Entry<Long, String> en : keys.entrySet()) {
      ids.add(en.getKey());
      String wrong = "ZZZ"; // 어떤 정답 키와도 다른 값
      MvcResult put = mockMvc.perform(put(API + "/attempts/" + attemptId + "/answers").cookie(auth(OWNER_ID))
              .contentType(MediaType.APPLICATION_JSON)
              .content(objectMapper.writeValueAsString(
                  Map.of("questionId", en.getKey(), "answerText", wrong))))
          .andReturn();
      assertThat(put.getResponse().getStatus()).isEqualTo(204);
    }

    MvcResult submit = mockMvc.perform(post(API + "/attempts/" + attemptId + "/submit")
            .cookie(auth(OWNER_ID)).contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andReturn();
    assertThat(submit.getResponse().getStatus()).isEqualTo(200);
    JsonNode card = json(submit);
    assertThat(card.get("accuracy").asDouble()).isEqualTo(0.0);
    assertThat(card.get("overallBand").asDouble()).isEqualTo(1.5);

    MvcResult learning = mockMvc.perform(get(API + "/learning").cookie(auth(OWNER_ID))).andReturn();
    JsonNode lv = json(learning);
    assertThat(lv.get("wrongCount").asLong()).isEqualTo(8);
    assertThat(lv.get("wrongItems")).hasSize(8);

    // 오답 다시풀기 — 오답 questionIds만 넘기면 그 문제만 응시 생성
    MvcResult retry = mockMvc.perform(post(API + "/attempts").cookie(auth(OWNER_ID))
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(
                Map.of("examCode", VOCAB_EXAM, "questionIds", ids))))
        .andReturn();
    assertThat(retry.getResponse().getStatus()).isEqualTo(200);
    assertThat(json(retry).get("questions")).hasSize(8);
  }

  @Test
  @DisplayName("given 회원이 연습 세트를 시작했을 때, when 같은 회원이 응시를 다시 불러오면, then 200으로 같은 문항과 남은 시간을 받는다")
  void ownerResumesOwnAttempt() throws Exception {
    // given
    long attemptId = startAttempt(OWNER_ID);
    // when
    MvcResult resume = mockMvc.perform(get(API + "/attempts/" + attemptId).cookie(auth(OWNER_ID))).andReturn();
    // then
    assertThat(resume.getResponse().getStatus()).isEqualTo(200);
    JsonNode view = json(resume);
    assertThat(view.get("attemptId").asLong()).isEqualTo(attemptId);
    assertThat(view.get("status").asText()).isEqualTo("IN_PROGRESS");
    assertThat(view.get("questions")).isNotEmpty();
    assertThat(view.get("remainingSec").asLong()).isPositive();
  }

  @Test
  @DisplayName("타인의 응시 기록은 404로 존재 자체를 숨긴다")
  void crossUserAttemptIsNotFound() throws Exception {
    long attemptId = startAttempt(OWNER_ID);

    MvcResult resume = mockMvc.perform(get(API + "/attempts/" + attemptId).cookie(auth(OTHER_ID))).andReturn();
    assertThat(resume.getResponse().getStatus()).isEqualTo(404);

    MvcResult review = mockMvc.perform(
        get(API + "/attempts/" + attemptId + "/review").cookie(auth(OTHER_ID))).andReturn();
    assertThat(review.getResponse().getStatus()).isEqualTo(404);

    MvcResult put = mockMvc.perform(put(API + "/attempts/" + attemptId + "/answers").cookie(auth(OTHER_ID))
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("questionId", 1L, "answerText", "A"))))
        .andReturn();
    assertThat(put.getResponse().getStatus()).isEqualTo(404);

    // 다른 사용자의 학습 대시보드에는OWNER의 오답이 드러나지 않는다.
    MvcResult otherLearning = mockMvc.perform(get(API + "/learning").cookie(auth(OTHER_ID))).andReturn();
    assertThat(json(otherLearning).get("totalAttempts").asLong()).isEqualTo(0);
  }

  @Test
  @DisplayName("미로그인 요청은 401로 차단된다")
  void unauthenticatedRequestsAreBlocked() throws Exception {
    assertThat(mockMvc.perform(get(API + "/exams").param("kind", "VOCAB"))
        .andReturn().getResponse().getStatus()).isEqualTo(401);
    assertThat(mockMvc.perform(post(API + "/attempts").contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("examCode", VOCAB_EXAM))))
        .andReturn().getResponse().getStatus()).isEqualTo(401);
    assertThat(mockMvc.perform(get(API + "/learning"))
        .andReturn().getResponse().getStatus()).isEqualTo(401);
  }
  @Test
  @DisplayName("SAT 미니 세트: 전원 정답(주관식은 다른 꼴의 같은 값)이면 영역 800·합계 1600, SAT 안내 문구")
  void satFlow_allCorrectWithEquivalentSpr() throws Exception {
    // given — kind=SAT 목록에 미니 세트가 있다
    MvcResult list = mockMvc.perform(get(API + "/exams").param("kind", "SAT").cookie(auth(OWNER_ID))).andReturn();
    List<String> codes = new ArrayList<>();
    json(list).forEach(e -> codes.add(e.get("examCode").asText()));
    assertThat(codes).contains(SAT_EXAM);

    MvcResult start = mockMvc.perform(post(API + "/attempts").cookie(auth(OWNER_ID))
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("examCode", SAT_EXAM))))
        .andReturn();
    JsonNode view = json(start);
    long attemptId = view.get("attemptId").asLong();
    assertThat(view.get("kind").asText()).isEqualTo("SAT");
    assertThat(view.get("questions")).hasSize(18);
    assertThat(view.get("bandDisclaimer").asText()).isEqualTo(SAT_DISCLAIMER);
    view.get("questions").forEach(q -> {
      JsonNode help;
      try { help = objectMapper.readTree(q.get("koHelpJson").asText()); } catch (Exception e) { throw new AssertionError(e); }
      assertThat(help.get("translation").asText()).as("해설 한글 해석").isNotBlank();
      assertThat(help.get("vocab").size()).as("해설 어휘").isPositive();
      assertThat(help.get("solution").asText()).as("해설 풀이").isNotBlank();
      assertThat(help.get("strategy").asText()).as("해설 전략").isNotBlank();
    });

    // when — 정답 키로 답한다. 주관식 '21/2|10.5'는 42/4로 입력해 동치 채점을 확인한다.
    List<Map<String, Object>> answers = new ArrayList<>();
    jdbc.query("SELECT q.question_id, q.answer_key FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id"
            + " WHERE e.exam_code = ? ORDER BY q.order_no",
        (java.sql.ResultSet rs) -> {
          String key = rs.getString("answer_key");
          answers.add(Map.of("questionId", rs.getLong("question_id"),
              "answerText", "21/2|10.5".equals(key) ? "42/4" : key.split("\\|")[0]));
        }, SAT_EXAM);
    MvcResult submit = mockMvc.perform(post(API + "/attempts/" + attemptId + "/submit").cookie(auth(OWNER_ID))
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("answers", answers))))
        .andReturn();

    // then
    assertThat(submit.getResponse().getStatus()).isEqualTo(200);
    JsonNode card = json(submit);
    assertThat(card.get("kind").asText()).isEqualTo("SAT");
    assertThat(card.get("totalScaled").asInt()).isEqualTo(1600);
    assertThat(card.get("overallBand").isNull()).isTrue();
    assertThat(card.get("bandDisclaimer").asText()).isEqualTo(SAT_DISCLAIMER);
    List<String> sections = new ArrayList<>();
    card.get("sections").forEach(s -> {
      sections.add(s.get("section").asText());
      assertThat(s.get("scaled").asInt()).isEqualTo(800);
      assertThat(s.get("band").isNull()).isTrue();
    });
    assertThat(sections).containsExactly("RW", "MATH");

    MvcResult review = mockMvc.perform(get(API + "/attempts/" + attemptId + "/review").cookie(auth(OWNER_ID))).andReturn();
    JsonNode rv = json(review);
    assertThat(rv.get("totalScaled").asInt()).isEqualTo(1600);
    rv.get("items").forEach(it -> assertThat(it.get("isCorrect").asBoolean()).as(it.get("prompt").asText()).isTrue());

    JsonNode h = json(mockMvc.perform(get(API + "/attempts").cookie(auth(OWNER_ID))).andReturn()).get(0);
    assertThat(h.get("kind").asText()).isEqualTo("SAT");
    assertThat(h.get("totalScaled").asInt()).isEqualTo(1600);
  }

  @Test
  @DisplayName("SAT 미니 세트: 답 없이 제출하면 영역 200·합계 400, 오답 18건이 오답 목록에 쌓인다")
  void satFlow_blankSubmit() throws Exception {
    MvcResult start = mockMvc.perform(post(API + "/attempts").cookie(auth(OTHER_ID))
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("examCode", SAT_EXAM))))
        .andReturn();
    long attemptId = json(start).get("attemptId").asLong();

    JsonNode card = json(mockMvc.perform(post(API + "/attempts/" + attemptId + "/submit").cookie(auth(OTHER_ID))
        .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn());

    assertThat(card.get("totalScaled").asInt()).isEqualTo(400);
    assertThat(json(mockMvc.perform(get(API + "/learning").cookie(auth(OTHER_ID))).andReturn())
        .get("wrongCount").asLong()).isEqualTo(18);
  }

  @Test
  @DisplayName("given SAT 오답, when 오답만 다시 풀어 모두 맞혀도 추정 점수(800·1600)는 비고 정답 수만 나오며, 내 점수 목록에도 점수 없이 정답 수가 있다")
  void satRetry_noEstimate() throws Exception {
    // given — 미니 세트를 답 없이 제출해 18문항이 모두 오답
    JsonNode view = json(mockMvc.perform(post(API + "/attempts").cookie(auth(OWNER_ID))
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("examCode", SAT_EXAM)))).andReturn());
    mockMvc.perform(post(API + "/attempts/" + view.get("attemptId").asLong() + "/submit").cookie(auth(OWNER_ID))
        .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn();
    List<Long> ids = new ArrayList<>();
    for (int i = 0; i < 3; i++) ids.add(view.get("questions").get(i).get("questionId").asLong());
    // when — 틀린 3문항만 다시 풀어 모두 맞힌다
    JsonNode retry = json(mockMvc.perform(post(API + "/attempts").cookie(auth(OWNER_ID))
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("examCode", SAT_EXAM, "questionIds", ids)))).andReturn());
    long retryId = retry.get("attemptId").asLong();
    List<Map<String, Object>> answers = new ArrayList<>();
    for (Long id : ids) {
      answers.add(Map.of("questionId", id, "answerText",
          jdbc.queryForObject("SELECT answer_key FROM tp_questions WHERE question_id = ?", String.class, id).split("\\|")[0]));
    }
    JsonNode card = json(mockMvc.perform(post(API + "/attempts/" + retryId + "/submit")
        .cookie(auth(OWNER_ID)).contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("answers", answers)))).andReturn());
    // then — 3문항으로 800·1600점을 내지 않는다
    assertThat(retry.get("questions")).hasSize(3);
    assertThat(card.get("totalScaled").isNull()).isTrue();
    assertThat(card.get("totalMax").isNull()).isTrue();
    int correct = 0;
    for (JsonNode s : card.get("sections")) {
      assertThat(s.get("scaled").isNull()).isTrue();
      assertThat(s.get("scaleMax").isNull()).isTrue();
      correct += s.get("correct").asInt();
    }
    assertThat(correct).isEqualTo(3);
    assertThat(json(mockMvc.perform(get(API + "/attempts/" + retryId + "/review").cookie(auth(OWNER_ID))).andReturn())
        .get("totalScaled").isNull()).isTrue();
    for (JsonNode h : json(mockMvc.perform(get(API + "/attempts").cookie(auth(OWNER_ID))).andReturn())) {
      if (h.get("attemptId").asLong() == retryId) {
        assertThat(h.get("totalScaled").isNull()).isTrue();
        assertThat(h.get("correctCount").asInt()).isEqualTo(3);
        assertThat(h.get("autoCount").asInt()).isEqualTo(3);
      } else {
        assertThat(h.get("totalScaled").asInt()).isEqualTo(400); // 전체 응시는 그대로 점수를 낸다
      }
    }
  }

  @Test
  @DisplayName("Practice Test Player에서 옮긴 SAT 세트 2개: 각 21문항, 전원 정답이면 1600, 모든 문항에 해설란 자료")
  void ptpSatSets_allCorrect() throws Exception {
    for (String code : new String[] {"TP-SAT-MINI-02", "TP-SAT-KO-01"}) {
      // given
      JsonNode view = json(mockMvc.perform(post(API + "/attempts").cookie(full(OWNER_ID))
          .contentType(MediaType.APPLICATION_JSON)
          .content(objectMapper.writeValueAsString(Map.of("examCode", code)))).andReturn());
      assertThat(view.get("questions")).as(code).hasSize(21);
      view.get("questions").forEach(qn -> {
        JsonNode help;
        try { help = objectMapper.readTree(qn.get("koHelpJson").asText()); } catch (Exception e) { throw new AssertionError(e); }
        assertThat(help.get("solution").asText()).as(code + " 풀이").isNotBlank();
        assertThat(help.get("strategy").asText()).as(code + " 전략").isNotBlank();
        assertThat(help.get("vocab").size()).as(code + " 어휘").isPositive();
      });
      // when — 정답 키(주관식은 첫 허용 답)로 제출
      List<Map<String, Object>> answers = new ArrayList<>();
      jdbc.query("SELECT q.question_id, q.answer_key FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id"
              + " WHERE e.exam_code = ? ORDER BY q.order_no",
          (java.sql.ResultSet rs) -> {
            answers.add(Map.of("questionId", rs.getLong("question_id"), "answerText", rs.getString("answer_key").split("\\|")[0]));
          }, code);
      JsonNode card = json(mockMvc.perform(post(API + "/attempts/" + view.get("attemptId").asLong() + "/submit")
          .cookie(full(OWNER_ID)).contentType(MediaType.APPLICATION_JSON)
          .content(objectMapper.writeValueAsString(Map.of("answers", answers)))).andReturn());
      // then
      assertThat(card.get("totalScaled").asInt()).as(code).isEqualTo(1600);
    }
  }

  @Test
  @DisplayName("given SAT 연습 세트 01(V1129), when 정답 키로 제출하면 49문항(읽기·쓰기 27 + 수학 22)·1600점이고 모든 문항에 해설란 자료가 있다")
  void satPractice01_allCorrect() throws Exception {
    // given
    String code = "TP-SAT-PRAC-01";
    JsonNode view = json(mockMvc.perform(post(API + "/attempts").cookie(full(OWNER_ID))
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("examCode", code)))).andReturn());
    List<String> sections = new ArrayList<>();
    view.get("questions").forEach(qn -> {
      sections.add(qn.get("section").asText());
      JsonNode help;
      try { help = objectMapper.readTree(qn.get("koHelpJson").asText()); } catch (Exception e) { throw new AssertionError(e); }
      assertThat(help.get("solution").asText()).as("풀이").isNotBlank();
      assertThat(help.get("strategy").asText()).as("전략").isNotBlank();
    });
    // when — 정답 키(주관식은 첫 허용 답)로 제출
    List<Map<String, Object>> answers = new ArrayList<>();
    jdbc.query("SELECT q.question_id, q.answer_key FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id"
            + " WHERE e.exam_code = ? ORDER BY q.order_no",
        (java.sql.ResultSet rs) -> {
          answers.add(Map.of("questionId", rs.getLong("question_id"), "answerText", rs.getString("answer_key").split("\\|")[0]));
        }, code);
    JsonNode card = json(mockMvc.perform(post(API + "/attempts/" + view.get("attemptId").asLong() + "/submit")
        .cookie(full(OWNER_ID)).contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("answers", answers)))).andReturn());
    // then
    assertThat(sections).hasSize(49);
    assertThat(sections.stream().filter("RW"::equals).count()).isEqualTo(27);
    assertThat(sections.stream().filter("MATH"::equals).count()).isEqualTo(22);
    assertThat(card.get("totalScaled").asInt()).isEqualTo(1600);
  }

  @ParameterizedTest
  @ValueSource(strings = {"TP-SAT-FULL-01", "TP-SAT-FULL-02", "TP-SAT-FULL-03", "TP-SAT-FULL-04"})
  @DisplayName("given SAT 실전 회차, when 정답 키로 제출하면 98문항(읽기·쓰기 54 + 수학 44)·1600점이고 한국어 해설은 1~2회만 풀면서, 해설 화면에서는 모든 회차에 나온다")
  void satFull_allCorrect(String code) throws Exception {
    // given
    JsonNode view = json(mockMvc.perform(post(API + "/attempts").cookie(full(OWNER_ID))
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("examCode", code)))).andReturn());
    boolean helpInRun = code.endsWith("01") || code.endsWith("02");
    List<String> sections = new ArrayList<>();
    view.get("questions").forEach(qn -> {
      sections.add(qn.get("section").asText());
      assertThat(qn.get("koHelpJson").isNull()).as("풀이 중 해설").isEqualTo(!helpInRun);
    });
    // when — 정답 키(주관식은 첫 허용 답)로 제출
    List<Map<String, Object>> answers = new ArrayList<>();
    jdbc.query("SELECT q.question_id, q.answer_key FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id"
            + " WHERE e.exam_code = ? ORDER BY q.order_no",
        (java.sql.ResultSet rs) -> {
          answers.add(Map.of("questionId", rs.getLong("question_id"), "answerText", rs.getString("answer_key").split("\\|")[0]));
        }, code);
    JsonNode card = json(mockMvc.perform(post(API + "/attempts/" + view.get("attemptId").asLong() + "/submit")
        .cookie(full(OWNER_ID)).contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("answers", answers)))).andReturn());
    // then
    assertThat(sections).hasSize(98);
    assertThat(sections.stream().filter("RW"::equals).count()).isEqualTo(54);
    assertThat(sections.stream().filter("MATH"::equals).count()).isEqualTo(44);
    assertThat(card.get("totalScaled").asInt()).isEqualTo(1600);
    JsonNode review = json(mockMvc.perform(get(API + "/attempts/" + view.get("attemptId").asLong() + "/review").cookie(full(OWNER_ID))).andReturn());
    assertThat(review.get("items")).hasSize(98).allSatisfy(item -> {
      JsonNode help = objectMapper.readTree(item.get("koHelpJson").asText());
      assertThat(help.get("solution").asText()).as("풀이").isNotBlank();
      assertThat(help.get("strategy").asText()).as("전략").isNotBlank();
    });
  }

  @ParameterizedTest
  @ValueSource(strings = {"TP-AP-LANG-01", "TP-AP-LANG-02", "TP-AP-LANG-03", "TP-AP-LANG-04"})
  @DisplayName("given AP 영어 회차, when 객관식 정답 키로 제출하면 48문항 가운데 45개가 모두 맞고 문항마다 해설란 자료가 있다")
  void apLang_allCorrect(String code) throws Exception {
    // given
    JsonNode view = json(mockMvc.perform(post(API + "/attempts").cookie(full(OWNER_ID))
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("examCode", code)))).andReturn());
    assertThat(view.get("questions")).hasSize(48);
    // when
    List<Map<String, Object>> answers = new ArrayList<>();
    jdbc.query("SELECT q.question_id, q.answer_key FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id"
            + " WHERE e.exam_code = ? AND q.section = 'MC' AND q.ko_help_json IS NOT NULL ORDER BY q.order_no",
        (java.sql.ResultSet rs) -> {
          answers.add(Map.of("questionId", rs.getLong("question_id"), "answerText", rs.getString("answer_key")));
        }, code);
    JsonNode card = json(mockMvc.perform(post(API + "/attempts/" + view.get("attemptId").asLong() + "/submit")
        .cookie(full(OWNER_ID)).contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("answers", answers)))).andReturn());
    // then
    assertThat(answers).hasSize(45);
    assertThat(card.get("sections").get(0).get("correct").asInt()).isEqualTo(45);
  }

  @Test
  @DisplayName("given iBT 연습 세트 09(V1130), when 문항을 조회하면 120문항이고 객관식 정답 글자는 선택지 범위 안, 문장 만들기 정답은 칩을 모두 한 번씩 쓴다")
  void practiceSet09_answerKeysMatchChoices() throws Exception {
    // given
    String code = "TP-PRACTICE-2026-SET09";
    // when
    List<Map<String, Object>> rows = jdbc.queryForList(
        "SELECT q.order_no, q.task_type, q.choices_json, q.answer_key, q.auto_score FROM tp_questions q"
            + " JOIN tp_exams e ON e.exam_id = q.exam_id WHERE e.exam_code = ? ORDER BY q.order_no", code);
    // then
    assertThat(rows).hasSize(120);
    for (Map<String, Object> row : rows) {
      String type = (String) row.get("task_type");
      Object no = row.get("order_no");
      if (row.get("choices_json") == null) continue;
      List<String> choices = new ArrayList<>();
      objectMapper.readTree((String) row.get("choices_json")).forEach(c -> choices.add(c.asText()));
      String key = (String) row.get("answer_key");
      if ("BUILD_SENTENCE".equals(type)) {
        List<String> words = new ArrayList<>(List.of(key.trim().split("\\s+")));
        java.util.Collections.sort(words);
        java.util.Collections.sort(choices);
        assertThat(words).as("문장 만들기 " + no).isEqualTo(choices);
      } else {
        assertThat(key).as("정답 글자 " + no).matches("[A-D]");
        assertThat(key.charAt(0) - 'A').as("정답 위치 " + no).isLessThan(choices.size());
      }
    }
  }

  @Test
  @DisplayName("given iBT 연습 세트 10·11, when 문항을 조회하면 각 120문항이고 정답은 선택지 안, 칩은 한 번씩, 객관식 해설에는 정답 근거와 오답 보기별 이유가 있다")
  void practiceSets10and11_keysAndDetailedExplanations() throws Exception {
    for (String code : List.of("TP-PRACTICE-2026-SET10", "TP-PRACTICE-2026-SET11")) {
      // given / when
      List<Map<String, Object>> rows = jdbc.queryForList(
          "SELECT q.order_no, q.task_type, q.choices_json, q.answer_key, q.explanation FROM tp_questions q"
              + " JOIN tp_exams e ON e.exam_id = q.exam_id WHERE e.exam_code = ? AND e.status = 'PUBLISHED' ORDER BY q.order_no",
          code);
      // then
      assertThat(rows).as(code).hasSize(120);
      for (Map<String, Object> row : rows) {
        String where = code + " " + row.get("order_no");
        String explanation = (String) row.get("explanation");
        assertThat(explanation).as("해설 " + where).isNotBlank();
        if (row.get("choices_json") == null) continue;
        List<String> choices = new ArrayList<>();
        objectMapper.readTree((String) row.get("choices_json")).forEach(c -> choices.add(c.asText()));
        String key = (String) row.get("answer_key");
        if ("BUILD_SENTENCE".equals(row.get("task_type"))) {
          List<String> words = new ArrayList<>(List.of(key.trim().split("\\s+")));
          java.util.Collections.sort(words);
          java.util.Collections.sort(choices);
          assertThat(words).as("문장 만들기 " + where).isEqualTo(choices);
          assertThat(explanation).as("정답 문장 " + where).startsWith("정답");
        } else {
          assertThat(key).as("정답 글자 " + where).matches("[A-D]");
          assertThat(choices).as("선택지 " + where).hasSize(4);
          assertThat(explanation).as("정답 근거 " + where).startsWith("정답 (" + key + ")").contains("근거:", "오답 풀이");
          for (String letter : List.of("A", "B", "C", "D")) {
            if (!letter.equals(key)) assertThat(explanation).as("오답 이유 " + letter + " " + where).contains("(" + letter + ")");
          }
        }
      }
    }
    // then: V1247 — 세트 10 28번(waive) 정답 선택지는 not charge(V1294에서 정답 자리가 A로 바뀜)
    Map<String, Object> waive = jdbc.queryForMap(
        "SELECT q.choices_json, q.explanation FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id"
            + " WHERE e.exam_code = 'TP-PRACTICE-2026-SET10' AND q.order_no = 28");
    assertThat((String) waive.get("choices_json")).contains("\"not charge\"").doesNotContain("cancel");
    assertThat((String) waive.get("explanation")).startsWith("정답 (A) not charge");
  }

  @Test
  @DisplayName("given iBT 연습 세트 02~17·시험 전 족보 1회(V1294 보강·V1291~V1293·V1303 낱말 완성 서답형·V1312~V1315), when 문항을 조회하면 각 120문항(쓰기·말하기는 실전 구성, 말하기 대본 포함)이고 객관식 해설은 근거·풀이·오답 보기마다 따로 한 줄 이유를 가진다")
  void practiceSets12to14_wrongAnswerReasonPerOption() throws Exception {
    List<String> codes = new ArrayList<>();
    for (int set = 2; set <= 17; set++) codes.add(String.format("TP-PRACTICE-2026-SET%02d", set));
    codes.add("TP-PRACTICE-2026-JOKBO01");
    for (String code : codes) {
      // given / when
      List<Map<String, Object>> rows = jdbc.queryForList(
          "SELECT q.order_no, q.task_type, q.prompt, q.audio_mode, q.body_text, q.choices_json, q.answer_key, q.explanation FROM tp_questions q"
              + " JOIN tp_exams e ON e.exam_id = q.exam_id WHERE e.exam_code = ? AND e.status = 'PUBLISHED' ORDER BY q.order_no",
          code);
      // then
      assertThat(rows).as(code).hasSize(120);
      Map<Object, Long> perType = rows.stream()
          .collect(java.util.stream.Collectors.groupingBy(r -> r.get("task_type"), java.util.stream.Collectors.counting()));
      assertThat(perType).as("실전 구성 " + code).containsEntry("BUILD_SENTENCE", 10L).containsEntry("WRITE_EMAIL", 1L)
          .containsEntry("WRITE_DISCUSSION", 1L).containsEntry("SPEAK_REPEAT", 7L).containsEntry("SPEAK_INTERVIEW", 4L);
      for (Map<String, Object> row : rows) {
        String where = code + " " + row.get("order_no");
        String explanation = (String) row.get("explanation");
        assertThat(explanation).as("해설 " + where).isNotBlank();
        if ("COMPLETE_THE_WORDS".equals(row.get("task_type"))) {
          assertTypedCompleteTheWords(row, where);
          continue;
        }
        if (row.get("choices_json") == null) {
          assertThat(explanation).as("채점 기준 " + where).startsWith("자동 채점 없음").contains("채점 체크리스트");
          if (String.valueOf(row.get("task_type")).startsWith("SPEAK")) {
            assertThat(explanation).as("말하기 대본 " + where).contains("\n대본: " + row.get("body_text"), "\n해석: ");
            assertThat(row.get("audio_mode")).as("듣고 말하기 " + where).isEqualTo("TTS");
          }
          continue;
        }
        List<String> choices = new ArrayList<>();
        objectMapper.readTree((String) row.get("choices_json")).forEach(c -> choices.add(c.asText()));
        String key = (String) row.get("answer_key");
        if ("BUILD_SENTENCE".equals(row.get("task_type"))) {
          List<String> words = new ArrayList<>(List.of(key.trim().split("\\s+")));
          java.util.Collections.sort(words);
          java.util.Collections.sort(choices);
          assertThat(words).as("문장 만들기 " + where).isEqualTo(choices);
          assertThat(explanation).as("정답 문장 " + where).startsWith("정답 문장:").contains("해석:", "구조:", "흔한 오답:");
          continue;
        }
        assertThat(key).as("정답 글자 " + where).matches("[A-D]");
        assertThat(choices).as("선택지 " + where).hasSize(4);
        assertThat(explanation).as("해설 구성 " + where).startsWith("정답 (" + key + ") ").contains("\n근거:", "\n풀이:", "\n오답 풀이\n");
        String wrongPart = explanation.substring(explanation.indexOf("\n오답 풀이\n"));
        for (String letter : List.of("A", "B", "C", "D")) {
          assertThat(wrongPart.contains("\n(" + letter + ") ")).as("오답 이유 줄 " + letter + " " + where).isEqualTo(!letter.equals(key));
        }
      }
    }
  }

  @Test
  @DisplayName("given V1312~V1315, when 15~17회와 시험 전 족보를 조회하면 목록 부제에 출제 경향 표기가 있고 족보 해설은 모두 [출제 경향] 줄로 끝난다")
  void sets15to17AndJokboCarryTrendLabels() {
    // given / when
    List<Map<String, Object>> exams = jdbc.queryForList(
        "SELECT exam_code, subtitle, kind, status FROM tp_exams WHERE exam_code IN"
            + " ('TP-PRACTICE-2026-SET15','TP-PRACTICE-2026-SET16','TP-PRACTICE-2026-SET17','TP-PRACTICE-2026-JOKBO01') ORDER BY exam_code");
    List<String> jokboEndings = jdbc.queryForList(
        "SELECT q.explanation FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id WHERE e.exam_code = 'TP-PRACTICE-2026-JOKBO01'",
        String.class);
    // then
    assertThat(exams).hasSize(4);
    for (Map<String, Object> e : exams) {
      assertThat(e.get("kind")).isEqualTo("PRACTICE");
      assertThat(e.get("status")).isEqualTo("PUBLISHED");
      String expected = "TP-PRACTICE-2026-JOKBO01".equals(e.get("exam_code")) ? "시험 전 족보 · 2026 출제 후기 각색" : "2026 출제 경향 반영";
      assertThat((String) e.get("subtitle")).as("부제 " + e.get("exam_code")).startsWith(expected);
    }
    assertThat(jokboEndings).hasSize(120);
    for (String ex : jokboEndings) {
      String last = ex.substring(ex.lastIndexOf('\n') + 1);
      assertThat(last).as("족보 해설 마지막 줄").startsWith("[출제 경향] ");
    }
  }

  @Test
  @DisplayName("given iBT 연습 세트 02~08(V1134 보정 뒤), when 문항을 조회하면 읽기·듣기 발문에 실제 질문이 있고 문장 만들기 정답은 칩을 모두 한 번씩 쓴다")
  void practiceSets02to08_promptsCarryQuestions() throws Exception {
    // given
    List<String> questionTypes =
        List.of("READ_DAILY_LIFE", "LISTEN_CONVERSATION", "LISTEN_ANNOUNCEMENT", "LISTEN_TALK");
    for (int set = 2; set <= 8; set++) {
      String code = "TP-PRACTICE-2026-SET0" + set;
      // when
      List<Map<String, Object>> rows = jdbc.queryForList(
          "SELECT q.order_no, q.task_type, q.prompt, q.choices_json, q.answer_key FROM tp_questions q"
              + " JOIN tp_exams e ON e.exam_id = q.exam_id WHERE e.exam_code = ? ORDER BY q.order_no", code);
      // then
      assertThat(rows).as(code).hasSize(120);
      for (Map<String, Object> row : rows) {
        String type = (String) row.get("task_type");
        String where = code + " " + row.get("order_no");
        String prompt = ((String) row.get("prompt")).trim();
        if (questionTypes.contains(type)) {
          assertThat(prompt).as("발문에 질문 " + where).contains("?");
          assertThat(prompt).as("일반 지시문으로 끝나지 않음 " + where).doesNotEndWith("answer the question.");
        } else if ("BUILD_SENTENCE".equals(type)) {
          List<String> chips = new ArrayList<>();
          objectMapper.readTree((String) row.get("choices_json")).forEach(c -> chips.add(c.asText().toLowerCase()));
          List<String> words = new ArrayList<>(List.of(((String) row.get("answer_key")).trim().toLowerCase().split("\\s+")));
          java.util.Collections.sort(chips);
          java.util.Collections.sort(words);
          assertThat(words).as("문장 만들기 " + where).isEqualTo(chips);
        }
      }
    }
  }

  /**
   * 낱말 완성(V1303 서답형): 보기 없음, 정답 키 「빠진 글자|완성 낱말」, 발문 빈칸(밑줄 수 = 글자 수)에 글자를 넣으면 낱말이 되고,
   * 해설 첫 줄은 「정답: 글자 → 낱말」이며 보기 글자 (A)~(D)가 남아 있지 않다.
   */
  private void assertTypedCompleteTheWords(Map<String, Object> row, String where) {
    assertThat(row.get("choices_json")).as("보기 없음 " + where).isNull();
    String key = ((String) row.get("answer_key")).trim();
    assertThat(key).as("정답 키 " + where).matches("[a-z]+\\|[A-Za-z'-]+");
    String letters = key.substring(0, key.indexOf('|'));
    String word = key.substring(key.indexOf('|') + 1);
    java.util.regex.Matcher m = java.util.regex.Pattern.compile("([A-Za-z]*)(_(?: ?_)*)").matcher((String) row.get("prompt"));
    assertThat(m.find()).as("낱말 완성 빈칸 " + where).isTrue();
    assertThat(m.group(2).replace(" ", "")).as("밑줄 수 = 글자 수 " + where).hasSize(letters.length());
    assertThat(word.toLowerCase()).as("빈칸에 정답 글자를 넣은 낱말 " + where).startsWith((m.group(1) + letters).toLowerCase());
    String explanation = (String) row.get("explanation");
    assertThat(explanation.split("\n")[0]).as("해설 첫 줄 " + where).isEqualTo("정답: " + letters + " → " + word);
    assertThat(explanation).as("보기 글자 없음 " + where).doesNotContainPattern("\\([A-D]\\)").doesNotContain("오답 풀이");
  }

  @Test
  @DisplayName("given iBT 세트 13 응시(낱말 완성 서답형), when 빠진 글자·낱말 전체·틀린 글자로 답해 제출하면, then 앞의 둘은 정답, 틀린 글자는 오답이고 복습에 정답 키가 보인다")
  void typedCompleteTheWords_scoresLettersOrWholeWord() throws Exception {
    // given
    MvcResult start = mockMvc.perform(post(API + "/attempts").cookie(full(OWNER_ID))
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("examCode", "TP-PRACTICE-2026-SET13"))))
        .andReturn();
    assertThat(start.getResponse().getStatus()).isEqualTo(200);
    long attemptId = json(start).get("attemptId").asLong();
    List<JsonNode> ctw = new ArrayList<>();
    json(start).get("questions").forEach(q -> { if ("COMPLETE_THE_WORDS".equals(q.get("taskType").asText())) ctw.add(q); });
    assertThat(ctw).hasSizeGreaterThanOrEqualTo(3);
    ctw.forEach(q -> assertThat(q.get("choices")).as("응시 화면에 보기 없음").isEmpty());
    Map<Long, String> keys = new LinkedHashMap<>();
    for (JsonNode q : ctw.subList(0, 3)) {
      keys.put(q.get("questionId").asLong(),
          jdbc.queryForObject("SELECT answer_key FROM tp_questions WHERE question_id = ?", String.class, q.get("questionId").asLong()));
    }
    List<Long> ids = new ArrayList<>(keys.keySet());
    String k0 = keys.get(ids.get(0)), k1 = keys.get(ids.get(1));
    Map<Long, String> typed = Map.of(
        ids.get(0), k0.substring(0, k0.indexOf('|')).toUpperCase(),
        ids.get(1), k1.substring(k1.indexOf('|') + 1),
        ids.get(2), "zzzz");
    // when
    for (Map.Entry<Long, String> e : typed.entrySet()) {
      MvcResult put = mockMvc.perform(put(API + "/attempts/" + attemptId + "/answers").cookie(full(OWNER_ID))
              .contentType(MediaType.APPLICATION_JSON)
              .content(objectMapper.writeValueAsString(Map.of("questionId", e.getKey(), "answerText", e.getValue()))))
          .andReturn();
      assertThat(put.getResponse().getStatus()).isEqualTo(204);
    }
    assertThat(mockMvc.perform(post(API + "/attempts/" + attemptId + "/submit").cookie(full(OWNER_ID))).andReturn()
        .getResponse().getStatus()).isEqualTo(200);
    // then
    JsonNode review = json(mockMvc.perform(get(API + "/attempts/" + attemptId + "/review").cookie(full(OWNER_ID))).andReturn());
    Map<Long, JsonNode> items = new LinkedHashMap<>();
    review.get("items").forEach(it -> items.put(it.get("questionId").asLong(), it));
    assertThat(items.get(ids.get(0)).get("isCorrect").asBoolean()).as("빠진 글자(대문자)").isTrue();
    assertThat(items.get(ids.get(1)).get("isCorrect").asBoolean()).as("낱말 전체").isTrue();
    assertThat(items.get(ids.get(2)).get("isCorrect").asBoolean()).as("틀린 글자").isFalse();
    assertThat(items.get(ids.get(2)).get("correctAnswer").asText()).isEqualTo(keys.get(ids.get(2)));
  }

  @Test
  @DisplayName("given iBT 연습 세트 01~08·어휘 퀴즈(V1134 점검·V1294 보강 뒤), when 자동 채점 문항을 조회하면 객관식 정답은 선택지 범위 안, 문장 만들기 칩은 정답 낱말과 같고, 낱말 완성은 보기 없는 서답형으로 빈칸에 정답 글자를 넣으면 정답 낱말이 된다")
  void practiceSets01to08_autoScoredAnswersAreConsistent() throws Exception {
    // given
    List<String> codes = new ArrayList<>(
        List.of("TP-PRACTICE-2026-MINI", "TP-VOCAB-EASY", "TP-VOCAB-MEDIUM", "TP-VOCAB-HARD"));
    for (int set = 2; set <= 8; set++) codes.add("TP-PRACTICE-2026-SET0" + set);
    List<String> needsBody = List.of("READ_DAILY_LIFE", "READ_PASSAGE", "LISTEN_RESPONSE",
        "LISTEN_CONVERSATION", "LISTEN_ANNOUNCEMENT", "LISTEN_TALK");
    for (String code : codes) {
      // when
      List<Map<String, Object>> rows = jdbc.queryForList(
          "SELECT q.order_no, q.task_type, q.prompt, q.body_text, q.choices_json, q.answer_key, q.explanation"
              + " FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id"
              + " WHERE e.exam_code = ? AND q.auto_score = 1 ORDER BY q.order_no", code);
      // then
      assertThat(rows).as(code).isNotEmpty();
      for (Map<String, Object> row : rows) {
        String type = (String) row.get("task_type");
        String where = code + " " + row.get("order_no");
        String prompt = ((String) row.get("prompt")).trim();
        String key = ((String) row.get("answer_key")).trim();
        assertThat(prompt).as("일반 지시문으로 끝나지 않음 " + where).doesNotEndWith("answer the question.");
        if ("COMPLETE_THE_WORDS".equals(type)) {
          assertTypedCompleteTheWords(row, where);
          continue;
        }
        List<String> choices = new ArrayList<>();
        objectMapper.readTree((String) row.get("choices_json")).forEach(c -> choices.add(c.asText()));
        if ("BUILD_SENTENCE".equals(type)) {
          List<String> chips = new ArrayList<>();
          choices.forEach(c -> chips.add(c.toLowerCase()));
          List<String> words = new ArrayList<>(List.of(key.toLowerCase().split("\\s+")));
          java.util.Collections.sort(chips);
          java.util.Collections.sort(words);
          assertThat(words).as("문장 만들기 " + where).isEqualTo(chips);
          continue;
        }
        assertThat(key).as("정답 글자 " + where).matches("[A-D]");
        assertThat(key.charAt(0) - 'A').as("정답 위치 " + where).isLessThan(choices.size());
        assertThat(choices).as("선택지 중복 없음 " + where).doesNotHaveDuplicates();
        if (needsBody.contains(type)) {
          assertThat((String) row.get("body_text")).as("지문·대본 " + where).isNotBlank();
        }
      }
    }
  }

  @Test
  @DisplayName("given 내신 1회(40문항·134점), when 정답 37개·오답 3개로 제출하면 맞힌 배점 합과 만점·문항별 배점·해설을 돌려준다")
  void naesinRound_pointsScoring() throws Exception {
    // given
    String code = "TP-NAESIN-APM2-2602-R01";
    MvcResult list = mockMvc.perform(get(API + "/exams").param("kind", "NAESIN").cookie(auth(OWNER_ID))).andReturn();
    // 같은 MySQL에서 다른 시험 흐름 테스트가 임시 시험을 게시할 수 있다.
    List<String> publishedCodes = new ArrayList<>();
    json(list).forEach(exam -> publishedCodes.add(exam.path("examCode").asText()));
    List<String> seededCodes = new ArrayList<>();
    Map.of("APM2", 16, "SGM2", 12, "APM1", 7).forEach((school, rounds) -> {
      for (int round = 1; round <= rounds; round++) {
        seededCodes.add(String.format(java.util.Locale.ROOT, "TP-NAESIN-%s-2602-R%02d", school, round));
      }
    });
    assertThat(publishedCodes).containsAll(seededCodes);
    MvcResult start = mockMvc.perform(post(API + "/attempts").cookie(auth(OWNER_ID))
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("examCode", code))))
        .andReturn();
    JsonNode view = json(start);
    long attemptId = view.get("attemptId").asLong();
    assertThat(view.get("kind").asText()).isEqualTo("NAESIN");
    assertThat(view.get("questions")).hasSize(40);
    view.get("questions").forEach(q -> {
      assertThat(q.get("prompt").asText()).startsWith("[[img:/naesin/apgujeong-m2-2026-2/r01/q");
      assertThat(q.get("koHelpJson").isNull()).as("풀이 중 해설 없음").isTrue();
    });

    // when — 앞의 3문항은 일부러 틀리게 답한다.
    List<Map<String, Object>> answers = new ArrayList<>();
    int[] lost = {0};
    jdbc.query("SELECT q.question_id, q.answer_key, q.points FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id"
            + " WHERE e.exam_code = ? ORDER BY q.order_no",
        (java.sql.ResultSet rs) -> {
          String key = rs.getString("answer_key");
          boolean miss = answers.size() < 3;
          if (miss) lost[0] += rs.getInt("points");
          answers.add(Map.of("questionId", rs.getLong("question_id"), "answerText", miss ? ("A".equals(key) ? "B" : "A") : key));
        }, code);
    MvcResult submit = mockMvc.perform(post(API + "/attempts/" + attemptId + "/submit").cookie(auth(OWNER_ID))
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("answers", answers))))
        .andReturn();

    // then
    JsonNode card = json(submit);
    assertThat(card.get("totalMax").asInt()).isEqualTo(134);
    assertThat(card.get("totalScaled").asInt()).isEqualTo(134 - lost[0]);
    assertThat(card.get("bandDisclaimer").asText()).isEqualTo("F2R 예상문제 연습 점수입니다. 실제 학교 시험 점수가 아닙니다.");
    assertThat(card.get("sections").get(0).get("correct").asInt()).isEqualTo(37);
    assertThat(card.get("sections").get(0).get("band").isNull()).isTrue();
    JsonNode review = json(mockMvc.perform(get(API + "/attempts/" + attemptId + "/review").cookie(auth(OWNER_ID))).andReturn());
    assertThat(review.get("totalScaled").asInt()).isEqualTo(134 - lost[0]);
    assertThat(review.get("items")).hasSize(40);
    review.get("items").forEach(it -> {
      assertThat(it.get("points").asInt()).isPositive();
      assertThat(it.get("explanation").asText()).startsWith("정답 ");
    });
    JsonNode hist = json(mockMvc.perform(get(API + "/attempts").cookie(auth(OWNER_ID))).andReturn());
    assertThat(hist.get(0).get("totalMax").asInt()).isEqualTo(134);
  }

  @Test
  @DisplayName("given 압구정중2 내신 16회분, when 회차별 배점을 더하면 문제지 표지 총점과 같고 종합 11~13회만 70문항이다")
  void naesinRounds_pointTotals() {
    // given / when
    List<Map<String, Object>> rows = jdbc.queryForList(
        "SELECT e.exam_code, COUNT(*) n, SUM(q.points) pts FROM tp_exams e JOIN tp_questions q ON q.exam_id = e.exam_id"
            + " WHERE e.kind = 'NAESIN' AND e.exam_code LIKE 'TP-NAESIN-APM2-%' GROUP BY e.exam_code ORDER BY e.exam_code");
    // then
    int[] expected = {134, 134, 135, 136, 135, 134, 136, 134, 135, 134, 237, 236, 237, 137, 138, 135};
    assertThat(rows).hasSize(16);
    for (int i = 0; i < 16; i++) {
      assertThat(((Number) rows.get(i).get("pts")).intValue()).as("R%02d 배점 합", i + 1).isEqualTo(expected[i]);
      assertThat(((Number) rows.get(i).get("n")).intValue()).as("R%02d 문항 수", i + 1).isEqualTo(i >= 10 && i <= 12 ? 70 : 40);
    }
  }

  @Test
  @DisplayName("given 신구중2 12회분(V1120 10회 + V1121·V1136 종합 Final 2회), when 회차별로 세면 모두 40문항·100점이고 모두 고르기 문항은 정답이 둘 이상이다")
  void singuRounds_countsPointsAndMultiKeys() {
    // given / when
    List<Map<String, Object>> rows = jdbc.queryForList(
        "SELECT e.exam_code, COUNT(*) n, SUM(q.points) pts, SUM(q.task_type = 'NAESIN_MC5_MULTI') multi,"
            + " SUM(q.task_type = 'NAESIN_MC5_MULTI' AND q.answer_key NOT LIKE '%,%') bad"
            + " FROM tp_exams e JOIN tp_questions q ON q.exam_id = e.exam_id"
            + " WHERE e.exam_code LIKE 'TP-NAESIN-SGM2-2602-R%' GROUP BY e.exam_code ORDER BY e.exam_code");
    // then
    assertThat(rows).hasSize(12);
    for (Map<String, Object> r : rows) {
      assertThat(((Number) r.get("n")).intValue()).as(r.get("exam_code") + " 문항 수").isEqualTo(40);
      assertThat(((Number) r.get("pts")).intValue()).as(r.get("exam_code") + " 배점 합").isEqualTo(100);
      assertThat(((Number) r.get("multi")).intValue()).as(r.get("exam_code") + " 모두 고르기").isPositive();
      assertThat(((Number) r.get("bad")).intValue()).as(r.get("exam_code") + " 모두 고르기 정답 형식").isZero();
    }
  }

  @Test
  @DisplayName("given 신구중2 12회(V1136), when 문항을 순서대로 읽으면 then 40문항·100점이고 모두 고르기는 7·10·21·37번이며 그림은 r12 폴더를 가리킨다")
  void singuRound12_countsPointsMultiAndImages() {
    // given
    String sql = "SELECT q.order_no, q.task_type, q.answer_key, q.points, q.prompt, q.body_text, q.explanation"
        + " FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id"
        + " WHERE e.exam_code = 'TP-NAESIN-SGM2-2602-R12' ORDER BY q.order_no";
    // when
    List<Map<String, Object>> rows = jdbc.queryForList(sql);
    // then
    assertThat(rows).hasSize(40);
    assertThat(rows.stream().mapToInt(r -> ((Number) r.get("points")).intValue()).sum()).isEqualTo(100);
    assertThat(rows.stream().filter(r -> "NAESIN_MC5_MULTI".equals(r.get("task_type")))
        .map(r -> ((Number) r.get("order_no")).intValue())).containsExactly(7, 10, 21, 37);
    for (Map<String, Object> r : rows) {
      int no = ((Number) r.get("order_no")).intValue();
      boolean multi = "NAESIN_MC5_MULTI".equals(r.get("task_type"));
      assertThat((String) r.get("answer_key")).as(no + "번 정답").matches(multi ? "[A-E],[A-E]" : "[A-E]");
      assertThat((String) r.get("prompt")).as(no + "번 문항 그림")
          .isEqualTo(String.format("[[img:/naesin/singu-m2-2026-2/r12/q%02d.webp]]", no));
      assertThat(getClass().getResource(String.format("/static/naesin/singu-m2-2026-2/r12/q%02d.webp", no)))
          .as(no + "번 그림 파일").isNotNull();
      String body = (String) r.get("body_text");
      if (body != null) {
        assertThat(body).as(no + "번 지문 그림").matches("\\[\\[img:/naesin/singu-m2-2026-2/r12/p\\d\\d-\\d\\d\\.webp\\]\\]");
        assertThat(getClass().getResource("/static" + body.substring(6, body.length() - 2))).as(no + "번 지문 파일").isNotNull();
      }
      assertThat((String) r.get("explanation")).as(no + "번 해설").startsWith("정답 ").contains("\n근거: ");
    }
    assertThat(rows.get(0).get("answer_key")).isEqualTo("C");
    assertThat(rows.get(36).get("answer_key")).isEqualTo("B,D");
  }

  @Test
  @DisplayName("given 압구정중1 2회 12번(V1128), when 해설을 읽으면 then 발문이 다른 회와 같은 「밑줄 친 곳이 ⓐ와 같은 쓰임으로 사용된 것은?」이고 정답·배점은 그대로다")
  void apgujeongM1Round2Q12_stemMatchesOtherRounds() {
    // given
    String sql = "SELECT q.explanation, q.answer_key, q.points FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id"
        + " WHERE e.exam_code = 'TP-NAESIN-APM1-2602-R02' AND q.order_no = 12";
    // when
    Map<String, Object> row = jdbc.queryForMap(sql);
    // then
    assertThat((String) row.get("explanation"))
        .startsWith("정답 ⑤ · 밑줄 친 곳이 ⓐ와 같은 쓰임으로 사용된 것은? (3점)")
        .doesNotContain("밑줄 친 부분의 쓰임이");
    assertThat(row.get("answer_key")).isEqualTo("E");
    assertThat(((Number) row.get("points")).intValue()).isEqualTo(3);
  }

  @Test
  @DisplayName("given 압구정중2 16회 40번(V1137), when 해설을 읽으면 then 교사용 총정리 글 없이 근거 줄에서 끝나고 정답·배점은 그대로다")
  void apgujeongM2Round16Q40_explanationHasNoTeacherNotes() {
    // given
    String sql = "SELECT q.explanation, q.answer_key, q.points FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id"
        + " WHERE e.exam_code = 'TP-NAESIN-APM2-2602-R16' AND q.order_no = 40";
    // when
    Map<String, Object> row = jdbc.queryForMap(sql);
    // then
    assertThat((String) row.get("explanation"))
        .startsWith("정답 ⑤ · 지칭 (3점)")
        .endsWith("근거: L8 본문 B ⑨")
        .doesNotContain("교사용")
        .hasSizeLessThan(200);
    assertThat(row.get("answer_key")).isEqualTo("E");
    assertThat(((Number) row.get("points")).intValue()).isEqualTo(3);
  }

  @Test
  @DisplayName("given 신구중2 1회, when 모두 고르기 문항을 순서를 바꿔 다 맞히고 한 문항은 일부만 고르면 그 문항만 틀리고 배점이 빠진다")
  void singuRound1_multiChoiceScoring() throws Exception {
    // given
    String code = "TP-NAESIN-SGM2-2602-R01";
    JsonNode view = json(mockMvc.perform(post(API + "/attempts").cookie(auth(OWNER_ID))
        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(Map.of("examCode", code)))).andReturn());
    long attemptId = view.get("attemptId").asLong();
    assertThat(view.get("questions")).hasSize(40);
    assertThat(view.get("questions").get(0).get("prompt").asText()).startsWith("[[img:/naesin/singu-m2-2026-2/r01/q");

    // when — 모두 고르기 문항은 정답 기호를 거꾸로 적고, 첫 모두 고르기 문항만 하나를 빼고 낸다.
    List<Map<String, Object>> answers = new ArrayList<>();
    int[] lost = {0};
    jdbc.query("SELECT q.question_id, q.task_type, q.answer_key, q.points FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id"
            + " WHERE e.exam_code = ? ORDER BY q.order_no",
        (java.sql.ResultSet rs) -> {
          String key = rs.getString("answer_key");
          String given = key;
          if ("NAESIN_MC5_MULTI".equals(rs.getString("task_type"))) {
            List<String> parts = new ArrayList<>(List.of(key.split(",")));
            java.util.Collections.reverse(parts);
            if (lost[0] == 0) { parts.remove(0); lost[0] = rs.getInt("points"); }
            given = String.join(",", parts);
          }
          answers.add(Map.of("questionId", rs.getLong("question_id"), "answerText", given));
        }, code);
    JsonNode card = json(mockMvc.perform(post(API + "/attempts/" + attemptId + "/submit").cookie(auth(OWNER_ID))
        .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(Map.of("answers", answers)))).andReturn());

    // then
    assertThat(lost[0]).isPositive();
    assertThat(card.get("totalMax").asInt()).isEqualTo(100);
    assertThat(card.get("totalScaled").asInt()).isEqualTo(100 - lost[0]);
    assertThat(card.get("sections").get(0).get("correct").asInt()).isEqualTo(39);
  }

  @Test
  @DisplayName("given 발음부호 문항(V1117), when 해설을 읽으면 강세가 아니라 발음부호 오류를 설명하고 정답 번호는 그대로다")
  void naesinIpaQuestions_explainSymbolErrors() {
    // given / when
    List<Map<String, Object>> rows = jdbc.queryForList(
        "SELECT e.exam_code, q.order_no, q.answer_key, q.explanation FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id"
            + " WHERE e.kind = 'NAESIN' AND q.explanation LIKE '정답 _ · 발음부호%' ORDER BY e.exam_code, q.order_no");
    // then
    assertThat(rows).hasSize(32);
    assertThat(rows).noneMatch(r -> r.get("explanation").toString().contains("주강세"));
    Map<String, Object> r1 = rows.get(0);
    assertThat(r1.get("answer_key")).isEqualTo("B");
    assertThat(r1.get("explanation").toString()).contains("바른 발음부호는 [prɪˈzɜːrv]", "②는 [s]로 적어 틀리다");
  }

  @Test
  @DisplayName("given TOEIC 세트 8개, when 정답 키로 제출하면 영역 495(1회분 합계 990·독해 세트와 듣기 세트 495)와 TOEIC 안내 문구, 밴드는 없다")
  void toeicSets_allCorrect() throws Exception {
    // given — kind=TOEIC 목록에 이 세트 8개가 있고(세트가 더 늘어도 된다) 문항 수는 1회분 200(듣기 100 + 읽기 100, V1135에서 Part 1 6문항 추가), 독해·듣기 세트 100
    List<String> codes = new ArrayList<>();
    json(mockMvc.perform(get(API + "/exams").param("kind", "TOEIC").cookie(full(OWNER_ID))).andReturn())
        .forEach(e -> codes.add(e.get("examCode").asText()));
    Map<String, int[]> expected = Map.of( // {문항 수, 합계 만점}
        "TP-TOEIC-FULL-01", new int[] {200, 990}, "TP-TOEIC-RC-01", new int[] {100, 495}, "TP-TOEIC-RC-02", new int[] {100, 495},
        "TP-TOEIC-RC-03", new int[] {100, 495}, "TP-TOEIC-RC-04", new int[] {100, 495}, "TP-TOEIC-RC-05", new int[] {100, 495}, "TP-TOEIC-RC-06", new int[] {100, 495},
        "TP-TOEIC-LC-01", new int[] {100, 495});
    assertThat(codes).containsAll(expected.keySet());
    for (String code : expected.keySet()) {
      JsonNode view = json(mockMvc.perform(post(API + "/attempts").cookie(full(OWNER_ID))
          .contentType(MediaType.APPLICATION_JSON)
          .content(objectMapper.writeValueAsString(Map.of("examCode", code)))).andReturn());
      assertThat(view.get("kind").asText()).isEqualTo("TOEIC");
      assertThat(view.get("questions")).as(code).hasSize(expected.get(code)[0]);
      assertThat(view.get("bandDisclaimer").asText()).isEqualTo(TestPrepService.TOEIC_DISCLAIMER);
      // when — 정답 키로 제출
      List<Map<String, Object>> answers = new ArrayList<>();
      jdbc.query("SELECT q.question_id, q.answer_key FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id"
              + " WHERE e.exam_code = ? ORDER BY q.order_no",
          (java.sql.ResultSet rs) -> {
            answers.add(Map.of("questionId", rs.getLong("question_id"), "answerText", rs.getString("answer_key")));
          }, code);
      JsonNode card = json(mockMvc.perform(post(API + "/attempts/" + view.get("attemptId").asLong() + "/submit")
          .cookie(full(OWNER_ID)).contentType(MediaType.APPLICATION_JSON)
          .content(objectMapper.writeValueAsString(Map.of("answers", answers)))).andReturn());
      // then
      assertThat(card.get("totalScaled").asInt()).as(code).isEqualTo(expected.get(code)[1]);
      assertThat(card.get("totalMax").asInt()).as(code).isEqualTo(expected.get(code)[1]);
      assertThat(card.get("overallBand").isNull()).isTrue();
      card.get("sections").forEach(sec -> {
        assertThat(sec.get("scaled").asInt()).isEqualTo(495);
        assertThat(sec.get("band").isNull()).isTrue();
      });
      // 점수표의 영역 순서는 실제 시험처럼 듣기 → 읽기
      assertThat(card.get("sections").get(0).get("section").asText()).as(code)
          .isEqualTo(code.contains("-RC-") ? "READING" : "LISTENING");
    }
  }

  @Test
  @DisplayName("given TOEIC 듣기 100문항(1회 V1347·듣기 세트 1 V1348), when 문항을 조회하면 대본 해석·어휘와 근거 문장, 오답마다 이유를 갖추고 그림 파일이 있다")
  void toeicListening_scriptHelpAndEvidence() throws Exception {
    for (String code : List.of("TP-TOEIC-FULL-01", "TP-TOEIC-LC-01")) {
      // given / when
      List<Map<String, Object>> rows = jdbc.queryForList(
          "SELECT q.order_no, q.task_type, q.body_text, q.choices_json, q.answer_key, q.explanation, q.ko_help_json FROM tp_questions q"
              + " JOIN tp_exams e ON e.exam_id = q.exam_id WHERE e.exam_code = ? AND q.section = 'LISTENING' ORDER BY q.order_no", code);
      // then
      assertThat(rows).as(code).hasSize(100);
      Map<String, Long> parts = rows.stream().collect(java.util.stream.Collectors.groupingBy(
          r -> (String) r.get("task_type"), java.util.stream.Collectors.counting()));
      assertThat(parts).as(code).isEqualTo(Map.of("TOEIC_P1", 6L, "TOEIC_P2", 25L, "TOEIC_P3", 39L, "TOEIC_P4", 30L));
      for (Map<String, Object> row : rows) {
        String where = code + " " + row.get("order_no");
        String key = (String) row.get("answer_key");
        String body = (String) row.get("body_text");
        String explanation = (String) row.get("explanation");
        JsonNode help = objectMapper.readTree((String) row.get("ko_help_json"));
        assertThat(help.get("translation").asText()).as("대본 해석 " + where).isNotBlank();
        assertThat(help.get("vocab").size()).as("어휘 " + where).isPositive();
        assertThat(explanation).as("해설 머리 " + where).matches("(?s)\\[[^\\]]+\\] 정답 \\(" + key + "\\)\\. .*");
        java.util.regex.Matcher quote = java.util.regex.Pattern.compile("“([^”]+)”").matcher(explanation);
        assertThat(quote.find()).as("근거 문장 " + where).isTrue();
        assertThat(body.split("\\Q[[show]]\\E")[0]).as("대본에 있는 근거 문장 " + where).contains(quote.group(1));
        String wrong = explanation.substring(explanation.indexOf("오답:"));
        int choices = objectMapper.readTree((String) row.get("choices_json")).size();
        assertThat(choices).as("선택지 " + where).isEqualTo("TOEIC_P2".equals(row.get("task_type")) ? 3 : 4);
        for (String letter : List.of("A", "B", "C", "D").subList(0, choices)) {
          if (!letter.equals(key)) assertThat(wrong).as("오답 이유 " + letter + " " + where).contains("(" + letter + ")");
        }
        java.util.regex.Matcher image = java.util.regex.Pattern.compile("\\[\\[img:([^\\]]+)]]").matcher(body);
        while (image.find()) {
          assertThat(new org.springframework.core.io.ClassPathResource("static" + image.group(1)).exists()).as(where + " " + image.group(1)).isTrue();
        }
      }
    }
  }

  @Test
  @DisplayName("given TOEIC 독해 세트 03·04·05·06(V1248·V1249·V1332·V1333), when 문항을 조회하면 Part 5·6·7 100문항, 해설은 꼬리표·정답 글자·오답 글자마다 이유·포인트 줄을 갖춘다")
  void toeicRc03and04_detailedExplanations() throws Exception {
    for (String code : List.of("TP-TOEIC-RC-03", "TP-TOEIC-RC-04", "TP-TOEIC-RC-05", "TP-TOEIC-RC-06")) {
      // given / when
      List<Map<String, Object>> rows = jdbc.queryForList(
          "SELECT q.order_no, q.task_type, q.choices_json, q.answer_key, q.explanation FROM tp_questions q"
              + " JOIN tp_exams e ON e.exam_id = q.exam_id WHERE e.exam_code = ? AND e.status = 'PUBLISHED' ORDER BY q.order_no",
          code);
      // then
      assertThat(rows).as(code).hasSize(100);
      assertThat(((Number) rows.get(0).get("order_no")).intValue()).isEqualTo(101);
      for (Map<String, Object> row : rows) {
        String where = code + " " + row.get("order_no");
        String key = (String) row.get("answer_key");
        String explanation = (String) row.get("explanation");
        assertThat(key).as("정답 글자 " + where).matches("[A-D]");
        assertThat(objectMapper.readTree((String) row.get("choices_json")).size()).as("선택지 " + where).isEqualTo(4);
        assertThat(explanation).as("해설 머리 " + where).matches("(?s)\\[[^\\]]+\\] 정답 \\(" + key + "\\).*");
        assertThat(explanation).as("포인트 줄 " + where).contains("오답:", "\n포인트: ").doesNotContain("충족하지 않는다");
        String wrong = explanation.substring(explanation.indexOf("오답:"));
        for (String letter : List.of("A", "B", "C", "D")) {
          if (!letter.equals(key)) assertThat(wrong).as("오답 이유 " + letter + " " + where).contains("(" + letter + ")");
        }
      }
    }
  }

  @ParameterizedTest
  @ValueSource(strings = {"TP-AP-MICRO-01", "TP-AP-MACRO-01"})
  @DisplayName("given AP 경제 세트, when 문항을 조회하면 객관식 60(보기 5개)과 서술형 3(10·5·5점)이 있고 해설은 오답 보기마다 이유를 갖춘다")
  void apEconSet_hasFormatAndExplanations(String code) throws Exception {
    // given / when
    List<Map<String, Object>> rows = jdbc.queryForList(
        "SELECT q.order_no, q.section, q.prompt, q.choices_json, q.answer_key, q.explanation FROM tp_questions q"
            + " JOIN tp_exams e ON e.exam_id = q.exam_id WHERE e.exam_code = ? AND e.status = 'PUBLISHED' ORDER BY q.order_no", code);
    // then
    assertThat(rows).hasSize(63);
    List<Integer> points = new java.util.ArrayList<>();
    for (Map<String, Object> row : rows) {
      String where = code + " " + row.get("order_no");
      String explanation = (String) row.get("explanation");
      if ("ESSAY".equals(row.get("section"))) {
        assertThat((String) row.get("prompt")).as(where).startsWith("(a)");
        points.add((int) explanation.lines().filter(l -> l.contains(" [1점] ")).count());
        continue;
      }
      String key = (String) row.get("answer_key");
      assertThat(objectMapper.readTree((String) row.get("choices_json")).size()).as(where).isEqualTo(5);
      assertThat(explanation).as(where).startsWith("정답 (" + key + ")").contains("\n근거: ", "\n풀이: ", "\n[어휘] ");
      String wrong = explanation.substring(explanation.indexOf("오답 풀이"));
      for (String letter : List.of("A", "B", "C", "D", "E")) {
        if (!letter.equals(key)) assertThat(wrong).as(where).contains("\n(" + letter + ") ");
      }
    }
    assertThat(points).containsExactly(10, 5, 5);
  }

  @ParameterizedTest
  @ValueSource(strings = {"TP-AP-CALCAB-01", "TP-AP-CALCBC-01"})
  @DisplayName("given AP 미적분 세트, when 문항을 조회하면 객관식 42(보기 4개)와 서술형 6(9점씩)이 있고 해설은 오답 보기마다 이유를 갖추며 그림 파일이 있다")
  void apCalcSet_hasFormatAndExplanations(String code) throws Exception {
    // given / when
    List<Map<String, Object>> rows = jdbc.queryForList(
        "SELECT q.order_no, q.section, q.body_text, q.choices_json, q.answer_key, q.explanation, q.ko_help_json FROM tp_questions q"
            + " JOIN tp_exams e ON e.exam_id = q.exam_id WHERE e.exam_code = ? AND e.status = 'PUBLISHED' ORDER BY q.order_no", code);
    // then
    assertThat(rows).hasSize(48);
    for (Map<String, Object> row : rows) {
      String where = code + " " + row.get("order_no");
      String explanation = (String) row.get("explanation");
      java.util.regex.Matcher image = java.util.regex.Pattern.compile("/testprep/img/[a-z0-9_]+\\.svg")
          .matcher(String.valueOf(row.get("body_text")));
      while (image.find()) assertThat(getClass().getResource("/static" + image.group())).as(where + image.group()).isNotNull();
      if ("ESSAY".equals(row.get("section"))) {
        assertThat(explanation.lines().filter(l -> l.contains(" [1점] ")).count()).as(where).isEqualTo(9);
        continue;
      }
      String key = (String) row.get("answer_key");
      assertThat(objectMapper.readTree((String) row.get("choices_json")).size()).as(where).isEqualTo(4);
      assertThat(objectMapper.readTree((String) row.get("ko_help_json")).path("solution").asText()).as(where).isNotBlank();
      String wrong = explanation.substring(explanation.indexOf("오답 풀이"));
      for (String letter : List.of("A", "B", "C", "D")) {
        if (!letter.equals(key)) assertThat(wrong).as(where).contains("\n(" + letter + ") ");
      }
    }
  }

  @Test
  @DisplayName("given V1250 해설 보강, when iBT·SAT 해설을 조회하면 어려운 낱말 [어휘] 줄이 붙고, 답만 있던 해설에는 근거·풀이가 붙는다")
  void practiceAndSatExplanations_haveVocabularyAndEvidence() {
    // given / when
    Integer withVocab = jdbc.queryForObject(
        "SELECT COUNT(*) FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id"
            + " WHERE e.kind IN ('PRACTICE', 'SAT') AND q.explanation LIKE '%[어휘] %'", Integer.class);
    String set08q23 = jdbc.queryForObject(
        "SELECT q.explanation FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id"
            + " WHERE e.exam_code = 'TP-PRACTICE-2026-SET08' AND q.order_no = 23", String.class);
    String set02q16 = jdbc.queryForObject(
        "SELECT q.explanation FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id"
            + " WHERE e.exam_code = 'TP-PRACTICE-2026-SET02' AND q.order_no = 16", String.class);
    // then
    assertThat(withVocab).isGreaterThanOrEqualTo(1270);
    assertThat(set08q23).contains("2:00 p.m.", "\n근거: ", "\n풀이: ", "\n오답 풀이\n").doesNotContain("on a Friday");
    assertThat(set02q16).contains("\n근거: ", "\n풀이: ", "\n오답 풀이\n");
  }

  @Test
  @DisplayName("given 일반 회원, when iBT·SAT·TOEIC 세트를 시작하면, then 종류마다 첫 세트만 시작되고 다른 세트는 403이다(관리자는 모두 시작)")
  void memberStartsOnlyFirstSetOfEachKind() throws Exception {
    for (String kind : List.of("PRACTICE", "VOCAB", "SAT", "TOEIC")) {
      // given
      List<String> codes = jdbc.queryForList(
          "SELECT exam_code FROM tp_exams WHERE kind = ? AND status = 'PUBLISHED' ORDER BY exam_id", String.class, kind);
      assertThat(codes).as(kind).hasSizeGreaterThan(1);
      // when & then
      for (int i = 0; i < codes.size(); i++) {
        MvcResult r = mockMvc.perform(post(API + "/attempts").cookie(auth(OTHER_ID))
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("examCode", codes.get(i))))).andReturn();
        assertThat(r.getResponse().getStatus()).as(kind + " " + codes.get(i)).isEqualTo(i == 0 || codes.get(i).endsWith("-01") ? 200 : 403);
      }
      MvcResult admin = mockMvc.perform(post(API + "/attempts").cookie(full(OTHER_ID))
          .contentType(MediaType.APPLICATION_JSON)
          .content(objectMapper.writeValueAsString(Map.of("examCode", codes.get(codes.size() - 1))))).andReturn();
      assertThat(admin.getResponse().getStatus()).as(kind + " admin").isEqualTo(200);
    }
  }

  @Test
  @DisplayName("given TOEIC 독해 세트, when Part 5·6만 골라 풀면, then 46문항·35분으로 시작하고 모두 맞혀도 추정 점수 없이 정답 수만 나온다")
  void toeicPartsOnly_noEstimate() throws Exception {
    // given & when — 100문항 75분 세트에서 Part 5·6만
    JsonNode view = json(mockMvc.perform(post(API + "/attempts").cookie(full(OWNER_ID))
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("examCode", "TP-TOEIC-RC-01",
            "taskTypes", List.of("TOEIC_P5", "TOEIC_P6"))))).andReturn());
    List<Map<String, Object>> answers = new ArrayList<>();
    for (JsonNode q : view.get("questions")) {
      long id = q.get("questionId").asLong();
      answers.add(Map.of("questionId", id, "answerText",
          jdbc.queryForObject("SELECT answer_key FROM tp_questions WHERE question_id = ?", String.class, id)));
    }
    JsonNode card = json(mockMvc.perform(post(API + "/attempts/" + view.get("attemptId").asLong() + "/submit")
        .cookie(full(OWNER_ID)).contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("answers", answers)))).andReturn());
    // then
    assertThat(view.get("questions")).hasSize(46);
    view.get("questions").forEach(q -> assertThat(q.get("taskType").asText()).isIn("TOEIC_P5", "TOEIC_P6"));
    assertThat(view.get("remainingSec").asLong()).isBetween(2090L, 2100L);
    assertThat(card.get("totalScaled").isNull()).isTrue();
    assertThat(card.get("sections").get(0).get("correct").asInt()).isEqualTo(46);
    assertThat(card.get("sections").get(0).get("scaled").isNull()).isTrue();
  }

  @Test
  @DisplayName("given TOEIC 1회분 세트(120분 194문항), when Part 7 끝부분 176~200번만 풀면, then 이중·삼중 지문 25문항이 나오고 시간은 문항당 45초(19분)다")
  void toeicPart7LastPart() throws Exception {
    // when
    JsonNode view = json(mockMvc.perform(post(API + "/attempts").cookie(full(OWNER_ID))
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("examCode", "TP-TOEIC-FULL-01",
            "taskTypes", List.of("TOEIC_P7"), "fromNo", 176, "toNo", 200)))).andReturn());
    // then
    assertThat(view.get("questions")).hasSize(25);
    view.get("questions").forEach(q -> assertThat(q.get("orderNo").asInt()).isBetween(176, 200));
    assertThat(view.get("questions").get(0).get("bodyText").asText()).startsWith("Questions 176-180");
    assertThat(view.get("remainingSec").asLong()).isBetween(1130L, 1140L);
  }

  @Test
  @DisplayName("given TOEIC 독해 세트, when Part 5의 품사 유형만 고르면 그 유형 5문항만 나오고, TOEIC이 아닌 세트에 파트를 고르면 400이다")
  void toeicFocusTag_andOnlyForToeic() throws Exception {
    // given & when
    JsonNode view = json(mockMvc.perform(post(API + "/attempts").cookie(full(OWNER_ID))
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("examCode", "TP-TOEIC-RC-01",
            "taskTypes", List.of("TOEIC_P5"), "focusTag", "문법-품사")))).andReturn());
    MvcResult sat = mockMvc.perform(post(API + "/attempts").cookie(full(OWNER_ID))
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("examCode", SAT_EXAM, "taskTypes", List.of("TOEIC_P5"))))).andReturn();
    // then
    assertThat(view.get("questions")).hasSize(5);
    view.get("questions").forEach(q -> assertThat(q.get("taskType").asText()).isEqualTo("TOEIC_P5"));
    assertThat(sat.getResponse().getStatus()).isEqualTo(400);
  }

  @Test
  @DisplayName("given TOEIC 1회분(V1131 + V1135 + V1140), when 문항을 읽으면 1~200번 200문항이고 Part 1 6문항은 TOEIC_P1·사진(webp) 줄, 그래픽 묶음 세 문항은 같은 body_text다")
  void toeicFull01_part1AndGraphicSets() {
    // given
    String code = "TP-TOEIC-FULL-01";
    // when
    List<Map<String, Object>> rows = jdbc.queryForList(
        "SELECT q.order_no, q.section, q.task_type, q.audio_mode, q.prompt, q.body_text, q.choices_json, q.explanation FROM tp_questions q"
            + " JOIN tp_exams e ON e.exam_id = q.exam_id WHERE e.exam_code = ? ORDER BY q.order_no", code);
    Map<Integer, Map<String, Object>> byNo = new java.util.HashMap<>();
    rows.forEach(r -> byNo.put(((Number) r.get("order_no")).intValue(), r));
    // then — 번호는 실제 시험처럼 1~200 연속, 듣기 100 + 읽기 100
    assertThat(rows).hasSize(200);
    assertThat(byNo.keySet()).containsExactlyInAnyOrderElementsOf(java.util.stream.IntStream.rangeClosed(1, 200).boxed().toList());
    assertThat(rows.stream().filter(r -> "LISTENING".equals(r.get("section"))).count()).isEqualTo(100);
    // Part 1: 1~6번, TOEIC_P1, 글 없는 선택지 4개, 보기 네 줄 + [[show]] + 그림 한 줄
    for (int no = 1; no <= 6; no++) {
      Map<String, Object> q = byNo.get(no);
      assertThat(q.get("task_type")).as("No. " + no).isEqualTo("TOEIC_P1");
      assertThat(q.get("audio_mode")).isEqualTo("TTS");
      assertThat(q.get("choices_json")).isEqualTo("[\"\", \"\", \"\", \"\"]");
      String[] lines = ((String) q.get("body_text")).split("\n");
      assertThat(lines).hasSize(6);
      assertThat(lines[0]).startsWith("A. ");
      assertThat(lines[3]).startsWith("D. ");
      assertThat(lines[4]).isEqualTo("[[show]]");
      // V1140: Part 1은 선 그림(svg)이 아니라 사진(webp), 해설도 '사진'이라고 쓴다
      assertThat(lines[5]).isEqualTo(String.format("[[img:/testprep/img/toeic_full01_p1_%02d.webp]]", no));
      assertThat((String) q.get("explanation")).doesNotContain("그림");
    }
    assertThat(rows.stream().filter(r -> "TOEIC_P1".equals(r.get("task_type"))).count()).isEqualTo(6);
    // 그림 줄은 모두 /testprep/img/ 아래의 실제 파일을 가리킨다
    List<String> images = new ArrayList<>();
    rows.forEach(r -> {
      for (String line : String.valueOf(r.get("body_text")).split("\n")) {
        if (line.contains("[[img:")) images.add(line);
      }
    });
    assertThat(images).hasSize(6 + 3); // Part 1 6장 + 95~97번 평면도(세 문항에 같은 줄)
    images.forEach(line -> {
      assertThat(line).matches("\\[\\[img:/testprep/img/[A-Za-z0-9_\\-./]+\\.(svg|webp)\\]\\]");
      String path = line.substring("[[img:".length(), line.length() - 2);
      assertThat(getClass().getResource("/static" + path)).as(path).isNotNull();
    });
    // 그래픽 묶음 5개: 세 문항의 body_text가 글자까지 같고 [[show]] 뒤에 시각자료, 그래픽 문항은 묶음마다 하나
    for (int first : new int[] {62, 65, 68, 95, 98}) {
      String body = (String) byNo.get(first).get("body_text");
      assertThat(body).as("No. " + first).contains("\n[[show]]\n");
      assertThat(byNo.get(first + 1).get("body_text")).isEqualTo(body);
      assertThat(byNo.get(first + 2).get("body_text")).isEqualTo(body);
      long graphic = java.util.stream.IntStream.range(first, first + 3)
          .filter(no -> ((String) byNo.get(no).get("prompt")).startsWith("Look at the graphic. ")).count();
      assertThat(graphic).as("No. " + first).isEqualTo(1);
    }
  }

  @Test
  @DisplayName("given SAT 연습 세트 01(V1129 + V1135), when 그림 문항 4개를 읽으면 그림 줄이 /testprep/img/ 아래의 실제 파일을 가리킨다")
  void satPractice01_figureQuestions() {
    // given
    String code = "TP-SAT-PRAC-01";
    // when
    List<Map<String, Object>> rows = jdbc.queryForList(
        "SELECT q.order_no, q.prompt, q.body_text FROM tp_questions q JOIN tp_exams e ON e.exam_id = q.exam_id"
            + " WHERE e.exam_code = ? AND (q.prompt LIKE '%[[img:%' OR q.body_text LIKE '%[[img:%') ORDER BY q.order_no", code);
    // then
    assertThat(rows.stream().map(r -> ((Number) r.get("order_no")).intValue()).toList()).containsExactly(12, 29, 33, 39);
    rows.forEach(r -> {
      String text = r.get("prompt") + "\n" + r.get("body_text");
      String line = java.util.Arrays.stream(text.split("\n")).filter(l -> l.contains("[[img:")).findFirst().orElseThrow();
      assertThat(line).isEqualTo("[[img:/testprep/img/sat_prac01_q" + r.get("order_no") + ".svg]]");
      assertThat(getClass().getResource("/static/testprep/img/sat_prac01_q" + r.get("order_no") + ".svg")).isNotNull();
    });
  }

  @Test
  @DisplayName("given TOEIC 오답, when 오답만 다시 풀어 모두 맞혀도 추정 점수는 비고 정답 수만 나오며, 오답 목록에는 실제 문항 번호가 있다")
  void toeicRetry_noEstimate() throws Exception {
    // given — 독해 세트를 답 없이 제출해 100문항이 모두 오답
    JsonNode view = json(mockMvc.perform(post(API + "/attempts").cookie(full(OWNER_ID))
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("examCode", "TP-TOEIC-RC-01")))).andReturn());
    mockMvc.perform(post(API + "/attempts/" + view.get("attemptId").asLong() + "/submit").cookie(full(OWNER_ID))
        .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn();
    JsonNode lv = json(mockMvc.perform(get(API + "/learning").cookie(full(OWNER_ID))).andReturn());
    lv.get("wrongItems").forEach(w -> assertThat(w.get("orderNo").asInt()).isBetween(101, 200));
    List<Long> ids = new ArrayList<>();
    for (int i = 0; i < 3; i++) ids.add(view.get("questions").get(i).get("questionId").asLong());
    // when — 틀린 3문항만 다시 풀어 모두 맞힌다
    JsonNode retry = json(mockMvc.perform(post(API + "/attempts").cookie(full(OWNER_ID))
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("examCode", "TP-TOEIC-RC-01", "questionIds", ids)))).andReturn());
    List<Map<String, Object>> answers = new ArrayList<>();
    for (Long id : ids) {
      answers.add(Map.of("questionId", id, "answerText",
          jdbc.queryForObject("SELECT answer_key FROM tp_questions WHERE question_id = ?", String.class, id)));
    }
    JsonNode card = json(mockMvc.perform(post(API + "/attempts/" + retry.get("attemptId").asLong() + "/submit")
        .cookie(full(OWNER_ID)).contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("answers", answers)))).andReturn());
    // then — 3문항으로 495점을 내지 않는다
    assertThat(retry.get("questions")).hasSize(3);
    assertThat(card.get("totalScaled").isNull()).isTrue();
    assertThat(card.get("sections")).hasSize(1);
    assertThat(card.get("sections").get(0).get("scaled").isNull()).isTrue();
    assertThat(card.get("sections").get(0).get("correct").asInt()).isEqualTo(3);
  }

  @Test
  @DisplayName("given TOEIC 독해 세트, when 답 없이 제출하면 읽기 5점(최저)이고 문항마다 한국어 해설이 있다")
  void toeicReading_blankSubmit() throws Exception {
    // given
    long attemptId = json(mockMvc.perform(post(API + "/attempts").cookie(full(OTHER_ID))
        .contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("examCode", "TP-TOEIC-RC-01")))).andReturn()).get("attemptId").asLong();
    // when
    JsonNode card = json(mockMvc.perform(post(API + "/attempts/" + attemptId + "/submit").cookie(full(OTHER_ID))
        .contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn());
    JsonNode rv = json(mockMvc.perform(get(API + "/attempts/" + attemptId + "/review").cookie(full(OTHER_ID))).andReturn());
    // then
    assertThat(card.get("totalScaled").asInt()).isEqualTo(5);
    assertThat(card.get("sections")).hasSize(1);
    assertThat(card.get("sections").get(0).get("section").asText()).isEqualTo("READING");
    assertThat(rv.get("items")).hasSize(100);
    assertThat(rv.get("items").get(0).get("orderNo").asInt()).isEqualTo(101);
    rv.get("items").forEach(it -> {
      assertThat(it.get("taskType").asText()).startsWith("TOEIC_P");
      assertThat(it.get("explanation").asText()).contains("정답");
    });
  }

  private int startStatus(Cookie cookie, String code) throws Exception {
    return mockMvc.perform(post(API + "/attempts").cookie(cookie).contentType(MediaType.APPLICATION_JSON)
        .content(objectMapper.writeValueAsString(Map.of("examCode", code)))).andReturn().getResponse().getStatus();
  }

  @Test
  @DisplayName("given 내신 회차, when 일반 회원·재원생·관리자가 시작하면 일반 회원은 1회만, 재원생·관리자는 전 회차를 풀 수 있다")
  void naesinAccess_generalOnlyRound1_studentsAndAdminAll() throws Exception {
    // given — 일반 회원(학생부에 없음), 학생부 재원생과 이름이 같은 회원, 관리자
    Cookie general = auth(OWNER_ID);
    String login = "naesin-roster-" + System.nanoTime();
    jdbc.update("INSERT INTO users (login_id, password, name, nickname, role) VALUES (?, 'pw', '재원생내신테스트', '재원생', 'STUDENT')", login);
    long rosterUserId = jdbc.queryForObject("SELECT user_id FROM users WHERE login_id = ?", Long.class, login);
    jdbc.update("INSERT INTO easy_students (name, school, grade, status) VALUES ('재원생내신테스트', '압구정중', 2, 'ENROLLED')");
    Cookie roster = new Cookie("ACCESS_TOKEN", tokenProvider.issue(rosterUserId, login, "STUDENT"));
    Cookie admin = new Cookie("ACCESS_TOKEN", tokenProvider.issue(900909L, "tp_admin", "ADMIN"));

    // when / then
    assertThat(startStatus(general, "TP-NAESIN-APM2-2602-R01")).isEqualTo(200);
    assertThat(startStatus(general, "TP-NAESIN-APM2-2602-R02")).isEqualTo(403);
    assertThat(startStatus(roster, "TP-NAESIN-APM2-2602-R02")).isEqualTo(200);
    assertThat(startStatus(admin, "TP-NAESIN-APM2-2602-R16")).isEqualTo(200);
    assertThat(json(mockMvc.perform(get("/api/naesintest/access").cookie(general)).andReturn()).get("full").asBoolean()).isFalse();
    assertThat(json(mockMvc.perform(get("/api/naesintest/access").cookie(roster)).andReturn()).get("full").asBoolean()).isTrue();
    assertThat(mockMvc.perform(get("/naesin/apgujeong-m2-2026-2/r02/q01.webp").cookie(general)).andReturn().getResponse().getStatus()).isEqualTo(403);
    assertThat(mockMvc.perform(get("/naesin/apgujeong-m2-2026-2/r01/q01.webp").cookie(general)).andReturn().getResponse().getStatus()).isEqualTo(200);
    assertThat(mockMvc.perform(get("/naesin/apgujeong-m2-2026-2/r02/q01.webp").cookie(roster)).andReturn().getResponse().getStatus()).isEqualTo(200);
  }

  @Test
  @DisplayName("given 원장이 지정한 응시 기록 열람 강사(전 회차 권한 없음), when 내신 그림을 받으면 then 그 학원 응시 기록에 있는 회차 그림만 200이고 다른 회차·지정 해제 뒤는 403이다")
  void naesinImage_designatedViewer_onlyExamsInAcademyResults() throws Exception {
    // given — 가명 학원, 그 학원 응시 기록에 압구정중2 2회가 있고, 강사가 열람자로 지정됨
    String login = "exam-viewer-" + System.nanoTime();
    jdbc.update("INSERT INTO users (login_id, password, name, nickname, role) VALUES (?, 'pw', '가명강사', '가명강사', 'TUTOR')", login);
    long tutorId = jdbc.queryForObject("SELECT user_id FROM users WHERE login_id = ?", Long.class, login);
    jdbc.update("INSERT INTO easy_businesses (code, name, active, sort_order) VALUES (?, '가명 열람학원', TRUE, 99)", "E2E-VIEW-" + System.nanoTime() % 100000);
    long businessId = jdbc.queryForObject("SELECT MAX(business_id) FROM easy_businesses WHERE name = '가명 열람학원'", Long.class);
    long examId = jdbc.queryForObject("SELECT exam_id FROM tp_exams WHERE exam_code = 'TP-NAESIN-APM2-2602-R02'", Long.class);
    jdbc.update("INSERT INTO tp_attempts (user_id, exam_id, status, started_at, deadline_at) VALUES (-990001, ?, 'SUBMITTED', NOW(), NOW())", examId);
    long attemptId = jdbc.queryForObject("SELECT MAX(attempt_id) FROM tp_attempts WHERE user_id = -990001", Long.class);
    jdbc.update("INSERT INTO easy_students (name, school, grade, status) VALUES ('가명 열람학생', '가명중', 2, 'ENROLLED')");
    long studentId = jdbc.queryForObject("SELECT MAX(student_id) FROM easy_students WHERE name = '가명 열람학생'", Long.class);
    jdbc.update("INSERT INTO student_exam_results (business_id, student_id, attempt_id, exam_code, exam_title, attempt_no, started_at, submitted_at,"
        + " duration_sec, total_count, correct_count, created_at) VALUES (?, ?, ?, 'TP-NAESIN-APM2-2602-R02', '가명 시험', 1, NOW(), NOW(), 60, 40, 30, NOW())",
        businessId, studentId, attemptId);
    jdbc.update("INSERT INTO student_exam_viewers (business_id, user_id, granted_at) VALUES (?, ?, NOW())", businessId, tutorId);
    Cookie tutor = new Cookie("ACCESS_TOKEN", tokenProvider.issue(tutorId, login, "TUTOR"));

    // when / then — 그 학원 기록의 2회 그림만 열린다
    assertThat(mockMvc.perform(get("/naesin/apgujeong-m2-2026-2/r02/q01.webp").cookie(tutor)).andReturn().getResponse().getStatus()).isEqualTo(200);
    assertThat(mockMvc.perform(get("/naesin/apgujeong-m2-2026-2/r03/q01.webp").cookie(tutor)).andReturn().getResponse().getStatus()).isEqualTo(403);
    jdbc.update("UPDATE student_exam_viewers SET revoked_at = NOW() WHERE business_id = ? AND user_id = ?", businessId, tutorId);
    assertThat(mockMvc.perform(get("/naesin/apgujeong-m2-2026-2/r02/q01.webp").cookie(tutor)).andReturn().getResponse().getStatus()).isEqualTo(403);
  }
}
