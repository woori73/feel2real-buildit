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

    @Test
    public void givenScreenFailedAndErrorPageShown_whenBackPressed_thenGoesToCodiInsteadOfFailedScreen() {
        // given
        boolean canGoBack = true;
        boolean showingErrorPage = true;
        // when
        BackNavigation.Action action = BackNavigation.onBack(canGoBack, showingErrorPage);
        // then
        assertEquals(BackNavigation.Action.TO_CODI, action);
    }

    @Test
    public void givenHomepageScreenOpenedInMemberApp_whenLoaded_thenBarBackToAppIsAddedOnlyThere() {
        // given
        String origin = "https://feel2real.co.kr", member = "/codi/in?app=1";
        // when / then
        assertEquals(true, BackNavigation.needsAppBar(origin + "/newstart", origin, member));
        assertEquals(true, BackNavigation.needsAppBar(origin + "/?login=required", origin, member));
        assertEquals(false, BackNavigation.needsAppBar(origin + "/codi/in#help", origin, member));
        assertEquals(false, BackNavigation.needsAppBar(origin + "/codi", origin, member));
        assertEquals(false, BackNavigation.needsAppBar("https://nid.naver.com/login", origin, member));
        assertEquals(false, BackNavigation.needsAppBar(origin + "/newstart", origin, "/codi"));
    }
}
