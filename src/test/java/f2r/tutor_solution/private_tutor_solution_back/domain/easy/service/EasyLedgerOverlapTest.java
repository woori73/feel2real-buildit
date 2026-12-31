package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.CollectionParsedRow;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyCollectionRawStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyEvidenceType;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTransaction;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTxnDirection;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyCollectionRawRecordRepository.CollectedOrigin;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 합성 데이터만 쓴다. */
class EasyLedgerOverlapTest {

  private static final Long BIZ = 1L;
  private static final LocalDate DAY = LocalDate.of(2026, 11, 3);

  private static EasyTransaction cardTxn(long id, EasyTxnDirection direction, long amount, boolean reversal) {
    EasyTransaction txn = mock(EasyTransaction.class);
    when(txn.getTxnId()).thenReturn(id);
    when(txn.getOccurredOn()).thenReturn(DAY);
    when(txn.getDirection()).thenReturn(direction);
    when(txn.getAmount()).thenReturn(amount);
    when(txn.getPayMethod()).thenReturn("카드");
    when(txn.getEvidenceType()).thenReturn(EasyEvidenceType.CREDIT_CARD);
    when(txn.getFingerprint()).thenReturn("collected-" + id);
    when(txn.isReversal()).thenReturn(reversal);
    return txn;
  }

  private static CollectionParsedRow row(String dataset, String approvalNo, String direction, long amount,
      String counterparty, String payMethod) {
    String raw = "{\"dataset\":\"" + dataset + "\"" + (approvalNo == null ? "" : ",\"approval_no\":\"" + approvalNo + "\"")
        + "}";
    return new CollectionParsedRow(1, Map.of(), raw, DAY, direction, amount, counterparty, "카드매출", payMethod,
        null, null, null, null, null, null);
  }

  @Test
  @DisplayName("given 장부 카드매출 1건 when 승인번호 없는 카드매출 2건 then 카드사 표기가 달라도 1건만 이미 있음으로 본다")
  void looseCardMatchIsCountBased() {
    // given
    var overlap = EasyLedgerOverlap.of(List.of(cardTxn(1, EasyTxnDirection.INCOME, 300_000, false)), Set.of());

    // when
    boolean first = overlap.consume(BIZ, row("CARD_SALES", null, "INCOME", 300_000, "롯데", "카드"));
    boolean second = overlap.consume(BIZ, row("CARD_SALES", null, "INCOME", 300_000, "롯데", "카드"));

    // then
    assertThat(first).isTrue();
    assertThat(second).isFalse();
  }

  private static CollectedOrigin origin(Long txnId, EasyCollectionRawStatus status, String approvalNo) {
    CollectedOrigin origin = mock(CollectedOrigin.class);
    when(origin.getTxnId()).thenReturn(txnId);
    when(origin.getStatus()).thenReturn(status);
    when(origin.getRawPayload()).thenReturn("{\"dataset\":\"CARD_SALES\",\"date\":\"" + DAY
        + "\",\"direction\":\"IN\",\"amount\":300000,\"approval_no\":\"" + approvalNo + "\"}");
    return origin;
  }

  @Test
  @DisplayName("given 승인번호를 모르는 장부 카드매출 1건 when 승인번호가 있는 같은 날·금액 2건 then 1건만 이미 있음으로 본다")
  void approvalRowMatchesUnknownApprovalByCount() {
    // given
    var overlap = EasyLedgerOverlap.of(List.of(cardTxn(1, EasyTxnDirection.INCOME, 300_000, false)), Set.of());

    // when
    boolean bank = overlap.consume(BIZ, row("BANK_ACCOUNT", null, "INCOME", 300_000, "롯데", "카드"));
    boolean first = overlap.consume(BIZ, row("CARD_SALES", "9999", "INCOME", 300_000, "롯데", "카드"));
    boolean second = overlap.consume(BIZ, row("CARD_SALES", "8888", "INCOME", 300_000, "롯데", "카드"));

    // then
    assertThat(bank).isFalse();
    assertThat(first).isTrue();
    assertThat(second).isFalse();
  }

  @Test
  @DisplayName("given 승인번호를 아는 장부 거래 when 같은 날·금액 카드 행 then 승인번호가 같을 때만 이미 있음으로 본다")
  void knownApprovalMatchesOnlySameApproval() {
    // given
    var overlap = EasyLedgerOverlap.of(List.of(cardTxn(1, EasyTxnDirection.INCOME, 300_000, false)), Set.of(),
        List.of(origin(1L, EasyCollectionRawStatus.LEDGER_SAVED, "1111")));

    // when
    boolean other = overlap.consume(BIZ, row("CARD_SALES", "2222", "INCOME", 300_000, "롯데", "카드"));
    boolean same = overlap.consume(BIZ, row("CARD_SALES", "1111", "INCOME", 300_000, "롯데", "카드"));

    // then
    assertThat(other).isFalse();
    assertThat(same).isTrue();
  }

  @Test
  @DisplayName("given 전에 승인번호 1111로 맞춰 뺀 장부 거래 when 다음 수집에 2222가 옴 then 새 거래로 남긴다")
  void excludedOriginClaimsTheLedgerEntry() {
    // given
    var overlap = EasyLedgerOverlap.of(List.of(cardTxn(1, EasyTxnDirection.INCOME, 300_000, false)), Set.of(),
        List.of(origin(null, EasyCollectionRawStatus.LEDGER_DUPLICATE_EXCLUDED, "1111")));

    // when
    boolean later = overlap.consume(BIZ, row("CARD_SALES", "2222", "INCOME", 300_000, "롯데", "카드"));
    boolean again = overlap.consume(BIZ, row("CARD_SALES", "1111", "INCOME", 300_000, "롯데", "카드"));

    // then
    assertThat(later).isFalse();
    assertThat(again).isTrue();
  }

  @Test
  @DisplayName("given 연결 안 된 매출 취소(EXPENSE) when 승인번호로 원거래와 연결된 취소 행(INCOME) then 이미 있음으로 본다")
  void linkedCancelRowMatchesUnlinkedCancel() {
    // given
    var overlap = EasyLedgerOverlap.of(List.of(cardTxn(1, EasyTxnDirection.EXPENSE, 100, false)), Set.of());
    String raw = "{\"dataset\":\"CARD_SALES\",\"approval_no\":\"9999\",\"original_external_id\":\"MS:x#1\"}";
    var cancel = new CollectionParsedRow(1, Map.of(), raw, DAY, "INCOME", 100L, "비씨", "카드매출", "카드",
        null, null, null, null, null, null);

    // when
    boolean matched = overlap.consume(BIZ, cancel);

    // then
    assertThat(matched).isTrue();
  }

  @Test
  @DisplayName("given 직접 입력으로 제외할 장부 거래 when 같은 날·금액 카드 행 then 이미 있음으로 보지 않는다")
  void skippedTxnIsNotMatched() {
    // given
    var overlap = EasyLedgerOverlap.of(List.of(cardTxn(7, EasyTxnDirection.INCOME, 300_000, false)), Set.of(7L));

    // when
    boolean matched = overlap.consume(BIZ, row("CARD_SALES", null, "INCOME", 300_000, "롯데", "카드"));

    // then
    assertThat(matched).isFalse();
  }

  @Test
  @DisplayName("given 원거래와 연결된 매출 취소(역분개, INCOME) when 승인번호 없이 매출 취소 행(EXPENSE) then 이미 있음으로 본다")
  void linkedReversalMatchesUnlinkedCancelDirection() {
    // given
    var overlap = EasyLedgerOverlap.of(List.of(cardTxn(3, EasyTxnDirection.INCOME, 50_000, true)), Set.of());

    // when
    boolean sameDirection = overlap.consume(BIZ, row("CARD_SALES", null, "INCOME", 50_000, "롯데", "카드"));
    boolean cancel = overlap.consume(BIZ, row("CARD_SALES", null, "EXPENSE", 50_000, "롯데", "카드"));

    // then
    assertThat(sameDirection).isFalse();
    assertThat(cancel).isTrue();
  }

  @Test
  @DisplayName("given 장부 거래와 fingerprint가 같은 행 when 맞춤 then 그 거래는 느슨한 맞춤에 다시 쓰이지 않는다")
  void strictMatchUsesUpTheSameTxn() {
    // given
    EasyTransaction txn = cardTxn(5, EasyTxnDirection.INCOME, 300_000, false);
    CollectionParsedRow exact = row("CARD_SALES", null, "INCOME", 300_000, "롯데카드", "카드");
    when(txn.getFingerprint()).thenReturn(EasyFingerprint.of(BIZ, DAY, "INCOME", 300_000, "롯데카드", "카드매출", "카드"));
    var overlap = EasyLedgerOverlap.of(List.of(txn), Set.of());

    // when
    boolean first = overlap.consume(BIZ, exact);
    boolean second = overlap.consume(BIZ, row("CARD_SALES", null, "INCOME", 300_000, "롯데", "카드"));

    // then
    assertThat(first).isTrue();
    assertThat(second).isFalse();
  }
}
