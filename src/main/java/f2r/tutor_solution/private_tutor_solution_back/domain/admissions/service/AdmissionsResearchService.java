package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.config.AdmissionsEmbeddingProperties;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.entity.AdmissionsArticle;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.entity.AdmissionsConflict;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.entity.AdmissionsKnowledgeItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.entity.AdmissionsOfficialMaterial;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.repository.AdmissionsArticleRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.repository.AdmissionsConflictRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.repository.AdmissionsKnowledgeItemRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.repository.AdmissionsOfficialMaterialRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 입시상담 가이드 강제 조사 사다리 (STEP1..5).
 *
 * <p>지피지기의 {@code JipijigiResearchService} 구조를 입시 도메인으로 재구성:
 * <ul>
 *   <li>STEP1: 입시 DB — ACTIVE + OFFICIAL + 확정(2027) 자료 우선</li>
 *   <li>STEP2: 입시 DB — ACTIVE + OFFICIAL + 계획(2028) 자료 ("계획 단계" 명시)</li>
 *   <li>STEP3: 공식자료 원문 (admissions_official_materials)</li>
 *   <li>STEP4: 유튜브 의견 — 별도 섹션으로만 표시, 확정 사실 답변에 사용 금지</li>
 *   <li>STEP5: 충돌대장 — OPEN 항목은 "확인 중" 안내</li>
 *   <li>STEP6: F2R 「바뀌는 입시」 해설 글 — 공식 근거와 나눠 참고로 붙이고 글 주소를 출처로 단다</li>
 * </ul>
 *
 * <p>모델 자체 지식으로 답변하지 않는다: 모든 근거는 실제 입시 DB 조회 결과만 사용.
 * NewStart 지피지기 DB를 검색하거나 NewStart 상담 데이터를 참조하지 않는다.
 *
 * <p>검증 보류·충돌·출처 미확인 자료가 확정 사실로 답변에 사용되지 않도록 한다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdmissionsResearchService {

    private static final int PER_STEP_LIMIT = 8;
    private static final int CASE_CANDIDATE_WINDOW = PER_STEP_LIMIT * 20;

    // 조사 단계 번호
    static final int STEP_CONFIRMED = 1;   // 2027 확정 공식자료
    static final int STEP_PLANNED = 2;     // 2028 계획 공식자료
    static final int STEP_OFFICIAL_DOC = 3; // 공식자료 원문
    static final int STEP_YOUTUBE = 4;     // 유튜브 의견 (별도 분류)
    static final int STEP_CONFLICT = 5;    // 충돌대장
    static final int STEP_ARTICLE = 6;     // F2R 「바뀌는 입시」 해설 글 (참고)
    static final int STEP_GUIDE = 9;       // 답변 형식 안내문(GUIDE) — 근거 아님

    private final AdmissionsKnowledgeItemRepository knowledgeRepository;
    private final AdmissionsOfficialMaterialRepository materialRepository;
    private final AdmissionsConflictRepository conflictRepository;
    private final AdmissionsEmbeddingProperties embeddingProps;
    private final AdmissionsEmbeddingClient embeddingClient;
    private final AdmissionsVectorIndex vectorIndex;
    private final f2r.tutor_solution.private_tutor_solution_back.domain.admissions.repository.AdmissionsTypeRepository typeRepository;
    private final f2r.tutor_solution.private_tutor_solution_back.domain.admissions.repository.AdmissionsScheduleRepository scheduleRepository;
    private final AdmissionsArticleRepository articleRepository;

    @Getter
    @Builder
    public static class Evidence {
        private final int stepNo;
        private final SourceClass sourceClass;
        private final String refId;
        private final String refUrl;
        private final String title;
        private final String excerpt;
        private final String note;
        /** 적용 학년도 (2027/2028). */
        private final Integer academicYear;
        /** true=확정자료, false=계획자료. */
        private final Boolean yearConfirmed;
    }

    public enum SourceClass {
        /** 공식 모집요강·입학처 자료 (확정) */
        OFFICIAL_CONFIRMED,
        /** 공식 자료 (계획 단계 — 2028) */
        OFFICIAL_PLANNED,
        /** 공식자료 원문 */
        OFFICIAL_DOCUMENT,
        /** 유튜브 의견 — 확정 사실 답변에 사용 금지 */
        YOUTUBE_OPINION,
        /** 충돌 중인 정보 — "확인 중" 안내 */
        CONFLICT_INFO,
        /** 답변 형식 안내문(GUIDE) — 사실 근거가 아니며 출처로 표시하지 않는다 */
        GUIDE_NOTE,
        /** 사설 미러본(공식 원본 미확보) — 공식 자료로 표시하거나 확정 근거로 쓰지 않는다 */
        UNVERIFIED_MIRROR,
        /** 대학 입학처가 공식 게시한 지난해(2026학년도) 입시결과 — 올해 결과가 아님을 밝혀야 한다 */
        OFFICIAL_PRIOR_RESULT,
        /** F2R 「바뀌는 입시」 해설 글 — 공식 자료를 정리한 F2R 해설. 공식 근거와 나눠 참고로 쓰고 글 주소를 출처로 단다 */
        F2R_ARTICLE
    }

    @Getter
    @Builder
    public static class ResearchPack {
        private final String question;
        private final List<Evidence> confirmedHits;  // STEP1 2027 확정
        private final List<Evidence> plannedHits;    // STEP2 2028 계획
        private final List<Evidence> officialDocHits; // STEP3 원문
        private final List<Evidence> youtubeHits;    // STEP4 유튜브 (별도)
        private final List<Evidence> conflictHits;   // STEP5 충돌
        private final List<Evidence> guideHits;      // GUIDE 안내문 (근거 아님)
        private final List<Evidence> articleHits;    // STEP6 F2R 바뀌는 입시 해설 글 (참고)
        private final List<String> gapNotes;
        /** 확정 자료가 있는지 (없으면 "모른다"고 답변). */
        public boolean hasConfirmedEvidence() {
            return !confirmedHits.isEmpty();
        }
    }

    public ResearchPack research(String questionText) {
        return research(questionText, null);
    }

    /**
     * @param academicYearFilter null이면 전체, 2027 또는 2028로 필터.
     */
    public ResearchPack research(String questionText, Integer academicYearFilter) {
        List<String> keywords = keywordsOf(questionText);
        List<String> gaps = new ArrayList<>();
        // 질문 임베딩은 한 번만 만든다. 서버가 느리거나 죽어 있어도 지연은 한 번(타임아웃)로 끝나고 키워드 검색으로 전환된다.
        float[] queryVec = embedQuestion(questionText);

        // STEP1 — 2027 확정 공식자료 (ACTIVE + OFFICIAL + year_confirmed=TRUE)
        List<Evidence> confirmed = searchKnowledgeEvidence(questionText, keywords, true, academicYearFilter, queryVec, STEP_CONFIRMED, SourceClass.OFFICIAL_CONFIRMED);
        if (confirmed.isEmpty()) {
            gaps.add("STEP1 2027 확정 공식자료: 키워드 일치 ACTIVE 자료 없음");
        }

        // STEP2 — 2028 계획 공식자료 (ACTIVE + OFFICIAL + year_confirmed=FALSE)
        List<Evidence> planned = searchKnowledgeEvidence(questionText, keywords, false, academicYearFilter, queryVec, STEP_PLANNED, SourceClass.OFFICIAL_PLANNED);
        if (!planned.isEmpty()) {
            gaps.add("STEP2 2028 계획자료 " + planned.size() + "건 — 답변 시 '계획 단계' 명시 필수");
        }

        // STEP3 — 공식자료 원문
        List<Evidence> officialDocs = searchOfficialMaterials(keywords, academicYearFilter, questionText);

        // STEP4 — 유튜브 의견 (별도 분류, 확정 답변에 사용 금지)
        // 대학명·학년도·일정 같은 공통어만 있는 질문(예: "강원대 수시 원서접수 일정")은 해석 영상이 보탤 내용이 없어 찾지 않는다.
        List<Evidence> youtube = searchYoutubeKnowledge(youtubeTopicKeywords(keywords), academicYearFilter);
        if (!youtube.isEmpty()) {
            gaps.add("STEP4 유튜브 의견 " + youtube.size() + "건 — 보조 설명으로만 사용, 확정 사실 인용 금지");
        }

        // STEP5 — 충돌대장 (OPEN)
        List<Evidence> conflicts = searchOpenConflicts(keywords, academicYearFilter);
        if (!conflicts.isEmpty()) {
            gaps.add("STEP5 충돌 " + conflicts.size() + "건 — 관련 주제는 확정 답변 금지, '확인 중' 안내");
        }

        List<Evidence> guides = searchGuides(keywords);

        // STEP6 — F2R 「바뀌는 입시」 해설 글 (공개된 글만, 질문 때마다 DB에서 읽어 새 글이 바로 반영된다)
        List<Evidence> articles = searchArticles(keywords);
        if (!articles.isEmpty()) {
            gaps.add("STEP6 F2R 해설 글 " + articles.size() + "건 — 공식 근거와 나눠 참고로 쓰고 글 주소를 출처로 단다");
        }

        return ResearchPack.builder()
                .question(questionText)
                .guideHits(guides)
                .articleHits(articles)
                .confirmedHits(confirmed)
                .plannedHits(planned)
                .officialDocHits(officialDocs)
                .youtubeHits(youtube)
                .conflictHits(conflicts)
                .gapNotes(gaps)
                .build();
    }

    // ── keyword helpers (지피지기 패턴) ──────────────────────────────

    private static final java.util.Set<String> STOPWORDS = java.util.Set.of(
            "어떻게", "어떤", "무엇", "언제", "어디", "얼마", "하나요", "해야", "할까",
            "있나", "있나요", "있는", "없나", "궁금", "궁금합니다", "알려", "알려주세요",
            "관련", "경우", "정말", "혹시", "지금", "현재", "그리고", "하지만", "합니다",
            "입니다", "있습니다", "대한", "위해", "통해", "가능", "입시", "대입");

    private static final String[] PARTICLES = {
            "으로부터", "에서는", "에게서", "이라고", "라고", "으로", "에서", "에게",
            "부터", "까지", "처럼", "한테", "이나", "이면", "라면", "이며", "이고",
            "하면", "하고", "은요", "는요", "를", "을", "은", "는", "이", "가",
            "의", "에", "도", "만", "로", "과", "와", "고", "며"};

    /** 입시 도메인 동의어 — 질문 표현과 자료 용어가 다를 때 검색어 확장. */
    private static final String[][] SYNONYMS = {
            {"수시", "수시모집"},
            {"정시", "정시모집"},
            {"학종", "학생부종합", "학생부종합전형"},
            {"교과", "학생부교과", "학생부교과전형"},
            {"논술", "논술전형"},
            {"수능최저", "수능", "최저학력기준"},
            {"원서접수", "원서", "접수"},
            {"모집요강", "요강", "모집"},
            {"경쟁률", "경쟁"},
    };

    List<String> keywordsOf(String text) {
        if (text == null) return List.of();
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        for (String raw : text.replaceAll("[^가-힣a-zA-Z0-9]", " ").split("\\s+")) {
            String t = stripParticle(raw);
            if (t.length() < 2 || STOPWORDS.contains(t) || STOPWORDS.contains(raw)) continue;
            out.add(t);
        }
        for (String[] syn : SYNONYMS) {
            for (String trigger : syn[0].split("\\|")) {
                if (text.contains(trigger)) {
                    for (int i = 1; i < syn.length; i++) out.add(syn[i]);
                    break;
                }
            }
        }
        return out.stream().limit(16).toList();
    }

    static String stripParticle(String token) {
        // 숫자가 포함된 토큰은 '도'를 떼지 않는다("2027학년도"의 '도'는 조사가 아님). 나머지 조사는 바로 앞이 한글일 때만 뗀다
        // ("5등급제는" → "5등급제", 2026-12-02 검색 시험에서 "5등급제는 고1만 …" 질문이 제도 항목을 못 찾던 문제).
        boolean hasDigit = false;
        for (int i = 0; i < token.length(); i++) {
            if (Character.isDigit(token.charAt(i))) {
                hasDigit = true;
                break;
            }
        }
        if (hasDigit) {
            for (String p : PARTICLES) {
                if (p.equals("도") || token.length() - p.length() < 2 || !token.endsWith(p)) continue;
                char before = token.charAt(token.length() - p.length() - 1);
                return before >= '가' && before <= '힣' ? token.substring(0, token.length() - p.length()) : token;
            }
            return token;
        }
        for (String p : PARTICLES) {
            if (token.length() - p.length() >= 2 && token.endsWith(p)) {
                return token.substring(0, token.length() - p.length());
            }
        }
        return token;
    }

    private static boolean approvedLinkedSource(AdmissionsKnowledgeItem k) {
        return k.getSource()==null || (k.getSource().getStatus()==AdmissionsKnowledgeItem.KnowledgeStatus.ACTIVE
                && java.util.Objects.equals(k.getSource().getAcademicYear(),k.getAcademicYear()));
    }

    // ── STEP1/2: 지식 항목 검색 — 구조화 필터 → 키워드 → (벡터 재정렬·관련성 하한) ──────────

    private float[] embedQuestion(String questionText) {
        if (!embeddingProps.isEnabled() || !vectorIndex.isReady()) return null;
        return embeddingClient.embed(questionText);
    }

    private List<Evidence> searchKnowledgeEvidence(String questionText, List<String> keywords, boolean confirmedOnly,
                                                   Integer yearFilter, float[] queryVec, int stepNo, SourceClass cls) {
        return searchKnowledgeItems(questionText, keywords, confirmedOnly, yearFilter, queryVec).stream()
                .map(k -> toEvidence(k, stepNo, cls, keywords))
                .toList();
    }

    /**
     * 벡터는 후보를 찾아오지 않고, 구조화 필터를 통과한 후보의 순서만 정한다.
     * 키워드 일치가 없는 후보는 코사인 유사도가 하한({@code minSimilarity}) 이상일 때만 근거가 된다.
     */
    List<AdmissionsKnowledgeItem> searchKnowledgeItems(String questionText, List<String> keywords,
                                                       boolean confirmedOnly, Integer yearFilter, float[] queryVec) {
        List<AdmissionsKnowledgeItem> eligible = eligibleItems(questionText, confirmedOnly, yearFilter);
        if (eligible.isEmpty()) return List.of();

        java.util.Map<Long, Double> sims = new java.util.HashMap<>();
        if (queryVec != null) {
            int limit = Math.max(embeddingProps.getVectorLimit(), vectorIndex.size());
            for (AdmissionsVectorIndex.VectorHit h : vectorIndex.search(queryVec, limit)) {
                sims.put(h.getKnowledgeId(), h.getSimilarity());
            }
        }
        double minSim = embeddingProps.getMinSimilarity();
        java.util.Map<Long, Double> likeScores = new java.util.HashMap<>();
        double maxLike = 1.0;
        for (AdmissionsKnowledgeItem k : eligible) {
            double like = keywordHits(keywords, k.getTitle(), k.getTags(), k.getCategory()) * 2.0
                    + keywordHits(keywords, stripFieldLabels(k.getContent()));
            likeScores.put(k.getKnowledgeId(), like);
            maxLike = Math.max(maxLike, like);
        }
        final double maxLikeF = maxLike;
        double likeW = embeddingProps.getLikeWeight();
        double vecW = embeddingProps.getVectorWeight();
        List<AdmissionsKnowledgeItem> ranked = eligible.stream()
                .filter(k -> likeScores.get(k.getKnowledgeId()) > 0
                        || (queryVec != null && sims.getOrDefault(k.getKnowledgeId(), -1.0) >= minSim))
                .sorted(Comparator.comparingDouble((AdmissionsKnowledgeItem k) -> {
                    double likeNorm = likeScores.get(k.getKnowledgeId()) / maxLikeF;
                    if (queryVec == null) return likeNorm;
                    double vecNorm = (sims.getOrDefault(k.getKnowledgeId(), 0.0) + 1.0) / 2.0;
                    return likeW * likeNorm + vecW * vecNorm;
                }).reversed())
                .toList();
        boolean universityMentioned = !mentionedUniversityIds(questionText).isEmpty()
                || !mentionedUniversityNames(questionText).isEmpty();
        return policyFirst(ranked, likeScores, universityMentioned, PER_STEP_LIMIT);
    }

    /**
     * 대학을 말하지 않은 질문에서는 키워드가 맞는 제도 항목(교육부·평가원·대교협 발표, dedupKey {@code official:})을 앞에 둔다.
     * 벡터 가중치가 커서 대학별 시행계획 행이 제도 항목을 상위 목록 밖으로 밀어내던 문제(2026-11-22 "2028 수능은 어떻게 바뀌나요?"
     * → 연세대 행만 근거)를 막는다. 대학을 말한 질문은 순위를 바꾸지 않는다.
     */
    static List<AdmissionsKnowledgeItem> policyFirst(List<AdmissionsKnowledgeItem> ranked, java.util.Map<Long, Double> likeScores,
                                                     boolean universityMentioned, int limit) {
        if (universityMentioned) return ranked.stream().limit(limit).toList();
        List<AdmissionsKnowledgeItem> policy = new ArrayList<>();
        List<AdmissionsKnowledgeItem> rest = new ArrayList<>();
        for (AdmissionsKnowledgeItem k : ranked) {
            boolean general = isNationalPolicy(k) && likeScores.getOrDefault(k.getKnowledgeId(), 0.0) > 0;
            (general ? policy : rest).add(k);
        }
        policy.addAll(rest);
        return policy.stream().limit(limit).toList();
    }

    /**
     * 교육부·평가원·대교협 등 국가 제도 항목(dedupKey {@code official:R…} 등). 대학별 2028 시행계획 요약({@code official:U…})은
     * 같은 접두어를 쓰지만 대학 자료라 제외한다(2026-12-02 "5등급제는 고1만 적용되나요?"에서 대학별 5등급 반영 방법이 제도 항목을 밀어냄).
     */
    static boolean isNationalPolicy(AdmissionsKnowledgeItem k) {
        String key = k.getDedupKey();
        return key != null && key.startsWith(AdmissionsDataLoader.OFFICIAL_KNOWLEDGE_PREFIX)
                && !key.startsWith(AdmissionsDataLoader.OFFICIAL_KNOWLEDGE_PREFIX + "U");
    }

    private static final java.util.regex.Pattern FIELD_LABELS = java.util.regex.Pattern.compile(
            "(모집인원|지원자격|전형방법|수능최저|제출서류|근거 자료|일정 원문|기간):");

    /**
     * 본문의 항목 이름("전형방법:" 등)은 모든 항목에 있는 틀이라 키워드 일치로 세지 않는다.
     * (예: "강아지 훈련 방법" 질문이 모든 전형 항목의 "전형방법:" 줄에 걸려 근거가 붙는 문제 방지)
     */
    static String stripFieldLabels(String content) {
        return content == null ? "" : FIELD_LABELS.matcher(content).replaceAll(" ");
    }

    /** 구조화 필터를 통과한 ACTIVE 지식 항목 (상태·출처·원본 행·학년도·수시/정시·캠퍼스·대학). */
    private List<AdmissionsKnowledgeItem> eligibleItems(String questionText, boolean confirmedOnly, Integer yearFilter) {
        Specification<AdmissionsKnowledgeItem> spec = (root, query, cb) -> {
            List<Predicate> base = new ArrayList<>();
            base.add(cb.equal(root.get("status"), AdmissionsKnowledgeItem.KnowledgeStatus.ACTIVE));
            base.add(cb.equal(root.get("sourceClass"), AdmissionsKnowledgeItem.SourceClass.OFFICIAL));
            // GUIDE(답변 형식 안내문)는 사실 근거가 아니다
            base.add(cb.equal(root.get("role"), AdmissionsKnowledgeItem.Role.FACT));
            base.add(cb.equal(root.get("yearConfirmed"), confirmedOnly));
            if (yearFilter != null) {
                base.add(cb.equal(root.get("academicYear"), yearFilter));
            }
            return cb.and(base.toArray(new Predicate[0]));
        };
        java.util.Set<Long> activeTypes = new java.util.HashSet<>();
        typeRepository.findAll().forEach(t -> {
            if (t.getStatus() == AdmissionsKnowledgeItem.KnowledgeStatus.ACTIVE) activeTypes.add(t.getAdmissionTypeId());
        });
        java.util.Set<Long> activeSchedules = new java.util.HashSet<>();
        scheduleRepository.findAll().forEach(sc -> {
            if (sc.getStatus() == AdmissionsKnowledgeItem.KnowledgeStatus.ACTIVE) activeSchedules.add(sc.getScheduleId());
        });
        List<AdmissionsKnowledgeItem> approved = knowledgeRepository.findAll(spec).stream()
                .filter(AdmissionsResearchService::approvedLinkedSource)
                .filter(k -> backingRowActive(k, activeTypes, activeSchedules))
                .toList();

        // 질문이 대학을 말했으면 그 대학의 항목만 남긴다 (대학명 유사성으로 인한 오검색 방지).
        // 대학 판별은 수시/정시·캠퍼스 필터 이전에 한다 — 그 대학에 해당 캠퍼스·전형 자료가 없을 때
        // 다른 대학 자료로 대신 답하지 않고 근거 없음이 되게 하기 위해서다.
        // 승인된 항목이 하나도 없는 대학을 말한 경우에도 다른 대학으로 대체되지 않도록 전체 대학 기준으로 판별한다.
        java.util.Set<Long> mentioned = mentionedUniversityIds(questionText);
        java.util.List<String> mentionedNames = mentionedUniversityNames(questionText);
        return approved.stream()
                .filter(k -> (mentioned.isEmpty() && mentionedNames.isEmpty())
                        || (k.getSource() != null && k.getSource().getUniversity() != null
                        && mentioned.contains(k.getSource().getUniversity().getUniversityId()))
                        || policyNamesUniversity(k, mentionedNames))
                .filter(k -> AdmissionsFactSearchService.trackAllowed(questionText, k.getSource()))
                .filter(k -> AdmissionsFactSearchService.campusAllowed(questionText, k.getSource(), k.getTitle()))
                .filter(k -> !AdmissionsFactSearchService.branchNotAsked(questionText, k.getTitle()))
                .toList();
    }

    /**
     * 전형·일정 행에서 만든 항목은 원본 행이 아직 ACTIVE일 때만 근거가 된다(원본 ARCHIVED·삭제 시 차단).
     * 자료(제목·URL) 행에서 만든 항목은 내용 없는 사실로 쓰이지 않도록 항상 제외한다.
     */
    private static boolean backingRowActive(AdmissionsKnowledgeItem k, java.util.Set<Long> activeTypes,
                                            java.util.Set<Long> activeSchedules) {
        String key = k.getDedupKey();
        if (key == null) return true;
        if (key.startsWith("material:")) return false;
        // 지난해 입시결과 항목은 이 일반 검색에 섞지 않는다(올해 모집인원 질문에 지난해 숫자가 섞이지 않게).
        // 입시결과는 질문이 경쟁률·입결·충원·합격 가능성을 물을 때만 AdmissionsFactSearchService가 원본 행에서 직접 근거로 만든다.
        if (key.startsWith("prior:")) return false;
        if (key.startsWith("type:")) return activeTypes.contains(lastId(key));
        if (key.startsWith("schedule:")) return activeSchedules.contains(lastId(key));
        return true;
    }

    private static Long lastId(String dedupKey) {
        try {
            return Long.valueOf(dedupKey.substring(dedupKey.lastIndexOf(':') + 1));
        } catch (NumberFormatException e) {
            return -1L;
        }
    }

    private Evidence toEvidence(AdmissionsKnowledgeItem k, int stepNo, SourceClass cls, List<String> keywords) {
        String sourceInfo = k.getSource() != null
                ? k.getSource().getIssuer() + " / " + k.getSource().getTitle()
                : (k.getSourceUrl() != null ? k.getSourceUrl() : "출처 미확인");
        return Evidence.builder()
                .stepNo(stepNo)
                .sourceClass(cls)
                .refId("knowledge:" + k.getKnowledgeId())
                .refUrl(k.getSource() != null ? k.getSource().getDocumentUrl() : k.getSourceUrl())
                .title(k.getTitle())
                .excerpt(relevantExcerpt(k.getContent(), keywords, EXCERPT_CHARS))
                .note(sourceInfo + (k.getYearConfirmed() ? " (2027 확정)" : " (2028 계획)"))
                .academicYear(k.getAcademicYear())
                .yearConfirmed(k.getYearConfirmed())
                .build();
    }

    // ── STEP3: 공식자료 원문 ─────────────────────────────────────────

    List<Evidence> searchOfficialMaterials(List<String> keywords, Integer yearFilter) {
        return searchOfficialMaterials(keywords, yearFilter, null);
    }

    /** 질문이 가리킨 대학의 id들(정식명·줄임말·입시 문맥의 한 글자 줄임말). 자료가 등록된 대학만 대상이다. */
    /**
     * 대학 원문 행에 묶이지 않은 제도 항목(dedupKey {@code official:}, 출처 자료 없음) 가운데 질문한 대학 이름이 제목·태그·본문에
     * 나오는 항목. 대학을 말한 질문은 그 대학 자료만 남기는데, 이 규칙 때문에 "서강대도 2028 권장과목이 있나요?"가
     * "서강대·성균관대는 권장과목이 없다"는 제도 항목을 못 찾던 문제(2026-11-23) 방지. 다른 대학 자료로 대신 답하지 않도록
     * 그 대학 이름이 나오는 제도 항목만 허용한다.
     */
    static boolean policyNamesUniversity(AdmissionsKnowledgeItem k, java.util.Collection<String> universityNames) {
        if (k == null || universityNames == null || universityNames.isEmpty() || k.getSource() != null) return false;
        if (k.getDedupKey() == null || !k.getDedupKey().startsWith(AdmissionsDataLoader.OFFICIAL_KNOWLEDGE_PREFIX)) return false;
        String text = (k.getTitle() == null ? "" : k.getTitle()) + " " + (k.getTags() == null ? "" : k.getTags())
                + " " + (k.getContent() == null ? "" : k.getContent());
        return universityNames.stream().anyMatch(n -> AdmissionsQueryParser.mentionsUniversity(text, n));
    }

    private java.util.List<String> mentionedUniversityNames(String questionText) {
        if (questionText == null) return java.util.List.of();
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        for (AdmissionsOfficialMaterial m : materialRepository.findAll()) {
            var univ = m.getUniversity();
            if (univ != null && AdmissionsQueryParser.mentionsUniversity(questionText, univ.getName())) out.add(univ.getName());
        }
        out.addAll(summaryUniversitiesMentioned(questionText,
                knowledgeRepository.findUniversitySummaryTitles(AdmissionsKnowledgeItem.KnowledgeStatus.ACTIVE)));
        return new java.util.ArrayList<>(out);
    }

    /**
     * 질문이 가리킨, 대학별 2028 요약(dedupKey "official:U…")만 있는 대학의 정식명. 원문 자료(material)가 없는 대학은
     * 대학 id로 거를 수 없어 "서울교대 수능최저"가 79개 대학 수능최저 요약 사이에 묻히던 문제(2026-12-04) — 이 이름으로
     * 그 대학 요약만 남긴다. 줄임말("서울교대")은 {@link AdmissionsQueryParser#mentionsUniversity}의 별칭으로 맞춘다.
     */
    static java.util.List<String> summaryUniversitiesMentioned(String questionText, java.util.Collection<String> summaryTitles) {
        if (questionText == null || summaryTitles == null) return java.util.List.of();
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        for (String title : summaryTitles) {
            String name = AdmissionsFactSearchService.summaryUniversityName(title);
            if (name != null && AdmissionsQueryParser.mentionsUniversity(questionText, name)) out.add(name);
        }
        return new java.util.ArrayList<>(out);
    }

    private java.util.Set<Long> mentionedUniversityIds(String questionText) {
        java.util.Set<Long> out = new java.util.HashSet<>();
        if (questionText == null) return out;
        for (AdmissionsOfficialMaterial m : materialRepository.findAll()) {
            var univ = m.getUniversity();
            if (univ != null && AdmissionsQueryParser.mentionsUniversity(questionText, univ.getName())) {
                out.add(univ.getUniversityId());
            }
        }
        return out;
    }

    /**
     * 공식자료 원문(제목·발행처) 검색. 질문이 대학을 특정했으면 그 대학의 자료만 쓴다 —
     * "수시", "모집요강" 같은 공통 단어 때문에 다른 대학의 모집요강이 근거로 붙지 않게 한다.
     */
    List<Evidence> searchOfficialMaterials(List<String> keywords, Integer yearFilter, String questionText) {
        if (keywords.isEmpty()) return List.of();
        Specification<AdmissionsOfficialMaterial> spec = (root, query, cb) -> {
            List<Predicate> kws = new ArrayList<>();
            for (String kw : keywords) {
                String p = "%" + kw + "%";
                kws.add(cb.or(
                        cb.like(root.get("title"), p),
                        cb.like(root.get("issuer"), p)));
            }
            List<Predicate> base = new ArrayList<>();
            // 승인(ACTIVE)된 자료만. DRAFT 자료 제목이 답변 근거로 노출되지 않게 한다.
            base.add(cb.equal(root.get("status"), AdmissionsKnowledgeItem.KnowledgeStatus.ACTIVE));
            if (yearFilter != null) {
                base.add(cb.equal(root.get("academicYear"), yearFilter));
            }
            base.add(cb.or(kws.toArray(new Predicate[0])));
            query.orderBy(cb.desc(root.get("publishDate")));
            return cb.and(base.toArray(new Predicate[0]));
        };
        java.util.Set<Long> mentioned = mentionedUniversityIds(questionText);
        return materialRepository.findAll(spec).stream()
                .filter(m -> materialAllowed(m, mentioned))
                .filter(m -> materialCampusAllowed(questionText, m.getTitle(),
                        m.getUniversity() == null ? null : m.getUniversity().getName()))
                .limit(PER_STEP_LIMIT)
                .map(AdmissionsResearchService::materialEvidence)
                .toList();
    }

    /**
     * 대학 원문 자료는 그 대학을 말한 질문에만 근거로 쓴다. 대학을 말하지 않은 질문에는 대학에 묶이지 않은 자료(교육부·대교협 등)만 쓴다.
     * 원문 자료 근거는 제목·발행처뿐이라, 질문의 "2028" 같은 낱말이 제목에 걸리면 상관없는 대학 원문이 붙었다
     * (2026-12-03 "2028 수능 국어 1등급 원점수 컷" 질문에 "2028학년도 연세대학교 … 시행계획"이 근거로 붙음).
     * 자료와 거기에 딸린 전형 항목은 그대로 두고 검색 조건만 바꾼다.
     */
    static boolean materialAllowed(AdmissionsOfficialMaterial m, java.util.Set<Long> mentionedUniversityIds) {
        if (mentionedUniversityIds == null || mentionedUniversityIds.isEmpty()) return m.getUniversity() == null;
        return m.getUniversity() != null && mentionedUniversityIds.contains(m.getUniversity().getUniversityId());
    }

    /**
     * 원문 자료도 지식 항목과 같은 캠퍼스 규칙을 쓴다. "연세대 원주 의예과"에 "2028학년도 연세대학교 서울캠퍼스 입학전형
     * 시행계획"이 근거로 붙던 문제(2026-12-04): 질문이 분교를 말하면 그 분교 표기가 있는 자료만, 캠퍼스를 말하지 않으면
     * 분교 표기 자료는 뺀다(본교가 기본).
     */
    static boolean materialCampusAllowed(String questionText, String title, String universityName) {
        String label = (universityName == null ? "" : universityName) + " " + (title == null ? "" : title);
        return AdmissionsFactSearchService.campusAllowed(questionText, null, label)
                && !AdmissionsFactSearchService.branchNotAsked(questionText, label);
    }

    /** 제목·발행처만 있는 공식자료 근거. 사설 미러본은 공식 자료로 표시하지 않는다. */
    static Evidence materialEvidence(AdmissionsOfficialMaterial m) {
        boolean mirror = isUnverifiedMirror(m);
        return Evidence.builder()
                .stepNo(STEP_OFFICIAL_DOC)
                .sourceClass(mirror ? SourceClass.UNVERIFIED_MIRROR
                        : m.getAcademicYear() != null && m.getAcademicYear() == 2028
                        ? SourceClass.OFFICIAL_PLANNED : SourceClass.OFFICIAL_CONFIRMED)
                .refId("material:" + m.getMaterialId())
                .refUrl(m.getDocumentUrl())
                .title(m.getTitle())
                .excerpt(mirror
                        ? "공식 원본이 아닌 사설 미러본이며 내용이 검증되지 않았다."
                        : m.getIssuer() + (m.getPublishDate() != null ? " (" + m.getPublishDate() + ")" : ""))
                .note(mirror ? "사설 미러본 (공식 원본 아님)" : "공식자료 원문")
                .academicYear(m.getAcademicYear())
                .yearConfirmed(m.getAcademicYear() != null && m.getAcademicYear() == 2027)
                .build();
    }

    /** 제목에 사설 미러본·공식 원본 미확보 표기가 있는 자료. */
    static boolean isUnverifiedMirror(AdmissionsOfficialMaterial m) {
        String t = m == null ? null : m.getTitle();
        return t != null && (t.contains("사설 미러본") || t.contains("공식 원본 미확보"));
    }

    // ── 안내문(GUIDE): 검색 참고용. 근거 개수에 포함하지 않는다 ─────────────

    List<Evidence> searchGuides(List<String> keywords) {
        if (keywords.isEmpty()) return List.of();
        Specification<AdmissionsKnowledgeItem> spec = (root, query, cb) -> {
            List<Predicate> kws = new ArrayList<>();
            for (String kw : keywords) {
                String p = "%" + kw + "%";
                kws.add(cb.or(cb.like(root.get("title"), p), cb.like(root.get("content"), p)));
            }
            return cb.and(
                    cb.equal(root.get("status"), AdmissionsKnowledgeItem.KnowledgeStatus.ACTIVE),
                    cb.equal(root.get("role"), AdmissionsKnowledgeItem.Role.GUIDE),
                    cb.or(kws.toArray(new Predicate[0])));
        };
        return knowledgeRepository.findAll(spec, PageRequest.of(0, 2)).stream()
                .map(k -> Evidence.builder()
                        .stepNo(STEP_GUIDE)
                        .sourceClass(SourceClass.GUIDE_NOTE)
                        .refId("knowledge:" + k.getKnowledgeId())
                        .title(k.getTitle())
                        .excerpt(firstChars(k.getContent(), 300))
                        .note("답변 형식 안내문 — 사실 근거 아님")
                        .academicYear(k.getAcademicYear())
                        .yearConfirmed(k.getYearConfirmed())
                        .build())
                .toList();
    }

    // ── STEP4: 유튜브 의견 (별도 분류) ────────────────────────────────

    /**
     * 유튜브 해석 항목 중 질문 키워드와 가장 많이 겹치는 것 최대 {@link #YOUTUBE_LIMIT}건.
     * 대부분 2028 대입(현 고2) 해설이라 학년도로 거르지 않고, 제목에 대상 학년도를 붙여 답변에서 밝히게 한다.
     * 키워드가 하나만 본문에 걸린 항목(점수 2 미만)은 관련이 약해 쓰지 않는다.
     */
    List<Evidence> searchYoutubeKnowledge(List<String> keywords, Integer yearFilter) {
        if (keywords.isEmpty()) return List.of();
        Specification<AdmissionsKnowledgeItem> spec = (root, query, cb) -> cb.and(
                cb.equal(root.get("status"), AdmissionsKnowledgeItem.KnowledgeStatus.ACTIVE),
                cb.equal(root.get("sourceClass"), AdmissionsKnowledgeItem.SourceClass.YOUTUBE));
        java.util.Map<Long, Integer> score = new java.util.HashMap<>();
        List<AdmissionsKnowledgeItem> candidates = knowledgeRepository.findAll(spec);
        for (AdmissionsKnowledgeItem k : candidates) {
            score.put(k.getKnowledgeId(), keywordHits(keywords, k.getTitle(), k.getTags()) * 2 + keywordHits(keywords, k.getContent()));
        }
        return candidates.stream()
                .filter(k -> score.get(k.getKnowledgeId()) >= 2)
                .sorted(Comparator.comparingInt((AdmissionsKnowledgeItem k) -> score.get(k.getKnowledgeId())).reversed()
                        .thenComparing(AdmissionsKnowledgeItem::getKnowledgeId))
                .limit(YOUTUBE_LIMIT)
                .map(k -> Evidence.builder()
                        .stepNo(STEP_YOUTUBE)
                        .sourceClass(SourceClass.YOUTUBE_OPINION)
                        .refId("youtube:" + k.getKnowledgeId())
                        .refUrl(k.getSourceUrl())
                        .title("[유튜브 해석 · " + k.getAcademicYear() + "학년도 대상] " + k.getTitle())
                        .excerpt(relevantExcerpt(k.getContent(), keywords, EXCERPT_CHARS))
                        .note("유튜브 영상 분석 — 공식 자료가 아닌 전문가 해석")
                        .academicYear(k.getAcademicYear())
                        .yearConfirmed(false)
                        .build())
                .toList();
    }

    static final int YOUTUBE_LIMIT = 3;

    /** 유튜브 해석 검색에서 주제어로 치지 않는 공통어(트랙·일정·접수 표현). 이런 말만으로는 일반 일정 해설 영상이 걸린다. */
    private static final java.util.Set<String> YOUTUBE_GENERIC_TERMS = java.util.Set.of(
            "수시", "정시", "수시모집", "정시모집", "모집", "모집요강", "요강", "학년도", "일정", "원서접수", "원서", "접수",
            "기간", "날짜", "마감", "언제야", "언제예요", "알려줘", "알려줄래");

    /**
     * 유튜브 해석 검색어: 질문 키워드에서 대학명(~대·~대학·~대학교·~캠퍼스)·숫자(학년도)·공통어를 뺀 주제어만 남긴다.
     * 남는 주제어가 없으면 빈 목록 — 유튜브 해석을 붙이지 않는다.
     */
    static List<String> youtubeTopicKeywords(List<String> keywords) {
        List<String> out = new ArrayList<>();
        for (String k : keywords) {
            if (k == null || k.isBlank() || YOUTUBE_GENERIC_TERMS.contains(k)) continue;
            if (k.chars().anyMatch(Character::isDigit)) continue;
            if (k.endsWith("대") || k.endsWith("대학") || k.endsWith("대학교") || k.endsWith("캠퍼스")) continue;
            out.add(k);
        }
        return out;
    }

    // ── STEP6: F2R 「바뀌는 입시」 해설 글 ─────────────────────────────

    static final int ARTICLE_LIMIT = 2;
    static final String ARTICLE_URL_PREFIX = "https://feel2real.co.kr/admissions/articles/";

    /** 공개(숨기지 않았고 게시일이 한국 날짜로 오늘 이전)된 해설 글 중 주제어가 맞는 글. 제목·요약 일치는 2점, 본문 일치는 1점, 2점 이상만. */
    List<Evidence> searchArticles(List<String> keywords) {
        List<String> topic = articleTopicKeywords(keywords);
        if (topic.isEmpty() || articleRepository == null) return List.of();
        java.time.LocalDate today = java.time.LocalDate.now(KstTime.ZONE);
        List<AdmissionsArticle> published = articleRepository.findAllByVisibleTrueOrderByPublishedOnDescSortOrderAscArticleIdAsc().stream()
                .filter(a -> AdmissionsArticleService.isPublishedOn(a, today))
                .toList();
        return rankArticles(published, topic);
    }

    /** 점수순(같으면 최신 글 먼저)으로 {@link #ARTICLE_LIMIT}편을 골라 참고 근거로 바꾼다. */
    static List<Evidence> rankArticles(List<AdmissionsArticle> published, List<String> topic) {
        java.util.Map<Long, Integer> score = new java.util.HashMap<>();
        java.util.Map<Long, String> text = new java.util.HashMap<>();
        for (AdmissionsArticle a : published) {
            String body = org.jsoup.Jsoup.parse(a.getBodyHtml() == null ? "" : a.getBodyHtml()).text();
            text.put(a.getArticleId(), body);
            score.put(a.getArticleId(), keywordHits(topic, a.getTitle(), a.getSummary()) * 2 + keywordHits(topic, body));
        }
        return published.stream()
                .filter(a -> score.get(a.getArticleId()) >= 2)
                .sorted(Comparator.comparingInt((AdmissionsArticle a) -> score.get(a.getArticleId())).reversed())
                .limit(ARTICLE_LIMIT)
                .map(a -> Evidence.builder()
                        .stepNo(STEP_ARTICLE)
                        .sourceClass(SourceClass.F2R_ARTICLE)
                        .refId("article:" + a.getArticleId())
                        .refUrl(ARTICLE_URL_PREFIX + a.getArticleId())
                        .title("[F2R 바뀌는 입시 · " + a.getEpisode() + "] " + a.getTitle())
                        .excerpt(relevantExcerpt(a.getSummary() + " " + text.get(a.getArticleId()), topic, EXCERPT_CHARS))
                        .note("F2R 해설 글 — 공식 자료를 정리한 해설")
                        .yearConfirmed(false)
                        .build())
                .toList();
    }

    /**
     * 해설 글에는 어디에나 나와 주제를 가리지 못하는 말. "상담"·"문맥"은 회원 상담 화면이 검색어 앞에 붙이는
     * "상담 문맥:" 표시에서 온다("서울대 경영학과 모집 정보를 알려줘"에 학생부·대학어디가 글이 붙던 문제, 2026-12-19 CI).
     */
    private static final java.util.Set<String> ARTICLE_GENERIC_TERMS = java.util.Set.of(
            "상담", "문맥", "정보", "내용", "설명", "질문", "방법", "자세히", "정리", "학생", "학과", "대학", "대학교");

    /** 해설 글 검색어: 대학명·학년도 숫자·공통어를 뺀 주제어. "5등급제"처럼 숫자가 든 제도 이름은 남긴다. */
    static List<String> articleTopicKeywords(List<String> keywords) {
        List<String> out = new ArrayList<>();
        for (String k : keywords == null ? List.<String>of() : keywords) {
            if (k == null || k.isBlank() || YOUTUBE_GENERIC_TERMS.contains(k) || ARTICLE_GENERIC_TERMS.contains(k)) continue;
            if (k.matches("\\d+(학년도|년)?")) continue;
            if (k.endsWith("대") || k.endsWith("대학") || k.endsWith("대학교") || k.endsWith("캠퍼스")) continue;
            out.add(k);
        }
        return out;
    }

    // ── STEP5: 충돌대장 ──────────────────────────────────────────────

    List<Evidence> searchOpenConflicts(List<String> keywords, Integer yearFilter) {
        if (keywords.isEmpty()) return List.of();
        Specification<AdmissionsConflict> spec = (root, query, cb) -> {
            List<Predicate> kws = new ArrayList<>();
            for (String kw : keywords) {
                String p = "%" + kw + "%";
                kws.add(cb.or(
                        cb.like(root.get("title"), p),
                        cb.like(root.get("description"), p)));
            }
            List<Predicate> base = new ArrayList<>();
            base.add(cb.equal(root.get("status"), AdmissionsConflict.ConflictStatus.OPEN));
            if (yearFilter != null) {
                base.add(cb.equal(root.get("academicYear"), yearFilter));
            }
            base.add(cb.or(kws.toArray(new Predicate[0])));
            return cb.and(base.toArray(new Predicate[0]));
        };
        return conflictRepository.findAll(spec, PageRequest.of(0, PER_STEP_LIMIT)).stream()
                .map(c -> Evidence.builder()
                        .stepNo(STEP_CONFLICT)
                        .sourceClass(SourceClass.CONFLICT_INFO)
                        .refId(String.valueOf(c.getConflictId()))
                        .refUrl(null)
                        .title("[확인 중] " + c.getTitle())
                        .excerpt(firstChars(c.getDescription(), 300))
                        .note("충돌 중인 정보 — 확정 답변 불가")
                        .academicYear(c.getAcademicYear())
                        .yearConfirmed(false)
                        .build())
                .toList();
    }

    // ── helpers ──────────────────────────────────────────────────────

    static int keywordHits(List<String> keywords, String... fields) {
        StringBuilder sb = new StringBuilder();
        for (String f : fields) {
            if (f != null) sb.append(f).append(' ');
        }
        String text = sb.toString();
        int hits = 0;
        for (String kw : keywords) {
            if (text.contains(kw)) hits++;
        }
        return hits;
    }

    static final int EXCERPT_CHARS = 400;
    private static final java.util.regex.Pattern SENTENCE_END = java.util.regex.Pattern.compile("(?<=다\\.|요\\.|\\)\\.|[!?])\\s+");

    /**
     * 본문 앞에서 n자를 자르는 대신, 첫 문장(누가·언제 발표했는지, 유튜브는 라벨·채널)을 두고 질문 키워드가 많이 든 문장을 채운다.
     * 고른 문장은 본문 순서대로 잇고, 건너뛴 자리는 "…"로 표시한다. 본문이 n자 이하이면 그대로 둔다.
     * (2026-12-02 "권장과목을 안 들으면 지원을 못 하나요?"의 정답 문장이 앞 400자 밖이라 잘리던 문제)
     */
    static String relevantExcerpt(String content, List<String> keywords, int n) {
        if (content == null || content.length() <= n) return content;
        String[] sentences = SENTENCE_END.split(content.strip());
        if (sentences.length < 2 || keywords == null || keywords.isEmpty()) return firstChars(content, n);
        Integer[] order = new Integer[sentences.length - 1];
        for (int i = 0; i < order.length; i++) order[i] = i + 1;
        java.util.Arrays.sort(order, Comparator.comparingInt((Integer i) -> -keywordHits(keywords, sentences[i])).thenComparingInt(i -> i));
        java.util.TreeSet<Integer> keep = new java.util.TreeSet<>(List.of(0));
        int used = sentences[0].length();
        for (Integer i : order) {
            if (keywordHits(keywords, sentences[i]) == 0) break;
            if (used + 1 + sentences[i].length() > n) continue;
            keep.add(i);
            used += 1 + sentences[i].length();
        }
        for (int i = 1; i < sentences.length && used + 1 + sentences[i].length() <= n; i++) {
            if (keep.add(i)) used += 1 + sentences[i].length();
        }
        StringBuilder sb = new StringBuilder();
        int prev = -1;
        for (int i : keep) {
            if (sb.length() > 0) sb.append(i == prev + 1 ? " " : " … ");
            sb.append(sentences[i]);
            prev = i;
        }
        if (prev < sentences.length - 1) sb.append(" …");
        return sb.length() > n + 20 ? firstChars(content, n) : sb.toString();
    }

    static String firstChars(String s, int n) {
        if (s == null) return null;
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }
}
