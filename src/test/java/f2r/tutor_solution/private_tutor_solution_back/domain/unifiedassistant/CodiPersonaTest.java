package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.*;

import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 캐시 앞부분 안정성과 남은 지시문(압축·기억·예전 작업 엔진)의 중립 호칭. 원장 코디 머리말 검사는 CodiPromptGuardTest. */
class CodiPersonaTest {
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
    assertThat(memoryTool).contains("사용자 자신과 사용자의 일", "일에 관한 사실·결정·진행 중인 일", "습관·일정").doesNotContain("원장");
  }

  @Test
  void givenAssistantRoomRule_whenReadingBothEnginePrompts_thenOnlyFactsRemainAndScriptsAreGone() {
    // given: 원장 지적(2026-12-11) — 「정해진 매뉴얼대로 답해 이상하다」. 비서방 규칙은 사실만 남긴다.
    // when
    String agent = CodiAgentPrompt.SYSTEM;
    // then: 사실(비서방이 무엇인지·승인·relayedFrom·코디 이름)은 남고, 상황별 대본은 없다
    for (String system : java.util.List.of(agent)) {
      assertThat(system).contains("코디가 쓰는 글은 코디 이름으로 씁니다", "relayedFrom에 그 비서 이름",
          "비서방에 참여한 비서(AI_CONNECTOR·AI_LINK)의 글과 코디 전달 글(RELAYED)은 사용자가 올리기 전에 승인한 글입니다");
      assertThat(system).doesNotContain("인용(>)으로 먼저 보여 주고 묻지 말고", "표로 만들지 말고",
          "「과제 목록」에 넣고", "맡기기(공유)로 넘기고", "번호로 말하지 마세요", "이름을 붙여 달라고 부탁하세요");
    }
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
    // 시스템 머리말은 사실만(2026-12-14)
  }
}
