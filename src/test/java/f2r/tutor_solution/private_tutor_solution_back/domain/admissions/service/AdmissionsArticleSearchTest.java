package f2r.tutor_solution.private_tutor_solution_back.domain.admissions.service;

import static org.assertj.core.api.Assertions.assertThat;

import f2r.tutor_solution.private_tutor_solution_back.domain.admissions.entity.AdmissionsArticle;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 「바뀌는 입시」 글 찾기: 학생이 실제로 쓰는 말투로 물어도 맞는 글이 먼저 나와야 한다. 제목·요약은 공개된 글 그대로다. */
class AdmissionsArticleSearchTest {

    private static AdmissionsArticle article(long id, String title, String summary, String body) {
        return AdmissionsArticle.builder().articleId(id).episode("" + id).title(title).summary(summary).bodyHtml("<p>" + body + "</p>").build();
    }

    private static final List<AdmissionsArticle> ARTICLES = List.of(
            article(1, "내신 5등급제, 쉬워지는 게 아닙니다", "9등급이 5등급으로 줄고 1등급은 상위 10%가 됩니다.", "대입에서 내신을 보는 방법이 달라집니다."),
            article(20, "고등학교를 고를 때 볼 것", "학생 수와 개설 과목을 먼저 봅니다.", "내신 등급은 학생 수의 영향을 받습니다."),
            article(41, "논술전형, 수도권에 모이고 조건이 달라집니다", "논술은 수도권 대학이 주로 뽑습니다.", "수능 최저가 붙는 곳이 있습니다."),
            article(58, "예체능 계열 입시, 실기 전형은 전체의 7.6%이고 실기 없이 가는 길도 있습니다", "실기 없이 뽑는 전형도 있습니다.", "미술과 음악과 체육을 나눠 봅니다."),
            article(65, "추가합격과 수시 이월, 정시 모집인원은 수시가 끝나야 정해집니다", "추가합격은 정해진 기간에 발표합니다.", "등록하지 않은 자리는 정시로 넘어갑니다."),
            article(66, "대학어디가로 입시 결과 읽기, 숫자보다 기준을 먼저 봅니다", "대학어디가에서 지난 결과를 볼 수 있습니다.", "대학마다 기준이 다릅니다."),
            article(77, "교실 휴대폰 사용 제한, 수업 중 금지는 법이 정했고 하루 생활은 학교 규칙이 정합니다", "수업 중에는 쓸 수 없습니다.", "학교 규칙을 확인합니다."),
            article(92, "내신 시험 관리, 시험지 보안에서 시험장 감독까지 수능에 가까워집니다", "시험지 보안이 강해집니다.", "학교가 감독을 늘립니다. 무엇이 바뀌나 살펴봅니다."),
            article(121, "학원 교습비, 게시한 금액보다 더 받을 수 없고 그만두면 남은 만큼 돌려받습니다", "남은 수업만큼 돌려받습니다.", "학원법이 정한 기준입니다."));

    @ParameterizedTest(name = "{0} → {1}번 글")
    @CsvSource({"내신 5등급제 되면 뭐가 바뀌나요?, 1", "논술로 대학 가려면 어떻게 해요, 41", "미대 가려면 실기 꼭 봐야 하나요, 58", "추합은 언제까지 기다려야 해요, 65",
            "휴대폰 학교에서 못 쓰게 하는 거 언제부터야, 77", "학원비 환불 어떻게 되나요, 121"})
    @DisplayName("given 학생 말투 질문 when 글을 찾으면 then 맞는 글이 맨 앞에 오고 그 글로 답해도 된다")
    void spokenQuestionFindsTheArticle(String question, long expected) {
        // given: 공개된 글과 학생 말투 질문

        // when
        var hits = AdmissionsArticleSearch.find(ARTICLES, question, List.of()).hits();

        // then
        assertThat(hits.getFirst().article().getArticleId()).isEqualTo(expected);
        assertThat(hits.getFirst().confident()).isTrue();
        assertThat(hits).hasSizeLessThanOrEqualTo(AdmissionsArticleSearch.LIMIT);
    }

    @Test
    @DisplayName("given 글에 없는 말로 묻는 질문 when 모델이 공식 용어를 함께 넘기면 then 그 말로 맞는 글을 찾는다")
    void officialTermsFromTheModelFindTheArticle() {
        // given
        String question = "작년 커트라인 어디서 봐요";

        // when
        var without = AdmissionsArticleSearch.find(ARTICLES, question, List.of()).hits();
        var with = AdmissionsArticleSearch.find(ARTICLES, question, List.of("입시 결과", "대학어디가")).hits();

        // then
        assertThat(without).noneMatch(h -> h.article().getArticleId() == 66 && h.confident());
        assertThat(with.getFirst().article().getArticleId()).isEqualTo(66);
        assertThat(with.getFirst().confident()).isTrue();
    }

    @ParameterizedTest
    @CsvSource({"내일 날씨 어때", "이차방정식 근의 공식 알려줘"})
    @DisplayName("given 입시와 상관없는 질문 when 글을 찾으면 then 그 글로 답해도 된다고 하지 않는다")
    void unrelatedQuestionIsNotConfident(String question) {
        // given: 상관없는 질문

        // when
        var hits = AdmissionsArticleSearch.find(ARTICLES, question, List.of()).hits();

        // then
        assertThat(hits).noneMatch(AdmissionsArticleSearch.Hit::confident);
    }

    @Test
    @DisplayName("given 이번 말에 주제가 없는 이어 묻기 when 글을 찾으면 then 앞 대화의 주제로 찾는다")
    void followUpUsesTheEarlierTalk() {
        // given
        String question = "그거 언제부터야?" + AdmissionsArticleSearch.CONTEXT_MARK + " 교실 휴대폰 사용 제한";

        // when
        var hits = AdmissionsArticleSearch.find(ARTICLES, question, List.of()).hits();

        // then
        assertThat(hits.getFirst().article().getArticleId()).isEqualTo(77);
    }

    @ParameterizedTest
    @CsvSource({"서울대학교 2027학년도 경영학과 모집 정보를 알려줘, 0", "서울대 2028 수시 변화, 29", "서울대 논술 있어?, 41"})
    @DisplayName("given 대학을 말한 질문 when 글을 찾으면 then 그 대학이나 질문 주제를 다룬 글이 먼저이고 상관없는 글은 붙지 않는다")
    void namedUniversityGetsOnlyRelatedArticles(String question, long expected) {
        // given
        var articles = new java.util.ArrayList<>(ARTICLES);
        articles.add(article(29, "서울대 2028 전형, 수시 문은 넓히고 정시는 학생부를 더 봅니다", "서울대는 추천 인원을 늘립니다.", "서울대 경영학과 모집 이야기"));

        // when
        var hits = AdmissionsArticleSearch.find(articles, question, List.of()).hits();

        // then
        if (expected == 0) assertThat(hits).isEmpty();
        else assertThat(hits.getFirst().article().getArticleId()).isEqualTo(expected);
    }
}
