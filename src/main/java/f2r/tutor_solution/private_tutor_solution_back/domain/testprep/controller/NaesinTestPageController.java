package f2r.tutor_solution.private_tutor_solution_back.domain.testprep.controller;

import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.dto.TestPrepDtos.ExamListItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.NaesinAccessService;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

/**
 * 내신 실전 연습(/naesintest) — TestPrep(New iBT / Digital SAT)과 분리된 화면.
 * 문제·응시·채점 데이터는 TESTPREP 테이블과 /api/testprep API(kind=NAESIN)를 그대로 쓴다.
 * 첫 화면(학교 고르기)과 학교별 회차 목록은 비회원도 볼 수 있고, 응시·결과 화면은 로그인 회원 전용(SecurityConfig).
 */
@Controller
@RequiredArgsConstructor
public class NaesinTestPageController {

  /** 화면 시험 시간: 문항당 30초(40문항 20분). naesin_run.js의 SEC_PER_QUESTION과 같아야 한다. */
  static final int SEC_PER_QUESTION = 30;

  /**
   * 학교별 페이지. 시험 코드 앞부분(codePrefix)으로 그 학교 회차를 고른다(예: TP-NAESIN-APM2-2602-R01).
   * 새 학교는 여기와 naesin_common.js의 SCHOOLS에 함께 추가한다. 문제가 아직 없는 학교는 '준비 중'으로 보인다.
   */
  public record School(String slug, String name, String grade, String codePrefix, String scope) {
    public String title() { return name + " " + grade; }
  }

  public static final List<School> SCHOOLS = List.of(
      new School("apgujeong-m2", "압구정중학교", "2학년", "TP-NAESIN-APM2-", "Lesson 7·8"),
      new School("singu-m2", "신구중학교", "2학년", "TP-NAESIN-SGM2-", "Lesson 7·8"),
      new School("apgujeong-m1", "압구정중학교", "1학년", "TP-NAESIN-APM1-", "Lesson 3~5"),
      new School("deokmyeong-m2", "덕명여자중학교", "2학년", "TP-NAESIN-DMM2-", "Lesson 5~7"));

  static final School DEMO = new School("codi-demo", "시연 학원", "2학년", "TP-NAESIN-DEMO-", "대화에서 만든 5문항");

  private static List<School> schoolsWithPublishedDemo(List<ExamListItem> exams) {
    var schools = new ArrayList<>(SCHOOLS);
    if (exams.stream().anyMatch(e -> e.examCode() != null && e.examCode().startsWith(DEMO.codePrefix())))
      schools.add(DEMO);
    return schools;
  }

  private static final Pattern ROUND = Pattern.compile("기말 (\\d+회) · (.+)$");
  private static final Pattern TRAILING_ROUND = Pattern.compile("예상문제\\s*(\\d+회)$");
  private static final Pattern SET_SUFFIX = Pattern.compile("\\s*예상문제\\s*\\d+회$");
  private static final Pattern POINTS = Pattern.compile("(\\d+)점$");

  private final TestPrepService testPrepService;

  /** 목록 한 줄. group은 같은 범위끼리 묶는 이름(Lesson 7, Lesson 7·8 종합, Final). */
  public record Row(String examCode, String round, String setName, String group, String scope,
      long questionCount, int minutes, Integer maxPoints, boolean freeRound) {}

  public record Group(String name, List<Row> rows) {}

  /** 학교 고르기 표의 한 줄: 학교와 올라와 있는 회차 수. */
  public record SchoolRow(School school, int rounds) {}

  @GetMapping("/naesintest")
  public String home(Model model) {
    List<ExamListItem> exams = testPrepService.listExams(TestPrepService.KIND_NAESIN);
    model.addAttribute("canonical", "https://feel2real.co.kr/naesintest");
    model.addAttribute("schools", schoolRows(exams));
    return "naesintest/schools";
  }

  @GetMapping("/naesintest/school/{slug}")
  public String school(@PathVariable String slug, Model model) {
    var exams = testPrepService.listExams(TestPrepService.KIND_NAESIN);
    School school = schoolsWithPublishedDemo(exams).stream().filter(s -> s.slug().equals(slug)).findFirst()
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    List<ExamListItem> mine = exams.stream()
        .filter(e -> e.examCode() != null && e.examCode().startsWith(school.codePrefix()))
        .sorted(java.util.Comparator.comparing(ExamListItem::examCode)).toList();
    model.addAttribute("canonical", "https://feel2real.co.kr/naesintest/school/" + slug);
    model.addAttribute("school", school);
    model.addAttribute("roundCount", mine.size());
    List<Group> groups = group(mine);
    model.addAttribute("groups", groups);
    model.addAttribute("jsonLd", schoolJsonLd(school, mine.size(), groups));
    return "naesintest/home";
  }

  @GetMapping("/naesintest/run")
  public String run() {
    return "naesintest/run";
  }

  @GetMapping("/naesintest/review")
  public String review() {
    return "naesintest/review";
  }

  static List<SchoolRow> schoolRows(List<ExamListItem> exams) {
    return schoolsWithPublishedDemo(exams).stream().map(s -> new SchoolRow(s, (int) exams.stream()
        .filter(e -> e.examCode() != null && e.examCode().startsWith(s.codePrefix())).count())).toList();
  }

  public static Row toRow(ExamListItem e) {
    String round = "";
    String setName = e.title();
    Matcher m = ROUND.matcher(e.title() == null ? "" : e.title());
    if (m.find()) {
      round = m.group(1);
      setName = m.group(2);
    }
    if (round.isEmpty()) {
      Matcher trailing = TRAILING_ROUND.matcher(setName == null ? "" : setName);
      if (trailing.find()) round = trailing.group(1);
    }
    String group = SET_SUFFIX.matcher(setName).replaceFirst("");
    String scope = e.subtitle() == null ? "" : e.subtitle().split(" · ")[0];
    Matcher p = POINTS.matcher(e.subtitle() == null ? "" : e.subtitle());
    Integer maxPoints = p.find() ? Integer.valueOf(p.group(1)) : null;
    int minutes = (int) (e.questionCount() * SEC_PER_QUESTION / 60);
    return new Row(e.examCode(), round, setName, group, scope, e.questionCount(), minutes, maxPoints,
        NaesinAccessService.isOpenRound(e.examCode(), e.title()));
  }

  private static final String SITE = "https://feel2real.co.kr";
  private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();

  /**
   * 학교별 페이지 구조화 데이터(경로·과정·자주 묻는 질문). 화면에 보이는 값(학교·학년·범위·회차·시험 시간·무료 1회)만 쓴다.
   * 2026-12-02 SEO·AEO·GEO 점검: 학교 페이지에 스키마가 없어 검색·AI가 구조로 읽지 못하던 문제.
   */
  static String schoolJsonLd(School school, int rounds, List<Group> groups) {
    String url = SITE + "/naesintest/school/" + school.slug();
    // 묶음이 하나뿐이면(예: 덕명여중 「…기말 · Lesson 5~7 7회」) 총 회차와 같은 말이라 덧붙이지 않는다.
    String breakdown = groups.size() < 2 ? "" : groups.stream().map(g -> g.name() + " " + g.rows().size() + "회")
        .collect(java.util.stream.Collectors.joining(", "));
    List<Map<String, Object>> faq = List.of(
        qa(school.name() + " " + school.grade() + " 2학기 기말 영어 시험 범위는 어디까지인가요?",
            "F2R 예상문제 기준으로 " + school.title() + " 2학기 기말 영어 범위는 " + school.scope()
                + "입니다. 실제 범위는 학교 공지로 확인하세요."),
        qa("예상문제는 몇 회분 있나요?", "총 " + rounds + "회입니다." + (breakdown.isEmpty() ? "" : " " + breakdown + "로 구성됩니다.")),
        qa("무료로 풀 수 있나요?", "1회는 로그인한 회원 누구나 무료로 응시할 수 있습니다. 2회부터는 재원생에게 열립니다."),
        qa("시험 시간은 얼마나 되나요?", "문항당 30초로 계산합니다. 40문항은 20분, 70문항은 35분입니다. 실제 시험처럼 풀이 중에는 해설을 볼 수 없습니다."),
        qa("채점과 해설은 어떻게 확인하나요?", "답을 OMR 답안지나 문제 아래 번호에 표시하면 자동 저장되고, 시간이 끝나면 자동 제출됩니다. 제출하면 문항별 채점 결과와 틀린 문제 해설을 볼 수 있습니다."));
    Map<String, Object> graph = new LinkedHashMap<>();
    graph.put("@context", "https://schema.org");
    graph.put("@graph", List.of(
        Map.of("@type", "BreadcrumbList", "itemListElement", List.of(
            crumb(1, "홈", SITE + "/"), crumb(2, "디지털 영어 기말고사", SITE + "/naesintest"), crumb(3, school.title(), url))),
        Map.of("@type", "Course", "@id", url + "#course",
            "name", school.title() + " 2학기 기말 영어 대비 예상문제",
            "description", school.title() + " 2학기 기말고사 대비 영어 예상문제 " + rounds + "회. " + school.scope()
                + " 범위. 제출하면 문항별 채점과 오답 해설을 제공합니다.",
            "inLanguage", "ko-KR", "educationalLevel", "중학교 " + school.grade(),
            "provider", Map.of("@type", "EducationalOrganization", "name", "F2R 영어 교습소", "url", SITE + "/"),
            "hasCourseInstance", Map.of("@type", "CourseInstance", "courseMode", "online", "isAccessibleForFree", true)),
        Map.of("@type", "FAQPage", "@id", url + "#faq", "mainEntity", faq)));
    try {
      return JSON.writeValueAsString(graph).replace("</", "<\\/");
    } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
      throw new IllegalStateException(e);
    }
  }

  private static Map<String, Object> qa(String q, String a) {
    return Map.of("@type", "Question", "name", q, "acceptedAnswer", Map.of("@type", "Answer", "text", a));
  }

  private static Map<String, Object> crumb(int position, String name, String item) {
    return Map.of("@type", "ListItem", "position", position, "name", name, "item", item);
  }

  public static List<Group> group(List<ExamListItem> exams) {
    Map<String, List<Row>> byGroup = new LinkedHashMap<>();
    for (ExamListItem e : exams) {
      Row r = toRow(e);
      byGroup.computeIfAbsent(r.group(), k -> new ArrayList<>()).add(r);
    }
    return byGroup.entrySet().stream().map(en -> new Group(en.getKey(), en.getValue())).toList();
  }
}
