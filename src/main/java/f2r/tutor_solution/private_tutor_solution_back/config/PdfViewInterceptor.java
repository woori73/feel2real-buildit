package f2r.tutor_solution.private_tutor_solution_back.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 학습 자료 PDF 주소를 브라우저로 열면 내려받기 대신 보기 화면을 준다.
 * 보기 화면이 같은 주소를 다시 불러 그리고, 「저장」은 {@code ?save=1}로 파일을 받는다.
 * 로그인·구매 확인은 원래 주소의 규칙을 그대로 따른다.
 */
public class PdfViewInterceptor implements HandlerInterceptor {

  static final String[] PATHS = {"/study/high/**", "/wiki/high-*/**", "/wiki/weekly/**", "/points/products/**"};
  static final String SAVE = "save";

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
    if (!request.getRequestURI().endsWith(".pdf")) return true;
    response.addHeader(HttpHeaders.VARY, HttpHeaders.ACCEPT);
    String accept = request.getHeader(HttpHeaders.ACCEPT);
    if (!"GET".equals(request.getMethod()) || request.getParameter(SAVE) != null
        || accept == null || !accept.contains(MediaType.TEXT_HTML_VALUE)) return true;
    response.setContentType("text/html;charset=UTF-8");
    response.setHeader(HttpHeaders.CACHE_CONTROL, "private, no-store");
    response.setHeader("X-Robots-Tag", "noindex");
    response.getOutputStream().write(new ClassPathResource("templates/public/pdf_view.html")
        .getContentAsString(StandardCharsets.UTF_8).getBytes(StandardCharsets.UTF_8));
    return false;
  }
}
