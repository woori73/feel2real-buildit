package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 소상공인 앱 회원의 AI 사용을 여닫는 스위치(원장 지시 2026-12-28 「지금은 막아두기」, 「29일 오후 7시부터 사용가능으로」). 운영자가 「회원 충전」 화면에서 누르면
 * 다시 배포하지 않아도 바로 바뀐다. 주소는 /api/admin/** 규칙으로 ADMIN만 쓴다.
 */
@RestController
@RequestMapping("/api/admin/codi/member-ai")
public class CodiMemberAi {
  static final String WAIT = "지피지기에게 묻기를 열 준비를 하고 있어요. 조금 뒤에 다시 눌러 주세요.";
  private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
  private final JdbcTemplate db;

  CodiMemberAi(JdbcTemplate db) {
    this.db = db;
  }

  /** 여는 시각. 비어 있으면 닫아 둔 것이다. */
  Instant opensAt() {
    LocalDateTime utc = db.queryForObject("SELECT opens_at FROM codi_member_ai_switch WHERE id=1", LocalDateTime.class);
    return utc == null ? null : utc.toInstant(ZoneOffset.UTC);
  }

  boolean open(Instant now) {
    Instant at = opensAt();
    return at != null && !now.isBefore(at);
  }

  /** 닫혀 있으면 회원에게 보일 글(여는 시각이 정해졌으면 그 시각), 열려 있으면 빈 글. */
  String closedNote(Instant now) {
    Instant at = opensAt();
    if (at == null) return WAIT;
    return now.isBefore(at) ? "지피지기에게 묻기는 " + korean(at) + "부터 사용할 수 있어요." : "";
  }

  /** 「12월 29일 오후 7시」. 분이 있으면 분도 쓴다. */
  static String korean(Instant at) {
    var t = at.atZone(SEOUL);
    int hour = t.getHour() % 12 == 0 ? 12 : t.getHour() % 12;
    return t.getMonthValue() + "월 " + t.getDayOfMonth() + "일 " + (t.getHour() < 12 ? "오전 " : "오후 ") + hour + "시"
        + (t.getMinute() == 0 ? "" : " " + t.getMinute() + "분");
  }

  private Map<String, Object> view(Instant now) {
    Instant at = opensAt();
    boolean open = at != null && !now.isBefore(at);
    return Map.of("open", open, "opens", at == null || open ? "" : korean(at));
  }

  record Change(boolean open) {}

  @GetMapping
  Map<String, Object> state() {
    return view(Instant.now());
  }

  /** 열기는 지금부터, 닫기는 다시 열 때까지. */
  @PostMapping
  Map<String, Object> change(@AuthenticationPrincipal AuthenticatedPrincipal me, @RequestBody Change body) {
    db.update("UPDATE codi_member_ai_switch SET opens_at=?, updated_by=?, updated_at=CURRENT_TIMESTAMP(6) WHERE id=1",
        body.open() ? LocalDateTime.now(ZoneOffset.UTC).minusSeconds(1) : null, me.userId());
    return view(Instant.now());
  }
}
