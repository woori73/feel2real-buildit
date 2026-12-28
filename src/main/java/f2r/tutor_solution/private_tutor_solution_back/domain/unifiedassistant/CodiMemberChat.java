package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.domain.points.PointService;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;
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
public class CodiMemberChat {
  static final String CONNECT = "\n\n쓰시는 AI 비서(뮤즈·제미나이 등)에 지피지기를 연결하면 그 비서에게 바로 물어볼 수 있어요."
      + " 「처음 화면」의 「AI 비서 연결·설치」에서 시작하세요.";
  /** 무료를 다 쓴 뒤 한 번 값(아직 원장이 회원 앱 값을 따로 정하지 않았다). 학생 앱(MemberCodi)과 같다. */
  static final int TALK_COST = 10;
  static final int PHOTO_COST = 50;
  private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
  private final CodiMemberGate gate;
  private final CodiMessages claude;
  private final LocalDate haikuFrom;
  private final int dailyLimit;
  private final int generalLimit;
  private final JdbcTemplate db;
  private final PointService points;
  private final CodiMemberAi ai;

  /** haikuFrom: 하이쿠로 답하기 시작하는 한국 날짜. 비우면 원장 코디와 같은 자리를 쓴다. */
  CodiMemberChat(CodiMemberGate gate, CodiMessages claude,
      @Value("${buildit.codi-app.member-haiku-from:}") String haikuFrom,
      @Value("${buildit.codi-app.member-daily-limit:20}") int dailyLimit,
      @Value("${buildit.codi-app.general-daily-limit:5}") int generalLimit, JdbcTemplate db, PointService points, CodiMemberAi ai) {
    this.gate = gate;
    this.claude = claude;
    this.haikuFrom = haikuFrom == null || haikuFrom.isBlank() ? null : LocalDate.parse(haikuFrom.strip());
    this.dailyLimit = dailyLimit;
    this.generalLimit = generalLimit;
    this.db = db;
    this.points = points;
    this.ai = ai;
  }

  /** 이 턴을 하이쿠로 답하는가. 하이쿠를 부를 열쇠가 없으면 지금 자리로 답해 대화가 끊기지 않게 한다. */
  boolean haiku(AuthenticatedPrincipal p, Instant now) {
    return haikuFrom != null && claude.available() && gate.allows(p)
        && (!now.atZone(SEOUL).toLocalDate().isBefore(haikuFrom) || gate.preview(p));
  }

  /** 이번 답의 값. used = 오늘 이미 받은 답(글과 말을 합침), cost = 쓸 포인트(무료면 0). counted가 아니면 세지 않는 사람(원장·강사·미리 보기). */
  record Price(boolean counted, int used, int limit, int cost) {
    static final Price NONE = new Price(false, 0, 0, 0);

    /** 답 아래에 붙는 한 줄. 마지막 무료 답과 포인트를 쓴 답에만 붙는다. */
    String note(int balance) {
      if (!counted) return "";
      if (cost > 0) return "\n\n" + cost + "포인트를 썼어요. 남은 포인트는 " + String.format("%,d", balance - cost) + "이에요.";
      return used + 1 == limit ? "\n\n오늘 무료 " + limit + "번을 다 썼어요. 다음 질문부터 한 번에 " + TALK_COST + "포인트(사진은 " + PHOTO_COST + "포인트)예요." : "";
    }
  }

  /** 모델을 부르기 전에 본다. 무료를 다 썼고 포인트도 모자라면 안내와 함께 멈춘다. 0시(한국 시간)에 무료가 새로 찬다. */
  Price price(AuthenticatedPrincipal p, Instant now, boolean photo) {
    if (!gate.allows(p) || gate.preview(p)) return Price.NONE;
    String closed = ai.closedNote(now);
    if (!closed.isEmpty()) throw new DailyFull(closed);
    int used = used(p, now);
    int limit = limit(p);
    int cost = used < limit ? 0 : photo ? PHOTO_COST : TALK_COST;
    if (cost > 0 && points.balance(p.userId()) < cost) throw new DailyFull(limit, gate.thanks(p));
    return new Price(true, used, limit, cost);
  }

  /** 감사회원과 일반회원의 하루 무료 횟수. */
  private int limit(AuthenticatedPrincipal p) {
    return gate.thanks(p) ? dailyLimit : generalLimit;
  }

  /** 오늘 코디가 해 준 횟수: 앱에서 글과 말로 받은 답 + 채무 사진 정리·민원 글({@link #use}). */
  private int used(AuthenticatedPrincipal p, Instant now) {
    var midnight = now.atZone(SEOUL).toLocalDate().atStartOfDay(SEOUL);
    Integer turns = db.queryForObject("SELECT COUNT(*) FROM codi_agent_turns t JOIN codi_agent_rooms r ON r.id=t.room_id"
        + " WHERE r.owner_id=? AND t.created_at>=? AND t.model IS NOT NULL", Integer.class, p.userId(), Timestamp.from(midnight.toInstant()));
    Integer uses = db.queryForObject("SELECT COUNT(*) FROM codi_member_uses WHERE user_id=? AND created_at>=?", Integer.class,
        p.userId(), midnight.toLocalDateTime());
    return (turns == null ? 0 : turns) + (uses == null ? 0 : uses);
  }

  /** 묻기가 닫혀 있으면 회원에게 보일 글. 열려 있거나 미리 보기면 빈 글. */
  String closed(AuthenticatedPrincipal p, Instant now) {
    return !gate.allows(p) || gate.preview(p) ? "" : ai.closedNote(now);
  }

  /** 첫 화면에 보이는 한 줄. 세지 않는 사람(미리 보기)이면 빈 글. */
  String left(AuthenticatedPrincipal p, Instant now) {
    if (!gate.allows(p) || gate.preview(p)) return "";
    String closed = ai.closedNote(now);
    if (!closed.isEmpty()) return closed;
    int limit = limit(p);
    int left = Math.max(0, limit - used(p, now));
    return left > 0 ? "오늘 무료 " + limit + "번 중 " + left + "번 남았어요." : "오늘 무료 " + limit + "번을 다 썼어요. 더 쓰면 포인트가 들어요.";
  }

  /** 대화 말고 코디가 해 주는 일(원장 확정 2026-12-26 「코디가 들어가야 해주면 횟수에 넣기」). 일이 되었을 때만 센다. */
  public <T> T use(AuthenticatedPrincipal p, String kind, boolean photo, Supplier<T> work, Predicate<T> done) {
    var price = price(p, Instant.now(), photo);
    T result = work.get();
    if (price.counted() && done.test(result)) {
      db.update("INSERT INTO codi_member_uses (user_id, kind, created_at) VALUES (?, ?, ?)", p.userId(), kind, LocalDateTime.now(SEOUL));
      charge(p, price, UUID.randomUUID());
    }
    return result;
  }

  String note(AuthenticatedPrincipal p, Price price) {
    return price.note(price.cost() == 0 ? 0 : points.balance(p.userId()));
  }

  /** 답을 저장할 때 함께 부른다. 같은 요청은 한 번만 쓰고, 그사이 포인트가 모자라게 됐으면 이미 만든 답은 그냥 준다. */
  void charge(AuthenticatedPrincipal p, Price price, UUID requestId) {
    if (price.cost() > 0 && points.balance(p.userId()) >= price.cost()) {
      points.spend(p.userId(), price.cost(), "CODI-APP:" + requestId, "코디 대화");
    }
  }

  /** 묻기가 닫혀 있거나, 하루 무료 횟수와 포인트를 다 쓴 회원에게 보이는 안내. 모델을 부르지 않는다. */
  static final class DailyFull extends ResponseStatusException {
    DailyFull(String closed) {
      super(HttpStatus.TOO_MANY_REQUESTS, closed);
    }

    DailyFull(int limit, boolean thanks) {
      super(HttpStatus.TOO_MANY_REQUESTS, "오늘 무료 " + limit + "번을 다 썼어요. 무료는 밤 12시에 다시 채워져요."
          + " 지금 더 물어보려면 포인트를 충전해 주세요. 한 번에 " + TALK_COST + "포인트, 사진은 " + PHOTO_COST + "포인트예요."
          + " 충전은 「처음 화면」의 「포인트 충전」에서 해요."
          + (thanks ? "\n지피지기를 연결한 뮤즈·챗지피티·제미나이·클로드에서는 오늘도 계속 물어볼 수 있어요."
              : "\n감사회원은 하루 무료 횟수가 더 많아요. 「처음 화면」에서 확인할 수 있어요."));
    }
  }

  /** 새 대화의 첫 답 아래에만 붙는 연결 안내. 다른 AI 비서 연결은 감사회원 기능이다. */
  String connectNote(AuthenticatedPrincipal p, boolean firstAnswer) {
    return firstAnswer && gate.thanks(p) ? CONNECT : "";
  }
}
