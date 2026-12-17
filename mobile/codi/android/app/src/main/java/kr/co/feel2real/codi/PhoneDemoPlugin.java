package kr.co.feel2real.codi;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.media.projection.MediaProjectionManager;
import androidx.activity.result.ActivityResult;
import com.getcapacitor.annotation.ActivityCallback;
import android.net.Uri;
import android.provider.Settings;
import com.getcapacitor.*;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.util.concurrent.*;
import org.json.JSONObject;

@CapacitorPlugin(name = "PhoneDemo")
public class PhoneDemoPlugin extends Plugin {
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private static PhoneDemoPlugin instance;
  private PhoneDeviceClient api;
  private String origin;
  private boolean opening;
  // 녹화 동의창이 떠 있는 동안 승인한 시연을 기억해 둔다.
  private PhoneTask pendingTask;
  private DemoRecording pendingRecording;

  @Override
  public void load() {
    instance = this;
    origin = CodiWidgetLines.origin(getBridge().getConfig().getAllowNavigation());
    api = new PhoneDeviceClient(origin);
  }

  @Override
  protected void handleOnDestroy() {
    if (instance == this) instance = null;
    worker.shutdown();
    super.handleOnDestroy();
  }

  static void publish(String text) {
    PhoneDemoPlugin p = instance;
    if (p != null) p.notifyListeners("completed", new JSObject().put("message", text), true);
  }

  private boolean trusted() {
    String location = getBridge().getWebView().getUrl();
    if (location == null) return false;
    Uri uri = Uri.parse(location);
    return origin.equals(uri.getScheme() + "://" + uri.getAuthority())
        && "/codi".equals(uri.getPath());
  }

  @PluginMethod
  public void ready(PluginCall call) {
    getActivity()
        .runOnUiThread(
            () -> {
              if (!trusted() || PhoneDemoService.connected == null) {
                call.resolve(new JSObject().put("enabled", false));
                return;
              }
              worker.execute(
                  () -> {
                    try {
                      api.send(new JSONObject().put("op", "probe"));
                      call.resolve(new JSObject().put("enabled", true));
                    } catch (Exception unavailable) {
                      call.resolve(new JSObject().put("enabled", false));
                    }
                  });
            });
  }

  @PluginMethod
  public void configure(PluginCall call) {
    getActivity()
        .runOnUiThread(
            () -> {
              if (!trusted()) {
                call.reject("코디 앱에서 열어 주세요.");
                return;
              }
              new AlertDialog.Builder(getActivity())
                  .setTitle("휴대폰 시연 설정")
                  .setMessage(
                      "시연 중 선택한 앱의 버튼과 글을 세븐에 전송합니다. 카톡 보내기는 보낼 방과 문장을 보고 한 번 승인하면 코디가 누릅니다. 멈춤을 누르면 화면 읽기와 조작이 끝납니다. 접근성"
                          + " 설정에서 언제든 끌 수 있습니다.")
                  .setNegativeButton("닫기", (d, w) -> call.resolve())
                  .setNeutralButton(
                      "기기 등록용 공개키",
                      (d, w) -> {
                        try {
                          var clipboard =
                              (ClipboardManager)
                                  getContext().getSystemService(Context.CLIPBOARD_SERVICE);
                          clipboard.setPrimaryClip(
                              ClipData.newPlainText("코디 시연 기기 공개키", PhoneDeviceClient.publicKey()));
                          call.resolve(
                              new JSObject()
                                  .put(
                                      "message",
                                      "등록용 공개키를 복사했습니다. 확인 번호 "
                                          + PhoneDeviceClient.fingerprint()));
                        } catch (Exception error) {
                          call.reject("기기 키를 준비하지 못했습니다.");
                        }
                      })
                  .setPositiveButton(
                      "접근성 설정",
                      (d, w) ->
                          worker.execute(
                              () -> {
                                try {
                                  api.send(new JSONObject().put("op", "probe"));
                                  getActivity()
                                      .runOnUiThread(
                                          () -> {
                                            getActivity()
                                                .startActivity(
                                                    new Intent(
                                                        Settings.ACTION_ACCESSIBILITY_SETTINGS));
                                            call.resolve();
                                          });
                                } catch (Exception error) {
                                  call.reject("서버에서 이 기기의 시연 권한을 확인해 주세요.");
                                }
                              }))
                  .show();
            });
  }

  /** 「비서 알림 받기」: 알림 접근 설정을 연다. 원장이 코디 비서 알림을 켜면 비서 앱 알림이 내 비서방으로 간다. */
  @PluginMethod
  public void noticeAccess(PluginCall call) {
    getActivity()
        .runOnUiThread(
            () -> {
              if (!trusted()) {
                call.reject("코디 앱에서 열어 주세요.");
                return;
              }
              getActivity()
                  .startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
              call.resolve(
                  new JSObject()
                      .put("message", "「코디 비서 알림」을 켜 주세요. 비서 앱 알림을 내 비서방으로 모아 둡니다."));
            });
  }

  /** 「카톡 화면 진단」: 카톡을 열고 [진단] 버튼만 띄운다. 결과는 휴대폰 화면에만 보이고 이 앱·서버로 돌아오지 않는다. */
  @PluginMethod
  public void diagnose(PluginCall call) {
    getActivity()
        .runOnUiThread(
            () -> {
              if (!trusted()) {
                call.reject("코디 앱에서 열어 주세요.");
                return;
              }
              PhoneDemoService service = PhoneDemoService.connected;
              if (service == null) {
                call.reject("휴대폰 시연 설정에서 코디 접근성을 켜 주세요.");
                return;
              }
              service.startDiagnosis();
              call.resolve(
                  new JSObject().put("message", "카톡 방을 연 다음 화면 아래 [진단]을 누르세요. 결과는 휴대폰 화면에만 보입니다."));
            });
  }

  /**
   * 서버 모델의 phone_action 카드가 넘긴 구조화된 값으로만 실행한다(낱말로 앱을 고르지 않음). 되돌릴 수 없는 동작만 승인을 받는다: 카톡
   * 보내기는 보내기 직전 화면에서(SendApproval), 외부 비서 위임은 여기 위임 카드에서. 지도·유튜브·로봇은 바로 연다.
   */
  @PluginMethod
  public void run(PluginCall call) {
    getActivity()
        .runOnUiThread(
            () -> {
              var task =
                  PhoneTask.of(
                      call.getString("app", ""),
                      call.getString("action", ""),
                      call.getString("target", ""),
                      call.getString("message", ""));
              if (!trusted() || task == null || opening) {
                call.reject("휴대폰에서 할 일을 확인하지 못했어요. 다시 말씀해 주세요.");
                return;
              }
              if (PhoneDemoService.connected == null) {
                call.reject("휴대폰 시연 설정에서 코디 접근성을 켜 주세요.");
                return;
              }
              if (task.scenario.assistant() && !PhoneScenario.assistantsConfigured()) {
                call.reject("외부 비서 앱 설정이 없습니다. 시연 APK 빌드 설정을 확인해 주세요.");
                return;
              }
              opening = true;
              DemoRecording recording =
                  ScreenRecordService.supported()
                      ? new DemoRecording(Boolean.TRUE.equals(call.getBoolean("record", false)))
                      : null;
              String recordLine = recording == null ? "" : recording.cardLine();
              if (!task.scenario.assistant()) {
                if (recording != null && recording.approve()) {
                  requestRecording(call, task, recording);
                  return;
                }
                startRun(call, task, null);
                return;
              }
              // 위임 카드: 보낼 곳과 지시문 전체(「[코디 위임]」 포함)를 보이고 승인해야만 보낸다.
              var names = new StringBuilder();
              for (PhoneScenario app : task.assistants)
                names.append(names.length() == 0 ? "" : ", ").append(app.label);
              String detail =
                  ChiefOfStaff.card(names.toString(), task.message)
                      + (recordLine.isEmpty() ? "" : "\n" + recordLine);
              new AlertDialog.Builder(getActivity())
                  .setTitle("다른 비서에게 맡기기")
                  .setMessage(detail + "\n\n비서 앱에 미리 로그인하고 빈 대화를 열어 두세요. 진행 중 비서 앱 화면을 읽습니다.")
                  .setOnCancelListener(
                      d -> {
                        opening = false;
                        call.resolve();
                      })
                  .setNegativeButton(
                      "취소",
                      (d, w) -> {
                        opening = false;
                        call.resolve();
                      })
                  .setPositiveButton(
                      "승인",
                      (d, w) -> {
                        if (recording != null && recording.approve()) {
                          requestRecording(call, task, recording);
                          return;
                        }
                        startRun(call, task, null);
                      })
                  .show();
            });
  }

  /** 승인(또는 바로 여는 동작) 뒤에만 부른다. 시스템 동의창에서 원장이 직접 「시작」을 눌러야 녹화한다. */
  private void requestRecording(PluginCall call, PhoneTask task, DemoRecording recording) {
    if (!recording.mayRequestConsent()) {
      startRun(call, task, null);
      return;
    }
    pendingTask = task;
    pendingRecording = recording;
    // 녹화 중 알림을 보이려면 Android 13부터 알림 허용이 필요하다(거절해도 녹화는 되고, 상태 표시줄 녹화 표시는 남는다).
    if (android.os.Build.VERSION.SDK_INT >= 33
        && getContext().checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
            != android.content.pm.PackageManager.PERMISSION_GRANTED)
      getActivity().requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 4173);
    MediaProjectionManager manager = getContext().getSystemService(MediaProjectionManager.class);
    startActivityForResult(call, manager.createScreenCaptureIntent(), "onRecordingConsent");
  }

  @ActivityCallback
  private void onRecordingConsent(PluginCall call, ActivityResult result) {
    PhoneTask task = pendingTask;
    DemoRecording recording = pendingRecording;
    pendingTask = null;
    pendingRecording = null;
    if (call == null || task == null || recording == null) {
      opening = false;
      return;
    }
    boolean granted = result.getResultCode() == Activity.RESULT_OK && result.getData() != null;
    recording.consent(granted);
    if (!granted) {
      askWithoutRecording(call, task, recording, "녹화를 시작하지 않았어요.");
      return;
    }
    ScreenRecordService.begin(
        getContext(),
        result.getResultCode(),
        result.getData(),
        () -> startRun(call, task, recording),
        why -> {
          recording.end(DemoRecording.End.FAILURE);
          askWithoutRecording(call, task, null, why);
        });
  }

  /** 동의 거절·녹화 시작 실패 때 녹화 없이 진행할지 한 번만 묻는다. */
  private void askWithoutRecording(
      PluginCall call, PhoneTask task, DemoRecording recording, String why) {
    new AlertDialog.Builder(getActivity())
        .setTitle("화면 녹화")
        .setMessage(why + "\n녹화 없이 진행할까요?")
        .setOnCancelListener(
            d -> {
              opening = false;
              call.resolve();
            })
        .setNegativeButton(
            "취소",
            (d, w) -> {
              opening = false;
              call.resolve();
            })
        .setPositiveButton(
            "녹화 없이 진행",
            (d, w) -> {
              if (recording != null) recording.proceedWithout();
              startRun(call, task, null);
            })
        .show();
  }

  /** 시작되지 못한 경로에서도 녹화를 멈춘다. */
  private static void stopRecording(DemoRecording recording) {
    if (recording != null && recording.end(DemoRecording.End.FAILURE)) ScreenRecordService.end(0);
  }

  private void startRun(PluginCall call, PhoneTask task, DemoRecording recording) {
    worker.execute(
        () -> {
          try {
            String run =
                api.send(
                        new JSONObject()
                            .put("op", "start")
                            .put("goal", "원장이 코디에게 맡긴 휴대폰 작업\n" + task.describe()))
                    .getString("run");
            getActivity()
                .runOnUiThread(
                    () -> {
                      opening = false;
                      if (!trusted() || PhoneDemoService.connected == null) {
                        stopRecording(recording);
                        call.reject("화면을 다시 열어 주세요.");
                        return;
                      }
                      PhoneDemoService.connected.start(api, task, run, recording);
                      call.resolve(new JSObject().put("started", true));
                    });
          } catch (Exception error) {
            getActivity()
                .runOnUiThread(
                    () -> {
                      opening = false;
                      stopRecording(recording);
                      call.reject("등록된 원장 기기의 시연 연결을 확인해 주세요.");
                    });
          }
        });
  }
}
