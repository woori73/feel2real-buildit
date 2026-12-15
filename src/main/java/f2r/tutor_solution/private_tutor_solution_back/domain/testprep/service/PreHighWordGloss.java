package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 예비고1 어휘 문항 해설(2026-12-15). 어휘 자료 전체(4·7부 어휘, 2·6부 어휘 문항)에서 「단어 = 뜻」 사전을 만들어
 * 학생이 고른 오답 보기가 무엇인지(그 뜻의 단어, 그 단어의 뜻)를 [오답 분석] 줄로 쓴다.
 * 사전에 없는 보기는 「~의 뜻이 아닙니다」만 쓴다(지어내지 않는다).
 */
public final class PreHighWordGloss {
  static final List<String> CIRCLED = List.of("①", "②", "③", "④", "⑤");

  private final Map<String, String> meaningOf = new HashMap<>();
  private final Map<String, Set<String>> termsOf = new HashMap<>();

  /** 사전에 「단어 = 뜻」 한 쌍을 넣는다. 같은 단어가 또 나오면 처음 뜻을 쓴다. */
  public PreHighWordGloss add(String term, String meaning) {
    if (blank(term) || blank(meaning)) return this;
    meaningOf.putIfAbsent(key(term), meaning.strip());
    termsOf.computeIfAbsent(meaning.strip(), m -> new LinkedHashSet<>()).add(term.strip());
    return this;
  }

  /** 어휘 자료 전체(4부 50회·7부 40회)와 2·6부 어휘 문항으로 만든 사전. */
  public static PreHighWordGloss from(PreHighVocabularyBank bank, PreHighPart2Store part2, PreHighPart6Store part6) {
    PreHighWordGloss gloss = new PreHighWordGloss();
    if (bank != null) {
      for (int part : new int[] {4, 7}) {
        for (int round = 1; round <= PreHighVocabularyBank.ROUND_COUNT; round++) {
          List<PreHighVocabularyBank.Question> list = bank.get(part, round);
          if (list != null) list.forEach(q -> gloss.add(q.term(), q.meaning()));
        }
      }
    }
    if (part2 != null) part2.list().forEach(info -> addWords(gloss, part2.words(info.number())));
    if (part6 != null) part6.list().forEach(info -> addWords(gloss, part6.words(info.number())));
    return gloss;
  }

  private static void addWords(PreHighWordGloss gloss, List<PreHighEnglishStore.Word> words) {
    words.forEach(w -> gloss.add(w.text(), w.choices().get(w.answer() - 1)));
  }

  /**
   * 뜻 고르기(영단어 → 우리말 뜻) 해설.
   * 「nursery = 탁아소」 다음 [오답 분석]에 정답을 뺀 보기마다 「① 극도의 피로: exhaustion의 뜻입니다. nursery는 ‘탁아소’입니다.」
   */
  public String meaningExplanation(String term, String meaning, List<String> choices, int answer) {
    List<String> lines = new ArrayList<>();
    lines.add(term + " = " + meaning);
    lines.add("[오답 분석]");
    for (int i = 0; i < choices.size() && i < CIRCLED.size(); i++) {
      if (i + 1 == answer) continue;
      String choice = choices.get(i);
      List<String> owners = termsOf.getOrDefault(choice.strip(), Set.of()).stream()
          .filter(t -> !key(t).equals(key(term))).limit(2).toList();
      String why = owners.isEmpty() ? term + "의 뜻이 아닙니다." : String.join(" · ", owners) + "의 뜻입니다.";
      lines.add(CIRCLED.get(i) + " " + choice + ": " + why + " " + term + "는 ‘" + meaning + "’입니다.");
    }
    return String.join("\n", lines);
  }

  /**
   * 빈칸 고르기(문장 → 영단어) 해설. 완성 문장·해석 다음 [오답 분석]에
   * 「① absorb: ‘흡수하다’라는 뜻이라 빈칸에 맞지 않습니다. 빈칸에는 ‘고용하다’(employ)가 와야 합니다.」
   */
  public String clozeExplanation(String completed, String translation, String meaning, List<String> choices, int answer) {
    List<String> lines = new ArrayList<>();
    if (!blank(completed)) lines.add(completed);
    if (!blank(translation)) lines.add(translation);
    lines.add("[오답 분석]");
    String key = choices.get(answer - 1);
    String need = "빈칸에는 " + (blank(meaning) ? key : "‘" + meaning + "’(" + key + ")") + "가 와야 합니다.";
    for (int i = 0; i < choices.size() && i < CIRCLED.size(); i++) {
      if (i + 1 == answer) continue;
      String choice = choices.get(i);
      String own = meaningOf.get(key(choice));
      lines.add(CIRCLED.get(i) + " " + choice + ": " + (own == null ? "" : "‘" + own + "’라는 뜻이라 빈칸에 맞지 않습니다. ") + need);
    }
    return String.join("\n", lines);
  }

  /** 사전에 든 단어 수(점검용). */
  public int size() {
    return meaningOf.size();
  }

  private static String key(String term) {
    return term.strip().toLowerCase(Locale.ROOT);
  }

  private static boolean blank(String s) {
    return s == null || s.isBlank();
  }

  /** 테스트·점검용: 사전 한 단어의 뜻. */
  String meaning(String term) {
    return meaningOf.get(key(term));
  }

  /** 테스트·점검용: 그 뜻을 가진 단어들(넣은 순서). */
  Map<String, Set<String>> owners() {
    return new LinkedHashMap<>(termsOf);
  }
}
