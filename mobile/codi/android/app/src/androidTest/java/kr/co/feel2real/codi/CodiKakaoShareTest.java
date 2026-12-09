package kr.co.feel2real.codi;

import android.content.Intent;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class CodiKakaoShareTest {
    @Test
    public void givenApprovedTextWhenOpeningThenOnlyKakaoCanHandleItAndOwnerSelectsRecipient() {
        Intent picker = CodiKakaoSharePlugin.picker("가명 수업 안내", "https://example.test/notice");
        assertEquals("com.kakao.talk", picker.getPackage());
        assertEquals(Intent.ACTION_SEND, picker.getAction());
        assertEquals("가명 수업 안내\nhttps://example.test/notice", picker.getStringExtra(Intent.EXTRA_TEXT));
        assertEquals(1, picker.getExtras().size());
    }

    @Test(expected = IllegalArgumentException.class)
    public void givenIntentInsteadOfContentLinkWhenOpeningThenReject() {
        CodiKakaoSharePlugin.picker("가명 안내", "intent://not-a-content-link");
    }
}
