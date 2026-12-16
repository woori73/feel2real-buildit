package f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp;
import java.sql.Timestamp;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

@DisplayName("새 비대면 질문 → 운영자 코디 대화 알림")
class NewStartConsultationCodiAlertTest {

  @Test
  @DisplayName("given 전화번호가 든 긴 질문 when text then 「뉴스타트 새 비대면 질문:」 + 가린 앞 60자 + 상담 번호")
  void textIsShortAndMasked() {
    // given
    String question = "안녕하세요 제 번호 010-1234-5678 로 연락 주세요. " + "개인회생 절차가 궁금합니다 ".repeat(10);

    // when
    String text = NewStartConsultationCodiAlert.text(12L, question);

    // then
    assertThat(text).startsWith("뉴스타트 새 비대면 질문: ").endsWith("… (상담 12번)").doesNotContain("010-1234-5678");
    String preview = text.substring("뉴스타트 새 비대면 질문: ".length(), text.indexOf("… (상담"));
    assertThat(preview.length()).isLessThanOrEqualTo(NewStartConsultationCodiAlert.PREVIEW_CHARS);
  }

  @Test
  @DisplayName("given 관리자 한 명에게 방이 둘 when latestPerOwner then 최근에 대화한 방 하나만")
  void picksLatestRoomPerOwner() {
    // given
    var old = new NewStartConsultationCodiAlert.Room(1L, 10L, "a", Timestamp.valueOf("2026-12-01 10:00:00"));
    var recent = new NewStartConsultationCodiAlert.Room(1L, 20L, "a", Timestamp.valueOf("2026-12-15 10:00:00"));
    var empty = new NewStartConsultationCodiAlert.Room(1L, 30L, "a", null);
    var other = new NewStartConsultationCodiAlert.Room(2L, 40L, "b", null);

    // when
    var picked = NewStartConsultationCodiAlert.latestPerOwner(List.of(old, empty, recent, other));

    // then
    assertThat(picked).extracting(NewStartConsultationCodiAlert.Room::academyId).containsExactly(20L, 40L);
  }

  @Test
  @SuppressWarnings("unchecked")
  @DisplayName("given 관리자 둘 중 한 명 올리기 실패 when alert then 다른 관리자는 받고 예외는 밖으로 안 나간다")
  void failureIsIsolated() {
    // given
    JdbcTemplate db = mock(JdbcTemplate.class);
    when(db.query(anyString(), any(RowMapper.class))).thenReturn(List.of(
        new NewStartConsultationCodiAlert.Room(1L, 10L, "a", null),
        new NewStartConsultationCodiAlert.Room(2L, 20L, "b", null)));
    CodiAgentMcp.OwnerDraftInbox inbox = mock(CodiAgentMcp.OwnerDraftInbox.class);
    doThrow(new IllegalStateException("x")).when(inbox).post(any(), eq(10L), anyString(), any());
    ObjectProvider<CodiAgentMcp.OwnerDraftInbox> provider = mock(ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(inbox);
    var alert = new NewStartConsultationCodiAlert(db, provider);

    // when / then
    assertThatCode(() -> alert.alert(5L, "질문")).doesNotThrowAnyException();
    verify(inbox).post(any(), eq(20L), eq("뉴스타트 새 비대면 질문: 질문 (상담 5번)"), eq(List.of()));
  }

  @Test
  @SuppressWarnings("unchecked")
  @DisplayName("given DB 조회 실패 when alert then 예외 없이 끝난다(상담 저장 무관)")
  void dbFailureIsSwallowed() {
    // given
    JdbcTemplate db = mock(JdbcTemplate.class);
    when(db.query(anyString(), any(RowMapper.class))).thenThrow(new IllegalStateException("db"));
    ObjectProvider<CodiAgentMcp.OwnerDraftInbox> provider = mock(ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(mock(CodiAgentMcp.OwnerDraftInbox.class));

    // when / then
    assertThatCode(() -> new NewStartConsultationCodiAlert(db, provider).alert(5L, "질문")).doesNotThrowAnyException();
  }
}
