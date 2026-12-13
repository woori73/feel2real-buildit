package f2r.tutor_solution.private_tutor_solution_back.domain.academy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class LinkListDraftTest {

  private static final String VALID = """
      {"title":"바로가기","heroButton":"바로가기 보기",
       "columns":[{"heading":"첫 칸","items":[{"label":"항목 1","meta":"10회","url":"https://feel2real.co.kr/learn?tab=csat#prehigh-1"},
                                            {"label":"항목 2","url":"/learn"}]}],
       "notes":["안내 한 줄"]}
      """;

  @Test
  void givenBlank_whenValidate_thenPasses() {
    // given
    String blank = "  ";

    // when / then
    assertThatCode(() -> LinkListDraft.validate(blank)).doesNotThrowAnyException();
    assertThatCode(() -> LinkListDraft.validate(null)).doesNotThrowAnyException();
  }

  @Test
  void givenValidObject_whenValidate_thenPasses() {
    // given
    String json = VALID;

    // when / then
    assertThatCode(() -> LinkListDraft.validate(json)).doesNotThrowAnyException();
  }

  @Test
  void givenBrokenJsonOrArray_whenValidate_thenRejects() {
    // given
    String broken = "{\"columns\":";
    String array = "[]";

    // when / then
    assertThatThrownBy(() -> LinkListDraft.validate(broken)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> LinkListDraft.validate(array)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void givenUnknownKey_whenValidate_thenRejects() {
    // given
    String json = VALID.replace("\"title\"", "\"script\":\"x\",\"title\"");

    // when / then
    assertThatThrownBy(() -> LinkListDraft.validate(json))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("허용되지 않는 필드");
  }

  @Test
  void givenNoColumnsOrTooMany_whenValidate_thenRejects() {
    // given
    String none = "{\"columns\":[]}";
    String col = "{\"items\":[{\"label\":\"a\",\"url\":\"/a\"}]}";
    String five = "{\"columns\":[" + String.join(",", col, col, col, col, col) + "]}";

    // when / then
    assertThatThrownBy(() -> LinkListDraft.validate(none)).hasMessageContaining("1~4");
    assertThatThrownBy(() -> LinkListDraft.validate(five)).hasMessageContaining("1~4");
  }

  @Test
  void givenBlankLabel_whenValidate_thenRejects() {
    // given
    String json = "{\"columns\":[{\"items\":[{\"label\":\" \",\"url\":\"/a\"}]}]}";

    // when / then
    assertThatThrownBy(() -> LinkListDraft.validate(json)).hasMessageContaining("비워둘 수 없습니다");
  }

  @Test
  void givenUnsafeUrl_whenValidate_thenRejects() {
    // given
    String js = "{\"columns\":[{\"items\":[{\"label\":\"a\",\"url\":\"javascript:alert(1)\"}]}]}";
    String http = "{\"columns\":[{\"items\":[{\"label\":\"a\",\"url\":\"http://x.com\"}]}]}";

    // when / then
    assertThatThrownBy(() -> LinkListDraft.validate(js)).hasMessageContaining("https://");
    assertThatThrownBy(() -> LinkListDraft.validate(http)).hasMessageContaining("https://");
  }

  @Test
  void givenTooManyNotes_whenValidate_thenRejects() {
    // given
    String json = "{\"columns\":[{\"items\":[{\"label\":\"a\",\"url\":\"/a\"}]}],\"notes\":[\"1\",\"2\",\"3\",\"4\"]}";

    // when / then
    assertThatThrownBy(() -> LinkListDraft.validate(json)).hasMessageContaining("최대 3줄");
  }

  @Test
  void givenUrls_whenIsAllowedUrl_thenOnlyHttpsAndSameSitePath() {
    // given / when / then
    assertThat(LinkListDraft.isAllowedUrl("https://feel2real.co.kr/learn")).isTrue();
    assertThat(LinkListDraft.isAllowedUrl("/learn?tab=csat#prehigh-2")).isTrue();
    assertThat(LinkListDraft.isAllowedUrl("//evil.com")).isFalse();
    assertThat(LinkListDraft.isAllowedUrl("https://")).isFalse();
    assertThat(LinkListDraft.isAllowedUrl("https://a.com/\"onmouseover")).isFalse();
    assertThat(LinkListDraft.isAllowedUrl(null)).isFalse();
  }
}
