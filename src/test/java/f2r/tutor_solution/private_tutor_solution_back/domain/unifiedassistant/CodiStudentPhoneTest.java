package f2r.tutor_solution.private_tutor_solution_back.domain.unifiedassistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;

/** 학생 휴대폰 카드: 원장 phone_action과 같은 카드·같은 승인 규칙, 학원 기기 제외, 앱 열기·https 링크. */
class CodiStudentPhoneTest {

  @Test
  void givenKakaoSend_whenStudentCardIsMade_thenOneApprovalIsRequiredLikeOwners() {
    // given
    Map<String, Object> args = Map.of("app", "KAKAOTALK", "action", "SEND", "target", "나와의 채팅", "message", "내일 단어 시험");
    // when
    var card = CodiStudentPhone.card(args, false);
    // then
    assertThat(card.type()).isEqualTo("PHONE_ACTION");
    assertThat(card.approval()).isTrue();
    assertThat(card.status()).isEqualTo("phone_share_only");
    assertThat(card.summary()).contains("아직 보내지 않았습니다");
  }

  @Test
  void givenAssistantDelegation_whenStudentCardIsMade_thenItIsAShareOnlyApprovalCard() {
    // when
    var card = CodiStudentPhone.card(Map.of("app", "ASSISTANTS", "action", "DELEGATE", "message", "기말 범위 공부 계획 조사"), true);
    // then
    assertThat(card.approval()).isTrue();
    assertThat(card.status()).isEqualTo("phone_share_only");
    assertThat(card.phone().get("message")).contains("기말 범위 공부 계획 조사", "보내기·결제·예약·삭제 금지");
  }

  @Test
  void givenKnownAppName_whenOpenApp_thenCardCarriesItsOfficialHttpsLink() {
    // when
    var known = CodiStudentPhone.card(Map.of("app", "OPEN_APP", "action", "OPEN", "target", "유튜브"), false);
    var unknown = CodiStudentPhone.card(Map.of("app", "open_app", "action", "open", "target", "단어장"), false);
    // then
    assertThat(known.phone()).containsEntry("url", "https://www.youtube.com").containsEntry("app", "OPEN_APP");
    assertThat(unknown.phone()).doesNotContainKey("url");
    assertThat(unknown.summary()).contains("홈 화면");
  }

  @Test
  void givenHttpsLink_whenLink_thenOpenCardWithoutApproval() {
    // when
    var card = CodiStudentPhone.card(Map.of("app", "LINK", "action", "OPEN", "target", "EBS 강의",
        "url", "https://www.ebsi.co.kr/lecture"), false);
    // then
    assertThat(card.approval()).isFalse();
    assertThat(card.phone()).containsEntry("url", "https://www.ebsi.co.kr/lecture");
  }

  @Test
  void givenOutsideTheStudentSet_whenCardIsMade_thenRejected() {
    // then: 학원 기기·http·계정 정보가 든 링크·전화번호·모르는 앱
    assertThatThrownBy(() -> CodiStudentPhone.card(Map.of("app", "ROBOT", "action", "START"), true))
        .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("학원 기기");
    assertThatThrownBy(() -> CodiStudentPhone.card(Map.of("app", "LINK", "action", "OPEN", "url", "javascript:alert(1)"), false))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CodiStudentPhone.card(Map.of("app", "LINK", "action", "OPEN", "url", "https://u:p@example.com"), false))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CodiStudentPhone.card(Map.of("app", "PHONE", "action", "DIAL", "target", "010-1234-5678"), false))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> CodiStudentPhone.card(Map.of("app", "BANK", "action", "SEND"), false))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void givenSchema_whenListed_thenNoAcademyDeviceAndNoStudentIdField() {
    // when
    var schema = CodiStudentPhone.schema();
    // then
    assertThat(schema.toString()).doesNotContain("ROBOT").doesNotContain("studentId");
    assertThat(schema).containsEntry("additionalProperties", false);
  }
}
