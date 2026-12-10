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
  void givenUnsafeLinksAndNestedDataWhenPresentingThenShowOnlyTheReceiptFallback() {
    var receipt = json.createObjectNode().put("shareUrl","javascript:alert(1)")
        .put("url","https://user:private@example.test").put("dashboardUrl","//example.test/path")
        .put("message","{\"requestId\":\"private\"}");
    receipt.putObject("status").put("key","private");
    assertThat(CodiApprovalReceipt.format(receipt)).isEqualTo(CodiApprovalReceipt.DEFAULT);
  }
}
