package f2r.tutor_solution.private_tutor_solution_back.domain.easy.parentphone;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reserved for billing delivery. Human-facing and MCP views use only the stored suffix. */
@Service
@RequiredArgsConstructor
public class ParentPhoneReader {
  private final ParentPhoneCipher cipher;
  private final JdbcTemplate db;

  @Transactional(readOnly = true)
  public Optional<String> forBilling(long studentId) {
    cipher.requireAvailable();
    return db
        .query(
            """
            SELECT parent_phone_enc FROM easy_students WHERE student_id=? AND status='ENROLLED'
              AND parent_phone_enc IS NOT NULL AND (parent_phone_source='TUTOR'
              OR (parent_phone_source='PARENT' AND parent_phone_consent_at IS NOT NULL))
            """,
            (rs, n) -> cipher.decrypt(studentId, rs.getBytes(1)),
            studentId)
        .stream()
        .findFirst();
  }
}
