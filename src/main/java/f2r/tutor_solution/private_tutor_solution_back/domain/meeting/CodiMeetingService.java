package f2r.tutor_solution.private_tutor_solution_back.domain.meeting;

import f2r.tutor_solution.private_tutor_solution_back.config.DemoFeatureDisabledException;
import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordStudentIdentity;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordinatorService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.LessonForm;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * 코디 화상 만남 기록·요약(DEMO_FEATURES_r1 §8).
 * ① Meet 링크 만들기 → 두 참여자 링크(초대 카드) ② 두 사람 모두 「기록·요약 동의」해야 받아쓰기 시작(한쪽이라도 거부하면 기록 안 함)
 * ③ 받아쓰기(Meet 자체 받아쓰기가 있으면 그것, 없으면 각자 코디 화면 마이크 → AWS Transcribe) ④ 끝나면 Claude 요약 →
 * 두 사람 화면에 요약 카드 + 수업이면 학생부(수업 기록)에 저장. 원문은 F2R DB에만 둔다.
 * 코디는 메시지를 직접 보내지 않는다: 상대 링크는 주최자가 카톡 등으로 직접 보낸다(F2R 사용자면 그 사람 코디 목록에도 보인다).
 */
@Slf4j
@Service
public class CodiMeetingService {
  static final String NOTICE = "이 만남은 기록·요약됩니다. 두 분 모두 동의해야 받아쓰기를 시작하고, 한 분이라도 거부하면 기록하지 않습니다."
      + " 원문은 F2R에만 저장되고, 요약만 두 분의 코디에 보입니다.";
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static final SecureRandom RANDOM = new SecureRandom();

  public record CreateCommand(String purpose, String title, String startsAt, Long businessId, Long studentId,
      String guestLabel, String guestLoginId, String meetUri) {}

  private final boolean enabled;
  private final CodiMeetingRepository meetings;
  private final CodiMeetingSegmentRepository segments;
  private final GoogleMeetClient google;
  private final MeetingSummarizer summarizer;
  private final EasyTutorAccessService access;
  private final CoordStudentIdentity identities;
  private final EasyStudentRepository students;
  private final EasyLessonRecordService records;
  private final UserRepository users;
  private final Clock clock;

  @Autowired
  public CodiMeetingService(@Value("${codi.meeting.enabled:false}") boolean enabled, CodiMeetingRepository meetings,
      CodiMeetingSegmentRepository segments, GoogleMeetClient google, MeetingSummarizer summarizer,
      EasyTutorAccessService access, CoordStudentIdentity identities, EasyStudentRepository students,
      EasyLessonRecordService records, UserRepository users) {
    this(enabled, meetings, segments, google, summarizer, access, identities, students, records, users,
        Clock.system(KstTime.ZONE));
  }

  CodiMeetingService(boolean enabled, CodiMeetingRepository meetings, CodiMeetingSegmentRepository segments,
      GoogleMeetClient google, MeetingSummarizer summarizer, EasyTutorAccessService access,
      CoordStudentIdentity identities, EasyStudentRepository students, EasyLessonRecordService records,
      UserRepository users, Clock clock) {
    this.enabled = enabled;
    this.meetings = meetings;
    this.segments = segments;
    this.google = google;
    this.summarizer = summarizer;
    this.access = access;
    this.identities = identities;
    this.students = students;
    this.records = records;
    this.users = users;
    this.clock = clock;
  }

  public boolean enabled() {
    return enabled;
  }

  void requireEnabled() {
    if (!enabled) throw new DemoFeatureDisabledException("화상 만남 기록·요약 기능이 아직 켜져 있지 않습니다.");
  }

  /* ---------------- 만들기 ---------------- */

  public Map<String, Object> create(AuthenticatedPrincipal p, CreateCommand c, String baseUrl) {
    requireEnabled();
    var purpose = purpose(c.purpose());
    String title = clip(required(c.title(), "만남 제목"), 120);
    Instant startsAt = startsAt(c.startsAt());
    Long bid = null, studentId = null;
    String guestLabel = clip(c.guestLabel(), 40);
    if (c.studentId() != null) {
      bid = business(p, c.businessId());
      if ("TUTOR".equals(p.role())) identities.requireLinkedStudent(bid, c.studentId());
      var student = students.findById(c.studentId())
          .orElseThrow(() -> new IllegalArgumentException("학생을 찾을 수 없습니다."));
      studentId = c.studentId();
      if (guestLabel == null) guestLabel = CoordinatorService.maskName(student.getName()) + " 학생";
    }
    Long guestUserId = null;
    if (c.guestLoginId() != null && !c.guestLoginId().isBlank())
      guestUserId = users.findByLoginId(c.guestLoginId().strip())
          .orElseThrow(() -> new IllegalArgumentException("상대 F2R 아이디를 찾을 수 없습니다.")).getUserId();
    if (guestLabel == null) guestLabel = purpose == CodiMeeting.Purpose.LESSON ? "학생" : "멘티";
    String hostLabel = purpose == CodiMeeting.Purpose.LESSON ? "선생님" : "멘토";

    String meetUri, space = null;
    if (c.meetUri() != null && !c.meetUri().isBlank()) {
      meetUri = c.meetUri().strip();
      if (!meetUri.matches("https://meet\\.google\\.com/[a-z0-9-]{3,60}"))
        throw new IllegalArgumentException("Google Meet 링크(https://meet.google.com/...)를 주세요.");
    } else {
      if (!google.configured()) throw new IllegalArgumentException(
          "서버에 Google Meet 연결이 아직 없습니다. Meet 링크를 직접 만들어 meetUri로 주시면 그 링크로 진행합니다.");
      try {
        var created = google.createSpace();
        meetUri = created.meetingUri();
        space = created.name();
      } catch (Exception e) {
        log.warn("Google Meet space create failed: {}", e.getMessage());
        throw new IllegalStateException("Google Meet 링크를 만들지 못했습니다. 잠시 뒤 다시 하거나 Meet 링크를 직접 주세요.");
      }
    }
    var m = meetings.save(new CodiMeeting(p.userId(), bid, studentId, guestUserId, purpose, title, hostLabel,
        guestLabel, startsAt, meetUri, space, token(), token(), Instant.now(clock)));
    return view(m, CodiMeeting.Role.HOST, baseUrl, true);
  }

  /* ---------------- 보기·동의 ---------------- */

  public record Access(CodiMeeting meeting, CodiMeeting.Role role) {}

  public Access byToken(String meetingId, String token) {
    requireEnabled();
    var m = meetings.findById(meetingId == null ? "" : meetingId)
        .orElseThrow(() -> new IllegalArgumentException("만남을 찾을 수 없습니다."));
    var role = m.roleOf(token);
    if (role == null) throw new IllegalArgumentException("만남을 찾을 수 없습니다.");
    return new Access(m, role);
  }

  public Map<String, Object> view(String meetingId, String token, String baseUrl) {
    var a = byToken(meetingId, token);
    return view(a.meeting(), a.role(), baseUrl, false);
  }

  public Map<String, Object> consent(String meetingId, String token, boolean agree, String baseUrl) {
    var a = byToken(meetingId, token);
    try {
      a.meeting().consent(a.role(), agree);
    } catch (IllegalStateException e) {
      throw new IllegalArgumentException(e.getMessage());
    }
    meetings.save(a.meeting());
    return view(a.meeting(), a.role(), baseUrl, false);
  }

  /** 로그인한 사용자의 만남 카드(주최·초대 모두). 코디 화면이 그린다. */
  public List<Map<String, Object>> mine(Long userId, String baseUrl) {
    requireEnabled();
    return meetings.findTop50ByHostUserIdOrGuestUserIdOrderByStartsAtDesc(userId, userId).stream()
        .map(m -> view(m, userId.equals(m.getHostUserId()) ? CodiMeeting.Role.HOST : CodiMeeting.Role.GUEST, baseUrl, false))
        .toList();
  }

  /** MCP(주최자)용: 내 만남 하나. */
  public Map<String, Object> hostStatus(AuthenticatedPrincipal p, String meetingId, String baseUrl) {
    var m = hosted(p, meetingId);
    return view(m, CodiMeeting.Role.HOST, baseUrl, true);
  }

  public Map<String, Object> hostFinish(AuthenticatedPrincipal p, String meetingId, String baseUrl) {
    var m = hosted(p, meetingId);
    return finish(m, CodiMeeting.Role.HOST, baseUrl);
  }

  private CodiMeeting hosted(AuthenticatedPrincipal p, String meetingId) {
    requireEnabled();
    var m = meetings.findById(meetingId == null ? "" : meetingId)
        .orElseThrow(() -> new IllegalArgumentException("만남을 찾을 수 없습니다."));
    if (!p.userId().equals(m.getHostUserId())) throw new IllegalArgumentException("만남을 찾을 수 없습니다.");
    return m;
  }

  /* ---------------- 받아쓰기 ---------------- */

  /** 실시간 받아쓰기 한 줄 저장. 두 사람 모두 동의한 만남에서만. */
  public void append(String meetingId, CodiMeeting.Role role, String text) {
    var m = meetings.findById(meetingId).orElse(null);
    if (m == null || !m.recordingAllowed() || text == null || text.isBlank()) return;
    segments.save(new CodiMeetingSegment(meetingId, role.name(), clip(text, 4000), Instant.now(clock)));
  }

  /* ---------------- 끝내기·요약 ---------------- */

  public Map<String, Object> finish(String meetingId, String token, String baseUrl) {
    var a = byToken(meetingId, token);
    return finish(a.meeting(), a.role(), baseUrl);
  }

  Map<String, Object> finish(CodiMeeting m, CodiMeeting.Role role, String baseUrl) {
    if (m.getStatus() == CodiMeeting.Status.SUMMARIZED) return view(m, role, baseUrl, false);
    boolean recorded = m.recordingAllowed() || m.getStatus() == CodiMeeting.Status.ENDED
        && "AGREED".equals(m.getHostConsent()) && "AGREED".equals(m.getGuestConsent());
    m.end(Instant.now(clock));
    meetings.save(m);
    if (!recorded) return withNote(view(m, role, baseUrl, false), "두 분 모두 동의하지 않아 기록·요약하지 않았습니다.");

    String source = "TRANSCRIBE";
    String transcript = meetTranscript(m);
    if (!transcript.isEmpty()) source = "MEET";
    else transcript = transcribeTranscript(m);
    if (transcript.isEmpty())
      return withNote(view(m, role, baseUrl, false), "받아쓴 내용이 없어 요약하지 않았습니다.");

    var summary = summarizer.summarize(m.getTitle(), m.getHostLabel(), m.getGuestLabel(), transcript);
    Long lessonId = saveLesson(m, summary);
    m.summarized(source, JSON.writeValueAsString(summary), lessonId);
    meetings.save(m);
    return view(m, role, baseUrl, false);
  }

  private String meetTranscript(CodiMeeting m) {
    if (m.getMeetSpace() == null || !google.configured()) return "";
    try {
      return google.transcript(m.getMeetSpace()).stream()
          .map(e -> (e.speaker().isBlank() ? "참여자" : "참여자(" + e.speaker() + ")") + ": " + e.text())
          .collect(Collectors.joining("\n"));
    } catch (Exception e) {
      log.info("Meet transcript unavailable for {}: {}", m.getId(), e.getMessage());
      return "";
    }
  }

  String transcribeTranscript(CodiMeeting m) {
    return segments.findByMeetingIdOrderBySpokenAtAscIdAsc(m.getId()).stream()
        .map(s -> s.getSpeaker() + "(" + m.labelOf(CodiMeeting.Role.valueOf(s.getSpeaker())) + "): " + s.getText())
        .collect(Collectors.joining("\n"));
  }

  /** 수업이면 학생부 수업 기록으로 남긴다(멘토링은 이 만남 기록 자체가 멘토링 기록). */
  Long saveLesson(CodiMeeting m, MeetingSummarizer.Summary s) {
    if (m.getPurpose() != CodiMeeting.Purpose.LESSON || m.getStudentId() == null || m.getBusinessId() == null) return null;
    String todos = s.todos().stream().map(t -> t.get("task") + (t.get("due").isEmpty() ? "" : " (" + t.get("due") + ")"))
        .collect(Collectors.joining(" / "));
    String note = "[화상 수업 요약] " + s.oneLine()
        + (s.decisions().isEmpty() ? "" : "\n정한 것: " + String.join(" / ", s.decisions()))
        + (s.nextMeeting().isEmpty() ? "" : "\n다음 만남: " + s.nextMeeting());
    var lesson = records.createLesson(m.getBusinessId(), m.getStudentId(), new LessonForm(null,
        LocalDateTime.ofInstant(m.getStartsAt(), KstTime.ZONE).toLocalDate().toString(),
        clip(String.join(" / ", s.keyPoints()), 300), null, null, clip(todos, 500), clip(note, 1000)), "MEETING");
    return lesson.lessonRecordId();
  }

  /* ---------------- 화면 데이터 ---------------- */

  Map<String, Object> view(CodiMeeting m, CodiMeeting.Role role, String baseUrl, boolean withGuestLink) {
    Map<String, Object> v = new LinkedHashMap<>();
    v.put("meetingId", m.getId());
    v.put("card", "meeting");
    v.put("title", m.getTitle());
    v.put("purpose", m.getPurpose().name());
    v.put("startsAt", OffsetDateTime.ofInstant(m.getStartsAt(), KstTime.ZONE).toString());
    v.put("meetUri", m.getMeetUri());
    v.put("status", m.getStatus().name());
    v.put("myRole", role.name());
    v.put("hostLabel", m.getHostLabel());
    v.put("guestLabel", m.getGuestLabel());
    v.put("hostConsent", m.getHostConsent());
    v.put("guestConsent", m.getGuestConsent());
    v.put("notice", NOTICE);
    v.put("myUrl", baseUrl + "/codi/meetings/" + m.getId() + "?t=" + (role == CodiMeeting.Role.HOST ? m.getHostToken() : m.getGuestToken()));
    if (withGuestLink && role == CodiMeeting.Role.HOST) {
      v.put("guestUrl", baseUrl + "/codi/meetings/" + m.getId() + "?t=" + m.getGuestToken());
      v.put("shareNote", "코디는 메시지를 직접 보내지 않습니다. guestUrl을 상대에게 카톡 등으로 직접 보내 주세요. 개인 링크이니 단체방에 올리지 마세요.");
    }
    if (m.getSummaryJson() != null) {
      v.put("summary", JSON.readValue(m.getSummaryJson(), Map.class));
      v.put("transcriptSource", m.getTranscriptSource());
      if (m.getLessonRecordId() != null) v.put("lessonRecordId", m.getLessonRecordId());
    }
    return v;
  }

  private static Map<String, Object> withNote(Map<String, Object> v, String note) {
    v.put("note", note);
    return v;
  }

  /* ---------------- 작은 도구 ---------------- */

  private Long business(AuthenticatedPrincipal p, Long businessId) {
    if (businessId != null) {
      access.requireAllowedBusiness(p, businessId);
      return businessId;
    }
    var list = access.allowedBusinesses(p);
    if (list.size() != 1) throw new IllegalArgumentException("businessId로 사업체를 선택해 주세요.");
    return list.get(0).businessId();
  }

  static CodiMeeting.Purpose purpose(String v) {
    if (v == null || v.isBlank()) return CodiMeeting.Purpose.LESSON;
    try {
      return CodiMeeting.Purpose.valueOf(v.strip().toUpperCase());
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("purpose는 LESSON(수업)·MENTORING(멘토링) 중 하나입니다.");
    }
  }

  /** ISO 시각. 시간대가 없으면 한국 시간으로 본다. */
  static Instant startsAt(String v) {
    if (v == null || v.isBlank()) throw new IllegalArgumentException("만남 시각(startsAt)이 필요합니다.");
    try {
      return OffsetDateTime.parse(v.strip()).toInstant();
    } catch (DateTimeParseException e) {
      try {
        return LocalDateTime.parse(v.strip()).atZone(KstTime.ZONE).toInstant();
      } catch (DateTimeParseException e2) {
        throw new IllegalArgumentException("만남 시각은 2026-12-08T16:00 같은 형식으로 주세요.");
      }
    }
  }

  static String token() {
    byte[] b = new byte[24];
    RANDOM.nextBytes(b);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
  }

  private static String required(String v, String label) {
    if (v == null || v.isBlank()) throw new IllegalArgumentException(label + "이(가) 필요합니다.");
    return v;
  }

  static String clip(String v, int max) {
    if (v == null) return null;
    String s = v.strip();
    if (s.isEmpty()) return null;
    return s.length() <= max ? s : s.substring(0, max);
  }
}
