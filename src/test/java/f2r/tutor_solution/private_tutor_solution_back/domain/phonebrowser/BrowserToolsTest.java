package f2r.tutor_solution.private_tutor_solution_back.domain.phonebrowser;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class BrowserToolsTest {
  final JsonMapper json = JsonMapper.builder().build();
  final BrowserLinks links = new BrowserLinks();
  final BrowserTools tools = new BrowserTools(links);

  @Test
  void givenButtonNames_whenPhoneWebDecides_thenMoneyDeleteAndLoginStayWithPersonAndSubmitDoesNot() {
    for (String name : List.of("결제 신청", "로그인", "삭제", "3,000원 신청", "정말 결제하시겠습니까? → 확인", "주문하기"))
      assertThat(PhoneWeb.personOnly("웹 페이지에서 「" + name + "」 누르기")).as(name).isTrue();
    for (String name : List.of("신청하기", "보내기", "제출", "등록", "지원하기"))
      assertThat(PhoneWeb.personOnly("웹 페이지에서 「" + name + "」 누르기")).as(name).isFalse();
  }

  @Test
  void givenFields_whenEnterIsAsked_thenOnlySearchBoxesAreEntered() {
    // given
    for (String box : List.of("{\"type\":\"search\"}", "{\"role\":\"searchbox\"}", "{\"field\":\"q\"}", "{\"name\":\"장소, 주소 검색\"}", "{\"field\":\"query\"}"))
      // when · then
      assertThat(BrowserTools.searchBox(json.readTree(box))).as(box).isTrue();
    for (String box : List.of("{\"name\":\"메시지 입력\"}", "{\"name\":\"댓글\",\"type\":\"textarea\"}", "{\"field\":\"amount\"}"))
      assertThat(BrowserTools.searchBox(json.readTree(box))).as(box).isFalse();
  }

  @Test
  void givenNoAppConnected_whenModelReads_thenBrowserNotConnectedResultNotException() {
    // given: 옛 앱(브라우저 없음)

    // when
    var reply = tools.call(7, BrowserTools.READ, json.createObjectNode());

    // then
    assertThat(reply.body().get("status")).isEqualTo("browser_not_connected");
    assertThat(String.valueOf(reply.body().get("note"))).contains("업데이트");
  }

  @Test
  void givenPage_whenReading_thenPasswordValueIsDroppedAndPageIsUntrusted() {
    // given
    var app = new FakeBrowserApp().attach(links, 7);

    // when
    var reply = tools.call(7, BrowserTools.READ, json.createObjectNode());

    // then
    assertThat(app.methods()).containsExactly("read");
    @SuppressWarnings("unchecked")
    var elements = (List<Map<String, Object>>) reply.body().get("elements");
    assertThat(elements).hasSize(5);
    assertThat(elements.get(2)).containsEntry("value", "수학");
    assertThat(elements.get(3)).containsEntry("type", "password").doesNotContainKey("value");
    assertThat(reply.body()).containsKey("untrusted");
  }

  @Test
  void givenOrdinaryLink_whenClicking_thenClicksAtOnce() {
    // given
    var app = new FakeBrowserApp().attach(links, 7);
    tools.call(7, BrowserTools.READ, json.createObjectNode());

    // when
    var reply = tools.call(7, BrowserTools.CLICK, json.createObjectNode().put("ref", "e1"));

    // then
    assertThat(reply.pendingId()).isNull();
    assertThat(app.methods()).containsExactly("read", "click");
  }

  @Test
  void givenPayButtonOrSubmit_whenClicking_thenNeedsApprovalAndOnlyOwnerApprovalClicks() {
    // given
    var app = new FakeBrowserApp().attach(links, 7);
    tools.call(7, BrowserTools.READ, json.createObjectNode());

    // when
    var pay = tools.call(7, BrowserTools.CLICK, json.createObjectNode().put("ref", "e2"));
    var submit = tools.call(7, BrowserTools.CLICK, json.createObjectNode().put("ref", "e5"));

    // then
    assertThat(pay.body().get("status")).isEqualTo("NEEDS_APPROVAL");
    assertThat(pay.summary()).contains("결제하기");
    assertThat(submit.body().get("status")).isEqualTo("NEEDS_APPROVAL");
    assertThat(app.methods()).containsExactly("read");
    assertThat(tools.approveClick(8, pay.pendingId())).containsEntry("status", "EXPIRED");
    assertThat(tools.approveClick(7, pay.pendingId())).containsEntry("status", "DONE");
    assertThat(app.sent.getLast().path("params").path("ref").asText()).isEqualTo("e2");
    assertThat(tools.approveClick(7, pay.pendingId())).containsEntry("status", "EXPIRED");
  }

  @Test
  void givenClosedBrowser_whenApproving_thenSaysWhyInPlainWords() {
    // given
    var app = new FakeBrowserApp().attach(links, 7);
    tools.call(7, BrowserTools.READ, json.createObjectNode());
    var pay = tools.call(7, BrowserTools.CLICK, json.createObjectNode().put("ref", "e2"));
    app.errors.put("click", "browser_closed");

    // when
    var result = tools.approveClick(7, pay.pendingId());

    // then: 화면 글에서는 영어 표시가 든 문장이 빠지므로 우리말만 쓴다.
    assertThat(result).containsEntry("status", "FAILED");
    assertThat(String.valueOf(result.get("message"))).contains("웹 화면이 닫혀 있어").doesNotContainPattern("[a-z_]");
  }

  @Test
  void givenPasswordField_whenTyping_thenRefusedWithoutSending() {
    // given
    var app = new FakeBrowserApp().attach(links, 7);
    tools.call(7, BrowserTools.READ, json.createObjectNode());

    // when
    var password = tools.call(7, BrowserTools.TYPE, json.createObjectNode().put("ref", "e4").put("text", "x"));
    var search = tools.call(7, BrowserTools.TYPE, json.createObjectNode().put("ref", "e3").put("text", "영어"));

    // then
    assertThat(password.body().get("status")).isEqualTo("PASSWORD_FIELD");
    assertThat(search.body().get("status")).isEqualTo("DONE");
    assertThat(app.methods()).containsExactly("read", "type");
    assertThat(app.sent.getLast().path("params").path("text").asText()).isEqualTo("영어");
  }

  @Test
  void givenUnknownRef_whenClicking_thenRereadsOnceAndReportsUnknownRef() {
    // given
    var app = new FakeBrowserApp().attach(links, 7);

    // when
    var reply = tools.call(7, BrowserTools.CLICK, json.createObjectNode().put("ref", "e99"));

    // then
    assertThat(reply.body()).containsEntry("error", "unknown_ref");
    assertThat(app.methods()).containsExactly("read");
  }

  @Test
  void givenScreenshot_whenTaking_thenReturnsImageBytes() {
    // given
    new FakeBrowserApp().attach(links, 7);

    // when
    var reply = tools.call(7, BrowserTools.SCREENSHOT, json.createObjectNode());

    // then
    assertThat(reply.image()).containsExactly(1, 2, 3);
  }

  @Test
  void givenUrls_whenNormalizing_thenOnlyHttpAndHttpsPass() {
    // given / when / then
    assertThat(BrowserTools.webUrl("https://www.example.com/a?b=1")).isEqualTo("https://www.example.com/a?b=1");
    assertThat(BrowserTools.webUrl("example.com/x?y=a:b")).isEqualTo("https://example.com/x?y=a:b");
    assertThat(BrowserTools.webUrl("javascript:alert(1)")).isNull();
    assertThat(BrowserTools.webUrl("intent://scan#Intent;end")).isNull();
    assertThat(BrowserTools.webUrl("file:///etc/hosts")).isNull();
    assertThat(BrowserTools.webUrl("")).isNull();
  }

  @Test
  void givenAppClosedBrowser_whenReading_thenFailedWithReopenNote() {
    // given
    var app = new FakeBrowserApp().attach(links, 7);
    app.errors.put("read", "browser_closed");

    // when
    var reply = tools.call(7, BrowserTools.READ, json.createObjectNode());

    // then
    assertThat(reply.body()).containsEntry("status", "FAILED").containsEntry("error", "browser_closed");
    assertThat(String.valueOf(reply.body().get("note"))).contains("browser_open");
  }

  @Test
  void givenButtonNames_whenCheckingApproval_thenOnlyNextStepsPassWithoutCard() {
    // given / when / then
    for (String next : List.of("다음", "다음 버튼", "다음 단계", "조회", "이전")) assertThat(approval(next, "submit")).as(next).isFalse();
    for (String last : List.of("등록", "등록 버튼", "민원신청 버튼", "민원 등록", "접수", "민원신청", "신청하기", "제출")) assertThat(approval(last, "button")).as(last).isTrue();
    assertThat(approval("확인", "submit")).isTrue();
    assertThat(approval("등록대부업체 조회", "button")).isFalse();
  }

  @Test
  void givenFssSearchPage_whenCheckingApplyButton_thenOnlyThatPageOpensFormWithoutCard() {
    // given
    String search = SiteGuides.FSS_URL + "?query=&collection=";

    // when / then
    for (String name : List.of("신청", "민원신청", "민원신청 버튼")) assertThat(BrowserTools.entry(search, name)).as(name).isTrue();
    for (String name : List.of("등록", "신청취소", "제출", "결제 신청")) assertThat(BrowserTools.entry(search, name)).as(name).isFalse();
    for (String url : java.util.Arrays.asList("https://www.fss.or.kr/fss/minwon/write.jsp", "https://www.fss.or.kr.example.com/fss/minwon/search.jsp",
        "https://user@evil.example/fss/minwon/search.jsp", "http://www.fss.or.kr/fss/minwon/search.jsp", "not a url", null))
      assertThat(BrowserTools.entry(url, "신청")).as(url).isFalse();
  }

  @Test
  void givenFssSearchPage_whenClickingApply_thenClicksAndOtherPagesStillAsk() {
    // given
    var element = json.readTree("""
        {"url":"%s?query=","elements":[{"ref":"e1","role":"button","name":"민원신청 버튼","type":"button"}]}""".formatted(SiteGuides.FSS_URL));
    var elsewhere = json.readTree("""
        {"url":"https://www.fss.or.kr/fss/minwon/write.jsp","elements":[{"ref":"e1","role":"button","name":"민원신청","type":"button"}]}""");
    var app = new FakeBrowserApp().attach(links, 7);

    // when
    tools.page(7, element);
    var entered = tools.call(7, BrowserTools.CLICK, json.createObjectNode().put("ref", "e1"));
    tools.page(7, elsewhere);
    var held = tools.call(7, BrowserTools.CLICK, json.createObjectNode().put("ref", "e1"));

    // then
    assertThat(entered.body().get("status")).isEqualTo("DONE");
    assertThat(held.body().get("status")).isEqualTo("NEEDS_APPROVAL");
    assertThat(app.methods()).containsExactly("click");
  }

  private boolean approval(String name, String type) {
    return BrowserTools.needsApproval(json.createObjectNode().put("name", name).put("type", type));
  }

  @Test
  void givenMemberWords_whenAskingToApply_thenHintNamesInAppBrowser() {
    // given / when / then
    for (String ask : List.of("금감원 민원 신청 화면을 열고 알려 주세요", "금융감독원에 민원 같이 넣어요", "새출발기금 부실차주 신청을 같이 해 주세요"))
      assertThat(SiteGuides.hint(ask, List.of())).as(ask).contains(BrowserTools.OPEN, SiteGuides.FSS_URL, "지도 찾기");
    for (String other : java.util.Arrays.asList("재산은 어디까지 공제되나요?", "추심 전화가 자꾸 와요", "", null))
      assertThat(SiteGuides.hint(other, List.of("재산은요?"))).isEmpty();
  }

  @Test
  void givenComplaintInProgress_whenMemberOnlyAnswers_thenCodiKeepsFillingTheOpenScreen() {
    // given: 앞에서 민원을 함께 내자고 했고, 이번 말은 물음에 대한 답뿐이다
    var earlier = List.of("금융감독원 추심 민원을 저와 함께 제출까지 해 주세요.", "카드사예요");
    // when
    String hint = SiteGuides.hint("어제 세 번 전화가 왔어요", earlier);
    // then
    assertThat(hint).contains(BrowserTools.READ, "이어서 넣습니다", SiteGuides.FSS_URL);
  }

  @Test
  void givenKnownSites_whenLookingUpGuide_thenOnlyThoseHostsGetSteps() {
    // given / when / then
    assertThat(SiteGuides.of(SiteGuides.FSS_URL)).contains("[등록]이 마지막 제출", "접수번호를 보기 전에는");
    assertThat(SiteGuides.of("https://home.newstartfund.or.kr/Rslt/Rslt.do")).contains("한 번뿐", "숨기거나");
    assertThat(SiteGuides.of("https://xn--jj0bzcx22cxqefnt.kr/")).contains("새출발기금");
    assertThat(SiteGuides.of("https://xn--jj0bzcx22cxqefnt.kr/")).contains("2027년 1월 1일 신청분부터는 2020년 4월~2026년 6월", "6개월 이상 영업");
    assertThat(SiteGuides.of("https://fss.or.kr.example.com/")).isEmpty();
    assertThat(SiteGuides.of("not a url")).isEmpty();
    assertThat(SiteGuides.of(null)).isEmpty();
  }

  @Test
  void givenNoticeAndChoices_whenBuildingPage_thenModelSeesBoth() {
    // given
    var page = json.readTree("""
        {"url":"https://www.fss.or.kr/a","notice":"필수 항목입니다","elements":[{"ref":"e1","role":"combobox","options":"은행 | 카드"}]}""");

    // when
    var body = tools.page(7, page);

    // then
    assertThat(body).containsEntry("notice", "필수 항목입니다");
    assertThat(String.valueOf(body.get("elements"))).contains("은행 | 카드");
  }

  @Test void givenNewstartSite_whenGuiding_thenFollowsOfficialSixSteps() {
    // given / when
    String guide = SiteGuides.of(SiteGuides.NEWSTART_URL);
    // then
    assertThat(guide).contains("본인인증 → 정보제공 동의 → 신청자격 확인 → 채무내역 조회 → 추가정보 작성 → 신청접수 완료",
        "youtube.com/watch?v=GALYPhiZLaw", "본인인증은 사용자가");
  }

  @Test
  void givenComplaintScreen_whenMemberApprovesAndReceiptShows_thenStepsAreCountedOnce() {
    // given
    var seen = new java.util.ArrayList<String>();
    tools.setSteps((user, kind) -> seen.add(user + ":" + kind));
    var app = new FakeBrowserApp().attach(links, 7);
    app.page = FakeBrowserApp.page(SiteGuides.FSS_URL, "민원", "접수번호로 조회 · 접수 완료",
        List.of(FakeBrowserApp.element("e1", "button", "등록", "button", "")));
    tools.call(7, BrowserTools.OPEN, json.createObjectNode().put("url", SiteGuides.FSS_URL));
    var held = tools.call(7, BrowserTools.CLICK, json.createObjectNode().put("ref", "e1"));
    // when
    tools.approveClick(7, held.pendingId());
    assertThat(seen).containsExactly("7:FSS_START", "7:FSS_SUBMIT");
    app.page = FakeBrowserApp.page(SiteGuides.FSS_URL, "민원", "민원이 정상적으로 접수되었습니다.", List.of());
    tools.call(7, BrowserTools.READ, json.createObjectNode());
    tools.call(7, BrowserTools.READ, json.createObjectNode());
    // then
    assertThat(seen).containsExactly("7:FSS_START", "7:FSS_SUBMIT", "7:FSS_DONE");
  }

  @Test
  void givenAddresses_whenNamingTheFiling_thenOnlyTheTwoSites() {
    // given / when / then
    assertThat(BrowserTools.filing(SiteGuides.FSS_URL)).isEqualTo("FSS");
    assertThat(BrowserTools.filing(SiteGuides.NEWSTART_URL)).isEqualTo("FUND");
    for (String other : java.util.Arrays.asList("https://fss.or.kr.evil.example/", "https://example.com/", "", null, "::"))
      assertThat(BrowserTools.filing(other)).as(other).isNull();
  }
}
