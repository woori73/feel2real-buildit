package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class TuitionTalkPayControllerTest {

  private final TuitionTalkPayService service = mock(TuitionTalkPayService.class);
  private final TuitionTalkPayDemo demo = mock(TuitionTalkPayDemo.class);
  private final TuitionTalkPayController.CallbackRequest body =
      new TuitionTalkPayController.CallbackRequest("order1", 350_000L, "pay1");

  private static void assertNotFound(Runnable call) {
    assertThatThrownBy(call::run).isInstanceOfSatisfying(ResponseStatusException.class,
        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
  }

  @Test
  void givenSwitchOff_whenCallbackArrives_then404WithoutTouchingPayments() {
    // given
    var controller = new TuitionTalkPayController(new TuitionTalkPaySwitch("OFF"), service, demo);
    // when / then
    assertNotFound(() -> controller.callback("fake", body));
    verifyNoInteractions(service);
  }

  @Test
  void givenFakeSwitchButOtherProvider_whenCallbackArrives_then404() {
    // given
    var controller = new TuitionTalkPayController(new TuitionTalkPaySwitch("FAKE"), service, demo);
    // when / then
    assertNotFound(() -> controller.callback("other", body));
    assertNotFound(() -> controller.callback("fake", null));
    verifyNoInteractions(service);
  }

  @Test
  void givenFakeSwitch_whenCallbackArrives_thenMarksPaidAndReturnsOutcome() {
    // given
    when(service.markPaid(eq("FAKE"), eq("order1"), eq(350_000L), eq("pay1"), any()))
        .thenReturn(TuitionTalkPayService.Outcome.PAID);
    var controller = new TuitionTalkPayController(new TuitionTalkPaySwitch("FAKE"), service, demo);
    // when
    var result = controller.callback("FAKE", body);
    // then
    assertThat(result).containsEntry("result", "PAID");
  }

  @Test
  void givenUnknownOrder_whenCallbackArrives_then404() {
    // given
    when(service.markPaid(anyString(), anyString(), any(), any(), any()))
        .thenReturn(TuitionTalkPayService.Outcome.NOT_FOUND);
    var controller = new TuitionTalkPayController(new TuitionTalkPaySwitch("FAKE"), service, demo);
    // when / then
    assertNotFound(() -> controller.callback("fake", body));
  }

  @Test
  void givenDemoPay_whenPosted_thenRedirectsBackToTheBill() {
    // given
    var controller = new TuitionTalkPayController(new TuitionTalkPaySwitch("OFF"), service, demo);
    when(demo.pay(any(), anyLong(), any())).thenReturn(TuitionTalkPayService.Outcome.PAID);
    // when
    String view = controller.demoPay(7L, null);
    // then
    assertThat(view).isEqualTo("redirect:/easy/billing/talkpay-demo/7");
  }
}
