package f2r.tutor_solution.private_tutor_solution_back.domain.user.kakao;

/** 간편 로그인(구글·카카오·네이버·앱) 유지 기간: 1년(원장 2026-12-16: 보안보다 편의, 매번 로그인시키지 않는다). */
public final class SocialLoginTtl {
  public static final long SECONDS = 365L * 24 * 60 * 60;

  private SocialLoginTtl() {}
}
