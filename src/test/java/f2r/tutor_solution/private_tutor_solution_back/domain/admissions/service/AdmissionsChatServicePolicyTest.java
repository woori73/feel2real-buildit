package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.repository.AdmissionsCounselingSessionRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service.AdmissionsResearchService.Evidence;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service.AdmissionsResearchService.ResearchPack;
import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service.AdmissionsResearchService.SourceClass;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstart.llm.NewStartLlmCompletion;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import org.mockito.ArgumentCaptor;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@DisplayName("입시상담 답변 정책 — 근거 없는 답변·합격 판단·미발표 학년도 차단")
class AdmissionsChatServicePolicyTest {

    private static final List<String> UNIVS = List.of("서울대학교", "연세대학교", "인하대학교");

    private AdmissionsLlmClient llm;
    private AdmissionsResearchService research;
    private AdmissionsFactSearchService facts;
    private AdmissionsChatService service;

    @BeforeEach
    void setUp() {
        llm = mock(AdmissionsLlmClient.class);
        research = mock(AdmissionsResearchService.class);
        facts = mock(AdmissionsFactSearchService.class);
        service = new AdmissionsChatService(llm, research, facts, mock(AdmissionsCounselingSessionRepository.class));
    }

    private Evidence fact(String id, String title, String excerpt, int year, String url) {
        return Evidence.builder().stepNo(0).sourceClass(year == 2027 ? SourceClass.OFFICIAL_CONFIRMED : SourceClass.OFFICIAL_PLANNED)
                .refId(id).refUrl(url).title(title).excerpt(excerpt).note("공식자료 DB").academicYear(year)
                .yearConfirmed(year == 2027).build();
    }

    private Evidence guide() {
        return Evidence.builder().stepNo(9).sourceClass(SourceClass.GUIDE_NOTE).refId("knowledge:1")
                .title("상담 지식: Q1").excerpt("질문 유형 안내").note("안내문").academicYear(2027).yearConfirmed(true).build();
    }

    private ResearchPack pack(List<Evidence> guides) {
        return ResearchPack.builder().question("q").confirmedHits(List.of()).plannedHits(List.of())
                .officialDocHits(List.of()).youtubeHits(List.of()).conflictHits(List.of())
                .guideHits(guides).gapNotes(List.of()).build();
    }

    private void givenFacts(String question, List<Evidence> evidence, Set<Integer> years, boolean unpublished) {
        var parsed = AdmissionsQueryParser.parse(question, UNIVS);
        when(facts.search(eq(question), any())).thenReturn(
                new AdmissionsFactSearchService.FactResult(evidence, parsed, years, unpublished));
    }

    @Test
    @DisplayName("given 대학 없는 합격 가능성·추천 질문 when 묻으면 then LLM을 호출하지 않고 대학·전형을 알려 달라고 안내한다")
    void admission_chance_question_is_refused_without_llm() {
        // given
        String q = "합격 가능성 높은 조합으로 6장 추천해 주세요.";
        givenFacts(q, List.of(), Set.of(2027), false);

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).isEqualTo(AdmissionsChatService.MSG_CHANCE_NEED_TARGET);
        assertThat(answer.sources()).isEmpty();
        verify(llm, never()).complete(anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("given 경쟁률 질문 when 묻으면 then 수집하지 않은 자료라고 답하고 LLM을 호출하지 않는다")
    void not_collected_topic_is_refused_without_llm() {
        // given
        String q = "작년 경쟁률 보면 2028도 감이 오나요?";
        givenFacts(q, List.of(), Set.of(2028), true);

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).isEqualTo(AdmissionsChatService.MSG_NOT_COLLECTED);
        verify(llm, never()).complete(anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("given GUIDE 안내문만 검색된 질문 when 묻으면 then 사실 근거가 없으므로 LLM을 호출하지 않는다")
    void guide_only_hits_do_not_reach_llm() {
        // given
        String q = "반도체 전공 대학별 길이가 어떻게 돼요?";
        givenFacts(q, List.of(), Set.of(2027), false);
        when(research.research(eq(q), any())).thenReturn(pack(List.of(guide())));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).isEqualTo(AdmissionsChatService.MSG_NO_EVIDENCE);
        assertThat(answer.sources()).isEmpty();
        verify(llm, never()).complete(anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("given 2028 일정 질문 when 2028 근거가 없으면 then 2027 자료로 대신 답하지 않고 미발표로 답한다")
    void unpublished_2028_is_not_answered_from_2027() {
        // given
        String q = "2028 수시 원서접수는 몇 월인가요?";
        givenFacts(q, List.of(), Set.of(2028), true);
        when(research.research(eq(q), any())).thenReturn(ResearchPack.builder().question(q)
                .confirmedHits(List.of()).plannedHits(List.of())
                .officialDocHits(List.of(fact("material:1", "서울대 2027 모집요강", "서울대 (2026-09-01)", 2027, "https://x")))
                .youtubeHits(List.of()).conflictHits(List.of()).guideHits(List.of()).gapNotes(List.of()).build());

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).isEqualTo(AdmissionsChatService.MSG_UNPUBLISHED_2028);
        verify(llm, never()).complete(anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("given 근거에 있는 수치로만 답한 LLM 응답 when 검증하면 then 통과하고 URL 없는 근거도 ID·제목으로 출처에 나온다")
    void grounded_answer_passes_and_sources_include_id_without_url() {
        // given
        String q = "인하대 컴퓨터공학과 몇 명 뽑나요";
        Evidence e = fact("dept:7", "인하대학교 2027학년도 컴퓨터공학과 모집인원", "전형별 모집인원: 합계 101명", 2027, null);
        givenFacts(q, List.of(e), Set.of(2027), false);
        when(research.research(eq(q), any())).thenReturn(pack(List.of(guide())));
        when(llm.complete(anyString(), anyString(), anyInt()))
                .thenReturn(NewStartLlmCompletion.success("2027학년도 기준 인하대 컴퓨터공학과는 101명을 모집합니다.", "t", "m"));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).contains("101명");
        assertThat(answer.sources()).hasSize(1);
        assertThat(answer.sources().get(0).id()).isEqualTo("dept:7");
        assertThat(answer.sources().get(0).url()).isNull();
        assertThat(answer.sources()).noneMatch(s -> "knowledge:1".equals(s.id())); // GUIDE는 출처로 표시하지 않는다
    }

    @Test
    @DisplayName("given 근거에 없는 숫자를 만들어낸 LLM 응답 when 검증하면 then 폐기하고 안전 문구로 대체한다")
    void ungrounded_number_in_answer_is_rejected() {
        // given
        String q = "인하대 컴퓨터공학과 몇 명 뽑나요";
        Evidence e = fact("dept:7", "인하대학교 2027학년도 컴퓨터공학과 모집인원", "전형별 모집인원: 합계 101명", 2027, null);
        givenFacts(q, List.of(e), Set.of(2027), false);
        when(research.research(eq(q), any())).thenReturn(pack(List.of()));
        when(llm.complete(anyString(), anyString(), anyInt()))
                .thenReturn(NewStartLlmCompletion.success("2027학년도 인하대 컴퓨터공학과는 150명을 모집하고 경쟁률은 12대 1입니다.", "t", "m"));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).isEqualTo(AdmissionsChatService.MSG_UNGROUNDED_NUMBER);
        assertThat(answer.sources()).isEmpty();
    }

    @Test
    @DisplayName("given 답변 숫자 when 근거와 비교하면 then 연도·한 자리·근거 숫자는 허용하고 나머지만 반환한다")
    void ungroundedNumbers_rules() {
        // given
        var e = fact("dept:1", "t", "합계 101명, 논술 11명", 2027, null);

        // when
        var bad = AdmissionsChatService.ungroundedNumbers("2027학년도 101명 중 논술 11명, 정시 7명, 면접 33명", "질문", List.of(e));

        // then
        assertThat(bad).containsExactly("33");
    }

    @Test
    @DisplayName("given 근거 '지원자 3558명' when 답변이 천 단위 쉼표로 쓰면 then 같은 수로 보고, 없는 수만 잡는다")
    void ungroundedNumbers_ignoresThousandsSeparators() {
        // given
        var e = fact("prior:1", "t", "지원자 3558명, 최종 37명 / 정원외 지원자 14,541명", 2026, null);

        // when
        var ok = AdmissionsChatService.ungroundedNumbers("지원자 3,558명, 최종 37명, 전체 14541명", "질문", List.of(e));
        var bad = AdmissionsChatService.ungroundedNumbers("지원자 3,559명", "질문", List.of(e));

        // then
        assertThat(ok).isEmpty();
        assertThat(bad).containsExactly("3559");
    }

    @Test
    @DisplayName("given 쉼표 나열 when 천 단위 쉼표를 떼면 then 세 자리가 아닌 나열은 그대로 둔다")
    void withoutThousandsSeparators_onlyThreeDigitGroups() {
        // given / when / then
        assertThat(AdmissionsChatService.withoutThousandsSeparators("14,541명 1,000,000원")).isEqualTo("14541명 1000000원");
        assertThat(AdmissionsChatService.withoutThousandsSeparators("2, 3등급과 1,23")).isEqualTo("2, 3등급과 1,23");
        assertThat(AdmissionsChatService.withoutThousandsSeparators("1,2345")).isEqualTo("1,2345");
    }

    @Test
    @DisplayName("given 2028 일정 질문 when 2028 공식자료 제목만 검색되면 then 제목만으로는 일정을 답하지 않고 미발표로 답한다")
    void title_only_2028_material_is_not_enough_for_schedule() {
        // given
        String q = "2028 수시 원서접수는 몇 월인가요?";
        givenFacts(q, List.of(), Set.of(2028), true);
        when(research.research(eq(q), any())).thenReturn(ResearchPack.builder().question(q)
                .confirmedHits(List.of()).plannedHits(List.of())
                .officialDocHits(List.of(fact("material:9", "연세대 2028학년도 수시 시행계획", "연세대학교", 2028, "https://x")))
                .youtubeHits(List.of()).conflictHits(List.of()).guideHits(List.of()).gapNotes(List.of()).build());

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).isEqualTo(AdmissionsChatService.MSG_UNPUBLISHED_2028);
        verify(llm, never()).complete(anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("given 2028 전형 행이 있는 질문 when 묻으면 then 2028 계획 근거로 LLM에 전달한다")
    void planned_2028_type_row_reaches_llm() {
        // given
        String q = "연세대 2028은 뭐가 달라지나요";
        Evidence e = fact("type:3", "연세대학교 2028학년도 활동우수형", "시행계획 방향: 변경 예정", 2028, null);
        givenFacts(q, List.of(e), Set.of(2028), false);
        when(research.research(eq(q), any())).thenReturn(pack(List.of()));
        when(llm.complete(anyString(), anyString(), anyInt()))
                .thenReturn(NewStartLlmCompletion.success("2028학년도는 시행계획 단계로 변경될 수 있습니다.", "t", "m"));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).contains("시행계획");
        assertThat(answer.sources()).extracting(AdmissionsChatService.AnswerSource::id).containsExactly("type:3");
    }

    @Test
    @DisplayName("given 공식자료 제목만 검색된 질문(S15형) when 묻으면 then 본문이 없으므로 LLM을 호출하지 않는다")
    void title_only_materials_do_not_reach_llm() {
        // given
        String q = "2028 수능은 통합사회·통합과학을 본다면서요? 저는 2027 수능인데?";
        givenFacts(q, List.of(), Set.of(2028, 2027), false);
        when(research.research(eq(q), any())).thenReturn(ResearchPack.builder().question(q)
                .confirmedHits(List.of()).plannedHits(List.of())
                .officialDocHits(List.of(
                        fact("material:1", "서울대 2027학년도 수시 모집요강", "서울대학교", 2027, "https://a"),
                        fact("material:5", "연세대 2028학년도 시행계획", "연세대학교", 2028, "https://b")))
                .youtubeHits(List.of()).conflictHits(List.of()).guideHits(List.of()).gapNotes(List.of()).build());

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).isEqualTo(AdmissionsChatService.MSG_TITLE_ONLY);
        assertThat(answer.sources()).isEmpty();
        verify(llm, never()).complete(anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("given 공식자료 제목과 학과 행이 함께 있는 질문 when 묻으면 then 정상 FACT 답변은 차단하지 않고 LLM에 전달한다")
    void material_plus_fact_row_still_reaches_llm() {
        // given
        String q = "인하대 컴퓨터공학과 몇 명 뽑나요";
        Evidence dept = fact("dept:7", "인하대학교 2027학년도 컴퓨터공학과 모집인원", "전형별 모집인원: 합계 101명", 2027, null);
        givenFacts(q, List.of(dept), Set.of(2027), false);
        when(research.research(eq(q), any())).thenReturn(ResearchPack.builder().question(q)
                .confirmedHits(List.of()).plannedHits(List.of())
                .officialDocHits(List.of(fact("material:7", "인하대 2027 수시 모집요강", "인하대학교", 2027, "https://x")))
                .youtubeHits(List.of()).conflictHits(List.of()).guideHits(List.of()).gapNotes(List.of()).build());
        when(llm.complete(anyString(), anyString(), anyInt()))
                .thenReturn(NewStartLlmCompletion.success("2027학년도 기준 101명을 모집합니다.", "t", "m"));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).contains("101명");
        assertThat(answer.sources()).extracting(AdmissionsChatService.AnswerSource::id)
                .containsExactly("dept:7", "material:7");
    }

    @Test
    @DisplayName("given FACT 지식 본문만 있는 질문 when 묻으면 then 사실 근거로 인정해 LLM에 전달한다")
    void fact_knowledge_alone_reaches_llm() {
        // given
        String q = "연세대 2028 변화가 뭐예요";
        Evidence k = fact("knowledge:42", "연세대 2028 시행계획 요약", "활동우수형 신설 방향", 2028, null);
        givenFacts(q, List.of(), Set.of(2028), false);
        when(research.research(eq(q), any())).thenReturn(ResearchPack.builder().question(q)
                .confirmedHits(List.of()).plannedHits(List.of(k))
                .officialDocHits(List.of()).youtubeHits(List.of()).conflictHits(List.of()).guideHits(List.of()).gapNotes(List.of()).build());
        when(llm.complete(anyString(), anyString(), anyInt()))
                .thenReturn(NewStartLlmCompletion.success("2028학년도는 계획 단계로 변경될 수 있습니다.", "t", "m"));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).contains("계획 단계");
        assertThat(answer.sources()).extracting(AdmissionsChatService.AnswerSource::id).containsExactly("knowledge:42");
    }

    @Test
    @DisplayName("given 전국 수시 비중 질문(S13) when 대학 없이 묻으면 then 미발표가 아니라 미수집 문구로 답하고 LLM을 호출하지 않는다")
    void aggregate_stats_question_gets_not_collected_message() {
        // given
        String q = "2028이면 수시 비중이 80% 좀 넘죠? 몇 퍼센트예요?";
        givenFacts(q, List.of(), Set.of(2028), true);
        when(research.research(eq(q), any())).thenReturn(pack(List.of()));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).isEqualTo(AdmissionsChatService.MSG_AGGREGATE_NOT_COLLECTED);
        assertThat(answer.answer()).doesNotContain("아직 발표 전").contains("수집");
        assertThat(answer.answer()).doesNotContainPattern("\\d+\\s*%"); // 수치를 만들어내지 않는다
        verify(llm, never()).complete(anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("given 대학별 2028 일정 질문 when 근거가 없으면 then 미수집이 아니라 미발표 문구를 쓴다")
    void university_2028_schedule_keeps_unpublished_message() {
        // given
        String q = "서울대 2028 수시 원서접수는 몇 월인가요?";
        givenFacts(q, List.of(), Set.of(2028), true);
        when(research.research(eq(q), any())).thenReturn(pack(List.of()));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).isEqualTo(AdmissionsChatService.MSG_UNPUBLISHED_2028);
        assertThat(answer.answer()).contains("아직 발표 전").doesNotContain("수집된 공식 자료가 없어");
    }

    @Test
    @DisplayName("given 대학을 말한 수시 비중 질문 when 묻으면 then 총량 통계 차단에 걸리지 않고 정상 흐름으로 진행한다")
    void aggregate_filter_does_not_block_university_specific_questions() {
        // given
        String q = "서울대 수시 비중이 어떻게 되나요";
        Evidence e = fact("type:1", "서울대학교 2027학년도 지역균형", "모집인원: 414", 2027, null);
        givenFacts(q, List.of(e), Set.of(2027), false);
        when(research.research(eq(q), any())).thenReturn(pack(List.of()));
        when(llm.complete(anyString(), anyString(), anyInt()))
                .thenReturn(NewStartLlmCompletion.success("2027학년도 서울대 지역균형 모집인원은 414명입니다.", "t", "m"));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).contains("414명");
        verify(llm).complete(anyString(), anyString(), anyInt());
    }

    private void givenScheduleFacts(String q, List<Evidence> evidence, List<String> covered, List<String> missing) {
        var parsed = AdmissionsQueryParser.parse(q, UNIVS);
        when(facts.search(eq(q), any())).thenReturn(new AdmissionsFactSearchService.FactResult(
                evidence, parsed, Set.of(2027), false, new AdmissionsFactSearchService.ScheduleCoverage(covered, missing)));
        when(research.research(eq(q), any())).thenReturn(pack(List.of()));
    }

    @Test
    @DisplayName("given 일부 대학 일정만 있는 전체 일정 질문 when 묻으면 then 답변을 포기하지 않고 LLM에 대학별 범위·미확인 대학을 전달하며 출처를 붙인다")
    void all_university_schedule_answers_with_partial_coverage() {
        // given
        String q = "2027학년도 수시 원서접수 일정 알려줘";
        givenScheduleFacts(q, List.of(
                fact("sched:1", "서울대학교 2027학년도 원서접수 (수시)", "일정 원문: 2026.9.8.~9.11.", 2027, "https://snu.test/a"),
                fact("sched:2", "연세대학교 2027학년도 원서접수 (수시)", "일정 원문: 2026.9.9.~9.12.", 2027, "https://yonsei.test/b")),
                List.of("서울대학교", "연세대학교"), List.of("인하대학교"));
        when(llm.complete(anyString(), anyString(), anyInt())).thenReturn(NewStartLlmCompletion.success(
                "2027학년도 기준입니다. 서울대학교 2026.9.8.~9.11., 연세대학교 2026.9.9.~9.12. 인하대학교는 확인된 자료가 없습니다.", "t", "m"));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.ok()).isTrue();
        assertThat(answer.answer()).contains("2027학년도").contains("서울대학교").contains("인하대학교");
        assertThat(answer.sources()).extracting(AdmissionsChatService.AnswerSource::url)
                .containsExactly("https://snu.test/a", "https://yonsei.test/b");
        var user = ArgumentCaptor.forClass(String.class);
        verify(llm).complete(anyString(), user.capture(), anyInt());
        assertThat(user.getValue()).contains("서울대학교, 연세대학교").contains("일정이 확인되지 않은 대학: 인하대학교");
    }

    @Test
    @DisplayName("given 승인된 일정이 하나도 없는 전체 일정 질문 when 묻으면 then 자료 부족 문구로 답하고 LLM을 호출하지 않는다")
    void all_university_schedule_without_data_is_data_shortage_not_ai_failure() {
        // given
        String q = "2027학년도 수시 원서접수 일정 알려줘";
        givenScheduleFacts(q, List.of(), List.of(), UNIVS);

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.ok()).isTrue();
        assertThat(answer.answer()).isEqualTo(AdmissionsChatService.MSG_NO_EVIDENCE);
        assertThat(answer.answer()).doesNotContain("7개 대학");
        verify(llm, never()).complete(anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("given 근거는 있으나 LLM 호출이 실패 when 묻으면 then 자료 부족과 다른 AI 연결 실패(ok=false)로 구분한다")
    void llm_failure_is_distinguished_from_data_shortage() {
        // given
        String q = "2027학년도 수시 원서접수 일정 알려줘";
        givenScheduleFacts(q, List.of(fact("sched:1", "서울대학교 2027학년도 원서접수", "일정 원문: 2026.9.8.", 2027, null)),
                List.of("서울대학교"), List.of("연세대학교", "인하대학교"));
        when(llm.complete(anyString(), anyString(), anyInt())).thenReturn(NewStartLlmCompletion.failed("timeout", true));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.ok()).isFalse();
        assertThat(answer.errorMessage()).contains("AI 서비스 연결에 실패");
        assertThat(answer.errorMessage()).isNotEqualTo(AdmissionsChatService.MSG_NO_EVIDENCE);
    }

    @Test
    @DisplayName("given 검색 단계 예외 when 묻으면 then 검색 오류(ok=false)로 구분하고 LLM을 호출하지 않는다")
    void search_failure_is_distinguished() {
        // given
        String q = "2027학년도 수시 원서접수 일정 알려줘";
        when(facts.search(eq(q), any())).thenThrow(new IllegalStateException("db down"));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.ok()).isFalse();
        assertThat(answer.errorMessage()).isEqualTo(AdmissionsChatService.MSG_SEARCH_FAILED);
        verify(llm, never()).complete(anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("given 캠퍼스가 표기된 근거 when 묻으면 then 시스템 프롬프트가 다른 캠퍼스 질문에 그 자료를 쓰지 말라고 지시한다")
    void campus_rule_is_in_system_prompt() {
        // given
        String q = "고려대 서울캠퍼스 수시 원서접수 일정";
        givenFacts(q, List.of(fact("sched:1", "고려대학교 2027학년도 원서접수 (수시(세종캠퍼스))", "일정 원문: 9.7.", 2027, "https://x")),
                Set.of(2027), false);
        when(research.research(eq(q), any())).thenReturn(pack(List.of()));
        when(llm.complete(anyString(), anyString(), anyInt()))
                .thenReturn(NewStartLlmCompletion.success("서울캠퍼스 자료는 없습니다.", "t", "m"));

        // when
        service.ask(q, null, null);

        // then
        var system = ArgumentCaptor.forClass(String.class);
        verify(llm).complete(system.capture(), anyString(), anyInt());
        assertThat(system.getValue()).contains("[세종캠퍼스]").contains("다른 캠퍼스");
    }

    @Test
    @DisplayName("given 사실 근거와 사설 미러본이 함께 있는 질문 when 묻으면 then 미러본은 공식 자료로 표시되지 않고 프롬프트가 확정 답변을 금지한다")
    void mirror_material_is_not_presented_as_official() {
        // given
        String q = "중앙대 수시 정시 모집 알려줘";
        Evidence mirror = Evidence.builder().stepNo(3).sourceClass(SourceClass.UNVERIFIED_MIRROR)
                .refId("material:13").refUrl("https://mirror.test/13")
                .title("중앙대학교 2027학년도 수시모집요강 (사설 미러본 · 공식 원본 미확보)")
                .excerpt("공식 원본이 아닌 사설 미러본이며 내용이 검증되지 않았다.").note("사설 미러본 (공식 원본 아님)")
                .academicYear(2027).yearConfirmed(true).build();
        givenFacts(q, List.of(fact("sched:9", "중앙대학교 2027학년도 정시 원서접수", "일정 원문: 1.4.", 2027, "https://cau.test/jungsi"), mirror),
                Set.of(2027), false);
        when(research.research(eq(q), any())).thenReturn(pack(List.of()));
        when(llm.complete(anyString(), anyString(), anyInt()))
                .thenReturn(NewStartLlmCompletion.success("2027학년도 정시 원서접수는 1.4.입니다. 수시는 공식 원본이 아니라 확인이 필요합니다.", "t", "m"));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.ok()).isTrue();
        assertThat(answer.sources()).filteredOn(s -> "material:13".equals(s.id()))
                .extracting(AdmissionsChatService.AnswerSource::kind)
                .containsExactly("사설 미러본 (공식 원본 아님)");
        var system = ArgumentCaptor.forClass(String.class);
        verify(llm).complete(system.capture(), anyString(), anyInt());
        assertThat(system.getValue()).contains("사설 미러본").contains("확정적으로 말하지 않는다");
    }

    @Test
    @DisplayName("given 사설 미러본만 근거인 질문 when 묻으면 then 제목만 있는 자료로 보고 LLM을 호출하지 않는다")
    void mirror_only_question_is_title_only_refusal() {
        // given
        String q = "중앙대 수시 전형 알려줘";
        Evidence mirror = Evidence.builder().stepNo(3).sourceClass(SourceClass.UNVERIFIED_MIRROR)
                .refId("material:13").title("중앙대학교 2027학년도 수시모집요강 (사설 미러본 · 공식 원본 미확보)")
                .excerpt("사설 미러본").note("사설 미러본 (공식 원본 아님)").academicYear(2027).yearConfirmed(true).build();
        givenFacts(q, List.of(), Set.of(2027), false);
        when(research.research(eq(q), any())).thenReturn(ResearchPack.builder().question(q)
                .confirmedHits(List.of()).plannedHits(List.of()).officialDocHits(List.of(mirror))
                .youtubeHits(List.of()).conflictHits(List.of()).guideHits(List.of()).gapNotes(List.of()).build());

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).isEqualTo(AdmissionsChatService.MSG_TITLE_ONLY);
        verify(llm, never()).complete(anyString(), anyString(), anyInt());
    }

    private Evidence youtube(String id, String title, String excerpt) {
        return Evidence.builder().stepNo(4).sourceClass(SourceClass.YOUTUBE_OPINION).refId(id)
                .refUrl("https://www.youtube.com/watch?v=abc&t=60").title(title).excerpt(excerpt)
                .note("유튜브 영상 분석 — 공식 자료가 아닌 전문가 해석").academicYear(2028).yearConfirmed(false).build();
    }

    @Test
    @DisplayName("given 대학을 말한 합격 가능성 질문 when 묻으면 then 판단 대신 공식 전형 정보를 정리하라고 지시해 LLM을 호출한다")
    void admission_chance_with_university_gives_reference_info() {
        // given
        String q = "서울대 지역균형 합격 가능성 있을까요?";
        Evidence e = fact("type:1", "서울대학교 2027학년도 지역균형", "모집인원: 523\n수능최저: 3개 영역 3등급 이내", 2027, null);
        givenFacts(q, List.of(e), Set.of(2027), false);
        when(research.research(eq(q), any())).thenReturn(pack(List.of()));
        when(llm.complete(anyString(), anyString(), anyInt())).thenReturn(NewStartLlmCompletion.success(
                "합격 가능성은 판단해 드릴 수 없지만, 지원 판단에 참고할 공식 정보를 정리해 드립니다. 지역균형 모집인원은 523명입니다.", "t", "m"));

        // when
        var answer = service.ask(q, null, null);

        // then
        ArgumentCaptor<String> user = ArgumentCaptor.forClass(String.class);
        verify(llm).complete(anyString(), user.capture(), anyInt());
        assertThat(user.getValue()).contains("[합격 가능성 질문]").contains("판단하거나 추정하지 마라");
        assertThat(answer.answer()).contains("523명");
        assertThat(answer.sources()).extracting(AdmissionsChatService.AnswerSource::id).containsExactly("type:1");
    }

    @Test
    @DisplayName("given 대학을 말한 합격 가능성 질문인데 공식 근거가 없음 when 묻으면 then LLM 없이 합격 가능성 안내 문구를 돌려준다")
    void admission_chance_without_evidence_is_refused() {
        // given
        String q = "연세대 합격 가능성 있을까요?";
        givenFacts(q, List.of(), Set.of(2027), false);
        when(research.research(eq(q), any())).thenReturn(pack(List.of()));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).isEqualTo(AdmissionsChatService.MSG_CHANCE);
        verify(llm, never()).complete(anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("given 관련 유튜브 해석 when 답변이 유튜브 단락을 쓰면 then 시스템 프롬프트에 공식 아님 블록이 있고 출처에 참고로 붙는다")
    void youtube_expert_opinion_is_separate_block_and_reference_source() {
        // given
        String q = "서울대 지역균형 수능최저 알려줘";
        Evidence e = fact("type:1", "서울대학교 2027학년도 지역균형", "수능최저: 3개 영역 3등급 이내", 2027, null);
        givenFacts(q, List.of(e), Set.of(2027), false);
        var yt = youtube("youtube:9", "[유튜브 해석 · 2028학년도 대상] 수능최저 전략", "채널 A: 최저 충족이 관건이라는 해석");
        when(research.research(eq(q), any())).thenReturn(ResearchPack.builder().question(q).confirmedHits(List.of()).plannedHits(List.of())
                .officialDocHits(List.of()).youtubeHits(List.of(yt)).conflictHits(List.of()).guideHits(List.of()).gapNotes(List.of()).build());
        when(llm.complete(anyString(), anyString(), anyInt())).thenReturn(NewStartLlmCompletion.success(
                "서울대 지역균형 수능최저는 3개 영역 3등급 이내입니다.\n참고 — 유튜브 전문가 해석(공식 자료 아님): 채널 A는 최저 충족이 관건이라고 봅니다.", "t", "m"));

        // when
        var answer = service.ask(q, null, null);

        // then
        ArgumentCaptor<String> system = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> user = ArgumentCaptor.forClass(String.class);
        verify(llm).complete(system.capture(), user.capture(), anyInt());
        assertThat(system.getValue()).contains("[참고: 유튜브 전문가 해석 — 공식 자료 아님").contains("최저 충족이 관건");
        assertThat(user.getValue()).contains("숫자를 쓰지 말고");
        assertThat(answer.sources()).extracting(AdmissionsChatService.AnswerSource::kind)
                .containsExactly("공식 자료 (확정)", "유튜브 전문가 해석 (참고, 공식 아님)");
    }

    @Test
    @DisplayName("given 유튜브 해석이 있어도 when 답변이 유튜브를 쓰지 않으면 then 출처에 유튜브를 붙이지 않는다")
    void youtube_source_only_when_used() {
        // given
        String q = "서울대 지역균형 수능최저 알려줘";
        Evidence e = fact("type:1", "서울대학교 2027학년도 지역균형", "수능최저: 3개 영역 3등급 이내", 2027, null);
        givenFacts(q, List.of(e), Set.of(2027), false);
        var yt = youtube("youtube:9", "[유튜브 해석 · 2028학년도 대상] 학종 준비", "관련 없는 해석");
        when(research.research(eq(q), any())).thenReturn(ResearchPack.builder().question(q).confirmedHits(List.of()).plannedHits(List.of())
                .officialDocHits(List.of()).youtubeHits(List.of(yt)).conflictHits(List.of()).guideHits(List.of()).gapNotes(List.of()).build());
        when(llm.complete(anyString(), anyString(), anyInt()))
                .thenReturn(NewStartLlmCompletion.success("서울대 지역균형 수능최저는 3개 영역 3등급 이내입니다.", "t", "m"));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.sources()).extracting(AdmissionsChatService.AnswerSource::kind).containsExactly("공식 자료 (확정)");
    }

    @Test
    @DisplayName("given 공식 근거 없는 2028 질문과 관련 유튜브 해석 when 묻으면 then LLM 없이 미발표 안내 뒤에 유튜브 해석 목록·링크를 참고로 붙인다")
    void no_official_evidence_shows_youtube_reference_list_without_llm() {
        // given
        String q = "고려대 2028 학생부종합 내신 5등급제 영향";
        givenFacts(q, List.of(), Set.of(2028), true);
        var yt = youtube("youtube:3", "[유튜브 해석 · 2028학년도 대상] [전문가 해석] 채널 B: 5등급제에서는 세특 비중이 커진다", "요지");
        when(research.research(eq(q), any())).thenReturn(ResearchPack.builder().question(q).confirmedHits(List.of()).plannedHits(List.of())
                .officialDocHits(List.of()).youtubeHits(List.of(yt)).conflictHits(List.of()).guideHits(List.of()).gapNotes(List.of()).build());

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).startsWith(AdmissionsChatService.MSG_UNPUBLISHED_2028)
                .contains("참고 — 관련 유튜브 전문가 해석(공식 자료 아님").contains("채널 B: 5등급제에서는 세특 비중이 커진다");
        assertThat(answer.sources()).singleElement().satisfies(src -> {
            assertThat(src.kind()).isEqualTo("유튜브 전문가 해석 (참고, 공식 아님)");
            assertThat(src.url()).isEqualTo("https://www.youtube.com/watch?v=abc&t=60");
        });
        verify(llm, never()).complete(anyString(), anyString(), anyInt());
    }

    private static Evidence priorWithExcerpt(String title, String excerpt) {
        return Evidence.builder().stepNo(1).sourceClass(SourceClass.OFFICIAL_PRIOR_RESULT).refId("prior:" + title.hashCode())
                .title(title).excerpt(excerpt).academicYear(2026).yearConfirmed(true).build();
    }

    @Test
    @DisplayName("given 출처 제목 괄호에 '반영방법'·'모집단위 기준'이 있는 문서 when 산출 단서를 뽑으면 then 그 괄호 문장을 원문 그대로, 다른 괄호는 무시한다")
    void priorCaveat_extractsOnlyMethodClause() {
        // given
        String hannam = "한남대학교 2026학년도 수시 입시결과: 2026학년도 한남대학교 수시 입시결과(2027학년도 모집단위 기준, 학생부교과는 2027학년도 교과성적 반영방법을 반영한 전년도 입시결과)";
        String other = "국립경국대학교 2026학년도 수시 입시결과: 자료(최종)(첨부: 2027학년도 수시모집 교과성적 산출프로그램 및 전년도 입시 성적 결과 자료.xlsm)";

        // when
        String a = AdmissionsFactSearchService.priorCaveat(hannam);
        String b = AdmissionsFactSearchService.priorCaveat(other);

        // then
        assertThat(a).isEqualTo("2027학년도 모집단위 기준, 학생부교과는 2027학년도 교과성적 반영방법을 반영한 전년도 입시결과");
        assertThat(b).isNull();
        assertThat(AdmissionsFactSearchService.priorCaveat(null)).isNull();
    }

    @Test
    @DisplayName("given 산출 단서가 있는 지난해 결과 근거 when 답변에 그 문장이 없으면 then 대학 이름과 함께 끝에 한 번만 덧붙인다")
    void withPriorCaveats_appendsMissingCaveatOnce() {
        // given
        String caveat = "2026학년도 수시모집 최종 등록자의 성적을 2027학년도 수시모집 학생부 반영방법에 따라 산출";
        String excerpt = AdmissionsFactSearchService.withCaveat(caveat, "모집인원 41명, 경쟁률 6.8:1");
        List<Evidence> ev = List.of(priorWithExcerpt("대구가톨릭대학교 2026학년도(지난해) 수시 입시결과: 학생부교과(교과전형) 자율전공학부", excerpt),
                priorWithExcerpt("대구가톨릭대학교 2026학년도(지난해) 수시 입시결과: 학생부교과(교과전형) 영어학과", excerpt),
                priorWithExcerpt("예시대학교 2026학년도(지난해) 수시 입시결과: 일반 국어과", "모집인원 3명"));

        // when
        String out = AdmissionsChatService.withPriorCaveats("자율전공학부 경쟁률은 6.8:1입니다.", ev);
        String kept = AdmissionsChatService.withPriorCaveats("이 결과는 " + caveat + "한 값입니다.", ev);

        // then
        assertThat(out).endsWith("※ 대구가톨릭대학교 지난해 결과의 산출 기준(원문): " + caveat);
        assertThat(out.split("※", -1)).hasSize(2);
        assertThat(kept).isEqualTo("이 결과는 " + caveat + "한 값입니다.");
    }

    @Test
    @DisplayName("given 산출 단서가 없는 지난해 결과 근거 when 단서를 붙이면 then 답변을 바꾸지 않는다")
    void withPriorCaveats_noCaveat_unchanged() {
        // given
        List<Evidence> ev = List.of(priorWithExcerpt("예시대학교 2026학년도(지난해) 수시 입시결과: 일반 국어과", "모집인원 3명"));

        // when
        String out = AdmissionsChatService.withPriorCaveats("국어과 모집인원은 3명입니다.", ev);

        // then
        assertThat(out).isEqualTo("국어과 모집인원은 3명입니다.");
    }

    @Test
    @DisplayName("given 2028 전국 수시 비중 질문 when 대교협 발표 지식이 근거로 있으면 then 거절하지 않고 그 근거로 답한다")
    void aggregate_2028_question_uses_official_knowledge() {
        // given
        String q = "2028학년도 수시 비중은 몇 퍼센트예요?";
        givenFacts(q, List.of(), Set.of(2028), true);
        Evidence kcue = fact("knowledge:7", "2028학년도 전국 모집인원과 수시·정시 비율",
                "대교협 발표(2026-04-30): 전체 348,789명, 수시 281,895명(80.8%), 정시 66,894명(19.2%)", 2028,
                "https://www.kcue.or.kr/x.pdf");
        when(research.research(eq(q), any())).thenReturn(ResearchPack.builder().question(q)
                .confirmedHits(List.of()).plannedHits(List.of(kcue)).officialDocHits(List.of())
                .youtubeHits(List.of()).conflictHits(List.of()).guideHits(List.of()).gapNotes(List.of()).build());
        when(llm.complete(anyString(), anyString(), anyInt()))
                .thenReturn(NewStartLlmCompletion.success("2028학년도 기준 대교협 발표에 따르면 수시는 80.8%입니다.", "t", "m"));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).contains("80.8%");
        verify(llm).complete(anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("given 2028 질문 when 프롬프트를 만들면 then 아직 수집하지 않은 자료 목록을 붙인다")
    void reform_notes_list_research_status_for_2028() {
        // given / when
        String notes = AdmissionsChatService.reformNotes("2028 정시 반영비율 알려줘", true);

        // then
        assertThat(notes).contains("[2028 수집 현황]").contains("5등급 교과 반영 방법").doesNotContain("[뒤 학년도 안내]");
    }

    @Test
    @DisplayName("given 2028 질문 when 프롬프트를 만들면 then 시행계획 요약을 수집한 211개 대학 목록을 붙이고 '일부만'이라고 하지 않는다")
    void reform_notes_list_collected_universities() {
        // given / when
        String notes = AdmissionsChatService.reformNotes("단국대 2028 수능최저 알려줘", true);

        // then
        assertThat(notes).contains("수집한 대학(211곳)").contains("단국대").contains("숭실대").contains("포스텍")
                .contains("부산대").contains("한양대 ERICA").contains("한국항공대")
                .contains("고려대 세종").contains("계명대").contains("경인교대")
                .contains("KAIST").contains("춘천교대").contains("우석대")
                .contains("단국대 천안").contains("코리아텍").contains("광주여대")
                .contains("경동대 메디컬").contains("부산가톨릭대").contains("제주국제대").contains("광주가톨릭대").contains("호남신학대").contains("송원대").contains("예수대").contains("한국전통문화대").contains("루터대").contains("대신대").contains("한국농수산대").contains("감리교신학대").contains("광신대").contains("영산선학대")
                .doesNotContain("일부만");
        assertThat(AdmissionsChatService.COLLECTED_UNIVERSITIES_2028.split(", ")).hasSize(211).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("코디 답변 규칙은 학생 상황 질문에 '상황 정리 → 비교 → 할 일' 순서로 자세히 답하게 하고, 근거·금지 규칙은 그대로 둔다")
    void codiAnswerRules_detailedButGrounded() {
        // given / when
        String rules = AdmissionsChatService.CODI_ANSWER_RULES;

        // then: 간결 지시 대신 상담 구조를 쓰고, 합격 판단 금지·근거 외 수치 금지는 남는다
        assertThat(rules).contains("① 상황 정리").contains("③ 지금 할 일").contains("합격 가능성은 판단하지 않는다")
                .contains("합격선·합격 확률·전년도 입시결과를 만들어내지 않는다")
                .contains("근거에 없는 대학명·전형명·날짜·인원·비율을 만들어내지 않는다")
                .doesNotContain("불필요하게 장황하게 설명하지 않는다");
    }

    @Test
    @DisplayName("given 수집한 대학의 2028 질문 when 프롬프트를 만들면 then 근거에 그 대학 자료가 있으면 그것으로 답하라고 안내한다")
    void reform_notes_tell_to_use_collected_university_evidence() {
        // given: 서울·수도권 주요 대학 시행계획 요약을 수집한 뒤의 2028 대학별 질문
        String question = "인하대 2028 수능최저 알려줘";

        // when
        String notes = AdmissionsChatService.reformNotes(question, true);

        // then: 전부 '수집 안 함'으로 단정하지 않고, 근거에 있으면 그 자료로 답하게 한다
        assertThat(notes).contains("근거에 질문한 대학의 자료가 있으면 그 자료로 답하고")
                .contains("위 211개 대학 외 대학")
                .doesNotContain("이 상담에 아직 수집하지 않은 자료: 대학별 2028학년도 시행계획 세부");
    }

    @Test
    @DisplayName("given 예비 고1·중3 질문 when 프롬프트를 만들면 then 2028과 같은 제도라는 안내를 붙인다")
    void reform_notes_explain_later_cohorts() {
        // given / when
        String preHigh = AdmissionsChatService.reformNotes("예비 고1은 내신이 어떻게 되나요?", true);
        String middle = AdmissionsChatService.reformNotes("중3인데 과목 선택은 언제 하나요?", true);
        String unrelated = AdmissionsChatService.reformNotes("그 중 3개 대학만 비교해 줘", false);

        // then
        assertThat(preHigh).contains("[뒤 학년도 안내]").contains("2030학년도");
        assertThat(middle).contains("[뒤 학년도 안내]");
        assertThat(unrelated).isEmpty();
    }

    @Test
    @DisplayName("given 2028 미발표 안내 when 보여 주면 then 지금 수집 중인 자료를 함께 알린다")
    void unpublished_message_lists_collecting_items() {
        // given / when
        String msg = AdmissionsChatService.MSG_UNPUBLISHED_2028;

        // then
        assertThat(msg).contains("아직 발표 전").contains("수집 중인 자료").contains(AdmissionsChatService.RESEARCH_STATUS_2028);
    }

    @Test
    @DisplayName("given 화면 학년도 2028 when 질문에 학년도나 '올해' 표현이 있으면 then 질문 쪽 학년도를 쓴다")
    void question_year_wins_over_selected_year() {
        // given / when
        Integer explicit2027 = AdmissionsChatService.effectiveYear("서울대 2027학년도 경영학과 모집 정보", 2028);
        Integer thisYear = AdmissionsChatService.effectiveYear("감신대 올해 수시 경쟁률 알려줘", 2028);
        Integer preSenior = AdmissionsChatService.effectiveYear("예비 고3 내신은 몇 등급제인가요?", 2028);
        Integer preHigh = AdmissionsChatService.effectiveYear("2030학년도 예비 고1 수능은?", 2027);
        Integer both = AdmissionsChatService.effectiveYear("2027과 2028 수능 차이", 2028);
        Integer plain = AdmissionsChatService.effectiveYear("내신 5등급제는 어떻게 바뀌나요?", 2028);

        // then
        assertThat(explicit2027).isEqualTo(2027);
        assertThat(thisYear).isEqualTo(2027);
        assertThat(preSenior).as("예비 고3은 2028학년도").isEqualTo(2028);
        assertThat(preHigh).as("2030은 같은 제도인 2028로").isEqualTo(2028);
        assertThat(both).as("두 학년도면 전체").isNull();
        assertThat(plain).isEqualTo(2028);
    }

    @Test
    @DisplayName("given 질문에 학년도가 없을 때 when 말머리 지시를 만들면 then 적용 학년도(기본 2028 화면이면 2028)를 쓴다")
    void year_label_follows_answer_year() {
        // given / when
        String reform = AdmissionsChatService.yearLabelNote(2028);
        String current = AdmissionsChatService.yearLabelNote(2027);
        String unset = AdmissionsChatService.yearLabelNote(null);

        // then
        assertThat(reform).contains("'2028학년도 기준'").doesNotContain("2027");
        assertThat(current).contains("'2027학년도 기준'");
        assertThat(unset).as("학년도 선택이 없으면 확정 자료인 2027").contains("'2027학년도 기준'");
    }

    // ── 2026-11-22 운영 결함 재현(차원연산4 확인 5문항 중 3건) ─────────────────────────

    @Test
    @DisplayName("given 대학 없는 2028 수능 질문과 연세대 2028 행 20개 when 묻으면 then 교육부·평가원 제도 항목이 근거에 들어가고 연세대 행은 4개 이하로 줄어든다")
    void general_2028_policy_question_keeps_official_items_ahead_of_university_rows() {
        // given
        String q = "2028학년도 수능은 어떻게 바뀌나요?";
        List<Evidence> yonsei = new java.util.ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            yonsei.add(fact("type:" + i, "연세대학교 2028학년도 정시 일반전형 " + i + "번", "전형방법: 수능 위주", 2028,
                    "https://yonsei.test/" + i));
        }
        givenFacts(q, yonsei, Set.of(2028), false);
        Evidence csat = fact("knowledge:14070", "2028학년도 통합형 수능 — 선택과목 폐지, 영역별 범위·문항 수·시간",
                "국어·수학 선택과목 폐지, 탐구는 통합사회·통합과학", 2028, "https://m.korea.kr/x");
        when(research.research(eq(q), any())).thenReturn(ResearchPack.builder().question(q)
                .confirmedHits(List.of()).plannedHits(List.of(csat)).officialDocHits(List.of())
                .youtubeHits(List.of()).conflictHits(List.of()).guideHits(List.of()).gapNotes(List.of()).build());
        when(llm.complete(anyString(), anyString(), anyInt()))
                .thenReturn(NewStartLlmCompletion.success("2028학년도 수능은 국어·수학 선택과목이 없어집니다.", "t", "m"));

        // when
        service.ask(q, 2028, null);

        // then
        var system = ArgumentCaptor.forClass(String.class);
        verify(llm).complete(system.capture(), anyString(), anyInt());
        assertThat(system.getValue()).contains("2028학년도 통합형 수능");
        assertThat(system.getValue().split("연세대학교 2028학년도", -1).length - 1).isLessThanOrEqualTo(4);
    }

    @Test
    @DisplayName("given 학년도를 적지 않은 제도 질문 when 화면 학년도가 2027이거나 없으면 then 2028 제도 자료를 찾는다(올해·고3 표현과 대학 학년도는 그대로)")
    void reform_topic_without_year_uses_2028() {
        // given / when / then
        assertThat(AdmissionsChatService.effectiveYear("내신 5등급제는 언제부터 적용되나요?", 2027)).isEqualTo(2028);
        assertThat(AdmissionsChatService.effectiveYear("내신 5등급제는 언제부터 적용되나요?", null)).isEqualTo(2028);
        assertThat(AdmissionsChatService.effectiveYear("통합형 수능은 뭐가 달라요?", 2027)).isEqualTo(2028);
        assertThat(AdmissionsChatService.effectiveYear("고교학점제에서 과목은 어떻게 골라요?", null)).isEqualTo(2028);
        assertThat(AdmissionsChatService.effectiveYear("예비 고1인데 수시 준비는 어떻게 하나요?", 2027)).isEqualTo(2028);
        assertThat(AdmissionsChatService.effectiveYear("올해 수시 원서접수 일정", 2028)).as("제도어 없는 올해 입시 표현은 2027").isEqualTo(2027);
        assertThat(AdmissionsChatService.effectiveYear("서울대 2027학년도 수시 원서접수", 2028)).isEqualTo(2027);
        assertThat(AdmissionsChatService.effectiveYear("서울대 수시 원서접수 일정", 2027)).as("제도 질문이 아니면 화면 학년도").isEqualTo(2027);
    }

    @Test
    @DisplayName("given 대학을 정하지 않은 수시 원서접수 질문과 일정 있는 대학 11곳 when 묻으면 then 4곳만 예로 들게 하고 미확인 대학 목록을 넘기지 않으며 대학을 알려 달라는 안내를 붙인다")
    void all_university_schedule_is_summarized_with_university_request() {
        // given
        String q = "2027학년도 수시 원서접수 기간 알려줘";
        List<String> covered = new java.util.ArrayList<>();
        for (int i = 1; i <= 11; i++) covered.add("가" + i + "대학교");
        List<String> missing = new java.util.ArrayList<>();
        for (int i = 1; i <= 150; i++) missing.add("없는" + i + "대학교");
        List<String> shown = covered.subList(0, 4);
        List<Evidence> rows = new java.util.ArrayList<>();
        for (String u : shown) rows.add(fact("sched:" + u, u + " 2027학년도 원서접수 (수시)", "일정 원문: 2026.9.8.~9.11.", 2027, null));
        var parsed = AdmissionsQueryParser.parse(q, UNIVS);
        when(facts.search(eq(q), any())).thenReturn(new AdmissionsFactSearchService.FactResult(rows, parsed, Set.of(2027), false,
                new AdmissionsFactSearchService.ScheduleCoverage(covered, missing, shown)));
        when(research.research(eq(q), any())).thenReturn(pack(List.of()));
        when(llm.complete(anyString(), anyString(), anyInt())).thenReturn(NewStartLlmCompletion.success(
                "2027학년도 기준입니다. 가1대학교 2026.9.8.~9.11.", "t", "m"));

        // when
        var answer = service.ask(q, null, null);

        // then
        var user = ArgumentCaptor.forClass(String.class);
        verify(llm).complete(anyString(), user.capture(), anyInt());
        assertThat(user.getValue()).contains("가1대학교, 가2대학교, 가3대학교, 가4대학교").contains("11곳")
                .doesNotContain("없는149대학교").doesNotContain("가9대학교");
        assertThat(answer.answer()).contains("대학 이름을 알려 주시면");
    }

    @Test
    @DisplayName("given '올해 고3'처럼 올해 표현이 있지만 제도 비교·마지막 입시를 묻는 질문 when 학년도를 정하면 then 학년별 제도 자료가 있는 2028로 찾는다")
    void cohort_reform_question_with_this_year_wording_uses_2028() {
        // given / when / then: 운영 평가 ev-2028-015가 '2027학년도 기준… 모릅니다'로 답한 질문
        assertThat(AdmissionsChatService.effectiveYear("올해 고3은 어떤 제도의 마지막 입시인가요?", 2028)).isEqualTo(2028);
        assertThat(AdmissionsChatService.effectiveYear("올해 고3도 5등급제인가요?", 2028)).isEqualTo(2028);
        assertThat(AdmissionsChatService.effectiveYear("올해 고3이 9등급제 마지막인가요?", null)).isEqualTo(2028);
        assertThat(AdmissionsChatService.effectiveYear("올해 수시 경쟁률 알려 주세요", 2028)).as("제도어 없으면 그대로 2027").isEqualTo(2027);
    }

    @Test
    @DisplayName("given 2028 권장과목 질문 when 공식 권장과목 지식이 근거로 있으면 then 미수집으로 막지 않고 그 근거로 답한다")
    void recommended_courses_question_uses_official_knowledge() {
        // given
        String q = "상위 20개 대학 중 권장과목을 발표한 곳은 몇 곳이에요?";
        givenFacts(q, List.of(), Set.of(2028), true);
        Evidence stats = fact("knowledge:13920", "2028학년도 대학 권장과목 발표 현황",
                "상위 20개 대학 중 15곳이 권장과목을 발표", 2028, "https://example.org/a");
        when(research.research(eq(q), any())).thenReturn(ResearchPack.builder().question(q)
                .confirmedHits(List.of()).plannedHits(List.of(stats)).officialDocHits(List.of())
                .youtubeHits(List.of()).conflictHits(List.of()).guideHits(List.of()).gapNotes(List.of()).build());
        when(llm.complete(anyString(), anyString(), anyInt()))
                .thenReturn(NewStartLlmCompletion.success("2028학년도 기준 상위 20개 대학 중 15곳이 권장과목을 발표했습니다.", "t", "m"));

        // when
        var answer = service.ask(q, 2028, null);

        // then
        assertThat(answer.answer()).contains("15곳").isNotEqualTo(AdmissionsChatService.MSG_NOT_COLLECTED);
        verify(llm).complete(anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("given 2028 권장과목 질문 when 근거가 하나도 없으면 then LLM을 호출하지 않고 미발표로 안내한다")
    void recommended_courses_question_without_evidence_is_refused() {
        // given
        String q = "연세대 2028 권장과목 전체 목록 알려 주세요.";
        givenFacts(q, List.of(), Set.of(2028), true);
        when(research.research(eq(q), any())).thenReturn(pack(List.of()));

        // when
        var answer = service.ask(q, 2028, null);

        // then
        assertThat(answer.answer()).isNotBlank();
        verify(llm, never()).complete(anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("given 근거가 있는 질문 when retrieve then 근거·출처를 주고 LLM 호출·상담 기록 저장은 하지 않는다")
    void retrieve_returns_evidence_without_llm_or_session() {
        // given
        var sessions = mock(AdmissionsCounselingSessionRepository.class);
        var retrieving = new AdmissionsChatService(llm, research, facts, sessions);
        String q = "인하대 컴퓨터공학과 몇 명 뽑나요";
        Evidence e = fact("dept:7", "인하대학교 2027학년도 컴퓨터공학과 모집인원", "전형별 모집인원: 합계 101명", 2027, null);
        givenFacts(q, List.of(e), Set.of(2027), false);
        when(research.research(eq(q), any())).thenReturn(pack(List.of(guide())));

        // when
        var r = retrieving.retrieve(q, null);

        // then
        assertThat(r.ok()).isTrue();
        assertThat(r.message()).isNull();
        assertThat(r.evidence()).contains("합계 101명").contains("인하대학교 2027학년도 컴퓨터공학과 모집인원");
        assertThat(r.sources()).extracting(AdmissionsChatService.AnswerSource::id).containsExactly("dept:7");
        assertThat(r.answerRules()).contains("근거에 없는");
        verify(llm, never()).complete(anyString(), anyString(), anyInt());
        verify(sessions, never()).save(any());
    }

    @Test
    @DisplayName("given 대학 없는 합격 가능성 질문 when retrieve then 홈페이지 상담과 같은 안내를 message로 주고 근거는 없다")
    void retrieve_refusal_matches_chat_policy() {
        // given
        String q = "합격 가능성 높은 조합으로 6장 추천해 주세요.";
        givenFacts(q, List.of(), Set.of(2027), false);

        // when
        var r = service.retrieve(q, null);

        // then
        assertThat(r.ok()).isTrue();
        assertThat(r.message()).isEqualTo(AdmissionsChatService.MSG_CHANCE_NEED_TARGET);
        assertThat(r.evidence()).isEmpty();
        verify(llm, never()).complete(anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("given 9등급제를 5등급제로 바꿔 달라는 질문 when retrieve then 환산 전용 안내를 주고 합격 안내는 쓰지 않는다")
    void retrieve_gradeConversion_dedicatedMessage() {
        // given
        String q = "9등급제 2.5등급이면 5등급제로는 몇 등급이에요?";
        givenFacts(q, List.of(), Set.of(2028), false);

        // when
        var r = service.retrieve(q, null);

        // then
        assertThat(r.message()).isEqualTo(AdmissionsChatService.MSG_GRADE_CONVERSION).doesNotContain("합격 가능성");
        assertThat(r.evidence()).isEmpty();
    }

    @Test
    @DisplayName("given 9등급·5등급을 함께 말해도 바꿔 달라는 말이 없으면 when 판별 then 환산 질문이 아니다")
    void asksGradeConversion_needsConversionWord() {
        // given / when / then
        assertThat(AdmissionsChatService.asksGradeConversion("9등급제 2.5등급이면 5등급제로는 몇 등급이에요?")).isTrue();
        assertThat(AdmissionsChatService.asksGradeConversion("5등급제는 고1만 적용되고 고2·고3은 9등급인가요?")).isFalse();
        assertThat(AdmissionsChatService.asksGradeConversion("예전 9등급제에서는 1등급이 몇 %였나요?")).isFalse();
    }

    @Test
    @DisplayName("given 질문 주제어가 근거에 거의 없을 때 when 판별 then 근거 없음, 주제어가 맞으면 근거 있음")
    void weakEvidence_byTopicCoverage() {
        // given
        Evidence schedule = fact("knowledge:1", "2028 대입 일정 — 수시 원서 2027.9.20~23", "수시 원서접수는 9월 중순이다.", 2028, null);
        Evidence credit = fact("knowledge:2", "고교학점제 과목 구조", "공통과목·일반선택·진로선택·융합선택으로 나뉜다.", 2028, null);

        // when / then
        assertThat(AdmissionsChatService.weakEvidence("2028 수능 응시료는 얼마예요?", List.of("2028", "수능", "응시료"),
                List.of(schedule), List.of())).as("응시료 자료 없음").isTrue();
        assertThat(AdmissionsChatService.weakEvidence("2028학년도 수시 원서접수는 언제로 바뀌나요?",
                List.of("2028학년도", "수시", "원서접수", "바뀌나요"), List.of(schedule), List.of())).isFalse();
        assertThat(AdmissionsChatService.weakEvidence("고교학점제 과목 구조가 어떻게 돼요?", List.of("고교학점제", "과목", "구조"),
                List.of(credit), List.of())).isFalse();
    }

    @Test
    @DisplayName("given 대학 줄임말 말고 주제어가 없는 질문 when 판별 then 그 대학 근거가 있으면 근거 없음으로 막지 않는다")
    void weakEvidence_ignoresUniversityAlias() {
        // given
        Evidence busanEdu = fact("knowledge:4", "부산교육대학교 2028학년도 정시 영역별 반영비율·학생부 반영", "정시 나군 수능(일반전형) 120명", 2028, null);
        Evidence postech = fact("knowledge:5", "포항공과대학교 2028학년도 전형과 모집인원", "수시 학생부종합", 2028, null);

        // when / then
        assertThat(AdmissionsChatService.weakEvidence("부산교대 2028 정시", List.of("부산교대", "2028", "정시"),
                List.of(busanEdu), List.of("부산교육대학교"))).isFalse();
        assertThat(AdmissionsChatService.weakEvidence("포스텍 2028 수시", List.of("포스텍", "2028", "수시"),
                List.of(postech), List.of("포항공과대학교"))).isFalse();
        // 대학 이름 외 주제어가 근거에 없으면 지금처럼 근거 없음
        assertThat(AdmissionsChatService.weakEvidence("부산교대 2028 응시료", List.of("부산교대", "2028", "응시료"),
                List.of(busanEdu), List.of("부산교육대학교"))).isTrue();
    }

    @Test
    @DisplayName("given 대학과 캠퍼스 이름만 있는 질문 when 판별 then 캠퍼스 이름은 주제어로 세지 않아 근거 없음으로 막지 않는다")
    void weakEvidence_ignoresCampusWord() {
        // given: 가천대 요약 근거(본문에 「글로벌캠퍼스」라는 말이 없음)
        Evidence gachon = fact("knowledge:6", "가천대학교 2028학년도 전형과 모집인원", "수시 학생부교과(지역균형) 모집", 2028, null);

        // when / then
        assertThat(AdmissionsChatService.weakEvidence("가천대 글로벌캠퍼스 2028 수시", List.of("가천대", "글로벌캠퍼스", "2028", "수시"),
                List.of(gachon), List.of("가천대학교"))).isFalse();
        // 캠퍼스 이름 외 주제어가 근거에 없으면 지금처럼 근거 없음
        assertThat(AdmissionsChatService.weakEvidence("가천대 글로벌캠퍼스 응시료", List.of("가천대", "글로벌캠퍼스", "응시료"),
                List.of(gachon), List.of("가천대학교"))).isTrue();
        // 대학을 말하지 않은 질문은 그대로(캠퍼스 이름도 주제어)
        assertThat(AdmissionsChatService.weakEvidence("글로벌캠퍼스 셔틀", List.of("글로벌캠퍼스", "셔틀"),
                List.of(gachon), List.of())).isTrue();
    }

    @Test
    @DisplayName("given 2029~2031학년도 대학별 질문 when 판별 then 근거 없음(대학별 계획 미발표)")
    void weakEvidence_laterYearUniversity() {
        // given
        Evidence snu = fact("knowledge:3", "서울대학교 2028학년도 전형과 모집인원", "정시 모집인원 안내", 2028, null);

        // when / then
        assertThat(AdmissionsChatService.weakEvidence("2030학년도 서울대 정시 모집인원은 몇 명이에요?",
                List.of("2030학년도", "서울대", "정시", "모집인원"), List.of(snu), List.of("서울대학교"))).isTrue();
    }

    @Test
    @DisplayName("given 근거가 질문 주제와 맞지 않을 때 when retrieve then noEvidence=true, 「F2R 자료에 아직 없습니다」, 근거 비움")
    void retrieve_weakEvidence_returnsNoEvidence() {
        // given
        String q = "2028 수능 응시료는 얼마예요?";
        Evidence e = fact("knowledge:1", "2028 대입 일정 — 수시 원서 2027.9.20~23", "수시 원서접수는 9월 중순이다.", 2028, null);
        givenFacts(q, List.of(e), Set.of(2028), false);
        when(research.research(eq(q), any())).thenReturn(pack(List.of()));
        when(research.keywordsOf(q)).thenReturn(List.of("2028", "수능", "응시료"));

        // when
        var r = service.retrieve(q, null);

        // then
        assertThat(r.noEvidence()).isTrue();
        assertThat(r.message()).startsWith("F2R 자료에 아직 없습니다");
        assertThat(r.evidence()).isEmpty();
        assertThat(r.sources()).isEmpty();
    }

    @Test
    @DisplayName("given 빈 질문 when retrieve then ok=false와 입력 안내를 준다")
    void retrieve_empty_question_fails() {
        // given
        String q = "   ";

        // when
        var r = service.retrieve(q, null);

        // then
        assertThat(r.ok()).isFalse();
        assertThat(r.message()).isEqualTo("질문을 입력해 주세요.");
    }

    @Test
    @DisplayName("유튜브 참고 목록은 자막으로 확인한 전문가 의견으로 안내하고 '발언 미확인' 문구를 쓰지 않는다")
    void youtubeReferenceText_verifiedWording() {
        // given
        Evidence yt = Evidence.builder().stepNo(4).sourceClass(SourceClass.YOUTUBE_OPINION).refId("youtube:1")
                .title("[유튜브 해석 · 2028학년도 대상] 탐구 최저 표기 차이를 확인한다").excerpt("x").build();
        ResearchPack p = ResearchPack.builder().question("q").confirmedHits(List.of()).plannedHits(List.of())
                .officialDocHits(List.of()).youtubeHits(List.of(yt)).conflictHits(List.of())
                .guideHits(List.of()).gapNotes(List.of()).build();

        // when
        String text = AdmissionsChatService.youtubeReferenceText(p);

        // then
        assertThat(text).contains("영상 속 발언을 정리한 요지").contains("탐구 최저 표기 차이를 확인한다");
        assertThat(text).doesNotContain("직접 확인한 것은 아닙니다");
    }

    private Evidence article() {
        return Evidence.builder().stepNo(6).sourceClass(SourceClass.F2R_ARTICLE).refId("article:3")
                .refUrl("https://feel2real.co.kr/admissions/articles/3")
                .title("[F2R 바뀌는 입시 · 1-③] 내신 5등급제, 무엇이 달라지나")
                .excerpt("1등급 비율은 상위 10%로 넓어진다.").note("F2R 해설 글").yearConfirmed(false).build();
    }

    private ResearchPack packWithArticle(String q) {
        return ResearchPack.builder().question(q).confirmedHits(List.of()).plannedHits(List.of())
                .officialDocHits(List.of()).youtubeHits(List.of()).conflictHits(List.of())
                .guideHits(List.of()).articleHits(List.of(article())).gapNotes(List.of()).build();
    }

    @Test
    @DisplayName("given 해설 글이 검색된 질문 when 답하면 then 프롬프트에 해설 글 블록이 따로 들어가고 글 주소가 참고 출처로 붙는다")
    void article_hits_go_to_prompt_block_and_sources() {
        // given
        String q = "인하대 컴퓨터공학과 몇 명 뽑나요";
        Evidence e = fact("dept:7", "인하대학교 2027학년도 컴퓨터공학과 모집인원", "전형별 모집인원: 합계 101명", 2027, null);
        givenFacts(q, List.of(e), Set.of(2027), false);
        when(research.research(eq(q), any())).thenReturn(packWithArticle(q));
        ArgumentCaptor<String> system = ArgumentCaptor.forClass(String.class);
        when(llm.complete(system.capture(), anyString(), anyInt()))
                .thenReturn(NewStartLlmCompletion.success("인하대 컴퓨터공학과는 101명을 모집합니다.", "t", "m"));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(system.getValue()).contains("[참고: F2R 「바뀌는 입시」 해설 글").contains("내신 5등급제, 무엇이 달라지나");
        assertThat(answer.sources()).anyMatch(s -> "article:3".equals(s.id())
                && "https://feel2real.co.kr/admissions/articles/3".equals(s.url())
                && s.kind().contains("F2R 바뀌는 입시 해설"));
    }

    @Test
    @DisplayName("given 해설 글에만 있는 수치 when 답에 쓰면 then 근거 없는 숫자로 버리지 않는다")
    void article_numbers_count_as_grounded() {
        // given
        String q = "인하대 컴퓨터공학과 몇 명 뽑나요";
        Evidence e = fact("dept:7", "인하대학교 2027학년도 컴퓨터공학과 모집인원", "전형별 모집인원: 합계 101명", 2027, null);
        givenFacts(q, List.of(e), Set.of(2027), false);
        when(research.research(eq(q), any())).thenReturn(packWithArticle(q));
        when(llm.complete(anyString(), anyString(), anyInt()))
                .thenReturn(NewStartLlmCompletion.success("101명을 모집하며, F2R 바뀌는 입시 해설에 따르면 1등급은 상위 10%입니다.", "t", "m"));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).contains("상위 10%");
    }

    @Test
    @DisplayName("given 공식 근거 없이 해설 글만 맞는 질문 when 묻으면 then 안내 뒤에 해설 글 제목과 주소를 참고로 준다")
    void refusal_lists_article_references() {
        // given
        String q = "내신 5등급제 뭐가 바뀌나요";
        givenFacts(q, List.of(), Set.of(2027), false);
        when(research.research(eq(q), any())).thenReturn(packWithArticle(q));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).contains("F2R 「바뀌는 입시」 해설 글").contains("내신 5등급제, 무엇이 달라지나");
        assertThat(answer.sources()).extracting(AdmissionsChatService.AnswerSource::id).containsExactly("article:3");
        verify(llm, never()).complete(anyString(), anyString(), anyInt());
    }

    @Test
    @DisplayName("given 해설 글이 없는 조사 결과 when 블록·출처를 만들면 then 빈 블록과 빈 출처다")
    void no_article_hits_add_nothing() {
        // given
        ResearchPack p = pack(List.of());

        // when
        String block = AdmissionsChatService.buildArticleBlock(p);
        var sources = AdmissionsChatService.articleSources(p);

        // then
        assertThat(block).isEmpty();
        assertThat(sources).isEmpty();
    }

    @Test
    @DisplayName("given 공식 근거가 질문과 맞지 않는 코디 검색 when 맞는 해설 글이 있으면 then 근거 없음 안내 뒤에 해설 글 제목·주소를 준다")
    void weak_evidence_retrieval_lists_article_references() {
        // given
        String q = "인하대 응시료 얼마예요";
        Evidence e = fact("dept:7", "인하대학교 2027학년도 컴퓨터공학과 모집인원", "전형별 모집인원: 합계 101명", 2027, null);
        givenFacts(q, List.of(e), Set.of(2027), false);
        when(research.research(eq(q), any())).thenReturn(packWithArticle(q));
        when(research.keywordsOf(q)).thenReturn(List.of("응시료"));

        // when
        var r = service.retrieve(q, null);

        // then
        assertThat(r.noEvidence()).isTrue();
        assertThat(r.message()).startsWith(AdmissionsChatService.MSG_NO_F2R_DATA).contains("내신 5등급제, 무엇이 달라지나");
        assertThat(r.sources()).extracting(AdmissionsChatService.AnswerSource::id).containsExactly("article:3");
    }

    private ResearchPack packAnsweredByArticle(String q) {
        return ResearchPack.builder().question(q).confirmedHits(List.of()).plannedHits(List.of())
                .officialDocHits(List.of()).youtubeHits(List.of()).conflictHits(List.of())
                .guideHits(List.of()).articleHits(List.of(article())).articleAnswer(true).gapNotes(List.of()).build();
    }

    @Test
    @DisplayName("given 공식 근거는 없고 질문에 맞는 해설 글이 있을 때 when 코디가 찾으면 then 「자료 없음」 대신 글 내용을 근거로 준다")
    void matching_article_becomes_the_evidence() {
        // given
        String q = "내신 5등급제 뭐가 바뀌나요";
        givenFacts(q, List.of(), Set.of(2027), false);
        when(research.research(eq(q), any(), eq(List.of("내신", "5등급제")))).thenReturn(packAnsweredByArticle(q));

        // when
        var r = service.retrieve(q, null, List.of("내신", "5등급제"));

        // then
        assertThat(r.message()).isNull();
        assertThat(r.noEvidence()).isFalse();
        assertThat(r.evidence()).contains(AdmissionsChatService.ARTICLE_ONLY_RULE).contains("상위 10%");
        assertThat(r.sources()).extracting(AdmissionsChatService.AnswerSource::id).containsExactly("article:3");
    }

    @Test
    @DisplayName("given 공식 근거가 질문과 어긋나고 맞는 해설 글이 있을 때 when 코디가 찾으면 then 어긋난 자료는 빼고 글로 답하게 한다")
    void article_replaces_off_topic_evidence() {
        // given
        String q = "응시료 돌려받을 수 있나요";
        Evidence e = fact("dept:7", "인하대학교 2027학년도 컴퓨터공학과 모집인원", "전형별 모집인원: 합계 101명", 2027, null);
        givenFacts(q, List.of(e), Set.of(2027), false);
        when(research.research(eq(q), any())).thenReturn(packAnsweredByArticle(q));
        when(research.keywordsOf(q)).thenReturn(List.of("응시료"));

        // when
        var r = service.retrieve(q, null);

        // then
        assertThat(r.message()).isNull();
        assertThat(r.evidence()).contains("상위 10%").doesNotContain("101명");
    }

    @Test
    @DisplayName("given 홈페이지 상담에서 맞는 해설 글만 있을 때 when 물으면 then 글을 근거로 답을 쓰고 글 주소를 출처로 단다")
    void homepage_answers_from_article() {
        // given
        String q = "내신 5등급제 뭐가 바뀌나요";
        givenFacts(q, List.of(), Set.of(2027), false);
        when(research.research(eq(q), any())).thenReturn(packAnsweredByArticle(q));
        when(llm.complete(anyString(), anyString(), anyInt()))
                .thenReturn(NewStartLlmCompletion.success("F2R 해설에 따르면 1등급은 상위 10%입니다.", "t", "m"));

        // when
        var answer = service.ask(q, null, null);

        // then
        assertThat(answer.answer()).contains("상위 10%");
        assertThat(answer.sources()).extracting(AdmissionsChatService.AnswerSource::id).containsExactly("article:3");
    }
}
