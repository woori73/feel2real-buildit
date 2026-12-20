package f2r.tutor_solution.private_tutor_solution_back.domain.easy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class ParentPhonesTest {
  private static final String KEY = "test-parent-phone-key-0123456789abcdef";

  private static EasyStudent student(long id, String legacyPhone) {
    EasyStudent s = EasyStudent.builder().name("테스트학생").grade((byte) 2).parentPhone(legacyPhone).build();
    ReflectionTestUtils.setField(s, "studentId", id);
    return s;
  }

  @Test
  void normalizeAcceptsMobileOnly() {
    // given / when / then
    assertThat(ParentPhones.normalize("010-1234-5678")).isEqualTo("01012345678");
    assertThat(ParentPhones.normalize("011 123 4567")).isEqualTo("0111234567");
    for (String bad : new String[] {"02-123-4567", "0101234", "010-1234-567a", ""}) {
      assertThatThrownBy(() -> ParentPhones.normalize(bad)).isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Test
  void savedNumberIsEncryptedAndOnlyLast4Shows() {
    // given
    ParentPhones phones = new ParentPhones(KEY);
    EasyStudent s = student(7L, null);
    // when
    phones.save(s, "010-1234-5678", ParentPhones.Source.TUTOR, null);
    // then
    assertThat(s.getParentPhone()).isNull();
    assertThat(new String(s.getParentPhoneEnc(), StandardCharsets.ISO_8859_1)).doesNotContain("01012345678");
    assertThat(s.maskedParentPhone()).isEqualTo("****-5678");
    assertThat(phones.read(s)).contains("01012345678");
    assertThat(s.getParentPhoneConsent()).isEqualTo("ATTENDANCE,BILLING");
  }

  @Test
  void sameNumberEncryptsDifferentlyAndOtherStudentCannotOpen() {
    // given
    ParentPhones phones = new ParentPhones(KEY);
    // when
    byte[] a = phones.encrypt("01012345678", 1L);
    byte[] b = phones.encrypt("01012345678", 1L);
    // then
    assertThat(a).isNotEqualTo(b);
    assertThat(phones.decrypt(a, 1L)).isEqualTo("01012345678");
    assertThatThrownBy(() -> phones.decrypt(a, 2L)).isInstanceOf(IllegalStateException.class);
  }

  @Test
  void maskedValueKeepsNumberAndBlankClears() {
    // given
    ParentPhones phones = new ParentPhones(KEY);
    EasyStudent s = student(3L, null);
    phones.save(s, "01011112222", ParentPhones.Source.TUTOR, null);
    // when
    phones.save(s, "****-2222", ParentPhones.Source.TUTOR, null);
    // then
    assertThat(phones.read(s)).contains("01011112222");
    // when
    phones.save(s, null, ParentPhones.Source.TUTOR, null);
    // then
    assertThat(s.hasParentPhone()).isFalse();
  }

  @Test
  void legacyPlainNumberMovesToEncryptedAndNonMobileIsLeftAsIs() {
    // given
    ParentPhones phones = new ParentPhones(KEY);
    EasyStudent ok = student(4L, "010-3333-4444");
    EasyStudent bad = student(5L, "02-123-4567");
    // when
    boolean first = phones.migrate(ok);
    byte[] enc = ok.getParentPhoneEnc();
    boolean again = phones.migrate(ok);
    boolean moved = phones.migrate(bad);
    // then
    assertThat(first).isTrue();
    assertThat(again).isTrue();
    assertThat(ok.getParentPhoneEnc()).isSameAs(enc);
    assertThat(ok.getParentPhone()).isNull();
    assertThat(ok.getParentPhoneSource()).isEqualTo("LEGACY");
    assertThat(phones.read(ok)).contains("01033334444");
    assertThat(moved).isFalse();
    assertThat(bad.getParentPhone()).isEqualTo("02-123-4567");
    assertThat(bad.getParentPhoneEnc()).isNull();
  }

  @Test
  void legacyNumberIsNotUsedForAttendanceUntilConsent() {
    // given
    ParentPhones phones = new ParentPhones(KEY);
    EasyStudent legacy = student(6L, "01055556666");
    phones.migrate(legacy);
    EasyStudent consented = student(8L, null);
    phones.save(consented, "01077778888", ParentPhones.Source.PARENT, Set.of(ParentPhones.Purpose.ATTENDANCE));
    // when / then
    assertThat(phones.forPurpose(legacy, ParentPhones.Purpose.ATTENDANCE)).isEmpty();
    assertThat(phones.forPurpose(consented, ParentPhones.Purpose.ATTENDANCE)).contains("01077778888");
    assertThat(phones.forPurpose(consented, ParentPhones.Purpose.BILLING)).isEmpty();
  }

  @Test
  void matchesComparesWithoutDecrypting() {
    // given
    ParentPhones phones = new ParentPhones(KEY);
    EasyStudent s = student(9L, null);
    phones.save(s, "010-9999-0000", ParentPhones.Source.TUTOR, null);
    // when / then
    assertThat(phones.matches(s, "01099990000")).isTrue();
    assertThat(phones.matches(s, "01099990001")).isFalse();
  }

  @Test
  void withoutKeyKeepsLegacyPlainBehavior() {
    // given
    ParentPhones phones = new ParentPhones("");
    EasyStudent s = student(10L, null);
    // when
    phones.save(s, "010-1212-3434", ParentPhones.Source.TUTOR, null);
    // then
    assertThat(phones.encrypted()).isFalse();
    assertThat(s.getParentPhone()).isEqualTo("01012123434");
    assertThat(phones.read(s)).contains("01012123434");
    assertThat(phones.matches(s, "01012123434")).isTrue();
    assertThat(s.maskedParentPhone()).isEqualTo("****-3434");
  }

  @Test
  void brokenCipherTextReadsAsEmptyInsteadOfFailing() {
    // given
    ParentPhones phones = new ParentPhones(KEY);
    // when / then
    assertThat(phones.read(12L, new byte[40], null)).isEmpty();
    assertThat(phones.read(12L, phones.encrypt("01024681357", 13L), null)).isEmpty();
  }

  @Test
  void withdrawClearsParentPhone() {
    // given
    ParentPhones phones = new ParentPhones(KEY);
    EasyStudent s = student(11L, null);
    phones.save(s, "01013572468", ParentPhones.Source.TUTOR, null);
    // when
    s.update(s.getName(), s.getSchool(), s.getGrade(), null, EasyStudentStatus.WITHDRAWN, null, null);
    // then
    assertThat(s.hasParentPhone()).isFalse();
    assertThat(s.getParentPhoneLast4()).isNull();
  }
}
