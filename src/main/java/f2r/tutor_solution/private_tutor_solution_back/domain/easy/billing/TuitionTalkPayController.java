package f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import jakarta.servlet.http.HttpServletResponse;
import java.time.LocalDateTime;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;

/** 카톡 결제 청구: 연결 회사 결제 알림(콜백)과 시연 학원 원장 전용 시험 화면. */
@Controller
@RequiredArgsConstructor
public class TuitionTalkPayController {

  public record CallbackRequest(String orderId, Long amount, String externalId) {}

  private final TuitionTalkPaySwitch talkPaySwitch;
  private final TuitionTalkPayService talkPay;
  private final TuitionTalkPayDemo demo;

  /**
   * 결제 알림. 1단계는 FAKE만 있고, 스위치가 FAKE일 때만 열린다(그 밖에는 404).
   * 실제 연결(2단계)은 그 회사 서명 검증을 붙인 뒤에 연다.
   */
  @PostMapping("/api/pay/talkpay/{provider}/callback")
  @ResponseBody
  public Map<String, String> callback(@PathVariable String provider, @RequestBody(required = false) CallbackRequest body) {
    if (!talkPaySwitch.isFake() || !FakeTuitionTalkPaySender.CODE.equalsIgnoreCase(provider) || body == null) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    var outcome = talkPay.markPaid(FakeTuitionTalkPaySender.CODE, body.orderId(), body.amount(), body.externalId(),
        LocalDateTime.now());
    if (outcome == TuitionTalkPayService.Outcome.NOT_FOUND) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    return Map.of("result", outcome.name());
  }

  @GetMapping("/easy/billing/talkpay-demo/{id}")
  public String demoPage(@PathVariable long id, @AuthenticationPrincipal AuthenticatedPrincipal principal,
      Model model, HttpServletResponse response) {
    response.setHeader("Cache-Control", "private, no-store");
    response.setHeader("Referrer-Policy", "no-referrer");
    model.addAttribute("bill", demo.view(principal, id));
    return "easy/talkpay_demo";
  }

  @PostMapping("/easy/billing/talkpay-demo/{id}/pay")
  public String demoPay(@PathVariable long id, @AuthenticationPrincipal AuthenticatedPrincipal principal) {
    demo.pay(principal, id, LocalDateTime.now());
    return "redirect:/easy/billing/talkpay-demo/" + id;
  }
}
