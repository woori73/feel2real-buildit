package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyBusiness;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyClass;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyGradingPhoto;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyGradingRecord;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyLessonRecord;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyLessonRecord.HomeworkCheck;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyWeaknessNote;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyBusinessRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyClassRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyGradingPhotoRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyGradingRecordRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyLessonRecordRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyWeaknessNoteRepository;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.image.ImageSanitizer;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.FileStorage;
import f2r.tutor_solution.private_tutor_solution_back.infrastructure.storage.TransactionalFileDeletion;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * 학생부: 학생별 수업 기록(수업 범위·숙제 확인·낸 숙제·메모)과 채점 기록(이미 채점된 답지 사진 + 맞은 수·틀린 문항·피드백).
 * 관리자 전용(/api/admin/**, MCP coord:draft + ADMIN). 사용자 결정(2026-11-19): 수정·삭제 가능, 답지 사진도 저장.
 *
 * <p>채점은 F2R 서버가 하지 않는다. 채점 전에 문제지·정답지·학생 답안 사진을 올려 두면(PENDING) 휴대폰 Claude(사용자 앱)가
 * MCP로 사진을 읽어 채점하고 결과(틀린 문항·피드백)를 저장한다(GRADED). 사진은 JPEG로 다시 저장해 위치 등 메타데이터를 없앤다.
 * 오답 기록은 채점 기록의 틀린 문항(분야·유형별)을 모아 보여 주고, 약점 정리는 Claude(또는 원장)가 쓴 요약을 쌓아 둔다.
 */
@Service
@Transactional
public class EasyLessonRecordService {

  public static final int MAX_PHOTOS = 10;
  public static final java.util.List<String> PHOTO_KINDS = java.util.List.of("QUESTION", "ANSWER_KEY", "STUDENT", "GRADED");
  public static final java.util.Map<String, String> PHOTO_KIND_LABEL = java.util.Map.of(
      "QUESTION", "문제지", "ANSWER_KEY", "정답지", "STUDENT", "학생 답안", "GRADED", "채점된 답지");
  static final java.util.Set<String> LEVELS = java.util.Set.of("HIGH", "MEDIUM", "LOW");
  public static final long MAX_PHOTO_BYTES = 10L * 1024 * 1024;
  static final int MAX_WRONG_ITEMS = 200;
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
  private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

  private final EasyLessonRecordRepository lessons;
  private final EasyGradingRecordRepository gradings;
  private final EasyGradingPhotoRepository photos;
  private final EasyStudentRepository students;
  private final EasyBusinessRepository businesses;
  private final EasyClassRepository classes;
  private final EasyAttendanceService attendance;
  private final FileStorage storage;
  private final EasyWeaknessNoteRepository weaknesses;
  private final ImageSanitizer sanitizer;
  private AppTimeouts appTimeouts;

  public EasyLessonRecordService(EasyLessonRecordRepository lessons, EasyGradingRecordRepository gradings,
      EasyGradingPhotoRepository photos, EasyStudentRepository students, EasyBusinessRepository businesses,
      EasyClassRepository classes, EasyAttendanceService attendance, FileStorage storage,
      EasyWeaknessNoteRepository weaknesses, ImageSanitizer sanitizer) {
    this.lessons = lessons;
    this.gradings = gradings;
    this.photos = photos;
    this.students = students;
    this.businesses = businesses;
    this.classes = classes;
    this.attendance = attendance;
    this.storage = storage;
    this.weaknesses = weaknesses;
    this.sanitizer = sanitizer;
  }

  /** 재원생 앱 응시(source=APP) 중 시간 제한을 넘겨 제출된 것을 알려 준다(studentapp이 구현). 없으면 시간 초과를 가리지 않는다. */
  public interface AppTimeouts {
    Set<Long> timedOut(List<Long> gradingIds);
  }

  @Autowired(required = false)
  void setAppTimeouts(AppTimeouts appTimeouts) {
    this.appTimeouts = appTimeouts;
  }

  /** 재원생 앱이 남긴 채점 기록의 source(StudentExamAppService.SOURCE와 같은 값). */
  static final String APP_SOURCE = "APP";
  /** 학생부에서만 보이는 파생 상태(DB에는 GRADED로 남아 있음): 미응시·시간 초과는 채점 완료로 세지 않는다. */
  public static final String NOT_TAKEN = "NOT_TAKEN";
  public static final String TIMEOUT = "TIMEOUT";

  /* ---------------- 요청·응답 ---------------- */

  public record LessonForm(Long classId, String lessonDate, String lessonRange, String homeworkCheck,
      String homeworkDoneNote, String nextHomework, String teacherNote) {}

  public record WrongItem(String no, String topic, String reason) {}

  /** status: PENDING(사진만 올리고 채점 전)·GRADED(기본). */
  public record GradingForm(Long lessonRecordId, String gradedOn, String subjectArea, String material,
      Integer totalCount, Integer correctCount, List<WrongItem> wrongItems, String feedback, String status) {}

  /** Claude가 사진을 보고 낸 채점 결과. */
  public record ResultForm(Integer totalCount, Integer correctCount, List<WrongItem> wrongItems, String feedback,
      String subjectArea) {}

  public record WeaknessTopic(String topic, String level, String evidence) {}

  public record WeaknessView(Long noteId, String summary, List<WeaknessTopic> topics, String source, String createdAt) {}

  public record AiPhoto(Long photoId, String kind, byte[] bytes) {}

  public record LessonView(Long lessonRecordId, Long studentId, Long classId, String className, String lessonDate,
      String lessonRange, String homeworkCheck, String homeworkCheckLabel, String homeworkDoneNote,
      String nextHomework, String teacherNote, String source) {}

  public record PhotoView(Long photoId, String kind, String kindLabel, String contentType, long sizeBytes) {}

  public record GradingView(Long gradingId, Long studentId, Long lessonRecordId, String gradedOn, String subjectArea,
      String material, Integer totalCount, Integer correctCount, List<WrongItem> wrongItems, String feedback,
      String status, String source, List<PhotoView> photos) {}

  public record TopicCount(String topic, int count, String lastDate) {}

  public record PhotoFile(byte[] bytes, String contentType) {}

  /* ---------------- 수업 기록 ---------------- */

  public LessonView createLesson(Long businessId, Long studentId, LessonForm f, String source) {
    EasyBusiness b = requireBusiness(businessId);
    EasyStudent s = requireStudent(studentId);
    EasyLessonRecord r = lessons.save(EasyLessonRecord.builder().business(b).student(s)
        .easyClass(classOf(businessId, f.classId())).lessonDate(date(f.lessonDate()))
        .lessonRange(clip(f.lessonRange(), 300)).homeworkCheck(check(f.homeworkCheck()))
        .homeworkDoneNote(clip(f.homeworkDoneNote(), 500)).nextHomework(clip(f.nextHomework(), 500))
        .teacherNote(clip(f.teacherNote(), 1000)).source(source).build());
    requireSomething(r);
    return view(r);
  }

  public LessonView updateLesson(Long businessId, Long lessonRecordId, LessonForm f) {
    EasyLessonRecord r = ownLesson(businessId, lessonRecordId);
    r.update(classOf(businessId, f.classId()), date(f.lessonDate()), clip(f.lessonRange(), 300),
        check(f.homeworkCheck()), clip(f.homeworkDoneNote(), 500), clip(f.nextHomework(), 500),
        clip(f.teacherNote(), 1000));
    requireSomething(r);
    return view(r);
  }

  /** 수업 기록 삭제. 연결된 채점 기록은 남기고 연결만 끊는다. */
  public void deleteLesson(Long businessId, Long lessonRecordId) {
    EasyLessonRecord r = ownLesson(businessId, lessonRecordId);
    gradings.findByLessonRecord_LessonRecordId(r.getLessonRecordId()).forEach(EasyGradingRecord::detachLesson);
    lessons.delete(r);
  }

  @Transactional(readOnly = true)
  public LessonView lesson(Long businessId, Long lessonRecordId) {
    return view(ownLesson(businessId, lessonRecordId));
  }

  /* ---------------- 채점 기록 ---------------- */

  public GradingView createGrading(Long businessId, Long studentId, GradingForm f, String source) {
    EasyBusiness b = requireBusiness(businessId);
    EasyStudent s = requireStudent(studentId);
    String status = status(f.status());
    if ("GRADED".equals(status)) counts(f);
    EasyGradingRecord g = gradings.save(EasyGradingRecord.builder().business(b).student(s)
        .lessonRecord(linkedLesson(businessId, studentId, f.lessonRecordId())).gradedOn(date(f.gradedOn()))
        .subjectArea(clip(f.subjectArea(), 100)).material(clip(f.material(), 200)).totalCount(f.totalCount())
        .correctCount(f.correctCount()).wrongItems(wrongJson(f.wrongItems())).feedback(clip(f.feedback(), 2000))
        .status(status).source(source).build());
    return view(g);
  }

  public GradingView updateGrading(Long businessId, Long gradingId, GradingForm f) {
    EasyGradingRecord g = ownGrading(businessId, gradingId);
    String status = status(f.status() == null ? g.getStatus() : f.status());
    if ("GRADED".equals(status)) counts(f);
    g.update(linkedLesson(businessId, g.getStudent().getStudentId(), f.lessonRecordId()), date(f.gradedOn()),
        clip(f.subjectArea(), 100), clip(f.material(), 200), f.totalCount(), f.correctCount(),
        wrongJson(f.wrongItems()), clip(f.feedback(), 2000), status);
    return view(g);
  }

  /** Claude 채점 결과 저장: 채점 기록을 GRADED로 바꾸고 맞은 수·틀린 문항·피드백을 넣는다. 날짜·교재는 그대로. */
  public GradingView saveResult(Long businessId, Long gradingId, ResultForm r) {
    EasyGradingRecord g = ownGrading(businessId, gradingId);
    ResultForm next = normalizedResult(g, r);
    if (!"GRADED".equals(g.getStatus()) || !currentResult(g).equals(next)) {
      g.update(g.getLessonRecord(), g.getGradedOn(), next.subjectArea(), g.getMaterial(), next.totalCount(),
          next.correctCount(), wrongJson(next.wrongItems()), next.feedback(), "GRADED");
    }
    return view(g);
  }

  public static ResultForm currentResult(EasyGradingRecord g) {
    return new ResultForm(g.getTotalCount(), g.getCorrectCount(), parseWrong(g.getWrongItems()), g.getFeedback(),
        g.getSubjectArea());
  }

  public static ResultForm normalizedResult(EasyGradingRecord g, ResultForm r) {
    Integer correct = r.correctCount();
    if (correct == null && r.totalCount() != null) {
      correct = Math.max(0, r.totalCount() - (r.wrongItems() == null ? 0 : r.wrongItems().size()));
    }
    counts(new GradingForm(null, g.getGradedOn().toString(), null, null, r.totalCount(), correct,
        r.wrongItems(), r.feedback(), "GRADED"));
    return new ResultForm(r.totalCount(), correct, parseWrong(wrongJson(r.wrongItems())), clip(r.feedback(), 2000),
        r.subjectArea() == null ? g.getSubjectArea() : clip(r.subjectArea(), 100));
  }

  /** 채점 전(PENDING) 기록 목록 — Claude가 "채점할 것"을 찾을 때. */
  @Transactional(readOnly = true)
  public List<GradingView> pending(Long businessId) {
    return gradings.findByBusiness_BusinessIdAndStatusOrderByGradedOnDescGradingIdDesc(businessId, "PENDING").stream()
        .map(this::view).toList();
  }

  /** Claude에게 보낼 사진: 문제지 → 정답지 → 학생 답안 → 채점된 답지 순. */
  @Transactional(readOnly = true)
  public List<AiPhoto> photosForAi(Long businessId, Long gradingId) throws IOException {
    ownGrading(businessId, gradingId);
    List<EasyGradingPhoto> list = new ArrayList<>(photos.findByGrading_GradingIdOrderByPhotoIdAsc(gradingId));
    list.sort(Comparator.comparingInt(p -> PHOTO_KINDS.indexOf(p.getKind())));
    List<AiPhoto> out = new ArrayList<>();
    for (EasyGradingPhoto p : list) {
      out.add(new AiPhoto(p.getPhotoId(), p.getKind(), storage.readSingleLimited(p.getStorageKey(), "IMAGE", MAX_PHOTO_BYTES)));
    }
    return out;
  }

  /* ---------------- 약점 정리 ---------------- */

  /** 약점 정리 저장(쌓기). 최신 것이 현재 정리다. */
  public WeaknessView saveWeakness(Long businessId, Long studentId, String summary, List<WeaknessTopic> topics,
      String source) {
    EasyBusiness b = requireBusiness(businessId);
    EasyStudent s = requireStudent(studentId);
    String text = clip(summary, 3000);
    if (text == null) throw new IllegalArgumentException("약점 정리 내용을 적어 주세요.");
    List<WeaknessTopic> clean = new ArrayList<>();
    for (WeaknessTopic t : topics == null ? List.<WeaknessTopic>of() : topics) {
      if (t == null || clip(t.topic(), 100) == null) continue;
      String level = t.level() == null ? "MEDIUM" : t.level().strip().toUpperCase();
      if (!LEVELS.contains(level)) throw new IllegalArgumentException("약점 정도는 HIGH·MEDIUM·LOW 중 하나입니다.");
      clean.add(new WeaknessTopic(clip(t.topic(), 100), level, clip(t.evidence(), 300)));
    }
    if (clean.size() > 30) throw new IllegalArgumentException("약점 항목은 30개까지입니다.");
    EasyWeaknessNote n = weaknesses.save(new EasyWeaknessNote(b, s, text, JSON.writeValueAsString(clean), source));
    return view(n);
  }

  public void deleteWeakness(Long businessId, Long noteId) {
    EasyWeaknessNote n = weaknesses.findById(noteId == null ? -1L : noteId)
        .orElseThrow(() -> new IllegalArgumentException("약점 정리를 찾을 수 없습니다."));
    if (!n.getBusiness().getBusinessId().equals(businessId)) throw new IllegalArgumentException("다른 사업체의 기록입니다.");
    weaknesses.delete(n);
  }

  /** 채점 기록 삭제. 사진 행을 지우고, 파일은 커밋 뒤에 지운다. */
  public void deleteGrading(Long businessId, Long gradingId) {
    EasyGradingRecord g = ownGrading(businessId, gradingId);
    for (EasyGradingPhoto p : photos.findByGrading_GradingIdOrderByPhotoIdAsc(gradingId)) {
      String key = p.getStorageKey();
      photos.delete(p);
      TransactionalFileDeletion.afterCommit(() -> storage.delete(key, "IMAGE"));
    }
    gradings.delete(g);
  }

  @Transactional(readOnly = true)
  public GradingView grading(Long businessId, Long gradingId) {
    return view(ownGrading(businessId, gradingId));
  }

  /* ---------------- 답지 사진 ---------------- */

  /**
   * 채점 사진 1장. kind: QUESTION(문제지)·ANSWER_KEY(정답지)·STUDENT(학생 답안)·GRADED(채점된 답지). JPEG·PNG·WebP만 받고
   * (앞 바이트 판별) 긴 변 1600px JPEG로 다시 저장해 위치 등 메타데이터를 없앤다. 10MB 이하, 채점 1건당 10장.
   */
  public PhotoView addPhoto(Long businessId, Long gradingId, byte[] bytes, String kind, Long userId) throws IOException {
    // Serialize the 10-photo check for both desktop and Codi uploads to this record.
    EasyGradingRecord g = gradings.lockForPhoto(businessId, gradingId)
        .orElseThrow(() -> new IllegalArgumentException("채점 기록을 찾을 수 없거나 다른 사업체의 채점 기록입니다."));
    String k = kind == null || kind.isBlank() ? "STUDENT" : kind.strip().toUpperCase();
    if (!PHOTO_KINDS.contains(k)) throw new IllegalArgumentException("사진 종류는 문제지·정답지·학생 답안·채점된 답지 중 하나입니다.");
    if (bytes == null || bytes.length == 0) throw new IllegalArgumentException("사진 파일이 비어 있습니다.");
    if (bytes.length > MAX_PHOTO_BYTES) throw new IllegalArgumentException("사진은 10MB 이하만 올릴 수 있습니다.");
    if (imageExtension(bytes) == null) throw new IllegalArgumentException("JPEG·PNG·WebP 사진만 올릴 수 있습니다.");
    if (photos.findByGrading_GradingIdOrderByPhotoIdAsc(gradingId).size() >= MAX_PHOTOS) {
      throw new IllegalArgumentException("채점 1건에 사진은 " + MAX_PHOTOS + "장까지입니다.");
    }
    byte[] jpeg;
    try {
      jpeg = sanitizer.reencodeToJpeg(bytes, "grading-" + gradingId);
    } catch (IOException | RuntimeException e) {
      throw new IllegalArgumentException("사진을 읽을 수 없습니다. 다른 사진으로 다시 올려 주세요.");
    }
    String key = storage.saveImage(userId, "grading-" + gradingId, jpeg, "jpg");
    TransactionalFileDeletion.onRollback(() -> storage.delete(key, "IMAGE"));
    EasyGradingPhoto p = photos.save(new EasyGradingPhoto(g, k, key, "image/jpeg", jpeg.length));
    return photoView(p);
  }

  @Transactional(readOnly = true)
  public Long photoStudentId(Long businessId, Long photoId) {
    return ownPhoto(businessId, photoId).getGrading().getStudent().getStudentId();
  }

  @Transactional(readOnly = true)
  public PhotoFile readPhoto(Long businessId, Long photoId) throws IOException {
    EasyGradingPhoto p = ownPhoto(businessId, photoId);
    return new PhotoFile(storage.readSingleLimited(p.getStorageKey(), "IMAGE", MAX_PHOTO_BYTES), p.getContentType());
  }

  public void deletePhoto(Long businessId, Long photoId) {
    EasyGradingPhoto p = ownPhoto(businessId, photoId);
    String key = p.getStorageKey();
    photos.delete(p);
    TransactionalFileDeletion.afterCommit(() -> storage.delete(key, "IMAGE"));
  }

  /* ---------------- 학생부(한 화면) ---------------- */

  /** 학생 한 명의 학생부: 최근 출결 + 수업 기록 + 채점 기록 + 오답 기록(분야·유형별 횟수). */
  @Transactional(readOnly = true)
  public Map<String, Object> studentBook(Long businessId, Long studentId) {
    EasyBusiness business = requireBusiness(businessId);
    EasyStudent s = requireStudent(studentId);
    List<LessonView> lessonViews = lessons
        .findByBusiness_BusinessIdAndStudent_StudentIdOrderByLessonDateDescLessonRecordIdDesc(businessId, studentId)
        .stream().map(this::view).toList();
    List<GradingView> gradingViews = gradings
        .findByBusiness_BusinessIdAndStudent_StudentIdOrderByGradedOnDescGradingIdDesc(businessId, studentId)
        .stream().map(this::view).map(EasyLessonRecordService::appOutcome).toList();
    gradingViews = withTimeouts(gradingViews);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("studentId", s.getStudentId());
    out.put("name", s.getName());
    out.put("school", s.getSchool());
    out.put("grade", s.getGrade() == null ? null : s.getGrade().intValue());
    // 회원 학생 묶음(보이지 않는 사업체)에는 출결이 없다.
    out.put("attendance", business.isActive() ? attendance.studentHistory(businessId, studentId).stream().limit(30).toList() : List.of());
    out.put("lessons", lessonViews);
    out.put("gradings", gradingViews);
    out.put("wrongTopics", wrongTopics(gradingViews));
    List<WeaknessView> notes = weaknesses
        .findTop10ByBusiness_BusinessIdAndStudent_StudentIdOrderByNoteIdDesc(businessId, studentId).stream()
        .map(this::view).toList();
    out.put("weakness", notes.isEmpty() ? null : notes.get(0));
    out.put("weaknessHistory", notes.size() > 1 ? notes.subList(1, notes.size()) : List.of());
    return out;
  }

  /**
   * 재원생 앱 응시 기록(APP)을 학생부에 보일 모양으로 바꾼다. 정답이 없는 문항(녹음·서술형 — 이유가 「정답 없음」)은 틀린 문항·전체 수에서
   * 빼고, 정답 있는 문항을 하나도 풀지 않았으면(맞은 0, 틀린 문항이 모두 「내 답 없음」) 미응시로 둔다. 다른 기록은 그대로.
   */
  static GradingView appOutcome(GradingView g) {
    if (!APP_SOURCE.equals(g.source()) || !"GRADED".equals(g.status())) return g;
    List<WrongItem> keyed = g.wrongItems().stream().filter(w -> !keyless(w)).toList();
    int keyless = g.wrongItems().size() - keyed.size();
    boolean noneAnswered = !keyed.isEmpty() && (g.correctCount() == null || g.correctCount() == 0)
        && keyed.stream().allMatch(EasyLessonRecordService::unanswered);
    if (noneAnswered) return notGraded(g, NOT_TAKEN);
    if (keyless == 0) return g;
    Integer total = g.totalCount() == null ? null : Math.max(0, g.totalCount() - keyless);
    return new GradingView(g.gradingId(), g.studentId(), g.lessonRecordId(), g.gradedOn(), g.subjectArea(), g.material(),
        total, g.correctCount(), keyed, g.feedback(), g.status(), g.source(), g.photos());
  }

  /** 시간 제한을 넘겨 제출된 앱 응시는 시간 초과로 둔다(미응시보다 우선). */
  private List<GradingView> withTimeouts(List<GradingView> views) {
    if (appTimeouts == null) return views;
    List<Long> ids = views.stream().filter(g -> APP_SOURCE.equals(g.source())
        && ("GRADED".equals(g.status()) || NOT_TAKEN.equals(g.status()))).map(GradingView::gradingId).toList();
    if (ids.isEmpty()) return views;
    Set<Long> late = appTimeouts.timedOut(ids);
    if (late.isEmpty()) return views;
    return views.stream().map(g -> late.contains(g.gradingId()) ? notGraded(g, TIMEOUT) : g).toList();
  }

  /** 채점 완료로 세지 않는 기록: 점수·틀린 문항을 비워 평균·오답 집계에서 빠지게 한다(피드백 글은 남긴다). */
  static GradingView notGraded(GradingView g, String status) {
    return new GradingView(g.gradingId(), g.studentId(), g.lessonRecordId(), g.gradedOn(), g.subjectArea(), g.material(),
        null, null, List.of(), g.feedback(), status, g.source(), g.photos());
  }

  /** 앱 기록의 이유 「내 답 ① · 정답 없음」 = 정답 키가 없는 문항(채점 대상 아님). */
  public static boolean keyless(WrongItem w) {
    return w.reason() != null && w.reason().strip().endsWith("정답 없음");
  }

  public static boolean unanswered(WrongItem w) {
    return w.reason() != null && w.reason().strip().startsWith("내 답 없음");
  }

  /** 틀린 문항을 분야·유형(topic)별로 모은다. topic이 없으면 채점 분야, 그것도 없으면 "분류 없음". 많이 틀린 순. */
  public static List<TopicCount> wrongTopics(List<GradingView> list) {
    Map<String, int[]> count = new LinkedHashMap<>();
    Map<String, String> last = new LinkedHashMap<>();
    for (GradingView g : list) {
      for (WrongItem w : g.wrongItems()) {
        String t = notBlank(w.topic()) ? w.topic().strip() : notBlank(g.subjectArea()) ? g.subjectArea().strip() : "분류 없음";
        count.computeIfAbsent(t, k -> new int[1])[0]++;
        last.merge(t, g.gradedOn(), (a, b) -> a.compareTo(b) >= 0 ? a : b);
      }
    }
    return count.entrySet().stream().map(e -> new TopicCount(e.getKey(), e.getValue()[0], last.get(e.getKey())))
        .sorted(Comparator.comparingInt(TopicCount::count).reversed().thenComparing(TopicCount::topic)).toList();
  }

  /* ---------------- 내부 ---------------- */

  private LessonView view(EasyLessonRecord r) {
    EasyClass c = r.getEasyClass();
    HomeworkCheck h = r.getHomeworkCheck();
    return new LessonView(r.getLessonRecordId(), r.getStudent().getStudentId(), c == null ? null : c.getClassId(),
        c == null ? null : c.getName(), r.getLessonDate().toString(), r.getLessonRange(), h == null ? null : h.name(),
        h == null ? null : h.label(), r.getHomeworkDoneNote(), r.getNextHomework(), r.getTeacherNote(), r.getSource());
  }

  private GradingView view(EasyGradingRecord g) {
    List<PhotoView> ps = g.getGradingId() == null ? List.of() : photos.findByGrading_GradingIdOrderByPhotoIdAsc(g.getGradingId())
        .stream().map(EasyLessonRecordService::photoView).toList();
    return new GradingView(g.getGradingId(), g.getStudent().getStudentId(),
        g.getLessonRecord() == null ? null : g.getLessonRecord().getLessonRecordId(), g.getGradedOn().toString(),
        g.getSubjectArea(), g.getMaterial(), g.getTotalCount(), g.getCorrectCount(), parseWrong(g.getWrongItems()),
        g.getFeedback(), g.getStatus(), g.getSource(), ps);
  }

  private static PhotoView photoView(EasyGradingPhoto p) {
    return new PhotoView(p.getPhotoId(), p.getKind(), PHOTO_KIND_LABEL.getOrDefault(p.getKind(), p.getKind()),
        p.getContentType(), p.getSizeBytes());
  }

  private WeaknessView view(EasyWeaknessNote n) {
    List<WeaknessTopic> topics = n.getTopics() == null || n.getTopics().isBlank() ? List.of()
        : JSON.readValue(n.getTopics(), new TypeReference<List<WeaknessTopic>>() {});
    return new WeaknessView(n.getNoteId(), n.getSummary(), topics, n.getSource(),
        n.getCreatedAt() == null ? null : n.getCreatedAt().toLocalDate().toString());
  }

  private static String status(String v) {
    String s = v == null || v.isBlank() ? "GRADED" : v.strip().toUpperCase();
    if (!s.equals("PENDING") && !s.equals("GRADED")) throw new IllegalArgumentException("채점 상태는 PENDING·GRADED 중 하나입니다.");
    return s;
  }

  private void requireSomething(EasyLessonRecord r) {
    if (!notBlank(r.getLessonRange()) && r.getHomeworkCheck() == null && !notBlank(r.getHomeworkDoneNote())
        && !notBlank(r.getNextHomework()) && !notBlank(r.getTeacherNote())) {
      throw new IllegalArgumentException("수업 범위·숙제 확인·해 온 숙제·낸 숙제·메모 중 하나는 적어 주세요.");
    }
  }

  private static void counts(GradingForm f) {
    Integer t = f.totalCount(), c = f.correctCount();
    if (t != null && (t < 0 || t > 1000)) throw new IllegalArgumentException("전체 문항 수는 0~1000 사이입니다.");
    if (c != null && c < 0) throw new IllegalArgumentException("맞은 수는 0 이상입니다.");
    if (t != null && c != null && c > t) throw new IllegalArgumentException("맞은 수가 전체 문항 수보다 많습니다.");
    int wrong = f.wrongItems() == null ? 0 : f.wrongItems().size();
    if (wrong > MAX_WRONG_ITEMS) throw new IllegalArgumentException("틀린 문항은 " + MAX_WRONG_ITEMS + "개까지 적을 수 있습니다.");
    if (t == null && wrong == 0 && !notBlank(f.feedback())) {
      throw new IllegalArgumentException("전체 문항 수·틀린 문항·피드백 중 하나는 적어 주세요.");
    }
  }

  static String wrongJson(List<WrongItem> items) {
    if (items == null || items.isEmpty()) return "[]";
    List<WrongItem> clean = new ArrayList<>();
    for (WrongItem w : items) {
      if (w == null) continue;
      clean.add(new WrongItem(clip(w.no(), 20), clip(w.topic(), 100), clip(w.reason(), 300)));
    }
    return JSON.writeValueAsString(clean);
  }

  static List<WrongItem> parseWrong(String json) {
    if (json == null || json.isBlank()) return List.of();
    return JSON.readValue(json, new TypeReference<List<WrongItem>>() {});
  }

  private EasyLessonRecord linkedLesson(Long businessId, Long studentId, Long lessonRecordId) {
    if (lessonRecordId == null) return null;
    EasyLessonRecord r = ownLesson(businessId, lessonRecordId);
    if (!r.getStudent().getStudentId().equals(studentId)) throw new IllegalArgumentException("다른 학생의 수업 기록입니다.");
    return r;
  }

  private EasyLessonRecord ownLesson(Long businessId, Long id) {
    EasyLessonRecord r = lessons.findById(id == null ? -1L : id)
        .orElseThrow(() -> new IllegalArgumentException("수업 기록을 찾을 수 없습니다."));
    if (!r.getBusiness().getBusinessId().equals(businessId)) throw new IllegalArgumentException("다른 사업체의 수업 기록입니다.");
    return r;
  }

  private EasyGradingRecord ownGrading(Long businessId, Long id) {
    EasyGradingRecord g = gradings.findById(id == null ? -1L : id)
        .orElseThrow(() -> new IllegalArgumentException("채점 기록을 찾을 수 없습니다."));
    if (!g.getBusiness().getBusinessId().equals(businessId)) throw new IllegalArgumentException("다른 사업체의 채점 기록입니다.");
    return g;
  }

  private EasyGradingPhoto ownPhoto(Long businessId, Long id) {
    EasyGradingPhoto p = photos.findById(id == null ? -1L : id)
        .orElseThrow(() -> new IllegalArgumentException("사진을 찾을 수 없습니다."));
    if (!p.getGrading().getBusiness().getBusinessId().equals(businessId)) throw new IllegalArgumentException("다른 사업체의 사진입니다.");
    return p;
  }

  private EasyClass classOf(Long businessId, Long classId) {
    if (classId == null) return null;
    EasyClass c = classes.findById(classId).orElseThrow(() -> new IllegalArgumentException("반을 찾을 수 없습니다."));
    if (!c.getBusiness().getBusinessId().equals(businessId)) throw new IllegalArgumentException("다른 사업체의 반입니다.");
    return c;
  }

  private EasyBusiness requireBusiness(Long businessId) {
    return businesses.findById(businessId == null ? -1L : businessId)
        .orElseThrow(() -> new IllegalArgumentException("사업체를 찾을 수 없습니다."));
  }

  private EasyStudent requireStudent(Long studentId) {
    return students.findById(studentId == null ? -1L : studentId)
        .orElseThrow(() -> new IllegalArgumentException("학생을 찾을 수 없습니다."));
  }

  private static HomeworkCheck check(String v) {
    if (!notBlank(v)) return null;
    try {
      return HomeworkCheck.valueOf(v.strip().toUpperCase());
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("숙제 확인은 DONE(다 해 옴)·PARTIAL(일부)·NOT_DONE(안 해 옴) 중 하나입니다.");
    }
  }

  private static LocalDate date(String v) {
    if (!notBlank(v)) throw new IllegalArgumentException("날짜(YYYY-MM-DD)가 필요합니다.");
    try {
      return LocalDate.parse(v.strip());
    } catch (java.time.format.DateTimeParseException e) {
      throw new IllegalArgumentException("날짜는 YYYY-MM-DD 형식입니다.");
    }
  }

  /** 앞 바이트로 이미지 종류를 판단한다(확장자·Content-Type은 믿지 않는다). */
  static String imageExtension(byte[] b) {
    if (startsWith(b, JPEG)) return "jpg";
    if (startsWith(b, PNG)) return "png";
    if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
        && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return "webp";
    return null;
  }

  private static boolean startsWith(byte[] b, byte[] magic) {
    return b.length >= magic.length && Arrays.equals(Arrays.copyOf(b, magic.length), magic);
  }

  private static boolean notBlank(String s) {
    return s != null && !s.isBlank();
  }

  private static String clip(String s, int max) {
    if (s == null) return null;
    String t = s.strip();
    if (t.isEmpty()) return null;
    return t.length() > max ? t.substring(0, max) : t;
  }
}
