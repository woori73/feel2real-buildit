package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.controller.AdmissionsRateLimiter;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionBillLinkService.PublicBill;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ExtendedModelMap;

/** 청구 안내 화면의 카드 결제 버튼: 결제 모듈(CardPayLinkProvider 구현)이 있을 때만 주소가 생긴다. */
class TuitionPayPageCardLinkTest {

  private static final PublicBill BILL = new PublicBill("시험학원", "가*다", "2026-11", 300_000,
      300_000, false, "시험은행", "****5678", "시험학원", "4821", LocalDate.of(2026, 11, 19), false);

  private final TuitionBillLinkService linkService = mock(TuitionBillLinkService.class);
  private final AdmissionsRateLimiter ip = mock(AdmissionsRateLimiter.class);

  private TuitionPayPageController controller(CardPayLinkProvider provider) {
    DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
    if (provider != null) {
      beans.registerSingleton("cardPayLinkProvider", provider);
    }
    ObjectProvider<CardPayLinkProvider> links = beans.getBeanProvider(CardPayLinkProvider.class);
    when(ip.resolveClientIp(any())).thenReturn("127.0.0.1");
    when(linkService.publicView(eq("tok"), any())).thenReturn(Optional.of(BILL));
    return new TuitionPayPageController(new TuitionBillingSwitch(true, false), linkService,
        mock(TuitionPgOrderService.class), new TuitionPayRateLimiter(), ip, "", links);
  }

  @Test
  void givenNoPaymentModule_whenBillPage_thenNoCardPayUrl() {
    // given
    TuitionPayPageController controller = controller(null);
    ExtendedModelMap model = new ExtendedModelMap();
    // when
    String view = controller.bill("tok", model, new MockHttpServletRequest(),
        new MockHttpServletResponse());
    // then
    assertThat(view).isEqualTo("pay/bill");
    assertThat(model.containsAttribute("cardPayUrl")).isFalse();
  }

  @Test
  void givenPaymentModuleOffersLink_whenBillPage_thenCardPayUrlShown() {
    // given
    TuitionPayPageController controller = controller(token -> Optional.of("/pay/" + token + "/card"));
    ExtendedModelMap model = new ExtendedModelMap();
    // when
    controller.bill("tok", model, new MockHttpServletRequest(), new MockHttpServletResponse());
    // then
    assertThat(model.get("cardPayUrl")).isEqualTo("/pay/tok/card");
  }

  @Test
  void givenPaymentModuleSwitchedOff_whenBillPage_thenNoCardPayUrl() {
    // given
    TuitionPayPageController controller = controller(token -> Optional.empty());
    ExtendedModelMap model = new ExtendedModelMap();
    // when
    controller.bill("tok", model, new MockHttpServletRequest(), new MockHttpServletResponse());
    // then
    assertThat(model.containsAttribute("cardPayUrl")).isFalse();
  }
}
