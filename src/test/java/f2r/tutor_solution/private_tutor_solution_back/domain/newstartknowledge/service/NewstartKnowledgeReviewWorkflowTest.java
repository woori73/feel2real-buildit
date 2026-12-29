package f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.dto.NewstartKnowledgeItemCreateRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.dto.NewstartKnowledgeItemUpdateRequest;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.dto.NewstartReviewDetailResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.dto.NewstartReviewWarning;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeStatusLog;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartKnowledgeItemRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartKnowledgeRelationRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartKnowledgeStatusLogRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ADMIN Review Workflow 단위 테스트 (DB 없이 Mockito 기반).
 *
 * <p>검증 원칙:
 * <ul>
 *   <li>신규 Knowledge = DRAFT (자동 ACTIVE 금지)</li>
 *   <li>DRAFT → ACTIVE 직행 금지 (changeStatus 가드 + update 우회 금지)</li>
 *   <li>ACTIVE 전환은 명시적 승인 API만 허용</li>
 *   <li>경고 항목은 확인(confirmed) 없이 승인 불가 (HTTP 409 대상 예외)</li>
 *   <li>승인/보관에는 사유 필수, 상태 변경은 항상 이력(provenance)에 기록</li>
 *   <li>OFFICIAL/CASE/EBOOK 모두 동일 workflow로 승인 가능 (출처 등급차별 없음)</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("부실차주 Wiki ADMIN 검토/승인 Workflow")
class NewstartKnowledgeReviewWorkflowTest {

    @Mock
    private NewstartKnowledgeItemRepository knowledgeRepository;
    @Mock
    private NewstartKnowledgeRelationRepository relationRepository;
    @Mock
    private NewstartKnowledgeStatusLogRepository statusLogRepository;

    private NewstartKnowledgeService service;

    @BeforeEach
    void setUp() {
        service = new NewstartKnowledgeService(knowledgeRepository, relationRepository, statusLogRepository,
                new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules());
    }

    private NewstartKnowledgeItem item(Long id, NewstartKnowledgeItem.KnowledgeStatus status) {
        return item(id, status, NewstartKnowledgeItem.SourceType.OFFICIAL_CURRENT);
    }

    private NewstartKnowledgeItem item(Long id,
                                       NewstartKnowledgeItem.KnowledgeStatus status,
                                       NewstartKnowledgeItem.SourceType sourceType) {
        return NewstartKnowledgeItem.builder()
                .knowledgeId(id)
                .sourceType(sourceType)
                .category("부실차주신청")
                .title("테스트 지식")
                .summary("요약")
                .content("본문")
                .authority("새출발기금")
                .tags("신청,자격")
                .sourceUrl("https://www.newstartfund.or.kr/guide")
                .status(status)
                .confidence("HIGH")
                .build();
    }

    private void stubFind(NewstartKnowledgeItem item) {
        when(knowledgeRepository.findById(item.getKnowledgeId())).thenReturn(Optional.of(item));
    }

    private void stubSave() {
        when(knowledgeRepository.save(any(NewstartKnowledgeItem.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        stubLogSave();
    }

    private void stubLogSave() {
        when(statusLogRepository.save(any(NewstartKnowledgeStatusLog.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    @DisplayName("신규 생성은 항상 DRAFT이다")
    void createAlwaysDraft() {
        when(knowledgeRepository.save(any(NewstartKnowledgeItem.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        NewstartKnowledgeItemCreateRequest req = NewstartKnowledgeItemCreateRequest.builder()
                .sourceType("OFFICIAL_CURRENT")
                .category("부실차주신청")
                .title("신규 지식")
                .build();

        assertThat(service.create(req, "admin").getStatus()).isEqualTo("DRAFT");
    }

    @Test
    @DisplayName("DRAFT에서 ACTIVE로 직행할 수 없다")
    void draftToActiveForbidden() {
        NewstartKnowledgeItem draft = item(1L, NewstartKnowledgeItem.KnowledgeStatus.DRAFT);
        stubFind(draft);

        assertThatThrownBy(() -> service.changeStatus(1L, "ACTIVE", "admin", "사유"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(draft.getStatus()).isEqualTo(NewstartKnowledgeItem.KnowledgeStatus.DRAFT);
    }

    @Test
    @DisplayName("DRAFT에서 REVIEW로는 전이할 수 있다")
    void draftToReviewAllowed() {
        NewstartKnowledgeItem draft = item(1L, NewstartKnowledgeItem.KnowledgeStatus.DRAFT);
        stubFind(draft);
        stubSave();

        service.changeStatus(1L, "REVIEW", "admin", "검토 요청");

        assertThat(draft.getStatus()).isEqualTo(NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
        ArgumentCaptor<NewstartKnowledgeStatusLog> log = ArgumentCaptor.forClass(NewstartKnowledgeStatusLog.class);
        verify(statusLogRepository).save(log.capture());
        assertThat(log.getValue().getFromStatus()).isEqualTo("DRAFT");
        assertThat(log.getValue().getToStatus()).isEqualTo("REVIEW");
    }

    @Test
    @DisplayName("경고 없는 REVIEW는 사유만으로 승인된다")
    void approveCleanReview() {
        NewstartKnowledgeItem review = item(2L, NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
        stubFind(review);
        stubSave();

        assertThat(service.approveReview(2L, "admin", "공식 현행 확인", false).getStatus()).isEqualTo("ACTIVE");
        assertThat(review.getStatus()).isEqualTo(NewstartKnowledgeItem.KnowledgeStatus.ACTIVE);
    }

    @Test
    @DisplayName("경고 있는 REVIEW는 확인 없이 승인할 수 없다 (409 대상 예외)")
    void approveWarnedReviewRequiresConfirmation() {
        NewstartKnowledgeItem review = item(3L, NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
        review.setSourceUrl(null); // MISSING_SOURCE 경고 유발
        stubFind(review);

        assertThatThrownBy(() -> service.approveReview(3L, "admin", "승인 시도", false))
                .isInstanceOf(NewstartKnowledgeService.ReviewConfirmationRequiredException.class)
                .satisfies(e -> assertThat(
                        ((NewstartKnowledgeService.ReviewConfirmationRequiredException) e).getWarnings())
                        .extracting(NewstartReviewWarning::getCode)
                        .contains("MISSING_SOURCE"));
        assertThat(review.getStatus()).isEqualTo(NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
    }

    @Test
    @DisplayName("경고 있는 REVIEW도 명시적 확인과 사유가 있으면 승인된다")
    void approveWarnedReviewWithConfirmation() {
        NewstartKnowledgeItem review = item(4L, NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
        review.setSourceUrl(null);
        stubFind(review);
        stubSave();

        assertThat(service.approveReview(4L, "admin", "원문 별도 확인 후 승인", true).getStatus())
                .isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("승인에는 사유가 필수이다")
    void approveRequiresReason() {
        NewstartKnowledgeItem review = item(5L, NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
        stubFind(review);

        assertThatThrownBy(() -> service.approveReview(5L, "admin", " ", true))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("REVIEW가 아니면 승인할 수 없다")
    void approveOnlyFromReview() {
        NewstartKnowledgeItem draft = item(6L, NewstartKnowledgeItem.KnowledgeStatus.DRAFT);
        stubFind(draft);

        assertThatThrownBy(() -> service.approveReview(6L, "admin", "사유", true))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("일반 수정으로는 ACTIVE로 바꿀 수 없다")
    void updateCannotActivateDirectly() {
        NewstartKnowledgeItem review = item(7L, NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
        stubFind(review);

        NewstartKnowledgeItemUpdateRequest req = new NewstartKnowledgeItemUpdateRequest();
        req.setStatus("ACTIVE");

        assertThatThrownBy(() -> service.update(7L, req, "admin"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("REVIEW 유지는 상태를 바꾸지 않고 이력만 남긴다")
    void keepReview() {
        NewstartKnowledgeItem review = item(8L, NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
        stubFind(review);
        stubLogSave();

        assertThat(service.keepReview(8L, "admin", "근거 보강 대기").getStatus()).isEqualTo("REVIEW");
        ArgumentCaptor<NewstartKnowledgeStatusLog> log = ArgumentCaptor.forClass(NewstartKnowledgeStatusLog.class);
        verify(statusLogRepository).save(log.capture());
        assertThat(log.getValue().getFromStatus()).isEqualTo("REVIEW");
        assertThat(log.getValue().getToStatus()).isEqualTo("REVIEW");
    }

    @Test
    @DisplayName("REVIEW는 사유와 함께 ARCHIVED 처리할 수 있다")
    void archiveReview() {
        NewstartKnowledgeItem review = item(9L, NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
        stubFind(review);
        stubSave();

        assertThat(service.archiveReview(9L, "admin", "공식 폐지 확인").getStatus()).isEqualTo("ARCHIVED");
    }

    @Test
    @DisplayName("ACTIVE도 사유와 함께 ARCHIVED 처리할 수 있다 (DELETE → ARCHIVED 경로)")
    void archiveActiveItem() {
        NewstartKnowledgeItem active = item(14L, NewstartKnowledgeItem.KnowledgeStatus.ACTIVE);
        stubFind(active);
        stubSave();

        assertThat(service.archiveReview(14L, "admin", "ADMIN 삭제 요청").getStatus())
                .isEqualTo("ARCHIVED");
        ArgumentCaptor<NewstartKnowledgeStatusLog> log = ArgumentCaptor.forClass(NewstartKnowledgeStatusLog.class);
        verify(statusLogRepository).save(log.capture());
        assertThat(log.getValue().getFromStatus()).isEqualTo("ACTIVE");
        assertThat(log.getValue().getToStatus()).isEqualTo("ARCHIVED");
    }

    @Test
    @DisplayName("보관에는 사유가 필수이다")
    void archiveRequiresReason() {
        NewstartKnowledgeItem review = item(10L, NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
        stubFind(review);

        assertThatThrownBy(() -> service.archiveReview(10L, "admin", null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("상세 조회는 경고와 이력을 함께 반환한다")
    void reviewDetailContainsWarningsAndHistory() {
        NewstartKnowledgeItem review = item(11L, NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
        review.setSourceType(NewstartKnowledgeItem.SourceType.OFFICIAL_HISTORICAL);
        review.setTags("CONFLICT,10일,31일");
        when(knowledgeRepository.findById(11L)).thenReturn(Optional.of(review));
        when(statusLogRepository.findByKnowledgeIdOrderByCreatedAtDesc(11L)).thenReturn(List.of());

        NewstartReviewDetailResponse detail = service.getReviewDetail(11L);

        assertThat(detail.getWarnings()).extracting(NewstartReviewWarning::getCode)
                .contains("CONFLICT_RISK", "HISTORICAL");
        assertThat(detail.getHistory()).isNotNull();
        assertThat(detail.getItem().getSourceUrl()).isNotBlank();
    }

    @Test
    @DisplayName("CASE 기반 DERIVED_RULE과 authority 불명확에 경고한다")
    void warningsForCaseDerivedAndAuthority() {
        NewstartKnowledgeItem derived = item(12L, NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
        derived.setSourceType(NewstartKnowledgeItem.SourceType.DERIVED_RULE);
        derived.setRelatedCaseIds("5700");
        derived.setAuthority(" ");

        assertThat(service.computeWarnings(derived)).extracting(NewstartReviewWarning::getCode)
                .contains("CASE_DERIVED", "UNCLEAR_AUTHORITY");
    }

    @Test
    @DisplayName("UNKNOWN 표기에 경고한다")
    void warningsForUnknown() {
        NewstartKnowledgeItem unknown = item(13L, NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
        unknown.setContent("적용대상 UNKNOWN, 근거 미확인");
        unknown.setConfidence("LOW");

        assertThat(service.computeWarnings(unknown)).extracting(NewstartReviewWarning::getCode)
                .contains("UNKNOWN_RISK");
    }

    @Test
    @DisplayName("OFFICIAL REVIEW는 경고 없이 승인된다")
    void approveOfficialReview() {
        NewstartKnowledgeItem review =
                item(20L, NewstartKnowledgeItem.KnowledgeStatus.REVIEW,
                        NewstartKnowledgeItem.SourceType.OFFICIAL_CURRENT);
        stubFind(review);
        stubSave();

        assertThat(service.computeWarnings(review)).isEmpty();
        assertThat(service.approveReview(20L, "admin", "공식 현행 기준 확인", false).getStatus())
                .isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("CASE REVIEW도 OFFICIAL과 동일한 workflow로 승인된다 (등급차별 없음)")
    void approveCaseReview() {
        NewstartKnowledgeItem review =
                item(21L, NewstartKnowledgeItem.KnowledgeStatus.REVIEW,
                        NewstartKnowledgeItem.SourceType.CASE);
        review.setAuthority("카페 실제 차주");
        review.setSourceUrl("https://cafe.naver.com/newhopero/5700");
        stubFind(review);
        stubSave();

        // CASE라는 이유만으로 경고가 생기지 않는다.
        assertThat(service.computeWarnings(review)).isEmpty();
        assertThat(service.approveReview(21L, "admin", "실제 적용 결과 확인", false).getStatus())
                .isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("EBOOK REVIEW도 OFFICIAL과 동일한 workflow로 승인된다 (등급차별 없음)")
    void approveEbookReview() {
        NewstartKnowledgeItem review =
                item(22L, NewstartKnowledgeItem.KnowledgeStatus.REVIEW,
                        NewstartKnowledgeItem.SourceType.EBOOK);
        review.setAuthority("운영자 전자책");
        review.setSourceUrl("https://feel2real.co.kr/newstart/ebook/1");
        stubFind(review);
        stubSave();

        assertThat(service.computeWarnings(review)).isEmpty();
        assertThat(service.approveReview(22L, "admin", "실무 해설 확인", false).getStatus())
                .isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("CONFLICT_REVIEW 태그는 승인 차단이 아니라 확인 대상 경고이다")
    void conflictReviewIsWarningNotRejection() {
        NewstartKnowledgeItem review =
                item(23L, NewstartKnowledgeItem.KnowledgeStatus.REVIEW,
                        NewstartKnowledgeItem.SourceType.OFFICIAL_CURRENT);
        review.setTags("CONFLICT_REVIEW,10일,31일");
        stubFind(review);
        stubSave();

        // confirmed=false → 승인 거부(409 대상), 원자료 삭제·수정 없음.
        assertThatThrownBy(() -> service.approveReview(23L, "admin", "승인 시도", false))
                .isInstanceOf(NewstartKnowledgeService.ReviewConfirmationRequiredException.class);
        assertThat(review.getStatus()).isEqualTo(NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
        assertThat(review.getTags()).contains("CONFLICT_REVIEW");

        // confirmed=true → 관리자 명시 승인, 태그는 그대로 보존된다.
        assertThat(service.approveReview(23L, "admin", "충돌 범위 확인 후 승인", true).getStatus())
                .isEqualTo("ACTIVE");
        assertThat(review.getTags()).contains("CONFLICT_REVIEW");
    }

    @Test
    @DisplayName("신복위 수집본: 원문 열람 사례 자동 승인, 미열람 후보는 DRAFT, 원문 보존")
    void collectionActivatesOnlyReviewedCase() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var reviewed = mapper.readTree("""
            {"record_id":"NAVER_CCRS5500_123456","article_id":"123456",
             "source_url":"https://cafe.naver.com/f-e/cafes/27453843/articles/123456",
             "published_date":"2026-12-24","title":"영업 기간 문의",
             "review_level":"BODY_AND_RELEVANT_COMMENTS_READ",
             "reviewed_detail":{"case_summary":"회원이 영업기간을 질문함",
              "discussion_summary":"회원 의견","outcome":"결과 미확인",
              "interpretation":"개별 사례이며 공식 규정 아님","evidence":"본문 및 댓글 열람"},
             "matched_queries":["부실차주"],"topic_tags_auto":["사업영위_자격심사"]}
            """);
        var candidate = mapper.readTree("""
            {"record_id":"NAVER_CCRS5500_123457","article_id":"123457",
             "source_url":"https://cafe.naver.com/f-e/cafes/27453843/articles/123457",
             "published_date":"2026-12-24","title":"신규대출 문의",
             "review_level":"SEARCH_PREVIEW_ONLY",
             "search_preview":"본문 미확인 내용, 저장하지 말 것"}
            """);
        var items = new java.util.ArrayList<NewstartKnowledgeItem>();
        when(knowledgeRepository.save(any(NewstartKnowledgeItem.class))).thenAnswer(inv -> {
            NewstartKnowledgeItem k = inv.getArgument(0);
            if (k.getKnowledgeId() == null) {
                k.setKnowledgeId((long) items.size() + 1);
                items.add(k);
            }
            return k;
        });
        stubLogSave();

        var result = service.importCafeCollection(List.of(reviewed, candidate), "admin", false, true);
        assertThat(result.active()).isEqualTo(1);
        assertThat(result.drafts()).isEqualTo(1);
        assertThat(result.errors()).isEmpty();
        assertThat(items.get(0).getStatus()).isEqualTo(NewstartKnowledgeItem.KnowledgeStatus.ACTIVE);
        assertThat(items.get(0).getSourceType()).isEqualTo(NewstartKnowledgeItem.SourceType.CAFE_ARTICLE);
        assertThat(items.get(0).getContent()).contains("결과 미확인", "공식 확정 규정 아님");
        assertThat(items.get(1).getStatus()).isEqualTo(NewstartKnowledgeItem.KnowledgeStatus.DRAFT);
        assertThat(items.get(1).getTags()).contains("SEARCH_REFERENCE_ONLY");
        assertThat(items.get(1).getContent()).doesNotContain("저장하지 말 것");
        verify(statusLogRepository, org.mockito.Mockito.times(2)).save(any(NewstartKnowledgeStatusLog.class));
    }

    @Test
    @DisplayName("수집본 dry-run은 DB 저장 없이 중복과 잘못된 출처를 판정")
    void collectionDryRunDoesNotWrite() throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var candidate = mapper.readTree("""
             {"record_id":"NAVER_CCRS5500_123457","article_id":"123457",
             "source_url":"https://cafe.naver.com/f-e/cafes/27453843/articles/123457",
             "published_date":"2026-12-24","title":"신규대출 문의","review_level":"TITLE_ONLY"}
             """);
        var wrong = mapper.readTree("""
             {"record_id":"NAVER_CCRS5500_123459","article_id":"123459",
             "source_url":"https://cafe.naver.com/f-e/cafes/111111/articles/123459",
             "published_date":"2026-12-24","title":"다른 카페","review_level":"TITLE_ONLY"}
             """);
        var result = service.importCafeCollection(List.of(candidate, candidate, wrong), "admin", true, true);
        assertThat(result.drafts()).isEqualTo(1);
        assertThat(result.skipped()).isEqualTo(1);
        assertThat(result.errors()).hasSize(1);
        verify(knowledgeRepository, org.mockito.Mockito.never()).save(any(NewstartKnowledgeItem.class));
        verify(statusLogRepository, org.mockito.Mockito.never()).save(any(NewstartKnowledgeStatusLog.class));
    }

    @Test
    @DisplayName("일괄 승인은 경고 있는 REVIEW를 보류하고 출처 확인된 자료만 승인")
    void bulkReviewRetainsWarnings() {
        var clean = item(100L, NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
        var unknown = item(101L, NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
        unknown.setContent("결과 미확인");
        when(knowledgeRepository.findByStatus(
                org.mockito.ArgumentMatchers.eq(NewstartKnowledgeItem.KnowledgeStatus.REVIEW),
                any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(clean, unknown)));
        stubSave();
        var report = service.approveCleanReviews("admin", "일괄 승인");
        assertThat(report.approved()).containsExactly(100L);
        assertThat(report.held()).containsExactly(101L);
        assertThat(clean.getStatus()).isEqualTo(NewstartKnowledgeItem.KnowledgeStatus.ACTIVE);
        assertThat(unknown.getStatus()).isEqualTo(NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
    }

    @Test
    @DisplayName("본문과 출처가 있는 자료는 넣는 즉시 승인되고 경고는 이력에 남는다")
    void collectedKnowledgeIsApprovedAtOnce() {
        // given
        stubSave();
        var req = NewstartKnowledgeItemCreateRequest.builder().sourceType("CAFE_ARTICLE").category("감면율")
                .title("임시안 사례").content("회원 사례. 결과 미확인").authority("카페 회원")
                .sourceUrl("https://cafe.naver.com/example/1").build();
        // when
        var saved = service.create(req, "admin");
        // then
        assertThat(saved.getStatus()).isEqualTo("ACTIVE");
        var log = org.mockito.ArgumentCaptor.forClass(NewstartKnowledgeStatusLog.class);
        verify(statusLogRepository, org.mockito.Mockito.times(2)).save(log.capture());
        assertThat(log.getValue().getChangeReason()).contains("자동 승인", "UNKNOWN_RISK");
    }

    @Test
    @DisplayName("출처 주소가 없어도 본문이 있으면 넣는 즉시 승인된다")
    void knowledgeWithoutSourceUrlIsApprovedAtOnce() {
        // given
        stubSave();
        var req = NewstartKnowledgeItemCreateRequest.builder().sourceType("OPERATOR_KNOWLEDGE").category("감면율")
                .title("운영자 경험").content("상담하며 확인한 내용").build();
        // when, then
        assertThat(service.create(req, "admin").getStatus()).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("제목만 모은 목록은 상담 근거로 승인하지 않는다")
    void titleOnlyIndexStaysDraft() {
        // given
        when(knowledgeRepository.save(any(NewstartKnowledgeItem.class))).thenAnswer(inv -> inv.getArgument(0));
        var req = NewstartKnowledgeItemCreateRequest.builder().sourceType("CAFE_ARTICLE").category("부실차주신청")
                .title("조사후보 색인").content("본문 및 댓글 미열람. 제목 목록")
                .sourceUrl("https://cafe.naver.com/example").build();
        // when, then
        assertThat(service.create(req, "admin").getStatus()).isEqualTo("DRAFT");
    }

    @Test
    @DisplayName("수집본: 자료끼리 다르다는 표시가 있어도 본문을 읽은 사례는 승인한다")
    void collectionWithConflictMarkIsApproved() throws Exception {
        // given
        var row = new com.fasterxml.jackson.databind.ObjectMapper().readTree("""
            {"record_id":"NAVER_CCRS5500_123456","article_id":"123456",
             "source_url":"https://cafe.naver.com/f-e/cafes/27453843/articles/123456",
             "published_date":"2026-12-24","title":"신규대출 문의",
             "review_level":"BODY_AND_RELEVANT_COMMENTS_READ",
             "reviewed_detail":{"case_summary":"신규대출 비중 질문","outcome":"결과 미확인",
              "interpretation":"다른 답변과 충돌","evidence":"본문 및 댓글 열람"}}
            """);
        // when
        var report = service.importCafeCollection(List.of(row), "admin", true, true);
        // then
        assertThat(report.active()).isEqualTo(1);
        assertThat(report.review()).isZero();
    }
}
