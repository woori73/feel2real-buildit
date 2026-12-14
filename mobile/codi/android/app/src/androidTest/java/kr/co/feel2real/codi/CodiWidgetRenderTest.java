package kr.co.feel2real.codi;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.util.DisplayMetrics;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class CodiWidgetRenderTest {

    @Test
    public void givenTodayLines_whenWidgetRendered_thenFaceAndThreeLinesDrawnAndSavedAsPng() throws Exception {
        // given
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        List<String> today = List.of("오늘 수업 2개 · 첫 수업 15:00 고1 수학", "출결 기록 아직 없음", "채점 기다리는 답지 2건");
        DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        int width = Math.round(390 * metrics.density) - Math.round(32 * metrics.density);
        int height = Math.round(150 * metrics.density);
        FrameLayout parent = new FrameLayout(context);

        // when
        View widget = CodiWidgetProvider.views(context, today).apply(context, parent);
        widget.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        widget.layout(0, 0, width, height);
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        widget.draw(new Canvas(bitmap));
        // connectedAndroidTest uninstalls the app afterwards, so keep the PNG in shell-owned /data/local/tmp for CI.
        ParcelFileDescriptor[] shell = InstrumentationRegistry.getInstrumentation().getUiAutomation()
            .executeShellCommandRw("dd of=/data/local/tmp/codi-widget.png");
        try (FileOutputStream stream = new ParcelFileDescriptor.AutoCloseOutputStream(shell[1])) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
        }
        try (InputStream done = new ParcelFileDescriptor.AutoCloseInputStream(shell[0])) {
            while (done.read() != -1) { /* wait until dd exits */ }
        }

        // then
        assertNotNull(widget.findViewById(R.id.codi_widget_face));
        assertEquals("· 출결 기록 아직 없음", ((TextView) widget.findViewById(R.id.codi_widget_line2)).getText().toString());
        assertEquals(View.VISIBLE, widget.findViewById(R.id.codi_widget_line3).getVisibility());
    }

    @Test
    public void givenWidgetDeepLink_whenResolved_thenCodiMainActivityOpens() {
        // given
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Intent tap = new Intent(Intent.ACTION_VIEW, Uri.parse(CodiWidgetLines.VOICE_LINK)).setPackage(context.getPackageName());

        // when
        ResolveInfo info = context.getPackageManager().resolveActivity(tap, 0);

        // then
        assertNotNull(info);
        assertEquals(MainActivity.class.getName(), info.activityInfo.name);
    }
}
