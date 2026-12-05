package f2r.tutor_solution.private_tutor_solution_back.domain.easy.parentphone;

import lombok.RequiredArgsConstructor;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@RequiredArgsConstructor
class ParentPhoneMigration implements ApplicationRunner {
  private final JdbcTemplate db;
  private final ParentPhoneCipher cipher;
  private final TransactionTemplate transactions;

  @Override
  public void run(ApplicationArguments ignored) {
    if (!cipher.available()) return;
    int removed = 0;
    while (true) {
      int[] batch = transactions.execute(status -> migrateBatch());
      removed += batch[1];
      if (batch[0] < 100) break;
    }
    if (removed > 0) LoggerFactory.getLogger(getClass()).info("이전할 수 없는 학부모 번호 삭제 건수={}", removed);
  }

  private int[] migrateBatch() {
    var rows =
        db.queryForList(
            """
SELECT student_id,parent_phone,status,CASE WHEN parent_phone_enc IS NULL THEN 1 ELSE 0 END AS needs_encryption
FROM easy_students WHERE parent_phone IS NOT NULL ORDER BY student_id LIMIT 100 FOR UPDATE
""");
    int invalid = 0;
    for (var row : rows) {
      long id = ((Number) row.get("student_id")).longValue();
      String digits = null;
      if (!"WITHDRAWN".equals(row.get("status"))
          && ((Number) row.get("needs_encryption")).intValue() == 1) {
        try {
          digits = ParentPhoneCipher.normalize((String) row.get("parent_phone"));
        } catch (IllegalArgumentException e) {
          invalid++;
        }
      }
      if (digits == null)
        db.update("UPDATE easy_students SET parent_phone=NULL WHERE student_id=?", id);
      else
        db.update(
            """
UPDATE easy_students SET parent_phone=NULL,parent_phone_enc=?,parent_phone_last4=?,parent_phone_source='LEGACY',
 parent_phone_consent_at=NULL,parent_phone_updated_at=CURRENT_TIMESTAMP(6) WHERE student_id=?
""",
            cipher.encrypt(id, digits),
            digits.substring(digits.length() - 4),
            id);
    }
    return new int[] {rows.size(), invalid};
  }
}
