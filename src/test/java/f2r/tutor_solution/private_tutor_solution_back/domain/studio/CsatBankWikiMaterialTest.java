package f2r.tutor_solution.private_tutor_solution_back.domain.studio;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.problemgenerator.service.WikiIdentitySigner;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;

/** 내신 Wiki 기출·분석 등록 전달. 가짜 학교·가짜 파일만 사용한다. */
class CsatBankWikiMaterialTest {
  private static final AuthenticatedPrincipal MODU = new AuthenticatedPrincipal(4L, "modu", "TUTOR");
  private final CsatBankWiki wiki = spy(new CsatBankWiki(mock(WikiIdentitySigner.class)));

  private static CsatBankWiki.ExamMaterial material(String type, String filename) {
    return new CsatBankWiki.ExamMaterial(type, "가상고", "3학년", 2026, "1학기", "중간고사", "영어", "제목", filename);
  }

  @Test
  void givenPastExam_whenRegister_thenPostsToExamMaterials() throws Exception {
    // given
    doReturn(ResponseEntity.status(201).body(new byte[0])).when(wiki).send(any());
    // when
    var out = wiki.examMaterial(material("PAST_EXAM", "exam.pdf"), new byte[] {1}, MODU);
    // then
    assertEquals(201, out.getStatusCode().value());
    verify(wiki).send(argThat((HttpRequest r) -> r.method().equals("POST") && r.uri().getPath().equals("/api/exam-materials")));
  }

  @Test
  void givenTitle_whenRemove_thenDeletesThatMaterialOnly() throws Exception {
    // given
    doReturn(ResponseEntity.noContent().build()).when(wiki).send(any());
    // when
    wiki.removeExamMaterial(7L, "옛 해설서 & 1장", MODU);
    // then: 번호와 제목이 함께 간다
    verify(wiki).send(argThat((HttpRequest r) -> r.method().equals("DELETE")
        && r.uri().getPath().equals("/api/exam-materials/7") && r.uri().getQuery().equals("title=옛+해설서+&+1장")));
  }

  @Test
  void givenBlankTitle_whenRemove_thenNothingIsSent() throws Exception {
    // given / when / then: 제목 없이 보내면 Wiki가 제목을 확인하지 않으므로 보내지 않는다
    for (String title : new String[] {null, " "}) assertThrows(ResponseStatusException.class, () -> wiki.removeExamMaterial(7L, title, MODU));
    verify(wiki, never()).send(any());
  }

  @Test
  void givenStudentTypeOrBlankFilename_whenRegister_thenBadRequest() throws Exception {
    // given / when / then: 학생 자료형과 빈 파일 이름은 Wiki로 보내지 않는다
    for (var bad : new CsatBankWiki.ExamMaterial[] {material("STUDENT_WRONG_NOTE", "a.pdf"), material("PAST_EXAM", " ")}) {
      var e = assertThrows(ResponseStatusException.class, () -> wiki.examMaterial(bad, new byte[] {1}, MODU));
      assertEquals(400, e.getStatusCode().value());
    }
    verify(wiki, never()).send(any());
  }

  @Test
  void givenMaterial_whenWrap_thenFieldsAndFileAreMultipartAndFilenameIsSafe() {
    // given / when
    String body = new String(
        CsatBankWiki.wrapMaterial("b", material("EXAM_ANALYSIS", "분석\"\r\n.html"), "<html>본문</html>".getBytes(StandardCharsets.UTF_8)),
        StandardCharsets.UTF_8);
    // then
    assertTrue(body.contains("name=\"core_type\"\r\n\r\nschool_print\r\n"));
    assertTrue(body.contains("name=\"material_type\"\r\n\r\nEXAM_ANALYSIS\r\n"));
    assertTrue(body.contains("name=\"school\"\r\n\r\n가상고\r\n"));
    assertTrue(body.contains("name=\"original\"; filename=\"분석___.html\"\r\n"));
    assertTrue(body.endsWith("<html>본문</html>\r\n--b--\r\n"));
  }
}
