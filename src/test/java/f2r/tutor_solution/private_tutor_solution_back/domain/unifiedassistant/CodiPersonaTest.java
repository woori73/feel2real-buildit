package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;

import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 핵심 정체성 지시와 캐시 앞부분 안정성. */
class CodiPersonaTest {
  @Test
  void givenEitherProvider_whenBuildingSystem_thenCoreIdentityLeadsAndNoScopeLimitIsAdded() {
    // given
    var providers = List.of(CodiMessages.CLAUDE, CodiMessages.OPENAI);
    for (String provider : providers) {
      // when
      String system = CodiMessages.system(provider, true);
      // then: 핵심 정체성이 맨 앞이고, 범위 제한·특정 공급자 능력 표현이 없다
      assertThat(system).startsWith(CodiMessages.CORE);
      assertThat(system).doesNotContain("Claude의 능력", "학원 업무만", "학원 일만", "먼저 제안하고");
    }
    assertThat(CodiMessages.CORE).startsWith("당신은 코디입니다.")
        .contains("비서실장이자 개인 비서", "Feel to Real", "바로 직접 끝까지", "요청 밖에서 알아챈 할 일은 짧게 제안하고", "도구로 먼저 찾아 읽고", "승인 카드", "지금 요청을 따릅니다",
            "확인 필요", "사용자의 말투", "본인인 척", "AI이며 이를 숨기지 않습니다", "판단을 대신 내리지 않습니다");
    assertThat(CodiMessages.CORE.strip().lines().count()).isLessThanOrEqualTo(14L);
  }

  @Test
  void givenEitherProvider_whenBuildingSystem_thenProductHowToIsCheckedOnTheWebWithSource() {
    // given: 카메라로 비춘 물건의 사용법(원장 2026-12-13). 검색 여부는 모델이 정하고, 방식만 고정 지시에 둔다.
    var providers = List.of(CodiMessages.CLAUDE, CodiMessages.OPENAI);
    for (String provider : providers) {
      // when
      String system = CodiMessages.system(provider, false);
      // then
      assertThat(system).contains("사진 속 물건·기기의 사용법", "웹에서 확인", "상표·모델명", "제조사 공식 설명서", "짧은 단계", "찾은 곳");
    }
  }

  @Test
  void givenProvider_whenBuildingSystem_thenPrivacyLineNamesThatProviderOnly() {
    // given
    String claude = CodiMessages.system(CodiMessages.CLAUDE, false);
    // when
    String openai = CodiMessages.system(CodiMessages.OPENAI, false);
    // then
    assertThat(claude).contains("지금 답을 만드는 AI는 Anthropic의 Claude이며").doesNotContain("OpenAI");
    assertThat(openai).contains("지금 답을 만드는 AI는 OpenAI의 GPT이며").doesNotContain("Claude");
    assertThat(openai).contains("학습에 쓰지 않는", "금고").doesNotContain("SHA-256", "AES", "해시");
  }

  @Test
  void givenAnyUser_whenReadingSystemPrompt_thenAddressIsNeutralAndNoDirectorIsAssumed() {
    // given: 개인·강사·학생·학부모·사업자 누구나 같은 지시문을 받는다(원장 2026-12-10)
    String system = CodiMessages.system(CodiMessages.OPENAI, true);
    // when
    String core = CodiMessages.CORE;
    // then
    assertThat(core).contains("사용자가 정한 이름이나 직함", "직함 없이");
    assertThat(system).doesNotContain("원장님", "원장이", "원장에게", "원장의", "원장 ");
    assertThat(CodiNextSteps.INSTRUCTION).doesNotContain("원장");
  }

  @Test
  void givenEitherProvider_whenReadingSystem_thenDelegationIsOnlyDescribedInPhoneActionTool() {
    // given
    var providers = List.of(CodiMessages.CLAUDE, CodiMessages.OPENAI);
    for (String provider : providers) {
      // when
      String system = CodiMessages.system(provider, true);
      // then: 다른 비서 앱에 맡기는 일은 시스템 어디에도 없고 phone_action 설명에만 있다
      assertThat(system).doesNotContain("위임", "DELEGATE", "넘기", "다른 비서에게", "외부 비서", "맡기라고");
    }
    assertThat(CodiPhoneAction.DESCRIPTION).contains("다른 비서에게 맡기라고 할 때", "message 글만 받습니다");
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
    assertThat(memoryTool).contains("일에 관한 사실·결정·진행 중인 일", "사용자가 정한 호칭").doesNotContain("원장");
  }

  @Test
  void givenAssistantRoomRequest_whenReadingSystemPrompt_thenRoomIsF2RNotKakaoAndPostsNeedConsent() {
    // given: 「비서방에 나 대신 글 써」를 카카오톡 카드로 잘못 준비한 일(2026-12-11)
    String system = CodiMessages.system(CodiMessages.OPENAI, false);
    // when
    String phone = CodiPhoneAction.DESCRIPTION;
    // then
    assertThat(system).contains("비서방은 카카오톡 방이 아니라 F2R 안에서", "assistant_room_* 도구로 읽고 쓰며",
        "사용자가 승인해야 올라갑니다");
    assertThat(phone).contains("F2R 비서방은 카카오톡 방이 아니므로");
  }

  @Test
  void givenAssistantRoomRule_whenReadingBothEnginePrompts_thenOnlyFactsRemainAndScriptsAreGone() {
    // given: 원장 지적(2026-12-11) — 「정해진 매뉴얼대로 답해 이상하다」. 비서방 규칙은 사실만 남긴다.
    String chat = CodiMessages.system(CodiMessages.OPENAI, false);
    // when
    String agent = CodiAgentPrompt.SYSTEM;
    // then: 사실(비서방이 무엇인지·승인·relayedFrom·코디 이름)은 남고, 상황별 대본은 없다
    for (String system : java.util.List.of(chat, agent)) {
      assertThat(system).contains("코디가 쓰는 글은 코디 이름으로 씁니다", "relayedFrom에 그 비서 이름",
          "비서방에 참여한 비서(AI_CONNECTOR·AI_LINK)의 글과 코디 전달 글(RELAYED)은 사용자가 올리기 전에 승인한 글입니다");
      assertThat(system).doesNotContain("인용(>)으로 먼저 보여 주고 묻지 말고", "표로 만들지 말고",
          "「과제 목록」에 넣고", "맡기기(공유)로 넘기고", "번호로 말하지 마세요", "이름을 붙여 달라고 부탁하세요");
    }
  }

  @Test
  void givenReportRequest_whenReadingSystemPromptAndPhoneTool_thenCodiDoesTheWorkAndHandoffIsNeutral() {
    // given: 「보고서 만들어」에 코디가 다른 비서 위임 카드를 띄운 일(2026-12-11)
    String system = CodiMessages.system(CodiMessages.OPENAI, true);
    // when
    String phone = CodiPhoneAction.DESCRIPTION;
    // then: 코디는 일을 직접 하고, 넘기기 사실은 도구 설명 한 곳에만 있다
    assertThat(system).contains("직접 끝까지", "보고서", "시험 분석과 적중 리포트");
    assertThat(system).doesNotContain("지휘해", "코디의 중심은", "비서 앱에 일 맡기기");
    assertThat(phone).contains("사용자가 그 일을 다른 비서에게 맡기라고 할 때", "코디가 가진 도구로 할 수 없는 일일 때",
        "사용자의 Claude 요금제로 처리됩니다");
    assertThat(phone).contains("첨부 사진·파일 읽기, 분석·보고서·문서 작성", "message 글만 받습니다");
    assertThat(CodiScreens.INSTRUCTION).doesNotContain("메뉴 위치·주소를 설명하지 말고", "도구가 없을 때만");
    assertThat(CodiNextSteps.INSTRUCTION).doesNotContain("긍정적이고", "「결석」「미납」으로 시작하지 않으며")
        .contains("학생·학부모 이름을 넣지 않습니다", "계좌번호·카드번호는 대화에서 묻거나 받지 않습니다");
  }

  @Test
  void givenSystemPrompt_whenCheckingForPerRequestValues_thenNoDateOrTimeIsMixedIn() {
    // given
    String system = CodiMessages.system(CodiMessages.OPENAI, true);
    // when
    boolean hasDate = system.matches("(?s).*(?:20[0-9]{2}-[0-9]{2}-[0-9]{2}|[0-9]{1,2}:[0-9]{2}|현재 한국 시간).*");
    // then
    assertThat(hasDate).isFalse();
  }

  @Test
  void givenLateEveningInKorea_whenBuildingTimeLine_thenTomorrowIsTheNextKoreanDate() {
    // given: 한국 2026-12-12(토) 23:30 = UTC 14:30
    var clock = Clock.fixed(Instant.parse("2026-12-12T14:30:00Z"), ZoneOffset.UTC);
    // when
    String line = CodiMessages.today(clock);
    // then
    assertThat(line).isEqualTo("현재 한국 시간 2026-12-12 토요일 23:30 (내일 2026-12-13 일요일)");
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
    assertThat(a.getFirst().text()).isEqualTo(CodiMessages.system(CodiMessages.CLAUDE, false));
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
