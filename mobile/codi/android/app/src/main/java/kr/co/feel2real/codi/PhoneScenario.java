package kr.co.feel2real.codi;

import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

/**
 * The owner chooses the destination before the first observation. Model output cannot switch it.
 */
enum PhoneScenario {
  CHAT("카카오톡", "com.kakao.talk"),
  MAP("네이버 지도", "com.nhn.android.nmap"),
  VIDEO("유튜브", "com.google.android.youtube"),
  ROBOT("LG ThinQ", "com.lgeha.nuts"),
  // 비서실장 시연: 원장 휴대폰에 이미 설치된 외부 AI 비서 앱. 패키지·이름은 빌드 설정으로만 받는다.
  ASSIST_A(ChiefOfStaff.label(BuildConfig.ASSISTANT_A_LABEL, 0), BuildConfig.ASSISTANT_A_PKG),
  ASSIST_B(ChiefOfStaff.label(BuildConfig.ASSISTANT_B_LABEL, 1), BuildConfig.ASSISTANT_B_PKG);
  static final String ROOM = "코디 시연방", MESSAGE = "내일 수업은 휴강입니다. 보강 일정은 따로 안내드릴게요.";
  static final String CAFE = "압구정로데오역 근처 카페", LECTURE = "중학 영어 관계대명사";
  final String label, pkg;

  PhoneScenario(String label, String pkg) {
    this.label = label;
    this.pkg = pkg;
  }

  Intent launch(Context context) {
    Intent intent;
    if (this == CHAT || this == ROBOT || this == ASSIST_A || this == ASSIST_B)
      intent = context.getPackageManager().getLaunchIntentForPackage(pkg);
    else if (this == MAP)
      intent =
          new Intent(
              Intent.ACTION_VIEW,
              new Uri.Builder()
                  .scheme("nmap")
                  .authority("search")
                  .appendQueryParameter("query", CAFE)
                  .appendQueryParameter("appname", context.getPackageName())
                  .build());
    else intent = new Intent(Intent.ACTION_SEARCH).putExtra(SearchManager.QUERY, LECTURE);
    return intent == null ? null : intent.setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  }

  boolean assistant() {
    return this == ASSIST_A || this == ASSIST_B;
  }

  static boolean assistantsConfigured() {
    return ChiefOfStaff.configured(ASSIST_A.pkg, ASSIST_B.pkg);
  }

  static PhoneScenario from(String text) {
    if (ChiefOfStaff.matches(text)) return ASSIST_A;
    if (RobotCommand.parse(text) != null) return ROBOT;
    if (text.contains("카톡") || text.contains("카카오톡")) return CHAT;
    if (text.contains("카페") || text.contains("네이버 지도")) return MAP;
    if (text.contains("유튜브")) return VIDEO;
    return null;
  }
}
