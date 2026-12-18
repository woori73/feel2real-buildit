package kr.co.feel2real.codi;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import java.util.ArrayList;

/**
 * 떠 있는 코디의 「말하기」를 받는 투명 화면. 코디 앱이 뒤에 있으면 안드로이드가 마이크를 막아 「못 들었어요」만 나왔다
 * (원장 2026-12-16 폴드6). 듣는 몇 초 동안만 이 화면을 앞에 두어 코디가 앞에 있는 앱이 되게 하고, 다 들으면 바로 닫는다.
 */
public final class ListenActivity extends Activity {
  /** 들은 결과를 떠 있는 코디에 넘긴다(메인 스레드). */
  interface Ears {
    void ready();
    void partial(String heard);
    void heard(String said);
    /** error: 안드로이드 받아쓰기 오류 번호(0 = 결과 없이 닫힘). */
    void failed(boolean noMic, int error);
  }

  private static Ears waiting;
  /** 지금 듣는 화면(섬의 코디 얼굴을 다시 누르면 듣기를 끝내려고 쥔다). */
  private static java.lang.ref.WeakReference<ListenActivity> live;
  private SpeechRecognizer recognizer;
  private boolean done;
  /** 이번 듣기에서 알아들은 글 전체(인식기가 중간 글을 처음부터 다시 보내도 앞부분을 지우지 않는다). */
  private final SpeechJoin join = new SpeechJoin();

  /** 듣기 화면을 연다. 못 열면 false(그때는 떠 있는 창에서 바로 듣는다). */
  static boolean open(Context context, Ears ears) {
    // 단추 한 번에 듣기가 두 번 불려 두 번째가 「이미 듣는 중」으로 막혔다(차원연산7 폴드6 기록). 듣는 중이면 무시한다.
    if (waiting != null) return true;
    waiting = ears;
    try {
      context.startActivity(new Intent(context, ListenActivity.class)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
      return true;
    } catch (RuntimeException blocked) {
      waiting = null;
      return false;
    }
  }

  /** 듣기를 끝낸다(들은 말은 그대로 넘긴다). 듣는 화면이 없으면 false. 메인 스레드에서 부른다. */
  static boolean stopListening() {
    ListenActivity now = live == null ? null : live.get();
    if (now == null || now.done || now.recognizer == null) return false;
    now.recognizer.stopListening();
    return true;
  }

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    live = new java.lang.ref.WeakReference<>(this);
    if (!SpeechRecognizer.isRecognitionAvailable(this)) {
      end(null, true, SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS);
      return;
    }
    recognizer = SpeechRecognizer.createSpeechRecognizer(this);
    recognizer.setRecognitionListener(new RecognitionListener() {
      @Override public void onReadyForSpeech(Bundle params) { if (waiting != null) waiting.ready(); }
      @Override public void onBeginningOfSpeech() {}
      @Override public void onRmsChanged(float rmsdB) {}
      @Override public void onBufferReceived(byte[] buffer) {}
      @Override public void onEndOfSpeech() {}
      // 끊겨도(오류·결과 없이 닫힘) 알아들은 말은 버리지 않고 그 말을 들은 것으로 넘긴다(원장 실사용 2026-12-17 「유튜브 열어」).
      @Override public void onError(int error) {
        join.finalText(null);
        end(join.text(), error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, error);
      }
      @Override public void onPartialResults(Bundle partial) {
        String heard = first(partial);
        if (heard == null || waiting == null) return;
        join.partial(heard);
        waiting.partial(join.text());
      }
      @Override public void onEvent(int eventType, Bundle params) {}
      @Override public void onResults(Bundle results) {
        join.finalText(first(results));
        end(join.text(), false, 0);
      }
    });
    try {
      recognizer.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
          .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
          .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR")
          .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
          .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, FloatingTalk.SILENCE_MS)
          .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, FloatingTalk.SILENCE_MS));
    } catch (RuntimeException noMic) {
      end(null, true, SpeechRecognizer.ERROR_CLIENT);
    }
  }

  private static String first(Bundle bundle) {
    ArrayList<String> heard = bundle == null ? null : bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
    return heard == null || heard.isEmpty() ? null : heard.get(0);
  }

  /** 한 번만 결과를 넘기고 닫는다. */
  private void end(String said, boolean noMic, int error) {
    if (done) return;
    done = true;
    Ears ears = waiting;
    waiting = null;
    if (ears != null) {
      if (FloatingTalk.worthSending(said)) ears.heard(said);
      else ears.failed(noMic, error);
    }
    finish();
    overridePendingTransition(0, 0);
  }

  @Override
  protected void onDestroy() {
    if (recognizer != null) recognizer.destroy();
    join.finalText(null);
    end(join.text(), false, 0);
    super.onDestroy();
  }
}
