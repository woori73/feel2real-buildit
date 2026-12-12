package kr.co.feel2real.codi;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import androidx.activity.result.ActivityResult;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;

/**
 * 「내 폰 연결」 화면의 휴대폰 쪽 버튼: 도우미 설치 화면 열기, 접근성·앱 정보·배터리 설정 열기, 도우미와 자동 연결.
 *
 * <p>공식 설정 intent 와 명시적 intent 만 쓴다. 코디 앱은 접근성 권한·설치 권한을 쓰지 않는다. 연결 열쇠는 이 기기 안에서 도우미에게만 넘긴다.
 */
@CapacitorPlugin(name = "CodiHelper")
public class CodiHelperPlugin extends Plugin {
  private String origin;

  @Override
  public void load() {
    origin = CodiWidgetLines.origin(getBridge().getConfig().getAllowNavigation());
  }

  /** 코디 서버의 「내 폰 연결」·대화 화면에서 부른 것만 받는다. */
  private boolean trusted() {
    String location = getBridge().getWebView().getUrl();
    if (location == null) return false;
    Uri uri = Uri.parse(location);
    String path = uri.getPath() == null ? "" : uri.getPath();
    return origin.equals(uri.getScheme() + "://" + uri.getAuthority()) && (path.equals("/codi") || path.equals("/codi/phone"));
  }

  private String installed() {
    PackageManager pm = getContext().getPackageManager();
    for (String pkg : new String[] {HelperLink.FORK_PACKAGE, HelperLink.UPSTREAM_PACKAGE}) {
      try {
        pm.getPackageInfo(pkg, 0);
        return pkg;
      } catch (PackageManager.NameNotFoundException ignored) {
        // 다음 후보
      }
    }
    return null;
  }

  @SuppressWarnings("deprecation")
  private boolean forkTrusted() {
    try {
      PackageManager pm = getContext().getPackageManager();
      Signature[] signatures;
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageInfo info = pm.getPackageInfo(HelperLink.FORK_PACKAGE, PackageManager.GET_SIGNING_CERTIFICATES);
        if (info.signingInfo == null || info.signingInfo.hasMultipleSigners()) return false;
        signatures = info.signingInfo.getSigningCertificateHistory();
      } else {
        signatures = pm.getPackageInfo(HelperLink.FORK_PACKAGE, PackageManager.GET_SIGNATURES).signatures;
      }
      if (signatures == null || signatures.length == 0) return false;
      String actual = HelperLink.certDigest(signatures[signatures.length - 1].toByteArray());
      return HelperLink.trustedCert(BuildConfig.HELPER_CERT_SHA256, actual);
    } catch (PackageManager.NameNotFoundException missing) {
      return false;
    }
  }

  @PluginMethod
  public void status(PluginCall call) {
    String pkg = installed();
    JSObject out = new JSObject();
    out.put("installed", pkg != null);
    out.put("canConnect", HelperLink.FORK_PACKAGE.equals(pkg) && forkTrusted());
    call.resolve(out);
  }

  private void open(PluginCall call, Intent intent) {
    if (!trusted()) {
      call.reject("코디 화면에서 다시 눌러 주세요.");
      return;
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    try {
      getContext().startActivity(intent);
      call.resolve();
    } catch (ActivityNotFoundException missing) {
      call.reject("이 휴대폰에서 그 화면을 열지 못했어요.");
    }
  }

  @PluginMethod
  public void openInstall(PluginCall call) {
    String url = call.getString("url", "");
    if (!HelperLink.installUrl(url, origin)) {
      call.reject("설치 주소를 확인하지 못했어요.");
      return;
    }
    open(call, new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
  }

  @PluginMethod
  public void openAccessibility(PluginCall call) {
    open(call, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
  }

  @PluginMethod
  public void openAppInfo(PluginCall call) {
    String pkg = installed();
    if (pkg == null) {
      call.reject("「코디 도우미」를 먼저 설치해 주세요.");
      return;
    }
    open(call, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)));
  }

  @PluginMethod
  public void openBattery(PluginCall call) {
    open(call, new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
  }

  /** 도우미 포크의 연결 화면을 연다. 사용자가 거기서 「연결」을 누르면 connected=true. 지원하지 않으면 connected=false(복사 연결). */
  @PluginMethod
  public void connect(PluginCall call) {
    String url = call.getString("url", "");
    String token = call.getString("token", "");
    if (!trusted() || !HelperLink.socketUrl(url, origin) || !HelperLink.token(token)) {
      call.reject("연결 정보를 확인하지 못했어요. 다시 해 주세요.");
      return;
    }
    if (!HelperLink.FORK_PACKAGE.equals(installed()) || !forkTrusted()) {
      JSObject out = new JSObject();
      out.put("connected", false);
      call.resolve(out);
      return;
    }
    Intent intent = new Intent()
        .setComponent(new ComponentName(HelperLink.FORK_PACKAGE, HelperLink.FORK_CONNECT_ACTIVITY))
        .putExtra(HelperLink.EXTRA_URL, url)
        .putExtra(HelperLink.EXTRA_TOKEN, token);
    try {
      startActivityForResult(call, intent, "onConnected");
    } catch (ActivityNotFoundException missing) {
      JSObject out = new JSObject();
      out.put("connected", false);
      call.resolve(out);
    }
  }

  @ActivityCallback
  private void onConnected(PluginCall call, ActivityResult result) {
    if (call == null) return;
    JSObject out = new JSObject();
    out.put("connected", result.getResultCode() == Activity.RESULT_OK);
    call.resolve(out);
  }
}
