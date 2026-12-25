package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * 카페 감사회원의 코디 대화 규칙(원장 지시 2026-12-22): 정한 날부터 하이쿠로 답하고, 답은 주로 회원이 쓰는 AI 비서에
 * 지피지기를 연결해 얻도록 안내한다.
 */
@Component
class CodiMemberChat {
  static final String CONNECT = "\n\n쓰시는 AI 비서(뮤즈·제미나이 등)에 지피지기를 연결하면 그 비서에게 바로 물어볼 수 있어요."
      + " 「처음 화면」의 「AI 비서 연결·설치」에서 시작하세요.";
  private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
  private final CodiMemberGate gate;
  private final CodiMessages claude;
  private final LocalDate haikuFrom;
  private final int dailyLimit;
  private final JdbcTemplate db;

  /** haikuFrom: 하이쿠로 답하기 시작하는 한국 날짜. 비우면 원장 코디와 같은 자리를 쓴다. */
  CodiMemberChat(CodiMemberGate gate, CodiMessages claude,
      @Value("${buildit.codi-app.member-haiku-from:}") String haikuFrom,
      @Value("${buildit.codi-app.member-daily-limit:30}") int dailyLimit, JdbcTemplate db) {
    this.gate = gate;
    this.claude = claude;
    this.haikuFrom = haikuFrom == null || haikuFrom.isBlank() ? null : LocalDate.parse(haikuFrom.strip());
    this.dailyLimit = dailyLimit;
    this.db = db;
  }

  /** 이 턴을 하이쿠로 답하는가. 하이쿠를 부를 열쇠가 없으면 지금 자리로 답해 대화가 끊기지 않게 한다. */
  boolean haiku(AuthenticatedPrincipal p, Instant now) {
    return haikuFrom != null && claude.available() && gate.allows(p)
        && (!now.atZone(SEOUL).toLocalDate().isBefore(haikuFrom) || gate.preview(p));
  }

  /** 오늘(한국 날짜) 앱에서 글과 말로 받은 답을 합쳐 하루 횟수를 채운 회원이면 안내와 함께 멈춘다. 모델을 부르기 전에 본다. 원장·강사는 세지 않는다. */
  void checkDaily(AuthenticatedPrincipal p, Instant now) {
    if (!gate.allows(p) || gate.preview(p)) return;
    Integer used = db.queryForObject("SELECT COUNT(*) FROM codi_agent_turns t JOIN codi_agent_rooms r ON r.id=t.room_id"
            + " WHERE r.owner_id=? AND t.created_at>=? AND t.model IS NOT NULL", Integer.class, p.userId(),
        Timestamp.from(now.atZone(SEOUL).toLocalDate().atStartOfDay(SEOUL).toInstant()));
    if (used != null && used >= dailyLimit) throw new DailyFull(dailyLimit);
  }

  /** 하루 횟수를 다 쓴 회원에게 보이는 안내. */
  static final class DailyFull extends ResponseStatusException {
    DailyFull(int limit) {
      super(HttpStatus.TOO_MANY_REQUESTS, "오늘 질문 " + limit + "번을 다 썼어요. 내일 다시 물어봐 주세요."
          + " 지피지기를 연결한 뮤즈·챗지피티·제미나이·클로드에서는 오늘도 계속 물어볼 수 있어요.");
    }
  }

  /** 새 대화의 첫 답 아래에만 붙는 연결 안내. */
  String connectNote(AuthenticatedPrincipal p, boolean firstAnswer) {
    return firstAnswer && gate.allows(p) ? CONNECT : "";
  }
}
