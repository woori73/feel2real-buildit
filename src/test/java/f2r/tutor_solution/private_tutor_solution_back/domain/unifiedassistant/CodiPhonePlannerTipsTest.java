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

  @Test
  void givenAssistantApps_whenTips_thenTaskSendRunStepsAdded() {
    // given
    String gemini = "{\"package\":\"com.google.android.apps.bard\"}";
    // when
    String onGemini = CodiPhonePlanner.tips("지시문 전달", gemini);
    String pickle = CodiPhonePlanner.tips("피클에게 맡기기", "{}");
    String bud = CodiPhonePlanner.tips("버드에게 맡기기", "{}");
    // then
    assertThat(onGemini).contains("「태스크」를 먼저 누른 뒤").contains("「에이전트」(에이전트 시작하기)는 쓰지 않는다");
    assertThat(pickle).contains("보내기(전송) 단추까지");
    assertThat(onGemini).contains("「허용」을 물으면 「허용」을");
    assertThat(bud).contains("「실행」이나").contains("바로 끝내지 말고");
    assertThat(CodiPhonePlanner.tips("카톡 보내기", "{}")).isEmpty();
  }

  @Test
  void givenCafeGoal_whenTips_thenBudDraftToCommentStepsAdded() {
    // given
    String goal = "버드 초안을 카페 댓글로 올리기";

    // when
    String tips = CodiPhonePlanner.tips(goal, "{}");

    // then
    assertThat(tips).contains("버드 앱 대화에서 가장 최근 카페 답변 초안").contains("「댓글」 입력칸")
        .contains("「등록」까지 누른다").contains("다른 글에 쓰지 말고 멈춰서");
  }

  @Test
  void givenPortalPrompt_whenSortingAppsByTopic_thenTopicScreenLongPressRouteIsGivenNotDragging() {
    // given / when: 휴대폰 손 지시문
    String prompt = CodiPhonePlanner.PORTAL_SYSTEM;

    // then: 주제별 나누기는 「주제별 앱」 화면에서 길게 눌러 주제를 고른다(원장 2026-12-18)
    assertThat(prompt).contains("코디 「주제별 앱」 화면").contains("옮기기」 창").contains("끌어 옮기지 않습니다").contains("「처음 분류로」는").contains("다른 주제로 빼지 않습니다").contains("「직접 옮김」이 적힌 앱");
  }
}
