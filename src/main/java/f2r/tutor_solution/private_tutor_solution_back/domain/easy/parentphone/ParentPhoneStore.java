package f2r.tutor_solution.private_tutor_solution_back.domain.easy.parentphone;

import f2r.tutor_solution.private_tutor_solution_back.config.KstTime;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudent;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.entity.EasyStudentStatus;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ParentPhoneStore {
  private final ParentPhoneCipher cipher;

  public void requireAvailable() {
    cipher.requireAvailable();
  }

  public void applyAdmin(EasyStudent student, String input) {
    if (student.getStatus() == EasyStudentStatus.WITHDRAWN
        || input == null
        || input.equals(student.maskedParentPhone())) return;
    if (input.isBlank()) {
      if (student.getParentPhoneLast4() == null) return;
      cipher.requireAvailable();
      erase(student);
      return;
    }
    save(student, input, false);
  }

  public void save(EasyStudent student, String input, boolean parentConsent) {
    cipher.requireAvailable();
    if (student.getStatus() != EasyStudentStatus.ENROLLED)
      throw new IllegalArgumentException("재원생만 번호를 등록할 수 있습니다.");
    String digits = ParentPhoneCipher.normalize(input);
    var now = LocalDateTime.now(KstTime.ZONE);
    student.setBillingPhone(
        cipher.encrypt(student.getStudentId(), digits),
        digits.substring(digits.length() - 4),
        parentConsent ? "PARENT" : "TUTOR",
        parentConsent ? now : null,
        now);
  }

  public void confirmLegacy(EasyStudent student) {
    cipher.requireAvailable();
    if (!"LEGACY".equals(student.getParentPhoneSource())
        || student.getStatus() != EasyStudentStatus.ENROLLED)
      throw new IllegalArgumentException("확인할 이전 번호가 없습니다.");
    student.confirmLegacyPhone(LocalDateTime.now(KstTime.ZONE));
  }

  public void erase(EasyStudent student) {
    student.setBillingPhone(null, null, null, null, null);
  }
}
