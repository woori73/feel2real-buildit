package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.CollectionParsedRow;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyEvidenceType;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTransaction;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTxnDirection;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * 수집 행이 이미 장부에 있는 거래인지 건수 기준으로 판정한다(장부 거래 한 건은 수집 행 한 건만 지운다).
 *
 * <p>① 내용 fingerprint가 같은 장부 거래. ② 승인번호 없이 다시 보낸 카드 매출·사용 행은 카드사 이름·적요 표기가
 * 달라도(「롯데카드」↔「롯데」) 같은 날·같은 방향·같은 금액의 카드 거래와 맞춘다. 승인번호가 있는 카드 행과 은행 행은
 * ①만 쓴다.
 *
 * <p>③ 홈택스 사업용 신용카드 행(결제수단 {@link EasySiteCollectionService#HOMETAX_CARD_PAY_METHOD})은 카드사 자료의 사본이다. 카드사
 * 행이 나중에 오면 카드사 행이 이긴다: {@link #takeHometaxCopy}가 같은 날·같은 방향·같은 금액의 홈택스 장부 거래 한 건을 돌려주고,
 * 저장 단계가 그 거래를 대조용(분개 void + 장부에서 빼기, 원본 행은 보존)으로 바꾼 뒤 카드사 행을 저장한다. 순서와 상관없이 비용은 한 번만
 * 잡힌다.
 */
final class EasyLedgerOverlap {

  private static final Set<String> CARD_DATASETS = Set.of("CARD_SALES", "CARD_PURCHASE");

  private static final class Entry {
    boolean used;
    Long txnId;
  }

  private final Map<String, Deque<Entry>> byFingerprint = new HashMap<>();
  private final Map<String, Deque<Entry>> cardByDay = new HashMap<>();
  private final Map<String, Deque<Entry>> hometaxByDay = new HashMap<>();

  /**
   * @param ledger 같은 사업체의 장부 거래
   * @param skipTxnIds 직접 입력이라 같은 원본으로 단정하지 않을 거래 id
   */
  static EasyLedgerOverlap of(Collection<EasyTransaction> ledger, Set<Long> skipTxnIds) {
    EasyLedgerOverlap overlap = new EasyLedgerOverlap();
    for (EasyTransaction txn : ledger) {
      if (skipTxnIds.contains(txn.getTxnId())) {
        continue;
      }
      Entry entry = new Entry();
      if (txn.getFingerprint() != null) {
        overlap.byFingerprint.computeIfAbsent(txn.getFingerprint(), k -> new ArrayDeque<>()).add(entry);
      }
      if (isCard(txn) && txn.getDirection() != null) {
        // 연결된 취소(역분개)는 원거래 방향으로 저장돼 있다. 승인번호 없이 다시 오면 반대 방향 행이 된다.
        EasyTxnDirection direction = txn.isReversal() ? opposite(txn.getDirection()) : txn.getDirection();
        overlap.cardByDay.computeIfAbsent(dayKey(txn.getOccurredOn(), direction.name(), txn.getAmount()),
            k -> new ArrayDeque<>()).add(entry);
        if (isHometaxCopy(txn)) {
          entry.txnId = txn.getTxnId();
          overlap.hometaxByDay.computeIfAbsent(dayKey(txn.getOccurredOn(), direction.name(), txn.getAmount()),
              k -> new ArrayDeque<>()).add(entry);
        }
      }
    }
    return overlap;
  }

  /** 이미 장부에 있으면 그 장부 거래 한 건을 사용 처리하고 true. */
  boolean consume(Long businessId, CollectionParsedRow row) {
    String fingerprint = EasyFingerprint.of(businessId, row.occurredOn(), row.direction(),
        row.amount(), row.counterparty(), row.description(), row.payMethod());
    if (take(byFingerprint.get(fingerprint))) {
      return true;
    }
    return isLooseCardRow(row)
        && take(cardByDay.get(dayKey(row.occurredOn(), row.direction(), row.amount())));
  }

  /**
   * 장부에 없던 카드사 사용 행이 들어올 때, 먼저 들어와 있던 홈택스 사업용 신용카드 거래(같은 날·같은 방향·같은 금액) 한 건의 id. 없으면
   * null. 돌려준 거래는 사용 처리되어 다른 행과 다시 맞추지 않는다.
   */
  Long takeHometaxCopy(CollectionParsedRow row) {
    if (!"CARD_PURCHASE".equals(EasyCollectionRawJson.text(row.rawJson(), "dataset"))
        || EasySiteCollectionService.HOMETAX_CARD_PAY_METHOD.equals(row.payMethod())) {
      return null;
    }
    String direction = row.direction();
    if (EasyCollectionRawJson.text(row.rawJson(), "original_external_id") != null && direction != null) {
      // 원거래와 연결된 취소는 원거래 방향(역분개)으로 오지만, 홈택스 취소는 연결 없이 반대 방향으로 저장돼 있다.
      direction = "EXPENSE".equalsIgnoreCase(direction.trim()) ? "INCOME" : "EXPENSE";
    }
    Deque<Entry> entries = hometaxByDay.get(dayKey(row.occurredOn(), direction, row.amount()));
    if (entries == null) {
      return null;
    }
    for (Entry entry : entries) {
      if (!entry.used) {
        entry.used = true;
        return entry.txnId;
      }
    }
    return null;
  }

  static boolean isHometaxCopy(EasyTransaction txn) {
    return EasySiteCollectionService.HOMETAX_CARD_PAY_METHOD.equals(txn.getPayMethod());
  }

  /** 승인번호 없는 카드 매출·사용 행만 느슨하게 맞춘다. */
  static boolean isLooseCardRow(CollectionParsedRow row) {
    String dataset = EasyCollectionRawJson.text(row.rawJson(), "dataset");
    return dataset != null && CARD_DATASETS.contains(dataset)
        && EasyCollectionRawJson.text(row.rawJson(), "approval_no") == null
        && EasyCollectionRawJson.text(row.rawJson(), "original_external_id") == null;
  }

  private static boolean take(Deque<Entry> entries) {
    if (entries == null) {
      return false;
    }
    for (Entry entry : entries) {
      if (!entry.used) {
        entry.used = true;
        return true;
      }
    }
    return false;
  }

  private static boolean isCard(EasyTransaction txn) {
    return txn.getEvidenceType() == EasyEvidenceType.CREDIT_CARD
        || (txn.getPayMethod() != null && txn.getPayMethod().contains("카드"));
  }

  private static EasyTxnDirection opposite(EasyTxnDirection direction) {
    return direction == EasyTxnDirection.INCOME ? EasyTxnDirection.EXPENSE : EasyTxnDirection.INCOME;
  }

  private static String dayKey(LocalDate day, String direction, Long amount) {
    return day + "|" + (direction == null ? "" : direction.trim().toUpperCase()) + "|" + amount;
  }
}
