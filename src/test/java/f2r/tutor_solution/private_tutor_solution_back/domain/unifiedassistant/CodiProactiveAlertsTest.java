package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;

class CodiProactiveAlertsTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 10); // 목요일
  private static final AuthenticatedPrincipal OWNER = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  private static final String ADDRESS = "원장님"; // 사용자가 기억에 정한 호칭 예

  private static CodiProactiveAlerts.Facts facts(int approvals, int stalled, int grading, int unpaid) {
    return new CodiProactiveAlerts.Facts(true, true, approvals, stalled, 0, null, unpaid, grading,
        List.of(), List.of(), List.of());
  }

  @Test
  void givenSeveralFacts_whenComposing_thenSortsByPriorityAndSpeaksInFirstPersonWithCountsOnly() {
    // given
    var f = new CodiProactiveAlerts.Facts(true, true, 2, 1, 2, 3L, 3, 4,
        List.of(), List.of(new CodiProactiveAlerts.ClassSlot("16:00", "중2반")), List.of());

    // when
    var alerts = CodiProactiveAlerts.compose(f);

    // then
    assertThat(alerts).extracting(CodiProactiveAlerts.Alert::kind)
        .containsExactly("APPROVAL", "STALLED", "GOV_DEADLINE", "GRADING", "TUITION", "CLASS_PREP");
    assertThat(alerts.getFirst().title()).isEqualTo("제가 만든 초안 2건이 승인을 기다리고 있어요.");
    assertThat(alerts).extracting(CodiProactiveAlerts.Alert::title).contains(
        "채점 기다리는 답지가 4건 있어요. 먼저 볼까요?",
        "이번 달 수납 확인할 곳이 3건 있어요.",
        "마감이 가까운 지원 공고가 2건 있어요. 가장 빠른 건 마감 3일 전이에요.",
        "내일 오후 4시 중2반 수업이에요.");
    assertThat(alerts).allSatisfy(a -> {
      assertThat(a.title() + a.detail()).doesNotContain("미납", "연체", "사라", "늦");
      assertThat(a.actions()).isNotEmpty().hasSizeLessThanOrEqualTo(2);
    });
  }

  @Test
  void givenFilesFromOtherAis_whenComposing_thenOneCardCountsThemAndOpensTheInbox() {
    // given
    var f = new CodiProactiveAlerts.Facts(false, true, 0, 0, 0, null, 0, 0,
        List.of(), List.of(), List.of(), 2);

    // when
    var alerts = CodiProactiveAlerts.compose(f);

    // then
    assertThat(alerts).singleElement().satisfies(a -> {
      assertThat(a.kind()).isEqualTo("INBOX");
      assertThat(a.title()).isEqualTo("다른 AI가 보낸 자료 2건이 기다려요.");
      assertThat(a.actions()).containsExactly(new CodiProactiveAlerts.Action("OPEN", "열기", "/codi/inbox"));
    });
  }

  @Test
  void givenNoWaitingFiles_whenComposing_thenNoInboxCard() {
    // given / when / then
    assertThat(CodiProactiveAlerts.compose(facts(0, 0, 0, 0))).noneMatch(a -> "INBOX".equals(a.kind()));
  }

  @Test
  void givenAskAction_whenComposing_thenItIsOnlyACommandForTheInputBox() {
    // given / when
    var approval = CodiProactiveAlerts.compose(facts(1, 0, 0, 0)).getFirst();

    // then
    assertThat(approval.actions().getFirst())
        .isEqualTo(new CodiProactiveAlerts.Action("ASK", "코디에게 맡기기", "승인 기다리는 초안 보여 줘"));
    assertThat(approval.actions().get(1)).isEqualTo(new CodiProactiveAlerts.Action("OPEN", "열기", "/admin/coord/approvals"));
  }

  @Test
  void givenTutorOwner_whenComposingApproval_thenApprovalScreenCanBeOpenedToo() {
    // given
    var tutor = new CodiProactiveAlerts.Facts(false, true, 1, 0, 0, null, 0, 0, List.of(), List.of(), List.of());

    // when
    var approval = CodiProactiveAlerts.compose(tutor).getFirst();

    // then
    assertThat(approval.actions()).contains(new CodiProactiveAlerts.Action("OPEN", "열기", "/admin/coord/approvals"));
  }

  @Test
  void givenNothingToDo_whenComposing_thenNoInventedAlert() {
    // given / when / then
    assertThat(CodiProactiveAlerts.compose(facts(0, 0, 0, 0))).isEmpty();
  }

  @Test
  void givenDayAndKindHides_whenFiltering_thenTodayHideExpiresTomorrowAndKindHideStays() {
    // given
    var alerts = CodiProactiveAlerts.compose(facts(1, 1, 1, 1));
    var hides = List.of(new CodiProactiveAlerts.Hide("DAY", "APPROVAL", TODAY),
        new CodiProactiveAlerts.Hide("KIND", "GRADING", TODAY.minusDays(30)));

    // when
    var today = CodiProactiveAlerts.visible(alerts, hides, TODAY);
    var tomorrow = CodiProactiveAlerts.visible(alerts, hides, TODAY.plusDays(1));

    // then
    assertThat(today).extracting(CodiProactiveAlerts.Alert::kind).containsExactly("STALLED", "TUITION");
    assertThat(tomorrow).extracting(CodiProactiveAlerts.Alert::kind).containsExactly("APPROVAL", "STALLED", "TUITION");
  }

  @Test
  void givenManyAlerts_whenFiltering_thenKeepsOnlyTheTopFour() {
    // given
    var f = new CodiProactiveAlerts.Facts(true, true, 1, 1, 1, 1L, 1, 1, List.of(),
        List.of(new CodiProactiveAlerts.ClassSlot("10:00", "고1반")), List.of());

    // when
    var shown = CodiProactiveAlerts.visible(CodiProactiveAlerts.compose(f), List.of(), TODAY);

    // then
    assertThat(shown).hasSize(CodiProactiveAlerts.MAX)
        .extracting(CodiProactiveAlerts.Alert::kind).containsExactly("APPROVAL", "STALLED", "GOV_DEADLINE", "GRADING");
  }

  @Test
  void givenAlerts_whenGreeting_thenOnlyTheFirstCardStartsWithTheAddress() {
    // given
    var alerts = CodiProactiveAlerts.compose(facts(2, 0, 3, 0));

    // when
    var greeted = CodiProactiveAlerts.greet(alerts, ADDRESS);

    // then
    assertThat(greeted.get(0).title()).isEqualTo("원장님, 제가 만든 초안 2건이 승인을 기다리고 있어요.");
    assertThat(greeted.get(1).title()).isEqualTo("채점 기다리는 답지가 3건 있어요. 먼저 볼까요?");
  }

  @Test
  void givenTodayClassesAndAlerts_whenBriefing_thenTitleAndThreeToFiveItems() {
    // given
    var f = new CodiProactiveAlerts.Facts(false, true, 2, 0, 0, null, 0, 3,
        List.of(new CodiProactiveAlerts.ClassSlot("16:00", "중2반"), new CodiProactiveAlerts.ClassSlot("18:30", "고1반")),
        List.of(), List.of());

    // when
    var brief = CodiProactiveAlerts.brief(f, CodiProactiveAlerts.compose(f), ADDRESS);

    // then
    assertThat(brief.title()).isEqualTo("원장님, 좋은 아침이에요. 오늘 수업이 2개 있어요.");
    assertThat(brief.items()).containsExactly("첫 수업은 오후 4시 중2반이에요.",
        "제가 만든 초안 2건이 승인을 기다리고 있어요.", "채점 기다리는 답지가 3건 있어요. 먼저 볼까요?");
  }

  @Test
  void givenQuietDay_whenBriefing_thenWarmLineWithoutPressure() {
    // given
    var f = facts(0, 0, 0, 0);

    // when
    var brief = CodiProactiveAlerts.brief(f, List.of(), ADDRESS);

    // then
    assertThat(brief.title()).isEqualTo("원장님, 좋은 아침이에요. 오늘은 예정된 수업이 없어요.");
    assertThat(brief.items()).containsExactly("오늘은 제가 먼저 챙길 일이 없어요. 필요한 게 생기면 말씀해 주세요.");
  }

  @Test
  void givenAlerts_whenSummarizingForPrompt_thenListsTitlesAndKeepsApprovalRule() {
    // given
    var alerts = CodiProactiveAlerts.compose(facts(1, 0, 2, 0));

    // when
    String summary = CodiProactiveAlerts.summary(alerts);

    // then
    assertThat(summary).startsWith("\n코디가 먼저 찾은 일").contains("- 제가 만든 초안 1건이", "- 채점 기다리는 답지가 2건",
        "뭐부터 할까?", "승인한 뒤에만");
    assertThat(summary).contains("사용자가 「뭐부터 할까?」", "사용자가 승인한 뒤에만").doesNotContain("원장");
    assertThat(CodiProactiveAlerts.summary(List.of())).isEmpty();
  }

  @Test
  void givenClockTimes_whenSpeaking_thenKoreanMorningAfternoon() {
    // given / when / then
    assertThat(CodiProactiveAlerts.spoken("16:00")).isEqualTo("오후 4시");
    assertThat(CodiProactiveAlerts.spoken("09:30")).isEqualTo("오전 9시 30분");
    assertThat(CodiProactiveAlerts.spoken("12:00:00")).isEqualTo("오후 12시");
    assertThat(CodiProactiveAlerts.spoken(null)).isEmpty();
    assertThat(CodiProactiveAlerts.spoken("25:00")).isEmpty();
  }

  @Test
  void givenWordsWithAndWithoutFinalConsonant_whenChoosingCopula_thenMatchesKorean() {
    // given / when / then
    assertThat(CodiProactiveAlerts.copula("중2반")).isEqualTo("이에요");
    assertThat(CodiProactiveAlerts.copula("오후 4시 영어")).isEqualTo("예요");
  }

  @Test
  void givenReleaseSettings_whenParsing_thenKeepsOnlyWellFormedSafeLines() {
    // given
    var raw = List.of("codi-app-0-5|코디 앱 새 버전이 나왔어요.|/codi/setup", "BAD KEY|제목", "next|새 비서 앱이 나왔어요.|javascript:x", "");

    // when
    var releases = CodiProactiveAlerts.parseReleases(raw);

    // then
    assertThat(releases).containsExactly(
        new CodiProactiveAlerts.Release("codi-app-0-5", "코디 앱 새 버전이 나왔어요.", "/codi/setup"),
        new CodiProactiveAlerts.Release("next", "새 비서 앱이 나왔어요.", ""));
    assertThat(CodiProactiveAlerts.compose(new CodiProactiveAlerts.Facts(false, false, 0, 0, 0, null, 0, 0,
        List.of(), List.of(), releases)).getFirst().hideKey()).isEqualTo("RELEASE:codi-app-0-5");
  }

  @Test
  void givenClassesOnSeveralDays_whenPickingTomorrow_thenOnlyThatWeekdayInTimeOrder() {
    // given
    var list = List.of(klass("고1반", "18:00", "FRI"), klass("중2반", "16:00", "FRI"), klass("중3반", "15:00", "THU"));

    // when
    var tomorrow = CodiProactiveAlerts.slots(list, TODAY.plusDays(1));

    // then
    assertThat(tomorrow).containsExactly(new CodiProactiveAlerts.ClassSlot("16:00", "중2반"),
        new CodiProactiveAlerts.ClassSlot("18:00", "고1반"));
  }

  @Test
  void givenBadKeyOrScope_whenHiding_thenRejectedWithoutWriting() {
    // given
    var db = mock(JdbcTemplate.class);
    var access = mock(CodiAppAccess.class);
    when(access.requireWorkspace(OWNER)).thenReturn(3L);
    var service = service(access, mock(EasyTutorAccessService.class), db);

    // when / then
    assertThatThrownBy(() -> service.hide(OWNER, "x'); DROP", "TODAY")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.hide(OWNER, "GRADING", "FOREVER")).isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(db);
  }

  @Test
  void givenKindHideOfRelease_whenHiding_thenStoresTheKindNotTheSingleKey() {
    // given
    var db = mock(JdbcTemplate.class);
    var access = mock(CodiAppAccess.class);
    when(access.requireWorkspace(OWNER)).thenReturn(3L);

    // when
    service(access, mock(EasyTutorAccessService.class), db).hide(OWNER, "RELEASE:codi-app-0-5", "KIND");

    // then
    verify(db).update(anyString(), eq(7L), eq(3L), eq("KIND"), eq("RELEASE"), any(java.sql.Date.class));
  }

  @Test
  void givenPersonalWorkspace_whenReading_thenNoAcademyRecordsAreRead() {
    // given
    var access = mock(CodiAppAccess.class);
    var businesses = mock(EasyTutorAccessService.class);
    when(access.requireWorkspace(OWNER)).thenReturn(CodiAppAccess.PERSONAL);

    // when
    var alerts = service(access, businesses, mock(JdbcTemplate.class)).read(OWNER);

    // then
    assertThat(alerts).isEmpty();
    verifyNoInteractions(businesses);
    assertThat(service(access, businesses, mock(JdbcTemplate.class)).promptSummary(OWNER, CodiAppAccess.PERSONAL)).isEmpty();
  }

  @Test
  void givenFailingSource_whenReading_thenOtherAlertsStillShow() {
    // given
    var access = mock(CodiAppAccess.class);
    var businesses = mock(EasyTutorAccessService.class);
    var jobs = mock(CodiAlertReads.class);
    when(access.requireWorkspace(OWNER)).thenReturn(3L);
    when(businesses.allowedBusinesses(any())).thenThrow(new IllegalStateException("down"));
    when(jobs.pendingApprovals(7L)).thenReturn(2);
    var service = new CodiProactiveAlerts(access, businesses, mock(EasyAttendanceService.class),
        mock(EasyLessonRecordService.class), jobs, provider(null), provider(null), provider(null), provider(null),
        mock(JdbcTemplate.class), List.of(), fixed());

    // when
    var alerts = service.read(OWNER);

    // then
    assertThat(alerts).extracting(CodiProactiveAlerts.Alert::title)
        .containsExactly("제가 만든 초안 2건이 승인을 기다리고 있어요.");
  }

  @Test
  void givenStoredAddressInMemory_whenReading_thenFirstCardStartsWithThatAddress() {
    // given
    var access = mock(CodiAppAccess.class);
    var jobs = mock(CodiAlertReads.class);
    var memories = mock(CodiMemories.class);
    when(access.requireWorkspace(OWNER)).thenReturn(3L);
    when(jobs.pendingApprovals(7L)).thenReturn(1);
    when(memories.address(OWNER)).thenReturn("지은 님");
    var service = new CodiProactiveAlerts(access, mock(EasyTutorAccessService.class), mock(EasyAttendanceService.class),
        mock(EasyLessonRecordService.class), jobs, provider(null), provider(null), provider(null), provider(memories),
        mock(JdbcTemplate.class), List.of(), fixed());

    // when
    var alerts = service.read(OWNER);
    var brief = service.briefing(OWNER);

    // then
    assertThat(alerts.getFirst().title()).isEqualTo("지은 님, 제가 만든 초안 1건이 승인을 기다리고 있어요.");
    assertThat(brief.title()).isEqualTo("지은 님, 좋은 아침이에요.");
  }

  @Test
  void givenNoStoredAddress_whenReading_thenNoHonorificIsAdded() {
    // given
    var access = mock(CodiAppAccess.class);
    var jobs = mock(CodiAlertReads.class);
    var memories = mock(CodiMemories.class);
    when(access.requireWorkspace(OWNER)).thenReturn(3L);
    when(jobs.pendingApprovals(7L)).thenReturn(1);
    when(memories.address(OWNER)).thenReturn("");
    var service = new CodiProactiveAlerts(access, mock(EasyTutorAccessService.class), mock(EasyAttendanceService.class),
        mock(EasyLessonRecordService.class), jobs, provider(null), provider(null), provider(null), provider(memories),
        mock(JdbcTemplate.class), List.of(), fixed());

    // when
    var alerts = service.read(OWNER);

    // then
    assertThat(alerts.getFirst().title()).isEqualTo("제가 만든 초안 1건이 승인을 기다리고 있어요.");
    assertThat(alerts).allSatisfy(a -> assertThat(a.title()).doesNotContain("원장"));
  }

  @Test
  void givenUserWithoutAcademy_whenComposingAndBriefing_thenNoClassTuitionOrGradingLines() {
    // given: 학원 기록이 없는 사용자 — 수업·수납·채점 수가 들어와도 학원 전용 카드를 만들지 않는다
    var f = new CodiProactiveAlerts.Facts(false, false, 1, 0, 0, null, 2, 3,
        List.of(new CodiProactiveAlerts.ClassSlot("16:00", "중2반")),
        List.of(new CodiProactiveAlerts.ClassSlot("16:00", "중2반")), List.of());

    // when
    var alerts = CodiProactiveAlerts.compose(f);
    var brief = CodiProactiveAlerts.brief(f, alerts, "");

    // then
    assertThat(alerts).extracting(CodiProactiveAlerts.Alert::kind).containsExactly("APPROVAL");
    assertThat(brief.title()).isEqualTo("좋은 아침이에요.");
    assertThat(brief.items()).containsExactly("제가 만든 초안 1건이 승인을 기다리고 있어요.");
    assertThat(brief.title() + String.join(" ", brief.items())).doesNotContain("수업", "수납", "채점", "원장");
  }

  @Test
  void givenPersonalWorkspaceQuietDay_whenBriefing_thenNoClassLineAtAll() {
    // given
    var access = mock(CodiAppAccess.class);
    when(access.requireWorkspace(OWNER)).thenReturn(CodiAppAccess.PERSONAL);

    // when
    var brief = service(access, mock(EasyTutorAccessService.class), mock(JdbcTemplate.class)).briefing(OWNER);

    // then
    assertThat(brief.title()).isEqualTo("좋은 아침이에요.");
    assertThat(brief.items()).containsExactly("오늘은 제가 먼저 챙길 일이 없어요. 필요한 게 생기면 말씀해 주세요.");
  }

  // ---------------------------------------------------------------- 보강이 안 잡힌 결석(ABSENCE_MAKEUP)

  private static CodiProactiveAlerts.Absence absence(long id, long student, String name, String klass, int day) {
    return new CodiProactiveAlerts.Absence(id, student, name, klass, LocalDate.of(2026, 12, day));
  }

  private static CodiProactiveAlerts.Facts absenceFacts(List<CodiProactiveAlerts.Absence> absences) {
    return new CodiProactiveAlerts.Facts(false, true, 0, 0, 0, null, 0, 0, List.of(), List.of(), List.of(), 0, absences);
  }

  @Test
  void givenAbsenceWithoutMakeup_whenComposing_thenOneCardWithMaskedNamesClassDateAndPerStudentActions() {
    // given
    var open = CodiProactiveAlerts.unresolved(
        List.of(absence(10, 1, "김민수", "중2반", 8), absence(12, 2, "이수", "고1반", 9)), List.of(), 0, java.util.Set.of());

    // when
    var alerts = CodiProactiveAlerts.compose(absenceFacts(open));

    // then
    assertThat(alerts).singleElement().satisfies(a -> {
      assertThat(a.kind()).isEqualTo("ABSENCE_MAKEUP");
      assertThat(a.title()).isEqualTo("최근 일주일 결석 2명, 보강이 아직 안 잡혔어요.");
      assertThat(a.detail()).startsWith("김○수(중2반, 12월 8일), 이○(고1반, 12월 9일).");
      assertThat(a.title() + a.detail() + a.actions()).doesNotContain("김민수", "이수(");
      assertThat(a.hideKey()).isEqualTo("ABSENCE_MAKEUP:12");
      assertThat(a.actions()).extracting(CodiProactiveAlerts.Action::type, CodiProactiveAlerts.Action::label)
          .containsExactly(org.assertj.core.groups.Tuple.tuple("ASK", "김○수 안내문"),
              org.assertj.core.groups.Tuple.tuple("ASK", "이○ 안내문"),
              org.assertj.core.groups.Tuple.tuple("HIDE", "이번 건만 넘기기"),
              org.assertj.core.groups.Tuple.tuple("HIDE", "이 알림 끄기"));
      assertThat(a.actions().get(2).value()).isEqualTo("ITEM");
      assertThat(a.actions().get(3).value()).isEqualTo("KIND");
      assertThat(a.actions().getFirst().value()).contains("김○수(중2반, 12월 8일)", "보강 안내문 초안", "실명은 넣지 말고")
          .doesNotContain("이○");
      assertThat(a.actions().getFirst().ref()).isEqualTo("ABSENCE_MAKEUP:10");
      assertThat(a.actions().get(1).ref()).isEqualTo("ABSENCE_MAKEUP:12");
      assertThat(a.actions().get(2).ref()).isNull();
    });
    assertThat(CodiProactiveAlerts.KEY.matcher(alerts.getFirst().hideKey()).matches()).isTrue();
  }

  @Test
  void givenAbsenceAndOtherAlerts_whenComposing_thenBelowUrgentAboveRoutinePrep() {
    // given
    var f = new CodiProactiveAlerts.Facts(true, true, 1, 0, 0, null, 2, 3, List.of(),
        List.of(new CodiProactiveAlerts.ClassSlot("16:00", "중2반")), List.of(), 1,
        List.of(absence(10, 1, "김민수", "중2반", 8)));

    // when
    var kinds = CodiProactiveAlerts.compose(f).stream().map(CodiProactiveAlerts.Alert::kind).toList();

    // then
    assertThat(kinds).containsExactly("APPROVAL", "ABSENCE_MAKEUP", "GRADING", "INBOX", "TUITION", "CLASS_PREP");
  }

  @Test
  void givenSameStudentAbsentTwiceAndManyStudents_whenComposing_thenOneLinePerStudentAndRestCounted() {
    // given
    var open = List.of(absence(1, 1, "김민수", "중2반", 7), absence(2, 1, "김민수", "중2반", 9),
        absence(3, 2, "박지은", null, 8), absence(4, 3, "최하늘", "중3반", 8), absence(5, 4, "정우", "중3반", 9));

    // when
    var alert = CodiProactiveAlerts.absenceAlert(open);

    // then
    assertThat(alert.title()).isEqualTo("최근 일주일 결석 4명, 보강이 아직 안 잡혔어요.");
    assertThat(alert.detail()).startsWith("김○수(중2반, 12월 7일·12월 9일), 박○은(12월 8일), 최○늘(중3반, 12월 8일) 외 1명.");
  }

  @Test
  void givenMakeupCheckInAfterAbsence_whenFiltering_thenThatAbsenceIsResolved() {
    // given: 1번 학생은 결석 뒤 「보강」 등원이 있고, 같은 날짜의 메모는 보강으로 보지 않는다
    var absences = List.of(absence(10, 1, "김민수", "중2반", 8), absence(11, 2, "이수", "고1반", 9));
    var makeups = List.of(new CodiProactiveAlerts.Makeup(1, LocalDate.of(2026, 12, 9)),
        new CodiProactiveAlerts.Makeup(2, LocalDate.of(2026, 12, 9)));

    // when
    var open = CodiProactiveAlerts.unresolved(absences, makeups, 0, java.util.Set.of());

    // then
    assertThat(open).extracting(CodiProactiveAlerts.Absence::eventId).containsExactly(11L);
  }

  @Test
  void givenAbsenceSetSkipped_whenComposingAgain_thenNoCard() {
    // given: 「이번 건만 넘기기」는 KIND 줄에 전체 키를 남긴다
    var absences = List.of(absence(10, 1, "김민수", "중2반", 8), absence(12, 2, "이수", "고1반", 9));
    var hides = List.of(new CodiProactiveAlerts.Hide("KIND", "ABSENCE_MAKEUP:12", TODAY.minusDays(1)));

    // when
    var open = CodiProactiveAlerts.unresolved(absences, List.of(), CodiProactiveAlerts.absenceWatermark(hides), java.util.Set.of());

    // then
    assertThat(open).isEmpty();
    assertThat(CodiProactiveAlerts.compose(absenceFacts(open))).isEmpty();
  }

  @Test
  void givenSkippedSetAndNewAbsence_whenComposing_thenAlertsAgainWithOnlyTheNewOneAndANewKey() {
    // given
    var absences = List.of(absence(10, 1, "김민수", "중2반", 8), absence(12, 2, "이수", "고1반", 9),
        absence(15, 3, "최하늘", "중3반", 10));
    var hides = List.of(new CodiProactiveAlerts.Hide("KIND", "ABSENCE_MAKEUP:12", TODAY),
        new CodiProactiveAlerts.Hide("KIND", "ABSENCE_MAKEUP:7", TODAY));

    // when
    var alerts = CodiProactiveAlerts.visible(CodiProactiveAlerts.compose(absenceFacts(
        CodiProactiveAlerts.unresolved(absences, List.of(), CodiProactiveAlerts.absenceWatermark(hides), java.util.Set.of()))), hides, TODAY);

    // then
    assertThat(alerts).singleElement().satisfies(a -> {
      assertThat(a.hideKey()).isEqualTo("ABSENCE_MAKEUP:15");
      assertThat(a.title()).isEqualTo("최근 일주일 결석 1명, 보강이 아직 안 잡혔어요.");
      assertThat(a.detail()).startsWith("최○늘(중3반, 12월 10일).");
    });
  }

  @Test
  void givenAbsenceAlertTurnedOff_whenFiltering_thenHiddenEvenForNewAbsences() {
    // given
    var alerts = CodiProactiveAlerts.compose(absenceFacts(List.of(absence(20, 1, "김민수", "중2반", 9))));
    var hides = List.of(new CodiProactiveAlerts.Hide("KIND", "ABSENCE_MAKEUP", TODAY.minusDays(3)));

    // when / then
    assertThat(CodiProactiveAlerts.visible(alerts, hides, TODAY)).isEmpty();
    assertThat(CodiProactiveAlerts.absenceWatermark(hides)).isZero();
  }

  @Test
  void givenUserWithoutAcademy_whenComposing_thenNoAbsenceCard() {
    // given
    var f = new CodiProactiveAlerts.Facts(false, false, 0, 0, 0, null, 0, 0, List.of(), List.of(), List.of(), 0,
        List.of(absence(10, 1, "김민수", "중2반", 8)));

    // when / then
    assertThat(CodiProactiveAlerts.compose(f)).isEmpty();
  }

  @Test
  void givenItemHide_whenHiding_thenStoresTheFullKeyAsPersistentRow() {
    // given
    var db = mock(JdbcTemplate.class);
    var access = mock(CodiAppAccess.class);
    when(access.requireWorkspace(OWNER)).thenReturn(3L);

    // when
    service(access, mock(EasyTutorAccessService.class), db).hide(OWNER, "ABSENCE_MAKEUP:12", "ITEM");

    // then
    verify(db).update(anyString(), eq(7L), eq(3L), eq("KIND"), eq("ABSENCE_MAKEUP:12"), any(java.sql.Date.class));
  }

  @Test
  void givenItemHideWithoutItemKey_whenHiding_thenRejectedWithoutWriting() {
    // given
    var db = mock(JdbcTemplate.class);
    var access = mock(CodiAppAccess.class);
    when(access.requireWorkspace(OWNER)).thenReturn(3L);

    // when / then
    assertThatThrownBy(() -> service(access, mock(EasyTutorAccessService.class), db).hide(OWNER, "ABSENCE_MAKEUP", "ITEM"))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(db);
  }

  @Test
  void givenKeyOfSkippedCard_whenSelectingUpTo_thenOnlyAbsencesThatWereShown() {
    // given
    var absences = List.of(absence(10, 1, "김민수", "중2반", 8), absence(12, 2, "이수", "고1반", 9),
        absence(15, 3, "최하늘", "중3반", 10));

    // when / then
    assertThat(CodiProactiveAlerts.upTo(absences, "ABSENCE_MAKEUP:12")).extracting(CodiProactiveAlerts.Absence::eventId)
        .containsExactly(10L, 12L);
    assertThat(CodiProactiveAlerts.upTo(absences, "ABSENCE_MAKEUP:x")).isEmpty();
  }

  @Test
  void givenOneStudent_whenComposing_thenSingleMakeupButtonCarriesAllOfThatStudentsAbsences() {
    // given
    var open = List.of(absence(10, 1, "김민수", "중2반", 7), absence(11, 1, "김민수", "중2반", 9));

    // when
    var alert = CodiProactiveAlerts.absenceAlert(open);

    // then
    assertThat(alert.actions().getFirst().label()).isEqualTo("보강 안내문 만들기");
    assertThat(alert.actions().getFirst().ref()).isEqualTo("ABSENCE_MAKEUP:10-11");
    assertThat(CodiProactiveAlerts.refIds(alert.actions().getFirst().ref())).containsExactly(10L, 11L);
  }

  @Test
  void givenOddLinkValues_whenReadingRefIds_thenOnlyWellFormedAbsenceLinksCount() {
    // given / when / then
    assertThat(CodiProactiveAlerts.refIds("ABSENCE_MAKEUP:10-10-12")).containsExactly(10L, 12L);
    assertThat(CodiProactiveAlerts.refIds("ABSENCE_MAKEUP:")).isEmpty();
    assertThat(CodiProactiveAlerts.refIds("GRADING:10")).isEmpty();
    assertThat(CodiProactiveAlerts.refIds("ABSENCE_MAKEUP:10;DROP")).isEmpty();
    assertThat(CodiProactiveAlerts.refIds(null)).isEmpty();
  }

  @Test
  void givenPerAbsenceRows_whenFiltering_thenOnlyThoseAbsencesLeaveAndOthersStay() {
    // given: A(10·11) 결석은 결석마다 해결로 남겼고, B(12)는 남지 않았다
    var absences = List.of(absence(10, 1, "김민수", "중2반", 8), absence(11, 1, "김민수", "중2반", 9),
        absence(12, 2, "이수", "고1반", 9));
    var hides = List.of(new CodiProactiveAlerts.Hide("KIND", "ABSENCE_MAKEUP:event-10", TODAY),
        new CodiProactiveAlerts.Hide("KIND", "ABSENCE_MAKEUP:event-11", TODAY));

    // when
    var open = CodiProactiveAlerts.unresolved(absences, List.of(), CodiProactiveAlerts.absenceWatermark(hides),
        CodiProactiveAlerts.resolvedEvents(hides));
    var alerts = CodiProactiveAlerts.visible(CodiProactiveAlerts.compose(absenceFacts(open)), hides, TODAY);

    // then: 결석마다 남긴 줄은 「이번 건만 넘기기」 워터마크로 읽히지 않는다
    assertThat(CodiProactiveAlerts.absenceWatermark(hides)).isZero();
    assertThat(CodiProactiveAlerts.resolvedEvents(hides)).containsExactlyInAnyOrder(10L, 11L);
    assertThat(alerts).singleElement().satisfies(a -> {
      assertThat(a.title()).isEqualTo("최근 일주일 결석 1명, 보강이 아직 안 잡혔어요.");
      assertThat(a.detail()).startsWith("이○(고1반, 12월 9일).");
      assertThat(a.hideKey()).isEqualTo("ABSENCE_MAKEUP:12");
    });
  }

  @Test
  void givenMakeupAttendance_whenSelectingMadeUp_thenOnlyNewOnesNotSkippedOrAlreadyRecorded() {
    // given: 10은 넘김(워터마크 10), 11은 이미 남김, 12는 새로 보강 등원, 13은 보강 없음
    var absences = List.of(absence(10, 1, "김민수", "중2반", 7), absence(11, 2, "이수", "고1반", 7),
        absence(12, 3, "최하늘", "중3반", 8), absence(13, 4, "정우", "중3반", 8));
    var makeups = List.of(new CodiProactiveAlerts.Makeup(1, LocalDate.of(2026, 12, 9)),
        new CodiProactiveAlerts.Makeup(2, LocalDate.of(2026, 12, 9)), new CodiProactiveAlerts.Makeup(3, LocalDate.of(2026, 12, 9)));

    // when
    var madeUp = CodiProactiveAlerts.madeUp(absences, makeups, 10, java.util.Set.of(11L));

    // then
    assertThat(madeUp).extracting(CodiProactiveAlerts.Absence::eventId).containsExactly(12L);
  }

  @Test
  void givenResolvedAbsences_whenWritingMetric_thenCountsOnlyAndNoMinutesOrNames() {
    // given
    var resolved = List.of(absence(10, 1, "김민수", "중2반", 8), absence(11, 1, "김민수", "중2반", 9));

    // when
    var line = CodiProactiveAlerts.resolution("NOTICE_DRAFT", resolved);

    // then
    assertThat(line).isEqualTo("codi-metric alert_resolved kind=ABSENCE_MAKEUP via=NOTICE_DRAFT absences=2 students=1");
    assertThat(line).doesNotContain("minutes", "김");
  }

  @Test
  void givenSkippedAbsences_whenWritingMetric_thenSeparateSkipLineNotAResolution() {
    // given
    var skipped = List.of(absence(10, 1, "김민수", "중2반", 8), absence(12, 2, "이수", "고1반", 9));

    // when
    var line = CodiProactiveAlerts.skip(skipped);

    // then
    assertThat(line).isEqualTo("codi-metric alert_skipped kind=ABSENCE_MAKEUP absences=2 students=2");
    assertThat(line).doesNotContain("alert_resolved");
  }

  @Test
  void givenMakeupNoticeButAlertTurnedOff_whenResolvingByNotice_thenNothingIsWritten() {
    // given
    var db = mock(JdbcTemplate.class);
    when(db.query(anyString(), any(org.springframework.jdbc.core.RowMapper.class), eq(7L), eq(3L)))
        .thenReturn(List.of(new CodiProactiveAlerts.Hide("KIND", "ABSENCE_MAKEUP", TODAY)));
    var businesses = mock(EasyTutorAccessService.class);

    // when
    service(mock(CodiAppAccess.class), businesses, db).resolveByNotice(OWNER, 3L, List.of(10L));

    // then
    verify(db, org.mockito.Mockito.never()).update(anyString(), any(), any(), any(), any(), any());
    verifyNoInteractions(businesses);
  }

  @Test
  void givenNoticeWithoutAlertLink_whenResolvingByNotice_thenNothingIsReadOrWritten() {
    // given: 「보강」이 들어간 일반 공지라도 알림 단추에서 시작하지 않았으면 연결 id가 없다
    var db = mock(JdbcTemplate.class);

    // when
    service(mock(CodiAppAccess.class), mock(EasyTutorAccessService.class), db).resolveByNotice(OWNER, 3L, List.of());

    // then
    verifyNoInteractions(db);
  }

  private static final List<CodiProactiveAlerts.Absence> A_AND_B = List.of(absence(10, 1, "김민수", "중2반", 8),
      absence(11, 1, "김민수", "중2반", 9), absence(12, 2, "이수", "고1반", 9));

  /** 결석 알림을 읽는 db 흉내: 숨김 줄·결석·보강 등원. */
  @SuppressWarnings("unchecked")
  private static JdbcTemplate absenceDb(List<CodiProactiveAlerts.Hide> hides, List<CodiProactiveAlerts.Absence> absences,
      List<CodiProactiveAlerts.Makeup> makeups) {
    var db = mock(JdbcTemplate.class);
    var rows = org.springframework.jdbc.core.RowMapper.class;
    when(db.query(org.mockito.ArgumentMatchers.startsWith("SELECT scope"), any(rows), eq(7L), eq(3L))).thenReturn(hides);
    when(db.query(org.mockito.ArgumentMatchers.startsWith("SELECT e.event_id"), any(rows), any(), any(), any()))
        .thenReturn(absences);
    when(db.query(org.mockito.ArgumentMatchers.startsWith("SELECT student_id"), any(rows), any(), any(), any(), any()))
        .thenReturn(makeups);
    return db;
  }

  private static EasyTutorAccessService oneBusiness() {
    var businesses = mock(EasyTutorAccessService.class);
    when(businesses.allowedBusinesses(any())).thenReturn(List.of(
        new f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.EasyBusinessResponse(8L, "b", "학원")));
    return businesses;
  }

  @Test
  @org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
  void givenNoticeLinkedToStudentA_whenResolvingByNotice_thenOnlyAsAbsencesResolvedAndBStays(
      org.springframework.boot.test.system.CapturedOutput output) {
    // given
    var db = absenceDb(List.of(), A_AND_B, List.of());

    // when: A 학생 단추(10·11)에서 만든 안내문을 승인·저장
    service(mock(CodiAppAccess.class), oneBusiness(), db).resolveByNotice(OWNER, 3L, List.of(10L, 11L));

    // then
    verify(db).update(anyString(), eq(7L), eq(3L), eq("KIND"), eq("ABSENCE_MAKEUP:event-10"), any(java.sql.Date.class));
    verify(db).update(anyString(), eq(7L), eq(3L), eq("KIND"), eq("ABSENCE_MAKEUP:event-11"), any(java.sql.Date.class));
    verify(db, org.mockito.Mockito.never()).update(anyString(), any(), any(), any(), eq("ABSENCE_MAKEUP:event-12"), any());
    verify(db, org.mockito.Mockito.never()).update(anyString(), any(), any(), any(), eq("ABSENCE_MAKEUP:12"), any());
    assertThat(output.getAll())
        .contains("codi-metric alert_resolved kind=ABSENCE_MAKEUP via=NOTICE_DRAFT absences=2 students=1")
        .doesNotContain("minutesFromAlert");
  }

  @Test
  void givenLinkToAbsenceNotOnAlert_whenResolvingByNotice_thenNothingIsWritten() {
    // given: 이미 해결됐거나 다른 곳의 id
    var db = absenceDb(List.of(new CodiProactiveAlerts.Hide("KIND", "ABSENCE_MAKEUP:event-10", TODAY)), A_AND_B, List.of());

    // when
    service(mock(CodiAppAccess.class), oneBusiness(), db).resolveByNotice(OWNER, 3L, List.of(10L, 99L));

    // then
    verify(db, org.mockito.Mockito.never()).update(anyString(), any(), any(), any(), any(), any());
  }

  @Test
  @org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
  void givenShownAbsences_whenSkippingThisOne_thenHiddenButCountedAsSkipNotResolution(
      org.springframework.boot.test.system.CapturedOutput output) {
    // given
    var db = absenceDb(List.of(), A_AND_B, List.of());
    var access = mock(CodiAppAccess.class);
    when(access.requireWorkspace(OWNER)).thenReturn(3L);

    // when
    service(access, oneBusiness(), db).hide(OWNER, "ABSENCE_MAKEUP:12", "ITEM");

    // then
    verify(db).update(anyString(), eq(7L), eq(3L), eq("KIND"), eq("ABSENCE_MAKEUP:12"), any(java.sql.Date.class));
    assertThat(output.getAll()).contains("codi-metric alert_skipped kind=ABSENCE_MAKEUP absences=3 students=2")
        .doesNotContain("alert_resolved");
  }

  @Test
  @org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
  void givenMakeupCheckInAfterAbsence_whenReadingAlerts_thenThatAbsenceRecordedOnceAsMakeupResolution(
      org.springframework.boot.test.system.CapturedOutput output) {
    // given: A 학생은 결석(8일) 뒤 9일에 「보강」 등원
    var db = absenceDb(List.of(), A_AND_B.subList(0, 1),
        List.of(new CodiProactiveAlerts.Makeup(1, LocalDate.of(2026, 12, 9))));
    var access = mock(CodiAppAccess.class);
    when(access.requireWorkspace(OWNER)).thenReturn(3L);

    // when
    var alerts = service(access, oneBusiness(), db).read(OWNER);

    // then
    assertThat(alerts).noneMatch(a -> "ABSENCE_MAKEUP".equals(a.kind()));
    verify(db).update(anyString(), eq(7L), eq(3L), eq("KIND"), eq("ABSENCE_MAKEUP:event-10"), any(java.sql.Date.class));
    assertThat(output.getAll())
        .contains("codi-metric alert_resolved kind=ABSENCE_MAKEUP via=MAKEUP_ATTENDANCE absences=1 students=1");
  }

  private static CodiProactiveAlerts service(CodiAppAccess access, EasyTutorAccessService businesses, JdbcTemplate db) {
    return new CodiProactiveAlerts(access, businesses, mock(EasyAttendanceService.class),
        mock(EasyLessonRecordService.class), mock(CodiAlertReads.class), provider(mock(CoordinatorService.class)),
        provider(mock(GovSupportService.class)), provider(mock(McpOAuth.class)), provider(null), db, List.of(), fixed());
  }

  private static Clock fixed() {
    return Clock.fixed(TODAY.atTime(8, 0).atZone(KstTime.ZONE).toInstant(), KstTime.ZONE);
  }

  @SuppressWarnings("unchecked")
  private static <T> ObjectProvider<T> provider(T value) {
    ObjectProvider<T> provider = mock(ObjectProvider.class);
    when(provider.getIfAvailable()).thenReturn(value);
    when(provider.getObject()).thenReturn(value);
    return provider;
  }

  private static ClassView klass(String name, String start, String day) {
    return new ClassView(1L, name, null, null, List.of(day), start, null, null, null, "ACTIVE", 3);
  }

  @Test
  void givenCardSalesNotCollectedForAWeek_whenComposing_thenOffersCollectScreenAndWeekSkip() {
    // given
    var f = new CodiProactiveAlerts.Facts(false, true, 0, 0, 0, null, 0, 1, List.of(), List.of(), List.of(), 0, List.of(),
        new CodiProactiveAlerts.LedgerDue(LocalDate.of(2026, 12, 11), CodiProactiveAlerts.week(LocalDate.of(2026, 12, 24))));

    // when
    var alerts = CodiProactiveAlerts.compose(f);
    var skipped = CodiProactiveAlerts.visible(alerts,
        List.of(new CodiProactiveAlerts.Hide("KIND", "LEDGER_COLLECT:2026-w52", LocalDate.of(2026, 12, 24))), LocalDate.of(2026, 12, 25));

    // then
    var alert = alerts.getFirst();
    assertThat(alert.kind()).isEqualTo("LEDGER_COLLECT");
    assertThat(alert.hideKey()).isEqualTo("LEDGER_COLLECT:2026-w52").matches(CodiProactiveAlerts.KEY);
    assertThat(alert.detail()).contains("12월 11일");
    assertThat(alert.actions().getFirst().value()).isEqualTo("/ledger/collect");
    assertThat(skipped).extracting(CodiProactiveAlerts.Alert::kind).containsExactly("GRADING");
  }
}
