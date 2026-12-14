package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiPromptGuard;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * 원장 코디 시스템 머리말과 코디 쪽 도구 설명의 금지어 검사(2026-12-14 원장 지시).
 * 코디가 잘못하면 규칙·금지·대본을 붙이지 말고 원인(데이터·도구·기억)을 고친다. 이 검사를 우회·완화하려면 원장 승인이 필요하다.
 * 글자 수 상한 검사는 2026-12-14 「현재 모든 제한 전부 철거」로 없앴다.
 */
class CodiPromptGuardTest {

  /** 코디 쪽 머리말만 검사한다. 뒤에 붙는 서버 안내문(SERVER_GUIDE)은 Claude 앱이 받는 것과 같은 서버 글이라 여기서 빼고 본다. */
  static List<String> systems() {
    return List.of(CodiMessages.system(CodiMessages.CLAUDE, true), CodiMessages.system(CodiMessages.CLAUDE, false),
        CodiMessages.system(CodiMessages.OPENAI, true), CodiMessages.system(CodiMessages.OPENAI, false))
        .stream().map(s -> s.replace(CodiMessages.SERVER_GUIDE, "")).toList();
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
  void givenConnectedTurn_whenSystemBuilt_thenOnlyFactualHeader() {
    // given / when
    String system = CodiMessages.system(CodiMessages.OPENAI, true);
    // then: 정체성·원장과 승인 카드·공급자·화면/추천 버튼 표시 사실만 있다
    assertThat(system).isEqualTo(CodiMessages.HEADER + CodiMessages.ACADEMY + "지금 답하는 AI: " + CodiMessages.OPENAI + ".\n"
        + CodiScreens.INSTRUCTION + CodiNextSteps.INSTRUCTION + CodiMessages.SERVER_GUIDE);
    assertThat(CodiMessages.system(CodiMessages.OPENAI, false)).doesNotContain(CodiMessages.ACADEMY)
        .doesNotContain(CodiMessages.SERVER_GUIDE);
  }
}
