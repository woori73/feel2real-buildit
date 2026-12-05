package f2r.tutor_solution.private_tutor_solution_back.domain.easy.parentphone;

import f2r.tutor_solution.private_tutor_solution_back.domain.easy.billing.TuitionPayPageController;
import f2r.tutor_solution.private_tutor_solution_back.domain.easy.controller.EasyStudentController;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

/**
 * Discard parser diagnostics on contact forms; malformed input can contain the submitted digits.
 */
@ControllerAdvice(
    assignableTypes = {
      ParentPhoneRosterController.class,
      TuitionPayPageController.class,
      EasyStudentController.class
    })
class ParentPhoneInputErrors {
  @ExceptionHandler(ParentPhoneCipher.Unavailable.class)
  ResponseEntity<java.util.Map<String, String>> unavailable(ParentPhoneCipher.Unavailable e) {
    return ResponseEntity.status(e.getStatusCode())
        .body(java.util.Map.of("message", e.getReason()));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<Void> invalidBody() {
    return ResponseEntity.badRequest().build();
  }
}
