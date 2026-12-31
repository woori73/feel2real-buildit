package kr.co.feel2real.codi;

/**
 * 안드로이드 뒤로 가기: 코디 앱 안에서 앞 화면이 있으면 그 화면으로 돌아가고, 없을 때만 앱을 뒤로 보낸다.
 * (2026-12-12: 코디 카드 「열기」로 학원 관리 화면에 간 뒤 뒤로 가기로 코디에 돌아오지 못해 앱을 강제 종료해야 했다.)
 */
final class BackNavigation {
    enum Action { GO_BACK, TO_BACKGROUND, TO_CODI }

    private BackNavigation() {}

    /** 회원 앱이 연 우리 화면에 앱으로 돌아가는 줄을 붙일까(원장 2026-12-27). 첫 화면과 대화(/codi…)에는 이미 있다. */
    static boolean needsAppBar(String url, String origin, String entryPath) {
        if (url == null || origin == null || entryPath == null || !entryPath.startsWith("/codi/in")) return false;
        if (!url.startsWith(origin + "/")) return false;
        String path = url.substring(origin.length()).split("[?#]", 2)[0];
        return !path.equals("/codi") && !path.startsWith("/codi/");
    }

    static Action onBack(boolean webViewCanGoBack) {
        return onBack(webViewCanGoBack, false);
    }

    /**
     * 화면 열기 실패 안내(앱 안 오류 화면)에서는 실패한 화면으로 되돌아가지 않고 코디 대화로 간다
     * (2026-12-13: 오류 화면에서 뒤로 가기가 다시 실패 화면으로 돌아가 앱을 껐다 켜야 했다).
     */
    static Action onBack(boolean webViewCanGoBack, boolean showingErrorPage) {
        if (showingErrorPage) return Action.TO_CODI;
        return webViewCanGoBack ? Action.GO_BACK : Action.TO_BACKGROUND;
    }
}
