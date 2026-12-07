package f2r.tutor_solution.private_tutor_solution_back.domain.meeting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.config.DemoFeatureDisabledException;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("MeetingSummarizer — Claude 요약 요청(캐싱)·결과 정리")
class MeetingSummarizerTest {

  @Test
  @DisplayName("시스템 프롬프트와 받아쓰기 원문에 Prompt Caching을 건다")
  void cachesSystemAndTranscript() {
    // given
    String transcript = "HOST(선생님): 오늘은 관계대명사\nGUEST(학생): 네";
    // when
    var params = MeetingSummarizer.params("claude-sonnet-4-6", "영어 수업", "선생님", "학생", transcript);
    // then
    var system = params.system().orElseThrow().asTextBlockParams();
    assertThat(system.getFirst().cacheControl()).isPresent();
    var blocks = params.messages().getFirst().content().asBlockParams();
    var body = blocks.getLast().asText();
    assertThat(body.text()).contains(transcript);
    assertThat(body.cacheControl()).isPresent();
    assertThat(params.toolChoice()).isPresent();
  }

  @Test
  @DisplayName("빈 칸은 버리고 모르는 who는 BOTH로 바꾼다")
  void parse() {
    // given
    Map<String, Object> raw = Map.of("oneLine", " 관계대명사 복습 ", "keyPoints", List.of("who/which 구분", " "),
        "decisions", List.of(), "nextMeeting", "",
        "todos", List.of(Map.of("who", "GUEST", "task", "워크북 3쪽", "due", "목요일"),
            Map.of("who", "X", "task", "단어 시험"), Map.of("who", "HOST", "task", " ")));
    // when
    var s = MeetingSummarizer.parse(raw);
    // then
    assertThat(s.oneLine()).isEqualTo("관계대명사 복습");
    assertThat(s.keyPoints()).containsExactly("who/which 구분");
    assertThat(s.todos()).hasSize(2);
    assertThat(s.todos().get(0)).containsEntry("who", "GUEST").containsEntry("due", "목요일");
    assertThat(s.todos().get(1)).containsEntry("who", "BOTH").containsEntry("due", "");
  }

  @Test
  @DisplayName("AI가 연결되어 있지 않으면 503(데모 안내) 예외")
  void disabled() {
    // given
    var summarizer = new MeetingSummarizer(null, "m");
    // when / then
    assertThatThrownBy(() -> summarizer.summarize("t", "a", "b", "x")).isInstanceOf(DemoFeatureDisabledException.class);
  }

  @Test
  @DisplayName("모델 결과를 그대로 정리해 돌려준다")
  void summarize() {
    // given
    var summarizer = new MeetingSummarizer(p -> Map.of("oneLine", "요약", "keyPoints", List.of("a"),
        "decisions", List.of("b"), "todos", List.of(), "nextMeeting", "다음 주 화요일"), "m");
    // when
    var s = summarizer.summarize("t", "선생님", "학생", "HOST(선생님): 안녕");
    // then
    assertThat(s.nextMeeting()).isEqualTo("다음 주 화요일");
    assertThat(s.decisions()).containsExactly("b");
  }
}
