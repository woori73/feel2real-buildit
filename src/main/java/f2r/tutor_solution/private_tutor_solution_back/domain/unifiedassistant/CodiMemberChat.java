package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 카페 감사회원의 코디 대화 규칙(원장 지시 2026-12-22): 정한 날부터 하이쿠로 답하고, 답은 주로 회원이 쓰는 AI 비서에
 * 지피지기를 연결해 얻도록 안내한다.
 */
@Component
class CodiMemberChat {
  static final String CONNECT = "\n\n쓰시는 AI 비서(뮤즈·제미나이 등)에 지피지기를 연결하면 그 비서에게 바로 물어볼 수 있어요."
      + " 위의 「내 AI 비서에 F2R 지피지기 연결하기」에서 시작하세요.";
  private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
  private final CodiMemberGate gate;
  private final CodiMessages claude;
  private final LocalDate haikuFrom;

  /** haikuFrom: 하이쿠로 답하기 시작하는 한국 날짜. 비우면 원장 코디와 같은 자리를 쓴다. */
  CodiMemberChat(CodiMemberGate gate, CodiMessages claude,
      @Value("${buildit.codi-app.member-haiku-from:}") String haikuFrom) {
    this.gate = gate;
    this.claude = claude;
    this.haikuFrom = haikuFrom == null || haikuFrom.isBlank() ? null : LocalDate.parse(haikuFrom.strip());
  }

  /** 이 턴을 하이쿠로 답하는가. 하이쿠를 부를 열쇠가 없으면 지금 자리로 답해 대화가 끊기지 않게 한다. */
  boolean haiku(AuthenticatedPrincipal p, Instant now) {
    return haikuFrom != null && !now.atZone(SEOUL).toLocalDate().isBefore(haikuFrom) && claude.available() && gate.allows(p);
  }

  /** 새 대화의 첫 답 아래에만 붙는 연결 안내. */
  String connectNote(AuthenticatedPrincipal p, boolean firstAnswer) {
    return firstAnswer && gate.allows(p) ? CONNECT : "";
  }
}
