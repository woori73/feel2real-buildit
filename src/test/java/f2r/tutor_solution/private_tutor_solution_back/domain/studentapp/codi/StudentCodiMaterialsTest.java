package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StudentCodiMaterialsTest {

  @Test
  @DisplayName("given 학년·학교·과목·종류 when 자료함 제목을 만들면 then 원장이 바로 알아보게 한 줄로 만든다")
  void titleReadable() {
    // given / when
    String t = StudentCodiMaterials.title("고2", "압구정고", "영어", "PAST_EXAM", "홍*동", 2, 3);
    // then
    assertThat(t).isEqualTo("[학생 자료] 고2 압구정고 · 영어 · 시험지 (2/3) · 홍*동");
  }

  @Test
  @DisplayName("given 수행평가 질문·답 when 워드 기록을 만들면 then 열어서 질문과 답을 읽을 수 있다")
  void docxRecordReadable() throws Exception {
    // given
    String text = StudentCodiMaterials.record("감상문 어떻게 시작해?", "조건부터 보자.", "1단계");
    // when
    byte[] file = StudentCodiMaterials.docx(text);
    // then
    try (var doc = new XWPFDocument(new ByteArrayInputStream(file))) {
      String all = String.join("\n", doc.getParagraphs().stream().map(p -> p.getText()).toList());
      assertThat(all).contains("감상문 어떻게 시작해?").contains("조건부터 보자.");
    }
  }

  @Test
  @DisplayName("given 학생 과제 when 수행평가 질문을 만들면 then 대신 쓰지 말라는 방식이 앞에 붙고 더 깊게는 표시된다")
  void coachQuestion() {
    // given / when
    String first = StudentCodiService.coachQuestion("감상문", false);
    String deeper = StudentCodiService.coachQuestion(null, true);
    // then
    assertThat(first).startsWith("[수행평가 도움]").contains("대신 써 주지 말고").endsWith("감상문");
    assertThat(deeper).startsWith("[수행평가 도움 · 더 깊게]").endsWith("사진 속 수행평가 과제를 도와줘.");
  }
}
