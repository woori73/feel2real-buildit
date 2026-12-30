package f2r.tutor_solution.private_tutor_solution_back.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.academyblog.entity.AcademyBlogPost;
import f2r.tutor_solution.private_tutor_solution_back.domain.academyblog.entity.AcademyBlogPostStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.academyblog.repository.AcademyBlogPostRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionBillLinkService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionBillTokens;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentWeekdaySchedule;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyBusinessRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentWeekdayScheduleRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import jakarta.servlet.http.Cookie;
import java.net.URI;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import org.jsoup.Jsoup;
import org.jsoup.parser.Parser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties = {
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.expiration-seconds=86400",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false",
    "app.exam-intake.enabled=true",
    "app.payment.enabled=true",
    "app.mcp.enabled=true"
})
class HomepageAccessMySqlTest {
  @TempDir static java.nio.file.Path privateFiles;

  @DynamicPropertySource
  static void privateIntakeStorage(DynamicPropertyRegistry properties) {
    properties.add("app.exam-intake.private-directory", () -> privateFiles.toString());
  }

  private static final List<String> PUBLIC = List.of("/", "/faq", "/privacy", "/policies/terms", "/register",
      "/naesintest", "/student", "/testprep", "/testprep/sat", "/learn", "/csat/2027-english", "/codi/consult", "/study/",
      "/admissions/articles", "/academy-posts", "/exam-analysis", "/exam-security", "/analyzes",
      "/eduholic-midterm-2026.html", "/manual/index.html");
  private static final List<String> OWNER = List.of("/dashboard", "/dashboard/info", "/dashboard/assistant", "/dashboard/parent-notices",
      "/dashboard/exam-assignments", "/dashboard/worksheets", "/dashboard/factory", "/ledger", "/tutor/academy",
      "/tutor/academy/inquiries", "/tutor/academy/posts", "/tutor/academy/videos", "/admissions/workspace");
  private static final List<String> ADMIN = List.of("/admin/hub", "/admin/students", "/admin/members", "/admin/academies",
      "/admin/analyzes", "/admin/lesson-communities", "/admin/account", "/stdt_dashboard", "/tutor_dashboard",
      "/exam_review", "/wiki", "/chart", "/community");
  // Student start buttons and role-gated JS navigation may deliberately start a login flow.
  private static final Set<String> LOGIN_LINKS = Set.of("/mcp/connections", "/csat/2027-english/pdf", "/wiki/weekly/1-1/question.pdf", "/points",
      "/testprep/practice", "/testprep/vocab", "/testprep/toeic", "/testprep/guide", "/testprep/ibt-info",
      "/testprep/learning", "/testprep/scores", "/dashboard/assistant", "/tutor/academy", "/tutor/academy/videos",
      "/tutor/academy/lessons/editor", "/oauth2/authorization/naver",
      "/api/naesintest/app/orders/files/"); // 뒤에 파일 번호가 붙는다. 의뢰한 본인만 받는다
  private static final Pattern STATIC_NAVIGATION = Pattern.compile("""
      (?:href\\s*=\\s*|(?:LANDING_PATH|MIDTERM_LIVE_URL)\\s*=\\s*|location\\.(?:href\\s*=\\s*|(?:assign|replace)\\s*\\(\\s*))["'](/[^\\s"'<>$`{}+]+)["']
      """.strip());
  @Autowired MockMvc mvc;
  @Autowired JwtTokenProvider tokens;
  @Autowired UserRepository users;
  @Autowired AcademyRepository academies;
  @Autowired AcademyBlogPostRepository posts;
  @Autowired EasyBusinessRepository businesses;
  @Autowired EasyTutorAccessService access;
  @Autowired EasyStudentRepository students;
  @Autowired EasyStudentWeekdayScheduleRepository schedules;
  @Autowired JdbcTemplate jdbc;
  @MockitoBean TuitionBillLinkService billLinks;

  @Test
  void givenFourRoles_whenOpeningPublicOwnerAndAdminPages_thenMatchesTheAccessMatrix() throws Exception {
    // given
    Owner tutor = owner();
    Cookie student = cookie(account(Role.STUDENT));
    Cookie admin = cookie(account(Role.ADMIN));

    // when and then
    for (String path : PUBLIC) {
      verify(path, null, 200);
      verify(path, student, 200);
      verify(path, tutor.cookie(), 200);
      verify(path, admin, 200);
    }
    for (String path : OWNER) {
      verify(path, null, 302);
      verify(path, student, 403);
      verify(path, tutor.cookie(), 200);
      verify(path, admin, 200);
    }
    for (String path : ADMIN) {
      verify(path, null, 302);
      verify(path, student, 403);
      verify(path, tutor.cookie(), 403);
      verify(path, admin, 200);
    }
    for (Cookie viewer : new Cookie[] {null, student, tutor.cookie()}) {
      assertThat(verify("/admissions/guide", viewer, 302).getRedirectedUrl()).isEqualTo("/codi/consult");
    }
    verify("/admissions/guide", admin, 200);
    assertThat(verify("/zz-not-listed", null, 302).getRedirectedUrl()).isEqualTo("/?login=required&returnUrl=%2Fzz-not-listed");
    verify("/api/zz-not-listed", null, 401);
    verify("/api/analyzes?schoolName=test", null, 200);
    assertThat(verify("/csat/2027-english/pdf", null, 302).getRedirectedUrl()).startsWith("/auth/naver/start?");
    assertThat(verify("/eduholic", null, 301).getRedirectedUrl()).isEqualTo("/");
    verify("/admin/login", null, 200);
    assertThat(verify("/exam", null, 302).getRedirectedUrl()).isEqualTo("/#contact");
    verify("/exam-service", null, 302);
    verify("/exam-service", tutor.cookie(), 200);
    verify("/exam-service/guardian", null, 401);
    verify("/exam-service/privacy", null, 200);
    verify("/exam-service/terms", null, 200);
    verify("/newstart", null, 200);
    assertThat(verify("/wemade", null, 302).getRedirectedUrl()).isEqualTo("/wemade/login");
    verify("/wemade/login", null, 200);
    verify("/vendor/pdfjs/pdf.min.js", null, 200);
    verify("/vendor/tesseract/tesseract.min.js", null, 200);
    verify("/images/wemade/Wemade_Tender_Offer_Comparison_20261117.png", null, 200);
    verify("/choonggi/admin", null, 302);
  }

  @Test
  void givenPublishedBlogAndStudyCatalog_whenVisitingEverySitemapUrlAnonymous_thenAllReturn200() throws Exception {
    // given
    Owner owner = owner();
    var post = posts.saveAndFlush(AcademyBlogPost.builder().academy(owner.academy()).title("기출 안내").slug("published")
        .summary("학습 안내").contentJson("{}").contentHtml("<p>학습 안내</p>").status(AcademyBlogPostStatus.PUBLISHED)
        .publishedAt(LocalDateTime.now()).build());
    var xml = mvc.perform(get("/sitemap.xml")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    var paths = Jsoup.parse(xml, "", Parser.xmlParser()).select("loc").eachText();
    assertThat(paths).hasSizeGreaterThanOrEqualTo(369)
        .contains("https://feel2real.co.kr/codi/consult", "https://feel2real.co.kr/academy-posts",
            "https://feel2real.co.kr/academies/" + owner.academy().getSlug() + "/posts/" + post.getSlug())
        .doesNotContain("https://feel2real.co.kr/wiki");

    // when and then
    Map<String, String> links = new LinkedHashMap<>();
    Set<String> scripts = new LinkedHashSet<>();
    Set<String> checked = new LinkedHashSet<>();
    for (String target : paths) {
      String path = URI.create(target).getPath();
      var response = verify(path, null, 200);
      checked.add(path);
      collectPublicLinks(path, response.getContentAsString(StandardCharsets.UTF_8), links, scripts);
      if (path.contains("/posts") || path.equals("/academy-posts")) {
        assertThat(response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
            .contains("기출 맞춤 예상문제 의뢰 → F2R 코디", "/codi/consult");
      }
      if (path.startsWith("/study/") || path.startsWith("/admissions/articles")) {
        assertThat(response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8)).contains("코디로 상담하기");
      }
    }

    for (String target : PUBLIC) {
      if (checked.add(target)) {
        collectPublicLinks(target, verify(target, null, 200).getContentAsString(StandardCharsets.UTF_8), links, scripts);
      }
    }
    for (String script : scripts) {
      var file = new ClassPathResource("static" + script);
      if (file.exists()) {
        try (var input = file.getInputStream()) {
          collectScriptLinks(script, new String(input.readAllBytes(), StandardCharsets.UTF_8), links);
        }
      }
    }
    assertThat(links.keySet()).contains("/eduholic-midterm-2026.html", "/analyzes");
    var failures = new java.util.ArrayList<String>();
    for (var entry : links.entrySet()) {
      String destination = entry.getKey();
      if (checked.contains(destination) || LOGIN_LINKS.contains(destination)
          || destination.startsWith("/wiki/high-math/")
          || destination.startsWith("/wiki/high-zero/")
          || destination.startsWith("/wiki/high-summary/")
          || destination.startsWith("/wiki/high-english/")) continue; // 고3 수학 둘째 단원, 처음부터 수학 2회부터, 수능특강 영어 영상은 로그인 회원이 받는다
      URI uri = URI.create(URI.create(destination).toASCIIString());
      var response = mvc.perform(get(uri).accept(MediaType.TEXT_HTML)).andReturn().getResponse();
      if (response.getStatus() >= 400 || response.getRedirectedUrl() != null
          && response.getRedirectedUrl().contains("login=required")) {
        failures.add(entry.getValue() + " → " + destination + " (" + response.getStatus() + ")");
      }
    }
    assertThat(failures).as("공개 페이지에서 로그인으로 막히거나 존재하지 않는 내부 링크").isEmpty();
  }

  private static void collectPublicLinks(String page, String html, Map<String, String> links, Set<String> scripts) {
    String base = "https://feel2real.co.kr" + page;
    var document = Jsoup.parse(html, base);
    for (var anchor : document.select("a[href]")) {
      if (anchor.closest("[hidden], [data-account-menu]") == null && !anchor.attr("href").startsWith("#")) {
        addPublicLink(anchor.absUrl("href"), page, links);
      }
    }
    for (var script : document.select("script[src]")) {
      String url = script.absUrl("src");
      if (url.startsWith("https://feel2real.co.kr/js/") && !url.contains(".min.js")) {
        scripts.add(URI.create(url).getPath());
      }
    }
    document.select("script:not([src])").forEach(script -> collectScriptLinks(page, script.data(), links));
  }

  private static void collectScriptLinks(String source, String script, Map<String, String> links) {
    var matcher = STATIC_NAVIGATION.matcher(script);
    while (matcher.find()) addPublicLink(matcher.group(1), source, links);
  }

  private static void addPublicLink(String raw, String source, Map<String, String> links) {
    if (raw.isBlank() || raw.startsWith("//")) return;
    URI uri;
    try {
      uri = URI.create(raw);
    } catch (IllegalArgumentException invalid) {
      return;
    }
    if (uri.getHost() != null && !"feel2real.co.kr".equals(uri.getHost())) return;
    String path = uri.getRawPath();
    if (path == null || !path.startsWith("/") || path.contains("$")) return;
    String query = uri.getRawQuery();
    // A JS prefix such as "/naesintest/run?attempt=" needs a runtime selection; it is not a literal destination.
    if (source.startsWith("/js/") && query != null && query.endsWith("=")) return;
    links.putIfAbsent(path + (query == null ? "" : "?" + query), source);
  }

  @Test
  void givenNewHome_whenFollowingFooterAndAccountLinks_thenTheyUsePublicPagesOrTheDeclaredRole() throws Exception {
    // given
    Owner tutor = owner();
    Cookie admin = cookie(account(Role.ADMIN));
    var document = Jsoup.parse(verify("/", null, 200).getContentAsString(java.nio.charset.StandardCharsets.UTF_8));

    // when and then
    var publicLinks = document.select("main a[href^=/], footer a[href^=/], header nav a[href^=/]").eachAttr("href").stream().distinct().toList();
    // 첫 화면이 학생·원장님 앱 시작 자리다(원장 2026-12-27 시안 결정). 두 앱의 첫 화면은 로그인 없이 열린다.
    assertThat(publicLinks).contains("/student", "/teacher", "/naesintest", "/testprep", "/codi/consult",
        "/policies/terms", "/policies/privacy").doesNotContain("/dashboard", "/wiki", "/admissions/guide");
    for (String path : publicLinks) {
      verify(path, null, path.startsWith("/wiki/high-english/") || path.startsWith("/wiki/high-summary/")
          || Set.of("/mcp/connections", "/wiki/weekly/1-1/question.pdf", "/points").contains(path) ? 302 : 200);
    }
    var privateLinks = document.select("[data-account-roles]");
    assertThat(privateLinks).isNotEmpty().allMatch(link -> link.hasAttr("hidden"));
    for (var link : privateLinks) {
      String path = link.attr("href");
      verify(path, admin, 200);
      verify(path, tutor.cookie(), link.attr("data-account-roles").contains("TUTOR") ? 200
          : ("/admissions/guide".equals(path) ? 302 : 403));
    }
  }

  @Test
  void givenCodiLinks_whenRecipientAndAnotherAcademyUseThem_thenOnlyTheIntendedScopeOpens() throws Exception {
    // given
    Owner own = owner();
    Owner other = owner();
    var student = students.saveAndFlush(EasyStudent.builder().name("자기학원 학생").grade((byte) 2).build());
    var foreign = students.saveAndFlush(EasyStudent.builder().name("다른학원 학생").grade((byte) 2).build());
    schedules.saveAndFlush(new EasyStudentWeekdaySchedule(own.business(), student));
    schedules.saveAndFlush(new EasyStudentWeekdaySchedule(other.business(), foreign));
    String draft = UUID.randomUUID().toString();
    jdbc.update("""
        INSERT INTO parent_notice_drafts (id, owner_id, owner_role, kind, title, body, source, created_at)
        VALUES (?, ?, 'TUTOR', 'NOTICE', '안내', '수업안내', 'MCP', ?)
        """, draft, own.academy().getTutor().getUserId(), LocalDateTime.now());
    String bill = TuitionBillTokens.newToken();
    when(billLinks.publicView(eq(bill), any())).thenReturn(Optional.of(new TuitionBillLinkService.PublicBill(
        "테스트 학원", "가◯다", "2026-12", 30000, 30000, false, "은행", "****0000", "학원", "1234", LocalDate.now().plusDays(1), false)));

    // when and then
    var share = "/dashboard/parent-notices?draft=" + draft;
    verify(share, own.cookie(), 200);
    verify(share, other.cookie(), 404);
    var query = "?businessId=" + own.business().getBusinessId() + "&studentId=" + student.getStudentId();
    verify("/easy/records" + query, own.cookie(), 200);
    verify("/easy/records" + query + "&grading=1", own.cookie(), 200);
    verify("/easy/records" + query, other.cookie(), 403);
    verify("/easy/records?businessId=" + own.business().getBusinessId() + "&studentId=" + foreign.getStudentId(), own.cookie(), 404);
    verify("/api/tutor/easy/records/students/" + student.getStudentId() + "?businessId=" + own.business().getBusinessId(), own.cookie(), 200);
    verify("/api/tutor/easy/records/students/" + foreign.getStudentId() + "?businessId=" + own.business().getBusinessId(), own.cookie(), 404);
    verify("/tutor/academy/preview", own.cookie(), 200);
    verify("/admin/academies/" + own.academy().getAcademyId() + "/preview", other.cookie(), 403);
    verify("/dashboard/exam-assignments?businessId=" + own.business().getBusinessId(), own.cookie(), 200);
    verify("/dashboard/exam-assignments?businessId=" + own.business().getBusinessId(), other.cookie(), 403);
    verify("/pay/" + bill, null, 200);
  }

  @Test
  void givenAnonymousRedirects_whenAdminOpensTheReport_thenOnlyConfiguredPatternsAndCountsAreShown() throws Exception {
    // given and when
    verify("/admin/academies/92383912/preview?value=secret-probe", null, 302);
    verify("/unmapped-secret-probe", null, 302);
    var response = verify("/api/admin/home-access/redirects", cookie(account(Role.ADMIN)), 200);

    // then
    assertThat(response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
        .contains("/admin/academies/{academyId}/preview", "경로 미등록").doesNotContain("92383912", "secret-probe");
    verify("/api/admin/home-access/redirects", cookie(account(Role.TUTOR)), 403);
  }

  private org.springframework.mock.web.MockHttpServletResponse verify(String path, Cookie cookie, int expected) throws Exception {
    MockHttpServletRequestBuilder request = get(URI.create(URI.create(path).toASCIIString())).accept(path.startsWith("/api/") ? MediaType.APPLICATION_JSON : MediaType.TEXT_HTML);
    if (cookie != null) request.cookie(cookie);
    var response = mvc.perform(request).andReturn().getResponse();
    assertThat(response.getStatus()).as("%s %s", cookie == null ? "anonymous" : "signed in", path).isEqualTo(expected);
    return response;
  }

  private User account(Role role) {
    var unique = "home-" + UUID.randomUUID().toString().substring(0, 12);
    return users.saveAndFlush(User.builder().loginId(unique).name("테스트").password("encoded").role(role).build());
  }

  private Cookie cookie(User user) {
    return new Cookie("ACCESS_TOKEN", tokens.issue(user.getUserId(), user.getLoginId(), user.getRole().name()));
  }

  private Owner owner() {
    User tutor = account(Role.TUTOR);
    String name = tutor.getLoginId();
    var academy = academies.saveAndFlush(Academy.builder().tutor(tutor).slug(name).name(name).intro("test")
        .logoStorageKey("test").status(AcademyStatus.PUBLISHED).visible(true).build());
    var business = businesses.saveAndFlush(EasyBusiness.builder().code(name).name(name).active(true).sortOrder(1).build());
    access.link(academy.getAcademyId(), business.getBusinessId());
    return new Owner(academy, business, cookie(tutor));
  }

  private record Owner(Academy academy, EasyBusiness business, Cookie cookie) {}
}
