package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.entity.StudentAppCode;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppCodeService;
import f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.service.StudentAppPrincipals;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.repository.TpExamRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.testprep.service.TestPrepService;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiStudentModels;
import f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiPhotoPayload;
import java.io.IOException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * F2R 학원 전용 코디(재원생 파일럿) — 학생 쪽 기능.
 * <ul>
 *   <li>학생은 원장이 보낸 초대 카드(기한 없는 링크)로 들어온 재원생 앱 로그인(STUDENT_APP)으로만 쓴다.</li>
 *   <li>학원 학생부는 <b>로그인한 접속 코드의 사업체·학생 번호</b>로만 읽는다. 요청에서 학생 번호를 받지 않으므로
 *       다른 학생 자료는 볼 수 없다.</li>
 *   <li>학생 자료는 이 학생의 코디 대화(자유대화·일반 업무·학원 핵심 업무 자리의 공급자 — Claude 또는 OpenAI, CODI_MODEL_POLICY_r1 §4)에만 쓰고,
 *       기록에는 익명 ID·학년·숫자만 남긴다.</li>
 * </ul>
 */
@Service
public class StudentCodiService {
  public static final String BRAND = "F2R 학원 전용 코디";
  static final String USAGE_NOTICE = "서비스를 개선하려고 기능 사용 기록(무엇을 눌렀는지·걸린 시간)을 익명으로 모아요. 대화 내용과 사진은 모으지 않아요. 단, 「학교 자료 올리기」와 「수행평가 도움」으로 보낸 사진·기록은 학원에 보관돼 원장님·선생님이 봐요. 「개선을 바라는 점」에 쓴 글은 이름 가운데를 가리고 학원 회의방에 올라가요.";
  static final String MEMBER_USAGE_NOTICE = "서비스를 개선하려고 기능 사용 기록(무엇을 눌렀는지·걸린 시간)을 익명으로 모아요. 대화 내용과 사진은 모으지 않아요. 「개선을 바라는 점」에 쓴 글은 이름 가운데를 가리고 F2R 회의방에 올라가요.";
  static final String IDEA_NOTICE = "여기 쓴 글은 이름 가운데를 가리고(김○수) 학년과 함께 학원 회의방에 올라가요. 원장님과 코디를 고치는 AI 비서들이 봐요. 앱을 고치는 데 쓰이고, 반영되면 내가 허락한 별명으로만 앱에 표시돼요.";
  /** 학원 전체 월 비용 상한(buildit.student-codi.monthly-cost-cap-krw)에 닿았을 때 학생에게 보이는 말. */
  /** 수행평가 도움 첫 단계 모델(원장 지시 2026-12-20: 하이쿠 → 막히면 테라·솔). */
  static final String COACH_MODEL = "claude-haiku-5-5";

  /** 수행평가 질문 앞에 붙는 도움 방식(대신 써 주지 않고 단계별로). */
  static String coachQuestion(String text, boolean deeper) {
    String body = StudentCodiBriefing.blank(text) ? "사진 속 수행평가 과제를 도와줘." : text.strip();
    return "[수행평가 도움" + (deeper ? " · 더 깊게" : "") + "] 대신 써 주지 말고, 과제 조건부터 정리한 뒤 무엇부터 할지 "
        + "한 단계씩 같이 해 줘. " + (deeper ? "앞 단계에서 막힌 부분을 더 자세히 풀어 줘. " : "") + "\n\n" + body;
  }

  static final String DAY_COST_FULL = "오늘 코디 몫을 다 썼어! 내일 아침에 다시 채워져. 급하면 원장님께 말해 줘.";
  static final String STUDENT_MONTH_FULL = "이번 달 내 코디 몫을 다 썼어. 다음 달 1일에 다시 채워져. 급하면 원장님께 말해 줘.";
  static final String MONTH_FULL = "이번 달 코디 사용량이 다 찼어. 원장님께 알려 줘.";
  static final long MAX_PHOTO_BYTES = 12L * 1024 * 1024;
  private static final String ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789";

  private final StudentAppCodeService codes;
  private final StudentCodiProfileRepository profiles;
  private final EasyStudentRepository students;
  private final EasyLessonRecordService lessonRecords;
  private final TpExamRepository exams;
  private final StudentCodiUsage usage;
  private final StudentCodiReport report;
  private final StudentCodiSettings settings;
  private final CodiStudentModels models;
  private final StudentCodiTools tools;
  private final StudentAcademyHomepage homepage;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();
  private MemberCodi memberCodi;

  @Autowired(required = false)
  void setMemberCodi(MemberCodi memberCodi) {
    this.memberCodi = memberCodi;
  }

  @Autowired
  public StudentCodiService(StudentAppCodeService codes, StudentCodiProfileRepository profiles, EasyStudentRepository students,
      EasyLessonRecordService lessonRecords, TpExamRepository exams, StudentCodiUsage usage, StudentCodiReport report,
      StudentCodiSettings settings, CodiStudentModels models, StudentCodiTools tools, StudentAcademyHomepage homepage) {
    this(codes, profiles, students, lessonRecords, exams, usage, report, settings, models, tools, homepage, Clock.systemDefaultZone());
  }

  /** 도구 없이(시험용). */
  StudentCodiService(StudentAppCodeService codes, StudentCodiProfileRepository profiles, EasyStudentRepository students,
      EasyLessonRecordService lessonRecords, TpExamRepository exams, StudentCodiUsage usage, StudentCodiReport report,
      StudentCodiSettings settings, CodiStudentModels models, Clock clock) {
    this(codes, profiles, students, lessonRecords, exams, usage, report, settings, models, null, null, clock);
  }

  StudentCodiService(StudentAppCodeService codes, StudentCodiProfileRepository profiles, EasyStudentRepository students,
      EasyLessonRecordService lessonRecords, TpExamRepository exams, StudentCodiUsage usage, StudentCodiReport report,
      StudentCodiSettings settings, CodiStudentModels models, StudentCodiTools tools, StudentAcademyHomepage homepage,
      Clock clock) {
    this.codes = codes;
    this.profiles = profiles;
    this.students = students;
    this.lessonRecords = lessonRecords;
    this.exams = exams;
    this.usage = usage;
    this.report = report;
    this.settings = settings;
    this.models = models;
    this.tools = tools;
    this.homepage = homepage;
    this.clock = clock;
  }

  /** 로그인한 학생 한 명(접속 코드가 정한 사업체·학생). */
  record Me(StudentAppCode code, EasyStudent student, StudentCodiProfile profile) {
    Long businessId() { return code.getBusinessId(); }
    /** 학원에 다니지 않는 회원 학생. */
    boolean member() { return student != null && student.getStatus() == EasyStudentStatus.MEMBER; }
    Integer grade() { return student.getGrade() == null ? null : student.getGrade().intValue(); }
  }

  /** 학원 기록 중 학생 본인에게 보여도 되는 것만(원장 메모·출결·다른 학생 없음). */
  record Academy(String lessonRange, String nextHomework, List<String> weakTopics) {}

  @Transactional
  Me me(AuthenticatedPrincipal p) {
    if (!StudentAppPrincipals.is(p)) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "초대 링크로 들어와 주세요.");
    StudentAppCode code = codes.activeSession(StudentAppPrincipals.codeId(p), StudentAppPrincipals.studentId(p))
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "초대 링크로 다시 들어와 주세요."));
    EasyStudent student = students.findById(code.getStudentId())
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "초대 링크로 다시 들어와 주세요."));
    StudentCodiProfile profile = profiles.findByBusinessIdAndStudentId(code.getBusinessId(), code.getStudentId())
        .orElseGet(() -> profiles.save(new StudentCodiProfile(code.getBusinessId(), code.getStudentId(), newAnonId(), now())));
    return new Me(code, student, profile);
  }

  /** 하루 횟수·학생 1명 하루/월 비용·학원 월 상한을 넘었으면 429. AI를 부르기 전에 쓴다(입시상담 등 다른 학생 기능도 같은 한도). */
  int checkLimits(Me me) {
    return checkLimits(me, MemberCodi.Kind.TALK);
  }

  int checkLimits(Me me, MemberCodi.Kind kind) {
    int used = checkCounts(me, kind);
    if (dayCostFull(me)) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, DAY_COST_FULL);
    return used;
  }

  /** 오늘 비용 몫을 다 썼는가. 이때 글 질문은 멈추지 않고 하이쿠가 이어서 답한다(원장 지시 2026-12-24). */
  private boolean dayCostFull(Me me) {
    return !pays(me) && usage.costTodayMilliwon(me.profile().getAnonId()) >= settings.studentDailyCostKrw * 1000;
  }

  /** 회원 값(하루 무료 횟수와 포인트)으로 세는가. 학원에 연결된 회원도 회원 값으로 센다. */
  private boolean pays(Me me) {
    return me.member() || (memberCodi != null && memberCodi.covers(me.student().getStudentId()));
  }

  /** 학원 자리로 들어온 학생인가(재원생이거나 학원에 연결된 회원). */
  boolean atAcademy(AuthenticatedPrincipal p) {
    return !me(p).member();
  }

  private String noteKey(Me me) {
    Long seat = me.member() || memberCodi == null ? null : memberCodi.memberSeatOf(me.student().getStudentId());
    return seat == null ? me.profile().getAnonId() : profiles.findByBusinessIdAndStudentId(memberCodi.memberBusinessId(), seat)
        .map(StudentCodiProfile::getAnonId).orElse(me.profile().getAnonId());
  }

  /** 하루 비용을 뺀 나머지 한도: 하루 횟수, 학생 1명 월 비용, 학원 월 상한. 회원 학생은 대신 무료 횟수와 포인트를 본다. */
  int checkCounts(Me me) {
    return checkCounts(me, MemberCodi.Kind.TALK);
  }

  private int checkCounts(Me me, MemberCodi.Kind kind) {
    if (pays(me)) {
      memberCodi.require(me.student().getStudentId(), kind);
      return usage.aiCallsToday(me.profile().getAnonId());
    }
    return checkCounts(me.businessId(), me.profile().getAnonId());
  }

  private int checkCounts(Long businessId, String anon) {
    int used = usage.aiCallsToday(anon);
    if (used >= settings.dailyLimit) {
      throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "오늘은 여기까지! 내일 아침에 다시 채워져. 급하면 원장님께 말해 줘.");
    }
    if (usage.costMonthMilliwon(anon) >= settings.studentMonthlyCostKrw * 1000) {
      throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, STUDENT_MONTH_FULL);
    }
    if (usage.monthCapReached(businessId)) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, MONTH_FULL);
    return used;
  }

  /** 오늘 몫 중 남은 비율(0~100). 학생에게 원 단위 대신 보여 준다. */
  static int leftPct(long spentMilliwon, long capKrw) {
    if (capKrw <= 0) return 0;
    long left = capKrw * 1000 - spentMilliwon;
    long cap = capKrw * 1000;
    return (int) Math.max(0, Math.min(100, (left * 100 + cap - 1) / cap)); // 조금이라도 남으면 1% 이상
  }

  int dailyLimit() {
    return settings.dailyLimit;
  }

  Me consentedMe(AuthenticatedPrincipal p) {
    return consented(p);
  }

  /** 회원 학생이 답을 받은 뒤 한 번 센다(무료 또는 포인트). 재원생은 null. */
  MemberCodi.Status charged(Me me, MemberCodi.Kind kind) {
    return pays(me) ? memberCodi.charge(me.student().getStudentId(), kind) : null;
  }

  /** 출결·숙제·선생님 글처럼 학원 기록이 있어야 하는 기능. 회원 학생이면 403. */
  static Me academyOnly(Me me) {
    if (me != null && me.member()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "F2R 학원에 다니는 학생이 쓰는 기능이야.");
    return me;
  }

  /** 원장이 이 학생에게 끈 기능이면 403. */
  static void requireFeature(Me me, String key) {
    if ("MATERIALS".equals(key)) academyOnly(me);
    if (!me.profile().featureOn(key)) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "이 기능은 지금 꺼져 있어. 쓰고 싶으면 원장님께 말해 줘.");
    }
  }

  private Me consented(AuthenticatedPrincipal p) {
    Me me = me(p);
    if (!me.profile().consented()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "먼저 동의 화면을 확인해 줘.");
    return me;
  }

  /** 두 글자 성(복성). 네 글자 이상 이름이 이것으로 시작하면 두 글자를 뺀다. */
  static final List<String> TWO_CHAR_SURNAMES = List.of("남궁", "황보", "제갈", "선우", "독고", "사공", "서문");

  /**
   * 호칭: 학생이 정한 별명, 없으면 성을 뺀 이름.
   * 두 글자는 그대로, 세 글자는 첫 글자(성)를 뺀다(김민수 → 민수). 네 글자 이상은 복성(남궁 등)으로 시작할 때만
   * 두 글자를 빼고, 아니면 이름 전체를 부른다(시험학생 → 시험학생). 성을 잘못 떼어 「험학생」처럼 부르지 않기 위해서다.
   */
  static String callName(String nickname, String name) {
    if (nickname != null && !nickname.isBlank()) return nickname.strip();
    if (name == null || name.isBlank()) return "친구";
    String n = name.strip();
    int len = n.codePointCount(0, n.length());
    if (len <= 2) return n;
    if (len == 3) return n.substring(n.offsetByCodePoints(0, 1));
    return TWO_CHAR_SURNAMES.stream().anyMatch(n::startsWith) ? n.substring(n.offsetByCodePoints(0, 2)) : n;
  }

  @SuppressWarnings("unchecked")
  static Academy academy(Map<String, Object> book) {
    String range = null, homework = null;
    for (var lesson : (List<EasyLessonRecordService.LessonView>) book.getOrDefault("lessons", List.of())) {
      if (range == null && !StudentCodiBriefing.blank(lesson.lessonRange())) range = lesson.lessonRange();
      if (homework == null && !StudentCodiBriefing.blank(lesson.nextHomework())) homework = lesson.nextHomework();
    }
    List<String> weak = new ArrayList<>();
    if (book.get("weakness") instanceof EasyLessonRecordService.WeaknessView w && w.topics() != null) {
      w.topics().stream().map(EasyLessonRecordService.WeaknessTopic::topic).filter(t -> t != null && !t.isBlank())
          .limit(3).forEach(weak::add);
    }
    if (weak.isEmpty()) {
      ((List<EasyLessonRecordService.TopicCount>) book.getOrDefault("wrongTopics", List.of())).stream()
          .map(EasyLessonRecordService.TopicCount::topic).filter(t -> !"분류 없음".equals(t)).limit(3).forEach(weak::add);
    }
    return new Academy(range, homework, weak);
  }

  private Academy academy(Me me) {
    return academy(lessonRecords.studentBook(me.businessId(), me.student().getStudentId()));
  }

  /** 우리 학교 자료: F2R 디지털 내신문제(/naesintest) 중 이 학생 학교의 공개 회차 이름. */
  List<String> schoolMaterials(String school) {
    if (school == null || school.isBlank()) return List.of();
    String key = school.strip();
    return exams.findByKindAndStatusOrderByExamIdAsc(TestPrepService.KIND_NAESIN, "PUBLISHED").stream()
        .filter(e -> (e.getTitle() + " " + (e.getSubtitle() == null ? "" : e.getSubtitle())).contains(key))
        .limit(10).map(e -> "디지털 내신문제: " + e.getTitle()).toList();
  }

  @Transactional
  @SuppressWarnings("unchecked")
  public Map<String, Object> home(AuthenticatedPrincipal p) {
    Me me = me(p);
    StudentCodiProfile pf = me.profile();
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("brand", BRAND);
    out.put("callName", callName(pf.getNickname(), me.student().getName()));
    out.put("grade", me.grade());
    out.put("consented", pf.consented());
    // 오답노트는 학생 휴대폰에만 있다: 같은 기기를 다른 학생이 써도 섞이지 않게 학생별 열쇠(익명 ID)로 나눈다.
    // 학원에 연결된 회원은 연결 전에 쓰던 열쇠를 그대로 써서 휴대폰의 오답노트를 잃지 않는다.
    out.put("noteKey", noteKey(me));
    if (memberCodi != null) {
      out.put("connected", memberCodi.academyOf(me.student().getStudentId()));
      out.put("moved", me.member() && memberCodi.moved(me.student().getStudentId()));
    }
    var features = StudentCodiFeatures.switches(pf.getFeatureFlags());
    if (me.member()) features.put("MATERIALS", false);
    out.put("features", features);
    if (pays(me)) out.put("member", memberCodi.status(me.student().getStudentId()));
    out.put("usageNotice", me.member() ? MEMBER_USAGE_NOTICE : USAGE_NOTICE);
    out.put("ideaNotice", IDEA_NOTICE);
    out.put("nickname", pf.getNickname());
    out.put("creditOk", pf.isCreditOk());
    out.put("betaOk", pf.isBetaOk());
    out.put("promoOk", pf.isPromoOk());
    out.put("examTitle", pf.getExamTitle());
    out.put("examDate", pf.getExamDate() == null ? null : pf.getExamDate().toString());
    if (!pf.consented()) return out;
    out.put("academyUrl", homepage == null ? null : homepage.url(me.businessId()));
    LocalDate today = usage.todayKst();
    Academy a = academy(me);
    var cards = StudentCodiBriefing.cards(new StudentCodiBriefing.Input(callName(pf.getNickname(), me.student().getName()),
        pf.getExamTitle(), pf.getExamDate(), today, a.nextHomework(), a.lessonRange(), a.weakTopics()));
    out.put("cards", cards);
    out.put("daysLeft", StudentCodiBriefing.daysLeft(pf.getExamDate(), today));
    out.put("dailyLimit", settings.dailyLimit);
    out.put("usedToday", usage.aiCallsToday(pf.getAnonId()));
    out.put("todayLeftPct", leftPct(usage.costTodayMilliwon(pf.getAnonId()), settings.studentDailyCostKrw));
    out.put("performanceChip", settings.performanceChip);
    Map<String, Object> weekly = report.weekly(me.businessId(), null);
    out.put("candidates", weekly.get("candidates"));
    out.put("credits", ((List<Map<String, Object>>) weekly.get("reflected")).stream()
        .filter(r -> r.get("credit") != null && r.get("featureKey") != null)
        .collect(Collectors.toMap(r -> (String) r.get("featureKey"), r -> (String) r.get("credit"), (x, y) -> x)));
    return out;
  }

  public record Consent(boolean age14Plus, boolean guardianConfirmed) {}

  /** 만 14세 미만은 보호자 확인이 있어야 시작한다(학원 서면 동의는 원장 화면에서). 보호자 연락처는 받지 않는다. */
  @Transactional
  public Map<String, Object> consent(AuthenticatedPrincipal p, Consent c) {
    Me me = me(p);
    if (!me.profile().consented()) {
      if (c == null) throw new IllegalArgumentException("동의 내용을 확인해 줘.");
      if (!c.age14Plus() && !c.guardianConfirmed()) {
        throw new ResponseStatusException(HttpStatus.CONFLICT, "만 14세 미만은 보호자 동의가 필요해요. 보호자와 함께 확인해 줘.");
      }
      me.profile().consent(c.age14Plus() ? StudentCodiProfile.SELF : StudentCodiProfile.GUARDIAN, now());
    }
    return home(p);
  }

  /** 원장이 보호자 서면 동의서를 받았다고 표시한다. 이 사업체에서 접속 코드를 받은 재원생만. */
  @Transactional
  public void academyConsent(Long businessId, Long studentId) {
    if (!codes.status(businessId, studentId).active()) {
      throw new IllegalArgumentException("이 학원에서 초대한 재원생이 아닙니다.");
    }
    var profile = profiles.findByBusinessIdAndStudentId(businessId, studentId)
        .orElseGet(() -> profiles.save(new StudentCodiProfile(businessId, studentId, newAnonId(), now())));
    if (!profile.consented()) profile.consent(StudentCodiProfile.ACADEMY_PAPER, now());
  }

  /** 원장 화면: 학생 한 명의 기능을 켜고 끈다(AI 호출 없음). */
  @Transactional
  public void setFeature(Long businessId, Long studentId, String key, boolean on) {
    if (!codes.status(businessId, studentId).active()) {
      throw new IllegalArgumentException("이 학원에서 초대한 재원생이 아닙니다.");
    }
    var profile = profiles.findByBusinessIdAndStudentId(businessId, studentId)
        .orElseGet(() -> profiles.save(new StudentCodiProfile(businessId, studentId, newAnonId(), now())));
    profile.setFeature(key, on);
  }

  public record ProfileForm(String nickname, boolean creditOk, boolean betaOk, boolean promoOk, String examTitle, String examDate) {}

  @Transactional
  public Map<String, Object> updateProfile(AuthenticatedPrincipal p, ProfileForm f) {
    Me me = consented(p);
    String nick = trimTo(f.nickname(), 20);
    String title = trimTo(f.examTitle(), 60);
    LocalDate date = StudentCodiBriefing.blank(f.examDate()) ? null : LocalDate.parse(f.examDate().strip());
    me.profile().update(nick, f.creditOk(), f.betaOk(), f.promoOk(), title, date);
    return home(p);
  }

  public record Turn(String question, String answer) {}

  /** cards: 이 답에서 학생 도구가 만든 카드(링크 묶음 STUDENT_LINKS·휴대폰 PHONE_ACTION). 저장하지 않는다. member: 회원 학생의 남은 무료 횟수·포인트(재원생은 null). */
  public record Answer(String text, int usedToday, int dailyLimit, List<Map<String, Object>> cards, MemberCodi.Status member) {
    public Answer(String text, int usedToday, int dailyLimit) {
      this(text, usedToday, dailyLimit, List.of(), null);
    }
  }

  public Answer ask(AuthenticatedPrincipal p, String feature, String text, List<Turn> history, byte[] photo) {
    return ask(p, feature, text, history, photo, false);
  }

  /**
   * 칩·사진·직접 입력·말로 묻기. 학생은 무엇을 물을지 몰라도 칩 하나로 바로 결과를 받는다.
   * Claude 응답을 기다리는 동안 DB 트랜잭션을 잡지 않는다(기록은 각각 짧은 트랜잭션).
   */
  public Answer ask(AuthenticatedPrincipal p, String feature, String text, List<Turn> history, byte[] photo,
      boolean phoneReady) {
    long started = System.currentTimeMillis();
    Me me = consented(p);
    if (!StudentCodiFeatures.AI.contains(feature)) throw new IllegalArgumentException("알 수 없는 기능입니다.");
    String anon = me.profile().getAnonId();
    String question = StudentCodiFeatures.CHIP_PROMPTS.getOrDefault(feature, text);
    boolean deep = StudentCodiFeatures.PHOTO.equals(feature);
    boolean similar = StudentCodiFeatures.SIMILAR.equals(feature);
    boolean coach = StudentCodiFeatures.COACH.equals(feature);
    boolean coachDeep = StudentCodiFeatures.COACH_DEEP.equals(feature);
    var kind = similar ? MemberCodi.Kind.MAKE : deep || coachDeep ? MemberCodi.Kind.STRONG : MemberCodi.Kind.TALK;
    int used = checkCounts(me, kind);
    // 오늘 비용 몫이 차면 글 질문은 하이쿠만 이어서 답한다(횟수·월 한도는 그대로). 사진 풀이·비슷한 문제·「더 깊게」는 내일까지 쉰다.
    final boolean haikuOnly = dayCostFull(me);
    if (haikuOnly && (deep || similar || coachDeep)) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, DAY_COST_FULL);
    if (coach || coachDeep) {
      requireFeature(me, "COACH");
      if (StudentCodiBriefing.blank(question) && (photo == null || photo.length == 0)) {
        throw new IllegalArgumentException("수행평가 과제를 쓰거나 사진을 찍어 줘.");
      }
      question = coachQuestion(question, coachDeep);
    }
    if (similar) {
      requireFeature(me, "STUDY");
      boolean byType = !StudentCodiBriefing.blank(text);
      if (!byType && (history == null || history.isEmpty())) throw new IllegalArgumentException("먼저 문제를 찍어서 풀어 줘. 그다음 비슷한 문제를 낼게.");
      question = byType ? StudentCodiPractice.makeFor(text) : StudentCodiPractice.MAKE;
    }
    StudentCodiPrompt.Photo image = null;
    if (deep || (coach || coachDeep) && photo != null && photo.length > 0) {
      if (photo == null || photo.length == 0) throw new IllegalArgumentException("사진을 찍어 줘.");
      if (photo.length > MAX_PHOTO_BYTES) throw new IllegalArgumentException("사진이 너무 커. 12MB 아래로 찍어 줘.");
      try {
        var clean = CodiPhotoPayload.clean(photo);
        image = new StudentCodiPrompt.Photo(clean.bytes(), clean.mediaType());
      } catch (IOException e) {
        throw new IllegalArgumentException("사진을 읽지 못했어. JPG·PNG로 다시 찍어 줘.");
      }
      if (StudentCodiBriefing.blank(question)) question = "이 문제 풀어 줘. 힌트부터 단계별로.";
    }
    if (StudentCodiBriefing.blank(question)) throw new IllegalArgumentException("물어볼 내용을 말해 줘.");
    if (StudentCodiFeatures.TYPED.equals(feature) || StudentCodiFeatures.VOICE.equals(feature)) {
      // 대화 원문은 남기지 않고 요구 분류 이름만 남긴다.
      StudentCodiDemand.detect(question).ifPresent(cat ->
          usage.contribute(me.businessId(), anon, me.grade(), "REQUEST", cat.key(), null));
    }
    Academy a = academy(me);
    var pf = me.profile();
    var context = new StudentCodiPrompt.Context(callName(pf.getNickname(), me.student().getName()), me.grade(),
        me.student().getSchool(), pf.getExamTitle(), StudentCodiBriefing.daysLeft(pf.getExamDate(), usage.todayKst()),
        a.lessonRange(), a.nextHomework(), a.weakTopics(), schoolMaterials(me.student().getSchool()), me.member());
    List<StudentCodiPrompt.Turn> turns = history == null ? List.of()
        : history.stream().map(t -> new StudentCodiPrompt.Turn(t.question(), t.answer())).toList();
    final String asked = question;
    final StudentCodiPrompt.Photo shot = image;
    CodiStudentModels.Result reply;
    CodiStudentModels.Result handoff = null;
    final boolean haikuSol = settings.haikuSol(LocalDate.now(clock.withZone(java.time.ZoneId.of("Asia/Seoul"))));
    // 학생 도구: 로그인한 이 학생 범위만(학생 번호는 로그인 정보로, 모델 인자로 받지 않음).
    var turnTools = tools == null ? null : tools.open(p, me, phoneReady);
    try {
      var exchanges = StudentCodiPrompt.recent(turns).stream()
          .map(t -> new CodiStudentModels.Exchange(StudentCodiPrompt.clip(t.question()), StudentCodiPrompt.clip(t.answer())))
          .toList();
      java.util.function.BiFunction<String, String, com.anthropic.models.messages.MessageCreateParams> claude =
          (model, rule) -> StudentCodiPrompt.params(model, context, turns, asked, shot, rule);
      // 수행평가 도움은 늘 하이쿠가 먼저. haikuSol 날짜부터는 글 질문도 하이쿠가 먼저 답하고, 어렵다고 넘기거나 실패하면 센 모델(소넷).
      // 사진 풀이·비슷한 문제·「더 깊게」는 바로 소넷. 소넷도 못 쓰면 평소 자리(reply)가 이어서 답한다.
      boolean textFirst = haikuSol && shot == null && !similar && !coach && !coachDeep;
      CodiStudentModels.Result first = null;
      if (coach || haikuOnly) first = models.replyWithClaude(COACH_MODEL, claude, turnTools);
      else if (textFirst) first = models.replyWithClaude(COACH_MODEL,
          (model, rule) -> StudentCodiPrompt.params(model, context, turns, asked, null, StudentCodiPrompt.HANDOFF), turnTools);
      if (haikuOnly && first == null) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, DAY_COST_FULL);
      if (textFirst && !haikuOnly && first != null && StudentCodiPrompt.handedOff(first.text())) {
        handoff = first;
        first = null;
        if (pays(me)) memberCodi.require(me.student().getStudentId(), MemberCodi.Kind.STRONG); // 센 모델을 부르기 전에 본다.
      }
      if (first == null && textFirst && tools != null) turnTools = tools.open(p, me, phoneReady);  // 넘긴 답이 만든 카드는 버린다.
      if (first == null && haikuSol) first = models.replyStrong(settings.strongModel, StudentCodiPrompt.instructions(context),
          exchanges, StudentCodiPrompt.clip(asked), shot == null ? null : shot.bytes(),
          shot == null ? null : shot.mediaType().asString(), claude, turnTools);
      if (first == null && haikuSol && tools != null) turnTools = tools.open(p, me, phoneReady);  // 실패한 소넷이 만든 카드도 버린다.
      if (first == null) {
        try {
          first = models.reply(StudentCodiPrompt.instructions(context), exchanges, StudentCodiPrompt.clip(asked),
              shot == null ? null : shot.bytes(), shot == null ? null : shot.mediaType().asString(), claude, turnTools);
        } catch (RuntimeException blocked) {
          // 글 질문에서 테라(12/29부터는 소넷·테라)가 막히면 하이쿠가 이어서 답한다(원장 지시 2026-12-24). 하이쿠가 이미 실패했으면 다시 부르지 않는다.
          boolean haikuFailed = haikuSol && handoff == null;
          if (haikuFailed || coach || coachDeep || similar || shot != null) throw blocked;
          if (tools != null) turnTools = tools.open(p, me, phoneReady);  // 실패한 답이 만든 카드는 버린다.
          first = models.replyWithClaude(COACH_MODEL, claude, turnTools);
          if (first == null) throw blocked;
        }
      }
      reply = first;
    } catch (RuntimeException e) {
      usage.record(StudentCodiUsage.Event.simple(me.businessId(), anon, me.grade(), feature, "FAIL",
          (int) (System.currentTimeMillis() - started)));
      throw e;
    }
    String answer = reply.text();
    long in = reply.input();
    long out = reply.output();
    long cacheRead = reply.cacheRead();
    List<Map<String, Object>> cards = new ArrayList<>(turnTools == null ? List.of() : turnTools.cards());
    if (similar) {
      // 만든 문제를 다른 차례에서 정답 없이 다시 풀게 해, 정답이 같은 문제만 준다.
      var made = StudentCodiPractice.parse(answer);
      List<StudentCodiPractice.Problem> kept = List.of();
      if (made != null) {
        String check = StudentCodiPractice.checkPrompt(made);
        try {
          java.util.function.BiFunction<String, String, com.anthropic.models.messages.MessageCreateParams> ask =
              (model, rule) -> StudentCodiPrompt.params(model, context, List.of(), check, null, rule);
          var strong = haikuSol ? models.replyStrong(settings.strongModel, StudentCodiPrompt.instructions(context), List.of(),
              check, null, null, ask, null) : null;
          var checked = strong != null ? strong
              : models.reply(StudentCodiPrompt.instructions(context), List.of(), check, null, null, ask, null);
          in += checked.input();
          out += checked.output();
          cacheRead += checked.cacheRead();
          kept = StudentCodiPractice.agreed(made, checked.text());
        } catch (RuntimeException checkFailed) {
          kept = List.of();
        }
      }
      if (kept.isEmpty()) {
        usage.record(new StudentCodiUsage.Event(me.businessId(), anon, me.grade(), feature, "FAIL",
            (int) (System.currentTimeMillis() - started), (int) in, (int) out, (int) cacheRead,
            settings.deep.milliwon(in, out, cacheRead)));
        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "정답을 확인한 문제를 못 만들었어. 한 번 더 눌러 줘.");
      }
      answer = "「" + made.topic() + "」 비슷한 문제 " + kept.size() + "개야. 풀고 [채점]을 눌러 봐. 틀린 문제는 오답노트에 자동으로 넣어 둘게.";
      cards.add(StudentCodiPractice.card(made.topic(), kept));
    }
    var rates = "haiku".equals(reply.tier()) ? settings.haiku : "sonnet".equals(reply.tier()) ? settings.sonnet : deep || similar || coach || coachDeep || !Set.of("chat", "light").contains(reply.tier()) ? settings.deep : settings.light;
    long cost = rates.milliwon(in, out, cacheRead);
    if (handoff != null) {  // 소넷에게 넘긴 하이쿠 몫도 사용량·비용에 넣는다.
      cost += settings.haiku.milliwon(handoff.input(), handoff.output(), handoff.cacheRead());
      in += handoff.input();
      out += handoff.output();
      cacheRead += handoff.cacheRead();
    }
    usage.record(new StudentCodiUsage.Event(me.businessId(), anon, me.grade(), feature, "OK",
        (int) (System.currentTimeMillis() - started), (int) in, (int) out, (int) cacheRead, cost));
    if (pf.getFirstUseAt() == null) {
      pf.markFirstUse(now());
      profiles.save(pf);
    }
    if (handoff != null && !"haiku".equals(reply.tier())) kind = MemberCodi.Kind.STRONG;
    return new Answer(answer, used + 1, settings.dailyLimit, cards, charged(me, kind));
  }

  /**
   * 「선생님과 이야기」 방에서 코디가 할 말. 끼어들 자리가 아니거나 동의 전·기능 꺼짐·오늘 몫을 다 쓴 때는 빈 값(조용히 있는다).
   * 하루 횟수와 비용은 학생이 코디에게 물은 것과 함께 센다.
   */
  Optional<String> roomReply(Long businessId, Long studentId, String talk) {
    long started = System.currentTimeMillis();
    var student = students.findById(studentId).orElse(null);
    var pf = profiles.findByBusinessIdAndStudentId(businessId, studentId).orElse(null);
    if (student == null || pf == null || !pf.consented() || !pf.featureOn("COACH")) return Optional.empty();
    String anon = pf.getAnonId();
    try {
      checkCounts(businessId, anon); // 하이쿠만 쓰는 자리라 오늘 비용 몫이 차도 이어서 답한다(원장 지시 2026-12-24)
    } catch (ResponseStatusException full) {
      return Optional.empty();
    }
    Integer grade = student.getGrade() == null ? null : student.getGrade().intValue();
    Academy a = academy(lessonRecords.studentBook(businessId, studentId));
    var context = new StudentCodiPrompt.Context(callName(pf.getNickname(), student.getName()), grade, student.getSchool(),
        pf.getExamTitle(), StudentCodiBriefing.daysLeft(pf.getExamDate(), usage.todayKst()), a.lessonRange(), a.nextHomework(),
        a.weakTopics(), schoolMaterials(student.getSchool()));
    var reply = models.replyWithClaude(COACH_MODEL,
        (model, rule) -> StudentCodiPrompt.params(model, context, List.of(), talk, null, StudentCodiPrompt.ROOM), null);
    int took = (int) (System.currentTimeMillis() - started);
    if (reply == null) {
      usage.record(StudentCodiUsage.Event.simple(businessId, anon, grade, StudentCodiFeatures.ROOM, "FAIL", took));
      return Optional.empty();
    }
    usage.record(new StudentCodiUsage.Event(businessId, anon, grade, StudentCodiFeatures.ROOM, "OK", took, (int) reply.input(),
        (int) reply.output(), (int) reply.cacheRead(), settings.haiku.milliwon(reply.input(), reply.output(), reply.cacheRead())));
    return reply.text().contains(StudentCodiPrompt.QUIET) ? Optional.empty() : Optional.of(reply.text().strip());
  }

  /**
   * 학생 비서실장: 학생이 자기 외부 AI 비서 두 곳에 맡긴 일의 답(「비서 A」「비서 B」)을 비교한다(학원 핵심 업무 자리, 원장 비서실장과 같은 규칙).
   * 하루 한도에 한 번으로 센다. 답은 저장하지 않고, 번호·메일은 가린다.
   */
  public Map<String, Object> compare(AuthenticatedPrincipal p, tools.jackson.databind.JsonNode answers) {
    long started = System.currentTimeMillis();
    Me me = consented(p);
    String anon = me.profile().getAnonId();
    int used = checkLimits(me, MemberCodi.Kind.STRONG);
    var report = models.compareAssistants(answers);
    usage.record(new StudentCodiUsage.Event(me.businessId(), anon, me.grade(), StudentCodiFeatures.COMPARE, "OK",
        (int) (System.currentTimeMillis() - started), (int) report.input(), (int) report.output(), 0,
        settings.deep.milliwon(report.input(), report.output(), 0)));
    Map<String, Object> out = new LinkedHashMap<>(Map.of("report", report.text(), "usedToday", used + 1, "dailyLimit", settings.dailyLimit));
    var member = charged(me, MemberCodi.Kind.STRONG);
    if (member != null) out.put("member", member);
    return out;
  }

  /** 화면이 보고하는 사용 기록(AI 비용 없는 기능, 또는 AI 기능의 중단). */
  @Transactional
  public void event(AuthenticatedPrincipal p, String feature, String outcome, int latencyMs) {
    Me me = consented(p);
    boolean clientFeature = StudentCodiFeatures.CLIENT.contains(feature);
    // AI 기능의 성공은 서버만 기록한다. 화면은 중단(ABANDON)과 응답을 못 받은 실패(FAIL: 연결 끊김)만 보고한다.
    boolean aiTrouble = StudentCodiFeatures.AI.contains(feature) && !"OK".equals(outcome);
    if (!(clientFeature && !StudentCodiFeatures.AI.contains(feature)) && !aiTrouble) {
      throw new IllegalArgumentException("알 수 없는 기능 기록입니다.");
    }
    usage.record(StudentCodiUsage.Event.simple(me.businessId(), me.profile().getAnonId(), me.grade(), feature, outcome, latencyMs));
  }

  public record Idea(String kind, String text, Integer rating) {}

  /** 코디 함께 만들기: 바라는 점(한 줄·👍/👎), 기능 제안, 불편 신고. 이 기록에는 학년·익명 ID로만 남는다(비서방 글은 StudentCodiFeedbackRoom). */
  @Transactional
  public void contribute(AuthenticatedPrincipal p, Idea idea) {
    Me me = consented(p);
    if (idea == null || !List.of("FEEDBACK", "SUGGESTION", "ISSUE").contains(idea.kind())) {
      throw new IllegalArgumentException("종류를 골라 줘.");
    }
    Integer rating = idea.rating() == null || idea.rating() == 0 ? null : Integer.signum(idea.rating());
    String text = ideaText(idea.text());
    if (text == null && rating == null) throw new IllegalArgumentException("한 줄 의견이나 👍/👎를 골라 줘.");
    usage.contribute(me.businessId(), me.profile().getAnonId(), me.grade(), idea.kind(),
        text == null ? (rating > 0 ? "👍" : "👎") : text, rating);
    usage.record(StudentCodiUsage.Event.simple(me.businessId(), me.profile().getAnonId(), me.grade(),
        StudentCodiFeatures.FEEDBACK, "OK", 0));
  }

  @Transactional
  public void vote(AuthenticatedPrincipal p, String candidateKey) {
    Me me = consented(p);
    @SuppressWarnings("unchecked")
    var candidates = (List<StudentCodiInsights.Candidate>) report.weekly(me.businessId(), null).get("candidates");
    if (candidates.stream().noneMatch(c -> c.key().equals(candidateKey))) throw new IllegalArgumentException("이번 주 후보가 아니야.");
    usage.vote(me.businessId(), me.profile().getAnonId(), candidateKey);
    usage.record(StudentCodiUsage.Event.simple(me.businessId(), me.profile().getAnonId(), me.grade(),
        StudentCodiFeatures.VOTE, "OK", 0));
  }

  /** 내가 한 기여(제안 요약·채택 여부·반영 날짜·관련 번호). */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> myContributions(AuthenticatedPrincipal p) {
    Me me = consented(p);
    return usage.mine(me.profile().getAnonId());
  }

  /** 비서 앱에 맡길 때 코디가 정리해 건네는 공부 맥락. 이름·연락처는 넣지 않는다. 보내기는 학생이 승인한 뒤 화면에서. */
  @Transactional(readOnly = true)
  public Map<String, Object> handoff(AuthenticatedPrincipal p) {
    Me me = consented(p);
    Academy a = academy(me);
    var pf = me.profile();
    Long left = StudentCodiBriefing.daysLeft(pf.getExamDate(), usage.todayKst());
    List<String> lines = new ArrayList<>();
    lines.add("[코디가 정리한 내 공부 맥락]");
    if (me.grade() != null) lines.add("- 학년: " + StudentCodiPrompt.grade(me.student().getSchool(), me.grade()));
    if (left != null) lines.add("- 다음 시험: " + (StudentCodiBriefing.blank(pf.getExamTitle()) ? "시험" : pf.getExamTitle()) + " (D-" + left + ")");
    if (!StudentCodiBriefing.blank(a.lessonRange())) lines.add("- 시험 범위(학원 수업 범위): " + a.lessonRange());
    if (!a.weakTopics().isEmpty()) lines.add("- 약점: " + String.join(", ", a.weakTopics()));
    lines.add("- 수행평가 기준표: 코디에 기준표 사진을 올리면 여기에 함께 정리돼요.");
    return Map.of("text", String.join("\n", lines), "approvalRequired", true);
  }

  /** 학생이 자기 원본 기록(사용 기록·제안·투표)을 지운다. 익명 ID를 새로 바꿔 지운 기록과 끊는다. 주간 집계는 남는다. */
  @Transactional
  public void deleteMine(AuthenticatedPrincipal p) {
    Me me = me(p);
    usage.deleteStudent(me.profile().getAnonId());
    me.profile().rotateAnonId(newAnonId());
  }

  String newAnonId() {
    StringBuilder sb = new StringBuilder(12);
    for (int i = 0; i < 12; i++) sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
    return sb.toString();
  }

  /** 제안 글에서 전화번호·이메일을 가린다. */
  static String redact(String s) {
    if (s == null) return null;
    return s.replaceAll("01[016789][-\\s.]?\\d{3,4}[-\\s.]?\\d{4}", "[번호]")
        .replaceAll("[\\w.+-]+@[\\w-]+\\.[\\w.]+", "[메일]");
  }

  /** 개선 의견: 연락처를 가리고 1,000자까지, 줄바꿈은 쓴 그대로 둔다(원장 지시 2026-12-25 「쓴 글을 다 올려야 제대로 보고 고침」). */
  static String ideaText(String s) {
    if (s == null || s.isBlank()) return null;
    String t = redact(s).strip();
    return t.length() <= 1000 ? t : t.substring(0, 1000);
  }

  static String trimTo(String s, int max) {
    if (s == null || s.isBlank()) return null;
    String t = s.strip().replaceAll("\\s+", " ");
    return t.length() <= max ? t : t.substring(0, max);
  }

  private LocalDateTime now() {
    return LocalDateTime.now(clock);
  }
}
