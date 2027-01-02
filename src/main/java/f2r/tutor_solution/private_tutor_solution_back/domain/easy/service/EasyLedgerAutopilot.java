package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyLedgerMerchantRule.Target;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EasyLedgerAutopilot {

  public static final String DUPLICATE = "DUPLICATE";
  public static final String PRIVATE = "PRIVATE";
  public static final String SAME = "SAME";
  /** 고정 지출과 날짜·단서는 맞는데 금액이 다른 거래. */
  public static final String FIXED_AMOUNT = "FIXED_AMOUNT";
  private static final Map<String, String> LABELS = Map.of(
      "EXPENSE_SUPPLIES", "학원 물품",
      "EXPENSE_ENTERTAIN", "손님·상담 음료·식사",
      "EXPENSE_WELFARE", "선생님 간식·식사",
      "EXPENSE_FEE", "수수료(카드·송금)",
      "INCOME_TUITION", "수강료");

  private final EasyBusinessRepository businesses;
  private final EasyTransactionRepository txns;
  private final EasyAccountRepository accounts;
  private final EasyLedgerMerchantRuleRepository rules;
  private final EasyJournalService journal;
  private final EasyCorrectionService correctionService;
  private final EasyFixedExpenseService fixedExpenses;
  private Clock clock = Clock.system(KstTime.ZONE);

  /** 테스트용 — 오늘 날짜(한국) 기준을 바꾼다. */
  void useClock(Clock clock) {
    this.clock = clock;
  }

  private LocalDate today() {
    return LocalDate.now(clock);
  }

  public record Choice(String choice, String label) {}

  public record Question(Long txnId, LocalDate date, long amount, String merchant,
                         boolean duplicate, boolean canRemember, String message, List<Choice> choices,
                         Choice suggested, String reason, EasyTxnDirection direction, EasyAccountDirection accountDirection, boolean transfer, int weekday) {}

  public record Answer(Long txnId, String choice, boolean remember) {}

  /** A rule frozen in the approval plan. The key is derived server-side from an owned transaction. */
  public record Rule(EasyTxnDirection direction, Target target, String key, int weekday, String choice, boolean remove, String display) {
    public String conditionId() { return direction + ":" + target + ":" + key + ":" + weekday; }
    public String label() {
      String subject = switch (target) {
        case PAYEE -> "선택한 이체 상대";
        case TRANSFER -> "이체 거래";
        case MERCHANT -> "선택한 거래처";
      };
      return (target == Target.TRANSFER ? subject : display) + (direction == EasyTxnDirection.INCOME ? " 수입" : " 지출")
          + (weekday == 0 ? "" : " · " + "월화수목금토일".charAt(weekday - 1) + "요일");
    }
  }

  private static boolean transfer(EasyTransaction txn) {
    return Set.of("계좌이체", "이체", "계좌", "ACCOUNT_TRANSFER", "BANK_TRANSFER", "TRANSFER")
        .contains(Objects.toString(txn.getPayMethod(), "").strip().toUpperCase(Locale.ROOT));
  }

  public EasyBusiness lockBusiness(Long businessId) {
    return businesses.lockById(businessId).orElseThrow(() -> new IllegalArgumentException("장부 사업체를 찾을 수 없습니다."));
  }

  @Transactional
  public void configure(Long businessId, boolean enabled) {
    lockBusiness(businessId).configureAutoLedger(enabled);
  }

  // Called after preserving the original transaction and while holding its business write lock.
  @Transactional
  public void saved(EasyTransaction txn, boolean imported, boolean explicit, boolean unresolvedSource, String sourceBasis) {
    Long bid = txn.getBusiness().getBusinessId();
    // 원장 결정 2026-12-10: 오늘보다 미래 날짜의 지출은 수집·직접 입력·고정 지출 모두 「예정」. 손익에 넣지 않고 그날 분개한다.
    if (scheduleIfFuture(txn)) return;
    if (!txn.getBusiness().isAutoLedger()) {
      journal.repost(txn);
      return;
    }
    if (txn.getAmount() == 0 || EasyShopImportService.SOURCE_KIND_FUNDS.equals(txn.getSourceKind())) return;
    String key = merchantKey(txn.getCounterparty());
    txn.setLedgerMerchantKey(key);

    if (key != null && txns.duplicateCandidates(bid, txn.getOccurredOn(),
        txn.getDirection(), txn.getAmount(), txn.getTxnId(), imported, EasyJournalStatus.POSTED).stream()
        .anyMatch(direct -> key.equals(merchantKey(direct.getCounterparty())))) {
      txn.askLedgerQuestion(DUPLICATE);
      return;
    }
    var fixed = fixedExpenses == null ? EasyFixedExpenseService.PairResult.NONE : fixedExpenses.pair(txn);
    if (fixed.pairing() == EasyFixedExpenseService.Pairing.DUPLICATE) {
      // 같은 달에 같은 고정 지출(예: 월세)이 이미 장부에 있다 — 두 번 분개하지 않고 원장에게 묻는다.
      txn.askLedgerQuestion(DUPLICATE);
      return;
    }
    if (journal.periodClosed(bid, txn.getOccurredOn())) {
      txn.askLedgerQuestion("PERIOD_CLOSED");
      return;
    }
    if (unresolvedSource) {
      txn.askLedgerQuestion("SOURCE_REVIEW");
      return;
    }
    if (fixed.pairing() == EasyFixedExpenseService.Pairing.AMOUNT_MISMATCH) {
      txn.askLedgerQuestion(FIXED_AMOUNT);
      return;
    }
    if (excluded(txn)) return;
    if ((explicit || sourceBasis != null) && eligible(txn, txn.getAccount())) {
      post(txn, txn.getAccount(), sourceBasis);
      return;
    }
    if (fixed.pairing() == EasyFixedExpenseService.Pairing.MATCHED
        && eligible(txn, fixed.fixedExpense().getAccount())) {
      post(txn, fixed.fixedExpense().getAccount(), "FIXED:" + fixed.fixedExpense().getFixedExpenseId());
      return;
    }
    if (!txn.isReversal()) {
      var candidates = rules.findByBusinessIdAndDirectionAndMerchantKeyIn(bid, txn.getDirection(),
          key == null ? List.of("") : List.of(key, ""));
      var rule = candidates.stream().filter(r -> matches(r,txn))
          .max(Comparator.comparingInt(r -> (r.getTarget() == Target.TRANSFER ? 0 : 4)
              + (r.getWeekday() == 0 ? 0 : 2) + (r.getTarget() == Target.PAYEE ? 1 : 0)));
      if (rule.isPresent()) {
        EasyLedgerMerchantRule match = rule.get();
        if (match.isPrivateUse()) {
          if (txn.getDirection() != EasyTxnDirection.EXPENSE) {
            txn.askLedgerQuestion("SOURCE_REVIEW");
            return;
          }
          exclude(txn, "RULE:" + match.getRuleId());
          return;
        }
        if (eligible(txn, match.getAccount())) {
          post(txn, match.getAccount(), "RULE:" + match.getRuleId());
          return;
        }
      }
      List<EasyTransaction> prior = history(txn,candidates);
      if (prior.size() >= 2) {
        EasyAccount selected = prior.getFirst().getAccount();
        if (eligible(txn, selected) && prior.stream().allMatch(t -> t.getAccount() != null
            && selected.getAccountId().equals(t.getAccount().getAccountId()))) {
          post(txn, selected, "HISTORY:" + prior.size());
          return;
        }
      }
    }
    txn.askLedgerQuestion(txn.getAccount() == null ? "LOW" : "MEDIUM");
  }

  /**
   * 오늘(한국 날짜)보다 미래 날짜의 지출이면 「예정」으로 표시하고 true. 분개하지 않는다(이미 있던 분개는 호출자가 repost로 무효화).
   * 같은 달에 같은 고정 지출이 이미 장부에 있으면 예정 대신 중복 확인 질문으로 올린다.
   */
  @Transactional
  public boolean scheduleIfFuture(EasyTransaction txn) {
    if (txn.getDirection() != EasyTxnDirection.EXPENSE || txn.isReversal()
        || !txn.getOccurredOn().isAfter(today())) {
      return false;
    }
    if (fixedExpenses != null && txn.getBusiness().isAutoLedger()
        && fixedExpenses.pair(txn).pairing() == EasyFixedExpenseService.Pairing.DUPLICATE) {
      txn.releaseSchedule();
      txn.askLedgerQuestion(DUPLICATE);
      return true;
    }
    txn.markScheduled();
    return true;
  }

  /** 날짜가 된 예정 거래를 장부 규칙대로 분개한다(매일 0시 7분, {@link EasyScheduledLedgerJob}). */
  @Transactional
  public int releaseDue() {
    int released = 0;
    for (EasyTransaction txn : txns.findByLedgerScheduledTrueAndOccurredOnLessThanEqualOrderByTxnIdAsc(today())) {
      lockBusiness(txn.getBusiness().getBusinessId());
      releaseNow(txn);
      released++;
    }
    return released;
  }

  /** 예정을 풀고 저장 직후와 같은 규칙으로 분개·질문한다. 아직 미래 날짜면 다시 예정이 된다. */
  @Transactional
  public void releaseNow(EasyTransaction txn) {
    txn.releaseSchedule();
    String kind = txn.getSourceKind();
    boolean imported = kind != null && !kind.isBlank() && !"MANUAL".equalsIgnoreCase(kind);
    saved(txn, imported, !imported && txn.getAccount() != null, false, null);
  }

  /** 여신금융협회 카드매출을 카드사 이름 없이 저장할 때 쓰는 거래처 이름. 이 이름의 규칙은 그 사업체 카드매출 전체에 쓴다. */
  static final String CARD_SALES_MERCHANT = "여신 카드매출";

  /** 원장이 정해 둔 이 사업체의 카드매출 항목. 정하지 않았으면 비어 있다. */
  @Transactional(readOnly = true)
  public Optional<EasyAccount> cardSalesAccount(Long businessId) {
    return rules.findByBusinessIdAndDirectionAndMerchantKey(businessId, EasyTxnDirection.INCOME,
            merchantKey(CARD_SALES_MERCHANT))
        .filter(rule -> !rule.isPrivateUse()).map(EasyLedgerMerchantRule::getAccount).filter(EasyAccount::isActive);
  }

  private static boolean matches(EasyLedgerMerchantRule rule, EasyTransaction txn) {
    return (rule.getTarget() == Target.MERCHANT || transfer(txn))
        && (rule.getWeekday() == 0 || rule.getWeekday() == txn.getOccurredOn().getDayOfWeek().getValue());
  }

  private List<EasyTransaction> history(EasyTransaction txn, List<EasyLedgerMerchantRule> candidates) {
    if (txn.getLedgerMerchantKey() == null) return List.of();
    var prior = txns.ledgerHistory(txn.getBusiness().getBusinessId(),txn.getDirection(),txn.getTxnId(),
        txn.getLedgerMerchantKey(),txn.getCounterparty(),EasyJournalStatus.POSTED);
    // A Saturday transfer is not training data for a Monday card purchase.
    var inapplicable = candidates.stream().filter(r -> !matches(r,txn)).toList();
    return prior.stream().filter(previous -> inapplicable.stream().noneMatch(r -> matches(r,previous))).toList();
  }

  @Transactional
  public void edited(EasyTransaction txn) {
    if (DUPLICATE.equals(txn.getLedgerQuestion())) return;
    if (eligible(txn, txn.getAccount())) {
      txn.setLedgerMerchantKey(merchantKey(txn.getCounterparty()));
      post(txn, txn.getAccount(), null);
      return;
    }
    txn.resetLedgerSelection();
    if (txn.getBusiness().isAutoLedger() && !excluded(txn)) {
      txn.askLedgerQuestion(txn.getAccount() == null ? "LOW" : "MEDIUM");
    }
    journal.repost(txn);
  }

  public long count(Long bid, LocalDate from, LocalDate to) {
    return txns.countByBusiness_BusinessIdAndLedgerQuestionIsNotNullAndOccurredOnBetween(bid, from, to);
  }

  public Map<String,Object> review(Long bid, LocalDate from, LocalDate to, String merchant) {
    Map<String,Object> result = reviewQuestions(bid, from, to, merchant);
    if (fixedExpenses != null) result.put("fixedExpenseChecks", fixedExpenses.checks(bid, from, to, today()));
    return result;
  }

  private Map<String,Object> reviewQuestions(Long bid, LocalDate from, LocalDate to, String merchant) {
    long total = txns.countByBusiness_BusinessIdAndOccurredOnBetween(bid, from, to);
    var pending = pending(bid, from, to);
    var rows = pending.stream().map(this::question).toList();
    var unposted = txns.unpostedSummary(bid, from, to, EasyJournalStatus.POSTED);
    Map<String,Object> result = new LinkedHashMap<>(Map.of("total",total,"autoReady",total - rows.size(),"needsCheck",rows.size(),
        "count",rows.size(),"unposted",((Number) unposted.getFirst()[0]).longValue(),"questions",rows));
    var available = new LinkedHashMap<String,List<Choice>>();
    for (var dir : List.of(EasyAccountDirection.INCOME,EasyAccountDirection.EXPENSE))
      available.put(dir.name(),accounts.findAllByActiveTrueAndDirectionOrderBySortOrderAsc(dir).stream()
          .map(EasyLedgerAutopilot::choice).toList());
    result.put("accountChoices",available);
    var key = merchantKey(merchant);
    if (key != null) result.put("matchedTxnIds",pending.stream()
        .filter(txn -> key.equals(merchantKey(txn.getCounterparty()))).map(EasyTransaction::getTxnId).toList());
    return result;
  }

  public List<Question> questions(Long bid, LocalDate from, LocalDate to) {
    return pending(bid,from,to).stream().map(this::question).toList();
  }

  private List<EasyTransaction> pending(Long bid, LocalDate from, LocalDate to) {
    return txns.findByBusiness_BusinessIdAndLedgerQuestionIsNotNullAndOccurredOnBetweenOrderByOccurredOnAscTxnIdAsc(
        bid, from, to, org.springframework.data.domain.Pageable.unpaged());
  }

  public List<Answer> validateAnswers(Long bid, List<Answer> answers) {
    if (answers.isEmpty() || answers.stream().map(Answer::txnId).distinct().count() != answers.size()) {
      throw new IllegalArgumentException("확인할 거래를 중복 없이 골라 주세요.");
    }
    List<EasyTransaction> found = new ArrayList<>();
    for (Answer answer : answers) {
      EasyTransaction txn = target(bid, answer, false);
      validate(txn, answer);
      found.add(txn);
    }
    requireOriginals(bid, answers, found);
    return answers;
  }

  /** 「이미 적어 둔 거래」는 확인 질문이 없는(이미 분개된) 거래에도 쓸 수 있다. 다른 답은 확인할 거래에만 쓴다. */
  private EasyTransaction target(Long bid, Answer answer, boolean lock) {
    if (!SAME.equals(answer.choice())) return requirePending(bid, answer.txnId(), lock);
    return (lock ? txns.findLockedByTxnIdAndBusiness_BusinessId(answer.txnId(), bid)
        : txns.findByTxnIdAndBusiness_BusinessId(answer.txnId(), bid))
        .orElseThrow(() -> new IllegalArgumentException("확인할 거래를 찾을 수 없습니다."));
  }

  /** 겹쳤다고 빼는 거래마다 같은 날·같은 방향·같은 금액의 분개된 원래 거래가 한 건씩 남아야 한다. */
  private void requireOriginals(Long bid, List<Answer> answers, List<EasyTransaction> found) {
    List<Long> removed = new ArrayList<>();
    Map<List<Object>, Long> needed = new LinkedHashMap<>();
    for (int i = 0; i < answers.size(); i++) {
      if (!SAME.equals(answers.get(i).choice())) continue;
      EasyTransaction txn = found.get(i);
      removed.add(txn.getTxnId());
      if (!DUPLICATE.equals(txn.getLedgerQuestion()))
        needed.merge(List.of(txn.getOccurredOn(), txn.getDirection(), txn.getAmount()), 1L, Long::sum);
    }
    needed.forEach((key, count) -> {
      if (txns.countPostedSame(bid, (LocalDate) key.get(0), (EasyTxnDirection) key.get(1), (Long) key.get(2),
          removed, EasyJournalStatus.POSTED) < count) {
        throw new IllegalArgumentException(key.get(0) + " " + key.get(2)
            + "원은 장부에 남을 같은 거래가 모자라 뺄 수 없습니다.");
      }
    });
  }

  public List<String> answerLabels(Long bid, List<Answer> answers) {
    return answers.stream().map(answer -> {
      EasyTransaction txn = target(bid, answer, false);
      String label = SAME.equals(answer.choice()) ? "이미 적어 둔 거래" : ruleLabel(answer.choice());
      return txn.getOccurredOn() + " " + maskedLabel(txn) + " " + txn.getAmount() + "원 · " + label
          + (answer.remember() ? " (다음에도 적용)" : "");
    }).toList();
  }

  public String ruleLabel(String choice) {
    return PRIVATE.equals(choice) ? "개인 사용(장부 제외)" : choice(accounts.findByCode(choice).orElseThrow()).label();
  }

  @Transactional
  public void applyAnswers(Long bid, List<Answer> answers) {
    applyBatch(bid, answers, List.of());
  }

  @Transactional
  public void applyBatch(Long bid, List<Answer> answers, List<Rule> proposed) {
    lockBusiness(bid);
    List<EasyTransaction> pending = new ArrayList<>();
    for (Answer answer : answers) {
      EasyTransaction txn = target(bid, answer, true);
      validate(txn, answer);
      pending.add(txn);
    }
    requireOriginals(bid, answers, pending);
    for (int i = 0; i < answers.size(); i++) {
      Answer answer = answers.get(i);
      EasyTransaction txn = pending.get(i);
      boolean excluded = PRIVATE.equals(answer.choice()) || SAME.equals(answer.choice());
      EasyAccount account = excluded ? null : accounts.findByCode(answer.choice()).orElseThrow();
      if (excluded) exclude(txn, null);
      else post(txn, account, null);
      if (answer.remember()) remember(bid, txn.getDirection(), txn.getLedgerMerchantKey(), account, excluded);
    }
    for (Rule rule : proposed) applyCondition(bid, rule);
  }

  public Rule prepareRule(Long bid, Long txnId, String merchant, EasyTxnDirection direction,
      Target target, int weekday, String choice, boolean remove) {
    if (weekday < 0 || weekday > 7 || (target == Target.TRANSFER && weekday == 0))
      throw new IllegalArgumentException("규칙의 요일을 확인해 주세요.");
    String key;
    String display;
    if (txnId != null) {
      var txn = txns.findByTxnIdAndBusiness_BusinessId(txnId, bid).orElseThrow(
          () -> new IllegalArgumentException("해당 사업체의 거래를 선택해 주세요."));
      if (txn.getDirection() != direction || txn.isReversal()
          || (target != Target.MERCHANT && !transfer(txn))
          || (weekday != 0 && weekday != txn.getOccurredOn().getDayOfWeek().getValue()))
        throw new IllegalArgumentException("선택한 거래와 규칙 조건이 다릅니다.");
      display = maskedLabel(txn) + " (" + txn.getOccurredOn() + " · " + txn.getAmount() + "원)";
      key = txn.getLedgerMerchantKey();
      if (key == null) key = merchantKey(txn.getCounterparty());
    } else {
      if (target != Target.MERCHANT || merchant == null || merchant.length() > 100)
        throw new IllegalArgumentException("규칙의 기준 거래를 선택해 주세요.");
      display = maskedLabel("거래처",merchant);
      key = merchantKey(merchant);
    }
    if (target == Target.TRANSFER) key = "";
    if (key == null) throw new IllegalArgumentException("거래처를 확인해 주세요.");
    validateRuleChoice(direction, choice, remove);
    return new Rule(direction,target,key,weekday,choice,remove,display);
  }

  @Transactional
  public void applyCondition(Long bid, Rule r) {
    lockBusiness(bid);
    validateRuleChoice(r.direction(), r.choice(), r.remove());
    var found = rules.findByBusinessIdAndDirectionAndMerchantKeyAndTargetAndWeekday(
        bid, r.direction(), r.key(), r.target(), r.weekday());
    if (r.remove()) { found.ifPresent(rules::delete); return; }
    boolean personal = PRIVATE.equals(r.choice());
    var rule = found.orElseGet(() -> new EasyLedgerMerchantRule(bid,r.direction(),r.key(),r.target(),r.weekday()));
    rule.select(personal ? null : accounts.findByCode(r.choice()).orElseThrow(), personal);
    rules.save(rule);
  }

  public void validateRule(EasyTxnDirection direction, String merchant, String choice, boolean remove) {
    if (merchantKey(merchant) == null || merchant.length() > 100) throw new IllegalArgumentException("거래처 이름을 입력해 주세요.");
    validateRuleChoice(direction, choice, remove);
  }

  private void validateRuleChoice(EasyTxnDirection direction, String choice, boolean remove) {
    if (!remove && PRIVATE.equals(choice) && direction != EasyTxnDirection.EXPENSE) {
      throw new IllegalArgumentException("개인 사용은 지출에만 적용할 수 있습니다.");
    }
    if (!remove && !PRIVATE.equals(choice)) {
      accounts.findByCode(choice == null ? "" : choice)
          .filter(account -> account.isActive() && account.getDirection().name().equals(direction.name()))
          .orElseThrow(() -> new IllegalArgumentException("거래와 같은 종류의 항목을 골라 주세요."));
    }
  }

  @Transactional
  public void applyRule(Long bid, EasyTxnDirection direction, String merchant, String choice, boolean remove) {
    lockBusiness(bid);
    validateRule(direction, merchant, choice, remove);
    String key = merchantKey(merchant);
    if (remove) {
      rules.findByBusinessIdAndDirectionAndMerchantKey(bid, direction, key).ifPresent(rules::delete);
    } else {
      boolean privateUse = PRIVATE.equals(choice);
      remember(bid, direction, key, privateUse ? null : accounts.findByCode(choice).orElseThrow(), privateUse);
    }
  }

  private EasyTransaction requirePending(Long bid, Long txnId, boolean lock) {
    return (lock ? txns.findLockedByTxnIdAndBusiness_BusinessId(txnId, bid)
        : txns.findByTxnIdAndBusiness_BusinessId(txnId, bid))
        .filter(txn -> txn.getLedgerQuestion() != null)
        .orElseThrow(() -> new IllegalArgumentException("확인할 거래를 찾을 수 없습니다."));
  }

  private void validate(EasyTransaction txn, Answer answer) {
    if ("PERIOD_CLOSED".equals(txn.getLedgerQuestion())
        && journal.periodClosed(txn.getBusiness().getBusinessId(), txn.getOccurredOn())) {
      throw new IllegalArgumentException("이미 마감된 기간입니다. 이 거래는 원장 화면에서 먼저 마감 상태를 확인해 주세요.");
    }
    boolean allowed = switch (answer.choice()) {
      case SAME -> DUPLICATE.equals(txn.getLedgerQuestion()) || (!txn.isReversal() && !excluded(txn));
      case PRIVATE -> txn.getDirection() == EasyTxnDirection.EXPENSE;
      default -> accounts.findByCode(answer.choice()).filter(account -> eligible(txn,account)).isPresent();
    };
    if (!allowed) throw new IllegalArgumentException("이 거래에 표시된 답을 골라 주세요.");
    if (answer.remember() && (SAME.equals(answer.choice()) || !canRemember(txn))) {
      throw new IllegalArgumentException("이 답은 다음 거래의 규칙으로 저장할 수 없습니다.");
    }
  }

  private Question question(EasyTransaction txn) {
    boolean duplicate = DUPLICATE.equals(txn.getLedgerQuestion());
    LinkedHashSet<Choice> choices = new LinkedHashSet<>();
    if (duplicate) choices.add(new Choice(SAME, "이미 적어 둔 거래"));
    Choice suggested = null;
    String reason = "판단할 근거가 부족해요.";
    if (duplicate) {
      suggested = new Choice(SAME, "이미 적어 둔 거래");
      reason = txn.getFixedExpenseId() != null
          ? "이번 달 같은 고정 지출이 이미 장부에 있어요. 같은 돈이면 「이미 적어 둔 거래」를 골라 주세요."
          : "같은 날·같은 금액·같은 거래처 기록이 있어요. 같은 거래인지 확인해 주세요.";
    } else if (FIXED_AMOUNT.equals(txn.getLedgerQuestion()) && eligible(txn, txn.getAccount())) {
      suggested = choice(txn.getAccount());
      reason = "등록한 고정 지출과 날짜·적요는 맞는데 금액이 달라요. 이번 달 금액이 맞으면 이 항목으로 기록해 주세요.";
    } else if (eligible(txn, txn.getAccount())) {
      suggested = choice(txn.getAccount());
      reason = "이 거래에 이미 추천된 항목이에요.";
    } else if (canRemember(txn)) {
      var candidates = rules.findByBusinessIdAndDirectionAndMerchantKeyIn(txn.getBusiness().getBusinessId(),
          txn.getDirection(),List.of(txn.getLedgerMerchantKey(),""));
      var history = history(txn,candidates);
      if (!history.isEmpty()) {
        var account = history.getFirst().getAccount();
        if (eligible(txn, account) && history.stream().allMatch(t -> t.getAccount() != null
            && t.getAccount().getAccountId().equals(account.getAccountId()))) {
          suggested = choice(account);
          reason = "이 거래처에서 지난 " + history.size() + "번 모두 " + suggested.label() + " 항목을 골랐어요.";
        }
      }
    }
    if (suggested != null) choices.add(suggested);
    if (eligible(txn, txn.getAccount())) choices.add(choice(txn.getAccount()));
    if (transfer(txn) && txn.getDirection() == EasyTxnDirection.EXPENSE)
      accounts.findByCode("EXPENSE_SALARY").filter(a -> eligible(txn,a)).map(EasyLedgerAutopilot::choice).ifPresent(choices::add);
    for (EasyAccount account : accounts.findAllByActiveTrueAndDirectionOrderBySortOrderAsc(direction(txn))) {
      if (choices.size() >= 3) break;
      if (account.getCode().endsWith("_OTHER") || LABELS.containsKey(account.getCode())) choices.add(choice(account));
    }
    if (txn.getDirection() == EasyTxnDirection.EXPENSE) choices.add(new Choice(PRIVATE, "개인 사용(장부 제외)"));
    return new Question(txn.getTxnId(), txn.getOccurredOn(), txn.getAmount(), maskedLabel(txn), duplicate,
        canRemember(txn), duplicate ? "이미 장부에 적힌 거래와 같은 건가요?"
            : FIXED_AMOUNT.equals(txn.getLedgerQuestion()) ? "고정 지출과 금액이 달라요. 이 금액이 맞나요?" : "어떤 거래인가요?",
        List.copyOf(choices),
        suggested, reason, txn.getDirection(), direction(txn), transfer(txn), txn.getOccurredOn().getDayOfWeek().getValue());
  }

  private static String maskedLabel(EasyTransaction txn) {
    return maskedLabel(transfer(txn) ? "이체 상대" : "거래처",txn.getCounterparty());
  }

  private static String maskedLabel(String prefix, String value) {
    String name = Objects.toString(value,"").strip();
    if (name.length() < 2 || !Character.isLetter(name.codePointAt(0))) return prefix + " ○○";
    return prefix + " " + name.substring(0,name.offsetByCodePoints(0,1)) + "○○";
  }

  private static boolean canRemember(EasyTransaction txn) {
    return txn.getLedgerMerchantKey() != null && !txn.isReversal();
  }

  private static Choice choice(EasyAccount account) {
    return new Choice(account.getCode(), LABELS.getOrDefault(account.getCode(), account.getName()));
  }

  private void remember(Long bid, EasyTxnDirection direction, String key, EasyAccount account, boolean privateUse) {
    var rule = rules.findByBusinessIdAndDirectionAndMerchantKey(bid, direction, key)
        .orElseGet(() -> new EasyLedgerMerchantRule(bid, direction, key));
    rule.select(account, privateUse);
    rules.save(rule);
  }

  private void post(EasyTransaction txn, EasyAccount account, String basis) {
    String before = txn.getTaxClassification() == EasyTaxClassification.REVIEW_REQUIRED ? EasyTxnSnapshot.of(txn) : null;
    if (before != null) txn.assignTaxClassification(null);
    txn.settleLedgerQuestion(account, basis);
    if (before != null) {
      correctionService.record(txn.getBusiness(), txn, "TAX_CLASS", before, EasyTxnSnapshot.of(txn),
          basis == null ? "owner" : "autopilot");
    }
    journal.repost(txn);
  }

  private void exclude(EasyTransaction txn, String basis) {
    String before = EasyTxnSnapshot.of(txn);
    txn.assignTaxClassification(txn.getDirection() == EasyTxnDirection.INCOME
        ? EasyTaxClassification.NOT_INCOME : EasyTaxClassification.NOT_EXPENSE);
    txn.settleLedgerQuestion(null, basis);
    correctionService.record(txn.getBusiness(), txn, "TAX_CLASS", before, EasyTxnSnapshot.of(txn),
        basis == null ? "owner" : "autopilot");
    journal.repost(txn);
  }

  private static boolean excluded(EasyTransaction txn) {
    return txn.getTaxClassification() != null && txn.getTaxClassification().excludesProfit(txn.getDirection());
  }

  static boolean eligible(EasyTransaction txn, EasyAccount account) {
    return account != null && account.isActive() && account.getDirection() == direction(txn);
  }

  private static EasyAccountDirection direction(EasyTransaction txn) {
    if (txn.isReversal()) {
      return txn.getAccount() != null && txn.getAccount().getDirection() == EasyAccountDirection.INCOME
          ? EasyAccountDirection.INCOME : EasyAccountDirection.EXPENSE;
    }
    return EasyAccountDirection.valueOf(txn.getDirection().name());
  }

  static String merchantKey(String merchant) {
    if (merchant == null || merchant.isBlank()) return null;
    String normalized = Normalizer.normalize(merchant, Normalizer.Form.NFKC).strip()
        .replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
          .digest(normalized.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
