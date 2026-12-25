package f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.dto.NewstartKnowledgeItemResponse;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.entity.NewstartKnowledgeItem;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartEmpiricalCaseRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartKnowledgeItemRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.newstartknowledge.repository.NewstartKnowledgeRelationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Production RAG = ACTIVE ONLY 계약 회귀 테스트.
 *
 * <p>승인 workflow 도입 후에도 retrieval 경로가 REVIEW/DRAFT를 노출하지 않음을 보장한다.
 * Repository {@code findAllActive()} / {@code findEffective()} 자체가 ACTIVE로 한정되어 있어,
 * 서비스 계층은 그 결과를 그대로 전달하기만 하면 된다.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Knowledge retrieval ACTIVE-ONLY 계약")
class NewstartKnowledgeRetrievalActiveOnlyTest {

    @Mock
    private NewstartKnowledgeItemRepository knowledgeRepository;
    @Mock
    private NewstartEmpiricalCaseRepository empiricalCaseRepository;
    @Mock
    private NewstartKnowledgeRelationRepository relationRepository;

    private NewstartKnowledgeRetrievalService service;

    @BeforeEach
    void setUp() {
        service = new NewstartKnowledgeRetrievalService(
                knowledgeRepository, empiricalCaseRepository, relationRepository);
    }

    private NewstartKnowledgeItem activeItem(Long id, NewstartKnowledgeItem.SourceType sourceType) {
        return NewstartKnowledgeItem.builder()
                .knowledgeId(id)
                .sourceType(sourceType)
                .category("감면율")
                .title("승인된 지식 " + id)
                .summary("요약")
                .content("본문")
                .authority("새출발기금")
                .tags("감면율")
                .sourceUrl("https://www.newstartfund.or.kr/guide")
                .status(NewstartKnowledgeItem.KnowledgeStatus.ACTIVE)
                .confidence("HIGH")
                .build();
    }

    @Test
    @DisplayName("소스 타입별 ACTIVE 조회는 승인된 항목을 그대로 반환한다")
    void findActiveBySourceTypeReturnsApproved() {
        when(knowledgeRepository.findAllActive()).thenReturn(List.of(
                activeItem(1L, NewstartKnowledgeItem.SourceType.OFFICIAL_CURRENT),
                activeItem(2L, NewstartKnowledgeItem.SourceType.CASE),
                activeItem(3L, NewstartKnowledgeItem.SourceType.EBOOK)));

        List<NewstartKnowledgeItemResponse> cases = service.findActiveBySourceType("CASE", 10);
        List<NewstartKnowledgeItemResponse> ebooks = service.findActiveBySourceType("EBOOK", 10);
        List<NewstartKnowledgeItemResponse> officials =
                service.findActiveBySourceType("OFFICIAL_CURRENT", 10);

        assertThat(cases).extracting(NewstartKnowledgeItemResponse::getKnowledgeId).containsExactly(2L);
        assertThat(ebooks).extracting(NewstartKnowledgeItemResponse::getKnowledgeId).containsExactly(3L);
        assertThat(officials).extracting(NewstartKnowledgeItemResponse::getKnowledgeId).containsExactly(1L);
    }

    @Test
    @DisplayName("질문 검색 경로는 repository 결과를 DTO로 매핑해 반환한다")
    @SuppressWarnings("unchecked")
    void retrieveForQuestionMapsResults() {
        NewstartKnowledgeItem item = activeItem(7L, NewstartKnowledgeItem.SourceType.OFFICIAL_CURRENT);
        when(knowledgeRepository.findAll(any(Specification.class), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(item)));

        List<NewstartKnowledgeItemResponse> result = service.retrieveForQuestion("감면율 질문", 10);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getKnowledgeId()).isEqualTo(7L);
        assertThat(result.get(0).getStatus()).isEqualTo("ACTIVE");
    }

    private NewstartKnowledgeItem item(Long id, String title, String tags, String content) {
        return NewstartKnowledgeItem.builder()
                .knowledgeId(id).sourceType(NewstartKnowledgeItem.SourceType.CASE).category("부실차주신청")
                .title(title).summary("요약").content(content).tags(tags)
                .status(NewstartKnowledgeItem.KnowledgeStatus.ACTIVE).confidence("HIGH").build();
    }

    @Test
    @DisplayName("given 최신 색인 묶음과 실제 사례 when 질문 검색 then 색인은 빠지고 키워드가 많이 맞는 사례가 먼저")
    @SuppressWarnings("unchecked")
    void givenIndexBundlesAndCases_whenRetrieving_thenIndexDroppedAndBestMatchFirst() {
        // given: 저장소는 최신순으로 준다(색인 묶음이 가장 최신)
        var index = item(1L, "[수집색인·본문미확보 01/09] 신복위 검색목록", "", "부실우려 부실차주 실효 확정 연체");
        var progress = item(2L, "[수집진행·2026-11-11] 반영 범위", "", "부실차주 확정");
        var weak = item(3L, "[사례] 감면율 문의", "감면율", "부실차주 이야기");
        var strong = item(4L, "[사례] 부실우려 실효 뒤 부실차주 확정까지", "부실우려,부실차주", "실효 뒤 90일 연체로 부실차주 확정");
        when(knowledgeRepository.findAll(any(Specification.class), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(index, progress, weak, strong)));

        // when
        List<NewstartKnowledgeItemResponse> result = service.retrieveForQuestion("부실우려 실효 후 부실차주 확정", 2);

        // then
        assertThat(result).extracting(NewstartKnowledgeItemResponse::getKnowledgeId).containsExactly(4L, 3L);
    }

    @Test
    @DisplayName("given 같은 점수 when 순위 then 받은 순서(최신순) 유지, 짧은 낱말은 점수에 넣지 않음")
    void givenSameScore_whenRanking_thenKeepsRecencyOrder() {
        // given
        var newer = item(5L, "[사례] 감면율", "", "");
        var older = item(6L, "[사례] 감면율", "", "");

        // when / then
        assertThat(NewstartKnowledgeRetrievalService.rank(List.of(newer, older), new String[]{"감면율"}, new int[]{1}, 10))
                .extracting(NewstartKnowledgeItem::getKnowledgeId).containsExactly(5L, 6L);
        assertThat(NewstartKnowledgeRetrievalService.score(newer, new String[]{"감", "감면율"}, new int[]{1, 1})).isEqualTo(4);
        assertThat(NewstartKnowledgeRetrievalService.evidence(item(7L, "[수집진행·x]", "", ""))).isFalse();
    }

    @Test
    @DisplayName("given 말로 물은 질문 when 핵심 낱말 뽑기 then 말끝을 떼고 줄여 쓴 말도 함께 찾는다")
    void givenSpokenQuestion_whenExtracting_thenCoreWordsRemain() {
        assertThat(NewstartKnowledgeRetrievalService.extractKeywords("폐업했는데 신청할 수 있나요")).containsExactly("폐업", "신청");
        assertThat(NewstartKnowledgeRetrievalService.extractKeywords("새출발기금 신청하면 카드를 못 쓰게 되나요")).containsExactly("신청", "카드");
        assertThat(NewstartKnowledgeRetrievalService.extractKeywords("자동차가 있으면 감면율이 줄어드나요")).contains("자동차", "차량", "감면율").doesNotContain("있으면");
        assertThat(NewstartKnowledgeRetrievalService.extractKeywords("부실우려차주")).containsExactly("부실우려차주", "부실우려");
    }

    @Test
    @DisplayName("given 흔한 말과 드문 말 when 무게 매기기 then 드문 말이 무겁다")
    void givenCommonAndRareWord_whenWeighing_thenRareIsHeavier() {
        assertThat(NewstartKnowledgeRetrievalService.weight(1600, 1500)).isEqualTo(1);
        assertThat(NewstartKnowledgeRetrievalService.weight(1600, 100)).isEqualTo(5);
        assertThat(NewstartKnowledgeRetrievalService.weight(0, 0)).isEqualTo(1);
    }

    @Test
    @DisplayName("given 최신 신청 글과 오래된 폐업 글 when 폐업을 물으면 then 폐업 글이 먼저")
    void givenRareWordInOldCase_whenRanking_thenRareCaseFirst() {
        // given
        var newer = item(8L, "[사례] 부실차주 신청 순서", "신청", "신청 방법");
        var older = item(9L, "[사례] 폐업을 생각하고 있는데", "", "폐업 문의");

        // when / then
        assertThat(NewstartKnowledgeRetrievalService.rank(List.of(newer, older), new String[]{"폐업", "신청"}, new int[]{5, 1}, 2))
                .extracting(NewstartKnowledgeItem::getKnowledgeId).containsExactly(9L, 8L);
    }

    @Test
    @DisplayName("given 원장 기준과 카페 질문 글 when 재산 공제를 물으면 then 원장 기준이 먼저, 상관없는 원장 기준은 빠진다")
    @SuppressWarnings("unchecked")
    void givenOwnerRuleAndCafeQuestions_whenRetrieving_thenOwnerRuleFirst() {
        // given
        var cafe = item(10L, "부실차주 재산 공제 문의", "부실차주,재산,공제", "부실차주 재산 공제");
        cafe.setSourceType(NewstartKnowledgeItem.SourceType.CAFE_ARTICLE);
        var owner = item(11L, "[비대면상담 원장기준] 2. 지역별·생계비 공제", "", "2000-3000만원을 공제");
        owner.setCategory(NewstartKnowledgeRetrievalService.OWNER_RULE);
        var other = item(12L, "[비대면상담 원장기준] 1. 감면율 계산", "", "순부채");
        other.setCategory(NewstartKnowledgeRetrievalService.OWNER_RULE);
        when(knowledgeRepository.findAll(any(Specification.class), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(cafe)), new PageImpl<>(List.of(other, owner)));

        // when
        var result = service.retrieveForQuestion("부실차주는 재산이 어디까지 공제되나요?", 5);

        // then
        assertThat(result).extracting(NewstartKnowledgeItemResponse::getKnowledgeId).containsExactly(11L, 10L);
    }

    @Test
    @DisplayName("given 같은 제목의 정리 자료와 카페 글 when 순위 then 정리 자료가 먼저")
    void givenOrganizedAndCafe_whenRanking_thenOrganizedFirst() {
        // given
        var cafe = item(13L, "재산 공제", "", "");
        cafe.setSourceType(NewstartKnowledgeItem.SourceType.CAFE_ARTICLE);
        var organized = item(14L, "재산 공제", "", "");

        // when / then
        assertThat(NewstartKnowledgeRetrievalService.rank(List.of(cafe, organized), new String[]{"재산", "공제"}, new int[]{1, 1}, 2))
                .extracting(NewstartKnowledgeItem::getKnowledgeId).containsExactly(14L, 13L);
    }
}
