package kr.co.feel2real.codi;

import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

/**
 * 실행 대상 앱. 낱말이 아니라 서버 모델의 phone_action 값(PhoneTask)으로 고른다. 한 번 고르면 실행 중 바뀌지 않는다.
 */
enum PhoneScenario {
  CHAT("카카오톡", "com.kakao.talk"),
  MAP("네이버 지도", "com.nhn.android.nmap"),
  VIDEO("유튜브", "com.google.android.youtube"),
  ROBOT("LG ThinQ", "com.lgeha.nuts"),
  // 비서실장 시연: 원장 휴대폰에 이미 설치된 외부 AI 비서 앱. 패키지·이름은 빌드 설정으로만 받는다.
  ASSIST_A(ChiefOfStaff.label(BuildConfig.ASSISTANT_A_LABEL, 0), BuildConfig.ASSISTANT_A_PKG),
  ASSIST_B(ChiefOfStaff.label(BuildConfig.ASSISTANT_B_LABEL, 1), BuildConfig.ASSISTANT_B_PKG);
  final String label, pkg;

  PhoneScenario(String label, String pkg) {
    this.label = label;
    this.pkg = pkg;
  }

  /** query: 지도·유튜브 검색어(PhoneTask.target). 다른 앱은 쓰지 않는다. */
  Intent launch(Context context, String query) {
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
                  .appendQueryParameter("query", query)
                  .appendQueryParameter("appname", context.getPackageName())
                  .build());
    else intent = new Intent(Intent.ACTION_SEARCH).putExtra(SearchManager.QUERY, query);
    return intent == null ? null : intent.setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  }

  boolean assistant() {
    return this == ASSIST_A || this == ASSIST_B;
  }

  static boolean assistantsConfigured() {
    return ChiefOfStaff.configured(ASSIST_A.pkg, ASSIST_B.pkg);
  }
}
