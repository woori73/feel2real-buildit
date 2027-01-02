package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyAccountDirection;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyJournalEntry;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyJournalStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTransaction;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTxnDirection;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyBusinessRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyJournalEntryRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyTransactionRepository;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 일반과세 사업자의 부가세 집계와 켜기·끄기. 신고는 사업자가 홈택스에서 직접 한다. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EasyVatService {

  static final String NOTE = "장부로 어림한 참고 금액입니다. 카드매출 세액공제, 예정고지로 이미 낸 세금, 가산세는 넣지 않았습니다."
      + " 면세 매출이 있으면 모든 매입을 함께 쓴 것으로 보고 공제를 줄였습니다. 신고는 사업자가 홈택스에서 직접 합니다.";
  private static final int EXAMPLES = 5;

  private final EasyBusinessRepository businesses;
  private final EasyJournalEntryRepository entries;
  private final EasyTransactionRepository transactions;
  private final EasyJournalService journal;

  public record Change(int affected, int closed) {}

  public record Check(String reason, int count, List<Example> examples) {}

  public record Example(Long txnId, String date, long amount, String account) {}

  /** 금액은 원. payable이 음수면 돌려받을 어림이다. */
  public record Report(Long businessId, boolean on, String vatFrom, String from, String to, String due,
      long taxableSales, long exemptSales, long outputTax, long inputTax, long exemptShare, long payable,
      int checkCount, List<Check> checks, int notSplit, String note) {}

  /** 바꾸기 전에 다시 정리할 거래 수와 마감되어 그대로 둘 거래 수. */
  public Change preview(Long businessId, boolean on, LocalDate from) {
    return walk(business(businessId), on, from, false);
  }

  /** 일반과세를 켜거나 끄고, 시작일 이후 열린 기간의 분개만 다시 한다. */
  @Transactional
  public Change apply(Long businessId, boolean on, LocalDate from) {
    return walk(business(businessId), on, from, true);
  }

  private Change walk(EasyBusiness business, boolean on, LocalDate from, boolean save) {
    if (on && from == null) throw new IllegalArgumentException("일반과세를 시작한 날짜를 알려 주세요.");
    LocalDate before = business.getVatFrom();
    if (!on && before == null) throw new IllegalArgumentException("부가세를 나누고 있지 않은 장부입니다.");
    LocalDate start = before == null || (on && from.isBefore(before)) ? from : before;
    if (save) business.configureVat(on, from);
    int affected = 0;
    int closed = 0;
    for (EasyTransaction txn : posted(business.getBusinessId(), start, LocalDate.of(2100, 12, 31))) {
      boolean split = on && !txn.getOccurredOn().isBefore(from);
      Long next = split ? EasyVat.of(txn).vat() : null;
      if (Objects.equals(next, txn.getLedgerVat())) continue;
      if (journal.periodClosed(business.getBusinessId(), txn.getOccurredOn())) {
        closed++;
        continue;
      }
      long previous = txn.getLedgerVat() == null ? 0 : txn.getLedgerVat();
      if (previous != (next == null ? 0 : next)) {
        affected++;
        if (save) journal.repost(txn);
      } else if (save) {
        txn.setLedgerVat(next);
      }
    }
    return new Change(affected, closed);
  }

  /** 기간을 주지 않으면 1월·7월에는 지난 반기(신고할 기간), 그 밖에는 이번 반기를 본다. */
  public Report report(Long businessId, LocalDate from, LocalDate to, LocalDate today) {
    LocalDate base = today.getMonthValue() == 1 || today.getMonthValue() == 7 ? today.minusMonths(1) : today;
    LocalDate start = from != null ? from : LocalDate.of(base.getYear(), base.getMonthValue() <= 6 ? 1 : 7, 1);
    LocalDate end = to != null ? to : start.plusMonths(6).minusDays(1);
    if (end.isBefore(start)) throw new IllegalArgumentException("기간을 확인해 주세요.");
    var business = business(businessId);
    boolean on = business.getVatFrom() != null && !end.isBefore(business.getVatFrom());
    if (on && start.isBefore(business.getVatFrom())) start = business.getVatFrom();
    long taxable = 0;
    long exempt = 0;
    long output = 0;
    long input = 0;
    int notSplit = 0;
    Map<String, List<EasyTransaction>> checks = new LinkedHashMap<>();
    for (EasyTransaction txn : on ? posted(businessId, start, end) : List.<EasyTransaction>of()) {
      if (txn.getLedgerVat() == null) {
        notSplit++;
        continue;
      }
      boolean sale = txn.getAccount().getDirection() == EasyAccountDirection.INCOME;
      long sign = (txn.getDirection() == EasyTxnDirection.INCOME) == sale && !txn.isSameSideReversal() ? 1 : -1;
      long vat = sign * txn.getLedgerVat();
      if (!sale) input += vat;
      else if (vat == 0) exempt += sign * txn.getAmount();
      else {
        // 면세가 섞인 매출은 부가세의 10배까지만 과세 매출로 본다(끝수 차이는 과세 매출에 둔다).
        long net = txn.getNetAmount();
        long taxed = Math.abs(net - txn.getLedgerVat() * 10) <= 10 ? net : Math.min(net, txn.getLedgerVat() * 10);
        taxable += sign * taxed;
        exempt += sign * (net - taxed);
        output += vat;
      }
      String reason = EasyVat.of(txn).check();
      if (reason != null) checks.computeIfAbsent(reason, key -> new ArrayList<>()).add(txn);
    }
    long share = EasyVat.exemptShare(input, taxable, exempt);
    var list = checks.entrySet().stream().map(entry -> new Check(entry.getKey(), entry.getValue().size(),
        entry.getValue().stream().limit(EXAMPLES).map(txn -> new Example(txn.getTxnId(), txn.getOccurredOn().toString(),
            txn.getAmount(), txn.getAccount().getName())).toList())).toList();
    return new Report(businessId, on, business.getVatFrom() == null ? null : business.getVatFrom().toString(),
        start.toString(), end.toString(), due(end).toString(), taxable, exempt, output, input, share,
        output - input + share, list.stream().mapToInt(Check::count).sum(), list, notSplit, NOTE);
  }

  /** 확정신고 기한: 반기가 끝난 다음 달 25일. 토·일이면 다음 월요일. */
  static LocalDate due(LocalDate end) {
    LocalDate day = (end.getMonthValue() <= 6 ? LocalDate.of(end.getYear(), 7, 25) : LocalDate.of(end.getYear() + 1, 1, 25));
    while (day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY) day = day.plusDays(1);
    return day;
  }

  /** 자금정산 상대계정으로 분개된 거래. 상대계정을 직접 정한 실계정 분개는 다시 하지 않는다. */
  private List<EasyTransaction> posted(Long businessId, LocalDate from, LocalDate to) {
    var ids = entries.findByBusiness_BusinessIdAndOccurredOnBetweenAndStatusOrderByEntryIdAsc(
            businessId, from, to, EasyJournalStatus.POSTED).stream()
        .map(EasyJournalEntry::getTxn).filter(Objects::nonNull).map(EasyTransaction::getTxnId).collect(Collectors.toSet());
    return transactions.findByBusiness_BusinessIdAndOccurredOnBetweenOrderByOccurredOnDescTxnIdDesc(businessId, from, to).stream()
        .filter(txn -> ids.contains(txn.getTxnId()) && txn.getAccount() != null
            && !"REAL_DOUBLE_ENTRY".equals(txn.getSourceKind())).toList();
  }

  private EasyBusiness business(Long businessId) {
    return businesses.findById(businessId).orElseThrow(() -> new IllegalArgumentException("사업체를 찾을 수 없습니다."));
  }
}
