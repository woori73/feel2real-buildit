package f2r.tutor_solution.private_tutor_solution_back.domain.easy.parentphone;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.dto.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.*;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.repository.EasyStudentRepository;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.service.EasyTutorAccessService;
import java.time.LocalDateTime;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(OutputCaptureExtension.class)
class ParentPhoneTest {
  static final String PHONE = "01012345678";

  static ParentPhoneCipher testCipher() {
    byte[] bytes = new byte[32];
    new java.security.SecureRandom().nextBytes(bytes);
    return new ParentPhoneCipher(Base64.getEncoder().encodeToString(bytes));
  }

  static EasyStudent student() {
    var s = EasyStudent.builder().name("가상학생").grade((byte) 2).build();
    ReflectionTestUtils.setField(s, "studentId", 46L);
    return s;
  }

  @Test
  void givenSubmittedNumbers_whenFrameworkFormatsBodies_thenNoContactDigits() {
    for (Object body :
        List.of(
            new ParentPhoneRosterController.Change("SAVE", PHONE),
            new ParentPhoneRosterController.Paste("가상학생 " + PHONE, List.of(46L)),
            new TuitionPayPageController.PhoneConsent(PHONE, true),
            new EasyStudentRequest("가상학생", "", (byte) 2, null, PHONE, "ENROLLED", null, null))) {
      assertThat(body.toString()).doesNotContain(PHONE);
    }
  }

  @Test
  void givenSameNumber_whenEncryptedTwice_thenDifferentCiphertextsBoundToStudent() {
    var cipher = testCipher();
    var a = cipher.encrypt(46, PHONE);
    var b = cipher.encrypt(46, PHONE);
    assertThat(a).isNotEqualTo(b);
    assertThat(cipher.decrypt(46, a)).isEqualTo(PHONE);
    assertThatThrownBy(() -> cipher.decrypt(46 + 1, a))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageNotContaining(PHONE);
  }

  @Test
  void givenMissingOrInvalidKey_whenUsingFeature_then503WithoutJwtFallback() {
    for (String key : List.of("", "bad!", "YQ==")) {
      var cipher = new ParentPhoneCipher(key);
      assertThat(cipher.available()).isFalse();
      assertThatThrownBy(() -> cipher.encrypt(46, PHONE))
          .isInstanceOf(ResponseStatusException.class)
          .hasMessageContaining("503")
          .hasMessageContaining("학부모 번호 기능 준비 중");
    }
  }

  @Test
  void givenRawMobileOrInvalidInput_whenNormalized_thenOnlyDigitsOrDataFreeError(
      CapturedOutput output) {
    assertThat(ParentPhoneCipher.normalize("010-1234-5678")).isEqualTo(PHONE);
    assertThat(ParentPhoneCipher.normalize(PHONE)).isEqualTo(PHONE);
    for (String bad : List.of("02-123-4567", "0101234", PHONE + "x"))
      assertThatThrownBy(() -> ParentPhoneCipher.normalize(bad))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageNotContaining(bad);
    assertThat(output.getAll()).doesNotContain(PHONE, "010-1234-5678");
  }

  @Test
  void
      givenAdminSaveAndMaskedRoundTrip_whenReadingResponse_thenKeepOnlySuffixAndEraseOnWithdrawal() {
    var s = student();
    var store = new ParentPhoneStore(testCipher());
    store.applyAdmin(s, PHONE);
    var response = EasyStudentResponse.of(s, 0, 0);
    assertThat(response.parentPhone()).isEqualTo("010-****-5678");
    assertThat(response.toString()).doesNotContain(PHONE);
    var updated = s.getParentPhoneUpdatedAt();
    store.applyAdmin(s, response.parentPhone());
    assertThat(s.getParentPhoneUpdatedAt()).isEqualTo(updated);
    s.update("가상학생", "", (byte) 2, null, EasyStudentStatus.WITHDRAWN, null, null);
    assertThat(s.hasParentPhone()).isFalse();
    assertThat(s.getParentPhoneLast4()).isNull();
    assertThat(s.getParentPhoneUpdatedAt()).isNull();
    assertThat(s.getParentPhoneSource()).isNull();
    assertThat(s.getParentPhoneConsentAt()).isNull();
  }

  @Test
  void givenNameMissingDuplicatedOrAmbiguous_whenPreviewing_thenOnlyExactUniqueRowCanSave() {
    var row =
        new ParentPhoneRoster.Entry(
            "가상학생", new ParentPhoneRoster.Student(46, "가**생", 2, null, false));
    String line = "가상학생 " + PHONE;
    assertThat(ParentPhoneRoster.classify(List.of(row), new String[] {line}).getFirst())
        .isEqualTo(new ParentPhoneRoster.Preview(1, 46L, "가**생", "5678"));
    assertThat(ParentPhoneRoster.classify(List.of(row, row), new String[] {line}))
        .allMatch(r -> !r.ok());
    assertThat(ParentPhoneRoster.classify(List.of(row), new String[] {line, line, "미일치 " + PHONE}))
        .allMatch(r -> !r.ok());
  }

  @Test
  void givenForeignBusinessOrStudent_whenSaving_then403BeforeWrite() {
    var access = mock(EasyTutorAccessService.class);
    var students = mock(EasyStudentRepository.class);
    var db = mock(org.springframework.jdbc.core.JdbcTemplate.class);
    var roster = new ParentPhoneRoster(access, new ParentPhoneStore(testCipher()), students, db);
    doThrow(new org.springframework.security.access.AccessDeniedException("사업체 권한 없음"))
        .when(access)
        .requireAllowedBusiness(null, 2L);
    assertThatThrownBy(() -> roster.change(null, 2, 46, "SAVE", PHONE))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    assertThatThrownBy(() -> roster.change(null, 1, 46, "SAVE", PHONE))
        .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    verifyNoInteractions(students);
    assertThatThrownBy(() -> roster.preview(null, 1, "줄\n".repeat(301)))
        .hasMessageContaining("300");
  }

  @Test
  void givenBillLink_whenUpdating_thenCheckConsentExpiryLimitAndErase(CapturedOutput output) {
    var students = mock(EasyStudentRepository.class);
    var links = mock(EasyTuitionBillLinkRepository.class);
    var service = new ParentPhonePayService(links, students, new ParentPhoneStore(testCipher()));
    var s = student();
    var payment = EasyTuitionPayment.builder().student(s).billedAmount(100L).paidAmount(0L).build();
    var link =
        EasyTuitionBillLink.builder()
            .payment(payment)
            .expiresAt(LocalDateTime.now().plusDays(1))
            .build();
    ReflectionTestUtils.setField(link, "linkId", 1L);
    var token = TuitionBillTokens.newToken();
    when(links.findLockedByTokenHash(TuitionBillTokens.hash(token))).thenReturn(Optional.of(link));
    when(students.findLockedByStudentId(46L)).thenReturn(Optional.of(s));
    assertThatThrownBy(() -> service.update(token, PHONE, false, false))
        .hasMessageContaining("400");
    service.update(token, PHONE, true, false);
    assertThat(s.getParentPhoneSource()).isEqualTo("PARENT");
    assertThat(s.getParentPhoneConsentAt()).isNotNull();
    service.update(token, null, false, true);
    assertThat(s.hasParentPhone()).isFalse();
    assertThat(s.getParentPhoneConsentAt()).isNull();
    service.update(token, PHONE, true, false);
    service.update(token, PHONE, true, false);
    assertThatThrownBy(() -> service.update(token, PHONE, true, false)).hasMessageContaining("429");
    link.revoke(LocalDateTime.now());
    assertThatThrownBy(() -> service.update(token, PHONE, true, false)).hasMessageContaining("404");
    assertThat(output.getAll()).doesNotContain(PHONE, token);
  }

  @Test
  void givenDifferentSession_whenPostingCsrf_thenOnlyMatchingSessionAccepted() {
    var req = new MockHttpServletRequest();
    String csrf = ParentPhoneCsrf.token(req);
    assertThatThrownBy(() -> ParentPhoneCsrf.check(req)).hasMessageContaining("403");
    var other = new MockHttpServletRequest();
    other.addHeader("X-F2R-CSRF", csrf);
    assertThatThrownBy(() -> ParentPhoneCsrf.check(other)).hasMessageContaining("403");
    req.addHeader("X-F2R-CSRF", csrf);
    assertThatCode(() -> ParentPhoneCsrf.check(req)).doesNotThrowAnyException();
  }
}
