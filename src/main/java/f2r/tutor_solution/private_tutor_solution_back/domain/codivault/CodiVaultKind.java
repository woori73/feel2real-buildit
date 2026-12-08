package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

/** 금고 항목 종류. */
public enum CodiVaultKind {
  PASSWORD("비밀번호"),
  CARD("카드"),
  CERTIFICATE("공동인증서");

  final String label;

  CodiVaultKind(String label) {
    this.label = label;
  }

  static CodiVaultKind parse(String raw) {
    try {
      return valueOf(raw == null ? "" : raw.strip().toUpperCase());
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("금고 항목 종류는 PASSWORD·CARD·CERTIFICATE 중 하나입니다.");
    }
  }
}
