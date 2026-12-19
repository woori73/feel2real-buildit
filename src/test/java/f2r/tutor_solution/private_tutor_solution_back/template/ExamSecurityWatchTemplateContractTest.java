package f2r.tutor_solution.private_tutor_solution_back.template;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

/** 시험 감시 모드 화면(/easy/exam-security/watch) 계약: 기준·감시·멈춤 버튼, 판정하지 않음·저장하지 않음·못 잡는 것 안내. */
class ExamSecurityWatchTemplateContractTest {

  private static String render() {
    ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
    resolver.setPrefix("templates/");
    resolver.setSuffix(".html");
    resolver.setTemplateMode(TemplateMode.HTML);
    resolver.setCharacterEncoding("UTF-8");
    TemplateEngine engine = new TemplateEngine();
    engine.setTemplateResolver(resolver);
    return engine.process("easy/exam_security_watch", new Context());
  }

  @Test
  @DisplayName("given 감시 화면 when 렌더하면 then 기준 재기·감시 시작·멈춤 버튼과 결과 칸, 스크립트가 있다")
  void rendersWatchControls() {
    // given & when
    String html = render();
    // then
    assertThat(html)
        .contains("noindex", "id=\"watchApp\"", "id=\"watchBase\"", "id=\"watchStart\"", "id=\"watchStop\"",
            "id=\"watchResult\"", "<script src=\"/js/exam_security_watch.js\"></script>")
        .doesNotContain("th:block", "th:replace");
  }

  @Test
  @DisplayName("given 감시 화면 when 렌더하면 then 판정하지 않음·저장하지 않음·못 잡는 것을 알린다")
  void statesLimits() {
    // given & when
    String html = render();
    // then
    assertThat(html).contains("기계가 판정하지 않으며", "서버로 보내지 않고", "비행모드에서 도는 AI");
  }
}
