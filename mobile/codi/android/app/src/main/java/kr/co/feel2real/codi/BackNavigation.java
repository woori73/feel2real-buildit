package kr.co.feel2real.codi;

/**
 * 안드로이드 뒤로 가기: 코디 앱 안에서 앞 화면이 있으면 그 화면으로 돌아가고, 없을 때만 앱을 뒤로 보낸다.
 * (2026-12-12: 코디 카드 「열기」로 학원 관리 화면에 간 뒤 뒤로 가기로 코디에 돌아오지 못해 앱을 강제 종료해야 했다.)
 */
final class BackNavigation {
    enum Action { GO_BACK, TO_BACKGROUND }

    private BackNavigation() {}

    static Action onBack(boolean webViewCanGoBack) {
        return webViewCanGoBack ? Action.GO_BACK : Action.TO_BACKGROUND;
    }
}
