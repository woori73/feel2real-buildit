package f2r.tutor_solution.private_tutor_solution_back.domain.adreel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.adreel.AdReelSpec.Kind;
import f2r.tutor_solution.private_tutor_solution_back.domain.adreel.AdReelSpec.Scene;
import java.awt.image.DataBufferByte;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class AdReelPainterTest {
  static AdReelSpec sample(String theme) {
    return AdReelSpec.checked(new AdReelSpec("견본 영어학원", theme, List.of(
        new Scene(Kind.HOOK, "중학교 첫 영어,\n어디서부터 할까요?", List.of(), "3월에 중1이 되는 아이를 위해", null),
        new Scene(Kind.LIST, "초등 영어와 달라지는 것", List.of("문법 용어가 나옵니다", "교과서 지문을 외웁니다", "서술형 문제를 씁니다"), "", null),
        new Scene(Kind.BIG, "6명", List.of(), "한 반 정원, 한 명씩 읽고 씁니다", null),
        new Scene(Kind.STEPS, "이렇게 배웁니다", List.of("지문을 소리 내어 읽기", "내 문장으로 써 보기", "틀린 문제 다시 풀기"), "월·수·금 오후 5시", null),
        new Scene(Kind.CALL, "먼저 상담받아 보세요", List.of(), "프로필 링크에서 상담 신청", null)), "등록번호 제0000호 · 중1 영어 월 00만원", "안내", null, AdReelSpec.Music.NONE));
  }

  @Test
  void givenLongestTexts_whenDrawn_thenNothingLeavesTheSafeArea() {
    // given 적을 수 있는 가장 긴 글(띄어쓰기가 없는 글까지)
    String item = "아주긴항목".repeat(9).substring(0, 44), big = "큰 글자가 길어질 때도 화면 밖으로 나가면 안 되니까 길게 적어 봅니다 정말로 길게 끝까지 적습니다요".substring(0, 54), sub = "작은 글도 ".repeat(9).strip();
    var spec = AdReelSpec.checked(new AdReelSpec("가".repeat(30), "NIGHT", List.of(new Scene(Kind.HOOK, big, List.of(), sub, "읽기"),
        new Scene(Kind.LIST, big, List.of(item, item, item), sub, "읽기"), new Scene(Kind.BIG, big, List.of(), sub, "읽기"), new Scene(Kind.STEPS, big, List.of(item, item, item), sub, "읽기"),
        new Scene(Kind.CALL, big, List.of(), sub, "읽기")), "나".repeat(80), "", null, AdReelSpec.Music.NONE));
    var painter = new AdReelPainter(spec);
    var image = AdReelPainter.canvas();
    for (int i = 0; i < spec.scenes().size(); i++) {
      // when
      painter.still(image, i);
      // then
      assertThat(painter.lowest).as("scene " + i).isGreaterThan(0).isLessThanOrEqualTo(AdReelPainter.BOTTOM);
    }
  }

  @Test
  void givenSameSpec_whenFrameDrawnTwice_thenSamePictureAndScenesDiffer() {
    // given
    var painter = new AdReelPainter(sample("BLUE"));
    var a = AdReelPainter.canvas();
    var b = AdReelPainter.canvas();
    // when
    painter.frame(a, 7.3);
    new AdReelPainter(sample("BLUE")).frame(b, 7.3);
    // then
    byte[] first = ((DataBufferByte) a.getRaster().getDataBuffer()).getData();
    assertThat(first).isEqualTo(((DataBufferByte) b.getRaster().getDataBuffer()).getData());
    painter.frame(b, 29);
    assertThat(Arrays.equals(first, ((DataBufferByte) b.getRaster().getDataBuffer()).getData())).isFalse();
  }

  @Test
  void givenShortAndLongWords_whenPutInCircle_thenCornersStayInside() {
    // given
    for (String text : List.of("6명", "틀린 유형", "겨울특강", "1월 5일", "틀린 유형만 모아\n다시 풀기", "한 반에 여섯 명씩 차근차근")) {
      // when
      var fit = AdReelPainter.inCircle(text, 234);
      // then
      double wide = fit.lines().stream().mapToDouble(l -> AdReelFont.EXTRA.width(l, fit.size())).max().orElse(0);
      assertThat(Math.hypot(wide, fit.size() * (1.16 * (fit.lines().size() - 1) + 0.86))).as(text).isLessThanOrEqualTo(468);
      assertThat(fit.size()).as(text).isGreaterThan(50);
    }
  }

  @Test
  void givenScenes_whenTimed_thenThirtySecondsAndLongerTextStaysLonger() {
    // given / when
    double[] s = sample("GREEN").seconds();
    // then
    assertThat(Arrays.stream(s).sum()).isCloseTo(30, org.assertj.core.data.Offset.offset(1e-9));
    assertThat(s[1]).isGreaterThan(s[2]);
    assertThat(s[2]).isGreaterThan(3);
  }

  @Test
  void givenEmojiOrWrongOrder_whenChecked_thenEmojiDroppedAndOrderRefused() {
    // given
    var hook = new Scene(Kind.HOOK, "안녕하세요 🎉", null, null, null);
    var list = new Scene(Kind.LIST, "목록", List.of("하나 ✅", " "), "", null);
    var call = new Scene(Kind.CALL, "상담", null, "", null);
    // when
    var ok = AdReelSpec.checked(new AdReelSpec("학원", "없는색", List.of(hook, list, list, call), null, null, null, AdReelSpec.Music.NONE));
    // then
    assertThat(ok.scenes().getFirst().big()).isEqualTo("안녕하세요");
    assertThat(ok.scenes().get(1).items()).containsExactly("하나");
    assertThat(ok.theme()).isEqualTo("BLUE");
    assertThatThrownBy(() -> AdReelSpec.checked(new AdReelSpec("학원", "BLUE", List.of(list, hook, list, call), "", "", null, AdReelSpec.Music.NONE))).hasMessageContaining("첫 장면");
    assertThatThrownBy(() -> AdReelSpec.checked(new AdReelSpec("학원", "BLUE", List.of(hook, call), "", "", null, AdReelSpec.Music.NONE))).hasMessageContaining("4개에서 6개");
  }
}
