package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.CollectionParsedRow;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyCollectionRawStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyEvidenceType;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTransaction;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTxnDirection;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyCollectionRawRecordRepository.CollectedOrigin;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 수집 행이 이미 장부에 있는 거래인지 건수 기준으로 판정한다(장부 거래 한 건은 수집 행 한 건만 지운다).
 *
 * <p>① 내용 fingerprint가 같은 장부 거래. ② 승인번호 없이 다시 보낸 카드 매출·사용 행은 카드사 이름·적요 표기가
 * 달라도(「롯데카드」↔「롯데」) 같은 날·같은 방향·같은 금액의 카드 거래와 맞춘다. ③ 승인번호가 있는 카드 행은 같은
 * 날·방향·금액이면서 승인번호가 같거나, 승인번호를 모르는 장부 카드 거래와 맞춘다. 승인번호가 다른 거래는 서로 다른
 * 거래로 둔다. 은행 행은 ①만 쓴다.
 */
final class EasyLedgerOverlap {

  private static final Set<String> CARD_DATASETS = Set.of("CARD_SALES", "CARD_PURCHASE");

  private static final class Entry {
    boolean used;
    /** 장부 거래의 승인번호. 모르면 null. */
    String approvalNo;
  }

  private final Map<String, Deque<Entry>> byFingerprint = new HashMap<>();
  private final Map<String, Deque<Entry>> cardByDay = new HashMap<>();

  /**
   * @param ledger 같은 사업체의 장부 거래
   * @param skipTxnIds 직접 입력이라 같은 원본으로 단정하지 않을 거래 id
   */
  static EasyLedgerOverlap of(Collection<EasyTransaction> ledger, Set<Long> skipTxnIds) {
    return of(ledger, skipTxnIds, List.of());
  }

  /** @param origins 같은 기간에 받아 둔 원본. 장부 거래의 승인번호를 여기서 안다. */
  static EasyLedgerOverlap of(Collection<EasyTransaction> ledger, Set<Long> skipTxnIds,
      List<CollectedOrigin> origins) {
    Map<Long, String> approvalByTxn = new HashMap<>();
    for (CollectedOrigin origin : origins) {
      String approvalNo = EasyCollectionRawJson.text(origin.getRawPayload(), "approval_no");
      if (origin.getTxnId() != null && approvalNo != null) {
        approvalByTxn.put(origin.getTxnId(), approvalNo);
      }
    }
    EasyLedgerOverlap overlap = new EasyLedgerOverlap();
    for (EasyTransaction txn : ledger) {
      if (skipTxnIds.contains(txn.getTxnId())) {
        continue;
      }
      Entry entry = new Entry();
      entry.approvalNo = approvalByTxn.get(txn.getTxnId());
      if (txn.getFingerprint() != null) {
        overlap.byFingerprint.computeIfAbsent(txn.getFingerprint(), k -> new ArrayDeque<>()).add(entry);
      }
      if (isCard(txn) && txn.getDirection() != null) {
        // 연결된 취소(역분개)는 원거래 방향으로 저장돼 있다. 승인번호 없이 다시 오면 반대 방향 행이 된다.
        EasyTxnDirection direction = txn.isReversal() ? opposite(txn.getDirection()) : txn.getDirection();
        overlap.cardByDay.computeIfAbsent(dayKey(txn.getOccurredOn(), direction.name(), txn.getAmount()),
            k -> new ArrayDeque<>()).add(entry);
      }
    }
    origins.forEach(overlap::claim);
    return overlap;
  }

  /** 전에 「이미 장부에 있음」으로 뺀 원본의 승인번호를 그 장부 거래에 붙여, 다른 승인번호가 또 맞지 않게 한다. */
  private void claim(CollectedOrigin origin) {
    String raw = origin.getRawPayload();
    String approvalNo = EasyCollectionRawJson.text(raw, "approval_no");
    if (origin.getStatus() != EasyCollectionRawStatus.LEDGER_DUPLICATE_EXCLUDED || approvalNo == null) {
      return;
    }
    String direction = "IN".equals(EasyCollectionRawJson.text(raw, "direction")) ? "INCOME" : "EXPENSE";
    Deque<Entry> entries = cardByDay.get(EasyCollectionRawJson.text(raw, "date") + "|" + direction + "|"
        + EasyCollectionRawJson.text(raw, "amount"));
    if (entries == null || entries.stream().anyMatch(entry -> approvalNo.equals(entry.approvalNo))) {
      return;
    }
    entries.stream().filter(entry -> entry.approvalNo == null).findFirst()
        .ifPresent(entry -> entry.approvalNo = approvalNo);
  }

  /** 이미 장부에 있으면 그 장부 거래 한 건을 사용 처리하고 true. */
  boolean consume(Long businessId, CollectionParsedRow row) {
    String fingerprint = EasyFingerprint.of(businessId, row.occurredOn(), row.direction(),
        row.amount(), row.counterparty(), row.description(), row.payMethod());
    if (take(byFingerprint.get(fingerprint))) {
      return true;
    }
    if (isLooseCardRow(row)) {
      return take(cardByDay.get(dayKey(row.occurredOn(), row.direction(), row.amount())));
    }
    String approvalNo = EasyCollectionRawJson.text(row.rawJson(), "approval_no");
    return isCardDataset(row) && approvalNo != null && takeApproved(row, approvalNo);
  }

  /** 승인번호가 같은 장부 거래를 먼저, 없으면 승인번호를 모르는 장부 거래 한 건을 쓴다. */
  private boolean takeApproved(CollectionParsedRow row, String approvalNo) {
    // 원거래와 연결된 취소 행은 원거래 방향으로 온다. 장부 쪽 열쇠는 취소 방향이라 뒤집어 맞춘다.
    boolean linkedCancel = EasyCollectionRawJson.text(row.rawJson(), "original_external_id") != null;
    String direction = linkedCancel ? opposite(EasyTxnDirection.valueOf(row.direction())).name() : row.direction();
    Deque<Entry> entries = cardByDay.get(dayKey(row.occurredOn(), direction, row.amount()));
    if (entries == null) {
      return false;
    }
    Entry match = null;
    for (Entry entry : entries) {
      if (entry.used) {
        continue;
      }
      if (approvalNo.equals(entry.approvalNo)) {
        match = entry;
        break;
      }
      if (match == null && entry.approvalNo == null) {
        match = entry;
      }
    }
    if (match == null) {
      return false;
    }
    match.used = true;
    return true;
  }

  /** 승인번호 없는 카드 매출·사용 행만 느슨하게 맞춘다. */
  static boolean isLooseCardRow(CollectionParsedRow row) {
    return isCardDataset(row)
        && EasyCollectionRawJson.text(row.rawJson(), "approval_no") == null
        && EasyCollectionRawJson.text(row.rawJson(), "original_external_id") == null;
  }

  private static boolean isCardDataset(CollectionParsedRow row) {
    String dataset = EasyCollectionRawJson.text(row.rawJson(), "dataset");
    return dataset != null && CARD_DATASETS.contains(dataset);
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
