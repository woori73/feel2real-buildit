package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

class StudyTopicsTest {
  private final StudyTopics topics = new StudyTopics();

  @Test
  void givenPlainWords_whenSearching_thenBestTopicComesFirstWithFullContent() {
    // given
    var asked = Map.of("분산과 표준편차", "math", "사씨남정기 인물", "korean", "교정적 정의와 형벌", "social", "중화 반응", "science");

    asked.forEach((query, subject) -> {
      // when
      var first = full(topics.find(query, null, List.of())).getFirst();

      // then
      assertThat(first.path("subject").asString()).as(query).isEqualTo(subject);
      assertThat(first.path("points").size()).isPositive();
      assertThat(first.path("ox").size()).isPositive();
    });
  }

  @Test
  void givenWordWithParticle_whenSearching_thenParticleIsIgnored() {
    // given
    String query = "사씨남정기에서";

    // when
    var found = full(topics.find(query, null, List.of()));

    // then
    assertThat(found.getFirst().path("title").asString()).isEqualTo("사씨남정기");
  }

  @Test
  void givenSubject_whenSearching_thenOnlyThatSubjectComesBack() {
    // given
    String query = "정의";

    // when
    var found = full(topics.find(query, "수학", List.of()));

    // then
    assertThat(found).allMatch(t -> "math".equals(t.path("subject").asString()));
    assertThat(found).hasSizeLessThanOrEqualTo(StudyTopics.FULL);
  }

  @Test
  void givenNoQuery_whenListing_thenUnitsAreShownAndSubjectAddsTitles() {
    // given
    var nothing = List.<String>of();

    // when
    var all = topics.find(null, null, nothing);
    var social = topics.find(" ", "통합사회", nothing);

    // then
    assertThat((int) all.get("count")).isGreaterThan((int) social.get("count"));
    assertThat(all.toString()).doesNotContain("topics=");
    assertThat(social.toString()).contains("social-", "통합사회2 ");
  }

  @Test
  void givenIds_whenReading_thenThoseTopicsAndMissingIdsAreReported() {
    // given
    var ids = List.of("math-21", "없는-1");

    // when
    var out = topics.find(null, null, ids);

    // then
    assertThat(full(out)).extracting(t -> t.path("id").asString()).containsExactly("math-21");
    assertThat(out.get("notFound")).isEqualTo(List.of("없는-1"));
  }

  @Test
  void givenScienceElective_whenSearching_thenOnlyThatSubjectIsReturned() {
    // given
    var asked = Map.of("물리학", "돌림힘", "화학", "평형 상수", "생명과학", "핵형 분석", "지구과학", "엘니뇨");

    asked.forEach((subject, query) -> {
      // when
      var found = full(topics.find(query, subject, List.of()));

      // then
      assertThat(found).as(subject).isNotEmpty().allMatch(t -> subject.equals(t.path("book").asString()));
      assertThat(found.getFirst().path("exam").asString()).isNotBlank();
    });
  }

  @Test
  void givenUnknownWord_whenSearching_thenSaysNothingWasFound() {
    // given
    String query = "쿼카뷁";

    // when
    var out = topics.find(query, null, List.of());

    // then
    assertThat(full(out)).isEmpty();
    assertThat(out.get("note").toString()).contains("맞는 주제가 없습니다");
  }

  @Test
  void givenWrongSubjectOrTooManyIds_whenFinding_thenExplains() {
    // given
    var many = IntStream.rangeClosed(0, StudyTopics.MAX_IDS).mapToObj(i -> "math-" + i).toList();

    // when & then
    assertThatThrownBy(() -> topics.find(null, "체육", List.of())).hasMessageContaining("국어");
    assertThatThrownBy(() -> topics.find(null, null, many)).hasMessageContaining("20개");
  }

  @SuppressWarnings("unchecked")
  private static List<JsonNode> full(Map<String, Object> out) {
    return (List<JsonNode>) out.get("topics");
  }
}
