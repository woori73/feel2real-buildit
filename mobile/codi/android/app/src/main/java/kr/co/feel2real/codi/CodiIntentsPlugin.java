package kr.co.feel2real.codi;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.net.Uri;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.ContactsContract;
import android.widget.Toast;
import androidx.activity.result.ActivityResult;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;

/**
 * phone_action 카드의 휴대폰 기본 기능(알람·타이머·일정·지도·전화·문자·메일)을 Android 공식 intent 로 연다.
 *
 * <p>시연 앱·스토어 앱 공통이고 접근성·화면 조작을 쓰지 않는다. 기본 앱을 열기만 하며 저장·통화·전송은 원장이 그 앱에서 누른다. 전화·문자·메일의
 * 받는 사람은 연락처 선택 화면(ACTION_PICK)에서 원장이 고르고, 고른 번호·주소는 이 기기 안에서 intent 를 만드는 데만 쓴다(웹 페이지·서버로
 * 돌려주지 않는다). 연락처 읽기 권한은 필요 없다: 선택 화면이 고른 한 건만 읽게 해 준다.
 *
 * <p>말로 앱 찾아 켜기(openApp·launchApp): 실행 화면이 있는 앱만 공식 방법(매니페스트 queries 의 MAIN/LAUNCHER +
 * queryIntentActivities)으로 보고, 원장이 말한 이름과 기기 안에서 맞춰 실행 화면을 연다. QUERY_ALL_PACKAGES·접근성은 쓰지 않는다. 앱
 * 목록은 서버로 보내지 않고, 웹 페이지에는 후보 몇 개의 이름과 기기 안 열쇠만 돌려준다.
 */
@CapacitorPlugin(name = "CodiIntents")
public class CodiIntentsPlugin extends Plugin {
  private String origin;
  private PhoneIntent pending;

  @Override
  public void load() {
    origin = CodiWidgetLines.origin(getBridge().getConfig().getAllowNavigation());
  }

  /** 코디 대화 화면에서 부른 것만 연다. */
  private boolean trusted() {
    String location = getBridge().getWebView().getUrl();
    if (location == null) return false;
    Uri uri = Uri.parse(location);
    return origin.equals(uri.getScheme() + "://" + uri.getAuthority()) && "/codi".equals(uri.getPath());
  }

  @PluginMethod
  public void open(PluginCall call) {
    getActivity()
        .runOnUiThread(
            () -> {
              PhoneIntent plan =
                  PhoneIntent.of(
                      call.getString("app", ""),
                      call.getString("action", ""),
                      call.getString("target", ""),
                      call.getString("message", ""),
                      call.getString("when", ""),
                      call.getString("minutes", ""),
                      call.getString("subject", ""),
                      TimeZone.getDefault());
              if (!trusted() || plan == null) {
                call.reject("휴대폰에서 열 내용을 확인하지 못했어요. 다시 말씀해 주세요.");
                return;
              }
              if (plan.kind == PhoneIntent.Kind.MAP_ROUTE) {
                route(call, plan);
                return;
              }
              if (plan.pick() == PhoneIntent.Pick.NONE) {
                launch(call, plan, null);
                return;
              }
              pending = plan;
              Toast.makeText(getContext(), plan.pickPrompt(), Toast.LENGTH_SHORT).show();
              Uri contacts =
                  plan.pick() == PhoneIntent.Pick.EMAIL
                      ? ContactsContract.CommonDataKinds.Email.CONTENT_URI
                      : ContactsContract.CommonDataKinds.Phone.CONTENT_URI;
              try {
                startActivityForResult(call, new Intent(Intent.ACTION_PICK, contacts), "onRecipientPicked");
              } catch (ActivityNotFoundException missing) {
                pending = null;
                call.reject("연락처 선택 화면을 열 수 없어요.");
              }
            });
  }

  @ActivityCallback
  private void onRecipientPicked(PluginCall call, ActivityResult result) {
    PhoneIntent plan = pending;
    pending = null;
    if (call == null) return;
    if (plan == null || result.getResultCode() != android.app.Activity.RESULT_OK || result.getData() == null
        || result.getData().getData() == null) {
      call.resolve(new JSObject().put("opened", false).put("message", "받는 사람을 고르지 않아 열지 않았어요."));
      return;
    }
    String column =
        plan.pick() == PhoneIntent.Pick.EMAIL
            ? ContactsContract.CommonDataKinds.Email.ADDRESS
            : ContactsContract.CommonDataKinds.Phone.NUMBER;
    String picked = null;
    try (Cursor cursor =
        getContext().getContentResolver().query(result.getData().getData(), new String[] {column}, null, null, null)) {
      if (cursor != null && cursor.moveToFirst()) picked = cursor.getString(0);
    } catch (RuntimeException unreadable) {
      picked = null;
    }
    String recipient = plan.recipientUri(picked);
    if (recipient == null) {
      call.resolve(new JSObject().put("opened", false).put("message", "고른 연락처에 번호나 메일 주소가 없어요."));
      return;
    }
    launch(call, plan, recipient);
  }

  /** 기본 앱을 연다. 결과로는 열었는지만 돌려준다(번호·주소는 돌려주지 않음). */
  private void launch(PluginCall call, PhoneIntent plan, String recipient) {
    Intent intent;
    switch (plan.kind) {
      case ALARM:
        intent =
            new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, plan.hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, plan.minute)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, false);
        if (!plan.title.isEmpty()) intent.putExtra(AlarmClock.EXTRA_MESSAGE, plan.title);
        break;
      case TIMER:
        intent =
            new Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, plan.seconds)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, false);
        if (!plan.title.isEmpty()) intent.putExtra(AlarmClock.EXTRA_MESSAGE, plan.title);
        break;
      case CALENDAR:
        intent =
            new Intent(Intent.ACTION_INSERT)
                .setData(CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, plan.beginMillis)
                .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, plan.endMillis)
                .putExtra(CalendarContract.Events.TITLE, plan.title);
        if (!plan.text.isEmpty()) intent.putExtra(CalendarContract.Events.DESCRIPTION, plan.text);
        break;
      case MAP_SEARCH:
        intent = new Intent(Intent.ACTION_VIEW, Uri.parse(plan.mapUri()));
        break;
      case DIAL:
        // 전화 거는 화면만 연다. 통화 버튼은 원장이 누른다(CALL_PHONE 권한 없음).
        intent = new Intent(Intent.ACTION_DIAL, Uri.parse(recipient));
        break;
      case SMS:
        intent = new Intent(Intent.ACTION_SENDTO, Uri.parse(recipient)).putExtra("sms_body", plan.text);
        break;
      default:
        intent = new Intent(Intent.ACTION_SENDTO, Uri.parse(recipient)).putExtra(Intent.EXTRA_TEXT, plan.text);
        if (!plan.subject.isEmpty()) intent.putExtra(Intent.EXTRA_SUBJECT, plan.subject);
        break;
    }
    try {
      getActivity().startActivity(intent);
    } catch (ActivityNotFoundException missing) {
      call.reject("이 휴대폰에서 열 기본 앱을 찾지 못했어요.");
      return;
    }
    call.resolve(new JSObject().put("opened", true));
  }

  /**
   * 길 안내: 설치된 앱 순서(네이버 지도 → 카카오맵 → geo: 검색)로 연다. 목적지 좌표는 기기 Geocoder 로 찾고(목적지 이름만 쓰임), 못 찾으면 각
   * 앱의 검색 화면으로 연다. Geocoder 는 막힐 수 있어 UI 스레드 밖에서 부른다.
   */
  private void route(PluginCall call, PhoneIntent plan) {
    new Thread(
            () -> {
              double[] destination = geocode(plan.title);
              getActivity()
                  .runOnUiThread(
                      () -> {
                        for (PhoneIntent.Route candidate :
                            plan.routes(destination, getContext().getPackageName(), this::installed)) {
                          Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(candidate.uri));
                          if (candidate.pkg != null) intent.setPackage(candidate.pkg);
                          try {
                            getActivity().startActivity(intent);
                            call.resolve(new JSObject().put("opened", true));
                            return;
                          } catch (ActivityNotFoundException missing) {
                            // 다음 후보.
                          }
                        }
                        call.reject("이 휴대폰에서 길 안내를 열 지도 앱을 찾지 못했어요.");
                      });
            },
            "codi-route")
        .start();
  }

  /** 네이버 지도·카카오맵 설치 여부(매니페스트 queries 에 두 패키지). */
  private boolean installed(String pkg) {
    try {
      getContext().getPackageManager().getPackageInfo(pkg, 0);
      return true;
    } catch (android.content.pm.PackageManager.NameNotFoundException absent) {
      return false;
    }
  }

  /** 목적지 이름 → {위도, 경도}. 못 찾거나 Geocoder 가 없으면 null. */
  @SuppressWarnings("deprecation")
  private double[] geocode(String place) {
    if (!android.location.Geocoder.isPresent()) return null;
    try {
      var found = new android.location.Geocoder(getContext(), java.util.Locale.KOREA).getFromLocationName(place, 1);
      if (found == null || found.isEmpty()) return null;
      return new double[] {found.get(0).getLatitude(), found.get(0).getLongitude()};
    } catch (java.io.IOException | RuntimeException unavailable) {
      return null;
    }
  }

  /** 말한 이름으로 앱을 찾는다. 1개면 바로 열고, 여러 개면 후보(이름·열쇠)를, 없으면 안내 문구를 돌려준다. */
  @PluginMethod
  public void openApp(PluginCall call) {
    String name = call.getString("name", "");
    getActivity()
        .runOnUiThread(
            () -> {
              if (!trusted() || name == null || name.trim().isEmpty() || name.length() > 40) {
                call.reject("열 앱 이름을 확인하지 못했어요. 다시 말씀해 주세요.");
                return;
              }
              AppMatcher.Result found = AppMatcher.match(name, launcherApps());
              if (found.kind == AppMatcher.Kind.OPEN) {
                startApp(call, found.apps.get(0));
                return;
              }
              if (found.kind == AppMatcher.Kind.NONE) {
                // 없는 앱: 화면에 [설치하기] 버튼만 보인다. 스토어는 원장이 누를 때 installApp 으로 연다.
                call.resolve(new JSObject().put("opened", false).put("message", AppMatcher.notFound(name))
                    .put("install", AppMatcher.store(name) != null));
                return;
              }
              JSArray candidates = new JSArray();
              for (AppMatcher.App app : found.apps)
                candidates.put(new JSObject().put("label", app.label).put("key", app.key));
              call.resolve(new JSObject().put("opened", false).put("candidates", candidates));
            });
  }

  /** 후보 버튼에서 고른 앱을 연다. 열쇠가 이 휴대폰의 실행 앱일 때만 연다. */
  @PluginMethod
  public void launchApp(PluginCall call) {
    String key = call.getString("key", "");
    getActivity()
        .runOnUiThread(
            () -> {
              if (!trusted() || key == null || key.isEmpty()) {
                call.reject("고른 앱을 확인하지 못했어요.");
                return;
              }
              for (AppMatcher.App app : launcherApps()) {
                if (app.key.equals(key)) {
                  startApp(call, app);
                  return;
                }
              }
              call.resolve(new JSObject().put("opened", false).put("message", "고른 앱을 이 휴대폰에서 찾지 못했어요."));
            });
  }

  /** [설치하기]: Play 스토어 앱(market://)을 열고, 없으면 웹 주소로 연다. 설치는 원장이 스토어에서 직접 누른다. */
  @PluginMethod
  public void installApp(PluginCall call) {
    String name = call.getString("name", "");
    getActivity()
        .runOnUiThread(
            () -> {
              AppMatcher.Store store = name == null || name.length() > 40 ? null : AppMatcher.store(name);
              if (!trusted() || store == null) {
                call.reject("설치할 앱 이름을 확인하지 못했어요.");
                return;
              }
              for (String uri : new String[] {store.market, store.web}) {
                try {
                  getActivity().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(uri)));
                  call.resolve(new JSObject().put("store", true));
                  return;
                } catch (ActivityNotFoundException missing) {
                  // 다음 주소.
                }
              }
              call.resolve(new JSObject().put("store", false).put("message", "Play 스토어를 열지 못했어요."));
            });
  }

  /** 홈 화면에 아이콘이 있는 앱(MAIN/LAUNCHER). 코디 자신은 뺀다. */
  private List<AppMatcher.App> launcherApps() {
    PackageManager pm = getContext().getPackageManager();
    Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    List<AppMatcher.App> apps = new ArrayList<>();
    String self = getContext().getPackageName();
    for (ResolveInfo info : pm.queryIntentActivities(launcher, 0)) {
      if (info.activityInfo == null || self.equals(info.activityInfo.packageName)) continue;
      CharSequence label = info.loadLabel(pm);
      apps.add(new AppMatcher.App(label == null ? "" : label.toString(), info.activityInfo.packageName));
    }
    return apps;
  }

  private void startApp(PluginCall call, AppMatcher.App app) {
    Intent intent = getContext().getPackageManager().getLaunchIntentForPackage(app.key);
    if (intent == null) {
      call.resolve(new JSObject().put("opened", false).put("message", AppMatcher.notFound(app.label)));
      return;
    }
    try {
      getActivity().startActivity(intent);
    } catch (ActivityNotFoundException missing) {
      call.resolve(new JSObject().put("opened", false).put("message", AppMatcher.notFound(app.label)));
      return;
    }
    call.resolve(new JSObject().put("opened", true).put("label", app.label));
  }
}
