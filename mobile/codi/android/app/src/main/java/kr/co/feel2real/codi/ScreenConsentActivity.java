package kr.co.feel2real.codi;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;

/**
 * 떠 있는 코디의 「화면 보여주기」를 처음 눌렀을 때 Android 화면 공유 동의창만 띄우는 투명 화면.
 * 결과는 {@link CodiCallService}에 넘기고 바로 닫는다. 동의는 통화마다 한 번이며 통화가 끝나면 놓는다.
 */
public final class ScreenConsentActivity extends Activity {
  private static final int REQUEST = 7;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    if (savedInstanceState != null) return; // 동의창 결과를 기다리는 중
    MediaProjectionManager manager = getSystemService(MediaProjectionManager.class);
    if (manager == null || !CodiCallService.isActive()) {
      CodiCallService.declined();
      finish();
      return;
    }
    try {
      startActivityForResult(manager.createScreenCaptureIntent(), REQUEST);
    } catch (RuntimeException e) {
      CodiCallService.declined();
      finish();
    }
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (requestCode != REQUEST) return;
    if (resultCode == RESULT_OK && data != null) CodiCallService.consented(resultCode, data);
    else CodiCallService.declined();
    finish();
    overridePendingTransition(0, 0);
  }
}
