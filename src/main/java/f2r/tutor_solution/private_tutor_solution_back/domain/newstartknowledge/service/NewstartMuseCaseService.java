package f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.service;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.mcp.McpPersonalInfoMask;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeItem.KnowledgeStatus;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeItem.SourceType;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeStatusLog;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartKnowledgeItemRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartKnowledgeStatusLogRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 원장이 비서에게 등록하라고 한 사례를 지피지기에 바로 넣는다(뮤즈는 원장 지시 2026-12-23, 원장이 연결한 다른 비서는 2026-12-29).
 *
 * <p>모든 글은 저장 전에 가리고, 「뮤즈 등록」·「비서 등록」 표시와 상태 기록을 남긴다. 결과를 확인하지 못한 사례는 제목 앞에
 * 「[확인되지 않은 사례]」를 붙여 어느 검색에서나 보이게 한다. 상담 사례는 기존 비공개 상담 사례와 같은 분류라 회원 검색에는 나오지 않는다.
 */
@Service
@RequiredArgsConstructor
public class NewstartMuseCaseService {

    /** 누가 넣었는지: 뮤즈 연결과 그 밖의 원장 비서 연결. */
    public static final String MUSE = "뮤즈 등록";
    public static final String ASSISTANT = "비서 등록";
    public static final String UNCONFIRMED = "[확인되지 않은 사례]";
    /** McpNewstartTools.PRIVATE_CONSULT와 같은 분류: 회원에게 주지 않는 1:1 상담 사례. */
    static final String CONSULT_CATEGORY = "새출발 비대면 상담 사례";
    /** 받는 근거 종류 → 저장 종류. */
    static final Map<String, SourceType> SOURCES = Map.of(
            "카페 사례", SourceType.CAFE_ARTICLE,
            "상담 사례", SourceType.CASE,
            "운영자 경험", SourceType.OPERATOR_KNOWLEDGE);

    private final NewstartKnowledgeItemRepository items;
    private final NewstartKnowledgeStatusLogRepository logs;

    public record Command(String title, String situation, String progress, boolean resultConfirmed, String result,
            String comparison, List<Long> relatedIds, String sourceKind, LocalDate sourceDate) {}

    public record Registered(long id, String title, String content, String status, boolean unchanged,
            List<Long> missingRelatedIds) {}

    @Transactional
    public Registered register(Command c, String by) {
        SourceType source = c.sourceKind() == null ? null : SOURCES.get(c.sourceKind());
        if (source == null) throw new IllegalArgumentException("sourceKind는 카페 사례·상담 사례·운영자 경험 중 하나입니다.");
        String title = McpPersonalInfoMask.maskCase(required(c.title(), 150, "title")).replaceAll("\\s+", " ");
        if (title.length() > 180) title = title.substring(0, 180); // 가림 글자로 늘어난 제목 + 표시가 칸(200)을 넘지 않게
        String situation = McpPersonalInfoMask.maskCase(required(c.situation(), 4000, "situation"));
        String progress = McpPersonalInfoMask.maskCase(required(c.progress(), 6000, "progress"));
        String result = McpPersonalInfoMask.maskCase(optional(c.result(), 2000, "result"));
        String comparison = McpPersonalInfoMask.maskCase(optional(c.comparison(), 4000, "comparison"));
        if (c.resultConfirmed() && result.isEmpty())
            throw new IllegalArgumentException("resultConfirmed가 true이면 result에 확인한 결과를 적으세요.");

        String key = "MUSE_CASE:" + sha256(title + "\n" + situation + "\n" + progress);
        var existing = items.findByDedupKey(key).orElse(null);
        if (existing != null) return view(existing, true, List.of());

        List<Long> asked = c.relatedIds() == null ? List.of() : c.relatedIds().stream().distinct().limit(20).toList();
        List<Long> found = items.findAllById(asked).stream()
                .filter(i -> i.getStatus() == KnowledgeStatus.ACTIVE).map(NewstartKnowledgeItem::getKnowledgeId).toList();
        List<Long> related = asked.stream().filter(found::contains).toList();
        String ids = related.stream().map(String::valueOf).collect(Collectors.joining(","));

        var body = new ArrayList<String>();
        body.add("[상황]\n" + situation);
        body.add("[상담·진행 내용]\n" + progress);
        body.add("[결과] " + (c.resultConfirmed() ? result : "미확인" + (result.isEmpty() ? "" : " — " + result)));
        if (!comparison.isEmpty()) body.add("[대조한 내용]\n" + comparison);
        if (!ids.isEmpty()) body.add("[대조한 지피지기 번호] " + ids);
        body.add("[근거] " + c.sourceKind() + " · " + by + ". 한 사람의 사례이며 공식 규정이 아닙니다.");

        var item = items.saveAndFlush(NewstartKnowledgeItem.builder()
                .sourceType(source)
                .category(source == SourceType.CASE ? CONSULT_CATEGORY : by + " 사례")
                .title((c.resultConfirmed() ? "" : UNCONFIRMED + " ") + title)
                .summary((c.resultConfirmed() ? "" : "결과가 확인되지 않은 사례입니다. ") + situation)
                .content(String.join("\n\n", body))
                .authority(by)
                .tags(by + "," + c.sourceKind() + "," + (c.resultConfirmed() ? "결과 확인" : "결과 미확인"))
                .sourceDate(c.sourceDate() == null ? LocalDate.now(KstTime.ZONE) : c.sourceDate())
                .dedupKey(key)
                .status(KnowledgeStatus.ACTIVE)
                .confidence(c.resultConfirmed() ? "CASE_EXPERIENCE" : "UNCONFIRMED_CASE")
                .relatedCaseIds(ids.isEmpty() ? null : ids)
                .createdBy(by)
                .updatedBy(by)
                .build());
        logs.save(NewstartKnowledgeStatusLog.builder().knowledgeId(item.getKnowledgeId())
                .toStatus(KnowledgeStatus.ACTIVE.name()).changedBy(by).changeReason("원장이 비서에게 등록하라고 한 사례").build());
        return view(item, false, asked.stream().filter(id -> !found.contains(id)).toList());
    }

    private static Registered view(NewstartKnowledgeItem i, boolean unchanged, List<Long> missing) {
        return new Registered(i.getKnowledgeId(), McpPersonalInfoMask.maskCase(i.getTitle()),
                McpPersonalInfoMask.maskCase(i.getContent()), i.getStatus().name(), unchanged, missing);
    }

    private static String required(String value, int max, String name) {
        String v = optional(value, max, name);
        if (v.isEmpty()) throw new IllegalArgumentException(name + "이(가) 비어 있습니다.");
        return v;
    }

    private static String optional(String value, int max, String name) {
        String v = value == null ? "" : value.strip();
        if (v.length() > max) throw new IllegalArgumentException(name + "은(는) " + max + "자까지입니다.");
        return v;
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
