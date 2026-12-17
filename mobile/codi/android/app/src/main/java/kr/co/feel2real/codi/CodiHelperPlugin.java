package kr.co.feel2real.codi;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import androidx.activity.result.ActivityResult;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;

/**
 * 「내 폰 연결」 화면의 휴대폰 쪽 버튼: 도우미 설치(코디가 직접 받아 시스템 설치 창), 접근성·앱 정보·배터리 설정 열기, 도우미와 자동 연결.
 *
 * <p>공식 설정 intent 와 명시적 intent, PackageInstaller 세션만 쓴다. 코디 앱은 접근성 권한을 쓰지 않는다. 설치 권한은 도우미 APK 하나
 * (빌드 설정의 서명 지문과 같은 것)를 설치하는 데만 쓰고, 「설치」는 시스템 창에서 사람이 누른다. 연결 열쇠는 이 기기 안에서 도우미에게만 넘긴다.
 */
@CapacitorPlugin(name = "CodiHelper")
public class CodiHelperPlugin extends Plugin {
  private static final String INSTALL_DONE = "kr.co.feel2real.codi.HELPER_INSTALL_DONE";
  private final ExecutorService io = Executors.newSingleThreadExecutor();
  private String origin;
  private String installCallId;
  private BroadcastReceiver installReceiver;

  @Override
  public void load() {
    origin = CodiWidgetLines.origin(getBridge().getConfig().getAllowNavigation());
  }

  @Override
  protected void handleOnDestroy() {
    if (installReceiver != null) {
      try {
        getContext().unregisterReceiver(installReceiver);
      } catch (IllegalArgumentException ignored) {
        // 이미 풀림
      }
      installReceiver = null;
    }
    io.shutdownNow();
  }

  /**
   * 코디 서버의 「내 폰 연결」·대화 화면에서 부른 것만 받는다. WebView 는 메인 스레드에서만 읽을 수 있다(다른 스레드면
   * RuntimeException). 그래서 이 함수는 {@link #onUi} 안에서만 부른다.
   */
  private boolean trusted() {
    return HelperLink.trustedPage(getBridge().getWebView().getUrl(), origin);
  }

  /**
   * 플러그인 메서드는 Capacitor 의 「CapacitorPlugins」 스레드에서 돌고, 거기서 나온 예외는 앱 전체를 멈춘다(Bridge 가 다시 던짐).
   * 웹뷰를 읽는 일은 메인 스레드로 옮기고, 어떤 실행 오류도 앱을 멈추지 않고 짧은 안내로 거절한다.
   */
  private void onUi(PluginCall call, Runnable task) {
    getActivity().runOnUiThread(() -> {
      try {
        task.run();
      } catch (RuntimeException failed) {
        call.reject(HelperLink.NATIVE_FAILED, "native_failed");
      }
    });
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
    onUi(call, () -> status0(call));
  }

  private void status0(PluginCall call) {
    JSObject out = new JSObject();
    if (BuildConfig.HANDS_BUILTIN) {
      // 코디 손: 설치·서명 대조가 필요 없다. 화면은 같은 순서(연결 → 접근성)로 간다.
      out.put("builtin", true);
      out.put("installed", true);
      out.put("forkInstalled", true);
      out.put("canConnect", true);
      out.put("canInstall", false);
      out.put("installAllowed", true);
      out.put("accessibilityOn", handsOn());
      out.put("linked", CodiHands.hasLink(getContext()));
      Boolean locked = HandsGuideWatch.restricted(getContext());
      if (locked != null) out.put("restricted", locked.booleanValue());
      out.put("guide", true);
      call.resolve(out);
      return;
    }
    String pkg = installed();
    out.put("installed", pkg != null);
    out.put("canConnect", HelperLink.FORK_PACKAGE.equals(pkg) && forkTrusted());
    out.put("forkInstalled", HelperLink.FORK_PACKAGE.equals(pkg));
    out.put("canInstall", canInstall());
    out.put("installAllowed", installAllowed());
    out.put("accessibilityOn", HelperLink.accessibilityOn(
        Settings.Secure.getString(getContext().getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)));
    putHelperVersion(out);
    call.resolve(out);
  }

  /** 설치된 도우미 포크의 판(versionName·versionCode). 화면이 서버의 최신 판과 견줘 「도우미 업데이트」 카드를 띄운다. */
  @SuppressWarnings("deprecation")
  private void putHelperVersion(JSObject out) {
    try {
      PackageInfo info = getContext().getPackageManager().getPackageInfo(HelperLink.FORK_PACKAGE, 0);
      long code = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? info.getLongVersionCode() : info.versionCode;
      out.put("helperVersionName", info.versionName == null ? "" : info.versionName);
      out.put("helperVersionCode", code);
    } catch (PackageManager.NameNotFoundException missing) {
      // 포크가 없으면 판도 없다(카드 없음)
    }
  }

  /** 코디가 직접 설치할 수 있는가: 지문이 빌드에 있고, 이 빌드가 설치 권한을 선언했다(스토어판에서 빼면 브라우저 설치로 돌아간다). */
  private boolean canInstall() {
    if (BuildConfig.HELPER_CERT_SHA256.isEmpty()) return false;
    try {
      String[] requested = getContext().getPackageManager()
          .getPackageInfo(getContext().getPackageName(), PackageManager.GET_PERMISSIONS).requestedPermissions;
      if (requested == null) return false;
      for (String permission : requested) {
        if ("android.permission.REQUEST_INSTALL_PACKAGES".equals(permission)) return true;
      }
    } catch (PackageManager.NameNotFoundException ignored) {
      // 자기 자신은 늘 있다
    }
    return false;
  }

  /** 「출처를 알 수 없는 앱 설치」가 코디에 허용됐는가(안드로이드 8+는 앱마다 사람이 켠다). */
  private boolean installAllowed() {
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || getContext().getPackageManager().canRequestPackageInstalls();
  }

  private void open(PluginCall call, Intent intent) {
    onUi(call, () -> {
      if (!trusted()) {
        call.reject(HelperLink.PAGE_UNTRUSTED);
        return;
      }
      intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      try {
        getContext().startActivity(intent);
        call.resolve();
      } catch (ActivityNotFoundException | SecurityException missing) {
        call.reject("이 휴대폰에서 그 화면을 열지 못했어요.");
      }
    });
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

  /**
   * 접근성 화면. 도우미 항목 자세히 보기(ACTION_ACCESSIBILITY_DETAILS_SETTINGS)는 시스템·설치기 전용(signature|installer)이라
   * 일반 접근성 목록을 열되, 설정 앱이 지원하면 도우미 줄로 바로 스크롤·강조하는 표준 인자(:settings:fragment_args_key)를 함께 준다.
   */
  @PluginMethod
  public void openAccessibility(PluginCall call) {
    String service = BuildConfig.HANDS_BUILTIN ? handsService() : HelperLink.ACCESSIBILITY_SERVICE;
    Bundle args = new Bundle();
    args.putString(":settings:fragment_args_key", service);
    open(call, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        .putExtra(":settings:fragment_args_key", service)
        .putExtra(":settings:show_fragment_args", args));
  }

  /** 비서 알림 받기: 알림 접근 설정을 연다. 원장이 「코디 비서 알림」을 켜면 비서 앱 알림이 내 비서방으로 간다. */
  @PluginMethod
  public void openNoticeAccess(PluginCall call) {
    open(call, new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
  }

  /**
   * 코디 길잡이: 그 단계 설정 화면(restricted = 코디 앱 정보, accessibility = 접근성)을 열고, 그 화면 위에
   * 「어디를 누르세요」를 계속 띄운다. 「코디」가 켜지면 코디로 스스로 돌아온다.
   */
  @PluginMethod
  public void guide(PluginCall call) {
    String step = call.getString("step", "");
    onUi(call, () -> {
      if (!trusted()) {
        call.reject(HelperLink.PAGE_UNTRUSTED);
        return;
      }
      if (!BuildConfig.HANDS_BUILTIN || !HandsGuide.known(step)) {
        call.reject("안내할 수 없는 단계예요.");
        return;
      }
      if (HandsGuideWatch.open(getContext(), step)) call.resolve();
      else call.reject("이 휴대폰에서 그 화면을 열지 못했어요.");
    });
  }

  /** 코디 손의 접근성 이름(설정 값 형식 「패키지/클래스」). */
  private String handsService() {
    return getContext().getPackageName() + "/" + CodiHands.class.getName();
  }

  private boolean handsOn() {
    return HandsWire.enabled(Settings.Secure.getString(getContext().getContentResolver(),
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES), getContext().getPackageName());
  }

  /** 코디의 「이 출처 허용」 스위치 화면. 돌아오면 allowed 로 결과를 준다. */
  @PluginMethod
  public void openUnknownSources(PluginCall call) {
    onUi(call, () -> openUnknownSources0(call));
  }

  private void openUnknownSources0(PluginCall call) {
    if (!trusted()) {
      call.reject(HelperLink.PAGE_UNTRUSTED);
      return;
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || installAllowed()) {
      JSObject out = new JSObject();
      out.put("allowed", installAllowed());
      call.resolve(out);
      return;
    }
    Intent intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getContext().getPackageName()));
    try {
      startActivityForResult(call, intent, "onUnknownSources");
    } catch (ActivityNotFoundException | SecurityException missing) {
      call.reject("이 휴대폰에서 그 화면을 열지 못했어요.");
    }
  }

  @ActivityCallback
  private void onUnknownSources(PluginCall call, ActivityResult result) {
    if (call == null) return;
    JSObject out = new JSObject();
    out.put("allowed", installAllowed());
    call.resolve(out);
  }

  /**
   * 도우미 설치: 설치 주소의 APK 를 받아 → 패키지 이름·서명 지문이 빌드 설정과 같은지 보고 → 시스템 설치 창을 띄운다(「설치」는 사람).
   * 결과 {installed}. 지문이 다르거나 받지 못하면 설치하지 않고 reject(화면은 브라우저 설치로 돌아간다).
   */
  @PluginMethod
  public void install(PluginCall call) {
    onUi(call, () -> install0(call));
  }

  private void install0(PluginCall call) {
    String url = call.getString("url", "");
    if (!trusted() || !HelperLink.apkUrl(url, origin) || !canInstall()) {
      call.reject("설치 주소를 확인하지 못했어요.");
      return;
    }
    startInstall(call, url);
  }

  /**
   * 「도우미 업데이트」(원장 2026-12-13): 코디 서버(F2R 홈페이지)의 /download/codi-helper.apk 하나에서만 받는다(화면이 주소를 넘기지 않음,
   * 넘겨주기 없음). 받은 APK 의 패키지 이름·서명 지문을 설치할 때와 똑같이 본다(같은 열쇠 → 연결 유지). 「업데이트」는 시스템 창에서 사람이 누른다.
   * 결과 {installed}. 「출처 허용」이 꺼져 있으면 reject(needs_source_permission) → 화면이 openUnknownSources 뒤 다시 부른다.
   */
  @PluginMethod
  public void updateHelper(PluginCall call) {
    onUi(call, () -> {
      if (!trusted() || !canInstall()) {
        call.reject("업데이트를 시작하지 못했어요.");
        return;
      }
      if (!HelperLink.FORK_PACKAGE.equals(installed()) || !forkTrusted()) {
        call.reject(HelperLink.NOT_INSTALLED);
        return;
      }
      String url = HelperLink.helperApkUrl(origin);
      if (url == null) {
        call.reject("업데이트를 시작하지 못했어요.");
        return;
      }
      startInstall(call, url);
    });
  }

  private void startInstall(PluginCall call, String url) {
    if (!installAllowed()) {
      call.reject("needs_source_permission");
      return;
    }
    if (installCallId != null) {
      call.reject("설치가 이미 진행 중이에요.");
      return;
    }
    call.setKeepAlive(true);
    getBridge().saveCall(call);
    installCallId = call.getCallbackId();
    try {
      io.execute(() -> {
        File apk = new File(getContext().getCacheDir(), "codi-helper.apk");
        try {
          download(url, apk);
          if (!trustedArchive(apk)) throw new IOException("서명이 코디 도우미와 달라요.");
          commit(apk);
        } catch (IOException | RuntimeException failed) {
          apk.delete();
          finishInstall(false, failed.getMessage());
        }
      });
    } catch (RuntimeException rejected) {
      // 화면이 닫히는 중(실행기 종료) 등: 앱을 멈추지 않고 이번 설치만 실패로 돌려준다.
      finishInstall(false, HelperLink.NATIVE_FAILED);
    }
  }

  /** 코디 서버의 도우미 APK 하나만 받는다: 넘겨주기를 따라가지 않고(3xx 는 실패), 200 이면 크기 상한 안에서 저장한다. */
  private static void download(String url, File target) throws IOException {
    HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
    connection.setInstanceFollowRedirects(false);
    connection.setConnectTimeout(15000);
    connection.setReadTimeout(30000);
    try {
      if (connection.getResponseCode() != 200 || !"https".equals(connection.getURL().getProtocol()))
        throw new IOException("도우미를 받지 못했어요.");
      save(connection, target);
    } finally {
      connection.disconnect();
    }
  }

  private static void save(HttpURLConnection connection, File target) throws IOException {
    long total = 0;
    try (InputStream in = connection.getInputStream(); OutputStream out = new FileOutputStream(target)) {
      byte[] buffer = new byte[64 * 1024];
      for (int n; (n = in.read(buffer)) > 0; ) {
        total += n;
        if (total > HelperLink.MAX_APK_BYTES) throw new IOException("도우미 파일이 너무 커요.");
        out.write(buffer, 0, n);
      }
    }
  }

  /** 받은 APK 가 도우미 포크(패키지 이름)이고 서명 지문이 빌드 설정과 같은가. */
  @SuppressWarnings("deprecation")
  private boolean trustedArchive(File apk) {
    PackageManager pm = getContext().getPackageManager();
    String path = apk.getAbsolutePath();
    Signature[] signatures;
    PackageInfo info;
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      info = pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNING_CERTIFICATES);
      if (info == null || info.signingInfo == null || info.signingInfo.hasMultipleSigners()) return false;
      signatures = info.signingInfo.getSigningCertificateHistory();
    } else {
      info = pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNATURES);
      if (info == null) return false;
      signatures = info.signatures;
    }
    if (!HelperLink.FORK_PACKAGE.equals(info.packageName) || signatures == null || signatures.length == 0) return false;
    return HelperLink.trustedCert(BuildConfig.HELPER_CERT_SHA256,
        HelperLink.certDigest(signatures[signatures.length - 1].toByteArray()));
  }

  private void commit(File apk) throws IOException {
    Context context = getContext();
    PackageInstaller installer = context.getPackageManager().getPackageInstaller();
    PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
    params.setAppPackageName(HelperLink.FORK_PACKAGE);
    params.setSize(apk.length());
    // 정직한 출처 표시: 앱 스토어도 브라우저도 아닌 「그 밖의 설치기」(코디가 짝 앱 하나만 설치).
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) params.setPackageSource(PackageInstaller.PACKAGE_SOURCE_OTHER);
    int sessionId = installer.createSession(params);
    try (PackageInstaller.Session session = installer.openSession(sessionId)) {
      try (InputStream in = new FileInputStream(apk); OutputStream out = session.openWrite("codi-helper.apk", 0, apk.length())) {
        byte[] buffer = new byte[64 * 1024];
        for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
        session.fsync(out);
      }
      listenInstall();
      Intent done = new Intent(INSTALL_DONE).setPackage(context.getPackageName());
      int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? PendingIntent.FLAG_MUTABLE : 0);
      session.commit(PendingIntent.getBroadcast(context, sessionId, done, flags).getIntentSender());
    } catch (IOException | RuntimeException failed) {
      installer.abandonSession(sessionId);
      throw failed;
    } finally {
      apk.delete();
    }
  }

  private void listenInstall() {
    if (installReceiver != null) return;
    installReceiver = new BroadcastReceiver() {
      @Override
      @SuppressWarnings("deprecation")
      public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
          Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
          if (confirm == null) {
            finishInstall(false, null);
            return;
          }
          try {
            getActivity().startActivity(confirm);
          } catch (RuntimeException missing) {
            finishInstall(false, null);
          }
          return;
        }
        finishInstall(status == PackageInstaller.STATUS_SUCCESS, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
      }
    };
    IntentFilter filter = new IntentFilter(INSTALL_DONE);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      getContext().registerReceiver(installReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
    } else {
      getContext().registerReceiver(installReceiver, filter);
    }
  }

  private void finishInstall(boolean installed, String reason) {
    String id = installCallId;
    installCallId = null;
    PluginCall call = id == null ? null : getBridge().getSavedCall(id);
    if (call == null) return;
    JSObject out = new JSObject();
    out.put("installed", installed);
    if (!installed && reason != null) out.put("reason", reason);
    call.resolve(out);
    getBridge().releaseCall(call);
  }

  /**
   * 코디 통화 중 다른 앱으로 갔을 때 도우미에게 「떠 있는 코디」를 띄워 달라고 한다(원장 2026-12-12, woori73/codi-helper #7).
   * 도우미의 ContentProvider(content://kr.co.feel2real.codi.helper.bubble) 에 call(SHOW_CODI_BUBBLE, reason=call).
   * 결과 {sent, error?}. 도우미가 없거나 오래돼 provider 가 없으면 sent=false(오류 아님 — 화면은 그대로 통화를 이어 간다).
   */
  @PluginMethod
  public void showBubble(PluginCall call) {
    String reason = HelperLink.bubbleReason(call.getString("reason", HelperLink.REASON_CALL));
    if (reason == null) {
      call.reject("모르는 까닭이에요.");
      return;
    }
    onUi(call, () -> bubble(call, HelperLink.METHOD_SHOW_BUBBLE, reason));
  }

  /** 통화가 끝나면 도우미의 떠 있는 코디를 거둔다(코디로 돌아올 때는 도우미가 스스로 숨긴다). 결과 {sent, error?}. */
  @PluginMethod
  public void hideBubble(PluginCall call) {
    onUi(call, () -> bubble(call, HelperLink.METHOD_HIDE_BUBBLE, HelperLink.REASON_CALL));
  }

  private void bubble(PluginCall call, String method, String reason) {
    if (!trusted()) {
      call.reject(HelperLink.PAGE_UNTRUSTED);
      return;
    }
    JSObject out = new JSObject();
    out.put("sent", false);
    ProviderInfo provider = getContext().getPackageManager().resolveContentProvider(HelperLink.BUBBLE_AUTHORITY, 0);
    String owner = provider == null ? null : provider.packageName;
    boolean pinned = !BuildConfig.HELPER_CERT_SHA256.isEmpty();
    if (!HelperLink.canAskBubble(owner, BuildConfig.HELPER_CERT_SHA256, pinned && HelperLink.FORK_PACKAGE.equals(owner) && forkTrusted())) {
      call.resolve(out);
      return;
    }
    // 도우미가 느리면 웹 화면이 멈추지 않게 바깥 실행기에서 부른다.
    try {
      io.execute(() -> {
        Bundle extras = new Bundle();
        extras.putString(HelperLink.EXTRA_REASON, reason);
        try {
          Bundle result = getContext().getContentResolver().call(Uri.parse(HelperLink.BUBBLE_URI), method, null, extras);
          String error = result == null ? HelperLink.RESULT_ERROR
              : HelperLink.bubbleError(result.getString(HelperLink.RESULT), result.getString(HelperLink.RESULT_ERROR_KEY));
          out.put("sent", error == null);
          if (error != null) out.put("error", error);
        } catch (RuntimeException missing) {
          // provider 없음(도우미 없음·오래됨)·도우미 오류: 아무 일도 하지 않은 것으로
          out.put("error", "not_available");
        }
        call.resolve(out);
      });
    } catch (RuntimeException rejected) {
      out.put("error", "not_available");
      call.resolve(out);
    }
  }

  @PluginMethod
  public void openAppInfo(PluginCall call) {
    // 코디 손이면 「제한된 설정 허용」도 코디 자신의 앱 정보에서 한다.
    String pkg = BuildConfig.HANDS_BUILTIN ? getContext().getPackageName() : installed();
    if (pkg == null) {
      call.reject(HelperLink.NOT_INSTALLED);
      return;
    }
    open(call, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)));
  }

  @PluginMethod
  public void openBattery(PluginCall call) {
    open(call, new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
  }

  /**
   * 도우미 포크의 연결 화면을 연다. 사용자가 거기서 「연결」을 누르면 connected=true. 넘기지 못하면 connected=false 와 함께
   * reason(짧은 한국어 이유)을 준다. 화면은 그때 주소·열쇠 복사 줄을 보여 준다.
   */
  @PluginMethod
  public void connect(PluginCall call) {
    onUi(call, () -> connect0(call));
  }

  private void connect0(PluginCall call) {
    String url = call.getString("url", "");
    String token = call.getString("token", "");
    String problem = HelperLink.connectProblem(trusted(), url, token, origin);
    if (problem != null) {
      call.reject(problem);
      return;
    }
    if (BuildConfig.HANDS_BUILTIN) {
      // 코디 손: 열쇠를 이 앱 안에 두고 손에게 알린다. 접근성이 켜져 있으면 바로 붙는다.
      try {
        CodiHands.saveLink(getContext(), url, token);
        JSObject out = new JSObject();
        out.put("connected", true);
        call.resolve(out);
      } catch (Exception failure) {
        notConnected(call, "연결 정보를 저장하지 못했어요. 다시 눌러 주세요.");
      }
      return;
    }
    String pkg = installed();
    problem = HelperLink.handoffProblem(pkg, BuildConfig.HELPER_CERT_SHA256,
        HelperLink.FORK_PACKAGE.equals(pkg) && forkTrusted());
    if (problem != null) {
      notConnected(call, problem);
      return;
    }
    Intent intent = new Intent()
        .setComponent(new ComponentName(HelperLink.FORK_PACKAGE, HelperLink.FORK_CONNECT_ACTIVITY))
        .putExtra(HelperLink.EXTRA_URL, url)
        .putExtra(HelperLink.EXTRA_TOKEN, token);
    try {
      startActivityForResult(call, intent, "onConnected");
    } catch (ActivityNotFoundException | SecurityException missing) {
      notConnected(call, HelperLink.NO_CONNECT_SCREEN);
    }
  }

  private static void notConnected(PluginCall call, String reason) {
    JSObject out = new JSObject();
    out.put("connected", false);
    out.put("reason", reason);
    call.resolve(out);
  }

  @ActivityCallback
  private void onConnected(PluginCall call, ActivityResult result) {
    if (call == null) return;
    if (result.getResultCode() != Activity.RESULT_OK) {
      notConnected(call, HelperLink.HELPER_DECLINED);
      return;
    }
    JSObject out = new JSObject();
    out.put("connected", true);
    call.resolve(out);
  }
}
