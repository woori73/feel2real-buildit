package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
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

  public record Choice(String choice, String label) {}

  public record Question(Long txnId, LocalDate date, long amount, String merchant,
                         boolean duplicate, boolean canRemember, String message, List<Choice> choices) {}

  public record Answer(Long txnId, String choice, boolean remember) {}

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
    if (journal.periodClosed(bid, txn.getOccurredOn())) {
      txn.askLedgerQuestion("PERIOD_CLOSED");
      return;
    }
    if (unresolvedSource) {
      txn.askLedgerQuestion("SOURCE_REVIEW");
      return;
    }
    if (excluded(txn)) return;
    if ((explicit || sourceBasis != null) && eligible(txn, txn.getAccount())) {
      post(txn, txn.getAccount(), sourceBasis);
      return;
    }
    if (key != null && !txn.isReversal()) {
      var rule = rules.findByBusinessIdAndDirectionAndMerchantKey(bid, txn.getDirection(), key);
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
      List<EasyTransaction> prior = txns.ledgerHistory(bid, txn.getDirection(), txn.getTxnId(),
          key, txn.getCounterparty(), EasyJournalStatus.POSTED);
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

  public List<Question> questions(Long bid, LocalDate from, LocalDate to) {
    return txns.findByBusiness_BusinessIdAndLedgerQuestionIsNotNullAndOccurredOnBetweenOrderByOccurredOnAscTxnIdAsc(
        bid, from, to, org.springframework.data.domain.PageRequest.of(0, 100)).stream().map(this::question).toList();
  }

  public List<Answer> validateAnswers(Long bid, List<Answer> answers) {
    if (answers.isEmpty() || answers.size() > 50 || answers.stream().map(Answer::txnId).distinct().count() != answers.size()) {
      throw new IllegalArgumentException("확인할 거래를 중복 없이 1~50건 골라 주세요.");
    }
    for (Answer answer : answers) validate(requirePending(bid, answer.txnId(), false), answer);
    return answers;
  }

  public List<String> answerLabels(Long bid, List<Answer> answers) {
    return answers.stream().map(answer -> {
      Question q = question(requirePending(bid, answer.txnId(), false));
      String label = q.choices().stream().filter(choice -> choice.choice().equals(answer.choice()))
          .map(Choice::label).findFirst().orElseThrow();
      return q.date() + " " + q.merchant() + " " + q.amount() + "원 · " + label
          + (answer.remember() ? " (다음에도 적용)" : "");
    }).toList();
  }

  public String ruleLabel(String choice) {
    return PRIVATE.equals(choice) ? "개인 사용(장부 제외)" : choice(accounts.findByCode(choice).orElseThrow()).label();
  }

  @Transactional
  public void applyAnswers(Long bid, List<Answer> answers) {
    lockBusiness(bid);
    List<EasyTransaction> pending = new ArrayList<>();
    for (Answer answer : answers) {
      EasyTransaction txn = requirePending(bid, answer.txnId(), true);
      validate(txn, answer);
      pending.add(txn);
    }
    for (int i = 0; i < answers.size(); i++) {
      Answer answer = answers.get(i);
      EasyTransaction txn = pending.get(i);
      boolean excluded = PRIVATE.equals(answer.choice()) || SAME.equals(answer.choice());
      EasyAccount account = excluded ? null : accounts.findByCode(answer.choice()).orElseThrow();
      if (excluded) exclude(txn, null);
      else post(txn, account, null);
      if (answer.remember()) remember(bid, txn.getDirection(), txn.getLedgerMerchantKey(), account, excluded);
    }
  }

  public void validateRule(EasyTxnDirection direction, String merchant, String choice, boolean remove) {
    if (merchantKey(merchant) == null || merchant.length() > 100) throw new IllegalArgumentException("거래처 이름을 입력해 주세요.");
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
    if (question(txn).choices().stream().noneMatch(choice -> choice.choice().equals(answer.choice()))) {
      throw new IllegalArgumentException("이 거래에 표시된 답을 골라 주세요.");
    }
    if (answer.remember() && (SAME.equals(answer.choice()) || !canRemember(txn))) {
      throw new IllegalArgumentException("이 답은 다음 거래의 규칙으로 저장할 수 없습니다.");
    }
  }

  private Question question(EasyTransaction txn) {
    boolean duplicate = DUPLICATE.equals(txn.getLedgerQuestion());
    LinkedHashSet<Choice> choices = new LinkedHashSet<>();
    if (duplicate) choices.add(new Choice(SAME, "이미 적어 둔 거래"));
    if (eligible(txn, txn.getAccount())) choices.add(choice(txn.getAccount()));
    for (EasyAccount account : accounts.findAllByActiveTrueAndDirectionOrderBySortOrderAsc(direction(txn))) {
      if (choices.size() >= 3) break;
      if (account.getCode().endsWith("_OTHER") || LABELS.containsKey(account.getCode())) choices.add(choice(account));
    }
    if (txn.getDirection() == EasyTxnDirection.EXPENSE) choices.add(new Choice(PRIVATE, "개인 사용(장부 제외)"));
    return new Question(txn.getTxnId(), txn.getOccurredOn(), txn.getAmount(), txn.getCounterparty(), duplicate,
        canRemember(txn), duplicate ? "이미 장부에 적힌 거래와 같은 건가요?" : "어떤 거래인가요?", List.copyOf(choices));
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
