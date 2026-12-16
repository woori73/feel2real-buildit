package kr.co.feel2real.codi;

/**
 * 휴대폰 기본 로그인(원장 2026-12-16)의 판단만 모은 곳(안드로이드 없이 시험한다).
 * 구글은 휴대폰 계정 고르기, 카카오는 카카오톡 앱. 안 되면 화면이 예전 크롬 왕복으로 돌아간다(그래도 로그인은 된다).
 */
final class NativeLogin {
    static final String CANCELLED = "cancelled";
    static final String UNAVAILABLE = "unavailable";
    static final String FAILED = "failed";

    private NativeLogin() {}

    /** 카카오톡이 있으면 카카오톡으로, 없으면 화면이 예전 방식으로(카카오 계정 브라우저 로그인은 앱 키 주소 등록이 따로 필요). */
    static boolean kakaoTalk(boolean talkAvailable, String appKey) {
        return talkAvailable && appKey != null && !appKey.isBlank();
    }

    /** 실패 이름 → 화면이 할 일: 사용자가 닫음(그대로 둠), 이 휴대폰에서 안 됨(예전 방식), 그 밖(다시 눌러 달라고). */
    static String errorCode(String failureName) {
        if (failureName == null) return FAILED;
        String name = failureName.toLowerCase(java.util.Locale.ROOT);
        if (name.contains("cancel")) return CANCELLED;
        if (name.contains("nocredential") || name.contains("unsupported") || name.contains("notinstalled")
                || name.contains("providerconfiguration") || name.contains("misconfigured") || name.contains("notsupported"))
            return UNAVAILABLE;
        return FAILED;
    }
}
