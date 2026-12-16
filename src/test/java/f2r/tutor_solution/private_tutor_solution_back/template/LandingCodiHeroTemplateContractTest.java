package f2r.tutor_solution.private_tutor_solution_back.template;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 홈 첫 화면 계약(2026-12-03 원장 선택 시안 C2, F2R 코디 디자인 시스템).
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
    String proof = html.substring(html.indexOf("id=\"proof\""), html.indexOf("id=\"students\""));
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
    assertThat(proof).contains("<dd>2<small>분</small></dd>", "<dd>93~97<small>%</small></dd>", "<dd>5<small>분</small></dd>");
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
      assertThat(card).contains("preload=\"none\" poster=\"/video/shorts/" + v[1] + ".jpg\"", "src=\"/video/shorts/" + v[1] + ".mp4\"")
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
  @DisplayName("given 사업계획서 기준(2026-12-03) when 첫 화면 문구를 보면 then 슬로건 「내 일을 해주는 AI 코디」 한 줄만 있고(상담하기 버튼 없음) '학원 전용'이라는 말은 없다(원장 지시: 첫 화면 글 최소)")
  void givenBizPlanPositioning_whenHeroRead_thenCodiIsNotAcademyOnly() throws IOException {
    // given
    String html = read("templates/public/landing_codi.html");
    // when
    String hero = html.substring(html.indexOf("id=\"coordinator\""), html.indexOf("id=\"how\""));
    // then
    String top = html.substring(html.indexOf("id=\"coordinator\""), html.indexOf("id=\"intro\""));
    assertThat(top).contains("<h1 id=\"hero-title\">내 일을 해주는 AI 코디</h1>").doesNotContain("상담하기", "<a ");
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
  @DisplayName("given 세븐 대외비(원장 2026-12-15) when 공개 랜딩을 보면 then 세븐만 보이고 클로드·AWS 구성은 드러나지 않는다")
  void givenSevenConfidential_whenLandingRead_thenOnlySevenShown() throws IOException {
    // given
    String html = read("templates/public/landing_codi.html");
    // when
    String text = Jsoup.parse(html).text();
    // then
    assertThat(text).contains("세븐").doesNotContain("클로드", "AWS", "아마존");
  }

  @Test
  @DisplayName("given 홈 템플릿 when 맨 위를 보면 then 헤더보다 먼저 KICC 이지톡페이 제휴 한 줄이 있다")
  void givenHome_whenTopRead_thenKiccPartnerBarBeforeHeader() throws IOException {
    // given
    String html = read("templates/public/landing_codi.html");
    // when
    int bar = html.indexOf("data-partner-kicc");
    // then
    assertThat(bar).isPositive().isLessThan(html.indexOf("class=\"f2r-header\""));
    assertThat(html).contains("F2R × KICC 이지톡페이 제휴", "카카오 알림톡");
  }

  @Test
  @DisplayName("given 홈 제휴 한 줄 when 좁은 화면 스타일을 보면 then 1040px 이하는 짧은 문구만 보여 두 줄 안에 든다")
  void givenPartnerBar_whenNarrowScreen_thenShortWordingOnly() throws IOException {
    // given
    String html = read("templates/public/landing_codi.html");
    String css = read("static/css/f2r_home.css");
    // when
    int narrow = css.indexOf("@media (max-width: 1040px)");
    String rule = css.substring(narrow, css.indexOf('}', css.indexOf(".f2r-partner-short", narrow)) + 1);
    // then
    assertThat(html).contains("class=\"f2r-partner-short\">알림톡 청구 · 앱 없이 결제 · 장부 자동 기록<");
    assertThat(css).contains(".f2r-partner-short { display: none; }");
    assertThat(rule).contains(".f2r-partner-long { display: none; }", ".f2r-partner-short { display: inline; }");
  }
}
