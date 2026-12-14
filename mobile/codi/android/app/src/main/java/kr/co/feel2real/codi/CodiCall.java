package kr.co.feel2real.codi;

import android.content.pm.ServiceInfo;
import android.view.View;

/**
 * 코디 통화(전화 버튼 음성 대화)를 다른 앱으로 넘어가도 이어 가기 위한 규칙. 안드로이드 객체 없이 단위 시험한다.
 *
 * <p>마이크는 사용자가 전화를 켠 동안에만 쓰고, 그동안 「코디 통화 중」 알림이 떠 있다. 화면은 사용자가 떠 있는 코디의
 * 「화면 보여주기」를 누를 때마다 한 장만 가져간다(계속 찍지 않는다).
 */
final class CodiCall {
  static final String CHANNEL = "codi_call";
  static final String CHANNEL_NAME = "코디 통화";
  static final String TITLE = "코디 통화 중";
  static final String TEXT = "다른 앱을 써도 코디가 계속 듣고 답해요.";
  static final String HANG_UP = "끝내기";
  /** 지금까지 한 말을 받아쓰고 코디에게 보낸다(코디 화면의 ↑ 와 같다). */
  static final String SEND_TURN = "말 보내기";
  static final String SHOW_SCREEN = "화면 보여주기";
  static final String OPEN = "코디 열기";
  static final String SCREEN_SENT = "화면 1장을 코디에게 보냈어요";
  static final String SCREEN_FAILED = "화면을 가져오지 못했어요. 다시 눌러 주세요.";
  static final String SCREEN_DECLINED = "화면 보여주기를 취소했어요.";
  /** 보낼 화면 사진의 긴 변 최대 픽셀(채팅 사진 한 장 크기). */
  static final int MAX_EDGE = 1600;

  private CodiCall() {}

  /**
   * 포그라운드 서비스 종류. 소리 내기(mediaPlayback)는 늘, 마이크는 녹음 권한이 있을 때(Android 11+), 화면 공유는 사용자가 동의한
   * 뒤에만 넣는다. Android 10 미만은 종류를 쓰지 않는다(0).
   */
  static int serviceTypes(int sdk, boolean micGranted, boolean projecting) {
    if (sdk < 29) return 0;
    int types = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK;
    if (micGranted && sdk >= 30) types |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
    if (projecting) types |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
    return types;
  }

  /**
   * 마이크·소리 종류로 포그라운드를 띄우지 못했을 때 마지막으로 쓸 종류. startForegroundService 로 시작한 서비스가 startForeground 없이
   * 멈추면 시스템이 앱을 강제 종료한다(「계속 중단됨」). Android 14+ 의 shortService 는 권한 조건이 없어 잠깐 띄웠다 바로 내릴 수 있다.
   * 그보다 낮은 버전은 없음(-1).
   */
  static int lastResortType(int sdk) {
    return sdk >= 34 ? ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE : -1;
  }

  /**
   * 웹뷰가 페이지에 알릴 창 보임 상태. 통화 중에는 다른 앱으로 가도 「보임」으로 알려 페이지가 멈추거나(visibilitychange) 소리·타이머가
   * 느려지지 않게 한다. 통화가 아니면 실제 상태 그대로.
   */
  static int reportedVisibility(boolean calling, int actual) {
    return calling ? View.VISIBLE : actual;
  }

  /** 떠 있는 코디는 통화 중이고, 코디 앱이 화면에 없고, 다른 앱 위에 표시 권한이 있을 때만 보인다. */
  static boolean bubbleShown(boolean calling, boolean appVisible, boolean overlayAllowed) {
    return calling && !appVisible && overlayAllowed;
  }

  /** 접힌 떠 있는 코디(얼굴 하나)의 크기(dp). 다른 앱을 조작하는 동안 화면 내용을 가리지 않게 작게 둔다(2026-12-13 폴드6). */
  static final int FACE_DP = 44;
  /** 떠 있는 코디가 처음 놓이는 높이(화면 높이 대비 %). 위쪽 검색·메뉴 단추와 아래쪽 입력칸을 피해 오른쪽 가장자리 가운데 아래. */
  static final int EDGE_Y_PERCENT = 55;

  /** 얼굴을 뗐을 때 할 일. */
  enum FaceTap { NONE, SEND, TOGGLE }

  /** 이만큼 누르고 있으면 「길게 누름」: 카드(코디 열기·화면 보여주기·끝내기)를 펼치거나 접는다. */
  static final long LONG_PRESS_MS = 500L;
  static final String SENT_TURN = "말을 코디에게 보냈어요";

  /**
   * 원장 요청(2026-12-15): 접힌 얼굴을 한 번 누르면 지금까지 한 말을 보내 코디가 답하게 한다(코디 화면의 ↑ 와 같다). 길게 누르면 카드를
   * 펼치고, 펼친 카드는 얼굴을 다시 누르면 접는다. 끌어서 옮겼으면 아무것도 하지 않는다.
   */
  static FaceTap faceTap(boolean expanded, boolean moved, long heldMs) {
    if (moved) return FaceTap.NONE;
    if (expanded || heldMs >= LONG_PRESS_MS) return FaceTap.TOGGLE;
    return FaceTap.SEND;
  }

  /** 접힌 얼굴의 처음 세로 위치(px): 화면 높이의 EDGE_Y_PERCENT 지점, 얼굴이 화면 밖으로 나가지 않게. */
  static int edgeY(int screenHeight, int faceSize) {
    int y = screenHeight * EDGE_Y_PERCENT / 100;
    return Math.max(0, Math.min(y, screenHeight - faceSize));
  }

  /** 긴 변이 maxEdge를 넘으면 비율을 지켜 줄인 {너비, 높이}. 넘지 않으면 그대로. */
  static int[] scaled(int width, int height, int maxEdge) {
    int edge = Math.max(width, height);
    if (edge <= maxEdge || edge <= 0) return new int[] {width, height};
    double ratio = (double) maxEdge / edge;
    return new int[] {Math.max(1, (int) Math.round(width * ratio)), Math.max(1, (int) Math.round(height * ratio))};
  }
}
