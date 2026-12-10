package kr.co.feel2real.codi;

import android.Manifest;
import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.Process;
import android.os.StatFs;
import android.provider.MediaStore;
import android.provider.Settings;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.json.JSONException;

/**
 * 「휴대폰 점검」(/codi/phone-checkup 화면 전용). 공식 API 만 쓴다: Build·StatFs·배터리 방송·런처 앱 목록(queries MAIN/LAUNCHER)·
 * MediaStore(사진·동영상 권한)·UsageStats(사용자가 설정에서 허용했을 때만). 접근성·모든 파일 접근·루트는 쓰지 않는다.
 *
 * <p>원자료(파일 이름·사진·앱별 사용 시각)는 이 화면으로도 넘기지 않는다. 화면에는 요약 글과 삭제 후보의 id·크기·날짜만 준다. 지우기는
 * MediaStore.createDeleteRequest 의 시스템 확인 창에서, 앱 제거는 시스템 제거 화면에서 사용자가 직접 누른다.
 */
@CapacitorPlugin(
    name = "CodiDeviceCheck",
    permissions = {
      @Permission(strings = {Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO}, alias = "media"),
      @Permission(strings = {Manifest.permission.READ_EXTERNAL_STORAGE}, alias = "legacyMedia")
    })
public class CodiDeviceCheckPlugin extends Plugin {
  static final String PAGE = "/codi/phone-checkup";

  private String origin;
  /** 마지막 점검의 삭제 후보(id → 종류)와 런처 앱 패키지. 화면이 보낸 id·패키지가 여기 있을 때만 다룬다. */
  private final Map<Long, PhoneCheckup.Kind> candidates = new HashMap<>();
  private final Set<String> launcherPackages = new HashSet<>();
  private ActivityResultLauncher<IntentSenderRequest> deleteLauncher;
  private PluginCall pendingDelete;

  @Override
  public void load() {
    origin = CodiWidgetLines.origin(getBridge().getConfig().getAllowNavigation());
    deleteLauncher = getActivity().registerForActivityResult(
        new ActivityResultContracts.StartIntentSenderForResult(), this::onDeleteResult);
  }

  /** 휴대폰 점검 화면에서 부른 것만 처리한다. WebView 는 UI 스레드에서만 읽는다. */
  private void onPage(PluginCall call, Runnable work) {
    getActivity().runOnUiThread(() -> {
      String location = getBridge().getWebView().getUrl();
      Uri uri = location == null ? null : Uri.parse(location);
      if (uri == null || !origin.equals(uri.getScheme() + "://" + uri.getAuthority()) || !PAGE.equals(uri.getPath())) {
        call.reject("휴대폰 점검 화면에서만 쓸 수 있어요.");
        return;
      }
      work.run();
    });
  }

  private String mediaAlias() { return Build.VERSION.SDK_INT >= 33 ? "media" : "legacyMedia"; }

  /** 점검. media=true 이면 사진·동영상 권한을 묻는다(거부해도 나머지는 점검한다). */
  @PluginMethod
  public void scan(PluginCall call) {
    onPage(call, () -> {
      if (call.getBoolean("media", false) && getPermissionState(mediaAlias()) != PermissionState.GRANTED) {
        requestPermissionForAlias(mediaAlias(), call, "afterMediaPermission");
        return;
      }
      scanInBackground(call);
    });
  }

  @PermissionCallback
  private void afterMediaPermission(PluginCall call) { scanInBackground(call); }

  private void scanInBackground(PluginCall call) {
    new Thread(() -> {
      try {
        call.resolve(collect());
      } catch (RuntimeException failure) {
        call.reject("휴대폰을 점검하지 못했어요. 다시 시도해 주세요.");
      }
    }, "codi-device-check").start();
  }

  private JSObject collect() {
    long now = System.currentTimeMillis();
    Context context = getContext();
    PhoneCheckup.Device device = new PhoneCheckup.Device(
        Build.MANUFACTURER, Build.MODEL, Build.VERSION.RELEASE, Build.VERSION.SDK_INT, oneUi());
    StatFs data = new StatFs(Environment.getDataDirectory().getPath());
    PhoneCheckup.Storage storage = new PhoneCheckup.Storage(data.getTotalBytes(), data.getAvailableBytes());
    PhoneCheckup.Battery battery = battery(context);
    boolean mediaAccess = getPermissionState(mediaAlias()) == PermissionState.GRANTED;
    List<PhoneCheckup.Media> media = mediaAccess ? media(context.getContentResolver()) : null;
    boolean usageAccess = usageAccess(context);
    List<PhoneCheckup.App> apps = launcherApps(context, usageAccess ? lastUsed(context, now) : null);
    List<PhoneCheckup.App> stale = usageAccess ? PhoneCheckup.staleApps(apps, now, context.getPackageName()) : null;

    JSObject result = new JSObject();
    result.put("summary", PhoneCheckup.summary(device, storage, battery, media, apps, stale, now));
    result.put("device", new JSObject().put("manufacturer", device.manufacturer()).put("model", device.model())
        .put("release", device.release()).put("oneUi", device.oneUi()));
    result.put("storage", new JSObject().put("total", storage.totalBytes()).put("free", storage.freeBytes()));
    result.put("battery", new JSObject().put("percent", battery.percent()).put("charging", battery.charging()));
    result.put("mediaAccess", mediaAccess);
    result.put("usageAccess", usageAccess);
    result.put("deviceCare", deviceCareInstalled(context));

    synchronized (candidates) {
      candidates.clear();
      JSArray items = new JSArray();
      if (media != null)
        for (PhoneCheckup.Candidate c : PhoneCheckup.deleteCandidates(media, now)) {
          candidates.put(c.media().id(), c.media().kind());
          items.put(new JSObject().put("id", String.valueOf(c.media().id())).put("kind", c.media().kind().name())
              .put("bytes", c.media().bytes()).put("takenAt", c.media().takenAtMillis()).put("reason", c.reason().name()));
        }
      result.put("candidates", items);
    }
    synchronized (launcherPackages) {
      launcherPackages.clear();
      JSArray list = new JSArray();
      for (PhoneCheckup.App app : apps) {
        launcherPackages.add(app.pkg());
        list.put(new JSObject().put("label", PhoneCheckup.safeLabel(app.label())).put("pkg", app.pkg()));
      }
      result.put("apps", list);
      JSArray staleList = new JSArray();
      if (stale != null)
        for (PhoneCheckup.App app : stale)
          staleList.put(new JSObject().put("label", PhoneCheckup.safeLabel(app.label())).put("pkg", app.pkg()));
      result.put("stale", staleList);
    }
    return result;
  }

  /** 삼성 One UI 버전(가능하면). 삼성 기기가 아니거나 읽지 못하면 빈 문자열. */
  private static String oneUi() {
    if (!"samsung".equalsIgnoreCase(Build.MANUFACTURER)) return "";
    try {
      return PhoneCheckup.oneUi(Build.VERSION.class.getField("SEM_PLATFORM_INT").getInt(null));
    } catch (ReflectiveOperationException | RuntimeException unknown) {
      return "";
    }
  }

  private static PhoneCheckup.Battery battery(Context context) {
    Intent status = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    if (status == null) return new PhoneCheckup.Battery(-1, false, "");
    int level = status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
    int state = status.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
    boolean charging = state == BatteryManager.BATTERY_STATUS_CHARGING || state == BatteryManager.BATTERY_STATUS_FULL;
    String health;
    switch (status.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)) {
      case BatteryManager.BATTERY_HEALTH_GOOD: health = "양호"; break;
      case BatteryManager.BATTERY_HEALTH_OVERHEAT: health = "과열"; break;
      case BatteryManager.BATTERY_HEALTH_DEAD: health = "수명 다함"; break;
      case BatteryManager.BATTERY_HEALTH_COLD: health = "저온"; break;
      default: health = "";
    }
    int percent = level >= 0 && scale > 0 ? Math.round(level * 100f / scale) : -1;
    return new PhoneCheckup.Battery(percent, charging, health);
  }

  /** 사진·동영상의 id·크기·날짜·스크린샷/다운로드 여부만 읽는다. 파일 이름(DISPLAY_NAME)은 읽지 않는다. */
  private static List<PhoneCheckup.Media> media(ContentResolver resolver) {
    List<PhoneCheckup.Media> all = new ArrayList<>();
    readMedia(resolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, PhoneCheckup.Kind.IMAGE, all);
    readMedia(resolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, PhoneCheckup.Kind.VIDEO, all);
    return all;
  }

  private static void readMedia(ContentResolver resolver, Uri table, PhoneCheckup.Kind kind, List<PhoneCheckup.Media> out) {
    boolean relative = Build.VERSION.SDK_INT >= 29;
    String[] columns = {
      MediaStore.MediaColumns._ID, MediaStore.MediaColumns.SIZE, "datetaken", MediaStore.MediaColumns.DATE_ADDED,
      "bucket_display_name", relative ? MediaStore.MediaColumns.RELATIVE_PATH : MediaStore.MediaColumns._ID
    };
    try (Cursor cursor = resolver.query(table, columns, null, null, null)) {
      while (cursor != null && cursor.moveToNext()) {
        long taken = cursor.isNull(2) ? 0 : cursor.getLong(2);
        if (taken <= 0 && !cursor.isNull(3)) taken = cursor.getLong(3) * 1000L;
        String bucket = cursor.isNull(4) ? "" : cursor.getString(4).toLowerCase(Locale.ROOT);
        String folder = relative && !cursor.isNull(5) ? cursor.getString(5).toLowerCase(Locale.ROOT) : "";
        boolean screenshot = bucket.contains("screenshot") || bucket.contains("스크린샷") || folder.contains("screenshots/");
        boolean download = bucket.equals("download") || folder.startsWith("download/");
        out.add(new PhoneCheckup.Media(cursor.getLong(0), kind, cursor.getLong(1), taken, screenshot, download));
      }
    } catch (SecurityException | IllegalArgumentException unreadable) {
      // 권한이 바뀌었거나 열 이름이 없는 기기: 이 종류만 건너뛴다.
    }
  }

  private static boolean usageAccess(Context context) {
    AppOpsManager ops = (AppOpsManager) context.getSystemService(Context.APP_OPS_SERVICE);
    if (ops == null) return false;
    int mode;
    if (Build.VERSION.SDK_INT >= 29)
      mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.getPackageName());
    else mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.getPackageName());
    return mode == AppOpsManager.MODE_ALLOWED;
  }

  /** 앱별 마지막 사용 시각(기기 안에서만 쓴다). 최근 120일. */
  private static Map<String, Long> lastUsed(Context context, long now) {
    Map<String, Long> last = new HashMap<>();
    UsageStatsManager usage = (UsageStatsManager) context.getSystemService(Context.USAGE_STATS_SERVICE);
    if (usage == null) return last;
    Map<String, UsageStats> stats = usage.queryAndAggregateUsageStats(now - 120 * PhoneCheckup.DAY_MILLIS, now);
    if (stats != null) for (UsageStats s : stats.values()) last.merge(s.getPackageName(), s.getLastTimeUsed(), Math::max);
    return last;
  }

  /** 런처 아이콘이 있는 앱(매니페스트 queries 의 MAIN/LAUNCHER). lastUsed 가 null 이면 사용 기록 없음(-1). */
  private static List<PhoneCheckup.App> launcherApps(Context context, Map<String, Long> lastUsed) {
    PackageManager pm = context.getPackageManager();
    Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    Map<String, PhoneCheckup.App> byPackage = new HashMap<>();
    for (ResolveInfo info : pm.queryIntentActivities(launcher, 0)) {
      String pkg = info.activityInfo.packageName;
      if (byPackage.containsKey(pkg)) continue;
      long installed = 0;
      try {
        installed = pm.getPackageInfo(pkg, 0).firstInstallTime;
      } catch (PackageManager.NameNotFoundException gone) {
        continue;
      }
      long used = lastUsed == null ? -1 : lastUsed.getOrDefault(pkg, 0L);
      byPackage.put(pkg, new PhoneCheckup.App(String.valueOf(info.loadLabel(pm)), pkg, installed, used));
    }
    return new ArrayList<>(byPackage.values());
  }

  private static boolean deviceCareInstalled(Context context) {
    try {
      context.getPackageManager().getPackageInfo(PhoneCheckupTargets.DEVICE_CARE_PACKAGE, 0);
      return true;
    } catch (PackageManager.NameNotFoundException absent) {
      return false;
    }
  }

  /** [열기]: 허용된 키의 설정 화면, 또는 점검한 런처 앱(pkg). */
  @PluginMethod
  public void open(PluginCall call) {
    String key = call.getString("target", ""), pkg = call.getString("pkg", "");
    onPage(call, () -> {
      if (!pkg.isEmpty()) {
        Intent launch = knownApp(pkg) ? getContext().getPackageManager().getLaunchIntentForPackage(pkg) : null;
        if (launch == null || !start(launch)) call.reject("이 앱을 열지 못했어요.");
        else call.resolve(new JSObject().put("opened", true));
        return;
      }
      List<Intent> tries = new ArrayList<>();
      if (PhoneCheckupTargets.prefersDeviceCare(key, deviceCareInstalled(getContext()))) {
        tries.add(new Intent(PhoneCheckupTargets.DEVICE_CARE_ACTION).setPackage(PhoneCheckupTargets.DEVICE_CARE_PACKAGE));
        Intent care = getContext().getPackageManager().getLaunchIntentForPackage(PhoneCheckupTargets.DEVICE_CARE_PACKAGE);
        if (care != null) tries.add(care);
      }
      for (String action : PhoneCheckupTargets.actions(key)) tries.add(new Intent(action));
      for (Intent intent : tries) {
        if (start(intent)) {
          call.resolve(new JSObject().put("opened", true));
          return;
        }
      }
      call.reject("이 휴대폰에서 그 화면을 찾지 못했어요.");
    });
  }

  private boolean knownApp(String pkg) {
    synchronized (launcherPackages) { return launcherPackages.contains(pkg); }
  }

  private boolean start(Intent intent) {
    try {
      getActivity().startActivity(intent);
      return true;
    } catch (ActivityNotFoundException | SecurityException missing) {
      return false;
    }
  }

  /** 사용 기록 허용 화면(사용자가 직접 켠다). */
  @PluginMethod
  public void openUsageAccess(PluginCall call) {
    onPage(call, () -> {
      if (start(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) || start(new Intent(Settings.ACTION_SETTINGS)))
        call.resolve(new JSObject().put("opened", true));
      else call.reject("설정 화면을 열지 못했어요.");
    });
  }

  /** 삭제 후보 한 건을 시스템 보기 화면으로 연다(이름은 화면으로 넘기지 않는다). */
  @PluginMethod
  public void preview(PluginCall call) {
    long id = parseId(call.getString("id", ""));
    onPage(call, () -> {
      PhoneCheckup.Kind kind;
      synchronized (candidates) { kind = candidates.get(id); }
      if (kind == null) {
        call.reject("다시 점검한 뒤 골라 주세요.");
        return;
      }
      Intent view = new Intent(Intent.ACTION_VIEW).setDataAndType(uri(kind, id), kind == PhoneCheckup.Kind.VIDEO ? "video/*" : "image/*")
          .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      if (start(view)) call.resolve(new JSObject().put("opened", true));
      else call.reject("미리 볼 앱을 찾지 못했어요.");
    });
  }

  /** 고른 사진·동영상 지우기: 시스템 확인 창(MediaStore.createDeleteRequest)에서 사용자가 승인해야 지워진다. */
  @PluginMethod
  public void deleteMedia(PluginCall call) {
    onPage(call, () -> {
      if (Build.VERSION.SDK_INT < 30) {
        call.reject("이 안드로이드 버전에서는 갤러리 앱에서 직접 지워 주세요.");
        return;
      }
      List<Uri> uris = new ArrayList<>();
      try {
        JSArray ids = call.getArray("ids", new JSArray());
        synchronized (candidates) {
          for (int i = 0; i < ids.length(); i++) {
            long id = parseId(ids.getString(i));
            PhoneCheckup.Kind kind = candidates.get(id);
            if (kind != null) uris.add(uri(kind, id));
          }
        }
      } catch (JSONException bad) {
        uris.clear();
      }
      if (uris.isEmpty()) {
        call.reject("지울 항목을 골라 주세요.");
        return;
      }
      if (pendingDelete != null) {
        call.reject("앞의 삭제 확인을 먼저 마쳐 주세요.");
        return;
      }
      pendingDelete = call;
      try {
        askDelete(uris);
      } catch (RuntimeException failed) {
        pendingDelete = null;
        call.reject("삭제 확인 창을 열지 못했어요.");
      }
    });
  }

  @androidx.annotation.RequiresApi(30)
  private void askDelete(List<Uri> uris) {
    deleteLauncher.launch(new IntentSenderRequest.Builder(
        MediaStore.createDeleteRequest(getContext().getContentResolver(), uris).getIntentSender()).build());
  }

  private void onDeleteResult(ActivityResult result) {
    PluginCall call = pendingDelete;
    pendingDelete = null;
    if (call == null) return;
    boolean deleted = result.getResultCode() == android.app.Activity.RESULT_OK;
    call.resolve(new JSObject().put("deleted", deleted));
  }

  /** 앱 제거: 시스템 제거 화면(ACTION_DELETE)에서 사용자가 누른다. 열 수 없으면 앱 정보 화면. */
  @PluginMethod
  public void uninstall(PluginCall call) {
    String pkg = call.getString("pkg", "");
    onPage(call, () -> {
      if (!knownApp(pkg) || pkg.equals(getContext().getPackageName())) {
        call.reject("다시 점검한 뒤 골라 주세요.");
        return;
      }
      Uri target = Uri.fromParts("package", pkg, null);
      if (start(new Intent(Intent.ACTION_DELETE, target))
          || start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, target)))
        call.resolve(new JSObject().put("opened", true));
      else call.reject("앱 제거 화면을 열지 못했어요.");
    });
  }

  private static Uri uri(PhoneCheckup.Kind kind, long id) {
    return ContentUris.withAppendedId(kind == PhoneCheckup.Kind.VIDEO
        ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
  }

  private static long parseId(String value) {
    try {
      return Long.parseLong(value);
    } catch (NumberFormatException | NullPointerException bad) {
      return -1;
    }
  }
}
