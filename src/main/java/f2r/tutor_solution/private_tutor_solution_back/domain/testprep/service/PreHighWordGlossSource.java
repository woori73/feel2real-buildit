package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import org.springframework.stereotype.Component;

/** 예비고1 어휘 해설 사전 한 벌(처음 쓸 때 만든다). 공개 풀이 화면(2·4·6·7부)이 함께 쓴다. */
@Component
public class PreHighWordGlossSource {
  private final PreHighVocabularyBank bank;
  private final PreHighPart2Store part2;
  private final PreHighPart6Store part6;
  private volatile PreHighWordGloss gloss;

  public PreHighWordGlossSource(PreHighVocabularyBank bank, PreHighPart2Store part2, PreHighPart6Store part6) {
    this.bank = bank;
    this.part2 = part2;
    this.part6 = part6;
  }

  public PreHighWordGloss get() {
    PreHighWordGloss current = gloss;
    if (current == null) gloss = current = PreHighWordGloss.from(bank, part2, part6);
    return current;
  }
}
