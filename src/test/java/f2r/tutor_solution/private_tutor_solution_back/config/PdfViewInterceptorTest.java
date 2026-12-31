package f2r.tutor_solution.private_tutor_solution_back.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class PdfViewInterceptorTest {

  private static final String BROWSER = "text/html,application/xhtml+xml,*/*;q=0.8";
  private final PdfViewInterceptor interceptor = new PdfViewInterceptor();
  private final MockHttpServletResponse response = new MockHttpServletResponse();

  private static MockHttpServletRequest get(String path, String accept) {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
    if (accept != null) request.addHeader("Accept", accept);
    return request;
  }

  @Test
  @DisplayName("given PDF 주소 when 브라우저로 누르면 then 내려받지 않고 보기 화면이 나온다")
  void showsViewer() throws Exception {
    // given
    var request = get("/study/high/math/explog/answer.pdf", BROWSER);
    // when
    boolean pass = interceptor.preHandle(request, response, new Object());
    // then
    assertThat(pass).isFalse();
    assertThat(response.getContentType()).startsWith("text/html");
    assertThat(response.getHeader("Content-Disposition")).isNull();
    assertThat(response.getContentAsString()).contains("/js/pdf_view.js", "href=\"?save=1\"", "저장");
  }

  @Test
  @DisplayName("given 저장 단추·보기 화면의 다시 부르기·PDF가 아닌 주소 when 부르면 then 원래 파일이 나간다")
  void passesFiles() throws Exception {
    // given
    var save = get("/study/high/math/explog/answer.pdf", BROWSER);
    save.setParameter("save", "1");
    // when / then
    assertThat(interceptor.preHandle(save, response, new Object())).isTrue();
    assertThat(interceptor.preHandle(get("/wiki/weekly/1-1/question.pdf", "application/pdf"), response, new Object())).isTrue();
    assertThat(interceptor.preHandle(get("/wiki/weekly/1-1/question.pdf", null), response, new Object())).isTrue();
    assertThat(interceptor.preHandle(get("/study/high/math", BROWSER), response, new Object())).isTrue();
  }
}
