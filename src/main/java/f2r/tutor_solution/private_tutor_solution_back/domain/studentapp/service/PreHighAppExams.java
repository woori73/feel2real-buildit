package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpQuestion;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpQuestionRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighEnglishStore;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighGrammarBank;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighPart2Store;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighTimeLimits;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighPart6Store;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighVocabularyBank;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.PreHighWordGloss;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 예비고1·고2 디지털 영어 모의고사(1~7부)를 재원생 앱 배정 시험으로 쓰게 한다(2026-12-12, 12/26 재원생 실증).
 *
 * <ul>
 *   <li>1~7부 자료는 지금처럼 각 저장소(PreHigh*Store·Bank)에 그대로 두고 읽기만 한다. 그 화면·코드는 바꾸지 않는다.</li>
 *   <li>원장이 한 회차를 처음 배정할 때 그 회차만 tp_exams·tp_questions에 한 번 옮겨 적는다(대량 입력 없음).
 *       이후 응시·채점·해설·학생부 기록은 다른 배정 시험(TOEIC·iBT·어휘)과 같은 길을 쓴다.</li>
 *   <li>독해 문항 그림은 /testprep/img/prehigh/... 주소로 내려 준다({@link #image}). 해당 회차가 배정용으로 만들어진 뒤에만 열린다.</li>
 *   <li>원래 화면의 문항별 제한 시간(독해 묶음 시간·어휘 5초·어법 20초)은 회차 전체 제한 시간 하나로 합쳐진다.</li>
 * </ul>
 */
@Service
public class PreHighAppExams {
  private static final Logger log = LoggerFactory.getLogger(PreHighAppExams.class);
  public static final String KIND = TestPrepService.KIND_PREHIGH;
  public static final String CODE_PREFIX = "PREHIGH-";
  static final List<String> LETTERS = List.of("A", "B", "C", "D", "E");
  static final List<String> CIRCLED = List.of("①", "②", "③", "④", "⑤");
  static final String IMAGE_BASE = "/testprep/img/prehigh/";
  /** 2·6부 회차의 문항 수(독해 28 + 어휘 50). 목록을 그릴 때 회차 그림을 읽지 않으려고 저장소의 고정 구성을 쓴다. */
  private static final int PART2_QUESTIONS = PreHighPart2Store.READING_COUNT + PreHighPart2Store.WORD_COUNT;
  private static final Pattern CODE = Pattern.compile("PREHIGH-P([1-7])-(R(\\d{2})|C(\\d{2})([AB])|F(\\d{2}))");
  private static final Pattern IMAGE = Pattern.compile("p([1256])/r(\\d{2})/(\\d{1,2})-(question|passage)\\.webp");

  /** 부 번호와 이름(원장 지시 이름 그대로). */
  public static final List<String> PART_NAMES = List.of(
      "1부 · 고1 기출 독해·어휘", "2부 · 고1 실전 독해", "3부 · 내신 대비 어법", "4부 · 수능 어휘",
      "5부 · 고2 기출 독해·어휘", "6부 · 고2 실전 독해", "7부 · 고2 어휘");

  /** 배정 목록 한 줄. group은 원장 화면의 묶음(부) 이름이다. */
  public record Option(String examCode, String title, int questionCount, String group) {}

  /** 그 회차를 시험으로 옮길 때 쓰는 문항 한 개. answer는 1~5. */
  record Item(String section, String taskType, String prompt, String body, List<String> choices, int answer,
      String explanation) {}

  record Built(String title, int timeLimitSec, List<Item> items) {}

  private final PreHighEnglishStore store;
  private final PreHighPart2Store part2;
  private final PreHighPart6Store part6;
  private final PreHighGrammarBank grammar;
  private final PreHighVocabularyBank vocabulary;
  private final TpExamRepository exams;
  private final TpQuestionRepository questions;
  private final ObjectMapper json;
  private volatile PreHighWordGloss gloss;

  public PreHighAppExams(PreHighEnglishStore store, PreHighPart2Store part2, PreHighPart6Store part6,
      PreHighGrammarBank grammar, PreHighVocabularyBank vocabulary, TpExamRepository exams,
      TpQuestionRepository questions, ObjectMapper json) {
    this.store = store;
    this.part2 = part2;
    this.part6 = part6;
    this.grammar = grammar;
    this.vocabulary = vocabulary;
    this.exams = exams;
    this.questions = questions;
    this.json = json;
  }

  public static boolean isPreHigh(String examCode) {
    return examCode != null && examCode.startsWith(CODE_PREFIX);
  }

  /** 배정할 수 있는 1~7부 회차 전부(부 순서, 부 안에서는 회차 순서). 자료가 없는 회차는 빠진다. */
  public List<Option> options() {
    List<Option> list = new ArrayList<>();
    store.list().forEach(r -> list.add(option(1, "R", r.number(), PreHighEnglishStore.READING_COUNT + r.words())));
    part2.list().forEach(r -> list.add(option(2, "R", r.number(), PART2_QUESTIONS)));
    for (PreHighGrammarBank.ChapterInfo c : grammar.list()) {
      list.add(new Option(code(3, "C", c.number()) + "A", title(3, c.number() + "단원 1부"), PreHighGrammarBank.QUESTION_COUNT, PART_NAMES.get(2)));
      list.add(new Option(code(3, "C", c.number()) + "B", title(3, c.number() + "단원 2부"), PreHighGrammarBank.QUESTION_COUNT, PART_NAMES.get(2)));
    }
    grammar.finalRounds().forEach(r -> list.add(new Option(code(3, "F", r), title(3, "마무리 " + r + "회"),
        PreHighGrammarBank.QUESTION_COUNT, PART_NAMES.get(2))));
    IntStream.rangeClosed(1, PreHighVocabularyBank.ROUND_COUNT).forEach(n -> list.add(option(4, "R", n, PreHighVocabularyBank.QUESTION_COUNT)));
    store.listGrade2().forEach(r -> list.add(option(5, "R", r.number(), PreHighEnglishStore.READING_COUNT + r.words())));
    part6.list().forEach(r -> list.add(option(6, "R", r.number(), PART2_QUESTIONS)));
    IntStream.rangeClosed(1, PreHighVocabularyBank.GRADE_TWO_ROUND_COUNT).forEach(n -> list.add(option(7, "R", n, PreHighVocabularyBank.QUESTION_COUNT)));
    return list;
  }

  /**
   * 배정용 시험을 돌려준다. 이미 만들어 둔 회차면 그대로, 처음이면 그 회차 하나만 만든다.
   * 없는 회차·잘못된 코드면 빈 값.
   */
  @Transactional
  public Optional<TpExam> ensure(String examCode) {
    Optional<TpExam> existing = exams.findByExamCode(examCode);
    if (existing.isPresent()) return existing.filter(e -> KIND.equals(e.getKind()) && "PUBLISHED".equals(e.getStatus()));
    Built built = build(examCode);
    if (built == null || built.items().isEmpty()) return Optional.empty();
    TpExam exam = exams.save(TpExam.create(examCode, KIND, built.title(), "예비고1 디지털 영어 모의고사",
        "feel2real.co.kr 예비고1·고2 디지털 영어 모의고사 회차를 재원생 앱 배정용으로 옮긴 시험입니다.",
        built.timeLimitSec(), "PUBLISHED"));
    List<TpQuestion> rows = new ArrayList<>();
    for (int i = 0; i < built.items().size(); i++) {
      Item it = built.items().get(i);
      rows.add(TpQuestion.create(exam.getExamId(), it.section(), it.taskType(), it.prompt(), it.body(),
          writeChoices(it.choices()), LETTERS.get(it.answer() - 1), it.explanation(), i + 1, 1));
    }
    questions.saveAll(rows);
    return Optional.of(exam);
  }

  /**
   * 이미 만든 회차의 해설을 지금 자료의 해설로 바꾼다(원장 승인 2026-12-15: 6부 상세 해설·2부 보기별 오답 이유·어휘 오답 해설 반영).
   * 해설 칸만 바꾸고 문항·보기·정답·응시 기록은 그대로 둔다. 문항 수가 다르거나 한 문항이라도 정답이 다르면
   * 다른 자료로 만든 회차로 보고 손대지 않는다. 바꾼 문항 수를 돌려준다.
   */
  public int refreshExplanations(TpExam exam) {
    Built built = build(exam.getExamCode());
    if (built == null) return 0;
    List<TpQuestion> rows = questions.findByExamIdOrderByOrderNoAsc(exam.getExamId());
    if (rows.size() != built.items().size()) return 0;
    for (int i = 0; i < rows.size(); i++) {
      if (!LETTERS.get(built.items().get(i).answer() - 1).equals(rows.get(i).getAnswerKey())) return 0;
    }
    List<TpQuestion> changed = new ArrayList<>();
    for (int i = 0; i < rows.size(); i++) {
      String explanation = built.items().get(i).explanation();
      if (explanation != null && !explanation.equals(rows.get(i).getExplanation())) {
        rows.get(i).setExplanation(explanation);
        changed.add(rows.get(i));
      }
    }
    questions.saveAll(changed);
    return changed.size();
  }

  /** 배포(기동) 뒤 한 번: 이미 만든 예비고1 회차 전부의 해설을 맞춘다. 같으면 아무것도 바꾸지 않는다. */
  @EventListener(ApplicationReadyEvent.class)
  public void refreshAllExplanations() {
    int total = 0;
    for (TpExam exam : exams.findByKindAndStatusOrderByExamIdAsc(KIND, "PUBLISHED")) {
      try {
        total += refreshExplanations(exam);
      } catch (RuntimeException e) {
        log.warn("예비고1 해설 갱신 실패 {}: {}", exam.getExamCode(), e.getMessage());
      }
    }
    if (total > 0) log.info("예비고1 배정 시험 해설 {}문항 갱신", total);
  }

  /** 독해 문항 그림(webp). 배정용으로 만든 회차의 그림만 연다. 없으면 null. */
  public byte[] image(String path) {
    Matcher m = IMAGE.matcher(path == null ? "" : path);
    if (!m.matches()) return null;
    int part = Integer.parseInt(m.group(1));
    int round = Integer.parseInt(m.group(2));
    int number = Integer.parseInt(m.group(3));
    if (exams.findByExamCodeAndStatus(code(part, "R", round), "PUBLISHED").isEmpty()) return null;
    PreHighEnglishStore.Round content = reading(part, round);
    if (content == null || number < 1 || number > content.reading().size()) return null;
    PreHighEnglishStore.Reading r = content.reading().get(number - 1);
    String encoded = "question".equals(m.group(4)) ? r.image() : r.passage();
    return encoded == null ? null : java.util.Base64.getDecoder().decode(encoded);
  }

  Built build(String examCode) {
    Matcher m = CODE.matcher(examCode == null ? "" : examCode);
    if (!m.matches()) return null;
    int part = Integer.parseInt(m.group(1));
    return switch (part) {
      case 1, 2, 5, 6 -> m.group(3) == null ? null : readingRound(part, Integer.parseInt(m.group(3)));
      case 3 -> grammarRound(m);
      case 4, 7 -> m.group(3) == null ? null : vocabularyRound(part, Integer.parseInt(m.group(3)));
      default -> null;
    };
  }

  private Built readingRound(int part, int round) {
    PreHighEnglishStore.Round content = reading(part, round);
    if (content == null) return null;
    List<Item> items = new ArrayList<>();
    for (int i = 0; i < content.reading().size(); i++) {
      PreHighEnglishStore.Reading r = content.reading().get(i);
      String prefix = IMAGE_BASE + "p" + part + "/r" + two(round) + "/" + (i + 1);
      String body = (r.passage() == null ? "" : "[[img:" + prefix + "-passage.webp]]\n") + "[[img:" + prefix + "-question.webp]]";
      items.add(new Item("READING", "READ_PASSAGE", "그림 속 문제를 읽고 알맞은 답을 고르세요.", body, CIRCLED, r.answer(),
          r.explanation()));
    }
    for (PreHighEnglishStore.Word w : content.words()) {
      items.add(new Item("VOCAB", "VOCAB_E2S", w.text(), null, w.choices(), w.answer(),
          gloss().meaningExplanation(w.text(), w.choices().get(w.answer() - 1), w.choices(), w.answer())));
    }
    int seconds = PreHighTimeLimits.readingSeconds(part) + content.words().size() * PreHighTimeLimits.wordSeconds(part);
    return new Built(title(part, round + "회"), minutes(seconds), items);
  }

  private Built grammarRound(Matcher m) {
    String key;
    String name;
    if (m.group(4) != null) {
      int chapter = Integer.parseInt(m.group(4));
      String half = "A".equals(m.group(5)) ? "1" : "2";
      key = chapter + "-" + half;
      name = chapter + "단원 " + half + "부";
    } else {
      int round = Integer.parseInt(m.group(6));
      key = "final-" + round;
      name = "마무리 " + round + "회";
    }
    PreHighGrammarBank.Exam exam = grammar.get(key);
    if (exam == null) return null;
    List<Item> items = exam.questions().stream().map(q -> new Item("GRAMMAR", "READ_PASSAGE", q.instruction(), q.text(),
        q.choices(), q.answer(), grammarExplanation(q))).toList();
    return new Built(title(3, name), minutes(items.size() * PreHighTimeLimits.GRAMMAR_SECONDS), items);
  }

  private Built vocabularyRound(int part, int round) {
    List<PreHighVocabularyBank.Question> list = vocabulary.get(part, round);
    if (list == null) return null;
    int seconds = 0;
    List<Item> items = new ArrayList<>();
    for (PreHighVocabularyBank.Question q : list) {
      seconds += PreHighTimeLimits.vocabularySeconds(part == 7, q.sentence() != null);
      if (q.sentence() == null) {
        items.add(new Item("VOCAB", "VOCAB_E2S", q.term(), null, q.choices(), q.answer(),
            gloss().meaningExplanation(q.term(), q.meaning(), q.choices(), q.answer())));
      } else {
        items.add(new Item("VOCAB", "VOCAB_CLOZE", "빈칸에 알맞은 말을 고르세요.", q.sentence(), q.choices(), q.answer(),
            gloss().clozeExplanation(q.completed(), q.translation(), q.meaning(), q.choices(), q.answer())));
      }
    }
    return new Built(title(part, round + "회"), minutes(seconds), items);
  }

  /** 어휘 해설 사전(처음 쓸 때 한 번 만든다). */
  private PreHighWordGloss gloss() {
    PreHighWordGloss current = gloss;
    if (current == null) gloss = current = PreHighWordGloss.from(vocabulary, part2, part6);
    return current;
  }

  static String grammarExplanation(PreHighGrammarBank.Question q) {
    List<String> lines = new ArrayList<>();
    if (q.completed() != null) lines.add(q.completed());
    if (q.translation() != null) lines.add(q.translation());
    if (q.principle() != null) lines.add("[원리] " + q.principle());
    if (q.evidence() != null) lines.add("[근거] " + q.evidence());
    // 보기별 오답 이유: 결과 화면이 학생이 고른 보기의 줄을 「왜 틀렸나요」로 보여 준다(exam_check.js whyWrongLine).
    List<String> wrong = new ArrayList<>();
    for (int i = 0; q.reasons() != null && i < q.reasons().size() && i < CIRCLED.size(); i++) {
      String reason = q.reasons().get(i);
      if (i + 1 != q.answer() && reason != null && !reason.isBlank()) wrong.add(CIRCLED.get(i) + " " + reason.strip());
    }
    if (!wrong.isEmpty()) {
      lines.add("[오답 분석]");
      lines.addAll(wrong);
    }
    return String.join("\n", lines);
  }

  private PreHighEnglishStore.Round reading(int part, int round) {
    return switch (part) {
      case 1 -> store.get(round);
      case 2 -> part2.get(round);
      case 5 -> store.getGrade2(round);
      case 6 -> part6.get(round);
      default -> null;
    };
  }

  private Option option(int part, String type, int round, int count) {
    return new Option(code(part, type, round), title(part, round + "회"), count, PART_NAMES.get(part - 1));
  }

  static String code(int part, String type, int number) {
    return CODE_PREFIX + "P" + part + "-" + type + two(number);
  }

  static String title(int part, String round) {
    return "예비고1 모의고사 " + PART_NAMES.get(part - 1) + " " + round;
  }

  private static String two(int n) {
    return String.format(Locale.ROOT, "%02d", n);
  }

  /** 분 단위로 올린다(최소 1분). */
  static int minutes(int seconds) {
    return Math.max(60, (int) Math.ceil(seconds / 60.0) * 60);
  }

  private String writeChoices(List<String> choices) {
    try {
      return json.writeValueAsString(choices);
    } catch (Exception e) {
      throw new IllegalStateException("선택지를 저장하지 못했습니다.", e);
    }
  }
}
