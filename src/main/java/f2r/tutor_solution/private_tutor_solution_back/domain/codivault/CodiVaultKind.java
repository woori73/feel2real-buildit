package f2r.tutor_solution.private_tutor_solution_back.domain.codivault;

/** 금고 항목 종류. */
public enum CodiVaultKind {
  PASSWORD("비밀번호"),
  LG_PAT("LG 청소기"),
  CARD("카드"),
  CERTIFICATE("공동인증서"),
  /** 「내 정보」: 원장·학원 정보(이름·휴대폰·주소·사업자번호·배송지 등). 칸마다 한 항목, 배송지는 여러 개. */
  PROFILE("내 정보"),
  /** 사이트 로그인 유지: 워커가 넘긴 쿠키·스토리지 상태. 사이트마다 한 항목, 최대 90일. */
  SESSION("로그인 유지");

  final String label;

  CodiVaultKind(String label) {
    this.label = label;
  }

  static CodiVaultKind parse(String raw) {
    try {
      return valueOf(raw == null ? "" : raw.strip().toUpperCase());
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("금고 항목 종류는 PASSWORD·CARD·CERTIFICATE·PROFILE·SESSION 중 하나입니다.");
    }
  }
}
