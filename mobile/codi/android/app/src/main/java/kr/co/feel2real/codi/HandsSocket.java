package kr.co.feel2real.codi;

import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

/**
 * 코디 손 → 코디 서버 바깥 방향 연결(wss + Bearer 열쇠). 끊기면 2·4·8·16·30초 간격으로 다시 붙는다. 30초마다 ping.
 * 열쇠가 무효(401·403)면 다시 붙지 않고 「내 폰 연결」에서 새 열쇠를 받을 때까지 쉰다.
 */
final class HandsSocket {
  interface Listener {
    /** 서버 글 한 개. 답은 send 로 보낸다. 작업 스레드에서 불린다. */
    void onText(String text);
  }

  private final OkHttpClient http = new OkHttpClient.Builder()
      .pingInterval(30, TimeUnit.SECONDS)
      .readTimeout(0, TimeUnit.MILLISECONDS)
      .build();
  private final Handler retry = new Handler(Looper.getMainLooper());
  private final Listener listener;
  private WebSocket socket;
  private String url, token;
  private int failures;
  private boolean stopped = true;

  HandsSocket(Listener listener) {
    this.listener = listener;
  }

  /** 주소·열쇠로 붙는다. 같은 값으로 이미 붙어 있으면 그대로 둔다. */
  synchronized void open(String url, String token) {
    if (!stopped && url.equals(this.url) && token.equals(this.token) && socket != null) return;
    close();
    this.url = url;
    this.token = token;
    this.failures = 0;
    this.stopped = false;
    connect();
  }

  synchronized void close() {
    stopped = true;
    retry.removeCallbacksAndMessages(null);
    if (socket != null) socket.close(1000, "bye");
    socket = null;
  }

  synchronized boolean send(String text) {
    return socket != null && socket.send(text);
  }

  private synchronized void connect() {
    if (stopped) return;
    Request request = new Request.Builder().url(url).header("Authorization", "Bearer " + token)
        .header("X-Device-ID", "codi-hands").build();
    socket = http.newWebSocket(request, new WebSocketListener() {
      @Override
      public void onOpen(WebSocket ws, Response response) {
        synchronized (HandsSocket.this) {
          failures = 0;
        }
      }

      @Override
      public void onMessage(WebSocket ws, String text) {
        listener.onText(text);
      }

      @Override
      public void onClosed(WebSocket ws, int code, String reason) {
        again(ws, false);
      }

      @Override
      public void onFailure(WebSocket ws, Throwable error, Response response) {
        int status = response == null ? 0 : response.code();
        again(ws, status == 401 || status == 403);
      }
    });
  }

  private synchronized void again(WebSocket which, boolean refused) {
    if (which != socket || stopped) return;
    socket = null;
    if (refused) {
      stopped = true; // 열쇠가 바뀌었다: 새 열쇠가 올 때까지 쉰다
      return;
    }
    failures++;
    retry.postDelayed(this::connect, HandsWire.retryDelayMs(failures));
  }
}
