package kr.co.feel2real.codi;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

/**
 * 코디 손(별도 프로세스 :hands)의 눈을 떠 있는 코디(앱 프로세스)가 빌려 쓰는 통로. 원장 실사용 2026-12-17: 내 폰이 이미 연결돼
 * 있는데 「관전」이 「내 폰 연결」을 누르라고 했다 — 떠 있는 코디가 다른 프로세스에서 코디 손을 찾아 늘 없다고 봤다.
 * 이 제공자는 :hands 프로세스에서 돌아 그 안의 코디 손에게 직접 묻는다. 앱 밖으로는 열지 않는다(exported=false).
 */
public final class HandsShot extends ContentProvider {
  static final String SEE = "see";
  static final String SHOT = "shot";
  static final String KEY_SEE = "see";
  static final String KEY_JPEG = "jpeg";

  static Uri uri(Context context) {
    return Uri.parse("content://" + context.getPackageName() + ".handsshot");
  }

  /** 코디 손이 지금 화면을 볼 수 있나(앱 프로세스에서 부른다). */
  static boolean canSee(Context context) {
    Bundle out = ask(context, SEE);
    return out != null && out.getBoolean(KEY_SEE, false);
  }

  /** 게임 관전용 화면 사진. 못 찍으면 null. 작업 스레드에서 부른다. */
  static byte[] shot(Context context) {
    Bundle out = ask(context, SHOT);
    return out == null ? null : out.getByteArray(KEY_JPEG);
  }

  private static Bundle ask(Context context, String method) {
    try {
      return context.getContentResolver().call(uri(context), method, null, null);
    } catch (RuntimeException unreachable) {
      return null;
    }
  }

  @Override
  public Bundle call(String method, String arg, Bundle extras) {
    Bundle out = new Bundle();
    if (SEE.equals(method)) out.putBoolean(KEY_SEE, CodiHands.canSee());
    else if (SHOT.equals(method)) {
      byte[] jpeg = CodiHands.gameShot();
      if (jpeg != null) out.putByteArray(KEY_JPEG, jpeg);
    }
    return out;
  }

  @Override public boolean onCreate() { return true; }
  @Override public Cursor query(Uri uri, String[] p, String s, String[] a, String o) { return null; }
  @Override public String getType(Uri uri) { return null; }
  @Override public Uri insert(Uri uri, ContentValues values) { return null; }
  @Override public int delete(Uri uri, String s, String[] a) { return 0; }
  @Override public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
