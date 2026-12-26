package f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.service;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.dto.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartEmpiricalCase;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartKnowledgeItemRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartEmpiricalCaseRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartKnowledgeRelationRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Join;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NewstartKnowledgeRetrievalService {

    private final NewstartKnowledgeItemRepository knowledgeRepository;
    private final NewstartEmpiricalCaseRepository empiricalCaseRepository;
    private final NewstartKnowledgeRelationRepository relationRepository;

    /**
     * AI가 회원 질문에서 관련 지식을 검색할 때 사용
     * 질문의 키워드를 기반으로 ACTIVE 지식 중 가장 관련도 높은 것을 반환
     */
    public List<NewstartKnowledgeItemResponse> retrieveForQuestion(String question, int limit) {
        if (question == null || question.isBlank()) return List.of();

        // 키워드 추출 (간단한 토큰화)
        String[] keywords = extractKeywords(question);
        if (keywords.length == 0) return List.of();
        int safe = limit > 0 ? limit : 10;

        // 맞은 키워드가 많은 순으로 고른다(원장 실사용 2026-12-17: 최신순만 쓰면 색인 묶음이 실제 사례를 가렸다).
        // 후보도 점수순으로 추린다(2026-12-23: 최신순으로 먼저 자르면 「신청」 같은 흔한 말에 밀려 폐업 사례가 후보에 못 들었다).
        int[] weights = weights(keywords);
        Specification<NewstartKnowledgeItem> spec = (root, query, cb) -> {
            List<Predicate> predicates = evidencePredicates(root, cb);
            List<Predicate> keywordPredicates = new ArrayList<>();
            jakarta.persistence.criteria.Expression<Integer> points = cb.literal(0);
            for (int k = 0; k < keywords.length; k++) {
                if (keywords[k].length() < 2) continue;
                keywordPredicates.add(matches(root, cb, keywords[k]));
                for (var field : FIELD_POINTS.entrySet()) {
                    points = cb.sum(points, cb.<Integer>selectCase()
                            .when(cb.like(root.get(field.getKey()), "%" + keywords[k] + "%"), field.getValue() * weights[k])
                            .otherwise(0));
                }
            }
            if (!keywordPredicates.isEmpty()) {
                predicates.add(cb.or(keywordPredicates.toArray(new Predicate[0])));
            }
            query.orderBy(cb.desc(points), cb.desc(root.get("createdAt")));
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        var candidates = knowledgeRepository.findAll(spec, PageRequest.of(0, Math.min(MAX_CANDIDATES, safe * 20))).getContent();
        Specification<NewstartKnowledgeItem> ownerSpec = (root, query, cb) -> {
            List<Predicate> predicates = evidencePredicates(root, cb);
            predicates.add(cb.equal(root.get("category"), OWNER_RULE));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        var owner = ownerRules(knowledgeRepository.findAll(ownerSpec, PageRequest.of(0, MAX_CANDIDATES)).getContent(), keywords, weights);
        var first = new java.util.LinkedHashSet<>(owner);
        var programs = programs(question);
        if (!programs.isEmpty()) {
            Specification<NewstartKnowledgeItem> officialSpec = (root, query, cb) -> {
                List<Predicate> predicates = evidencePredicates(root, cb);
                predicates.add(cb.equal(root.get("sourceType"), NewstartKnowledgeItem.SourceType.OFFICIAL_CURRENT));
                predicates.add(cb.or(programs.stream().map(p -> cb.like(root.get("title"), "%" + p + "%")).toArray(Predicate[]::new)));
                query.orderBy(cb.desc(root.get("createdAt")));
                return cb.and(predicates.toArray(new Predicate[0]));
            };
            first.addAll(programBasics(knowledgeRepository.findAll(officialSpec, PageRequest.of(0, MAX_CANDIDATES)).getContent(),
                    programs, keywords, weights));
        }
        return java.util.stream.Stream.concat(first.stream(),
                        rank(candidates, keywords, weights, safe + first.size()).stream().filter(i -> !first.contains(i)))
                .limit(safe).map(this::toResponse).toList();
    }

    /** 채무조정 제도 이름. 자료 제목에 적힌 꼴이다. */
    private static final List<String> PROGRAMS = List.of("부실차주", "부실우려", "워크아웃", "신속채무조정", "개인회생", "파산");
    private static final java.util.regex.Pattern OVERDUE = java.util.regex.Pattern.compile(
            "연체[^0-9]{0,6}(\\d{1,3})\\s?(일|개월|달)|(\\d{1,3})\\s?(일|개월|달)[^0-9]{0,4}연체");
    /** 다른 사람이 어떻게 됐는지를 묻는 말. 이때는 공식 자료를 앞세우지 않는다. */
    private static final java.util.regex.Pattern ASKS_CASES = java.util.regex.Pattern.compile("사례|후기|결과|경험");
    static final int BASICS_PER_PROGRAM = 2;

    /**
     * 질문에 나온 제도. 「연체 100일」처럼 기간만 말하면 90일(3개월)을 기준으로 부실차주·부실우려로 읽는다.
     * (원장 휴대폰 확인 2026-12-27: 「부실차주와 부실우려차주는 무엇이 다른가요」에 부실우려 자료만 여덟 건이 뽑혀 부실차주를 못 찾았다고 답했다.)
     */
    static List<String> programs(String question) {
        var named = PROGRAMS.stream().filter(question::contains).toList();
        if (named.size() < 2 && ASKS_CASES.matcher(question).find()) return List.of();
        if (!named.isEmpty()) return named;
        var overdue = OVERDUE.matcher(question);
        if (!overdue.find()) return List.of();
        boolean before = overdue.group(1) != null;
        int days = Integer.parseInt(overdue.group(before ? 1 : 3)) * ("일".equals(overdue.group(before ? 2 : 4)) ? 1 : 30);
        return List.of(days >= 90 ? "부실차주" : "부실우려");
    }

    /** 제도마다 제목에 그 이름이 든 공식 자료를 질문에 맞는 순으로 두 건씩. */
    static List<NewstartKnowledgeItem> programBasics(List<NewstartKnowledgeItem> items, List<String> programs, String[] keywords, int[] weights) {
        var official = items.stream().filter(i -> i.getSourceType() == NewstartKnowledgeItem.SourceType.OFFICIAL_CURRENT).toList();
        return programs.stream().flatMap(p -> rank(official.stream().filter(i -> contains(i.getTitle(), p)).toList(),
                keywords, weights, BASICS_PER_PROGRAM).stream()).distinct().toList();
    }

    /** 원장이 직접 정리한 상담 기준. 답이 자료끼리 다를 때 가장 먼저 보는 자료다. */
    static final String OWNER_RULE = "새출발 원장 기준";
    static final int OWNER_FIRST = 2;

    /**
     * 질문 낱말이 제목에 든 원장 기준을 앞자리에 둔다(원장 실사용 2026-12-25: 「부실차주는 재산이 어디까지 공제되나요」에
     * 제목이 「지역별·생계비 공제」인 원장 기준이 카페 질문 글들에 밀려 답에 쓰이지 않았다).
     */
    static List<NewstartKnowledgeItem> ownerRules(List<NewstartKnowledgeItem> items, String[] keywords, int[] weights) {
        return rank(items.stream().filter(i -> OWNER_RULE.equals(i.getCategory()))
                .filter(i -> java.util.Arrays.stream(keywords).anyMatch(k -> k.length() >= 2 && contains(headline(i), k)))
                .toList(), keywords, weights, OWNER_FIRST);
    }

    /** 「[비대면상담 원장기준] 2. 지역별·생계비 공제」에서 모든 제목에 똑같이 붙는 앞머리를 뺀 글. */
    private static String headline(NewstartKnowledgeItem item) {
        return item.getTitle() == null ? "" : item.getTitle().replaceFirst("^\\[[^\\]]*\\]\\s*", "");
    }

    /** 맞은 칸마다 주는 점수. */
    private static final java.util.Map<String, Integer> FIELD_POINTS = java.util.Map.of("title", 3, "tags", 2, "category", 1, "content", 1);

    private static List<Predicate> evidencePredicates(jakarta.persistence.criteria.Root<NewstartKnowledgeItem> root,
            jakarta.persistence.criteria.CriteriaBuilder cb) {
        List<Predicate> predicates = new ArrayList<>();
        predicates.add(cb.equal(root.get("status"), "ACTIVE"));
        for (String marker : NOT_EVIDENCE) predicates.add(cb.notLike(root.get("title"), "%" + marker + "%"));
        return predicates;
    }

    private static Predicate matches(jakarta.persistence.criteria.Root<NewstartKnowledgeItem> root,
            jakarta.persistence.criteria.CriteriaBuilder cb, String keyword) {
        return cb.or(FIELD_POINTS.keySet().stream().map(f -> cb.like(root.get(f), "%" + keyword + "%")).toArray(Predicate[]::new));
    }

    /** 키워드마다 몇 건에 나오는지 세어 무게를 정한다. 키워드가 하나면 셀 필요가 없다. */
    private int[] weights(String[] keywords) {
        int[] out = new int[keywords.length];
        java.util.Arrays.fill(out, 1);
        if (keywords.length < 2) return out;
        long total = knowledgeRepository.count((root, query, cb) -> cb.and(evidencePredicates(root, cb).toArray(new Predicate[0])));
        for (int k = 0; k < keywords.length; k++) {
            String keyword = keywords[k];
            long found = knowledgeRepository.count((root, query, cb) -> {
                List<Predicate> predicates = evidencePredicates(root, cb);
                predicates.add(matches(root, cb, keyword));
                return cb.and(predicates.toArray(new Predicate[0]));
            });
            out[k] = weight(total, found);
        }
        return out;
    }

    /** 드문 낱말일수록 무겁다: 전체의 절반에 나오면 2, 1/16이면 5. 대부분에 나오면 1. */
    static int weight(long total, long found) {
        int weight = 1;
        for (long n = Math.max(found, 1); n * 2 <= total; n *= 2) weight++;
        return weight;
    }

    /** 상담 근거가 아닌 수집 기록(본문 없이 제목·링크만 모은 색인, 수집 진행 메모). 검색에서 뺀다. */
    static final List<String> NOT_EVIDENCE = List.of("본문미확보", "[수집진행");
    static final int MAX_CANDIDATES = 200;

    /** 근거가 아닌 수집 기록을 빼고, 점수(제목 3·태그 2·분류 1·본문 1에 키워드 무게를 곱함) 높은 순으로. 같은 점수는 받은 순서(최신순) 그대로. */
    static List<NewstartKnowledgeItem> rank(List<NewstartKnowledgeItem> candidates, String[] keywords, int[] weights, int limit) {
        return candidates.stream()
                .filter(NewstartKnowledgeRetrievalService::evidence)
                .sorted(java.util.Comparator.comparingInt((NewstartKnowledgeItem i) -> score(i, keywords, weights)).reversed())
                .limit(limit)
                .toList();
    }

    static boolean evidence(NewstartKnowledgeItem item) {
        String title = item.getTitle() == null ? "" : item.getTitle();
        return NOT_EVIDENCE.stream().noneMatch(title::contains);
    }

    static int score(NewstartKnowledgeItem item, String[] keywords, int[] weights) {
        int score = 0;
        for (int k = 0; k < keywords.length; k++) {
            String kw = keywords[k];
            if (kw.length() < 2) continue;
            int points = 0;
            if (contains(item.getTitle(), kw)) points += 3;
            if (contains(item.getTags(), kw)) points += 2;
            if (contains(item.getCategory(), kw)) points += 1;
            if (contains(item.getContent(), kw)) points += 1;
            score += points * weights[k];
            if (organized(item) && contains(item.getTitle(), kw)) score += weights[k];
        }
        return score;
    }

    /** 카페에 올라온 질문·댓글 그대로가 아니라 정리하거나 확인한 자료인가. 제목이 맞은 낱말만큼 조금 더 앞에 둔다. */
    private static boolean organized(NewstartKnowledgeItem item) {
        return item.getSourceType() != null && switch (item.getSourceType()) {
            case CAFE_ARTICLE, CAFE_COMMENT, CHAT_DISCOVERY, REQUEST_DISCOVERY -> false;
            default -> true;
        };
    }

    private static boolean contains(String text, String keyword) {
        return text != null && text.contains(keyword);
    }

    /**
     * 특정 카테고리의 ACTIVE 지식 조회
     */
    public List<NewstartKnowledgeItemResponse> findActiveByCategory(String category, int limit) {
        Specification<NewstartKnowledgeItem> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("status"), "ACTIVE"));
            if (category != null && !category.isBlank()) {
                predicates.add(cb.equal(root.get("category"), category));
            }
            query.orderBy(cb.desc(root.get("createdAt")));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        Pageable pageable = PageRequest.of(0, limit);
        return knowledgeRepository.findAll(spec, PageRequest.of(0, limit)).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * 특정 소스 타입의 ACTIVE 지식 조회
     */
    public List<NewstartKnowledgeItemResponse> findActiveBySourceType(String sourceType, int limit) {
        return knowledgeRepository.findAllActive().stream()
                .filter(k -> k.getSourceType().name().equals(sourceType))
                .limit(limit)
                .map(this::toResponse)
                .toList();
    }

    /**
     * 감면율 카테고리의 핵심 지식 조회 (AI 답변용)
     */
    public List<NewstartKnowledgeItemResponse> getGamianCoreKnowledge(int limit) {
        return findActiveByCategory("감면율", limit);
    }

    /**
     * 현재 시점(effective_from <= today <= effective_to)에서 유효한 지식만 조회
     */
    public List<NewstartKnowledgeItemResponse> findCurrentlyEffective(int limit) {
        LocalDate today = LocalDate.now();
        Specification<NewstartKnowledgeItem> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("status"), "ACTIVE"));
            predicates.add(cb.lessThanOrEqualTo(root.get("effectiveFrom"), today));
            Predicate effectiveTo = cb.or(
                    cb.isNull(root.get("effectiveTo")),
                    cb.greaterThanOrEqualTo(root.get("effectiveTo"), today)
            );
            predicates.add(effectiveTo);
            query.orderBy(cb.desc(root.get("createdAt")));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return knowledgeRepository.findAll(spec, PageRequest.of(0, limit)).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * 키워드 기반 검색 + 유효성 검증
     */
    public List<NewstartKnowledgeItemResponse> searchEffectiveKnowledge(String query, int limit) {
        if (query == null || query.isBlank()) return List.of();

        String[] keywords = extractKeywords(query);
        if (keywords.length == 0) return List.of();

        LocalDate today = LocalDate.now();
        Specification<NewstartKnowledgeItem> spec = (root, crit, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("status"), "ACTIVE"));
            predicates.add(cb.lessThanOrEqualTo(root.get("effectiveFrom"), LocalDate.now()));
            predicates.add(cb.or(
                    cb.isNull(root.get("effectiveTo")),
                    cb.greaterThanOrEqualTo(root.get("effectiveTo"), LocalDate.now())
            ));

            List<Predicate> keywordPredicates = new ArrayList<>();
            for (String kw : keywords) {
                if (kw.length() < 2) continue;
                String pattern = "%" + kw + "%";
                Predicate titleLike = cb.like(root.get("title"), "%" + kw + "%");
                Predicate contentLike = cb.like(root.get("content"), "%" + kw + "%");
                Predicate tagLike = cb.like(root.get("tags"), "%" + kw + "%");
                Predicate categoryLike = cb.like(root.get("category"), "%" + kw + "%");
                keywordPredicates.add(cb.or(titleLike, contentLike, tagLike, categoryLike));
            }
            if (!keywordPredicates.isEmpty()) {
                predicates.add(cb.or(keywordPredicates.toArray(new Predicate[0])));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return knowledgeRepository.findAll(spec, PageRequest.of(0, limit)).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * 관련 실제 사례 조회 (AI 답변 보강용)
     */
    public List<NewstartEmpiricalCaseResponse> findRelatedCases(
            Long debtMin, Long debtMax,
            Long incomeMin, Long incomeMax,
            Integer ageMin, Integer ageMax,
            String householdType,
            int limit) {

        Specification<NewstartEmpiricalCase> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (debtMin != null) predicates.add(cb.greaterThanOrEqualTo(root.get("debtTotal"), debtMin));
            if (debtMax != null) predicates.add(cb.lessThanOrEqualTo(root.get("debtTotal"), debtMax));
            if (incomeMin != null) predicates.add(cb.greaterThanOrEqualTo(root.get("income2025"), incomeMin));
            if (incomeMax != null) predicates.add(cb.lessThanOrEqualTo(root.get("income2025"), incomeMax));
            if (ageMin != null) predicates.add(cb.greaterThanOrEqualTo(root.get("age"), ageMin));
            if (ageMax != null) predicates.add(cb.lessThanOrEqualTo(root.get("age"), ageMax));
            if (householdType != null && !householdType.isBlank()) {
                predicates.add(cb.equal(root.get("householdType"), householdType));
            }
            predicates.add(cb.isNotNull(root.get("finalReductionRate")));

            query.orderBy(cb.desc(root.get("writtenAt")));
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return empiricalCaseRepository.findAll(spec, PageRequest.of(0, limit)).stream()
                .map(this::toCaseResponse)
                .toList();
    }

    /**
     * 실제 감면율이 확인된 사례만 조회
     */
    public List<NewstartEmpiricalCaseResponse> findCasesWithActualRate(int limit) {
        return empiricalCaseRepository.findWithActualReductionRate().stream()
                .limit(limit)
                .map(this::toCaseResponse)
                .toList();
    }

    /**
     * 유사 조건의 실제 사례 찾기 (채무/소득/연령/가구형 근사)
     */
    public List<NewstartEmpiricalCaseResponse> findSimilarCases(
            Long debtTotal, Long income2025, Integer age, String householdType,
            int tolerance, int limit) {

        Specification<NewstartEmpiricalCase> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (debtTotal != null) {
                predicates.add(cb.between(root.get("debtTotal"),
                        debtTotal - (debtTotal * 30 / 100),
                        debtTotal + (debtTotal * 30 / 100)));
            }
            if (income2025 != null) {
                predicates.add(cb.between(root.get("income2025"),
                        income2025 - (income2025 * 30 / 100),
                        income2025 + (income2025 * 30 / 100)));
            }
            if (age != null) {
                predicates.add(cb.between(root.get("age"), age - 5, age + 5));
            }
            if (householdType != null && !householdType.isBlank()) {
                predicates.add(cb.equal(root.get("householdType"), householdType));
            }
            predicates.add(cb.isNotNull(root.get("finalReductionRate")));

            query.orderBy(cb.desc(root.get("writtenAt")));
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return empiricalCaseRepository.findAll(spec, PageRequest.of(0, limit)).stream()
                .map(this::toCaseResponse)
                .toList();
    }

    /**
     * Knowledge Gap 감지 - 질문에서 Wiki에 없는 정보 발견 시 기록
     */
    @Transactional
    public KnowledgeGapReport detectGap(String question, String aiAnswer, List<Long> usedKnowledgeIds) {
        // 사용된 지식의 카테고리/태그 분석
        // 질문에서 키워드 추출
        // 기존 ACTIVE 지식과 매칭 여부 확인
        // 매칭 안 되면 Gap 리포트 생성

        String[] keywords = extractKeywords(question);
        int matched = 0;
        for (String kw : keywords) {
            if (kw.length() < 2) continue;
            List<NewstartKnowledgeItem> matches = knowledgeRepository
                    .findByStatusAndSourceType(NewstartKnowledgeItem.KnowledgeStatus.ACTIVE,
                            NewstartKnowledgeItem.SourceType.OFFICIAL_CURRENT); // 예시
            if (!matches.isEmpty()) matched++;
        }

        return KnowledgeGapReport.builder()
                .question(question)
                .keywords(keywords)
                .matchedKnowledgeCount(matched)
                .gapSeverity(matched == 0 ? "HIGH" : matched < 2 ? "MEDIUM" : "LOW")
                .usedKnowledgeIds(usedKnowledgeIds)
                .aiAnswer(aiAnswer)
                .recommendedAction(matched == 0 ? "NEW_KNOWLEDGE_REQUIRED" : "PARTIAL_COVERAGE")
                .build();
    }

    private static final java.util.regex.Pattern PARTICLE = java.util.regex.Pattern.compile(
            "(?<=[가-힣]{2})(?:에서는|에서|에게|으로는|으로|까지|부터|이나|하고|와|과|을|를|은|는|이|가|도|의|에|로)$");
    private static final java.util.regex.Pattern ASKING = java.util.regex.Pattern.compile(
            "(?:이|가)?(?:가능한|가능할|받았|되었|하였|되는|하는|되|하|받을|받|있|없|인|될|할|됐|했|돼|해|됩|합|입)?"
                    + "(?:나요|가요|까요|세요|습니까|습니다|니까|니다|요|줘)$");
    /** 「폐업했는데」→「폐업」, 「신청하면」→「신청」. 앞에 두 글자 넘게 남을 때만 뗀다. */
    private static final java.util.regex.Pattern ENDING = java.util.regex.Pattern.compile(
            "(?<=[가-힣]{2})(?:했는데|됐는데|하였는데|되었는데|했어|됐어|했다가|했을|하면|되면|하려면|하려고|할때|했을때|받을|받는|받은|받고|받으면|인데|할|한|될|된)$");
    /** 자료에는 줄여 쓴 말로 더 많이 적혀 있는 낱말. */
    private static final java.util.Map<String, String> ALSO = java.util.Map.of("부실우려차주", "부실우려", "자동차", "차량");
    private static final java.util.Set<String> COMMON = java.util.Set.of("받을", "어떻게", "언제", "얼마나", "얼마", "무엇",
            "무슨", "어떤", "알려", "찾아", "하면", "되면", "저는", "제가", "저도", "경우", "혹시", "지금", "그럼", "그러면", "그런데",
            "있는", "없는", "하는", "되는", "있으면", "없으면", "되기", "전에", "나서", "쓰게", "못하게", "들어", "들어가", "뭔가", "사례", "자료", "질문", "답변", "지피지기", "새출발", "새출발기금", "관련", "대해", "대한");

    /**
     * 말로 물은 질문에서 핵심 낱말만 남긴다: 묻는 말끝(「감면되나요」→「감면」)과 흔한 말을 빼고 조사(「공제를」→「공제」)를 뗀다. 남는 낱말이 없으면 원래 낱말 그대로.
     * (2026-12-22: 「둘 다 받을 수 있나요」로 물으면 「받을」이 들어간 댓글이 실제 사례보다 위에 왔다.)
     */
    static String[] extractKeywords(String text) {
        if (text == null) return new String[0];
        var words = java.util.Arrays.stream(text.replaceAll("[^가-힣a-zA-Z0-9]", " ").split("\\s+"))
                .filter(s -> s.length() >= 2).toList();
        var core = words.stream().map(w -> ASKING.matcher(w).replaceFirst(""))
                .map(w -> ENDING.matcher(w).replaceFirst(""))
                .map(w -> PARTICLE.matcher(w).replaceFirst(""))
                .filter(w -> w.length() >= 2 && !COMMON.contains(w))
                .flatMap(w -> java.util.stream.Stream.of(w, ALSO.getOrDefault(w, w))).distinct().toArray(String[]::new);
        return core.length > 0 ? core : words.toArray(String[]::new);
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

    private NewstartEmpiricalCaseResponse toCaseResponse(NewstartEmpiricalCase c) {
        return NewstartEmpiricalCaseResponse.builder()
                .caseId(c.getCaseId())
                .articleId(c.getArticleId())
                .boardName(c.getBoardName())
                .title(c.getTitle())
                .authorNickname(c.getAuthorNickname())
                .authorGrade(c.getAuthorGrade())
                .writtenAt(c.getWrittenAt())
                .viewCount(c.getViewCount())
                .debtTotal(c.getDebtTotal())
                .debtBreakdown(c.getDebtBreakdown())
                .debtSecured(c.getDebtSecured())
                .debtUnsecured(c.getDebtUnsecured())
                .debtAcquiredByFund(c.getDebtAcquiredByFund())
                .assetProperty(c.getAssetProperty())
                .assetVehicle(c.getAssetVehicle())
                .assetFinancial(c.getAssetFinancial())
                .householdType(c.getHouseholdType())
                .dependents(c.getDependents())
                .age(c.getAge())
                .income2025(c.getIncome2025())
                .incomeCurrent(c.getIncomeCurrent())
                .employmentStatus(c.getEmploymentStatus())
                .businessStatus(c.getBusinessStatus())
                .applicationType(c.getApplicationType())
                .predictedReductionRate(c.getPredictedReductionRate())
                .finalReductionRate(c.getFinalReductionRate())
                .tempReductionRate(c.getTempReductionRate())
                .predictedRepaymentAmount(c.getPredictedRepaymentAmount())
                .finalRepaymentAmount(c.getFinalRepaymentAmount())
                .repaymentPeriodMonths(c.getRepaymentPeriodMonths())
                .gracePeriodMonths(c.getGracePeriodMonths())
                .monthlyPayment(c.getMonthlyPayment())
                .contentRaw(c.getContentRaw())
                .managerPrediction(c.getManagerPrediction())
                .authorFollowupResult(c.getAuthorFollowupResult())
                .predictionVsActual(c.getPredictionVsActual())
                .specialCircumstances(c.getSpecialCircumstances())
                .keyInsights(c.getKeyInsights())
                .sourceUrl(c.getSourceUrl())
                .collectedAt(c.getCollectedAt())
                .createdAt(KstTime.toKst(c.getCreatedAt()))
                .updatedAt(KstTime.toKst(c.getUpdatedAt()))
                .build();
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class KnowledgeGapReport {
        private String question;
        private String[] keywords;
        private int matchedKnowledgeCount;
        private String gapSeverity; // HIGH, MEDIUM, LOW
        private List<Long> usedKnowledgeIds;
        private String aiAnswer;
        private String recommendedAction; // NEW_KNOWLEDGE_REQUIRED, PARTIAL_COVERAGE, SUFFICIENT
    }
}