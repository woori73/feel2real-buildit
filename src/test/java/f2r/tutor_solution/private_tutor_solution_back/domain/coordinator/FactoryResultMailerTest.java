package f2r.tutor_solution.private_tutor_solution_back.domain.coordinator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import f2r.tutor_solution.private_tutor_solution_back.domain.user.entity.User;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.repository.UserRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.user.service.AccountMailService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("FactoryResultMailer — 문제제작 완료 메일(받는 곳·실패해도 완료 유지·주소 가림)")
class FactoryResultMailerTest {

  final AccountMailService mail = mock(AccountMailService.class);
  final UserRepository users = mock(UserRepository.class);
  final FactoryResultMailer mailer = new FactoryResultMailer(mail, users);
  final List<Map<String, String>> links = List.of(Map.of("label", "문제지 PDF", "url", "https://feel2real.co.kr/a.pdf"));

  @Test
  @DisplayName("given deliverTo 없음 when 발송 then 계정 이메일로 링크를 보내고 주소는 가려 남긴다")
  void sendsToAccountEmailWhenNoDeliverTo() {
    // given
    User owner = mock(User.class);
    when(owner.getEmail()).thenReturn("owner@naver.com");
    when(users.findById(1L)).thenReturn(Optional.of(owner));

    // when
    var out = mailer.deliver(1L, "", "덕명중 예상문제", "Wiki 저장", links);

    // then
    verify(mail).sendNotice(eq("owner@naver.com"), contains("덕명중 예상문제"), contains("https://feel2real.co.kr/a.pdf"));
    assertThat(out).containsEntry("emailed", true).containsEntry("to", "ow***@naver.com");
  }

  @Test
  @DisplayName("given 계정 이메일 없음 when 발송 then 보내지 않고 이유를 남긴다")
  void noEmailNoSend() {
    // given
    when(users.findById(1L)).thenReturn(Optional.empty());

    // when
    var out = mailer.deliver(1L, null, "t", "s", links);

    // then
    verify(mail, never()).sendNotice(anyString(), anyString(), anyString());
    assertThat(out).containsEntry("emailed", false).containsKey("reason");
  }

  @Test
  @DisplayName("given 메일 연결 실패 when 발송 then 예외 없이 emailed=false와 안내 문구")
  void deliveryFailureIsReportedNotThrown() {
    // given
    doThrow(new AccountMailService.DeliveryException("이메일 발송 연결이 준비되지 않았습니다."))
        .when(mail).sendNotice(anyString(), anyString(), anyString());

    // when
    var out = mailer.deliver(1L, "a@b.co", "t", "s", links);

    // then
    assertThat(out).containsEntry("emailed", false).containsEntry("reason", "이메일 발송 연결이 준비되지 않았습니다.");
  }
}
