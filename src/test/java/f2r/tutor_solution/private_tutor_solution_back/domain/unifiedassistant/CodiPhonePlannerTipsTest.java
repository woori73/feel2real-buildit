package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CodiPhonePlannerTipsTest {

  @Test
  void givenBlogGoal_whenTips_thenBlogHomeRouteIsGiven() {
    // given
    String goal = "블로그에 새 글을 쓰세요";

    // when
    String tips = CodiPhonePlanner.tips(goal, "{\"packageName\":\"com.sec.android.app.launcher\"}");

    // then
    assertThat(tips).contains("내 블로그 로고").contains("내소식");
  }

  @Test
  void givenBlogScreen_whenTips_thenTipsEvenWithoutWord() {
    // given
    String observation = "{\"packageName\":\"com.nhn.android.blog\"}";

    // when
    String tips = CodiPhonePlanner.tips("제목을 고치세요", observation);

    // then
    assertThat(tips).contains("내 블로그 로고");
  }

  @Test
  void givenOtherApp_whenTips_thenEmpty() {
    // given
    String observation = "{\"packageName\":\"com.kakao.talk\"}";

    // when
    String tips = CodiPhonePlanner.tips("나와의 채팅에 인사 쓰기", observation);

    // then
    assertThat(tips).isEmpty();
  }

  @Test
  void givenBlogScreen_whenTips_thenTitleAndBodyFieldsAreNamed() {
    // given
    String observation = "{\"packageName\":\"com.nhn.android.blog\"}";

    // when
    String tips = CodiPhonePlanner.tips("글을 쓰세요", observation);

    // then
    assertThat(tips).contains("「위치 추가」 아래 칸").contains("확인은 화면 글 순서로 한 번만").contains("바로 끝낸다");
  }
}
