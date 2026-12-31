package f2r.tutor_solution.private_tutor_solution_back.config;

import f2r.tutor_solution.private_tutor_solution_back.program.Program;
import f2r.tutor_solution.private_tutor_solution_back.program.ProgramIntroController;
import f2r.tutor_solution.private_tutor_solution_back.config.security.ChartAgentTokenFilter;
import f2r.tutor_solution.private_tutor_solution_back.config.security.VisualEditorAgentTokenFilter;
import f2r.tutor_solution.private_tutor_solution_back.config.security.NewstartAgentTokenFilter;
import f2r.tutor_solution.private_tutor_solution_back.config.security.CookieUtil;
import f2r.tutor_solution.private_tutor_solution_back.config.security.EasyCollectorAgentTokenFilter;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtAuthenticationFilter;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtProperties;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.domain.analytics.service.SiteVisitRecordingService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studio.StudioAccessGuard;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.oauth.CookieOAuth2AuthorizationRequestRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.oauth.NaverBillingReauth;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.oauth.NaverOAuth2LoginFailureHandler;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.oauth.NaverOAuth2LoginSuccessHandler;
import f2r.tutor_solution.private_tutor_solution_back.domain.wemade.oauth.WemadeOAuth2LoginSuccessHandler;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.oauth.NaverOAuth2UserService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.social.oauth.NoOpOAuth2AuthorizedClientRepository;
import jakarta.servlet.DispatcherType;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;

@Configuration
@EnableWebSecurity
// PublicSite/WebSecurity properties도 명시 등록: @WebMvcTest 슬라이스(@ConfigurationPropertiesScan 없음)에서
// 이 설정을 import해도 컨텍스트가 뜨도록 한다.
@EnableConfigurationProperties({
    JwtProperties.class,
    PublicSiteProperties.class,
    WebSecurityProperties.class,
    ArchivedRoutesProperties.class
})
public class SecurityConfig {

  private static final String[] PUBLIC_PAGES = {
      "/", "/home", "/eduholic", "/eduholic-midterm-2026.html", "/manual/**", "/faq", "/privacy", "/policies/**", "/register", "/signin/reset/**",
      "/login", "/login.html", "/account/password-change",
      "/auth/naver/start", "/auth/kakao/retry", "/auth/google/**", "/auth/app-login/**",
      "/mcp/oauth/authorize", "/mcp/connections",
      "/learn", "/csat/2027-english", "/csat/2027-english/pdf", "/analyzes/**", "/codi/consult", "/study/**", "/admissions/articles/**",
      "/academies/**", "/subdomain-home", "/academy-posts",
      "/exam", "/exam-analysis", "/exam-security",
      "/exam-service", "/exam-service/guardian", "/exam-service/privacy", "/exam-service/terms"
  };

  private static final Pattern LANDING_VIDEO_ASYNC_PATH =
      Pattern.compile(
          "^/api/admin/landing/videos/[^/]+/(?:stream|thumbnail)$"
              + "|^/api/landing/videos/[^/]+/stream$");

  /**
   * 보안 정책:
   * <ul>
   *   <li>세션 STATELESS — JWT 쿠키 기반이므로 서버 세션 사용 안 함.
   *   <li>CSRF disable — 동일 출처 + SameSite=Lax 쿠키로 충분.
   *   <li>공개 목록 외의 모든 화면은 인증이 필요하다.
   *   <li>API 중 회원가입/로그인/공개 lookup만 public, 나머지는 인증 필요.
   *   <li>{@code /api/admin/**}는 ROLE_ADMIN 필수.
   * </ul>
   */
  @Bean
  public SecurityFilterChain filterChain(
      HttpSecurity http,
      JwtTokenProvider tokenProvider,
      org.springframework.beans.factory.ObjectProvider<LoginRedirectCounts> loginRedirectCounts,
      CookieUtil cookieUtil,
      org.springframework.core.env.Environment environment,
      org.springframework.beans.factory.ObjectProvider<
          f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository> academyRepository,
      org.springframework.beans.factory.ObjectProvider<SiteVisitRecordingService> siteVisitRecordingService,
      org.springframework.beans.factory.ObjectProvider<
          f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AdminSessionValidator> adminSessionValidator,
      PublicSiteProperties publicSiteProperties,
      WebSecurityProperties webSecurityProperties,
      ArchivedRoutesProperties archivedRoutesProperties,
      JwtProperties jwtProperties,
      // NewStart 네이버 로그인 STEP 1. spring.security.oauth2.client.registration.naver가 설정된
      // 프로필(prd만 — application-prd.yaml)에서만 이 빈이 존재한다. ObjectProvider로 지연 조회해
      // local/dev/stg/테스트 슬라이스에서는 oauth2Login을 아예 구성하지 않고 기존과 동일하게 둔다.
      org.springframework.beans.factory.ObjectProvider<ClientRegistrationRepository>
          clientRegistrationRepositoryProvider,
      org.springframework.beans.factory.ObjectProvider<NaverBillingReauth> naverBillingReauthProvider,
      // STEP 2. JPA 레포를 갖고 있어 @WebMvcTest 슬라이스엔 없을 수 있다 — 다른 JPA 의존 빈들과
      // 동일하게 ObjectProvider로 지연 조회한다.
      org.springframework.beans.factory.ObjectProvider<
              f2r.tutor_solution.private_tutor_solution_back.domain.user.social.oauth.NaverAccountResolutionService>
          naverAccountResolutionServiceProvider,
      // NewStart 표시 별명(display nickname) seed용. 역시 JPA 레포 의존이라 동일하게 지연 조회한다
      // (@WebMvcTest 슬라이스에서 없으면 seed를 건너뛸 뿐 로그인 자체는 막지 않는다).
      org.springframework.beans.factory.ObjectProvider<
              f2r.tutor_solution.private_tutor_solution_back.domain.newstart.service.NewStartMemberProfileService>
          newStartMemberProfileServiceProvider,
      // EASY Visible Local Browser Collector agent 전용 Bearer 토큰 필터 의존성. JPA 레포 의존이라
      // 다른 서비스들과 동일하게 ObjectProvider로 지연 조회한다(@WebMvcTest 슬라이스 호환).
      org.springframework.beans.factory.ObjectProvider<
              f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLocalCollectorService>
          easyLocalCollectorServiceProvider,
      // 시각 편집기 AI Agent 전용 Bearer 토큰 필터 의존성(JPA 레포 의존 → ObjectProvider 지연 조회, @WebMvcTest 호환).
      org.springframework.beans.factory.ObjectProvider<
              f2r.tutor_solution.private_tutor_solution_back.domain.academy.proposal.AgentTokenService>
          veAgentTokenServiceProvider,
      // AI AGENT 제작소 진입 가드(UserRepository 의존 → ObjectProvider 지연 조회, @WebMvcTest 호환).
      org.springframework.beans.factory.ObjectProvider<StudioAccessGuard> studioAccessGuardProvider,
      // 학생 앱(/student) 접속 코드 확인(JPA 레포 의존 → ObjectProvider 지연 조회, @WebMvcTest 호환).
      org.springframework.beans.factory.ObjectProvider<
              f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppCodeService>
          studentAppCodeServiceProvider,
      // 카페 감사회원 코디 입장 확인(JPA 레포 의존 → ObjectProvider 지연 조회, @WebMvcTest 호환).
      org.springframework.beans.factory.ObjectProvider<
              f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiMemberGate>
          codiMemberGateProvider) throws Exception {

    // Filter 빈은 서블릿 컨테이너에 자동 등록돼 이중 실행되므로, 필터체인 안에서만 돌도록 여기서 직접 생성한다.
    // AcademyRepository는 ObjectProvider 지연 주입: @WebMvcTest 슬라이스(JPA 레포 없음)에서도 이 설정이 뜨게.
    SubdomainAcademyFilter subdomainAcademyFilter =
        new SubdomainAcademyFilter(academyRepository, publicSiteProperties);
    ArchivedRouteAliasFilter archivedRouteAliasFilter =
        new ArchivedRouteAliasFilter(archivedRoutesProperties);
    JwtAuthenticationFilter jwtAuthenticationFilter =
        new JwtAuthenticationFilter(tokenProvider, cookieUtil, adminSessionValidator);
    // Chart Research Agent 전용 Bearer 토큰 필터. CHART_AGENT_TOKEN 미설정 시 비활성화.
    // 서블릿 자동 등록 이중 실행 방지 + @WebMvcTest 슬라이스 호환을 위해 여기서 직접 생성한다.
    // 테스트에서는 TestPropertySource의 CHART_AGENT_TOKEN 으로 주입된다.
    ChartAgentTokenFilter chartAgentTokenFilter =
        new ChartAgentTokenFilter(environment.getProperty(ChartAgentTokenFilter.ENV_VAR));
    // NewStart 지식 검색 Agent 전용 Bearer 토큰 필터. NEWSTART_AGENT_TOKEN 미설정 시 비활성화.
    // ChartAgentTokenFilter와 동일한 패턴 (서블릿 자동 등록 이중 실행 방지 + @WebMvcTest 호환).
    NewstartAgentTokenFilter newstartAgentTokenFilter =
        new NewstartAgentTokenFilter(environment.getProperty(NewstartAgentTokenFilter.ENV_VAR));
    // EASY Visible Local Browser Collector 전용 Bearer 토큰 필터. 등록된 collector마다 고유 토큰
    // (SHA-256 해시만 DB 저장)이라, ChartAgentTokenFilter와 달리 요청마다 DB 조회로 검증한다.
    EasyCollectorAgentTokenFilter easyCollectorAgentTokenFilter =
        new EasyCollectorAgentTokenFilter(easyLocalCollectorServiceProvider);
    // 시각 편집기 AI Agent 전용 Bearer 토큰 필터. 학원 1개에 바인딩된 토큰(SHA-256 해시만 DB 저장), 좁은 allowlist.
    VisualEditorAgentTokenFilter veAgentTokenFilter =
        new VisualEditorAgentTokenFilter(veAgentTokenServiceProvider);
    // 재원생 앱 로그인 쿠키 필터: 학생 앱 API와 문항 그림에서만 통한다(요청마다 코드가 아직 쓰이는지 DB 확인).
    f2r.tutor_solution.private_tutor_solution_back.config.security.StudentAppTokenFilter studentAppTokenFilter =
        new f2r.tutor_solution.private_tutor_solution_back.config.security.StudentAppTokenFilter(
            tokenProvider, studentAppCodeServiceProvider);
    ArchivedRouteAccessFilter archivedRouteAccessFilter =
        new ArchivedRouteAccessFilter(archivedRoutesProperties);
    OriginWhitelistFilter originWhitelistFilter =
        new OriginWhitelistFilter(webSecurityProperties);
    // Form login is disabled because authentication is handled by /api/auth/login + JWT cookies.
    // Keep a disabled standard anchor in the chain so custom-filter order remains inspectable and
    // deterministic relative to Spring Security's canonical authentication/authorization stages.
    UsernamePasswordAuthenticationFilter usernamePasswordAuthenticationFilter =
        new UsernamePasswordAuthenticationFilter();
    usernamePasswordAuthenticationFilter.setRequiresAuthenticationRequestMatcher(request -> false);
    SiteVisitFilter siteVisitFilter = new SiteVisitFilter(siteVisitRecordingService);
    loginRedirectCounts.ifAvailable(counts -> http.addFilterAfter(
        new LoginRedirectCountFilter(counts),
        org.springframework.security.web.authentication.AnonymousAuthenticationFilter.class));

    http
        .csrf(AbstractHttpConfigurer::disable)
        // STATELESS(JWT)에서는 SessionManagementFilter가 매 요청을 「새 로그인」으로 보고 세션 ID를 바꾼다.
        // 동시에 나간 요청(화면·CSS·JS)이 서로 다른 새 ID를 받아 브라우저 세션 응시(예비고1 등)가 사라지므로
        // 이 체인의 로그인은 세션이 아닌 JWT 쿠키라 세션 고정 보호가 지킬 것이 없다 → 세션 ID를 바꾸지 않는다(2026-12-12).
        .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            .sessionFixation(fixation -> fixation.none()))
        .formLogin(AbstractHttpConfigurer::disable)
        .httpBasic(AbstractHttpConfigurer::disable)
        .headers(headers -> headers.frameOptions(frameOptions -> frameOptions.sameOrigin())
            .addHeaderWriter(new PrivatePageRobotsHeaderWriter()))
        .logout(AbstractHttpConfigurer::disable)
        .exceptionHandling(e -> e
            .defaultAuthenticationEntryPointFor((request, response, ex) -> redirectToLogin(request, response),
                new org.springframework.security.web.util.matcher.OrRequestMatcher(
                    PathPatternRequestMatcher.withDefaults().matcher("/factory/files/{fileId}"),
                    PathPatternRequestMatcher.withDefaults().matcher("/ledger/files/{fileId}")))
            // LMS SSR 화면(/lms/{handle}/**)의 익명 브라우저 요청만 랜딩("/")으로 302한다.
            // 주소창 top-level GET에 빈 401을 주면 사용자가 흰 에러 페이지를 보기 때문이다.
            // 목적지가 "/"인 이유: LMS 보호 화면은 로그인 상태에서만 쓰는 화면이고,
            // 로그아웃도 "/"로 보낸다(static/js/account_menu.js). 비로그인 목적지를 한 곳으로 맞춘다.
            // (/login은 로그인 페이지가 아니다 — 로그인은 공통 모달이다, docs/API.md)
            // ⚠ 명시적 .authenticationEntryPoint(...)를 함께 두면 아래 default 매핑이 전부 무시된다.
            //   ExceptionHandlingConfigurer가 그쪽을 우선하므로 절대 되살리지 말 것.
            // 비로그인 사용자가 로그인 후 원래 화면으로 돌아오도록 원래 경로(returnUrl)를 함께 싣는다.
            .defaultAuthenticationEntryPointFor(
                (request, response, ex) -> redirectToLogin(request, response),
                new AndRequestMatcher(
                    PathPatternRequestMatcher.withDefaults().matcher("/lms/**"),
                    new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
            // 접수 알림 링크는 관리자 로그인 후 해당 접수 화면으로 복귀한다.
            .defaultAuthenticationEntryPointFor(
                (request, response, ex) -> redirectToLogin(request, response),
                new AndRequestMatcher(
                    PathPatternRequestMatcher.withDefaults().matcher("/admin/hub/exam-requests"),
                    new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
            // 홈페이지에서 누른 포인트 화면은 로그인 후 그대로 이어서 연다.
            .defaultAuthenticationEntryPointFor(
                (request, response, ex) -> redirectToLogin(request, response),
                new AndRequestMatcher(
                    new OrRequestMatcher(PathPatternRequestMatcher.withDefaults().matcher("/points"),
                        PathPatternRequestMatcher.withDefaults().matcher("/library"),
                        PathPatternRequestMatcher.withDefaults().matcher("/library/pick"),
                        PathPatternRequestMatcher.withDefaults().matcher("/admin/points")),
                    new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
            // AI가 알려 준 승인 링크도 로그인 후 같은 승인 화면으로 복귀한다.
            .defaultAuthenticationEntryPointFor(
                (request, response, ex) -> redirectToLogin(request, response),
                new AndRequestMatcher(
                    new OrRequestMatcher(PathPatternRequestMatcher.withDefaults().matcher("/admin/coord/approvals"),
                        PathPatternRequestMatcher.withDefaults().matcher("/admin/google-login-setup")),
                    new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
            // 대화형 학습의 강사 전용 화면도 raw 401 대신 같은 로그인 안내(원래 경로 복귀)로 보낸다. API(/api/**)는 영향 없음.
            .defaultAuthenticationEntryPointFor(
                (request, response, ex) -> redirectToLogin(request, response),
                new AndRequestMatcher(
                    new OrRequestMatcher(
                        PathPatternRequestMatcher.withDefaults().matcher("/conversation/chat"),
                        PathPatternRequestMatcher.withDefaults().matcher("/tutor/conversation_dashboard"),
                        PathPatternRequestMatcher.withDefaults().matcher("/tutor/conversation/**"),
                        PathPatternRequestMatcher.withDefaults().matcher("/tutor/conversations/**")),
                    new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
            // Wiki 자료 화면은 기존 회원 정책을 유지한다.
            // 원래 내부 경로를 안전하게 URL-encode해 랜딩 로그인 모달로 전달한다.
            .defaultAuthenticationEntryPointFor(
                (request, response, ex) -> {
                  String target = request.getRequestURI();
                  if (request.getQueryString() != null) target += "?" + request.getQueryString();
                  response.sendRedirect("/?login=required&returnUrl="
                      + java.net.URLEncoder.encode(target, java.nio.charset.StandardCharsets.UTF_8));
                },
                new AndRequestMatcher(
                    PathPatternRequestMatcher.withDefaults().matcher("/wiki/**"),
                    new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
            // Problem Generator 하위 화면은 목적지를 "/"로 유지하되(비로그인 목적지 통일) 이유와 원래 경로를 실어 보낸다.
            // 랜딩(static/js/landing_buildit.js)이 이 값을 읽어 안내 + 공통 로그인 모달을 열고, 로그인 후 원래 화면으로 복귀시킨다.
            .defaultAuthenticationEntryPointFor(
                (request, response, ex) -> redirectToLogin(request, response),
                new AndRequestMatcher(
                    PathPatternRequestMatcher.withDefaults().matcher("/problem-generator/**"),
                    new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
            // 문법 문제은행 독립 화면(/grammar-items)도 비회원 브라우저 요청을 raw 401 대신
            // 공통 로그인 안내로 보낸다. 로그인 후 returnUrl=/grammar-items로 복귀한다(landing_buildit.js 처리).
            .defaultAuthenticationEntryPointFor(
                (request, response, ex) -> redirectToLogin(request, response),
                new AndRequestMatcher(
                    new OrRequestMatcher(
                        PathPatternRequestMatcher.withDefaults().matcher("/grammar-items"),
                        PathPatternRequestMatcher.withDefaults().matcher("/grammar-items/**")),
                    new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
            // TESTPREP 보호 화면(/testprep/**)은 익명 브라우저 요청에 raw 401을 주지 않고, 공개 첫 페이지(/testprep)로 보내
            // 로그인 안내를 띄운다. 로그인 후 원래 화면으로 돌아오도록 returnUrl(내부 /testprep 경로)을 함께 싣는다.
            // JSON API(/api/testprep/**)는 TEXT_HTML이 아니라 아래 AnyRequestMatcher의 401 계약을 유지한다.
            .defaultAuthenticationEntryPointFor(
                (request, response, ex) -> {
                  String target = request.getRequestURI();
                  if (request.getQueryString() != null) target += "?" + request.getQueryString();
                  response.sendRedirect("/testprep?login=required&returnUrl="
                      + java.net.URLEncoder.encode(target, java.nio.charset.StandardCharsets.UTF_8));
                },
                new AndRequestMatcher(
                    PathPatternRequestMatcher.withDefaults().matcher("/testprep/**"),
                    new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
            // 내신 실전 연습(/naesintest/**)도 같은 방식: 익명 브라우저 요청은 공개 첫 화면으로 보내 로그인 안내를 띄운다.
            .defaultAuthenticationEntryPointFor(
                (request, response, ex) -> {
                  String target = request.getRequestURI();
                  if (request.getQueryString() != null) target += "?" + request.getQueryString();
                  String listPath = request.getRequestURI().startsWith("/naesintest/pre-high/")
                      ? "/naesintest/pre-high" : "/naesintest";
                  response.sendRedirect(listPath + "?login=required&returnUrl="
                      + java.net.URLEncoder.encode(target, java.nio.charset.StandardCharsets.UTF_8));
                },
                new AndRequestMatcher(
                    PathPatternRequestMatcher.withDefaults().matcher("/naesintest/**"),
                    new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
            // CHOONGGI Creator SSR(/choonggi/admin/**)도 익명 브라우저 요청에 raw 401을 주지 않는다 —
            // Wiki와 동일한 returnUrl 패턴(landing_buildit.js가 처리, /api/admin/choonggi/** JSON API는
            // TEXT_HTML이 아니므로 영향 없음 — 그대로 401).
            .defaultAuthenticationEntryPointFor(
                (request, response, ex) -> {
                  String target = request.getRequestURI();
                  if (request.getQueryString() != null) target += "?" + request.getQueryString();
                  response.sendRedirect("/?login=required&returnUrl="
                      + java.net.URLEncoder.encode(target, java.nio.charset.StandardCharsets.UTF_8));
                },
                new AndRequestMatcher(
                    new OrRequestMatcher(
                        PathPatternRequestMatcher.withDefaults().matcher("/choonggi/admin"),
                        PathPatternRequestMatcher.withDefaults().matcher("/choonggi/admin/**")),
                    new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
            // BuildIt 대시보드(/dashboard)·입시상담 작업 화면은 비회원 브라우저에 raw 401을 주지 않고
            // 원래 경로를 싣고 로그인 안내로 보낸다. JSON API(/api/dashboard/**)는 TEXT_HTML이 아니므로 401 계약 유지.
            .defaultAuthenticationEntryPointFor(
                (request, response, ex) -> redirectToLogin(request, response),
                new AndRequestMatcher(
                    new OrRequestMatcher(
                        PathPatternRequestMatcher.withDefaults().matcher("/dashboard"),
                        PathPatternRequestMatcher.withDefaults().matcher("/dashboard/assistant"),
                        PathPatternRequestMatcher.withDefaults().matcher("/codi"),
                        PathPatternRequestMatcher.withDefaults().matcher("/codi/setup"),
                        PathPatternRequestMatcher.withDefaults().matcher("/dashboard/info"),
                        PathPatternRequestMatcher.withDefaults().matcher("/dashboard/parent-notices"),
                        PathPatternRequestMatcher.withDefaults().matcher("/dashboard/hit-reports"),
                        PathPatternRequestMatcher.withDefaults().matcher("/dashboard/hit-reports/*"),
                        PathPatternRequestMatcher.withDefaults().matcher("/dashboard/student-invites/*"),
                        PathPatternRequestMatcher.withDefaults().matcher("/dashboard/exam-results"),
                        PathPatternRequestMatcher.withDefaults().matcher("/dashboard/exam-assignments"),
                        PathPatternRequestMatcher.withDefaults().matcher("/dashboard/practice"),
                        PathPatternRequestMatcher.withDefaults().matcher("/dashboard/worksheets"),
                        PathPatternRequestMatcher.withDefaults().matcher("/dashboard/worksheets/**"),
                        PathPatternRequestMatcher.withDefaults().matcher("/dashboard/factory"),
                        PathPatternRequestMatcher.withDefaults().matcher("/admissions/workspace"),
                        PathPatternRequestMatcher.withDefaults().matcher("/help/academycraft/**"),
                        PathPatternRequestMatcher.withDefaults().matcher("/help/academycraft"),
                        PathPatternRequestMatcher.withDefaults().matcher("/ai-agent-studio"),
                        PathPatternRequestMatcher.withDefaults().matcher("/studio-projects"),
                        PathPatternRequestMatcher.withDefaults().matcher("/naesin-production-studio"),
                        PathPatternRequestMatcher.withDefaults().matcher("/naesin-wiki/published")),
                    new MediaTypeRequestMatcher(MediaType.TEXT_HTML)))
            .defaultAuthenticationEntryPointFor(
                (request, response, ex) -> response.sendRedirect("/codi/consult"),
                PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, "/admissions/guide"))
            .defaultAuthenticationEntryPointFor(
                (request, response, ex) -> redirectToLogin(request, response), SecurityConfig::isPageNavigation)
            // API와 브라우저 페이지 이동 이외의 요청은 401을 유지한다.
            .defaultAuthenticationEntryPointFor(
                new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED), AnyRequestMatcher.INSTANCE)
            .accessDeniedHandler(conversationChatAccessDeniedHandler()))
        .authorizeHttpRequests(auth -> auth
            // StreamingResponseBody 완료 redispatch만 허용한다. 최초 REQUEST 인가 정책은 그대로 적용된다.
            .requestMatchers(request ->
                request.getDispatcherType() == DispatcherType.ASYNC
                    && LANDING_VIDEO_ASYNC_PATH.matcher(request.getServletPath()).matches())
            .permitAll()
            .requestMatchers("/conversation/chat", "/conversation/chat.html")
            .hasAnyRole("ADMIN", "TUTOR")
            .requestMatchers("/tutor/conversation_dashboard", "/tutor/conversation/dashboard", "/tutor/conversation/chat", "/tutor/conversation/chat.html", "/tutor/conversation/materials", "/tutor/conversation/materials.html", "/tutor/conversations/**")
            .hasRole("TUTOR")
            // 로그인 폼과 인가 처리기가 직접 forward하는 안내 화면.
            .requestMatchers(HttpMethod.GET, "/admin/login").permitAll()
            .requestMatchers(request -> request.getDispatcherType() == DispatcherType.FORWARD
                && (request.getAttribute(ProgramIntroController.PROGRAM_ATTRIBUTE) != null
                    || request.getAttribute(ProgramIntroController.NOTICE_MESSAGE_ATTRIBUTE) != null)
                && ("/program/intro".equals(request.getServletPath())
                    || "/program/notice".equals(request.getServletPath()))).permitAll()
            // 승인 화면은 원장(TUTOR)도 자기 초안만 연다(2026-12-19, 코디 앱 계정이 AI가 준 승인 링크에서 403). 본인·학원·종류 검사는 CoordinatorService.own.
            .requestMatchers("/admin/coord/approvals", "/api/admin/coord/jobs", "/api/admin/coord/jobs/**").hasAnyRole("ADMIN", "TUTOR")
            .requestMatchers("/admin/**", "/old-home", "/tutor_dashboard", "/stdt_dashboard", "/conversation/**", "/exam_review",
                "/wiki", "/wiki/", "/chart/**", "/community/**", "/lessons",
                "/program/intro", "/program/notice", "/admissions/guide").hasRole("ADMIN")
            .requestMatchers("/builder", "/builder/entry", "/tutor/academy/**", "/tutor/lesson/**", "/tutor/lessons/**",
                "/academycraft/**", "/academy/enrolled-approvals").hasAnyRole("ADMIN", "TUTOR")
            // 원장용 Easy 대화 장부 SSR. /tutor/easy는 /ledger 호환 리다이렉트이며,
            // API도 /api/tutor/easy/**에서 별도 TUTOR·사업체 권한을 검증한다.
            .requestMatchers(HttpMethod.GET, "/ledger/files/{fileId}").authenticated()
            .requestMatchers(HttpMethod.HEAD, "/ledger/files/{fileId}").authenticated()
            .requestMatchers("/ledger", "/ledger/**", "/tutor/easy", "/tutor/easy/**").hasAnyRole("ADMIN", "TUTOR")
            // BuildIt 통합 대시보드 — ADMIN·TUTOR 공용. 데이터는 /api/dashboard/** 에서 역할별 권한 검증.
            // 코디 첫 화면: 원장·관리자, 그리고 카페 감사회원(전자책 구매 회원, 원장 지시 2026-12-22)은 개인 비서로.
            .requestMatchers("/codi").access((authentication, context) -> {
              var user = authentication.get();
              boolean staff = user != null && user.getAuthorities().stream()
                  .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_TUTOR".equals(a.getAuthority()));
              var gate = staff || user == null ? null : codiMemberGateProvider.getIfAvailable();
              return new AuthorizationDecision(staff || gate != null && gate.allows(user.getPrincipal()));
            })
            .requestMatchers("/dashboard", "/dashboard/assistant", "/codi/setup", "/api/dashboard/codi-setup/**", "/dashboard/info", "/api/academy-home/**", "/admissions/workspace", "/api/dashboard/admissions/**", "/api/dashboard/assistant/v1/**", "/api/dashboard/widgets", "/api/dashboard/businesses").hasAnyRole("ADMIN", "TUTOR")
            .requestMatchers("/dashboard/student-invites/*").hasAnyRole("ADMIN", "TUTOR")
            .requestMatchers("/dashboard/parent-notices", "/api/dashboard/parent-notices").hasAnyRole("ADMIN", "TUTOR")
            .requestMatchers("/api/dashboard/hit-reports", "/api/dashboard/hit-reports/**").hasAnyRole("ADMIN", "TUTOR")
            .requestMatchers(HttpMethod.GET, "/hit-reports/share/*", "/parent-notices/read/*").permitAll()
            // 비서 전용 글쓰기 링크: 추측 불가 토큰 주소만(토큰이 곧 권한, 컨트롤러가 회수·만료·폼 값 검사).
            .requestMatchers(HttpMethod.GET, "/r/*").permitAll()
            .requestMatchers(HttpMethod.POST, "/r/*").permitAll()
            // 링크를 읽는 비서(웹 읽기 도구)는 HEAD를 먼저 보내기도 한다: 로그인으로 돌리면 「페이지를 열지 못함」(에이닷올, 2026-12-15).
            .requestMatchers(HttpMethod.HEAD, "/r/*").permitAll()
            // 비서방 문서 내려받기: 링크 토큰 또는 한 시간짜리 서명 주소(컨트롤러가 회수·만료·방·파일 종류 검사).
            .requestMatchers(HttpMethod.GET, "/r/*/files/*", "/r/file/*").permitAll()
            .requestMatchers(HttpMethod.HEAD, "/r/*/files/*", "/r/file/*").permitAll()
            .requestMatchers(HttpMethod.GET, "/r/phone/setup/*", "/r/phone/*").permitAll()
            .requestMatchers(HttpMethod.POST, "/r/phone/setup/*", "/r/phone/*").permitAll()
            // 재원생 앱 '새 응시 기록': 원장과 원장이 지정한 강사만(지정 여부는 컨트롤러가 확인).
            .requestMatchers("/dashboard/exam-results", "/dashboard/exam-assignments", "/api/exam-results", "/api/exam-results/**").hasAnyRole("ADMIN", "TUTOR")
            // 수업 준비 › 학습지 화면 — 원장·관리자. 데이터는 /api/tutor/easy/worksheets(사업체 권한), 배정은 /api/admin/easy/worksheets(ADMIN).
            .requestMatchers("/dashboard/worksheets", "/dashboard/worksheets/**").hasAnyRole("ADMIN", "TUTOR")
            // 제작 공장(Claude와 함께 문제 제작) 화면 — 틀은 원장·관리자, 데이터는 /api/admin/coord/factory(ADMIN, 본인 작업만).
            .requestMatchers("/dashboard/**").hasAnyRole("ADMIN", "TUTOR")
            .requestMatchers(HttpMethod.GET, "/mcp/inbox/files/*").permitAll()
            .requestMatchers("/codi/inbox/**").hasAnyRole("ADMIN","TUTOR")
            // 코디 금고: 원장 화면·API는 ADMIN·TUTOR(학원은 컨트롤러가 CodiAppAccess로 고정).
            .requestMatchers("/codi/settings", "/api/codi/vault", "/api/codi/vault/**").hasAnyRole("ADMIN", "TUTOR")
            // 학원 PC 워커는 로그인 대신 금고 PC 열쇠(Bearer cv_…)를 컨트롤러가 검사한다.
            .requestMatchers("/api/codi-vault-worker/**").permitAll()
            // 내 폰 연결: 휴대폰(Portal)은 로그인 대신 내 폰 연결 열쇠(Bearer f2rp_…)를 handshake에서 검사한다.
            // 화면·API는 로그인한 코디 사용자 누구나(자기 휴대폰만). 관리자 전체 스위치는 아래 /api/admin/**.
            .requestMatchers("/ws/phone-portal").permitAll()
            // 코디 도우미 APK·판 정보 공개 내려받기(원장 결정 2026-12-13: 코디가 승인 후 F2R 홈페이지에서 받아 설치). 읽기만 연다.
            .requestMatchers(HttpMethod.GET, "/download/codi-helper.apk", "/download/codi-helper.json").permitAll()
            .requestMatchers(HttpMethod.HEAD, "/download/codi-helper.apk", "/download/codi-helper.json").permitAll()
            // 코디 앱(코디 손 포함) 공개 내려받기 화면과 설치 파일(원장 지시 2026-12-22: 플레이에 못 올리는 기능은 F2R에서 받는다).
            .requestMatchers(HttpMethod.GET, "/download/codi", "/download/codi.apk", "/download/codi-pc", "/download/codi-pc.zip", "/download/newstart", "/download/newstart.apk", "/download/newstart-hands", "/download/newstart-hands.apk").permitAll()
            .requestMatchers(HttpMethod.HEAD, "/download/codi", "/download/codi.apk", "/download/codi-pc", "/download/codi-pc.zip", "/download/newstart", "/download/newstart.apk", "/download/newstart-hands", "/download/newstart-hands.apk").permitAll()
            .requestMatchers("/codi/phone", "/api/codi/phone", "/api/codi/phone/**").authenticated()
            // PC 코디: 연결 확인 화면은 관리자만(첫 판). 두뇌 통로는 로그인 쿠키 대신 PC 코디 열쇠(Bearer)를 컨트롤러가 검사한다.
            .requestMatchers("/codi/pc", "/api/codi/pc/**").hasRole("ADMIN")
            .requestMatchers(HttpMethod.POST, "/api/pc-hand/token", "/api/pc-hand/v1/messages", "/api/pc-hand/dictation",
                "/api/pc-hand/memory/recall", "/api/pc-hand/memory/turns", "/api/pc-hand/memory/notes",
                "/api/pc-hand/share/next", "/api/pc-hand/share/answer").permitAll()
            .requestMatchers(HttpMethod.GET, "/api/pc-hand/memory/turns").permitAll()
            .requestMatchers(HttpMethod.POST, "/api/codi-worker/report").permitAll() // 작업 열쇠(f2rj_)로 직접 확인
            // 카톡 결제 청구 결제 알림(연결 회사가 로그인 없이 부름). 컨트롤러가 스위치·연결 코드를 확인하고 아니면 404.
            .requestMatchers(HttpMethod.POST, "/api/pay/talkpay/*/callback").permitAll()
            .requestMatchers(HttpMethod.GET, "/codi/study-packs/**").hasAnyRole("ADMIN", "TUTOR")
            .requestMatchers(HttpMethod.GET, "/factory/files/{fileId}").authenticated()
            .requestMatchers(HttpMethod.HEAD, "/factory/files/{fileId}").authenticated()
            // 대시보드 캐릭터 영상·이미지(비공개 폴더) — 로그인한 ADMIN·TUTOR만. 공개 정적 경로로 두지 않는다.
            // 자료 묶음 설치는 ADMIN만(같은 출처 확인은 컨트롤러). 읽기 규칙보다 위에 둔다(first-match-wins).
            .requestMatchers(HttpMethod.POST, "/api/dashboard/agent-media/package").hasRole("ADMIN")
            .requestMatchers("/api/dashboard/agent-media", "/api/dashboard/agent-media/**", "/dashboard/agent-media/**").hasAnyRole("ADMIN", "TUTOR")
            // 홈페이지 공개 캐릭터 자료 — app.agent-media.public-agents에 적은 캐릭터만 응답한다(기본 없음 → 빈 목록·404).
            .requestMatchers(HttpMethod.GET, "/api/agent-media/public", "/agent-media/public/**").permitAll()
            // AcademyCraft 도움말(SSR)·도움말 AI 비서(읽기 전용) — ADMIN·TUTOR 전용.
            .requestMatchers("/help/academycraft", "/help/academycraft/**", "/api/help/academycraft/**").hasAnyRole("ADMIN", "TUTOR")
            .requestMatchers(HttpMethod.GET, "/easy/records").hasAnyRole("ADMIN", "TUTOR")
            // Easy 회계·학생원장 SSR 화면 — ADMIN 전용. 데이터는 /api/admin/easy/** (ROLE_ADMIN).
            .requestMatchers("/easy/attendance/notice/*").hasAnyRole("TUTOR", "ADMIN")
            .requestMatchers("/easy/billing/send/*", "/easy/billing/demo/*",
                "/easy/billing/talkpay-demo/*", "/easy/billing/talkpay-demo/*/pay").hasAnyRole("TUTOR", "ADMIN")
            .requestMatchers("/easy/student").permitAll()  // 섞어 친 학생 앱 주소 → /student
            .requestMatchers("/easy", "/easy/**").hasRole("ADMIN")
            // CHOONGGI Creator SSR — ADMIN or the scoped CHOONGGI CREATOR role only; public vlog
            // routes remain unchanged. CREATOR is NOT global admin — it unlocks only this SSR
            // screen and /api/admin/choonggi/** (matched separately below, before the generic
            // /api/admin/** ADMIN-only catch-all — first-match-wins per this file's convention).
            .requestMatchers("/choonggi/admin", "/choonggi/admin/**").hasAnyRole("ADMIN", "CREATOR")
            // GPU 작업자 API는 로그인 대신 Bearer 작업자 토큰(SNS_WORKER_TOKEN)을 컨트롤러에서 검사한다.
            .requestMatchers(HttpMethod.POST, "/api/codi-demo-worker/screens/*/frames/*").permitAll()
            .requestMatchers("/codi/work-screen/**", "/api/dashboard/codi-agent/work-screen/**",
                "/api/dashboard/codi-agent/catalog", "/api/dashboard/codi-agent/catalog/**",
                "/codi/memories", "/api/dashboard/codi-agent/memories", "/api/dashboard/codi-agent/memories/**",
                "/api/dashboard/codi-agent/assistant-rooms", "/api/dashboard/codi-agent/assistant-rooms/**",
                "/codi/contacts", "/api/dashboard/codi-agent/contacts/match", "/api/dashboard/codi-agent/contacts/discoverable", "/api/dashboard/codi-agent/invite",
                "/codi/voice-lab", "/codi/voice-lab/**", "/api/dashboard/codi-agent/voice-lab/**").hasAnyRole("ADMIN", "TUTOR")
            .requestMatchers("/api/sns/worker/**").permitAll()
            // 인스타그램 서버가 image_url로 가져가는 게시물 이미지 — 추측 불가 토큰 주소만, GET만.
            .requestMatchers(HttpMethod.GET, "/api/sns/media/**").permitAll()
            .requestMatchers(HttpMethod.HEAD, "/api/sns/media/**").permitAll()
            .requestMatchers("/designcraft", "/designcraft/**").hasAnyRole("TUTOR", "ADMIN")

            // ── 학원 LMS SSR 화면 ──────────────────────────────────────────
            // ⚠ 패턴은 "정규화된 로컬 형태"(/lms/{handle}/...) 한 벌만 쓴다.
            //   prd의 {handle}.{base-domain}/lms/... 는 SubdomainAcademyFilter가 인가 이전에
            //   이 형태로 rewrite하므로, prd 형태를 중복 등록하면 죽은 줄이 된다.
            // ⚠ 매처 순서 고정 — first-match-wins라 좁은 것부터 넓은 것 순.
            //   slug/handle 단위 소유권은 SecurityConfig가 표현할 수 없다(role만 가능).
            //   실제 owner 검증은 AcademyLmsManagePageController가 담당한다.
            .requestMatchers(
                "/lms/*/manage",
                "/lms/*/contents",
                "/lms/*/midterm-live")
            .hasRole("TUTOR")
            .requestMatchers(
                "/lms/*/cart",
                "/lms/*/checkout",
                "/lms/*/my",
                "/lms/*/lecture/*")
            .authenticated()
            .requestMatchers(
                "/lms/*",
                "/lms/*/courses/*")
            .permitAll()

            // ── Problem Generator SSR 화면 ─────────────────────────────────
            // BuildIt Wiki MCP 서버: 외부 MCP client(Claude/GPT 등)는 브라우저 로그인
            // 세션이 없으므로 아래 /problem-generator/** 규칙(hasAnyRole)에 걸리면 절대
            // 접근할 수 없다. 실제 인증은 FastAPI 쪽 mcp_server.py의 Bearer 토큰
            // 미들웨어가 전담하므로, 이 경로만 Spring 레벨에서는 permitAll로 열어둔다.
            // ⚠ 반드시 아래 넓은 /problem-generator/** 규칙보다 먼저 와야 한다(좁은 것 우선).
            .requestMatchers("/problem-generator/wiki/api/mcp/**")
            .permitAll()
            // 학생이 읽는 Wiki 문항과 학생용 변형 문제 제작은 회원 기능이다.
            .requestMatchers(HttpMethod.GET, "/problem-generator/wiki/api/questions")
            .hasAnyRole("STUDENT", "TUTOR", "ADMIN")
            .requestMatchers(HttpMethod.POST, "/problem-generator/wiki/api/ai/complete")
            .hasAnyRole("STUDENT", "TUTOR", "ADMIN")
            .requestMatchers("/problem-generator/**").hasAnyRole("TUTOR", "ADMIN")
            // 문법 문제은행 독립 페이지 /grammar-items — 정적 자산(JS/CSS)만 공개하고, 페이지 진입은 로그인 필수로 둔다.
            // 어떤 역할이 접근 가능한지는 SecurityConfig의 role 매처로 표현할 수 없다(ADMIN + 특정 운영 계정 modu).
            // 실제 인가는 GrammarItemsPageController·GrammarBankAccessGuard가 서버에서 판정해 권한 없으면 403, API도 동일 가드.
            .requestMatchers("/grammar-items/assets/**").permitAll()
            .requestMatchers("/grammar-items", "/grammar-items/", "/grammar-items/**").hasAnyRole("ADMIN", "TUTOR")
            // 기출분석: 소개 화면은 공개, 분석 API는 로그인한 STUDENT/TUTOR/ADMIN 전용.
            .requestMatchers(HttpMethod.GET, "/exam-analysis")
            .permitAll()
            .requestMatchers("/api/exam-insight/**")
            .hasAnyRole("STUDENT", "TUTOR", "ADMIN")
            // TESTPREP 첫 페이지(/testprep)와 SAT·AP 첫 화면(/testprep/sat, 시험 정보), 처음부터(/testprep/sat/start)는 비회원 공개. ⚠ 아래 /testprep/** 규칙보다 먼저 와야 한다.
            .requestMatchers("/testprep", "/testprep/sat", "/testprep/sat/start")
            .permitAll()
            // TESTPREP 하위 화면 SSR(시험·응시·성적·오답·학습)은 로그인 회원 전용(catch-all permitAll보다 위에서 닫는다).
            // JSON API는 이미 아래 /api/** 인증 규칙으로 막혀 있고, 페이지 정적 자산(/css,/js)은 별도 permitAll.
            // /home은 공용 소개 페이지로 이동한다.
            // TOEIC·SAT 문항 그림은 재원생 앱 코드 로그인(STUDENT_APP)도 연다(앱에 TOEIC·SAT 회차 배정, 2026-11-24).
            .requestMatchers("/testprep/img/**")
            .hasAnyRole("STUDENT", "TUTOR", "ADMIN", "STUDENT_APP")
            .requestMatchers("/testprep/**")
            .hasAnyRole("STUDENT", "TUTOR", "ADMIN")
            // 내신 실전 연습: 학교 고르기·학교별 회차 목록은 공개, 응시·결과 화면과 문항 그림(/naesin/**)은 로그인 회원 전용.
            .requestMatchers("/naesintest", "/naesintest/school/**", "/naesintest/pre-high")
            .permitAll()
            // 재원생 앱(2026-11-21): 화면은 빈 틀이라 공개(코드 로그인 칸이 뜬다). 데이터 API는 코드로 로그인한 학생만.
            .requestMatchers("/student", "/teacher", "/teacher/attendance", "/teacher/tuition", "/teacher/staff", "/teacher/students", "/teacher/academy", "/teacher/support", "/codi/in", "/naesintest/app", "/naesintest/app/**").permitAll()
            .requestMatchers(HttpMethod.GET, "/i/*").permitAll()  // 코디 나만의 초대 링크
            .requestMatchers("/j/*").permitAll()  // 학생 초대 링크(신청은 로그인한 회원만, AcademyStudentController)
            .requestMatchers("/t/*").permitAll()  // 선생님 초대 링크(받기는 로그인한 회원만, AcademyStaffController)
            .requestMatchers(HttpMethod.GET, "/s/*").permitAll()
            .requestMatchers(HttpMethod.HEAD, "/s/*").permitAll()
            .requestMatchers(HttpMethod.POST, "/s/*").permitAll()
            .requestMatchers(HttpMethod.POST, "/api/naesintest/app/login", "/api/naesintest/app/logout").permitAll()
            .requestMatchers("/api/naesintest/app/**").hasRole("STUDENT_APP")
            // 문항 그림은 재원생 앱 학생도 연다(회차 잠금은 NaesinImageAccessFilter가 그대로 확인).
            .requestMatchers("/naesin/**").hasAnyRole("STUDENT", "TUTOR", "ADMIN", "STUDENT_APP")
            .requestMatchers("/naesintest/**", "/api/naesintest/pre-high/**")
            .hasAnyRole("STUDENT", "TUTOR", "ADMIN")
            // 위 패턴에 걸리지 않는 LMS 하위 신규 경로는 fail-closed(최소 인증).
            // LMS 하위 주소는 기존 인증 규칙을 적용한다.
            .requestMatchers("/lms/**").authenticated()

            // Wiki 자료·문항·Thread 화면은 로그인 회원 전용이다.
            .requestMatchers(request -> request.getRequestURI().startsWith("/wiki/"))
            .authenticated()

            // NewStart의 회원 전용 화면과 Wemade·CHOONGGI 화면은 각 서비스의 기존 가드를 따른다.
            .requestMatchers("/newstart/**", "/wemade", "/wemade/login",
                "/wemade/china/disclosures/*", "/wemade/china/news/*", "/choonggi/**").permitAll()

            // 이름을 지정한 공개 화면만 열어 둔다. 시험 접수의 로그인·활성 여부는 기존 컨트롤러가 처리한다.
            .requestMatchers(HttpMethod.GET, PUBLIC_PAGES).permitAll()
            .requestMatchers(HttpMethod.HEAD, PUBLIC_PAGES).permitAll()
            .requestMatchers(HttpMethod.POST, "/auth/google/**", "/mcp/oauth/authorize",
                "/mcp/inbox/uploads", "/mcp/assistant-room/uploads", "/internal/codi-inbox/mail", "/internal/elevenlabs/post-call", "/mcp/studio/files", "/mcp/studio/uploads", "/mcp/factory/uploads", "/mcp/csat-bank/items", "/mcp/csat-bank/variants", "/mcp/csat-bank/audio", "/mcp/csat-bank/exam-materials", "/mcp/csat-bank/exam-originals", "/mcp/csat-bank/wiki-materials", "/mcp/csat-bank/cross-review", "/mcp/csat-bank/school-orders/*/results", "/mcp/csat-bank/library", "/mcp/csat-bank/library/*/remove", "/mcp/csat-bank/library/*/hwpx", "/mcp/csat-bank/exam-materials/*/remove", "/mcp/csat-bank/passages", "/mcp/csat-bank/clips/*", "/mcp/csat-bank/picks", "/mcp/csat-bank/picks/*/visible").permitAll()
            .requestMatchers(HttpMethod.GET, "/mcp/csat-bank/library", "/mcp/csat-bank/school-orders", "/mcp/csat-bank/school-orders/files/*", "/mcp/csat-bank/wiki-materials/*").permitAll()
            .requestMatchers("/pay/{token}/**", "/error", "/actuator/health",
                "/sitemap.xml", "/robots.txt", "/llms.txt", "/css/**", "/js/**", "/img/**", "/images/**", "/fonts/**",
                "/vendor/**", "/video/**",
                "/favicon.ico", "/favicon.svg", "/manifest.json", "/manifest-student.json", "/manifest-teacher.json", "/manifest-member.json", "/manifest-student-member.json",
                "/sw.js", "/offline.html").permitAll()

            // 인증 관련 public API
            .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
            // NewStart 자체 ID/PW 가입(공개, 사용자 승인 2026-10-01). 가입 즉시 로그인 쿠키 발급. 로그인은 위 /api/auth/login 재사용.
            // NewStart 자체 ID/PW 가입(공개, 사용자 승인 2026-10-01). 가입 즉시 로그인 쿠키 발급. 로그인은 위 /api/auth/login 재사용.
            .requestMatchers(HttpMethod.POST, "/api/newstart/auth/signup").permitAll()
            // 위메이드 ID/PW 가입(공개, 2026-10-06). 네이버 ID를 회원 ID로 사용 + 사이트 전용 비밀번호.
            // 가입 즉시 로그인 쿠키 발급. 로그인은 위 /api/auth/login 재사용. 네이버 OAuth는 사용하지 않는다.
            .requestMatchers(HttpMethod.POST, "/api/wemade/auth/signup").permitAll()
            .requestMatchers(HttpMethod.POST, "/api/auth/logout").permitAll()  // 빈 쿠키 덮는 건 인증 무관
            .requestMatchers(HttpMethod.POST, "/api/auth/login-id/find").permitAll()
            .requestMatchers(HttpMethod.POST, "/api/auth/password-reset/request").permitAll()
            .requestMatchers(HttpMethod.POST, "/api/auth/password-reset/confirm").permitAll()
            .requestMatchers(HttpMethod.POST, "/api/auth/admin/password-change").permitAll()  // 운영 ADMIN 전용 변경(서버가 대상·현재비번 검증)
            .requestMatchers(HttpMethod.POST, "/api/users/students").permitAll()  // 회원가입
            .requestMatchers(HttpMethod.POST, "/api/users/tutors").permitAll()  // 강사 회원가입
            .requestMatchers(HttpMethod.GET, "/api/users/check-login-id").permitAll()  // 아이디 중복 확인
            .requestMatchers(HttpMethod.GET, "/api/subjects").permitAll()  // 과목 마스터 lookup
            .requestMatchers(HttpMethod.GET, "/api/academies").permitAll()  // 공개 Academy 목록
            // 2026-11-09: 중간고사 캠페인 학습지 미리보기(학교 프린트 본문)는 로그인 회원만 — 아래 GET permitAll보다 먼저 둔다.
            .requestMatchers(HttpMethod.GET, "/api/academies/*/midterm-campaign/wiki-sources/*/preview").authenticated()
            .requestMatchers(HttpMethod.GET, "/api/academies/**").permitAll()  // 공개 Academy 조회/이미지
            .requestMatchers(HttpMethod.HEAD, "/api/academies/**").permitAll()  // 공개 영상 메타데이터
            .requestMatchers(HttpMethod.POST, "/api/analytics/events").permitAll()  // 공개 이벤트 수집(허용 목록·속도 제한·쿠키 필요)
            .requestMatchers(HttpMethod.POST, "/api/academies/*/visits").permitAll()  // 공개 방문 집계
            .requestMatchers(HttpMethod.POST, "/api/academies/*/inquiries").permitAll()  // 공개 상담신청 접수(속도 제한·동의 필수)
            .requestMatchers(HttpMethod.GET, "/api/public/academy/*/homepage").permitAll()  // 시각 편집기 공개 홈페이지
            .requestMatchers(HttpMethod.GET, "/api/academy-posts").permitAll()  // 공개 Academy 블로그 포스트 모아보기
            // 학원 공개 카드의 링크는 게시된 시험 분석의 읽기 화면·자료를 연다.
            .requestMatchers(HttpMethod.GET, "/api/analyzes", "/api/analyzes/**").permitAll()
            .requestMatchers(HttpMethod.GET, "/api/chart/**", "/api/lessons/search", "/api/wiki/home-feed",
                "/api/wiki/popular-downloads").hasRole("ADMIN")
            .requestMatchers(HttpMethod.POST, "/api/wiki/visits").hasRole("ADMIN")
            // NewStart 최신 정보·금감원 Agent 안내 API는 회원 전용이다(2026-10-02 정책: 홈만 공개).
            // 별도 permitAll을 두지 않으므로 아래 /api/** catch-all이 비회원 요청을 401로 거부한다.
            .requestMatchers(HttpMethod.GET, "/api/choonggi/media/**").permitAll()  // published vlog media
            // 공개 랜딩 managed stream은 GET만 익명 허용한다. 같은 prefix의 write는 열지 않는다.
            .requestMatchers(HttpMethod.GET, "/api/landing/videos/*/stream").permitAll()
            // Muse 1:1 상담 신청 감지용 공개 ping — 개인정보 없음(최신 ID·미확인 건수·접수 시각만). 토큰 세그먼트로 남용 방지.
            .requestMatchers(HttpMethod.GET, "/api/muse/newstart/consultations/ping/*").permitAll()
            // 위메이드: 티저용 공개 API (비회원). 1영역(오늘의 위메이드) 렌더링용.
            .requestMatchers(HttpMethod.GET,
                "/api/wemade/overview",
                "/api/wemade/quote/realtime",
                "/api/wemade/today",
                "/api/wemade/deal",
                "/api/wemade/symbols").permitAll()
            // 위메이드: 상세 분석 API는 회원 전용 (2026-10-06 정책).
            // 반드시 아래의 "/api/wemade/**" permitAll 보다 먼저 둔다 (좁은 것 우선).
            .requestMatchers(HttpMethod.GET,
                "/api/wemade/prices", "/api/wemade/prices/**",
                "/api/wemade/compare",
                "/api/wemade/flows", "/api/wemade/flows/**",
                "/api/wemade/events",
                "/api/wemade/fact-checks",
                "/api/wemade/game-tracking",
                "/api/wemade/community",
                "/api/wemade/disclosures",
                "/api/wemade/china/**",
                "/api/wemade/collection/status",
                "/api/wemade/surge-analysis", "/api/wemade/surge-analysis/**",
                "/api/wemade/kis/status",
                "/api/wemade/anomaly/**",
                "/api/wemade/catalyst/**",
                "/api/wemade/gap/**",
                "/api/wemade/ownership/**",
                "/api/wemade/valuation/**").authenticated()
            .requestMatchers(HttpMethod.GET, "/api/wemade/**").permitAll()  // 위메이드 공개 API (읽기 전용)

            // Chart Research Agent (ROLE_CHART_AGENT) — 조사 파이프라인 최소 범위만 허용.
            // Bearer 토큰은 CHART_AGENT_TOKEN 환경변수로 주입되며 미설정 시 이 규칙은
            // 사실상 ADMIN 전용과 동일해진다 (필터가 인증을 설정하지 않으므로).
            // decision/finalize/revert/rebuild/web-draft-requests 는 아래 /api/admin/** 로
            // 떨어져 ROLE_ADMIN 전용으로 남는다. 반드시 /api/admin/** 보다 먼저(좁은 것 우선).
            .requestMatchers(HttpMethod.GET,
                "/api/admin/chart/tools/context",
                "/api/admin/chart/tools/regions/next",
                "/api/admin/chart/tools/scores/preview",
                "/api/admin/chart/tools/review-batches",
                "/api/admin/chart/tools/review-batches/{reviewBatchId}").hasAnyRole("ADMIN", "CHART_AGENT")
            .requestMatchers(HttpMethod.POST,
                "/api/admin/chart/tools/regions/{regionId}/claim",
                "/api/admin/chart/tools/regions/{regionId}/complete",
                "/api/admin/chart/tools/educators/search-existing",
                "/api/admin/chart/tools/research-drafts",
                "/api/admin/chart/tools/review-batches").hasAnyRole("ADMIN", "CHART_AGENT")

            // NewStart 지식 검색 Agent (ROLE_NEWSTART_AGENT) — Phase 1 read-only 검색 1개 경로만 허용.
            // Bearer 토큰은 NEWSTART_AGENT_TOKEN 환경변수로 주입되며 미설정 시 이 규칙은
            // 사실상 ADMIN 전용과 동일해진다 (필터가 인증을 설정하지 않으므로).
            // 반드시 아래 /api/** catch-all 보다 먼저(좁은 것 우선).
            .requestMatchers(HttpMethod.GET,
                "/api/muse/newstart/knowledge/search").hasAnyRole("ADMIN", "NEWSTART_AGENT")

            // EASY Visible Local Browser Collector agent (ROLE_EASY_COLLECTOR_AGENT) — collector
            // 콜백 경로만 허용. Bearer 토큰은 collector 등록 시 발급되는 개별 토큰(해시만 DB 저장).
            // 관리 endpoint(register/start/cancel 등)는 아래 /api/admin/** 로 떨어져 ROLE_ADMIN
            // 전용으로 남는다. 반드시 /api/admin/** 보다 먼저(좁은 것 우선).
            .requestMatchers(HttpMethod.POST,
                "/api/admin/easy/collector-agent/heartbeat",
                "/api/admin/easy/collector-agent/tasks/{taskId}/waiting-for-auth",
                "/api/admin/easy/collector-agent/tasks/{taskId}/resume",
                "/api/admin/easy/collector-agent/tasks/{taskId}/collecting",
                "/api/admin/easy/collector-agent/tasks/{taskId}/downloading",
                "/api/admin/easy/collector-agent/tasks/{taskId}/completed",
                "/api/admin/easy/collector-agent/tasks/{taskId}/failed")
                .hasAnyRole("ADMIN", "EASY_COLLECTOR_AGENT")
            .requestMatchers(HttpMethod.GET,
                "/api/admin/easy/collector-agent/next-task").hasAnyRole("ADMIN", "EASY_COLLECTOR_AGENT")
            // CHOONGGI Creator API — scoped CREATOR role (or ADMIN) only. Must stay strictly
            // above the generic /api/admin/** ADMIN-only catch-all (first-match-wins) so CREATOR
            // never gains reach into NewStart/EASY/other global admin APIs through that catch-all.
            .requestMatchers("/api/admin/choonggi/**").hasAnyRole("ADMIN", "CREATOR")

            // 시각 편집기 AI Agent: 토큰으로만 접근. 사용자 쿠키(TUTOR/ADMIN 포함)로는 이 경로를 쓸 수 없다.
            .requestMatchers("/api/agent/academy/visual-editor/**").hasRole("VE_AGENT")

            // 웹 상담 챗봇과 직접 호출도 관리자 전용. 원장 업무 API는 /api/dashboard/admissions/**에 있다.
            .requestMatchers(HttpMethod.POST, "/api/admissions/chat").hasRole("ADMIN")
            // 「바뀌는 입시」 공개 글 목록. 추가·수정·숨김은 /api/admin/admissions/articles(ADMIN).
            .requestMatchers(HttpMethod.GET, "/api/admissions/articles").permitAll()
            .requestMatchers(HttpMethod.GET, "/api/admissions/explore/universities",
                "/api/admissions/explore/departments", "/api/admissions/explore/departments/{id}").hasRole("ADMIN")
            // 정시 수능 환산점수 계산(AI 호출 없음). 공개 API 스위치·IP rate limit은 컨트롤러가 적용한다.
            .requestMatchers(HttpMethod.POST, "/api/admissions/jeongsi/score").hasRole("ADMIN")
            // 수시 수능최저 충족 확인(AI 호출 없음). 공개 API 스위치·IP rate limit은 컨트롤러가 적용한다.
            .requestMatchers(HttpMethod.POST, "/api/admissions/susi/minimum-check").hasAnyRole("ADMIN", "TUTOR")

            // Admin 전용
            .requestMatchers("/api/admin/**").hasRole("ADMIN")

            // Eduholic 등 학원 공개 홈페이지가 "이 방문자가 이 학원 소유자인가"를 판별하는 조회
            // 전용 엔드포인트(academy_public.js isOwnAcademy). ADMIN 실계정도 서브도메인 공개
            // 페이지에서 이 호출이 401/403 없이 통과해야 한다 — getMine()은 principal이 소유한
            // 학원이 없으면 안전하게 204를 반환할 뿐 다른 tutor의 데이터를 주거나 쓰기 권한을
            // 주지 않는다. 반드시 아래 넓은 /api/tutor/** 규칙보다 먼저(좁은 것 우선).
            .requestMatchers(HttpMethod.GET, "/api/tutor/academy/me").hasAnyRole("TUTOR", "ADMIN")

            // 홈페이지 빌더 계열(생성·수정·AI 채팅·작업본·게시)은 TUTOR와 ADMIN 모두 허용한다.
            // 소유자 검증은 서비스 계층(verifyOwnsAcademyForBuilder)이 맡아 ADMIN도 본인 학원만 다룬다.
            // 삭제·수업상품·블로그·LMS·영상·레이아웃·시각 편집기 API는 아래 TUTOR 전용 규칙을 그대로 받는다.
            // 반드시 아래 넓은 /api/tutor/** 규칙보다 먼저(좁은 것 우선).
            .requestMatchers(HttpMethod.GET, "/api/tutor/academy/handle-available").hasAnyRole("TUTOR", "ADMIN")
            .requestMatchers(HttpMethod.POST, "/api/tutor/academy").hasAnyRole("TUTOR", "ADMIN")
            .requestMatchers(HttpMethod.PUT, "/api/tutor/academy").hasAnyRole("TUTOR", "ADMIN")
            .requestMatchers(HttpMethod.PUT, "/api/tutor/academy/page-settings").hasAnyRole("TUTOR", "ADMIN")
            .requestMatchers("/api/tutor/academy/ai/chat/**").hasAnyRole("TUTOR", "ADMIN")
            .requestMatchers("/api/tutor/academy/assistant/**").hasAnyRole("TUTOR", "ADMIN")
            .requestMatchers("/api/tutor/academy/inquiries/**", "/api/tutor/academy/inquiries").hasAnyRole("TUTOR", "ADMIN")
            .requestMatchers(HttpMethod.GET, "/api/admin/academies/*/inquiries").hasRole("ADMIN")
            .requestMatchers("/api/tutor/academy/working-copy/**").hasAnyRole("TUTOR", "ADMIN")

            // Tutor 전용
            .requestMatchers("/api/tutor/easy/**").hasAnyRole("ADMIN", "TUTOR")
            .requestMatchers("/api/tutor/**").hasRole("TUTOR")

            // AI AGENT 제작소 — ADMIN과 운영 계정(modu)만. 화면·API·원본 다운로드·MCP 내부 호출 모두 이 규칙을 지난다.
            // 메뉴 숨김이 아니라 서버 규칙으로 차단하며, 가드 빈이 없으면 닫힌 상태(거부)로 둔다.
            .requestMatchers("/ai-agent-studio", "/ai-agent-studio/**", "/studio-projects", "/studio-projects/**", "/api/studio/**")
            .access((authentication, context) -> {
              Object principal = authentication.get() == null ? null : authentication.get().getPrincipal();
              StudioAccessGuard guard = studioAccessGuardProvider.getIfAvailable();
              return new AuthorizationDecision(guard != null
                  && principal instanceof JwtTokenProvider.AuthenticatedPrincipal p
                  && guard.isAllowed(p));
            })

            .requestMatchers("/naesin-production-studio", "/api/naesin-production/**")
            .access((authentication, context) -> {
              Object principal = authentication.get() == null ? null : authentication.get().getPrincipal();
              StudioAccessGuard guard = studioAccessGuardProvider.getIfAvailable();
              return new AuthorizationDecision(guard != null
                  && principal instanceof JwtTokenProvider.AuthenticatedPrincipal p && guard.isAllowed(p));
            })
            .requestMatchers("/naesin-wiki/published", "/api/naesin-wiki/**").hasAnyRole("ADMIN", "TUTOR", "STUDENT")

            // 제작소 AI 작업 세션 경로: 쿠키 로그인이 없으므로 여기서 열고, StudioAgentController가
            // STUDIO_AGENT_TOKEN Bearer를 상수 시간 비교로 직접 검사한다(미설정 404, 불일치 401).
            .requestMatchers("/api/studio-agent/**").permitAll()

            // 그 외 모든 /api/**는 인증 필요
            .requestMatchers("/api/**").authenticated()

            .anyRequest().authenticated()
        )
        // Each custom filter is ordered relative to the previous one so registration order cannot
        // silently change the security contract.
        .addFilterBefore(subdomainAcademyFilter, UsernamePasswordAuthenticationFilter.class)
        .addFilterAfter(archivedRouteAliasFilter, SubdomainAcademyFilter.class)
        .addFilterAfter(jwtAuthenticationFilter, ArchivedRouteAliasFilter.class)
        .addFilterAfter(new f2r.tutor_solution.private_tutor_solution_back.config.security.McpReadOnlyTransactionFilter(
            http.getSharedObject(org.springframework.context.ApplicationContext.class).getBeanProvider(org.springframework.transaction.PlatformTransactionManager.class)), JwtAuthenticationFilter.class)
        .addFilterAfter(chartAgentTokenFilter, f2r.tutor_solution.private_tutor_solution_back.config.security.McpReadOnlyTransactionFilter.class)
        .addFilterAfter(newstartAgentTokenFilter, ChartAgentTokenFilter.class)
        .addFilterAfter(easyCollectorAgentTokenFilter, NewstartAgentTokenFilter.class)
        .addFilterAfter(veAgentTokenFilter, EasyCollectorAgentTokenFilter.class)
        .addFilterAfter(studentAppTokenFilter, VisualEditorAgentTokenFilter.class)
        .addFilterAfter(archivedRouteAccessFilter, JwtAuthenticationFilter.class)
        .addFilterAfter(originWhitelistFilter, ArchivedRouteAccessFilter.class)
        .addFilterAfter(usernamePasswordAuthenticationFilter, OriginWhitelistFilter.class)
        .addFilterAfter(siteVisitFilter, UsernamePasswordAuthenticationFilter.class);

    // NewStart 네이버 로그인 STEP 1 (docs/newstart/oauth/NAVER_LOGIN_REBUILD_DESIGN_2026-09-21.md).
    // ClientRegistrationRepository 빈이 없는 환경(local/dev/stg/대부분의 테스트)에서는 oauth2Login을
    // 아예 구성하지 않는다. 활성화한 환경에서는 OAuth2 필터가 인가 전에 네이버 로그인 시작과 콜백을 처리한다.
    ClientRegistrationRepository clientRegistrationRepository =
        clientRegistrationRepositoryProvider.getIfAvailable();
    if (clientRegistrationRepository != null) {
      var billingReauth = naverBillingReauthProvider.getIfAvailable();
      var normalSuccess = new WemadeOAuth2LoginSuccessHandler(
          naverAccountResolutionServiceProvider.getIfAvailable(), tokenProvider, cookieUtil,
          newStartMemberProfileServiceProvider.getIfAvailable(),
          new NaverOAuth2LoginSuccessHandler(
              naverAccountResolutionServiceProvider.getIfAvailable(), tokenProvider, cookieUtil,
              newStartMemberProfileServiceProvider.getIfAvailable()));
      var normalFailure = new NaverOAuth2LoginFailureHandler();
      http.oauth2Login(oauth2 -> oauth2
          .clientRegistrationRepository(clientRegistrationRepository)
          .authorizationEndpoint(endpoint -> {
            endpoint.authorizationRequestRepository(new CookieOAuth2AuthorizationRequestRepository(jwtProperties.secureCookie()));
            if (billingReauth != null) endpoint.authorizationRequestResolver(billingReauth.resolver(clientRegistrationRepository));
          })
          // Only the provider identity is needed, so do not save the provider access token in an HTTP session.
          .authorizedClientRepository(new NoOpOAuth2AuthorizedClientRepository())
          .userInfoEndpoint(userInfo -> userInfo.userService(new NaverOAuth2UserService()))
          .successHandler((request, response, authentication) -> {
            if (billingReauth != null && billingReauth.isCallback(request)) {
              billingReauth.complete(request, response, authentication);
            } else {
              normalSuccess.onAuthenticationSuccess(request, response, authentication);
            }
          })
          .failureHandler((request, response, failure) -> {
            if (billingReauth != null && billingReauth.isCallback(request)) billingReauth.fail(response);
            else normalFailure.onAuthenticationFailure(request, response, failure);
          }));
    }

    return http.build();
  }

  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }

  private static boolean isPageNavigation(jakarta.servlet.http.HttpServletRequest request) {
    String method = request.getMethod();
    String path = request.getServletPath();
    if (path.isEmpty()) path = request.getRequestURI().substring(request.getContextPath().length());
    String accept = request.getHeader("Accept");
    return (HttpMethod.GET.matches(method) || HttpMethod.HEAD.matches(method))
        && !path.startsWith("/api/") && !path.startsWith("/mcp/") && !path.startsWith("/actuator/")
        && !path.startsWith("/dashboard/agent-media/") && !path.startsWith("/naesin/")
        && !path.startsWith("/testprep/img/") && !path.startsWith("/factory/files/")
        && (accept == null || accept.equals("*/*") || accept.contains("text/html")
            || accept.contains("application/xhtml+xml"));
  }

  private void redirectToLogin(
      jakarta.servlet.http.HttpServletRequest request,
      jakarta.servlet.http.HttpServletResponse response) throws java.io.IOException {
    String target = request.getRequestURI();
    if (request.getQueryString() != null) target += "?" + request.getQueryString();
    response.sendRedirect("/?login=required&returnUrl="
        + java.net.URLEncoder.encode(target, java.nio.charset.StandardCharsets.UTF_8));
  }

  private void forwardToProgramIntro(
      jakarta.servlet.http.HttpServletRequest request,
      jakarta.servlet.http.HttpServletResponse response,
      Program program) throws java.io.IOException, jakarta.servlet.ServletException {
    response.setStatus(HttpStatus.FORBIDDEN.value());
    request.setAttribute(ProgramIntroController.PROGRAM_ATTRIBUTE, program);
    request.getRequestDispatcher("/program/intro").forward(request, response);
  }

  private void forwardToNotice(
      jakarta.servlet.http.HttpServletRequest request,
      jakarta.servlet.http.HttpServletResponse response,
      String title,
      String message) throws java.io.IOException, jakarta.servlet.ServletException {
    request.setAttribute(ProgramIntroController.NOTICE_TITLE_ATTRIBUTE, title);
    request.setAttribute(ProgramIntroController.NOTICE_MESSAGE_ATTRIBUTE, message);
    response.setStatus(jakarta.servlet.http.HttpServletResponse.SC_FORBIDDEN);
    request.getRequestDispatcher("/program/notice").forward(request, response);
  }

  private AccessDeniedHandler conversationChatAccessDeniedHandler() {
    return (request, response, accessDeniedException) -> {
      String path = request.getRequestURI();
      if ("/admissions/guide".equals(path) && HttpMethod.GET.matches(request.getMethod())
          && (request.isUserInRole("TUTOR") || request.isUserInRole("STUDENT"))) {
        response.sendRedirect("/codi/consult");
        return;
      }
      if ("/conversation/chat".equals(path) || "/conversation/chat.html".equals(path)) {
        response.sendError(HttpStatus.FORBIDDEN.value());
        return;
      }
      // 로그인했지만 권한이 없는 사용자: 기본 403 대신 프로그램 안내 화면(소개 경로, 상태 403)으로 보낸다.
      if (("/builder".equals(path) || "/builder/entry".equals(path)) && isPageNavigation(request)) {
        forwardToProgramIntro(request, response, Program.BUILDER);
        return;
      }
      if (("/designcraft".equals(path) || "/designcraft/editor".equals(path)) && isPageNavigation(request)) {
        forwardToProgramIntro(request, response, Program.DESIGNCRAFT);
        return;
      }
      if ("/ledger".equals(path)) {
        forwardToProgramIntro(request, response, Program.LEDGER);
        return;
      }
      if ("/easy".equals(path)) {
        forwardToProgramIntro(request, response, Program.EASY);
        return;
      }
      if (path.startsWith("/ledger/")) {
        response.sendRedirect("/ledger");
        return;
      }
      // 소개 화면이 없는 하위 기능: 학원 운영 화면(소유 강사 전용)·강사 전용 대화 화면은 기본 403 대신 안내 화면(상태 403).
      if (path.matches("^/lms/[^/]+/(manage|contents|midterm-live)$")) {
        forwardToNotice(request, response, "학원 운영 화면 이용 안내",
            "학원 운영 화면은 해당 학원의 강사(원장) 계정 전용입니다.");
        return;
      }
      if (path.equals("/tutor/conversation_dashboard") || path.startsWith("/tutor/conversation/")
          || path.startsWith("/tutor/conversations/")) {
        forwardToNotice(request, response, "강사 전용 화면 안내", "이 화면은 강사(TUTOR) 계정 전용입니다.");
        return;
      }
      if (path.equals("/ai-agent-studio") || path.equals("/studio-projects")) {
        forwardToNotice(request, response, "AI AGENT 제작소 이용 안내",
            "AI AGENT 제작소는 관리자와 지정된 운영 계정만 이용할 수 있습니다.");
        return;
      }
      response.sendError(HttpStatus.FORBIDDEN.value(), HttpStatus.FORBIDDEN.getReasonPhrase());
    };
  }
}
