package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.entity.AdmissionsKnowledgeItem;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * AdmissionsResearchService 순수 로직 단위 테스트.
 * given/when/then 구조.
 */
class AdmissionsResearchServiceLogicTest {

    private final AdmissionsResearchService service = new AdmissionsResearchService(
            null, null, null, null, null, null, null, null, null);

    @Test
    @DisplayName("키워드 추출 — 조사 제거 및 불용어 필터")
    void keywordsOf_stripsParticlesAndStopwords() {
        // given
        String question = "2027학년도 수시 원서접수 일정을 알려주세요";

        // when
        List<String> keywords = service.keywordsOf(question);

        // then
        assertTrue(keywords.contains("2027학년도") || keywords.contains("2027"),
                "년도 키워드 포함: " + keywords);
        assertTrue(keywords.contains("수시"), "수시 키워드 포함: " + keywords);
        assertFalse(keywords.contains("알려주세요"), "불용어 제거: " + keywords);
        assertFalse(keywords.contains("를"), "조사 제거: " + keywords);
    }

    @Test
    @DisplayName("키워드 추출 — 입시 동의어 확장")
    void keywordsOf_expandsSynonyms() {
        // given
        String question = "학종 전형 방법을 알려줘";

        // when
        List<String> keywords = service.keywordsOf(question);

        // then
        assertTrue(keywords.contains("학생부종합") || keywords.contains("학생부종합전형"),
                "학종 동의어 확장: " + keywords);
    }

    @Test
    @DisplayName("키워드 추출 — 빈 입력")
    void keywordsOf_emptyInput() {
        // given / when / then
        assertTrue(service.keywordsOf(null).isEmpty());
        assertTrue(service.keywordsOf("").isEmpty());
        assertTrue(service.keywordsOf("알려주세요").isEmpty(), "불용어만 있으면 빈 목록");
    }

    @Test
    @DisplayName("조사 제거 — stripParticle")
    void stripParticle_removesOneLayer() {
        // given / when / then
        assertEquals("서울대", AdmissionsResearchService.stripParticle("서울대를"));
        assertEquals("수시", AdmissionsResearchService.stripParticle("수시는"));
        assertEquals("가", AdmissionsResearchService.stripParticle("가"), "2글자 미만은 원형 유지");
    }

    @Test
    @DisplayName("키워드 히트 카운트")
    void keywordHits_countsMatches() {
        // given
        List<String> keywords = List.of("서울대", "수시", "일정");

        // when
        int hits = AdmissionsResearchService.keywordHits(keywords,
                "서울대 2027학년도 수시모집", "일정 안내");

        // then
        assertEquals(3, hits);
    }

    @Test
    @DisplayName("문자열 자르기 — firstChars")
    void firstChars_truncates() {
        // given / when / then
        assertNull(AdmissionsResearchService.firstChars(null, 10));
        assertEquals("abc", AdmissionsResearchService.firstChars("abc", 10));
        assertEquals("abcde…", AdmissionsResearchService.firstChars("abcdefghij", 5));
    }

    private static f2r.tutor_solution.private_tutor_solution_back.domain.admissions.entity.AdmissionsOfficialMaterial material(
            long id, String title) {
        return f2r.tutor_solution.private_tutor_solution_back.domain.admissions.entity.AdmissionsOfficialMaterial.builder()
                .materialId(id).academicYear(2027).title(title).issuer("중앙대학교 입학처")
                .documentUrl("https://mirror.test/" + id).build();
    }

    @Test
    @DisplayName("given 사설 미러본 자료 when 근거로 만들면 then 공식 자료가 아닌 미러본으로 표시하고 발행처를 공식처럼 내세우지 않는다")
    void materialEvidence_marksUnverifiedMirror() {
        // given
        var mirror = material(13, "중앙대학교 2027학년도 수시모집요강 (사설 미러본 · 공식 원본 미확보)");

        // when
        var e = AdmissionsResearchService.materialEvidence(mirror);

        // then
        assertEquals(AdmissionsResearchService.SourceClass.UNVERIFIED_MIRROR, e.getSourceClass());
        assertEquals("사설 미러본 (공식 원본 아님)", e.getNote());
        assertFalse(e.getExcerpt().contains("입학처"), "미러본에 공식 발행처를 표기하지 않는다");
        assertEquals("material:13", e.getRefId());
    }

    @Test
    @DisplayName("given 공식 원본 자료 when 근거로 만들면 then 기존과 같이 공식자료 원문으로 표시한다")
    void materialEvidence_keepsOfficialLabelForOfficialMaterial() {
        // given
        var official = material(14, "중앙대학교 2027학년도 정시모집요강");

        // when
        var e = AdmissionsResearchService.materialEvidence(official);

        // then
        assertEquals(AdmissionsResearchService.SourceClass.OFFICIAL_CONFIRMED, e.getSourceClass());
        assertEquals("공식자료 원문", e.getNote());
        assertTrue(e.getExcerpt().contains("중앙대학교 입학처"));
    }

    @Test
    @DisplayName("given 제목 표기 변형 when 미러본 판별하면 then 사설 미러본·공식 원본 미확보 표기를 모두 잡고 null은 아니다로 본다")
    void isUnverifiedMirror_detectsMarkers() {
        assertTrue(AdmissionsResearchService.isUnverifiedMirror(material(1, "X (사설 미러본)")));
        assertTrue(AdmissionsResearchService.isUnverifiedMirror(material(2, "X 공식 원본 미확보")));
        assertFalse(AdmissionsResearchService.isUnverifiedMirror(material(3, "X 수시모집요강")));
        assertFalse(AdmissionsResearchService.isUnverifiedMirror(null));
    }

    @Test
    @DisplayName("given 대학·학년도·일정 말만 있는 질문 when 유튜브 검색어를 고르면 then 남는 주제어가 없다")
    void youtubeTopicKeywords_scheduleOnlyQuestion_isEmpty() {
        // given
        List<String> keywords = service.keywordsOf("강원대 2027학년도 수시 원서접수 일정 알려줘");

        // when
        List<String> topic = AdmissionsResearchService.youtubeTopicKeywords(keywords);

        // then
        assertTrue(topic.isEmpty(), "주제어 없음: " + topic);
    }

    @Test
    @DisplayName("given 캠퍼스·기간을 묻는 질문 when 유튜브 검색어를 고르면 then 캠퍼스명·기간도 주제어가 아니다")
    void youtubeTopicKeywords_campusAndPeriod_isEmpty() {
        // given
        List<String> keywords = service.keywordsOf("동국대 와이즈캠퍼스 2027 수시 원서접수 기간은?");

        // when
        List<String> topic = AdmissionsResearchService.youtubeTopicKeywords(keywords);

        // then
        assertTrue(topic.isEmpty(), "주제어 없음: " + topic);
    }

    @Test
    @DisplayName("given 전형·수능최저를 묻는 질문 when 유튜브 검색어를 고르면 then 대학명은 빠지고 주제어는 남는다")
    void youtubeTopicKeywords_keepsTopicTerms() {
        // given
        List<String> keywords = service.keywordsOf("경북대 학생부종합 수능최저 전략");

        // when
        List<String> topic = AdmissionsResearchService.youtubeTopicKeywords(keywords);

        // then
        assertTrue(topic.contains("학생부종합"), "주제어: " + topic);
        assertTrue(topic.contains("수능최저"), "주제어: " + topic);
        assertFalse(topic.contains("경북대"), "대학명 제외: " + topic);
    }

    private static AdmissionsKnowledgeItem item(long id, String title, String dedupKey) {
        return AdmissionsKnowledgeItem.builder().knowledgeId(id).title(title).dedupKey(dedupKey).academicYear(2028).build();
    }

    @Test
    @DisplayName("given 대학 없는 2028 제도 질문과 벡터 점수가 높은 연세대 항목 9개 when 상위 8개를 고르면 then 키워드가 맞는 교육부·평가원 제도 항목이 밀려나지 않고 맨 앞에 온다")
    void generalPolicyItemsComeFirstWhenNoUniversityNamed() {
        // given: 순위표 — 연세대 시행계획 9개가 먼저, 제도 항목(official:)은 10번째
        List<AdmissionsKnowledgeItem> ranked = new ArrayList<>();
        Map<Long, Double> like = new HashMap<>();
        for (long i = 1; i <= 9; i++) {
            ranked.add(item(i, "연세대학교 2028학년도 정시 일반전형 " + i, "type:1:2028:" + i));
            like.put(i, 2.0);
        }
        ranked.add(item(100L, "2028학년도 통합형 수능 — 선택과목 폐지", "official:R2028-CSAT"));
        like.put(100L, 4.0);

        // when
        List<AdmissionsKnowledgeItem> general = AdmissionsResearchService.policyFirst(ranked, like, false, 8);
        List<AdmissionsKnowledgeItem> scoped = AdmissionsResearchService.policyFirst(ranked, like, true, 8);

        // then
        assertEquals(8, general.size());
        assertEquals("official:R2028-CSAT", general.get(0).getDedupKey());
        assertEquals(8, scoped.size(), "대학을 말한 질문은 원래 순위 그대로");
        assertTrue(scoped.stream().noneMatch(k -> k.getDedupKey().startsWith("official:")));
    }

    @Test
    @DisplayName("given 키워드가 하나도 맞지 않는 제도 항목 when 대학 없는 질문이면 then 앞으로 끌어올리지 않는다")
    void unrelatedPolicyItemIsNotPromoted() {
        // given
        List<AdmissionsKnowledgeItem> ranked = List.of(item(1, "가대학교 2027학년도 수시", "schedule:1:2027:1"),
                item(2, "수능 영어 AI 지문", "official:R2028-ENGLISH-AI"));
        Map<Long, Double> like = Map.of(1L, 3.0, 2L, 0.0);

        // when
        List<AdmissionsKnowledgeItem> out = AdmissionsResearchService.policyFirst(ranked, like, false, 8);

        // then
        assertEquals(1L, out.get(0).getKnowledgeId());
    }

    @Test
    @DisplayName("given 숫자가 든 낱말 when 조사를 떼면 then 한글 뒤 조사만 떼고 학년도의 '도'는 남긴다")
    void stripParticle_digitTokens() {
        // given / when / then
        assertEquals("5등급제", AdmissionsResearchService.stripParticle("5등급제는"));
        assertEquals("2027학년도", AdmissionsResearchService.stripParticle("2027학년도"));
        assertEquals("고3은", AdmissionsResearchService.stripParticle("고3은"), "숫자 바로 뒤 글자는 조사로 보지 않음");
    }

    @Test
    @DisplayName("given 대학별 2028 시행계획(official:U…) when 대학 없는 제도 질문 then 제도 항목(official:R…)만 앞으로 온다")
    void universityPlanItemsAreNotNationalPolicy() {
        // given: 대학별 5등급 반영 방법 2건이 먼저, 교육부 5등급제 항목이 셋째
        List<AdmissionsKnowledgeItem> ranked = List.of(
                item(1, "가천대학교 2028학년도 5등급 내신 반영 방법", "official:U2028-GACHON-GRADE-CONVERSION"),
                item(2, "경기대학교 2028학년도 5등급 내신 반영 방법", "official:U2028-KGU-GRADE-CONVERSION"),
                item(3, "2028학년도 대입 개편 — 고교 내신 5등급제", "official:R2028-NAESIN"));
        Map<Long, Double> like = Map.of(1L, 3.0, 2L, 3.0, 3L, 2.0);

        // when
        List<AdmissionsKnowledgeItem> out = AdmissionsResearchService.policyFirst(ranked, like, false, 8);

        // then
        assertEquals(3L, out.get(0).getKnowledgeId());
        assertFalse(AdmissionsResearchService.isNationalPolicy(ranked.get(0)));
        assertTrue(AdmissionsResearchService.isNationalPolicy(ranked.get(2)));
    }

    @Test
    @DisplayName("given 400자 밖에 질문과 맞는 문장 when 발췌하면 then 첫 문장과 그 문장이 들어간다")
    void relevantExcerpt_keepsMatchingSentence() {
        // given: 앞에 긴 통계 문장들, 맨 끝에 '지원자격' 문장
        String filler = "전체 1,030개 모집단위 중 567개가 권장과목을 내놓았다. ".repeat(10);
        String content = "메가스터디교육이 분석한 결과 상위 20개 대학 가운데 15곳이 권장과목을 발표했다. " + filler
                + "권장과목은 지원자격이 아니지만 학생부 평가에서 쓰인다.";

        // when
        String ex = AdmissionsResearchService.relevantExcerpt(content, List.of("권장과목", "지원자격", "학과"), 400);

        // then
        assertTrue(ex.startsWith("메가스터디교육이 분석한 결과"));
        assertTrue(ex.contains("지원자격이 아니지만"));
        assertTrue(ex.length() <= 420);
    }

    @Test
    @DisplayName("given 400자 이하 본문 when 발췌하면 then 그대로 둔다")
    void relevantExcerpt_shortContentUnchanged() {
        // given / when / then
        assertEquals("짧은 본문이다.", AdmissionsResearchService.relevantExcerpt("짧은 본문이다.", List.of("본문"), 400));
    }

    @Test
    @DisplayName("given 대학 원문 자료 when 대학을 말하지 않은 질문이면 then 근거에서 빼고, 그 대학을 말하면 넣는다")
    void materialAllowed_universityMaterialOnlyWhenNamed() {
        // given
        var yonsei = f2r.tutor_solution.private_tutor_solution_back.domain.admissions.entity.AdmissionsUniversity.builder()
                .universityId(7L).build();
        var plan = f2r.tutor_solution.private_tutor_solution_back.domain.admissions.entity.AdmissionsOfficialMaterial.builder()
                .title("2028학년도 연세대학교 서울캠퍼스 입학전형 시행계획").university(yonsei).build();
        var national = f2r.tutor_solution.private_tutor_solution_back.domain.admissions.entity.AdmissionsOfficialMaterial.builder()
                .title("2028학년도 대학입학전형 시행계획(대교협)").build();

        // when / then
        assertFalse(AdmissionsResearchService.materialAllowed(plan, java.util.Set.of()), "대학 없는 질문엔 대학 원문 제외");
        assertTrue(AdmissionsResearchService.materialAllowed(national, java.util.Set.of()), "대학에 묶이지 않은 자료는 유지");
        assertTrue(AdmissionsResearchService.materialAllowed(plan, java.util.Set.of(7L)), "연세대를 말하면 연세대 원문 포함");
        assertFalse(AdmissionsResearchService.materialAllowed(plan, java.util.Set.of(9L)), "다른 대학을 말하면 제외");
    }

    @Test
    @DisplayName("given 원문 자료 없이 2028 요약만 있는 교육대학 when 줄임말로 물으면 then 그 대학 정식명을 찾아 요약만 남기게 한다")
    void summary_only_university_is_found_by_short_name() {
        // given
        java.util.List<String> titles = java.util.List.of(
                "서울교육대학교 2028학년도 수시 수능최저학력기준",
                "경인교육대학교 2028학년도 정시 영역별 반영비율·학생부 반영",
                "계명대학교 2028학년도 수시 수능최저학력기준",
                "2028 대입 일정 — 수시 원서 2027.9.20~23");

        // when / then
        org.assertj.core.api.Assertions.assertThat(
                AdmissionsResearchService.summaryUniversitiesMentioned("서울교대 2028 수능최저 알려줘", titles))
                .containsExactly("서울교육대학교");
        org.assertj.core.api.Assertions.assertThat(
                AdmissionsResearchService.summaryUniversitiesMentioned("경인교대 정시 반영비율", titles))
                .containsExactly("경인교육대학교");
        org.assertj.core.api.Assertions.assertThat(
                AdmissionsResearchService.summaryUniversitiesMentioned("5등급제는 고1만 적용되나요?", titles)).isEmpty();
    }

    @Test
    @DisplayName("given 분교를 말한 질문 when 원문 자료를 거르면 then 본교(서울캠퍼스) 자료는 빠지고, 캠퍼스 없는 질문은 본교 자료만 남는다")
    void material_campus_rule_follows_question() {
        // given
        String seoulPlan = "2028학년도 연세대학교 서울캠퍼스 입학전형 시행계획";
        String plainPlan = "2028학년도 연세대학교 입학전형 시행계획";
        String miraePlan = "2028학년도 연세대학교 미래캠퍼스 입학전형 시행계획";

        // when / then
        assertFalse(AdmissionsResearchService.materialCampusAllowed("연세대 원주 2028 의예과 정시", seoulPlan, "연세대학교"));
        assertFalse(AdmissionsResearchService.materialCampusAllowed("연세대 원주 2028 의예과 정시", plainPlan, "연세대학교"));
        assertTrue(AdmissionsResearchService.materialCampusAllowed("연세대 원주 2028 의예과 정시", miraePlan, "연세대학교"));
        assertTrue(AdmissionsResearchService.materialCampusAllowed("연세대 2028 정시", seoulPlan, "연세대학교"));
        assertTrue(AdmissionsResearchService.materialCampusAllowed("연세대 2028 정시", plainPlan, "연세대학교"));
        assertFalse(AdmissionsResearchService.materialCampusAllowed("연세대 2028 정시", miraePlan, "연세대학교"));
    }

    private static f2r.tutor_solution.private_tutor_solution_back.domain.admissions.entity.AdmissionsArticle article(
            long id, String title, String summary, String body, java.time.LocalDate on) {
        return f2r.tutor_solution.private_tutor_solution_back.domain.admissions.entity.AdmissionsArticle.builder()
                .articleId(id).series("바뀌는 입시").episode("1-" + id).title(title).summary(summary)
                .bodyHtml(body).publishedOn(on).visible(true).sortOrder(0).build();
    }

    @Test
    @DisplayName("given 해설 글 여러 편 when 주제어로 고르면 then 제목·요약 일치가 높은 글부터 2편, 본문 한 번 일치는 빼고 글 주소를 단다")
    void rankArticles_scoresTitleOverBody() {
        // given
        var day = java.time.LocalDate.of(2026, 12, 1);
        var a1 = article(1, "내신 5등급제, 무엇이 달라지나", "5등급제 도입 요약", "<p>1등급은 상위 10%입니다.</p>", day);
        var a2 = article(2, "고교학점제 이야기", "학점 이수 기준", "<p>5등급제와 함께 시행된다.</p>", day);
        var a3 = article(3, "수능 개편 정리", "통합형 수능", "<p>5등급제 언급 없음 아님</p><p>5등급제</p>", day);
        var a4 = article(4, "내신 5등급제 Q&A", "자주 묻는 질문", "<p>등급 비율</p>", day);

        // when
        var hits = AdmissionsResearchService.rankArticles(List.of(a1, a2, a3, a4), List.of("5등급제"));

        // then
        assertThat(hits).extracting(AdmissionsResearchService.Evidence::getRefId).containsExactly("article:1", "article:4");
        assertThat(hits.get(0).getSourceClass()).isEqualTo(AdmissionsResearchService.SourceClass.F2R_ARTICLE);
        assertThat(hits.get(0).getRefUrl()).isEqualTo("https://feel2real.co.kr/admissions/articles/1");
        assertThat(hits.get(0).getTitle()).isEqualTo("[F2R 바뀌는 입시 · 1-1] 내신 5등급제, 무엇이 달라지나");
        assertThat(hits.get(0).getExcerpt()).doesNotContain("<p>");
    }

    @Test
    @DisplayName("given 질문 키워드 when 해설 글 검색어를 고르면 then 학년도 숫자·대학명·공통어는 빼고 5등급제 같은 제도 이름은 남긴다")
    void articleTopicKeywords_keepsReformTerms() {
        // given
        List<String> keywords = List.of("2028학년도", "서울대", "수시", "5등급제", "고교학점제");

        // when
        List<String> topic = AdmissionsResearchService.articleTopicKeywords(keywords);

        // then
        assertThat(topic).containsExactly("5등급제", "고교학점제");
    }

    @Test
    @DisplayName("given 회원 상담 문맥이 붙은 대학·학과 질문 when 해설 글 검색어를 고르면 then 정보·상담·문맥 같은 말은 빼고 학과 이름(조사 처리 뒤 경영학)만 남는다")
    void articleTopicKeywords_dropsContextLabelAndGenericWords() {
        // given
        List<String> keywords = service.keywordsOf("서울대 2027학년도 경영학과 모집 정보를 알려줘\n상담 문맥: 서울대학교 경영학과");

        // when
        List<String> topic = AdmissionsResearchService.articleTopicKeywords(keywords);

        // then
        assertThat(topic).containsExactly("경영학");
    }

    @Test
    @DisplayName("given 글 저장소가 없는 조사 when 해설 글을 찾으면 then 빈 목록이다")
    void searchArticles_withoutRepository_isEmpty() {
        // given
        List<String> keywords = List.of("5등급제");

        // when
        var hits = service.searchArticles(keywords);

        // then
        assertThat(hits).isEmpty();
    }
}
