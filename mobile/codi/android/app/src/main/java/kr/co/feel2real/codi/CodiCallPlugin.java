package kr.co.feel2real.codi;

import android.Manifest;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.webkit.WebView;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

/**
 * Web ↔ native: 코디 통화(전화 버튼)를 다른 앱으로 넘어가도 이어 간다.
 *
 * <p>start/stop은 웹 화면의 음성 대화 루프가 부른다. 알림·떠 있는 코디의 「끝내기」는 hangup 이벤트로, 「화면 보여주기」로 받은 한 장은
 * screen 이벤트(JPEG Base64)로 웹 화면에 보낸다. 대화 루프·전송·답 읽기는 웹 화면 그대로다(한 곳에서만 돈다).
 */
@CapacitorPlugin(
    name = "CodiCall",
    permissions = {
      @Permission(strings = {Manifest.permission.POST_NOTIFICATIONS}, alias = "notifications")
    })
public class CodiCallPlugin extends Plugin implements CodiCallService.Listener {

  @Override
  public void load() {
    CodiCallService.listener = this;
  }

  /** 통화 시작(또는 마이크 권한을 받은 뒤 다시 불러 마이크 종류 추가). 알림 권한은 처음 한 번 묻는다. */
  @PluginMethod
  public void start(PluginCall call) {
    if (Build.VERSION.SDK_INT >= 33
        && getPermissionState("notifications") == PermissionState.PROMPT
        && !CodiCallService.isActive()) {
      requestPermissionForAlias("notifications", call, "afterNotifications");
      return;
    }
    begin(call);
  }

  @PermissionCallback
  private void afterNotifications(PluginCall call) {
    // 알림을 거부해도 통화는 이어진다(알림이 안 보일 뿐).
    begin(call);
  }

  private void begin(PluginCall call) {
    CodiCallService.listener = this;
    try {
      CodiCallService.start(getContext());
    } catch (RuntimeException e) {
      call.reject("통화 알림을 띄우지 못했어요.", "start_failed");
      return;
    }
    call.resolve(status());
  }

  @PluginMethod
  public void stop(PluginCall call) {
    CodiCallService.stop();
    call.resolve();
  }

  /** 다른 앱 위에 코디를 띄울 수 있는지. */
  @PluginMethod
  public void overlayStatus(PluginCall call) {
    call.resolve(status());
  }

  /** 「다른 앱 위에 표시」 설정 화면을 연다(사용자가 직접 켠다). */
  @PluginMethod
  public void openOverlaySettings(PluginCall call) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
      call.resolve(status());
      return;
    }
    try {
      Intent intent =
          new Intent(
              Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
              Uri.parse("package:" + getContext().getPackageName()));
      intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      getContext().startActivity(intent);
      call.resolve(status());
    } catch (RuntimeException e) {
      call.reject("설정 화면을 열지 못했어요.", "settings_failed");
    }
  }

  /** 웹 화면이 받은 화면 사진을 입력창에 붙였을 때. */
  @PluginMethod
  public void screenAttached(PluginCall call) {
    CodiCallService.toast(getContext(), CodiCall.SCREEN_SENT);
    call.resolve();
  }

  private JSObject status() {
    JSObject result = new JSObject();
    result.put(
        "overlay",
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(getContext()));
    result.put("active", CodiCallService.isActive());
    return result;
  }

  @Override
  public void hangUp() {
    notifyListeners("hangup", new JSObject());
  }

  @Override
  public void sendTurn() {
    notifyListeners("send", new JSObject());
  }

  @Override
  public void screen(String jpegBase64) {
    JSObject data = new JSObject();
    data.put("image", jpegBase64);
    data.put("mime", "image/jpeg");
    notifyListeners("screen", data);
  }

  @Override
  public void ended() {
    // 통화가 끝나면 웹뷰가 실제 보임 상태(다른 앱이면 숨김)를 다시 페이지에 알린다.
    WebView view = getBridge() == null ? null : getBridge().getWebView();
    if (view instanceof CodiWebView) view.post(((CodiWebView) view)::reportActualVisibility);
  }

  @Override
  protected void handleOnDestroy() {
    // 웹 화면(대화 루프)이 사라지면 통화도 끝낸다.
    if (CodiCallService.listener == this) {
      CodiCallService.listener = null;
      CodiCallService.stop();
    }
  }
}
