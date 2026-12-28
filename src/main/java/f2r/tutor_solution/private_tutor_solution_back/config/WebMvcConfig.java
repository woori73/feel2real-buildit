package f2r.tutor_solution.private_tutor_solution_back.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
// AcademyPathRedirectInterceptor가 요구하는 PublicSiteProperties를 명시 등록:
// @WebMvcTest 슬라이스가 이 설정만 import해도 컨텍스트가 뜬다(중복 등록은 무해).
@EnableConfigurationProperties(PublicSiteProperties.class)
public class WebMvcConfig implements WebMvcConfigurer {

    private final RoleModelInterceptor roleModelInterceptor;
    private final AcademyPathRedirectInterceptor academyPathRedirectInterceptor;

    private final String lectureModelLocation;

    public WebMvcConfig(RoleModelInterceptor roleModelInterceptor,
                        AcademyPathRedirectInterceptor academyPathRedirectInterceptor,
                        @Value("${buildit.lecture.model-location:file:/var/lib/f2r-models/supertonic-2/}") String lectureModelLocation) {
        this.lectureModelLocation = lectureModelLocation;
        this.roleModelInterceptor = roleModelInterceptor;
        this.academyPathRedirectInterceptor = academyPathRedirectInterceptor;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // A captured filename is resolved relative to the external resource directory.
        // Restrict it to the reviewed archive even if other files exist in that directory.
        registry.addResourceHandler("/models/supertonic-2/{file:supertonic-2-75e6727618a0[.]tar[.]gz}")
                .addResourceLocations(lectureModelLocation);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(roleModelInterceptor);
        registry.addInterceptor(new AcademyBlogCanonicalInterceptor())
                .addPathPatterns("/academies/*/posts", "/academies/*/posts/*");
        // 경로형 /academies/{slug} → handle 있으면 서브도메인 301. 단일 segment만.
        registry.addInterceptor(academyPathRedirectInterceptor).addPathPatterns("/academies/*");
        // NewStart: 홈·로그인만 공개, 나머지 /newstart/** 화면은 회원 전용(비회원은 자체 로그인으로).
        registry.addInterceptor(new NewStartMembersOnlyInterceptor())
                .addPathPatterns("/newstart/**")
                .excludePathPatterns("/newstart", "/newstart/", "/newstart/login");
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        // 2026-11-09: /home은 메인("/")으로 영구 이동(쿼리 유지) — Search Console 표준 URL 중복 해소.
        // 옛 /home 화면은 /old-home에서 그대로 보존한다(sitemap 제외 + noindex, PrivatePageRobotsHeaderWriter).
        registry.addRedirectViewController("/home", "/")
                .setKeepQueryParams(true)
                .setStatusCode(HttpStatus.MOVED_PERMANENTLY);
        view(registry, "/old-home", "public/home");
        // 구 /eduholic → 메인 영구 이동 (북마크/외부 링크 보존)
        registry.addRedirectViewController("/eduholic", "/")
                .setStatusCode(HttpStatus.MOVED_PERMANENTLY);
        registry.addRedirectViewController("/login", "/")
                .setStatusCode(HttpStatus.FOUND);
        registry.addRedirectViewController("/login.html", "/")
                .setStatusCode(HttpStatus.FOUND);
        view(registry, "/register", "auth/register");
        view(registry, "/signin/reset/password", "auth/password_reset_request");
        view(registry, "/account/password-change", "auth/password_change_required");
        view(registry, "/signin/reset/password/confirm", "auth/password_reset_confirm");
        view(registry, "/tutor/academy", "tutor/tutor_academy");
        view(registry, "/tutor/academy/setup", "tutor/tutor_academy_setup");
        view(registry, "/tutor/academy/lessons/editor", "tutor/lesson_product_editor");
        view(registry, "/tutor/academy/videos", "tutor/tutor_academy_videos");
        view(registry, "/tutor/academy/inquiries", "tutor/tutor_academy_inquiries");
        view(registry, "/tutor/lesson/{lessonId}", "tutor/tutor_lesson_detail");
        view(registry, "/tutor/academy/posts", "tutor/tutor_academy_posts");
        view(registry, "/tutor/academy/posts/new", "tutor/tutor_academy_post_editor");
        view(registry, "/tutor/academy/posts/{postId}", "tutor/tutor_academy_post_editor");
        view(registry, "/builder", "tutor/academy_builder");
        // 2026-12-27: 공개 학원 목록은 내렸다(원장 지시). 학원별 주소 /academies/{slug}는 그대로 연다.
        registry.addRedirectViewController("/academies", "/")
                .setStatusCode(HttpStatus.MOVED_PERMANENTLY);
        view(registry, "/academy-posts", "public/academy_posts");
        view(registry, "/community", "public/community");
        view(registry, "/community/posts/new", "public/community_new");
        view(registry, "/community/posts/{postId}", "public/community_post");
        view(registry, "/academies/{slug}", "public/academy_public");
        view(registry, "/analyzes", "public/analyzes");
        view(registry, "/analyzes/{id}", "public/analyze_detail");
        // /wiki, /wiki/originals, /wiki/analysis 는 Cache-Control: no-store 때문에 WikiPageController 가 담당.
        // (업로드 버튼/모달은 role 무관하게 항상 렌더 — 권한은 wiki_admin_upload.js + /api/admin/wiki/** 서버 게이트)
        view(registry, "/wiki/learning", "public/wiki_learning");
        view(registry, "/wiki/learning/{id}", "public/wiki_learning_detail");
        view(registry, "/wiki/board/{boardKey}", "public/wiki_board");
        view(registry, "/wiki/board/{boardKey}/new", "public/wiki_post_new");
        view(registry, "/wiki/posts/{postId}", "public/wiki_post");
        view(registry, "/academies/{slug}/posts", "public/academy_blog_posts");
        view(registry, "/academies/{slug}/posts/{postSlug}", "public/academy_blog_post");
        view(registry, "/lessons", "public/lesson_search");
        view(registry, "/my/profile", "shared/my_profile");

        view(registry, "/stdt_dashboard", "student/stdt_dashboard");
        view(registry, "/tutor_dashboard", "tutor/tutor_dashboard");

        // /conversation/materials, /exam-materials, /study-materials 는 ConversationMaterialsPageController가
        // activeMenu/filter/title 모델을 채워서 같은 conversation_materials 템플릿을 렌더한다.
        view(registry, "/exam_review", "student/exam_review");

        view(registry, "/admin/login", "admin/login");
        view(registry, "/admin/dashboard", "admin/dashboard");
        view(registry, "/admin/hub", "admin/hub");
        view(registry, "/dashboard", "dashboard");
        view(registry, "/dashboard/assistant", "dashboard_assistant");
        view(registry, "/dashboard/info", "dashboard_info");
        // 수업 준비 › 학습지: 목록 / 만들기·고치기(?id=) / 보기·인쇄·배정(?id=)
        view(registry, "/dashboard/worksheets", "dashboard_worksheets");
        view(registry, "/dashboard/worksheets/edit", "dashboard_worksheet_edit");
        view(registry, "/dashboard/worksheets/view", "dashboard_worksheet_view");
        view(registry, "/dashboard/worksheets/library", "dashboard_worksheet_library");
        // 제작 공장: 제작 작업 대기열의 공정 6단계 현황판 + 제작 요청 + 게시
        view(registry, "/dashboard/factory", "dashboard_factory");
        view(registry, "/admin/students", "admin/students");
        view(registry, "/admin/members", "admin/members");
        view(registry, "/admin/coord/approvals", "admin/coord_approvals");
        view(registry, "/admin/analytics", "admin/analytics");
        view(registry, "/admin/account", "admin/account");
        view(registry, "/admin/academies", "admin/academies");
        view(registry, "/admin/analyzes", "admin/analyzes");
        view(registry, "/admin/wiki-originals", "admin/wiki_originals");
        view(registry, "/admin/wiki-analysis", "admin/wiki_analysis");
        view(registry, "/admin/newstart/wiki", "admin/newstart_wiki");
        view(registry, "/admin/newstart/jipijigi", "admin/newstart_jipijigi");
        view(registry, "/admin/lesson-communities", "admin/lesson_communities");
        view(registry, "/admin/landing", "admin/landing");

        // Easy 회계·학생원장 — ADMIN 전용(SecurityConfig hasRole). 학생 상세는
        // /easy/students?id= 쿼리로 같은 템플릿에서 처리한다.
        view(registry, "/easy", "easy/dashboard");
        view(registry, "/easy/transactions", "easy/transactions");
        view(registry, "/easy/students", "easy/students");
        view(registry, "/easy/payments", "easy/payments");
        // 수강료 청구 링크·입금 대조(시험 모드). 스위치(app.payment.enabled)가 꺼져 있으면 화면이 안내만 보여 준다.
        view(registry, "/easy/billing", "easy/billing");
        view(registry, "/easy/card-review", "easy/card_review");
        view(registry, "/easy/reviews", "easy/reviews");
        view(registry, "/easy/evidence", "easy/reviews");
        view(registry, "/easy/accounting", "easy/accounting");
        view(registry, "/easy/connections", "easy/connections");
        view(registry, "/easy/attendance", "easy/attendance");
        view(registry, "/codi/consult", "public/codi_consult");
        view(registry, "/easy/app", "easy/app");
        // F2R 시험 보안 검사대 시연(렌즈 반사 찾기) — ADMIN 전용(/easy/**). 촬영 화면을 저장·전송하지 않는다.
        view(registry, "/easy/exam-security/lens", "easy/exam_security_lens");
        // 시험 감시 모드(원장 2026-12-19) — 코디 앱이 주변 와이파이·블루투스 신호를 읽어 새로 나타난 것만 알린다. 저장·전송 없음.
        view(registry, "/easy/exam-security/watch", "easy/exam_security_watch");

        // 원장용 Easy 대화 장부의 운영 주소. 데이터/변경은 /api/tutor/easy/** 권한 검증을 거친다.
        view(registry, "/ledger", "easy/tutor_agent");
        // 장부 수집(원장 2026-12-24): 직접 로그인해 받은 카드매출 엑셀을 넣는 화면. 일주일에 한 번 코디 알림이 연다.
        view(registry, "/ledger/collect", "easy/ledger_collect");
        // 기존 북마크 호환: 원장 장부의 공식 주소는 /ledger로 단일화한다.
        registry.addRedirectViewController("/tutor/easy", "/ledger")
                .setStatusCode(HttpStatus.MOVED_PERMANENTLY);

        view(registry, "/tutor/lessons/{lessonId}/students", "tutor/lesson_students");
    }

    private void view(ViewControllerRegistry registry, String path, String viewName) {
        registry.addViewController(path).setViewName(viewName);
    }
}
