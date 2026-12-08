package f2r.tutor_solution.private_tutor_solution_back.domain.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.Academy;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyPageSettings;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.repository.AcademyRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.dto.AcademyResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.entity.AcademyStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyAssistantEditService;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyAssistantEditService.DirectEdit;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyAssistantEditService.EditOutcome;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyService;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyWorkingCopyService;
import f2r.tutor_solution.private_tutor_solution_back.domain.lmscontent.dto.LmsContentDtos.AdminContentView;
import f2r.tutor_solution.private_tutor_solution_back.domain.lmscontent.dto.LmsContentDtos.AdminContentsView;
import f2r.tutor_solution.private_tutor_solution_back.domain.lmscontent.service.LmsContentAdminService;
import f2r.tutor_solution.private_tutor_solution_back.domain.lmsenrollment.dto.LmsEnrollmentDtos.CandidateStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.lmsenrollment.dto.LmsEnrollmentDtos.EnrollmentView;
import f2r.tutor_solution.private_tutor_solution_back.domain.lmsenrollment.dto.LmsEnrollmentDtos.LessonEnrollmentView;
import f2r.tutor_solution.private_tutor_solution_back.domain.lmsenrollment.service.LmsEnrollmentService;
import java.time.Clock;
import f2r.tutor_solution.private_tutor_solution_back.domain.academy.service.AcademyAssistantService;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@DisplayName("McpAcademyTools — 원장 계정 LMS 공개·수강(대화 확인 후)·홈페이지 작업본")
class McpAcademyToolsTest {

  static final JsonMapper JSON = JsonMapper.builder().build();
  static final AuthenticatedPrincipal OWNER = new AuthenticatedPrincipal(7L, "owner", "TUTOR");
  static final byte[] KEY = new byte[32];
  final AcademyAssistantService publisher = mock(AcademyAssistantService.class);
  AcademyService academyService;
  AcademyWorkingCopyService workingCopy;
  AcademyAssistantEditService edits;
  LmsContentAdminService contents;
  LmsEnrollmentService enrollments;
  AcademyRepository academies;

  @BeforeEach
  void setUp() {
    academies = mock(AcademyRepository.class);
    academyService = mock(AcademyService.class);
    workingCopy = mock(AcademyWorkingCopyService.class);
    edits = mock(AcademyAssistantEditService.class);
    contents = mock(LmsContentAdminService.class);
    enrollments = mock(LmsEnrollmentService.class);
    Academy academy = mock(Academy.class);
    when(academy.getHandle()).thenReturn("edu");
    when(academies.findByTutor_UserId(7L)).thenReturn(Optional.of(academy));
    when(contents.list("edu")).thenReturn(new AdminContentsView(List.of(), List.of(new AdminContentView(
        30L, 5L, "중2 문법", "3과 관계대명사", null, "DRAFT", null, null, null, null, 1, true, 600, 1000L, null, null))));
  }

  McpAcademyTools tools(Instant now) {
    var tools = new McpAcademyTools(academies, academyService, workingCopy, edits, contents, enrollments,
        Clock.fixed(now, ZoneOffset.UTC), KEY);
    org.springframework.test.util.ReflectionTestUtils.setField(tools, "publisher", publisher);
    return tools;
  }

  ObjectNode args() {
    return JSON.createObjectNode();
  }

  @Test
  @DisplayName("given 공개 요청 when 토큰 없이 then 실행 안 하고 요약·토큰, 같은 값+토큰이면 공개 실행")
  void publishNeedsConfirmation() {
    // given
    var t = tools(Instant.parse("2026-11-19T10:00:00Z"));
    var a = args().put("action", "publish").put("contentId", 30);

    // when
    Map<String, Object> first = t.lmsChange(OWNER, "g1", a);
    when(contents.setPublished("edu", 30L, true)).thenReturn(new AdminContentView(
        30L, 5L, "중2 문법", "3과 관계대명사", null, "PUBLISHED", null, null, null, null, 1, true, 600, 1000L, null, null));
    Map<String, Object> done = t.lmsChange(OWNER, "g1", a.deepCopy().put("confirm_token", (String) first.get("confirm_token")));

    // then
    assertThat(first).containsEntry("status", "needs_confirmation");
    assertThat((String) first.get("summary")).contains("3과 관계대명사", "공개");
    assertThat(done).containsEntry("status", "done").containsEntry("contentStatus", "PUBLISHED");
    verify(contents).setPublished("edu", 30L, true);
  }

  @Test
  @DisplayName("given 받은 토큰 when 다른 콘텐츠·다른 연결·30분 뒤 then 거절하고 실행하지 않는다")
  void tokenBoundToContentGrantAndTime() {
    // given
    var t = tools(Instant.parse("2026-11-19T10:00:00Z"));
    when(contents.list("edu")).thenReturn(new AdminContentsView(List.of(), List.of(
        new AdminContentView(30L, 5L, "중2", "A", null, "DRAFT", null, null, null, null, 1, true, 1, 1L, null, null),
        new AdminContentView(31L, 5L, "중2", "B", null, "DRAFT", null, null, null, null, 2, true, 1, 1L, null, null))));
    String token = (String) t.lmsChange(OWNER, "g1", args().put("action", "PUBLISH").put("contentId", 30)).get("confirm_token");

    // when & then
    assertThatThrownBy(() -> t.lmsChange(OWNER, "g1", args().put("action", "PUBLISH").put("contentId", 31).put("confirm_token", token)))
        .hasMessageContaining("다릅니다");
    assertThatThrownBy(() -> t.lmsChange(OWNER, "g2", args().put("action", "PUBLISH").put("contentId", 30).put("confirm_token", token)))
        .hasMessageContaining("다릅니다");
    var later = tools(Instant.parse("2026-11-19T10:31:00Z"));
    assertThatThrownBy(() -> later.lmsChange(OWNER, "g1", args().put("action", "PUBLISH").put("contentId", 30).put("confirm_token", token)))
        .hasMessageContaining("30분");
    verify(contents, never()).setPublished(anyString(), anyLong(), anyBoolean());
  }

  @Test
  @DisplayName("given 수강 허용 when 이미 수강 중·없는 학생·모르는 action then 거절, 정상이면 가린 이름 요약")
  void grantChecks() {
    // given
    var t = tools(Instant.parse("2026-11-19T10:00:00Z"));
    when(enrollments.getView("edu", 5L)).thenReturn(new LessonEnrollmentView(5L,
        List.of(new CandidateStudent(11L, "김민수", "가짜중", "중2", false), new CandidateStudent(12L, "이수", "가짜중", "중2", true)),
        List.of(new EnrollmentView(90L, 12L, "이수", "ACTIVE", "MANUAL", null, null))));

    // when
    Map<String, Object> ok = t.lmsChange(OWNER, "g1", args().put("action", "GRANT").put("lessonId", 5).put("studentId", 11));

    // then
    assertThat((String) ok.get("summary")).contains("김○수").doesNotContain("김민수");
    assertThatThrownBy(() -> t.lmsChange(OWNER, "g1", args().put("action", "GRANT").put("lessonId", 5).put("studentId", 12)))
        .hasMessageContaining("이미 수강");
    assertThatThrownBy(() -> t.lmsChange(OWNER, "g1", args().put("action", "GRANT").put("lessonId", 5).put("studentId", 99)))
        .hasMessageContaining("학생이 아닙니다");
    assertThatThrownBy(() -> t.lmsChange(OWNER, "g1", args().put("action", "DELETE"))).hasMessageContaining("PUBLISH");
    verify(enrollments, never()).grant(anyString(), anyLong(), any());
  }

  @Test
  @DisplayName("given 홈페이지 문구 when 작업본 저장 then 되돌리기 스택에 남는 바로 적용으로 문구만 바꾸고, 공개 게시는 하지 않는다")
  void homepageDraftOnlyWorkingCopy() {
    // given
    var t = tools(Instant.parse("2026-11-19T10:00:00Z"));
    var state = new AcademyWorkingCopyService.State(4L, "소개", new AcademyPageSettings(null, null, null, null, null, null,
        Map.of("ctaTitle", "겨울특강 안내"), null), true, false);
    when(edits.applyDirect(eq(OWNER), eq(3L), anyString(), any(), anyString(), anyString())).thenReturn(outcome(4L));
    when(workingCopy.open(OWNER)).thenReturn(state);
    var a = args().put("revision", 3);
    a.putObject("texts").put("ctaTitle", "겨울특강 안내");

    // when
    Map<String, Object> out = t.homepageDraft(OWNER, a, "https://f2r.test");

    // then
    verify(edits).applyDirect(eq(OWNER), eq(3L), anyString(),
        eq(new DirectEdit(null, Map.of("ctaTitle", "겨울특강 안내"), null, null, false)), anyString(), eq("CODI"));
    verify(workingCopy, never()).save(any(), anyLong(), any(), any());
    verify(publisher, never()).publish(any(), anyLong(), anyBoolean());
    assertThat(out).containsEntry("revision", 4L).containsEntry("editorUrl", "https://f2r.test/tutor/academy")
        .containsEntry("undoDepth", 1);
    assertThat((String) out.get("message")).contains("작업본에만", "academy_homepage_undo");
  }

  @Test
  @DisplayName("given 색·영상 같은 허용 밖 항목·revision 없음·바꿀 것 없음 when 작업본 저장 then 거절")
  void homepageRejects() {
    // given
    var t = tools(Instant.parse("2026-11-19T10:00:00Z"));
    var bad = args().put("revision", 3);
    bad.putObject("texts").put("colorPrimary", "#000");

    // when & then
    assertThatThrownBy(() -> t.homepageDraft(OWNER, bad, "")).hasMessageContaining("넣을 수 없는");
    assertThatThrownBy(() -> t.homepageDraft(OWNER, args().put("intro", "x"), "")).hasMessageContaining("revision");
    assertThatThrownBy(() -> t.homepageDraft(OWNER, args().put("revision", 3), "")).hasMessageContaining("intro 또는 texts");
    verify(edits, never()).applyDirect(any(), any(), any(), any(), any(), any());
  }

  @Test
  @DisplayName("given MCP 사용자 when asUser 안에서 then SecurityContext가 그 사용자, 끝나면 원래대로")
  void asUserRestoresContext() {
    // given
    SecurityContextHolder.clearContext();

    // when
    Object inside = McpAcademyTools.asUser(OWNER, () -> SecurityContextHolder.getContext().getAuthentication().getPrincipal());

    // then
    assertThat(inside).isEqualTo(OWNER);
    assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
  }

  @Test
  @DisplayName("given 바뀐 작업본 when 게시 1차·확인 호출 then 1차는 게시 없이 요약·토큰, 확인하면 게시한다")
  void homepagePublishNeedsConfirmation() {
    // given
    var t = tools(Instant.parse("2026-12-01T10:00:00Z"));
    var dirty = new AcademyWorkingCopyService.State(5L, "소개", null, true, false);
    when(workingCopy.open(OWNER)).thenReturn(dirty);
    when(publisher.publish(OWNER, 5L, false)).thenReturn(new AcademyAssistantService.PublishResult(true,
        new AcademyWorkingCopyService.State(6L, "소개", null, false, false)));

    // when
    Map<String, Object> first = t.homepagePublish(OWNER, "g1", args().put("revision", 5), "https://f2r.test");

    // then
    verify(publisher, never()).publish(any(), anyLong(), anyBoolean());
    assertThat(first).containsEntry("status", "needs_confirmation");
    assertThat((String) first.get("summary")).contains("게시");

    // when
    Map<String, Object> done = t.homepagePublish(OWNER, "g1",
        args().put("revision", 5).put("confirm_token", (String) first.get("confirm_token")), "https://f2r.test");

    // then
    verify(publisher).publish(OWNER, 5L, false);
    assertThat(done).containsEntry("status", "published");
  }

  @Test
  @DisplayName("given 다른 연결의 토큰·바뀐 revision·변경 없는 작업본 when 게시 then 모두 거절한다")
  void homepagePublishGuards() {
    // given
    var t = tools(Instant.parse("2026-12-01T10:00:00Z"));
    when(workingCopy.open(OWNER)).thenReturn(new AcademyWorkingCopyService.State(5L, "소개", null, true, false));
    String token = (String) t.homepagePublish(OWNER, "g1", args().put("revision", 5), "").get("confirm_token");

    // when & then
    assertThatThrownBy(() -> t.homepagePublish(OWNER, "g2", args().put("revision", 5).put("confirm_token", token), ""))
        .hasMessageContaining("다릅니다");
    assertThatThrownBy(() -> t.homepagePublish(OWNER, "g1", args().put("revision", 4), "")).hasMessageContaining("바뀌었습니다");
    when(workingCopy.open(OWNER)).thenReturn(new AcademyWorkingCopyService.State(5L, "소개", null, false, false));
    assertThatThrownBy(() -> t.homepagePublish(OWNER, "g1", args().put("revision", 5), "")).hasMessageContaining("게시할 것이 없");
    verify(publisher, never()).publish(any(), anyLong(), anyBoolean());
  }
  static EditOutcome outcome(long revision) {
    return new EditOutcome("고쳤어요.", List.of(), List.of(), "CODI", 0, false, revision, 1, null);
  }

  static AcademyResponse academy(String name, String subject) {
    return new AcademyResponse(1L, "slug", "edu", name, null, AcademyStatus.DRAFT, true, null, null, "/academies/slug",
        List.of(new AcademyResponse.SubjectSummary(1, subject, null)), java.util.Set.of(), List.of(), List.of(), List.of(), null);
  }

  @Test
  @DisplayName("given 빈 작업본의 가명 영어학원 when 처음부터 만들기 then 이름·과목으로 빈 문구를 채우고 Claude가 준 문구·색이 우선, 디자인은 새로 정한다")
  void homepageGenerateFillsFromAcademyInfo() {
    // given
    var t = tools(Instant.parse("2026-12-07T10:00:00Z"));
    when(academyService.getMine(OWNER)).thenReturn(Optional.of(academy("가나다영어학원", "영어")));
    when(workingCopy.open(OWNER)).thenReturn(new AcademyWorkingCopyService.State(2L, null,
        new AcademyPageSettings(null, null, null, null, null, null, Map.of("introHeading", "원장이 쓴 제목"), null), false, false));
    when(edits.applyDirect(eq(OWNER), eq(2L), anyString(), any(), anyString(), anyString())).thenReturn(outcome(3L));
    var a = args().put("revision", 2);
    a.putObject("texts").put("heroAccent", "말하는 영어, 끝까지");
    a.putObject("colors").put("primary", "#2E7D32");
    ArgumentCaptor<DirectEdit> edit = ArgumentCaptor.forClass(DirectEdit.class);

    // when
    Map<String, Object> out = t.homepageGenerate(OWNER, a, "https://f2r.test");

    // then
    verify(edits).applyDirect(eq(OWNER), eq(2L), anyString(), edit.capture(), anyString(), eq("CODI_GENERATE"));
    DirectEdit e = edit.getValue();
    assertThat(e.freshDesign()).isTrue();
    assertThat(e.draft()).containsEntry("headerTitle", "가나다영어학원").containsEntry("heroAccent", "말하는 영어, 끝까지")
        .containsEntry("designPreset", "ENGLISH").containsEntry("colorPrimary", "#2E7D32")
        .doesNotContainKey("introHeading"); // 원장이 이미 쓴 문구는 기본값으로 덮지 않는다
    assertThat(e.visibility()).containsEntry("sec-cta", true);
    assertThat(e.intro()).contains("가나다영어학원", "영어");
    assertThat(e.draft()).allSatisfy((k, v) -> { // 기본 문구에 숫자(경력·실적·전화)를 만들지 않는다
      if (!k.startsWith("color")) assertThat(v).doesNotContainPattern("\\d{2,}");
    });
    assertThat(out).containsEntry("previewUrl", "https://f2r.test/tutor/academy/preview");
    verify(workingCopy, never()).publish(any(), anyLong(), anyBoolean());
  }

  @Test
  @DisplayName("given 디자인 수정 when 프리셋·글꼴·섹션 이름·상담 버튼을 말하면 then 저장 키로 바꿔 한 번에 바로 적용한다")
  void homepageDesignMapsToDraftKeys() {
    // given
    var t = tools(Instant.parse("2026-12-07T10:00:00Z"));
    when(workingCopy.open(OWNER)).thenReturn(new AcademyWorkingCopyService.State(5L, "소개", null, true, false));
    when(edits.applyDirect(eq(OWNER), eq(5L), anyString(), any(), anyString(), anyString())).thenReturn(outcome(6L));
    var a = args().put("revision", 5).put("preset", "warm").put("headingFont", "noto_serif_kr").put("request", "따뜻하게, 상담 위로");
    var sec = a.putObject("sections");
    sec.putArray("order").add("상담 신청").add("sec-intro");
    sec.putArray("hide").add("강사진");
    a.putObject("cta").put("title", "무료 상담").put("kakaoUrl", "https://pf.kakao.com/_test").put("show", true);
    ArgumentCaptor<DirectEdit> edit = ArgumentCaptor.forClass(DirectEdit.class);

    // when
    t.homepageDesign(OWNER, a, "");

    // then
    verify(edits).applyDirect(eq(OWNER), eq(5L), eq("따뜻하게, 상담 위로"), edit.capture(), anyString(), eq("CODI"));
    DirectEdit e = edit.getValue();
    assertThat(e.draft()).containsEntry("designPreset", "WARM").containsEntry("headingFont", "NOTO_SERIF_KR")
        .containsEntry("ctaTitle", "무료 상담").containsEntry("ctaKakaoUrl", "https://pf.kakao.com/_test");
    assertThat(e.order()).containsExactly("sec-hero", "sec-cta", "sec-intro");
    assertThat(e.visibility()).containsEntry("sec-teachers", false).containsEntry("sec-cta", true);
    assertThat(e.freshDesign()).isFalse();
  }

  @Test
  @DisplayName("given 모르는 섹션·색 이름·빈 요청 when 디자인 수정 then 거절하고 작업본은 건드리지 않는다")
  void homepageDesignRejects() {
    // given
    var t = tools(Instant.parse("2026-12-07T10:00:00Z"));
    var badSection = args().put("revision", 5);
    badSection.putObject("sections").putArray("show").add("우주 섹션");
    var badColor = args().put("revision", 5);
    badColor.putObject("colors").put("rainbow", "#fff");

    // when & then
    assertThatThrownBy(() -> t.homepageDesign(OWNER, badSection, "")).hasMessageContaining("바꿀 수 없는 섹션");
    assertThatThrownBy(() -> t.homepageDesign(OWNER, badColor, "")).hasMessageContaining("colors에 없는");
    assertThatThrownBy(() -> t.homepageDesign(OWNER, args().put("revision", 5), "")).hasMessageContaining("바꿀 것을");
    verify(edits, never()).applyDirect(any(), any(), any(), any(), any(), any());
  }

  @Test
  @DisplayName("given 직전 수정 when 되돌리기 then 공통 스택으로 되돌리고, 되돌릴 게 없으면 그 이유로 거절한다")
  void homepageUndo() {
    // given
    var t = tools(Instant.parse("2026-12-07T10:00:00Z"));
    when(workingCopy.open(OWNER)).thenReturn(new AcademyWorkingCopyService.State(8L, "소개", null, true, false));
    when(edits.undo(OWNER, 7L)).thenReturn(new EditOutcome("이전 수정을 되돌렸어요.", List.of(), List.of(), "UNDO", 0, false, 8L, 0, null));
    when(edits.undo(OWNER, 8L)).thenReturn(new EditOutcome("되돌릴 수정이 없어요.", List.of(), List.of(), "NONE", 0, true, 8L, 0, null));

    // when
    Map<String, Object> out = t.homepageUndo(OWNER, args().put("revision", 7), "");

    // then
    assertThat(out).containsEntry("revision", 8L).containsEntry("undoDepth", 0);
    assertThat((String) out.get("message")).contains("되돌렸어요");
    assertThatThrownBy(() -> t.homepageUndo(OWNER, args().put("revision", 8), "")).hasMessageContaining("되돌릴 수정이 없어요");
  }

  @Test
  @DisplayName("given 사진 자리 when 사진 넣기 then 원장이 고르는 업로드 링크만 주고, 모르는 자리는 거절한다")
  void homepagePhotoGivesUploadLink() {
    // given
    var t = tools(Instant.parse("2026-12-07T10:00:00Z"));

    // when
    Map<String, Object> out = t.homepagePhoto(OWNER, args().put("slot", "principal"), "https://f2r.test");

    // then
    assertThat(out).containsEntry("uploadUrl", "https://f2r.test/tutor/academy/photo?slot=principal")
        .containsEntry("label", "원장 사진");
    assertThatThrownBy(() -> t.homepagePhoto(OWNER, args().put("slot", "hero"), "")).hasMessageContaining("slot은");
  }

  @Test
  @DisplayName("given 섹션 순서·표시가 있는 작업본 when 읽기 then 디자인·섹션(이름·표시)·상담 버튼·되돌리기 단계를 함께 준다")
  void homepageReadShowsDesignAndSections() {
    // given
    var t = tools(Instant.parse("2026-12-07T10:00:00Z"));
    when(workingCopy.open(OWNER)).thenReturn(new AcademyWorkingCopyService.State(3L, "소개", new AcademyPageSettings(
        null, null, null, null, Map.of("sec-cta", true, "sec-videos", false), List.of("sec-hero", "sec-cta", "sec-intro"),
        Map.of("designPreset", "WARM", "colorPrimary", "#123456", "ctaTitle", "상담"), null), true, false));
    when(edits.stackInfo(OWNER)).thenReturn(new AcademyAssistantEditService.StackInfo(2, 0, null, null));

    // when
    Map<String, Object> out = t.homepageRead(OWNER, "");

    // then
    @SuppressWarnings("unchecked")
    var sections = (List<Map<String, Object>>) out.get("sections");
    assertThat(sections.get(0)).containsEntry("id", "sec-cta").containsEntry("shown", true);
    assertThat(sections).filteredOn(m -> "sec-videos".equals(m.get("id"))).first().extracting(m -> m.get("shown")).isEqualTo(false);
    assertThat(sections).filteredOn(m -> "sec-featured".equals(m.get("id"))).first().extracting(m -> m.get("shown")).isEqualTo(false);
    assertThat(sections).filteredOn(m -> "sec-intro".equals(m.get("id"))).first().extracting(m -> m.get("shown")).isEqualTo(true);
    @SuppressWarnings("unchecked")
    var design = (Map<String, Object>) out.get("design");
    assertThat(design).containsEntry("preset", "WARM");
    assertThat((Map<String, String>) design.get("colors")).containsEntry("primary", "#123456");
    assertThat((Map<String, String>) out.get("cta")).containsEntry("title", "상담");
    assertThat(out).containsEntry("undoDepth", 2);
  }
}
