package kr.co.feel2real.codi;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

/** 「카톡 화면 진단」: 제목 줄만, 이름은 가리고, 화면에 보일 판단. 시험 값은 모두 가명. */
public class KakaoDiagnosisTest {
  static KakaoDiagnosis.Row row(String text, String desc, int top, int bottom) {
    return new KakaoDiagnosis.Row("com.kakao.talk:id/title", "android.widget.TextView", text, desc, top, bottom, false);
  }

  @Test
  public void givenTitleBand_whenChatBodyAndEditorPresent_thenOnlyTitleRowsKept() {
    // given: 화면 높이 2000 → 제목 띠는 320 위
    var all = List.of(
        row("예시반", "", 80, 160),
        row("5", "", 80, 160),
        row("내일 수업 있나요?", "", 900, 980),                 // 대화 내용
        new KakaoDiagnosis.Row("x:id/edit", "EditText", "입력 중", "", 100, 150, true)); // 입력칸
    // when
    var band = KakaoDiagnosis.titleBand(all, 2000);
    // then
    assertEquals(2, band.size());
    String report = KakaoDiagnosis.report(band);
    assertFalse(report.contains("내일 수업"));
    assertFalse(report.contains("입력 중"));
    assertTrue(report.contains("단체방(인원 5)"));
  }

  @Test
  public void givenNameLikeText_thenMaskedButNumbersAndMarksShown() {
    assertEquals("○○○", KakaoDiagnosis.mask("김예시"));
    assertEquals("나", KakaoDiagnosis.mask("나"));
    assertEquals("나와의 채팅", KakaoDiagnosis.mask("나와의 채팅"));
    assertEquals("(12)", KakaoDiagnosis.mask("(12)"));
    assertEquals("○○○ 프로필", KakaoDiagnosis.mask("김예시 프로필"));
  }

  @Test
  public void givenSelfRoomAndOneToOne_thenVerdictShown() {
    assertTrue(KakaoDiagnosis.report(List.of(row("○○○", "", 80, 160), row("나", "", 80, 160))).contains("나와의 채팅으로 판단"));
    assertTrue(KakaoDiagnosis.report(List.of(row("김예시", "", 80, 160))).contains("보내지 않음"));
    assertFalse(KakaoDiagnosis.report(List.of(row("김예시", "", 80, 160))).contains("김예시"));
  }
}
