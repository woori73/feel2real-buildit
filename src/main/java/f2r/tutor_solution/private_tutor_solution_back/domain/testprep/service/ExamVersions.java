package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExam;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpExamVersion;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.entity.TpQuestion;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamVersionRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpQuestionRepository;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class ExamVersions {
  static final ZoneId KST = ZoneId.of("Asia/Seoul");
  static final Pattern IMAGE = Pattern.compile("\\[\\[img:(/naesin/[-a-z0-9/]+\\.webp)\\]\\]");
  private final TpExamRepository exams;
  private final TpQuestionRepository questions;
  private final TpExamVersionRepository versions;
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;

  public record Snapshot(String examCode, String title, String subtitle, int timeLimitSec,
      List<Question> questions, Map<String, String> images) {
    TpExam asExam(Long id) {
      TpExam exam = TpExam.create(examCode, TestPrepService.KIND_NAESIN, title, subtitle, null, timeLimitSec, "PUBLISHED");
      exam.setExamId(id);
      return exam;
    }

    int maxScore() {
      return questions.stream().map(Question::points).filter(java.util.Objects::nonNull)
          .mapToInt(Integer::intValue).sum();
    }
  }

  public record Question(Long id, String section, String taskType, String prompt, String body, String audioMode,
      List<String> choices, List<String> choiceIds, String answerKey, Boolean autoScore, String explanation,
      Integer order, Integer points, String koHelpJson) {

    TpQuestion asQuestion(Long examId, String choicesJson) {
      TpQuestion q = TpQuestion.create(examId, section, taskType, prompt, body, choicesJson, answerKey,
          explanation, order, points == null ? 0 : points);
      q.setQuestionId(id);
      q.setAudioMode(audioMode);
      q.setAutoScore(autoScore);
      q.setPoints(points);
      q.setKoHelpJson(koHelpJson);
      return q;
    }

    String answerLetters(String raw) {
      if (raw == null || choiceIds.isEmpty()) return raw;
      return Pattern.compile("[,\\s]+").splitAsStream(raw.strip()).map(id -> {
        int index = choiceIds.indexOf(id);
        return index < 0 ? "?" : String.valueOf((char) ('A' + index));
      }).collect(Collectors.joining(","));
    }
  }

  public record Version(TpExamVersion row, Snapshot snapshot) {
    public String hash() { return row.getContentHash(); }
    public Long id() { return row.getVersionId(); }
    public int number() { return row.getVersionNo(); }
  }

  public record QuestionEdit(String prompt, String bodyText, List<String> choices, String answerKey,
      String explanation, Integer points) {}

  public record Revision(int versionNo, String versionHash) {}

  @Transactional
  public Revision editQuestion(AuthenticatedPrincipal principal, String examCode, Long questionId, QuestionEdit edit) {
    if (principal == null || !"ADMIN".equals(principal.role())) throw new AccessDeniedException("관리자만 시험 원본을 수정할 수 있습니다.");
    Long examId = lockPublishedExam(examCode);
    var question = questions.findById(questionId).filter(q -> examId.equals(q.getExamId()))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "시험 문항을 찾을 수 없습니다."));
    String answer = edit.answerKey() == null ? "" : edit.answerKey().strip().toUpperCase(java.util.Locale.ROOT);
    var letters = Pattern.compile(",").splitAsStream(answer).map(String::strip).sorted().toList();
    if (!Boolean.TRUE.equals(question.getAutoScore()) || edit.prompt() == null || edit.prompt().isBlank()
        || edit.choices() == null || edit.choices().size() != 5
        || edit.choices().stream().anyMatch(c -> c == null || c.isBlank())
        || letters.isEmpty() || letters.stream().anyMatch(key -> !key.matches("[A-E]"))
        || letters.stream().distinct().count() != letters.size()
        || edit.points() == null || edit.points() < 1 || edit.points() > 20) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "발문, 보기 5개, 정답(A~E), 배점(1~20)을 확인해 주세요.");
    }
    // Seed old published rows before editing, then write the revised snapshot in the same transaction.
    capture(examId);
    question.setPrompt(edit.prompt().strip());
    question.setBodyText(edit.bodyText());
    question.setChoicesJson(encode(edit.choices()));
    question.setAnswerKey(String.join(",", letters));
    question.setTaskType(letters.size() > 1 ? TestPrepService.TASK_NAESIN_MULTI : "NAESIN_MC5");
    question.setExplanation(edit.explanation());
    question.setPoints(edit.points());
    questions.flush();
    var version = capture(examId);
    return new Revision(version.number(), version.hash());
  }

  @Transactional
  public Version captureLatest(String examCode) {
    return capture(lockPublishedExam(examCode));
  }

  private Long lockPublishedExam(String examCode) {
    // Lock before reading any live data, so parallel publishers and drafts serialize version numbering.
    List<Long> ids = jdbc.queryForList(
        "select exam_id from tp_exams where exam_code=? and kind='NAESIN' and status='PUBLISHED' for update",
        Long.class, examCode);
    if (ids.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "게시된 내신 시험을 찾을 수 없습니다.");
    return ids.getFirst();
  }

  private Version capture(Long examId) {
    TpExam exam = exams.findById(examId).orElseThrow();
    List<Question> items = questions.findByExamIdOrderByOrderNoAsc(examId).stream()
        .sorted(Comparator.comparing(TpQuestion::getOrderNo).thenComparing(TpQuestion::getQuestionId))
        .map(this::freeze).toList();
    if (items.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "시험에 문항이 없습니다.");
    Map<String, String> images = new TreeMap<>();
    for (Question q : items) {
      captureImages(q.prompt(), images);
      captureImages(q.body(), images);
      captureImages(q.explanation(), images);
      q.choices().forEach(choice -> captureImages(choice, images));
    }
    Snapshot snapshot = new Snapshot(exam.getExamCode(), exam.getTitle(), exam.getSubtitle(),
        exam.getTimeLimitSec(), items, images);
    String payload = encode(snapshot);
    String hash = sha256(payload);
    var previous = versions.findFirstByExamIdOrderByVersionNoDesc(examId);
    if (previous.isPresent() && hash.equals(previous.get().getContentHash())) {
      return new Version(previous.get(), snapshot);
    }
    int next = previous.map(row -> row.getVersionNo() + 1).orElse(1);
    var row = versions.saveAndFlush(new TpExamVersion(examId, next, hash, payload, LocalDateTime.now(KST)));
    jdbc.batchUpdate("insert into tp_exam_version_questions(version_id, question_id) values (?, ?)",
        items.stream().map(q -> new Object[]{row.getVersionId(), q.id()}).toList());
    return new Version(row, snapshot);
  }

  @Transactional(readOnly = true)
  public Version get(Long id) {
    var row = versions.findById(id)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "시험 버전을 찾을 수 없습니다."));
    try {
      return new Version(row, json.readValue(row.getSnapshotJson(), Snapshot.class));
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("시험 버전을 읽을 수 없습니다.", e);
    }
  }

  Map<Long, Integer> marks(Long attemptId) {
    Map<Long, Integer> result = new java.util.HashMap<>();
    jdbc.query("""
        select question_id,new_points from tp_attempt_question_marks where attempt_id=? order by mark_id
        """, (org.springframework.jdbc.core.RowCallbackHandler) rs ->
        result.put(rs.getLong(1), rs.getObject(2, Integer.class)), attemptId);
    return result;
  }

  List<TpQuestion> questions(Version version) {
    return version.snapshot().questions().stream()
        .map(q -> q.asQuestion(version.row().getExamId(), encode(q.choices()))).toList();
  }

  private Question freeze(TpQuestion q) {
    try {
      List<String> choices = q.getChoicesJson() == null || q.getChoicesJson().isBlank() ? List.of()
          : json.readValue(q.getChoicesJson(), new TypeReference<List<String>>() {});
      List<String> ids = IntStream.range(0, choices.size())
          .mapToObj(i -> q.getQuestionId() + "-" + (char) ('A' + i)).toList();
      return new Question(q.getQuestionId(), q.getSection(), q.getTaskType(), q.getPrompt(), q.getBodyText(),
          q.getAudioMode(), choices, ids, q.getAnswerKey(), q.getAutoScore(), q.getExplanation(), q.getOrderNo(),
          q.getPoints(), q.getKoHelpJson());
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("시험 보기를 읽을 수 없습니다.", e);
    }
  }

  private static void captureImages(String text, Map<String, String> images) {
    if (text == null) return;
    IMAGE.matcher(text).results().forEach(match -> images.computeIfAbsent(match.group(1), ExamVersions::readImage));
  }

  private static String readImage(String path) {
    try (var input = new ClassPathResource("static" + path).getInputStream()) {
      byte[] bytes = input.readAllBytes();
      if (ImageIO.read(new java.io.ByteArrayInputStream(bytes)) == null) {
        throw new IOException("지원하지 않는 그림");
      }
      return Base64.getEncoder().encodeToString(bytes);
    } catch (IOException e) {
      throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "시험 그림을 읽을 수 없습니다: " + path, e);
    }
  }

  private String encode(Object value) {
    try {
      return json.writeValueAsString(value);
    } catch (JsonProcessingException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String sha256(String payload) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
          .digest(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
