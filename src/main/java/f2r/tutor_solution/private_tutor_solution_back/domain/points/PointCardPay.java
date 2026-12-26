package f2r.tutor_solution.private_tutor_solution_back.domain.points;

/**
 * 포인트를 카드로 충전하는 자리. 공개 저장소에는 구현이 없다 — 비공개 결제 모듈이 함께 빌드되고 결제가 켜지면
 * 「카드로 충전」이 저절로 보이고, 없거나 꺼져 있으면 보이지 않는다. 승인되면 모듈이 {@link PointService#cardPaid}를 불러
 * 사람 손 없이 바로 충전된다.
 */
public interface PointCardPay {

  /** 지금 카드 결제를 받을 수 있는지. */
  boolean ready();

  /** 이 충전의 결제를 시작할 화면 주소. */
  String startPath(long chargeId);

  /** 승인된 결제를 취소하고 돈을 돌려준다. 취소되면 모듈이 {@link PointService#cardRefunded}를 부른다. */
  boolean cancel(long chargeId);
}
