package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyAccount;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyAccountDirection;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyFixedExpense;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTransaction;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTxnDirection;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyAccountRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyFixedExpenseRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyTransactionRepository;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 고정 지출(정기 예정 거래) — 원장 지시 2026-12-10.
 *
 * <ul>
 *   <li>등록·수정·삭제(물리 삭제, 이미 짝지어진 거래·분개는 남김).</li>
 *   <li>예정 표시: 그 달에 실제 거래가 아직 없으면 「예정 · 25일 월세 N원」. 예정은 손익에 넣지 않는다.</li>
 *   <li>짝짓기: 지출 거래가 금액·날짜(예정일 ±3일)·적요 단서(또는 같은 계정)로 맞으면 그 고정 지출과 연결한다.
 *       같은 달에 이미 같은 고정 지출 거래가 있으면 중복으로 보고 「확인할 거래」로 올린다.</li>
 * </ul>
 * 같은 입력이면 같은 결과(기준축), 같은 돈은 하나로(중첩·재연결).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EasyFixedExpenseService {

  /** 은행 이체가 예정일 앞뒤로 며칠까지 같은 고정 지출로 보는지. */
  static final int WINDOW_DAYS = 3;
  /** 먼저 알리기 후보: 예정일 며칠 전부터. */
  static final int HEADS_UP_DAYS = 3;
  private static final long MAX_AMOUNT = 10_000_000_000L;

  private final EasyFixedExpenseRepository repository;
  private final EasyTransactionRepository txns;
  private final EasyAccountRepository accounts;
  private final EasyBusinessScopeGuard scopeGuard;

  public record Request(Long businessId, String name, Long accountId, Long amount, Integer dayOfMonth,
      String matchHint, String startMonth) {}

  public record View(Long fixedExpenseId, Long businessId, String name, Long accountId, String accountName,
      long amount, int dayOfMonth, String matchHint, String startMonth) {
    static View from(EasyFixedExpense fe) {
      return new View(fe.getFixedExpenseId(), fe.getBusinessId(), fe.getName(), fe.getAccount().getAccountId(),
          fe.getAccount().getName(), fe.getAmount(), fe.getDayOfMonth(), fe.getMatchHint(), fe.getStartMonth());
    }
  }

  public enum Pairing { NONE, MATCHED, DUPLICATE, AMOUNT_MISMATCH }

  public record PairResult(Pairing pairing, EasyFixedExpense fixedExpense) {
    static final PairResult NONE = new PairResult(Pairing.NONE, null);
  }

  /** 예정 한 줄. kind=FIXED(고정 지출, 아직 거래 없음) 또는 SCHEDULED(미래 날짜로 저장된 거래). */
  public record Item(String kind, Long fixedExpenseId, Long txnId, LocalDate date, String name, long amount,
      String label) {}

  public record Upcoming(List<Item> items, long total) {}

  /** 날짜가 지났는데 거래가 없는 고정 지출 — 확인 질문. */
  public record Check(Long fixedExpenseId, String name, LocalDate dueDate, long amount, String message) {}

  /** 「먼저 알리기」 후보 문구. 보내기는 먼저 알리기 기능(별도 브랜치)이 맡는다. */
  public record HeadsUp(Long fixedExpenseId, LocalDate dueDate, int daysLeft, long amount, String message) {}

  // ---------------------------------------------------------------- CRUD

  public List<View> list(Long businessId) {
    scopeGuard.requireActive(businessId);
    return repository.findByBusinessIdOrderByDayOfMonthAscFixedExpenseIdAsc(businessId).stream()
        .map(View::from).toList();
  }

  @Transactional
  public View create(Request request) {
    Valid v = validate(request);
    return View.from(repository.save(new EasyFixedExpense(request.businessId(), v.name(), v.account(),
        v.amount(), v.day(), v.hint(), v.start())));
  }

  @Transactional
  public View update(Long fixedExpenseId, Request request) {
    Valid v = validate(request);
    EasyFixedExpense fe = require(request.businessId(), fixedExpenseId);
    fe.change(v.name(), v.account(), v.amount(), v.day(), v.hint(), v.start());
    return View.from(fe);
  }

  /** 물리 삭제. 이미 짝지어진 거래·분개는 그대로 두고 연결만 끊긴다(FK ON DELETE SET NULL). */
  @Transactional
  public void delete(Long businessId, Long fixedExpenseId) {
    scopeGuard.requireActive(businessId);
    repository.delete(require(businessId, fixedExpenseId));
  }

  private EasyFixedExpense require(Long businessId, Long fixedExpenseId) {
    return repository.findByFixedExpenseIdAndBusinessId(fixedExpenseId, businessId)
        .orElseThrow(() -> new IllegalArgumentException("해당 사업체의 고정 지출을 찾을 수 없습니다."));
  }

  private record Valid(String name, EasyAccount account, long amount, int day, String hint, YearMonth start) {}

  private Valid validate(Request r) {
    if (r == null) throw new IllegalArgumentException("고정 지출 내용을 입력해 주세요.");
    scopeGuard.requireActive(r.businessId());
    String name = r.name() == null ? "" : r.name().strip();
    if (name.isEmpty() || name.length() > 60) throw new IllegalArgumentException("이름을 1~60자로 입력해 주세요.");
    EasyAccount account = r.accountId() == null ? null : accounts.findById(r.accountId())
        .filter(a -> a.isActive() && a.getDirection() == EasyAccountDirection.EXPENSE).orElse(null);
    if (account == null) throw new IllegalArgumentException("지출 항목(예: 임차료)을 골라 주세요.");
    if (r.amount() == null || r.amount() <= 0 || r.amount() > MAX_AMOUNT) {
      throw new IllegalArgumentException("금액을 1원 이상으로 입력해 주세요.");
    }
    if (r.dayOfMonth() == null || r.dayOfMonth() < 1 || r.dayOfMonth() > 31) {
      throw new IllegalArgumentException("매달 며칠인지 1~31 사이로 입력해 주세요.");
    }
    String hint = r.matchHint() == null || r.matchHint().isBlank() ? null : r.matchHint().strip();
    if (hint != null && hint.length() > 100) throw new IllegalArgumentException("적요 단서는 100자 이내로 입력해 주세요.");
    YearMonth start;
    try {
      start = YearMonth.parse(r.startMonth() == null ? "" : r.startMonth().strip());
    } catch (DateTimeParseException e) {
      throw new IllegalArgumentException("시작월을 YYYY-MM으로 입력해 주세요.");
    }
    return new Valid(name, account, r.amount(), r.dayOfMonth(), hint, start);
  }

  // ---------------------------------------------------------------- 짝짓기

  /**
   * 지출 거래 1건을 고정 지출과 맞춰 본다. MATCHED·DUPLICATE·AMOUNT_MISMATCH면 거래에 고정 지출을 연결한다.
   * <ul>
   *   <li>날짜: 그 달(또는 앞뒤 달) 예정일 ±3일.</li>
   *   <li>단서: 거래처·적요에 등록한 단서가 들어 있거나, 거래 계정이 고정 지출 계정과 같다.</li>
   *   <li>금액이 같으면 MATCHED. 단, 같은 달에 같은 고정 지출 거래가 이미 있으면 DUPLICATE.</li>
   *   <li>금액만 다르면 AMOUNT_MISMATCH(확인 질문).</li>
   * </ul>
   */
  @Transactional
  public PairResult pair(EasyTransaction txn) {
    if (txn.getDirection() != EasyTxnDirection.EXPENSE || txn.isReversal() || txn.getAmount() <= 0) {
      return PairResult.NONE;
    }
    List<EasyFixedExpense> all = repository.findByBusinessIdOrderByDayOfMonthAscFixedExpenseIdAsc(
        txn.getBusiness().getBusinessId());
    EasyFixedExpense same = null;
    LocalDate sameDue = null;
    EasyFixedExpense differ = null;
    for (EasyFixedExpense fe : all) {
      LocalDate due = nearestDue(fe, txn.getOccurredOn());
      if (due == null || !describes(fe, txn)) continue;
      if (fe.getAmount() == txn.getAmount()) {
        if (same == null) {
          same = fe;
          sameDue = due;
        }
      } else if (differ == null) {
        differ = fe;
      }
    }
    if (same != null) {
      if (occupied(same, sameDue, txn)) {
        txn.linkFixedExpense(same.getFixedExpenseId(), null);
        return new PairResult(Pairing.DUPLICATE, same);
      }
      txn.linkFixedExpense(same.getFixedExpenseId(), same.getAccount());
      return new PairResult(Pairing.MATCHED, same);
    }
    if (differ != null) {
      txn.linkFixedExpense(differ.getFixedExpenseId(), differ.getAccount());
      return new PairResult(Pairing.AMOUNT_MISMATCH, differ);
    }
    return PairResult.NONE;
  }

  /** 거래일에서 ±3일 안의 예정일(시작월 이후). 없으면 null. */
  static LocalDate nearestDue(EasyFixedExpense fe, LocalDate day) {
    YearMonth month = YearMonth.from(day);
    LocalDate best = null;
    for (YearMonth m : List.of(month.minusMonths(1), month, month.plusMonths(1))) {
      if (!fe.activeIn(m)) continue;
      LocalDate due = fe.dueDate(m);
      long gap = Math.abs(ChronoUnit.DAYS.between(due, day));
      if (gap <= WINDOW_DAYS && (best == null || gap < Math.abs(ChronoUnit.DAYS.between(best, day)))) best = due;
    }
    return best;
  }

  static boolean describes(EasyFixedExpense fe, EasyTransaction txn) {
    String hint = normalize(fe.getMatchHint());
    if (!hint.isEmpty() && (normalize(txn.getCounterparty()).contains(hint)
        || normalize(txn.getDescription()).contains(hint))) {
      return true;
    }
    return txn.getAccount() != null && fe.getAccount() != null
        && Objects.equals(txn.getAccount().getAccountId(), fe.getAccount().getAccountId());
  }

  private static String normalize(String text) {
    if (text == null) return "";
    return Normalizer.normalize(text, Normalizer.Form.NFKC).replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
  }

  /** 같은 달(예정일 ±3일 포함)에 이 고정 지출로 볼 다른 거래가 이미 있는가. */
  private boolean occupied(EasyFixedExpense fe, LocalDate due, EasyTransaction self) {
    return around(fe.getBusinessId(), due).stream()
        .anyMatch(other -> other != self && !sameId(other, self) && occupies(fe, due, other));
  }

  private List<EasyTransaction> around(Long businessId, LocalDate due) {
    LocalDate from = min(due.withDayOfMonth(1), due.minusDays(WINDOW_DAYS));
    LocalDate to = max(YearMonth.from(due).atEndOfMonth(), due.plusDays(WINDOW_DAYS));
    return txns.findByBusiness_BusinessIdAndDirectionAndOccurredOnBetween(businessId, EasyTxnDirection.EXPENSE, from, to);
  }

  /**
   * 이 거래가 그 달의 고정 지출 자리를 차지하는가. 「이미 적어 둔 거래」로 답했거나 중복 확인 중이거나 손익 제외면 제외.
   * 연결이 없는 예전 거래(고정 지출 등록 전 직접 입력 등)는 금액·예정일 ±3일·단서(또는 계정)가 맞으면 같은 것으로 본다.
   */
  static boolean occupies(EasyFixedExpense fe, LocalDate due, EasyTransaction other) {
    if (EasyLedgerAutopilot.DUPLICATE.equals(other.getLedgerQuestion()) || other.isReversal()) return false;
    if (other.getTaxClassification() != null && other.getTaxClassification().excludesProfit(other.getDirection())) {
      return false;
    }
    if (Objects.equals(fe.getFixedExpenseId(), other.getFixedExpenseId()) && other.getFixedExpenseId() != null) {
      // 연결된 거래는 그 거래가 속한 예정일(없으면 거래일)의 달이 같으면 같은 자리다.
      LocalDate otherDue = nearestDue(fe, other.getOccurredOn());
      return YearMonth.from(otherDue == null ? other.getOccurredOn() : otherDue).equals(YearMonth.from(due));
    }
    return other.getFixedExpenseId() == null && other.getAmount() == fe.getAmount()
        && Math.abs(ChronoUnit.DAYS.between(due, other.getOccurredOn())) <= WINDOW_DAYS && describes(fe, other);
  }

  private static boolean sameId(EasyTransaction a, EasyTransaction b) {
    return a.getTxnId() != null && a.getTxnId().equals(b.getTxnId());
  }

  // ---------------------------------------------------------------- 예정·확인·먼저 알리기

  /** 그 달의 예정 목록. 고정 지출은 실제 거래가 없고 예정일+3일이 아직 안 지났을 때만, 미래 날짜 거래는 그대로. */
  public Upcoming upcoming(Long businessId, YearMonth month, LocalDate today) {
    List<EasyTransaction> nearby = txns.findByBusiness_BusinessIdAndDirectionAndOccurredOnBetween(businessId,
        EasyTxnDirection.EXPENSE, month.atDay(1).minusDays(WINDOW_DAYS), month.atEndOfMonth().plusDays(WINDOW_DAYS));
    List<EasyFixedExpense> all = repository.findByBusinessIdOrderByDayOfMonthAscFixedExpenseIdAsc(businessId);
    List<Item> items = new ArrayList<>();
    for (EasyFixedExpense fe : all) {
      if (!fe.activeIn(month)) continue;
      LocalDate due = fe.dueDate(month);
      if (due.plusDays(WINDOW_DAYS).isBefore(today)) continue;
      if (nearby.stream().anyMatch(t -> occupies(fe, due, t))) continue;
      items.add(new Item("FIXED", fe.getFixedExpenseId(), null, due, fe.getName(), fe.getAmount(),
          label(due, fe.getName(), fe.getAmount())));
    }
    for (EasyTransaction t : nearby) {
      if (!t.isLedgerScheduled() || !YearMonth.from(t.getOccurredOn()).equals(month)) continue;
      String name = all.stream().filter(fe -> fe.getFixedExpenseId().equals(t.getFixedExpenseId()))
          .map(EasyFixedExpense::getName).findFirst().orElse(txnName(t));
      items.add(new Item("SCHEDULED", t.getFixedExpenseId(), t.getTxnId(), t.getOccurredOn(), name, t.getAmount(),
          label(t.getOccurredOn(), name, t.getAmount())));
    }
    items.sort(Comparator.comparing(Item::date).thenComparing(Item::name));
    return new Upcoming(List.copyOf(items), items.stream().mapToLong(Item::amount).sum());
  }

  /** 예정일+3일이 지났는데 장부에 거래가 없는 고정 지출(그 달까지). 확인 질문으로 보여 준다. */
  public List<Check> checks(Long businessId, LocalDate from, LocalDate to, LocalDate today) {
    List<Check> out = new ArrayList<>();
    List<EasyFixedExpense> all = repository.findByBusinessIdOrderByDayOfMonthAscFixedExpenseIdAsc(businessId);
    if (all.isEmpty()) return out;
    for (YearMonth m = YearMonth.from(from); !m.isAfter(YearMonth.from(to)); m = m.plusMonths(1)) {
      for (EasyFixedExpense fe : all) {
        if (!fe.activeIn(m)) continue;
        LocalDate due = fe.dueDate(m);
        if (!due.plusDays(WINDOW_DAYS).isBefore(today)) continue;
        if (around(businessId, due).stream().anyMatch(t -> occupies(fe, due, t))) continue;
        out.add(new Check(fe.getFixedExpenseId(), fe.getName(), due, fe.getAmount(),
            due.getMonthValue() + "월 " + due.getDayOfMonth() + "일 " + fe.getName() + " " + won(fe.getAmount())
                + "이 아직 장부에 없어요. 은행 자료를 그 날짜 이후까지 수집했는지 먼저 확인해 주세요."
                + " 나갔다면 거래를 알려 주시고, 금액이 바뀌었으면 고정 지출을 고쳐 주세요."));
      }
    }
    return out;
  }

  /**
   * 「먼저 알리기」 후보 — 예정일이 오늘부터 3일 안이고 아직 거래가 없는 고정 지출. 예: 「25일 월세 123만 원 나가요」.
   * 이 메서드는 문구만 만든다. 보내기·시간 정하기는 먼저 알리기 기능(feat/codi-proactive-alerts)이 맡는다.
   */
  public List<HeadsUp> headsUps(Long businessId, LocalDate today) {
    List<HeadsUp> out = new ArrayList<>();
    for (YearMonth m : List.of(YearMonth.from(today), YearMonth.from(today).plusMonths(1))) {
      for (Item item : upcoming(businessId, m, today).items()) {
        if (!"FIXED".equals(item.kind())) continue;
        long days = ChronoUnit.DAYS.between(today, item.date());
        if (days < 0 || days > HEADS_UP_DAYS) continue;
        out.add(new HeadsUp(item.fixedExpenseId(), item.date(), (int) days, item.amount(),
            item.date().getDayOfMonth() + "일 " + item.name() + " " + shortWon(item.amount()) + " 나가요"));
      }
    }
    return out;
  }

  static String label(LocalDate date, String name, long amount) {
    return "예정 · " + date.getDayOfMonth() + "일 " + name + " " + won(amount);
  }

  static String won(long amount) {
    return String.format("%,d원", amount);
  }

  /** 1,230,000 → 「123만 원」. 만 원 단위가 아니면 그대로. */
  static String shortWon(long amount) {
    if (amount >= 10_000 && amount % 10_000 == 0) return String.format("%,d만 원", amount / 10_000);
    return won(amount);
  }

  private static String txnName(EasyTransaction t) {
    if (t.getDescription() != null && !t.getDescription().isBlank()) return t.getDescription().strip();
    return t.getCategory() == null ? "지출" : t.getCategory();
  }

  private static LocalDate min(LocalDate a, LocalDate b) {
    return a.isBefore(b) ? a : b;
  }

  private static LocalDate max(LocalDate a, LocalDate b) {
    return a.isAfter(b) ? a : b;
  }
}
