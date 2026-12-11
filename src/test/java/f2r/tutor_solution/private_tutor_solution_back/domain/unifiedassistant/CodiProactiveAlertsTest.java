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
}
