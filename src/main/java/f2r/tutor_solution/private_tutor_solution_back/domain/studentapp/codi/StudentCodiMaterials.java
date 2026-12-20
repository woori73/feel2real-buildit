package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService;
import f2r.tutor_solution.private_tutor_solution_back.domain.inbox.InboxService;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * 학교 자료 올리기·수행평가 기록(원장 지시 2026-12-20 「학생앱을 학원이 관리」). 학생이 올린 사진과 수행평가 도움 기록은
 * 그 학원 원장의 받은 자료함(codi_inbox_items)으로 들어간다. 원장·세븐은 자료함에서 직보 저장·예상문제 제작(제작 공장)으로 잇는다.
 * 새 표 없이 자료함을 그대로 쓰고, 보낸 학생은 client_name(student-codi:학생번호)로 구분한다.
 */
@Service
public class StudentCodiMaterials {
  static final String CLIENT = "student-codi:";
  /** 수행평가 기록은 학원 관리용이라 학생 목록·취소에서 뺀다. */
  static final String COACH_CLIENT = "student-codi-coach:";
  /** 학생 한 명이 하루에 보낼 수 있는 사진 수(반복 업로드로 저장소가 차는 것만 막음). */
  static final int DAILY_PHOTOS = 60;
  private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(StudentCodiMaterials.class);
  static final int MAX_PHOTOS = 10;
  /** 화면에 보이는 보관 안내(보내기 전에 보여 준다). */
  static final String NOTICE = "올린 사진과 수행평가 도움 기록은 학원 서버에 보관돼서 원장님·선생님이 보고 수업 자료로 써. "
      + "친구 얼굴·이름·전화번호가 나온 사진은 올리지 마.";
  /** 학생이 고르는 자료 종류 → 자료함 분류. */
  static final Map<String, String> KINDS = Map.of(
      "PAST_EXAM", "PAST_EXAM", "SCOPE", "SCOPE", "PERFORMANCE", "OTHER", "OTHER", "OTHER");
  static final Map<String, String> KIND_LABELS = Map.of(
      "PAST_EXAM", "시험지", "SCOPE", "시험 범위·프린트", "PERFORMANCE", "수행평가", "OTHER", "기타 자료");

  record Academy(long ownerUserId, long academyId) {}

  private final StudentCodiService codi;
  private final InboxService inbox;
  private final StudentCodiUsage usage;
  private final JdbcTemplate jdbc;

  public StudentCodiMaterials(StudentCodiService codi, InboxService inbox, StudentCodiUsage usage, JdbcTemplate jdbc) {
    this.codi = codi;
    this.inbox = inbox;
    this.usage = usage;
    this.jdbc = jdbc;
  }

  /** 자료함 제목: 원장이 목록에서 바로 알아보게 학년·학교·과목·종류·가린 이름. */
  static String title(String gradeLabel, String school, String subject, String kind, String maskedName, int n, int total) {
    var sb = new StringBuilder("[학생 자료] ");
    if (gradeLabel != null) sb.append(gradeLabel).append(' ');
    if (school != null && !school.isBlank()) sb.append(school.strip()).append(' ');
    if (subject != null && !subject.isBlank()) sb.append("· ").append(subject.strip()).append(' ');
    sb.append("· ").append(KIND_LABELS.getOrDefault(kind, "기타 자료"));
    if (total > 1) sb.append(" (").append(n).append('/').append(total).append(')');
    if (maskedName != null) sb.append(" · ").append(maskedName);
    String t = sb.toString();
    return t.length() > 180 ? t.substring(0, 180) : t;
  }

  /** 수행평가 기록 글. */
  static String record(String question, String answer, String model) {
    return "[수행평가 도움 기록]\n\n학생 질문:\n" + (question == null ? "" : question.strip())
        + "\n\n코디 답(" + model + "):\n" + (answer == null ? "" : answer.strip()) + "\n";
  }

  /** 기록 글을 워드 파일로(자료함은 .txt를 받지 않는다). 줄마다 한 문단. */
  static byte[] docx(String text) throws IOException {
    try (var doc = new org.apache.poi.xwpf.usermodel.XWPFDocument(); var out = new java.io.ByteArrayOutputStream()) {
      for (String line : text.split("\n", -1)) doc.createParagraph().createRun().setText(line);
      doc.write(out);
      return out.toByteArray();
    }
  }

  record Photo(byte[] bytes, String ext) {}

  /** 사진 정리(위치 등 메타데이터 제거·형식 확인). 읽을 수 없으면 400. */
  static Photo cleaned(byte[] raw) {
    if (raw == null || raw.length == 0) throw new IllegalArgumentException("사진을 찍어 줘.");
    if (raw.length > 12L * 1024 * 1024) throw new IllegalArgumentException("사진이 너무 커. 12MB 아래로 찍어 줘.");
    try {
      var c = f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant.CodiPhotoPayload.clean(raw);
      String mime = c.mediaType().asString();
      String ext = mime.endsWith("png") ? "png" : mime.endsWith("webp") ? "webp" : "jpg";
      return new Photo(c.bytes(), ext);
    } catch (IOException e) {
      throw new IllegalArgumentException("사진을 읽지 못했어. JPG·PNG로 다시 찍어 줘.");
    }
  }

  Academy academy(long businessId) {
    List<Academy> found = jdbc.query("""
        select a.tutor_user_id, a.academy_id from academy_easy_business_links l
        join academies a on a.academy_id=l.academy_id where l.business_id=?
        order by (a.status='PUBLISHED') desc, a.academy_id limit 1""",
        (rs, i) -> new Academy(rs.getLong(1), rs.getLong(2)), businessId);
    if (found.isEmpty()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "학원 자료함이 아직 연결되지 않았어. 원장님께 말해 줘.");
    }
    return found.get(0);
  }

  @Transactional(rollbackFor = Exception.class)
  public Map<String, Object> upload(AuthenticatedPrincipal p, String kind, String subject, String note,
      List<MultipartFile> photos) throws IOException {
    long started = System.currentTimeMillis();
    var me = codi.consentedMe(p);
    StudentCodiService.requireFeature(me, "MATERIALS");
    String inboxKind = KINDS.get(kind == null ? "" : kind);
    if (inboxKind == null) throw new IllegalArgumentException("자료 종류를 골라 줘.");
    if (photos == null || photos.isEmpty()) throw new IllegalArgumentException("사진을 찍어 줘.");
    if (photos.size() > MAX_PHOTOS) throw new IllegalArgumentException("사진은 한 번에 10장까지 보낼 수 있어.");
    String memo = note == null ? "" : note.strip();
    if (memo.length() > 500) throw new IllegalArgumentException("메모는 500자 안으로 써 줘.");
    String subj = subject == null ? "" : subject.strip();
    if (subj.length() > 20) subj = subj.substring(0, 20);
    Integer today = jdbc.queryForObject("""
        select count(*) from codi_inbox_items where client_name=? and received_at>=?""", Integer.class,
        CLIENT + me.student().getStudentId(), Timestamp.from(java.time.Instant.now().minus(java.time.Duration.ofHours(24))));
    if (today != null && today + photos.size() > DAILY_PHOTOS) {
      throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "오늘은 사진을 충분히 보냈어. 내일 다시 보내 줘.");
    }
    var a = academy(me.businessId());
    var owner = new InboxService.Owner(a.ownerUserId(), a.academyId());
    String label = StudentCodiAdmissions.gradeLabel(me.student().getSchool(), me.grade());
    String masked = CoordinatorService.maskName(me.student().getName());
    String fullNote = (memo.isEmpty() ? "" : "학생 메모: " + memo + "\n") + "재원생 코디로 받은 자료(학생 번호 " + me.student().getStudentId() + ")";
    int n = 0;
    for (MultipartFile photo : photos) {
      n++;
      var clean = cleaned(photo.getBytes());
      inbox.receive(owner, inboxKind, title(label, me.student().getSchool(), subj, kind, masked, n, photos.size()),
          fullNote, CLIENT + me.student().getStudentId(), "photo-" + n + "." + clean.ext(), new ByteArrayInputStream(clean.bytes()));
    }
    usage.record(StudentCodiUsage.Event.simple(me.businessId(), me.profile().getAnonId(), me.grade(),
        StudentCodiFeatures.MATERIAL, "OK", (int) (System.currentTimeMillis() - started)));
    return Map.of("count", photos.size(), "message", "학원에 보냈어. 원장님·선생님이 확인하고 수업 자료로 쓸 거야.");
  }

  /** 수행평가 도움 한 번의 질문·답(과 사진)을 학원 자료함에 남긴다. 실패해도 학생 답은 그대로 준다. */
  public void saveCoaching(AuthenticatedPrincipal p, String question, String answer, String model, byte[] photo) {
    try {
      var me = codi.consentedMe(p);
      var a = academy(me.businessId());
      var owner = new InboxService.Owner(a.ownerUserId(), a.academyId());
      String label = StudentCodiAdmissions.gradeLabel(me.student().getSchool(), me.grade());
      String masked = CoordinatorService.maskName(me.student().getName());
      String title = title(label, me.student().getSchool(), null, "PERFORMANCE", masked, 1, 1).replace("[학생 자료]", "[수행평가 기록]");
      String client = COACH_CLIENT + me.student().getStudentId();
      String note = "재원생 코디 수행평가 도움(학생 번호 " + me.student().getStudentId() + ")";
      byte[] file = docx(record(question, answer, model));
      inbox.receive(owner, "OTHER", title, note, client, "performance-record.docx", new ByteArrayInputStream(file));
      if (photo != null && photo.length > 0) {
        var clean = cleaned(photo);
        inbox.receive(owner, "OTHER", title.replace("[수행평가 기록]", "[수행평가 사진]"), note, client,
            "performance." + clean.ext(), new ByteArrayInputStream(clean.bytes()));
      }
    } catch (IOException | RuntimeException e) {
      // 기록 실패가 학생 답을 막지 않게 한다(실패는 서버 기록으로 남김, 학생 정보 없이).
      log.warn("student codi coaching record failed type={}", e.getClass().getSimpleName());
    }
  }

  /** 내가 보낸 자료(최근 30개). 원장이 쓰면 「사용됨」, 버리면 「정리됨」. */
  public List<Map<String, Object>> mine(AuthenticatedPrincipal p) {
    var me = codi.consentedMe(p);
    StudentCodiService.requireFeature(me, "MATERIALS");
    return jdbc.query("""
        select id, title, state, received_at from codi_inbox_items where client_name=?
        order by received_at desc limit 30""", (rs, i) -> {
      Map<String, Object> m = new LinkedHashMap<>();
      m.put("id", rs.getString(1));
      m.put("title", rs.getString(2));
      m.put("state", rs.getString(3));
      Timestamp t = rs.getTimestamp(4);
      m.put("receivedAt", t == null ? null : t.toInstant().toString());
      return m;
    }, CLIENT + me.student().getStudentId());
  }

  /** 원장이 아직 쓰지 않은 내 자료만 취소(버림 처리, 30일 뒤 원본 정리). */
  @Transactional
  public void cancel(AuthenticatedPrincipal p, String id) {
    var me = codi.consentedMe(p);
    StudentCodiService.requireFeature(me, "MATERIALS");
    int n = jdbc.update("""
        update codi_inbox_items set state='DISCARDED', discarded_at=? where id=? and client_name=? and state='PENDING'""",
        Timestamp.from(java.time.Instant.now()), id, CLIENT + me.student().getStudentId());
    if (n == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 원장님이 확인한 자료라 취소할 수 없어.");
  }
}
