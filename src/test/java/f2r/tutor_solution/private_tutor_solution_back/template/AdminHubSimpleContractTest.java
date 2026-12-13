package f2r.tutor_solution.private_tutor_solution_back.template;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("통합 대시보드 단순화 — AI에게 부탁하고 사람은 숫자만 본다")
class AdminHubSimpleContractTest {

  private static final Path ROOT = Path.of("src/main/resources");

  private static String read(String rel) throws Exception {
    return Files.readString(ROOT.resolve(rel));
  }

  @Test
  @DisplayName("given 허브 화면 when 읽으면 then AI 부탁 → 한눈에 보기 → 자주 가는 곳 → 더 보기(접힘) 순서다")
  void hubOrderIsAskThenSummaryThenTilesThenMore() throws Exception {
    // given
    String html = read("templates/admin/hub.html");
    // when
    int ask = html.indexOf("id=\"askForm\"");
    int sum = html.indexOf("id=\"numRow\"");
    int tiles = html.indexOf("id=\"tileRow\"");
    int more = html.indexOf("<details class=\"hub-more\"");
    // then
    assertThat(ask).isPositive();
    assertThat(sum).isGreaterThan(ask);
    assertThat(tiles).isGreaterThan(sum);
    assertThat(more).isGreaterThan(tiles);
    assertThat(html).contains("AI에게 부탁하기", "이번 달 한눈에 보기", "자주 가는 곳");
    assertThat(html).doesNotContain("<details class=\"hub-more\" open");
  }

  @Test
  @DisplayName("given 허브 화면 when 읽으면 then 기존 링크(학생명단·시험 접수·예상문제 의뢰)는 그대로 남는다")
  void hubKeepsExistingLinks() throws Exception {
    // given
    String html = read("templates/admin/hub.html");
    // when / then
    assertThat(html).contains("hub-roster-link", "href=\"/admin/student-roster\"", "href=\"/admin/hub/exam-bank\"",
        "href=\"/admin/hub/exam-requests\"", "https://open.kakao.com/o/sMf4ifRi", "href=\"/easy/attendance\"",
        "href=\"/easy/connections\"", "href=\"/ledger\"", "href=\"/admissions/workspace\"");
    assertThat(html).contains("/js/hub_view.js", "/js/hub_dashboard.js");
  }

  @Test
  @DisplayName("given 허브 화면 when 자주 가는 곳을 읽으면 then 결제선생 바로가기가 새 탭 외부 링크로 들어 있다")
  void hubTilesIncludePayssamShortcut() throws Exception {
    // given
    String html = read("templates/admin/hub.html");
    // when
    int start = html.indexOf("id=\"tileRow\"");
    String tiles = html.substring(start, html.indexOf("</section>", start));
    // then
    assertThat(tiles).contains("id=\"hubPayssam\"", "href=\"https://manager.payssam.kr/\"", "target=\"_blank\"",
        "rel=\"noopener noreferrer\"", "결제선생");
  }

  @Test
  @DisplayName("given AI 업무 비서 when 읽으면 then ?ask= 글은 입력칸에만 채우고 자동 전송하지 않는다")
  void assistantPrefillsAskWithoutSending() throws Exception {
    // given
    String js = read("static/js/unified_assistant.js");
    String dash = read("templates/dashboard_assistant.html");
    // when
    int fn = js.indexOf("function prefillAsk(){");
    String body = js.substring(fn, js.indexOf('\n', fn));
    int commandFn = js.indexOf("function setCommand(text) {");
    String command = js.substring(commandFn, js.indexOf("\n  }", commandFn));
    // then
    assertThat(dash).contains("/js/hub_view.js");
    assertThat(body).contains("askFromSearch(location.search)", "setCommand(ask)");
    assertThat(body).doesNotContain("requestSubmit", "send(");
    assertThat(command).contains("$('uaCommand')", "input.value = text")
        .doesNotContain("requestSubmit", ".submit(", "send(", "fetch(");
  }

  @Test
  @DisplayName("given 상단 메뉴 when 읽으면 then 업무 대시보드 복귀와 기존 주요 링크를 유지하고 나머지는 「전체 기능」 화면에 둔다")
  void topnavPreservesDashboardAndExistingMainLinks() throws Exception {
    // given
    String nav = read("templates/fragments/_admin_topnav.html");
    String catalogue = read("screens/screen-catalogue.json");
    // when
    int all = nav.indexOf("href=\"/dashboard/features\"");
    String visible = nav.substring(0, all);
    // then
    assertThat(all).isPositive();
    assertThat(nav).doesNotContain("<details", "admin-nav-groups");
    assertThat(visible.split("admin-nav-main", -1).length - 1).isEqualTo(7);
    assertThat(visible).contains("href=\"/dashboard\"", "href=\"/admin/hub\"", "href=\"/dashboard/assistant\"", "href=\"/easy\"",
        "href=\"/easy/attendance\"", "href=\"/admin/student-roster\"");
    assertThat(catalogue).contains("학생·수업", "시험·채점·오답", "제작", "돈·장부", "홈페이지·홍보", "설정·연결");
  }
}
