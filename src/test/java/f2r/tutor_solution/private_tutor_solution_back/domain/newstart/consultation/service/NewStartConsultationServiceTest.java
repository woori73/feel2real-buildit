package f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.dto.ConsultationThreadView;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.dto.ConsultationMessageView;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.entity.ConsultationStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.entity.MessageAuthorRole;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.entity.NewStartConsultation;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.entity.NewStartConsultationMessage;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.repository.NewStartConsultationMessageRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.consultation.repository.NewStartConsultationRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.service.NewStartAiChatService;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.service.NewStartAiChatService.NewStartAiAnswer;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.service.NewStartAtozCaseService;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.service.NewStartMemberDebtStatusService;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.service.NewStartMemberProfileService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

@ExtendWith(MockitoExtension.class)
@DisplayName("NewStart 1:1 비공개 상담(로그인 회원) — 소유권 HARD GATE·AI조사 익명화·상태 전이")
class NewStartConsultationServiceTest {

  @Mock private NewStartConsultationRepository consultationRepository;
  @Mock private NewStartConsultationMessageRepository messageRepository;
  @Mock private NewStartMemberProfileService memberProfileService;
  @Mock private UserRepository userRepository;
  @Mock private NewStartMemberDebtStatusService debtStatusService;
  @Mock private NewStartAtozCaseService atozCaseService;
  @Mock private NewStartAiChatService aiChatService;
  @Mock private NewStartConsultationNotifier notifier;

  private NewStartConsultationService service;

  @BeforeEach
  void setUp() {
    service = new NewStartConsultationService(consultationRepository, messageRepository,
        memberProfileService, userRepository, debtStatusService, atozCaseService, aiChatService, notifier);
  }

  private static AuthenticatedPrincipal member(long id) {
    return new AuthenticatedPrincipal(id, "login" + id, "USER");
  }

  private static AuthenticatedPrincipal admin() {
    return new AuthenticatedPrincipal(999L, "admin", "ADMIN");
  }

  private static NewStartConsultation consult(long id, long ownerId, ConsultationStatus status) {
    NewStartConsultation c = NewStartConsultation.builder()
        .memberUserId(ownerId).status(status).linkDebt(false).lastMessageAt(java.time.LocalDateTime.now())
        .build();
    c.setConsultationId(id);
    return c;
  }

  private static NewStartConsultationMessage msg(long id, long consultationId, MessageAuthorRole role, String content) {
    NewStartConsultationMessage m = NewStartConsultationMessage.builder()
        .consultationId(consultationId).authorRole(role).content(content).build();
    m.setMessageId(id);
    return m;
  }

  @Test
  @DisplayName("given 일반 로그인 회원(감사회원 grant 없음) 첫 질문 when create then NEW·MEMBER 메시지·결정적 A to Z 단계(지급명령=2)")
  void givenQuestion_whenCreate_thenNewWithDetectedStep() {
    when(consultationRepository.save(any())).thenAnswer(inv -> {
      NewStartConsultation c = inv.getArgument(0);
      if (c.getConsultationId() == null) c.setConsultationId(1L);
      return c;
    });
    when(messageRepository.save(any())).thenAnswer(inv -> {
      NewStartConsultationMessage m = inv.getArgument(0);
      m.setMessageId(500L);
      return m;
    });

    ConsultationThreadView view = service.create(member(1L), "법원에서 지급명령을 받았습니다. 어떻게 하나요?", false);

    assertThat(view.consultationId()).isEqualTo(1L);
    assertThat(view.status()).isEqualTo("NEW");
    assertThat(view.atozStep()).isEqualTo(2);
    assertThat(view.messages()).hasSize(1);
    assertThat(view.messages().get(0).authorRole()).isEqualTo("MEMBER");
  }

  @Test
  @DisplayName("given 빈 내용 when create then IllegalArgumentException(400)")
  void givenBlank_whenCreate_thenThrows() {
    assertThatThrownBy(() -> service.create(member(1L), "   ", false))
        .isInstanceOf(IllegalArgumentException.class);
  }

  private void stubSaves() {
    when(consultationRepository.save(any())).thenAnswer(inv -> {
      NewStartConsultation c = inv.getArgument(0);
      if (c.getConsultationId() == null) c.setConsultationId(1L);
      return c;
    });
    when(messageRepository.save(any())).thenAnswer(inv -> {
      NewStartConsultationMessage m = inv.getArgument(0);
      m.setMessageId(500L);
      return m;
    });
  }

  @Test
  @DisplayName("given 상담 생성 when create then 운영자 알림을 상담번호·닉네임·본문으로 1회 요청한다(트랜잭션 밖에서는 즉시)")
  void givenCreate_thenOperatorNotified() {
    stubSaves();
    User memberUser = User.builder().loginId("m1").name("홍길동").nickname("길동").build();
    setUserId(memberUser, 1L);
    when(userRepository.findById(1L)).thenReturn(Optional.of(memberUser));
    when(memberProfileService.resolveDisplayNickname(memberUser)).thenReturn("길동님");

    service.create(member(1L), "대출 상황을 상담하고 싶습니다", true);

    verify(notifier, times(1)).notifyAsync(eq(1L), eq("길동님"), eq("대출 상황을 상담하고 싶습니다"), any());
  }

  @Test
  @DisplayName("given 알림 발송 요청이 예외 when create then 상담 생성 결과는 그대로 성공한다(메일 실패가 저장을 막지 않음)")
  void givenNotifierFails_thenCreateStillSucceeds() {
    stubSaves();
    org.mockito.Mockito.doThrow(new RuntimeException("smtp down"))
        .when(notifier).notifyAsync(any(), any(), any(), any());

    ConsultationThreadView view = service.create(member(1L), "상담 내용", false);

    assertThat(view.consultationId()).isEqualTo(1L);
    assertThat(view.status()).isEqualTo("NEW");
  }

  @Test
  @DisplayName("given 코디 알림이 붙어 있고 메일이 실패 when create then 운영자 코디 대화 알림은 상담번호·본문으로 그대로 요청된다")
  void givenCodiAlert_whenCreate_thenAlertEvenIfMailFails() {
    // given
    stubSaves();
    NewStartConsultationCodiAlert alert = org.mockito.Mockito.mock(NewStartConsultationCodiAlert.class);
    service.codiAlert(alert);
    org.mockito.Mockito.doThrow(new RuntimeException("smtp down"))
        .when(notifier).notifyAsync(any(), any(), any(), any());

    // when
    ConsultationThreadView view = service.create(member(1L), "상담 내용", false);

    // then
    assertThat(view.consultationId()).isEqualTo(1L);
    verify(alert, times(1)).alert(1L, "상담 내용");
  }

  @Test
  @DisplayName("given 질문 when create then 회원 응답에는 A to Z 제목·URL이 없다(내부 단계 번호만 유지)")
  void givenCreate_thenMemberViewHasNoAtozLink() {
    stubSaves();

    ConsultationThreadView view = service.create(member(1L), "법원에서 지급명령을 받았습니다", false);

    assertThat(view.atozStep()).isEqualTo(2);
    assertThat(view.atozTitle()).isNull();
    assertThat(view.atozUrl()).isNull();
  }

  @Test
  @DisplayName("given 비로그인(principal null) when create/list then AccessDeniedException")
  void givenAnonymous_thenDenied() {
    assertThatThrownBy(() -> service.create(null, "내용", false)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> service.myConsultations(null)).isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @DisplayName("given 일반 로그인 회원(감사회원 grant 없음) when create then 정상 생성 — 1:1 상담은 일반회원 허용(2026-10 정책)")
  void givenRegularMember_whenCreate_thenAllowed() {
    stubSaves();
    ConsultationThreadView view = service.create(member(1L), "질문입니다.", false);
    assertThat(view.consultationId()).isEqualTo(1L);
    assertThat(view.status()).isEqualTo("NEW");
  }

  @Test
  @DisplayName("given 다른 회원 상담 when thread then AccessDeniedException — 다른 회원 자료 접근 불가(HARD GATE §8)")
  void givenForeignConsultation_whenThread_thenAccessDenied() {
    when(consultationRepository.findById(7L)).thenReturn(Optional.of(consult(7L, 1L, ConsultationStatus.NEW)));

    assertThatThrownBy(() -> service.thread(member(2L), 7L))
        .isInstanceOf(AccessDeniedException.class);

    verify(messageRepository, never()).findByConsultationIdAndAuthorRoleInOrderByMessageIdAsc(anyLong(), any());
  }

  @Test
  @DisplayName("given AI_RESEARCH 존재 상담 when member thread then 회원 응답에서 AI 조사 원천 제외(§5)")
  void givenAiResearchExists_whenMemberThread_thenExcluded() {
    when(consultationRepository.findById(1L)).thenReturn(Optional.of(consult(1L, 1L, ConsultationStatus.NEW)));
    when(messageRepository.findByConsultationIdAndAuthorRoleInOrderByMessageIdAsc(eq(1L), any()))
        .thenReturn(List.of(msg(10L, 1L, MessageAuthorRole.MEMBER, "질문"),
            msg(11L, 1L, MessageAuthorRole.OPERATOR, "답변")));
    when(messageRepository.findTopByConsultationIdOrderByMessageIdDesc(1L))
        .thenReturn(Optional.of(msg(12L, 1L, MessageAuthorRole.AI_RESEARCH, "운영자 전용")));

    ConsultationThreadView view = service.thread(member(1L), 1L);

    assertThat(view.messages()).extracting(ConsultationMessageView::authorRole)
        .containsExactly("MEMBER", "OPERATOR")
        .doesNotContain("AI_RESEARCH");
    // 운영자 전용 전체 조회 메서드는 회원 경로에서 쓰이지 않는다.
    verify(messageRepository, never()).findByConsultationIdOrderByMessageIdAsc(anyLong());
    verify(consultationRepository).save(any());
  }

  @Test
  @DisplayName("given 운영자 답변 뒤 when 회원 추가 질문 then 상태 MEMBER_FOLLOWUP 전이")
  void givenAnswered_whenReply_thenFollowup() {
    NewStartConsultation c = consult(1L, 1L, ConsultationStatus.OPERATOR_ANSWERED);
    when(consultationRepository.findById(1L)).thenReturn(Optional.of(c));
    when(messageRepository.save(any())).thenAnswer(inv -> {
      NewStartConsultationMessage m = inv.getArgument(0);
      m.setMessageId(900L);
      return m;
    });
    when(messageRepository.findByConsultationIdAndAuthorRoleInOrderByMessageIdAsc(eq(1L), any()))
        .thenReturn(List.of());

    ConsultationThreadView view = service.reply(member(1L), 1L, "추가 질문입니다.");

    assertThat(view.status()).isEqualTo("MEMBER_FOLLOWUP");
  }

  @Test
  @DisplayName("given ROLE_ADMIN 아닌 principal when adminList then AccessDeniedException")
  void givenNonAdmin_whenAdminList_thenAccessDenied() {
    assertThatThrownBy(() -> service.adminList(member(1L)))
        .isInstanceOf(AccessDeniedException.class);
    verify(consultationRepository, never()).findAllByOrderByLastMessageAtDesc();
  }

  @Test
  @DisplayName("given 회원 질문 when adminResearch then 질문은 마스킹 후 지피지기에 전달·AI_RESEARCH만 저장·상담 상태/정렬 미변경(§4·§5·§8)")
  void givenQuestion_whenAdminResearch_thenAnonymizedAndOperatorOnly() {
    when(consultationRepository.findById(1L)).thenReturn(Optional.of(consult(1L, 1L, ConsultationStatus.AWAITING_ANSWER)));
    User memberUser = User.builder().loginId("m1").name("홍길동").nickname("길동").build();
    setUserId(memberUser, 1L);
    when(userRepository.findById(1L)).thenReturn(Optional.of(memberUser));
    when(memberProfileService.resolveDisplayNickname(memberUser)).thenReturn("홍길동님");
    when(messageRepository.findTopByConsultationIdAndAuthorRoleOrderByMessageIdDesc(1L, MessageAuthorRole.MEMBER))
        .thenReturn(Optional.of(msg(10L, 1L, MessageAuthorRole.MEMBER,
            "제 이름은 홍길동이고 닉네임은 길동, 연락처 010-1234-5678입니다. 지급명령을 받았어요.")));
    when(aiChatService.ask(any())).thenReturn(NewStartAiAnswer.failed("오프라인"));
    when(messageRepository.save(any())).thenAnswer(inv -> {
      NewStartConsultationMessage m = inv.getArgument(0);
      m.setMessageId(550L);
      return m;
    });

    ConsultationMessageView view = service.adminResearch(admin(), 1L);

    ArgumentCaptor<String> sent = ArgumentCaptor.forClass(String.class);
    verify(aiChatService).ask(sent.capture());
    assertThat(sent.getValue())
        .doesNotContain("홍길동").doesNotContain("길동").doesNotContain("010-1234-5678")
        .contains("(작성자)").contains("(연락처 마스킹)");
    assertThat(view.authorRole()).isEqualTo("AI_RESEARCH");
    // 조사 결과는 상담 정렬 시각·상태를 건드리지 않는다(회원에게 자동 전송/노출 금지).
    verify(consultationRepository, never()).save(any());
  }

  @Test
  @DisplayName("given 답변 대기 상담 when adminStatus then 상태만 읽고 저장하지 않는다 · 비관리자 거절")
  void givenAwaiting_whenAdminStatus_thenReadOnlyLabel() {
    // given
    when(consultationRepository.findById(29L)).thenReturn(Optional.of(consult(29L, 1L, ConsultationStatus.AWAITING_ANSWER)));
    // when
    var st = service.adminStatus(admin(), 29L);
    // then
    assertThat(st.status()).isEqualTo("AWAITING_ANSWER");
    assertThat(st.statusLabel()).isEqualTo("답변 대기");
    verify(consultationRepository, never()).save(any());
    assertThatThrownBy(() -> service.adminStatus(new AuthenticatedPrincipal(2L, "m", "STUDENT"), 29L))
        .isInstanceOf(AccessDeniedException.class);
  }

  @Test
  @DisplayName("given 빈 글·너무 긴 글 when requireMessage then 거절, 앞뒤 공백은 정리")
  void requireMessage() {
    // given / when / then
    assertThat(NewStartConsultationService.requireMessage("  답변  ")).isEqualTo("답변");
    assertThatThrownBy(() -> NewStartConsultationService.requireMessage(" ")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> NewStartConsultationService.requireMessage("가".repeat(2001)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("given 조사된 상담 when adminAnswer then OPERATOR 메시지 저장·OPERATOR_ANSWERED 전이(§5 회원 전달은 이 경로뿐)")
  void givenThread_whenAdminAnswer_thenOperatorAnswered() {
    when(consultationRepository.findById(1L)).thenReturn(Optional.of(consult(1L, 1L, ConsultationStatus.AWAITING_ANSWER)));
    when(messageRepository.save(any())).thenAnswer(inv -> {
      NewStartConsultationMessage m = inv.getArgument(0);
      m.setMessageId(700L);
      return m;
    });

    ConsultationMessageView view = service.adminAnswer(admin(), 1L, "이 순서로 진행하세요.");

    ArgumentCaptor<NewStartConsultationMessage> saved = ArgumentCaptor.forClass(NewStartConsultationMessage.class);
    verify(messageRepository).save(saved.capture());
    assertThat(saved.getValue().getAuthorRole()).isEqualTo(MessageAuthorRole.OPERATOR);
    assertThat(view.authorRole()).isEqualTo("OPERATOR");
    verify(consultationRepository, times(1)).save(any());
  }

  private static void setUserId(User user, Long id) {
    try {
      var field = User.class.getDeclaredField("userId");
      field.setAccessible(true);
      field.set(user, id);
    } catch (ReflectiveOperationException e) {
      throw new IllegalStateException(e);
    }
  }

  @Test
  @DisplayName("given 상담과 대화 when adminDelete then 대화와 상담을 지우고 첫 회원 질문을 돌려준다")
  void givenConsultation_whenAdminDelete_thenMessagesAndThreadDeleted() {
    // given
    NewStartConsultation c = consult(3L, 10L, ConsultationStatus.AWAITING_ANSWER);
    var messages = List.of(msg(1L, 3L, MessageAuthorRole.MEMBER, "[테스트] 연동 확인"), msg(2L, 3L, MessageAuthorRole.OPERATOR, "확인"));
    org.mockito.Mockito.when(consultationRepository.findById(3L)).thenReturn(java.util.Optional.of(c));
    org.mockito.Mockito.when(messageRepository.findByConsultationIdOrderByMessageIdAsc(3L)).thenReturn(messages);

    // when
    String first = service.adminDelete(admin(), 3L);

    // then
    assertThat(first).isEqualTo("[테스트] 연동 확인");
    org.mockito.Mockito.verify(messageRepository).deleteAll(messages);
    org.mockito.Mockito.verify(consultationRepository).delete(c);
  }

  @Test
  @DisplayName("given 관리자 아님·없는 상담 when adminDelete then 막고 아무것도 지우지 않는다")
  void givenNotAdminOrMissing_whenAdminDelete_thenRejected() {
    // given
    org.mockito.Mockito.lenient().when(consultationRepository.findById(404L)).thenReturn(java.util.Optional.empty());

    // when / then
    assertThatThrownBy(() -> service.adminDelete(member(10L), 3L)).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> service.adminDelete(admin(), 404L)).isInstanceOf(org.springframework.web.server.ResponseStatusException.class);
    org.mockito.Mockito.verify(consultationRepository, org.mockito.Mockito.never()).delete(org.mockito.ArgumentMatchers.any());
  }
}
