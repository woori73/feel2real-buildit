package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.NaesinAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * 골라 푸는 토플·SAT·토익의 값(원장 확정 2026-12-27): F2R 재원생은 무료, 다른 학원 학생과 개인 회원은 세트마다 한 번 포인트를 쓴다.
 * 한 번 산 세트는 다시 풀기와 결과 보기가 무료다. 짧은 세트는 누구나 무료다. 쓰기를 고쳐 다시 채점받으면 한 번에 {@link #REWRITE}.
 */
@Service
public class OpenExamPoints {
  public static final int REWRITE = 200;

  private final MemberStudents members;
  private final PointService points;
  private final NaesinAccessService access;
  private final Set<Long> freeAcademies;

  public OpenExamPoints(MemberStudents members, PointService points, NaesinAccessService access,
      @Value("${buildit.student-codi.free-academy-ids:1}") Set<Long> freeAcademies) {
    this.members = members;
    this.points = points;
    this.access = access;
    this.freeAcademies = freeAcademies;
  }

  /** 값을 내는 사람. free면 무료, userId가 null이면 아직 회원이 아니라 포인트가 없는 학생(다른 학원이 준 링크로만 쓰는 학생). */
  record Payer(boolean free, Long userId) {}

  /** 화면에 보일 것. rewrite 0 = 무료. points는 남은 포인트(무료이거나 회원이 아니면 null). */
  public record Wallet(int rewrite, Integer points) {}

  static int listPrice(String kind, long questionCount) {
    if ("PRACTICE".equals(kind)) return questionCount >= 100 ? 6000 : 0;
    if (TestPrepService.KIND_SAT.equals(kind)) return questionCount >= 98 ? 6000 : questionCount >= 40 ? 3000 : 0;
    if (TestPrepService.KIND_AP.equals(kind)) return questionCount >= 45 ? 6000 : 0;
    if (TestPrepService.KIND_TOEIC.equals(kind)) return questionCount >= 200 ? 6000 : questionCount >= 100 ? 3000 : 0;
    return 0;
  }

  Payer payer(long businessId, long studentId) {
    if (freeAcademies.contains(businessId)) return new Payer(true, null);
    Long user = members.userOf(studentId);
    if (user == null) return new Payer(false, null);
    return new Payer(members.connected(user).filter(a -> freeAcademies.contains(a.businessId())).isPresent(), user);
  }

  /** 학생 앱 로그인이 아니면 홈페이지 로그인: 일반 회원만 값을 내고 재원생·강사·관리자는 무료. */
  private Payer payer(AuthenticatedPrincipal p) {
    if (StudentAppPrincipals.ROLE.equals(p.role())) return payer(members.businessOf(p), StudentAppPrincipals.studentId(p));
    return new Payer(!"STUDENT".equals(p.role()) || access.hasFullAccess(p), p.userId());
  }

  /** 지금 시작하면 드는 포인트. 무료이거나 이미 산 세트면 0. */
  int price(Payer payer, String examCode, String kind, long questionCount) {
    int price = listPrice(kind, questionCount);
    return price == 0 || payer.free() || payer.userId() != null && points.used(key(payer.userId(), examCode)) ? 0 : price;
  }

  /** 세트를 산다. agreed는 학생이 화면에서 보고 누른 값이다. */
  void buy(Payer payer, String examCode, int price, Integer agreed, String title) {
    if (price == 0) return;
    require(payer, price, agreed);
    points.spend(payer.userId(), price, key(payer.userId(), examCode), "모의고사 · " + title);
  }

  public Wallet wallet(AuthenticatedPrincipal p) {
    Payer payer = payer(p);
    return new Wallet(payer.free() ? 0 : REWRITE, payer.free() || payer.userId() == null ? null : points.balance(payer.userId()));
  }

  /** 다시 채점하기 전에 본다. */
  public void requireRewrite(AuthenticatedPrincipal p, Integer agreed) {
    Payer payer = payer(p);
    if (!payer.free()) require(payer, REWRITE, agreed);
  }

  /** 점수를 준 뒤 한 번 쓴다. 그사이 포인트가 모자라게 됐으면 이미 준 점수는 그냥 준다. */
  public void chargeRewrite(AuthenticatedPrincipal p) {
    Payer payer = payer(p);
    if (!payer.free() && points.balance(payer.userId()) >= REWRITE)
      points.spend(payer.userId(), REWRITE, "REWRITE:" + UUID.randomUUID(), "토플 쓰기 다시 채점");
  }

  private void require(Payer payer, int price, Integer agreed) {
    if (payer.userId() == null)
      throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED, "회원으로 가입하고 학원과 연결하면 포인트로 쓸 수 있어요. 학원 선생님께 말해 주세요.");
    if (agreed == null || agreed != price)
      throw new ResponseStatusException(HttpStatus.CONFLICT, String.format("%,d포인트가 드는 일이에요. 화면을 새로 열고 값을 확인해 주세요.", price));
    int left = points.balance(payer.userId());
    if (left < price)
      throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED, String.format("포인트가 모자라요. %,d포인트가 필요한데 %,d포인트가 있어요.", price, left));
  }

  private static String key(long userId, String examCode) {
    return "EXAM:" + userId + ":" + examCode;
  }
}
