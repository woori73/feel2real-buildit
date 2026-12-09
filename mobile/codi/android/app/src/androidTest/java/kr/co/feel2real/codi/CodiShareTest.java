package kr.co.feel2real.codi;

import android.content.Intent;
import android.content.pm.PackageManager;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import static org.junit.Assert.*;

public class CodiShareTest {
    @Test public void givenTextOrImage_whenAndroidResolvesShare_thenCodiIsAnAvailableTarget() {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        for (String mime : new String[]{"text/plain", "image/png"}) {
            var incoming = new Intent(Intent.ACTION_SEND).setType(mime).setPackage(context.getPackageName());
            var match = context.getPackageManager().resolveActivity(incoming, PackageManager.MATCH_DEFAULT_ONLY);
            assertNotNull(match);
            assertEquals(MainActivity.class.getName(), match.activityInfo.name);
        }
    }

    @Test public void givenInstruction_whenOpeningChooser_thenHumanSelectsRecipient() {
        String text = "[코디 위임] 이번 주 공개 행사 일정을 확인해 줘";
        Intent chooser = CodiSharePlugin.chooser(text);
        assertEquals(Intent.ACTION_CHOOSER, chooser.getAction());
        Intent send = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertNotNull(send);
        assertEquals(Intent.ACTION_SEND, send.getAction());
        assertEquals("text/plain", send.getType());
        assertEquals(text, send.getStringExtra(Intent.EXTRA_TEXT));
        assertNull(send.getPackage());
        assertNull(send.getComponent());
    }

    @Test public void givenSelectedText_whenAndroidResolvesProcessText_thenCodiOffersAskCodi() {
        var context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        var selected = new Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain").setPackage(context.getPackageName());
        var match = context.getPackageManager().resolveActivity(selected, PackageManager.MATCH_DEFAULT_ONLY);
        assertNotNull(match);
        assertEquals(MainActivity.class.getName(), match.activityInfo.name);
        assertEquals("코디에게", match.loadLabel(context.getPackageManager()).toString());
    }

    @Test public void givenAssistantPackage_whenHandingOff_thenOnlyThatAppsShareScreen() {
        String text = "[코디 위임] 이번 주 공개 행사 일정을 확인해 줘";
        Intent send = CodiSharePlugin.handoffIntent("com.example.assistant.a", text);
        assertEquals(Intent.ACTION_SEND, send.getAction());
        assertEquals("text/plain", send.getType());
        assertEquals("com.example.assistant.a", send.getPackage());
        assertEquals(text, send.getStringExtra(Intent.EXTRA_TEXT));
        assertNull(send.getComponent());
    }
}
