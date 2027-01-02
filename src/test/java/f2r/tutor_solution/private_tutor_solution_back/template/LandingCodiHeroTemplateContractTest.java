package f2r.tutor_solution.private_tutor_solution_back.template;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 홈 화면 계약. 첫 화면은 앱 시작(2026-12-27 원장 결정), 아래 「코디 더 알아보기」의 접힌 칸은 2026-12-03 시안 C2 그대로다.
 * 주인공은 새싹 코디(무대 한가운데), 세븐은 뒤 배경, 말풍선·상태창은 보조, 상태창 숫자는 실증 구역의 실제 기록과 같다.
 */
class LandingCodiHeroTemplateContractTest {

  private static String read(String path) throws IOException {
    try (InputStream in = LandingCodiHeroTemplateContractTest.class.getClassLoader().getResourceAsStream(path)) {
      assertThat(in).as(path).isNotNull();
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  @Test
  @DisplayName("given 홈 템플릿 when 첫 칸을 보면 then 소개 영상이 먼저 있고(지우지 않음) 같은 칸에 코디 켜기·코디 앱(상태창·퀘스트·코디·말 칩·쇼츠 칸)이 있으며, 세븐은 장식(aria-hidden) 배경이다")
  void givenHome_whenIntroRead_thenVideoThenCodiApp() throws IOException {
    // given
    String html = read("templates/public/landing_codi.html");
    // when
    String intro = html.substring(html.indexOf("id=\"intro\""), html.indexOf("id=\"how\""));
    assertThat(html.indexOf("id=\"coordinator\"")).isLessThan(html.indexOf("id=\"intro\""));
    String proof = html.substring(html.indexOf("id=\"proof\""), html.indexOf("id=\"contact\""));
    // then
    assertThat(intro.indexOf("data-gate-promo")).isPositive().isLessThan(intro.indexOf("data-codi-app"));
    assertThat(intro).contains(
        "data-gate-playlist=\"/video/shorts/p1-prologue-park,/video/shorts/p2-prologue-suni,/video/shorts/ep01-attend,/video/shorts/ep02-photo-grading,/video/shorts/ep04-naesin-jikbo,/video/shorts/ep08-tuition\"", "data-codi-gate", "data-codi-skip-intro>건너뛰고 코디 켜기</a>",
        "data-codi-on hidden>코디 켜기</a>", "data-codi-back>소개 영상 다시 보기</button>", "상태창 · 원장님", "학원장 Lv.1",
        "원장님, 오늘 퀘스트 3개 있어요", "data-codi-say=\"attend\">김민수 출석", "data-codi-say=\"grade\">채점해 줘",
        "data-codi-say=\"tuition\">12월 수강료 안 낸 학생?", "data-codi-player", "data-codi-next hidden>다음 퀘스트",
        "<b>레벨업! 학원장 Lv.2</b>", "href=\"/codi/consult\"", "alt=\"F2R 코디\"",
        "<div class=\"f2r-hero-seven\" aria-hidden=\"true\">",
        "<div class=\"f2r-intro-codi\" aria-hidden=\"true\"><img src=\"/img/agents/codi/idle-loop.webp\"");
    assertThat(proof).contains("<dd>2<small>분</small></dd>", "<dd class=\"is-pair\">95.2% · 96.8%</dd>", "<dd>5<small>분</small></dd>");
    assertThat(html).doesNotContain("예시");
    // 2026-12-05 원장 지시: 예전 F2R 영상(gate/codi·promo)은 홈에서 뺀다 — 세계관 영상과 코디 설명 쇼츠만
    assertThat(html).doesNotContain("/video/gate/codi", "/video/gate/promo", ",codi,promo");
  }

  @Test
  @DisplayName("given 쇼츠 1~13편 when 홈 템플릿을 보면 then 모두 영상(poster·mp4, preload none)으로 연결되고(대화 장면 없음) 모든 칸 머리는 「퀘스트 N · 기능」이다")
  void givenShorts_whenRead_thenQuestHeadersAndVideos() throws IOException {
    // given
    String html = read("templates/public/landing_codi.html");
    // when / then
    for (String[] v : new String[][] {{"1", "ep01-attend"}, {"2", "ep02-photo-grading"}, {"3", "ep03-student-record"},
        {"4", "ep04-naesin-jikbo"}, {"5", "ep05-testprep"}, {"6", "ep06-hit-report"}, {"7", "ep07-phone-lecture"},
        {"8", "ep08-tuition"}, {"9", "ep09-ledger"}, {"10", "ep10-admissions"}, {"11", "ep11-parent-notice"},
        {"12", "ep12-school-exam"}, {"13", "ep13-school-teacher"}, {"14", "ep14-gov-support"}, {"15", "ep15-mock-exam"}}) {
      String card = html.substring(html.indexOf("id=\"short-" + v[0] + "\""));
      card = card.substring(0, card.indexOf("</article>"));
      assertThat(card).contains("preload=\"none\" data-fold-poster=\"/video/shorts/" + v[1] + ".jpg\"", "src=\"/video/shorts/" + v[1] + ".mp4\"")
          .doesNotContain("data-scene");
      assertThat(getClass().getResource("/static/video/shorts/" + v[1] + ".mp4")).as(v[1]).isNotNull();
    }
    assertThat(html).contains("<span>퀘스트 1 · 출결코디</span>", "<span>퀘스트 13 · 학교코디</span>");
  }

  @Test
  @DisplayName("given 정부지원코디·모의고사코디 when 홈 사용 설명서를 보면 then 14·15편 칸이 13편 뒤에 있고 목차에서 이어지며, 신청·발송은 원장이 직접이라고 적혀 있다")
  void givenGovAndMockExamCards_whenRead_thenCards14And15AfterSchool() throws IOException {
    // given
    String html = read("templates/public/landing_codi.html");
    // when
    int c13 = html.indexOf("id=\"short-13\"");
    int c14 = html.indexOf("id=\"short-14\"");
    int c15 = html.indexOf("id=\"short-15\"");
    String card14 = html.substring(c14, html.indexOf("</article>", c14));
    String card15 = html.substring(c15, html.indexOf("</article>", c15));
    // then
    assertThat(c13).isLessThan(c14);
    assertThat(c14).isLessThan(c15);
    assertThat(html).contains("<a href=\"#short-14\">정부지원코디</a>", "<a href=\"#short-15\">모의고사코디</a>");
    assertThat(card14).contains("<span>퀘스트 14 · 정부지원코디</span>", "신청은 원장님이 직접");
    assertThat(card15).contains("<span>퀘스트 15 · 모의고사코디</span>", "카카오톡 공유", "학생부에 자동 기록");
  }

  @Test
  @DisplayName("given 사업계획서코디 when 홈 사용 설명서를 보면 then 16편 칸이 15편 뒤에 있고 목차에서 이어지며, 포스터·영상이 있고 제출은 원장이 직접이라고 적혀 있다")
  void givenBizplanCard_whenRead_thenCard16AfterMockExam() throws IOException {
    // given
    String html = read("templates/public/landing_codi.html");
    // when
    int c15 = html.indexOf("id=\"short-15\"");
    int c16 = html.indexOf("id=\"short-16\"");
    String card16 = html.substring(c16, html.indexOf("</article>", c16));
    // then
    assertThat(c15).isLessThan(c16);
    assertThat(html).contains("<a href=\"#short-16\">사업계획서코디</a>");
    assertThat(card16).contains("<span>퀘스트 16 · 사업계획서코디</span>", "poster=\"/video/shorts/ep16-bizplan.jpg\"", "제출은 원장님이 직접");
    assertThat(getClass().getResource("/static/video/shorts/ep16-bizplan.jpg")).isNotNull();
    assertThat(card16).contains("<source src=\"/video/shorts/ep16-bizplan.mp4\" type=\"video/mp4\">", "data-short-sound");
    assertThat(getClass().getResource("/static/video/shorts/ep16-bizplan.mp4")).isNotNull();
  }

  @Test
  @DisplayName("given 원천기술 쇼츠 7편(t0~t6) when 홈 원천기술 구역을 보면 then 쇼츠 묶음(data-codi-shorts) 안에 영상으로 순서대로 연결되고 파일이 있다")
  void givenTechShorts_whenTechSectionRead_thenVideosInOrder() throws IOException {
    // given
    String html = read("templates/public/landing_codi.html");
    String[] files = {"t0-summary", "t1-dynamic-density", "t2-dimension-compute", "t3-axis-recovery", "t4-five-roles", "t5-two-channels", "t6-blueprint"};
    // when
    String tech = html.substring(html.indexOf("id=\"tech\""), html.indexOf("id=\"proof\""));
    // then
    assertThat(tech).contains("data-codi-shorts");
    int last = -1;
    for (String f : files) {
      int at = tech.indexOf("poster=\"/video/shorts/" + f + ".jpg\"");
      assertThat(at).as(f).isGreaterThan(last);
      assertThat(tech).contains("src=\"/video/shorts/" + f + ".mp4\"");
      assertThat(getClass().getResource("/static/video/shorts/" + f + ".mp4")).as(f).isNotNull();
      last = at;
    }
  }

  @Test
  @DisplayName("given 홈 CSS when 디자인 시스템 적용분을 보면 then 토큰 값과 코디 우선 규칙(z-index), 밝은 종이 바탕, 원장 선택 글꼴(나눔스퀘어라운드, 우리 서버)이 있다")
  void givenHomeCss_whenRead_thenDesignSystemTokensAndCodiRulesExist() throws IOException {
    // given
    String css = read("static/css/f2r_home.css");
    String html = read("templates/public/landing_codi.html");
    // when / then
    assertThat(css).contains("--bg-000: #0b1418", "--holo: #3fe0d0", "--action: #1a7a6a", "--lamp: #f2b866",
        ".f2r-hero-seven { position: absolute; inset: 0; z-index: 0;",
        "--paper-000: #fafbf7", ".f2r-header { background: #fff;", ".f2r-proof { background: var(--paper-200);",
        "[data-codi-gate][data-codi-mode=\"video\"] .codi-phone { display: none; }");
    assertThat(html).contains("/fonts/nanum-square-round/NanumSquareRoundEB.woff2").doesNotContain("fonts.googleapis.com/css2?family=Jua");
    assertThat(css).contains("--font-round: \"NanumSquareRound\"", "font-family: \"NanumSquareRound\"; src: url(\"/fonts/nanum-square-round/NanumSquareRoundR.woff2\")");
    for (String w : new String[] {"R", "B", "EB"}) {
      assertThat(getClass().getResource("/static/fonts/nanum-square-round/NanumSquareRound" + w + ".woff2")).as(w).isNotNull();
    }
  }

  @Test
  @DisplayName("given 사업계획서 기준(2026-12-03) when 원장님·선생님 칸을 보면 then 슬로건 「내 일을 해주는 AI 코디」가 있고 상담하기 버튼은 없으며 '학원 전용'이라는 말은 없다. 첫 화면 제목은 앱이다(2026-12-27 원장 결정)")
  void givenBizPlanPositioning_whenHeroRead_thenCodiIsNotAcademyOnly() throws IOException {
    // given
    String html = read("templates/public/landing_codi.html");
    // when
    String hero = html.substring(html.indexOf("id=\"coordinator\""), html.indexOf("id=\"how\""));
    // then
    String top = html.substring(html.indexOf("id=\"coordinator\""), html.indexOf("id=\"naesin\""));
    assertThat(top).contains("내 일을 해주는 AI 코디", "data-open-codi>코디 미리 보기</a>", "href=\"/teacher\">앱 시작하기</a>").doesNotContain("상담하기");
    assertThat(html).containsOnlyOnce("<h1").contains("<h1 id=\"hero-title\">학원과 학생을<br>앱 하나로 잇습니다</h1>");
    assertThat(hero).doesNotContain("학원 전용", "뮤즈", "피클");
  }

  @Test
  @DisplayName("given 공개 랜딩 when 코디 소개를 열면 then 앱과 사용 설명서는 보이고 커넥터 안내와 바로가기는 없다")
  void givenPublicLanding_whenRead_thenShowsCodiAppWithoutConnectorGuide() throws IOException {
    // given
    String html = read("templates/public/landing_codi.html");
    // when
    var page = Jsoup.parse(html);
    // then
    assertThat(page.select("#codi-app")).hasSize(1);
    assertThat(page.select("#how")).hasSize(1);
    assertThat(page.select("#connect, a[href$=#connect], script[src*=/js/codi_guide.js]")).isEmpty();
    assertThat(html).doesNotContain("fragments/codi_connection_guide");
  }
  @Test
  @DisplayName("given 내부 구성·원가 대외비(원장 2026-12-27) when 공개 랜딩을 보면 then 세븐·모델 회사 이름과 채점 원가가 주석까지 어디에도 없다")
  void givenInternalNamesConfidential_whenLandingRead_thenNothingShown() throws IOException {
    // given / when
    String html = read("templates/public/landing_codi.html");
    // then
    assertThat(html).doesNotContain("세븐", "약 150원", "클로드", "AWS", "아마존");
  }

  @Test
  @DisplayName("given 원장 결정(2026-12-27) when 첫 화면과 가격 칸을 보면 then 두 앱 시작 단추가 먼저 있고, 가격은 무료 횟수의 기준 앱과 서버의 값·기한을 적는다")
  void givenAppsFirst_whenRead_thenStartButtonsAndPrices() throws IOException {
    // given
    var page = Jsoup.parse(read("templates/public/landing_codi.html"));
    // when
    String price = page.select("#price").text();
    // then
    assertThat(page.select("main > section").eachAttr("id")).startsWith("harbor", "start");
    assertThat(page.select("#start .fr-act a").eachAttr("href")).containsExactly("/teacher", "/student");
    assertThat(price).contains("학생 앱에서 하루 10번 무료", "10포인트", "50포인트", "100포인트", "1문항 100포인트",
        "40문항 6,000포인트", "80문항 10,000포인트", "1,500포인트", "1년 동안", "한 달 동안");
    assertThat(page.select("#price a[href=/policies/refunds]")).hasSize(1);
  }

  @Test
  @DisplayName("given 앱 시작 칸 when 홈을 보면 then 제목이 시작 단추보다 먼저이고, 숫자는 그 칸에 없고 근거 글과 함께 있다")
  void givenStart_whenRead_thenTitleFirstAndNumbersWithEvidence() throws IOException {
    // given
    var page = Jsoup.parse(read("templates/public/landing_codi.html"));
    // when
    String start = page.select("#start").html();
    // then
    assertThat(start.indexOf("<h1")).isLessThan(start.indexOf("fr-act")).isNotNegative();
    assertThat(page.select("#start").text()).doesNotContain("%", "문항");
    assertThat(page.select("#real").text()).contains("135문항 2분", "2026년 11월 23일", "95.2% · 96.8%").doesNotContain("93~97");
    assertThat(page.select("#real a").eachAttr("href")).containsExactly(
        "https://blog.naver.com/apgujungeduholic/224463820746", "https://blog.naver.com/apgujungeduholic/224472061838");
    assertThat(page.select("#play, #parent, #newstart")).hasSize(3);
    assertThat(page.select("#parent a[href=tel:02-6324-1453]")).hasSize(1);
    assertThat(page.select("#price").text()).contains("F2R 재원생은 무료");
  }

  @Test
  @DisplayName("given 고등 강의 칸(2026-12-29 원장) when 고3 EBS 쪽을 보면 then 홈 메뉴와 별빛포구에서 이어지고, 수능특강 자료 셋이 커리큘럼보다 먼저 나오며, EBS 자료가 아님을 적는다")
  void givenHighSchoolSection_whenRead_thenMaterialsBeforeCurriculum() throws IOException {
    // given
    var page = Jsoup.parse(read("templates/public/study/room.html"));
    // when
    var high = page.select("#high");
    String html = high.html();
    // then
    var home = Jsoup.parse(read("templates/public/landing_codi.html"));
    assertThat(home.select("nav a[href=/study/high/ebs]")).hasSize(1);
    assertThat(home.select("#harbor a[href=/study/high/ebs]")).hasSize(1);
    assertThat(high.select(".fh-set h3").eachText()).containsExactly("해설지", "워크북", "변형문제");
    assertThat(html.indexOf("fh-set")).isLessThan(html.indexOf("id=\"high-plan\"")).isNotNegative();
    assertThat(high.text()).contains("1~3강 무료", "지문 하나에 200포인트", "1강 500포인트", "1문항 100포인트", "EBS가 만들거나 확인한 자료가 아닙니다");
    assertThat(home.select("#price").text()).contains("1문항 100포인트", "지문 하나에 200포인트", "1강 500포인트");
    var sample = Jsoup.parse(read("templates/public/study/high.html"));
    assertThat(high.select(".fh-look").eachAttr("href")).allSatisfy(h -> assertThat(sample.select(h.substring(h.indexOf('#')))).hasSize(1));
    assertThat(sample.select("img[src^=/images/high/]").eachAttr("src")).hasSize(9)
        .allSatisfy(src -> assertThat(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/static" + src))).isTrue());
  }

  @Test
  @DisplayName("given 고3 수학 칸(2026-12-29 원장 「시안대로 올리기」) when 고등 강의를 보면 then 영어 자료 뒤, 커리큘럼 앞에 무료로 나오고 목록으로 이어진다")
  void givenHighMath_whenRead_thenFreeBetweenEnglishAndCurriculum() throws IOException {
    // given
    var high = Jsoup.parse(read("templates/public/study/room.html")).select("#high");
    // when
    String html = high.html();
    var math = high.select("#high-math");
    // then
    assertThat(html.indexOf("id=\"high-math\"")).isGreaterThan(html.indexOf("fh-set")).isLessThan(html.indexOf("id=\"high-plan\""));
    assertThat(math.text()).contains("고3 수학 대단원 마무리", "무료", "첫 단원은 로그인 없이, 나머지는 로그인하면 받습니다.").doesNotContain("포인트");
    assertThat(math.select("a.fr-btn").eachAttr("href")).containsExactly("/study/high/math#first", "/study/high/math", "/study/high/math/explog/video");
    assertThat(math.select("img").eachAttr("src")).isNotEmpty()
        .allSatisfy(src -> assertThat(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/static" + src))).isTrue());
  }

  @Test
  @DisplayName("given 처음부터 수학 칸(2026-12-30 원장 「시안 자리대로 올리세요」) when 고등 강의를 보면 then 국어 뒤, 고3 수학 앞에 나오고 시작 확인과 커리큘럼으로 이어진다")
  void givenHighZero_whenRead_thenBeforeHighMath() throws IOException {
    // given
    var high = Jsoup.parse(read("templates/public/study/room.html")).select("#high");
    var list = Jsoup.parse(read("templates/public/study/high_zero.html"));
    // when
    String html = high.html();
    var zero = high.select("#high-zero");
    // then
    assertThat(html.indexOf("id=\"high-zero\"")).isGreaterThan(html.indexOf("id=\"high-korean\"")).isLessThan(html.indexOf("id=\"high-math\""));
    assertThat(zero.text()).contains("처음부터 수학", "1단계 무료", "1회는 로그인 없이 봅니다.").doesNotContain("포인트");
    assertThat(zero.select("a").eachAttr("href")).containsExactly("/study/high/zero#start", "/study/high/zero#plan", "/study/high/zero/1");
    assertThat(list.select("#start, #plan, #lessons")).hasSize(3);
    assertThat(zero.select("img").eachAttr("src")).hasSize(2)
        .allSatisfy(src -> assertThat(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/static" + src))).isTrue());
  }

  @Test
  @DisplayName("given 별빛포구(2027-01-02 원장 지시) when 첫 칸을 보면 then 교육 콘텐츠만 있고, 고3 EBS와 예비 고1이 맨 앞이며, 건물과 목록이 짝을 이룬다")
  void givenHarbor_whenRead_thenStudyOnlyAndHigh3First() throws IOException {
    // given
    var harbor = Jsoup.parse(read("templates/public/landing_codi.html")).select("#harbor");
    // when
    var groups = harbor.select(".fb-group").eachText();
    var links = harbor.select("a.fb-row").eachAttr("href");
    // then
    assertThat(groups).containsExactly("고3 EBS", "예비 고1", "고3 수학·수능", "중등 영어", "중등 수학", "토플·SAT");
    assertThat(harbor.select(".fb-pin").eachText()).isEqualTo(groups);
    assertThat(harbor.select(".fb-pin").eachAttr("data-place")).isEqualTo(harbor.select(".fb-group").eachAttr("data-place"));
    assertThat(harbor.select("a.fb-row").eachAttr("data-place").stream().distinct().toList()).isEqualTo(harbor.select(".fb-group").eachAttr("data-place"));
    assertThat(links).startsWith("/study/high/ebs", "/study/high/korean", "/study/w/1-1", "/study/high/grade1", "/study/").doesNotHaveDuplicates()
        .contains("/study/high/math", "/study/high/zero", "/csat/2027-english", "/naesintest", "/learn", "/study/middle/math",
            "/study/middle/toefl", "/testprep", "/testprep/sat", "/study/high/sat-ap")
        .doesNotContain("/teacher", "/student");
    assertThat(harbor.select("a[href=/study/high/korean] em.is-later").text()).isEqualTo("3월부터");
    assertThat(harbor.text()).doesNotContain("상담", "가격");
    for (String file : new String[] {"map.webp", "codi.webp"}) assertThat(getClass().getResource("/static/images/home/harbor/" + file)).as(file).isNotNull();
  }

  @Test
  @DisplayName("given 고등 강의 when 요약영상 칸을 보면 then 견본 영상·요약본으로 이어지고 값이 가격 칸과 같다")
  void highShortSummary() throws Exception {
    // given
    var page = Jsoup.parse(read("templates/public/study/room.html"));
    // when
    var box = page.select("#high #high-short");
    // then
    assertThat(box.select("a.fr-btn").eachAttr("href")).containsExactly("/wiki/high-english/13-4", "/wiki/high-summary/high-korean-wonga",
        "/wiki/high-summary/high-math-arithmetic", "/wiki/high-english/13-4/summary.pdf",
        "/wiki/high-summary/high-korean-wonga.pdf", "/wiki/high-summary/high-math-arithmetic.pdf");
    assertThat(box.select("a.fm-v").eachAttr("href")).containsExactly("/wiki/high-english/13-4",
        "/wiki/high-summary/high-korean-wonga", "/wiki/high-summary/high-math-arithmetic");
    assertThat(box.text()).contains("긴 강의를 볼 시간이 없을 때", "1~3강 무료", "4강부터 1강에 1,000포인트", "회원이면 무료로");
    assertThat(Jsoup.parse(read("templates/public/landing_codi.html")).select("#price").text()).contains("내신 영상과 요약본 1~3강 무료, 4강부터 1강 1,000포인트");
    for (String src : box.select("img").eachAttr("src")) {
      assertThat(getClass().getResource("/static" + src)).as(src).isNotNull();
    }
  }

  @Test
  @DisplayName("given 고3 국어 칸(2026-12-29 원장 「둘 다 올리기」) when 고등 강의를 보면 then 영어 뒤 수학 앞에 나오고, 정하지 않은 값 없이 견본으로 이어진다")
  void givenHighKorean_whenRead_thenBetweenEnglishAndMathWithSamples() throws IOException {
    // given
    var high = Jsoup.parse(read("templates/public/study/room.html")).select("#high");
    var sample = Jsoup.parse(read("templates/public/study/high_korean.html"));
    // when
    String html = high.html();
    var korean = high.select("#high-korean");
    // then
    assertThat(html.indexOf("id=\"high-korean\"")).isGreaterThan(html.indexOf("fh-set")).isLessThan(html.indexOf("id=\"high-math\""));
    assertThat(korean.text()).contains("고3 EBS 국어", "3월부터", "견본은 로그인 없이 봅니다.").doesNotContain("포인트");
    assertThat(korean.select("a.fr-btn").eachAttr("href")).containsExactly("/study/high/korean");
    assertThat(sample.select("nav a").eachAttr("href")).containsExactly("#lit", "#read").allSatisfy(h -> assertThat(sample.select(h)).hasSize(1));
    assertThat(sample.text()).contains("EBS가 만들거나 확인한 자료가 아닙니다");
    var images = new java.util.ArrayList<>(korean.select("img").eachAttr("src"));
    images.addAll(sample.select("img[src^=/images/high/]").eachAttr("src"));
    assertThat(images).hasSize(8).allSatisfy(src -> assertThat(java.nio.file.Files.exists(java.nio.file.Path.of("src/main/resources/static" + src))).isTrue());
  }

  @Test
  void 중학교_교과과정과_토플_칸은_강의_아래에_있고_비법과_공식을_나눈다() throws Exception {
    String html = read("templates/public/study/room.html");
    var page = Jsoup.parse(html);
    var s = page.select("#middle-ibt");
    assertThat(s).hasSize(1);
    assertThat(html.indexOf("id=\"lecture\"")).isLessThan(html.indexOf("id=\"middle-ibt\""));
    assertThat(s.select(".fi-link tbody tr")).hasSize(9);
    assertThat(s.select(".fi-way h4").eachText()).containsExactly("읽기", "듣기", "쓰기", "말하기");
    assertThat(s.select(".fi-plan b").eachText()).containsExactly("중1", "중2", "중3");
    assertThat(s.select("a.fr-btn").eachAttr("href")).containsExactly("/testprep");
    assertThat(s.text()).contains("수험자 비법 표시는 공식 규정이 아니라", "ETS가 만들거나 확인한 자료가 아닙니다");
  }

  @Test
  void 고등학교_교과과정과_SAT_AP_칸은_토플_칸_아래에_있고_상표와_학생부_안내를_적는다() throws Exception {
    String html = read("templates/public/study/room.html");
    var page = Jsoup.parse(html);
    var s = page.select("#high-sat-ap");
    assertThat(s).hasSize(1);
    assertThat(html.indexOf("id=\"middle-ibt\"")).isLessThan(html.indexOf("id=\"high-sat-ap\""));
    assertThat(s.select(".fi-link tbody tr")).hasSize(8);
    assertThat(s.select("a.fr-btn").eachAttr("href")).containsExactly("/testprep/sat");
    assertThat(s.text()).contains("학교생활기록부에 적을 수 없습니다", "College Board의 상표이며");
  }

  @Test
  void 토플_칸의_짧은_영상_22편은_서로_다른_유튜브_주소로_새_창에_열린다() throws Exception {
    var links = Jsoup.parse(read("templates/public/study/room.html")).select("#middle-ibt .fi-vid a");
    assertThat(links.eachAttr("href")).hasSize(22).doesNotHaveDuplicates()
        .allMatch(u -> u.matches("https://youtube\\.com/shorts/[A-Za-z0-9_-]{11}"));
    assertThat(links.eachAttr("rel")).hasSize(22).containsOnly("noopener");
  }
}
