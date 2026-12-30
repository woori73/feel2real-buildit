package f2r.tutor_solution.private_tutor_solution_back.domain.points;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class PointLotsTest {
  static final LocalDate JAN_10 = LocalDate.of(2027, 1, 10);

  static PointLots.Entry entry(String kind, int amount, String key, LocalDate day) {
    return new PointLots.Entry(kind, amount, key, day.atTime(3, 0));
  }

  static PointLots on(LocalDate today, PointLots.Entry... entries) {
    return new PointLots(List.of(entries), today);
  }

  @Test
  void 받은_포인트는_한_달_충전한_포인트는_1년_그날까지_쓴다() {
    // given
    var entries = new PointLots.Entry[] {entry("REWARD", 1_500, "INVITE:1", JAN_10), entry("CHARGE", 10_000, "CHARGE:1", JAN_10)};
    // when / then
    assertThat(on(LocalDate.of(2027, 2, 10), entries).balance()).isEqualTo(11_500);
    assertThat(on(LocalDate.of(2027, 2, 11), entries).balance()).isEqualTo(10_000);
    assertThat(on(LocalDate.of(2028, 1, 10), entries).balance()).isEqualTo(10_000);
    assertThat(on(LocalDate.of(2028, 1, 11), entries).balance()).isZero();
  }

  @Test
  void 기한이_가까운_포인트부터_쓴다() {
    // given: 먼저 충전하고 나중에 추천 포인트를 받았다
    var lots = on(JAN_10.plusDays(2), entry("CHARGE", 10_000, "CHARGE:1", JAN_10), entry("REWARD", 1_500, "INVITE:1", JAN_10.plusDays(1)),
        entry("USE", -2_000, "USE:1:1", JAN_10.plusDays(2)));
    // when / then
    assertThat(lots.refundable()).isEqualTo(9_500);
    assertThat(lots.periods()).containsExactly(new PointLots.Period(LocalDate.of(2028, 1, 10), true, 9_500));
  }

  @Test
  void 추천_취소는_그_추천으로_받은_포인트에서만_뺀다() {
    // given: 가입 선물, 하루 뒤 추천 둘
    var joined = entry("REWARD", 1_500, "SIGNUP:1", JAN_10);
    var first = entry("REWARD", 1_500, "INVITE:2", JAN_10.plusDays(1));
    var second = entry("REWARD", 1_500, "INVITE:3", JAN_10.plusDays(2));
    // when: 두 번째 추천을 취소한다
    var lots = on(JAN_10.plusDays(3), joined, first, second, entry("REWARD", -1_500, "INVITE-CANCEL:3", JAN_10.plusDays(3)));
    // then: 가입 선물과 첫 추천이 저마다의 기한으로 남는다
    assertThat(lots.unused("INVITE:3")).isZero();
    assertThat(lots.periods()).containsExactly(new PointLots.Period(LocalDate.of(2027, 2, 10), false, 1_500),
        new PointLots.Period(LocalDate.of(2027, 2, 11), false, 1_500));
  }

  @Test
  void 기한이_지난_뒤에_쓴_것은_남은_포인트에서만_빠진다() {
    // given: 추천 포인트가 끝난 다음 충전 포인트를 썼다
    var lots = on(LocalDate.of(2027, 3, 1), entry("REWARD", 1_500, "INVITE:1", JAN_10), entry("CHARGE", 5_000, "CHARGE:1", JAN_10),
        entry("USE", -1_000, "CODI:1", LocalDate.of(2027, 2, 20)));
    // when / then
    assertThat(lots.balance()).isEqualTo(4_000);
    assertThat(lots.ended()).containsExactly(new PointLots.Period(LocalDate.of(2027, 2, 10), false, 1_500));
  }

  @Test
  void 일년이_지난_충전은_90퍼센트_5만원이_넘으면_95퍼센트를_5년_안에_돌려준다() {
    // given
    var small = entry("CHARGE", 50_000, "CHARGE:1", JAN_10);
    var big = entry("CHARGE", 60_000, "CHARGE:2", JAN_10);
    LocalDate late = LocalDate.of(2028, 1, 11);
    // when / then
    assertThat(on(late.minusDays(1), small, big).lateWon()).isZero();
    assertThat(on(late, small, big).lateWon()).isEqualTo(45_000 + 57_000);
    assertThat(on(late, small, big).refundable()).isZero();
    assertThat(on(LocalDate.of(2032, 1, 10), small).lateWon()).isEqualTo(45_000);
    assertThat(on(LocalDate.of(2032, 1, 11), small).lateWon()).isZero();
    // 돌려주면 없어지고, 추천으로 받은 것은 돌려주지 않는다
    assertThat(on(late, small, entry("REFUND", -50_000, "REFUND-LATE:a", late)).latePoints()).isZero();
    assertThat(on(late, entry("REWARD", 1_500, "INVITE:1", JAN_10)).lateWon()).isZero();
    // 1원 아래는 올린다
    assertThat(on(late, entry("CHARGE", 1_000, "CHARGE:3", JAN_10), entry("USE", -995, "USE:1:2", JAN_10)).lateWon()).isEqualTo(5);
  }

  @Test
  void 의뢰를_되돌리면_쓰기_전_포인트로_돌아가고_지난_기한은_한_달_늘어난다() {
    // given: 추천 1,500과 충전 4,500으로 의뢰했다
    var reward = entry("REWARD", 1_500, "INVITE:1", JAN_10);
    var charge = entry("CHARGE", 10_000, "CHARGE:1", JAN_10);
    var order = entry("USE", -6_000, "ORDER:7", JAN_10);
    LocalDate back = LocalDate.of(2027, 3, 1);
    // when
    var lots = on(back, reward, charge, order, entry("USE", 6_000, "ORDER-BACK:7", back));
    // then
    assertThat(lots.balance()).isEqualTo(11_500);
    assertThat(lots.refundable()).isEqualTo(10_000);
    assertThat(lots.periods().getFirst()).isEqualTo(new PointLots.Period(LocalDate.of(2027, 4, 1), false, 1_500));
  }

  @Test
  void 카드_취소는_그_결제로_들어온_포인트부터_뺀다() {
    // given: 앞선 충전과 카드 충전
    LocalDate second = JAN_10.plusMonths(3);
    var lots = on(second, entry("CHARGE", 3_000, "CHARGE:1", JAN_10), entry("CHARGE", 5_000, "CHARGE:2", second),
        entry("REFUND", -5_000, "CARD-CANCEL:2", second));
    // when / then
    assertThat(lots.periods()).containsExactly(new PointLots.Period(LocalDate.of(2028, 1, 10), true, 3_000));
  }

  @Test
  void 규칙_전에_받은_포인트는_시행일부터_세고_한국_날짜로_가른다() {
    // given: UTC로는 12월 25일, 한국으로는 26일 새벽
    var old = new PointLots.Entry("REWARD", 1_500, "INVITE:1", LocalDateTime.of(2026, 12, 25, 16, 0));
    // when / then
    assertThat(PointLots.day(old.at())).isEqualTo(LocalDate.of(2026, 12, 26));
    assertThat(on(LocalDate.of(2027, 1, 28), old).balance()).isEqualTo(1_500);
    assertThat(on(LocalDate.of(2027, 1, 29), old).balance()).isZero();
  }
}
