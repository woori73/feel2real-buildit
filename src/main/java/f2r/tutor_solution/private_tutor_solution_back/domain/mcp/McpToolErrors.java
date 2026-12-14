package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;

/**
 * MCP 도구 실패를 사용자에게 보일 한 문장으로 바꾸는 단일 지점(tools/call).
 *
 * <ul>
 *   <li>동의(scope)·역할·소유권 문제 → 「권한 없음 · 필요한 동의: 이름(scope)」 + 다음 할 일 한 줄.
 *   <li>입력·상태 문제(IllegalArgument 등) → 서버가 준 안내 그대로.
 *   <li>진짜 연결 문제(네트워크·DB 연결·시간 초과)만 「서비스 연결 상태를 확인하세요」.
 *   <li>그 밖의 예상 못 한 오류 → 서버 오류 안내(연결 문제로 둘러대지 않는다).
 * </ul>
 */
final class McpToolErrors {

  static final String CONNECTION = "조회 실패: 서비스 연결 상태를 확인하세요.";
  static final String SERVER_ERROR = "처리 중 서버 오류가 났어요. 잠시 뒤 다시 시도해 주세요. 반복되면 관리자에게 알려 주세요.";
  static final String DENIED = "권한 없음";
  static final String ROLE_STEP = "다음: 이 계정의 역할과 학원 연결을 확인해 주세요. 그대로면 관리자에게 알려 주세요.";

  /** 서버가 던지는 403 사유 코드 → 다시 동의해야 하는 scope. */
  private static final Map<String, String> REASON_SCOPES = Map.ofEntries(
      Map.entry("coord_admin_consent_required", McpOAuth.COORD_DRAFT),
      Map.entry("coordinator_scope_required", McpOAuth.COORD_DRAFT),
      Map.entry("coord_scope_unavailable", McpOAuth.COORD_DRAFT),
      Map.entry("academy_manage_consent_required", McpOAuth.ACADEMY_MANAGE),
      Map.entry("cafe_admin_consent_required", McpOAuth.CAFE_WRITE),
      Map.entry("bizplan_consent_required", McpOAuth.BIZPLAN),
      Map.entry("device_control_consent_required", McpOAuth.DEVICE_CONTROL),
      Map.entry("wiki_consent_required", "wiki:read"),
      Map.entry("assistant_room_consent_required", McpOAuth.ASSISTANT_ROOM_WRITE),
      Map.entry("parent_notice_consent_required", McpOAuth.PARENT_NOTICE_DRAFT),
      Map.entry("easy_collect_consent_required", McpOAuth.EASY_COLLECT_WRITE),
      Map.entry("academy_move_consent_required", McpOAuth.ACADEMY_MOVE_WRITE),
      Map.entry("academy_move_admin_consent_required", McpOAuth.ACADEMY_MOVE_WRITE),
      Map.entry("student_roster_admin_consent_required", McpOAuth.STUDENT_ROSTER_READ),
      Map.entry("admin_dashboard_consent_required", McpOAuth.STUDENT_ROSTER_READ),
      Map.entry("studio_propose_scope_required", McpOAuth.STUDIO_PROPOSE),
      Map.entry("originals_scope_required", "originals:read"),
      Map.entry("inbox_scope_required", McpOAuth.INBOX_WRITE));

  /** 역할 문제(다시 동의해도 풀리지 않음). */
  private static final Map<String, String> ROLE_REASONS = Map.of(
      "admin_only", "관리자 계정만 쓸 수 있어요.",
      "role_required", "이 계정 역할로는 쓸 수 없어요.",
      "academy_owner_required", "학원 원장 계정만 쓸 수 있어요.",
      "coord_role_required", "관리자 또는 시범 운영 원장 계정만 쓸 수 있는 기능이에요.");

  private McpToolErrors() {}

  /** 사용자(모델)에게 보낼 문장. */
  static String message(Exception e) {
    if (e instanceof ResponseStatusException r) return statusMessage(r);
    if (e instanceof AccessDeniedException) return denied(e.getMessage());
    if (e instanceof IllegalArgumentException || e instanceof IllegalStateException
        || e instanceof java.time.DateTimeException) {
      return e.getMessage() == null || e.getMessage().isBlank() ? SERVER_ERROR : e.getMessage();
    }
    return connectivity(e) ? CONNECTION : SERVER_ERROR;
  }

  /** 필요한 동의 이름. 동의 화면 항목 이름의 앞부분(「:」·「 · 」·「 (」 앞)만 쓴다. */
  static String consentName(String scope) {
    String label = McpOAuthController.SCOPE_LABELS.get(scope);
    if (label == null) return scope;
    String name = label;
    for (String cut : new String[] {":", " · ", " (", " —"}) {
      int at = name.indexOf(cut);
      if (at > 0) name = name.substring(0, at);
    }
    return name.strip() + "(" + scope + ")";
  }

  static String needsConsent(String scope) {
    String name = consentName(scope);
    return DENIED + " · 필요한 동의: " + name + "\n다음: 커넥터 설정에서 F2R 연결을 다시 승인할 때 「"
        + name + "」 항목을 체크해 주세요.";
  }

  private static String statusMessage(ResponseStatusException r) {
    String reason = r.getReason();
    int status = r.getStatusCode().value();
    String scope = scopeFor(reason);
    if (status == 403 && scope != null) return needsConsent(scope);
    if (status == 403 && ROLE_REASONS.containsKey(reason)) return denied(ROLE_REASONS.get(reason));
    if (status == 401) return DENIED + " · 연결이 만료됐거나 끊겼어요.\n다음: 커넥터 설정에서 F2R에 다시 연결해 주세요.";
    // 그 밖의 사유는 모델이 다음 행동을 고르는 신호(예: use_draft_approval_card)라 그대로 둔다.
    return reason;
  }

  private static String scopeFor(String reason) {
    if (reason == null) return null;
    if (reason.startsWith("insufficient_scope:")) {
      String scope = reason.substring("insufficient_scope:".length());
      return scope.isBlank() ? null : scope.contains(":") ? scope : scope + ":read";
    }
    return REASON_SCOPES.get(reason);
  }

  private static String denied(String detail) {
    String text = detail == null || detail.isBlank() ? "이 계정으로는 이 작업을 할 수 없어요." : detail;
    return DENIED + " · " + text + "\n" + ROLE_STEP;
  }

  private static boolean connectivity(Throwable e) {
    for (Throwable t = e; t != null; t = t.getCause()) {
      if (t instanceof IOException || t instanceof TimeoutException || t instanceof ResourceAccessException
          || t instanceof DataAccessResourceFailureException || t instanceof QueryTimeoutException) return true;
      if (t.getCause() == t) break;
    }
    return false;
  }
}
