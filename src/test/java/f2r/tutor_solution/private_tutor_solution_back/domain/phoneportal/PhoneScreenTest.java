package f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal;

import static f2r.tutor_solution.private_tutor_solution_back.domain.phoneportal.PhonePortalFakes.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class PhoneScreenTest {

  private static PhoneScreen.Node spot(int n, int left, int top, int right, int bottom) {
    return new PhoneScreen.Node(n, "Button", "단추" + n, "", "", left, top, right, bottom, true, false, false, false);
  }

  private static PhoneScreen of(PhoneScreen.Node... nodes) {
    return new PhoneScreen("드라이브", "com.example", false, 720, 1767, List.of(nodes), false);
  }

  @Test
  void givenFreeButtonAndRowWithInnerButton_whenChoosingSpot_thenKeepsCenter() {
    // given
    var row = spot(1, 0, 100, 700, 200);
    var screen = of(row, spot(2, 300, 110, 400, 190), spot(3, 0, 200, 700, 300));

    // when / then
    assertThat(screen.tapPoint(row)).containsExactly(350, 150);
  }

  @Test
  void givenFloatingButtonOverCenter_whenChoosingSpot_thenMovesToFreeSpot() {
    // given: 동그란 추가 단추가 줄의 가운데와 오른쪽을 덮음
    var row = spot(1, 0, 1300, 700, 1440);
    var screen = of(row, spot(2, 300, 1280, 700, 1450));

    // when
    var point = screen.tapPoint(row);

    // then
    assertThat(point[0]).isBetween(0, 299);
    assertThat(point[1]).isBetween(1300, 1439);
  }

  @Test
  void givenRowUnderBottomMenu_whenChoosingSpot_thenNone() {
    // given: 목록 줄이 아래 메뉴 밑에 통째로 깔림
    var row = spot(1, 0, 1500, 700, 1600);

    // when / then
    assertThat(of(row, spot(2, 0, 1480, 720, 1650)).tapPoint(row)).isNull();
  }

  @Test
  void givenFullTree_whenParsing_thenNumbersVisibleElementsTopToBottom() {
    // given
    var state = PortalProtocol.JSON.readTree(state("설정", button("와이파이", 200), field("검색", "", 400, false)));

    // when
    var screen = PhoneScreen.parse(state);

    // then
    assertThat(screen.app()).isEqualTo("설정");
    assertThat(screen.width()).isEqualTo(1080);
    assertThat(screen.nodes()).hasSize(2);
    assertThat(screen.node(1).label()).isEqualTo("와이파이");
    assertThat(screen.node(1).centerY()).isEqualTo(250);
    assertThat(screen.node(2).editable()).isTrue();
    assertThat(screen.node(3)).isNull();
  }

  @Test
  void givenCompactTreeWithStringBounds_whenParsing_thenReadsBoundsAndChildText() {
    // given: 짧은 트리(a11y_tree 끝점) 모양, 그림 버튼 안에 글이 있는 경우
    var state = PortalProtocol.JSON.readTree("""
        {"a11y_tree":[{"index":0,"className":"android.widget.LinearLayout","bounds":"0, 0, 1080, 2400","isClickable":true,
          "children":[{"index":1,"className":"android.widget.TextView","text":"보내기","bounds":"10, 20, 110, 70","children":[]}]}],
         "phone_state":{"currentApp":"메시지"}}
        """);

    // when
    var screen = PhoneScreen.parse(state);

    // then
    assertThat(screen.node(1).label()).isEqualTo("보내기");
    assertThat(screen.node(1).clickable()).isTrue();
    assertThat(screen.node(2).left()).isEqualTo(10);
    assertThat(screen.height()).isEqualTo(2400);
    assertThat(PhoneSafety.finalAction(screen.node(1))).isTrue();
  }

  @Test
  void givenPasswordFieldWithDots_whenObserving_thenTextIsHidden() {
    // given
    var state = PortalProtocol.JSON.readTree(state("은행",
        node("android.widget.EditText", "secret99", "", "", 300, true, true, true)));

    // when
    var observation = PortalProtocol.JSON.writeValueAsString(PhoneScreen.parse(state).observation());

    // then
    assertThat(observation).contains("(비밀번호 칸)").doesNotContain("secret99");
  }

  @Test
  void givenLoginAndOrdinaryFields_whenCheckingSafety_thenOnlyLoginFieldNeedsApproval() {
    // given
    var screen = PhoneScreen.parse(PortalProtocol.JSON.readTree(state("앱",
        field("아이디", "", 100, false), field("검색어", "", 300, false), button("Sign in", 500), button("다음", 700))));

    // when / then
    assertThat(PhoneSafety.loginField(screen.node(1))).isTrue();
    assertThat(PhoneSafety.loginField(screen.node(2))).isFalse();
    assertThat(PhoneSafety.passwordField(screen.node(2))).isFalse();
    assertThat(PhoneSafety.finalAction(screen.node(3))).isTrue();
    assertThat(PhoneSafety.finalAction(screen.node(4))).isFalse();
  }

  @Test
  void givenScreenshotAndPasswordRect_whenMasking_thenStatusBarAndFieldAreBlackAndWidthCapped() throws Exception {
    // given: 흰 1440x2000 화면(휴대폰 좌표 1440x2000), 비밀번호 칸 (100,1000)-(700,1200)
    var white = new BufferedImage(1440, 2000, BufferedImage.TYPE_INT_RGB);
    var g = white.createGraphics();
    g.setColor(java.awt.Color.WHITE);
    g.fillRect(0, 0, 1440, 2000);
    g.dispose();
    var png = new ByteArrayOutputStream();
    ImageIO.write(white, "png", png);

    // when
    byte[] jpeg = PhoneScreenshots.masked(Base64.getEncoder().encodeToString(png.toByteArray()), 1440, 2000,
        List.of(new int[] {100, 1000, 700, 1200}));

    // then
    var out = ImageIO.read(new ByteArrayInputStream(jpeg));
    assertThat(out.getWidth()).isEqualTo(720);
    assertThat(brightness(out.getRGB(360, 10))).isLessThan(40);
    assertThat(brightness(out.getRGB(200, 550))).isLessThan(40);
    assertThat(brightness(out.getRGB(600, 800))).isGreaterThan(200);
  }

  @Test
  void givenUnreadableImage_whenMasking_thenNull() {
    // given / when / then
    assertThat(PhoneScreenshots.masked("not-an-image", 1, 1, List.of())).isNull();
  }

  @Test
  void givenAppList_whenFindingPackage_thenExactThenContainsThenPackageName() {
    // given
    var apps = List.of(
        PortalProtocol.JSON.readTree("{\"packageName\":\"com.kakao.talk\",\"label\":\"카카오톡\"}"),
        PortalProtocol.JSON.readTree("{\"packageName\":\"com.kakao.taxi\",\"label\":\"카카오 T\"}"),
        PortalProtocol.JSON.readTree("{\"packageName\":\"com.android.chrome\",\"label\":\"Chrome\"}"));

    // when / then
    assertThat(PhoneTaskLoop.packageFor(apps, "카카오톡")).isEqualTo("com.kakao.talk");
    assertThat(PhoneTaskLoop.packageFor(apps, "chrome")).isEqualTo("com.android.chrome");
    assertThat(PhoneTaskLoop.packageFor(apps, "android")).isEqualTo("com.android.chrome");
    assertThat(PhoneTaskLoop.packageFor(apps, "없는앱")).isNull();
  }

  @Test
  void givenExactPackageName_whenFindingPackage_thenThatAppEvenIfAnotherLabelIsContained() {
    // given: 이름 「Google」 앱이 먼저 있어도 패키지 이름을 그대로 주면 그 앱
    var apps = List.of(
        PortalProtocol.JSON.readTree("{\"packageName\":\"com.google.android.googlequicksearchbox\",\"label\":\"Google\"}"),
        PortalProtocol.JSON.readTree("{\"packageName\":\"com.google.android.apps.bard\",\"label\":\"Assistant\"}"));

    // when / then
    assertThat(PhoneTaskLoop.packageFor(apps, "com.google.android.apps.bard")).isEqualTo("com.google.android.apps.bard");
    assertThat(PhoneTaskLoop.packageFor(apps, "COM.GOOGLE.ANDROID.APPS.BARD")).isEqualTo("com.google.android.apps.bard");
  }

  private static int brightness(int rgb) {
    return ((rgb >> 16 & 0xff) + (rgb >> 8 & 0xff) + (rgb & 0xff)) / 3;
  }

  @Test
  void givenChatScreen_whenReadingForPerson_thenTitleAndLinesWithButtonsFieldsAndPasswordHidden() {
    // given: 위쪽 제목, 말풍선 글, 보내기 단추, 입력칸, 비밀번호 칸
    var state = PortalProtocol.JSON.readTree(state("카카오톡",
        text("엄마", 120), text("오늘 저녁 7시에 와", 600), button("보내기", 2200), field("메시지 입력", "", 2100, false),
        node("android.widget.EditText", "secret99", "", "", 1800, true, true, true)));

    // when
    var screen = PhoneScreen.parse(state, PhoneScreen.READ_TEXT);

    // then
    assertThat(screen.title()).isEqualTo("엄마");
    assertThat(screen.readable()).containsExactly("엄마", "오늘 저녁 7시에 와", "[버튼] 보내기", "[입력칸] (메시지 입력)",
        "[입력칸] (비밀번호 칸)");
    assertThat(String.join("\n", screen.readable())).doesNotContain("secret99");
  }

  @Test
  void givenHomeIconWithSelectedState_whenReading_thenStateLineIsKeptSoCheckingChangesTheScreen() {
    // given: 홈 화면 여러 개 고르기 — 아이콘 묶음 설명에 「선택됨」, 안쪽 글은 앱 이름(실사용 2026-12-18)
    String tree = """
        {"a11y_tree":{"className":"android.widget.TextView","contentDescription":"Copilot, %s","bounds":"400, 600, 600, 800","isClickable":true,"children":[
          {"className":"android.widget.TextView","text":"Copilot","bounds":"400, 720, 600, 780","children":[]}]},
         "phone_state":{"currentApp":"One UI 홈","packageName":"com.sec.android.app.launcher"},"device_context":{"screen_bounds":{"width":1080,"height":2400}}}
        """;

    // when
    var before = PhoneScreen.parse(PortalProtocol.JSON.readTree(tree.formatted("선택 안 됨")), PhoneScreen.READ_TEXT).readable();
    var after = PhoneScreen.parse(PortalProtocol.JSON.readTree(tree.formatted("선택됨")), PhoneScreen.READ_TEXT).readable();

    // then
    assertThat(after).contains("[버튼] Copilot, 선택됨");
    assertThat(after).isNotEqualTo(before);
  }

  @Test
  void givenContainerThatGathersChildText_whenReading_thenContainerLineIsDroppedAndChildrenKept() {
    // given: 누르는 묶음(자기 글 없음) 안에 이름과 시각
    var state = PortalProtocol.JSON.readTree("""
        {"a11y_tree":{"className":"android.widget.LinearLayout","bounds":"0, 500, 1080, 700","isClickable":true,"children":[
          {"className":"android.widget.TextView","text":"김선생","bounds":"10, 510, 300, 560","children":[]},
          {"className":"android.widget.TextView","text":"오후 3:10","bounds":"10, 600, 300, 650","children":[]}]},
         "phone_state":{"currentApp":"메시지","packageName":"com.example.sms"},"device_context":{"screen_bounds":{"width":1080,"height":2400}}}
        """);

    // when
    var lines = PhoneScreen.parse(state, PhoneScreen.READ_TEXT).readable();

    // then
    assertThat(lines).containsExactly("김선생", "오후 3:10");
  }

  @Test
  void givenLongText_whenParsingForReadVersusBrain_thenReadKeepsLongTextAndBrainStaysClipped() {
    // given
    String longText = "가".repeat(400);
    var state = PortalProtocol.JSON.readTree(state("문서", text(longText, 600)));

    // when
    var forBrain = PhoneScreen.parse(state);
    var forRead = PhoneScreen.parse(state, PhoneScreen.READ_TEXT);

    // then
    assertThat(forBrain.node(1).label()).hasSize(PhoneScreen.MAX_TEXT);
    assertThat(forRead.node(1).label()).hasSize(400);
  }

  @Test
  void givenNoTextInTopArea_whenAskingTitle_thenEmpty() {
    // given
    var state = PortalProtocol.JSON.readTree(state("홈", button("설정", 100), text("아래 글", 1500)));

    // when / then
    assertThat(PhoneScreen.parse(state).title()).isEmpty();
  }

  /** 자식이 있는 요소(전체 트리 모양). */
  static String box(String type, String text, int left, int top, int right, int bottom, boolean click, String... children) {
    return """
        {"className":"%s","text":"%s","contentDescription":"","hint":"","resourceId":"",
         "boundsInScreen":{"left":%d,"top":%d,"right":%d,"bottom":%d},"isClickable":%s,"isEditable":false,"isPassword":false,
         "isScrollable":false,"isVisibleToUser":true,"children":[%s]}
        """.formatted(type, text, left, top, right, bottom, click, String.join(",", children));
  }

  @Test
  void givenRecentSearchRowWithInlineDeleteButton_whenParsing_thenRowActionTextLeavesOutTheDeleteButton() {
    // given: 폴드6 네이버 지도 최근 검색 줄 — 줄 전체를 누르면 그 검색, 오른쪽 끝 「삭제」는 따로 누르는 단추
    var row = box("android.view.ViewGroup", "", 0, 300, 1080, 420, true,
        box("android.widget.TextView", "서울대학교 관악캠퍼스", 40, 320, 600, 400, false),
        box("android.widget.TextView", "12.12.", 700, 320, 860, 400, false),
        box("android.widget.Button", "삭제", 900, 320, 1060, 400, true));
    var screen = PhoneScreen.parse(PortalProtocol.JSON.readTree(state("네이버 지도", row)));

    // when
    var rowNode = screen.nodes().stream().filter(n -> n.left() == 0 && n.top() == 300).findFirst().orElseThrow();
    var deleteNode = screen.nodes().stream().filter(n -> "삭제".equals(n.label())).findFirst().orElseThrow();

    // then: 모델이 보는 줄 글은 그대로, 안전 검사는 실제로 눌리는 줄의 글로 본다
    assertThat(rowNode.label()).isEqualTo("서울대학교 관악캠퍼스 12.12. 삭제");
    assertThat(rowNode.actionText()).isEqualTo("서울대학교 관악캠퍼스 12.12.");
    assertThat(PhoneSafety.finalAction(rowNode)).isFalse();
    assertThat(PhoneSafety.finalAction(deleteNode)).isTrue();
  }

  @Test
  void givenWrapperWhoseCenterIsOnInnerPayButton_whenParsing_thenStillStopsBeforeTapping() {
    // given: 가운데를 누르면 안쪽 「결제하기」 단추가 눌리는 묶음
    var wrapper = box("android.view.ViewGroup", "", 0, 2000, 1080, 2200, true,
        box("android.widget.Button", "결제하기", 200, 2020, 880, 2180, true));
    var screen = PhoneScreen.parse(PortalProtocol.JSON.readTree(state("쇼핑", wrapper)));

    // when
    var outer = screen.node(1);

    // then
    assertThat(outer.actionText()).isEqualTo("결제하기");
    assertThat(PhoneSafety.finalAction(outer)).isTrue();
  }

  @Test
  void givenApprovedButtonMovedByDialog_whenFinding_thenSameTextElementIsFoundAndGoneElementIsNot() {
    // given: 승인 때의 「녹화 시작」 자리와 지금 자리(카운트다운 대화상자로 위로 올라감)
    var before = PhoneScreen.parse(PortalProtocol.JSON.readTree(state("화면 녹화", button("녹화 시작", 2000)))).node(1);
    var moved = PhoneScreen.parse(PortalProtocol.JSON.readTree(state("화면 녹화", text("3", 600), button("녹화 시작", 1500))));
    var gone = PhoneScreen.parse(PortalProtocol.JSON.readTree(state("화면 녹화", button("취소", 1500))));

    // when
    var found = moved.find(before);
    var missing = gone.find(before);

    // then
    assertThat(found).isNotNull();
    assertThat(found.top()).isEqualTo(1500);
    assertThat(missing).isNull();
  }
}
