package kr.co.feel2real.codi;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

/** 홈 화면 「주제별 앱」 위젯: 누르면 주제별 앱 서랍이 늘 같은 주제 순서로 열린다. 주제 단추는 그 주제로 바로 내려간다. */
public class AppDrawerWidget extends AppWidgetProvider {
    private static final int[] TOPIC_IDS = { R.id.app_drawer_widget_topic1, R.id.app_drawer_widget_topic2, R.id.app_drawer_widget_topic3 };
    private static final String[] TOPICS = { AppTopics.AI, AppTopics.WORK, AppTopics.MONEY };

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.app_drawer_widget);
        views.setOnClickPendingIntent(R.id.app_drawer_widget_root, open(context, null, 0));
        for (int i = 0; i < TOPIC_IDS.length; i++) {
            views.setTextViewText(TOPIC_IDS[i], TOPICS[i]);
            views.setOnClickPendingIntent(TOPIC_IDS[i], open(context, TOPICS[i], i + 1));
        }
        for (int id : ids) manager.updateAppWidget(id, views);
    }

    private static PendingIntent open(Context context, String topic, int requestCode) {
        Intent intent = new Intent(context, AppDrawerActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (topic != null) intent.putExtra(AppDrawerActivity.EXTRA_TOPIC, topic);
        return PendingIntent.getActivity(context, requestCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
