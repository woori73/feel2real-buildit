package f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.service;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.dto.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeStatusLog;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartKnowledgeItemRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartKnowledgeRelationRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartKnowledgeStatusLogRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Join;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import com.fasterxml.jackson.core.JsonEncoding;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NewstartKnowledgeService {

    private final NewstartKnowledgeItemRepository knowledgeRepository;
    private final NewstartKnowledgeRelationRepository relationRepository;
    private final NewstartKnowledgeStatusLogRepository statusLogRepository;
    private final ObjectMapper objectMapper;

    public Page<NewstartKnowledgeItemResponse> search(
            String q,
            String sourceType,
            String category,
            String status,
            Integer page,
            Integer size,
            String sort) {

        Pageable pageable = buildPageable(page, size, sort);
        Specification<NewstartKnowledgeItem> spec = buildSpec(q, sourceType, category, status);
        Page<NewstartKnowledgeItem> result = knowledgeRepository.findAll(buildSpec(q, sourceType, category, status), buildPageable(page, size, sort));

        return result.map(this::toResponse);
    }

    public List<NewstartKnowledgeItemResponse> findAllActive() {
        return knowledgeRepository.findAllActive().stream()
                .map(this::toResponse)
                .toList();
    }

    public List<NewstartKnowledgeItemResponse> findBySourceType(String sourceType) {
        return knowledgeRepository.findBySourceType(NewstartKnowledgeItem.SourceType.valueOf(sourceType)).stream()
                .map(this::toResponse)
                .toList();
    }

    public List<NewstartKnowledgeItemResponse> findByCategory(String category) {
        return knowledgeRepository.findByCategory(category).stream()
                .map(this::toResponse)
                .toList();
    }

    public Optional<NewstartKnowledgeItemResponse> findById(Long id) {
        return knowledgeRepository.findById(id).map(this::toResponse);
    }

    public List<NewstartKnowledgeItemResponse> findRelatedCases(Long knowledgeId) {
        // TODO: implement relation-based case finding
        return List.of();
    }

    public List<NewstartKnowledgeItemResponse> findRelatedRules(Long knowledgeId) {
        // TODO: implement relation-based rule finding
        return List.of();
    }

    public NewstartKnowledgeStatsResponse getStats() {
        return NewstartKnowledgeStatsResponse.builder()
                .totalKnowledge(knowledgeRepository.count())
                .draftCount(knowledgeRepository.countByStatus(NewstartKnowledgeItem.KnowledgeStatus.DRAFT))
                .reviewCount(knowledgeRepository.countByStatus(NewstartKnowledgeItem.KnowledgeStatus.REVIEW))
                .activeCount(knowledgeRepository.countByStatus(NewstartKnowledgeItem.KnowledgeStatus.ACTIVE))
                .archivedCount(knowledgeRepository.countByStatus(NewstartKnowledgeItem.KnowledgeStatus.ARCHIVED))
                .officialCurrentCount(knowledgeRepository.countBySourceType(NewstartKnowledgeItem.SourceType.OFFICIAL_CURRENT))
                .officialHistoricalCount(knowledgeRepository.countBySourceType(NewstartKnowledgeItem.SourceType.OFFICIAL_HISTORICAL))
                .auditCount(knowledgeRepository.countBySourceType(NewstartKnowledgeItem.SourceType.AUDIT))
                .ebookCount(knowledgeRepository.countBySourceType(NewstartKnowledgeItem.SourceType.EBOOK))
                .cafeArticleCount(knowledgeRepository.countBySourceType(NewstartKnowledgeItem.SourceType.CAFE_ARTICLE))
                .cafeCommentCount(knowledgeRepository.countBySourceType(NewstartKnowledgeItem.SourceType.CAFE_COMMENT))
                .caseCount(knowledgeRepository.countBySourceType(NewstartKnowledgeItem.SourceType.CASE))
                .operatorKnowledgeCount(knowledgeRepository.countBySourceType(NewstartKnowledgeItem.SourceType.OPERATOR_KNOWLEDGE))
                .derivedRuleCount(knowledgeRepository.countBySourceType(NewstartKnowledgeItem.SourceType.DERIVED_RULE))
                .build();
    }

    @Transactional
    public NewstartKnowledgeItemResponse create(NewstartKnowledgeItemCreateRequest req, String actor) {
        NewstartKnowledgeItem item = NewstartKnowledgeItem.builder()
                .sourceType(NewstartKnowledgeItem.SourceType.valueOf(req.getSourceType()))
                .category(req.getCategory())
                .title(req.getTitle())
                .summary(req.getSummary())
                .content(req.getContent())
                .authority(req.getAuthority())
                .tags(req.getTags())
                .sourceUrl(req.getSourceUrl())
                .sourceDate(parseDate(req.getSourceDate()))
                .effectiveFrom(parseDate(req.getEffectiveFrom()))
                .effectiveTo(parseDate(req.getEffectiveTo()))
                .version(1)
                .status(NewstartKnowledgeItem.KnowledgeStatus.DRAFT)
                .confidence(req.getConfidence())
                .relatedCaseIds(req.getRelatedCaseIds())
                .relatedRuleIds(req.getRelatedRuleIds())
                .createdBy(actor)
                .updatedBy(actor)
                .build();

        item = knowledgeRepository.save(item);
        if (readyForUse(item)) {
            applyStatus(item, NewstartKnowledgeItem.KnowledgeStatus.REVIEW, actor, "본문과 출처가 있는 자료");
            applyStatus(item, NewstartKnowledgeItem.KnowledgeStatus.ACTIVE, actor, autoReason(item));
        }
        return toResponse(item);
    }

    /** 운영자 확정(2026-12-28): 운영자와 AI가 함께 수집한 자료는 자동 승인. 본문이나 출처가 없거나 제목만 모은 목록은 승인할 내용이 없어 DRAFT로 둔다. */
    private static boolean readyForUse(NewstartKnowledgeItem item) {
        String content = nullToEmpty(item.getContent());
        return !content.isBlank() && !nullToEmpty(item.getSourceUrl()).isBlank()
                && !content.contains("본문 및 댓글 미열람") && !nullToEmpty(item.getTags()).contains("본문미열람")
                && !nullToEmpty(item.getTags()).contains("SEARCH_REFERENCE_ONLY");
    }

    /** 경고는 승인을 막지 않고 승인 이력에 남긴다. */
    private String autoReason(NewstartKnowledgeItem item) {
        String warnings = computeWarnings(item).stream().map(NewstartReviewWarning::getCode)
                .collect(java.util.stream.Collectors.joining(", "));
        return "운영자와 AI가 함께 수집한 자료 자동 승인" + (warnings.isEmpty() ? "" : " (경고: " + warnings + ")");
    }

    /**
     * 관리자 전용 신복위 카페 수집본 적재. 원문 검토 완료 행만 사례 자료로 자동 승인한다.
     * 검색 미리보기/제목만 읽은 행은 검색용 DRAFT로 적재하며 상담 근거/회원 피드에 노출하지 않는다.
     * 원문의 공식성 또는 채무조정 결과를 이 경로에서 승인하는 것은 아니다.
     */
    @Transactional
    public CafeCollectionReport importCafeCollection(List<com.fasterxml.jackson.databind.JsonNode> rows,
                                                      String actor, boolean dryRun, boolean autoApprove) {
        if (rows == null || rows.isEmpty() || rows.size() > 200) {
            throw new IllegalArgumentException("수집본 요청은 1~200행이어야 합니다.");
        }
        int active = 0, drafts = 0, review = 0, skipped = 0;
        List<String> errors = new ArrayList<>();
        Set<String> batchKeys = new java.util.HashSet<>();
        for (com.fasterxml.jackson.databind.JsonNode row : rows) {
            if (row == null || !row.isObject()) {
                errors.add("JSON 객체가 아닌 수집 행");
                continue;
            }
            String articleId = collectionText(row, "article_id", 20);
            String key = "NAVER_CCRS5500_" + articleId;
            String sourceUrl = collectionText(row, "source_url", 500);
            String date = collectionText(row, "published_date", 10);
            String title = collectionText(row, "title", 170);
            if (!articleId.matches("[0-9]{1,18}")
                    || !key.equals(collectionText(row, "record_id", 100))
                    || !sourceUrl.matches("https://cafe\\.naver\\.com/(?:f-e|ca-fe)/cafes/27453843/articles/" + articleId)
                    || title.isBlank() || date.isBlank()) {
                errors.add("잘못된 신복위 카페 출처 / ID: " + articleId);
                continue;
            }
            LocalDate sourceDate;
            try {
                sourceDate = LocalDate.parse(date);
            } catch (java.time.format.DateTimeParseException e) {
                errors.add("잘못된 게시일: " + articleId);
                continue;
            }
            if (!batchKeys.add(key)) {
                skipped++;
                continue;
            }

            com.fasterxml.jackson.databind.JsonNode detail = row.path("reviewed_detail");
            String level = collectionText(row, "review_level", 60);
            boolean bodyReviewed = "BODY_AND_RELEVANT_COMMENTS_READ".equals(level)
                    && detail.isObject()
                    && !collectionText(detail, "case_summary", 6000).isBlank()
                    && !collectionText(detail, "evidence", 2000).isBlank()
                    && !collectionText(detail, "interpretation", 6000).isBlank();
            if ("BODY_AND_RELEVANT_COMMENTS_READ".equals(level) && !bodyReviewed) {
                errors.add("본문 검토 표시와 근거 불일치: " + articleId);
                continue;
            }

            List<String> sourceVariants = List.of(sourceUrl,
                    "https://cafe.naver.com/f-e/cafes/27453843/articles/" + articleId,
                    "https://cafe.naver.com/ca-fe/cafes/27453843/articles/" + articleId,
                    "https://cafe.naver.com/ccrs5500/" + articleId);
            Optional<NewstartKnowledgeItem> existing = knowledgeRepository.findByDedupKey(key);
            if (existing.isEmpty()) existing = knowledgeRepository.findFirstBySourceUrlIn(sourceVariants);
            NewstartKnowledgeItem previous = existing.orElse(null);
            // 행 키가 같거나 이번 수집 전용 제목 표기인 비활성 수집본만 본문 보완 허용.
            // 운영자가 작성한 기존 지식/ACTIVE/ARCHIVED는 변경하지 않는다.
            boolean canUpgrade = previous != null && bodyReviewed
                    && (previous.getStatus() == NewstartKnowledgeItem.KnowledgeStatus.DRAFT
                        || previous.getStatus() == NewstartKnowledgeItem.KnowledgeStatus.REVIEW)
                    && previous.getSourceType() == NewstartKnowledgeItem.SourceType.CAFE_ARTICLE
                    && (key.equals(previous.getDedupKey())
                        || (previous.getTitle() != null
                            && previous.getTitle().startsWith("[신복위카페 ")
                            && previous.getTitle().contains("본문검토 #" + articleId + "]")));
            if (previous != null && !canUpgrade) {
                skipped++;
                continue;
            }

            String category = collectionCategory(row);
            String categoryTags = collectionArray(row.path("topic_tags_auto"), 30);
            String queryTags = collectionArray(row.path("matched_queries"), 10);
            String tags = "신복위카페,수집자료," + (bodyReviewed ? "본문검토,회원사례," : "SEARCH_REFERENCE_ONLY,본문미열람,")
                    + queryTags + "," + categoryTags;
            String summary = bodyReviewed
                    ? collectionText(detail, "case_summary", 6000) + " / 결과: " + collectionText(detail, "outcome", 2000)
                    : "검색목록에서 확인한 게시글 위치입니다. 본문 및 댓글 미열람; 사실 또는 심사 결과의 근거로 사용할 수 없습니다.";
            String content = "record_id: " + key + "\n게시일: " + sourceDate + "\n원문: " + sourceUrl
                    + "\n근거 수준: " + (bodyReviewed ? "본문 및 관련 댓글 열람; 회원 진술/스탭 답변, 공식 확정 규정 아님" : "검색목록/제목 확인만")
                    + "\n";
            if (bodyReviewed) {
                content += "\n쟁점: " + collectionText(detail, "issue", 2000)
                        + "\n사례: " + collectionText(detail, "case_summary", 6000)
                        + "\n토론·댓글: " + collectionText(detail, "discussion_summary", 6000)
                        + "\n결과: " + collectionText(detail, "outcome", 2000)
                        + "\n해석·한계: " + collectionText(detail, "interpretation", 6000)
                        + "\n근거: " + collectionText(detail, "evidence", 2000)
                        + "\n회원 개인경험과 기관의 확정 판단을 구분하며, 결과 미확인은 승인 사례로 표현하지 않습니다.";
            } else {
                content += "\n원문 제목: " + title + "\n조사 후보로 검색 가능. 미리보기 원문은 저장·인용하지 않습니다.";
            }

            NewstartKnowledgeItem item = NewstartKnowledgeItem.builder()
                    .sourceType(NewstartKnowledgeItem.SourceType.CAFE_ARTICLE)
                    .category(category).title("[신복위카페 " + sourceDate + " " + (bodyReviewed ? "본문검토" : "조사후보") + " #" + articleId + "] " + title)
                    .summary(summary).content(content)
                    .authority("신복위 공식카페 회원·댓글(비공식 사례)")
                    .tags(tags).sourceUrl(sourceUrl).sourceDate(sourceDate).dedupKey(key)
                    .confidence(bodyReviewed && "STAFF_RESPONSE_PRE_CHANGE_DIRECTLY_OBSERVED".equals(collectionText(row, "confidence", 100))
                            ? "MEDIUM" : "LOW")
                    .status(NewstartKnowledgeItem.KnowledgeStatus.DRAFT)
                    .createdBy(actor).updatedBy(actor).build();
            if (item.getTitle().length() > 200) item.setTitle(item.getTitle().substring(0, 200));
            // 경고 표시는 자료와 승인 이력에 남기고 승인은 막지 않는다(운영자 확정 2026-12-28).
            boolean activate = bodyReviewed && autoApprove;
            if (activate) active++; else if (bodyReviewed) review++; else drafts++;
            if (dryRun) continue;

            if (canUpgrade) {
                previous.setDedupKey(key);
                previous.setTitle(item.getTitle());
                previous.setCategory(category);
                previous.setSummary(summary);
                previous.setContent(content);
                previous.setTags(tags);
                previous.setAuthority(item.getAuthority());
                previous.setSourceUrl(sourceUrl);
                previous.setSourceDate(sourceDate);
                previous.setConfidence(item.getConfidence());
                previous.setUpdatedBy(actor);
                item = knowledgeRepository.save(previous);
            } else {
                item = knowledgeRepository.save(item);
            }
            if (bodyReviewed && item.getStatus() == NewstartKnowledgeItem.KnowledgeStatus.DRAFT) {
                applyStatus(item, NewstartKnowledgeItem.KnowledgeStatus.REVIEW, actor,
                        "수집본 원문 및 관련 댓글 열람 표시 확인 (비공식 회원 사례)");
            }
            if (activate) {
                applyStatus(item, NewstartKnowledgeItem.KnowledgeStatus.ACTIVE, actor,
                        autoReason(item) + ". 회원 사례로만 활용하며 공식 기준이나 결과를 확정하지 않음");
            }
        }
        return new CafeCollectionReport(dryRun, rows.size(), active, review, drafts, skipped, errors);
    }

    public record CafeCollectionReport(boolean dryRun, int received, int active, int review, int drafts,
                                       int skipped, List<String> errors) {}

    private static String collectionText(com.fasterxml.jackson.databind.JsonNode row, String key, int max) {
        String text = row.path(key).asText("").strip();
        // 수집본 비식별 표시와 별개로 연락처·이메일·주민번호의 명시적 형식을 한 번 더 마스킹한다.
        text = text.replaceAll("(?i)[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}", "[연락처 삭제]")
                .replaceAll("(?<![0-9])01[016789][ -]?[0-9]{3,4}[ -]?[0-9]{4}(?![0-9])", "[연락처 삭제]")
                .replaceAll("(?<![0-9])[0-9]{6}[- ][1-8][0-9]{6}(?![0-9])", "[개인번호 삭제]");
        return text.length() > max ? text.substring(0, max) : text;
    }

    private static String collectionArray(com.fasterxml.jackson.databind.JsonNode array, int max) {
        if (!array.isArray()) return "";
        List<String> values = new ArrayList<>();
        for (com.fasterxml.jackson.databind.JsonNode entry : array) {
            if (values.size() >= max) break;
            String value = entry.asText("").replaceAll("[^가-힣A-Za-z0-9_· ]", "");
            if (!value.isBlank()) values.add(value.substring(0, Math.min(60, value.length())));
        }
        return String.join(",", values);
    }

    private static String collectionCategory(com.fasterxml.jackson.databind.JsonNode row) {
        String tags = collectionArray(row.path("topic_tags_auto"), 30);
        String query = collectionArray(row.path("matched_queries"), 10);
        if (tags.contains("추심") || tags.contains("압류")) return "추심/민원샘플";
        if (tags.contains("담보")) return "부동산/차량등담보";
        if (tags.contains("감면")) return "감면율";
        if (tags.contains("채권매입") || tags.contains("확정안")) return "부실차주임시안부터확정안";
        if (tags.contains("사업영위") || tags.contains("자격심사")) return "부실차주자격연체추심";
        if (query.contains("부실우려")) return "부실우려";
        if (query.equals("개인회생")) return "개인회생";
        return "부실차주신청";
    }

    /** 경고 없는 REVIEW를 현재 최대 500건까지 한 번에 승인. 경고가 있는 항목은 명시적으로 남긴다. */
    @Transactional
    public BulkReviewReport approveCleanReviews(String actor, String reason) {
        if (reason == null || reason.isBlank()) throw new IllegalArgumentException("승인 사유가 필요합니다.");
        List<NewstartKnowledgeItem> snapshot = knowledgeRepository.findByStatus(
                NewstartKnowledgeItem.KnowledgeStatus.REVIEW, PageRequest.of(0, 500)).getContent();
        List<Long> approved = new ArrayList<>();
        List<Long> held = new ArrayList<>();
        for (NewstartKnowledgeItem item : snapshot) {
            if (!computeWarnings(item).isEmpty()
                    || nullToEmpty(item.getTags()).contains("SEARCH_REFERENCE_ONLY")) {
                held.add(item.getKnowledgeId());
                continue;
            }
            applyStatus(item, NewstartKnowledgeItem.KnowledgeStatus.ACTIVE, actor, reason);
            approved.add(item.getKnowledgeId());
        }
        return new BulkReviewReport(approved, held);
    }

    public record BulkReviewReport(List<Long> approved, List<Long> held) {}

    @Transactional
    public NewstartKnowledgeItemResponse update(Long id, NewstartKnowledgeItemUpdateRequest req, String actor) {
        NewstartKnowledgeItem item = knowledgeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Knowledge not found: " + id));

        if (req.getSourceType() != null) item.setSourceType(NewstartKnowledgeItem.SourceType.valueOf(req.getSourceType()));
        if (req.getCategory() != null) item.setCategory(req.getCategory());
        if (req.getTitle() != null) item.setTitle(req.getTitle());
        if (req.getSummary() != null) item.setSummary(req.getSummary());
        if (req.getContent() != null) item.setContent(req.getContent());
        if (req.getAuthority() != null) item.setAuthority(req.getAuthority());
        if (req.getTags() != null) item.setTags(req.getTags());
        if (req.getSourceUrl() != null) item.setSourceUrl(req.getSourceUrl());
        if (req.getSourceDate() != null) item.setSourceDate(parseDate(req.getSourceDate()));
        if (req.getEffectiveFrom() != null) item.setEffectiveFrom(parseDate(req.getEffectiveFrom()));
        if (req.getEffectiveTo() != null) item.setEffectiveTo(parseDate(req.getEffectiveTo()));
        if (req.getVersion() != null) item.setVersion(req.getVersion());
        if (req.getStatus() != null) {
            // ACTIVE 전환은 REVIEW 승인 API(approveReview)를 통해서만 가능하다. 일반 수정으로 우회 금지.
            if (NewstartKnowledgeItem.KnowledgeStatus.ACTIVE.name().equals(req.getStatus())
                    && item.getStatus() != NewstartKnowledgeItem.KnowledgeStatus.ACTIVE) {
                throw new IllegalStateException(
                        "ACTIVE 전환은 REVIEW 승인 API를 통해서만 가능하다 (knowledgeId=" + id + ")");
            }
            item.setStatus(NewstartKnowledgeItem.KnowledgeStatus.valueOf(req.getStatus()));
        }
        if (req.getConfidence() != null) item.setConfidence(req.getConfidence());
        if (req.getRelatedCaseIds() != null) item.setRelatedCaseIds(req.getRelatedCaseIds());
        if (req.getRelatedRuleIds() != null) item.setRelatedRuleIds(req.getRelatedRuleIds());
        item.setUpdatedBy(actor);

        return toResponse(knowledgeRepository.save(item));
    }

    // ── ADMIN Review Workflow ──────────────────────────────────────────
    // 원칙: 신규 Knowledge = REVIEW. DRAFT→ACTIVE 직행 금지.
    // Production retrieval = ACTIVE only (NewstartKnowledgeRetrievalService).
    // ACTIVE 전환은 명시적 ADMIN 승인 또는 관리자 전용 본문검토 수집본 경로에 한정한다.

    /** 허용된 상태 전이. 여기에 없으면 changeStatus에서 거부한다. */
    private static final Map<NewstartKnowledgeItem.KnowledgeStatus, Set<NewstartKnowledgeItem.KnowledgeStatus>> ALLOWED_TRANSITIONS =
            new EnumMap<>(Map.of(
                    NewstartKnowledgeItem.KnowledgeStatus.DRAFT,
                            EnumSet.of(NewstartKnowledgeItem.KnowledgeStatus.REVIEW,
                                    NewstartKnowledgeItem.KnowledgeStatus.ARCHIVED),
                    NewstartKnowledgeItem.KnowledgeStatus.REVIEW,
                            EnumSet.of(NewstartKnowledgeItem.KnowledgeStatus.ACTIVE,
                                    NewstartKnowledgeItem.KnowledgeStatus.ARCHIVED,
                                    NewstartKnowledgeItem.KnowledgeStatus.DRAFT),
                    NewstartKnowledgeItem.KnowledgeStatus.ACTIVE,
                            EnumSet.of(NewstartKnowledgeItem.KnowledgeStatus.ARCHIVED),
                    NewstartKnowledgeItem.KnowledgeStatus.ARCHIVED,
                            EnumSet.of(NewstartKnowledgeItem.KnowledgeStatus.DRAFT,
                                    NewstartKnowledgeItem.KnowledgeStatus.REVIEW)));

    @Transactional
    public void changeStatus(Long id, String newStatus, String actor, String reason) {
        NewstartKnowledgeItem item = knowledgeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Knowledge not found: " + id));

        NewstartKnowledgeItem.KnowledgeStatus from = item.getStatus();
        NewstartKnowledgeItem.KnowledgeStatus to;
        try {
            to = NewstartKnowledgeItem.KnowledgeStatus.valueOf(newStatus);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new IllegalArgumentException("Unknown status: " + newStatus + " (knowledgeId=" + id + ")");
        }
        Set<NewstartKnowledgeItem.KnowledgeStatus> allowed =
                ALLOWED_TRANSITIONS.getOrDefault(from, Set.of());
        if (!allowed.contains(to)) {
            throw new IllegalStateException(
                    "허용되지 않은 상태 전이입니다 " + from + " -> " + to + " (knowledgeId=" + id + ")");
        }
        // ACTIVE/ARCHIVED 전환에는 사유가 필수 (provenance 보존).
        if ((to == NewstartKnowledgeItem.KnowledgeStatus.ACTIVE
                        || to == NewstartKnowledgeItem.KnowledgeStatus.ARCHIVED)
                && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("ACTIVE/ARCHIVED 전환에는 사유가 필수입니다(knowledgeId=" + id + ")");
        }
        // REVIEW→ACTIVE는 경고 확인 게이트를 거친다.
        if (from == NewstartKnowledgeItem.KnowledgeStatus.REVIEW
                && to == NewstartKnowledgeItem.KnowledgeStatus.ACTIVE) {
            List<NewstartReviewWarning> warnings = computeWarnings(item);
            if (!warnings.isEmpty()) {
                throw new ReviewConfirmationRequiredException(id, warnings);
            }
        }

        applyStatus(item, to, actor, reason);
    }

    /** REVIEW 목록 (검토함). */
    public Page<NewstartKnowledgeItemResponse> getReviewQueue(Integer page, Integer size, String sort) {
        Pageable pageable = buildPageable(page, size, sort);
        Specification<NewstartKnowledgeItem> spec = (root, query, cb) ->
                cb.equal(root.get("status"), NewstartKnowledgeItem.KnowledgeStatus.REVIEW);
        return knowledgeRepository.findAll(spec, pageable).map(this::toResponse);
    }

    /** REVIEW 상세: 본문 + 경고 + provenance(이력). */
    public NewstartReviewDetailResponse getReviewDetail(Long id) {
        NewstartKnowledgeItem item = knowledgeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Knowledge not found: " + id));
        return NewstartReviewDetailResponse.builder()
                .item(toResponse(item))
                .warnings(computeWarnings(item))
                .history(loadHistory(id))
                .build();
    }

    /** 상태 변경 이력 = provenance 조회. */
    public List<NewstartStatusHistoryResponse> getHistory(Long id) {
        knowledgeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Knowledge not found: " + id));
        return loadHistory(id);
    }

    /**
     * REVIEW → ACTIVE 명시적 승인.
     * 경고가 있는데 confirmed가 아니면 {@link ReviewConfirmationRequiredException} (HTTP 409).
     * OFFICIAL/CASE/EBOOK 모두 동일한 workflow를 탄다. 경고는 차단이 아니라 관리자 확인 대상이다.
     */
    @Transactional
    public NewstartKnowledgeItemResponse approveReview(Long id, String actor, String reason, boolean confirmed) {
        NewstartKnowledgeItem item = knowledgeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Knowledge not found: " + id));
        if (item.getStatus() != NewstartKnowledgeItem.KnowledgeStatus.REVIEW) {
            throw new IllegalStateException(
                    "REVIEW 상태에서만 승인할 수 있습니다 (현재=" + item.getStatus() + ", knowledgeId=" + id + ")");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("승인 사유가 필수입니다(knowledgeId=" + id + ")");
        }
        List<NewstartReviewWarning> warnings = computeWarnings(item);
        if (!warnings.isEmpty() && !confirmed) {
            throw new ReviewConfirmationRequiredException(id, warnings);
        }

        applyStatus(item, NewstartKnowledgeItem.KnowledgeStatus.ACTIVE, actor, reason);
        return toResponse(item);
    }

    /** REVIEW 유지 (보류). 상태는 바꾸지 않고 검토 메모만 이력에 남긴다. */
    @Transactional
    public NewstartKnowledgeItemResponse keepReview(Long id, String actor, String reason) {
        NewstartKnowledgeItem item = knowledgeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Knowledge not found: " + id));
        if (item.getStatus() != NewstartKnowledgeItem.KnowledgeStatus.REVIEW) {
            throw new IllegalStateException(
                    "REVIEW 상태에서만 유지할 수 있습니다 (현재=" + item.getStatus() + ", knowledgeId=" + id + ")");
        }
        NewstartKnowledgeStatusLog log = NewstartKnowledgeStatusLog.builder()
                .knowledgeId(id)
                .fromStatus("REVIEW")
                .toStatus("REVIEW")
                .changedBy(actor)
                .changeReason(reason != null ? reason : "REVIEW 유지")
                .build();
        statusLogRepository.save(log);
        return toResponse(item);
    }

    /** REVIEW → ARCHIVED (반려/보관). ACTIVE → ARCHIVED도 허용. */
    @Transactional
    public NewstartKnowledgeItemResponse archiveReview(Long id, String actor, String reason) {
        NewstartKnowledgeItem item = knowledgeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Knowledge not found: " + id));
        if (item.getStatus() != NewstartKnowledgeItem.KnowledgeStatus.REVIEW
                && item.getStatus() != NewstartKnowledgeItem.KnowledgeStatus.ACTIVE) {
            throw new IllegalStateException(
                    "REVIEW/ACTIVE 상태에서만 보관할 수 있습니다 (현재=" + item.getStatus() + ", knowledgeId=" + id + ")");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("보관 사유가 필수입니다(knowledgeId=" + id + ")");
        }
        applyStatus(item, NewstartKnowledgeItem.KnowledgeStatus.ARCHIVED, actor, reason);
        return toResponse(item);
    }

    private void applyStatus(NewstartKnowledgeItem item,
                             NewstartKnowledgeItem.KnowledgeStatus newStatus,
                             String actor,
                             String reason) {
        String oldStatus = item.getStatus().name();
        item.setStatus(newStatus);
        item.setUpdatedBy(actor);
        knowledgeRepository.save(item);

        NewstartKnowledgeStatusLog log = NewstartKnowledgeStatusLog.builder()
                .knowledgeId(item.getKnowledgeId())
                .fromStatus(oldStatus)
                .toStatus(newStatus.name())
                .changedBy(actor)
                .changeReason(reason)
                .build();
        statusLogRepository.save(log);
    }

    private List<NewstartStatusHistoryResponse> loadHistory(Long id) {
        return statusLogRepository.findByKnowledgeIdOrderByCreatedAtDesc(id).stream()
                .map(l -> NewstartStatusHistoryResponse.builder()
                        .logId(l.getLogId())
                        .knowledgeId(l.getKnowledgeId())
                        .fromStatus(l.getFromStatus())
                        .toStatus(l.getToStatus())
                        .changedBy(l.getChangedBy())
                        .changeReason(l.getChangeReason())
                        .createdAt(KstTime.toKst(l.getCreatedAt()))
                        .build())
                .toList();
    }

    /**
     * 승인 전 사전경고: 스키마 변경 없이 기존 필드에서 파생한다 (운영 migration 금지 준수).
     * WARNING != REJECTION. 특히 CASE/EBOOK은 OFFICIAL이 아니라는 이유만으로 승인 차단하지 않는다.
     * - CONFLICT_RISK: tags/content에 CONFLICT/충돌 표기
     * - UNKNOWN_RISK: tags/content/confidence에 UNKNOWN/미확인/미해결 표기
     * - MISSING_SOURCE: sourceUrl 없음
     * - HISTORICAL: OFFICIAL_HISTORICAL (과거 규정, CURRENT와 혼합 금지)
     * - CASE_DERIVED: CASE 기반 DERIVED_RULE (소수 사례 일반화 금지)
     * - UNCLEAR_AUTHORITY: authority 없음
     */
    public List<NewstartReviewWarning> computeWarnings(NewstartKnowledgeItem item) {
        List<NewstartReviewWarning> warnings = new ArrayList<>();
        String haystack = String.join("\n",
                nullToEmpty(item.getTitle()),
                nullToEmpty(item.getSummary()),
                nullToEmpty(item.getContent()),
                nullToEmpty(item.getTags()),
                nullToEmpty(item.getConfidence()));

        if (haystack.contains("CONFLICT") || haystack.contains("충돌")) {
            warnings.add(NewstartReviewWarning.builder()
                    .code("CONFLICT_RISK")
                    .message("CONFLICT 표기가 있습니다. scope/effective date/적용범위·시점 근거 없이 해결하지 마십시오. "
                            + "예: 10일·31일 충돌은 CONFLICT_REVIEW 유지가 기본입니다.")
                    .build());
        }
        if (haystack.contains("UNKNOWN") || haystack.contains("미확인") || haystack.contains("미해결")) {
            warnings.add(NewstartReviewWarning.builder()
                    .code("UNKNOWN_RISK")
                    .message("UNKNOWN/미확인 표기가 있습니다. 근거가 보강되기까지 ACTIVE는 보류하십시오.")
                    .build());
        }
        if (item.getSourceUrl() == null || item.getSourceUrl().isBlank()) {
            warnings.add(NewstartReviewWarning.builder()
                    .code("MISSING_SOURCE")
                    .message("source URL이 없습니다. 원문 링크 없이 ACTIVE 승인하지 마십시오.")
                    .build());
        }
        if (item.getSourceType() == NewstartKnowledgeItem.SourceType.OFFICIAL_HISTORICAL) {
            warnings.add(NewstartReviewWarning.builder()
                    .code("HISTORICAL")
                    .message("OFFICIAL_HISTORICAL(과거 규정)입니다. 공식 CURRENT와 혼합하지 마십시오. "
                            + "effective date/적용범위를 상세에서 반드시 확인하십시오.")
                    .build());
        }
        if (item.getSourceType() == NewstartKnowledgeItem.SourceType.DERIVED_RULE
                && item.getRelatedCaseIds() != null && !item.getRelatedCaseIds().isBlank()) {
            warnings.add(NewstartReviewWarning.builder()
                    .code("CASE_DERIVED")
                    .message("CASE 기반 DERIVED_RULE입니다. 1~2개 실제 사례만으로 일반화하지 마십시오 "
                            + "(예: '부실차주는 보통 XX% 감면' 금지). 확정 감면율과 예상 감면율을 구분하십시오.")
                    .build());
        }
        if (item.getAuthority() == null || item.getAuthority().isBlank()) {
            warnings.add(NewstartReviewWarning.builder()
                    .code("UNCLEAR_AUTHORITY")
                    .message("authority(발행/작성 주체)가 불명확합니다. 출처 권위를 확인하십시오.")
                    .build());
        }
        return warnings;
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    /** 경고가 있는데 확인 없이 승인하려 할 때 발생. Controller에서 HTTP 409 + warnings로 변환한다. */
    public static class ReviewConfirmationRequiredException extends RuntimeException {
        private final Long knowledgeId;
        private final List<NewstartReviewWarning> warnings;

        public ReviewConfirmationRequiredException(Long knowledgeId, List<NewstartReviewWarning> warnings) {
            super("경고 " + warnings.size() + "건 확인이 필요합니다(knowledgeId=" + knowledgeId + ")");
            this.knowledgeId = knowledgeId;
            this.warnings = warnings;
        }

        public Long getKnowledgeId() {
            return knowledgeId;
        }

        public List<NewstartReviewWarning> getWarnings() {
            return warnings;
        }
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (RuntimeException e) {
            return null;
        }
    }

    private Pageable buildPageable(Integer page, Integer size, String sort) {
        int p = Math.max(0, page != null ? page : 0);
        int s = Math.min(100, Math.max(1, size != null ? size : 20));
        Sort.Direction dir = Sort.Direction.DESC;
        String prop = "createdAt";
        if ("oldest".equals(sort)) dir = Sort.Direction.ASC;
        if ("title".equals(sort)) prop = "title";
        if ("status".equals(sort)) prop = "status";
        if ("sourceType".equals(sort)) prop = "sourceType";
        return PageRequest.of(Math.max(0, page), Math.min(100, Math.max(1, size != null ? size : 20)), Sort.by(dir, prop));
    }

    private Specification<NewstartKnowledgeItem> buildSpec(String q, String sourceType, String category, String status) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (q != null && !q.isBlank()) {
                Predicate titleLike = cb.like(root.get("title"), "%" + q + "%");
                Predicate contentLike = cb.like(root.get("content"), "%" + q + "%");
                predicates.add(cb.or(titleLike, contentLike));
            }
            if (sourceType != null && !sourceType.isBlank()) {
                predicates.add(cb.equal(root.get("sourceType"), sourceType));
            }
            if (category != null && !category.isBlank()) {
                predicates.add(cb.equal(root.get("category"), category));
            }
            if (status != null && !status.isBlank()) {
                predicates.add(cb.equal(root.get("status"), status));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    // ── RAG 원본 내보내기 (읽기 전용) ──────────────────────────────────────────
    // ADMIN 전용. DB 쓰기 없음. ACTIVE 문서만 knowledgeId 오름차순으로 스트리밍한다.
    // RULE enum 불일치로 깨지는 findAllActive() 경로는 사용하지 않는다.

    /** 내보내기 대상 sourceType (고정 순서). */
    public static final List<NewstartKnowledgeItem.SourceType> RAG_EXPORT_TYPES = List.of(
            NewstartKnowledgeItem.SourceType.CAFE_COMMENT,
            NewstartKnowledgeItem.SourceType.CAFE_ARTICLE,
            NewstartKnowledgeItem.SourceType.OPERATOR_KNOWLEDGE,
            NewstartKnowledgeItem.SourceType.EBOOK);

    /** 내보내기 파일명 규칙: 소문자 sourceType + .json */
    public static String ragExportFileName(NewstartKnowledgeItem.SourceType type) {
        return type.name().toLowerCase() + ".json";
    }

    /**
     * 요청 sourceType 문자열을 검증하고 내보내기 대상 enum으로 변환한다.
     * 대상 4종이 아니면 IllegalArgumentException (컨트롤러에서 400으로 변환).
     */
    public NewstartKnowledgeItem.SourceType resolveRagExportType(String sourceType) {
        final NewstartKnowledgeItem.SourceType type;
        try {
            type = NewstartKnowledgeItem.SourceType.valueOf(sourceType);
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new IllegalArgumentException("지원하지 않는 내보내기 유형입니다: " + sourceType);
        }
        if (!RAG_EXPORT_TYPES.contains(type)) {
            throw new IllegalArgumentException("지원하지 않는 내보내기 유형입니다: " + sourceType);
        }
        return type;
    }

    /** 내보내기 전 확인용 manifest 미리보기 (DB 카운트 기준, 파일 미생성). */
    public NewstartRagExportManifest buildRagExportPreview() {
        String now = KstTime.toKst(LocalDateTime.now()).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        List<NewstartRagExportManifest.FileStats> files = new ArrayList<>();
        for (NewstartKnowledgeItem.SourceType type : RAG_EXPORT_TYPES) {
            long count = knowledgeRepository.countByStatusAndSourceType(
                    NewstartKnowledgeItem.KnowledgeStatus.ACTIVE, type);
            files.add(NewstartRagExportManifest.FileStats.builder()
                    .sourceType(type.name())
                    .fileName(ragExportFileName(type))
                    .count(count)
                    .bytes(-1L)
                    .sha256("")
                    .build());
        }
        return NewstartRagExportManifest.of(now, files);
    }

    /**
     * 단일 sourceType의 ACTIVE 문서를 JSON 배열로 {@code out}에 스트리밍한다.
     * 페이지네이션으로 끊어 읽어 메모리를 bound하고, 호출자는 스트림을 닫지 않는다.
     * (JPA Stream 반환 쿼리는 운영 스트리밍 경로에서 응답이 중간에 끊겨 페이지네이션으로 교체 — 2026-10-09)
     *
     * @return 실제 기록된 건수·바이트·SHA-256
     */
    public NewstartRagExportManifest.FileStats exportRagSourceType(
            NewstartKnowledgeItem.SourceType type, OutputStream out) {
        if (!RAG_EXPORT_TYPES.contains(type)) {
            throw new IllegalArgumentException("지원하지 않는 내보내기 유형입니다: " + type);
        }
        MessageDigest digest = sha256Digest();
        CountingOutputStream counter = new CountingOutputStream(out);
        // DigestOutputStream.close()는 하위 스트림까지 닫으므로 close 호출 금지 — flush만 사용.
        java.security.DigestOutputStream digestOut = new java.security.DigestOutputStream(counter, digest);
        long count = 0;
        try {
            JsonGenerator gen = objectMapper.getFactory().createGenerator(digestOut, JsonEncoding.UTF8);
            gen.disable(JsonGenerator.Feature.AUTO_CLOSE_TARGET);
            gen.writeStartArray();
            int page = 0;
            final int pageSize = 500;
            while (true) {
                Page<NewstartKnowledgeItem> slice = knowledgeRepository.pageByStatusAndSourceType(
                        NewstartKnowledgeItem.KnowledgeStatus.ACTIVE, type, PageRequest.of(page, pageSize));
                for (NewstartKnowledgeItem item : slice.getContent()) {
                    objectMapper.writeValue(gen, toResponse(item));
                    count++;
                }
                if (!slice.hasNext()) {
                    break;
                }
                page++;
            }
            gen.writeEndArray();
            gen.flush();
        } catch (IOException e) {
            throw new IllegalStateException("RAG 원본 내보내기 실패: " + type, e);
        }
        return NewstartRagExportManifest.FileStats.builder()
                .sourceType(type.name())
                .fileName(ragExportFileName(type))
                .count(count)
                .bytes(counter.getCount())
                .sha256(HexFormat.of().formatHex(digest.digest()))
                .build();
    }

    /**
     * 4개 유형 JSON + manifest.json을 ZIP으로 {@code out}에 스트리밍한다.
     * manifest는 마지막 엔트리이며 각 파일의 건수·크기·SHA-256을 기록한다.
     *
     * @return ZIP에 기록된 manifest (검증·로깅용)
     */
    public NewstartRagExportManifest exportRagAll(OutputStream out) {
        List<NewstartRagExportManifest.FileStats> files = new ArrayList<>();
        ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8);
        try {
            for (NewstartKnowledgeItem.SourceType type : RAG_EXPORT_TYPES) {
                zip.putNextEntry(new ZipEntry(ragExportFileName(type)));
                files.add(exportRagSourceType(type, zip));
                zip.closeEntry();
            }
            NewstartRagExportManifest manifest = NewstartRagExportManifest.of(
                    KstTime.toKst(LocalDateTime.now()).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME), files);
            zip.putNextEntry(new ZipEntry("manifest.json"));
            zip.write(objectMapper.writeValueAsBytes(manifest));
            zip.closeEntry();
            zip.finish();
            zip.flush();
            return manifest;
        } catch (IOException e) {
            throw new IllegalStateException("RAG 원본 ZIP 내보내기 실패", e);
        }
    }

    private static MessageDigest sha256Digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256을 사용할 수 없습니다", e);
        }
    }

    /** 바이트 수를 세는 최소 래퍼 (close 시 하위 스트림을 닫지 않음). */
    private static final class CountingOutputStream extends OutputStream {
        private final OutputStream delegate;
        private long count;

        CountingOutputStream(OutputStream delegate) {
            this.delegate = delegate;
        }

        @Override
        public void write(int b) throws IOException {
            delegate.write(b);
            count++;
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            delegate.write(b, off, len);
            count += len;
        }

        @Override
        public void flush() throws IOException {
            delegate.flush();
        }

        long getCount() {
            return count;
        }
    }

    private NewstartKnowledgeItemResponse toResponse(NewstartKnowledgeItem item) {
        return NewstartKnowledgeItemResponse.builder()
                .knowledgeId(item.getKnowledgeId())
                .sourceType(item.getSourceType().name())
                .category(item.getCategory())
                .title(item.getTitle())
                .summary(item.getSummary())
                .content(item.getContent())
                .authority(item.getAuthority())
                .tags(item.getTags())
                .sourceUrl(item.getSourceUrl())
                .sourceDate(item.getSourceDate())
                .effectiveFrom(item.getEffectiveFrom())
                .effectiveTo(item.getEffectiveTo())
                .version(item.getVersion())
                .status(item.getStatus().name())
                .confidence(item.getConfidence())
                .relatedCaseIds(item.getRelatedCaseIds())
                .relatedRuleIds(item.getRelatedRuleIds())
                .createdBy(item.getCreatedBy())
                .updatedBy(item.getUpdatedBy())
                .createdAt(KstTime.toKst(item.getCreatedAt()))
                .updatedAt(KstTime.toKst(item.getUpdatedAt()))
                .build();
    }
}