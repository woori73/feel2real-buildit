package kr.co.feel2real.codi;

import android.app.KeyguardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.PowerManager;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * 「화면 이어받기」(원장 2027-01-01): 주인이 다른 기기에서 자기 휴대폰 화면을 보며 직접 누른다. 보고 있는 동안만 화면을 켜 두고, 찍은 화면은
 * 보내기만 하고 남기지 않는다. 휴대폰 잠금(PIN·패턴)은 풀지 않는다.
 */
final class HandsTake {
  private HandsTake() {}

  /** 보내는 사진의 폭. 글자는 읽히고 느린 회선에서도 1초쯤에 오게. */
  static final int WIDTH = 540;
  /** 마지막으로 본 뒤 이만큼 지나면 화면이 원래 설정대로 꺼진다. */
  static final long AWAKE_MS = 20_000;

  /** 사람이 이어받기로 낸 동작인가. 코디 동작이 아니라 「사람이 만짐」으로 적어, 일하던 비서가 바로 손을 떼게 한다. */
  static boolean human(JSONObject params) {
    return params != null && params.optBoolean("human", false);
  }

  static int[] scaled(int width, int height) {
    if (width <= WIDTH || width <= 0) return new int[] {width, height};
    return new int[] {WIDTH, Math.max(1, Math.round(height * (float) WIDTH / width))};
  }

  static String jpeg(Bitmap full, int quality) {
    int[] size = scaled(full.getWidth(), full.getHeight());
    Bitmap small = size[0] == full.getWidth() ? full : Bitmap.createScaledBitmap(full, size[0], size[1], true);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    small.compress(Bitmap.CompressFormat.JPEG, quality, out);
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
  }

  /** 화면 상태: off(꺼짐)·locked(잠금 화면)·on. */
  static String state(boolean screenOn, boolean locked) {
    return !screenOn ? "off" : locked ? "locked" : "on";
  }

  static String state(Context context) {
    PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
    KeyguardManager guard = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
    return state(power != null && power.isInteractive(), guard != null && guard.isKeyguardLocked());
  }

  static JSONObject frame(String state, int width, int height, String image) throws JSONException {
    JSONObject out = new JSONObject().put("state", state).put("width", width).put("height", height);
    return image == null ? out : out.put("image", image);
  }

  /** 화면을 잠깐 켠다(wake) 또는 켜져 있는 화면이 보는 동안 꺼지지 않게 한다. */
  @SuppressWarnings("deprecation")
  static void keepOn(Context context, boolean wake) {
    PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
    if (power == null) return;
    int kind = PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ON_AFTER_RELEASE;
    power.newWakeLock(wake ? kind | PowerManager.ACQUIRE_CAUSES_WAKEUP : kind, "codi:take").acquire(AWAKE_MS);
  }
}
