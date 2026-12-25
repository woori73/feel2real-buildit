package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.controller.AdmissionsRateLimiter;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service.AdmissionsArticleService;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service.AdmissionsChatService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * 재원생 코디의 입시 칸(원장 지시 2026-12-20): ① 입시상담 DB로 물어보면 AI가 근거와 함께 답한다(원장 화면과 같은 엔진) ② 「바뀌는 입시」
 * 새 글(하루 3편 예약 게시)이 앱 첫 화면에 바로 뜬다. 학생 질문은 학생과 이어지지 않게 세션 없이 묻는다(학생 대화 원문을 학생과 묶어 남기지 않음).
 */
@Service
public class StudentCodiAdmissions {
  static final int NEWS_COUNT = 3;
  static final int MAX_QUESTION = 2000;
  static final String NEWS_MORE = "/admissions/articles";

  private final StudentCodiService codi;
  private final AdmissionsChatService chat;
  private final AdmissionsArticleService articles;
  private final AdmissionsRateLimiter limiter;
  private final StudentCodiUsage usage;

  public StudentCodiAdmissions(StudentCodiService codi, AdmissionsChatService chat, AdmissionsArticleService articles,
      AdmissionsRateLimiter limiter, StudentCodiUsage usage) {
    this.codi = codi;
    this.chat = chat;
    this.articles = articles;
    this.limiter = limiter;
    this.usage = usage;
  }

  /** 최신 공개 글 3편과 전체 목록 주소. */
  public Map<String, Object> news(AuthenticatedPrincipal p) {
    StudentCodiService.requireFeature(codi.consentedMe(p), "ADMISSIONS");
    return news(articles.listPublic());
  }

  static Map<String, Object> news(List<AdmissionsArticleService.Summary> all) {
    var items = all.stream().limit(NEWS_COUNT).map(a -> {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("id", a.id());
      m.put("title", a.title());
      m.put("label", label(a));
      m.put("summary", a.summary());
      m.put("publishedOn", a.publishedOn() == null ? null : a.publishedOn().toString());
      m.put("url", NEWS_MORE + "/" + a.id());
      return m;
    }).toList();
    return Map.of("items", items, "total", all.size(), "moreUrl", NEWS_MORE);
  }

  private static String label(AdmissionsArticleService.Summary a) {
    String series = a.series() == null ? "" : a.series().strip();
    String episode = a.episode() == null ? "" : a.episode().strip();
    return (series + " " + episode).strip();
  }

  /**
   * 한국식 학년 이름(중2·고3). 학년은 1~12(초1=1, 중1=7, 고1=10)로도, 학교 안 학년(1~6)으로도 들어온다.
   * 7~12면 그대로 바꾸고, 1~6이면 학교 이름(○○중·○○고)으로 판단한다. 모르면 「N학년」.
   */
  static String gradeLabel(String school, Integer grade) {
    if (grade == null) return null;
    if (grade >= 10 && grade <= 12) return "고" + (grade - 9);
    if (grade >= 7 && grade <= 9) return "중" + (grade - 6);
    String name = school == null ? "" : school.strip();
    if (name.endsWith("고") || name.contains("고등")) return "고" + grade;
    if (name.endsWith("중") || name.contains("중학")) return "중" + grade;
    if (name.endsWith("초") || name.contains("초등")) return "초" + grade;
    return grade + "학년";
  }

  /** 고3이면 올해 입시(2027), 아니면 2028. 질문에 학년도를 적으면 그것을 먼저 쓴다. */
  static Integer year(String question, Integer requested, String gradeLabel) {
    Integer base = requested != null && (requested == 2027 || requested == 2028) ? requested
        : "고3".equals(gradeLabel) ? 2027 : 2028;
    return AdmissionsChatService.effectiveYear(question, base);
  }

  public Map<String, Object> ask(AuthenticatedPrincipal p, String message, Integer requestedYear) {
    long started = System.currentTimeMillis();
    var me = codi.consentedMe(p);
    StudentCodiService.requireFeature(me, "ADMISSIONS");
    String question = message == null ? "" : message.strip();
    if (question.isEmpty() || question.length() > MAX_QUESTION) throw new IllegalArgumentException("입시 질문을 2000자 안으로 써 줘.");
    String label = gradeLabel(me.student().getSchool(), me.grade());
    Integer year = year(question, requestedYear, label);
    if (year == null) throw new IllegalArgumentException("2027학년도와 2028학년도를 따로 나눠서 물어봐 줘.");
    int used = codi.checkLimits(me, MemberCodi.Kind.STRONG);
    if (!limiter.tryAcquireDaily()) {
      throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "오늘 입시상담 요청이 다 찼어. 내일 다시 물어봐 줘.");
    }
    String profile = label == null ? null : "현재 " + label;
    var answer = chat.ask(question, year, null, profile, "");
    String anon = me.profile().getAnonId();
    usage.record(StudentCodiUsage.Event.simple(me.businessId(), anon, me.grade(), StudentCodiFeatures.ADMISSIONS,
        answer.ok() ? "OK" : "FAIL", (int) (System.currentTimeMillis() - started)));
    if (!answer.ok()) throw new IllegalArgumentException(answer.errorMessage());
    var sources = answer.sources().stream().filter(s -> s.title() != null && !s.title().isBlank())
        .map(s -> {
          Map<String, Object> m = new LinkedHashMap<>();
          m.put("title", s.title());
          m.put("url", s.url());
          return m;
        }).toList();
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("text", answer.answer());
    out.put("academicYear", year);
    out.put("sources", sources);
    out.put("usedToday", used + 1);
    out.put("dailyLimit", codi.dailyLimit());
    var member = codi.charged(me, MemberCodi.Kind.STRONG);
    if (member != null) out.put("member", member);
    return out;
  }
}
