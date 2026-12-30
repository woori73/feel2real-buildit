package f2r.tutor_solution.private_tutor_solution_back.domain.points;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * 포인트 기한(원장 확정 2026-12-27): 충전한 포인트는 1년, 추천·이벤트로 받은 포인트는 한 달. 기한이 가까운 것부터 쓴다.
 *
 * <p>기한은 따로 저장하지 않는다. 장부({@code point_entries})를 처음부터 차례로 읽어 어느 포인트가 얼마 남았는지 센다.
 * 1년이 지난 충전 포인트는 쓸 수 없지만, 충전한 날부터 5년 안에는 90%(5만 원 넘게 충전한 것은 95%)를 돈으로 돌려준다.
 */
final class PointLots {
  /** 이 규칙 전에 받은 포인트는 이날 받은 것으로 센다. 알리지 않은 기한이 먼저 지나가지 않게 한다. */
  static final LocalDate RULE_FROM = LocalDate.of(2026, 12, 28);
  static final int REFUND_YEARS = 5;
  static final int BIG_CHARGE = 50_000;
  private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
  private static final Comparator<Lot> SOONEST = Comparator.comparing((Lot l) -> l.until).thenComparing(l -> l.paid);

  /** 장부 한 줄. {@code at}은 UTC. */
  record Entry(String kind, int amount, String refKey, LocalDateTime at) {}

  /** 같은 날 끝나는 포인트의 합. {@code until} 그날까지 쓸 수 있다. */
  record Period(LocalDate until, boolean paid, int amount) {}

  private static final class Lot {
    final String refKey;
    final boolean paid;
    final int charged;
    final LocalDate from;
    LocalDate until;
    int left;

    Lot(String refKey, boolean paid, int amount, LocalDate from, LocalDate until) {
      this.refKey = refKey;
      this.paid = paid;
      this.charged = amount;
      this.left = amount;
      this.from = from;
      this.until = until;
    }

    boolean live(LocalDate day) {
      return !day.isAfter(until);
    }

    boolean lateRefundable(LocalDate day) {
      return paid && !live(day) && !day.isAfter(from.plusYears(REFUND_YEARS));
    }
  }

  private record Taken(Lot lot, int amount) {}

  private final List<Lot> lots = new ArrayList<>();
  private final Map<String, List<Taken>> uses = new HashMap<>();
  private final LocalDate today;

  /** {@code entries}는 기록한 차례대로. */
  PointLots(List<Entry> entries, LocalDate today) {
    this.today = today;
    entries.forEach(this::apply);
  }

  static LocalDate day(LocalDateTime utc) {
    return utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(SEOUL).toLocalDate();
  }

  private void apply(Entry e) {
    LocalDate day = day(e.at());
    if (e.amount() > 0) {
      if ("USE".equals(e.kind())) giveBack(e, day);
      else add(e, day);
      return;
    }
    int amount = -e.amount();
    switch (e.kind()) {
      case "USE" -> uses.put(e.refKey(), take(amount, l -> l.live(day)));
      case "REWARD" -> {
        // 추천 취소는 그 추천으로 받은 포인트에서 뺀다. 가입 선물이나 다른 추천은 건드리지 않는다
        String invite = e.refKey().replace("INVITE-CANCEL:", "INVITE:");
        int first = total(take(amount, l -> l.refKey.equals(invite) && l.live(day)));
        take(amount - first, l -> !l.paid && l.live(day));
      }
      case "REFUND" -> {
        if (e.refKey().startsWith("REFUND-LATE:")) {
          take(amount, l -> l.lateRefundable(day));
        } else {
          // 카드 취소는 그 결제로 들어온 포인트부터 뺀다
          String charge = e.refKey().replace("CARD-CANCEL:", "CHARGE:");
          int first = total(take(amount, l -> l.refKey.equals(charge)));
          take(amount - first, l -> l.paid && l.live(day));
        }
      }
      default -> take(amount, l -> l.live(day));
    }
  }

  private void add(Entry e, LocalDate day) {
    boolean paid = "CHARGE".equals(e.kind());
    LocalDate start = day.isBefore(RULE_FROM) ? RULE_FROM : day;
    lots.add(new Lot(e.refKey(), paid, e.amount(), day, paid ? start.plusYears(1) : start.plusMonths(1)));
  }

  /** 쓴 것을 되돌린다. 쓰기 전의 포인트로 돌아가고, 그 사이 기한이 지났으면 한 달을 더 준다. */
  private void giveBack(Entry e, LocalDate day) {
    int rest = e.amount();
    for (Taken taken : uses.getOrDefault(e.refKey().replace("-BACK:", ":"), List.of())) {
      int amount = Math.min(rest, taken.amount());
      if (amount == 0) continue;
      taken.lot().left += amount;
      if (taken.lot().until.isBefore(day.plusMonths(1))) taken.lot().until = day.plusMonths(1);
      rest -= amount;
    }
    if (rest > 0) lots.add(new Lot(e.refKey(), false, rest, day, day.plusMonths(1)));
  }

  private List<Taken> take(int amount, Predicate<Lot> from) {
    List<Taken> taken = new ArrayList<>();
    int rest = amount;
    for (Lot lot : lots.stream().filter(l -> l.left > 0).filter(from).sorted(SOONEST).toList()) {
      if (rest == 0) break;
      int part = Math.min(rest, lot.left);
      lot.left -= part;
      rest -= part;
      taken.add(new Taken(lot, part));
    }
    return taken;
  }

  private static int total(List<Taken> taken) {
    return taken.stream().mapToInt(Taken::amount).sum();
  }

  private int left(Predicate<Lot> which) {
    return lots.stream().filter(which).mapToInt(l -> l.left).sum();
  }

  /** 지금 쓸 수 있는 포인트. */
  int balance() {
    return left(l -> l.live(today));
  }

  /** 이 일로 받은 포인트 가운데 아직 쓸 수 있는 만큼. */
  int unused(String refKey) {
    return left(l -> l.refKey.equals(refKey) && l.live(today));
  }

  /** 1년 안의 충전 포인트. 그대로 돈으로 돌려준다. */
  int refundable() {
    return left(l -> l.paid && l.live(today));
  }

  /** 1년이 지났지만 아직 돌려받을 수 있는 충전 포인트. */
  int latePoints() {
    return left(l -> l.lateRefundable(today));
  }

  /** {@link #latePoints}를 돌려줄 때 보내는 돈(원). 1원 아래는 올린다. */
  int lateWon() {
    return lots.stream().filter(l -> l.lateRefundable(today))
        .mapToInt(l -> (int) ((l.left * (l.charged > BIG_CHARGE ? 95L : 90L) + 99) / 100)).sum();
  }

  /** 쓸 수 있는 포인트를 끝나는 날짜별로. 가까운 날부터. */
  List<Period> periods() {
    return grouped(l -> l.live(today));
  }

  /** 쓰지 않고 기한이 지난 포인트. */
  List<Period> ended() {
    return grouped(l -> !l.live(today));
  }

  private List<Period> grouped(Predicate<Lot> which) {
    List<Period> out = new ArrayList<>();
    for (Lot lot : lots.stream().filter(l -> l.left > 0).filter(which).sorted(SOONEST).toList()) {
      Period last = out.isEmpty() ? null : out.getLast();
      if (last != null && last.until().equals(lot.until) && last.paid() == lot.paid) {
        out.set(out.size() - 1, new Period(last.until(), last.paid(), last.amount() + lot.left));
      } else {
        out.add(new Period(lot.until, lot.paid, lot.left));
      }
    }
    return out;
  }
}
