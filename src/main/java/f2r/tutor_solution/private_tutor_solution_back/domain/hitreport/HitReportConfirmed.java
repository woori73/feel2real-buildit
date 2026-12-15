package f2r.tutor_solution.private_tutor_solution_back.domain.hitreport;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;

/** 적중 리포트가 초안에서 확정으로 바뀌었다(커밋 뒤 {@link HitReportWikiSync}가 받는다). */
public record HitReportConfirmed(Long reportId, AuthenticatedPrincipal actor) {}
