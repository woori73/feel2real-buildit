package f2r.tutor_solution.private_tutor_solution_back.config;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.ModelAndView;

/**
 * 에러 페이지 처리 컨트롤러.
 *
 * <p>2026-10-12 변경: 존재하지 않는 페이지(404)를 /home으로 리다이렉트하지 않고
 * 정상적인 404 화면을 표시하도록 변경. 401(로그인 필요), 403(권한 부족), 404(페이지 없음)를 구분한다.
 * NewStart 전용 로그인 흐름(/newstart/**)은 기존대로 유지된다.
 *
 * <p>2026-12-13 변경: 화면 이동(GET, Accept text/html) 중 난 그 밖의 오류(400·403·500 등)도 빈 본문 대신
 * 한국어 안내 화면(text/html)을 돌려준다. 빈 오류 응답은 코디 앱(안드로이드 WebView)이 그리지 못해
 * 「웹페이지를 사용할 수 없음 · net::ERR_INVALID_RESPONSE」만 남기고 돌아갈 길이 없었다.
 */
@Controller
public class PageNotFoundRedirectController implements ErrorController {

    private static final String[] NON_PAGE_PREFIXES = {
            "/css/",
            "/js/",
            "/img/",
            "/swagger-ui/",
            "/v3/api-docs/",
            "/actuator/"
    };

    @RequestMapping("/error")
    public Object handleError(HttpServletRequest request) {
        int status = resolveStatus(request);
        String uri = originalUri(request);

        // 404: 페이지 없음 — /home으로 리다이렉트하지 않고 404 화면 표시
        if (status == HttpStatus.NOT_FOUND.value()
                && isGetOrHead(request)
                && isGeneralPageRoute(uri)) {
            ModelAndView mav = new ModelAndView("error/404");
            mav.setStatus(HttpStatus.NOT_FOUND);
            mav.addObject("path", uri);
            return mav;
        }

        // 화면 이동 중 오류(400·401·403·500…): 같은 상태 코드로 한국어 안내 화면을 준다.
        // API·정적 파일·fetch(Accept에 text/html 없음)는 지금처럼 빈 본문 상태 코드만 준다.
        if (status >= 400
                && isGetOrHead(request)
                && isGeneralPageRoute(uri)
                && acceptsHtml(request)) {
            HttpStatus resolved = HttpStatus.resolve(status);
            ModelAndView mav = new ModelAndView("error/page");
            mav.setStatus(resolved == null ? HttpStatus.INTERNAL_SERVER_ERROR : resolved);
            mav.addObject("status", status);
            mav.addObject("title", title(status));
            mav.addObject("message", message(status));
            return mav;
        }

        return ResponseEntity.status(status).build();
    }

    static String title(int status) {
        if (status == HttpStatus.UNAUTHORIZED.value()) return "다시 로그인해 주세요";
        if (status == HttpStatus.FORBIDDEN.value()) return "이 화면을 열 수 있는 권한이 없습니다";
        if (status >= 500) return "화면을 잠시 열 수 없습니다";
        return "화면을 열 수 없습니다";
    }

    static String message(int status) {
        if (status == HttpStatus.UNAUTHORIZED.value()) return "로그인이 끝났거나 풀렸습니다. 다시 로그인한 뒤 열어 주세요.";
        if (status == HttpStatus.FORBIDDEN.value())
            return "지금 계정으로는 이 화면을 쓸 수 없습니다. 학원 연결이나 계정 권한을 확인해 주세요.";
        if (status >= 500) return "서버에서 화면을 만들지 못했습니다. 잠시 뒤 다시 시도해 주세요.";
        return "요청한 화면 정보가 맞지 않습니다. 코디로 돌아가 다시 열어 주세요.";
    }

    private boolean acceptsHtml(HttpServletRequest request) {
        String accept = request.getHeader("Accept");
        return accept != null && accept.contains("text/html");
    }

    private int resolveStatus(HttpServletRequest request) {
        Object status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        if (status instanceof Number number) {
            return number.intValue();
        }
        if (status instanceof String statusText) {
            try {
                return Integer.parseInt(statusText);
            } catch (NumberFormatException ignored) {
                return HttpStatus.INTERNAL_SERVER_ERROR.value();
            }
        }
        return HttpStatus.INTERNAL_SERVER_ERROR.value();
    }

    private boolean isGetOrHead(HttpServletRequest request) {
        Object errorMethod = request.getAttribute(RequestDispatcher.ERROR_METHOD);
        String method = errorMethod instanceof String value ? value : request.getMethod();
        return "GET".equals(method) || "HEAD".equals(method);
    }

    private String originalUri(HttpServletRequest request) {
        Object uri = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        return uri instanceof String value ? value : null;
    }

    private boolean isGeneralPageRoute(String uri) {
        if (uri == null || uri.isBlank()) {
            return false;
        }

        String path = uri.split("[?#]", 2)[0];
        if (!path.startsWith("/")) {
            return false;
        }
        if (path.equals("/api") || path.startsWith("/api/")) {
            return false;
        }
        for (String prefix : NON_PAGE_PREFIXES) {
            if (path.startsWith(prefix)) {
                return false;
            }
        }
        if (path.equals("/favicon.ico")
                || path.equals("/robots.txt")
                || path.equals("/sitemap.xml")) {
            return false;
        }

        return !lastSegmentHasFileExtension(path);
    }

    private boolean lastSegmentHasFileExtension(String path) {
        int lastSlash = path.lastIndexOf('/');
        String lastSegment = lastSlash >= 0 ? path.substring(lastSlash + 1) : path;
        int lastDot = lastSegment.lastIndexOf('.');
        return lastDot > 0 && lastDot < lastSegment.length() - 1;
    }
}
