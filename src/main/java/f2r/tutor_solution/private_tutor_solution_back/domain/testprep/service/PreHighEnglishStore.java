package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class PreHighEnglishStore {
  public static final int ROUND_COUNT = 35;
  private static final int LEGACY_ROUND_COUNT = 25;
  private static final int GRADE2_ROUND_COUNT = 36;
  private static final int LEGACY_GRADE2_ROUND_COUNT = 48;
  private static final String GRADE2_PACKAGE = "part5-revised.json";
  public static final int READING_COUNT = 6;
  public static final int MAX_PACKAGE_BYTES = 32 * 1024 * 1024;

  public record Reading(String image, String passage, int answer, String explanation, List<Mark> marks) {}
  public record Mark(String part, String kind, int x, int y, int width, int height) {
    boolean valid(boolean hasPassage) {
      return ("question".equals(part) || "passage".equals(part) && hasPassage)
          && ("evidence".equals(kind) || "answer".equals(kind) && "question".equals(part))
          && x >= 0 && y >= 0 && width > 0 && height > 0
          && (long) x + width <= 10_000 && (long) y + height <= 10_000;
    }
  }
  public record Word(String text, List<String> choices, int answer) {}
  public record Round(int number, List<Reading> reading, List<Word> words) {}
  public record RoundInfo(int number, int words) {}

  /** 1·5부 독해 [어휘] 줄을 사람이 고른 것(2026-12-19). 키 「부-회-문항」(예 1-1-1), 값은 「[어휘] 」 뒤 글. 빈 글이면 줄을 붙이지 않는다. */
  static final String READING_VOCABULARY = "pre-high-english/reading-vocabulary.json";

  public record ExplanationRow(int round, int item, String explanation, String served) {}

  private final ObjectMapper json;
  private Map<String, String> readingVocabulary;
  private final Path directory;
  private volatile List<Round> rounds = List.of();
  private volatile List<Round> grade2Rounds = List.of();
  private PreHighWordGlossSource glossSource;
  private volatile List<Round> glossedRounds;
  private volatile List<Round> glossedGrade2Rounds;

  public PreHighEnglishStore(ObjectMapper json,
      @Value("${app.pre-high-english.dir:${user.home}/pre-high-english}") String directory) throws IOException {
    this.json = json;
    this.directory = Path.of(directory);
    this.readingVocabulary = loadReadingVocabulary(json);
    Path current = this.directory.resolve("rounds.json");
    if (Files.isRegularFile(current)) rounds = readPackage(Files.readAllBytes(current), false, false);
    Path revisedGrade2 = this.directory.resolve(GRADE2_PACKAGE);
    Path legacyGrade2 = this.directory.resolve("part5.json");
    // Keep the previous package readable for an application rollback during deployment.
    if (Files.isRegularFile(revisedGrade2)) {
      grade2Rounds = readPackage(Files.readAllBytes(revisedGrade2), true, false);
    } else if (Files.isRegularFile(legacyGrade2)) {
      grade2Rounds = readPackage(Files.readAllBytes(legacyGrade2), true, true);
    }
  }

  public Round get(int number) {
    List<Round> current = glossedRounds;
    return get(current != null ? current : glossed(false), number);
  }

  public Round getGrade2(int number) {
    List<Round> current = glossedGrade2Rounds;
    return get(current != null ? current : glossed(true), number);
  }

  /** 응시 중인 회차와 같은 사본을 돌려주도록 한 번만 만든다(controller가 같은 Round인지 비교한다). */
  private synchronized List<Round> glossed(boolean grade2) {
    if (grade2) {
      if (glossedGrade2Rounds == null) glossedGrade2Rounds = withVocabulary(grade2Rounds, 5);
      return glossedGrade2Rounds;
    }
    if (glossedRounds == null) glossedRounds = withVocabulary(rounds, 1);
    return glossedRounds;
  }

  /**
   * 1·5부 독해 해설에 [어휘] 줄을 붙인 사본(올린 자료 파일은 그대로 둔다). 사람이 고른 줄(reading-vocabulary.json)이 있으면 그것을,
   * 없으면 사전(PreHighWordGloss)으로 만든 줄을 쓴다. 해설에 이미 [어휘] 줄이 있으면 그대로다.
   */
  List<Round> withVocabulary(List<Round> source, int part) {
    PreHighWordGloss gloss = glossSource == null ? null : glossSource.get();
    if (gloss == null && readingVocabulary.isEmpty()) return source;
    return source.stream().map(round -> {
      List<Reading> items = new java.util.ArrayList<>();
      for (int i = 0; i < round.reading().size(); i++) {
        Reading item = round.reading().get(i);
        items.add(new Reading(item.image(), item.passage(), item.answer(),
            vocabulary(item.explanation(), part, round.number(), i + 1, gloss), item.marks()));
      }
      return new Round(round.number(), List.copyOf(items), round.words());
    }).toList();
  }

  private String vocabulary(String explanation, int part, int round, int item, PreHighWordGloss gloss) {
    if (explanation == null || explanation.contains("[어휘]")) return explanation;
    String chosen = readingVocabulary.get(part + "-" + round + "-" + item);
    if (chosen != null) return chosen.isBlank() ? explanation : explanation.stripTrailing() + "\n[어휘] " + chosen.strip();
    return gloss == null ? explanation : gloss.withVocabulary(explanation);
  }

  /** 관리자 점검용: 1부(part=1)·5부(part=5) 독해 해설 원문과 학생에게 보이는 해설. 그림은 주지 않는다. */
  public List<ExplanationRow> explanations(int part) {
    List<Round> raw = part == 5 ? grade2Rounds : rounds;
    List<ExplanationRow> rows = new java.util.ArrayList<>();
    for (Round round : raw) {
      Round shown = part == 5 ? getGrade2(round.number()) : get(round.number());
      for (int i = 0; i < round.reading().size(); i++) {
        rows.add(new ExplanationRow(round.number(), i + 1, round.reading().get(i).explanation(),
            shown.reading().get(i).explanation()));
      }
    }
    return rows;
  }

  /** 테스트용: 사람이 고른 [어휘] 줄을 바꾼다. */
  synchronized void useReadingVocabulary(Map<String, String> chosen) {
    readingVocabulary = Map.copyOf(chosen);
    glossedRounds = null;
    glossedGrade2Rounds = null;
  }

  static Map<String, String> loadReadingVocabulary(ObjectMapper json) throws IOException {
    var resource = new ClassPathResource(READING_VOCABULARY);
    if (!resource.exists()) return Map.of();
    try (var in = resource.getInputStream()) {
      Map<String, String> loaded = json.readValue(in,
          json.getTypeFactory().constructMapType(Map.class, String.class, String.class));
      return loaded == null ? Map.of() : Map.copyOf(loaded);
    }
  }

  @Autowired(required = false)
  synchronized void setGlossSource(PreHighWordGlossSource glossSource) {
    this.glossSource = glossSource;
    glossedRounds = null;
    glossedGrade2Rounds = null;
  }

  private static Round get(List<Round> current, int number) {
    return number >= 1 && number <= current.size() ? current.get(number - 1) : null;
  }

  public List<RoundInfo> list() {
    return describe(rounds);
  }

  public List<RoundInfo> listGrade2() {
    return describe(grade2Rounds);
  }

  private static List<RoundInfo> describe(List<Round> rounds) {
    return rounds.stream().map(round -> new RoundInfo(round.number(), round.words().size())).toList();
  }

  public synchronized void install(byte[] contents) throws IOException {
    rounds = save(contents, "rounds.json", false);
    glossedRounds = null;
  }

  public synchronized void installGrade2(byte[] contents) throws IOException {
    grade2Rounds = save(contents, GRADE2_PACKAGE, true);
    glossedGrade2Rounds = null;
  }

  private List<Round> save(byte[] contents, String filename, boolean grade2) throws IOException {
    List<Round> replacement = readPackage(contents, grade2, false);
    Files.createDirectories(directory);
    Path incoming = Files.createTempFile(directory, "rounds-", ".json");
    try {
      Files.write(incoming, contents);
      Files.move(incoming, directory.resolve(filename), StandardCopyOption.REPLACE_EXISTING,
          StandardCopyOption.ATOMIC_MOVE);
    } finally {
      Files.deleteIfExists(incoming);
    }
    return replacement;
  }

  private List<Round> readPackage(byte[] contents, boolean grade2, boolean allowLegacyGrade2) throws IOException {
    if (contents.length > MAX_PACKAGE_BYTES) throw new IllegalArgumentException("자료 용량이 너무 큽니다.");
    List<Round> data = json.readerForListOf(Round.class).readValue(contents);
    int count = data == null ? 0 : data.size();
    boolean validCount = grade2
        ? count == GRADE2_ROUND_COUNT || allowLegacyGrade2 && count == LEGACY_GRADE2_ROUND_COUNT
        : count == ROUND_COUNT || count == LEGACY_ROUND_COUNT;
    if (!validCount) {
      throw new IllegalArgumentException(grade2 ? "5부는 36회입니다." : "회차 25개 또는 35개가 필요합니다.");
    }
    int number = 0;
    for (Round round : data) {
      if (round == null || round.number() != ++number || round.reading() == null
          || round.reading().size() != READING_COUNT || round.words() == null
          || grade2 && round.words().size() != 15 || round.words().size() < 5 || round.words().size() > 100) {
        throw new IllegalArgumentException("회차, 독해 문항 수 또는 어휘 문항 수를 확인해 주세요.");
      }
      for (Reading item : round.reading()) {
        if (item == null || !isWebp(item.image()) || (item.passage() != null && !isWebp(item.passage()))
            || !validAnswer(item.answer()) || item.explanation() == null || item.explanation().isBlank()
            || item.marks() != null && (item.marks().size() > 30 || item.marks().stream()
                .anyMatch(mark -> mark == null || !mark.valid(item.passage() != null)))) {
          throw new IllegalArgumentException("독해 문항 자료를 확인해 주세요.");
        }
      }
      for (Word item : round.words()) {
        if (item == null || item.text() == null || item.text().isBlank() || !validAnswer(item.answer())
            || item.choices() == null || item.choices().size() != 5
            || item.choices().stream().anyMatch(choice -> choice == null || choice.isBlank())
            || new HashSet<>(item.choices()).size() != 5) {
          throw new IllegalArgumentException("어휘 문항 자료를 확인해 주세요.");
        }
      }
    }
    return List.copyOf(data);
  }

  private static boolean validAnswer(int answer) { return answer >= 1 && answer <= 5; }

  private static boolean isWebp(String image) {
    if (image == null || image.length() > 300_000) return false;
    byte[] bytes = Base64.getDecoder().decode(image);
    return bytes.length >= 12 && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
        && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
  }
}
