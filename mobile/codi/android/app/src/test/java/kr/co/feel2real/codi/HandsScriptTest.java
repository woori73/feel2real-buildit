package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

/** 전용 웹 화면이 페이지와 주고받는 글. */
public class HandsScriptTest {
  @Test
  public void givenSiteQuestion_whenPage_thenOnlyTwoButtonsAndTheQuestionIsInTheYesButton() throws Exception {
    JSONObject page = HandsScript.question("https://a.kr/", "정말 결제하시겠습니까?");
    assertEquals(2, page.getJSONArray("elements").length());
    assertEquals("정말 결제하시겠습니까? → 확인", page.getJSONArray("elements").getJSONObject(0).getString("name"));
    assertEquals(HandsScript.NO, page.getJSONArray("elements").getJSONObject(1).getString("ref"));
  }

  @Test
  public void givenQuotes_whenInsert_thenTextStaysAString() throws Exception {
    // given
    String[] asked = new String[1];
    // when
    HandsScript.insert("a\"); alert(1); (\"", true, expression -> {
      asked[0] = expression;
      return "{\"ok\":true}";
    });
    // then
    assertTrue(asked[0].endsWith("(\"a\\\"); alert(1); (\\\"\",true))"));
  }

  @Test
  public void givenNoField_whenInsert_thenRefused() {
    assertEquals("no_focused_input", assertThrows(IllegalStateException.class,
        () -> HandsScript.insert("a", false, e -> "{\"error\":\"no_focused_input\"}")).getMessage());
  }

  @Test
  public void givenWrappedAnswer_whenUnquote_thenInnerText() throws Exception {
    assertEquals("{\"ok\":true}", HandsScript.unquote("\"{\\\"ok\\\":true}\""));
    assertThrows(org.json.JSONException.class, () -> HandsScript.unquote("null"));
  }

  @Test
  public void givenMethods_whenHandles_thenOnlyWeb() {
    assertTrue(HandsWeb.handles("web/open"));
    assertFalse(HandsWeb.handles("state"));
    assertFalse(HandsWeb.handles(null));
  }

  @Test
  public void givenMarks_whenWaitingForPage_thenSettlesOnlyWhenFilledQuietAndChanged() {
    // given
    String before = "https://a/|10|3|0", after = "https://b/|40|5|0";
    // when · then
    assertFalse("아직 누르기 전 화면", HandsScript.settled(before, before, before, 600, 2500, 6000));
    assertTrue("달라지지 않는 단추", HandsScript.settled(before, before, before, 2500, 2500, 6000));
    assertFalse("방금 바뀜", HandsScript.settled(before, before, after, 600, 2500, 6000));
    assertTrue("바뀐 뒤 그대로", HandsScript.settled(before, after, after, 900, 2500, 6000));
    assertFalse("빈 화면", HandsScript.settled(null, "https://b/|0|0|0", "https://b/|0|0|0", 3000, 2500, 6000));
    assertFalse("옮겨 가는 중", HandsScript.settled(null, "", "", 3000, 2500, 6000));
    assertTrue("끝없이 바뀌는 페이지", HandsScript.settled(null, before, after, 6000, 2500, 6000));
  }
}
