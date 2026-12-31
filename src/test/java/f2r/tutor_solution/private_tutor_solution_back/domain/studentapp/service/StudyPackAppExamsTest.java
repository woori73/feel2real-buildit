package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 학원이 만든 기출예상문제를 앱 문항으로 옮기는 규칙. 견본은 문제지 조판기(codi-passage-guide)의 시험 자료를 그대로 쓴다. */
class StudyPackAppExamsTest {
  private static final ObjectMapper JSON = new ObjectMapper();

  private static ObjectNode sample(String name) throws Exception {
    return (ObjectNode) JSON.readTree(Files.readString(Path.of(".claude/skills/codi-passage-guide/tests/" + name)));
  }

  private static JsonNode json(String s) throws Exception {
    return JSON.readTree(s.replace('\'', '"'));
  }

  @Test
  void givenEnglishSample_whenBuilt_thenChoiceQuestionMovesWithPassageAndWrittenOneStaysOnPaper() throws Exception {
    // given
    JsonNode input = sample("sample_pack.json");
    // when
    var built = StudyPackAppExams.build("ENGLISH", "견본", input);
    // then
    assertThat(built.subject()).isEqualTo("영어");
    assertThat(built.paperOnly()).containsExactly(new StudyPackAppExams.PaperOnly("서답 1", "서답형"));
    assertThat(built.items()).hasSize(1);
    var q = built.items().getFirst();
    assertThat(q.taskType()).isEqualTo("PACK_MC5");
    assertThat(q.body()).startsWith("다음 글을 읽고 물음에 답하시오.").contains("ⓐ<u>Small habits</u>", "______");
    assertThat(q.prompt()).isEqualTo("빈칸에 알맞은 것은?\n\nHabits are easy to ______.");
    assertThat(q.choices()).containsExactly("see", "miss", "count", "sell", "buy");
    assertThat(q.answer()).isEqualTo(2);
    assertThat(q.explanation()).isEqualTo("정답 ② · 요약문 빈칸\n1번 문장의 do not notice와 같은 뜻이다.\n[오답 분석]\n"
        + "① 알아차리지 못한다.\n③ 글에 없다.\n④ 글에 없다.\n⑤ 글에 없다.");
    // 2.5점은 옮길 수 없으므로 한 문항 1점
    assertThat(built.onePointEach()).isTrue();
    assertThat(q.points()).isEqualTo(1);
    assertThat(StudentExamAppService.topic(q.explanation())).isEqualTo("요약문 빈칸");
  }

  @Test
  void givenSubjectSample_whenBuilt_thenMathStaysMarkedAndDrawnOrWrittenItemsStayOnPaper() throws Exception {
    // given
    JsonNode input = JSON.createObjectNode().set("sheet", sample("sample_subject.json"));
    // when
    var built = StudyPackAppExams.build("수학", "이차함수와 넓이", input);
    // then
    assertThat(built.subject()).isEqualTo("수학");
    assertThat(built.items()).hasSize(1);
    var q = built.items().getFirst();
    assertThat(q.taskType()).isEqualTo("PACK_MC5_TEX");
    assertThat(q.prompt()).contains("$y=x^2-2x$");
    assertThat(q.choices()).contains("$\\frac{4}{3}$");
    assertThat(q.answer()).isEqualTo(3);
    assertThat(q.points()).isEqualTo(3);
    assertThat(built.onePointEach()).isFalse();
    assertThat(q.explanation()).startsWith("정답 ③ · 이차함수와 넓이\n$\\int_0^2");
    assertThat(built.paperOnly()).extracting(StudyPackAppExams.PaperOnly::no).containsExactly("2", "3");
  }

  @Test
  void givenDrawnShownOrMultiAnswerItems_whenBuilt_thenPaperReasonIsNamedAndAppShowsPaperNumbers() throws Exception {
    // given
    String options = "'options':['1','2','3','4','5'],'why':['w']";
    JsonNode input = json("{'sheet':{'exam':{'passage':['가 글','나 글'],'items':["
        + "{'ask':'그래프','pt':2,'show':[{'graph':{}}],'answer':'①'," + options + "},"
        + "{'ask':'표','pt':2,'show':[{'table':[['a']]}],'answer':'①'," + options + "},"
        + "{'ask':'여럿','pt':2,'answer':'①③'," + options + "},"
        + "{'ask':'옳은 것은?','pt':2,'show':[{'p':'다음 [[조건]]','blank':true},{'ul':['x','y']}],'view':['참','거짓'],'answer':'⑤'," + options + "}]}}}");
    // when
    var built = StudyPackAppExams.build("통합사회", "단원", input);
    // then
    assertThat(built.paperOnly()).extracting(StudyPackAppExams.PaperOnly::reason)
        .containsExactly("그래프가 있음", "표가 있음", "정답 하나인 5지선다가 아님");
    assertThat(built.items().getFirst().prompt())
        .isEqualTo("「문제지 4번」 옳은 것은?\n\n다음 ______\n\n• x\n• y\n\n< 보기 >\nㄱ. 참\nㄴ. 거짓");
    assertThat(built.items().getFirst().body()).isEqualTo("가 글\n\n나 글");
  }

  @Test
  void givenBundle_whenBuilt_thenNumbersPointsAndPassagesFollowThePaper() throws Exception {
    // given: 두 지문을 묶고 배점을 새로 정한 문제지. 첫 지문의 서답형은 지문에 딸려 있고, 둘째 지문의 것은 맨 뒤로 간다.
    String mc = "'pattern':'p','options':['a','b','c','d','e'],'why':'w'";
    JsonNode input = json("{'profile':{'patterns':[{'id':'p','name':'제목'}]},'points':[3,5,4,2,6],'items':["
        + "{'pack':{'lead':'[1~2] 글 A','passage':'AAA','questions':["
        + "{'id':'1','stem':'윗글의 제목으로 알맞지 않은 것은?','answer':1," + mc + "},"
        + "{'id':'서답 1','pattern':'p','stem':'윗글을 요약하시오.','answer':'x','why':'w'}]}},"
        + "{'pack':{'lead':'[1] 글 B','passage':'BBB','questions':["
        + "{'id':'1','stem':'[1] 윗글의 주제는?','answer':[2]," + mc + "},"
        + "{'id':'2','stem':'다음 빈칸은?','text':'$5 ___','given':'주어진 글','conditions':['조건1'],'answer':[1,3]," + mc + "},"
        + "{'id':'3','stem':'빠진 문항','answer':3," + mc + "},"
        + "{'id':'서답 1','pattern':'p','stem':'영작하시오.','answer':'x','why':'w'}]},'questions':['1','2','서답 1']}]}");
    // when
    var built = StudyPackAppExams.build("ENGLISH", "묶음", input);
    // then
    assertThat(built.items()).extracting(StudyPackAppExams.Item::points).containsExactly(3, 4);
    assertThat(built.items()).extracting(StudyPackAppExams.Item::body).containsExactly("글 A\n\nAAA", "글 B\n\nBBB");
    assertThat(built.items()).extracting(StudyPackAppExams.Item::prompt)
        .containsExactly("윗글의 제목으로 알맞지 <u>않은</u> 것은?", "윗글의 주제는?");
    assertThat(built.paperOnly()).containsExactly(new StudyPackAppExams.PaperOnly("서답 1", "서답형"),
        new StudyPackAppExams.PaperOnly("3", "정답이 여러 개"), new StudyPackAppExams.PaperOnly("서답 2", "서답형"));
  }

  @Test
  void givenChemistry_whenConverted_thenKatexReadsItAndUnknownIsRefused() throws Exception {
    // when / then
    assertThat(StudyPackAppExams.tex("반응 $\\ce{2H2 + O2 -> 2H2O}$ 값 $\\ce{SO4^2-}$"))
        .isEqualTo("반응 ${2\\mathrm{H}_{2} + \\mathrm{O}_{2} \\rightarrow 2\\mathrm{H}_{2}\\mathrm{O}}$"
            + " 값 ${\\mathrm{S}\\mathrm{O}_{4}^{2-}}$");
    assertThat(StudyPackAppExams.chem("^{14}_{6}C")).isEqualTo("{}^{14}_{6}\\mathrm{C}");
    assertThat(StudyPackAppExams.chem("Ca(OH)2")).isEqualTo("\\mathrm{Ca}(\\mathrm{O}\\mathrm{H})_{2}");
    assertThatThrownBy(() -> StudyPackAppExams.tex("$\\ce{한글}$")).hasMessageContaining("화학식");
    assertThatThrownBy(() -> StudyPackAppExams.tex("짝 없는 $x")).hasMessageContaining("수식");
  }

  @Test
  void givenPackIdAndCounts_whenCoded_thenCodeRoundTripsAndTimeIsRoundedUp() throws Exception {
    // given
    String id = "0f8fad5b-d9cb-469f-a165-70867728950e";
    // when / then
    assertThat(StudyPackAppExams.code(id)).hasSize(37);
    assertThat(StudyPackAppExams.packId(StudyPackAppExams.code(id))).isEqualTo(id);
    assertThat(StudyPackAppExams.packId("PACK-' OR 1=1")).isNull();
    assertThat(StudyPackAppExams.leadIds("[선택형 1~3, 서답형 2] 글")).containsExactlyInAnyOrder("1", "2", "3", "서답 2");
    assertThat(StudyPackAppExams.minutes(StudyPackAppExams.build("ENGLISH", "견본", sample("sample_pack.json")))).isEqualTo(5);
  }

  @Test
  void givenStudyPackAndOtherExam_whenRecordedInStudentBook_thenOnlyPackUsesItsSubject() {
    // given
    TpExam pack = mock(TpExam.class);
    TpExam naesin = mock(TpExam.class);
    ReviewView review = mock(ReviewView.class);
    when(pack.getKind()).thenReturn("STUDYPACK");
    when(naesin.getKind()).thenReturn("NAESIN");
    when(review.items()).thenReturn(List.of(new ReviewItem(1L, "수학", "PACK_MC5_TEX", null, null, null, List.of(), "A", "A", true,
        true, "정답 ①", 1, null, null)));
    // when / then
    assertThat(StudentExamAppService.subject(pack, review)).isEqualTo("수학");
    assertThat(StudentExamAppService.subject(naesin, review)).isEqualTo(StudentExamAppService.SUBJECT);
  }
}
