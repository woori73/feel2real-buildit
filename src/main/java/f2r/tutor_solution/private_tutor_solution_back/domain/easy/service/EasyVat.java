package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyAccountDirection;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyEvidenceType;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTaxClassification;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyTransaction;
import java.math.BigInteger;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 일반과세 사업자의 거래 한 건에서 부가세를 나누는 규칙. 모르는 매입 부가세는 추측하지 않고 0으로 두고 확인 이유를 남긴다.
 *
 * <p>근거: 부가가치세법 제26조(면세)·제37~40조(납부세액·매입세액 공제·불공제·공통매입세액 안분)·제46조제3항, 시행령 제81조·제88조제5항.
 * 공제 기준은 공개 계산기 korean-tax-calc-mcp(MIT, Copyright (c) 2026 Upstage)와 대조했고,
 * 카드 공제가 안 되는 업종 이름은 kr-vat-efile(MIT)의 목록을 참고했다.
 */
public final class EasyVat {

  static final String PAID = "VAT_PAID";
  static final String RECEIVED = "VAT_RECEIVED";

  static final String SALE_ESTIMATED = "매출 부가세를 금액의 11분의 1로 어림했습니다. 면세 매출이나 지원금이면 0원입니다.";
  static final String VAT_UNKNOWN = "영수증의 부가세를 몰라 공제에 넣지 않았습니다.";
  static final String VAT_WRONG = "적힌 부가세가 금액의 11분의 1보다 커서 쓰지 않았습니다.";
  static final String EVIDENCE_UNKNOWN = "세금계산서·카드·현금영수증 가운데 무엇을 받았는지 몰라 공제에 넣지 않았습니다.";
  static final String CARD_NOT_ALLOWED = "교통·입장권·미용처럼 카드로 내도 공제가 안 되는 곳으로 보여 넣지 않았습니다.";
  static final String CAR = "승용차 기름값이면 공제가 안 되어 넣지 않았습니다.";

  private static final Set<String> EXEMPT_SALES = Set.of("INCOME_TUITION", "INCOME_BOOKS");
  private static final Set<String> NO_DEDUCTION = Set.of("EXPENSE_ENTERTAIN", "EXPENSE_CONGRATULATION", "EXPENSE_SALARY",
      "EXPENSE_INSURANCE", "EXPENSE_INTEREST", "EXPENSE_TAX");
  private static final Set<EasyEvidenceType> DEDUCTIBLE = Set.of(EasyEvidenceType.TAX_INVOICE,
      EasyEvidenceType.CREDIT_CARD, EasyEvidenceType.CASH_RECEIPT);
  private static final Pattern NO_CARD_CREDIT = Pattern.compile("택시|카카오 ?t(?![a-z])|우버|ktx|(?<!전세)버스|지하철|교통공사|철도|코레일|korail|\\bsrt\\b"
      + "|티머니|캐시비|항공|에어부산|에어서울|터미널|시네마|cgv|메가박스|극장|입장권|목욕|사우나|찜질|이발|이용원|미용|헤어|네일",
      Pattern.CASE_INSENSITIVE);
  private static final Pattern FUEL = Pattern.compile("주유|충전소|오일뱅크|칼텍스|에쓰오일|s-?oil|sk에너지", Pattern.CASE_INSENSITIVE);

  private EasyVat() {}

  /** 나눈 부가세와, 사람이 확인해야 하면 그 이유(없으면 null). */
  public record Split(long vat, String check) {}

  public static Split of(EasyTransaction txn) {
    var account = txn.getAccount();
    if (account == null || txn.getAmount() <= 0) return new Split(0, null);
    Long known = txn.getVatAmount();
    long max = Math.round(txn.getAmount() / 11.0);
    boolean wrong = known != null && known > max + 1;
    if (account.getDirection() == EasyAccountDirection.INCOME) {
      if (known != null && !wrong) return new Split(known, null);
      if (wrong) return new Split(max, VAT_WRONG);
      return EXEMPT_SALES.contains(account.getCode()) ? new Split(0, null) : new Split(max, SALE_ESTIMATED);
    }
    if (account.getDirection() != EasyAccountDirection.EXPENSE || NO_DEDUCTION.contains(account.getCode())
        || txn.getTaxClassification() == EasyTaxClassification.NON_DEDUCTIBLE)
      return new Split(0, null);
    var evidence = txn.getEvidenceType();
    if (known != null && known == 0) return new Split(0, null);
    if (evidence == null || (known != null && !DEDUCTIBLE.contains(evidence))) return new Split(0, EVIDENCE_UNKNOWN);
    if (!DEDUCTIBLE.contains(evidence)) return new Split(0, null);
    if (evidence != EasyEvidenceType.TAX_INVOICE && NO_CARD_CREDIT.matcher(txn.getCounterparty()).find())
      return new Split(0, CARD_NOT_ALLOWED);
    if (FUEL.matcher(txn.getCounterparty()).find()) return new Split(0, CAR);
    if (known == null) return new Split(0, VAT_UNKNOWN);
    return wrong ? new Split(0, VAT_WRONG) : new Split(known, null);
  }

  /** 면세 매출도 있을 때 공제받지 못하는 몫(시행령 제81조). 모든 매입을 공통으로 쓴 것으로 본 어림이다. */
  static long exemptShare(long inputTax, long taxableSales, long exemptSales) {
    if (inputTax <= 0 || exemptSales <= 0) return 0;
    if (taxableSales <= 0) return inputTax;
    long total = taxableSales + exemptSales;
    if (inputTax < 50_000 || (exemptSales * 20 < total && inputTax < 5_000_000)) return 0;
    return BigInteger.valueOf(inputTax).multiply(BigInteger.valueOf(exemptSales)).divide(BigInteger.valueOf(total)).longValueExact();
  }
}
