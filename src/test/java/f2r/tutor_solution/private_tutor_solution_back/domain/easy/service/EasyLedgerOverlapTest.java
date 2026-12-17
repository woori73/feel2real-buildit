package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.CollectionParsedRow;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyEvidenceType;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTransaction;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTxnDirection;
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

  @Test
  @DisplayName("given 장부 카드 거래 when 승인번호가 있는 행이나 은행 행 then 느슨하게 맞추지 않는다")
  void approvalAndBankRowsAreStrictOnly() {
    // given
    var overlap = EasyLedgerOverlap.of(List.of(cardTxn(1, EasyTxnDirection.INCOME, 300_000, false)), Set.of());

    // when
    boolean withApproval = overlap.consume(BIZ, row("CARD_SALES", "9999", "INCOME", 300_000, "롯데", "카드"));
    boolean bank = overlap.consume(BIZ, row("BANK_ACCOUNT", null, "INCOME", 300_000, "롯데", "카드"));

    // then
    assertThat(withApproval).isFalse();
    assertThat(bank).isFalse();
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

  private static EasyTransaction hometaxTxn(long id, long amount) {
    EasyTransaction txn = cardTxn(id, EasyTxnDirection.EXPENSE, amount, false);
    when(txn.getPayMethod()).thenReturn(EasySiteCollectionService.HOMETAX_CARD_PAY_METHOD);
    return txn;
  }

  @Test
  @DisplayName("given 장부에 홈택스 사본 1건 when 카드사 사용 행 2건 then 첫 행만 그 사본 id를 받는다(건수 기준)")
  void cardCompanyRowTakesHometaxCopyOnce() {
    // given
    var overlap = EasyLedgerOverlap.of(List.of(hometaxTxn(5, 33_000)), Set.of());

    // when
    Long first = overlap.takeHometaxCopy(row("CARD_PURCHASE", "1111", "EXPENSE", 33_000, "가나문구", "카드"));
    Long second = overlap.takeHometaxCopy(row("CARD_PURCHASE", "1112", "EXPENSE", 33_000, "가나문구", "카드"));

    // then
    assertThat(first).isEqualTo(5L);
    assertThat(second).isNull();
  }

  @Test
  @DisplayName("given 장부에 홈택스 사본 when 홈택스 행·카드매출 행·다른 금액 then 사본을 바꾸지 않는다")
  void onlyCardCompanyPurchaseRowsReplaceHometaxCopy() {
    // given
    var overlap = EasyLedgerOverlap.of(List.of(hometaxTxn(5, 33_000)), Set.of());

    // when / then
    assertThat(overlap.takeHometaxCopy(row("CARD_PURCHASE", null, "EXPENSE", 33_000, "가나문구",
        EasySiteCollectionService.HOMETAX_CARD_PAY_METHOD))).isNull();
    assertThat(overlap.takeHometaxCopy(row("CARD_SALES", "1", "EXPENSE", 33_000, "가나문구", "카드"))).isNull();
    assertThat(overlap.takeHometaxCopy(row("CARD_PURCHASE", "1", "EXPENSE", 34_000, "가나문구", "카드"))).isNull();
    assertThat(EasyLedgerOverlap.isHometaxCopy(hometaxTxn(6, 1))).isTrue();
    assertThat(EasyLedgerOverlap.isHometaxCopy(cardTxn(7, EasyTxnDirection.EXPENSE, 1, false))).isFalse();
  }
}
