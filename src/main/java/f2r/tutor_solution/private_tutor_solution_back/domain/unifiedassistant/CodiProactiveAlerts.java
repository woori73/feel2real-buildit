package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiAlertReads;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService.ClassView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.govsupport.GovSupportService;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpOAuth;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.IntSupplier;
import java.util.regex.Pattern;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 코디 「먼저 알리기」: 이미 있는 기록에서 지금 필요한 일을 규칙으로 모은다(모델 호출 없음, 비용 0).
 * 알림은 제안일 뿐이다. 버튼은 입력창을 채우거나 화면을 열 뿐 실행하지 않는다. 실행은 사용자가 승인한 뒤에만 한다.
 * 학원 기록이 없는 사용자(개인 비서)에게는 수업·수납·채점처럼 학원 전용 카드와 줄을 만들지 않는다.
 * 학생 이름·연락처·계좌는 넣지 않고 건수만 쓴다.
 */
@Service
class CodiProactiveAlerts {
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CodiProactiveAlerts.class);
  static final int MAX = 4;
  static final int BRIEF_ITEMS = 5;
  static final int GOV_DAYS = 7;
  static final Pattern KEY = Pattern.compile("[A-Z_]{3,20}(?::[a-z0-9-]{1,40})?");

  record Action(String type, String label, String value) {
    static Action ask(String label, String command) { return new Action("ASK", label, command); }
    static Action open(String href) { return new Action("OPEN", "열기", href); }
  }

  record Alert(String kind, int priority, String title, String detail, List<Action> actions, String hideKey) {}

  record ClassSlot(String time, String name) {}

  record Release(String key, String title, String link) {}

  /** 알림을 만드는 건수. 못 읽은 항목은 0으로 둔다(없는 일을 지어내지 않음). academy=false면 학원 기록이 없는 사용자. */
  record Facts(boolean admin, boolean academy, int pendingApprovals, int stalledJobs, int govDeadlines, Long govNearestDays,
      int unpaid, int gradingPending, List<ClassSlot> today, List<ClassSlot> tomorrow, List<Release> releases,
      int inboxWaiting) {
    /** inboxWaiting: 다른 AI(F2R 연결·자료함 메일)가 보내 사용자가 아직 고르지 않은 자료 수. */
    Facts(boolean admin, boolean academy, int pendingApprovals, int stalledJobs, int govDeadlines, Long govNearestDays,
        int unpaid, int gradingPending, List<ClassSlot> today, List<ClassSlot> tomorrow, List<Release> releases) {
      this(admin, academy, pendingApprovals, stalledJobs, govDeadlines, govNearestDays, unpaid, gradingPending, today,
          tomorrow, releases, 0);
    }
  }

  record Hide(String scope, String key, LocalDate on) {}

  record Briefing(String title, List<String> items, List<Alert> alerts) {}

  private final CodiAppAccess access;
  private final EasyTutorAccessService businesses;
  private final EasyAttendanceService classes;
  private final EasyLessonRecordService records;
  private final CodiAlertReads jobs;
  private final ObjectProvider<CoordinatorService> coordinator;
  private final ObjectProvider<GovSupportService> govSupport;
  private final ObjectProvider<McpOAuth> oauth;
  private final ObjectProvider<CodiMemories> memories;
  private final JdbcTemplate db;
  private final List<Release> releases;
  private final Clock clock;

  @Autowired
  CodiProactiveAlerts(CodiAppAccess access, EasyTutorAccessService businesses, EasyAttendanceService classes,
      EasyLessonRecordService records, CodiAlertReads jobs, ObjectProvider<CoordinatorService> coordinator,
      ObjectProvider<GovSupportService> govSupport, ObjectProvider<McpOAuth> oauth, ObjectProvider<CodiMemories> memories, JdbcTemplate db,
      @Value("${buildit.codi-alerts.releases:}") List<String> releases) {
    this(access, businesses, classes, records, jobs, coordinator, govSupport, oauth, memories, db, releases,
        Clock.system(KstTime.ZONE));
  }

  CodiProactiveAlerts(CodiAppAccess access, EasyTutorAccessService businesses, EasyAttendanceService classes,
      EasyLessonRecordService records, CodiAlertReads jobs, ObjectProvider<CoordinatorService> coordinator,
      ObjectProvider<GovSupportService> govSupport, ObjectProvider<McpOAuth> oauth, ObjectProvider<CodiMemories> memories,
      JdbcTemplate db, List<String> releases, Clock clock) {
    this.access = access;
    this.businesses = businesses;
    this.classes = classes;
    this.records = records;
    this.jobs = jobs;
    this.coordinator = coordinator;
    this.govSupport = govSupport;
    this.oauth = oauth;
    this.memories = memories;
    this.db = db;
    this.releases = parseReleases(releases);
    this.clock = clock;
  }

  /** 화면 카드: 숨기지 않은 것 중 우선순위 높은 순 최대 {@link #MAX}개. */
  List<Alert> read(AuthenticatedPrincipal principal) {
    long workspace = access.requireWorkspace(principal);
    LocalDate today = LocalDate.now(clock);
    Facts facts = workspace == CodiAppAccess.PERSONAL ? personalFacts() : facts(principal, workspace, today);
    return greet(visible(compose(facts), hides(principal, workspace), today), address(principal));
  }

  /** 아침 브리핑: 같은 알림 목록에 오늘 수업을 더한 제목 1줄 + 항목 3~5개. */
  Briefing briefing(AuthenticatedPrincipal principal) {
    long workspace = access.requireWorkspace(principal);
    LocalDate today = LocalDate.now(clock);
    Facts facts = workspace == CodiAppAccess.PERSONAL ? personalFacts() : facts(principal, workspace, today);
    return brief(facts, visible(compose(facts), hides(principal, workspace), today), address(principal));
  }

  /** 대화 답에 쓰는 짧은 요약. 실패해도 대화는 이어진다. */
  String promptSummary(AuthenticatedPrincipal principal, long academy) {
    if (academy == CodiAppAccess.PERSONAL) return "";
    try {
      LocalDate today = LocalDate.now(clock);
      return summary(visible(compose(facts(principal, academy, today)), hides(principal, academy), today));
    } catch (RuntimeException failure) {
      LOG.debug("codi alerts summary skipped: {}", failure.getClass().getSimpleName());
      return "";
    }
  }

  /** 「다음에」(TODAY: 오늘만) 또는 「다시 보지 않기」(KIND: 이 종류 계속). */
  void hide(AuthenticatedPrincipal principal, String key, String scope) {
    long workspace = access.requireWorkspace(principal);
    if (key == null || !KEY.matcher(key).matches()) throw new IllegalArgumentException("숨길 알림을 확인해 주세요.");
    String stored = switch (scope == null ? "" : scope) {
      case "TODAY" -> "DAY";
      case "KIND" -> "KIND";
      default -> throw new IllegalArgumentException("숨기는 방식을 확인해 주세요.");
    };
    String target = "KIND".equals(stored) ? kindOf(key) : key;
    db.update("INSERT INTO codi_alert_hides(owner_id,academy_id,scope,hide_key,hidden_on) VALUES(?,?,?,?,?)"
            + " ON DUPLICATE KEY UPDATE hidden_on=VALUES(hidden_on)",
        principal.userId(), workspace, stored, target, java.sql.Date.valueOf(LocalDate.now(clock)));
  }

  /** 사용자가 기억에 정한 호칭. 없거나 못 읽으면 빈 글(호칭 없이 말한다). */
  private String address(AuthenticatedPrincipal principal) {
    return safe(() -> {
      var memory = memories.getIfAvailable();
      return memory == null ? "" : memory.address(principal);
    }, "");
  }

  private List<Hide> hides(AuthenticatedPrincipal principal, long workspace) {
    List<Hide> rows = safe(() -> db.query("SELECT scope,hide_key,hidden_on FROM codi_alert_hides WHERE owner_id=? AND academy_id=?",
        (row, n) -> new Hide(row.getString(1), row.getString(2), row.getDate(3).toLocalDate()),
        principal.userId(), workspace), List.of());
    return rows == null ? List.of() : rows;
  }

  private Facts personalFacts() {
    return new Facts(false, false, 0, 0, 0, null, 0, 0, List.of(), List.of(), releases);
  }

  private Facts facts(AuthenticatedPrincipal principal, long academy, LocalDate today) {
    var owner = principal.forCodiAcademy(academy);
    Long business = safe(() -> businesses.allowedBusinesses(owner).stream().findFirst()
        .map(b -> b.businessId()).orElse(null), null);
    boolean admin = "ADMIN".equals(principal.role());
    int approvals = count(() -> jobs.pendingApprovals(principal.userId()));
    int stalled = admin ? count(() -> jobs.stalledJobs(principal.userId())) : 0;
    var gov = govDeadlines(owner);
    int inbox = count(() -> {
      Integer waiting = db.queryForObject("SELECT COUNT(*) FROM codi_inbox_items WHERE owner_id=? AND academy_id=?"
          + " AND state='PENDING'", Integer.class, principal.userId(), academy);
      return waiting == null ? 0 : waiting;
    });
    if (business == null)
      return new Facts(admin, false, approvals, stalled, gov.size(), nearest(gov), 0, 0, List.of(), List.of(), releases,
          inbox);
    var list = safe(() -> classes.listClasses(business, false), List.<ClassView>of());
    int unpaid = count(() -> ((Number) coordinator.getObject().tuitionStatus(owner, business, null, null)
        .getOrDefault("notFullyPaidCount", 0)).intValue());
    int grading = count(() -> records.pending(business).size());
    return new Facts(admin, true, approvals, stalled, gov.size(), nearest(gov), unpaid, grading,
        slots(list, today), slots(list, today.plusDays(1)), releases, inbox);
  }

  /** 마감 {@link #GOV_DAYS}일 안의 학원 대상 공고의 남은 날 수. 시범 허용 계정만(도구와 같은 조건). */
  private List<Long> govDeadlines(AuthenticatedPrincipal owner) {
    return safe(() -> {
      var gate = oauth.getIfAvailable();
      var service = govSupport.getIfAvailable();
      if (gate == null || service == null || !gate.pilotAllowed(owner)) return List.<Long>of();
      var items = (List<?>) service.list("ACADEMY", LocalDate.now(clock).minusDays(90).toString(), false, 100).get("items");
      return items.stream().map(item -> ((Map<?, ?>) item).get("dDay"))
          .filter(d -> d instanceof Number n && n.longValue() >= 0 && n.longValue() <= GOV_DAYS)
          .map(d -> ((Number) d).longValue()).toList();
    }, List.of());
  }

  private static Long nearest(List<Long> days) {
    return days.stream().min(Long::compare).orElse(null);
  }

  private static int count(IntSupplier read) {
    return safe(() -> Math.max(0, read.getAsInt()), 0);
  }

  private static <T> T safe(java.util.function.Supplier<T> read, T fallback) {
    try {
      return read.get();
    } catch (RuntimeException failure) {
      LOG.debug("codi alert source skipped: {}", failure.getClass().getSimpleName());
      return fallback;
    }
  }

  static List<ClassSlot> slots(List<ClassView> list, LocalDate day) {
    String code = day.getDayOfWeek().name().substring(0, 3);
    return list.stream()
        .filter(c -> c.weekdays() != null && c.weekdays().contains(code))
        .sorted(Comparator.comparing(c -> c.startTime() == null ? "99:99" : c.startTime()))
        .map(c -> new ClassSlot(c.startTime(), c.name() == null ? "" : c.name().strip()))
        .toList();
  }

  /** 규칙으로 알림을 만든다. 코디가 1인칭으로 먼저 말을 거는 말투, 죄책감·불안을 주는 말은 쓰지 않는다. */
  static List<Alert> compose(Facts f) {
    var out = new ArrayList<Alert>();
    if (f.pendingApprovals() > 0) {
      var actions = new ArrayList<>(List.of(Action.ask("코디에게 맡기기", "승인 기다리는 초안 보여 줘")));
      if (f.admin()) actions.add(Action.open("/admin/coord/approvals"));
      out.add(new Alert("APPROVAL", 90, "제가 만든 초안 " + f.pendingApprovals() + "건이 승인을 기다리고 있어요.",
          "보시고 괜찮으면 승인만 눌러 주세요. 그 전에는 기록하지 않아요.", List.copyOf(actions), "APPROVAL"));
    }
    if (f.stalledJobs() > 0)
      out.add(new Alert("STALLED", 80, "맡겨 주신 제작 작업 " + f.stalledJobs() + "건이 하루 넘게 그대로예요.",
          "이어서 할지 정리할지 같이 골라 볼까요?",
          List.of(Action.ask("코디에게 맡기기", "멈춘 제작 작업 같이 정리해 줘"), Action.open("/dashboard/factory")), "STALLED"));
    if (f.academy() && f.gradingPending() > 0)
      out.add(new Alert("GRADING", 70, "채점 기다리는 답지가 " + f.gradingPending() + "건 있어요. 먼저 볼까요?",
          "사진을 보고 제가 바로 채점해 드릴게요.",
          List.of(Action.ask("코디에게 맡기기", "채점 대기 목록 보여 줘"), Action.open("/easy/records")), "GRADING"));
    if (f.inboxWaiting() > 0)
      out.add(new Alert("INBOX", 65, "다른 AI가 보낸 자료 " + f.inboxWaiting() + "건이 기다려요.",
          "챗GPT·클로드에서 보낸 파일이에요. 어디에 쓸지 골라 주세요.",
          List.of(Action.open("/codi/inbox")), "INBOX"));
    if (f.govDeadlines() > 0 && f.govNearestDays() != null) {
      long d = f.govNearestDays();
      String when = d == 0 ? "오늘 마감" : "마감 " + d + "일 전";
      String title = f.govDeadlines() == 1 ? when + "인 지원 공고가 있어요."
          : "마감이 가까운 지원 공고가 " + f.govDeadlines() + "건 있어요. 가장 빠른 건 " + when + "이에요.";
      out.add(new Alert("GOV_DEADLINE", d <= 3 ? 75 : 55, title, "대상과 지원 내용을 제가 표로 정리해 드릴게요.",
          List.of(Action.ask("코디에게 맡기기", "정부지원 공고 마감 순으로 정리해 줘")), "GOV_DEADLINE"));
    }
    if (f.academy() && f.unpaid() > 0)
      out.add(new Alert("TUITION", 60, "이번 달 수납 확인할 곳이 " + f.unpaid() + "건 있어요.",
          "원하시면 정중한 안내문 초안을 먼저 써 둘게요.",
          List.of(Action.ask("코디에게 맡기기", "이번 달 수납 현황 보여 줘")), "TUITION"));
    if (f.academy() && !f.tomorrow().isEmpty()) {
      var first = f.tomorrow().getFirst();
      String slot = (spoken(first.time()) + " " + first.name()).strip();
      String title = f.tomorrow().size() == 1 ? "내일 " + slot + " 수업이에요."
          : "내일 수업이 " + f.tomorrow().size() + "개예요. 첫 수업은 " + slot + copula(slot) + ".";
      out.add(new Alert("CLASS_PREP", 50, title, "준비할 자료를 같이 챙겨 볼까요?",
          List.of(Action.ask("코디에게 맡기기", "내일 수업 준비 같이 해 줘")), "CLASS_PREP"));
    }
    for (var release : f.releases())
      out.add(new Alert("RELEASE", 30, release.title(), "새로 나온 것을 먼저 알려 드려요.",
          release.link().isEmpty() ? List.of() : List.of(Action.open(release.link())), "RELEASE:" + release.key()));
    out.sort(Comparator.comparingInt(Alert::priority).reversed());
    return List.copyOf(out);
  }

  /** 숨긴 카드를 빼고 최대 {@link #MAX}개만 남긴다. DAY는 숨긴 그날만, KIND는 계속. */
  static List<Alert> visible(List<Alert> alerts, List<Hide> hides, LocalDate today) {
    return alerts.stream().filter(a -> hides.stream().noneMatch(h ->
            "KIND".equals(h.scope()) ? h.key().equals(a.kind())
                : h.key().equals(a.hideKey()) && h.on().equals(today)))
        .limit(MAX).toList();
  }

  /** 맨 앞 카드만 호칭으로 시작해 한 사람이 먼저 말을 거는 느낌을 준다. */
  static List<Alert> greet(List<Alert> alerts, String address) {
    if (alerts.isEmpty() || address == null || address.isBlank()) return alerts;
    var out = new ArrayList<>(alerts);
    var first = out.getFirst();
    out.set(0, new Alert(first.kind(), first.priority(), address + ", " + first.title(), first.detail(),
        first.actions(), first.hideKey()));
    return List.copyOf(out);
  }

  static Briefing brief(Facts f, List<Alert> alerts, String address) {
    String hello = (address == null || address.isBlank() ? "" : address + ", ") + "좋은 아침이에요.";
    // 학원 기록이 없는 사용자에게는 수업 줄을 만들지 않는다(「예정된 수업이 없어요」도 쓰지 않음).
    String title = !f.academy() ? hello
        : f.today().isEmpty() ? hello + " 오늘은 예정된 수업이 없어요."
        : hello + " 오늘 수업이 " + f.today().size() + "개 있어요.";
    var items = new ArrayList<String>();
    if (f.academy() && !f.today().isEmpty()) {
      var first = f.today().getFirst();
      String slot = (spoken(first.time()) + " " + first.name()).strip();
      items.add("첫 수업은 " + slot + copula(slot) + ".");
    }
    for (var alert : alerts) {
      if (items.size() == BRIEF_ITEMS) break;
      if (!"CLASS_PREP".equals(alert.kind())) items.add(alert.title());
    }
    if (items.isEmpty()) items.add("오늘은 제가 먼저 챙길 일이 없어요. 필요한 게 생기면 말씀해 주세요.");
    return new Briefing(title, List.copyOf(items), alerts);
  }

  /** 시스템 프롬프트 뒤(캐시 밖)에 붙는 짧은 목록. 비어 있으면 아무것도 붙이지 않는다. */
  static String summary(List<Alert> alerts) {
    if (alerts.isEmpty()) return "";
    var text = new StringBuilder("\n코디가 먼저 찾은 일(화면 카드와 같은 목록, 우선순위 순):");
    for (var alert : alerts) text.append("\n- ").append(alert.title());
    text.append("\n사용자가 「뭐부터 할까?」처럼 물으면 이 목록을 근거로 순서를 제안합니다. 알림은 제안이며, 기록·발송은 사용자가 승인한 뒤에만 합니다.");
    return text.toString();
  }

  /** "16:00" → "오후 4시", "09:30" → "오전 9시 30분". 형식이 다르면 빈 글. */
  static String spoken(String time) {
    if (time == null || !time.matches("\\d{1,2}:\\d{2}(:\\d{2})?")) return "";
    String[] part = time.split(":");
    int hour = Integer.parseInt(part[0]), minute = Integer.parseInt(part[1]);
    if (hour > 23 || minute > 59) return "";
    String half = hour < 12 ? "오전 " : "오후 ";
    int shown = hour % 12 == 0 ? 12 : hour % 12;
    return half + shown + "시" + (minute == 0 ? "" : " " + minute + "분");
  }

  /** 받침이 있으면 「이에요」, 없으면 「예요」. */
  static String copula(String word) {
    if (word == null || word.isBlank()) return "이에요";
    char last = word.strip().charAt(word.strip().length() - 1);
    if (last >= '가' && last <= '힣') return (last - '가') % 28 == 0 ? "예요" : "이에요";
    return "이에요";
  }

  static String kindOf(String key) {
    int colon = key.indexOf(':');
    return colon < 0 ? key : key.substring(0, colon);
  }

  /** 설정 buildit.codi-alerts.releases: "키|제목|링크" 목록(코디 앱 새 버전·새 비서 앱). 형식이 틀린 줄은 버린다. */
  static List<Release> parseReleases(List<String> raw) {
    var out = new ArrayList<Release>();
    for (String line : raw == null ? List.<String>of() : raw) {
      if (line == null || line.isBlank()) continue;
      String[] part = line.split("\\|", -1);
      if (part.length < 2 || !part[0].strip().matches("[a-z0-9-]{1,40}") || part[1].isBlank()) continue;
      String link = part.length > 2 ? part[2].strip() : "";
      if (!link.isEmpty() && !link.matches("/[A-Za-z0-9/_#?=&.-]*|https://[A-Za-z0-9./_#?=&-]+")) link = "";
      out.add(new Release(part[0].strip(), part[1].strip(), link));
    }
    return List.copyOf(out);
  }
}
