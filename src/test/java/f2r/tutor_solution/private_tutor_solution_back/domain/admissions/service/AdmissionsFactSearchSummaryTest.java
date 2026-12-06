package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service.AdmissionsResearchService.Evidence;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("대학을 정하지 않은 전체 일정 질문 — 예로 들 대학 수 줄이기")
class AdmissionsFactSearchSummaryTest {

    private static Evidence sched(String univ, int n) {
        return Evidence.builder().stepNo(0).refId("sched:" + univ + n).title(univ + " 2027학년도 원서접수 " + n)
                .excerpt("일정 원문: 2026.9.8.~9.11.").academicYear(2027).yearConfirmed(true).build();
    }

    @Test
    @DisplayName("given 일정이 있는 대학 11곳(대학마다 2행) when 요약용으로 고르면 then 앞의 4곳 8행만 남고 일정이 있는 대학 목록은 11곳 그대로다")
    void summary_keeps_first_four_universities() {
        // given
        Map<String, List<Evidence>> byUniversity = new LinkedHashMap<>();
        for (int i = 1; i <= 11; i++) {
            String u = "가" + i + "대학교";
            byUniversity.put(u, new ArrayList<>(List.of(sched(u, 1), sched(u, 2))));
        }

        // when
        List<Evidence> shown = AdmissionsFactSearchService.firstUniversities(byUniversity, AdmissionsFactSearchService.MAX_SUMMARY_UNIVERSITIES);

        // then
        assertThat(AdmissionsFactSearchService.MAX_SUMMARY_UNIVERSITIES).isEqualTo(4);
        assertThat(shown).hasSize(8);
        assertThat(shown).extracting(Evidence::getTitle).allMatch(t -> t.startsWith("가1대학교") || t.startsWith("가2대학교")
                || t.startsWith("가3대학교") || t.startsWith("가4대학교"));
    }

    @Test
    @DisplayName("given 일정이 있는 대학이 2곳뿐 when 요약용으로 고르면 then 모두 남는다")
    void summary_keeps_all_when_few() {
        // given
        Map<String, List<Evidence>> byUniversity = new LinkedHashMap<>();
        byUniversity.put("가대학교", List.of(sched("가대학교", 1)));
        byUniversity.put("나대학교", List.of(sched("나대학교", 1)));

        // when
        List<Evidence> shown = AdmissionsFactSearchService.firstUniversities(byUniversity, 4);

        // then
        assertThat(shown).hasSize(2);
    }

    @Test
    @DisplayName("given 한양대 에리카 질문 when 캠퍼스로 거르면 then ERICA 요약만 남고 서울 한양대 요약은 빠진다")
    void erica_question_keeps_only_erica_rows() {
        // given
        String question = "한양대 에리카 2028 한국사 반영 어떻게 해?";

        // when / then
        assertThat(AdmissionsFactSearchService.campusOf(question)).isEqualTo("ERICA");
        assertThat(AdmissionsFactSearchService.campusOf("한양대학교 erica 정시")).isEqualTo("ERICA");
        assertThat(AdmissionsFactSearchService.campusAllowed(question, null, "한양대학교(ERICA) 2028학년도 정시 영역별 반영비율·학생부 반영")).isTrue();
        assertThat(AdmissionsFactSearchService.campusAllowed(question, null, "한양대학교 2028학년도 정시 영역별 반영비율·학생부 반영")).isFalse();
    }

    @Test
    @DisplayName("given 캠퍼스를 말하지 않은 한양대 질문 when 캠퍼스로 거르면 then 서울·ERICA 요약을 모두 남긴다")
    void hanyang_question_without_campus_keeps_both() {
        // given
        String question = "한양대 2028 정시 반영비율";

        // when / then
        assertThat(AdmissionsFactSearchService.campusOf(question)).isNull();
        assertThat(AdmissionsFactSearchService.campusAllowed(question, null, "한양대학교(ERICA) 2028학년도 정시 영역별 반영비율·학생부 반영")).isTrue();
        assertThat(AdmissionsFactSearchService.campusAllowed(question, null, "한양대학교 2028학년도 정시 영역별 반영비율·학생부 반영")).isTrue();
    }

    @Test
    @DisplayName("given 한양대 서울캠퍼스 질문 when 캠퍼스로 거르면 then ERICA 요약은 빠진다")
    void seoul_question_drops_erica_rows() {
        // given
        String question = "한양대 서울캠퍼스 2028 정시";

        // when / then
        assertThat(AdmissionsFactSearchService.campusAllowed(question, null, "한양대학교(ERICA) 2028학년도 정시 영역별 반영비율·학생부 반영")).isFalse();
        assertThat(AdmissionsFactSearchService.campusAllowed(question, null, "한양대학교 2028학년도 정시 영역별 반영비율·학생부 반영")).isTrue();
    }

    @Test
    @DisplayName("given 분교 이름이 붙은 질문·제목 when 캠퍼스를 판별하면 then 세종·미래·글로컬·WISE로 읽고 세종대는 분교로 보지 않는다")
    void branch_campus_names_are_detected() {
        // given / when / then
        assertThat(AdmissionsFactSearchService.campusOf("고려대 세종 2028 수능최저")).isEqualTo("세종");
        assertThat(AdmissionsFactSearchService.campusOf("고려대학교(세종) 2028학년도 전형과 모집인원")).isEqualTo("세종");
        assertThat(AdmissionsFactSearchService.campusOf("홍익대 세종캠퍼스 정시")).isEqualTo("세종");
        assertThat(AdmissionsFactSearchService.campusOf("연세대 원주 의예과")).isEqualTo("미래");
        assertThat(AdmissionsFactSearchService.campusOf("연세대학교(미래) 2028학년도 정시")).isEqualTo("미래");
        assertThat(AdmissionsFactSearchService.campusOf("건국대 글로컬 수능최저")).isEqualTo("글로컬");
        assertThat(AdmissionsFactSearchService.campusOf("동국대 와이즈 한의예과")).isEqualTo("WISE");
        assertThat(AdmissionsFactSearchService.campusOf("동국대학교(WISE) 2028학년도 변경")).isEqualTo("WISE");
        assertThat(AdmissionsFactSearchService.campusOf("세종대 2028 수능최저")).isNull();
        assertThat(AdmissionsFactSearchService.campusOf("고려대 2028 수능최저")).isNull();
    }

    @Test
    @DisplayName("given 캠퍼스를 말하지 않은 본교 질문 when 대학별 요약을 거르면 then 분교 요약은 빼고 본교 요약은 남긴다")
    void main_campus_question_hides_branch_summaries() {
        // given
        String question = "고려대 2028 수능최저 알려줘";

        // when / then
        assertThat(AdmissionsFactSearchService.branchNotAsked(question, "고려대학교(세종) 2028학년도 수시 수능최저학력기준")).isTrue();
        assertThat(AdmissionsFactSearchService.branchNotAsked(question, "고려대학교 2028학년도 수시 수능최저학력기준")).isFalse();
        assertThat(AdmissionsFactSearchService.branchNotAsked("한양대 2028 정시", "한양대학교(ERICA) 2028학년도 정시 영역별 반영비율·학생부 반영")).isTrue();
        assertThat(AdmissionsFactSearchService.branchNotAsked("세종대 2028 정시", "세종대학교 2028학년도 정시 영역별 반영비율·학생부 반영")).isFalse();
    }

    @Test
    @DisplayName("given 분교를 말한 질문 when 대학별 요약을 거르면 then 그 분교 요약만 남는다")
    void branch_question_keeps_only_that_branch() {
        // given
        String question = "고려대 세종 2028 정시 반영비율";

        // when / then
        assertThat(AdmissionsFactSearchService.branchNotAsked(question, "고려대학교(세종) 2028학년도 정시 영역별 반영비율·학생부 반영")).isFalse();
        assertThat(AdmissionsFactSearchService.campusAllowed(question, null, "고려대학교(세종) 2028학년도 정시 영역별 반영비율·학생부 반영")).isTrue();
        assertThat(AdmissionsFactSearchService.campusAllowed(question, null, "고려대학교 2028학년도 정시 영역별 반영비율·학생부 반영")).isFalse();
        assertThat(AdmissionsFactSearchService.campusAllowed(question, null, "홍익대학교(세종) 2028학년도 정시 영역별 반영비율·학생부 반영")).isTrue();
    }

    @Test
    @DisplayName("given 대학별 2028 요약 제목 when 대학명을 뽑으면 then 정식명(분교 표기 포함)을 돌려주고 형식이 다르면 null")
    void summary_title_gives_university_name() {
        // given / when / then
        assertThat(AdmissionsFactSearchService.summaryUniversityName("경인교육대학교 2028학년도 전형과 모집인원")).isEqualTo("경인교육대학교");
        assertThat(AdmissionsFactSearchService.summaryUniversityName("고려대학교(세종) 2028학년도 수시 수능최저학력기준")).isEqualTo("고려대학교(세종)");
        assertThat(AdmissionsFactSearchService.summaryUniversityName("2028 대입 일정 — 수시 원서 2027.9.20~23")).isNull();
        assertThat(AdmissionsFactSearchService.summaryUniversityName(null)).isNull();
    }

    @Test
    @DisplayName("given 천안·글로벌·다빈치·국제 캠퍼스를 말한 질문 when 캠퍼스를 판별하고 요약을 거르면 then 그 캠퍼스 요약만 남고, 학과명·다른 대학은 캠퍼스로 보지 않는다")
    void new_branch_campuses_are_detected_and_filtered() {
        // given / when / then: 질문과 요약 제목 모두 같은 캠퍼스로 읽는다
        assertThat(AdmissionsFactSearchService.campusOf("단국대 천안 2028 정시")).isEqualTo("천안");
        assertThat(AdmissionsFactSearchService.campusOf("단국대학교(천안) 2028학년도 전형과 모집인원")).isEqualTo("천안");
        assertThat(AdmissionsFactSearchService.campusOf("상명대 천안캠퍼스 수시")).isEqualTo("천안");
        assertThat(AdmissionsFactSearchService.campusOf("한국외대 글로벌 2028 수능최저")).isEqualTo("글로벌");
        assertThat(AdmissionsFactSearchService.campusOf("한국외국어대학교(글로벌) 2028학년도 수시 수능최저학력기준")).isEqualTo("글로벌");
        assertThat(AdmissionsFactSearchService.campusOf("중앙대 안성 정시")).isEqualTo("다빈치");
        assertThat(AdmissionsFactSearchService.campusOf("중앙대학교(다빈치) 2028학년도 전형과 모집인원")).isEqualTo("다빈치");
        assertThat(AdmissionsFactSearchService.campusOf("경희대 국제캠퍼스 정시")).isEqualTo("국제");
        assertThat(AdmissionsFactSearchService.campusOf("경희대학교(국제) 2028학년도 정시 영역별 반영비율·학생부 반영")).isEqualTo("국제");
        // 학과명이나 같은 말을 쓰는 다른 대학은 분교로 보지 않는다
        assertThat(AdmissionsFactSearchService.campusOf("경희대 국제학과 2028 수시")).isNull();
        assertThat(AdmissionsFactSearchService.campusOf("한국외대 글로벌비즈니스 수시")).isNull();
        assertThat(AdmissionsFactSearchService.campusOf("가천대 글로벌캠퍼스 수시")).isNull();
        assertThat(AdmissionsFactSearchService.campusOf("호서대 천안캠퍼스 정시")).isNull();

        // 캠퍼스를 말하지 않으면 본교 요약만, 말하면 그 캠퍼스 요약만
        assertThat(AdmissionsFactSearchService.branchNotAsked("단국대 2028 정시", "단국대학교(천안) 2028학년도 정시 영역별 반영비율·학생부 반영")).isTrue();
        assertThat(AdmissionsFactSearchService.branchNotAsked("단국대 2028 정시", "단국대학교 2028학년도 정시 영역별 반영비율·학생부 반영")).isFalse();
        assertThat(AdmissionsFactSearchService.campusAllowed("단국대 천안 2028 정시", null, "단국대학교(천안) 2028학년도 정시 영역별 반영비율·학생부 반영")).isTrue();
        assertThat(AdmissionsFactSearchService.campusAllowed("단국대 천안 2028 정시", null, "단국대학교 2028학년도 정시 영역별 반영비율·학생부 반영")).isFalse();
        assertThat(AdmissionsFactSearchService.branchNotAsked("경희대 2028 정시", "경희대학교(국제) 2028학년도 정시 영역별 반영비율·학생부 반영")).isTrue();
    }
}
