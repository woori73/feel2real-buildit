package kr.co.feel2real.codi;

import android.app.AlertDialog;
import android.content.*;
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

  @PluginMethod
  public void isRobotRequest(PluginCall call) {
    call.resolve(
        new JSObject().put("matched", RobotCommand.parse(call.getString("goal", "")) != null));
  }

  @PluginMethod
  public void start(PluginCall call) {
    getActivity()
        .runOnUiThread(
            () -> {
              String goal = call.getString("goal", "");
              var scenario = PhoneScenario.from(goal);
              if (!trusted() || scenario == null || opening) {
                call.reject("시연 요청과 선택한 앱을 확인해 주세요.");
                return;
              }
              if (PhoneDemoService.connected == null) {
                call.reject("휴대폰 시연 설정에서 코디 접근성을 켜 주세요.");
                return;
              }
              var robot = RobotCommand.parse(goal);
              if (scenario == PhoneScenario.ROBOT && robot != null) {
                opening = true;
                startRun(call, scenario, goal, robot.action, robot);
                return;
              }
              boolean assistant = scenario.assistant();
              if (assistant && !PhoneScenario.assistantsConfigured()) {
                call.reject("외부 비서 앱 설정이 없습니다. 시연 APK 빌드 설정을 확인해 주세요.");
                return;
              }
              opening = true;
              // 비서실장: 위임 카드에 보낼 곳과 지시문 전체를 보여 주고, 승인해야만 시작한다.
              String detail =
                  assistant
                      ? ChiefOfStaff.card(PhoneScenario.ASSIST_A.label, PhoneScenario.ASSIST_B.label)
                      : scenario == PhoneScenario.CHAT
                          ? PhoneScenario.ROOM + "\n" + PhoneScenario.MESSAGE
                          : scenario == PhoneScenario.MAP
                              ? PhoneScenario.CAFE
                              : PhoneScenario.LECTURE;
              new AlertDialog.Builder(getActivity())
                  .setTitle(assistant ? "다른 비서에게 맡기기" : scenario.label + " 시연 시작")
                  .setMessage(
                      detail
                          + "\n\n"
                          + (assistant
                              ? "두 비서 앱에 미리 로그인하고 빈 대화를 열어 두세요. 시연 중 두 앱 화면을 읽습니다."
                              : "가명 계정과 방해 금지 모드를 확인해 주세요. 시연 중 선택한 앱 화면을 읽습니다."))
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
                      assistant ? "승인" : "시작",
                      (d, w) ->
                          startRun(
                              call,
                              scenario,
                              goal,
                              assistant ? ChiefOfStaff.INSTRUCTION : detail,
                              null))
                  .show();
            });
  }

  private void startRun(
      PluginCall call, PhoneScenario scenario, String goal, String detail, RobotCommand robot) {
    worker.execute(
        () -> {
          try {
            String run =
                api.send(
                        new JSONObject()
                            .put("op", "start")
                            .put("goal", goal + "\n사용자가 확인한 시연 대상과 내용: " + detail))
                    .getString("run");
            getActivity()
                .runOnUiThread(
                    () -> {
                      opening = false;
                      if (!trusted() || PhoneDemoService.connected == null) {
                        call.reject("화면을 다시 열어 주세요.");
                        return;
                      }
                      PhoneDemoService.connected.start(api, scenario, run, robot);
                      call.resolve(new JSObject().put("started", true));
                    });
          } catch (Exception error) {
            getActivity()
                .runOnUiThread(
                    () -> {
                      opening = false;
                      call.reject("등록된 원장 기기의 시연 연결을 확인해 주세요.");
                    });
          }
        });
  }
}
