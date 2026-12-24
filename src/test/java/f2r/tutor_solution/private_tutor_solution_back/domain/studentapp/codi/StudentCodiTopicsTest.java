package f2r.tutor_solution.private_tutor_solution_back.domain.studentapp.codi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.coordinator.StudyTopics;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 재원생 코디의 과목 개념 답변. 실제 개념 자료로 찾는다. */
class StudentCodiTopicsTest {
  private static final StudyTopics DATA = new StudyTopics();
  private final StudentCodiTopics topics = new StudentCodiTopics(DATA, " 수학 ", "50");

  @Test
  void givenOpenSubjectsAndTester_whenAsked_thenOnlyApprovedSubjectsAreOpenToOthers() {
    // when / then
    assertThat(topics.subjects(50L)).containsExactly("국어", "수학", "통합사회", "통합과학");
    assertThat(topics.subjects(51L)).containsExactly("수학");
    assertThat(new StudentCodiTopics(DATA, "", "50").subjects(51L)).isEmpty();
    assertThat(topics.find(51L, "무지의 베일", "통합사회").cards()).isEmpty();
    assertThatThrownBy(() -> new StudentCodiTopics(DATA, "", "").find(51L, "판별식", "")).hasMessageContaining("없는 도구");
  }

  @ParameterizedTest
  @CsvSource({"수학,이차방정식 판별식,이차방정식과 이차함수", "수학,나머지정리,항등식과 나머지정리", "수학,원의 방정식,원의 방정식",
      "수학,조건부확률,조건부확률과 독립", "수학,등차수열,등차수열",
      "통합사회,롤스의 정의론,자유주의와 공동체주의", "통합사회,무지의 베일,자유주의와 공동체주의", "통합사회,비교우위,비교 우위 계산하기",
      "통합사회,문화 상대주의,문화 상대주의와 다문화 사회", "통합사회,시민 불복종,시민 불복종을 보는 사상가",
      "통합과학,산화 환원,산화와 환원", "통합과학,판의 이동,판의 이동과 지각 변동", "통합과학,자연선택,진화와 생물다양성",
      "통합과학,기본량,과학의 기본량", "통합과학,세포막,세포막을 지나는 확산과 삼투",
      "국어,음운 변동,음운 변동", "국어,관동별곡,관동별곡", "국어,반어,시의 표현법", "국어,품사,품사", "국어,훈민정음,훈민정음을 만든 원리"})
  void givenSubjectQuestion_whenSearched_thenTheTopicIsFound(String subject, String query, String title) {
    // when
    var found = topics.find(50L, query, subject);
    // then
    assertThat(found.cards()).hasSizeLessThanOrEqualTo(StudentCodiTopics.MAX).extracting(c -> c.get("summary")).contains(title);
  }

  @ParameterizedTest
  @ValueSource(strings = {"블록체인 채굴", "재무제표 분석", "to부정사 용법", "축구 오프사이드", "현재완료 시제"})
  void givenMissingTopic_whenSearched_thenSaysItIsNotThere(String query) {
    // when
    var found = topics.find(50L, query, "");
    // then
    assertThat(found.cards()).isEmpty();
    assertThat(found.result().toString()).contains("없는 내용");
  }

  @Test
  void givenFoundTopic_whenGivenToModel_thenOxAnswersAreOnlyOnTheCard() {
    // when
    var found = topics.find(50L, "기본량", "통합과학");
    // then
    assertThat(found.result().toString()).doesNotContain("ox=", "right=", "f2r_study_pack_save").contains("table=[[");
    var given = (Map<?, ?>) ((List<?>) found.result().get("topics")).getFirst();
    assertThat(given.get("points").toString()).contains("유도량").doesNotContain("[[유도량]]"); // 화면용 핵심어 표시는 모델에 주지 않는다
    assertThat(((Map<?, ?>) found.cards().getFirst().get("topic")).get("ox").toString()).contains("right=");
    assertThat(StudentCodiTopics.spec(List.of("수학")).description()).contains("수학 개념 정리").doesNotContain("국어");
  }
}
