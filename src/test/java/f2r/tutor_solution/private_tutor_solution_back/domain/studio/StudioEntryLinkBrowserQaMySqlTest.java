package f2r.tutor_solution.private_tutor_solution_back.domain.studio;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.Role;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.Cookie;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * 홈페이지 → AI AGENT 제작협업실 진입 실제 화면 검증(PC 1440·모바일 390).
 *
 * <p>제작협업실 링크는 서버 접근 권한을 가진 계정의 메뉴에서만 나타난다. 직접 주소로 들어올 때도 서버가 접근을 확인한다.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT, properties = {
    "server.port=18094",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.task.scheduling.enabled=false",
    "app.jwt.secret=12345678901234567890123456789012",
    "app.jwt.cookie-name=ACCESS_TOKEN",
    "app.jwt.secure-cookie=false",
    "app.security.admin-session-binding.enabled=false"
})
class StudioEntryLinkBrowserQaMySqlTest {

  private static final String BASE = "http://127.0.0.1:18094";

  @Autowired JwtTokenProvider tokens;
  @Autowired UserRepository users;

  @Test
  void givenHomeOnPcAndMobile_whenOpeningStudio_thenChecksMenuAndServerAccess() throws Exception {
    // given
    String admin = token(Role.ADMIN, "studioqa_admin_");
    String tutor = token(Role.TUTOR, "studioqa_tutor_");
    // when / then
    scenario(1440, 1000, false, admin, tutor);
    scenario(390, 844, true, admin, tutor);
  }

  private void scenario(int width, int height, boolean mobile, String admin, String tutor) throws Exception {
    ChromeOptions options = new ChromeOptions();
    options.addArguments("--headless=new", "--no-sandbox", "--disable-dev-shm-usage", "--window-size=" + width + "," + height);
    ChromeDriver driver = new ChromeDriver(options);
    try {
      driver.manage().window().setSize(new Dimension(width, height));
      if (mobile) driver.executeCdpCommand("Emulation.setDeviceMetricsOverride", Map.of("width", width, "height", height, "deviceScaleFactor", 1, "mobile", true));
      WebDriverWait wait = new WebDriverWait(driver, Duration.ofSeconds(20));
      JavascriptExecutor js = driver;

      driver.get(BASE + "/");
      assertThat(driver.findElement(By.cssSelector("[data-account-menu]")).isDisplayed()).isFalse();
      driver.get(BASE + "/ai-agent-studio");
      wait.until(d -> d.findElement(By.cssSelector("[data-login-modal]")).isDisplayed());
      assertThat(URI.create(driver.getCurrentUrl()).getPath()).isEqualTo("/");
      assertThat(js.executeScript("return window.__f2rLoginReturnUrl;")).isEqualTo("/ai-agent-studio");

      driver.manage().addCookie(new Cookie("ACCESS_TOKEN", admin));
      driver.get(BASE + "/");
      openAccountMenu(driver, wait);
      clickVisible(driver, wait, By.cssSelector("[data-account-menu] [data-studio-entry]"));
      waitStudio(driver, wait);
      shot(driver, (mobile ? "mobile-390" : "pc-1440") + "-studio.png");
      driver.get(BASE + "/");
      assertThat(js.executeScript("return document.documentElement.scrollWidth<=window.innerWidth;")).isEqualTo(true);
      shot(driver, (mobile ? "mobile-390" : "pc-1440") + "-home.png");

      driver.manage().deleteCookieNamed("ACCESS_TOKEN");
      driver.manage().addCookie(new Cookie("ACCESS_TOKEN", tutor));
      driver.get(BASE + "/");
      openAccountMenu(driver, wait);
      assertThat(driver.findElement(By.cssSelector("[data-account-menu] [data-studio-entry]")).isDisplayed()).isFalse();
      driver.get(BASE + "/ai-agent-studio");
      wait.until(d -> String.valueOf(js.executeScript("return document.body.innerText;")).contains("관리자와 지정된 운영 계정만"));
      assertThat(driver.getTitle()).doesNotContain("제작 스튜디오");
    } finally {
      driver.quit();
    }
  }

  private static void openAccountMenu(ChromeDriver driver, WebDriverWait wait) {
    skipWorldIntro(driver, wait);
    clickVisible(driver, wait, By.cssSelector("[data-account-menu-trigger]"));
  }

  /**
   * 홈 세계관 영상(f2r_home_world.js, #1387·#1392)은 방문 첫 화면을 덮는다(영상 주소 확인 뒤 비동기로 열림).
   * 이 테스트는 계정 메뉴만 보므로, 「이번 방문에 이미 봄」 표시를 넣고 다시 불러 영상이 열리지 않게 한다.
   */
  private static void skipWorldIntro(ChromeDriver driver, WebDriverWait wait) {
    if (driver.findElements(By.cssSelector("[data-world-intro]")).isEmpty()) return;
    ((JavascriptExecutor) driver).executeScript("sessionStorage.setItem('f2r.worldIntroSeen','1');");
    driver.navigate().refresh();
    wait.until(d -> "complete".equals(((JavascriptExecutor) d).executeScript("return document.readyState;")));
  }

  private static void clickVisible(ChromeDriver driver, WebDriverWait wait, By by) {
    WebElement el = wait.until(d -> {
      WebElement e = d.findElement(by);
      return e.isDisplayed() ? e : null;
    });
    ((JavascriptExecutor) driver).executeScript("arguments[0].scrollIntoView({block:'center'});", el);
    el.click();
  }

  private static void waitStudio(ChromeDriver driver, WebDriverWait wait) {
    wait.until(d -> URI.create(d.getCurrentUrl()).getPath().equals("/ai-agent-studio"));
    wait.until(d -> d.getTitle().contains("제작 스튜디오"));
  }

  private static void shot(ChromeDriver driver, String name) throws Exception {
    Path folder = Paths.get("build/reports/studio-entry-qa");
    Files.createDirectories(folder);
    Files.copy(driver.getScreenshotAs(OutputType.FILE).toPath(), folder.resolve(name), StandardCopyOption.REPLACE_EXISTING);
  }

  private String token(Role role, String prefix) {
    String suffix = UUID.randomUUID().toString().substring(0, 8);
    User user = users.save(new User(prefix + suffix, "unused-test-password", "제작협업실 QA", "제작협업실 QA", null, null, role));
    return tokens.issue(user.getUserId(), user.getLoginId(), role.name());
  }
}
