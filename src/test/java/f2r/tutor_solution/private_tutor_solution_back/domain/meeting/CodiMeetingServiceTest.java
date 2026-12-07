package f2r.tutor_solution.private_tutor_solution_back.domain.meeting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.DemoFeatureDisabledException;
import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.CoordStudentIdentity;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.LessonForm;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyLessonRecordService.LessonView;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

@DisplayName("CodiMeetingService — 만남 잡기·동의·받아쓰기·요약·학생부 저장")
class CodiMeetingServiceTest {
  static final String BASE = "https://feel2real.co.kr";
  static final AuthenticatedPrincipal TUTOR = new AuthenticatedPrincipal(7L, "tutor", "TUTOR", "s");

  CodiMeetingRepository meetings;
  CodiMeetingSegmentRepository segments;
  GoogleMeetClient google;
  EasyTutorAccessService access;
  CoordStudentIdentity identities;
  EasyStudentRepository students;
  EasyLessonRecordService records;
  UserRepository users;
  AtomicInteger summaries;
  CodiMeetingService service;
  List<CodiMeetingSegment> saved;

  @BeforeEach
  void setUp() {
    meetings = mock(CodiMeetingRepository.class);
    segments = mock(CodiMeetingSegmentRepository.class);
    google = mock(GoogleMeetClient.class);
    access = mock(EasyTutorAccessService.class);
    identities = mock(CoordStudentIdentity.class);
    students = mock(EasyStudentRepository.class);
    records = mock(EasyLessonRecordService.class);
    users = mock(UserRepository.class);
    summaries = new AtomicInteger();
    saved = new ArrayList<>();
    when(meetings.save(any())).thenAnswer(i -> i.getArgument(0));
    when(segments.save(any())).thenAnswer(i -> {
      saved.add(i.getArgument(0));
      return i.getArgument(0);
    });
    when(access.allowedBusinesses(TUTOR)).thenReturn(List.of(new EasyBusinessResponse(3L, "c", "가명학원")));
    EasyStudent s = EasyStudent.builder().name("김민수").status(EasyStudentStatus.ENROLLED).build();
    ReflectionTestUtils.setField(s, "studentId", 11L);
    when(students.findById(11L)).thenReturn(Optional.of(s));
    var summarizer = new MeetingSummarizer(p -> {
      summaries.incrementAndGet();
      return Map.of("oneLine", "관계대명사 복습", "keyPoints", List.of("who/which 구분"), "decisions", List.of("다음 주 단어 시험"),
          "todos", List.of(Map.of("who", "GUEST", "task", "워크북 3쪽", "due", "목요일")), "nextMeeting", "12월 15일 4시");
    }, "m");
    Clock clock = Clock.fixed(LocalDateTime.of(2026, 12, 7, 18, 0).atZone(KstTime.ZONE).toInstant(), KstTime.ZONE);
    service = new CodiMeetingService(true, meetings, segments, google, summarizer, access, identities, students,
        records, users, clock);
  }

  CodiMeeting created(Map<String, Object> view) {
    var captor = ArgumentCaptor.forClass(CodiMeeting.class);
    verify(meetings).save(captor.capture());
    var m = captor.getValue();
    when(meetings.findById(m.getId())).thenReturn(Optional.of(m));
    return m;
  }

  Map<String, Object> createLesson() {
    return service.create(TUTOR, new CodiMeetingService.CreateCommand("LESSON", "영어 화상 수업", "2026-12-08T16:00",
        null, 11L, null, null, "https://meet.google.com/abc-defg-hij"), BASE);
  }

  @Test
  @DisplayName("Meet 링크를 받아 만남을 만들고 두 사람 개인 링크와 동의 안내를 돌려준다")
  void createWithLink() {
    // given / when
    var view = createLesson();
    // then
    var m = created(view);
    assertThat(view.get("meetUri")).isEqualTo("https://meet.google.com/abc-defg-hij");
    assertThat((String) view.get("myUrl")).isEqualTo(BASE + "/codi/meetings/" + m.getId() + "?t=" + m.getHostToken());
    assertThat((String) view.get("guestUrl")).endsWith("?t=" + m.getGuestToken());
    assertThat(view.get("guestLabel")).isEqualTo("김○수 학생");
    assertThat(view.get("notice")).isEqualTo(CodiMeetingService.NOTICE);
    assertThat(m.getStartsAt()).isEqualTo(Instant.parse("2026-12-08T07:00:00Z"));
    verify(identities).requireLinkedStudent(3L, 11L);
  }

  @Test
  @DisplayName("링크가 없으면 Google Meet API로 만든다")
  void createWithGoogle() throws Exception {
    // given
    when(google.configured()).thenReturn(true);
    when(google.createSpace()).thenReturn(new GoogleMeetClient.Space("spaces/abc", "https://meet.google.com/xyz-abcd-efg"));
    // when
    var view = service.create(TUTOR, new CodiMeetingService.CreateCommand("MENTORING", "창업 멘토링", "2026-12-08T16:00+09:00",
        null, null, "멘티", null, null), BASE);
    // then
    assertThat(view.get("meetUri")).isEqualTo("https://meet.google.com/xyz-abcd-efg");
    assertThat(created(view).getMeetSpace()).isEqualTo("spaces/abc");
    assertThat(view.get("hostLabel")).isEqualTo("멘토");
  }

  @Test
  @DisplayName("Google 연결도 링크도 없으면 무엇이 필요한지 안내한다")
  void createWithoutGoogle() {
    // given
    when(google.configured()).thenReturn(false);
    var command = new CodiMeetingService.CreateCommand("MENTORING", "멘토링", "2026-12-08T16:00", null, null, null, null, null);
    // when / then
    assertThatThrownBy(() -> service.create(TUTOR, command, BASE))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("meetUri");
  }

  @Test
  @DisplayName("Meet 링크가 아닌 주소는 받지 않는다")
  void rejectsOtherLinks() {
    // given
    var command = new CodiMeetingService.CreateCommand("MENTORING", "멘토링", "2026-12-08T16:00", null, null, null, null,
        "https://evil.example.com/x");
    // when / then
    assertThatThrownBy(() -> service.create(TUTOR, command, BASE)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("기능 스위치가 꺼져 있으면 503(데모 안내)")
  void disabled() {
    // given
    var off = new CodiMeetingService(false, meetings, segments, google, null, access, identities, students, records,
        users, Clock.systemUTC());
    // when / then
    assertThatThrownBy(() -> off.view("x", "t", BASE)).isInstanceOf(DemoFeatureDisabledException.class);
  }

  @Test
  @DisplayName("동의 전에는 받아쓰기를 저장하지 않는다")
  void appendNeedsConsent() {
    // given
    var m = created(createLesson());
    // when
    service.append(m.getId(), CodiMeeting.Role.HOST, "안녕하세요");
    // then
    assertThat(saved).isEmpty();
  }

  @Test
  @DisplayName("둘 다 동의 → 받아쓰기 → 끝내기: 요약을 만들고 학생부 수업 기록에 저장한다")
  void fullFlow() {
    // given
    var m = created(createLesson());
    service.consent(m.getId(), m.getHostToken(), true, BASE);
    service.consent(m.getId(), m.getGuestToken(), true, BASE);
    service.append(m.getId(), CodiMeeting.Role.HOST, "오늘은 관계대명사");
    service.append(m.getId(), CodiMeeting.Role.GUEST, "who랑 which가 헷갈려요");
    when(segments.findByMeetingIdOrderBySpokenAtAscIdAsc(m.getId())).thenReturn(saved);
    when(records.createLesson(eq(3L), eq(11L), any(), eq("MEETING"))).thenReturn(
        new LessonView(55L, 11L, null, null, "2026-12-08", null, null, null, null, null, null, "MEETING"));
    // when
    var view = service.finish(m.getId(), m.getGuestToken(), BASE);
    // then
    assertThat(view.get("status")).isEqualTo("SUMMARIZED");
    assertThat(view.get("lessonRecordId")).isEqualTo(55L);
    assertThat(view.get("transcriptSource")).isEqualTo("TRANSCRIBE");
    assertThat(view).doesNotContainKey("guestUrl");
    @SuppressWarnings("unchecked")
    var summary = (Map<String, Object>) view.get("summary");
    assertThat(summary.get("oneLine")).isEqualTo("관계대명사 복습");
    var form = ArgumentCaptor.forClass(LessonForm.class);
    verify(records).createLesson(eq(3L), eq(11L), form.capture(), eq("MEETING"));
    assertThat(form.getValue().lessonDate()).isEqualTo("2026-12-08");
    assertThat(form.getValue().nextHomework()).isEqualTo("워크북 3쪽 (목요일)");
    assertThat(form.getValue().teacherNote()).contains("다음 만남: 12월 15일 4시");
    // when: 한 번 더 끝내도 다시 요약하지 않는다
    service.finish(m.getId(), m.getHostToken(), BASE);
    // then
    assertThat(summaries.get()).isEqualTo(1);
  }

  @Test
  @DisplayName("한쪽이 거부한 만남은 끝내도 요약·저장하지 않는다")
  void declinedFinish() {
    // given
    var m = created(createLesson());
    service.consent(m.getId(), m.getGuestToken(), false, BASE);
    // when
    var view = service.finish(m.getId(), m.getHostToken(), BASE);
    // then
    assertThat(view.get("status")).isEqualTo("DECLINED");
    assertThat((String) view.get("note")).contains("기록·요약하지 않았습니다");
    assertThat(summaries.get()).isZero();
    verify(records, never()).createLesson(any(), any(), any(), any());
  }

  @Test
  @DisplayName("Meet 자체 받아쓰기가 있으면 그것을 먼저 쓴다")
  void meetTranscriptFirst() throws Exception {
    // given
    when(google.configured()).thenReturn(true);
    when(google.createSpace()).thenReturn(new GoogleMeetClient.Space("spaces/abc", "https://meet.google.com/xyz-abcd-efg"));
    var m = created(service.create(TUTOR, new CodiMeetingService.CreateCommand("MENTORING", "멘토링", "2026-12-08T16:00",
        null, null, null, null, null), BASE));
    service.consent(m.getId(), m.getHostToken(), true, BASE);
    service.consent(m.getId(), m.getGuestToken(), true, BASE);
    when(google.transcript("spaces/abc")).thenReturn(List.of(new GoogleMeetClient.Entry("", "사업계획서 3장")));
    // when
    var view = service.finish(m.getId(), m.getHostToken(), BASE);
    // then
    assertThat(view.get("transcriptSource")).isEqualTo("MEET");
    assertThat(view).doesNotContainKey("lessonRecordId");
  }

  @Test
  @DisplayName("다른 사람의 토큰·다른 주최자는 만남을 찾을 수 없다")
  void wrongToken() {
    // given
    var m = created(createLesson());
    var other = new AuthenticatedPrincipal(99L, "x", "TUTOR", "s");
    // when / then
    assertThatThrownBy(() -> service.view(m.getId(), "nope", BASE)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.hostStatus(other, m.getId(), BASE)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("시각은 시간대가 없으면 한국 시간, 틀린 형식은 안내")
  void startsAt() {
    // given / when / then
    assertThat(CodiMeetingService.startsAt("2026-12-08T16:00")).isEqualTo(Instant.parse("2026-12-08T07:00:00Z"));
    assertThat(CodiMeetingService.startsAt("2026-12-08T16:00Z")).isEqualTo(Instant.parse("2026-12-08T16:00:00Z"));
    assertThatThrownBy(() -> CodiMeetingService.startsAt("내일 4시")).isInstanceOf(IllegalArgumentException.class);
  }
}
