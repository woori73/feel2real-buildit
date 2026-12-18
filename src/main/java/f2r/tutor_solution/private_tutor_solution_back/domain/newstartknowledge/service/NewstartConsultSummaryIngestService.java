package f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeItem.KnowledgeStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeItem.SourceType;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartKnowledgeItemRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 비대면 상담 정리본(원장 기준·주제별 정리·남은 확인·상담별 요약) REVIEW 적재.
 *
 * <p>불변식:
 * <ul>
 *   <li>모든 item은 REVIEW로만 만든다. ACTIVE 전환은 ADMIN 승인 워크플로 몫이다.</li>
 *   <li>멱등성: dedupKey(CONSULT_SUMMARY:...) 또는 같은 title이 있으면 건너뛴다.</li>
 *   <li>dryRun이면 저장하지 않고 생성·건너뜀 예정 수만 센다.</li>
 *   <li>출처 구분: 원장 말씀은 OPERATOR_KNOWLEDGE(원문 그대로), 주제별 정리·남은 확인은
 *       DERIVED_RULE + INFERENCE 태그, 상담 한 건은 CASE + SINGLE_CASE 태그(일반화 금지).</li>
 *   <li>「확인 필요」가 있는 상담은 NEEDS_CHECK 태그로 남기고 숫자를 채우지 않는다.</li>
 *   <li>회원은 상담 번호로만 적는다. 정리본 JSON에도 실명·별명·연락처가 없다.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class NewstartConsultSummaryIngestService {

    public static final String DEFAULT_SOURCE = "docs/newstart/consult/nontaemyeon_consult_summary_2026-12-18.json";
    static final String AUTHORITY = "비대면 상담 정리본 REVIEW ingest";
    static final String CATEGORY_OWNER = "새출발 원장 기준";
    static final String CATEGORY_SUMMARY = "새출발 비대면 상담 정리";
    static final String CATEGORY_CASE = "새출발 비대면 상담 사례";
    static final String KEY_PREFIX = "CONSULT_SUMMARY:";
    static final String BOT = "INGESTION_BOT";
    static final String NEEDS_CHECK_MARK = "확인 필요";

    private final NewstartKnowledgeItemRepository knowledgeRepository;
    private final ObjectMapper mapper = new ObjectMapper();

    public record ConsultSummaryIngestReport(
            boolean dryRun,
            int planned,
            int created,
            int skipped,
            int ownerRules,
            int topics,
            int openChecks,
            int consults,
            int needsCheck,
            int activeCreated,
            List<String> errors) {}

    @Transactional
    public ConsultSummaryIngestReport ingest(Path summaryJson, boolean dryRun) {
        String json;
        try {
            json = Files.readString(summaryJson);
        } catch (IOException e) {
            return failed(dryRun, "consult summary: " + e.getMessage());
        }
        return ingestJson(json, summaryJson.toString().replace('\\', '/'), dryRun);
    }

    /**
     * 요청 본문으로 받은 정리본 JSON을 적재한다. 운영 서버에는 docs/ 파일이 배포되지 않으므로
     * 운영 적재 워크플로는 저장소의 정리본 JSON을 이 경로로 보낸다. 규칙은 파일 경로 적재와 같다.
     */
    @Transactional
    public ConsultSummaryIngestReport ingestJson(String json, String sourceLabel, boolean dryRun) {
        List<String> errors = new ArrayList<>();
        JsonNode root;
        try {
            root = mapper.readTree(json == null ? "" : json);
        } catch (IOException e) {
            return failed(dryRun, "consult summary: JSON을 읽지 못했습니다");
        }
        if (root == null || !root.isObject() || !root.path("ownerRules").isArray()
                || !root.path("consults").isArray()) {
            return failed(dryRun, "consult summary: ownerRules/consults 배열이 없습니다");
        }
        List<NewstartKnowledgeItem> items = buildItems(root, sourceLabel);

        int created = 0;
        int skipped = 0;
        int needsCheck = 0;
        int owner = 0;
        int topics = 0;
        int checks = 0;
        int consults = 0;
        for (NewstartKnowledgeItem item : items) {
            if (item.getTags().contains("NEEDS_CHECK")) {
                needsCheck++;
            }
            switch (item.getSourceType()) {
                case OPERATOR_KNOWLEDGE -> owner++;
                case CASE -> consults++;
                default -> {
                    if (item.getDedupKey().endsWith(":CHECKS")) {
                        checks++;
                    } else {
                        topics++;
                    }
                }
            }
            if (exists(item)) {
                skipped++;
                continue;
            }
            if (!dryRun) {
                knowledgeRepository.save(item);
            }
            created++;
        }
        return new ConsultSummaryIngestReport(dryRun, items.size(), created, skipped,
                owner, topics, checks, consults, needsCheck, 0, errors);
    }

    private static ConsultSummaryIngestReport failed(boolean dryRun, String error) {
        List<String> errors = new ArrayList<>();
        errors.add(error);
        return new ConsultSummaryIngestReport(dryRun, 0, 0, 0, 0, 0, 0, 0, 0, 0, errors);
    }

    private boolean exists(NewstartKnowledgeItem item) {
        return knowledgeRepository.findByDedupKey(item.getDedupKey()).isPresent()
                || knowledgeRepository.findByTitle(item.getTitle()).isPresent();
    }

    List<NewstartKnowledgeItem> buildItems(JsonNode root, String sourceUrl) {
        LocalDate sourceDate = parseDate(text(root, "sourceDate"));
        String header = "## 출처\n- " + text(root, "source") + "\n- " + text(root, "privacy")
                + "\n- " + text(root, "unit") + "\n";
        List<NewstartKnowledgeItem> out = new ArrayList<>();

        for (JsonNode r : root.path("ownerRules")) {
            int no = r.path("no").asInt();
            String title = "[비대면상담 원장기준] " + no + ". " + text(r, "title");
            out.add(base(SourceType.OPERATOR_KNOWLEDGE, CATEGORY_OWNER, title, sourceUrl, sourceDate)
                    .summary(text(r, "text"))
                    .content("## 원장 기준 (원문 그대로)\n" + text(r, "text") + "\n\n" + header)
                    .tags("CONSULT_SUMMARY,REVIEW,OWNER_RULE")
                    .confidence("OPERATOR_STATED")
                    .dedupKey(KEY_PREFIX + "OWNER:" + no)
                    .build());
        }

        int idx = 0;
        for (JsonNode t : root.path("topics")) {
            idx++;
            StringBuilder sb = new StringBuilder("## 주제별 정리 (여러 상담 답을 묶은 추론 — 공식 기준 아님)\n");
            List<String> bullets = new ArrayList<>();
            t.path("bullets").forEach(b -> bullets.add(b.asText()));
            bullets.forEach(b -> sb.append("- ").append(b).append("\n"));
            sb.append("\n").append(header);
            out.add(base(SourceType.DERIVED_RULE, CATEGORY_SUMMARY,
                    "[비대면상담 주제] " + text(t, "title"), sourceUrl, sourceDate)
                    .summary(bullets.isEmpty() ? text(t, "title") : bullets.get(0))
                    .content(sb.toString())
                    .tags("CONSULT_SUMMARY,REVIEW,DERIVED_FROM_CONSULTS,INFERENCE")
                    .confidence("INFERENCE")
                    .dedupKey(KEY_PREFIX + "TOPIC:" + idx)
                    .build());
        }

        String checks = text(root, "openChecks");
        if (!checks.isEmpty()) {
            out.add(base(SourceType.DERIVED_RULE, CATEGORY_SUMMARY,
                    "[비대면상담] 원장 기준으로 정리한 점과 남은 확인", sourceUrl, sourceDate)
                    .summary("예전 답과 원장 기준이 다른 곳, 아직 확인하지 못한 점")
                    .content("## 원장 기준으로 정리한 점과 남은 확인\n" + checks
                            + "\n\n## 지피지기 DB 근거\n" + text(root, "dbEvidence") + "\n\n" + header)
                    .tags("CONSULT_SUMMARY,REVIEW,CONFLICT_REVIEW,NEEDS_CHECK,INFERENCE")
                    .confidence("INFERENCE")
                    .dedupKey(KEY_PREFIX + "CHECKS")
                    .build());
        }

        for (JsonNode c : root.path("consults")) {
            int no = c.path("consultNo").asInt();
            String question = text(c, "question");
            String answer = text(c, "answer");
            String numbers = text(c, "numbers");
            boolean unchecked = (question + answer + numbers).contains(NEEDS_CHECK_MARK);
            String content = "## 상담 " + no + "번 (한 회원 사례 — 일반화 금지)\n"
                    + "- 질문 요지: " + question + "\n"
                    + "- 등록된 답 요지: " + answer + "\n"
                    + "- 숫자(그 회원 안내금액, 만원): " + numbers + "\n\n" + header;
            out.add(base(SourceType.CASE, CATEGORY_CASE,
                    truncate("[비대면상담 사례] 상담 " + no + "번: " + question, 200), sourceUrl, sourceDate)
                    .summary(answer)
                    .content(content)
                    .tags("CONSULT_SUMMARY,REVIEW,COUNSELING_CASE,SINGLE_CASE"
                            + (unchecked ? ",NEEDS_CHECK" : ""))
                    .confidence("CASE_SINGLE")
                    .relatedCaseIds("consult:" + no)
                    .dedupKey(KEY_PREFIX + "CONSULT:" + no)
                    .build());
        }
        return out;
    }

    private NewstartKnowledgeItem.NewstartKnowledgeItemBuilder base(
            SourceType type, String category, String title, String sourceUrl, LocalDate sourceDate) {
        return NewstartKnowledgeItem.builder()
                .sourceType(type)
                .category(category)
                .title(title)
                .authority(AUTHORITY)
                .sourceUrl(sourceUrl)
                .sourceDate(sourceDate)
                .version(1)
                .status(KnowledgeStatus.REVIEW)
                .createdBy(BOT)
                .updatedBy(BOT);
    }

    private static LocalDate parseDate(String v) {
        try {
            return v.isEmpty() ? null : LocalDate.parse(v);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String truncate(String v, int max) {
        return v.length() <= max ? v : v.substring(0, max);
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.get(field);
        return v == null || v.isNull() ? "" : v.asText("");
    }
}
