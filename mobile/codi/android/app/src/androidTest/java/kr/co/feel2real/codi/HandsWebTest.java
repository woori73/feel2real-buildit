package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.util.Base64;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.BufferedReader;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

/** 화면에 띄우지 않는 전용 웹 화면을 실제로 움직인다: 열기·쓰기·묻는 창·새 창·사람이 누르기·사진. */
@RunWith(AndroidJUnit4.class)
public class HandsWebTest {
  private static final String FORM = "<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width'><title>form</title>"
      + "<style>body{margin:0}#big{position:absolute;left:0;top:300px;width:100vw;height:200px;background:#f00;border:0}"
      + "#pw{position:absolute;left:0;top:520px;width:300px;height:60px}#s{position:absolute;left:0;top:600px;width:300px;height:60px}</style>"
      + "<input aria-label=검색 id=q><button type=button onclick=\"document.title=confirm('지울까요?')?'yes':'no'\">묻기</button>"
      + "<button type=button onclick=\"window.open('/auth')\">새창</button>"
      + "<button id=big type=button onclick=\"document.title='tapped';this.style.background='#00f'\">크게</button>"
      + "<input id=pw type=password aria-label=비밀 oninput=\"document.title='pw'+this.value.length\">"
      + "<select id=s aria-label=회사><option>선택</option><option>카드</option></select>";
  private static final String AUTH = "<!doctype html><meta charset=utf-8><title>auth</title><button type=button onclick='window.close()'>마침</button>";

  private static final String HEAD = "<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width'>";
  /** 지도 첫 화면처럼 늦게 채워지고, 검색칸은 누르면 진짜 검색 화면이 열리는 가짜 칸이다. */
  private static final String MAP = HEAD + "<title>map</title><div id=box></div><script>setTimeout(function(){box.innerHTML="
      + "\"지도 <input aria-label=장소검색 readonly id=fake><a href='/two'>둘째</a>\";fake.addEventListener('input',function(){fake.value=''});"
      + "fake.onclick=function(){box.innerHTML=\"<form action='/found'><input name=query aria-label='검색어 입력'></form>\";box.querySelector('input').focus()}},1200)</script>";
  private static final String TWO = HEAD + "<title>two</title><p>둘째 쪽</p><a href='/three'>셋째</a>";
  private static final String THREE = HEAD + "<title>three</title><p>셋째 쪽</p>";
  private static final String FOUND = HEAD + "<title>found</title><p id=p>찾는 중</p><script>setTimeout(function(){p.innerText='결과 '+"
      + "decodeURIComponent(location.search)},300)</script>";

  private static String body(String line) {
    if (line == null) return FORM;
    if (line.contains("/auth")) return AUTH;
    if (line.contains("/map")) return MAP;
    if (line.contains("/two")) return TWO;
    if (line.contains("/three")) return THREE;
    return line.contains("/found") ? FOUND : FORM;
  }

  private static void serve(ServerSocket server) {
    while (!server.isClosed()) {
      try {
        var socket = server.accept();
        // 크롬은 쓰지 않을 연결도 미리 맺어 둔다. 하나씩 받으면 그 연결에 막힌다.
        new Thread(() -> answer(socket)).start();
      } catch (IOException closed) {
        // 시험이 끝나 서버를 닫았다.
      }
    }
  }

  private static void answer(java.net.Socket client) {
      try (var socket = client) {
        String line = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8)).readLine();
        byte[] body = body(line).getBytes(StandardCharsets.UTF_8);
        socket.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nConnection: close\r\nContent-Length: "
            + body.length + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        socket.getOutputStream().write(body);
      } catch (IOException closed) {
        // 브라우저가 먼저 끊었다.
      }
  }

  private static JSONObject go(HandsWeb web, String method, Object... pairs) throws Exception {
    JSONObject params = new JSONObject();
    for (int i = 0; i < pairs.length; i += 2) params.put((String) pairs[i], pairs[i + 1]);
    Object out = web.run("web/" + method, params);
    return out instanceof JSONObject page ? page : new JSONObject().put("said", out);
  }

  private static String ref(JSONObject page, String name) throws Exception {
    JSONArray all = page.getJSONArray("elements");
    for (int i = 0; i < all.length(); i++) if (name.equals(all.getJSONObject(i).optString("name"))) return all.getJSONObject(i).getString("ref");
    throw new AssertionError(name + " 없음: " + page);
  }

  private static String text(String value) {
    return Base64.encodeToString(value.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
  }

  @Test
  public void givenLinksClickedByCodi_whenGoingBack_thenEachPageIsVisitedOnceInOrder() throws Exception {
    // given
    HandsWeb web = new HandsWeb(InstrumentationRegistry.getInstrumentation().getTargetContext());
    try (var server = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))) {
      new Thread(() -> serve(server)).start();
      JSONObject page = go(web, "open", "url", "http://localhost:" + server.getLocalPort() + "/map");
      page = go(web, "click", "ref", ref(page, "둘째"));
      assertEquals("two", page.getString("title"));
      page = go(web, "click", "ref", ref(page, "셋째"));
      assertEquals("three", page.getString("title"));
      // when · then: 셋째 → 둘째 → 첫 화면
      String before = web.history();
      long at = android.os.SystemClock.elapsedRealtime();
      page = go(web, "back");
      String after = "전: " + before + "\n후: " + web.history() + "\n" + (android.os.SystemClock.elapsedRealtime() - at) + "ms";
      Thread.sleep(3000);
      assertEquals(after + "\n3초 뒤: " + web.history(), "two", page.getString("title"));
      page = go(web, "back");
      assertEquals(page.toString(), "map", page.getString("title"));
      // then: 더 갈 곳이 없으면 그대로
      assertEquals("map", go(web, "back").getString("title"));
      go(web, "close");
    }
  }

  @Test
  public void givenMapThatFillsLateWithFakeSearchBox_whenTypingWithEnter_thenRealBoxIsUsedAndResultComesBack() throws Exception {
    // given
    HandsWeb web = new HandsWeb(InstrumentationRegistry.getInstrumentation().getTargetContext());
    try (var server = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))) {
      new Thread(() -> serve(server)).start();
      // when: 늦게 채워지는 첫 화면을 열자마자
      JSONObject page = go(web, "open", "url", "http://localhost:" + server.getLocalPort() + "/map");
      // then: 빈 화면이 아니라 채워진 화면이 온다
      assertTrue(page.toString(), page.getString("text").contains("지도"));
      // when: 가짜 칸에 쓰고 검색
      page = go(web, "type", "ref", ref(page, "장소검색"), "text", "서울숲", "enter", true);
      // then: 진짜 칸으로 검색한 결과
      assertTrue(page.toString(), page.getBoolean("entered"));
      assertEquals("found", page.getString("title"));
      assertTrue(page.toString(), page.getString("text").contains("query=서울숲"));
      go(web, "close");
    }
  }

  @Test
  public void givenHiddenWebScreen_whenUsedByCodiAndByPerson_thenPageAnswersWithoutShowingOnPhone() throws Exception {
    Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    // given
    HandsWeb web = new HandsWeb(context);
    try (var server = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))) {
      new Thread(() -> serve(server)).start();
      assertEquals("closed", go(web, "frame").getString("state"));
      // when: 비서가 열고 쓴다
      JSONObject page = go(web, "open", "url", "http://localhost:" + server.getLocalPort() + "/");
      // then
      assertEquals("form", page.getString("title"));
      page = go(web, "type", "ref", ref(page, "검색"), "text", "서울숲");
      assertTrue(page.toString().contains("서울숲"));
      // 묻는 창은 물음과 [확인]·[취소]로 온다
      page = go(web, "click", "ref", ref(page, "묻기"));
      assertEquals("지울까요?", page.getString("text"));
      page = go(web, "click", "ref", ref(page, "지울까요? → 확인"));
      assertEquals("yes", page.getString("title"));
      // 새 창과 돌아오기
      page = go(web, "click", "ref", ref(page, "새창"));
      assertEquals("auth", page.getString("title"));
      page = go(web, "back");
      assertEquals("yes", page.getString("title"));
      // 비밀번호 칸은 비서가 쓰지 못한다
      String secret = ref(page, "비밀");
      assertEquals("password_field", assertThrows(IllegalStateException.class,
          () -> go(web, "type", "ref", secret, "text", "x")).getMessage());
      // when: 사람이 이어받기로 누른다(큰 단추 가운데)
      go(web, "tap", "x", HandsWeb.WIDTH / 2, "y", 800);
      Thread.sleep(500);
      assertEquals("tapped", go(web, "read").getString("title"));
      // 사람은 비밀번호 칸에 쓸 수 있고, 읽을 때는 나오지 않는다
      go(web, "tap", "x", 200, "y", 1100);
      Thread.sleep(300);
      go(web, "text", "base64_text", text("abcd"));
      page = go(web, "read");
      assertEquals("pw4", page.getString("title"));
      assertFalse(page.toString().contains("abcd"));
      // 고르는 칸은 항목이 온다
      JSONObject choices = go(web, "tap", "x", 200, "y", 1260);
      assertEquals("카드", choices.getJSONArray("options").getString(1));
      go(web, "choose", "ref", choices.getString("ref"), "text", "카드");
      // 사진에 지금 페이지가 있다(파란 큰 단추)
      Thread.sleep(500);
      JSONObject frame = go(web, "frame");
      byte[] jpeg = Base64.decode(frame.getString("image"), Base64.NO_WRAP);
      try (FileOutputStream out = new FileOutputStream(new java.io.File(context.getExternalFilesDir(null), "hands-web.jpg"))) {
        out.write(jpeg);
      }
      Bitmap picture = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length);
      int color = picture.getPixel(picture.getWidth() / 8, picture.getHeight() * 700 / HandsWeb.HEIGHT);
      assertTrue("파란 단추가 보여야 한다: " + Integer.toHexString(color), Color.blue(color) > 200 && Color.red(color) < 80);
      // 닫으면 닫힌 상태
      go(web, "close");
      assertEquals("closed", go(web, "frame").getString("state"));
      assertThrows(IllegalStateException.class, () -> go(web, "read"));
    }
  }
}
