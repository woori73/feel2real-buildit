package f2r.tutor_solution.private_tutor_solution_back.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.head;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import jakarta.servlet.RequestDispatcher;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class PageNotFoundRedirectControllerTest {

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new PageNotFoundRedirectController())
            .build();

    @Test
    @DisplayName("GET 404 general page route shows 404 page (not redirect to /home)")
    void get_404_general_page_route_shows_404() throws Exception {
        mockMvc.perform(get("/error")
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 404)
                        .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/unknown/page"))
                .andExpect(status().isNotFound())
                .andExpect(view().name("error/404"));
    }

    @Test
    @DisplayName("HEAD 404 general page route shows 404 status (not redirect to /home)")
    void head_404_general_page_route_shows_404() throws Exception {
        mockMvc.perform(head("/error")
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 404)
                        .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/unknown/page"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("API 404 keeps the original 404 status")
    void api_404_keeps_original_status() throws Exception {
        mockMvc.perform(get("/error")
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 404)
                        .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/api/missing"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Static resource 404 keeps the original 404 status")
    void static_404_keeps_original_status() throws Exception {
        mockMvc.perform(get("/error")
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 404)
                        .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/css/missing.css"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Last-segment file extension 404 keeps the original 404 status")
    void file_extension_404_keeps_original_status() throws Exception {
        mockMvc.perform(get("/error")
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 404)
                        .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/missing/file.pdf"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Non-GET 404 keeps the original 404 status")
    void non_get_404_keeps_original_status() throws Exception {
        mockMvc.perform(post("/error")
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 404)
                        .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/unknown/page"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("given 코디에서 연 학원 화면이 403 when 오류 화면을 고르면 then 같은 403으로 한국어 안내 화면을 준다")
    void page_navigation_403_renders_korean_error_page() throws Exception {
        // given / when / then
        mockMvc.perform(get("/error")
                        .header("Accept", "text/html,application/xhtml+xml,*/*;q=0.8")
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 403)
                        .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/academy/enrolled-approvals"))
                .andExpect(status().isForbidden())
                .andExpect(view().name("error/page"))
                .andExpect(model().attribute("title", "이 화면을 열 수 있는 권한이 없습니다"));
    }

    @Test
    @DisplayName("given 화면 이동 중 500 when 오류 화면을 고르면 then 500 그대로 안내 화면을 준다")
    void page_navigation_500_renders_error_page() throws Exception {
        // given / when / then
        mockMvc.perform(get("/error")
                        .header("Accept", "text/html")
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 500)
                        .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/dashboard/exam-results"))
                .andExpect(status().isInternalServerError())
                .andExpect(view().name("error/page"))
                .andExpect(model().attribute("title", "화면을 잠시 열 수 없습니다"));
    }

    @Test
    @DisplayName("given 화면 주소에 fetch(JSON)로 온 403 when 오류를 고르면 then 지금처럼 빈 본문 403만 준다")
    void fetch_403_keeps_empty_status() throws Exception {
        // given / when / then
        mockMvc.perform(get("/error")
                        .header("Accept", "application/json")
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 403)
                        .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/academy/enrolled-approvals"))
                .andExpect(status().isForbidden())
                .andExpect(content().string(""));
    }

    @Test
    @DisplayName("given API 주소의 403 when 브라우저 Accept여도 then 안내 화면 대신 빈 본문 403")
    void api_403_keeps_empty_status() throws Exception {
        // given / when / then
        mockMvc.perform(get("/error")
                        .header("Accept", "text/html")
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 403)
                        .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/api/dashboard/widgets"))
                .andExpect(status().isForbidden())
                .andExpect(content().string(""));
    }

    @Test
    @DisplayName("given 403 안내 화면 when 템플릿을 그리면 then 한국어 문구와 「코디로 돌아가기」·「다시 시도」가 있다")
    void error_page_template_has_way_back_to_codi() {
        // given
        var context = new Context();
        context.setVariable("status", 403);
        context.setVariable("title", PageNotFoundRedirectController.title(403));
        context.setVariable("message", PageNotFoundRedirectController.message(403));

        // when
        String html = engine().process("error/page", context);

        // then
        assertThat(html).contains("<a href=\"/codi\" class=\"btn btn-primary\">코디로 돌아가기</a>", ">다시 시도<",
                "이 화면을 열 수 있는 권한이 없습니다", ">403<", "<html lang=\"ko\"");
        assertThat(html).doesNotContain("th:text", "xmlns:th");
    }

    @Test
    @DisplayName("given 404 화면 when 템플릿을 그리면 then 「코디로 돌아가기」가 있다")
    void not_found_template_has_way_back_to_codi() {
        // given
        var context = new Context();
        context.setVariable("path", "/academy/missing");

        // when
        String html = engine().process("error/404", context);

        // then
        assertThat(html).contains("<a href=\"/codi\" class=\"btn btn-primary\">코디로 돌아가기</a>");
    }

    private static TemplateEngine engine() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        var engine = new TemplateEngine();
        engine.setTemplateResolver(resolver);
        return engine;
    }
}
