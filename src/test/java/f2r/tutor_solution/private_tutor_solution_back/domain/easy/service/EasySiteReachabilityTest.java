package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import static org.junit.jupiter.api.Assertions.*;

import java.net.http.HttpConnectTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EasySiteReachabilityTest {

  @Test
  @DisplayName("given 열리는 첫 화면 when 확인 then 공식 주소만 부르고 제목과 로그인 칸 구조만 돌려준다")
  void givenOpenPage_whenCheck_thenStructureOnly() {
    // given
    var asked = new ArrayList<String>();
    var probe = new EasySiteReachability(url -> {
      asked.add(url);
      return new EasySiteReachability.Page(200, url + "signin;jsessionid=ABC?x=1", "<title>카드매출</title><p>본문</p>"
          + "<form action='/auth;jsessionid=ABC' method='post'><input name='id' type='text' value='v'><input name='pw' type='password'></form>"
          + "<script src='/js/login.js?v=1'></script>");
    });

    // when
    Map<String, Object> out = probe.check("CREFIA_CARDSALES");

    // then
    assertEquals(List.of("https://www.cardsales.or.kr/"), asked);
    assertEquals(true, out.get("reachable"));
    assertEquals("카드매출", out.get("title"));
    assertEquals(List.of(Map.of("action", "/auth", "method", "post", "fields", List.of("id:text", "pw:password"))), out.get("forms"));
    assertEquals(List.of("/js/login.js"), out.get("scripts"));
    assertFalse(out.toString().contains("본문"));
    assertFalse(out.toString().contains("ABC"));
  }

  @Test
  @DisplayName("given 접속이 막힘 when 확인 then 열리지 않음과 이유 종류만 알린다")
  void givenBlocked_whenCheck_thenNotReachable() {
    // given
    var refused = new EasySiteReachability(url -> new EasySiteReachability.Page(403, url, ""));
    var timeout = new EasySiteReachability(url -> { throw new HttpConnectTimeoutException("x"); });

    // when / then
    assertEquals(false, refused.check("CREFIA_CARDSALES").get("reachable"));
    assertEquals(403, refused.check("CREFIA_CARDSALES").get("status"));
    assertEquals("HttpConnectTimeoutException", timeout.check("SHINHAN_CARD").get("error"));
  }

  @Test
  @DisplayName("given 목록에 없는 값이나 주소 when 확인 then 부르지 않고 거절한다")
  void givenUnknownSite_whenCheck_thenRejected() {
    // given
    var probe = new EasySiteReachability(url -> { throw new AssertionError("부르면 안 됨"); });

    // when / then
    assertThrows(IllegalArgumentException.class, () -> probe.check("http://169.254.169.254/"));
  }

  @Test
  @DisplayName("given 긴 공개 화면 when 원문 읽기 then 나눠서 돌려준다")
  void givenLongPage_whenSource_thenChunked() {
    // given
    var asked = new ArrayList<String>();
    var probe = new EasySiteReachability(url -> {
      asked.add(url);
      return new EasySiteReachability.Page(200, url, "a".repeat(EasySiteReachability.SOURCE_CHUNK) + "끝");
    });

    // when
    var first = probe.source("CREFIA_CARDSALES", "/signin", 0);
    var second = probe.source("CREFIA_CARDSALES", "/signin", (int) first.get("nextOffset"));

    // then
    assertEquals("https://www.cardsales.or.kr/signin", asked.get(0));
    assertEquals("끝", second.get("text"));
    assertFalse(second.containsKey("nextOffset"));
  }

  @Test
  @DisplayName("given 다른 사이트나 다른 호스트 경로 when 원문 읽기 then 부르지 않고 거절한다")
  void givenOtherHostPath_whenSource_thenRejected() {
    // given
    var probe = new EasySiteReachability(url -> { throw new AssertionError("부르면 안 됨"); });

    // when / then
    for (String path : List.of("//evil.example/x", "/../x", "/a?b=1", "http://evil.example", "/@evil"))
      assertThrows(IllegalArgumentException.class, () -> probe.source("CREFIA_CARDSALES", path, 0));
    assertThrows(IllegalArgumentException.class, () -> probe.source("KB_CARD", "/", 0));
  }
}
