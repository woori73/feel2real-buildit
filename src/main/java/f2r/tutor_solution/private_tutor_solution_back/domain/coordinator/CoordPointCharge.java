package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService.WaitingCharge;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * 코디 도구 「통장 입금 → 포인트 충전」(원장 지시 2026-12-26: 원장이 통장을 보고 입금자 이름과 금액을 알려 준다).
 * 회원이 낸 충전 신청 가운데 이름과 금액이 같은 한 건만 충전한다. 관리자 화면 「입금 확인」과 같은 서비스를 부른다.
 */
@Component
public class CoordPointCharge {

  static final String KIND = "POINT_CHARGE";
  private static final DateTimeFormatter AT = DateTimeFormatter.ofPattern("M월 d일 HH:mm");

  private final PointService points;

  public CoordPointCharge(PointService points) {
    this.points = points;
  }

  /** 이름과 금액이 같은 신청을 찾는다. 여러 건이면 chargeId로 고르게 하고, 없으면 기다리는 신청을 보여 준다. */
  CoordActions.Draft prepare(AuthenticatedPrincipal p, String depositor, long amount, Long chargeId) {
    requireAdmin(p);
    String name = plain(depositor);
    if (name.isEmpty()) throw new IllegalArgumentException("depositor(입금자 이름)를 알려 주세요.");
    List<WaitingCharge> waiting = points.waitingCharges();
    var found = waiting.stream().filter(c -> c.amount() == amount && plain(c.depositor()).equals(name)
        && (chargeId == null || c.id() == chargeId)).toList();
    if (found.isEmpty()) {
      throw new IllegalArgumentException(waiting.isEmpty() ? "입금 확인을 기다리는 충전 신청이 없습니다. 회원이 앱에서 충전 신청을 먼저 해야 합니다."
          : "이름과 금액이 같은 신청이 없습니다. 기다리는 신청: " + lines(waiting));
    }
    if (found.size() > 1) {
      throw new IllegalArgumentException("이름과 금액이 같은 신청이 " + found.size() + "건입니다. 어느 것인지 물어 chargeId로 고르세요: " + lines(found));
    }
    WaitingCharge c = found.getFirst();
    Map<String, Object> plan = new LinkedHashMap<>();
    plan.put("chargeId", c.id());
    plan.put("depositor", c.depositor());
    plan.put("amount", c.amount());
    String title = "포인트 충전 · " + line(c) + " · 확정하면 " + won(c.amount()) + "포인트가 들어갑니다.";
    return new CoordActions.Draft(KIND, plan, title, title);
  }

  Map<String, Object> execute(AuthenticatedPrincipal p, JsonNode plan) {
    requireAdmin(p);
    points.decideCharge(p.userId(), plan.path("chargeId").asLong(), true);
    return Map.of("label", plan.path("depositor").asString("") + " 님께 " + won(plan.path("amount").asInt()) + "포인트를 충전했습니다.");
  }

  private static String lines(List<WaitingCharge> list) {
    return list.stream().limit(10).map(c -> "[chargeId " + c.id() + "] " + line(c)).collect(Collectors.joining(", "));
  }

  private static String line(WaitingCharge c) {
    return c.depositor() + " " + won(c.amount()) + "원 (아이디 " + mask(c.loginId()) + ", " + c.at().format(AT) + " 신청)";
  }

  private static String won(int n) {
    return String.format("%,d", n);
  }

  private static String mask(String id) {
    return id.substring(0, Math.min(3, id.length())) + "***";
  }

  private static String plain(String s) {
    return s == null ? "" : s.replaceAll("\\s+", "");
  }

  private static void requireAdmin(AuthenticatedPrincipal p) {
    if (p == null || !"ADMIN".equals(p.role())) throw new AccessDeniedException("관리자만 쓸 수 있습니다.");
  }
}
