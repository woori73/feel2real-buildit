package kr.co.feel2real.codi;

import android.app.AppOpsManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.Process;
import android.os.StatFs;
import android.provider.Settings;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 「휴대폰 점검」(/codi/phone-checkup 화면 전용). 공식 API 만 쓴다: Build·StatFs·배터리 방송·런처 앱 목록(queries MAIN/LAUNCHER)·
 * UsageStats(사용자가 설정에서 허용했을 때만). 사진·동영상·파일은 읽지 않고(미디어 권한 없음), 접근성·모든 파일 접근·루트도 쓰지 않는다.
 *
 * <p>앱별 사용 시각은 이 화면으로도 넘기지 않는다. 큰 파일 정리는 저장공간 관리 화면(삼성 디바이스 케어 또는
 * StorageManager.ACTION_MANAGE_STORAGE), 앱 제거는 그 앱의 「앱 정보」 화면에서 사용자가 직접 누른다.
 */
@CapacitorPlugin(name = "CodiDeviceCheck")
public class CodiDeviceCheckPlugin extends Plugin {
  static final String PAGE = "/codi/phone-checkup";

  private String origin;
  /** 마지막 점검의 런처 앱 패키지. 화면이 보낸 패키지가 여기 있을 때만 다룬다. */
  private final Set<String> launcherPackages = new HashSet<>();

  @Override
  public void load() {
    origin = CodiWidgetLines.origin(getBridge().getConfig().getAllowNavigation());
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

  /** 점검. 권한을 묻지 않는다(오래 안 쓴 앱은 사용자가 설정에서 사용 기록 접근을 켰을 때만). */
  @PluginMethod
  public void scan(PluginCall call) {
    onPage(call, () -> scanInBackground(call));
  }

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
    boolean usageAccess = usageAccess(context);
    List<PhoneCheckup.App> apps = launcherApps(context, usageAccess ? lastUsed(context, now) : null);
    List<PhoneCheckup.App> stale = usageAccess ? PhoneCheckup.staleApps(apps, now, context.getPackageName()) : null;

    JSObject result = new JSObject();
    result.put("summary", PhoneCheckup.summary(device, storage, battery, apps, stale));
    result.put("device", new JSObject().put("manufacturer", device.manufacturer()).put("model", device.model())
        .put("release", device.release()).put("oneUi", device.oneUi()));
    result.put("storage", new JSObject().put("total", storage.totalBytes()).put("free", storage.freeBytes()));
    result.put("battery", new JSObject().put("percent", battery.percent()).put("charging", battery.charging()));
    result.put("usageAccess", usageAccess);
    result.put("deviceCare", deviceCareInstalled(context));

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

  /** 앱 제거: 그 앱의 「앱 정보」 화면(ACTION_APPLICATION_DETAILS_SETTINGS)을 연다. 제거는 사용자가 그 화면에서 누른다. */
  @PluginMethod
  public void uninstall(PluginCall call) {
    String pkg = call.getString("pkg", "");
    onPage(call, () -> {
      if (!knownApp(pkg) || pkg.equals(getContext().getPackageName())) {
        call.reject("다시 점검한 뒤 골라 주세요.");
        return;
      }
      Uri target = Uri.fromParts("package", pkg, null);
      if (start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, target)))
        call.resolve(new JSObject().put("opened", true));
      else call.reject("앱 정보 화면을 열지 못했어요.");
    });
  }
}
