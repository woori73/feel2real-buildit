package kr.co.feel2real.codi;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.ContactsContract;
import android.widget.Toast;
import androidx.activity.result.ActivityResult;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.util.TimeZone;

/**
 * phone_action 카드의 휴대폰 기본 기능(알람·타이머·일정·지도·전화·문자·메일)을 Android 공식 intent 로 연다.
 *
 * <p>시연 앱·스토어 앱 공통이고 접근성·화면 조작을 쓰지 않는다. 기본 앱을 열기만 하며 저장·통화·전송은 원장이 그 앱에서 누른다. 전화·문자·메일의
 * 받는 사람은 연락처 선택 화면(ACTION_PICK)에서 원장이 고르고, 고른 번호·주소는 이 기기 안에서 intent 를 만드는 데만 쓴다(웹 페이지·서버로
 * 돌려주지 않는다). 연락처 읽기 권한은 필요 없다: 선택 화면이 고른 한 건만 읽게 해 준다.
 */
@CapacitorPlugin(name = "CodiIntents")
public class CodiIntentsPlugin extends Plugin {
  private String origin;
  private PhoneIntent pending;

  @Override
  public void load() {
    origin = CodiWidgetLines.origin(getBridge().getConfig().getAllowNavigation());
  }

  /** 코디 대화 화면(원장 /codi, 학생 /naesintest/app/codi)에서 부른 것만 연다. */
  private boolean trusted() {
    String location = getBridge().getWebView().getUrl();
    if (location == null) return false;
    Uri uri = Uri.parse(location);
    return origin.equals(uri.getScheme() + "://" + uri.getAuthority()) && PhoneIntent.trustedPath(uri.getPath());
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
              if (plan.kind == PhoneIntent.Kind.ALARM) {
                alarm(call, plan);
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

  /**
   * 알람: 코디가 직접 맞춘다(날짜까지). 정확한 시각 알람 권한이 없으면 그 설정 화면을 열고, 돌아오면 바로 맞춘다(버드와 같은 흐름).
   * 코디가 못 맞추면 시계 앱을 연다(날짜 없는 알람만).
   */
  private void alarm(PluginCall call, PhoneIntent plan) {
    if (CodiAlarm.allowed(getContext())) {
      finishAlarm(call, plan);
      return;
    }
    pending = plan;
    Toast.makeText(getContext(), "「권한 허용」을 켜고 돌아오면 코디가 알람을 맞춰요.", Toast.LENGTH_LONG).show();
    try {
      startActivityForResult(call, CodiAlarm.permissionScreen(getContext()), "onAlarmPermission");
    } catch (ActivityNotFoundException missing) {
      pending = null;
      finishAlarm(call, plan);
    }
  }

  @ActivityCallback
  private void onAlarmPermission(PluginCall call, ActivityResult result) {
    PhoneIntent plan = pending;
    pending = null;
    if (call == null || plan == null) return;
    finishAlarm(call, plan);
  }

  private void finishAlarm(PluginCall call, PhoneIntent plan) {
    TimeZone zone = TimeZone.getDefault();
    long at = plan.beginMillis > 0 ? plan.beginMillis
        : CodiAlarm.nextAt(System.currentTimeMillis(), plan.hour, plan.minute, zone);
    if (CodiAlarm.set(getContext(), at, plan.title)) {
      String when = CodiAlarm.label(at, zone);
      Toast.makeText(getContext(), "⏰ " + when + " 알람을 맞췄어요.", Toast.LENGTH_SHORT).show();
      call.resolve(new JSObject().put("opened", true).put("message", when + " 알람을 맞췄어요."));
      return;
    }
    if (plan.beginMillis > 0) {
      call.resolve(new JSObject().put("opened", false)
          .put("message", "알람 권한이 꺼져 있어 맞추지 못했어요. 다시 누르고 「권한 허용」을 켜 주세요."));
      return;
    }
    launch(call, plan, null); // 시계 앱으로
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
}
