package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ReviewView;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighEnglishStore.Round;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighSheet.Answer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import org.springframework.stereotype.Component;

/**
 * 예비고1 모의고사 응시 기록의 해설(2026-12-12). 저장한 답안지(부·회차·문항별 고른 답·정답)에 문항 자료
 * (독해 그림·지문·해설, 어법·어휘 문제·보기·해설)를 붙여 내신 해설 화면과 같은 모양(ReviewView)으로 만든다.
 * <ul>
 *   <li>문항 번호(orderNo)·문항 id(questionId)는 답안지 순서 1, 2, 3…(독해 → 어휘). 화면 번호(예: 독해 18번)는 문제 글 첫 줄에 쓴다.</li>
 *   <li>그림은 내신 해설 화면의 고정 그림 방식([[img:/naesin/prehigh/…webp]] + images)으로 함께 보낸다(따로 그림 요청 없음).</li>
 *   <li>문항 자료가 없으면(회차가 내려감) 답·정답만 보이고 「문항 자료를 찾을 수 없습니다」로 적는다.</li>
 * </ul>
 */
@Component
public class PreHighReviewBuilder {

  public static final String KIND = TestPrepService.KIND_NAESIN;
  static final String MISSING = "문항 자료를 찾을 수 없습니다.";
  static final String DISCLAIMER = "F2R 예비고1 디지털 영어 모의고사 연습 점수이며 실제 시험 점수가 아닙니다.";
  private static final String[] LETTERS = {"A", "B", "C", "D", "E"};
  private static final List<String> CIRCLES = List.of("①", "②", "③", "④", "⑤");

  private final PreHighEnglishStore store;
  private final PreHighPart2Store part2;
  private final PreHighPart6Store part6;
  private final PreHighGrammarBank grammar;
  private final PreHighVocabularyBank vocabulary;

  public PreHighReviewBuilder(PreHighEnglishStore store, PreHighPart2Store part2, PreHighPart6Store part6,
      PreHighGrammarBank grammar, PreHighVocabularyBank vocabulary) {
    this.store = store;
    this.part2 = part2;
    this.part6 = part6;
    this.grammar = grammar;
    this.vocabulary = vocabulary;
  }

  /** 응시 기록의 시험 코드: prehigh:p{부}:r{회차}(3부는 prehigh:p3:{시험 이름}). */
  public static String examCode(int part, String round) {
    return "prehigh:p" + part + ":" + (part == 3 ? round : "r" + round);
  }

  /** 시험 코드에서 부를 읽는다. 예비고1 코드가 아니면 0. */
  public static int partOf(String examCode) {
    if (examCode == null || !examCode.startsWith("prehigh:p") || examCode.length() < 11) return 0;
    char c = examCode.charAt(9);
    return c >= '1' && c <= '7' && examCode.charAt(10) == ':' ? c - '0' : 0;
  }

  /** 시험 코드에서 회차(3부는 시험 이름)를 읽는다. */
  public static String roundOf(String examCode) {
    String rest = examCode.substring(11);
    return partOf(examCode) == 3 ? rest : rest.substring(1);
  }

  /** 응시 기록 제목: 「예비고1 영어 2부 · 고1 실전 독해 3회」. */
  public String title(int part, String round) {
    String name = switch (part) {
      case 1 -> "고1 기출 6문항 + 어휘 " + round + "회";
      case 2 -> "고1 실전 독해 " + round + "회";
      case 3 -> "어법 · " + grammarTitle(round);
      case 4 -> "고1 어휘 " + round + "회";
      case 5 -> "고2 기출 6문항 + 어휘 " + round + "회";
      case 6 -> "고2 실전 독해 " + round + "회";
      case 7 -> "고2 어휘 " + round + "회";
      default -> round;
    };
    return "예비고1 영어 " + part + "부 · " + name;
  }

  /** 화면 문항 이름: 「독해 18번」「어휘 3번」「어법 5번」. */
  public static String label(int part, Answer a) {
    return switch (a.section()) {
      case PreHighSheet.READING -> "독해 " + readingNo(part, a.number()) + "번";
      case PreHighSheet.GRAMMAR -> "어법 " + a.number() + "번";
      default -> "어휘 " + a.number() + "번";
    };
  }

  /** 2·6부 독해는 시험지 번호 18~45, 그 밖은 1부터. */
  static int readingNo(int part, int number) {
    return part == 2 || part == 6 ? PreHighPart2Store.FIRST_NUMBER + number - 1 : number;
  }

  /** 문항 선택지 번호 1~5 → 채점 글자 A~E(0 = 무응답 → null). */
  public static String letter(int choice) {
    return choice >= 1 && choice <= 5 ? LETTERS[choice - 1] : null;
  }

  /** 오답 유형(새 응시 기록의 틀린 문항 칩 제목): 독해는 해설 첫 줄의 유형, 어법은 단원 주제, 어휘는 단어. */
  public String topic(int part, String round, Answer a) {
    Content c = content(part, round, a, false, new HashMap<>(), new LinkedHashMap<>(), 0);
    return c == null ? label(part, a) : label(part, a) + (c.topic().isBlank() ? "" : " · " + c.topic());
  }

  /**
   * 해설을 만든다. withImages=false면 그림 없이(점검 저장 때 틀린 문항만 다시 구할 때) 가볍게 만든다.
   * score·maxScore는 응시 기록의 점수 그대로 보여 준다.
   */
  public ReviewView review(int part, String round, String title, String submittedAt, List<Answer> answers, Integer score,
      Integer maxScore, boolean withImages) {
    Map<String, String> images = new LinkedHashMap<>();
    Map<String, String> keys = new HashMap<>();
    List<ReviewItem> items = new ArrayList<>();
    for (int i = 0; i < answers.size(); i++) {
      Answer a = answers.get(i);
      int order = i + 1;
      Content c = content(part, round, a, withImages, keys, images, order);
      String prompt = label(part, a) + (c == null ? "\n" + MISSING : c.prompt().isBlank() ? ""
          : c.prompt().startsWith("\n") ? c.prompt() : " · " + c.prompt());
      items.add(new ReviewItem((long) order, sectionName(a.section()), "PREHIGH_MC5", prompt, c == null ? null : c.body(),
          null, c == null ? CIRCLES : c.choices(), letter(a.chosen()), letter(a.answer()), a.correct(), true,
          c == null ? null : c.explanation(), order, null, null));
    }
    long correct = answers.stream().filter(Answer::correct).count();
    Double accuracy = answers.isEmpty() ? null : Math.round(correct * 1000.0 / answers.size()) / 10.0;
    return new ReviewView(null, title, KIND, submittedAt, false, null, accuracy, List.of(), items, DISCLAIMER, score,
        maxScore, null, withImages ? images : null);
  }

  private static String sectionName(String section) {
    return switch (section) {
      case PreHighSheet.READING -> "독해";
      case PreHighSheet.GRAMMAR -> "어법";
      default -> "어휘";
    };
  }

  /** 문항 한 개의 문제 글(prompt)·지문(body)·보기·해설·유형. 자료가 없으면 null. */
  record Content(String prompt, String body, List<String> choices, String explanation, String topic) {}

  private Content content(int part, String round, Answer a, boolean withImages, Map<String, String> keys,
      Map<String, String> images, int order) {
    try {
      return switch (a.section()) {
        case PreHighSheet.READING -> reading(round(part, round), a.number(), withImages, keys, images, order);
        case PreHighSheet.WORD -> word(round(part, round), a.number());
        case PreHighSheet.GRAMMAR -> grammar(round, a.number());
        case PreHighSheet.VOCAB -> vocab(part, round, a.number());
        default -> null;
      };
    } catch (RuntimeException e) {
      return null; // 자료가 바뀌었거나 내려간 회차: 답·정답만 보인다
    }
  }

  private Round round(int part, String round) {
    int n = Integer.parseInt(round);
    return switch (part) {
      case 1 -> store.get(n);
      case 2 -> part2.get(n);
      case 5 -> store.getGrade2(n);
      case 6 -> part6.get(n);
      default -> null;
    };
  }

  private static Content reading(Round round, int number, boolean withImages, Map<String, String> keys,
      Map<String, String> images, int order) {
    var item = round.reading().get(number - 1);
    String question = withImages ? image(item.image(), "q" + order, keys, images) : "";
    String passage = item.passage() == null ? null
        : withImages ? image(item.passage(), "p" + order, keys, images) : "";
    String explanation = item.explanation() == null ? "" : item.explanation();
    return new Content("\n" + question, passage, CIRCLES, explanation, headType(explanation));
  }

  /** 같은 그림(공통 지문)은 한 번만 보낸다. */
  private static String image(String base64, String name, Map<String, String> keys, Map<String, String> images) {
    if (base64 == null) return "";
    String path = keys.computeIfAbsent(base64, b -> "/naesin/prehigh/" + name + ".webp");
    images.putIfAbsent(path, base64);
    return "[[img:" + path + "]]";
  }

  /** 해설 첫 줄 「정답 ③ · 빈칸 추론 (3점)」의 유형. 없으면 빈 글. */
  static String headType(String explanation) {
    String first = explanation == null ? "" : explanation.strip().lines().findFirst().orElse("");
    int dot = first.indexOf('·');
    if (!first.startsWith("정답") || dot < 0) return "";
    return first.substring(dot + 1).replaceAll("\\(\\d+점\\)\\s*$", "").strip();
  }

  private static Content word(Round round, int number) {
    var w = round.words().get(number - 1);
    return new Content("다음 단어의 뜻으로 알맞은 것을 고르세요.\n" + w.text(), null, w.choices(),
        "단어 뜻: " + w.text() + " = " + w.choices().get(w.answer() - 1), w.text());
  }

  private Content grammar(String exam, int number) {
    var q = grammar.get(exam).questions().get(number - 1);
    StringJoiner exp = new StringJoiner("\n");
    line(exp, "완성 문장", q.completed());
    line(exp, "문장 해석", q.translation());
    line(exp, "어법 원리", q.principle());
    line(exp, "유형별 풀이 전략", q.strategy());
    line(exp, "이 문항의 판단 근거", q.evidence());
    if (q.reasons() != null) {
      for (int i = 0; i < q.reasons().size(); i++) line(exp, CIRCLES.get(i), q.reasons().get(i));
    }
    return new Content(q.instruction() == null ? "" : q.instruction(), q.text(), q.choices(), exp.toString(),
        q.topic() == null ? "" : q.topic());
  }

  private Content vocab(int part, String round, int number) {
    var q = vocabulary.get(part, Integer.parseInt(round)).get(number - 1);
    boolean cloze = q.sentence() != null;
    StringJoiner exp = new StringJoiner("\n");
    line(exp, q.idiom() ? "숙어 뜻" : "단어 뜻", q.term() + " = " + q.meaning());
    line(exp, "완성 문장", q.completed());
    line(exp, "문장 번역", q.translation());
    return new Content((cloze ? "빈칸에 들어갈 표현을 고르세요.\n" + q.sentence() : "영어 단어의 뜻을 고르세요.\n" + q.term()),
        null, q.choices(), exp.toString(), q.term());
  }

  private String grammarTitle(String exam) {
    var e = grammar.get(exam);
    return e == null ? exam : e.title();
  }

  private static void line(StringJoiner out, String label, String text) {
    if (text != null && !text.isBlank()) out.add(label + ": " + text.strip());
  }
}
