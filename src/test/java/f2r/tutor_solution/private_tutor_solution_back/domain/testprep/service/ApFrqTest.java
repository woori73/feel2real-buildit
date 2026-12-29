package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.SectionScore;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ApFrqTest {
  private static final String EXPLANATION = "글 길잡이\n\n채점 기준\n(a)(i) [1점] Draws a correctly labeled graph. 그래프를 그린다\n(a)(ii) [1점] Shows the price P1.\n(b) [1점] States that output falls and explains.\n\n예시 답안\n(a) See graph. [1점]";
  private static final String PNG = "data:image/png;base64,iVBORw0KGgo=";

  @Test
  @DisplayName("given 해설의 채점 기준 when 항목을 읽으면 then 1점 줄만 차례대로 나오고 그 수가 만점이다")
  void rubric() {
    // given: EXPLANATION
    // when
    var points = ApFrq.points(EXPLANATION);
    // then
    assertThat(points).extracting(ApFrq.Point::part).containsExactly("(a)(i)", "(a)(ii)", "(b)");
    assertThat(ApFrq.max("AP_MICRO_FRQ", EXPLANATION)).isEqualTo(3);
    assertThat(ApFrq.max("AP_LANG_ARGUMENT", EXPLANATION)).isEqualTo(6);
    assertThat(ApFrq.is("AP_LANG_ARGUMENT")).isFalse();
    assertThat(ToeflRubric.scored("AP_MACRO_FRQ")).isTrue();
  }

  @Test
  @DisplayName("given 글과 그림이 든 답 when 나누면 then 그림은 png·jpeg만 받고, 다른 모양은 글이나 빈 답이 된다")
  void answer() {
    // given
    String saved = "{\"frq\":1,\"text\":\"Output falls.\",\"images\":[\"" + PNG + "\",\"data:image/svg+xml;base64,AAAA\",\"https://example.com/a.png\",\"data:image/png;base64,A\"]}";
    // when
    var answer = ApFrq.answer(saved);
    // then
    assertThat(answer.text()).isEqualTo("Output falls.");
    assertThat(answer.pictures()).containsExactly(new ApFrq.Picture("image/png", "iVBORw0KGgo="));
    assertThat(ApFrq.answer("plain words").text()).isEqualTo("plain words");
    assertThat(ApFrq.answer("{\"frq\":1,").text()).isEmpty();
  }

  @Test
  @DisplayName("given 항목별 채점 결과 when 읽으면 then 합이 점수이고, 항목이 다르거나 0·1이 아니면 받지 않는다")
  void grade() throws Exception {
    // given
    var rubric = ApFrq.points(EXPLANATION);
    String good = "{\"points\":[{\"part\":\"(a) (i)\",\"got\":1,\"why\":\"축 이름이 있습니다\"},{\"part\":\"(a)(ii)\",\"got\":0,\"why\":\"P1이 없습니다\"},{\"part\":\"(b)\",\"got\":1,\"why\":\"까닭이 있습니다\"}],\"why\":\"좋습니다\",\"good\":[\"그래프\"],\"fix\":[],\"next\":\"P1을 적으세요\"}";
    // when
    var g = ToeflGrader.readFrq(good, rubric);
    // then
    assertThat(g.score()).isEqualTo(2);
    assertThat(g.feedback().points()).hasSize(3).last().satisfies(p -> assertThat(p.part()).isEqualTo("(b)"));
    assertThatThrownBy(() -> ToeflGrader.readFrq(good.replace("\"got\":0", "\"got\":2"), rubric)).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> ToeflGrader.readFrq(good, rubric.subList(0, 2))).isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> ToeflGrader.readFrq(good.replace("\"(b)\"", "\"(c)\""), rubric)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("given 한 소문항에 1점 항목이 둘 when 읽으면 then 둘 다 차례대로 센다")
  void samePartTwice() throws Exception {
    // given
    var rubric = ApFrq.points("채점 기준\n(c) [1점] Identifies the $12 subsidy.\n(c) [1점] Explains the incentive.\n\n만점 답안\n(c) $12.");
    // when
    var g = ToeflGrader.readFrq("{\"points\":[{\"part\":\"(c)\",\"got\":1,\"why\":\"12달러\"},{\"part\":\"(c)\",\"got\":0,\"why\":\"까닭 없음\"}]}", rubric);
    // then
    assertThat(g.score()).isEqualTo(1);
    assertThat(g.feedback().points()).extracting(p -> p.got()).containsExactly(1, 0);
  }

  @Test
  @DisplayName("given 경제 시험의 원점수 when 환산하면 then 객관식 67점과 서술형 33점으로 나눈다")
  void weights() {
    // given
    var mc = new SectionScore("MC", 60, 60, 60, 45, 75.0, null, null, null);
    var frq = new SectionScore("ESSAY", 3, 0, 3, 0, null, null, null, null);
    // when
    var scaled = ApScores.scaled(List.of(mc, frq), 14, 20, ApScores.mcMax("AP_MICRO_FRQ"));
    // then
    assertThat(scaled).extracting(SectionScore::scaled).containsExactly(50, 23);
    assertThat(scaled).extracting(SectionScore::scaleMax).containsExactly(67, 33);
    assertThat(ApScores.mcMax("AP_LANG_ARGUMENT")).isEqualTo(45);
    assertThat(List.of("AP_CALCBC_FRQ", "AP_STAT_FRQ", "AP_CHEM_FRQ", "AP_PHYS1_FRQ")).allMatch(t -> ApScores.mcMax(t) == 50);
    assertThat(ApScores.mcMax("AP_PSYCH_FRQ")).isEqualTo(67);
  }
}
