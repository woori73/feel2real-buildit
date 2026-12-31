package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CodiAlertReads;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyAttendanceService.ClassView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.LedgerCollectService;
import f2r.tutor_solution.private_tutor_solution_back.domain.govsupport.GovSupportService;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpOAuth;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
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
 * 학생 이름·연락처·계좌는 넣지 않고 건수만 쓴다. 보강 알림만 가린 이름(김○수)·반·날짜를 쓴다.
 */
@Service
class CodiProactiveAlerts {
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(CodiProactiveAlerts.class);
  static final int MAX = 4;
  static final int BRIEF_ITEMS = 5;
  static final int GOV_DAYS = 7;
  static final Pattern KEY = Pattern.compile("[A-Z_]{3,20}(?::[a-z0-9-]{1,40})?");
  /** 결석 뒤 보강이 아직 안 잡힌 학생 알림. hideKey는 「ABSENCE_MAKEUP:<보인 결석 중 가장 큰 출결 id>」(「이번 건만 넘기기」용). */
  static final String ABSENCE = "ABSENCE_MAKEUP";
  static final int ABSENCE_DAYS = 7;
  static final int ABSENCE_NAMES = 3;
  static final String MAKEUP_WORD = "보강";
  /** 결석 한 건을 해결로 남긴 줄의 키 앞부분: 「ABSENCE_MAKEUP:event-<출결 id>」(scope=KIND, 그 결석만 계속 숨김). */
  static final String ABSENCE_EVENT = ABSENCE + ":event-";
  /** 「보강 안내문 만들기」가 대화 요청에 붙여 돌려보내는 연결값: 「ABSENCE_MAKEUP:<출결 id>-<출결 id>…」(화면에 보이지 않음). */
  static final Pattern REF = Pattern.compile(ABSENCE + ":([0-9]{1,18}(?:-[0-9]{1,18}){0,19})");

  /** ref: ASK 단추가 대화 요청에 숨겨 붙이는 연결값(없으면 null, JSON에서 빠짐). */
  @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
  record Action(String type, String label, String value, String ref) {
    Action(String type, String label, String value) { this(type, label, value, null); }
    static Action ask(String label, String command) { return new Action("ASK", label, command); }
    static Action open(String href) { return new Action("OPEN", "열기", href); }
    /** 카드의 숨기기 단추를 바꾼다. value = ITEM(이 건만 계속) 또는 KIND(이 종류 계속). 없으면 기본 「다음에」·「다시 보지 않기」. */
    static Action hide(String label, String scope) { return new Action("HIDE", label, scope); }
  }

  /** 최근 결석 한 건(정정되지 않은 ABSENT). */
  record Absence(long eventId, long studentId, String student, String className, LocalDate on) {}

  /** 「보강」이라고 메모한 등원·지각 기록. 결석 뒤 날짜에 있으면 그 결석은 보강이 잡힌 것으로 본다. */
  record Makeup(long studentId, LocalDate on) {}

  /** more: 펼쳐야 보이는 줄(금액·작업 번호 등). */
  record Alert(String kind, int priority, String title, String detail, List<Action> actions, String hideKey,
      List<String> more) {
    Alert {
      more = more == null ? List.of() : List.copyOf(more);
    }

    Alert(String kind, int priority, String title, String detail, List<Action> actions, String hideKey) {
      this(kind, priority, title, detail, actions, hideKey, List.of());
    }
  }

  record ClassSlot(String time, String name) {}

  record Release(String key, String title, String link) {}

  /** 알림을 만드는 건수. 못 읽은 항목은 0으로 둔다(없는 일을 지어내지 않음). academy=false면 학원 기록이 없는 사용자. */
  record Facts(boolean admin, boolean academy, int pendingApprovals, int stalledJobs, int govDeadlines, Long govNearestDays,
      int unpaid, int gradingPending, List<ClassSlot> today, List<ClassSlot> tomorrow, List<Release> releases,
      int inboxWaiting, List<Absence> absences, LedgerDue ledger) {
    /** inboxWaiting: 다른 AI(F2R 연결·자료함 메일)가 보내 사용자가 아직 고르지 않은 자료 수. */
    Facts(boolean admin, boolean academy, int pendingApprovals, int stalledJobs, int govDeadlines, Long govNearestDays,
        int unpaid, int gradingPending, List<ClassSlot> today, List<ClassSlot> tomorrow, List<Release> releases) {
      this(admin, academy, pendingApprovals, stalledJobs, govDeadlines, govNearestDays, unpaid, gradingPending, today,
          tomorrow, releases, 0);
    }

    Facts(boolean admin, boolean academy, int pendingApprovals, int stalledJobs, int govDeadlines, Long govNearestDays,
        int unpaid, int gradingPending, List<ClassSlot> today, List<ClassSlot> tomorrow, List<Release> releases,
        int inboxWaiting) {
      this(admin, academy, pendingApprovals, stalledJobs, govDeadlines, govNearestDays, unpaid, gradingPending, today,
          tomorrow, releases, inboxWaiting, List.of());
    }

    Facts(boolean admin, boolean academy, int pendingApprovals, int stalledJobs, int govDeadlines, Long govNearestDays,
        int unpaid, int gradingPending, List<ClassSlot> today, List<ClassSlot> tomorrow, List<Release> releases,
        int inboxWaiting, List<Absence> absences) {
      this(admin, academy, pendingApprovals, stalledJobs, govDeadlines, govNearestDays, unpaid, gradingPending, today,
          tomorrow, releases, inboxWaiting, absences, null);
    }
  }

  /** 카드매출을 넣은 지 일주일이 넘었을 때만 있다(없으면 null). week: 「이번 주는 넘기기」가 숨길 주(예: 2026-w52). */
  record LedgerDue(LocalDate latest, String week) {}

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
  private LedgerCollectService ledgerCollect;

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
    var hides = hides(principal, workspace);
    Facts facts = workspace == CodiAppAccess.PERSONAL ? personalFacts() : facts(principal, workspace, today, hides);
    var shown = new ArrayList<>(visible(live(principal), hides, today));
    shown.addAll(visible(compose(facts), hides, today));
    return greet(List.copyOf(shown), address(principal));
  }

  @Autowired(required = false)
  private ObjectProvider<CodiLiveCards> liveCards;

  /** 맡긴 일 카드(상태·결과). 일반 알림 수({@link #MAX})와 따로 센다. */
  private List<Alert> live(AuthenticatedPrincipal principal) {
    var cards = liveCards == null ? null : liveCards.getIfAvailable();
    if (cards == null) return List.of();
    return safe(() -> cards.read(principal), List.of());
  }

  /** 아침 브리핑: 같은 알림 목록에 오늘 수업을 더한 제목 1줄 + 항목 3~5개. */
  Briefing briefing(AuthenticatedPrincipal principal) {
    long workspace = access.requireWorkspace(principal);
    LocalDate today = LocalDate.now(clock);
    var hides = hides(principal, workspace);
    Facts facts = workspace == CodiAppAccess.PERSONAL ? personalFacts() : facts(principal, workspace, today, hides);
    return brief(facts, visible(compose(facts), hides, today), address(principal));
  }

  /** 대화 답에 쓰는 짧은 요약. 실패해도 대화는 이어진다. */
  String promptSummary(AuthenticatedPrincipal principal, long academy) {
    if (academy == CodiAppAccess.PERSONAL) return "";
    try {
      LocalDate today = LocalDate.now(clock);
      var hides = hides(principal, academy);
      return summary(visible(compose(facts(principal, academy, today, hides)), hides, today));
    } catch (RuntimeException failure) {
      LOG.debug("codi alerts summary skipped: {}", failure.getClass().getSimpleName());
      return "";
    }
  }

  /**
   * 「다음에」(TODAY: 오늘만), 「다시 보지 않기」·「이 알림 끄기」(KIND: 이 종류 계속), 「이번 건만 넘기기」(ITEM: 이 키만 계속).
   * ITEM은 표를 바꾸지 않으려고 scope=KIND 줄에 종류가 아닌 전체 키(예: ABSENCE_MAKEUP:42)를 넣어 둔다.
   */
  void hide(AuthenticatedPrincipal principal, String key, String scope) {
    long workspace = access.requireWorkspace(principal);
    if (key == null || !KEY.matcher(key).matches()) throw new IllegalArgumentException("숨길 알림을 확인해 주세요.");
    String requested = scope == null ? "" : scope;
    String stored = switch (requested) {
      case "TODAY" -> "DAY";
      case "KIND" -> "KIND";
      case "ITEM" -> {
        if (key.indexOf(':') < 0) throw new IllegalArgumentException("이 건만 숨길 알림을 확인해 주세요.");
        yield "KIND";
      }
      default -> throw new IllegalArgumentException("숨기는 방식을 확인해 주세요.");
    };
    String target = "KIND".equals(requested) ? kindOf(key) : key;
    List<Absence> skipped = "ITEM".equals(requested) && ABSENCE.equals(kindOf(key))
        ? upTo(safe(() -> absences(principal, workspace, hides(principal, workspace)), List.<Absence>of()), key)
        : List.of();
    store(principal, workspace, stored, target);
    // 넘기기는 해결이 아니다: 해결 지표(alert_resolved)에 세지 않고 따로 남긴다.
    if (!skipped.isEmpty()) LOG.info(skip(skipped));
  }

  /**
   * 알림의 「보강 안내문 만들기」에서 시작해 원장이 승인·저장한 안내문이면, 그 단추에 연결된 결석만 해결로 남긴다(결석마다 한 줄).
   * 안내문 내용(「보강」이라는 낱말)으로는 판단하지 않는다. 연결된 결석 중 지금 알림에 남은 것만 쓴다(다른 결석·다른 학원 id는 무시).
   */
  void resolveByNotice(AuthenticatedPrincipal principal, long academy, List<Long> eventIds) {
    if (academy == CodiAppAccess.PERSONAL || eventIds == null || eventIds.isEmpty()) return;
    var hides = hides(principal, academy);
    if (hides.stream().anyMatch(h -> "KIND".equals(h.scope()) && ABSENCE.equals(h.key()))) return; // 알림을 끈 사람
    var linked = absences(principal, academy, hides).stream().filter(a -> eventIds.contains(a.eventId())).toList();
    if (linked.isEmpty()) return;
    for (var a : linked) store(principal, academy, "KIND", ABSENCE_EVENT + a.eventId());
    LOG.info(resolution("NOTICE_DRAFT", linked));
  }

  private void store(AuthenticatedPrincipal principal, long workspace, String scope, String key) {
    db.update("INSERT INTO codi_alert_hides(owner_id,academy_id,scope,hide_key,hidden_on) VALUES(?,?,?,?,?)"
            + " ON DUPLICATE KEY UPDATE hidden_on=VALUES(hidden_on)",
        principal.userId(), workspace, scope, key, java.sql.Date.valueOf(LocalDate.now(clock)));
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

  private Facts facts(AuthenticatedPrincipal principal, long academy, LocalDate today, List<Hide> hides) {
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
    var absences = safe(() -> openAbsences(principal, academy, business, today, hides), List.<Absence>of());
    return new Facts(admin, true, approvals, stalled, gov.size(), nearest(gov), unpaid, grading,
        slots(list, today), slots(list, today.plusDays(1)), releases, inbox, absences, ledgerDue(owner, today));
  }

  @Autowired(required = false)
  void setLedgerCollect(LedgerCollectService ledgerCollect) {
    this.ledgerCollect = ledgerCollect;
  }

  private LedgerDue ledgerDue(AuthenticatedPrincipal owner, LocalDate today) {
    if (ledgerCollect == null) return null;
    var due = safe(() -> ledgerCollect.due(owner), null);
    return due == null ? null : new LedgerDue(due.latest(), week(today));
  }

  static String week(LocalDate day) {
    return day.get(java.time.temporal.IsoFields.WEEK_BASED_YEAR) + "-w" + day.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR);
  }

  /** 지금 알림에 남은(해결 안 된) 결석. 사업장이 없으면 빈 목록. */
  private List<Absence> absences(AuthenticatedPrincipal principal, long academy, List<Hide> hides) {
    var owner = principal.forCodiAcademy(academy);
    Long business = businesses.allowedBusinesses(owner).stream().findFirst().map(b -> b.businessId()).orElse(null);
    if (business == null) return List.of();
    return openAbsences(principal, academy, business, LocalDate.now(clock), hides);
  }

  /**
   * 알림에 남길 결석. 그 사이 「보강」 등원·지각으로 해결된 결석은 결석마다 한 줄로 남기고 해결 지표(MAKEUP_ATTENDANCE)를 한 번 쓴다.
   * 같은 결석은 다음 번에 이미 남긴 줄로 걸러져 두 번 세지 않는다. 알림을 끈 사람은 남기지 않는다.
   */
  private List<Absence> openAbsences(AuthenticatedPrincipal principal, long academy, long business, LocalDate today,
      List<Hide> hides) {
    var rows = absenceRows(business, today);
    var makeups = makeupRows(business, today);
    long watermark = absenceWatermark(hides);
    var resolved = resolvedEvents(hides);
    var madeUp = madeUp(rows, makeups, watermark, resolved);
    if (!madeUp.isEmpty() && hides.stream().noneMatch(h -> "KIND".equals(h.scope()) && ABSENCE.equals(h.key()))) {
      for (var a : madeUp) store(principal, academy, "KIND", ABSENCE_EVENT + a.eventId());
      LOG.info(resolution("MAKEUP_ATTENDANCE", madeUp));
    }
    return unresolved(rows, makeups, watermark, resolved);
  }

  /** 최근 {@link #ABSENCE_DAYS}일(한국 날짜, 오늘 포함) 정정되지 않은 결석. 퇴원·졸업 학생은 뺀다. */
  private List<Absence> absenceRows(long business, LocalDate today) {
    return db.query("SELECT e.event_id,e.student_id,s.name,c.name,e.occurred_on"
            + " FROM easy_attendance_events e JOIN easy_students s ON s.student_id=e.student_id"
            + " LEFT JOIN easy_classes c ON c.class_id=e.class_id"
            + " WHERE e.business_id=? AND e.event_type='ABSENT' AND e.superseded=0 AND s.status='ENROLLED'"
            + " AND e.occurred_on BETWEEN ? AND ? ORDER BY e.occurred_on,e.event_id LIMIT 200",
        (row, n) -> new Absence(row.getLong(1), row.getLong(2), row.getString(3), row.getString(4),
            row.getDate(5).toLocalDate()),
        business, java.sql.Date.valueOf(today.minusDays(ABSENCE_DAYS - 1)), java.sql.Date.valueOf(today));
  }

  /** 같은 기간에 메모에 「보강」이 들어간 등원·지각(정정되지 않은 것). */
  private List<Makeup> makeupRows(long business, LocalDate today) {
    return db.query("SELECT student_id,occurred_on FROM easy_attendance_events WHERE business_id=?"
            + " AND event_type IN ('CHECK_IN','LATE') AND superseded=0 AND note LIKE ? AND occurred_on BETWEEN ? AND ?",
        (row, n) -> new Makeup(row.getLong(1), row.getDate(2).toLocalDate()),
        business, "%" + MAKEUP_WORD + "%", java.sql.Date.valueOf(today.minusDays(ABSENCE_DAYS - 1)), java.sql.Date.valueOf(today));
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
      actions.add(Action.open("/admin/coord/approvals")); // 원장(TUTOR)도 자기 초안 승인 화면을 연다(2026-12-19).
      out.add(new Alert("APPROVAL", 90, "제가 만든 초안 " + f.pendingApprovals() + "건이 승인을 기다리고 있어요.",
          "보시고 괜찮으면 승인만 눌러 주세요. 그 전에는 기록하지 않아요.", List.copyOf(actions), "APPROVAL"));
    }
    if (f.stalledJobs() > 0)
      out.add(new Alert("STALLED", 80, "맡겨 주신 제작 작업 " + f.stalledJobs() + "건이 하루 넘게 그대로예요.",
          "이어서 할지 정리할지 같이 골라 볼까요?",
          List.of(Action.ask("코디에게 맡기기", "멈춘 제작 작업 같이 정리해 줘"), Action.open("/dashboard/factory")), "STALLED"));
    if (f.academy() && f.ledger() != null)
      out.add(new Alert("LEDGER_COLLECT", 78, "카드매출을 장부에 넣을 때가 됐어요.",
          "장부에 " + f.ledger().latest().getMonthValue() + "월 " + f.ledger().latest().getDayOfMonth()
              + "일까지 들어 있어요. 여신금융협회 로그인만 해 주시면 돼요.",
          List.of(new Action("OPEN", "장부 수집하기", "/ledger/collect"), Action.hide("이번 주는 넘기기", "ITEM")),
          "LEDGER_COLLECT:" + f.ledger().week()));
    if (f.academy() && f.gradingPending() > 0)
      out.add(new Alert("GRADING", 70, "채점 기다리는 답지가 " + f.gradingPending() + "건 있어요. 먼저 볼까요?",
          "사진을 보고 제가 바로 채점해 드릴게요.",
          List.of(Action.ask("코디에게 맡기기", "채점 대기 목록 보여 줘"), Action.open("/easy/records")), "GRADING"));
    if (f.academy() && !f.absences().isEmpty()) out.add(absenceAlert(f.absences()));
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

  /** 숨긴 카드를 빼고 최대 {@link #MAX}개만 남긴다. DAY는 숨긴 그날만, KIND는 계속(종류 전체 또는 그 키 하나). */
  static List<Alert> visible(List<Alert> alerts, List<Hide> hides, LocalDate today) {
    return alerts.stream().filter(a -> hides.stream().noneMatch(h ->
            "KIND".equals(h.scope()) ? h.key().equals(a.kind()) || h.key().equals(a.hideKey())
                : h.key().equals(a.hideKey()) && h.on().equals(today)))
        .limit(MAX).toList();
  }

  /**
   * 보강이 안 잡힌 결석 카드. 학생 이름은 가린 이름(김○수)만, 반과 날짜를 붙인다. 한 학생의 결석은 한 줄로 모은다.
   * 우선순위 72: 승인 대기·멈춘 작업·D-3 공고(급한 일)보다 낮고, 채점·자료함·수납·수업 준비(평소 준비)보다 높다.
   */
  static Alert absenceAlert(List<Absence> absences) {
    var byStudent = new LinkedHashMap<Long, List<Absence>>();
    for (var a : absences) byStudent.computeIfAbsent(a.studentId(), id -> new ArrayList<>()).add(a);
    var lines = byStudent.values().stream().limit(ABSENCE_NAMES).map(CodiProactiveAlerts::absenceLine).toList();
    String who = String.join(", ", lines)
        + (byStudent.size() > ABSENCE_NAMES ? " 외 " + (byStudent.size() - ABSENCE_NAMES) + "명" : "");
    String title = "최근 일주일 결석 " + byStudent.size() + "명, 보강이 아직 안 잡혔어요.";
    String detail = who + ". 보강 안내문 초안은 제가 쓸게요. 보내기는 직접 해 주세요.";
    var actions = new ArrayList<Action>();
    // 안내문은 학생마다 따로 만든다. 단추마다 그 학생의 결석 id를 숨겨 붙여, 승인·저장하면 그 학생 결석만 해결로 남긴다.
    for (var same : byStudent.values().stream().limit(ABSENCE_NAMES).toList()) {
      String line = absenceLine(same);
      String ask = "최근 일주일 결석했는데 보강이 아직 안 잡힌 " + line
          + " 학부모님께 보낼 보강 안내문 초안 써 줘. 학생 실명은 넣지 말고 보강 날짜·시간은 비워 둬.";
      String label = byStudent.size() == 1 ? "보강 안내문 만들기"
          : CoordinatorService.maskName(same.getFirst().student()) + " 안내문";
      actions.add(new Action("ASK", label, ask, absenceRef(same)));
    }
    actions.add(Action.hide("이번 건만 넘기기", "ITEM"));
    actions.add(Action.hide("이 알림 끄기", "KIND"));
    return new Alert(ABSENCE, 72, title, detail, List.copyOf(actions), absenceKey(absences));
  }

  /** 한 학생 결석들의 연결값: ABSENCE_MAKEUP:10-11. */
  static String absenceRef(List<Absence> sameStudent) {
    return ABSENCE + ":" + String.join("-", sameStudent.stream().map(a -> String.valueOf(a.eventId())).toList());
  }

  /** 대화 요청이 돌려준 연결값의 출결 id. 형식이 다르면 빈 목록. */
  static List<Long> refIds(String ref) {
    if (ref == null) return List.of();
    var m = REF.matcher(ref);
    if (!m.matches()) return List.of();
    return java.util.Arrays.stream(m.group(1).split("-")).map(Long::parseLong).distinct().toList();
  }

  /** 김○수(중2반, 12월 8일·12월 10일). 반이 없으면 날짜만. */
  static String absenceLine(List<Absence> sameStudent) {
    var first = sameStudent.getFirst();
    String dates = String.join("·", sameStudent.stream().map(a -> a.on().getMonthValue() + "월 " + a.on().getDayOfMonth() + "일")
        .distinct().toList());
    String klass = first.className() == null ? "" : first.className().strip();
    return CoordinatorService.maskName(first.student()) + "(" + (klass.isEmpty() ? "" : klass + ", ") + dates + ")";
  }

  static String absenceKey(List<Absence> absences) {
    return ABSENCE + ":" + absences.stream().mapToLong(Absence::eventId).max().orElse(0);
  }

  /** 「이번 건만 넘기기」로 넘긴 카드의 가장 큰 출결 id. 그보다 큰 id(새 결석)만 다시 알린다(event- 줄은 세지 않는다). */
  static long absenceWatermark(List<Hide> hides) {
    return hides.stream().filter(h -> "KIND".equals(h.scope()) && h.key().startsWith(ABSENCE + ":"))
        .map(h -> h.key().substring(ABSENCE.length() + 1)).filter(id -> id.matches("[0-9]{1,18}"))
        .mapToLong(Long::parseLong).max().orElse(0);
  }

  /** 결석마다 해결로 남긴 줄(ABSENCE_MAKEUP:event-<id>)의 출결 id. */
  static java.util.Set<Long> resolvedEvents(List<Hide> hides) {
    return hides.stream().filter(h -> "KIND".equals(h.scope()) && h.key().startsWith(ABSENCE_EVENT))
        .map(h -> h.key().substring(ABSENCE_EVENT.length())).filter(id -> id.matches("[0-9]{1,18}"))
        .map(Long::parseLong).collect(java.util.stream.Collectors.toUnmodifiableSet());
  }

  /**
   * 해결 안 된 결석: 워터마크보다 새 결석 중, 결석마다 해결로 남기지 않았고,
   * 같은 학생이 결석일 뒤에 「보강」 메모가 있는 등원·지각을 하지 않은 것.
   */
  static List<Absence> unresolved(List<Absence> absences, List<Makeup> makeups, long watermark, java.util.Set<Long> resolved) {
    return absences.stream().filter(a -> a.eventId() > watermark && !resolved.contains(a.eventId()))
        .filter(a -> !madeUpLater(a, makeups))
        .toList();
  }

  /** 아직 해결로 남기지 않았는데 「보강」 등원·지각이 생긴 결석(넘긴 것·이미 남긴 것 제외). 해결 지표에 한 번만 센다. */
  static List<Absence> madeUp(List<Absence> absences, List<Makeup> makeups, long watermark, java.util.Set<Long> resolved) {
    return absences.stream().filter(a -> a.eventId() > watermark && !resolved.contains(a.eventId()))
        .filter(a -> madeUpLater(a, makeups))
        .toList();
  }

  private static boolean madeUpLater(Absence a, List<Makeup> makeups) {
    return makeups.stream().anyMatch(m -> m.studentId() == a.studentId() && m.on().isAfter(a.on()));
  }

  /** 「이번 건만 넘기기」를 누른 카드에 있던 결석(키의 id 이하). */
  static List<Absence> upTo(List<Absence> absences, String key) {
    String id = key.substring(key.indexOf(':') + 1);
    if (!id.matches("[0-9]{1,18}")) return List.of();
    long last = Long.parseLong(id);
    return absences.stream().filter(a -> a.eventId() <= last).toList();
  }

  /**
   * 해결 지표 한 줄(운영 로그). via = NOTICE_DRAFT(알림 단추에서 만든 안내문 승인·저장) 또는 MAKEUP_ATTENDANCE(「보강」 등원·지각).
   * 알림을 원장에게 처음 보인 시각은 저장하지 않으므로 걸린 분은 쓰지 않는다(결석 기록 시각은 원장 작업 시간이 아님).
   * 학생 이름·id는 넣지 않고 건수만 쓴다.
   */
  static String resolution(String via, List<Absence> resolved) {
    long students = resolved.stream().map(Absence::studentId).distinct().count();
    return "codi-metric alert_resolved kind=" + ABSENCE + " via=" + via + " absences=" + resolved.size()
        + " students=" + students;
  }

  /** 「이번 건만 넘기기」 지표 한 줄. 해결이 아니므로 alert_resolved와 이름을 나눈다. */
  static String skip(List<Absence> skipped) {
    long students = skipped.stream().map(Absence::studentId).distinct().count();
    return "codi-metric alert_skipped kind=" + ABSENCE + " absences=" + skipped.size() + " students=" + students;
  }

  /** 맨 앞 카드만 호칭으로 시작해 한 사람이 먼저 말을 거는 느낌을 준다. */
  static List<Alert> greet(List<Alert> alerts, String address) {
    if (alerts.isEmpty() || address == null || address.isBlank()) return alerts;
    var out = new ArrayList<>(alerts);
    var first = out.getFirst();
    out.set(0, new Alert(first.kind(), first.priority(), address + ", " + first.title(), first.detail(),
        first.actions(), first.hideKey(), first.more()));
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
    // 2026-12-13 원장 실사용: 이 줄의 건수만 보고 목록을 읽지 않은 채 「2건」이라고 답했다. 건수의 출처와, 내용은 도구로 읽는다는 사실을 적는다.
    text.append("\n건수는 이 요청을 받은 때의 서버 집계입니다. 각 항목의 목록·내용·지금 상태는 도구로 읽은 결과로 말합니다"
        + "(승인 기다리는 카드·초안은 " + f2r.tutor_solution.private_tutor_solution_back.domain.mcp.CodiAgentMcp.PENDING_APPROVALS + ").");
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
