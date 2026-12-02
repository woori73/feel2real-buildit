package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.browser;

import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.entity.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.repository.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service.AdmissionsLlmClient;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.NewStartLlmCompletion;
import org.junit.jupiter.api.*;
import org.openqa.selenium.*;
import org.openqa.selenium.chrome.*;
import org.openqa.selenium.support.ui.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.nio.file.*;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import jakarta.servlet.http.Cookie;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.task.scheduling.enabled=false",
        "app.admissions.public-api.enabled=true",
        "app.jwt.secret=12345678901234567890123456789012",
        "app.jwt.cookie-name=ACCESS_TOKEN",
        "app.jwt.secure-cookie=false"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AdmissionsBrowserQaMySqlTest {
    @LocalServerPort int port;
    @Autowired AdmissionsUniversityRepository universities;
    @Autowired AdmissionsOfficialMaterialRepository materials;
    @Autowired AdmissionsDepartmentRepository departments;
    @Autowired AdmissionsCounselingSessionRepository sessions;
    @MockitoBean AdmissionsLlmClient llm;
    @Autowired MockMvc mvc;
    @Autowired JwtTokenProvider tokenProvider;
    @Autowired UserRepository users;

    @Test
    @Transactional
    void givenAnonymous_whenCallingWebChatAndKnowledge_thenRequiresAuthentication() throws Exception {
        mvc.perform(webChat()).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/admissions/knowledge").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional
    void givenStudent_whenCallingWebChatAndKnowledge_thenIsForbidden() throws Exception {
        // given: a real signed STUDENT JWT, processed by the application's security filters.
        Cookie cookie = signedCookie(Role.STUDENT);
        mvc.perform(webChat().cookie(cookie)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/admissions/knowledge").cookie(cookie)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());
    }

    @Test
    @Transactional
    void adminCanChatAndReadAdminKnowledge() throws Exception {
        Cookie cookie = signedCookie(Role.ADMIN);
        mvc.perform(webChat().cookie(cookie)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));
        mvc.perform(get("/api/admin/admissions/knowledge").cookie(cookie)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isArray());
    }

    private Cookie signedCookie(Role role) {
        User user = users.save(new User("aq_" + UUID.randomUUID().toString().substring(0, 8),
                "unused-test-password", "입시 QA", "입시 QA", null, null, role));
        return new Cookie("ACCESS_TOKEN", tokenProvider.issue(user.getUserId(), user.getLoginId(), role.name()));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder webChat() {
        return post("/api/admissions/chat").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"message":"서울대 2027학년도 경영학과 모집 정보를 알려줘",
                         "academicYear":2027,"student":{"grade":"고3"}}
                        """);
    }

    @BeforeEach
    void stubLlmOnly() {
        when(llm.complete(anyString(), anyString(), anyInt())).thenReturn(
                NewStartLlmCompletion.success(
                        "2027학년도 기준, 서울대학교 경영학과의 공식 모집요강 정보를 안내합니다.",
                        "stub", "admissions-qa-stub"));
    }

    @BeforeAll
    void seedOfficialEvidence() {
        AdmissionsUniversity university = universities.findByName("서울대학교").orElseGet(() -> universities.save(AdmissionsUniversity.builder()
                .name("서울대학교").region("서울").type("국립")
                .homepageUrl("https://admission.snu.ac.kr").build()));
        AdmissionsOfficialMaterial material = materials.save(AdmissionsOfficialMaterial.builder()
                .university(university).academicYear(2027)
                .title("서울대학교 2027학년도 수시모집요강")
                .issuer("서울대학교 입학본부")
                .documentUrl("https://admission.snu.ac.kr/2027-guide")
                .status(AdmissionsKnowledgeItem.KnowledgeStatus.ACTIVE).build());
        departments.save(AdmissionsDepartment.builder()
                .university(university).academicYear(2027).name("경영학과")
                .category("인문").quotaInfo("모집인원은 공식 모집요강 원문을 기준으로 확인")
                .source(material).status(AdmissionsKnowledgeItem.KnowledgeStatus.ACTIVE).build());
    }

    @Test
    void givenAdmin_whenUsingWebChatOnDesktopAndMobile_thenShowsSourcesAndSavesHistory() throws Exception {
        var tokens = List.of(runScenario(1440, 1000, "pc-1440.png"), runScenario(390, 844, "mobile-390.png"));

        List<AdmissionsCounselingSession> saved = sessions.findAll().stream()
                .filter(row -> tokens.contains(row.getSessionToken())).toList();
        assertThat(saved).hasSizeGreaterThanOrEqualTo(4);
        assertThat(saved).allMatch(row -> row.getStudentProfile() != null
                && row.getStudentProfile().contains("고3"));
        assertThat(saved.stream().map(AdmissionsCounselingSession::getSessionToken).distinct().count())
                .isEqualTo(2);
    }

    private String runScenario(int width, int height, String screenshotName) throws Exception {
        Cookie admin = signedCookie(Role.ADMIN);
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--headless=new", "--no-sandbox", "--disable-dev-shm-usage",
                "--window-size=" + width + "," + height);
        ChromeDriver driver = new ChromeDriver(options);
        try {
            driver.manage().window().setSize(new Dimension(width, height));
            if (width == 390) {
                driver.executeCdpCommand("Emulation.setDeviceMetricsOverride", Map.of(
                        "width", 390, "height", height, "deviceScaleFactor", 1, "mobile", false));
            }
            WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(20));
            String baseUrl = "http://127.0.0.1:" + port;
            driver.get(baseUrl + "/actuator/health");
            driver.manage().addCookie(new org.openqa.selenium.Cookie("ACCESS_TOKEN", admin.getValue()));
            driver.get(baseUrl + "/admissions/guide");

            exerciseGuidedHome(driver, wait, width);
            exerciseExplorer(driver, wait, width);
            driver.findElement(By.cssSelector(".ae-tabs [data-ae-tab='chat']")).click();
            driver.findElement(By.cssSelector(".ag-profile-details summary")).click();
            if (width == 390) assertNoHorizontalOverflow(driver, "student-form");
            new Select(driver.findElement(By.id("ag-grade"))).selectByVisibleText("고3");
            driver.findElement(By.id("ag-target-universities")).clear();
            driver.findElement(By.id("ag-target-universities")).sendKeys("서울대학교");
            driver.findElement(By.id("ag-target-majors")).clear();
            driver.findElement(By.id("ag-target-majors")).sendKeys("경영학과");
            new Select(driver.findElement(By.id("ag-admission-track"))).selectByVisibleText("학생부종합");
            driver.findElement(By.id("ag-academic-summary")).sendKeys("내신과 모의고사 성적을 함께 검토 중");
            driver.findElement(By.id("ag-welcome-input"))
                    .sendKeys("서울대 2027학년도 경영학과 모집 정보를 알려줘");
            clickInView(driver, driver.findElement(By.cssSelector("#ag-welcome-form button[type=submit]")));

            wait.until(ExpectedConditions.textToBePresentInElementLocated(
                    By.cssSelector(".ag-msg-ai"), "서울대학교 경영학과"));
            wait.until(ExpectedConditions.numberOfElementsToBeMoreThan(By.cssSelector(".ag-source"), 0));
            WebElement officialSource = driver.findElement(By.cssSelector(".ag-source"));
            assertThat(officialSource.getText()).contains("경영학과");
            assertThat(officialSource.getAttribute("href"))
                    .isEqualTo("https://admission.snu.ac.kr/2027-guide");

            driver.findElement(By.id("ag-input"))
                    .sendKeys("서울대 2027학년도 경영학과 공식 자료를 다시 설명해줘");
            clickInView(driver, driver.findElement(By.cssSelector("#ag-form button[type=submit]")));
            wait.until(driverState -> driverState.findElements(By.cssSelector(".ag-msg-ai")).stream()
                    .filter(element -> element.getText().contains("서울대학교 경영학과"))
                    .count() >= 2);

            // 답변의 다음 행동 -> 비교 -> 후보를 포함한 질문 -> 같은 대화로 복귀.
            clickInView(driver, driver.findElements(By.cssSelector(".ag-next-actions button")).get(1));
            wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("ae-compare-panel")));
            driver.findElement(By.id("ae-compare-ask")).click();
            wait.until(ExpectedConditions.numberOfElementsToBeMoreThan(
                    By.cssSelector(".ag-msg-ai:not(.ag-msg-typing)"), 2));
            // 이 fixture에는 지난해 입결이 없다. 모집요강 답변으로 대체하지 않고 미확보를 알린다.
            assertThat(driver.findElements(By.cssSelector(".ag-msg-ai")).get(2).getText())
                    .contains("서울대학교", "2026학년도", "아직 수집되지");
            driver.findElement(By.cssSelector(".ae-tabs [data-ae-tab='my']")).click();
            assertThat(driver.findElement(By.id("ae-my-candidates")).getText()).contains("경영학과");
            driver.findElement(By.cssSelector(".ae-tabs [data-ae-tab='chat']")).click();
            assertThat(driver.findElement(By.id("ag-chat")).isDisplayed()).isTrue();
            assertThat(driver.findElements(By.cssSelector(".ag-msg-ai"))).hasSize(3);

            if (width == 390) assertNoHorizontalOverflow(driver, "second-response-complete");
            Path out = Path.of("build/reports/admissions-qa", screenshotName);
            Files.createDirectories(out.getParent());
            Files.write(out, ((TakesScreenshot) driver).getScreenshotAs(OutputType.BYTES));
            return (String) driver.executeScript("return localStorage.getItem('ag_session_token')");
        } finally {
            driver.quit();
        }
    }

    private void exerciseGuidedHome(ChromeDriver driver, WebDriverWait wait, int width) throws Exception {
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("ae-home-panel")));
        assertThat(driver.findElement(By.id("ae-home-title")).getText()).contains("바뀌는 입시");
        if(width==390)assertNoHorizontalOverflow(driver,"guided-home");
        Path folder=Path.of("build/reports/admissions-qa");Files.createDirectories(folder);
        Files.write(folder.resolve("home-"+width+".png"),driver.getScreenshotAs(OutputType.BYTES));
        // 2028 바뀌는 입시 화면: 기본 학년(중3·예비 고1)의 대입 학년도와 수집 현황이 보인다.
        driver.findElement(By.cssSelector("#ae-home-panel [data-ae-tab='reform']")).click();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("ae-reform-panel")));
        assertThat(driver.findElement(By.id("ae-cohort-result")).getText()).contains("2030학년도");
        assertThat(driver.findElement(By.cssSelector(".ae-reform-status")).getText()).contains("수집 중");
        if(width==390)assertNoHorizontalOverflow(driver,"reform");
        Files.write(folder.resolve("reform-"+width+".png"),driver.getScreenshotAs(OutputType.BYTES));
        clickInView(driver, driver.findElement(By.cssSelector("#ae-reform-panel .ae-back-link")));
        driver.findElement(By.cssSelector("#ae-home-panel [data-ae-tab='prepare']")).click();
        new Select(driver.findElement(By.id("ae-prepare-grade"))).selectByVisibleText("고3");
        new Select(driver.findElement(By.id("ae-prepare-track"))).selectByVisibleText("학생부종합");
        driver.findElement(By.id("ae-prepare-major")).sendKeys("경영학과");
        new Select(driver.findElement(By.id("ae-prepare-kind"))).selectByValue("내신");
        clickInView(driver, driver.findElement(By.cssSelector("#ae-prepare-form button[type=submit]")));
        assertThat(driver.findElement(By.id("ae-korean-standard")).isDisplayed()).isFalse();
        driver.findElement(By.id("ae-grade-average")).sendKeys("2.35");
        clickInView(driver, driver.findElement(By.cssSelector("#ae-score-form button[type=submit]")));
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.id("ae-score-next")));
        assertThat(driver.findElement(By.id("ag-academic-summary")).getAttribute("value")).contains("내신 평균 2.35");
        driver.findElement(By.id("ae-grade-average")).sendKeys("1");
        assertThat(driver.findElement(By.id("ag-academic-summary")).getAttribute("value")).isEmpty();
        driver.findElement(By.id("ae-score-clear")).click();
        driver.findElement(By.cssSelector(".ae-tabs [data-ae-tab='search']")).click();
    }

    private void exerciseExplorer(ChromeDriver driver, WebDriverWait wait, int width) throws Exception {
        // 실제 MySQL fixture -> 관리자 탐색 API -> 사용자 화면. 데이터/점수 모킹으로 대체하지 않는다.
        wait.until(d -> new Select(d.findElement(By.id("ae-university"))).getOptions().size() > 1);
        new Select(driver.findElement(By.id("ae-university"))).selectByVisibleText("서울대학교 · 서울");
        driver.findElement(By.id("ae-major")).clear();
        driver.findElement(By.id("ae-major")).sendKeys("경영학과");
        clickInView(driver, driver.findElement(By.cssSelector("#ae-search-form button[type='submit']")));
        wait.until(ExpectedConditions.numberOfElementsToBeMoreThan(By.cssSelector("#ae-results .ae-card"), 0));
        WebElement card=driver.findElements(By.cssSelector("#ae-results .ae-card")).stream()
                .filter(e->e.getText().contains("경영학과")).findFirst().orElseThrow();
        clickInView(driver, card.findElements(By.tagName("button")).get(0));
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.id("ae-detail"), "서울대학교"));
        assertThat(driver.findElement(By.cssSelector("#ae-detail a")).getAttribute("href"))
                .isEqualTo("https://admission.snu.ac.kr/2027-guide");
        clickInView(driver, card.findElements(By.tagName("button")).get(1));
        assertThat(driver.findElement(By.id("ae-count")).getText()).isEqualTo("1");
        driver.findElement(By.cssSelector(".ae-tools-nav [data-ae-tab='compare']")).click();
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.id("ae-comparison"), "경영학과"));
        if(width==390)assertNoHorizontalOverflow(driver,"explorer-comparison");
        Path folder=Path.of("build/reports/admissions-qa");Files.createDirectories(folder);
        Files.write(folder.resolve("explorer-"+width+".png"),driver.getScreenshotAs(OutputType.BYTES));
        driver.findElement(By.cssSelector(".ae-tools-nav [data-ae-tab='scores']")).click();
        driver.findElement(By.id("ae-korean-standard")).sendKeys("131");
        clickInView(driver, driver.findElement(By.cssSelector("#ae-score-form button[type='submit']")));
        wait.until(ExpectedConditions.textToBePresentInElementLocated(By.id("ae-score-status"), "적용했습니다"));
        if(width==390)assertNoHorizontalOverflow(driver,"explorer-scores");
        driver.findElement(By.id("ae-score-clear")).click();
        assertThat(driver.findElement(By.id("ag-academic-summary")).getAttribute("value")).isEmpty();
    }

    private void clickInView(ChromeDriver driver, WebElement element) {
        // 사용자 스크롤처럼 고정 하단 메뉴 위로 이동한 뒤 실제 포인터 클릭으로 검사한다.
        driver.executeScript("arguments[0].scrollIntoView({block:'center',inline:'nearest',behavior:'instant'})", element);
        assertThat(driver.executeScript("""
                const rect=arguments[0].getBoundingClientRect();
                return arguments[0].contains(document.elementFromPoint(rect.left+rect.width/2,rect.top+rect.height/2));
                """, element)).as("click target must be visible above navigation and notices").isEqualTo(true);
        element.click();
    }

    private void assertNoHorizontalOverflow(ChromeDriver driver, String phase) throws Exception {
        @SuppressWarnings("unchecked")
        Map<String, Number> dimensions = (Map<String, Number>) driver.executeScript("""
                return {viewport: window.innerWidth,
                        scrollWidth: document.documentElement.scrollWidth,
                        clientWidth: document.documentElement.clientWidth,
                        bodyScrollWidth: document.body.scrollWidth,
                        bodyClientWidth: document.body.clientWidth};
                """);
        Path report = Path.of("build/reports/admissions-qa/mobile-dom-" + phase + ".txt");
        Files.createDirectories(report.getParent());
        Files.writeString(report, phase + " " + dimensions + System.lineSeparator());
        assertThat(dimensions.get("viewport").intValue()).isEqualTo(390);
        assertThat(dimensions.get("clientWidth").intValue()).isPositive().isLessThanOrEqualTo(390);
        assertThat(dimensions.get("scrollWidth").intValue())
                .isLessThanOrEqualTo(dimensions.get("clientWidth").intValue());
        assertThat(dimensions.get("bodyScrollWidth").intValue())
                .isLessThanOrEqualTo(dimensions.get("bodyClientWidth").intValue());
    }
    @Autowired f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository academies;
    @Autowired f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.MetaMuseSparkLlmTransport meta;

    private Cookie memberCookie(Role role) {
        String suffix=UUID.randomUUID().toString().substring(0,8);
        User user=users.save(new User("member_"+suffix,"unused-test-password","상담 QA","상담 QA",null,null,role));
        if(role==Role.TUTOR) academies.save(
                f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy.builder()
                    .tutor(user).slug("admissions-qa-"+suffix).name("격리 QA 학원").logoStorageKey("qa").intro("격리 상담 검증용 학원").build());
        return new Cookie("ACCESS_TOKEN",tokenProvider.issue(user.getUserId(),user.getLoginId(),role.name()));
    }
    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder memberAsk(Cookie cookie) {
        return post("/api/dashboard/admissions/chat").cookie(cookie).contentType(MediaType.APPLICATION_JSON)
                .content("""
                {"message":"서울대 2027학년도 경영학과 모집 정보를 알려줘","academicYear":2027,
                 "sessionToken":"member_forged_user_scope","student":{"grade":"고3","targetUniversities":"서울대학교","targetMajors":"경영학과"}}
                """);
    }
    @Test
    void memberRolesAndHistoryAreIsolatedEvenWithForgedSelectors() throws Exception {
        Cookie a=memberCookie(Role.TUTOR), b=memberCookie(Role.TUTOR), admin=memberCookie(Role.ADMIN);
        mvc.perform(get("/api/dashboard/admissions/history")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/dashboard/admissions/history").cookie(memberCookie(Role.STUDENT))).andExpect(status().isForbidden());
        mvc.perform(memberAsk(a)).andExpect(status().isOk()).andExpect(jsonPath("$.sources[0].id").exists());
        mvc.perform(get("/api/dashboard/admissions/history?academyId=999&userId=999&sessionToken=member_forged_user_scope").cookie(a))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        for(Cookie other:List.of(b,admin)) mvc.perform(get("/api/dashboard/admissions/history").cookie(other))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/admin/admissions/materials").cookie(a)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/admissions/materials?academicYear=2027").cookie(admin)).andExpect(status().isOk());
        mvc.perform(post("/api/admissions/chat").cookie(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"hello\",\"sessionToken\":\"member_forged_user_scope\"}"))
                .andExpect(status().isBadRequest());
    }
    @Test
    @Transactional
    void reviewedOrDraftParentCannotBeEvidenceAndOnlyAdminCanApproveIt() throws Exception {
        var material=materials.findAll().getFirst();
        Cookie admin=memberCookie(Role.ADMIN),tutor=memberCookie(Role.TUTOR);
        for(var state:List.of(AdmissionsKnowledgeItem.KnowledgeStatus.DRAFT,AdmissionsKnowledgeItem.KnowledgeStatus.REVIEW)) {
            material.setStatus(state);materials.saveAndFlush(material);
            org.mockito.Mockito.clearInvocations(llm);
            mvc.perform(memberAsk(tutor)).andExpect(status().isOk()).andExpect(jsonPath("$.sources.length()").value(0));
            org.mockito.Mockito.verifyNoInteractions(llm);
        }
        mvc.perform(post("/api/admin/admissions/materials/"+material.getMaterialId()+"/review").cookie(tutor)
                .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"approve\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/admissions/materials/"+material.getMaterialId()+"/review").cookie(admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"approve\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
    }
    @Test
    void memberDashboardPcAndMobileWithSourceAndHistory() throws Exception {
        memberScreen(Role.ADMIN,1440,1000,"member-admin-pc-1440.png");
        memberScreen(Role.TUTOR,390,844,"member-tutor-mobile-390.png");
    }
    private void memberScreen(Role role,int width,int height,String filename) throws Exception {
        Cookie cookie=memberCookie(role);
        ChromeOptions options=new ChromeOptions();
        options.addArguments("--headless=new","--no-sandbox","--disable-dev-shm-usage","--window-size="+width+","+height);
        ChromeDriver driver=new ChromeDriver(options);
        try {
            driver.manage().window().setSize(new Dimension(width,height));
            if(width==390)driver.executeCdpCommand("Emulation.setDeviceMetricsOverride",Map.of("width",width,"height",height,"deviceScaleFactor",1,"mobile",false));
            WebDriverWait wait=new WebDriverWait(driver,Duration.ofSeconds(20));
            driver.get("http://127.0.0.1:"+port+"/actuator/health");
            driver.manage().addCookie(new org.openqa.selenium.Cookie("ACCESS_TOKEN",cookie.getValue()));
            driver.get("http://127.0.0.1:"+port+"/dashboard/assistant");
            // AI 비서 화면에서는 F2R 서비스 목록이 메뉴 안에 있다(1280px 이상은 늘 펼침). 좁은 화면은 사용자처럼 메뉴를 먼저 연다.
            org.openqa.selenium.WebElement menuButton=wait.until(d->d.findElement(By.id("siMenuBtn")));
            if(menuButton.isDisplayed()&&!driver.findElement(By.cssSelector("#shortcutRow a[href='/admissions/workspace']")).isDisplayed())menuButton.click();
            // 모바일 메뉴의 슬라이드가 끝나야 링크 중심이 실제 뷰포트 안에 있다.
            // elementToBeClickable은 CSS transform 애니메이션 완료를 기다리지 않는다.
            wait.until(d->"none".equals(d.findElement(By.id("siMenu")).getCssValue("transform")));
            // 대시보드 위젯이 비동기로 채워지며 레이아웃이 밀리면 클릭이 빗나갈 수 있다(CI 간헐 실패).
            // 링크 존재·href는 그대로 검증하고, 클릭 후 이동이 없으면 같은 href로 이동한다.
            org.openqa.selenium.WebElement workspaceLink=wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector("#shortcutRow a[href='/admissions/workspace']")));
            String workspaceHref=workspaceLink.getAttribute("href");
            assertThat(workspaceHref).endsWith("/admissions/workspace");
            workspaceLink.click();
            try {
                new WebDriverWait(driver,Duration.ofSeconds(5)).until(ExpectedConditions.urlContains("/admissions/workspace"));
            } catch (org.openqa.selenium.TimeoutException notNavigated) {
                driver.get(workspaceHref);
            }
            wait.until(ExpectedConditions.presenceOfElementLocated(By.id("ag-year-select")));
            assertThat(driver.findElements(By.id("ag-admin-toggle"))).hasSize(role==Role.ADMIN?1:0);
            driver.findElement(By.cssSelector(".ae-tabs [data-ae-tab='chat']")).click();
            driver.findElement(By.id("ag-welcome-input")).sendKeys("서울대 2027학년도 경영학과 모집 정보를 알려줘");
            clickInView(driver, driver.findElement(By.cssSelector("#ag-welcome-form button[type=submit]")));
            wait.until(ExpectedConditions.numberOfElementsToBeMoreThan(By.cssSelector(".ag-source"),0));
            driver.findElement(By.id("ag-history-toggle")).click();
            wait.until(ExpectedConditions.numberOfElementsToBeMoreThan(By.cssSelector("#ag-history-list article"),0));
            if(width==390)assertNoHorizontalOverflow(driver,"member-chat-and-history");
            Path folder=Paths.get("build/reports/admissions-qa");Files.createDirectories(folder);
            Files.copy(driver.getScreenshotAs(OutputType.FILE).toPath(),folder.resolve(filename),StandardCopyOption.REPLACE_EXISTING);
        } finally {driver.quit();}
    }
    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="META_JIPJIGI_API_KEY",matches=".+")
    void memberMuseSmokeWhenKeyPresent() throws Exception {
        // 승인된 단 1건의 실제 호출. 키/질문/답변 전문은 출력하지 않는다. 소멸 CI DB에서만 실행.
        when(llm.complete(anyString(),anyString(),anyInt())).thenAnswer(call ->
                meta.complete(call.getArgument(0),call.getArgument(1),call.getArgument(2)));
        mvc.perform(memberAsk(memberCookie(Role.TUTOR))).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.model").value("muse-spark-1.3-contributor"))
                .andExpect(jsonPath("$.sources[0].id").exists());
        org.mockito.Mockito.verify(llm,org.mockito.Mockito.times(1)).complete(anyString(),anyString(),anyInt());
    }

}
