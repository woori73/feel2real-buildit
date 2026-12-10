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
    assertThat(CodiMessages.PERSONA).contains("또 다른 나", "원장님", "확인 필요", "사용자의 말투", "승인 뒤에만",
        "본인인 척", "지난번 말씀하신 대로", "무엇이든 돕습니다", "동반자", "AI이며 이를 숨기지 않고",
        "판단을 대신 내리지 않고", "관계를 대신하거나 멀어지게 하지 않습니다");
    assertThat(CodiMessages.PERSONA.strip().lines().count()).isBetween(4L, 8L);
    assertThat(system).doesNotContain("학원 업무만", "학원 일만");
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
