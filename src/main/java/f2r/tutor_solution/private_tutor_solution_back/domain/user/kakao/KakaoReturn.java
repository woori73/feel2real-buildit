package f2r.tutor_solution.private_tutor_solution_back.domain.user.kakao;

import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.program.NaverLoginStartController;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 카카오 로그인도 네이버처럼 누르던 화면으로 돌아오고, 원장님·선생님 자리에서 처음 가입하면 강사 계정이 된다(원장 2026-12-27).
 * 시작 양식의 returnUrl·role을 5분짜리 쿠키에 담았다가 로그인이 끝나면 읽고 지운다.
 */
final class KakaoReturn extends OncePerRequestFilter {
    static final String URL_COOKIE = "kakao_return_url";
    static final String ROLE_COOKIE = "kakao_signup_role";

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !KakaoLogin.validStart(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        String url = request.getParameter("returnUrl");
        boolean back = NaverLoginStartController.isAllowedReturnUrl(url);
        boolean tutor = "tutor".equalsIgnoreCase(request.getParameter("role"));
        put(response, URL_COOKIE, back ? URLEncoder.encode(url, StandardCharsets.UTF_8) : "");
        put(response, ROLE_COOKIE, tutor ? "TUTOR" : "");
        chain.doFilter(request, response);
    }

    /** 돌아갈 화면. 없거나 허용하지 않는 주소면 첫 화면. */
    static String url(HttpServletRequest request) {
        String saved = read(request, URL_COOKIE);
        if (saved == null || saved.isBlank()) return "/";
        try {
            String url = URLDecoder.decode(saved, StandardCharsets.UTF_8);
            return NaverLoginStartController.isAllowedReturnUrl(url) ? url : "/";
        } catch (IllegalArgumentException broken) {
            return "/";
        }
    }

    /** 처음 가입하는 사람의 자리. 이미 가입한 회원은 바뀌지 않는다. */
    static Role signupRole(HttpServletRequest request) {
        return "TUTOR".equals(read(request, ROLE_COOKIE)) ? Role.TUTOR : Role.STUDENT;
    }

    static void clear(HttpServletResponse response) {
        put(response, URL_COOKIE, "");
        put(response, ROLE_COOKIE, "");
    }

    private static void put(HttpServletResponse response, String name, String value) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(name, value).path("/")
            .maxAge(value.isEmpty() ? 0 : 300).sameSite("Lax").httpOnly(true).secure(true).build().toString());
    }

    private static String read(HttpServletRequest request, String name) {
        if (request.getCookies() == null) return null;
        for (Cookie cookie : request.getCookies()) if (name.equals(cookie.getName())) return cookie.getValue();
        return null;
    }
}
