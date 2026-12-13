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
}
