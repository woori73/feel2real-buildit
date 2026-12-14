package kr.co.feel2real.codi;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import java.time.LocalDateTime;
import java.util.function.Consumer;

/**
 * 비서실장 시연 자체 녹화(phoneDemo 빌드에서만 선언). 원장이 시스템 동의창에서 직접 「시작」을 누른 뒤에만 시작한다.
 *
 * <p>화면 크기 그대로, 소리 없음. 파일은 MediaStore Movies/코디 시연/ 에만 저장하고 서버·Claude로 보내지 않는다. 녹화 중에는 알림을
 * 띄우고, 어떤 끝 경로든 {@link #end} 한 번으로 멈추고 파일을 닫는다.
 */
public final class ScreenRecordService extends Service {
  static final String FOLDER = "코디 시연";
  private static final String CHANNEL = "codi_demo_record";
  private static final String ACTION_STOP = "kr.co.feel2real.codi.STOP_RECORDING";
  private static final int NOTIFICATION_ID = 4172;

  private static ScreenRecordService running;
  private static Intent pendingConsent;
  private static int pendingCode;
  private static Runnable pendingStarted;
  private static Consumer<String> pendingFailed;

  private final Handler main = new Handler(Looper.getMainLooper());
  private MediaProjection projection;
  private VirtualDisplay display;
  private MediaRecorder recorder;
  private ParcelFileDescriptor file;
  private Uri uri;
  private boolean started, ended, endScheduled;

  /** 이 기기에서 녹화할 수 있는지(MediaStore 폴더 저장은 Android 10 이상). */
  static boolean supported() {
    return BuildConfig.PHONE_DEMO && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q;
  }

  /** 동의창 결과를 받아 녹화 서비스를 띄운다. 녹화가 실제로 시작되면 started, 아니면 failed(이유)를 메인 스레드에서 부른다. */
  static void begin(
      Context context, int resultCode, Intent consent, Runnable started, Consumer<String> failed) {
    pendingCode = resultCode;
    pendingConsent = consent;
    pendingStarted = started;
    pendingFailed = failed;
    try {
      context.startForegroundService(new Intent(context, ScreenRecordService.class));
    } catch (RuntimeException e) {
      clearPending();
      failed.accept("녹화 서비스를 시작하지 못했어요.");
    }
  }

  /** 녹화를 멈추고 파일을 닫는다. delayMs 뒤에 멈추면 보고 화면까지 영상에 남는다. 녹화 중이 아니면 아무것도 하지 않는다. */
  static void end(long delayMs) {
    ScreenRecordService s = running;
    if (s == null) return;
    if (delayMs <= 0) {
      if (!s.endScheduled) s.finishRecording();
      return;
    }
    s.endScheduled = true;
    s.main.postDelayed(s::finishRecording, delayMs);
  }

  static boolean active() {
    return running != null;
  }

  private static void clearPending() {
    pendingConsent = null;
    pendingStarted = null;
    pendingFailed = null;
  }

  @Override
  public int onStartCommand(Intent intent, int flags, int startId) {
    if (intent != null && ACTION_STOP.equals(intent.getAction())) {
      finishRecording();
      return START_NOT_STICKY;
    }
    if (started) return START_NOT_STICKY;
    started = true;
    Runnable ok = pendingStarted;
    Consumer<String> failed = pendingFailed;
    Intent consent = pendingConsent;
    int code = pendingCode;
    clearPending();
    try {
      // Android 14부터 동의 결과를 쓰기 전에 mediaProjection 종류의 포그라운드 서비스여야 한다.
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        startForeground(
            NOTIFICATION_ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
      else startForeground(NOTIFICATION_ID, notification());
      if (consent == null || !supported()) throw new IllegalStateException("녹화 동의가 없어요.");
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) record(code, consent);
      running = this;
      if (ok != null) main.post(ok);
    } catch (Exception e) {
      finishRecording();
      if (failed != null) main.post(() -> failed.accept("녹화를 시작하지 못했어요."));
    }
    return START_NOT_STICKY;
  }

  @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
  private void record(int code, Intent consent) throws Exception {
    int width, height, dpi;
    WindowManager windows = getSystemService(WindowManager.class);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      Rect box = windows.getMaximumWindowMetrics().getBounds();
      width = box.width();
      height = box.height();
      dpi = getResources().getConfiguration().densityDpi;
    } else {
      DisplayMetrics m = new DisplayMetrics();
      windows.getDefaultDisplay().getRealMetrics(m);
      width = m.widthPixels;
      height = m.heightPixels;
      dpi = m.densityDpi;
    }
    width = DemoRecording.even(width);
    height = DemoRecording.even(height);

    ContentValues values = new ContentValues();
    values.put(MediaStore.Video.Media.DISPLAY_NAME, DemoRecording.fileName(LocalDateTime.now()));
    values.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
    values.put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/" + FOLDER);
    values.put(MediaStore.Video.Media.IS_PENDING, 1);
    uri =
        getContentResolver()
            .insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values);
    if (uri == null) throw new IllegalStateException("저장 위치를 만들지 못했어요.");
    file = getContentResolver().openFileDescriptor(uri, "w");

    recorder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? new MediaRecorder(this) : new MediaRecorder();
    // 소리는 넣지 않는다(오디오 소스를 설정하지 않음).
    recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
    recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
    recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
    recorder.setVideoSize(width, height);
    recorder.setVideoFrameRate(30);
    recorder.setVideoEncodingBitRate(Math.max(4_000_000, Math.min(16_000_000, width * height * 3)));
    recorder.setOutputFile(file.getFileDescriptor());
    recorder.prepare();

    MediaProjectionManager manager = getSystemService(MediaProjectionManager.class);
    projection = manager.getMediaProjection(code, consent);
    if (projection == null) throw new IllegalStateException("녹화 동의를 쓸 수 없어요.");
    // 원장이 상태 표시줄에서 공유를 끝내면 여기로 온다.
    projection.registerCallback(
        new MediaProjection.Callback() {
          @Override
          public void onStop() {
            main.post(ScreenRecordService.this::finishRecording);
          }
        },
        main);
    display =
        projection.createVirtualDisplay(
            "codi-demo-record",
            width,
            height,
            dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            recorder.getSurface(),
            null,
            main);
    recorder.start();
  }

  /** 멈춤 · 파일 닫기 · 알림 내리기. 여러 번 불려도 한 번만 처리한다. */
  private void finishRecording() {
    if (ended) return;
    ended = true;
    if (running == this) running = null;
    boolean saved = false;
    if (recorder != null) {
      try {
        recorder.stop();
        saved = true;
      } catch (RuntimeException noFrames) {
        // 화면이 한 장도 안 찍혔으면 빈 파일을 지운다.
      }
      recorder.release();
      recorder = null;
    }
    if (display != null) {
      display.release();
      display = null;
    }
    if (projection != null) {
      MediaProjection p = projection;
      projection = null;
      p.stop();
    }
    if (file != null) {
      try {
        file.close();
      } catch (Exception ignored) {
      }
      file = null;
    }
    if (uri != null) {
      try {
        if (saved) {
          ContentValues done = new ContentValues();
          done.put(MediaStore.Video.Media.IS_PENDING, 0);
          getContentResolver().update(uri, done, null, null);
        } else getContentResolver().delete(uri, null, null);
      } catch (Exception ignored) {
      }
      uri = null;
    }
    stopForeground(STOP_FOREGROUND_REMOVE);
    stopSelf();
  }

  private Notification notification() {
    NotificationManager manager = getSystemService(NotificationManager.class);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
      manager.createNotificationChannel(
          new NotificationChannel(CHANNEL, "코디 시연 녹화", NotificationManager.IMPORTANCE_LOW));
    PendingIntent stop =
        PendingIntent.getService(
            this,
            0,
            new Intent(this, ScreenRecordService.class).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    Notification.Builder builder =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
            ? new Notification.Builder(this, CHANNEL)
            : new Notification.Builder(this);
    return builder
        .setSmallIcon(android.R.drawable.presence_video_online)
        .setContentTitle("코디가 시연 화면을 녹화하고 있어요")
        .setContentText("파일은 이 휴대폰의 Movies/" + FOLDER + " 에만 저장됩니다.")
        .setOngoing(true)
        .addAction(
            new Notification.Action.Builder(null, "녹화 멈춤", stop).build())
        .build();
  }

  @Override
  public void onDestroy() {
    finishRecording();
    super.onDestroy();
  }

  @Override
  public IBinder onBind(Intent intent) {
    return null;
  }
}
