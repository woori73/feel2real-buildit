package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.security.access.AccessDeniedException;

@DisplayName("MCP 도구 실패 문장 — 권한은 권한으로, 연결은 연결로")
class McpToolErrorsTest {

  @Test
  @DisplayName("given coord:draft 동의 누락 when 문장 then 권한 없음 + 동의 화면 이름과 scope + 다시 승인 안내")
  void consentDenied_namesScope() {
    // given
    var e = McpOAuth.error(403, "coord_admin_consent_required");

    // when
    String text = McpToolErrors.message(e);

    // then
    assertThat(text).startsWith("권한 없음 · 필요한 동의: F2R 코디네이터(coord:draft)")
        .contains("다시 승인").contains("「F2R 코디네이터(coord:draft)」")
        .doesNotContain("연결 상태");
  }

  @Test
  @DisplayName("given academy:manage 동의 누락 when 문장 then 내 학원 관리(academy:manage)")
  void academyConsentDenied_namesScope() {
    // given
    var e = McpOAuth.error(403, "academy_manage_consent_required");

    // when
    String text = McpToolErrors.message(e);

    // then
    assertThat(text).startsWith("권한 없음 · 필요한 동의: 내 학원 관리(academy:manage)");
  }

  @Test
  @DisplayName("given insufficient_scope:<서비스> when 문장 then 서비스:read 동의 이름")
  void insufficientScope_readScope() {
    // given
    var e = McpOAuth.error(403, "insufficient_scope:wiki");

    // when
    String text = McpToolErrors.message(e);

    // then
    assertThat(text).startsWith("권한 없음 · 필요한 동의: 내신·모의고사 위키 자료(wiki:read)");
  }

  @Test
  @DisplayName("given 서비스 계층의 AccessDeniedException(DENY) when 문장 then 권한 없음 + 실제 사유 + 다음 할 일")
  void accessDenied_isPermissionNotConnection() {
    // given
    var e = new AccessDeniedException("연결되지 않은 사업체입니다.");

    // when
    String text = McpToolErrors.message(e);

    // then
    assertThat(text).isEqualTo("권한 없음 · 연결되지 않은 사업체입니다.\n" + McpToolErrors.ROLE_STEP);
  }

  @Test
  @DisplayName("given 동의는 있으나 역할 밖 when 문장 then 다시 동의가 아니라 역할 안내")
  void roleDenied_namesRequirement() {
    // given
    var e = McpOAuth.error(403, "coord_role_required");

    // when
    String text = McpToolErrors.message(e);

    // then
    assertThat(text).startsWith("권한 없음 · 관리자 또는 시범 운영 원장 계정만").doesNotContain("필요한 동의");
  }

  @Test
  @DisplayName("given 실제 IO 실패 when 문장 then 연결 상태 안내")
  void ioFailure_isConnection() {
    // given
    var e = new UncheckedIOException(new IOException("connection reset"));

    // when / then
    assertThat(McpToolErrors.message(e)).isEqualTo(McpToolErrors.CONNECTION);
  }

  @Test
  @DisplayName("given DB 연결 실패·쿼리 시간 초과 when 문장 then 연결 상태 안내, 잠금 충돌은 서버 오류 안내")
  void databaseConnectivity_isConnection() {
    // given
    var down = new DataAccessResourceFailureException("db down");
    var timeout = new QueryTimeoutException("query timeout");
    var lock = new CannotAcquireLockException("lock wait timeout");

    // when / then
    assertThat(McpToolErrors.message(down)).isEqualTo(McpToolErrors.CONNECTION);
    assertThat(McpToolErrors.message(timeout)).isEqualTo(McpToolErrors.CONNECTION);
    assertThat(McpToolErrors.message(lock)).isEqualTo(McpToolErrors.SERVER_ERROR);
  }

  @Test
  @DisplayName("given 예상 못 한 오류(NPE) when 문장 then 연결 탓으로 돌리지 않고 서버 오류 안내")
  void unexpected_isServerError() {
    // given
    var e = new NullPointerException();

    // when / then
    assertThat(McpToolErrors.message(e)).isEqualTo(McpToolErrors.SERVER_ERROR);
  }

  @Test
  @DisplayName("given 입력 오류 when 문장 then 서버 안내 그대로")
  void invalidInput_keepsMessage() {
    // given
    var e = new IllegalArgumentException("대상 월은 YYYY-MM 형식입니다.");

    // when / then
    assertThat(McpToolErrors.message(e)).isEqualTo("대상 월은 YYYY-MM 형식입니다.");
  }

  @Test
  @DisplayName("given 흐름 신호 코드(use_draft_approval_card) when 문장 then 코드 그대로 둔다")
  void flowSignal_keptForModel() {
    // given
    var e = McpOAuth.error(403, "use_draft_approval_card");

    // when / then
    assertThat(McpToolErrors.message(e)).isEqualTo("use_draft_approval_card");
  }

  @Test
  @DisplayName("given 연결 만료(401) when 문장 then 다시 연결 안내")
  void unauthorized_reconnect() {
    // given
    var e = McpOAuth.error(401, "invalid_token");

    // when / then
    assertThat(McpToolErrors.message(e)).startsWith("권한 없음 · 연결이 만료").contains("다시 연결");
  }

  @Test
  @DisplayName("given 동의 화면 이름 when consentName then 앞부분 이름 + scope, 모르는 scope는 그대로")
  void consentName_shortLabel() {
    // given / when / then
    assertThat(McpToolErrors.consentName("device:control")).isEqualTo("기기 제어(device:control)");
    assertThat(McpToolErrors.consentName("cafe:write")).isEqualTo("카페 글 등록(cafe:write)");
    assertThat(McpToolErrors.consentName("unknown:scope")).isEqualTo("unknown:scope");
  }

  @Test
  @DisplayName("given scope when needsConsent then 권한 없음 · 필요한 동의 + 다음 한 줄")
  void needsConsent_twoLines() {
    // given / when
    String text = McpToolErrors.needsConsent("parent-notice:draft");

    // then
    assertThat(text.split("\n")).hasSize(2);
    assertThat(text).startsWith("권한 없음 · 필요한 동의: 내 학부모 카카오톡 안내문 초안 저장(parent-notice:draft)");
  }
}
