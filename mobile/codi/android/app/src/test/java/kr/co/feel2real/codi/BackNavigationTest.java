package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class BackNavigationTest {

    @Test
    public void givenEarlierPageInWebView_whenBackPressed_thenGoesBackToThatPage() {
        // given
        boolean canGoBack = true;
        // when
        BackNavigation.Action action = BackNavigation.onBack(canGoBack);
        // then
        assertEquals(BackNavigation.Action.GO_BACK, action);
    }

    @Test
    public void givenNoEarlierPage_whenBackPressed_thenAppOnlyMovesToBackground() {
        // given
        boolean canGoBack = false;
        // when
        BackNavigation.Action action = BackNavigation.onBack(canGoBack);
        // then
        assertEquals(BackNavigation.Action.TO_BACKGROUND, action);
    }
}
