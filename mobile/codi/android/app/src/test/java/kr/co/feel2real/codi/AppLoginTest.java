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
    String url = AppLogin.exchangeUrl(link, ORIGIN);
    // then
    assertEquals(ORIGIN + "/auth/app-login/exchange?code=abcdefghijABCDEFGHIJ_-12", url);
  }

  @Test
  public void givenBadLink_whenParsed_thenNull() {
    // given / when / then
    assertNull(AppLogin.exchangeUrl("codi://login?code=short", ORIGIN));
    assertNull(AppLogin.exchangeUrl("codi://login?code=abcdefghijABCDEFGHIJ%2F", ORIGIN));
    assertNull(AppLogin.exchangeUrl("codi://phone?code=abcdefghijABCDEFGHIJ", ORIGIN));
    assertNull(AppLogin.exchangeUrl(null, ORIGIN));
  }

  @Test
  public void givenMemberApp_whenLoginStarts_thenItStaysInsideAndOperatorAppStillUsesChrome() {
    // given / when / then
    assertEquals(ORIGIN + "/codi/in?app=1", AppLogin.loginInside(ORIGIN, "/codi/in?app=1"));
    assertNull(AppLogin.loginInside(ORIGIN, "/codi"));
  }
}
