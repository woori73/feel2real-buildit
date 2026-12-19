package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.config.security.JwtTokenProvider.AuthenticatedPrincipal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@SuppressWarnings("unchecked")
@DisplayName("CoordPcTaskService — 학원 PC 작업 대기열(우선 기기·대기 시간·다른 세션 1회 검수·공장 정보·단계 보고)")
class CoordPcTaskServiceTest {

  static final JsonMapper JSON = JsonMapper.builder().build();
  static final AuthenticatedPrincipal ADMIN = new AuthenticatedPrincipal(1L, "admin", "ADMIN");
  final Map<String, CoordJob> store = new LinkedHashMap<>();
  final List<CoordJobEvent> history = new ArrayList<>();
  final MutableClock clock = new MutableClock(LocalDateTime.of(2026, 11, 19, 15, 0).atZone(KstTime.ZONE).toInstant());
  CoordPcTaskService service;

  @BeforeEach
  void setUp() {
    CoordJobRepository jobs = mock(CoordJobRepository.class);
    CoordJobEventRepository events = mock(CoordJobEventRepository.class);
    when(jobs.save(any())).thenAnswer(i -> { CoordJob j = i.getArgument(0); store.put(j.getJobId(), j); return j; });
    when(jobs.findById(anyString())).thenAnswer(i -> Optional.ofNullable(store.get(i.<String>getArgument(0))));
    when(jobs.findLockedByJobIdAndKind(anyString(), anyString())).thenAnswer(i -> Optional.ofNullable(store.get(i.<String>getArgument(0))));
    when(jobs.findByUserIdAndRequestId(anyLong(), anyString())).thenAnswer(i -> store.values().stream()
        .filter(j -> j.getRequestId().equals(i.getArgument(1))).findFirst());
    when(jobs.findTop50ByUserIdAndKindOrderByCreatedAtAsc(anyLong(), anyString())).thenAnswer(i -> new ArrayList<>(store.values()));
    when(events.save(any())).thenAnswer(i -> { history.add(i.getArgument(0)); return i.getArgument(0); });
    when(events.findAllByJobIdOrderByAtAscEventIdAsc(anyString())).thenAnswer(i -> history.stream()
        .filter(e -> e.getJobId().equals(i.getArgument(0))).toList());
    service = new CoordPcTaskService(jobs, events, clock, mock(CodiProductionUsage.class));
  }

  ObjectNode expected(String requestId) {
    return JSON.createObjectNode().put("requestId", requestId).put("type", "EXPECTED").put("school", "신구중")
        .put("grade", "중2").put("year", 2026).put("semester", "2학기").put("exam", "기말").put("count", 40);
  }

  String queued() {
    return (String) service.request(ADMIN, "Claude", expected("req-pc-0001")).get("jobId");
  }

  ObjectNode review(String jobId, String reviewer, String verdict, boolean allChecks) {
    ObjectNode a = JSON.createObjectNode().put("briefHash", (String) service.brief(ADMIN, jobId).get("briefHash"))
        .put("reviewer", reviewer).put("verdict", verdict).put("notes", "3번 선택지 부호 확인");
    ObjectNode c = a.putObject("checks");
    for (String k : CoordPcTaskService.REVIEW_CHECKS) c.put(k, allChecks);
    return a;
  }

  ObjectNode done() {
    return FactoryTestDownloads.academyFiles(JSON.createObjectNode().put("outcome", "DONE").put("summary", "Wiki FINAL 저장").put("wikiRef", "final #12"));
  }

  @Test
  @DisplayName("given 새 예상문제 when 제작·검수 지시를 받으면 then Sonnet과 범위·원문·PDF 조판 기준이 전달된다")
  void examSessionsReceiveTheProductionAndReviewRules() {
    // given
    String id = queued();

    // when
    var claim = service.claim(ADMIN, id, "CLOUD", "MAKER-1");
    var brief = service.brief(ADMIN, id);

    // then
    String markdown = (String) brief.get("briefMarkdown");
    assertThat(claim.get("briefMarkdown")).isEqualTo(markdown);
    for (String instructions : List.of(markdown, (String) claim.get("workInstructions"))) {
      assertThat(instructions).contains("제작·검수 세션 모델: Sonnet 5.5", "독립 검수 세션 모두 같은 모델",
          "bash ops/fonts/ko/install.sh", "저장소가 없으면", "woori73/feel2real-buildit",
          "나눔명조 또는 고운바탕", "발문·표는 Pretendard", "PDF에 사용한 글꼴이 포함",
          "시험 범위 레슨의 문법·어휘만", "학습지·교재의 영영풀이·예문·해설도 그대로 옮기지",
          "한글 깨짐 없음(□ 0개)");
    }
    String checklist = markdown.substring(markdown.indexOf("## 검수 체크리스트"));
    for (String instructions : List.of(checklist, (String) brief.get("reviewInstructions"))) {
      assertThat(instructions).contains("시험 범위 레슨의 문법·어휘만", "학습지·교재의 영영풀이·예문·해설",
          "PDF에 사용한 글꼴이 포함", "한글 깨짐 없음");
    }
    assertThat((String) brief.get("reviewInstructions")).contains("제작·검수 세션 모델: Sonnet 5.5");
  }

  @Test
  @DisplayName("given 배포 전 RUNNING 작업 when 기존 지시서 해시로 검수 then 같은 작업에 PASS가 남는다")
  void runningTaskKeepsItsBriefHash() {
    // given
    String id = "legacy-running";
    String plan = """
        {"type":"EXPECTED","title":"시험","exam":{}}
        """;
    LocalDateTime now = LocalDateTime.now(clock);
    CoordJob job = new CoordJob(id, ADMIN.userId(), 1L, "legacy-request", CoordPcTaskService.KIND, "MCP",
        "maker", plan, CoordinatorService.sha256(plan), now, now.plusDays(1));
    job.moveTo(CoordJob.RUNNING, now);
    store.put(id, job);

    // when
    var brief = service.brief(ADMIN, id);
    String previousHash = "9b40a9d9140c"; // 같은 작업에 대해 검수 1곳 규칙(2026-12-09) 반영 뒤 main이 발급한 값

    // then
    assertThat(brief.get("briefHash")).isEqualTo(previousHash);
    assertThat(service.review(ADMIN, id, review(id, "REVIEW-1", "PASS", true).put("briefHash", previousHash)))
        .containsEntry("reviewsPassed", 1);
  }

  @Test
  @DisplayName("given 맡길 기기 없이 예상문제 요청 when request then 대기 중, 기본 클라우드, 같은 requestId는 같은 작업")
  void requestQueuesIdempotently() {
    // given & when
    Map<String, Object> first = service.request(ADMIN, "Claude", expected("req-pc-0001"));
    Map<String, Object> again = service.request(ADMIN, "Claude", expected("req-pc-0001"));

    // then
    assertThat(first).containsEntry("status", CoordJob.QUEUED).containsEntry("preferredWorker", "CLOUD");
    assertThat((String) first.get("title")).contains("신구중 2학년 2026년 2학기 기말").contains("40문항");
    assertThat(again.get("jobId")).isEqualTo(first.get("jobId"));
    assertThat(store).hasSize(1);
  }

  @Test
  @DisplayName("given 기출 시험지 위치가 있는 적중률 리포트 요청 when request·claim then 사업체·자료함 번호를 계획에 두고 공정 지시문을 준다")
  void hitReportRequestAndInstructions() {
    // given
    ObjectNode a = JSON.createObjectNode().put("requestId", "hitreport-0001").put("type", "HIT_REPORT")
        .put("school", "압구정중").put("grade", "1").put("year", 2026).put("semester", "2학기").put("exam", "기말고사")
        .put("inboxId", "inbox-1").put("pastExamRef", "/mcp/inbox/files/inbox-1");

    // when
    String id = (String) service.request(ADMIN, "코디", a).get("jobId");
    var plan = JSON.readTree(store.get(id).getPlanJson());
    String w = (String) service.claim(ADMIN, id, "CLOUD", "CLOUD-MAKER").get("workInstructions");

    // then
    assertThat(plan.path("type").asText()).isEqualTo("HIT_REPORT");
    assertThat(plan.path("inboxId").asText()).isEqualTo("inbox-1");
    assertThat(plan.path("businessId").asLong()).isEqualTo(CodiProductionUsage.F2R_BUSINESS);
    assertThat(plan.path("exam").path("grade").asText()).isEqualTo("1학년");
    assertThat(w).contains("[적중률 리포트]").contains(HitReportTask.PROCESS_DOC).contains("/mcp/inbox/files/inbox-1")
        .contains("f2r_hit_report_draft(businessId=" + CodiProductionUsage.F2R_BUSINESS).contains("f2r_pc_task_finish")
        .contains("f2r_hit_report_decide·f2r_confirm을 부르지 않는다").contains("내신 Wiki 저장은 하지 않는다");
  }

  @Test
  @DisplayName("given 기출 시험지 위치가 없는 적중률 리포트 요청 when request then 거절")
  void hitReportNeedsPastExam() {
    // given
    ObjectNode a = JSON.createObjectNode().put("requestId", "hitreport-0002").put("type", "HIT_REPORT")
        .put("school", "압구정중").put("grade", "1").put("year", 2026).put("semester", "2학기").put("exam", "기말고사");

    // when & then
    assertThatThrownBy(() -> service.request(ADMIN, "코디", a))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("pastExamRef");
  }

  @Test
  @DisplayName("given 중2·고1·2·중학교 2학년 when wikiGrade then 내신 Wiki 키 형식 「N학년」, 모르는 형식은 그대로")
  void wikiGradeKey() {
    // given & when & then
    assertThat(CoordPcTaskService.wikiGrade("중2")).isEqualTo("2학년");
    assertThat(CoordPcTaskService.wikiGrade("고1")).isEqualTo("1학년");
    assertThat(CoordPcTaskService.wikiGrade("2")).isEqualTo("2학년");
    assertThat(CoordPcTaskService.wikiGrade("중학교 2학년")).isEqualTo("2학년");
    assertThat(CoordPcTaskService.wikiGrade("2학년")).isEqualTo("2학년");
    assertThat(CoordPcTaskService.wikiGrade("예비고1반")).isEqualTo("예비고1반");
  }

  @Test
  @DisplayName("given 학생 계정·잘못된 type when request then 거절")
  void requestValidates() {
    // given
    AuthenticatedPrincipal student = new AuthenticatedPrincipal(2L, "student", "STUDENT");

    // when & then
    assertThatThrownBy(() -> service.request(student, "c", expected("req-pc-0002"))).isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> service.request(ADMIN, "c", expected("req-pc-0003").put("type", "MOVIE")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.request(ADMIN, "c", expected("req-pc-0004").put("preferredWorker", "PHONE")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("given 학원 PC에 맡긴 작업 when 집 노트북이 가져가려 함 then 학원 PC 우선이라 거절, 30분 뒤에는 가능")
  void fallbackAfterWait() {
    // given
    String id = (String) service.request(ADMIN, "c", expected("req-pc-0007").put("preferredWorker", "ACADEMY_PC")).get("jobId");

    // when & then
    assertThat(service.list(ADMIN, false, "HOME_LAPTOP").get("open")).asList().first()
        .satisfies(v -> assertThat((Map<String, Object>) v).containsEntry("claimable", false));
    assertThatThrownBy(() -> service.claim(ADMIN, id, "HOME_LAPTOP", null))
        .isInstanceOf(IllegalStateException.class).hasMessageContaining("30분 뒤");
    clock.plusMinutes(30);
    assertThat(service.claim(ADMIN, id, "HOME_LAPTOP", null)).containsEntry("status", CoordJob.RUNNING);
  }

  @Test
  @DisplayName("given 기본(클라우드) 작업 when 클라우드가 claim then 바로 처리 중, 지시문에 기출 형식·F2R 로고·검수·Wiki 저장 순서")
  void claimGivesInstructions() {
    // given
    String id = queued();

    // when
    Map<String, Object> out = service.claim(ADMIN, id, "CLOUD", "CLOUD-MAKER");

    // then
    String w = (String) out.get("workInstructions");
    assertThat(out).containsEntry("status", CoordJob.RUNNING).containsEntry("makerSession", "CLOUD-MAKER");
    assertThat(w).contains("past_exams").contains("발문").contains("부호").contains(CoordPcTaskService.LOGO_URL)
        .contains("claude -p").contains("f2r_pc_task_review").contains("하위 에이전트 1개").contains("AUTO-REVIEW-1")
        .contains("원장님께 검수 세션을 열어 달라고 하지 않는다").contains("save_final").contains("디지털 모의고사 탑재는 원장님이 따로 지시할 때만");
    assertThat(w.indexOf("f2r_pc_task_review")).isLessThan(w.indexOf("save_final"));
    assertThat(w).contains("자체 점검").contains("유형별 문항 수").contains("중복 문항").contains("첫 쪽 안내 문구");
    assertThat(w.indexOf("자체 점검")).isLessThan(w.indexOf("AUTO-REVIEW-1"));
    assertThat(w).contains("한 줄씩 대조").contains("FIX 사유가 아니다");
  }

  @Test
  @DisplayName("given 학교 시험 작업 when claim then PDF·이미지 기출은 get_material_pages로 읽으라는 안내가 들어감")
  void claimPointsToMaterialPages() {
    // given
    String id = queued();

    // when
    String w = (String) service.claim(ADMIN, id, "CLOUD", "CLOUD-MAKER").get("workInstructions");

    // then
    assertThat(w).contains("get_material_pages(material_id=그 id)");
    assertThat(w.indexOf("get_final_context")).isLessThan(w.indexOf("get_material_pages"));
  }

  @Test
  @DisplayName("given 디지털 모의고사 탑재 지시 when claim then 탑재 준비 단계가 지시문에 들어감")
  void publishDigitalStep() {
    // given
    String id = (String) service.request(ADMIN, "c", expected("req-pc-0005").put("publishDigital", true)).get("jobId");

    // when
    String w = (String) service.claim(ADMIN, id, "CLOUD", null).get("workInstructions");

    // then
    assertThat(w).contains("디지털 모의고사").contains("/digital/").contains("배포 승인");
  }

  @Test
  @DisplayName("given 검수 없음 when finish DONE then 거절, 만든 세션이 아닌 다른 세션 1곳 PASS 뒤에는 완료(원장 지시 2026-12-09)")
  void finishNeedsOneReview() {
    // given
    String id = queued();
    service.claim(ADMIN, id, "CLOUD", "MAKER-1");

    // when & then
    assertThatThrownBy(() -> service.finish(ADMIN, id, done())).hasMessageContaining("1곳 필요").hasMessageContaining("0곳");
    assertThat((String) service.review(ADMIN, id, review(id, "REVIEW-1", "PASS", true)).get("message"))
        .contains("검수 통과 1/1").doesNotContain("곳 더");
    Map<String, Object> out = service.finish(ADMIN, id, done());
    assertThat(out).containsEntry("status", CoordJob.COMPLETED);
    assertThat((Map<String, Object>) out.get("result")).containsEntry("reviewedBy", List.of("REVIEW-1"));
  }

  @Test
  @DisplayName("given PASS 1곳 뒤 FIX when finish then 거절되고, 새 PASS 1곳이 있어야 완료")
  void fixResetsReviews() {
    // given
    String id = queued();
    service.claim(ADMIN, id, "CLOUD", "MAKER-1");
    service.review(ADMIN, id, review(id, "REVIEW-1", "PASS", true));

    // when
    Map<String, Object> fix = service.review(ADMIN, id, review(id, "REVIEW-2", "FIX", false));

    // then
    assertThat((String) fix.get("message")).contains("다른 세션 1곳");
    assertThatThrownBy(() -> service.finish(ADMIN, id, done())).hasMessageContaining("0곳");
    assertThat(service.list(ADMIN, false, null).get("open")).asList().first()
        .satisfies(v -> assertThat((Map<String, Object>) v).containsEntry("reviewsPassed", 0).containsEntry("reviewsRequired", 1));
    assertThat((String) service.review(ADMIN, id, review(id, "REVIEW-3", "PASS", true)).get("message")).contains("검수 통과 1/1");
    assertThat(service.finish(ADMIN, id, done())).containsEntry("status", CoordJob.COMPLETED);
  }

  @Test
  @DisplayName("given 제작 세션 이름·체크 누락 when review then 자기 검수와 불완전 PASS는 거절")
  void reviewRules() {
    // given
    String id = queued();
    service.claim(ADMIN, id, "CLOUD", "MAKER-1");

    // when & then
    assertThatThrownBy(() -> service.review(ADMIN, id, review(id, "MAKER-1", "PASS", true))).hasMessageContaining("스스로");
    assertThatThrownBy(() -> service.review(ADMIN, id, review(id, "REVIEW-1", "PASS", false))).hasMessageContaining("F2R 로고");
    assertThatThrownBy(() -> service.review(ADMIN, id, review(id, "REVIEW-1", "MAYBE", true))).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("given 예전 네 항목만 확인한 검수 when PASS then 거절 — 「새로 쓴 문항」 확인이 빠졌다고 알려 준다(대표 결정 2026-11-22)")
  void passNeedsOriginalCheck() {
    // given
    String id = queued();
    service.claim(ADMIN, id, "CLOUD", "MAKER-1");
    ObjectNode fourOnly = review(id, "REVIEW-1", "PASS", true);
    ((ObjectNode) fourOnly.get("checks")).remove("original");

    // when & then
    assertThat(CoordPcTaskService.REVIEW_CHECKS).containsExactly("pastExamStyle", "modelHtml", "operatorRequest", "logo", "original");
    assertThatThrownBy(() -> service.review(ADMIN, id, fourOnly)).isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("다섯 항목").hasMessageContaining("새로 쓴 문항").hasMessageNotContaining("F2R 로고");
    assertThat((String) service.review(ADMIN, id, review(id, "REVIEW-1", "PASS", true)).get("message")).contains("1/1");
  }

  @Test
  @DisplayName("given 원장님 지시가 있는 처리 중 작업 when 검수 세션이 목록을 봄 then 문항 수·지시가 그대로 보여 다시 묻지 않아도 됨")
  void runningJobShowsOriginalRequest() {
    // given
    String id = (String) service.request(ADMIN, "c", expected("req-pc-0008").put("instructions", "Lesson 7·8만, 서술형 5문항 포함"))
        .get("jobId");
    service.claim(ADMIN, id, "CLOUD", "CLOUD-MAKER");

    // when
    Map<String, Object> row = (Map<String, Object>) ((List<?>) service.list(ADMIN, false, null).get("open")).get(0);

    // then
    assertThat(row).containsEntry("count", 40).containsEntry("instructions", "Lesson 7·8만, 서술형 5문항 포함");
  }

  @Test
  @DisplayName("given 원장님 지시가 있는 작업 when 제작 지시서 then 요청·지시 원문·기출 기준·로고·체크리스트가 md로, briefHash는 항상 같음")
  void briefMarkdown() {
    // given
    String id = (String) service.request(ADMIN, "c", expected("req-pc-0009").put("instructions", "서술형 5문항 포함")).get("jobId");

    // when
    Map<String, Object> first = service.brief(ADMIN, id);
    Map<String, Object> claimed = service.claim(ADMIN, id, "CLOUD", null);

    // then
    String md = (String) first.get("briefMarkdown");
    assertThat(md).startsWith("# 제작 지시서").contains("40문항").contains("> 서술형 5문항 포함").contains("past_exams")
        .contains(CoordPcTaskService.LOGO_URL).contains("- [ ] pastExamStyle").contains("- [ ] logo").contains("- [ ] original");
    assertThat(claimed.get("briefMarkdown")).isEqualTo(md);
    assertThat((String) claimed.get("workInstructions")).contains("BRIEF.md").contains("f2r_pc_task_brief");
    assertThat(service.brief(ADMIN, id).get("briefHash")).isEqualTo(first.get("briefHash"));
  }

  @Test
  @DisplayName("given 지시서를 읽지 않은 검수 when review then briefHash가 없거나 틀리면 거절")
  void reviewNeedsBriefHash() {
    // given
    String id = queued();
    service.claim(ADMIN, id, "CLOUD", "MAKER-1");
    ObjectNode noHash = review(id, "REVIEW-1", "PASS", true);
    noHash.remove("briefHash");

    // when & then
    assertThatThrownBy(() -> service.review(ADMIN, id, noHash)).hasMessageContaining("f2r_pc_task_brief");
    assertThatThrownBy(() -> service.review(ADMIN, id, review(id, "REVIEW-1", "PASS", true).put("briefHash", "000000000000")))
        .hasMessageContaining("briefHash");
  }

  @Test
  @DisplayName("given 실패 보고 when finish FAILED then 검수 없이 실패로 끝남")
  void failWithoutReview() {
    // given
    String id = queued();
    service.claim(ADMIN, id, "CLOUD", null);

    // when
    Map<String, Object> out = service.finish(ADMIN, id,
        JSON.createObjectNode().put("outcome", "FAILED").put("summary", "기출 자료 없음"));

    // then
    assertThat(out).containsEntry("status", CoordJob.FAILED).containsEntry("error", "기출 자료 없음");
  }

  @Test
  @DisplayName("given 대기·처리 중 when cancel then 대기 중만 취소")
  void cancelOnlyQueued() {
    // given
    String a = queued();
    String b = (String) service.request(ADMIN, "c", expected("req-pc-0006")).get("jobId");
    service.claim(ADMIN, b, "CLOUD", null);

    // when & then
    assertThat(service.cancel(ADMIN, a)).containsEntry("status", CoordJob.CANCELLED);
    assertThatThrownBy(() -> service.cancel(ADMIN, b)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("given 하루 넘게 멈춘 처리 중 작업 when cancel then 현황판과 같은 규칙으로 취소된다")
  void cancelStalledRunning() {
    // given
    String id = queued();
    service.claim(ADMIN, id, "CLOUD", null);
    clock.plusMinutes(25 * 60);

    // when
    var out = service.cancel(ADMIN, id);

    // then
    assertThat(out).containsEntry("status", CoordJob.CANCELLED);
    assertThat(history.getLast().getMessage()).isEqualTo("원장이 멈춘 제작 작업을 취소");
  }

  @Test
  @DisplayName("given 방금 가져간 처리 중 작업 when cancel then 짧은 안내로 거절한다")
  void cancelFreshRunningRefused() {
    // given
    String id = queued();
    service.claim(ADMIN, id, "CLOUD", null);
    clock.plusMinutes(60);

    // when & then
    assertThatThrownBy(() -> service.cancel(ADMIN, id)).isInstanceOf(IllegalStateException.class)
        .hasMessage("기기가 처리 중인 작업이라 취소할 수 없어요. 하루 넘게 멈추면 취소할 수 있어요.");
    assertThat(store.get(id).getStatus()).isEqualTo(CoordJob.RUNNING);
  }

  @Test
  @DisplayName("given 다른 사람의 멈춘 작업 when cancel then 본인 작업만 취소할 수 있다")
  void cancelOthersStalledRefused() {
    // given
    String id = queued();
    service.claim(ADMIN, id, "CLOUD", null);
    clock.plusMinutes(25 * 60);
    var stranger = new AuthenticatedPrincipal(2L, "other", "ADMIN");

    // when & then
    assertThatThrownBy(() -> service.cancel(stranger, id)).isInstanceOf(AccessDeniedException.class);
    assertThat(store.get(id).getStatus()).isEqualTo(CoordJob.RUNNING);
  }

  @Test
  @DisplayName("given 멈춘 작업·긴 요약의 끝난 작업 when list then stalled 표시와 120자 요약")
  void listMarksStalledAndTrimsDone() {
    // given
    String stalled = queued();
    service.claim(ADMIN, stalled, "CLOUD", null);
    clock.plusMinutes(25 * 60);
    String fresh = (String) service.request(ADMIN, "c", expected("req-pc-0007")).get("jobId");
    String finished = (String) service.request(ADMIN, "c", expected("req-pc-0008")).get("jobId");
    String longSummary = "가".repeat(500);
    store.get(finished).complete(JSON.writeValueAsString(Map.of("summary", longSummary)), LocalDateTime.now(clock));

    // when
    var out = service.list(ADMIN, true, null);

    // then
    var open = (List<Map<String, Object>>) out.get("open");
    assertThat(open).filteredOn(v -> v.get("jobId").equals(stalled)).singleElement()
        .satisfies(v -> assertThat(v).containsEntry("stalled", true));
    assertThat(open).filteredOn(v -> v.get("jobId").equals(fresh)).singleElement()
        .satisfies(v -> assertThat(v).doesNotContainKey("stalled"));
    var done = (List<Map<String, Object>>) out.get("done");
    var summary = (String) ((Map<String, Object>) done.getFirst().get("result")).get("summary");
    assertThat(summary).hasSize(CoordPcTaskService.DONE_SUMMARY_MAX + 1).endsWith("…");
  }

  /** 테스트에서 시간을 앞으로 돌리는 시계. */
  static final class MutableClock extends Clock {
    private Instant now;

    MutableClock(Instant now) {
      this.now = now;
    }

    void plusMinutes(long m) {
      now = now.plusSeconds(m * 60);
    }

    @Override
    public ZoneId getZone() {
      return KstTime.ZONE;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }

  ObjectNode toeic(String requestId) {
    ObjectNode a = JSON.createObjectNode().put("requestId", requestId).put("type", "EXPECTED").put("track", "TOEIC")
        .put("exam", "Part 5·6").put("count", 30).put("pastExamRef", "공개 기출 2회분 메모").put("scopeRef", "어휘 목록 3장");
    a.putArray("ranges").add("12~45").add("72-83쪽").add("92~115");
    a.putArray("itemLabels").add("PAST_ELEMENT").add("CONCEPT");
    return a;
  }

  @Test
  @DisplayName("given 공인시험(TOEIC) 공장 요청 when request then 학교 없이 대기열에 들어가고 구분·범위 구간·자료 위치·문항 표시가 plan에 담긴다")
  void factoryRequestWithoutSchool() {
    // given & when
    Map<String, Object> out = service.request(ADMIN, "WEB", "제작 현황판", toeic("req-pc-0101"));

    // then
    CoordJob job = store.get((String) out.get("jobId"));
    var factory = JSON.readTree(job.getPlanJson()).path("factory");
    assertThat(out).containsEntry("status", CoordJob.QUEUED);
    assertThat((String) out.get("title")).isEqualTo("제작 작업 · TOEIC · Part 5·6 · 예상문제(FINAL) 30문항");
    assertThat(job.getSource()).isEqualTo("WEB");
    assertThat(factory.path("track").asText()).isEqualTo("TOEIC");
    assertThat(FactoryPlan.rangeLabel(factory.path("ranges"))).isEqualTo("12~45쪽, 72~83쪽, 92~115쪽");
    assertThat(factory.path("itemLabels").size()).isEqualTo(2);
  }

  @Test
  @DisplayName("given 학교 시험 구분(국어)인데 학교 없음·모르는 구분·겹치는 범위 when request then 거절")
  void factoryRequestValidates() {
    // given & when & then
    assertThatThrownBy(() -> service.request(ADMIN, "c", toeic("req-pc-0102").put("track", "KOREAN")))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("school");
    assertThatThrownBy(() -> service.request(ADMIN, "c", toeic("req-pc-0103").put("track", "ART")))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("track");
    ObjectNode overlap = toeic("req-pc-0104");
    overlap.putArray("ranges").add("12~45").add("40~50");
    assertThatThrownBy(() -> service.request(ADMIN, "c", overlap)).hasMessageContaining("겹칩니다");
  }

  @Test
  @DisplayName("given 공장 요청 when 제작 지시서 then 구분·범위 구간·자료 위치·문항 표시와 「새로 쓰기」 원칙, 검수 1곳·공정 6단계가 들어간다")
  void factoryBrief() {
    // given
    String id = (String) service.request(ADMIN, "c", toeic("req-pc-0105")).get("jobId");

    // when
    String md = (String) service.brief(ADMIN, id).get("briefMarkdown");
    String w = (String) service.claim(ADMIN, id, "CLOUD", "MAKER-1").get("workInstructions");

    // then
    assertThat(md).contains("과목·시험 구분: TOEIC").contains("12~45쪽, 72~83쪽, 92~115쪽").contains("공개 기출 2회분 메모")
        .contains("기출 평가 요소 기반 / 개념 연습").contains(FactoryPlan.ORIGINALITY).contains("다른 세션 1곳 검수 PASS")
        .contains("① 기출 분석").contains("⑥ 게시").doesNotContain("내신 Wiki `past_exams`");
    assertThat(w).contains("f2r_pc_task_stage").contains("최소 1회").contains(FactoryPlan.ORIGINALITY).contains("원장님이 정한 곳에 저장")
        .contains("/dashboard/factory").doesNotContain("get_final_context");
  }

  @Test
  @DisplayName("given 처리 중 작업 when 제작 세션이 단계 보고 then 상태는 그대로 두고 기록만 남는다, 대기 중·모르는 단계는 거절")
  void stageReport() {
    // given
    String id = queued();
    assertThatThrownBy(() -> service.stage(ADMIN, id, JSON.createObjectNode().put("stage", "DRAFT")))
        .isInstanceOf(IllegalStateException.class);
    service.claim(ADMIN, id, "CLOUD", "MAKER-1");

    // when
    Map<String, Object> out = service.stage(ADMIN, id, JSON.createObjectNode().put("stage", "draft").put("note", "기출 3회분 평가 요소 정리 끝"));

    // then
    assertThat(out).containsEntry("status", CoordJob.RUNNING).containsEntry("stage", "DRAFT").containsEntry("stageLabel", "변형·유사 문제 제작");
    CoordJobEvent last = history.get(history.size() - 1);
    assertThat(last.getActor()).isEqualTo(FactoryStage.STAGE_ACTOR);
    assertThat(last.getMessage()).isEqualTo("DRAFT · 기출 3회분 평가 요소 정리 끝");
    assertThatThrownBy(() -> service.stage(ADMIN, id, JSON.createObjectNode().put("stage", "PUBLISH")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("given Wiki 자동 저장을 끈 원장 when 작업을 맡기고 claim then 저장 전에 원장님 동의를 받으라고 안내한다")
  void autoSaveOffAsksBeforeWikiSave() {
    // given
    var settings = mock(CodiSettingsService.class);
    org.mockito.Mockito.when(settings.wikiAutoSave(ADMIN.userId())).thenReturn(false);
    service.setSettings(settings);
    String id = queued();

    // when
    String w = (String) service.claim(ADMIN, id, "CLOUD", "MAKER-1").get("workInstructions");

    // then
    assertThat(w).contains("원장님 동의 후 내신 Wiki 저장").contains("summary를 보여 주고 동의를 받은 뒤 저장")
        .doesNotContain("묻지 않고 바로 내신 Wiki에 저장");
  }

  @Test
  @DisplayName("given 기본(자동 저장 켜짐) 원장 when 작업을 맡기고 claim then 검수 통과 뒤 묻지 않고 Wiki에 저장하고, 게시는 따로 승인")
  void autoSaveOnSavesWithoutAsking() {
    // given
    var settings = mock(CodiSettingsService.class);
    org.mockito.Mockito.when(settings.wikiAutoSave(ADMIN.userId())).thenReturn(true);
    service.setSettings(settings);
    String id = queued();

    // when
    String w = (String) service.claim(ADMIN, id, "CLOUD", "MAKER-1").get("workInstructions");

    // then
    assertThat(w).contains("묻지 않고 바로 내신 Wiki에 저장").contains("confirm_token을 붙여 바로 다시 호출")
        .contains("게시는 원장님이 따로 승인").doesNotContain("원장님 동의 후 내신 Wiki 저장");
    assertThat(w.indexOf("AUTO-REVIEW-1")).isLessThan(w.indexOf("묻지 않고 바로 내신 Wiki에 저장"));
    assertThat(w).contains("f2r_pc_task_upload_begin", "f2r_pc_task_finish");
    assertThat(w.indexOf("save_generated_test")).isLessThan(w.indexOf("f2r_pc_task_upload_begin"));
    assertThat(w.indexOf("f2r_pc_task_upload_begin")).isLessThan(w.indexOf("f2r_pc_task_finish"));
  }

  @Test
  @DisplayName("given 검수받는 작업 when 지시서를 받음 then 검수 절차(확인 항목 다섯 개·필요한 검수 1곳)가 서버 값으로 함께 내려오고 briefHash는 그대로다")
  void briefCarriesReviewInstructions() {
    // given
    String id = queued();

    // when
    Map<String, Object> out = service.brief(ADMIN, id);

    // then
    String r = (String) out.get("reviewInstructions");
    assertThat(r).startsWith("[검수]").contains("get_final_context").contains("확인 항목 5개").contains("검수 세션 1곳").contains("f2r_pc_task_review");
    for (String c : CoordPcTaskService.REVIEW_CHECKS) assertThat(r).contains("- " + c + ": " + CoordPcTaskService.CHECK_LABEL.get(c));
    assertThat(r).contains(CoordPcTaskService.STEM_RULE);
    assertThat((String) out.get("briefMarkdown")).doesNotContain(CoordPcTaskService.STEM_RULE);
    assertThat(out.get("briefHash")).isEqualTo(CoordPcTaskService.briefHash((String) out.get("briefMarkdown")));
  }

  @Test
  @DisplayName("given 처리 중 작업 when 교차 검토를 받음 then 다른 AI 지적과 대조 안내를 돌려주고 기록에는 글 길이만 남는다, 검수 지시문에도 교차 검토 단계가 있다")
  void givenRunningTask_whenCrossReview_thenReturnsFindingsAndLogsLengthOnly() {
    // given
    String id = queued();
    service.claim(ADMIN, id, "CLOUD", "MAKER-1");
    service.setCrossReview(new FactoryCrossReview("m", "", (key, body) -> "{\"output\":[{\"content\":[{\"type\":\"output_text\",\"text\":\"27번 해설 수정\"}]}]}") {
      @Override public String review(String title, String text) { return "27번 해설 수정"; }
    });

    // when
    Map<String, Object> out = service.crossReview(ADMIN, id, "문제지 본문");

    // then
    assertThat(out).containsEntry("findings", "27번 해설 수정");
    assertThat((String) out.get("note")).contains("원문", "반영 m건");
    assertThat((String) service.brief(ADMIN, id).get("reviewInstructions")).contains("f2r_pc_task_cross_review");
  }

  @Test
  @DisplayName("given 교차 검토 연결 없음 when 교차 검토 then 검수만으로 진행하라는 오류")
  void givenNoCrossReview_whenCrossReview_thenTellsToContinueWithReviewOnly() {
    // given
    String id = queued();
    service.claim(ADMIN, id, "CLOUD", "MAKER-1");

    // when & then
    assertThatThrownBy(() -> service.crossReview(ADMIN, id, "글")).isInstanceOf(IllegalStateException.class).hasMessageContaining("검수만으로");
  }

  @Test
  @DisplayName("given 공인시험 작업·검수 없는 작업(OTHER) when 지시서를 받음 then 공인시험은 내신 Wiki 대신 지시서의 자료 위치를 읽게 하고, OTHER에는 검수 절차가 없다")
  void reviewInstructionsFollowTrackAndType() {
    // given
    String toeic = (String) service.request(ADMIN, "c", toeic("req-pc-0201")).get("jobId");
    String other = (String) service.request(ADMIN, "c", expected("req-pc-0202").put("type", "OTHER").put("instructions", "안내문")).get("jobId");

    // when & then
    assertThat((String) service.brief(ADMIN, toeic).get("reviewInstructions")).contains("기출 자료 위치").doesNotContain("get_final_context");
    assertThat(service.brief(ADMIN, other)).doesNotContainKey("reviewInstructions");
  }

  @Test
  @DisplayName("given 기기에 복사해 두는 안내 파일 when 읽기 then 검수 횟수·확인 항목 이름을 적지 않고 서버 지시문을 따르라고만 한다")
  void pcGuideHasNoHardCodedRules() throws java.io.IOException {
    // given & when
    String guide = java.nio.file.Files.readString(java.nio.file.Path.of("tools/f2r-pc/CLAUDE.md"));

    // then
    assertThat(guide).contains("workInstructions").contains("reviewInstructions").contains("서버 지시문을 따른다");
    for (String c : CoordPcTaskService.REVIEW_CHECKS) assertThat(guide).doesNotContain(c);
    assertThat(guide).doesNotContain("REVIEW-1").doesNotContain("3회").doesNotContain("세 번");
  }

  String reviewedOnce(ObjectNode request) {
    String id = (String) service.request(ADMIN, "Claude", request).get("jobId");
    service.claim(ADMIN, id, "CLOUD", "MAKER-1");
    service.review(ADMIN, id, review(id, "REVIEW-1", "PASS", true));
    return id;
  }

  @Test
  @DisplayName("given deliverTo를 적은 요청 when 다운로드 링크와 함께 완료 then 그 이메일로 요약·링크를 보내고 결과에 남긴다")
  void finishDeliversDownloadsToRequestedEmail() {
    // given
    FactoryResultMailer mailer = mock(FactoryResultMailer.class);
    service.setMailer(mailer);
    when(mailer.deliver(org.mockito.ArgumentMatchers.eq(1L), org.mockito.ArgumentMatchers.eq("teacher@example.com"),
        anyString(), org.mockito.ArgumentMatchers.contains("한글 시험지 HWPX, 인쇄용 PDF"), any()))
        .thenReturn(Map.of("emailed", true, "to", "te***@example.com"));
    String id = reviewedOnce(expected("req-pc-mail-01").put("deliverTo", " Teacher@Example.com "));
    ObjectNode finish = done();


    // when
    Map<String, Object> out = service.finish(ADMIN, id, finish);

    // then
    Map<String, Object> result = (Map<String, Object>) out.get("result");
    assertThat((List<Map<String, String>>) result.get("downloads")).anySatisfy(d -> assertThat(d).containsEntry("label", "문제지 PDF"));
    assertThat((Map<String, Object>) result.get("delivery")).containsEntry("emailed", true);
    assertThat(service.list(ADMIN, true, null).toString()).doesNotContain("teacher@example.com");
  }

  @Test
  @DisplayName("given F2R 사이트가 아닌 링크·잘못된 이메일 when 완료·요청 then 거절한다")
  void rejectsForeignLinksAndBadEmail() {
    // given
    String id = reviewedOnce(expected("req-pc-mail-02"));
    ObjectNode finish = done();
    finish.putArray("downloads").addObject().put("label", "x").put("url", "https://evil.example.com/a.pdf");

    // when & then
    assertThatThrownBy(() -> service.finish(ADMIN, id, finish)).hasMessageContaining("feel2real.co.kr");
    assertThatThrownBy(() -> service.request(ADMIN, "Claude", expected("req-pc-mail-03").put("deliverTo", "not-an-email")))
        .hasMessageContaining("deliverTo");
  }

  @Test
  @DisplayName("given 메일 기능이 없는 환경 when 완료 then 메일 없이 완료하고 링크만 남긴다")
  void finishWithoutMailerStillCompletes() {
    // given
    String id = reviewedOnce(expected("req-pc-mail-04"));
    ObjectNode finish = done();
    finish.withArray("downloads").addObject().put("url", "https://feel2real.co.kr/wiki/final/12");

    // when
    Map<String, Object> out = service.finish(ADMIN, id, finish);

    // then
    assertThat(out).containsEntry("status", CoordJob.COMPLETED);
    Map<String, Object> result = (Map<String, Object>) out.get("result");
    assertThat(result).doesNotContainKey("delivery");
    assertThat((List<Map<String, String>>) result.get("downloads")).anySatisfy(d -> assertThat(d).containsEntry("label", "파일 3"));
  }
  @Test
  void givenRequesterTypes_whenPreparingTheBrief_thenUseTheRequestedFormats() {
    for (FactoryAudience audience : FactoryAudience.values()) {
      var request = expected("formats-" + audience.name()).put("requesterType", audience.name());
      String job = (String) service.request(ADMIN, "c", request).get("jobId");
      var brief = service.brief(ADMIN, job);
      assertThat((String) brief.get("briefMarkdown")).contains(audience.instructions(), "요청자에 맞는 형식이 모두 있다");
      assertThat(audience.formats).containsExactlyElementsOf(audience == FactoryAudience.ACADEMY
          ? List.of("한글 시험지 HWPX", "인쇄용 PDF") : List.of("문제지 PDF", "정답·해설 PDF", "휴대폰용 HTML"));
    }
  }

  @Test
  void givenStudentDownloads_whenMissingAnAnswerFileOrIncludingHwpx_thenRefuseCompletion() {
    var paper = Map.of("label", "문제지 PDF", "url", "https://feel2real.co.kr/work/q.pdf");
    var answers = Map.of("label", "정답·해설 PDF", "url", "https://feel2real.co.kr/work/a.pdf");
    var mobile = Map.of("label", "휴대폰용 HTML", "url", "https://feel2real.co.kr/work/m.html");
    var hwpx = Map.of("label", "한글 시험지 HWPX", "url", "https://feel2real.co.kr/work/q.hwpx");
    assertThatThrownBy(() -> FactoryAudience.STUDENT.verifyDownloads(List.of(paper, mobile), Map.of())).hasMessageContaining("정답·해설 PDF");
    assertThatThrownBy(() -> FactoryAudience.PARENT.verifyDownloads(List.of(paper, answers, mobile, hwpx), Map.of())).hasMessageContaining("HWPX");
    FactoryAudience.STUDENT.verifyDownloads(List.of(paper, answers, mobile), Map.of());
  }

  @Test
  void givenCustomSchoolSubject_whenRequested_thenWorkerAndReviewerUseTheSameWikiSubject() {
    var request = expected("req-history-01").put("track", "OTHER").put("subject", "물리학Ⅰ");
    String id = (String) service.request(ADMIN, "c", request).get("jobId");

    var brief = service.brief(ADMIN, id);
    assertThat((String) brief.get("briefMarkdown")).contains("물리학Ⅰ", "Sonnet 5.5", "KaTeX", "SVG", "PDF에서 수식 깨짐 0");
    assertThat((String) brief.get("reviewInstructions")).contains("subject=\"물리학Ⅰ\"", "수식·그림 깨짐 없음");
    assertThatThrownBy(() -> service.request(ADMIN, "c", expected("req-empty-01").put("track", "OTHER")))
        .hasMessageContaining("과목 이름");
  }

  @Test
  void givenMathAndScience_whenWritingInstructions_thenBlindlyVerifyUsingAnotherSolution() {
    for (String track : List.of("MATH", "SCIENCE")) {
      var plan = JSON.createObjectNode().put("type", "EXPECTED");
      plan.putObject("factory").put("track", track);
      assertThat(CoordPcTaskService.workInstructions(plan, "test")).contains("정답을 가린 채 다른 풀이로 한 번 더 검산",
          "수식은 KaTeX", "SVG로 직접", "다른 회사 그림은 쓰지 않는다");
    }
  }

}
