package kr.co.feel2real.codi;

import android.content.Context;
import android.util.AttributeSet;
import com.getcapacitor.CapacitorWebView;

/**
 * 코디 웹뷰. 통화 중에는 다른 앱으로 가도 페이지에 「보임」으로 알린다. 그래야 페이지가 visibilitychange로 대화를 멈추지 않고,
 * 숨은 페이지의 타이머·소리 제한도 걸리지 않는다. 통화가 끝나면 실제 상태를 다시 알린다.
 * (Capacitor 기본 레이아웃 capacitor_bridge_layout_main 을 앱 레이아웃이 같은 이름으로 덮어 이 클래스를 쓴다.)
 */
public class CodiWebView extends CapacitorWebView {

  public CodiWebView(Context context, AttributeSet attrs) {
    super(context, attrs);
  }

  @Override
  protected void onWindowVisibilityChanged(int visibility) {
    super.onWindowVisibilityChanged(CodiCall.reportedVisibility(CodiCallService.isActive(), visibility));
  }

  /** 통화가 끝난 뒤: 창의 실제 보임 상태를 페이지에 알린다(다른 앱 위라면 이제 숨김). */
  void reportActualVisibility() {
    super.onWindowVisibilityChanged(getWindowVisibility());
  }
}
