package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.StudyTopics;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.FileStorage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

/** 단계별 힌트 묶음: 승인된 판만 읽기, 숨김, 힌트 순서와 다음 문제. 문항은 시험용으로 지은 것이다. */
class StepHintItemsTest {
  private static final StudyTopics DATA = new StudyTopics();
  private static final String GROUP = "t-unit-a1";
  private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
  private final FileStorage storage = mock(FileStorage.class);

  @Test
  void givenBundleHidden_whenOthersLook_thenNeitherListNorAddressNorTeacherScreensShowIt() throws IOException {
    // given: 승인된 판은 있고 열지는 않았다. 7번은 학원 학생, 8번은 회원 학생
    approved("a", zip(unit("q1", 1, true)));
    when(jdbc.queryForObject(anyString(), eq(Boolean.class), eq(9L), eq("F2R_MEMBER"))).thenReturn(true);
    var practice = service(false, "수학,과학");
    // when / then
    for (var who : List.of(new long[] {1, 7}, new long[] {9, 8})) {
      assertThat(practice.contents(who[0], who[1]).toString()).contains("다항식").doesNotContain("시험 단원");
      assertThatThrownBy(() -> practice.open(who[0], who[1], GROUP)).isInstanceOf(ResponseStatusException.class);
      assertThatThrownBy(() -> practice.answer(who[0], who[1], "q1", false, 2)).isInstanceOf(ResponseStatusException.class);
      assertThatThrownBy(() -> practice.help(who[0], who[1], "q1", false, 1)).isInstanceOf(ResponseStatusException.class);
      assertThat(practice.summary(who[0], who[1])).isEmpty();
    }
    assertThat(practice.units(1).toString()).doesNotContain("시험 단원");
    assertThatThrownBy(() -> practice.preview(GROUP)).isInstanceOf(ResponseStatusException.class);
    assertThatThrownBy(() -> practice.send(1, "중1 과학 · 시험 단원", List.of(7L), List.of(), 1)).isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(storage);
    assertThat(practice.contents(1, 50).toString()).contains("시험 단원");
  }

  @Test
  void givenBundleOpened_whenMemberAndTeacherLook_thenBothSeeIt() throws IOException {
    // given
    approved("a", zip(unit("q1", 1, true)));
    when(jdbc.queryForObject(anyString(), eq(Boolean.class), eq(9L), eq("F2R_MEMBER"))).thenReturn(true);
    var practice = service(true, "");
    // when / then: 학원 학생은 지금처럼 선생님이 보내야 본다
    assertThat(practice.open(9, 8, GROUP)).containsKey("item");
    assertThat(practice.units(1).toString()).contains("시험 단원");
    assertThat(practice.preview(GROUP)).hasSize(4).first().satisfies(q -> assertThat(q).containsKeys("figure", "view", "choices"));
    assertThatThrownBy(() -> practice.open(1, 7, GROUP)).isInstanceOf(ResponseStatusException.class);
  }

  @Test
  void givenTester_whenOpensHintsInOrder_thenAnswerIsNotSentBeforeAnswering() throws IOException {
    // given: 쉬운 문제(수준 1)부터 나온다
    approved("a", zip(unit("q1", 1, true)));
    var practice = service(false, "");
    var view = practice.open(1, 50, GROUP);
    // when
    var first = practice.help(1, 50, "q1", false, 1);
    var second = practice.help(1, 50, "q1", false, 2);
    var known = practice.answer(1, 50, "q1", false, 3);
    var other = practice.answer(1, 50, "q1", false, 4);
    var full = practice.help(1, 50, "q1", false, 4);
    // then
    var item = (Map<?, ?>) view.get("item");
    assertThat(item.get("id")).isEqualTo("q1");
    assertThat(item.get("level")).isEqualTo("기본");
    assertThat(item.get("helps")).isEqualTo(List.of(1, 2, 4));
    assertThat(view.get("topic").toString()).contains("passed=1", "total=2");
    for (var before : List.of(view, first, second, known, other)) assertThat(before.toString()).doesNotContain("풀이 글", "단계 글", "solution", "steps", "answer=");
    assertThat(view.toString()).doesNotContain("힌트 글", "실수 글");
    assertThat(first.toString()).contains("힌트 글 1").doesNotContain("힌트 글 2");
    assertThat(second.toString()).contains("힌트 글 1", "힌트 글 2");
    assertThat(known.get("say").toString()).contains("까닭을 같이 볼까?", "실수 글");
    assertThat(other.get("say").toString()).contains("아직 아니야");
    assertThat(full).containsKeys("steps", "solution", "answer");
    assertThat(((Map<?, ?>) ((Map<?, ?>) full.get("next")).get("item"))).satisfies(next -> {
      assertThat(next.get("again")).isEqualTo(true);
      assertThat(next.get("kind")).isEqualTo("비슷한 문제");
      assertThat(next.get("helps")).isEqualTo(List.of(4));
    });
    assertThatThrownBy(() -> practice.help(1, 50, "q1", false, 3)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void givenNoHint_whenRight_thenNextLevelAndStepsAreShown() throws IOException {
    // given
    approved("a", zip(unit("q1", 1, true)));
    // when
    var right = service(false, "").answer(1, 50, "q1", false, 2);
    // then
    assertThat(right.get("say").toString()).contains("혼자 힘으로");
    assertThat(right.get("steps").toString()).contains("단계 글", "table");
    assertThat(((Map<?, ?>) ((Map<?, ?>) right.get("next")).get("item")).get("id")).isEqualTo("q1-2");
  }

  @Test
  void givenNewApproval_whenAskedAgain_thenReadsOnceEachAndSwitches() throws IOException {
    // given
    approved("a", zip(unit("q1", 1, true)));
    var hints = new StepHintItems(jdbc, storage, false);
    hints.bundle();
    var first = hints.bundle();
    // when: 고친 판이 승인됐다
    approved("b", zip(unit("q9", 1, true)));
    var second = hints.bundle();
    // then
    assertThat(first.items().getFirst().id()).isEqualTo("q1");
    assertThat(second.items().getFirst().id()).isEqualTo("q9");
    verify(storage, times(2)).readSingleLimited(anyString(), any(), anyLong());
  }

  @Test
  void givenNoApprovalOrBrokenFile_whenRead_thenOnlyThisBundleIsEmpty() throws IOException {
    // given: 승인된 판 없음
    var hints = new StepHintItems(jdbc, storage, false);
    assertThat(hints.bundle()).isEqualTo(StepHintItems.EMPTY);
    // when: 정답이 보기 밖, 형식이 다름, 파일을 못 읽음
    approved("a", zip(unit("q1", 6, true)));
    assertThat(hints.bundle()).isEqualTo(StepHintItems.EMPTY);
    approved("b", zip(unit("q1", 1, true).replace("f2r-hints/1", "other")));
    assertThat(hints.bundle()).isEqualTo(StepHintItems.EMPTY);
    when(storage.readSingleLimited(anyString(), any(), anyLong())).thenThrow(new IOException("down"));
    when(jdbc.queryForList(anyString(), eq(StepHintItems.PROJECT), eq(StepHintItems.WORK))).thenReturn(List.of(Map.of("storage_key", "k", "sha256", "c")));
    // then: 다른 연습은 그대로 열린다
    assertThat(hints.bundle()).isEqualTo(StepHintItems.EMPTY);
    assertThat(service(false, "").contents(1, 50).toString()).contains("영어 어법", "다항식");
  }

  @Test
  void givenFigure_whenCleaned_thenKeepsDrawingAndDropsScripts() {
    // given
    String html = "<figure onclick=\"x()\"><svg viewBox=\"0 0 9 9\"><defs><marker id=\"ar\" refX=\"3\"></marker></defs><path d=\"M0 0\" marker-end=\"url(#ar)\" fill=\"url(https://x.y/a)\"/>"
        + "<script>x()</script><image href=\"https://x.y/a\"/></svg></figure><table class=\"kx\"><tbody><tr><td>가</td></tr></tbody></table><math><mn>1</mn></math><a href=\"javascript:x()\">나</a>";
    // when
    String clean = StepHintItems.clean(html);
    // then
    assertThat(clean).contains("viewBox=\"0 0 9 9\"", "refX=\"3\"", "marker-end=\"url(#ar)\"", "<table class=\"kx\">", "<td>가</td>", "<mn>1</mn>")
        .doesNotContain("script", "onclick", "href", "x.y", "나");
  }

  private StudentPracticeService service(boolean open, String subjects) {
    return new StudentPracticeService(jdbc, DATA, EnglishPracticeItemsTest.ENGLISH, new StudentCodiTopics(DATA, subjects, "50"), new StepHintItems(jdbc, storage, open));
  }

  private void approved(String sha, byte[] zip) throws IOException {
    when(jdbc.queryForList(anyString(), eq(StepHintItems.PROJECT), eq(StepHintItems.WORK))).thenReturn(List.of(Map.of("storage_key", "k" + sha, "sha256", sha)));
    when(storage.readSingleLimited(eq("k" + sha), any(), anyLong())).thenReturn(zip);
  }

  /** 문항 둘(수준 1·2). answerOffset 1이면 정답이 2번이다. */
  private static String unit(String id, int answerOffset, boolean again) {
    return """
        {"format":"f2r-hints/1","unit":{"key":"t-unit","subject":"과학","grade":"중1","name":"시험 단원","areas":[{"no":1,"name":"첫 영역","todo":"다시 볼 일"}]},"items":[%s,%s]}
        """.formatted(item(id, 1, answerOffset + 1, again), item(id + "-2", 2, 1, again));
  }

  private static String item(String id, int level, int answer, boolean again) {
    String choices = "\"choices\":[{\"no\":1,\"text\":\"가\"},{\"no\":2,\"text\":\"나\"},{\"no\":3,\"text\":\"다\"},{\"no\":4,\"text\":\"라\"},{\"no\":5,\"text\":\"마\"}]";
    return """
        {"id":"%s","area":1,"level":%d,"stem":"문제","figureHtml":"<div class='box'>그림</div>","view":["ㄱ 글"],%s,"answer":%d,"explain":["풀이 글"],
         "hints":[{"name":"먼저 할 일","text":"힌트 글 1"},{"name":"첫 단계","text":"힌트 글 2"}],"slip":{"choice":3,"say":"실수 글"},
         "steps":[{"title":"단계","text":"단계 글"},{"table":[["가","나"]]}]%s}
        """.formatted(id, level, choices, answer, again ? ",\"again\":{\"id\":\"x\",\"stem\":\"다른 문제\"," + choices + ",\"answer\":1,\"explain\":[\"풀이 글\"]}" : "");
  }

  private static byte[] zip(String json) throws IOException {
    var out = new ByteArrayOutputStream();
    try (var zip = new ZipOutputStream(out)) {
      zip.putNextEntry(new ZipEntry("설계.md"));
      zip.write("글".getBytes(StandardCharsets.UTF_8));
      zip.putNextEntry(new ZipEntry("힌트/t-unit.json"));
      zip.write(json.getBytes(StandardCharsets.UTF_8));
    }
    return out.toByteArray();
  }
}
