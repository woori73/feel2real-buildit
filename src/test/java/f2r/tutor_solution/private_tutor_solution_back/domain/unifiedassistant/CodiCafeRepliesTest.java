package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CodiCafeRepliesTest {
  @Test
  void givenNotices_whenBudCafe_thenOnlyBudCafeOrCommentNotices() {
    // given / when / then
    assertThat(CodiCafeReplies.budCafe("버드", "카페 댓글 초안", "새 글 2개")).isTrue();
    assertThat(CodiCafeReplies.budCafe("네이버 버드", "답변 도착", "댓글 초안을 만들었어요")).isTrue();
    assertThat(CodiCafeReplies.budCafe("버드", "일정 알림", "내일 회의")).isFalse();
    assertThat(CodiCafeReplies.budCafe("피클", "카페 댓글", "초안")).isFalse();
    assertThat(CodiCafeReplies.budCafe(null, "카페", "댓글")).isFalse();
  }

  @Test
  void givenResults_whenReport_thenPostedOrFailedAndSilentWhenNothing() {
    // given
    String posted = "글: 개인회생 질문 / 댓글: 안녕하세요";

    // when
    String ok = CodiCafeReplies.report(true, posted);
    String none = CodiCafeReplies.report(true, "없음");
    String empty = CodiCafeReplies.report(true, " ");
    String failed = CodiCafeReplies.report(false, "링크를 찾지 못했어요");

    // then
    assertThat(ok).contains("올렸어요").contains("사후 점검").contains(posted);
    assertThat(none).isNull();
    assertThat(empty).isNull();
    assertThat(failed).contains("올리지 못했어요").contains("링크를 찾지 못했어요");
  }

  @Test
  void givenGoal_whenRead_thenLinkCommentRegisterAndReportFormat() {
    // given / when
    String goal = CodiCafeReplies.GOAL;

    // then
    assertThat(goal).contains("링크를 눌러").contains("「등록」을 누르세요").contains("다시 올리지 않습니다")
        .contains("phone_done(result=\"없음\")").contains("로그인·비밀번호 화면이 나오면 멈춥니다");
  }
}
