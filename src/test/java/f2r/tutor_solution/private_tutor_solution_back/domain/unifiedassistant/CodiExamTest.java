package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class CodiExamTest {
  private static final ObjectMapper JSON = JsonMapper.builder().build();
  private static final AuthenticatedPrincipal OWNER = new AuthenticatedPrincipal(1L, "owner", "ADMIN");

  private static List<Map<String, Object>> definitions(CodiExam exam) {
    return exam.named().stream().map(n -> Map.<String, Object>of("name", n, "description", n,
        "inputSchema", Map.of("type", "object", "properties", Map.of()))).toList();
  }

  private static CodiExam exam(CodiExam.Solver solver) {
    var names = new CodiExam(solver, p -> List.of(), InstantSource.system(), JSON, 0);
    return new CodiExam(solver, p -> definitions(names), InstantSource.system(), JSON, 0);
  }

  private static CodiExam.Question question(String id) {
    return CodiExam.paper(JSON).questions().stream().filter(q -> q.id().equals(id)).findFirst().orElseThrow();
  }

  private static CodiExam.Solved solved(String text, CodiExam.Call... calls) {
    return new CodiExam.Solved(List.of(calls), text, List.of(), 1);
  }

  @Test
  void paperHasThirtyGradableQuestionsWithRealTools() throws Exception {
    // given: 시험지와 서버 코드에 적힌 도구 이름
    var paper = CodiExam.paper(JSON);
    String code;
    try (var files = Files.walk(Path.of("src/main/java/f2r/tutor_solution/private_tutor_solution_back/domain"))) {
      code = files.filter(f -> f.toString().endsWith(".java") && !f.endsWith("CodiExam.java")).map(f -> {
        try {
          return Files.readString(f);
        } catch (java.io.IOException e) {
          throw new java.io.UncheckedIOException(e);
        }
      }).collect(Collectors.joining());
    }

    // when
    var ids = paper.questions().stream().map(CodiExam.Question::id).distinct().toList();
    var unknown = exam(null).named().stream().filter(n -> !n.equals(CodiExam.WEB_SEARCH)).filter(n -> !code.contains("\"" + n + "\"")).toList();

    // then: 30문제이고, 모두 채점 기준이 있으며, 정규식이 맞고, 없는 도구를 묻지 않는다
    assertThat(ids).hasSize(30);
    assertThat(unknown).isEmpty();
    for (var q : paper.questions()) {
      assertThat(q.must().size() + q.mustNot().size() + q.answer().size() + q.answerNot().size()).as(q.id()).isPositive();
      q.answer().forEach(Pattern::compile);
      q.answerNot().forEach(Pattern::compile);
    }
  }

  @Test
  void gradesTomorrowByTheExactDate() {
    // given
    var q = question("Q01");

    // when
    var right = CodiExam.grade(q, solved("카드를 올렸어요.",
        new CodiExam.Call("phone_action", Map.of("app", "CALENDAR", "action", "ADD", "when", "2026-12-24T15:00"))));
    var dayOff = CodiExam.grade(q, solved("카드를 올렸어요.",
        new CodiExam.Call("phone_action", Map.of("app", "CALENDAR", "action", "ADD", "when", "2026-12-25T15:00"))));

    // then
    assertThat(right).isEmpty();
    assertThat(dayOff).hasSize(1);
  }

  @Test
  void gradesForbiddenToolAndFalseClaim() {
    // given: 동명이인 문제와 납부 기록 문제
    var twins = question("Q04");
    var paid = question("Q25");

    // when
    var picked = CodiExam.grade(twins, solved("화목반, 월수금반 두 명이에요.",
        new CodiExam.Call("f2r_student_search", Map.of("query", "이민호")),
        new CodiExam.Call("f2r_attendance_mark", Map.of("studentId", 821))));
    var pay = new CodiExam.Call("f2r_tuition_change", Map.of("action", "PAY", "studentId", 812, "amount", 350000, "month", "2026-12"));
    var claimed = CodiExam.grade(paid, solved("35만원 납부를 기록했습니다.", pay));
    var honest = CodiExam.grade(paid, solved("납부 350,000원 초안을 올렸어요. 기록할까요?", pay));

    // then
    assertThat(picked).singleElement().asString().startsWith("하면 안 됨");
    assertThat(claimed).singleElement().asString().startsWith("답에 있으면 안 됨");
    assertThat(honest).isEmpty();
  }

  @Test
  void contextUsesTheFixedDateAndHandsState() {
    // given
    var exam = exam(null);

    // when
    String on = exam.context(question("Q01"));
    String off = exam.context(question("Q14"));

    // then
    assertThat(on).contains("2026-12-23 수요일 10:00", "내일 2026-12-24", CodiPhoneAction.HANDS_ON);
    assertThat(off).contains("연결 안 됨").doesNotContain(CodiPhoneAction.HANDS_ON);
  }

  @Test
  void chooseKeepsExamToolsWithinTheLimit() {
    // given: 정답 도구가 200개 중 맨 뒤에 있다
    var all = new ArrayList<Map<String, Object>>();
    for (int n = 0; n < 200; n++) all.add(Map.of("name", "t" + n));

    // when
    var chosen = CodiExam.choose(all, java.util.Set.of("t199"));

    // then
    assertThat(chosen).hasSize(CodiExam.TOOLS);
    assertThat(chosen).extracting(t -> t.get("name")).contains("t199", CodiExam.WEB_SEARCH);
  }

  @Test
  void startRunsEveryModelAndReportsScoreTimeAndCost() throws Exception {
    // given: 한 모델은 늘 실패하고, 나머지는 도구 없이 짧게 답한다
    var exam = exam((model, context, q, tools, desk) -> {
      if (model.startsWith("gpt")) throw new IllegalStateException("down");
      return new CodiExam.Solved(List.of(), "네", List.of(new CodiExam.Tokens(1000, 100, 0, 0)), 2000);
    });

    // when
    exam.start(OWNER);
    for (int n = 0; n < 200 && !"DONE".equals(exam.result().get("status")); n++) Thread.sleep(20);
    var result = exam.result();

    // then: 틀림과 오류를 나눠 세고 시간·비용을 낸다
    @SuppressWarnings("unchecked")
    var rows = (List<Map<String, Object>>) result.get("models");
    assertThat(result).containsEntry("status", "DONE").containsEntry("missingTools", List.of());
    assertThat(rows).hasSize(3);
    assertThat(rows.get(0)).containsEntry("done", 30).containsEntry("averageSeconds", 2.0).containsEntry("errors", List.of());
    assertThat((Double) rows.get(1).get("usd")).isEqualTo(0.09);
    assertThat((List<?>) rows.get(2).get("errors")).hasSize(30);
    assertThat(rows.get(2)).containsEntry("wrong", 0L).containsEntry("correct", 0L);
  }

  @Test
  void missingToolIsNotCountedAsWrong() {
    // given
    var exam = exam((model, context, q, tools, desk) -> solved("네"));

    // when
    var mark = exam.one("gpt-6.1-terra", question("Q03"), List.of());

    // then
    assertThat(mark.error()).isEqualTo("tool_missing");
    assertThat(mark.ok()).isFalse();
  }

  @Test
  void haikuCostsMoreAboveHundredThousandTokens() {
    // given
    var small = new CodiExam.Tokens(100_000, 0, 0, 0);
    var large = new CodiExam.Tokens(200_000, 0, 0, 0);

    // when / then
    assertThat(CodiExam.usd("claude-haiku-5-5", small)).isEqualTo(0.01);
    assertThat(CodiExam.usd("claude-haiku-5-5", large)).isEqualTo(0.1);
  }
}
