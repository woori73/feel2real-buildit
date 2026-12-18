package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class CodiApprovalReceiptTest {
  private final JsonMapper json = JsonMapper.builder().build();

  @Test
  void givenApprovalReceiptWhenPresentedThenKeepOnlyPublicMessageStatusAndDistinctLinks() {
    var receipt = json.createObjectNode().put("message","초안을 저장했어요.").put("status","DRAFT")
        .put("url","/result/1").put("dashboardUrl","/dashboard").put("shareUrl","https://example.test/share")
        .put("requestId","private").put("secret","private");
    assertThat(CodiApprovalReceipt.format(receipt)).isEqualTo(
        "초안을 저장했어요.\n상태 · 초안\n[공유 화면 열기](https://example.test/share)\n[대시보드 열기](/dashboard)\n[결과 열기](/result/1)");
    receipt.put("url","https://example.test/share");
    assertThat(CodiApprovalReceipt.format(receipt)).doesNotContain("결과 열기");
  }

  @Test
  void givenConfirmedBilling_whenShowingReceipt_thenOwnerCanOpenShareScreenWithoutRawAccount() {
    // given
    var receipt = json.createObjectNode().put("sendPageUrl", "/easy/billing/send/job");
    receipt.putObject("result").put("privateAccount", "private-fixture");

    // when
    var visible = CodiApprovalReceipt.recorded(receipt);

    // then
    assertThat(visible).isEqualTo("승인한 내용을 기록했습니다.\n[카톡 공유 화면 열기](/easy/billing/send/job)");
  }

  @Test
  void givenTalkPayDemoBill_whenShowingReceipt_thenSentCountAndParentViewLinkOnly() {
    // given
    var receipt = json.createObjectNode();
    receipt.putObject("result").put("talkPayLabel", "카톡 청구 1건 보냄 · 번호 없음 0명 · 실패 0건 · 시험 · 돈이 움직이지 않아요")
        .put("talkPayDemoUrl", "/easy/billing/talkpay-demo/7");

    // when
    var visible = CodiApprovalReceipt.recorded(receipt);

    // then
    assertThat(visible).isEqualTo("승인한 내용을 기록했습니다.\n카톡 청구 1건 보냄 · 번호 없음 0명 · 실패 0건 · 시험 · 돈이 움직이지 않아요"
        + "\n[학부모가 받는 카톡 청구 보기(시험)](/easy/billing/talkpay-demo/7)");
  }

  @Test
  void givenUnsafeLinksAndNestedDataWhenPresentingThenShowOnlyTheReceiptFallback() {
    var receipt = json.createObjectNode().put("shareUrl","javascript:alert(1)")
        .put("url","https://user:private@example.test").put("dashboardUrl","//example.test/path")
        .put("message","{\"requestId\":\"private\"}");
    receipt.putObject("status").put("key","private");
    assertThat(CodiApprovalReceipt.format(receipt)).isEqualTo(CodiApprovalReceipt.DEFAULT);
  }

  @Test
  void givenModelGuidanceMixedIntoMessage_whenOwnerApproves_thenOnlyTheHumanSentenceIsShown() {
    // given: 운영에서 승인 카드에 그대로 보였던 도구 결과 문장
    var receipt = json.createObjectNode().put("message",
        "초안만 저장했습니다. 사용자에게 shareUrl을 주고, 열어서 문구를 확인한 뒤 카카오톡 공유 버튼으로 보내라고 안내하세요.");
    // when
    var visible = CodiApprovalReceipt.format(receipt);
    // then
    assertThat(visible).isEqualTo("초안만 저장했습니다.");
  }

  @Test
  void givenToolNamesInMessage_whenPresenting_thenDropOnlyModelFacingSentences() {
    // given
    var queued = json.createObjectNode().put("message",
        "학원 제작 요청을 대기열에 올렸습니다. 진행과 완료 파일은 f2r_pc_task_list에서 확인할 수 있습니다.");
    var guidance = json.createObjectNode().put("message", "원장에게 초안 요약과 금액을 보여 주세요. 동의하면 f2r_confirm(jobId, planHash)을 호출하세요.");
    // when / then
    assertThat(CodiApprovalReceipt.format(queued)).isEqualTo("학원 제작 요청을 대기열에 올렸습니다.");
    assertThat(CodiApprovalReceipt.format(guidance)).isEqualTo(CodiApprovalReceipt.DEFAULT);
    assertThat(CodiApprovalReceipt.modelFacing("학생 안내 카드를 만들었습니다.")).isFalse();
  }

  @Test
  void givenSavedParentNotice_whenApproved_thenReceiptHasKakaoShareLinkOnly() {
    // given
    String id = "1bac5dce-47b6-4beb-a24d-20064c8ee01d";
    var byId = json.createObjectNode().put("draftId", id).put("dashboardUrl", "https://example.test/dashboard/parent-notices");
    var byUrl = json.createObjectNode().put("shareUrl", "https://example.test/dashboard/parent-notices?draft=" + id);
    var broken = json.createObjectNode().put("shareUrl", "javascript:alert(1)");
    // when / then
    assertThat(CodiApprovalReceipt.notice(byId))
        .isEqualTo("안내문 초안을 저장했습니다.\n[카톡으로 보내기](/dashboard/parent-notices?draft=" + id + ")");
    assertThat(CodiApprovalReceipt.notice(byUrl)).endsWith("[카톡으로 보내기](/dashboard/parent-notices?draft=" + id + ")");
    assertThat(CodiApprovalReceipt.notice(broken)).isEqualTo(CodiApprovalReceipt.NOTICE_SAVED);
  }

  @Test
  void givenLeakedReceiptAlreadyStored_whenReopened_thenModelSentenceHiddenAndLinksKept() {
    // given
    String stored = "초안만 저장했습니다. 사용자에게 shareUrl을 주고, 열어서 문구를 확인한 뒤 카카오톡 공유 버튼으로 보내라고 안내하세요.\n"
        + "[안내문 열기](/dashboard/parent-notices?draft=1bac5dce-47b6-4beb-a24d-20064c8ee01d)";
    // when
    String visible = CodiApprovalReceipt.stored(stored);
    // then
    assertThat(visible).isEqualTo("초안만 저장했습니다.\n[안내문 열기](/dashboard/parent-notices?draft=1bac5dce-47b6-4beb-a24d-20064c8ee01d)");
    assertThat(CodiApprovalReceipt.stored("승인한 내용을 기록했습니다.")).isEqualTo("승인한 내용을 기록했습니다.");
    String exam = "다섯 문항을 게시했습니다. [디지털 모의고사 열기](https://example.test/exam/1)";
    assertThat(CodiApprovalReceipt.stored(exam)).isEqualTo(exam);
  }

  @Test
  void givenAskAssistantsStarted_whenPresenting_thenPanelLinkLineForLiveChatPanel() {
    // given
    var receipt = json.createObjectNode().put("message", "비서 2곳에 묻는 중이에요. 코디 도우미가 2곳에 차례로 보내요.")
        .put("status", "QUEUED").put("askPanelUrl", "/codi/ask/4");

    // when
    var visible = CodiApprovalReceipt.format(receipt);

    // then
    assertThat(visible).startsWith("비서 2곳에 묻는 중이에요.").contains("[비서들에게 묻는 중](/codi/ask/4)");
  }

  @Test
  void givenTaskNotPickedUp_whenFormat_thenSaysWaitingNotDone() throws Exception {
    // given
    var result = json.readTree("{\"task\":{\"assignee\":\"claude\",\"status\":\"REQUESTED\"},\"woken\":false}");
    // when
    String text = CodiApprovalReceipt.format(result);
    // then
    assertThat(text).contains("claude에게 맡길 일을 비서방에 올려 두었어요").contains("앱에 넘겨 줘")
        .doesNotContain(CodiApprovalReceipt.DEFAULT);
  }

  @Test
  void givenTaskWoken_whenFormat_thenSaysSent() throws Exception {
    // given
    var result = json.readTree("{\"task\":{\"assignee\":\"뮤즈\",\"status\":\"IN_PROGRESS\"},\"woken\":true}");
    // when / then
    assertThat(CodiApprovalReceipt.format(result)).isEqualTo("뮤즈에게 일을 보냈어요. 답이 비서방에 올라오면 알려 드릴게요.");
  }
}
