package kr.co.feel2real.codi;

import android.app.Notification;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import org.json.JSONObject;

/**
 * 원장이 「알림 접근」에서 코디를 허용한 동안만 돈다. 비서 앱(AssistantNotice) 알림만 코디 손 연결(같은 :hands 프로세스)로 F2R에 넘기고,
 * 서버는 내 비서방에 「코디」 글로 남겨 Claude 두뇌가 먼저 읽고 준비하게 한다. 알림을 지우거나 누르지 않는다.
 */
public class AssistantNoticeListener extends NotificationListenerService {
  @Override
  public void onNotificationPosted(StatusBarNotification sbn) {
    Notification n = sbn.getNotification();
    if (n == null || sbn.isOngoing() || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
    Bundle extras = n.extras;
    String name =
        AssistantNotice.assistant(
            sbn.getPackageName(),
            label(sbn.getPackageName()),
            extras.getCharSequence(Notification.EXTRA_TITLE),
            extras.getCharSequence(Notification.EXTRA_SUB_TEXT));
    if (name == null) return;
    String title = AssistantNotice.clean(extras.getCharSequence(Notification.EXTRA_TITLE));
    CharSequence big = extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
    String text = AssistantNotice.clean(big != null ? big : extras.getCharSequence(Notification.EXTRA_TEXT));
    if (title.isEmpty() && text.isEmpty()) return;
    String key = sbn.getKey() + "|" + sbn.getPostTime();
    try {
      // 코디 손이 꺼져 있으면 보내지 않는다(알림은 휴대폰에 그대로 남는다).
      CodiHands.sendNotice(
          new JSONObject()
              .put("event", "notice")
              .put("app", name)
              .put("title", title)
              .put("text", text)
              .put("key", key)
              .toString());
    } catch (org.json.JSONException ignored) {
      // 글을 만들지 못하면 보내지 않는다.
    }
  }

  private String label(String pkg) {
    try {
      PackageManager pm = getPackageManager();
      return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
    } catch (Exception unknown) {
      return null;
    }
  }

}
