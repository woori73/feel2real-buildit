package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentExamResult;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.repository.StudentExamResultRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentExamAppService;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller.NaesinTestPageController;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiStudentModels;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiStudentPhone;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * 학생 코디 도구 세 개(원장 결정 2026-12-10, 12/26 재원생 파일럿). 두 공급자(OpenAI 함수 호출·Claude 도구)가 같은 정의를 쓴다.
 * <ul>
 *   <li>{@value #MOCK_EXAMS}: 내 디지털 모의고사(배정된 시험·상태·점수·틀린 문항·앱 링크). 재원생 앱 첫 화면과 같은 자료(StudentExamAppService).</li>
 *   <li>{@value #MATERIALS}: 내 학습 자료(우리 학교 디지털 내신문제·학원 수업 범위와 숙제·채점된 학습지). 읽기만.</li>
 *   <li>{@value CodiStudentPhone#TOOL}: 휴대폰 기능 카드(원장 phone_action과 같은 카드·같은 승인 규칙, 학원 기기 제외).</li>
 * </ul>
 * 학생은 로그인 정보(접속 코드의 사업체·학생 번호)로만 정해진다. 모델 인자에는 학생 번호가 없고, 있어도 쓰지 않는다.
 * 원장 F2R 도구(다른 학생·장부·수납·학부모 연락처·학원 보관함·출결 쓰기)는 여기 없다. 결과에는 학생 이름·원장 메모를 넣지 않고
 * 전화번호·메일 주소는 가린다.
 */
@Component
public class StudentCodiTools {
  public static final String MOCK_EXAMS = "student_mock_exams";
  public static final String MATERIALS = "student_materials";
  static final String LINKS_CARD = "STUDENT_LINKS";
  static final String APP_HOME = "/naesintest/app";
  static final int MAX_RESULTS = 5;
  static final int MAX_ITEMS = 10;
  static final int MAX_WRONG = 20;

  static final List<CodiStudentModels.ToolSpec> SPECS = List.of(
      new CodiStudentModels.ToolSpec(MOCK_EXAMS,
          "로그인한 학생 본인의 디지털 모의고사(원장님이 배정한 시험)를 봅니다. 시험별 상태(NOT_STARTED 아직 안 봄·IN_PROGRESS 푸는 중·"
              + "SUBMITTED 제출함·CLOSED 응시 기간 외), 점수, 제출한 시험의 틀린 문항(번호·유형·내 답과 정답), 시험을 열거나 이어 푸는 앱 링크를 돌려줍니다. "
              + "모의고사·시험 점수·틀린 문제·남은 시험을 물으면 먼저 이 도구로 확인하고 지어내지 마세요.",
          Map.of("type", "object", "properties", Map.of(
              "status", Map.of("type", "string", "enum", List.of("ALL", "NOT_STARTED", "IN_PROGRESS", "SUBMITTED", "CLOSED"),
                  "description", "보고 싶은 상태. 말이 없으면 ALL"),
              "query", Map.of("type", "string", "description", "시험 제목 일부(선택)")),
              "required", List.of(), "additionalProperties", false)),
      new CodiStudentModels.ToolSpec(MATERIALS,
          "로그인한 학생 본인과 연결된 학습 자료를 봅니다(읽기만): 우리 학교 디지털 내신문제 회차(앱 링크), 학원 수업 범위와 숙제, 채점된 학습지. "
              + "제목·짧은 요약·링크를 돌려줍니다. 시험 범위·숙제·우리 학교 자료를 물으면 이 도구로 확인하세요.",
          Map.of("type", "object", "properties", Map.of(
              "kind", Map.of("type", "string", "enum", List.of("ALL", "SCHOOL", "LESSON", "GRADED"),
                  "description", "SCHOOL=우리 학교 자료, LESSON=학원 수업 범위·숙제, GRADED=채점된 학습지. 말이 없으면 ALL"),
              "query", Map.of("type", "string", "description", "제목·범위 일부(선택)")),
              "required", List.of(), "additionalProperties", false)),
      new CodiStudentModels.ToolSpec(CodiStudentPhone.TOOL, CodiStudentPhone.DESCRIPTION, CodiStudentPhone.schema()));

  private final StudentExamAppService exams;
  private final StudentExamResultRepository results;
  private final EasyLessonRecordService lessons;
  private final TpExamRepository tpExams;
  private final ObjectMapper json;

  public StudentCodiTools(StudentExamAppService exams, StudentExamResultRepository results, EasyLessonRecordService lessons,
      TpExamRepository tpExams, ObjectMapper json) {
    this.exams = exams;
    this.results = results;
    this.lessons = lessons;
    this.tpExams = tpExams;
    this.json = json;
  }

  /** 학생 한 명의 한 턴 도구. me는 StudentCodiService가 로그인 정보로 확인한 학생이다. */
  Turn open(AuthenticatedPrincipal principal, StudentCodiService.Me me, boolean phoneReady) {
    return new Turn(principal, me.businessId(), me.student().getStudentId(), me.student().getSchool(), phoneReady);
  }

  /** 한 턴: 도구 실행 결과(모델용 JSON)와 화면에 붙일 카드. */
  final class Turn implements CodiStudentModels.Tools {
    private final AuthenticatedPrincipal principal;
    private final Long businessId;
    private final Long studentId;
    private final String school;
    private final boolean phoneReady;
    private final List<Map<String, Object>> cards = new ArrayList<>();

    Turn(AuthenticatedPrincipal principal, Long businessId, Long studentId, String school, boolean phoneReady) {
      this.principal = Objects.requireNonNull(principal);
      this.businessId = Objects.requireNonNull(businessId);
      this.studentId = Objects.requireNonNull(studentId);
      this.school = school;
      this.phoneReady = phoneReady;
    }

    @Override
    public List<CodiStudentModels.ToolSpec> specs() {
      return SPECS;
    }

    /** 화면에 붙일 카드(링크 묶음·휴대폰 카드). 저장하지 않는다. */
    List<Map<String, Object>> cards() {
      return List.copyOf(cards);
    }

    @Override
    public String run(String name, Map<String, Object> arguments) {
      Map<String, Object> args = arguments == null ? Map.of() : arguments;
      Map<String, Object> out;
      try {
        out = switch (name == null ? "" : name) {
          case MOCK_EXAMS -> mockExams(word(args, "status", "ALL"), word(args, "query", ""));
          case MATERIALS -> materials(word(args, "kind", "ALL"), word(args, "query", ""));
          case CodiStudentPhone.TOOL -> phone(args);
          default -> Map.of("error", "학생 코디에 없는 도구야.");
        };
      } catch (IllegalArgumentException | IllegalStateException e) {
        out = Map.of("error", e.getMessage() == null ? "요청을 확인해 줘." : e.getMessage());
      } catch (ResponseStatusException e) {
        out = Map.of("error", e.getReason() == null ? "자료를 읽지 못했어." : e.getReason());
      } catch (RuntimeException e) {
        out = Map.of("error", "자료를 읽지 못했어. 잠시 뒤 다시 물어봐 줘.");
      }
      try {
        return StudentCodiService.redact(json.writeValueAsString(out));
      } catch (Exception e) {
        return "{\"error\":\"결과를 만들지 못했어.\"}";
      }
    }

    private Map<String, Object> mockExams(String status, String query) {
      var mine = exams.me(principal); // 로그인한 학생 본인(접속 코드)의 배정 시험·응시 기록만
      List<Map<String, Object>> list = new ArrayList<>();
      List<Map<String, String>> links = new ArrayList<>();
      for (var e : mine.exams()) {
        String state = state(e);
        if (!"ALL".equals(status) && !status.equals(state)) continue;
        if (!query.isBlank() && (e.title() == null || !e.title().contains(query))) continue;
        String link = "IN_PROGRESS".equals(state) ? runUrl(e.kind(), e.inProgressAttemptId()) : APP_HOME;
        var row = new LinkedHashMap<String, Object>();
        row.put("title", e.title());
        row.put("kind", e.kind());
        row.put("status", state);
        row.put("questionCount", e.questionCount());
        row.put("attempts", e.attempts());
        if (e.lastScore() != null) row.put("lastScore", e.lastScore() + (e.lastMax() == null ? "" : "/" + e.lastMax()));
        if (e.lastSubmittedAt() != null) row.put("lastSubmittedAt", e.lastSubmittedAt());
        row.put("link", link);
        list.add(row);
        if (!"CLOSED".equals(state) && links.size() < 8)
          links.add(Map.of("label", e.title() + " · " + label(state), "url", link));
        if (list.size() >= MAX_ITEMS) break;
      }
      var stored = results.findByBusinessIdAndStudentIdOrderBySubmittedAtDesc(businessId, studentId);
      List<Map<String, Object>> done = new ArrayList<>();
      if ("ALL".equals(status) || "SUBMITTED".equals(status)) {
        for (var r : mine.results()) {
          if (!query.isBlank() && (r.examTitle() == null || !r.examTitle().contains(query))) continue;
          var row = new LinkedHashMap<String, Object>();
          row.put("title", r.examTitle());
          row.put("submittedAt", r.submittedAt());
          row.put("attemptNo", r.attemptNo());
          if (r.score() != null) row.put("score", r.score() + (r.maxScore() == null ? "" : "/" + r.maxScore()));
          row.put("correct", r.correctCount() + "/" + r.totalCount());
          row.put("wrong", wrong(stored, r.attemptId()));
          row.put("reviewLink", reviewUrl(r.kind(), r.attemptId()));
          done.add(row);
          if (links.size() < 8) links.add(Map.of("label", r.examTitle() + " · 틀린 문제 해설", "url", reviewUrl(r.kind(), r.attemptId())));
          if (done.size() >= MAX_RESULTS) break;
        }
      }
      if (!links.isEmpty()) cards.add(linksCard("내 디지털 모의고사", links));
      var out = new LinkedHashMap<String, Object>();
      out.put("exams", list);
      out.put("results", done);
      out.put("appHome", APP_HOME);
      if (list.isEmpty() && done.isEmpty()) out.put("note", "조건에 맞는 디지털 모의고사가 없어. 배정은 원장님이 해.");
      return out;
    }

    /** 틀린 문항: 앱 기록에 저장된 것(본인 기록만), 없으면 본인 응시의 해설에서 만든다. */
    private List<Map<String, Object>> wrong(List<StudentExamResult> stored, Long attemptId) {
      var hit = stored.stream().filter(s -> Objects.equals(s.getAttemptId(), attemptId)).findFirst();
      List<Map<String, Object>> out = new ArrayList<>();
      if (hit.isPresent()) {
        try {
          List<EasyLessonRecordService.WrongItem> items = json.readValue(hit.get().getWrongItems() == null ? "[]"
              : hit.get().getWrongItems(), new TypeReference<List<EasyLessonRecordService.WrongItem>>() {});
          for (var w : items) {
            if (out.size() >= MAX_WRONG) break;
            out.add(item(w.no(), w.topic(), w.reason()));
          }
          return out;
        } catch (Exception e) {
          return out;
        }
      }
      var review = exams.review(principal, attemptId); // 응시 주인 확인은 TestPrepService가 principal로 한다
      for (var i : review.items()) {
        if (Boolean.TRUE.equals(i.isCorrect())) continue;
        if (out.size() >= MAX_WRONG) break;
        out.add(item(String.valueOf(i.orderNo()), i.taskType(), "내 답 " + blank(i.yourAnswer()) + " · 정답 " + blank(i.correctAnswer())));
      }
      return out;
    }

    private Map<String, Object> materials(String kind, String query) {
      var out = new LinkedHashMap<String, Object>();
      if ("ALL".equals(kind) || "SCHOOL".equals(kind)) {
        List<Map<String, Object>> rows = new ArrayList<>();
        List<Map<String, String>> links = new ArrayList<>();
        if (school != null && !school.isBlank()) {
          String key = school.strip();
          for (var e : tpExams.findByKindAndStatusOrderByExamIdAsc(TestPrepService.KIND_NAESIN, "PUBLISHED")) {
            String text = e.getTitle() + " " + (e.getSubtitle() == null ? "" : e.getSubtitle());
            if (!text.contains(key) || (!query.isBlank() && !text.contains(query))) continue;
            String link = schoolLink(e.getExamCode());
            var row = new LinkedHashMap<String, Object>();
            row.put("title", "디지털 내신문제: " + e.getTitle());
            if (e.getSubtitle() != null && !e.getSubtitle().isBlank()) row.put("summary", e.getSubtitle());
            row.put("link", link);
            rows.add(row);
            if (links.size() < 8) links.add(Map.of("label", e.getTitle(), "url", link));
            if (rows.size() >= MAX_ITEMS) break;
          }
        }
        out.put("school", rows);
        if (!links.isEmpty()) cards.add(linksCard("우리 학교 자료", links));
      }
      if (!"SCHOOL".equals(kind)) {
        var book = lessons.studentBook(businessId, studentId); // 이 학원(접속 코드)의 이 학생 학생부만
        if ("ALL".equals(kind) || "LESSON".equals(kind)) {
          List<Map<String, Object>> rows = new ArrayList<>();
          for (var l : list(book.get("lessons"), EasyLessonRecordService.LessonView.class)) {
            String text = blank(l.lessonRange()) + " " + blank(l.nextHomework());
            if (!query.isBlank() && !text.contains(query)) continue;
            if (isBlank(l.lessonRange()) && isBlank(l.nextHomework())) continue;
            var row = new LinkedHashMap<String, Object>(); // 원장 메모·숙제 점검·반 이름은 넣지 않는다
            row.put("date", l.lessonDate());
            if (!isBlank(l.lessonRange())) row.put("range", l.lessonRange());
            if (!isBlank(l.nextHomework())) row.put("homework", l.nextHomework());
            rows.add(row);
            if (rows.size() >= MAX_RESULTS) break;
          }
          out.put("lessons", rows);
        }
        if ("ALL".equals(kind) || "GRADED".equals(kind)) {
          List<Map<String, Object>> rows = new ArrayList<>();
          for (var g : list(book.get("gradings"), EasyLessonRecordService.GradingView.class)) {
            if (StudentExamAppService.SOURCE.equals(g.source())) continue; // 디지털 모의고사는 student_mock_exams에서
            if (!query.isBlank() && (g.material() == null || !g.material().contains(query))) continue;
            var row = new LinkedHashMap<String, Object>(); // 원장 피드백 글은 넣지 않는다
            row.put("date", g.gradedOn());
            row.put("material", g.material());
            if (g.subjectArea() != null) row.put("subject", g.subjectArea());
            if (g.totalCount() != null && g.correctCount() != null) row.put("correct", g.correctCount() + "/" + g.totalCount());
            rows.add(row);
            if (rows.size() >= MAX_RESULTS) break;
          }
          out.put("graded", rows);
        }
      }
      return out;
    }

    private Map<String, Object> phone(Map<String, Object> args) {
      var card = CodiStudentPhone.card(args, phoneReady);
      var view = new LinkedHashMap<String, Object>();
      view.put("type", card.type());
      view.put("summary", card.summary());
      view.put("status", card.status());
      view.put("approval", card.approval());
      view.put("phone", card.phone());
      cards.add(view);
      return Map.of("prepared", true, "summary", card.summary(), "approvalRequired", card.approval(),
          "note", "카드를 학생 화면에 띄웠어. 실행·보내기는 학생이 카드에서 직접 눌러야 해.");
    }
  }

  static String state(StudentExamAppService.AppExam e) {
    if (e.inProgressAttemptId() != null) return "IN_PROGRESS";
    if (e.attempts() > 0) return "SUBMITTED";
    if (e.assignmentId() != null && !e.available()) return "CLOSED";
    return "NOT_STARTED";
  }

  private static String label(String state) {
    return switch (state) {
      case "IN_PROGRESS" -> "이어서 풀기";
      case "SUBMITTED" -> "다시 보기";
      default -> "시험 보기";
    };
  }

  /** 재원생 앱과 같은 주소(naesin_app.js runUrl·reviewUrl). */
  static String runUrl(String kind, Long attemptId) {
    String base = kind == null || TestPrepService.KIND_NAESIN.equals(kind) ? "/naesintest/app/run"
        : "SAT".equals(kind) ? "/naesintest/app/sat-run" : "/naesintest/app/tp-run";
    return base + "?attempt=" + attemptId;
  }

  static String reviewUrl(String kind, Long attemptId) {
    return (kind == null || TestPrepService.KIND_NAESIN.equals(kind) ? "/naesintest/app/review" : "/naesintest/app/tp-review")
        + "?attempt=" + attemptId;
  }

  static String schoolLink(String examCode) {
    return NaesinTestPageController.SCHOOLS.stream()
        .filter(s -> examCode != null && examCode.startsWith(s.codePrefix()))
        .map(s -> "/naesintest/school/" + s.slug()).findFirst().orElse("/naesintest");
  }

  static Map<String, Object> linksCard(String summary, List<Map<String, String>> links) {
    return Map.of("type", LINKS_CARD, "summary", summary, "links", List.copyOf(links));
  }

  private static Map<String, Object> item(String no, String topic, String reason) {
    var row = new LinkedHashMap<String, Object>();
    row.put("no", no);
    if (!isBlank(topic)) row.put("topic", topic);
    row.put("reason", reason);
    return row;
  }

  private static <T> List<T> list(Object value, Class<T> type) {
    if (!(value instanceof List<?> raw)) return List.of();
    return raw.stream().filter(type::isInstance).map(type::cast).toList();
  }

  private static String word(Map<String, Object> args, String key, String fallback) {
    Object v = args.get(key);
    String s = v == null ? "" : v.toString().strip();
    if (s.length() > 60) s = s.substring(0, 60);
    return s.isEmpty() ? fallback : ("status".equals(key) || "kind".equals(key) ? s.toUpperCase(Locale.ROOT) : s);
  }

  private static boolean isBlank(String s) {
    return s == null || s.isBlank();
  }

  private static String blank(String s) {
    return isBlank(s) ? "없음" : s;
  }
}
