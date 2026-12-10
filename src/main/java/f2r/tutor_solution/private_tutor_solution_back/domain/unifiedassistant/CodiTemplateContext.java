package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class CodiTemplateContext {
  static final String TOOL = "read_academy_template_context";
  private static final Map<String, String> DAYS = Map.of(
      "MON", "월", "TUE", "화", "WED", "수", "THU", "목", "FRI", "금", "SAT", "토", "SUN", "일");
  private static final List<String> DAY_ORDER = List.of("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN");
  private static final Pattern PAYMENT_DAY = Pattern.compile("매월\\s*(3[01]|[12][0-9]|[1-9])\\s*일");
  private static final List<String> PAYMENT_METHODS = List.of("계좌이체", "자동이체", "카드", "현금");

  private final CodiAppAccess access;
  private final AcademyRepository academies;
  private final CodiMemories memories;
  private final JdbcTemplate db;

  record Facts(String academyName, List<String> classDays, List<String> tuitionRules, String noticeTone) {}

  Facts read(AuthenticatedPrincipal owner, long destination) {
    if (access.requireAcademy(owner) != destination) throw new CodiAppAccess.NotReady();
    String name = academies.findById(destination).orElseThrow(CodiAppAccess.NotReady::new).getName();
    var weekdays = db.queryForList("""
        SELECT DISTINCT c.weekdays FROM easy_classes c JOIN academy_easy_business_links l USING (business_id)
        WHERE l.academy_id=? AND c.status='ACTIVE' AND c.weekdays IS NOT NULL
        """, String.class, destination).stream().flatMap(week -> Arrays.stream(week.split(","))).toList();
    var toneExamples = db.queryForList("""
        SELECT d.body FROM parent_notice_drafts d JOIN codi_task_ledger t ON t.result_id COLLATE utf8mb4_bin = d.id COLLATE utf8mb4_bin
        WHERE t.academy_id=? AND t.result_kind='PARENT_NOTICE_DRAFT' AND t.status='CONFIRMED'
          AND d.owner_id=? AND d.owner_role=? ORDER BY d.created_at DESC LIMIT 5
        """, String.class, destination, owner.userId(), owner.role());
    var settings = memories.settings(owner);
    var selected = settings.choices().get(CodiMemories.Category.OWNER);
    var tuitionRules = selected != null && selected.enabled() ? settings.cards().stream()
        .filter(card -> card.category() == CodiMemories.Category.OWNER && card.subject().matches(".*(수납|수강료|납부).*(규칙|기준|원칙).*"))
        .flatMap(card -> paymentRules(card.note()).stream()).distinct().toList() : List.<String>of();
    return new Facts(name, DAY_ORDER.stream().filter(weekdays::contains).map(DAYS::get).toList(),
        tuitionRules, noticeTone(toneExamples));
  }

  static List<String> paymentRules(String text) {
    var rules = new java.util.ArrayList<String>();
    var day = PAYMENT_DAY.matcher(text);
    if (day.find()) rules.add("매월 " + day.group(1) + "일");
    // Extract positive method rules only from explicit descriptions. Do not relay names, amounts or account numbers.
    for (String option : PAYMENT_METHODS) {
      if (Pattern.compile("(?:수납|납부)\\s*(?:방법|수단)\\s*[:：]\\s*" + option + "(?:[ .\\n,]|$)").matcher(text).find()) {
        rules.add(option);
      }
    }
    return List.copyOf(rules);
  }

  static String noticeTone(List<String> notices) {
    if (notices.isEmpty()) return "확인 필요";
    long warm = notices.stream().filter(text -> text.contains("해요") || text.contains("😊") || text.contains("고맙습니다")).count();
    if (warm * 2 > notices.size()) return "친근한 존댓말";
    return notices.stream().mapToInt(String::length).average().orElse(0) < 180 ? "간결한 존댓말" : "격식 있는 존댓말";
  }
}
