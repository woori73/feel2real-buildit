package kr.co.feel2real.codi;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** 코디 손 전용 웹 화면이 페이지와 주고받는 글. 안드로이드 화면 없이 시험한다. */
final class HandsScript {
  private HandsScript() {}

  /** 사이트가 묻는 창의 [확인]·[취소]를 누르는 번호. */
  static final String YES = "ask-yes", NO = "ask-no";

  interface Page {
    String eval(String expression) throws Exception;
  }

  /** evaluateJavascript는 결과 글을 JSON 글로 한 번 더 감싸 준다. 그 껍질을 벗긴다. */
  static String unquote(String value) throws JSONException {
    if (value == null || "null".equals(value)) throw new JSONException("script_failed");
    return new JSONArray("[" + value + "]").getString(0);
  }

  /** 묻는 창이 떠 있는 동안의 페이지: 물음과 [확인]·[취소]만. 물음 글을 단추 이름에 넣어 서버가 결제·삭제 물음을 알아본다. */
  static JSONObject question(String url, String message) throws JSONException {
    JSONArray buttons = new JSONArray()
        .put(new JSONObject().put("ref", YES).put("role", "button").put("type", "button").put("name", message + " → 확인"))
        .put(new JSONObject().put("ref", NO).put("role", "button").put("type", "button").put("name", "취소"));
    return new JSONObject().put("url", url).put("title", "사이트가 묻고 있어요").put("text", message).put("elements", buttons);
  }

  /**
   * 화면이 자리를 잡았는가. before=누르기 전 표시(없으면 null), last·now=방금 전과 지금 표시, waited=페이지가 열린 뒤 지난 시간(ms).
   * 두 번 이어 같고, 글이 있고, 누르기 전과 달라졌으면 된 것이다. 달라지지 않는 단추는 changeMs, 글이 없거나 계속 바뀌는 페이지는 quietMs까지만 본다.
   */
  static boolean settled(String before, String last, String now, long waited, long changeMs, long quietMs) {
    if (waited >= quietMs) return true;
    if (now.isEmpty() || !now.equals(last) || now.contains("|0|")) return false;
    return before == null || !now.equals(before) || waited >= changeMs;
  }

  /** 사람이 이어받기 화면에서 친 글을 지금 커서가 있는 칸에 넣는다(비밀번호 칸도 사람이 넣는 것이라 된다). 글은 남기지 않는다. */
  static String insert(String text, boolean enter, Page page) throws Exception {
    String done = page.eval("JSON.stringify((function(t,enter){var d=document,e=d.activeElement;"
        + "while(e&&e.tagName==='IFRAME'){try{d=e.contentDocument;e=d.activeElement}catch(x){return{error:'no_focused_input'}}}"
        + "if(!e||!(e.isContentEditable||/^(INPUT|TEXTAREA)$/.test(e.tagName)))return{error:'no_focused_input'};"
        + "if(t&&!d.execCommand('insertText',false,t))return{error:'input_refused'};"
        + "if(enter){var o={key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true,cancelable:true};"
        + "var go=e.dispatchEvent(new KeyboardEvent('keydown',o));e.dispatchEvent(new KeyboardEvent('keyup',o));"
        + "if(go&&e.tagName==='INPUT'&&e.form){if(e.form.requestSubmit)e.form.requestSubmit();else e.form.submit()}}"
        + "return{ok:true}})(" + BrowserScript.quote(text) + "," + enter + "))");
    String error = done == null ? "" : new JSONObject(done).optString("error", "");
    if (!error.isEmpty()) throw new IllegalStateException(error);
    return "ok";
  }
}
