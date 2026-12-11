package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;

import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 페르소나(또 다른 나) 지시와 캐시 앞부분 안정성. */
class CodiPersonaTest {
  @Test
  void givenSystemPrompt_whenReading_thenPersonaLeadsAndNoScopeLimitIsAdded() {
    // given
    String system = CodiMessages.SYSTEM;
    // when
    boolean personaFirst = system.startsWith(CodiMessages.PERSONA);
    // then
    assertThat(personaFirst).isTrue();
    assertThat(CodiMessages.PERSONA).startsWith("Feel to Real — 코디는")
        .contains("비서실장", "느끼고 바라는지", "말하지 않은 것까지", "먼저 제안하고", "승인한 뒤에");
    assertThat(CodiMessages.PERSONA).contains("또 다른 나", "호칭", "확인 필요", "사용자의 말투", "승인 뒤에만",
        "본인인 척", "지난번 말씀하신 대로", "무엇이든 돕습니다", "동반자", "AI이며 이를 숨기지 않고",
        "판단을 대신 내리지 않고", "관계를 대신하거나 멀어지게 하지 않습니다");
    assertThat(CodiMessages.PERSONA.strip().lines().count()).isBetween(4L, 8L);
    assertThat(system).doesNotContain("학원 업무만", "학원 일만");
  }

  @Test
  void givenAnyUser_whenReadingSystemPrompt_thenAddressIsNeutralAndAcademyIsOnePluggedInContext() {
    // given: 개인·강사·학생·학부모·사업자 누구나 같은 지시문을 받는다(원장 2026-12-10)
    String system = CodiMessages.SYSTEM;
    // when
    String persona = CodiMessages.PERSONA;
    // then: 정한 호칭이 없으면 직함·존칭 없이, 학원은 연결된 도구 중 하나
    assertThat(persona).contains("누구나 쓰는 개인 AI 비서실장", "학원 도구처럼 연결된 업무 도구",
        "사용자가 정한 이름이나 직함", "직함·존칭 없이", "짐작해 붙이지 않음");
    assertThat(persona).doesNotContain("원장님이라 부릅니다", "원장님이라 부른다");
    assertThat(system).doesNotContain("원장이", "원장에게", "원장의", "원장 ");
    assertThat(CodiNextSteps.INSTRUCTION).doesNotContain("원장");
  }

  @Test
  void givenWhatCanYouDoOrPrivacyQuestion_whenReadingSystemPrompt_thenPitchAndPlainPrivacyFactsAreInCachedBlock() {
    // given: 화면의 긴 설명을 대화로 옮겼다(원장 2026-12-10)
    String guide = CodiMessages.GUIDE;
    // when
    String system = CodiMessages.SYSTEM;
    // then: 휴대폰 조작 + 비서실장 소개, 예시, 연락처·금고·대화 저장을 쉬운 말로
    assertThat(system).startsWith(CodiMessages.PERSONA + guide);
    assertThat(guide).contains("휴대폰 조작 + 비서실장", "뭘 할 수 있어?", "사용법", "예 1~2개",
        "비서 앱에 일 맡기기", "아침 브리핑", "휴대폰 점검", "승인 뒤에만");
    assertThat(guide).contains("연락처 불러오기", "휴대폰 밖으로 나가지 않고", "저장하지 않습니다", "기본으로 꺼져",
        "코디(AI)와 화면에는 이름·뒷자리·만료일만", "사용 기록", "끝나면 지웁니다", "학습에 쓰지 않는");
    assertThat(guide).doesNotContain("SHA-256", "AES", "해시", "원장");
  }

  @Test
  void givenAcademyWorkEngine_whenReadingItsPrompt_thenAcademyToolsStayButNoDirectorOrScopeLimitIsAssumed() {
    // given
    String work = CodiAgentPrompt.SYSTEM;
    // when
    var toolNames = CodiAgentPrompt.tools().stream().map(t -> t.name()).toList();
    // then: 학원 도구는 그대로, 호칭·범위 제한만 중립
    assertThat(toolNames).contains("f2r_student_search", "f2r_attendance_mark", "f2r_tuition_status");
    assertThat(work).contains("개인 비서실장", "학원 업무 도구가 연결돼", "일반 비서처럼 바로 답하세요")
        .doesNotContain("원장", "학원 업무만");
  }

  @Test
  void givenCompactionAndMemoryInstructions_whenReading_thenTheyDescribeTheUserNotADirector() {
    // given
    String instruction = CodiCompaction.INSTRUCTION;
    // when
    String memoryTool = CodiMemories.definition().get("description").toString();
    // then
    assertThat(instruction).contains("사용자의 개인 비서실장", "사용자의 선호·말투", "사용자 본인과 사용자의 일")
        .doesNotContain("원장");
    assertThat(memoryTool).contains("사용자가 기억해 달라고 한", "사용자가 정한 호칭").doesNotContain("원장");
  }

  @Test
  void givenAssistantRoomRequest_whenReadingSystemPrompt_thenRoomIsF2RNotKakaoAndPostsNeedConsent() {
    // given: 「비서방에 나 대신 글 써」를 카카오톡 카드로 잘못 준비한 일(2026-12-11)
    String system = CodiMessages.SYSTEM;
    // when
    String phone = CodiPhoneAction.DESCRIPTION;
    // then
    assertThat(system).contains("비서방은 카카오톡 방이 아니라 F2R 안에서", "assistant_room_* 도구로 읽고 쓰며",
        "카카오톡 공유·휴대폰 카드로 보내지 않습니다", "사용자가 승인해야 올라갑니다");
    assertThat(phone).contains("F2R 비서방은 카카오톡 방이 아니므로");
  }

  @Test
  void givenAssistantRoomPostRequest_whenReadingBothEnginePrompts_thenCallPostToolDirectlyWithoutQuotedDraft() {
    // given: 비서방 글을 인용 상자로 먼저 보여 줘 [카톡으로 보내기] 버튼이 붙은 일(2026-12-11)
    String chat = CodiMessages.SYSTEM;
    // when
    String agent = CodiAgentPrompt.SYSTEM;
    // then: 두 엔진 모두 같은 규칙 — 인용으로 먼저 묻지 않고 바로 승인 카드
    for (String system : java.util.List.of(chat, agent)) {
      assertThat(system).contains("본문을 대화에 인용(>)으로 먼저 보여 주고 묻지 말고",
          "바로 assistant_room_post를 불러 승인 카드로", "비서방은 카카오톡 방이 아니라");
    }
  }

  @Test
  void givenRelayOrCodiOwnPost_whenReadingBothEnginePrompts_thenRelayKeepsOriginalAuthorAndCodiNeverPosesAsModel() {
    // given: 코디가 비서방에 「ChatGPT가 전달합니다」로 시작해 모델 1인칭으로 쓴 글(2026-12-11)
    String chat = CodiMessages.SYSTEM;
    // when
    String agent = CodiAgentPrompt.SYSTEM;
    // then: 두 엔진 모두 같은 규칙
    for (String system : java.util.List.of(chat, agent)) {
      assertThat(system).contains("코디가 자기 말로 비서방에 쓸 때는 코디로만 씁니다",
          "모델 이름으로 자기를 소개하거나",
          "relayedFrom=그 비서 이름", "본문은 고치지 않고 그대로 올립니다",
          "비서방에 직접 들어오지 못하는 비서(코파일럿·빅스비 등)", "맡기기(공유)로 넘기고",
          "그 비서의 답을 사용자가 붙여 오면 relayedFrom으로 올립니다");
    }
  }

  @Test
  void givenAssistantProposalsInRoom_whenReadingBothEnginePrompts_thenTreatedAsOwnerTasksButStillApproved() {
    // given: 원장 확정(2026-12-11) — 다른 비서는 비서방에 올리기 전에 원장에게 묻고 승인받는다
    String chat = CodiMessages.SYSTEM;
    // when
    String agent = CodiAgentPrompt.SYSTEM;
    // then: 두 엔진 모두 과제로 다루되 실행은 승인 카드(외부 AI용 READ_NOTE는 바꾸지 않는다)
    for (String system : java.util.List.of(chat, agent)) {
      assertThat(system).contains("비서방에 참여한 비서(AI_CONNECTOR·AI_LINK)가 올린 제안과 코디 전달 글(RELAYED)",
          "사용자의 과제로 다룹니다", "「과제 목록」에 넣고 「단순 제안」으로 빼지 마세요",
          "실제 실행(보내기·결제·삭제·기록·외부 신청)은 지금처럼 코디 승인 카드를 거칩니다");
    }
  }

  @Test
  void givenAssistantRoomSummaryOnPhone_whenReadingBothEnginePrompts_thenOneLinePerPostInsteadOfTable() {
    // given: 비서방 정리를 3열 표로 만들어 휴대폰에서 한 글자씩 끊겨 읽을 수 없던 일(2026-12-11)
    String chat = CodiMessages.SYSTEM;
    // when
    String agent = CodiAgentPrompt.SYSTEM;
    // then: 두 엔진 모두 표 대신 한 줄 목록, 표는 짧은 비교에만
    for (String system : java.util.List.of(chat, agent)) {
      assertThat(system).contains("비서방 글 정리·긴 문장 요약은 표로 만들지 말고",
          "「#번호 · 시각 · 작성자 — 요지」 한 줄씩 목록으로", "표는 짧은 숫자·단어만 비교할 때만");
    }
  }

  @Test
  void givenSystemPrompt_whenCheckingForPerRequestValues_thenNoDateOrTimeIsMixedIn() {
    // given
    String system = CodiMessages.SYSTEM;
    // when
    boolean hasDate = system.matches("(?s).*(?:20[0-9]{2}-[0-9]{2}-[0-9]{2}|[0-9]{1,2}:[0-9]{2}|현재 한국 시간).*");
    // then
    assertThat(hasDate).isFalse();
  }

  @Test
  void givenTwoRequestsAtDifferentTimes_whenBuilding_thenCachedSystemBlockIsIdenticalAndTimeStaysOutside() {
    // given
    var morning = new CodiMessages(null, "quick", "deep", Clock.fixed(Instant.parse("2026-12-10T00:05:00Z"), ZoneOffset.UTC));
    var evening = new CodiMessages(null, "quick", "deep", Clock.fixed(Instant.parse("2026-12-10T11:47:00Z"), ZoneOffset.UTC));
    // when
    var a = morning.request(List.of(), "안녕", null, null).system().orElseThrow().asBetaTextBlockParams();
    var b = evening.request(List.of(), "안녕", null, null).system().orElseThrow().asBetaTextBlockParams();
    // then
    assertThat(a.getFirst()).isEqualTo(b.getFirst());
    assertThat(a.getFirst().cacheControl()).isPresent();
    assertThat(a.getFirst().text()).isEqualTo(CodiMessages.SYSTEM);
    assertThat(a.get(1).text()).startsWith("현재 한국 시간").isNotEqualTo(b.get(1).text());
    assertThat(a.get(1).cacheControl()).isEmpty();
  }

  @Test
  void givenCompactionInstruction_whenReading_thenToneTermsAndJudgmentAreLearnedWithoutStudentNames() {
    // given
    String instruction = CodiCompaction.INSTRUCTION;
    // when / then
    assertThat(instruction).contains("호칭", "말투 예시", "자주 쓰는 표현", "판단 기준", "목표 · 짧은 이름", "목표·고민", "학생 실명·연락처");
    assertThat(CodiMemories.definition().get("description").toString()).contains("말투 예시", "판단 기준", "호칭", "목표");
  }
}
