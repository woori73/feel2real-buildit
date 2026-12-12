package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighAttemptRecorder;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighEnglishStore;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighGrammarBank;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighPart2Store;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighPart6Store;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighSheet;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighVocabularyBank;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** 예비고1 응시 API → 응시 기록 알림: 채점 결과가 나올 때만, 답안지에 고른 답·정답이 실린다(기록 자체는 PreHighExamRecordService). */
class PreHighRecorderHookTest {

  private static final String ORIGIN = "https://feel2real.co.kr";
  private static final ObjectMapper JSON = new ObjectMapper();
  @TempDir Path temporary;
  private final List<PreHighSheet> sheets = new ArrayList<>();
  private final List<AuthenticatedPrincipal> who = new ArrayList<>();
  private final PreHighAttemptRecorder recorder = (p, sheet) -> { who.add(p); sheets.add(sheet); };
  private final MockHttpSession session = new MockHttpSession();
  private MockMvc mvc;
  private PreHighPart6Store part6;
  private PreHighGrammarBank grammar;
  private PreHighVocabularyBank vocabulary;

  @BeforeEach
  void setUp() throws Exception {
    part6 = new PreHighPart6Store(JSON);
    grammar = new PreHighGrammarBank(JSON);
    vocabulary = new PreHighVocabularyBank(JSON);
    var english = new PreHighEnglishController(new PreHighEnglishStore(JSON, temporary.toString()), new PreHighPart2Store(JSON),
        part6, grammar, List.of(ORIGIN), recorder);
    var words = new PreHighVocabularyController(vocabulary, List.of(ORIGIN), recorder);
    mvc = MockMvcBuilders.standaloneSetup(english, words)
        .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver()).build();
    SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
        new AuthenticatedPrincipal(11L, "pseudo-student", "STUDENT"), "", List.of()));
  }

  @AfterEach
  void clear() {
    SecurityContextHolder.clearContext();
  }

  private JsonNode act(String api, Map<String, Object> body) throws Exception {
    var result = mvc.perform(post(api).session(session).header("Origin", ORIGIN).contentType("application/json")
        .content(JSON.writeValueAsBytes(body))).andExpect(status().isOk()).andReturn();
    return JSON.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
  }

  @Test
  @DisplayName("given 6부 1회 when 독해 1번만 틀리게 고르고 어휘까지 끝내면 then 끝난 순간 답안지 한 장(독해 28 + 어휘 50)이 알려진다")
  void part6_finish_notifiesOnceFinished() throws Exception {
    // given
    String api = "/api/naesintest/pre-high/part6/1";
    var round = part6.get(1);
    String id = act(api, Map.of("action", "start", "number", 0, "choice", 0)).get("id").asText();
    int key = round.reading().get(0).answer();
    act(api, Map.of("action", "read-answer", "attempt", id, "number", 1, "choice", key % 5 + 1));
    act(api, Map.of("action", "reading-done", "attempt", id, "number", 0, "choice", 0));
    act(api, Map.of("action", "words-start", "attempt", id, "number", 0, "choice", 0));
    assertThat(sheets).isEmpty();
    // when
    JsonNode last = null;
    for (int n = 1; n <= round.words().size(); n++) {
      last = act(api, Map.of("action", "word-answer", "attempt", id, "number", n, "choice", round.words().get(n - 1).answer()));
    }
    // then
    assertThat(last.get("phase").asText()).isEqualTo("REVIEW");
    assertThat(sheets).hasSize(1);
    PreHighSheet sheet = sheets.get(0);
    assertThat(sheet.part()).isEqualTo(6);
    assertThat(sheet.round()).isEqualTo("1");
    assertThat(sheet.attemptId().toString()).isEqualTo(id);
    assertThat(sheet.answers()).hasSize(78);
    assertThat(sheet.answers().get(0).chosen()).isEqualTo(key % 5 + 1);
    assertThat(sheet.answers().get(1).chosen()).isZero();
    assertThat(who.get(0).userId()).isEqualTo(11L);
    // 결과를 다시 열어도(새로 고침) 같은 응시로 알린다 — 기록은 응시 번호로 한 줄만 남는다
    act(api, Map.of("action", "start", "number", 0, "choice", 0));
    assertThat(sheets).hasSize(2);
    assertThat(sheets.get(1).attemptId()).isEqualTo(sheet.attemptId());
  }

  @Test
  @DisplayName("given 3부 어법 1-1 when 20문항을 모두 답하면 then 마지막 답에서 3부·시험 이름 답안지가 알려진다")
  void grammar_finish_notifies() throws Exception {
    // given
    String api = "/api/naesintest/pre-high/grammar/1-1";
    JsonNode state = act(api, Map.of("action", "start"));
    String id = state.get("id").asText();
    // when
    for (int n = 1; n <= 20; n++) {
      assertThat(sheets).isEmpty();
      state = act(api, Map.of("action", "answer", "attempt", id, "number", n, "choice", 1));
    }
    // then
    assertThat(sheets).singleElement().satisfies(s -> {
      assertThat(s.part()).isEqualTo(3);
      assertThat(s.round()).isEqualTo("1-1");
      assertThat(s.answers()).hasSize(20);
      assertThat(s.answers().get(0).answer()).isEqualTo(grammar.get("1-1").questions().get(0).answer());
    });
  }

  @Test
  @DisplayName("given 7부 어휘 1회 when 50문항을 끝내면 then 7부 어휘 답안지가 알려진다")
  void vocabulary_finish_notifies() throws Exception {
    // given
    String api = "/api/naesintest/pre-high/part7/1";
    String id = act(api, Map.of("action", "start", "number", 0, "choice", 0)).get("id").asText();
    var questions = vocabulary.get(7, 1);
    // when
    for (int n = 1; n <= questions.size(); n++) {
      act(api, Map.of("action", "answer", "attempt", id, "number", n, "choice", questions.get(n - 1).answer()));
    }
    // then
    assertThat(sheets).singleElement().satisfies(s -> {
      assertThat(s.part()).isEqualTo(7);
      assertThat(s.answers()).hasSize(50).allMatch(PreHighSheet.Answer::correct);
    });
  }
}
