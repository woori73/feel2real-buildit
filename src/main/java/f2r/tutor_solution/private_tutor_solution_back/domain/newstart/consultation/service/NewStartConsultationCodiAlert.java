package f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.service;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpPersonalInfoMask;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpRedaction;
import java.sql.Timestamp;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 새 비대면 질문이 들어오면 운영자(ADMIN)의 코디 대화에 한 줄로 먼저 알린다(2026-12-16 원장 결정 「코디 손이 뮤즈처럼」).
 *
 * <p>받는 사람: 코디 대화방이 있는 관리자 계정마다, 가장 최근에 쓴 방 하나. 코디를 아직 안 쓰는 관리자는 기존 메일 알림만 받는다.
 * 글에는 회원 별명·실명·연락처를 넣지 않고 질문 앞부분(가림 처리)과 상담 번호만 넣는다. 어떤 실패도 상담 저장에 영향을 주지 않는다.
 */
@Component
public class NewStartConsultationCodiAlert {
  static final int PREVIEW_CHARS = 60;

  private static final String ROOMS =
      "SELECT r.owner_id, r.academy_id, u.login_id,"
          + " (SELECT MAX(t.created_at) FROM codi_agent_turns t WHERE t.room_id = r.id) AS last_at"
          + " FROM codi_agent_rooms r JOIN users u ON u.user_id = r.owner_id WHERE u.role = 'ADMIN'";

  record Room(long ownerId, long academyId, String loginId, Timestamp lastAt) {}

  private final JdbcTemplate db;
  private final ObjectProvider<CodiAgentMcp.OwnerDraftInbox> inbox;

  public NewStartConsultationCodiAlert(JdbcTemplate db, ObjectProvider<CodiAgentMcp.OwnerDraftInbox> inbox) {
    this.db = db;
    this.inbox = inbox;
  }

  /** 관리자 코디 대화에 알림 한 줄. 실패는 삼킨다(관리자 한 명이 실패해도 다른 관리자는 받는다). */
  public void alert(long consultationId, String question) {
    try {
      var target = inbox == null ? null : inbox.getIfAvailable();
      if (target == null) return;
      String text = text(consultationId, question);
      var rooms = db.query(ROOMS, (r, n) -> new Room(r.getLong(1), r.getLong(2), r.getString(3), r.getTimestamp(4)));
      for (Room room : latestPerOwner(rooms)) {
        try {
          target.post(new AuthenticatedPrincipal(room.ownerId(), room.loginId(), "ADMIN"), room.academyId(), text, List.of());
        } catch (RuntimeException e) {
          // 이 관리자에게 못 올려도 상담과 다른 관리자 알림에는 영향 없음.
        }
      }
    } catch (RuntimeException e) {
      // 알림 실패는 상담 저장과 무관하다.
    }
  }

  /** 「뉴스타트 새 비대면 질문: <앞 60자> (상담 N번)」 — 이름·연락처·비밀 문자열은 가린다. */
  static String text(long consultationId, String question) {
    String masked = McpRedaction.text(McpPersonalInfoMask.mask(question == null ? "" : question.strip()))
        .replaceAll("\\s+", " ");
    String preview = masked.length() > PREVIEW_CHARS ? masked.substring(0, PREVIEW_CHARS) + "…" : masked;
    return "뉴스타트 새 비대면 질문: " + preview + " (상담 " + consultationId + "번)";
  }

  /** 관리자마다 가장 최근에 대화한 방 하나(대화가 없으면 아무 방이나 하나). */
  static Collection<Room> latestPerOwner(List<Room> rooms) {
    Map<Long, Room> best = new LinkedHashMap<>();
    Comparator<Room> recent = Comparator.comparing(Room::lastAt, Comparator.nullsFirst(Comparator.naturalOrder()));
    for (Room room : rooms) best.merge(room.ownerId(), room, (a, b) -> recent.compare(b, a) > 0 ? b : a);
    return best.values();
  }
}
