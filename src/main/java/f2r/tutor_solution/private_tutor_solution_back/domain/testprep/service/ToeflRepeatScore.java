package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 「듣고 따라 말하기」 예상 점수(0~5). ETS 공개 채점표의 단계를 단어 비교로 옮긴 계산이며 AI를 부르지 않는다.
 * 5 그대로 / 4 기능어 한두 개나 내용어 하나 차이 / 3 내용어 절반 넘게 살아 있음 / 2 큰 부분 빠짐 / 1 몇 단어뿐 / 0 답 없음.
 */
final class ToeflRepeatScore {
  record Result(int score, List<String> missed, List<String> added) {}

  private static final Set<String> FUNCTION_WORDS = Set.of("a", "an", "the", "to", "of", "in", "on", "at", "for", "from", "by",
      "with", "and", "or", "but", "so", "as", "if", "is", "are", "was", "were", "be", "been", "am", "do", "does", "did", "have",
      "has", "had", "will", "would", "can", "could", "should", "may", "might", "must", "that", "this", "these", "those", "it",
      "its", "you", "your", "we", "our", "us", "they", "their", "them", "he", "his", "him", "she", "her", "i", "my", "me",
      "there", "here", "than", "then", "not", "no", "s", "ll", "re", "ve", "d", "t", "m");
  private static final Set<String> FILLERS = Set.of("um", "uh", "er", "erm", "hmm", "mm", "ah");
  private static final Map<String, String> SAME = Map.of("gonna", "going to", "wanna", "want to", "ok", "okay", "&", "and");
  private static final String[] ONES = {"zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
      "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen"};
  private static final String[] TENS = {"", "", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety"};

  private ToeflRepeatScore() {}

  /** clarity: 듣는 쪽이 매긴 알아듣기 정도 0~5(모르면 5로 둔다). 말소리가 흐리면 낱말이 맞아도 점수를 낮춘다. */
  static Result score(String prompt, String heard, int clarity) {
    List<String> want = words(prompt);
    List<String> got = words(heard);
    if (got.isEmpty() || want.isEmpty()) return new Result(0, want, List.of());
    boolean[] keptWant = new boolean[want.size()], keptGot = new boolean[got.size()];
    align(want, got, keptWant, keptGot);
    List<String> missed = rest(want, keptWant), added = rest(got, keptGot);
    long content = want.stream().filter(ToeflRepeatScore::content).count();
    long contentMissed = missed.stream().filter(ToeflRepeatScore::content).count();
    long functionMissed = missed.size() - contentMissed;
    long contentAdded = added.stream().filter(ToeflRepeatScore::content).count();
    double kept = content == 0 ? 1.0 * (want.size() - missed.size()) / want.size() : 1.0 * (content - contentMissed) / content;
    int score;
    if (missed.isEmpty() && added.isEmpty()) score = 5;
    else if (contentMissed <= 1 && contentAdded <= 1 && Math.max(functionMissed, added.size() - contentAdded) <= 2 && kept >= 0.5) score = 4;
    else if (kept > 0.5) score = 3;
    else if (kept > 0.2) score = 2;
    else if (missed.size() < want.size()) score = 1;
    else score = 0;
    if (score > 1 && clarity <= 1) score = 1;
    else if (score > 2 && clarity == 2) score = 2;
    else if (score > 3 && clarity == 3) score = 3;
    else if (score > 4 && clarity == 4) score = 4;
    return new Result(score, missed, added);
  }

  /** 비교용 낱말: 소문자, 문장부호 빼기, 숫자는 말로, 더듬는 소리는 뺀다. */
  static List<String> words(String text) {
    if (text == null) return List.of();
    var out = new ArrayList<String>();
    for (String raw : text.toLowerCase(Locale.ROOT).replace('’', '\'').replaceAll("(\\d),(\\d{3})", "$1$2")
        .replaceAll("(\\d+):00\\b", "$1").replaceAll("[^a-z0-9'&]+", " ").strip().split("\\s+")) {
      String w = raw.replaceAll("^'+|'+$", "");
      if (w.isEmpty() || FILLERS.contains(w)) continue;
      if (w.matches("\\d{1,4}")) out.addAll(Arrays.asList(spoken(Integer.parseInt(w)).split(" ")));
      else out.addAll(Arrays.asList(SAME.getOrDefault(w, w).split(" ")));
    }
    return out;
  }

  static String spoken(int n) {
    if (n < 20) return ONES[n];
    if (n < 100) return TENS[n / 10] + (n % 10 == 0 ? "" : " " + ONES[n % 10]);
    if (n < 1000) return ONES[n / 100] + " hundred" + (n % 100 == 0 ? "" : " " + spoken(n % 100));
    return spoken(n / 1000) + " thousand" + (n % 1000 == 0 ? "" : " " + spoken(n % 1000));
  }

  private static boolean content(String w) {
    return !FUNCTION_WORDS.contains(w);
  }

  private static List<String> rest(List<String> words, boolean[] kept) {
    var out = new ArrayList<String>();
    for (int i = 0; i < kept.length; i++) if (!kept[i]) out.add(words.get(i));
    return out;
  }

  /** 순서를 지키는 가장 긴 공통 낱말. */
  private static void align(List<String> a, List<String> b, boolean[] keptA, boolean[] keptB) {
    int[][] best = new int[a.size() + 1][b.size() + 1];
    for (int i = a.size() - 1; i >= 0; i--)
      for (int j = b.size() - 1; j >= 0; j--)
        best[i][j] = a.get(i).equals(b.get(j)) ? best[i + 1][j + 1] + 1 : Math.max(best[i + 1][j], best[i][j + 1]);
    for (int i = 0, j = 0; i < a.size() && j < b.size(); ) {
      if (a.get(i).equals(b.get(j))) { keptA[i++] = true; keptB[j++] = true; }
      else if (best[i + 1][j] >= best[i][j + 1]) i++;
      else j++;
    }
  }
}
