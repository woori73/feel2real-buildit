package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighVocabularyBank;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class PreHighVocabularyControllerTest {
  private static final String ORIGIN = "https://feel2real.co.kr";
  private final ObjectMapper json = new ObjectMapper();

  @AfterEach
  void clearAuthentication() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void studentCanFinishGradeTwoWithoutChangingGradeOneAttempt() throws Exception {
    // given
    var bank = new PreHighVocabularyBank(json);
    var mvc = MockMvcBuilders.standaloneSetup(new PreHighVocabularyController(bank, List.of(ORIGIN)))
        .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
    var student = new AuthenticatedPrincipal(1L, "vocabulary-student", "STUDENT");
    SecurityContextHolder.getContext().setAuthentication(
        UsernamePasswordAuthenticationToken.authenticated(student, "", List.of()));
    var session = new MockHttpSession();
    mvc.perform(get("/naesintest/pre-high/part7/40")).andExpect(status().isOk())
        .andExpect(model().attribute("examTitle", "고2 어휘 모의고사"))
        .andExpect(model().attribute("examApi", "/api/naesintest/pre-high/part7/40"));
    mvc.perform(get("/naesintest/pre-high/part7/41")).andExpect(status().isNotFound());

    // when
    var other = postAction(mvc, session, 4, Map.of("action", "start", "number", 0, "choice", 0));
    var state = postAction(mvc, session, 7, Map.of("action", "start", "number", 0, "choice", 0));
    String attempt = state.get("id").asText();
    assertThat(attempt).isNotEqualTo(other.get("id").asText());
    var questions = bank.get(7, 1);
    for (int i = 0; i < 50; i++) {
      assertThat(state.at("/item/number").asInt()).isEqualTo(i + 1);
      assertThat(state.at("/item/choices").size()).isEqualTo(5);
      assertThat(state.at("/item/seconds").asInt()).isEqualTo(i < 30 ? 7 : 13);
      assertThat(state.at("/item/answer").isMissingNode()).isTrue();
      state = postAction(mvc, session, 7, Map.of("action", "answer", "attempt", attempt,
          "number", i + 1, "choice", questions.get(i).answer()));
    }

    // then
    assertThat(state.at("/score").asInt()).isEqualTo(100);
    assertThat(state.at("/results").size()).isEqualTo(50);
    assertThat(state.at("/results/30/question/translation").asText()).isNotBlank();
    assertThat(state.at("/results/30/completed").asText()).isEqualTo(questions.get(30).completed());
    assertThat(postAction(mvc, session, 4, Map.of("action", "start", "number", 0, "choice", 0)).get("id")).isEqualTo(other.get("id"));
  }

  @Test
  @org.junit.jupiter.api.DisplayName("given 제한 시간으로 푸는 4부 응시 when 「타이머 없이 풀기」로 시작하면 then 새 응시가 타이머 없이 열리고 다시 시작해도 그 응시를 잇는다")
  void untimedStartOpensANewAttemptWithoutTimer() throws Exception {
    // given
    var mvc = MockMvcBuilders.standaloneSetup(new PreHighVocabularyController(new PreHighVocabularyBank(json), List.of(ORIGIN)))
        .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
    SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
        new AuthenticatedPrincipal(2L, "untimed-student", "STUDENT"), "", List.of()));
    var session = new MockHttpSession();
    var timed = postAction(mvc, session, 4, Map.of("action", "start", "number", 0, "choice", 0));
    // when
    var untimed = postAction(mvc, session, 4, Map.of("action", "start", "number", 0, "choice", 0, "untimed", true));
    var resumed = postAction(mvc, session, 4, Map.of("action", "start", "number", 0, "choice", 0, "untimed", true));
    // then
    assertThat(timed.get("untimed").asBoolean()).isFalse();
    assertThat(timed.get("remainingMillis").asLong()).isPositive();
    assertThat(untimed.get("id")).isNotEqualTo(timed.get("id"));
    assertThat(untimed.get("untimed").asBoolean()).isTrue();
    assertThat(untimed.get("remainingMillis").asLong()).isZero();
    assertThat(resumed.get("id")).isEqualTo(untimed.get("id"));
  }

  private JsonNode postAction(MockMvc mvc, MockHttpSession session, int part, Map<String, Object> body)
      throws Exception {
    var result = mvc.perform(post("/api/naesintest/pre-high/part" + part + "/1")
        .session(session).header("Origin", ORIGIN).contentType("application/json")
        .content(json.writeValueAsBytes(body))).andExpect(status().isOk()).andReturn();
    return json.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
  }

  @Test
  @org.junit.jupiter.api.DisplayName("given 채점이 끝난 어휘 결과 when 해설 사전을 붙이면 then 문항마다 [오답 분석]이 든 해설, 사전이 없으면 그대로")
  void withGloss_addsWrongChoiceExplanations() throws Exception {
    // given
    var bank = new PreHighVocabularyBank(json);
    var questions = bank.get(4, 1);
    var attempt = new f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighVocabularyAttempt(
        questions, java.time.Instant.EPOCH);
    var now = java.time.Instant.EPOCH;
    for (int n = 1; n <= questions.size(); n++) attempt.answer(n, 1, now);
    var state = attempt.state(now);
    var controller = new PreHighVocabularyController(bank, List.of(ORIGIN));
    // when
    var bare = controller.withGloss(state);
    controller.setGlossSource(new f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighWordGlossSource(
        bank, null, null));
    var glossed = controller.withGloss(state);
    // then
    assertThat(bare).isSameAs(state);
    assertThat(glossed.results()).hasSize(questions.size());
    assertThat(glossed.results().get(0).explanation()).startsWith(questions.get(0).term() + " = ").contains("[오답 분석]");
    assertThat(glossed.results().get(30).explanation()).startsWith(questions.get(30).completed()).contains("[오답 분석]");
  }
}
