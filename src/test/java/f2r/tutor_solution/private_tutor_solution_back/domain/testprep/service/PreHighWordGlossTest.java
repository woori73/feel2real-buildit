package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PreHighWordGlossTest {

  @Test
  @DisplayName("given 사전 when 뜻 고르기 해설을 만들면 then [오답 분석]에 정답을 뺀 보기마다 그 뜻의 단어, 사전에 없으면 「~의 뜻이 아닙니다」")
  void meaningExplanation_namesOwnerWordOfEachWrongChoice() {
    // given
    var gloss = new PreHighWordGloss().add("nursery", "탁아소").add("exhaustion", "극도의 피로").add("interior", "내부");
    // when
    String text = gloss.meaningExplanation("nursery", "탁아소", List.of("극도의 피로", "내부", "걱정", "변천", "탁아소"), 5);
    // then
    assertThat(text).startsWith("nursery = 탁아소\n[오답 분석]\n");
    assertThat(text).contains("① 극도의 피로: exhaustion의 뜻입니다. nursery는 ‘탁아소’입니다.");
    assertThat(text).contains("② 내부: interior의 뜻입니다.");
    assertThat(text).contains("③ 걱정: nursery의 뜻이 아닙니다.");
    assertThat(text).doesNotContain("⑤");
  }

  @Test
  @DisplayName("given 사전 when 빈칸 해설을 만들면 then 완성 문장·해석 다음 보기마다 그 단어의 뜻과 빈칸에 와야 할 말")
  void clozeExplanation_givesMeaningOfEachWrongChoice() {
    // given
    var gloss = new PreHighWordGloss().add("absorb", "흡수하다").add("employ", "고용하다");
    // when
    String text = gloss.clozeExplanation("The bakery will employ five assistants.", "빵집은 다섯 명을 고용할 것이다.", "고용하다",
        List.of("absorb", "cope", "employ"), 3);
    // then
    assertThat(text).startsWith("The bakery will employ five assistants.\n빵집은 다섯 명을 고용할 것이다.\n[오답 분석]\n");
    assertThat(text).contains("① absorb: ‘흡수하다’라는 뜻이라 빈칸에 맞지 않습니다. 빈칸에는 ‘고용하다’(employ)가 와야 합니다.");
    assertThat(text).contains("② cope: 빈칸에는 ‘고용하다’(employ)가 와야 합니다.");
    assertThat(text).doesNotContain("③");
  }

  @Test
  @DisplayName("given 실제 어휘 자료 when 사전을 만들면 then 4·7부와 2·6부 어휘가 들어가고 같은 단어는 처음 뜻을 쓴다")
  void from_loadsAllVocabularySources() throws Exception {
    // given
    var json = new ObjectMapper();
    var bank = new PreHighVocabularyBank(json);
    // when
    var gloss = PreHighWordGloss.from(bank, new PreHighPart2Store(json), new PreHighPart6Store(json));
    // then
    assertThat(gloss.size()).isGreaterThan(4000);
    assertThat(gloss.meaning("nursery")).isEqualTo("탁아소");
    assertThat(gloss.meaning("NURSERY")).isEqualTo("탁아소");
  }

  @Test
  @DisplayName("given 사전 when 독해 해설에 [어휘]를 붙이면 then 6글자 이상 사전 낱말만 나온 순서대로, 끝을 뗀 꼴도 찾고 뜻은 2개까지")
  void withVocabulary_appendsDictionaryWordsInOrder() {
    // given
    var gloss = new PreHighWordGloss().add("deliver", "배달하다").add("appreciate", "이해하다").add("appreciate", "감사하다")
        .add("appreciate", "감상하다").add("patience", "인내심").add("book", "예약하다").add("carry", "나르다");
    // when
    String text = gloss.withVocabulary("정답 ① 근거: notices will be delivered, we appreciate your patience, book carried");
    // then
    assertThat(text).isEqualTo("정답 ① 근거: notices will be delivered, we appreciate your patience, book carried\n"
        + "[어휘] deliver 배달하다 · appreciate 이해하다, 감사하다 · patience 인내심 · carry 나르다");
  }

  @Test
  @DisplayName("given 이미 [어휘] 줄이 있거나 맞는 낱말이 없는 해설 when [어휘]를 붙이면 then 해설을 그대로 돌려준다")
  void withVocabulary_keepsExplanationWhenAlreadyGlossedOrNoMatch() {
    // given
    var gloss = new PreHighWordGloss().add("deliver", "배달하다");
    String glossed = "deliver 문장\n[어휘] deliver 전달하다";
    // when / then
    assertThat(gloss.withVocabulary(glossed)).isSameAs(glossed);
    assertThat(gloss.withVocabulary("정답 ② 근거 문장")).isEqualTo("정답 ② 근거 문장");
    assertThat(gloss.withVocabulary(null)).isNull();
  }

  @Test
  @DisplayName("given 사전 낱말이 많은 해설 when [어휘]를 붙이면 then 8개까지만 쓴다")
  void withVocabulary_limitsToEightWords() {
    // given
    var gloss = new PreHighWordGloss();
    var words = List.of("abandon", "absorb", "accuse", "adjust", "admire", "afford", "allocate", "analyze", "appoint");
    words.forEach(w -> gloss.add(w, w + "뜻"));
    // when
    String text = gloss.withVocabulary(String.join(" ", words));
    // then
    assertThat(text).contains("allocate allocate뜻 · analyze analyze뜻").doesNotContain("appoint appoint뜻");
  }

  @Test
  @DisplayName("given 여러 끝 꼴 when 원형 후보를 만들면 then -ies·-ed·-ing·겹자음 꼴에서 원형을 찾는다")
  void forms_stripsCommonEndings() {
    // given / when / then
    assertThat(PreHighWordGloss.forms("studies")).contains("study");
    assertThat(PreHighWordGloss.forms("reduced")).contains("reduce");
    assertThat(PreHighWordGloss.forms("admitting")).contains("admit");
    assertThat(PreHighWordGloss.forms("observing")).contains("observe");
  }
}
