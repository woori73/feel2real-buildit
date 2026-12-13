package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiPromptGuard;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 원장 코디 시스템 머리말과 코디 쪽 도구 설명의 금지어·크기 검사(2026-12-14 원장 지시).
 * 코디가 잘못하면 규칙·금지·대본을 붙이지 말고 원인(데이터·도구·기억)을 고친다. 이 검사를 우회·완화하려면 원장 승인이 필요하다.
 */
class CodiPromptGuardTest {
  /** 정적 시스템 머리말(기억·이번 턴 맥락 제외) 상한: 정리 뒤 크기 + 10%(caps.properties). */
  static final int SYSTEM_CAP = CodiPromptGuard.cap("owner.system");
  /** 코디 쪽 도구 설명(phone_action·기억·결석 예약) 합계 상한: 정리 뒤 크기 + 10%(caps.properties). */
  static final int TOOL_DESCRIPTION_CAP = CodiPromptGuard.cap("owner.codiToolDescriptions");

  static List<String> systems() {
    return List.of(CodiMessages.system(CodiMessages.CLAUDE, true), CodiMessages.system(CodiMessages.CLAUDE, false),
        CodiMessages.system(CodiMessages.OPENAI, true), CodiMessages.system(CodiMessages.OPENAI, false));
  }

  static List<String> toolDescriptions() {
    var out = new ArrayList<String>();
    out.add(CodiPhoneAction.DESCRIPTION);
    out.addAll(CodiPromptGuard.descriptions(CodiPhoneAction.schema()));
    out.addAll(CodiPromptGuard.descriptions(CodiMemories.definition()));
    out.addAll(CodiPromptGuard.descriptions(CodiScheduledAbsences.definition()));
    return out;
  }

  @Test
  void givenOwnerSystemAndTools_whenScanned_thenNoProhibitionPhrasing() {
    // given
    var texts = new ArrayList<String>(systems());
    texts.add(CodiScreens.INSTRUCTION);
    texts.add(CodiNextSteps.INSTRUCTION);
    texts.add(CodiPhoneAction.readinessNote(true));
    texts.add(CodiPhoneAction.readinessNote(false));
    texts.addAll(toolDescriptions());
    // when
    var hits = new ArrayList<String>();
    for (String text : texts) hits.addAll(CodiPromptGuard.violations("owner", text));
    // then
    assertThat(hits).isEmpty();
  }

  @Test
  void givenOwnerSystem_whenMeasured_thenWithinSizeCap() {
    // given / when
    int longest = systems().stream().mapToInt(String::length).max().orElseThrow();
    // then
    System.out.println("codi-guard owner.system=" + longest);
    assertThat(longest).isLessThanOrEqualTo(SYSTEM_CAP);
  }

  @Test
  void givenOwnerCodiTools_whenMeasured_thenWithinSizeCap() {
    // given / when
    int total = CodiPromptGuard.totalChars(toolDescriptions());
    // then
    System.out.println("codi-guard owner.codiToolDescriptions=" + total);
    assertThat(total).isLessThanOrEqualTo(TOOL_DESCRIPTION_CAP);
  }

  @Test
  void givenConnectedTurn_whenSystemBuilt_thenOnlyFactualHeader() {
    // given / when
    String system = CodiMessages.system(CodiMessages.OPENAI, true);
    // then: 정체성·공급자·화면/추천 버튼 형식·원장과 승인 카드 사실만 있다
    assertThat(system).startsWith(CodiMessages.HEADER).contains(CodiMessages.OPENAI)
        .contains(CodiScreens.INSTRUCTION).contains(CodiNextSteps.INSTRUCTION).endsWith(CodiMessages.ACADEMY);
    assertThat(CodiMessages.system(CodiMessages.OPENAI, false)).doesNotContain(CodiMessages.ACADEMY);
  }
}
