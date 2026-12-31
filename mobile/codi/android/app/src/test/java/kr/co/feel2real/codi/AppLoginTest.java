package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AppLoginTest {
  private static final String ORIGIN = "https://feel2real.co.kr";

  @Test
  public void givenStartUrl_whenChecked_thenOpensInBrowserOnlyForOurServer() {
    // given / when / then
    assertTrue(AppLogin.isStart(ORIGIN + "/auth/app-login/start?via=google", ORIGIN));
    assertFalse(AppLogin.isStart("https://evil.example/auth/app-login/start", ORIGIN));
    assertFalse(AppLogin.isStart(ORIGIN + "/auth/app-login/startx", ORIGIN));
  }

  @Test
  public void givenLoginLink_whenParsed_thenExchangeUrlOnOurServer() {
    // given
    String link = "codi://login?code=abcdefghijABCDEFGHIJ_-12";
    // when
    String url = AppLogin.exchangeUrl(link, ORIGIN, false);
    // then
    assertEquals(ORIGIN + "/auth/app-login/exchange?code=abcdefghijABCDEFGHIJ_-12", url);
  }

  @Test
  public void givenBadLink_whenParsed_thenNull() {
    // given / when / then
    assertNull(AppLogin.exchangeUrl("codi://login?code=short", ORIGIN, false));
    assertNull(AppLogin.exchangeUrl("codi://login?code=abcdefghijABCDEFGHIJ%2F", ORIGIN, false));
    assertNull(AppLogin.exchangeUrl("codi://phone?code=abcdefghijABCDEFGHIJ", ORIGIN, false));
    assertNull(AppLogin.exchangeUrl(null, ORIGIN, false));
  }

  @Test
  public void givenMemberApp_whenLoginReturns_thenOnlyItsOwnLinkOpensMemberExchange() {
    // given
    String code = "abcdefghijABCDEFGHIJ_-12";
    // when / then
    assertEquals(ORIGIN + "/auth/app-login/exchange?code=" + code + "&app=newstart",
        AppLogin.exchangeUrl("f2rnewstart://login?code=" + code, ORIGIN, true));
    assertNull(AppLogin.exchangeUrl("codi://login?code=" + code, ORIGIN, true));
    assertNull(AppLogin.exchangeUrl("f2rnewstart://login?code=" + code, ORIGIN, false));
  }

  @Test
  public void givenUserAgent_whenMarked_thenMemberAppAddsItsMarkOnce() {
    // given / when
    String member = AppLogin.userAgent("Mozilla CodiApp/login1", true);
    // then
    assertEquals("Mozilla CodiApp/login1 F2RMember/2", member);
    assertEquals(member, AppLogin.userAgent(member, true));
    assertEquals("Mozilla CodiApp/login1", AppLogin.userAgent("Mozilla", false));
  }
}
